package io.github.lovesky.sesame.ui.miuix

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lovesky.sesame.entity.FriendRelationCheck
import io.github.lovesky.sesame.model.task.friend.FriendCleanupModel
import io.github.lovesky.sesame.util.ToastUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 单向好友管理：对比森林好友榜与通讯录好友名单得到的异常好友（未开通森林 / 被拉黑 / 单删）。 */
class MiuixFriendManageActivity : MiuixBaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setAppContent { FriendManageScreen(this) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FriendManageScreen(activity: MiuixFriendManageActivity) {
    var result by remember { mutableStateOf<FriendRelationCheck.Result?>(null) }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("ALL") }
    var menuTarget by remember { mutableStateOf<FriendRelationCheck?>(null) }
    val scope = rememberCoroutineScope()

    fun reload() {
        scope.launch {
            result = withContext(Dispatchers.IO) {
                try {
                    FriendRelationCheck.loadMerged()
                } catch (t: Throwable) {
                    FriendRelationCheck.Result()
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        result = withContext(Dispatchers.IO) {
            try {
                FriendRelationCheck.loadMerged()
            } catch (t: Throwable) {
                FriendRelationCheck.Result()
            }
        }
    }

    Scaffold(
        topBar = {
            LogTopBar(
                title = "异常好友名单",
                onBack = { activity.finish() }
            )
        },
        containerColor = MiuixTheme.colorScheme.background
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            val data = result
            val all = (data?.list ?: emptyList()).distinctBy { it.userId }
            val unopenedCount = all.count { it.type == FriendRelationCheck.TYPE_UNOPENED }
            val blockedCount = all.count { it.type == FriendRelationCheck.TYPE_BLOCKED }
            val singleCount = all.count { it.type == FriendRelationCheck.TYPE_SINGLE_DELETED }

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (data == null) "加载中…" else
                        "通讯录好友 ${data.alipayCount} · 森林好友 ${data.forestCount} · 异常 ${all.size}",
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                )
            }
            if (data != null && data.time > 0) {
                Text(
                    text = "检查时间: " + SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
                        .format(Date(data.time)) + "（长按条目可加入白名单或查看好友统计）",
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
                )
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextField(
                    value = query,
                    onValueChange = { query = it },
                    label = "",
                    modifier = Modifier.fillMaxWidth(),
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = "搜索",
                            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(start = 12.dp)
                        )
                    },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            Text(
                                "×",
                                fontSize = 16.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                modifier = Modifier
                                    .padding(end = 12.dp)
                                    .clickable { query = "" }
                            )
                        }
                    }
                )
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val chips = listOf(
                    Triple("ALL", "全部 ${all.size}", MiuixTheme.colorScheme.primary),
                    Triple(FriendRelationCheck.TYPE_UNOPENED, "未开通森林 $unopenedCount", Color(0xFF9E9E9E)),
                    Triple(FriendRelationCheck.TYPE_BLOCKED, "被拉黑 $blockedCount", Color(0xFFE53935)),
                    Triple(FriendRelationCheck.TYPE_SINGLE_DELETED, "单删 $singleCount", Color(0xFFFB8C00))
                )
                chips.forEach { (key, label, color) ->
                    val selected = filter == key
                    Text(
                        text = label,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        color = if (selected) Color.White else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) color else MiuixTheme.colorScheme.surfaceContainer)
                            .clickable { filter = key }
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                }
            }

            val keyword = query.trim().lowercase(Locale.getDefault())
            val filtered = all.filter { entry ->
                val typeOk = filter == "ALL" || entry.type == filter
                val keywordOk = keyword.isEmpty() || entry.name.lowercase(Locale.getDefault()).contains(keyword)
                        || entry.userId.lowercase(Locale.getDefault()).contains(keyword)
                typeOk && keywordOk
            }

            if (data == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("加载中…", fontSize = 14.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                }
            } else if (filtered.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = if (all.isEmpty()) "暂无异常好友\n开启「单向好友管理」并运行一轮后会在这里生成名单"
                        else "没有匹配的好友",
                        fontSize = 14.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) {
                    items(items = filtered, key = { it.userId }) { item ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .floatGlass(
                                    shape = AppSkinTheme.listRowShape,
                                    strong = false,
                                    elevation = 2.dp
                                )
                                .combinedClickable(
                                    onClick = {},
                                    onLongClick = { menuTarget = item }
                                )
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.fillMaxWidth()) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = item.name,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MiuixTheme.colorScheme.onBackground,
                                        modifier = Modifier.weight(1f)
                                    )
                                    val label = FriendRelationCheck.typeLabel(item.type)
                                    val color = when (item.type) {
                                        FriendRelationCheck.TYPE_BLOCKED -> Color(0xFFE53935)
                                        FriendRelationCheck.TYPE_SINGLE_DELETED -> Color(0xFFFB8C00)
                                        else -> MiuixTheme.colorScheme.onSurfaceVariantSummary
                                    }
                                    Text(
                                        text = label,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = color
                                    )
                                }
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = item.userId,
                                    fontSize = 12.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                )
                            }
                        }
                    }
                }
            }

            menuTarget?.let { target ->
                val canDelete = target.type == FriendRelationCheck.TYPE_SINGLE_DELETED
                val actions = if (canDelete) {
                    arrayOf("加入白名单", "转至好友统计", "删除好友")
                } else {
                    arrayOf("加入白名单", "转至好友统计")
                }
                android.app.AlertDialog.Builder(activity)
                    .setTitle(target.name + "（" + FriendRelationCheck.typeLabel(target.type) + "）")
                    .setItems(actions) { _, which ->
                        menuTarget = null
                        when (which) {
                            0 -> {
                                if (FriendCleanupModel.addWhiteList(target.userId)) {
                                    FriendRelationCheck.remove(target.userId)
                                    ToastUtil.show(activity, "已加入白名单并移出异常名单")
                                    reload()
                                } else {
                                    ToastUtil.show(activity, "加入白名单失败")
                                }
                            }
                            1 -> {
                                activity.startActivity(
                                    Intent(activity, MiuixFriendStatsActivity::class.java)
                                        .putExtra("focusUserId", target.userId)
                                )
                            }
                            2 -> {
                                scope.launch {
                                    val ok = withContext(Dispatchers.IO) {
                                        FriendRelationCheck.deleteFriend(target.userId)
                                    }
                                    ToastUtil.show(
                                        activity,
                                        if (ok) "已删除好友并移出异常名单" else "删除失败，请查看日志"
                                    )
                                    reload()
                                }
                            }
                        }
                    }
                    .setNegativeButton("取消") { _, _ -> menuTarget = null }
                    .show()
            }
        }
    }
}
