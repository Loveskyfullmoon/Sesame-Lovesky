package io.github.lovesky.sesame.model.task.friend;

import io.github.lovesky.sesame.hook.ApplicationHook;

/** 社交关系 RPC：删除好友（bizType=2）。 */
public final class FriendManageRpcCall {

    private FriendManageRpcCall() {
    }

    public static String handleFriendship(String targetUserId, String alipayAccount) {
        String args = "[{\"alipayAccount\":\"" + alipayAccount
                + "\",\"bizType\":\"2\",\"targetUserId\":\"" + targetUserId + "\"}]";
        return ApplicationHook.requestString("alipay.mobile.relation.handleFriendship", args);
    }

    /** 森林好友榜（含好友榜/总量榜/自己），可用 startIndex/pageSize 翻页取全量好友 */
    public static String queryEnergyRankingPage(int startIndex, int pageSize) {
        String page = startIndex <= 0 && pageSize <= 0 ? ""
                : ",\"pageSize\":" + pageSize + ",\"startIndex\":" + startIndex;
        String args = "[{\"periodType\":\"total\",\"rankType\":\"energyRank\","
                + "\"source\":\"chInfo_ch_appcenter__chsub_9patch\",\"version\":\"20241201\""
                + page + "}]";
        return ApplicationHook.requestString("alipay.antmember.forest.h5.queryEnergyRanking", args,
                "{\"pathList\":[\"friendRanking\",\"myself\",\"totalDatas\"]}");
    }
}
