package com.skjslcy.bedrockforge;

import android.content.pm.PackageManager;
import android.os.IBinder;
import android.util.TypedValue;
import android.view.View;

import java.util.Locale;

import rikka.shizuku.Shizuku;

/**
 * 首页的状态刷新：运行状态灯、负荷指标、在线人数兜底、TPS 采样、日志起点。
 *
 * <p>从 MainActivity 整块搬出来的（只搬不改）：这些方法都是「读状态 → 写 UI」，边界清晰。
 */
final class StatusPoller {

    private final MainActivity a;

    StatusPoller(MainActivity a) {
        this.a = a;
    }

    void updateState() {
        ServerManager m = ServerManager.get();
        boolean running = m.isRunning();
        boolean stopping = m.isStopping();
        boolean ready = a.serverReady || (running && readyFallback(m));
        if (a.uptimeValue != null) {
            if (running && m.getStartTime() > 0) {
                a.uptimeValue.setText(formatDuration(System.currentTimeMillis() - m.getStartTime()));
            } else {
                a.uptimeValue.setText(I18n.t("未运行"));
            }
        }

        String state;
        int color;
        if (running && stopping) {
            state = I18n.t("停止中");
            color = MinecraftUi.AMBER;
        } else if (running && !ready) {
            state = I18n.t("启动中");
            color = MinecraftUi.AMBER;
        } else if (running) {
            state = I18n.t("运行中");
            color = MinecraftUi.GREEN;
        } else {
            state = I18n.t("已停止");
            color = MinecraftUi.RED;
        }

        if (a.lampText != null) {
            a.lampText.setText(state);
            a.lampText.setTextColor(color);
        }
        if (a.lampDot != null) {
            a.lampDot.setBackgroundColor(color);
        }
        if (a.runStateValue != null) {
            a.runStateValue.setText(running ? state : I18n.t("已关闭"));
            a.runStateValue.setTextColor(color);
        }
        if (a.startBtn != null) a.startBtn.setEnabled(!running);
        if (a.stopBtn != null) a.stopBtn.setEnabled(running);
        if (a.restartBtn != null) a.restartBtn.setEnabled(running);
        if (a.startBtn != null) a.startBtn.setAlpha(a.startBtn.isEnabled() ? 1f : 0.5f);
        if (a.stopBtn != null) a.stopBtn.setAlpha(a.stopBtn.isEnabled() ? 1f : 0.5f);
        if (a.restartBtn != null) a.restartBtn.setAlpha(a.restartBtn.isEnabled() ? 1f : 0.5f);

        if (!running) a.serverReady = false;
        a.renderPlayers();

        boolean shizuku;
        boolean granted = false;
        try {
            IBinder binder = Shizuku.getBinder();
            shizuku = binder != null && binder.isBinderAlive() && Shizuku.pingBinder();
            if (shizuku) {
                granted = Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
            }
        } catch (Throwable t) {
            shizuku = false;
        }
        if (shizuku && !granted && !a.shizukuPermissionRequested) {
            a.shizukuPermissionRequested = true;
            try {
                Shizuku.requestPermission(0);
                a.toast(I18n.t("检测到 Shizuku，正在请求授权"));
            } catch (Throwable ignored) {
            }
        }
        String s;
        int sc;
        if (!shizuku) {
            s = I18n.t("Shizuku 未运行 · 请先启动 Shizuku");
            sc = 0xFFFFB4AB;
        } else if (!granted) {
            s = I18n.t("Shizuku 已连接 · 待授权");
            sc = 0xFFFFD180;
        } else {
            s = I18n.t("Shizuku 已连接");
            sc = 0xFFB8FFB0;
        }
        if (a.shizukuNote != null) {
            a.shizukuNote.setText(s);
            a.shizukuNote.setTextColor(sc);
        }
        if (a.settingsShizuku != null) {
            a.settingsShizuku.setText(!shizuku ? I18n.t("未运行") : granted ? I18n.t("已连接") : I18n.t("待授权"));
        }
        if (a.settingsEnv != null) {
            a.settingsEnv.setText(EnvManager.isInstalled(a) ? I18n.t("已安装") : I18n.t("未安装"));
        }
        if (a.settingsIp != null) {
            a.settingsIp.setText(a.lanIp == null ? "--" : a.lanIp + ":" + a.port);
        }

        if (a.ipValue != null) a.ipValue.setText(a.lanIp == null ? I18n.t("获取中…") : a.lanIp);
        if (a.worldValue != null) {
            String level = (a.serverReady && !a.liveLevel.isEmpty()) ? a.liveLevel : a.worldName;
            a.worldValue.setText(a.port + " · " + level);
        }

        // 设备 CPU/内存/网络只依赖“是否运行”，不再被服务端就绪判定连坐
        boolean showMetrics = running;
        boolean tpsReady = running && ready && a.tps > 0;
        DeviceMonitor dm = DeviceMonitor.get();
        if (a.cpuValue != null) a.cpuValue.setText(showMetrics ? dm.cpuPercent + "%" : "--");
        if (a.memValue != null) {
            a.memValue.setText(showMetrics && dm.memoryTotal > 0
                    ? String.format(Locale.US, "%.1fGB", dm.memoryUsed / 1000000000.0) : "--");
        }
        if (a.netValue != null) {
            a.netValue.setText(showMetrics
                    ? String.format(Locale.US, "↑%.1f ↓%.1f", dm.txMbps, dm.rxMbps)
                    : "↑--  ↓--");
        }
        if (a.tpsValue != null) a.tpsValue.setText(tpsReady ? String.valueOf(a.tps) : "--");
        if (a.cpuBar != null) a.cpuBar.set(10, showMetrics ? Math.min(10, dm.cpuPercent / 10) : 0);
        if (a.memBar != null) {
            int memSeg = showMetrics && dm.memoryTotal > 0
                    ? (int) Math.min(10, dm.memoryUsed * 10 / dm.memoryTotal) : 0;
            a.memBar.set(10, memSeg);
        }
        if (a.tpsBar != null) {
            int tpsColor = !tpsReady ? 0xFF7B7B7B
                    : (a.tps >= 15 ? MinecraftUi.GREEN_BRIGHT : (a.tps >= 8 ? MinecraftUi.AMBER : MinecraftUi.RED));
            a.tpsBar.set(10, tpsReady ? Math.min(10, a.tps / 2) : 0);
            a.tpsBar.setColor(tpsColor);
            if (a.tpsValue != null) a.tpsValue.setTextColor(MinecraftUi.MINIMAL ? MinecraftUi.PANEL_TEXT : 0xFF111111);
        }
    }

    void probePlayers(boolean running) {
        long now = System.currentTimeMillis();
        if (!running || now - a.lastPlayersProbeAt < 3000) return;
        a.lastPlayersProbeAt = now;
        a.io.execute(new Runnable() {
            @Override public void run() {
                String out;
                try {
                    String path = DeployManager.SERVER_DIR + "/Dedicated_Server.txt";
                    String range = a.logStartOffset > 0
                            ? ("tail -c +" + (a.logStartOffset + 1) + " | tail -c 262144") : "tail -n 300";
                    out = ShizukuShell.sh(range + " '" + path + "' 2>/dev/null");
                } catch (Throwable t) {
                    return;
                }
                if (out == null) return;
                java.util.regex.Matcher mt = java.util.regex.Pattern
                        .compile("There are (\\d+)/(\\d+) players online").matcher(out);
                int pl = -1, mx = -1;
                while (mt.find()) {
                    try {
                        pl = Integer.parseInt(mt.group(1));
                        mx = Integer.parseInt(mt.group(2));
                    } catch (Throwable ignored) {
                    }
                }
                if (pl < 0) return;
                ServerManager.get().seedCount(pl, mx);
                a.runOnUiThread(new Runnable() {
                    @Override public void run() {
                        a.renderPlayers();
                    }
                });
            }
        });
    }

    boolean readyFallback(ServerManager m) {
        long now = System.currentTimeMillis();
        if (now - a.fbAt < 3000) return a.fbReady;
        a.fbAt = now;
        a.fbReady = false;
        // 外部遗留进程：应用重启后拿不到它的 stdout，直接按“运行中”处理
        if (m.isExternal()) {
            a.fbReady = true;
            return true;
        }
        String[] logs = m.getLogs();
        int from = Math.max(0, logs.length - 300);
        java.util.regex.Pattern p = java.util.regex.Pattern
                .compile("THERE ARE (\\d+)/(\\d+) PLAYERS ONLINE");
        for (int i = logs.length - 1; i >= from; i--) {
            String u = logs[i] == null ? "" : logs[i].toUpperCase(java.util.Locale.US);
            if (u.contains("SERVER STARTED")) a.fbReady = true;
            java.util.regex.Matcher mt = p.matcher(u);
            if (mt.find()) {
                a.fbReady = true;
                try {
                    m.seedCount(Integer.parseInt(mt.group(1)), Integer.parseInt(mt.group(2)));
                } catch (Throwable ignored) {
                }
                break;
            }
        }
        if (!a.fbReady) {
            long start = m.getStartTime();
            a.fbReady = start > 0 && now - start > 60000;
        }
        return a.fbReady;
    }

    void markLogStart() {
        a.io.execute(new Runnable() {
            @Override public void run() {
                try {
                    String out = ShizukuShell.sh("stat -c %s '"
                            + DeployManager.SERVER_DIR + "/Dedicated_Server.txt' 2>/dev/null || echo 0");
                    a.logStartOffset = Long.parseLong(out.trim());
                } catch (Throwable t) {
                    a.logStartOffset = -1;
                }
            }
        });
    }

    String formatDuration(long ms) {
        if (ms < 0) ms = 0;
        long totalSec = ms / 1000;
        long days = totalSec / 86400;
        long hours = (totalSec % 86400) / 3600;
        long minutes = (totalSec % 3600) / 60;
        long seconds = totalSec % 60;
        StringBuilder sb = new StringBuilder();
        if (days > 0) sb.append(days).append(I18n.t("天"));
        if (hours > 0 || days > 0) sb.append(hours).append(I18n.t("小时"));
        if (minutes > 0 || hours > 0 || days > 0) sb.append(minutes).append(I18n.t("分钟"));
        sb.append(seconds).append(I18n.t("秒"));
        return sb.toString();
    }

    void sampleTps(long now) {
        ServerManager m = ServerManager.get();
        if (!m.isRunning() || !(a.serverReady || readyFallback(m))) {
            a.tps = 0;
            a.lastGametimeTicks = -1;
            a.lastGametimeAt = 0;
            a.pendingTpsAt = 0;
            a.nextTpsQuery = 0;
            return;
        }
        if (now >= a.nextTpsQuery) {
            m.send("time query gametime");
            a.nextTpsQuery = now + 3000;
            a.pendingTpsAt = now;
        }
        if (a.pendingTpsAt == 0) return;
        String[] logs = m.getLogs();
        for (int i = logs.length - 1; i >= 0 && i >= logs.length - 20; i--) {
            String line = logs[i];
            int idx = line.indexOf("Gametime is ");
            if (idx < 0) continue;
            long ticks;
            try {
                ticks = Long.parseLong(line.substring(idx + "Gametime is ".length()).trim());
            } catch (Throwable t) {
                continue;
            }
            if (ticks == a.lastGametimeTicks) break;
            if (a.lastGametimeTicks >= 0 && a.lastGametimeAt > 0) {
                double sec = (now - a.lastGametimeAt) / 1000.0;
                if (sec >= 2.5 && sec <= 20) {   // 查询周期已降到 3s
                    int v = (int) Math.round((ticks - a.lastGametimeTicks) / sec);
                    a.tps = Math.max(0, Math.min(20, v));
                }
            }
            a.lastGametimeTicks = ticks;
            a.lastGametimeAt = now;
            a.pendingTpsAt = 0;
            break;
        }
    }
}
