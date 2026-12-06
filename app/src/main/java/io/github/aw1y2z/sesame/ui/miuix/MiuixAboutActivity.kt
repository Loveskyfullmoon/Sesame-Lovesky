package io.github.aw1y2z.sesame.ui.miuix

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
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
                // 内容较长（更新/授权/特别说明/免责声明）时可滚动
                .verticalScroll(androidx.compose.foundation.rememberScrollState())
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
                    title = "授权说明",
                    onClick = { showLicenseDialog(activity) }
                )
                ArrowPreference(
                    title = "特别说明",
                    onClick = { showSpecialNoticeDialog(activity) }
                )
                ArrowPreference(
                    title = "免责声明",
                    onClick = { showDisclaimerDialog(activity) }
                )
                ArrowPreference(
                    title = "芝麻粒-M",
                    onClick = { openWebUrl(activity, "https://github.com/aw1y2z/Sesame-M") }
                )
                ArrowPreference(
                    title = "芝麻粒-Lovesky",
                    onClick = { openWebUrl(activity, "https://github.com/Loveskyfullmoon/Sesame-Lovesky") }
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
        .setTitle("1.5.33 更新说明")
        .setMessage(
            "1. 首页「重启支付宝」改为图标按钮，点击先说明功能与风险，确认后再重启\n" +
                    "2. 切号账号列表支持长按右侧三横杠拖动排序，勾选账号按从上到下顺序执行\n" +
                    "3. 关于页新增「芝麻粒-Lovesky」仓库链接，「芝麻粒-M源码」改为「芝麻粒-M」\n" +
                    "4. 森林背包道具按 hasMore/nextCursor 翻页拉全，修复能量雨卡、翻倍卡等排在后页不生效\n" +
                    "5. 庄园新增消耗饲料做面包：可设剩余饲料（默认900g，≥1710g关闭）与最早制作时间，放在所有耗饲料任务之后\n" +
                    "6. 家庭任务支持「请客3次」等多档任务并领亲密度，走任务接口，不消耗美食、不真实请客\n" +
                    "7. 请客/喂食过滤小鸡大厨 AIKitchen 菜品，避免「食谱未配置」错误提交\n" +
                    "8. 10.8.x/12.12.x 步数同步改为从 healthcommon 混淆类取 RpcManager 单例，10.6.x 逻辑不变\n" +
                    "9. 海洋摸鱼自动收取心动小鱼被点赞能量，解救日志注明从谁手上解救\n" +
                    "10. 森林抽抽乐活动最后一天，未开自动抽奖也强制抽完剩余次数\n" +
                    "11. 小鸡大厨新组合做尽后，按手帐第50名往第1名倒序补精通度，避免空耗食材\n" +
                    "12. 拼图验证移植完整图对比缺口图、成功位置统计综合判断\n" +
                    "13. 修复森林首页/好友响应缺少 bubbles 时的解析异常，避免任务空转\n" +
                    "14. 版本号 1.5.33 / 2026120602"
        )
        .setPositiveButton("知道了", null)
        .show()
}

private fun showLicenseDialog(activity: MiuixBaseActivity) {
    android.app.AlertDialog.Builder(activity)
        .setTitle("授权说明")
        .setMessage(
            "本项目基于 yu1989324402 版 Xu、烟尊版芝麻粒、aw1y2z 版 Sesame-M、Dragon813 版 Sesame-GR、TKaxv-7S 版 Sesame、constanline 版 XQuickEnergy 与 pansong291 版 XQuickEnergy 开发。\n\n" +
                    "本项目基于 libxposed API 102 运行于 LSPosed 框架。\n\n" +
                    "遵循前述所有基于库的协议，并禁止用于任何商业用途、禁止二次修改后闭源发布。\n\n" +
                    "特别感谢芝麻粒生态的维护者与贡献者们（TKaxv-7S、Dragon813、LazyImmortal、Fansirsqi 等）的无私付出。"
        )
        .setPositiveButton("知道了", null)
        .show()
}

private fun showSpecialNoticeDialog(activity: MiuixBaseActivity) {
    android.app.AlertDialog.Builder(activity)
        .setTitle("特别说明")
        .setMessage(
            "本模块完全免费开源，没有任何收费，请勿二次贩卖。\n\n" +
                    "本项目不支持合并任何通过修改数据而实际获利的功能 PR。\n\n" +
                    "鉴于项目的特殊性，本项目可能在任何时间停止更新或删除。"
        )
        .setPositiveButton("知道了", null)
        .show()
}

private fun showDisclaimerDialog(activity: MiuixBaseActivity) {
    android.app.AlertDialog.Builder(activity)
        .setTitle("免责声明")
        .setMessage(
            "1. 本 APP 是为了学习研究用，不得进行任何形式的转发、发布、传播。\n" +
                    "2. 请于 24 小时内卸载本 APP。若使用期间造成任何损失，作者不负任何责任。\n" +
                    "3. 本 APP 不篡改、不修改、不获取任何个人信息及其支付宝信息。\n" +
                    "4. 本 APP 使用者因为违反本声明的规定而触犯中华人民共和国法律的，一切后果自负，作者不承担任何责任。\n" +
                    "5. 凡以任何方式直接、间接使用 APP 者，视为自愿接受本声明的约束。\n" +
                    "6. 本 APP 如无意中侵犯了某个媒体或个人的知识产权，请来信或来电告之，作者将立即删除。"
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