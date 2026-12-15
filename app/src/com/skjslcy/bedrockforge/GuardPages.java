package com.skjslcy.bedrockforge;

import android.graphics.Color;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * 玩家管理 →「守护系统」「拦截记录」两个二级页。
 *
 * <p>从 MainActivity 里整块搬出来的（只搬不改）：面板构建 + 名单渲染 + 记录渲染。
 * 需要 Activity 的地方通过构造参数 {@code a} 访问（同包可见）。
 */
final class GuardPages {

    private final MainActivity a;

    GuardPages(MainActivity a) {
        this.a = a;
    }
    long lastWhitelistSweepAt = 0;

    /** 在线玩家：ServerManager 事件 + 控制台 "There are N/M players online" 后的名单兜底。 */
    private java.util.Set<String> onlineWithLogs() {
        final java.util.Set<String> online =
                new java.util.LinkedHashSet<>(ServerManager.get().getOnlineNames());
        String[] logs = ServerManager.get().getLogs();
        java.util.regex.Pattern pOnline = java.util.regex.Pattern
                .compile("There are (\\d+)/(\\d+) players online");
        // 找到最后一条 "There are N/M players online"，名字在其**后面**若干行
        int lastCount = -1, need = 0;
        for (int i = logs.length - 1; i >= 0; i--) {
            String l = logs[i] == null ? "" : logs[i];
            java.util.regex.Matcher m = pOnline.matcher(l);
            if (m.find()) {
                lastCount = i;
                try { need = Integer.parseInt(m.group(1)); } catch (Throwable ignored) { }
                break;
            }
        }
        if (lastCount >= 0 && need > 0) {
            for (int i = lastCount + 1; i < logs.length && need > 0; i++) {
                String t = logs[i] == null ? "" : logs[i].trim();
                if (t.isEmpty()) continue;
                if (!MainActivity.plausibleName(t)) continue;
                online.add(t);
                need--;
            }
        }
        return online;
    }

    void sweepWhitelist() {
        final java.util.Set<String> online = onlineWithLogs();
        android.util.Log.i("BFGUARD", "sweep mode=" + AppWhitelist.mode(a)
                + " online=" + online);
        if (online.isEmpty()) return;
        a.guardExec.execute(new Runnable() {
            @Override public void run() {
                java.util.Set<String> banned = new java.util.HashSet<>();
                for (AppBans.Ban b : AppBans.active(a)) {
                    banned.add(b.name.toLowerCase(java.util.Locale.ROOT));
                }
                for (String n : online) {
                    if (!MainActivity.plausibleName(n)) continue;      // 再挡一层，绝不踢回显/命令行
                    if (banned.contains(n.toLowerCase(java.util.Locale.ROOT))) continue;
                    if (AppWhitelist.isAllowed(a, n)) continue;
                    String reason = AppWhitelist.kickReason(a, n);
                    ServerManager.get().kick(n, reason);
                    AppWhitelist.logKick(a, n, reason, AppWhitelist.mode(a));
                }
            }
        });
    }

    /** 封禁倒计时与在线封禁拦截（不受白名单 / 黑名单模式影响）。 */
    void sweepBans() {
        final java.util.List<String> expired = AppBans.pruneExpired(a);
        if (!expired.isEmpty()) {
            a.io.execute(new Runnable() {
                @Override public void run() {
                    for (String n : expired) {
                        AppLog.add(I18n.f("[封禁] 已到期自动解封 %s", n));
                    }
                }
            });
        }
        final java.util.List<AppBans.Ban> bans = AppBans.active(a);
        if (!ServerManager.get().isRunning() || bans.isEmpty()) {
            if (!expired.isEmpty()) refreshBanListIfShown();
            return;
        }
        final java.util.Set<String> online = onlineWithLogs();
        if (!online.isEmpty()) {
            a.guardExec.execute(new Runnable() {
                @Override public void run() {
                    for (String n : online) {
                        if (!MainActivity.plausibleName(n)) continue;
                        // 执行前按当前时间再查：排队期间可能已到期或被手动解封
                        AppBans.Ban b = AppBans.findActive(a, n);
                        if (b == null) continue;
                        ServerManager.get().kick(n, AppBans.kickReason(b));
                        AppWhitelist.logKick(a, n, b.reason, AppBans.LOG_MODE_BAN, b.unbanAt);
                    }
                }
            });
        }
        if (!expired.isEmpty()) refreshBanListIfShown();
    }

    // —— 守护系统自己的状态与动作（从 MainActivity 搬来）——
    Button[] guardModeButtons;
    LinearLayout guardListBox;
    TextView guardListTitle;
    LinearLayout guardListPanel;
    Button guardLogsBtn;
    Button guardMsgWhiteBtn;
    Button guardMsgBlackBtn;
    Button guardAddBtn;
    Button guardOnlineAddBtn;
    LinearLayout banListBox;
    TextView banSummary;
    String guardLogQuery = "";
    int guardLogMode = -1;   // -1 全部，1 白名单，2 黑名单
    LinearLayout guardLogBox;

    void triggerGuardNow() {
        lastWhitelistSweepAt = 0;
        // 封禁独立于守护模式，关掉白名单/黑名单也要检查
        sweepBans();
        if (AppWhitelist.mode(a) != AppWhitelist.OFF) sweepWhitelist();
        if (!ServerManager.get().isRunning()) return;
        ServerManager.get().send("list");
        a.handler.postDelayed(new Runnable() {
            @Override public void run() {
                if (AppWhitelist.mode(a) != AppWhitelist.OFF) sweepWhitelist();
                sweepBans();
            }
        }, 400);
        a.handler.postDelayed(new Runnable() {
            @Override public void run() {
                if (AppWhitelist.mode(a) != AppWhitelist.OFF) sweepWhitelist();
                sweepBans();
            }
        }, 1200);
    }

    boolean vanillaAllowEnabled() {
        try {
            String props = ShizukuShell.read(DeployManager.SERVER_DIR + "/server.properties");
            for (String line : props.split("\n")) {
                String t = line.trim();
                if (t.startsWith("allow-list=")) {
                    return "true".equalsIgnoreCase(t.substring("allow-list=".length()).trim());
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    java.util.List<String> vanillaAllowNames() {
        java.util.List<String> out = new java.util.ArrayList<>();
        try {
            String raw = ShizukuShell.read(DeployManager.SERVER_DIR + "/allowlist.json");
            org.json.JSONArray arr = new org.json.JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                org.json.JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String n = o.optString("name", "").trim();
                if (!n.isEmpty()) out.add(n);
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    void promptAddVanilla() {
        final android.app.Dialog d = new android.app.Dialog(a);
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        LinearLayout wrap = new LinearLayout(a);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(a.dp(14), a.dp(14), a.dp(14), a.dp(14));
        LinearLayout panel = MinecraftUi.panel(a, I18n.t("添加原版白名单"));
        panel.addView(MinecraftUi.text(a, I18n.t("按名字添加到服务端 allowlist.json（需在线模式生效）："),
                9, MinecraftUi.PANEL_MUTED, false));
        final EditText input = MinecraftUi.terminalInput(a, I18n.t("玩家名"));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, a.dp(46));
        ilp.topMargin = a.dp(6);
        panel.addView(input, ilp);
        Button ok = new MinecraftUi.McButton(a, I18n.t("添加"));
        panel.addView(ok, a.dialogBtnLp(8));
        ok.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String name = input.getText().toString().trim();
                if (name.isEmpty()) {
                    a.toast(I18n.t("请输入玩家名"));
                    return;
                }
                ServerManager.get().send("allowlist add \"" + name + "\"");
                a.toast(I18n.t("已发送原版添加：") + name);
                d.dismiss();
                a.handler.postDelayed(new Runnable() {
                    @Override public void run() {
                        a.openGuardPage();
                    }
                }, 600);
            }
        });
        Button cancel = new MinecraftUi.McButton(a, I18n.t("取消"));
        panel.addView(cancel, a.dialogBtnLp(5));
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); }
        });
        wrap.addView(panel);
        d.setContentView(wrap);
        android.view.Window _w = d.getWindow();
        if (_w != null) _w.setBackgroundDrawable(
                new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
        d.show();
        android.view.Window w = d.getWindow();
        if (w != null) {
            w.setLayout((int) (a.getResources().getDisplayMetrics().widthPixels * 0.92f),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    View buildGuardPage() {
        ScrollView sv = new ScrollView(a);
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(a.dp(2), 0, a.dp(2), 0);

        LinearLayout modePanel = MinecraftUi.panel(a, null);
        a.addPanel(col, modePanel);
        modePanel.addView(MinecraftUi.text(a,
                I18n.t("按玩家名匹配（不区分大小写）。离线模式无法验证身份，改名可绕过，仅用于防误入。"),
                9, MinecraftUi.PANEL_MUTED, false));
        final int cur = AppWhitelist.mode(a);
        final int[] modes = {AppWhitelist.OFF, AppWhitelist.WHITELIST, AppWhitelist.BLACKLIST};
        final String[] labels = {
                I18n.t("关闭"),
                I18n.t("白名单（仅名单内可进）"),
                I18n.t("黑名单（名单内禁止进入）")
        };
        guardModeButtons = new Button[modes.length];
        for (int i = 0; i < modes.length; i++) {
            final Button b = new MinecraftUi.McButton(a, labels[i]);
            b.setSelected(modes[i] == cur);
            modePanel.addView(b, a.dialogBtnLp(6));
            guardModeButtons[i] = b;
            final int m = modes[i];
            b.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    // 原地切换，不重建页面（原来重建会触发 Shizuku 读配置，感觉很慢）
                    AppWhitelist.setMode(a, m);
                    if (guardModeButtons != null) {
                        for (int k = 0; k < modes.length; k++) {
                            guardModeButtons[k].setSelected(modes[k] == m);
                        }
                    }
                    applyGuardModeVisibility(m);
                    renderGuardList();
                    triggerGuardNow();
                }
            });
        }

        Button banBtn = new MinecraftUi.McButton(a, I18n.t("封禁系统"));
        LinearLayout.LayoutParams banLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, a.dp(48));
        banLp.topMargin = a.dp(8);
        col.addView(banBtn, banLp);
        banBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                a.showSettingsSubPage(I18n.t("封禁系统"), buildBanPage(), new Runnable() {
                    @Override public void run() { a.openGuardPage(); }
                });
            }
        });

        final LinearLayout vanillaPanel = MinecraftUi.panel(a, I18n.t("原版白名单（服务端）"));
        a.addPanel(col, vanillaPanel);
        final LinearLayout vanillaBox = new LinearLayout(a);
        vanillaBox.setOrientation(LinearLayout.VERTICAL);
        vanillaPanel.addView(vanillaBox);
        a.io.execute(new Runnable() {
            @Override public void run() {
                final boolean on = vanillaAllowEnabled();
                final java.util.List<String> list = vanillaAllowNames();
                a.runOnUiThread(new Runnable() {
                    @Override public void run() {
                        vanillaBox.removeAllViews();
                        vanillaPanel.setVisibility(on ? View.VISIBLE : View.GONE);
                        if (!on) return;
                        if (list.isEmpty()) {
                            vanillaBox.addView(MinecraftUi.text(a,
                                    I18n.t("原版名单为空"), 9, MinecraftUi.PANEL_MUTED, false));
                        } else {
                            for (final String n : list) {
                                LinearLayout row = new LinearLayout(a);
                                row.setOrientation(LinearLayout.HORIZONTAL);
                                TextView tv = MinecraftUi.text(a, n, 10,
                                        MinecraftUi.PANEL_TEXT, false);
                                row.addView(tv, new LinearLayout.LayoutParams(0, a.dp(40), 1f));
                                Button rev = new MinecraftUi.McButton(a, I18n.t("撤销"));
                                rev.setTextSize(11);
                                row.addView(rev, new LinearLayout.LayoutParams(a.dp(84), a.dp(40)));
                                rev.setOnClickListener(new View.OnClickListener() {
                                    @Override public void onClick(View v) {
                                        ServerManager.get().send("allowlist remove \"" + n + "\"");
                                        a.toast(I18n.t("已发送撤销：") + n);
                                        a.handler.postDelayed(new Runnable() {
                                            @Override public void run() { a.openGuardPage(); }
                                        }, 600);
                                    }
                                });
                                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.WRAP_CONTENT);
                                rlp.topMargin = a.dp(5);
                                vanillaBox.addView(row, rlp);
                            }
                        }
                        Button addVanilla = new MinecraftUi.McButton(a,
                                I18n.t("添加原版白名单"));
                        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT, a.dp(44));
                        alp.topMargin = a.dp(6);
                        vanillaBox.addView(addVanilla, alp);
                        addVanilla.setOnClickListener(new View.OnClickListener() {
                            @Override public void onClick(View v) { promptAddVanilla(); }
                        });
                    }
                });
            }
        });

        Button logsBtn = new MinecraftUi.McButton(a, I18n.t("拦截记录"));
        guardLogsBtn = logsBtn;
        LinearLayout.LayoutParams logLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, a.dp(48));
        logLp.topMargin = a.dp(8);
        col.addView(logsBtn, logLp);
        logsBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                a.showSettingsSubPage(I18n.t("拦截记录"), buildGuardLogsPage(), new Runnable() {
                    @Override public void run() { a.openGuardPage(); }
                });
            }
        });

        Button msgWhite = new MinecraftUi.McButton(a, I18n.t("白名单提示语"));
        guardMsgWhiteBtn = msgWhite;
        LinearLayout.LayoutParams mwLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, a.dp(44));
        mwLp.topMargin = a.dp(6);
        col.addView(msgWhite, mwLp);
        msgWhite.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                a.promptEditMessage(AppWhitelist.WHITELIST);
            }
        });

        Button msgBlack = new MinecraftUi.McButton(a, I18n.t("黑名单提示语"));
        guardMsgBlackBtn = msgBlack;
        LinearLayout.LayoutParams mbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, a.dp(44));
        mbLp.topMargin = a.dp(6);
        col.addView(msgBlack, mbLp);
        msgBlack.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                a.promptEditMessage(AppWhitelist.BLACKLIST);
            }
        });

        Button add = new MinecraftUi.McButton(a, I18n.t("添加玩家"));
        guardAddBtn = add;
        LinearLayout.LayoutParams addLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, a.dp(48));
        addLp.topMargin = a.dp(8);
        col.addView(add, addLp);
        add.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { a.promptAddWhitelist(); }
        });

        if (ServerManager.get().isRunning() && !ServerManager.get().getOnlineNames().isEmpty()) {
            Button fromOnline = new MinecraftUi.McButton(a, I18n.t("从在线玩家添加"));
            guardOnlineAddBtn = fromOnline;
            LinearLayout.LayoutParams fromLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, a.dp(48));
            fromLp.topMargin = a.dp(6);
            col.addView(fromOnline, fromLp);
            fromOnline.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    for (String n : ServerManager.get().getOnlineNames()) {
                        AppWhitelist.add(a, n);
                    }
                    a.toast(I18n.t("已同步在线玩家"));
                    renderGuardList();
                    triggerGuardNow();
                }
            });
        }

        LinearLayout listPanel = MinecraftUi.panel(a,
                AppWhitelist.mode(a) == AppWhitelist.BLACKLIST
                        ? I18n.t("黑名单名单") : I18n.t("白名单名单"));
        guardListPanel = listPanel;
        a.addPanel(col, listPanel);
        listPanel.addView(MinecraftUi.text(a, I18n.t("白名单与黑名单各自独立，互不同步。"),
                8.5f, MinecraftUi.PANEL_MUTED, false));
        if (listPanel.getChildAt(0) instanceof TextView) {
            guardListTitle = (TextView) listPanel.getChildAt(0);
        }
        guardListBox = new LinearLayout(a);
        guardListBox.setOrientation(LinearLayout.VERTICAL);
        listPanel.addView(guardListBox);
        applyGuardModeVisibility(cur);
        renderGuardList();

        sv.addView(col);
        return sv;
    }

    private static void setVisible(View v, boolean visible) {
        if (v != null) v.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    /** 守护模式可见性：关闭时隐藏名单/提示语/添加/拦截记录；两种模式只显示各自的提示语。 */
    void applyGuardModeVisibility(int mode) {
        boolean on = mode != AppWhitelist.OFF;
        setVisible(guardLogsBtn, on);
        setVisible(guardAddBtn, on);
        setVisible(guardOnlineAddBtn, on);
        setVisible(guardListPanel, on);
        setVisible(guardMsgWhiteBtn, mode == AppWhitelist.WHITELIST);
        setVisible(guardMsgBlackBtn, mode == AppWhitelist.BLACKLIST);
        if (guardListTitle != null) {
            guardListTitle.setText(mode == AppWhitelist.BLACKLIST
                    ? I18n.t("黑名单名单") : I18n.t("白名单名单"));
        }
    }

    View buildGuardLogsPage() {
        ScrollView sv = new ScrollView(a);
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(a.dp(2), 0, a.dp(2), 0);

        LinearLayout panel = MinecraftUi.panel(a, null);
        a.addPanel(col, panel);
        panel.addView(MinecraftUi.text(a,
                I18n.t("按玩家名、时间（年-月-日 时:分:秒）或理由搜索。"),
                8.5f, MinecraftUi.PANEL_MUTED, false));
        final EditText search = MinecraftUi.terminalInput(a, I18n.t("搜索"));
        search.setText(guardLogQuery);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, a.dp(46));
        slp.topMargin = a.dp(6);
        panel.addView(search, slp);

        final String[] labels = {I18n.t("全部"), I18n.t("白名单"), I18n.t("黑名单"),
                I18n.t("封禁")};
        final int[] values = {-1, 1, 2, 3};
        LinearLayout modeRow = new LinearLayout(a);
        modeRow.setOrientation(LinearLayout.HORIZONTAL);
        final Button[] mbtns = new Button[4];
        for (int i = 0; i < 4; i++) {
            final Button b = new MinecraftUi.McButton(a, labels[i]);
            b.setTextSize(11);
            b.setSelected(values[i] == guardLogMode);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, a.dp(42), 1f);
            if (i > 0) lp.leftMargin = a.dp(4);
            modeRow.addView(b, lp);
            mbtns[i] = b;
            final int v = values[i];
            b.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View view) {
                    guardLogMode = v;
                    for (int k = 0; k < mbtns.length; k++) mbtns[k].setSelected(values[k] == v);
                    renderGuardLogs();
                }
            });
        }
        LinearLayout.LayoutParams mrLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mrLp.topMargin = a.dp(6);
        panel.addView(modeRow, mrLp);

        Button apply = new MinecraftUi.McButton(a, I18n.t("搜索"));
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, a.dp(44));
        alp.topMargin = a.dp(6);
        col.addView(apply, alp);
        apply.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                guardLogQuery = search.getText().toString().trim();
                renderGuardLogs();
            }
        });

        Button export = new MinecraftUi.McButton(a, I18n.t("导出记录"));
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, a.dp(44));
        elp.topMargin = a.dp(6);
        col.addView(export, elp);
        export.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { a.exportGuardLogs(); }
        });

        Button importBtn = new MinecraftUi.McButton(a, I18n.t("导入记录"));
        LinearLayout.LayoutParams ilp2 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, a.dp(44));
        ilp2.topMargin = a.dp(6);
        col.addView(importBtn, ilp2);
        importBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { a.importGuardLogs(); }
        });

        Button clear = new MinecraftUi.McButton(a, I18n.t("清空记录"));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, a.dp(44));
        clp.topMargin = a.dp(6);
        col.addView(clear, clp);
        clear.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                AppWhitelist.clearLogs(a);
                renderGuardLogs();
                a.toast(I18n.t("已清空拦截记录"));
            }
        });

        LinearLayout listPanel = MinecraftUi.panel(a, I18n.t("记录"));
        a.addPanel(col, listPanel);
        guardLogBox = new LinearLayout(a);
        guardLogBox.setOrientation(LinearLayout.VERTICAL);
        listPanel.addView(guardLogBox);

        sv.addView(col);
        renderGuardLogs();
        return sv;
    }

    private void refreshBanListIfShown() {
        if (banListBox != null && banListBox.isAttachedToWindow()) renderBanList();
    }

    View buildBanPage() {
        ScrollView sv = new ScrollView(a);
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(a.dp(2), 0, a.dp(2), 0);

        LinearLayout intro = MinecraftUi.panel(a, I18n.t("封禁系统"));
        a.addPanel(col, intro);
        intro.addView(MinecraftUi.text(a,
                I18n.t("按玩家名封禁（不区分大小写）。解封时间按绝对时间保存，关闭服务端或应用后仍会继续计算；到期自动解封，封禁不受白名单/黑名单模式影响。"),
                9, MinecraftUi.PANEL_MUTED, false));
        Button addBan = new MinecraftUi.McButton(a, I18n.t("封禁玩家"));
        intro.addView(addBan, a.dialogBtnLp(8));
        addBan.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { promptBanPlayer(); }
        });

        LinearLayout listPanel = MinecraftUi.panel(a, I18n.t("封禁名单"));
        a.addPanel(col, listPanel);
        banSummary = MinecraftUi.text(a, "", 8.5f, MinecraftUi.PANEL_MUTED, false);
        listPanel.addView(banSummary);
        banListBox = new LinearLayout(a);
        banListBox.setOrientation(LinearLayout.VERTICAL);
        listPanel.addView(banListBox);

        sv.addView(col);
        renderBanList();
        return sv;
    }

    void renderBanList() {
        if (banListBox == null) return;
        banListBox.removeAllViews();
        java.util.List<AppBans.Ban> bans = AppBans.active(a);
        if (banSummary != null) {
            banSummary.setText(I18n.f("当前封禁 %d 人", bans.size()));
        }
        if (bans.isEmpty()) {
            banListBox.addView(MinecraftUi.text(a, I18n.t("暂无封禁玩家"), 9,
                    MinecraftUi.PANEL_MUTED, false));
            return;
        }
        for (final AppBans.Ban b : bans) {
            LinearLayout row = MinecraftUi.slot(a);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(a.dp(9), a.dp(7), a.dp(9), a.dp(7));
            row.addView(MinecraftUi.text(a, b.name, 10, MinecraftUi.RED, true));
            if (!b.reason.isEmpty()) {
                row.addView(MinecraftUi.text(a, I18n.f("原因：%s", b.reason), 8.5f,
                        MinecraftUi.PANEL_TEXT, false));
            }
            row.addView(MinecraftUi.text(a,
                    I18n.f("解封时间：%s", BanTime.formatTime(b.unbanAt)),
                    8.5f, MinecraftUi.PANEL_MUTED, false));
            Button unban = new MinecraftUi.McButton(a, I18n.t("提前解封"));
            unban.setTextSize(11);
            LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, a.dp(40));
            ulp.topMargin = a.dp(5);
            row.addView(unban, ulp);
            unban.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (!AppBans.unban(a, b.name)) return;
                    AppLog.add(I18n.f("[封禁] 已手动解封 %s", b.name));
                    a.toast(I18n.f("已解封 %s", b.name));
                    renderBanList();
                }
            });
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.topMargin = a.dp(5);
            banListBox.addView(row, rlp);
        }
    }

    private String[] rangeLabels(int max) {
        String[] out = new String[max + 1];
        for (int i = 0; i <= max; i++) out[i] = String.valueOf(i);
        return out;
    }

    /** 下拉候选：玩家记录 / 在线 / 服务端白名单 / 守护名单 / 已封禁玩家（后台线程调用）。 */
    private java.util.List<String> playerCandidates() {
        java.util.List<String> names = new java.util.ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        try {
            for (PlayerTracker.Player p : PlayerTracker.list()) {
                if (p != null) addCandidate(names, seen, p.name);
            }
        } catch (Throwable ignored) {
        }
        try {
            for (String n : new java.util.ArrayList<>(ServerManager.get().getOnlineNames())) {
                addCandidate(names, seen, n);
            }
        } catch (Throwable ignored) {
        }
        try {
            for (String n : vanillaAllowNames()) addCandidate(names, seen, n);
        } catch (Throwable ignored) {
        }
        try {
            for (String n : AppWhitelist.namesOf(a, AppWhitelist.WHITELIST)) {
                addCandidate(names, seen, n);
            }
            for (String n : AppWhitelist.namesOf(a, AppWhitelist.BLACKLIST)) {
                addCandidate(names, seen, n);
            }
        } catch (Throwable ignored) {
        }
        try {
            for (AppBans.Ban b : AppBans.active(a)) addCandidate(names, seen, b.name);
        } catch (Throwable ignored) {
        }
        return names;
    }

    private static void addCandidate(java.util.List<String> names,
                                     java.util.Set<String> seen, String n) {
        if (n == null || !MainActivity.plausibleName(n)) return;
        String name = n.trim();
        String key = name.toLowerCase(java.util.Locale.ROOT);
        if (seen.add(key)) names.add(name);
    }

    void promptBanPlayer() {
        final android.app.Dialog d = new android.app.Dialog(a);
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(a.dp(14), a.dp(14), a.dp(14), a.dp(14));

        ScrollView scroll = new ScrollView(a);
        LinearLayout panel = MinecraftUi.panel(a, I18n.t("封禁玩家"));
        panel.addView(MinecraftUi.text(a,
                I18n.t("按玩家名封禁（不区分大小写）。封禁期间玩家进入服务器会被拦截，解封后自动恢复。"),
                9, MinecraftUi.PANEL_MUTED, false));

        TextView pickLabel = MinecraftUi.text(a, I18n.t("从玩家列表选择（可选）"), 8.5f,
                MinecraftUi.PANEL_MUTED, false);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.topMargin = a.dp(8);
        panel.addView(pickLabel, plp);
        final ThemeDropdown playerDropdown = new ThemeDropdown(a, I18n.t("玩家名"),
                new String[]{I18n.t("正在读取玩家列表…")});
        LinearLayout.LayoutParams pslp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, a.dp(48));
        pslp.topMargin = a.dp(5);
        panel.addView(playerDropdown.view(), pslp);

        final EditText nameInput = MinecraftUi.terminalInput(a, I18n.t("玩家名"));
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, a.dp(46));
        nlp.topMargin = a.dp(6);
        panel.addView(nameInput, nlp);
        playerDropdown.setOnPickListener(new ThemeDropdown.OnPick() {
            @Override public void onPick(int index, String label) {
                if (index > 0) nameInput.setText(label);
            }
        });
        a.io.execute(new Runnable() {
            @Override public void run() {
                final java.util.List<String> names = playerCandidates();
                a.runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (!d.isShowing()) return;
                        java.util.List<String> items = new java.util.ArrayList<>();
                        if (names.isEmpty()) {
                            items.add(I18n.t("暂无玩家记录（可直接输入）"));
                        } else {
                            items.add(I18n.t("从玩家列表选择…"));
                            items.addAll(names);
                        }
                        playerDropdown.setItems(items, 0);
                    }
                });
            }
        });

        TextView durLabel = MinecraftUi.text(a, I18n.t("封禁时长（至少填写一项）"),
                9, MinecraftUi.PANEL_MUTED, false);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = a.dp(8);
        panel.addView(durLabel, dlp);

        final EditText yearInput = MinecraftUi.terminalInput(a, "0");
        yearInput.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        yearInput.setGravity(Gravity.CENTER);
        final int[] maxes = {0, 11, 29, 23, 59, 59};
        String[] units = {I18n.t("年"), I18n.t("月"), I18n.t("日"),
                I18n.t("小时"), I18n.t("分钟"), I18n.t("秒")};
        final ThemeDropdown[] dropdowns = new ThemeDropdown[6];
        for (int i = 1; i < 6; i++) {
            dropdowns[i] = new ThemeDropdown(a, units[i], rangeLabels(maxes[i]));
        }
        LinearLayout grid = new LinearLayout(a);
        grid.setOrientation(LinearLayout.VERTICAL);
        for (int rowI = 0; rowI < 2; rowI++) {
            LinearLayout line = new LinearLayout(a);
            line.setOrientation(LinearLayout.HORIZONTAL);
            for (int colI = 0; colI < 3; colI++) {
                final int idx = rowI * 3 + colI;
                LinearLayout cell = new LinearLayout(a);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.addView(MinecraftUi.text(a, units[idx], 8.5f,
                        MinecraftUi.PANEL_MUTED, false));
                View control = idx == 0 ? yearInput : dropdowns[idx].view();
                cell.addView(control, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, a.dp(48)));
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (colI > 0) clp.leftMargin = a.dp(5);
                line.addView(cell, clp);
            }
            LinearLayout.LayoutParams lineLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (rowI > 0) lineLp.topMargin = a.dp(5);
            grid.addView(line, lineLp);
        }
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        glp.topMargin = a.dp(6);
        panel.addView(grid, glp);

        TextView reasonLabel = MinecraftUi.text(a, I18n.t("封禁原因（可选）"),
                9, MinecraftUi.PANEL_MUTED, false);
        LinearLayout.LayoutParams rllp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rllp.topMargin = a.dp(8);
        panel.addView(reasonLabel, rllp);
        final EditText reasonInput = MinecraftUi.terminalInput(a,
                I18n.t("玩家被拦截时看到的原因"));
        LinearLayout.LayoutParams rilp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, a.dp(46));
        rilp.topMargin = a.dp(6);
        panel.addView(reasonInput, rilp);

        scroll.addView(panel);
        // 固定滚动区高度 + 对话框 wrap_content：软键盘弹出时整体上移，底部按钮不会被遮住
        int scrollH = Math.max(a.dp(200),
                (int) (a.getResources().getDisplayMetrics().heightPixels * 0.36f));
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, scrollH));
        Button ok = new MinecraftUi.McButton(a, I18n.t("确认封禁"));
        root.addView(ok, a.dialogBtnLp(8));
        Button cancel = new MinecraftUi.McButton(a, I18n.t("取消"));
        root.addView(cancel, a.dialogBtnLp(5));
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); }
        });
        ok.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String n = nameInput.getText().toString().trim();
                if (!MainActivity.plausibleName(n)) {
                    a.toast(I18n.t("请输入合法的玩家名"));
                    return;
                }
                int years = 0;
                String ys = yearInput.getText().toString().trim();
                if (!ys.isEmpty()) {
                    try { years = Integer.parseInt(ys); } catch (Throwable t) { years = -1; }
                    if (years < 0 || years > 1000000) {
                        a.toast(I18n.t("请输入正确的时长（非负整数）"));
                        return;
                    }
                }
                int months = dropdowns[1].getSelectedIndex();
                int days = dropdowns[2].getSelectedIndex();
                int hours = dropdowns[3].getSelectedIndex();
                int minutes = dropdowns[4].getSelectedIndex();
                int seconds = dropdowns[5].getSelectedIndex();
                if (years + months + days + hours + minutes + seconds == 0) {
                    a.toast(I18n.t("请至少设置一项封禁时长"));
                    return;
                }
                long now = System.currentTimeMillis();
                long unbanAt = BanTime.unbanAt(now, years, months, days,
                        hours, minutes, seconds);
                if (unbanAt <= now) {
                    a.toast(I18n.t("封禁时长无效"));
                    return;
                }
                boolean existed = AppBans.findActive(a, n) != null;
                AppBans.ban(a, n, reasonInput.getText().toString().trim(), unbanAt);
                String time = BanTime.formatTime(unbanAt);
                if (existed) {
                    a.toast(I18n.f("已更新 %s 的封禁，解封时间：%s", n, time));
                    AppLog.add(I18n.t("[封禁] 已更新封禁 ") + n + I18n.t("，解封时间：") + time);
                } else {
                    a.toast(I18n.f("已封禁 %s，解封时间：%s", n, time));
                    AppLog.add(I18n.t("[封禁] 已封禁 ") + n + I18n.t("，解封时间：") + time);
                }
                d.dismiss();
                renderBanList();
                triggerGuardNow();
            }
        });

        d.setContentView(root);
        d.show();
        android.view.Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(
                    android.graphics.Color.TRANSPARENT));
            w.setLayout((int) (a.getResources().getDisplayMetrics().widthPixels * 0.94f),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            // 软键盘弹出时压缩对话框高度，保证底部「确认封禁 / 取消」仍可点击
            w.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
    }


    void renderGuardLogs() {
        if (guardLogBox == null) return;
        guardLogBox.removeAllViews();
        java.util.List<String[]> logs = AppWhitelist.logs(a);
        java.text.SimpleDateFormat fmt = new java.text.SimpleDateFormat(
                "yyyy-MM-dd HH:mm:ss", java.util.Locale.getDefault());
        String q = guardLogQuery == null ? "" : guardLogQuery.toLowerCase(java.util.Locale.ROOT);
        int shown = 0;
        for (String[] e : logs) {
            if (guardLogMode == 1 && !"1".equals(e[3])) continue;
            if (guardLogMode == 2 && !"2".equals(e[3])) continue;
            if (guardLogMode == 3 && !"3".equals(e[3])) continue;
            long ts = 0;
            try { ts = Long.parseLong(e[1]); } catch (Throwable ignored) { }
            long u = 0;
            try { u = Long.parseLong(e.length > 4 ? e[4] : "0"); } catch (Throwable ignored) { }
            String time = fmt.format(new java.util.Date(ts));
            String unbanTime = u > 0 ? BanTime.formatTime(u) : "";
            String modeName = "2".equals(e[3]) ? I18n.t("黑名单")
                    : ("3".equals(e[3]) ? I18n.t("封禁") : I18n.t("白名单"));
            if (!q.isEmpty()) {
                String hay = (e[0] + " " + time + " " + modeName + " " + e[2] + " " + unbanTime)
                        .toLowerCase(java.util.Locale.ROOT);
                if (!hay.contains(q)) continue;
            }
            LinearLayout row = MinecraftUi.slot(a);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(a.dp(9), a.dp(7), a.dp(9), a.dp(7));
            row.addView(MinecraftUi.text(a, e[0] + "   ·   " + modeName,
                    10, MinecraftUi.RED, true));
            row.addView(MinecraftUi.text(a, time, 8.5f, MinecraftUi.PANEL_MUTED, false));
            if (!e[2].isEmpty()) {
                row.addView(MinecraftUi.text(a, e[2], 8.5f, MinecraftUi.PANEL_MUTED, false));
            }
            if ("3".equals(e[3]) && u > 0) {
                row.addView(MinecraftUi.text(a, I18n.f("解封时间：%s", unbanTime),
                        8.5f, MinecraftUi.PANEL_MUTED, false));
            }
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.topMargin = a.dp(5);
            guardLogBox.addView(row, rlp);
            if (++shown >= 200) break;
        }
        if (shown == 0) {
            guardLogBox.addView(MinecraftUi.text(a, I18n.t("暂无记录"), 9,
                    MinecraftUi.PANEL_MUTED, false));
        }
    }

    void renderGuardList() {
        if (guardListBox == null) return;
        guardListBox.removeAllViews();
        java.util.List<String> names = AppWhitelist.names(a);
        if (names.isEmpty()) {
            guardListBox.addView(MinecraftUi.text(a, I18n.t("暂无名单"), 9,
                    MinecraftUi.PANEL_MUTED, false));
            return;
        }
        for (final String n : names) {
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.HORIZONTAL);
            TextView tv = MinecraftUi.text(a, n, 10, MinecraftUi.PANEL_TEXT, false);
            row.addView(tv, new LinearLayout.LayoutParams(0, a.dp(40), 1f));
            Button del = new MinecraftUi.McButton(a, I18n.t("移除"));
            del.setTextSize(11);
            row.addView(del, new LinearLayout.LayoutParams(a.dp(84), a.dp(40)));
            del.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    AppWhitelist.remove(a, n);
                    renderGuardList();
                    triggerGuardNow();
                }
            });
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.topMargin = a.dp(5);
            guardListBox.addView(row, rlp);
        }
    }
}
