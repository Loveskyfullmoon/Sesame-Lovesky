package io.github.aw1y2z.sesame.ui.miuix

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.aw1y2z.sesame.R
import io.github.aw1y2z.sesame.data.ViewAppInfo
import io.github.aw1y2z.sesame.util.ToastUtil
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 关于应用二级页:图标 + 项目名 + 版本 + 链接/维护者信息,与其它二级页统一风格(LogTopBar)。 */
class MiuixAboutActivity : MiuixBaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setAppContent {
            AboutScreen(this)
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun AboutScreen(activity: MiuixAboutActivity) {
    Scaffold(
        topBar = {
            LogTopBar(
                title = "关于",
                onBack = { activity.finish() }
            )
        },
        containerColor = MiuixTheme.colorScheme.surface
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                // 左右留白与其它页面保持一致，否则卡片会顶到屏幕两边
                .padding(horizontal = 16.dp)
                .padding(top = 24.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(96.dp)
                    .clip(CircleShape)
                    .background(MiuixTheme.colorScheme.primary)
            ) {
                Image(
                    painter = painterResource(R.drawable.logo),
                    contentDescription = null,
                    modifier = Modifier.size(96.dp).clip(CircleShape)
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(
                text = ViewAppInfo.getAppTitle(),
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = MiuixTheme.colorScheme.onBackground
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "版本: ${ViewAppInfo.getAppVersion()}",
                fontSize = 13.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
            Spacer(Modifier.height(24.dp))
            CardColumn {
                ArrowPreference(
                    title = "应用更新说明",
                    onClick = { showUpdateLog(activity) }
                )
                ArrowPreference(
                    title = "芝麻粒-M 源码",
                    onClick = { openWebUrl(activity, "https://github.com/aw1y2z/Sesame-M") }
                )
                ArrowPreference(
                    title = "芝麻粒-GR",
                    onClick = { openWebUrl(activity, "https://github.com/Dragon813/Sesame-GR/releases") }
                )
                ArrowPreference(
                    title = "芝麻粒-Xu",
                    onClick = { openWebUrl(activity, "https://github.com/yu1989324402/Xu") }
                )
                ArrowPreference(
                    title = "芝麻粒-AG",
                    onClick = { openWebUrl(activity, "https://github.com/Sesame-AG/Sesame-AG/actions/workflows/android.yml") }
                )
                ArrowPreference(
                    title = "芝麻粒-XR",
                    onClick = { openWebUrl(activity, "https://github.com/Xposed-Modules-Repo/com.leo.xposed.xradiant/releases") }
                )
                ArrowPreference(
                    title = "芝麻粒XR频道",
                    onClick = { openWebUrl(activity, "https://pd.qq.com/s/68wjgvgsd") }
                )
            }
            Spacer(Modifier.height(20.dp))
            Text(
                text = "感谢 Sesame-M、Sesame-GR、Sesame-Xu、Sesame-AG、Sesame-XR 及所有开源作者的无私分享。本软件仅供学习研究，请于下载后 24 小时内删除，不得用于商业用途；使用本软件产生的任何后果由使用者自行承担。",
                fontSize = 12.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

private fun showUpdateLog(activity: MiuixBaseActivity) {
    android.app.AlertDialog.Builder(activity)
        .setTitle("1.4.1 更新说明")
        .setMessage(
            "1. 优化抓包记录打开速度\n" +
                    "2. 修复部分账号任务不执行/记录不完整\n" +
                    "3. 首页数据统计去重，只保留收/帮/浇/被水次数\n" +
                    "4. 首页移除重复的日志入口\n" +
                    "5. 组队合种数据合并进数据统计\n" +
                    "6. 日志页总记录移到最上方\n" +
                    "7. 关于页链接与免责声明\n" +
                    "8. 好友统计菜单移除庄园字样"
        )
        .setPositiveButton("知道了", null)
        .show()
}

private fun openWebUrl(activity: MiuixBaseActivity, url: String) {
    try {
        activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (e: Exception) {
        ToastUtil.show(activity, "无法打开链接")
    }
}