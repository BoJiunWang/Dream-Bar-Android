package io.github.bojiunwang.dreambar.data.remote

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.util.concurrent.ConcurrentHashMap

/**
 * 檔案層級：Data / 零 Token、無配額上限的遠端版本檢查服務（GitHub Releases 靜態清單＋轉址備援）
 * 套用模式：Remote Data Source + Pure Version Comparator + Two-Tier Zero-Quota Strategy + ETag Cache
 * 原生 API：HttpURLConnection + org.json + Kotlin Coroutines (Dispatchers.IO)
 *
 * 為什麼這樣設計（Why）：
 * 1. GitHub REST API（`api.github.com`）未登入每小時僅 60 次配額，且公開發布的 APK 絕不應內嵌 Personal Access Token
 *    （避免遭反組譯外洩或被 GitHub Secret Scanning 自動撤銷）。
 * 2. 改採兩段式「完全不呼叫 `api.github.com`」策略，達成零 Token、無 60 次／小時上限：
 *    - 主路徑：直接下載 GitHub Actions 發版隨附的靜態清單 `https://github.com/{slug}/releases/latest/download/latest.json`
 *      （並搭配 `If-None-Match` ETag 條件快取進一步省流量）。
 *    - 向下相容備援：若既有舊版 Release 尚未附帶 `latest.json`（404），改探測 `https://github.com/{slug}/releases/latest`
 *      的 HTTP 3xx `Location` 標頭（支援 repo 改名後多跳 301 → 302 轉址鏈）解析最新 Tag，再以 `HEAD` 驗證對應 APK 檔名與大小，
 *      一樣完全免 API 配額。
 * 3. 對外部解析出的下載與頁面 URL 強制校驗 HTTPS 與 GitHub 官方網域白名單，避免不可信重導向。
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

    const val DEFAULT_GITHUB_REPO = "BoJiunWang/Dream-Bar-Android"
    const val MANIFEST_FILE_NAME = "latest.json"

    private const val MAX_REDIRECT_HOPS = 3

    private val REPO_SLUG_REGEX = Regex("^[A-Za-z0-9._-]+/[A-Za-z0-9._-]+$")
    private val ALLOWED_GITHUB_HOSTS = setOf(
        "github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com"
    )

    private data class CachedReleaseEntry(
        val etag: String,
        val info: GitHubReleaseInfo
    )

    internal data class HttpFetchResult(
        val code: Int,
        val body: String = "",
        val etag: String? = null,
        val locationHeader: String? = null,
        val contentLength: Long = -1L,
        val errorMessage: String = ""
    )

    internal interface Transport {
        fun getManifest(urlString: String, currentVersion: String, etag: String?): HttpFetchResult
        fun peekLatestRedirect(urlString: String, currentVersion: String): HttpFetchResult
        fun headAsset(urlString: String, currentVersion: String): HttpFetchResult
    }

    /** 依正規化 repo slug 快取最新靜態清單 ETag 與 Release 資訊，304 直接沿用免重下載。 */
    private val etagCache = ConcurrentHashMap<String, CachedReleaseEntry>()

    internal fun clearCacheForTesting() {
        etagCache.clear()
    }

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

    /**
     * 驗證清單內的外部連結是否為安全的 HTTPS GitHub 網域，防止惡意或格式異常 URL。
     */
    fun sanitizeTrustedGitHubUrl(rawUrl: String?): String? {
        val trimmed = rawUrl?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val parsed = runCatching { URL(trimmed) }.getOrNull() ?: return null
        if (!parsed.protocol.equals("https", ignoreCase = true)) return null
        val host = parsed.host.lowercase()
        val trusted = host in ALLOWED_GITHUB_HOSTS || host.endsWith(".githubusercontent.com")
        return if (trusted) trimmed else null
    }

    /**
     * 從 `https://github.com/{slug}/releases/latest` 的 302 Location 標頭解析最新 Release Tag 名稱。
     */
    fun extractTagFromRedirectLocation(location: String?): String? {
        val raw = location?.trim().orEmpty()
        if (raw.isEmpty()) return null
        val marker = "/releases/tag/"
        val idx = raw.indexOf(marker)
        if (idx < 0) return null
        val encodedTag = raw.substring(idx + marker.length)
            .substringBefore('?')
            .substringBefore('#')
            .trim('/')
        if (encodedTag.isEmpty()) return null
        return runCatching { URLDecoder.decode(encodedTag, Charsets.UTF_8.name()) }
            .getOrDefault(encodedTag)
            .takeIf { it.isNotBlank() }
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
     * 查詢指定 GitHub Public Repo 的最新正式 Release：
     * 優先讀取無次數上限的靜態 `latest.json` 清單；若舊版尚未附帶清單，自動退回無上限的 `/releases/latest` 轉址探測。
     */
    suspend fun checkLatestRelease(
        rawRepoInput: String = DEFAULT_GITHUB_REPO,
        currentVersion: String
    ): AppUpdateState = checkLatestReleaseInternal(
        rawRepoInput = rawRepoInput,
        currentVersion = currentVersion,
        transport = DefaultTransport
    )

    internal suspend fun checkLatestReleaseInternal(
        rawRepoInput: String = DEFAULT_GITHUB_REPO,
        currentVersion: String,
        transport: Transport
    ): AppUpdateState = withContext(Dispatchers.IO) {
        val slug = normalizeRepoSlug(rawRepoInput)
            ?: return@withContext AppUpdateState.Error(UpdateErrorType.INVALID_REPO)

        val manifestUrl = "https://github.com/$slug/releases/latest/download/$MANIFEST_FILE_NAME"
        val cachedEntry = etagCache[slug]
        val manifestRes = transport.getManifest(manifestUrl, currentVersion, cachedEntry?.etag)

        when {
            manifestRes.code == HttpURLConnection.HTTP_NOT_MODIFIED && cachedEntry != null -> {
                resolveVersionState(currentVersion = currentVersion, info = cachedEntry.info)
            }

            manifestRes.code == HttpURLConnection.HTTP_OK -> {
                val info = runCatching { parseStaticManifestJson(slug = slug, body = manifestRes.body) }.getOrNull()
                    ?: return@withContext fallbackViaLatestRedirect(
                        slug = slug,
                        currentVersion = currentVersion,
                        transport = transport
                    )

                manifestRes.etag?.takeIf { it.isNotBlank() }?.let { etag ->
                    etagCache[slug] = CachedReleaseEntry(etag = etag, info = info)
                }
                resolveVersionState(currentVersion = currentVersion, info = info)
            }

            manifestRes.code == HttpURLConnection.HTTP_NOT_FOUND -> {
                // 向下相容尚未附帶 latest.json 的既有 Release：透過 3xx Location 轉址偵測版本（一樣零 API 配額）
                fallbackViaLatestRedirect(
                    slug = slug,
                    currentVersion = currentVersion,
                    transport = transport
                )
            }

            manifestRes.code == 429 -> {
                AppUpdateState.Error(UpdateErrorType.RATE_LIMITED)
            }

            manifestRes.code > 0 -> {
                AppUpdateState.Error(UpdateErrorType.NETWORK_ERROR, "HTTP ${manifestRes.code}")
            }

            else -> {
                AppUpdateState.Error(UpdateErrorType.NETWORK_ERROR, manifestRes.errorMessage)
            }
        }
    }

    /**
     * 追蹤 `/releases/latest` 轉址鏈（最多 [MAX_REDIRECT_HOPS] 跳），
     * 同時相容 Repo 改名後 GitHub 回傳的 301（舊 slug → 新 slug `/releases/latest`）再接 302（→ `/releases/tag/vX.Y.Z`）。
     */
    private fun fallbackViaLatestRedirect(
        slug: String,
        currentVersion: String,
        transport: Transport
    ): AppUpdateState {
        var currentUrl = "https://github.com/$slug/releases/latest"
        var effectiveSlug = slug
        var hops = 0

        while (hops < MAX_REDIRECT_HOPS) {
            val redirectRes = transport.peekLatestRedirect(currentUrl, currentVersion)
            when {
                redirectRes.code in 300..399 -> {
                    val rawLocation = redirectRes.locationHeader?.trim().orEmpty()
                    if (rawLocation.isEmpty()) {
                        return AppUpdateState.Error(UpdateErrorType.REPO_OR_RELEASE_NOT_FOUND)
                    }

                    // 先解析相對／絕對轉址並驗證 HTTPS GitHub 官方網域白名單，避免不可信重導向
                    val resolvedLocation = runCatching { URL(URL(currentUrl), rawLocation).toString() }.getOrNull()
                        ?: return AppUpdateState.Error(UpdateErrorType.REPO_OR_RELEASE_NOT_FOUND)
                    val safeLocation = sanitizeTrustedGitHubUrl(resolvedLocation)
                        ?: return AppUpdateState.Error(UpdateErrorType.REPO_OR_RELEASE_NOT_FOUND)

                    val tagName = extractTagFromRedirectLocation(safeLocation)
                    if (tagName != null) {
                        normalizeRepoSlug(safeLocation.substringBefore("/releases/tag/"))?.let {
                            effectiveSlug = it
                        }

                        if (!isRemoteVersionNewer(currentVersion, tagName)) {
                            return AppUpdateState.UpToDate(currentVersion = currentVersion, latestTag = tagName)
                        }

                        // 若偵測到較新版本，以 HEAD 檢查約定檔名 APK 是否存在（免呼叫 api.github.com）
                        val expectedApkName = "Dream-Bar-$tagName.apk"
                        val expectedApkUrl = "https://github.com/$effectiveSlug/releases/download/$tagName/$expectedApkName"
                        val headRes = transport.headAsset(expectedApkUrl, currentVersion)
                        val apkExists = headRes.code in 200..299
                        val cleanVersion = tagName.removePrefix("v").removePrefix("V").ifBlank { tagName }

                        val info = GitHubReleaseInfo(
                            tagName = tagName,
                            versionName = cleanVersion,
                            releaseTitle = "夢想進度條 Dream Bar $tagName",
                            releaseNotes = "",
                            htmlUrl = "https://github.com/$effectiveSlug/releases/tag/$tagName",
                            apkDownloadUrl = if (apkExists) expectedApkUrl else null,
                            apkFileName = if (apkExists) expectedApkName else null,
                            apkSizeBytes = if (apkExists && headRes.contentLength > 0L) headRes.contentLength else 0L,
                            publishedAt = ""
                        )
                        return AppUpdateState.UpdateAvailable(currentVersion = currentVersion, release = info)
                    }

                    // 尚未指向 tag（例如 repo 改名 301 轉到新 slug 的 /releases/latest），繼續追蹤下一跳
                    if (safeLocation == currentUrl) {
                        return AppUpdateState.Error(UpdateErrorType.REPO_OR_RELEASE_NOT_FOUND)
                    }
                    if (safeLocation.contains("/releases/")) {
                        normalizeRepoSlug(safeLocation.substringBefore("/releases/"))?.let {
                            effectiveSlug = it
                        }
                    }
                    currentUrl = safeLocation
                    hops++
                }

                redirectRes.code == HttpURLConnection.HTTP_NOT_FOUND || redirectRes.code == HttpURLConnection.HTTP_OK -> {
                    return AppUpdateState.Error(UpdateErrorType.REPO_OR_RELEASE_NOT_FOUND)
                }

                redirectRes.code == 429 -> {
                    return AppUpdateState.Error(UpdateErrorType.RATE_LIMITED)
                }

                redirectRes.code > 0 -> {
                    return AppUpdateState.Error(UpdateErrorType.NETWORK_ERROR, "HTTP ${redirectRes.code}")
                }

                else -> {
                    return AppUpdateState.Error(UpdateErrorType.NETWORK_ERROR, redirectRes.errorMessage)
                }
            }
        }

        return AppUpdateState.Error(UpdateErrorType.REPO_OR_RELEASE_NOT_FOUND)
    }

    private fun resolveVersionState(
        currentVersion: String,
        info: GitHubReleaseInfo
    ): AppUpdateState {
        return if (isRemoteVersionNewer(currentVersion, info.tagName)) {
            AppUpdateState.UpdateAvailable(currentVersion = currentVersion, release = info)
        } else {
            AppUpdateState.UpToDate(currentVersion = currentVersion, latestTag = info.tagName)
        }
    }

    private fun parseStaticManifestJson(slug: String, body: String): GitHubReleaseInfo {
        val json = JSONObject(body)
        val tagName = json.optString("tag_name", "").trim()
        require(tagName.isNotEmpty()) { "Missing tag_name in latest.json" }

        val cleanVersion = json.optString("version_name", "").trim()
            .ifBlank { tagName.removePrefix("v").removePrefix("V").ifBlank { tagName } }
        val title = json.optString("release_title", "").trim()
            .ifBlank { json.optString("name", "").trim().ifBlank { tagName } }
        val notes = json.optString("release_notes", "").trim()
            .ifBlank { json.optString("body", "").trim() }
        val defaultHtmlUrl = "https://github.com/$slug/releases/tag/$tagName"
        val htmlUrl = sanitizeTrustedGitHubUrl(json.optString("html_url", "")) ?: defaultHtmlUrl
        val apkDownloadUrl = sanitizeTrustedGitHubUrl(json.optString("apk_download_url", ""))
        val apkFileName = json.optString("apk_file_name", "").trim().takeIf { it.isNotEmpty() }
        val apkSizeBytes = json.optLong("apk_size_bytes", 0L).coerceAtLeast(0L)
        val publishedAt = json.optString("published_at", "").trim().take(10)

        return GitHubReleaseInfo(
            tagName = tagName,
            versionName = cleanVersion,
            releaseTitle = title,
            releaseNotes = notes,
            htmlUrl = htmlUrl,
            apkDownloadUrl = apkDownloadUrl,
            apkFileName = apkFileName,
            apkSizeBytes = apkSizeBytes,
            publishedAt = publishedAt
        )
    }

    private object DefaultTransport : Transport {
        override fun getManifest(
            urlString: String,
            currentVersion: String,
            etag: String?
        ): HttpFetchResult {
            var conn: HttpURLConnection? = null
            return try {
                val url = URL(urlString)
                conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    instanceFollowRedirects = true
                    connectTimeout = 10_000
                    readTimeout = 10_000
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("User-Agent", "DreamBar-Android/$currentVersion")
                    if (!etag.isNullOrBlank()) {
                        setRequestProperty("If-None-Match", etag)
                    }
                    useCaches = false
                }
                val code = conn.responseCode
                val body = if (code == HttpURLConnection.HTTP_OK) {
                    conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                } else {
                    ""
                }
                val responseEtag = conn.getHeaderField("ETag")?.trim()?.takeIf { it.isNotEmpty() }
                HttpFetchResult(code = code, body = body, etag = responseEtag)
            } catch (e: Exception) {
                HttpFetchResult(code = -1, errorMessage = e.localizedMessage ?: "")
            } finally {
                conn?.disconnect()
            }
        }

        override fun peekLatestRedirect(
            urlString: String,
            currentVersion: String
        ): HttpFetchResult {
            var conn: HttpURLConnection? = null
            return try {
                val url = URL(urlString)
                conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "HEAD"
                    instanceFollowRedirects = false
                    connectTimeout = 10_000
                    readTimeout = 10_000
                    setRequestProperty("User-Agent", "DreamBar-Android/$currentVersion")
                    useCaches = false
                }
                val code = conn.responseCode
                val location = conn.getHeaderField("Location")
                HttpFetchResult(code = code, locationHeader = location)
            } catch (e: Exception) {
                HttpFetchResult(code = -1, errorMessage = e.localizedMessage ?: "")
            } finally {
                conn?.disconnect()
            }
        }

        override fun headAsset(
            urlString: String,
            currentVersion: String
        ): HttpFetchResult {
            var conn: HttpURLConnection? = null
            return try {
                val url = URL(urlString)
                conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "HEAD"
                    instanceFollowRedirects = true
                    connectTimeout = 10_000
                    readTimeout = 10_000
                    setRequestProperty("User-Agent", "DreamBar-Android/$currentVersion")
                    useCaches = false
                }
                val code = conn.responseCode
                val length = conn.contentLengthLong
                HttpFetchResult(code = code, contentLength = length)
            } catch (e: Exception) {
                HttpFetchResult(code = -1, errorMessage = e.localizedMessage ?: "")
            } finally {
                conn?.disconnect()
            }
        }
    }
}
