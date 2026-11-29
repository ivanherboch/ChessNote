package com.ivanherboch.chessduck.feature

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * L'eau de la mare qui bouge : ondes, écume du plongeon, clapotis contre les nénuphars. Dessiné sous les nénuphars,
 * qui cachent l'eau qu'ils recouvrent. La lumière vient d'en haut à gauche, comme sur les feuilles.
 */

private const val TAU = 2f * PI.toFloat()

/** Direction de la lumière, à l'écran (y vers le bas). */
private val LIGHT = atan2(-0.9f, -0.45f)
private val TO_LIGHT = Offset(cos(LIGHT), sin(LIGHT))

/** Points d'un anneau de vague, et teintes réparties sur son pourtour. */
private const val RING_POINTS = 72
private const val RING_STOPS = 24

/**
 * Anneau de crête de rayon [r] (px) autour de [c], pas tout à fait rond : un peu ovale et bosselé près du point
 * d'impact ([wobble], px), de plus en plus rond en s'éloignant ; ses bosses glissent doucement avec le temps.
 */
private fun ripplePath(c: Offset, r: Float, wobble: Float, seed: Int, k: Int, age: Float): Path = Path().apply {
    val p1 = noise(seed, 41) * TAU + 0.5f * noise(k, 43)
    val p2 = noise(seed, 47) * TAU + 0.8f * age
    val p3 = noise(seed, 53) * TAU - 1.3f * age
    for (j in 0 until RING_POINTS) {
        val th = j * TAU / RING_POINTS
        val rr = r + wobble * (sin(2f * th + p1) + 0.6f * sin(3f * th + p2) + 0.3f * sin(5f * th + p3))
        val x = c.x + cos(th) * rr
        val y = c.y + sin(th) * rr
        if (j == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

/**
 * Teinte d'un anneau de crête : [color] à l'opacité [alpha], plus vive face à la lumière et à l'opposé (les deux pentes
 * de la vague qui la renvoient), plus terne sur les flancs, et par plaques irrégulières — avec des trous — qui
 * glissent le long de l'anneau, comme les reflets sur une vraie mare.
 */
private fun ringBrush(color: Color, center: Offset, alpha: Float, seed: Int, age: Float): Brush {
    val p1 = noise(seed, 31) * TAU
    val p2 = noise(seed, 37) * TAU
    val stops = Array(RING_STOPS + 1) { j ->
        val th = j * TAU / RING_STOPS
        val facing = abs(cos(th - LIGHT))
        val patch = (0.65f + 0.45f * sin(3f * th + p1 + 0.7f * age) + 0.3f * sin(5f * th + p2 - 1.1f * age)).coerceIn(0f, 1f)
        j.toFloat() / RING_STOPS to color.copy(alpha = (alpha * (0.3f + 0.7f * facing) * patch).coerceIn(0f, 1f))
    }
    return Brush.sweepGradient(*stops, center = center)
}

/**
 * Une onde ([PondWave]) : chaque crête est un anneau irrégulier, avec un liseré clair décalé vers la lumière et une
 * ombre décalée de l'autre côté (la pente éclairée est dehors côté lumière, dedans à l'opposé, comme sur une vraie
 * vague), sur une bande diffuse plus claire ; entre deux crêtes, le creux est une bande sombre. Plus l'onde s'éloigne,
 * plus elle est fine et pâle.
 */
internal fun DrawScope.drawPondWave(w: PondWave, cell: Float) {
    val root = sqrt(w.scale)
    val band = Stroke(w.length * cell * 0.42f)
    w.forEachCrest { k, d, a ->
        val strong = min(1f, a * 2.4f)
        val wobble = cell * 0.05f * w.scale * w.scale / (1f + 0.8f * d)
        val path = ripplePath(w.center, d * cell, wobble, w.seed, k, w.age)
        val line = cell * (0.01f + 0.028f * strong) * root
        val off = TO_LIGHT * (cell * (0.006f + 0.02f * strong) * root)
        val seed = w.seed * 31 + k
        drawPath(ripplePath(w.center, (d + w.length * 0.5f) * cell, wobble, w.seed, k, w.age), PondColors.rippleShade, alpha = 0.2f * strong, style = band)
        drawPath(path, Color.White, alpha = 0.13f * strong, style = band)
        translate(-off.x, -off.y) {
            drawPath(path, ringBrush(PondColors.rippleShade, w.center, 0.65f * strong, seed + 7, w.age), style = Stroke(line * 1.8f))
        }
        translate(off.x, off.y) {
            drawPath(path, ringBrush(Color.White, w.center, 1.25f * strong, seed, w.age), style = Stroke(line, cap = StrokeCap.Round))
        }
    }
}

/**
 * Écume du plongeon, [age] secondes après : un creux sombre au point d'impact, vite refermé, puis une couronne de
 * bulles blanches irrégulière qui s'élargit en suivant la première vague et se défait, quelques bulles au milieu.
 */
internal fun DrawScope.drawPloufFoam(c: Offset, age: Float, cell: Float) {
    val hole = 1f - span(age, 0f, 0.35f)
    if (hole > 0f) {
        val r = cell * (0.4f + 0.25f * span(age, 0f, 0.35f))
        drawCircle(Brush.radialGradient(listOf(PondColors.rippleShade.copy(alpha = 0.55f * hole), Color.Transparent), c, r), r, c)
    }
    val k = span(age, 0f, 1.1f)
    if (k >= 1f) return
    val fade = (1f - k) * (1f - k)
    val ring = cell * (0.3f + 0.55f * (1f - exp(-age / 0.3f)))
    for (i in 0 until 28) {
        val a = (i + 0.8f * noise(i, 61)) * TAU / 28
        val rr = ring * (0.82f + 0.36f * noise(i, 62))
        val size = cell * (0.016f + 0.03f * noise(i, 63)) * (1f - 0.55f * k)
        drawCircle(Color.White, size, c + Offset(cos(a) * rr, sin(a) * rr), alpha = 0.85f * fade)
    }
    for (i in 0 until 12) {
        val a = noise(i, 64) * TAU
        val rr = ring * 0.75f * noise(i, 65)
        drawCircle(Color.White, cell * (0.01f + 0.016f * noise(i, 66)), c + Offset(cos(a) * rr, sin(a) * rr), alpha = 0.7f * fade, style = Stroke(cell * 0.008f))
    }
}

/**
 * Clapotis contre un nénuphar (centre [c], rayon [r], px) : quand une crête l'atteint, l'eau blanchit le long de son
 * bord, du côté d'où vient l'onde, de plus en plus pâle vers les côtés. Dessiné sous la feuille : seul le liseré qui
 * dépasse se voit.
 */
internal fun DrawScope.drawPadLap(waves: List<PondWave>, c: Offset, r: Float, cell: Float) {
    for (w in waves) {
        if (w.power < 0.15f) continue
        val v = c - w.center
        val edge = (v.getDistance() - r) / cell
        if (edge <= 0f) continue
        val h = w.height(edge)
        if (h < 0.04f) continue
        val toward = atan2(-v.y, -v.x)
        val alpha = min(0.8f, h * 2.6f)
        val stops = Array(LAP_STOPS + 1) { j ->
            val th = j * TAU / LAP_STOPS
            val near = cos(th - toward).coerceAtLeast(0f)
            j.toFloat() / LAP_STOPS to Color.White.copy(alpha = alpha * near * near * near)
        }
        drawCircle(Brush.sweepGradient(*stops, center = c), r * 1.03f, c, style = Stroke(cell * (0.016f + 0.05f * h)))
    }
}

private const val LAP_STOPS = 16

/**
 * Bourrelet d'eau autour du canard qui flotte, dans le rectangle de l'anneau ([tl], [size]) : sa moitié avant (sous la
 * ligne d'eau) ou arrière, en croissant épais au milieu et effilé aux deux bouts.
 */
internal fun waterLip(tl: Offset, size: Size, front: Boolean): Path = Path().apply {
    val outer = Rect(tl, size)
    val innerH = size.height * 0.42f
    val inner = Rect(tl.x, tl.y + (size.height - innerH) / 2f, tl.x + size.width, tl.y + (size.height + innerH) / 2f)
    if (front) {
        arcTo(outer, 0f, 180f, true)
        arcTo(inner, 180f, -180f, false)
    } else {
        arcTo(outer, 180f, 180f, true)
        arcTo(inner, 0f, -180f, false)
    }
    close()
}
