// 覆盖擦拭的苔石主题版 · MIT License (c) 2026 Seokwoooo · https://lucianlabs.dev/uxui-prompt/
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
 * <p>不是一块纯色板，而是按苔石主题的语言画的一块<b>台阶状方块帘</b>：三条横带各错开一档，
 * 前缘形成阶梯；每条带是「深槽色面 + 深色边框 + 顶部亮线 + 前缘绿条」，和主题里的面板、按钮同一套构造。
 * 横扫时先盖住整页，盖满的一瞬（40 ms）换页，再从对面扫开露出新页面。
 * 面板只平移不缩放；减弱动画时退化为 150 ms 快速淡出。
 */
final class WipeSwap extends View {

    interface Swap {
        void apply();
    }

    /** 速度：正常 —— 每段 260 ms，盖满停留 40 ms。 */
    private static final int SWEEP_MS = 260;
    private static final int HOLD_MS = 40;
    /** 减弱动画：150 ms 淡出。 */
    private static final int FADE_MS = 150;
    /** 台阶：三条横带，每条错开 14dp；前缘绿条 6dp。 */
    private static final int BANDS = 3;
    private static final float STEP_DP = 14f;
    private static final float RIM_DP = 6f;

    private final Paint paint = new Paint();
    private final float border;
    private final float line;
    private final float step;
    private final float rim;
    private final int faceColor;
    private final int topLineColor;
    private final int rimColor;

    /** -1 = 完全在左侧外，0 = 盖满，+1 = 完全在右侧外。 */
    private float offset = -1f;
    /** +1 从左到右，-1 从右到左。 */
    private int dir = 1;
    private boolean busy;
    private ValueAnimator anim;

    WipeSwap(Context c) {
        super(c);
        paint.setAntiAlias(false);
        float den = c.getResources().getDisplayMetrics().density;
        border = Math.max(2f, 1.3f * den);
        line = Math.max(1f, den);
        step = STEP_DP * den;
        rim = RIM_DP * den;
        // 全部取主题里的色：深槽面 + 面板亮线 + 主色绿前缘
        faceColor = MinecraftUi.ORE_SLOT;
        topLineColor = MinecraftUi.ORE_PANEL;
        rimColor = MinecraftUi.ORE_GREEN;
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
        // 苔石主题的手感：起步快、落位果断
        anim.setInterpolator(new PathInterpolator(0.28f, 0f, 0f, 1f));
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
        float base = offset * w;
        float bandH = h / (float) BANDS;
        for (int i = 0; i < BANDS; i++) {
            // 台阶：越靠上的带越朝运动方向探出，形成阶梯状前缘
            float shift = -dir * step * i;
            float l = base + shift;
            float r = l + w;
            float top = i * bandH;
            float bot = top + bandH + 1f;   // 多 1px，避免带与带之间露缝

            // 边框
            paint.setColor(MinecraftUi.ORE_BORDER);
            canvas.drawRect(l, top, r, bot, paint);
            // 面
            paint.setColor(faceColor);
            canvas.drawRect(l + border, top + border, r - border, bot - border, paint);
            // 顶部亮线（同 OreFrame 的画法）
            paint.setColor(topLineColor);
            canvas.drawRect(l + border, top + border, r - border, top + border + line, paint);
            // 前缘绿条：跟着运动方向走
            float rimX = dir > 0 ? (r - border - rim) : (l + border);
            paint.setColor(rimColor);
            canvas.drawRect(rimX, top + border, rimX + rim, bot - border, paint);
            // 绿条与面之间加一道深线，让它读起来像嵌进去的一格
            paint.setColor(MinecraftUi.ORE_BORDER);
            float sepX = dir > 0 ? (rimX - line) : (rimX + rim);
            canvas.drawRect(sepX, top + border, sepX + Math.max(1f, line * 0.5f), bot - border, paint);
        }
    }
}
