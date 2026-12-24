package io.github.lovesky.sesame.model.task.other;

import io.github.lovesky.sesame.data.ModelFields;
import io.github.lovesky.sesame.data.ModelGroup;
import io.github.lovesky.sesame.data.modelFieldExt.BooleanModelField;
import io.github.lovesky.sesame.data.task.ModelTask;
import io.github.lovesky.sesame.model.task.antMember.ParcelJourney;
import io.github.lovesky.sesame.util.Log;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

public class OtherTask extends ModelTask {
    private static final String TAG = "OtherTask";
    private BooleanModelField haojiaWuyou;
    private BooleanModelField parcelJourney;

    @Override
    public String getName() {
        return "其他任务";
    }

    @Override
    public ModelGroup getGroup() {
        return ModelGroup.OTHER;
    }

    @Override
    public ModelFields getFields() {
        ModelFields modelFields = new ModelFields();
        BooleanModelField booleanModelField2 = new BooleanModelField("haojiaWuyou", "好家无忧卡", false);
        this.haojiaWuyou = booleanModelField2;
        modelFields.addField(booleanModelField2);
        modelFields.addField(parcelJourney = new BooleanModelField("parcelJourney", "我的快递 | 包裹游历裹粒橙", false));
        return modelFields;
    }

    @Override
    public Boolean check() {
        return true;
    }

    @Override
    public void run() {
        try {
            if (this.haojiaWuyou.getValue().booleanValue()) {
                runHaoJia();
            }
            if (this.parcelJourney.getValue().booleanValue()) {
                ParcelJourney.runFromExtension();
            }
        } catch (Throwable th) {
            Log.i(TAG, "其他任务执行异常");
            Log.printStackTrace(TAG, th);
        }
    }


    private void runHaoJia() {
        Log.record("好家无忧卡开始执行");
        try {
            try {
                String signRaw = HaoJiaRpcCall.querySignIn();
                if (signRaw == null || signRaw.isEmpty()) {
                    Log.record("好家无忧卡：签到查询无响应");
                } else {
                    JSONObject signResp = new JSONObject(signRaw);
                    if (!ok(signResp)) {
                        Log.record("好家无忧卡：签到查询未成功" + messageOf(signResp));
                    } else {
                        JSONObject signComponent = component(signResp, "independent_component_sign_in_00966139_independent_component_sign_in_recall");
                        JSONObject signContent = signComponent == null ? null : signComponent.optJSONObject("content");
                        JSONArray signList = signContent == null ? null : signContent.optJSONArray("playSignInOrderInfoList");
                        if (signList == null || signList.length() == 0) {
                            Log.record("好家无忧卡：当前无可签到项");
                        } else {
                            JSONObject signItem = signList.optJSONObject(0);
                            JSONObject templateInfo = signItem == null ? null : signItem.optJSONObject("playSignInTemplateInfo");
                            String signCode = templateInfo == null ? "" : templateInfo.optString("code", "");
                            JSONArray records = signItem == null ? null : signItem.optJSONArray("signInRecordInfoList");
                            if (signCode.isEmpty()) {
                                Log.record("好家无忧卡：签到任务缺少 code，跳过");
                            } else if (hasSignedToday(records)) {
                                Log.record("好家无忧卡：今日已签到");
                            } else {
                                String signResultRaw = HaoJiaRpcCall.doSignIn(signCode);
                                JSONObject signResult = signResultRaw == null || signResultRaw.isEmpty() ? null : new JSONObject(signResultRaw);
                                if (ok(signResult)) {
                                    Log.record("好家无忧卡签到完成");
                                } else {
                                    Log.record("好家无忧卡签到未成功" + messageOf(signResult));
                                }
                            }
                        }
                    }
                }
            } catch (Throwable t) {
                Log.record("好家无忧卡签到查询异常: " + t.getClass().getSimpleName());
            }

            JSONObject taskResp = new JSONObject(HaoJiaRpcCall.queryTaskList());
            if (!ok(taskResp)) {
                Log.record("好家无忧卡：任务列表查询未成功" + messageOf(taskResp));
                return;
            }
            JSONObject taskComponent = component(taskResp, "independent_component_task_reward_00793835_independent_component_task_reward_query");
            JSONObject taskContent = taskComponent == null ? null : taskComponent.optJSONObject("content");
            JSONArray tasks = taskContent == null ? null : taskContent.optJSONArray("playTaskOrderInfoList");
            if (tasks == null) {
                Log.record("好家无忧卡：未返回任务列表");
                return;
            }
            int total = 0;
            int eventPush = 0;
            int risk = 0;
            int actionable = 0;
            int done = 0;
            int finished = 0;
            for (int i = 0; i < tasks.length(); i++) {
                JSONObject task = tasks.optJSONObject(i);
                if (task == null) {
                    continue;
                }
                total++;
                JSONObject displayInfo = task.optJSONObject("displayInfo");
                String name = displayInfo == null ? "" : displayInfo.optString("activityName", "");
                if (name.isEmpty()) {
                    name = task.optString("code", "未知任务");
                }
                String status = task.optString("taskStatus");
                if (!"init".equals(status)) {
                    finished++;
                    Log.i(TAG, "好家无忧卡任务非 init[" + name + "] status=" + status);
                    continue;
                }
                if ("eventPush".equals(task.optString("advanceType"))) {
                    eventPush++;
                    Log.i(TAG, "好家无忧卡跳过事件推送任务[" + name + "]");
                    continue;
                }
                if (containsRisk(name)) {
                    risk++;
                    Log.i(TAG, "好家无忧卡跳过风控任务[" + name + "]");
                    continue;
                }
                String code = task.optString("code");
                if (code.isEmpty()) {
                    risk++;
                    continue;
                }
                // 服务端对任务提交有频率限制（1 秒 1 个会触发"操作太频繁"），
                // 逐个之间留 1.5~2.5 秒随机间隔，宁可慢一点也不要被限流整轮失败
                if (actionable > 0) {
                    sleep(1500 + (long) (Math.random() * 1000));
                }
                actionable++;
                int browseTime = displayInfo == null ? 0 : displayInfo.optInt("browseTime", 0);
                if (browseTime > 0) {
                    sleep(((long) browseTime) * 1000);
                }
                JSONObject applyResp = new JSONObject(HaoJiaRpcCall.applyTask(code));
                if (ok(applyResp)) {
                    done++;
                    Log.record("好家无忧卡完成任务 " + name);
                } else {
                    Log.record("好家无忧卡任务未成功[" + name + "]" + messageOf(applyResp));
                }
            }
            Log.record("好家无忧卡：任务共" + total + "个，可自动" + actionable + "个，事件推送" + eventPush
                    + "个，风控跳过" + risk + "个，非init" + finished + "个，本轮完成" + done + "个");
        } catch (Throwable th) {
            Log.i(TAG, "好家无忧卡执行异常");
            Log.printStackTrace(TAG, th);
        }
    }

    private static String messageOf(JSONObject obj) {
        if (obj == null) {
            return "";
        }
        String msg = obj.optString("desc", "");
        if (msg.isEmpty()) {
            msg = obj.optString("msg", "");
        }
        if (msg.isEmpty()) {
            msg = obj.optString("resultMsg", "");
        }
        if (msg.isEmpty()) {
            msg = obj.optString("errorMessage", "");
        }
        return msg.isEmpty() ? "" : "[" + msg + "]";
    }

    private static JSONObject component(JSONObject jSONObject, String str) {
        JSONObject jSONObjectOptJSONObject = jSONObject == null ? null : jSONObject.optJSONObject("components");
        if (jSONObjectOptJSONObject == null) {
            return null;
        }
        return jSONObjectOptJSONObject.optJSONObject(str);
    }

    private static boolean containsRisk(String str) {
        return str.contains("流量") || str.contains("话费") || str.contains("理财") || str.contains("保险") || str.contains("购车") || str.contains("开通") || str.contains("办理") || str.contains("咨询") || str.contains("黄金");
    }

    private static boolean hasSignedToday(JSONArray jSONArray) {
        SimpleDateFormat format = new SimpleDateFormat("yyyyMMdd", Locale.ROOT);
        format.setTimeZone(java.util.TimeZone.getTimeZone("Asia/Shanghai"));
        String today = format.format(new Date());
        for (int i = 0; jSONArray != null && i < jSONArray.length(); i++) {
            JSONObject record = jSONArray.optJSONObject(i);
            if (record == null) {
                continue;
            }
            for (String key : new String[]{"date", "signDate", "signInDate", "createTime", "gmtCreate", "signTime"}) {
                Object value = record.opt(key);
                if (value == null || value == JSONObject.NULL) {
                    continue;
                }
                if (value instanceof Number) {
                    long millis = ((Number) value).longValue();
                    if (millis > 100000000000L && today.equals(format.format(new Date(millis)))) {
                        return true;
                    }
                }
                String digits = String.valueOf(value).replaceAll("[^0-9]", "");
                if (digits.startsWith(today)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean ok(JSONObject jSONObject) {
        return jSONObject != null && (jSONObject.optBoolean("success") || jSONObject.optBoolean("isSuccess") || "SUCCESS".equalsIgnoreCase(jSONObject.optString("resultCode")) || "200".equals(jSONObject.optString("resultCode")) || "处理成功".equals(jSONObject.optString("desc")));
    }

    private static void sleep(long j) {
        try {
            Thread.sleep(j);
        } catch (InterruptedException unused) {
            Thread.currentThread().interrupt();
        }
    }
}
