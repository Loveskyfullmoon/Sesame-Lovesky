package io.github.lovesky.sesame.model.task.videoRewards;

import io.github.lovesky.sesame.hook.ApplicationHook;

public final class VideoRewardsRpcCall {
    private VideoRewardsRpcCall() {
    }

    public static String queryWallet() {
        return queryWalletPage(1, 10);
    }

    public static String queryWalletPage(int pageIndex, int pageSize) {
        return ApplicationHook.requestString("alipay.content.interact.task.wallet.v2",
                "[{\"pageIndex\":" + pageIndex + ",\"pageSize\":" + pageSize + ",\"walletTab\":\"available\"}]", 1, -1);
    }

    public static String reserve() {
        return ApplicationHook.requestString("alipay.content.interact.task.reserve", "[{\"sourcePage\":\"\",\"taskType\":\"reserve\"}]", 1, -1);
    }

    /**
     * 领取视频红包钱包中可领取的红包（taskType=wallet）。
     */
    public static String claimReward(String rewardParams, String taskActivityId, String taskType) {
        try {
            org.json.JSONObject body = new org.json.JSONObject();
            body.put("rewardParams", rewardParams);
            body.put("taskActivityId", taskActivityId);
            body.put("taskSource", "wallet");
            body.put("taskType", taskType);
            return ApplicationHook.requestString("alipay.content.interact.task.reward",
                    "[" + body + "]", 1, -1);
        } catch (Throwable t) {
            return null;
        }
    }
}
