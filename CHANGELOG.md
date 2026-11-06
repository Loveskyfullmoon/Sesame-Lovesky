# 更新记录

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
