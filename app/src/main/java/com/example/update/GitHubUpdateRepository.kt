package com.example.update

import android.content.Context
import android.content.SharedPreferences
import com.example.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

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
        if (saved.isNotBlank()) return saved
        return normalizeRepoSlug(BuildConfig.DEFAULT_GITHUB_REPO)
            .ifBlank { DEFAULT_REPO_SLUG }
    }

    fun saveConfiguredRepo(repoSlug: String) {
        val cleaned = normalizeRepoSlug(repoSlug)
        prefs.edit().putString(KEY_GITHUB_REPO, cleaned).apply()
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
                connection = (apiUrl.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 12_000
                    readTimeout = 12_000
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "BukuKoperasi-Android/$currentVersionName")
                }

                val code = connection.responseCode
                if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                    return@withContext UpdateCheckResult.Error(
                        "Rilis di '$repo' tidak ditemukan (404). Pastikan repo bersifat Public dan sudah punya GitHub Release."
                    )
                }
                if (code !in 200..299) {
                    return@withContext UpdateCheckResult.Error(
                        "Gagal memeriksa pembaruan (HTTP $code)."
                    )
                }

                val bodyText = connection.inputStream.bufferedReader().use { it.readText() }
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
                    return@withContext UpdateCheckResult.UpToDate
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
                UpdateCheckResult.UpdateAvailable(info)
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

    companion object {
        const val DEFAULT_REPO_SLUG = "ekofebriarianto/Buku-Koperasi"
        private const val PREFS_NAME = "buku_koperasi_update_prefs"
        private const val KEY_GITHUB_REPO = "github_repo_slug"
        private const val KEY_SKIPPED_VERSION = "skipped_version"
        private const val KEY_LAST_SEEN_WHATS_NEW = "last_seen_whats_new"

        fun normalizeRepoSlug(raw: String): String {
            return raw.trim()
                .removePrefix("https://github.com/")
                .removePrefix("http://github.com/")
                .removeSuffix(".git")
                .trim('/')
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
