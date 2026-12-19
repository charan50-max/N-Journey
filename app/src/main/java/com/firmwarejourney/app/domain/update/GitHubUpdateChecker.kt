package com.firmwarejourney.app.domain.update

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL

data class AppUpdateInfo(
    val latestVersion: String,
    val downloadUrl: String,
    val releaseNotes: String
)

@Serializable
internal data class GitHubReleaseResponse(
    @SerialName("tag_name") val tagName: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    val body: String = "",
    val assets: List<GitHubReleaseAsset> = emptyList()
)

@Serializable
internal data class GitHubReleaseAsset(
    val name: String = "",
    @SerialName("browser_download_url") val browserDownloadUrl: String = ""
)

/**
 * Optional, read-only, zero-telemetry GitHub Releases update checker.
 *
 * - Runs only on foreground app launch when internet is available.
 * - Never polls in the background (0% idle battery drain).
 * - Transmits zero user data; silently returns null when offline.
 * - Strictly validates that any download URL belongs to this GitHub repository.
 */
class GitHubUpdateChecker(
    private val context: Context,
    private val repoOwner: String = "charan50-max",
    private val repoName: String = "F-journey"
) {

    private val json = Json { ignoreUnknownKeys = true }

    private val allowedUrlPrefix: String
        get() = "https://github.com/$repoOwner/$repoName/"

    fun isOnline(): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    /**
     * Checks GitHub's latest release endpoint. Returns [AppUpdateInfo] if a newer version
     * exists, or null if offline, already up-to-date, or if any network error occurs.
     */
    fun checkForUpdate(currentVersionName: String): AppUpdateInfo? {
        if (!isOnline()) return null
        val apiUrl = "https://api.github.com/repos/$repoOwner/$repoName/releases/latest"
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5_000
                readTimeout = 5_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "N-Journey-Android")
            }
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return null
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            parseReleaseIfNewer(body, currentVersionName)
        } catch (_: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    internal fun parseReleaseIfNewer(rawJson: String, currentVersionName: String): AppUpdateInfo? {
        val release = runCatching { json.decodeFromString<GitHubReleaseResponse>(rawJson) }.getOrNull()
            ?: return null

        val latestVersion = normalizeVersion(release.tagName)
        if (latestVersion.isBlank() || !isNewerVersion(latestVersion, currentVersionName)) {
            return null
        }

        // Prefer direct release .apk asset URL, falling back to the GitHub Release page
        val apkUrl = release.assets
            .firstOrNull {
                it.name.endsWith(".apk", ignoreCase = true) &&
                    !it.name.contains("debug", ignoreCase = true) &&
                    it.browserDownloadUrl.startsWith(allowedUrlPrefix)
            }?.browserDownloadUrl
            ?: release.assets
                .firstOrNull {
                    it.name.endsWith(".apk", ignoreCase = true) &&
                        it.browserDownloadUrl.startsWith(allowedUrlPrefix)
                }?.browserDownloadUrl

        val safeUrl = when {
            apkUrl != null -> apkUrl
            release.htmlUrl.startsWith(allowedUrlPrefix) -> release.htmlUrl
            else -> return null
        }

        return AppUpdateInfo(
            latestVersion = latestVersion,
            downloadUrl = safeUrl,
            releaseNotes = release.body.trim()
        )
    }

    companion object {
        fun normalizeVersion(tag: String): String =
            tag.trim().removePrefix("v").removePrefix("V")

        fun isNewerVersion(latest: String, current: String): Boolean {
            val latestParts = normalizeVersion(latest).split('.').mapNotNull { it.toIntOrNull() }
            val currentParts = normalizeVersion(current).split('.').mapNotNull { it.toIntOrNull() }
            if (latestParts.isEmpty() || currentParts.isEmpty()) return false
            val maxLen = maxOf(latestParts.size, currentParts.size)
            for (i in 0 until maxLen) {
                val l = latestParts.getOrElse(i) { 0 }
                val c = currentParts.getOrElse(i) { 0 }
                if (l > c) return true
                if (l < c) return false
            }
            return false
        }
    }
}
