package io.github.lovesky.sesame.model.task.friend;

import android.content.Context;
import android.content.Intent;

import io.github.lovesky.sesame.SesameApplication;
import io.github.lovesky.sesame.data.ConfigV2;
import io.github.lovesky.sesame.data.ModelFields;
import io.github.lovesky.sesame.data.ModelGroup;
import io.github.lovesky.sesame.data.modelFieldExt.BooleanModelField;
import io.github.lovesky.sesame.data.modelFieldExt.EmptyModelField;
import io.github.lovesky.sesame.data.modelFieldExt.SelectModelField;
import io.github.lovesky.sesame.data.task.ModelTask;
import io.github.lovesky.sesame.entity.AlipayUser;
import io.github.lovesky.sesame.entity.FriendRelationCheck;
import io.github.lovesky.sesame.entity.UserEntity;
import io.github.lovesky.sesame.model.task.antForest.AntForestRpcCall;
import io.github.lovesky.sesame.rpc.intervallimit.FixedOrRangeIntervalLimit;
import io.github.lovesky.sesame.rpc.intervallimit.RpcIntervalLimit;
import io.github.lovesky.sesame.util.Log;
import io.github.lovesky.sesame.util.Status;
import io.github.lovesky.sesame.util.StringUtil;
import io.github.lovesky.sesame.util.TimeUtil;
import io.github.lovesky.sesame.util.idMap.UserIdMap;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 单向好友管理（参考 Xu 的 FriendManage）。
 *
 * <p>本地社交缓存里的 {@code friendStatus == 1} 表示双向好友，其它值表示对方已把你删除。
 * 删除走 {@code alipay.mobile.relation.handleFriendship}（bizType=2）。
 *
 * <p>新规则：对比「森林好友榜」与「支付宝通讯录好友」名单，找出在通讯录但不在森林好友榜的
 * 不对等好友，并逐条确认是未开通森林、被拉黑还是单删（{@link FriendRelationCheck}）。
 */
public class FriendManageModel extends ModelTask {

    private static final String TAG = "FriendManageModel";

    @Override
    public String getName() {
        return "单向好友管理";
    }

    @Override
    public ModelGroup getGroup() {
        return ModelGroup.FRIEND;
    }

    @Override
    public void boot(ClassLoader classLoader) {
        super.boot(classLoader);
        // 森林模块关闭时也要能查询好友主页与好友榜
        AntForestRpcCall.init();
        try {
            RpcIntervalLimit.addIntervalLimit("alipay.antforest.forest.h5.queryFriendHomePage",
                    new FixedOrRangeIntervalLimit("500-1000", 10, 10000));
        } catch (IllegalArgumentException ignored) {
        }
    }

    @Override
    public ModelFields getFields() {
        ModelFields fields = new ModelFields();
        fields.addField(new EmptyModelField("viewRelationList", "查看异常好友名单", this::openRelationList));
        return fields;
    }

    @Override
    public Boolean check() {
        return true;
    }

    @Override
    public void run() {
        try {
            String selfId = UserIdMap.getCurrentUid();
            if (StringUtil.isEmpty(selfId)) {
                return;
            }
            if (!Status.hasFlagToday("FriendManage::relationCheck")) {
                checkRelationOnce(selfId);
            }
        } catch (Throwable t) {
            Log.err(TAG, "check relation err:", t);
        }
    }

    /**
     * 对比森林好友榜与支付宝通讯录好友名单，找出不对等好友并区分：
     * 未开通森林 / 被拉黑 / 单删（本地 friendStatus!=1 或好友主页返回非好友）。
     */
    private void checkRelationOnce(String selfId) {
        try {
            java.util.LinkedHashMap<String, UserEntity> contactMap = new java.util.LinkedHashMap<>();
            for (UserEntity user : UserIdMap.getUserEntityCollection()) {
                if (user == null || StringUtil.isEmpty(user.getUserId())
                        || selfId.equals(user.getUserId())) {
                    continue;
                }
                // 通讯录缓存可能包含重复好友，按 userId 合并
                if (!contactMap.containsKey(user.getUserId())) {
                    contactMap.put(user.getUserId(), user);
                }
            }
            List<UserEntity> contacts = new ArrayList<>(contactMap.values());
            if (contacts.isEmpty()) {
                Log.record("单向好友管理⏭通讯录好友为空，暂不检查");
                return;
            }
            Set<String> whiteList = friendCleanupWhiteList();
            Set<String> forestIds = fetchForestFriendIds(selfId);
            int forestCount = forestIds.size();
            List<FriendRelationCheck> result = new ArrayList<>();
            int unopened = 0;
            int blocked = 0;
            int single = 0;
            for (UserEntity user : contacts) {
                String uid = user.getUserId();
                if (whiteList.contains(uid) || forestIds.contains(uid)) {
                    continue;
                }
                String name = user.getShowName();
                if (StringUtil.isEmpty(name)) {
                    name = UserIdMap.getShowName(uid);
                }
                String type;
                if (user.getFriendStatus() != null && user.getFriendStatus() != 1) {
                    // 本地社交缓存已标记非双向好友：单删
                    type = FriendRelationCheck.TYPE_SINGLE_DELETED;
                } else {
                    type = classifyByFriendHomePage(uid);
                    if (type == null) {
                        // 好友主页正常可访问（确实开了森林），只是榜单未包含，不算异常
                        continue;
                    }
                }
                FriendRelationCheck entry = new FriendRelationCheck();
                entry.userId = uid;
                entry.name = name;
                entry.type = type;
                entry.time = System.currentTimeMillis();
                result.add(entry);
                if (FriendRelationCheck.TYPE_UNOPENED.equals(type)) {
                    unopened++;
                } else if (FriendRelationCheck.TYPE_BLOCKED.equals(type)) {
                    blocked++;
                } else {
                    single++;
                }
            }
            result = FriendRelationCheck.dedupe(result);
            FriendRelationCheck.save(selfId, result, contacts.size(), forestCount);
            Status.flagToday("FriendManage::relationCheck");
            Log.record("单向好友管理🔍对比完成：通讯录好友" + contacts.size() + "位，森林好友"
                    + forestCount + "位，异常" + result.size() + "位（未开通森林" + unopened
                    + " / 被拉黑" + blocked + " / 单删" + single + "）");
        } catch (Throwable t) {
            Log.err(TAG, "checkRelationOnce err:", t);
        }
    }

    /** 好友清理白名单（加入白名单的异常好友不再提示） */
    private static Set<String> friendCleanupWhiteList() {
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

    /** 拉取森林好友榜全部好友 ID（总量榜 + 好友榜 + 自己，首页>=50 时翻页） */
    private static Set<String> fetchForestFriendIds(String selfId) {
        Set<String> ids = new HashSet<>();
        try {
            String resp = FriendManageRpcCall.queryEnergyRankingPage(0, 0);
            JSONObject first = new JSONObject(resp == null ? "" : resp);
            collectRankingIds(first, selfId, ids);
            int firstPage = ids.size();
            int page = 0;
            while (firstPage >= 50 && page < 12) {
                page++;
                String nextResp = FriendManageRpcCall.queryEnergyRankingPage(ids.size(),
                        Math.max(firstPage, 50));
                if (StringUtil.isEmpty(nextResp)) {
                    break;
                }
                JSONObject next;
                try {
                    next = new JSONObject(nextResp);
                } catch (Throwable t) {
                    break;
                }
                if (!"SUCCESS".equalsIgnoreCase(next.optString("resultCode", ""))) {
                    break;
                }
                int before = ids.size();
                collectRankingIds(next, selfId, ids);
                if (ids.size() == before) {
                    break;
                }
                TimeUtil.sleep(400);
            }
        } catch (Throwable t) {
            Log.i(TAG, "fetchForestFriendIds err: " + t);
        }
        return ids;
    }

    private static void collectRankingIds(JSONObject jo, String selfId, Set<String> out) {
        if (jo == null) {
            return;
        }
        for (String key : new String[]{"friendRanking", "totalDatas"}) {
            JSONArray array = jo.optJSONArray(key);
            if (array == null) {
                continue;
            }
            for (int i = 0; i < array.length(); i++) {
                JSONObject item = array.optJSONObject(i);
                if (item == null) {
                    continue;
                }
                String uid = item.optString("userId", "");
                if (!uid.isEmpty() && !uid.equals(selfId)) {
                    out.add(uid);
                }
            }
        }
        JSONObject myself = jo.optJSONObject("myself");
        if (myself != null) {
            String uid = myself.optString("userId", "");
            if (!uid.isEmpty() && !uid.equals(selfId)) {
                out.add(uid);
            }
        }
    }

    /**
     * 用好友森林主页判断「未开通森林 / 被拉黑 / 单删」，返回 null 表示好友主页正常可访问。
     */
    private static String classifyByFriendHomePage(String userId) {
        try {
            TimeUtil.sleep(350L + (long) (Math.random() * 350));
            JSONObject jo = new JSONObject(AntForestRpcCall.queryFriendHomePage(userId));
            String code = jo.optString("resultCode", "");
            String desc = jo.optString("resultDesc", "");
            if ("SUCCESS".equalsIgnoreCase(code)) {
                return null;
            }
            String text = (desc + " " + jo.optString("memo", "")).toLowerCase();
            if (text.contains("拉黑") || text.contains("黑名单") || text.contains("屏蔽")
                    || text.contains("暂时无法使用") || text.contains("限制") || text.contains("block")) {
                return FriendRelationCheck.TYPE_BLOCKED;
            }
            if (text.contains("非好友") || text.contains("不是好友") || text.contains("好友关系")
                    || text.contains("已删除") || text.contains("not friend")) {
                return FriendRelationCheck.TYPE_SINGLE_DELETED;
            }
            if (text.contains("未开通") || text.contains("还没有开通") || text.contains("开通")) {
                return FriendRelationCheck.TYPE_UNOPENED;
            }
            // 其余失败按未开通森林归类（多数是对方未开启森林入口）
            return FriendRelationCheck.TYPE_UNOPENED;
        } catch (Throwable t) {
            return null;
        }
    }

    private void openRelationList() {
        try {
            Context context = SesameApplication.getContext();
            if (context == null) {
                return;
            }
            Intent intent = new Intent();
            intent.setClassName(context.getPackageName(),
                    "io.github.lovesky.sesame.ui.miuix.MiuixFriendManageActivity");
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
        } catch (Throwable t) {
            Log.err(TAG, "openRelationList err:", t);
        }
    }
}
