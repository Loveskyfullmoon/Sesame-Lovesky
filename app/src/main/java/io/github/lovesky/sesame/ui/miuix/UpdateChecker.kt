package io.github.lovesky.sesame.ui.miuix

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import io.github.lovesky.sesame.data.AppConfig
import io.github.lovesky.sesame.util.ToastUtil
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/** 关于页自动更新：检查 GitHub 仓库最新正式版，弹窗展示更新内容，确认后下载并安装。 */
object UpdateChecker {
    private const val API_URL = "https://api.github.com/repos/Loveskyfullmoon/Sesame-Lovesky/releases/latest"
    private const val PREFS_DIR = "update"
    private const val PENDING_FILE = "pending"
    private const val USER_AGENT = "Sesame-Lovesky"

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }
    private val checking = AtomicBoolean(false)

    @Volatile
    private var lastAttemptAt = 0L

    data class UpdateInfo(
        val version: String,
        val tag: String,
        val body: String,
        val assets: List<Pair<String, String>>
    )

    /** 开启自动更新后，每天最多检查一次；在首页回到前台时调用。 */
    @JvmStatic
    fun maybeCheckDaily(activity: Activity) {
        val config = AppConfig.INSTANCE
        if (!config.autoUpdate) return
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        if (config.lastUpdateCheckDate == today) return
        // 失败后 10 分钟内不重复请求，避免回到前台就反复打 GitHub
        if (System.currentTimeMillis() - lastAttemptAt < 10 * 60 * 1000L) return
        lastAttemptAt = System.currentTimeMillis()
        check(activity, manual = false)
    }

    /** 手动触发检查（开启开关时立即检查一次）。 */
    @JvmStatic
    fun checkNow(activity: Activity) {
        lastAttemptAt = System.currentTimeMillis()
        check(activity, manual = true)
    }

    private fun check(activity: Activity, manual: Boolean) {
        if (!checking.compareAndSet(false, true)) return
        Thread({
            try {
                val info = fetchLatest()
                val current = currentVersion(activity)
                val newer = info != null && compareVersion(info.version, current) > 0
                activity.runOnUiThread {
                    checking.set(false)
                    if (info != null) {
                        AppConfig.INSTANCE.lastUpdateCheckDate =
                            SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                        AppConfig.save()
                    }
                    if (activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                    when {
                        info == null -> if (manual) ToastUtil.show(activity, "检查更新失败，请检查网络后重试")
                        newer -> showUpdateDialog(activity, info, current)
                        manual -> ToastUtil.show(activity, "已是最新版本 $current")
                    }
                }
            } catch (t: Throwable) {
                activity.runOnUiThread {
                    checking.set(false)
                    if (manual) ToastUtil.show(activity, "检查更新失败：" + (t.message ?: "网络异常"))
                }
            }
        }, "Sesame-UpdateCheck").start()
    }

    private fun fetchLatest(): UpdateInfo? {
        val request = Request.Builder()
            .url(API_URL)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/vnd.github+json")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP " + response.code)
            val text = response.body?.string() ?: return null
            val json = JSONObject(text)
            val tag = json.optString("tag_name", "").trim()
            val version = tag.removePrefix("v").removePrefix("V")
            if (version.isEmpty()) return null
            val assets = ArrayList<Pair<String, String>>()
            val array = json.optJSONArray("assets")
            if (array != null) {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val name = item.optString("name", "")
                    val url = item.optString("browser_download_url", "")
                    if (name.isNotEmpty() && url.isNotEmpty()) assets.add(name to url)
                }
            }
            return UpdateInfo(version, tag, json.optString("body", ""), assets)
        }
    }

    private fun currentVersion(context: Context): String {
        return try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
        } catch (t: Throwable) {
            ""
        }
    }

    private fun compareVersion(a: String, b: String): Int {
        val pa = a.split(Regex("[^0-9]+")).filter { it.isNotEmpty() }.map { it.toIntOrNull() ?: 0 }
        val pb = b.split(Regex("[^0-9]+")).filter { it.isNotEmpty() }.map { it.toIntOrNull() ?: 0 }
        val size = maxOf(pa.size, pb.size)
        for (i in 0 until size) {
            val va = pa.getOrElse(i) { 0 }
            val vb = pb.getOrElse(i) { 0 }
            if (va != vb) return if (va > vb) 1 else -1
        }
        return 0
    }

    private fun showUpdateDialog(activity: Activity, info: UpdateInfo, current: String) {
        val content = buildString {
            append(info.body.trim().ifEmpty { "发现新版本 ${info.version}，建议更新。" })
            append("\n\n当前版本：").append(current)
            append("，最新版本：").append(info.version)
            append("\n是否立即下载并安装新版本？")
        }
        AlertDialog.Builder(activity)
            .setTitle("发现新版本 ${info.version}")
            .setMessage(content)
            .setCancelable(true)
            .setPositiveButton("立即更新") { _, _ -> downloadAndInstall(activity, info) }
            .setNegativeButton("稍后更新", null)
            .show()
    }

    private fun pickAsset(info: UpdateInfo): Pair<String, String>? {
        val abi = if (Build.SUPPORTED_ABIS.contains("arm64-v8a")) "arm64-v8a" else "armeabi-v7a"
        val preferred = listOf(
            "Sesame-Lovesky-${info.version}-$abi.apk",
            "Sesame-Lovesky-${info.version}-universal.apk"
        )
        preferred.forEach { name ->
            info.assets.firstOrNull { it.first == name }?.let { return it }
        }
        return info.assets.firstOrNull { it.first.startsWith("Sesame-Lovesky-") && it.first.endsWith(".apk") && it.first.endsWith("-$abi.apk") }
            ?: info.assets.firstOrNull { it.first.endsWith(".apk") }
    }

    private fun downloadAndInstall(activity: Activity, info: UpdateInfo) {
        val asset = pickAsset(info)
        if (asset == null) {
            ToastUtil.show(activity, "未找到适配本机的安装包")
            return
        }
        val appContext = activity.applicationContext
        val dir = File(appContext.filesDir, PREFS_DIR).apply { mkdirs() }
        val temp = File(dir, "download.tmp")
        val target = File(dir, "Sesame-Lovesky-${info.version}.apk")
        val dialog = AlertDialog.Builder(activity)
            .setTitle("正在下载新版本 ${info.version}")
            .setMessage("正在连接服务器…")
            .setCancelable(false)
            .create()
        dialog.show()
        Thread({
            try {
                val request = Request.Builder().url(asset.second).header("User-Agent", USER_AGENT).build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) throw IOException("HTTP " + response.code)
                    val body = response.body ?: throw IOException("响应为空")
                    val total = body.contentLength()
                    body.byteStream().use { input ->
                        temp.outputStream().use { output ->
                            val buffer = ByteArray(16 * 1024)
                            var done = 0L
                            var lastPercent = -1
                            while (true) {
                                val read = input.read(buffer)
                                if (read < 0) break
                                output.write(buffer, 0, read)
                                done += read
                                val percent = if (total > 0) ((done * 100) / total).toInt() else -1
                                if (percent != lastPercent && (percent < 0 || percent >= lastPercent + 2 || percent == 100)) {
                                    lastPercent = percent
                                    activity.runOnUiThread {
                                        if (!dialog.isShowing) return@runOnUiThread
                                        dialog.setMessage(if (percent >= 0) "已下载 $percent%" else "已下载 ${done / 1024} KB")
                                    }
                                }
                            }
                        }
                    }
                }
                if (temp.length() <= 0L) throw IOException("安装包为空")
                if (target.exists()) target.delete()
                if (!temp.renameTo(target)) {
                    temp.copyTo(target, overwrite = true)
                    temp.delete()
                }
                File(dir, PENDING_FILE).writeText(target.absolutePath)
                activity.runOnUiThread {
                    dialog.dismiss()
                    if (!activity.isFinishing && !activity.isDestroyed) {
                        installApk(activity, target)
                    }
                }
            } catch (t: Throwable) {
                activity.runOnUiThread {
                    dialog.dismiss()
                    ToastUtil.show(activity, "下载失败：" + (t.message ?: "网络异常"))
                }
            }
        }, "Sesame-UpdateDownload").start()
    }

    /** 首页回到前台时调用：从「允许安装未知应用」设置页返回后自动继续安装。 */
    @JvmStatic
    fun installPendingIfReady(activity: Activity) {
        try {
            val dir = File(activity.applicationContext.filesDir, PREFS_DIR)
            val marker = File(dir, PENDING_FILE)
            if (!marker.exists()) return
            val apk = File(marker.readText().trim())
            if (!apk.exists()) {
                marker.delete()
                return
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !activity.packageManager.canRequestPackageInstalls()) {
                return
            }
            marker.delete()
            installApk(activity, apk)
        } catch (t: Throwable) {
            // 忽略损坏的待安装标记，不影响正常使用
        }
    }

    private fun installApk(context: Context, apk: File): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            ToastUtil.show(context, "请允许本应用安装未知来源应用，返回后自动继续安装")
            try {
                val intent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + context.packageName)
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
            } catch (t: Throwable) {
                ToastUtil.show(context, "请到系统设置中允许应用安装未知来源应用")
            }
            return false
        }
        return try {
            val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", apk)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (t: Throwable) {
            ToastUtil.show(context, "启动安装失败：" + (t.message ?: "请手动安装"))
            false
        }
    }
}
