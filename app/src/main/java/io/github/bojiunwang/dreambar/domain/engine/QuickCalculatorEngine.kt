package io.github.bojiunwang.dreambar.domain.engine

import androidx.compose.runtime.Immutable
import kotlin.math.roundToLong

/**
 * 檔案層級：Domain / 快速記帳內建計算機引擎（純 Kotlin，零 Android 依賴）
 * 套用模式：Immutable State Machine + Expression Evaluator Pattern
 *
 * 為什麼這樣設計（Why）：
 * 主流記帳軟體（如 CWMoney、MOZE）的核心順手度在於「不離開記帳畫面就能做加減乘除」
 * （例如聚餐分帳 `1280÷4` 或超市加總 `85+120+45`）。
 * 將計算機狀態與四則運算解析收斂為純 Kotlin 不可變狀態機，確保：
 * 1. 先乘除後加減（運算子優先權）完全正確；
 * 2. 連按運算符號時自動替換，除以零或溢位皆安全防護不崩潰；
 * 3. 可於 JVM 上以毫秒級單元測試完整驗證所有按鍵組合。
 */
enum class CalcOperator(val symbol: String) {
    ADD("+"),
    SUBTRACT("-"),
    MULTIPLY("×"),
    DIVIDE("÷")
}

@Immutable
data class QuickCalculatorState(
    val expression: String = "0",
    val evaluatedAmount: Long = 0L,
    val hasOperator: Boolean = false,
    val divisionByZero: Boolean = false
) {
    val isReadyToSave: Boolean
        get() = evaluatedAmount > 0L && !divisionByZero
}

object QuickCalculatorEngine {

    private const val MAX_EXPRESSION_LENGTH = 32
    private val OPERATOR_CHARS = setOf('+', '-', '×', '÷', '*', '/')

    /** 由既有金額初始化計算機狀態（編輯既有支出或套用快捷模板時使用）。 */
    fun fromAmount(amount: Long): QuickCalculatorState {
        val safe = amount.coerceIn(0L, DailyExpenseEngine.MAX_AMOUNT)
        return QuickCalculatorState(
            expression = safe.toString(),
            evaluatedAmount = safe,
            hasOperator = false,
            divisionByZero = false
        )
    }

    /** 清除全部輸入，歸零重來。 */
    fun clear(): QuickCalculatorState = QuickCalculatorState()

    /** 輸入單一數字鍵（`0`..`9`）或快捷雙零（`00`）。 */
    fun appendDigits(state: QuickCalculatorState, digits: String): QuickCalculatorState {
        val cleanDigits = digits.filter { it.isDigit() }
        if (cleanDigits.isEmpty()) return state
        if (state.expression.length + cleanDigits.length > MAX_EXPRESSION_LENGTH) return state

        val current = state.expression
        val lastOpIdx = current.indexOfLast { it in OPERATOR_CHARS }
        val currentToken = if (lastOpIdx >= 0) current.substring(lastOpIdx + 1) else current

        val nextExpr = when {
            current == "0" && (cleanDigits == "0" || cleanDigits == "00") -> "0"
            current == "0" -> cleanDigits.trimStart('0').ifEmpty { "0" }
            currentToken == "0" -> {
                val prefix = current.substring(0, current.length - 1)
                prefix + cleanDigits.trimStart('0').ifEmpty { "0" }
            }
            currentToken.isEmpty() && cleanDigits == "00" -> current + "0"
            else -> current + cleanDigits
        }
        return buildState(nextExpr)
    }

    /** 輸入四則運算子（`+`、`-`、`×`、`÷`）；若尾端已是運算子則直接替換。 */
    fun appendOperator(state: QuickCalculatorState, operator: CalcOperator): QuickCalculatorState {
        val current = state.expression.ifBlank { "0" }
        val nextExpr = when {
            current.last() in OPERATOR_CHARS -> current.dropLast(1) + operator.symbol
            current.length >= MAX_EXPRESSION_LENGTH -> return state
            else -> current + operator.symbol
        }
        return buildState(nextExpr)
    }

    /** 倒退刪除最後一個字元；刪空時自動回復 `"0"`。 */
    fun backspace(state: QuickCalculatorState): QuickCalculatorState {
        val current = state.expression
        if (current.length <= 1) return QuickCalculatorState()
        return buildState(current.dropLast(1))
    }

    /** 按下 `=`：將整個算式結算為單一金額字串，方便使用者繼續微調或直接儲存。 */
    fun evaluateAndCommit(state: QuickCalculatorState): QuickCalculatorState {
        val result = evaluateExpression(state.expression)
        if (result.divisionByZero) {
            return state.copy(evaluatedAmount = 0L, divisionByZero = true)
        }
        val clamped = result.value.coerceIn(0L, DailyExpenseEngine.MAX_AMOUNT)
        return QuickCalculatorState(
            expression = clamped.toString(),
            evaluatedAmount = clamped,
            hasOperator = false,
            divisionByZero = false
        )
    }

    private fun buildState(expression: String): QuickCalculatorState {
        val normalized = expression.ifBlank { "0" }
        val hasOp = normalized.any { it in OPERATOR_CHARS }
        val eval = evaluateExpression(normalized)
        val clamped = if (eval.divisionByZero) {
            0L
        } else {
            eval.value.coerceIn(0L, DailyExpenseEngine.MAX_AMOUNT)
        }
        return QuickCalculatorState(
            expression = normalized,
            evaluatedAmount = clamped,
            hasOperator = hasOp,
            divisionByZero = eval.divisionByZero
        )
    }

    internal data class EvalResult(
        val value: Long,
        val divisionByZero: Boolean = false
    )

    /**
     * 支援先乘除後加減的純 Kotlin 算式求值器。
     * 若尾端留有尚未輸入第二運算元的符號（例如 `120+`），會先忽略尾端符號以提供即時預覽金額。
     */
    internal fun evaluateExpression(rawExpression: String): EvalResult {
        var expr = rawExpression.trim()
            .replace('×', '*')
            .replace('÷', '/')
        while (expr.isNotEmpty() && expr.last() in OPERATOR_CHARS) {
            expr = expr.dropLast(1)
        }
        if (expr.isEmpty()) return EvalResult(0L)

        val numbers = mutableListOf<Double>()
        val operators = mutableListOf<Char>()
        val token = StringBuilder()

        for (ch in expr) {
            if (ch.isDigit() || ch == '.') {
                token.append(ch)
            } else if (ch == '+' || ch == '-' || ch == '*' || ch == '/') {
                // 支援算式開頭負號（unary minus，例如 "-50+100"）
                if (token.isEmpty()) {
                    if (ch == '-' && numbers.isEmpty() && operators.isEmpty()) {
                        token.append(ch)
                    }
                    continue
                }
                val parsed = token.toString().toDoubleOrNull() ?: return EvalResult(0L)
                numbers.add(parsed)
                token.clear()
                operators.add(ch)
            }
        }
        if (token.isNotEmpty()) {
            val parsed = token.toString().toDoubleOrNull() ?: return EvalResult(0L)
            numbers.add(parsed)
        }
        if (numbers.isEmpty()) return EvalResult(0L)

        // 第一輪：先處理所有乘除（*、/）
        val reducedNumbers = mutableListOf<Double>()
        val reducedOps = mutableListOf<Char>()
        var acc = numbers[0]
        for (i in operators.indices) {
            val op = operators[i]
            val rhs = numbers.getOrNull(i + 1) ?: break
            when (op) {
                '*' -> acc *= rhs
                '/' -> {
                    if (rhs == 0.0) return EvalResult(0L, divisionByZero = true)
                    acc /= rhs
                }
                '+', '-' -> {
                    reducedNumbers.add(acc)
                    reducedOps.add(op)
                    acc = rhs
                }
            }
        }
        reducedNumbers.add(acc)

        // 第二輪：依序處理加減（+、-）
        var finalValue = reducedNumbers[0]
        for (i in reducedOps.indices) {
            val rhs = reducedNumbers.getOrNull(i + 1) ?: break
            when (reducedOps[i]) {
                '+' -> finalValue += rhs
                '-' -> finalValue -= rhs
            }
        }
        if (finalValue.isNaN() || finalValue.isInfinite()) {
            return EvalResult(0L, divisionByZero = true)
        }
        return EvalResult(finalValue.roundToLong().coerceAtLeast(0L))
    }
}
