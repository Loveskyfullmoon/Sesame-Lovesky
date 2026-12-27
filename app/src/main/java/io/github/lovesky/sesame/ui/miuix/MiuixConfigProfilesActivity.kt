package io.github.lovesky.sesame.ui.miuix

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lovesky.sesame.data.ConfigPreload
import io.github.lovesky.sesame.data.ConfigV2
import io.github.lovesky.sesame.util.FileUtil
import io.github.lovesky.sesame.util.StringUtil
import io.github.lovesky.sesame.util.ToastUtil
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 当前配置页正在编辑的账号 userId（用于配置文件备份/恢复定位账号目录）。 */
object MiuixSettingsSession {
    @JvmField
    var userId: String? = null
}

/**
 * 配置文件选择页：默认 5 个配置文件。
 * 配置1/2：按天备份滚动覆盖；配置3/4/5：每次修改后自动备份覆盖。点击即可恢复对应配置内容。
 */
class MiuixConfigProfilesActivity : MiuixBaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val intentUserId = intent.getStringExtra("userId")
        val userId: String? = intentUserId ?: MiuixSettingsSession.userId
        setAppContent { ConfigProfilesScreen(this, userId) }
    }
}

@Composable
fun ConfigProfilesScreen(activity: MiuixConfigProfilesActivity, userId: String?) {
    var refreshTick by remember { mutableIntStateOf(0) }
    var pendingSlot by remember { mutableStateOf<Int?>(null) }
    var busy by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            LogTopBar(
                title = "选择配置文件",
                onBack = { activity.finish() }
            )
        },
        containerColor = MiuixTheme.colorScheme.background
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Text(
                text = "默认 5 个配置文件：前两个按天备份滚动覆盖，后三个每次修改后自动备份覆盖。点击配置文件可恢复到该配置的设置内容。",
                fontSize = 12.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(bottom = 10.dp)
            )
            // 读取刷新用
            refreshTick
            CardColumn {
                for (slot in 1..5) {
                    val file = FileUtil.getBackupProfileFile(userId, slot)
                    val exists = file.exists() && file.length() > 0
                    val label = if (slot <= 2) "配置$slot · 按天备份" else "配置$slot · 修改自动备份"
                    val timeText = if (exists) {
                        "最近备份: " + SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
                            .format(Date(file.lastModified())) + "  ·  " + (file.length() / 1024) + " KB"
                    } else {
                        "暂无备份（恢复前会先保存当前配置到修改备份）"
                    }
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !busy) {
                                if (exists) pendingSlot = slot else ToastUtil.show(activity, "配置$slot 暂无备份")
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = label,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                color = MiuixTheme.colorScheme.onBackground,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = if (exists) "点击恢复" else "空",
                                fontSize = 12.sp,
                                color = if (exists) MiuixTheme.colorScheme.primary
                                else MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = timeText,
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                    }
                }
            }
        }

        pendingSlot?.let { slot ->
            android.app.AlertDialog.Builder(activity)
                .setTitle("恢复配置$slot？")
                .setMessage("将把配置$slot 的设置内容覆盖到当前账号配置，并重新加载配置。确定恢复吗？")
                .setPositiveButton("恢复") { _, _ ->
                    pendingSlot = null
                    busy = true
                    Thread({
                        val ok = FileUtil.restoreBackupProfile(userId, slot)
                        if (ok) {
                            try {
                                if (!StringUtil.isEmpty(userId)) {
                                    ConfigV2.load(userId)
                                    val restart = Intent("com.eg.android.AlipayGphone.lovesky.restart").addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
                                    restart.putExtra("userId", userId)
                                    activity.sendBroadcast(restart)
                                }
                                ConfigPreload.prepare(userId)
                            } catch (t: Throwable) {
                                io.github.lovesky.sesame.util.Log.printStackTrace(t)
                            }
                        }
                        activity.runOnUiThread {
                            busy = false
                            refreshTick++
                            ToastUtil.show(
                                activity,
                                if (ok) "已恢复配置$slot，请返回查看" else "恢复失败：配置$slot 无有效内容"
                            )
                        }
                    }, "Sesame-RestoreProfile").start()
                }
                .setNegativeButton("取消") { _, _ -> pendingSlot = null }
                .show()
        }
    }
}
