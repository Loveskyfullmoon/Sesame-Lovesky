# KNOWN-ISSUES.md

截至 1.5.31，已知问题和“未真机确认”的内容。

---

## P0：小游戏任务补做

### 现状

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

真机已确认这些游戏厂商上报成功：

```text
青云诀之伏魔
挪了个箭
一步两步
三国冰河时代
```

### 未确认

```text
玩梦幻消除战完成3订单
玩龙迹之城杀30只怪
```

日志仍出现：

```text
今日已试[玩梦幻消除战完成3订单]#跳过
今日已试[玩龙迹之城杀30只怪]#跳过
```

1.5.30 增加了 appId 兜底：

```text
梦幻消除战 -> 2021005155672857
龙迹之城   -> 2060170000380982
```

这两个 appId 来自真机当前打开的小游戏页面，**可能映射错**。  
1.5.31 又补了黑名单显示逻辑；需要确认这两个任务是否进入补做，以及是否真的能完成。

### 排查建议

1. 看 `runtime` 日志是否有：

```text
游戏任务✅/游戏任务▶️...appId=...
submitUserPlayDurationAction
厂商上报[梦幻消除战]
```

2. 如果没有，检查这两条任务在哪个黑名单列表：

```text
配置 → 账号 → 森林 → 活力值 | 黑名单列表
```

3. 如果只有“今日已试”没有“游戏任务”，说明没有进入补做分支：
   - 任务可能不在对应黑名单；
   - 或者调用点的 `GameTaskCompleter.handle` 没被走到。

4. 抓真实页面 appId：

```text
debug 日志搜索 submitUserPlayDurationAction
看 gameAppId
```

---

## P1：自动切号

已搬运 GR2 框架：

```text
AccountSwitchConfig
AccountSwitchController
AlipayAccountSwitchBridge
```

已实现：

- 账号列表同步
- 顺序/等待间隔/轮次间隔
- 定时切号
- 不切号时间段
- 静默时间内强制切到最终保持账号

### 未确认

- 真正切换账号后 `initialize()` 是否稳定；
- 0 间隔是否完全不等待；
- 定时切号到点后 20 秒切换是否可靠；
- 任务完成判定 `ModelTask.isAllTaskFinished()` 只检查 MAIN_TASK_MAP，是否覆盖所有 child task 需要实测。

### 风险

自动切号会真实切换支付宝登录账号，测试前先备份配置，不要默认打开。

---

## P1：拼图验证 / 账号限制

GR2 的 Hook 已搬运：

```text
PuzzleCaptchaHook / Solver / Matcher / Swipe
AccountLimitHook
```

真机曾出现：

```text
拼图验证✅成功
```

但未覆盖所有验证码页面和账号管理页版本。  
不同支付宝版本类名/字段会变，Hook 可能 MISS。

---

## P2：黑名单显示

1.5.31 修复：

- 自动拉黑写入候选项 Map；
- 活力值黑名单每次重建并合并 ConfigV2 已选项。

仍需确认：

- 其他列表（果园、会员、海洋）是否也能显示自动拉黑项；
- 选择窗口是否在任务列表更新后立即刷新。

---

## P2：生活记录

`AntMember.promise()` 已改为每次运行同步候选模板。  
未在真机确认“生活记录 | 坚持做列表”是否已有内容。

---

## P2：README 版本

`Sesame-M/README.md` 仍写 1.5.12，未同步到 1.5.31。  
发下一版时应更新 README 版本和功能表。

---

## 明确暂不做

```text
Java 包名 aw1y2z -> Lovesky
```

用户明确要求先不动。不要擅自改 namespace / applicationId / 配置目录名。

---

## 已隐藏

```text
SesameDog / SesameSports
```

1.5.13 起从 ModelOrder 移除，配置页不显示、不执行。  
RPC/Mtop 调试基础还保留在 `hook/`。
