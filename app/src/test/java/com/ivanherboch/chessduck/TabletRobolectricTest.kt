package com.ivanherboch.chessduck

import androidx.compose.ui.test.click
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.onNodeWithTag
import org.junit.Assert.assertTrue
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onAllNodesWithText
import android.os.Looper
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import kotlinx.coroutines.runBlocking
import androidx.test.core.app.ApplicationProvider
import com.ivanherboch.chessduck.data.GameRecord
import org.junit.Test
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration

/** Captures en paysage sur un écran de tablette (1280 × 800 dp, type Galaxy Tab). */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1280dp-h800dp-land-xhdpi")
class TabletRobolectricTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    /** Les réglages (DataStore) survivent d'un test à l'autre : chaque test démarre hors du mode enfant. */
    @Before
    fun leaveKidMode() = runBlocking {
        val prefs = ApplicationProvider.getApplicationContext<ChessDuckApp>().prefs
        prefs.setKidMode(false)
        prefs.setBoardRight(false)
        prefs.setLesson(1)
        prefs.setAcademyLevel(2)
        // Jeu Libre d'un élève déjà engagé : partie classée à 1200, sans filet (les défauts sans stress ont leurs tests).
        prefs.setGameSettings(false, 0, 1200)
        prefs.setRatedGame(true)
    }

    /** Ajoute une courte partie terminée à l'historique de l'application (mat du berger). */
    private fun seedGame() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<ChessDuckApp>()
        app.db.user().insertGame(
            GameRecord(
                date = 1_763_000_000_000, opponent = "Ordinateur 1200", vsComputer = true, playerWhite = true, result = "1-0", outcome = 1,
                reason = "échec et mat", eloBefore = 1200, eloAfter = 1216, moves = "e2e4 e7e5 f1c4 b8c6 d1h5 g8f6 h5f7",
                whiteName = "Joueur", blackName = "🤖 Ordinateur", opponentElo = 1200,
            ),
        )
    }

    /**
     * Laisse l'application se stabiliser sans attente fixe : le temps virtuel avance de [ms] (animations,
     * délais du fil principal), puis on attend la condition « interface stable » — arbre sémantique inchangé
     * pendant [STABLE_WINDOW_MS], aucun indicateur de chargement et fil principal au repos — le temps que les travaux en arrière-plan
     * (base de données, DataStore, rendus) aient publié leurs résultats.
     */
    private fun settle(ms: Long = 1500) {
        val looper = shadowOf(Looper.getMainLooper())
        looper.idleFor(Duration.ofMillis(ms))
        rule.mainClock.advanceTimeBy(ms)
        rule.waitForIdle()
        var last = ""
        var since = System.nanoTime()
        rule.waitUntil(timeoutMillis = 15_000) {
            looper.idle()
            val tree = runCatching { rule.onRoot(useUnmergedTree = true).printToString(maxDepth = Int.MAX_VALUE) }.getOrDefault("")
            if (tree != last) { last = tree; since = System.nanoTime() }
            // Aucun indicateur de progression indéterminé (chargement, réflexion, rendu d'aperçu) à l'écran.
            val busy = rule.onAllNodes(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate), useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
            !busy && looper.isIdle && (System.nanoTime() - since) / 1_000_000 >= STABLE_WINDOW_MS
        }
    }

    private fun shot(name: String) {
        val dir = File(System.getenv("SHOT_DIR") ?: "build/screenshots").apply { mkdirs() }
        rule.onRoot().captureRoboImage(File(dir, "$name.png").path)
    }

    /** Téléphone en paysage : l'orientation n'est plus imposée, l'échiquier passe à gauche avec le rail de navigation. */
    /** Problème [id] affiché et son coup d'introduction joué (la base est lue sur un autre fil, en temps réel). */
    private fun puzzleReady(pvm: com.ivanherboch.chessduck.feature.PuzzlesViewModel, id: String) {
        repeat(100) {
            val st = pvm.state.value
            if (st.puzzle?.id == id && st.progress >= 1 && st.cursor == st.progress) return
            settle(200); Thread.sleep(20)
        }
        error("problème $id pas prêt : ${pvm.state.value.progress}")
    }

    @Test
    @Config(qualifiers = "w760dp-h360dp-land-xxhdpi")
    fun phoneLandscape() {
        settle(2500)
        rule.onNodeWithText("Notation").performClick(); settle(1500); shot("o1_telephone_paysage_notation")
        // Paysage compact : l'énoncé reste visible (au moins 56 dp de carte) au-dessus du clavier complet, et Paramètres
        // est dans le rail (plus d'en-tête de 50 dp).
        val density = rule.activity.resources.displayMetrics.density
        val text = rule.onNodeWithText("notation anglaise FIDE", substring = true).assertIsDisplayed().fetchSemanticsNode()
        assertTrue("énoncé de ${text.boundsInRoot.height / density} dp", text.boundsInRoot.height > 0f)
        val card = rule.onAllNodes(androidx.compose.ui.test.hasAnyDescendant(androidx.compose.ui.test.hasText("notation anglaise FIDE", substring = true)))
            .fetchSemanticsNodes().minBy { it.boundsInRoot.height }
        assertTrue("carte de ${card.boundsInRoot.height / density} dp", card.boundsInRoot.height / density >= 56f)
        rule.onNodeWithContentDescription("grand roque").assertIsDisplayed()
        rule.onNodeWithContentDescription("Paramètres").assertIsDisplayed().assertHasClickAction()
        rule.onNodeWithText("Jeu Libre").performClick(); settle(2000); shot("o2_telephone_paysage_jeu")
        // Sans en-tête, la mascotte reste là (en haut du rail) et ouvre toujours la mare ; la mare tient dans l'écran.
        val duck = rule.onNodeWithTag("mascot_duck").assertIsDisplayed()
        repeat(5) { duck.performTouchInput { click() }; rule.mainClock.advanceTimeBy(200) }
        settle(1500); shot("o2b_telephone_paysage_mare")
        rule.onNodeWithText("1 / 64").assertIsDisplayed()
        rule.onNodeWithText("Recommencer").assertIsDisplayed()
        rule.onNodeWithContentDescription("Quitter la mare").assertIsDisplayed()
        val cell = rule.onNodeWithContentDescription("a1, ", substring = true).fetchSemanticsNode().boundsInRoot.height / density
        val height = rule.onRoot().fetchSemanticsNode().boundsInRoot.height / density
        assertTrue("grille de ${cell * 8} dp sur $height dp", cell * 8 >= height - 30f - 48f)
        rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("nénuphar atteignable", substring = true)).onFirst().performClick(); settle(1200)
        rule.onNodeWithText("2 / 64").assertIsDisplayed()
        rule.onNodeWithContentDescription("Quitter la mare").performClick(); settle(600)
        rule.onNodeWithText("Oui, quitter").performClick(); settle(1000)
        rule.onNodeWithTag("mascot_duck").assertIsDisplayed()
    }

    /**
     * Réglage gaucher (Paramètres) : en paysage, l'échiquier passe à droite et les commandes à gauche, dans les modes
     * comme dans la mare ; le rail de navigation reste à gauche.
     */
    @Test
    fun leftHandedBoardOnTheRight() {
        settle(2500)
        rule.onNodeWithContentDescription("Paramètres").performClick(); settle(800)
        rule.onNodeWithText("Échiquier à droite (gaucher)").performScrollTo().performClick(); settle(600)
        rule.onAllNodesWithContentDescription("Fermer").onLast().performClick(); settle(800)
        rule.onNodeWithText("Jeu Libre").performClick(); settle(2000); shot("t14_gaucher_jeu")
        val board = rule.onNodeWithContentDescription("Échiquier, vue des", substring = true).fetchSemanticsNode().boundsInRoot
        val hint = rule.onNodeWithText("Indice", substring = true).fetchSemanticsNode().boundsInRoot
        assertTrue("échiquier ${board.left} / indice ${hint.right}", board.left > hint.right)
        val rail = rule.onNodeWithText("Notation").fetchSemanticsNode().boundsInRoot
        assertTrue("rail à gauche", rail.right <= hint.left)
        rule.onNodeWithText("Notation").performClick(); settle(1500); shot("t15_gaucher_notation")
        val board2 = rule.onNodeWithContentDescription("Échiquier, vue des", substring = true).fetchSemanticsNode().boundsInRoot
        val key = rule.onNodeWithContentDescription("grand roque").fetchSemanticsNode().boundsInRoot
        assertTrue("clavier à gauche", key.right < board2.left)
        // La mare suit le même côté.
        val duck = rule.onNodeWithTag("mascot_duck")
        repeat(5) { duck.performTouchInput { click() }; rule.mainClock.advanceTimeBy(200) }
        settle(1500); shot("t16_gaucher_mare")
        val cell = rule.onNodeWithContentDescription("a1, ", substring = true).fetchSemanticsNode().boundsInRoot
        val restart = rule.onNodeWithText("Recommencer").fetchSemanticsNode().boundsInRoot
        assertTrue("mare à droite", cell.left > restart.right)
    }

    /** Mare sur tablette en paysage : la grille occupe toute la hauteur, le score et le bouton à droite. */
    @Test
    fun pondOnTabletLandscape() {
        settle(2500)
        val duck = rule.onNodeWithTag("mascot_duck")
        repeat(5) { duck.performTouchInput { click() }; rule.mainClock.advanceTimeBy(200) }
        settle(1500)
        rule.onNodeWithText("1 / 64").assertIsDisplayed()
        val density = rule.activity.resources.displayMetrics.density
        val cell = rule.onNodeWithContentDescription("a1, ", substring = true).fetchSemanticsNode().boundsInRoot.height / density
        val height = rule.onRoot().fetchSemanticsNode().boundsInRoot.height / density
        assertTrue("grille de ${cell * 8} dp sur $height dp", cell * 8 >= height - 30f - 48f)
        rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("nénuphar atteignable", substring = true)).onFirst().performClick(); settle(1200)
        shot("t13_mare")
    }

    /** Tablette en portrait : une seule colonne, échiquier en haut et commandes dessous. */
    @Test
    @Config(qualifiers = "w800dp-h1280dp-port-xhdpi")
    fun tabletPortrait() {
        settle(2500)
        rule.onNodeWithText("Notation").performClick(); settle(1500); shot("o3_tablette_portrait_notation")
        rule.onNodeWithText("Académie").performClick(); settle(1500); shot("o4_tablette_portrait_academie")
        rule.onNodeWithText("Séance du jour").assertExists()
        // Une leçon (Comprendre | Pratiquer) et une sous-liste de l'Atelier en portrait.
        rule.onNodeWithContentDescription("Ouvrir le catalogue des leçons", substring = true).performClick(); settle(1000)
        rule.onNode(androidx.compose.ui.test.hasSetTextAction()).performTextInput("trois principes"); settle(800)
        rule.onNodeWithText("Les trois principes de l'ouverture").performClick(); settle(1500); shot("o5_tablette_portrait_lecon")
        rule.onNodeWithContentDescription("Revenir à l'accueil de l'Académie").performClick(); settle(1000)
        rule.onNodeWithText("Réflexes & Calcul").performScrollTo().performClick(); settle(1000); shot("o6_tablette_portrait_atelier")
        // La mascotte de l'en-tête ouvre la mare, qui tient dans l'écran.
        val duck = rule.onNodeWithTag("mascot_duck").assertIsDisplayed()
        repeat(5) { duck.performTouchInput { click() }; rule.mainClock.advanceTimeBy(200) }
        settle(1500); shot("o7_tablette_portrait_mare")
        rule.onNodeWithText("1 / 64").assertIsDisplayed()
        rule.onNodeWithText("Recommencer").assertIsDisplayed()
    }

    @Test
    fun tabletLandscape() {
        settle(2500)
        rule.onNodeWithText("Notation").performClick(); settle(1500); shot("t1_notation")
        // Accueil de l'Académie en deux colonnes, puis une leçon, l'Atelier et une finale.
        rule.onNodeWithText("Académie").performClick(); settle(1500); shot("t0_accueil")
        rule.onNodeWithContentDescription("Ouvrir le catalogue des leçons", substring = true).performClick(); settle(1000)
        rule.onNode(androidx.compose.ui.test.hasSetTextAction()).performTextInput("trois principes"); settle(800)
        rule.onNodeWithText("Les trois principes de l'ouverture").performClick(); settle(1500); shot("t2_academie")
        rule.onNodeWithContentDescription("Revenir à l'accueil de l'Académie").performClick(); settle(1000)
        rule.onNodeWithText("Finales").performClick(); settle(1000); shot("t9_atelier_finales")
        rule.onNodeWithText("Gagnez : Roi et dame contre roi").performScrollTo().performClick(); settle(1500); shot("t10_finale")
        rule.onNodeWithContentDescription("Revenir à l'Atelier").performClick(); settle(1000)
        rule.onNodeWithContentDescription("Revenir à l'accueil de l'Académie").performClick(); settle(800)
        rule.onNodeWithText("Mon répertoire").performClick(); settle(1000); shot("t11_atelier_repertoire")
        rule.onNodeWithContentDescription("Revenir à l'accueil de l'Académie").performClick(); settle(800)
        rule.onNodeWithText("Problèmes").performClick(); settle(2500); shot("t3_problemes")
        // Bandeau des coups sous l'échiquier (deux colonnes) : une erreur, puis Solution.
        val pvm = androidx.lifecycle.ViewModelProvider(rule.activity, com.ivanherboch.chessduck.DuckViewModels.Factory)[com.ivanherboch.chessduck.feature.PuzzlesViewModel::class.java]
        rule.runOnIdle { pvm.openById("04ntl") {} }; puzzleReady(pvm, "04ntl")
        val pl = pvm.state.value.line!!
        rule.runOnIdle { pvm.onMove(pl.positions[1].legalMoves.first { it != pl.moves[1] && !pl.positions[1].play(it).isCheckmate }) }; settle(300)
        rule.runOnIdle { pvm.retry() }; settle(600)
        rule.onNodeWithText("Solution").performClick(); settle(3000); shot("t12_problemes_solution")
        rule.onNodeWithText("Jeu Libre").performClick(); settle(2000); shot("t4_jeu")
        seedGame()
        rule.onNodeWithContentDescription("Historique des parties").performClick(); settle(1200)
        rule.onAllNodesWithText("Revue commentée").onFirst().performClick(); settle(400)
        rule.onNodeWithText("Lecture").assertExists() // ouverte en pause
        rule.onNodeWithText("Bc4").performClick(); settle(800); shot("t8_revue")
        rule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }; settle(1000)
        rule.onNodeWithContentDescription("Paramètres").performClick(); settle(800); shot("t7_parametres")
        rule.onNodeWithText("Activer le mode enfant").performScrollTo().performClick(); settle(1500); shot("t5_enfant")
        rule.onNodeWithContentDescription("Dame :", substring = true).performClick(); settle(1200); shot("t6_lecon")
    }
}

/** Durée pendant laquelle l'interface doit rester identique pour être considérée comme stable. */
private const val STABLE_WINDOW_MS = 250L
