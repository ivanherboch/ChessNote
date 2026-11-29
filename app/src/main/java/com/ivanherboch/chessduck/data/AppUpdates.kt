package com.ivanherboch.chessduck.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Dernière version publiée : numéro, nouveautés (la section de cette version dans les notes) et lien de l'APK. */
data class AppRelease(val version: String, val notes: List<String>, val apkUrl: String)

/** Résultat d'une recherche de mise à jour. */
sealed interface UpdateCheck {
    data class Available(val release: AppRelease) : UpdateCheck
    data object UpToDate : UpdateCheck
    /** Pas de réseau (ou GitHub injoignable) : on réessaiera. */
    data object Offline : UpdateCheck
    /** Réponse inattendue de GitHub. */
    data object Failed : UpdateCheck
}

/** Réponse HTTP autre que 200 (limite de requêtes atteinte, dépôt déplacé…). */
class UpdateHttpException(code: Int) : Exception("HTTP $code")

/**
 * Recherche de mise à jour. ChessDuck n'est pas sur le Play Store : chaque version est publiée en release GitHub, avec
 * son APK. Une seule requête, lecture seule, sans identifiant ni donnée de l'utilisateur : à la demande (Paramètres),
 * ou au plus une fois par semaine au lancement si l'utilisateur l'a activé. C'est le seul accès réseau de l'application.
 * [fetch] lit la dernière release (JSON de l'API GitHub) ; remplacé dans les tests.
 */
class AppUpdates(val currentVersion: String, private val fetch: suspend () -> String = ::fetchLatestRelease) {

    suspend fun check(): UpdateCheck = try {
        val release = parseRelease(fetch())
        when {
            release == null -> UpdateCheck.Failed
            isNewer(release.version, currentVersion) -> UpdateCheck.Available(release)
            else -> UpdateCheck.UpToDate
        }
    } catch (e: IOException) {
        UpdateCheck.Offline
    } catch (e: Exception) {
        UpdateCheck.Failed
    }

    companion object {
        const val LATEST_URL = "https://api.github.com/repos/ivanherboch/ChessNote/releases/latest"

        /** Écart entre deux recherches automatiques. */
        const val WEEK_MS = 7L * 24 * 60 * 60 * 1000

        /** [a] est une version plus récente que [b] (« 4.10.0 » > « 4.9.2 ») ; un « v » initial est ignoré. */
        fun isNewer(a: String, b: String): Boolean {
            fun parts(v: String) = v.trim().removePrefix("v").split('.').map { p -> p.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }
            val x = parts(a)
            val y = parts(b)
            for (i in 0 until maxOf(x.size, y.size)) {
                val d = x.getOrElse(i) { 0 } - y.getOrElse(i) { 0 }
                if (d != 0) return d > 0
            }
            return false
        }

        /** Release GitHub (JSON) → version, nouveautés et APK ; null si elle ne ressemble pas à une release ChessDuck. */
        fun parseRelease(json: String): AppRelease? {
            val o = JSONObject(json)
            val version = o.optString("tag_name").removePrefix("v").ifEmpty { return null }
            val assets = o.optJSONArray("assets")
            var apk: String? = null
            if (assets != null) for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                val name = a.optString("name")
                // L'APK numéroté de la version (le lien fixe « ChessDuck.apk » n'est qu'une copie).
                if (name.endsWith(".apk") && (apk == null || name != "ChessDuck.apk")) apk = a.optString("browser_download_url")
            }
            val url = apk?.takeIf { it.isNotEmpty() } ?: o.optString("html_url").ifEmpty { return null }
            return AppRelease(version, notesOf(o.optString("body")), url)
        }

        /** Nouveautés de la dernière version : les puces de la première section (« ## … ») des notes de version. */
        fun notesOf(body: String): List<String> {
            val lines = body.lines()
            val start = lines.indexOfFirst { it.startsWith("## ") }
            if (start < 0) return emptyList()
            return lines.drop(start + 1).takeWhile { !it.startsWith("## ") }
                .map { it.trim() }.filter { it.startsWith("- ") }.map { it.removePrefix("- ").trim() }
        }
    }
}

/**
 * Recherche hebdomadaire (si l'utilisateur l'a activée) : au plus une recherche par semaine après la dernière aboutie.
 * La version trouvée est notée (pastille des Paramètres) ; hors connexion, rien n'est noté et l'on réessaiera au
 * prochain lancement. Renvoie vrai si GitHub a été interrogé.
 */
suspend fun SettingsRepository.weeklyUpdateCheck(updates: AppUpdates, now: Long): Boolean {
    val s = settings.first()
    if (!s.autoUpdateCheck || now - s.lastUpdateCheck < AppUpdates.WEEK_MS) return false
    when (val r = updates.check()) {
        is UpdateCheck.Available -> setUpdateCheck(now, r.release.version)
        UpdateCheck.UpToDate -> setUpdateCheck(now, "")
        else -> Unit
    }
    return true
}

/** Lit la dernière release sur GitHub (8 s au plus pour se connecter, autant pour lire). */
private suspend fun fetchLatestRelease(): String = withContext(Dispatchers.IO) {
    val c = URL(AppUpdates.LATEST_URL).openConnection() as HttpURLConnection
    try {
        c.connectTimeout = 8_000
        c.readTimeout = 8_000
        c.setRequestProperty("Accept", "application/vnd.github+json")
        c.setRequestProperty("User-Agent", "ChessDuck-Android")
        val code = c.responseCode
        if (code != HttpURLConnection.HTTP_OK) throw UpdateHttpException(code)
        c.inputStream.bufferedReader().use { it.readText() }
    } finally {
        c.disconnect()
    }
}
