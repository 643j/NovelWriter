package com.mojian.writer.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

import java.util.Locale;

/** A compact seven-day bar chart drawn directly on a Canvas. */
public class BarChartView extends View {
    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float[] values = new float[0];
    private String[] labels = new String[0];
    private int highlightIndex = -1;
    private int barColor = 0xFFB7F0D6;
    private int highlightColor = 0xFF2F6653;
    private int trackColor = 0xFFE2DCD1;
    private int textColor = 0xFF414943;
    private int mutedColor = 0xFF717972;

    public BarChartView(Context context) {
        super(context);
        linePaint.setStrokeWidth(Math.max(1f, Ui.dp(context, 1)));
        textPaint.setTextAlign(Paint.Align.RIGHT);
        textPaint.setTypeface(Ui.typeface("sans-serif", 500));
        textPaint.setTextSize(Ui.sp(context, 10));
        labelPaint.setTextAlign(Paint.Align.CENTER);
        labelPaint.setTypeface(Ui.typeface("sans-serif", 500));
        labelPaint.setTextSize(Ui.sp(context, 11));
    }

    public void setData(float[] values, String[] labels, int highlightIndex,
                        int barColor, int highlightColor, int trackColor,
                        int textColor, int mutedColor) {
        this.values = values == null ? new float[0] : values;
        this.labels = labels == null ? new String[0] : labels;
        this.highlightIndex = highlightIndex;
        this.barColor = barColor;
        this.highlightColor = highlightColor;
        this.trackColor = trackColor;
        this.textColor = textColor;
        this.mutedColor = mutedColor;
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = MeasureSpec.getSize(widthMeasureSpec);
        int h = MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY
                ? MeasureSpec.getSize(heightMeasureSpec) : Ui.dp(getContext(), 190);
        setMeasuredDimension(w, h);
    }

    private static float niceCeil(float value) {
        if (value <= 0f) return 100f;
        float exp = (float) Math.floor(Math.log10(value));
        float base = (float) Math.pow(10, exp);
        float fraction = value / base;
        float nice;
        if (fraction <= 1f) nice = 1f;
        else if (fraction <= 2f) nice = 2f;
        else if (fraction <= 5f) nice = 5f;
        else nice = 10f;
        return nice * base;
    }

    private static String compact(float value) {
        if (value >= 1000f) {
            float k = value / 1000f;
            if (Math.abs(k - Math.round(k)) < 0.05f) return Math.round(k) + "k";
            return String.format(Locale.CHINA, "%.1fk", k);
        }
        return String.valueOf(Math.round(value));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0 || values.length == 0) return;
        Context c = getContext();
        float left = Ui.dp(c, 38);
        float right = Ui.dp(c, 8);
        float top = Ui.dp(c, 26);
        float bottom = h - Ui.dp(c, 30);
        float plotW = Math.max(1f, w - left - right);
        float plotH = Math.max(1f, bottom - top);

        float maxValue = 0f;
        for (float v : values) maxValue = Math.max(maxValue, v);
        float scaleMax = maxValue <= 0f ? 1000f : niceCeil(maxValue);

        // Horizontal guide lines and y-axis labels.
        for (int i = 0; i <= 2; i++) {
            float value = scaleMax * i / 2f;
            float y = bottom - (value / scaleMax) * plotH;
            linePaint.setColor(Theme.alpha(trackColor, i == 0 ? 0.9f : 0.55f));
            canvas.drawLine(left, y, w - right, y, linePaint);
            textPaint.setColor(mutedColor);
            canvas.drawText(compact(value), left - Ui.dp(c, 7), y + Ui.dp(c, 3), textPaint);
        }

        int n = values.length;
        float slot = plotW / n;
        float barW = Math.min(slot * 0.48f, Ui.dp(c, 32));
        float radius = Ui.dp(c, 8);
        for (int i = 0; i < n; i++) {
            float cx = left + slot * i + slot / 2f;
            float value = values[i];
            float ratio = scaleMax <= 0f ? 0f : value / scaleMax;
            float barH = Math.max(Ui.dp(c, 4), ratio * plotH);
            float y = bottom - barH;
            float l = cx - barW / 2f;
            float r = cx + barW / 2f;

            barPaint.setColor(value <= 0f ? Theme.alpha(trackColor, 0.7f)
                    : (i == highlightIndex ? highlightColor : barColor));
            canvas.drawRoundRect(l, y, r, bottom, radius, radius, barPaint);
            // Flatten the bottom corners so the bar sits cleanly on the baseline.
            canvas.drawRect(l, bottom - radius, r, bottom, barPaint);

            if (value > 0f) {
                textPaint.setColor(i == highlightIndex ? textColor : mutedColor);
                textPaint.setTypeface(Ui.typeface("sans-serif", i == highlightIndex ? 700 : 500));
                canvas.drawText(String.valueOf(Math.round(value)), cx, y - Ui.dp(c, 6), textPaint);
            }

            if (i < labels.length) {
                labelPaint.setColor(i == highlightIndex ? highlightColor : mutedColor);
                labelPaint.setTypeface(Ui.typeface("sans-serif", i == highlightIndex ? 700 : 500));
                canvas.drawText(labels[i], cx, h - Ui.dp(c, 9), labelPaint);
            }
        }
    }
}
