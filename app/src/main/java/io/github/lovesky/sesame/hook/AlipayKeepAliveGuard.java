package io.github.lovesky.sesame.hook;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

import io.github.lovesky.sesame.util.ClassUtil;
import io.github.lovesky.sesame.util.Log;
import io.github.lovesky.sesame.util.XHelpers;
import io.github.lovesky.sesame.util.compat.XC_MethodHook;

/**
 * 防支付宝"后台进程重置"自杀守护。
 * <p>支付宝内置后台清理链路：BackgroundReceiver → ProcessReset.triggerProcessReset →
 * ProcResetService → CleanUtil.killSelf，会在后台运行一段时间后把同一 UID 下所有进程
 * （主进程、:push、:tools…）一起 SIGKILL，且不再主动拉起——模块任务线程随之消失，
 * 表现为凌晨 1 点前后任务突然停住、支付宝也没重启、后续切号与定时链全部中断。
 * <p>修复思路：模块启用且主进程存活期间，主进程每 15 秒把"存活租约"写入应用私有文件；
 * 每个支付宝进程（含 :push 等子进程）都挂上对这条自杀链路的拦截 hook，租约有效时
 * 直接跳过原方法（不杀进程），任务流程保持在线；模块被禁用或主进程退出后租约过期，
 * 支付宝恢复原有清理行为。
 */
public final class AlipayKeepAliveGuard {

    private static final String TAG = "KeepAliveGuard";

    /** 存于 /data/data/&lt;pkg&gt;/files 下，同一 UID 的所有进程都能读写 */
    private static final String MARKER_NAME = "sesame_keep_alive_until";

    /** 主进程刷新租约的间隔 */
    private static final long HEARTBEAT_INTERVAL_MS = 15_000L;
    /** 租约有效期：主进程被杀或卡死后最多 10 分钟自动失效，不会永久阻止支付宝正常清理 */
    private static final long LEASE_MS = 10 * 60_000L;

    /** 需要拦截的"自我了断"入口：类名 + 方法名（覆盖所有同名重载） */
    private static final String[][] TARGETS = {
            {"com.alipay.mobile.commonbiz.receiver.BackgroundReceiver", "resetProcess"},
            {"com.alipay.mobile.clean.ProcessResetReceiver", "onReceive"},
            {"com.alipay.mobile.clean.ProcessReset", "triggerProcessReset"},
            {"com.alipay.mobile.clean.ProcResetService", "triggerReset"},
            {"com.alipay.mobile.clean.CleanUtil", "killSelf"},
    };

    private static final Object HEARTBEAT_LOCK = new Object();
    private static volatile boolean active = false;
    private static Thread heartbeatThread;

    private static final AtomicBoolean INSTALLED = new AtomicBoolean(false);
    private static final AtomicLong lastInterceptLogAt = new AtomicLong(0L);
    private static final AtomicLong interceptCount = new AtomicLong(0L);

    private AlipayKeepAliveGuard() {
    }

    // ------------------------------------------------------------------
    // 主进程：维护"存续租约"
    // ------------------------------------------------------------------

    /**
     * 由主进程调用：模块启用且初始化完成后置为 true，模块禁用 / 宿主服务销毁 / 初始化失败时置为 false。
     * <p>true：立刻写入租约并启动后台心跳线程每 15 秒续期；false：立刻写入 0，让拦截失效。
     */
    public static void setActive(boolean wantActive) {
        try {
            synchronized (HEARTBEAT_LOCK) {
                active = wantActive;
                if (!wantActive) {
                    writeMarker(0L);
                    return;
                }
                writeMarker(System.currentTimeMillis() + LEASE_MS);
                if (heartbeatThread == null || !heartbeatThread.isAlive()) {
                    Thread t = new Thread(() -> {
                        while (true) {
                            try {
                                Thread.sleep(HEARTBEAT_INTERVAL_MS);
                            } catch (InterruptedException e) {
                                return;
                            }
                            if (active) {
                                writeMarker(System.currentTimeMillis() + LEASE_MS);
                            }
                        }
                    }, "Sesame-KeepAliveBeat");
                    t.setDaemon(true);
                    t.start();
                    heartbeatThread = t;
                }
            }
        } catch (Throwable t) {
            try {
                android.util.Log.e(TAG, "setActive err", t);
            } catch (Throwable ignored) {
            }
        }
    }

    private static void writeMarker(long untilMillis) {
        try {
            File f = markerFile();
            if (f == null) {
                return;
            }
            File dir = f.getParentFile();
            if (dir != null && !dir.exists()) {
                dir.mkdirs();
            }
            byte[] data = Long.toString(untilMillis).getBytes(StandardCharsets.UTF_8);
            File tmp = new File(dir, MARKER_NAME + ".tmp");
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                out.write(data);
                out.getFD().sync();
            }
            if (!tmp.renameTo(f)) {
                try (FileOutputStream out = new FileOutputStream(f)) {
                    out.write(data);
                    out.getFD().sync();
                }
                tmp.delete();
            }
        } catch (Throwable ignored) {
        }
    }

    private static File markerFile() {
        try {
            Context ctx = ApplicationHook.getContext();
            if (ctx != null) {
                return new File(ctx.getFilesDir(), MARKER_NAME);
            }
        } catch (Throwable ignored) {
        }
        try {
            Object app = Class.forName("android.app.ActivityThread")
                    .getMethod("currentApplication").invoke(null);
            if (app instanceof Context) {
                return new File(((Context) app).getFilesDir(), MARKER_NAME);
            }
        } catch (Throwable ignored) {
        }
        try {
            return new File("/data/data/" + ClassUtil.PACKAGE_NAME + "/files/" + MARKER_NAME);
        } catch (Throwable ignored) {
            return null;
        }
    }

    // ------------------------------------------------------------------
    // 所有支付宝进程：拦截"后台进程重置"自杀链路
    // ------------------------------------------------------------------

    /**
     * 安装拦截 hook。每个支付宝进程（主进程、:push、:nebula、:lite…）在 onPackageReady 时调用一次。
     * <p>目标类可能尚未加载/暂不可见，这里用守护线程重试最多 2 分钟，找到即挂，不阻塞宿主启动。
     */
    public static void install(final ClassLoader classLoader, final String processName) {
        if (classLoader == null) {
            return;
        }
        if (!INSTALLED.compareAndSet(false, true)) {
            return;
        }
        try {
            Thread thread = new Thread(() -> {
                try {
                    boolean[] done = new boolean[TARGETS.length];
                    Set<Method> hookedMethods = Collections.synchronizedSet(new HashSet<>());
                    long deadline = System.currentTimeMillis() + 120_000L;
                    while (true) {
                        boolean anyMissing = false;
                        for (int i = 0; i < TARGETS.length; i++) {
                            if (done[i]) {
                                continue;
                            }
                            List<Class<?>> classes = resolveTargetClasses(TARGETS[i][0], classLoader);
                            if (classes.isEmpty()) {
                                anyMissing = true;
                                continue;
                            }
                            int hooked = 0;
                            for (Class<?> clazz : classes) {
                                hooked += hookMethods(clazz, TARGETS[i][1], processName, hookedMethods);
                            }
                            if (hooked > 0) {
                                done[i] = true;
                            } else {
                                anyMissing = true;
                            }
                        }
                        if (!anyMissing || System.currentTimeMillis() >= deadline) {
                            break;
                        }
                        try {
                            Thread.sleep(2000L);
                        } catch (InterruptedException e) {
                            return;
                        }
                    }
                    int total = 0;
                    for (boolean d : done) {
                        if (d) {
                            total++;
                        }
                    }
                    try {
                        Log.i(TAG, "self-kill guard installed proc=" + processName + " targets=" + total + "/" + TARGETS.length);
                    } catch (Throwable ignored) {
                    }
                } catch (Throwable th) {
                    try {
                        android.util.Log.e(TAG, "guard install err", th);
                    } catch (Throwable ignored) {
                    }
                }
            }, "Sesame-KeepAliveGuard");
            thread.setDaemon(true);
            thread.start();
        } catch (Throwable ignored) {
        }
    }

    /** 依次用宿主 ClassLoader、Application ClassLoader 尝试加载目标类，去重后返回 */
    private static List<Class<?>> resolveTargetClasses(String className, ClassLoader loader) {
        List<Class<?>> result = new ArrayList<>(2);
        Class<?> c = XHelpers.findClassIfExists(className, loader);
        if (c != null) {
            result.add(c);
        }
        try {
            Context ctx = ApplicationHook.getContext();
            ClassLoader appCl = ctx == null ? null : ctx.getClassLoader();
            if (appCl != null && appCl != loader) {
                Class<?> c2 = XHelpers.findClassIfExists(className, appCl);
                if (c2 != null && !result.contains(c2)) {
                    result.add(c2);
                }
            }
        } catch (Throwable ignored) {
        }
        return result;
    }

    private static int hookMethods(final Class<?> clazz, final String methodName,
                                   final String processName, Set<Method> hookedMethods) {
        int count = 0;
        try {
            for (final Method m : clazz.getDeclaredMethods()) {
                if (!m.getName().equals(methodName)) {
                    continue;
                }
                if (!hookedMethods.add(m)) {
                    continue;
                }
                try {
                    m.setAccessible(true);
                } catch (Throwable ignored) {
                }
                try {
                    XHelpers.hookMember(m, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            try {
                                if (!isKeepAliveActive()) {
                                    return;
                                }
                                long n = interceptCount.incrementAndGet();
                                param.setResult(defaultValue(m.getReturnType()));
                                long now = System.currentTimeMillis();
                                long last = lastInterceptLogAt.get();
                                if (now - last > 30_000L && lastInterceptLogAt.compareAndSet(last, now)) {
                                    String msg = "🛡 已拦截支付宝后台进程重置("
                                            + clazz.getSimpleName() + "." + methodName
                                            + ")，保持进程在线以继续任务流程";
                                    try {
                                        Log.record(msg);
                                    } catch (Throwable ignored) {
                                    }
                                    try {
                                        android.util.Log.i(TAG, msg + " count=" + n
                                                + " proc=" + processName + " pid=" + android.os.Process.myPid());
                                    } catch (Throwable ignored) {
                                    }
                                }
                            } catch (Throwable ignored) {
                            }
                        }
                    });
                    count++;
                } catch (Throwable t) {
                    try {
                        android.util.Log.e(TAG, "hook " + clazz.getName() + "." + methodName + " err", t);
                    } catch (Throwable ignored) {
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return count;
    }

    private static Object defaultValue(Class<?> type) {
        if (type == null || type == void.class || !type.isPrimitive()) {
            return null;
        }
        if (type == boolean.class) {
            return Boolean.FALSE;
        }
        if (type == byte.class) {
            return (byte) 0;
        }
        if (type == short.class) {
            return (short) 0;
        }
        if (type == char.class) {
            return (char) 0;
        }
        if (type == int.class) {
            return 0;
        }
        if (type == long.class) {
            return 0L;
        }
        if (type == float.class) {
            return 0f;
        }
        if (type == double.class) {
            return 0d;
        }
        return null;
    }

    /** 租约是否有效：主进程存活且模块启用期间为 true */
    private static boolean isKeepAliveActive() {
        try {
            File f = markerFile();
            if (f == null || !f.exists()) {
                return false;
            }
            byte[] bytes = Files.readAllBytes(f.toPath());
            String s = new String(bytes, StandardCharsets.UTF_8).trim();
            long until = Long.parseLong(s);
            long now = System.currentTimeMillis();
            return until > now && until <= now + LEASE_MS + 60_000L;
        } catch (Throwable ignored) {
            return false;
        }
    }
}
