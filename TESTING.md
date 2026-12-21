# TESTING.md

## 设备与工具

```powershell
$adb = "<Android SDK>\platform-tools\adb.exe"
adb devices
adb install -r Sesame-Lovesky-1.6.5-arm64-v8a.apk
adb shell dumpsys package io.github.lovesky.sesame | Select-String "versionName=|versionCode="
```

设备建议：

```text
Android 13 / arm64-v8a 真机
LSPosed 启用模块，作用域支付宝
```

## 启动检查

```powershell
adb shell am force-stop com.eg.android.AlipayGphone
adb shell monkey -p com.eg.android.AlipayGphone -c android.intent.category.LAUNCHER 1
adb shell pidof com.eg.android.AlipayGphone
adb logcat -d -t 400 | Select-String "FATAL EXCEPTION|NoClassDefFoundError"
```

## 日志位置

```text
/sdcard/Android/media/com.eg.android.AlipayGphone/sesame-Lovesky/log/
├─ runtime.YYYY-MM-DD.log
├─ debug.YYYY-MM-DD.log
├─ info.YYYY-MM-DD.log
├─ error.YYYY-MM-DD.log
└─ total.YYYY-MM-DD.log
```

常用：

```powershell
adb shell "tail -100 /sdcard/Android/media/com.eg.android.AlipayGphone/sesame-Lovesky/log/runtime.2026-11-20.log"
adb shell "grep -a -E '游戏任务|厂商上报|自动拉黑|自动切号|拼图' .../runtime.log | tail -30"
```

## 功能测试清单

### 1. 启动

- 模块已激活
- Alipay 启动不崩
- 首页仪表盘显示账号数据

### 2. 自动切号

准备：

```text
扩展功能 → 账号切换
开启自动切换登录账号
顺序保持默认
等待间隔 1
轮次间隔 0
最终保持账号填当前账号
不切号开始/结束暂时不填
```

观察：

```text
自动切号🔄️ 开始切换
自动切号🔄️ 已切换到...
```

### 3. 不切号时间段

```text
不切号开始时间：当前时间前 1 分钟
不切号结束时间：当前时间后 5 分钟
最终保持账号：当前账号
```

预期：

- 当前不是最终保持账号 → 先切到最终保持账号；
- 之后时间窗内不切走。

测试前备份配置。

### 4. 黑名单显示

```text
配置 → 账号 → 森林 → 活力值 | 黑名单列表
```

应能看到自动拉黑任务。  
如果看不到：

- 看 `AutoBlackList.json` 是否有记录；
- 看 `AntForestVitalityTask.json` 是否同步；
- 看任务是否属于其他列表。

### 5. 小游戏任务

重点：

```text
玩梦幻消除战完成3订单
玩龙迹之城杀30只怪
```

看日志：

```text
游戏任务▶️[...]#进入游戏中心 appId=...
submitUserPlayDurationAction
厂商上报[...]
```

如果只有：

```text
今日已试[...]#跳过
```

说明没有进补做分支，优先检查调用点和黑名单。

### 6. 拼图验证

触发支付宝验证码，观察：

```text
拼图验证✅成功
```

失败时抓 `runtime` + `debug`，保留 `PuzzleCaptchaHook` 日志。

### 7. 1.6.3 重点回归

```text
庄园领饲料：领奖 102 只跳当前任务，后续任务继续；日志无整列中断
庄园游戏改分：饲料未满时搜「游戏改分补饲料」与「游戏改分已完成」
庄园抽抽乐：搜「庄园装扮抽抽乐黑名单移除旧预置项」「抽抽乐🧾完成」
森林乐园限时任务：搜「森林任务🧾️完成」「森林乐园🎖️领取」「⏳游戏模拟已上报」
森林活力值：搜「绿植浇水💧已浇水」「森林任务🎖️领取」
好友保护罩：首轮记录「#今日不再重复扫描」，同日重启后重复日志为 0
```

### 8. 1.6.4 重点回归

```text
好友收取顺序：先出现有成熟能量的「一键收取/收取」结果，再出现能量雨/森林任务
保护罩好友：同日仍有「能量罩保护到」，但礼盒照常出现「礼盒能量🎁」
收不了的好友：出现「#30分钟内不再尝试收取」，之后同一好友不再进主页
限流：出现「限流提示[手速太快/操作太频繁]#冷却N秒后重试」，冷却后继续收
奇幻果园：搜「厂商上报[奇幻果园]#成功」「#收获」「#播种」「#居民位」，无「材料不足，本轮停止」以外的硬刷
奇幻果园边界：同一居民位连续两次成功之间至少 22 秒；日志不出现一次扣多单
```

### 9. 1.6.5 重点回归

```text
农场施肥阈值：配置弹窗可选手 0.01%–0.10%；日志出现「本次进度+N点#单次X点≤阈值N点#本轮停止施肥」
自动种果树：支付宝种子模式出现「所勾选的支付宝种子可种」「支付宝种子选用」；淘宝途径出现「淘宝途径默认选第一个有库存种子」
自动换种联动：种子来源选支付宝种子时，自动换种不生效；选回淘宝途径后恢复
选项折叠：关闭自动种果树后，种子来源与种子列表隐藏；重新开启后显示
助农行动：日志出现「芭芭农场🤝助农[值...][阶段Lv...]#剩余...」
农场任务游戏增强：出现「肥料任务🎮转交游戏模拟[...]」并随后回查任务列表
健康岛红包碎片：日志出现「悦动健康🧧红包碎片 可用=...」「可兑换礼品目录[...]」；礼品列表弹窗能显示抓取到的名称与ID
CHOICE 配置：点击阈值/种子来源/碎片范围等项弹出单选弹窗，选完即保存
升级迁移：升级后农场等模块的开关与参数按配置值跑，不再退回默认
```

## 发版前

```text
1. 编译通过
2. 安装到真机
3. 启动不崩
4. 至少跑一轮任务
5. 关键功能日志确认
6. 生成 APK/SHA256
7. 归档上一版本
8. commit + tag
9. 更新 About/CHANGELOG/docs
```
