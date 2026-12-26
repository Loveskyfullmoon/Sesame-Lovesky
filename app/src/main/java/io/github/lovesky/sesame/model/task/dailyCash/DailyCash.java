package io.github.lovesky.sesame.model.task.dailyCash;

import io.github.lovesky.sesame.data.ModelFields;
import io.github.lovesky.sesame.data.modelFieldExt.BooleanModelField;
import io.github.lovesky.sesame.model.task.rewardSupport.IsolatedRewardTask;
import io.github.lovesky.sesame.util.Log;
import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * 天天赚现金：签到 + 满 5 元领取。
 * <p>
 * 2026-12-22 修复：签到日历优先读 signDayInfos（数字 signDate），缺失时回退 calendarItemList
 * （yyyy-MM-dd 字符串 + signStatus），并兼容 todaySignedFlag / buttonActionEnum。签到接口命中
 * CAPTCHA_BLOCK 时当天不再重试。
 */
public final class DailyCash extends IsolatedRewardTask {
    private static final String TAG = DailyCash.class.getSimpleName();
    private static final String PREFIX = "alipay.membertangram.biz.rpc.newtaskcenter.";
    private static final String QUERY = "[{\"activityId\":\"SIGN_TASK_CENTER\",\"source\":\"sousuo\"}]";
    private BooleanModelField checkIn;
    private BooleanModelField receiveCash;

    @Override
    public String getName() {
        return "天天赚现金";
    }

    @Override
    protected void addFields(ModelFields modelFields) {
        BooleanModelField booleanModelField = new BooleanModelField("checkIn", "每日签到", false);
        this.checkIn = booleanModelField;
        modelFields.addField(booleanModelField);
        BooleanModelField booleanModelField2 = new BooleanModelField("receiveCash", "累计满10元凌晨0点自动兑换10元档(每日一次)", false);
        this.receiveCash = booleanModelField2;
        modelFields.addField(booleanModelField2);
    }

    private JSONObject args() throws Exception {
        return new JSONObject().put("activityId", "SIGN_TASK_CENTER").put("source", "sousuo");
    }

    /** 业务字段既可能在根上，也可能包在 result 里。 */
    private static JSONObject payload(JSONObject resp) {
        if (resp == null) {
            return new JSONObject();
        }
        JSONObject result = resp.optJSONObject("result");
        return result == null ? resp : result;
    }

    /** 先读 result 层级，再退回根层级。 */
    private static JSONObject child(JSONObject resp, String key) {
        JSONObject node = payload(resp).optJSONObject(key);
        return node != null ? node : resp.optJSONObject(key);
    }

    private static String text(JSONObject resp, String key) {
        String value = payload(resp).optString(key, "");
        return value.isEmpty() ? resp.optString(key, "") : value;
    }

    private static Boolean boolValue(Object raw) {
        if (raw instanceof Boolean) {
            return (Boolean) raw;
        }
        if (raw instanceof String) {
            String s = ((String) raw).trim();
            if ("true".equalsIgnoreCase(s) || "Y".equalsIgnoreCase(s) || "1".equals(s)) {
                return Boolean.TRUE;
            }
            if ("false".equalsIgnoreCase(s) || "N".equalsIgnoreCase(s) || "0".equals(s)) {
                return Boolean.FALSE;
            }
        }
        if (raw instanceof Number) {
            return Boolean.valueOf(((Number) raw).intValue() != 0);
        }
        return null;
    }

    /** 今日签到标记兼容 boolean / "Y" / 1 三种写法，读不出返回 null。 */
    private static Boolean signFlag(JSONObject day) {
        if (day == null) {
            return null;
        }
        return boolValue(day.opt("todaySignFlag"));
    }

    private static String cut(String s) {
        if (s == null) {
            return "";
        }
        return s.length() > 600 ? s.substring(0, 600) + "…" : s;
    }

    /**
     * 签到。
     * <p>
     * 真机实测：不论带不带 signSceneCode、带不带 curDay，服务端一律返回
     * {@code resultCode=CAPTCHA_BLOCK「安全校验拦截的请求」}——这条接口要人机校验，
     * 不是参数问题。所以只发一次，命中拦截就记一行结果并把重试推到明天，避免反复撞风控。
     */
    private void doSign(IsolatedRewardTask.Run run, JSONObject today) {
        int curDay = today == null ? 0 : today.optInt("curDay", 0);
        JSONObject body;
        try {
            body = args().put("signSceneCode", "SIGN_TASK_CENTER");
            if (curDay > 0) {
                body.put("curDay", curDay);
            }
        } catch (Exception e) {
            Log.i(TAG, "构造签到参数失败: " + e);
            return;
        }
        try {
            JSONObject resp = run.onceTodayRaw("signIn", PREFIX + "doSign", new JSONArray().put(body).toString(),
                    new IsolatedRewardTask.Allowed() {
                        @Override
                        public boolean isAllowed() {
                            return DailyCash.this.checkIn.getValue().booleanValue();
                        }
                    });
            if (resp == null) {
                return;
            }
            Log.i(TAG, "doSign 响应=" + cut(String.valueOf(resp)));
            if (resp.optInt("error", 0) == 0 && Boolean.TRUE.equals(resp.opt("success"))) {
                Log.record(getName() + "：签到成功");
                return;
            }
            String code = resp.optString("resultCode", "");
            String desc = resp.optString("resultDesc", resp.optString("errorMessage", ""));
            if ("CAPTCHA_BLOCK".equals(code) || desc.contains("安全校验")) {
                // 风控拦截：当天不再重试，减少无意义的校验触发
                run.postponeOneDay();
                Log.record(getName() + "：签到需人工完成（安全校验拦截）");
                return;
            }
            Log.record(getName() + "：签到未成功" + (code.isEmpty() ? "" : "[" + code + "]" + desc));
        } catch (Throwable t) {
            Log.i(TAG, "doSign 异常: " + t);
        }
    }

    @Override
    protected void execute(IsolatedRewardTask.Run run) throws Exception {
        JSONObject signStatus = run.query(PREFIX + "signStatusQuery", QUERY);
        JSONObject signInfo = child(signStatus, "signInfo");
        if (signInfo == null) {
            Log.i(TAG, "signStatusQuery=" + cut(String.valueOf(signStatus)));
            Log.record(getName() + "：缺少签到信息，停止本轮");
            return;
        }

        Calendar calendar = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai"));
        calendar.set(11, 0);
        calendar.set(12, 0);
        calendar.set(13, 0);
        calendar.set(14, 0);
        long todayStart = calendar.getTimeInMillis();
        String todayText = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(new Date(todayStart));

        JSONObject today = null;
        Boolean todaySigned = null;
        JSONArray days = signInfo.optJSONArray("signDayInfos");
        if (days != null) {
            for (int i = 0; i < days.length(); i++) {
                JSONObject day = days.optJSONObject(i);
                if (day != null && day.optLong("signDate", -1L) == todayStart) {
                    today = day;
                    todaySigned = signFlag(day);
                    break;
                }
            }
        }
        if (todaySigned == null) {
            // 回退 1：calendarItemList 的 signDate 为 yyyy-MM-dd 字符串
            JSONArray items = signInfo.optJSONArray("calendarItemList");
            if (items != null) {
                for (int i = 0; i < items.length(); i++) {
                    JSONObject item = items.optJSONObject(i);
                    if (item != null && todayText.equals(item.optString("signDate"))) {
                        String status = item.optString("signStatus");
                        if (!status.isEmpty()) {
                            todaySigned = Boolean.valueOf(!("UNSIGNED".equalsIgnoreCase(status) || "UNSIGNED_TODAY".equalsIgnoreCase(status)));
                        }
                        break;
                    }
                }
            }
        }
        if (todaySigned == null) {
            // 回退 2：signInfo 根上的今日标记 / 按钮动作
            todaySigned = boolValue(signInfo.opt("todaySignedFlag"));
            if (todaySigned == null) {
                String action = signInfo.optString("buttonActionEnum");
                if (!action.isEmpty()) {
                    todaySigned = Boolean.valueOf(!"DO_SIGN".equalsIgnoreCase(action) && !action.toUpperCase(Locale.ROOT).contains("SIGN_NOW"));
                }
            }
        }
        if (todaySigned == null) {
            Log.i(TAG, "signInfo=" + cut(String.valueOf(signInfo)));
            Log.record(getName() + "：今日签到状态不明确，停止本轮");
            return;
        }
        if (today == null) {
            today = new JSONObject().put("curDay", signInfo.optInt("curSignDay", 0));
        }

        if (todaySigned.booleanValue()) {
            Log.record(getName() + "：今日已签到");
        } else if (!this.checkIn.getValue().booleanValue()) {
            Log.record(getName() + "：今日未签到，签到开关未开启");
        } else {
            doSign(run, today);
        }

        JSONObject benefit = run.query(PREFIX + "benefitInfosQuery", QUERY);
        String total = text(benefit, "signTotalAmount");
        if (!total.matches("[0-9]{1,9}(\\.[0-9]{1,2})?")) {
            Log.i(TAG, "benefitInfosQuery=" + cut(String.valueOf(benefit)));
            Log.record(getName() + "：金额格式不明确，停止本轮");
            return;
        }
        BigDecimal amount = new BigDecimal(total);
        Log.i(TAG, "累计金额=" + amount.toPlainString());
        if (amount.compareTo(new BigDecimal("10")) < 0) {
            Log.record(getName() + "：累计" + amount.toPlainString() + "元，未满10元暂不兑换");
            return;
        }
        if (!this.receiveCash.getValue().booleanValue()) {
            Log.record(getName() + "：达到10元门槛，自动兑换开关未开启");
            return;
        }
        Calendar shanghai = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai"));
        int hour = shanghai.get(Calendar.HOUR_OF_DAY);
        if (hour != 0) {
            // 未到凌晨0点：把下一次查询对齐到次日0点，实现「凌晨0点自动兑换」
            shanghai.set(Calendar.HOUR_OF_DAY, 0);
            shanghai.set(Calendar.MINUTE, 0);
            shanghai.set(Calendar.SECOND, 0);
            shanghai.set(Calendar.MILLISECOND, 0);
            shanghai.add(Calendar.DAY_OF_MONTH, 1);
            run.scheduleNextAt(shanghai.getTimeInMillis());
            Log.record(getName() + "：累计" + amount.toPlainString() + "元已达10元，将于凌晨0点自动兑换10元档奖励");
            return;
        }
        if (run.onceToday("receiveCash", PREFIX + "receiveCash",
                new JSONArray().put(args().put("cashAmount", "10.0").put("totalAmount", amount.toPlainString())).toString(),
                new IsolatedRewardTask.Allowed() {
                    @Override
                    public final boolean isAllowed() {
                        return DailyCash.this.receiveCash.getValue().booleanValue();
                    }
                }) != null) {
            Log.record(getName() + "：已兑换固定档位10元奖励(累计" + amount.toPlainString() + "元)，请在官方页面核对到账");
        }
    }
}
