# 本地构建与签名

## 一键构建

```powershell
powershell -ExecutionPolicy Bypass -File scripts\build-release.ps1
```

默认输出：`dist\Sesame-Lovesky-1.4.0.apk`（已签名）。

指定版本号：

```powershell
powershell -ExecutionPolicy Bypass -File scripts\build-release.ps1 `
  -Version "1.4.0" -VersionCode 2026110901
```

## 环境

脚本会按以下顺序寻找工具，找不到时请显式传参：

| 工具 | 参数 | 默认查找位置 |
|---|---|---|
| JDK 17 | `-JavaHome` | `%JAVA_HOME%`，其次 `..\tools\jdk-17.0.20.1+1` |
| Android SDK | `-AndroidHome` | `%ANDROID_HOME%`，其次 `..\tools\android-sdk` |
| Gradle 9.4.1 | `-GradleBin` | `%GRADLE_HOME%\bin\gradle.bat`，其次 `..\tools\gradle-9.4.1\bin\gradle.bat`，其次 PATH 中的 `gradle.bat` |

需要安装 `platforms;android-37.0` 与 `build-tools;37.0.0`。

## 签名

默认读取仓库内：

- `keystore/sesame-friendcleanup.jks`
- alias `sesame`
- store/key password 不写入仓库，只从本地环境变量 `SESAME_KS_PASS` / `SESAME_KEY_PASS` 读取

参数：`-Keystore`、`-KsAlias`、`-KsPass`、`-KeyPass`。

> 升级安装必须使用同一签名密钥；换密钥只能卸载重装。该密钥仅用于本地个人构建，切勿公开或推到公开仓库。

## 只构建不签名

```powershell
powershell -ExecutionPolicy Bypass -File scripts\build-release.ps1 -SkipSign
```

未签名产物位于 `app\build\outputs\apk\normal\release\`。
