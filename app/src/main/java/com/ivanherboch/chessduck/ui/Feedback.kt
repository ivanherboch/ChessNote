package com.ivanherboch.chessduck.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.runtime.staticCompositionLocalOf
import com.ivanherboch.chessduck.R
import java.io.Closeable

/**
 * Retours sensoriels : un son feutré de pièce en bois (aucun bip pendant l'apprentissage), quelques bruitages légers
 * et des vibrations subtiles (coup, touche, double vibration d'erreur, succès).
 */
class Feedback(context: Context) : Closeable {
    private val appContext = context.applicationContext
    private var pool: SoundPool? = null
    private var wood = 0
    private var quackId = 0
    private var hopId = 0
    private var sinkId = 0
    private var splashId = 0
    private var winId = 0
    private var flowerId = 0
    private var croakId = 0
    private val main = Handler(Looper.getMainLooper())

    /**
     * SoundPool natif, recréé (et les sons rechargés) s'il a été libéré par [close]. Cinq flux : le saut et la feuille
     * qui coule se chevauchent sans se couper. Les sons, minuscules (moins de 150 Ko), sont décodés hors du fil principal.
     */
    @Synchronized
    private fun pool(): SoundPool = pool ?: SoundPool.Builder().setMaxStreams(5).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
    ).build().also { p ->
        pool = p
        wood = p.load(appContext, R.raw.wood_move, 1)
        quackId = p.load(appContext, R.raw.duck_quack, 1)
        hopId = p.load(appContext, R.raw.lily_hop, 1)
        sinkId = p.load(appContext, R.raw.lily_sink, 1)
        splashId = p.load(appContext, R.raw.pond_splash, 1)
        winId = p.load(appContext, R.raw.pond_win, 1)
        flowerId = p.load(appContext, R.raw.pond_flower, 1)
        croakId = p.load(appContext, R.raw.frog_croak, 1)
    }

    private fun play(id: Int, volume: Float, rate: Float = 1f) {
        if (soundEnabled) pool().play(id, volume, volume, 1, 0, rate)
    }

    init {
        // Chargement du son dès la création : le premier coup joué est entendu.
        pool()
    }
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    /** Retour haptique activable dans les Paramètres (le son de pièce en bois n'est pas concerné). */
    @Volatile
    var hapticsEnabled = true

    /** Bruit de pièce posée, désactivable dans les Paramètres. */
    @Volatile
    var soundEnabled = true

    private fun buzz(effect: VibrationEffect) {
        if (!hapticsEnabled) return
        runCatching { vibrator?.takeIf { it.hasVibrator() }?.vibrate(effect) }
    }

    /**
     * Pièce posée sur l'échiquier : bruit de bois discret + légère vibration, un peu plus marquée pour une prise,
     * doublée pour un échec et montante pour une promotion (différences subtiles, jamais d'alarme).
     */
    fun move(capture: Boolean = false, check: Boolean = false, promotion: Boolean = false) {
        if (soundEnabled) pool().play(wood, if (capture) 0.28f else 0.2f, if (capture) 0.28f else 0.2f, 1, 0, 1f)
        buzz(
            when {
                promotion -> VibrationEffect.createWaveform(longArrayOf(0, 12, 40, 18), intArrayOf(0, 60, 0, 120), -1)
                check -> VibrationEffect.createWaveform(longArrayOf(0, 14, 50, 14), intArrayOf(0, 90, 0, 90), -1)
                capture -> VibrationEffect.createOneShot(18, 110)
                else -> VibrationEffect.createOneShot(12, 70)
            },
        )
    }

    fun key() = buzz(VibrationEffect.createOneShot(8, 45))

    /** « Coin ! » de la mascotte : un peu plus aigu à chaque pression rapprochée ([step] 1 à 5), petite vibration élastique. */
    fun quack(step: Int = 1) {
        play(quackId, 0.6f, 0.96f + (step.coerceIn(1, 5) - 1) * 0.065f)
        buzz(VibrationEffect.createWaveform(longArrayOf(0, 10, 28, 16), intArrayOf(0, 80, 0, 50), -1))
    }

    /** Saut d'un nénuphar à l'autre : rebond, puis le « bloup » de la feuille quittée qui coule. */
    fun pondJump() {
        play(hopId, 0.5f)
        main.postDelayed({ play(sinkId, 0.4f) }, 110)
        buzz(VibrationEffect.createOneShot(10, 60))
    }

    /** Plus aucun saut possible : « Plouf ! » dans la mare. */
    fun pondSplash() {
        play(splashId, 0.7f)
        buzz(VibrationEffect.createWaveform(longArrayOf(0, 30, 40, 18, 30, 10), intArrayOf(0, 140, 0, 80, 0, 40), -1))
    }

    /** Fleur cueillie pour le chapeau : « pop », puis deux notes de clochette quand elle s'y pose. */
    fun pondFlower(volume: Float = 0.6f) {
        play(flowerId, volume)
        buzz(VibrationEffect.createOneShot(12, 70))
    }

    /** « Croâ-croâ ! » de la grenouille surfeuse (arrivée, salto) : vraies grenouilles vertes enregistrées. */
    fun frogCroak() {
        play(croakId, 0.6f)
    }

    /** Nouveau record ou tour parfait : petit arpège joyeux. */
    fun pondRecord() {
        play(winId, 0.55f)
        success()
    }
    fun error() = buzz(VibrationEffect.createWaveform(longArrayOf(0, 35, 70, 35), intArrayOf(0, 150, 0, 150), -1))
    fun success() = buzz(VibrationEffect.createOneShot(45, 130))

    /** Libère le SoundPool natif ; il est recréé au prochain son joué. */
    @Synchronized
    override fun close() {
        main.removeCallbacksAndMessages(null)
        pool?.release()
        pool = null
    }
}

val LocalFeedback = staticCompositionLocalOf<Feedback?> { null }
