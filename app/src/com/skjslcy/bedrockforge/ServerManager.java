package com.skjslcy.bedrockforge;

import android.content.Context;
import android.content.pm.PackageManager;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import rikka.shizuku.Shizuku;

/**
 * Singleton that owns the BDS child process.
 */
public final class ServerManager {

    private static final ServerManager INSTANCE = new ServerManager();
    private static final int MAX_LOGS = 2000;

    public static ServerManager get() {
        return INSTANCE;
    }

    private final List<String> logs = Collections.synchronizedList(new ArrayList<String>());
    private Process process;
    private BufferedWriter stdin;
    private volatile boolean running;
    private volatile boolean stopping;
    private volatile long startTime;
    /** 应用重启后接管到的 bedrock_server 进程（命令走 FIFO，恢复可执行指令的状态）。 */
    private volatile int externalPid = 0;
    /** 是否接管了别人启动的进程（界面提示用）。 */
    private volatile boolean adopted;
    /** 控制台 FIFO 是否可用（建立或接管成功时为 true）。 */
    private volatile boolean lastFifoOk;
    private volatile Thread tailThread;
    private volatile Thread monitorThread;
    private volatile String lastError = "";
    /** 在线人数（来自 BDS stdout：There are X/Y / Player connected / Player disconnected）。 */
    private volatile int players = -1;
    private volatile int maxPlayers = -1;
    private volatile long playersAt = 0;

    /** 玩家加入/离开回调（供白名单等模块使用，回调在 stdout 线程上执行）。 */
    interface PlayerWatch {
        void onJoin(String name);
        /** 玩家真正进入世界（BDS 输出 "Player Spawned"）——此时 kick 才有效。 */
        void onSpawn(String name);
        void onLeave(String name);
    }

    private volatile PlayerWatch playerWatch;
    private final java.util.Set<String> onlineNames =
            java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<String, Boolean>());

    public void setPlayerWatch(PlayerWatch w) {
        playerWatch = w;
    }

    public java.util.Set<String> getOnlineNames() {
        return onlineNames;
    }

    /** 通过控制台踢人；名字含空格会被加引号。 */
    public boolean kick(String name, String reason) {
        if (name == null) return false;
        String n = name.trim();
        if (n.isEmpty()) return false;
        // 防御：绝不把命令回显（"> list" 等）当作玩家名发给服务端
        if (n.startsWith(">") || n.startsWith("[") || n.contains("\"")) return false;
        String cmd = "kick \"" + n.replace("\"", "") + "\" " + (reason == null ? "" : reason);
        return send(cmd);
    }

    public int getPlayers() {
        return players;
    }

    public int getMaxPlayers() {
        return maxPlayers;
    }

    public long getPlayersAt() {
        return playersAt;
    }

    /**
     * 兜底播种在线人数（日志探针 / 控制台历史用）。
     *
     * <p>只在「当前人数未知」时采用：日志里的 "There are X/Y" 是旧快照，
     * 玩家进服/离服的实时事件才是准的，旧快照不能回头覆盖它——
     * 否则玩家一退服，探针就会把人数刷回上一次 list 的旧值。
     */
    public void seedCount(int n, int max) {
        if (n < 0) return;
        synchronized (this) {
            if (players >= 0) return;
            players = n;
            if (max > 0) maxPlayers = max;
            playersAt = System.currentTimeMillis();
        }
    }

    /** 重置为未知（服务端启动/停止时调用），让下一次播种生效。 */
    public void resetCount() {
        synchronized (this) {
            players = -1;
            maxPlayers = -1;
            playersAt = 0;
            onlineNames.clear();
        }
    }
    private int port = 19134;
    private String serverName = "Phone12662";

    private ServerManager() {
    }

    public synchronized boolean start(Context context) {
        if (running) return true;
        lastError = "";
        stopping = false;

        if (Shizuku.pingBinder()) {
            if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                lastError = I18n.t("需要授予 Shizuku 权限");
                addLog(I18n.t("[Shizuku] 未授权，请允许 Shizuku 权限后重试"));
                return false;
            }
            try {
                return startViaShizuku();
            } catch (Throwable t) {
                lastError = I18n.t("Shizuku 启动失败：") + t.getMessage();
                addLog("[Shizuku] " + lastError);
                return false;
            }
        }

        lastError = I18n.t("需要 Shizuku 才能启动服务端");
        addLog(I18n.t("[错误] ") + lastError);
        return false;
    }

    private synchronized boolean startViaShizuku() throws Exception {
        final String base = "/data/local/tmp/mcbds";
        final String server = base + "/server";

        final String boxRoot = DeployManager.BOX64_ROOTFS;
        final String boxBin = DeployManager.BOX64_BIN;
        String boxState = ShizukuShell.sh("test -r " + boxBin
                + " && test -d " + boxRoot + "/etc && echo 1 || echo 0").trim();
        if ("1".equals(boxState)) {
            String hostServer = ShizukuShell.sh("readlink -f " + server + " 2>/dev/null || true").trim();
            if (hostServer.isEmpty()) hostServer = server;
            ShizukuShell.sh("mkdir -p " + DeployManager.BOX64_BASE + "/tmp " + hostServer);
            // 先把软限制提升到硬限制，避免 BDS 启动时 setrlimit 报
            // "Failed to up file descriptor limit: Operation not permitted"。
            String hardLimit = "32768";
            try {
                String h = ShizukuShell.sh("ulimit -Hn 2>/dev/null || echo 32768").trim();
                if (h.matches("\\d+")) hardLimit = h;
            } catch (Throwable ignored) {
            }
            String launch = "ulimit -n " + hardLimit + " 2>/dev/null; exec "
                    + shq(DeployManager.BOX64_PROOT)
                    + " --link2symlink -r " + shq(boxRoot)
                    + " -0 -b /dev -b /proc -b /sys"
                    + " -b " + shq(hostServer + ":/root/bds")
                    + " -w /root/bds"
                    + " /usr/local/bin/box64 /root/bds/bedrock_server";
            String[] cmd = new String[]{"sh", "-c", launch};
            String[] env = new String[]{
                    "PROOT_TMP_DIR=" + DeployManager.BOX64_BASE + "/tmp",
                    "PROOT_LOADER=" + base + "/proot/libexec/loader",
                    "PROOT_LOADER_32=" + base + "/proot/libexec/loader32",
                    "LD_LIBRARY_PATH=" + base + "/proot/lib",
                    "HOME=/root",
                    "TMPDIR=/root",
                    "TERM=xterm",
                    "PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin"
            };
            addLog(I18n.t("[启动] Box64 + Ubuntu ARM64: ") + hostServer);
            if (isRunning()) {
                lastError = I18n.t("检测到已在运行的服务端进程，请先停止");
                addLog(I18n.t("[启动] ") + lastError);
                return false;
            }
            // 状态没跟上（或应用刚被杀过）时也要兜底：先看系统里到底有没有进程
            int existing = findServerPid();
            if (existing > 0) {
                adopt(existing);
                addLog(I18n.t("[启动] 已有服务端在运行，已接管，不会重复启动"));
                return true;
            }
            if (aliveState() == 1) {
                lastError = I18n.t("服务端正在启动中，请稍候");
                addLog(I18n.t("[启动] ") + lastError);
                return true;
            }
            // 清掉上一轮残留的通道进程（服务端已不在时它会让「是否在启动」判断失真）
            ShizukuShell.sh("pkill -f 'tail -n 0 -f [.]console' 2>/dev/null; true");
            // 控制台通道：一个纯文本文件 + tail -f 喂给服务端 stdin。
            // 应用被杀死后 tail -f 和服务端都还在，下次启动应用直接往文件里追加指令即可。
            StringBuilder script = new StringBuilder();
            script.append("cd ").append(shq(DeployManager.SERVER_DIR)).append("; ");
            script.append(": > .console.in; ");
            for (String e : env) script.append("export ").append(e).append("; ");
            script.append("nohup sh -c ")
                    .append(shq("tail -n 0 -f .console.in | ( " + launch + " )"))
                    .append(" >> Dedicated_Server.txt 2>&1 & true");
            ShizukuShell.sh(script.toString());
            lastFifoOk = true;
            addLog(I18n.t("[启动] 已分离启动，控制台通道 .console.in"));
            process = null;
            stdin = null;
            running = true;
            adopted = false;
            resetCount();
            startTime = System.currentTimeMillis();
            startTail();
            startMonitor();
            return true;
        }

        lastError = I18n.t("未部署 Box64 运行环境");
        addLog(I18n.t("[错误] ") + lastError);
        return false;
    }

    /** 统一走 ShizukuShell.q（原来是本类的私有副本）。 */
    private static String shq(String s) {
        return ShizukuShell.q(s);
    }

    /** 控制台通道：分离启动后靠这个文件下发指令（tail -f 把它喂给服务端 stdin）。 */
    static String fifoPath() {
        return DeployManager.SERVER_DIR + "/.console.in";
    }

    private static String logPath() {
        return DeployManager.SERVER_DIR + "/Dedicated_Server.txt";
    }

    /** 找到正在运行的 bedrock_server 的 PID（0 = 没在跑）。 */
    private static int findServerPid() {
        try {
            String out = ShizukuShell.sh("pidof bedrock_server 2>/dev/null").trim();
            if (out.isEmpty()) {
                out = ShizukuShell.sh("ps -A -o PID,NAME | awk '$2==\"bedrock_server\"{print $1; exit}'").trim();
            }
            if (out.isEmpty()) return 0;
            int pid = Integer.parseInt(out.split("\\s+")[0]);
            String alive = ShizukuShell.sh("kill -0 " + pid + " 2>/dev/null && echo yes").trim();
            return "yes".equals(alive) ? pid : 0;
        } catch (Throwable t) {
            return 0;
        }
    }

    /**
     * 服务端存活状态：0 = 没有进程，1 = 正在启动（proot/box64 包装进程还在，原生进程尚未出现），
     * 2 = 已就绪（pidof bedrock_server 有值）。
     *
     * <p>box64 下从「包装进程拉起」到「bedrock_server 真正 exec」要几十秒，
     * 这段时间 pidof 必然是空的 —— 不能据此判定已关闭。
     */
    private static int aliveState() {
        if (findServerPid() > 0) return 2;
        try {
            // 启动阶段：proot 拉起 box64，再由 box64 载入 bedrock_server。
            // 这里只看 box64 进程名本身——不能匹配命令行里带 box64 的包装进程（tail 会残留）。
            String n = ShizukuShell.sh(
                    "ps -A -o NAME 2>/dev/null | grep -cx 'box64' || true").trim();
            int c = 0;
            try {
                c = Integer.parseInt(n);
            } catch (Throwable ignored) {
            }
            return c > 0 ? 1 : 0;
        } catch (Throwable t) {
            return 0;
        }
    }

    private static long remoteSize(String path) {
        try {
            String out = ShizukuShell.sh("stat -c %s " + shq(path) + " 2>/dev/null || echo 0").trim();
            return Long.parseLong(out);
        } catch (Throwable t) {
            return 0;
        }
    }

    /** 把日志文件的新内容送进控制台（stdout 已经落到文件，不再有管道）。 */
    private void startTail() {
        if (tailThread != null && tailThread.isAlive()) return;
        tailThread = new Thread(new Runnable() {
            @Override public void run() {
                long off;
                // 先把最近的日志铺上：接管时控制台不是空的，刚启动时也能看到启动横幅
                try {
                    String recent = ShizukuShell.sh("tail -n 400 " + shq(logPath()) + " 2>/dev/null");
                    for (String l : recent.split("\n")) if (!l.isEmpty()) addLog(l);
                } catch (Throwable ignored) {
                }
                off = remoteSize(logPath());
                while (true) {
                    try {
                        Thread.sleep(700);
                    } catch (InterruptedException e) {
                        return;
                    }
                    long size = remoteSize(logPath());
                    if (size < off) off = 0;      // 日志被重写
                    if (size <= off) {
                        if (!running && findServerPid() == 0) return;
                        continue;
                    }
                    try {
                        String chunk = ShizukuShell.sh("tail -c +" + (off + 1) + " " + shq(logPath()));
                        if (chunk != null && !chunk.isEmpty()) {
                            for (String l : chunk.split("\n")) if (!l.isEmpty()) addLog(l);
                        }
                    } catch (Throwable ignored) {
                    }
                    off = size;
                    if (!running && findServerPid() == 0) return;
                }
            }
        }, "bds-tail");
        tailThread.setDaemon(true);
        tailThread.start();
    }

    /** 进程监控：pid 没了就收尾（分离启动没有 waitFor 可用）。 */
    private void startMonitor() {
        if (monitorThread != null && monitorThread.isAlive()) return;
        monitorThread = new Thread(new Runnable() {
            @Override public void run() {
                long deadline = System.currentTimeMillis() + 180000;   // 冷启动宽限 3 分钟
                boolean sawReady = false;
                int emptyHits = 0;
                while (running) {
                    try {
                        Thread.sleep(2000);
                    } catch (InterruptedException e) {
                        return;
                    }
                    if (!running) return;
                    int st = aliveState();
                    if (st == 2) {
                        sawReady = true;
                        emptyHits = 0;
                        continue;
                    }
                    long now = System.currentTimeMillis();
                    if (st == 1) {
                        // 包装进程还在：启动窗口内视为「正在启动」，超时则判定启动失败
                        if (now - startTime < 180000) {
                            emptyHits = 0;
                            continue;
                        }
                        running = false;
                        stopping = false;
                        adopted = false;
                        externalPid = 0;
                        PlayerTracker.markServerStopped();
                        addLog(I18n.t("[进程结束] 服务端启动超时，未检测到 bedrock_server"));
                        return;
                    }
                    // 完全没有进程
                    if (!sawReady && now < deadline) continue;
                    if (++emptyHits < 2) continue;
                    running = false;
                    stopping = false;
                    adopted = false;
                    externalPid = 0;
                    PlayerTracker.markServerStopped();
                    addLog(I18n.t("[进程结束] 服务端已退出"));
                    return;
                }
            }
        }, "bds-monitor");
        monitorThread.setDaemon(true);
        monitorThread.start();
    }

    /** 接管正在运行的服务端：置运行态、恢复控制台命令、铺上最近的日志。 */
    private void adopt(int pid) {
        adopted = true;
        externalPid = pid;
        running = true;
        stopping = false;
        lastFifoOk = fifoReady();
        startTime = System.currentTimeMillis();
        addLog(I18n.t("[接管] 已连接正在运行的服务端（PID ") + pid + "）"
                + (lastFifoOk ? I18n.t("，控制台可用") : I18n.t("，但控制台通道缺失，指令不可用")));
        startTail();
        startMonitor();
    }

    /** 控制台通道是否就绪：文件在、且还有 tail -f 在喂服务端。 */
    private boolean fifoReady() {
        try {
            String ok = ShizukuShell.sh("test -f " + shq(fifoPath()) + " && echo 1 || echo 0").trim();
            if (!"1".equals(ok)) return false;
            String tails = ShizukuShell.sh("ps -A -o ARGS 2>/dev/null | grep -c '[.]console.in' || true").trim();
            int n = 0;
            try { n = Integer.parseInt(tails); } catch (Throwable ignored) { }
            return n > 0;
        } catch (Throwable t) {
            return false;
        }
    }

    public synchronized void stop() {
        if (!isRunning() || stopping) return;
        stopping = true;
        addLog(I18n.t("[停止] 正在发送 stop ..."));
        boolean sent = sendRaw("stop");
        if (!sent) addLog(I18n.t("[停止] 控制台通道不可用，改用信号结束"));
        Thread killer = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Thread.sleep(sent ? 12000 : 500);
                    if (running && aliveState() != 0) {
                        addLog(I18n.t("[停止] 未退出，发送 TERM"));
                        ShizukuShell.sh("kill -TERM $(pidof bedrock_server) 2>/dev/null");
                        Thread.sleep(3000);
                        if (findServerPid() != 0) {
                            addLog(I18n.t("[停止] 仍在运行，强杀"));
                            ShizukuShell.sh("kill -9 $(pidof bedrock_server) 2>/dev/null");
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
        }, "bds-killer");
        killer.setDaemon(true);
        killer.start();
    }

    public synchronized boolean send(String command) {
        if (!isRunning()) return false;
        if (sendRaw(command)) {
            addLog("> " + command);
            return true;
        }
        addLog(I18n.t("[控制台] 发送失败：控制台通道不可用"));
        return false;
    }

    /** 真正下发指令的动作（不发控制台回显，供 send 与 stop 复用）。 */
    private boolean sendRaw(String command) {
        if (command == null) return false;
        String line = command.endsWith("\n") ? command : command + "\n";
        try {
            String cmd = "printf '%s' " + shq(line) + " >> " + shq(fifoPath());
            ShizukuShell.sh(cmd);
            lastFifoOk = true;
            return true;
        } catch (Throwable t) {
            lastFifoOk = false;
            return false;
        }
    }

    private void addLog(String line) {
        parsePlayers(line);
        if (line == null) return;
        PlayerTracker.handleLine(line);
        logs.add(line);
        synchronized (logs) {
            while (logs.size() > MAX_LOGS) {
                logs.remove(0);
            }
        }
    }

    /** 供部署/运维流程写入控制台日志。 */
    public void log(String line) {
        addLog(line);
    }

    public String[] getLogs() {
        synchronized (logs) {
            return logs.toArray(new String[0]);
        }
    }

    public int getLogCount() {
        return logs.size();
    }

    /** 从 BDS 输出解析在线人数：There are X/Y / Player connected / Player disconnected。 */
    private void parsePlayers(String line) {
        if (line == null) return;
        try {
            if (line.contains("players online")) {
                java.util.regex.Matcher mt = java.util.regex.Pattern
                        .compile("There are (\\d+)/(\\d+) players online").matcher(line);
                if (mt.find()) {
                    players = Integer.parseInt(mt.group(1));
                    maxPlayers = Integer.parseInt(mt.group(2));
                    playersAt = System.currentTimeMillis();
                    return;
                }
            }
            int ci = line.indexOf("Player connected: ");
            if (ci >= 0) {
                String rest = line.substring(ci + "Player connected: ".length());
                int comma = rest.indexOf(',');
                String nm = (comma > 0 ? rest.substring(0, comma) : rest).trim();
                if (!nm.isEmpty()) {
                    boolean added = onlineNames.add(nm);
                    // 同断开：以权威人数 + 1 为准，重复的 connected 行不重复计数
                    if (players >= 0) {
                        if (added) players = players + 1;
                    } else {
                        players = onlineNames.size();
                    }
                    playersAt = System.currentTimeMillis();
                    PlayerWatch w = playerWatch;
                    if (w != null) {
                        try { w.onJoin(nm); } catch (Throwable ignored) { }
                    }
                }
                return;
            }
            int si = line.indexOf("Player Spawned: ");
            if (si >= 0) {
                String rest = line.substring(si + "Player Spawned: ".length());
                int xi = rest.indexOf(" xuid:");
                String nm = (xi > 0 ? rest.substring(0, xi) : rest).trim();
                if (!nm.isEmpty()) {
                    PlayerWatch w = playerWatch;
                    if (w != null) {
                        try { w.onSpawn(nm); } catch (Throwable ignored) { }
                    }
                }
                return;
            }
            int di = line.indexOf("Player disconnected: ");
            if (di >= 0) {
                String rest = line.substring(di + "Player disconnected: ".length());
                int comma = rest.indexOf(',');
                String nm = (comma > 0 ? rest.substring(0, comma) : rest).trim();
                if (!nm.isEmpty()) {
                    boolean known = onlineNames.remove(nm);
                    // 以「上一次权威人数 - 1」为准：list 输出给出的人数不受本进程见过谁影响，
                    // 用 onlineNames.size() 会在「应用中途重启」时把人数算成 0。
                    if (players > 0) {
                        players = players - 1;
                    } else if (known) {
                        players = onlineNames.size();
                    } else {
                        players = 0;
                    }
                    playersAt = System.currentTimeMillis();
                    PlayerWatch w = playerWatch;
                    if (w != null) {
                        try { w.onLeave(nm); } catch (Throwable ignored) { }
                    }
                }
                return;
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * 优雅停止并等待服务端退出（BDS 收到 stop 会保存世界后退出）。
     * @param timeoutSec 最长等待秒数，超时后强杀
     */
    public void stopAndWait(int timeoutSec) {
        if (!running && externalPid > 0) {
            stopExternal();
            return;
        }
        if (!running) return;
        stopping = true;
        try {
            if (stdin != null) {
                stdin.write("stop\n");
                stdin.flush();
            }
        } catch (Throwable ignored) {
        }
        long deadline = System.currentTimeMillis() + timeoutSec * 1000L;
        while (System.currentTimeMillis() < deadline && aliveState() != 0) {
            try {
                Thread.sleep(400);
            } catch (InterruptedException e) {
                break;
            }
        }
        if (aliveState() != 0) {
            try {
                ShizukuShell.sh("kill -TERM $(pidof bedrock_server) 2>/dev/null");
                Thread.sleep(2000);
                if (findServerPid() != 0) {
                    ShizukuShell.sh("kill -9 $(pidof bedrock_server) 2>/dev/null");
                }
            } catch (Throwable ignored) {
            }
        }
        running = false;
        stopping = false;
        adopted = false;
        externalPid = 0;
    }

    /**
     * 服务端与应用解耦：应用被强杀 / 崩溃后 BDS 继续运行，下次启动应用时由 detectExternal() 接管，
     * 控制台指令通过 FIFO 恢复。正常退出仍由 onDestroy / onTaskRemoved 的 stopAndWait 优雅停服。
     */

    public boolean isRunning() {
        return running || externalPid > 0;
    }

    /** 是否为外部遗留进程（应用重启后检测到，但没有 stdin 管道）。 */
    /** 是否在跑（含接管来的进程）。 */
    public boolean isExternal() {
        return !running && externalPid > 0;
    }

    /** 是否为接管来的进程（自己启动的为 false）。 */
    public boolean isAdopted() {
        return adopted;
    }

    public int getExternalPid() {
        return externalPid;
    }

    /** 检测残留的 bedrock_server 进程（proot 包装下 pgrep 可命中子进程）。 */
    public synchronized void detectExternal() {
        if (running) {
            externalPid = 0;
            return;
        }
        int pid = findServerPid();
        externalPid = pid;
        if (pid > 0) {
            // 有残留进程 → 直接接管，恢复「可下发指令」的状态
            adopt(pid);
        }
    }

    /** 停止外部遗留进程（TERM → 2 秒后 KILL）。 */
    public synchronized boolean stopExternal() {
        if (externalPid <= 0) return false;
        try {
            String pid = String.valueOf(externalPid);
            ShizukuShell.sh("kill -TERM " + pid + " 2>/dev/null; sleep 2; kill -9 " + pid
                    + " 2>/dev/null");
            String alive = ShizukuShell.sh("kill -0 " + pid + " 2>/dev/null && echo yes").trim();
            addLog(I18n.t("[停止] 已结束外部进程 ") + pid + ("yes".equals(alive) ? " (仍在运行)" : ""));
        } catch (Throwable ignored) {
        }
        externalPid = 0;
        return true;
    }

    public boolean isStopping() {
        return stopping;
    }

    public long getStartTime() {
        return startTime;
    }

    public String getLastError() {
        return lastError;
    }

    public int getPort() {
        return port;
    }

    public void setPort(int port) {
        this.port = port;
    }

    public String getServerName() {
        return serverName;
    }

    public void setServerName(String serverName) {
        this.serverName = serverName;
    }
}
