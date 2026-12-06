# 芝麻粒-Lovesky 新工作区 — 先读我

> 接手日期：2026-12-06
> 当前版本：**1.5.34 / 2026120603**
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
├─ keystore/                    本地签名密钥（不入库）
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
当前 tag：v1.5.34
versionName：1.5.34
versionCode：2026120603
发布包：dist/Sesame-Lovesky-1.5.34.apk
```

1.5.34 已完成构建与真机安装验证；1.5.34 Release 资产与文档见 `releases/archive/1.5.34/`。

## 4. 构建（本机可直接跑）

```powershell
$env:GRADLE_USER_HOME = "D:\Users\Lovesky\Desktop\芝麻粒\芝麻粒-Lovesky\tools\gradle-home"
cd "D:\Users\Lovesky\Desktop\芝麻粒\芝麻粒-Lovesky"
$env:SESAME_KS_PASS = "<本地签名密码>"
$env:SESAME_KEY_PASS = "<本地密钥密码>"
pwsh -File scripts\build-release.ps1 `
  -Version 1.5.34 -VersionCode 2026120603
```

脚本会自动使用 `tools/` 下的 JDK17、Android SDK、Gradle 和 `keystore/` 本地签名。必须使用 PowerShell 7（`pwsh`）；Windows PowerShell 5.1 会因脚本中文报解析错误。详见 `BUILDING.md`。

## 5. 接手后优先事项

1. 在真机继续观察 1.5.34 游戏改分 → AI 厨房 → 做面包完整链路；
2. 观察全通道抓包日志体积，必要时按域名/通道过滤；
3. 评估是否轮换曾暴露的签名密钥（轮换会破坏覆盖升级）；
4. 按 `ROADMAP.md` 做下一版收尾。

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
