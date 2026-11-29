package com.ivanherboch.chessduck.feature

import androidx.compose.ui.geometry.Offset
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/*
 * Géométrie du chapeau à fleurs du canard, sans aucun dessin : elle se teste sur la JVM seule. Les unités sont celles
 * du canard (sa hauteur de référence), origine sous ses pieds, y négatif vers le haut, canard tourné vers la gauche.
 */

/** Vecteur [v] tourné de [degrees] dans le sens horaire de l'écran (comme `rotate` du dessin). */
internal fun turn(v: Offset, degrees: Float): Offset {
    val r = degrees * PI.toFloat() / 180f
    val c = cos(r)
    val s = sin(r)
    return Offset(v.x * c - v.y * s, v.x * s + v.y * c)
}

// Chapeau à fleurs, en unités du canard (tourné vers la gauche) : centre et rayon de la tête du canard (cercle ajusté
// sur la tête de la pose standard, pond_duck_standard.webp ; la base du chapeau est sur le haut de la tête), taille et
// pas des fleurs.
internal val HEAD = Offset(-0.1051f, -0.6504f)
internal const val HAT_LIFT = 0.2602f
internal const val HAT_FLOWER = 0.42f
internal const val HAT_STEP = 0.24f

/** Pétales de la fleur de profil (angle, longueur), pour mesurer la hauteur du chapeau (voir [drawLotusSide]). */
internal val SIDE_PETALS = floatArrayOf(-72f, 0.62f, 72f, 0.62f, -46f, 0.84f, 46f, 0.84f, -20f, 0.88f, 20f, 0.88f, 0f, 1f)

/**
 * Parcourt les fleurs du chapeau, de la tête vers le haut : base et inclinaison (degrés) de chacune, en unités du canard.
 * [fall] couche la tour : sa base glisse sur l'arrondi de la tête et toutes les fleurs penchent d'autant ; [sway] :
 * chaque fleur penche un peu plus que celle du dessous, si bien que la tour se courbe et se dandine.
 */
internal inline fun forEachHatFlower(n: Int, sway: Float, fall: Float, action: (i: Int, base: Offset, angle: Float) -> Unit) {
    var p = HEAD + turn(Offset(0f, -HAT_LIFT), fall)
    var angle = fall + sway * 0.5f
    for (i in 0 until n) {
        action(i, p, angle)
        p += turn(Offset(if (i % 2 == 0) 0.025f else -0.025f, -HAT_STEP), angle)
        angle += sway
    }
}

/** Base de la fleur [i] du chapeau, en unités du canard. */
internal fun hatFlowerBase(i: Int, n: Int, sway: Float, fall: Float): Offset {
    var base = HEAD
    forEachHatFlower(n, sway, fall) { k, b, _ -> if (k == i) base = b }
    return base
}

/** Point le plus haut du chapeau (ordonnée en unités du canard, négative vers le haut), pointes des pétales comprises. */
internal fun hatTop(n: Int, sway: Float, fall: Float): Float {
    var top = 0f
    forEachHatFlower(n, sway, fall) { _, base, angle ->
        var k = 0
        while (k < SIDE_PETALS.size) {
            val a = (angle + SIDE_PETALS[k]) * PI.toFloat() / 180f
            top = min(top, base.y - cos(a) * SIDE_PETALS[k + 1] * HAT_FLOWER)
            k += 2
        }
    }
    return top
}

/**
 * Le chapeau ne sort jamais de la mare : s'il dépasserait [ceiling] (haut de la mare, en unités du canard sous ses
 * pieds), la tour penche du côté [dir] (+1 : vers la queue, −1 : vers le bec) juste ce qu'il faut ; tout en haut, elle
 * glisse derrière la tête et se couche le long du dos. Renvoie l'inclinaison à donner (degrés, avec son signe).
 */
internal fun hatFall(n: Int, sway: Float, ceiling: Float, dir: Float): Float {
    if (n == 0) return 0f
    var f = 0f
    while (f < 130f) {
        if (hatTop(n, sway, f * dir) >= ceiling) return f * dir
        f += 4f
    }
    return 130f * dir
}
