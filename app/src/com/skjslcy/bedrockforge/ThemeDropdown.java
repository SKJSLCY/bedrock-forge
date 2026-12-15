package com.skjslcy.bedrockforge;

import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 主题化下拉栏：
 * - 触发器使用当前主题的控件底色与文字色，不随选项变色；右侧箭头开合旋转；
 * - 选项在触发器下方（空间不足时上方）以主题条带展开，逐条错峰滑入，选中项使用主题强调色；
 * - 经典 / 简约浅色 / 简约深色 / Ore / 液态玻璃各有圆角、描边、阴影与动画时长；
 * - 支持触摸、键盘（回车/空格/方向键/Esc）与读屏；遵循系统动画缩放（减弱动态效果时无动画但结果一致）。
 */
final class ThemeDropdown {

    interface OnPick {
        void onPick(int index, String label);
    }

    private static final class Spec {
        int triggerColor;
        int triggerTextColor;
        int optionColor;
        int optionTextColor;
        int selectedColor;
        int selectedTextColor;
        int radiusDp;
        int borderDp;
        int borderColor;
        int selectedBorderColor;
        int shadowDp;
        int shadowColor;
        int scrimColor;
        boolean mono;
        boolean gradient;
        int elevationDp;
        int rowHeightDp;
        int gapDp;
        int maxPopupHeightDp;
        int minPopupWidthDp;
        int openMs;
        int closeMs;
        int staggerMs;
        int openOffsetDp;
        int closeOffsetDp;
        float overshoot;
        float textSizeSp;
        float arrowSizeSp;

        static Spec of(MainActivity host) {
            String style = ThemeManager.style(host);
            boolean dark = ThemeManager.isDark(host);
            Spec s = new Spec();
            if (ThemeManager.ORE.equals(style)) {
                s.triggerColor = MinecraftUi.SLOT;
                s.triggerTextColor = MinecraftUi.PANEL_TEXT;
                s.optionColor = MinecraftUi.SLOT_LIGHT;
                s.optionTextColor = MinecraftUi.PANEL_TEXT;
                s.selectedColor = MinecraftUi.ACCENT;
                s.selectedTextColor = MinecraftUi.ON_ACCENT;
                s.radiusDp = 5;
                s.borderDp = 1;
                s.borderColor = 0xFF1D1D1E;
                s.selectedBorderColor = 0xFFD0D1D5;
                s.shadowDp = 2;
                s.shadowColor = 0xFF1D1D1E;
                s.scrimColor = 0x990B0B0C;
                s.mono = false;
                s.elevationDp = 0;
                s.rowHeightDp = 48;
                s.gapDp = 4;
                s.maxPopupHeightDp = 300;
                s.minPopupWidthDp = 120;
                s.openMs = 180;
                s.closeMs = 130;
                s.staggerMs = 18;
                s.openOffsetDp = 10;
                s.closeOffsetDp = 8;
                s.overshoot = 1.1f;
                s.textSizeSp = 12.5f;
                s.arrowSizeSp = 13;
                return s;
            }
            if (ThemeManager.LIQUID.equals(style)) {
                s.triggerColor = 0x33000000;
                s.triggerTextColor = 0xFFFFFFFF;
                s.optionColor = 0xFF101010;
                s.optionTextColor = 0xFFFFFFFF;
                s.selectedColor = 0xFF6EE7B7;
                s.selectedTextColor = MinecraftUi.ON_ACCENT;
                s.radiusDp = 18;
                s.borderDp = 1;
                s.borderColor = 0x66FFFFFF;
                s.selectedBorderColor = 0xCCFFFFFF;
                s.shadowDp = 0;
                s.scrimColor = 0x80081218;
                s.mono = false;
                s.gradient = true;
                s.elevationDp = 3;
                s.rowHeightDp = 48;
                s.gapDp = 8;
                s.maxPopupHeightDp = 320;
                s.minPopupWidthDp = 132;
                s.openMs = 250;
                s.closeMs = 170;
                s.staggerMs = 24;
                s.openOffsetDp = 14;
                s.closeOffsetDp = 10;
                s.overshoot = 1.08f;
                s.textSizeSp = 13;
                s.arrowSizeSp = 14;
                return s;
            }
            if (ThemeManager.MINIMAL.equals(style)) {
                if (dark) {
                    s.borderColor = 0xFF262626;
                    s.selectedBorderColor = 0xFFA5B4FC;
                    s.scrimColor = 0xB30B0E18;
                } else {
                    s.borderColor = 0xFFE3E0D8;
                    s.selectedBorderColor = 0xFF4338CA;
                    s.scrimColor = 0x66000000;
                }
                s.triggerColor = MinecraftUi.PANEL;
                s.triggerTextColor = MinecraftUi.PANEL_TEXT;
                s.optionColor = dark ? MinecraftUi.SLOT_LIGHT : MinecraftUi.SLOT;
                s.optionTextColor = MinecraftUi.PANEL_TEXT;
                s.selectedColor = MinecraftUi.ACCENT;
                s.selectedTextColor = MinecraftUi.ON_ACCENT;
                s.radiusDp = 14;
                s.borderDp = 1;
                s.shadowDp = 0;
                s.mono = false;
                s.elevationDp = 2;
                s.rowHeightDp = 48;
                s.gapDp = 6;
                s.maxPopupHeightDp = 320;
                s.minPopupWidthDp = 132;
                s.openMs = 220;
                s.closeMs = 150;
                s.staggerMs = 22;
                s.openOffsetDp = 12;
                s.closeOffsetDp = 10;
                s.overshoot = 1.07f;
                s.textSizeSp = 13;
                s.arrowSizeSp = 14;
                return s;
            }
            // classic：像素风硬阴影、直角感、等宽字体
            s.triggerColor = MinecraftUi.SLOT;
            s.triggerTextColor = MinecraftUi.PANEL_TEXT;
            s.optionColor = MinecraftUi.SLOT_LIGHT;
            s.optionTextColor = MinecraftUi.PANEL_TEXT;
            s.selectedColor = MinecraftUi.ACCENT;
            s.selectedTextColor = MinecraftUi.ON_ACCENT;
            s.radiusDp = 3;
            s.borderDp = 2;
            s.borderColor = 0xFF151515;
            s.selectedBorderColor = 0xFFEAFFDF;
            s.shadowDp = 3;
            s.shadowColor = 0xFF151515;
            s.scrimColor = 0x80000000;
            s.mono = true;
            s.elevationDp = 0;
            s.rowHeightDp = 48;
            s.gapDp = 5;
            s.maxPopupHeightDp = 300;
            s.minPopupWidthDp = 120;
            s.openMs = 170;
            s.closeMs = 120;
            s.staggerMs = 18;
            s.openOffsetDp = 10;
            s.closeOffsetDp = 8;
            s.overshoot = 1.15f;
            s.textSizeSp = 12;
            s.arrowSizeSp = 13;
            return s;
        }
    }

    private final MainActivity host;
    private final String fieldLabel;
    private final Spec spec;
    private final List<String> items = new ArrayList<>();
    private final LinearLayout trigger;
    private final TextView valueView;
    private final TextView arrowView;
    private int selected = 0;
    private OnPick onPick;
    private PopupWindow popup;
    private PopupWindow scrimPopup;
    private View scrimView;

    ThemeDropdown(MainActivity host, String fieldLabel, String[] initialItems) {
        this(host, fieldLabel, Arrays.asList(initialItems));
    }

    ThemeDropdown(MainActivity host, String fieldLabel, List<String> initialItems) {
        this.host = host;
        this.fieldLabel = fieldLabel == null ? "" : fieldLabel;
        this.spec = Spec.of(host);
        if (initialItems != null) items.addAll(initialItems);
        if (items.isEmpty()) items.add("");
        this.selected = 0;

        trigger = new TriggerLayout(host);
        trigger.setOrientation(LinearLayout.HORIZONTAL);
        trigger.setGravity(Gravity.CENTER_VERTICAL);
        trigger.setFocusable(true);
        trigger.setClickable(true);
        trigger.setMinimumHeight(dp(46));
        trigger.setPadding(dp(11), 0, dp(8) + dp(spec.shadowDp), 0);
        trigger.setContentDescription(fieldLabel + ": " + currentLabel());
        trigger.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        trigger.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(
                    View host, android.view.accessibility.AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(Button.class.getName());
            }
        });

        valueView = new TextView(host);
        valueView.setSingleLine(true);
        valueView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        valueView.setIncludeFontPadding(false);
        valueView.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        valueView.setTextSize(TypedValue.COMPLEX_UNIT_SP, spec.textSizeSp);
        valueView.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        valueView.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        trigger.addView(valueView);

        arrowView = new TextView(host);
        arrowView.setText("▾");
        arrowView.setIncludeFontPadding(false);
        arrowView.setGravity(Gravity.CENTER);
        arrowView.setTextSize(TypedValue.COMPLEX_UNIT_SP, spec.arrowSizeSp);
        arrowView.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        arrowView.setPadding(dp(4), 0, 0, 0);
        trigger.addView(arrowView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));

        if (spec.mono) {
            valueView.setTypeface(android.graphics.Typeface.MONOSPACE);
            arrowView.setTypeface(android.graphics.Typeface.MONOSPACE);
        }
        if (spec.elevationDp > 0) trigger.setElevation(dp(spec.elevationDp));
        trigger.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (popup != null) closePopup();
                else showPopup();
            }
        });
        trigger.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View v, MotionEvent event) {
                if (animationsEnabled()) {
                    if (event.getAction() == MotionEvent.ACTION_DOWN) {
                        v.animate().scaleX(0.98f).scaleY(0.98f)
                                .setDuration(70).start();
                    } else if (event.getAction() == MotionEvent.ACTION_UP
                            || event.getAction() == MotionEvent.ACTION_CANCEL) {
                        v.animate().scaleX(1f).scaleY(1f)
                                .setDuration(120).start();
                    }
                }
                return false;
            }
        });
        trigger.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) {
            }

            @Override public void onViewDetachedFromWindow(View v) {
                dismissNow();
            }
        });
        applyTriggerFace();
    }

    private final class TriggerLayout extends LinearLayout {
        TriggerLayout(MainActivity c) {
            super(c);
        }

        @Override public boolean onKeyDown(int keyCode, KeyEvent event) {
            if (event.getRepeatCount() == 0
                    && (keyCode == KeyEvent.KEYCODE_ENTER
                    || keyCode == KeyEvent.KEYCODE_DPAD_CENTER
                    || keyCode == KeyEvent.KEYCODE_SPACE
                    || keyCode == KeyEvent.KEYCODE_DPAD_DOWN)) {
                performClick();
                return true;
            }
            return super.onKeyDown(keyCode, event);
        }
    }

    View view() {
        return trigger;
    }

    void setOnPickListener(OnPick listener) {
        onPick = listener;
    }

    int getSelectedIndex() {
        return selected;
    }

    String getSelectedLabel() {
        return currentLabel();
    }

    /** 更新选项（例如玩家列表后台加载完成），保持选中项或回到 0。 */
    void setItems(List<String> newItems, int selectedIndex) {
        dismissNow();
        items.clear();
        if (newItems != null) items.addAll(newItems);
        if (items.isEmpty()) items.add("");
        selected = Math.max(0, Math.min(selectedIndex, items.size() - 1));
        applyTriggerFace();
    }

    void dismissNow() {
        if (popup != null) {
            PopupWindow pw = popup;
            popup = null;
            pw.setOnDismissListener(null);
            try { pw.dismiss(); } catch (Throwable ignored) {
            }
        }
        dismissScrimNow();
        if (arrowView != null) arrowView.setRotation(0f);
    }

    private String currentLabel() {
        if (selected < 0 || selected >= items.size()) return "";
        return items.get(selected) == null ? "" : items.get(selected);
    }

    private void applyTriggerFace() {
        valueView.setText(currentLabel());
        valueView.setTextColor(spec.triggerTextColor);
        arrowView.setTextColor(spec.triggerTextColor);
        trigger.setContentDescription(fieldLabel + ": " + currentLabel());
        trigger.setBackground(faceBackground(spec.triggerColor, false));
    }

    private Drawable faceBackground(final int color, final boolean selected) {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed},
                faceDrawable(color, true, selected));
        states.addState(new int[]{}, faceDrawable(color, false, selected));
        return states;
    }

    private Drawable faceDrawable(int color, boolean pressed, boolean selected) {
        int face = color;
        if (pressed && spec.shadowDp <= 0) {
            face = scaleColor(face, 0.90f);
        }
        int border = Math.max(1, dp(selected ? Math.max(spec.borderDp, 2) : spec.borderDp));
        int stroke = selected ? spec.selectedBorderColor : spec.borderColor;
        if (spec.shadowDp > 0) {
            int off = dp(pressed ? Math.max(1, spec.shadowDp / 2) : spec.shadowDp);
            GradientDrawable shadow = rounded(spec.shadowColor, spec.radiusDp, 0, 0);
            GradientDrawable body = rounded(face, spec.radiusDp, border, stroke);
            LayerDrawable ld = new LayerDrawable(new Drawable[]{shadow, body});
            ld.setLayerInset(1, 0, 0, off, off);
            return ld;
        }
        if (spec.gradient) {
            GradientDrawable g = new GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{scaleColor(face, 1.18f), face});
            g.setCornerRadius(dp(spec.radiusDp));
            g.setStroke(border, stroke);
            return g;
        }
        return rounded(face, spec.radiusDp, border, stroke);
    }

    /** 主题化背景遮罩：整屏可见区域铺一层主题色半透明遮罩，凸显下拉层与下层内容。 */
    private void showScrim(Rect visible) {
        dismissScrimNow();
        final View v = new View(host);
        v.setBackgroundColor(spec.scrimColor);
        v.setClickable(true);
        v.setFocusable(false);
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        v.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View x) {
                if (popup != null) closePopup();
                else dismissScrimNow();
            }
        });
        PopupWindow sp = new PopupWindow(v,
                Math.max(1, visible.width()), Math.max(1, visible.height()), false);
        sp.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        sp.setOutsideTouchable(false);
        sp.setFocusable(false);
        sp.setTouchable(true);
        sp.setAnimationStyle(0);
        sp.showAtLocation(trigger, Gravity.TOP | Gravity.START, visible.left, visible.top);
        scrimPopup = sp;
        scrimView = v;
        if (animationsEnabled()) {
            v.setAlpha(0f);
            v.animate().alpha(1f).setDuration(spec.openMs)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator())
                    .start();
        }
    }

    private void dismissScrimAnimated() {
        final View v = scrimView;
        if (v != null && animationsEnabled()) {
            v.animate().alpha(0f).setDuration(spec.closeMs)
                    .withEndAction(new Runnable() {
                        @Override public void run() { dismissScrimNow(); }
                    }).start();
        } else {
            dismissScrimNow();
        }
    }

    private void dismissScrimNow() {
        PopupWindow sp = scrimPopup;
        scrimPopup = null;
        scrimView = null;
        if (sp != null) {
            try { sp.dismiss(); } catch (Throwable ignored) {
            }
        }
    }

    private GradientDrawable rounded(int color, int radiusDp, int strokeDp, int strokeColor) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        if (strokeDp > 0) g.setStroke(strokeDp, strokeColor);
        return g;
    }

    private int dp(int v) {
        return MinecraftUi.dp(host, v);
    }

    private static int scaleColor(int color, float factor) {
        int a = (color >>> 24) & 0xFF;
        int r = Math.min(255, Math.round(((color >> 16) & 0xFF) * factor));
        int g = Math.min(255, Math.round(((color >> 8) & 0xFF) * factor));
        int b = Math.min(255, Math.round((color & 0xFF) * factor));
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private void showPopup() {
        if (items.isEmpty()) return;
        final int pad = dp(6);
        final LinearLayout list = new LinearLayout(host);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(pad, pad, pad, pad);

        final List<Button> rows = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            final int idx = i;
            final String label = items.get(i) == null ? "" : items.get(i);
            final Button row = new Button(host);
            row.setAllCaps(false);
            row.setSingleLine(true);
            row.setEllipsize(android.text.TextUtils.TruncateAt.END);
            row.setText(selected == i ? label + "  ✓" : label);
            row.setTextSize(TypedValue.COMPLEX_UNIT_SP, spec.textSizeSp);
            row.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            row.setMinHeight(0);
            row.setMinWidth(0);
            row.setPadding(dp(12), 0, dp(12) + dp(spec.shadowDp), 0);
            row.setFocusable(true);
            row.setClickable(true);
            row.setStateListAnimator(null);
            row.setTextColor(selected == i ? spec.selectedTextColor : spec.optionTextColor);
            if (spec.mono) row.setTypeface(android.graphics.Typeface.MONOSPACE);
            row.setContentDescription(label + (selected == i ? " ✓" : ""));
            row.setSelected(selected == i);
            if (spec.elevationDp > 0) row.setElevation(dp(spec.elevationDp));
            row.setBackground(faceBackground(
                    selected == i ? spec.selectedColor : spec.optionColor, selected == i));
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    pick(idx);
                }
            });
            row.setOnTouchListener(new View.OnTouchListener() {
                @Override public boolean onTouch(View v, MotionEvent event) {
                    if (animationsEnabled()) {
                        if (event.getAction() == MotionEvent.ACTION_DOWN) {
                            v.animate().scaleX(0.985f).scaleY(0.985f)
                                    .setDuration(70).start();
                        } else if (event.getAction() == MotionEvent.ACTION_UP
                                || event.getAction() == MotionEvent.ACTION_CANCEL) {
                            v.animate().scaleX(1f).scaleY(1f)
                                    .setDuration(120).start();
                        }
                    }
                    return false;
                }
            });
            row.setOnKeyListener(new View.OnKeyListener() {
                @Override public boolean onKey(View v, int keyCode, KeyEvent event) {
                    if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
                    if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN && idx + 1 < rows.size()) {
                        rows.get(idx + 1).requestFocus();
                        return true;
                    }
                    if (keyCode == KeyEvent.KEYCODE_DPAD_UP && idx > 0) {
                        rows.get(idx - 1).requestFocus();
                        return true;
                    }
                    if (keyCode == KeyEvent.KEYCODE_ESCAPE) {
                        closePopup();
                        return true;
                    }
                    return false;
                }
            });
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(spec.rowHeightDp));
            if (i > 0) rlp.topMargin = dp(spec.gapDp);
            list.addView(row, rlp);
            rows.add(row);
        }

        final ScrollView scroll = new ScrollView(host);
        scroll.setFillViewport(false);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(list);
        scroll.setOnKeyListener(new View.OnKeyListener() {
            @Override public boolean onKey(View v, int keyCode, KeyEvent event) {
                if (event.getAction() == KeyEvent.ACTION_DOWN
                        && keyCode == KeyEvent.KEYCODE_ESCAPE) {
                    closePopup();
                    return true;
                }
                return false;
            }
        });

        int fullHeight = pad * 2
                + items.size() * dp(spec.rowHeightDp)
                + Math.max(0, items.size() - 1) * dp(spec.gapDp);
        Rect visible = new Rect();
        trigger.getWindowVisibleDisplayFrame(visible);
        int[] loc = new int[2];
        trigger.getLocationOnScreen(loc);
        int screenW = host.getResources().getDisplayMetrics().widthPixels;
        int margin = dp(8);
        int below = visible.bottom - (loc[1] + trigger.getHeight());
        int above = loc[1] - visible.top;
        int wanted = Math.min(fullHeight, dp(spec.maxPopupHeightDp));
        boolean showAbove = below < Math.min(wanted, dp(140)) && above > below;
        int space = (showAbove ? above : below) - margin;
        int height = Math.min(wanted, Math.max(dp(96), space));

        int width = Math.min(Math.max(trigger.getWidth(), dp(spec.minPopupWidthDp)),
                screenW - dp(16));
        int xoff = 0;
        if (loc[0] + width > screenW - margin) {
            xoff = screenW - margin - (loc[0] + width);
        }
        if (loc[0] + xoff < margin) xoff = margin - loc[0];

        final PopupWindow pw = new PopupWindow(scroll, width, height, true);
        pw.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        pw.setOutsideTouchable(true);
        pw.setFocusable(true);
        pw.setTouchable(true);
        pw.setAnimationStyle(0);
        pw.setOnDismissListener(new PopupWindow.OnDismissListener() {
            @Override public void onDismiss() {
                if (popup == pw) popup = null;
                dismissScrimNow();
                arrowView.setRotation(0f);
                if (trigger.isAttachedToWindow()) trigger.requestFocus();
            }
        });
        popup = pw;
        int yoff = showAbove ? -(height + dp(6)) : dp(4);
        showScrim(visible);
        pw.showAsDropDown(trigger, xoff, yoff);

        final int focusIdx = Math.max(0, Math.min(selected, rows.size() - 1));
        scroll.post(new Runnable() {
            @Override public void run() {
                if (popup != pw) return;
                if (focusIdx < rows.size()) {
                    View row = rows.get(focusIdx);
                    if (row.getBottom() > scroll.getHeight() - pad) {
                        scroll.scrollTo(0, Math.max(0, row.getTop() - pad));
                    }
                    if (!scroll.isInTouchMode()) row.requestFocus();
                }
            }
        });

        boolean animate = animationsEnabled();
        if (animate) {
            arrowView.animate().rotation(180f)
                    .setDuration(spec.openMs)
                    .setInterpolator(new OvershootInterpolator(spec.overshoot))
                    .start();
            for (int i = 0; i < rows.size(); i++) {
                Button row = rows.get(i);
                row.setAlpha(0f);
                row.setTranslationY(-dp(spec.openOffsetDp));
                row.setScaleX(0.94f);
                int delay = Math.min(i, 8) * spec.staggerMs;
                row.animate().alpha(1f).translationY(0f).scaleX(1f)
                        .setStartDelay(delay)
                        .setDuration(spec.openMs)
                        .setInterpolator(new OvershootInterpolator(spec.overshoot))
                        .start();
            }
        } else {
            arrowView.setRotation(180f);
        }
    }

    private void pick(int index) {
        selected = Math.max(0, Math.min(index, items.size() - 1));
        applyTriggerFace();
        if (onPick != null) onPick.onPick(selected, currentLabel());
        trigger.announceForAccessibility(currentLabel());
        closePopup();
    }

    private void closePopup() {
        final PopupWindow pw = popup;
        if (pw == null) return;
        if (!animationsEnabled()) {
            pw.dismiss();
            dismissScrimNow();
            return;
        }
        View content = pw.getContentView();
        dismissScrimAnimated();
        content.animate().alpha(0f).translationY(-dp(spec.closeOffsetDp))
                .setDuration(spec.closeMs)
                .setInterpolator(new AccelerateInterpolator())
                .withEndAction(new Runnable() {
                    @Override public void run() {
                        if (popup == pw) pw.dismiss();
                    }
                }).start();
    }

    private static boolean animationsEnabled() {
        try {
            return android.animation.ValueAnimator.areAnimatorsEnabled();
        } catch (Throwable ignored) {
            return true;
        }
    }
}
