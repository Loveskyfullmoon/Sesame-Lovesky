# 芝麻粒-Lovesky 新工作区 — 先读我

> 接手日期：2026-12-06
> 当前版本：**1.5.31 / 2026111229**
> 工作区兼仓库根目录：`D:\Users\Lovesky\Desktop\芝麻粒\芝麻粒-Lovesky`

---

## 1. 这个项目是什么

Android Xposed / LSPosed 模块，作用域是支付宝（`com.eg.android.AlipayGphone`），用于蚂蚁森林、庄园、农场、会员、运动、海洋、新村、好友清理等任务的自动化。

```text
应用名：芝麻粒-Lovesky
applicationId：io.github.lovesky.sesame
Java namespace：io.github.aw1y2z.sesame   ← 用户明确要求暂不改
minSdk：26
targetSdk：34
compileSdk：37
Xposed API：libxposed 102
UI：Kotlin + Compose + Miuix
```

## 2. 工作区结构

```text
芝麻粒-Lovesky\                 ← Git 仓库根（由 Sesame-M 1.5.31 完整历史克隆）
├─ app/                         源码
├─ docs/                        版本说明与功能文档（随仓库提交）
├─ scripts/                     构建脚本
├─ keystore/                    签名（sesame-friendcleanup.jks）
├─ releases/
│  ├─ archive/                  1.0.0 → 1.5.31 历代发版归档（不进 Git）
│  └─ bundles/                  1.5.21 → 1.5.31 的 Git 历史 bundle
├─ reference/                   GR2.0 / GR1.9 / 烟尊 / 旧参考（不进 Git）
├─ tools/                       JDK17 + Android SDK + Gradle 9.4.1 + MinGit + jadx（不进 Git）
├─ handoff/                     1.5.31 AI 交接包原档（不进 Git）
├─ history/                     旧补丁脚本、需求单、真机日志、旧交接文档（不进 Git）
├─ dist/                        构建产物（不进 Git）
├─ START-HERE.md / AGENTS.md / BUILDING.md / TESTING.md
├─ KNOWN-ISSUES.md / ROADMAP.md / PROJECT-MAP.md / PROVENANCE.md
└─ WORKSPACE.md                 工作区约定
```

## 3. 当前仓库状态

```text
分支：main
基线提交：dcaa3f6 fix: 1.5.31 show auto-blacklisted tasks
标签：v1.0.0 → v1.5.31（45 个）
versionName：1.5.31
versionCode：2026111229
官方发布 APK SHA-256：
8A47AF16BD7DFA037035773EB860DDFAADEA1ECBE5678C3A769B613A69168A5F
```

新工作区已实际构建验证通过（2026-12-06）：

```text
BUILD SUCCESSFUL
dist/Sesame-Lovesky-1.5.31.apk
package：io.github.lovesky.sesame / 1.5.31 (2026111229)
签名证书：CN=Sesame-M FriendCleanup
```

> 重新构建的 APK 因构建时间不同，SHA-256 不会与发布包一致；以官方归档包哈希为准。

## 4. 构建（本机可直接跑）

```powershell
$env:GRADLE_USER_HOME = "D:\Users\Lovesky\Desktop\芝麻粒\芝麻粒-Lovesky\tools\gradle-home"
cd "D:\Users\Lovesky\Desktop\芝麻粒\芝麻粒-Lovesky"
powershell -ExecutionPolicy Bypass -File scripts\build-release.ps1 `
  -Version 1.5.31 -VersionCode 2026111229
```

脚本会自动使用 `tools/` 下的 JDK17、Android SDK、Gradle 和 `keystore/` 签名。详见 `BUILDING.md`。

## 5. 接手后优先事项

1. 真机验证 1.5.31 小游戏任务（梦幻消除战、龙迹之城）；
2. 确认自动拉黑任务在黑名单窗口可见；
3. 继续自动切号真机验证；
4. 按 `ROADMAP.md` 做 1.5.32（小游戏任务收尾）。

## 6. 用户明确要求

- 中文回复。
- 每次发版保留上一代，归档到 `releases/archive/<版本>/`，更新 About/CHANGELOG/docs。
- 生成 MD 说明各模块代码块、实现方式和使用说明。
- **不擅自改 Java 包名 `aw1y2z`**。
- 不删除旧功能，除非用户明确要求。
- 真机测试优先，不能把“编译通过”说成“功能验证通过”。

## 7. 旧资料位置

旧工作区已清理；需要追溯时看：

```text
releases/archive/          历代 APK / 源码包 / 补丁 / 说明
releases/bundles/          历代 Git bundle
history/patch-scripts/     1.0.x → 1.5.31 的改造脚本
history/notes/             历年需求单（20261107001.txt 等）
handoff/                   1.5.31 原始交接包
```
