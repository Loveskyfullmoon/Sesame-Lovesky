package io.github.lovesky.sesame.util.idMap;

import android.os.Handler;

import com.fasterxml.jackson.core.type.TypeReference;
import io.github.lovesky.sesame.util.XHelpers;
import lombok.Getter;

import io.github.lovesky.sesame.entity.UserEntity;
import io.github.lovesky.sesame.hook.ApplicationHook;
import io.github.lovesky.sesame.util.FileUtil;
import io.github.lovesky.sesame.util.JsonUtil;
import io.github.lovesky.sesame.util.Log;

import java.lang.reflect.Field;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class UserIdMap {
    
    private static final Map<String, UserEntity> userMap = new ConcurrentHashMap<>();
    
    private static final Map<String, UserEntity> readOnlyUserMap = Collections.unmodifiableMap(userMap);

    /** 通讯录好友表是否已载入完成；未载入时不能拿空 userMap 判定「不是好友」 */
    private static volatile boolean friendListLoaded = false;

    public static boolean isFriendListLoaded() {
        return friendListLoaded;
    }
    
    /** 当前账号；volatile：切号在别的线程发生，读方必须能看到最新值 */
    private static volatile String currentUid = null;

    public static String getCurrentUid() {
        return currentUid;
    }

    /** 当前登录用户 uid，尚未读取到时为 null */
    public static String getCurrentUserId() {
        return currentUid;
    }
    
    public static Map<String, UserEntity> getUserMap() {
        return readOnlyUserMap;
    }
    
    public static Set<String> getUserIdSet() {
        return userMap.keySet();
    }

    /**
     * uid -> 账号序号（从 1 开始）。序号按账号生成时间排序：
     * 删除账号后回收该序号并按剩余账号生成时间重新编号，新增账号同样按生成时间排在对应位置。
     */
    private static final Map<String, Integer> accountIndexMap = new ConcurrentHashMap<>();
    /** uid -> 账号首次出现（生成）时间戳 */
    private static final Map<String, Long> accountCreatedAtMap = new ConcurrentHashMap<>();
    private static volatile boolean accountIndexLoaded = false;

    private static synchronized void ensureAccountIndexLoaded() {
        if (accountIndexLoaded) {
            return;
        }
        try {
            String body = FileUtil.readFromFile(FileUtil.getAccountIndexFile());
            if (!body.isEmpty()) {
                Map<String, Integer> loaded = JsonUtil.parseObject(body, new TypeReference<Map<String, Integer>>() {
                });
                if (loaded != null) {
                    accountIndexMap.putAll(loaded);
                }
            }
        } catch (Exception e) {
            Log.printStackTrace(e);
        }
        try {
            String body = FileUtil.readFromFile(FileUtil.getAccountCreatedAtFile());
            if (!body.isEmpty()) {
                Map<String, Long> loaded = JsonUtil.parseObject(body, new TypeReference<Map<String, Long>>() {
                });
                if (loaded != null) {
                    accountCreatedAtMap.putAll(loaded);
                }
            }
        } catch (Exception e) {
            Log.printStackTrace(e);
        }
        // 老数据迁移：没有记录生成时间的账号按配置目录时间兜底，再按旧序号稳定排序
        for (Map.Entry<String, Integer> entry : accountIndexMap.entrySet()) {
            String uid = entry.getKey();
            if (accountCreatedAtMap.containsKey(uid)) {
                continue;
            }
            long fallback = 0L;
            try {
                java.io.File dir = new java.io.File(FileUtil.CONFIG_DIRECTORY_FILE, uid);
                if (dir.exists()) {
                    fallback = dir.lastModified();
                }
            } catch (Throwable ignored) {
            }
            if (fallback <= 0L) {
                fallback = (entry.getValue() == null ? 1 : entry.getValue()) * 1_000_000L;
            }
            accountCreatedAtMap.put(uid, fallback);
        }
        accountIndexLoaded = true;
    }

    private static void persistAccountIndexLocked() {
        try {
            FileUtil.write2File(JsonUtil.toJsonString(accountIndexMap), FileUtil.getAccountIndexFile());
            FileUtil.write2File(JsonUtil.toJsonString(accountCreatedAtMap), FileUtil.getAccountCreatedAtFile());
        } catch (Exception e) {
            Log.printStackTrace(e);
        }
    }

    /** 按账号生成时间升序重排 1..N，回收已删除账号留下的空号 */
    private static void reorderAccountIndexesLocked() {
        Map<String, Integer> oldIndexes = new HashMap<>(accountIndexMap);
        List<String> uids = new ArrayList<>(oldIndexes.keySet());
        // 生成时间缺失的用旧序号兜底，保证顺序稳定
        for (String uid : uids) {
            if (!accountCreatedAtMap.containsKey(uid)) {
                Integer old = oldIndexes.get(uid);
                accountCreatedAtMap.put(uid, (old == null ? 1 : old) * 1_000_000L);
            }
        }
        Collections.sort(uids, (a, b) -> {
            long ta = accountCreatedAtMap.getOrDefault(a, Long.MAX_VALUE);
            long tb = accountCreatedAtMap.getOrDefault(b, Long.MAX_VALUE);
            if (ta != tb) {
                return ta < tb ? -1 : 1;
            }
            int ia = oldIndexes.getOrDefault(a, Integer.MAX_VALUE);
            int ib = oldIndexes.getOrDefault(b, Integer.MAX_VALUE);
            return Integer.compare(ia, ib);
        });
        accountIndexMap.clear();
        int index = 1;
        for (String uid : uids) {
            accountIndexMap.put(uid, index++);
        }
        // 清理已不在账号列表里的生成时间记录
        accountCreatedAtMap.keySet().retainAll(accountIndexMap.keySet());
        persistAccountIndexLocked();
    }

    public static synchronized int getAccountIndex(String userId) {
        if (userId == null || userId.isEmpty()) {
            return -1;
        }
        ensureAccountIndexLoaded();
        Integer index = accountIndexMap.get(userId);
        if (index != null) {
            return index;
        }
        accountCreatedAtMap.putIfAbsent(userId, System.currentTimeMillis());
        // 新账号按生成时间排序（通常排最后；如回收过空号也会连续编号）
        accountIndexMap.put(userId, accountIndexMap.size() + 1);
        reorderAccountIndexesLocked();
        Integer assigned = accountIndexMap.get(userId);
        return assigned == null ? 1 : assigned;
    }

    /**
     * 账号被删除：移除该账号的序号/生成时间记录，并按剩余账号生成时间重新连续编号。
     */
    public static synchronized void onAccountDeleted(String userId) {
        if (userId == null || userId.isEmpty()) {
            return;
        }
        ensureAccountIndexLoaded();
        accountIndexMap.remove(userId);
        accountCreatedAtMap.remove(userId);
        reorderAccountIndexesLocked();
        Log.i("账号已删除并重新编号: " + userId);
    }

    /**
     * 按当前实际存在的账号集合自动整理账号序号：
     * 清理已不存在账号残留的序号与生成时间，给新账号按配置目录时间补生成时间，
     * 再按生成时间升序连续编号 1..N 并持久化，避免配置页出现跳号/乱序。
     */
    public static synchronized void reconcileAccountIndexes(Collection<String> activeUids) {
        ensureAccountIndexLoaded();
        Set<String> active = new LinkedHashSet<>();
        if (activeUids != null) {
            for (String uid : activeUids) {
                if (uid != null && !uid.isEmpty()) {
                    active.add(uid);
                }
            }
        }
        accountIndexMap.keySet().retainAll(active);
        accountCreatedAtMap.keySet().retainAll(active);
        int nextTemp = accountIndexMap.size() + 1;
        for (String uid : active) {
            if (!accountCreatedAtMap.containsKey(uid)) {
                long fallback = 0L;
                try {
                    java.io.File dir = new java.io.File(FileUtil.CONFIG_DIRECTORY_FILE, uid);
                    if (dir.exists()) {
                        fallback = dir.lastModified();
                    }
                } catch (Throwable ignored) {
                }
                if (fallback <= 0L) {
                    fallback = System.currentTimeMillis();
                }
                accountCreatedAtMap.put(uid, fallback);
            }
            if (!accountIndexMap.containsKey(uid)) {
                accountIndexMap.put(uid, nextTemp++);
            }
        }
        reorderAccountIndexesLocked();
    }

    /**
     * 日志与界面统一使用的账号简称，如「账号2」；uid 为空或分配失败时返回 null。
     * <p>已分配过的走无锁快路径（一次 map 查询），适合每条日志调用。
     */
    public static String getAccountLabel(String userId) {
        if (userId == null || userId.isEmpty()) {
            return null;
        }
        try {
            ensureAccountIndexLoaded();
            Integer cached = accountIndexMap.get(userId);
            if (cached != null) {
                return "账号" + cached;
            }
            int index = getAccountIndex(userId);
            return index > 0 ? "账号" + index : null;
        } catch (Throwable t) {
            return null;
        }
    }
    
    public static Collection<UserEntity> getUserEntityCollection() {
        return userMap.values();
    }
    
    public synchronized static void initUser(String currentUserId) {
        setCurrentUserId(currentUserId);
        // mainHandler 只在 Service onCreate hook 内赋值：未就绪说明模块还没起来，
        // 此时加载用户数据必然失败，安静跳过并等下一次触发，不再让 NPE 冒泡成「加载失败」
        Handler handler = ApplicationHook.getMainHandler();
        if (handler == null) {
            Log.record("跳过用户数据加载：mainHandler 尚未就绪");
            return;
        }
        handler.post(() -> {
            ClassLoader loader;
            try {
                loader = ApplicationHook.getClassLoader();
            } catch (Exception e) {
                Log.i("Error getting classloader");
                return;
            }
            try {
                UserIdMap.unload();
                String selfId = ApplicationHook.getUserId();

                // 优先从「我的账号模型」取自身信息：直接描述当前登录账号，
                // 不依赖是否在好友列表中，新版支付宝下更可靠（避免新账号拿不到 self.json）。
                UserEntity selfEntity = buildSelfFromAccountModel();

                // 遍历本地好友列表：补全好友映射；若自身仍在其中且上面没拿到，则作为兜底。
                try {
                    Class<?> clsUserIndependentCache = loader.loadClass("com.alipay.mobile.socialcommonsdk.bizdata.UserIndependentCache");
                    Class<?> clsAliAccountDaoOp = loader.loadClass("com.alipay.mobile.socialcommonsdk.bizdata.contact.data.AliAccountDaoOp");
                    Object aliAccountDaoOp = XHelpers.callStaticMethod(clsUserIndependentCache, "getCacheObj", clsAliAccountDaoOp);
                    List<?> allFriends = (List<?>) XHelpers.callMethod(aliAccountDaoOp, "getAllFriends", new Object[0]);
                    if (!allFriends.isEmpty()) {
                        Class<?> friendClass = allFriends.get(0).getClass();
                        Field userIdField = XHelpers.findField(friendClass, "userId");
                        Field accountField = XHelpers.findField(friendClass, "account");
                        Field nameField = XHelpers.findField(friendClass, "name");
                        Field nickNameField = XHelpers.findField(friendClass, "nickName");
                        Field remarkNameField = XHelpers.findField(friendClass, "remarkName");
                        Field friendStatusField = XHelpers.findField(friendClass, "friendStatus");
                        for (Object userObject : allFriends) {
                            try {
                                String userId = (String) userIdField.get(userObject);
                                String account = (String) accountField.get(userObject);
                                String name = (String) nameField.get(userObject);
                                String nickName = (String) nickNameField.get(userObject);
                                String remarkName = (String) remarkNameField.get(userObject);
                                Integer friendStatus = (Integer) friendStatusField.get(userObject);
                                UserEntity userEntity = new UserEntity(userId, account, friendStatus, name, nickName, remarkName);
                                if (Objects.equals(selfId, userId)) {
                                    // 账号模型实体通常只有 uid/account 可靠，昵称/姓名反射读不到；
                                    // 与好友库资料合并，避免配置页昵称显示为 null
                                    selfEntity = mergeSelfEntity(selfEntity, userEntity);
                                }
                                UserIdMap.add(userEntity);
                            } catch (Throwable t) {
                                Log.i("addUserObject err:");
                                Log.printStackTrace(t);
                            }
                        }
                    }
                } catch (Throwable t) {
                    Log.i("load friends err:");
                    Log.printStackTrace(t);
                }

                if (selfEntity != null) {
                    UserIdMap.add(selfEntity);
                    UserIdMap.saveSelf(selfEntity);
                } else {
                    Log.record("未能获取自身账号信息，配置页副标题将回退为用户ID");
                }
                UserIdMap.save(selfId);
                friendListLoaded = true;
            } catch (Throwable t) {
                Log.i("checkUnknownId.run err:");
                Log.printStackTrace(t);
            }
        });
    }
    
    /**
     * 从「我的账号模型」(SocialSdkContactService#getMyAccountInfoModelByLocal) 构造自身 UserEntity。
     * 该模型直接描述当前登录账号，比从好友列表中匹配自己更可靠，避免新账号拿不到 self.json。
     */
    private static UserEntity buildSelfFromAccountModel() {
        try {
            Object selfObj = ApplicationHook.getUserObject();
            if (selfObj == null) {
                return null;
            }
            String uid = readField(selfObj, "userId");
            if (uid == null || uid.isEmpty()) {
                return null;
            }
            return new UserEntity(
                    uid,
                    readField(selfObj, "account", "loginId"),
                    null,
                    readField(selfObj, "realName", "name", "userName"),
                    readField(selfObj, "nickName", "nick"),
                    readField(selfObj, "remarkName")
            );
        } catch (Throwable t) {
            Log.i("buildSelfFromAccountModel err:");
            Log.printStackTrace(t);
            return null;
        }
    }

    /**
     * 合并自身实体：账号模型的 uid/account 最可靠，昵称/姓名等展示字段优先取好友库资料补全。
     */
    private static UserEntity mergeSelfEntity(UserEntity base, UserEntity friend) {
        if (base == null) {
            return friend;
        }
        if (friend == null) {
            return base;
        }
        return new UserEntity(
                firstNonEmpty(base.getUserId(), friend.getUserId()),
                firstNonEmpty(base.getAccount(), friend.getAccount()),
                base.getFriendStatus() != null ? base.getFriendStatus() : friend.getFriendStatus(),
                firstNonEmpty(friend.getRealName(), base.getRealName()),
                firstNonEmpty(friend.getNickName(), base.getNickName()),
                firstNonEmpty(friend.getRemarkName(), base.getRemarkName())
        );
    }

    /** 取第一个非空字符串，都为空返回 null */
    private static String firstNonEmpty(String a, String b) {
        if (a != null && !a.isEmpty()) {
            return a;
        }
        return b != null && !b.isEmpty() ? b : null;
    }

    /** 安全读取字段：依次尝试多个候选字段名，缺失或抛错时返回 null */
    private static String readField(Object obj, String... names) {
        if (obj == null) {
            return null;
        }
        for (String name : names) {
            try {
                Object v = XHelpers.getObjectField(obj, name);
                if (v != null) {
                    String s = String.valueOf(v);
                    if (!s.isEmpty()) {
                        return s;
                    }
                }
            } catch (Throwable ignored) {
                // 字段不存在属正常兼容情况，静默跳过
            }
        }
        return null;
    }

    public synchronized static void setCurrentUserId(String userId) {
        if (userId == null || userId.isEmpty()) {
            currentUid = null;
            Log.setAccountLabel(null);
            return;
        }
        currentUid = userId;
        // 日志前缀只在 uid 变化时算一次（首次会读/写 accountIndex.json），
        // 不再让 Log 每条日志回调 UserIdMap，避免 UI 进程被拖进 libxposed 类
        Log.setAccountLabel(getAccountLabel(userId));
    }
    
    public static String getCurrentMaskName() {
        return getMaskName(currentUid);
    }
    
    public static String getMaskName(String userId) {
        UserEntity userEntity = userMap.get(userId);
        if (userEntity == null) {
            return null;
        }
        return userEntity.getMaskName();
    }
    public static String getShowName(String userId) {
        if (userId == null || userId.isEmpty()) {
            return "未知用户";
        }
        UserEntity userEntity = userMap.get(userId);
        if (userEntity == null) {
            return userId; // 返回用户ID作为默认值
        }
        return userEntity.getShowName();
    }
    public static String getFullName(String userId) {
        UserEntity userEntity = userMap.get(userId);
        if (userEntity == null) {
            return null;
        }
        return userEntity.getFullName();
    }
    
    public static UserEntity get(String userId) {
        return userMap.get(userId);
    }
    
    public synchronized static void add(UserEntity userEntity) {
        String userId = userEntity.getUserId();
        if (userId == null || userId.isEmpty()) {
            return;
        }
        userMap.put(userId, userEntity);
    }
    
    public synchronized static void remove(String userId) {
        userMap.remove(userId);
    }
    
    public synchronized static void load(String userId) {
        userMap.clear();
        try {
            String body = FileUtil.readFromFile(FileUtil.getFriendIdMapFile(userId));
            if (!body.isEmpty()) {
                Map<String, UserEntity.UserDto> dtoMap = JsonUtil.parseObject(body, new TypeReference<Map<String, UserEntity.UserDto>>() {
                });
                for (UserEntity.UserDto dto : dtoMap.values()) {
                    userMap.put(dto.getUserId(), dto.toEntity());
                }
            }
        } catch (Exception e) {
            Log.printStackTrace(e);
        }
        friendListLoaded = true;
    }
    
    /**
     * 全局配置页专用：合并所有账号的好友，供「与好友相关」的选择框显示。
     * 只读操作，不切换当前账号、不写任何账号文件。
     */
    public synchronized static void loadAllAccountsFriends() {
        userMap.clear();
        try {
            java.io.File[] dirs = FileUtil.CONFIG_DIRECTORY_FILE.listFiles();
            if (dirs != null) {
                for (java.io.File dir : dirs) {
                    if (dir == null || !dir.isDirectory() || dir.getName().startsWith(".")) {
                        continue;
                    }
                    String body = FileUtil.readFromFile(FileUtil.getFriendIdMapFile(dir.getName()));
                    if (body == null || body.isEmpty()) {
                        continue;
                    }
                    Map<String, UserEntity.UserDto> dtoMap = JsonUtil.parseObject(body,
                            new TypeReference<Map<String, UserEntity.UserDto>>() {});
                    for (UserEntity.UserDto dto : dtoMap.values()) {
                        userMap.put(dto.getUserId(), dto.toEntity());
                    }
                }
            }
        } catch (Exception e) {
            Log.printStackTrace(e);
        }
        friendListLoaded = true;
    }

    public synchronized static void unload() {
        userMap.clear();
        friendListLoaded = false;
    }
    
    public synchronized static boolean save(String userId) {
        return FileUtil.write2File(JsonUtil.toJsonString(userMap), FileUtil.getFriendIdMapFile(userId));
    }
    
    public synchronized static void loadSelf(String userId) {
        userMap.clear();
        try {
            String body = FileUtil.readFromFile(FileUtil.getSelfIdFile(userId));
            if (!body.isEmpty()) {
                UserEntity.UserDto dto = JsonUtil.parseObject(body, new TypeReference<UserEntity.UserDto>() {
                });
                userMap.put(dto.getUserId(), dto.toEntity());
            }
        } catch (Exception e) {
            Log.printStackTrace(e);
        }
    }
    
    public synchronized static boolean saveSelf(UserEntity userEntity) {
        return FileUtil.write2File(JsonUtil.toJsonString(userEntity), FileUtil.getSelfIdFile(userEntity.getUserId()));
    }
    
}
