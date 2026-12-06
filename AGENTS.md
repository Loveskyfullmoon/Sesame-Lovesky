# AGENTS.md（给下一个 AI）

你正在接手 **芝麻粒-Lovesky**。先读 `START-HERE.md`、`KNOWN-ISSUES.md`、`TESTING.md`。

## 工作目录

```text
D:\Users\Lovesky\Desktop\芝麻粒\芝麻粒-Lovesky
```

这里既是工作区，也是 Git 仓库根。源码在 `app/`，构建脚本在 `scripts/`，工具链在 `tools/`，历代发版在 `releases/archive/`。

以后所有工作文件、临时文件、产物都放本工作区内，不要写回旧目录。

## 基本原则

1. 中文回复。
2. 每次改动先读现有代码，不要凭记忆重写。
3. 不擅自改 `applicationId` / Java namespace；用户明确说过 `aw1y2z -> Lovesky` 先不动。
4. 不删除上一代版本文件；发版时必须归档到 `releases/archive/<版本>/`。
5. 每次发版：
   - versionName +1
   - versionCode +1
   - 更新 `MiuixAboutActivity.kt` 更新说明
   - 更新 `CHANGELOG.md`
   - 生成 `docs/<版本>-优化与修复说明.md`
   - 生成 `docs/<版本>-模块功能与实现.md`
   - 构建、安装、真机测试
   - commit + tag
   - 归档上一代到 `releases/archive/<版本>/`
   - 给出 APK SHA-256、commit、tag
6. 不要把“编译通过”说成“真机验证通过”。没有设备时明确说明。
7. 用户偏好直接可测试的改动，避免一次引入大量未验证逻辑。
8. 修改 Gradle/Kotlin/Java 后注意 BOM：Windows PowerShell `Set-Content -Encoding UTF8` 可能加 BOM，导致 Gradle 第一行报 `Unexpected character '?'`。

## 工作区约定

- `tools/`、`releases/`、`reference/`、`handoff/`、`history/` 已在 `.gitignore` 中忽略，不要提交。
- `dist/` 是构建产物，发版后再复制到 `releases/archive/`。
- 不要移动或删除用户自己放在项目目录里的文件。

## 当前重点

```text
1. 小游戏任务补做是否真正完成
2. 自动切号 / 静默时间 / 定时切号
3. 黑名单显示和自动拉黑一致性
4. GR2.0 剩余功能筛选
```

## 不要做

- 不要同时启用多个同源芝麻粒模块。
- 不要把账号切换默认打开。
- 不要在没有备份的情况下删除用户配置。
- 不要直接改用户设备上的 `config_v2.json` / `config_common.json`，除非明确要求。

## 构建

见 `BUILDING.md`（工具链已就位，直接跑 `scripts/build-release.ps1`）。

## 测试

见 `TESTING.md`。
