package io.github.lovesky.sesame.rpc.intervallimit;

import io.github.lovesky.sesame.util.Log;
import io.github.lovesky.sesame.util.TimeUtil;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class RpcIntervalLimit {

    private static final IntervalLimit defaultIntervalLimit = new DefaultIntervalLimit(50);

    private static final Map<String, IntervalLimit> intervalLimitMap = new ConcurrentHashMap<>();

    /** 多线程收取线路标记：为 true 时各线路线程独立计算接口间隔，互不阻塞 */
    private static final ThreadLocal<Boolean> LINE_WORKER = ThreadLocal.withInitial(() -> Boolean.FALSE);
    private static final ThreadLocal<Map<String, Long>> LINE_LAST_TIME = ThreadLocal.withInitial(HashMap::new);

    public static void setLineWorker(boolean on) {
        if (on) {
            LINE_LAST_TIME.get().clear();
            LINE_WORKER.set(Boolean.TRUE);
        } else {
            LINE_WORKER.set(Boolean.FALSE);
            LINE_LAST_TIME.get().clear();
        }
    }

    public static boolean isLineWorker() {
        return Boolean.TRUE.equals(LINE_WORKER.get());
    }

    public static synchronized void addIntervalLimit(String method, Integer interval) {
        addIntervalLimit(method, new DefaultIntervalLimit(interval));
    }

    public static synchronized void addIntervalLimit(String method, IntervalLimit intervalLimit) {
        if (intervalLimitMap.containsKey(method)) {
            Log.i("方法：" + method + " 间隔限制已存在");
            throw new IllegalArgumentException("方法：" + method + " 间隔限制已存在");
        }
        intervalLimitMap.put(method, intervalLimit);
    }

    public static synchronized void updateIntervalLimit(String method, Integer interval) {
        updateIntervalLimit(method, new DefaultIntervalLimit(interval));
    }

    public static synchronized void updateIntervalLimit(String method, IntervalLimit intervalLimit) {
        intervalLimitMap.put(method, intervalLimit);
    }

    public static void enterIntervalLimit(String method) {
        IntervalLimit intervalLimit = intervalLimitMap.get(method);
        if (intervalLimit == null) {
            intervalLimit = defaultIntervalLimit;
        }
        if (LINE_WORKER.get()) {
            // 多线程收取线路：每个线路线程各自维护上次请求时间，按配置间隔独立节流
            Map<String, Long> lastMap = LINE_LAST_TIME.get();
            long interval = intervalLimit.getInterval();
            Long last = lastMap.get(method);
            if (last != null) {
                long sleep = interval - System.currentTimeMillis() + last;
                if (sleep > 0) {
                    TimeUtil.sleep(sleep);
                }
            }
            lastMap.put(method, System.currentTimeMillis());
            return;
        }
        synchronized (intervalLimit) {
            long sleep = intervalLimit.getInterval() - System.currentTimeMillis() + intervalLimit.getTime();
            if (sleep > 0) {
                TimeUtil.sleep(sleep);
            }
            intervalLimit.setTime(System.currentTimeMillis());
        }
    }

    public static synchronized void clearIntervalLimit() {
        intervalLimitMap.clear();
    }

}
