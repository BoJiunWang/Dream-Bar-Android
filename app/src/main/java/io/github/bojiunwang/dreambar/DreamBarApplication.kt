package io.github.bojiunwang.dreambar

import android.app.Application
import io.github.bojiunwang.dreambar.core.CrashReporter

/**
 * 檔案層級：Core / Application 行程入口
 * 套用模式：Composition Process Hook（確保背景 WorkManager 冷啟動亦初始化 Crashlytics）
 * 原生 API：`android.app.Application`
 *
 * 為什麼這樣設計（Why）：
 * 背景排程 `PaymentReminderWorker` 可能在未開啟 `MainActivity` 的情況下由系統直接喚醒行程；
 * 在真實裝置上 `FirebaseInitProvider` 會於 `Application.onCreate()` 之前執行，
 * 此處呼叫 `CrashReporter.initialize()` 會先檢查 `FirebaseStartupGuard.isFirebaseInitialized()`，
 * 既可於正常建置帶齊冷啟動診斷欄位，也能在缺乏 `google-services.json` 或 Robolectric 測試環境安全略過而不啟動背景 SDK 執行緒。
 * （App Check 仍於 `MainActivity.onCreate()` 最前端執行，以讀取啟動 `Intent` 中的除錯權杖。）
 */
class DreamBarApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        CrashReporter.initialize()
    }
}
