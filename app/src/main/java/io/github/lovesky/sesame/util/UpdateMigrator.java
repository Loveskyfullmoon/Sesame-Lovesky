package io.github.lovesky.sesame.util;

import java.util.Collection;
import java.util.Map;

import io.github.lovesky.sesame.BuildConfig;
import io.github.lovesky.sesame.data.ConfigV2;
import io.github.lovesky.sesame.data.Model;
import io.github.lovesky.sesame.data.ModelField;
import io.github.lovesky.sesame.data.ModelFields;
import io.github.lovesky.sesame.data.RuntimeInfo;
import io.github.lovesky.sesame.util.idMap.AutoBlackListMap;
import io.github.lovesky.sesame.util.idMap.UserIdMap;

/**
 * 版本升级迁移：每个新版本首次启动时清空自动/手动任务黑名单，
 * 避免旧版本因接口失效留下的黑名单阻碍新版重试。
 * <p>迁移标记放在 RuntimeInfo（按账号、立即落盘），不写 AppConfig，避免与 UI 进程整文件覆盖。
 */
public final class UpdateMigrator {

    private static final String KEY = "migration.blackListClearedVersion";

    private UpdateMigrator() {
    }

    public static synchronized void onVersionChanged() {
        try {
            String current = BuildConfig.VERSION_NAME;
            RuntimeInfo info = RuntimeInfo.getInstance();
            if (current != null && current.equals(info.getString(KEY))) {
                return;
            }
            int cleared = 0;
            // 必须遍历 ModelConfig 里已注册的字段对象：部分模型（如 AntOrchard）的 getFields()
            // 每次调用都会重新 new 一批字段并覆盖成员变量，直接调 model.getFields() 会让运行期
            // 字段与 ConfigV2 管理的对象脱钩，配置加载后的值再也写不到运行期（全部退回默认值）。
            for (io.github.lovesky.sesame.data.ModelConfig modelConfig : Model.getModelConfigMap().values()) {
                if (modelConfig == null) {
                    continue;
                }
                ModelFields fields = modelConfig.getFields();
                if (fields == null) {
                    continue;
                }
                for (ModelField<?> field : fields.values()) {
                    if (field == null || field.getCode() == null) {
                        continue;
                    }
                    String code = field.getCode();
                    if (!code.endsWith("TaskList") && !code.endsWith("BlackList")
                            && !code.endsWith("blackList")) {
                        continue;
                    }
                    Object value = field.getValue();
                    if (value instanceof Collection) {
                        int before = ((Collection<?>) value).size();
                        ((Collection<?>) value).clear();
                        cleared += before;
                    } else if (value instanceof Map) {
                        int before = ((Map<?, ?>) value).size();
                        ((Map<?, ?>) value).clear();
                        cleared += before;
                    }
                }
            }
            AutoBlackListMap.ensureLoaded();
            int autoCount = AutoBlackListMap.getMap().size();
            AutoBlackListMap.clear();
            AutoBlackListMap.save();
            ConfigV2.save(UserIdMap.getCurrentUid(), true);
            MessageUtil.setPresetSeedSuppressed(true);
            info.put(KEY, current);
            Log.record("版本升级迁移：已清空任务黑名单 " + cleared + " 项，自动拉黑记录 " + autoCount + " 条");
        } catch (Throwable t) {
            Log.err("UpdateMigrator", "onVersionChanged err:", t);
        }
    }
}
