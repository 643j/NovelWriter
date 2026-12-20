package com.mojian.writer.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** Procedurally generated book cover, so the app needs no bundled artwork. */
public class CoverView extends View {
    private static final int[][] COVER_COLORS = {
            {0xFF2F6653, 0xFF173B30},
            {0xFF4E5D78, 0xFF252F43},
            {0xFF9B5B3D, 0xFF5A2E1D},
            {0xFF6F4F73, 0xFF38253D},
            {0xFF2E6A70, 0xFF15383E},
            {0xFF8C6A2F, 0xFF483211}
    };

    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shapePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint titlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint genrePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint watermarkPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clipPath = new Path();
    private final RectF rect = new RectF();

    private String title = "未命名作品";
    private String genre = "";
    private int style = 0;
    private float cornerRadiusPx = -1f;

    public static int coverStart(int style) {
        return COVER_COLORS[Math.abs(style) % COVER_COLORS.length][0];
    }

    public static int coverEnd(int style) {
        return COVER_COLORS[Math.abs(style) % COVER_COLORS.length][1];
    }

    public CoverView(Context context) {
        super(context);
        titlePaint.setColor(Color.WHITE);
        titlePaint.setTypeface(Ui.typeface("serif", 700));
        genrePaint.setColor(Color.argb(205, 255, 255, 255));
        genrePaint.setTypeface(Ui.typeface("sans-serif", 500));
        genrePaint.setTextSize(Ui.sp(context, 9));
        watermarkPaint.setColor(Color.argb(42, 255, 255, 255));
        watermarkPaint.setTypeface(Ui.typeface("serif", 700));
        watermarkPaint.setTextAlign(Paint.Align.CENTER);
        linePaint.setColor(Color.argb(175, 255, 255, 255));
    }

    public void setBook(String title, String genre, int style) {
        this.title = title == null || title.trim().isEmpty() ? "未命名作品" : title.trim();
        this.genre = genre == null ? "" : genre.trim();
        this.style = Math.abs(style) % COVER_COLORS.length;
        invalidate();
    }

    public void setCornerRadiusDp(float radiusDp) {
        this.cornerRadiusPx = Ui.dp(getContext(), radiusDp);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;
        Context c = getContext();
        float radius = cornerRadiusPx >= 0 ? cornerRadiusPx : Math.min(w, h) * 0.10f;

        clipPath.reset();
        rect.set(0, 0, w, h);
        clipPath.addRoundRect(rect, radius, radius, Path.Direction.CW);
        int save = canvas.save();
        canvas.clipPath(clipPath);

        int[] colors = COVER_COLORS[style];
        bgPaint.setShader(new LinearGradient(0, 0, w, h, colors[0], colors[1], Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, bgPaint);

        // Soft decorative circles.
        shapePaint.setShader(null);
        shapePaint.setStyle(Paint.Style.FILL);
        shapePaint.setColor(Color.argb(18, 255, 255, 255));
        canvas.drawCircle(w * 0.86f, h * 0.16f, w * 0.42f, shapePaint);
        shapePaint.setStyle(Paint.Style.STROKE);
        shapePaint.setStrokeWidth(Math.max(1f, Ui.dp(c, 1.2f)));
        shapePaint.setColor(Color.argb(30, 255, 255, 255));
        canvas.drawCircle(w * 0.08f, h * 0.94f, w * 0.55f, shapePaint);

        // Thin inner frame on larger covers.
        if (w >= Ui.dp(c, 86)) {
            shapePaint.setStrokeWidth(Math.max(1f, Ui.dp(c, 1)));
            shapePaint.setColor(Color.argb(42, 255, 255, 255));
            float inset = Ui.dp(c, 7);
            canvas.drawRoundRect(inset, inset, w - inset, h - inset,
                    Math.max(0, radius - inset * 0.4f), Math.max(0, radius - inset * 0.4f), shapePaint);
        }

        // Oversized first character as a literary watermark.
        String displayTitle = title.trim();
        String first = displayTitle.isEmpty() ? "书"
                : new String(Character.toChars(displayTitle.codePointAt(0)));
        watermarkPaint.setTextSize(w * 0.46f);
        Paint.FontMetrics wm = watermarkPaint.getFontMetrics();
        canvas.drawText(first, w / 2f, h * 0.43f - (wm.ascent + wm.descent) / 2f, watermarkPaint);

        // Bottom scrim for legible type.
        bgPaint.setShader(new LinearGradient(0, h * 0.50f, 0, h,
                Color.TRANSPARENT, Color.argb(150, 0, 0, 0), Shader.TileMode.CLAMP));
        canvas.drawRect(0, h * 0.50f, w, h, bgPaint);
        bgPaint.setShader(null);

        float pad = Math.max(Ui.dp(c, 6), w * 0.085f);
        if (!genre.isEmpty() && w >= Ui.dp(c, 100)) {
            genrePaint.setTextSize(Ui.sp(c, 9));
            canvas.drawText(genre, pad, pad + genrePaint.getTextSize() * 0.9f, genrePaint);
        }

        // Small accent rule above the title.
        linePaint.setStrokeWidth(Math.max(Ui.dp(c, 1.5f), w * 0.015f));
        float ruleY = h - pad - (w >= Ui.dp(c, 100) ? Ui.dp(c, 42) : Ui.dp(c, 29));
        if (w >= Ui.dp(c, 46)) {
            canvas.drawLine(pad, ruleY, pad + Math.max(Ui.dp(c, 14), w * 0.17f), ruleY, linePaint);
        }

        float titleSize = w >= Ui.dp(c, 100) ? Ui.sp(c, 15)
                : (w >= Ui.dp(c, 60) ? Ui.sp(c, 10.5f) : Ui.sp(c, 8.8f));
        titlePaint.setTextSize(titleSize);
        float maxWidth = w - pad * 2f;
        List<String> lines = wrap(titlePaint, title, maxWidth, 2);
        float lineHeight = titlePaint.getTextSize() * 1.28f;
        float baseline = h - pad;
        for (int i = lines.size() - 1; i >= 0; i--) {
            canvas.drawText(lines.get(i), pad, baseline, titlePaint);
            baseline -= lineHeight;
        }

        canvas.restoreToCount(save);
    }

    private static List<String> wrap(Paint paint, String text, float maxWidth, int maxLines) {
        List<String> lines = new ArrayList<>();
        String remaining = text;
        for (int line = 0; line < maxLines && !remaining.isEmpty(); line++) {
            int count = paint.breakText(remaining, true, maxWidth, null);
            if (count <= 0) break;
            if (line == maxLines - 1 && count < remaining.length()) {
                String sub = remaining.substring(0, count);
                while (sub.length() > 1 && paint.measureText(sub + "…") > maxWidth) {
                    sub = sub.substring(0, sub.length() - 1);
                }
                lines.add(sub + "…");
                break;
            }
            lines.add(remaining.substring(0, count));
            remaining = remaining.substring(count);
        }
        return lines;
    }
}
