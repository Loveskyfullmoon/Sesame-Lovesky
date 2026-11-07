package io.github.aw1y2z.sesame.model.task.friend;

import io.github.aw1y2z.sesame.data.ModelFields;
import io.github.aw1y2z.sesame.data.ModelGroup;
import io.github.aw1y2z.sesame.data.modelFieldExt.BooleanModelField;
import io.github.aw1y2z.sesame.data.modelFieldExt.SelectModelField;
import io.github.aw1y2z.sesame.data.task.ModelTask;
import io.github.aw1y2z.sesame.entity.AlipayUser;
import io.github.aw1y2z.sesame.entity.UserEntity;
import io.github.aw1y2z.sesame.util.Log;
import io.github.aw1y2z.sesame.util.Status;
import io.github.aw1y2z.sesame.util.StringUtil;
import io.github.aw1y2z.sesame.util.TimeUtil;
import io.github.aw1y2z.sesame.util.idMap.UserIdMap;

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
        Status.flagToday(todayFlag);

        String selfId = UserIdMap.getCurrentUid();
        if (StringUtil.isEmpty(selfId)) {
            Log.record("单向好友管理⏭当前账号未识别，跳过");
            return;
        }
        UserIdMap.initUser(selfId);

        List<String> ids = new ArrayList<>(singleDeletedList.getValue());
        if (ids.isEmpty()) {
            // 没手动选就默认处理本地识别出的全部单向好友
            for (UserEntity user : UserIdMap.getUserEntityCollection()) {
                if (user != null && (user.getFriendStatus() == null || user.getFriendStatus() != 1)) {
                    ids.add(user.getUserId());
                }
            }
        }
        if (ids.isEmpty()) {
            Log.record("单向好友管理✅没有单向好友");
            return;
        }

        Log.record("单向好友管理👋开始删除：" + ids.size() + "人");
        int ok = 0;
        int fail = 0;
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
                    Log.forest("单向好友管理🗑已删除[" + name + "]");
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
    }
}
