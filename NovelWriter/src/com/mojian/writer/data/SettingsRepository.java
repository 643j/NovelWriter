package com.mojian.writer.data;

import android.content.Context;
import android.content.SharedPreferences;

import com.mojian.writer.model.MotionFeature;

/**
 * Single owner of the app's SharedPreferences keys, defaults and clamps.
 * Keeping key names here preserves existing user preferences across upgrades.
 */
public final class SettingsRepository {
    private static final String PREFS = PreferenceKeys.FILE;
    private static final String KEY_THEME = PreferenceKeys.THEME_MODE;
    private static final String KEY_SCHEME = PreferenceKeys.COLOR_SCHEME;
    private static final String KEY_FONT_SIZE = PreferenceKeys.FONT_SIZE;
    private static final String KEY_LINE_SPACING = PreferenceKeys.LINE_SPACING;
    private static final String KEY_PARAGRAPH_SPACING = PreferenceKeys.PARAGRAPH_SPACING;
    private static final String KEY_FIRST_LINE_INDENT = PreferenceKeys.FIRST_LINE_INDENT;
    private static final String KEY_FONT_FAMILY = PreferenceKeys.FONT_FAMILY;
    private static final String KEY_PAPER = PreferenceKeys.PAPER_STYLE;
    private static final String KEY_SHELF_SORT = PreferenceKeys.SHELF_SORT;
    private static final String KEY_SHELF_FILTER_STATUS = PreferenceKeys.SHELF_FILTER_STATUS;
    private static final String KEY_SHELF_FILTER_GENRE = PreferenceKeys.SHELF_FILTER_GENRE;
    private static final String KEY_GOAL = PreferenceKeys.DAILY_GOAL;
    private static final String KEY_AUTOSAVE = PreferenceKeys.AUTOSAVE;
    private static final String KEY_ANIMATIONS = PreferenceKeys.ANIMATIONS_ENABLED;
    private static final String KEY_LAST_BOOK = PreferenceKeys.LAST_BOOK;
    private static final String KEY_LAST_CHAPTER = PreferenceKeys.LAST_CHAPTER;
    private static final String KEY_SEEDED = PreferenceKeys.SEEDED;

    private final SharedPreferences prefs;

    public SettingsRepository(Context context) {
        this.prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public int getThemeMode() { return prefs.getInt(KEY_THEME, 0); }
    public void setThemeMode(int mode) { prefs.edit().putInt(KEY_THEME, mode).apply(); }

    public int getColorScheme() { return prefs.getInt(KEY_SCHEME, 0); }
    public void setColorScheme(int scheme) { prefs.edit().putInt(KEY_SCHEME, scheme).apply(); }

    public int getFontSize() {
        return SettingLimits.clampFontSize(prefs.getInt(KEY_FONT_SIZE, 18));
    }

    public void setFontSize(int size) {
        prefs.edit().putInt(KEY_FONT_SIZE, SettingLimits.clampFontSize(size)).apply();
    }

    public float getLineSpacing() {
        return SettingLimits.clampLineSpacing(prefs.getFloat(KEY_LINE_SPACING, 1.5f));
    }

    public void setLineSpacing(float spacing) {
        prefs.edit().putFloat(KEY_LINE_SPACING,
                SettingLimits.clampLineSpacing(spacing)).apply();
    }

    public int getParagraphSpacing() {
        return SettingLimits.clamp(prefs.getInt(KEY_PARAGRAPH_SPACING, 1),
                SettingLimits.MIN_PARAGRAPH_SPACING, SettingLimits.MAX_PARAGRAPH_SPACING);
    }

    public void setParagraphSpacing(int mode) {
        prefs.edit().putInt(KEY_PARAGRAPH_SPACING,
                SettingLimits.clamp(mode, SettingLimits.MIN_PARAGRAPH_SPACING,
                        SettingLimits.MAX_PARAGRAPH_SPACING)).apply();
    }

    public int getFirstLineIndent() {
        return SettingLimits.clampFirstLineIndent(prefs.getInt(KEY_FIRST_LINE_INDENT, 2));
    }

    public void setFirstLineIndent(int chars) {
        prefs.edit().putInt(KEY_FIRST_LINE_INDENT,
                SettingLimits.clampFirstLineIndent(chars)).apply();
    }

    public int getFontFamily() {
        return SettingLimits.clamp(prefs.getInt(KEY_FONT_FAMILY, 0),
                SettingLimits.MIN_FONT_FAMILY, SettingLimits.MAX_FONT_FAMILY);
    }

    public void setFontFamily(int family) {
        prefs.edit().putInt(KEY_FONT_FAMILY,
                SettingLimits.clamp(family, SettingLimits.MIN_FONT_FAMILY,
                        SettingLimits.MAX_FONT_FAMILY)).apply();
    }

    public int getPaperStyle() { return prefs.getInt(KEY_PAPER, 0); }
    public void setPaperStyle(int style) { prefs.edit().putInt(KEY_PAPER, style).apply(); }

    public int getDailyGoal() { return prefs.getInt(KEY_GOAL, 1000); }
    public void setDailyGoal(int goal) { prefs.edit().putInt(KEY_GOAL, goal).apply(); }

    public boolean isAutoSave() { return prefs.getBoolean(KEY_AUTOSAVE, true); }
    public void setAutoSave(boolean enabled) { prefs.edit().putBoolean(KEY_AUTOSAVE, enabled).apply(); }

    /** Global UI motion preference; false skips all decorative transitions. */
    public boolean isAnimationsEnabled() { return prefs.getBoolean(KEY_ANIMATIONS, true); }
    public void setAnimationsEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_ANIMATIONS, enabled).apply();
    }

    public boolean isMotionFeatureEnabled(int feature) {
        if (feature < 0 || feature >= MotionFeature.COUNT) return true;
        return prefs.getBoolean(MotionFeature.PREF_KEYS[feature], true);
    }

    public void setMotionFeatureEnabled(int feature, boolean enabled) {
        if (feature < 0 || feature >= MotionFeature.COUNT) return;
        prefs.edit().putBoolean(MotionFeature.PREF_KEYS[feature], enabled).apply();
    }

    public int getMotionFeatureCount() {
        return MotionFeature.COUNT;
    }

    public int getShelfSort() {
        return SettingLimits.clamp(prefs.getInt(KEY_SHELF_SORT, 0), 0, 3);
    }

    public void setShelfSort(int sort) {
        prefs.edit().putInt(KEY_SHELF_SORT, SettingLimits.clamp(sort, 0, 3)).apply();
    }

    public int getShelfFilterStatus() {
        int status = prefs.getInt(KEY_SHELF_FILTER_STATUS, -1);
        return status >= 0 && status <= 2 ? status : -1;
    }

    public void setShelfFilterStatus(int status) {
        prefs.edit().putInt(KEY_SHELF_FILTER_STATUS,
                status >= 0 && status <= 2 ? status : -1).apply();
    }

    public String getShelfFilterGenre() {
        String value = prefs.getString(KEY_SHELF_FILTER_GENRE, "");
        return value == null ? "" : value;
    }

    public void setShelfFilterGenre(String genre) {
        prefs.edit().putString(KEY_SHELF_FILTER_GENRE, genre == null ? "" : genre).apply();
    }

    public void setLastOpened(String bookId, String chapterId) {
        SharedPreferences.Editor e = prefs.edit();
        if (bookId != null) e.putString(KEY_LAST_BOOK, bookId);
        if (chapterId != null) e.putString(KEY_LAST_CHAPTER, chapterId);
        e.apply();
    }

    public String getLastBookId() {
        return prefs.getString(KEY_LAST_BOOK, null);
    }

    public String getLastChapterId() {
        return prefs.getString(KEY_LAST_CHAPTER, null);
    }

    public boolean isSeeded() {
        return prefs.getBoolean(KEY_SEEDED, false);
    }

    public void markSeeded() {
        prefs.edit().putBoolean(KEY_SEEDED, true).apply();
    }

    /** Clears the remembered route when its book is deleted. */
    public void removeLastOpenedIfBook(String bookId) {
        if (bookId != null && bookId.equals(prefs.getString(KEY_LAST_BOOK, null))) {
            prefs.edit().remove(KEY_LAST_BOOK).remove(KEY_LAST_CHAPTER).apply();
        }
    }

    /** Clears the remembered chapter when it is deleted. */
    public void removeLastChapterIf(String chapterId) {
        if (chapterId != null && chapterId.equals(prefs.getString(KEY_LAST_CHAPTER, null))) {
            prefs.edit().remove(KEY_LAST_CHAPTER).apply();
        }
    }

    /** Resets navigation for "clear all" while keeping the seeded flag set. */
    public void clearNavigationAndMarkSeeded() {
        prefs.edit()
                .remove(KEY_LAST_BOOK)
                .remove(KEY_LAST_CHAPTER)
                .putBoolean(KEY_SEEDED, true)
                .apply();
    }

    public SettingsSnapshot snapshot() {
        SettingsSnapshot snapshot = new SettingsSnapshot();
        snapshot.themeMode = getThemeMode();
        snapshot.colorScheme = getColorScheme();
        snapshot.fontSize = getFontSize();
        snapshot.lineSpacing = getLineSpacing();
        snapshot.paragraphSpacing = getParagraphSpacing();
        snapshot.firstLineIndent = getFirstLineIndent();
        snapshot.fontFamily = getFontFamily();
        snapshot.paperStyle = getPaperStyle();
        snapshot.dailyGoal = getDailyGoal();
        snapshot.autoSave = isAutoSave();
        snapshot.animationsEnabled = isAnimationsEnabled();
        for (int i = 0; i < MotionFeature.COUNT; i++) {
            snapshot.motionFeatures[i] = isMotionFeatureEnabled(i);
        }
        return snapshot;
    }

    /**
     * Applies an imported backup's settings and validated navigation route in
     * a single SharedPreferences transaction.
     */
    public void applyBackup(SettingsSnapshot snapshot, String lastBook, String lastChapter) {
        SettingsSnapshot safe = snapshot == null ? snapshot() : snapshot;
        SharedPreferences.Editor editor = prefs.edit();
        editor.putBoolean(KEY_SEEDED, true);
        editor.putInt(KEY_THEME, safe.themeMode);
        editor.putInt(KEY_SCHEME, safe.colorScheme);
        editor.putInt(KEY_FONT_SIZE, SettingLimits.clampFontSize(safe.fontSize));
        editor.putFloat(KEY_LINE_SPACING, SettingLimits.clampLineSpacing(safe.lineSpacing));
        editor.putInt(KEY_PARAGRAPH_SPACING, SettingLimits.clamp(safe.paragraphSpacing,
                SettingLimits.MIN_PARAGRAPH_SPACING, SettingLimits.MAX_PARAGRAPH_SPACING));
        editor.putInt(KEY_FIRST_LINE_INDENT, SettingLimits.clampFirstLineIndent(
                safe.firstLineIndent));
        editor.putInt(KEY_FONT_FAMILY, SettingLimits.clamp(safe.fontFamily,
                SettingLimits.MIN_FONT_FAMILY, SettingLimits.MAX_FONT_FAMILY));
        editor.putInt(KEY_PAPER, safe.paperStyle);
        editor.putInt(KEY_GOAL, safe.dailyGoal);
        editor.putBoolean(KEY_AUTOSAVE, safe.autoSave);
        editor.putBoolean(KEY_ANIMATIONS, safe.animationsEnabled);
        for (int i = 0; i < MotionFeature.COUNT; i++) {
            boolean enabled = safe.motionFeatures == null
                    ? isMotionFeatureEnabled(i)
                    : (i >= safe.motionFeatures.length || safe.motionFeatures[i]);
            editor.putBoolean(MotionFeature.PREF_KEYS[i], enabled);
        }
        if (lastBook != null && lastChapter != null) {
            editor.putString(KEY_LAST_BOOK, lastBook);
            editor.putString(KEY_LAST_CHAPTER, lastChapter);
        } else {
            editor.remove(KEY_LAST_BOOK);
            editor.remove(KEY_LAST_CHAPTER);
        }
        editor.apply();
    }
}
