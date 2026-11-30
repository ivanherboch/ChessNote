package com.ivanherboch.chessduck.feature

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.ivanherboch.chessduck.chess.fileOf
import com.ivanherboch.chessduck.chess.rankOf
import kotlin.random.Random

/**
 * La mare aux 64 nénuphars : un canard saute de nénuphar en nénuphar en L, comme le cavalier ; chaque nénuphar
 * quitté coule. But : en visiter le plus possible (64 : le tour du cavalier). Aucune annulation : chaque saut compte.
 *
 * Cases numérotées comme l'échiquier : [sq] = rangée × 8 + colonne (a1 = 0, h8 = 63).
 * [sunkMask] : bit [sq] à 1 pour un nénuphar coulé. [lastFrom] : nénuphar quitté au dernier saut (il coule à l'écran).
 * [flowerMask] : les nénuphars à fleur ; en s'y posant, le canard cueille la fleur et la met sur son chapeau.
 */
@Immutable
data class LilyPondState(
    val duckSq: Int,
    val sunkMask: Long = 0L,
    val lastFrom: Int = -1,
    val facingRight: Boolean = true,
    val flowerMask: Long = DEFAULT_FLOWERS,
) {
    /** Nénuphars visités, celui du départ compris (1 à 64). */
    val visitedCount: Int get() = java.lang.Long.bitCount(sunkMask) + 1

    /** Nénuphars encore à flot à portée d'un saut en L. */
    val legalJumps: List<Int> get() = jumpsFrom(duckSq).filter { !isSunk(it) }

    /** Plus aucun saut possible : la partie est finie (« Plouf ! », ou tour parfait). */
    val finished: Boolean get() = legalJumps.isEmpty()

    /** Les 64 nénuphars visités : le tour du cavalier. */
    val wonAll: Boolean get() = visitedCount == 64

    fun isSunk(sq: Int): Boolean = ((sunkMask ushr sq) and 1L) == 1L

    /** Le nénuphar [sq] porte une fleur (ou en portait une, si le canard l'a déjà cueillie). */
    fun hasFlower(sq: Int): Boolean = ((flowerMask ushr sq) and 1L) == 1L

    /** Fleurs sur le chapeau du canard : les nénuphars à fleur où il s'est posé (le départ n'en porte jamais). */
    val flowers: Int get() = java.lang.Long.bitCount((sunkMask or (1L shl duckSq)) and flowerMask)

    /**
     * Case de la grenouille surfeuse, ou −1 : elle arrive avec la dernière fleur du chapeau, puis suit le canard un saut
     * derrière lui, dans la case d'eau qu'il vient de quitter.
     */
    val frogCell: Int get() = if (flowers == FLOWER_COUNT && lastFrom >= 0) lastFrom else -1

    /** Saut vers [to] : le nénuphar quitté coule, le canard se tourne dans le sens du saut. Saut impossible : inchangé. */
    fun jumpTo(to: Int): LilyPondState {
        if (to !in legalJumps) return this
        val dx = fileOf(to) - fileOf(duckSq)
        return copy(duckSq = to, sunkMask = sunkMask or (1L shl duckSq), lastFrom = duckSq, facingRight = if (dx == 0) facingRight else dx > 0)
    }

    companion object {
        private val L = listOf(1 to 2, 2 to 1, 2 to -1, 1 to -2, -1 to -2, -2 to -1, -2 to 1, -1 to 2)

        /** Les cases à un saut de cavalier de [sq], sur la mare. */
        fun jumpsFrom(sq: Int): List<Int> {
            val f = fileOf(sq)
            val r = rankOf(sq)
            return L.mapNotNull { (df, dr) ->
                val nf = f + df
                val nr = r + dr
                if (nf in 0..7 && nr in 0..7) nr * 8 + nf else null
            }
        }

        /** Nombre de nénuphars à fleur dans la mare. */
        const val FLOWER_COUNT = 5

        /** Fleurs d'une partie restaurée d'une version qui ne les tirait pas au sort (b2, e3, h4, c6, f7). */
        const val DEFAULT_FLOWERS = (1L shl 9) or (1L shl 20) or (1L shl 31) or (1L shl 42) or (1L shl 53)

        /** Nouvelle partie : le canard part d'un nénuphar au hasard ; [FLOWER_COUNT] fleurs ailleurs, au hasard aussi. */
        fun start(random: Random = Random.Default): LilyPondState {
            val duck = random.nextInt(64)
            var flowers = 0L
            while (java.lang.Long.bitCount(flowers) < FLOWER_COUNT) {
                val sq = random.nextInt(64)
                if (sq != duck) flowers = flowers or (1L shl sq)
            }
            return LilyPondState(duck, flowerMask = flowers)
        }

        /** Rang ludique d'une partie finie selon le nombre de nénuphars visités. */
        fun rank(visited: Int): String = when {
            visited >= 64 -> "Roi des 64 Nénuphars — Tour parfait !"
            visited >= 55 -> "Grand Amiral Palmé"
            visited >= 40 -> "Prince de la Mare"
            visited >= 20 -> "Apprenti Colvert"
            else -> "Barbotage joyeux"
        }

        /** Message de fin de partie (le chapeau à fleurs compris). */
        fun verdict(s: LilyPondState): String =
            if (s.wonAll) "Les 64 nénuphars ! ${rank(64)} Les ${s.flowers} fleurs du chapeau deviennent une couronne."
            else "Plouf ! Plus aucun nénuphar à portée d'ailes… ${s.visitedCount} sur 64 : ${rank(s.visitedCount)}." + when (s.flowers) {
                0 -> ""
                FLOWER_COUNT -> " La grenouille surfeuse vous a chipé vos $FLOWER_COUNT fleurs !"
                1 -> " Chapeau : 1 fleur !"
                else -> " Chapeau : ${s.flowers} fleurs !"
            }
    }
}

/** Couleurs de la mare et de son décor, communes aux thèmes Jour et Nuit (la mare a sa propre lumière, façon mode enfant). */
object PondColors {
    val waterDeep = Color(0xFF0B5560)
    val waterLight = Color(0xFF178A93)
    val waterCheck = Color(0x16FFFFFF)
    val leafLight = Color(0xFF9BE07A)
    val leafLight2 = Color(0xFF7FD45E)
    val leafMid = Color(0xFF4FAE3C)
    val leafDark = Color(0xFF2E7D2A)
    val leafRim = Color(0x992A6B22)
    val leafVein = Color(0x2EFFFFFF)
    val shadow = Color(0x33000000)
    /** Halo des nénuphars atteignables : doré clair, nettement visible sur l'eau (≥ 3:1, ContrastTest). */
    val halo = Color(0xFFFFE08A)
    val ripple = Color(0xCCE6FFFF)
    /** Ombre des vaguelettes : la pente de la vague tournée vers l'ombre, et le creux sombre du plongeon. */
    val rippleShade = Color(0xFF053A43)
    // Fleurs de nénuphar : pétales blancs au cœur, rose de plus en plus vif vers la pointe, cœur doré.
    val lotusPink = Color(0xFFF7A8C4)
    val lotusWhite = Color(0xFFFFF7FB)
    val lotusLight = Color(0xFFFFD6E5)
    val lotusDeep = Color(0xFFEC5E98)
    val lotusEdge = Color(0x8CC23A78)
    val lotusHeart = Color(0xFFFFE27A)
    val lotusHeartDeep = Color(0xFFF5A623)
    val lotusStamen = Color(0xFFD98E04)
    // Grenouille surfeuse (jouet en vinyle tout rond).
    val frogLight = Color(0xFFA6E36F)
    val frogMid = Color(0xFF5BBF3C)
    val frogDark = Color(0xFF2F8A2A)
    val frogBelly = Color(0xFFF7F9DC)
    val frogBellyShade = Color(0xFFDCE8A8)
    val frogInk = Color(0xFF1E4A1C)
    val frogMouth = Color(0xFF7A1F2E)
    val frogTongue = Color(0xFFFF8A9A)
    // Planche de surf : pont crème, bords (rails) et bandes corail bien visibles sur l'eau, latte centrale en bois,
    // pad antidérapant à l'arrière, contour sombre.
    val boardDeck = Color(0xFFFFF7E8)
    val boardDeckShade = Color(0xFFEFD9B4)
    val boardRail = Color(0xFFFF6A3D)
    val boardEdge = Color(0xFF7C2F14)
    val boardStringer = Color(0xFFB8854A)
    val boardPad = Color(0xFF2E4950)
    val boardPadGroove = Color(0xFF5D8089)
    // Vague du surf : face turquoise lumineuse, écume teintée d'eau dans la crête.
    val surfWave = Color(0xFF45CCD3)
    val surfFoam = Color(0xFFCFF6F7)
    val gold = Color(0xFFFFC83D)
    // « Plouf ! » : gerbe d'eau, gouttes de sueur, et le mot dans sa bulle (bleu du mode enfant, ≥ 4,5:1 sur blanc).
    val spray = Color(0xFFBDEFF5)
    val splashLight = Color(0xFF7DD3FC)
    val splashEdge = Color(0xFF38BDF8)
    val splashInk = Color(0xFF0369A1)
    /** Contour de la couronne du tour parfait. */
    val duckEdge = Color(0xFFD99A00)
    val eye = Color(0xFF1B1F2A)
    val cheek = Color(0x59FF8FA3)
    // Décor (inspiré du mode enfant) : ciel, nuages, herbe autour de la mare, cartes blanches bordées de couleur.
    val skyTop = Color(0xFFB3E3FF)
    val skyBottom = Color(0xFFEBF6FF)
    val cloud = Color(0xD9FFFFFF)
    val ink = Color(0xFF1F3B57)
    val inkSoft = Color(0xFF4A6785)
    val bubbleEdge = Color(0xFF9CC9F0)
    val grass = Color(0xFF7ED957)
    val grassDark = Color(0xFF3E9B2A)
    val scoreEdge = Color(0xFF6CCB3A)
    val recordEdge = Color(0xFFF2B705)
    val recordFill = Color(0xFFFFF1C2)
    val recordInk = Color(0xFF7A4F00)
}
