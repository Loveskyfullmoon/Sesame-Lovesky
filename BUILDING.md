# BUILDING.md

## 工具链（已随工作区放在 `tools/`）

```text
JDK 17：     tools/jdk-17.0.20.1+1
Android SDK： tools/android-sdk（build-tools 37.0.0）
Gradle：     tools/gradle-9.4.1
Gradle 缓存： tools/gradle-home（依赖已缓存，建议复用）
MinGit：     tools/mingit
jadx：       tools/jadx
```

版本：Gradle 9.4.1 / JDK 17 / compileSdk 37 / minSdk 26 / targetSdk 34。

公开仓库不再使用 GitHub Actions 自动构建/发布；Release 由本机脚本构建后手工上传，避免 CI 覆盖已整理的 Release 说明与资产。

## local.properties

工作区根目录已有：

```properties
sdk.dir=D\:\\path\\to\\Sesame-Lovesky\\tools\\android-sdk
```

换机器时按实际路径修改。不要提交 `local.properties`。

## 一键构建（本机）

```powershell
$env:GRADLE_USER_HOME = "D:\path\to\Sesame-Lovesky\tools\gradle-home"
$env:SESAME_KS_PASS = "<本地签名口令>"
$env:SESAME_KEY_PASS = "<本地密钥口令>"
cd "D:\path\to\Sesame-Lovesky"
pwsh -File scripts\build-release.ps1 `
  -Version 1.7.2 `
  -VersionCode 2026123001
```

脚本会自动解析：

```text
tools\jdk-17.0.20.1+1
tools\android-sdk
tools\gradle-9.4.1\bin\gradle.bat
本地签名材料（路径、文件名与 alias 按本机配置，不入库）
```

输出：

```text
dist/Sesame-Lovesky-<version>-arm64-v8a.apk
dist/Sesame-Lovesky-<version>-armeabi-v7a.apk
dist/Sesame-Lovesky-<version>-universal.apk
dist/Sesame-Lovesky-<version>-SHA256.txt
```

## 只编译检查

```powershell
$env:GRADLE_USER_HOME = "...\tools\gradle-home"
& "...\tools\gradle-9.4.1\bin\gradle.bat" --no-daemon --console=plain `
  ":app:compileNormalReleaseKotlin" `
  ":app:compileNormalReleaseJavaWithJavac"
```

## 签名

```text
本地签名材料目录
alias: 本地配置
store 口令：仅从本地环境变量 SESAME_KS_PASS 读取
key 口令：仅从本地环境变量 SESAME_KEY_PASS 读取
```

仓库不保存签名口令；本地构建前设置环境变量，或在命令行传 `-KsPass` / `-KeyPass`。

## 常见构建错误

### 1. `Unexpected character: '?' @ line 1`

`build.gradle` / `build-release.ps1` 被加了 UTF-8 BOM。用 Edit 工具改文件，避免 PowerShell `Set-Content -Encoding UTF8`。

### 2. `SDK location not found`

补 `local.properties`，或传 `-AndroidHome`。

### 3. `Unsupported class file major version`

JDK 版本不对，必须 JDK 17。

### 4. `Your project path contains non-ASCII characters`

工作区路径含中文（`芝麻粒-Lovesky`），`gradle.properties` 已加：

```properties
android.overridePathCheck=true
```

不要删这一行。

### 5. 构建成功但安装失败

签名不一致。使用本地签名材料，或卸载旧版本（会丢配置，不推荐）。

## 产物归档

发版后在本机仓库外的归档目录按版本归档，标准 16 文件：

```text
Sesame-Lovesky-<版本>-arm64-v8a.apk
Sesame-Lovesky-<版本>-armeabi-v7a.apk
Sesame-Lovesky-<版本>-universal.apk
Sesame-Lovesky-<版本>-SHA256.txt
<版本>-模块功能与设置手册.md
<版本>-模块功能与实现.md
<版本>-优化与修复说明.md
<版本>-验证记录.md
<版本>-脱敏说明.md
RELEASE.md
COMMIT.txt
DISCLAIMER.md
SECURITY.md
src.zip
<版本>.patch
<版本>-ARCHIVE-SHA256.txt
```

每次正式版还必须同步重写当前有效手册（清除旧内容、逐开关说明用途与建议值、补充新问题与解决办法）并同步 GitHub 仓库、README、CHANGELOG、docs 索引、应用内更新说明与 Release。
