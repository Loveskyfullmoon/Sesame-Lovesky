# KNOWN-ISSUES.md

截至 1.5.33，已知限制、未真机确认项和明确暂不做项。

## P0：仍需真机观察的功能

### 庄园做面包

- 已实现 `makeSnackByFeed`：剩余饲料默认 900g，≥1710g 关闭，支持最早制作时间。
- 需要「小鸡大厨 | 自动做美食」开启、零食机已解锁、饲料超过保留值。
- 1.5.33 验证当天未开启该开关，不能记为功能通过。
- 风险：服务端若把 `costFood`/`foodStock` 字段改名，会跳过；支付宝大版本更新后需看 `module-FARM` 日志。

### 家庭任务三次请客

- 走 `ANTFARM_FAMILY_TASK` 任务接口申报，不真实请客、不消耗美食。
- 需要「亲密家庭 | 开启」并勾选「任务完成(含请客3次)」。
- 1.5.33 验证当天未勾选，未触发。
- 风险：场景码/任务字段被服务端调整时，`listFarmDrawTask` 可能取不到列表。

### 小鸡大厨精通度兜底

- 新组合做尽后，按风味手帐最高分从第 50 名往第 1 名倒序选可做未满分菜。
- 依赖 `getAiKitchenCookbookInfo` / `queryAiKitchenDishDetail` 返回结构；解析失败自动退回库存最多三种。
- 1.5.33 未在真机开启自动做美食，未实际触发。

### 步数 10.8.x / 12.12.x

- 已加三级 RpcManager 获取：静态工厂 → `healthcommon.obfuscated.c.a` → `f198771a`。
- 1.5.33 验证当天运动任务「本轮无操作」，未触发主动推送。
- 风险：支付宝混淆类名再次变化时需要重新定位。

### 拼图验证

- 已整包移植 GR 2.0.4 的滑块/缺口/纹理/样本归档逻辑。
- 1.5.33 验证当天未遇到拼图验证，识别成功率未统计。
- 风险：验证码页面结构随支付宝版本变化，可能 MISS。

### 森林抽抽乐最后一天

- 已实现最后一天强制抽奖，1.5.33 验证当天不是活动最后一天，未触发。
- 风险：`endTime` 字段缺失时不会兜底。

## P1：未移植/部分移植

### 增强版小程序全通道抓包

- 现有 `MiniProgramHook` 已挂 `HttpRequestResponseTrigger`、`AsyncRequestHandler`，配置「开启抓包（含小程序数据）」可用。
- 未整包替换 GR `MiniProgramCaptureHook`（约 102KB，含 OkHttp/WebSocket/HttpURLConnection/WebView 全通道）。
- 现有 `MiniGameVendorReporter.observeTraffic` 已存在，后续可评估接入。

### 庄园抽抽乐兑换列表分页

- `IPexchangeBenefit` 仍为 `getItemList(activityId, 10, 0)` 单页。
- 未找到可靠分页字段，暂未改；如服务端返回 `hasMore/nextStartIndex`，可按 `getGameCenterMallItemList` 的方式补。

### 配置空白页 / 同步失败恢复（GR 2.0.4）

- 本项目配置页未复现「新安装账号空白页、同步失败无法恢复、列表陈旧」。
- `ConfigV2` 同步逻辑本次未改。

### 2.0.2.2 饲料不足停止后续项目

- 已把游戏改分前移、做面包后置，并检查最早制作时间。
- 未实现「饲料不足停止后续项目、失败重试三次」的整段编排。
- 如需要，可在 `AntFarm.run()` 做面包前读取饲料库存，不足时 `return` 并记录重试计数。

### 饲料领取克数为 0 日志

- 当前日志未复现，未专门修改。
- 如复现，优先检查 `collectDailyFoodMaterial` 返回字段与日志取值。

### 昭通苹果刮刮卡日志合并

- 本项目没有「昭通苹果」模块/日志入口，标记不适用。

## P1：自动切号

- 已实现账号勾选、长按三横杠拖动排序、按列表顺序执行。
- `AccountSwitchController` 已有 `ModelTask.isAllTaskFinished()` + 5 秒空闲宽限，避免任务中切号。
- 仍需实测：真正切换账号后 `initialize()` 是否稳定、0 间隔、定时切号到点 20 秒、child task 是否全部覆盖。
- 风险：自动切号会真实切换支付宝登录账号，测试前备份配置，不要默认打开。

## P2：黑名单显示

- 自动拉黑写入候选项 Map，活力值黑名单每次重建并合并 `ConfigV2` 已选项。
- 仍需确认果园、会员、海洋等列表是否显示自动拉黑项，以及任务列表更新后选择窗口是否立即刷新。

## P2：游戏任务补做

已接入：

```text
AntForestVitalityTaskList
AntForestHuntTaskList
AntFarmDoFarmTaskList
AntFarmDrawMachineTaskList
AntOrchardTaskList
OrchardChouChouLeTaskList
MemberCreditSesameTaskList
AntSportsTaskList
AntStallTaskList
AntOceanAntiepTaskList
```

真机确认过的厂商上报：

```text
青云诀之伏魔
挪了个箭
一步两步
三国冰河时代
```

未确认：

```text
玩梦幻消除战完成3订单
玩龙迹之城杀30只怪
```

排查时看 `runtime` 的 `游戏任务✅/▶️`、`submitUserPlayDurationAction`、`厂商上报[...]`，以及对应黑名单列表。

## 明确暂不做

```text
Java 包名 aw1y2z -> Lovesky
```

用户明确要求先不动，不要擅自改 namespace / applicationId / 配置目录名。

## 已隐藏

```text
SesameDog / SesameSports
```

1.5.13 起从 ModelOrder 移除，配置页不显示、不执行；RPC/Mtop 调试基础仍保留在 `hook/`。
