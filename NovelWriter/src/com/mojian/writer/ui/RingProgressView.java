package com.mojian.writer.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** Circular progress indicator with a large percentage and a caption. */
public class RingProgressView extends View {
    private final Paint arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private float progress;
    private int trackColor = 0x33211717;
    private int progressColor = 0xFF2F6653;
    private int textColor = 0xFF002117;
    private int labelColor = 0x99002117;
    private String centerText = "0%";
    private String labelText = "今日";
    private ValueAnimator animator;
    private float animatedProgress;
    private int animatedPercent;
    private boolean animating;
    private long animDeadline;
    private int animTargetPercent;

    public RingProgressView(Context context) {
        super(context);
        arcPaint.setStyle(Paint.Style.STROKE);
        arcPaint.setStrokeCap(Paint.Cap.ROUND);
        arcPaint.setStrokeWidth(Ui.dp(context, 11));
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTypeface(Ui.typeface("sans-serif", 700));
        textPaint.setTextSize(Ui.sp(context, 25));
        labelPaint.setTextAlign(Paint.Align.CENTER);
        labelPaint.setTypeface(Ui.typeface("sans-serif", 500));
        labelPaint.setTextSize(Ui.sp(context, 11));
    }

    public void setData(float progress, String centerText, String labelText) {
        cancelAnimator();
        this.progress = Math.max(0f, Math.min(1f, progress));
        if (centerText != null) this.centerText = centerText;
        if (labelText != null) this.labelText = labelText;
        invalidate();
    }

    /**
     * Sweeps the arc from zero to the target while the centre percentage rolls
     * up in sync — the stats page's signature entrance.
     */
    public void setDataAnimated(float progress, int percent, String labelText, long startDelayMs) {
        float target = Math.max(0f, Math.min(1f, progress));
        if (Motion.reduced(getContext(), Motion.FEATURE_LIST_DATA) || target <= 0f) {
            setData(target, percent + "%", labelText);
            return;
        }
        cancelAnimator();
        this.progress = target;
        this.centerText = percent + "%";
        if (labelText != null) this.labelText = labelText;
        animating = true;
        animatedProgress = 0f;
        animatedPercent = 0;
        animTargetPercent = percent;
        animDeadline = android.os.SystemClock.uptimeMillis() + startDelayMs + 900L + 350L;
        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setStartDelay(startDelayMs);
        animator.setDuration(900L);
        animator.setInterpolator(Motion.EMPHASIZED_DECELERATE);
        final int targetPercent = percent;
        animator.addUpdateListener(a -> {
            float t = (float) a.getAnimatedValue();
            animatedProgress = target * t;
            animatedPercent = Math.round(targetPercent * t);
            invalidate();
        });
        animator.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                animating = false;
                animatedProgress = target;
                animatedPercent = targetPercent;
                invalidate();
            }
        });
        animator.start();
        invalidate();
    }


    private void cancelAnimator() {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        animating = false;
    }

    @Override
    protected void onDetachedFromWindow() {
        cancelAnimator();
        super.onDetachedFromWindow();
    }

    public void setColors(int track, int progress, int text, int label) {
        this.trackColor = track;
        this.progressColor = progress;
        this.textColor = text;
        this.labelColor = label;
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int desired = Ui.dp(getContext(), 136);
        int w = MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.EXACTLY
                ? MeasureSpec.getSize(widthMeasureSpec) : desired;
        int h = MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY
                ? MeasureSpec.getSize(heightMeasureSpec) : desired;
        int size = Math.min(w, h);
        setMeasuredDimension(size, size);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        float size = Math.min(w, h);
        float stroke = arcPaint.getStrokeWidth();
        float r = size / 2f - stroke / 2f - Ui.dp(getContext(), 2);
        float cx = w / 2f;
        float cy = h / 2f;
        rect.set(cx - r, cy - r, cx + r, cy + r);

        // Safety net: if the animator never delivered frames (e.g. the view
        // was detached mid-flight), snap to the final state instead of 0%.
        if (animating && android.os.SystemClock.uptimeMillis() > animDeadline) {
            animating = false;
            animatedProgress = progress;
            animatedPercent = animTargetPercent;
        }
        float shownProgress = animating ? animatedProgress : progress;
        String shownText = animating ? animatedPercent + "%" : centerText;

        arcPaint.setColor(trackColor);
        canvas.drawArc(rect, -90f, 360f, false, arcPaint);
        if (shownProgress > 0f) {
            arcPaint.setColor(progressColor);
            canvas.drawArc(rect, -90f, 360f * shownProgress, false, arcPaint);
        }

        textPaint.setColor(textColor);
        Paint.FontMetrics tm = textPaint.getFontMetrics();
        float textBaseline = cy - (tm.ascent + tm.descent) / 2f - Ui.dp(getContext(), 3);
        canvas.drawText(shownText, cx, textBaseline, textPaint);

        labelPaint.setColor(labelColor);
        canvas.drawText(labelText, cx, cy + Ui.dp(getContext(), 19), labelPaint);
    }
}
