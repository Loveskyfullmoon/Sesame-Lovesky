package io.github.lovesky.sesame.ui.miuix

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 所有 Compose 弹窗共用的透明玻璃表面，跟随皮肤圆角、透明度和主题色。 */
@Composable
fun Modifier.glassDialogSurface(): Modifier {
    val shape = RoundedCornerShape(AppSkinTheme.cornerRadius())
    return this
        .shadow(
            elevation = 24.dp,
            shape = shape,
            clip = false,
            ambientColor = MiuixTheme.colorScheme.primary.copy(alpha = 0.16f),
            spotColor = MiuixTheme.colorScheme.primary.copy(alpha = 0.20f)
        )
        .clip(shape)
        .background(
            Brush.verticalGradient(
                listOf(
                    MiuixTheme.colorScheme.surfaceContainerHigh,
                    MiuixTheme.colorScheme.surfaceContainer
                )
            )
        )
        .border(1.dp, MiuixTheme.colorScheme.outline, shape)
}

@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Box(
            Modifier
                .fillMaxWidth()
                .glassDialogSurface()
                .padding(20.dp)
        ) {
            Column {
                Text(
                    text = title,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = MiuixTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = text,
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(18.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(text = "取消", onClick = onDismiss)
                    Spacer(Modifier.width(8.dp))
                    TextButton(text = "确定", onClick = onConfirm)
                }
            }
        }
    }
}
