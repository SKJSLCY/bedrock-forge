package com.skjslcy.bedrockforge;

import android.graphics.Color;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * 首页：服务器信息卡、负荷卡、部署引导、启停按钮行。
 *
 * <p>从 MainActivity 整块搬出来的（只搬不改）。
 */
final class HomePage {

    LinearLayout metricCell(int icon, String label) {
        LinearLayout cell = MinecraftUi.slot(a);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cell.setLayoutParams(lp);
        cell.setPadding(a.dp(9), a.dp(8), a.dp(9), a.dp(9));

        LinearLayout head = new LinearLayout(a);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        MinecraftUi.PixelIconView ic = new MinecraftUi.PixelIconView(a);
        ic.set(icon, MinecraftUi.MINIMAL ? MinecraftUi.PANEL_MUTED : 0xFF2F4F1F);
        LinearLayout.LayoutParams iclp = new LinearLayout.LayoutParams(a.dp(13), a.dp(13));
        iclp.rightMargin = a.dp(6);
        head.addView(ic, iclp);
        TextView lab = MinecraftUi.text(a, label, 10, MinecraftUi.PANEL_MUTED, true);
        head.addView(lab);
        cell.addView(head);

        TextView val = MinecraftUi.text(a, "--", 21, 0xFF111111, true);
        val.setPadding(0, a.dp(4), 0, 0);
        cell.addView(val);
        cell.setTag(val);
        return cell;
    }

    private final MainActivity a;

    HomePage(MainActivity a) {
        this.a = a;
    }

    View buildHome() {
        ScrollView scroll = new ScrollView(a);
        scroll.setFillViewport(false);
        scroll.setClipToPadding(false);

        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(0, 0, 0, a.dp(6));
        a.homeCol = col;
        scroll.addView(col, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 服务器信息
        LinearLayout info = MinecraftUi.panel(a, "服务器信息");
        a.addPanel(col, info);

        a.serverTypeValue = a.addInfoRow(info, I18n.t("服务器类型"), "Minecraft BDS");
        a.serverVersionValue = a.addInfoRow(info, I18n.t("服务端版本"), "--");
        a.gameVersionValue = a.addInfoRow(info, I18n.t("游戏版本"), "--");
        a.ipValue = a.addInfoRow(info, I18n.t("IP 地址"), "--");
        a.worldValue = a.addInfoRow(info, I18n.t("端口 / 世界"), a.port + " · " + a.worldName);
        a.onlineModeValue = a.addInfoRow(info, I18n.t("在线模式"), "--");
        a.uptimeValue = a.addInfoRow(info, I18n.t("运行时长"), I18n.t("未运行"));

        LinearLayout statusRow = new LinearLayout(a);
        statusRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams srLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        srLp.topMargin = a.dp(7);
        info.addView(statusRow, srLp);

        LinearLayout stateBox = MinecraftUi.slot(a);
        stateBox.setPadding(a.dp(10), a.dp(8), a.dp(10), a.dp(10));
        TextView stateLabel = MinecraftUi.text(a, "运行状态", 10, MinecraftUi.PANEL_MUTED, true);
        stateBox.addView(stateLabel);
        a.runStateValue = MinecraftUi.text(a, "关闭", 23, MinecraftUi.RED, true);
        stateBox.addView(a.runStateValue);
        statusRow.addView(stateBox, weightParams(1, 0, 0, 4));

        LinearLayout playerBox = MinecraftUi.slot(a);
        playerBox.setPadding(a.dp(10), a.dp(8), a.dp(10), a.dp(10));
        TextView playerLabel = MinecraftUi.text(a, "玩家在线", 10, MinecraftUi.PANEL_MUTED, true);
        playerBox.addView(playerLabel);
        a.playersValue = MinecraftUi.text(a, "--/--", 23, MinecraftUi.GREEN, true);
        playerBox.addView(a.playersValue);
        statusRow.addView(playerBox, weightParams(1, 4, 0, 0));

        // 服务器负荷
        LinearLayout load = MinecraftUi.panel(a, "服务器负荷");
        a.addPanel(col, load);

        LinearLayout row1 = new LinearLayout(a);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams r1lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        r1lp.topMargin = a.dp(2);
        load.addView(row1, r1lp);

        LinearLayout cpuCell = metricCell(MinecraftUi.PixelIconView.CPU, I18n.t("设备 CPU"));
        a.cpuValue = (TextView) cpuCell.getTag();
        a.cpuBar = new MinecraftUi.SegmentBar(a);
        LinearLayout.LayoutParams cblp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, a.dp(9));
        cblp.topMargin = a.dp(7);
        cpuCell.addView(a.cpuBar, cblp);
        row1.addView(cpuCell, metricParams(1, 0, 0, 4));

        LinearLayout memCell = metricCell(MinecraftUi.PixelIconView.MEM, I18n.t("设备内存"));
        a.memValue = (TextView) memCell.getTag();
        a.memBar = new MinecraftUi.SegmentBar(a);
        LinearLayout.LayoutParams mblp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, a.dp(9));
        mblp.topMargin = a.dp(7);
        memCell.addView(a.memBar, mblp);
        row1.addView(memCell, metricParams(1, 4, 0, 0));

        LinearLayout row2 = new LinearLayout(a);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams r2lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        r2lp.topMargin = a.dp(7);
        load.addView(row2, r2lp);

        LinearLayout netCell = metricCell(MinecraftUi.PixelIconView.NET, I18n.t("网络吞吐"));
        a.netValue = (TextView) netCell.getTag();
        a.netValue.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        a.netValue.setSingleLine(true);
        a.netValue.setEllipsize(TextUtils.TruncateAt.END);
        row2.addView(netCell, metricParams(1, 0, 0, 4));

        LinearLayout tpsCell = metricCell(MinecraftUi.PixelIconView.TPS, I18n.t("服务器 TPS"));
        a.tpsValue = (TextView) tpsCell.getTag();
        a.tpsBar = new MinecraftUi.SegmentBar(a);
        LinearLayout.LayoutParams tblp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, a.dp(9));
        tblp.topMargin = a.dp(7);
        tpsCell.addView(a.tpsBar, tblp);
        row2.addView(tpsCell, metricParams(1, 4, 0, 0));

        // 启动 / 停止 / 重启
        LinearLayout buttons = new LinearLayout(a);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = a.dp(10);
        col.addView(buttons, blp);

        a.startBtn = new MinecraftUi.McButton(a, "启动");
        a.stopBtn = new MinecraftUi.McButton(a, "停止");
        a.restartBtn = new MinecraftUi.McButton(a, "重启");
        if (MinecraftUi.MINIMAL) {
            ((MinecraftUi.McButton) a.startBtn).setPrimaryStyle();
            a.stopBtn.setTextColor(MinecraftUi.PANEL_TEXT);
            a.restartBtn.setTextColor(MinecraftUi.PANEL_TEXT);
        } else if (MinecraftUi.ORE) {
            ((MinecraftUi.McButton) a.startBtn).setPrimaryStyle();
        } else {
            a.startBtn.setTextColor(0xFFE8FFE0);
            a.stopBtn.setTextColor(0xFFFFE0E0);
            a.restartBtn.setTextColor(Color.WHITE);
        }

        buttons.addView(a.startBtn, a.buttonParams(0, 4));
        buttons.addView(a.stopBtn, a.buttonParams(4, 4));
        buttons.addView(a.restartBtn, a.buttonParams(4, 0));

        a.startBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { a.startServer(); }
        });
        a.stopBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { a.stopServer(); }
        });
        a.restartBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { a.restartServer(); }
        });

        Button manageBtn = new MinecraftUi.McButton(a, "服务器管理");
        LinearLayout.LayoutParams manageLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, a.dp(46));
        manageLp.topMargin = a.dp(8);
        col.addView(manageBtn, manageLp);
        manageBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { a.showManagePage(); }
        });

        a.shizukuNote = MinecraftUi.text(a, "Shizuku 检查中…", 9, 0xFFD8C7AE, false);
        a.shizukuNote.setPadding(0, a.dp(7), 0, 0);
        col.addView(a.shizukuNote);

        a.homeDeployGuide = MinecraftUi.panel(a, "开始部署");
        a.homeGuideText = MinecraftUi.text(a,
                I18n.t("还没有部署服务器。\n\n")
                        + I18n.t("1. 先部署运行环境（Box64 + Ubuntu）\n")
                        + I18n.t("2. 再部署服务端（BDS）\n")
                        + I18n.t("3. 回到首页启动服务器\n\n")
                        + I18n.t("运行服务端需要 Shizuku；首次使用请看权限管理里的启动指引。"),
                10, MinecraftUi.PANEL_TEXT, false);
        a.homeDeployGuide.addView(a.homeGuideText);

        a.homeGuideRuntimeBtn = new MinecraftUi.McButton(a, "去部署运行环境");
        LinearLayout.LayoutParams grlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, a.dp(46));
        grlp.topMargin = a.dp(8);
        a.homeDeployGuide.addView(a.homeGuideRuntimeBtn, grlp);
        a.homeGuideRuntimeBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                a.showManagePage();
                a.openManageSection(1);
            }
        });

        a.homeGuideServerBtn = new MinecraftUi.McButton(a, "去部署服务端");
        LinearLayout.LayoutParams gslp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, a.dp(46));
        gslp.topMargin = a.dp(5);
        a.homeDeployGuide.addView(a.homeGuideServerBtn, gslp);
        a.homeGuideServerBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (!a.canRuntime || !a.homeGuideServerBtn.isEnabled()) {
                    a.toast(I18n.t("请先部署运行环境"));
                    return;
                }
                a.showManagePage();
                a.openManageSection(0);
            }
        });

        col.addView(a.homeDeployGuide, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        for (int i = 0; i < col.getChildCount() - 1; i++) {
            col.getChildAt(i).setVisibility(View.GONE);
        }
        refreshHomeDeployState();

        return scroll;
    }

    void refreshHomeDeployState() {
        if (a.homeCol == null || a.homeDeployGuide == null) return;
        a.io.execute(new Runnable() {
            @Override
            public void run() {
                boolean rt = false, srv = false, ld = false;
                DeployManager.Status serverStatus = null;
                try {
                    rt = DeployManager.detect(a, DeployManager.TYPE_RUNTIME).installed;
                } catch (Throwable ignored) {
                }
                try {
                    serverStatus = DeployManager.detect(a, DeployManager.TYPE_SERVER);
                    srv = serverStatus.installed;
                } catch (Throwable ignored) {
                }
                final boolean hasRuntime = rt;
                final boolean hasServer = srv;
                final DeployManager.Status st = serverStatus;
                a.runOnUiThread(new Runnable() {
                    @Override public void run() {
                        a.canRuntime = hasRuntime;
                        a.canServer = hasServer;
                        a.gatingLoaded = true;
                        a.applyManageGating();
                        int count = a.homeCol.getChildCount();
                        for (int i = 0; i < count; i++) {
                            View v = a.homeCol.getChildAt(i);
                            if (v == a.homeDeployGuide) {
                                v.setVisibility(hasServer ? View.GONE : View.VISIBLE);
                            } else {
                                v.setVisibility(hasServer ? View.VISIBLE : View.GONE);
                            }
                        }
                        if (hasServer) {
                            if (st != null) {
                                if (a.serverTypeValue != null) a.serverTypeValue.setText("Minecraft BDS");
                                if (a.serverVersionValue != null) a.serverVersionValue.setText(st.version);
                                if (a.gameVersionValue != null
                                        && (!a.serverReady || a.liveGameVersion.isEmpty())) {
                                    a.gameVersionValue.setText(a.baseGameVersion(st.version));
                                }
                            }
                            return;
                        }
                        if (a.serverVersionValue != null) a.serverVersionValue.setText("--");
                        if (a.gameVersionValue != null) a.gameVersionValue.setText("--");
                        if (!ShizukuGate.isRunning()) {
                            a.homeGuideText.setText(I18n.t("还没有检测到 Shizuku，无法检测本地部署。\n\n")
                                    + I18n.t("启动 Shizuku 后，这里会显示运行环境和部署指引。"));
                            a.homeGuideRuntimeBtn.setText(I18n.t("去部署运行环境"));
                            a.homeGuideRuntimeBtn.setEnabled(true);
                            a.homeGuideServerBtn.setEnabled(false);
                            return;
                        }
                        if (hasRuntime) {
                            a.homeGuideText.setText(I18n.t("运行环境已部署完成。\n\n")
                                    + I18n.t("下一步：部署服务端（BDS）\n")
                                    + I18n.t("部署完成后回到首页启动服务器。"));
                            a.homeGuideRuntimeBtn.setText(I18n.t("运行环境已部署 ✓"));
                            a.homeGuideRuntimeBtn.setEnabled(false);
                            a.homeGuideRuntimeBtn.setAlpha(0.6f);
                            a.homeGuideServerBtn.setText(I18n.t("去部署服务端"));
                            a.homeGuideServerBtn.setEnabled(true);
                            a.homeGuideServerBtn.setAlpha(1f);
                        } else {
                            a.homeGuideText.setText(I18n.t("还没有部署运行环境。\n\n")
                                    + I18n.t("1. 先部署运行环境（Box64 + Ubuntu）\n")
                                    + I18n.t("2. 再部署服务端（BDS）\n")
                                    + I18n.t("3. 回到首页启动服务器\n\n")
                                    + I18n.t("运行服务端需要 Shizuku；首次使用请看权限管理里的启动指引。"));
                            a.homeGuideRuntimeBtn.setText(I18n.t("去部署运行环境"));
                            a.homeGuideRuntimeBtn.setEnabled(true);
                            a.homeGuideRuntimeBtn.setAlpha(1f);
                            a.homeGuideServerBtn.setText(I18n.t("请先部署运行环境"));
                            a.homeGuideServerBtn.setEnabled(false);
                            a.homeGuideServerBtn.setAlpha(0.5f);
                        }
                    }
                });
            }
        });
    }

    LinearLayout.LayoutParams metricParams(float weight, int left, int top, int right) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, a.dp(86), weight);
        lp.setMargins(a.dp(left), a.dp(top), a.dp(right), 0);
        return lp;
    }

    LinearLayout.LayoutParams weightParams(float weight, int left, int top, int right) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, weight);
        lp.setMargins(a.dp(left), a.dp(top), a.dp(right), 0);
        return lp;
    }
}
