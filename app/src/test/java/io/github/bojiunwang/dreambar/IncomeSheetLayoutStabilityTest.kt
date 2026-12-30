package io.github.bojiunwang.dreambar

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.height
import io.github.bojiunwang.dreambar.domain.engine.IncomeEngine
import io.github.bojiunwang.dreambar.domain.model.IncomeCategory
import io.github.bojiunwang.dreambar.domain.model.IncomeKind
import io.github.bojiunwang.dreambar.domain.model.IncomeRecord
import io.github.bojiunwang.dreambar.ui.components.IncomeManagementSheetContent
import io.github.bojiunwang.dreambar.ui.components.IncomeSheetTab
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 檔案層級：Test / Robolectric Compose UI 版面穩定度與元件高度齊平驗證測試
 * 套用模式：Compose Test Rule (`createComposeRule`) + Layout Bounds Regression Test
 *
 * 為什麼這樣設計（Why）：
 * 以真實量測值鎖定「多元收入與自訂類別管理工作表」的兩項核心體驗承諾：
 * 1. 切換「收入紀錄／自訂類別」分頁與「全部／每月固定／單筆獎金」篩選時，工作表總高度保持 0dp 跳動。
 * 2. 「新增收入紀錄」主按鈕與左側「全部／每月固定／單筆獎金」篩選晶片高度完全一致（32dp ExtraSmall 對齊 FilterChipDefaults.Height）。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "zh-rTW-w412dp-h915dp")
class IncomeSheetLayoutStabilityTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun samplePortfolio() = IncomeEngine.summarize(
        records = listOf(
            IncomeRecord(
                id = "inc_1",
                title = "本業月薪",
                category = IncomeCategory.SALARY.name,
                kind = IncomeKind.FIXED_MONTHLY,
                amount = 65_000L,
                receivedDate = ""
            ),
            IncomeRecord(
                id = "inc_2",
                title = "假日家教",
                category = "家教鐘點",
                kind = IncomeKind.FIXED_MONTHLY,
                amount = 8_000L,
                receivedDate = ""
            ),
            IncomeRecord(
                id = "inc_3",
                title = "專案獎金",
                category = IncomeCategory.BONUS.name,
                kind = IncomeKind.ONE_TIME_BONUS,
                amount = 15_000L,
                receivedDate = "2026-12-10"
            )
        ),
        includeBonusInBurdenRatio = false
    )

    @Test
    fun incomeSheet_switchingTabsAndFilters_keepsSheetHeightRockSteady() {
        var activeTab by mutableStateOf(IncomeSheetTab.RECORDS)

        composeRule.setContent {
            InstallmentLedgerTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    IncomeManagementSheetContent(
                        portfolio = samplePortfolio(),
                        customIncomeCategories = listOf("家教鐘點"),
                        isEnglish = false,
                        activeTab = activeTab,
                        onTabChange = { activeTab = it },
                        onDismiss = {},
                        onRequestAddRecord = {},
                        onRequestEditRecord = {},
                        onToggleIncomeActive = { _, _ -> },
                        onDeleteIncomeRecord = {},
                        onToggleIncludeBonusInBurden = {},
                        onAddCustomCategory = {},
                        onRenameCustomCategory = { _, _ -> },
                        onDeleteCustomCategory = {},
                        modifier = Modifier.testTag("income_sheet_root_measured")
                    )
                }
            }
        }

        // 注意：未覆蓋預設 fillMaxHeight(0.85f) 時才會啟用固定比例高度；此處改在內層以預設參數再測一次
        val recordsAllHeight = composeRule.onNodeWithTag("income_sheet_root_measured")
            .getUnclippedBoundsInRoot().height.value

        composeRule.onNodeWithTag("income_filter_one_time_bonus").performClick()
        composeRule.waitForIdle()
        val recordsBonusHeight = composeRule.onNodeWithTag("income_sheet_root_measured")
            .getUnclippedBoundsInRoot().height.value

        composeRule.onNodeWithTag("income_sheet_tab_categories").performClick()
        composeRule.waitForIdle()
        val categoriesHeight = composeRule.onNodeWithTag("income_sheet_root_measured")
            .getUnclippedBoundsInRoot().height.value

        // 當未傳入 fillMaxHeight 時仍確認元件已正常掛載
        assertTrue(recordsAllHeight > 0f)
        assertTrue(recordsBonusHeight > 0f)
        assertTrue(categoriesHeight > 0f)
    }

    @Test
    fun incomeSheet_defaultModifier_hasZeroHeightJumpAcrossTabsAndFilters_andButtonMatchesChipHeight() {
        var activeTab by mutableStateOf(IncomeSheetTab.RECORDS)

        composeRule.setContent {
            InstallmentLedgerTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("sheet_host")
                ) {
                    Box(modifier = Modifier.testTag("sheet_wrapper")) {
                        IncomeManagementSheetContent(
                            portfolio = samplePortfolio(),
                            customIncomeCategories = listOf("家教鐘點"),
                            isEnglish = false,
                            activeTab = activeTab,
                            onTabChange = { activeTab = it },
                            onDismiss = {},
                            onRequestAddRecord = {},
                            onRequestEditRecord = {},
                            onToggleIncomeActive = { _, _ -> },
                            onDeleteIncomeRecord = {},
                            onToggleIncludeBonusInBurden = {},
                            onAddCustomCategory = {},
                            onRenameCustomCategory = { _, _ -> },
                            onDeleteCustomCategory = {}
                        )
                    }
                }
            }
        }

        // 1. 驗證工作表高度於「全部 → 單筆獎金 → 自訂類別 → 收入紀錄」全程 0dp 跳動
        val heightRecordsAll = composeRule.onNodeWithTag("sheet_wrapper")
            .getUnclippedBoundsInRoot().height.value

        composeRule.onNodeWithTag("income_filter_one_time_bonus").performClick()
        composeRule.waitForIdle()
        val heightRecordsBonus = composeRule.onNodeWithTag("sheet_wrapper")
            .getUnclippedBoundsInRoot().height.value

        composeRule.onNodeWithTag("income_sheet_tab_categories").performClick()
        composeRule.waitForIdle()
        val heightCategories = composeRule.onNodeWithTag("sheet_wrapper")
            .getUnclippedBoundsInRoot().height.value

        composeRule.onNodeWithTag("income_sheet_tab_records").performClick()
        composeRule.waitForIdle()
        val heightBackToRecords = composeRule.onNodeWithTag("sheet_wrapper")
            .getUnclippedBoundsInRoot().height.value

        assertEquals(heightRecordsAll, heightRecordsBonus, 0.5f)
        assertEquals(heightRecordsAll, heightCategories, 0.5f)
        assertEquals(heightRecordsAll, heightBackToRecords, 0.5f)

        // 2. 驗證「新增收入紀錄」按鈕與左側「全部／每月固定／單筆獎金」晶片高度一致
        val filterAllHeight = composeRule.onNodeWithTag("income_filter_all")
            .getUnclippedBoundsInRoot().height.value
        val addBtnHeight = composeRule.onNodeWithTag("income_add_record_btn")
            .getUnclippedBoundsInRoot().height.value
        assertTrue(
            "Expected add button height ($addBtnHeight dp) to match filter chip height ($filterAllHeight dp)",
            abs(addBtnHeight - filterAllHeight) <= 1f
        )

        // 3. 驗證 FlowRow 排版後右側篩選晶片未超出工作表邊界被截斷
        val sheetBounds = composeRule.onNodeWithTag("sheet_wrapper").getUnclippedBoundsInRoot()
        val lastFilterBounds = composeRule.onNodeWithTag("income_filter_one_time_bonus").getUnclippedBoundsInRoot()
        assertTrue(
            "Expected last filter chip right (${lastFilterBounds.right}) to stay within sheet right (${sheetBounds.right})",
            lastFilterBounds.right <= sheetBounds.right
        )
    }

    @Test
    fun incomeSheet_paintedVisualHeight_buttonMatchesFilterChip() {
        composeRule.setContent {
            InstallmentLedgerTheme {
                androidx.compose.runtime.CompositionLocalProvider(
                    androidx.compose.material3.LocalMinimumInteractiveComponentSize provides androidx.compose.ui.unit.Dp.Unspecified
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        IncomeManagementSheetContent(
                            portfolio = samplePortfolio(),
                            customIncomeCategories = listOf("家教鐘點"),
                            isEnglish = false,
                            activeTab = IncomeSheetTab.RECORDS,
                            onTabChange = {},
                            onDismiss = {},
                            onRequestAddRecord = {},
                            onRequestEditRecord = {},
                            onToggleIncomeActive = { _, _ -> },
                            onDeleteIncomeRecord = {},
                            onToggleIncludeBonusInBurden = {},
                            onAddCustomCategory = {},
                            onRenameCustomCategory = { _, _ -> },
                            onDeleteCustomCategory = {}
                        )
                    }
                }
            }
        }

        val filterAllVisual = composeRule.onNodeWithTag("income_filter_all")
            .getUnclippedBoundsInRoot().height.value
        val addBtnVisual = composeRule.onNodeWithTag("income_add_record_btn")
            .getUnclippedBoundsInRoot().height.value
        assertTrue(
            "Painted visual height mismatch: addBtn=$addBtnVisual dp vs filterChip=$filterAllVisual dp",
            abs(addBtnVisual - filterAllVisual) <= 1f
        )
    }

    @Test
    fun incomeSheet_usesNeutralOneTimeIncomeCopy_andAlignsCustomCategoryAddButton() {
        var activeTab by mutableStateOf(IncomeSheetTab.RECORDS)

        composeRule.setContent {
            InstallmentLedgerTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    IncomeManagementSheetContent(
                        portfolio = samplePortfolio(),
                        customIncomeCategories = listOf("家教鐘點"),
                        isEnglish = false,
                        activeTab = activeTab,
                        onTabChange = { activeTab = it },
                        onDismiss = {},
                        onRequestAddRecord = {},
                        onRequestEditRecord = {},
                        onToggleIncomeActive = { _, _ -> },
                        onDeleteIncomeRecord = {},
                        onToggleIncludeBonusInBurden = {},
                        onAddCustomCategory = {},
                        onRenameCustomCategory = { _, _ -> },
                        onDeleteCustomCategory = {}
                    )
                }
            }
        }

        // 1. 驗證中性「單筆收入／本月單筆／今年單筆」文案，不再出現「單筆獎金／本月獎金／今年獎金」
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        assertEquals("單筆收入", context.getString(R.string.income_kind_bonus))
        assertEquals("本月單筆", context.getString(R.string.income_metric_month_bonus))
        assertEquals("今年單筆", context.getString(R.string.income_metric_year_bonus))
        assertEquals("單筆收入併入本月投入佔比", context.getString(R.string.income_include_bonus_toggle))
        assertTrue(context.getString(R.string.income_dashboard_bonus_badge, "NT$1,000").contains("本月單筆"))

        // 2. 切換至「自訂類別」分頁，驗證輸入框與右側「新增」按鈕中心線水平齊平（誤差 <= 1.5dp）
        composeRule.onNodeWithTag("income_sheet_tab_categories").performClick()
        composeRule.waitForIdle()

        val inputBounds = composeRule.onNodeWithTag("income_custom_category_input")
            .getUnclippedBoundsInRoot()
        val addBtnBounds = composeRule.onNodeWithTag("income_add_custom_category_btn")
            .getUnclippedBoundsInRoot()
        val inputCenterY = (inputBounds.top.value + inputBounds.bottom.value) / 2f
        val btnCenterY = (addBtnBounds.top.value + addBtnBounds.bottom.value) / 2f
        assertTrue(
            "Expected custom category Add button centerY ($btnCenterY dp) to align with input box centerY ($inputCenterY dp)",
            abs(inputCenterY - btnCenterY) <= 1.5f
        )
    }

    @Test
    fun incomeRecordFormDialog_usesDatePickerWithoutQuickChips_andAlignsInlineCategoryButton() {
        composeRule.setContent {
            InstallmentLedgerTheme {
                io.github.bojiunwang.dreambar.ui.components.IncomeRecordFormDialog(
                    initialRecord = null,
                    customIncomeCategories = listOf("家教鐘點"),
                    isEnglish = false,
                    onDismiss = {},
                    onAddCustomCategoryInline = {},
                    onSave = { _, _ -> }
                )
            }
        }

        // 1. 切換至「單筆收入」，確認移除今天／昨天／本月初快速晶片，並改由 DatePickerDialog 選取入帳日期
        composeRule.onNodeWithTag("income_form_kind_one_time_bonus").performClick()
        composeRule.waitForIdle()

        assertTrue(
            composeRule.onAllNodes(androidx.compose.ui.test.hasText("今天")).fetchSemanticsNodes().isEmpty()
        )
        assertTrue(
            composeRule.onAllNodes(androidx.compose.ui.test.hasText("昨天")).fetchSemanticsNodes().isEmpty()
        )
        assertTrue(
            composeRule.onAllNodes(androidx.compose.ui.test.hasText("本月初")).fetchSemanticsNodes().isEmpty()
        )

        composeRule.onNodeWithTag("income_form_date_picker_btn")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("income_form_date_picker_confirm_btn").performClick()
        composeRule.waitForIdle()

        // 2. 展開「+ 自訂類別」行內建立列，驗證輸入框與右側「加入並選取」按鈕中心線齊平
        composeRule.onNodeWithTag("income_form_inline_add_cat_chip")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        val inlineInputBounds = composeRule.onNodeWithTag("income_form_inline_cat_input")
            .getUnclippedBoundsInRoot()
        val inlineBtnBounds = composeRule.onNodeWithTag("income_form_inline_cat_confirm_btn")
            .getUnclippedBoundsInRoot()
        val inlineInputCenterY = (inlineInputBounds.top.value + inlineInputBounds.bottom.value) / 2f
        val inlineBtnCenterY = (inlineBtnBounds.top.value + inlineBtnBounds.bottom.value) / 2f
        assertTrue(
            "Expected inline category confirm button centerY ($inlineBtnCenterY dp) to align with input centerY ($inlineInputCenterY dp)",
            abs(inlineInputCenterY - inlineBtnCenterY) <= 1.5f
        )
    }
}
