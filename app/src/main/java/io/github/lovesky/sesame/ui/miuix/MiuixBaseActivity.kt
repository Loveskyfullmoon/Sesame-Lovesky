package io.github.lovesky.sesame.ui.miuix

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.core.view.WindowCompat
import io.github.lovesky.sesame.data.AppConfig
import io.github.lovesky.sesame.data.ViewAppInfo
import io.github.lovesky.sesame.util.LanguageUtil
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController

open class MiuixBaseActivity : AppCompatActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LanguageUtil.setLocal(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ViewAppInfo.init(applicationContext)
        setupSystemBars()
    }

    /** 所有页面共享皮肤、深色模式与樱花玻璃背景。 */
    protected fun setAppContent(content: @Composable () -> Unit) {
        setContent {
            val revision = SkinThemeState.revision
            val colorSchemeMode = when {
                AppConfig.INSTANCE.followSystem != false -> ColorSchemeMode.System
                AppConfig.INSTANCE.darkMode == true -> ColorSchemeMode.Dark
                else -> ColorSchemeMode.Light
            }
            val controller = remember(revision, colorSchemeMode) {
                ThemeController(
                    colorSchemeMode = colorSchemeMode,
                    lightColors = AppSkinTheme.colors(dark = false),
                    darkColors = AppSkinTheme.colors(dark = true)
                )
            }
            MiuixTheme(controller) {
                AppSkinBackground {
                    content()
                }
            }
        }
    }

    private fun setupSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        val isDark = if (AppConfig.INSTANCE.followSystem != false) {
            (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        } else {
            AppConfig.INSTANCE.darkMode == true
        }
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !isDark
            isAppearanceLightNavigationBars = !isDark
        }
    }
}
