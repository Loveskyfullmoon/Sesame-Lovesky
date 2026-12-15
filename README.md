# 芝麻粒-Lovesky（基于 Sesame-M / 芝麻粒生态）

[![License](https://img.shields.io/github/license/Loveskyfullmoon/Sesame-Lovesky.svg)](LICENSE)

> 芝麻粒系列的又一个分支版本，基于芝麻粒生态做个人向维护与改造。

- 当前稳定版：**芝麻粒-Lovesky 1.6.2**（2026-12-16）
- 1.6.2 更新：修复蚂蚁庄园领饲料中断与任务不做；取消失效的小镇任务；天天赚现金补齐签到/提现判断、入口按钮与 34 个金币任务；森林新增 1V1 能量挑战、能量补给站每日竞猜与百度搜索答题兜底；芭芭农场施肥合并为 1–219（含 204 批量突破、219 突破），新增队长换种与队员让路、兔子肥料、小队亲密度、庄园互通美食、限时挑战、许愿/营地支线与回访奖励修复，并让农场广告权益任务开关重新可见、补齐日志；首页重启改为强制结束支付宝进程后再启动。详见 [1.6.2 优化与修复说明](docs/1.6.2-优化与修复说明.md)、[1.6.2 模块功能与设置手册](docs/1.6.2-模块功能与设置手册.md) 与 [1.6.2 验证记录](docs/1.6.2-验证记录.md)。
- 1.6.1 更新：芝麻粒游乐记「进入」按钮、动物竞猜改接官方接口与下注策略、FPA / LSPatch 启动适配、记录页降噪。详见 [1.6.1 优化与修复说明](docs/1.6.1-优化与修复说明.md)。
- 1.5.38 更新：芝麻粒游乐记会解析前进返回的 `taskPopupInfo`，自动完成「浏览商品5秒」等通行证任务后继续前进；体育游乐记会按 `browseTime` 自动完成 `BROWSE_PAGE`/`LINK_CLICK` 任务，刷新任务中心并领取新完成的体力；新增 `autoDoTask`、`autoDoTasks`、`maxTaskPerRun` 控制。外部跳转/首页访问/下单/多日游玩类任务不做假上报，日志会提示手动完成。真机已确认芝麻粒任务 `38973` 完成、体育 5 个任务完成并领取 16,000 体力。详见 [1.5.38 模块功能与实现](docs/1.5.38-模块功能与实现.md)、[1.5.38 模块功能与设置手册](docs/1.5.38-模块功能与设置手册.md) 与 [1.5.38 真机验证记录](docs/1.5.38-真机验证记录.md)。
- 1.5.37 更新：修复「体育游乐记（乐游记）」未注册到 `ModelOrder` 导致任务从不加载的问题；补全模块功能、代码块、设置、操作、FPA/ABI 与真机验证文档。详见 [1.5.37 模块功能与实现](docs/1.5.37-模块功能与实现.md)。
- 下载：<https://github.com/Loveskyfullmoon/Sesame-Lovesky/releases>
- applicationId：`io.github.lovesky.sesame`
- 可与原版 Sesame-M（`io.github.aw1y2z.sesame`）共存安装；配置目录独立为 `sesame-Lovesky`。两个模块可以同时安装，但**不要同时启用**，否则会重复执行任务。

本项目可与其它同源的芝麻粒模块共存安装。

## 下载安装

- 最新稳定版：<https://github.com/Loveskyfullmoon/Sesame-Lovesky/releases/latest>
- 1.6.2 正式版直链：
  - [arm64-v8a](https://github.com/Loveskyfullmoon/Sesame-Lovesky/releases/download/v1.6.2/Sesame-Lovesky-1.6.2-arm64-v8a.apk)（64 位设备，绝大多数现代手机）
  - [armeabi-v7a](https://github.com/Loveskyfullmoon/Sesame-Lovesky/releases/download/v1.6.2/Sesame-Lovesky-1.6.2-armeabi-v7a.apk)（32 位旧设备）
  - [universal](https://github.com/Loveskyfullmoon/Sesame-Lovesky/releases/download/v1.6.2/Sesame-Lovesky-1.6.2-universal.apk)（无法确定架构时使用）
- 1.6.2 校验文件：<https://github.com/Loveskyfullmoon/Sesame-Lovesky/releases/download/v1.6.2/Sesame-Lovesky-1.6.2-SHA256.txt>
- 历史版本：<https://github.com/Loveskyfullmoon/Sesame-Lovesky/releases>

三个包使用同一签名，可互相覆盖安装；升级不会清配置。安装后在 LSPosed 中启用「芝麻粒-Lovesky」，作用域勾选支付宝，强制停止并重新打开支付宝即可。不要与其他同源模块同时启用。


## ABI 选择

| 设备 | 选择 |
| --- | --- |
| 近几年的 64 位手机 | `arm64-v8a` |
| 2016 年前后的 32 位旧机 | `armeabi-v7a` |
| 不确定架构 / 刷机包混用 | `universal` |

查看架构：`adb shell getprop ro.product.cpu.abi`。FPA 3.8 自身要求 Android 11（API 30）及以上；Android 8.0 设备请使用 LSPatch / NPatch。详见 [FPA 与 ABI 适配说明](docs/1.5.37-FPA与ABI适配说明.md)。

## 为了大家的资金安全与个人信息安全，强烈建议
1. 不要使用任何未开放源代码的修改版！
2. 不要使用任何未开放源代码的修改版！！
3. 不要使用任何未开放源代码的修改版！！！

## 主要功能

感谢蚂蚁森林对绿化事业的贡献，也为祖国的绿化事业出一份微薄之力。

配置页按分组与模块两级组织：

| 分组 | 模块 | 主要功能 |
| --- | --- | --- |
| 基础 | 基础 | 执行间隔、定时执行与定时唤醒、只收能量时段、超时重启、新接口开关、RPC 请求列表、气泡提示 |
| 森林 | 森林 | 收取自己与好友能量、一键收取、不收取名单、Pk 榜与 1V1 能量挑战（含 1V1 奖励与能量补给站每日竞猜答题）、金球、浇水与返水、复活能量、能量雨、道具收集与赠送、自动续用保护罩、合种浇水、森林乐园、寻宝与抽抽乐助力、保护地巡护、各类每日任务与礼盒 |
| 好友 | 好友清理 | **独立分组**：按保护罩剩余时间 / 周偷取能量 / 好友总能量删除好友，支持白名单、仅预演、待删除名单、每日上限与最少保留人数 |
| 好友 | 自动加好友 | **1.5.39 正式版**：七路来源（AI 摸鱼 / 1v1 / PK 榜 / 群好友 / 其他功能好友 / 手机号搜索 / 通讯录）；固定间隔 0~1440 分钟；打招呼文案多条随机；发送前按头像、实名、保护罩、性别、森林能量逐项判定；通讯录支持导入 TXT、前缀生成、只搜索不加好友、只加常用账号，命中进备用池兜底；受支付宝 `1009` 设备风控时按阈值停止，不绕过 |
| 保护 | 保护 | 合种、碳中和、保护森林、保护动物、保护地、保护海洋 |
| 保护 | 古树 | 保护古树（按区划代码列表逐区保护，可限定仅星期一、三、五运行） |
| 物种 | 物种 | 物种任务、道具（抽卡 / 万能卡片 / 图鉴勋章）、帮抽卡片、赠送卡片 |
| 海洋 | 海洋 | 海洋任务、清理海域、万能拼图、潘多拉海域、海洋摸鱼 |
| 庄园 | 庄园 | 领饲料奖励与待做任务（先领后做、限流只跳当前项）、饲料与道具（新蛋卡 / 加速卡 / 加饭卡）、投喂与帮喂、召唤 / 雇佣 / 遣返小鸡、每日捐蛋与排位赛（偷榜可设捐献上限）、小鸡乐园 / 厨房 / 日记、收取爱心蛋与道具、收麦子与送麦子、装扮焕新 |
| 新村 | 新村 | 摆摊与收摊、贴罚单、丢肥料与收肥料、请走小摊、新村任务、助力就业岗位、解锁新村新店 |
| 农场 | 农场 | 农场任务、农场施肥（1–219 次数，含 204 批量突破与 219 突破）、队长换种与队员让路、兔子肥料、小队亲密度、庄园互通美食、限时挑战、许愿/营地支线、回访奖励、农场广告权益任务、抽抽乐、农场乐园、分享助力 |
| 金豆 | 金豆夺宝 | 自动签到、自动挖矿、自动完成任务与领奖、金豆乐园抽奖与游戏奖励、领奖后数据同步 |
| 运动 | 运动 | 行走路线（含全主题路线）、运动任务、收运动币、抢好友、文体中心、同步步数、行走捐、健康岛 |
| 会员 | 会员 | 会员任务与签到、会员积分、芝麻粒与芝麻粒任务、攒芝麻分进度、游戏中心、我的快递、黄金票、福利金 |
| 其他 | 体育游乐记 / 芝麻粒游乐记 | 体育乐游记前进、任务中心自动完成 `BROWSE_PAGE`/`LINK_CLICK` 并领取体力；芝麻粒游乐记自动完成 `taskPopupInfo` 弹窗任务后继续前进；两者均已在真机跑通，活动状态不是 `PLAYING` / 路由不匹配时只记录不前进 |
| 其他 | 其他任务 / 动物竞猜 / 天天赚现金 | 好家无忧卡、包裹游历、消费金、视频红包、理财稳当当、天天赚现金（签到、满额领取、入口按钮）、健康岛等；动物竞猜走支付宝官方「动物运动会」接口，支持自动下注（默认关）与押注对象选择 |
| 经营 | 经营 | 打卡、收取、捐助 |
| AI答 | AI答 | 自定义 AI 接口答题（自填接口地址、模型名、令牌、输出 Token 上限，可测试连通性）；未配置或未返回时自动用百度搜索答案兜底 |

> 分组与模块构成取自 `ModelGroup`、`ModelOrder`；1.5.34 改动模块的开关、默认值与依赖关系见 [1.5.34 模块功能与实现](docs/1.5.34-模块功能与实现.md)。

## 本项目的主要改动
1. **更换 applicationId 为 `io.github.lovesky.sesame`**，实现与官方版芝麻粒（`io.github.lazyimmortal.sesame`）等同源模块共存安装、互不覆盖；
2. **迁移至 libxposed API 102**；
3. **整体重写 UI**：全面迁移至 Jetpack Compose + [Miuix](https://github.com/compose-miuix-ui/miuix)（Xiaomi HyperOS 风格），界面由 Android Support/XML 旧实现重构；
4. **修复若干历史问题**：native 库解压、日志分项开关失效、Android 15+ 目录写入兼容等；
5. **升级构建与依赖链**：compileSdk 34→37、minSdk 21→26，AGP 9.2.1 / Gradle 9.4.1 / Kotlin 2.4.20，AndroidX 化；
6. **重整日志体系**：结果类记录只写分类文件（森林 / 庄园 / 金豆 / 其他；物种归森林、新村与农场归庄园），运行日志只留流程并按模块打 tag（可按模块筛流程），失败应答按模块归入对应分类文件；
7. **新增好友清理**：独立「好友」分组，可按「保护罩剩余时间 / 周末周偷取能量 / 好友总能量」自动删除好友，支持白名单、仅预演、待删除名单、每日上限与最少保留人数；删除路径与支付宝通讯录「删除好友」一致（`MobileRelationManageService.handleRelation`，`bizType=2`），不依赖未公开 RPC 字符串；
8. **游戏任务自动抓包**：学习小程序游戏 `taskReport` 协议（gid/action/channel/version/appId），对可重放的游戏用模块自己的登录 + 上报流程自动完成；仅学习 `gamesapi2.aslk2018.com`，未知 host 跳过。
9. **小程序全通道抓包**：整包移植 GR `MiniProgramCaptureHook`，覆盖 OkHttp/WebSocket、Ariver JSAPI/RPC、H5 传输层、宿主 `HttpManager`、`HttpURLConnection`、Android/UC WebView；记录统一写入「抓包记录」。
10. **庄园饲料/改分/做面包编排**：先处理饲料任务列表；满料才执行游戏改分，失败最多 3 次；做面包/厨房等消耗前复核改分，未完成则本轮停止消耗，下一轮重来。
11. **公开仓库安全清理**：签名材料与口令说明从 Git 历史移除，签名口令只从本地环境变量读取；说明文档不含账号昵称、密钥、证书或口令。
12. **1.5.37 ABI 拆包**：发布 `arm64-v8a`、`armeabi-v7a`、`universal` 三个签名包，构建脚本自动签名与校验；最低系统保持 Android 8.0，FPA 3.8 仅适用于 Android 11+。
13. **体育游乐记注册修复**：`SesameSports` 加入 `ModelOrder`，真实加载后才可能执行；1.5.37 真机已确认授权与路由探测生效。
14. **1.5.38 游乐记任务自动完成**：芝麻粒游乐记解析 `taskPopupInfo`，按标题秒数走 `preDone → 停留 → done` 后继续前进；体育游乐记自动完成 `BROWSE_PAGE`/`LINK_CLICK` 并领取体力。
15. **1.5.38 正式版**：版本号 `1.5.38 / 2026120701`，三 ABI 同签名可覆盖升级；应用内更新说明、README、免责声明、已知问题与模块文档同步。
16. **1.6.1 正式版**：版本号 `1.6.1 / 2026121501`；芝麻粒游乐记新增「进入」按钮直达活动页；动物竞猜改接支付宝官方「动物运动会」，并新增自动下注、单期最多注数、押注对象三项设置；FPA / LSPatch 启动适配、记录页降噪、体育游乐记后台静默沿用 1.6.0 方案；应用图标与关于页图标更新。
17. **1.6.2 正式版**：版本号 `1.6.2 / 2026121607`；修复庄园领饲料、取消失效小镇、补齐天天赚现金与 34 个金币任务、森林 1V1 竞猜与百度答题兜底、农场施肥 1–219 与多项新支线、农场广告权益任务可见化并补齐日志、首页强制结束支付宝重启。
18. **公开仓库安全边界**：签名、口令、证书、账号、设备标识、真实日志与本机路径只保留本地，不进入 Git 与 Release。

## 技术栈 / 使用的框架
- **模块运行框架**: [libxposed](https://github.com/libxposed/api)（`io.github.libxposed:api`、`:service`，均 102.0.0）,由 [LSPosed](https://github.com/LSPosed/LSPosed) 等兼容框架加载
- **UI**: Jetpack Compose + [Miuix](https://github.com/compose-miuix-ui/miuix) 0.9.4(Xiaomi HyperOS 设计风格组件库)；activity-compose 1.13.0、appcompat 1.8.0、material-icons-extended 1.7.8
- **网络**: OkHttp 4.12.0、NanoHTTPD 2.3.1
- **JSON / 日志 / 注解**: Jackson 2.22（databind 2.22.3、annotations 2.22）、XLog 1.11.1、Lombok 1.18.48
- **构建**: Gradle 9.4.1 / AGP 9.2.1 / Kotlin 2.4.20 / JDK 17

## 文档

| 文档 | 内容 |
| --- | --- |
| [1.6.2 模块功能与设置手册](docs/1.6.2-模块功能与设置手册.md) | 面向第一次使用的人：全部模块逐个开关的含义、设置建议和第一次推荐配置 |
| [1.6.2 模块功能与实现](docs/1.6.2-模块功能与实现.md) | 本版代码地图：FPA 加载适配、森林 1V1 与百度答题、庄园领饲料、农场 219 施肥与新支线、广告权益任务重写 |
| [1.6.2 优化与修复说明](docs/1.6.2-优化与修复说明.md) | 正式版改动清单、升级兼容、修复项 |
| [1.6.2 验证记录](docs/1.6.2-验证记录.md) | 构建与真机验证结论、脱敏说明 |
| [1.6.1 模块功能与设置手册](docs/1.6.1-模块功能与设置手册.md) | 上一版手册：装好后怎么确认生效、常用开关含义与建议 |
| [1.6.1 模块功能与实现](docs/1.6.1-模块功能与实现.md) | 本版代码地图：芝麻粒游乐记「进入」按钮、动物竞猜官方接口重写与下注实现、设置项落点、日志约定 |
| [1.6.1 优化与修复说明](docs/1.6.1-优化与修复说明.md) | 正式版改动清单、升级兼容、已知限制 |
| [1.6.1 验证记录](docs/1.6.1-验证记录.md) | 真机验证结论：两个游乐记进入按钮、动物竞猜下注成交与去重、体育游乐记静默、记录页降噪 |
| [1.5.38 模块功能与实现](docs/1.5.38-模块功能与实现.md) | 全模块代码地图、关键代码块含义、实现方式、设置项与操作说明，含好友自动添加和两个游乐记任务自动完成 |
| [1.5.38 模块功能与设置手册](docs/1.5.38-模块功能与设置手册.md) | 面向第一次使用的人：每个模块的作用、常用设置逐项含义、怎么设置、建议值和第一次推荐配置 |
| [1.5.38 真机验证记录](docs/1.5.38-真机验证记录.md) | 真机 安装、芝麻粒任务 `38973`、体育 5 个任务与 16,000 体力、外部任务限制、自动加好友 1009 风控 |
| [1.5.38 优化与修复说明](docs/1.5.38-优化与修复说明.md) | 正式版改动清单、升级兼容、已知边界 |
| [1.5.37 模块功能与实现](docs/1.5.37-模块功能与实现.md) | 1.5.37 全模块代码地图、关键代码块、ABI 拆包、FPA 3.8、设置与操作说明 |
| [1.5.37 FPA 与 ABI 适配说明](docs/1.5.37-FPA与ABI适配说明.md) | 三个 ABI 包选择、FPA 3.8 元数据与 Android 8.0 兼容矩阵 |
| [1.5.37 真机验证记录](docs/1.5.37-真机验证记录.md) | 真机 安装、好友探测与 1009 风控、体育游乐记注册修复、乐游记路由、小游戏 180 秒任务与 OTHER 分组结果 |
| [1.5.37 优化与修复说明](docs/1.5.37-优化与修复说明.md) | 本版改动清单、已知问题与升级兼容说明 |
| [1.5.35 模块功能与实现](docs/1.5.35-模块功能与实现.md) | 1.5.35 全模块代码地图、LSPatch/NPatch 适配、设置与操作说明 |
| [1.5.35 GR 移植清单](docs/1.5.35-GR移植清单.md) | GR 2.0.4 跳转任务引擎、金豆回访、高级饲料逐项对照 |
| [1.5.35 真机验证记录](docs/1.5.35-真机验证记录.md) | 真机 安装、启动、设置与任务日志验证 |
| [1.5.35 优化与修复说明](docs/1.5.35-优化与修复说明.md) | 本版改动清单与升级兼容说明 |
| [1.5.34 模块功能与实现](docs/1.5.34-模块功能与实现.md) | 1.5.34 全通道抓包、庄园编排、模块代码地图、设置与操作说明 |
| [1.5.34 GR 移植清单](docs/1.5.34-GR移植清单.md) | GR 2.0–2.0.4 逐项对照：本次完成 / 已有 / 部分 / 未移植 / 不适用 |
| [1.5.34 真机验证记录](docs/1.5.34-真机验证记录.md) | 真机 安装、抓包挂载、庄园顺序、日志与未覆盖项 |
| [1.5.34 优化与修复说明](docs/1.5.34-优化与修复说明.md) | 本版改动清单与升级兼容说明 |
| [1.5.33 模块功能与实现](docs/1.5.33-模块功能与实现.md) | 上一版新增/改动模块的详细代码与操作说明 |
| [历史版本文档索引](docs/README.md) | 1.4.0–1.5.34 各版本说明与专题文档 |

> 1.5.38 文档由源码、构建日志和真机日志整理；如与实现不一致，**以源码为准**。

## 免责声明

完整条款见 [DISCLAIMER.md](DISCLAIMER.md)。核心要点：

1. 本项目仅供学习研究，不得转发、售卖、商业使用或二次修改后闭源发布。
2. 使用第三方框架修改支付宝存在账号风控、封禁、资产损失、设备与数据风险，全部由使用者自行承担。
3. 本项目不主动收集、上传、出售个人信息；本地日志与抓包可能含敏感数据，请自行脱敏保管。
4. 本项目按“现状”提供，不保证任务成功、奖励到账、账号安全或版本兼容。
5. 禁止用于诈骗、洗钱、赌博、传销、侵犯隐私、攻击系统、批量注册或其他违法活动。

## 安全与发布边界

签名、口令、账号、设备标识、本机路径与真实日志只保留在本地，不进入公开仓库。详见 [SECURITY.md](SECURITY.md)。

## 授权说明
本项目基于 [Dragon813 版 Sesame-GR](https://github.com/Dragon813/Sesame-GR)、[TKaxv-7S 版 Sesame](https://github.com/SenOffical/Sesame-TK)、[constanline 版 XQuickEnergy](https://github.com/constanline/XQuickEnergy) 与 [pansong291 版 XQuickEnergy](https://github.com/pansong291/XQuickEnergy) 开发。

本项目采用 [MIUIX](https://github.com/compose-miuix-ui/miuix) 提供 Xiaomi HyperOS 设计风格的组件库，并基于 [libxposed](https://github.com/libxposed/api) API 102 运行于 LSPosed 框架。

遵循前述所有基于库的协议，并**禁止**用于任何商业用途、禁止二次修改后**闭源**发布。

第三方组件及其对应的许可证原文已收录于 [licenses/](licenses/) 目录：

| 组件 / 项目 | 许可证 | 文件 |
| --- | --- | --- |
| 本项目自身 | GPL-3.0 | [LICENSE](LICENSE) |
| [Dragon813/Sesame-GR](https://github.com/Dragon813/Sesame-GR) | GPL-3.0 | [licenses/LICENSE-dragon813-sesame-gr.txt](licenses/LICENSE-dragon813-sesame-gr.txt) |
| [LSPosed/LSPosed](https://github.com/LSPosed/LSPosed) | GPL-3.0 | [licenses/LICENSE-lsposed.txt](licenses/LICENSE-lsposed.txt) |
| [constanline/XQuickEnergy](https://github.com/constanline/XQuickEnergy) | Apache-2.0 | [licenses/LICENSE-xquickenergy-constanline.txt](licenses/LICENSE-xquickenergy-constanline.txt) |
| [pansong291/XQuickEnergy](https://github.com/pansong291/XQuickEnergy) | Apache-2.0 | [licenses/LICENSE-xquickenergy-pansong291.txt](licenses/LICENSE-xquickenergy-pansong291.txt) |
| [compose-miuix-ui/miuix](https://github.com/compose-miuix-ui/miuix) | Apache-2.0 | [licenses/LICENSE-miuix.txt](licenses/LICENSE-miuix.txt) |
| [libxposed/api](https://github.com/libxposed/api) | Apache-2.0 | [licenses/LICENSE-libxposed-api.txt](licenses/LICENSE-libxposed-api.txt) |

## 特别说明
- 本模块完全免费开源，没有任何收费，请勿二次贩卖。
- 本项目**不支持**合并任何通过修改数据而**实际获利**的功能 PR。
- 鉴于项目的特殊性，本项目可能在任何时间**停止更新**或**删除**。

## 特别感谢
- 感谢芝麻粒生态的维护者与贡献者们（TKaxv-7S、Dragon813、LazyImmortal、Fansirsqi 等）的无私付出。


