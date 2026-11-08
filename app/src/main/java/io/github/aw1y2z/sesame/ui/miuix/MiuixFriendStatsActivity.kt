package io.github.aw1y2z.sesame.ui.miuix

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import io.github.aw1y2z.sesame.entity.FriendWatch
import io.github.aw1y2z.sesame.entity.FriendCleanupPending
import io.github.aw1y2z.sesame.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.net.URLEncoder

/** 好友统计二级页:展示单向好友列表及其互动记录,与其它二级页面统一风格(LogTopBar)。 */
class MiuixFriendStatsActivity : MiuixBaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setAppContent {
            FriendStatsScreen(this)
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun FriendStatsScreen(activity: MiuixFriendStatsActivity) {
    // 好友表可能有几百条：读盘 + 逐条解析不能压在组合期的主线程上，否则首帧要等整份解析完
    // 才出来（好友多时白屏 1s+）。null 表示还没读完，列表区据此显示"加载中"。
    var friends by remember { mutableStateOf<List<FriendWatch>?>(null) }
    var pendingIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var query by remember { mutableStateOf("") }
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        val loaded = withContext(Dispatchers.IO) {
            try {
                Pair(FriendWatch.getList(),
                    FriendCleanupPending.getList().map { it.userId }.toSet())
            } catch (e: Throwable) {
                // getList() 内部只兜了解析异常，读盘异常会穿透到这里；
                // 不接住就会永远停在「加载中…」，比报错更难察觉
                Log.printStackTrace(e)
                Pair(emptyList(), emptySet<String>())
            }
        }
        friends = loaded.first
        pendingIds = loaded.second
    }

    val filtered = friends?.let { all ->
        if (query.isBlank()) all else all.filter { it.name.contains(query, ignoreCase = true) }
    }

    Scaffold(
        topBar = {
            LogTopBar(
                title = "好友统计",
                onBack = { activity.finish() }
            )
        },
        containerColor = MiuixTheme.colorScheme.surface
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            // ── 搜索框 ──────────────────────────────────────────────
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

            if (filtered == null || filtered.isEmpty()) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = when {
                            filtered == null -> "加载中…"
                            query.isNotEmpty() -> "(无匹配好友)"
                            else -> "(空)"
                        },
                        fontSize = 14.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 8.dp)
                ) {
                    items(items = filtered, key = { it.id }) { fw ->
                        var menu by remember(fw.id) { mutableStateOf(false) }
                        Box {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MiuixTheme.colorScheme.surfaceContainer)
                                    .combinedClickable(
                                        onClick = {},
                                        onLongClick = { menu = true }
                                    )
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.fillMaxWidth()) {
                                    Text(
                                        text = if (pendingIds.contains(fw.id)) "${fw.name}（待删除）" else fw.name,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MiuixTheme.colorScheme.onBackground
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = "开始统计: ${fw.startTime}",
                                        fontSize = 12.sp,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = "周收: ${fw.weekGet} g   总收: ${fw.allGet} g",
                                        fontSize = 12.sp,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                    )
                                    if (fw.totalEnergy >= 0) {
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = "ta的总能量: ${fw.totalEnergy} g",
                                            fontSize = 12.sp,
                                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                        )
                                    }
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = "长按：进入好友森林 / 庄园 / 资料",
                                        fontSize = 11.sp,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                    )
                                }
                            }
                            if (menu) {
                                Dialog(onDismissRequest = { menu = false }) {
                                    Column(
                                        Modifier
                                            .width(280.dp)
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(MiuixTheme.colorScheme.surfaceContainer)
                                            .padding(16.dp)
                                    ) {
                                        Text(
                                            text = fw.name,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = MiuixTheme.colorScheme.onBackground
                                        )
                                        Spacer(Modifier.height(8.dp))
                                        FriendAction("进入好友森林") {
                                            menu = false
                                            openAlipayPage(context, friendPageUrl("60000002", fw.id, "friendHome"))
                                        }
                                        FriendAction("进入好友资料") {
                                            menu = false
                                            openAlipayPage(
                                                context,
                                                "alipays://platformapi/startapp?appId=20000166&actionType=profile&userId=" +
                                                        URLEncoder.encode(fw.id, "UTF-8")
                                            )
                                        }
                                        FriendAction("复制好友ID") {
                                            menu = false
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                            cm.setPrimaryClip(android.content.ClipData.newPlainText("好友ID", fw.id))
                                            Toast.makeText(context, "已复制好友ID", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FriendAction(text: String, onClick: () -> Unit) {
    Text(
        text = text,
        fontSize = 15.sp,
        color = MiuixTheme.colorScheme.onBackground,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp)
    )
}

private fun friendPageUrl(appId: String, userId: String, page: String): String {
    val uid = URLEncoder.encode(userId, "UTF-8")
    // 烟尊版验证过的写法：saId=10000007 + qrcode 打开森林 H5 好友主页
    if (appId == "60000002") {
        val target = "https://60000002.h5app.alipay.com/www/home.html?userId=$uid"
        return "alipays://platformapi/startapp?saId=10000007&qrcode=" + URLEncoder.encode(target, "UTF-8")
    }
    val target = "https://$appId.h5app.alipay.com/www/index.html?chInfo=ch_appcenter__chsub_9patch" +
            "#/$page?userId=$uid"
    return "alipays://platformapi/startapp?appId=20000067&url=" + URLEncoder.encode(target, "UTF-8")
}
