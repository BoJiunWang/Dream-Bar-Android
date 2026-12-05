package io.github.bojiunwang.dreamprogress.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.bojiunwang.dreamprogress.R
import io.github.bojiunwang.dreamprogress.data.remote.GitHubReleaseInfo
import io.github.bojiunwang.dreamprogress.ui.theme.monoNumericStyle
import java.util.Locale

/**
 * 檔案層級：UI / GitHub Releases 新版本更新提示彈窗（M3 Expressive）
 * 套用模式：Stateless Dialog Composable + Zero-Permission Browser Download Intent
 * 原生 API：Intent(Intent.ACTION_VIEW)
 *
 * 為什麼這樣設計（Why）：
 * 1. 全彈窗使用共用 `ExpressiveDialogSurface`、`ExpressiveBadge`、`ExpressiveSurfacePanel` 與
 *    `ExpressiveButton`，維持全專案統一的 M3 Expressive 視覺與彈簧形變回饋。
 * 2. 下載 APK 透過系統瀏覽器開啟 GitHub Release 資產連結，無需宣告敏感的安裝套件權限。
 */
@Composable
fun AppUpdateDialog(
    currentVersion: String,
    release: GitHubReleaseInfo,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val primaryUrl = release.apkDownloadUrl ?: release.htmlUrl
    val hasDirectApk = !release.apkDownloadUrl.isNullOrBlank()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        ExpressiveDialogSurface(
            modifier = Modifier
                .padding(20.dp)
                .heightIn(max = 580.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(16.dp))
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
                        text = stringResource(R.string.update_dialog_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    ExpressiveBadge(
                        text = "v$currentVersion → ${release.tagName}",
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        textStyle = monoNumericStyle(12f, FontWeight.Bold),
                        horizontalPadding = 10.dp,
                        verticalPadding = 3.dp
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (hasDirectApk && release.apkFileName != null) {
                val sizeLabel = formatApkSize(release.apkSizeBytes)
                ExpressiveSurfacePanel(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    cornerRadius = 16.dp,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = if (sizeLabel.isNotEmpty()) {
                            "${release.apkFileName} · $sizeLabel"
                        } else {
                            release.apkFileName
                        },
                        style = monoNumericStyle(12f, FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            ExpressiveSurfacePanel(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                cornerRadius = 18.dp,
                contentPadding = PaddingValues(14.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp)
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

            Spacer(modifier = Modifier.height(16.dp))

            ExpressiveButton(
                onClick = {
                    openExternalUrl(context, primaryUrl)
                    onDismiss()
                },
                variant = ExpressiveButtonVariant.FILLED,
                size = ExpressiveButtonSize.MEDIUM,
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
                        if (hasDirectApk) R.string.update_download_apk else R.string.update_open_release_page
                    )
                )
            }

            if (hasDirectApk && release.htmlUrl.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                ExpressiveButton(
                    onClick = { openExternalUrl(context, release.htmlUrl) },
                    variant = ExpressiveButtonVariant.OUTLINED,
                    size = ExpressiveButtonSize.SMALL,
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
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}

private fun formatApkSize(bytes: Long): String {
    if (bytes <= 0L) return ""
    val mb = bytes / (1024.0 * 1024.0)
    return String.format(Locale.US, "%.1f MB", mb)
}
