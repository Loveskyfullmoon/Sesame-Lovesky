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

    private String startTime;

    /** 首次统计时间（毫秒），用于周清理判断「已跟踪满 7 天」；0 表示旧数据未知 */
    private long startTimeMillis;

    private int allGet;

    private int weekGet;

    /** 好友总能量（能量榜 energySummation），-1 表示尚未获取 */
    private int totalEnergy = -1;

    /** 当前条目里的 weekGet 是否属于本周（false 时按 0 处理） */
    private boolean weekDataCurrent;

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
        if (joFriendWatch == null) {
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
            if (joSingle == null) {
                joSingle = new JSONObject();
                joSingle.put("name", UserIdMap.getMaskName(id));
                joSingle.put("allGet", 0);
                joSingle.put("weekGet", 0);
                joSingle.put("startTime", TimeUtil.getDateStr());
                joSingle.put("startTimeMillis", System.currentTimeMillis());
                joSingle.put("weekKey", TimeUtil.getWeekKey());
                jo.put(id, joSingle);
            }
            String thisWeek = TimeUtil.getWeekKey();
            String storedWeek = joSingle.optString("weekKey", "");
            if (!storedWeek.isEmpty() && !storedWeek.equals(thisWeek)) {
                // 跨周：上周累计滚入总收
                joSingle.put("allGet", joSingle.optInt("allGet", 0) + joSingle.optInt("weekGet", 0));
                joSingle.put("weekGet", 0);
            }
            if (!joSingle.has("startTimeMillis")) {
                joSingle.put("startTimeMillis", System.currentTimeMillis());
            }
            joSingle.put("weekKey", thisWeek);
            joSingle.put("weekGet", joSingle.optInt("weekGet", 0) + collectedEnergy);
        } catch (Throwable th) {
            Log.err(TAG, "friendWatch err:", th);
        }
    }

    public static synchronized void save() {
        try {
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
            java.io.File file = FileUtil.getFriendWatchFile();
            long last = file.lastModified();
            if (last > 0) {
                java.util.Calendar cLast = java.util.Calendar.getInstance();
                cLast.setTimeInMillis(last);
                java.util.Calendar cNow = java.util.Calendar.getInstance();
                if (cLast.get(java.util.Calendar.YEAR) == cNow.get(java.util.Calendar.YEAR)
                        && cLast.get(java.util.Calendar.DAY_OF_YEAR) == cNow.get(java.util.Calendar.DAY_OF_YEAR)) {
                    return;
                }
            }
            JSONObject jo = ensureLoaded();
            String dateStr = TimeUtil.getDateStr();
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
            }
            FileUtil.write2File(jo.toString(), FileUtil.getFriendWatchFile());
        } catch (Throwable th) {
            Log.err(TAG, "friendWatch updateDay err:", th);
        }
    }

    public static synchronized Boolean load() {
        try {
            String strFriendWatch = FileUtil.readFromFile(FileUtil.getFriendWatchFile());
            if (strFriendWatch != null && !strFriendWatch.isEmpty()) {
                joFriendWatch = new JSONObject(strFriendWatch);
            } else {
                joFriendWatch = new JSONObject();
            }
            return true;
        } catch (JSONException e) {
            Log.printStackTrace(e);
            joFriendWatch = new JSONObject();
        }
        return false;
    }

    public static synchronized void unload() {
        joFriendWatch = new JSONObject();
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
            String thisWeek = TimeUtil.getWeekKey();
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
                friendWatch.weekDataCurrent = thisWeek.equals(friend.optString("weekKey", ""));
                int storedWeekGet = friend.optInt("weekGet", 0);
                friendWatch.weekGet = friendWatch.weekDataCurrent ? storedWeekGet : 0;
                // 非本周的 weekGet 还没滚入 allGet（要等下一次实际偷取才滚），展示时补上，避免总收少一周
                friendWatch.allGet = friend.optInt("allGet", 0)
                        + (friendWatch.weekDataCurrent ? 0 : storedWeekGet);
                friendWatch.totalEnergy = friend.optInt("totalEnergy", -1);
                list.add(friendWatch);
            }
        } catch (Throwable t) {
            Log.err(TAG, "FriendWatch getList: ", t);
            try {
                FileUtil.write2File(new JSONObject().toString(), FileUtil.getFriendWatchFile());
            } catch (Exception e) {
                Log.printStackTrace(e);
            }
        }
        return list;
    }
}
