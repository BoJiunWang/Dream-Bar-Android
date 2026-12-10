package io.github.bojiunwang.dreambar

import android.content.Context
import android.content.res.Configuration
import android.graphics.drawable.AdaptiveIconDrawable
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import io.github.bojiunwang.dreambar.system.NotificationHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 檔案層級：Test / Material You 主題圖示與啟動畫面動態色驗證測試
 * 套用模式：AAA（Arrange-Act-Assert）回歸測試
 * 原生 API：AdaptiveIconDrawable.monochrome、android.R.color.system_*、Configuration.UI_MODE_NIGHT_*
 *
 * 為什麼這樣設計（Why）：
 * 確認桌面主題圖示（`<monochrome>`）、啟動畫面動畫向量圖（`avd_splash_dream_bar`）與通知小圖示強調色
 * 在淺色與深色模式下皆正確連結至 Android 系統動態語意色，且在資源膨脹與渲染時不會發生缺少資源或例外。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ThemedIconAndSplashColorsTest {

    private fun nightModeContext(base: Context, isNight: Boolean): Context {
        val config = Configuration(base.resources.configuration).apply {
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                if (isNight) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        }
        return base.createConfigurationContext(config)
    }

    @Test
    fun adaptiveLauncherIcons_exposeMonochromeLayerForMaterialYou() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        val standardIcon = ContextCompat.getDrawable(context, R.mipmap.ic_launcher)
        val roundIcon = ContextCompat.getDrawable(context, R.mipmap.ic_launcher_round)

        assertTrue("ic_launcher 應為 AdaptiveIconDrawable", standardIcon is AdaptiveIconDrawable)
        assertTrue("ic_launcher_round 應為 AdaptiveIconDrawable", roundIcon is AdaptiveIconDrawable)
        assertNotNull("ic_launcher 應提供 monochrome 圖層", (standardIcon as AdaptiveIconDrawable).monochrome)
        assertNotNull("ic_launcher_round 應提供 monochrome 圖層", (roundIcon as AdaptiveIconDrawable).monochrome)
    }

    @Test
    fun lightModeSplashAndNotificationColors_resolveToSystemDynamicLightTokens() {
        val lightContext = nightModeContext(ApplicationProvider.getApplicationContext(), isNight = false)

        assertEquals(
            lightContext.getColor(android.R.color.system_surface_light),
            lightContext.getColor(R.color.splash_background)
        )
        assertEquals(
            lightContext.getColor(android.R.color.system_primary_container_light),
            lightContext.getColor(R.color.splash_icon_background)
        )
        assertEquals(
            lightContext.getColor(android.R.color.system_primary_light),
            lightContext.getColor(R.color.splash_icon_primary)
        )
        assertEquals(
            lightContext.getColor(android.R.color.system_on_primary_light),
            lightContext.getColor(R.color.splash_icon_on_primary)
        )
        assertEquals(
            lightContext.getColor(android.R.color.system_tertiary_light),
            lightContext.getColor(R.color.splash_icon_accent)
        )
        assertEquals(
            lightContext.getColor(android.R.color.system_tertiary_container_light),
            lightContext.getColor(R.color.splash_icon_bar_accent)
        )
        assertEquals(
            lightContext.getColor(android.R.color.system_primary_light),
            NotificationHelper.resolveNotificationAccentColor(lightContext)
        )
        assertNotNull(ContextCompat.getDrawable(lightContext, R.drawable.avd_splash_dream_bar))
    }

    @Test
    fun darkModeSplashAndNotificationColors_resolveToSystemDynamicDarkTokens() {
        val darkContext = nightModeContext(ApplicationProvider.getApplicationContext(), isNight = true)

        assertEquals(
            darkContext.getColor(android.R.color.system_surface_dark),
            darkContext.getColor(R.color.splash_background)
        )
        assertEquals(
            darkContext.getColor(android.R.color.system_primary_container_dark),
            darkContext.getColor(R.color.splash_icon_background)
        )
        assertEquals(
            darkContext.getColor(android.R.color.system_primary_dark),
            darkContext.getColor(R.color.splash_icon_primary)
        )
        assertEquals(
            darkContext.getColor(android.R.color.system_on_primary_dark),
            darkContext.getColor(R.color.splash_icon_on_primary)
        )
        assertEquals(
            darkContext.getColor(android.R.color.system_tertiary_dark),
            darkContext.getColor(R.color.splash_icon_accent)
        )
        assertEquals(
            darkContext.getColor(android.R.color.system_tertiary_container_dark),
            darkContext.getColor(R.color.splash_icon_bar_accent)
        )
        assertEquals(
            darkContext.getColor(android.R.color.system_primary_dark),
            NotificationHelper.resolveNotificationAccentColor(darkContext)
        )
        assertNotNull(ContextCompat.getDrawable(darkContext, R.drawable.avd_splash_dream_bar))
    }
}
