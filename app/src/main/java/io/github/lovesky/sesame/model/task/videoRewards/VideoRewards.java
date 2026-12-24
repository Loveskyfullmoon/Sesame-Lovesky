package io.github.lovesky.sesame.model.task.videoRewards;

import io.github.lovesky.sesame.data.ModelFields;
import io.github.lovesky.sesame.data.ModelGroup;
import io.github.lovesky.sesame.data.RuntimeInfo;
import io.github.lovesky.sesame.data.modelFieldExt.BooleanModelField;
import io.github.lovesky.sesame.data.modelFieldExt.IntegerModelField;
import io.github.lovesky.sesame.data.task.ModelTask;
import io.github.lovesky.sesame.hook.ApplicationHook;
import io.github.lovesky.sesame.model.base.TaskCommon;
import io.github.lovesky.sesame.util.Log;
import io.github.lovesky.sesame.util.idMap.UserIdMap;
import org.json.JSONArray;
import org.json.JSONObject;

public final class VideoRewards extends ModelTask {
    private static final String NEXT_QUERY = "VideoRewards.nextWalletQuery";
    private IntegerModelField intervalHours;
    private IntegerModelField minimumPlaybackSeconds;
    private BooleanModelField reserve;

    @Override
    public String getName() {
        return "视频红包钱包查询";
    }

    @Override
    public ModelGroup getGroup() {
        return ModelGroup.OTHER;
    }

    @Override
    public ModelFields getFields() {
        ModelFields modelFields = new ModelFields();
        IntegerModelField integerModelField = new IntegerModelField("intervalHours", "查询间隔(小时)", 6, 1, 24);
        this.intervalHours = integerModelField;
        modelFields.addField(integerModelField);
        IntegerModelField integerModelField2 = new IntegerModelField("minimumPlaybackSeconds", "最小真实播放时长(秒)", 15, 1, 3600);
        this.minimumPlaybackSeconds = integerModelField2;
        modelFields.addField(integerModelField2);
        BooleanModelField booleanModelField = new BooleanModelField("reserve", "预约可用视频任务", false);
        this.reserve = booleanModelField;
        modelFields.addField(booleanModelField);
        return modelFields;
    }

    @Override
    public Boolean check() {
        String currentUid = UserIdMap.getCurrentUid();
        return Boolean.valueOf((!isEnable().booleanValue() || currentUid == null || currentUid.isEmpty() || TaskCommon.IS_ENERGY_TIME.booleanValue() || ApplicationHook.isOffline() || System.currentTimeMillis() < RuntimeInfo.getInstance().getLong(NEXT_QUERY, 0L).longValue()) ? false : true);
    }

    @Override
    public void run() {
        if (!check().booleanValue()) {
            return;
        }
        String currentUid = UserIdMap.getCurrentUid();
        RuntimeInfo runtimeInfo = RuntimeInfo.getInstance();
        runtimeInfo.put(NEXT_QUERY, Long.valueOf(System.currentTimeMillis() + (((long) this.intervalHours.getValue().intValue()) * 3600000)));
        if (!currentUid.equals(UserIdMap.getCurrentUid()) || Thread.currentThread().isInterrupted()) {
            return;
        }
        try {
            int envelopes = 0;
            int progressing = 0;
            int other = 0;
            int claimed = 0;
            int pages = 0;
            boolean hasMore = false;
            String totalAvailable = "";
            String totalAmount = "";
            String accumulate = "";
            for (int page = 1; page <= 5; page++) {
                if (Thread.currentThread().isInterrupted() || !currentUid.equals(UserIdMap.getCurrentUid())) {
                    return;
                }
                String raw = page == 1 ? VideoRewardsRpcCall.queryWallet() : VideoRewardsRpcCall.queryWalletPage(page, 10);
                if (raw == null || raw.isEmpty()) {
                    if (page == 1) {
                        Log.record("视频红包钱包查询：无响应，本轮结束");
                        return;
                    }
                    break;
                }
                JSONObject resp = new JSONObject(raw);
                if (resp.optInt("error", 0) == 1009 || "访问被拒绝".equals(resp.optString("errorMessage"))) {
                    runtimeInfo.put(NEXT_QUERY, Long.valueOf(System.currentTimeMillis() + 86400000));
                    Log.record("视频红包钱包查询：访问被拒绝，暂停该功能24小时");
                    return;
                }
                if (!(resp.optInt("error", 0) == 0 && resp.optBoolean("success", false))) {
                    if (page == 1) {
                        Log.record("视频红包钱包查询：接口未返回成功[" + resp.optString("resultMsg", resp.optString("errorMessage", "")) + "]，本轮结束");
                        return;
                    }
                    break;
                }
                if (page == 1) {
                    totalAvailable = resp.optString("totalAvailableAmount", "");
                    totalAmount = resp.optString("totalAmount", "");
                    accumulate = resp.optString("totalAccumulateAmount", "");
                }
                JSONArray list = resp.optJSONArray("envelopeDetailList");
                if (list == null) {
                    if (page == 1) {
                        Log.record("视频红包钱包查询：响应缺少红包列表，停止解析");
                        return;
                    }
                    break;
                }
                pages++;
                boolean pageMore = false;
                for (int i = 0; i < list.length(); i++) {
                    JSONObject item = list.optJSONObject(i);
                    if (item == null) {
                        continue;
                    }
                    pageMore |= item.optBoolean("hasMore", false);
                    String type = item.optString("type");
                    JSONArray envList = item.optJSONArray("envelopeVOList");
                    if (envList == null || envList.length() == 0) {
                        continue;
                    }
                    for (int j = 0; j < envList.length(); j++) {
                        JSONObject env = envList.optJSONObject(j);
                        if (env == null) {
                            other++;
                            continue;
                        }
                        envelopes++;
                        String status = env.optString("status");
                        if ("progressing".equals(status)) {
                            progressing++;
                            continue;
                        }
                        other++;
                        if ("radicalRed".equals(type)) {
                            String rewardParams = env.optString("rewardParams", "");
                            String activityId = env.optString("activityId", "");
                            if (!rewardParams.isEmpty() && !activityId.isEmpty()) {
                                String claimRaw = VideoRewardsRpcCall.claimReward(rewardParams, activityId, env.optString("taskType"));
                                if (claimRaw != null && !claimRaw.isEmpty()) {
                                    JSONObject claim = new JSONObject(claimRaw);
                                    if (claim.optInt("error", 0) == 1009 || "访问被拒绝".equals(claim.optString("errorMessage"))) {
                                        runtimeInfo.put(NEXT_QUERY, Long.valueOf(System.currentTimeMillis() + 86400000));
                                        Log.record("视频红包：领取被拒绝，暂停该功能24小时");
                                        return;
                                    }
                                    if (claim.optInt("error", 0) == 0 && claim.optBoolean("success", false)) {
                                        claimed++;
                                        Log.record("视频红包：领取成功[" + claim.optString("amount", "?") + "元]，可用金额[" + claim.optString("availableAmount", "?") + "元]");
                                    } else {
                                        Log.record("视频红包：领取未成功[" + claim.optString("resultMsg", claim.optString("errorMessage", "")) + "]");
                                    }
                                }
                            } else {
                                Log.i("视频红包钱包", "非进行中红包缺少领取参数 type=" + type + " status=" + status + " amount=" + env.optString("amount", "") + " progress=" + env.optString("progress", ""));
                            }
                        }
                    }
                }
                hasMore |= pageMore;
                if (!pageMore) {
                    break;
                }
            }
            Log.record("视频红包钱包查询：红包=" + envelopes + "，进行中=" + progressing + "，其他/可领取=" + other + "，领取成功=" + claimed
                    + "，页数=" + pages + "，还有分页=" + hasMore
                    + (totalAvailable.isEmpty() ? "" : "，可用金额=" + totalAvailable + "元")
                    + (totalAmount.isEmpty() ? "" : "，钱包金额=" + totalAmount + "元")
                    + (accumulate.isEmpty() ? "" : "，累计=" + accumulate + "元"));
            if (this.reserve.getValue().booleanValue()) {
                String strReserve = VideoRewardsRpcCall.reserve();
                if (strReserve != null && !strReserve.isEmpty()) {
                    JSONObject reserveRes = new JSONObject(strReserve);
                    if (reserveRes.optBoolean("success", false)) {
                        runtimeInfo.put("VideoRewards.reserveAttempt", Long.valueOf(System.currentTimeMillis()));
                        Log.record("视频红包：预约接口返回成功");
                    } else {
                        Log.record("视频红包：预约接口未明确成功[" + reserveRes.optString("resultMsg", reserveRes.optString("errorMessage", "")) + "]，本轮不重试");
                    }
                } else {
                    Log.record("视频红包：预约接口无响应，本轮不重试");
                }
            }
        } catch (Exception e) {
            Log.record("视频红包钱包查询异常：" + e.getClass().getSimpleName());
        }
    }
}
