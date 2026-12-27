package io.github.lovesky.sesame.ui.miuix

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lovesky.sesame.data.ConfigPreload
import io.github.lovesky.sesame.data.ConfigV2
import io.github.lovesky.sesame.data.Model
import io.github.lovesky.sesame.data.ModelConfig
import io.github.lovesky.sesame.data.ModelField
import io.github.lovesky.sesame.data.ModelGroup
import io.github.lovesky.sesame.data.modelFieldExt.ChoiceModelField
import io.github.lovesky.sesame.data.modelFieldExt.EmptyModelField
import io.github.lovesky.sesame.data.modelFieldExt.IntegerModelField
import io.github.lovesky.sesame.data.modelFieldExt.SelectAndCountModelField
import io.github.lovesky.sesame.data.modelFieldExt.SelectAndCountOneModelField
import io.github.lovesky.sesame.data.modelFieldExt.SelectModelField
import io.github.lovesky.sesame.data.modelFieldExt.SelectOneModelField
import io.github.lovesky.sesame.util.Log
import io.github.lovesky.sesame.util.StringUtil
import io.github.lovesky.sesame.util.ToastUtil
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.CheckboxPreference
import top.yukonga.miuix.kmp.preference.RadioButtonPreference
import top.yukonga.miuix.kmp.preference.SliderPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

/**
 * 配置字段页（三级）：显示某个分组下的所有配置字段。
 * 从 MiuixSettingsActivity 跳转进来，通过 Intent 传递 userId 和 groupCode。
 */
class MiuixGroupFieldsActivity : MiuixBaseActivity() {

    companion object {
        const val EXTRA_USER_ID = "userId"
        const val EXTRA_GROUP_CODE = "groupCode"

        /** 预填搜索词：从二级页搜索结果跳进来时带上，进入即过滤到该字段 */
        const val EXTRA_SEARCH_QUERY = "searchQuery"
    }

    private var userId: String? = null
    internal var groupCode: String? = null
    private var initialQuery: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        userId = intent.getStringExtra(EXTRA_USER_ID)
        MiuixSettingsSession.userId = userId
        groupCode = intent.getStringExtra(EXTRA_GROUP_CODE)
        initialQuery = intent.getStringExtra(EXTRA_SEARCH_QUERY)
        // 进入分组页时确保配置已从磁盘加载：
        // 不加载会出现「页面显示的是代码默认值、点了开关 hasFieldChanges() 也判成没改动」的情况，
        // 结果就是用户在界面上关了某个开关，磁盘没写入，任务照旧按旧值执行。
        userId?.takeIf { it.isNotEmpty() }?.let { uid ->
            try {
                // 走完整预加载：除 ConfigV2 外还要加载各 idMap/动态选项列表（如健康岛自动抓取的礼品列表），
                // 否则只调用 ConfigV2.load 时下拉列表会显示为空。
                ConfigPreload.prepare(uid)
            } catch (th: Throwable) {
                Log.printStackTrace(th)
            }
        }
        setAppContent {
            groupCode?.let { code ->
                val group = ModelGroup.entries.find { it.name == code }
                if (group != null) {
                    GroupFieldsContent(activity = this, userId = userId, groupCode = code, group = group,
                            initialQuery = initialQuery)
                } else {
                    top.yukonga.miuix.kmp.basic.Text("分组不存在: $code", color = MiuixTheme.colorScheme.error)
                }
            } ?: run {
                top.yukonga.miuix.kmp.basic.Text("缺少参数", color = MiuixTheme.colorScheme.error)
            }
        }
    }

    override fun onBackPressed() {
        save()
        super.onBackPressed()
    }

    /** 顶部返回按钮与系统返回统一入口：先保存再退出。 */
    fun saveAndFinish() {
        save()
        finish()
    }

    /**
     * 统一落盘入口：本页字段变更只写内存，只有真正退出时才调用这里写一次磁盘。
     * 先用 hasFieldChanges() 判断是否有字段级改动（无改动直接短路，不写盘、不提示），
     * 确认有改动后走 force=true，避免 ConfigV2.save() 内部再做一次全量序列化比较。
     * <p>没有账号或写盘失败时都要出声：否则用户以为存上了，实际改动无声消失。
     */
    fun save() {
        val changed = ConfigV2.hasFieldChanges()
        if (userId == null) {
            if (changed) {
                ToastUtil.show(this, "未获取到账号，改动未保存")
            }
            return
        }
        if (!changed) return
        if (ConfigV2.save(userId, true)) {
            ToastUtil.show(this, "保存成功！")
            sendRestartIfNeeded()
        } else {
            ToastUtil.show(this, "保存失败，改动未落盘")
        }
    }

    private fun sendRestartIfNeeded() {
        // 全局配置页没有真实账号：不带 userId 让注入进程按当前账号重载（应用全局覆盖层）
        val restartUid: String? = if (ConfigV2.isGlobalPage(userId)) null else userId
        if (!StringUtil.isEmpty(userId)) {
            try {
                val intent = Intent("com.eg.android.AlipayGphone.lovesky.restart").addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
                if (!StringUtil.isEmpty(restartUid)) intent.putExtra("userId", restartUid)
                sendBroadcast(intent)
            } catch (th: Throwable) {
                Log.printStackTrace(th)
            }
        }
    }
}

/**
 * 扁平化后的列表行：把「模型标题」和「字段」都提升为 LazyColumn 的独立 item，
 * 让虚拟化真正下沉到字段级。
 *
 * 原先每个 ModelConfig 是一个 item、内部用 fields.forEach 组合全部字段，
 * 导致 Forest 组（77 个字段）一旦进入视口就要一次性组合、measure、layout 所有字段。
 */
private sealed interface GroupFieldsRow {
    val key: String

    data class Header(override val key: String, val title: String) : GroupFieldsRow

    data class Field(
        override val key: String,
        val modelCode: String,
        val field: ModelField<*>,
        val first: Boolean,
        val last: Boolean
    ) : GroupFieldsRow
}

@Composable
fun GroupFieldsContent(activity: MiuixGroupFieldsActivity, userId: String?, groupCode: String, group: ModelGroup,
                       initialQuery: String? = null) {
    // 父字段开关/选项变化后，依赖其显示的子字段需重新计算可见性，
    // 用 depVersion 作为 remember 键触发扁平行列表重建。
    var depVersion by remember { mutableStateOf(0) }
    // 固定一份实例：每次重组都换新 lambda 会让子项无法跳过重组
    val bumpDependency: () -> Unit = remember { { depVersion++ } }
    // 只有「被其他字段依赖」的父字段变动才可能改变可见性。其余字段（如普通文本框）
    // 每次输入都重建整份扁平行，77 字段的组里就表现为「输入框打一个字就消失」。
    val dependencyCodes = remember(group) {
        val codes = Model.getGroupModelConfig(group).values
            .filter { !it.isHidden }
            .flatMap { it.fields.values }
            .mapNotNull { it.dependsOn?.takeIf { code -> code.isNotEmpty() } }
            .toMutableSet()
        // 模型总开关也参与折叠：关闭后其余设置项自动收起，避免每个模块铺开几十行
        codes.add("enable")
        codes.toSet()
    }
    // 字段对象由 ConfigV2 单例持有，引用稳定；仅当分组或依赖版本变化时才重建。
    val rows = remember(group, depVersion) {
        val list = ArrayList<GroupFieldsRow>()
        val modelConfigs = Model.getGroupModelConfig(group).values.filter { !it.isHidden && it.fields.isNotEmpty() }
        // 分组独立后单模型组的小节标题与顶栏组名重复；多模型组才需要标题区分
        val showHeader = modelConfigs.size > 1
        modelConfigs.forEach { mc ->
            val fields = mc.fields.values.toList()
            if (showHeader) {
                list.add(GroupFieldsRow.Header(key = "header:${mc.getCode()}", title = mc.name ?: ""))
            }
            // 过滤：依赖父字段但父未激活的子字段
            val visibleFields = fields.filter { f ->
                f.isVisible(mc)
            }
            visibleFields.forEachIndexed { index, field ->
                list.add(
                    GroupFieldsRow.Field(
                        key = "field:${mc.getCode()}:${field.code}",
                        modelCode = mc.getCode(),
                        field = field,
                        first = index == 0,
                        last = index == visibleFields.lastIndex
                    )
                )
            }
        }
        list
    }

    /**
     * 执行当前分组的任务。
     * 本进程是模块 App 的 UI 进程，没有 libxposed 类（ApplicationHook/hook.Toast/NotificationUtil 一碰
     * 就 NoClassDefFoundError），任务循环也不能压在主线程上，所以只发广播让注入进程去跑。
     * BASE 分组由注入侧解释为"执行全部任务"。
     */
    val onExecute = remember {
        {
            try {
                val intent = Intent("com.eg.android.AlipayGphone.lovesky.execute").addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
                intent.putExtra("group", group.getCode())
                activity.sendBroadcast(intent)
                ToastUtil.show(activity, "已发送执行请求：${group.getName()}")
            } catch (th: Throwable) {
                Log.printStackTrace(th)
                ToastUtil.show(activity, "执行失败: ${th.message}")
            }
            Unit
        }
    }

    var forceConfirm by remember { mutableStateOf(false) }
    val onForceExecute = remember {
        {
            forceConfirm = true
            Unit
        }
    }
    if (forceConfirm) {
        ConfirmDialog(
            title = "强制执行",
            text = "强制执行会忽略今日已执行标记，把【${group.getName()}】当前设置页的任务再跑一遍。\n\n可能重复收取/重复删除/触发风控，确认继续？",
            onConfirm = {
                forceConfirm = false
                try {
                    val intent = Intent("com.eg.android.AlipayGphone.lovesky.execute").addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
                    intent.putExtra("group", group.getCode())
                    intent.putExtra("force", true)
                    activity.sendBroadcast(intent)
                    ToastUtil.show(activity, "已发送强制执行请求：${group.getName()}")
                } catch (th: Throwable) {
                    Log.printStackTrace(th)
                    ToastUtil.show(activity, "强制执行失败: ${th.message}")
                }
            },
            onDismiss = { forceConfirm = false }
        )
    }

    Scaffold(
        topBar = {
            LogTopBar(
                title = group.getName(),
                onBack = { activity.saveAndFinish() },
                onExecute = onExecute,
                onForceExecute = onForceExecute,
                onOpen = alipayPageForGroup(group)?.let { url ->
                    { openAlipayPage(activity, url) }
                }
            )
        },
        containerColor = MiuixTheme.colorScheme.background
    ) { padding ->
        // 搜索框：与四级页一致，按字段名/编码/描述过滤，并隐藏无匹配的分区
        // 带 initialQuery 进来时（二级页搜索结果跳转）直接以它为初始值，进页面即过滤
        var searchQuery by remember { mutableStateOf(initialQuery ?: "") }
        // 按分区（Header）归组：一个分组 = 一张 CardColumn（四角 16dp 圆角、行无缝），
        // 与一级页「一张卡里排多行」完全一致；行作为 Card 的子项，背景/裁剪/按压观感都由它负责。
        // 注意：必须在这里算（@Composable 上下文），不能放进 LazyColumn 的 content lambda
        // 必须以 depVersion 作为 key：仅切模块总开关时 rows 内容不会变化（子字段本身没有 dependsOn），
        // remember 用结构相等比较会误判缓存仍有效，导致折叠区不展开、必须退出重进才能看到。
        val sections = remember(rows, depVersion, searchQuery) {
                val query = searchQuery.trim()
                val list = ArrayList<Pair<String?, MutableList<GroupFieldsRow.Field>>>()
                var title: String? = null
                var fields = ArrayList<GroupFieldsRow.Field>()
                // 非搜索状态：模块总开关关闭时只保留开关本身，其余字段折叠起来。
                // 搜索时不过滤，保证全局搜索仍能直接定位到已关闭模块里的配置项。
                val modelEnabled = Model.getModelConfigMap().mapValues { (_, mc) ->
                    mc.getModelField("enable")?.value as? Boolean ?: true
                }
                rows.forEach { row ->
                    when (row) {
                        is GroupFieldsRow.Header -> {
                            if (fields.isNotEmpty()) list.add(title to fields)
                            title = row.title
                            fields = ArrayList()
                        }
                        is GroupFieldsRow.Field -> {
                            val enabled = modelEnabled[row.modelCode] ?: true
                            val folded = query.isBlank() && !enabled && row.field.code != "enable"
                            if (!folded && (query.isBlank() || fieldMatchesSearch(query, row.field))) {
                                fields.add(row)
                            }
                        }
                    }
                }
                if (fields.isNotEmpty()) list.add(title to fields)
            list
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // 搜索框（与四级页 MiuixSelectionEditActivity 一致）
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = "",
                    modifier = Modifier.weight(1f),
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = "搜索",
                            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(start = 12.dp)
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            Text(
                                "×",
                                fontSize = 16.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                modifier = Modifier.padding(end = 12.dp).clickable { searchQuery = "" }
                            )
                        }
                    }
                )
            }
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                if (searchQuery.isNotBlank() && sections.isEmpty()) {
                    item {
                        SmallTitle(text = "无匹配字段")
                    }
                }
                items(sections.size) { index ->
                    val (title, fields) = sections[index]
                    title?.let { SmallTitle(text = it) }
                    CardColumn {
                        fields.forEach { fieldRow ->
                            key(fieldRow.key) {
                                GroupFieldRow(
                                    activity = activity,
                                    userId = userId,
                                    groupCode = groupCode,
                                    row = fieldRow,
                                    onDependencyChanged =
                                        if (dependencyCodes.contains(fieldRow.field.code)) bumpDependency else null
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 三级页搜索匹配：字段名、编码或描述包含关键字（忽略大小写）。
 * 与四级页按 name/id 过滤的语义保持一致，这里用字段的 name/code/description。
 */
internal fun fieldMatchesSearch(query: String, field: ModelField<*>): Boolean {
    return field.name?.contains(query, ignoreCase = true) == true
        || field.code.contains(query, ignoreCase = true)
        || field.description?.contains(query, ignoreCase = true) == true
}

/**
 * 单个字段行。相邻行背景一致、圆角只在一组字段的首尾外露，
 * 因此视觉上仍是一张连续的卡片，但每一行都能被 LazyColumn 独立复用/回收。
 */
@Composable
private fun GroupFieldRow(
    activity: MiuixGroupFieldsActivity,
    userId: String?,
    groupCode: String,
    row: GroupFieldsRow.Field,
    onDependencyChanged: (() -> Unit)?
) {
    // 不再自己画背景：行的容器由外层 CardColumn（= 库的 Card）统一负责，
    // 与一级页一样是「一张卡里排多行」，行的左右缩进交给行自身的 insideMargin
    Column(
        modifier = Modifier.fillMaxWidth()
    ) {
        val field = row.field
        when (field.type) {
            "SELECT", "SELECT_ONE", "SELECT_AND_COUNT", "SELECT_AND_COUNT_ONE" -> {
                ArrowPreference(
                    title = field.name ?: "",
                    summary = field.description,
                    onClick = {
                        activity.startActivity(
                            Intent(activity, MiuixSelectionEditActivity::class.java).apply {
                                putExtra(MiuixGroupFieldsActivity.EXTRA_USER_ID, userId)
                                putExtra(MiuixGroupFieldsActivity.EXTRA_GROUP_CODE, groupCode)
                                putExtra(MiuixSelectionEditActivity.EXTRA_FIELD_CODE, field.code)
                                putExtra(MiuixSelectionEditActivity.EXTRA_MODEL_CODE, row.modelCode)
                            }
                        )
                    }
                )
            }
            else -> {
                // 只写内存，落盘统一在 saveAndFinish() / onBackPressed() 完成
                // 分组右上角已有总入口时，模块开关不再重复显示「进入」胶囊；
                // 例外：体育游乐记与分组总入口（支付宝运动）不在同一个小程序，模块开关保留自己的「进入」胶囊
                val group = ModelGroup.entries.find { it.name == groupCode }
                val groupPage = alipayPageForGroup(group)
                val allowModelCapsule = groupPage == null || row.modelCode == "SesameSports"
                val pageUrl = if (field.code == "enable" && allowModelCapsule) {
                    alipayPageForModel(row.modelCode)
                } else if (field.code != "enable" && groupPage == null) {
                    alipayPageForField(row.modelCode, field.code)
                } else {
                    null
                }
                if (pageUrl == null) {
                    FieldItem(field = field, onFieldChanged = onDependencyChanged)
                } else {
                    // 该模块有对应的支付宝活动页：在开关左侧压一个「进入」小按钮。
                    // 之所以压在行上层而不是和行并排，是因为行的内外边距、分割线都由库的
                    // SwitchPreference 自己画，并排会把这套版式拆开；右侧留 76dp 给开关，
                    // 保证按钮不会挡住拨动区域。
                    Box(modifier = Modifier.fillMaxWidth()) {
                        FieldItem(field = field, onFieldChanged = onDependencyChanged)
                        val accent = MiuixTheme.colorScheme.primary
                        CuteGlossyPill(
                            onClick = { openAlipayPage(activity, pageUrl) },
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                // 让出右侧立体开关（16dp 边距 + 64dp 开关宽）并留 6dp 间隙，避免与开关重叠
                                .padding(end = 86.dp)
                                .width(50.dp)
                                .height(26.dp),
                            gradient = listOf(
                                lerp(accent, Color.White, 0.30f),
                                accent,
                                lerp(accent, Color(0xFF7C3AED), 0.28f)
                            ),
                            elevation = 4.dp
                        ) {
                            Text(
                                text = "进入",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "›",
                                color = Color.White.copy(alpha = 0.92f),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(start = 1.dp, bottom = 1.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}


