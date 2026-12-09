package io.github.bojiunwang.dreambar

import android.app.Application
import io.github.bojiunwang.dreambar.core.CrashReporter
import io.github.bojiunwang.dreambar.core.FirebaseStartupGuard

/**
 * 檔案層級：Core / Application 行程入口
 * 套用模式：Composition Process Hook（確保背景 WorkManager 冷啟動亦初始化 Crashlytics）
 * 原生 API：`android.app.Application`
 *
 * 為什麼這樣設計（Why）：
 * 背景排程 `PaymentReminderWorker` 可能在未開啟 `MainActivity` 的情況下由系統直接喚醒行程；
 * 於 `Application.onCreate()` 先透過 `FirebaseStartupGuard.ensureFirebaseInitialized(this)` 確認環境就緒後，
 * 再初始化 `CrashReporter`，可同時兼顧「無 `google-services.json` 建置不閃退」與「冷啟動完整診斷欄位」。
 * （App Check 仍於 `MainActivity.onCreate()` 最前端執行，以讀取啟動 `Intent` 中的除錯權杖。）
 */
class DreamBarApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        if (FirebaseStartupGuard.ensureFirebaseInitialized(this)) {
            CrashReporter.initialize(this)
        }
    }
}
