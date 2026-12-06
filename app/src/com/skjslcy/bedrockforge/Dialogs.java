package com.skjslcy.bedrockforge;

import android.app.Dialog;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * 各类对话框：清除数据两步确认、用户协议、管理选项、权限管理、AI 智能体、设置占位。
 *
 * <p>从 MainActivity 整块搬出来的（只搬不改）。
 */
final class Dialogs {

    private final MainActivity a;

    Dialogs(MainActivity a) {
        this.a = a;
    }

    void showManageDialog() {
        final Dialog dialog = new Dialog(a);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout wrap = new LinearLayout(a);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(a.dp(14), a.dp(14), a.dp(14), a.dp(14));

        LinearLayout panel = MinecraftUi.panel(a, "服务器管理");
        wrap.addView(panel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        boolean running = ServerManager.get().isRunning();
        String state = running ? (a.serverReady ? I18n.t("运行中") : I18n.t("启动中")) : I18n.t("已停止");
        TextView status = MinecraftUi.text(a, I18n.t("状态：") + state, 13, MinecraftUi.PANEL_TEXT, true);
        panel.addView(status);

        String addr = (a.lanIp == null ? "--" : a.lanIp) + ":" + a.port;
        TextView address = MinecraftUi.text(a, I18n.t("地址：") + addr, 12, MinecraftUi.PANEL_MUTED, true);
        address.setPadding(0, a.dp(5), 0, a.dp(8));
        panel.addView(address);

        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        Button start = new MinecraftUi.McButton(a, "启动");
        Button stop = new MinecraftUi.McButton(a, "停止");
        Button restart = new MinecraftUi.McButton(a, "重启");
        if (MinecraftUi.MINIMAL) {
            ((MinecraftUi.McButton) start).setPrimaryStyle();
            stop.setTextColor(MinecraftUi.PANEL_TEXT);
            restart.setTextColor(MinecraftUi.PANEL_TEXT);
        } else if (MinecraftUi.ORE) {
            ((MinecraftUi.McButton) start).setPrimaryStyle();
        } else {
            start.setTextColor(0xFFE8FFE0);
            stop.setTextColor(0xFFFFE0E0);
            restart.setTextColor(Color.WHITE);
        }
        start.setEnabled(!running);
        stop.setEnabled(running);
        restart.setEnabled(running);
        start.setAlpha(start.isEnabled() ? 1f : 0.5f);
        stop.setAlpha(stop.isEnabled() ? 1f : 0.5f);
        restart.setAlpha(restart.isEnabled() ? 1f : 0.5f);
        row.addView(start, a.buttonParams(0, 4));
        row.addView(stop, a.buttonParams(4, 4));
        row.addView(restart, a.buttonParams(4, 0));
        panel.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        start.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dialog.dismiss(); a.startServer(); }
        });
        stop.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dialog.dismiss(); a.stopServer(); }
        });
        restart.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dialog.dismiss(); a.restartServer(); }
        });

        Button close = new MinecraftUi.McButton(a, "关闭");
        LinearLayout.LayoutParams closeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, a.dp(48));
        closeLp.topMargin = a.dp(8);
        panel.addView(close, closeLp);
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dialog.dismiss(); }
        });

        TextView note = MinecraftUi.text(a, "更多管理功能待接入", 9, MinecraftUi.PANEL_MUTED, false);
        note.setPadding(0, a.dp(8), 0, 0);
        panel.addView(note);

        dialog.setContentView(wrap);
        dialog.show();
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int width = (int) (a.getResources().getDisplayMetrics().widthPixels * 0.92f);
            w.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    void showWipeFirst() {
        final Dialog d = new Dialog(a);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout wrap = new LinearLayout(a);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(a.dp(12), a.dp(12), a.dp(12), a.dp(12));
        LinearLayout panel = MinecraftUi.panel(a, "清除所有数据");
        panel.addView(MinecraftUi.text(a,
                I18n.t("将删除本应用产生的全部数据：\n")
                        + I18n.t("· /data/local/tmp/mcbds 下的服务端实例、世界、备份、运行环境\n")
                        + I18n.t("· 应用设置、AI 配置与 API Key、对话记录、日志与缓存\n\n")
                        + I18n.t("服务端会先被停止；清理后需要重新部署运行环境。\n")
                        + I18n.t("此操作不可恢复，请确认已自行保留需要的数据。"),
                9f, MinecraftUi.PANEL_TEXT, false));
        Button next = new MinecraftUi.McButton(a, "继续");
        if (next instanceof MinecraftUi.McButton) ((MinecraftUi.McButton) next).setDangerStyle();
        next.setTextColor(0xFFFFF2F2);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, a.dp(44));
        nlp.topMargin = a.dp(10);
        panel.addView(next, nlp);
        next.setOnClickListener(v -> {
            d.dismiss();
            showWipeSecond();
        });
        Button cancel = new MinecraftUi.McButton(a, "取消");
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, a.dp(42));
        clp.topMargin = a.dp(5);
        panel.addView(cancel, clp);
        cancel.setOnClickListener(v -> d.dismiss());
        wrap.addView(panel);
        d.setContentView(wrap);
        d.show();
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000));
            w.setLayout((int) (a.getResources().getDisplayMetrics().widthPixels * 0.92f),
                    (int) (ViewGroup.LayoutParams.WRAP_CONTENT));
        }
    }

    void showWipeSecond() {
        final Dialog d = new Dialog(a);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout wrap = new LinearLayout(a);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(a.dp(12), a.dp(12), a.dp(12), a.dp(12));
        LinearLayout panel = MinecraftUi.panel(a, "二次确认");
        panel.addView(MinecraftUi.text(a,
                I18n.f("请输入“%s”以确认。", I18n.t("清除")),
                9f, MinecraftUi.PANEL_TEXT, false));
        final EditText input = MinecraftUi.terminalInput(a, I18n.t("清除"));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, a.dp(44));
        ilp.topMargin = a.dp(6);
        panel.addView(input, ilp);
        Button ok = new MinecraftUi.McButton(a, "确认清除");
        if (ok instanceof MinecraftUi.McButton) ((MinecraftUi.McButton) ok).setDangerStyle();
        ok.setTextColor(0xFFFFF2F2);
        LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, a.dp(44));
        olp.topMargin = a.dp(8);
        panel.addView(ok, olp);
        ok.setOnClickListener(v -> {
            if (!I18n.t("清除").equalsIgnoreCase(input.getText().toString().trim())) {
                a.toast(I18n.f("请输入“%s”后重试", I18n.t("清除")));
                return;
            }
            d.dismiss();
            a.performWipe();
        });
        Button cancel = new MinecraftUi.McButton(a, "取消");
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, a.dp(42));
        clp.topMargin = a.dp(5);
        panel.addView(cancel, clp);
        cancel.setOnClickListener(v -> d.dismiss());
        wrap.addView(panel);
        d.setContentView(wrap);
        d.show();
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000));
            w.setLayout((int) (a.getResources().getDisplayMetrics().widthPixels * 0.9f),
                    (int) (ViewGroup.LayoutParams.WRAP_CONTENT));
        }
    }

    void showAgreementDialog() {
        String text = I18n.readAsset(I18n.asset("legal/user_agreement.txt"));
        if (text == null) text = I18n.readAsset("legal/user_agreement.txt");
        if (text == null) text = I18n.t("用户协议读取失败：") + I18n.asset("legal/user_agreement.txt");

        final Dialog d = new Dialog(a);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout wrap = new LinearLayout(a);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(a.dp(12), a.dp(12), a.dp(12), a.dp(8));
        LinearLayout panel = MinecraftUi.panel(a, "用户协议");
        TextView body = MinecraftUi.text(a, text, 8.8f, MinecraftUi.PANEL_TEXT, false);
        body.setTextIsSelectable(true);
        body.setLineSpacing(a.dp(2), 1f);
        body.setPadding(a.dp(2), a.dp(2), a.dp(2), a.dp(2));
        ScrollView sv = new ScrollView(a);
        sv.addView(body);
        panel.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        wrap.addView(panel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        Button close = new MinecraftUi.McButton(a, "关闭");
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, a.dp(44));
        clp.topMargin = a.dp(6);
        wrap.addView(close, clp);
        close.setOnClickListener(v -> d.dismiss());
        d.setContentView(wrap);
        d.show();
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000));
            w.setLayout((int) (a.getResources().getDisplayMetrics().widthPixels * 0.94f),
                    (int) (a.getResources().getDisplayMetrics().heightPixels * 0.85f));
        }
    }

    void showSettingsPlaceholder(String title) {
        final Dialog dialog = new Dialog(a);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout wrap = new LinearLayout(a);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(a.dp(14), a.dp(14), a.dp(14), a.dp(14));

        LinearLayout panel = MinecraftUi.panel(a, title);
        wrap.addView(panel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView desc = MinecraftUi.text(a, "界面占位 · 功能暂未实装", 14,
                MinecraftUi.PANEL_TEXT, true);
        desc.setPadding(0, a.dp(6), 0, a.dp(10));
        panel.addView(desc);

        Button close = new MinecraftUi.McButton(a, "关闭");
        panel.addView(close, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, a.dp(46)));
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dialog.dismiss(); }
        });

        dialog.setContentView(wrap);
        dialog.show();
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int width = (int) (a.getResources().getDisplayMetrics().widthPixels * 0.88f);
            w.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    void showAiAgentDialog() {
        final Dialog dialog = new Dialog(a);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout wrap = new LinearLayout(a);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(a.dp(14), a.dp(14), a.dp(14), a.dp(14));
        ScrollView sv = new ScrollView(a);
        sv.addView(new AiSettingsView(a));
        wrap.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        Button close = new MinecraftUi.McButton(a, "关闭");
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, a.dp(44));
        clp.topMargin = a.dp(6);
        wrap.addView(close, clp);
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dialog.dismiss(); }
        });
        dialog.setContentView(wrap);
        dialog.show();
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000));
            w.setLayout((int) (a.getResources().getDisplayMetrics().widthPixels * 0.94f),
                    (int) (a.getResources().getDisplayMetrics().heightPixels * 0.85f));
        }
    }

    void showPermissionsDialog() {
        final Dialog dialog = new Dialog(a);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout wrap = new LinearLayout(a);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(a.dp(14), a.dp(14), a.dp(14), a.dp(14));

        PermissionView view = new PermissionView(a);
        a.activePermissionView = view;
        wrap.addView(view, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        Button close = new MinecraftUi.McButton(a, "关闭");
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, a.dp(44));
        clp.topMargin = a.dp(6);
        wrap.addView(close, clp);
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dialog.dismiss(); }
        });

        dialog.setContentView(wrap);
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override public void onDismiss(DialogInterface d) { a.activePermissionView = null; }
        });
        dialog.show();
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout((int) (a.getResources().getDisplayMetrics().widthPixels * 0.94f),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }
}
