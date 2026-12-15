# 实例升级的数据迁移

> 语义（2026-12-15 修正）：**新建实例一律独立；只有实例菜单「升级此实例」才迁移旧实例数据。**

## 入口与行为

| 入口 | 代码路径 | `freshInstance` | 行为 |
|---|---|---|---|
| 服务端实例卡片 → 实例操作 →「升级此实例」 | `beginInstanceUpgrade` → `doInstanceUpgrade` → `installServer(...,false,...,sourceId)` | `false` | 迁移旧实例数据到新版本实例 |
| 新增实例 → 实例下载 → 选版本 → 输入实例名 | `showVersionList` → `downloadServer` → `promptInstanceName` → `startDownloadServer(...,true,name)` | `true` | 新建空白独立实例 |
| 新增实例 → 从设备导入 ZIP / TAR.GZ | `installLocal` → `installServer(...,true,null,null)` | `true` | 新建空白独立实例 |
| 导入结果丢失后的孤儿导入 | `MainActivity.startOrphanServerImport` → `installServer(...,true,...)` | `true` | 新建空白独立实例 |

- 不带 `freshInstance` 的 `installServer` 便捷重载也默认 `true`；升级必须显式传 `false` 和 `sourceInstanceId`。
- 原来的「新增实例 → 实例下载」里还有一个「升级当前实例（保留世界）」分支，已删除；
  该入口现在固定走实例命名弹窗并传 `fresh=true`。
- 迁移先写 `tmp/server-stage`，全部成功后才把 stage 改名为新实例目录并切换 `SERVER_DIR`；
  迁移中途抛异常时旧实例不受影响。

## 同步内容（仅升级时）

| 数据 | 处理 |
|---|---|
| `server.properties` | 与新包里的配置**逐键合并**（见下） |
| `worlds/` | 整体替换 stage 的 `worlds/`（所有世界，含 `world_*_packs.json`） |
| addons | `.bf_addons.json` 原样复制；`behavior_packs` / `resource_packs` / `development_behavior_packs` / `development_resource_packs` 中 **stage 里不存在的子目录**用 `cp -a` 补进去 |
| 玩家管理 | `allowlist.json`、`permissions.json`、`players.json` 覆盖；`.bf_players-*.json`（分世界玩家记录）全部复制；`keys/` 覆盖 |
| 不迁移 | `.mcbds_version` / `.mcbds_source`（部署时重写）、`.console.in`（启动时重连）、新版本自带的其它文件 |

内置包保留新版本：旧实例里同名的 `vanilla` / `chemistry` 等目录不会覆盖新包，只有新包没有的自定义包会被复制过去。
若自定义包目录名恰好与新内置包同名，同样以新内置包为准（此边界未单独处理）。

## server.properties 合并规则

`ServerPropertiesMerge.merge(oldText, newText)`：

1. 新文件里已有的键 → 用旧文件的原行替换（旧值、空格、等号原样保留）；
2. 新文件独有的键 → 保留新版本的默认值；
3. 旧文件独有的键 → 原行追加到文件末尾；
4. 注释与空行沿用新文件，换行统一为 `\n`（CRLF 会被规整）。

主机单测：`.tooling/tests/ServerPropertiesMergeTest.java`（覆盖同名键覆盖、新键保留、旧键追加、空值、值内含 `=`、重复键、CRLF、无尾换行）→ `OK: merge tests passed`。

## 真机验证（2026-12-15，Redmi apollo，服务端停止）

### A. 新建实例独立性回归

测试包 `bedrock-server-9.9.9.2.zip` 经「新增实例 → 从设备导入 ZIP / TAR.GZ」导入（进度显示
「新建独立实例（不复制世界）…」）：

| 项 | 结果 |
|---|---|
| 新实例 `9.9.9.2` 的 `server.properties` | 保持新包自己的值：`server-name=NEW TEST SERVER NAME`、`difficulty=easy`、`max-players=20`、`view-distance=8`，新键 `x-new-package-key=only-in-new` 存在；未被旧实例合并 |
| `worlds/` | 不存在（旧实例 2 GB 世界没有复制） |
| addons | `.bf_addons.json` 不存在；旧自定义包 `behavior_packs/血量显示_v1.1.0 BP` 不存在；新包 `NEW VANILLA` 与 `NewBuiltinPack` 保留 |
| 玩家管理 | `allowlist.json` / `permissions.json` / `players.json` 均为新包默认值；`.bf_players-*.json` 数量 0 |
| 收尾 | 切回 `1.26.62.1`、删除 `9.9.9.2` |

最终构建（13:17）目检：「新增实例 → 实例下载 → 1.26.70.3 → 确定」直接弹出「实例名称」，
没有升级选项（截图 `11-new-instance-download-prompts-name.png`）；实例卡片「SC → 升级此实例」仍打开版本列表。

### B. 实例菜单「升级此实例」真机迁移

服务端实例卡片 SC → 实例操作 → 升级此实例 → 选择官方 `1.26.70.3`（压缩包 4197 个条目）→ 下载 / 解压 / 迁移成功：

| 项 | 结果 |
|---|---|
| `server.properties` | 旧文件 49 个键全部与合并结果一致（无缺失/无改值）；新版本独有的 2 个键 `server-performance-warning-cooldown-minutes`、`server-performance-warning-threshold-ms` 保留 |
| `worlds/` | 旧/新均为 2,159,469,989 字节、1134 个文件；`level.dat`、`world_behavior_packs.json`、`world_resource_packs.json` 逐字节相同 |
| addons | `.bf_addons.json` 相同；血量显示 BP/RP、菜单 BP/RP 的 `manifest.json` 全部相同 |
| 玩家管理 | `allowlist.json`、`permissions.json`、`players.json`、`.bf_players-cs.json`、`.bf_players-default.json`、`.bf_players-Bedrock_level.json` 全部逐字节相同 |
| 收尾 | 切回 `1.26.62.1`、删除测试实例 `1.26.70.3`；`readlink` 指回原实例；服务端保持停止；`logcat -b crash` 13:05 后无 bedrockforge 记录 |

设备现场备份（测试前）：`.tooling/backups/device-20261215-130009-pre-upgrade-test/device-config-backup.tar.gz`。

## 升级后的实例名（2026-12-15 追加）

- 旧实例显示名是用户自定义的 → 新实例名 = `旧名(新BDS版本)`，例如 `SC` → `SC(1.26.70.3)`、`666` → `666(1.26.70.3)`；
- 旧名为系统自动生成（空、等于实例目录 id、等于版本号，或「版本号-时间戳」形式）→ 不继承，
  新实例继续使用默认名；
- 旧名末尾已有上一次升级追加的 `(x.y.z)` 时先去掉再拼新版本，避免多次升级叠加后缀；
- 实现：`InstanceNames`（纯规则）+ `InstanceStore.inheritedUpgradeName()` / `setInheritedName()`；
  继承名允许括号与点，不走用户重命名的字母数字校验；
- 单测：`.tooling/tests/InstanceNamesTest.java` → `OK: instance name tests passed`。

## 数据隔离（2026-12-15 追加）

- 迁移只写 `tmp/server-stage`，**全部同步完成**后才 `mv` 成新实例并切换 `SERVER_DIR`；
- 全部复制用 `cp -aL`：即使旧数据里有符号链接，也会把链接指向的实际文件复制成新实例自己的文件，
  不会让新实例回指旧实例；
- 真机升级后验证（`SC` → `SC(1.26.70.3)`）：
  - 新实例 `instance.json` 名称 `SC(1.26.70.3)`，旧实例仍为 `SC`；
  - 在新实例里追加 `server.properties` 键、写入 `worlds/cs/ISOLATION_NEW_ONLY.txt`、替换 `allowlist.json`、
    修改自定义 addon manifest 后，旧实例 7 个文件（config / 白名单 / level.dat / world_*_packs /
    `.bf_addons.json` / 玩家记录 / `instance.json`）的 sha256 全部与修改前一致；
  - `server.properties` 新旧 inode 不同（443137 vs 501070），新数据目录内 symlink=0、hardlink=0；
  - 清理：切回 `1.26.62.1`、删除 `1.26.70.3`，服务端停止，crash 日志无记录。
