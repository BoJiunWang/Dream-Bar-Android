package io.github.bojiunwang.dreambar.data.remote

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

/**
 * 檔案層級：Data / 零 Token、無配額上限的遠端版本檢查服務（GitHub Releases 靜態 `latest.json` 清單）
 * 套用模式：Remote Data Source + Pure Version Comparator + Zero-Quota Static Manifest + ETag Cache
 * 原生 API：HttpURLConnection + org.json + Kotlin Coroutines (Dispatchers.IO)
 *
 * 為什麼這樣設計（Why）：
 * 1. GitHub REST API（`api.github.com`）未登入每小時僅 60 次配額，且公開發布的 APK 絕不應內嵌 Personal Access Token
 *    （避免遭反組譯外洩或被 GitHub Secret Scanning 自動撤銷）。
 * 2. 自 1.1.0 基準版本起，統一透過 GitHub Actions 發版隨附的靜態清單
 *    `https://github.com/{slug}/releases/latest/download/latest.json` 檢查更新，
 *    並搭配 `If-None-Match` ETag 條件快取節省流量，已移除舊版 `/releases/latest` 轉址探測相容鏈。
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
    val publishedAt: String,
    val apkSha256: String? = null,
    val signingCertSha256: String? = null,
    val publishedAtUtc: String = ""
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
    data class UpdateAvailable(
        val currentVersion: String,
        val release: GitHubReleaseInfo,
        val isSameVersionRebuild: Boolean = false
    ) : AppUpdateState
    data class Error(val errorType: UpdateErrorType, val detail: String = "") : AppUpdateState
}

object GitHubReleaseUpdateChecker {

    const val DEFAULT_GITHUB_REPO = "BoJiunWang/Dream-Bar-Android"
    const val MANIFEST_FILE_NAME = "latest.json"

    private val REPO_SLUG_REGEX = Regex("^[A-Za-z0-9._-]+/[A-Za-z0-9._-]+$")
    private val SHA256_HEX_REGEX = Regex("^[0-9a-f]{64}$")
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
        val errorMessage: String = ""
    )

    internal interface Transport {
        fun getManifest(urlString: String, currentVersion: String, etag: String?): HttpFetchResult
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
     * 語意化版本號比對：回傳 `< 0` 表示遠端較舊、`0` 表示版號相同、`> 0` 表示遠端較新。
     */
    fun compareVersions(currentVersion: String, remoteTag: String): Int {
        val currentParts = parseNumericVersion(currentVersion)
        val remoteParts = parseNumericVersion(remoteTag)
        if (remoteParts.isEmpty()) return -1
        val maxLen = maxOf(currentParts.size, remoteParts.size)
        for (i in 0 until maxLen) {
            val cur = currentParts.getOrElse(i) { 0 }
            val rem = remoteParts.getOrElse(i) { 0 }
            if (rem > cur) return 1
            if (rem < cur) return -1
        }
        return 0
    }

    /**
     * 語意化版本號比對：遠端版本大於目前版本時回傳 true（例如 current=1.1.0, remote=v1.1.1 -> true）。
     */
    fun isRemoteVersionNewer(currentVersion: String, remoteTag: String): Boolean =
        compareVersions(currentVersion, remoteTag) > 0

    /**
     * 判斷相同版號的遠端 APK 是否為重新打包的新內容：
     * 1. 雙方皆具備合法 64 碼 SHA-256 且不相等；
     * 2. 若雙方皆提供簽章憑證 SHA-256，則必須一致（避免本機 debug APK 誤偵測線上 release APK）。
     */
    internal fun isSameVersionRebuild(
        remoteInfo: GitHubReleaseInfo,
        installedApkSha256: String?,
        installedSigningCertSha256: String?
    ): Boolean {
        val remoteApkSha = remoteInfo.apkSha256?.trim()?.lowercase()?.takeIf { SHA256_HEX_REGEX.matches(it) }
            ?: return false
        val localApkSha = installedApkSha256?.trim()?.lowercase()?.takeIf { SHA256_HEX_REGEX.matches(it) }
            ?: return false
        if (remoteApkSha == localApkSha) return false

        val remoteCert = remoteInfo.signingCertSha256?.trim()?.lowercase()?.takeIf { SHA256_HEX_REGEX.matches(it) }
        val localCert = installedSigningCertSha256?.trim()?.lowercase()?.takeIf { SHA256_HEX_REGEX.matches(it) }
        if (remoteCert != null && localCert != null && remoteCert != localCert) return false

        return true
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
     * 直接讀取無次數上限的靜態 `latest.json` 清單（搭配 ETag 條件快取與同版號 SHA-256 重打包偵測）。
     */
    suspend fun checkLatestRelease(
        rawRepoInput: String = DEFAULT_GITHUB_REPO,
        currentVersion: String,
        installedApkSha256: String? = null,
        installedSigningCertSha256: String? = null
    ): AppUpdateState = checkLatestReleaseInternal(
        rawRepoInput = rawRepoInput,
        currentVersion = currentVersion,
        installedApkSha256 = installedApkSha256,
        installedSigningCertSha256 = installedSigningCertSha256,
        transport = DefaultTransport
    )

    internal suspend fun checkLatestReleaseInternal(
        rawRepoInput: String = DEFAULT_GITHUB_REPO,
        currentVersion: String,
        installedApkSha256: String? = null,
        installedSigningCertSha256: String? = null,
        transport: Transport
    ): AppUpdateState = withContext(Dispatchers.IO) {
        val slug = normalizeRepoSlug(rawRepoInput)
            ?: return@withContext AppUpdateState.Error(UpdateErrorType.INVALID_REPO)

        val manifestUrl = "https://github.com/$slug/releases/latest/download/$MANIFEST_FILE_NAME"
        val cachedEntry = etagCache[slug]
        val manifestRes = transport.getManifest(manifestUrl, currentVersion, cachedEntry?.etag)

        when {
            manifestRes.code == HttpURLConnection.HTTP_NOT_MODIFIED && cachedEntry != null -> {
                resolveVersionState(
                    currentVersion = currentVersion,
                    info = cachedEntry.info,
                    installedApkSha256 = installedApkSha256,
                    installedSigningCertSha256 = installedSigningCertSha256
                )
            }

            manifestRes.code == HttpURLConnection.HTTP_OK -> {
                val info = runCatching { parseStaticManifestJson(slug = slug, body = manifestRes.body) }.getOrNull()
                    ?: return@withContext AppUpdateState.Error(UpdateErrorType.REPO_OR_RELEASE_NOT_FOUND)

                manifestRes.etag?.takeIf { it.isNotBlank() }?.let { etag ->
                    etagCache[slug] = CachedReleaseEntry(etag = etag, info = info)
                }
                resolveVersionState(
                    currentVersion = currentVersion,
                    info = info,
                    installedApkSha256 = installedApkSha256,
                    installedSigningCertSha256 = installedSigningCertSha256
                )
            }

            manifestRes.code == HttpURLConnection.HTTP_NOT_FOUND -> {
                AppUpdateState.Error(UpdateErrorType.REPO_OR_RELEASE_NOT_FOUND)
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

    private fun resolveVersionState(
        currentVersion: String,
        info: GitHubReleaseInfo,
        installedApkSha256: String?,
        installedSigningCertSha256: String?
    ): AppUpdateState {
        val cmp = compareVersions(currentVersion, info.tagName)
        return when {
            cmp > 0 -> AppUpdateState.UpdateAvailable(
                currentVersion = currentVersion,
                release = info,
                isSameVersionRebuild = false
            )
            cmp == 0 && isSameVersionRebuild(info, installedApkSha256, installedSigningCertSha256) ->
                AppUpdateState.UpdateAvailable(
                    currentVersion = currentVersion,
                    release = info,
                    isSameVersionRebuild = true
                )
            else -> AppUpdateState.UpToDate(currentVersion = currentVersion, latestTag = info.tagName)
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
        val apkSha256 = json.optString("apk_sha256", "").trim().lowercase()
            .takeIf { SHA256_HEX_REGEX.matches(it) }
        val signingCertSha256 = json.optString("signing_cert_sha256", "").trim().lowercase()
            .takeIf { SHA256_HEX_REGEX.matches(it) }
        val publishedAtUtc = json.optString("published_at_utc", "").trim()

        return GitHubReleaseInfo(
            tagName = tagName,
            versionName = cleanVersion,
            releaseTitle = title,
            releaseNotes = notes,
            htmlUrl = htmlUrl,
            apkDownloadUrl = apkDownloadUrl,
            apkFileName = apkFileName,
            apkSizeBytes = apkSizeBytes,
            publishedAt = publishedAt,
            apkSha256 = apkSha256,
            signingCertSha256 = signingCertSha256,
            publishedAtUtc = publishedAtUtc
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
                    setRequestProperty("Cache-Control", "no-cache")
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
    }
}
