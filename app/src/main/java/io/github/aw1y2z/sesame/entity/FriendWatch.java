package io.github.aw1y2z.sesame.entity;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import io.github.aw1y2z.sesame.util.*;
import io.github.aw1y2z.sesame.util.idMap.UserIdMap;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * @author Constanline
 * @since 2023/08/08
 */
public class FriendWatch extends IdAndName {

    private static final String TAG = FriendWatch.class.getSimpleName();

    /** 元数据键：本周是否真正执行过收取（用于判断周统计是否可信），不参与好友列表 */
    private static final String META_LAST_COLLECT_WEEK = "__lastCollectWeek";

    private static JSONObject joFriendWatch;

    /** 当前缓存属于哪个账号；账号切换后必须重新加载，否则会串号显示 */
    private static String loadedUid = "";

    private String startTime;

    /** 首次统计时间（毫秒），用于周清理判断「已跟踪满 7 天」；0 表示旧数据未知 */
    private long startTimeMillis;

    private int allGet;

    private int weekGet;

    private int dayGet;

    private int monthGet;

    private int wateredCount;

    private int wateringCount;

    /** 好友总能量（能量榜 energySummation），-1 表示尚未获取 */
    private int totalEnergy = -1;

    /** 当前条目里的 weekGet 是否属于本周（false 时按 0 处理） */
    private boolean weekDataCurrent;

    /** 旧数据迁移标记：allGet 是否已改为“每次实时累加”口径 */
    private boolean allGetMigrated;

    public FriendWatch(String id, String name) {
        this.id = id;
        this.name = name;
    }

    @Override
    public int compareTo(IdAndName o) {
        FriendWatch another = (FriendWatch) o;
        if (this.weekGet > another.weekGet) {
            return -1;
        } else if (this.weekGet < another.weekGet) {
            return 1;
        }
        return super.compareTo(o);
    }

    private static synchronized JSONObject ensureLoaded() {
        String uid = UserIdMap.getCurrentUid();
        if (joFriendWatch == null || !StringUtil.isEmpty(uid) && !uid.equals(loadedUid)) {
            load();
        }
        return joFriendWatch;
    }

    /**
     * 标记「本周执行过能量收取」。周清理只在本周确实收过能量时启用周条件，
     * 避免整周没运行、数据为空时把所有好友误判成 0。
     */
    public static synchronized void markWeekActive() {
        try {
            JSONObject jo = ensureLoaded();
            jo.put(META_LAST_COLLECT_WEEK, TimeUtil.getWeekKey());
            FileUtil.write2File(jo.toString(), FileUtil.getFriendWatchFile());
        } catch (Throwable th) {
            Log.err(TAG, "markWeekActive err:", th);
        }
    }

    /**
     * 累计从好友处偷取的能量。
     * <p>周口径按 ISO 周隔离：跨周首次写入时先把上一周 weekGet 滚入 allGet 再清零，
     * 不再依赖「周一是否运行」——否则整周没跑、周末才跑时会把上周数据当成本周数据。
     */
    public static synchronized void friendWatch(String id, int collectedEnergy) {
        try {
            JSONObject jo = ensureLoaded();
            jo.put(META_LAST_COLLECT_WEEK, TimeUtil.getWeekKey());
            JSONObject joSingle = jo.optJSONObject(id);
            String maskName = UserIdMap.getMaskName(id);
            boolean friendMapReady = UserIdMap.isFriendListLoaded()
                    && UserIdMap.getUserMap() != null && !UserIdMap.getUserMap().isEmpty();
            if (maskName == null && friendMapReady) {
                // 通讯录已载入且确实有好友表，却查不到名字：多为种树 PK 等渠道来的陌生关系
                return;
            }
            if (joSingle == null) {
                joSingle = new JSONObject();
                // 好友表尚未同步时先用 id 占位，避免被当成“无名脏数据”清掉
                joSingle.put("name", maskName == null ? id : maskName);
                joSingle.put("allGet", 0);
                joSingle.put("weekGet", 0);
                joSingle.put("startTime", TimeUtil.getDateStr());
                joSingle.put("startTimeMillis", System.currentTimeMillis());
                joSingle.put("weekKey", TimeUtil.getWeekKey());
                joSingle.put("allGetMerged", true);
                jo.put(id, joSingle);
            }
            String thisWeek = TimeUtil.getWeekKey();
            joSingle.put("weekKey", thisWeek);
            // 周收：每次收取累加，周末/周一由 updateDay 滚入总收
            joSingle.put("weekGet", joSingle.optInt("weekGet", 0) + collectedEnergy);
            // 日收：烟尊版口径，跨天由 updateDay/这里清零
            String today = TimeUtil.getDateStr();
            String month = today.length() >= 7 ? today.substring(0, 7) : today;
            if (!today.equals(joSingle.optString("dayKey", ""))) {
                joSingle.put("dayKey", today);
                joSingle.put("dayGet", 0);
            }
            if (!month.equals(joSingle.optString("monthKey", ""))) {
                joSingle.put("monthKey", month);
                joSingle.put("monthGet", 0);
            }
            joSingle.put("dayGet", joSingle.optInt("dayGet", 0) + collectedEnergy);
            joSingle.put("monthGet", joSingle.optInt("monthGet", 0) + collectedEnergy);
            // 每次收取立即落盘：任务中途异常/切号时也不会丢统计
            FileUtil.write2File(jo.toString(), FileUtil.getFriendWatchFile());
        } catch (Throwable th) {
            Log.err(TAG, "friendWatch err:", th);
        }
    }

    /** 记录好友浇水/被水次数；watered=true 表示对方给我浇水（被水） */
    public static synchronized void waterFriendWatch(String id, boolean watered) {
        try {
            JSONObject jo = ensureLoaded();
            JSONObject joSingle = jo.optJSONObject(id);
            if (joSingle == null) {
                joSingle = new JSONObject();
                joSingle.put("name", UserIdMap.getShowName(id));
                joSingle.put("startTime", TimeUtil.getDateStr());
                joSingle.put("startTimeMillis", System.currentTimeMillis());
                joSingle.put("allGet", 0);
                joSingle.put("weekGet", 0);
                jo.put(id, joSingle);
            }
            String field = watered ? "wateredCount" : "wateringCount";
            joSingle.put(field, joSingle.optInt(field, 0) + 1);
            FileUtil.write2File(jo.toString(), FileUtil.getFriendWatchFile());
        } catch (Throwable t) {
            Log.err(TAG, "waterFriendWatch err:", t);
        }
    }

    public static synchronized void save() {        try {
            if (joFriendWatch == null) {
                return;
            }
            FileUtil.write2File(joFriendWatch.toString(), FileUtil.getFriendWatchFile());
        } catch (Exception e) {
            Log.err(TAG, "friendWatch save err:", e);
        }
    }

    /**
     * 从能量榜响应写入好友总能量（energySummation）。已有条目更新，未统计的新建条目。
     *
     * @return 写入条数
     */
    public static synchronized int updateEnergySummation(JSONObject friendsObject) {
        int count = 0;
        try {
            if (friendsObject == null) {
                return 0;
            }
            JSONObject jo = ensureLoaded();
            String[] rankingKeys = new String[]{"friendRanking", "totalDatas"};
            for (String key : rankingKeys) {
                JSONArray ranking = friendsObject.optJSONArray(key);
                if (ranking == null) {
                    continue;
                }
                for (int i = 0; i < ranking.length(); i++) {
                    JSONObject item = ranking.optJSONObject(i);
                    if (item == null || !item.has("energySummation")) {
                        continue;
                    }
                    String fid = item.optString("userId", "");
                    if (fid.isEmpty()) {
                        continue;
                    }
                    JSONObject friend = jo.optJSONObject(fid);
                    if (friend == null) {
                        friend = new JSONObject();
                        friend.put("name", UserIdMap.getMaskName(fid));
                        friend.put("startTime", TimeUtil.getDateStr());
                        friend.put("startTimeMillis", System.currentTimeMillis());
                        friend.put("allGet", 0);
                        friend.put("weekGet", 0);
                        // 注意：不要写 weekKey。只有真正发生过偷取（friendWatch）才代表"本周有数据"，
                        // 否则 energySummation 会给所有好友补出本周标记，周清理会把所有人误判为 0。
                        jo.put(fid, friend);
                    }
                    friend.put("totalEnergy", item.optInt("energySummation", -1));
                    if (!friend.has("startTimeMillis")) {
                        friend.put("startTimeMillis", System.currentTimeMillis());
                    }
                    count++;
                }
            }
            if (count > 0) {
                FileUtil.write2File(jo.toString(), FileUtil.getFriendWatchFile());
            }
        } catch (Throwable t) {
            Log.err(TAG, "updateEnergySummation err:", t);
        }
        return count;
    }

    public static synchronized void updateDay() {
        try {
            JSONObject jo = ensureLoaded();
            String currentWeek = TimeUtil.getWeekKey();
            // 文件每次收取都会重写，不能用 lastModified 判断跨周；
            // 用 JSON 内的周标记，保证一周只结算一次。
            boolean weekly = !currentWeek.equals(jo.optString("__weekKey", ""));
            String dateStr = TimeUtil.getDateStr();
            String month = dateStr.length() >= 7 ? dateStr.substring(0, 7) : dateStr;
            Iterator<String> ids = jo.keys();
            while (ids.hasNext()) {
                String id = ids.next();
                if (id.startsWith("__")) {
                    continue;
                }
                JSONObject joSingle = jo.optJSONObject(id);
                if (joSingle == null) {
                    continue;
                }
                if (!joSingle.has("startTime")) {
                    joSingle.put("startTime", dateStr);
                }
                if (!joSingle.has("startTimeMillis")) {
                    joSingle.put("startTimeMillis", System.currentTimeMillis());
                }
                // 芝麻粒-M 周口径：跨周把 weekGet 滚入 allGet 后清零
                if (weekly) {
                    joSingle.put("allGet",
                            joSingle.optInt("allGet", 0) + joSingle.optInt("weekGet", 0));
                    joSingle.put("weekGet", 0);
                    joSingle.put("allGetMerged", true);
                }
                // 烟尊版日口径：跨天清零
                if (!dateStr.equals(joSingle.optString("dayKey", ""))) {
                    joSingle.put("dayKey", dateStr);
                    joSingle.put("dayGet", 0);
                }
                if (!month.equals(joSingle.optString("monthKey", ""))) {
                    joSingle.put("monthKey", month);
                    joSingle.put("monthGet", 0);
                }
            }
            if (weekly) {
                jo.put("__weekKey", currentWeek);
            }
            FileUtil.write2File(jo.toString(), FileUtil.getFriendWatchFile());
        } catch (Throwable th) {
            Log.err(TAG, "friendWatch updateDay err:", th);
        }
    }

    /** 芝麻粒-M：跨天且是周一才做周结算；last=0 首次视为需要 */
    public static boolean needUpdateAll(long last) {
        if (last == 0L) {
            return true;
        }
        java.util.Calendar cLast = java.util.Calendar.getInstance();
        cLast.setTimeInMillis(last);
        java.util.Calendar cNow = java.util.Calendar.getInstance();
        if (cLast.get(java.util.Calendar.DAY_OF_YEAR) == cNow.get(java.util.Calendar.DAY_OF_YEAR)) {
            return false;
        }
        return cNow.get(java.util.Calendar.DAY_OF_WEEK) == java.util.Calendar.MONDAY;
    }

    /** 剔除没有名字的旧记录（PK 陌生关系），返回是否有删除 */
    private static boolean pruneNonFriends(JSONObject jo) {
        // 好友表尚未载入时不能按名字判空清理，否则会把真实好友一起删掉
        if (UserIdMap.getUserMap() == null || UserIdMap.getUserMap().isEmpty()) {
            return false;
        }
        boolean changed = false;
        List<String> remove = new ArrayList<>();
        Iterator<String> ids = jo.keys();
        while (ids.hasNext()) {
            String id = ids.next();
            JSONObject friend = jo.optJSONObject(id);
            if (friend == null || friend.optString("name").trim().isEmpty()) {
                remove.add(id);
            }
        }
        for (String id : remove) {
            jo.remove(id);
            changed = true;
        }
        return changed;
    }

    public static synchronized Boolean load() {
        try {
            String uid = UserIdMap.getCurrentUid();
            java.io.File file = FileUtil.getFriendWatchFile();
            String strFriendWatch = FileUtil.readFromFile(file);
            // 从旧的全局 friendWatch.json 首次迁移到本账号文件：只保留当前账号好友
            if (StringUtil.isEmpty(strFriendWatch) && !file.equals(FileUtil.getLegacyFriendWatchFile())
                    && FileUtil.getLegacyFriendWatchFile().exists()) {
                strFriendWatch = FileUtil.readFromFile(FileUtil.getLegacyFriendWatchFile());
            }
            if (strFriendWatch != null && !strFriendWatch.isEmpty()) {
                joFriendWatch = new JSONObject(strFriendWatch);
            } else {
                joFriendWatch = new JSONObject();
            }
            // 清掉历史脏数据（PK 好友等无名字记录）
            if (pruneNonFriends(joFriendWatch)) {
                FileUtil.write2File(joFriendWatch.toString(), file);
            }
            // 旧文件把多个账号的好友混在一起，按当前账号好友表过滤
            java.util.Map<String, UserEntity> currentFriends = UserIdMap.getUserMap();
            if (currentFriends != null && !currentFriends.isEmpty()) {
                List<String> remove = new ArrayList<>();
                java.util.Iterator<String> ids = joFriendWatch.keys();
                while (ids.hasNext()) {
                    String id = ids.next();
                    if (id.startsWith("__")) {
                        continue;
                    }
                    if (!currentFriends.containsKey(id)) {
                        remove.add(id);
                    }
                }
                for (String id : remove) {
                    joFriendWatch.remove(id);
                }
            }
            loadedUid = uid == null ? "" : uid;
            // 迁移后写回本账号文件，旧全局文件保持不动
            if (!file.equals(FileUtil.getLegacyFriendWatchFile())
                    && !file.exists() && joFriendWatch.length() > 0) {
                FileUtil.write2File(joFriendWatch.toString(), file);
            }
            return true;
        } catch (JSONException e) {
            Log.printStackTrace(e);
            joFriendWatch = new JSONObject();
        }
        return false;
    }

    /** 删除好友后同步移除统计记录 */
    public static synchronized void remove(String id) {
        try {
            JSONObject jo = ensureLoaded();
            if (jo.has(id)) {
                jo.remove(id);
                FileUtil.write2File(jo.toString(), FileUtil.getFriendWatchFile());
            }
        } catch (Throwable t) {
            Log.err(TAG, "remove friend watch err:", t);
        }
    }

    public static synchronized void unload() {
        joFriendWatch = new JSONObject();
        loadedUid = "";
    }

    /** 本周是否已有收取记录（用于判断周统计数据是否可信） */
    public static synchronized boolean hasWeekData() {
        try {
            JSONObject jo = ensureLoaded();
            return TimeUtil.getWeekKey().equals(jo.optString(META_LAST_COLLECT_WEEK, ""));
        } catch (Throwable t) {
            Log.err(TAG, "hasWeekData err:", t);
            return false;
        }
    }

    public String getStartTime() {
        return startTime;
    }

    public long getStartTimeMillis() {
        return startTimeMillis;
    }

    public int getWeekGet() {
        return weekGet;
    }

    public int getAllGet() {
        return allGet;
    }

    public int getDayGet() {
        return dayGet;
    }

    public int getMonthGet() {
        return monthGet;
    }

    public int getWateredCount() {
        return wateredCount;
    }

    public int getWateringCount() {
        return wateringCount;
    }

    public int getTotalEnergy() {
        return totalEnergy;
    }

    public boolean isWeekDataCurrent() {
        return weekDataCurrent;
    }

    public static List<FriendWatch> getList() {
        ArrayList<FriendWatch> list = new ArrayList<>();
        String strFriendWatch = FileUtil.readFromFile(FileUtil.getFriendWatchFile());
        try {
            JSONObject joFriendWatch;
            if (StringUtil.isEmpty(strFriendWatch)) {
                joFriendWatch = new JSONObject();
            } else {
                joFriendWatch = new JSONObject(strFriendWatch);
            }
            if (pruneNonFriends(joFriendWatch)) {
                FileUtil.write2File(joFriendWatch.toString(), FileUtil.getFriendWatchFile());
            }
            String thisWeek = TimeUtil.getWeekKey();
            boolean migrated = false;
            Iterator<String> ids = joFriendWatch.keys();
            while (ids.hasNext()) {
                String id = ids.next();
                if (id.startsWith("__")) {
                    continue;
                }
                JSONObject friend = joFriendWatch.optJSONObject(id);
                if (friend == null) {
                    friend = new JSONObject();
                }
                String name = friend.optString("name");
                FriendWatch friendWatch = new FriendWatch(id, name);
                friendWatch.startTime = friend.optString("startTime", "无");
                friendWatch.startTimeMillis = friend.optLong("startTimeMillis", 0);
                int storedWeekGet = friend.optInt("weekGet", 0);
                int storedAllGet = friend.optInt("allGet", 0);
                // 旧版 allGet 是“每次实时累加”，已包含本周；先迁移成 M 口径：
                // allGet 只存历史周，展示时再 + weekGet。
                if (!friend.optBoolean("allGetMerged", false)) {
                    storedAllGet = Math.max(0, storedAllGet - storedWeekGet);
                    friend.put("allGet", storedAllGet);
                    friend.put("allGetMerged", true);
                    migrated = true;
                }
                friendWatch.weekGet = storedWeekGet;
                friendWatch.allGet = storedAllGet + storedWeekGet;
                friendWatch.totalEnergy = friend.optInt("totalEnergy", -1);
                String today = TimeUtil.getDateStr();
                String month = today.length() >= 7 ? today.substring(0, 7) : today;
                friendWatch.dayGet = today.equals(friend.optString("dayKey", "")) ? friend.optInt("dayGet", 0) : 0;
                friendWatch.monthGet = month.equals(friend.optString("monthKey", "")) ? friend.optInt("monthGet", 0) : 0;
                friendWatch.wateredCount = friend.optInt("wateredCount", 0);
                friendWatch.wateringCount = friend.optInt("wateringCount", 0);
                if (StringUtil.isEmpty(friendWatch.name)) {
                    friendWatch.name = UserIdMap.getShowName(id);
                }
                list.add(friendWatch);
            }
            if (migrated) {
                FileUtil.write2File(joFriendWatch.toString(), FileUtil.getFriendWatchFile());
            }
        } catch (Throwable t) {
            // 解析失败时绝不能覆盖原文件，否则一次坏数据会把整个统计清空
            Log.err(TAG, "FriendWatch getList: ", t);
        }
        return list;
    }
}
