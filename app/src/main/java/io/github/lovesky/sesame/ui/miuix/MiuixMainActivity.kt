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
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import kotlin.math.abs
import kotlin.math.roundToInt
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
            sendBroadcast(Intent("com.eg.android.AlipayGphone.lovesky.status").addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES))
        } catch (th: Throwable) {
            Log.i("view sendBroadcast status err:")
            Log.printStackTrace(th)
        }
    }

    /** 向支付宝进程查询本模块注入状态（不弹 Toast），由 titleRunner 周期性调用 */
    fun sendQueryBroadcast() {
        try {
            sendBroadcast(Intent("com.eg.android.AlipayGphone.lovesky.status").addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES))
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
            sendBroadcast(Intent("com.eg.android.AlipayGphone.lovesky.restart").addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES))
        } catch (t: Throwable) {
            Log.printStackTrace(t)
        }
    }

    fun broadcastReloadConfig() {
        try {
            sendBroadcast(Intent("com.eg.android.AlipayGphone.lovesky.reloadConfig").addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES))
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
    var selectedTab by remember { mutableIntStateOf(0) }
    // 每个 Tab 独立记忆滚动位置，切换页面后不会串位
    val tabScrollStates = remember { List(4) { ScrollState(0) } }

    // 导航栏直接浮在内容之上（不在 Scaffold bottomBar 中占位），卡片可从其下方穿过
    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = MiuixTheme.colorScheme.background
        ) { padding ->
            AnimatedContent(
                targetState = selectedTab,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                transitionSpec = {
                    val forward = targetState > initialState
                    val enterOffset: (Int) -> Int = { width ->
                        if (forward) (width * 0.16f).toInt() else -(width * 0.16f).toInt()
                    }
                    val exitOffset: (Int) -> Int = { width ->
                        if (forward) -(width * 0.10f).toInt() else (width * 0.10f).toInt()
                    }
                    (
                        slideInHorizontally(
                            animationSpec = tween(380, easing = FastOutSlowInEasing),
                            initialOffsetX = enterOffset
                        ) +
                            fadeIn(animationSpec = tween(260, delayMillis = 30)) +
                            scaleIn(
                                initialScale = 0.97f,
                                animationSpec = tween(380, easing = FastOutSlowInEasing)
                            )
                        ).togetherWith(
                        slideOutHorizontally(
                            animationSpec = tween(300, easing = FastOutLinearInEasing),
                            targetOffsetX = exitOffset
                        ) +
                            fadeOut(animationSpec = tween(190)) +
                            scaleOut(
                                targetScale = 0.985f,
                                animationSpec = tween(300, easing = FastOutSlowInEasing)
                            )
                    ).using(SizeTransform(clip = false))
                },
                label = "main-tab"
            ) { tab ->
                LiquidScrollHost(tabScrollStates[tab]) {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .verticalScroll(tabScrollStates[tab])
                            .padding(horizontal = 16.dp)
                            // 底部留出悬浮导航栏高度，滚动到底时最后一张卡片可完整露出
                            .padding(top = 12.dp, bottom = 110.dp)
                    ) {
                        when (tab) {
                            0 -> HomeTab(activity)
                            1 -> LogsTab(activity)
                            2 -> ConfigTab(activity)
                            3 -> SettingsTab(activity)
                        }
                    }
                }
            }
        }
        FloatingGlassNavigationBar(
            selectedTab = selectedTab,
            onSelect = { index ->
                selectedTab = index
                // 切回首页时刷新数据统计，避免停留在旧值
                if (index == 0) activity.refreshStatistics()
            },
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

/**
 * 滚动液态宿主：监听列表滚动速度并产出 0~1 的液态强度，
 * 卡片在绘制阶段读取该强度做放大/拉长回弹，停止滚动后弹性回落。
 */
@Composable
private fun LiquidScrollHost(scrollState: ScrollState, content: @Composable () -> Unit) {
    val liquid = remember { Animatable(0f) }
    LaunchedEffect(scrollState) {
        var lastValue = scrollState.value
        var lastNanos = 0L
        snapshotFlow { scrollState.value to scrollState.isScrollInProgress }.collect { pair ->
            val value = pair.first
            val scrolling = pair.second
            val now = System.nanoTime()
            if (!scrolling) {
                lastValue = value
                lastNanos = 0L
                launch {
                    liquid.animateTo(0f, spring(dampingRatio = 0.60f, stiffness = 300f))
                }
            } else {
                if (lastNanos != 0L) {
                    val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0.008f, 0.050f)
                    val velocity = abs(value - lastValue) / dt
                    val target = (velocity / 2600f).coerceIn(0f, 1f)
                    launch {
                        liquid.animateTo(
                            targetValue = target,
                            animationSpec = spring(dampingRatio = 0.55f, stiffness = 620f)
                        )
                    }
                }
                lastValue = value
                lastNanos = now
            }
        }
    }
    CompositionLocalProvider(LocalCardLiquid provides liquid.asState()) {
        content()
    }
}

private data class LiquidNavItem(val label: String, val iconType: Int)

private val liquidNavItems = listOf(
    LiquidNavItem("首页", 0),
    LiquidNavItem("日志", 1),
    LiquidNavItem("配置", 2),
    LiquidNavItem("设置", 3)
)

/**
 * 卡通风格底部导航图标：圆润粗线条 + 双色填充 + 高光/小星点。
 * 0=小房子 1=日记本 2=调节滑块 3=卡通齿轮/小花。
 */
@Composable
private fun CartoonNavIcon(type: Int, tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val paper = Color.White.copy(alpha = 0.88f)
        val soft = tint.copy(alpha = 0.30f)
        when (type) {
            0 -> {
                // 烟囱
                drawRoundRect(
                    color = tint.copy(alpha = 0.88f),
                    topLeft = Offset(w * 0.66f, h * 0.12f),
                    size = Size(w * 0.14f, h * 0.22f),
                    cornerRadius = CornerRadius(w * 0.06f, w * 0.06f)
                )
                // 圆角屋顶
                val roof = Path().apply {
                    moveTo(w * 0.50f, h * 0.07f)
                    lineTo(w * 0.95f, h * 0.44f)
                    quadraticTo(w * 0.98f, h * 0.56f, w * 0.84f, h * 0.56f)
                    lineTo(w * 0.16f, h * 0.56f)
                    quadraticTo(w * 0.02f, h * 0.56f, w * 0.05f, h * 0.44f)
                    close()
                }
                drawPath(roof, tint)
                drawLine(
                    color = Color.White.copy(alpha = 0.60f),
                    start = Offset(w * 0.27f, h * 0.33f),
                    end = Offset(w * 0.45f, h * 0.17f),
                    strokeWidth = w * 0.075f,
                    cap = StrokeCap.Round
                )
                // 圆润屋身
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.19f, h * 0.47f),
                    size = Size(w * 0.62f, h * 0.45f),
                    cornerRadius = CornerRadius(w * 0.14f, w * 0.14f)
                )
                // 小门
                drawRoundRect(
                    color = paper,
                    topLeft = Offset(w * 0.40f, h * 0.62f),
                    size = Size(w * 0.20f, h * 0.30f),
                    cornerRadius = CornerRadius(w * 0.10f, w * 0.10f)
                )
                drawCircle(color = tint, radius = w * 0.032f, center = Offset(w * 0.55f, h * 0.78f))
                drawCircle(
                    color = Color.White.copy(alpha = 0.40f),
                    radius = w * 0.05f,
                    center = Offset(w * 0.27f, h * 0.57f)
                )
                drawSparkle(Offset(w * 0.80f, h * 0.16f), w * 0.08f, tint.copy(alpha = 0.65f))
            }
            1 -> {
                // 日记本
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.21f, h * 0.08f),
                    size = Size(w * 0.62f, h * 0.84f),
                    cornerRadius = CornerRadius(w * 0.15f, w * 0.15f)
                )
                // 书脊浅色条
                drawRoundRect(
                    color = paper.copy(alpha = 0.50f),
                    topLeft = Offset(w * 0.21f, h * 0.08f),
                    size = Size(w * 0.15f, h * 0.84f),
                    cornerRadius = CornerRadius(w * 0.075f, w * 0.075f)
                )
                // 活页环
                repeat(3) { i ->
                    val y = h * (0.27f + i * 0.23f)
                    drawRoundRect(
                        color = paper,
                        topLeft = Offset(w * 0.12f, y - h * 0.035f),
                        size = Size(w * 0.21f, h * 0.07f),
                        cornerRadius = CornerRadius(h * 0.05f, h * 0.05f)
                    )
                }
                // 文字线
                drawLine(paper, Offset(w * 0.47f, h * 0.38f), Offset(w * 0.72f, h * 0.38f), w * 0.075f, StrokeCap.Round)
                drawLine(paper, Offset(w * 0.47f, h * 0.58f), Offset(w * 0.65f, h * 0.58f), w * 0.075f, StrokeCap.Round)
                // 星星书签与高光
                drawSparkle(Offset(w * 0.69f, h * 0.74f), w * 0.10f, paper)
                drawCircle(
                    color = Color.White.copy(alpha = 0.42f),
                    radius = w * 0.045f,
                    center = Offset(w * 0.69f, h * 0.18f)
                )
            }
            2 -> {
                // 两条圆润滑轨
                drawRoundRect(
                    color = soft,
                    topLeft = Offset(w * 0.08f, h * 0.21f),
                    size = Size(w * 0.84f, h * 0.17f),
                    cornerRadius = CornerRadius(h * 0.10f, h * 0.10f)
                )
                drawRoundRect(
                    color = soft,
                    topLeft = Offset(w * 0.08f, h * 0.62f),
                    size = Size(w * 0.84f, h * 0.17f),
                    cornerRadius = CornerRadius(h * 0.10f, h * 0.10f)
                )
                // 两个立体小旋钮
                drawCircle(color = tint, radius = w * 0.17f, center = Offset(w * 0.68f, h * 0.295f))
                drawCircle(
                    color = Color.White.copy(alpha = 0.62f),
                    radius = w * 0.175f,
                    center = Offset(w * 0.68f, h * 0.295f),
                    style = Stroke(width = w * 0.065f)
                )
                drawCircle(color = tint, radius = w * 0.17f, center = Offset(w * 0.34f, h * 0.705f))
                drawCircle(
                    color = Color.White.copy(alpha = 0.62f),
                    radius = w * 0.175f,
                    center = Offset(w * 0.34f, h * 0.705f),
                    style = Stroke(width = w * 0.065f)
                )
                drawCircle(paper, w * 0.055f, Offset(w * 0.63f, h * 0.245f))
                drawCircle(paper, w * 0.055f, Offset(w * 0.29f, h * 0.655f))
                drawSparkle(Offset(w * 0.80f, h * 0.48f), w * 0.075f, tint.copy(alpha = 0.72f))
            }
            else -> {
                // 卡通花朵齿轮
                val center = Offset(w / 2f, h / 2f)
                repeat(8) { i ->
                    withTransform({ rotate(i * 45f, pivot = center) }) {
                        drawRoundRect(
                            color = tint,
                            topLeft = Offset(center.x - w * 0.075f, center.y - h * 0.47f),
                            size = Size(w * 0.15f, h * 0.29f),
                            cornerRadius = CornerRadius(w * 0.075f, w * 0.075f)
                        )
                    }
                }
                drawCircle(color = tint, radius = w * 0.35f, center = center)
                drawCircle(color = paper, radius = w * 0.16f, center = center)
                drawCircle(color = tint.copy(alpha = 0.55f), radius = w * 0.085f, center = center)
                drawCircle(
                    color = Color.White.copy(alpha = 0.42f),
                    radius = w * 0.10f,
                    center = Offset(center.x - w * 0.17f, center.y - h * 0.18f)
                )
            }
        }
    }
}

/**
 * 悬浮液态毛玻璃底部导航：
 * - 胶囊指示器跟手左右滑动并带液体拉伸回弹；
 * - 按住不放即可左右拖动，松手吸附到最近的按钮；
 * - 图标与文字颜色随指示器位置连续过渡。
 */
@Composable
private fun FloatingGlassNavigationBar(
    selectedTab: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val items = liquidNavItems
    val shape = remember { RoundedCornerShape(percent = 50) }
    val accent = MiuixTheme.colorScheme.primary
    val dark = AppSkinTheme.isDark()
    val palette = AppSkinTheme.palette(dark)
    val scope = rememberCoroutineScope()
    val currentOnSelect by rememberUpdatedState(onSelect)

    val indicator = remember { Animatable(selectedTab.toFloat(), visibilityThreshold = 0.0005f) }
    var dragActive by remember { mutableStateOf(false) }
    var dragPos by remember { mutableFloatStateOf(selectedTab.toFloat()) }
    var dragStretch by remember { mutableFloatStateOf(0f) }
    var dragDir by remember { mutableFloatStateOf(0f) }
    var pressedIndex by remember { mutableIntStateOf(-1) }

    LaunchedEffect(selectedTab, dragActive) {
        if (!dragActive) {
            indicator.animateTo(
                targetValue = selectedTab.toFloat(),
                animationSpec = spring(dampingRatio = 0.60f, stiffness = 340f)
            )
        }
    }

    val shownPos = if (dragActive) dragPos else indicator.value
    val stretch = if (dragActive) {
        dragStretch
    } else {
        (abs(indicator.velocity) * 0.017f).coerceIn(0f, 0.21f)
    }
    // 滑动方向：-1 往左，+1 往右，用于前缘水滴膨胀高光
    val lead = if (dragActive) {
        dragDir
    } else {
        (indicator.velocity / 10f).coerceIn(-1f, 1f)
    }
    // 按压或拖动时指示器整体适当放大，形成明显的水滴膨胀感（参考视频中的大玻璃气泡）
    val pressedAny = pressedIndex >= 0 || dragActive
    val indicatorZoom by animateFloatAsState(
        targetValue = if (pressedAny) 1.10f else 1f,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = 520f),
        label = "indicator-zoom"
    )
    val motionZoom = if (!dragActive) {
        (abs(indicator.velocity) * 0.0045f).coerceIn(0f, 0.05f)
    } else 0f

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        // 胶囊底部的柔和色晕，让导航栏像悬浮在底纹之上
        Box(
            modifier = Modifier
                .matchParentSize()
                .padding(horizontal = 10.dp, vertical = 8.dp)
                .drawBehind {
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            listOf(
                                accent.copy(alpha = 0f),
                                accent.copy(alpha = 0.10f),
                                Color.Black.copy(alpha = 0.07f)
                            )
                        ),
                        cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
                    )
                }
        )
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .floatGlass(
                    shape = shape,
                    strong = false,
                    elevation = 28.dp,
                    tint = accent,
                    borderAlpha = 1.15f,
                    decorate = false
                )
                .padding(6.dp)
                .pointerInput(items.size) {
                    val lastIndex = items.size - 1
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val widthPx = size.width.toFloat()
                        val itemWidthPx = widthPx / items.size
                        val downX = down.position.x
                        val downIndex = (downX / itemWidthPx).toInt().coerceIn(0, lastIndex)
                        pressedIndex = downIndex
                        var dragging = false
                        var startPos = 0f
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                pressedIndex = -1
                                if (!dragging) {
                                    currentOnSelect(downIndex)
                                } else {
                                    val target = dragPos.roundToInt().coerceIn(0, lastIndex)
                                    val releasePos = dragPos
                                    dragStretch = 0f
                                    dragDir = 0f
                                    scope.launch {
                                        indicator.snapTo(releasePos)
                                        dragActive = false
                                        currentOnSelect(target)
                                    }
                                }
                                break
                            }
                            val x = change.position.x
                            if (!dragging) {
                                if (abs(x - downX) > viewConfiguration.touchSlop) {
                                    dragging = true
                                    startPos = indicator.value
                                    dragPos = startPos
                                    dragActive = true
                                    dragStretch = 0f
                                    dragDir = 0f
                                    pressedIndex = -1
                                    change.consume()
                                }
                            } else {
                                val raw = (startPos + (x - downX) / itemWidthPx)
                                    .coerceIn(0f, lastIndex.toFloat())
                                val delta = raw - dragPos
                                dragStretch = (dragStretch * 0.50f + abs(delta) * 4.6f)
                                    .coerceIn(0f, 0.24f)
                                // 记录拖动方向，前缘光斑/拉伸像视频里的液态气泡一样指向运动方向
                                val dir = if (delta > 0.0005f) 1f else if (delta < -0.0005f) -1f else dragDir
                                dragDir = dragDir * 0.55f + dir * 0.45f
                                dragPos = raw
                                change.consume()
                            }
                        }
                    }
                }
        ) {
            val itemWidth = maxWidth / items.size
            val itemWidthPx = with(LocalDensity.current) { itemWidth.toPx() }
            // 参考视频：指示器是略小于按钮宽度的圆润玻璃气泡，按压/拖动时放大并拉伸
            val bubbleWidth = itemWidth * 0.80f
            val bubbleWidthPx = with(LocalDensity.current) { bubbleWidth.toPx() }
            val bubbleInsetPx = (itemWidthPx - bubbleWidthPx) / 2f

            // 液态玻璃气泡指示器：速度拉伸、前缘膨胀高光、白亮玻璃边与柔和外发光
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        val zoom = indicatorZoom + motionZoom
                        // 往运动方向轻微前倾，配合横向拉伸形成液态前缘
                        translationX = itemWidthPx * shownPos + bubbleInsetPx + lead * stretch * itemWidthPx * 0.16f
                        scaleX = (1f + stretch * 1.45f) * zoom
                        scaleY = (1f - stretch * 0.30f) * zoom
                    }
                    .width(bubbleWidth)
                    .height(54.dp)
                    .shadow(
                        elevation = 14.dp,
                        shape = shape,
                        clip = false,
                        ambientColor = accent.copy(alpha = if (dark) 0.52f else 0.40f),
                        spotColor = accent.copy(alpha = if (dark) 0.42f else 0.30f)
                    )
                    .clip(shape)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                if (dark) Color(0xFF634660).copy(alpha = 0.84f)
                                else Color.White.copy(alpha = 0.92f),
                                accent.copy(alpha = if (dark) 0.34f else 0.24f),
                                accent.copy(alpha = if (dark) 0.22f else 0.16f)
                            )
                        )
                    )
                    .border(
                        width = 1.35.dp,
                        brush = Brush.linearGradient(
                            listOf(
                                Color.White.copy(alpha = if (dark) 0.42f else 1f),
                                Color.White.copy(alpha = if (dark) 0.18f else 0.58f),
                                accent.copy(alpha = 0.42f),
                                Color.White.copy(alpha = if (dark) 0.16f else 0.52f)
                            )
                        ),
                        shape = shape
                    )
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    // 顶部水润高光
                    drawOval(
                        color = Color.White.copy(alpha = if (dark) 0.18f else 0.66f),
                        topLeft = Offset(size.width * 0.15f, size.height * 0.08f),
                        size = Size(size.width * 0.70f, size.height * 0.25f)
                    )
                    // 底部折射光边
                    drawOval(
                        brush = Brush.verticalGradient(
                            listOf(
                                Color.Transparent,
                                accent.copy(alpha = if (dark) 0.18f else 0.16f),
                                Color.White.copy(alpha = if (dark) 0.08f else 0.22f)
                            )
                        ),
                        topLeft = Offset(size.width * 0.12f, size.height * 0.64f),
                        size = Size(size.width * 0.76f, size.height * 0.30f)
                    )
                    // 内侧白亮玻璃描边（气泡边缘的透亮感）
                    val rim = 1.4.dp.toPx()
                    drawRoundRect(
                        color = Color.White.copy(alpha = if (dark) 0.24f else 0.58f),
                        topLeft = Offset(rim * 0.5f, rim * 0.5f),
                        size = Size(size.width - rim, size.height - rim),
                        cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                        style = Stroke(width = rim)
                    )
                    // 滑动时前缘膨胀的液态高光球（就像参考视频中拖出的气泡前端）
                    val leadStrength = (stretch / 0.24f).coerceIn(0f, 1f)
                    if (leadStrength > 0.03f) {
                        val edgeX = if (lead >= 0f) size.width * 0.86f else size.width * 0.14f
                        val edgeCenter = Offset(edgeX, size.height * 0.50f)
                        val edgeR = size.height * 0.62f
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = (if (dark) 0.34f else 0.58f) * leadStrength),
                                    accent.copy(alpha = 0.20f * leadStrength),
                                    Color.Transparent
                                ),
                                center = edgeCenter,
                                radius = edgeR
                            ),
                            radius = edgeR,
                            center = edgeCenter
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEachIndexed { index, item ->
                    val distance = abs(index - shownPos).coerceIn(0f, 1f)
                    val weight = 1f - distance
                    val smooth = weight * weight * (3f - 2f * weight)
                    val contentColor = lerp(
                        MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        MiuixTheme.colorScheme.primary,
                        smooth
                    )
                    val iconScale = 1f + 0.14f * smooth
                    val pressScale by animateFloatAsState(
                        targetValue = if (pressedIndex == index) 0.80f else 1f,
                        animationSpec = spring(dampingRatio = 0.46f, stiffness = 680f),
                        label = "nav-press"
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .graphicsLayer {
                                scaleX = pressScale
                                scaleY = pressScale
                            }
                            .semantics(mergeDescendants = true) {
                                contentDescription = item.label
                                role = Role.Tab
                                selected = selectedTab == index
                                onClick(label = "切换到" + item.label) {
                                    currentOnSelect(index)
                                    true
                                }
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        CartoonNavIcon(
                            type = item.iconType,
                            tint = contentColor,
                            modifier = Modifier
                                .size(25.dp)
                                .graphicsLayer {
                                    scaleX = iconScale
                                    scaleY = iconScale
                                }
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = item.label,
                            fontSize = 11.sp,
                            fontWeight = if (smooth > 0.55f) FontWeight.Bold else FontWeight.Medium,
                            color = contentColor
                        )
                    }
                }
            }
        }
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
                .shadow(
                    elevation = 10.dp,
                    shape = CircleShape,
                    clip = false,
                    ambientColor = MiuixTheme.colorScheme.primary.copy(alpha = 0.24f),
                    spotColor = MiuixTheme.colorScheme.primary.copy(alpha = 0.20f)
                )
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            if (AppSkinTheme.isDark()) Color(0xFF4A3648).copy(alpha = 0.86f)
                            else Color.White.copy(alpha = 0.86f),
                            MiuixTheme.colorScheme.primary.copy(alpha = 0.16f)
                        )
                    ),
                    CircleShape
                )
                .border(
                    1.1.dp,
                    Brush.linearGradient(
                        listOf(
                            Color.White.copy(alpha = if (AppSkinTheme.isDark()) 0.34f else 0.95f),
                            MiuixTheme.colorScheme.primary.copy(alpha = 0.35f),
                            Color.White.copy(alpha = if (AppSkinTheme.isDark()) 0.12f else 0.45f)
                        )
                    ),
                    CircleShape
                ),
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
    val statusShape = AppSkinTheme.cardShape()
    val statusDark = AppSkinTheme.isDark()
    Box(
        Modifier
            .fillMaxWidth()
            .floatGlass(
                shape = statusShape,
                strong = true,
                elevation = 18.dp,
                tint = statusColor,
                borderAlpha = 1.05f,
                overlayBrush = Brush.linearGradient(
                    listOf(
                        statusColor.copy(alpha = if (statusDark) 0.20f else 0.16f),
                        Color.Transparent,
                        statusColor.copy(alpha = 0.05f)
                    )
                )
            )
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
                        .clip(RoundedCornerShape(50))
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    statusColor.copy(alpha = 0.18f),
                                    statusColor.copy(alpha = 0.08f)
                                )
                            ),
                            RoundedCornerShape(50)
                        )
                        .border(1.dp, statusColor.copy(alpha = 0.28f), RoundedCornerShape(50))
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
    // 仪表盘数据每 3 秒刷新：日志读取与正则解析放到 IO 线程，避免在主线程做文件读导致界面卡顿与掉帧
    var dash by remember { mutableStateOf<HomeDashboard?>(null) }
    val statsVersion = activity.statisticsVersion
    LaunchedEffect(accountLabel, accountName, statsVersion) {
        while (true) {
            val loaded = withContext(Dispatchers.IO) {
                try { HomeDashboard.load(accountLabel, accountName) } catch (t: Throwable) { null }
            }
            dash = loaded
            delay(3000)
        }
    }
    val current = dash
    if (current == null) {
        StatusRow("仪表盘", "待获取")
        return
    }
    StatusRow("PK 榜", if (current.hasPk()) current.pkRankName + " LV" + current.pkLevel + " 第" + current.pkRank + "名" else "待获取")
    StatusRow("1v1 挑战", if (current.hasPvp()) current.pvpSelfName + " " + current.pvpSelfEnergy + "g VS " + current.pvpRivalName + " " + current.pvpRivalEnergy + "g" else "待获取")
    StatusRow("组队合种", if (current.hasTeam()) "今日 " + current.teamTodayWater + "g / 队伍 " + (if (current.teamTotalWater >= 0) current.teamTotalWater.toString() + "g" else "—") + " / " + current.teamTreeCount + "棵" else "待获取")
    StatusRow("芭芭农场", if (current.hasFarm()) current.farmSeed + " " + current.farmStage else "待获取")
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
    // 点标题进日志详情，点右侧立体开关只切换记录开关
    CuteSwitchRow(
        title = title,
        summary = null,
        checked = checked,
        onCheckedChange = onCheckedChange,
        titleClick = onClick,
        horizontalPadding = 16.dp,
        verticalPadding = 8.dp
    )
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
    var listVersion by remember { mutableIntStateOf(0) }
    val items = remember(listVersion) {
        // (userId, 标题, 副标题)：标题固定为「账号N」保证单行不换行，昵称/账号放副标题
        val list = ArrayList<AccountConfigItem>()
        list.add(AccountConfigItem(null, "默认", null, false))
        list.add(AccountConfigItem("global", "全局配置", "所有模块共用一份，账号切到全局模式时生效", false))
        val accountItems = ArrayList<AccountConfigItem>()
        try {
            val dir = FileUtil.CONFIG_DIRECTORY_FILE
            val configDirs = ArrayList<java.io.File>()
            dir.listFiles()?.forEach { configDir ->
                // 忽略隐藏目录：删除失败后的 .deleted_* 墓碑目录不能被当成账号再显示
                if (configDir.isDirectory && !configDir.name.startsWith(".") && configDir.name != "global") {
                    configDirs.add(configDir)
                }
            }
            // 按真实存在的账号目录自动整理序号（清理遗留断号、补齐新账号并连续编号 1..N）
            UserIdMap.reconcileAccountIndexes(configDirs.map { it.name })
            configDirs.forEach { configDir ->
                val userId = configDir.name
                UserIdMap.loadSelf(userId)
                val userEntity = UserIdMap.get(userId)
                val label = UserIdMap.getAccountLabel(userId) ?: userId
                // 副标题优先显示「昵称:账号」；昵称缺失时只显示账号，不再出现字面 "null"
                val summary = userEntity?.let { ue ->
                    ue.showName?.let { name -> "$name: ${ue.account}" } ?: (ue.account ?: userId)
                } ?: userId
                // 账号已退出/被支付宝删除：没有 self.json 或没有账号资料，标红提示删除。
                // 直接看账号目录下的 self.json：不能走 FileUtil.getSelfIdFile(userId)，
                // 非白名单目录名会被回退到主目录，把别的文件误判成该账号的登录态。
                val selfFile = java.io.File(configDir, "self.json")
                val invalid = userEntity == null
                        || userEntity.account.isNullOrEmpty()
                        || !selfFile.exists()
                accountItems.add(AccountConfigItem(userId, label, summary, invalid))
            }
            // 按整理后的账号序号排序展示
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
                        listVersion++
                    } else {
                        val reason = FileUtil.getLastDeleteError()
                        ToastUtil.show(context, if (reason.isEmpty()) "删除失败" else "删除失败：$reason")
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
        val systemDark = isSystemInDarkTheme()
        var followSystem by remember { mutableStateOf(AppConfig.INSTANCE.followSystem ?: true) }
        var darkMode by remember { mutableStateOf(AppConfig.INSTANCE.darkMode ?: false) }
        BooleanSwitch(
            title = "深色模式",
            checked = if (followSystem) systemDark else darkMode,
            summary = if (followSystem) "当前跟随系统；手动切换会自动关闭跟随系统" else null
        ) { wantsDark ->
            darkMode = wantsDark
            AppConfig.INSTANCE.darkMode = wantsDark
            // 手动切换深色模式必须关闭「跟随系统」，否则会被系统浅色覆盖导致开关无效果
            if (followSystem) {
                followSystem = false
                AppConfig.INSTANCE.followSystem = false
            }
            AppConfig.save()
            SkinThemeState.notifyChanged()
            activity.recreate()
        }
        BooleanSwitch("跟随系统设置", followSystem) { follow ->
            followSystem = follow
            AppConfig.INSTANCE.followSystem = follow
            if (follow) {
                // 跟随系统时把当前系统深浅状态同步给深色模式开关，避免出现「开关开着却是浅色」的割裂
                darkMode = systemDark
                AppConfig.INSTANCE.darkMode = systemDark
            }
            AppConfig.save()
            SkinThemeState.notifyChanged()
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
    CuteSwitchRow(
        title = title,
        summary = summary,
        checked = checked,
        onCheckedChange = onCheckedChange
    )
}

@Composable
fun CardColumn(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val radius = AppSkinTheme.cornerRadius()
    val shape = AppSkinTheme.cardShape(radius)
    val liquidState = LocalCardLiquid.current
    Card(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                // 上下滑动时卡片像液态水滴一样被放大拉长，停止后回弹
                val liquid = liquidState.value.coerceIn(0f, 1f)
                scaleX = 1f + 0.022f * liquid
                scaleY = 1f + 0.032f * liquid
            }
            .floatGlass(
                shape = shape,
                strong = true,
                elevation = 16.dp
            ),
        cornerRadius = radius,
        colors = CardDefaults.defaultColors(
            // 透明卡片底，露出外层毛玻璃渐变与高光
            color = Color.Transparent,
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
            Intent("com.eg.android.AlipayGphone.lovesky.restart").addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES).setPackage(ALIPAY_PACKAGE)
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

