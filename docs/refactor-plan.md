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
| 3 | 主线程 IO 治理：仍在 UI 线程的 shell / 文件调用全部移到 io 线程 | 性能 | 待做 |
| 4 | 巨型类拆分：`MainActivity` 拆成「页面构建 / 轮询 / 动作」三块；`DeploySectionView` 按职责拆 | 可读性 | 待做 |
| 5 | 公共设施抽取：`Shell`（统一超时与错误）、`Async`（io 线程 + 主线程回调）、`UiKit`（dp/文字/面板/弹窗/Toast） | 可读性 | 待做 |
| 6 | 重复流程合并：服务端 / addons / 世界 / 备份四条导入链路共用「复制 → 解压 → 落位 → 校验」 | 可读性 | 待做 |
| 7 | 列表渲染增量化：玩家 / 备份 / 世界列表只更新变化行，不再整块重建 | 性能 | 待做 |
| 8 | 常量集中：尺寸 / 颜色 / 时长从各 View 收拢到一处 | 可读性 | 待做 |
| 9 | 死代码与命名清理（未用字段、重复的 compareVersion 之类） | 可读性 | 待做 |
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
