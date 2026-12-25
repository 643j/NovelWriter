package com.mojian.writer.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** A slim, rounded Material 3 style linear progress indicator. */
public class LinearProgressView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float progress;
    private int trackColor = 0xFFE2DCD1;
    private int barColor = 0xFF2F6653;
    private ValueAnimator animator;

    public LinearProgressView(Context context) {
        super(context);
    }

    public void setColors(int track, int bar) {
        this.trackColor = track;
        this.barColor = bar;
        invalidate();
    }

    public void setProgress(float progress) {
        cancelAnimator();
        this.progress = Math.max(0f, Math.min(1f, progress));
        invalidate();
    }

    /** Grows the bar from empty to the target with a short start delay. */
    public void setProgressAnimated(float target, long startDelayMs) {
        float clamped = Math.max(0f, Math.min(1f, target));
        if (Motion.reduced(getContext(), Motion.FEATURE_LIST_DATA) || clamped <= 0f) {
            setProgress(clamped);
            return;
        }
        cancelAnimator();
        animator = ValueAnimator.ofFloat(0f, clamped);
        animator.setStartDelay(startDelayMs);
        animator.setDuration(700L);
        animator.setInterpolator(Motion.EMPHASIZED_DECELERATE);
        animator.addUpdateListener(a -> {
            progress = (float) a.getAnimatedValue();
            invalidate();
        });
        animator.start();
    }

    private void cancelAnimator() {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        cancelAnimator();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int heightMode = MeasureSpec.getMode(heightMeasureSpec);
        int height = heightMode == MeasureSpec.EXACTLY
                ? MeasureSpec.getSize(heightMeasureSpec) : Ui.dp(getContext(), 8);
        setMeasuredDimension(width, height);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;
        float r = h / 2f;
        paint.setColor(trackColor);
        canvas.drawRoundRect(0, 0, w, h, r, r, paint);
        if (progress > 0f) {
            float barWidth = Math.max(h, w * progress);
            barWidth = Math.min(w, barWidth);
            paint.setColor(barColor);
            canvas.drawRoundRect(0, 0, barWidth, h, r, r, paint);
        }
    }
}
