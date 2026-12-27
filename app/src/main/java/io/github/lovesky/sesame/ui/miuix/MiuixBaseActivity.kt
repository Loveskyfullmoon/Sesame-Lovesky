package io.github.lovesky.sesame.ui.miuix

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.core.view.WindowCompat
import io.github.lovesky.sesame.R
import io.github.lovesky.sesame.data.AppConfig
import io.github.lovesky.sesame.data.ViewAppInfo
import io.github.lovesky.sesame.util.LanguageUtil
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.TextStyles
import top.yukonga.miuix.kmp.theme.ThemeController

/**
 * 圆润中文 UI 字体：阿里妈妈方圆体 VF（内置 TTF，随字体粗细轴映射 400~800）。
 * 通过覆盖 Miuix 的 TextStyles，让全部页面（含偏好设置行、弹窗、日志）统一换成圆润字体。
 */
@OptIn(ExperimentalTextApi::class)
private val RoundedCnFontFamily = FontFamily(
    Font(
        resId = R.font.rounded_cn,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(400))
    ),
    Font(
        resId = R.font.rounded_cn,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(500))
    ),
    Font(
        resId = R.font.rounded_cn,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(600))
    ),
    Font(
        resId = R.font.rounded_cn,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(FontVariation.weight(700))
    ),
    Font(
        resId = R.font.rounded_cn,
        weight = FontWeight.ExtraBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(800))
    )
)

private fun TextStyles.withRoundedFont(): TextStyles = copy(
    main = main.copy(fontFamily = RoundedCnFontFamily),
    paragraph = paragraph.copy(fontFamily = RoundedCnFontFamily),
    body1 = body1.copy(fontFamily = RoundedCnFontFamily),
    body2 = body2.copy(fontFamily = RoundedCnFontFamily),
    button = button.copy(fontFamily = RoundedCnFontFamily),
    footnote1 = footnote1.copy(fontFamily = RoundedCnFontFamily),
    footnote2 = footnote2.copy(fontFamily = RoundedCnFontFamily),
    headline1 = headline1.copy(fontFamily = RoundedCnFontFamily),
    headline2 = headline2.copy(fontFamily = RoundedCnFontFamily),
    subtitle = subtitle.copy(fontFamily = RoundedCnFontFamily),
    title1 = title1.copy(fontFamily = RoundedCnFontFamily),
    title2 = title2.copy(fontFamily = RoundedCnFontFamily),
    title3 = title3.copy(fontFamily = RoundedCnFontFamily),
    title4 = title4.copy(fontFamily = RoundedCnFontFamily)
)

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
                val baseStyles = MiuixTheme.textStyles
                val roundedStyles = remember(baseStyles) { baseStyles.withRoundedFont() }
                MiuixTheme(colors = MiuixTheme.colorScheme, textStyles = roundedStyles) {
                    AppSkinBackground {
                        content()
                    }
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
