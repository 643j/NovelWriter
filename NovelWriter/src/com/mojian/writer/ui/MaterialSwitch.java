package com.mojian.writer.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** A compact Material 3 style switch with a smooth thumb transition. */
public class MaterialSwitch extends View {
    public interface OnCheckedChangeListener {
        void onCheckedChange(MaterialSwitch view, boolean isChecked);
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean checked;
    private float progress;
    private ValueAnimator animator;
    private OnCheckedChangeListener listener;

    private int trackOffColor = 0xFFE2DCD1;
    private int trackOnColor = 0xFF2F6653;
    private int thumbOffColor = 0xFF717972;
    private int thumbOnColor = 0xFFFFFFFF;
    private int outlineColor = 0xFF717972;

    public MaterialSwitch(Context context) {
        super(context);
        strokePaint.setStyle(Paint.Style.STROKE);
        setClickable(true);
        setFocusable(true);
        setOnClickListener(v -> toggle());
    }

    public void setColors(int trackOff, int trackOn, int thumbOff, int thumbOn, int outline) {
        this.trackOffColor = trackOff;
        this.trackOnColor = trackOn;
        this.thumbOffColor = thumbOff;
        this.thumbOnColor = thumbOn;
        this.outlineColor = outline;
        invalidate();
    }

    public boolean isChecked() {
        return checked;
    }

    public void setChecked(boolean value) {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        checked = value;
        progress = value ? 1f : 0f;
        invalidate();
    }

    public void setOnCheckedChangeListener(OnCheckedChangeListener listener) {
        this.listener = listener;
    }

    private void toggle() {
        checked = !checked;
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        if (Motion.reduced(getContext(), Motion.FEATURE_CONTROLS)) {
            progress = checked ? 1f : 0f;
            invalidate();
        } else {
            animator = ValueAnimator.ofFloat(progress, checked ? 1f : 0f);
            animator.setDuration(180L);
            animator.addUpdateListener(a -> {
                progress = (float) a.getAnimatedValue();
                invalidate();
            });
            animator.start();
        }
        if (listener != null) listener.onCheckedChange(this, checked);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int desiredW = Ui.dp(getContext(), 52);
        int desiredH = Ui.dp(getContext(), 32);
        int w = MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.EXACTLY
                ? MeasureSpec.getSize(widthMeasureSpec) : desiredW;
        int h = MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY
                ? MeasureSpec.getSize(heightMeasureSpec) : desiredH;
        setMeasuredDimension(w, h);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;
        float r = h / 2f;

        int trackColor = Theme.blend(trackOffColor, trackOnColor, progress);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(trackColor);
        canvas.drawRoundRect(0, 0, w, h, r, r, paint);

        // Unchecked outline fades out as the switch turns on.
        float outlineAlpha = 1f - progress;
        if (outlineAlpha > 0.01f) {
            float stroke = Math.max(1f, Ui.dp(getContext(), 1.5f));
            strokePaint.setStrokeWidth(stroke);
            strokePaint.setColor(Theme.alpha(outlineColor, outlineAlpha));
            canvas.drawRoundRect(stroke / 2f, stroke / 2f, w - stroke / 2f, h - stroke / 2f,
                    r - stroke / 2f, r - stroke / 2f, strokePaint);
        }

        float thumbRadius = Ui.dp(getContext(), 12);
        float inset = Ui.dp(getContext(), 4);
        float startCx = inset + thumbRadius;
        float endCx = w - inset - thumbRadius;
        float cx = startCx + (endCx - startCx) * progress;
        float cy = h / 2f;

        paint.setColor(Theme.blend(thumbOffColor, thumbOnColor, progress));
        canvas.drawCircle(cx, cy, thumbRadius, paint);
    }
}
