# PROJECT-MAP.md

## 入口

```text
hook/ApplicationHook.java
```

职责：

- Alipay 主进程 / 小程序子进程 attach；
- 安装 RPC、验证码、账号限制、拼图、MiniGame Hook；
- 配置加载、任务调度、切号控制器初始化；
- 广播：restart / manualTask / rpctest 等。

## 调度

```text
data/task/ModelTask.java
data/task/TaskAttemptPolicy.java
model/normal/base/BaseModel.java
```

- `ModelTask.startAllTask()` 一轮任务；
- `TaskAttemptPolicy` 统一 400000040 / 黑名单 / 重试；
- `BaseModel` 基础配置、执行间隔、定时执行。

## 账号切换

```text
data/AccountSwitchConfig.java
hook/AccountSwitchController.java
hook/AlipayAccountSwitchBridge.java
ui/miuix/MiuixExtensionsActivity.kt
```

配置在扩展功能，存储 `config_common.json`。

## 首页仪表盘

```text
util/HomeDashboard.java
ui/miuix/MiuixMainActivity.kt
```

解析 `info` 日志；每 3 秒刷新；1v1/组队/农场。

## 森林

```text
model/task/antForest/AntForestV2.java
model/task/antForest/AntForestRpcCall.java
model/task/antForest/FriendCleanup.java
model/task/antForest/ForestChouChouLe.java
```

- 收能量、好友、组队、1v1、道具、保护罩；
- 好友清理；
- 森林寻宝；
- 游戏任务调用点；
- 首页组队日志。

## 庄园 / 小鸡大厨

```text
model/task/antFarm/AntFarm.java
model/task/antFarm/AntKitchen.java
model/task/antFarm/AntKitchenRpcCall.java
```

1.5.34 顺序：饲料任务列表 → 满料游戏改分（3 次）→ 好友/召回/喂鸡/厨房 → 做面包前复核 → 做面包。

## 芭芭农场

```text
model/task/antOrchard/AntOrchard.java
model/task/antOrchard/AntOrchardRpcCall.java
```

- 种植、施肥、金蛋、抽抽乐；
- 乐园限定活动 `queryOptionalPlay`；
- 小游戏任务调用点。

## 会员 / 生活记录

```text
model/task/antMember/AntMember.java
model/task/antMember/AntMemberRpcCall.java
entity/PromiseSimpleTemplate.java
util/idMap/PromiseSimpleTemplateIdMap.java
```

- 会员任务；
- 生活记录 `promise()`；
- 游戏任务调用点。

## 游戏任务

```text
hook/MiniProgramCaptureHook.java    1.5.34 全通道抓包
model/base/GameTaskCompleter.java
model/task/antGame/MiniGameTaskTable.java
model/task/antGame/MiniGameVendorReporter.java
util/idMap/MiniGameTaskListMap.java
```

流程：

```text
任务已进黑名单
→ GameTaskCompleter.handle
→ 解析 targetUrl/appId
→ 游戏中心进入 + 首帧 + 游玩时长
→ MiniGameVendorReporter 厂商上报
```

## 黑名单

全局手动：

```text
model/normal/base/BaseModel.miniGameTaskBlackList
```

各模块自动：

```text
AntForestVitalityTaskList
AntFarmDoFarmTaskList
AntOrchardTaskList
...
```

自动拉黑落盘：

```text
ConfigV2
util/MessageUtil.doMarkTaskBlackList
util/idMap/*TaskListMap
```

## 日志

```text
util/Log.java
```

- 抓包上限 64MB；
- 按 info/runtime/debug/error/total 分文件；
- 模块日志开关在设置页。

## UI

```text
ui/miuix/MiuixMainActivity.kt      首页
ui/miuix/MiuixSettingsActivity.kt  设置入口
ui/miuix/MiuixExtensionsActivity.kt 扩展功能（含账号切换）
ui/miuix/MiuixGroupFieldsActivity.kt 模型字段
ui/miuix/MiuixAboutActivity.kt     关于/更新说明
```

## 参考源码

```text
reference/Sesame-GR-2.0-source.zip
reference/Sesame-GR-1.9-source.zip
reference/YanZun-source.zip
```

`Sesame-GR-2.0` 是当前主要参考。不要直接整体覆盖，先列功能差异。
