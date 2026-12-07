# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Changed
- 統一 `androidx.compose.material3:material3` 至 `1.6.0-alpha02`，搭配 Compose BOM `2026.12.00`（Compose `1.13.1`），並同步 `navigation-compose` (`2.10.2`) 與 `camera-*` (`1.7.0`)。
- 浮動彈窗（`AppUpdateDialog`、`PayoffCelebrationModal`、`InstallmentModals`、`MortgageModals`）改用 `rememberExpressiveDialogProperties`，啟用 Compose 1.13 原生跨視窗背景模糊（`blurBehindRadius`）並透過 `LocalWindowInfo.current.isCrossWindowBlurEnabled` 在不支援或省電模式自動降級遮罩透明度。
- 小精靈覆蓋層與條件展開區塊（`DreamSpriteOverlay`、`DashboardScreen`、`LedgerScreen`、`InstallmentModals`）改用 Compose 1.13 `CapturedAnimatedVisibility`，退場時立即釋放子樹並以最後一幀快照播完退場動畫。
- 主頁籤切換動畫（`MainActivity`）改用 Material 3 `1.6.0-alpha01` 標準 `FadeThroughNavigationTransitions.transform()`。

### Removed
- 移除舊版 `m3Legacy` / `m3Sdk37` 雙 sourceSet 的 `Material3VersionCompat.kt` 相容轉接層與 `libs.versions.toml` 冗餘的 `androidx-compose-material3-sdk37` 項目，改為直接呼叫 M3 1.5+ `ListItem(..., content = ...)` 與 `rememberBottomSheetState(...)`。
