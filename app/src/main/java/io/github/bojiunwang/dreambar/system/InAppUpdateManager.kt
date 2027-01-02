package io.github.bojiunwang.dreambar.system

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.compose.runtime.Immutable
import io.github.bojiunwang.dreambar.ui.model.UiText
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import io.github.bojiunwang.dreambar.core.CrashReporter
import io.github.bojiunwang.dreambar.data.remote.GitHubReleaseInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * 檔案層級：System / App 內更新下載與系統安裝管理層
 * 套用模式：Stateless Service + Unidirectional Progress Callback
 * 原生 API：HttpURLConnection 串流下載、FileProvider、PackageManager.canRequestPackageInstalls()、
 *           Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES、Intent.ACTION_VIEW (package-archive)
 *
 * 為什麼這樣設計（Why）：
 * GitHub Releases 發布的 APK 並非透過 Play Console 託管，無法直接呼叫 Play Core AppUpdateManager；
 * 因此以串流下載至私有 cacheDir/updates/ 搭配即時進度回報、取消中斷與 FileProvider 安全授予安裝權限，
 * 實現免跳離瀏覽器的 App 內更新體驗，並在未授權未知來源安裝時引導使用者開啟系統權限頁。
 */
@Immutable
data class InstalledApkFingerprint(
    val apkSha256: String?,
    val signingCertSha256: String?
)

@Immutable
sealed interface InAppUpdateDownloadState {
    data object Idle : InAppUpdateDownloadState

    data class Downloading(
        val downloadedBytes: Long,
        val totalBytes: Long,
        val progress: Float
    ) : InAppUpdateDownloadState

    data class ReadyToInstall(
        val apkFilePath: String,
        val fileName: String
    ) : InAppUpdateDownloadState

    data class PermissionRequired(
        val apkFilePath: String,
        val fileName: String
    ) : InAppUpdateDownloadState

    data class Error(
        val message: UiText
    ) : InAppUpdateDownloadState
}

enum class ApkInstallLaunchResult {
    LAUNCHED,
    PERMISSION_REQUIRED,
    FAILED
}

object InAppUpdateManager {

    private const val UPDATES_DIR = "updates"
    private const val MAX_REDIRECTS = 5
    private const val BUFFER_SIZE = 16 * 1024
    private const val PROGRESS_EMIT_STEP_BYTES = 64 * 1024L
    private val SHA256_REGEX = Regex("^[0-9a-f]{64}$")

    @Volatile
    private var cachedInstalledFingerprint: InstalledApkFingerprint? = null

    /**
     * 計算目前裝置上已安裝 APK 的 SHA-256 檔案指紋與簽章憑證 SHA-256（進程內快取）。
     *
     * 為什麼這樣設計（Why）：
     * 同一版號（`versionName` 相同）在 GitHub 重新打包並覆蓋發布時，僅靠版號無法察覺內容已變動；
     * 同時比對簽章憑證指紋可防止本機 debug APK 誤偵測到線上 release APK，避免下載後無法覆蓋安裝。
     */
    suspend fun computeInstalledApkFingerprint(appContext: Context): InstalledApkFingerprint {
        cachedInstalledFingerprint?.let { return it }
        return withContext(Dispatchers.IO) {
            cachedInstalledFingerprint?.let { return@withContext it }
            val apkPath = appContext.applicationInfo?.sourceDir
                ?.takeIf { it.isNotBlank() }
                ?: appContext.applicationInfo?.publicSourceDir?.takeIf { it.isNotBlank() }
            val apkSha256 = apkPath?.let { path -> computeFileSha256(File(path)) }
            val signingCertSha256 = computeInstalledSigningCertSha256(appContext)
            InstalledApkFingerprint(
                apkSha256 = apkSha256,
                signingCertSha256 = signingCertSha256
            ).also { cachedInstalledFingerprint = it }
        }
    }

    internal fun computeFileSha256(file: File): String? {
        if (!file.exists() || !file.isFile || !file.canRead()) return null
        return runCatching {
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(BUFFER_SIZE)
            FileInputStream(file).use { input ->
                while (true) {
                    val read = input.read(buffer)
                    if (read == -1) break
                    digest.update(buffer, 0, read)
                }
            }
            digest.digest().toLowerHex()
        }.getOrNull()
    }

    private fun computeInstalledSigningCertSha256(appContext: Context): String? {
        return runCatching {
            val pkgInfo = appContext.packageManager.getPackageInfo(
                appContext.packageName,
                PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
            )
            val signerBytes = pkgInfo.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
                ?: return@runCatching null
            MessageDigest.getInstance("SHA-256").digest(signerBytes).toLowerHex()
        }.getOrNull()
    }

    private fun ByteArray.toLowerHex(): String = buildString(size * 2) {
        for (b in this@toLowerHex) {
            val v = b.toInt() and 0xFF
            append("0123456789abcdef"[v ushr 4])
            append("0123456789abcdef"[v and 0x0F])
        }
    }

    /**
     * 在背景 IO 執行緒串流下載 GitHub Release APK 至 cacheDir/updates/，支援協程取消與進度回報。
     */
    suspend fun downloadApk(
        appContext: Context,
        release: GitHubReleaseInfo,
        onStateChange: (InAppUpdateDownloadState) -> Unit
    ): File? = withContext(Dispatchers.IO) {
        val downloadUrl = release.apkDownloadUrl?.takeIf { it.isNotBlank() }
            ?: run {
                onStateChange(InAppUpdateDownloadState.Error(UiText.DynamicString("No direct APK asset available")))
                return@withContext null
            }

        val updatesDir = File(appContext.cacheDir, UPDATES_DIR).apply { mkdirs() }
        // 清理舊版快取 APK，避免佔用裝置空間
        updatesDir.listFiles()?.forEach { old ->
            if (old.isFile && (old.name.endsWith(".apk") || old.name.endsWith(".part"))) {
                old.delete()
            }
        }

        val rawName = release.apkFileName?.takeIf { it.isNotBlank() }
            ?: "dream-bar-${release.tagName}.apk"
        val safeFileName = rawName.replace(Regex("[^a-zA-Z0-9._\\-]"), "_")
            .let { if (it.endsWith(".apk", ignoreCase = true)) it else "$it.apk" }
        val partFile = File(updatesDir, "$safeFileName.part")
        val targetFile = File(updatesDir, safeFileName)

        var connection: HttpURLConnection? = null
        try {
            onStateChange(
                InAppUpdateDownloadState.Downloading(
                    downloadedBytes = 0L,
                    totalBytes = release.apkSizeBytes.coerceAtLeast(0L),
                    progress = 0f
                )
            )

            connection = openFollowingRedirects(downloadUrl)
            val statusCode = connection.responseCode
            if (statusCode !in 200..299) {
                throw IllegalStateException("HTTP $statusCode")
            }

            val contentLength = connection.contentLengthLong
                .takeIf { it > 0L }
                ?: release.apkSizeBytes.coerceAtLeast(0L)

            var downloaded = 0L
            var lastEmitted = 0L
            val buffer = ByteArray(BUFFER_SIZE)

            connection.inputStream.use { input ->
                FileOutputStream(partFile).use { output ->
                    while (true) {
                        if (!currentCoroutineContext().isActive) {
                            throw CancellationException("APK download cancelled by user")
                        }
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (downloaded - lastEmitted >= PROGRESS_EMIT_STEP_BYTES ||
                            (contentLength > 0L && downloaded >= contentLength)
                        ) {
                            lastEmitted = downloaded
                            val progress = if (contentLength > 0L) {
                                (downloaded.toFloat() / contentLength.toFloat()).coerceIn(0f, 1f)
                            } else {
                                -1f
                            }
                            onStateChange(
                                InAppUpdateDownloadState.Downloading(
                                    downloadedBytes = downloaded,
                                    totalBytes = contentLength,
                                    progress = progress
                                )
                            )
                        }
                    }
                    output.flush()
                }
            }

            if (targetFile.exists()) targetFile.delete()
            if (!partFile.renameTo(targetFile)) {
                partFile.copyTo(targetFile, overwrite = true)
                partFile.delete()
            }

            // 若遠端 manifest 提供有效 SHA-256，安裝前驗證下載檔完整性防止傳輸損毀或置換
            val expectedSha = release.apkSha256?.trim()?.lowercase()?.takeIf { SHA256_REGEX.matches(it) }
            if (expectedSha != null) {
                val actualSha = computeFileSha256(targetFile)
                if (actualSha == null || !actualSha.equals(expectedSha, ignoreCase = true)) {
                    targetFile.delete()
                    val mismatch = IllegalStateException(
                        "APK SHA-256 mismatch (expected ${expectedSha.take(8)}, got ${actualSha?.take(8) ?: "null"})"
                    )
                    CrashReporter.recordNonFatal("InAppUpdateChecksumMismatch", mismatch)
                    onStateChange(InAppUpdateDownloadState.Error(UiText.DynamicString("SHA-256 verification failed")))
                    return@withContext null
                }
            }

            onStateChange(
                InAppUpdateDownloadState.ReadyToInstall(
                    apkFilePath = targetFile.absolutePath,
                    fileName = safeFileName
                )
            )
            targetFile
        } catch (cancel: CancellationException) {
            partFile.delete()
            throw cancel
        } catch (e: Exception) {
            partFile.delete()
            CrashReporter.recordNonFatal("InAppUpdateDownload", e)
            onStateChange(
                InAppUpdateDownloadState.Error(UiText.DynamicString(e.localizedMessage ?: "Download failed"))
            )
            null
        } finally {
            connection?.disconnect()
        }
    }

    /**
     * 檢查安裝權限並透過 FileProvider 喚起 Android 系統套件安裝程式。
     */
    fun launchApkInstaller(context: Context, apkFile: File): ApkInstallLaunchResult {
        if (!apkFile.exists() || apkFile.length() <= 0L) {
            return ApkInstallLaunchResult.FAILED
        }
        if (!context.packageManager.canRequestPackageInstalls()) {
            return ApkInstallLaunchResult.PERMISSION_REQUIRED
        }
        return try {
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(installIntent)
            ApkInstallLaunchResult.LAUNCHED
        } catch (e: Exception) {
            CrashReporter.recordNonFatal("InAppUpdateInstall", e)
            ApkInstallLaunchResult.FAILED
        }
    }

    /**
     * 開啟本 App 專屬的「安裝未知應用程式」系統設定頁面。
     */
    fun openInstallPermissionSettings(context: Context) {
        runCatching {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                "package:${context.packageName}".toUri()
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure { e ->
            CrashReporter.recordNonFatal("InAppUpdatePermissionSettings", e)
        }
    }

    private fun openFollowingRedirects(initialUrl: String): HttpURLConnection {
        var currentUrl = initialUrl
        repeat(MAX_REDIRECTS) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = true
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("Accept", "application/octet-stream")
                setRequestProperty("User-Agent", "DreamBar-Android-Updater")
            }
            val code = conn.responseCode
            if (code in 300..399) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IllegalStateException("Redirect missing Location header")
                }
                currentUrl = location
            } else {
                return conn
            }
        }
        throw IllegalStateException("Too many redirects while downloading APK")
    }
}
