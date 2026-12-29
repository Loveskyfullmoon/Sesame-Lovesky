package io.github.lovesky.sesame.ui.miuix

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lovesky.sesame.R
import io.github.lovesky.sesame.data.AppConfig
import io.github.lovesky.sesame.data.ViewAppInfo
import io.github.lovesky.sesame.util.ToastUtil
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
        containerColor = MiuixTheme.colorScheme.background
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
            Spacer(Modifier.height(4.dp))
            Text(
                text = "作者 QQ: 674102324",
                fontSize = 13.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
            Spacer(Modifier.height(24.dp))
            var autoUpdate by remember { mutableStateOf(AppConfig.INSTANCE.autoUpdate) }
            CardColumn {
                ArrowPreference(
                    title = "应用更新说明",
                    onClick = { showUpdateLog(activity) }
                )
                BooleanSwitch(
                    title = "自动更新软件",
                    checked = autoUpdate,
                    summary = "每天自动检查 GitHub 仓库新版本，发现后弹窗提示并自动下载安装"
                ) { enabled ->
                    autoUpdate = enabled
                    AppConfig.INSTANCE.autoUpdate = enabled
                    if (enabled) {
                        // 开启后立即检查一次
                        AppConfig.INSTANCE.lastUpdateCheckDate = ""
                    }
                    AppConfig.save()
                    if (enabled) {
                        UpdateChecker.checkNow(activity)
                    }
                }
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
                    title = "隐私政策",
                    onClick = { showPrivacyPolicyDialog(activity) }
                )
                ArrowPreference(
                    title = "其他同类软件",
                    onClick = { showOtherSoftwareDialog(activity) }
                )
            }
            Spacer(Modifier.height(20.dp))
            Text(
                text = "感谢 Sesame-M、Sesame-GR、Sesame-Xu、Sesame-AG、Sesame-XR 及所有开源作者的无私分享。本软件仅供学习研究，请于下载后 24 小时内删除，不得用于商业用途；使用本软件产生的任何后果由使用者自行承担。",
                fontSize = 12.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(20.dp))
            CardColumn {
                ArrowPreference(
                    title = "捐赠",
                    summary = "请作者喝杯奶茶，支持软件持续更新",
                    onClick = {
                        activity.startActivity(Intent(activity, MiuixDonateActivity::class.java))
                    }
                )
            }
        }
    }
}

private val otherSoftwareLinks = listOf(
    "芝麻粒-M" to "https://github.com/lovesky/Sesame-M",
    "芝麻粒-Lovesky" to "https://github.com/Loveskyfullmoon/Sesame-Lovesky",
    "芝麻粒-GR" to "https://github.com/Dragon813/Sesame-GR/releases",
    "芝麻粒-Xu" to "https://github.com/yu1989324402/Xu",
    "芝麻粒-AG" to "https://github.com/Sesame-AG/Sesame-AG/actions/workflows/android.yml",
    "芝麻粒-XR" to "https://github.com/Xposed-Modules-Repo/com.leo.xposed.xradiant/releases",
    "芝麻粒XR频道" to "https://pd.qq.com/s/68wjgvgsd"
)

private fun showOtherSoftwareDialog(activity: MiuixBaseActivity) {
    android.app.AlertDialog.Builder(activity)
        .setTitle("其他同类软件")
        .setItems(otherSoftwareLinks.map { it.first }.toTypedArray()) { _, which ->
            openWebUrl(activity, otherSoftwareLinks[which].second)
        }
        .setNegativeButton("关闭", null)
        .show()
}

private fun showPrivacyPolicyDialog(activity: MiuixBaseActivity) {
    android.app.AlertDialog.Builder(activity)
        .setTitle(PrivacyPolicy.TITLE)
        .setMessage(PrivacyPolicy.CONTENT)
        .setPositiveButton("知道了", null)
        .show()
}

private fun showUpdateLog(activity: MiuixBaseActivity) {
    android.app.AlertDialog.Builder(activity)
        .setTitle("1.7.2 更新说明")
        .setMessage(
            "1. 新增 11 款小游戏自动上报：解压俄罗斯方块、营救小鸡、农场水排序、农场叠叠叠、点点消不停、小鸡料理王、森林环游记、农场趣找茬、农场萌小院、农场火柴人、农场挪对对（适配各厂商登录、签名与动作提交协议）\n" +
                    "2. 修复农场泡泡龙任务上报签名错误：d3games 提交体按游戏配置决定是否携带 appid，签名基于最终请求体计算，不再报 1003 签名错误\n" +
                    "3. 修复智商乐消消、四季物语金豆任务动作不匹配：默认动作分别调整为消除(xiaochu)/合成(hecheng)优先\n" +
                    "4. 完善金豆乐园未收录游戏识别与厂商探测：优先用权益列表里的游戏名与游戏中心索引推导，再自动探测厂商协议，支持更多未收录游戏\n" +
                    "5. 恢复旧版会员任务并拆分会员任务（新版/旧版）开关：请在「会员任务（新版）」与「会员任务（旧版）」中只保留一个开启，同时开启时仅执行新版并提示\n" +
                    "6. 修复会员任务风控时限时福利与浏览积分任务不执行：主任务列表与限时福利列表独立取数，主列表被风控时仍会处理限时福利与浏览积分任务\n" +
                    "7. 新增物种开奖能量自动领取：物种「开奖能量 | 开启」开关，首页可领取时自动调用 provideEnergy 领取并记日志\n" +
                    "8. 小程序抓包记录补充请求头：抓包记录附带 headers/header 内容，便于分析登录与签名参数\n" +
                    "9. 同步测试期修复：森林乐园宝箱不执行、庄园饲料/新村/农场肥料/金豆任务做不完、风险/验证提示误拉黑、授权码复用与批次上报、游戏任务上报防重与状态确认等"
        )
        .setPositiveButton("知道了", null)
        .show()
}

private fun showLicenseDialog(activity: MiuixBaseActivity) {
    android.app.AlertDialog.Builder(activity)
        .setTitle("授权说明")
        .setMessage(
            "本项目基于 yu1989324402 版 Xu、烟尊版芝麻粒、lovesky 版 Sesame-M、Dragon813 版 Sesame-GR、TKaxv-7S 版 Sesame、constanline 版 XQuickEnergy 与 pansong291 版 XQuickEnergy 开发。\n\n" +
                    "本项目基于 libxposed API 102，可运行于 LSPosed、LSPatch / NPatch 本地或内嵌模式。\n\n" +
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