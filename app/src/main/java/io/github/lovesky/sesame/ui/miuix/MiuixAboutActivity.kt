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
        .setTitle("1.7.0 更新说明")
        .setMessage(
            "1. 版本 1.7.0 正式版（基于 1.6.9 正式版），可直接覆盖安装，保留原有皮肤、账号与任务配置\n" +
                    "2. 全新樱粉玻璃界面：全部页面改用圆润中文字体，底部悬浮胶囊导航与液态滚动指示，卡片带玻璃光边、花纹与滚动流光，旋转六芒星+五瓣花装饰，最底层加入二次元卡通小场景\n" +
                    "3. 皮肤设置升级：玻璃不透明度 0%-100%、卡片圆角 0-50 dp，新增深色模式「跟随系统设置」，恢复默认皮肤为樱粉梦境/樱花粉/76%/28 dp\n" +
                    "4. 立体卡通控件：开关改为糖果渐变 3D 球体（水润高光+弹簧动画），开/关状态同步优化；「进入」胶囊、日志工具栏与模块设置页操作按钮统一为立体卡通按钮\n" +
                    "5. 稳定性：新增支付宝后台进程重置防护，减少凌晨任务意外中断；授权码改为 :lite 容器进程跨进程代取；重启/执行/登录广播补充停止状态标记；修复定时唤醒列表首项不生效\n" +
                    "6. 日志：各分类日志按条数滚动保留（分类 500 条、总记录 1000 条），避免日志文件无限增长；日志页长按与查看细节优化\n" +
                    "7. 会员新增「游戏中心」子开关：自动完成积分试玩、游戏中心宝箱与战令任务；农场新增「助农刮刮卡 | 自动刮卡与领奖」\n" +
                    "8. 蚂蚁森林 1V1 能量补给站竞猜新增「全部关闭」；森林、庄园、农场、海洋、物种、新村、金豆等游戏任务统一走厂商协议与游戏行为上报，补全多款小游戏、多阶段任务与广告任务处理，不再把需真实行为的任务误报为完成\n" +
                    "9. 其他任务：好家无忧卡新协议自动签到与任务；包裹游历支持提交提醒订阅、补发与浏览任务；实体红包入口改支付有礼，新增每日抽好礼、每日金币夺宝、做任务得红包、合成美食得红包（内置限频防风控）；单向好友合并进异常好友名单并可长按删除\n" +
                    "10. 基础与体验：配置文件 5 槽位备份/恢复；只收能量时间仅森林收能量并暂停其他模块，森林新增多线程收取（1-10 线路）；农场施肥 1-219 档位；芝麻树成熟每日提醒；天天赚现金满 10 元可 0 点自动兑换；自动更新、捐赠窗口与隐私政策；移除失效的视频红包钱包与旧消费金模块"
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