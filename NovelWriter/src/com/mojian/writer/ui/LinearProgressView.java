package com.mojian.writer.ui;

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

    public LinearProgressView(Context context) {
        super(context);
    }

    public void setColors(int track, int bar) {
        this.trackColor = track;
        this.barColor = bar;
        invalidate();
    }

    public void setProgress(float progress) {
        this.progress = Math.max(0f, Math.min(1f, progress));
        invalidate();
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
