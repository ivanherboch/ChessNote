package com.ivanherboch.chessduck.feature

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.ivanherboch.chessduck.chess.fileOf
import com.ivanherboch.chessduck.chess.rankOf
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * Géométrie de la mare et ondes dans l'eau, sans aucun dessin : tout se teste sur la JVM seule. Les distances d'une
 * onde sont en cases (côté d'une case = 1), ses durées en secondes ; « px » : pixels de la mare.
 */

/**
 * Durées des animations (ms) : feuille qui coule, « Plouf ! » final, reflets qui glissent sur l'eau (en boucle) et
 * balancement du canard qui flotte (en boucle : il s'enfonce un peu, puis remonte).
 */
internal const val SINK_MS = 760
internal const val PLOUF_MS = 2400
internal const val FLOW_MS = 7000
internal const val BOB_MS = 3000

/** Enfoncement du canard dans son balancement ([phase] : 0 à 1 sur [BOB_MS]) : 0 au plus haut, 1 au plus bas (mi-cycle). */
internal fun floatDepth(phase: Float) = 0.5f - 0.5f * cos(2f * PI.toFloat() * phase)

/** Moment du balancement où l'onde part : le canard descend et repousse l'eau ; elle s'élargit quand il touche le fond. */
private const val DIP_WAVE_AT = 0.44f

/** Part du balancement dans la flottaison après le plouf (0 à 1) : il s'installe quand le canard a fini de remonter. */
internal fun ploufFloat(e: Float) = span(e, 0.55f, 0.85f)

/** Instant du plongeon dans la chronologie du « Plouf ! » (0 à 1) : gerbe, mot et bruitage partent ensemble. */
internal const val PLOUF_IMPACT = 0.3f

/** Progression de [e] sur l'intervalle [a, b], bornée à 0..1. */
internal fun span(e: Float, a: Float, b: Float) = ((e - a) / (b - a)).coerceIn(0f, 1f)

/** Nombre pseudo-aléatoire fixe (0..1) par case : chaque nénuphar a sa taille, sa teinte et sa place, toujours les mêmes. */
internal fun noise(sq: Int, salt: Int): Float {
    var x = sq * 374_761_393 + salt * 668_265_263
    x = (x xor (x ushr 13)) * 1_274_126_177
    return ((x xor (x ushr 16)) and 0xFFFF) / 65_535f
}

internal fun cellCenter(sq: Int, cell: Float) = Offset((fileOf(sq) + 0.5f) * cell, (7 - rankOf(sq) + 0.5f) * cell)

/** Nénuphar de la case [sq] : légèrement décalé et de taille variable, pour un aspect naturel. */
internal fun leafCenter(sq: Int, cell: Float) = cellCenter(sq, cell) + Offset((noise(sq, 1) - 0.5f) * cell * 0.08f, (noise(sq, 2) - 0.5f) * cell * 0.08f)
internal fun leafRadius(sq: Int, cell: Float) = cell * (0.40f + 0.04f * noise(sq, 3))

/** Le point [p] (px) tombe sur un nénuphar à flot (ni coulé, ni celui du canard, qui sombre avec lui au plouf). */
internal fun LilyPondState.onFloatingLeaf(p: Offset, cell: Float): Boolean {
    val f = floor(p.x / cell).toInt()
    val row = floor(p.y / cell).toInt()
    if (f !in 0..7 || row !in 0..7) return false
    val sq = (7 - row) * 8 + f
    return !isSunk(sq) && sq != duckSq && (p - leafCenter(sq, cell)).getDistance() <= leafRadius(sq, cell)
}

/** Ligne d'eau du canard tombé à l'eau (px) : là où il plonge, puis flotte. */
internal fun ploufCenter(sq: Int, cell: Float) = leafCenter(sq, cell) + Offset(0f, cell * 0.21f)

/**
 * Fleur [i] (sur [n]) du chapeau, retombée sur l'eau après le plouf autour de la ligne d'eau du canard ([surface]) :
 * son point de chute, puis sa lente dérive vers le large ([e] : avancement du plouf ; 0 donne le point de chute).
 */
internal fun ploufFlowerAt(i: Int, n: Int, surface: Offset, cell: Float, area: Size, e: Float): Offset {
    val a = (200f + i * 360f / n + noise(i, 23) * 30f) * PI.toFloat() / 180f
    val d = cell * (0.62f + 0.2f * noise(i, 21))
    val m = cell * 0.25f
    val spot = Offset((surface.x + cos(a) * d).coerceIn(m, area.width - m), (surface.y + sin(a) * d * 0.8f).coerceIn(m, area.height - m))
    val away = spot - surface
    val len = away.getDistance().coerceAtLeast(1f)
    return spot + away * (cell * 0.12f * span(e, ploufFlowerLands(i), 1f) / len)
}

/** Moment (avancement du plouf) où la fleur [i] du chapeau retombe sur l'eau. */
internal fun ploufFlowerLands(i: Int) = PLOUF_IMPACT + 0.26f + 0.03f * i

/** Gouttes de la gerbe du plouf. */
internal const val PLOUF_DROPS = 16

/** Point de chute de la goutte [i] (px) : tout autour du canard ([splash]), plus ou moins loin. */
internal fun ploufDropSpot(i: Int, splash: Offset, cell: Float): Offset {
    val a = (i + 0.7f * noise(i, 15)) * 2f * PI.toFloat() / PLOUF_DROPS
    val d = cell * (0.7f + 1.1f * noise(i, 11))
    return splash + Offset(cos(a) * d, sin(a) * d)
}

/** Moment (avancement du plouf) où la goutte [i] retombe : les plus hautes en dernier. */
internal fun ploufDropLands(i: Int) = PLOUF_IMPACT + 0.16f + 0.14f * noise(i, 13)

// Ondes : longueur d'onde (cases), vitesse des crêtes (cases par seconde) et durée de vie (s) d'une onde de taille 1.
private const val WAVE_LENGTH = 0.28f
private const val WAVE_SPEED = 3.2f
private const val WAVE_LIFE = 1.1f

/**
 * Une onde dans la mare, partie de [center] (px) il y a [age] secondes : un train de vaguelettes circulaires qui
 * s'élargit, comme quand on jette un caillou. [power] : force (1 : le plongeon du canard) ; [scale] : taille (longueur
 * d'onde, vitesse et durée de vie relatives) ; [start] : rayon de départ, en cases (le bord de ce qui est tombé dans
 * l'eau) ; [seed] : ses petites irrégularités, propres à chaque onde.
 *
 * Comme sur une vraie mare, les crêtes vont deux fois plus vite que le train : chacune naît à l'arrière, le traverse en
 * grandissant et s'éteint à l'avant ; le train s'étire en s'éloignant et s'affaiblit avec la distance et le temps.
 */
internal class PondWave(val center: Offset, val age: Float, val power: Float, val scale: Float = 1f, val start: Float = 0.3f, val seed: Int = 0) {
    /** Longueur d'onde : elle s'allonge avec le temps (les vagues longues filent devant). */
    val length: Float = WAVE_LENGTH * scale * (1f + 0.6f * age)

    /** Vitesse des crêtes. */
    val speed: Float = WAVE_SPEED * sqrt(scale)

    /** Milieu du train de vagues et sa demi-longueur (écart type de l'enveloppe). */
    val group: Float = start + speed * 0.5f * age
    val spread: Float = (0.24f + 0.34f * age) * scale

    private val decay = power * exp(-age / (WAVE_LIFE * sqrt(scale)))

    /** Amplitude (0 à 1 environ) à la distance [d] du centre, enveloppe du train comprise. */
    fun amplitude(d: Float): Float {
        val x = (d - group) / spread
        return decay * sqrt(0.5f / (0.5f + max(0f, d))) * exp(-0.5f * x * x)
    }

    /** Phase à la distance [d] : 0 (modulo 2π) sur une crête. */
    fun phase(d: Float): Float = 2f * PI.toFloat() * (d - start - speed * age) / length

    /** Hauteur de l'eau à la distance [d] (positive sur une crête, négative dans un creux). */
    fun height(d: Float): Float = amplitude(d) * cos(phase(d))

    /** Va-et-vient de l'eau vers le large à la distance [d] (l'eau tourne en rond au passage d'une vague). */
    fun orbit(d: Float): Float = amplitude(d) * sin(phase(d))

    /**
     * Crêtes assez marquées pour se voir : numéro [k] (le même tout au long de la vie de la crête), rayon [d] en cases
     * et amplitude [a], de l'arrière vers l'avant du train.
     */
    inline fun forEachCrest(action: (k: Int, d: Float, a: Float) -> Unit) {
        if (power <= 0f) return
        val base = start + speed * age
        val from = ceil((max(0.04f, group - 2.4f * spread) - base) / length).toInt()
        val to = floor((group + 2.4f * spread - base) / length).toInt()
        for (k in from..to) {
            val d = base + k * length
            val a = amplitude(d)
            if (d > 0.04f && a >= 0.012f) action(k, d, a)
        }
    }
}

/** Bercement d'un nénuphar par les ondes : décalage (px) et échelle (il monte et descend avec l'eau). */
internal class PadSway(val shift: Offset, val scale: Float)

/** Comment les [waves] bercent le nénuphar de centre [c] (px) ; null s'il ne bouge pas. */
internal fun padSway(waves: List<PondWave>, c: Offset, cell: Float): PadSway? {
    var h = 0f
    var dx = 0f
    var dy = 0f
    for (w in waves) {
        val v = c - w.center
        val dist = v.getDistance()
        val d = dist / cell
        h += w.height(d)
        if (dist > 0.5f) {
            val o = w.orbit(d)
            dx += v.x / dist * o
            dy += v.y / dist * o
        }
    }
    if (abs(h) < 0.004f && abs(dx) + abs(dy) < 0.004f) return null
    return PadSway(Offset(dx, dy) * (cell * 0.09f), 1f + 0.1f * h)
}

/** Fondu en douceur (0 à 1). */
private fun smooth(x: Float) = x * x * (3f - 2f * x)

/** Âge (s) d'une onde partie à l'instant [from] du plouf, à l'instant [e]. */
private fun ploufAge(e: Float, from: Float) = (e - from) * PLOUF_MS / 1000f

/**
 * Les ondes de la mare à cet instant :
 * - le nénuphar quitté qui coule ([sink] : 0 à 1) fait une onde moyenne ;
 * - au plouf ([e] : avancement, négatif hors plouf), le plongeon du canard fait une grande onde, et chaque goutte de
 *   la gerbe et chaque fleur du chapeau qui retombe sur l'eau fait la sienne ; toutes s'éteignent avant la fin du plouf,
 *   rien ne reste figé en pleine vague ;
 * - ensuite, avec [bob] (phase du balancement du canard qui flotte, 0 à 1 sur [BOB_MS]), chaque fois qu'il s'enfonce
 *   un peu, une onde douce part de lui. Sans [bob], seulement les ondes passagères (celles qui bercent les nénuphars).
 */
internal fun pondWaves(g: LilyPondState, cell: Float, area: Size, sink: Float, e: Float, bob: Float? = null): List<PondWave> {
    val out = ArrayList<PondWave>()
    if (g.lastFrom >= 0 && sink < 1f) {
        val k = span(sink, 0.1f, 1f)
        val power = 0.6f * (1f - smooth(span(sink, 0.7f, 1f)))
        if (k > 0f && power > 0f) out += PondWave(leafCenter(g.lastFrom, cell), k * 0.9f * SINK_MS / 1000f, power, 0.5f, 0.32f, g.lastFrom)
    }
    if (e <= PLOUF_IMPACT) return out
    val splash = ploufCenter(g.duckSq, cell)
    if (e < 1f) {
        val fade = 1f - smooth(span(e, 0.8f, 1f))
        out += PondWave(splash, ploufAge(e, PLOUF_IMPACT), fade, 1f, 0.3f, g.duckSq)
        for (i in 0 until PLOUF_DROPS) {
            val land = ploufDropLands(i)
            val spot = ploufDropSpot(i, splash, cell)
            if (e > land && !g.onFloatingLeaf(spot, cell)) out += PondWave(spot, ploufAge(e, land), 0.35f * fade, 0.3f, 0.03f, 100 + i)
        }
        for (i in 0 until g.flowers) {
            val land = ploufFlowerLands(i)
            if (e > land) out += PondWave(ploufFlowerAt(i, g.flowers, splash, cell, area, 0f), ploufAge(e, land), 0.5f * fade, 0.4f, 0.14f, 200 + i)
        }
    }
    if (bob != null) {
        val calm = ploufFloat(e)
        val age = ((bob - DIP_WAVE_AT + 1f) % 1f) * BOB_MS / 1000f
        if (calm > 0f && age < 2.2f) out += PondWave(splash, age, 0.55f * calm, 0.4f, 0.3f, 300)
    }
    return out
}
