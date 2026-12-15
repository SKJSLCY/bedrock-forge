# addons 分组（.bf_addons.json）

## 为什么有这个文件

`.mcaddon` 的标准形态是「一个 zip 里放多套包」（行为包 + 资源包，偶尔还有脚本包）。
按单包逐个列出来会让一个 addon 变成两三条记录，也没法「一键启停/备份/删除整套」。
所以导入时把「这一批包属于哪个 addon」记下来，存在实例目录：

```
/data/local/tmp/mcbds/server/.bf_addons.json
{
  "addons": [
    {
      "id": "g1796547527911",
      "name": "TestAddon",
      "time": 1796547527911,
      "packs": [
        "behavior_packs/MyAddon 行为包",
        "resource_packs/MyAddon 资源包"
      ]
    }
  ]
}
```

`packs` 里存的是**相对实例目录的路径**，所以换实例版本后仍然对得上。

## 页面逻辑

| 动作 | 行为 |
|---|---|
| 扫描 | **一次** shell 把所有 `behavior_packs / resource_packs`（含 development_*）里的 `manifest.json` 连带内容取回，解析出 uuid / 类型 / 版本 / 是否脚本包 |
| 分组 | 先按 `.bf_addons.json`，剩下的包（手动放进来的、老版本导入的）各自成单包组 |
| 详情 | 弹窗列出该 addon 的每个包：类型 / 版本 / 启用状态 / UUID / 相对路径 |
| 全部启用/关闭 | 逐包写入世界的 `world_behavior_packs.json` / `world_resource_packs.json`（按 uuid 去重后追加或移除） |
| 备份 | `tar czf /sdcard/Download/MCBDS/addons-<名字>-<时间>.tar.gz -C <实例目录> <这些包>` |
| 删除 | 先从世界配置里取消启用，再 `rm -rf` 每个包目录，最后从 `.bf_addons.json` 里删掉这一组 |

## 历史 BUG：退出再进入 addons 消失

老实现是「每个包 3 次 shell（test -d / cat manifest / cat uuid）」，一个 addon 两套包就是 6+ 次调用；
低端机上很容易碰上 Shizuku 超时，扫描半途抛异常 → 页面停在「读取失败」或空列表，看起来就是「导入的 addon 不见了」。

现在改成**一次 shell 批量取回**（`for d in ...; do [ -f ... ] && { echo @@BP $d; cat ...; }; done`），
加上分组只依赖 `.bf_addons.json`，与世界的启用状态无关，所以退出再进来一定还在。

## 第二轮修复：为什么「导入成功但列表里看不到」

老扫描只认 `<包目录>/manifest.json`（深度 0）。而 `.mcaddon` 常见两种形态会让这条判断失效：

| 形态 | 老逻辑结果 |
|---|---|
| `behavior_packs/MyAddon/InnerPack/manifest.json`（包里再套一层） | 整条不列 → **看不见** |
| 解压出来的目录里没有 manifest（只有子目录 / 只有 assets） | 整条不列 → **看不见** |

现在每个目录都会往下找一到两层 manifest；**找不到 manifest 的目录也照样列出来**（名字用目录名），
宁可多显示一条，也不让用户以为“导入没成功”。

另外加了两样排查手段：

1. 页面多一个 **「显示系统包（诊断）」** 按钮 —— 关掉 `isBuiltinPack` 过滤，把 BDS 自带的
   `vanilla` / `chemistry` / `experimental_*` 一起列出来。如果用户自己的包被这个名字规则误杀，
   点开就能看见，也能立刻确认是过滤问题。
2. 扫描结果、读取失败都写进 `AppLog`（App 的「日志」页可见）：
   `[addons] 扫描到 N 个包` / `[addons] 读取失败：…`。

真机验证（Redmi apollo）：

- 造 `NestedAddon/InnerPack/manifest.json` → 列表出现「嵌套行为包」；
- 造无 manifest 的 `NoManifest` 目录 → 列表出现「NoManifest」；
- 三个包连续两次进出 addons 页都是「共 3 个 addon（3 个包）」，不再消失。

## 第三轮：把「导入失败」变成看得见的事

上一轮修了扫描，但导入本身失败时用户只能看到一句小字，而且 AppLog 只在内存里 —— 出问题后无从查起。
这一轮补三样：

1. **AppLog 落盘**：每条日志追加到 /data/local/tmp/mcbds/app.log（超 2 MB 自动截到最近 1500 行），
   出问题可以直接 db shell cat /data/local/tmp/mcbds/app.log。
2. **导入过程逐条记账**：
   `
   [addons] CoolAddon.mcaddon：解压后找到 2 个 manifest
   [addons] 导入 CoolAddon 资源包 -> resource_packs
   [addons] 导入 CoolAddon 行为包 -> behavior_packs
   [addons] CoolAddon.mcaddon：成功 2 / 失败 0
   `
   找不到 manifest 时还会把**压缩包前 12 个条目**打进日志，直接看出 archive 结构。
3. **导入结果弹窗**：成功/失败数量 + 失败时列出具体目录，不再只闪一句 toast。

真机端到端验证（.mcaddon 结构 = Packs/CoolAddon_BP|RP/manifest.json，BP 带 script 模块）：

| 检查 | 结果 |
|---|---|
| 解压找到 2 个 manifest | ✅ |
| 行为包 → ehavior_packs/CoolAddon 行为包 | ✅ |
| 资源包 → esource_packs/CoolAddon 资源包 | ✅ |
| 列表：「共 1 个 addon（2 个包）」/ 包含 2 个包：行为 1 · 资源 1 · 脚本 1 | ✅ |
| 详情：资源包 + 脚本包（行为包带 script 模块时标为脚本包） | ✅ |
| 退出再进入仍是「共 1 个 addon（2 个包）」 | ✅ |
| pp.log 落盘可读 | ✅ |

## 第四轮：只导入一个包的真正原因

日志抓到这一行就够了：

`
[addons] 导入 血量显示_v1.1.0 BP -> behavior_packs
[addons] 移除同 UUID 旧包：/…/behavior_packs/血量显示_v1.1.0 BP     ← 资源包导入时把行为包删了
`

两个坑叠在一起：

1. **去重用了 grep 整个 manifest**。资源包的 dependencies 里正常会写着行为包的 uuid，
   所以导入资源包时，“找同 UUID 旧包”把刚放进去的**行为包**当成重复项删掉了 → 只剩资源包。
   现在改成把 manifest 取回来 **JSON 解析，只比 header.uuid**。
2. **目录名用了 header.name，而很多 addon 这里是本地化键 pack.name**（真正的名字在
   	exts/*.lang 里）。于是两个包都叫 pack.name，进一步放大了第 1 条。现在遇到
   `x.y` 这种纯 ASCII 标识就当本地化键处理，用 **addon 文件名 + 类型** 兜底：
   血量显示_v1.1.0 BP / 血量显示_v1.1.0 RP；扫描侧同样兜底，详情里也显示这个可读名字。

真机端到端（.mcaddon 里 BP/RP 都用 "name":"pack.name" 且互相依赖对方 uuid）：

| 检查 | 结果 |
|---|---|
| 两个目录都在 | 血量显示_v1.1.0 BP + 血量显示_v1.1.0 RP ✅ |
| 列表 | 「共 1 个 addon（2 个包）」✅ |
| 详情 | 行为包：血量显示_v1.1.0 BP / 资源包：血量显示_v1.1.0 RP ✅ |
| 退出再进入 | 仍是 1 个 addon（2 个包）✅ |

## 第五轮：启用后服务端报「pack was not found」

控制台原文：

`
WARN] Configured pack (id: 9a1cf329-…, version: 1.0.0) was not found and was ignored
WARN] Configured pack (id: 58072b8b-…, version: 1.0.0) was not found and was ignored
INFO] Pack Stack - None
`

根因：这个 addon 是 **ormat_version: 3** 的新格式，版本字段写的是**字符串** "version": "1.1.0"，
而代码只用 `optJSONArray("version")` 解析 → 拿到 null → p.version 为空 → 写入世界配置时退化成默认
`[1,0,0]`。BDS 按 id+版本去找包，版本对不上就「was not found」并忽略。

修法：`versionString(JSONObject)` 同时支持 `[1,1,0]` 与 `"1.1.0"`；header 没有版本就退回第一个 module 的版本。

验证：同一套 addon 重新启用后写入 `"version": [1,1,0]`，重启服务端日志变成

`
INFO] Pack Stack - [00] Health Display (id: 9a1cf329-…, version: 1.1.0) @ behavior_packs/血量显示_v1.1.0 BP
`

不再有 was not found；行为包（含 script 模块）被加载。

**顺带确认的边界**：BDS 的 Pack Stack 只列行为包；资源包不会出现在这一行（单独启用资源包时是 `Pack Stack - None`），
所以「资源包没进 stack」不是失败。而这类「血量显示 / HUD」addon 本身是**客户端**附加包，
要让玩家看到必须由服务端以 required resource pack 下发（`texturepack-required=true` 且包是合法资源包），
否则只在单人/局域网本地世界生效 —— 这是 BDS 的限制，不是 App 的问题。

## 第六轮：一条 addon 显示成「一个已启用 / 一个未启用」

原因：**同一个 addon 在 .bf_addons.json 里有多条记录**（反复导入 → 每次都 append 一条）。
列表按记录渲染，就变成好几行；每行只包含一部分包（第一条吃掉 BP，第二条吃掉 RP），
于是出现「一行已启用、一行未启用」，点其中一行的「全部启用」只影响它自己那部分。

修法（两处）：

1. `registerGroup()`：导入前先把与本次包路径**有重叠**的旧记录删掉，重复导入不再堆积；
2. `group()`：加载后按 **name** 把同名记录合并成一条（包取并集、同一个包只归属一条），
   并把合并结果**写回** `.bf_addons.json` —— 文件自我修复，不用手动清。

真机验证：手工把分组文件改成 3 条（血量显示拆成 BP 一条 + RP 一条，外加菜单一条）→
打开 addons 页显示「共 **2** 个 addon（4 个包）」，两条都是「包含 2 个包：行为 1 · 资源 1 · 脚本 1」，
分组文件被自动改写为 2 条。

**另外确认的一件事**：服务端运行期间会**用内存状态回写**世界的 `world_*_packs.json`，
所以「运行中改启用状态」会被服务端覆盖 —— 改 addons 启停必须在**停服状态**下做（App 已有该检查）。

## 第七轮：「部分启用」点「全部启用」只写入了 BP

现象：分组状态为部分启用（BP 已启用、RP 未启用），点「全部启用」后
`world_resource_packs.json` 仍是 `[]`，界面还提示「已启用 血量显示_v1.1.0」。

定位：

- 详情里 RP 显示「版本 未知 / UUID：未知」；
- 设备上的 `resource_packs/血量显示_v1.1.0 RP/manifest.json` 手工删 `pack_scope` 时
  留下了尾逗号（JSON 非法），`JSONObject` 解析抛异常被忽略 → `p.uuid` / `p.version` 为空；
- 旧 `toggleAddon` 的 `if (p.uuid.isEmpty()) continue;` 静默跳过 RP，BP 照写，
  最后仍 toast「已启用」。

修复：

1. 设备现场：去掉尾逗号（保留“无 pack_scope”的编辑意图），manifest 499 字节、合法 JSON；
   `manifest.json.bak` 未动，设备原文件另已 tar 备份到 `.tooling/backups/device-*/`。
2. App：`toggleAddon` 写入前先校验整组所有包，任一包缺 UUID/版本就整组报错
   （status + toast + AppLog），**一条世界配置都不写**；成功后 AppLog 记录启用/关闭与包数。

真机验证（Redmi apollo，服务端停止）：

| 场景 | 结果 |
|---|---|
| 部分启用 → 全部启用 | BP 写入 `9a1cf329… / [1,1,0]`，RP 写入 `58072b8b… / [1,1,0]`，界面「已全部启用」 ✅ |
| 全部关闭 | 两个世界配置均为 `[]`，界面「未启用」 ✅ |
| 无效 manifest 测试包（尾逗号） | 整组报错「清单无效：缺少 UUID 或版本」，两个世界配置保持 `[]` ✅ |
| logcat `-b crash` | 无 bedrockforge 崩溃 ✅ |

注意：`.bf_addons.json` 只存相对路径，manifest 损坏不会影响分组本身，所以列表里仍能看到该 addon，
但详情会是「版本/UUID 未知」。遇到这种情况先修 manifest，再启用。
