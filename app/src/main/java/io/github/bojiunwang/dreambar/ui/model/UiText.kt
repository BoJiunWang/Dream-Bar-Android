package io.github.bojiunwang.dreambar.ui.model

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.res.stringResource

/**
 * 檔案層級：UI / 跨層文字資源封裝模型（ViewModel → Compose UI / Context）
 * 套用模式：Sealed Interface（State / Sum Type Pattern）
 *
 * 為什麼這樣設計（Why）：
 * 1. ViewModel 嚴禁持有 Android `Context`，透過 [UiText] 僅攜帶資源 ID（`R.string.*`）與格式化參數，
 *    交由 Compose 層（`@Composable asString()`）或一次性事件處理層（`asString(context)`）解析，
 *    徹底避免語系切換後訊息未更新，以及記憶體洩漏風險。
 * 2. 集中將可預期的錯誤狀態導向多語系資源，避免直接把原始 `e.localizedMessage` 曝露給使用者。
 */
@Immutable
sealed interface UiText {

    /**
     * 指向 `res/values/strings.xml` 等多語系資源的字串 ID 與選配格式化參數。
     */
    @Immutable
    data class StringResource(
        @param:StringRes val resId: Int,
        val args: List<Any> = emptyList()
    ) : UiText {
        /** 支援以 vararg 直接建立帶參數之資源，例如 `UiText.StringResource(R.string.foo, 45L)`。 */
        constructor(@StringRes resId: Int, vararg args: Any) : this(resId, args.toList())
    }

    /**
     * 僅限已有完整動態文案（如 Remote Config 或外部 API 傳回之模板識別碼）時使用。
     */
    @Immutable
    data class DynamicString(val value: String) : UiText

    /**
     * 於 Compose 畫面內解析為目前 App 語系對應文字。
     */
    @Composable
    fun asString(): String = when (this) {
        is StringResource -> if (args.isEmpty()) {
            stringResource(resId)
        } else {
            stringResource(resId, *args.toTypedArray())
        }
        is DynamicString -> value
    }

    /**
     * 於非 Composable 區塊（例如 `LaunchedEffect` 顯示 Snackbar）以 `Context` 解析文字。
     */
    fun asString(context: Context): String = when (this) {
        is StringResource -> if (args.isEmpty()) {
            context.getString(resId)
        } else {
            context.getString(resId, *args.toTypedArray())
        }
        is DynamicString -> value
    }
}
