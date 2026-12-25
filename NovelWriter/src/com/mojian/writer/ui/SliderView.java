package com.mojian.writer.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;

/**
 * Lightweight Material 3 slider built on framework View (no Material Components dep).
 * Geometry guarantees the thumb centre stays strictly between trackStart and trackEnd
 * so min/max values never clip half of the thumb outside the track or view bounds.
 * Integer min/max/step units keep thumb position and displayed value 1:1 exact.
 */
public class SliderView extends View {
    public interface OnValueChangeListener {
        void onValueChange(int value, boolean fromUser);
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int minValue;
    private int maxValue;
    private int stepValue;
    private int value;
    private int trackColor;
    private int activeColor;
    private int thumbColor;
    private boolean dragging;
    private OnValueChangeListener listener;

    public SliderView(Context context, Theme.Palette p, int min, int max, int step, int initial) {
        super(context);
        this.minValue = min;
        this.maxValue = Math.max(min, max);
        this.stepValue = Math.max(1, step);
        this.trackColor = p.surfaceHighest;
        this.activeColor = p.primary;
        this.thumbColor = p.primary;
        this.value = snap(clamp(initial));
        setFocusable(true);
        setClickable(true);
        setMinimumHeight(Ui.dp(context, 48));
    }

    public void setColors(int track, int active, int thumb) {
        this.trackColor = track;
        this.activeColor = active;
        this.thumbColor = thumb;
        invalidate();
    }

    public void setOnValueChangeListener(OnValueChangeListener listener) {
        this.listener = listener;
    }

    public int getValue() {
        return value;
    }

    public void setValue(int newValue) {
        setValueInternal(snap(clamp(newValue)), false, false);
    }

    private int clamp(int v) {
        return Math.max(minValue, Math.min(maxValue, v));
    }

    private int snap(int v) {
        int steps = Math.round((float) (v - minValue) / stepValue);
        return clamp(minValue + steps * stepValue);
    }

    private void setValueInternal(int newValue, boolean fromUser, boolean notify) {
        if (newValue == value) return;
        value = newValue;
        invalidate();
        if (notify && listener != null) listener.onValueChange(value, fromUser);
    }

    private float trackStart() {
        return Ui.dp(getContext(), 14) + thumbRadius();
    }

    private float trackEnd() {
        return getWidth() - Ui.dp(getContext(), 14) - thumbRadius();
    }

    private float thumbRadius() {
        return Ui.dp(getContext(), 10);
    }

    private float thumbX() {
        float start = trackStart();
        float end = Math.max(start, trackEnd());
        if (maxValue <= minValue) return start;
        float fraction = (float) (value - minValue) / (maxValue - minValue);
        return start + (end - start) * fraction;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int hMode = MeasureSpec.getMode(heightMeasureSpec);
        int height = hMode == MeasureSpec.EXACTLY ? MeasureSpec.getSize(heightMeasureSpec)
                : Ui.dp(getContext(), 48);
        setMeasuredDimension(width, height);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float cy = getHeight() / 2f;
        float start = trackStart();
        float end = Math.max(start, trackEnd());
        float tx = thumbX();
        float trackH = Ui.dp(getContext(), 4);
        float r = trackH / 2f;

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(trackColor);
        canvas.drawRoundRect(start, cy - r, end, cy + r, r, r, paint);

        if (tx > start + 0.5f) {
            paint.setColor(activeColor);
            if (tx - start < trackH) {
                canvas.drawRect(start, cy - r, tx, cy + r, paint);
            } else {
                canvas.drawRoundRect(start, cy - r, tx, cy + r, r, r, paint);
            }
        }

        if (dragging || isFocused()) {
            paint.setColor(Theme.alpha(activeColor, dragging ? 0.18f : 0.14f));
            canvas.drawCircle(tx, cy, thumbRadius() * 1.85f, paint);
        }

        paint.setColor(thumbColor);
        canvas.drawCircle(tx, cy, thumbRadius(), paint);
        // Subtle inner ring keeps thumb legible even when active track meets it.
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Ui.dp(getContext(), 1.5f));
        paint.setColor(Theme.alpha(trackColor, 0.65f));
        canvas.drawCircle(tx, cy, thumbRadius() - Ui.dp(getContext(), 0.75f), paint);
        paint.setStyle(Paint.Style.FILL);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (!isEnabled()) return false;
                requestFocus();
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                dragging = true;
                updateFromX(event.getX());
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!dragging) return false;
                updateFromX(event.getX());
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (!dragging) return false;
                if (event.getActionMasked() == MotionEvent.ACTION_UP) updateFromX(event.getX());
                dragging = false;
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
                invalidate();
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    private void updateFromX(float x) {
        float start = trackStart();
        float end = Math.max(start + 1f, trackEnd());
        float fraction = Math.max(0f, Math.min(1f, (x - start) / (end - start)));
        int raw = minValue + Math.round(fraction * (maxValue - minValue));
        int next = snap(raw);
        setValueInternal(next, true, true);
        announceForAccessibility(getContentDescription() != null
                ? getContentDescription() : String.valueOf(next));
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_DPAD_UP) {
            int next = snap(value - stepValue);
            setValueInternal(next, true, true);
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT || keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
            int next = snap(value + stepValue);
            setValueInternal(next, true, true);
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }
}
