package io.github.bojiunwang.dreambar.core

import android.app.UiModeManager
import android.content.Context
import io.github.bojiunwang.dreambar.domain.model.ThemeMode

/**
 * 檔案層級：Core / App 層級深淺色同步輔助（minSdk 36 原生 UiModeManager）
 * 套用模式：Facade Pattern
 * 原生 API：android.app.UiModeManager.setApplicationNightMode、SharedPreferences
 *
 * 為什麼獨立成檔（Why）：深淺色與語系是兩種不同職責，原本放在 LocaleHelper 名實不符；拆出後
 * 各自只有一個變化原因。
 *
 * 為什麼需要它：只在 Compose 切換配色時，system bar icon 深淺（enableEdgeToEdge 依 uiMode 判斷）與
 * 冷啟動 splash／windowBackground（values-night）仍跟著系統；改設 App 層級夜間模式後三者一致。
 *
 * 為什麼自己記錄上次套用值：`UiModeManager.nightMode` getter 我們推論回傳的是裝置層級設定而非 App 層級
 * （推論，未驗證），不能拿來比對；所以用 SharedPreferences 記住上次成功套用的值，相同就不再呼叫。
 * 模式有變時系統是否 recreate Activity 屬推論（依 AOSP 行為，未實機驗證），本檔不依賴「相同值為 no-op」。
 * 已知取捨：升級後首次冷啟動沒有紀錄，會呼叫一次，LIGHT／DARK 使用者可能多一次 recreate。
 */
object ThemeModeHelper {
    private const val PREFS_NAME = "app_theme_prefs"
    private const val KEY_APPLIED_NIGHT_MODE = "applied_night_mode"

    fun applyThemeMode(context: Context, mode: ThemeMode) {
        val nightMode = when (mode) {
            ThemeMode.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
            ThemeMode.LIGHT -> UiModeManager.MODE_NIGHT_NO
            ThemeMode.DARK -> UiModeManager.MODE_NIGHT_YES
        }
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getInt(KEY_APPLIED_NIGHT_MODE, -1) == nightMode) return
        context.getSystemService(UiModeManager::class.java)?.setApplicationNightMode(nightMode)
        prefs.edit().putInt(KEY_APPLIED_NIGHT_MODE, nightMode).apply()
    }
}
