# Dream-Bar-Android 設計、色彩、UI/UX 與開發規範

> **文件定位**：本文件為 Dream-Bar-Android 的單一設計與體驗權威規範（Single Source of Truth），所有新功能開發、重構、視覺驗收與 AI 協作均應優先遵循本規範。架構層級與 Git/資安流程請參閱根目錄 [AGENTS.md](../AGENTS.md)。

---

## 1. 裝置基準與響應式版面規範

| 裝置分級 | 寬度基準 | 規範要求 |
| --- | --- | --- |
| **主要基準機** | **Pixel 8 Pro**（`412–448dp`） | `@Preview` 預設寬度基準統一採 `widthDp = 412`，所有視覺驗收與間距比例以 Pixel 8 Pro 為準。 |
| **窄螢幕安全底線** | `360dp` | 雙語（ZH-TW / EN）文案不得在 360dp 出現按鈕重疊、溢出或關鍵標題被截斷；並排徽章一律採 `FlowRow`；`ExpressiveSectionHeader` 有 `trailing` 時允許標題 2 行顯示；**選項與操作按鈕優先完整呈現文案**（禁止為塞單行而過度精簡導致語意不明，改採最多 2 行置中換行並齊平高度）。 |
| **平板／摺疊機上限** | `>= 600dp` | 主畫面清單統一 `widthIn(max = 840.dp)` 置中；彈窗 `ExpressiveDialogSurface` 強制預設 `maxWidth = 560.dp`，禁止 `usePlatformDefaultWidth = false` 拉成全寬。 |
| **FAB 底部留白** | 全主頁籤 | 凡含 FAB 或 `ExpressiveFabMenu` 之頁面（總覽、夢想、築巢、愛心、記帳），`LazyColumn` 底部留白一律 `>= 84.dp`（建議統一 **`88.dp`**），確保最底卡片按鈕不被遮擋。 |
| **Edge-to-Edge** | `targetSdk = 37` | 頂部狀態列／挖孔與底部手勢列／鍵盤一律由 `Scaffold` `innerPadding`、`navigationBarsPadding()`、`imePadding()` 妥善處理。 |

---

## 2. Material Color Utilities（MCU）「金白水清」色彩規範

### 2.1 四大防踩雷設計準則
1. **避開 `SchemeExpressive` 的色相飄移陷阱**：
   - 原生 `SchemeExpressive` 會自動大幅旋轉輔助色（易偏移出綠色／木或紫紅色／火）。
   - **規範**：視覺語彙全面採用 M3 Expressive（大膽形狀、張力排版、高對比 Surface Container 層級），但色彩生成固定採用 **`@material/material-color-utilities` `TonalPalette` + `Hct`（忠實／TonalSpot 思維）**，並**手動鎖定 `Tertiary` 與圖表色票於「金、水、微冷土」安全區**（零鮮綠、零紫紅）。
2. **Light 與 Dark 模式的日常定位分工**：
   - **Light Mode（補金｜白天／工作決策）**：大面積 Tone 98–90 冷調白與銀灰 Surface 搭配鈷藍主色 **`#1953D6`**，清晰俐落、果斷落地。
   - **Dark Mode（養水｜夜晚／深度專注）**：玄藍暗能 Surface 搭配冰銀藍光點主色 **`#B6C8FF`**，安靜沈穩。
3. **形狀（Shape）與動效（Motion）補金水**：
   - **形狀補金**：優先使用全圓角膠囊按鈕（Pill Shape）、**正圓形圖示容器（`CircleShape`）** 與大圓角弧面卡片，避免細碎尖銳直線條。
   - **動效引水**：統一使用 `MaterialTheme.motionScheme`（`MotionScheme.expressive()`）流暢彈簧動效，並嚴格遵守系統 `MaterialTheme.reducedMotion`。
4. **語意色（Error / Success）弱化處理**：
   - 壓低紅（火）的彩度並縮小出現面積（`H=22°, C=44` 克制紅）。
   - 成功／已圓夢／完成狀態優先採**高明度冰藍／銀白水色**（`H=218°, C=34`）替代鮮綠色，維持整體「金白水清」氣質。

### 2.2 官方核可 Token 對照表（`ui/theme/Color.kt`）

| 角色 | Light Mode | Dark Mode | 說明／對比度 |
| --- | --- | --- | --- |
| `primary` / `onPrimary` | `#1953D6` / `#FFFFFF` | `#B6C8FF` / `#002571` | Light 6.46:1、Dark 8.45:1 |
| `primaryContainer` / `on` | `#DFE4FF` / `#001E5E` | `#0039A1` / `#DFE4FF` | Light 12.38:1、Dark 7.94:1 |
| `inversePrimary` | `#B6C8FF` | `#1953D6` | 嚴格對稱另一主題 `primary` |
| `secondary` / `onSecondary` | `#545F71` / `#FFFFFF` | `#BCC7DB` / `#263141` | 銀灰藍冷調輔助色 |
| `secondaryContainer` / `on` | `#D8E3F8` / `#192434` | `#3D4758` / `#D8E3F8` | Light 12.11:1 |
| `tertiary` / `onTertiary` | `#2C6579` / `#FFFFFF` | `#9DD4EB` / `#00313E` | 手動鎖定冰川青藍（`H=225°, C=30`） |
| `tertiaryContainer` / `on` | `#C1ECFF` / `#002833` | `#00485C` / `#C1ECFF` | Light 12.37:1、Dark 8.03:1 |
| `surfaceContainerLowest` | `#FFFFFF` (T=100) | `#0D0E11` (T=4) | Light 最亮純白、Dark 最深玄底 |
| `surface` / `background` | `#FAF9FD` (T=98) | `#121316` (T=6) | 主畫布 |
| `surfaceContainerLow` | `#F4F3F7` (T=96) | `#1A1C1E` (T=10) | 卡片預設底色 |
| `surfaceContainer` | `#EEEDF1` (T=94) | `#1E2022` (T=12) | 內嵌子區塊 |
| `surfaceContainerHigh` | `#E8E8EB` (T=92) | `#292A2D` (T=17) | 彈窗／高層級容器 |
| `surfaceContainerHighest` | `#E3E2E6` (T=90) | `#333538` (T=22) | 輸入框底／進度條底軌 |
| `surfaceDim` / `surfaceBright` | `#DAD9DD` (87) / `#FAF9FD` (98) | `#121316` (6) / `#38393C` (24) | 嚴格單調遞減／遞增 |
| `outline` / `outlineVariant` | `#73777F` / `#C3C6CF` | `#8D9199` / `#43474E` | 互動邊框優先用 `outline` |
| `paidOff` / `Container` / `on` | `#076274` / `#C0F0FF` / `#002831` | `#96DCF1` / `#004451` / `#C8F2FF` | 冰藍銀白替代鮮綠（12.72:1 / 9.05:1） |
| `almostDone` / `Container` / `on` | `#6D562A` / `#FFE5BB` / `#312100` | `#E8C891` / `#543F15` / `#FFE5BB` | 微冷淡金土（12.74:1 / 8.18:1） |
| `error` / `Container` / `on` | `#984441` / `#FFE1DF` / `#621C1B` | `#FFB3AE` / `#742927` / `#FFE1DF` | 低彩度克制紅（6.48:1 / 7.69:1） |

- **圖表補充色票**（全數 ≥ 5.3:1，零鮮綠、零紫紅）：
  - Light：`#36678D`, `#236C78`, `#626875`, `#786033`, `#345464`, `#7A644E`
  - Dark：`#9AC6ED`, `#88D2E1`, `#B5BCCA`, `#DEBC82`, `#88B1C7`, `#CFB193`
- **禁止硬寫色票**：所有 UI、分享卡片（`ShareCardRenderer`）、通知與小工具一律讀取 `Color.kt` tokens 或 `MaterialTheme.colorScheme` / `MaterialTheme.semanticColors`。
- **自動化守護**：每次異動色票必通過 `ColorSchemeMcuAuditTest`（驗證鎖定主色、5 階單調 luminance、`inversePrimary` 對稱與 WCAG 對比）。

---

## 3. 共用 M3 Expressive 元件庫與複用鐵律

嚴禁在單一畫面重複造輪子或裸用基礎 M3 控制項（`OutlinedTextField`、`Switch`、`FilterChip`、`AlertDialog`、`LinearWavyProgressIndicator` 等）；若現有元件無法滿足，須先討論共識後再新增。

| 模組 | 共用元件 | 用途 |
| --- | --- | --- |
| `ExpressiveComponents.kt` | `ExpressiveButton`、`ExpressiveIconButton`、`ExpressiveFab`、`ExpressiveFabMenu`、`ExpressiveSelectChip`、`ExpressiveSelectChipRow`、`ExpressiveConnectedButtonGroup`（`equalWeights = true` 支援最多 2 行置中＋`IntrinsicSize.Max` 齊平高度）、`ExpressiveMultiSelectButtonGroup`（同上）、`ExpressiveInlineDeleteAction`、`ExpressiveAnimatedAmount`、`ExpressiveSortIconButton`、`ExpressiveFilterSortBar` | 互動控制、篩選排序、二段行內刪除與物理形狀變形 |
| `ExpressiveSurfaces.kt` | `ExpressiveHeroCard`、`ExpressiveHeroBadge`、`ExpressiveCard`、`ExpressiveSurfacePanel`、`ExpressiveDialogSurface`（`maxWidth=560.dp`）、`ExpressiveSectionHeader`、`ExpressiveBadge`、`ExpressiveTextField`、`ExpressiveListRow`、`ExpressiveSearchBar`、`ExpressiveSwitch`、`ExpressiveSwitchRow`、`ExpressiveLinearProgressBar`、`ExpressiveIndeterminateProgressBar` | 卡片容器、輸入框、開關與遵守 `reducedMotion` 之波浪進度條 |
| `ExpressiveSurfaces.kt`（表單與彈窗家族） | **`ExpressiveAdaptiveFormSheet`**、**`DiscardFormChangesDialog`**、**`ExpressiveModalHeader`**、**`ExpressiveFormFooter`**、**`ExpressiveConfirmDialog`**、**`ExpressiveEmptyStateCard`** | 全站統一表單工作表、防誤關、標題列（正圓圖示＋`×`）、固定 `liveRegion` 錯誤底列、確認對話框與空狀態卡 |
| `ExpressiveScrollPickers.kt` | `ExpressiveScrollWheel`、`ExpressiveTimeScrollPickerDialog`、`ExpressiveDayOfMonthScrollPickerDialog`、`ExpressiveDayOfMonthField` | 滾輪時間與日期挑選器 |
| `FinancialCharts.kt` | `InteractiveDonutChartCard`、`ExpressiveDonutChartContent`、`ExpressiveMonthlyBarChart`、`RemainingBalanceAreaChartCard` | 動態／深淺色自適應且遵守 `reducedMotion` 之圖表 |

---

## 4. 動態、無障礙與 UX 流程規範

- **物理動態與 `reducedMotion`**：
  - 轉場一律取用 `MaterialTheme.motionScheme`（`fastEffectsSpec()` / `defaultSpatialSpec()` / `slowSpatialSpec()`）。
  - 所有無限迴圈動畫（如 `DreamSpriteMascot`）、圖表進場與波浪進度條必讀 `MaterialTheme.reducedMotion`，系統停用動畫時直接顯示靜態最終狀態。
- **表單與防誤關保護**：
  - 四大主要表單（新增／編輯小帳、夢想分期、愛心公益、築巢房貸）與六個次要表單（`IncomeRecordFormDialog`、`BookkeepingAccountFormDialog`、`BankSettingsDialog`、`ScheduledBillOverrideSheet`、`MortgagePrepaymentDialog`、`RecurringExpenseFormDialog`）均已統一使用 `ExpressiveAdaptiveFormSheet`：空表單可自由下滑關閉；有未儲存輸入（`isDirty == true`）即停用下滑手勢、隱藏拖曳手把，按返回／關閉／遮罩皆彈出 `DiscardFormChangesDialog`。
  - 表單驗證失敗時搭配 `BringIntoViewRequester` 自動捲至第一個錯誤欄位，並於 `ExpressiveFormFooter` 固定顯示 `liveRegion = LiveRegionMode.Polite` 錯誤訊息。
- **兩層刪除規範**：
  - **高頻單筆紀錄（日常小帳）**：清單支援滑刪＋Undo Snackbar；編輯面板刪除鈕須採 `DANGER_TONAL` 並與 `×` 分居兩側，點擊彈出 `ExpressiveConfirmDialog` 二次確認。
  - **結構性項目（夢想／公益／房貸／銀行／帳戶／規則）**：統一使用 `ExpressiveInlineDeleteAction` 兩段行內確認。
- **空狀態規範**：明確區分「尚無任何資料（新手導引＋新增 CTA）」與「搜尋／篩選無結果（提示＋清除篩選 CTA）」。
- **無障礙規範**：
  - 互動元件觸控目標優先 ≥ `48.dp`（緊密晶片群組除外）。
  - 導覽列／側欄已顯示文字 `label` 時，`Icon` 必設 `contentDescription = null`，避免 TalkBack 重複播報。
  - 狀態徽章（如負擔比、預算狀態）不得只靠顏色區分，必搭配語意圖示（`CheckCircle` / `WarningAmber` / `ErrorOutline`）。
- **彈窗 `@Preview` 拆分鐵律**：`layoutlib` 無法合成 `Dialog` / `BasicAlertDialog` / `ModalBottomSheet` 獨立 Window；所有彈窗必將內層抽離為無 Window 包裝的 `internal fun *Content(...)`，由正式彈窗與雙語 `@Preview` 共用。

---

## 5. 雙語正向趣味文案規範與統一詞彙表（Glossary）

### 5.1 語氣與資源檔鐵律
- 預設英文（`res/values-en/strings.xml`）與繁體中文（`res/values/strings.xml` 與 `res/values-zh-rTW/strings.xml` 必 **100% 位元組同步**）。
- 所有面向使用者文字維持**正向、輕快、有趣且具鼓勵感**，避免責備、焦慮、冰冷制式字眼（例外：金融／法規精確術語如「待繳卡費」、「綁約期違約金」、「必填」須維持精確）。
- **零硬編碼**：ViewModel 透過 `UiText` 傳遞字串資源，禁止直曝 `e.localizedMessage` 給 Snackbar 或對話框。
- **XML 雙引號跳脫**：`values-en/strings.xml` 內含雙引號一律寫作 `\"`，避免 AAPT2 編譯時靜默吃掉引號。

### 5.2 標準名詞對照表

| 概念 | 繁體中文（唯一標準） | English（唯一標準） | 避免混用 |
| --- | --- | --- | --- |
| 分期產品線 | **夢想計畫**（短鈕：**新增夢想**） | **Dream Plan**（短鈕：**Add Dream**） | 圓夢計畫、負債、債務 |
| 房貸產品線 | **築巢進度**（單筆：**築巢計畫／築巢房貸**） | **Dream Nest** | 裸稱「房貸」於非銀行對帳語境 |
| 日常記帳產品線 | **日常小帳** | **Daily Pocket** | 混用 Bookkeeping / Daily Expense |
| 信用卡週期日期 | **結帳日** · **繳款日** | **Close Day** · **Due Day** | 帳單日、在信用卡處寫「扣款日」 |
| 自動扣款（房貸／愛心） | **扣款日** | **Debit Day / Auto-Pay Day** | — |
| 每月預算／無上限 | **安心額度** / **自由節奏** | **Cozy Target** / **Free Pace** | 上限、Flexible |
| 電子錢包／行動支付 | **行動支付** | **Mobile Pay** | E-Wallet |
| 玉山銀行範例 | **玉山銀行** | **E.SUN Bank** | ESUN Bank |
| 貨幣前綴 | **NT$** | **NT$** | 單獨 `$`（僅極窄小工具視需要） |
| 動畫用詞 | **動畫** | **Animation** | 動效 |

---

## 6. GitHub Releases 同版號重新打包 APK 更新規範

- **問題背景**：相同 `versionName` 在 GitHub 重新打包並覆蓋發布時，僅比對語意化版號會漏偵測。
- **CI 規格（`.github/workflows/release-apk.yml`）**：
  - `workflow_dispatch` 支援 `force_republish`（boolean）強制重包並覆蓋同 tag 資產。
  - `latest.json` 必含 `apk_sha256`（64 碼小寫 hex）、`signing_cert_sha256`（由 `apksigner` 擷取）與 `published_at_utc`。
- **App 端規格（`InAppUpdateManager.kt`、`GitHubReleaseUpdateChecker.kt`）**：
  - 請求 `latest.json` 加 `Cache-Control: no-cache` 搭配 `If-None-Match` ETag。
  - 透過 `applicationInfo.sourceDir` 計算已安裝 APK 的 SHA-256 並讀取簽章憑證指紋（進程內快取）。
  - 僅在「版號相同 + 雙方 `apk_sha256` 不同 + 簽章相符（防止 debug/release 誤報）」時回報 `UpdateAvailable(isSameVersionRebuild = true)`；遠端版號較舊永不降版；下載完成後強制驗證 SHA-256 完整性。
