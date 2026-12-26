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
        .setTitle("1.6.9 更新说明")
        .setMessage(
            "1. 版本 1.6.9（基于 1.6.8 正式版），升级保留原有皮肤与全部账号、任务配置\n" +
                    "2. 关于应用新增「自动更新软件」开关（每天检查 GitHub 最新正式版，弹窗展示更新内容，确认后下载安装）；底部新增捐赠窗口；版本号下显示作者 QQ；同类软件链接合并到「其他同类软件」\n" +
                    "3. 首次安装启动新增隐私政策确认弹窗；自动加好友旧默认手机号前缀自动脱敏清空\n" +
                    "4. 基础设置新增「配置文件备份/恢复(选择配置文件)」：5 个配置文件（1/2 按天备份，3/4/5 每次修改自动备份），点击可恢复并自动先保存当前配置\n" +
                    "5. 修复芝麻树等模块开关打开后折叠的设置项没有立即展开，需要重新进入才能看到的问题\n" +
                    "6. 修复自动拉起小游戏做任务时占用前台：容器全尺寸移出屏幕、支付宝不在前台时跳过真实容器试玩\n" +
                    "7. 只收能量时间(范围)内仅执行森林收能量并暂停其他模块；森林新增「多线程收取能量」（1-10 线路，仅只收能量时间生效，异常自动降速）\n" +
                    "8. 好友管理：单向好友(对方已删你)合并到「查看异常好友名单」并支持长按删除；每日对比森林/通讯录并入「单向好友管理」开关；移除已失效的视频红包钱包模块\n" +
                    "9. 好家无忧卡改用新协议：开启即自动签到并完成任务；包裹游历支持自动订阅「裹力橙领取提醒」、补发及浏览任务；实体红包任务入口改到支付有礼页面，新增每日抽好礼、每日金币夺宝、做任务得红包、合成美食得红包四项功能（内置限频防风控）\n" +
                    "10. 农场施肥档位合并（1-219，含 204/219 突破）、游戏任务增强(GR)固定启用；芝麻树成熟后每日提醒兑换礼品；天天赚现金满 10 元可凌晨 0 点自动兑换；超时重启与首页重启规则一致；各模块游戏任务与厂商适配补全修复"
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