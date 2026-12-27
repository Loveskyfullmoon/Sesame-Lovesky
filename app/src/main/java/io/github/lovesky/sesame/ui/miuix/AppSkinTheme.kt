package io.github.lovesky.sesame.ui.miuix

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import kotlinx.coroutines.delay
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.lovesky.sesame.data.AppConfig
import top.yukonga.miuix.kmp.theme.Colors
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.random.Random

object SkinThemeState {
    var revision by mutableIntStateOf(0)
        private set

    /**
     * 全局连续动画时钟（秒）：由 [AppSkinBackground] 定时写入，只在绘制阶段读取，
     * 用于驱动花瓣、光点、玻璃边缘折射等动效，避免无限动画周期重置造成跳变。
     */
    var clock by mutableFloatStateOf(0f)

    /** 低帧率时钟（秒）：仅驱动光晕呼吸/缩放，避免高频刷新整屏图层 */
    var glowClock by mutableFloatStateOf(0f)

    fun notifyChanged() {
        revision++
    }
}

/** 当前卡片滚动液态强度（0~1，绘制阶段读取，驱动卡片放大/液态回弹） */
val LocalCardLiquid = compositionLocalOf<State<Float>> { mutableFloatStateOf(0f) }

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
    const val DEFAULT_CORNER_RADIUS = 28

    val presets = listOf(
        SkinPreset(
            id = "sakura",
            title = "樱粉梦境",
            subtitle = "樱花粉与奶油白",
            defaultAccent = 0,
            lightBackground = listOf(Color(0xFFFFF8FC), Color(0xFFFFE4F0), Color(0xFFF0E9FF)),
            darkBackground = listOf(Color(0xFF21151F), Color(0xFF321C30), Color(0xFF181625))
        ),
        SkinPreset(
            id = "peach",
            title = "蜜桃晴空",
            subtitle = "蜜桃橘与晴空蓝",
            defaultAccent = 1,
            lightBackground = listOf(Color(0xFFFFF9F5), Color(0xFFFFE4DE), Color(0xFFE1F0FF)),
            darkBackground = listOf(Color(0xFF25191C), Color(0xFF352027), Color(0xFF17212B))
        ),
        SkinPreset(
            id = "twilight",
            title = "紫樱星夜",
            subtitle = "紫樱粉与暮光紫",
            defaultAccent = 2,
            lightBackground = listOf(Color(0xFFFAF6FF), Color(0xFFEDE2FF), Color(0xFFFFE6F4)),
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
        // 透明度范围 0%~100%：0 接近全透，100 接近不透明
        val opacity = (config.skinSurfaceOpacity ?: DEFAULT_OPACITY).coerceIn(0, 100) / 100f
        val glassBase = if (dark) Color(0xFF3B293B) else Color(0xFFFFFBFE)
        // 玻璃底保留通透感：即使滑到最高不透明度也留出一部分底纹透出来，让毛玻璃可见
        val glassAlpha = (0.05f + opacity * 0.80f).coerceIn(0.05f, 0.86f)
        return SkinPalette(
            accent = if (dark) lerp(accent, Color.White, 0.12f) else accent,
            background = if (dark) preset.darkBackground else preset.lightBackground,
            glass = glassBase.copy(alpha = glassAlpha),
            glassStrong = glassBase.copy(alpha = (glassAlpha + 0.10f).coerceAtMost(0.92f)),
            border = if (dark) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.88f)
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
        return (AppConfig.INSTANCE.skinCornerRadius ?: DEFAULT_CORNER_RADIUS).coerceIn(0, 50).dp
    }

    /**
     * 皮肤圆角：使用大圆角圆角矩形；圆角足够圆润的同时保持系统硬件裁剪，
     * 避免超长日志卡片使用自定义路径裁剪时生成超大离屏位图。
     */
    @Composable
    fun cardShape(radius: Dp = cornerRadius()): Shape {
        return remember(radius) { RoundedCornerShape(radius) }
    }

    /** 列表中单行/小卡片的固定圆角，避免在列表项内反复创建 Shape */
    val listRowShape: Shape = RoundedCornerShape(16.dp)
    val listCardShape: Shape = RoundedCornerShape(18.dp)
}

/**
 * 毛玻璃浮层：柔和悬浮投影 + 半透明渐变底 + 斜向高光 + 底部压边 + 高光渐变描边。
 * 用于卡片、底部导航胶囊、弹窗等需要悬浮在底纹之上的玻璃表面。
 */
@Composable
fun Modifier.floatGlass(
    shape: Shape,
    strong: Boolean = true,
    elevation: Dp = 16.dp,
    tint: Color? = null,
    borderAlpha: Float = 1f,
    overlayBrush: Brush? = null,
    // 是否绘制卡片花纹与玻璃边缘折射（日志超长卡片 elevation=0 时默认关闭，避免无谓开销）
    decorate: Boolean = elevation > 0.dp
): Modifier {
    val revision = SkinThemeState.revision
    val dark = AppSkinTheme.isDark()
    val liquidState = LocalCardLiquid.current
    val palette = remember(revision, dark) { AppSkinTheme.palette(dark) }
    val accent = tint ?: palette.accent
    val base = if (strong) palette.glassStrong else palette.glass
    // 以当前玻璃透明度推算「玻璃感强度」：0% 时高光/描边也一起变淡，保证真的能透出底纹
    val glassiness = ((base.alpha - 0.05f) / 0.80f).coerceIn(0f, 1f)
    val topFill = base.copy(alpha = (base.alpha + 0.04f).coerceAtMost(0.94f))
    val bottomFill = base.copy(alpha = (base.alpha - 0.12f).coerceAtLeast(0.02f))
    val fill = Brush.linearGradient(
        colorStops = arrayOf(
            0f to topFill,
            0.55f to bottomFill,
            1f to bottomFill
        )
    )
    val sheenScale = 0.30f + 0.70f * glassiness
    val sheen = Brush.linearGradient(
        colorStops = arrayOf(
            0f to Color.White.copy(alpha = (if (dark) 0.24f else 0.58f) * sheenScale),
            0.26f to Color.White.copy(alpha = (if (dark) 0.07f else 0.18f) * sheenScale),
            0.52f to Color.Transparent,
            0.78f to Color.Transparent,
            1f to accent.copy(alpha = (if (dark) 0.14f else 0.10f) * sheenScale)
        )
    )
    val borderScale = 0.35f + 0.65f * glassiness
    val borderBrush = Brush.linearGradient(
        colorStops = arrayOf(
            0f to Color.White.copy(alpha = ((if (dark) 0.46f else 0.98f) * borderAlpha * borderScale).coerceAtMost(1f)),
            0.32f to Color.White.copy(alpha = ((if (dark) 0.18f else 0.46f) * borderAlpha * borderScale).coerceAtMost(1f)),
            0.68f to accent.copy(alpha = ((if (dark) 0.24f else 0.14f) * borderAlpha * borderScale).coerceAtMost(1f)),
            1f to Color.White.copy(alpha = ((if (dark) 0.28f else 0.68f) * borderAlpha * borderScale).coerceAtMost(1f))
        )
    )
    val shadowColor = accent.copy(alpha = if (dark) 0.34f else 0.20f)
    var modifier = this
    if (elevation > 0.dp) {
        // 用多层半透明路径叠加模拟高斯投影：不会像系统 elevation 阴影那样在长卡片上分配超大阴影位图
        modifier = modifier.drawWithCache {
            val shadowPath: Path? = try {
                when (val outline = shape.createOutline(size, layoutDirection, this)) {
                    is Outline.Generic -> outline.path
                    is Outline.Rounded -> Path().apply { addRoundRect(outline.roundRect) }
                    is Outline.Rectangle -> Path().apply { addRect(outline.rect) }
                    else -> null
                }
            } catch (_: Throwable) {
                null
            }
            val center = Offset(size.width / 2f, size.height / 2f)
            val blur = elevation.toPx() * 0.85f
            val drop = elevation.toPx() * 0.34f
            val alphaBase = shadowColor.alpha
            val layers = 4
            val scaleXs = FloatArray(layers)
            val scaleYs = FloatArray(layers)
            val offsets = FloatArray(layers)
            val alphas = FloatArray(layers)
            for (i in 0 until layers) {
                val f = (i + 1) / layers.toFloat()
                val expand = blur * f
                scaleXs[i] = if (size.width > 0f) (size.width + expand * 2f) / size.width else 1f
                scaleYs[i] = if (size.height > 0f) (size.height + expand * 2f) / size.height else 1f
                offsets[i] = drop * (0.55f + 0.45f * f)
                alphas[i] = alphaBase * (0.42f - 0.075f * i)
            }
            onDrawBehind {
                val path = shadowPath ?: return@onDrawBehind
                for (i in 0 until layers) {
                    withTransform({
                        translate(left = 0f, top = offsets[i])
                        scale(scaleX = scaleXs[i], scaleY = scaleYs[i], pivot = center)
                    }) {
                        drawPath(path = path, color = shadowColor.copy(alpha = alphas[i]))
                    }
                }
            }
        }
    }
    modifier = modifier
        .clip(shape)
        .background(fill, shape)
        .background(sheen, shape)
    if (overlayBrush != null) {
        modifier = modifier.background(overlayBrush, shape)
    }
    modifier = modifier.drawBehind {
        // 左上柔光：模拟玻璃的漫反射高光
        val glowCenter = Offset(size.width * 0.04f, 0f)
        val glowRadius = size.width * 0.58f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = (if (dark) 0.16f else 0.44f) * sheenScale),
                    Color.Transparent
                ),
                center = glowCenter,
                radius = glowRadius
            ),
            radius = glowRadius,
            center = glowCenter
        )
        // 底部压边：让玻璃有厚度与悬浮感
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.Transparent,
                    Color.Black.copy(alpha = (if (dark) 0.18f else 0.045f) * sheenScale)
                )
            )
        )
        if (decorate) {
            val liquid = liquidState.value.coerceIn(0f, 1f)
            // 空闲时不读取全局动画时钟：否则每张卡片都会跟着 60fps 时钟逐帧重绘，
            // 列表里几十张卡片叠加就是界面持续掉帧的主因。滚动时 liquid>0 才读取时钟做动态折射。
            val clock = if (liquid > 0.01f) SkinThemeState.clock else 0f
            // 中层卡片花纹：角落星芒、花瓣水印与细碎光点，低透明度不抢内容
            drawGlassCardPattern(
                accent = accent,
                dark = dark,
                alphaScale = sheenScale,
                liquid = liquid
            )
            // 玻璃边缘折射：模拟底纹花瓣从卡片边缘穿过时被放大、弯折的光斑
            drawGlassEdgeRefraction(
                clock = clock,
                accent = accent,
                dark = dark,
                alphaScale = sheenScale,
                liquid = liquid
            )
        }
    }
    return modifier.border(width = 1.15.dp, brush = borderBrush, shape = shape)
}

private fun frac(value: Float): Float = value - floor(value)

/** 卡片内的柔和花纹：右上角星芒花瓣、左下角星点花边与四角流光 */
private fun DrawScope.drawGlassCardPattern(
    accent: Color,
    dark: Boolean,
    alphaScale: Float,
    liquid: Float
) {
    val w = size.width
    val h = size.height
    if (w < 80f || h < 60f) return
    val baseAlpha = (if (dark) 0.16f else 0.20f) * alphaScale
    val boost = 1f + liquid * 0.8f

    // 右上角：小花瓣组合 + 星芒
    val corner = Offset(w - 30.dp.toPx(), 26.dp.toPx())
    val petalR = 7.5.dp.toPx()
    repeat(4) { i ->
        withTransform({ rotate(i * 90f + 18f, pivot = corner) }) {
            drawOval(
                color = accent.copy(alpha = baseAlpha * 0.62f * boost),
                topLeft = Offset(corner.x - petalR * 0.42f, corner.y - petalR * 1.55f),
                size = Size(petalR * 0.84f, petalR * 1.30f)
            )
        }
    }
    drawCircle(
        color = Color.White.copy(alpha = baseAlpha * 0.95f * boost),
        radius = petalR * 0.40f,
        center = corner
    )
    drawSparkle(
        center = Offset(w - 52.dp.toPx(), 16.dp.toPx()),
        radius = 4.2.dp.toPx(),
        color = accent.copy(alpha = baseAlpha * 0.85f * boost)
    )
    drawSparkle(
        center = Offset(w - 16.dp.toPx(), 48.dp.toPx()),
        radius = 3.2.dp.toPx(),
        color = Color.White.copy(alpha = baseAlpha * 0.85f * boost)
    )

    // 左下角：斜向点阵花边 + 小星芒
    val dotR = 1.55.dp.toPx()
    repeat(5) { row ->
        repeat(2 + (4 - row) / 2) { col ->
            val x = 18.dp.toPx() + col * 9.dp.toPx() + row * 7.dp.toPx()
            val y = h - 16.dp.toPx() - row * 7.dp.toPx()
            if (x < w * 0.42f && y > h * 0.35f) {
                drawCircle(
                    color = accent.copy(alpha = baseAlpha * (0.34f - row * 0.035f).coerceAtLeast(0.12f)),
                    radius = dotR * (1f - row * 0.06f),
                    center = Offset(x, y)
                )
            }
        }
    }
    drawSparkle(
        center = Offset(24.dp.toPx(), h - 34.dp.toPx()),
        radius = 4.6.dp.toPx(),
        color = Color.White.copy(alpha = baseAlpha * 0.72f * boost)
    )

    // 右下角与左上角的柔和弧线，像玻璃上的花纹拉丝
    val strokeW = 1.2.dp.toPx()
    drawArc(
        color = accent.copy(alpha = baseAlpha * 0.32f),
        startAngle = 188f,
        sweepAngle = 72f,
        useCenter = false,
        topLeft = Offset(w - 74.dp.toPx(), h - 62.dp.toPx()),
        size = Size(62.dp.toPx(), 50.dp.toPx()),
        style = Stroke(width = strokeW, cap = StrokeCap.Round)
    )
    drawArc(
        color = Color.White.copy(alpha = baseAlpha * 0.42f),
        startAngle = 18f,
        sweepAngle = 64f,
        useCenter = false,
        topLeft = Offset(10.dp.toPx(), 8.dp.toPx()),
        size = Size(48.dp.toPx(), 40.dp.toPx()),
        style = Stroke(width = strokeW, cap = StrokeCap.Round)
    )
}

/**
 * 卡片边缘的玻璃气泡光边（参考滑动效果视频的白色玻璃边缘）：
 * - 顶部有一道柔和的白色高光带 + 沿边缓慢游走的气泡反光；
 * - 底部与侧边带入轻微主题色折射光，滚动时随液态强度增亮放大。
 */
private fun DrawScope.drawGlassEdgeRefraction(
    clock: Float,
    accent: Color,
    dark: Boolean,
    alphaScale: Float,
    liquid: Float
) {
    val w = size.width
    val h = size.height
    if (w < 80f || h < 60f) return
    val intensity = (0.85f + liquid * 0.55f) * alphaScale
    // 顶部白色玻璃内发光带
    val topBand = (h * 0.085f).coerceIn(10.dp.toPx(), 22.dp.toPx())
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = (if (dark) 0.20f else 0.52f) * intensity),
                Color.White.copy(alpha = (if (dark) 0.06f else 0.16f) * intensity),
                Color.Transparent
            ),
            startY = 0f,
            endY = topBand
        ),
        topLeft = Offset.Zero,
        size = Size(w, topBand)
    )
    // 底部主题色折射光带
    val bottomBand = (h * 0.11f).coerceIn(12.dp.toPx(), 26.dp.toPx())
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                Color.Transparent,
                accent.copy(alpha = (if (dark) 0.10f else 0.10f) * intensity),
                Color.White.copy(alpha = (if (dark) 0.06f else 0.20f) * intensity)
            ),
            startY = h - bottomBand,
            endY = h
        ),
        topLeft = Offset(0f, h - bottomBand),
        size = Size(w, bottomBand)
    )
    // 沿顶部边缘滑动的气泡高光（白色为主，滚动时更亮更大）
    val topT = frac(clock * 0.060f + 0.16f)
    val topX = w * (-0.18f + topT * 1.36f)
    val topW = (w * 0.30f).coerceAtLeast(80.dp.toPx())
    val topH = (h * 0.13f).coerceIn(14.dp.toPx(), 30.dp.toPx())
    drawOval(
        brush = Brush.radialGradient(
            colors = listOf(
                Color.White.copy(alpha = (if (dark) 0.26f else 0.72f) * intensity),
                Color.White.copy(alpha = (if (dark) 0.08f else 0.24f) * intensity),
                Color.Transparent
            ),
            center = Offset(topX, 0f),
            radius = topW * 0.56f
        ),
        topLeft = Offset(topX - topW * 0.5f, -topH * 0.35f),
        size = Size(topW, topH)
    )
    // 底部反向游走的折射亮带
    val bottomT = frac(-clock * 0.048f + 0.62f)
    val bottomX = w * (-0.14f + bottomT * 1.28f)
    val bottomW = (w * 0.34f).coerceAtLeast(90.dp.toPx())
    val bottomH = (h * 0.14f).coerceIn(14.dp.toPx(), 32.dp.toPx())
    drawOval(
        brush = Brush.radialGradient(
            colors = listOf(
                accent.copy(alpha = (if (dark) 0.20f else 0.20f) * intensity),
                Color.White.copy(alpha = (if (dark) 0.10f else 0.30f) * intensity),
                Color.Transparent
            ),
            center = Offset(bottomX, h),
            radius = bottomW * 0.56f
        ),
        topLeft = Offset(bottomX - bottomW * 0.5f, h - bottomH * 0.65f),
        size = Size(bottomW, bottomH)
    )
    // 左侧竖向玻璃高光（像气泡左缘被压扁的亮边）
    val sideT = frac(clock * 0.042f + 0.28f)
    val sideY = h * (-0.10f + sideT * 1.20f)
    val sideW = (w * 0.032f).coerceIn(8.dp.toPx(), 18.dp.toPx())
    val sideH = (h * 0.30f).coerceAtLeast(40.dp.toPx())
    drawOval(
        brush = Brush.radialGradient(
            colors = listOf(
                Color.White.copy(alpha = (if (dark) 0.16f else 0.48f) * intensity),
                Color.White.copy(alpha = 0.08f * intensity),
                Color.Transparent
            ),
            center = Offset(0f, sideY),
            radius = sideH * 0.55f
        ),
        topLeft = Offset(-sideW * 0.35f, sideY - sideH * 0.5f),
        size = Size(sideW, sideH)
    )
    // 顶部与左上角气泡亮边（细白线）
    val rimW = (1.4.dp.toPx() * (1f + liquid * 0.5f)).coerceAtMost(3.dp.toPx())
    drawRect(
        brush = Brush.horizontalGradient(
            colors = listOf(
                Color.White.copy(alpha = (if (dark) 0.18f else 0.38f) * intensity),
                Color.White.copy(alpha = (if (dark) 0.30f else 0.62f) * intensity),
                Color.Transparent
            ),
            startX = 0f,
            endX = w * 0.72f
        ),
        topLeft = Offset(w * 0.10f, rimW * 0.5f),
        size = Size(w * 0.62f, rimW)
    )
}

private data class PetalSpec(
    val x: Float,
    val size: Float,
    val speed: Float,
    val offset: Float,
    val swayAmp: Float,
    val swayFreq: Float,
    val swayPhase: Float,
    val rotStart: Float,
    val rotSpeed: Float,
    val alpha: Float,
    val warm: Float
)

private data class MoteSpec(
    val x: Float,
    val offset: Float,
    val speed: Float,
    val size: Float,
    val drift: Float,
    val phase: Float,
    val twinkle: Float,
    val alpha: Float,
    val star: Boolean,
    val rose: Boolean
)

private fun createPetalSpecs(): List<PetalSpec> {
    val random = Random(20260418)
    return List(18) { index ->
        val depth = random.nextFloat()
        PetalSpec(
            x = random.nextFloat(),
            size = 0.016f + depth * 0.032f,
            speed = 0.55f + depth * 0.78f,
            offset = (index / 22f + random.nextFloat() * 0.10f) % 1f,
            swayAmp = 0.018f + random.nextFloat() * 0.052f,
            swayFreq = 0.65f + random.nextFloat() * 1.7f,
            swayPhase = random.nextFloat() * 6.283f,
            rotStart = random.nextFloat() * 360f,
            rotSpeed = (if (random.nextBoolean()) 1f else -1f) * (0.35f + random.nextFloat() * 1.15f),
            alpha = 0.16f + depth * 0.22f,
            warm = random.nextFloat()
        )
    }
}

private fun createMoteSpecs(): List<MoteSpec> {
    val random = Random(7788)
    return List(16) { index ->
        MoteSpec(
            x = random.nextFloat(),
            offset = (index / 16f + random.nextFloat() * 0.18f) % 1f,
            speed = 0.38f + random.nextFloat() * 0.62f,
            size = 0.0016f + random.nextFloat() * 0.0028f,
            drift = 0.5f + random.nextFloat() * 1.4f,
            phase = random.nextFloat() * 6.283f,
            twinkle = 0.8f + random.nextFloat() * 2.4f,
            alpha = 0.35f + random.nextFloat() * 0.42f,
            star = index % 4 == 0,
            rose = index % 3 == 0
        )
    }
}

private val petalTemplate: Path by lazy {
    Path().apply {
        moveTo(0f, -1f)
        cubicTo(0.62f, -0.86f, 1.02f, -0.22f, 0.78f, 0.42f)
        cubicTo(0.62f, 0.86f, 0.22f, 1.02f, 0f, 0.72f)
        cubicTo(-0.22f, 1.02f, -0.62f, 0.86f, -0.78f, 0.42f)
        cubicTo(-1.02f, -0.22f, -0.62f, -0.86f, 0f, -1f)
        close()
    }
}

private fun smoothStep(edge0: Float, edge1: Float, value: Float): Float {
    if (edge0 == edge1) return if (value < edge0) 0f else 1f
    val t = ((value - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

@Composable
fun AppSkinBackground(content: @Composable () -> Unit) {
    val revision = SkinThemeState.revision
    val dark = AppSkinTheme.isDark()
    val palette = remember(revision, dark) { AppSkinTheme.palette(dark) }
    val decorations = AppConfig.INSTANCE.skinDecorations != false
    // 连续帧时钟：取代会周期性归零的无限动画，花瓣/光点全程连续无跳变。
    // 背景装饰只需要约 24fps：全屏卡通场景/花瓣路径每帧重建开销较大，限帧后仍保持柔和动画，
    // 但 CPU/GPU 绘制压力下降一半以上；关闭背景装饰时不再驱动时钟，避免无意义的帧回调。
    LaunchedEffect(decorations) {
        if (!decorations) {
            SkinThemeState.clock = 0f
            SkinThemeState.glowClock = 0f
            return@LaunchedEffect
        }
        // 用 delay 定时更新而不是 withFrameNanos 逐帧回调：后者会以 60fps 唤醒 Compose 帧调度，
        // 即使不重绘也会产生大量临时对象。花瓣层单独以约 30fps 刷新保证掉落顺滑；
        // 静态卡通场景不参与刷新，光晕呼吸单独使用 5fps 时钟，避免整屏图层高频重绘。
        val startNanos = System.nanoTime()
        var lastGlowStep = -1L
        while (true) {
            val elapsed = System.nanoTime() - startNanos
            SkinThemeState.clock = elapsed / 1_000_000_000f
            val glowStep = elapsed / 200_000_000L
            if (glowStep != lastGlowStep) {
                lastGlowStep = glowStep
                SkinThemeState.glowClock = glowStep * 0.2f
            }
            delay(33L)
        }
    }
    val petalSpecs = remember { createPetalSpecs() }
    val moteSpecs = remember { createMoteSpecs() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colorStops = arrayOf(
                        0f to palette.background[0],
                        0.46f to palette.background[1],
                        1f to palette.background[2]
                    )
                )
            )
    ) {
        // 光晕层单独绘制，呼吸只通过图层透明度/缩放完成；径向渐变 Brush 缓存到 drawWithCache，
        // 避免图层每帧重录时反复创建 Shader 造成 GC
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val clock = SkinThemeState.glowClock
                    alpha = 0.86f + 0.14f * ((sin(clock * 0.42f) + 1f) * 0.5f)
                    scaleX = 1f + 0.015f * sin(clock * 0.31f)
                    scaleY = 1f + 0.015f * cos(clock * 0.27f)
                }
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    val accent = palette.accent
                    val lilac = lerp(accent, Color(0xFF8F7BFF), 0.55f)
                    val c1 = Offset(w * 0.89f, h * 0.075f)
                    val r1 = w * 0.64f
                    val b1 = Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = if (dark) 0.26f else 0.24f), Color.Transparent),
                        center = c1, radius = r1
                    )
                    val c2 = Offset(w * 0.065f, h * 0.54f)
                    val r2 = w * 0.58f
                    val b2 = Brush.radialGradient(
                        colors = listOf(lilac.copy(alpha = if (dark) 0.20f else 0.17f), Color.Transparent),
                        center = c2, radius = r2
                    )
                    val c3 = Offset(w * 0.845f, h * 0.88f)
                    val r3 = w * 0.54f
                    val b3 = Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = if (dark) 0.06f else 0.58f), Color.Transparent),
                        center = c3, radius = r3
                    )
                    val c4 = Offset(w * 0.185f, h * 0.12f)
                    val r4 = w * 0.44f
                    val b4 = Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = 0.10f), Color.Transparent),
                        center = c4, radius = r4
                    )
                    onDrawBehind {
                        drawCircle(brush = b1, radius = r1, center = c1)
                        drawCircle(brush = b2, radius = r2, center = c2)
                        drawCircle(brush = b3, radius = r3, center = c3)
                        drawCircle(brush = b4, radius = r4, center = c4)
                    }
                }
        )
        if (decorations) {
            // 最底层：二次元卡通小场景（Q版猫猫、兔兔、云朵、星星、爱心、草坡）
            // 静态绘制一次，不读取动画时钟，花瓣刷新时不再重复绘制整屏场景
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCuteBottomScene(palette, dark, 0f)
            }
            // 花瓣与光点独立层：约 30fps 平滑掉落，只重绘这一层，二级页面也能保持顺滑
            Canvas(modifier = Modifier.fillMaxSize()) {
                val clock = SkinThemeState.clock
                val phase = clock * 0.7f
                drawFallingPetals(petalSpecs, palette, dark, clock, phase)
                drawFloatingMotes(moteSpecs, palette, dark, clock, phase)
            }
        }
        content()
    }
}

private fun DrawScope.drawGlowOrbs(palette: SkinPalette, dark: Boolean, glow: Float) {
    val w = size.width
    val h = size.height
    val accent = palette.accent
    val lilac = lerp(accent, Color(0xFF8F7BFF), 0.55f)

    val c1 = Offset(w * (0.92f - 0.06f * glow), h * (0.05f + 0.05f * glow))
    val r1 = w * 0.64f
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(accent.copy(alpha = if (dark) 0.26f else 0.24f), Color.Transparent),
            center = c1,
            radius = r1
        ),
        radius = r1,
        center = c1
    )

    val c2 = Offset(w * (0.03f + 0.07f * glow), h * (0.56f - 0.04f * glow))
    val r2 = w * 0.58f
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(lilac.copy(alpha = if (dark) 0.20f else 0.17f), Color.Transparent),
            center = c2,
            radius = r2
        ),
        radius = r2,
        center = c2
    )

    val c3 = Offset(w * (0.88f - 0.07f * glow), h * (0.90f - 0.04f * glow))
    val r3 = w * 0.54f
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color.White.copy(alpha = if (dark) 0.06f else 0.58f),
                Color.Transparent
            ),
            center = c3,
            radius = r3
        ),
        radius = r3,
        center = c3
    )

    val c4 = Offset(w * (0.16f + 0.05f * glow), h * (0.10f + 0.04f * glow))
    val r4 = w * 0.44f
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(accent.copy(alpha = if (dark) 0.10f else 0.10f), Color.Transparent),
            center = c4,
            radius = r4
        ),
        radius = r4,
        center = c4
    )
}

private fun DrawScope.drawFallingPetals(
    specs: List<PetalSpec>,
    palette: SkinPalette,
    dark: Boolean,
    clock: Float,
    phase: Float
) {
    val w = size.width
    val h = size.height
    val deep = lerp(palette.accent, Color(0xFFFFB7D4), 0.38f)
    val light = lerp(palette.accent, Color.White, 0.64f)
    val cycleSeconds = 24f
    specs.forEach { spec ->
        // 连续时钟驱动：t 单调递增后取小数，循环处空间上连续，不再整批跳变
        val t = frac(clock * spec.speed / cycleSeconds + spec.offset)
        val y = -h * 0.08f + t * (h * 1.17f)
        val angle = phase * spec.swayFreq + spec.swayPhase
        val x = spec.x * w +
            sin(angle) * spec.swayAmp * w +
            sin(angle * 0.5f + 1.3f) * spec.swayAmp * w * 0.32f
        val edgeFade = smoothStep(0f, 0.06f, t) * (1f - smoothStep(0.92f, 1f, t))
        val alpha = spec.alpha * edgeFade * (if (dark) 0.90f else 1f)
        if (alpha <= 0.01f) return@forEach
        val radius = spec.size * w
        // 旋转也直接由连续时钟驱动，避免循环边界角度跳变
        val rotation = spec.rotStart + clock * 16f * spec.rotSpeed + sin(angle) * 14f
        val flip = 0.58f + 0.42f * abs(cos(angle * 0.85f + spec.swayPhase))
        val color = lerp(deep, light, spec.warm)
        withTransform({
            translate(left = x, top = y)
            rotate(degrees = rotation, pivot = Offset.Zero)
            scale(scaleX = radius, scaleY = radius * flip, pivot = Offset.Zero)
        }) {
            drawPath(path = petalTemplate, color = color.copy(alpha = alpha))
            // 花瓣上的水润高光
            drawCircle(
                color = Color.White.copy(alpha = (alpha * 0.46f).coerceIn(0f, 0.55f)),
                radius = 0.20f,
                center = Offset(-0.20f, -0.22f)
            )
        }
    }
}

private fun DrawScope.drawFloatingMotes(
    specs: List<MoteSpec>,
    palette: SkinPalette,
    dark: Boolean,
    clock: Float,
    phase: Float
) {
    val w = size.width
    val h = size.height
    val cycleSeconds = 30f
    specs.forEach { spec ->
        val t = frac(clock * spec.speed / cycleSeconds + spec.offset)
        val y = -h * 0.05f + t * (h * 1.10f)
        val x = spec.x * w + sin(phase * spec.drift + spec.phase) * w * 0.045f
        val edgeFade = smoothStep(0f, 0.05f, t) * (1f - smoothStep(0.90f, 1f, t))
        val twinkle = 0.35f + 0.65f * ((sin(phase * spec.twinkle + spec.phase * 2f) + 1f) * 0.5f)
        val alpha = spec.alpha * edgeFade * twinkle
        if (alpha <= 0.01f) return@forEach
        val radius = spec.size * w
        val color = if (spec.rose) palette.accent else Color.White
        val center = Offset(x, y)
        drawCircle(
            color = color.copy(alpha = (alpha * (if (dark) 0.20f else 0.30f)).coerceIn(0f, 0.5f)),
            radius = radius * 2.8f,
            center = center
        )
        if (spec.star) {
            drawSparkle(center, radius * 2.4f, color.copy(alpha = alpha.coerceIn(0f, 0.85f)))
        } else {
            drawCircle(
                color = color.copy(alpha = alpha.coerceIn(0f, 0.85f)),
                radius = radius,
                center = center
            )
        }
    }
}

/**
 * 底部最下层的二次元卡通小场景：柔和草坡、Q版猫猫/兔兔、云朵、星星、爱心与爪印。
 * 全部用矢量图元绘制、透明度较低，只作氛围底纹，不抢卡片与文字的可读性。
 */
private fun DrawScope.drawCuteBottomScene(
    palette: SkinPalette,
    dark: Boolean,
    phase: Float
) {
    val w = size.width
    val h = size.height
    val accent = palette.accent
    val lilac = lerp(accent, Color(0xFF8F7BFF), 0.55f)
    val sky = lerp(accent, Color(0xFF7FB8FF), 0.62f)
    val cream = lerp(accent, Color.White, 0.80f)
    val ink = lerp(accent, Color(0xFF5A3B52), 0.55f)
    val bodyAlpha = if (dark) 0.20f else 0.34f
    val detailAlpha = if (dark) 0.34f else 0.46f
    val hillAlpha = if (dark) 0.20f else 0.16f

    // 底部三层柔和草坡
    val hillY = h * 0.925f
    val hill1 = Path().apply {
        moveTo(0f, h)
        lineTo(0f, hillY + h * 0.02f)
        quadraticTo(w * 0.18f, hillY - h * 0.035f, w * 0.38f, hillY + h * 0.012f)
        quadraticTo(w * 0.58f, hillY + h * 0.05f, w * 0.78f, hillY - h * 0.012f)
        quadraticTo(w * 0.92f, hillY - h * 0.04f, w, hillY + h * 0.018f)
        lineTo(w, h)
        close()
    }
    drawPath(hill1, color = lerp(accent, Color.White, 0.45f).copy(alpha = hillAlpha))
    val hill2 = Path().apply {
        moveTo(0f, h)
        lineTo(0f, hillY + h * 0.045f)
        quadraticTo(w * 0.24f, hillY + h * 0.005f, w * 0.48f, hillY + h * 0.052f)
        quadraticTo(w * 0.72f, hillY + h * 0.095f, w, hillY + h * 0.032f)
        lineTo(w, h)
        close()
    }
    drawPath(hill2, color = lilac.copy(alpha = hillAlpha * 0.85f))

    // 漂浮节奏：左右错开轻微上下浮动
    val bob1 = sin(phase) * h * 0.0022f
    val bob2 = sin(phase + 1.6f) * h * 0.0022f

    // ── 左侧 Q 版猫猫 ──────────────────────────────────────────────
    val catX = w * 0.16f
    val catBaseY = h * 0.905f + bob1
    val catR = w * 0.082f
    drawCuteCat(
        centerX = catX,
        centerY = catBaseY,
        radius = catR,
        body = cream.copy(alpha = bodyAlpha),
        detail = ink.copy(alpha = detailAlpha),
        blush = accent.copy(alpha = detailAlpha * 0.75f),
        earInner = accent.copy(alpha = deltaAlpha(dark))
    )

    // ── 右侧 Q 版兔兔 ──────────────────────────────────────────────
    val bunnyX = w * 0.85f
    val bunnyBaseY = h * 0.895f + bob2
    val bunnyR = w * 0.074f
    drawCuteBunny(
        centerX = bunnyX,
        centerY = bunnyBaseY,
        radius = bunnyR,
        body = lerp(lilac, Color.White, 0.58f).copy(alpha = bodyAlpha),
        detail = ink.copy(alpha = detailAlpha),
        blush = accent.copy(alpha = detailAlpha * 0.72f),
        earInner = accent.copy(alpha = deltaAlpha(dark))
    )

    // ── 小云朵（带笑脸）────────────────────────────────────────────
    drawCuteCloud(
        centerX = w * 0.63f,
        centerY = h * 0.865f + bob2 * 1.4f,
        radius = w * 0.058f,
        body = Color.White.copy(alpha = if (dark) 0.10f else 0.42f),
        detail = sky.copy(alpha = detailAlpha * 0.85f)
    )
    drawCuteCloud(
        centerX = w * 0.08f,
        centerY = h * 0.815f + bob1 * 1.8f,
        radius = w * 0.040f,
        body = Color.White.copy(alpha = if (dark) 0.08f else 0.34f),
        detail = accent.copy(alpha = detailAlpha * 0.70f)
    )

    // ── 星星、爱心、爪印点缀 ────────────────────────────────────────
    val twinkle = 0.65f + 0.35f * sin(phase * 2f)
    drawSparkle(
        Offset(w * 0.32f, h * 0.855f + bob2),
        w * 0.018f,
        Color.White.copy(alpha = (if (dark) 0.34f else 0.78f) * twinkle)
    )
    drawSparkle(
        Offset(w * 0.74f, h * 0.835f - bob1),
        w * 0.014f,
        accent.copy(alpha = detailAlpha * twinkle)
    )
    drawSparkle(
        Offset(w * 0.52f, h * 0.905f + bob2 * 0.6f),
        w * 0.012f,
        Color.White.copy(alpha = (if (dark) 0.26f else 0.60f) * twinkle)
    )
    drawHeart(
        center = Offset(w * 0.445f, h * 0.86f + bob1),
        radius = w * 0.024f,
        color = accent.copy(alpha = (if (dark) 0.30f else 0.42f) * twinkle)
    )
    drawHeart(
        center = Offset(w * 0.945f, h * 0.80f + bob2),
        radius = w * 0.018f,
        color = accent.copy(alpha = (if (dark) 0.24f else 0.34f) * twinkle)
    )
    drawHeart(
        center = Offset(w * 0.045f, h * 0.755f + bob1),
        radius = w * 0.016f,
        color = Color.White.copy(alpha = if (dark) 0.20f else 0.56f)
    )
    drawPawPrint(
        center = Offset(w * 0.285f, h * 0.935f),
        radius = w * 0.026f,
        color = accent.copy(alpha = (if (dark) 0.20f else 0.28f))
    )
    drawPawPrint(
        center = Offset(w * 0.70f, h * 0.945f),
        radius = w * 0.022f,
        color = accent.copy(alpha = (if (dark) 0.16f else 0.22f))
    )
}

private fun deltaAlpha(dark: Boolean): Float = if (dark) 0.26f else 0.38f

// 背景卡通场景每帧重绘：路径模板只创建一次，配合 withTransform 平移/缩放，
// 避免每帧 new Path 造成大量分配与频繁 GC（界面空闲时也会持续卡顿的根因之一）。
private val catTailTemplate: Path by lazy {
    Path().apply {
        moveTo(-0.70f, 0.92f)
        quadraticTo(-1.38f, 0.72f, -1.16f, 0.08f)
    }
}
private val catLeftEarTemplate: Path by lazy {
    Path().apply {
        moveTo(-0.76f, -0.26f)
        quadraticTo(-0.92f, -1.22f, -0.30f, -0.70f)
        close()
    }
}
private val catRightEarTemplate: Path by lazy {
    Path().apply {
        moveTo(0.76f, -0.26f)
        quadraticTo(0.92f, -1.22f, 0.30f, -0.70f)
        close()
    }
}
private val catMouthTemplate: Path by lazy {
    Path().apply {
        moveTo(-0.16f, 0.28f)
        quadraticTo(0f, 0.42f, 0.16f, 0.28f)
    }
}
private val bunnyMouthTemplate: Path by lazy {
    Path().apply {
        moveTo(-0.15f, 0.30f)
        quadraticTo(0f, 0.46f, 0.15f, 0.30f)
    }
}
private val heartTemplate: Path by lazy {
    Path().apply {
        moveTo(0f, 0.85f)
        cubicTo(-1.45f, -0.10f, -0.80f, -1.18f, 0f, -0.38f)
        cubicTo(0.80f, -1.18f, 1.45f, -0.10f, 0f, 0.85f)
        close()
    }
}
private val sparkleTemplate: Path by lazy {
    Path().apply {
        moveTo(0f, -1f)
        quadraticTo(0f, 0f, 1f, 0f)
        quadraticTo(0f, 0f, 0f, 1f)
        quadraticTo(0f, 0f, -1f, 0f)
        quadraticTo(0f, 0f, 0f, -1f)
        close()
    }
}

private fun DrawScope.drawCuteCat(
    centerX: Float,
    centerY: Float,
    radius: Float,
    body: Color,
    detail: Color,
    blush: Color,
    earInner: Color
) {
    // 身体
    drawOval(
        color = body,
        topLeft = Offset(centerX - radius * 0.78f, centerY + radius * 0.18f),
        size = Size(radius * 1.56f, radius * 1.18f)
    )
    // 尾巴与耳朵（圆角三角）：使用缓存模板缩放绘制
    withTransform({
        translate(left = centerX, top = centerY)
        scale(scaleX = radius, scaleY = radius, pivot = Offset.Zero)
    }) {
        drawPath(
            path = catTailTemplate,
            color = body,
            style = Stroke(width = 0.26f, cap = StrokeCap.Round)
        )
        drawPath(catLeftEarTemplate, body)
        drawPath(catRightEarTemplate, body)
        drawPath(catLeftEarTemplate, earInner, style = Stroke(width = 0.06f))
        drawPath(catRightEarTemplate, earInner, style = Stroke(width = 0.06f))
    }
    // 头
    drawCircle(color = body, radius = radius, center = Offset(centerX, centerY))
    // 眼睛：弯弯笑眼
    val eyeR = radius * 0.17f
    drawArc(
        color = detail,
        startAngle = 200f,
        sweepAngle = 140f,
        useCenter = false,
        topLeft = Offset(centerX - radius * 0.46f - eyeR, centerY - radius * 0.14f - eyeR),
        size = Size(eyeR * 2f, eyeR * 2f),
        style = Stroke(width = radius * 0.10f, cap = StrokeCap.Round)
    )
    drawArc(
        color = detail,
        startAngle = 200f,
        sweepAngle = 140f,
        useCenter = false,
        topLeft = Offset(centerX + radius * 0.46f - eyeR, centerY - radius * 0.14f - eyeR),
        size = Size(eyeR * 2f, eyeR * 2f),
        style = Stroke(width = radius * 0.10f, cap = StrokeCap.Round)
    )
    // 腮红
    drawCircle(color = blush, radius = radius * 0.16f, center = Offset(centerX - radius * 0.62f, centerY + radius * 0.18f))
    drawCircle(color = blush, radius = radius * 0.16f, center = Offset(centerX + radius * 0.62f, centerY + radius * 0.18f))
    // 鼻子与嘴巴
    drawCircle(color = blush, radius = radius * 0.07f, center = Offset(centerX, centerY + radius * 0.14f))
    withTransform({
        translate(left = centerX, top = centerY)
        scale(scaleX = radius, scaleY = radius, pivot = Offset.Zero)
    }) {
        drawPath(catMouthTemplate, detail, style = Stroke(width = 0.07f, cap = StrokeCap.Round))
    }
    // 胡须
    val whisker = Stroke(width = radius * 0.055f, cap = StrokeCap.Round)
    drawLine(detail, Offset(centerX - radius * 0.78f, centerY + radius * 0.10f), Offset(centerX - radius * 1.14f, centerY + radius * 0.02f), whisker.width, StrokeCap.Round)
    drawLine(detail, Offset(centerX - radius * 0.78f, centerY + radius * 0.28f), Offset(centerX - radius * 1.12f, centerY + radius * 0.32f), whisker.width, StrokeCap.Round)
    drawLine(detail, Offset(centerX + radius * 0.78f, centerY + radius * 0.10f), Offset(centerX + radius * 1.14f, centerY + radius * 0.02f), whisker.width, StrokeCap.Round)
    drawLine(detail, Offset(centerX + radius * 0.78f, centerY + radius * 0.28f), Offset(centerX + radius * 1.12f, centerY + radius * 0.32f), whisker.width, StrokeCap.Round)
}

private fun DrawScope.drawCuteBunny(
    centerX: Float,
    centerY: Float,
    radius: Float,
    body: Color,
    detail: Color,
    blush: Color,
    earInner: Color
) {
    // 身体
    drawOval(
        color = body,
        topLeft = Offset(centerX - radius * 0.74f, centerY + radius * 0.22f),
        size = Size(radius * 1.48f, radius * 1.10f)
    )
    // 长耳朵
    drawOval(
        color = body,
        topLeft = Offset(centerX - radius * 0.58f, centerY - radius * 1.72f),
        size = Size(radius * 0.40f, radius * 1.16f)
    )
    drawOval(
        color = body,
        topLeft = Offset(centerX + radius * 0.18f, centerY - radius * 1.66f),
        size = Size(radius * 0.40f, radius * 1.12f)
    )
    drawOval(
        color = earInner,
        topLeft = Offset(centerX - radius * 0.48f, centerY - radius * 1.52f),
        size = Size(radius * 0.20f, radius * 0.78f)
    )
    drawOval(
        color = earInner,
        topLeft = Offset(centerX + radius * 0.28f, centerY - radius * 1.46f),
        size = Size(radius * 0.20f, radius * 0.74f)
    )
    // 头
    drawCircle(color = body, radius = radius, center = Offset(centerX, centerY))
    // 眼睛：亮晶晶圆眼
    drawCircle(color = detail, radius = radius * 0.13f, center = Offset(centerX - radius * 0.38f, centerY - radius * 0.06f))
    drawCircle(color = detail, radius = radius * 0.13f, center = Offset(centerX + radius * 0.38f, centerY - radius * 0.06f))
    drawCircle(color = Color.White.copy(alpha = 0.80f), radius = radius * 0.045f, center = Offset(centerX - radius * 0.34f, centerY - radius * 0.10f))
    drawCircle(color = Color.White.copy(alpha = 0.80f), radius = radius * 0.045f, center = Offset(centerX + radius * 0.42f, centerY - radius * 0.10f))
    // 腮红
    drawCircle(color = blush, radius = radius * 0.15f, center = Offset(centerX - radius * 0.60f, centerY + radius * 0.20f))
    drawCircle(color = blush, radius = radius * 0.15f, center = Offset(centerX + radius * 0.60f, centerY + radius * 0.20f))
    // 嘴巴
    drawCircle(color = blush, radius = radius * 0.065f, center = Offset(centerX, centerY + radius * 0.16f))
    withTransform({
        translate(left = centerX, top = centerY)
        scale(scaleX = radius, scaleY = radius, pivot = Offset.Zero)
    }) {
        drawPath(bunnyMouthTemplate, detail, style = Stroke(width = 0.065f, cap = StrokeCap.Round))
    }
}

private fun DrawScope.drawCuteCloud(
    centerX: Float,
    centerY: Float,
    radius: Float,
    body: Color,
    detail: Color
) {
    drawCircle(body, radius * 0.62f, Offset(centerX - radius * 0.78f, centerY + radius * 0.14f))
    drawCircle(body, radius * 0.82f, Offset(centerX, centerY - radius * 0.12f))
    drawCircle(body, radius * 0.58f, Offset(centerX + radius * 0.86f, centerY + radius * 0.18f))
    drawRoundRect(
        color = body,
        topLeft = Offset(centerX - radius * 1.16f, centerY + radius * 0.12f),
        size = Size(radius * 2.32f, radius * 0.54f),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius * 0.27f, radius * 0.27f)
    )
    // 微笑
    drawArc(
        color = detail,
        startAngle = 20f,
        sweepAngle = 140f,
        useCenter = false,
        topLeft = Offset(centerX - radius * 0.30f, centerY - radius * 0.10f),
        size = Size(radius * 0.60f, radius * 0.44f),
        style = Stroke(width = radius * 0.09f, cap = StrokeCap.Round)
    )
    drawCircle(detail, radius * 0.09f, Offset(centerX - radius * 0.44f, centerY - radius * 0.02f))
    drawCircle(detail, radius * 0.09f, Offset(centerX + radius * 0.44f, centerY - radius * 0.02f))
}

private fun DrawScope.drawHeart(center: Offset, radius: Float, color: Color) {
    withTransform({
        translate(left = center.x, top = center.y)
        scale(scaleX = radius, scaleY = radius, pivot = Offset.Zero)
    }) {
        drawPath(heartTemplate, color)
    }
}

private fun DrawScope.drawPawPrint(center: Offset, radius: Float, color: Color) {
    drawOval(
        color = color,
        topLeft = Offset(center.x - radius * 0.54f, center.y - radius * 0.10f),
        size = Size(radius * 1.08f, radius * 0.90f)
    )
    drawCircle(color, radius * 0.26f, Offset(center.x - radius * 0.66f, center.y - radius * 0.48f))
    drawCircle(color, radius * 0.28f, Offset(center.x - radius * 0.22f, center.y - radius * 0.76f))
    drawCircle(color, radius * 0.28f, Offset(center.x + radius * 0.24f, center.y - radius * 0.76f))
    drawCircle(color, radius * 0.26f, Offset(center.x + radius * 0.68f, center.y - radius * 0.48f))
}

@Composable
fun SakuraBloom(modifier: Modifier = Modifier, color: Color) {
    // 转动图案：外圈花瓣/光点顺时针旋转，内圈反向旋转，中心花芯呼吸闪烁。
    // 原实现 60fps 动画 + 每帧重建 Path/径向渐变 Shader，造成持续 GC；现改为约 16fps，
    // 并把几何路径与渐变 Brush 缓存到 drawWithCache，帧间只读取旋转/呼吸角度。
    var spin by remember { mutableFloatStateOf(0f) }
    var counterSpin by remember { mutableFloatStateOf(360f) }
    var pulse by remember { mutableFloatStateOf(0.84f) }
    LaunchedEffect(Unit) {
        val startNanos = System.nanoTime()
        while (true) {
            val t = (System.nanoTime() - startNanos) / 1_000_000_000f
            spin = (t * 360f / 16f) % 360f
            counterSpin = 360f - ((t * 360f / 24f) % 360f)
            val phase = ((t * 1000f / 1700f) % 2f)
            val tri = if (phase <= 1f) phase else 2f - phase
            pulse = 0.84f + 0.16f * tri
            delay(62L)
        }
    }
    Spacer(
        modifier = modifier.drawWithCache {
            val center = Offset(size.width / 2f, size.height / 2f)
            val unit = size.minDimension
            val starR = unit * 0.395f
            fun triangle(startDeg: Float): Path {
                val path = Path()
                for (i in 0..2) {
                    val a = Math.toRadians((startDeg + i * 120f).toDouble())
                    val px = center.x + cos(a).toFloat() * starR
                    val py = center.y + sin(a).toFloat() * starR
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                path.close()
                return path
            }
            val triUp = triangle(-90f)
            val triDown = triangle(-30f)
            val starBrush = Brush.radialGradient(
                colorStops = arrayOf(
                    0f to Color.White.copy(alpha = 0.92f),
                    0.40f to Color(0xFFFFE9B8).copy(alpha = 0.86f),
                    0.76f to lerp(color, Color.White, 0.26f).copy(alpha = 0.74f),
                    1f to color.copy(alpha = 0.54f)
                ),
                center = center,
                radius = unit * 0.46f
            )
            val petalTopLeft = Offset(center.x - unit * 0.100f, center.y - unit * 0.335f)
            val petalSize = Size(unit * 0.200f, unit * 0.310f)
            val petalBrush = Brush.radialGradient(
                colorStops = arrayOf(
                    0f to Color.White.copy(alpha = 0.96f),
                    0.26f to lerp(color, Color.White, 0.36f).copy(alpha = 0.96f),
                    0.66f to color.copy(alpha = 0.92f),
                    1f to lerp(color, Color.Black, 0.10f).copy(alpha = 0.86f)
                ),
                center = Offset(center.x, center.y - unit * 0.23f),
                radius = unit * 0.24f
            )
            onDrawBehind {
                // 外圈轨道弧线
                drawArc(
                    color = color.copy(alpha = 0.30f),
                    startAngle = spin,
                    sweepAngle = 250f,
                    useCenter = false,
                    topLeft = Offset(center.x - unit * 0.47f, center.y - unit * 0.47f),
                    size = Size(unit * 0.94f, unit * 0.94f),
                    style = Stroke(width = unit * 0.035f, cap = StrokeCap.Round)
                )
                drawArc(
                    color = Color.White.copy(alpha = 0.55f),
                    startAngle = -spin * 0.6f + 140f,
                    sweepAngle = 110f,
                    useCenter = false,
                    topLeft = Offset(center.x - unit * 0.41f, center.y - unit * 0.41f),
                    size = Size(unit * 0.82f, unit * 0.82f),
                    style = Stroke(width = unit * 0.022f, cap = StrokeCap.Round)
                )
                // 外圈六芒星（厚度投影 + 径向渐变 + 亮边 + 尖端星芒）
                withTransform({ rotate(spin, pivot = center) }) {
                    drawCircle(
                        color = color.copy(alpha = 0.18f * pulse),
                        radius = unit * 0.43f,
                        center = center
                    )
                    withTransform({ translate(left = unit * 0.012f, top = unit * 0.020f) }) {
                        drawPath(triUp, color = color.copy(alpha = 0.24f))
                        drawPath(triDown, color = color.copy(alpha = 0.24f))
                    }
                    drawPath(triUp, brush = starBrush)
                    drawPath(triDown, brush = starBrush)
                    drawPath(triUp, color = Color.White.copy(alpha = 0.86f), style = Stroke(width = unit * 0.022f))
                    drawPath(triDown, color = Color.White.copy(alpha = 0.86f), style = Stroke(width = unit * 0.022f))
                    repeat(6) { i ->
                        val a = Math.toRadians((-90f + i * 60f).toDouble())
                        val tip = Offset(
                            center.x + cos(a).toFloat() * starR,
                            center.y + sin(a).toFloat() * starR
                        )
                        drawCircle(
                            color = color.copy(alpha = 0.28f * pulse),
                            radius = unit * 0.045f * pulse,
                            center = tip
                        )
                        drawSparkle(tip, unit * 0.038f * pulse, Color.White.copy(alpha = 0.88f))
                    }
                }
                // 内圈五片立体花瓣，逆时针旋转
                withTransform({ rotate(counterSpin, pivot = center) }) {
                    repeat(5) { index ->
                        withTransform({ rotate(index * 72f, pivot = center) }) {
                            drawOval(
                                color = color.copy(alpha = 0.30f),
                                topLeft = Offset(petalTopLeft.x, petalTopLeft.y + unit * 0.022f),
                                size = petalSize
                            )
                            drawOval(brush = petalBrush, topLeft = petalTopLeft, size = petalSize)
                            drawOval(
                                color = Color.White.copy(alpha = 0.70f),
                                topLeft = Offset(center.x - unit * 0.048f, center.y - unit * 0.305f),
                                size = Size(unit * 0.096f, unit * 0.135f)
                            )
                            drawOval(
                                color = Color.White.copy(alpha = 0.78f),
                                topLeft = petalTopLeft,
                                size = petalSize,
                                style = Stroke(width = unit * 0.016f)
                            )
                        }
                    }
                }
                // 中心花蕊
                drawCircle(color = color.copy(alpha = 0.18f * pulse), radius = unit * 0.130f * pulse, center = center)
                drawCircle(color = Color(0xFFFFE4A8).copy(alpha = 0.96f), radius = unit * 0.066f * pulse, center = center)
                drawCircle(color = Color.White.copy(alpha = 0.82f), radius = unit * 0.028f * pulse, center = center)
                // 绕轨旋转的三颗小星点
                repeat(3) { index ->
                    val angle = Math.toRadians((spin * 1.4f + index * 120f).toDouble())
                    val orbit = unit * (if (index % 2 == 0) 0.455f else 0.49f)
                    val offset = Offset(
                        center.x + cos(angle).toFloat() * orbit,
                        center.y + sin(angle).toFloat() * orbit
                    )
                    drawSparkle(offset, unit * (0.026f + index * 0.007f), Color.White.copy(alpha = 0.78f))
                }
            }
        }
    )
}

internal fun DrawScope.drawSparkle(center: Offset, radius: Float, color: Color) {
    withTransform({
        translate(left = center.x, top = center.y)
        scale(scaleX = radius, scaleY = radius, pivot = Offset.Zero)
    }) {
        drawPath(sparkleTemplate, color)
    }
}
