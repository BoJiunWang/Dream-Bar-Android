package io.github.bojiunwang.dreambar.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.domain.model.UserFinancialCoachProfile

/**
 * 檔案層級：UI / AI 財務陪跑學習歷程檢視與一鍵重設對話框（CoachLearningDialog）
 * 套用模式：Stateless Inspection & Two-Step Destructive Confirmation Dialog
 *
 * 為什麼這樣設計（Why）：
 * 讓使用者能隨時透明檢視小精靈從過去互動中學到的財務偏好與近期決策，並提供兩段式確認的
 * 「重設 AI 學習歷程」功能（同步清除本地 Room 與雲端 Firestore 學習紀錄與快取），兼顧透明性與可控性。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CoachLearningDialog(
    profile: UserFinancialCoachProfile,
    onResetLearning: () -> Unit,
    onDismiss: () -> Unit
) {
    var confirmingReset by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = rememberExpressiveDialogProperties(usePlatformDefaultWidth = true),
        icon = {
            Icon(
                imageVector = Icons.Default.Psychology,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = stringResource(R.string.sprite_learning_dialog_title),
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.sprite_learning_dialog_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // 學習次數摘要
                ExpressiveSurfacePanel(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = MaterialTheme.shapes.medium,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp)
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(
                                R.string.sprite_learning_count_badge,
                                profile.totalInteractions
                            ),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )

                        if (profile.hasLearnedHistory) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ExpressiveBadge(
                                    text = stringResource(
                                        R.string.sprite_learning_pref_persona,
                                        stringResource(spriteVoiceStyleLabelRes(profile.preferredVoiceStyle))
                                    ),
                                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                                if (profile.preferEmergencyFundCount > 0) {
                                    ExpressiveBadge(
                                        text = stringResource(
                                            R.string.sprite_learning_pref_emergency,
                                            profile.preferEmergencyFundCount
                                        ),
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                                if (profile.preferPrepayMortgageCount > 0) {
                                    ExpressiveBadge(
                                        text = stringResource(
                                            R.string.sprite_learning_pref_prepay,
                                            profile.preferPrepayMortgageCount
                                        ),
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                                if (profile.preferClearInstallmentCount > 0) {
                                    ExpressiveBadge(
                                        text = stringResource(
                                            R.string.sprite_learning_pref_clear_inst,
                                            profile.preferClearInstallmentCount
                                        ),
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                                if (profile.preferTreatSelfCount > 0) {
                                    ExpressiveBadge(
                                        text = stringResource(
                                            R.string.sprite_learning_pref_treat,
                                            profile.preferTreatSelfCount
                                        ),
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                                if (profile.preferShortenTermCount > 0) {
                                    ExpressiveBadge(
                                        text = stringResource(
                                            R.string.sprite_learning_pref_shorten,
                                            profile.preferShortenTermCount
                                        ),
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                if (profile.preferReducePaymentCount > 0) {
                                    ExpressiveBadge(
                                        text = stringResource(
                                            R.string.sprite_learning_pref_reduce,
                                            profile.preferReducePaymentCount
                                        ),
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = stringResource(R.string.sprite_learning_empty_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (profile.recentDecisionBullets.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Text(
                        text = stringResource(R.string.sprite_learning_recent_title),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    profile.recentDecisionBullets.take(5).forEach { bullet ->
                        Text(
                            text = "• $bullet",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (confirmingReset) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.sprite_learning_reset_confirm_msg),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                ExpressiveButton(
                                    onClick = { confirmingReset = false },
                                    variant = ExpressiveButtonVariant.TEXT,
                                    size = ExpressiveButtonSize.SMALL
                                ) {
                                    Text(stringResource(R.string.ledger_cancel))
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                ExpressiveButton(
                                    onClick = {
                                        confirmingReset = false
                                        onResetLearning()
                                        onDismiss()
                                    },
                                    variant = ExpressiveButtonVariant.DANGER,
                                    size = ExpressiveButtonSize.SMALL,
                                    modifier = Modifier.testTag("sprite_reset_learning_confirm_btn")
                                ) {
                                    Text(stringResource(R.string.sprite_learning_reset_confirm_btn))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            ExpressiveButton(
                onClick = onDismiss,
                variant = ExpressiveButtonVariant.TONAL,
                size = ExpressiveButtonSize.SMALL
            ) {
                Text(stringResource(R.string.action_close))
            }
        },
        dismissButton = {
            if (!confirmingReset && profile.hasLearnedHistory) {
                ExpressiveButton(
                    onClick = { confirmingReset = true },
                    variant = ExpressiveButtonVariant.TEXT,
                    size = ExpressiveButtonSize.SMALL,
                    hasStartIcon = true,
                    modifier = Modifier.testTag("sprite_reset_learning_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteSweep,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.sprite_learning_reset_btn))
                }
            }
        }
    )
}
