package com.mojian.writer.tests;

import com.mojian.writer.data.SettingLimits;
import com.mojian.writer.data.SettingsSnapshot;
import com.mojian.writer.data.storage.AtomicFiles;
import com.mojian.writer.data.storage.BackupJsonCodec;
import com.mojian.writer.data.storage.LibraryJsonCodec;
import com.mojian.writer.data.storage.StatsJsonCodec;
import com.mojian.writer.model.Book;
import com.mojian.writer.model.BookVersion;
import com.mojian.writer.model.Chapter;
import com.mojian.writer.model.MotionFeature;
import com.mojian.writer.model.OutlineScene;
import com.mojian.writer.model.SettingItem;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.List;

/** Fixture-backed safety net for library, stats and backup format evolution. */
public final class StorageMigrationTest {
    public static void main(String[] args) throws Exception {
        legacyLibraryMigratesAndRoundTrips();
        futureLibraryRejectedAndMalformedRejected();
        legacyStatsReadsAndRoundTrips();
        backupV1ImportsAndV2RoundTrips();
        backupPartialUsesFallbackAndClamps();
        backupValidationAndFutureVersionRejected();
        atomicFilesKeepBackupAndEnforceLimit();
        System.out.println("StorageMigrationTest: OK");
    }

    private static void legacyLibraryMigratesAndRoundTrips() throws Exception {
        String raw = TestSupport.readFixture("library-v1.json");
        List<Book> books = LibraryJsonCodec.decode(raw);
        TestSupport.eqInt(2, books.size(), "legacy library book count");

        Book first = books.get(0);
        TestSupport.eq("legacy-book-1", first.id, "book id");
        TestSupport.eq("旧日手记", first.title, "book title");
        TestSupport.eq("悬疑 · 都市", first.genre, "compound genre");
        TestSupport.eq("旧格式作品", first.description, "book description");
        TestSupport.eqInt(2, first.coverStyle, "cover style");
        TestSupport.eqInt(Book.STATUS_COMPLETED, first.status, "book status");
        TestSupport.eqLong(1700000000000L, first.createdAt, "book createdAt");
        TestSupport.eqLong(1700003600000L, first.updatedAt, "book updatedAt");
        TestSupport.eqInt(2, first.chapters.size(), "chapter count");
        Chapter ch1 = first.chapters.get(0);
        TestSupport.eq("雨夜里，\n旧港的灯亮了。", ch1.content, "chapter content");
        TestSupport.eqInt(11, ch1.wordCount(), "chapter word count");
        TestSupport.eq("未命名章节", first.chapters.get(1).displayTitle(),
                "blank chapter display title");
        TestSupport.eqInt(2, first.outline.size(), "outline count");
        OutlineScene scene = first.outline.get(0);
        TestSupport.eq("legacy-ch-1", scene.chapterId, "scene chapter link");
        TestSupport.eqInt(OutlineScene.STATUS_DRAFTING, scene.status, "scene status");
        TestSupport.check(first.outline.get(1).chapterId == null,
                "empty chapterId migrates to null");
        TestSupport.eqInt(1, first.settingItems.size(), "setting item count");
        SettingItem item = first.settingItems.get(0);
        TestSupport.eq("林夏", item.name, "setting name");
        TestSupport.eqInt(SettingItem.CATEGORY_CHARACTER, item.category, "setting category");
        TestSupport.eqInt(1, first.versions.size(), "version count");
        BookVersion version = first.versions.get(0);
        TestSupport.eq("旧版本正文", version.content, "version content");

        Book second = books.get(1);
        TestSupport.eq("无章之书", second.title, "minimal book title");
        TestSupport.eq(Book.DEFAULT_GENRE, second.genre, "missing genre default");
        TestSupport.eq("", second.description, "missing description default");
        TestSupport.eqInt(1, second.coverStyle, "missing cover style uses index % 6");
        TestSupport.eqInt(Book.STATUS_ONGOING, second.status, "missing status default");
        TestSupport.eqInt(0, second.chapters.size(), "missing chapters default");
        TestSupport.eqInt(0, second.outline.size(), "missing outline default");
        TestSupport.eqInt(0, second.settingItems.size(), "missing settings default");
        TestSupport.eqInt(0, second.versions.size(), "missing versions default");

        JSONObject encoded = LibraryJsonCodec.encodeRoot(books);
        TestSupport.eqInt(2, encoded.optInt("schemaVersion", -1), "encoded library schemaVersion");
        JSONArray encodedBooks = encoded.optJSONArray("books");
        TestSupport.check(encodedBooks != null && encodedBooks.length() == 2,
                "encoded library keeps books array");
        JSONObject encodedFirst = encodedBooks.optJSONObject(0);
        TestSupport.eq("legacy-book-1", encodedFirst.optString("id"), "encoded book id");
        TestSupport.eq("旧日手记", encodedFirst.optString("title"), "encoded title");
        TestSupport.eq("悬疑 · 都市", encodedFirst.optString("genre"), "encoded genre");
        TestSupport.eq("旧格式作品", encodedFirst.optString("description"),
                "encoded description");
        TestSupport.eqInt(2, encodedFirst.optInt("coverStyle", -1), "encoded coverStyle");
        TestSupport.eqInt(1, encodedFirst.optInt("status", -1), "encoded status");
        TestSupport.eqLong(1700000000000L, encodedFirst.optLong("createdAt", 0),
                "encoded createdAt");
        TestSupport.eqLong(1700003600000L, encodedFirst.optLong("updatedAt", 0),
                "encoded updatedAt");
        JSONArray encodedChapters = encodedFirst.optJSONArray("chapters");
        TestSupport.eqInt(2, encodedChapters.length(), "encoded chapters");
        JSONObject encodedChapter = encodedChapters.optJSONObject(0);
        TestSupport.eq("legacy-ch-1", encodedChapter.optString("id"), "encoded chapter id");
        TestSupport.eq("雨夜里，\n旧港的灯亮了。", encodedChapter.optString("content"),
                "encoded chapter content");
        TestSupport.eqLong(1700000300000L, encodedChapter.optLong("updatedAt", 0),
                "encoded chapter updatedAt");
        JSONArray encodedOutline = encodedFirst.optJSONArray("outline");
        TestSupport.eqInt(2, encodedOutline.length(), "encoded outline");
        JSONObject encodedScene = encodedOutline.optJSONObject(0);
        TestSupport.eq("legacy-scene-1", encodedScene.optString("id"),
                "encoded scene id");
        TestSupport.eq("雨夜来信", encodedScene.optString("summary"),
                "encoded scene summary");
        TestSupport.eqInt(1, encodedScene.optInt("status", -1), "encoded scene status");
        TestSupport.eq("legacy-ch-1", encodedScene.optString("chapterId"),
                "encoded scene chapterId");
        JSONArray encodedItems = encodedFirst.optJSONArray("settingItems");
        TestSupport.eqInt(1, encodedItems.length(), "encoded settingItems");
        JSONObject encodedItem = encodedItems.optJSONObject(0);
        TestSupport.eq("林夏", encodedItem.optString("name"), "encoded item name");
        TestSupport.eqInt(0, encodedItem.optInt("category", -1), "encoded item category");
        JSONArray encodedVersions = encodedFirst.optJSONArray("versions");
        TestSupport.eqInt(1, encodedVersions.length(), "encoded versions");
        JSONObject encodedVersion = encodedVersions.optJSONObject(0);
        TestSupport.eq("legacy-ver-1", encodedVersion.optString("id"),
                "encoded version id");
        TestSupport.eq("初稿", encodedVersion.optString("note"), "encoded version note");
        TestSupport.eq("旧版本正文", encodedVersion.optString("content"),
                "encoded version content");

        List<Book> roundTripped = LibraryJsonCodec.decode(encoded.toString());
        TestSupport.eqInt(2, roundTripped.size(), "roundtrip book count");
        TestSupport.eq("旧日手记", roundTripped.get(0).title, "roundtrip title");
        TestSupport.eqInt(11, roundTripped.get(0).chapters.get(0).wordCount(),
                "roundtrip word count");
        TestSupport.eq("旧版本正文", roundTripped.get(0).versions.get(0).content,
                "roundtrip version content");
    }

    private static void futureLibraryRejectedAndMalformedRejected() throws Exception {
        TestSupport.expectThrows(IOException.class,
                () -> LibraryJsonCodec.decode("{\"schemaVersion\":999,\"books\":[]}"),
                "future library schema must not be silently loaded");
        TestSupport.expectThrows(IOException.class,
                () -> LibraryJsonCodec.decode("{not-json"),
                "malformed library must fail");
        TestSupport.expectThrows(IOException.class,
                () -> LibraryJsonCodec.decode("{\"schemaVersion\":2}"),
                "library without books array must fail");
        List<Book> unknownFields = LibraryJsonCodec.decode(
                "{\"schemaVersion\":2,\"futureField\":true,\"books\":[]}");
        TestSupport.check(unknownFields.isEmpty(),
                "unknown fields are ignored for forward compatibility");
    }

    private static void legacyStatsReadsAndRoundTrips() throws Exception {
        String raw = TestSupport.readFixture("stats-v1.json");
        LinkedHashMap<String, Integer> stats = StatsJsonCodec.decode(raw);
        TestSupport.eqInt(4, stats.size(), "legacy stats entries");
        TestSupport.eqInt(0, stats.get("2025-12-18"), "zero entry preserved");
        TestSupport.eqInt(120, stats.get("2025-12-19"), "legacy stat 19");
        TestSupport.eqInt(860, stats.get("2025-12-20"), "legacy stat 20");
        TestSupport.eqInt(0, stats.get("2025-12-21"), "zero entry preserved");

        JSONObject encoded = StatsJsonCodec.encode(stats);
        TestSupport.check(!encoded.has("schemaVersion"),
                "stats keeps legacy flat shape for old readers");
        TestSupport.eqInt(4, StatsJsonCodec.entryCount(encoded), "stats entry count");
        LinkedHashMap<String, Integer> again = StatsJsonCodec.decode(encoded.toString());
        TestSupport.eq(stats, again, "stats roundtrip equality");

        LinkedHashMap<String, Integer> empty = StatsJsonCodec.decode("{}");
        TestSupport.check(empty.isEmpty(), "empty stats object decodes to empty map");
        LinkedHashMap<String, Integer> negative = StatsJsonCodec.decode("{\"2025-01-01\":-5}");
        TestSupport.eqInt(0, negative.get("2025-01-01"), "negative stats clamp to zero");
    }

    private static void backupV1ImportsAndV2RoundTrips() throws Exception {
        SettingsSnapshot fallback = SettingsSnapshot.defaults();
        fallback.themeMode = 1;
        fallback.colorScheme = 4;
        fallback.fontSize = 17;
        fallback.lineSpacing = 1.6f;
        fallback.paragraphSpacing = 1;
        fallback.firstLineIndent = 2;
        fallback.fontFamily = 1;
        fallback.paperStyle = 2;
        fallback.dailyGoal = 2000;
        fallback.autoSave = true;
        fallback.animationsEnabled = true;
        fallback.motionFeatures[MotionFeature.THEME_TRANSITIONS] = false;
        fallback.motionFeatures[MotionFeature.CONTROLS] = false;

        String raw = TestSupport.readFixture("backup-v1.json");
        BackupJsonCodec.Document doc = BackupJsonCodec.decode(raw, fallback);
        TestSupport.eqInt(2, doc.version, "v1 backup migrates to current version");
        TestSupport.eqInt(1, doc.books.size(), "backup book count");
        Book book = doc.books.get(0);
        TestSupport.eq("backup-book-1", book.id, "backup book id");
        TestSupport.eqInt(1, book.chapters.size(), "backup chapters");
        TestSupport.eqInt(1, book.outline.size(), "backup outline");
        TestSupport.eqInt(1, book.settingItems.size(), "backup setting items");
        TestSupport.eqInt(1, book.versions.size(), "backup versions");
        TestSupport.eqInt(2, doc.stats.size(), "backup stats");
        TestSupport.eqInt(2, doc.statsEntryCount, "backup stats entry count");
        TestSupport.eq("backup-book-1", doc.lastBook, "backup lastBook");
        TestSupport.eq("backup-ch-1", doc.lastChapter, "backup lastChapter");

        TestSupport.eqInt(2, doc.settings.themeMode, "backup theme mode");
        TestSupport.eqInt(3, doc.settings.colorScheme, "backup color scheme");
        TestSupport.eqInt(20, doc.settings.fontSize, "backup font size");
        TestSupport.near(1.7, doc.settings.lineSpacing, 0.0001, "backup line spacing");
        TestSupport.eqInt(2, doc.settings.paragraphSpacing, "backup paragraph spacing");
        TestSupport.eqInt(0, doc.settings.firstLineIndent, "backup indent");
        TestSupport.eqInt(2, doc.settings.fontFamily, "backup font family");
        TestSupport.eqInt(1, doc.settings.paperStyle, "backup paper");
        TestSupport.eqInt(1500, doc.settings.dailyGoal, "backup daily goal");
        TestSupport.check(!doc.settings.autoSave, "backup autosave");
        TestSupport.check(!doc.settings.animationsEnabled, "backup animations");
        TestSupport.check(!doc.settings.motionFeatures[MotionFeature.SCREEN_TRANSITIONS],
                "explicit motion feature false");
        TestSupport.check(!doc.settings.motionFeatures[MotionFeature.TAB_TRANSITIONS],
                "explicit motion feature false 2");
        TestSupport.check(doc.settings.motionFeatures[MotionFeature.OVERLAYS],
                "explicit motion feature true");
        TestSupport.check(!doc.settings.motionFeatures[MotionFeature.THEME_TRANSITIONS],
                "missing motion feature falls back to current value");
        TestSupport.check(!doc.settings.motionFeatures[MotionFeature.CONTROLS],
                "missing motion feature falls back to current value 2");
        TestSupport.check(doc.settings.motionFeatures[MotionFeature.SNACKBAR],
                "remaining motion feature falls back true");

        JSONObject encoded = BackupJsonCodec.encode(doc.books, doc.stats, doc.settings,
                doc.lastBook, doc.lastChapter, 1700009999000L);
        TestSupport.eq("mojian-backup", encoded.optString("format"), "backup format");
        TestSupport.eqInt(2, encoded.optInt("version", -1), "backup format version");
        TestSupport.eqInt(2, encoded.optInt("schemaVersion", -1), "backup library schema");
        TestSupport.eqInt(1, encoded.optInt("statsSchemaVersion", -1), "backup stats schema");
        TestSupport.eqLong(1700009999000L, encoded.optLong("exportedAt", 0), "backup exportedAt");
        TestSupport.check(encoded.optJSONArray("books") != null,
                "backup keeps top-level books for old readers");
        TestSupport.check(encoded.optJSONObject("stats") != null,
                "backup keeps top-level stats for old readers");
        JSONObject settingsJson = encoded.optJSONObject("settings");
        TestSupport.check(settingsJson != null, "backup keeps settings object");
        TestSupport.eqInt(2, settingsJson.optInt("themeMode", -1), "backup themeMode key");
        TestSupport.eqInt(3, settingsJson.optInt("colorScheme", -1),
                "backup colorScheme key");
        TestSupport.eqInt(20, settingsJson.optInt("fontSize", -1), "backup fontSize key");
        TestSupport.near(1.7, settingsJson.optDouble("lineSpacing", 0), 0.0001,
                "backup lineSpacing key");
        TestSupport.eqInt(2, settingsJson.optInt("paragraphSpacing", -1),
                "backup paragraphSpacing key");
        TestSupport.eqInt(0, settingsJson.optInt("firstLineIndent", -1),
                "backup firstLineIndent key");
        TestSupport.eqInt(2, settingsJson.optInt("fontFamily", -1),
                "backup fontFamily key");
        TestSupport.eqInt(1, settingsJson.optInt("paperStyle", -1), "backup paperStyle key");
        TestSupport.eqInt(1500, settingsJson.optInt("dailyGoal", -1),
                "backup dailyGoal key");
        TestSupport.check(!settingsJson.optBoolean("autoSave", true),
                "backup autoSave key");
        TestSupport.check(!settingsJson.optBoolean("animationsEnabled", true),
                "backup animationsEnabled key");
        JSONObject motion = settingsJson.optJSONObject("motionFeatures");
        TestSupport.check(motion != null, "backup writes motionFeatures");
        for (int i = 0; i < MotionFeature.COUNT; i++) {
            TestSupport.check(motion.has(MotionFeature.PREF_KEYS[i]),
                    "backup writes motion key " + MotionFeature.PREF_KEYS[i]);
        }

        SettingsSnapshot otherFallback = SettingsSnapshot.defaults();
        otherFallback.themeMode = 0;
        BackupJsonCodec.Document again = BackupJsonCodec.decode(encoded.toString(2),
                otherFallback);
        TestSupport.eqInt(1, again.books.size(), "v2 backup roundtrip books");
        TestSupport.eqInt(2, again.stats.size(), "v2 backup roundtrip stats");
        TestSupport.eqInt(2, again.settings.themeMode, "v2 backup roundtrip settings");
        TestSupport.eq("backup-ch-1", again.lastChapter, "v2 backup roundtrip route");
    }

    private static void backupPartialUsesFallbackAndClamps() throws Exception {
        SettingsSnapshot fallback = SettingsSnapshot.defaults();
        fallback.themeMode = 1;
        fallback.colorScheme = 4;
        fallback.fontSize = 17;
        fallback.lineSpacing = 1.6f;
        fallback.paragraphSpacing = 2;
        fallback.firstLineIndent = 2;
        fallback.fontFamily = 1;
        fallback.paperStyle = 2;
        fallback.dailyGoal = 2000;
        fallback.autoSave = false;
        fallback.animationsEnabled = false;
        fallback.motionFeatures[MotionFeature.LIST_DATA] = false;
        fallback.motionFeatures[MotionFeature.SNACKBAR] = false;

        String raw = TestSupport.readFixture("backup-v1-partial.json");
        BackupJsonCodec.Document doc = BackupJsonCodec.decode(raw, fallback);
        TestSupport.eqInt(0, doc.books.size(), "partial backup has no books");
        TestSupport.eqInt(1, doc.statsEntryCount, "zero-valued stat still counted by preview");
        TestSupport.eqInt(1, doc.stats.size(), "zero-valued stat key preserved in map");
        TestSupport.eqInt(22, doc.settings.fontSize, "font size clamped to max");
        TestSupport.near(1.9, doc.settings.lineSpacing, 0.0001, "line spacing clamped to max");
        TestSupport.eqInt(0, doc.settings.firstLineIndent, "indent normalized to 0/2");
        TestSupport.eqInt(5000, doc.settings.dailyGoal, "daily goal clamped to max");
        TestSupport.eqInt(1, doc.settings.themeMode, "missing theme uses fallback");
        TestSupport.eqInt(4, doc.settings.colorScheme, "missing scheme uses fallback");
        TestSupport.eqInt(2, doc.settings.paragraphSpacing, "missing paragraph uses fallback");
        TestSupport.eqInt(1, doc.settings.fontFamily, "missing family uses fallback");
        TestSupport.eqInt(2, doc.settings.paperStyle, "missing paper uses fallback");
        TestSupport.check(!doc.settings.autoSave, "missing autosave uses fallback");
        TestSupport.check(!doc.settings.animationsEnabled, "missing animations uses fallback");
        TestSupport.check(!doc.settings.motionFeatures[MotionFeature.LIST_DATA],
                "missing motion object uses fallback per key");
        TestSupport.check(!doc.settings.motionFeatures[MotionFeature.SNACKBAR],
                "missing motion object uses fallback per key 2");
        TestSupport.check(doc.settings.motionFeatures[MotionFeature.OVERLAYS],
                "other motion fallback values stay intact");
    }

    private static void backupValidationAndFutureVersionRejected() throws Exception {
        SettingsSnapshot fallback = SettingsSnapshot.defaults();
        BackupJsonCodec.Document unversioned = BackupJsonCodec.decode(
                "{\"format\":\"mojian-backup\",\"books\":[],\"stats\":{}}", fallback);
        TestSupport.eqInt(2, unversioned.version,
                "backup without version is treated as legacy and migrated");
        TestSupport.expectThrows(IOException.class,
                () -> BackupJsonCodec.decode("", fallback), "empty backup rejected");
        TestSupport.expectThrows(IOException.class,
                () -> BackupJsonCodec.decode("{bad", fallback), "malformed backup rejected");
        TestSupport.expectThrows(IOException.class,
                () -> BackupJsonCodec.decode(
                        "{\"format\":\"other\",\"books\":[]}", fallback),
                "foreign backup format rejected");
        TestSupport.expectThrows(IOException.class,
                () -> BackupJsonCodec.decode("{\"format\":\"mojian-backup\"}", fallback),
                "backup without books rejected");
        TestSupport.expectThrows(IOException.class,
                () -> BackupJsonCodec.decode(
                        "{\"format\":\"mojian-backup\",\"version\":999,\"books\":[]}",
                        fallback),
                "future backup version rejected");
        TestSupport.expectThrows(IOException.class,
                () -> BackupJsonCodec.decode(
                        "{\"format\":\"mojian-backup\",\"version\":2,"
                                + "\"schemaVersion\":999,\"books\":[]}", fallback),
                "future embedded library schema rejected");
    }

    private static void atomicFilesKeepBackupAndEnforceLimit() throws Exception {
        File dir = Files.createTempDirectory("mojian-atomic-test").toFile();
        File target = new File(dir, "library.json");
        AtomicFiles.writeText(target, "first");
        TestSupport.eq("first", AtomicFiles.readText(target), "first atomic write");
        TestSupport.check(!AtomicFiles.tempOf(target).exists(), "temp file cleaned up");

        AtomicFiles.writeText(target, "second");
        TestSupport.eq("second", AtomicFiles.readText(target), "second atomic write");
        TestSupport.check(AtomicFiles.backupOf(target).exists(), ".bak kept previous copy");
        TestSupport.eq("first", AtomicFiles.readText(AtomicFiles.backupOf(target)),
                ".bak content is previous version");

        // Simulate a torn primary write: loader must fall back to the .bak copy.
        Files.write(target.toPath(), "{broken".getBytes(StandardCharsets.UTF_8));
        PrintStream originalErr = System.err;
        ByteArrayOutputStream expectedLog = new ByteArrayOutputStream();
        System.setErr(new PrintStream(expectedLog));
        String recovered;
        try {
            recovered = AtomicFiles.loadWithBackup(target, text -> {
                if (text.startsWith("{")) throw new IOException("invalid json");
                return "parsed:" + text;
            });
        } finally {
            System.setErr(originalErr);
        }
        TestSupport.eq("parsed:first", recovered, "malformed primary falls back to .bak");
        TestSupport.check(AtomicFiles.loadWithBackup(new File(dir, "missing.json"),
                text -> text) == null, "missing primary does not load stale backup");

        AtomicFiles.deleteQuietly(target);
        AtomicFiles.deleteQuietly(AtomicFiles.backupOf(target));
        AtomicFiles.deleteQuietly(AtomicFiles.tempOf(target));
        TestSupport.check(!target.exists(), "deleteQuietly removes target");

        byte[] payload = "1234567890".getBytes(StandardCharsets.UTF_8);
        TestSupport.expectThrows(IOException.class,
                () -> AtomicFiles.readText(new ByteArrayInputStream(payload), 5),
                "backup size limit enforced");
        TestSupport.eq("1234567890",
                AtomicFiles.readText(new ByteArrayInputStream(payload), 10),
                "backup within size limit reads");

        // Remove temp directory when empty.
        //noinspection ResultOfMethodCallIgnored
        dir.delete();
    }
}
