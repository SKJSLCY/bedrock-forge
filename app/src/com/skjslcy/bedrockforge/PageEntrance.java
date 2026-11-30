// 组件 #043「拉伸分页」的页面入场移植版 · MIT License (c) 2026 Seokwoooo · https://lucianlabs.dev/uxui-prompt/#043
package com.skjslcy.bedrockforge;

import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;
import android.widget.ScrollView;

/**
 * 简约主题的页面入场：新页面里的卡片按「一格一格跟上」的节奏进来。
 *
 * <p>原组件的图块用 40 ms 一档的错峰、从移动方向偏 26px 缩到原位的弹簧缓动；
 * 这里把图块换成页面里的卡片，参数照搬（错峰 40 ms、第三张起再加 30 ms、
 * 位移 26dp、缩放 .92、时长 474 ms + 166 ms 起跑延迟、cubic-bezier(.34,1.4,.64,1)）。
 */
final class PageEntrance {

    private static final int STAGGER_MS = 40;
    private static final int ROW_BONUS_MS = 30;
    private static final int PRE_DELAY_MS = 166;
    private static final int DURATION_MS = 474;
    private static final int MAX_CHILDREN = 8;

    private PageEntrance() {
    }

    /** @param dir 1 = 向右进、-1 = 向左进 */
    static void run(View page, int dir, boolean reduced) {
        ViewGroup group = contentGroup(page);
        if (group == null) return;
        int count = Math.min(group.getChildCount(), MAX_CHILDREN);
        if (count <= 0) return;
        float shift = dir * dp(group, 26);
        android.view.animation.Interpolator spring =
                new PathInterpolator(0.34f, 1.4f, 0.64f, 1f);
        for (int k = 0; k < count; k++) {
            View v = group.getChildAt(k);
            if (v == null) continue;
            v.animate().cancel();
            if (reduced) {
                v.setAlpha(1f);
                v.setTranslationX(0f);
                v.setScaleX(1f);
                v.setScaleY(1f);
                continue;
            }
            int delay = (dir > 0 ? k % 3 : 2 - k % 3) * STAGGER_MS
                    + (k > 2 ? ROW_BONUS_MS : 0);
            final View target = v;
            final float dx = shift;
            // 原组件里图块是「到点才瞬间换掉、再弹回来」：这里同样到点才隐藏，
            // 否则所有卡片一起先消失 166 ms，整页会闪白一下。
            v.animate()
                    .withStartAction(new Runnable() {
                        @Override public void run() {
                            target.setAlpha(0f);
                            target.setTranslationX(dx);
                            target.setScaleX(0.92f);
                            target.setScaleY(0.92f);
                        }
                    })
                    .alpha(1f)
                    .translationX(0f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setStartDelay(PRE_DELAY_MS + delay)
                    .setDuration(DURATION_MS)
                    .setInterpolator(spring)
                    .start();
        }
    }

    /** 页面本体可能是 ScrollView，卡片在其子 ViewGroup 里。 */
    private static ViewGroup contentGroup(View page) {
        if (page == null) return null;
        if (page instanceof ScrollView) {
            View child = ((ScrollView) page).getChildAt(0);
            return child instanceof ViewGroup ? (ViewGroup) child : null;
        }
        return page instanceof ViewGroup ? (ViewGroup) page : null;
    }

    private static float dp(View v, float value) {
        return value * v.getResources().getDisplayMetrics().density;
    }
}
