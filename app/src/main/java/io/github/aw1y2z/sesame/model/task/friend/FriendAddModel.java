package io.github.aw1y2z.sesame.model.task.friend;

import java.util.Calendar;

import io.github.aw1y2z.sesame.data.ModelFields;
import io.github.aw1y2z.sesame.data.ModelGroup;
import io.github.aw1y2z.sesame.data.modelFieldExt.BooleanModelField;
import io.github.aw1y2z.sesame.data.modelFieldExt.IntegerModelField;
import io.github.aw1y2z.sesame.data.task.ModelTask;
import io.github.aw1y2z.sesame.model.task.antForest.AntForestRpcCall;
import io.github.aw1y2z.sesame.util.Log;
import io.github.aw1y2z.sesame.util.idMap.UserIdMap;

/**
 * 自动加好友：从 PK 榜、1v1、AI 摸鱼里抓取陌生用户 ID，按控制阀逐个发送好友申请。
 *
 * <p>三个控制阀：
 * <ul>
 *   <li>失败一次暂停 1~5 分钟再重试；</li>
 *   <li>当日失败 1~10 次后停止加好友；</li>
 *   <li>每天从指定小时开始加。</li>
 * </ul>
 * 所有阈值都在设置页用滑杆调节。测试版不处理 1009 风控，只按控制阀暂停/停止。
 */
public class FriendAddModel extends ModelTask {

    private static final String TAG = "FriendAddModel";

    private BooleanModelField sourcePk;
    private BooleanModelField sourcePvp;
    private BooleanModelField sourceFish;
    private IntegerModelField startHour;
    private IntegerModelField failPauseMin;
    private IntegerModelField maxFailPerDay;

    @Override
    public String getName() {
        return "自动加好友";
    }

    @Override
    public ModelGroup getGroup() {
        return ModelGroup.FRIEND;
    }

    @Override
    public ModelFields getFields() {
        ModelFields modelFields = new ModelFields();
        modelFields.addField(sourcePk = new BooleanModelField("sourcePk", "来源：PK榜", true));
        modelFields.addField(sourcePvp = new BooleanModelField("sourcePvp", "来源：1v1", true));
        modelFields.addField(sourceFish = new BooleanModelField("sourceFish", "来源：AI摸鱼", true));
        modelFields.addField(startHour = new IntegerModelField(
                "startHour", "每天从几点开始加(0=不限制)", 0, 0, 23).setSlider(true));
        modelFields.addField(failPauseMin = new IntegerModelField(
                "failPauseMin", "失败后暂停(分钟)", 2, 1, 5).setSlider(true));
        modelFields.addField(maxFailPerDay = new IntegerModelField(
                "maxFailPerDay", "当日失败达到(次)停止", 5, 1, 10).setSlider(true));
        return modelFields;
    }

    @Override
    public void boot(ClassLoader classLoader) {
        super.boot(classLoader);
        // 森林模块关闭时也能独立查询 PK 榜 / 1v1
        AntForestRpcCall.init();
    }

    @Override
    public Boolean check() {
        return true;
    }

    @Override
    public void run() {
        if (!isEnable()) {
            return;
        }
        try {
            int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
            int start = startHour.getValue() == null ? 0 : startHour.getValue();
            if (start > 0 && hour < start) {
                Log.record("自动加好友⏰未到开始时间(" + start + "点)，当前" + hour + "点，本轮跳过");
                return;
            }
            String selfId = UserIdMap.getCurrentUid();
            if (selfId == null || selfId.isEmpty()) {
                Log.record("自动加好友⏭当前账号未识别，跳过");
                return;
            }
            FriendAddRunner.run(
                    sourcePk.getValue(),
                    sourcePvp.getValue(),
                    sourceFish.getValue(),
                    failPauseMin.getValue(),
                    maxFailPerDay.getValue(),
                    selfId
            );
        } catch (Throwable t) {
            Log.err(TAG, "friend add run err:", t);
        }
    }
}
