package io.github.lovesky.sesame.model.task.dayDaySave;

import io.github.lovesky.sesame.data.ModelFields;
import io.github.lovesky.sesame.data.modelFieldExt.BooleanModelField;
import io.github.lovesky.sesame.model.task.rewardSupport.IsolatedRewardTask;
import io.github.lovesky.sesame.util.Log;
import org.json.JSONObject;

public final class DayDaySave extends IsolatedRewardTask {
    private BooleanModelField checkIn;

    @Override
    public String getName() {
        return "理财稳当当签到";
    }

    @Override
    protected void addFields(ModelFields modelFields) {
        BooleanModelField booleanModelField = new BooleanModelField("checkIn", "每日签到", false);
        this.checkIn = booleanModelField;
        modelFields.addField(booleanModelField);
    }

    @Override
    protected void execute(IsolatedRewardTask.Run run) throws Exception {
        JSONObject resp = run.query("com.alipay.ficcscenepromobff.needle.daydaysave.index", "[{\"bizScenario\":\"huangjinpiao\"}]");
        JSONObject result = resp.optJSONObject("result");
        if (result == null) {
            result = resp.optJSONObject("data");
        }
        if (result == null) {
            result = resp;
        }
        Boolean signed = signState(result);
        if (signed == null) {
            if (result.optBoolean("degradePage", false)) {
                String reason = result.optString("degradeReason", result.optString("resultDesc", result.optString("resultMsg", "")));
                Log.record(getName() + "：页面已降级" + (reason.isEmpty() ? "" : "[" + reason + "]") + "，暂时无法签到");
            } else {
                Log.i(getName(), "index 响应=" + result);
                Log.record(getName() + "：缺少明确签到状态，停止本轮");
            }
            return;
        }
        if (signed.booleanValue()) {
            Log.record(getName() + "：已经签到");
            return;
        }
        if (!this.checkIn.getValue().booleanValue()) {
            Log.record(getName() + "：未签到，签到开关未开启");
            return;
        }
        if (run.onceToday("signIn", "com.alipay.ficcscenepromobff.needle.daydaysave.signIn", "[{\"bizScenario\":\"huangjinpiao\"}]", new IsolatedRewardTask.Allowed() {
            @Override
            public final boolean isAllowed() {
                return DayDaySave.this.checkIn.getValue().booleanValue();
            }
        }) != null) {
            Log.record(getName() + "：签到成功");
        }
    }

    /** 兼容 result/根层级以及 boolean/"true"/1 多种签到状态写法；无法判断返回 null。 */
    private static Boolean signState(JSONObject obj) {
        for (String key : new String[]{"hasSignIn", "signed", "todaySigned", "hasSigned"}) {
            Object value = obj.opt(key);
            if (value instanceof Boolean) {
                return (Boolean) value;
            }
            if (value instanceof String) {
                String s = ((String) value).trim();
                if ("true".equalsIgnoreCase(s) || "Y".equalsIgnoreCase(s) || "1".equals(s)) {
                    return Boolean.TRUE;
                }
                if ("false".equalsIgnoreCase(s) || "N".equalsIgnoreCase(s) || "0".equals(s)) {
                    return Boolean.FALSE;
                }
            }
            if (value instanceof Number) {
                return Boolean.valueOf(((Number) value).intValue() != 0);
            }
        }
        return null;
    }
}
