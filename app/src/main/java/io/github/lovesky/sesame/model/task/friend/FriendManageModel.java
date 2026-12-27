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
import io.github.lovesky.sesame.model.task.antForest.FriendCleanup;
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
    private static final String FIELD_BATCH_DELETE = "batchDeleteSingle";

    /** 单删好友批量开关：默认关闭；打开后执行一次删除异常名单全部账号，完成自动关闭 */
    private BooleanModelField batchDeleteSingle;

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
        // 开关只在「异常好友名单」页顶部展示（点击即执行一次并自动关闭），
        // 字段仍保留在配置里持久化，但在通用字段列表隐藏，避免两处开关互相覆盖。
        fields.addField(batchDeleteSingle = new BooleanModelField(FIELD_BATCH_DELETE,
                "单删好友 | 批量删除异常名单", false)
                .setHidden(true)
                .setDescription("默认关闭；打开后执行一次删除「查看异常好友名单」里的全部账号，"
                        + "受好友清理的每日最多删除、至少保留好友数、删除失败重试间隔/次数规则限制，执行完自动关闭"));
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
            boolean batchExecuted = false;
            try {
                if (batchDeleteSingle != null && Boolean.TRUE.equals(batchDeleteSingle.getValue())) {
                    batchExecuted = executeBatchDelete(selfId, batchDeleteSingle);
                }
            } catch (Throwable t) {
                Log.err(TAG, "batch delete err:", t);
            }
            // 本轮刚批量删过好友：先跳过新一轮对比，避免缓存尚未刷新又把已删好友扫回名单
            if (!batchExecuted && !Status.hasFlagToday("FriendManage::relationCheck")) {
                checkRelationOnce(selfId);
            }
        } catch (Throwable t) {
            Log.err(TAG, "check relation err:", t);
        }
    }

    /**
     * 供广播即时触发：按配置里的批量开关执行一次删除（不要求模型总开关开启，
     * 用户点击异常名单页开关时应立即生效），执行完自动把开关写回关闭。
     */
    public static void runBatchDeleteNow() {
        try {
            String selfId = UserIdMap.getCurrentUid();
            if (StringUtil.isEmpty(selfId)) {
                Log.record("单删好友批量删除⏭当前账号未识别，跳过");
                return;
            }
            ModelFields fields = ConfigV2.INSTANCE.getModelFieldsMap().get("FriendManageModel");
            Object field = fields == null ? null : fields.get(FIELD_BATCH_DELETE);
            if (!(field instanceof BooleanModelField)) {
                return;
            }
            BooleanModelField sw = (BooleanModelField) field;
            if (!Boolean.TRUE.equals(sw.getValue())) {
                Log.record("单删好友批量删除⏭开关未打开，跳过");
                return;
            }
            executeBatchDelete(selfId, sw);
        } catch (Throwable t) {
            Log.err(TAG, "runBatchDeleteNow err:", t);
        }
    }

    /**
     * 执行一次批量删除并落盘关闭开关。
     *
     * @return true 表示真正执行了删除（哪怕名单为空也返回 false，让后续对比照常进行）
     */
    private static boolean executeBatchDelete(String selfId, BooleanModelField sw) {
        boolean executed = false;
        try {
            List<FriendRelationCheck> targets = FriendRelationCheck.loadMerged().list;
            if (targets == null || targets.isEmpty()) {
                Log.record("单删好友批量删除⏭异常好友名单为空，无需删除");
            } else {
                int[] rules = FriendCleanupModel.getBatchDeleteRules();
                executed = FriendCleanup.runBatchDelete(targets, rules[0], rules[1], rules[2], rules[3]);
            }
        } catch (Throwable t) {
            Log.err(TAG, "executeBatchDelete err:", t);
        } finally {
            // 执行结束（成功/名单为空/异常）一律自动关闭开关并落盘，避免开关卡在打开状态
            try {
                sw.setObjectValue(false);
                ConfigV2.save(selfId, false);
                Log.record("单向好友管理：批量删除开关已自动关闭");
            } catch (Throwable t) {
                Log.err(TAG, "reset batch switch err:", t);
            }
        }
        return executed;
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
            Set<String> hidden = FriendRelationCheck.load().hidden;
            Set<String> forestIds = fetchForestFriendIds(selfId);
            int forestCount = forestIds.size();
            List<FriendRelationCheck> result = new ArrayList<>();
            int unopened = 0;
            int blocked = 0;
            int single = 0;
            for (UserEntity user : contacts) {
                String uid = user.getUserId();
                if (whiteList.contains(uid) || forestIds.contains(uid)
                        || (hidden != null && hidden.contains(uid))) {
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
            String uid = UserIdMap.getCurrentUid();
            if (!StringUtil.isEmpty(uid)) {
                intent.putExtra("userId", uid);
            }
            context.startActivity(intent);
        } catch (Throwable t) {
            Log.err(TAG, "openRelationList err:", t);
        }
    }
}
