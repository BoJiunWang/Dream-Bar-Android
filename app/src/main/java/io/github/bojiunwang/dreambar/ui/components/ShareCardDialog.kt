package io.github.bojiunwang.dreambar.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import io.github.bojiunwang.dreambar.ui.theme.DarkColors
import io.github.bojiunwang.dreambar.ui.theme.LightColors
import io.github.bojiunwang.dreambar.ui.theme.semanticColors
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.system.ShareCardRenderer

/**
 * 檔案層級：UI / 可分享進度卡片預覽彈窗（M3 Expressive 版本，Zero-PII）
 * 套用模式：Presenter / Adapter Integration
 *
 * 為什麼這樣設計（Why）：
 * 以 M3 Expressive 高層級表面（surfaceContainerHigh）、Connected Button Group（淺色／深色卡片切換）
 * 與 Shape-Morphing 按鈕呈現無個資 PNG 分享預覽。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareCardDialog(
    item: InstallmentItem,
    bankSetting: BankSetting?,
    isEnglish: Boolean,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var darkCard by remember { mutableStateOf(true) }

    val semantic = MaterialTheme.semanticColors
    val cardPalette = remember(darkCard, semantic) {
        if (darkCard) {
            ShareCardRenderer.CardPalette(
                gradientStart = DarkColors.background.toArgb(),
                gradientEnd = DarkColors.surfaceContainerHigh.toArgb(),
                primary = DarkColors.primary.toArgb(),
                primaryContainer = DarkColors.primaryContainer.toArgb(),
                onSurface = DarkColors.onSurface.toArgb(),
                onSurfaceVariant = DarkColors.onSurfaceVariant.toArgb(),
                paidOff = semantic.paidOff.toArgb(),
                almostDone = semantic.almostDone.toArgb()
            )
        } else {
            ShareCardRenderer.CardPalette(
                gradientStart = LightColors.surfaceContainerLowest.toArgb(),
                gradientEnd = LightColors.background.toArgb(),
                primary = LightColors.primary.toArgb(),
                primaryContainer = LightColors.primaryContainer.toArgb(),
                onSurface = LightColors.onSurface.toArgb(),
                onSurfaceVariant = LightColors.onSurfaceVariant.toArgb(),
                paidOff = semantic.paidOff.toArgb(),
                almostDone = semantic.almostDone.toArgb()
            )
        }
    }

    val previewBitmap = remember(item, bankSetting, darkCard, isEnglish, cardPalette) {
        ShareCardRenderer.renderInstallmentCardBitmap(
            item = item,
            bankSetting = bankSetting,
            darkTheme = darkCard,
            isEnglish = isEnglish,
            palette = cardPalette
        )
    }

    BasicAlertDialog(
        onDismissRequest = onDismiss,
        properties = rememberExpressiveDialogProperties()
    ) {
        ExpressiveDialogSurface {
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
                equalWeights = true,
                onElevatedSurface = true
            )

            Spacer(modifier = Modifier.height(14.dp))

            Image(
                bitmap = previewBitmap.asImageBitmap(),
                contentDescription = item.itemName,
                contentScale = ContentScale.FillWidth,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1080f / 640f)
                    .clip(MaterialTheme.shapes.large)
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
                    hasStartIcon = true,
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
