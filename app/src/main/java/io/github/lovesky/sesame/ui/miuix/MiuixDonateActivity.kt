package io.github.lovesky.sesame.ui.miuix

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.compose.setContent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lovesky.sesame.R
import io.github.lovesky.sesame.util.ToastUtil
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.io.File
import java.io.FileOutputStream

/** 捐赠窗口：选择支付宝或微信后显示对应收款码，长按保存图片，点击图片拉起对应支付。 */
class MiuixDonateActivity : MiuixBaseActivity() {

    private var pendingSave: Int? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setAppContent { DonateScreen(this) }
    }

    /** 点击收款码图片：拉起对应 App 进入捐赠支付页面。 */
    fun openDonatePay(channel: String) {
        if (channel == "alipay") openAlipayDonate() else openWechatDonate()
    }

    private fun openAlipayDonate() {
        try {
            val url = "alipays://platformapi/startapp?saId=10000007&qrcode=" + Uri.encode(ALIPAY_QR_URL)
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: ActivityNotFoundException) {
            ToastUtil.show(this, "未安装支付宝")
        } catch (t: Throwable) {
            ToastUtil.show(this, "打开支付宝失败：" + (t.message ?: "未知错误"))
        }
    }

    /** 通过微信 OpenSDK 通信 Provider 打开二维码支付页（对应微信扫一扫该收款码后的付款页）。 */
    private fun openWechatDonate() {
        if (!isPackageInstalled("com.tencent.mm")) {
            ToastUtil.show(this, "未安装微信")
            return
        }
        try {
            val uri = Uri.parse("content://com.tencent.mm.sdk.comm.provider/QRCodePay")
            val args = arrayOf(WECHAT_APP_ID, WECHAT_QR_URL, EXTRA_MSG)
            contentResolver.query(uri, null, null, args, null)?.use { it.moveToFirst() }
        } catch (t: Throwable) {
            ToastUtil.show(this, "打开微信失败：" + (t.message ?: "未知错误"))
        }
    }

    private fun isPackageInstalled(pkg: String): Boolean = try {
        packageManager.getPackageInfo(pkg, 0)
        true
    } catch (t: Throwable) {
        false
    }

    companion object {
        private const val ALIPAY_QR_URL = "https://qr.alipay.com/fkx18237xnzmokgkpjfxwca"
        private const val WECHAT_QR_URL = "wxp://f2f0kkmBfU2MrCYC411DrPHPk5moqwmuu7Y7f7ZeaPpKehhY3sIN3uDU-mYmJbRntHBg"
        private const val WECHAT_APP_ID = "wx_donate_sesame"
        private const val EXTRA_MSG = "芝麻粒捐赠"
    }

    /** 长按图片保存到系统相册；Android 10 起通过 MediaStore 写入，无需存储权限。 */
    fun saveQrImage(resId: Int) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingSave = resId
            requestPermissions(arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE), 1001)
            return
        }
        doSaveQrImage(resId)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 1001) {
            val resId = pendingSave
            pendingSave = null
            if (resId != null && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                doSaveQrImage(resId)
            } else {
                ToastUtil.show(this, "需要存储权限才能保存图片")
            }
        }
    }

    private fun doSaveQrImage(resId: Int) {
        val appContext = applicationContext
        Thread({
            try {
                val bitmap = BitmapFactory.decodeResource(resources, resId)
                    ?: throw IllegalStateException("图片读取失败")
                val fileName = "芝麻粒捐赠-" + System.currentTimeMillis() + ".png"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                        put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/芝麻粒捐赠")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                    val resolver = appContext.contentResolver
                    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                        ?: throw IllegalStateException("无法创建相册文件")
                    try {
                        resolver.openOutputStream(uri)?.use { output ->
                            bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
                        } ?: throw IllegalStateException("无法写入相册文件")
                    } catch (t: Throwable) {
                        resolver.delete(uri, null, null)
                        throw t
                    }
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                } else {
                    @Suppress("DEPRECATION")
                    val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "芝麻粒捐赠")
                    if (!dir.exists() && !dir.mkdirs()) throw IllegalStateException("无法创建相册目录")
                    val file = File(dir, fileName)
                    FileOutputStream(file).use { output ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
                    }
                    MediaScannerConnection.scanFile(appContext, arrayOf(file.absolutePath), arrayOf("image/png"), null)
                }
                bitmap.recycle()
                runOnUiThread { ToastUtil.show(this, "图片已保存到相册") }
            } catch (t: Throwable) {
                runOnUiThread { ToastUtil.show(this, "保存失败：" + (t.message ?: "请检查存储权限")) }
            }
        }, "Sesame-DonateSave").start()
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DonateScreen(activity: MiuixDonateActivity) {
    var channel by remember { mutableStateOf<String?>(null) }
    Scaffold(
        topBar = {
            LogTopBar(
                title = "捐赠",
                onBack = { activity.finish() }
            )
        },
        containerColor = MiuixTheme.colorScheme.background
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val selected = channel
            if (selected == null) {
                Text(
                    text = "感谢您的支持",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = MiuixTheme.colorScheme.onBackground,
                    modifier = Modifier.align(Alignment.Start).padding(start = 4.dp, top = 8.dp)
                )
                Text(
                    text = "请选择捐赠方式，您的支持是持续更新的动力。",
                    fontSize = 13.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.align(Alignment.Start).padding(start = 4.dp, top = 6.dp, bottom = 18.dp)
                )
                CardColumn {
                    ArrowPreference(
                        title = "支付宝",
                        summary = "打开支付宝收款码",
                        onClick = { channel = "alipay" }
                    )
                }
                Spacer(Modifier.height(12.dp))
                CardColumn {
                    ArrowPreference(
                        title = "微信",
                        summary = "打开微信收款码",
                        onClick = { channel = "wechat" }
                    )
                }
            } else {
                val isAlipay = selected == "alipay"
                val resId = if (isAlipay) R.drawable.donate_alipay else R.drawable.donate_wechat
                val title = if (isAlipay) "支付宝捐赠码" else "微信捐赠码"
                Spacer(Modifier.height(10.dp))
                Text(
                    text = title,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = MiuixTheme.colorScheme.onBackground
                )
                Text(
                    text = if (isAlipay) "长按图片可保存到相册，点击图片打开支付宝捐赠"
                    else "长按图片可保存到相册，点击图片打开微信捐赠",
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(top = 6.dp, bottom = 14.dp)
                )
                val cardShape = remember { RoundedCornerShape(28.dp) }
                val qrShape = remember { RoundedCornerShape(22.dp) }
                val accent = MiuixTheme.colorScheme.primary
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .floatGlass(shape = cardShape, strong = true, elevation = 18.dp)
                        .combinedClickable(
                            onClick = { activity.openDonatePay(selected) },
                            onLongClick = { activity.saveQrImage(resId) }
                        )
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    // 收款码背后的柔光晕，弱化图片生硬边界
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .drawBehind {
                                val radius = size.minDimension * 0.64f
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colors = listOf(
                                            accent.copy(alpha = 0.18f),
                                            accent.copy(alpha = 0.06f),
                                            Color.Transparent
                                        ),
                                        center = Offset(size.width / 2f, size.height / 2f),
                                        radius = radius
                                    ),
                                    radius = radius,
                                    center = Offset(size.width / 2f, size.height / 2f)
                                )
                            }
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        // 圆角白底相框：保留二维码可扫描的对比度，同时圆润边缘融入毛玻璃卡片
                        Box(
                            modifier = Modifier
                                .clip(qrShape)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.White, Color(0xFFFFF6FB))
                                    ),
                                    qrShape
                                )
                                .border(
                                    width = 1.2.dp,
                                    brush = Brush.linearGradient(
                                        listOf(
                                            Color.White,
                                            accent.copy(alpha = 0.28f),
                                            Color.White.copy(alpha = 0.85f)
                                        )
                                    ),
                                    shape = qrShape
                                )
                                .padding(12.dp)
                        ) {
                            Image(
                                painter = painterResource(resId),
                                contentDescription = title,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.width(244.dp)
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = if (isAlipay) "支付宝收款码" else "微信收款码",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                val other = if (isAlipay) "微信" else "支付宝"
                ArrowPreference(
                    title = "切换到$other",
                    summary = "选择其他捐赠方式",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { channel = if (isAlipay) "wechat" else "alipay" }
                )
            }
        }
    }
}
