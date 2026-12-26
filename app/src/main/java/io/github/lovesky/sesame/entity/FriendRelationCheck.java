package io.github.lovesky.sesame.entity;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;

import io.github.lovesky.sesame.data.ConfigV2;
import io.github.lovesky.sesame.data.ModelFields;
import io.github.lovesky.sesame.data.modelFieldExt.SelectModelField;
import io.github.lovesky.sesame.model.task.friend.FriendManageRpcCall;
import io.github.lovesky.sesame.util.FileUtil;
import io.github.lovesky.sesame.util.Log;
import io.github.lovesky.sesame.util.StringUtil;
import io.github.lovesky.sesame.util.idMap.UserIdMap;

/**
 * 单向好友管理「对比森林好友榜与支付宝通讯录好友」生成的异常好友名单。
 * 区分三种情况：未开通森林 / 被拉黑 / 单删。
 */
public class FriendRelationCheck {

    public static final String TYPE_UNOPENED = "UNOPENED";
    public static final String TYPE_BLOCKED = "BLOCKED";
    public static final String TYPE_SINGLE_DELETED = "SINGLE_DELETED";

    public String userId = "";
    public String name = "";
    public String type = TYPE_UNOPENED;
    public long time;

    public static class Result {
        public final List<FriendRelationCheck> list = new ArrayList<>();
        /** 已删除 / 已加入白名单的 userId，避免本地单删列表再次带出 */
        public final Set<String> hidden = new HashSet<>();
        public int alipayCount;
        public int forestCount;
        public long time;
        public String uid = "";
    }

    public static String typeLabel(String type) {
        if (TYPE_BLOCKED.equals(type)) {
            return "被拉黑";
        }
        if (TYPE_SINGLE_DELETED.equals(type)) {
            return "单删";
        }
        return "未开通森林";
    }

    private static File file() {
        File parent = FileUtil.getFriendWatchFile().getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }
        return new File(parent, "friendRelationCheck.json");
    }

    public static Result load() {
        Result result = new Result();
        try {
            String body = FileUtil.readFromFile(file());
            if (StringUtil.isEmpty(body)) {
                return result;
            }
            JSONObject root = new JSONObject(body);
            String savedUid = root.optString("uid", "");
            String currentUid = UserIdMap.getCurrentUid();
            if (currentUid != null && !currentUid.isEmpty()
                    && !savedUid.isEmpty() && !currentUid.equals(savedUid)) {
                return result;
            }
            result.uid = savedUid;
            result.time = root.optLong("time", 0);
            result.alipayCount = root.optInt("alipayCount", 0);
            result.forestCount = root.optInt("forestCount", 0);
            JSONArray hiddenArray = root.optJSONArray("hidden");
            if (hiddenArray != null) {
                for (int i = 0; i < hiddenArray.length(); i++) {
                    String id = hiddenArray.optString(i, "");
                    if (!id.isEmpty()) {
                        result.hidden.add(id);
                    }
                }
            }
            JSONArray array = root.optJSONArray("list");
            if (array == null) {
                return result;
            }
            // 按 userId 合并重复项，避免同一好友出现多条
            java.util.LinkedHashMap<String, FriendRelationCheck> merged = new java.util.LinkedHashMap<>();
            for (int i = 0; i < array.length(); i++) {
                JSONObject item = array.optJSONObject(i);
                if (item == null) {
                    continue;
                }
                String uid = item.optString("userId", "");
                if (uid.isEmpty() || merged.containsKey(uid)) {
                    continue;
                }
                FriendRelationCheck entry = new FriendRelationCheck();
                entry.userId = uid;
                entry.name = item.optString("name", entry.userId);
                entry.type = item.optString("type", TYPE_UNOPENED);
                entry.time = item.optLong("time", 0);
                merged.put(uid, entry);
            }
            result.list.addAll(merged.values());
        } catch (Throwable ignored) {
        }
        return result;
    }

    /** 按 userId 去重合并，保留首次出现的条目 */
    public static List<FriendRelationCheck> dedupe(List<FriendRelationCheck> list) {
        List<FriendRelationCheck> out = new ArrayList<>();
        if (list == null) {
            return out;
        }
        java.util.LinkedHashMap<String, FriendRelationCheck> merged = new java.util.LinkedHashMap<>();
        for (FriendRelationCheck entry : list) {
            if (entry == null || StringUtil.isEmpty(entry.userId)) {
                continue;
            }
            if (!merged.containsKey(entry.userId)) {
                merged.put(entry.userId, entry);
            }
        }
        out.addAll(merged.values());
        return out;
    }

    public static void save(String uid, List<FriendRelationCheck> list, int alipayCount, int forestCount) {
        Set<String> hidden = new HashSet<>();
        try {
            Result existing = load();
            if (existing.hidden != null) {
                hidden.addAll(existing.hidden);
            }
        } catch (Throwable ignored) {
        }
        saveInternal(uid, list, alipayCount, forestCount, hidden);
    }

    private static void saveInternal(String uid, List<FriendRelationCheck> list, int alipayCount,
                                     int forestCount, Set<String> hidden) {
        try {
            JSONObject root = new JSONObject();
            root.put("uid", uid == null ? "" : uid);
            root.put("time", System.currentTimeMillis());
            root.put("alipayCount", alipayCount);
            root.put("forestCount", forestCount);
            JSONArray array = new JSONArray();
            for (FriendRelationCheck entry : dedupe(list)) {
                JSONObject item = new JSONObject();
                item.put("userId", entry.userId);
                item.put("name", entry.name);
                item.put("type", entry.type);
                item.put("time", entry.time);
                array.put(item);
            }
            root.put("list", array);
            JSONArray hiddenArray = new JSONArray();
            if (hidden != null) {
                for (String id : hidden) {
                    if (!StringUtil.isEmpty(id)) {
                        hiddenArray.put(id);
                    }
                }
            }
            root.put("hidden", hiddenArray);
            FileUtil.write2File(root.toString(), file());
        } catch (Throwable ignored) {
        }
    }

    /** 加入白名单/删除后从异常名单移除，并记录隐藏避免本地单删列表再次带出 */
    public static void remove(String userId) {
        try {
            if (StringUtil.isEmpty(userId)) {
                return;
            }
            Result result = load();
            boolean changed = false;
            List<FriendRelationCheck> remain = new ArrayList<>();
            for (FriendRelationCheck entry : result.list) {
                if (userId.equals(entry.userId)) {
                    changed = true;
                    continue;
                }
                remain.add(entry);
            }
            Set<String> hidden = new HashSet<>(result.hidden);
            if (hidden.add(userId)) {
                changed = true;
            }
            if (changed) {
                saveInternal(result.uid, remain, result.alipayCount, result.forestCount, hidden);
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * 加载异常好友名单并合并本地缓存的「单向好友（对方已删你）」（friendStatus != 1），
     * 按 userId 去重，白名单/已删除好友不再出现。
     */
    public static Result loadMerged() {
        Result result = load();
        try {
            Set<String> whiteList = whiteList();
            String selfId = UserIdMap.getCurrentUid();
            LinkedHashMap<String, Boolean> exists = new LinkedHashMap<>();
            for (FriendRelationCheck entry : result.list) {
                exists.put(entry.userId, Boolean.TRUE);
            }
            for (java.util.Map.Entry<String, io.github.lovesky.sesame.entity.UserEntity> item
                    : UserIdMap.getUserMap().entrySet()) {
                String uid = item.getKey();
                io.github.lovesky.sesame.entity.UserEntity user = item.getValue();
                if (user == null || StringUtil.isEmpty(uid) || uid.equals(selfId)
                        || exists.containsKey(uid) || result.hidden.contains(uid) || whiteList.contains(uid)) {
                    continue;
                }
                Integer status = user.getFriendStatus();
                if (status == null || status != 1) {
                    FriendRelationCheck entry = new FriendRelationCheck();
                    entry.userId = uid;
                    String name = user.getShowName();
                    entry.name = StringUtil.isEmpty(name) ? uid : name;
                    entry.type = TYPE_SINGLE_DELETED;
                    entry.time = result.time;
                    result.list.add(entry);
                    exists.put(uid, Boolean.TRUE);
                }
            }
        } catch (Throwable ignored) {
        }
        return result;
    }

    private static Set<String> whiteList() {
        Set<String> set = new HashSet<>();
        try {
            ModelFields fields = ConfigV2.INSTANCE.getModelFieldsMap().get("FriendCleanupModel");
            if (fields != null) {
                Object field = fields.get("whiteList");
                if (field instanceof SelectModelField) {
                    Object value = ((SelectModelField) field).getValue();
                    if (value instanceof Set) {
                        for (Object item : (Set<?>) value) {
                            if (item != null) {
                                set.add(String.valueOf(item));
                            }
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return set;
    }

    /** 删除单删好友（handleFriendship bizType=2），成功后从异常名单隐藏 */
    public static boolean deleteFriend(String userId) {
        if (StringUtil.isEmpty(userId)) {
            return false;
        }
        try {
            io.github.lovesky.sesame.entity.UserEntity user = UserIdMap.getUserMap().get(userId);
            String account = user == null || user.getAccount() == null ? "" : user.getAccount();
            JSONObject jo = new JSONObject(FriendManageRpcCall.handleFriendship(userId, account));
            boolean success = jo.optBoolean("success", false)
                    || jo.optInt("resultCode", jo.optInt("code", 0)) == 100;
            if (success) {
                try {
                    io.github.lovesky.sesame.entity.FriendWatch.remove(userId);
                    io.github.lovesky.sesame.entity.FriendCleanupPending.remove(userId);
                } catch (Throwable ignored) {
                }
                remove(userId);
                return true;
            }
            Log.record("单向好友管理⚠️删除失败[" + (user == null ? userId : user.getShowName())
                    + "]#" + jo.optString("memo", jo.optString("resultDesc", "未知")));
        } catch (Throwable t) {
            Log.err("FriendRelationCheck", "deleteFriend err", t);
        }
        return false;
    }
}
