package com.mojian.writer.data.storage;

import com.mojian.writer.data.SettingLimits;
import com.mojian.writer.data.SettingsSnapshot;
import com.mojian.writer.model.Book;
import com.mojian.writer.model.MotionFeature;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Encodes and decodes the complete backup JSON document.
 *
 * <p>Backup v1 stored books/stats/settings directly at the root. Backup v2
 * keeps that exact layout and adds explicit schema metadata, so v1 files
 * remain importable and v2 files remain readable by older app versions that
 * ignore unknown root keys.</p>
 */
public final class BackupJsonCodec {
    private BackupJsonCodec() {
    }

    /** Fully parsed backup; no live store state has been touched. */
    public static final class Document {
        public final List<Book> books;
        public final LinkedHashMap<String, Integer> stats;
        public final SettingsSnapshot settings;
        public final String lastBook;
        public final String lastChapter;
        public final int version;
        public final int statsEntryCount;

        Document(List<Book> books, LinkedHashMap<String, Integer> stats,
                 SettingsSnapshot settings, String lastBook, String lastChapter,
                 int version, int statsEntryCount) {
            this.books = books;
            this.stats = stats;
            this.settings = settings;
            this.lastBook = lastBook;
            this.lastChapter = lastChapter;
            this.version = version;
            this.statsEntryCount = statsEntryCount;
        }
    }

    public static JSONObject encode(List<Book> books, Map<String, Integer> stats,
                                    SettingsSnapshot settings, String lastBook,
                                    String lastChapter, long exportedAt) throws IOException {
        SettingsSnapshot safeSettings = settings == null
                ? SettingsSnapshot.defaults() : settings;
        try {
            JSONObject root = new JSONObject();
            root.put(StorageSchema.KEY_FORMAT, StorageSchema.BACKUP_FORMAT);
            root.put(StorageSchema.KEY_VERSION, StorageSchema.BACKUP_VERSION);
            root.put(StorageSchema.KEY_SCHEMA_VERSION, StorageSchema.LIBRARY_SCHEMA_VERSION);
            root.put(StorageSchema.KEY_STATS_SCHEMA_VERSION, StorageSchema.STATS_SCHEMA_VERSION);
            root.put("exportedAt", exportedAt);
            root.put(StorageSchema.KEY_BOOKS, LibraryJsonCodec.booksToJson(books));
            root.put(StorageSchema.KEY_STATS, StatsJsonCodec.encode(stats));
            root.put(StorageSchema.KEY_SETTINGS, settingsToJson(safeSettings));
            if (lastBook != null) root.put("lastBook", lastBook);
            if (lastChapter != null) root.put("lastChapter", lastChapter);
            return root;
        } catch (JSONException e) {
            throw new IOException("生成备份失败：" + e.getMessage(), e);
        }
    }

    public static Document decode(String raw, SettingsSnapshot fallback) throws IOException {
        if (raw == null || raw.trim().isEmpty()) throw new IOException("备份文件为空");
        JSONObject root;
        try {
            root = new JSONObject(raw);
        } catch (JSONException e) {
            throw new IOException("备份文件不是有效的 JSON", e);
        }
        String format = root.optString(StorageSchema.KEY_FORMAT, "");
        if (!format.isEmpty() && !StorageSchema.BACKUP_FORMAT.equals(format)) {
            throw new IOException("不是墨笺备份文件");
        }
        if (root.optJSONArray(StorageSchema.KEY_BOOKS) == null) {
            throw new IOException("备份中缺少作品数据");
        }
        SchemaMigrator.migrateBackup(root);

        List<Book> parsedBooks = LibraryJsonCodec.parseBooks(
                root.optJSONArray(StorageSchema.KEY_BOOKS));
        JSONObject statsObject = root.optJSONObject(StorageSchema.KEY_STATS);
        LinkedHashMap<String, Integer> parsedStats = StatsJsonCodec.decode(statsObject);
        SettingsSnapshot safeFallback = fallback == null
                ? SettingsSnapshot.defaults() : fallback;
        SettingsSnapshot parsedSettings = parseSettings(
                root.optJSONObject(StorageSchema.KEY_SETTINGS), safeFallback);
        String lastBook = root.optString("lastBook", "");
        String lastChapter = root.optString("lastChapter", "");
        int version = root.optInt(StorageSchema.KEY_VERSION, StorageSchema.BACKUP_VERSION);
        return new Document(parsedBooks, parsedStats, parsedSettings,
                lastBook, lastChapter, version, StatsJsonCodec.entryCount(statsObject));
    }

    private static JSONObject settingsToJson(SettingsSnapshot settings) throws JSONException {
        JSONObject out = new JSONObject();
        out.put("themeMode", settings.themeMode);
        out.put("colorScheme", settings.colorScheme);
        out.put("fontSize", settings.fontSize);
        out.put("lineSpacing", settings.lineSpacing);
        out.put("paragraphSpacing", settings.paragraphSpacing);
        out.put("firstLineIndent", settings.firstLineIndent);
        out.put("fontFamily", settings.fontFamily);
        out.put("paperStyle", settings.paperStyle);
        out.put("dailyGoal", settings.dailyGoal);
        out.put("autoSave", settings.autoSave);
        out.put("animationsEnabled", settings.animationsEnabled);
        JSONObject motion = new JSONObject();
        for (int i = 0; i < MotionFeature.COUNT; i++) {
            boolean enabled = settings.motionFeatures != null
                    && i < settings.motionFeatures.length
                    && settings.motionFeatures[i];
            motion.put(MotionFeature.PREF_KEYS[i], enabled);
        }
        out.put("motionFeatures", motion);
        return out;
    }

    /**
     * Applies the same bounds and per-field fallbacks as the pre-refactor
     * importer: a missing field keeps the user's current preference instead of
     * resetting it to a hard-coded default.
     */
    private static SettingsSnapshot parseSettings(JSONObject in, SettingsSnapshot fallback) {
        SettingsSnapshot out = fallback.copy();
        if (in == null) return out;
        out.themeMode = SettingLimits.clamp(in.optInt("themeMode", fallback.themeMode),
                SettingLimits.MIN_THEME_MODE, SettingLimits.MAX_THEME_MODE);
        out.colorScheme = SettingLimits.clamp(in.optInt("colorScheme", fallback.colorScheme),
                SettingLimits.MIN_COLOR_SCHEME, SettingLimits.MAX_COLOR_SCHEME);
        out.fontSize = SettingLimits.clampFontSize(
                in.optInt("fontSize", fallback.fontSize));
        float spacing = (float) in.optDouble("lineSpacing", fallback.lineSpacing);
        if (Float.isNaN(spacing)) spacing = 1.5f;
        out.lineSpacing = SettingLimits.clampLineSpacing(spacing);
        out.paragraphSpacing = SettingLimits.clamp(
                in.optInt("paragraphSpacing", fallback.paragraphSpacing),
                SettingLimits.MIN_PARAGRAPH_SPACING, SettingLimits.MAX_PARAGRAPH_SPACING);
        out.firstLineIndent = SettingLimits.clampFirstLineIndent(
                in.optInt("firstLineIndent", fallback.firstLineIndent));
        out.fontFamily = SettingLimits.clamp(in.optInt("fontFamily", fallback.fontFamily),
                SettingLimits.MIN_FONT_FAMILY, SettingLimits.MAX_FONT_FAMILY);
        out.paperStyle = SettingLimits.clamp(in.optInt("paperStyle", fallback.paperStyle),
                SettingLimits.MIN_PAPER_STYLE, SettingLimits.MAX_PAPER_STYLE);
        out.dailyGoal = SettingLimits.clamp(in.optInt("dailyGoal", fallback.dailyGoal),
                SettingLimits.MIN_DAILY_GOAL, SettingLimits.MAX_DAILY_GOAL);
        out.autoSave = in.optBoolean("autoSave", fallback.autoSave);
        out.animationsEnabled = in.optBoolean("animationsEnabled", fallback.animationsEnabled);

        JSONObject motion = in.optJSONObject("motionFeatures");
        if (motion != null) {
            for (int i = 0; i < MotionFeature.COUNT; i++) {
                boolean fallbackValue = fallback.motionFeatures != null
                        && i < fallback.motionFeatures.length
                        && fallback.motionFeatures[i];
                out.motionFeatures[i] = motion.optBoolean(MotionFeature.PREF_KEYS[i],
                        fallbackValue);
            }
        }
        return out;
    }
}
