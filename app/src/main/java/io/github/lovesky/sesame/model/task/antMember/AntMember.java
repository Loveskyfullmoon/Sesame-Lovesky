package io.github.lovesky.sesame.model.task.antMember;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import io.github.lovesky.sesame.data.ConfigV2;
import io.github.lovesky.sesame.data.ModelFields;

import io.github.lovesky.sesame.data.ModelGroup;
import io.github.lovesky.sesame.data.modelFieldExt.BooleanModelField;
import io.github.lovesky.sesame.data.modelFieldExt.SelectModelField;
import io.github.lovesky.sesame.data.modelFieldExt.StringModelField;
import io.github.lovesky.sesame.data.task.ModelTask;
import io.github.lovesky.sesame.entity.AlipayAntMemberTaskList;
import io.github.lovesky.sesame.entity.AlipayGoldTicketTaskList;
import io.github.lovesky.sesame.entity.AlipayWelfareFundTaskList;
import io.github.lovesky.sesame.entity.AlipayMemberCreditSesameTaskList;
import io.github.lovesky.sesame.entity.MemberBenefit;
import io.github.lovesky.sesame.entity.PromiseSimpleTemplate;
import io.github.lovesky.sesame.hook.ApplicationHook;
import io.github.lovesky.sesame.model.base.TaskCommon;
import io.github.lovesky.sesame.model.base.GameTaskCompleter;
import io.github.lovesky.sesame.data.task.TaskAttemptPolicy;
import io.github.lovesky.sesame.data.task.TaskAward;
import io.github.lovesky.sesame.data.task.TaskAttemptPolicy.Outcome;
import io.github.lovesky.sesame.model.base.TaskAlternative;
import io.github.lovesky.sesame.model.extensions.ExtensionsHandle;
import io.github.lovesky.sesame.model.task.antGame.GameTask;
import io.github.lovesky.sesame.model.task.antGame.LinkTaskAlternative;
import io.github.lovesky.sesame.model.task.antOrchard.AntOrchard;
import io.github.lovesky.sesame.model.task.antOrchard.AntOrchardRpcCall;
import io.github.lovesky.sesame.util.*;
import io.github.lovesky.sesame.util.idMap.AntMemberAdTaskListMap;
import io.github.lovesky.sesame.util.idMap.AntMemberTaskListMap;
import io.github.lovesky.sesame.util.idMap.GoldTicketTaskListMap;
import io.github.lovesky.sesame.util.idMap.MemberBenefitIdMap;
import io.github.lovesky.sesame.util.idMap.MemberCreditSesameTaskListMap;
import io.github.lovesky.sesame.util.idMap.PromiseSimpleTemplateIdMap;
import io.github.lovesky.sesame.util.idMap.UserIdMap;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public class AntMember extends BaseAntMember {

    private static final String TAG = AntMember.class.getSimpleName();

    /** 当前正在运行的会员模块实例：供 GameCenter 等静态移植代码复用同一份配置字段。 */
    private static volatile AntMember ACTIVE;

    /** 供 GameCenter 调用的平台任务入口（复用当前运行实例，避免新建实例后配置字段为空）。 */
    public static void queryAndProcessTaskListFromActive() {
        AntMember active = ACTIVE;
        if (active != null) {
            active.queryAndProcessTaskList();
        }
    }

    /**
     * `doFarmTask` 已发出、但响应不足以判定成败的游戏中心任务：{@code taskId -> 任务标题}。
     * <p>由 {@link #verifyPendingTasks()} 在列表处理完后按任务列表状态核对。
     */
    private final Map<String, String> pendingVerifyTasks = new LinkedHashMap<>();

    /** 同轮核对配置（见 TaskAlternative.verify） */
    private static final TaskAlternative.VerifyConfig VERIFY_CFG = new TaskAlternative.VerifyConfig(
            "AntMember", "AntMemberTaskList", "会员任务（新版）", "游戏中心", true, msg -> Log.other(msg));

    /** 游戏中心宝箱每日上限（首页 {@code taskModule.dailyTaskCertCntUpperLimit} 的兜底值）。 */
    private static final int GAME_CENTER_CERT_LIMIT = 30;

    @Override
    public String getName() {
        return "会员";
    }
    
    @Override
    public ModelGroup getGroup() {
        return ModelGroup.MEMBER;
    }

    private BooleanModelField AntMemberTask;
    private BooleanModelField AutoAntMemberTaskList;
    private SelectModelField AntMemberTaskList;

    // 会员广告任务：独立开关 + 独立黑名单，与会员任务互不干扰（运行共用取数、各自过滤）
    private BooleanModelField enableAdTask;
    private BooleanModelField AutoAntMemberAdTaskList;
    private SelectModelField AntMemberAdTaskList;

    private BooleanModelField memberSign;
    private BooleanModelField memberPointExchangeBenefit;
    private SelectModelField memberPointExchangeBenefitList;
    private BooleanModelField memberPointExchangeSecKill;
    private StringModelField memberPointExchangeSecKillTimes;
    private StringModelField memberPointExchangeCustom;
    
    private BooleanModelField collectSesame;
    private BooleanModelField AutoMemberCreditSesameTaskList;
    private SelectModelField MemberCreditSesameTaskList;
    private BooleanModelField SesameGrowthBehavior;
    private BooleanModelField promise;
    private SelectModelField promiseList;
    private BooleanModelField enableGameCenter;
    private BooleanModelField enableGoldTicketTask;
    private BooleanModelField enableGoldTicketSign;
    private BooleanModelField enableGoldTicketConsume;
    private BooleanModelField enableGoldTicketBrowse;
    private BooleanModelField AutoGoldTicketTaskList;
    private SelectModelField GoldTicketTaskList;
    private BooleanModelField KuaiDiFuLiJia;
    private BooleanModelField welfareFund;
    private BooleanModelField welfareFundSign;
    private BooleanModelField welfareFundTask;
    private BooleanModelField AutoWelfareFundTaskList;
    private SelectModelField WelfareFundTaskList;
    private BooleanModelField merchantSignIn;
    private BooleanModelField merchantKMDK;
    private BooleanModelField alchemyTask;
    private BooleanModelField insBeanSignIn;
    private BooleanModelField insBeanExchangeBubbleBoost;
    private BooleanModelField insBeanExchangeGoldenTicket;
    private BooleanModelField insGainSumInsured;

    /** 额外兑换名单（整点秒杀到点自动抢的目标） */
    public StringModelField getMemberPointExchangeCustom() {
        return memberPointExchangeCustom;
    }

    /** 整点秒杀开关 */
    public BooleanModelField getMemberPointExchangeSecKill() {
        return memberPointExchangeSecKill;
    }

    /** 秒杀时间点（逗号分隔 HH:mm） */
    public StringModelField getMemberPointExchangeSecKillTimes() {
        return memberPointExchangeSecKillTimes;
    }

    @Override
    public ModelFields getFields() {
        ModelFields modelFields = new ModelFields();
        modelFields.addField(AntMemberTask = new BooleanModelField("AntMemberTask", "会员任务（新版）", false));
        modelFields.addField(AutoAntMemberTaskList = new BooleanModelField("AutoAntMemberTaskList", "会员任务（新版） | 自动黑名单", true).setDependsOn("AntMemberTask"));
        modelFields.addField(AntMemberTaskList = new SelectModelField("AntMemberTaskList", "会员任务（新版） | 黑名单列表", new LinkedHashSet<>(), AlipayAntMemberTaskList::getList).setDependsOn("AutoAntMemberTaskList"));
        modelFields.addField(enableAdTask = new BooleanModelField("AntMemberAdTask", "会员任务（旧版）", false));
        modelFields.addField(AutoAntMemberAdTaskList = new BooleanModelField("AutoAntMemberAdTaskList", "会员任务（旧版） | 自动黑名单", true).setDependsOn("AntMemberAdTask"));
        modelFields.addField(AntMemberAdTaskList = new SelectModelField("AntMemberAdTaskList", "会员任务（旧版） | 黑名单列表", new LinkedHashSet<>(), AlipayAntMemberTaskList::getList).setDependsOn("AutoAntMemberAdTaskList"));
        modelFields.addField(memberSign = new BooleanModelField("memberSign", "会员签到", false));
        modelFields.addField(memberPointExchangeBenefit = new BooleanModelField("memberPointExchangeBenefit", "会员积分 | 兑换权益", false));
        modelFields.addField(memberPointExchangeBenefitList = new SelectModelField("memberPointExchangeBenefitList", "会员积分 | 权益列表", new LinkedHashSet<>(), MemberBenefit::getList).setDependsOn("memberPointExchangeBenefit"));
        modelFields.addField(memberPointExchangeSecKill = new BooleanModelField("memberPointExchangeSecKill", "会员积分 | 整点秒杀", false));
        modelFields.addField(memberPointExchangeSecKillTimes = new StringModelField("memberPointExchangeSecKillTimes", "会员积分 | 秒杀时间点", "10:00,20:00").setDependsOn("memberPointExchangeSecKill"));
        modelFields.addField(memberPointExchangeCustom = new StringModelField("memberPointExchangeCustom", "会员积分 | 额外兑换(名称)", ""));
        modelFields.addField(collectSesame = new BooleanModelField("collectSesame", "芝麻粒 | 领取", false));
        modelFields.addField(AutoMemberCreditSesameTaskList = new BooleanModelField("AutoMemberCreditSesameTaskList", "芝麻粒任务 | 自动黑名单", true).setDependsOn("collectSesame"));
        modelFields.addField(MemberCreditSesameTaskList = new SelectModelField("MemberCreditSesameTaskList", "芝麻粒任务 | 黑名单列表", new LinkedHashSet<>(), AlipayMemberCreditSesameTaskList::getList).setDependsOn("AutoMemberCreditSesameTaskList"));
        modelFields.addField(SesameGrowthBehavior = new BooleanModelField("SesameGrowthBehavior", "攒芝麻分进度", false));
        modelFields.addField(enableGameCenter = new BooleanModelField("enableGameCenter", "游戏中心", false));
        modelFields.addField(promise = new BooleanModelField("promise", "生活记录 | 坚持做", false));
        modelFields.addField(promiseList = new SelectModelField("promiseList", "生活记录 | 坚持做列表", new LinkedHashSet<>(), PromiseSimpleTemplate::getList));
        modelFields.addField(KuaiDiFuLiJia = new BooleanModelField("KuaiDiFuLiJia", "我的快递 | 福利加", false));
        modelFields.addField(enableGoldTicketTask = new BooleanModelField("enableGoldTicketTask", "黄金票 | 开启", false));
        modelFields.addField(enableGoldTicketSign = new BooleanModelField("enableGoldTicketSign", "黄金票 | 签到", false).setDependsOn("enableGoldTicketTask"));
        modelFields.addField(enableGoldTicketConsume = new BooleanModelField("enableGoldTicketConsume", "黄金票 | 提取", false).setDependsOn("enableGoldTicketTask"));
        modelFields.addField(enableGoldTicketBrowse = new BooleanModelField("enableGoldTicketBrowse", "黄金票 | 任务", false).setDependsOn("enableGoldTicketTask"));
        modelFields.addField(AutoGoldTicketTaskList = new BooleanModelField("AutoGoldTicketTaskList", "黄金票任务 | 自动黑名单", true).setDependsOn("enableGoldTicketBrowse"));
        modelFields.addField(GoldTicketTaskList = new SelectModelField("GoldTicketTaskList", "黄金票任务 | 黑名单列表", new LinkedHashSet<>(), AlipayGoldTicketTaskList::getList).setDependsOn("AutoGoldTicketTaskList"));
        modelFields.addField(merchantSignIn = new BooleanModelField("merchantSignIn", "商家服务 | 签到", false));
        modelFields.addField(merchantKMDK = new BooleanModelField("merchantKMDK", "商家服务 | 开门打卡", false));
        modelFields.addField(alchemyTask = new BooleanModelField("alchemyTask", "芝麻炼金", false));
        modelFields.addField(insBeanSignIn = new BooleanModelField("insBeanSignIn", "蚂蚁保障 | 安心豆签到", false));
        modelFields.addField(insBeanExchangeBubbleBoost = new BooleanModelField("insBeanExchangeBubbleBoost", "蚂蚁保障 | 安心豆兑换时光加速器", false));
        modelFields.addField(insBeanExchangeGoldenTicket = new BooleanModelField("insBeanExchangeGoldenTicket", "蚂蚁保障 | 安心豆兑换黄金票", false));
        modelFields.addField(insGainSumInsured = new BooleanModelField("insGainSumInsured", "蚂蚁保障 | 保障金领取", false));
        modelFields.addField(welfareFund = new BooleanModelField("welfareFund", "福利金 | 开启", false));
        modelFields.addField(welfareFundSign = new BooleanModelField("welfareFundSign", "福利金 | 签到", true).setDependsOn("welfareFund"));
        modelFields.addField(welfareFundTask = new BooleanModelField("welfareFundTask", "福利金 | 任务", true).setDependsOn("welfareFund"));
        modelFields.addField(AutoWelfareFundTaskList = new BooleanModelField("AutoWelfareFundTaskList", "福利金任务 | 自动黑名单", true).setDependsOn("welfareFundTask"));
        modelFields.addField(WelfareFundTaskList = new SelectModelField("WelfareFundTaskList", "福利金任务 | 黑名单列表", new LinkedHashSet<>(), AlipayWelfareFundTaskList::getList).setDependsOn("AutoWelfareFundTaskList"));
        return modelFields;
    }
    
    @Override
    public Boolean check() {
        if (TaskCommon.IS_ENERGY_TIME) {
            Log.other("任务暂停⏸️蚂蚁会员:当前为仅收能量时间");
            return false;
        }
        return true;
    }
    
    @Override
    public void run() {
        try {
            ACTIVE = this;
            // 映射是进程内存态，重启后为空，每轮先按账号载入（当天不会重复拉列表）
            AntMemberTaskListMap.load();
            AntMemberAdTaskListMap.load();
            //初始任务列表
            if (!Status.hasFlagToday("BlackList::initMember")) {
                initMemberTaskListMap(AutoAntMemberTaskList.getValue(), AutoMemberCreditSesameTaskList.getValue(),
                        AntMemberTask.getValue() || enableAdTask.getValue(), collectSesame.getValue());
                Status.flagToday("BlackList::initMember");
            }
            
            if (memberSign.getValue()) {
                memberSign();
            }
            
            if (AntMemberTask.getValue()) {
                if (!Status.hasFlagToday("MemberTask::queryPointCertDone")) {
                    if (queryPointCert(1, 8)) {
                        Status.flagToday("MemberTask::queryPointCertDone");
                    }
                }
                // 新版会员任务：统一任务列表（含浏览、游戏、广告任务），旧版黑名单条目一并生效
                Set<String> memberBlacklist = new LinkedHashSet<>();
                if (AntMemberTaskList.getValue() != null) {
                    memberBlacklist.addAll(AntMemberTaskList.getValue());
                }
                if (AntMemberAdTaskList.getValue() != null) {
                    memberBlacklist.addAll(AntMemberAdTaskList.getValue());
                }
                runMemberTaskList(memberBlacklist);
            }
            if (enableAdTask.getValue()) {
                if (AntMemberTask.getValue()) {
                    // 新旧两版共用同一批任务接口/黑名单，同时打开只会重复取数与重复上报，新版优先
                    if (!Status.hasFlagToday("memberv2::bothVer")) {
                        Status.flagToday("memberv2::bothVer");
                        Log.other("会员任务（新版/旧版）同时开启：仅执行新版，建议只保留一个开关");
                    }
                }
                if (AutoAntMemberAdTaskList.getValue()) {
                    Set<String> blackList = MessageUtil.presetBlackList("AntMember", "AntMemberAdTaskList");
                    Set<String> whiteList = new LinkedHashSet<>();
                    whiteList.add("会员签到");
                    whiteList.add("会员积分");
                    whiteList.add("游戏中心");
                    whiteList.add("黄金票");
                    whiteList.add("福利金");
                    whiteList.add("网商银行");
                    whiteList.add("蚂蚁积分");
                    whiteList.add("攒积分");
                    MessageUtil.syncTaskBlackList("会员任务（旧版）", "AntMemberAdTaskList", blackList, whiteList, AntMemberAdTaskList);
                }
                if (!AntMemberTask.getValue()) {
                    // 旧版会员任务：恢复重构前的限时福利与赚积分任务取数/上报流程
                    if (!Status.hasFlagToday("MemberTask::queryPointCertDone")) {
                        if (queryPointCert(1, 8)) {
                            Status.flagToday("MemberTask::queryPointCertDone");
                        }
                    }
                    Set<String> legacyBlacklist = AntMemberAdTaskList.getValue() == null
                            ? new LinkedHashSet<>() : AntMemberAdTaskList.getValue();
                    LegacyMemberTaskRunner.runSignPageTaskList(false, legacyBlacklist);
                    LegacyMemberTaskRunner.runQueryAllStatusTaskList(false, legacyBlacklist);
                }
            }
            
            if (!Status.hasFlagToday("MemberTask::memberPointExchangeBenefitDone")) {
                if (memberPointExchangeBenefit()) {
                    Status.flagToday("MemberTask::memberPointExchangeBenefitDone");
                }
            }
            AntMemberExchange.scheduleSecKill(this, memberPointExchangeSecKillTimes.getValue(), memberPointExchangeSecKill.getValue());
            if (collectSesame.getValue()) {
                CheckInTaskRpcManager();
                collectSesame();
            }

            //生活记录：先同步候选模板，保证列表有内容；是否加入由开关控制
            promise();

            //芝麻炼金
            if (alchemyTask.getValue()) {
                doSesameAlchemy();
            }
            //蚂蚁保障
            if (insBeanSignIn.getValue() || insBeanExchangeBubbleBoost.getValue() || insBeanExchangeGoldenTicket.getValue() || insGainSumInsured.getValue()) {
                Set<String> insuranceTasks = new HashSet<>();
                if (insBeanSignIn.getValue()) {
                    insuranceTasks.add("beanSignIn");
                }
                if (insBeanExchangeBubbleBoost.getValue()) {
                    insuranceTasks.add("beanExchangeBubbleBoost");
                }
                if (insBeanExchangeGoldenTicket.getValue()) {
                    insuranceTasks.add("beanExchangeGoldenTicket");
                }
                if (insGainSumInsured.getValue()) {
                    insuranceTasks.add("gainSumInsured");
                }
                AntInsurance.executeTask(insuranceTasks);
            }
            
            //芝麻积攒进度
            if (SesameGrowthBehavior.getValue()) {
                handleGrowthGuideTasks();
                queryAndCollect();
            }
            // 我的快递任务
            if (KuaiDiFuLiJia.getValue()) {
                RecommendTask();
                OrdinaryTask();
            }
            if (enableGoldTicketTask.getValue()) {
                goldTicket();
            }
            if (enableGameCenter.getValue()) {
                //检查并执行签到
                checkAndDoSignIn();
                //查询并处理任务列表
                queryAndProcessTaskList();
                //游戏中心试玩得积分任务（浮球时长，极速结项并以首页回读确认）
                handleGameCenterBrowseTask();
                //先开已有待开宝箱（满30上限也需开启，防当日失效）
                gameCenterTaskPrize();
                //推进战令玩法任务赚宝箱（仅 GAME_ACTION，厂商动作码上报，回读进度确认）
                handleGameCenterWarOrderTasks();
                //再开本轮新赚到的宝箱
                gameCenterTaskPrize();

                //查询玩乐豆小球列表，有则领取
                queryPointBallList();

                //GR 2.0.1：游戏中心赚现金(P2E)任务 / 平台任务 / 乐豆 / 抽金币，分时段执行
                GameCenter.run();

                if (merchantSignIn.getValue() || merchantKMDK.getValue()) {
                    if (MerchantService.transcodeCheck()) {
                        if (merchantSignIn.getValue()) {
                            MerchantService.taskListQueryV2();
                        }
                        if (merchantKMDK.getValue()) {
                            MerchantService.merchantKMDK();
                        }
                    }
                }
            }
            // 网商银行福利金（余额/签到/任务）
            if (welfareFund.getValue()) {
                WelfareFund.run(welfareFundSign.getValue(), welfareFundTask.getValue(),
                        AutoWelfareFundTaskList.getValue(), WelfareFundTaskList.getValue());
            }
        }
        catch (Throwable t) {
            Log.printStackTrace(TAG, t);
        }
    }
    
    public static void initMemberTaskListMap(boolean AutoAntMemberTaskList, boolean AutoMemberCreditSesameTaskList, boolean AntMemberTask, boolean collectSesame) {
        try {
            //初始化AntMemberTaskListMap
            AntMemberTaskListMap.load();
            Set<String> blackList = new HashSet<>();
            // 可继续添加更多黑名单任务
            
            Set<String> whiteList = new HashSet<>();// 从黑名单中移除该任务
            //whiteList.add("逛一逛芝麻树");
            // 可继续添加更多白名单任务
            for (String task : blackList) {
                AntMemberTaskListMap.add(task, task);
            }
            
            JSONObject jo;
            if (AntMemberTask) {
                boolean hasNextPage = true;
                int page = 1;
                do {
                    jo = new JSONObject(AntMemberRpcCall.queryPointCert(page, 8));
                    TimeUtil.sleep(500);
                    if (!MessageUtil.checkResultCode(TAG, jo)) {
                        break;
                    }
                    hasNextPage = jo.getBoolean("hasNextPage");
                    page++;
                    JSONArray jaCertList = jo.getJSONArray("certList");
                    for (int i = 0; i < jaCertList.length(); i++) {
                        jo = jaCertList.getJSONObject(i);
                        String bizTitle = jo.getString("bizTitle");
                        AntMemberTaskListMap.add(bizTitle, bizTitle);
                    }
                }
                while (hasNextPage);
                
                // 新接口为主、旧接口兼容兜底；只补候选，不改已选黑名单
                Set<String> normalNames = new LinkedHashSet<>();
                Set<String> adNames = new LinkedHashSet<>();
                JSONObject taskListJo = null;
                try {
                    taskListJo = new JSONObject(AntMemberRpcCall.signPageTaskListV2());
                } catch (Throwable ignored) {
                }
                if (BaseAntMember.isSuccess(taskListJo)) {
                    BaseAntMember.collectCandidateNames(taskListJo, normalNames, adNames);
                }
                taskListJo = null;
                try {
                    taskListJo = new JSONObject(AntMemberRpcCall.queryAllStatusTaskListV2());
                } catch (Throwable ignored) {
                }
                if (!BaseAntMember.isSuccess(taskListJo)) {
                    try {
                        taskListJo = new JSONObject(AntMemberRpcCall.queryAllStatusTaskList());
                    } catch (Throwable ignored) {
                    }
                }
                if (BaseAntMember.isSuccess(taskListJo)) {
                    BaseAntMember.collectCandidateNames(taskListJo, normalNames, adNames);
                }
                for (String name : normalNames) {
                    AntMemberTaskListMap.add(name, name);
                    AntMemberAdTaskListMap.add(name, name);
                }
                for (String name : adNames) {
                    AntMemberTaskListMap.add(name, name);
                    AntMemberAdTaskListMap.add(name, name);
                }
                
                //保存任务到配置文件
                AntMemberTaskListMap.save();
                Log.record("同步任务🉑会员任务列表");
                
                //自动按模块初始化设定调整黑名单和白名单
                if (AutoAntMemberTaskList) {
                    // 初始化黑白名单（使用集合统一操作）
                    ConfigV2 config = ConfigV2.INSTANCE;
                    ModelFields antMember = config.getModelFieldsMap().get("AntMember");
                    SelectModelField AntMemberTaskList = (SelectModelField) antMember.get("AntMemberTaskList");
                    if (AntMemberTaskList == null) {
                        return;
                    }
                    
                    // 2~4. 批量写回黑/白名单并保存
                    MessageUtil.syncTaskBlackList("会员任务（新版）", "AntMemberTaskList", blackList, whiteList, AntMemberTaskList);
                }
            }
            //初始化MemberCreditSesameTaskListMap
            MemberCreditSesameTaskListMap.load();
            blackList = new HashSet<>();
            // 实测（2026-09-22 抓包 logs/chk_sesame3）：芝麻粒任务走 taskFeedback 后服务端**不校验是否真的参与过**，
            // 未报名的「去玩xx」一次即 success ⇒ 游戏/浏览/签到/组件/施肥类不再预置拉黑，全部交给任务循环自动完成。
            // 仍预置拉黑的只剩**真实交易/履约类**（下单/租赁/订酒店/回收/雇佣/付钱/查车），
            // 这类没真做就申报"完成"属虚假履约，有风控风险
            blackList.add("用额度免押金下单");
            blackList.add("去租赁下单");
            blackList.add("芝麻租赁下单得芝麻粒");
            blackList.add("去飞猪订酒店");
            blackList.add("0.1元起租会员攒粒");
            blackList.add("9.9元抢租3天大疆");
            blackList.add("1分起囤神券茶咖美食");
            blackList.add("完成旧衣回收得现金");
            blackList.add("去雇佣芝麻大表鸽");
            blackList.add("送你10.6元支付红包");
            blackList.add("一键查询爱车估值");
            // 可继续添加更多黑名单任务
            
            whiteList = new HashSet<>();// 从黑名单中移除该任务
            whiteList.add("逛一逛芝麻树");
            whiteList.add("浏览15秒视频广告");
            whiteList.add("逛15秒商品橱窗");
            whiteList.add("逛一逛集汗滴找现金");
            whiteList.add("去体验先用后付");
            whiteList.add("去抛竿钓鱼");
            whiteList.add("去参与花呗活动");
            whiteList.add("坚持攒保障金");
            whiteList.add("去领支付宝积分");
            whiteList.add("去浏览租赁大促会场");
            // 可继续添加更多白名单任务
            for (String task : blackList) {
                MemberCreditSesameTaskListMap.add(task, task);
            }
            
            if (collectSesame) {
                jo = new JSONObject(AntMemberRpcCall.queryHome());
                if (MessageUtil.checkResultCode(TAG, jo)) {
                    JSONObject entrance = jo.getJSONObject("entrance");
                    if (entrance.optBoolean("openApp")) {
                        jo = new JSONObject(AntMemberRpcCall.CreditAccumulateStrategyRpcManager());
                        TimeUtil.sleep(300);
                        if (MessageUtil.checkResultCode(TAG, jo)) {
                            if (jo.has("data")) {
                                JSONObject data = jo.getJSONObject("data");
                                if (data.has("completeVOS")) {
                                    JSONArray completeVOS = data.getJSONArray("completeVOS");
                                    for (int i = 0; i < completeVOS.length(); i++) {
                                        JSONObject toCompleteVO = completeVOS.getJSONObject(i);
                                        String title = toCompleteVO.optString("title");
                                        if (title.isEmpty()) {
                                            continue;
                                        }
                                        MemberCreditSesameTaskListMap.add(title, title);
                                    }
                                }
                                if (data.has("toCompleteVOS")) {
                                    JSONArray toCompleteVOS = data.getJSONArray("toCompleteVOS");
                                    for (int i = 0; i < toCompleteVOS.length(); i++) {
                                        JSONObject toCompleteVO = toCompleteVOS.getJSONObject(i);
                                        String title = toCompleteVO.optString("title");
                                        if (title.isEmpty()) {
                                            continue;
                                        }
                                        MemberCreditSesameTaskListMap.add(title, title);
                                    }
                                }
                            }
                        }
                    }
                }
                //保存任务到配置文件
                MemberCreditSesameTaskListMap.save();
                Log.record("同步任务🉑会员芝麻信用任务芝麻粒列表");
                
                //自动按模块初始化设定调整黑名单和白名单
                if (AutoMemberCreditSesameTaskList) {
                    // 初始化黑白名单（使用集合统一操作）
                    ConfigV2 config = ConfigV2.INSTANCE;
                    ModelFields antMember = config.getModelFieldsMap().get("AntMember");
                    SelectModelField MemberCreditSesameTaskList = (SelectModelField) antMember.get("MemberCreditSesameTaskList");
                    if (MemberCreditSesameTaskList == null) {
                        return;
                    }
                    
                    // 2~4. 批量写回黑/白名单并保存
                    MessageUtil.syncTaskBlackList("会员芝麻信用任务芝麻粒", "MemberCreditSesameTaskList", blackList, whiteList, MemberCreditSesameTaskList);
                }
            }
        }
        catch (Throwable t) {
            Log.err(TAG, "initMemberTaskListMap err:", t);
        }
    }
    
    private void memberSign() {
        try {
            if (!Status.hasFlagToday("member::sign")) {
                JSONObject jo = new JSONObject(AntMemberRpcCall.queryMemberSigninCalendar());
                TimeUtil.sleep(500);
                if (MessageUtil.checkResultCode(TAG, jo)) {
                    if (jo.getBoolean("autoSignInSuccess")) {
                        Log.other("会员任务📅签到[坚持" + jo.getString("signinSumDay") + "天]#获得[" + jo.getString("signinPoint") + "积分]");
                    }
                    Status.flagToday("member::sign");
                }
            }
        }
        catch (Throwable t) {
            Log.err(TAG, "memberSign err:", t);
        }
    }
    
    /**
     * 列表状态探针：重拉积分凭证列表（该列表是"待领"清单），按 id 逐页匹配——
     * 仍在列表＝确实没领到；消失了＝已领到。一次都没拉到则返回 UNKNOWN（不据此判"已领到"）。
     */
    private static TaskAttemptPolicy.ProbeResult probePointCertStatus(int page, int pageSize, String certId) {
        try {
            boolean anyFetched = false;
            for (int p = 1; p <= page; p++) {
                JSONObject jo = new JSONObject(AntMemberRpcCall.queryPointCert(p, pageSize));
                if (!MessageUtil.checkResultCode(TAG, jo)) {
                    continue;
                }
                anyFetched = true;
                JSONArray certList = jo.optJSONArray("certList");
                if (certList == null) {
                    continue;
                }
                for (int i = 0; i < certList.length(); i++) {
                    JSONObject cert = certList.optJSONObject(i);
                    if (cert != null && certId.equals(cert.optString("id"))) {
                        return TaskAttemptPolicy.ProbeResult.TODO;
                    }
                }
            }
            // 凭证已不在待领清单里：视为已领到；但一次都没拉到列表时不可据此判定
            return anyFetched ? TaskAttemptPolicy.ProbeResult.RECEIVED : TaskAttemptPolicy.ProbeResult.UNKNOWN;
        } catch (Throwable t) {
            Log.err(TAG, "probePointCertStatus err:", t);
            return TaskAttemptPolicy.ProbeResult.UNKNOWN;
        }
    }

    private boolean queryPointCert(int page, int pageSize) {
        try {
            JSONObject jo = new JSONObject(AntMemberRpcCall.queryPointCert(page, pageSize));
            TimeUtil.sleep(500);
            if (!MessageUtil.checkResultCode(TAG, jo)) {
                Log.i(TAG, "queryPointCert page=" + page + " 接口返回失败");
                return false;
            }
            boolean hasNextPage = jo.getBoolean("hasNextPage");
            JSONArray jaCertList = jo.getJSONArray("certList");
            Log.i(TAG, "queryPointCert page=" + page + " certList.size=" + jaCertList.length() + " hasNextPage=" + hasNextPage);
            for (int i = 0; i < jaCertList.length(); i++) {
                jo = jaCertList.getJSONObject(i);
                String bizTitle = jo.getString("bizTitle");
                //黑名单任务跳过
                if (AntMemberTaskList.getValue().contains(bizTitle)) {
                    continue;
                }
                String id = jo.getString("id");
                int pointAmount = jo.getInt("pointAmount");
                jo = new JSONObject(AntMemberRpcCall.receivePointByUser(id));
                if (MessageUtil.checkResultCode(TAG, jo)) {
                    Log.other("会员任务🎖️领取[" + bizTitle + "]奖励#获得[" + pointAmount + "积分]");
                } else {
                    // 领奖收口：先按积分凭证列表复核"已领到"，未确认才交自动拉黑（顺序由 TaskAward 固定）
                    // 失败响应另存 final：jo 在循环里会被反复赋值，不能直接被 lambda 捕获
                    final JSONObject failJo = jo;
                    TaskAward.confirmReceivedOrBlackList("会员任务🎖️领取",
                            k -> probePointCertStatus(page, pageSize, id), id, bizTitle,
                            () -> MessageUtil.checkResultCodeAndMarkTaskBlackList("AntMemberTaskList", bizTitle, failJo),
                            msg -> Log.other(msg));
                }
            }
            if (hasNextPage) {
                queryPointCert(page + 1, pageSize);
            }
            return true;
        }
        catch (Throwable t) {
            Log.err(TAG, "queryPointCert err:", t);
            return false;
        }
    }
    
    
    
    // 生活记录
    private void promise() {
        try {
            JSONObject jo = new JSONObject(AntMemberRpcCall.promiseQueryHome());
            if (!MessageUtil.checkResultCode(TAG, jo)) {
                return;
            }
            jo = jo.getJSONObject("data");
            JSONArray promiseSimpleTemplates = jo.getJSONArray("promiseSimpleTemplates");
            for (int i = 0; i < promiseSimpleTemplates.length(); i++) {
                jo = promiseSimpleTemplates.getJSONObject(i);
                String templateId = jo.getString("templateId");
                String promiseName = jo.getString("promiseName");
                String status = jo.getString("status");
                if (promise.getValue() && "un_join".equals(status)
                        && promiseList.getValue().contains(templateId)) {
                    promiseJoin(querySingleTemplate(templateId));
                }
                PromiseSimpleTemplateIdMap.add(templateId, promiseName);
            }
            PromiseSimpleTemplateIdMap.save(UserIdMap.getCurrentUid());
        }
        catch (Throwable t) {
            Log.err(TAG, "promise err:", t);
        }
    }
    
    private JSONObject querySingleTemplate(String templateId) {
        try {
            JSONObject jo = new JSONObject(AntMemberRpcCall.querySingleTemplate(templateId));
            if (!MessageUtil.checkResultCode(TAG, jo)) {
                return null;
            }
            jo = jo.getJSONObject("data");
            JSONObject result = new JSONObject();
            
            result.put("joinFromOuter", false);
            result.put("templateId", jo.getString("templateId"));
            result.put("autoRenewStatus", Boolean.valueOf(jo.getString("autoRenewStatus")));
            
            JSONObject joinGuarantyRule = jo.getJSONObject("joinGuarantyRule");
            joinGuarantyRule.put("selectValue", joinGuarantyRule.getJSONArray("canSelectValues").getString(0));
            joinGuarantyRule.remove("canSelectValues");
            result.put("joinGuarantyRule", joinGuarantyRule);
            
            JSONObject joinRule = jo.getJSONObject("joinRule");
            joinRule.put("selectValue", joinRule.getJSONArray("canSelectValues").getString(0));
            joinRule.remove("joinRule");
            result.put("joinRule", joinRule);
            
            JSONObject periodTargetRule = jo.getJSONObject("periodTargetRule");
            periodTargetRule.put("selectValue", periodTargetRule.getJSONArray("canSelectValues").getString(0));
            periodTargetRule.remove("canSelectValues");
            result.put("periodTargetRule", periodTargetRule);
            
            JSONObject dataSourceRule = jo.getJSONObject("dataSourceRule");
            dataSourceRule.put("selectValue", dataSourceRule.getJSONArray("canSelectValues").getJSONObject(0).getString("merchantId"));
            dataSourceRule.remove("canSelectValues");
            result.put("dataSourceRule", dataSourceRule);
            return result;
        }
        catch (Throwable t) {
            Log.err(TAG, "querySingleTemplate err:", t);
        }
        return null;
    }
    
    private void promiseJoin(JSONObject data) {
        if (data == null) {
            return;
        }
        try {
            JSONObject jo = new JSONObject(AntMemberRpcCall.promiseJoin(data));
            if (!MessageUtil.checkResultCode(TAG, jo)) {
                return;
            }
            jo = jo.getJSONObject("data");
            String promiseName = jo.getString("promiseName");
            Log.other("生活记录📝加入[" + promiseName + "]");
        }
        catch (Throwable t) {
            Log.err(TAG, "promiseJoin err:", t);
        }
    }
    
    // 查询持续做明细任务
    private JSONObject promiseQueryDetail(String recordId) throws JSONException {
        JSONObject jo = new JSONObject(AntMemberRpcCall.promiseQueryDetail(recordId));
        if (!jo.optBoolean("success")) {
            return null;
        }
        return jo;
    }
    
    // 蚂蚁积分-做浏览任务
    private Boolean doBrowseTask(JSONArray taskList) {
        boolean doubleCheck = false;
        try {
            for (int i = 0; i < taskList.length(); i++) {
                JSONObject task = taskList.getJSONObject(i);
                if (task.getBoolean("hybrid")) {
                    int periodCurrentCount = Integer.parseInt(task.getJSONObject("extInfo").getString("PERIOD_CURRENT_COUNT"));
                    int periodTargetCount = Integer.parseInt(task.getJSONObject("extInfo").getString("PERIOD_TARGET_COUNT"));
                    int count = periodTargetCount > periodCurrentCount ? periodTargetCount - periodCurrentCount : 0;
                    if (count > 0) {
                        doubleCheck = doubleCheck || doBrowseTask(task, periodTargetCount, periodTargetCount);
                    }
                }
                else {
                    doubleCheck = doubleCheck || doBrowseTask(task, 1, 1);
                }
            }
        }
        catch (Throwable t) {
            Log.err(TAG, "doBrowseTask err:", t);
        }
        return doubleCheck;
    }
    
    private Boolean doBrowseTask(JSONObject task, int left, int right) {
        boolean doubleCheck = false;
        try {
            // 旧结构用 taskConfigInfo(name/id/awardParam/targetBusiness)，新结构改用 simpleTaskConfig(title/configId/stageVOList) 且 targetBusiness 提到 task 顶层
            JSONObject taskConfigInfo = task.optJSONObject("taskConfigInfo");
            JSONObject simpleTaskConfig = task.optJSONObject("simpleTaskConfig");
            JSONObject config = taskConfigInfo != null ? taskConfigInfo : simpleTaskConfig;
            if (config == null) {
                Log.other("会员任务⏭️跳过#缺少任务配置");
                return false;
            }
            String name = config.optString("name", "");
            if (name.isEmpty()) {
                name = config.optString("title", "");
            }
            //黑名单任务跳过
            if (AntMemberTaskList.getValue().contains(name)) {
                return false;
            }
            Long id = config.has("id") ? config.optLong("id") : config.optLong("configId");
            String awardParamPoint = taskAwardPoint(config);
            JSONArray targetBusinessArr = config.optJSONArray("targetBusiness");
            if (targetBusinessArr == null || targetBusinessArr.length() == 0) {
                targetBusinessArr = task.optJSONArray("targetBusiness");
            }
            if (targetBusinessArr == null || targetBusinessArr.length() == 0) {
                String tb = task.optString("targetBusiness", "");
                if (!tb.isEmpty()) {
                    targetBusinessArr = new JSONArray().put(tb);
                }
            }
            if (targetBusinessArr == null || targetBusinessArr.length() == 0) {
                // 广告任务(adTask=true)没有 targetBusiness，走广告任务申请->等待->完成流程
                if (task.optBoolean("adTask")) {
                    return doAdTask(task, config, name, awardParamPoint);
                }
                Log.other("会员任务⏭️跳过[" + name + "]#无 targetBusiness 配置");
                return false;
            }
            String targetBusiness = targetBusinessArr.getString(0);
            for (int i = left; i <= right; i++) {
                JSONObject jo = new JSONObject(AntMemberRpcCall.applyTask(name, id));
                TimeUtil.sleep(300);
                if (!MessageUtil.checkResultCode(TAG, jo)) {
                    //检查并标记黑名单任务
                    MessageUtil.checkResultCodeAndMarkTaskBlackList("AntMemberTaskList", name, jo);
                    continue;
                }
                String[] targetBusinessArray = targetBusiness.split("#");
                String bizParam;
                String bizSubType;
                if (targetBusinessArray.length > 2) {
                    bizParam = targetBusinessArray[2];
                    bizSubType = targetBusinessArray[1];
                }
                else {
                    bizParam = targetBusinessArray[1];
                    bizSubType = targetBusinessArray[0];
                }
                jo = new JSONObject(AntMemberRpcCall.executeTask(bizParam, bizSubType));
                TimeUtil.sleep(300);
                if (!MessageUtil.checkResultCode(TAG, jo)) {
                    //检查并标记黑名单任务
                    MessageUtil.checkResultCodeAndMarkTaskBlackList("AntMemberTaskList", name, jo);
                    continue;
                }
                String ex = left == right && left == 1 ? "" : "(" + (i + 1) + "/" + right + ")";
                Log.other("会员任务🎖️完成[" + name + ex + "]#获得[" + awardParamPoint + "积分]");
                doubleCheck = true;
            }
        }
        catch (Throwable t) {
            Log.err(TAG, "doBrowseTask err:", t);
        }
        return doubleCheck;
    }
    
    // 广告任务: 申请(applyAdTask) -> 等待浏览时长 -> 完成(finishAdTask)
    private Boolean doAdTask(JSONObject task, JSONObject config, String name, String awardParamPoint) {
        try {
            JSONObject extMap = task.optJSONObject("lightsAdExtMap");
            if (extMap == null) {
                Log.record("会员任务⏭️跳过[" + name + "]#广告任务缺少扩展参数");
                return false;
            }
            String bizId = extMap.optString("bizId", "");
            String adId = extMap.optString("adId", "");
            if (bizId.isEmpty() || adId.isEmpty()) {
                Log.record("会员任务⏭️跳过[" + name + "]#广告任务缺少bizId/adId");
                return false;
            }
            int awardNum = 0;
            try {
                awardNum = Integer.parseInt(awardParamPoint);
            } catch (Throwable ignored) {
            }
            JSONObject applyJo = new JSONObject(AntMemberRpcCall.applyAdTask(bizId, adId, awardNum, extMap));
            if (!isAdTaskOk(applyJo)) {
                Log.record("会员任务⏭️跳过[" + name + "]#广告任务申请失败");
                return false;
            }
            // 广告任务需浏览一段时间后才能完成，抓包约 15 秒
            int browseSeconds = config.optInt("browseSeconds", 15);
            TimeUtil.sleep(Math.max(browseSeconds, 15) * 1000L);
            JSONObject finishJo = new JSONObject(AntMemberRpcCall.finishAdTask(bizId));
            if (!isAdTaskOk(finishJo)) {
                Log.record("会员任务⏭️跳过[" + name + "]#广告任务完成失败");
                return false;
            }
            Log.other("会员任务🎖️完成[" + name + "]#获得[" + awardNum + "积分]");
            return true;
        } catch (Throwable t) {
            Log.err(TAG, "doAdTask err:", t);
        }
        return false;
    }

    private boolean isAdTaskOk(JSONObject jo) {
        return jo.optBoolean("success") || "SUCCESS".equals(jo.optString("resultCode"));
    }

    // 任务积分：旧结构 awardParam.awardParamPoint，新结构 stageVOList[0].awardParam.awardParamPoint
    private String taskAwardPoint(JSONObject config) {
        JSONObject awardParam = config.optJSONObject("awardParam");
        if (awardParam != null) {
            return awardParam.optString("awardParamPoint", "");
        }
        JSONArray stageVOList = config.optJSONArray("stageVOList");
        if (stageVOList != null && stageVOList.length() > 0) {
            JSONObject stage = stageVOList.optJSONObject(0);
            if (stage != null) {
                JSONObject stageAwardParam = stage.optJSONObject("awardParam");
                if (stageAwardParam != null) {
                    return stageAwardParam.optString("awardParamPoint", "");
                }
            }
        }
        return "";
    }

    private void goldTicket() {
        try {
            boolean doSignIn = enableGoldTicketSign.getValue();
            boolean doTask = enableGoldTicketBrowse.getValue();
            boolean doConsume = enableGoldTicketConsume.getValue();
            if (!doSignIn && !doTask && !doConsume) {
                return;
            }
            // 收取随签到：待收的票是签到等行为攒下的，归在「签到」这一路
            boolean needCollect = doSignIn && !Status.hasFlagToday("goldTicket::collect");
            boolean needSignIn = doSignIn && !Status.hasFlagToday("goldTicket::sign");
            boolean needHomeCheck = doTask && !Status.hasFlagToday("goldTicket::home");
            boolean needWelfare = doTask && !Status.hasFlagToday("goldTicket::welfare");
            boolean needConsume = doConsume && !Status.hasFlagToday("goldTicket::consume");
            if (!needCollect && !needSignIn && !needHomeCheck && !needWelfare && !needConsume) {
                Log.i("黄金票🎫[今日已处理，跳过]");
                return;
            }
            Log.i("黄金票🎫[开始执行]");
            // 先把预置黑名单落进字段值：任务处理是在循环里读该字段的，晚一步就会先发请求再拉黑
            syncGoldTicketCandidates(null);
            JSONObject home = null;
            if (needCollect || needSignIn || needHomeCheck) {
                home = queryGoldTicketHome();
            }
            if (needCollect || needSignIn) {
                if (home == null) {
                    Log.error("黄金票🎫[首页查询失败]跳过签到与收取");
                } else {
                    if (needCollect) {
                        doGoldTicketCollect(home);
                        Status.flagToday("goldTicket::collect");
                    }
                    if (needSignIn && doGoldTicketSignIn(home)) {
                        Status.flagToday("goldTicket::sign");
                    }
                }
            }
            // 首页与福利中心的任务列表有重叠，本轮已提交过的任务名记在这里，避免重复提交
            Set<String> handledTitles = new HashSet<>();
            if (needHomeCheck) {
                if (home == null) {
                    Log.error("黄金票🎫[首页查询失败]跳过任务扫描");
                } else if (handleGoldTicketHomeTasks(home, handledTitles)) {
                    Status.flagToday("goldTicket::home");
                }
            }
            if (needWelfare) {
                if (handleGoldTicketWelfareTasks(handledTitles)) {
                    Status.flagToday("goldTicket::welfare");
                }
            }
            if (needConsume) {
                doGoldTicketConsume();
            }
        } catch (Throwable t) {
            Log.printStackTrace(TAG, t);
        }
    }

    /**
     * 黄金票系接口只返回 success:true（无 desc / resultCode），而 checkResultCode 要求 desc="处理成功"，
     * 会把这些响应全部误判为失败；故这里以 success/isSuccess 为准，再回退通用判定。
     */
    private static boolean goldTicketOk(String tag, JSONObject jo) {
        if (jo == null) {
            return false;
        }
        if (jo.optBoolean("success") || jo.optBoolean("isSuccess")) {
            return true;
        }
        return MessageUtil.checkResultCode(tag, jo);
    }

    private JSONObject queryGoldTicketHome() {
        try {
            String res = AntMemberRpcCall.queryGoldTicketHome();
            if (res == null || res.isEmpty()) {
                return null;
            }
            JSONObject jo = new JSONObject(res);
            if (!goldTicketOk(TAG, jo)) {
                return null;
            }
            return jo;
        } catch (Throwable t) {
            Log.printStackTrace(TAG, t);
            return null;
        }
    }

    private JSONObject getGoldTicketAssetInfo(JSONObject home) {
        if (home == null) {
            return null;
        }
        // 首页响应在 result.upsertData.assetInfo 下，旧的 result.assetInfo 作兜底
        JSONObject asset = home.optJSONObject("assetInfo");
        if (asset == null) {
            JSONObject result = home.optJSONObject("result");
            if (result != null) {
                JSONObject upsertData = result.optJSONObject("upsertData");
                if (upsertData != null) {
                    asset = upsertData.optJSONObject("assetInfo");
                }
                if (asset == null) {
                    asset = result.optJSONObject("assetInfo");
                }
            }
        }
        return asset;
    }

    private boolean doGoldTicketSignIn(JSONObject home) {
        try {
            JSONObject assetInfo = getGoldTicketAssetInfo(home);
            boolean canSign = assetInfo != null && assetInfo.optBoolean("canSign", false);
            if (!canSign) {
                Log.i("黄金票🎫[今日已签到]");
                return true;
            }
            Log.i("黄金票🎫[准备签到]");
            boolean signSuccess = false;
            int collectCount = doGoldTicketIndexCollect("签到尝试");
            JSONObject refreshed = queryGoldTicketHome();
            if (refreshed != null) {
                JSONObject ra = getGoldTicketAssetInfo(refreshed);
                boolean stillCanSign = ra != null && ra.optBoolean("canSign", false);
                if (!stillCanSign) {
                    refreshGoldTicketWelfareCenter("首页收取签到");
                    Log.other(collectCount > 0 ? "黄金票🎫[签到成功]#通过首页收取完成签到" : "黄金票🎫[签到成功]");
                    signSuccess = true;
                }
            }
            if (!signSuccess) {
                String signRes = AntMemberRpcCall.welfareCenterTrigger("SIGN");
                if (signRes != null && !signRes.isEmpty()) {
                    JSONObject signJson = new JSONObject(signRes);
                    if (goldTicketOk(TAG, signJson)) {
                        JSONObject signResult = signJson.optJSONObject("result");
                        String amount = "";
                        if (signResult != null) {
                            JSONObject prize = signResult.optJSONObject("prize");
                            if (prize != null) {
                                amount = prize.optString("amount");
                            }
                        }
                        refreshGoldTicketWelfareCenter("签到");
                        JSONObject refreshed2 = queryGoldTicketHome();
                        JSONObject ra2 = refreshed2 != null ? getGoldTicketAssetInfo(refreshed2) : null;
                        signSuccess = refreshed2 != null && (ra2 == null || !ra2.optBoolean("canSign", false));
                        if (signSuccess || (amount != null && !amount.isEmpty())) {
                            Log.other(amount != null && !amount.isEmpty()
                                    ? "黄金票🎫[签到成功]#获得[" + amount + "]" : "黄金票🎫[签到成功]");
                            signSuccess = true;
                        }
                    }
                }
            }
            if (!signSuccess) {
                Log.error("黄金票🎫[签到失败]未找到可用签到返回");
            }
            return signSuccess;
        } catch (Throwable t) {
            Log.printStackTrace(TAG, t);
            return false;
        }
    }

    private int doGoldTicketIndexCollect(String source) {
        String needleResponse = AntMemberRpcCall.goldTicketIndexCollect();
        if (needleResponse != null && !needleResponse.isEmpty()) {
            return logGoldTicketCollectResponse(needleResponse, source);
        }
        return logGoldTicketCollectResponse(AntMemberRpcCall.goldBillCollect(), source + "-旧版兼容");
    }

    private boolean refreshGoldTicketWelfareCenter(String source) {
        try {
            String updateResponse = AntMemberRpcCall.welfareCenterUpdate(9);
            if (updateResponse == null || updateResponse.isEmpty()) {
                Log.error("黄金票🎫[" + source + "]福利中心刷新无返回");
                return false;
            }
            JSONObject updateJson = new JSONObject(updateResponse);
            if (!goldTicketOk(TAG, updateJson)) {
                Log.error("黄金票🎫[" + source + "]福利中心刷新失败："
                        + updateJson.optString("resultDesc", updateJson.optString("memo")));
                return false;
            }
            return true;
        } catch (Throwable t) {
            Log.printStackTrace(TAG, t);
            return false;
        }
    }

    private int logGoldTicketCollectResponse(String response, String source) {
        if (response == null || response.isEmpty()) {
            return 0;
        }
        try {
            JSONObject collectJson = new JSONObject(response);
            if (!goldTicketOk(TAG, collectJson)) {
                String message = collectJson.optString("resultDesc", collectJson.optString("memo"));
                if (message != null && !message.isEmpty()) {
                    Log.other("黄金票🎫[" + source + "]" + message);
                }
                return 0;
            }
            JSONObject result = collectJson.optJSONObject("result");
            if (result == null) {
                return 0;
            }
            JSONArray collectedList = result.optJSONArray("collectedList");
            if (collectedList == null) {
                return 0;
            }
            int count = 0;
            for (int i = 0; i < collectedList.length(); i++) {
                String item = collectedList.optString(i);
                if (item == null || item.isEmpty()) {
                    continue;
                }
                count++;
                Log.other("黄金票🎫[" + source + "]#" + item);
            }
            if (count > 0) {
                JSONObject collectedCamp = result.optJSONObject("collectedCamp");
                String totalAmount = collectedCamp != null ? collectedCamp.optString("amount") : "";
                if (totalAmount != null && !totalAmount.isEmpty()) {
                    Log.other("黄金票🎫[" + source + "]#本次共得[" + totalAmount + "]份");
                }
            }
            return count;
        } catch (Throwable t) {
            Log.printStackTrace(TAG, t);
            return 0;
        }
    }

    private void doGoldTicketCollect(JSONObject home) {
        try {
            JSONObject assetInfo = getGoldTicketAssetInfo(home);
            JSONObject toBeCollectInfo = assetInfo != null ? assetInfo.optJSONObject("toBeCollectInfo") : null;
            int totalProfitValue = toBeCollectInfo != null ? toBeCollectInfo.optInt("totalProfitValue", 0) : 0;
            if (totalProfitValue <= 0) {
                return;
            }
            int collectCount = doGoldTicketIndexCollect("场景收取");
            if (collectCount == 0) {
                Log.i("黄金票🎫[场景收取]暂无可领取奖励");
            }
        } catch (Throwable t) {
            Log.printStackTrace(TAG, t);
        }
    }

    private String goldTicketPushLastResponse;

    /**
     * 汇总黄金票任务黑名单：预置候选（任务名/标题）+ 字段值集合，返回并集。
     * <p>供 goldTicket() 开头调用（null 表示仅同步不新增），以及任务处理中
     * 按真实标题动态拉黑（把新标题并入字段值）。
     */
    private Set<String> syncGoldTicketCandidates(Set<String> blackList) {
        Set<String> merged = new HashSet<>();
        if (blackList != null) {
            merged.addAll(blackList);
        }
        if (!AutoGoldTicketTaskList.getValue()) {
            return merged;
        }
        // 预置候选：这些任务多需真实付款/浏览，且暂无法自动闭环，故默认拉黑，用户可手动移除
        merged.addAll(MessageUtil.presetBlackList("AntMember", "GoldTicketTaskList"));
        merged.addAll(GoldTicketTaskList.getValue());
        GoldTicketTaskList.setValue(new LinkedHashSet<>(merged));
        return merged;
    }

    private boolean isGoldTicketRewardReady(String status) {
        return "TO_RECEIVE".equals(status) || "WAIT_RECEIVE".equals(status)
                || "FINISHED".equals(status) || "COMPLETE".equals(status);
    }

    private boolean isGoldTicketSignupRequired(String status) {
        return "NONE_SIGNUP".equals(status) || "SIGNUP_EXPIRED".equals(status);
    }

    private JSONArray extractGoldTicketHomeTodoTasks(JSONObject home) {
        // 首页响应在 result.upsertData.task 下，旧的 result.task 作兜底
        JSONObject task = home.optJSONObject("task");
        if (task == null) {
            JSONObject result = home.optJSONObject("result");
            if (result != null) {
                JSONObject upsertData = result.optJSONObject("upsertData");
                if (upsertData != null) {
                    task = upsertData.optJSONObject("task");
                }
                if (task == null) {
                    task = result.optJSONObject("task");
                }
            }
        }
        if (task == null) {
            return new JSONArray();
        }
        JSONObject tasks = task.optJSONObject("tasks");
        if (tasks == null) {
            return new JSONArray();
        }
        JSONArray todo = tasks.optJSONArray("todo");
        return todo != null ? todo : new JSONArray();
    }

    private JSONArray queryGoldTicketWelfareTodoTasks() {
        try {
            String welfareResponse = AntMemberRpcCall.queryWelfareHome();
            if (welfareResponse == null || welfareResponse.isEmpty()) {
                return null;
            }
            JSONObject welfareJson = new JSONObject(welfareResponse);
            if (!goldTicketOk(TAG, welfareJson)) {
                return null;
            }
            JSONObject result = welfareJson.optJSONObject("result");
            if (result == null) {
                return null;
            }
            JSONObject goldbillTasks = result.optJSONObject("goldbillTasks");
            if (goldbillTasks == null) {
                return new JSONArray();
            }
            JSONArray todo = goldbillTasks.optJSONArray("todo");
            return todo != null ? todo : new JSONArray();
        } catch (Throwable t) {
            Log.printStackTrace(TAG, t);
            return null;
        }
    }

    private boolean pushGoldTicketTask(String taskId, String action) {
        try {
            String response = AntMemberRpcCall.taskQueryPush(taskId);
            goldTicketPushLastResponse = response;
            if (response == null || response.isEmpty()) {
                return false;
            }
            JSONObject result = new JSONObject(response);
            if (!goldTicketOk(TAG, result)) {
                return false;
            }
            JSONObject r = result.optJSONObject("result");
            JSONObject pushResult = r != null ? r.optJSONObject("pushResult") : null;
            boolean done = pushResult != null ? pushResult.optBoolean("done", true) : true;
            return done;
        } catch (Throwable t) {
            Log.printStackTrace(TAG, t);
            return false;
        }
    }

    /**
     * 从 push 响应的原始文本里抠任务标题：push 接口不回传标题，标题在响应中多以
     * {@code "taskName":"xxx"} 形式出现；抠不到就用 taskId 兜底。
     */
    private String parseGoldTicket(String taskId) {
        String res = goldTicketPushLastResponse;
        if (res != null && !res.isEmpty()) {
            String key = "\"taskName\":\"";
            int idx = res.indexOf(key);
            if (idx >= 0) {
                int start = idx + key.length();
                int end = res.indexOf('"', start);
                if (end > start) {
                    return res.substring(start, end);
                }
            }
        }
        return taskId;
    }

    /**
     * 把任务标题并入黄金票黑名单（含字段值与预置候选），并落盘。
     */
    private void markGoldTicketBlackList(String taskId) {
        if (!AutoGoldTicketTaskList.getValue()) {
            return;
        }
        String title = parseGoldTicket(taskId);
        Set<String> blackList = GoldTicketTaskList.getValue();
        blackList.add(title);
        syncGoldTicketCandidates(blackList);
        Log.other("黄金票🙈[自动拉黑]#" + title);
    }

    /**
     * 未完成项计数；列表自身可能含同名重复项，按任务名去重后再数。
     * 本轮已提交过的与黑名单内的都不计入：前者推送后不会立即置 RECEIVE_SUCCESS，
     * 后者是主动不做；两者若计入会永远残留、当日完成标记永不置位，导致每轮重扫重发。
     */
    private int countGoldTicketPendingAutoTasks(JSONArray todo, Set<String> handledTitles, Set<String> blackList) {
        if (todo == null || todo.length() == 0) {
            return 0;
        }
        Set<String> titles = new LinkedHashSet<>();
        for (int i = 0; i < todo.length(); i++) {
            JSONObject task = todo.optJSONObject(i);
            if (task == null) {
                continue;
            }
            if (!"RECEIVE_SUCCESS".equalsIgnoreCase(task.optString("taskProcessStatus"))) {
                String title = task.optString("title", task.optString("taskId"));
                if (handledTitles != null && handledTitles.contains(title)) {
                    continue;
                }
                if (blackList != null && blackList.contains(title)) {
                    continue;
                }
                titles.add(title);
            }
        }
        return titles.size();
    }

    /**
     * 处理黄金票任务列表（首页 / 福利中心共用）。
     * 任务按需做：可自动闭环的直接做；已知需真实付款/浏览的做不了，按标题拉黑并跳过。
     * 首页与福利中心任务有重叠，title 已做过的本轮不再重复提交。
     */
    private int processGoldTicketTasks(JSONArray todo, String source, Set<String> handledTitles) {
        if (todo == null || todo.length() == 0) {
            return 0;
        }
        int pending = 0;
        for (int i = 0; i < todo.length(); i++) {
            JSONObject task = todo.optJSONObject(i);
            if (task == null) {
                continue;
            }
            String taskId = task.optString("taskId");
            String title = task.optString("title", taskId);
            String status = task.optString("taskProcessStatus");
            if (GoldTicketTaskList.getValue().contains(title)) {
                continue;
            }
            if (handledTitles.contains(title)) {
                continue;
            }
            if (isGoldTicketRewardReady(status)) {
                if (pushGoldTicketTask(taskId, "receive")) {
                    Log.other("黄金票🙈[" + source + "任务领取成功]#" + title);
                    handledTitles.add(title);
                } else {
                    pending++;
                }
            } else if (isGoldTicketSignupRequired(status)) {
                String triggerRes = AntMemberRpcCall.goldBillTaskTrigger(taskId);
                if (triggerRes != null && !triggerRes.isEmpty()) {
                    try {
                        if (goldTicketOk(TAG, new JSONObject(triggerRes))) {
                            Log.other("黄金票🙈[" + source + "任务报名成功]#" + title);
                            if (pushGoldTicketTask(taskId, "send")) {
                                Log.other("黄金票🙈[" + source + "任务完成]#" + title);
                                handledTitles.add(title);
                            } else {
                                pending++;
                            }
                        } else {
                            pending++;
                        }
                    } catch (JSONException e) {
                        Log.printStackTrace(TAG, e);
                        pending++;
                    }
                } else {
                    pending++;
                }
            } else {
                // 不可自动闭环：回报失败或 status 未知（多为需真实付款/浏览），拉黑跳过
                if (!pushGoldTicketTask(taskId, "send")) {
                    markGoldTicketBlackList(taskId);
                } else {
                    handledTitles.add(title);
                }
            }
        }
        return pending;
    }

    private boolean handleGoldTicketHomeTasks(JSONObject home, Set<String> handledTitles) {
        try {
            JSONArray todo = extractGoldTicketHomeTodoTasks(home);
            processGoldTicketTasks(todo, "首页", handledTitles);
            JSONObject refreshed = queryGoldTicketHome();
            if (refreshed == null) {
                Log.other("黄金票🎫[首页任务复查失败]暂不写入今日完成");
                return false;
            }
            int pending = countGoldTicketPendingAutoTasks(extractGoldTicketHomeTodoTasks(refreshed), handledTitles, GoldTicketTaskList.getValue());
            if (pending > 0) {
                Log.i("黄金票🎫[首页任务]#保留" + pending + "项待重试");
            }
            return pending == 0;
        } catch (Throwable t) {
            Log.printStackTrace(TAG, t);
            return false;
        }
    }

    private boolean handleGoldTicketWelfareTasks(Set<String> handledTitles) {
        try {
            JSONArray todo = queryGoldTicketWelfareTodoTasks();
            if (todo == null) {
                Log.error("黄金票🙈[福利中心任务查询失败]");
                return false;
            }
            processGoldTicketTasks(todo, "福利中心", handledTitles);
            JSONArray refreshed = queryGoldTicketWelfareTodoTasks();
            if (refreshed == null) {
                Log.other("黄金票🙈[福利中心任务复查失败]暂不写入今日完成");
                return false;
            }
            int pendingRetry = countGoldTicketPendingAutoTasks(refreshed, handledTitles, GoldTicketTaskList.getValue());
            if (pendingRetry > 0) {
                Log.i("黄金票🙈[福利中心任务]#保留" + pendingRetry + "项待重试");
            }
            return pendingRetry == 0;
        } catch (Throwable t) {
            Log.printStackTrace(TAG, t);
            return false;
        }
    }

    private void doGoldTicketConsume() {
        boolean consumeDone = false;
        try {
            Log.i("黄金票🎫[准备检查余额及提取]");
            String queryRes = AntMemberRpcCall.queryConsumeHome();
            if (queryRes == null || queryRes.isEmpty()) {
                return;
            }
            JSONObject queryJson = new JSONObject(queryRes);
            if (!goldTicketOk(TAG, queryJson)) {
                return;
            }
            JSONObject result = queryJson.optJSONObject("result");
            if (result == null) {
                return;
            }
            JSONObject assetInfo = result.optJSONObject("assetInfo");
            if (assetInfo == null) {
                return;
            }
            int availableAmount = assetInfo.optInt("availableAmount", 0);
            int minExchangeAmount = assetInfo.optInt("minExchangeAmount", 100);
            int exchangeAmountUnit = assetInfo.optInt("exchangeAmountUnit", minExchangeAmount);
            if (exchangeAmountUnit < 1) {
                exchangeAmountUnit = 1;
            }
            int extractAmount = (availableAmount / exchangeAmountUnit) * exchangeAmountUnit;
            if (extractAmount < minExchangeAmount) {
                Log.other("黄金票🎫[余额不足]#当前[" + availableAmount + "]最低需[" + minExchangeAmount + "]");
                consumeDone = true;
                return;
            }
            String productId = "";
            JSONObject product = result.optJSONObject("product");
            if (product != null) {
                productId = product.optString("productId");
            } else if (result.has("productList")) {
                JSONArray productList = result.optJSONArray("productList");
                if (productList != null && productList.length() > 0) {
                    productId = productList.optJSONObject(0).optString("productId");
                }
            } else if (assetInfo.has("mainExchangePrizeList")) {
                JSONArray list = assetInfo.optJSONArray("mainExchangePrizeList");
                if (list != null && list.length() > 0) {
                    productId = list.optJSONObject(0).optString("bizNo");
                }
            } else if (assetInfo.has("footerExchangePrizeList")) {
                JSONArray list = assetInfo.optJSONArray("footerExchangePrizeList");
                if (list != null && list.length() > 0) {
                    productId = list.optJSONObject(0).optString("bizNo");
                }
            } else {
                JSONObject backupPrize = assetInfo.optJSONObject("backupPrize");
                if (backupPrize != null && "GOLD".equalsIgnoreCase(backupPrize.optString("prizeType"))) {
                    productId = backupPrize.optString("bizNo");
                }
            }
            if (productId == null || productId.isEmpty()) {
                Log.error("黄金票🎫[提取异常]未找到有效的基金ID");
                return;
            }
            int bonusAmount = 0;
            JSONObject bonusInfo = result.optJSONObject("bonusInfo");
            if (bonusInfo != null) {
                bonusAmount = bonusInfo.optInt("bonusAmount", 0);
            }
            String exchangeMoney = null;
            JSONObject calcInfo = result.optJSONObject("calcInfo");
            if (calcInfo != null) {
                exchangeMoney = calcInfo.optString("exchangeMoney");
            }
            if (exchangeMoney == null || exchangeMoney.isEmpty()) {
                exchangeMoney = String.format("%.2f", (double) extractAmount / 1000.0);
            }
            Log.i("黄金票🎫[开始提取]#计划[" + extractAmount + "份]预计[" + exchangeMoney
                    + "元]持有[" + availableAmount + "]");
            String submitRes = AntMemberRpcCall.submitConsume(extractAmount, productId, bonusAmount);
            if (submitRes == null || submitRes.isEmpty()) {
                Log.error("黄金票🎫[提取失败]接口无返回");
                return;
            }
            JSONObject submitJson = new JSONObject(submitRes);
            if (!goldTicketOk(TAG, submitJson)) {
                String desc = submitJson.optString("resultDesc", submitJson.optString("memo"));
                if (desc != null && !desc.isEmpty()) {
                    Log.error("黄金票🎫[提取失败]" + desc);
                }
                return;
            }
            JSONObject submitResult = submitJson.optJSONObject("result");
            String writeOffNo = submitResult != null ? submitResult.optString("writeOffNo") : "";
            String successTitle = submitResult != null ? submitResult.optString("successTitle") : "";
            if ((writeOffNo != null && !writeOffNo.isEmpty())
                    || (successTitle != null && successTitle.contains("成功"))) {
                Log.other("黄金票🎫[提取成功]#" + exchangeMoney + "元#" + extractAmount + "份");
                consumeDone = true;
            } else {
                Log.error("黄金票🎫[提取失败]未返回核销码");
            }
        } catch (Throwable t) {
            Log.printStackTrace(TAG, t);
        } finally {
            if (consumeDone) {
                Status.flagToday("goldTicket::consume");
            }
        }
    }
    
    /**
     * 芝麻分任务处理（每日问答、公益任务、芭芭农场施肥等）
     */
    private void handleGrowthGuideTasks() {
        try {
            JSONObject jo = new JSONObject(AntMemberRpcCall.queryHome());
            if (!MessageUtil.checkResultCode(TAG, jo)) {
                return;
            }
            JSONObject root = new JSONObject(AntMemberRpcCall.queryGrowthBehaviorToDoList());
            if (!MessageUtil.checkResultCode(TAG, root)) {
                return;
            }
            
            // 待处理任务列表
            JSONArray toDoList = root.optJSONArray("toDoList");
            int toDoCount = toDoList == null ? 0 : toDoList.length();
            if (toDoList == null || toDoCount == 0) {
                return;
            }
            
            for (int i = 0; i < toDoList.length(); i++) {
                JSONObject task = toDoList.optJSONObject(i);
                if (task == null) {
                    continue;
                }
                
                String behaviorId = task.optString("behaviorId", "");
                String title = task.optString("title", "");
                String status = task.optString("status", "");
                String subTitle = task.optString("subTitle", "");
                
                // 公益类任务（待领取）
                if ("wait_receive".equals(status)) {
                    String openResp = AntMemberRpcCall.openBehaviorCollect(behaviorId);
                    JSONObject openJo = new JSONObject(openResp);
                    if (MessageUtil.checkResultCode(TAG, openJo)) {
                        Log.other("攒芝麻分🧾任务领取：" + title);
                    }
                    continue;
                }
                
                // 每日问答
                if ("meiriwenda".equals(behaviorId) && "wait_doing".equals(status)) {
                    if (subTitle.contains("今日已参与")) {
                        Log.other("攒芝麻分🧾[每日问答] " + subTitle + "（跳过答题）");
                        continue;
                    }
                    
                    // 查询题目
                    JSONObject quizJo = new JSONObject(AntMemberRpcCall.queryDailyQuiz(behaviorId));
                    if (!MessageUtil.checkSuccess(TAG, quizJo)) {
                        continue;
                    }
                    JSONObject data = quizJo.optJSONObject("data");
                    if (data == null) {
                        continue;
                    }
                    
                    JSONObject qVo = data.optJSONObject("questionVo");
                    if (qVo == null) {
                        continue;
                    }
                    
                    JSONObject rightAnswer = qVo.optJSONObject("rightAnswer");
                    if (rightAnswer == null) {
                        continue;
                    }
                    
                    long bizDate = data.optLong("bizDate", 0L);
                    String questionId = qVo.optString("questionId", "");
                    String questionContent = qVo.optString("questionContent", "");
                    String answerId = rightAnswer.optString("answerId", "");
                    String answerContent = rightAnswer.optString("answerContent", "");
                    
                    if (bizDate <= 0 || questionId.isEmpty() || answerId.isEmpty()) {
                        continue;
                    }
                    
                    // 提交答案
                    JSONObject pushJo = new JSONObject(AntMemberRpcCall.pushDailyQuizAnswer(behaviorId, bizDate, answerId, questionId, "RIGHT"));
                    if (MessageUtil.checkResultCode(TAG, pushJo)) {
                        Log.other("攒芝麻分🎖️[每日答题成功] " + StringUtil.truncate(questionContent, 200)
                                + " | 答案=" + StringUtil.truncate(answerContent, 200) + "(" + answerId + ")"
                                + (subTitle.isEmpty() ? "" : " | " + subTitle));
                    }
                }
                
                // 视频问答
                if ("shipingwenda".equals(behaviorId) && "wait_doing".equals(status)) {
                    long bizDate = System.currentTimeMillis();
                    String questionId = "question3";
                    String answerId = "A";
                    String answerType = "RIGHT";
                    
                    jo = new JSONObject(AntMemberRpcCall.pushDailyQuizAnswer(behaviorId, bizDate, answerId, questionId, answerType));
                    
                    if (MessageUtil.checkResultCode(TAG, jo)) {
                        Log.other("攒芝麻分🎖️[视频问答提交成功]");
                    }
                }
                
                // 芭芭农场施肥
                if ("babanongchang_7d".equals(behaviorId) && "wait_doing".equals(status)) {
                    
                    // 获取WUA
                    String wua = new AntOrchard().getWua();
                    String source = "DNHZ_NC_zhimajingnangSF";
                    
                    JSONObject spreadManureData = new JSONObject(AntOrchardRpcCall.orchardSpreadManure("main", false, wua));
                    
                    if (!"100".equals(spreadManureData.optString("resultCode"))) {
                        continue;
                    }
                    
                    String taobaoDataStr = spreadManureData.optString("taobaoData", "");
                    if (taobaoDataStr.isEmpty()) {
                        continue;
                    }
                    
                    JSONObject spreadTaobaoData = new JSONObject(taobaoDataStr);
                    
                    JSONObject currentStage = spreadTaobaoData.optJSONObject("currentStage");
                    if (currentStage == null) {
                        Log.error(TAG + "GrowthGuideTasks" + "芭芭农场[缺少currentStage]");
                        continue;
                    }
                    
                    String stageText = currentStage.optString("stageText", "");
                    JSONObject statistics = spreadTaobaoData.optJSONObject("statistics");
                    int dailyAppWateringCount = statistics == null ? 0 : statistics.optInt("dailyAppWateringCount", 0);
                    
                    Log.farm("芭芭农场🌳施肥" + dailyAppWateringCount + "次[" + stageText + "]");
                    Log.other("攒芝麻分🎖️芭芭农场施肥[" + title + "]已施肥" + dailyAppWateringCount + "次");
                    
                }
            }
        }
        catch (Throwable e) {
            Log.printStackTrace(TAG + ".handleGrowthGuideTasks", e);
        }
    }

    
    public static void queryAndCollect() {
        try {
            // 1. 查询进度球状态
            String queryResp = AntMemberRpcCall.queryScoreProgress();
            if (queryResp == null || queryResp.isEmpty()) {
                return;
            }
            
            JSONObject json = new JSONObject(queryResp);
            
            // 检查 success
            if (!MessageUtil.checkSuccess(TAG, json)) {
                return;
            }
            
            JSONObject totalWait = json.optJSONObject("totalWaitProcessVO");
            if (totalWait == null) {
                return;
            }
            
            JSONArray idList = totalWait.optJSONArray("totalProgressIdList");
            if (idList == null || idList.length() == 0) {
                return;
            }
            
            // 直接传 JSONArray
            String collectResp = AntMemberRpcCall.collectProgressBall(idList);
            if (collectResp == null) {
                return;
            }
            
            JSONObject collectJson = new JSONObject(collectResp);
            int collectedAccelerateProgress = collectJson.optInt("collectedAccelerateProgress", -1);
            int currentAccelerateValue = collectJson.optInt("currentAccelerateValue", 0);
            int totalAccelerateProgress = collectJson.optInt("totalAccelerateProgress", 0);
            Log.other("攒芝麻分🎁领取#本次加速进度:" + collectedAccelerateProgress + "(总" + totalAccelerateProgress + "%)加速倍率:" + currentAccelerateValue);
        }
        catch (JSONException e) {
            Log.printStackTrace(TAG + "queryAndCollect JSON err", e);
        }
        catch (Exception e) {
            Log.printStackTrace(TAG + "queryAndCollect err", e);
        }
    }
    
    /**
     * 收取黄金票
     */
    private void goldBillCollect(String signInfo) {
        try {
            String str = AntMemberRpcCall.goldBillCollect(signInfo);
            JSONObject jsonObject = new JSONObject(str);
            if (!jsonObject.optBoolean("success")) {
                Log.i(TAG + ".goldBillCollect.goldBillCollect", jsonObject.optString("resultDesc"));
                return;
            }
            JSONObject object = jsonObject.getJSONObject("result");
            JSONArray jsonArray = object.getJSONArray("collectedList");
            int length = jsonArray.length();
            if (length == 0) {
                return;
            }
            for (int i = 0; i < length; i++) {
                Log.other("黄金票🎫[" + jsonArray.getString(i) + "]");
            }
            Log.other("黄金票🏦本次总共获得[" + JsonUtil.getValueByPath(object, "collectedCamp.amount") + "]");
        }
        catch (Throwable th) {
            Log.err(TAG, "signIn err:", th);
        }
    }
    //游戏中心任务
    
    /**
     * 批量领取玩乐豆
     */
    public static void batchReceivePointBall() {
        try {
            JSONObject jsonObject = new JSONObject(AntMemberRpcCall.batchReceivePointBall());
            if (MessageUtil.checkSuccess(TAG, jsonObject)) {
                JSONObject dataObj = jsonObject.getJSONObject("data");
                String totalAmount = dataObj.getString("totalAmount");
                Log.other("游戏中心🎮批量领取#获得[" + totalAmount + "玩乐豆]");
            }
        }
        catch (Throwable t) {
            Log.err(TAG, "batchReceivePointBall err:", t);
        }
    }
    
    /**
     * 每日签到
     *
     * @return 签到是否成功
     */
    public static boolean dailySignIn() {
        try {
            JSONObject jsonObject = new JSONObject(AntMemberRpcCall.continueSignIn());
            if (MessageUtil.checkSuccess(TAG, jsonObject)) {
                JSONObject toastModule = jsonObject.getJSONObject("data").getJSONObject("autoSignInToastModule");
                String desc = toastModule.getString("desc");
                String beanNum = desc.substring(desc.indexOf("玩乐豆+") + 4);
                Log.other("游戏中心🎮每日签到#获得[" + beanNum + "玩乐豆]");
                return true;
            }
        }
        catch (Throwable t) {
            Log.err(TAG, "continueSignIn err:", t);
        }
        return false;
    }
    
    /**
     * 处理单个任务
     *
     * @param taskObj 任务JSON对象
     */
    public void processTask(JSONObject taskObj) {
        try {
            String actionType = taskObj.optString("actionType");
            String taskId = taskObj.getString("taskId");
            String subTitle = taskObj.getString("subTitle");
            String taskStatus = taskObj.getString("taskStatus");
            int prizeAmount = taskObj.optInt("prizeAmount", 0);

            //黑名单任务跳过
            if (AntMemberTaskList.getValue().contains(subTitle)) {
                return;
            }
            // 底线：交易/支付类任务一律不申报、一次即永久拉黑（不进"满 N 天解禁重试"生命周期）。
            // 本调用点的 TaskAttemptPolicy.Site 未带 bizKey/listField，handle 顶部那条通用判定到不了这里，
            // 故在此显式拦；bizKey 取值与 attemptDoTask 伪申报时一致。
            String txBizKey = taskObj.optString("bizKey", "").trim();
            if (txBizKey.isEmpty()) {
                txBizKey = taskId;
            }
            if (TaskAlternative.isTransactionTask(txBizKey)) {
                MessageUtil.MarkTaskBlackListPermanent("AntMember", "AntMemberTaskList", "会员任务", subTitle);
                Log.other("游戏中心⏭️交易/履约类[" + subTitle + "]#不申报，已永久拉黑");
                return;
            }
            // 任务未完成且需要报名（needSignUp 可能缺字段，用 optBoolean 避免整条任务被异常打断）
            if ("NOT_DONE".equals(taskStatus) && taskObj.optBoolean("needSignUp", false)) {
                JSONObject jsonObject = new JSONObject(AntMemberRpcCall.doTaskSignup(taskId));
                if (!MessageUtil.checkSuccess(TAG, jsonObject)) {
                    //检查并标记黑名单任务
                    MessageUtil.checkResultCodeAndMarkTaskBlackList("AntMemberTaskList", subTitle, jsonObject);
                    return;
                }
            }

            // 各类任务都尝试一次；做不了的当天只试一次（见 TaskAttemptPolicy）
            // 完成与否一律以任务列表为准（探针 probeMemberStatus 复核），响应不可信；
            // 兜底后的核对交给本模块的 verifyPendingTasks，故 listField 传 null（黑名单由 verify 管）
            TaskAttemptPolicy.handle("member::game::" + taskId, subTitle, null,
                    () -> attemptDoTask(taskObj, taskId, subTitle, actionType, prizeAmount), Log::other,
                    new TaskAttemptPolicy.Site(null, "游戏中心", null, taskObj.optString("sceneCode", "").trim(),
                            (k) -> probeMemberStatus(taskId))
                            // 场景码取任务自带（会员各入口不同），不能用庄园的
                            .withScene(taskObj.optString("sceneCode", "").trim()));
        }
        catch (Throwable t) {
            Log.err(TAG, "doTask err:", t);
        }
    }

    /** 游戏中心任务上报：doTaskSend 常被 400000040 拒绝，改用兜底方案；做不了的不写任务黑名单 */
    private Outcome attemptDoTask(JSONObject taskObj, String taskId, String subTitle, String actionType, int prizeAmount) {
        try {
            JSONObject doTaskjo = new JSONObject(AntMemberRpcCall.doTaskSend(taskId));
            if (MessageUtil.checkSuccess(TAG, doTaskjo)) {
                Log.other("游戏中心🎮完成任务[" + subTitle + "]#待领[" + prizeAmount + "玩乐豆]");
                return Outcome.DONE;
            }
            if (MessageUtil.isRetryable(doTaskjo) || MessageUtil.isServerBusy(doTaskjo)) {
                return Outcome.RETRY;
            }
            // 另一种实现方案（见 TaskAlternative）；version 传本模块原值。
            // bizKey 优先取任务自带的：游戏中心任务流的 bizKey/gameId 与 v3 的 taskId 不是一回事
            String sceneCode = taskObj.optString("sceneCode", "").trim();
            // 本模块自行伪申报并登记同轮核对（verifyPendingTasks），故返回 FORGED 而不是交给通用类
            if (TaskAlternative.hit(doTaskjo, sceneCode)) {
                String bizKey = taskObj.optString("bizKey", "").trim();
                if (bizKey.isEmpty()) {
                    bizKey = taskId;
                }
                // 场景码也用任务自带的（原先走兜底默认的庄园，属跨模组冒用）
                TaskAlternative.trigger(pendingVerifyTasks, taskId, subTitle, bizKey, sceneCode,
                        AntMemberRpcCall.DO_FARM_TASK_VERSION, sceneCode, "游戏中心", msg -> Log.other(msg));
                return Outcome.FORGED;
            }
            Log.other("游戏中心⚠️未完成[" + subTitle + "]");
            //检查并标记黑名单任务
            MessageUtil.checkResultCodeAndMarkTaskBlackList("AntMemberTaskList", subTitle, doTaskjo);
            return Outcome.UNABLE;
        } catch (Throwable t) {
            Log.err(TAG, "doTaskSend err:", t);
        }
        return Outcome.RETRY;
    }

    /** 列表状态探针：重拉游戏中心任务列表，按 taskId 匹配；仅 NOT_DONE 视为未完成（消失即已完成）。 */
    private static TaskAttemptPolicy.ProbeResult probeMemberStatus(String taskId) {
        // 结构为 data.taskModuleList[].taskList[]；用模块数组作"列表"，statusOf 里再向下找任务
        return TaskAttemptPolicy.probeByNestedList(TAG, AntMemberRpcCall::queryModularTaskList,
                jo -> true,
                jo -> {
                    JSONObject data = jo.optJSONObject("data");
                    return data == null ? null : data.optJSONArray("taskModuleList");
                },
                module -> {
                    JSONArray tasks = module.optJSONArray("taskList");
                    if (tasks == null) {
                        return null;
                    }
                    for (int j = 0; j < tasks.length(); j++) {
                        JSONObject task = tasks.optJSONObject(j);
                        if (task == null || !taskId.equals(task.optString("taskId", "").trim())) {
                            continue;
                        }
                        String status = task.optString("taskStatus", "").trim();
                        // 状态词与通用映射不同，这里显式给出
                        if ("NOT_DONE".equals(status)) {
                            return "TODO";
                        }
                        if ("RECEIVED".equals(status)) {
                            return "RECEIVED";
                        }
                        return "FINISHED";
                    }
                    return null;
                });
    }

    /**
     * 核对「已触发但响应不可信」的游戏中心任务：等几秒后重拉任务列表，**仍为 NOT_DONE** 的才计入自动拉黑。
     * <p>为什么以列表为准：{@code doFarmTask} 会回 102「服务器正在开小差」等错码但任务其实已生效，
     * 服务端是异步推进状态的，只有列表里的 {@code taskStatus} 才是最终判据。
     */
    private void verifyPendingTasks() {
        TaskAlternative.verify(pendingVerifyTasks, VERIFY_CFG, () -> {
            Set<String> notDone = new LinkedHashSet<>();
            collectNotDoneIds(AntMemberRpcCall.queryModularTaskList(), notDone);
            return notDone;
        });
    }

    /**
     * 从任务列表响应里收集 {@code taskStatus=NOT_DONE} 的 taskId。
     * <p>两套列表结构不同（v3 {@code data.taskModuleList[].taskList[]}、
     * v4 {@code data.gameTaskModule.gameTaskList[]}），这里都解析一遍，避免漏判导致误拉黑。
     */
    private static void collectNotDoneIds(String response, Set<String> out) {
        try {
            JSONObject data = new JSONObject(response).optJSONObject("data");
            if (data == null) {
                return;
            }
            JSONArray modules = data.optJSONArray("taskModuleList");
            if (modules != null) {
                for (int i = 0; i < modules.length(); i++) {
                    JSONObject module = modules.optJSONObject(i);
                    collectNotDoneFromArray(module == null ? null : module.optJSONArray("taskList"), out);
                }
            }
            JSONObject gameTaskModule = data.optJSONObject("gameTaskModule");
            if (gameTaskModule != null) {
                collectNotDoneFromArray(gameTaskModule.optJSONArray("gameTaskList"), out);
            }
        } catch (Throwable t) {
            Log.err(TAG, "collectNotDoneIds err:", t);
        }
    }

    private static void collectNotDoneFromArray(JSONArray tasks, Set<String> out) {
        if (tasks == null) {
            return;
        }
        for (int i = 0; i < tasks.length(); i++) {
            JSONObject task = tasks.optJSONObject(i);
            if (task == null || !"NOT_DONE".equals(task.optString("taskStatus", "").trim())) {
                continue;
            }
            String taskId = task.optString("taskId", "").trim();
            if (!taskId.isEmpty()) {
                out.add(taskId);
            }
        }
    }
    
    /**
     * 查询并处理任务列表
     */
    public void queryAndProcessTaskList() {
        try {
            JSONObject jsonObject = new JSONObject(AntMemberRpcCall.queryModularTaskList());
            if (!MessageUtil.checkSuccess(TAG, jsonObject)) {
                return;
            }
            if (!jsonObject.has("data")) {
                return;
            }
            JSONArray taskModuleList = jsonObject.getJSONObject("data").optJSONArray("taskModuleList");
            if (taskModuleList == null) {
                // 活动下线/接口降级时不再抛 JSONException 中断整轮会员任务
                Log.i(TAG, "queryModularTaskList: 无 taskModuleList，跳过本轮");
                return;
            }
            for (int i = 0; i < taskModuleList.length(); i++) {
                JSONObject moduleObj = taskModuleList.getJSONObject(i);
                JSONArray taskList = moduleObj.optJSONArray("taskList");
                if (taskList == null) {
                    continue;
                }
                for (int j = 0; j < taskList.length(); j++) {
                    processTask(taskList.getJSONObject(j));
                }
            }
            // 核对本轮 doFarmTask 的结果（响应不可信，以任务列表为准）
            verifyPendingTasks();
        }
        catch (Throwable t) {
            Log.err(TAG, "queryModularTaskList err:", t);
        }
    }
    
    /**
     * 游戏中心首页「试玩任意一个游戏xx秒，得xx积分」浮球时长任务：不真等倒计时也不刷动作码，
     * 提交服务端下发的签名参数后回读首页确认任务项消失或更换，才按服务端下发积分数记结果。
     * <p>挂在已有「游戏中心」开关下；黑名单只按任务标题拦截本条积分试玩。
     */
    private void handleGameCenterBrowseTask() {
        boolean candidateChanged = false;
        try {
            AntMemberTaskListMap.load();
            for (int round = 0; round < 3; round++) {
                JSONObject homeJo = new JSONObject(AntMemberRpcCall.gameCenterHomePage());
                if (!MessageUtil.checkSuccess(TAG, homeJo)) {
                    Log.i(TAG, "游戏中心首页查询失败，积分试玩任务留待下轮");
                    return;
                }
                JSONObject data = homeJo.optJSONObject("data");
                JSONObject bvo = data == null ? null : data.optJSONObject("browseTaskVO");
                if (bvo == null) {
                    return;
                }
                String ext = bvo.optString("sceneExtInfo", "").trim();
                String taskId = bvo.optString("taskId", "").trim();
                String title = bvo.optString("taskTitle", "试玩得积分").trim();
                if (ext.isEmpty()) {
                    return;
                }
                if (AntMemberTaskListMap.get(title) == null) {
                    AntMemberTaskListMap.add(title, title);
                    candidateChanged = true;
                }
                if (AntMemberTaskList.getValue().contains(title) || TaskAlternative.isTransactionTask(title)) {
                    Log.i(TAG, "游戏中心积分试玩[" + title + "]按黑名单或交易规则跳过");
                    return;
                }
                String flag = "member::gcBrowseTask::" + (taskId.isEmpty() ? title : taskId);
                if (Status.hasFlagToday(flag)) {
                    return;
                }
                int amount = 0;
                try {
                    amount = new JSONObject(ext).optInt("amount", 0);
                } catch (Throwable ignored) {
                }
                JSONObject subJo = new JSONObject(AntMemberRpcCall.completeGameCenterBrowseTask(
                        data.optString("sceneId", "xlyy_WJCNJT"), ext));
                if (!MessageUtil.checkSuccess(TAG, subJo)) {
                    Log.i(TAG, "游戏中心积分试玩提交未成功[" + title + "]，下轮再试");
                    return;
                }
                Status.flagToday(flag);
                TimeUtil.sleep(1500);
                // 回读首页确认该签名任务项已消失或更换
                JSONObject checkJo = new JSONObject(AntMemberRpcCall.gameCenterHomePage());
                boolean confirmed = false;
                if (MessageUtil.checkSuccess(TAG, checkJo)) {
                    JSONObject checkData = checkJo.optJSONObject("data");
                    JSONObject cur = checkData == null ? null : checkData.optJSONObject("browseTaskVO");
                    if (cur == null) {
                        confirmed = true;
                    } else {
                        String curExt = cur.optString("sceneExtInfo", "");
                        String curId = cur.optString("taskId", "");
                        confirmed = (!curExt.isEmpty() && !curExt.equals(ext))
                                || (!taskId.isEmpty() && !curId.isEmpty() && !curId.equals(taskId));
                    }
                }
                if (!confirmed) {
                    Log.other("会员游戏中心⚠️未完成[" + title + "]，本次未确认完成");
                    return;
                }
                if (amount > 0) {
                    Log.other("会员游戏中心🎖️完成[" + title + "]#获得[" + amount + "积分]");
                } else {
                    Log.other("会员游戏中心🎖️完成[" + title + "]");
                }
                TimeUtil.sleep(800);
            }
        } catch (Throwable t) {
            Log.err(TAG, "handleGameCenterBrowseTask err:", t);
        } finally {
            if (candidateChanged) {
                AntMemberTaskListMap.save();
            }
        }
    }

    /**
     * 游戏中心宝箱开启：一次批量开全部待开宝箱可能出现部分失败，需循环回读直至全部开启；
     * 宝箱当日 23:59:59 失效，即使已达 30 个获取上限也必须把未开的开掉。
     */
    public void gameCenterTaskPrize() {
        try {
            int openedTotal = 0, prevNeedCnt = -1, stuckRounds = 0;
            boolean remain = false, attempted = false;
            for (int pass = 0; pass < 6; pass++) {
                JSONObject homeJo = new JSONObject(AntMemberRpcCall.gameCenterHomePage());
                if (!MessageUtil.checkSuccess(TAG, homeJo)) {
                    Log.i(TAG, "游戏中心首页查询失败，宝箱留待下轮开启");
                    return;
                }
                JSONObject homeData = homeJo.optJSONObject("data");
                JSONObject taskModule = homeData == null ? null : homeData.optJSONObject("taskModule");
                if (taskModule == null) {
                    return;
                }
                int beforeCnt = taskModule.optInt("needReceiveTaskCertCnt", 0);
                boolean needReceive = homeData.has("taskPrizePopup") || taskModule.optBoolean("needReceive", false)
                        || beforeCnt > 0;
                if (prevNeedCnt >= 0) {
                    int delta = prevNeedCnt - beforeCnt;
                    if (delta > 0) {
                        openedTotal += delta;
                        stuckRounds = 0;
                    } else if (needReceive) {
                        stuckRounds++;
                    }
                }
                prevNeedCnt = beforeCnt;
                if (!needReceive) {
                    remain = false;
                    break;
                }
                remain = true;
                if (pass >= 2 && stuckRounds >= 2) {
                    break;
                }
                attempted = true;
                JSONObject receiveJo = new JSONObject(AntMemberRpcCall.batchReceiveTaskPrize());
                if (!MessageUtil.checkSuccess(TAG, receiveJo)) {
                    Log.i(TAG, "游戏中心宝箱批量开启本次未成功，准备重试");
                }
                TimeUtil.sleep(1500);
            }
            if (remain && prevNeedCnt >= 0) {
                // 循环耗尽时再回读一次，拿最新剩余待开数修正开启个数
                JSONObject endJo = new JSONObject(AntMemberRpcCall.gameCenterHomePage());
                if (MessageUtil.checkSuccess(TAG, endJo)) {
                    JSONObject data = endJo.optJSONObject("data");
                    JSONObject tm = data == null ? null : data.optJSONObject("taskModule");
                    if (tm != null) {
                        int endCnt = tm.optInt("needReceiveTaskCertCnt", 0);
                        if (prevNeedCnt > endCnt) {
                            openedTotal += (prevNeedCnt - endCnt);
                        }
                        remain = data.has("taskPrizePopup") || tm.optBoolean("needReceive", false) || endCnt > 0;
                    }
                }
            }
            if (openedTotal > 0) {
                Log.other("游戏中心🎁开启宝箱[" + openedTotal + "个]" + (remain ? "，部分暂未开启" : ""));
            } else if (remain && attempted) {
                Log.other("游戏中心⚠️未完成宝箱开启，本次暂未开启");
            }
        } catch (Throwable t) {
            Log.err(TAG, "gameCenterTaskPrize err:", t);
        }
    }

    private static final String GC_WAR_SCENE = "xlyy_WJCNJT";
    private static final String GC_WAR_SOURCE = "zfbhy_mc_xhtwte45";

    /**
     * 游戏中心战令宝箱任务：只处理主阶梯中的 GAME_ACTION（充值 GAME_PAY 一律不做）。
     * 必须先上报本场景游玩会话再逐次发厂商动作码（缺会话会卡末格），每次间隔后回读组件进度确认推进与完成；
     * 满每日宝箱上限即停推进（规则满额后继续做无收益），推进超时预算保护会员主流程。
     */
    private void handleGameCenterWarOrderTasks() {
        try {
            if (gameCenterChestLimitReached()) {
                Log.i(TAG, "游戏中心宝箱已达今日上限，跳过战令任务推进");
                return;
            }
            List<JSONObject> candidates = collectGameCenterWarCandidates();
            if (candidates.isEmpty()) {
                Log.i(TAG, "游戏中心本轮未取到带宝箱战令的候选游戏");
                return;
            }
            // 已收录厂商映射的游戏排前，确保最快推进已验证可达满宝箱的游戏
            List<JSONObject> ordered = new ArrayList<>();
            for (JSONObject c : candidates) {
                if (GameTask.matchAppId(c.optString("appId")) != null) {
                    ordered.add(c);
                }
            }
            for (JSONObject c : candidates) {
                if (GameTask.matchAppId(c.optString("appId")) == null) {
                    ordered.add(c);
                }
            }

            long deadline = System.currentTimeMillis() + 4 * 60_000L;
            Set<String> loggedDone = new HashSet<>();
            Set<String> blackSet = AntMemberTaskList.getValue();

            for (JSONObject cand : ordered) {
                if (Thread.currentThread().isInterrupted() || System.currentTimeMillis() >= deadline) {
                    break;
                }
                if (gameCenterChestLimitReached()) {
                    Log.i(TAG, "游戏中心宝箱已达今日获取上限，停止推进战令任务");
                    break;
                }
                String appId = cand.optString("appId", "");
                String gameName = cand.optString("name", appId);
                if (appId.isEmpty() || Status.hasFlagToday("member::gcWoNoVendor::" + appId)) {
                    continue;
                }
                if (blackSet != null && blackSet.contains(gameName)) {
                    Log.i(TAG, "游戏中心战令游戏[" + gameName + "]按黑名单跳过");
                    continue;
                }
                JSONArray mainTasks = queryGameCenterMainTasks(appId);
                if (mainTasks == null || mainTasks.length() == 0) {
                    continue;
                }

                LinkedHashMap<String, List<JSONObject>> groups = new LinkedHashMap<>();
                Map<String, String> rewardByTaskId = new LinkedHashMap<>();
                for (int i = 0; i < mainTasks.length(); i++) {
                    JSONObject t = mainTasks.optJSONObject(i);
                    if (t == null || !"GAME_ACTION".equals(t.optString("taskType"))) {
                        continue;
                    }
                    String tName = t.optString("taskName", "");
                    String tDesc = t.optString("taskDesc", "");
                    if (tName.contains("充值") || tName.contains("支付") || tDesc.contains("充值")) {
                        continue;
                    }
                    if (blackSet != null && blackSet.contains(gameName + "·" + tName)) {
                        continue;
                    }
                    String taskId = t.optString("taskId", "");
                    int hash = taskId.indexOf('#');
                    String baseAction = hash > 0 ? taskId.substring(0, hash) : taskId;
                    if (baseAction.isEmpty()) {
                        continue;
                    }
                    List<JSONObject> list = groups.get(baseAction);
                    if (list == null) {
                        list = new ArrayList<>();
                        groups.put(baseAction, list);
                    }
                    list.add(t);
                    rewardByTaskId.put(taskId, formatGameCenterWarReward(t));
                }
                if (groups.isEmpty()) {
                    continue;
                }

                claimGameCenterUnreceivedPrizes(appId, mainTasks);

                boolean stopAll = false;
                boolean earnedAny = false;
                for (Map.Entry<String, List<JSONObject>> entry : groups.entrySet()) {
                    if (Thread.currentThread().isInterrupted() || System.currentTimeMillis() >= deadline - 15_000L) {
                        stopAll = true;
                        break;
                    }
                    if (gameCenterChestLimitReached()) {
                        Log.i(TAG, "游戏中心宝箱已达今日获取上限，停止推进战令任务");
                        stopAll = true;
                        break;
                    }
                    String baseAction = entry.getKey();
                    if (Status.hasFlagToday("member::gcWoStall::" + appId + "::" + baseAction)) {
                        continue;
                    }
                    List<JSONObject> groupTasks = entry.getValue();
                    if (isGameCenterGroupDone(groupTasks)) {
                        continue;
                    }

                    GameTask game = GameTask.matchAppId(appId);
                    if (game == null) {
                        game = GameTask.resolveAny(appId, GC_WAR_SCENE, baseAction, gameName);
                        if (game == null) {
                            // 首次取码依赖容器桥接写回，稍等重试一次再放弃
                            TimeUtil.sleep(3000);
                            game = GameTask.resolveAny(appId, GC_WAR_SCENE, baseAction, gameName);
                        }
                        if (game == null) {
                            Status.flagToday("member::gcWoNoVendor::" + appId);
                            Log.i(TAG, "游戏中心⏭️[" + gameName + "]未识别可代报厂商协议，本轮跳过");
                            break;
                        }
                    }

                    int targetMax = 1;
                    for (JSONObject t : groupTasks) {
                        JSONObject pv = t.optJSONObject("taskProgressVO");
                        int total = pv == null ? 1 : pv.optInt("totalProgress", 1);
                        if (total > targetMax) {
                            targetMax = total;
                        }
                    }
                    GameEventReporter.reportScenePlaySession(appId, GC_WAR_SCENE, GC_WAR_SOURCE, game.getVersion());

                    int maxIter = Math.min(targetMax + 8, 40);
                    int lastCur = -1, stall = 0;
                    boolean groupDone = false;
                    for (int iter = 0; iter < maxIter; iter++) {
                        if (Thread.currentThread().isInterrupted() || System.currentTimeMillis() >= deadline) {
                            stopAll = true;
                            break;
                        }
                        if (iter % 4 == 3 && gameCenterChestLimitReached()) {
                            Log.i(TAG, "游戏中心宝箱已达今日获取上限，停止推进战令任务");
                            stopAll = true;
                            break;
                        }
                        GameTask.reportSingleAction(game, GC_WAR_SCENE, baseAction);
                        TimeUtil.sleep(3500);

                        JSONArray freshAll = queryGameCenterMainTasks(appId);
                        if (freshAll == null) {
                            continue;
                        }
                        mainTasks = freshAll;
                        List<JSONObject> freshGroup = new ArrayList<>();
                        for (int j = 0; j < freshAll.length(); j++) {
                            JSONObject tj = freshAll.optJSONObject(j);
                            if (tj == null || !"GAME_ACTION".equals(tj.optString("taskType"))) {
                                continue;
                            }
                            String tid = tj.optString("taskId", "");
                            int hi = tid.indexOf('#');
                            String bAct = hi > 0 ? tid.substring(0, hi) : tid;
                            if (baseAction.equals(bAct)) {
                                freshGroup.add(tj);
                            }
                        }
                        int maxCur = 0;
                        for (JSONObject tj : freshGroup) {
                            JSONObject pv = tj.optJSONObject("taskProgressVO");
                            int cur = pv == null ? 0 : pv.optInt("currentProgress", 0);
                            if (cur > maxCur) {
                                maxCur = cur;
                            }
                            if (isGameCenterTaskDone(tj) && loggedDone.add(appId + "::" + tj.optString("taskId"))) {
                                logGameCenterWarTaskDone(gameName, tj, rewardByTaskId.get(tj.optString("taskId", "")));
                                earnedAny = true;
                            }
                        }
                        if (isGameCenterGroupDone(freshGroup)) {
                            groupDone = true;
                            break;
                        }
                        if (maxCur > lastCur) {
                            lastCur = maxCur;
                            stall = 0;
                        } else {
                            stall++;
                            // 会话失效或动作未被接收时会原地踏步，补一次游玩会话再观察
                            if (stall == 3) {
                                GameEventReporter.reportScenePlaySession(appId, GC_WAR_SCENE, GC_WAR_SOURCE, game.getVersion());
                                TimeUtil.sleep(1000);
                            } else if (stall >= 6) {
                                Status.flagToday("member::gcWoStall::" + appId + "::" + baseAction);
                                Log.i(TAG, "游戏中心⏭️[" + gameName + "]动作多次上报进度未推进，今日暂停该动作");
                                break;
                            }
                        }
                    }
                    if (groupDone) {
                        // 组完成后立即回读首页宝箱数，若已满上限后续组不再跑
                        if (gameCenterChestLimitReached()) {
                            Log.i(TAG, "游戏中心宝箱已达今日获取上限，停止推进战令任务");
                            stopAll = true;
                            break;
                        }
                    }
                    TimeUtil.sleep(600);
                }

                claimGameCenterUnreceivedPrizes(appId, mainTasks);
                if (earnedAny) {
                    gameCenterTaskPrize();
                }
                if (stopAll) {
                    break;
                }
            }
        } catch (Throwable t) {
            Log.err(TAG, "handleGameCenterWarOrderTasks err:", t);
        }
    }

    private boolean gameCenterChestLimitReached() {
        try {
            JSONObject homeJo = new JSONObject(AntMemberRpcCall.gameCenterHomePage());
            if (!MessageUtil.checkSuccess(TAG, homeJo)) {
                return false;
            }
            JSONObject data = homeJo.optJSONObject("data");
            JSONObject tm = data == null ? null : data.optJSONObject("taskModule");
            if (tm == null) {
                return false;
            }
            int upper = tm.optInt("dailyTaskCertCntUpperLimit", GAME_CENTER_CERT_LIMIT);
            if (upper <= 0) {
                upper = GAME_CENTER_CERT_LIMIT;
            }
            return tm.optBoolean("reachTaskCertLimit", false)
                    || tm.optInt("dailyTaskCertCnt", 0) >= upper;
        } catch (Throwable t) {
            Log.i(TAG, "游戏中心宝箱上限查询异常:" + t);
            return false;
        }
    }

    private List<JSONObject> collectGameCenterWarCandidates() {
        List<JSONObject> list = new ArrayList<>();
        Set<String> seenApp = new HashSet<>();
        Set<String> seenFilterId = new HashSet<>();
        JSONArray filterIds = new JSONArray();
        try {
            JSONObject recJo = new JSONObject(AntMemberRpcCall.gameCenterRecommendGames());
            JSONObject recData = MessageUtil.checkSuccess(TAG, recJo) ? recJo.optJSONObject("data") : null;
            JSONObject todayVo = recData == null ? null : recData.optJSONObject("todayRecommendVO");
            JSONArray todayList = todayVo == null ? null : todayVo.optJSONArray("gameList");
            if (todayList != null) {
                for (int i = 0; i < todayList.length(); i++) {
                    JSONObject g = todayList.optJSONObject(i);
                    if (g == null) {
                        continue;
                    }
                    String gid = g.optString("gameId", "");
                    if (!gid.isEmpty() && seenFilterId.add(gid)) {
                        filterIds.put(gid);
                    }
                    if (g.optBoolean("needDisplayTag", false)) {
                        addWarCandidate(list, seenApp, g.optString("appId"), gid, g.optString("gameName", ""));
                    }
                }
            }
            JSONObject recentVo = recData == null ? null : recData.optJSONObject("recentPlayGameVO");
            JSONArray recentList = recentVo == null ? null : recentVo.optJSONArray("gameList");
            if (recentList != null) {
                for (int i = 0; i < recentList.length(); i++) {
                    JSONObject g = recentList.optJSONObject(i);
                    if (g != null && g.optBoolean("needDisplayTag", false)) {
                        addWarCandidate(list, seenApp, g.optString("appId"), g.optString("gameId", ""), g.optString("gameName", ""));
                    }
                }
            }
        } catch (Throwable t) {
            Log.i(TAG, "游戏中心推荐游戏读取异常:" + t);
        }

        for (int page = 0; page < 3; page++) {
            try {
                JSONObject feedJo = new JSONObject(AntMemberRpcCall.gameCenterGameFeedsTask(page, filterIds.toString()));
                if (!MessageUtil.checkSuccess(TAG, feedJo)) {
                    break;
                }
                JSONObject data = feedJo.optJSONObject("data");
                JSONArray feeds = data == null ? null : data.optJSONArray("feedsList");
                if (feeds == null || feeds.length() == 0) {
                    break;
                }
                for (int i = 0; i < feeds.length(); i++) {
                    JSONObject f = feeds.optJSONObject(i);
                    if (f == null) {
                        continue;
                    }
                    String gid = f.optString("gameId", "");
                    if (!gid.isEmpty() && seenFilterId.add(gid)) {
                        filterIds.put(gid);
                    }
                    String tag = f.optString("taskTagText", "");
                    String taskDesc = f.optString("taskDesc", "");
                    if ("玩游戏得".equals(tag) && !taskDesc.contains("充值")) {
                        addWarCandidate(list, seenApp, f.optString("appId"), gid, f.optString("mainTitle", ""));
                    }
                }
                if (data == null || !data.optBoolean("haveNextPage", false)) {
                    break;
                }
                TimeUtil.sleep(400);
            } catch (Throwable t) {
                Log.i(TAG, "游戏中心游戏流读取异常:" + t);
                break;
            }
        }
        return list;
    }

    private static void addWarCandidate(List<JSONObject> list, Set<String> seenApp, String appId, String gameId, String name) {
        if (appId == null || appId.length() < 12 || !seenApp.add(appId)) {
            return;
        }
        try {
            JSONObject o = new JSONObject();
            o.put("appId", appId);
            o.put("gameId", gameId == null ? "" : gameId);
            o.put("name", name == null || name.isEmpty() ? appId : name);
            list.add(o);
        } catch (Throwable ignored) {
        }
    }

    private JSONArray queryGameCenterMainTasks(String appId) {
        try {
            JSONObject jo = new JSONObject(AntMemberRpcCall.queryGameCenterComponent(appId));
            if (!MessageUtil.checkSuccess(TAG, jo)) {
                return null;
            }
            JSONObject data = jo.optJSONObject("data");
            JSONObject vo = data == null ? null : data.optJSONObject("externalGameCenterTaskComponentVO");
            return vo == null ? null : vo.optJSONArray("mainTaskList");
        } catch (Throwable t) {
            Log.i(TAG, "游戏中心战令面板查询异常:" + t);
            return null;
        }
    }

    private static boolean isGameCenterTaskDone(JSONObject t) {
        String st = t.optString("taskStatus", "");
        if ("COMPLETED".equals(st) || "RECEIVED".equals(st)) {
            return true;
        }
        JSONObject pv = t.optJSONObject("taskProgressVO");
        if (pv == null) {
            return false;
        }
        int total = pv.optInt("totalProgress", 0);
        return total > 0 && pv.optInt("currentProgress", 0) >= total;
    }

    private static boolean isGameCenterGroupDone(List<JSONObject> group) {
        if (group == null || group.isEmpty()) {
            return true;
        }
        for (JSONObject t : group) {
            if (!isGameCenterTaskDone(t)) {
                return false;
            }
        }
        return true;
    }

    /** 主任务奖励多数完成即自动发放（receivedPrize 直接为 true），仅对已完成但未发放成功的奖品手动补领 */
    private void claimGameCenterUnreceivedPrizes(String appId, JSONArray mainTasks) {
        if (mainTasks == null) {
            return;
        }
        for (int i = 0; i < mainTasks.length(); i++) {
            JSONObject t = mainTasks.optJSONObject(i);
            if (t == null || !"GAME_ACTION".equals(t.optString("taskType"))
                    || !"COMPLETED".equals(t.optString("taskStatus"))) {
                continue;
            }
            JSONArray prizes = t.optJSONArray("fixedPrizeList");
            if (prizes == null) {
                continue;
            }
            String activityId = t.optString("activityId", "");
            int taskIndex = t.optInt("taskIndex", 0);
            if (activityId.isEmpty() || taskIndex <= 0) {
                continue;
            }
            for (int j = 0; j < prizes.length(); j++) {
                JSONObject p = prizes.optJSONObject(j);
                if (p == null || p.optBoolean("receivedPrize", false)
                        || !p.optBoolean("rewardUnLocked", true)) {
                    continue;
                }
                String prizeId = p.optString("prizeId", "");
                if (prizeId.isEmpty()) {
                    continue;
                }
                try {
                    AntMemberRpcCall.receiveGameCenterTaskPrize(activityId, appId, taskIndex, prizeId);
                    TimeUtil.sleep(800);
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private void logGameCenterWarTaskDone(String gameName, JSONObject t, String rewardSnapshot) {
        String reward = rewardSnapshot != null ? rewardSnapshot : formatGameCenterWarReward(t);
        String title = gameName + "-" + t.optString("taskName", t.optString("taskId", ""));
        Log.other("游戏中心🎖️完成[" + title + "]" + (reward.isEmpty() ? "" : "#获得[" + reward + "]"));
    }

    /** 任务完成后服务端会移除奖品数量字段，奖励文案须在推进前按下发值解析 */
    private static String formatGameCenterWarReward(JSONObject t) {
        int boxCnt = 0, pointCnt = 0;
        JSONArray prizes = t.optJSONArray("fixedPrizeList");
        if (prizes != null) {
            for (int i = 0; i < prizes.length(); i++) {
                JSONObject p = prizes.optJSONObject(i);
                if (p == null) {
                    continue;
                }
                String provider = p.optString("prizeProviderType", "");
                String pName = p.optString("prizeName", "");
                int num = parsePrizeNumber(p.optString("prizeAmount", "0"));
                if ("GAME_CERTIFICATE_ASSET".equals(provider) || pName.contains("宝箱")) {
                    boxCnt += num;
                } else if ("PROMO_CAMP".equals(provider) || "积分".equals(pName)) {
                    pointCnt += num;
                }
            }
        }
        String reward = boxCnt > 0 ? boxCnt + "宝箱" : "";
        if (pointCnt > 0) {
            reward = reward.isEmpty() ? pointCnt + "积分" : reward + "+" + pointCnt + "积分";
        }
        return reward;
    }

    private static int parsePrizeNumber(String amount) {
        try {
            String digits = amount.replaceAll("[^0-9]", "");
            return digits.isEmpty() ? 0 : Integer.parseInt(digits);
        } catch (Throwable t) {
            return 0;
        }
    }

    

    /**
     * 查询玩乐豆小球列表，有则领取
     */
    public static void queryPointBallList() {
        try {
            String response = ApplicationHook.requestString("com.alipay.gamecenteruprod.biz.rpc.v3.queryPointBallList", "[{}]");
            JSONObject jsonObject = new JSONObject(response);
            if (MessageUtil.checkSuccess(TAG, jsonObject)) {
                JSONArray pointBallList = jsonObject.optJSONObject("data") == null
                        ? null : jsonObject.getJSONObject("data").optJSONArray("pointBallList");
                if (pointBallList != null && pointBallList.length() > 0) {
                    batchReceivePointBall();
                }
            }
        }
        catch (Throwable t) {
            Log.err(TAG, "queryPointBallList err:", t);
        }
    }

    /**
     * 检查并执行签到
     */
    public static void checkAndDoSignIn() {
        if (Status.hasFlagToday("gameCenterSignIn")) {
            return;
        }
        
        try {
            String str = AntMemberRpcCall.queryPointBallList();
            if (str == null || str.isEmpty()) {
                return;
            }
            JSONObject jsonObject = new JSONObject(str);
            // 风控/异常时响应可能无 data 字段，用 optJSONObject 避免 JSONException
            if (MessageUtil.checkSuccess(TAG, jsonObject)) {
                JSONObject dataObj = jsonObject.optJSONObject("data");
                if (dataObj != null && dataObj.has("signInBallModule")) {
                    JSONObject signInModule = dataObj.optJSONObject("signInBallModule");
                    if (signInModule != null && !signInModule.optBoolean("signInStatus")) {
                        if (dailySignIn()) {
                            Status.flagToday("gameCenterSignIn");
                        }
                    }
                }
            }
        }
        catch (Throwable t) {
            Log.err(TAG, "querySignInBall err:", t);
        }
    }
    
    /*
    private void enableGameCenter() {
        try {
            try {
                String str = AntMemberRpcCall.querySignInBall();
                JSONObject jsonObject = new JSONObject(str);
                if (!jsonObject.optBoolean("success")) {
                    Log.i(TAG + ".signIn.querySignInBall", jsonObject.optString("resultDesc"));
                    return;
                }
                str = JsonUtil.getValueByPath(jsonObject, "data.signInBallModule.signInStatus");
                if (String.valueOf(true).equals(str)) {
                    return;
                }
                str = AntMemberRpcCall.continueSignIn();
                TimeUtil.sleep(300);
                jsonObject = new JSONObject(str);
                if (!jsonObject.optBoolean("success")) {
                    Log.i(TAG + ".signIn.continueSignIn", jsonObject.optString("resultDesc"));
                    return;
                }
                Log.record("游戏中心🎮签到成功");
            }
            catch (Throwable th) {
                Log.err(TAG, "signIn err:", th);
            }
            try {
                String str = AntMemberRpcCall.queryPointBallList();
                JSONObject jsonObject = new JSONObject(str);
                if (!jsonObject.optBoolean("success")) {
                    Log.i(TAG + ".batchReceive.queryPointBallList", jsonObject.optString("resultDesc"));
                    return;
                }
                JSONArray jsonArray = (JSONArray) JsonUtil.getValueByPathObject(jsonObject, "data.pointBallList");
                if (jsonArray == null || jsonArray.length() == 0) {
                    return;
                }
                str = AntMemberRpcCall.batchReceivePointBall();
                TimeUtil.sleep(300);
                jsonObject = new JSONObject(str);
                if (jsonObject.optBoolean("success")) {
                    Log.other("游戏中心🎮全部领取成功[" + JsonUtil.getValueByPath(jsonObject, "data.totalAmount") + "]乐豆");
                }
                else {
                    Log.i(TAG + ".batchReceive.batchReceivePointBall", jsonObject.optString("resultDesc"));
                }
            }
            catch (Throwable th) {
                Log.err(TAG, "batchReceive err:", th);
            }
        }
        catch (Throwable t) {
            Log.printStackTrace(TAG, t);
        }
    }
    */
    private boolean memberPointExchangeBenefit() {
        try {
            AntMemberExchange.fetchDynamicBenefits();
            if (!memberPointExchangeBenefit.getValue()) {
                Log.i(TAG, "会员积分兑换开关已关闭，仅更新权益库");
                return true;
            }
            java.util.Set<String> selectedIds = memberPointExchangeBenefitList.getValue();
            AntMemberExchange.exchangeSelected(selectedIds, 300);
            AntMemberExchange.exchangeCustom(memberPointExchangeCustom.getValue(), 300);
            return true;
        }
        catch (Throwable t) {
            Log.err(TAG, "memberPointExchangeBenefit err:", t);
            return false;
        }
    }
    
    private void collectSesame() {
        try {
            JSONObject jo = new JSONObject(AntMemberRpcCall.queryHome());
            if (!MessageUtil.checkResultCode(TAG, jo)) {
                return;
            }
            JSONObject entrance = jo.getJSONObject("entrance");
            if (!entrance.optBoolean("openApp")) {
                Log.other("芝麻信用💌未开通");
                return;
            }
            
            jo = new JSONObject(AntMemberRpcCall.CreditAccumulateStrategyRpcManager());
            TimeUtil.sleep(300);
            if (!MessageUtil.checkResultCode(TAG, jo)) {
                return;
            }
            if (!jo.has("data")) {
                return;
            }
            JSONObject data = jo.getJSONObject("data");
            if (!data.has("toCompleteVOS")) {
                return;
            }
            JSONArray toCompleteVOS = data.getJSONArray("toCompleteVOS");
            // 本轮已上报的任务（templateId → 标题）及上报前完成度，用于回读校验
            LinkedHashMap<String, String> reported = new LinkedHashMap<>();
            LinkedHashMap<String, Integer> beforeComplete = new LinkedHashMap<>();
            Set<String> countdownTids = new HashSet<>();
            for (int i = 0; i < toCompleteVOS.length(); i++) {
                JSONObject toCompleteVO = toCompleteVOS.getJSONObject(i);
                String taskTitle = toCompleteVO.has("title") ? toCompleteVO.getString("title") : "未知任务";
                //黑名单任务跳过
                if (MemberCreditSesameTaskList.getValue().contains(taskTitle)) {
                    GameTaskCompleter.handle("MemberCreditSesameTaskList", taskTitle,
                            toCompleteVO.optString("desc", toCompleteVO.optString("taskDesc")),
                            toCompleteVO.optString("targetUrl", toCompleteVO.optString("taskJumpUrl")));
                    continue;
                }
                
                boolean finishFlag = toCompleteVO.optBoolean("finishFlag", false);
                String actionText = toCompleteVO.optString("actionText", "");
                
                // 检查任务是否已完成
                if (finishFlag || "已完成".equals(actionText)) {
                    continue;
                }
                
                if (!toCompleteVO.has("templateId")) {
                    continue;
                }
                
                String taskTemplateId = toCompleteVO.getString("templateId");
                if ("COUNT_DOWN".equals(toCompleteVO.optString("taskType", ""))) { countdownTids.add(taskTemplateId); }
                int needCompleteNum = toCompleteVO.has("needCompleteNum") ? toCompleteVO.getInt("needCompleteNum") : 1;
                int completedNum = toCompleteVO.optInt("completedNum", 0);
                // 今日已上报且回读确认状态没推进：不再重复上报（次日再试），避免每轮刷同一批
                if (Status.hasFlagToday("AntMember::sesame::" + taskTitle)) {
                    continue;
                }
                
                // 上报被受理 ≠ 任务完成：无论走到哪一步都登记回读，真实状态一律以回读为准
                String recordId = activeSesameRecordId(data, taskTemplateId);
                boolean submitted;
                if (isSesameDurationGameTask(toCompleteVO)) {
                    // 时长游戏由服务端信任倒计时结束 push 完结记录，极速完成，不走动作码
                    submitted = recordId != null
                            && reportSesameTask(taskTitle, taskTemplateId, recordId);
                } else if (GameTask.isGameTaskTitle(taskTitle) || GameTask.isGenericGameHubTitle(taskTitle)) {
                    // 任务/转化类游戏（如「去玩挪了个箭」）push 需 promiseActivityExtCheck 校验，改走统一游戏上报，
                    // 不走 reportSesameTask 的伪 push（否则 ILLEGAL_ARGUMENT 会被误当真实外跳永久拉黑）
                    submitted = reportSesameGameTask(taskTitle, taskTemplateId,
                            extractSesameJumpUrl(toCompleteVO), toCompleteVO);
                } else {
                    // 浏览/跳转/首页进入类：优先用统一静默链接模拟（无界面进入/第三方跳转/频道访问）
                    String sesameUrl = extractSesameJumpUrl(toCompleteVO);
                    boolean jumpHandled = false;
                    if (!sesameUrl.isEmpty()) {
                        jumpHandled = LinkTaskAlternative.handleGameTask(new LinkTaskAlternative.GameTask(
                                "MemberCreditSesameTaskList", taskTitle,
                                toCompleteVO.optString("desc", toCompleteVO.optString("taskDesc", "")),
                                sesameUrl, "TODO").bizKey(taskTemplateId));
                        if (jumpHandled) {
                            Log.other("芝麻信用💳[" + taskTitle + "]#已静默模拟跳转/浏览");
                        }
                    }
                    submitted = jumpHandled
                            || (recordId != null && reportSesameTask(taskTitle, taskTemplateId, recordId));
                }
                if (!submitted) {
                    continue;
                }
                reported.put(taskTemplateId, taskTitle);
                beforeComplete.put(taskTemplateId, completedNum);
                
                jo = new JSONObject(AntMemberRpcCall.queryCreditFeedback());
                TimeUtil.sleep(300);
                if (!MessageUtil.checkResultCode(TAG, jo)) {
                    return;
                }
                JSONArray ja = jo.getJSONArray("creditFeedbackVOS");
                for (int j = 0; j < ja.length(); j++) {
                    jo = ja.getJSONObject(j);
                    if (!"UNCLAIMED".equals(jo.getString("status"))) {
                        continue;
                    }
                    //String title = jo.getString("title");
                    String creditFeedbackId = jo.getString("creditFeedbackId");
                    String potentialSize = jo.getString("potentialSize");
                    jo = new JSONObject(AntMemberRpcCall.collectCreditFeedback(creditFeedbackId));
                    TimeUtil.sleep(300);
                    if (MessageUtil.checkResultCode(TAG, jo)) {
                        Log.other("收芝麻粒🙇🏻‍♂️领取[" + taskTitle + "]奖励[芝麻粒*" + potentialSize + "]");
                    }
                }
            }
            
            // 回读校验：上报被受理不等于任务完成，按服务端最新完成度判定，日志只写真实结果
            if (!reported.isEmpty()) {
                TimeUtil.sleep(500);
                JSONObject freshJo = new JSONObject(AntMemberRpcCall.CreditAccumulateStrategyRpcManager());
                LinkedHashMap<String, String> freshProgress = new LinkedHashMap<>();
                boolean freshOk = false;
                if (MessageUtil.checkResultCode(TAG, freshJo) && freshJo.has("data")) {
                    JSONArray freshList = freshJo.getJSONObject("data").optJSONArray("toCompleteVOS");
                    freshOk = true;
                    if (freshList != null) {
                        for (int k = 0; k < freshList.length(); k++) {
                            JSONObject vo = freshList.getJSONObject(k);
                            String tid = vo.optString("templateId", "");
                            if (tid.isEmpty()) {
                                continue;
                            }
                            int need = vo.has("needCompleteNum") ? vo.getInt("needCompleteNum") : 1;
                            if (vo.optBoolean("finishFlag", false) || "已完成".equals(vo.optString("actionText", ""))) {
                                freshProgress.put(tid, "DONE");
                            } else {
                                freshProgress.put(tid, vo.optInt("completedNum", 0) + "/" + need);
                            }
                        }
                    }
                }
                for (Map.Entry<String, String> entry : reported.entrySet()) {
                    String tid = entry.getKey();
                    String title = entry.getValue();
                    Integer before = beforeComplete.get(tid);
                    int beforeNum = before == null ? 0 : before;
                    if (!freshOk) {
                        Log.other("芝麻信用💳[" + title + "]已上报，回读校验未执行");
                        continue;
                    }
                    String progress = freshProgress.get(tid);
                    if (progress == null) {
                        Log.other("芝麻信用💳完成任务[" + title + "]#已不在待完成列表");
                        continue;
                    }
                    if ("DONE".equals(progress)) {
                        Log.other("芝麻信用💳完成任务[" + title + "]#已标记完成");
                        continue;
                    }
                    int slash = progress.indexOf('/');
                    int nowNum = slash <= 0 ? 0 : Integer.parseInt(progress.substring(0, slash));
                    int needNum = slash <= 0 ? 1 : Integer.parseInt(progress.substring(slash + 1));
                    if (nowNum <= beforeNum) {
                        if (countdownTids.contains(tid)) {
                            // 时长类多次任务单次未落状态可能只是延迟：限轮重试，不置整天停试、不累计自动拉黑确认
                            String retryKey = "AntMember::sesameCdRetry::" + tid;
                            int tries = Status.getIntFlagToday(retryKey);
                            if (tries < 3) {
                                Status.setIntFlagToday(retryKey, tries + 1);
                                Log.other("芝麻信用💳[" + title + "]本轮剩余次数暂未推进#当前(" + progress + ")，下轮再试");
                            } else {
                                Log.other("芝麻信用💳[" + title + "]多次尝试暂未推进#仍为(" + progress + ")，今日不再重试");
                                Status.flagToday("AntMember::sesame::" + title);
                            }
                        } else {
                            Log.other("芝麻信用💳[" + title + "]上报未生效#仍为(" + progress + "天)，已保留待办下轮重试");
                            Status.flagToday("AntMember::sesame::" + title);
                        }
                    } else if (nowNum >= needNum) {
                        Log.other("芝麻信用💳完成任务[" + title + "]#(" + progress + "天)");
                    } else {
                        // 多天任务：今天只推进一份，剩下的留给次日
                        Log.other("芝麻信用💳完成任务[" + title + "]#(" + progress + "天)，剩余次日继续");
                        Status.flagToday("AntMember::sesame::" + title);
                    }
                }
            }
            jo = new JSONObject(AntMemberRpcCall.queryCreditFeedback());
            TimeUtil.sleep(300);
            if (!MessageUtil.checkResultCode(TAG, jo)) {
                return;
            }
            JSONArray creditFeedbackVOS = jo.getJSONArray("creditFeedbackVOS");
            if (creditFeedbackVOS.length() != 0) {
                jo = new JSONObject(AntMemberRpcCall.collectAllCreditFeedback());
                if (MessageUtil.checkResultCode(TAG, jo)) {
                    String resultCode = jo.optString("resultCode");
                    Log.other("收芝麻粒🙇🏻‍♂️[一键收取]" + resultCode);
                }
            }
            
        }
        catch (Throwable t) {
            Log.printStackTrace(TAG, t);
        }
    }
    
    /** 芝麻时长游戏（如「玩60秒xx」）：服务端按倒计时结束 push 完结记录判定，无需真实等满 vstTime；区别于 zhuanhua 转化任务。 */
    private static boolean isSesameDurationGameTask(JSONObject vo) {
        return vo != null
                && "COUNT_DOWN".equals(vo.optString("taskType", ""))
                && "shichang".equals(vo.optString("gameTaskType", ""));
    }

    /** 芝麻粒里的任务/转化类游戏任务：走统一游戏上报，只当日防重；仅服务端计数类推不动时交常规自动拉黑。 */
    private boolean reportSesameGameTask(String taskTitle, String taskTemplateId, String jumpUrl,
                                         JSONObject vo) {
        String hint = GameTask.buildTaskHint(taskTitle, vo);
        GameTask.GameReportOutcome outcome = GameTask.handleTargetUrlTask(
                jumpUrl, "zmxyzmlrw", taskTemplateId, taskTitle, hint,
                () -> probeSesameTaskDone(taskTemplateId), 0,
                new GameTask.BlacklistTarget("MemberCreditSesameTaskList", taskTitle));
        // 无论本次列表是否已确认完成，当日都不再对同一任务重复动作（避免每轮重刷）
        Status.flagToday("AntMember::sesame::" + taskTitle);
        return outcome == GameTask.GameReportOutcome.COMPLETED;
    }

    /** 芝麻粒任务列表探针：对应 templateId 标记已完成、或已不在 toCompleteVOS 待完成列表视为完成。 */
    private static boolean probeSesameTaskDone(String taskTemplateId) {
        try {
            JSONObject jo = new JSONObject(AntMemberRpcCall.CreditAccumulateStrategyRpcManager());
            if (!MessageUtil.checkResultCode(TAG, jo)) {
                return false;
            }
            JSONObject data = jo.optJSONObject("data");
            if (data == null) {
                return false;
            }
            org.json.JSONArray list = data.optJSONArray("toCompleteVOS");
            if (list == null) {
                return false;
            }
            for (int i = 0; i < list.length(); i++) {
                JSONObject vo = list.optJSONObject(i);
                if (vo == null || !taskTemplateId.equals(vo.optString("templateId", ""))) {
                    continue;
                }
                return vo.optBoolean("finishFlag", false)
                        || "已完成".equals(vo.optString("actionText", ""));
            }
            return true;
        } catch (Throwable t) {
            Log.i(TAG, "probeSesameTaskDone err:" + t.getMessage());
            return false;
        }
    }

    /** 从芝麻粒任务对象里提取跳转链接或 appId（游戏/浏览/第三方跳转/首页进入类通用）。 */
    private static String extractSesameJumpUrl(JSONObject vo) {
        if (vo == null) {
            return "";
        }
        for (String key : new String[]{"targetUrl", "jumpUrl", "url", "actionUrl", "linkUrl", "schemeUrl",
                "taskJumpUrl", "jumpLink"}) {
            String u = vo.optString(key, "");
            if (!u.isEmpty()) {
                return u;
            }
        }
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("appId(?:%3D|=|\"\\s*:\\s*\")(\\d{12,})").matcher(vo.toString());
        if (m.find()) {
            return "alipays://platformapi/startapp?appId=" + m.group(1);
        }
        return "";
    }

    /**
     * 芝麻粒任务上报：joinActivity → taskFeedback → pushActivity 须依次全部发送；
     * join 因"存在进行中的记录"被拒时，刷新列表取本任务那条记录继续推完。
     * <p>返回是否走到 push；未发送 push 的不计失败，也不登记回读。
     *
     * @param recordId 任务列表已给出的进行中记录，为空时才发 join
     */
    private boolean reportSesameTask(String taskTitle, String taskTemplateId, String recordId) {
        try {
            if (StringUtil.isEmpty(recordId)) {
                JSONObject joinJo = new JSONObject(AntMemberRpcCall.joinSesameTask(taskTemplateId));
                TimeUtil.sleep(500);
                if (MessageUtil.checkResultCode(TAG, joinJo)) {
                    JSONObject joinData = joinJo.optJSONObject("data");
                    recordId = joinData == null ? "" : joinData.optString("recordId", "");
                } else {
                    // 全局只允许一条进行中记录：刷新列表取本任务那条，取不到再回落到最近操作记录
                    if ("PROMISE_HAS_PROCESSING_TEMPLATE".equals(joinJo.optString("resultCode"))) {
                        JSONObject fresh = new JSONObject(AntMemberRpcCall.queryAvailableSesameTask());
                        TimeUtil.sleep(300);
                        if (MessageUtil.checkResultCode(TAG, fresh) && fresh.optJSONObject("data") != null) {
                            recordId = activeSesameRecordId(fresh.optJSONObject("data"), taskTemplateId);
                            if (recordId == null) {
                                return false;
                            }
                        }
                    }
                    if (StringUtil.isEmpty(recordId)) {
                        recordId = lastOperateRecordId(taskTemplateId);
                    }
                    if (!StringUtil.isEmpty(recordId)) {
                        Log.other("芝麻信用💳[" + taskTitle + "]沿用进行中的记录");
                    }
                }
            }
            if (StringUtil.isEmpty(recordId)) {
                Log.other("芝麻信用💳上报[" + taskTitle + "]无可用记录#未发送反馈与push，不计失败");
                return false;
            }
            
            JSONObject feedbackJo = new JSONObject(AntMemberRpcCall.feedBackSesameTaskNew(taskTemplateId));
            TimeUtil.sleep(500);
            //检查并标记黑名单任务
            MessageUtil.checkResultCodeAndMarkTaskBlackList("MemberCreditSesameTaskList", taskTitle, feedbackJo);
            if (!MessageUtil.checkResultCode(TAG, feedbackJo)) {
                Log.other("芝麻信用💳上报[" + taskTitle + "]未受理#未发送push");
                return false;
            }
            
            JSONObject pushJo = new JSONObject(AntMemberRpcCall.finishSesameTask(recordId, ""));
            TimeUtil.sleep(500);
            if ("ILLEGAL_ARGUMENT".equals(pushJo.optString("resultCode"))) {
                if (GameTask.isGameTaskTitle(taskTitle) || GameTask.isGenericGameHubTitle(taskTitle)) {
                    Status.flagToday("AntMember::sesame::" + taskTitle);
                    return false;
                }
                // 真实跳转类服务端固定拒 push：保留待办下轮重试，不一次永久拉黑
                Log.other("芝麻信用💳[" + taskTitle + "]#跳转类待静默补做，已保留待办下轮重试");
                return false;
            }
            if (!MessageUtil.checkResultCode(TAG, pushJo)) {
                Log.other("芝麻信用💳[" + taskTitle + "]push被拒#不影响完成判定");
            }
            return true;
            
        } catch (Throwable t) {
            Log.err(TAG, "reportSesameTask err:", t);
        }
        return false;
    }
    
    /**
     * 取回「最近一次操作任务」的 recordId：仅当它就是本任务且仍在进行中（finishFlag=false）时返回，否则 null。
     * <p>用途见 {@link #reportSesameTask}：join 被「存在进行中的生活记录」拒绝时，必须用原记录的 recordId 才能推完它。
     */
    private String lastOperateRecordId(String taskTemplateId) {
        try {
            JSONObject jo = new JSONObject(AntMemberRpcCall.queryLastOperateTask());
            TimeUtil.sleep(300);
            if (!MessageUtil.checkResultCode(TAG, jo)) {
                return null;
            }
            JSONObject data = jo.optJSONObject("data");
            JSONObject vo = data == null ? null : data.optJSONObject("lastOperateTaskVO");
            if (vo == null || !taskTemplateId.equals(vo.optString("templateId", ""))) {
                return null;
            }
            if (vo.optBoolean("finishFlag", false)) {
                return null;
            }
            String recordId = vo.optString("recordId", "");
            return StringUtil.isEmpty(recordId) ? null : recordId;
        } catch (Throwable t) {
            Log.err(TAG, "lastOperateRecordId err:", t);
        }
        return null;
    }
    
    /**
     * 从任务列表取本任务进行中的记录：recordId 须为字符串且仍在进行中，同一任务出现多条不一致记录时返回 null。
     *
     * @return 进行中的 recordId；空串表示列表无本任务记录，null 表示列表数据可疑
     */
    private String activeSesameRecordId(JSONObject data, String taskTemplateId) {
        JSONObject daily = data.optJSONObject("dailyTaskListVO");
        JSONArray[] lists = {data.optJSONArray("toCompleteVOS"),
                daily == null ? null : daily.optJSONArray("waitCompleteTaskVOS"),
                daily == null ? null : daily.optJSONArray("waitJoinTaskVOS")};
        String recordId = "";
        for (JSONArray list : lists) {
            for (int i = 0; list != null && i < list.length(); i++) {
                JSONObject task = list.optJSONObject(i);
                if (task == null || !taskTemplateId.equals(task.optString("templateId", ""))) {
                    continue;
                }
                Object value = task.opt("recordId");
                if (value == null || JSONObject.NULL.equals(value) || "".equals(value)) {
                    continue;
                }
                boolean valid = value instanceof String && !((String) value).trim().isEmpty()
                        && Boolean.FALSE.equals(task.opt("finishFlag"))
                        && task.optInt("completedNum", 0) < task.optInt("needCompleteNum", 1)
                        && (recordId.isEmpty() || recordId.equals(value));
                if (!valid) {
                    Log.other("芝麻信用💳记录校验未通过#[" + taskTemplateId + "]跳过");
                    return null;
                }
                recordId = (String) value;
            }
        }
        return recordId;
    }
    
    private void CheckInTaskRpcManager() {
        if (Status.hasFlagToday("AntMember::zmlCheckIn")) {
            return;
        }
        // 领取是否失败：失败时不置今日标记，留给下一轮重试（否则当天不再重试 → 漏领）
        boolean claimFailed = false;
        try {
            
            String checkInRes = AntMemberRpcCall.alchemyQueryCheckIn("zml");
            JSONObject checkInJo = new JSONObject(checkInRes);
            if (MessageUtil.checkResultCode(TAG, checkInJo)) {
                JSONObject data = checkInJo.optJSONObject("data");
                if (data != null) {
                    JSONObject currentDay = data.optJSONObject("currentDateCheckInTaskVO");
                    if (currentDay != null) {
                        String status = currentDay.optString("status");
                        String checkInDate = currentDay.optString("checkInDate");
                        if ("CAN_COMPLETE".equals(status) && !checkInDate.isEmpty()) {
                            String completeRes = AntMemberRpcCall.zmCheckInCompleteTask(checkInDate, "zml");
                            try {
                                JSONObject completeJo = new JSONObject(completeRes);
                                if (MessageUtil.checkResultCode(TAG, completeJo)) {
                                    JSONObject prize = completeJo.optJSONObject("data");
                                    int num = 0;
                                    if (prize != null) {
                                        num = prize.optInt("zmlNum", prize.optJSONObject("prize") != null ? prize.optJSONObject("prize").optInt("num", 0) : 0);
                                    }
                                    Log.other("收芝麻粒🙇🏻‍♂️领取[每日签到成功]#获得" + num + "粒");
                                }
                                else {
                                    claimFailed = true;
                                    Log.error(".doSesameAlchemy#" + "签到失败:" + completeRes);
                                }
                            }
                            catch (Throwable e) {
                                claimFailed = true;
                                Log.printStackTrace(TAG + ".doSesameAlchemy.alchemyCheckInComplete", e);
                            }
                        }
                    }
                }
            }
            if (claimFailed) {
                Log.other("收芝麻粒🙇🏻‍♂️签到领取失败#本轮不置今日标记，稍后重试");
            }
            else {
                Status.flagToday("AntMember::zmlCheckIn");
            }
        }
        catch (Throwable t) {
            Log.printStackTrace(TAG + ".doSesameZmlCheckIn", t);
        }
    }
    
    private void doSesameAlchemy() {
        try {
            JSONObject homeJo = new JSONObject(AntMemberRpcCall.alchemyQueryHome());
            if (!MessageUtil.checkResultCode(TAG, homeJo)) {
                Log.other("芝麻炼金⚗️首页查询失败");
                return;
            }
            JSONObject homeData = homeJo.optJSONObject("data");
            if (homeData == null) {
                return;
            }
            int zmlBalance = homeData.optInt("zmlBalance", 0);
            int alchemyCostZml = homeData.optInt("alchemyCostZml", 5);
            boolean capReached = homeData.optBoolean("capReached", false);
            int currentLevel = homeData.optInt("currentLevel", 0);
            
            alchemyCheckIn();
            alchemyTimeLimitedTask();
            
            int level = currentLevel;
            boolean full = capReached;
            int balance = zmlBalance;
            while (balance >= alchemyCostZml && !full) {
                JSONObject executeJo = new JSONObject(AntMemberRpcCall.doAlchemy());
                if (!MessageUtil.checkResultCode(TAG, executeJo)) {
                    Log.other("芝麻炼金⚗️[炼金失败]");
                    break;
                }
                JSONObject data = executeJo.optJSONObject("data");
                if (data == null) {
                    break;
                }
                boolean levelUp = data.optBoolean("levelUp", false);
                boolean levelFull = data.optBoolean("levelFull", false);
                int goldNum = data.optInt("goldNum", 0);
                if (levelUp) {
                    level++;
                }
                if (levelFull) {
                    full = true;
                }
                Log.other("芝麻炼金⚗️[炼金成功]#消耗" + alchemyCostZml + "粒 | 获得" + goldNum + "金 | 当前等级Lv." + level + (levelUp ? "（升级🎉）" : "") + (levelFull ? "（满级🏆）" : ""));
                balance -= alchemyCostZml;
                alchemyCheckIn();
                alchemyTimeLimitedTask();
                TimeUtil.sleep(300);
            }
        }
        catch (Throwable t) {
            Log.printStackTrace(TAG + ".doSesameAlchemy", t);
        }
    }
    
    private void alchemyCheckIn() {
        try {
            JSONObject jo = new JSONObject(AntMemberRpcCall.alchemyQueryCheckIn("zml"));
            if (!MessageUtil.checkResultCode(TAG, jo)) {
                return;
            }
            JSONObject data = jo.optJSONObject("data");
            if (data == null) {
                return;
            }
            JSONObject currentDay = data.optJSONObject("currentDateCheckInTaskVO");
            if (currentDay == null) {
                return;
            }
            String status = currentDay.optString("status");
            String checkInDate = currentDay.optString("checkInDate");
            if ("CAN_COMPLETE".equals(status) && !checkInDate.isEmpty()) {
                JSONObject completeJo = new JSONObject(AntMemberRpcCall.zmCheckInCompleteTask(checkInDate, "alchemy"));
                if (MessageUtil.checkResultCode(TAG, completeJo)) {
                    JSONObject prizeData = completeJo.optJSONObject("data");
                    int num = 0;
                    if (prizeData != null) {
                        JSONObject prize = prizeData.optJSONObject("prize");
                        num = prizeData.optInt("zmlNum", prize != null ? prize.optInt("num", 0) : 0);
                    }
                    Log.other("芝麻炼金⚗️[每日签到成功]#获得" + num + "粒");
                }
                else {
                    Log.other("芝麻炼金⚗️[炼金签到失败]");
                }
            }
        }
        catch (Throwable t) {
            Log.printStackTrace(TAG + ".doSesameAlchemy.alchemyCheckInComplete", t);
        }
    }
    
    private void alchemyTimeLimitedTask() {
        try {
            JSONObject jo = new JSONObject(AntMemberRpcCall.alchemyQueryTimeLimitedTask());
            if (!MessageUtil.checkResultCode(TAG, jo)) {
                return;
            }
            JSONObject data = jo.optJSONObject("data");
            if (data == null) {
                return;
            }
            JSONObject taskVO = data.optJSONObject("timeLimitedTaskVO");
            if (taskVO == null) {
                Log.other("芝麻炼金⚗️[当前没有时段奖励任务]");
                return;
            }
            String longTitle = taskVO.optString("longTitle", "未知任务");
            String templateId = taskVO.optString("templateId");
            if (templateId.isEmpty()) {
                Log.other("芝麻炼金⚗️[任务跳过] templateId 为空");
                return;
            }
            int state = taskVO.optInt("state", 0);
            boolean tomorrow = taskVO.optBoolean("tomorrow", false);
            int rewardAmount = taskVO.optInt("rewardAmount", 0);
            Log.other("芝麻炼金⚗️[任务检查] 任务=" + longTitle + " 状态=" + state + " 奖励=" + rewardAmount + " 明天=" + tomorrow);
            if (tomorrow) {
                Log.other("芝麻炼金⚗️[任务跳过] 任务=" + longTitle + " 是明天的奖励");
                return;
            }
            if (state != 1) {
                Log.other("芝麻炼金⚗️[当前不可领取] 任务=" + longTitle);
                return;
            }
            Log.other("芝麻炼金⚗️[开始领取任务奖励] 任务=" + longTitle);
            JSONObject completeJo = new JSONObject(AntMemberRpcCall.alchemyCompleteTimeLimitedTask(templateId));
            JSONObject completeData = completeJo.optJSONObject("data");
            if (!MessageUtil.checkResultCode(TAG, completeJo) || completeData == null) {
                Log.other("芝麻炼金⚗️[领取任务奖励失败] raw=" + completeJo);
                return;
            }
            Log.other("芝麻炼金⚗️[领取成功] 获得芝麻粒=" + completeData.optInt("zmlNum", 0) + " 提示=" + completeData.optString("toast", ""));
        }
        catch (Throwable t) {
            Log.printStackTrace(TAG + ".doSesameAlchemy.alchemyTimeLimitedTask", t);
        }
    }
    
    // 我的快递任务
    private void RecommendTask() {
        try {
            // 调用 AntMemberRpcCall.queryRecommendTask() 获取 JSON 数据
            String response = AntMemberRpcCall.queryRecommendTask();
            JSONObject jsonResponse = new JSONObject(response);
            // 获取 taskDetailList 数组
            JSONArray taskDetailList = jsonResponse.optJSONArray("taskDetailList");
            if (taskDetailList == null) {
                return;
            }
            // 遍历 taskDetailList
            for (int i = 0; i < taskDetailList.length(); i++) {
                JSONObject taskDetail = taskDetailList.optJSONObject(i);
                if (taskDetail == null) {
                    continue;
                }
                // 检查 "canAccess" 的值是否为 true
                boolean canAccess = taskDetail.optBoolean("canAccess", false);
                if (!canAccess) {
                    // 如果 "canAccess" 不为 true，跳过
                    continue;
                }
                // 获取 taskMaterial 对象
                JSONObject taskMaterial = taskDetail.optJSONObject("taskMaterial");
                // 获取 taskBaseInfo 对象
                JSONObject taskBaseInfo = taskDetail.optJSONObject("taskBaseInfo");
                // 获取 taskCode
                String taskCode = taskMaterial.optString("taskCode", "");
                // 根据 taskCode 执行不同的操作
                if ("WELFARE_PLUS_ANT_FOREST".equals(taskCode) || "WELFARE_PLUS_ANT_OCEAN".equals(taskCode)) {
                    // 福利加任务每日只做一次：服务端在完成后仍把该条目留在列表里（状态不翻），
                    // 不做标记会每轮重复调用触发与领奖接口
                    String welfareFlag = "AntMember::welfarePlus::" + taskCode;
                    if (Status.hasFlagToday(welfareFlag)) {
                        continue;
                    }
                    if ("WELFARE_PLUS_ANT_FOREST".equals(taskCode)) {
                        String forestTaskResponse = AntMemberRpcCall.forestTask();
                        TimeUtil.sleep(500);
                        String forestreceiveTaskAward = AntMemberRpcCall.forestreceiveTaskAward();
                    }
                    else if ("WELFARE_PLUS_ANT_OCEAN".equals(taskCode)) {
                        //String oceanHomePageResponse = AntMemberRpcCall.queryoceanHomePage();
                        String oceanTaskResponse = AntMemberRpcCall.oceanTask();
                        TimeUtil.sleep(500);
                        String oceanreceiveTaskAward = AntMemberRpcCall.oceanreceiveTaskAward();
                    }
                    Status.flagToday(welfareFlag);
                    if (taskBaseInfo != null) {
                        String appletName = taskBaseInfo.optString("appletName", "Unknown Applet");
                        Log.other("我的快递💌完成[" + appletName + "]");
                    }
                }
                if (taskMaterial == null || !taskMaterial.has("taskId")) {
                    // 如果 taskMaterial 为 null 或者不包含 taskId，跳过
                    continue;
                }
                // 获取 taskId
                String taskId = taskMaterial.getString("taskId");
                // 调用 trigger 方法
                String triggerResponse = AntMemberRpcCall.trigger(taskId);
                JSONObject triggerResult = new JSONObject(triggerResponse);
                // 检查 success 字段
                boolean success = triggerResult.getBoolean("success");
                if (success) {
                    // 从 triggerResponse 中获取 prizeSendInfo 数组
                    JSONArray prizeSendInfo = triggerResult.getJSONArray("prizeSendInfo");
                    if (prizeSendInfo.length() > 0) {
                        JSONObject prizeInfo = prizeSendInfo.getJSONObject(0);
                        JSONObject extInfo = prizeInfo.getJSONObject("extInfo");
                        // 获取 promoCampName
                        String promoCampName = extInfo.optString("promoCampName", "Unknown Promo Campaign");
                        // 输出日志信息
                        Log.other("我的快递💌完成[" + promoCampName + "]");
                    }
                }
            }
        }
        catch (Throwable th) {
            Log.err(TAG, "RecommendTask err:", th);
        }
    }
    
    private void OrdinaryTask() {
        try {
            // 调用 AntMemberRpcCall.queryOrdinaryTask() 获取 JSON 数据
            String response = AntMemberRpcCall.queryOrdinaryTask();
            JSONObject jsonResponse = new JSONObject(response);
            // 检查是否请求成功
            if (jsonResponse.getBoolean("success")) {
                // 获取任务详细列表
                JSONArray taskDetailList = jsonResponse.getJSONArray("taskDetailList");
                // 遍历任务详细列表
                for (int i = 0; i < taskDetailList.length(); i++) {
                    // 获取当前任务对象
                    JSONObject task = taskDetailList.getJSONObject(i);
                    // 提取任务 ID、处理状态和触发类型
                    String taskId = task.optString("taskId");
                    String taskProcessStatus = task.optString("taskProcessStatus");
                    String sendCampTriggerType = task.optString("sendCampTriggerType");
                    // 检查任务状态和触发类型，执行触发操作
                    if (!"RECEIVE_SUCCESS".equals(taskProcessStatus) && !"EVENT_TRIGGER".equals(sendCampTriggerType)) {
                        // 调用 signuptrigger 方法
                        String signuptriggerResponse = AntMemberRpcCall.signuptrigger(taskId);
                        // 调用 sendtrigger 方法
                        String sendtriggerResponse = AntMemberRpcCall.sendtrigger(taskId);
                        // 解析 sendtriggerResponse
                        JSONObject sendTriggerJson = new JSONObject(sendtriggerResponse);
                        // 判断任务是否成功
                        if (sendTriggerJson.getBoolean("success")) {
                            // 从 sendtriggerResponse 中获取 prizeSendInfo 数组
                            JSONArray prizeSendInfo = sendTriggerJson.getJSONArray("prizeSendInfo");
                            // 获取 prizeName
                            String prizeName = prizeSendInfo.getJSONObject(0).getString("prizeName");
                            Log.other("我的快递💌完成[" + prizeName + "]");
                        }
                        else {
                            Log.i(TAG, "sendtrigger failed for taskId: " + taskId);
                        }
                        TimeUtil.sleep(1000);
                    }
                }
            }
        }
        catch (Throwable th) {
            Log.err(TAG, "OrdinaryTask err:", th);
        }
    }
}
