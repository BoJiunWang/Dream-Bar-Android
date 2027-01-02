package io.github.bojiunwang.dreambar

import io.github.bojiunwang.dreambar.data.remote.AppUpdateState
import io.github.bojiunwang.dreambar.data.remote.GitHubReleaseUpdateChecker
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
 * 檔案層級：Test / 零 Token 無配額上限更新檢查單元測試
 * 套用模式：Pure Unit Test + Fake Transport（完全隔離外部網路）
 *
 * 為什麼這樣設計（Why）：
 * 1. 驗證主路徑讀取靜態 `latest.json` 與 HTTP `ETag` / `304 Not Modified` 快取命中運作正常。
 * 2. 驗證 `latest.json` 不存在（404）或內容毀損時直接回傳 `REPO_OR_RELEASE_NOT_FOUND`，不再觸發舊版轉址鏈。
 * 3. 驗證 `sanitizeTrustedGitHubUrl` 阻擋非 HTTPS 或非 GitHub 網域的異常連結。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GitHubReleaseUpdateCheckerTest {

    @Before
    fun setUp() {
        GitHubReleaseUpdateChecker.clearCacheForTesting()
    }

    @Test
    fun defaultGithubRepo_matchesRepository() {
        assertEquals("BoJiunWang/Dream-Bar-Android", GitHubReleaseUpdateChecker.DEFAULT_GITHUB_REPO)
    }

    @Test
    fun sanitizeTrustedGitHubUrl_allowsOnlyHttpsGitHubHosts() {
        assertEquals(
            "https://github.com/BoJiunWang/Dream-Bar-Android/releases/download/v1.1.1/Dream-Bar-v1.1.1.apk",
            GitHubReleaseUpdateChecker.sanitizeTrustedGitHubUrl(
                "https://github.com/BoJiunWang/Dream-Bar-Android/releases/download/v1.1.1/Dream-Bar-v1.1.1.apk"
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
    fun checkLatestRelease_readsStaticManifestAndReusesEtag304Cache() = runTest {
        val manifestJson = """
            {
              "tag_name": "v1.1.1",
              "version_name": "1.1.1",
              "release_title": "夢想進度條 Dream Bar v1.1.1",
              "release_notes": "免 Token 零限制靜態清單更新檢查",
              "html_url": "https://github.com/BoJiunWang/Dream-Bar-Android/releases/tag/v1.1.1",
              "apk_download_url": "https://github.com/BoJiunWang/Dream-Bar-Android/releases/download/v1.1.1/Dream-Bar-v1.1.1.apk",
              "apk_file_name": "Dream-Bar-v1.1.1.apk",
              "apk_size_bytes": 15432100,
              "published_at": "2026-12-23"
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
                        etag = "\"manifest-etag-v111\""
                    )
                } else {
                    GitHubReleaseUpdateChecker.HttpFetchResult(code = HttpURLConnection.HTTP_NOT_MODIFIED)
                }
            }
        }

        val first = GitHubReleaseUpdateChecker.checkLatestReleaseInternal(
            currentVersion = "1.1.0",
            transport = transport
        )
        assertTrue(first is AppUpdateState.UpdateAvailable)
        val release = (first as AppUpdateState.UpdateAvailable).release
        assertEquals("v1.1.1", release.tagName)
        assertEquals(15432100L, release.apkSizeBytes)
        assertEquals("Dream-Bar-v1.1.1.apk", release.apkFileName)

        // 第二次自動帶入 ETag，收到 304 直接沿用快取
        val second = GitHubReleaseUpdateChecker.checkLatestReleaseInternal(
            currentVersion = "1.1.1",
            transport = transport
        )
        assertTrue(second is AppUpdateState.UpToDate)
        assertEquals("v1.1.1", (second as AppUpdateState.UpToDate).latestTag)
        assertEquals(listOf(null, "\"manifest-etag-v111\""), observedEtags)
    }

    @Test
    fun checkLatestRelease_returnsNotFoundWhenManifestMissingOrInvalid() = runTest {
        val missingTransport = object : GitHubReleaseUpdateChecker.Transport {
            override fun getManifest(urlString: String, currentVersion: String, etag: String?) =
                GitHubReleaseUpdateChecker.HttpFetchResult(code = HttpURLConnection.HTTP_NOT_FOUND)
        }
        val missingResult = GitHubReleaseUpdateChecker.checkLatestReleaseInternal(
            currentVersion = "1.1.0",
            transport = missingTransport
        )
        assertEquals(UpdateErrorType.REPO_OR_RELEASE_NOT_FOUND, (missingResult as AppUpdateState.Error).errorType)

        val brokenTransport = object : GitHubReleaseUpdateChecker.Transport {
            override fun getManifest(urlString: String, currentVersion: String, etag: String?) =
                GitHubReleaseUpdateChecker.HttpFetchResult(
                    code = HttpURLConnection.HTTP_OK,
                    body = """{"version_name":"1.1.1"}""" // 缺少必要 tag_name
                )
        }
        val brokenResult = GitHubReleaseUpdateChecker.checkLatestReleaseInternal(
            currentVersion = "1.1.0",
            transport = brokenTransport
        )
        assertEquals(UpdateErrorType.REPO_OR_RELEASE_NOT_FOUND, (brokenResult as AppUpdateState.Error).errorType)
    }

    @Test
    fun checkLatestRelease_detectsSameVersionRebuildWhenShaDiffersAndCertMatches() = runTest {
        val localApkSha = "a".repeat(64)
        val remoteApkSha = "b".repeat(64)
        val certSha = "c".repeat(64)
        val manifestJson = """
            {
              "tag_name": "v1.1.7.3",
              "version_name": "1.1.7.3",
              "release_title": "夢想進度條 Dream Bar v1.1.7.3",
              "release_notes": "同版號重新打包測試",
              "apk_download_url": "https://github.com/BoJiunWang/Dream-Bar-Android/releases/download/v1.1.7.3/Dream-Bar-v1.1.7.3.apk",
              "apk_file_name": "Dream-Bar-v1.1.7.3.apk",
              "apk_size_bytes": 16000000,
              "apk_sha256": "$remoteApkSha",
              "signing_cert_sha256": "$certSha",
              "published_at": "2027-01-02",
              "published_at_utc": "2027-01-02T08:00:00Z"
            }
        """.trimIndent()
        val transport = object : GitHubReleaseUpdateChecker.Transport {
            override fun getManifest(urlString: String, currentVersion: String, etag: String?) =
                GitHubReleaseUpdateChecker.HttpFetchResult(
                    code = HttpURLConnection.HTTP_OK,
                    body = manifestJson,
                    etag = "\"etag-rebuild-1\""
                )
        }

        val rebuildResult = GitHubReleaseUpdateChecker.checkLatestReleaseInternal(
            currentVersion = "1.1.7.3",
            installedApkSha256 = localApkSha,
            installedSigningCertSha256 = certSha,
            transport = transport
        )
        assertTrue(rebuildResult is AppUpdateState.UpdateAvailable)
        val available = rebuildResult as AppUpdateState.UpdateAvailable
        assertTrue(available.isSameVersionRebuild)
        assertEquals(remoteApkSha, available.release.apkSha256)

        // 相同 apk_sha256 -> 已是最新
        val sameShaResult = GitHubReleaseUpdateChecker.checkLatestReleaseInternal(
            currentVersion = "1.1.7.3",
            installedApkSha256 = remoteApkSha,
            installedSigningCertSha256 = certSha,
            transport = transport
        )
        assertTrue(sameShaResult is AppUpdateState.UpToDate)

        // 簽章憑證不同（例如本機 debug vs 線上 release）-> 不誤報
        val diffCertResult = GitHubReleaseUpdateChecker.checkLatestReleaseInternal(
            currentVersion = "1.1.7.3",
            installedApkSha256 = localApkSha,
            installedSigningCertSha256 = "d".repeat(64),
            transport = transport
        )
        assertTrue(diffCertResult is AppUpdateState.UpToDate)

        // 遠端版號較舊 -> 永不降版
        val olderVersionResult = GitHubReleaseUpdateChecker.checkLatestReleaseInternal(
            currentVersion = "1.1.8.0",
            installedApkSha256 = localApkSha,
            installedSigningCertSha256 = certSha,
            transport = transport
        )
        assertTrue(olderVersionResult is AppUpdateState.UpToDate)
    }

    @Test
    fun checkLatestRelease_sameVersionWithoutRemoteShaReturnsUpToDate() = runTest {
        val manifestJson = """
            {
              "tag_name": "v1.1.7.3",
              "version_name": "1.1.7.3",
              "apk_file_name": "Dream-Bar-v1.1.7.3.apk",
              "apk_size_bytes": 16000000
            }
        """.trimIndent()
        val transport = object : GitHubReleaseUpdateChecker.Transport {
            override fun getManifest(urlString: String, currentVersion: String, etag: String?) =
                GitHubReleaseUpdateChecker.HttpFetchResult(code = HttpURLConnection.HTTP_OK, body = manifestJson)
        }
        val result = GitHubReleaseUpdateChecker.checkLatestReleaseInternal(
            currentVersion = "1.1.7.3",
            installedApkSha256 = "a".repeat(64),
            installedSigningCertSha256 = "c".repeat(64),
            transport = transport
        )
        assertTrue(result is AppUpdateState.UpToDate)
    }

    @Test
    fun checkLatestRelease_replacesCachedEtagWhenSameTagRepublished() = runTest {
        val oldSha = "1".repeat(64)
        val newSha = "2".repeat(64)
        val certSha = "3".repeat(64)
        var callCount = 0
        val transport = object : GitHubReleaseUpdateChecker.Transport {
            override fun getManifest(urlString: String, currentVersion: String, etag: String?): GitHubReleaseUpdateChecker.HttpFetchResult {
                callCount += 1
                return when (callCount) {
                    1 -> GitHubReleaseUpdateChecker.HttpFetchResult(
                        code = HttpURLConnection.HTTP_OK,
                        body = """{"tag_name":"v1.1.7.3","version_name":"1.1.7.3","apk_sha256":"$oldSha","signing_cert_sha256":"$certSha"}""",
                        etag = "\"etag-1\""
                    )
                    2 -> GitHubReleaseUpdateChecker.HttpFetchResult(code = HttpURLConnection.HTTP_NOT_MODIFIED)
                    else -> GitHubReleaseUpdateChecker.HttpFetchResult(
                        code = HttpURLConnection.HTTP_OK,
                        body = """{"tag_name":"v1.1.7.3","version_name":"1.1.7.3","apk_sha256":"$newSha","signing_cert_sha256":"$certSha"}""",
                        etag = "\"etag-2\""
                    )
                }
            }
        }
        val first = GitHubReleaseUpdateChecker.checkLatestReleaseInternal(
            currentVersion = "1.1.7.3",
            installedApkSha256 = oldSha,
            installedSigningCertSha256 = certSha,
            transport = transport
        )
        assertTrue(first is AppUpdateState.UpToDate)

        val second = GitHubReleaseUpdateChecker.checkLatestReleaseInternal(
            currentVersion = "1.1.7.3",
            installedApkSha256 = oldSha,
            installedSigningCertSha256 = certSha,
            transport = transport
        )
        assertTrue(second is AppUpdateState.UpToDate)

        val third = GitHubReleaseUpdateChecker.checkLatestReleaseInternal(
            currentVersion = "1.1.7.3",
            installedApkSha256 = oldSha,
            installedSigningCertSha256 = certSha,
            transport = transport
        )
        assertTrue(third is AppUpdateState.UpdateAvailable)
        assertTrue((third as AppUpdateState.UpdateAvailable).isSameVersionRebuild)
        assertEquals(newSha, third.release.apkSha256)
    }
}
