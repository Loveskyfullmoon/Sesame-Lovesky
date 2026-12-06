# KNOWN-ISSUES.md

截至 1.5.37，已知限制、未真机确认项和明确暂不做项。

## 1.5.37 新增未完成项

### 好友自动添加

- 已确认 `SocialSdkContactService.addFriend(Bundle)`、`addFriendBatch`、`addFriendDialogBatch` 存在，底层走 `MobileRelationManagePBService.addFriendRequest(AddFriendReqPB)`，`bizType=9`。
- 当前仍只有 `FriendProbe` 探测，没有自动添加实现；缺少目标名单、频率限制、风控策略与失败重试。
- Mi 10 手动点击「加好友」被支付宝风控拦截：`RPCException [1009] 您的设备可能存在风险，请检查或切换设备`，未观察到 `342` 或 `306`；不要尝试绕过风控。

### FPA 3.8 与 Android 8.0

- FPA 3.8 包名 `fun.fpa`，versionCode 38，minSdk 30，targetSdk 36。
- 模块声明可被 FPA 3.8 读取，但 FPA 3.8 不能安装到 Android 8.0。
- Android 8.0 未 root 设备只能走 LSPatch / NPatch。
- 尚未在真正未 root 设备上执行 FPA 3.8 补丁安装。

### 乐游记 / 小游戏回归

- 首次 1.5.37 构建发现 `SesameSports` 未注册到 `ModelOrder`，已修复并重新构建；修复后设置页出现「体育游乐记」入口。
- 真机已执行体育游乐记：授权码换 token 成功，`pageroute` 返回 `APPLET_HOME`，不是 `DOG_HOME`，模块按保护逻辑暂停；未推进节点、未消耗体力。
- 游戏中心 `queryHomePage` 已抓到 180 秒试玩任务（`taskId=202610211767952159`、`appId=2021006152605856`、`timeSeconds=180`），但没有执行真实小游戏或伪造进度。
- OTHER 分组可完整结束；动物竞猜因 `quchongciapi.dongwuyouxi.com` / `qumaoxianapi.dongwuyouxi.com` 超时与 token 失效，未完成。

## P0：仍需真机观察的功能

### 庄园“满料改分 → 厨房 → 做面包”完整链路

- 1.5.34 已把游戏改分前移到 AI 厨房之前，并在做面包前再次复核。
- 真机只验证了“饲料不足跳过”和旧顺序下的“满料改分成功”；最终包的完整成功链路因测试饲料被上一轮厨房消耗，尚未看到。
- 需要饲料补满后再看 `module-FARM`：`游戏改分开始` → `游戏改分已完成` → `游戏改分已完成，允许执行后续消耗操作` → `制作面包`。
- 风险：服务端改 `foodStock/foodStockLimit/costFood` 字段或游戏协议时，改分/做面包会跳过。

### 做面包

- 已实现 `makeSnackByFeed`：剩余饲料默认 900g，≥1710g 关闭，支持最早制作时间。
- 需要「小鸡大厨 | 自动做美食」开启、零食机已解锁、饲料超过保留值。
- 1.5.33/1.5.34 都未在真机看到完整成功制作日志；不能记为功能通过。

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

- 1.5.34 已整包替换 GR `MiniProgramCaptureHook`，覆盖 OkHttp/WebSocket、Ariver JSAPI/RPC、H5、宿主 HTTP、HttpURLConnection、Android/UC WebView。
- 已真机确认 5 个进程安装成功，抓包记录可写入。
- 遗留：全通道会记录森林 RPC 等非小游戏流量，日志增长快；尚未按域名/通道过滤。

### 配置空白页 / 同步失败恢复（GR 2.0.4）

- 本项目配置页未复现「新安装账号空白页、同步失败无法恢复、列表陈旧」。
- `ConfigV2` 同步逻辑本次未改。

### 2.0.2.2 饲料不足停止后续项目

- 1.5.34 已实现：饲料未满跳过改分与做面包/厨房消耗；改分失败最多 3 次；做面包前复核。
- 仍待真机看到满料完整成功链路。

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
