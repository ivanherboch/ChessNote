package com.ivanherboch.chessduck

import com.ivanherboch.chessduck.data.Settings
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.ivanherboch.chessduck.feature.LilyPondState
import com.ivanherboch.chessduck.feature.PondWave
import com.ivanherboch.chessduck.feature.floatDepth
import com.ivanherboch.chessduck.feature.leafCenter
import com.ivanherboch.chessduck.feature.padSway
import com.ivanherboch.chessduck.feature.pondWaves
import com.ivanherboch.chessduck.vm.FakeSettings
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt
import kotlin.math.max
import kotlin.math.abs
import kotlin.math.PI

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
            // Toutes les fleurs sont cueillies : le chapeau devient une couronne.
            assertEquals(LilyPondState.FLOWER_COUNT, s.flowers)
            assertTrue(LilyPondState.verdict(s).contains("couronne"))
        }
    }

    /** Fleurs : tirées au hasard à chaque partie (jamais sous le canard au départ), cueillies en s'y posant. */
    @Test
    fun flowersArePickedOnLanding() {
        for (seed in 0 until 200) {
            val s = LilyPondState.start(kotlin.random.Random(seed))
            assertEquals(LilyPondState.FLOWER_COUNT, java.lang.Long.bitCount(s.flowerMask))
            assertFalse(s.hasFlower(s.duckSq))
            assertEquals(0, s.flowers)
        }
        // Deux parties de suite n'ont pas (forcément) les mêmes fleurs.
        assertTrue((0 until 20).map { LilyPondState.start(kotlin.random.Random(it)).flowerMask }.toSet().size > 1)
        val s = LilyPondState(0, flowerMask = (1L shl 17) or (1L shl 63)) // a1, fleur en b3
        val b3 = s.jumpTo(17)
        assertTrue(b3.hasFlower(17) && b3.flowers == 1)
        val next = b3.jumpTo(b3.legalJumps.first())
        assertEquals(1, next.flowers) // la fleur reste sur le chapeau quand le nénuphar coule
        assertEquals((1L shl 17) or (1L shl 63), next.flowerMask)
        // Fin de partie : le chapeau est annoncé, au singulier comme au pluriel.
        val splash = LilyPondState(0, (1L shl 10) or (1L shl 17), flowerMask = 1L shl 10)
        assertTrue(splash.finished && LilyPondState.verdict(splash).endsWith("Chapeau : 1 fleur !"))
        val two = splash.copy(flowerMask = (1L shl 10) or (1L shl 17))
        assertTrue(LilyPondState.verdict(two).endsWith("Chapeau : 2 fleurs !"))
        assertFalse(LilyPondState.verdict(splash.copy(flowerMask = 1L shl 40)).contains("Chapeau"))
        // Bouquet complet : la grenouille surfeuse chipe les 5 fleurs après le plouf.
        val five = (1L shl 10) or (1L shl 17) or (1L shl 30) or (1L shl 40) or (1L shl 50)
        val robbed = LilyPondState(0, five, 10, true, five)
        assertTrue(robbed.finished && robbed.frogCell == 10 && LilyPondState.verdict(robbed).endsWith("vous a chipé vos 5 fleurs !"))
    }

    /**
     * Chapeau à fleurs sur la rangée du haut : il ne dépasse jamais de la mare (sinon il serait coupé par son bord). Le
     * pire cas est un canard sur la rangée du haut, sa feuille décalée vers le haut : 0,67 case entre ses pieds et le bord
     * (0,64 case de place une fois la marge ôtée), soit 0,865 unité de canard (0,74 case).
     */
    @Test
    fun flowerHatStaysInsideThePond() {
        val ceiling = -(0.67f - 0.03f) / 0.74f
        for (n in 1..5) for (sway in listOf(-2.5f, 0f, 2.5f, 6f)) for (dir in listOf(1f, -1f)) {
            val fall = com.ivanherboch.chessduck.feature.hatFall(n, sway, ceiling, dir)
            val top = com.ivanherboch.chessduck.feature.hatTop(n, sway, fall)
            assertTrue("$n fleurs, balancement $sway, côté $dir : haut $top, plafond $ceiling", top >= ceiling)
            assertTrue(fall * dir >= 0f) // la tour se couche du côté demandé
        }
        // Loin du bord, la tour reste droite.
        for (n in 1..5) assertEquals(0f, com.ivanherboch.chessduck.feature.hatFall(n, 0f, -10f, 1f))
    }

    /**
     * Ondes de la mare : elles s'élargissent en s'affaiblissant, chaque crête traversant le train de vagues ; au plouf,
     * gouttes et fleurs font leurs propres ronds ; à la fin du plouf, plus aucune onde ne berce les nénuphars (rien ne
     * reste figé en pleine vague), seul le canard qui flotte fait encore onduler l'eau, doucement.
     */
    @Test
    fun pondWavesSpreadThenSettle() {
        val early = PondWave(Offset.Zero, 0.2f, 1f)
        val late = PondWave(Offset.Zero, 1f, 1f)
        assertTrue(late.group > early.group && late.length > early.length)
        assertTrue(late.amplitude(late.group) < early.amplitude(early.group))
        // Une crête va plus vite que le train : elle le traverse, de l'arrière vers l'avant.
        assertTrue(early.speed > early.group / early.age)
        var crests = 0
        late.forEachCrest { _, d, a -> crests++; assertTrue(d > 0f && a > 0f) }
        assertTrue("$crests crêtes", crests in 3..9)

        val cell = 100f
        val area = Size(800f, 800f)
        // Canard sur d4, tous ses sauts coulés : c'est le plouf ; deux fleurs au chapeau.
        val sunk = listOf(44, 37, 21, 12, 10, 17, 33, 42).fold(0L) { m, q -> m or (1L shl q) }
        val g = LilyPondState(27, sunk, lastFrom = 44, flowerMask = (1L shl 10) or (1L shl 21) or (1L shl 63))
        assertTrue(g.finished && !g.wonAll && g.flowers == 2)
        assertTrue(pondWaves(g, cell, area, sink = 1f, e = 0.2f).isEmpty()) // pas encore plongé
        val mid = pondWaves(g, cell, area, sink = 1f, e = 0.75f)
        assertTrue(mid.size > 3 && mid.first().power > 0.5f)
        assertTrue(mid.any { it.seed >= 200 }) // les fleurs retombées
        assertTrue(padSway(mid, leafCenter(28, cell), cell) != null) // e4, juste à côté : bercé
        for (e in listOf(0.999f, 1f)) {
            val end = pondWaves(g, cell, area, sink = 1f, e = e)
            assertTrue(end.all { it.power < 0.001f })
        }
        assertNull(padSway(pondWaves(g, cell, area, sink = 1f, e = 1f), leafCenter(28, cell), cell))
        // Le canard qui flotte : une onde douce part de lui chaque fois qu'il s'enfonce (au plus bas à mi-balancement).
        assertEquals(1f, floatDepth(0.5f), 1e-6f)
        assertEquals(0f, floatDepth(0f), 1e-6f)
        val low = pondWaves(g, cell, area, sink = 1f, e = 1f, bob = 0.5f).single()
        assertTrue(low.age < 0.3f && low.power < 0.6f) // elle vient de partir, quand il touche le fond
        val high = pondWaves(g, cell, area, sink = 1f, e = 1f, bob = 0.9f)
        assertTrue(high.isEmpty() || high.single().age > 1f) // au plus haut : la précédente s'est éloignée
        assertTrue(pondWaves(g, cell, area, sink = 1f, e = 0.5f, bob = 0.5f).none { it.seed == 300 }) // pas pendant la remontée
        // Feuille quittée qui coule : son onde s'éteint avec elle.
        val jump = LilyPondState(37, 1L shl 27, lastFrom = 27)
        assertTrue(pondWaves(jump, cell, area, sink = 0.4f, e = -1f).size == 1)
        assertTrue(pondWaves(jump, cell, area, sink = 1f, e = -1f).isEmpty())
    }

    /**
     * Physique de la planche de surf : elle part arrêtée, accélère poussée par la vague, plane, décroche puis s'arrête au
     * bout du trajet sans à-coup ; ses accélérations restent celles d'un vrai surf (moins de 1,2 g) ; elle pivote vers sa
     * route par le plus court chemin ; vue de biais, elle paraît plus courte quand elle pointe vers le haut de l'écran.
     */
    @Test
    fun surfRideFollowsPhysics() {
        val ride = com.ivanherboch.chessduck.feature.SurfRide
        assertEquals(0f, ride.distance(0f), 1e-6f)
        assertEquals(1f, ride.distance(1f), 1e-6f)
        var last = 0f
        for (i in 1..100) { val d = ride.distance(i / 100f); assertTrue(d >= last); last = d }
        assertEquals(0f, ride.speed(0f), 1e-6f)
        assertTrue(ride.speed(0.98f) < 0.02f * ride.topSpeed) // à l'arrivée, elle est presque arrêtée
        assertTrue(ride.planing(0.2f) > 0.5f && ride.planing(0.95f) < 0.1f)
        assertTrue(ride.dropOff in 0.5f..0.9f)
        // Accélération la plus forte sur un saut de cavalier (√5 cases) parcouru en 0,675 s : entre 0,2 g et 1,2 g.
        val d = sqrt(5f); val t = 0.675f; val h = 0.005f
        var peak = 0f
        var x = h
        while (x < 1f - h) {
            val a = (ride.distance(x + h) - 2f * ride.distance(x) + ride.distance(x - h)) / (h * h) * d / (t * t)
            peak = max(peak, abs(a)); x += h
        }
        assertTrue("pic à ${peak / com.ivanherboch.chessduck.feature.GRAVITY} g", peak in 0.2f * com.ivanherboch.chessduck.feature.GRAVITY..1.2f * com.ivanherboch.chessduck.feature.GRAVITY)
        // Pivot : vers une cible fixe, presque atteinte en 0,3 s ; de 170° à −170°, il passe par 180° (20°, pas 340°).
        val yaw = com.ivanherboch.chessduck.feature.boardYaw(0f, 0.3f) { (PI / 2).toFloat() }
        assertEquals((PI / 2).toFloat(), yaw, 0.05f)
        val from = Math.toRadians(170.0).toFloat()
        val turned = com.ivanherboch.chessduck.feature.boardYaw(from, 0.5f) { Math.toRadians(-170.0).toFloat() }
        assertEquals(Math.toRadians(190.0).toFloat(), turned, 0.05f)
        // Vue de biais : horizontale, elle a toute sa longueur ; verticale, elle est raccourcie.
        assertEquals(1f, com.ivanherboch.chessduck.feature.boardReach(Offset(1f, 0f), 1f), 1e-5f)
        assertEquals(com.ivanherboch.chessduck.feature.BOARD_TILT, com.ivanherboch.chessduck.feature.boardReach(Offset(0f, 1f), 1f), 1e-5f)
    }

    /** Grenouille surfeuse : elle arrive avec la 5e fleur, puis suit le canard dans la case d'eau qu'il vient de quitter. */
    @Test
    fun theFrogFollowsOnceTheBouquetIsComplete() {
        var s = LilyPondState(0, flowerMask = 0L)
        val path = mutableListOf<Int>()
        // Un parcours quelconque : on fleurit les 5 premières cases atteintes.
        repeat(8) { s = s.jumpTo(s.legalJumps.first()); path += s.duckSq }
        s = LilyPondState(0, flowerMask = path.take(5).fold(0L) { m, q -> m or (1L shl q) })
        for ((i, q) in path.withIndex()) {
            val before = s
            s = s.jumpTo(q)
            if (i < 4) assertEquals(-1, s.frogCell)
            else {
                assertEquals(before.duckSq, s.frogCell) // la case que le canard vient de quitter
                assertTrue(s.isSunk(s.frogCell)) // c'est de l'eau
            }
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
