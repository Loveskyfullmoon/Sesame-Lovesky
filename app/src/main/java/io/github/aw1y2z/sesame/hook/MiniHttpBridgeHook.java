package io.github.aw1y2z.sesame.hook;

import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.Set;

import io.github.aw1y2z.sesame.util.Log;
import io.github.aw1y2z.sesame.util.StringUtil;
import io.github.aw1y2z.sesame.util.XHelpers;
import io.github.aw1y2z.sesame.util.compat.XC_MethodHook;

/**
 * 小程序 ariver HTTP bridge / H5 RPC 抓包（GR 1.8.10.1 HTTP bridge 部分的精简移植）。
 * <p>MiniProgramHook 覆盖 AsyncRequestHandler 与 HttpRequestResponseTrigger；
 * 这里补 httpRequest 与 nebula H5RpcUtil 两个入口，覆盖不走上面两个类的请求。
 */
public final class MiniHttpBridgeHook {

    private static final String TAG = "MiniHttpBridge";
    private static final Set<String> hooked = new HashSet<>();

    private static final String ARIVER_HTTP = "com.alibaba.ariver.commonability.network.http.HttpRequestBridgeExtension";
    private static final String NEBULA_RPC = "com.alipay.mobile.nebulaappproxy.api.rpc.H5RpcUtil";

    private MiniHttpBridgeHook() {
    }

    public static synchronized void install(ClassLoader cl) {
        if (cl == null) {
            return;
        }
        hookClass(cl, ARIVER_HTTP, "MINI httpRequest");
        hookClass(cl, NEBULA_RPC, "MINI h5rpc");
    }

    private static void hookClass(ClassLoader cl, String className, String tag) {
        try {
            Class<?> c = XHelpers.findClassIfExists(className, cl);
            if (c == null || !hooked.add(className)) {
                return;
            }
            for (Method m : c.getDeclaredMethods()) {
                try {
                    m.setAccessible(true);
                    XHelpers.hookMember(m, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam p) {
                            try {
                                String url = firstUrl(p.args);
                                String body = largestJson(p.args);
                                if (url.isEmpty() && body.isEmpty()) {
                                    return;
                                }
                                Log.capture("记录\n时间: " + System.currentTimeMillis()
                                        + "\n方法: " + tag + (url.isEmpty() ? "" : " " + url)
                                        + "\n参数: \n数据: " + clip(body) + "\n");
                            } catch (Throwable ignored) {
                            }
                        }
                    });
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable t) {
            Log.debug(TAG + " skip " + className + ": " + t.getMessage());
        }
    }

    private static String firstUrl(Object[] args) {
        if (args == null) {
            return "";
        }
        for (Object arg : args) {
            if (arg instanceof String) {
                String s = (String) arg;
                if (s.startsWith("http://") || s.startsWith("https://")) {
                    return s;
                }
            }
        }
        return "";
    }

    private static String largestJson(Object[] args) {
        if (args == null) {
            return "";
        }
        String best = "";
        for (Object arg : args) {
            if (arg instanceof String) {
                String s = (String) arg;
                if (s.length() > best.length() && (s.startsWith("{") || s.startsWith("["))) {
                    best = s;
                }
            }
        }
        return best;
    }

    private static String clip(String s) {
        if (StringUtil.isEmpty(s)) {
            return "";
        }
        return s.length() > 20000 ? s.substring(0, 20000) + "…" : s;
    }
}
