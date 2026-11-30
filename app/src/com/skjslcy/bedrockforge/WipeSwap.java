// 组件「覆盖擦拭」的苔石主题移植版 · MIT License (c) 2026 Seokwoooo · https://lucianlabs.dev/uxui-prompt/
package com.skjslcy.bedrockforge;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;
import android.view.animation.LinearInterpolator;
import android.view.animation.PathInterpolator;

/**
 * 苔石主题的「覆盖擦拭」换页。
 *
 * <p>一块纯色面板横扫而过：先把整页盖住，盖满的一瞬间换页，再从另一侧扫出去露出新页面。
 * 只平移、不改变面板尺寸；盖满的时间很短（50 ms），两段扫描都带柔和的加减速。
 * 减弱动画时退化为快速淡出。单块面板（示例里「两块叠置面板」是关闭的）。
 */
final class WipeSwap extends View {

    interface Swap {
        void apply();
    }

    /** 面板颜色：青绿色。 */
    static final int PANEL_COLOR = 0xFF0F7B74;
    /** 速度：正常 —— 每段 280 ms，盖满停留 50 ms。 */
    private static final int SWEEP_MS = 280;
    private static final int HOLD_MS = 50;
    /** 减弱动画：150 ms 淡出。 */
    private static final int FADE_MS = 150;

    private final Paint paint = new Paint();
    /** -1 = 完全在左侧外，0 = 盖满，+1 = 完全在右侧外。 */
    private float offset = -1f;
    /** +1 从左到右，-1 从右到左。 */
    private int dir = 1;
    private boolean busy;
    private ValueAnimator anim;

    WipeSwap(Context c) {
        super(c);
        paint.setColor(PANEL_COLOR);
        paint.setAntiAlias(false);
        setWillNotDraw(false);
        setClickable(false);
        setFocusable(false);
        // INVISIBLE 而不是 GONE：GONE 不参与布局，getWidth() 会是 0
        setVisibility(INVISIBLE);
    }

    boolean busy() {
        return busy;
    }

    /** @param direction +1 从左到右，-1 从右到左 */
    void play(int direction, final Swap swap) {
        if (busy || getWidth() <= 0 || getHeight() <= 0) {
            swap.apply();
            return;
        }
        busy = true;
        dir = direction >= 0 ? 1 : -1;
        bringToFront();
        offset = -dir;
        setAlpha(1f);
        setVisibility(VISIBLE);
        invalidate();
        sweep(offset, 0f, new Runnable() {
            @Override public void run() {
                swap.apply();
                postDelayed(new Runnable() {
                    @Override public void run() {
                        sweep(0f, dir, new Runnable() {
                            @Override public void run() { finish(); }
                        });
                    }
                }, HOLD_MS);
            }
        });
    }

    /** 减弱动画：不扫，直接把新页面淡出来。 */
    void playFade(final Swap swap) {
        if (busy || getWidth() <= 0 || getHeight() <= 0) {
            swap.apply();
            return;
        }
        busy = true;
        bringToFront();
        offset = 0f;
        setAlpha(1f);
        setVisibility(VISIBLE);
        invalidate();
        swap.apply();
        ValueAnimator a = ValueAnimator.ofFloat(1f, 0f);
        a.setDuration(FADE_MS);
        a.setInterpolator(new LinearInterpolator());
        a.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator v) {
                setAlpha((Float) v.getAnimatedValue());
            }
        });
        a.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator animation) {
                setAlpha(1f);
                finish();
            }
        });
        a.start();
    }

    private void sweep(float from, float to, final Runnable end) {
        if (anim != null) anim.cancel();
        anim = ValueAnimator.ofFloat(from, to);
        anim.setDuration(SWEEP_MS);
        // 轻柔地开始和停止
        anim.setInterpolator(new PathInterpolator(0.4f, 0f, 0.2f, 1f));
        anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator v) {
                offset = (Float) v.getAnimatedValue();
                invalidate();
            }
        });
        anim.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator animation) {
                if (end != null) end.run();
            }
        });
        anim.start();
    }

    private void finish() {
        setVisibility(INVISIBLE);
        offset = -dir;
        busy = false;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;
        float left = offset * w;
        canvas.drawRect(left, 0f, left + w, h, paint);
    }
}
