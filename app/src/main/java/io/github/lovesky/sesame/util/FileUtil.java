package io.github.lovesky.sesame.util;

import android.os.Build;
import android.os.Environment;
import io.github.lovesky.sesame.hook.Toast;
import io.github.lovesky.sesame.model.normal.base.BaseModel;
import java.io.*;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

public class FileUtil {
    private static final String TAG = FileUtil.class.getSimpleName();
    /** 账号目录名白名单：uid 由宿主给出，拼进路径前必须挡住「..」与路径分隔符 */
    private static final Pattern USER_ID_PATTERN = Pattern.compile("[0-9A-Za-z_-]+");
    //路径
    public static final String CONFIG_DIRECTORY_NAME = "sesame-Lovesky";
    public static final File MAIN_DIRECTORY_FILE = getMainDirectoryFile();
    public static final File CONFIG_DIRECTORY_FILE = getConfigDirectoryFile();
    public static final File LOG_DIRECTORY_FILE = getLogDirectoryFile();
    private static File cityCodeFile;
    private static File wuaFile;
    
    // 备份相关配置（可根据需求调整n值，比如n=3则A/B/C循环）
    private static int BACKUP_MAX_COUNT = 5; // 配置读取失败时的默认值
    private static final String BACKUP_DIR_NAME = "bak"; // 备份子目录名
    public static final String BACKUP_FILE_PREFIX = "config_v2_";
    public static final String BACKUP_FILE_EXT = ".json";
    
    /** 配置文件总数：1、2 为按天备份滚动覆盖；3、4、5 为每次修改后自动备份覆盖 */
    public static final int PROFILE_TOTAL = 5;
    /** 前两个配置文件按天备份滚动覆盖 */
    public static final int PROFILE_DAILY_COUNT = 2;

    /**
     * 兼容旧调用：默认固定 5 个配置文件。
     */
    public static int getBackupMaxCountFromConfig() {
        return PROFILE_TOTAL;
    }

    private static String normalizeProfileUserId(String userId) {
        return StringUtil.isEmpty(userId) || "默认".equals(userId) ? "默认" : userId;
    }

    /** 指定用户的第 slot 个配置文件（slot: 1~5） */
    public static File getBackupProfileFile(String userId, int slot) {
        String safeUserId = normalizeProfileUserId(userId);
        return new File(getBackupDirectoryFile(),
                BACKUP_FILE_PREFIX + safeUserId + "_P" + slot + BACKUP_FILE_EXT);
    }

    /** 在 [fromSlot, toSlot] 范围内取下一个滚动覆盖文件：优先未占用的空槽，其次最早修改的槽 */
    public static File findNextProfileFile(String userId, int fromSlot, int toSlot) {
        for (int slot = fromSlot; slot <= toSlot; slot++) {
            File file = getBackupProfileFile(userId, slot);
            if (!file.exists()) {
                return file;
            }
        }
        File oldest = null;
        long oldestTime = Long.MAX_VALUE;
        for (int slot = fromSlot; slot <= toSlot; slot++) {
            File file = getBackupProfileFile(userId, slot);
            long time = file.lastModified();
            if (time < oldestTime) {
                oldestTime = time;
                oldest = file;
            }
        }
        return oldest != null ? oldest : getBackupProfileFile(userId, fromSlot);
    }

    /** 配置文件方案标识：1/2 按天滚动，3/4/5 修改滚动 */
    public static String profileSlotName(int slot) {
        if (slot <= PROFILE_DAILY_COUNT) {
            return "配置" + slot + "（按天备份）";
        }
        return "配置" + slot + "（修改自动备份）";
    }

    /**
     * 每次修改后自动备份：把当前配置写入 3、4、5 号配置文件中最早的一个（滚动覆盖）。
     */
    public static void backupConfigV2ModifyProfile(String userId) {
        try {
            File originalFile = StringUtil.isEmpty(userId) ? getDefaultConfigV2File() : getConfigV2File(userId);
            if (!originalFile.exists() || originalFile.length() == 0) {
                return;
            }
            File target = findNextProfileFile(userId, PROFILE_DAILY_COUNT + 1, PROFILE_TOTAL);
            copyReplace(originalFile, target);
            Log.record("修改备份🔄配置" + target.getName() + "#用户:"
                    + (StringUtil.isEmpty(userId) ? "default" : io.github.lovesky.sesame.util.idMap.UserIdMap.getAccountLabel(userId)));
        } catch (Throwable t) {
            Log.printStackTrace(FileUtil.class.getSimpleName(), t);
        }
    }

    /**
     * 把指定配置文件恢复到当前账号配置（恢复前先把当前配置存入修改备份，避免误点丢失）。
     */
    public static boolean restoreBackupProfile(String userId, int slot) {
        try {
            if (slot < 1 || slot > PROFILE_TOTAL) {
                return false;
            }
            File source = getBackupProfileFile(userId, slot);
            if (!source.exists() || source.length() == 0) {
                return false;
            }
            backupConfigV2ModifyProfile(userId);
            File target = StringUtil.isEmpty(userId) ? getDefaultConfigV2File() : getConfigV2File(userId);
            copyReplace(source, target);
            return true;
        } catch (Throwable t) {
            Log.printStackTrace(FileUtil.class.getSimpleName(), t);
            return false;
        }
    }

    private static void copyReplace(File source, File target) throws IOException {
        File parent = target.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Files.copy(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } else {
            try (InputStream in = new FileInputStream(source);
                 OutputStream out = new FileOutputStream(target)) {
                byte[] buffer = new byte[8192];
                int len;
                while ((len = in.read(buffer)) > 0) {
                    out.write(buffer, 0, len);
                }
            }
        }
    }
    
    /**
     * 获取备份根目录（sesame/bak）
     */
    public static File getBackupDirectoryFile() {
        File mainDir = getMainDirectoryFile();
        File backupDir = new File(mainDir, BACKUP_DIR_NAME);
        if (!backupDir.exists()) {
            backupDir.mkdirs(); // 不存在则创建
        }
        return backupDir;
    }
    
    /**
     * 生成备份文件的后缀（A/B/C...）
     *
     * @param index 索引（0=A,1=B,2=C...）
     */
    public static String getBackupSuffix(int index) {
        return String.valueOf((char) ('A' + index));
    }
    
    /**
     * 检查指定用户当天是否已备份过config_v2
     *
     * @param userId 用户ID（空则为默认用户）
     */
    public static boolean isConfigV2BackedUpTodayForUser(String userId) {
        // 仅检查前两个「按天备份」配置文件
        for (int slot = 1; slot <= PROFILE_DAILY_COUNT; slot++) {
            File backupFile = getBackupProfileFile(userId, slot);
            if (backupFile.exists() && isFileModifiedToday(backupFile)) {
                return true; // 当天已有备份
            }
        }
        return false;
    }
    
    /**
     * 判断文件是否为当天修改（复用项目日志工具的日期格式化）
     */
    private static boolean isFileModifiedToday(File file) {
        long fileLastModified = file.lastModified();
        // 防护：文件不存在/无修改时间
        if (fileLastModified == 0L) {
            return false;
        }
        // 复用 Log 类的线程安全日期格式化器
        SimpleDateFormat dateFormat = Log.DATE_FORMAT_THREAD_LOCAL.get();
        if (dateFormat == null) {
            dateFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
        }
        // 格式化文件修改日期和当前日期
        String fileDate = dateFormat.format(new Date(fileLastModified));
        String todayDate = dateFormat.format(new Date());
        // 对比日期字符串
        return fileDate.equals(todayDate);
    }
    
    /**
     * 找到指定用户下「下一个要使用的备份文件」（按A→B→C顺序，循环覆盖）
     * 核心修改：不再找最早修改的文件，而是按后缀顺序分配
     *
     * @param userId 用户ID（空则为默认用户）
     */
    private static File findNextBackupFileForUser(String userId) {
        String safeUserId = StringUtil.isEmpty(userId) ? "default" : userId;
        File backupDir = getBackupDirectoryFile();
        int maxCount = getBackupMaxCountFromConfig(); // 动态获取份数
        
        // 步骤1：遍历所有后缀（A→B→C），找到第一个「不存在」的文件
        for (int i = 0; i < maxCount; i++) {
            String suffix = getBackupSuffix(i);
            File file = new File(backupDir, BACKUP_FILE_PREFIX + safeUserId + "_" + suffix + BACKUP_FILE_EXT);
            if (!file.exists()) {
                return file; // 找到未使用的后缀，返回该文件
            }
        }
        
        // 步骤2：所有后缀都已使用，找到「修改时间最早」的后缀文件（循环覆盖）
        // （注：这里保留时间排序是为了循环时覆盖最早的，保证A→B→C→A的逻辑）
        File oldestFile = null;
        long oldestTime = Long.MAX_VALUE;
        for (int i = 0; i < maxCount; i++) {
            String suffix = getBackupSuffix(i);
            File file = new File(backupDir, BACKUP_FILE_PREFIX + safeUserId + "_" + suffix + BACKUP_FILE_EXT);
            long fileTime = file.lastModified();
            if (fileTime < oldestTime) {
                oldestTime = fileTime;
                oldestFile = file;
            }
        }
        
        // 兜底：理论上不会为空，因为步骤1已确认所有文件都存在
        return oldestFile != null ? oldestFile : new File(backupDir, BACKUP_FILE_PREFIX + safeUserId + "_A" + BACKUP_FILE_EXT);
    }
    
    /**
     * 写盘前的即时快照（覆盖式，不受「每日一次」限制）：与 backupConfigV2WithRolling 的
     * 每日滚动备份解耦，保证每次覆盖配置前都留有一份上一版，写坏时可回退。
     */
    public static void backupConfigV2BeforeWrite(String userId) {
        try {
            File originalFile = StringUtil.isEmpty(userId) ? getDefaultConfigV2File() : getConfigV2File(userId);
            if (!originalFile.exists()) {
                return;
            }
            File prevFile = new File(originalFile.getParentFile(), "config_v2.prev.json");
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Files.copy(originalFile.toPath(), prevFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (Exception e) {
            Log.printStackTrace(FileUtil.class.getSimpleName(), e);
        }
    }

    /**
     * 执行用户config_v2的n天滚动备份（每日一次，按A→B→C顺序循环）
     *
     * @param userId 用户ID（空则为默认用户）
     */
    public static void backupConfigV2WithRolling(String userId) {
        // 1. 校验：当天已备份则跳过
        if (isConfigV2BackedUpTodayForUser(userId)) {
            return;
        }
        // 2. 获取原配置文件
        File originalFile = StringUtil.isEmpty(userId) ? getDefaultConfigV2File() : getConfigV2File(userId);
        if (!originalFile.exists()) {
            Log.error("原配置文件不存在，跳过备份: " + originalFile.getPath());
            return;
        }
        // 3. 前两个配置文件按天滚动覆盖（优先空槽，其次覆盖最早的）
        File targetFile = findNextProfileFile(userId, 1, PROFILE_DAILY_COUNT);
        try {
            copyReplace(originalFile, targetFile);
            Log.record("按天备份🔄" + targetFile.getName() + "#用户:"
                    + (StringUtil.isEmpty(userId) ? "default" : io.github.lovesky.sesame.util.idMap.UserIdMap.getAccountLabel(userId)));
        } catch (Exception e) {
            Log.printStackTrace(FileUtil.class.getSimpleName(), e);
            Log.error("备份失败|用户: " + (StringUtil.isEmpty(userId) ? "default" : userId) + "|原因: " + e.getMessage());
        }
    }

    /**
     * 查找最新的备份文件（优先新 5 个配置文件，兼容旧 A/B/C 命名）
     * @param userId 用户ID
     * @return 最新的备份文件
     */
    public static File findLatestBackupFile(String userId) {
        String safeUserId = StringUtil.isEmpty(userId) ? "default" : userId;
        File backupDir = getBackupDirectoryFile();
        File latestFile = null;
        long latestTime = 0;
        for (int slot = 1; slot <= PROFILE_TOTAL; slot++) {
            File file = getBackupProfileFile(userId, slot);
            if (file.exists()) {
                long fileTime = file.lastModified();
                if (fileTime > latestTime) {
                    latestTime = fileTime;
                    latestFile = file;
                }
            }
        }
        // 兼容旧版本备份文件 config_v2_<uid>_A..Z.json
        for (int i = 0; i < 26; i++) {
            String suffix = getBackupSuffix(i);
            File file = new File(backupDir, BACKUP_FILE_PREFIX + safeUserId + "_" + suffix + BACKUP_FILE_EXT);
            if (file.exists()) {
                long fileTime = file.lastModified();
                if (fileTime > latestTime) {
                    latestTime = fileTime;
                    latestFile = file;
                }
            }
        }
        return latestFile;
    }
    
    @SuppressWarnings("deprecation")
    private static File getMainDirectoryFile() {
        String storageDirStr = Environment.getExternalStorageDirectory() + File.separator + "Android" + File.separator + "media" + File.separator + ClassUtil.PACKAGE_NAME;
        File storageDir = new File(storageDirStr);
        File mainDir = new File(storageDir, CONFIG_DIRECTORY_NAME);
        if (mainDir.exists()) {
            if (mainDir.isFile()) {
                mainDir.delete();
                mainDir.mkdirs();
            }
        }
        else {
            mainDir.mkdirs();
            /*File oldDirectory = new File(Environment.getExternalStorageDirectory(), CONFIG_DIRECTORY_NAME);
            if (oldDirectory.exists()) {
                File deprecatedFile = new File(oldDirectory, "deprecated");
                if (!deprecatedFile.exists()) {
                    copyFile(oldDirectory, mainDirectory, "config.json");
                    copyFile(oldDirectory, mainDirectory, "friendId.list");
                    copyFile(oldDirectory, mainDirectory, "cooperationId.list");
                    copyFile(oldDirectory, mainDirectory, "reserveId.list");
                    copyFile(oldDirectory, mainDirectory, "statistics.json");
                    copyFile(oldDirectory, mainDirectory, "cityCode.json");
                    try {
                        deprecatedFile.createNewFile();
                    } catch (Throwable ignored) {
                    }
                }
            }*/
        }
        return mainDir;
    }
    
    private static File getLogDirectoryFile() {
        File logDir = new File(MAIN_DIRECTORY_FILE, "log");
        if (logDir.exists()) {
            if (logDir.isFile()) {
                logDir.delete();
                logDir.mkdirs();
            }
        }
        else {
            logDir.mkdirs();
        }
        return logDir;
    }
    
    private static File getConfigDirectoryFile() {
        File configDir = new File(MAIN_DIRECTORY_FILE, "config");
        if (configDir.exists()) {
            if (configDir.isFile()) {
                configDir.delete();
                configDir.mkdirs();
            }
        }
        else {
            configDir.mkdirs();
        }
        return configDir;
    }
    
    public static File getUserConfigDirectoryFile(String userId) {
        File configDir = getUserDataDirectoryFile(userId);
        if (configDir.exists()) {
            if (configDir.isFile()) {
                configDir.delete();
                configDir.mkdirs();
            }
        }
        else {
            configDir.mkdirs();
        }
        return configDir;
    }
    
    public static File getDefaultConfigV2File() {
        return new File(MAIN_DIRECTORY_FILE, "config_v2.json");
    }

    /** 全局配置：所有选择“全局模式”的账号共用 */
    public static File getGlobalConfigV2File() {
        return new File(MAIN_DIRECTORY_FILE, "global_config_v2.json");
    }

    public static boolean setGlobalConfigV2File(String json) {
        return write2File(json, getGlobalConfigV2File());
    }
    
    public static boolean setDefaultConfigV2File(String json) {
        return write2File(json, new File(MAIN_DIRECTORY_FILE, "config_v2.json"));
    }
    
    public static File getConfigV2File(String userId) {
        File file = getFile(getUserDataDirectoryFile(userId), "config_v2.json");
        if (!file.exists() && isSafeUserId(userId)) {
            File oldFile = new File(CONFIG_DIRECTORY_FILE, "config_v2-" + userId + ".json");
            if (oldFile.exists()) {
                if (write2File(readFromFile(oldFile), file)) {
                    oldFile.delete();
                }
                else {
                    file = oldFile;
                }
            }
        }
        return file;
    }
    
    public static boolean setConfigV2File(String userId, String json) {
        return write2File(json, getFile(getUserDataDirectoryFile(userId), "config_v2.json"));
    }
    
    public static File getTokenConfigFile() {
        return new File(MAIN_DIRECTORY_FILE, "token_config.json");
    }

    /**
     * 本地 HTTP 服务的鉴权令牌文件：首次启动随机生成，之后各次启动复用同一份
     * （硬编码在源码里会随公开分发的 APK 一起泄漏）。
     */
    public static File getHttpTokenFile() {
        return new File(MAIN_DIRECTORY_FILE, "http_token.txt");
    }
    
    public static boolean setTokenConfigFile(String json) {
        return write2File(json, new File(MAIN_DIRECTORY_FILE, "token_config.json"));
    }
    
    /**
     * 账号序号映射文件（uid -> 账号N 的 N）：首次出现时分配并持久化，只增不改，
     * 保证历史日志里的「账号N」与配置页显示的序号始终指向同一账号。
     */
    public static File getAccountIndexFile() {
        return getFile(MAIN_DIRECTORY_FILE, "accountIndex.json");
    }

    /** 账号生成时间映射（uid -> 首次出现时间戳），用于按生成时间重排账号序号 */
    public static File getAccountCreatedAtFile() {
        return getFile(MAIN_DIRECTORY_FILE, "accountCreatedAt.json");
    }
    
    public static File getSelfIdFile(String userId) {
        return getFile(getUserDataDirectoryFile(userId), "self.json");
    }
    
    public static File getFriendIdMapFile(String userId) {
        return getFile(getUserDataDirectoryFile(userId), "friend.json");
    }

    public static File getGameSpecsFile(String userId) {
        return getFile(getUserDataDirectoryFile(userId), "gameSpecs.json");
    }
    
    public static File runtimeInfoFile(String userId) {
        return ensureFileExists(getFile(getUserDataDirectoryFile(userId), "runtimeInfo.json"));
    }
    
    public static File getCooperationIdMapFile(String userId) {
        return getFile(getUserDataDirectoryFile(userId), "cooperation.json");
    }
    
    public static File getVitalityBenefitIdMap(String userId) {
        return getFile(getUserDataDirectoryFile(userId), "vitalityBenefit.json");
    }
    
    public static File getGameCenterMallItemMap(String userId) {
        return getFile(getUserDataDirectoryFile(userId), "gameCenterMallItem.json");
    }

    /** 健康岛红包碎片兑换：自动抓取到的可兑换礼品 ID/名称（按账号保存） */
    public static File getHealthIslandGiftMap(String userId) {
        return getFile(getUserDataDirectoryFile(userId), "healthIslandGift.json");
    }
    
    public static File getFarmOrnamentsIdMapFile(String userId) {
        return getFile(getUserDataDirectoryFile(userId), "farmOrnaments.json");
    }
    
    public static File getMemberBenefitIdMapFile(String userId) {
        return getFile(getUserDataDirectoryFile(userId), "memberBenefit.json");
    }

    public static File getMemberBenefitDetailMapFile(String userId) {
        return getFile(getUserDataDirectoryFile(userId), "memberBenefitDetail.json");
    }
    
    public static File getPromiseSimpleTemplateIdMapFile(String userId) {
        return getFile(getUserDataDirectoryFile(userId), "promiseSimpleTemplate.json");
    }
    
    /**
     * 账号数据目录：userId 为空（「默认」配置）时回退到主目录，避免 {@code new File(dir, null)} 抛 NPE。
     * <p>uid 不合法时同样回退主目录：宁可落到共享目录，也不能让 {@code ..} 拼出目录之外的路径。
     */
    private static File getUserDataDirectoryFile(String userId) {
        if (!isSafeUserId(userId)) {
            return MAIN_DIRECTORY_FILE;
        }
        return new File(CONFIG_DIRECTORY_FILE, userId);
    }

    /** uid 能否安全用作目录名（空 uid 表示「默认」配置，走主目录回退） */
    private static boolean isSafeUserId(String userId) {
        return userId != null && USER_ID_PATTERN.matcher(userId).matches();
    }

    /**
     * 取文件助手的公共实现：路径同名处若被历史脏数据占成了目录，先删掉再返回。
     * <p>原先每个 getXxxFile 都抄一遍「new File + exists/isDirectory/delete + return」，
     * 现在统一走这里，各 getter 只剩一行。
     * <p>⚠️ 方法体必须自己 {@code new File(...)}：2026-09-18 批量改写时曾把它改成调用自身
     * （`File file = getFile(dir, name);`），实机启动即 StackOverflowError（栈里几千帧 getFile）。
     * 改这里请务必保留真实的文件构造。
     */
    private static File getFile(File dir, String name) {
        File file = new File(dir, name);
        if (file.exists() && file.isDirectory()) {
            file.delete();
        }
        return file;
    }

    /**
     * 运行时/日志类文件首次使用时需要真正落地一个空文件（否则后续写入/追加会失败）。
     * <p>原先每个 getXxxLogFile 都抄一遍「不存在则 createNewFile + 吞异常」，统一走这里。
     * <p>⚠️ 同理：这里必须自己做 exists/createNewFile，不能改成调用自身。
     */
    private static File ensureFileExists(File file) {
        if (!file.exists()) {
            try {
                file.createNewFile();
            } catch (Throwable t) {
                // 建不出空文件不致命（后续写入会各自报错），但要留痕，否则只看到「写不进去」
                Log.debug(TAG + " 建文件失败: " + file.getName() + " " + t);
            }
        }
        return file;
    }

    public static File getStatusFile(String userId) {
        return getFile(getUserDataDirectoryFile(userId), "status.json");
    }
    
    /**
     * 账号维度的统计文件；userId 为空时回退主目录（与 {@link #getStatusFile} 同构）。
     * <p>统计必须按账号分文件：全局单文件时切号会把上一个账号的日/月值带到新账号。
     */
    public static File getStatisticsFile(String userId) {
        return getFile(getUserDataDirectoryFile(userId), "statistics.json");
    }

    /** 未按账号分目录的旧统计文件：只作一次性迁移的来源，迁完不再使用 */
    public static File getLegacyStatisticsFile() {
        return getFile(MAIN_DIRECTORY_FILE, "statistics.json");
    }

    /**
     * 已有统计文件的账号 uid（界面按账号分页展示用），按目录名排序保证顺序稳定。
     * <p>同时用于判断旧的全局文件还能不能当迁移来源：已有账号落过盘就不该再让别的账号继承它。
     */
    public static List<String> listAccountStatisticsUids() {
        List<String> uids = new ArrayList<>();
        File[] dirs = CONFIG_DIRECTORY_FILE.listFiles();
        if (dirs == null) {
            return uids;
        }
        Arrays.sort(dirs, Comparator.comparing(File::getName));
        for (File dir : dirs) {
            if (dir.isDirectory() && !dir.getName().startsWith(".")
                    && new File(dir, "statistics.json").exists()) {
                uids.add(dir.getName());
            }
        }
        return uids;
    }
    
    public static File getTreeIdMapFile() {
        return getFile(MAIN_DIRECTORY_FILE, "tree.json");
    }
    
    public static File getReserveIdMapFile() {
        return getFile(MAIN_DIRECTORY_FILE, "reserve.json");
    }
    
    public static File getAnimalIdMapFile() {
        return getFile(MAIN_DIRECTORY_FILE, "animal.json");
    }
    
    public static File getMarathonIdMapFile() {
        return getFile(MAIN_DIRECTORY_FILE, "marathon.json");
    }
    
    public static File getNewAncientTreeIdMapFile() {
        return getFile(MAIN_DIRECTORY_FILE, "newAncientTree.json");
    }
    
    public static File getPlantSceneIdMapFile() {
        return getFile(MAIN_DIRECTORY_FILE, "PlantScene.json");
    }
    
    public static File getrpcRequestMapFile() {
        return getFile(MAIN_DIRECTORY_FILE, "rpcRequest.json");
    }
    
    public static File getBeachIdMapFile() {
        return getFile(MAIN_DIRECTORY_FILE, "beach.json");
    }
    
    public static File getForestHuntIdMapFile() {
        return getFile(MAIN_DIRECTORY_FILE, "ForestHunt.json");
    }
    
    public static File getMemberCreditSesameTaskListMapFile() {
        return getFile(MAIN_DIRECTORY_FILE, "MemberCreditSesameTask.json");
    }
    
    public static File getAntForestVitalityTaskListMapFile() {
        return getFile(MAIN_DIRECTORY_FILE, "AntForestVitalityTask.json");
    }
    
    public static File getAntForestHuntTaskListMapFile() {
        return getFile(MAIN_DIRECTORY_FILE, "AntForestHuntTask.json");
    }
    
    public static File getMonopolyTaskListMapFile() {
        return getFile(MAIN_DIRECTORY_FILE, "MonopolyTask.json");
    }
    
    public static File getAntFarmDoFarmTaskListMapFile() {
        return getFile(MAIN_DIRECTORY_FILE, "AntFarmDoFarmTask.json");
    }
    
    public static File getAntFarmDrawMachineTaskListMapFile() {
        return getFile(MAIN_DIRECTORY_FILE, "AntFarmDrawMachineTask.json");
    }

    public static File getAntDodoTaskListMapFile() {
        return getFile(MAIN_DIRECTORY_FILE, "AntDodoTask.json");
    }

    public static File getAntOceanAntiepTaskListMapFile() {
        return getFile(MAIN_DIRECTORY_FILE, "AntOceanAntiepTask.json");
    }

    public static File getAntOceanFishBlackListMapFile() {
        return getFile(MAIN_DIRECTORY_FILE, "AntOceanFishBlack.json");
    }
    
    public static File getAntOrchardTaskListMapFile() {
        return getFile(MAIN_DIRECTORY_FILE, "AntOrchardTask.json");
    }

    public static File getOrchardChouChouLeTaskListMapFile() {
        return getFile(MAIN_DIRECTORY_FILE, "OrchardChouChouLeTask.json");
    }

    public static File getWelfareFundTaskListMapFile() {
        return getFile(MAIN_DIRECTORY_FILE, "WelfareFundTask.json");
    }

    public static File getGoldTicketTaskListMapFile() {
        return getFile(MAIN_DIRECTORY_FILE, "GoldTicketTask.json");
    }

    public static File getGoldenBeansTaskListMapFile() {
        return getFile(MAIN_DIRECTORY_FILE, "GoldenBeansTask.json");
    }

    public static File getGoldenBeansMallItemMapFile() {
        return getFile(MAIN_DIRECTORY_FILE, "GoldenBeansMallItem.json");
    }
    
    /** 自动拉黑记录（含日期），用于"超期自动解禁重试" */
    public static File getAutoBlackListMapFile() {
        return getFile(MAIN_DIRECTORY_FILE, "AutoBlackList.json");
    }
    
    public static File getAntStallTaskListMapFile() {
        return getFile(MAIN_DIRECTORY_FILE, "AntStallTask.json");
    }
    
    public static File getAntSportsTaskListMapFile() {
        return getFile(MAIN_DIRECTORY_FILE, "AntSportsTask.json");
    }

    public static File getPathThemeMapListMapFile() {
        return getFile(MAIN_DIRECTORY_FILE, "PathThemeMapList.json");
    }
    
    public static File getAntMemberTaskListMapFile() {
        return getFile(MAIN_DIRECTORY_FILE, "AntMemberTask.json");
    }

    public static File getAntMemberAdTaskListMapFile() {
        return getFile(MAIN_DIRECTORY_FILE, "AntMemberAdTask.json");
    }
    
    public static File getExportedStatisticsFile() {
        String storageDirStr = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS) + File.separator + CONFIG_DIRECTORY_NAME;
        File storageDir = new File(storageDirStr);
        if (!storageDir.exists()) {
            storageDir.mkdirs();
        }
        File exportedStatisticsFile = getFile(storageDir, "statistics.json");
        return exportedStatisticsFile;
    }
    
    public static File getFriendWatchFile() {
        String uid = io.github.lovesky.sesame.util.idMap.UserIdMap.getCurrentUid();
        if (uid == null || uid.isEmpty()) {
            return new File(MAIN_DIRECTORY_FILE, "friendWatch.json");
        }
        return getFile(getUserConfigDirectoryFile(uid), "friendWatch.json");
    }

    /** 指定账号的好友统计文件（控制台进程按账号查看时使用） */
    public static File getFriendWatchFile(String userId) {
        if (!isSafeUserId(userId)) {
            return new File(MAIN_DIRECTORY_FILE, "friendWatch.json");
        }
        return getFile(getUserConfigDirectoryFile(userId), "friendWatch.json");
    }

    /**
     * 推断当前账号 UID。控制台进程（设置页、日志页）拿不到支付宝进程里的
     * UserIdMap.currentUid，退回配置目录取最近修改的纯数字账号目录。
     */
    public static String resolveCurrentUserId() {
        try {
            String uid = io.github.lovesky.sesame.util.idMap.UserIdMap.getCurrentUid();
            if (uid != null && !uid.isEmpty()) {
                return uid;
            }
        } catch (Throwable ignored) {
        }
        try {
            File dir = CONFIG_DIRECTORY_FILE;
            File[] subs = dir == null ? null : dir.listFiles();
            if (subs != null) {
                File newest = null;
                for (File f : subs) {
                    if (!f.isDirectory()) {
                        continue;
                    }
                    String name = f.getName();
                    if (name.length() < 8 || !name.matches("\\d+")) {
                        continue;
                    }
                    if (newest == null || f.lastModified() > newest.lastModified()) {
                        newest = f;
                    }
                }
                if (newest != null) {
                    return newest.getName();
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** 1.2.2 及之前的全局好友统计文件（所有账号混在一起） */
    public static File getLegacyFriendWatchFile() {
        return new File(MAIN_DIRECTORY_FILE, "friendWatch.json");
    }

    public static File getMiniGameTaskTableFile() {
        return getFile(MAIN_DIRECTORY_FILE, "miniGameTaskTable.json");
    }

    public static File getMiniGameTaskListMapFile() {
        return getFile(MAIN_DIRECTORY_FILE, "miniGameTaskListMap.json");
    }

    public static File getMiniGameTaskIconMapFile() {
        return getFile(MAIN_DIRECTORY_FILE, "miniGameTaskIconMap.json");
    }

    public static File getAntFarmChickenChefTaskListMapFile() {
        return getFile(MAIN_DIRECTORY_FILE, "antFarmChickenChefTaskListMap.json");
    }

    public static File getAntOrchardDrawTaskListMapFile() {
        return getFile(MAIN_DIRECTORY_FILE, "antOrchardDrawTaskListMap.json");
    }

    public static File getFriendCleanupFile() {
        return getFile(MAIN_DIRECTORY_FILE, "friendCleanup.json");
    }

    public static File getFriendAddCandidatesFile() {
        return getFile(MAIN_DIRECTORY_FILE, "friendAddCandidates.json");
    }

    public static File getFriendAddStateFile() {
        return getFile(MAIN_DIRECTORY_FILE, "friendAddState.json");
    }

    /** 群好友功能抓到的群列表缓存（供设置页勾选）。 */
    public static File getFriendGroupListFile() {
        return getFile(MAIN_DIRECTORY_FILE, "friendGroupList.json");
    }
    
    public static File getWuaFile() {
        if (wuaFile == null) {
            wuaFile = new File(MAIN_DIRECTORY_FILE, "wua.list");
        }
        return wuaFile;
    }
    
    public static File exportFile(File file) {
        String exportDirStr = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS) + File.separator + CONFIG_DIRECTORY_NAME;
        File exportDir = new File(exportDirStr);
        if (!exportDir.exists()) {
            exportDir.mkdirs();
        }
        File exportFile = getFile(exportDir, file.getName());
        if (FileUtil.copyTo(file, exportFile)) {
            return exportFile;
        }
        return null;
    }
    
    public static File getCityCodeFile() {
        if (cityCodeFile == null) {
            cityCodeFile = getFile(MAIN_DIRECTORY_FILE, "cityCode.json");
        }
        return cityCodeFile;
    }
    
    public static File getRuntimeLogFile() {
        File runtimeLogFile = getFile(LOG_DIRECTORY_FILE, Log.getLogFileName("runtime"));
        return ensureFileExists(runtimeLogFile);
    }
    
    public static File getDebugLogFile() {
        File debugLogFile = getFile(LOG_DIRECTORY_FILE, Log.getLogFileName("debug"));
        return ensureFileExists(debugLogFile);
    }
    
    public static File getForestLogFile() {
        File forestLogFile = getFile(LOG_DIRECTORY_FILE, Log.getLogFileName("forest"));
        return ensureFileExists(forestLogFile);
    }
    
    public static File getFarmLogFile() {
        File farmLogFile = getFile(LOG_DIRECTORY_FILE, Log.getLogFileName("farm"));
        return ensureFileExists(farmLogFile);
    }
    
    public static File getOtherLogFile() {
        File otherLogFile = getFile(LOG_DIRECTORY_FILE, Log.getLogFileName("other"));
        return ensureFileExists(otherLogFile);
    }
    
    public static File getGoldenBeansLogFile() {
        File goldenBeansLogFile = getFile(LOG_DIRECTORY_FILE, Log.getLogFileName("goldenbeans"));
        return ensureFileExists(goldenBeansLogFile);
    }
    
    public static File getErrorLogFile() {
        File errorLogFile = getFile(LOG_DIRECTORY_FILE, Log.getLogFileName("error"));
        return ensureFileExists(errorLogFile);
    }

    public static File getTotalLogFile() {
        return ensureFileExists(getFile(LOG_DIRECTORY_FILE, Log.getLogFileName("total")));
    }

    public static File getInfoLogFile() {
        return ensureFileExists(getFile(LOG_DIRECTORY_FILE, Log.getLogFileName("info")));
    }

    public static File getModuleLogFile(String moduleCode) {
        return ensureFileExists(getFile(LOG_DIRECTORY_FILE,
                Log.getLogFileName("module-" + moduleCode)));
    }
    
    public static void clearLog() {
        File[] files = LOG_DIRECTORY_FILE.listFiles();
        if (files == null) {
            return;
        }
        SimpleDateFormat sdf = Log.DATE_FORMAT_THREAD_LOCAL.get();
        if (sdf == null) {
            sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
        }
        String today = sdf.format(new Date());
        for (File file : files) {
            String name = file.getName();
            // 保留当天的日志，以及隐藏的滚动写入锁文件（删掉会让跨进程写锁失效）；只清理前一天的旧文件
            if (name.endsWith(today + ".log") || (name.startsWith(".") && name.endsWith(".lock"))) {
                continue;
            }
            try {
                file.delete();
            }
            catch (Exception e) {
                Log.printStackTrace(e);
            }
        }
    }
    
    public static String readFromFile(File f) {
        if (!f.exists()) {
            return "";
        }
        if (!f.canRead()) {
            try {
                Toast.show(f.getName() + "没有读取权限！", true);
            } catch (Throwable t) {
                // LSPosed 未注入时（独立 APP 模式）XposedModule 不可用，忽略 Toast 报错
            }
            return "";
        }
        StringBuilder result = new StringBuilder();
        try (InputStreamReader isr = new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8)) {
            char[] chs = new char[1024];
            int len;
            while ((len = isr.read(chs)) >= 0) {
                result.append(chs, 0, len);
            }
        }
        catch (Throwable t) {
            Log.printStackTrace(TAG, t);
        }
        return result.toString();
    }
    
    public static boolean write2File(String s, File f) {
        // 只对"已存在"的文件做可写性检查：File.canWrite() 对不存在的路径恒为 false
        // （access() 返回 ENOENT），无条件检查会让所有新文件都写不出来并误报没有写入权限。
        if (f.exists() && !f.canWrite()) {
            try {
                Toast.show(f.getAbsoluteFile() + "没有写入权限！", true);
            } catch (Throwable t) {
                // 「没有写入权限」已由返回 false 传达，Toast 失败只做低优先级留痕
                Log.debug("Toast 提示失败(没有写入权限): " + t);
            }
            return false;
        }
        if (f.isDirectory()) {
            f.delete();
        }
        f.getParentFile().mkdirs();
        // 临时文件名带上进程/线程/纳秒：模块 App 与注入进程可能同时写同一个文件，
        // 固定名 tmp 会被两方交叉写入，替换后得到的是损坏的目标文件
        File tmpFile = new File(f.getParentFile(), f.getName() + ".tmp"
                + android.os.Process.myPid() + "-" + Thread.currentThread().getId() + "-" + System.nanoTime());
        boolean written = false;
        boolean success = false;
        try {
            OutputStreamWriter osw = new OutputStreamWriter(new FileOutputStream(tmpFile), StandardCharsets.UTF_8);
            try {
                osw.write(s);
                osw.flush();
                written = true;
            } finally {
                try {
                    osw.close();
                } catch (Throwable t) {
                    // 关闭失败说明数据可能没落全，按失败处理（原文件不动）
                    written = false;
                    Log.printStackTrace(TAG, t);
                }
            }
        } catch (Throwable t) {
            Log.printStackTrace(TAG, t);
        }
        if (written) {
            // rename() 自身就能原子覆盖目标文件，**不要先删原文件**：
            // 删除与重命名之间目标处于"不存在"状态，此刻进程被杀就等于配置丢了
            success = tmpFile.renameTo(f);
            if (!success) {
                // renameTo 在个别挂载点上会失败：退回 REPLACE_EXISTING
                // （不带 ATOMIC_MOVE —— 不支持原子移动的文件系统会直接抛异常）
                try {
                    java.nio.file.Files.move(tmpFile.toPath(), f.toPath(),
                            java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    success = true;
                } catch (Throwable t) {
                    Log.printStackTrace(TAG, t);
                }
            }
        }
        if (!success && tmpFile.exists()) {
            // 替换失败：删掉临时文件，保留原文件（原实现是先删原文件，两次都失败就啥都不剩）
            tmpFile.delete();
        }
        return success;
    }
    
    /**
     * 首次安装时把旧模块当天的日志追加到本模块当天日志，便于升级后直接查看历史。
     * 只读旧目录，不改动/删除旧文件；用标记文件保证只执行一次。
     */
    public static synchronized void importLegacyTodayLogs() {
        try {
            File marker = new File(MAIN_DIRECTORY_FILE, ".legacy_today_logs_imported");
            if (marker.exists()) {
                return;
            }
            if (marker.getParentFile() != null) {
                marker.getParentFile().mkdirs();
            }
            // 原子抢标记：UI 进程与注入进程同时启动时只让一个执行
            if (!marker.createNewFile()) {
                return;
            }
            File media = MAIN_DIRECTORY_FILE.getParentFile();
            if (media == null) {
                return;
            }
            String today = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault())
                    .format(new java.util.Date());
            String[] dirs = {"sesame-M", "sesame", "Sure-Xu"};
            int copied = 0;
            for (String dir : dirs) {
                File legacyLogDir = new File(new File(media, dir), "log");
                File[] files = legacyLogDir.listFiles();
                if (files == null || files.length == 0) {
                    continue;
                }
                for (File src : files) {
                    if (!src.isFile() || !src.getName().endsWith(today + ".log")) {
                        continue;
                    }
                    if (src.length() <= 0) {
                        continue;
                    }
                    File target = new File(LOG_DIRECTORY_FILE, src.getName());
                    String text = readFromFile(src);
                    if (text.isEmpty()) {
                        continue;
                    }
                    if (append2File(text, target)) {
                        copied++;
                    }
                }
            }
            if (marker.getParentFile() != null) {
                marker.getParentFile().mkdirs();
            }
            if (copied > 0) {
                Log.record("已导入旧模块当天日志 " + copied + " 个文件");
            }
        } catch (Throwable t) {
            Log.err(TAG, "importLegacyTodayLogs err:", t);
        }
    }

    public static boolean append2File(String s, File f) {        if (f.exists() && !f.canWrite()) {
            try {
                Toast.show(f.getAbsoluteFile() + "没有写入权限！", true);
            } catch (Throwable t) {
                // 「没有写入权限」已由返回 false 传达，Toast 失败只做低优先级留痕
                Log.debug("Toast 提示失败(没有写入权限): " + t);
            }
            return false;
        }
        boolean success = false;
        OutputStreamWriter osw = null;
        try {
            osw = new OutputStreamWriter(new FileOutputStream(f, true), StandardCharsets.UTF_8);
            osw.append(s);
            osw.flush();
            success = true;
        }
        catch (Throwable t) {
            Log.printStackTrace(TAG, t);
        }
        close(osw);
        return success;
    }
    
    public static boolean copyTo(File source, File dest) {
        try (FileInputStream fis = new FileInputStream(source);
             FileOutputStream fos = new FileOutputStream(createFile(dest))) {
            FileChannel inputChannel = fis.getChannel();
            FileChannel outputChannel = fos.getChannel();
            outputChannel.transferFrom(inputChannel, 0, inputChannel.size());
            return true;
        }
        catch (IOException e) {
            Log.printStackTrace(e);
        }
        return false;
    }
    
    public static boolean streamTo(InputStream source, OutputStream dest) {
        try {
            byte[] b = new byte[1024];
            int length;
            while ((length = source.read(b)) > 0) {
                dest.write(b, 0, length);
                dest.flush();
            }
            return true;
        }
        catch (IOException e) {
            Log.printStackTrace(e);
        }
        finally {
            try {
                if (source != null) {
                    source.close();
                }
            }
            catch (IOException e) {
                Log.printStackTrace(e);
            }
            try {
                if (dest != null) {
                    dest.close();
                }
            }
            catch (IOException e) {
                Log.printStackTrace(e);
            }
        }
        return false;
    }
    
    public static void close(Closeable c) {
        try {
            if (c != null) {
                c.close();
            }
        }
        catch (Throwable t) {
            Log.printStackTrace(TAG, t);
        }
    }
    
    public static File createFile(File file) {
        if (file.exists() && file.isDirectory()) {
            if (!file.delete()) {
                return null;
            }
        }
        if (!file.exists()) {
            try {
                File parentFile = file.getParentFile();
                if (parentFile != null) {
                    parentFile.mkdirs();
                }
                if (!file.createNewFile()) {
                    return null;
                }
            }
            catch (Exception e) {
                Log.printStackTrace(e);
                return null;
            }
        }
        return file;
    }
    
    public static File createDirectory(File file) {
        if (file.exists() && file.isFile()) {
            if (!file.delete()) {
                return null;
            }
        }
        if (!file.exists()) {
            try {
                if (!file.mkdirs()) {
                    return null;
                }
            }
            catch (Exception e) {
                Log.printStackTrace(e);
                return null;
            }
        }
        return file;
    }
    
    public static Boolean clearFile(File file) {
        if (file.exists()) {
            OutputStreamWriter fileWriter = null;
            try {
                fileWriter = new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8);
                fileWriter.write("");
                fileWriter.flush();
                return true;
            }
            catch (IOException e) {
                Log.printStackTrace(e);
            }
            finally {
                try {
                    if (fileWriter != null) {
                        fileWriter.close();
                    }
                }
                catch (IOException e) {
                    Log.printStackTrace(e);
                }
            }
        }
        return false;
    }
    
    /**
     * 清空某类日志：截断日志目录下该类别所有日期文件（保留文件本身，避免破坏已打开的句柄）
     *
     * @param logName 日志类别名，如 runtime/record/forest/farm/other/debug/error
     */
    public static void clearLog(String logName) {
        try {
            File[] files = LOG_DIRECTORY_FILE.listFiles();
            if (files == null) {
                return;
            }
            for (File f : files) {
                if (f.isFile() && f.getName().startsWith(logName + ".")) {
                    clearFile(f);
                }
            }
        } catch (Throwable t) {
            Log.debug(TAG + " 清空日志失败: " + logName + " " + t);
        }
    }

    public static Boolean deleteFile(File file) {
        if (!file.exists()) {
            return false;
        }
        if (file.isFile()) {
            return file.delete();
        }
        File[] files = file.listFiles();
        if (files == null) {
            return file.delete();
        }
        for (File innerFile : files) {
            deleteFile(innerFile);
        }
        return file.delete();
    }


    /* ==== Sesame-M 1.5.8：账号删除/宿主锁/厨房任务缓存 ==== */

    /** 上一次 deleteAccount 失败原因（供界面提示，不从日志里翻） */
    private static volatile String lastDeleteError = "";

    public static String getLastDeleteError() {
        return lastDeleteError == null ? "" : lastDeleteError;
    }

    /** 能否安全作为配置目录的直接子目录名：允许中文/空格等历史遗留目录名，只挡住路径穿越 */
    private static boolean isSafeConfigDirName(String name) {
        return name != null && !name.isEmpty()
                && !".".equals(name) && !"..".equals(name)
                && name.indexOf('/') < 0 && name.indexOf('\\') < 0 && name.indexOf('\0') < 0;
    }

    public static boolean deleteAccount(String userId) {
        lastDeleteError = "";
        // 旧实现用 uid 白名单校验目录名：极端情况下配置目录里出现非白名单命名的目录
        // （历史版本/中文目录/其他应用写入）会被判成无效账号标红，却因为校验不通过永远删不掉。
        // 这里改为只校验「是配置目录的直接子项」，并做 canonical 路径越界检查。
        if (!isSafeConfigDirName(userId)) {
            lastDeleteError = "目录名不合法";
            return false;
        }
        File accountDir = new File(CONFIG_DIRECTORY_FILE, userId);
        try {
            File canonicalParent = new File(CONFIG_DIRECTORY_FILE.getCanonicalPath());
            File canonicalTarget = accountDir.getCanonicalFile();
            if (!canonicalParent.equals(canonicalTarget.getParentFile()) || canonicalParent.equals(canonicalTarget)) {
                lastDeleteError = "目录路径越界";
                return false;
            }
        } catch (Throwable t) {
            lastDeleteError = "目录路径解析失败";
            Log.printStackTrace(TAG, t);
            return false;
        }
        boolean ok = deleteRecursively(accountDir);
        if (accountDir.exists()) {
            // 极端情况兜底：目录里有删除不掉的文件（跨 UID / 权限异常 / 被占用）时，
            // 尝试把残留目录改名成隐藏墓碑，设置页会忽略隐藏目录，等于从列表里强制移除。
            File tombstone = new File(CONFIG_DIRECTORY_FILE,
                    ".deleted_" + userId + "_" + System.currentTimeMillis());
            boolean renamed = false;
            for (int attempt = 0; attempt < 2 && !renamed; attempt++) {
                try {
                    renamed = accountDir.renameTo(tombstone);
                } catch (Throwable ignored) {
                }
                if (!renamed && attempt == 0) {
                    try {
                        Thread.sleep(120L);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                    deleteRecursively(accountDir);
                }
            }
            if (renamed) {
                Log.i(TAG, "deleteAccount 目录无法彻底删除，已改名隐藏: " + tombstone.getName());
                ok = true;
            } else {
                ok = !accountDir.exists();
                if (!ok) {
                    lastDeleteError = "目录文件无法删除（可能缺少「所有文件访问权限」或文件被占用）";
                    Log.i(TAG, "deleteAccount 删除失败: " + accountDir.getAbsolutePath());
                    return false;
                }
            }
        }
        File[] backups = getBackupDirectoryFile().listFiles();
        if (backups != null) {
            String prefix = BACKUP_FILE_PREFIX + userId + "_";
            for (File backup : backups) {
                if (backup.isFile() && backup.getName().startsWith(prefix) && !deleteFileWithRetry(backup)) {
                    ok = false;
                }
            }
        }
        // 旧版未分目录的配置：留着的话下次加载会把它迁移回来
        File legacyFile = new File(CONFIG_DIRECTORY_FILE, "config_v2-" + userId + ".json");
        if (legacyFile.exists() && !deleteFileWithRetry(legacyFile)) {
            ok = false;
        }
        // 兼容旧 A-Z 备份文件（新 P1-P5 已在上方按前缀一并删除）
        if (backups != null) {
            for (int i = 0; i < 26; i++) {
                File legacyBackup = new File(getBackupDirectoryFile(),
                        BACKUP_FILE_PREFIX + userId + "_" + getBackupSuffix(i) + BACKUP_FILE_EXT);
                if (legacyBackup.exists() && !deleteFileWithRetry(legacyBackup)) {
                    ok = false;
                }
            }
        }
        // 删除该账号残留的全局登记信息：账号序号/生成时间、全局配置模式标记
        try {
            io.github.lovesky.sesame.util.idMap.UserIdMap.onAccountDeleted(userId);
        } catch (Throwable t) {
            Log.printStackTrace(TAG, t);
        }
        try {
            io.github.lovesky.sesame.data.AppConfig.INSTANCE.removeAccountConfigMode(userId);
        } catch (Throwable t) {
            Log.printStackTrace(TAG, t);
        }
        return ok;
    }

    private static boolean deleteFileWithRetry(File file) {
        if (file == null || !file.exists()) {
            return true;
        }
        for (int attempt = 0; attempt < 3 && file.exists(); attempt++) {
            try {
                if (file.delete()) {
                    return true;
                }
            } catch (Throwable ignored) {
            }
            try {
                if (Files.deleteIfExists(file.toPath())) {
                    return true;
                }
            } catch (Throwable ignored) {
            }
            if (attempt < 2) {
                try {
                    Thread.sleep(60L);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
        return !file.exists();
    }

    private static boolean deleteRecursively(File file) {
        if (file == null || !file.exists()) {
            return true;
        }
        boolean ok = true;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children == null) {
                // 目录不可读/被占用：无法列出子项，后续 rename 墓碑兜底
                return false;
            }
            for (File child : children) {
                ok = deleteRecursively(child) && ok;
            }
        }
        return deleteFileWithRetry(file) && ok;
    }

    private static final String HOST_LOCK_FILE_NAME = "host.lock";
    private static RandomAccessFile hostLockRaf;
    private static FileLock hostLock;

    public static File getHostLockFile() {
        return new File(MAIN_DIRECTORY_FILE, HOST_LOCK_FILE_NAME);
    }

    public static boolean isHostRunning() {
        File lockFile = getHostLockFile();
        RandomAccessFile raf = null;
        FileChannel channel = null;
        FileLock lock = null;
        try {
            File dir = lockFile.getParentFile();
            if (dir != null && !dir.exists()) {
                dir.mkdirs();
            }
            raf = new RandomAccessFile(lockFile, "rw");
            channel = raf.getChannel();
            lock = channel.tryLock();
            return lock == null;
        } catch (OverlappingFileLockException e) {
            // 本进程已持有（正常不会发生），按「在运行」处理更安全
            return true;
        } catch (Throwable t) {
            Log.printStackTrace(TAG, t);
            // 探测不了就当作在运行：宁可拒绝删除，也不要删了又被写回来
            return true;
        } finally {
            if (lock != null) {
                try {
                    lock.release();
                } catch (Throwable ignored) {
                }
            }
            if (channel != null) {
                try {
                    channel.close();
                } catch (Throwable ignored) {
                }
            }
            if (raf != null) {
                try {
                    raf.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    public static synchronized void acquireHostLock() {
        if (hostLock != null) {
            return;
        }
        // 模块 App 恰好在这一瞬间做探测时会短暂占锁，重试几次即可
        for (int i = 0; i < 3 && hostLock == null; i++) {
            RandomAccessFile raf = null;
            try {
                File lockFile = getHostLockFile();
                File dir = lockFile.getParentFile();
                if (dir != null && !dir.exists()) {
                    dir.mkdirs();
                }
                raf = new RandomAccessFile(lockFile, "rw");
                FileLock lock = raf.getChannel().tryLock();
                if (lock != null) {
                    hostLockRaf = raf;
                    hostLock = lock;
                    return;
                }
            } catch (Throwable t) {
                Log.printStackTrace(TAG, t);
            }
            if (raf != null) {
                try {
                    raf.close();
                } catch (Throwable ignored) {
                }
            }
            try {
                Thread.sleep(30);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    public static File getAntKitchenTaskListMapFile() {
        return getFile(MAIN_DIRECTORY_FILE, "AntKitchenTask.json");
    }
}
