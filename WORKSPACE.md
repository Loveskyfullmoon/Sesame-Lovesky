# 工作区约定（WORKSPACE）

本目录是芝麻粒-Lovesky 的唯一工作区，自 2026-12-06 起所有代码、文档、发版和测试资料都在这里维护。

## 目录职责

| 目录 | 用途 | 是否进 Git |
| --- | --- | --- |
| `app/`、`gradle/`、根 Gradle 文件 | Android 模块源码与构建配置 | 是 |
| `docs/` | 使用说明、配置项、逐版本说明、模块实现文档 | 是 |
| `scripts/` | 构建、打包、签名脚本 | 是 |
| `keystore/` | 本地签名密钥、证书与密码说明 | **否，永远不入库** |
| `dist/` | 当前构建产物 | 否 |
| `releases/archive/<版本>/` | 历代发版归档：APK、src.zip、patch、说明、SHA256 | 否 |
| `releases/bundles/` | 历代 Git 历史 bundle | 否 |
| `reference/` | 上游与参考项目源码（GR2.0 / GR1.9 / 烟尊 / K / Xu / SesameX / XRadiant） | 否 |
| `reference/alipay/` | 逆向分析用支付宝安装包 | 否 |
| `tools/` | JDK17、Android SDK、Gradle、Gradle 缓存、MinGit、jadx | 否 |
| `handoff/` | 1.5.31 AI 交接包原档 | 否 |
| `history/` | 旧补丁脚本、历年需求单、真机日志、旧交接资料 | 否 |

## 发版归档规则

每个版本一个目录：`releases/archive/<version>/`，目录名不带 `archive-` 前缀。

至少包含：

```text
Sesame-Lovesky-<version>.apk
Sesame-Lovesky-<version>-src.zip
Sesame-Lovesky-<version>.patch
<version>-优化与修复说明.md
<version>-模块功能与实现.md
SHA256.txt
```

可选的 bundle：`Sesame-M-repo.bundle` / `Sesame-Lovesky-<version>-repo.bundle`，统一再复制一份到 `releases/bundles/`。

## 构建产物

`dist/Sesame-Lovesky-<version>.apk` 只代表“本机这次构建”，不要覆盖官方归档。发布前用 `Get-FileHash` 记录 SHA-256。

## 清理原则

- 不删除 `releases/archive/` 里的任何历史版本。
- 参考源码保留 zip 原档即可，解压目录用完删除。
- 构建缓存（`build/`、`.gradle/`、`.kotlin/`）可随时删除，重新构建会生成。
- 旧日志只保留 `runtime` / `error` / `total`，`debug` 大文件不入库。
