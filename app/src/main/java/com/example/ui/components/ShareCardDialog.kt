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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
 * 檔案層級：UI / 可分享進度卡片預覽彈窗（M3 Expressive 版本，Zero-PII）
 * 套用模式：Presenter / Adapter Integration
 *
 * 為什麼這樣設計（Why）：
 * 以 M3 Expressive 高層級表面（surfaceContainerHigh）、Connected Button Group（淺色／深色卡片切換）
 * 與 Shape-Morphing 按鈕呈現無個資 PNG 分享預覽。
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
            shape = RoundedCornerShape(32.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.padding(22.dp)) {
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

                Spacer(modifier = Modifier.height(14.dp))

                ExpressiveConnectedButtonGroup(
                    items = listOf(false, true),
                    selectedItem = darkCard,
                    onItemSelected = { darkCard = it },
                    labelProvider = { isDark ->
                        stringResource(
                            if (isDark) R.string.share_card_dark else R.string.share_card_light
                        )
                    },
                    iconProvider = { isDark ->
                        if (isDark) Icons.Default.DarkMode else Icons.Default.LightMode
                    },
                    tagProvider = { isDark ->
                        if (isDark) "share_card_dark_chip" else "share_card_light_chip"
                    },
                    equalWeights = true
                )

                Spacer(modifier = Modifier.height(14.dp))

                Image(
                    bitmap = previewBitmap.asImageBitmap(),
                    contentDescription = item.itemName,
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1080f / 640f)
                        .clip(RoundedCornerShape(20.dp))
                )

                Spacer(modifier = Modifier.height(18.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    ExpressiveButton(
                        onClick = onDismiss,
                        variant = ExpressiveButtonVariant.TEXT,
                        size = ExpressiveButtonSize.SMALL
                    ) {
                        Text(stringResource(R.string.action_close))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    ExpressiveButton(
                        onClick = {
                            ShareCardRenderer.shareCardImage(context, previewBitmap, item.itemName)
                        },
                        variant = ExpressiveButtonVariant.FILLED,
                        size = ExpressiveButtonSize.SMALL,
                        modifier = Modifier.testTag("share_card_confirm_btn")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.share_card_action))
                    }
                }
            }
        }
    }
}
