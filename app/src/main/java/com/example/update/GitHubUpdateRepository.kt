package com.example.update

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import com.example.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.ceil

data class AppReleaseInfo(
    val tagName: String,
    val versionName: String,
    val releaseTitle: String,
    val whatsNewMarkdown: String,
    val downloadUrl: String,
    val htmlUrl: String,
    val apkSizeBytes: Long?,
    val publishedAt: String
)

sealed interface UpdateCheckResult {
    data object NoRepoConfigured : UpdateCheckResult
    data object UpToDate : UpdateCheckResult
    data class UpdateAvailable(val release: AppReleaseInfo) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

class GitHubUpdateRepository(context: Context) {

    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    fun getConfiguredRepo(): String {
        val saved = prefs.getString(KEY_GITHUB_REPO, "").orEmpty().trim()
        if (saved.isNotBlank()) return normalizeRepoSlug(saved)
        return normalizeRepoSlug(BuildConfig.DEFAULT_GITHUB_REPO)
            .ifBlank { DEFAULT_REPO_SLUG }
    }

    fun saveConfiguredRepo(repoSlug: String) {
        val cleaned = normalizeRepoSlug(repoSlug)
        val prev = prefs.getString(KEY_GITHUB_REPO, "").orEmpty()
        prefs.edit().apply {
            putString(KEY_GITHUB_REPO, cleaned)
            if (prev != cleaned) {
                remove(KEY_CACHED_ETAG)
                remove(KEY_CACHED_REPO)
                remove(KEY_CACHED_JSON)
            }
        }.apply()
    }

    fun getSkippedVersion(): String {
        return prefs.getString(KEY_SKIPPED_VERSION, "").orEmpty()
    }

    fun skipVersion(versionName: String) {
        prefs.edit().putString(KEY_SKIPPED_VERSION, versionName).apply()
    }

    fun getLastSeenWhatsNewVersion(): String {
        return prefs.getString(KEY_LAST_SEEN_WHATS_NEW, "").orEmpty()
    }

    fun markWhatsNewSeen(versionName: String) {
        prefs.edit().putString(KEY_LAST_SEEN_WHATS_NEW, versionName).apply()
    }

    suspend fun checkLatestRelease(
        currentVersionName: String,
        overrideRepoSlug: String? = null
    ): UpdateCheckResult {
        val repo = normalizeRepoSlug(overrideRepoSlug ?: getConfiguredRepo())
        if (repo.isBlank() || !repo.contains("/")) {
            return UpdateCheckResult.NoRepoConfigured
        }

        return withContext(Dispatchers.IO) {
            var connection: HttpURLConnection? = null
            try {
                val apiUrl = URL("https://api.github.com/repos/$repo/releases/latest")
                val cachedRepo = prefs.getString(KEY_CACHED_REPO, "").orEmpty()
                val cachedEtag = if (cachedRepo.equals(repo, ignoreCase = true)) {
                    prefs.getString(KEY_CACHED_ETAG, null)
                } else {
                    null
                }
                val cachedJson = if (cachedRepo.equals(repo, ignoreCase = true)) {
                    prefs.getString(KEY_CACHED_JSON, null)
                } else {
                    null
                }

                connection = (apiUrl.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 12_000
                    readTimeout = 12_000
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                    setRequestProperty("User-Agent", buildUserAgent(currentVersionName))
                    if (!cachedEtag.isNullOrBlank() && !cachedJson.isNullOrBlank()) {
                        setRequestProperty("If-None-Match", cachedEtag)
                    }
                }

                val code = connection.responseCode

                // 304 Not Modified does NOT count against GitHub REST API rate limit
                if (code == HttpURLConnection.HTTP_NOT_MODIFIED && !cachedJson.isNullOrBlank()) {
                    return@withContext parseReleaseApiJson(cachedJson, currentVersionName)
                }

                if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                    return@withContext UpdateCheckResult.Error(
                        "Rilis di '$repo' tidak ditemukan (HTTP 404). Pastikan repo bersifat Public dan sudah punya GitHub Release."
                    )
                }

                // HTTP 403 (most commonly unauthenticated 60 req/hr IP rate limit on mobile CGNAT / shared Wi-Fi / cloud emulator)
                // or HTTP 429: automatically fall back to github.com web redirect which has no REST API rate limit.
                if (code == HttpURLConnection.HTTP_FORBIDDEN || code == 429) {
                    val rateRemaining = connection.getHeaderField("X-RateLimit-Remaining")
                    val rateResetEpochSec = connection.getHeaderField("X-RateLimit-Reset")?.toLongOrNull()
                    val errorBody = runCatching {
                        connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                    }.getOrDefault("")
                    connection.disconnect()
                    connection = null

                    val fallback = checkLatestViaWebRedirect(repo, currentVersionName)
                    if (fallback != null) {
                        return@withContext fallback
                    }

                    // If fallback also failed and we have a cached response for this repo, surface error with exact reason
                    val isRateLimit = rateRemaining == "0" ||
                        errorBody.contains("rate limit", ignoreCase = true) ||
                        code == 429
                    val message = if (isRateLimit) {
                        val waitNote = formatWaitMinutes(rateResetEpochSec)
                        "Batas permintaan GitHub API dari jaringan/IP ini sementara penuh (HTTP $code).$waitNote Coba lagi sebentar lagi atau ganti jaringan Wi-Fi/seluler."
                    } else {
                        val apiMsg = runCatching {
                            JSONObject(errorBody).optString("message", "").trim()
                        }.getOrDefault("")
                        if (apiMsg.isNotBlank()) {
                            "Akses ke GitHub ditolak (HTTP $code): $apiMsg"
                        } else {
                            "Akses ke GitHub ditolak (HTTP $code). Pastikan repo '$repo' bersifat Public dan jaringan tidak memblokir GitHub."
                        }
                    }
                    return@withContext UpdateCheckResult.Error(message)
                }

                if (code !in 200..299) {
                    return@withContext UpdateCheckResult.Error(
                        "Gagal memeriksa pembaruan (HTTP $code)."
                    )
                }

                val bodyText = connection.inputStream.bufferedReader().use { it.readText() }
                val newEtag = connection.getHeaderField("ETag")?.trim()
                if (!newEtag.isNullOrBlank()) {
                    prefs.edit()
                        .putString(KEY_CACHED_REPO, repo)
                        .putString(KEY_CACHED_ETAG, newEtag)
                        .putString(KEY_CACHED_JSON, bodyText)
                        .apply()
                }

                parseReleaseApiJson(bodyText, currentVersionName)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                UpdateCheckResult.Error(
                    e.localizedMessage ?: "Tidak dapat terhubung ke GitHub Releases."
                )
            } finally {
                connection?.disconnect()
            }
        }
    }

    private fun parseReleaseApiJson(
        bodyText: String,
        currentVersionName: String
    ): UpdateCheckResult {
        val json = JSONObject(bodyText)

        val tagName = json.optString("tag_name", "").trim()
        val remoteVersion = tagName.removePrefix("v").removePrefix("V").trim()
        val htmlUrl = json.optString("html_url", "").trim()
        val releaseTitle = json.optString("name", tagName).ifBlank { tagName }
        val releaseBody = json.optString("body", "").trim()
            .ifBlank { "Pembaruan aplikasi tersedia di GitHub Releases." }
        val publishedAt = json.optString("published_at", "").take(10)

        val assets = json.optJSONArray("assets")
        var apkUrl: String? = null
        var apkSize: Long? = null
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val assetName = asset.optString("name", "")
                if (assetName.endsWith(".apk", ignoreCase = true)) {
                    apkUrl = asset.optString("browser_download_url", "").takeIf { it.isNotBlank() }
                    apkSize = asset.optLong("size", -1L).takeIf { it > 0L }
                    break
                }
            }
        }

        if (!isRemoteVersionNewer(remoteVersion, currentVersionName)) {
            return UpdateCheckResult.UpToDate
        }

        val info = AppReleaseInfo(
            tagName = tagName.ifBlank { "v$remoteVersion" },
            versionName = remoteVersion,
            releaseTitle = releaseTitle,
            whatsNewMarkdown = releaseBody,
            downloadUrl = apkUrl ?: htmlUrl,
            htmlUrl = htmlUrl,
            apkSizeBytes = apkSize,
            publishedAt = publishedAt
        )
        return UpdateCheckResult.UpdateAvailable(info)
    }

    /**
     * Zero-rate-limit fallback using GitHub's public web redirect:
     * GET https://github.com/<owner>/<repo>/releases/latest -> 302 Location: .../releases/tag/<tag>
     */
    private fun checkLatestViaWebRedirect(
        repo: String,
        currentVersionName: String
    ): UpdateCheckResult? {
        var conn: HttpURLConnection? = null
        return try {
            val latestUrl = URL("https://github.com/$repo/releases/latest")
            conn = (latestUrl.openConnection() as HttpURLConnection).apply {
                requestMethod = "HEAD"
                instanceFollowRedirects = false
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("User-Agent", buildUserAgent(currentVersionName))
                setRequestProperty("Accept", "text/html,application/xhtml+xml")
            }

            var code = conn.responseCode
            var location = conn.getHeaderField("Location").orEmpty().trim()
            if (code == HttpURLConnection.HTTP_BAD_METHOD) {
                conn.disconnect()
                conn = (latestUrl.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    instanceFollowRedirects = false
                    connectTimeout = 10_000
                    readTimeout = 10_000
                    setRequestProperty("User-Agent", buildUserAgent(currentVersionName))
                    setRequestProperty("Accept", "text/html,application/xhtml+xml")
                }
                code = conn.responseCode
                location = conn.getHeaderField("Location").orEmpty().trim()
            }

            if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                return UpdateCheckResult.Error(
                    "Rilis di '$repo' tidak ditemukan (HTTP 404). Pastikan repo bersifat Public dan sudah punya GitHub Release."
                )
            }

            if (code !in listOf(301, 302, 303, 307, 308) || location.isBlank()) {
                return null
            }

            val tagMarker = "/releases/tag/"
            val idx = location.indexOf(tagMarker)
            if (idx < 0) {
                // Public repo exists, redirected to /releases because no release tag is published yet
                if (location.endsWith("/releases") || location.contains("/releases?")) {
                    return UpdateCheckResult.Error(
                        "Belum ada GitHub Release yang dipublikasikan di '$repo'."
                    )
                }
                return null
            }

            val rawTag = location.substring(idx + tagMarker.length)
                .substringBefore("?")
                .substringBefore("#")
                .trim('/')
            val tagName = Uri.decode(rawTag).trim()
            if (tagName.isBlank()) return null

            val remoteVersion = tagName.removePrefix("v").removePrefix("V").trim()
            if (!isRemoteVersionNewer(remoteVersion, currentVersionName)) {
                return UpdateCheckResult.UpToDate
            }

            val htmlUrl = "https://github.com/$repo/releases/tag/$tagName"
            val candidateApkUrl = "https://github.com/$repo/releases/download/$tagName/BukuKoperasi-$tagName.apk"
            val apkExists = probeUrlExists(candidateApkUrl, currentVersionName)
            val changelogNotes = fetchChangelogSection(repo, remoteVersion, currentVersionName)
                ?: "Pembaruan $tagName tersedia di GitHub Releases. Ketuk Unduh APK untuk memasang versi terbaru."

            UpdateCheckResult.UpdateAvailable(
                AppReleaseInfo(
                    tagName = tagName,
                    versionName = remoteVersion,
                    releaseTitle = "Buku Koperasi $tagName",
                    whatsNewMarkdown = changelogNotes,
                    downloadUrl = if (apkExists) candidateApkUrl else htmlUrl,
                    htmlUrl = htmlUrl,
                    apkSizeBytes = null,
                    publishedAt = ""
                )
            )
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun probeUrlExists(urlString: String, currentVersionName: String): Boolean {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "HEAD"
                instanceFollowRedirects = false
                connectTimeout = 5_000
                readTimeout = 5_000
                setRequestProperty("User-Agent", buildUserAgent(currentVersionName))
            }
            conn.responseCode in listOf(200, 301, 302, 303, 307, 308)
        } catch (_: Exception) {
            false
        } finally {
            conn?.disconnect()
        }
    }

    private fun fetchChangelogSection(
        repo: String,
        versionName: String,
        currentVersionName: String
    ): String? {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL("https://raw.githubusercontent.com/$repo/main/CHANGELOG.md")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 4_000
                readTimeout = 4_000
                setRequestProperty("User-Agent", buildUserAgent(currentVersionName))
            }
            if (conn.responseCode !in 200..299) return null
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            val lines = text.lines()
            val headerPrefix = "## [$versionName]"
            val startIdx = lines.indexOfFirst { it.trim().startsWith(headerPrefix) }
            if (startIdx < 0) return null
            val bodyLines = mutableListOf<String>()
            for (i in (startIdx + 1) until lines.size) {
                if (lines[i].trim().startsWith("## [")) break
                bodyLines.add(lines[i])
            }
            bodyLines.joinToString("\n").trim().takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun formatWaitMinutes(resetEpochSec: Long?): String {
        if (resetEpochSec == null || resetEpochSec <= 0L) return ""
        val diffSec = resetEpochSec - (System.currentTimeMillis() / 1000L)
        if (diffSec <= 0L) return ""
        val minutes = ceil(diffSec / 60.0).toInt().coerceAtLeast(1)
        return " Kuota akan reset sekitar $minutes menit lagi."
    }

    private fun buildUserAgent(currentVersionName: String): String {
        return "BukuKoperasi-Android/$currentVersionName"
    }

    companion object {
        const val DEFAULT_REPO_SLUG = "ekofebriarianto/Buku-Koperasi"
        private const val PREFS_NAME = "buku_koperasi_update_prefs"
        private const val KEY_GITHUB_REPO = "github_repo_slug"
        private const val KEY_SKIPPED_VERSION = "skipped_version"
        private const val KEY_LAST_SEEN_WHATS_NEW = "last_seen_whats_new"
        private const val KEY_CACHED_REPO = "cached_release_repo"
        private const val KEY_CACHED_ETAG = "cached_release_etag"
        private const val KEY_CACHED_JSON = "cached_release_json"

        fun normalizeRepoSlug(raw: String): String {
            val stripped = raw.trim()
                .removePrefix("https://github.com/")
                .removePrefix("http://github.com/")
                .removePrefix("github.com/")
                .removeSuffix(".git")
                .trim('/')
            val parts = stripped.split("/").filter { it.isNotBlank() }
            return if (parts.size >= 2) "${parts[0]}/${parts[1]}" else stripped
        }

        fun isRemoteVersionNewer(remote: String, current: String): Boolean {
            val remoteParts = parseVersionParts(remote)
            val currentParts = parseVersionParts(current)
            val maxLen = maxOf(remoteParts.size, currentParts.size)
            for (i in 0 until maxLen) {
                val r = remoteParts.getOrElse(i) { 0 }
                val c = currentParts.getOrElse(i) { 0 }
                if (r > c) return true
                if (r < c) return false
            }
            return false
        }

        private fun parseVersionParts(version: String): List<Int> {
            return version
                .removePrefix("v")
                .removePrefix("V")
                .substringBefore("-")
                .split(".")
                .mapNotNull { it.trim().toIntOrNull() }
        }
    }
}
