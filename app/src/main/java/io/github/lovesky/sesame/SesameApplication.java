package io.github.lovesky.sesame;

import android.app.Application;
import android.content.Context;

import io.github.libxposed.service.XposedService;
import io.github.libxposed.service.XposedServiceHelper;
import io.github.lovesky.sesame.data.RunType;
import io.github.lovesky.sesame.data.ViewAppInfo;

/**
 * 模块自身 App 进程的 Application。
 * <p>
 * libxposed / LSPosed 在本模块「已被 LSPosed 启用」时，会通过模块 APK 内的 XposedProvider
 * 把 XposedService 推送到本进程；收到 onServiceBind 即代表已启用，
 * 与支付宝是否运行、是否加载配置都无关。
 */
public class SesameApplication extends Application implements XposedServiceHelper.OnServiceListener {

    private static volatile Context appContext;

    public static Context getContext() {
        return appContext;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        appContext = getApplicationContext();
        XposedServiceHelper.registerListener(this);
    }

    @Override
    public void onServiceBind(XposedService service) {
        android.util.Log.i("SesameX", "onServiceBind framework=" + service.getFrameworkName()
                + " scope=" + service.getScope());
        ViewAppInfo.setRunTypeByCode(RunType.MODEL.getCode());
    }

    @Override
    public void onServiceDied(XposedService service) {
        android.util.Log.i("SesameX", "onServiceDied");
        ViewAppInfo.setRunTypeByCode(RunType.DISABLE.getCode());
    }
}
