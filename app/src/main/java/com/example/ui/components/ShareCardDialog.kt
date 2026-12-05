package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.domain.model.BankSetting
import com.example.domain.model.InstallmentItem
import com.example.system.ShareCardRenderer

/**
 * 檔案層級：UI / 可分享進度卡片預覽彈窗（Zero-PII）
 * 套用模式：Presenter / Adapter Integration
 *
 * 為什麼這樣設計（Why）：
 * 讓使用者在分享前先預覽即時換算的分期進度卡片（支援淺／深色風格切換），
 * 確認完全不含個資（Email、姓名）後，一鍵產出高解析度 PNG 呼叫 Android ShareSheet。
 */
@Composable
fun ShareCardDialog(
    item: InstallmentItem,
    bankSetting: BankSetting?,
    isEnglish: Boolean,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var darkCard by remember { mutableStateOf(true) }

    val previewBitmap = remember(item, bankSetting, darkCard, isEnglish) {
        ShareCardRenderer.renderInstallmentCardBitmap(
            item = item,
            bankSetting = bankSetting,
            darkTheme = darkCard,
            isEnglish = isEnglish
        )
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = stringResource(R.string.share_card_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.share_card_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(12.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !darkCard,
                        onClick = { darkCard = false },
                        label = { Text(stringResource(R.string.share_card_light)) },
                        modifier = Modifier.testTag("share_card_light_chip")
                    )
                    FilterChip(
                        selected = darkCard,
                        onClick = { darkCard = true },
                        label = { Text(stringResource(R.string.share_card_dark)) },
                        modifier = Modifier.testTag("share_card_dark_chip")
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Image(
                    bitmap = previewBitmap.asImageBitmap(),
                    contentDescription = item.itemName,
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1080f / 640f)
                        .clip(RoundedCornerShape(16.dp))
                )

                Spacer(modifier = Modifier.height(18.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.action_close))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            ShareCardRenderer.shareCardImage(context, previewBitmap, item.itemName)
                        },
                        modifier = Modifier.testTag("share_card_confirm_btn")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.share_card_action))
                    }
                }
            }
        }
    }
}
