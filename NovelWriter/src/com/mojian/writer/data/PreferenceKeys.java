package com.mojian.writer.data;

/**
 * Stable SharedPreferences file and key names. These strings are a user-data
 * compatibility contract: renaming one silently resets the corresponding
 * preference after an app upgrade.
 */
public final class PreferenceKeys {
    public static final String FILE = "mojian_prefs";

    public static final String THEME_MODE = "theme_mode";
    public static final String COLOR_SCHEME = "color_scheme";
    public static final String FONT_SIZE = "font_size";
    public static final String LINE_SPACING = "line_spacing";
    public static final String PARAGRAPH_SPACING = "paragraph_spacing";
    public static final String FIRST_LINE_INDENT = "first_line_indent";
    public static final String FONT_FAMILY = "font_family";
    public static final String PAPER_STYLE = "paper_style";
    public static final String SHELF_SORT = "shelf_sort";
    public static final String SHELF_FILTER_STATUS = "shelf_filter_status";
    public static final String SHELF_FILTER_GENRE = "shelf_filter_genre";
    public static final String DAILY_GOAL = "daily_goal";
    public static final String AUTOSAVE = "autosave";
    public static final String ANIMATIONS_ENABLED = "animations_enabled";
    public static final String LAST_BOOK = "last_book";
    public static final String LAST_CHAPTER = "last_chapter";
    public static final String SEEDED = "seeded";

    private PreferenceKeys() {
    }
}
