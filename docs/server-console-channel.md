# 服务端控制台通道与「重开接管」

## 1. 一句话

服务端不再挂在应用进程的管道上：它被**分离启动**，控制台指令走一个纯文本文件
（`.console.in`），由 `tail -f` 喂进服务端 stdin。应用被杀死后服务端继续运行，
重新打开应用会自动**接管**正在运行的进程，控制台指令立刻可用。

## 2. 通道长什么样

```
应用（或 adb/脚本）  printf … >> .console.in
                                  │
                        tail -n 0 -f .console.in
                                  │  (stdin)
                          proot → box64 → bedrock_server
                                  │  (stdout/stderr)
                    >> Dedicated_Server.txt  ← 应用每 700 ms 读增量，喂给控制台
```

- **启动**：`cd <服务端目录> && : > .console.in && export … && nohup sh -c 'tail -n 0 -f .console.in | ( ulimit …; exec proot … )' >> Dedicated_Server.txt 2>&1 &`
- **下发指令**：`printf '%s' '<命令>\n' >> .console.in`（追加，不阻塞、不需要看护进程）
- **读输出**：`tail -c +(offset+1) Dedicated_Server.txt`，只读增量；接管时先铺最近 400 行
- **存活判断**：`pidof bedrock_server`，每 2 秒一次

## 3. 为什么不用 FIFO

第一版用 `mkfifo .console.in` + 一个 `exec 3<>.console.in` 的看护进程（防止服务端读到 EOF）。
问题：看护进程是启动脚本的子进程，脚本退出后它被系统清掉，服务端随即读到 EOF 并停止读 stdin ——
指令写进 FIFO 却再也没人处理（实测：写 `stop` 服务端无反应，`ls -l /proc/<pid>/fd/0` 仍指向 FIFO）。
改成「普通文件 + `tail -f`」后，`tail` 与服务端是同一条 `nohup` 管道里的两个进程，
一起活着、一起死，不存在看护进程先死的问题。

## 4. 接管（重开应用时发生什么）

`MainActivity` 每 5 秒调 `ServerManager.detectExternal()`：

1. `pidof bedrock_server` 找到残留进程；
2. `adopt(pid)`：置运行态、记 PID、检查通道（文件在且还有 `tail -f` 在跑）、
   铺最近 400 行日志、启动巡检线程；
3. 此后 `send()` 走同一条文件通道 —— **指令恢复可用**，与本次是自己启动的还是接管来的无关。

界面上：状态灯显示「运行中」，控制台里能看到 `[接管] 已连接正在运行的服务端（PID …），控制台可用`。

## 5. 行为变化（重要）

| 场景 | 0.2.1 之前 | 现在 |
|---|---|---|
| 应用被强杀 / 崩溃 / 被系统回收 | 看门狗向 BDS 发 SIGINT，服务端保存后退出 | **服务端继续运行**，下次打开应用自动接管 |
| 正常退出（返回键退出、划掉任务、前台服务销毁） | 优雅 `stop` | 不变：仍然优雅 `stop` 并等待保存（`stopAndWait(120)`） |
| 应用重启后 | 状态显示「运行中」但控制台不可用 | 状态「运行中」且控制台可用 |

看门狗（`startWatcher`）已移除：它的作用正是「应用一死就停服」，与「应用死了要能接管」互斥。
如果希望**正常关闭也不停服**，把 `MainActivity` 里三处 `stopAndWait(120)` 去掉即可（需另行确认）。

## 6. 真机验证（Redmi apollo / Android 17）

| 步骤 | 结果 |
|---|---|
| 应用内启动 | `pidof bedrock_server` 有值；`ps` 里能看到 `tail -n 0 -f .console.in` 与 proot 管道 |
| 控制台发 `list` | 日志出现新的 `There are 0/10 players online` |
| `adb shell am force-stop <包名>`（最强杀法） | 4 秒后 `pidof` 仍返回同一 PID，通道进程仍有 3 个 |
| 重新打开应用 | 首页状态「运行中」；控制台出现 `[接管] … 控制台可用` |
| 接管后从应用控制台发 `list` | 服务端在 2 秒内给出新的 `There are 0/10 players online` |
| 应用内点「停止」 | 日志 `Stopping server...` / `Quit correctly`，PID 消失（优雅退出，存档正常保存） |

## 7. 已知限制

- 通道依赖 `tail -f` 与服务端一起存活；如果两者之一被单独杀掉，控制台会失效，但服务端仍在跑
  （此时界面上的 `[接管]` 提示会显示「控制台通道缺失，指令不可用」）。
- 日志文件会被 `tail -c` 增量读取，超长日志（数百 MB）时每次只读增量，不影响性能；
  接管时只铺最近 400 行，更早的历史不加载。
- 服务端与应用的存活已经解耦，应用侧的「看门狗」不再负责存档保护；存档安全由 BDS 自身的定时保存 +
  正常退出时的优雅 stop 保证。

## 8. 启动期误判与重复启动（已修）

第一版巡检只看 `pidof bedrock_server`，而 box64 下从拉起 proot 到 `bedrock_server` 真正出现要几十秒，
这期间 pidof 恒为空 —— 巡检 2 秒后就判定「已退出」，界面显示已关闭；此时再点启动，`isRunning()` 为假，
于是又起了一份进程。

现在的判定（`aliveState()`）：

| 观察 | 结论 |
|---|---|
| `pidof bedrock_server` 有值 | 已就绪（状态「运行中」） |
| `ps -A -o NAME` 里有 `box64` | 正在启动（状态「启动中」），不下结论 |
| 两者都没有 | 无进程 |

- 冷启动宽限 **180 秒**：首次就绪前，即使短暂查不到进程也不判死；
- 「无进程」要连续命中 **2 次**（约 4 秒）才收尾；
- 若 180 秒后仍只有 box64、没有 bedrock_server，判定「启动超时」，写入控制台并置为已停止；
- `start()` 另外兜底：先按 PID / box64 查一遍系统，已有进程就 `adopt()`，正在启动就提示「请稍候」，
  不再允许起第二份。

踩到的两个坑：

1. 用 `pkill -f 'tail -n 0 -f .console.in'` 清理残留通道时，**pkill 自己也匹配这个模式**，
   把执行脚本的 shell 一起杀掉（退出码 143），启动直接失败。改成 `'tail -n 0 -f [.]console'`，
   并在脚本末尾补 `true` 保证退出码为 0。
2. 第一版用「命令行里含 box64 的进程」判断启动中，但包装进程 `sh -c "tail … | ( … )"` 的命令行同样含 box64，
   而 `tail` 会残留 → 永远「启动中」。改为只看**进程名** `box64`。

真机复测（Redmi apollo）：起服务端后每 6 秒采样 10 次 —— `+6s 启动中 / +12s 运行中`，之后 60 秒
一直「运行中」，PID 不变；运行中再点启动 PID 不变；`am force-stop` 后重开显示「运行中」，
再点启动仍是同一 PID；点停止后 PID 消失、状态「已停止」。