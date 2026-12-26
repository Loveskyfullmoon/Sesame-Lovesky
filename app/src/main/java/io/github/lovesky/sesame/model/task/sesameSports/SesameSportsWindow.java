package io.github.lovesky.sesame.model.task.sesameSports;

import android.app.Activity;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.Window;
import android.view.WindowManager;

import java.io.File;
import java.lang.ref.WeakReference;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import io.github.lovesky.sesame.hook.ApplicationHook;
import io.github.lovesky.sesame.util.Log;

/**
 * 让「真 Nebula 容器」打开的目标页对用户隐形。
 *
 * <p>背景: 2026-12-13 真机对照证明 —— 服务端认的是支付宝 Nebula 容器在 native 层上报的
 * 「页面已打开」事件。模块自己 new 的不可见 WebView 绕开了容器, 页面渲染得再完整也不计数
 * (8 个版本、20+ 任务、服务端计数 0)。用 startActivity 走真容器是能计数的, 代价是界面被拉到前台。
 *
 * <p>所以这里不换容器, 只改容器窗口的显示属性: 尺寸保持全屏, 让 WebView 的布局、viewport、
 * IntersectionObserver 全按正常手机屏幕算; alpha=0 让用户看不见, FLAG_NOT_TOUCHABLE 让触摸
 * 穿透到底下的窗口, FLAG_NOT_FOCUSABLE 让它不抢输入焦点。页面在里面照常跑, 用户照常干别的。
 *
 * <p>2026-12-13 实测容器类名: com.alipay.mobile.nebulax.xriver.activity.XRiverActivity
 *
 * <p>为避免误伤用户自己划出来的 H5, 只在「模块刚发起打开」的短时间窗口内生效, 且必须命中容器类名。
 */
public final class SesameSportsWindow {

    private static final String TAG = "SPORTS";

    /** 触发隐形的有效时间窗: 覆盖模块发起打开到容器 resume 的整段(含首次冷启动)。 */
    private static final long ARM_WINDOW_MS = 60000L;

    private static volatile long armUntil = 0L;
    /** 模块的体育游乐记流程是否正在跑: 在跑期间出现的 H5 容器一律隐形, 不依赖单次 arm。 */
    private static volatile boolean running = false;
    private static volatile boolean reportedSkip = false;
    private static volatile long hiddenLifetimeMs = 45000L;
    private static WeakReference<Activity> lastHidden = new WeakReference<>(null);
    private static final List<WeakReference<Activity>> hiddenActivities = new ArrayList<>();
    /** 跨进程隐形标记：游戏页可能跑在 :lite1 等独立进程，主进程只能靠文件共享状态。 */
    private static final String STEALTH_MARKER = "sesame_stealth_until";

    private SesameSportsWindow() {
    }

    /** 流程开始/结束时调用。结束会清掉一切待命状态, 之后用户自己开的页面不受影响。 */
    public static void setRunning(boolean value) {
        running = value;
        if (!value) {
            armUntil = 0L;
            hiddenLifetimeMs = 45000L;
            lastHidden = new WeakReference<>(null);
            synchronized (hiddenActivities) {
                hiddenActivities.clear();
            }
        }
        Log.record("体育游乐记🫥 隐形容器" + (value ? "开启" : "关闭"));
    }

    /**
     * 乐园试玩任务专用：在指定时长内把所有 H5 容器隐形，结束时可统一关闭。
     * 试玩任务需要页面真实运行约 3 分钟，比体育游乐记的 45 秒生命周期更长。
     */
    public static void beginStealth(long lifetimeMs) {
        hiddenLifetimeMs = lifetimeMs > 0 ? lifetimeMs : 45000L;
        running = true;
        armUntil = 0L;
        reportedSkip = false;
        lastHidden = new WeakReference<>(null);
        synchronized (hiddenActivities) {
            hiddenActivities.clear();
        }
        Context context = ApplicationHook.getContext();
        if (context != null) {
            writeStealthMarker(context, System.currentTimeMillis() + hiddenLifetimeMs);
        }
        Log.record("乐园试玩🫥 隐形容器开启，最长 " + (hiddenLifetimeMs / 1000L) + " 秒");
    }

    /** 结束试玩隐形流程：关闭所有处于隐形状态的试玩容器（包括 :lite1 独立进程里的游戏页）。 */
    public static void endStealth() {
        Context context = ApplicationHook.getContext();
        if (context != null) {
            clearStealthMarker(context);
        }
        List<WeakReference<Activity>> copy;
        synchronized (hiddenActivities) {
            copy = new ArrayList<>(hiddenActivities);
            hiddenActivities.clear();
        }
        for (WeakReference<Activity> ref : copy) {
            final Activity activity = ref == null ? null : ref.get();
            if (activity == null) {
                continue;
            }
            try {
                activity.runOnUiThread(() -> {
                    try {
                        if (!activity.isFinishing() && !activity.isDestroyed()) {
                            activity.finish();
                        }
                    } catch (Throwable ignored) {
                    }
                });
            } catch (Throwable ignored) {
            }
        }
        running = false;
        hiddenLifetimeMs = 45000L;
        armUntil = 0L;
        lastHidden = new WeakReference<>(null);
        Log.record("乐园试玩🫥 隐形容器关闭");
    }

    private static void writeStealthMarker(Context context, long deadline) {
        try {
            File file = new File(context.getFilesDir(), STEALTH_MARKER);
            Files.write(file.toPath(), String.valueOf(deadline).getBytes(StandardCharsets.UTF_8));
        } catch (Throwable t) {
            Log.err(TAG, "写入隐形标记失败", t);
        }
    }

    private static void clearStealthMarker(Context context) {
        try {
            Files.deleteIfExists(new File(context.getFilesDir(), STEALTH_MARKER).toPath());
        } catch (Throwable ignored) {
        }
    }

    private static long stealthMarkerUntil(Activity activity) {
        try {
            File file = new File(activity.getFilesDir(), STEALTH_MARKER);
            if (!file.exists()) {
                return 0L;
            }
            String text = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8).trim();
            return Long.parseLong(text);
        } catch (Throwable ignored) {
            return 0L;
        }
    }

    /** 隐形标记失效（主进程已结束试玩）时，独立进程里的隐藏容器自行关闭。 */
    private static void watchStealthEnd(final Activity activity) {
        if (activity.getMainLooper() == null) {
            return;
        }
        Handler handler = new Handler(activity.getMainLooper());
        Runnable runnable = new Runnable() {
            @Override
            public void run() {
                try {
                    if (activity.isFinishing() || activity.isDestroyed()) {
                        return;
                    }
                    if (stealthMarkerUntil(activity) <= System.currentTimeMillis()) {
                        activity.finish();
                        return;
                    }
                    handler.postDelayed(this, 1500L);
                } catch (Throwable ignored) {
                }
            }
        };
        handler.postDelayed(runnable, 1500L);
    }

    /** openUrl 发起前调用: 声明「接下来打开的容器请隐形」。 */
    public static void arm() {
        armUntil = System.currentTimeMillis() + ARM_WINDOW_MS;
        reportedSkip = false;
        Log.record("体育游乐记🫥 待命: 下一个 H5 容器将隐形");
    }

    /** 收尾: 取消待命, 防止窗口过期后误伤。 */
    public static void disarm() {
        armUntil = 0L;
    }

    /**
     * 容器 resume 之前调用: 命中就立刻改窗口, 赶在真正显示出来之前。
     * 由 {@code Instrumentation.callActivityOnResume} 触发 —— 任何 Activity 都必经这里,
     * 不像 {@code Activity.onResume} 会被子类重写而漏掉。
     */
    public static void applyIfArmed(Activity activity) {
        if (activity == null) {
            return;
        }
        long now = System.currentTimeMillis();
        long until = armUntil;
        boolean armed = until > 0L && now <= until;
        long stealthUntil = stealthMarkerUntil(activity);
        boolean stealth = stealthUntil > now;
        // 三个入口都算「该隐形」: 单次 arm、体育游乐记流程、或乐园试玩跨进程隐形标记
        if (!armed && !running && !stealth) {
            return;
        }
        if (stealth) {
            long remaining = stealthUntil - now;
            if (remaining > 1000L) {
                hiddenLifetimeMs = remaining;
            }
        }
        if (!isH5Container(activity)) {
            if (armed && !reportedSkip) {
                reportedSkip = true;
                Log.record("体育游乐记🫥 待命中但未命中容器: " + activity.getClass().getName());
            }
            return;
        }
        armUntil = 0L;
        lastHidden = new WeakReference<>(activity);
        synchronized (hiddenActivities) {
            hiddenActivities.add(new WeakReference<>(activity));
        }
        Log.record((running || stealth ? "隐形容器" : "体育游乐记🫥") + "命中容器, 开始隐形: "
                + activity.getClass().getName());
        hide(activity);
        if (stealth) {
            watchStealthEnd(activity);
        }
    }

    /** resume 之后补一次: 容器自己可能在 onCreate/onResume 里重设过窗口属性。 */
    public static void reinforce(Activity activity) {
        if (activity == null) {
            return;
        }
        Activity target = lastHidden.get();
        if (target == null || target != activity) {
            return;
        }
        hide(activity);
    }

    /** 在 resume 之后再补一次, 覆盖容器在 onResume 里重新设置窗口的情况。 */
    public static void reinforceDelayed(final Activity activity) {
        if (activity == null) {
            return;
        }
        Runnable task = () -> {
            Activity target = lastHidden.get();
            if (target != null && target == activity) {
                hide(activity);
            }
        };
        if (activity.getMainLooper() != null) {
            new android.os.Handler(activity.getMainLooper()).postDelayed(task, 400L);
        }
    }

    private static boolean isH5Container(Activity activity) {
        String name = activity.getClass().getName();
        return name.contains("H5Activity")
                || name.contains("H5PageActivity")
                || name.contains("XRiverActivity")
                || name.contains("Nebula")
                || name.contains("nebulacore")
                || name.contains("nebulax")
                // 2026-12-13 实测: 打开任务页前会先起一个 SchemeLauncherActivity 中转,
                // 它不隐形就会短暂闪前台(再跳 XRiverActivity), 是「闪一下」的直接来源。
                || name.contains("SchemeLauncherActivity");
    }

    private static void hide(final Activity activity) {
        // 时机很关键: onResume 之前 Window 还没 attach 到 WindowManager, 那时 setAttributes
        // 会被随后的 addView 覆盖掉, 参数不生效。所以立刻改一次, 再在 attach 之后连补几次。
        //
        // 窗口参数与 LiteStealthHook 保持一致：全尺寸移到屏幕右侧（x=屏幕宽度），不使用负坐标，
        // 也不再使用 alpha=0 透明窗口（透明窗口不会推进真实游戏任务）。
        hideOnce(activity);
        postHide(activity, 80L);
        postHide(activity, 260L);
        postHide(activity, 700L);
        postHide(activity, 1500L);
        // 兜底: 生命周期到期后这个容器还活着就主动关掉, 防止卡在黑屏里退不出去
        scheduleSafetyFinish(activity, hiddenLifetimeMs);
    }

    /** 卡死保护: 超时还在前台就自己关掉, 保证用户一定能退回上一层。 */
    private static void scheduleSafetyFinish(final Activity activity, long delayMs) {
        if (activity.getMainLooper() == null) {
            return;
        }
        new android.os.Handler(activity.getMainLooper()).postDelayed(() -> {
            try {
                if (!activity.isFinishing() && !activity.isDestroyed()) {
                    Log.record("隐形容器🫥 超时未退, 兜底关闭: "
                            + activity.getClass().getSimpleName());
                    activity.finish();
                }
            } catch (Throwable ignored) {
                // 已销毁就什么都不用做
            }
        }, delayMs);
    }

    private static void postHide(final Activity activity, long delayMs) {
        Runnable task = () -> hideOnce(activity);
        if (activity.getMainLooper() == null) {
            return;
        }
        new android.os.Handler(activity.getMainLooper()).postDelayed(task, delayMs);
    }

    private static void hideOnce(final Activity activity) {
        Runnable task = () -> {
            try {
                Window window = activity.getWindow();
                if (window == null) {
                    return;
                }
                WindowManager.LayoutParams lp = window.getAttributes();
                // 尺寸保持全屏: 页面按正常手机屏幕布局, 曝光判定才不会失败。
                // 采用「全尺寸移出屏幕」而不是 alpha=0 透明: 透明窗口测试中页面不会推进任务，
                // 移出屏幕能让容器保持正常绘制与上报，同时用户看不到、也点不到。
                lp.width = WindowManager.LayoutParams.MATCH_PARENT;
                lp.height = WindowManager.LayoutParams.MATCH_PARENT;
                lp.gravity = android.view.Gravity.TOP | android.view.Gravity.START;
                lp.x = activity.getResources().getDisplayMetrics().widthPixels;
                lp.y = 0;
                lp.alpha = 1f;
                lp.dimAmount = 0f;
                lp.flags |= WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                        | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL;
                window.setAttributes(lp);
                android.view.View decor = window.getDecorView();
                if (decor != null) {
                    decor.setAlpha(1f);
                }
                Log.record("体育游乐记🫥 容器已移出屏幕: " + activity.getClass().getSimpleName());
            } catch (Throwable t) {
                Log.err(TAG, "容器移出屏幕失败", t);
            }
        };
        if (Looper.myLooper() == Looper.getMainLooper()) {
            task.run();
        } else {
            activity.runOnUiThread(task);
        }
    }
}
