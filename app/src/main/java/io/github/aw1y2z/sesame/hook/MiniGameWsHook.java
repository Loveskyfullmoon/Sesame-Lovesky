package io.github.aw1y2z.sesame.hook;

import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.Set;

import io.github.aw1y2z.sesame.util.Log;
import io.github.aw1y2z.sesame.util.StringUtil;
import io.github.aw1y2z.sesame.util.XHelpers;
import io.github.aw1y2z.sesame.util.compat.XC_MethodHook;

/**
 * 小游戏 WebSocket 抓包（GR 1.8.10.1 的 WS 部分精简移植）。
 * <p>ariver 的 HTTP bridge / XHR 由 {@link MiniProgramHook} 覆盖；这里补
 * ariver WebSocket 桥、OkHttp RealWebSocket 与 WebSocketListener，
 * 主要给“游戏内跑图/战斗/招募”这类非 HTTP 操作留痕。
 */
public final class MiniGameWsHook {

    private static final String TAG = "MiniGameWs";
    private static final Set<String> hooked = new HashSet<>();

    private static final String ARIVER_WS = "com.alibaba.ariver.commonability.network.websocket.WebSocketBridgeExtension";
    private static final String OKHTTP_WS = "okhttp3.RealWebSocket";
    private static final String OKHTTP_LISTENER = "okhttp3.WebSocketListener";

    private MiniGameWsHook() {
    }

    public static synchronized void install(ClassLoader cl) {
        if (cl == null) {
            return;
        }
        hookAriver(cl);
        hookOkHttp(cl);
    }

    private static void hookAriver(ClassLoader cl) {
        try {
            Class<?> c = XHelpers.findClassIfExists(ARIVER_WS, cl);
            if (c == null || !hooked.add(ARIVER_WS)) {
                return;
            }
            hookAll(c, "connectSocket", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam p) {
                    String url = firstUrl(p.args);
                    if (!url.isEmpty()) {
                        Log.capture("记录\n时间: " + System.currentTimeMillis()
                                + "\n方法: MINI WS connect " + url + "\n参数: \n数据: \n");
                    }
                }
            });
            hookAll(c, "sendSocketMessage", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam p) {
                    String data = firstString(p.args);
                    if (!data.isEmpty()) {
                        Log.capture("记录\n时间: " + System.currentTimeMillis()
                                + "\n方法: MINI WS send\n参数: \n数据: " + clip(data) + "\n");
                    }
                }
            });
            for (String name : new String[]{"onSocketMessage", "onMessage", "onReceiveMessage",
                    "handleMessage", "dispatchMessage", "notifyMessage", "onSocketTaskMessage"}) {
                hookAll(c, name, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam p) {
                        String data = firstString(p.args);
                        if (!data.isEmpty()) {
                            Log.capture("记录\n时间: " + System.currentTimeMillis()
                                    + "\n方法: MINI WS recv\n参数: \n数据: " + clip(data) + "\n");
                        }
                    }
                });
            }
        } catch (Throwable t) {
            Log.debug(TAG + " ariver ws skip: " + t.getMessage());
        }
    }

    private static void hookOkHttp(ClassLoader cl) {
        try {
            Class<?> send = XHelpers.findClassIfExists(OKHTTP_WS, cl);
            if (send != null && hooked.add(OKHTTP_WS)) {
                hookAll(send, "send", new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam p) {
                        String data = argToString(p.args, 0);
                        if (!data.isEmpty()) {
                            Log.capture("记录\n时间: " + System.currentTimeMillis()
                                    + "\n方法: MINI WS okhttp-send\n参数: \n数据: " + clip(data) + "\n");
                        }
                    }
                });
            }
            Class<?> listener = XHelpers.findClassIfExists(OKHTTP_LISTENER, cl);
            if (listener != null && hooked.add(OKHTTP_LISTENER)) {
                hookAll(listener, "onMessage", new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam p) {
                        String data = argToString(p.args, 1);
                        if (!data.isEmpty()) {
                            Log.capture("记录\n时间: " + System.currentTimeMillis()
                                    + "\n方法: MINI WS recv\n参数: \n数据: " + clip(data) + "\n");
                        }
                    }
                });
            }
        } catch (Throwable t) {
            Log.debug(TAG + " okhttp ws skip: " + t.getMessage());
        }
    }

    private static void hookAll(Class<?> clazz, String name, XC_MethodHook callback) {
        try {
            for (Method m : clazz.getDeclaredMethods()) {
                if (!m.getName().equals(name)) {
                    continue;
                }
                try {
                    m.setAccessible(true);
                    XHelpers.hookMember(m, callback);
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static String firstUrl(Object[] args) {
        if (args == null) {
            return "";
        }
        for (Object arg : args) {
            if (arg instanceof String) {
                String s = (String) arg;
                if (s.startsWith("ws://") || s.startsWith("wss://")) {
                    return s;
                }
            }
        }
        return "";
    }

    private static String firstString(Object[] args) {
        if (args == null) {
            return "";
        }
        for (Object arg : args) {
            if (arg instanceof String && !((String) arg).isEmpty()) {
                return (String) arg;
            }
        }
        return "";
    }

    private static String argToString(Object[] args, int index) {
        if (args == null || index < 0 || index >= args.length || args[index] == null) {
            return "";
        }
        Object arg = args[index];
        if (arg instanceof String) {
            return "text:" + arg;
        }
        if (arg instanceof byte[]) {
            return "base64:" + android.util.Base64.encodeToString((byte[]) arg, android.util.Base64.NO_WRAP);
        }
        try {
            Object bytes = XHelpers.callMethod(arg, "toByteArray");
            if (bytes instanceof byte[]) {
                return "base64:" + android.util.Base64.encodeToString((byte[]) bytes, android.util.Base64.NO_WRAP);
            }
        } catch (Throwable ignored) {
        }
        return String.valueOf(arg);
    }

    private static String clip(String s) {
        if (StringUtil.isEmpty(s)) {
            return "";
        }
        return s.length() > 20000 ? s.substring(0, 20000) + "…" : s;
    }
}
