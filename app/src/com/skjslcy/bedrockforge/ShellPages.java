package com.skjslcy.bedrockforge;

import android.graphics.Color;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * 服务器管理页外壳、设置页外壳、占位页、底部热栏选中态、管理项准入判定。
 *
 * <p>从 MainActivity 整块搬出来的（只搬不改）。
 */
final class ShellPages {

    private final MainActivity a;

    ShellPages(MainActivity a) {
        this.a = a;
    }

    View buildManagePage() {
        LinearLayout page = new LinearLayout(a);
        page.setOrientation(LinearLayout.VERTICAL);

        LinearLayout header = new LinearLayout(a);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        Button back = new MinecraftUi.McButton(a, "← 返回");
        if (MinecraftUi.ORE) back.setVisibility(View.GONE);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(a.dp(84), a.dp(40));
        header.addView(back, blp);
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (a.subPageBack != null) {
                    Runnable r = a.subPageBack;
                    a.subPageBack = null;
                    r.run();
                    return;
                }
                if (a.manageSectionOpen) {
                    a.showManageList();
                } else {
                    a.showPage(0);
                }
            }
        });

        a.manageTitle = MinecraftUi.text(a, "服务器管理", 18, Color.WHITE, true);
        if (!MinecraftUi.MINIMAL) a.manageTitle.setShadowLayer(a.dp(2), a.dp(2), 0, 0xFF1A1A1A);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.leftMargin = a.dp(12);
        header.addView(a.manageTitle, tlp);
        page.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        a.manageHost = new FrameLayout(a);
        a.manageList = a.buildManageList();
        a.manageHost.addView(a.manageList, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        hlp.topMargin = a.dp(8);
        page.addView(a.manageHost, hlp);
        return page;
    }

    View buildSettingsPage() {
        LinearLayout page = new LinearLayout(a);
        page.setOrientation(LinearLayout.VERTICAL);

        LinearLayout header = new LinearLayout(a);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        Button back = new MinecraftUi.McButton(a, "← 返回");
        if (MinecraftUi.ORE) back.setVisibility(View.GONE);
        header.addView(back, new LinearLayout.LayoutParams(a.dp(84), a.dp(40)));
        back.setOnClickListener(v -> {
            if (a.subPageBack != null) {
                Runnable r = a.subPageBack;
                a.subPageBack = null;
                r.run();
                return;
            }
            a.showPage(3);
        });

        a.settingsTitle = MinecraftUi.text(a, "设置", 18, Color.WHITE, true);
        if (!MinecraftUi.MINIMAL) a.settingsTitle.setShadowLayer(a.dp(2), a.dp(2), 0, 0xFF1A1A1A);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.leftMargin = a.dp(12);
        header.addView(a.settingsTitle, tlp);
        if (MinecraftUi.ORE) {
            header.setVisibility(View.GONE);
        }
        page.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        a.settingsHost = new FrameLayout(a);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        hlp.topMargin = MinecraftUi.ORE ? 0 : a.dp(8);
        page.addView(a.settingsHost, hlp);
        return page;
    }

    View buildPlaceholder(int index) {
        ScrollView scroll = new ScrollView(a);
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(col, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout panel = MinecraftUi.panel(a, MainActivity.MANAGE_LABELS[index]);
        TextView desc = MinecraftUi.text(a, a.MANAGE_DESCS[index], 11, MinecraftUi.PANEL_MUTED, false);
        panel.addView(desc);

        TextView status = MinecraftUi.text(a, "界面占位 · 暂未实装", 15, MinecraftUi.PANEL_TEXT, true);
        status.setPadding(0, a.dp(14), 0, a.dp(10));
        panel.addView(status);

        Button back = new MinecraftUi.McButton(a, "← 返回列表");
        panel.addView(back, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, a.dp(44)));
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { a.showManageList(); }
        });

        col.addView(panel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return scroll;
    }

    void setHotbarActive(int index) {
        for (int i = 0; i < a.navSlots.length; i++) {
            boolean active = i == index;
            a.navSlots[i].setBackground(MinecraftUi.hotbarSlotDrawable(a, active));
            a.navIcons[i].set(i == 0 ? MinecraftUi.PixelIconView.HOME :
                    i == 1 ? MinecraftUi.PixelIconView.CONSOLE :
                    i == 2 ? MinecraftUi.PixelIconView.AI : MinecraftUi.PixelIconView.SETTINGS,
                    (MinecraftUi.MINIMAL || MinecraftUi.ORE)
                            ? (active ? 0xFFFFFFFF : MinecraftUi.MUTED)
                            : (active ? MinecraftUi.GREEN_BRIGHT : 0xFFCBBBA4));
            a.navLabels[i].setTextColor((MinecraftUi.MINIMAL || MinecraftUi.ORE || MinecraftUi.LIQUID)
                    ? (active ? 0xFFFFFFFF : MinecraftUi.MUTED)
                    : (active ? 0xFFEAFFDF : 0xFFCBBBA4));
        }
    }

    void refreshManageGating() {
        if (!a.gatingLoaded) {
            for (int i = 0; i < a.manageButtons.length; i++) {
                if (a.manageButtons[i] == null) continue;
                boolean allowed = i == 1 || i == 8;
                a.manageButtons[i].setEnabled(allowed);
                a.manageButtons[i].setAlpha(allowed ? 1f : 0.45f);
            }
        } else {
            a.applyManageGating();
        }
        a.io.execute(new Runnable() {
            @Override
            public void run() {
                boolean rt = false, srv = false, ld = false;
                try {
                    rt = DeployManager.detect(a, DeployManager.TYPE_RUNTIME).installed;
                } catch (Throwable ignored) {
                }
                try {
                    srv = DeployManager.detect(a, DeployManager.TYPE_SERVER).installed;
                } catch (Throwable ignored) {
                }
                a.canRuntime = rt;
                a.canServer = srv;
                a.runOnUiThread(new Runnable() {
                    @Override public void run() {
                        a.gatingLoaded = true;
                        a.applyManageGating();
                    }
                });
            }
        });
    }

    boolean manageAllowed(int index) {
        if (index == 1) return true;
        if (index == 6) return true;   // 备份：没有服务端时也要能回滚恢复
        if (index == 0) return a.canRuntime;
        if (index == 2) return a.canRuntime && a.canServer;
        return a.canRuntime && a.canServer;
    }

    String manageDeniedReason(int index) {
        if (index == 0) return I18n.t("请先部署运行环境");
        if (index == 2) return I18n.t("请先部署服务端");
        return I18n.t("请先完成运行环境和服务端部署");
    }
}
