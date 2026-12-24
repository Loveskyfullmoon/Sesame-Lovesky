package io.github.lovesky.sesame.model.task.friend;

import io.github.lovesky.sesame.data.ConfigV2;
import io.github.lovesky.sesame.data.ModelFields;
import io.github.lovesky.sesame.data.ModelGroup;
import io.github.lovesky.sesame.data.modelFieldExt.BooleanModelField;
import io.github.lovesky.sesame.data.modelFieldExt.SelectModelField;
import io.github.lovesky.sesame.data.task.ModelTask;
import io.github.lovesky.sesame.entity.AlipayUser;
import io.github.lovesky.sesame.entity.UserEntity;
import io.github.lovesky.sesame.util.Log;
import io.github.lovesky.sesame.util.Status;
import io.github.lovesky.sesame.util.StringUtil;
import io.github.lovesky.sesame.util.TimeUtil;
import io.github.lovesky.sesame.util.idMap.UserIdMap;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * 单向好友管理（参考 Xu 的 FriendManage）。
 *
 * <p>本地社交缓存里的 {@code friendStatus == 1} 表示双向好友，其它值表示对方已把你删除。
 * 删除走 {@code alipay.mobile.relation.handleFriendship}（bizType=2）。
 */
public class FriendManageModel extends ModelTask {

    private static final String TAG = "FriendManageModel";

    private SelectModelField singleDeletedList;
    private BooleanModelField deleteSingle;

    @Override
    public String getName() {
        return "单向好友管理";
    }

    @Override
    public ModelGroup getGroup() {
        return ModelGroup.FRIEND;
    }

    @Override
    public ModelFields getFields() {
        ModelFields fields = new ModelFields();
        fields.addField(singleDeletedList = new SelectModelField(
                "singleDeletedList", "单向好友（对方已删你）", new LinkedHashSet<>(),
                () -> AlipayUser.getList(ue ->
                        ue.getFriendStatus() == null || ue.getFriendStatus() != 1)));
        fields.addField(deleteSingle = new BooleanModelField(
                "deleteSingle", "删除选中的单向好友", false));
        return fields;
    }

    @Override
    public Boolean check() {
        return true;
    }

    @Override
    public void run() {
        if (!Boolean.TRUE.equals(deleteSingle.getValue())) {
            return;
        }
        String todayFlag = "FriendManage::dailyDone";
        if (Status.hasFlagToday(todayFlag)) {
            return;
        }

        String selfId = UserIdMap.getCurrentUid();
        if (StringUtil.isEmpty(selfId)) {
            Log.record("单向好友管理⏭当前账号未识别，跳过");
            return;
        }
        UserIdMap.initUser(selfId);

        List<String> ids = new ArrayList<>(singleDeletedList.getValue());
        if (ids.isEmpty()) {
            Log.record("单向好友管理⏭未选择好友，跳过（先去列表勾选）");
            deleteSingle.setValue(false);
            ConfigV2.save(selfId, false);
            Log.record("单向好友管理：删除开关已自动关闭");
            return;
        }

        Log.record("单向好友管理👋开始删除：" + ids.size() + "人");
        Status.flagToday(todayFlag);
        int ok = 0;
        int fail = 0;
        java.util.Set<String> removedIds = new java.util.HashSet<>();
        for (String userId : ids) {
            UserEntity user = UserIdMap.getUserMap().get(userId);
            String name = user == null ? userId : user.getShowName();
            String account = user == null ? "" : user.getAccount();
            try {
                JSONObject jo = new JSONObject(FriendManageRpcCall.handleFriendship(userId, account));
                boolean success = jo.optBoolean("success", false)
                        || jo.optInt("resultCode", jo.optInt("code", 0)) == 100;
                if (success) {
                    ok++;
                    removedIds.add(userId);
                    Log.forest("单向好友管理🗑已删除[" + name + "]");
                    try {
                        io.github.lovesky.sesame.entity.FriendWatch.remove(userId);
                        io.github.lovesky.sesame.entity.FriendCleanupPending.remove(userId);
                    } catch (Throwable ignored) {
                    }
                } else {
                    fail++;
                    Log.record("单向好友管理⚠️删除失败[" + name + "]#" + jo.optString("memo",
                            jo.optString("resultDesc", "未知")));
                }
            } catch (Throwable t) {
                fail++;
                Log.err(TAG, "delete single friend err: " + name, t);
            }
            TimeUtil.sleep(600L + (long) (Math.random() * 700));
        }
        Log.record("单向好友管理🧹结束：成功" + ok + "，失败" + fail);
        // 成功删除的从已选列表移除，页面不再显示
        if (!removedIds.isEmpty()) {
            singleDeletedList.getValue().removeAll(removedIds);
        }
        // 执行完自动关闭删除开关，下次主动打开才执行（避免每轮自动删）
        deleteSingle.setValue(false);
        ConfigV2.save(selfId, false);
        Log.record("单向好友管理：删除开关已自动关闭");
    }
}
