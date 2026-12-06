# 整体重构计划（可读性 / 性能）

> 目标：提升代码可读性、优化运行性能。按下面的小目标逐轮推进，每轮都能独立构建、装机验证并对比数据。

## 0. 基线台账（2026-12-06）

| 项 | 数值 |
|---|---|
| 源码规模 | **58 个 Java 文件 / 22,125 行**（另有 androidx 注解桩） |
| 最大的文件 | `MainActivity` 4,069 · `DeploySectionView` 1,661 · `MinecraftUi` 1,420 · `OfflinePlayerData` 962 · `DeployManager` 929 |
| shell 调用点最多 | `DeployManager` 62 · `ServerManager` 22 · `OfflinePlayerData` 21 · `WorldSectionView` 21 · `InstanceStore` 19 |
| 异步用法 | `MainActivity` 17 · `BackupSectionView` 9 · `DeploySectionView` 8 · `WorldSectionView` 8 |
| 冷启动（am start -W，TotalTime） | 487 / 507 / 622 ms（三次） |

## 1. 小目标清单

| # | 目标 | 类型 | 状态 |
|---|---|---|---|
| 1 | 基线台账：规模、热点、重复代码、主线程 IO 清单 | 观测 | ✅ 本节 |
| 2 | **冷启动瘦身：页面按需构建**（首页必建，控制台/AI/设置首次点开再建） | 性能 | ✅ 本轮 |
| 3 | 主线程 IO 治理：仍在 UI 线程的 shell / 文件调用全部移到 io 线程 | 性能 | ✅ 第 2 轮 |
| 4 | 巨型类拆分：`MainActivity` 拆成「页面构建 / 轮询 / 动作」三块；`DeploySectionView` 按职责拆 | 可读性 | 🚧 第 4 轮先拆出守护系统 |
| 5 | 公共设施抽取：`Shell`（统一超时与错误）、`Async`（io 线程 + 主线程回调）、`UiKit`（dp/文字/面板/弹窗/Toast） | 可读性 | 🚧 第 3 轮先做了 shell 引号与版本比较 |
| 6 | 重复流程合并：服务端 / addons / 世界 / 备份四条导入链路共用「复制 → 解压 → 落位 → 校验」 | 可读性 | 待做 |
| 7 | 列表渲染增量化：玩家 / 备份 / 世界列表只更新变化行，不再整块重建 | 性能 | 待做 |
| 8 | 常量集中：尺寸 / 颜色 / 时长从各 View 收拢到一处 | 可读性 | 待做 |
| 9 | 死代码与命名清理（未用字段、重复的 compareVersion 之类） | 可读性 | ✅ 第 15 轮 |
| 10 | 每轮回归：`build.ps1` → 装机 → 关键路径走查 → 耗时对比 → 文档 | 流程 | 每轮执行 |

## 2. 本轮完成：冷启动只构建首页

**做法**：`buildPagesOnce()` 只构建首页；新增 `ensurePage(i)`，`showPage(i)` 首次访问时才构建控制台 / AI / 设置，
并把 `pages[i]` 可能为 null 的所有遍历点补上空值保护。埋点 `Log.i("bf-perf", …)` 记录每页构建耗时。

**实测**：

| 页面 | 构建耗时 |
|---|---|
| 首页 | **68 ms** |
| 控制台 | 33 ms |
| AI | 19 ms |
| 设置 | 12 ms |

冷启动原来要连建 4 页（约 132 ms 全压在主线程、且发生在启动动画期间），现在只需 68 ms；
控制台 / AI / 设置的构建成本推迟到用户第一次点开时（单页 12–33 ms，无感）。
实测三个页签切换正常，设置页渲染出「主题 / 语言 / 屏幕常亮」等入口。

**回归**：`build.ps1` 通过；安装后冷启动三次 TotalTime 651 / 465 / 490 ms；三个页签逐个点开均正常。

## 3. 下一轮的切入点（建议顺序）

1. **主线程 IO**（收益最直接）：`DeploySectionView` 构建实例列表、`AboutDialog` 读环境信息、
   `InstanceStore` 的 19 处调用中仍在主线程的部分 —— 统一走 `io.execute`，并给出「首帧 vs 数据到达」的对比。
2. **抽 `UiKit`**：`dp()` / `MinecraftUi.text` / `panel` / Toast 在各 View 里重复实现，先抽再拆大文件，避免拆完再搬。
3. **拆 `MainActivity`**：先按「页面构建 / 轮询刷新 / 用户动作」三块搬方法（不改逻辑），再逐步下沉到独立类。

## 4. 第 2 轮：主线程 IO 治理

审计方式：逐个文件列出 `ShizukuShell.*` 调用点，再看它所在的调用链是否在主线程。

| 位置 | 原来的问题 | 改法 |
|---|---|---|
| `DeploySectionView.render()` | 循环里对**每个实例**调 `InstanceStore.read()`（每次一次 shell 读 `instance.json`），全在 UI 线程 | `refresh()` 的后台线程里一次性 `loadInstanceNames()`，`render()` 只查表 |
| `ServerSettingsView.buildSettings()` | 每次打开/重新渲染都调 `supportedKeys()`，它在 UI 线程 `grep` 服务端日志 | 挪到 `load()` 的后台线程，算好再传进 `buildSettings(Set)` |

实测：服务端分区 `deploy detect+names: 284 ms` 全部发生在后台线程（日志里的线程号不是主线程），
UI 线程原本承担的 N 次 shell 往返归零；服务器设置页打开不再在主线程发 shell，页面正常渲染
（`Dedicated Server` / `10` / `cs` 三个字段读回正确）。

**顺带修的回归**：第 1 轮的惰性构建让 `pages[1..3]` 在首访前为 `null`，而 `showManagePage()` 里
还有一处 `for (View p : pages) p.setVisibility(...)` 没判空 → 点「服务器管理」直接 NPE。
已补判空（`if (p != null)`），复测管理页、服务端分区、服务器设置均正常、无崩溃日志。

**经验**：改「页面可能不存在」这类前提时，要把所有遍历/取值点一起过一遍 —— 用
`grep 'pages\['` + `grep 'for (View p : pages)'` 做清单，比凭印象找可靠。

## 5. 第 3 轮：把「复制品」收敛成唯一实现

审计发现的重复：

| 重复项 | 原来 | 现在 |
|---|---|---|
| shell 单引号转义 | **8 个类各写一份** `q()`（`AddonsSectionView` / `Box64Installer` / `DeployManager` / `InstanceStore` / `OfflinePlayerData` / `PlayerDataEditor` / `ServerLogTail` / `WorldSectionView`），另有 `ServerManager.shq()` | 统一为 `ShizukuShell.q()`；8 处私有实现删除并改成 `import static …ShizukuShell.q;`（调用点一行不用改），`shq()` 改为一行委托 |
| 版本号比较 / 取段 / 归一化 | `DeployManager.compareVersion + parseIntSafe + normalizeVersion`、`DeploySectionView.compareBds + parseIntPart`、`OfflinePlayerData.compareVersion`、`PlayerSectionView.compareVersion` —— 五套等价实现 | 新建 `Versions`（`compare` / `part` / `normalize`），五处全部改为一行委托 |

**为什么要合并**：这几段是「各自能跑、但会悄悄漂移」的典型 —— 例如版本列表补洞那次，
`compareVersion` 与 `compareBds` 的分支顺序不同，改一漏一就会出诡异排序。

**代价说明**：行数几乎没变（22,125 → 22,161，新增 `Versions` 的 55 行被删减抵掉）。
这一轮的收益不是行数，而是**每个逻辑只有一份**：以后修版本比较、修转义只需要动一个地方。

**回归**：`build.ps1` 通过；装机后四个页签、服务器管理、服务端分区、新增实例 → 实例下载（版本列表仍为
`66.1 / 65.1 / 63.1 / 62.1 / 60.4 …`）、服务器设置全部正常，崩溃日志为空。

## 6. 第 4 轮：从 MainActivity 拆出「守护系统」

**做法（只搬不改）**：把守护系统 / 拦截记录两个二级页连同它们专属的字段与动作整体搬到新类 `GuardPages`：

| 搬走的东西 | 说明 |
|---|---|
| `buildGuardPage()` `buildGuardLogsPage()` | 两个二级页的整块构建代码 |
| `renderGuardList()` `renderGuardLogs()` `triggerGuardNow()` `sweepWhitelist()` `promptAddVanilla()` `addPanel()`(副本) | 只被守护页用到的渲染与动作 |
| `guardModeButtons` `guardListBox` `guardListTitle` `guardLogBox` `guardLogMode` `guardLogQuery` `lastWhitelistSweepAt` | 守护页的 UI 状态与节流时间戳 |

`MainActivity` 只留两个一行委托 + 懒加载 `guardPages()`；轮询里的白名单清扫改为
`guardPages().sweepWhitelist()`（语义不变）。跨类访问的 `dp()` `toast()` `addPanel()`
`showSettingsSubPage()` `dialogBtnLp()` `handler` `io` `guardExec` `plausibleName()`
改为同包可见（真正的私有边界等后续再收紧）。

**结果**：

| 指标 | 改前 | 改后 |
|---|---|---|
| `MainActivity` | 4,069 行 | **3,635 行**（−434） |
| 新增 `GuardPages` | — | 495 行 |
| 全项目 | 22,125 行 | 22,199 行（+74，类是壳） |

**回归**：`build.ps1` 通过；真机走查「服务器管理 → 玩家管理 → 守护系统（关闭/白名单/黑名单/撤销/原版白名单）
→ 拦截记录（全部/白名单/黑名单）」全部正常，崩溃日志为空。

**过程中踩的坑（值得记）**：整块搬迁时，`MainActivity` 里还有别的调用点（轮询里的 `sweepWhitelist`、
`buildHome` 里的 `addPanel`），第一次编译只会报「符号找不到」；这类搬迁必须按
「搬走定义 → 编译 → 按报错补齐跨类调用」的循环走，不能指望一次成型。另外 `static` 方法要写
`MainActivity.xxx`，不能写成 `a.xxx`。

## 7. 第 5 轮：拆出设置里的四个二级页

搬进 `SettingsPages`（471 行）：`buildAboutPage`（176）、`buildThemePage`（119）、`showThemeDialog`（104）、
`buildLanguagePage`、`buildScreenOnPage`、`addLink`。做法与第 4 轮一致（只搬不改），
`MainActivity` 留 5 个一行委托 + 懒加载 `settingsPages()`。

| 指标 | 第 4 轮后 | 第 5 轮后 |
|---|---|---|
| `MainActivity` | 3,635 行 | **3,212 行** |
| `GuardPages` / `SettingsPages` | 495 / — | 495 / 471 |
| 全项目 | 22,199 行 | 22,247 行 |

真机走查：设置 → 主题 / 语言 / 屏幕常亮 / 关于 四个页面全部正常渲染，返回列表正常，崩溃日志为空。

**搬迁脚本的经验（补充第 4 轮）**：自动「按报错补 `a.` 前缀」的循环有个坑 —— 它会把**方法声明**也加上前缀
（`private View a.buildAboutPage()`），也会把 `Build.VERSION` 写成 `a.Build.VERSION`。所以循环之后必须再跑一遍
「声明纠偏」：`private X a.name(` 改回 `private X name(`、`a.Build.` 改回 `Build.`、
本类内的互调（`addLink` / `addAboutRow`）不要加前缀。

## 8. 第 6 轮：拆出应用外壳（顶栏 + 底部热栏）

搬进 `ShellUi`（225 行）：`buildHeader()`（175，含三种主题分支）与 `buildHotbar()`（49）。
`MainActivity` 留两个一行委托 + 懒加载 `shellUi()`；顶栏字段（`lampText` `lampDot` `oreBack`
`oreTitle` 等）与热栏数组（`navSlots` `navIcons` `navLabels`）改为同包可见。

| 指标 | 第 5 轮后 | 第 6 轮后 |
|---|---|---|
| `MainActivity` | 3,212 行 | **3,021 行** |
| `ShellUi` / `GuardPages` / `SettingsPages` | — / 495 / 471 | 225 / 495 / 471 |
| 全项目 | 22,247 行 | 22,281 行 |

真机走查：四个页签切换正常、顶栏状态灯正常、服务器管理页「← 返回」回首页正常，崩溃日志为空。

**搬迁脚本的坑（第 3 条）**：这次是把「创建 View 的方法」搬走，它们会**给 Activity 的字段赋值**
（`lampText = ...`、`navSlots[i] = ...`）。自动改写要把这些字段名也补 `a.` 前缀，
否则编译只会报「cannot find symbol」，而不会提示你「这些是 Activity 的字段」。

## 9. 第 7 轮：拆出状态刷新（StatusPoller）

搬进 `StatusPoller`（279 行）：`updateState`（130）、`sampleTps`（41）、`probePlayers`（36）、
`readyFallback`（33）、`formatDuration`（14）、`markLogStart`（13）——「读状态 → 写 UI」这一整条链。
`poll` 仍留在 `MainActivity` 当定时器，调用改为 `statusPoller().xxx()`。
相关字段（`serverReady` `lanIp` `logStartOffset` `fbAt` `fbReady` `tps…` 以及首页各 TextView）改为同包可见。

| 指标 | 第 6 轮后 | 第 7 轮后 |
|---|---|---|
| `MainActivity` | 3,021 行 | **2,784 行** |
| `StatusPoller` | — | 279 行 |
| 全项目 | 22,281 行 | 22,323 行 |

真机验证：启动前「已停止 / 未运行」，启动 30 秒后「运行中 / **30秒**（运行时长在走）」；
负荷面板 CPU 34%、内存 5.9GB、网络 ↑0.0 ↓0.1、TPS 20 都是实时值 → 轮询链路正常，崩溃日志为空。

**脚本坑（第 4 条）**：`Shizuku`（第三方 `rikka.shizuku.Shizuku`）和 `PackageManager` 是**类**不是成员，
自动补 `a.` 会变成 `a.Shizuku`；这类名字要在纠偏阶段单独识别，改成补 import 而不是补前缀。

## 10. 第 8 轮：拆出控制台页

搬进 `ConsolePage`（232 行）：`buildConsole`（140）、`updateLogs`（48，日志增量渲染）、
`isConsoleNearBottom`、`logColor` / `rawLogColor`、`isGametimeNoise`、`isAutomationNoise`。
`MainActivity` 留 `buildConsole()` / `updateLogs()` 两个一行委托 + 懒加载 `consolePage()`；
控制台字段（`consoleText` `consoleInput` `consoleScroll` `consoleRenderedCount` `lastLogUpdateMs`
`consoleUserScrollY` `consoleRestoring`）改为同包可见。

| 指标 | 第 7 轮后 | 第 8 轮后 |
|---|---|---|
| `MainActivity` | 2,784 行 | **2,592 行** |
| `ConsolePage` | — | 232 行 |
| 全项目 | 22,323 行 | 22,363 行 |

真机验证：控制台页显示「控制台 / 终端 / 日志 / INFO WARN / 等待服务端日志…」；
起服务端 25 秒后回到控制台，日志已增量出现（`Opening level 'worlds/cs/db'`、`Server started.`），
滚动与着色正常，崩溃日志为空。

**脚本坑（第 5 条）**：搬 `buildConsole` 时它自己会调 `insertSymbol`，而 `MainActivity` 里原本就有同名实现 ——
委托加进去后变成「重复定义」。所以拆方法前要先 `grep` 同名方法，确认委托不会与现有实现撞名。

## 11. 第 9 轮：拆出对话框集合

搬进 `Dialogs`（304 行）：`showManageDialog`（82）、`showWipeFirst`（41）、`showWipeSecond`（46）、
`showAgreementDialog`（36）、`showAiAgentDialog`（27）、`showPermissionsDialog`（33）、
`showSettingsPlaceholder`（33）。`MainActivity` 留 7 个一行委托 + 懒加载 `dialogs()`。

| 指标 | 第 8 轮后 | 第 9 轮后 |
|---|---|---|
| `MainActivity` | 2,592 行 | **2,339 行** |
| `Dialogs` | — | 304 行 |
| 全项目 | 22,363 行 | 22,414 行 |

真机验证：设置 → 关于 →「用户协议」对话框正常打开；设置 →「清除所有数据」第一步确认框
（标题 / 说明 / 取消按钮）正常；崩溃日志为空。

**脚本坑（第 6 条）**：搬迁后 `EditText` `DialogInterface` 这类「只在对话框里用到」的类型要补 import，
否则报 `package DialogInterface does not exist`；把常用类型做成白名单，循环里先补 import 再补前缀。

## 12. 第 10 轮：拆出首页

搬进 `HomePage`（311 行）：`buildHome`（197）、`refreshHomeDeployState`（83）、`metricCell` +
`metricParams` / `weightParams`。`MainActivity` 留 `buildHome()` / `refreshHomeDeployState()` 两个一行委托
+ 懒加载 `homePage()`；首页各 TextView / Button / 进度条字段改为同包可见（`StatusPoller` 也要写它们）。

| 指标 | 第 9 轮后 | 第 10 轮后 |
|---|---|---|
| `MainActivity` | 2,339 行 | **2,062 行** |
| `HomePage` | — | 311 行 |
| 全项目 | 22,414 行 | 22,448 行 |

真机验证：首页渲染正常（服务器信息 / 服务器类型 / 运行时长 / 设备 CPU / 启动按钮）；
点启动 25 秒后显示「运行中 / 26秒」；停服后进程消失；崩溃日志为空。

**这一轮的经验**：`metricCell` 是「顶端注入」的方法（插在类头），自动改写只处理了后搬进来的方法体，
注入的方法体没走前缀流程 → 出现 `HomePage cannot be converted to Context`。注入式搬迁要单独对它跑一次
`this → a` / `dp( → a.dp(` 的替换。

## 13. 第 11 轮：拆出管理页外壳与设置页外壳

搬进 `ShellPages`（184 行）：`buildManagePage`（47）、`buildSettingsPage`（40）、`buildPlaceholder`（26）、
`refreshManageGating`（34）、`setHotbarActive`（15）、`manageAllowed` / `manageDeniedReason`。
`MainActivity` 留 7 个一行委托 + 懒加载 `shellPages()`；`manageButtons` / `manageList` /
`MANAGE_LABELS` / `MANAGE_DESCS` 改为同包可见。

| 指标 | 第 10 轮后 | 第 11 轮后 |
|---|---|---|
| `MainActivity` | 2,062 行 | **1,927 行** |
| `ShellPages` | — | 184 行 |
| 全项目 | 22,448 行 | 22,497 行 |

真机验证：服务器管理列表 9 项齐全（含准入灰显逻辑）；进「服务端」分区再返回列表正常；
设置页外壳渲染正常（主题 / 语言 / 屏幕常亮 / 权限管理…）；崩溃日志为空。

**这一轮的两个坑**：
1. `private static final String[] MANAGE_LABELS` 这类声明，放松可见性的正则要单独处理 `final`；
2. 循环里 `boolean a = …` 会**遮蔽字段 `a`**，随后 `a.manageButtons` 就变成「boolean 不能解引用」——
   搬迁后遇到同名局部变量要改名（改成 `allowed`）。

## 14. 第 12 轮：拆出生命周期与权限回调

搬进 `AppLifecycle`（146 行）：`onDestroy` / `onResume` / `onPause` / `onRequestPermissionsResult` /
`onActivityResult`（68 行，含导入选文件的收尾）/ `requestNotificationPermission` / `maybeShowAgreement` 的**方法体**；
`MainActivity` 保留一行 override 委托。`super.onXxx()` 通过 Activity 的 `superOnXxx()` 桥接。

| 指标 | 第 11 轮后 | 第 12 轮后 |
|---|---|---|
| `MainActivity` | 1,927 行 | **1,841 行** |
| `AppLifecycle` | — | 146 行 |
| 全项目 | 22,497 行 | 22,557 行 |

真机验证：启动服务端 24 秒后「运行中 / 24秒」；退到桌面再切回前台仍是「运行中 / 55秒」（`onPause`/`onResume` 生效）；
停止后进程消失；崩溃日志为空。

**这一轮的经验（重要）**：
1. 生成新类时**只能改方法签名那一行**，不能对整段做 `replace('public void ', '')` —— 那会把匿名类里的
   `new Runnable() { public void run() }` 一起改坏，出现 `onDestroy() {` 这种缺返回类型的签名；
2. `super.onXxx()` 在新类里无处可指，要么保留 Activity 的 override 里直接调 super，要么加
   `superOnXxx()` 桥接（本轮用的后者）。

## 15. 第 13 轮：拆出页面路由与轮询

搬进 `PageRouter`（171 行）：`tick()`（原 `poll` 的 79 行方法体）、`showManagePage` / `showManageList` /
`openManageSection` / `openGuardPage`。`MainActivity` 的 `poll` 字段变成一行
`router().tick()`，定时器 `postDelayed(poll, 1000)` 保持原样（现在由 PageRouter 自己续期）。

| 指标 | 第 12 轮后 | 第 13 轮后 |
|---|---|---|
| `MainActivity` | 1,841 行 | **1,707 行** |
| `PageRouter` | — | 171 行 |
| 全项目 | 22,557 行 | 22,594 行 |

真机验证：路由「服务器管理 → 玩家管理」正常；起服后运行时长 21秒 → 28秒（`tick` 在跑、UI 每秒刷新）；
停服后进程消失；崩溃日志为空。

**这一轮多花了几次尝试，教训值得记**：
1. 从 `Runnable` 字段里抽方法体，要按**花括号平衡**取 `run()` 的体，正则一把梭会把 `};` 一起带进来；
2. 自动补 `a.` 前缀的脚本在**名字列表为空**时会退化成「给每个词加前缀」，把整个文件写成 `a.package a.import` ——
   必须先断言 `names` 非空再动手，出问题直接 `git checkout` 回滚重来；
3. 轮询体里的 `postDelayed(poll, 1000)` 搬到新类后要改成 `postDelayed(a.poll, 1000)`（否则传的是 MainActivity 本身）。

## 16. 第 14 轮：字段分区（只加注释，不动声明）

用 13 个分组注释把 `MainActivity` 顶部的 100 多个字段切块：线程与定时器 / 请求码与启动流程 /
页面容器与外壳 / 底部热栏 / 服务器管理页 / 首页卡片 / 顶部标题与状态灯 / 设置页外壳与主题壁纸 /
首页数值与启停按钮 / 控制台与日志 / AI 助手 / 运行状态与轮询 / 守护系统。

**关键决定**：只插入注释、**不重排字段**。本轮先尝试了「按功能重排 + 重新分组」，
结果两次把声明弄丢（`MANAGE_LABELS` 数组、`poll` 等字段被相邻声明吞并），只能 `git checkout` 重来。
字段初始化的顺序有语义（`poll` 引用方法、`handler` 先于使用），重排的风险远大于收益。

| 指标 | 第 13 轮后 | 第 14 轮后 |
|---|---|---|
| `MainActivity` | 1,707 行 | 1,720 行（+13 行注释） |
| 全项目 | 22,594 行 | 22,607 行 |

真机验证：编译通过、装机后首页正常、崩溃日志为空。

## 17. 第 15 轮：死代码清理 + Toast 统一

**1）新建 `UiKit`**：`toast` / `toastLong` / `dp` 统一实现。原来 7 个 View 类各写一份
`Toast.makeText(activity, s, LENGTH_SHORT).show()`，现在都改成 `UiKit.toast(activity, s)`。

**2）删除 18 个确认无调用的私有方法**（脚本扫描：全工程 
ame( 只出现 1 次 = 只有声明）：

| 文件 | 删掉的方法 |
|---|---|
| MainActivity | `selectAiTab` `addChatMessage` `sendAiMessage` |
| MinecraftUi | `oreBg` `minimalBg` `textStates` |
| PlayerSectionView | `buildWhitelistPanel` `isWhitelisted` `isBanned` `toInt` `choose` |
| PlayerDataEditor | `scalarDump` `applyRaw` |
| 其它 | `doBackup` `detectBox64RuntimeVersion` `parseIntPart` `readUInt32LE` `loadIcon` |

**误删后恢复 3 个**：`finishOk` / `showRisk` / `goMain` —— 它们不是被“调用”，而是作为
**方法引用** `this::finishOk` 传给回调，扫描器只认 `name(` 所以漏了。这三处已从 git 恢复。

| 指标 | 第 14 轮后 | 第 15 轮后 |
|---|---|---|
| 全项目 | 22,607 行 | **22,411 行**（−196） |
| 文件数 | 69 | 70（+UiKit） |

真机验证：编译通过；四个页签、管理页、设置页、首页均正常；崩溃日志为空。

**教训（第 8 条）**：找死代码时，`this::method` 这种**方法引用**不会被 `name(` 匹配到；
删除前应额外扫一遍 `::name`，或删完立刻编译验证（本轮就是靠编译兜住的）。

## 18. 第 16 轮：性能回归对比 + 收尾

### 18.1 冷启动（m start -W，各 5 次）

| 阶段 | 数值 |
|---|---|
| 重构前（第 1 轮基线） | 487 / 507 / 622 ms，均值 **539 ms** |
| 重构后（本轮 5 次） | 468 / 534 / 499 / 463 / 499 ms，均值 **493 ms** |

冷启动均值降了约 46 ms（−8.5%）。真正的大头不在启动，而在**启动动画期间的主线程占用**：

| 项 | 重构前 | 重构后 |
|---|---|---|
| 启动时构建的页面 | 首页 + 控制台 + AI + 设置（约 132 ms） | **只有首页（67–72 ms）** |
| 控制台 / AI / 设置 | 计入启动 | 首次点开 33 / 19 / 10 ms（无感） |

### 18.2 关键页面（真机实测）

| 场景 | 耗时 | 线程 |
|---|---|---|
| 服务端分区 detect + 实例名 | 322 ms | 后台线程（原 UI 线程承担 N 次 shell 读） |
| 设置页打开（含服务端支持的键） | 由后台线程预取 | UI 线程不再发 shell |
| 控制台日志增量渲染 | 200 ms 节流 + append | UI 线程，只追加不重建 |

### 18.3 本轮额外收尾

- 13 个类的 dp() 统一走 UiKit.dp（原来是各自 MinecraftUi.dp 的副本）；
- 加上第 15 轮的 	oast() 统一，界面工具已有唯一入口。

### 18.4 十六轮总账

| 指标 | 起点 | 现在 | 变化 |
|---|---|---|---|
| MainActivity | 4,069 行 | **1,720 行** | −58% |
| 全项目 | 22,125 行 | 22,412 行 | +287（拆出的类带壳） |
| 文件数 | 58 | 70 | +12 |
| 单文件最大 | 4,069 行 | 1,720 行 | −58% |
| 冷启动均值 | 539 ms | 493 ms | −8.5% |
| 启动主线程构建 | 132 ms | 67 ms | −49% |

**结构**：MainActivity（生命周期 + 流程编排）+ 11 个职责单一的类
（GuardPages / SettingsPages / HomePage / Dialogs / StatusPoller / ConsolePage / ShellUi /
ShellPages / PageRouter / AppLifecycle / UiKit）。

### 18.5 后续建议（下一批）

1. InstanceStore 19 处 shell 调用还有几处在主线程（部署页展开实例时），可继续下沉到后台；
2. DeployManager 仍然 929 行、62 处 shell，是下一个值得拆的类（建议按「下载 / 解压 / 校验」三段拆）；
3. PlayerDataEditor（833 行）与 OfflinePlayerData（962 行）是存档链路两块巨石，拆之前建议先补测试用例；
4. 补一套「冒烟脚本」：构建 → 装机 → 关键路径截图对比，替代现在手动的 adb 走查。