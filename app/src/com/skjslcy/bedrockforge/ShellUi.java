package com.skjslcy.bedrockforge;

import android.graphics.Color;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * 应用外壳：顶栏（品牌 / 状态灯 / 返回）与底部热栏。
 *
 * <p>从 MainActivity 整块搬出来的（只搬不改）。
 */
final class ShellUi {

    private final MainActivity a;

    ShellUi(MainActivity a) {
        this.a = a;
    }

    View buildHeader() {
        LinearLayout header = new LinearLayout(a);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.BOTTOM);

        if (MinecraftUi.LIQUID) {
            LinearLayout wrap = new LinearLayout(a);
            wrap.setOrientation(LinearLayout.VERTICAL);
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(a.dp(22), a.dp(14), a.dp(22), a.dp(14));
            android.graphics.drawable.GradientDrawable g =
                    new android.graphics.drawable.GradientDrawable(
                            android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                            new int[]{0x33FFFFFF, 0x14FFFFFF});
            g.setCornerRadius(a.dp(28));
            g.setStroke(a.dp(1), 0x66FFFFFF);
            row.setBackground(g);
            TextView brand = new TextView(a);
            brand.setText(I18n.t("基岩工坊"));
            brand.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 24);
            brand.setTextColor(0xFFFFFFFF);
            brand.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            row.addView(brand, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView status = new TextView(a);
            status.setText(I18n.t("● 已停止"));
            status.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14);
            status.setTextColor(0xFFFFB4AA);
            row.addView(status);
            wrap.addView(row, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return wrap;
        }

        if (MinecraftUi.ORE) {
            LinearLayout oreBar = new LinearLayout(a);
            oreBar.setOrientation(LinearLayout.VERTICAL);
            android.widget.FrameLayout row = new android.widget.FrameLayout(a);
            android.graphics.drawable.GradientDrawable bodyBg =
                    new android.graphics.drawable.GradientDrawable(
                            android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                            new int[]{0xFFF2F2F2, 0xFFE5E5E5});
            row.setBackground(bodyBg);
            row.setPadding(a.dp(20), a.dp(2), a.dp(20), a.dp(2));

            TextView brand = new TextView(a);
            brand.setText(I18n.t("基岩工坊"));
            brand.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 16);
            brand.setTextColor(0xFF1B1B1B);
            brand.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            android.widget.FrameLayout.LayoutParams brandLp =
                    new android.widget.FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            brandLp.gravity = Gravity.CENTER;
            row.addView(brand, brandLp);

            TextView back = new TextView(a);
            back.setText("‹");
            back.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 22);
            back.setTextColor(0xFF1B1B1B);
            back.setGravity(Gravity.CENTER);
            back.setPadding(a.dp(8), 0, a.dp(14), 0);
            android.widget.FrameLayout.LayoutParams backLp =
                    new android.widget.FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT);
            backLp.gravity = Gravity.START | Gravity.CENTER_VERTICAL;
            row.addView(back, backLp);
            back.setVisibility(View.GONE);
            back.setOnClickListener(v -> {
                if (a.subPageBack != null) {
                    Runnable r = a.subPageBack;
                    a.subPageBack = null;
                    r.run();
                    return;
                }
                if (a.settingsPage != null && a.settingsPage.getVisibility() == View.VISIBLE) {
                    a.showPage(3);
                } else if (a.managePage != null && a.managePage.getVisibility() == View.VISIBLE) {
                    if (a.manageSectionOpen) a.showManageList(); else a.showPage(0);
                }
            });
            a.oreBack = back;

            oreBar.addView(row, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, a.dp(36)));
            View lipTop = new View(a);
            lipTop.setBackgroundColor(0xFFDEDEDE);
            oreBar.addView(lipTop, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, a.dp(1)));
            View lip = new View(a);
            lip.setBackgroundColor(0xFFC6C6C6);
            oreBar.addView(lip, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, a.dp(2)));
            View lipBottom = new View(a);
            lipBottom.setBackgroundColor(0xFF9E9E9E);
            oreBar.addView(lipBottom, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, a.dp(1)));
            return oreBar;
        }

        LinearLayout left = new LinearLayout(a);
        left.setOrientation(LinearLayout.VERTICAL);
        header.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (MinecraftUi.MINIMAL) {
            TextView title = new TextView(a);
            title.setText(I18n.t("基岩工坊"));
            title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 30);
            title.setTextColor(MinecraftUi.PANEL_TEXT);
            title.setTypeface(android.graphics.Typeface.create("serif",
                    android.graphics.Typeface.BOLD));
            title.setLetterSpacing(0.08f);
            title.setIncludeFontPadding(false);
            left.addView(title);
            TextView mtag = MinecraftUi.text(a, "BEDROCK FORGE", 8,
                    MinecraftUi.PANEL_MUTED, true);
            mtag.setLetterSpacing(0.28f);
            mtag.setPadding(0, a.dp(4), 0, 0);
            left.addView(mtag);

            LinearLayout mlamp = new LinearLayout(a);
            mlamp.setOrientation(LinearLayout.HORIZONTAL);
            mlamp.setGravity(Gravity.CENTER_VERTICAL);
            mlamp.setPadding(a.dp(12), a.dp(7), a.dp(14), a.dp(7));
            android.graphics.drawable.GradientDrawable g =
                    new android.graphics.drawable.GradientDrawable();
            g.setColor(MinecraftUi.PANEL);
            g.setCornerRadius(a.dp(999));
            g.setStroke(a.dp(1), MinecraftUi.BORDER);
            mlamp.setBackground(g);
            a.lampDot = new View(a);
            a.lampDot.setBackgroundColor(MinecraftUi.RED);
            LinearLayout.LayoutParams mdot = new LinearLayout.LayoutParams(a.dp(9), a.dp(9));
            mdot.rightMargin = a.dp(7);
            mlamp.addView(a.lampDot, mdot);
            a.lampText = MinecraftUi.text(a, "已停止", 11, MinecraftUi.RED, true);
            mlamp.addView(a.lampText);
            header.addView(mlamp, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return header;
        }

        PixelLogoView logo = new PixelLogoView(a);
        logo.setPadding(0, 0, 0, a.dp(2));
        left.addView(logo);

        TextView tag = MinecraftUi.text(a, "BEDROCK FORGE", 8, 0xFFD8C7AE, true);
        tag.setLetterSpacing(0.28f);
        tag.setShadowLayer(a.dp(1.5f), a.dp(1.5f), 0, 0xFF1A1A1A);
        tag.setPadding(0, a.dp(4), 0, 0);
        left.addView(tag);

        LinearLayout lamp = new LinearLayout(a);
        lamp.setOrientation(LinearLayout.HORIZONTAL);
        lamp.setGravity(Gravity.CENTER_VERTICAL);
        lamp.setPadding(a.dp(9), a.dp(6), a.dp(10), a.dp(6));
        lamp.setBackground(new MinecraftUi.BevelDrawable(0xFF2A1D13, 0xFF120D08,
                0xFF4C3827, 0xFF0B0805, a.dp(2), a.dp(2)));

        a.lampDot = new View(a);
        a.lampDot.setBackgroundColor(MinecraftUi.RED);
        LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(a.dp(9), a.dp(9));
        dotLp.rightMargin = a.dp(6);
        lamp.addView(a.lampDot, dotLp);

        a.lampText = MinecraftUi.text(a, "已停止", 11, MinecraftUi.RED, true);
        a.lampText.setShadowLayer(a.dp(1.5f), a.dp(1.5f), 0, 0xFF000000);
        lamp.addView(a.lampText);

        header.addView(lamp, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return header;
    }

    View buildHotbar() {
        LinearLayout bar = new LinearLayout(a);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setBackground(MinecraftUi.hotbarDrawable(a));
        bar.setPadding(a.dp(5), a.dp(5), a.dp(5), a.dp(5));

        String[] labels = {"首页", "控制台", "AI", "设置"};
        int[] icons = {MinecraftUi.PixelIconView.HOME, MinecraftUi.PixelIconView.CONSOLE,
                MinecraftUi.PixelIconView.AI, MinecraftUi.PixelIconView.SETTINGS};

        for (int i = 0; i < 4; i++) {
            final int index = i;
            LinearLayout slot = new LinearLayout(a);
            slot.setOrientation(LinearLayout.VERTICAL);
            slot.setGravity(Gravity.CENTER);
            slot.setPadding(a.dp(3), a.dp(6), a.dp(3), a.dp(5));
            slot.setBackground(MinecraftUi.hotbarSlotDrawable(a, i == 0));

            MinecraftUi.PixelIconView icon = new MinecraftUi.PixelIconView(a);
            if (MinecraftUi.MINIMAL || MinecraftUi.ORE || MinecraftUi.LIQUID) {
                icon.set(icons[i], i == 0 ? 0xFFFFFFFF : MinecraftUi.MUTED);
            } else {
                icon.set(icons[i], i == 0 ? MinecraftUi.GREEN_BRIGHT : 0xFFCBBBA4);
            }
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(a.dp(23), a.dp(23));
            slot.addView(icon, ilp);

            TextView label = MinecraftUi.text(a, labels[i], 9,
                    i == 0 ? ((MinecraftUi.MINIMAL || MinecraftUi.ORE || MinecraftUi.LIQUID) ? 0xFFFFFFFF : 0xFFEAFFDF)
                            : ((MinecraftUi.MINIMAL || MinecraftUi.ORE || MinecraftUi.LIQUID) ? MinecraftUi.MUTED : 0xFFCBBBA4), true);
            label.setGravity(Gravity.CENTER);
            label.setPadding(0, a.dp(4), 0, 0);
            slot.addView(label);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(a.dp(3), 0, a.dp(3), 0);
            bar.addView(slot, lp);

            a.navSlots[i] = slot;
            a.navIcons[i] = icon;
            a.navLabels[i] = label;

            slot.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { a.showPage(index); }
            });
        }
        return bar;
    }
}
