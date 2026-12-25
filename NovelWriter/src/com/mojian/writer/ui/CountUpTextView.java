package com.mojian.writer.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.text.TextPaint;
import android.widget.TextView;

/**
 * A number that rolls into place.
 *
 * On first appearance the value counts up from zero (odometer style). Large
 * jumps — e.g. after undo/redo — animate too, while the small ±1 steps of live
 * typing land instantly so the editor never feels laggy.
 *
 * While rolling, the view keeps the width of its final value so neighbouring
 * layout never reflows; afterwards it returns to natural wrap-content sizing.
 */
public class CountUpTextView extends TextView {
    private static final long BASE_DURATION_MS = 650L;
    private static final long MAX_DURATION_MS = 1100L;
    /** Changes at or below this delta are applied instantly (typing). */
    private static final int LIVE_THRESHOLD = 3;

    private ValueAnimator animator;
    private int targetValue;
    private int displayValue;
    private String prefix = "";
    private String suffix = "";
    private boolean hasValue;
    private boolean rolling;
    private int lockedWidth = -1;

    public CountUpTextView(Context context) {
        super(context);
        setSingleLine(true);
    }

    /**
     * Sets the number. The first call rolls up from zero; later small changes
     * are instant, bigger jumps animate from the current display value.
     */
    public void setCount(int value) {
        setCount(value, !hasValue);
    }

    public void setCount(int value, boolean animate) {
        int previousTarget = targetValue;
        boolean first = !hasValue;
        targetValue = value;
        hasValue = true;
        cancelAnimator();

        boolean shouldAnimate = animate && !Motion.reduced(getContext(), Motion.FEATURE_LIST_DATA)
                && (first ? value > 0 : Math.abs(value - previousTarget) > LIVE_THRESHOLD);
        if (!shouldAnimate) {
            displayValue = value;
            rolling = false;
            setText(format(value));
            return;
        }

        int from = first ? 0 : displayValue;
        long duration = Math.min(MAX_DURATION_MS,
                BASE_DURATION_MS + Math.abs(value - from) / 40L);
        rolling = true;
        lockedWidth = measureFinalWidth();
        displayValue = from;
        setText(format(from));
        animator = ValueAnimator.ofInt(from, value);
        animator.setDuration(duration);
        animator.setInterpolator(Motion.EMPHASIZED_DECELERATE);
        animator.addUpdateListener(a -> {
            displayValue = (int) a.getAnimatedValue();
            setText(format(displayValue));
        });
        animator.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                rolling = false;
                displayValue = targetValue;
                setText(format(targetValue));
                requestLayout();
            }
        });
        animator.start();
    }

    /** Sets the target instantly, without any rolling animation. */
    public void setCountImmediate(int value) {
        setCount(value, false);
    }

    public void setNumberAffixes(String prefix, String suffix) {
        this.prefix = prefix == null ? "" : prefix;
        this.suffix = suffix == null ? "" : suffix;
        if (hasValue) setText(format(displayValue));
    }

    private String format(int value) {
        return prefix + Ui.formatNumber(value) + suffix;
    }

    private int measureFinalWidth() {
        TextPaint paint = new TextPaint(getPaint());
        return (int) Math.ceil(paint.measureText(format(targetValue)))
                + getCompoundPaddingLeft() + getCompoundPaddingRight();
    }

    private void cancelAnimator() {
        if (animator != null) {
            // Remove listeners first: ValueAnimator.cancel() still dispatches
            // onAnimationEnd, which would otherwise snap displayValue to the
            // new target before we capture the rolling start value.
            animator.removeAllUpdateListeners();
            animator.removeAllListeners();
            animator.cancel();
            animator = null;
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        if (rolling && lockedWidth > 0
                && MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.EXACTLY) {
            // Hold the final width while digits roll (wrap-content parents).
            int width = Math.max(getMeasuredWidth(), lockedWidth);
            setMeasuredDimension(width, getMeasuredHeight());
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        cancelAnimator();
        rolling = false;
        super.onDetachedFromWindow();
    }
}
