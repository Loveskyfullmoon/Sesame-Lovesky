package io.github.lovesky.sesame.model.task.other;

import io.github.lovesky.sesame.hook.ApplicationHook;
import org.json.JSONException;
import org.json.JSONObject;

public final class HaoJiaRpcCall {

    /** 好家缴费金活动页（好家无忧卡）当前使用的组件程序 ID */
    private static final String OPERATION_PARAM_ID = "independent_component_program2026062903615094";
    private static final String SIGN_COMPONENT_PREFIX = "independent_component_sign_in_03386004";
    private static final String TASK_COMPONENT_PREFIX = "independent_component_task_reward_v2_03385041";

    private HaoJiaRpcCall() {
    }

    public static String querySignIn() throws JSONException {
        return request(SIGN_COMPONENT_PREFIX + "_independent_component_sign_in_recall", null);
    }

    public static String doSignIn(String code) throws JSONException {
        JSONObject body = new JSONObject();
        body.put("code", code);
        return request(SIGN_COMPONENT_PREFIX + "_independent_component_sign_in", body);
    }

    public static String queryTaskList() throws JSONException {
        return request(TASK_COMPONENT_PREFIX + "_independent_component_task_reward_query", null);
    }

    public static String applyTask(String code) throws JSONException {
        JSONObject body = new JSONObject();
        body.put("code", code);
        return request(TASK_COMPONENT_PREFIX + "_independent_component_task_reward_apply", body);
    }

    public static String processTask(String code, String recordNo) throws JSONException {
        JSONObject body = new JSONObject();
        body.put("code", code);
        body.put("recordNo", recordNo);
        return request(TASK_COMPONENT_PREFIX + "_independent_component_task_reward_process", body);
    }

    private static String request(String component, JSONObject componentBody) throws JSONException {
        JSONObject components = new JSONObject();
        components.put(component, componentBody == null ? new JSONObject() : componentBody);
        JSONObject request = new JSONObject();
        request.put("components", components);
        request.put("operationParamIdentify", OPERATION_PARAM_ID);
        request.put("source", "jiaofei");
        return ApplicationHook.requestString("alipay.imasp.program.programInvoke", "[" + request + "]");
    }
}
