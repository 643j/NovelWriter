package com.mojian.writer.data;

/** Shared bounds and defaults for persisted writing preferences. */
public final class SettingLimits {
    public static final int MIN_FONT_SIZE = 15;
    public static final int MAX_FONT_SIZE = 22;
    public static final float MIN_LINE_SPACING = 1.5f;
    public static final float MAX_LINE_SPACING = 1.9f;
    public static final int MIN_PARAGRAPH_SPACING = 0;
    public static final int MAX_PARAGRAPH_SPACING = 2;
    public static final int MIN_FONT_FAMILY = 0;
    public static final int MAX_FONT_FAMILY = 3;
    public static final int MIN_PAPER_STYLE = 0;
    public static final int MAX_PAPER_STYLE = 3;
    public static final int MIN_DAILY_GOAL = 500;
    public static final int MAX_DAILY_GOAL = 5000;
    public static final int MIN_THEME_MODE = 0;
    public static final int MAX_THEME_MODE = 2;
    public static final int MIN_COLOR_SCHEME = 0;
    public static final int MAX_COLOR_SCHEME = 5;

    private SettingLimits() {
    }

    public static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    public static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    public static int clampFontSize(int size) {
        return clamp(size, MIN_FONT_SIZE, MAX_FONT_SIZE);
    }

    public static float clampLineSpacing(float spacing) {
        if (Float.isNaN(spacing)) spacing = 1.5f;
        return clamp(spacing, MIN_LINE_SPACING, MAX_LINE_SPACING);
    }

    public static int clampFirstLineIndent(int chars) {
        return chars >= 2 ? 2 : 0;
    }
}
