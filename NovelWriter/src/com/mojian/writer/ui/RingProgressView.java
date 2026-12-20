package com.mojian.writer.ui;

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
        this.progress = Math.max(0f, Math.min(1f, progress));
        if (centerText != null) this.centerText = centerText;
        if (labelText != null) this.labelText = labelText;
        invalidate();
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

        arcPaint.setColor(trackColor);
        canvas.drawArc(rect, -90f, 360f, false, arcPaint);
        if (progress > 0f) {
            arcPaint.setColor(progressColor);
            canvas.drawArc(rect, -90f, 360f * progress, false, arcPaint);
        }

        textPaint.setColor(textColor);
        Paint.FontMetrics tm = textPaint.getFontMetrics();
        float textBaseline = cy - (tm.ascent + tm.descent) / 2f - Ui.dp(getContext(), 3);
        canvas.drawText(centerText, cx, textBaseline, textPaint);

        labelPaint.setColor(labelColor);
        canvas.drawText(labelText, cx, cy + Ui.dp(getContext(), 19), labelPaint);
    }
}
