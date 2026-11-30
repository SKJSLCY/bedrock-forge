package com.skjslcy.bedrockforge;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.LinearInterpolator;

/**
 * 经典主题的「像素化」页面过渡。
 *
 * <p>把当前页画成一张位图，先缩到极小再关掉平滑放大 —— 每个方块就是一整片平面色；
 * 方块涨到最大时切换页面，再缩回清晰。页面名称、底部按钮都在覆盖层之外，始终可读。
 * 只覆盖 content 区域，且只在切换发生的那一瞬间绘制。
 *
 * <p>参数取示例里的默认值：区块大小「中等」、速度「快」、「顺畅」变化；
 * 系统关闭动画（减缓动作）时退化为短而纯的淡出。
 */
final class PixelSwap extends View {

    interface Swap {
        void apply();
    }

    /** 区块大小：大（演示设置）—— 内容宽度的 1/26，至少 28px。 */
    private static final int BLOCK_DIVISOR = 26;
    private static final int BLOCK_MIN = 28;
    /** 缩放阶梯：方块按几何级数长大，帧与帧之间不会跳得突兀。 */
    private static final float[] LADDER = {
            1f, 1.4f, 1.9f, 2.6f, 3.5f, 4.7f, 6.2f, 8.2f, 10.8f, 14f, 18f, 23f, 29f, 36f, 44f
    };
    /** 速度：慢（演示设置）—— 涨 240 ms / 收 300 ms。 */
    private static final int GROW_MS = 240;
    private static final int SHRINK_MS = 300;
    /** 减缓动作：110 ms 纯淡出。 */
    private static final int FADE_MS = 110;

    private final Paint paint = new Paint();
    private final Rect dst = new Rect();

    private View host;
    private Bitmap shot;
    private Bitmap small;
    private int smallW = -1;
    private int smallH = -1;
    private float block = 1f;
    private boolean capturing;
    private boolean busy;
    private MinecraftUi.DirtDrawable backdrop;

    PixelSwap(Context c) {
        super(c);
        paint.setFilterBitmap(false);   // 关键：关掉平滑，放大后就是方块
        paint.setAntiAlias(false);
        paint.setDither(false);
        setWillNotDraw(false);
        setClickable(false);
        setFocusable(false);
        // 用 INVISIBLE 而不是 GONE：GONE 的子 View 不参与布局，getWidth() 会是 0，
        // 抓到 0×0 就退化成「直接切换」，过渡永远不播。
        setVisibility(INVISIBLE);
    }

    boolean busy() {
        return busy;
    }

    /** 过渡：方块长大 → 切换 → 缩小。 */
    void play(final Swap swap) {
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
        final float max = maxBlock();
        block = 1f;
        setAlpha(1f);
        setVisibility(VISIBLE);
        invalidate();
        animateTo(1f, max, GROW_MS, new Runnable() {
            @Override public void run() {
                swap.apply();
                post(new Runnable() {
                    @Override public void run() {
                        if (capture()) {
                            animateTo(max, 1f, SHRINK_MS, new Runnable() {
                                @Override public void run() { finish(); }
                            });
                        } else {
                            finish();
                        }
                    }
                });
            }
        });
    }

    /** 减缓动作：不放大方块，只把旧画面淡出。 */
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
        block = 1f;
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

    private void animateTo(float from, float to, int ms, final Runnable end) {
        ValueAnimator a = ValueAnimator.ofFloat(from, to);
        a.setDuration(ms);
        a.setInterpolator(new AccelerateDecelerateInterpolator());   // 顺畅
        a.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator v) {
                block = (Float) v.getAnimatedValue();
                invalidate();
            }
        });
        a.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator animation) {
                if (end != null) end.run();
            }
        });
        a.start();
    }

    private float maxBlock() {
        int w = getWidth();
        return Math.max(BLOCK_MIN, w / BLOCK_DIVISOR);
    }

    private void finish() {
        setVisibility(INVISIBLE);
        recycle();
        busy = false;
    }

    private void recycle() {
        if (small != null && !small.isRecycled()) small.recycle();
        small = null;
        smallW = smallH = -1;
        if (shot != null && !shot.isRecycled()) shot.recycle();
        shot = null;
    }

    /** 抓一张当前 content 的画面（含泥土底纹），抓图期间自己不参与绘制。 */
    private boolean capture() {
        if (host == null && getParent() instanceof View) host = (View) getParent();
        if (host == null) return false;
        int w = host.getWidth();
        int h = host.getHeight();
        if (w <= 0 || h <= 0) return false;
        if (small != null && !small.isRecycled()) {
            small.recycle();
            small = null;
            smallW = smallH = -1;
        }
        if (shot != null && !shot.isRecycled()) shot.recycle();
        Bitmap b;
        try {
            b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        } catch (Throwable t) {
            shot = null;
            return false;
        }
        Canvas c = new Canvas(b);
        if (backdrop == null) backdrop = new MinecraftUi.DirtDrawable(getContext());
        backdrop.setBounds(0, 0, w, h);
        backdrop.draw(c);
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
        float k = snap(block);
        if (k <= 1.02f) {
            canvas.drawBitmap(shot, 0f, 0f, paint);
            return;
        }
        int sw = Math.max(1, Math.round(w / k));
        int sh = Math.max(1, Math.round(h / k));
        if (small == null || small.isRecycled() || sw != smallW || sh != smallH) {
            if (small != null && !small.isRecycled()) small.recycle();
            try {
                small = Bitmap.createScaledBitmap(shot, sw, sh, false);
                smallW = sw;
                smallH = sh;
            } catch (Throwable t) {
                small = null;
                return;
            }
        }
        dst.set(0, 0, w, h);
        canvas.drawBitmap(small, null, dst, paint);
    }

    /** 取阶梯里最接近的一档，减少每次过渡的位图分配。 */
    private static float snap(float k) {
        float best = LADDER[0];
        float bestDiff = Float.MAX_VALUE;
        for (float v : LADDER) {
            float d = Math.abs(v - k);
            if (d < bestDiff) {
                bestDiff = d;
                best = v;
            }
        }
        return best;
    }
}
