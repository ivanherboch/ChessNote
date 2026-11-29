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
 */
@Immutable
data class LilyPondState(val duckSq: Int, val sunkMask: Long = 0L, val lastFrom: Int = -1, val facingRight: Boolean = true) {
    /** Nénuphars visités, celui du départ compris (1 à 64). */
    val visitedCount: Int get() = java.lang.Long.bitCount(sunkMask) + 1

    /** Nénuphars encore à flot à portée d'un saut en L. */
    val legalJumps: List<Int> get() = jumpsFrom(duckSq).filter { !isSunk(it) }

    /** Plus aucun saut possible : la partie est finie (« Plouf ! », ou tour parfait). */
    val finished: Boolean get() = legalJumps.isEmpty()

    /** Les 64 nénuphars visités : le tour du cavalier. */
    val wonAll: Boolean get() = visitedCount == 64

    fun isSunk(sq: Int): Boolean = ((sunkMask ushr sq) and 1L) == 1L

    /** Saut vers [to] : le nénuphar quitté coule, le canard se tourne dans le sens du saut. Saut impossible : inchangé. */
    fun jumpTo(to: Int): LilyPondState {
        if (to !in legalJumps) return this
        val dx = fileOf(to) - fileOf(duckSq)
        return LilyPondState(to, sunkMask or (1L shl duckSq), duckSq, if (dx == 0) facingRight else dx > 0)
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

        /** Nouvelle partie : le canard part d'un nénuphar au hasard. */
        fun start(random: Random = Random.Default) = LilyPondState(random.nextInt(64))

        /** Rang ludique d'une partie finie selon le nombre de nénuphars visités. */
        fun rank(visited: Int): String = when {
            visited >= 64 -> "Roi des 64 Nénuphars — Tour parfait !"
            visited >= 55 -> "Grand Amiral Palmé"
            visited >= 40 -> "Prince de la Mare"
            visited >= 20 -> "Apprenti Colvert"
            else -> "Barbotage joyeux"
        }

        /** Message de fin de partie. */
        fun verdict(s: LilyPondState): String =
            if (s.wonAll) "Les 64 nénuphars ! ${rank(64)}"
            else "Plouf ! Plus aucun nénuphar à portée d'ailes… ${s.visitedCount} sur 64 : ${rank(s.visitedCount)}."
    }
}

/** Couleurs de la mare, communes aux thèmes Jour et Nuit (la mare a sa propre lumière). */
object PondColors {
    val waterDeep = Color(0xFF0B4A52)
    val waterLight = Color(0xFF14707A)
    val waterCheck = Color(0x14FFFFFF)
    val leafDark = Color(0xFF2F7D32)
    val leafLight = Color(0xFF7CC958)
    val leafVein = Color(0x552E5E1E)
    val shadow = Color(0x33000000)
    /** Halo des nénuphars atteignables : doré clair, nettement visible sur l'eau (≥ 3:1, ContrastTest). */
    val halo = Color(0xFFFFE08A)
    val ripple = Color(0xCCE6FFFF)
    val lotusPink = Color(0xFFF7A8C4)
    val lotusWhite = Color(0xFFFFF7FB)
    val gold = Color(0xFFFFC83D)
}
