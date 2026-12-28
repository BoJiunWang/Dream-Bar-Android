package io.github.bojiunwang.dreambar

import io.github.bojiunwang.dreambar.domain.engine.CalcOperator
import io.github.bojiunwang.dreambar.domain.engine.DailyExpenseEngine
import io.github.bojiunwang.dreambar.domain.engine.QuickCalculatorEngine
import io.github.bojiunwang.dreambar.domain.engine.QuickCalculatorState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 檔案層級：Test / 快速記帳計算機引擎單元測試（純 JVM）
 * 套用模式：State Machine Specification Testing
 *
 * 為什麼這樣設計（Why）：
 * 驗證四則運算先乘除後加減、連按運算子自動覆寫、除以零防呆、`00` 雙零快鍵、
 * 退格與清空、上限截斷，以及按下 `=` 結算後的狀態一致性。
 */
class QuickCalculatorEngineTest {

    @Test
    fun precedenceAndChainedOperations_evaluateAccurately() {
        var state = QuickCalculatorState()
        state = QuickCalculatorEngine.appendDigits(state, "100")
        state = QuickCalculatorEngine.appendOperator(state, CalcOperator.ADD)
        state = QuickCalculatorEngine.appendDigits(state, "50")
        state = QuickCalculatorEngine.appendOperator(state, CalcOperator.MULTIPLY)
        state = QuickCalculatorEngine.appendDigits(state, "3")

        assertEquals("100+50×3", state.expression)
        assertEquals(250L, state.evaluatedAmount)
        assertTrue(state.hasOperator)
        assertTrue(state.isReadyToSave)

        val committed = QuickCalculatorEngine.evaluateAndCommit(state)
        assertEquals("250", committed.expression)
        assertEquals(250L, committed.evaluatedAmount)
        assertFalse(committed.hasOperator)
    }

    @Test
    fun splitBillDivisionAndTrailingOperatorPreview_workAsExpected() {
        var state = QuickCalculatorEngine.fromAmount(1280L)
        state = QuickCalculatorEngine.appendOperator(state, CalcOperator.DIVIDE)
        // 尾端尚未輸入除數時，先預覽既有金額而不報錯
        assertEquals(1280L, state.evaluatedAmount)
        assertFalse(state.divisionByZero)

        // 連按另一運算子應直接取代，而非產生非法雙運算子
        state = QuickCalculatorEngine.appendOperator(state, CalcOperator.SUBTRACT)
        assertEquals("1280-", state.expression)
        state = QuickCalculatorEngine.appendOperator(state, CalcOperator.DIVIDE)
        state = QuickCalculatorEngine.appendDigits(state, "4")
        assertEquals(320L, state.evaluatedAmount)
    }

    @Test
    fun divisionByZero_setsGuardFlagAndBlocksSave() {
        var state = QuickCalculatorEngine.fromAmount(500L)
        state = QuickCalculatorEngine.appendOperator(state, CalcOperator.DIVIDE)
        state = QuickCalculatorEngine.appendDigits(state, "0")

        assertTrue(state.divisionByZero)
        assertEquals(0L, state.evaluatedAmount)
        assertFalse(state.isReadyToSave)

        val committed = QuickCalculatorEngine.evaluateAndCommit(state)
        assertTrue(committed.divisionByZero)
        assertFalse(committed.isReadyToSave)
    }

    @Test
    fun doubleZeroBackspaceAndClear_maintainCleanExpression() {
        var state = QuickCalculatorState()
        state = QuickCalculatorEngine.appendDigits(state, "00")
        assertEquals("0", state.expression)

        state = QuickCalculatorEngine.appendDigits(state, "2")
        state = QuickCalculatorEngine.appendDigits(state, "00")
        assertEquals("200", state.expression)
        assertEquals(200L, state.evaluatedAmount)

        state = QuickCalculatorEngine.backspace(state)
        assertEquals("20", state.expression)
        state = QuickCalculatorEngine.backspace(state)
        state = QuickCalculatorEngine.backspace(state)
        assertEquals("0", state.expression)

        state = QuickCalculatorEngine.fromAmount(DailyExpenseEngine.MAX_AMOUNT + 999L)
        assertEquals(DailyExpenseEngine.MAX_AMOUNT, state.evaluatedAmount)

        val cleared = QuickCalculatorEngine.clear()
        assertEquals("0", cleared.expression)
        assertEquals(0L, cleared.evaluatedAmount)
    }

    @Test
    fun unaryMinusExpression_evaluatesCorrectly() {
        val res = QuickCalculatorEngine.evaluateExpression("-50+120")
        assertEquals(70L, res.value)
        assertFalse(res.divisionByZero)
    }
}
