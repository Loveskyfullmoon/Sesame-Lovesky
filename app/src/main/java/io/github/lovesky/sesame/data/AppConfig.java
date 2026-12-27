package io.github.lovesky.sesame.data;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.databind.JsonMappingException;
import lombok.Data;
import io.github.lovesky.sesame.util.FileUtil;
import io.github.lovesky.sesame.util.JsonUtil;
import io.github.lovesky.sesame.util.Log;

import java.io.File;

@Data
public class AppConfig {

    private static final String TAG = AppConfig.class.getSimpleName();

    // 存到与注入进程（支付宝模块）共享的 sesame 目录，确保日志开关在模块进程同样生效
    private static final File APP_CONFIG_DIRECTORY_FILE = FileUtil.MAIN_DIRECTORY_FILE;

    public static final AppConfig INSTANCE = new AppConfig();

    /** 本进程是否已打印过「加载APP配置」，避免启动多阶段重复初始化时刷重复日志 */
    private static volatile boolean loadLogged = false;

    /** 上次 load 解析失败：内存此时只是默认值，必须禁止写盘，否则会把默认值整份固化 */
    private static volatile boolean loadFailed = false;

    @JsonIgnore
    private boolean init;

    private Boolean newUI = true;
    private Boolean languageSimplifiedChinese = true;

    private Boolean darkMode = false;
    private Boolean followSystem = true;

    // 全局皮肤：所有 Compose 页面共用，设置页修改后即时预览并持久化。
    // 升级兼容：字段名与默认值保持不变，readerForUpdating 在旧配置缺少这些字段时沿用默认值，
    // 已有配置里的皮肤值会原样保留，不得在版本迁移中重置。
    private String skinPreset = "sakura";
    private Integer skinAccent = 0;
    private Integer skinSurfaceOpacity = 76;
    private Integer skinCornerRadius = 24;
    private Boolean skinDecorations = true;
    /**
     * 界面字体：default = 内置阿里妈妈方圆体之前的原始字体；rounded = 阿里妈妈方圆体 VF；
     * 其余见 AppFonts.options（站酷快乐体 / 站酷小薇体 / 站酷庆科黄油体 / 马善政毛笔楷书）。
     */
    private String skinFont = "default";

    /** 关于页「自动更新软件」开关：开启后每天检查 GitHub 最新正式版 */
    private Boolean autoUpdate = false;
    /** 上次自动检查更新的日期（yyyy-MM-dd），用于每天只检查一次 */
    private String lastUpdateCheckDate = "";
    /** 首次启动隐私政策是否已同意；同意后才进入主界面 */
    private Boolean privacyAgreed = false;

    private Boolean enableForestLog = true;
    private Boolean enableGoldenBeansLog = true;
    private Boolean enableFarmLog = true;
    private Boolean enableOtherLog = true;
    private Boolean enableDebugLog = false;
    private Boolean gameAutoCapture = true;
    /** 游戏抓包手动会话：用户在模块里点“开始”后才监控，点“停止”结束 */
    private Boolean gameCaptureActive = false;
    private Boolean enableViewErrorLog = true;
    private Boolean enableViewRuntimeLog = true;
    private Boolean logViewByRun = false;
    private Boolean batteryPerm = true;

    // 模块级开关：原先是按账号存在 BaseModel 里，现改为全局（注入进程与模块 App 共用同一份）
    private Boolean newRpc = true;
    private Boolean showToast = true;
    /** 任务线程数：0=自动（按模型数）；>0 时核心线程数，最大为核心*3 */
    private Integer taskThreadCount = 0;
    /** 上次启动运行的模块版本：用于升级后一次性清空黑名单 */
    private String lastRunVersion = "";
    /** 账号配置模式：uid -> global/account；global 使用全局配置，account 使用账号配置 */
    private java.util.Map<String, String> accountConfigModes = new java.util.HashMap<>();
    /** 各模块记录开关：FRIEND/PROTECT/SPECIES/OCEAN/MEMBER/ORCHARD/STALL/SPORTS/TOTAL，缺省 true */
    private java.util.Map<String, Boolean> moduleLogFlags = new java.util.HashMap<>();
    private Integer toastOffsetY = 0;
    private Boolean enableOnGoing = false;
    private Boolean closeCaptchaDialog = true;
    /** 全局保持唤醒：原按账号配置，1.5.35 起迁到扩展功能，模块级生效 */
    private Boolean stayAwake = true;

    // 全局 AI 配置：扩展功能 → AI 对话右上角设置，所有账号的答题/对话统一使用，不再按账号保存
    private Boolean aiEnabled = true;
    private String aiUrl = "";
    private String aiModel = "";
    private String aiKey = "";
    private Integer aiMaxTokens = 1024;

    public Boolean getAiEnabled() {
        return aiEnabled == null || aiEnabled;
    }

    public void setAiEnabled(Boolean value) {
        aiEnabled = value;
    }

    public String getAiUrl() {
        return aiUrl == null ? "" : aiUrl;
    }

    public void setAiUrl(String value) {
        aiUrl = value == null ? "" : value;
    }

    public String getAiModel() {
        return aiModel == null ? "" : aiModel;
    }

    public void setAiModel(String value) {
        aiModel = value == null ? "" : value;
    }

    public String getAiKey() {
        return aiKey == null ? "" : aiKey;
    }

    public void setAiKey(String value) {
        aiKey = value == null ? "" : value;
    }

    public Integer getAiMaxTokens() {
        return aiMaxTokens == null ? 1024 : aiMaxTokens;
    }

    public void setAiMaxTokens(Integer value) {
        aiMaxTokens = value == null ? 1024 : value;
    }

    public Boolean getStayAwake() {
        return stayAwake == null || stayAwake;
    }

    public void setStayAwake(Boolean value) {
        stayAwake = value;
    }

    public Boolean getNewRpc() {
        return newRpc;
    }

    public void setNewRpc(Boolean value) {
        newRpc = value;
    }

    public Boolean getShowToast() {
        return showToast;
    }

    public void setShowToast(Boolean value) {
        showToast = value;
    }

    public Integer getToastOffsetY() {
        return toastOffsetY;
    }

    public void setToastOffsetY(Integer value) {
        toastOffsetY = value;
    }

    public Boolean getEnableOnGoing() {
        return enableOnGoing;
    }

    public void setEnableOnGoing(Boolean value) {
        enableOnGoing = value;
    }

    public Boolean getCloseCaptchaDialog() {
        return closeCaptchaDialog;
    }

    public void setCloseCaptchaDialog(Boolean value) {
        closeCaptchaDialog = value;
    }

    public Boolean getLogViewByRun() {
        return logViewByRun;
    }

    public void setLogViewByRun(Boolean value) {
        logViewByRun = value;
    }

    public Boolean getLanguageSimplifiedChinese() {
        return languageSimplifiedChinese;
    }

    public void setLanguageSimplifiedChinese(Boolean value) {
        languageSimplifiedChinese = value;
    }

    public Boolean getDarkMode() {
        return darkMode;
    }

    public void setDarkMode(Boolean value) {
        darkMode = value;
    }

    public Boolean getFollowSystem() {
        return followSystem;
    }

    public void setFollowSystem(Boolean value) {
        followSystem = value;
    }

    public String getSkinPreset() { return skinPreset == null ? "sakura" : skinPreset; }
    public void setSkinPreset(String value) { skinPreset = value; }

    public Integer getSkinAccent() { return skinAccent == null ? 0 : skinAccent; }
    public void setSkinAccent(Integer value) { skinAccent = value; }

    public Integer getSkinSurfaceOpacity() { return skinSurfaceOpacity == null ? 76 : skinSurfaceOpacity; }
    public void setSkinSurfaceOpacity(Integer value) { skinSurfaceOpacity = value; }

    public Integer getSkinCornerRadius() { return skinCornerRadius == null ? 24 : skinCornerRadius; }
    public void setSkinCornerRadius(Integer value) { skinCornerRadius = value; }

    public Boolean getSkinDecorations() { return skinDecorations == null || skinDecorations; }
    public void setSkinDecorations(Boolean value) { skinDecorations = value; }

    public String getSkinFont() { return skinFont == null || skinFont.isEmpty() ? "default" : skinFont; }
    public void setSkinFont(String value) { skinFont = value == null || value.isEmpty() ? "default" : value; }

    public Boolean getAutoUpdate() { return autoUpdate != null && autoUpdate; }
    public void setAutoUpdate(Boolean value) { autoUpdate = value; }

    public String getLastUpdateCheckDate() { return lastUpdateCheckDate == null ? "" : lastUpdateCheckDate; }
    public void setLastUpdateCheckDate(String value) { lastUpdateCheckDate = value == null ? "" : value; }

    public Boolean getPrivacyAgreed() { return privacyAgreed != null && privacyAgreed; }
    public void setPrivacyAgreed(Boolean value) { privacyAgreed = value; }

    public Boolean getEnableForestLog() { return enableForestLog; }
    public void setEnableForestLog(Boolean value) { enableForestLog = value; }

    public Boolean getEnableGoldenBeansLog() { return enableGoldenBeansLog; }
    public void setEnableGoldenBeansLog(Boolean value) { enableGoldenBeansLog = value; }

    public Boolean getEnableFarmLog() { return enableFarmLog; }
    public void setEnableFarmLog(Boolean value) { enableFarmLog = value; }

    public Boolean getEnableOtherLog() { return enableOtherLog; }
    public void setEnableOtherLog(Boolean value) { enableOtherLog = value; }

    public Boolean getEnableDebugLog() { return enableDebugLog; }
    public void setEnableDebugLog(Boolean value) { enableDebugLog = value; }

    public Boolean getGameAutoCapture() { return gameAutoCapture; }
    public void setGameAutoCapture(Boolean value) { gameAutoCapture = value; }

    public Boolean getGameCaptureActive() { return gameCaptureActive; }
    public void setGameCaptureActive(Boolean value) { gameCaptureActive = value; }

    public Boolean getEnableViewErrorLog() { return enableViewErrorLog; }
    public void setEnableViewErrorLog(Boolean value) { enableViewErrorLog = value; }

    public Boolean getEnableViewRuntimeLog() { return enableViewRuntimeLog; }
    public void setEnableViewRuntimeLog(Boolean value) { enableViewRuntimeLog = value; }

    public Boolean getBatteryPerm() { return batteryPerm; }
    public void setBatteryPerm(Boolean value) { batteryPerm = value; }

    public static Boolean save() {
        if (loadFailed) {
            // 上次加载失败，内存只是默认值：写盘会把用户配置整份固化，拒绝
            Log.i(TAG, "上次APP配置加载失败，本次不写盘");
            return false;
        }
        return FileUtil.write2File(toSaveStr(), new File(APP_CONFIG_DIRECTORY_FILE, "appConfig.json"));
    }

    public static synchronized AppConfig load() {
        File appConfigFile = new File(APP_CONFIG_DIRECTORY_FILE, "appConfig.json");
        loadFailed = false;
        try {
            if (appConfigFile.exists()) {
                String json = FileUtil.readFromFile(appConfigFile);
                JsonUtil.copyMapper().readerForUpdating(INSTANCE).readValue(json);
                // 注意：必须先加载文件再打印日志，否则开关判断仍取默认值 true，
                // 导致「运行日志已关闭」时启动进程仍写入加载日志
                if (!loadLogged) {
                    loadLogged = true;
                    Log.debug("加载APP配置");
                }
                String formatted = toSaveStr();
                if (formatted != null && !formatted.equals(json)) {
                    Log.i(TAG, "格式化APP配置");
                    FileUtil.write2File(formatted, appConfigFile);
                }
            } else {
                unload();
                Log.i(TAG, "初始APP配置");
                FileUtil.write2File(toSaveStr(), appConfigFile);
            }
        } catch (Throwable t) {
            Log.printStackTrace(TAG, t);
            // 解析失败只回落默认值、绝不写盘：瞬时 IO 抖动或半份文件不该把用户配置整份重置
            Log.i(TAG, "解析APP配置失败，本次使用默认值（不写盘）");
            loadFailed = true;
            unload();
        }
        INSTANCE.setInit(true);
        return INSTANCE;
    }

    /** 当前账号是否使用全局配置（未设置时默认账号模式） */
    public Integer getTaskThreadCount() {
        return taskThreadCount;
    }

    public void setTaskThreadCount(Integer taskThreadCount) {
        this.taskThreadCount = taskThreadCount;
    }

    public boolean isModuleLogEnabled(String code) {
        Boolean value = moduleLogFlags == null ? null : moduleLogFlags.get(code);
        return value == null || value;
    }

    public void setModuleLogEnabled(String code, boolean enabled) {
        if (moduleLogFlags == null) {
            moduleLogFlags = new java.util.HashMap<>();
        }
        moduleLogFlags.put(code, enabled);
    }

    public static boolean isGlobalConfigMode(String userId) {
        try {
            java.util.Map<String, String> modes = INSTANCE.getAccountConfigModes();
            if (modes == null) {
                return false;
            }
            String key = (userId == null || userId.isEmpty()) ? "默认" : userId;
            return "global".equalsIgnoreCase(modes.get(key));
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void setGlobalConfigMode(String userId, boolean global) {
        java.util.Map<String, String> modes = INSTANCE.getAccountConfigModes();
        if (modes == null) {
            modes = new java.util.HashMap<>();
            INSTANCE.setAccountConfigModes(modes);
        }
        String key = (userId == null || userId.isEmpty()) ? "默认" : userId;
        if (global) {
            modes.put(key, "global");
        } else {
            modes.remove(key);
        }
        INSTANCE.setAccountConfigModes(modes);
    }

    /** 删除账号时清理该账号在全局配置里的残留登记（如全局配置模式标记） */
    public static void removeAccountConfigMode(String userId) {
        try {
            java.util.Map<String, String> modes = INSTANCE.getAccountConfigModes();
            if (modes == null || userId == null || userId.isEmpty()) {
                return;
            }
            if (modes.remove(userId) != null) {
                INSTANCE.setAccountConfigModes(modes);
                save();
            }
        } catch (Throwable ignored) {
        }
    }

    public static synchronized void unload() {
        try {
            JsonUtil.copyMapper().updateValue(INSTANCE, new AppConfig());
        } catch (JsonMappingException e) {
            Log.printStackTrace(TAG, e);
        }
    }

    public static String toSaveStr() {
        return JsonUtil.toFormatJsonString(INSTANCE);
    }

}