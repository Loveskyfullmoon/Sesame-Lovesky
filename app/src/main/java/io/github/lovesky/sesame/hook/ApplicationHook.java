package io.github.lovesky.sesame.hook;

import static io.github.lovesky.sesame.hook.SimplePageManager.addHandler;
import static io.github.lovesky.sesame.hook.SimplePageManager.enableWindowMonitoring;
import io.github.lovesky.sesame.hook.CaptchaHook;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlarmManager;
import android.app.Application;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.Process;

import io.github.lovesky.sesame.util.compat.XC_MethodHook;

import io.github.lovesky.sesame.util.XHelpers;
import io.github.lovesky.sesame.util.compat.XC_LoadPackage;

import java.util.Objects;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;

import io.github.lovesky.sesame.util.compat.XC_MethodReplacement;
import io.github.lovesky.sesame.BuildConfig;
import io.github.lovesky.sesame.data.ConfigV2;
import io.github.lovesky.sesame.data.Model;
import io.github.lovesky.sesame.data.ModelGroup;
import io.github.lovesky.sesame.data.RunType;
import io.github.lovesky.sesame.data.TokenConfig;
import io.github.lovesky.sesame.data.ViewAppInfo;
import io.github.lovesky.sesame.data.task.BaseTask;
import io.github.lovesky.sesame.data.task.ModelTask;
import io.github.lovesky.sesame.entity.AlipayVersion;
import io.github.lovesky.sesame.entity.FriendWatch;
import io.github.lovesky.sesame.entity.RpcEntity;
import io.github.lovesky.sesame.model.base.TaskCommon;
import io.github.lovesky.sesame.model.extensions.TestRpc;
import io.github.lovesky.sesame.model.normal.base.BaseModel;
import io.github.lovesky.sesame.model.task.antForest.AntForestV2;
import io.github.lovesky.sesame.model.task.friend.FriendAddRunner;
import io.github.lovesky.sesame.model.task.friend.FriendManageModel;
import io.github.lovesky.sesame.model.task.antMember.AntMemberRpcCall;
import io.github.lovesky.sesame.model.task.manual.ManualTaskRunner;
import io.github.lovesky.sesame.rpc.bridge.NewRpcBridge;
import io.github.lovesky.sesame.rpc.bridge.OldRpcBridge;
import io.github.lovesky.sesame.data.AppConfig;
import io.github.lovesky.sesame.rpc.bridge.RpcBridge;
import io.github.lovesky.sesame.rpc.bridge.RpcVersion;
import io.github.lovesky.sesame.rpc.intervallimit.RpcIntervalLimit;
import io.github.lovesky.sesame.util.ClassUtil;
import io.github.lovesky.sesame.util.FileUtil;
import io.github.lovesky.sesame.util.Log;
import io.github.lovesky.sesame.util.NotificationUtil;
import io.github.lovesky.sesame.util.PermissionUtil;
import io.github.lovesky.sesame.util.RunGeneration;
import io.github.lovesky.sesame.util.Statistics;
import io.github.lovesky.sesame.util.Status;
import io.github.lovesky.sesame.util.StringUtil;
import io.github.lovesky.sesame.util.TimeUtil;
import io.github.lovesky.sesame.util.UpdateMigrator;
import io.github.lovesky.sesame.util.idMap.UserIdMap;
import lombok.Getter;

import androidx.annotation.NonNull;
import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface;

public class ApplicationHook extends XposedModule {

    private static final String TAG = ApplicationHook.class.getSimpleName();

    @Getter
    private static final String modelVersion = BuildConfig.VERSION_NAME;

    // 回调对象可能是 JDK Proxy，用 IdentityHashMap 避免 put/get 触发其 hashCode()
    private static final Map<Object, Object[]> rpcHookMap = Collections.synchronizedMap(new IdentityHashMap<>());

    private static final Map<String, PendingIntent> wakenAtTimeAlarmMap = new ConcurrentHashMap<>();

    @Getter
    private static volatile ClassLoader classLoader = null;

    @Getter
    private static volatile Object microApplicationContextObject = null;

    // 新增：全局静态变量，存储当前进程名
    public static volatile String processName; // 供其他方法（如 startIfNeeded）调用

    /** 模块 App 自己的包名：须与 app/build.gradle 的 applicationId 一致，用于校验广播发送方 */
    private static final String MODULE_PACKAGE_NAME = "io.github.lovesky.sesame";
    /** adb shell 的 uid：`adb shell am broadcast` 以它发送，放行以便命令行调试 */
    private static final int SHELL_UID = 2000;

    @Getter
    private static volatile Context context = null; // 全局上下文，对应 Kotlin 的 appContext
    @SuppressLint("StaticFieldLeak")
    private static volatile Service service; // 目标 Service 实例，也是 Context 子类

    @Getter
    private static volatile AlipayVersion alipayVersion = new AlipayVersion("");

    public static String getAlipayVersionString() {
        AlipayVersion ver = alipayVersion;
        return ver == null ? "" : ver.getVersionString();
    }

    @Getter
    private static volatile boolean hooked = false;

    private static volatile boolean init = false;

    /** 标记一次重载是否正在进行，避免重载期间被主线程反复丢后台线程造成重复初始化 */
    private static volatile boolean initializing = false;

    private static volatile Calendar dayCalendar;

    @Getter
    private static volatile boolean offline = false;

    @Getter
    private static final AtomicInteger reLoginCount = new AtomicInteger(0);

    @Getter
    private static Handler mainHandler;

    private static BaseTask mainTask;

    /** 上一次主任务真正开始执行的时间与账号：跨重载保留，用于防 2 秒内重复执行；换号/重载后必须允许立即执行。 */
    private static volatile long mainTaskLastExecTime = 0L;
    private static volatile String mainTaskLastUid = null;

    private static RpcBridge rpcBridge;

    @Getter
    private static RpcVersion rpcVersion;

    private static PowerManager.WakeLock wakeLock;

    private static PendingIntent alarm0Pi;

    private static XC_MethodHook.Unhook rpcRequestUnhook;

    private static XC_MethodHook.Unhook rpcResponseUnhook;

    private static BroadcastReceiver broadcastReceiver = null;

    private static volatile boolean broadcastReceiverRegistered = false;

    /** 主进程"模块初始化开始"标记是否已打印（供日志查看器按轮分组，每个主进程加载周期只打一次） */
    private static volatile boolean initStartLogged = false;

    public static void setOffline(boolean offline) {
        ApplicationHook.offline = offline;
    }

    /**
     * 当前支付宝主进程是否处于前台。
     * <p>模块在后台自动跑任务时如果直接 startActivity 拉起 H5/小游戏容器，会把整个支付宝任务栈
     * 顶到前台，遮挡用户正在用的其他应用。后台场景应先跳过，等支付宝回到前台再执行。
     */
    public static boolean isAlipayForeground() {
        try {
            Context ctx = context;
            if (ctx == null) {
                return true;
            }
            android.app.ActivityManager am =
                    (android.app.ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
            if (am == null) {
                return true;
            }
            int pid = android.os.Process.myPid();
            java.util.List<android.app.ActivityManager.RunningAppProcessInfo> list = am.getRunningAppProcesses();
            if (list != null) {
                for (android.app.ActivityManager.RunningAppProcessInfo info : list) {
                    if (info != null && info.pid == pid) {
                        return info.importance <= android.app.ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return true;
    }

    @Override
    public void onModuleLoaded(@NonNull XposedModuleInterface.ModuleLoadedParam param) {
        XHelpers.init(this);
        log(4, TAG, "event=module_loaded api=" + getApiVersion()
                + " framework=" + getFrameworkName() + " version=" + getFrameworkVersion());
        try {
            // 先导入旧模块当天日志，再写本进程第一条日志，保证导入内容排在新日志之前
            FileUtil.importLegacyTodayLogs();
            // 主进程模块加载起点标记：置于 AppConfig.load 之前，供 App 日志查看器把整个
            // 加载阶段（hook/CaptchaHook/加载完成等）归到其后一轮执行的开头，而非上一轮末尾。
            // 仅主进程打印，避免各子进程刷噪声；与 handleLoadPackage 内的兜底打印共用去重标志
            if (ClassUtil.PACKAGE_NAME.equals(getCurrentProcessName(ClassUtil.PACKAGE_NAME)) && !initStartLogged) {
                initStartLogged = true;
                Log.i("模块初始化开始");
            }
            // 读取与 App 共享的日志开关配置，使各分项开关在本进程真正生效
            AppConfig.load();
            // 模块已在 LSPosed 中启用：onModuleLoaded 被调用即代表已启用，
            // 直接标记为已激活（与是否打开 / hook 支付宝无关）
            ViewAppInfo.setRunTypeByCode(RunType.MODEL.getCode());
            // 若 UI 已启动，发同进程广播实时刷新界面
            Application app = (Application) Class.forName("android.app.ActivityThread")
                    .getMethod("currentApplication").invoke(null);
            if (app != null) {
                app.sendBroadcast(new Intent("io.github.lovesky.sesame.lovesky.status"));
            }
        } catch (Throwable t) {
            // 模块激活相关步骤（配置加载/激活标记/激活广播）失败必须可见，否则「模块没生效」毫无线索
            Log.printStackTrace(TAG + " onModuleLoaded", t);
        }
    }


    @Override
    public void onPackageReady(@NonNull XposedModuleInterface.PackageReadyParam param) {
        // 用真实进程名：支付宝每个子进程都会回调 onPackageReady，若直接拿包名当进程名，
        // 会绕过主进程判断，导致每个子进程都重复执行一遍 hook 与初始化（日志刷屏）
        XC_LoadPackage.LoadPackageParam lpparam = new XC_LoadPackage.LoadPackageParam();
        lpparam.packageName = param.getPackageName();
        lpparam.processName = getCurrentProcessName(param.getPackageName());
        lpparam.classLoader = param.getClassLoader();
        handleLoadPackage(lpparam);
    }

    /** 当前进程名；取不到时回退包名（行为同旧版） */
    private static String getCurrentProcessName(String fallback) {
        // 首选 /proc/self/cmdline：不依赖 ActivityThread 是否已完成 attach。
        // onModuleLoaded 等早期阶段 currentProcessName() 仍为空，会误回退包名，
        // 导致各子进程被当成主进程（重复初始化 / 加载标记刷屏）
        try {
            byte[] buf = new byte[256];
            int n;
            try (java.io.FileInputStream in = new java.io.FileInputStream("/proc/self/cmdline")) {
                n = in.read(buf);
            }
            if (n > 0) {
                int end = 0;
                while (end < n && buf[end] != 0) {
                    end++;
                }
                if (end > 0) {
                    String name = new String(buf, 0, end, java.nio.charset.StandardCharsets.UTF_8).trim();
                    if (!name.isEmpty()) {
                        return name;
                    }
                }
            }
        } catch (Throwable ignored) {
            // 读取失败时落到 ActivityThread 反射
        }
        try {
            Object processName = Class.forName("android.app.ActivityThread")
                    .getMethod("currentProcessName").invoke(null);
            if (processName instanceof String && !((String) processName).isEmpty()) {
                return (String) processName;
            }
            Log.i(TAG, "getCurrentProcessName empty, fallback=" + fallback);
        } catch (Throwable t) {
            Log.i(TAG, "getCurrentProcessName failed, fallback=" + fallback);
        }
        return fallback;
    }

    private static volatile boolean mtopLoaderHookInstalled = false;
    /** 已挂过 MTOP 捕获 hook 的 ClassLoader（弱引用）：重复调用不再叠第二层 hook */
    private static final java.util.Set<ClassLoader> mtopCaptureHookedLoaders =
            java.util.Collections.newSetFromMap(new java.util.WeakHashMap<ClassLoader, Boolean>());
    private static final ThreadLocal<Boolean> mtopHookGuard = new ThreadLocal<>();

    /** 支付宝的 mtopsdk 可能由插件 ClassLoader 加载，必须等真实类加载后再 hook。 */
    private static void installMtopLoaderHook() {
        if (mtopLoaderHookInstalled) {
            return;
        }
        mtopLoaderHookInstalled = true;
        try {
            XHelpers.findAndHookMethod(ClassLoader.class, "loadClass", String.class, boolean.class,
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            try {
                                Object name = param.args != null && param.args.length > 0 ? param.args[0] : null;
                                if (!(name instanceof String)) {
                                    return;
                                }
                                String cn = (String) name;
                                if (!cn.equals("mtopsdk.mtop.intf.MtopBuilder")
                                        && !cn.equals("mtopsdk.mtop.intf.Mtop")) {
                                    return;
                                }
                                Object result = param.getResult();
                                if (result instanceof Class) {
                                    installMtopCaptureHooks(((Class<?>) result).getClassLoader());
                                }
                            } catch (Throwable ignored) {
                            }
                        }
                    });
            try {
                // 部分宿主/插件用单参 loadClass 或 BaseDexClassLoader.findClass
                XHelpers.findAndHookMethod(ClassLoader.class, "loadClass", String.class,
                        new XC_MethodHook() {
                            @Override
                            protected void afterHookedMethod(MethodHookParam param) {
                                onMtopClassLoaded(param);
                            }
                        });
            } catch (Throwable ignored) {
            }
            try {
                Class<?> baseDex = Class.forName("dalvik.system.BaseDexClassLoader");
                XHelpers.findAndHookMethod(baseDex, "findClass", String.class, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        onMtopClassLoaded(param);
                    }
                });
            } catch (Throwable ignored) {
            }
            Log.i("MTOP loader hook installed");
        } catch (Throwable t) {
            Log.err(TAG, "installMtopLoaderHook err:", t);
        }
    }

    /** MtopBuilder 是否已能用宿主 ClassLoader 主动加载（主动加载成功就永不挂 loadClass） */
    private static volatile boolean mtopBuilderLocated = false;

    /**
     * 启动期定位 MtopBuilder：先用宿主 ClassLoader 主动 {@code Class.forName}，绕开
     * {@code ClassLoader.loadClass} hook——那是全进程最热的方法，在 FPA/LSPatch 的 Vector
     * 引擎下挂上去会把支付宝启动拖死（黑屏 + 进程被 SIGKILL）。
     * <p>只有主动加载确实拿不到类来自（类由独立插件 ClassLoader 加载）时，才延迟 8 秒补挂
     * loadClass 监听；补挂前再主动试一次，宿主起来后类往往已经可加载，能省掉这次 hot hook。
     */
    private static void ensureMtopBuilderLocated(ClassLoader cl) {
        if (tryLocateMtopBuilder(cl)) {
            Log.i("MTOP 类已由主 ClassLoader 加载，跳过 loadClass hook");
            return;
        }
        Log.i("MTOP 类未在主 ClassLoader，延迟 8s 补检查（仍失败才挂 loadClass 监听）");
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            try {
                if (tryLocateMtopBuilder(cl)) {
                    Log.i("MTOP 类在 8s 补检查时可主动加载，仍然跳过 loadClass hook");
                    installMtopCaptureHooks(cl);
                    return;
                }
                installMtopLoaderHook();
            } catch (Throwable ignored) {
            }
        }, 8000L);
    }

    /** 主动加载 Mtop 相关类（不挂 hook，只判定类是否已可由该 ClassLoader 加载）。 */
    private static boolean tryLocateMtopBuilder(ClassLoader cl) {
        if (cl == null) {
            return false;
        }
        boolean located = false;
        try {
            located = Class.forName("mtopsdk.mtop.intf.MtopBuilder", false, cl) != null;
        } catch (Throwable ignored) {
        }
        if (!located) {
            try {
                located = Class.forName("mtopsdk.mtop.intf.Mtop", false, cl) != null;
            } catch (Throwable ignored) {
            }
        }
        mtopBuilderLocated = located;
        return located;
    }

    /**
     * 抓包相关的类加载监听统一入口：只有「抓包记录」开关打开时才挂。
     * <p>启动后 10 秒补检查一次、以及 UI 中途把开关打开时（reloadConfig 广播）都调这里，
     * 保证关状态启动不挂 hot hook，开了也能补挂上。
     */
    public static void ensureCaptureClassLoadHooks() {
        try {
            if (!Boolean.TRUE.equals(AppConfig.INSTANCE.getEnableDebugLog())) {
                return;
            }
            MiniProgramCaptureHook.ensureDeferredHookIfEnabled();
        } catch (Throwable ignored) {
        }
    }

    private static void onMtopClassLoaded(XC_MethodHook.MethodHookParam param) {
        try {
            Object name = param.args != null && param.args.length > 0 ? param.args[0] : null;
            if (!(name instanceof String)) {
                return;
            }
            String cn = (String) name;
            if (!cn.equals("mtopsdk.mtop.intf.MtopBuilder")
                    && !cn.equals("mtopsdk.mtop.intf.Mtop")) {
                return;
            }
            Object result = param.getResult();
            if (result instanceof Class) {
                installMtopCaptureHooks(((Class<?>) result).getClassLoader());
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * 捕获宿主真实使用的 MtopBuilder：芝麻粒游乐记/体育游乐记需要复用宿主的
     * appKey、session、签名与设备环境，不能自己 new 一个空壳 Mtop。
     * <p>hook syncRequest/asyncRequest 的全部重载；再兜底 hook 静态 Mtop.build。
     */
    /** 供 MtopSender 在捕获到真实 Mtop 实例后，用该实例的 ClassLoader 补装 hook */
    public static void ensureMtopHooks(ClassLoader cl) {
        installMtopCaptureHooks(cl);
    }

    /**
     * 采样 mtop 响应里与"实名/资料页"相关的字段，只打印命中项，避免拖慢宿主。
     * <p>用于定位"真实姓名：未认证 / 已认证"这类资料页字段的真实接口与字段名，
     * 命中条件极窄（必须出现 realName / realNameStatus / certified 等关键字），
     * 单条截断 1600 字符，不会像全量 dump 那样把支付宝拖死。
     */
    private static void sampleMtopResponse(Object resp) {
        // 热路径：只在抓包记录打开时做响应字符串扫描，平时直接返回
        if (resp == null || !Boolean.TRUE.equals(AppConfig.INSTANCE.getEnableDebugLog())) {
            return;
        }
        Object body = null;
        try {
            java.lang.reflect.Method m = resp.getClass().getMethod("getDataJsonObject");
            m.setAccessible(true);
            body = m.invoke(resp);
        } catch (Throwable ignored) {
        }
        if (body == null) {
            return;
        }
        String s = String.valueOf(body);
        boolean hit = s.contains("realName") || s.contains("realNameStatus")
                || s.contains("realNameVisable") || s.contains("certified")
                || s.contains("realname") || s.contains("realNameAuth");
        if (!hit) {
            return;
        }
        String api = "";
        try {
            java.lang.reflect.Method g = resp.getClass().getMethod("getApi");
            g.setAccessible(true);
            Object a = g.invoke(resp);
            api = a == null ? "" : String.valueOf(a);
        } catch (Throwable ignored) {
        }
        String text = s.length() > 1600 ? s.substring(0, 1600) + "...(len=" + s.length() + ")" : s;
        Log.debug("[MTOP-PROFILE] api=" + api + " body=" + text);
    }

    private static void installMtopCaptureHooks(ClassLoader cl) {
        if (cl == null || Boolean.TRUE.equals(mtopHookGuard.get())) {
            return;
        }
        // 启动路径(attach)、4s 重试、8s 补检查、MtopSender 回调都会走到这里，
        // 同一个 ClassLoader 只挂一次，避免请求被重复捕获两层
        if (mtopCaptureHookedLoaders.contains(cl)) {
            return;
        }
        mtopHookGuard.set(Boolean.TRUE);
        try {
            Class<?> builderClass = XHelpers.findClassIfExists("mtopsdk.mtop.intf.MtopBuilder", cl);
            if (builderClass != null) {
                int hooked = 0;
                // 构造器兜底：有些宿主只 new MtopBuilder，不走 syncRequest 的 hook
                for (java.lang.reflect.Constructor<?> ctor : builderClass.getDeclaredConstructors()) {
                    try {
                        ctor.setAccessible(true);
                        XHelpers.hookMember(ctor, new XC_MethodHook() {
                            @Override
                            protected void afterHookedMethod(MethodHookParam param) {
                                try {
                                    MtopSender.captureBuilder(param.thisObject, param.args);
                                } catch (Throwable ignored) {
                                }
                            }
                        });
                        hooked++;
                    } catch (Throwable ignored) {
                    }
                }
                for (java.lang.reflect.Method m : builderClass.getDeclaredMethods()) {
                    String n = m.getName();
                    if (!n.equals("syncRequest") && !n.equals("asyncRequest")
                            && !n.startsWith("syncRequest") && !n.startsWith("asyncRequest")) {
                        continue;
                    }
                    try {
                        m.setAccessible(true);
                        XHelpers.hookMember(m, new XC_MethodHook() {
                            @Override
                            protected void afterHookedMethod(MethodHookParam param) {
                                try {
                                    MtopSender.captureBuilder(param.thisObject, param.args);
                                } catch (Throwable ignored) {
                                }
                                try {
                                    sampleMtopResponse(param.getResult());
                                } catch (Throwable ignored) {
                                }
                            }
                        });
                        hooked++;
                    } catch (Throwable ignored) {
                    }
                }
                if (hooked > 0) {
                    mtopCaptureHookedLoaders.add(cl);
                    Log.i("MTOP capture hooks=" + hooked + " proc=" + processName);
                }
            }
            Class<?> mtopClass = XHelpers.findClassIfExists("mtopsdk.mtop.intf.Mtop", cl);
            if (mtopClass != null) {
                for (java.lang.reflect.Method m : mtopClass.getDeclaredMethods()) {
                    if (!m.getName().equals("build")
                            || !java.lang.reflect.Modifier.isStatic(m.getModifiers())) {
                        continue;
                    }
                    try {
                        m.setAccessible(true);
                        XHelpers.hookMember(m, new XC_MethodHook() {
                            @Override
                            protected void beforeHookedMethod(MethodHookParam param) {
                                try {
                                    Object arg = param.args != null && param.args.length > 0
                                            ? param.args[0] : null;
                                    if (arg != null && arg.getClass().getName()
                                            .equals("mtopsdk.mtop.intf.MtopBuilder")) {
                                        MtopSender.captureBuilder(arg, param.args);
                                    }
                                } catch (Throwable ignored) {
                                }
                            }
                        });
                    } catch (Throwable ignored) {
                    }
                }
            }
        } catch (Throwable t) {
            Log.err(TAG, "installMtopCaptureHooks err:", t);
        } finally {
            mtopHookGuard.remove();
        }
    }

    /** :lite* 容器进程的授权码代取 worker 是否已启动（每个进程只起一个） */
    private static final java.util.concurrent.atomic.AtomicBoolean AUTH_CODE_WORKER_STARTED =
            new java.util.concurrent.atomic.AtomicBoolean(false);

    /**
     * 在 :lite* 容器进程里启动授权码代取 worker：轮询文件通道的待取请求，
     * 用容器环境反射取码并写回结果；每个请求只处理一次（无论成败都消费）。
     */
    private static void startAuthCodeWorker(final ClassLoader loader, final String processName) {
        if (loader == null || !AUTH_CODE_WORKER_STARTED.compareAndSet(false, true)) {
            return;
        }
        try {
            classLoader = loader;
            AuthCodeHelper.init(loader);
            Thread worker = new Thread(() -> {
                while (!Thread.currentThread().isInterrupted()) {
                    try {
                        // 授权码短时有效且主进程会轮询等待，轮询间隔缩短到 400ms 降低取码延迟
                        Thread.sleep(400L);
                        for (String appId : AuthCodeBridge.pending()) {
                            try {
                                String code = AuthCodeHelper.fetchDirect(appId);
                                if (code != null && !code.isEmpty()) {
                                    AuthCodeBridge.put(appId, code);
                                    Log.record("授权码桥✅[" + processName + "][" + appId + "]");
                                }
                            } finally {
                                // 每个请求只取一次：失败或缓存过期也消费掉，避免每 1.5 秒重复取码
                                AuthCodeBridge.consume(appId);
                            }
                        }
                    } catch (InterruptedException e) {
                        return;
                    } catch (Throwable ignored) {
                    }
                }
            }, "Sesame-AuthCode");
            worker.setDaemon(true);
            worker.start();
            Log.i(TAG, "authcode worker started proc=" + processName);
        } catch (Throwable t) {
            AUTH_CODE_WORKER_STARTED.set(false);
            Log.err(TAG, "startAuthCodeWorker err:", t);
        }
    }

    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        // 先提取进程名并赋值给全局变量
        processName = lpparam.processName; // 新增：将 Xposed 提供的进程名赋值给全局变量
        // 支付宝自带“后台进程重置”（BackgroundReceiver→ProcessReset→CleanUtil.killSelf）会在后台把
        // 同一 UID 下所有进程一起 SIGKILL，且不再自动拉起；主进程、:push、:lite 等每个进程都要挂拦截
        if (ClassUtil.PACKAGE_NAME.equals(lpparam.packageName)) {
            AlipayKeepAliveGuard.install(lpparam.classLoader, lpparam.processName);
        }
        // 游戏 H5 容器可能运行在 :lite1 等独立子进程；只挂轻量的跨进程隐形 hook，不初始化主流程
        if (ClassUtil.PACKAGE_NAME.equals(lpparam.packageName) && lpparam.processName != null
                && lpparam.processName.startsWith(ClassUtil.PACKAGE_NAME + ":lite")) {
            LiteStealthHook.install(lpparam.classLoader);
            // 只有 :lite* 才是 ariver 容器，才有 Oauth2AuthCodeServiceImpl 的服务环境；
            // 主进程直取授权码为 null，这里起 worker 代主进程取码并经文件通道写回
            startAuthCodeWorker(lpparam.classLoader, lpparam.processName);
            return;
        }
        if (ClassUtil.PACKAGE_NAME.equals(lpparam.packageName) && ClassUtil.PACKAGE_NAME.equals(lpparam.processName)) {
            // 提前在锁内落标志：onPackageReady 与旧回调 handleLoadPackage 可能并发/重复触发，
            // 旧写法在方法末尾才置位，竞态下会重复执行整套 hook 与初始化
            synchronized (ApplicationHook.class) {
                if (hooked) {
                    return;
                }
                hooked = true;
            }
            classLoader = lpparam.classLoader;
            // 模块 App 删账号前靠 host.lock 判断宿主是否仍运行；注入进程持有到退出
            FileUtil.acquireHostLock();
            // 兜底：若 onModuleLoaded 未先行打印（理论上不会），这里补上加载起点标记，
            // 保证每个主进程加载周期有且仅有一条"模块初始化开始"
            if (!initStartLogged) {
                initStartLogged = true;
                Log.i("模块初始化开始");
            }

            XHelpers.findAndHookMethod(Application.class, "attach", Context.class, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) throws Throwable {
                    context = (Context) param.args[0];
                    alipayVersion = new AlipayVersion(context.getPackageManager().getPackageInfo(context.getPackageName(), 0).versionName);
                    try {
                        AlipayMiniMarkHelper.init(classLoader);
                        AuthCodeHelper.init(classLoader);
                        // 小程序抓包（游戏等小程序数据）：与日志页「抓包记录」共用开关。
                        // 默认关闭抓包时不再在 Application.attach 里同步挂载几十个 OkHttp/WebView 回调，
                        // 避免每次网络请求都经过抓包回调、以及启动瞬间大量反射 hook 拖慢支付宝（黑屏/卡顿）。
                        // 开启抓包后由 reloadConfig 广播即时安装；启动时若已开启，下面延迟补装一次。
                        // 全通道抓包已覆盖 OkHttp/WebSocket/H5/HttpURLConnection/WebView，旧的两个补丁不再挂载，避免重复记录
                        // 捕获宿主真实 MtopBuilder，供芝麻粒游乐记/体育游乐记主动发 MTOP 请求
                        // 不在启动期直接 hook ClassLoader.loadClass：这是全进程最热的方法，
                        // 挂上去后每一万次类加载都要多走一遍 hook 回调，在 FPA/LSPatch 的
                        // Vector 引擎下足以把支付宝启动拖死（表现为黑屏 + 进程被 SIGKILL）。
                        // 把非启动必需的抓包/MTOP 反射 hook 移出 attach 主路径，等首屏出来后再挂。
                        new Handler(Looper.getMainLooper()).postDelayed(() -> {
                            try {
                                if (isCaptureEnabled()) {
                                    MiniProgramCaptureHook.install(classLoader, processName);
                                    ensureCaptureClassLoadHooks();
                                }
                            } catch (Throwable ignored) {
                            }
                        }, 1500L);
                        new Handler(Looper.getMainLooper()).postDelayed(() -> {
                            try {
                                ensureMtopBuilderLocated(classLoader);
                                installMtopCaptureHooks(classLoader);
                            } catch (Throwable ignored) {
                            }
                        }, 2000L);
                        // 宿主 MTOP / HTTP 埋点观察点只用于抓包排障：默认关闭（抓包记录未开时不挂，
                        // 避免启动期反射 MTOP 服务与全局 URL.openConnection hook 拖慢宿主）。
                        new Handler(Looper.getMainLooper()).postDelayed(() -> {
                            try {
                                if (Boolean.TRUE.equals(AppConfig.INSTANCE.getEnableDebugLog())) {
                                    MtopTraceHook.schedule(classLoader, new Handler(Looper.getMainLooper()));
                                }
                            } catch (Throwable ignored) {
                            }
                        }, 1000L);
                        new Handler(Looper.getMainLooper()).postDelayed(() -> {
                            try {
                                if (Boolean.TRUE.equals(AppConfig.INSTANCE.getEnableDebugLog())) {
                                    HttpTraceHook.schedule(classLoader, new Handler(Looper.getMainLooper()));
                                }
                            } catch (Throwable ignored) {
                            }
                        }, 2000L);
                        // 抓包类加载监听从启动路径移出：启动 10 秒补检查一次，开关打开才挂。
                        // 中途在 UI 打开开关由 reloadConfig 广播再补一次（见 ensureCaptureClassLoadHooks）。
                        new Handler(Looper.getMainLooper()).postDelayed(() -> {
                            try {
                                ensureCaptureClassLoadHooks();
                            } catch (Throwable ignored) {
                            }
                        }, 10000L);
                        RpcDebugHook.ensureMainDiagnostics(classLoader);
                        // 加好友参数捕获：延迟挂载，确保 RpcInvoker 已加载（手动加好友也能抓到）
                        new Handler(Looper.getMainLooper()).postDelayed(
                                () -> FriendAddRunner.installCaptureHook(), 6000L);
                        new Handler(Looper.getMainLooper()).postDelayed(
                                () -> FriendAddRunner.installCaptureHook(), 20000L);
                        new Handler(Looper.getMainLooper()).postDelayed(
                                () -> installMtopCaptureHooks(classLoader), 4000L);
                        // 启动时不再调用 getAuthCode：返回值本就被丢弃，而它在当前支付宝版本上必然失败
                        //（自建实例未走宿主依赖注入，内部 facade 为 null），只会在日志里留下噪音
                        // 直接同步调用：此前试过的异步写法未采用，勿据旧注释以为此处不阻塞
                        initSimplePageManager();
                    } catch (Exception e) {
                        Log.printStackTrace(e);
                    }
                    super.afterHookedMethod(param);
                }
            });
            try {
                XHelpers.findAndHookMethod("com.alipay.mobile.nebulaappproxy.api.rpc.H5AppRpcUpdate", classLoader, "matchVersion", classLoader.loadClass(ClassUtil.H5PAGE_NAME), Map.class, String.class, XC_MethodReplacement.returnConstant(false));
                Log.i(TAG, "hook matchVersion successfully");
            } catch (Throwable t) {
                Log.err(TAG, "hook matchVersion err:", t);
            }
            // 体育游乐记: 模块自己打开的 Nebula H5 容器 → 全屏透明 + 不挡触摸 + 不抢焦点。
            // 页面仍在真容器里跑, native 层「页面已打开」事件正常上报, 但用户看不见也点不到。
            // 只对模块刚发起的那一次打开生效(SesameSportsWindow.arm), 不会误伤用户自己划出的 H5。
            try {
                // 用 Instrumentation.callActivityOnResume 而不是 Activity.onResume:
                // XRiverActivity 这类容器会重写自己的 onResume, 未必回调 super, 那样 Activity.onResume
                // 的 hook 就漏了。callActivityOnResume 是 framework 统一入口, 任何 Activity 都必经。
                XHelpers.findAndHookMethod("android.app.Instrumentation", classLoader,
                        "callActivityOnResume", Activity.class, new XC_MethodHook() {
                            @Override
                            protected void beforeHookedMethod(MethodHookParam param) {
                                io.github.lovesky.sesame.model.task.sesameSports.SesameSportsWindow
                                        .applyIfArmed((Activity) param.args[0]);
                            }

                            @Override
                            protected void afterHookedMethod(MethodHookParam param) {
                                Activity act = (Activity) param.args[0];
                                io.github.lovesky.sesame.model.task.sesameSports.SesameSportsWindow
                                        .reinforce(act);
                                io.github.lovesky.sesame.model.task.sesameSports.SesameSportsWindow
                                        .reinforceDelayed(act);
                            }
                        });
                Log.i(TAG, "hook Instrumentation.callActivityOnResume(invisible h5) successfully");
            } catch (Throwable t) {
                Log.err(TAG, "hook invisible h5 err:", t);
            }
            // 登录/启动入口 Activity 的 onResume 统一处理：重载、切号、以及离线后重新登录恢复。
            // 当前支付宝实际回到前台的是 com.eg.android.AlipayGphone.AlipayLogin（不一定自己声明 onResume），
            // 只 hook quinox.LauncherActivity 会漏掉它，导致 reLogin 后 offline 永远清不掉；
            // 改为在 Activity.onResume 上按类名过滤，兼容不同支付宝版本的入口 Activity。
            try {
                XHelpers.findAndHookMethod(Activity.class, "onResume", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        Object activity = param.thisObject;
                        if (!(activity instanceof Activity)) {
                            return;
                        }
                        String name = activity.getClass().getName();
                        if (ClassUtil.CURRENT_USING_ACTIVITY.equals(name) || name.endsWith(".LauncherActivity")) {
                            handleLoginActivityResume((Activity) activity);
                        }
                    }
                });
                Log.i(TAG, "hook login successfully");
            } catch (Throwable t) {
                Log.err(TAG, "hook login err:", t);
            }
            try {
                XHelpers.findAndHookMethod("android.app.Service", classLoader, "onCreate", new XC_MethodHook() {

                    @SuppressLint({"WakelockTimeout", "UnsafeDynamicallyLoadedCode"})
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        // 1. 获取目标 Service 实例（appService 是 Service 子类，也是 Context 类型）
                        Service appService = (Service) param.thisObject;
                        if (!ClassUtil.CURRENT_USING_SERVICE.equals(appService.getClass().getCanonicalName())) {
                            return;// 非目标 Service，直接返回，保障只处理支付宝前台服务
                        }

                        // 2. 兜底赋值全局 context（对应 Kotlin appContext 的二次赋值）
                        context = appService.getApplicationContext(); // 获取应用全局上下文，更新全局变量
                        service = appService; // 存储 Service 实例，供后续复用

                        // 3. 调用 registerBroadcastReceiver，传入参数 Context（appService）
                        // 这里的 appService 就是对应 Kotlin registerBroadcastReceiver(appContext!!) 的参数
                        registerBroadcastReceiver(appService);

                        // 主动通知 App 本模块已被 LSPosed 启用并注入支付宝，用于显示「已激活」
                        try {
                            appService.sendBroadcast(new Intent("io.github.lovesky.sesame.lovesky.status"));
                        } catch (Throwable t) {
                            // 广播失败会导致 UI 迟迟显示「未激活」，留一行便于排查
                            Log.i(TAG, "发送激活状态广播失败: " + t);
                        }

                        Log.i(TAG, "Service onCreate");
                        context = appService.getApplicationContext();
                        service = appService;
                        // 载入游戏协议映射（模块自带 games.json）；失败只影响扩展游戏，内置条目不受影响
                        try {
                            io.github.lovesky.sesame.model.task.antGame.GameTask.load();
                        } catch (Throwable t) {
                            Log.err(TAG, "GameTask.load err:", t);
                        }
                        mainHandler = new Handler(Looper.getMainLooper());
                        mainTask = BaseTask.newInstance("MAIN_TASK", new Runnable() {

                            private volatile long lastExecTime = 0;

                            @Override
                            public void run() {
                                int checkInterval = 0;
                                try {
                                    checkInterval = BaseModel.getCheckInterval().getValue();
                                    if (!init) {
                                        return;
                                    }
                                    Log.record("应用版本：" + alipayVersion.getVersionString());
                                    Log.record("模块版本：" + modelVersion);
                                    Log.record("开始执行");
                                    String execUid = UserIdMap.getCurrentUid();
                                    boolean sameExecUid = execUid != null && execUid.equals(mainTaskLastUid);
                                    if (sameExecUid && mainTaskLastExecTime + 2000 > System.currentTimeMillis()) {
                                        Log.record("执行间隔较短，跳过执行");
                                        execDelayedHandler(checkInterval);
                                        return;
                                    }
                                    updateDay();
                                    String targetUid = getUserId();
                                    String currentUid = UserIdMap.getCurrentUid();
                                    if (targetUid == null || currentUid == null) {
                                        Log.record("用户为空，放弃执行");
                                        reLogin();
                                        return;
                                    }
                                    if (!targetUid.equals(currentUid)) {
                                        Log.record("开始切换用户");
                                        Toast.show("开始切换用户");
                                        reLogin();
                                        return;
                                    }
                                    if (RunGeneration.isStale()) {
                                        return;
                                    }
                                    // 本轮 check 的起点单独留一份：waitTime 只依赖它，不再依赖会被后续重写的 lastExecTime
                                    long checkStartTimestamp = System.currentTimeMillis();
                                    mainTaskLastExecTime = checkStartTimestamp;
                                    mainTaskLastUid = currentUid;
                                    try {
                                        FutureTask<Boolean> checkTask = new FutureTask<>(AntMemberRpcCall::check);
                                        Thread checkThread = new Thread(checkTask);
                                        checkThread.start();
                                        if (!checkTask.get(CHECK_TIMEOUT_MS, TimeUnit.MILLISECONDS)) {
                                            if (RunGeneration.isStale()) {
                                                return;
                                            }
                                            long waitTime = CHECK_TIMEOUT_MS - (System.currentTimeMillis() - checkStartTimestamp);
                                            if (waitTime > 0) {
                                                try {
                                                    Thread.sleep(waitTime);
                                                } catch (InterruptedException interrupted) {
                                                    Thread.currentThread().interrupt();
                                                    return;
                                                }
                                            }
                                            if (RunGeneration.isStale()) {
                                                return;
                                            }
                                            Log.record("执行失败：检查超时");
                                            reLogin();
                                            return;
                                        }
                                        reLoginCount.set(0);
                                    } catch (InterruptedException e) {
                                        // 重载/停止会中断本轮主任务线程：属于正常收尾，不能当验证失败去重登录，
                                        // 否则会把 offline 置 true 并反复拉起登录页，直到下一次重载前都无法恢复任务。
                                        if (RunGeneration.isStale()) {
                                            return;
                                        }
                                        Log.record("执行失败：检查中断");
                                        reLogin();
                                        return;
                                    } catch (TimeoutException e) {
                                        if (RunGeneration.isStale()) {
                                            return;
                                        }
                                        Log.record("执行失败：检查超时");
                                        reLogin();
                                        return;
                                    } catch (Exception e) {
                                        if (RunGeneration.isStale()) {
                                            return;
                                        }
                                        Log.record("执行失败：检查异常");
                                        reLogin();
                                        Log.printStackTrace(TAG, e);
                                        return;
                                    }
                                    TaskCommon.update();
                                    ModelTask.startAllTask(false);
                                    if (RunGeneration.isStale()) {
                                        return;
                                    }
                                    lastExecTime = System.currentTimeMillis();
                                    mainTaskLastExecTime = lastExecTime;
                                    mainTaskLastUid = UserIdMap.getCurrentUid();

                                    try {
                                        List<String> execAtTimeList = BaseModel.getExecAtTimeList().getValue();
                                        if (execAtTimeList != null) {
                                            Calendar lastExecTimeCalendar = TimeUtil.getCalendarByTimeMillis(lastExecTime);
                                            Calendar nextExecTimeCalendar = TimeUtil.getCalendarByTimeMillis(lastExecTime + checkInterval);
                                            for (String execAtTime : execAtTimeList) {
                                                Calendar execAtTimeCalendar = TimeUtil.getTodayCalendarByTimeStr(execAtTime);
                                                if (execAtTimeCalendar != null && lastExecTimeCalendar.compareTo(execAtTimeCalendar) < 0 && nextExecTimeCalendar.compareTo(execAtTimeCalendar) > 0) {
                                                    Log.record("设置定时执行:" + execAtTime);
                                                    execDelayedHandler(execAtTimeCalendar.getTimeInMillis() - lastExecTime);
                                                    FileUtil.clearLog();
                                                    return;
                                                }
                                            }
                                        }
                                    } catch (Exception e) {
                                        Log.err(TAG, "execAtTime err:", e);
                                    }

                                    execDelayedHandler(checkInterval);
                                    FileUtil.clearLog();
                                } catch (Exception e) {
                                    Log.record("执行异常:");
                                    Log.printStackTrace(e);
                                } finally {
                                    // 单链之下"本轮没人排期"就等于永久停摆：兜住 !init、各处 return 与未捕获异常。
                                    // 已作废的代际（重载/切号停用）不再补排期，否则旧代会覆盖新代的排期。
                                    if (!RunGeneration.isStale() && !tickScheduled) {
                                        execDelayedHandler(checkInterval > 0 ? checkInterval : FALLBACK_INTERVAL);
                                    }
                                }
                            }
                        });
                        dayCalendar = Calendar.getInstance();
                        Statistics.load();
                        FriendWatch.load();
                        if (initHandler(true)) {
                            init = true;
                        }
                    }
                });
                Log.i(TAG, "hook service onCreate successfully");
            } catch (Throwable t) {
                Log.err(TAG, "hook service onCreate err:", t);
            }
            try {
                XHelpers.findAndHookMethod("android.app.Service", classLoader, "onDestroy", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        Service service = (Service) param.thisObject;
                        if (!ClassUtil.CURRENT_USING_SERVICE.equals(service.getClass().getCanonicalName())) {
                            return;
                        }
                        Log.record("支付宝前台服务被销毁");
                        NotificationUtil.updateStatusText("支付宝前台服务被销毁");
                        destroyHandler(true);
                        FriendWatch.unload();
                        Statistics.unload();
                        restartByBroadcast();
                    }
                });
            } catch (Throwable t) {
                Log.err(TAG, "hook service onDestroy err:", t);
            }
            // ---- 宿主的前后台询问：默认仍按原逻辑"谎报"，唯独风控/滑块链路在真实后台时如实回答 ----
            // 原先这四个 hook 一律哄宿主"你在前台"，模块的后台任务（H5/RPC）才跑得动；
            // 副作用是滑块验证也被判定为可展示，而后台拿不到可见窗口 →
            // 滑块界面出不来、验证流程一直等用户滑动 → 切回支付宝即卡死。
            // 现在改为：先问宿主自己拿真值（callOriginal），只有"真在后台 + 询问方是风控/滑块链路"才说实话。
            try {
                XHelpers.findAndHookMethod("com.alipay.mobile.common.fgbg.FgBgMonitorImpl", classLoader, "isInBackground", new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        param.setResult(answerInBackgroundQuestion(param));
                    }
                });
            } catch (Throwable t) {
                Log.err(TAG, "hook FgBgMonitorImpl method 1 err:", t);
            }
            try {
                XHelpers.findAndHookMethod("com.alipay.mobile.common.fgbg.FgBgMonitorImpl", classLoader, "isInBackground", boolean.class, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        param.setResult(answerInBackgroundQuestion(param));
                    }
                });
            } catch (Throwable t) {
                Log.err(TAG, "hook FgBgMonitorImpl method 2 err:", t);
            }
            try {
                XHelpers.findAndHookMethod("com.alipay.mobile.common.fgbg.FgBgMonitorImpl", classLoader, "isInBackgroundV2", new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        param.setResult(answerInBackgroundQuestion(param));
                    }
                });
            } catch (Throwable t) {
                Log.err(TAG, "hook FgBgMonitorImpl method 3 err:", t);
            }
            try {
                XHelpers.findAndHookMethod("com.alipay.mobile.common.transport.utils.MiscUtils", classLoader, "isAtFrontDesk", classLoader.loadClass("android.content.Context"), new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        param.setResult(answerAtFrontDeskQuestion(param));
                    }
                });
                Log.i(TAG, "hook MiscUtils successfully");
            } catch (Throwable t) {
                Log.err(TAG, "hook MiscUtils err:", t);
            }
            Log.i(TAG, "load success: " + lpparam.packageName + " proc=" + lpparam.processName + " hooked=" + hooked);
        } else if (ClassUtil.PACKAGE_NAME.equals(lpparam.packageName)) {
            // 支付宝非主进程（:nebula/:tinyapp 等）：只安装小程序网络抓包，
            // 不初始化任务、不启动服务，避免影响子进程启动。
            final ClassLoader remoteClassLoader = lpparam.classLoader;
            try {
                XHelpers.findAndHookMethod(Application.class, "attach", Context.class, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        try {
                            context = (Context) param.args[0];
                            classLoader = remoteClassLoader;
                            AppConfig.load();
                            if (isCaptureEnabled()) {
                                MiniProgramCaptureHook.install(remoteClassLoader, processName);
                                RpcDebugHook.hookDiagnostics(remoteClassLoader);
                            }
                            // 子进程启动时配置可能还没加载完：复制 GR 的轮询补偿，
                            // 避免「开了抓包但 :nebula 里的小游戏没有记录」。
                            // 抓包关闭时不安装任何回调；轮询间隔放慢到 10 秒，降低子进程常驻开销。
                            new Thread(() -> {
                                for (int i = 0; i < 6; i++) {
                                    try {
                                        Thread.sleep(10000L);
                                        AppConfig.load();
                                        if (isCaptureEnabled()) {
                                            MiniProgramCaptureHook.install(remoteClassLoader, processName);
                                            RpcDebugHook.hookDiagnostics(remoteClassLoader);
                                        }
                                    } catch (InterruptedException e) {
                                        return;
                                    } catch (Throwable ignored) {
                                    }
                                }
                            }, "sesame-mini-hook").start();
                        } catch (Throwable t) {
                            Log.debug("小程序抓包进程[" + processName + "]启动失败: " + t.getMessage());
                        }
                    }
                });
            } catch (Throwable t) {
                Log.debug("小程序抓包进程[" + processName + "]hook attach 失败: " + t.getMessage());
            }
        }
    }

    /**
     * 登录/启动入口 Activity 回到前台时的统一处理：
     * 首次启动补初始化；检测到账号变更则重载；离线（reLogin 拉起登录页）恢复后清掉 offline 并立即继续执行。
     */
    private void handleLoginActivityResume(Activity activity) {
        // 自动切号正在切号/重载期间，登录页 Resuming 属于切号流程的一部分：
        // 此时关系映射还没同步完，若按「目标账号 != 当前账号」再触发一次 init，会与同步重载并发叠加，
        // 导致新账号刚启动就被第二次重载打断、第一轮被「执行间隔较短」跳过。
        if (AccountSwitchController.isSwitching()) {
            return;
        }
        String targetUid = getUserId();
        if (targetUid == null) {
            Log.record("用户未登录");
            Toast.show("用户未登录");
            return;
        }
        if (!init) {
            // 重载在后台线程执行，加载成功后会自行置 init=true；此处无需依赖返回值
            initHandler(true);
            return;
        }
        String currentUid = UserIdMap.getCurrentUid();
        if (!targetUid.equals(currentUid)) {
            if (currentUid != null) {
                Handler handler = ApplicationHook.getMainHandler();
                if (handler == null) {
                    // Service onCreate hook 尚未跑完（此时 service/context 也未就绪），
                    // 丢给下一次 onResume 或加载完成后的流程，不在这里 NPE
                    Log.record("跳过用户切换处理：mainHandler 尚未就绪");
                    return;
                }
                handler.postDelayed(() -> {
                    if (AccountSwitchController.isSwitching()) {
                        return;
                    }
                    String latest = getUserId();
                    String latestCurrent = UserIdMap.getCurrentUid();
                    if (latest == null || latestCurrent == null || latest.equals(latestCurrent)) {
                        return;
                    }
                    Log.record("用户已切换");
                    Toast.show("用户已切换");
                    initHandler(true);
                }, 1000);
                return;
            }
            UserIdMap.initUser(targetUid);
        }
        if (offline) {
            offline = false;
            execHandler();
            if (activity != null) {
                activity.finish();
            }
            Log.i(TAG, "Activity reLogin");
        }
    }

    private static void setWakenAtTimeAlarm() {
        try {
            unsetWakenAtTimeAlarm();
            try {
                PendingIntent pendingIntent = PendingIntent.getBroadcast(context, 0, new Intent("com.eg.android.AlipayGphone.lovesky.execute").addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES), getPendingIntentFlag());
                Calendar calendar = Calendar.getInstance();
                calendar.add(Calendar.DAY_OF_MONTH, 1);
                calendar.set(Calendar.HOUR_OF_DAY, 0);
                calendar.set(Calendar.MINUTE, 0);
                calendar.set(Calendar.SECOND, 0);
                calendar.set(Calendar.MILLISECOND, 0);
                if (setAlarmTask(calendar.getTimeInMillis(), pendingIntent)) {
                    alarm0Pi = pendingIntent;
                    Log.record("设置定时唤醒:0|000000");
                }
            } catch (Exception e) {
                Log.err(TAG, "setWakenAt0 err:", e);
            }
            List<String> wakenAtTimeList = BaseModel.getWakenAtTimeList().getValue();
            if (wakenAtTimeList != null && !wakenAtTimeList.isEmpty()) {
                Calendar nowCalendar = Calendar.getInstance();
                // 从第 0 项开始：此前从 i=1 开始导致列表首项（默认 0650）永远不会被排期。
                // 请求码用 i+1，避开上面 0 点闹钟占用的 requestCode=0（同一 action 会复用同一个 PendingIntent）。
                for (int i = 0, len = wakenAtTimeList.size(); i < len; i++) {
                    try {
                        String wakenAtTime = wakenAtTimeList.get(i);
                        Calendar wakenAtTimeCalendar = TimeUtil.getTodayCalendarByTimeStr(wakenAtTime);
                        if (wakenAtTimeCalendar != null) {
                            if (wakenAtTimeCalendar.compareTo(nowCalendar) > 0) {
                                PendingIntent wakenAtTimePendingIntent = PendingIntent.getBroadcast(context, i + 1, new Intent("com.eg.android.AlipayGphone.lovesky.execute").addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES), getPendingIntentFlag());
                                if (setAlarmTask(wakenAtTimeCalendar.getTimeInMillis(), wakenAtTimePendingIntent)) {
                                    String wakenAtTimeKey = i + "|" + wakenAtTime;
                                    wakenAtTimeAlarmMap.put(wakenAtTimeKey, wakenAtTimePendingIntent);
                                    Log.record("设置定时唤醒:" + wakenAtTimeKey);
                                }
                            }
                        }
                    } catch (Exception e) {
                        Log.err(TAG, "setWakenAtTime err:", e);
                    }
                }
            }
        } catch (Exception e) {
            Log.err(TAG, "setWakenAtTimeAlarm err:", e);
        }
    }

    private static void unsetWakenAtTimeAlarm() {
        try {
            for (Map.Entry<String, PendingIntent> entry : wakenAtTimeAlarmMap.entrySet()) {
                try {
                    String wakenAtTimeKey = entry.getKey();
                    PendingIntent wakenAtTimePendingIntent = entry.getValue();
                    if (unsetAlarmTask(wakenAtTimePendingIntent)) {
                        wakenAtTimeAlarmMap.remove(wakenAtTimeKey);
                        Log.record("取消定时唤醒:" + wakenAtTimeKey);
                    }
                } catch (Exception e) {
                    Log.err(TAG, "unsetWakenAtTime err:", e);
                }
            }
            try {
                if (unsetAlarmTask(alarm0Pi)) {
                    alarm0Pi = null;
                    Log.record("取消定时唤醒:0|000000");
                }
            } catch (Exception e) {
                Log.err(TAG, "unsetWakenAt0 err:", e);
            }
        } catch (Exception e) {
            Log.err(TAG, "unsetWakenAtTimeAlarm err:", e);
        }
    }

    @SuppressLint("WakelockTimeout")
    /**
     * 切换账号 / 首启的重载入口。
     * 重载（force=true）包含大量文件 IO、整份配置 JSON 反序列化、反射建 Model、逐 Model 装 Hook，
     * 这些若在「主线程」同步执行会把支付宝界面卡住（表现为"切号卡死不动"）。
     * 因此这里只做需要 UI 反馈的快速前置检查，真正的重活统一交给 {@link #runInit} 在后台线程执行。
     */
    private Boolean initHandler(Boolean force) {
        return initHandler(force, true);
    }

    /**
     * @param exec 重载完成后是否**紧接着跑一轮**任务。
     *             <p>true＝首启 / 切号 / 手动执行：重载完就该跑。
     *             <p>false＝配置保存触发的重载：用户只是改了配置、并没有点"执行"，
     *             不该被带着跑一轮；但仍要排上下一跳，否则重载清掉旧排期后链就断了。
     */
    private Boolean initHandler(Boolean force, boolean exec) {
        if (service == null) {
            return false;
        }
        // 快速前置检查：未登录 / 无闹钟权限，留在调用线程同步返回（Toast 内部已切主线程，后台调用也安全）
        if (force) {
            String userId = getUserId();
            if (userId == null) {
                Log.record("用户未登录");
                Toast.show("用户未登录");
                return false;
            }
            if (!PermissionUtil.checkAlarmPermissions()) {
                Log.record("支付宝无闹钟权限");
                mainHandler.postDelayed(() -> {
                    if (!PermissionUtil.checkOrRequestAlarmPermissions(context)) {
                        android.widget.Toast.makeText(context, "请授予支付宝使用闹钟权限", android.widget.Toast.LENGTH_SHORT).show();
                    }
                }, 2000);
                return false;
            }
        }
        // 主线程调用则丢到后台线程执行，避免卡 UI；广播重启等已在后台线程的场景直接同步执行
        if (Looper.myLooper() == Looper.getMainLooper()) {
            if (initializing) {
                // 切号时上一次重载可能还没结束：直接丢掉会让新账号一直等不到执行，
                // 延迟重试一次，等旧重载收尾后再按新账号 reload + execute。
                final Boolean f = force;
                final boolean e = exec;
                mainHandler.postDelayed(() -> initHandler(f, e), 2000);
                return false;
            }
            initializing = true;
            final Boolean f = force;
            new Thread(() -> runInit(f, exec), "Sesame-InitHandler").start();
            return null;
        }
        return runInit(force, exec);
    }

    /**
     * 本地 HTTP 服务的鉴权令牌：首次生成后落盘复用
     * （硬编码会随公开分发的 APK 泄漏，等于把通用 RPC 代理的钥匙一起发出去）。
     * <p>读写失败返回空串——空令牌在 {@link BaseHandler#verifyToken} 里是拒绝，宁可服务不可用也不放行。
     */
    private static String resolveHttpToken() {
        try {
            java.io.File tokenFile = FileUtil.getHttpTokenFile();
            String existing = FileUtil.readFromFile(tokenFile);
            if (existing != null && !existing.trim().isEmpty()) {
                return existing.trim();
            }
            // 32 字节随机数的十六进制串
            byte[] raw = new byte[32];
            new java.security.SecureRandom().nextBytes(raw);
            StringBuilder sb = new StringBuilder(raw.length * 2);
            for (byte b : raw) {
                sb.append(String.format("%02x", b));
            }
            String token = sb.toString();
            if (FileUtil.write2File(token, tokenFile)) {
                Log.record("已生成 HTTP 鉴权令牌（存于 http_token.txt）");
                return token;
            }
            Log.record("HTTP 鉴权令牌写入失败，本次不启动 HTTP 服务");
        } catch (Throwable t) {
            Log.err(TAG, "resolveHttpToken err:", t);
        }
        return "";
    }

    /**
     * 真正执行重载，必须在非主线程调用。UI 相关（Toast / 权限提示）已内部切回主线程，
     * 故整体跑在后台线程是安全的。
     * synchronized 保证同一时刻只有一处重载，防止切号与首启 / 广播重启并发触发重复初始化。
     */
    private synchronized Boolean runInit(Boolean force, boolean exec) {
        destroyHandler(force);
        try {
            if (force) {
                String userId = getUserId();
                if (userId == null) {
                    Log.record("用户未登录");
                    Toast.show("用户未登录");
                    return false;
                }

                //调用 startIfNeeded 方法，参数与 Kotlin 保持一致
                ModuleHttpServerManager.getInstance().startIfNeeded(18080, resolveHttpToken(), processName, "com.eg.android.AlipayGphone");

                UserIdMap.initUser(userId);
                Model.initAllModel();
                // 模块版本只在执行阶段打一次，加载阶段不重复打印（否则启动段同一条出现两次）
                Log.record("开始加载");
                // 重启/重载路径也必须重新读 AppConfig：配置模式/线程数等全局项在 UI 侧改过后
                // 只发 restart 广播，不重新 load 会继续用旧值。
                AppConfig.load();
                ConfigV2.load(userId);
                io.github.lovesky.sesame.util.MessageUtil.releaseMisBlacklistedTasksOnce();
                ModelTask.applyThreadPoolSize(AppConfig.INSTANCE.getTaskThreadCount() == null
                        ? 0 : AppConfig.INSTANCE.getTaskThreadCount());

                boolean enableModule = Model.getModel(BaseModel.class).getEnableField().getValue();
                if (!enableModule) {
                    AlipayKeepAliveGuard.setActive(false);
                    Log.record("芝麻粒已禁用");
                    Toast.show("芝麻粒已禁用");
                    return false;
                }
                if (io.github.lovesky.sesame.data.AppConfig.INSTANCE.getBatteryPerm() && !init && !PermissionUtil.checkBatteryPermissions()) {
                    Log.record("支付宝无始终在后台运行权限");
                    mainHandler.postDelayed(() -> {
                        if (!PermissionUtil.checkOrRequestBatteryPermissions(context)) {
                            android.widget.Toast.makeText(context, "请授予支付宝终在后台运行权限", android.widget.Toast.LENGTH_SHORT).show();
                        }
                    }, 2000);
                }
                if (AppConfig.INSTANCE.getNewRpc()) {
                    rpcBridge = new NewRpcBridge();
                } else {
                    rpcBridge = new OldRpcBridge();
                }
                rpcBridge.load();
                rpcVersion = rpcBridge.getVersion();
                if (io.github.lovesky.sesame.data.AppConfig.INSTANCE.getStayAwake()) {
                    try {
                        PowerManager pm = (PowerManager) service.getSystemService(Context.POWER_SERVICE);
                        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, service.getClass().getName());
                        wakeLock.acquire();
                    } catch (Throwable t) {
                        Log.printStackTrace(t);
                    }
                }
                setWakenAtTimeAlarm();
                installRpcRecordHook();
                NotificationUtil.start(service);
                CaptchaHook.setupHook(classLoader);
                Model.bootAllModel(classLoader);
                Status.load();
                TokenConfig.load();
                updateDay();
                BaseModel.initData();
                BaseModel.applyAccountSwitchConfig();
                AccountSwitchController.configure(new AccountSwitchController.Host() {
                    @Override
                    public String currentUid() {
                        return io.github.lovesky.sesame.util.idMap.UserIdMap.getCurrentUid();
                    }

                    @Override
                    public boolean isReadyForSwitch() {
                        return true;
                    }

                    @Override
                    public boolean initialize(String uid, boolean startMain) {
                        try {
                            // 切号线程本身就在后台：直接同步完成重载并返回真实结果。
                            // 原先发广播后立刻返回 true，重载尚未完成时 currentUid/配置还是旧账号，
                            // 不切号时间段会每秒重复判定「还不是保持账号」并反复发起重载，叠成并发初始化。
                            return Boolean.TRUE.equals(initHandler(true, startMain));
                        } catch (Throwable t) {
                            return false;
                        }
                    }

                    @Override
                    public void pause() {
                        io.github.lovesky.sesame.data.task.ModelTask.stopAllTask();
                    }

                    @Override
                    public void resume() {
                        io.github.lovesky.sesame.data.task.ModelTask.startAllTask();
                    }
                });
                AccountLimitHook.install(classLoader);
                PuzzleCaptchaHook.install(classLoader);
                AccountSwitchController.requestAccountSync();
                AccountSwitchController.onAccountRunStarted(
                        io.github.lovesky.sesame.util.idMap.UserIdMap.getCurrentUid());
                BaseModel.initRpcRequest();
                UpdateMigrator.onVersionChanged();
                // 启动即同步今日收取能量（必须等 rpcBridge 与模型 boot 完成后）
                new Thread(() -> {
                    try {
                        if (Model.hasModel(AntForestV2.class)) {
                            AntForestV2 forest = Model.getModel(AntForestV2.class);
                            if (forest != null) {
                                forest.syncTodayCollectedAtStartup();
                            }
                        }
                    } catch (Throwable t) {
                        Log.err(TAG, "startup energy sync err:", t);
                    }
                }, "Sesame-EnergySync").start();
                Log.record("加载完成");
                Toast.show("恭喜宝宝启动成功");
                init = true;
            }
            if (init) {
                // 模块启用且已完成初始化：刷新“防后台进程重置”租约并启动心跳续期
                AlipayKeepAliveGuard.setActive(true);
            }
            offline = false;
            if (exec) {
                execHandler();
            } else {
                // 只重载、不执行：但仍要排上下一跳——destroyHandler 已把旧排期清掉，
                // 不补一条的话任务链就断了，之后无论等多久都不会再跑
                execDelayedHandler(Math.max(BaseModel.getCheckInterval().getValue(), FALLBACK_INTERVAL));
                // 重载会重建通知（stop + start），而这一轮不跑任务、没人再刷新正文，
                // 状态栏会停在没有文字的空通知上；这里补一次，写上下次执行时间
                NotificationUtil.updateIdleText();
                Log.record("配置已重载#未触发执行，下一跳按间隔排队");
            }
            return true;
        } catch (Throwable th) {
            Log.err(TAG, "startHandler err:", th);
            Toast.show("芝麻粒加载失败");
            return false;
        } finally {
            // 无论成功/失败/未登录，都复位守卫，允许后续（如切号）再次触发重载
            initializing = false;
        }
    }

    /**
     * 安装抓包钩子（请求 + 返回各一个）。
     * 开关统一为日志页的「抓包记录」({@code AppConfig.enableDebugLog})，全局生效；
     * 老接口没有 RpcBridgeExtension.rpc / DefaultBridgeCallback.sendJSONResponse，故仍要求「使用新接口」开着。
     * 重复调用不会叠加 hook。
     */
    private static synchronized void installRpcRecordHook() {
        if (!AppConfig.INSTANCE.getEnableDebugLog()) {
            return;
        }
        if (!AppConfig.INSTANCE.getNewRpc()) {
            Log.i(TAG, "抓包需要开启「使用新接口」，已跳过");
            return;
        }
        if (rpcRequestUnhook != null || rpcResponseUnhook != null) {
            return;
        }
        try {
            rpcRequestUnhook = XHelpers.findAndHookMethod("com.alibaba.ariver.commonability.network.rpc.RpcBridgeExtension", classLoader, "rpc", String.class, boolean.class, boolean.class, String.class, classLoader.loadClass(ClassUtil.JSON_OBJECT_NAME), String.class, classLoader.loadClass(ClassUtil.JSON_OBJECT_NAME), boolean.class, boolean.class, int.class, boolean.class, String.class, classLoader.loadClass("com.alibaba.ariver.app.api.App"), classLoader.loadClass("com.alibaba.ariver.app.api.Page"), classLoader.loadClass("com.alibaba.ariver.engine.api.bridge.model.ApiContext"), classLoader.loadClass("com.alibaba.ariver.engine.api.bridge.extension" + ".BridgeCallback"), new XC_MethodHook() {

                @SuppressLint("WakelockTimeout")
                @Override
                protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                    Object[] args = param.args;
                    Object object = args[15];
                    Object[] recordArray = new Object[4];
                    recordArray[0] = System.currentTimeMillis();
                    recordArray[1] = args[0];
                    recordArray[2] = args[4];
                    rpcHookMap.put(object, recordArray);
                }

                @SuppressLint("WakelockTimeout")
                @Override
                protected void afterHookedMethod(MethodHookParam param) throws Throwable {
                    Object object = param.args[15];
                    Object[] recordArray = rpcHookMap.remove(object);
                    if (recordArray != null) {
                        Log.debug("记录\n时间: " + recordArray[0] + "\n方法: " + recordArray[1] + "\n参数: " + recordArray[2] + "\n数据: " + recordArray[3] + "\n");
                    } else {
                        Log.debug("删除记录ID: " + object.hashCode());
                    }
                }

            });
            // hook 成功日志从运行日志移除
        } catch (Throwable t) {
            Log.err(TAG, "hook record request err:", t);
        }
        try {
            rpcResponseUnhook = XHelpers.findAndHookMethod("com.alibaba.ariver.engine.common.bridge.internal.DefaultBridgeCallback", classLoader, "sendJSONResponse", classLoader.loadClass(ClassUtil.JSON_OBJECT_NAME), new XC_MethodHook() {

                @SuppressLint("WakelockTimeout")
                @Override
                protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                    Object object = param.thisObject;
                    Object[] recordArray = rpcHookMap.get(object);
                    if (recordArray != null) {
                        recordArray[3] = String.valueOf(param.args[0]);
                    }
                }

            });
            // hook 成功日志从运行日志移除
        } catch (Throwable t) {
            Log.err(TAG, "hook record response err:", t);
        }
    }

    /** 卸载抓包钩子；未安装时是空操作 */
    private static synchronized void uninstallRpcRecordHook() {
        if (rpcResponseUnhook != null) {
            try {
                rpcResponseUnhook.unhook();
            } catch (Throwable e) {
                Log.printStackTrace(e);
            }
            rpcResponseUnhook = null;
        }
        if (rpcRequestUnhook != null) {
            try {
                rpcRequestUnhook.unhook();
            } catch (Throwable e) {
                Log.printStackTrace(e);
            }
            rpcRequestUnhook = null;
        }
        // 卸载后 map 里的残留 entry 会继续强引用 BridgeCallback / 请求体 / 响应体，
        // 而此后已无人 remove，必须在这里清空
        if (!rpcHookMap.isEmpty()) {
            rpcHookMap.clear();
        }
    }

    private synchronized static void destroyHandler(Boolean force) {
        try {
            if (force) {
                // 重载/销毁/初始化失败期间先撤销保活租约；runInit 成功完成初始化后会重新激活
                AlipayKeepAliveGuard.setActive(false);
                if (service != null) {
                    stopHandler();
                    // 停稳旧一代后再清防抖记录：旧线程已作废，不会再回写到新周期的执行时间
                    mainTaskLastExecTime = 0L;
                    mainTaskLastUid = null;
                    BaseModel.destroyData(true);
                    Status.unload();
                    NotificationUtil.stop();
                    RpcIntervalLimit.clearIntervalLimit();
                    ConfigV2.unload();
                    Model.destroyAllModel();
                    UserIdMap.unload();
                }
                uninstallRpcRecordHook();
                if (wakeLock != null) {
                    wakeLock.release();
                    wakeLock = null;
                }
                if (rpcBridge != null) {
                    rpcVersion = null;
                    rpcBridge.unload();
                    rpcBridge = null;
                }
            } else {
                ModelTask.stopAllTask();
            }
        } catch (Throwable th) {
            Log.err(TAG, "stopHandler err:", th);
        }
    }

    private static void execHandler() {
        try {
            NotificationUtil.setRunning();
        } catch (Exception e) {
            Log.printStackTrace(e);
        }
        startMainTask();
    }

    /** 起跳失败或取不到间隔时的兜底排期间隔（下限 1 分钟，避免自旋） */
    private static final long FALLBACK_INTERVAL = 60_000;

    /** 单轮 check 的超时窗口：既是 FutureTask.get 的上限，也是失败后补齐到整轮网格的基准 */
    private static final long CHECK_TIMEOUT_MS = 10_000;

    /** 起跳的公共实现：线程起不来等异常不能逃到宿主主线程（执行槽已由 BaseTask 归还） */
    private static void startMainTask() {
        try {
            if (Boolean.TRUE.equals(mainTask.startTask(false)) || tickScheduled) {
                return;
            }
            if (Looper.myLooper() == Looper.getMainLooper()) {
                // 主线程不能阻塞等待：短延迟后再试一次
                execDelayedHandler(3000L);
                return;
            }
            // 重载/切号刚停掉上一代时，旧线程可能还在收尾归还执行槽：
            // 稍等片刻再接管，避免新周期第一轮直接落到兜底间隔。
            for (int i = 0; i < 5 && !tickScheduled; i++) {
                try {
                    Thread.sleep(200L);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
                if (Boolean.TRUE.equals(mainTask.startTask(false))) {
                    return;
                }
            }
            if (tickScheduled) {
                return;
            }
            // 没跑起来（check 不通过等）又无人排期：按短兜底间隔续排，
            // 不套用整轮查询间隔，避免用户把间隔配得很长时一次抢槽失败就停摆很久
            execDelayedHandler(FALLBACK_INTERVAL);
        } catch (Throwable t) {
            Log.printStackTrace(t);
        }
    }

    /** 是否已有待发的下一跳：单链之下既用它兜底续排，又不覆盖本轮更早的显式排期（定时执行、reLogin 快重试） */
    private static volatile boolean tickScheduled = false;

    /** 待发 tick 的预定触发时刻，仅用于"排期被覆盖"的日志归因 */
    private static volatile long scheduledExecAt = 0;

    /** 延迟触发的一跳：提成常量才能在下一次排期前 removeCallbacks 掉旧链（重载/切号会重建 mainTask） */
    private static final Runnable MAIN_TICK = () -> {
        tickScheduled = false;
        scheduledExecAt = 0;
        try {
            NotificationUtil.setRunning();
        } catch (Exception e) {
            Log.printStackTrace(e);
        }
        startMainTask();
    };

    private static void execDelayedHandler(long delayMillis) {
        // 调度时立即记录下次执行时间，所有任务完成时 updateLastExecText 会一并写入
        try {
            NotificationUtil.setNextExecTime(System.currentTimeMillis() + delayMillis);
        } catch (Exception e) {
            Log.printStackTrace(e);
        }
        long newExecAt = System.currentTimeMillis() + delayMillis;
        if (tickScheduled) {
            // 后写覆盖前写（如 reLogin 覆盖"定时执行"）会让原排期静默失效，记一行便于归因
            Log.record("排期被覆盖：原定 " + TimeUtil.getTimeStr(scheduledExecAt) + " → 改为 " + TimeUtil.getTimeStr(newExecAt));
        }
        // 先摘掉上一条排期，否则每次重载/切号都会多留一条幽灵链，每个 interval 触发两次
        mainHandler.removeCallbacks(MAIN_TICK);
        mainHandler.postDelayed(MAIN_TICK, delayMillis);
        scheduledExecAt = newExecAt;
        tickScheduled = true;
    }

    private static void stopHandler() {
        mainTask.stopTask();
        ModelTask.stopAllTask();
        // 一并清掉待发 tick：否则重载后新周期第一轮会误判「已排期」而跳过续排，下一跳由上一周期的时刻决定
        mainHandler.removeCallbacks(MAIN_TICK);
        tickScheduled = false;
        scheduledExecAt = 0;
    }

    public static void updateDay() {
        Calendar nowCalendar = Calendar.getInstance();
        try {
            int nowYear = nowCalendar.get(Calendar.YEAR);
            int nowMonth = nowCalendar.get(Calendar.MONTH);
            int nowDay = nowCalendar.get(Calendar.DAY_OF_MONTH);
            if (dayCalendar.get(Calendar.YEAR) != nowYear || dayCalendar.get(Calendar.MONTH) != nowMonth || dayCalendar.get(Calendar.DAY_OF_MONTH) != nowDay) {
                dayCalendar = (Calendar) nowCalendar.clone();
                dayCalendar.set(Calendar.HOUR_OF_DAY, 0);
                dayCalendar.set(Calendar.MINUTE, 0);
                dayCalendar.set(Calendar.SECOND, 0);
                Log.record("日期更新为：" + nowYear + "-" + (nowMonth + 1) + "-" + nowDay);
                setWakenAtTimeAlarm();
            }
        } catch (Exception e) {
            Log.printStackTrace(e);
        }
        try {
            Statistics.save(nowCalendar);
        } catch (Exception e) {
            Log.printStackTrace(e);
        }
        try {
            Status.save(nowCalendar);
        } catch (Exception e) {
            Log.printStackTrace(e);
        }
        try {
            FriendWatch.updateDay();
        } catch (Exception e) {
            Log.printStackTrace(e);
        }
    }

    @SuppressLint({"ScheduleExactAlarm", "MissingPermission"})
    private static Boolean setAlarmTask(long triggerAtMillis, PendingIntent operation) {
        try {
            AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, operation);
            } else {
                alarmManager.setExact(AlarmManager.RTC_WAKEUP, triggerAtMillis, operation);
            }
            Log.i("setAlarmTask triggerAtMillis:" + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(triggerAtMillis) + " operation:" + (operation == null ? "" : operation.toString()));
            return true;
        } catch (Throwable th) {
            Log.err(TAG, "setAlarmTask err:", th);
        }
        return false;
    }

    private static Boolean unsetAlarmTask(PendingIntent operation) {
        try {
            if (operation != null) {
                AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
                alarmManager.cancel(operation);
            }
            return true;
        } catch (Throwable th) {
            Log.err(TAG, "unsetAlarmTask err:", th);
        }
        return false;
    }

    /**
     * 替换 RPC 实现（离线模式、诊断、单元测试注入替身用）；传 null 表示回到默认的支付宝 RPC 桥。
     * <p>不注入时行为与原先完全一致：一律转发给 startHandler 里创建的 {@code rpcBridge}。
     * <p>注入替身后，各 RpcCall 构造出的请求体（method + data）会原样交给替身，
     * 因此可以在不连真机的情况下检查请求体本身是否正确。
     */
    public static void setRpcBridge(RpcBridge bridge) {
        rpcBridge = bridge;
    }

    /** 原样信封发送（不做字段加工），用于复现手点抓包的真实请求；桥接不支持时返回 null。 */
    public static String requestRawEnvelope(String method, String envelopeJson) {
        if (rpcBridge == null) {
            return null;
        }
        return rpcBridge.requestRawEnvelope(method, envelopeJson);
    }

    public static String requestString(RpcEntity rpcEntity) {
        return rpcBridge.requestString(rpcEntity, 3, -1);
    }

    public static String requestString(RpcEntity rpcEntity, int tryCount, int retryInterval) {
        return rpcBridge.requestString(rpcEntity, tryCount, retryInterval);
    }

    public static String requestString(String method, String data) {
        return rpcBridge.requestString(method, data);
    }

    public static String requestString(String method, String data, String relation) {
        return rpcBridge.requestString(method, data, relation);
    }

    public static String requestString(String method, String data, int tryCount, int retryInterval) {
        return rpcBridge.requestString(method, data, tryCount, retryInterval);
    }

    public static String requestString(String method, String data, String relation, int tryCount, int retryInterval) {
        return rpcBridge.requestString(method, data, relation, tryCount, retryInterval);
    }

    public static RpcEntity requestObject(RpcEntity rpcEntity) {
        return rpcBridge.requestObject(rpcEntity, 3, -1);
    }

    public static RpcEntity requestObject(RpcEntity rpcEntity, int tryCount, int retryInterval) {
        return rpcBridge.requestObject(rpcEntity, tryCount, retryInterval);
    }

    public static RpcEntity requestObject(String method, String data) {
        return rpcBridge.requestObject(method, data);
    }

    public static RpcEntity requestObject(String method, String data, String relation) {
        return rpcBridge.requestObject(method, data, relation);
    }

    public static RpcEntity requestObject(String method, String data, int tryCount, int retryInterval) {
        return rpcBridge.requestObject(method, data, tryCount, retryInterval);
    }

    public static RpcEntity requestObject(String method, String data, String relation, int tryCount, int retryInterval) {
        return rpcBridge.requestObject(method, data, relation, tryCount, retryInterval);
    }

    public static void reLoginByBroadcast() {
        try {
            context.sendBroadcast(new Intent("com.eg.android.AlipayGphone.lovesky.reLogin")
                    .addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES));
        } catch (Throwable th) {
            Log.err(TAG, "sesame sendBroadcast reLogin err:", th);
        }
    }

    private static final String[] ROOT_SHELL_CANDIDATES = {
            "/system/bin/su", "su", "/debug_ramdisk/su", "/sbin/su", "/data/adb/ksu/bin/su"
    };

    /**
     * 超时重启：与首页右上角「重启支付宝」一致——
     * 有可用 root 时用 am force-stop 强制结束再拉起；无 root 时发模块重载广播并拉起支付宝。
     */
    public static void timeoutRestart() {
        Thread thread = new Thread(() -> {
            try {
                String component = resolveAlipayComponent();
                // 启动规则与首页右上角「重启支付宝」保持一致：先探测 root 是否真正可用
                boolean hasRoot = isRootAvailable();
                if (hasRoot && rootForceStopAndStart(component)) {
                    Log.record("超时重启：已通过 root 强制重启支付宝");
                    return;
                }
                Log.record(hasRoot ? "超时重启：root 重启未成功，改用模块重载 + 拉起支付宝"
                        : "超时重启：未获得可用 root，改用模块重载 + 拉起支付宝");
                restartByBroadcast();
                try {
                    Thread.sleep(600);
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                }
                try {
                    Intent launch = resolveAlipayLaunchIntent();
                    if (launch != null) {
                        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                        context.startActivity(launch);
                        Log.record("超时重启：已发送模块重载广播并拉起支付宝");
                    }
                } catch (Throwable th) {
                    Log.err(TAG, "超时重启拉起支付宝失败:", th);
                }
            } catch (Throwable th) {
                Log.err(TAG, "timeoutRestart err:", th);
            }
        }, "Sesame-TimeoutRestart");
        thread.setDaemon(true);
        thread.start();
    }

    /** 探测 root 是否可用：逐个尝试常见 su 路径并执行 id，exit=0 且输出含 uid=0 */
    private static boolean isRootAvailable() {
        for (String bin : ROOT_SHELL_CANDIDATES) {
            try {
                java.lang.Process process = Runtime.getRuntime().exec(new String[]{bin, "-c", "id"});
                try {
                    process.getOutputStream().close();
                } catch (Throwable ignored) {
                }
                if (!process.waitFor(3, java.util.concurrent.TimeUnit.SECONDS)) {
                    try {
                        process.destroy();
                    } catch (Throwable ignored) {
                    }
                    continue;
                }
                String text = readProcessText(process.getInputStream());
                if (process.exitValue() == 0 && text.contains("uid=0")) {
                    return true;
                }
            } catch (Throwable th) {
                Log.i(TAG, "root 探测异常 " + bin + ": " + th.getMessage());
            }
        }
        return false;
    }

    private static String readProcessText(java.io.InputStream in) {
        try {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[256];
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
            return new String(out.toByteArray(), "UTF-8");
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static String resolveAlipayComponent() {
        Intent launch = resolveAlipayLaunchIntent();
        if (launch != null && launch.getComponent() != null) {
            return launch.getComponent().flattenToString();
        }
        return "com.eg.android.AlipayGphone/com.eg.android.AlipayGphone.AlipayLogin";
    }

    /** 取启动入口（与首页重启一致）：launcher intent → MAIN/LAUNCHER 查询 → 登录 Activity */
    private static Intent resolveAlipayLaunchIntent() {
        try {
            android.content.pm.PackageManager pm = context.getPackageManager();
            Intent launch = pm.getLaunchIntentForPackage("com.eg.android.AlipayGphone");
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                return launch;
            }
            Intent probe = new Intent(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_LAUNCHER)
                    .setPackage("com.eg.android.AlipayGphone");
            java.util.List<android.content.pm.ResolveInfo> resolved = pm.queryIntentActivities(probe, 0);
            if (resolved != null && !resolved.isEmpty()) {
                android.content.pm.ActivityInfo info = resolved.get(0).activityInfo;
                return new Intent(Intent.ACTION_MAIN)
                        .addCategory(Intent.CATEGORY_LAUNCHER)
                        .setComponent(new android.content.ComponentName(info.packageName, info.name))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            }
            Intent login = new Intent()
                    .setComponent(new android.content.ComponentName("com.eg.android.AlipayGphone",
                            "com.eg.android.AlipayGphone.AlipayLogin"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            return pm.resolveActivity(login, 0) != null ? login : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** 通过 root shell 执行 force-stop → sleep → start，成功返回 true；整条命令在 su 进程里执行，不受杀进程影响 */
    private static boolean rootForceStopAndStart(String component) {
        String cmd = "am force-stop com.eg.android.AlipayGphone >/dev/null 2>&1; "
                + "sleep 1.5; am start -n " + component + " >/dev/null 2>&1";
        for (String bin : ROOT_SHELL_CANDIDATES) {
            try {
                java.lang.Process process = Runtime.getRuntime().exec(new String[]{bin, "-c", cmd});
                try {
                    process.getOutputStream().close();
                } catch (Throwable ignored) {
                }
                boolean finished = process.waitFor(8, java.util.concurrent.TimeUnit.SECONDS);
                if (!finished) {
                    try {
                        process.destroy();
                    } catch (Throwable ignored) {
                    }
                    continue;
                }
                if (process.exitValue() == 0) {
                    return true;
                }
            } catch (Throwable th) {
                Log.i(TAG, "root 重启尝试失败 " + bin + ": " + th.getMessage());
            }
        }
        return false;
    }

    public static void restartByBroadcast() {
        try {
            Intent intent = new Intent("com.eg.android.AlipayGphone.lovesky.restart");
            intent.setPackage("com.eg.android.AlipayGphone");
            // stopped 状态宿主不带此 flag 时系统只拉进程而不派发广播，重启动作会丢
            intent.addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES);
            // 宿主前台服务被销毁后的自救：重载完要紧接着跑一轮，否则要白等一个查询间隔
            intent.putExtra("exec", true);
            context.sendBroadcast(intent);
        } catch (Throwable th) {
            Log.err(TAG, "sesame sendBroadcast restart err:", th);
        }
    }

    private static int getPendingIntentFlag() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            return PendingIntent.FLAG_IMMUTABLE | android.app.PendingIntent.FLAG_UPDATE_CURRENT;
        } else {
            return PendingIntent.FLAG_UPDATE_CURRENT;
        }
    }

    public static Object getMicroApplicationContext() {
        if (microApplicationContextObject == null) {
            return microApplicationContextObject = XHelpers.callMethod(XHelpers.callStaticMethod(XHelpers.findClass("com.alipay.mobile.framework.AlipayApplication", classLoader), "getInstance"), "getMicroApplicationContext");
        }
        return microApplicationContextObject;
    }

    public static Object getServiceObject(String service) {
        try {
            return XHelpers.callMethod(getMicroApplicationContext(), "findServiceByInterface", service);
        } catch (Throwable th) {
            Log.err(TAG, "getServiceObject err", th);
        }
        return null;
    }

    public static Object getUserObject() {
        try {
            return XHelpers.callMethod(getServiceObject(XHelpers.findClass("com.alipay.mobile.personalbase.service.SocialSdkContactService", classLoader).getName()), "getMyAccountInfoModelByLocal");
        } catch (Throwable th) {
            Log.err(TAG, "getUserObject err", th);
        }
        return null;
    }

    public static String getUserId() {
        try {
            Object userObject = getUserObject();
            if (userObject != null) {
                return (String) XHelpers.getObjectField(userObject, "userId");
            }
        } catch (Throwable th) {
            Log.err(TAG, "getUserId err", th);
        }
        return null;
    }

    public static void reLogin() {
        // mainHandler / context 只在 Service onCreate hook 内赋值；先取局部快照，避免读到半初始化状态或 NPE
        Handler handler = mainHandler;
        Context ctx = context;
        if (handler == null || ctx == null) {
            Log.record("跳过重登录：mainHandler/context 尚未就绪");
            return;
        }
        handler.post(() -> {
            if (reLoginCount.get() < 5) {
                execDelayedHandler(reLoginCount.getAndIncrement() * 5000L);
            } else {
                execDelayedHandler(Math.max(BaseModel.getCheckInterval().getValue(), 180_000));
            }
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setClassName(ClassUtil.PACKAGE_NAME, ClassUtil.CURRENT_USING_ACTIVITY);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            offline = true;
            ctx.startActivity(intent);
        });
    }

    private class AlipayBroadcastReceiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            String action = intent.getAction();
            // Receiver 为运行时注册，Android 13+ 必须 RECEIVER_EXPORTED（模块 App 与支付宝是不同
            // UID，跨进程送达只能靠导出），所以"任意应用都能触发 restart/reLogin"只能在此按 uid 拦
            if (!isTrustedBroadcastSender(context, this)) {
                Log.record("广播来源不在白名单，已忽略#" + action);
                return;
            }
            Log.i("sesame broadcast action:" + action + " intent:" + intent);
            if (action != null) {
                switch (action) {
                    case "com.eg.android.AlipayGphone.lovesky.restart":
                        String userId = intent.getStringExtra("userId");
                        // 默认不执行：这条广播主要来自配置保存（字段页退出、需重挂 hook 的开关），
                        // 用户并没点"执行"；宿主前台服务被销毁的自救路径会显式带 exec=true
                        boolean execAfterRestart = intent.getBooleanExtra("exec", false);
                        if (StringUtil.isEmpty(userId) || Objects.equals(UserIdMap.getCurrentUid(), userId)) {
                            BroadcastReceiver.PendingResult r = goAsync();
                            new Thread(() -> {
                                try {
                                    initHandler(true, execAfterRestart);
                                } catch (Throwable th) {
                                    Log.printStackTrace(TAG, th);
                                }
                                r.finish();
                            }, "Sesame-Restart").start();
                        }
                        break;
                    case "com.eg.android.AlipayGphone.lovesky.execute":
                        // 配置页"执行"按钮会带 group（ModelGroup 的 code）：BASE＝全部任务，
                        // 其余只跑该分组的任务；不带 group 时保持原行为（整轮执行）。
                        String groupCode = intent.getStringExtra("group");
                        String modelCode = intent.getStringExtra("model");
                        boolean force = intent.getBooleanExtra("force", false);
                        BroadcastReceiver.PendingResult r2 = goAsync();
                        new Thread(() -> {
                            try {
                                // 「执行」前必须重载配置：模块开关的 isEnable() 读的是进程内存里的
                                // enableField，而配置刚在 UI 侧改过（保存触发的 restart 广播可能还没到）。
                                // 不重载会出现「刚开启的模块点了执行却不跑」。
                                ConfigV2.load(UserIdMap.getCurrentUid());
                                if ("FriendManageModel".equals(modelCode)) {
                                    // 异常好友名单页的批量删除开关：即时执行一次并自动关闭开关
                                    FriendManageModel.runBatchDeleteNow();
                                } else if (StringUtil.isEmpty(groupCode)) {
                                    initHandler(false);
                                } else if (ModelGroup.BASE == ModelGroup.getByCode(groupCode)) {
                                    ModelTask.stopAllTask();
                                    if (force) {
                                        TimeUtil.sleep(1200L);
                                        Status.clearDailyExecutionState();
                                        Log.record("强制执行：已清空当日执行标记");
                                    }
                                    // 同分组分支：先打提示，避免被森林的同步执行挡在后面
                                    Log.record("开始执行全部任务");
                                    ModelTask.startAllTask(false);
                                } else {
                                    ModelTask.stopAllTask();
                                    if (force) {
                                        TimeUtil.sleep(1200L);
                                        Status.clearDailyExecutionState();
                                        Log.record("强制执行：已清空当日执行标记");
                                    }
                                    // 先打"开始"再启动：森林 isSync=true 会同步阻塞到跑完，
                                    // 若把提示放在 startGroupTask 之后，它会排在森林的执行日志之后（实测晚 20 秒）
                                    Log.record("开始执行分组【" + ModelGroup.getName(groupCode) + "】任务");
                                    int count = ModelTask.startGroupTask(groupCode);
                                    if (count == 0) {
                                        Log.record("分组【" + ModelGroup.getName(groupCode) + "】无可执行任务");
                                    }
                                }
                            } catch (Throwable th) {
                                Log.printStackTrace(TAG, th);
                            }
                            r2.finish();
                        }, "Sesame-Execute").start();
                        break;
                    case "com.eg.android.AlipayGphone.lovesky.reLogin":
                        reLogin();
                        break;
                    case "com.eg.android.AlipayGphone.lovesky.status":
                        try {
                            Log.i(TAG, "broadcast: recv query, send active status");
                            context.sendBroadcast(new Intent("io.github.lovesky.sesame.lovesky.status"));
                        } catch (Throwable th) {
                            Log.err(TAG, "sesame sendBroadcast status err:", th);
                        }
                        break;
                    case "com.eg.android.AlipayGphone.lovesky.rpctest":
                        try {
                            String method = intent.getStringExtra("method");
                            String data = intent.getStringExtra("data");
                            String type = intent.getStringExtra("type");
                            TestRpc.start(method, data, type);
                        } catch (Throwable th) {
                            Log.err(TAG, "sesame rpctest err:", th);
                        }
                        break;
                    case "com.eg.android.AlipayGphone.lovesky.taskTest":
                        try {
                            final String taskId = intent.getStringExtra("taskId");
                            final long waitMs = intent.getLongExtra("waitMs", 5200L);
                            new Thread(() -> {
                                boolean ok = LeiYouJiRpc.completeTask(taskId, waitMs);
                                Log.record("任务测试: taskId=" + taskId + " waitMs=" + waitMs
                                        + " -> " + (ok ? "完成成功" : "完成失败"));
                            }, "Sesame-TaskTest").start();
                        } catch (Throwable th) {
                            Log.err(TAG, "sesame taskTest err:", th);
                        }
                        break;
                    case "com.eg.android.AlipayGphone.lovesky.manualTask":
                        final String manualTask = intent.getStringExtra("task");
                        new Thread(() -> ManualTaskRunner.run(manualTask), "Sesame-ManualTask").start();
                        break;
                    case "com.eg.android.AlipayGphone.lovesky.reloadConfig":
                        // UI 侧修改日志开关等共享配置后通知本进程重载,使开关即时生效
                        try {
                            AppConfig.load();
                            ModelTask.applyThreadPoolSize(AppConfig.INSTANCE.getTaskThreadCount() == null
                                    ? 0 : AppConfig.INSTANCE.getTaskThreadCount());
                            // 「抓包记录」开关即时装卸钩子（原来只在 initHandler 判定，改了必须重启进程才生效）
                            if (AppConfig.INSTANCE.getEnableDebugLog()) {
                                installRpcRecordHook();
                            } else {
                                uninstallRpcRecordHook();
                            }
                            if (AppConfig.INSTANCE.getEnableDebugLog()
                                    || (Boolean.TRUE.equals(AppConfig.INSTANCE.getGameAutoCapture())
                                    && Boolean.TRUE.equals(AppConfig.INSTANCE.getGameCaptureActive()))) {
                                MiniProgramCaptureHook.install(classLoader, processName);
                        // 全通道抓包已覆盖 OkHttp/WebSocket/H5/HttpURLConnection/WebView，旧的两个补丁不再挂载，避免重复记录
                            } else {
                                MiniProgramCaptureHook.uninstall();
                            }
                            // install() 对已安装状态会直接返回，中途打开开关时类加载监听要靠这里补挂
                            ensureCaptureClassLoadHooks();
                            Log.i(TAG, "reload AppConfig from UI");
                        } catch (Throwable th) {
                            Log.err(TAG, "sesame reloadConfig err:", th);
                        }
                        break;
                }
            }
        }
    }

    /**
     * 校验广播发送方是否可信。
     * <p>
     * 该 Receiver 由运行时注册，Android 13 起必须带 {@code RECEIVER_EXPORTED}：模块 App
     * （{@code io.github.lovesky.sesame}）与支付宝是两个不同 UID，跨进程送达只能靠导出，
     * 所以"任意应用都能触发 restart / reLogin"只能在收到广播后按发送方 uid 拦。
     * <p>
     * 白名单：本进程（支付宝自己发的，含由系统代发的 PendingIntent）、模块 App、adb shell（调试用）。
     * <p>
     * 发送方 uid 取自 {@code BroadcastReceiver.getSentFromUid()}——该 API 自 Android 14（API 34）起
     * 提供。低版本无从判定，直接放行以免误伤；Android 14+ 上若返回 {@code Process.INVALID_UID}
     * （广播由系统代发时取不到来源）同样放行并记日志，因为闹钟触发的定时执行走的就是这条路径，
     * 收紧会让定时任务失效。
     *
     * @return true 表示可信，继续处理
     */
    /** 抓包（调试日志 / 游戏抓包）当前是否开启：未开启时不安装任何抓包 hook，避免拖慢宿主 */
    private static boolean isCaptureEnabled() {
        try {
            AppConfig cfg = AppConfig.INSTANCE;
            return Boolean.TRUE.equals(cfg.getEnableDebugLog())
                    || (Boolean.TRUE.equals(cfg.getGameAutoCapture())
                    && Boolean.TRUE.equals(cfg.getGameCaptureActive()));
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isTrustedBroadcastSender(Context context, BroadcastReceiver receiver) {
        try {
            // 发送方 uid 只有 Android 14+ 的 getSentFromUid 能取到；低版本无从判定，放行保持原行为
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                return true;
            }
            int uid = receiver.getSentFromUid();
            if (uid == Process.myUid() || uid == SHELL_UID) {
                return true;
            }
            if (uid == Process.INVALID_UID) {
                // 系统代发的广播（如闹钟到点触发 PendingIntent 的定时执行）取不到来源；
                // 这里放行以免定时任务失效，是本校验唯一的松口
                Log.record("广播来源无法判定，按放行处理");
                return true;
            }
            String[] packages = context.getPackageManager().getPackagesForUid(uid);
            if (packages != null) {
                for (String pkg : packages) {
                    if (MODULE_PACKAGE_NAME.equals(pkg)) {
                        return true;
                    }
                }
            }
            Log.record("广播发送方不可信，已忽略#uid=" + uid);
            return false;
        } catch (Throwable t) {
            // 校验本身出错时放行：宁可退回改动前的行为，也不让 restart/reloadConfig 这类正常
            // 流程因校验异常而失效（出错原因已记日志，便于排查）
            Log.err(TAG, "校验广播发送方失败:", t);
            return true;
        }
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    private void registerBroadcastReceiver(Context context) {
        try {
            if (broadcastReceiverRegistered && broadcastReceiver != null) {
                try {
                    context.unregisterReceiver(broadcastReceiver);
                    broadcastReceiverRegistered = false;
                    Log.i(TAG, "hook unregisterBroadcastReceiver successfully");
                } catch (Throwable t) {
                    Log.err(TAG, "hook unregisterBroadcastReceiver err:", t);
                }
            }

            IntentFilter intentFilter = new IntentFilter();
            intentFilter.addAction("com.eg.android.AlipayGphone.lovesky.restart");
            intentFilter.addAction("com.eg.android.AlipayGphone.lovesky.execute");
            intentFilter.addAction("com.eg.android.AlipayGphone.lovesky.reLogin");
            intentFilter.addAction("com.eg.android.AlipayGphone.lovesky.status");
        intentFilter.addAction("com.eg.android.AlipayGphone.lovesky.rpctest");
        intentFilter.addAction("com.eg.android.AlipayGphone.lovesky.taskTest");
            intentFilter.addAction("com.eg.android.AlipayGphone.lovesky.reloadConfig");
            intentFilter.addAction("com.eg.android.AlipayGphone.lovesky.manualTask");

            broadcastReceiver = new AlipayBroadcastReceiver();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(broadcastReceiver, intentFilter, Context.RECEIVER_EXPORTED);
            } else {
                context.registerReceiver(broadcastReceiver, intentFilter);
            }
            broadcastReceiverRegistered = true;
            Log.i(TAG, "hook registerBroadcastReceiver successfully");
        } catch (Throwable th) {
            Log.err(TAG, "hook registerBroadcastReceiver err:", th);
        }
    }

    // 滑块验证hook注册
    private void initSimplePageManager() {
        if (shouldEnableSimplePageManager()) {
            enableWindowMonitoring(classLoader);
            addHandler("com.alipay.mobile.nebulax.xriver.activity.XRiverActivity", new Captcha1Handler());
            addHandler("com.eg.android.AlipayGphone.AlipayLogin", new Captcha2Handler());
        }
    }

    /**
     * 检查目标应用版本是否需要启用SimplePageManager功能
     *
     * @return true表示版本低于等于10.6.58.99999，需要启用；false表示不需要
     */
    private boolean shouldEnableSimplePageManager() {
        if (alipayVersion.toString().isEmpty()) {
            return false;
        }

        AlipayVersion maxSupported = new AlipayVersion("10.6.58.99999");
        if (alipayVersion.compareTo(maxSupported) > 0) {
            // 只有在不支持时才打印警告
            Log.record("目标应用版本[" + alipayVersion.getVersionString() + "]高于[10.6.58.99999]不支持自动过滑块验证");
            return false;
        }

        return true;
    }

    // ----------------------------------------------------------------
    // 宿主前后台询问的回答
    // ----------------------------------------------------------------

    /** 是否已提示过"如实回答"（该事件会反复出现，只留一次痕） */
    private static volatile boolean honestAnswerLogged;
    /** 是否已提示过"取真实状态失败"（失败原因通常固定，避免刷屏） */
    private static volatile boolean originalCallFailedLogged;

    /**
     * 回答宿主的 {@code isInBackground()}：默认仍按原行为谎报 false（"不在后台"），
     * 只有当宿主**真的**在后台、且询问方是风控/滑块链路时如实回答 true
     * ——否则宿主会在后台尝试展示滑块界面，界面出不来、验证流程一直等用户滑动，切回支付宝即卡死。
     */
    private static boolean answerInBackgroundQuestion(XC_MethodHook.MethodHookParam param) {
        Boolean reallyInBackground = originalBoolean(param, "isInBackground");
        if (reallyInBackground != null && reallyInBackground && isRiskControlCaller()) {
            noteHonestAnswerForRiskControl();
            return true;
        }
        return false;
    }

    /**
     * 回答宿主的 {@code isAtFrontDesk()}：默认仍按原行为谎报 true（"在前台"），
     * 只有当宿主**真的**不在前台、且询问方是风控/滑块链路时如实回答 false。
     */
    private static boolean answerAtFrontDeskQuestion(XC_MethodHook.MethodHookParam param) {
        Boolean atFrontDesk = originalBoolean(param, "isAtFrontDesk");
        if (atFrontDesk != null && !atFrontDesk && isRiskControlCaller()) {
            noteHonestAnswerForRiskControl();
            return false;
        }
        return true;
    }

    /**
     * 调用原方法取真实返回值。
     *
     * @return 真值；取不到（异常 / 非布尔）时返回 null，调用方按原行为谎报
     */
    private static Boolean originalBoolean(XC_MethodHook.MethodHookParam param, String what) {
        try {
            Object result = param.callOriginal();
            return result instanceof Boolean ? (Boolean) result : null;
        } catch (Throwable t) {
            if (!originalCallFailedLogged) {
                originalCallFailedLogged = true;
                Log.err(TAG, "取 " + what + " 真实前后台状态失败，继续按原行为谎报:", t);
            }
            return null;
        }
    }

    /**
     * 询问方是否来自风控/滑块链路（{@code com.alipay.rdssecuritysdk} 等）。
     * <p>只在**真实后台**时才会走到这里，因此不影响前台热路径；只看最上面若干帧，够用且便宜。
     */
    private static boolean isRiskControlCaller() {
        StackTraceElement[] stack = Thread.currentThread().getStackTrace();
        int limit = Math.min(stack.length, 12);
        for (int i = 3; i < limit; i++) {
            String className = stack[i].getClassName();
            if (className.startsWith("com.alipay.rdssecuritysdk")
                    || className.contains("captcha") || className.contains("Captcha")) {
                return true;
            }
        }
        return false;
    }

    private static void noteHonestAnswerForRiskControl() {
        if (honestAnswerLogged) {
            return;
        }
        honestAnswerLogged = true;
        // 运行事件（非成功记录），写入运行日志便于核对；运行日志受「查看运行日志」开关控制
        Log.i("风控/滑块链路在后台询问前后台状态：已如实回答，避免在后台创建滑块界面（界面出不来、切回支付宝卡死）");
    }
}
