// 组件 #043「拉伸分页」的底部栏移植版 · MIT License (c) 2026 Seokwoooo · https://lucianlabs.dev/uxui-prompt/#043
package com.skjslcy.bedrockforge;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.LinearLayout;

/**
 * 简约主题的底部栏：选中态不是每个格子各自上色，而是一颗会「拉长再追上」的胶囊。
 *
 * <p>横向移动时领先的那条边快速到位（320 ms，ease），身后那条边慢一点收拢
 * （550 ms，spring，晚 80 ms 出发），于是跳跃越远、拉伸越长。
 * 减弱动画或非简约主题下直接跳到目标位置。
 */
final class HotbarPillBar extends LinearLayout {

    /** 领先边：320 ms，cubic-bezier(.2,.8,.2,1)。 */
    private static final int LEAD_MS = 320;
    /** 跟随边：550 ms，cubic-bezier(.34,1.45,.64,1)，晚 80 ms。 */
    private static final int TRAIL_MS = 550;
    private static final int TRAIL_DELAY_MS = 80;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final float radius;
    private final android.view.animation.Interpolator ease =
            new PathInterpolator(0.2f, 0.8f, 0.2f, 1f);
    private final android.view.animation.Interpolator spring =
            new PathInterpolator(0.34f, 1.45f, 0.64f, 1f);

    private float left;
    private float right;
    private float top;
    private float bottom;
    private int targetLeft;
    private int targetRight;
    private int targetTop;
    private int targetBottom;
    private boolean hasTarget;
    private android.animation.ValueAnimator leadAnim;
    private android.animation.ValueAnimator trailAnim;

    HotbarPillBar(Context c, int color, float radiusPx) {
        super(c);
        setOrientation(HORIZONTAL);
        setWillNotDraw(false);
        paint.setColor(color);
        radius = radiusPx;
    }

    /** 直接把胶囊放到某个格子上（首次布局、非简约主题、减弱动画）。 */
    void jumpTo(View slot) {
        if (slot == null) {
            return;
        }
        targetLeft = slot.getLeft();
        targetRight = slot.getRight();
        targetTop = slot.getTop();
        targetBottom = slot.getBottom();
        hasTarget = true;
        if (getWidth() == 0) {
            return;   // 还没量过，等 onLayout
        }
        cancel();
        left = targetLeft;
        right = targetRight;
        top = targetTop;
        bottom = targetBottom;
        invalidate();
    }

    /** 拉长着移动到某个格子；方向按当前中心与新中心的相对位置判断。 */
    void animateTo(View slot, boolean reduced) {
        if (slot == null) {
            return;
        }
        if (reduced || getWidth() == 0) {
            jumpTo(slot);
            return;
        }
        final int nl = slot.getLeft();
        final int nr = slot.getRight();
        targetLeft = nl;
        targetRight = nr;
        targetTop = slot.getTop();
        targetBottom = slot.getBottom();
        hasTarget = true;
        if (right <= left) {
            jumpTo(slot);
            return;
        }
        cancel();
        float oldCenter = (left + right) / 2f;
        float newCenter = (nl + nr) / 2f;
        top = targetTop;
        bottom = targetBottom;
        if (newCenter >= oldCenter) {
            // 向右：右边缘领先，左边缘滞后
            trailAnim = animateEdge(left, nl, true, true);
            leadAnim = animateEdge(right, nr, false, false);
        } else {
            trailAnim = animateEdge(right, nr, true, false);
            leadAnim = animateEdge(left, nl, false, true);
        }
    }

    private android.animation.ValueAnimator animateEdge(float from, float to,
                                                        boolean trailing, final boolean leftEdge) {
        android.animation.ValueAnimator a = android.animation.ValueAnimator.ofFloat(from, to);
        a.setDuration(trailing ? TRAIL_MS : LEAD_MS);
        a.setStartDelay(trailing ? TRAIL_DELAY_MS : 0);
        a.setInterpolator(trailing ? spring : ease);
        a.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(android.animation.ValueAnimator v) {
                float value = (Float) v.getAnimatedValue();
                if (leftEdge) {
                    left = value;
                } else {
                    right = value;
                }
                invalidate();
            }
        });
        a.start();
        return a;
    }

    private void cancel() {
        if (leadAnim != null) {
            leadAnim.cancel();
            leadAnim = null;
        }
        if (trailAnim != null) {
            trailAnim.cancel();
            trailAnim = null;
        }
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        if (hasTarget && right - left <= 0) {
            left = targetLeft;
            right = targetRight;
            top = targetTop;
            bottom = targetBottom;
            invalidate();
        }
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        if (right - left > 0 && bottom - top > 0) {
            rect.set(left, top, right, bottom);
            canvas.drawRoundRect(rect, radius, radius, paint);
        }
        super.dispatchDraw(canvas);
    }
}
