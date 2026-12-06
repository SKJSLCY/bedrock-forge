package com.skjslcy.bedrockforge;

import java.util.ArrayList;
import java.util.List;

/** App 侧部署/下载/修复等操作日志。 */
public final class AppLog {
    private static final List<String> LINES = new ArrayList<>();

    private AppLog() {
    }

    /** 落盘路径：出问题时可以用 adb 直接拉，不依赖用户截图。 */
    private static final String FILE = "/data/local/tmp/mcbds/app.log";
    private static final long MAX_BYTES = 2L * 1024 * 1024;

    public static synchronized void add(String line) {
        if (line == null || line.trim().isEmpty()) return;
        String stamped = new java.text.SimpleDateFormat("MM-dd HH:mm:ss",
                java.util.Locale.US).format(new java.util.Date()) + "  " + line;
        LINES.add(stamped);
        while (LINES.size() > 3000) LINES.remove(0);
        persist(stamped);
    }

    /** 尽力而为地追加到 /data/local/tmp/mcbds/app.log（IO 线程，失败不影响主流程）。 */
    private static void persist(final String line) {
        try {
            new Thread(() -> {
                try {
                    String size = ShizukuShell.sh("stat -c %s " + ShizukuShell.q(FILE)
                            + " 2>/dev/null || echo 0").trim();
                    long len = 0;
                    try {
                        len = Long.parseLong(size);
                    } catch (Throwable ignored) {
                    }
                    String cmd = len > MAX_BYTES
                            ? "tail -n 1500 " + ShizukuShell.q(FILE) + " > "
                              + ShizukuShell.q(FILE + ".tmp") + " && mv "
                              + ShizukuShell.q(FILE + ".tmp") + " " + ShizukuShell.q(FILE)
                              + "; printf '%s\\n' " + ShizukuShell.q(line) + " >> " + ShizukuShell.q(FILE)
                            : "printf '%s\\n' " + ShizukuShell.q(line) + " >> " + ShizukuShell.q(FILE);
                    ShizukuShell.sh(cmd);
                } catch (Throwable ignored) {
                }
            }, "app-log-persist").start();
        } catch (Throwable ignored) {
        }
    }

    public static synchronized String text() {
        StringBuilder sb = new StringBuilder();
        for (String s : LINES) sb.append(s).append('\n');
        return sb.toString();
    }
}
