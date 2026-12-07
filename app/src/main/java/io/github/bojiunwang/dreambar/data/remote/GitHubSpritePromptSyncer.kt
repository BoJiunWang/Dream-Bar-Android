package io.github.bojiunwang.dreambar.data.remote

import io.github.bojiunwang.dreambar.domain.model.SpritePromptConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * 檔案層級：Data / 圓夢小精靈遠端 Prompt 偵測與熱更新服務（GitHub Actions + Releases API）
 * 套用模式：Remote Config Adapter + Safe Fallback Parser
 * 原生 API：HttpURLConnection + org.json + Kotlin Coroutines (Dispatchers.IO)
 *
 * 為什麼這樣設計（Why）：
 * 1. 當開發者在 GitHub 修改 `prompts/dream_sprite_prompt.json` 時，GitHub Actions 會自動將新版本
 *    `dream-sprite-prompt-<version>.json` 發布至專屬 prerelease 標籤 `sprite-prompt-latest`，並刪除所有舊檔。
 * 2. App 啟動或使用者在設定手動點擊偵測時，查詢 `/releases/tags/sprite-prompt-latest`（公開 API 免 Token），
 *    比對最新資產檔名與版本號；若發現新版即下載並覆寫本地快取，取代舊 Prompt，立即生效。
 * 3. 採用 `prerelease` 專屬標籤，絕不干擾既有 APK 版本檢查所使用的 `/releases/latest`。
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
    private const val ASSET_PREFIX = "dream-sprite-prompt-"
    private const val ASSET_SUFFIX = ".json"

    /**
     * 偵測 GitHub `sprite-prompt-latest` Release 上最新的 Prompt 檔案連結：
     * - 若資產檔名與目前本地相同，直接回傳 `UpToDate`（省流量）。
     * - 若偵測到新版資產檔案，下載並驗證後回傳 `Updated`，由呼叫端覆寫取代舊快取。
     * - 若 `sprite-prompt-latest` 尚未建立（404），自動嘗試讀取 main 分支上的 `prompts/dream_sprite_prompt.json` 作為備援。
     */
    suspend fun checkAndFetchLatestPrompt(
        repoSlug: String = GitHubReleaseUpdateChecker.DEFAULT_GITHUB_REPO,
        currentAssetName: String?,
        currentVersion: String?,
        appVersion: String = "1.0"
    ): SpritePromptSyncState = withContext(Dispatchers.IO) {
        val normalizedRepo = GitHubReleaseUpdateChecker.normalizeRepoSlug(repoSlug)
            ?: return@withContext SpritePromptSyncState.Error("Invalid GitHub repository")

        val releaseUrl = "https://api.github.com/repos/$normalizedRepo/releases/tags/$PROMPT_RELEASE_TAG"
        val releaseRes = httpGet(
            urlString = releaseUrl,
            accept = "application/vnd.github+json",
            userAgent = "DreamBar-Android/$appVersion"
        )

        when (releaseRes.code) {
            HttpURLConnection.HTTP_OK -> {
                val root = runCatching { JSONObject(releaseRes.body) }.getOrNull()
                    ?: return@withContext SpritePromptSyncState.Error("Invalid release JSON")

                val assets = root.optJSONArray("assets")
                var latestAssetName: String? = null
                var latestDownloadUrl: String? = null
                var latestUpdatedAt = ""

                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.optJSONObject(i) ?: continue
                        val name = asset.optString("name", "")
                        if (name.startsWith(ASSET_PREFIX) && name.endsWith(ASSET_SUFFIX, ignoreCase = true)) {
                            val updatedAt = asset.optString("updated_at", "")
                            val downloadUrl = asset.optString("browser_download_url", "").trim()
                            if (downloadUrl.isNotEmpty() && (latestAssetName == null || updatedAt >= latestUpdatedAt)) {
                                latestAssetName = name
                                latestDownloadUrl = downloadUrl
                                latestUpdatedAt = updatedAt
                            }
                        }
                    }
                }

                if (latestAssetName == null || latestDownloadUrl == null) {
                    return@withContext fetchRawFallback(
                        normalizedRepo = normalizedRepo,
                        currentVersion = currentVersion,
                        appVersion = appVersion
                    )
                }

                // 檔名相同（含版本與內容 Hash）代表已是最新，免重複下載
                if (!currentAssetName.isNullOrBlank() && currentAssetName == latestAssetName) {
                    return@withContext SpritePromptSyncState.UpToDate(
                        version = currentVersion?.takeIf { it.isNotBlank() } ?: latestAssetName
                    )
                }

                val fileRes = httpGet(
                    urlString = latestDownloadUrl,
                    accept = "application/json",
                    userAgent = "DreamBar-Android/$appVersion"
                )
                if (fileRes.code != HttpURLConnection.HTTP_OK) {
                    return@withContext SpritePromptSyncState.Error("Download failed (HTTP ${fileRes.code})")
                }

                val parsed = SpritePromptConfig.fromJsonString(
                    raw = fileRes.body,
                    fallbackAssetName = latestAssetName
                ) ?: return@withContext SpritePromptSyncState.Error("Prompt JSON format invalid")

                SpritePromptSyncState.Updated(parsed.copy(assetName = latestAssetName))
            }

            HttpURLConnection.HTTP_NOT_FOUND -> {
                // 尚未觸發過 GitHub Action 時，平滑備援檢查 repo 內的 prompts/dream_sprite_prompt.json
                fetchRawFallback(
                    normalizedRepo = normalizedRepo,
                    currentVersion = currentVersion,
                    appVersion = appVersion
                )
            }

            HttpURLConnection.HTTP_FORBIDDEN, 429 -> {
                SpritePromptSyncState.Error("GitHub API rate limit reached, please try again later.")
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
        appVersion: String
    ): SpritePromptSyncState {
        val rawUrl = "https://raw.githubusercontent.com/$normalizedRepo/main/prompts/dream_sprite_prompt.json"
        val res = httpGet(
            urlString = rawUrl,
            accept = "application/json",
            userAgent = "DreamBar-Android/$appVersion"
        )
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

    private data class HttpResponse(
        val code: Int,
        val body: String = "",
        val errorMessage: String = ""
    )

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
                setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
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
