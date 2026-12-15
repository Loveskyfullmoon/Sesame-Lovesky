package io.github.aw1y2z.sesame.ui.miuix

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import io.github.aw1y2z.sesame.data.ModelGroup
import io.github.aw1y2z.sesame.util.Log

/** 各模块对应的支付宝入口 appId（用于「打开支付宝页面」按钮）。 */
internal fun alipayPageForGroup(group: ModelGroup?): String? {
    if (group == null) return null
    return when (group) {
        ModelGroup.FOREST, ModelGroup.FRIEND, ModelGroup.PROTECT, ModelGroup.SPECIES ->
            "alipays://platformapi/startapp?appId=60000002"
        ModelGroup.FARM -> "alipays://platformapi/startapp?appId=66666674"
        ModelGroup.STALL -> "alipays://platformapi/startapp?appId=68687809"
        ModelGroup.OCEAN -> "alipays://platformapi/startapp?appId=2021003115672468"
        ModelGroup.SPORTS -> "alipays://platformapi/startapp?appId=2021002116659397"
        else -> null
    }
}

/**
 * 单个模块自己的活动首页（用于模块开关左边的「进入」按钮）。
 *
 * 只有确实存在对应活动的模块才返回地址，其余返回 null，界面上不显示按钮。
 *
 * 芝麻粒游乐记与体育游乐记是同一个 alisports 小程序（appId 2018073060792690）里的两个页面：
 * 体育是 pages/dog-play-page/index，芝麻粒是 pages/sesame-dog-play-page/index，
 * 不带 page 参数只会落到默认的体育页，所以这里必须显式指定 page 才能直达芝麻粒。
 */
internal fun alipayPageForModel(modelCode: String?): String? {
    if (modelCode == null) return null
    return when (modelCode) {
        "SesameDog" ->
            "alipays://platformapi/startapp?appId=2018073060792690&page=pages/sesame-dog-play-page/index"
        // 天天赚现金（赚现金小程序）：分享口令解析出的真实入口。
        // appId 2060090000407009 是「赚现金」小程序，H5 首页 180020010001297409，
        // caprMode=sync 是分享链路带过来的参数，去掉会落到活动页而不是首页。
        "DailyCash" ->
            "alipays://platformapi/startapp?appId=2060090000407009&url=" +
                Uri.encode("https://render.alipay.com/p/yuyan/180020010001297409/index.html?caprMode=sync")
        else -> null
    }
}

internal fun openAlipayPage(context: Context, url: String) {
    try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    } catch (e: Throwable) {
        Toast.makeText(context, "打开失败：支付宝未安装或页面不支持", Toast.LENGTH_SHORT).show()
        Log.printStackTrace(e)
    }
}
