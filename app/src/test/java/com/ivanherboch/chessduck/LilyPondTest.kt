package com.ivanherboch.chessduck

import com.ivanherboch.chessduck.data.Settings
import com.ivanherboch.chessduck.feature.LilyPondState
import com.ivanherboch.chessduck.vm.FakeSettings
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** La mare aux 64 nénuphars : sauts en L, nénuphars qui coulent pour de bon, chute à l'eau et tour parfait. */
class LilyPondTest {
    @Test
    fun startAndJumps() {
        val s = LilyPondState(0) // a1
        assertEquals(1, s.visitedCount)
        assertEquals(setOf(10, 17), s.legalJumps.toSet()) // c2 et b3
        assertSame(s, s.jumpTo(1)) // b1 : pas un saut en L
        assertSame(s, s.jumpTo(0))
        val n = s.jumpTo(17)
        assertTrue(n.duckSq == 17 && n.isSunk(0) && n.lastFrom == 0 && n.visitedCount == 2 && n.facingRight)
        // Le nénuphar quitté a coulé : impossible d'y revenir.
        assertFalse(0 in n.legalJumps)
        assertSame(n, n.jumpTo(0))
        // Saut vers la gauche : le canard se retourne.
        assertFalse(n.jumpTo(32).facingRight) // b3 → a5
    }

    @Test
    fun noLilyLeftMeansSplash() {
        // Canard en a1, c2 et b3 coulés : plus aucune issue.
        val s = LilyPondState(0, (1L shl 10) or (1L shl 17))
        assertTrue(s.finished && !s.wonAll)
        assertEquals(3, s.visitedCount)
        assertTrue(LilyPondState.verdict(s).startsWith("Plouf !"))
        assertEquals("Barbotage joyeux", LilyPondState.rank(19))
        assertEquals("Apprenti Colvert", LilyPondState.rank(20))
        assertEquals("Prince de la Mare", LilyPondState.rank(40))
        assertEquals("Grand Amiral Palmé", LilyPondState.rank(63))
    }

    /** Tour du cavalier : les 64 nénuphars visités, la partie se termine en tour parfait. */
    @Test
    fun aFullKnightTourWinsEverything() {
        // Recherche en profondeur, en essayant d'abord le nénuphar qui laisse le moins d'issues (Warnsdorff).
        fun tour(s: LilyPondState): LilyPondState? {
            if (s.wonAll) return s
            for (to in s.legalJumps.sortedBy { s.jumpTo(it).legalJumps.size }) tour(s.jumpTo(to))?.let { return it }
            return null
        }
        for (start in listOf(0, 27, 63)) {
            val s = tour(LilyPondState(start))!!
            assertTrue("départ $start : ${s.visitedCount}", s.wonAll && s.finished)
            assertEquals(-1L, s.sunkMask or (1L shl s.duckSq)) // tout a coulé, sauf le nénuphar du canard
            assertTrue(LilyPondState.verdict(s).contains("Tour parfait"))
        }
    }

    @Test
    fun recordOnlyGoesUp() = runBlocking {
        val prefs = FakeSettings(Settings())
        prefs.setLilyBest(12)
        prefs.setLilyBest(7)
        assertEquals(12, prefs.flow.value.lilyBest)
        prefs.setLilyBest(30)
        assertEquals(30, prefs.flow.value.lilyBest)
    }
}
