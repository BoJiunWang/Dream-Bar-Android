package io.github.bojiunwang.dreambar

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import io.github.bojiunwang.dreambar.domain.model.AppLanguage
import io.github.bojiunwang.dreambar.domain.model.SpriteAnalysisScope
import io.github.bojiunwang.dreambar.domain.model.SpriteAnalysisThread
import io.github.bojiunwang.dreambar.domain.model.SpriteMood
import io.github.bojiunwang.dreambar.domain.model.SpriteScopeMode
import io.github.bojiunwang.dreambar.domain.model.SpriteVoiceStyle
import io.github.bojiunwang.dreambar.domain.model.StructuredSpriteInsight
import io.github.bojiunwang.dreambar.domain.model.WhatIfScenario
import io.github.bojiunwang.dreambar.ui.components.DreamSpriteSheetContent
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme
import io.github.bojiunwang.dreambar.ui.theme.LocalReducedMotion
import io.github.bojiunwang.dreambar.ui.viewmodel.DreamSpriteUiState
import io.github.bojiunwang.dreambar.ui.viewmodel.SpriteWhatIfMode
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.YearMonth

/**
 * 測試層級：Robolectric Compose UI Test — [DreamSpriteSheetContent] 空範圍、額度停用與 `reducedMotion` 驗證。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "zh-rTW-w412dp-h915dp-xxhdpi")
class DreamSpriteUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val refYm = YearMonth.of(2026, 12)

    private fun threadFixture(): SpriteAnalysisThread = SpriteAnalysisThread(
        id = "t1",
        dateKey = "2026-12-15",
        languageTag = "zh-TW",
        scope = SpriteAnalysisScope.defaultCurrentMonth(refYm),
        scopeMode = SpriteScopeMode.DEFAULT_CURRENT_MONTH,
        scopeLabel = "2026-12 · ALL",
        scopeManifest = "Included: Dream Plan, Daily Pocket",
        voiceStyle = SpriteVoiceStyle.WARM_HUMOR,
        ledgerFingerprint = "fp1",
        digestSnapshot = "DIGEST",
        aliasLookup = emptyList(),
        rootInsight = StructuredSpriteInsight(
            headline = "本月現金流平穩",
            body = "固定承諾與日常小帳皆在安心額度內。",
            mood = SpriteMood.HAPPY
        )
    )

    @Test
    fun `empty scope displays ExpressiveEmptyStateCard`() {
        composeRule.setContent {
            InstallmentLedgerTheme(language = AppLanguage.ZH_TW, dynamicColor = false) {
                DreamSpriteSheetContent(
                    uiState = DreamSpriteUiState(
                        isSheetExpanded = true,
                        selectedScope = SpriteAnalysisScope.create(YearMonth.of(2026, 10), YearMonth.of(2026, 11), "玉山", refYm),
                        isEmptyScope = true
                    ),
                    referenceYearMonth = refYm,
                    onClose = {},
                    onOpenScopePicker = {},
                    onStartAnalysisClick = {},
                    onSelectThread = {},
                    onSelectVoiceStyle = {},
                    onComposerDraftChange = {},
                    onSendFollowUp = {},
                    onFocusRecord = { _, _ -> },
                    onGapFillAnswer = { _, _ -> },
                    onOpenIncomeSheet = {},
                    onOpenWhatIfSandbox = {},
                    onSelectWhatIfMode = {},
                    onWhatIfMortgagePrepayChange = { _, _ -> },
                    onWhatIfNewInstallmentChange = { _, _ -> },
                    onWhatIfConfirmAskAi = {},
                    onCloseWhatIfSandbox = {}
                )
            }
        }
        composeRule.onNodeWithTag("sprite_empty_scope_card").assertIsDisplayed()
    }

    @Test
    fun `quota reached disables composer and What-If Ask AI button while keeping reducedMotion clean`() {
        val thread = threadFixture()
        val whatIf = WhatIfScenario.NewInstallmentStressTest(
            simulatedTotalAmount = 30000L,
            simulatedPeriods = 12,
            monthlyDelta = 2500L,
            beforeCombinedMonthlyOutflow = 10000L,
            afterCombinedMonthlyOutflow = 12500L,
            beforeBurdenRatioPercent = 20.0,
            afterBurdenRatioPercent = 25.0,
            payoffMonthLabel = "2027-12"
        )
        composeRule.setContent {
            InstallmentLedgerTheme(language = AppLanguage.ZH_TW, dynamicColor = false) {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    DreamSpriteSheetContent(
                        uiState = DreamSpriteUiState(
                            isSheetExpanded = true,
                            selectedScope = thread.scope,
                            todayThreads = listOf(thread),
                            activeThreadId = thread.id,
                            aiCallsUsedToday = 10,
                            maxDailyCalls = 10,
                            activeWhatIfMode = SpriteWhatIfMode.NEW_INSTALLMENT,
                            availableWhatIfModes = listOf(SpriteWhatIfMode.NEW_INSTALLMENT),
                            whatIfScenario = whatIf
                        ),
                        referenceYearMonth = refYm,
                        onClose = {},
                        onOpenScopePicker = {},
                        onStartAnalysisClick = {},
                        onSelectThread = {},
                        onSelectVoiceStyle = {},
                        onComposerDraftChange = {},
                        onSendFollowUp = {},
                        onFocusRecord = { _, _ -> },
                        onGapFillAnswer = { _, _ -> },
                        onOpenIncomeSheet = {},
                        onOpenWhatIfSandbox = {},
                        onSelectWhatIfMode = {},
                        onWhatIfMortgagePrepayChange = { _, _ -> },
                        onWhatIfNewInstallmentChange = { _, _ -> },
                        onWhatIfConfirmAskAi = {},
                        onCloseWhatIfSandbox = {}
                    )
                }
            }
        }
        composeRule.onNodeWithTag("sprite_quota_reached_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("sprite_composer_input").assertIsNotEnabled()
        composeRule.onNodeWithTag("sprite_whatif_confirm_btn").assertIsNotEnabled()
        composeRule.onNodeWithTag("sprite_turn_zero_card").assertIsDisplayed()
    }

    @Test
    fun `locked scope bar localizes ALL to Traditional Chinese and hides raw manifest while stale banner shows refresh button`() {
        val thread = threadFixture().copy(
            scopeManifest = "Scope=2026-12..2026-12; Bank=ALL (incl. cash & unlinked); Included=installments"
        )
        composeRule.setContent {
            InstallmentLedgerTheme(language = AppLanguage.ZH_TW, dynamicColor = false) {
                DreamSpriteSheetContent(
                    uiState = DreamSpriteUiState(
                        isSheetExpanded = true,
                        selectedScope = thread.scope,
                        todayThreads = listOf(thread),
                        activeThreadId = thread.id,
                        isLedgerStale = true
                    ),
                    referenceYearMonth = refYm,
                    onClose = {},
                    onOpenScopePicker = {},
                    onStartAnalysisClick = {},
                    onSelectThread = {},
                    onSelectVoiceStyle = {},
                    onComposerDraftChange = {},
                    onSendFollowUp = {},
                    onFocusRecord = { _, _ -> },
                    onGapFillAnswer = { _, _ -> },
                    onOpenIncomeSheet = {},
                    onOpenWhatIfSandbox = {},
                    onSelectWhatIfMode = {},
                    onWhatIfMortgagePrepayChange = { _, _ -> },
                    onWhatIfNewInstallmentChange = { _, _ -> },
                    onWhatIfConfirmAskAi = {},
                    onCloseWhatIfSandbox = {}
                )
            }
        }
        composeRule.onNodeWithTag("sprite_scope_manifest_bar", useUnmergedTree = true)
            .assertIsDisplayed()
        assertTrue(
            composeRule.onAllNodesWithText("鎖定範圍：2026-12 · 全部（含現金）")
                .fetchSemanticsNodes()
                .isNotEmpty()
        )
        assertTrue(composeRule.onAllNodesWithText("ALL", substring = true).fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Scope=", substring = true).fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Included=", substring = true).fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("sprite_stale_ledger_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("sprite_stale_refresh_btn").assertIsDisplayed()
    }
}
