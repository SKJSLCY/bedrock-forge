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

    void sweepWhitelist() {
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
        android.util.Log.i("BFGUARD", "sweep mode=" + AppWhitelist.mode(a)
                + " online=" + online);
        if (online.isEmpty()) return;
        a.guardExec.execute(new Runnable() {
            @Override public void run() {
                for (String n : online) {
                    if (!MainActivity.plausibleName(n)) continue;      // 再挡一层，绝不踢回显/命令行
                    if (AppWhitelist.isAllowed(a, n)) continue;
                    ServerManager.get().kick(n, AppWhitelist.kickReason(a, n));
                    AppWhitelist.logKick(a, n);
                }
            }
        });
    }

    // —— 守护系统自己的状态与动作（从 MainActivity 搬来）——
    Button[] guardModeButtons;
    LinearLayout guardListBox;
    TextView guardListTitle;
    String guardLogQuery = "";
    int guardLogMode = -1;   // -1 全部，1 白名单，2 黑名单
    LinearLayout guardLogBox;

    void triggerGuardNow() {
        lastWhitelistSweepAt = 0;
        if (AppWhitelist.mode(a) == AppWhitelist.OFF) return;
        sweepWhitelist();
        if (!ServerManager.get().isRunning()) return;
        ServerManager.get().send("list");
        a.handler.postDelayed(new Runnable() {
            @Override public void run() { sweepWhitelist(); }
        }, 400);
        a.handler.postDelayed(new Runnable() {
            @Override public void run() { sweepWhitelist(); }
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
                    if (guardListTitle != null) {
                        guardListTitle.setText(m == AppWhitelist.BLACKLIST
                                ? I18n.t("黑名单名单") : I18n.t("白名单名单"));
                    }
                    renderGuardList();
                    triggerGuardNow();
                }
            });
        }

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
        LinearLayout.LayoutParams addLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, a.dp(48));
        addLp.topMargin = a.dp(8);
        col.addView(add, addLp);
        add.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { a.promptAddWhitelist(); }
        });

        if (ServerManager.get().isRunning() && !ServerManager.get().getOnlineNames().isEmpty()) {
            Button fromOnline = new MinecraftUi.McButton(a, I18n.t("从在线玩家添加"));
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
        a.addPanel(col, listPanel);
        listPanel.addView(MinecraftUi.text(a, I18n.t("白名单与黑名单各自独立，互不同步。"),
                8.5f, MinecraftUi.PANEL_MUTED, false));
        if (listPanel.getChildAt(0) instanceof TextView) {
            guardListTitle = (TextView) listPanel.getChildAt(0);
        }
        guardListBox = new LinearLayout(a);
        guardListBox.setOrientation(LinearLayout.VERTICAL);
        listPanel.addView(guardListBox);
        renderGuardList();

        sv.addView(col);
        return sv;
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

        final String[] labels = {I18n.t("全部"), I18n.t("白名单"), I18n.t("黑名单")};
        final int[] values = {-1, 1, 2};
        LinearLayout modeRow = new LinearLayout(a);
        modeRow.setOrientation(LinearLayout.HORIZONTAL);
        final Button[] mbtns = new Button[3];
        for (int i = 0; i < 3; i++) {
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
            long ts = 0;
            try { ts = Long.parseLong(e[1]); } catch (Throwable ignored) { }
            String time = fmt.format(new java.util.Date(ts));
            String modeName = "2".equals(e[3]) ? I18n.t("黑名单") : I18n.t("白名单");
            if (!q.isEmpty()) {
                String hay = (e[0] + " " + time + " " + modeName + " " + e[2])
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
