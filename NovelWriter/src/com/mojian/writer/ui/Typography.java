package com.mojian.writer.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.Layout;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.LeadingMarginSpan;
import android.text.style.LineHeightSpan;

/** Shared manuscript typography tokens and paragraph-level spans. */
public final class Typography {
    public static final int FONT_SONG = 0;
    public static final int FONT_HEI = 1;
    public static final int FONT_KAI = 2;
    public static final int FONT_SYSTEM = 3;
    public static final String[] FONT_LABELS = {"宋体", "黑体", "楷体", "系统"};

    public static final int PARA_COMPACT = 0;
    public static final int PARA_COMFORTABLE = 1;
    public static final int PARA_LOOSE = 2;
    public static final String[] PARA_LABELS = {"紧凑", "舒适", "宽松"};

    private Typography() {}

    public static int clampFont(int font) {
        return Math.max(FONT_SONG, Math.min(FONT_SYSTEM, font));
    }

    public static int clampParagraph(int mode) {
        return Math.max(PARA_COMPACT, Math.min(PARA_LOOSE, mode));
    }

    public static String fontFamily(int font) {
        switch (clampFont(font)) {
            case FONT_SONG: return "serif";
            case FONT_HEI: return "sans-serif";
            case FONT_KAI: return "casual";
            default: return "sans-serif";
        }
    }

    /**
     * Extra paragraph-end spacing in scaled pixels; compact / comfortable / loose.
     * Applied only after a paragraph's final line (never to wrapped lines):
     * 0 / 4 / 8 sp is ~0 / 0.15 / 0.3 line at default reading sizes (<= 0.8 line).
     */
    public static int paragraphExtraSp(int mode) {
        switch (clampParagraph(mode)) {
            case PARA_COMPACT: return 0;
            case PARA_COMFORTABLE: return 4;
            default: return 8;
        }
    }

    public static int paragraphExtraPx(Context c, int mode) {
        return Ui.sp(c, paragraphExtraSp(mode));
    }

    /** Pixel width of N full-width characters at the given sp size. */
    public static int indentPx(Context c, int chars, float sizeSp) {
        return Math.max(0, Math.round(chars * Ui.sp(c, sizeSp)));
    }

    /**
     * Applies paragraph spacing only after the final line of each paragraph and
     * first-line indentation only to the first line. Used by read-only previews
     * and the settings preview card.
     */
    public static SpannableStringBuilder format(CharSequence text, int indentPx, int paragraphExtraPx) {
        SpannableStringBuilder sb = new SpannableStringBuilder(text == null ? "" : text);
        if (indentPx <= 0 && paragraphExtraPx <= 0) return sb;
        int length = sb.length();
        int start = 0;
        while (start < length) {
            int newline = TextUtils.indexOf(sb, '\n', start);
            int end = newline < 0 ? length : newline;
            if (end > start) {
                if (indentPx > 0) {
                    sb.setSpan(new FirstLineIndentSpan(indentPx), start, end,
                            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
                boolean blankLineFollows = newline >= 0 && newline + 1 < length
                        && sb.charAt(newline + 1) == '\n';
                if (paragraphExtraPx > 0 && !blankLineFollows) {
                    // Skip extra gap when the manuscript already uses a blank
                    // line (\n\n) between paragraphs, avoiding double spacing.
                    sb.setSpan(new ParagraphSpacingSpan(paragraphExtraPx), end - 1, end,
                            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
            }
            if (newline < 0) break;
            start = newline + 1;
        }
        return sb;
    }

    /** First-line indent with zero margin on wrapped continuation lines. */
    public static final class FirstLineIndentSpan implements LeadingMarginSpan {
        private int indentPx;

        public FirstLineIndentSpan(int indentPx) {
            this.indentPx = Math.max(0, indentPx);
        }

        public void setIndent(int indentPx) {
            this.indentPx = Math.max(0, indentPx);
        }

        @Override
        public int getLeadingMargin(boolean first) {
            return first ? indentPx : 0;
        }

        @Override
        public void drawLeadingMargin(Canvas c, Paint p, int x, int dir, int top, int baseline,
                                      int bottom, CharSequence text, int start, int end,
                                      boolean first, Layout l) {
            // Indentation is purely layout margin; nothing to draw.
        }
    }

    /** Adds extra bottom breathing room to the line containing its span. */
    public static final class ParagraphSpacingSpan implements LineHeightSpan {
        private final int extraPx;

        public ParagraphSpacingSpan(int extraPx) {
            this.extraPx = Math.max(0, extraPx);
        }

        @Override
        public void chooseHeight(CharSequence text, int start, int end, int spanstartv,
                                 int lineHeight, Paint.FontMetricsInt fm) {
            fm.descent += extraPx;
        }
    }
}
