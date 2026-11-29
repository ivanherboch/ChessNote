package com.ivanherboch.chessduck

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ivanherboch.chessduck.data.AppUpdates
import com.ivanherboch.chessduck.data.Settings
import com.ivanherboch.chessduck.data.UpdateCheck
import com.ivanherboch.chessduck.data.weeklyUpdateCheck
import com.ivanherboch.chessduck.vm.FakeSettings
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException

/**
 * Recherche de mise à jour : comparaison des versions, lecture d'une release GitHub (APK numéroté, nouveautés de la
 * seule dernière version), résultats (plus récente, à jour, hors connexion, réponse invalide) et règle hebdomadaire.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class AppUpdatesTest {
    private fun release(tag: String, body: String = NOTES, assets: String = ASSETS) =
        """{"tag_name":"$tag","html_url":"https://github.com/ivanherboch/ChessNote/releases/tag/$tag","body":${org.json.JSONObject.quote(body)},"assets":$assets}"""

    @Test
    fun versionsCompareNumerically() {
        assertTrue(AppUpdates.isNewer("4.10.0", "4.9.2"))
        assertTrue(AppUpdates.isNewer("v4.9.1", "4.9.0"))
        assertTrue(AppUpdates.isNewer("5.0", "4.99.9"))
        assertFalse(AppUpdates.isNewer("4.9.0", "4.9.0"))
        assertFalse(AppUpdates.isNewer("4.9", "4.9.0"))
        assertFalse(AppUpdates.isNewer("4.8.9", "4.9.0"))
        assertFalse(AppUpdates.isNewer("", "4.9.0"))
    }

    @Test
    fun releaseIsReadFromGitHub() {
        val r = AppUpdates.parseRelease(release("v4.10.0"))!!
        assertEquals("4.10.0", r.version)
        // L'APK numéroté, pas sa copie « ChessDuck.apk » (lien fixe), quel que soit l'ordre des fichiers.
        assertEquals("https://example.org/ChessDuck-4.10.0.apk", r.apkUrl)
        val reversed = """[{"name":"ChessDuck-4.10.0.apk","browser_download_url":"https://example.org/ChessDuck-4.10.0.apk"},{"name":"ChessDuck.apk","browser_download_url":"https://example.org/ChessDuck.apk"}]"""
        assertEquals("https://example.org/ChessDuck-4.10.0.apk", AppUpdates.parseRelease(release("v4.10.0", assets = reversed))!!.apkUrl)
        // Nouveautés : la seule section de la dernière version.
        assertEquals(listOf("Recherche de mise à jour.", "Deuxième point."), r.notes)
        // Pas d'APK : la page de la release.
        assertEquals("https://github.com/ivanherboch/ChessNote/releases/tag/v4.10.0", AppUpdates.parseRelease(release("v4.10.0", assets = "[]"))!!.apkUrl)
    }

    @Test
    fun theRealReleaseNotesGiveTheLatestVersionOnly() {
        val notes = File("../docs/release-notes.md").takeIf { it.exists() } ?: File("docs/release-notes.md")
        val text = notes.readText()
        val latest = AppUpdates.notesOf(text)
        assertTrue(latest.isNotEmpty())
        val second = text.lines().filter { it.startsWith("## ") }[1]
        assertFalse(latest.any { second.contains(it) })
    }

    @Test
    fun checkResults() = runBlocking {
        assertTrue(AppUpdates("4.9.0") { release("v4.10.0") }.check() is UpdateCheck.Available)
        assertEquals(UpdateCheck.UpToDate, AppUpdates("4.10.0") { release("v4.10.0") }.check())
        assertEquals(UpdateCheck.UpToDate, AppUpdates("4.11.0") { release("v4.10.0") }.check())
        assertEquals(UpdateCheck.Offline, AppUpdates("4.9.0") { throw IOException("pas de réseau") }.check())
        assertEquals(UpdateCheck.Failed, AppUpdates("4.9.0") { "pas du json" }.check())
        assertEquals(UpdateCheck.Failed, AppUpdates("4.9.0") { "{}" }.check())
    }

    @Test
    fun weeklyCheckRunsAtMostOncePerWeek() = runBlocking {
        val week = AppUpdates.WEEK_MS
        var calls = 0
        val online = AppUpdates("4.9.0") { calls++; release("v4.10.0") }
        // Désactivée (réglage par défaut) : jamais de requête.
        val prefs = FakeSettings(Settings())
        assertFalse(prefs.weeklyUpdateCheck(online, 10 * week))
        assertEquals(0, calls)
        // Activée : une requête, la version trouvée est notée.
        prefs.setAutoUpdateCheck(true)
        assertTrue(prefs.weeklyUpdateCheck(online, 10 * week))
        assertEquals(1, calls)
        assertEquals("4.10.0", prefs.flow.value.updateAvailable)
        assertEquals(10 * week, prefs.flow.value.lastUpdateCheck)
        // Moins d'une semaine plus tard : rien.
        assertFalse(prefs.weeklyUpdateCheck(online, 10 * week + week - 1))
        assertEquals(1, calls)
        // Hors connexion une semaine plus tard : interrogé, mais rien n'est noté (on réessaiera au prochain lancement).
        assertTrue(prefs.weeklyUpdateCheck(AppUpdates("4.9.0") { throw IOException() }, 11 * week))
        assertEquals(10 * week, prefs.flow.value.lastUpdateCheck)
        // À jour : la pastille n'a plus lieu d'être.
        assertTrue(prefs.weeklyUpdateCheck(AppUpdates("4.10.0") { release("v4.10.0") }, 11 * week))
        assertEquals("", prefs.flow.value.updateAvailable)
        assertEquals(11 * week, prefs.flow.value.lastUpdateCheck)
    }

    companion object {
        private const val ASSETS =
            """[{"name":"ChessDuck.apk","browser_download_url":"https://example.org/ChessDuck.apk"},{"name":"ChessDuck-4.10.0.apk","browser_download_url":"https://example.org/ChessDuck-4.10.0.apk"}]"""
        private val NOTES = """
            ## ChessDuck 4.10.0 — mises à jour

            APK Android signé.

            - Recherche de mise à jour.
            - Deuxième point.

            ## ChessDuck 4.9.0 — finitions

            - Petites finitions graphiques.
        """.trimIndent()
    }
}
