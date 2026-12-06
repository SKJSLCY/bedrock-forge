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
