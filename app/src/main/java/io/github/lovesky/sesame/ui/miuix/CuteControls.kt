package io.github.lovesky.sesame.ui.miuix

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 立体卡通开关：糖果渐变凹槽 + 水润高光 + 3D 球体滑块（带投影、高光与滚动动画）。
 * 整个控件自己处理 toggleable 语义，可直接放进任意行布局。
 */
@Composable
fun CuteSwitch3D(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    // false 时只负责绘制：由外层整行 toggleable 统一处理点击，避免内外两层同时切换导致「点了没反应」
    interactive: Boolean = true
) {
    val accent = MiuixTheme.colorScheme.primary
    val dark = AppSkinTheme.isDark()
    val thumbPos by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.52f, stiffness = 520f),
        label = "cute-switch-thumb"
    )
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 650f),
        label = "cute-switch-scale"
    )
    val toggleModifier = if (interactive) {
        Modifier.toggleable(
            value = checked,
            enabled = enabled,
            interactionSource = interaction,
            indication = null,
            role = Role.Switch,
            onValueChange = onCheckedChange
        )
    } else {
        Modifier
    }
    Box(
        modifier = modifier
            .size(width = 64.dp, height = 36.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
                alpha = if (enabled) 1f else 0.55f
            }
            .then(toggleModifier)
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val r = h / 2f
            // 轨道满幅铺满 64x36dp 并直接嵌入卡片：去掉外投影、白杠描边与四周留白
            val offTop = if (dark) Color(0xFF716270) else Color(0xFFF2E8F0)
            val offBottom = if (dark) Color(0xFF483A48) else Color(0xFFD9CCD6)
            val onTop = lerp(accent, Color.White, 0.34f)
            val onBottom = lerp(accent, Color.Black, 0.18f)
            val topColor = lerp(offTop, onTop, thumbPos)
            val bottomColor = lerp(offBottom, onBottom, thumbPos)
            drawRoundRect(
                brush = Brush.verticalGradient(listOf(topColor, bottomColor)),
                topLeft = androidx.compose.ui.geometry.Offset(0f, 0f),
                size = androidx.compose.ui.geometry.Size(w, h),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r)
            )
            // 仅保留极柔和的顶部内阴影，形成凹槽深度；不再画任何白色横杠
            drawRoundRect(
                brush = Brush.verticalGradient(
                    listOf(
                        Color.Black.copy(alpha = if (dark) 0.22f else 0.10f),
                        Color.Transparent
                    ),
                    startY = 0f,
                    endY = h * 0.52f
                ),
                topLeft = androidx.compose.ui.geometry.Offset(0f, 0f),
                size = androidx.compose.ui.geometry.Size(w, h),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r)
            )
            // 开启时轨道内柔和聚光（无硬边，仅围绕滑块的一团糖果光晕）
            if (thumbPos > 0.05f) {
                val glowCx = w * (0.236f + 0.528f * thumbPos)
                val glowR = h * 0.42f
                drawOval(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            lerp(accent, Color.White, 0.30f).copy(alpha = 0.34f * thumbPos),
                            Color.Transparent
                        ),
                        center = androidx.compose.ui.geometry.Offset(glowCx, h * 0.50f),
                        radius = glowR
                    ),
                    topLeft = androidx.compose.ui.geometry.Offset(glowCx - glowR, h * 0.16f),
                    size = androidx.compose.ui.geometry.Size(glowR * 2f, h * 0.68f)
                )
            }
            // 开启时的两颗小星点（低透明度，不抢滑块）
            if (thumbPos > 0.08f) {
                val alpha = (thumbPos * 0.55f).coerceIn(0f, 0.55f)
                drawSparkle(
                    center = androidx.compose.ui.geometry.Offset(w * 0.77f, h * 0.30f),
                    radius = w * 0.040f,
                    color = Color.White.copy(alpha = alpha)
                )
                drawSparkle(
                    center = androidx.compose.ui.geometry.Offset(w * 0.62f, h * 0.62f),
                    radius = w * 0.024f,
                    color = Color.White.copy(alpha = alpha * 0.7f)
                )
            }
            // 3D 球体滑块（去掉底部椭圆阴影，改用球体自身明暗与柔和彩边表现立体感）
            val thumbR = h * 0.37f
            val cx = w * (0.236f + 0.528f * thumbPos)
            val cy = h * 0.50f
            // 关闭时球体偏奶油白+淡藕荷边，开启时过渡为饱满糖果粉
            val ballMid = lerp(lerp(Color.White, offTop, 0.42f), onTop, thumbPos)
            val ballEdge = lerp(lerp(Color.White, offBottom, 0.62f), accent, thumbPos)
            val ballRim = lerp(
                lerp(Color(0xFFB9A6B6), Color(0xFF8E7B8C), 0.5f),
                lerp(accent, Color.Black, 0.22f),
                thumbPos
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0f to Color.White,
                        0.40f to lerp(Color.White, ballMid, 0.42f),
                        0.80f to lerp(Color.White, ballEdge, 0.62f),
                        1f to lerp(Color.White, ballEdge, 0.86f)
                    ),
                    center = androidx.compose.ui.geometry.Offset(cx - thumbR * 0.34f, cy - thumbR * 0.40f),
                    radius = thumbR * 1.64f
                ),
                radius = thumbR,
                center = androidx.compose.ui.geometry.Offset(cx, cy)
            )
            // 球体底部反光：开启时带一点糖果暖光，关闭时几乎不可见
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        lerp(Color.White, accent, 0.70f).copy(alpha = 0.08f + 0.18f * thumbPos),
                        Color.Transparent
                    ),
                    center = androidx.compose.ui.geometry.Offset(cx + thumbR * 0.25f, cy + thumbR * 0.46f),
                    radius = thumbR * 0.72f
                ),
                radius = thumbR * 0.72f,
                center = androidx.compose.ui.geometry.Offset(cx + thumbR * 0.25f, cy + thumbR * 0.46f)
            )
            // 顶部水润大高光 + 左下小高光
            drawCircle(
                color = Color.White.copy(alpha = if (dark) 0.90f else 0.98f),
                radius = thumbR * 0.26f,
                center = androidx.compose.ui.geometry.Offset(cx - thumbR * 0.32f, cy - thumbR * 0.38f)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.62f),
                radius = thumbR * 0.115f,
                center = androidx.compose.ui.geometry.Offset(cx - thumbR * 0.55f, cy + thumbR * 0.14f)
            )
            // 球体彩边：用与球体同色系的深色细边勾勒，替代突兀白圈
            drawCircle(
                color = ballRim.copy(alpha = if (dark) 0.34f else 0.26f),
                radius = thumbR - 0.3.dp.toPx(),
                center = androidx.compose.ui.geometry.Offset(cx, cy),
                style = Stroke(width = 0.8.dp.toPx())
            )
        }
    }
}

/**
 * 设置行：标题 + 可选说明 + 右侧立体开关。
 * - titleClick 为空时整行可点切换（与系统 SwitchPreference 行为一致）；
 * - titleClick 非空时点标题触发 titleClick，点右侧开关才切换（日志页行内开关用）。
 */
@Composable
fun CuteSwitchRow(
    title: String,
    summary: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    titleClick: (() -> Unit)? = null,
    horizontalPadding: Dp = 16.dp,
    verticalPadding: Dp = 13.dp
) {
    val titleColor = MiuixTheme.colorScheme.onSurface
    val summaryColor = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val rowToggle = if (titleClick == null) {
        val interaction = remember { MutableInteractionSource() }
        Modifier.toggleable(
            value = checked,
            interactionSource = interaction,
            indication = null,
            role = Role.Switch,
            onValueChange = onCheckedChange
        )
    } else {
        Modifier
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(rowToggle)
            .padding(horizontal = horizontalPadding, vertical = verticalPadding),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .then(
                    if (titleClick != null) {
                        Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = titleClick
                        )
                    } else {
                        Modifier
                    }
                )
        ) {
            Text(
                text = title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = titleColor
            )
            if (!summary.isNullOrBlank()) {
                Text(
                    text = summary,
                    fontSize = 13.sp,
                    color = summaryColor,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        // 普通模式下整行 toggleable 负责切换，开关只绘制；titleClick 模式下由开关自己处理点击
        CuteSwitch3D(
            checked = checked,
            onCheckedChange = onCheckedChange,
            interactive = titleClick != null
        )
    }
}

/**
 * 立体卡通小按钮：糖果渐变底 + 顶部水润高光 + 底部厚边 + 柔和投影，按压缩放。
 * 用于顶部栏的导入/导出/删除/执行/强制执行/链接等操作按钮。
 */
@Composable
fun CuteActionButton(
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    colors: List<Color>,
    buttonSize: Dp = 34.dp,
    cornerRadius: Dp = 12.dp,
    content: @Composable () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.86f else 1f,
        animationSpec = spring(dampingRatio = 0.48f, stiffness = 680f),
        label = "action-press"
    )
    val shape = RoundedCornerShape(cornerRadius)
    val dark = AppSkinTheme.isDark()
    Box(
        modifier = modifier
            .size(buttonSize)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = 5.dp,
                shape = shape,
                clip = false,
                ambientColor = colors.first().copy(alpha = if (dark) 0.36f else 0.30f),
                spotColor = colors.last().copy(alpha = if (dark) 0.30f else 0.24f)
            )
            .clip(shape)
            .background(Brush.verticalGradient(colors), shape)
            .border(
                width = 1.1.dp,
                brush = Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.90f),
                        Color.White.copy(alpha = 0.50f),
                        colors.last().copy(alpha = 0.35f)
                    )
                ),
                shape = shape
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center
    ) {
        // 顶部高光、底部厚边与小星点，营造糖果立体感
        Canvas(Modifier.matchParentSize()) {
            drawOval(
                color = Color.White.copy(alpha = 0.34f),
                topLeft = androidx.compose.ui.geometry.Offset(size.width * 0.12f, size.height * 0.07f),
                size = androidx.compose.ui.geometry.Size(size.width * 0.76f, size.height * 0.34f)
            )
            drawRoundRect(
                color = Color.Black.copy(alpha = 0.13f),
                topLeft = androidx.compose.ui.geometry.Offset(0f, size.height * 0.84f),
                size = androidx.compose.ui.geometry.Size(size.width, size.height * 0.22f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.width * 0.40f, size.width * 0.40f)
            )
            drawSparkle(
                center = androidx.compose.ui.geometry.Offset(size.width * 0.77f, size.height * 0.24f),
                radius = size.width * 0.09f,
                color = Color.White.copy(alpha = 0.78f)
            )
        }
        content()
    }
}

/**
 * 立体胶囊按钮（如模块开关左侧的「进入」）：渐变糖果色 + 高光 + 厚底边 + 投影。
 */
@Composable
fun CuteGlossyPill(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    gradient: List<Color>,
    contentColor: Color = Color.White,
    shape: Shape = RoundedCornerShape(percent = 50),
    elevation: Dp = 5.dp,
    content: @Composable RowScope.() -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = spring(dampingRatio = 0.50f, stiffness = 660f),
        label = "pill-press"
    )
    val dark = AppSkinTheme.isDark()
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = elevation,
                shape = shape,
                clip = false,
                ambientColor = gradient.first().copy(alpha = if (dark) 0.42f else 0.32f),
                spotColor = gradient.last().copy(alpha = if (dark) 0.36f else 0.26f)
            )
            .clip(shape)
            .background(Brush.verticalGradient(gradient), shape)
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.92f),
                        Color.White.copy(alpha = 0.30f)
                    )
                ),
                shape = shape
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.matchParentSize()) {
            drawOval(
                color = Color.White.copy(alpha = 0.36f),
                topLeft = androidx.compose.ui.geometry.Offset(size.width * 0.12f, size.height * 0.08f),
                size = androidx.compose.ui.geometry.Size(size.width * 0.76f, size.height * 0.32f)
            )
            drawRoundRect(
                color = Color.Black.copy(alpha = 0.14f),
                topLeft = androidx.compose.ui.geometry.Offset(0f, size.height * 0.80f),
                size = androidx.compose.ui.geometry.Size(size.width, size.height * 0.24f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height * 0.5f, size.height * 0.5f)
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }
}

/** 顶部栏「链接」按钮用的链环小图标（Canvas 自绘，避免依赖扩展图标库） */
@Composable
fun LinkGlyph(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(18.dp)) {
        val sw = size.minDimension * 0.15f
        val stroke = Stroke(width = sw, cap = StrokeCap.Round)
        val w = size.width
        val h = size.height
        // 左上链环
        drawRoundRect(
            color = color,
            topLeft = androidx.compose.ui.geometry.Offset(w * 0.10f, h * 0.26f),
            size = androidx.compose.ui.geometry.Size(w * 0.46f, h * 0.34f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(h * 0.17f, h * 0.17f),
            style = stroke
        )
        // 右下链环
        drawRoundRect(
            color = color,
            topLeft = androidx.compose.ui.geometry.Offset(w * 0.44f, h * 0.40f),
            size = androidx.compose.ui.geometry.Size(w * 0.46f, h * 0.34f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(h * 0.17f, h * 0.17f),
            style = stroke
        )
    }
}
