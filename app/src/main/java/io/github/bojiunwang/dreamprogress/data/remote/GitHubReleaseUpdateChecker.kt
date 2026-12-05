package io.github.bojiunwang.dreamprogress.data.remote

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * 檔案層級：Data / 遠端版本檢查服務（GitHub Releases API）
 * 套用模式：Remote Data Source + Pure Version Comparator
 * 原生 API：HttpURLConnection + org.json + Kotlin Coroutines (Dispatchers.IO)
 *
 * 為什麼這樣設計（Why）：
 * 1. 直接呼叫公開的 GitHub Releases REST API（`/repos/{owner}/{repo}/releases/latest`），
 *    無須內嵌任何 Personal Access Token 或增加額外網路套件體積。
 * 2. 下載更新採零權限外部瀏覽器開啟 APK 連結或 Release 頁面，不宣告敏感的
 *    `REQUEST_INSTALL_PACKAGES` 權限，兼顧側載升級便利與系統安全。
 * 3. 提供語意化版本比對（如 1.0 vs v1.2.0、1.2 vs 1.10），避免單純字串比對誤判。
 */
@Immutable
data class GitHubReleaseInfo(
    val tagName: String,
    val versionName: String,
    val releaseTitle: String,
    val releaseNotes: String,
    val htmlUrl: String,
    val apkDownloadUrl: String?,
    val apkFileName: String?,
    val apkSizeBytes: Long,
    val publishedAt: String
)

enum class UpdateErrorType {
    INVALID_REPO,
    REPO_OR_RELEASE_NOT_FOUND,
    RATE_LIMITED,
    NETWORK_ERROR
}

sealed interface AppUpdateState {
    data object Idle : AppUpdateState
    data object Checking : AppUpdateState
    data class UpToDate(val currentVersion: String, val latestTag: String) : AppUpdateState
    data class UpdateAvailable(val currentVersion: String, val release: GitHubReleaseInfo) : AppUpdateState
    data class Error(val errorType: UpdateErrorType, val detail: String = "") : AppUpdateState
}

object GitHubReleaseUpdateChecker {

    const val DEFAULT_GITHUB_REPO = "BoJiunWang/Accounting-Book-Android"

    private val REPO_SLUG_REGEX = Regex("^[A-Za-z0-9._-]+/[A-Za-z0-9._-]+$")

    /**
     * 將使用者輸入正規化為 `owner/repo` 格式，支援貼上完整 GitHub 網址（含 .git 或 /releases 結尾）。
     */
    fun normalizeRepoSlug(rawInput: String): String? {
        var cleaned = rawInput.trim()
        if (cleaned.isEmpty()) return null

        cleaned = cleaned
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("www.")
            .removePrefix("github.com/")
            .trim('/')

        val segments = cleaned.split('/').filter { it.isNotBlank() }
        if (segments.size < 2) return null

        val owner = segments[0]
        val repo = segments[1].removeSuffix(".git")
        val candidate = "$owner/$repo"
        return candidate.takeIf { REPO_SLUG_REGEX.matches(it) }
    }

    /**
     * 語意化版本號比對：遠端版本大於目前版本時回傳 true（例如 current=1.0, remote=v1.0.1 -> true）。
     */
    fun isRemoteVersionNewer(currentVersion: String, remoteTag: String): Boolean {
        val currentParts = parseNumericVersion(currentVersion)
        val remoteParts = parseNumericVersion(remoteTag)
        if (remoteParts.isEmpty()) return false
        val maxLen = maxOf(currentParts.size, remoteParts.size)
        for (i in 0 until maxLen) {
            val cur = currentParts.getOrElse(i) { 0 }
            val rem = remoteParts.getOrElse(i) { 0 }
            if (rem > cur) return true
            if (rem < cur) return false
        }
        return false
    }

    private fun parseNumericVersion(raw: String): List<Int> {
        val core = raw.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('-')
            .substringBefore('+')
        return core.split('.')
            .mapNotNull { part -> part.filter { it.isDigit() }.toIntOrNull() }
    }

    /**
     * 查詢指定 GitHub Public Repo 的最新正式 Release，並解析隨附的 `.apk` 資產連結。
     */
    suspend fun checkLatestRelease(
        rawRepoInput: String = DEFAULT_GITHUB_REPO,
        currentVersion: String
    ): AppUpdateState = withContext(Dispatchers.IO) {
        val slug = normalizeRepoSlug(rawRepoInput)
            ?: return@withContext AppUpdateState.Error(UpdateErrorType.INVALID_REPO)

        var conn: HttpURLConnection? = null
        try {
            val url = URL("https://api.github.com/repos/$slug/releases/latest")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                setRequestProperty("User-Agent", "DreamProgress-Android/$currentVersion")
            }

            val code = conn.responseCode
            when {
                code == HttpURLConnection.HTTP_OK -> {
                    val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    val json = JSONObject(body)
                    val tagName = json.optString("tag_name", "").trim()
                    val cleanVersion = tagName.removePrefix("v").removePrefix("V").ifBlank { tagName }
                    val title = json.optString("name", "").trim().ifBlank { tagName }
                    val notes = json.optString("body", "").trim()
                    val htmlUrl = json.optString("html_url", "https://github.com/$slug/releases/latest")
                    val publishedAt = json.optString("published_at", "").take(10)

                    var apkUrl: String? = null
                    var apkName: String? = null
                    var apkSize = 0L
                    val assets = json.optJSONArray("assets")
                    if (assets != null) {
                        for (i in 0 until assets.length()) {
                            val asset = assets.optJSONObject(i) ?: continue
                            val name = asset.optString("name", "")
                            if (name.endsWith(".apk", ignoreCase = true)) {
                                apkName = name
                                apkUrl = asset.optString("browser_download_url", "").takeIf { it.isNotBlank() }
                                apkSize = asset.optLong("size", 0L)
                                break
                            }
                        }
                    }

                    val info = GitHubReleaseInfo(
                        tagName = tagName,
                        versionName = cleanVersion,
                        releaseTitle = title,
                        releaseNotes = notes,
                        htmlUrl = htmlUrl,
                        apkDownloadUrl = apkUrl,
                        apkFileName = apkName,
                        apkSizeBytes = apkSize,
                        publishedAt = publishedAt
                    )

                    if (isRemoteVersionNewer(currentVersion, tagName)) {
                        AppUpdateState.UpdateAvailable(currentVersion = currentVersion, release = info)
                    } else {
                        AppUpdateState.UpToDate(currentVersion = currentVersion, latestTag = tagName)
                    }
                }

                code == HttpURLConnection.HTTP_NOT_FOUND -> {
                    AppUpdateState.Error(UpdateErrorType.REPO_OR_RELEASE_NOT_FOUND)
                }

                code == HttpURLConnection.HTTP_FORBIDDEN || code == 429 -> {
                    AppUpdateState.Error(UpdateErrorType.RATE_LIMITED)
                }

                else -> {
                    AppUpdateState.Error(UpdateErrorType.NETWORK_ERROR, "HTTP $code")
                }
            }
        } catch (e: Exception) {
            AppUpdateState.Error(UpdateErrorType.NETWORK_ERROR, e.localizedMessage ?: "")
        } finally {
            conn?.disconnect()
        }
    }
}
