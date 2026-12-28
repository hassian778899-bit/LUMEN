package com.lumen.app.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

data class AppReleaseInfo(
    val versionTag: String,
    val normalizedVersion: String,
    val releaseNotes: String,
    val downloadUrl: String,
    val releasePageUrl: String,
    val isDirectApk: Boolean
)

sealed class UpdateCheckResult {
    data object Idle : UpdateCheckResult()
    data object Checking : UpdateCheckResult()
    data class UpdateAvailable(val release: AppReleaseInfo) : UpdateCheckResult()
    data class UpToDate(val currentVersion: String) : UpdateCheckResult()
    data object NoReleasesYet : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
}

/**
 * Pure JVM helper for semantic version comparison and GitHub Releases JSON parsing.
 */
object AppUpdateParser {

    fun normalizeVersion(raw: String): String {
        return raw.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore("-")
            .substringBefore("+")
            .trim()
    }

    fun isNewerVersion(current: String, candidate: String): Boolean {
        val currentParts = parseNumericParts(normalizeVersion(current))
        val candidateParts = parseNumericParts(normalizeVersion(candidate))
        if (candidateParts.isEmpty()) return false
        val maxLen = maxOf(currentParts.size, candidateParts.size)
        for (i in 0 until maxLen) {
            val c = currentParts.getOrElse(i) { 0 }
            val n = candidateParts.getOrElse(i) { 0 }
            if (n > c) return true
            if (n < c) return false
        }
        return false
    }

    private fun parseNumericParts(version: String): List<Int> {
        if (version.isBlank()) return emptyList()
        return version.split(".")
            .mapNotNull { part -> part.trim().toIntOrNull() }
    }

    fun isSafeHttpsUrl(url: String?): Boolean {
        return !url.isNullOrBlank() && url.startsWith("https://")
    }

    /**
     * Extracts GitHub release fields cleanly using pure Kotlin (no Android JSON stubs),
     * so it can run directly in local JVM unit tests as well as on-device.
     */
    fun parseReleaseJson(json: String): AppReleaseInfo? {
        val tagName = extractJsonString(json, "tag_name") ?: return null
        val releasePageUrl = extractJsonString(json, "html_url") ?: return null
        if (!isSafeHttpsUrl(releasePageUrl)) return null

        val rawBody = extractJsonString(json, "body").orEmpty()
        val notes = rawBody
            .replace("\\r\\n", "\n")
            .replace("\\n", "\n")
            .replace("\\\"", "\"")
            .replace("\\\\", "\\")
            .trim()
            .ifBlank { "A newer LUMEN build is available." }
            .take(400)

        val apkUrl = extractFirstApkAssetUrl(json)?.takeIf { isSafeHttpsUrl(it) }
        return AppReleaseInfo(
            versionTag = tagName,
            normalizedVersion = normalizeVersion(tagName),
            releaseNotes = notes,
            downloadUrl = apkUrl ?: releasePageUrl,
            releasePageUrl = releasePageUrl,
            isDirectApk = apkUrl != null
        )
    }

    private fun extractFirstApkAssetUrl(json: String): String? {
        val assetsIndex = json.indexOf("\"assets\"")
        if (assetsIndex < 0) return null
        val section = json.substring(assetsIndex)
        val urlRegex = Regex("\"browser_download_url\"\\s*:\\s*\"([^\"]+\\.apk)\"", RegexOption.IGNORE_CASE)
        return urlRegex.find(section)?.groupValues?.getOrNull(1)
    }

    private fun extractJsonString(json: String, key: String): String? {
        val pattern = Regex("\"${Regex.escape(key)}\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"")
        return pattern.find(json)?.groupValues?.getOrNull(1)
    }
}

/**
 * Checks public GitHub Releases for newer LUMEN builds and exposes reactive status
 * shared between the Home banner and Settings screen.
 *
 * Uses zero restricted permissions (no REQUEST_INSTALL_PACKAGES): opening the
 * HTTPS download URL hands off installation cleanly to Android's system handler.
 */
class AppUpdateService(
    private val currentVersion: String,
    val repoSlug: String = DEFAULT_REPO_SLUG
) {
    private val _state = MutableStateFlow<UpdateCheckResult>(UpdateCheckResult.Idle)
    val state: StateFlow<UpdateCheckResult> = _state.asStateFlow()

    val releasesPageUrl: String = "https://github.com/$repoSlug/releases"

    suspend fun checkForUpdates() = withContext(Dispatchers.IO) {
        if (_state.value is UpdateCheckResult.Checking) return@withContext
        _state.value = UpdateCheckResult.Checking

        var connection: HttpURLConnection? = null
        try {
            val endpoint = URL("https://api.github.com/repos/$repoSlug/releases/latest")
            connection = (endpoint.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5000
                readTimeout = 7000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "LUMEN-Android/$currentVersion")
            }

            when (val code = connection.responseCode) {
                HttpURLConnection.HTTP_OK -> {
                    val body = BufferedReader(InputStreamReader(connection.inputStream)).use { it.readText() }
                    val release = AppUpdateParser.parseReleaseJson(body)
                    _state.value = when {
                        release == null -> UpdateCheckResult.Error("Could not read release information.")
                        AppUpdateParser.isNewerVersion(currentVersion, release.versionTag) ->
                            UpdateCheckResult.UpdateAvailable(release)
                        else -> UpdateCheckResult.UpToDate(currentVersion)
                    }
                }
                HttpURLConnection.HTTP_NOT_FOUND -> {
                    _state.value = UpdateCheckResult.NoReleasesYet
                }
                403 -> {
                    _state.value = UpdateCheckResult.Error("GitHub rate limit reached. Try again later.")
                }
                else -> {
                    _state.value = UpdateCheckResult.Error("Update check returned HTTP $code.")
                }
            }
        } catch (_: Exception) {
            _state.value = UpdateCheckResult.Error("Offline or unable to reach GitHub Releases.")
        } finally {
            connection?.disconnect()
        }
    }

    companion object {
        const val DEFAULT_REPO_SLUG = "hassian778899-bit/LUMEN"
    }
}
