package io.github.aw1y2z.sesame.model.task.friend;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.aw1y2z.sesame.hook.ApplicationHook;
import io.github.aw1y2z.sesame.model.task.antForest.AntForestRpcCall;
import io.github.aw1y2z.sesame.model.task.antOcean.AntOceanRpcCall;
import io.github.aw1y2z.sesame.util.FileUtil;
import io.github.aw1y2z.sesame.util.Log;
import io.github.aw1y2z.sesame.util.RandomUtil;
import io.github.aw1y2z.sesame.util.StringUtil;
import io.github.aw1y2z.sesame.util.TimeUtil;
import io.github.aw1y2z.sesame.util.XHelpers;
import io.github.aw1y2z.sesame.util.idMap.UserIdMap;

/**
 * 自动加好友执行器：抓取来源 ID，按控制阀发送好友申请，并把当日状态落盘。
 *
 * <p>测试版只做限次、限时、失败暂停，不加入任何绕过 1009 风控的逻辑。
 */
public final class FriendAddRunner {

    private static final String TAG = "FriendAddRunner";

    private static final int RESULT_REQUEST_SENT = 342;
    private static final int RESULT_ALREADY_FRIEND = 306;
    private static final int RESULT_SUCCESS = 100;

    private static final String STATE_UID = "uid";
    private static final String STATE_DATE = "date";
    private static final String STATE_ATTEMPTED = "attempted";
    private static final String STATE_SUCCESS = "success";
    private static final String STATE_FAILED = "failed";
    private static final String STATE_ADDED = "added";
    private static final String STATE_LAST_ERROR = "lastError";

    private FriendAddRunner() {
    }

    public static void run(boolean sourcePk, boolean sourcePvp, boolean sourceFish,
                           int failPauseMin, int maxFailPerDay, String selfId) {
        try {
            int pauseMin = Math.max(1, Math.min(5, failPauseMin));
            int failLimit = Math.max(1, Math.min(10, maxFailPerDay));
            String today = TimeUtil.getDateStr();

            JSONObject state = loadState(selfId);
            if (!today.equals(state.optString(STATE_DATE, ""))) {
                state = new JSONObject();
                state.put(STATE_UID, selfId);
                state.put(STATE_DATE, today);
            }
            int failedToday = state.optInt(STATE_FAILED, 0);
            if (failedToday >= failLimit) {
                Log.record("自动加好友⏹今日失败已达" + failedToday + "/" + failLimit + "次，今天不再添加好友");
                return;
            }

            List<Candidate> candidates = collect(sourcePk, sourcePvp, sourceFish, selfId);
            if (candidates.isEmpty()) {
                Log.record("自动加好友⏭未从 PK榜 / 1v1 / AI摸鱼抓到可添加的陌生用户ID");
                saveCandidates(new ArrayList<>());
                return;
            }
            saveCandidates(candidates);

            Set<String> friends = new LinkedHashSet<>(UserIdMap.getUserIdSet());
            Set<String> addedToday = loadStringSet(state.optJSONArray(STATE_ADDED));
            List<Candidate> queue = new ArrayList<>();
            for (Candidate c : candidates) {
                if (selfId.equals(c.userId) || friends.contains(c.userId) || addedToday.contains(c.userId)) {
                    continue;
                }
                queue.add(c);
            }
            if (queue.isEmpty()) {
                Log.record("自动加好友✅抓到的 " + candidates.size() + " 个ID都已是好友或今天已添加过");
                return;
            }

            Log.forest("自动加好友👥本轮待添加 " + queue.size() + " 人（失败暂停" + pauseMin
                    + "分钟，今日失败上限" + failLimit + "次）");
            int success = state.optInt(STATE_SUCCESS, 0);
            int attempted = state.optInt(STATE_ATTEMPTED, 0);
            boolean stoppedByFailLimit = false;

            for (Candidate c : queue) {
                if (state.optInt(STATE_FAILED, 0) >= failLimit) {
                    stoppedByFailLimit = true;
                    break;
                }
                boolean added = false;
                while (!added) {
                    if (state.optInt(STATE_FAILED, 0) >= failLimit) {
                        stoppedByFailLimit = true;
                        break;
                    }
                    attempted++;
                    state.put(STATE_ATTEMPTED, attempted);
                    AddResult result = addFriend(c);
                    if (result.ok) {
                        added = true;
                        success++;
                        addedToday.add(c.userId);
                        state.put(STATE_SUCCESS, success);
                        state.put(STATE_ADDED, toJsonArray(addedToday));
                        Log.forest("自动加好友✅[" + c.displayName + "](" + c.sourceLabel + ") "
                                + result.describe());
                        saveState(state);
                        break;
                    }

                    int failed = state.optInt(STATE_FAILED, 0) + 1;
                    state.put(STATE_FAILED, failed);
                    state.put(STATE_LAST_ERROR, result.describe());
                    saveState(state);
                    Log.forest("自动加好友⚠️[" + c.displayName + "](" + c.sourceLabel + ") "
                            + result.describe() + "；今日失败" + failed + "/" + failLimit);
                    if (failed >= failLimit) {
                        stoppedByFailLimit = true;
                        break;
                    }
                    Log.record("自动加好友⏳暂停" + pauseMin + "分钟后重试[" + c.displayName + "]");
                    TimeUtil.sleep(pauseMin * 60_000L);
                }
                if (stoppedByFailLimit) {
                    break;
                }
                // 成功一个后随机间隔，降低连续请求的密度
                TimeUtil.sleep(3000L + RandomUtil.nextInt(0, 5000));
            }

            state.put(STATE_ATTEMPTED, attempted);
            state.put(STATE_SUCCESS, success);
            state.put(STATE_ADDED, toJsonArray(addedToday));
            saveState(state);

            if (stoppedByFailLimit) {
                Log.record("自动加好友⏹今日失败达到" + failLimit + "次，停止添加；成功" + success
                        + "，尝试" + attempted);
            } else {
                Log.record("自动加好友🧾本轮结束：成功" + success + "，尝试" + attempted
                        + "，今日失败" + state.optInt(STATE_FAILED, 0));
            }
        } catch (Throwable t) {
            Log.err(TAG, "friend add err:", t);
        }
    }

    /** 从三个来源抓取 userId，按 userId 去重。 */
    private static List<Candidate> collect(boolean pk, boolean pvp, boolean fish, String selfId) {
        Map<String, Candidate> map = new LinkedHashMap<>();
        if (pk) {
            collectPk(map, selfId);
        }
        if (pvp) {
            collectPvp(map, selfId);
        }
        if (fish) {
            collectFish(map, selfId);
        }
        return new ArrayList<>(map.values());
    }

    private static void collectPk(Map<String, Candidate> map, String selfId) {
        try {
            JSONObject jo = new JSONObject(AntForestRpcCall.queryTopEnergyChallengeRanking());
            if (!MessageUtilOk(jo)) {
                Log.record("自动加好友⚠️PK榜返回异常: " + jo.optString("resultDesc"));
                return;
            }
            int before = map.size();
            collectArray(jo.optJSONArray("friendRanking"), "PK榜", map, selfId);
            collectArray(jo.optJSONArray("totalData"), "PK榜", map, selfId);
            collectObject(jo.optJSONObject("myself"), "PK榜", map, selfId);
            Log.record("自动加好友📥PK榜抓到 " + (map.size() - before) + " 个ID");
        } catch (Throwable t) {
            Log.err(TAG, "collectPk err:", t);
        }
    }

    private static void collectPvp(Map<String, Candidate> map, String selfId) {
        try {
            JSONObject jo = new JSONObject(AntForestRpcCall.queryPvpHomeInfo());
            if (!MessageUtilOk(jo)) {
                Log.record("自动加好友⚠️1v1返回异常: " + jo.optString("resultDesc"));
                return;
            }
            int before = map.size();
            collectObject(jo, "1v1", map, selfId);
            Log.record("自动加好友📥1v1抓到 " + (map.size() - before) + " 个ID");
        } catch (Throwable t) {
            Log.err(TAG, "collectPvp err:", t);
        }
    }

    private static void collectFish(Map<String, Candidate> map, String selfId) {
        try {
            int before = map.size();
            collectObject(new JSONObject(AntOceanRpcCall.antfishHomepage()), "AI摸鱼", map, selfId);
            collectObject(new JSONObject(AntOceanRpcCall.antfishQueryNeedAppraiseFishList()), "AI摸鱼", map, selfId);
            Log.record("自动加好友📥AI摸鱼抓到 " + (map.size() - before) + " 个ID");
        } catch (Throwable t) {
            Log.err(TAG, "collectFish err:", t);
        }
    }

    private static boolean MessageUtilOk(JSONObject jo) {
        String code = jo.optString("resultCode", "");
        return code.isEmpty() || "SUCCESS".equalsIgnoreCase(code) || "100".equals(code);
    }

    private static void collectArray(JSONArray array, String source, Map<String, Candidate> map, String selfId) {
        if (array == null) {
            return;
        }
        for (int i = 0; i < array.length(); i++) {
            collectObject(array.optJSONObject(i), source, map, selfId);
        }
    }

    /** 递归扫描响应里的 userId 字段；只认 2088 开头的支付宝 userId。 */
    private static void collectObject(Object value, String source, Map<String, Candidate> map, String selfId) {
        if (value instanceof JSONObject) {
            JSONObject jo = (JSONObject) value;
            Iterator<String> keys = jo.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                Object child = jo.opt(key);
                if (child instanceof String || child instanceof Number) {
                    String text = String.valueOf(child);
                    String lower = key.toLowerCase();
                    if (isUserIdKey(lower) && looksLikeUserId(text)
                            && !text.equals(selfId) && !map.containsKey(text)) {
                        Candidate c = new Candidate();
                        c.userId = text;
                        c.sourceLabel = source;
                        c.displayName = maskName(text);
                        map.put(text, c);
                    }
                } else {
                    collectObject(child, source, map, selfId);
                }
            }
        } else if (value instanceof JSONArray) {
            JSONArray array = (JSONArray) value;
            for (int i = 0; i < array.length(); i++) {
                collectObject(array.opt(i), source, map, selfId);
            }
        }
    }

    /** 只认明确的用户ID字段，避免把 battleId / playingId 之类误当好友ID。 */
    private static boolean isUserIdKey(String lowerKey) {
        return lowerKey.contains("userid")
                || "friendid".equals(lowerKey)
                || "attackerid".equals(lowerKey)
                || "defenderid".equals(lowerKey)
                || "opponentid".equals(lowerKey)
                || "targetuserid".equals(lowerKey);
    }

    private static boolean looksLikeUserId(String text) {
        return text != null && text.startsWith("2088") && text.length() >= 12 && text.length() <= 32;
    }

    private static String maskName(String userId) {
        try {
            String name = UserIdMap.getMaskName(userId);
            return StringUtil.isEmpty(name) ? "用户" + userId.substring(userId.length() - 4) : name;
        } catch (Throwable ignored) {
            return "用户" + userId.substring(userId.length() - 4);
        }
    }

    /**
     * 走支付宝通讯录「加好友」同一路径：
     * RpcService#getRpcProxy(MobileRelationManagePBService)#addFriendRequest(AddFriendReqPB)。
     */
    private static AddResult addFriend(Candidate c) {
        try {
            ClassLoader classLoader = ApplicationHook.getClassLoader();
            Object rpcService = ApplicationHook.getServiceObject(
                    "com.alipay.mobile.framework.service.common.RpcService");
            if (rpcService == null) {
                return AddResult.fail("RpcService 不可用");
            }
            Class<?> serviceClass = XHelpers.findClass(
                    "com.alipay.mobilerelation.rpc.MobileRelationManagePBService", classLoader);
            Object service = XHelpers.callMethod(rpcService, "getRpcProxy", serviceClass);

            Class<?> reqClass = XHelpers.findClass(
                    "com.alipay.mobilerelation.biz.shared.req.AddFriendReqPB", classLoader);
            Object req = XHelpers.newInstance(reqClass);
            XHelpers.setObjectField(req, "targetUserId", c.userId);
            XHelpers.setObjectField(req, "alipayAccount", "");
            XHelpers.setObjectField(req, "source", "profile");
            XHelpers.setObjectField(req, "message", "");
            XHelpers.setObjectField(req, "bizType", "9");
            XHelpers.setObjectField(req, "remarkName", "");
            XHelpers.setObjectField(req, "showRealName", Boolean.TRUE);
            XHelpers.setObjectField(req, "creator", "");
            XHelpers.setObjectField(req, "notShareMoments", Boolean.FALSE);
            XHelpers.setObjectField(req, "unusual", Boolean.FALSE);
            XHelpers.setObjectField(req, "reqFrom", "");
            XHelpers.setObjectField(req, "sourceBizType", "");

            Object result = XHelpers.callMethod(service, "addFriendRequest", req);
            if (result == null) {
                return AddResult.fail("返回为空");
            }
            int code = intField(result, "resultCode", -1);
            String desc = stringField(result, "resultDesc");
            Boolean success = boolField(result, "success");
            if (code == RESULT_REQUEST_SENT) {
                return AddResult.ok("已发送申请(342)");
            }
            if (code == RESULT_ALREADY_FRIEND) {
                return AddResult.ok("对方已是好友(306)");
            }
            if (code == RESULT_SUCCESS || Boolean.TRUE.equals(success)) {
                return AddResult.ok("添加成功(" + code + ")");
            }
            return AddResult.fail("失败(" + code + ")" + (StringUtil.isEmpty(desc) ? "" : " " + desc));
        } catch (Throwable t) {
            Throwable cause = t;
            while ((cause instanceof java.lang.reflect.InvocationTargetException
                    || cause instanceof RuntimeException)
                    && cause.getCause() != null && cause.getCause() != cause) {
                cause = cause.getCause();
            }
            String message = cause.getMessage();
            return AddResult.fail("调用异常: " + cause.getClass().getSimpleName()
                    + (StringUtil.isEmpty(message) ? "" : " " + message));
        }
    }

    private static int intField(Object obj, String name, int def) {
        try {
            Object v = XHelpers.getObjectField(obj, name);
            return v instanceof Number ? ((Number) v).intValue() : def;
        } catch (Throwable ignored) {
            return def;
        }
    }

    private static String stringField(Object obj, String name) {
        try {
            Object v = XHelpers.getObjectField(obj, name);
            return v == null ? "" : String.valueOf(v);
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static Boolean boolField(Object obj, String name) {
        try {
            Object v = XHelpers.getObjectField(obj, name);
            return v instanceof Boolean ? (Boolean) v : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static JSONObject loadState(String selfId) {
        JSONObject state = new JSONObject();
        try {
            String body = FileUtil.readFromFile(FileUtil.getFriendAddStateFile());
            if (!StringUtil.isEmpty(body)) {
                state = new JSONObject(body);
            }
        } catch (Throwable t) {
            Log.err(TAG, "loadState err:", t);
        }
        if (!selfId.equals(state.optString(STATE_UID, selfId))) {
            state = new JSONObject();
            try {
                state.put(STATE_UID, selfId);
            } catch (Throwable ignored) {
            }
        }
        return state;
    }

    private static void saveState(JSONObject state) {
        try {
            FileUtil.write2File(state.toString(), FileUtil.getFriendAddStateFile());
        } catch (Throwable t) {
            Log.err(TAG, "saveState err:", t);
        }
    }

    private static void saveCandidates(List<Candidate> candidates) {
        try {
            JSONArray array = new JSONArray();
            long now = System.currentTimeMillis();
            for (Candidate c : candidates) {
                JSONObject item = new JSONObject();
                item.put("userId", c.userId);
                item.put("name", c.displayName);
                item.put("source", c.sourceLabel);
                item.put("time", now);
                array.put(item);
            }
            JSONObject root = new JSONObject();
            root.put("time", now);
            root.put("count", candidates.size());
            root.put(STATE_ADDED, array);
            File file = FileUtil.getFriendAddCandidatesFile();
            FileUtil.write2File(root.toString(), file);
        } catch (Throwable t) {
            Log.err(TAG, "saveCandidates err:", t);
        }
    }

    private static Set<String> loadStringSet(JSONArray array) {
        Set<String> set = new LinkedHashSet<>();
        if (array == null) {
            return set;
        }
        for (int i = 0; i < array.length(); i++) {
            String id = array.optString(i, "");
            if (!StringUtil.isEmpty(id)) {
                set.add(id);
            }
        }
        return set;
    }

    private static JSONArray toJsonArray(Set<String> set) {
        JSONArray array = new JSONArray();
        for (String id : set) {
            array.put(id);
        }
        return array;
    }

    private static final class Candidate {
        String userId;
        String displayName;
        String sourceLabel;
    }

    private static final class AddResult {
        final boolean ok;
        final String desc;

        private AddResult(boolean ok, String desc) {
            this.ok = ok;
            this.desc = desc;
        }

        static AddResult ok(String desc) {
            return new AddResult(true, desc);
        }

        static AddResult fail(String desc) {
            return new AddResult(false, desc);
        }

        String describe() {
            return desc;
        }
    }
}
