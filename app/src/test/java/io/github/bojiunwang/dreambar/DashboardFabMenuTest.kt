package io.github.bojiunwang.dreambar

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.bojiunwang.dreambar.ui.components.ExpressiveFab
import io.github.bojiunwang.dreambar.ui.components.ExpressiveFabMenu
import io.github.bojiunwang.dreambar.ui.components.ExpressiveFabMenuAction
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 檔案層級：Test / 總覽頁展開式快速新增選單（M3 Expressive FAB Menu）互動與排版驗證
 * 套用模式：Robolectric Compose UI Verification
 *
 * 為什麼這樣設計（Why）：
 * 驗證共用元件 [ExpressiveFabMenu] 在總覽頁的完整互動契約：
 * 1. 預設收合，點擊「+」後原地展開「記一筆小帳（上）」與「新增分期（下）」兩顆膠囊選項。
 * 2. 「新增分期」確實排在最下方（最靠近單手大拇指），「記一筆小帳」排在上方。
 * 3. 分別點擊任一項目會觸發對應回呼並自動收合選單；再次點擊切換鈕亦可收合。
 * 4. 在 `Scaffold` 內的收合按鈕座標與單鍵 [ExpressiveFab] 對齊，切頁不會產生視覺位移跳動。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "zh-rTW")
class DashboardFabMenuTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun dashboardFabMenu_expandsWithInstallmentClosestToThumbAndTriggersCallbacks() {
        var dailyExpenseClicks = 0
        var installmentClicks = 0
        var expandedState = false

        composeRule.setContent {
            InstallmentLedgerTheme {
                var expanded by remember { mutableStateOf(false) }
                expandedState = expanded
                Scaffold(
                    floatingActionButton = {
                        ExpressiveFabMenu(
                            expanded = expanded,
                            onExpandedChange = { expanded = it },
                            actions = listOf(
                                ExpressiveFabMenuAction(
                                    label = stringResource(R.string.dashboard_fab_add_daily_expense),
                                    icon = Icons.AutoMirrored.Filled.ReceiptLong,
                                    testTag = "fab_menu_daily_expense",
                                    onClick = { dailyExpenseClicks += 1 }
                                ),
                                ExpressiveFabMenuAction(
                                    label = stringResource(R.string.dashboard_fab_add_installment),
                                    icon = Icons.Default.CreditCard,
                                    testTag = "fab_menu_installment",
                                    onClick = { installmentClicks += 1 }
                                )
                            ),
                            openContentDescription = stringResource(R.string.dashboard_fab_menu_open_cd),
                            closeContentDescription = stringResource(R.string.dashboard_fab_menu_close_cd),
                            toggleTestTag = "fab_dashboard_menu_toggle"
                        )
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("fab_dashboard_menu_toggle").assertIsDisplayed()
        assertFalse("初始狀態應為收合", expandedState)

        // 展開選單並驗證兩項文案皆顯示
        composeRule.onNodeWithTag("fab_dashboard_menu_toggle").performClick()
        composeRule.waitForIdle()
        assertTrue("點擊主按鈕後應展開選單", expandedState)
        composeRule.onNodeWithText("記一筆小帳").assertIsDisplayed()
        composeRule.onNodeWithText("新增夢想").assertIsDisplayed()

        // 驗證上下順序：記一筆小帳在上方、新增分期在最下方（最靠近右下角展開按鈕）
        val dailyBounds = composeRule.onNodeWithTag("fab_menu_daily_expense")
            .fetchSemanticsNode().boundsInRoot
        val installmentBounds = composeRule.onNodeWithTag("fab_menu_installment")
            .fetchSemanticsNode().boundsInRoot
        val toggleBounds = composeRule.onNodeWithTag("fab_dashboard_menu_toggle")
            .fetchSemanticsNode().boundsInRoot
        assertTrue(
            "記一筆小帳（top=${dailyBounds.top}）應排在新增分期（top=${installmentBounds.top}）上方",
            dailyBounds.top < installmentBounds.top
        )
        assertTrue(
            "新增分期（bottom=${installmentBounds.bottom}）應位於主切換按鈕（top=${toggleBounds.top}）上方",
            installmentBounds.bottom <= toggleBounds.top + 4f
        )

        // 點擊「記一筆小帳」後應觸發回呼並收合選單
        composeRule.onNodeWithTag("fab_menu_daily_expense").performClick()
        composeRule.waitForIdle()
        assertEquals(1, dailyExpenseClicks)
        assertEquals(0, installmentClicks)
        assertFalse("選取記一筆小帳後應自動收合選單", expandedState)

        // 再次展開並點擊「新增分期」
        composeRule.onNodeWithTag("fab_dashboard_menu_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("fab_menu_installment").performClick()
        composeRule.waitForIdle()
        assertEquals(1, dailyExpenseClicks)
        assertEquals(1, installmentClicks)
        assertFalse("選取新增分期後應自動收合選單", expandedState)

        // 展開後再次點擊主按鈕（×）應平滑收合
        composeRule.onNodeWithTag("fab_dashboard_menu_toggle").performClick()
        composeRule.waitForIdle()
        assertTrue(expandedState)
        composeRule.onNodeWithTag("fab_dashboard_menu_toggle").performClick()
        composeRule.waitForIdle()
        assertFalse("再次點擊關閉按鈕後應收合選單", expandedState)
        composeRule.onNodeWithTag("fab_menu_installment").assertIsNotDisplayed()
    }

    @Test
    fun dashboardFabMenu_collapsedToggleAlignsWithStandardExpressiveFabInScaffold() {
        var useMenu by mutableStateOf(false)

        composeRule.setContent {
            InstallmentLedgerTheme {
                Scaffold(
                    floatingActionButton = {
                        if (!useMenu) {
                            ExpressiveFab(
                                onClick = {},
                                icon = Icons.Default.Add,
                                contentDescription = stringResource(R.string.ledger_add),
                                modifier = Modifier.testTag("fab_add_installment")
                            )
                        }
                    }
                ) { innerPadding ->
                    Box(modifier = Modifier.fillMaxSize()) {
                        if (useMenu) {
                            ExpressiveFabMenu(
                                expanded = false,
                                onExpandedChange = {},
                                actions = listOf(
                                    ExpressiveFabMenuAction(
                                        label = stringResource(R.string.dashboard_fab_add_daily_expense),
                                        icon = Icons.AutoMirrored.Filled.ReceiptLong,
                                        testTag = "fab_menu_daily_expense",
                                        onClick = {}
                                    ),
                                    ExpressiveFabMenuAction(
                                        label = stringResource(R.string.dashboard_fab_add_installment),
                                        icon = Icons.Default.CreditCard,
                                        testTag = "fab_menu_installment",
                                        onClick = {}
                                    )
                                ),
                                openContentDescription = stringResource(R.string.dashboard_fab_menu_open_cd),
                                closeContentDescription = stringResource(R.string.dashboard_fab_menu_close_cd),
                                toggleTestTag = "fab_dashboard_menu_toggle",
                                modifier = Modifier
                                    .align(androidx.compose.ui.Alignment.BottomEnd)
                                    .padding(innerPadding)
                            )
                        }
                    }
                }
            }
        }

        composeRule.waitForIdle()
        val standardBounds = composeRule.onNodeWithTag("fab_add_installment")
            .fetchSemanticsNode().boundsInRoot

        useMenu = true
        composeRule.waitForIdle()
        val menuToggleBounds = composeRule.onNodeWithTag("fab_dashboard_menu_toggle")
            .fetchSemanticsNode().boundsInRoot

        assertTrue(
            "收合態 FAB Menu 右緣（${menuToggleBounds.right}）應與標準 FAB（${standardBounds.right}）對齊",
            abs(menuToggleBounds.right - standardBounds.right) <= 4f
        )
        assertTrue(
            "收合態 FAB Menu 底緣（${menuToggleBounds.bottom}）應與標準 FAB（${standardBounds.bottom}）對齊",
            abs(menuToggleBounds.bottom - standardBounds.bottom) <= 4f
        )
    }
}
