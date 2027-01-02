package io.github.bojiunwang.dreambar.ui.components

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.data.remote.GitHubReleaseInfo
import io.github.bojiunwang.dreambar.domain.model.AppLanguage
import io.github.bojiunwang.dreambar.ui.model.UiText
import io.github.bojiunwang.dreambar.system.InAppUpdateDownloadState
import io.github.bojiunwang.dreambar.system.InAppUpdateManager
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme
import io.github.bojiunwang.dreambar.ui.theme.tabular
import java.util.Locale

/**
 * 檔案層級：UI / GitHub Releases App 內更新彈窗（M3 Expressive）
 * 套用模式：Stateless Dialog Composable + In-App Streaming Download & FileProvider Installer
 * 原生 API：InAppUpdateManager、FileProvider、Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES
 *
 * 為什麼這樣設計（Why）：
 * 1. 有直接 APK 資產時支援 App 內即時串流下載、進度條顯示、隨時取消與直接喚起系統安裝器，
 *    免跳離瀏覽器再手動找下載資料夾。
 * 2. 若系統尚未授與「安裝未知應用程式」權限，清楚引導一鍵前往授權並於返回後直接安裝；
 *    同時保留「開啟 GitHub Release 頁面」作為備援。
 */
// BasicAlertDialog 在 alpha17 屬 ExperimentalMaterial3Api
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppUpdateDialog(
    currentVersion: String,
    release: GitHubReleaseInfo,
    downloadState: InAppUpdateDownloadState,
    onStartInAppDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstallReadyApk: () -> Unit,
    onDismiss: () -> Unit,
    isSameVersionRebuild: Boolean = false
) {
    val context = LocalContext.current
    val isDownloading = downloadState is InAppUpdateDownloadState.Downloading

    BasicAlertDialog(
        onDismissRequest = { if (!isDownloading) onDismiss() },
        properties = rememberExpressiveDialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = !isDownloading,
            dismissOnClickOutside = !isDownloading
        )
    ) {
        AppUpdateDialogContent(
            currentVersion = currentVersion,
            release = release,
            downloadState = downloadState,
            isSameVersionRebuild = isSameVersionRebuild,
            onStartInAppDownload = onStartInAppDownload,
            onCancelDownload = onCancelDownload,
            onInstallReadyApk = onInstallReadyApk,
            onOpenPermissionSettings = { InAppUpdateManager.openInstallPermissionSettings(context) },
            onOpenReleasePage = { openExternalUrl(context, release.htmlUrl) },
            onDismiss = onDismiss
        )
    }
}

/**
 * 抽離無 Window 包裝的對話框內容，供正式 `BasicAlertDialog` 與 `layoutlib` `@Preview` 共用。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun AppUpdateDialogContent(
    currentVersion: String,
    release: GitHubReleaseInfo,
    downloadState: InAppUpdateDownloadState,
    isSameVersionRebuild: Boolean,
    onStartInAppDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstallReadyApk: () -> Unit,
    onOpenPermissionSettings: () -> Unit,
    onOpenReleasePage: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hasDirectApk = !release.apkDownloadUrl.isNullOrBlank()
    val isDownloading = downloadState is InAppUpdateDownloadState.Downloading

    ExpressiveDialogSurface(
        modifier = modifier
            .padding(20.dp)
            .heightIn(max = 620.dp)
    ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(MaterialTheme.shapes.large)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.SystemUpdate,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(
                            if (isSameVersionRebuild) {
                                R.string.update_rebuild_dialog_title
                            } else {
                                R.string.update_dialog_title
                            }
                        ),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    ExpressiveBadge(
                        text = if (isSameVersionRebuild) {
                            stringResource(R.string.update_rebuild_version_badge, release.tagName)
                        } else {
                            "v$currentVersion → ${release.tagName}"
                        },
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        textStyle = MaterialTheme.typography.labelMediumEmphasized.tabular(),
                        horizontalPadding = 10.dp,
                        verticalPadding = 3.dp
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (hasDirectApk && release.apkFileName != null) {
                val sizeLabel = formatApkSize(release.apkSizeBytes)
                val shortSha = release.apkSha256?.take(8)?.takeIf { it.length == 8 }
                val infoParts = listOfNotNull(
                    release.apkFileName,
                    sizeLabel.takeIf { it.isNotEmpty() },
                    shortSha?.let { "SHA-256: $it" }
                )
                ExpressiveSurfacePanel(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    shape = MaterialTheme.shapes.large,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = infoParts.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            ExpressiveSurfacePanel(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                shape = MaterialTheme.shapes.large,
                contentPadding = PaddingValues(14.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 200.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.update_release_notes_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = release.releaseNotes.ifBlank {
                            stringResource(R.string.update_release_notes_empty)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // App 內下載狀態區（即時進度條 / 權限提示 / 錯誤提示）
            when (downloadState) {
                is InAppUpdateDownloadState.Downloading -> {
                    Spacer(modifier = Modifier.height(12.dp))
                    val dlOnContainer = MaterialTheme.colorScheme.onPrimaryContainer
                    ExpressiveSurfacePanel(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = dlOnContainer,
                        shape = MaterialTheme.shapes.large,
                        contentPadding = PaddingValues(14.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.update_downloading_title),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = dlOnContainer
                                )
                                if (downloadState.progress >= 0f) {
                                    Text(
                                        text = stringResource(
                                            R.string.update_downloading_percent,
                                            (downloadState.progress * 100f).toInt().coerceIn(0, 100)
                                        ),
                                        style = MaterialTheme.typography.labelLargeEmphasized.tabular(),
                                        color = dlOnContainer
                                    )
                                }
                            }
                            if (downloadState.progress >= 0f) {
                                ExpressiveLinearProgressBar(
                                    progress = downloadState.progress,
                                    activeColor = dlOnContainer,
                                    trackColor = dlOnContainer.copy(alpha = 0.22f),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            } else {
                                LinearWavyProgressIndicator(
                                    color = dlOnContainer,
                                    trackColor = dlOnContainer.copy(alpha = 0.22f),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            val downloadedStr = formatApkSize(downloadState.downloadedBytes).ifEmpty { "0.0 MB" }
                            val totalStr = formatApkSize(downloadState.totalBytes)
                            Text(
                                text = if (totalStr.isNotEmpty()) "$downloadedStr / $totalStr" else downloadedStr,
                                style = MaterialTheme.typography.labelSmall.tabular(),
                                color = dlOnContainer.copy(alpha = 0.78f)
                            )
                        }
                    }
                }

                is InAppUpdateDownloadState.PermissionRequired -> {
                    Spacer(modifier = Modifier.height(12.dp))
                    ExpressiveSurfacePanel(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        shape = MaterialTheme.shapes.large,
                        contentPadding = PaddingValues(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Security,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = stringResource(R.string.update_install_permission_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }

                is InAppUpdateDownloadState.Error -> {
                    Spacer(modifier = Modifier.height(12.dp))
                    ExpressiveSurfacePanel(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        shape = MaterialTheme.shapes.large,
                        contentPadding = PaddingValues(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            val errorText = when (val msg = downloadState.message) {
                                is UiText.StringResource -> msg.asString()
                                is UiText.DynamicString -> stringResource(R.string.update_download_failed, msg.value)
                            }
                            Text(
                                text = errorText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }

                else -> Unit
            }

            Spacer(modifier = Modifier.height(16.dp))

            // 主要動作按鈕：依目前 App 內更新階段切換
            when (downloadState) {
                is InAppUpdateDownloadState.Downloading -> {
                    ExpressiveButton(
                        onClick = onCancelDownload,
                        variant = ExpressiveButtonVariant.OUTLINED,
                        size = ExpressiveButtonSize.SMALL,
                        hasStartIcon = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("update_cancel_download_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.update_cancel_download))
                    }
                }

                is InAppUpdateDownloadState.PermissionRequired -> {
                    ExpressiveButton(
                        onClick = onOpenPermissionSettings,
                        variant = ExpressiveButtonVariant.FILLED,
                        size = ExpressiveButtonSize.SMALL,
                        hasStartIcon = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("update_open_permission_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Security,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.update_open_permission_settings))
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    ExpressiveButton(
                        onClick = onInstallReadyApk,
                        variant = ExpressiveButtonVariant.TONAL,
                        size = ExpressiveButtonSize.SMALL,
                        hasStartIcon = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("update_install_ready_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.InstallMobile,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.update_ready_install))
                    }
                }

                is InAppUpdateDownloadState.ReadyToInstall -> {
                    ExpressiveButton(
                        onClick = onInstallReadyApk,
                        variant = ExpressiveButtonVariant.FILLED,
                        size = ExpressiveButtonSize.SMALL,
                        hasStartIcon = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("update_install_ready_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.InstallMobile,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.update_ready_install))
                    }
                }

                is InAppUpdateDownloadState.Error -> {
                    ExpressiveButton(
                        onClick = {
                            if (hasDirectApk) onStartInAppDownload()
                            else onOpenReleasePage()
                        },
                        variant = ExpressiveButtonVariant.FILLED,
                        size = ExpressiveButtonSize.SMALL,
                        hasStartIcon = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("update_retry_download_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.update_retry_download))
                    }
                }

                InAppUpdateDownloadState.Idle -> {
                    ExpressiveButton(
                        onClick = {
                            if (hasDirectApk) {
                                onStartInAppDownload()
                            } else {
                                onOpenReleasePage()
                                onDismiss()
                            }
                        },
                        variant = ExpressiveButtonVariant.FILLED,
                        size = ExpressiveButtonSize.SMALL,
                        hasStartIcon = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("update_download_apk_btn")
                    ) {
                        Icon(
                            imageVector = if (hasDirectApk) Icons.Default.Download else Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            stringResource(
                                if (hasDirectApk) R.string.update_in_app_btn else R.string.update_open_release_page
                            )
                        )
                    }
                }
            }

            if (hasDirectApk && release.htmlUrl.isNotBlank() && !isDownloading) {
                Spacer(modifier = Modifier.height(8.dp))
                ExpressiveButton(
                    onClick = onOpenReleasePage,
                    variant = ExpressiveButtonVariant.OUTLINED,
                    size = ExpressiveButtonSize.SMALL,
                    hasStartIcon = true,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.update_open_release_page))
                }
            }

            if (!isDownloading) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    ExpressiveButton(
                        onClick = onDismiss,
                        variant = ExpressiveButtonVariant.TEXT,
                        size = ExpressiveButtonSize.SMALL,
                        modifier = Modifier.testTag("update_later_btn")
                    ) {
                        Text(stringResource(R.string.update_later_btn))
                    }
                }
            }
        }
}

fun openExternalUrl(context: Context, url: String) {
    try {
        val intent = Intent(Intent.ACTION_VIEW, url.toUri()).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (_: Throwable) {
    }
}

private fun formatApkSize(bytes: Long): String {
    if (bytes <= 0L) return ""
    val mb = bytes / (1024.0 * 1024.0)
    return String.format(Locale.US, "%.1f MB", mb)
}

@Preview(name = "AppUpdate Rebuild ZH-TW", locale = "zh-rTW", showBackground = true, widthDp = 412)
@Composable
private fun AppUpdateDialogRebuildPreviewZh() {
    InstallmentLedgerTheme(language = AppLanguage.ZH_TW, dynamicColor = false) {
        AppUpdateDialogContent(
            currentVersion = "1.1.7.3",
            release = GitHubReleaseInfo(
                tagName = "v1.1.7.3",
                versionName = "1.1.7.3",
                releaseTitle = "夢想進度條 Dream Bar v1.1.7.3",
                releaseNotes = "重新打包修復了小細節與圖示顯示。",
                htmlUrl = "https://github.com/BoJiunWang/Dream-Bar-Android/releases/tag/v1.1.7.3",
                apkDownloadUrl = "https://github.com/BoJiunWang/Dream-Bar-Android/releases/download/v1.1.7.3/Dream-Bar-v1.1.7.3.apk",
                apkFileName = "Dream-Bar-v1.1.7.3.apk",
                apkSizeBytes = 16_200_000L,
                publishedAt = "2027-01-02",
                apkSha256 = "a1b2c3d4e5f60718293a4b5c6d7e8f90112233445566778899aabbccddeeff00"
            ),
            downloadState = InAppUpdateDownloadState.Idle,
            isSameVersionRebuild = true,
            onStartInAppDownload = {},
            onCancelDownload = {},
            onInstallReadyApk = {},
            onOpenPermissionSettings = {},
            onOpenReleasePage = {},
            onDismiss = {}
        )
    }
}

@Preview(name = "AppUpdate Rebuild EN", locale = "en", showBackground = true, widthDp = 412)
@Composable
private fun AppUpdateDialogRebuildPreviewEn() {
    InstallmentLedgerTheme(language = AppLanguage.EN, dynamicColor = false) {
        AppUpdateDialogContent(
            currentVersion = "1.1.7.3",
            release = GitHubReleaseInfo(
                tagName = "v1.1.7.3",
                versionName = "1.1.7.3",
                releaseTitle = "Dream Bar v1.1.7.3",
                releaseNotes = "Updated build with fresh polish and fixes.",
                htmlUrl = "https://github.com/BoJiunWang/Dream-Bar-Android/releases/tag/v1.1.7.3",
                apkDownloadUrl = "https://github.com/BoJiunWang/Dream-Bar-Android/releases/download/v1.1.7.3/Dream-Bar-v1.1.7.3.apk",
                apkFileName = "Dream-Bar-v1.1.7.3.apk",
                apkSizeBytes = 16_200_000L,
                publishedAt = "2027-01-02",
                apkSha256 = "a1b2c3d4e5f60718293a4b5c6d7e8f90112233445566778899aabbccddeeff00"
            ),
            downloadState = InAppUpdateDownloadState.Idle,
            isSameVersionRebuild = true,
            onStartInAppDownload = {},
            onCancelDownload = {},
            onInstallReadyApk = {},
            onOpenPermissionSettings = {},
            onOpenReleasePage = {},
            onDismiss = {}
        )
    }
}
