package io.github.lovesky.sesame.ui.miuix

import android.os.Bundle
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lovesky.sesame.data.AppConfig
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SliderPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

class MiuixSkinActivity : MiuixBaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setAppContent { SkinSettingsScreen(this) }
    }

    override fun onPause() {
        AppConfig.save()
        super.onPause()
    }
}

@Composable
fun SkinSettingsScreen(activity: MiuixSkinActivity) {
    val config = AppConfig.INSTANCE
    SkinThemeState.revision
    var selectedPreset by remember { mutableStateOf(AppSkinTheme.presetById(config.skinPreset).id) }
    var selectedAccent by remember { mutableIntStateOf((config.skinAccent ?: 0).coerceIn(0, AppSkinTheme.accentColors.lastIndex)) }
    var opacity by remember { mutableFloatStateOf((config.skinSurfaceOpacity ?: AppSkinTheme.DEFAULT_OPACITY).toFloat()) }
    var cornerRadius by remember { mutableFloatStateOf((config.skinCornerRadius ?: AppSkinTheme.DEFAULT_CORNER_RADIUS).toFloat()) }
    var decorations by remember { mutableStateOf(config.skinDecorations != false) }
    var selectedFont by remember { mutableStateOf(config.skinFont) }
    val dark = AppSkinTheme.isDark()
    val palette = AppSkinTheme.palette(dark)

    fun saveSelection() {
        AppConfig.save()
        SkinThemeState.notifyChanged()
    }

    Scaffold(
        topBar = {
            LogTopBar(
                title = "皮肤设置",
                onBack = { activity.finish() }
            )
        },
        containerColor = MiuixTheme.colorScheme.background
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Text(
                text = "让每一天，都有喜欢的颜色",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = MiuixTheme.colorScheme.onBackground,
                modifier = Modifier.padding(start = 4.dp, top = 12.dp)
            )
            Text(
                text = "调整后会立即应用到全部页面，并自动保存。",
                fontSize = 13.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 18.dp)
            )

            val previewShape = AppSkinTheme.cardShape()
            val labelShape = remember { RoundedCornerShape(20.dp) }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(156.dp)
                    .shadow(
                        elevation = 16.dp,
                        shape = previewShape,
                        clip = false,
                        ambientColor = palette.accent.copy(alpha = 0.20f),
                        spotColor = palette.accent.copy(alpha = 0.16f)
                    )
                    .clip(previewShape)
                    .background(Brush.linearGradient(palette.background), previewShape)
                    .border(
                        1.1.dp,
                        Brush.linearGradient(
                            listOf(
                                Color.White.copy(alpha = if (dark) 0.32f else 0.90f),
                                palette.accent.copy(alpha = 0.22f),
                                Color.White.copy(alpha = if (dark) 0.12f else 0.42f)
                            )
                        ),
                        previewShape
                    )
            ) {
                SakuraBloom(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(18.dp)
                        .size(76.dp),
                    color = palette.accent
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(16.dp)
                        .shadow(
                            elevation = 8.dp,
                            shape = labelShape,
                            clip = false,
                            ambientColor = palette.accent.copy(alpha = 0.24f),
                            spotColor = palette.accent.copy(alpha = 0.18f)
                        )
                        .clip(labelShape)
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.White.copy(alpha = if (dark) 0.20f else 0.62f),
                                    palette.glassStrong
                                )
                            ),
                            labelShape
                        )
                        .border(
                            1.dp,
                            Brush.linearGradient(
                                listOf(
                                    Color.White.copy(alpha = if (dark) 0.34f else 0.92f),
                                    palette.accent.copy(alpha = 0.32f),
                                    Color.White.copy(alpha = if (dark) 0.12f else 0.40f)
                                )
                            ),
                            labelShape
                        )
                        .padding(horizontal = 18.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = "Sakura UI",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.accent
                    )
                    Text(
                        text = AppSkinTheme.presetById(selectedPreset).title + " · " + AppSkinTheme.accentNames[selectedAccent],
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                }
            }

            SmallTitle(text = "预设皮肤", modifier = Modifier.padding(top = 16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AppSkinTheme.presets.forEach { preset ->
                    val selected = selectedPreset == preset.id
                    val presetShape = remember { RoundedCornerShape(20.dp) }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .shadow(
                                elevation = if (selected) 8.dp else 3.dp,
                                shape = presetShape,
                                clip = false,
                                ambientColor = palette.accent.copy(alpha = 0.22f),
                                spotColor = palette.accent.copy(alpha = 0.16f)
                            )
                            .clip(presetShape)
                            .background(Brush.verticalGradient(preset.lightBackground), presetShape)
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) palette.accent else palette.border,
                                shape = presetShape
                            )
                            .clickable {
                                selectedPreset = preset.id
                                selectedAccent = preset.defaultAccent
                                config.skinPreset = preset.id
                                config.skinAccent = preset.defaultAccent
                                saveSelection()
                            }
                            .padding(horizontal = 10.dp, vertical = 14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .background(AppSkinTheme.accentColors[preset.defaultAccent], CircleShape)
                            )
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = "已选择",
                                    tint = AppSkinTheme.accentColors[preset.defaultAccent],
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = preset.title,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF493342),
                            maxLines = 1
                        )
                        Text(
                            text = preset.subtitle,
                            fontSize = 10.sp,
                            color = Color(0xFF8C7282),
                            maxLines = 1
                        )
                    }
                }
            }

            SmallTitle(text = "主题色", modifier = Modifier.padding(top = 18.dp))
            CardColumn {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AppSkinTheme.accentColors.forEachIndexed { index, color ->
                        val selected = selectedAccent == index
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(color.copy(alpha = if (selected) 1f else 0.68f))
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color = if (selected) MiuixTheme.colorScheme.onBackground else palette.border,
                                    shape = CircleShape
                                )
                                .clickable {
                                    selectedAccent = index
                                    config.skinAccent = index
                                    saveSelection()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = AppSkinTheme.accentNames[index],
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }

            SmallTitle(text = "字体", modifier = Modifier.padding(top = 18.dp))
            CardColumn {
                AppFonts.options.forEach { option ->
                    val selected = selectedFont == option.id
                    val previewFamily = option.family ?: FontFamily.Default
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selectedFont = option.id
                                config.skinFont = option.id
                                saveSelection()
                            }
                            .padding(horizontal = 18.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    palette.accent.copy(alpha = if (selected) 0.20f else 0.08f)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            BasicText(
                                text = "字",
                                style = TextStyle(
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = previewFamily,
                                    color = if (selected) palette.accent else MiuixTheme.colorScheme.onBackground
                                )
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            BasicText(
                                text = option.title,
                                style = TextStyle(
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    fontFamily = previewFamily,
                                    color = MiuixTheme.colorScheme.onBackground
                                )
                            )
                            Text(
                                text = option.subtitle,
                                fontSize = 11.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                        if (selected) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = "已选择",
                                tint = palette.accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            SmallTitle(text = "玻璃与形状", modifier = Modifier.padding(top = 18.dp))
            CardColumn {
                SliderPreference(
                    title = "玻璃不透明度",
                    value = opacity,
                    valueRange = 0f..100f,
                    valueText = "${opacity.roundToInt()}%",
                    onValueChange = {
                        opacity = it
                        config.skinSurfaceOpacity = it.roundToInt()
                        SkinThemeState.notifyChanged()
                    },
                    onValueChangeFinished = { AppConfig.save() }
                )
                SliderPreference(
                    title = "卡片圆角",
                    value = cornerRadius,
                    valueRange = 0f..50f,
                    valueText = "${cornerRadius.roundToInt()} dp",
                    onValueChange = {
                        cornerRadius = it
                        config.skinCornerRadius = it.roundToInt()
                        SkinThemeState.notifyChanged()
                    },
                    onValueChangeFinished = { AppConfig.save() }
                )
            }

            SmallTitle(text = "背景装饰", modifier = Modifier.padding(top = 18.dp))
            CardColumn {
                BooleanSwitch(
                    title = "樱花与星光",
                    checked = decorations,
                    summary = "在全部页面显示柔和的樱花花瓣与星点"
                ) {
                    decorations = it
                    config.skinDecorations = it
                    saveSelection()
                }
            }

            CardColumn(modifier = Modifier.padding(top = 18.dp)) {
                ArrowPreference(
                    title = "恢复默认皮肤",
                    summary = "樱粉梦境、樱花粉、原始字体、${AppSkinTheme.DEFAULT_OPACITY}% 不透明度、${AppSkinTheme.DEFAULT_CORNER_RADIUS} dp 圆角",
                    onClick = {
                        selectedPreset = AppSkinTheme.DEFAULT_PRESET
                        selectedAccent = 0
                        opacity = AppSkinTheme.DEFAULT_OPACITY.toFloat()
                        cornerRadius = AppSkinTheme.DEFAULT_CORNER_RADIUS.toFloat()
                        decorations = true
                        selectedFont = "default"
                        config.skinPreset = AppSkinTheme.DEFAULT_PRESET
                        config.skinAccent = 0
                        config.skinSurfaceOpacity = AppSkinTheme.DEFAULT_OPACITY
                        config.skinCornerRadius = AppSkinTheme.DEFAULT_CORNER_RADIUS
                        config.skinDecorations = true
                        config.skinFont = "default"
                        saveSelection()
                    }
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
