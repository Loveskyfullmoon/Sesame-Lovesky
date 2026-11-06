# 更新记录

## 1.0.1（2026-11-07）

可与原版 **Sesame-M / 芝麻粒-M** 共存安装。

### 共存相关

- applicationId 改为 `io.github.aw1y2z.sesame.lovesky`，与原版 `io.github.aw1y2z.sesame` 不同。
- 配置/日志目录改为 `sesame-Lovesky`，不再读写原版的 `sesame-M` 目录。
- 广播 action、通知渠道、阅读任务 SharedPreferences、HTTP 调试端口（18080）全部加 Lovesky 命名空间，避免与原版互相触发/抢占。
- versionName：`1.0.1`；versionCode：`2026110702`。

> 两个模块可以同时安装；但不要同时启用（否则会同时对支付宝执行任务，可能重复收取/重复操作）。

## 1.0.0（2026-11-07）

更名 **Sesame-Lovesky**，版本号重新从 1.0.0 开始；versionCode 仍用日期递增（`2026110701`），保证可覆盖安装。

### 新增 / 调整

- 软件名称改为 **Sesame-Lovesky**（桌面名、通知栏标题、首页标题、APK 文件名）。
- 好友清理从「森林」配置页拆出，成为独立的 **好友** 分组，与森林 / 庄园 / 金豆等分组并列。
- 「仅预演」现在会保存待删除好友名单，可在好友清理页「查看待删除名单」或设置页「待删除好友」查看。
- 待删除名单中的好友名字统一加 **（待删除）** 后缀，并显示命中原因与预演时间。
- 移除支付/交易类任务的「永久拉黑」特殊处理：改为普通自动黑名单生命周期（可自动解禁重试），并清空相关预置黑名单。
- 新增「游戏任务自动抓包」：开启后学习小程序游戏上报协议（gamesapi2 的 taskReport），对可重放的游戏用模块自己的登录 + 上报流程自动完成；当前用于金豆乐园等能拿到游戏 appId 的场景。

### 构建

- versionName：`1.0.0`
- versionCode：`2026110701`
- 签名：`keystore/sesame-friendcleanup.jks`（alias `sesame`）

## 1.5.3-friendcleanup（2026-11-06）

基于 Sesame-M 1.5.3。

### 新增

- 好友清理总开关，默认关闭。
- 保护罩条件：好友保护罩剩余时间超过设定小时数时删除，每天扫描一次。
- 周偷取条件：周末（周六/周日）按本周从好友处偷到的能量合计判断，每个 ISO 周一次；要求本周执行过收取、当前仍开启收集能量、好友已统计满 7 天。
- 好友总能量条件：按能量榜 `energySummation` 判断，每天刷新。
- 好友白名单。
- 仅预演、每日删除上限、至少保留好友数。
- 删除成功后同步清理支付宝本地好友缓存（`AliAccountDaoOp.deleteAccountById`）与内存好友表。

### 修改

- `FriendWatch`：新增 `totalEnergy`、`weekKey`、`startTimeMillis`、`__lastCollectWeek`；周口径改为 ISO 周隔离，跨周自动滚动。
- 好友统计页显示「ta 的总能量」。
- 森林任务结束、异步收取完成后执行好友清理。

### 构建

- versionName：`1.5.3-friendcleanup`
- versionCode：`2026110601`
- 签名：`keystore/sesame-friendcleanup.jks`（alias `sesame`）
