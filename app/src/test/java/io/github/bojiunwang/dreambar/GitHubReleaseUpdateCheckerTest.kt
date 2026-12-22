package io.github.bojiunwang.dreambar

import io.github.bojiunwang.dreambar.data.remote.AppUpdateState
import io.github.bojiunwang.dreambar.data.remote.GitHubReleaseUpdateChecker
import io.github.bojiunwang.dreambar.data.remote.GitHubSpritePromptSyncer
import io.github.bojiunwang.dreambar.data.remote.SpritePromptSyncState
import io.github.bojiunwang.dreambar.data.remote.UpdateErrorType
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.HttpURLConnection

/**
 * 檔案層級：Test / 零 Token 無配額上限更新檢查與 Prompt 同步單元測試
 * 套用模式：Pure Unit Test + Fake Transport（完全隔離外部網路）
 *
 * 為什麼這樣設計（Why）：
 * 1. 驗證主路徑讀取靜態 `latest.json` 與 HTTP `ETag` / `304 Not Modified` 快取命中運作正常。
 * 2. 驗證舊版 Release 尚未附帶 `latest.json`（404）時，透過 `/releases/latest` 3xx Location 轉址鏈
 *    （含 repo 改名 301 → 302）與 APK `HEAD` 探測無縫完成更新檢查，全程零 `api.github.com` 呼叫。
 * 3. 驗證 `sanitizeTrustedGitHubUrl` 阻擋非 HTTPS 或非 GitHub 網域的異常連結，並驗證 Prompt 同步器直接下載與 Raw 備援。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GitHubReleaseUpdateCheckerTest {

    @Before
    fun setUp() {
        GitHubReleaseUpdateChecker.clearCacheForTesting()
    }

    @Test
    fun defaultGithubRepo_matchesRenamedRepository() {
        assertEquals("BoJiunWang/Dream-Bar-Android", GitHubReleaseUpdateChecker.DEFAULT_GITHUB_REPO)
    }

    @Test
    fun sanitizeTrustedGitHubUrl_allowsOnlyHttpsGitHubHosts() {
        assertEquals(
            "https://github.com/BoJiunWang/Dream-Bar-Android/releases/download/v1.0.7/Dream-Bar-v1.0.7.apk",
            GitHubReleaseUpdateChecker.sanitizeTrustedGitHubUrl(
                "https://github.com/BoJiunWang/Dream-Bar-Android/releases/download/v1.0.7/Dream-Bar-v1.0.7.apk"
            )
        )
        assertEquals(
            "https://objects.githubusercontent.com/some-asset",
            GitHubReleaseUpdateChecker.sanitizeTrustedGitHubUrl("https://objects.githubusercontent.com/some-asset")
        )
        assertNull(GitHubReleaseUpdateChecker.sanitizeTrustedGitHubUrl("http://github.com/a/b"))
        assertNull(GitHubReleaseUpdateChecker.sanitizeTrustedGitHubUrl("https://evil.example.com/fake.apk"))
        assertNull(GitHubReleaseUpdateChecker.sanitizeTrustedGitHubUrl("javascript:alert(1)"))
    }

    @Test
    fun extractTagFromRedirectLocation_parsesReleaseTagCleanly() {
        assertEquals(
            "v1.0.6.2",
            GitHubReleaseUpdateChecker.extractTagFromRedirectLocation(
                "https://github.com/BoJiunWang/Dream-Bar-Android/releases/tag/v1.0.6.2"
            )
        )
        assertEquals(
            "v1.0.7",
            GitHubReleaseUpdateChecker.extractTagFromRedirectLocation(
                "https://github.com/BoJiunWang/Dream-Bar-Android/releases/tag/v1.0.7?utm=1"
            )
        )
        assertNull(
            GitHubReleaseUpdateChecker.extractTagFromRedirectLocation(
                "https://github.com/BoJiunWang/Dream-Bar-Android/releases"
            )
        )
    }

    @Test
    fun checkLatestRelease_readsStaticManifestAndReusesEtag304Cache() = runTest {
        val manifestJson = """
            {
              "tag_name": "v1.0.7",
              "version_name": "1.0.7",
              "release_title": "夢想進度條 Dream Bar v1.0.7",
              "release_notes": "免 Token 零限制更新檢查",
              "html_url": "https://github.com/BoJiunWang/Dream-Bar-Android/releases/tag/v1.0.7",
              "apk_download_url": "https://github.com/BoJiunWang/Dream-Bar-Android/releases/download/v1.0.7/Dream-Bar-v1.0.7.apk",
              "apk_file_name": "Dream-Bar-v1.0.7.apk",
              "apk_size_bytes": 15432100,
              "published_at": "2026-12-22"
            }
        """.trimIndent()

        val observedEtags = mutableListOf<String?>()
        val transport = object : GitHubReleaseUpdateChecker.Transport {
            override fun getManifest(
                urlString: String,
                currentVersion: String,
                etag: String?
            ): GitHubReleaseUpdateChecker.HttpFetchResult {
                assertTrue(urlString.endsWith("/releases/latest/download/latest.json"))
                observedEtags += etag
                return if (etag == null) {
                    GitHubReleaseUpdateChecker.HttpFetchResult(
                        code = HttpURLConnection.HTTP_OK,
                        body = manifestJson,
                        etag = "\"manifest-etag-v107\""
                    )
                } else {
                    GitHubReleaseUpdateChecker.HttpFetchResult(code = HttpURLConnection.HTTP_NOT_MODIFIED)
                }
            }

            override fun peekLatestRedirect(urlString: String, currentVersion: String) =
                error("Should not fall back when latest.json succeeds")

            override fun headAsset(urlString: String, currentVersion: String) =
                error("Should not HEAD asset when latest.json succeeds")
        }

        val first = GitHubReleaseUpdateChecker.checkLatestReleaseInternal(
            currentVersion = "1.0.6.2",
            transport = transport
        )
        assertTrue(first is AppUpdateState.UpdateAvailable)
        val release = (first as AppUpdateState.UpdateAvailable).release
        assertEquals("v1.0.7", release.tagName)
        assertEquals(15432100L, release.apkSizeBytes)
        assertEquals("Dream-Bar-v1.0.7.apk", release.apkFileName)

        // 第二次自動帶入 ETag，收到 304 直接沿用快取
        val second = GitHubReleaseUpdateChecker.checkLatestReleaseInternal(
            currentVersion = "1.0.7",
            transport = transport
        )
        assertTrue(second is AppUpdateState.UpToDate)
        assertEquals("v1.0.7", (second as AppUpdateState.UpToDate).latestTag)
        assertEquals(listOf(null, "\"manifest-etag-v107\""), observedEtags)
    }

    @Test
    fun checkLatestRelease_fallsBackTo302RedirectAndHeadWhenManifestMissing() = runTest {
        var headUrlChecked: String? = null
        val transport = object : GitHubReleaseUpdateChecker.Transport {
            override fun getManifest(urlString: String, currentVersion: String, etag: String?) =
                GitHubReleaseUpdateChecker.HttpFetchResult(code = HttpURLConnection.HTTP_NOT_FOUND)

            override fun peekLatestRedirect(urlString: String, currentVersion: String) =
                GitHubReleaseUpdateChecker.HttpFetchResult(
                    code = HttpURLConnection.HTTP_MOVED_TEMP,
                    locationHeader = "https://github.com/BoJiunWang/Dream-Bar-Android/releases/tag/v1.0.8"
                )

            override fun headAsset(urlString: String, currentVersion: String): GitHubReleaseUpdateChecker.HttpFetchResult {
                headUrlChecked = urlString
                return GitHubReleaseUpdateChecker.HttpFetchResult(
                    code = HttpURLConnection.HTTP_OK,
                    contentLength = 14_000_000L
                )
            }
        }

        // 若遠端較新：以 302 取出 v1.0.8 並以 HEAD 驗證 APK 存在與大小
        val newerResult = GitHubReleaseUpdateChecker.checkLatestReleaseInternal(
            currentVersion = "1.0.6.2",
            transport = transport
        )
        assertTrue(newerResult is AppUpdateState.UpdateAvailable)
        val release = (newerResult as AppUpdateState.UpdateAvailable).release
        assertEquals("v1.0.8", release.tagName)
        assertEquals("Dream-Bar-v1.0.8.apk", release.apkFileName)
        assertEquals(14_000_000L, release.apkSizeBytes)
        assertEquals(
            "https://github.com/BoJiunWang/Dream-Bar-Android/releases/download/v1.0.8/Dream-Bar-v1.0.8.apk",
            headUrlChecked
        )

        // 若已為最新版：302 判定完直接回 UpToDate，免額外 HEAD 請求
        headUrlChecked = null
        val upToDate = GitHubReleaseUpdateChecker.checkLatestReleaseInternal(
            currentVersion = "1.0.8",
            transport = transport
        )
        assertTrue(upToDate is AppUpdateState.UpToDate)
        assertNull(headUrlChecked)
    }

    @Test
    fun checkLatestRelease_followsRepoRename301BeforeTag302Redirect() = runTest {
        val redirectUrls = mutableListOf<String>()
        var headUrlChecked: String? = null
        val transport = object : GitHubReleaseUpdateChecker.Transport {
            override fun getManifest(urlString: String, currentVersion: String, etag: String?) =
                GitHubReleaseUpdateChecker.HttpFetchResult(code = HttpURLConnection.HTTP_NOT_FOUND)

            override fun peekLatestRedirect(urlString: String, currentVersion: String): GitHubReleaseUpdateChecker.HttpFetchResult {
                redirectUrls += urlString
                return if (urlString.contains("Dream-Progress-Android")) {
                    GitHubReleaseUpdateChecker.HttpFetchResult(
                        code = HttpURLConnection.HTTP_MOVED_PERM,
                        locationHeader = "https://github.com/BoJiunWang/Dream-Bar-Android/releases/latest"
                    )
                } else {
                    GitHubReleaseUpdateChecker.HttpFetchResult(
                        code = HttpURLConnection.HTTP_MOVED_TEMP,
                        locationHeader = "https://github.com/BoJiunWang/Dream-Bar-Android/releases/tag/v1.0.8"
                    )
                }
            }

            override fun headAsset(urlString: String, currentVersion: String): GitHubReleaseUpdateChecker.HttpFetchResult {
                headUrlChecked = urlString
                return GitHubReleaseUpdateChecker.HttpFetchResult(
                    code = HttpURLConnection.HTTP_OK,
                    contentLength = 16_000_000L
                )
            }
        }

        val result = GitHubReleaseUpdateChecker.checkLatestReleaseInternal(
            rawRepoInput = "BoJiunWang/Dream-Progress-Android",
            currentVersion = "1.0.6.2",
            transport = transport
        )
        assertTrue(result is AppUpdateState.UpdateAvailable)
        val release = (result as AppUpdateState.UpdateAvailable).release
        assertEquals("v1.0.8", release.tagName)
        assertEquals(
            "https://github.com/BoJiunWang/Dream-Bar-Android/releases/tag/v1.0.8",
            release.htmlUrl
        )
        assertEquals(
            "https://github.com/BoJiunWang/Dream-Bar-Android/releases/download/v1.0.8/Dream-Bar-v1.0.8.apk",
            headUrlChecked
        )
        assertEquals(
            listOf(
                "https://github.com/BoJiunWang/Dream-Progress-Android/releases/latest",
                "https://github.com/BoJiunWang/Dream-Bar-Android/releases/latest"
            ),
            redirectUrls
        )
    }

    @Test
    fun checkLatestRelease_returnsNotFoundWhenNoReleaseExists() = runTest {
        val transport = object : GitHubReleaseUpdateChecker.Transport {
            override fun getManifest(urlString: String, currentVersion: String, etag: String?) =
                GitHubReleaseUpdateChecker.HttpFetchResult(code = HttpURLConnection.HTTP_NOT_FOUND)

            override fun peekLatestRedirect(urlString: String, currentVersion: String) =
                GitHubReleaseUpdateChecker.HttpFetchResult(code = HttpURLConnection.HTTP_NOT_FOUND)

            override fun headAsset(urlString: String, currentVersion: String) =
                error("Should not HEAD when release does not exist")
        }

        val result = GitHubReleaseUpdateChecker.checkLatestReleaseInternal(
            currentVersion = "1.0.6.2",
            transport = transport
        )
        assertEquals(UpdateErrorType.REPO_OR_RELEASE_NOT_FOUND, (result as AppUpdateState.Error).errorType)
    }

    @Test
    fun spritePromptSyncer_downloadsDirectAssetAndFallsBackToRawWithoutApiCalls() = runTest {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val realPromptJson = context.assets.open("dream_sprite_prompt.json")
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }
        val expectedParsed = io.github.bojiunwang.dreambar.domain.model.SpritePromptConfig.fromJsonString(realPromptJson)!!

        val requestedUrls = mutableListOf<String>()
        val updated = GitHubSpritePromptSyncer.checkAndFetchLatestPromptInternal(
            currentAssetName = null,
            currentVersion = "0.0.1-old"
        ) { url, _, _ ->
            requestedUrls += url
            // 模擬最新 prerelease 尚未上傳固定檔名 → 404，自動退回 raw.githubusercontent.com
            if (url.contains("/releases/download/")) {
                GitHubSpritePromptSyncer.HttpResponse(code = HttpURLConnection.HTTP_NOT_FOUND)
            } else {
                GitHubSpritePromptSyncer.HttpResponse(code = HttpURLConnection.HTTP_OK, body = realPromptJson)
            }
        }

        assertTrue(updated is SpritePromptSyncState.Updated)
        assertEquals(2, requestedUrls.size)
        assertTrue(requestedUrls.none { it.contains("api.github.com") })
        assertTrue(requestedUrls[0].endsWith("/releases/download/sprite-prompt-latest/dream-sprite-prompt-latest.json"))
        assertTrue(requestedUrls[1].contains("raw.githubusercontent.com"))

        // 若直接命中最新 prerelease 固定檔名且版本一致 → 直接回 UpToDate
        val upToDate = GitHubSpritePromptSyncer.checkAndFetchLatestPromptInternal(
            currentAssetName = null,
            currentVersion = expectedParsed.version
        ) { _, _, _ ->
            GitHubSpritePromptSyncer.HttpResponse(code = HttpURLConnection.HTTP_OK, body = realPromptJson)
        }
        assertTrue(upToDate is SpritePromptSyncState.UpToDate)
    }
}
