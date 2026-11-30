# 底部栏「拉伸胶囊」与页面错峰入场（0.3.1 · 简约主题）

移植自组件 #043「Stretching pagination」（MIT License (c) 2026 Seokwoooo · lucianlabs.dev/uxui-prompt/#043）。
原组件是网页（HTML + CSS + 原生 JS），本项目是 Android Java 原生界面，因此按本项目的做法重写为自定义 View + 属性动画，
结构与动效参数照搬，视觉语言仍用简约主题自己的色板与圆角。

## 1. 先说清楚项目结构（Check first）

| 项 | 结论 |
|---|---|
| 框架 | **Android 原生 Java**（无 Gradle，`app/build.ps1` 构建；无 React/Vue/HTML 页面） |
| 样式方式 | 代码里直接画：`MinecraftUi` 里的 `Drawable`（`rounded` / `BevelDrawable` / `OreBlock` 等）+ 主题静态色 |
| 主题机制 | `ThemeManager` 读 `shared_prefs/ui.xml` 的 `theme`（classic / minimal / ore / liquid）与 `theme_mode`（light / dark），写入 `MinecraftUi.MINIMAL / ORE / LIQUID / DARK` |
| 插入点 | 底部热栏：`MainActivity.buildHotbar()`（`navSlots` 四个格子）+ `setHotbarActive()`；页面切换 `MainActivity.showPage()` |
| 替换目标 | 原来每个格子各自铺一张 `hotbarSlotDrawable(active)` 实心底；简约主题下改为「整条栏里一颗会拉伸的胶囊」 |

## 2. 组件怎么落到本项目

| 原组件 | 本项目 |
|---|---|
| `.u043-pager` + `.u043-ind`（拉伸选中块） | `HotbarPillBar`：一个 `LinearLayout` 子类，在 `dispatchDraw` 里先画胶囊再画格子 |
| `.u043-num` 大号页码上下滚动 | **没有移植** —— 本项目底部栏没有页码，也没有对应的滚动数字位；不臆造新设计 |
| `.u043-grid` 图块逐张从移动方向进来 | `PageEntrance`：把新页面滚动容器里的卡片按同样节奏错峰入场 |
| `prefers-reduced-motion` | 复用 `MainActivity.animationsDisabled()`（系统动画时长 = 0）：胶囊直接跳、卡片直接显示 |

## 3. 动效参数（照搬，未改数值）

**胶囊拉伸**（原 CSS：`.go-r .u043-ind{transition:right .32s ease, left .55s spring .08s}`）

| 边 | 时长 | 曲线 | 延迟 |
|---|---|---|---|
| 领先边 | 320 ms | `cubic-bezier(.2,.8,.2,1)` → `PathInterpolator(0.2,0.8,0.2,1)` | 0 |
| 跟随边 | 550 ms | `cubic-bezier(.34,1.45,.64,1)` → `PathInterpolator(0.34,1.45,0.64,1)` | 80 ms |

方向由「当前胶囊中心 vs 目标格子中心」判断：向右移动时右边缘领先、左边缘滞后；向左反之。
跳得越远，拉伸得越长 —— 与原组件一致。

**卡片错峰入场**（原 JS：`d = (dir>0 ? k%3 : 2-k%3)*40 + (k>2?30:0)`，再用 640 ms 的 keyframes）

| 项 | 取值 |
|---|---|
| 错峰 | 每档 40 ms；第 3 张起再加 30 ms |
| 起跑延迟 | 166 ms（原组件在 25% 处的 `steps(1)` 换图点）+ 上述错峰 |
| 单张时长 | 474 ms |
| 曲线 | `cubic-bezier(.34,1.4,.64,1)` |
| 位移 / 缩放 | 从移动方向偏 26dp、缩放 .92 → 归位 |

一处刻意的实现差异：原组件的图块是「到点瞬间隐藏再弹回」，本项目一开始把**所有**卡片都隐藏，
整页会闪白 166 ms；改成每张卡片**到自己那一档才隐藏**（`withStartAction`），观感与原组件一致而不会闪白。

## 4. 范围

- 只影响**简约主题**（浅色、深色）下底部栏首页 / 控制台 / AI / 设置之间的切换。
- 经典 / 苔石 / 玻璃三套主题完全不变（它们仍用各自的格子底色，`HotbarPillBar` 根本不会被创建）。
- 不改布局：底部栏尺寸、间距、图标、文案全部原样；只换了选中态的绘制方式。

## 5. 验证（真机 Redmi apollo / Android 17）

| 检查 | 结果 |
|---|---|
| 浅色：首页 → 设置（跨 3 格） | 抓到中间帧：胶囊从首页拉到设置，右边缘已到位、左边缘还在追（AI 格子被覆盖），随后收拢到设置单格；接着全白期的页面已完全可读 |
| 浅色：设置 → 首页（反向） | 抓到中间帧：胶囊从设置向左拉，覆盖控制台位置、左边缘已到首页，方向判断正确 |
| 像素差分（入场动画是否真的在动） | 「切换后首帧」与「稳定帧」相比有 34,185 个像素差异（内容区 y305–2364），第三帧仍有 7,963 个差异 → 卡片确实在动；胶囊区域单独差分 30,020 像素 → 胶囊也在动 |
| 深色 | 胶囊用深色主题的强调色（浅薰衣草），标签与图标自动转为深色，底部栏其余部分不变 |
| 减弱动画（`animator_duration_scale=0`） | 胶囊直接落到目标格、页面无错峰位移，切换正常，无卡顿 |
| 键盘 / 方向键 | **未接**：本项目底部栏没有方向键绑定，也没有硬件键盘的翻页交互，未新增按键行为 |

## 6. 未能验证 / 已知限制

- 没有页码元素，所以「大号数字上下滚动」这一半效果无法落地（不臆造）。
- 横屏、平板宽度下的胶囊位置未逐尺寸核对（本项目目前只在竖屏真机上看过）。
- 屏幕阅读器：胶囊是纯绘制层（不参与无障碍树），选中态仍通过图标/文字颜色与 `showPage` 的可见性表达；
  原组件的 `aria-current="page"`、`aria-label` 在原生 `Button`/格子这层没有等价实现（格子是 `LinearLayout` + 点击）。
