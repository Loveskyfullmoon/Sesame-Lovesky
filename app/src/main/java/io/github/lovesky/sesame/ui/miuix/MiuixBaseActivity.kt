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

/** 站酷快乐体（OFL）：软萌圆润，适合樱粉等可爱主题 */
private val ZcoolKuaileFontFamily = FontFamily(Font(R.font.zcool_kuaile, weight = FontWeight.Normal))
/** 站酷小薇体（OFL）：清雅文艺，适合简约卡片 */
private val ZcoolXiaoweiFontFamily = FontFamily(Font(R.font.zcool_xiaowei, weight = FontWeight.Normal))
/** 站酷庆科黄油体（OFL）：厚实饱满，适合标题与活动页 */
private val ZcoolHuangyouFontFamily = FontFamily(Font(R.font.zcool_huangyou, weight = FontWeight.Normal))
/** 马善政毛笔楷书（OFL）：国风手写，适合古风与节日主题 */
private val MaShanZhengFontFamily = FontFamily(Font(R.font.ma_shan_zheng, weight = FontWeight.Normal))

private fun TextStyles.withFontFamily(family: FontFamily): TextStyles = copy(
    main = main.copy(fontFamily = family),
    paragraph = paragraph.copy(fontFamily = family),
    body1 = body1.copy(fontFamily = family),
    body2 = body2.copy(fontFamily = family),
    button = button.copy(fontFamily = family),
    footnote1 = footnote1.copy(fontFamily = family),
    footnote2 = footnote2.copy(fontFamily = family),
    headline1 = headline1.copy(fontFamily = family),
    headline2 = headline2.copy(fontFamily = family),
    subtitle = subtitle.copy(fontFamily = family),
    title1 = title1.copy(fontFamily = family),
    title2 = title2.copy(fontFamily = family),
    title3 = title3.copy(fontFamily = family),
    title4 = title4.copy(fontFamily = family)
)

/** 皮肤设置里可选的界面字体；family = null 表示恢复 Miuix/系统原始字体 */
data class AppFontOption(
    val id: String,
    val title: String,
    val subtitle: String,
    val family: FontFamily?
)

object AppFonts {
    val options: List<AppFontOption> = listOf(
        AppFontOption("default", "系统默认（最初字体）", "内置方圆体之前的原始界面字体", null),
        AppFontOption("rounded", "阿里妈妈方圆体 VF", "圆润现代 · 支持多字重变化", RoundedCnFontFamily),
        AppFontOption("kuaile", "站酷快乐体", "软萌俏皮 · 适合樱粉主题", ZcoolKuaileFontFamily),
        AppFontOption("xiaowei", "站酷小薇体", "清雅文艺 · 适合简约卡片", ZcoolXiaoweiFontFamily),
        AppFontOption("huangyou", "站酷庆科黄油体", "厚实饱满 · 适合标题与活动页", ZcoolHuangyouFontFamily),
        AppFontOption("mashanzheng", "马善政毛笔楷书", "国风手写 · 适合古风与节日", MaShanZhengFontFamily)
    )

    fun familyById(id: String?): FontFamily? = options.firstOrNull { it.id == id }?.family

    fun applyTo(base: TextStyles, id: String?): TextStyles {
        val family = familyById(id) ?: return base
        return base.withFontFamily(family)
    }
}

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
                val fontId = AppConfig.INSTANCE.skinFont
                val styled = remember(baseStyles, fontId) { AppFonts.applyTo(baseStyles, fontId) }
                MiuixTheme(colors = MiuixTheme.colorScheme, textStyles = styled) {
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
