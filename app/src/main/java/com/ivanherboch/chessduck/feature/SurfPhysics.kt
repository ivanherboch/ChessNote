package com.ivanherboch.chessduck.feature

import androidx.compose.ui.geometry.Offset
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sqrt

/*
 * Physique de la grenouille surfeuse, sans dessin : elle se teste sur la JVM seule. Échelle de la mare : une case vaut
 * environ 12,5 cm (la grenouille, un jouet, mesure 7 cm) ; la pesanteur, 9,81 m/s², y vaut donc 78,5 cases/s².
 */

/** Pesanteur, en cases par seconde au carré. */
internal const val GRAVITY = 78.5f

private fun smoothStep(x: Float) = x * x * (3f - 2f * x)

/**
 * Course d'une planche de surf, en temps et en distance relatifs (0 à 1 chacun), intégrée une fois pour toutes
 * (Euler semi-implicite, 400 pas) :
 * 1. la vague du nénuphar qui coule pousse la planche : une force qui monte en douceur puis retombe ; l'eau freine ;
 * 2. lancée, la planche plane : seule la traînée la freine, proportionnelle au carré de sa vitesse ;
 * 3. sous 40 % de sa vitesse de pointe, elle « décroche » : elle s'enfonce et la traînée de forme, bien plus forte et
 *    proportionnelle à la vitesse, l'arrête vite, mais sans à-coup (la vitesse s'éteint en exponentielle).
 * La course est ensuite mise à l'échelle pour s'arrêter au bout du trajet.
 */
internal object SurfRide {
    private const val N = 400
    private const val PUSH_END = 0.32f
    private val dist = FloatArray(N + 1)
    private val vel = FloatArray(N + 1)
    private val plane = FloatArray(N + 1)

    /** Vitesse de pointe (distance relative par durée de la course). */
    val topSpeed: Float

    /** Instant (relatif) où la planche décroche : elle s'enfonce, ralentit net et pousse une petite vague. */
    val dropOff: Float

    init {
        val dt = 1f / N
        var s = 0f
        var v = 0f
        var peak = 0f
        val off = FloatArray(N + 1)
        for (i in 0 until N) {
            val t = i * dt
            val push = 12f * smoothStep(span(t, 0f, 0.06f)) * (1f - smoothStep(span(t, PUSH_END - 0.08f, PUSH_END)))
            peak = max(peak, v)
            val o = if (t < PUSH_END) 0f else 1f / (1f + exp((v - 0.4f * peak) / (0.06f * peak)))
            val a = push - 0.9f * v * v - 16f * v * o
            v = max(0f, v + a * dt)
            s += v * dt
            dist[i + 1] = s
            vel[i + 1] = v
            off[i + 1] = o
        }
        var top = 0f
        for (i in 0..N) {
            dist[i] /= s
            vel[i] /= s
            top = max(top, vel[i])
        }
        topSpeed = top
        // Elle plane quand elle va assez vite, jusqu'au décrochage.
        var drop = 1f
        for (i in 0..N) {
            plane[i] = smoothStep((vel[i] / (0.45f * top)).coerceIn(0f, 1f)) * (1f - off[i])
            if (drop == 1f && i * dt > PUSH_END && plane[i] < 0.5f) drop = i * dt
        }
        dropOff = drop
    }

    private fun at(a: FloatArray, t: Float): Float {
        val x = t.coerceIn(0f, 1f) * N
        val i = x.toInt().coerceAtMost(N - 1)
        return a[i] + (a[i + 1] - a[i]) * (x - i)
    }

    /** Distance parcourue (0 à 1) à l'instant relatif [t] ; 0 avant le départ, 1 après l'arrivée. */
    fun distance(t: Float) = at(dist, t)

    /** Vitesse (distance relative par durée de la course) ; nulle avant le départ et après l'arrivée. */
    fun speed(t: Float) = if (t <= 0f || t >= 1f) 0f else at(vel, t)

    /** Elle plane (0 : posée dans l'eau, 1 : sur l'eau, lancée). */
    fun planing(t: Float) = if (t <= 0f || t >= 1f) 0f else at(plane, t)
}

/** Angle ramené entre −π et π. */
internal fun wrapPi(a: Float): Float {
    val tau = 2f * PI.toFloat()
    var x = a % tau
    if (x > PI.toFloat()) x -= tau
    if (x < -PI.toFloat()) x += tau
    return x
}

/**
 * Cap de la planche (radians, à l'écran) après [seconds] secondes : elle part du cap [start] et pivote vers la direction
 * voulue ([target], fonction du temps en secondes) comme un ressort amorti critique, toujours par le plus court
 * chemin : le coup de pied de la grenouille au départ, puis l'eau (la dérive) qui la garde dans l'axe de sa course.
 * [omega] : raideur (rad/s) ; pour un demi-tour, environ 95 % du chemin en 0,2 s.
 */
internal inline fun boardYaw(start: Float, seconds: Float, omega: Float = 24f, target: (Float) -> Float): Float {
    if (seconds <= 0f) return start
    val steps = max(1, (seconds / 0.005f).toInt())
    val dt = seconds / steps
    var th = start
    var w = 0f
    for (i in 0 until steps) {
        val err = wrapPi(target(i * dt) - th)
        w += (omega * omega * err - 2f * omega * w) * dt
        th += w * dt
    }
    return th
}

/** Écrasement vertical de la planche, vue de biais posée sur l'eau (comme les ronds d'eau autour des personnages). */
internal const val BOARD_TILT = 0.6f

/** Distance à l'écran du centre de la planche à son nez (ou son arrière) quand elle pointe dans la direction [dir]. */
internal fun boardReach(dir: Offset, half: Float): Float {
    val y = dir.y / BOARD_TILT
    return half / sqrt(dir.x * dir.x + y * y)
}
