package io.github.bojiunwang.dreambar.data.remote

import io.github.bojiunwang.dreambar.domain.model.SpritePromptConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * 檔案層級：Data / 圓夢小精靈遠端 Prompt 偵測與熱更新服務（零 Token、無配額上限直接下載）
 * 套用模式：Remote Config Adapter + Safe Fallback Parser
 * 原生 API：HttpURLConnection + org.json + Kotlin Coroutines (Dispatchers.IO)
 *
 * 為什麼這樣設計（Why）：
 * 1. 直接從 `https://github.com/{repo}/releases/download/sprite-prompt-latest/dream-sprite-prompt-latest.json`
 *    抓取 GitHub Actions 發布的最新 Prompt JSON，完全不呼叫受 60 次／小時配額限制的 `api.github.com`，也不需要任何 Token。
 * 2. 若 `dream-sprite-prompt-latest.json` 尚未發布（404），自動平滑降級讀取 main 分支上的
 *    `https://raw.githubusercontent.com/{repo}/main/prompts/dream_sprite_prompt.json`，同樣免配額限制。
 * 3. 依據 JSON 內的 `publishedVersion`／`version` 比對本地版本，一致即回傳 `UpToDate`，更新才覆寫本地快取。
 */
sealed interface SpritePromptSyncState {
    data object Idle : SpritePromptSyncState
    data object Checking : SpritePromptSyncState
    data class Updated(val config: SpritePromptConfig) : SpritePromptSyncState
    data class UpToDate(val version: String) : SpritePromptSyncState
    data class Error(val detail: String) : SpritePromptSyncState
}

object GitHubSpritePromptSyncer {

    const val PROMPT_RELEASE_TAG = "sprite-prompt-latest"
    const val LATEST_ASSET_NAME = "dream-sprite-prompt-latest.json"

    internal data class HttpResponse(
        val code: Int,
        val body: String = "",
        val errorMessage: String = ""
    )

    /**
     * 偵測並下載最新圓夢小精靈 Prompt 設定：
     * - 優先抓取 Release 固定檔名 `dream-sprite-prompt-latest.json`（免 API 配額）。
     * - 若 404 則自動降級讀取 `raw.githubusercontent.com/.../prompts/dream_sprite_prompt.json`。
     */
    suspend fun checkAndFetchLatestPrompt(
        repoSlug: String = GitHubReleaseUpdateChecker.DEFAULT_GITHUB_REPO,
        currentAssetName: String?,
        currentVersion: String?,
        appVersion: String = "1.0"
    ): SpritePromptSyncState = checkAndFetchLatestPromptInternal(
        repoSlug = repoSlug,
        currentAssetName = currentAssetName,
        currentVersion = currentVersion,
        appVersion = appVersion,
        fetcher = ::httpGet
    )

    internal suspend fun checkAndFetchLatestPromptInternal(
        repoSlug: String = GitHubReleaseUpdateChecker.DEFAULT_GITHUB_REPO,
        currentAssetName: String?,
        currentVersion: String?,
        appVersion: String = "1.0",
        fetcher: (urlString: String, accept: String, userAgent: String) -> HttpResponse
    ): SpritePromptSyncState = withContext(Dispatchers.IO) {
        val normalizedRepo = GitHubReleaseUpdateChecker.normalizeRepoSlug(repoSlug)
            ?: return@withContext SpritePromptSyncState.Error("Invalid GitHub repository")

        val directReleaseUrl =
            "https://github.com/$normalizedRepo/releases/download/$PROMPT_RELEASE_TAG/$LATEST_ASSET_NAME"
        val userAgent = "DreamBar-Android/$appVersion"
        val releaseRes = fetcher(directReleaseUrl, "application/json", userAgent)

        when (releaseRes.code) {
            HttpURLConnection.HTTP_OK -> {
                val parsed = SpritePromptConfig.fromJsonString(
                    raw = releaseRes.body,
                    fallbackAssetName = LATEST_ASSET_NAME
                ) ?: return@withContext SpritePromptSyncState.Error("Prompt JSON format invalid")

                val resolvedAssetKey = "dream-sprite-prompt-${parsed.version}.json"
                val isSameVersion = !currentVersion.isNullOrBlank() && currentVersion == parsed.version
                val isSameAsset = !currentAssetName.isNullOrBlank() && currentAssetName == resolvedAssetKey
                if (isSameVersion || isSameAsset) {
                    SpritePromptSyncState.UpToDate(version = parsed.version)
                } else {
                    SpritePromptSyncState.Updated(parsed.copy(assetName = resolvedAssetKey))
                }
            }

            HttpURLConnection.HTTP_NOT_FOUND -> {
                // 尚未發布固定檔名資產時，自動降級讀取 main 分支上的 prompts/dream_sprite_prompt.json（一樣零 API 配額）
                fetchRawFallback(
                    normalizedRepo = normalizedRepo,
                    currentVersion = currentVersion,
                    userAgent = userAgent,
                    fetcher = fetcher
                )
            }

            429 -> {
                SpritePromptSyncState.Error("GitHub rate limit reached, please try again later.")
            }

            else -> {
                SpritePromptSyncState.Error(
                    releaseRes.errorMessage.ifBlank { "HTTP ${releaseRes.code}" }
                )
            }
        }
    }

    private fun fetchRawFallback(
        normalizedRepo: String,
        currentVersion: String?,
        userAgent: String,
        fetcher: (urlString: String, accept: String, userAgent: String) -> HttpResponse
    ): SpritePromptSyncState {
        val rawUrl = "https://raw.githubusercontent.com/$normalizedRepo/main/prompts/dream_sprite_prompt.json"
        val res = fetcher(rawUrl, "application/json", userAgent)
        if (res.code != HttpURLConnection.HTTP_OK) {
            return SpritePromptSyncState.Error(
                if (res.code == HttpURLConnection.HTTP_NOT_FOUND) {
                    "尚未在 GitHub 發布 Prompt 檔案（請先推送 prompts/dream_sprite_prompt.json）"
                } else {
                    res.errorMessage.ifBlank { "HTTP ${res.code}" }
                }
            )
        }
        val parsed = SpritePromptConfig.fromJsonString(
            raw = res.body,
            fallbackAssetName = "raw-main-dream_sprite_prompt.json"
        ) ?: return SpritePromptSyncState.Error("Prompt JSON format invalid")

        return if (!currentVersion.isNullOrBlank() && currentVersion == parsed.version) {
            SpritePromptSyncState.UpToDate(parsed.version)
        } else {
            SpritePromptSyncState.Updated(parsed)
        }
    }

    private fun httpGet(
        urlString: String,
        accept: String,
        userAgent: String
    ): HttpResponse {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL(urlString)
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = true
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Accept", accept)
                setRequestProperty("User-Agent", userAgent)
                useCaches = false
            }
            val code = conn.responseCode
            val body = if (code in 200..299) {
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } else {
                ""
            }
            HttpResponse(code = code, body = body)
        } catch (e: Exception) {
            HttpResponse(code = -1, errorMessage = e.localizedMessage ?: "Network error")
        } finally {
            conn?.disconnect()
        }
    }
}
