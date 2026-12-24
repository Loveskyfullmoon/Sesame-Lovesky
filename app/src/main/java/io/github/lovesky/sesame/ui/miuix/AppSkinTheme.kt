package io.github.lovesky.sesame.ui.miuix

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.lovesky.sesame.data.AppConfig
import top.yukonga.miuix.kmp.theme.Colors
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

object SkinThemeState {
    var revision by mutableIntStateOf(0)
        private set

    fun notifyChanged() {
        revision++
    }
}

data class SkinPreset(
    val id: String,
    val title: String,
    val subtitle: String,
    val defaultAccent: Int,
    val lightBackground: List<Color>,
    val darkBackground: List<Color>
)

data class SkinPalette(
    val accent: Color,
    val background: List<Color>,
    val glass: Color,
    val glassStrong: Color,
    val border: Color
)

object AppSkinTheme {
    const val DEFAULT_PRESET = "sakura"
    const val DEFAULT_OPACITY = 76
    const val DEFAULT_CORNER_RADIUS = 24

    val presets = listOf(
        SkinPreset(
            id = "sakura",
            title = "樱粉梦境",
            subtitle = "樱花粉与奶油白",
            defaultAccent = 0,
            lightBackground = listOf(Color(0xFFFFF8FC), Color(0xFFFFE8F2), Color(0xFFF3EEFF)),
            darkBackground = listOf(Color(0xFF21151F), Color(0xFF321C30), Color(0xFF181625))
        ),
        SkinPreset(
            id = "peach",
            title = "蜜桃晴空",
            subtitle = "蜜桃橘与晴空蓝",
            defaultAccent = 1,
            lightBackground = listOf(Color(0xFFFFF9F5), Color(0xFFFFE8E4), Color(0xFFEAF4FF)),
            darkBackground = listOf(Color(0xFF25191C), Color(0xFF352027), Color(0xFF17212B))
        ),
        SkinPreset(
            id = "twilight",
            title = "紫樱星夜",
            subtitle = "紫樱粉与暮光紫",
            defaultAccent = 2,
            lightBackground = listOf(Color(0xFFFAF6FF), Color(0xFFF0E7FF), Color(0xFFFFEAF5)),
            darkBackground = listOf(Color(0xFF1C1628), Color(0xFF2B1B36), Color(0xFF211829))
        )
    )

    val accentNames = listOf("樱花粉", "蜜桃红", "紫藤樱", "晴空蓝", "抹茶绿", "焦糖橙")
    val accentColors = listOf(
        Color(0xFFE65387),
        Color(0xFFE56873),
        Color(0xFF9A6BCF),
        Color(0xFF6484D8),
        Color(0xFF3E9B83),
        Color(0xFFC77743)
    )

    fun presetById(id: String?): SkinPreset = presets.firstOrNull { it.id == id } ?: presets.first()

    fun palette(dark: Boolean): SkinPalette {
        val config = AppConfig.INSTANCE
        val preset = presetById(config.skinPreset)
        val accent = accentColors[(config.skinAccent ?: 0).coerceIn(0, accentColors.lastIndex)]
        val opacity = (config.skinSurfaceOpacity ?: DEFAULT_OPACITY).coerceIn(45, 95) / 100f
        val glassBase = if (dark) Color(0xFF3B293B) else Color(0xFFFFFBFE)
        return SkinPalette(
            accent = if (dark) lerp(accent, Color.White, 0.12f) else accent,
            background = if (dark) preset.darkBackground else preset.lightBackground,
            glass = glassBase.copy(alpha = opacity),
            glassStrong = glassBase.copy(alpha = (opacity + 0.12f).coerceAtMost(0.96f)),
            border = if (dark) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.82f)
        )
    }

    fun colors(dark: Boolean): Colors {
        val palette = palette(dark)
        val base = if (dark) darkColorScheme() else lightColorScheme()
        val accent = palette.accent
        val onAccent = if (dark) Color(0xFF321B2A) else Color.White
        val inactiveControl = if (dark) Color(0xFF655763) else Color(0xFFD8D0D6)
        val inactiveCheck = if (dark) Color(0xFF8C7D88) else Color(0xFFB7A9B3)
        return base.copy(
            primary = accent,
            onPrimary = onAccent,
            primaryVariant = if (dark) accent else lerp(accent, Color.Black, 0.10f),
            onPrimaryVariant = onAccent,
            disabledPrimary = inactiveControl,
            disabledOnPrimary = if (dark) Color(0xFFAA9BA6) else Color(0xFFF6F1F5),
            disabledPrimaryButton = inactiveControl,
            disabledPrimarySlider = inactiveControl,
            primaryContainer = accent.copy(alpha = if (dark) 0.24f else 0.14f),
            onPrimaryContainer = if (dark) Color(0xFFFFEAF3) else lerp(accent, Color.Black, 0.30f),
            secondary = inactiveCheck,
            onSecondary = if (dark) Color.White else Color(0xFF5F515A),
            disabledSecondary = inactiveCheck.copy(alpha = 0.55f),
            disabledOnSecondary = if (dark) Color(0xFFAA9BA6) else Color(0xFFEEE8ED),
            secondaryVariant = inactiveCheck,
            onSecondaryVariant = base.onBackground,
            secondaryContainer = accent.copy(alpha = if (dark) 0.20f else 0.11f),
            onSecondaryContainer = base.onBackground,
            secondaryContainerVariant = accent.copy(alpha = 0.16f),
            onSecondaryContainerVariant = base.onBackground,
            tertiaryContainer = accent.copy(alpha = 0.10f),
            onTertiaryContainer = base.onBackground,
            tertiaryContainerVariant = accent.copy(alpha = 0.15f),
            background = Color.Transparent,
            surface = palette.glassStrong,
            surfaceVariant = palette.glass,
            surfaceContainer = palette.glass,
            surfaceContainerHigh = palette.glassStrong,
            surfaceContainerHighest = palette.glassStrong,
            outline = palette.border,
            dividerLine = accent.copy(alpha = if (dark) 0.18f else 0.12f),
            sliderKeyPoint = Color.White,
            sliderKeyPointForeground = accent,
            sliderBackground = accent.copy(alpha = if (dark) 0.28f else 0.18f)
        )
    }

    @Composable
    fun isDark(): Boolean {
        SkinThemeState.revision
        val systemDark = isSystemInDarkTheme()
        return when {
            AppConfig.INSTANCE.followSystem != false -> systemDark
            else -> AppConfig.INSTANCE.darkMode == true
        }
    }

    @Composable
    fun cornerRadius(): Dp {
        SkinThemeState.revision
        return (AppConfig.INSTANCE.skinCornerRadius ?: DEFAULT_CORNER_RADIUS).coerceIn(12, 32).dp
    }
}

@Composable
fun AppSkinBackground(content: @Composable () -> Unit) {
    val revision = SkinThemeState.revision
    val dark = AppSkinTheme.isDark()
    val palette = remember(revision, dark) { AppSkinTheme.palette(dark) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.linearGradient(palette.background))
    ) {
        if (AppConfig.INSTANCE.skinDecorations != false) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val width = size.width
                val height = size.height
                val petalColor = palette.accent.copy(alpha = if (dark) 0.09f else 0.12f)
                val sparkleColor = if (dark) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.78f)

                drawCircle(
                    color = palette.accent.copy(alpha = if (dark) 0.07f else 0.08f),
                    radius = width * 0.42f,
                    center = Offset(width * 0.98f, height * 0.06f)
                )
                drawCircle(
                    color = Color.White.copy(alpha = if (dark) 0.025f else 0.24f),
                    radius = width * 0.38f,
                    center = Offset(width * 0.02f, height * 0.78f)
                )

                val petals = listOf(
                    Offset(width * 0.84f, height * 0.14f) to -28f,
                    Offset(width * 0.93f, height * 0.23f) to 38f,
                    Offset(width * 0.10f, height * 0.63f) to 24f,
                    Offset(width * 0.18f, height * 0.71f) to -42f,
                    Offset(width * 0.77f, height * 0.88f) to 56f
                )
                petals.forEach { (center, angle) ->
                    withTransform({
                        translate(center.x, center.y)
                        rotate(angle)
                    }) {
                        drawOval(
                            color = petalColor,
                            topLeft = Offset(-width * 0.035f, -width * 0.016f),
                            size = Size(width * 0.07f, width * 0.032f)
                        )
                    }
                }

                drawSparkle(Offset(width * 0.74f, height * 0.10f), width * 0.014f, sparkleColor)
                drawSparkle(Offset(width * 0.90f, height * 0.34f), width * 0.010f, sparkleColor)
                drawSparkle(Offset(width * 0.12f, height * 0.82f), width * 0.012f, sparkleColor)
                drawSparkle(Offset(width * 0.66f, height * 0.93f), width * 0.008f, sparkleColor)
            }
        }
        content()
    }
}

@Composable
fun SakuraBloom(modifier: Modifier = Modifier, color: Color) {
    Canvas(modifier = modifier) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val unit = size.minDimension
        repeat(5) { index ->
            withTransform({ rotate(index * 72f, pivot = center) }) {
                drawOval(
                    color = color.copy(alpha = 0.74f),
                    topLeft = Offset(center.x - unit * 0.16f, center.y - unit * 0.44f),
                    size = Size(unit * 0.32f, unit * 0.43f)
                )
            }
        }
        drawCircle(color = Color(0xFFFFE4A8), radius = unit * 0.105f, center = center)
        drawCircle(color = Color.White.copy(alpha = 0.72f), radius = unit * 0.045f, center = center)
    }
}

private fun DrawScope.drawSparkle(center: Offset, radius: Float, color: Color) {
    val path = Path().apply {
        moveTo(center.x, center.y - radius)
        quadraticTo(center.x, center.y, center.x + radius, center.y)
        quadraticTo(center.x, center.y, center.x, center.y + radius)
        quadraticTo(center.x, center.y, center.x - radius, center.y)
        quadraticTo(center.x, center.y, center.x, center.y - radius)
        close()
    }
    drawPath(path, color)
}
