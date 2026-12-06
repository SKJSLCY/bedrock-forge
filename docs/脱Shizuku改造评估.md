# 脱离 Shizuku 改造评估

> 目标：让「基岩工坊」在**无 Root、无 Shizuku** 的普通 Android 设备上完成开服、
> 控制台、存档管理、玩家数据与备份等全部功能。
>
> 文档性质：技术评估 + 工作量拆分 + 分阶段落地顺序。**不含代码改动**。

---

## 一、现状：Shizuku 到底承担了什么

| 能力 | 现在的实现 | 依赖 Shizuku 的原因 |
|---|---|---|
| 执行 `bedrock_server`（经 Box64 转译） | `ServerManager` 通过 `proot` 启动，进程属 shell uid | 应用沙盒不能执行 `/data/local/tmp` 下的二进制 |
| 运行环境（Ubuntu rootfs + Box64 + proot） | `/data/local/tmp/box64/` | 应用无权在该路径写入/执行 |
| 服务端目录与存档 | `/data/local/tmp/mcbds/servers/<ver>/` | 同上，且需跨目录读写 |
| 文件搬运（`copyIn` / `copyOut`） | `ShizukuShell.copyIn/copyOut` 逐块流式 | 应用无法直接读写该路径 |
| 进程存活检测与接管 | `pidof bedrock_server`、`ps -A` | 应用看不到其他 uid 的进程 |
| 备份打包 | `tar -czf` 由 shell 执行 | 应用沙盒内没有 tar，且路径在外部 |
| 原版白名单读写 | `allowlist.json` / `server.properties` | 文件位于服务端目录 |

涉及的核心类：`ShizukuShell`、`ShizukuProcess`、`ShizukuGate`、`ServerManager`、
`DeployManager`、`Box64Installer`、`OfflinePlayerData`、`PlayerTracker`、`PlayerMapping`。

---

## 二、目标架构（无 Shizuku）

```
APK
├─ lib/arm64-v8a/
│   ├─ libbds.so              ← bedrock_server 改名（允许 exec）
│   ├─ libbox64.so            ← Box64
│   ├─ libproot.so            ← proot
│   └─ libproot_loader.so     ← 可选
├─ files/rootfs/              ← Ubuntu rootfs（首次启动解压）
├─ files/servers/<ver>/       ← 服务端实例（含 worlds、worlds_backup）
├─ files/backups/             ← 备份
└─ cache/                     ← 增量缓存（世界 db 拷贝、导入临时文件）
```

启动链路（全部在应用进程内完成）：

```
Application / 前台服务
  → 从 nativeLibraryDir 取 libproot.so
  → exec: proot -0 -r files/rootfs -b /proc -b /dev -w /root
          libbox64.so ./bedrock_server
  → 接管 stdin/stdout（Process.getInputStream 直接读日志）
  → 文件操作全部用 java.io / NIO 在 files/ 下完成
```

关键变化：

1. **不再需要外部授权工具**，安装即用
2. **不再有跨 uid 进程**，进程存活由 `Process.isAlive()` 判断，无需 `pidof`
3. **所有路径收敛到应用私有目录**，权限问题从"系统授权"降级为"普通文件 IO"
4. **备份/解压改为 Java 实现**（zip + 自写 tar.gz 或引入轻量库）

---

## 三、关键技术点与可行性

| 技术点 | 结论 | 说明 |
|---|---|---|
| 从 `nativeLibraryDir` 执行二进制 | ✅ 可行 | 该目录允许 exec，是 Termux 系应用的标准做法；需改名 `lib*.so` 并在运行时 `chmod 700` |
| Box64 在应用沙盒内运行 | ⚠️ 待验证 | Box64 需要 mmap/mprotect 生成 JIT 代码页，应用沙盒通常允许（Termux 可用）；需实测 HyperOS 的 W^X 策略 |
| proot 免 root 运行 | ⚠️ 待验证 | proot 靠 `ptrace(PTRACE_TRACEME)` 跟踪自身子进程，同 uid 一般允许；但部分 ROM 限制 `ptrace`，需逐机型实测 |
| BDS 监听 UDP 19132 | ✅ 可行 | 普通应用可绑定任意端口；需处理 `Doze` 与后台限制 |
| 服务端目录迁入私有空间 | ✅ 可行 | 只需改造路径常量与文件 IO |
| 大存档读写性能 | ⚠️ 下降 | 私有目录路径更长、无 shell 的 `tar`/`cp` 加速，2 GB 世界搬运会变慢，需保留增量缓存 |
| 应用重启后接管已启动的服 | ❌ 需重做 | 原方案靠 `pidof` 找 shell uid 进程；新方案中进程属自身，随应用进程死亡即终止，需改为"前台服务常驻" |
| 备份/解压 | ✅ 可行 | 用 Java 实现 tar.gz 与 zip；或引入 `Apache Commons Compress`（约 600 KB） |
| 导出到用户可见目录 | ✅ 可行 | 走 SAF（`ACTION_CREATE_DOCUMENT`）或 `MediaStore`，不再需要 shell `cp` |
| 关闭 Root 需求后的装机门槛 | ✅ 显著降低 | 用户不再需要安装 Shizuku 并授权 |

---

## 四、工作量拆分（估算）

| 模块 | 任务 | 估算 |
|---|---|---|
| 打包 | 把 BDS / Box64 / proot 打进 APK 的 `lib/arm64-v8a`；按 ABI 拆分；构建脚本改造（aapt2 + 手动打包 so） | 2~3 人日 |
| 运行环境 | rootfs 首次解压、校验、版本管理；损坏自愈 | 3~4 人日 |
| 进程管理 | 用 `ProcessBuilder` 启动 proot+box64；stdin/stdout 接管；优雅停止（SIGINT + 超时 kill）；崩溃重启 | 4~5 人日 |
| 文件层 | `ShizukuShell.copyIn/copyOut/read/write/sh` 全部替换为 Java 实现；路径常量收敛；迁移逻辑 | 5~6 人日 |
| 备份 | tar.gz 打包/解包（Java）；增量与校验；大文件进度与取消 | 3~4 人日 |
| 守护系统 | 白名单/黑名单、拦截、日志已与 shell 解耦，仅路径改动 | 1 人日 |
| 玩家数据 | LevelDB 读写保持不变（本就是纯 Java），仅缓存路径改动 | 1~2 人日 |
| 前台服务与保活 | 常驻通知、息屏策略、省电白名单引导、被杀自愈 | 3 人日 |
| 双模式兼容 | 保留 Shizuku 路径作为"进阶模式"，运行时选择 | 3~4 人日 |
| 测试 | 机型矩阵、长稳测试、压力与异常 | 6~8 人日 |
| **合计** | | **约 31~40 人日（单人约 6~8 周）** |

---

## 五、分阶段落地

### Phase 0 · 可行性验证（3~5 人日，**先做这个**）

只做四个实验，全部在无 Shizuku 环境跑：

1. 把一个静态二进制改成 `libtest.so` 放入 APK，运行时 exec，确认可执行
2. proot 在目标机型（含 HyperOS / ColorOS / OneUI）上能否正常启动并 `chroot` 到私有 rootfs
3. Box64 能否在应用沙盒内完成 JIT 并跑起 `bedrock_server`
4. BDS 在私有目录启动后能否被局域网客户端连上（UDP 19132）

**判定标准**：四项全通过 → 进入 Phase 1；任一失败 → 记录机型与报错，评估是否只对部分机型支持。

### Phase 1 · 运行环境与进程（2 周）

- 二进制入包、rootfs 解压与自愈
- proot + Box64 + BDS 启动链路打通，控制台日志可用
- 优雅停止、崩溃重启、前台服务

### Phase 2 · 文件层与功能回归（2~3 周）

- 全部 shell 文件操作改为 Java
- 存档 / addons / 备份 / 玩家数据 / 守护系统逐项回归
- 大存档性能优化（增量缓存保留）

### Phase 3 · 双模式与迁移（1 周）

- 保留 Shizuku 作为可选进阶模式（老用户不受影响）
- 首次启动检测：有 Shizuku 用 Shizuku，否则用应用内模式
- 老数据迁移：`/data/local/tmp/mcbds` → 私有目录（需一次性 shell 协助，或提示用户手动导出导入）

### Phase 4 · 发版与兼容性（1 周）

- 机型矩阵测试、长稳与功耗
- 文档、FAQ、降级指引

---

## 六、风险清单

| 风险 | 影响 | 缓解 |
|---|---|---|
| 部分 ROM 禁止 `ptrace` | proot 无法启动 | Phase 0 先验证；失败机型回退到 Shizuku 模式 |
| Android 12+ 对私有目录 exec 收紧 | 二进制无法执行 | 从 `nativeLibraryDir` 执行（规定路径），不用 `files/` 直接 exec |
| 后台被杀导致服务端中断 | 玩家掉线、存档风险 | 前台服务 + 唤醒锁 + 退出前优雅停机；提示用户加省电白名单 |
| 包体膨胀（400 MB+） | 下载与安装门槛 | 拆分 ABI、首次启动按需下载 rootfs、内置精简 rootfs |
| 大存档搬运变慢 | 体验下降 | 保留增量缓存与进度条；备份改增量打包 |
| 双模式并存导致逻辑分叉 | 维护成本 | 抽象出 `Runtime` 接口，Shizuku 与本地两种实现 |
| 迁移失败丢数据 | 用户信任 | 迁移前强制整包备份，失败可回滚 |

---

## 七、兼容性测试矩阵（建议）

| 维度 | 覆盖 |
|---|---|
| Android 版本 | 8.0 / 10 / 12 / 13 / 14 / 15 |
| 厂商 ROM | 小米 HyperOS、OPPO ColorOS、vivo OriginOS、三星 OneUI、原生 AOSP |
| 架构 | arm64-v8a（唯一） |
| 存储 | 内部私有目录；外置 SD 卡导出（SAF） |
| 场景 | 首次部署、断点重启、大存档（2 GB）、长时间挂机（24 h）、息屏、来电中断 |

---

## 八、对现有功能的影响

| 功能 | 影响 |
|---|---|
| 一键开服 / 停止 | 逻辑不变，启动方式变化 |
| 控制台 / TPS / 在线玩家 | 不变（本就解析 stdout） |
| 存档 / addons / 备份 | 底层实现重写，交互不变 |
| 玩家数据查看与编辑 | 不变（LevelDB 纯 Java 实现） |
| 守护系统 | 不变 |
| 外部实例接管 | **移除**（新架构下无跨 uid 进程可接管） |
| Shizuku 授权页 | 保留为可选进阶模式 |

---

## 九、结论与建议

1. **技术上可行**，但没有"小改动"的路径——它是一次运行时的重写，不是开关
2. **必须先做 Phase 0 的四项验证**，尤其是 proot 与 Box64 在目标 ROM 上的可用性；这决定项目是"全量支持"还是"分机型支持"
3. **建议双模式并存**：默认走应用内模式（面向普通玩家、可上架），Shizuku 模式保留给进阶用户（性能更好、可接管外部进程）
4. **不建议在 0.3.x 阶段启动**：当前应先把守护系统与大存档写回问题收尾；脱离 Shizuku 适宜作为 0.4.0 或 1.0 的主线
5. **最早可启动的信号**：若计划上架应用商店（渠道通常不接受依赖第三方授权工具），则应在提审前 2 个月启动本改造

---

## 十、Phase 0 验证清单（可直接执行）

- [ ] 打包一个静态 ELF 为 `libprobe.so`，安装后从其 native 路径 exec 并输出 `hello`
- [ ] 在目标机型上启动 proot，`cat /etc/os-release` 能输出 Ubuntu 信息
- [ ] Box64 跑一个 x86_64 的 `hello`，再跑 `bedrock_server`，观察是否进入 `Server started.`
- [ ] 手机与 PC 同局域网，PC 用基岩版客户端连接 `手机IP:19132`，确认可进服
- [ ] 记录每台机型的失败点（exec / ptrace / JIT / 网络），形成兼容性表
