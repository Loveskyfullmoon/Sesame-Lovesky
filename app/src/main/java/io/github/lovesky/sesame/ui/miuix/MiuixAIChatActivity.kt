package io.github.lovesky.sesame.ui.miuix

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import io.github.lovesky.sesame.data.AppConfig
import io.github.lovesky.sesame.model.normal.answerAI.AnswerAI
import io.github.lovesky.sesame.model.normal.answerAI.CustomAI
import io.github.lovesky.sesame.util.ToastUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 扩展功能：AI 对话，同时承载全局 AI 参数（右上角设置，所有账号答题/对话共用）。 */
class MiuixAIChatActivity : MiuixBaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setAppContent { AIChatScreen(this) }
    }
}

private data class ChatMessage(val text: String, val fromUser: Boolean)

@Composable
fun AIChatScreen(activity: MiuixAIChatActivity) {
    val messages = remember { mutableStateListOf(ChatMessage("你好，我是 AI 助手。可以聊天，也可以说“开启森林收能量”“把健康岛全部关闭”等控制指令。", false)) }
    var input by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    Scaffold(
        topBar = {
            LogTopBar(
                title = "AI 对话",
                onBack = { activity.finish() },
                actions = {
                    IconButton(onClick = { showSettings = true }) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = "AI 参数设置",
                            tint = MiuixTheme.colorScheme.onBackground
                        )
                    }
                }
            )
        },
        containerColor = MiuixTheme.colorScheme.background
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(messages) { msg ->
                    Box(
                        Modifier.fillMaxWidth(),
                        contentAlignment = if (msg.fromUser) Alignment.CenterEnd else Alignment.CenterStart
                    ) {
                        Text(
                            text = msg.text,
                            fontSize = 14.sp,
                            color = if (msg.fromUser) Color.White else MiuixTheme.colorScheme.onBackground,
                            modifier = Modifier
                                .fillMaxWidth(0.86f)
                                .background(
                                    if (msg.fromUser) MiuixTheme.colorScheme.primary
                                    else MiuixTheme.colorScheme.surfaceContainer,
                                    RoundedCornerShape(12.dp)
                                )
                                .padding(12.dp)
                        )
                    }
                }
                if (loading) {
                    item { Text("AI 思考中…", fontSize = 12.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary) }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextField(
                    value = input,
                    onValueChange = { input = it },
                    label = "输入问题或控制指令",
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.padding(horizontal = 4.dp))
                TextButton(
                    text = if (loading) "发送中" else "发送",
                    onClick = {
                        val text = input.trim()
                        if (text.isEmpty() || loading) return@TextButton
                        input = ""
                        messages.add(ChatMessage(text, true))
                        loading = true
                        scope.launch {
                            val reply = withContext(Dispatchers.IO) {
                                try {
                                    val command = AnswerAI.executeCommand(text)
                                    if (command != null) command else AnswerAI.ask(text)
                                } catch (t: Throwable) {
                                    "AI 请求失败：" + (t.message ?: t.javaClass.simpleName)
                                }
                            }
                            loading = false
                            messages.add(ChatMessage(reply.ifBlank { "AI 未返回内容，请在右上角检查 AI 参数配置。" }, false))
                        }
                    }
                )
            }
        }
    }
    if (showSettings) {
        AISettingsDialog(activity) { showSettings = false }
    }
    LaunchedEffect(messages.size, loading) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.size - 1)
    }
}

/**
 * 全局 AI 参数设置：写入 AppConfig 并广播 reloadConfig，注入进程立即生效。
 * 所有账号的答题、乐游记/庄园等 AI 调用与这里共用同一套参数。
 */
@Composable
private fun AISettingsDialog(activity: MiuixAIChatActivity, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var enabled by remember { mutableStateOf(AppConfig.INSTANCE.aiEnabled) }
    var url by remember { mutableStateOf(AppConfig.INSTANCE.aiUrl) }
    var model by remember { mutableStateOf(AppConfig.INSTANCE.aiModel) }
    var key by remember { mutableStateOf(AppConfig.INSTANCE.aiKey) }
    var maxTokens by remember { mutableStateOf(AppConfig.INSTANCE.aiMaxTokens.toString()) }
    var testing by remember { mutableStateOf(false) }
    var testText by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Box(
            Modifier
                .fillMaxWidth()
                .glassDialogSurface()
                .padding(16.dp)
        ) {
            Column(Modifier.heightIn(max = 560.dp).verticalScroll(rememberScrollState())) {
                Text("AI 参数设置（全局）", color = MiuixTheme.colorScheme.onBackground, fontSize = 16.sp)
                Spacer(Modifier.height(4.dp))
                Text(
                    "所有账号的 AI 答题与对话统一使用这里的配置，无需再逐账号设置。",
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(8.dp))
                CuteSwitchRow(
                    title = "启用 AI",
                    summary = "关闭后答题不调用 AI，直接走题库/百度兜底",
                    checked = enabled,
                    onCheckedChange = { enabled = it },
                    horizontalPadding = 0.dp,
                    verticalPadding = 8.dp
                )
                Spacer(Modifier.height(8.dp))
                TextField(
                    value = url,
                    onValueChange = { url = it },
                    label = "接口地址（根地址，如 https://api.deepseek.com/v1）",
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                TextField(
                    value = model,
                    onValueChange = { model = it },
                    label = "模型名",
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                TextField(
                    value = key,
                    onValueChange = { key = it },
                    label = "令牌",
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                TextField(
                    value = maxTokens,
                    onValueChange = { maxTokens = it.filter { c -> c.isDigit() } },
                    label = "输出 Token 上限（0=不发送，默认 1024）",
                    modifier = Modifier.fillMaxWidth()
                )
                if (testText.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(testText, fontSize = 12.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(
                        text = if (testing) "测试中…" else "测试连接",
                        onClick = {
                            if (testing) return@TextButton
                            val ai = CustomAI(url.trim(), model.trim(), key.trim(), maxTokens.toIntOrNull() ?: 1024)
                            if (!ai.isConfigured()) {
                                testText = "请先填写接口地址、模型名与令牌"
                                return@TextButton
                            }
                            testing = true
                            testText = "正在测试 AI 接口…"
                            scope.launch {
                                val result = withContext(Dispatchers.IO) {
                                    try {
                                        ai.getAnswerStr("这是一次接口连通性测试。请只回复 OK。")
                                    } catch (t: Throwable) {
                                        ""
                                    }
                                }
                                testing = false
                                testText = if (result.trim().isEmpty()) {
                                    "测试失败：地址/模型/令牌有误或请求超时（详见日志）"
                                } else {
                                    "测试成功：" + result.trim().replace(Regex("\\s+"), " ").take(80)
                                }
                                ToastUtil.show(activity, testText)
                            }
                        }
                    )
                    Spacer(Modifier.width(8.dp))
                    TextButton(text = "取消", onClick = onDismiss)
                    Spacer(Modifier.width(8.dp))
                    TextButton(
                        text = "保存",
                        onClick = {
                            val config = AppConfig.INSTANCE
                            config.aiEnabled = enabled
                            config.aiUrl = url.trim()
                            config.aiModel = model.trim()
                            config.aiKey = key.trim()
                            config.aiMaxTokens = (maxTokens.toIntOrNull() ?: 1024).coerceIn(0, 8192)
                            AppConfig.save()
                            activity.sendBroadcast(Intent("com.eg.android.AlipayGphone.lovesky.reloadConfig").addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES))
                            ToastUtil.show(activity, "已保存全局 AI 参数")
                            onDismiss()
                        }
                    )
                }
            }
        }
    }
}
