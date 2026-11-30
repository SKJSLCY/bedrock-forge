package com.skjslcy.bedrockforge;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.LinearInterpolator;

/**
 * 简约主题的圆形揭示页面过渡。
 *
 * <p>新页面先整页换上来，旧画面作为覆盖层压在它上面，只在一个圆里「挖洞」显示新页面；
 * 圆从点击位置（或按钮中心）向外长到离它最远的那个角，保证四角都被覆盖到。
 * 两页都不移动，只有圆在长。系统开启「减弱动画」时改为交叉淡入淡出。
 */
final class CircleReveal extends View {

    interface Swap {
        void apply();
    }

    /** 速度：正常。 */
    private static final int DURATION_MS = 320;
    /** 减弱动画：交叉淡入淡出。 */
    private static final int FADE_MS = 150;

    private final Paint shotPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint clearPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final PorterDuffXfermode clearMode =
            new PorterDuffXfermode(PorterDuff.Mode.CLEAR);

    private View host;
    private Bitmap shot;
    private float cx;
    private float cy;
    private float radius;
    private boolean capturing;
    private boolean busy;

    CircleReveal(Context c) {
        super(c);
        shotPaint.setFilterBitmap(false);
        shotPaint.setAntiAlias(false);
        clearPaint.setXfermode(clearMode);
        setWillNotDraw(false);
        setClickable(false);
        setFocusable(false);
        // INVISIBLE 而不是 GONE：GONE 不参与布局，getWidth() 会是 0
        setVisibility(INVISIBLE);
    }

    boolean busy() {
        return busy;
    }

    /** 从 (x, y)（本 View 坐标）向外揭示。 */
    void play(int x, int y, final Swap swap) {
        if (busy || getWidth() <= 0 || getHeight() <= 0) {
            swap.apply();
            return;
        }
        busy = true;
        bringToFront();
        if (!capture()) {
            busy = false;
            swap.apply();
            return;
        }
        cx = Math.max(0, Math.min(getWidth(), x));
        cy = Math.max(0, Math.min(getHeight(), y));
        swap.apply();
        radius = 0f;
        setAlpha(1f);
        setVisibility(VISIBLE);
        invalidate();
        final float end = farthest();
        ValueAnimator a = ValueAnimator.ofFloat(0f, end);
        a.setDuration(DURATION_MS);
        a.setInterpolator(new AccelerateDecelerateInterpolator());
        a.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator v) {
                radius = (Float) v.getAnimatedValue();
                invalidate();
            }
        });
        a.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator animation) { finish(); }
        });
        a.start();
    }

    /** 减弱动画：旧画面交叉淡出。 */
    void playFade(final Swap swap) {
        if (busy || getWidth() <= 0 || getHeight() <= 0) {
            swap.apply();
            return;
        }
        busy = true;
        bringToFront();
        if (!capture()) {
            busy = false;
            swap.apply();
            return;
        }
        radius = 0f;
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

    /** 覆盖到最远那个角的距离。 */
    private float farthest() {
        int w = getWidth();
        int h = getHeight();
        float d1 = (float) Math.hypot(cx, cy);
        float d2 = (float) Math.hypot(cx - w, cy);
        float d3 = (float) Math.hypot(cx, cy - h);
        float d4 = (float) Math.hypot(cx - w, cy - h);
        return Math.max(Math.max(d1, d2), Math.max(d3, d4));
    }

    private void finish() {
        setVisibility(INVISIBLE);
        radius = 0f;
        if (shot != null && !shot.isRecycled()) shot.recycle();
        shot = null;
        busy = false;
    }

    private boolean capture() {
        if (host == null && getParent() instanceof View) host = (View) getParent();
        if (host == null) return false;
        int w = host.getWidth();
        int h = host.getHeight();
        if (w <= 0 || h <= 0) return false;
        if (shot != null && !shot.isRecycled()) shot.recycle();
        Bitmap b;
        try {
            b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        } catch (Throwable t) {
            shot = null;
            return false;
        }
        Canvas c = new Canvas(b);
        c.drawColor(MinecraftUi.BG);
        capturing = true;
        host.draw(c);
        capturing = false;
        shot = b;
        return true;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (capturing || shot == null || shot.isRecycled()) return;
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;
        // 旧画面整张贴上，再在圆里挖掉 → 圆内露出已经换好的新页面
        int layer = canvas.saveLayer(0f, 0f, w, h, null);
        canvas.drawBitmap(shot, 0f, 0f, shotPaint);
        if (radius > 0f) {
            canvas.drawCircle(cx, cy, radius, clearPaint);
        }
        canvas.restoreToCount(layer);
    }
}
