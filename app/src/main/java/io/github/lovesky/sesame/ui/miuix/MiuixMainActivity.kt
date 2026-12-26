package io.github.lovesky.sesame.ui.miuix

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lovesky.sesame.R
import io.github.lovesky.sesame.data.AppConfig
import io.github.lovesky.sesame.data.RunType
import io.github.lovesky.sesame.data.ViewAppInfo
import io.github.lovesky.sesame.util.FileUtil
import io.github.lovesky.sesame.util.LanguageUtil
import io.github.lovesky.sesame.util.Log
import io.github.lovesky.sesame.util.PermissionUtil
import io.github.lovesky.sesame.util.HomeDashboard
import io.github.lovesky.sesame.util.Status
import io.github.lovesky.sesame.util.Statistics
import io.github.lovesky.sesame.util.Statistics.DataType
import io.github.lovesky.sesame.util.Statistics.TimeType
import io.github.lovesky.sesame.util.ToastUtil
import io.github.lovesky.sesame.util.idMap.UserIdMap
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.io.File

class MiuixMainActivity : MiuixBaseActivity() {

    var runTypeText by mutableStateOf("")

    /** 可观察的激活状态：HomeTab 等页面订阅它，onServiceBind/广播更新时自动重组刷新 */
    var uiRunType by mutableStateOf<RunType>(RunType.DISABLE)
    var hasPermission by mutableStateOf(false)

    /** 统计分页：首项是「全部账号合计」，其后按账号；由 refreshStatistics() 重新读取 */
    var statisticsPages by mutableStateOf<List<StatisticsPage>>(emptyList())

    /** 统计版本号：load / 广播刷新后自增,首页 StatisticsTable 订阅它来触发重组 */
    var statisticsVersion by mutableStateOf(0)

    private val handler = Handler(Looper.getMainLooper())
    private var isClick = false
    // 标记是否已通过系统设置页请求过权限，用于 onResume 中检测用户是否已授权
    var hasRequestedPermission by mutableStateOf(false)

    /** 激活探测已重试次数,上限见 MAX_RUN_TYPE_PROBE_TIMES */
    private var runTypeProbeTimes = 0

    private lateinit var titleRunner: Runnable

    init {
        /**
         * 激活探测:仅当真实状态仍为 DISABLE 时才显示未激活,并在超时前周期性重试,
         * 避免覆盖晚到的 onServiceBind 激活信号,也避免 XposedService 绑定较慢时误报未激活
         */
        titleRunner = Runnable {
            if (ViewAppInfo.getRunType() == RunType.DISABLE) {
                runTypeProbeTimes++
                updateSubTitle(RunType.DISABLE)
                if (runTypeProbeTimes < MAX_RUN_TYPE_PROBE_TIMES) {
                    sendQueryBroadcast()
                    handler.postDelayed(titleRunner, 3000)
                }
            } else {
                runTypeProbeTimes = 0
            }
        }
    }

    companion object {
        /** 最多探测次数:每次间隔 3 秒,共约 15 秒,覆盖 XposedService 冷启动绑定晚于 Activity 的情况 */
        private const val MAX_RUN_TYPE_PROBE_TIMES = 5

        /**
         * 设备显示名:优先读市场名(如 Xiaomi 13)。
         * 部分厂商机型及多数云手机、模拟器的 ro.product.model 只是内部型号编号(如 2211133C),
         * 多设备会显示相同,须用 ro.product.marketname 才有人类可读名称。
         */
        fun getDeviceDisplayName(): String {
            try {
                val clazz = Class.forName("android.os.SystemProperties")
                val get = clazz.getMethod("get", String::class.java)
                val market = get.invoke(null, "ro.product.marketname") as? String
                if (!market.isNullOrBlank()) {
                    return market
                }
            } catch (e: Throwable) {
                // 取不到市场名就退回内部型号：显示会退化（部分厂商机型尤其明显），异常要留痕
                Log.debug("getDeviceDisplayName: " + e)
            }
            return Build.MODEL ?: Build.DEVICE ?: ""
        }
    }

    private val broadcastReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val action = intent.action
            Log.i("view broadcast action:" + action + " intent:" + intent)
            if (action != null) {
                when (action) {
                    "io.github.lovesky.sesame.lovesky.status" -> {
                        // 模块已被 LSPosed 启用并注入支付宝，标记为已激活
                        ViewAppInfo.setRunTypeByCode(RunType.MODEL.getCode())
                        runTypeProbeTimes = 0
                        handler.removeCallbacks(titleRunner)
                        updateSubTitle(RunType.MODEL)
                        if (isClick) {
                            ToastUtil.show(context, "芝麻粒加载状态正常")
                            isClick = false
                        }
                    }
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // runType 被模块置为 MODEL（onModuleLoaded）时立即刷新界面，无需手动加载配置
        ViewAppInfo.setRunTypeListener {
            runOnUiThread {
                handler.removeCallbacks(titleRunner)
                updateSubTitle(ViewAppInfo.getRunType())
            }
        }
        ViewAppInfo.checkRunType()
        updateSubTitle(ViewAppInfo.getRunType())
        val intentFilter = IntentFilter()
        intentFilter.addAction("io.github.lovesky.sesame.lovesky.status")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(broadcastReceiver, intentFilter, Context.RECEIVER_EXPORTED)
        } else {
            registerReceiver(broadcastReceiver, intentFilter)
        }
        setAppContent {
            MainScreen(this)
        }
        showPrivacyDialogIfNeeded()
    }

    /** 首次安装启动时弹出隐私政策：同意后进入使用，拒绝则直接关闭软件。 */
    private fun showPrivacyDialogIfNeeded() {
        if (AppConfig.INSTANCE.privacyAgreed) return
        val dialog = android.app.AlertDialog.Builder(this)
            .setTitle(PrivacyPolicy.TITLE)
            .setMessage(PrivacyPolicy.CONTENT)
            .setCancelable(false)
            .setPositiveButton("同意并继续") { d, _ ->
                AppConfig.INSTANCE.privacyAgreed = true
                AppConfig.save()
                d.dismiss()
            }
            .setNegativeButton("拒绝并退出") { d, _ ->
                d.dismiss()
                finishAffinity()
                android.os.Process.killProcess(android.os.Process.myPid())
            }
            .create()
        dialog.setCanceledOnTouchOutside(false)
        dialog.show()
    }

    override fun onResume() {
        super.onResume()
        // 激活状态探测独立于存储权限：防止 titleRunner 重复累积，先清空再启动
        if (RunType.DISABLE == ViewAppInfo.getRunType()) {
            handler.removeCallbacks(titleRunner)
            runTypeProbeTimes = 0
            sendQueryBroadcast()
            handler.postDelayed(titleRunner, 3000)
        }
        checkPermissionAndRefresh()
        if (AppConfig.INSTANCE.privacyAgreed) {
            // 从「允许安装未知应用」设置页返回后自动继续安装已下载的更新包
            UpdateChecker.installPendingIfReady(this)
            // 开启自动更新后每天最多检查一次 GitHub 最新正式版
            UpdateChecker.maybeCheckDaily(this)
        }
    }

    /**
     * 检查文件权限：已授权则每次都重读统计。
     * <p>权限早已授予时也要刷新——否则从配置页或后台返回首页，统计仍是旧值（只有退出重进才更新）。
     */
    private fun checkPermissionAndRefresh() {
        hasRequestedPermission = false
        if (PermissionUtil.checkFilePermissions(this)) {
            hasPermission = true
            refreshStatistics()
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 1) {
            val granted = grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED
            hasPermission = granted
            if (granted) refreshStatistics()
        }
    }

    /**
     * 重新从统计文件加载并通知首页表格刷新。
     * 基于可观察的 statisticsVersion 触发 Compose 重组,解决"首次进入首页统计为 0、
     * 必须进入配置返回后才刷新"的问题(此前 StatisticsTable 直接读静态单例,单例变化不会重组)。
     */
    fun refreshStatistics() {
        if (!hasPermission) return
        try {
            // 统计按账号分文件，界面一次读全部账号：首项是合计（默认显示），其后是各账号。
            // 不再读单例：界面进程没有「当前账号」的概念，读单例只会拿到没有归属的那一份。
            val perAccount = FileUtil.listAccountStatisticsUids().map { uid ->
                StatisticsPage(uid, UserIdMap.getAccountLabel(uid) ?: uid, Statistics.readFrom(uid))
            }
            val total = Statistics.aggregate(perAccount.map { it.statistics })
            statisticsPages = listOf(StatisticsPage(null, "全部账号合计", total)) + perAccount
            statisticsVersion++
        } catch (e: Exception) {
            Log.printStackTrace(e)
        }
    }

    fun updateSubTitle(runType: RunType) {
        uiRunType = runType
        runTypeText = when (runType) {
            RunType.DISABLE -> ViewAppInfo.getAppTitle() + "【" + getString(R.string.disable) + "】"
            RunType.MODEL -> ViewAppInfo.getAppTitle() + "【" + getString(R.string.activated) + "】"
            RunType.PACKAGE -> ViewAppInfo.getAppTitle() + "【" + getString(R.string.loading) + "】"
        }
    }

    fun sendStatus() {
        try {
            isClick = true
            sendBroadcast(Intent("com.eg.android.AlipayGphone.lovesky.status"))
        } catch (th: Throwable) {
            Log.i("view sendBroadcast status err:")
            Log.printStackTrace(th)
        }
    }

    /** 向支付宝进程查询本模块注入状态（不弹 Toast），由 titleRunner 周期性调用 */
    fun sendQueryBroadcast() {
        try {
            sendBroadcast(Intent("com.eg.android.AlipayGphone.lovesky.status"))
        } catch (th: Throwable) {
            Log.i("view sendBroadcast status err:")
            Log.printStackTrace(th)
        }
    }

    /** 通知支付宝进程重载共享配置（日志开关等），使开关在注入进程中即时生效 */
    /**
     * 让注入进程整体重启（重新初始化并重挂 hook）。
     * 适用于改完必须重新初始化的开关，比如「使用新接口」要重挂 RPC bridge；
     * 只是重载 AppConfig 的 broadcastReloadConfig() 不够用。
     */
    fun broadcastRestart() {
        try {
            sendBroadcast(Intent("com.eg.android.AlipayGphone.lovesky.restart"))
        } catch (t: Throwable) {
            Log.printStackTrace(t)
        }
    }

    fun broadcastReloadConfig() {
        try {
            sendBroadcast(Intent("com.eg.android.AlipayGphone.lovesky.reloadConfig"))
        } catch (th: Throwable) {
            Log.i("view sendBroadcast reloadConfig err:")
            Log.printStackTrace(th)
        }
    }

    fun openUrl(url: String) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            startActivity(intent)
        } catch (e: Exception) {
            ToastUtil.show(this, "无法打开链接")
        }
    }

    fun toggleLanguage() {
        val appConfig = AppConfig.INSTANCE
        appConfig.languageSimplifiedChinese = !appConfig.languageSimplifiedChinese
        if (AppConfig.save()) {
            LanguageUtil.setLocal(this)
            recreate()
        }
    }

    fun isIconHidden(): Boolean {
        val alias = ComponentName(this, "io.github.lovesky.sesame.ui.MainActivityAlias")
        return packageManager.getComponentEnabledSetting(alias) == PackageManager.COMPONENT_ENABLED_STATE_DISABLED
    }

    fun toggleHideIcon() {
        val alias = ComponentName(this, "io.github.lovesky.sesame.ui.MainActivityAlias")
        val state = packageManager.getComponentEnabledSetting(alias)
        val newState = if (state != PackageManager.COMPONENT_ENABLED_STATE_DISABLED) {
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        } else {
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
        }
        packageManager.setComponentEnabledSetting(alias, newState, PackageManager.DONT_KILL_APP)
    }

    override fun onPause() {
        super.onPause()
        // 离开前台即停止状态轮询，避免后台无谓广播与泄漏
        handler.removeCallbacks(titleRunner)
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(titleRunner)
        try {
            unregisterReceiver(broadcastReceiver)
        } catch (e: Exception) {
            // 未注册成功时注销会抛，属正常路径，留痕即可
            Log.debug("unregisterReceiver: " + e)
        }
    }
}

@Composable
fun MainScreen(activity: MiuixMainActivity) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }

    Scaffold(
        bottomBar = {
            FloatingGlassNavigationBar(
                selectedTab = selectedTab,
                onSelect = { index ->
                    selectedTab = index
                    // 切回首页时刷新数据统计，避免停留在旧值
                    if (index == 0) activity.refreshStatistics()
                }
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
            when (selectedTab) {
                0 -> HomeTab(activity)
                1 -> LogsTab(activity)
                2 -> ConfigTab(activity)
                3 -> SettingsTab(activity)
            }
        }
    }
}

@Composable
private fun FloatingGlassNavigationBar(selectedTab: Int, onSelect: (Int) -> Unit) {
    val items = listOf(
        "首页" to Icons.Filled.Home,
        "日志" to Icons.Filled.Description,
        "配置" to Icons.Filled.Tune,
        "设置" to Icons.Filled.Settings
    )
    val shape = RoundedCornerShape(28.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 10.dp)
            .shadow(
                elevation = 18.dp,
                shape = shape,
                clip = false,
                ambientColor = MiuixTheme.colorScheme.primary.copy(alpha = 0.14f),
                spotColor = MiuixTheme.colorScheme.primary.copy(alpha = 0.18f)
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
            .padding(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEachIndexed { index, item ->
                GlassNavigationItem(
                    label = item.first,
                    icon = item.second,
                    selected = selectedTab == index,
                    onClick = { onSelect(index) }
                )
            }
        }
    }
}

@Composable
private fun RowScope.GlassNavigationItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    val itemBackground by animateColorAsState(
        targetValue = if (selected) MiuixTheme.colorScheme.primary.copy(alpha = 0.15f) else Color.Transparent
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurfaceVariantSummary
    )
    Column(
        modifier = Modifier
            .weight(1f)
            .padding(horizontal = 2.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(itemBackground)
            .clickable(onClick = onClick)
            .padding(vertical = 7.dp)
            .semantics { contentDescription = label },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = contentColor
        )
    }
}

@Composable
fun HomeTab(activity: MiuixMainActivity) {
    val context = LocalContext.current
    // 订阅 Compose state：onServiceBind / 状态广播到达时会自动重组刷新首页状态
    val activated = activity.uiRunType == RunType.MODEL
    val version = ViewAppInfo.getAppVersion()

    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painter = painterResource(R.drawable.logo),
            contentDescription = "芝麻粒图标",
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .border(2.dp, MiuixTheme.colorScheme.outline, CircleShape)
        )
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(
                text = "芝麻粒",
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                color = MiuixTheme.colorScheme.onBackground
            )
            Text(
                text = "LOVESKY · SAKURA UI",
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.primary
            )
        }
        // 首页右上角：图标按钮，确认后强制结束支付宝并重新启动，避免误触打断正在执行的任务
        IconButton(
            modifier = Modifier
                .size(46.dp)
                .background(MiuixTheme.colorScheme.surfaceContainerHigh, CircleShape)
                .border(1.dp, MiuixTheme.colorScheme.outline, CircleShape),
            onClick = {
                android.app.AlertDialog.Builder(context)
                    .setTitle("重启支付宝")
                    .setMessage(
                        "功能：强制结束支付宝（连同后台任务栈一起清掉），再重新打开，让模块重新初始化。\n\n" +
                            "风险：正在执行的任务会被中断，未领取的奖励可能需要下一轮重新执行；" +
                            "频繁重启可能触发支付宝风控或导致登录态异常。请确认当前没有重要操作后再继续。"
                    )
                    .setPositiveButton("确认重启") { _, _ ->
                        restartAlipay(context)
                    }
                    .setNegativeButton("取消", null)
                    .show()
            }
        ) {
            Icon(
                imageVector = Icons.Filled.Refresh,
                contentDescription = "重启支付宝",
                tint = MiuixTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
        }
    }
    Spacer(Modifier.height(18.dp))

    val statusColor = if (activated) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurfaceVariantSummary
    val statusShape = RoundedCornerShape(AppSkinTheme.cornerRadius())
    Box(
        Modifier
            .fillMaxWidth()
            .shadow(
                elevation = 8.dp,
                shape = statusShape,
                clip = false,
                ambientColor = statusColor.copy(alpha = 0.12f),
                spotColor = statusColor.copy(alpha = 0.12f)
            )
            .background(
                Brush.linearGradient(
                    listOf(
                        MiuixTheme.colorScheme.primaryContainer,
                        MiuixTheme.colorScheme.surfaceContainerHigh
                    )
                ),
                statusShape
            )
            .border(1.dp, MiuixTheme.colorScheme.outline, statusShape)
            .padding(20.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = if (activated) "已激活" else "等待激活",
                    fontSize = 25.sp,
                    fontWeight = FontWeight.Bold,
                    color = statusColor
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (activated) "模块已就绪，今天也一起收集能量吧" else "请在 LSPosed 中启用模块并重启支付宝",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "$version (${io.github.lovesky.sesame.BuildConfig.VERSION_CODE}) · API 102",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = statusColor,
                    modifier = Modifier
                        .background(statusColor.copy(alpha = 0.10f), RoundedCornerShape(50))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
            SakuraBloom(
                modifier = Modifier.size(76.dp),
                color = statusColor
            )
        }
    }
    Spacer(Modifier.height(18.dp))

    SmallTitle(text = "运行环境")
    CardColumn {
        // 不再放「模块状态」「版本」两行：顶部绿色 banner 已经显示激活状态与版本，重复
        StatusRow("SDK API", Build.VERSION.SDK_INT.toString())
        StatusRow("设备", MiuixMainActivity.getDeviceDisplayName())
        StatusRow("系统架构", Build.SUPPORTED_ABIS?.firstOrNull() ?: "")
    }
    Spacer(Modifier.height(16.dp))

    SmallTitle(text = "首页仪表盘")
    CardColumn {
        DashboardCards(activity)
    }
    Spacer(Modifier.height(16.dp))

    SmallTitle(text = "数据统计")
    CardColumn {
        StatisticsTable(activity)
    }
    Spacer(Modifier.height(16.dp))
}

/** 首页仪表盘：数据来自 info 日志解析，不额外发网络请求 */
@Composable
private fun DashboardCards(activity: MiuixMainActivity) {
    val accountLabel = try {
        io.github.lovesky.sesame.util.idMap.UserIdMap.getAccountLabel(
            io.github.lovesky.sesame.util.idMap.UserIdMap.getCurrentUid()
        ) ?: ""
    } catch (t: Throwable) {
        ""
    }
    val accountName = try {
        io.github.lovesky.sesame.util.idMap.UserIdMap.getShowName(
            io.github.lovesky.sesame.util.idMap.UserIdMap.getCurrentUid()
        ) ?: ""
    } catch (t: Throwable) {
        ""
    }
    var dashTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(3000)
            dashTick++
        }
    }
    val dash = remember(activity.statisticsVersion, accountLabel, dashTick) {
        try { HomeDashboard.load(accountLabel, accountName) } catch (t: Throwable) { null }
    }
    if (dash == null) {
        StatusRow("仪表盘", "待获取")
        return
    }
    StatusRow("PK 榜", if (dash.hasPk()) dash.pkRankName + " LV" + dash.pkLevel + " 第" + dash.pkRank + "名" else "待获取")
    StatusRow("1v1 挑战", if (dash.hasPvp()) dash.pvpSelfName + " " + dash.pvpSelfEnergy + "g VS " + dash.pvpRivalName + " " + dash.pvpRivalEnergy + "g" else "待获取")
    StatusRow("组队合种", if (dash.hasTeam()) "今日 " + dash.teamTodayWater + "g / 队伍 " + (if (dash.teamTotalWater >= 0) dash.teamTotalWater.toString() + "g" else "—") + " / " + dash.teamTreeCount + "棵" else "待获取")
    StatusRow("芭芭农场", if (dash.hasFarm()) dash.farmSeed + " " + dash.farmStage else "待获取")
}

@Composable
fun StatusRow(label: String, value: String) {
    // 左右补 16dp，对齐设置页的行（SwitchPreference/ArrowPreference 自带 insideMargin 的左右留白）；
    // 上下**故意**保持 8dp：首页 5 行的行距拉到 16dp 会多出 ~80dp，首屏又会显示不全
    // 字号字重取 miuix 行样式 token（标题 headline1、摘要 body2），与配置/设置页的 preference 行一致
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MiuixTheme.textStyles.headline1,
            color = MiuixTheme.colorScheme.onBackground
        )
        Text(
            text = value,
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.primary
        )
    }
}

/** 首页「数据统计」的一块：标签 + 该账号的数据；列表首项是全部账号合计 */
data class StatisticsPage(val userId: String?, val label: String, val statistics: Statistics)

@Composable
fun StatisticsTable(activity: MiuixMainActivity) {
    // 订阅 statisticsVersion：load / 广播刷新后自增,触发本表重组读取最新数据
    activity.statisticsVersion
    val pages = activity.statisticsPages
    if (pages.isEmpty()) {
        return
    }
    // 左右滑动切换账号，默认停在首项（全部账号合计）。
    // 循环滑动：页数取超大值、真实下标取模，滑到最后一页继续滑就回到第一页（两个方向都能一直滑）。
    // 起始页对齐到 0（合计），并放在中间，使左右两侧都有足够页可滑。
    val initialPage = remember(pages.size) {
        val base = Int.MAX_VALUE / 2
        base - base % pages.size
    }
    val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { Int.MAX_VALUE })
    // 每次进入首页都回到首项（合计）：pagerState 自身会记住上次页码，不归位就不算「默认显示合计」
    LaunchedEffect(pages.size) {
        pagerState.scrollToPage(initialPage)
    }
    val current = pagerState.currentPage % pages.size
    Column(
        Modifier
            .fillMaxWidth()
            // 左右补 16dp：卡片( CardColumn )自带的 16dp 之外，再补上行内边距，
            // 让表格文字与「模块状态」那些行的标签左边界对齐（都是 48dp），否则整块会贴着卡片边缘更靠左
            // 上下补 16dp：卡片本身不带内边距（各部分自备留白），不补的话表头会贴住卡片上边缘
            .padding(horizontal = 16.dp, vertical = 16.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = pages[current].label,
                style = MiuixTheme.textStyles.headline1,
                color = MiuixTheme.colorScheme.primary
            )
            Spacer(Modifier.weight(1f))
            if (pages.size > 1) {
                // 明示这一块可以左右滑动，否则用户不知道还有别的账号
                Text(
                    text = "${current + 1}/${pages.size}  左右滑动",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                )
            }
        }
        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxWidth()) { page ->
            StatisticsGrid(pages[page % pages.size].statistics)
        }
    }
}

/** 单个账号（或合计）的统计表：行=项目、列=今日/本月/今年 */
@Composable
private fun StatisticsGrid(statistics: Statistics) {
    val rows = listOf(
        "收" to listOf(DataType.COLLECTED),
        "帮" to listOf(DataType.HELPED),
        "浇" to listOf(DataType.WATERED),
        "被水次数" to listOf(DataType.WATEREDCOUNT)
    )
    val columns = listOf(TimeType.DAY, TimeType.MONTH, TimeType.YEAR)
    val headers = listOf("今日", "本月", "今年")

    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth()) {
            Box(Modifier.weight(1f))
            headers.forEach { header ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    // 列标题：与行内说明同级（body2），不再用硬编码 13sp
                    Text(
                        text = header,
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
        rows.forEach { (label, types) ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.weight(1f)) {
                    // 行标签用 headline1：与「模块状态」等 preference 行的标题同级
                    Text(text = label, style = MiuixTheme.textStyles.headline1, color = MiuixTheme.colorScheme.onBackground)
                }
                columns.forEach { timeType ->
                    val value = types.sumOf { statistics.dataOf(timeType, it) }
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        // 数值用 body2：与 preference 行的摘要/值同级（原来硬编码 15sp，夹在 14sp/17sp 之间最显割裂）
                        Text(text = value.toString(), style = MiuixTheme.textStyles.body2, color = MiuixTheme.colorScheme.onBackground)
                    }
                }
            }
        }
    }
}

@Composable
fun LogsTab(activity: MiuixMainActivity) {
    Text(
        text = "日志",
        fontSize = 32.sp,
        fontWeight = FontWeight.Bold,
        color = MiuixTheme.colorScheme.onBackground,
        modifier = Modifier.padding(top = 8.dp, bottom = 12.dp)
    )

    SmallTitle(text = "记录")
    CardColumn {
        ModuleLogSwitch(activity, "TOTAL", "总记录", "所有模块汇总", LogType.TOTAL)
        var forest by remember { mutableStateOf(AppConfig.INSTANCE.enableForestLog ?: true) }
        LogSwitchRow("森林记录", forest, onClick = { openLog(activity, LogType.FOREST) }) {
            forest = it
            AppConfig.INSTANCE.enableForestLog = it
            AppConfig.save()
            activity.broadcastReloadConfig()
            if (!it) FileUtil.clearLog("forest")
        }
        var farm by remember { mutableStateOf(AppConfig.INSTANCE.enableFarmLog ?: true) }
        LogSwitchRow("庄园记录", farm, onClick = { openLog(activity, LogType.FARM) }) {
            farm = it
            AppConfig.INSTANCE.enableFarmLog = it
            AppConfig.save()
            activity.broadcastReloadConfig()
            if (!it) FileUtil.clearLog("farm")
        }
        var goldenBeans by remember { mutableStateOf(AppConfig.INSTANCE.enableGoldenBeansLog ?: true) }
        LogSwitchRow("金豆记录", goldenBeans, onClick = { openLog(activity, LogType.GOLDENBEANS) }) {
            goldenBeans = it
            AppConfig.INSTANCE.enableGoldenBeansLog = it
            AppConfig.save()
            activity.broadcastReloadConfig()
            if (!it) FileUtil.clearLog("goldenbeans")
        }
        ModuleLogSwitch(activity, "FRIEND", "好友记录", "好友清理 / 单向好友", LogType.MODULE_FRIEND)
        ModuleLogSwitch(activity, "PROTECT", "保护记录", "保护地 / 古树等", LogType.MODULE_PROTECT)
        ModuleLogSwitch(activity, "SPECIES", "物种记录", "神奇物种", LogType.MODULE_SPECIES)
        ModuleLogSwitch(activity, "OCEAN", "海洋记录", "神奇海洋", LogType.MODULE_OCEAN)
        ModuleLogSwitch(activity, "MEMBER", "会员记录", "会员任务 / 商家服务", LogType.MODULE_MEMBER)
        ModuleLogSwitch(activity, "ORCHARD", "农场记录", "芭芭农场", LogType.MODULE_ORCHARD)
        ModuleLogSwitch(activity, "STALL", "新村记录", "蚂蚁新村", LogType.MODULE_STALL)
        ModuleLogSwitch(activity, "SPORTS", "运动记录", "运动 / 健康岛", LogType.MODULE_SPORTS)
        var other by remember { mutableStateOf(AppConfig.INSTANCE.enableOtherLog ?: true) }
        LogSwitchRow("其他记录", other, onClick = { openLog(activity, LogType.OTHER) }) {
            other = it
            AppConfig.INSTANCE.enableOtherLog = it
            AppConfig.save()
            activity.broadcastReloadConfig()
            if (!it) FileUtil.clearLog("other")
        }
    }
    Spacer(Modifier.height(16.dp))

    SmallTitle(text = "系统记录")
    CardColumn {
        var debug by remember { mutableStateOf(AppConfig.INSTANCE.enableDebugLog ?: false) }
        LogSwitchRow("抓包记录", debug, onClick = { openLog(activity, LogType.DEBUG) }) {
            debug = it
            AppConfig.INSTANCE.enableDebugLog = it
            AppConfig.save()
            activity.broadcastReloadConfig()
            // 关闭时**不清空** debug 日志：抓到的包是排查证据，要清空请到日志页点「删除」
        }
        var error by remember { mutableStateOf(AppConfig.INSTANCE.enableViewErrorLog ?: true) }
        LogSwitchRow("查看异常日志", error, onClick = { openLog(activity, LogType.ERROR) }) {
            error = it
            AppConfig.INSTANCE.enableViewErrorLog = it
            AppConfig.save()
            activity.broadcastReloadConfig()
            if (!it) FileUtil.clearLog("error")
        }
        var runtime by remember { mutableStateOf(AppConfig.INSTANCE.enableViewRuntimeLog ?: true) }
        LogSwitchRow("查看运行日志", runtime, onClick = { openLog(activity, LogType.RUNTIME) }) {
            runtime = it
            AppConfig.INSTANCE.enableViewRuntimeLog = it
            AppConfig.save()
            activity.broadcastReloadConfig()
            if (!it) FileUtil.clearLog("runtime")
        }
    }
    Spacer(Modifier.height(16.dp))
}

/**
 * 模块记录行：左侧点按查看该模块日志，右侧开关控制是否写入。
 */
@Composable
fun ModuleLogSwitch(
    activity: MiuixMainActivity,
    code: String,
    title: String,
    summary: String,
    logType: LogType
) {
    var enabled by remember(code) { mutableStateOf(AppConfig.INSTANCE.isModuleLogEnabled(code)) }
    LogSwitchRow(title, enabled, onClick = { openLog(activity, logType) }) {
        enabled = it
        AppConfig.INSTANCE.setModuleLogEnabled(code, it)
        AppConfig.save()
        activity.broadcastReloadConfig()
        if (!it) {
            val fileName = if (code == "TOTAL") "total" else "module-$code"
            FileUtil.clearLog(fileName)
        }
    }
}

/**
 * 日志条目行：**点按整行**进入对应日志详情，右侧开关控制是否记录。
 * 用库的 SwitchPreference 渲染，字体（样式/字重/颜色）与设置页的行由同一组件保证一致；
 * 它的 insideMargin 覆写为上下 8dp（库默认 16dp）以尽量贴近日志页原来的行距；
 * 它没有 onClick 参数，所以外层再套一层可点区域实现"点整行"。
 */
@Composable
fun LogSwitchRow(title: String, checked: Boolean, onClick: () -> Unit, onCheckedChange: (Boolean) -> Unit) {
    Box(Modifier.fillMaxWidth()) {
        SwitchPreference(
            title = title,
            checked = checked,
            onCheckedChange = onCheckedChange,
            // 覆写库默认的 16dp 上下内边距，尽量贴近日志页原来的行距（左右仍是 16dp，与设置页一致）
            insideMargin = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
        )
        // 库的 preference 行自带 clickable/ripple，会把触摸吞掉（实测套在外层的 clickable 收不到事件），
        // 所以压在它**上层**盖一层透明可点区域：只盖标题侧，右侧给开关留出 72dp，
        // 这样"点标题进日志、点开关只切开关"
        Box(
            Modifier
                .matchParentSize()
                .padding(end = 72.dp)
                .clickable(onClick = onClick)
                // 这层盖在库的 SwitchPreference 之上，miuix 0.9.4 的 semantics 合并会把下层的行标题吞掉
                // （无障碍树里读不到「森林记录」等标题），这里把标题补回语义
                .semantics { contentDescription = title }
        )
    }
}

/** 打开日志查看器(显示指定日志类型的全部条目) */
fun openLog(activity: MiuixMainActivity, logType: LogType) {
    try {
        activity.startActivity(
            Intent(activity, MiuixLogViewerActivity::class.java)
                .putExtra(LogType.EXTRA_LOG_TYPE, logType.name)
        )
    } catch (t: Throwable) {
        Log.printStackTrace(t)
    }
}

/** 配置页的一行账号：userId=null 表示默认配置，"global" 表示全局配置。 */
private data class AccountConfigItem(
    val userId: String?,
    val title: String,
    val summary: String?,
    val invalid: Boolean
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ConfigTab(activity: MiuixMainActivity) {
    val context = LocalContext.current
    val items = remember {
        // (userId, 标题, 副标题)：标题固定为「账号N」保证单行不换行，昵称/账号放副标题
        val list = ArrayList<AccountConfigItem>()
        list.add(AccountConfigItem(null, "默认", null, false))
        list.add(AccountConfigItem("global", "全局配置", "所有模块共用一份，账号切到全局模式时生效", false))
        val accountItems = ArrayList<AccountConfigItem>()
        try {
            val dir = FileUtil.CONFIG_DIRECTORY_FILE
            dir.listFiles()?.forEach { configDir ->
                if (configDir.isDirectory) {
                    val userId = configDir.name
                    UserIdMap.loadSelf(userId)
                    val userEntity = UserIdMap.get(userId)
                    val label = UserIdMap.getAccountLabel(userId) ?: userId
                    // 副标题优先显示「昵称:账号」；昵称缺失时只显示账号，不再出现字面 "null"
                    val summary = userEntity?.let { ue ->
                        ue.showName?.let { name -> "$name: ${ue.account}" } ?: (ue.account ?: userId)
                    } ?: userId
                    // 账号已退出/被支付宝删除：没有 self.json 或没有账号资料，标红提示删除
                    val invalid = userEntity == null
                            || userEntity.account.isNullOrEmpty()
                            || !FileUtil.getSelfIdFile(userId).exists()
                    accountItems.add(AccountConfigItem(userId, label, summary, invalid))
                }
            }
            // 按账号生成时间（即重排后的账号序号）排序展示
            accountItems.sortBy { UserIdMap.getAccountIndex(it.userId ?: "") }
        } catch (e: Exception) {
            Log.printStackTrace(e)
        }
        list.addAll(accountItems)
        list
    }

    Text(
        text = "配置",
        fontSize = 32.sp,
        fontWeight = FontWeight.Bold,
        color = MiuixTheme.colorScheme.onBackground,
        modifier = Modifier.padding(top = 8.dp, bottom = 12.dp)
    )

    SmallTitle(text = "配置管理")
    var deleteTarget by remember { mutableStateOf<String?>(null) }
    var deleteStage by remember { mutableStateOf(0) }
    CardColumn {
        items.forEach { item ->
            val userId = item.userId
            val rowColor = if (item.invalid) Color(0xFFD32F2F) else MiuixTheme.colorScheme.onBackground
            val subColor = if (item.invalid) Color(0xFFE57373) else MiuixTheme.colorScheme.onSurfaceVariantSummary
            Row(
                Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = {
                            if (userId == "global") {
                                AppConfig.setGlobalConfigMode("global", true)
                                AppConfig.save()
                            }
                            val intent = Intent(context, MiuixSettingsActivity::class.java)
                            if (userId != null) intent.putExtra("userId", userId)
                            context.startActivity(intent)
                        },
                        onLongClick = {
                            // 长按账号行删除配置（短按仍进入配置）
                            if (userId != null && userId != "global") {
                                deleteTarget = userId
                                deleteStage = 1
                            }
                        }
                    )
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Medium,
                        color = rowColor
                    )
                    item.summary?.let {
                        Text(
                            text = it,
                            style = MiuixTheme.textStyles.body2,
                            color = subColor
                        )
                    }
                    if (item.invalid) {
                        Text(
                            text = "账号可能已退出或不存在，长按可强制删除",
                            style = MiuixTheme.textStyles.body2,
                            color = subColor
                        )
                    }
                }
                Text(text = "›", fontSize = 20.sp, color = subColor)
            }
        }
    }
    if (deleteTarget != null && deleteStage == 1) {
        val target = deleteTarget!!
        android.app.AlertDialog.Builder(context)
            .setTitle("删除账号")
            .setMessage("删除该账号的配置、状态和备份？\n\n账号：$target\n\n请先强制停止支付宝；删除后下次登录会重新出现，并从默认配置开始。")
            .setPositiveButton("继续") { _, _ -> deleteStage = 2 }
            .setNegativeButton("取消") { _, _ -> deleteTarget = null; deleteStage = 0 }
            .show()
    }
    if (deleteTarget != null && deleteStage == 2) {
        val target = deleteTarget!!
        val invalid = items.firstOrNull { it.userId == target }?.invalid == true
        android.app.AlertDialog.Builder(context)
            .setTitle("再次确认")
            .setMessage(
                if (invalid)
                    "该账号已无法登录或已不存在，确认强制删除？\n\n账号：$target\n\n此操作不可撤销。"
                else
                    "确认删除账号「$target」的配置？\n\n此操作不可撤销；若支付宝仍在运行，建议先强制停止。"
            )
            .setPositiveButton("强制删除") { _, _ ->
                try {
                    // 强制删除：不再因支付宝在运行而拒绝，交由用户二次确认
                    if (FileUtil.deleteAccount(target)) {
                        ToastUtil.show(context, "已删除账号配置")
                        deleteTarget = null
                        deleteStage = 0
                        activity.recreate()
                    } else {
                        ToastUtil.show(context, "删除失败")
                    }
                } catch (t: Throwable) {
                    ToastUtil.show(context, "删除失败：" + t.message)
                }
            }
            .setNegativeButton("取消") { _, _ -> deleteTarget = null; deleteStage = 0 }
            .show()
    }
    Spacer(Modifier.height(16.dp))

    // 模块功能：全局配置（不分账号），与上面的「按账号配置」并列放在配置页更合理
    SmallTitle(text = "模块功能")
    CardColumn {
        // 这几项原先是「按账号」存在账号配置里，现改为全局配置 AppConfig（模块级，不分账号）
        var newRpc by remember { mutableStateOf(AppConfig.INSTANCE.newRpc ?: true) }
        BooleanSwitch("使用新接口", newRpc, summary = "最低支持 v10.3.96.8100") {
            AppConfig.INSTANCE.newRpc = it
            AppConfig.save()
            newRpc = it
            // 换接口要重挂 RPC bridge，必须让注入进程整体重启（只重载配置不够）
            activity.broadcastRestart()
        }
        var showToast by remember { mutableStateOf(AppConfig.INSTANCE.showToast ?: true) }
        BooleanSwitch("气泡提示", showToast) {
            AppConfig.INSTANCE.showToast = it
            AppConfig.save()
            showToast = it
            activity.broadcastReloadConfig()
        }
        // 气泡纵向偏移：一级界面没有整数控件，用 ArrowPreference 展开输入框，输入即保存
        var toastOffsetY by remember { mutableStateOf((AppConfig.INSTANCE.toastOffsetY ?: 0).toString()) }
        var offsetExpanded by remember { mutableStateOf(false) }
        ArrowPreference(
            title = "气泡纵向偏移",
            summary = if (toastOffsetY.isEmpty()) "0 px（正数向下）" else "$toastOffsetY px（正数向下）",
            onClick = { offsetExpanded = !offsetExpanded }
        )
        if (offsetExpanded) {
            top.yukonga.miuix.kmp.basic.TextField(
                value = toastOffsetY,
                onValueChange = { text ->
                    // 只接受整数（允许开头一个负号），改完立刻写回并让注入进程重载
                    val filtered = text.filterIndexed { index, c -> c.isDigit() || (c == '-' && index == 0) }
                    toastOffsetY = filtered
                    filtered.toIntOrNull()?.let { value ->
                        AppConfig.INSTANCE.toastOffsetY = value
                        AppConfig.save()
                        activity.broadcastReloadConfig()
                    }
                },
                // 不要 label：它会作为浮动小标题显示在输入框内部（与上方行标题重复）；单位说明放到上面的 summary 里
                label = "",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
        // 任务线程数：0=自动；超过 2 提示易异常
        var taskThreadCount by remember { mutableStateOf((AppConfig.INSTANCE.getTaskThreadCount() ?: 0).toString()) }
        var threadExpanded by remember { mutableStateOf(false) }
        ArrowPreference(
            title = "任务线程数",
            summary = when {
                taskThreadCount.toIntOrNull() == null || taskThreadCount.toInt() <= 0 -> "自动（按模型数）"
                taskThreadCount.toInt() > 2 -> "核心 $taskThreadCount，最大 ${taskThreadCount.toInt() * 3}；设置过多容易异常哟~"
                else -> "核心 $taskThreadCount，最大 ${taskThreadCount.toInt() * 3}"
            },
            onClick = { threadExpanded = !threadExpanded }
        )
        if (threadExpanded) {
            top.yukonga.miuix.kmp.basic.TextField(
                value = taskThreadCount,
                onValueChange = { text ->
                    val filtered = text.filter { it.isDigit() }.take(2)
                    taskThreadCount = filtered
                    filtered.toIntOrNull()?.let { value ->
                        if (value in 1..16) {
                            AppConfig.INSTANCE.setTaskThreadCount(value)
                            AppConfig.save()
                            activity.broadcastReloadConfig()
                        }
                    }
                },
                label = "",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
        var enableOnGoing by remember { mutableStateOf(AppConfig.INSTANCE.enableOnGoing ?: false) }
        BooleanSwitch("开启状态栏禁删", enableOnGoing) {
            AppConfig.INSTANCE.enableOnGoing = it
            AppConfig.save()
            enableOnGoing = it
            activity.broadcastReloadConfig()
        }
        var closeCaptchaDialog by remember { mutableStateOf(AppConfig.INSTANCE.closeCaptchaDialog ?: true) }
        BooleanSwitch("屏蔽部分弹窗", closeCaptchaDialog) {
            AppConfig.INSTANCE.closeCaptchaDialog = it
            AppConfig.save()
            closeCaptchaDialog = it
            activity.broadcastReloadConfig()
        }
        var gameAutoCapture by remember { mutableStateOf(AppConfig.INSTANCE.gameAutoCapture ?: true) }
        BooleanSwitch("开启抓包（含小程序数据）", gameAutoCapture, summary = "抓取支付宝小程序/小游戏网络请求与响应；关闭后不安装抓包 hook") {
            AppConfig.INSTANCE.gameAutoCapture = it
            if (!it) AppConfig.INSTANCE.gameCaptureActive = false
            AppConfig.save()
            gameAutoCapture = it
            activity.broadcastReloadConfig()
        }
        var gameCaptureActive by remember { mutableStateOf(AppConfig.INSTANCE.gameCaptureActive ?: false) }
        BooleanSwitch("抓包重点监控（手动开始/停止）", gameCaptureActive,
            summary = "开启后去支付宝里重点操作小程序，模块额外记录该时段请求") {
            AppConfig.INSTANCE.gameCaptureActive = it
            AppConfig.save()
            gameCaptureActive = it
            activity.broadcastReloadConfig()
        }
    }
    Spacer(Modifier.height(16.dp))
}

@Composable
fun SettingsTab(activity: MiuixMainActivity) {
    val context = LocalContext.current

    Text(
        text = "设置",
        fontSize = 32.sp,
        fontWeight = FontWeight.Bold,
        color = MiuixTheme.colorScheme.onBackground,
        modifier = Modifier.padding(top = 8.dp, bottom = 12.dp)
    )

    SmallTitle(text = "功能设置")
    CardColumn {
        ArrowPreference(
            title = "皮肤设置",
            summary = "樱粉主题、主题色、玻璃质感与全局外观",
            onClick = { context.startActivity(Intent(context, MiuixSkinActivity::class.java)) }
        )
        ArrowPreference(
            title = "好友统计",
            onClick = { context.startActivity(Intent(context, MiuixFriendStatsActivity::class.java)) }
        )
        ArrowPreference(
            title = "扩展功能",
            onClick = { context.startActivity(Intent(context, MiuixExtensionsActivity::class.java)) }
        )
    }
    Spacer(Modifier.height(16.dp))

    SmallTitle(text = "系统设置")
    CardColumn {
        // 文件权限申请引导
        val hasFilePerm = activity.hasPermission
        if (!hasFilePerm) {
            ArrowPreference(
                title = "申请文件权限",
                summary = "模块需要文件权限才能正常运行",
                onClick = {
                    try {
                        PermissionUtil.checkOrRequestFilePermissions(activity)
                        activity.hasRequestedPermission = true
                    } catch (e: Exception) {
                        ToastUtil.show(context, "申请权限失败")
                    }
                }
            )
        }
        var iconHidden by remember { mutableStateOf(activity.isIconHidden()) }
        BooleanSwitch("隐藏图标", iconHidden) {
            activity.toggleHideIcon()
            iconHidden = activity.isIconHidden()
        }
        var logViewByRun by remember { mutableStateOf(AppConfig.INSTANCE.logViewByRun ?: false) }
        BooleanSwitch("日志查看方式切换", logViewByRun) {
            AppConfig.INSTANCE.logViewByRun = it
            AppConfig.save()
            logViewByRun = it
        }
        var darkMode by remember { mutableStateOf(AppConfig.INSTANCE.darkMode ?: false) }
        BooleanSwitch("深色模式", darkMode) {
            AppConfig.INSTANCE.darkMode = it
            AppConfig.save()
            darkMode = it
            activity.recreate()
        }
        var followSystem by remember { mutableStateOf(AppConfig.INSTANCE.followSystem ?: true) }
        BooleanSwitch("跟随系统设置", followSystem) {
            AppConfig.INSTANCE.followSystem = it
            AppConfig.save()
            followSystem = it
            activity.recreate()
        }
        var batteryPerm by remember { mutableStateOf(AppConfig.INSTANCE.batteryPerm ?: true) }
        BooleanSwitch("为支付宝申请后台运行权限", batteryPerm) {
            AppConfig.INSTANCE.batteryPerm = it
            AppConfig.save()
            batteryPerm = it
        }
        if (batteryPerm) {
            val hasPerm = try {
                val pm = context.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
                pm?.isIgnoringBatteryOptimizations("com.eg.android.AlipayGphone") == true
            } catch (e: Exception) {
                false
            }
            if (!hasPerm) {
                ArrowPreference(
                    title = "立即申请权限",
                    onClick = {
                        try {
                            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                data = Uri.parse("package:" + "com.eg.android.AlipayGphone")
                            }
                            context.startActivity(intent)
                        } catch (e: Exception) {
                            ToastUtil.show(context, "申请权限失败")
                        }
                    }
                )
            }
        }
    }
    Spacer(Modifier.height(16.dp))

    SmallTitle(text = "关于")
    CardColumn {
        ArrowPreference(
            title = "关于应用",
            onClick = { context.startActivity(Intent(context, MiuixAboutActivity::class.java)) }
        )
    }
    Spacer(Modifier.height(16.dp))

}

@Composable
fun BooleanSwitch(title: String, checked: Boolean, summary: String? = null, onCheckedChange: (Boolean) -> Unit) {
    SwitchPreference(
        title = title,
        summary = summary,
        checked = checked,
        onCheckedChange = onCheckedChange
    )
}

@Composable
fun CardColumn(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val radius = AppSkinTheme.cornerRadius()
    val shape = RoundedCornerShape(radius)
    Card(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = 4.dp,
                shape = shape,
                clip = false,
                ambientColor = MiuixTheme.colorScheme.primary.copy(alpha = 0.08f),
                spotColor = MiuixTheme.colorScheme.primary.copy(alpha = 0.08f)
            )
            .border(1.dp, MiuixTheme.colorScheme.outline, shape),
        cornerRadius = radius,
        colors = CardDefaults.defaultColors(
            color = MiuixTheme.colorScheme.surfaceContainer,
            contentColor = MiuixTheme.colorScheme.onSurfaceContainer
        )
    ) {
        content()
    }
}

private const val ALIPAY_PACKAGE = "com.eg.android.AlipayGphone"

/**
 * 重启支付宝（参考 Xradiant）。
 *
 * 旧实现是「发 restart 广播让模块重载 + 拉起界面」，广播重载不彻底，且内嵌运行时用
 * AlarmManager 自己拉起，本质是「杀当前进程」而非「清空支付宝后台」。
 *
 * 现在改为：直接用 root 强制结束支付宝（am force-stop，连同后台任务栈一起清掉），
 * 稍等杀干净后再重新启动。整条「force-stop → sleep → start」链路放在 root shell 里
 * 独立执行，模块内嵌在支付宝进程里时，本进程被 force-stop 杀掉也不影响后续拉起。
 */
private fun restartAlipay(context: Context) {
    val app = context.applicationContext
    if (!isAlipayInstalled(app.packageManager)) {
        ToastUtil.show(context, "未安装支付宝")
        return
    }
    val launch = resolveAlipayLaunchIntent(app)
    val component = launch?.component?.flattenToString()
        ?: "$ALIPAY_PACKAGE/com.eg.android.AlipayGphone.AlipayLogin"
    ToastUtil.show(context, "正在重启支付宝…")
    // 探测 root / 执行命令可能等待授权或耗时，放到子线程，避免卡住 UI 或看起来「点了没反应」
    Thread({
        val hasRoot = isRootAvailable()
        val ok = if (hasRoot && forceStopAndStart(component)) {
            Log.i("重启支付宝", "已通过 root 强制重启支付宝")
            true
        } else {
            Log.i("重启支付宝", "未获得可用 root，改用模块重载 + 拉起支付宝")
            restartWithoutRoot(app)
        }
        Handler(Looper.getMainLooper()).post {
            ToastUtil.show(
                context,
                when {
                    !ok -> "重启失败，请手动打开支付宝"
                    hasRoot -> "正在强制重启支付宝…"
                    else -> "已通过模块重载重启支付宝（未 root）"
                }
            )
        }
    }, "Sesame-RestartAlipay").start()
}

/**
 * 通过 root 强制结束支付宝并在 1.5 秒后重新拉起。
 *
 * 只尝试真正的 root shell；不再用 `sh -c` 兜底（普通 App UID 执行 am force-stop 会静默失败，
 * 之前却返回 true，导致未 root 设备上提示成功但实际什么都不发生）。
 * 命令整条在 root shell 里执行：root shell 不属于支付宝 UID，force-stop 支付宝时不会被杀。
 */
private fun forceStopAndStart(component: String): Boolean {
    val cmd = "am force-stop $ALIPAY_PACKAGE >/dev/null 2>&1; " +
            "sleep 1.5; " +
            "am start -n $component >/dev/null 2>&1"
    for (bin in rootShellCandidates()) {
        try {
            val p = Runtime.getRuntime().exec(arrayOf(bin, "-c", cmd))
            try {
                p.outputStream.close()
            } catch (_: Throwable) {
            }
            val finished = p.waitFor(8, java.util.concurrent.TimeUnit.SECONDS)
            if (!finished) {
                try {
                    p.destroy()
                } catch (_: Throwable) {
                }
                Log.i("重启支付宝", "$bin 执行超时，继续尝试下一种方式")
                continue
            }
            val code = p.exitValue()
            Log.i("重启支付宝", "$bin 执行结束 exit=$code")
            if (code == 0) {
                return true
            }
        } catch (t: Throwable) {
            Log.i("重启支付宝", "$bin 执行失败：${t.message}")
        }
    }
    return false
}

/**
 * 未 root 兜底：发 restart 广播让注入进程整体重载，再把支付宝拉到前台。
 * 这样按钮在小米 10 等未授权 root 的设备上也会真正执行，而不是静默失败。
 */
private fun restartWithoutRoot(app: Context): Boolean {
    try {
        app.sendBroadcast(
            Intent("com.eg.android.AlipayGphone.lovesky.restart").setPackage(ALIPAY_PACKAGE)
        )
    } catch (t: Throwable) {
        Log.i("重启支付宝", "发送模块重载广播失败：${t.message}")
    }
    try {
        Thread.sleep(600)
    } catch (_: InterruptedException) {
    }
    return try {
        val launch = resolveAlipayLaunchIntent(app) ?: return false
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        app.startActivity(launch)
        Log.i("重启支付宝", "已发送模块重载广播并拉起支付宝")
        true
    } catch (t: Throwable) {
        Log.i("重启支付宝", "拉起支付宝失败：${t.message}")
        false
    }
}

private fun rootShellCandidates(): List<String> =
    listOf("/system/bin/su", "su", "/debug_ramdisk/su", "/sbin/su", "/data/adb/ksu/bin/su")

/** 同步探测 root 是否可用（带 3 秒超时），逐个尝试常见 su 路径。 */
private fun isRootAvailable(): Boolean {
    for (bin in rootShellCandidates()) {
        try {
            val p = Runtime.getRuntime().exec(arrayOf(bin, "-c", "id"))
            try {
                p.outputStream.close()
            } catch (_: Throwable) {
            }
            if (!p.waitFor(3, java.util.concurrent.TimeUnit.SECONDS)) {
                try {
                    p.destroy()
                } catch (_: Throwable) {
                }
                continue
            }
            val text = p.inputStream.bufferedReader().use { it.readText() }
            val err = p.errorStream.bufferedReader().use { it.readText() }
            Log.i("重启支付宝", "root 探测 $bin exit=${p.exitValue()} out=${text.trim()} err=${err.trim()}")
            if (p.exitValue() == 0 && text.contains("uid=0")) {
                return true
            }
        } catch (t: Throwable) {
            Log.i("重启支付宝", "root 探测异常 $bin: ${t.message}")
        }
    }
    return false
}

/** 取启动入口：launcher intent → MAIN/LAUNCHER 查询 → 直接指定登录 Activity。 */
private fun resolveAlipayLaunchIntent(context: Context): Intent? {
    val pm = context.packageManager
    pm.getLaunchIntentForPackage(ALIPAY_PACKAGE)?.let {
        return it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val probe = Intent(Intent.ACTION_MAIN)
        .addCategory(Intent.CATEGORY_LAUNCHER)
        .setPackage(ALIPAY_PACKAGE)
    val resolved = pm.queryIntentActivities(probe, 0)
    if (resolved.isNotEmpty()) {
        val info = resolved[0].activityInfo
        return Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(ComponentName(info.packageName, info.name))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val login = Intent()
        .setComponent(ComponentName(ALIPAY_PACKAGE, "com.eg.android.AlipayGphone.AlipayLogin"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return if (pm.resolveActivity(login, 0) != null) login else null
}

private fun isAlipayInstalled(pm: PackageManager): Boolean {
    return try {
        pm.getPackageInfo(ALIPAY_PACKAGE, 0)
        true
    } catch (_: Throwable) {
        false
    }
}

