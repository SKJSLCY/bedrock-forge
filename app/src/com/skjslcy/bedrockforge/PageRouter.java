package com.skjslcy.bedrockforge;

import java.util.Map;

import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

/**
 * 页面路由与定时轮询：管理页 / 分区 / 守护页跳转，以及每秒一次的 tick。
 *
 * <p>从 MainActivity 整块搬出来的（只搬不改）。
 */
final class PageRouter {

    private final MainActivity a;

    PageRouter(MainActivity a) {
        this.a = a;
    }

    /** 每秒一次的轮询：设备指标 / TPS / 状态 / 在线人数 / 控制台日志。 */
    void tick() {

            long now = System.currentTimeMillis();
            // 设备指标：IO 线程采样，2 秒一次，避免主线程每秒读 /proc
            if (now - a.lastDeviceSampleAt >= 1000) {
                a.lastDeviceSampleAt = now;
                a.io.execute(new Runnable() {
                    @Override public void run() {
                        DeviceMonitor.get().sample(a);
                    }
                });
            }
            a.sampleTps(now);
            a.updateState();
            a.probePlayers(ServerManager.get().isRunning());
            if (now - a.guardPages().lastWhitelistSweepAt > 2000) {
                a.guardPages().lastWhitelistSweepAt = now;
                if (AppWhitelist.mode(a) != AppWhitelist.OFF) a.guardPages().sweepWhitelist();
                // 封禁与守护模式无关：到期自动解封、在线封禁拦截都要持续检查
                a.guardPages().sweepBans();
            }
            if (now - a.lastExternalCheckAt > 5000) {
                a.lastExternalCheckAt = now;
                a.io.execute(new Runnable() {
                    @Override public void run() {
                        ServerManager.get().detectExternal();
                    }
                });
            }
            a.updateLogs();
            int deployVersion = DeployState.completionVersion();
            if (deployVersion != a.lastDeployVersion) {
                a.lastDeployVersion = deployVersion;
                a.refreshHomeDeployState();
                a.refreshManageGating();
            }
            if (now - a.lastFetch > 3000) {
                a.lastFetch = now;
                a.fetchStatus();
            }
            boolean nowRunning = ServerManager.get().isRunning();
            if (nowRunning != a.lastServerRunning) {
                ScreenOnManager.apply(a);
            }
            if (nowRunning && !a.lastServerRunning) {
                a.markLogStart();
                a.io.execute(new Runnable() {
                    @Override public void run() {
                        PlayerMapping.refreshBaseline(a);
                    }
                });
            }
            if (a.lastServerRunning && !nowRunning) {
                a.io.execute(new Runnable() {
                    @Override public void run() {
                        try {
                            ServerLogTail.tail(a);
                        } catch (Throwable ignored) {
                        }
                    }
                });
            }
            a.lastServerRunning = nowRunning;
            final String bindName = PlayerTracker.pollPendingBind();
            if (bindName != null) {
                a.io.execute(new Runnable() {
                    @Override public void run() {
                        PlayerMapping.learn(a, bindName);
                    }
                });
            }
            if (now - a.lastListAt > 15000) {
                a.lastListAt = now;
                if (ServerManager.get().isRunning()) {
                    ServerManager.get().send("list");
                }
            }
            a.handler.postDelayed(a.poll, 1000);
    }

    void showManagePage() {
        if (a.oreBack != null) a.oreBack.setVisibility(View.VISIBLE);
        if (a.oreTitle != null) a.oreTitle.setText(I18n.t("服务器管理"));
        for (View p : a.pages) if (p != null) p.setVisibility(View.GONE);
        a.managePage.setVisibility(View.VISIBLE);
        a.currentPage = 4;
        a.manageTitle.setText(I18n.t("服务器管理"));
        showManageList();
    }

    void showManageList() {
        a.manageSectionOpen = false;
        if (a.manageTitle != null) a.manageTitle.setText(I18n.t("服务器管理"));
        if (a.manageList.getParent() != null) {
            ((ViewGroup) a.manageList.getParent()).removeView(a.manageList);
        }
        a.manageHost.removeAllViews();
        a.manageHost.addView(a.manageList, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        a.setHotbarActive(0);
        a.refreshManageGating();
    }

    void openManageSection(int index) {
        if (!ShizukuGate.ensure(a, I18n.t("服务器管理"))) return;
        if (!a.manageAllowed(index)) {
            a.toast(a.manageDeniedReason(index));
            return;
        }
        a.manageSectionOpen = true;
        if (a.manageTitle != null) a.manageTitle.setText(I18n.t(MainActivity.MANAGE_LABELS[index]));
        a.manageHost.removeAllViews();
        String label = MainActivity.MANAGE_LABELS[index];
        View section = null;
        if ("服务端".equals(label)) {
            section = new DeploySectionView(a, DeployManager.TYPE_SERVER, a);
        } else if ("运行环境".equals(label)) {
            section = new DeploySectionView(a, DeployManager.TYPE_RUNTIME, a);
        } else if ("addons管理".equals(label)) {
            section = new AddonsSectionView(a, a);
        } else if ("服务器设置".equals(label)) {
            ServerSettingsView view = new ServerSettingsView(a, new Runnable() {
                @Override public void run() { showManageList(); }
            }, new ServerSettingsView.OnSaved() {
                @Override public void onSaved(java.util.Map<String, String> values) {
                    try {
                        if (values.containsKey("server-a.port")) {
                            a.port = Integer.parseInt(values.get("server-a.port").trim());
                        }
                        if (values.containsKey("level-name")) {
                            String ln = values.get("level-name").trim();
                            if (!ln.isEmpty()) a.worldName = ln;
                        }
                        ServerManager.get().setPort(a.port);
                    } catch (Throwable ignored) {
                    }
                }
            });
            section = view;
        } else if ("备份".equals(label)) {
            section = new BackupSectionView(a, a);
        } else if ("存档管理".equals(label)) {
            section = new WorldSectionView(a, a);
        } else if ("玩家管理".equals(label)) {
            section = new PlayerSectionView(a);
        }
        if (section != null) {
            a.manageHost.addView(section, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } else {
            a.manageHost.addView(a.buildPlaceholder(index), new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        a.setHotbarActive(0);
    }

    void openGuardPage() {
        a.showSettingsSubPage(I18n.t("守护系统"), a.buildGuardPage(), new Runnable() {
            @Override public void run() { a.backToPlayerSection(); }
        });
    }
}
