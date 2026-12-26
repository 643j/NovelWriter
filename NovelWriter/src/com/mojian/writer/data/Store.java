package com.mojian.writer.data;

import android.content.Context;
import android.net.Uri;

import com.mojian.writer.data.ai.AiSettingsStore;
import com.mojian.writer.data.storage.AtomicFiles;
import com.mojian.writer.data.storage.BackupJsonCodec;
import com.mojian.writer.data.storage.LibraryJsonCodec;
import com.mojian.writer.data.storage.StatsJsonCodec;
import com.mojian.writer.data.storage.StorageSchema;
import com.mojian.writer.domain.ShelfQuery;
import com.mojian.writer.domain.WritingSession;
import com.mojian.writer.model.AiProfile;
import com.mojian.writer.model.Book;
import com.mojian.writer.model.BookVersion;
import com.mojian.writer.model.Chapter;
import com.mojian.writer.model.OutlineScene;
import com.mojian.writer.model.SettingItem;

import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Local-first storage facade for books, chapters, writing statistics,
 * preferences, exports and backups.
 *
 * <p>Persistence details live behind the {@code data.storage} codecs,
 * {@link SettingsRepository} and {@link ExportRepository}. This class keeps the
 * state and mutation API used by the UI unchanged so screens stay decoupled
 * from file formats and migration logic.</p>
 */
public class Store implements WritingSession.DailyStore {
    public static final int MIN_FONT_SIZE = SettingLimits.MIN_FONT_SIZE;
    public static final int MAX_FONT_SIZE = SettingLimits.MAX_FONT_SIZE;
    public static final float MIN_LINE_SPACING = SettingLimits.MIN_LINE_SPACING;
    public static final float MAX_LINE_SPACING = SettingLimits.MAX_LINE_SPACING;
    public static final int SORT_EDITED = ShelfQuery.SORT_EDITED;
    public static final int SORT_WORDS = ShelfQuery.SORT_WORDS;
    public static final int SORT_CREATED = ShelfQuery.SORT_CREATED;
    public static final int SORT_STATUS = ShelfQuery.SORT_STATUS;
    public static final String[] SORT_LABELS = {"最近编辑", "字数", "创建时间", "连载状态"};
    public static final String[] SORT_DESCRIPTIONS = {
            "按最近一次写作或修改时间排列",
            "字数多的作品排在前面",
            "最新创建的作品排在前面",
            "按连载中、已完结、暂停中分组"
    };
    private static final int MAX_VERSIONS_PER_BOOK = 50;

    private final SettingsRepository settings;
    private final AiSettingsStore aiSettings;
    private final ExportRepository exports;
    private final File libraryFile;
    private final File statsFile;
    private final List<Book> books = new ArrayList<>();
    private final LinkedHashMap<String, Integer> dailyWords = new LinkedHashMap<>();

    public Store(Context context) {
        Context app = context.getApplicationContext();
        this.settings = new SettingsRepository(app);
        this.aiSettings = new AiSettingsStore(app);
        this.exports = new ExportRepository(app);
        this.libraryFile = new File(app.getFilesDir(), StorageSchema.LIBRARY_FILE);
        this.statsFile = new File(app.getFilesDir(), StorageSchema.STATS_FILE);
        loadLibrary();
        loadStats();
        if (!settings.isSeeded()) {
            seedSampleData();
            settings.markSeeded();
            saveLibrary();
            saveStats();
        }
    }

    // ---------------------------------------------------------------- Books

    public List<Book> getBooks() {
        return books;
    }

    public List<Book> getBooksSorted() {
        return ShelfQuery.sortedByEdited(books);
    }

    /** Books on the shelf after applying the chosen status/genre filter and sort order. */
    public List<Book> getBooksFilteredSorted(int sortMode, int statusFilter, String genreFilter) {
        return ShelfQuery.filteredSorted(books, sortMode, statusFilter, genreFilter);
    }

    public Book findBook(String id) {
        if (id == null) return null;
        for (Book b : books) if (id.equals(b.id)) return b;
        return null;
    }

    public Chapter findChapter(Book book, String chapterId) {
        return book == null ? null : book.findChapter(chapterId);
    }

    public Book createBook(String title, String genre, String description) {
        return createBook(title, genre, description, Book.STATUS_ONGOING);
    }

    public Book createBook(String title, String genre, String description, int status) {
        long now = System.currentTimeMillis();
        Book b = new Book(UUID.randomUUID().toString(), title.trim(),
                genre == null || genre.trim().isEmpty() ? Book.DEFAULT_GENRE : genre.trim(),
                description == null ? "" : description.trim(),
                books.size() % 6, now, now);
        b.status = Book.clampStatus(status);
        books.add(b);
        saveLibrary();
        return b;
    }

    public void updateBook(Book book, String title, String genre, String description) {
        updateBook(book, title, genre, description, book.status);
    }

    public void updateBook(Book book, String title, String genre, String description, int status) {
        book.title = title.trim();
        book.genre = genre == null || genre.trim().isEmpty() ? Book.DEFAULT_GENRE : genre.trim();
        book.description = description == null ? "" : description.trim();
        book.status = Book.clampStatus(status);
        book.updatedAt = System.currentTimeMillis();
        saveLibrary();
    }

    public Chapter createChapter(Book book) {
        long now = System.currentTimeMillis();
        Chapter c = new Chapter(UUID.randomUUID().toString(),
                "第 " + (book.chapters.size() + 1) + " 章", "", now, now);
        book.chapters.add(c);
        book.updatedAt = now;
        saveLibrary();
        return c;
    }

    public void deleteBook(String bookId) {
        Book target = findBook(bookId);
        if (target == null) return;
        books.remove(target);
        settings.removeLastOpenedIfBook(bookId);
        saveLibrary();
    }

    public void deleteChapter(Book book, String chapterId) {
        if (book == null || book.chapters == null) return;
        for (int i = 0; i < book.chapters.size(); i++) {
            if (book.chapters.get(i).id.equals(chapterId)) {
                book.chapters.remove(i);
                book.updatedAt = System.currentTimeMillis();
                break;
            }
        }
        settings.removeLastChapterIf(chapterId);
        saveLibrary();
    }

    public void moveChapter(Book book, int index, int delta) {
        int target = index + delta;
        if (book == null || index < 0 || target < 0 || target >= book.chapters.size()) return;
        Chapter moved = book.chapters.remove(index);
        book.chapters.add(target, moved);
        book.updatedAt = System.currentTimeMillis();
        saveLibrary();
    }

    // -------------------------------------------------- Outline / settings / versions

    public OutlineScene createOutlineScene(Book book, int status) {
        if (book == null) return null;
        long now = System.currentTimeMillis();
        OutlineScene scene = new OutlineScene(UUID.randomUUID().toString(), "新场景", "",
                OutlineScene.clampStatus(status), null, now, now);
        book.outline.add(scene);
        book.updatedAt = now;
        saveLibrary();
        return scene;
    }

    public void updateOutlineScene(Book book, OutlineScene scene, String title, String summary,
                                   int status, String chapterId) {
        if (book == null || scene == null) return;
        long now = System.currentTimeMillis();
        scene.title = title == null ? "" : title.trim();
        scene.summary = summary == null ? "" : summary.trim();
        scene.status = OutlineScene.clampStatus(status);
        scene.chapterId = chapterId == null || chapterId.isEmpty() ? null : chapterId;
        scene.updatedAt = now;
        book.updatedAt = now;
        saveLibrary();
    }

    public void deleteOutlineScene(Book book, OutlineScene scene) {
        if (book == null || scene == null) return;
        if (book.outline.remove(scene)) {
            book.updatedAt = System.currentTimeMillis();
            saveLibrary();
        }
    }

    public SettingItem createSettingItem(Book book, int category) {
        if (book == null) return null;
        long now = System.currentTimeMillis();
        SettingItem item = new SettingItem(UUID.randomUUID().toString(), "新设定", "",
                SettingItem.clampCategory(category), now, now);
        book.settingItems.add(item);
        book.updatedAt = now;
        saveLibrary();
        return item;
    }

    public void updateSettingItem(Book book, SettingItem item, String name, String description,
                                  int category) {
        if (book == null || item == null) return;
        long now = System.currentTimeMillis();
        item.name = name == null ? "" : name.trim();
        item.description = description == null ? "" : description.trim();
        item.category = SettingItem.clampCategory(category);
        item.updatedAt = now;
        book.updatedAt = now;
        saveLibrary();
    }

    public void deleteSettingItem(Book book, SettingItem item) {
        if (book == null || item == null) return;
        if (book.settingItems.remove(item)) {
            book.updatedAt = System.currentTimeMillis();
            saveLibrary();
        }
    }

    public BookVersion createVersion(Book book, Chapter chapter, String note) {
        if (book == null || chapter == null) return null;
        long now = System.currentTimeMillis();
        BookVersion version = new BookVersion(UUID.randomUUID().toString(), chapter.id,
                chapter.displayTitle(),
                note == null || note.trim().isEmpty() ? "手动快照" : note.trim(),
                chapter.content == null ? "" : chapter.content, now);
        book.versions.add(0, version);
        while (book.versions.size() > MAX_VERSIONS_PER_BOOK) {
            book.versions.remove(book.versions.size() - 1);
        }
        book.updatedAt = now;
        saveLibrary();
        return version;
    }

    public void deleteVersion(Book book, BookVersion version) {
        if (book == null || version == null) return;
        if (book.versions.remove(version)) {
            book.updatedAt = System.currentTimeMillis();
            saveLibrary();
        }
    }

    /**
     * Restores a chapter from a saved version. The chapter's current content is
     * first snapshotted automatically, so a restore can always be undone.
     */
    public Chapter restoreVersion(Book book, BookVersion version) {
        if (book == null || version == null) return null;
        Chapter chapter = book.findChapter(version.chapterId);
        if (chapter == null) return null;
        String current = chapter.content == null ? "" : chapter.content;
        String target = version.content == null ? "" : version.content;
        if (!current.equals(target)) {
            createVersion(book, chapter, "恢复前自动备份");
        }
        chapter.setContent(target);
        long now = System.currentTimeMillis();
        chapter.updatedAt = now;
        book.updatedAt = now;
        saveLibrary();
        return chapter;
    }

    public void touchBook(Book book) {
        if (book != null) {
            book.updatedAt = System.currentTimeMillis();
            saveLibrary();
        }
    }

    public void setLastOpened(String bookId, String chapterId) {
        settings.setLastOpened(bookId, chapterId);
    }

    public String getLastBookId() {
        return settings.getLastBookId();
    }

    public String getLastChapterId() {
        return settings.getLastChapterId();
    }

    // ----------------------------------------------------------- Statistics

    private static String dateKey(LocalDate date) {
        return date.toString();
    }

    public int getDailyWords(LocalDate date) {
        Integer value = dailyWords.get(dateKey(date));
        return value == null ? 0 : value;
    }

    public void setDailyWords(LocalDate date, int count, boolean persist) {
        dailyWords.put(dateKey(date), Math.max(0, count));
        if (persist) saveStats();
    }

    public int[] last7Days() {
        LocalDate today = LocalDate.now();
        int[] values = new int[7];
        for (int i = 0; i < 7; i++) {
            values[i] = getDailyWords(today.minusDays(6 - i));
        }
        return values;
    }

    public int weekTotal() {
        int sum = 0;
        for (int v : last7Days()) sum += v;
        return sum;
    }

    public int getStreak() {
        LocalDate day = LocalDate.now();
        if (getDailyWords(day) == 0) day = day.minusDays(1);
        int streak = 0;
        while (getDailyWords(day) > 0) {
            streak++;
            day = day.minusDays(1);
        }
        return streak;
    }

    public int getWritingDays() {
        int count = 0;
        for (Integer v : dailyWords.values()) if (v != null && v > 0) count++;
        return count;
    }

    public int getRecordedWords() {
        int total = 0;
        for (Integer v : dailyWords.values()) if (v != null) total += Math.max(0, v);
        return total;
    }

    /** Average words per active writing day across all recorded statistics. */
    public int getAveragePerWritingDay() {
        int days = getWritingDays();
        return days == 0 ? 0 : Math.round(getRecordedWords() / (float) days);
    }

    public int getTotalWords() {
        int total = 0;
        for (Book b : books) total += b.wordCount();
        return total;
    }

    public int getTotalChapters() {
        int total = 0;
        for (Book b : books) total += b.chapters.size();
        return total;
    }

    // ------------------------------------------------------------- Settings

    public int getThemeMode() { return settings.getThemeMode(); }
    public void setThemeMode(int mode) { settings.setThemeMode(mode); }

    public int getColorScheme() { return settings.getColorScheme(); }
    public void setColorScheme(int scheme) { settings.setColorScheme(scheme); }

    public int getFontSize() { return settings.getFontSize(); }
    public void setFontSize(int size) { settings.setFontSize(size); }

    public float getLineSpacing() { return settings.getLineSpacing(); }
    public void setLineSpacing(float spacing) { settings.setLineSpacing(spacing); }

    public int getParagraphSpacing() { return settings.getParagraphSpacing(); }
    public void setParagraphSpacing(int mode) { settings.setParagraphSpacing(mode); }

    public int getFirstLineIndent() { return settings.getFirstLineIndent(); }
    public void setFirstLineIndent(int chars) { settings.setFirstLineIndent(chars); }

    public int getFontFamily() { return settings.getFontFamily(); }
    public void setFontFamily(int family) { settings.setFontFamily(family); }

    public int getPaperStyle() { return settings.getPaperStyle(); }
    public void setPaperStyle(int style) { settings.setPaperStyle(style); }

    public int getDailyGoal() { return settings.getDailyGoal(); }
    public void setDailyGoal(int goal) { settings.setDailyGoal(goal); }

    public boolean isAutoSave() { return settings.isAutoSave(); }
    public void setAutoSave(boolean enabled) { settings.setAutoSave(enabled); }

    /** Global UI motion preference; false skips all decorative transitions. */
    public boolean isAnimationsEnabled() { return settings.isAnimationsEnabled(); }
    public void setAnimationsEnabled(boolean enabled) { settings.setAnimationsEnabled(enabled); }

    public boolean isMotionFeatureEnabled(int feature) {
        return settings.isMotionFeatureEnabled(feature);
    }

    public void setMotionFeatureEnabled(int feature, boolean enabled) {
        settings.setMotionFeatureEnabled(feature, enabled);
    }

    public int getMotionFeatureCount() {
        return settings.getMotionFeatureCount();
    }

    // ------------------------------------------------------- Shelf preferences

    public int getShelfSort() { return settings.getShelfSort(); }
    public void setShelfSort(int sort) { settings.setShelfSort(sort); }

    public int getShelfFilterStatus() { return settings.getShelfFilterStatus(); }
    public void setShelfFilterStatus(int status) { settings.setShelfFilterStatus(status); }

    public String getShelfFilterGenre() { return settings.getShelfFilterGenre(); }
    public void setShelfFilterGenre(String genre) { settings.setShelfFilterGenre(genre); }

    // ------------------------------------------------------------ AI settings

    public java.util.List<AiProfile> getAiProfiles() { return aiSettings.getProfiles(); }
    public AiProfile getActiveAiProfile() { return aiSettings.getActiveProfile(); }
    public String getActiveAiProfileId() { return aiSettings.getActiveProfileId(); }
    public void saveAiProfile(AiProfile profile, boolean makeActive) {
        aiSettings.saveProfile(profile, makeActive);
    }
    public void setActiveAiProfile(String id) { aiSettings.setActiveProfileId(id); }
    public void deleteAiProfile(String id) { aiSettings.deleteProfile(id); }
    public boolean isAiConservative() { return aiSettings.isConservative(); }
    public void setAiConservative(boolean value) { aiSettings.setConservative(value); }
    public String getAiExtraPrompt() { return aiSettings.getExtraPrompt(); }
    public void setAiExtraPrompt(String value) { aiSettings.setExtraPrompt(value); }
    public boolean isAiReady() { return aiSettings.isReady(); }

    public void clearAll() {
        books.clear();
        dailyWords.clear();
        settings.clearNavigationAndMarkSeeded();
        // "Clear all" must not leave an older copy behind in .bak/.tmp files.
        AtomicFiles.deleteQuietly(libraryFile);
        AtomicFiles.deleteQuietly(statsFile);
        AtomicFiles.deleteQuietly(AtomicFiles.backupOf(libraryFile));
        AtomicFiles.deleteQuietly(AtomicFiles.tempOf(libraryFile));
        AtomicFiles.deleteQuietly(AtomicFiles.backupOf(statsFile));
        AtomicFiles.deleteQuietly(AtomicFiles.tempOf(statsFile));
        saveLibrary();
        saveStats();
    }

    /** Replaces the current library with the bundled demo novel and sample statistics. */
    public void restoreSamples() {
        books.clear();
        dailyWords.clear();
        seedSampleData();
        settings.markSeeded();
        saveLibrary();
        saveStats();
    }

    // ------------------------------------------------------------ Persistence

    public void saveLibrary() {
        saveLibraryWithResult();
    }

    /** Same atomic library write as saveLibrary(), reporting whether it succeeded. */
    public boolean saveLibraryWithResult() {
        try {
            JSONObject root = LibraryJsonCodec.encodeRoot(books);
            AtomicFiles.writeText(libraryFile, root.toString());
            return true;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    public void saveStats() {
        saveStatsWithResult();
    }

    /** Same stats write as saveStats(), reporting whether it succeeded. */
    public boolean saveStatsWithResult() {
        try {
            JSONObject root = StatsJsonCodec.encode(dailyWords);
            AtomicFiles.writeText(statsFile, root.toString());
            return true;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    private void loadLibrary() {
        List<Book> parsed = AtomicFiles.loadWithBackup(libraryFile, LibraryJsonCodec::decode);
        if (parsed != null) {
            books.clear();
            books.addAll(parsed);
        }
    }

    private void loadStats() {
        LinkedHashMap<String, Integer> parsed = AtomicFiles.loadWithBackup(
                statsFile, StatsJsonCodec::decode);
        if (parsed != null) {
            dailyWords.clear();
            dailyWords.putAll(parsed);
        }
    }

    // --------------------------------------------------------------- Export

    public String exportAll() throws IOException {
        StringBuilder sb = new StringBuilder();
        sb.append("墨笺 · 作品合集\n");
        sb.append("导出时间：").append(formatTime(System.currentTimeMillis())).append("\n");
        sb.append("共 ").append(books.size()).append(" 部作品，").append(getTotalWords()).append(" 字\n");
        for (Book b : books) {
            sb.append("\n\n========================================\n");
            appendBook(sb, b);
        }
        sb.append("\n\n—— 由 墨笺 导出 ——\n");
        return exports.exportText("墨笺作品_" + fileStamp() + ".txt", sb.toString());
    }

    public String exportBook(Book book) throws IOException {
        StringBuilder sb = new StringBuilder();
        appendBook(sb, book);
        sb.append("\n\n—— 由 墨笺 导出 ——\n");
        return exports.exportText(safeName(book.displayTitle()) + "_" + fileStamp() + ".txt",
                sb.toString());
    }

    public String exportChapter(Book book, Chapter chapter) throws IOException {
        StringBuilder sb = new StringBuilder();
        sb.append("《").append(book.displayTitle()).append("》\n");
        sb.append(chapter.displayTitle()).append("\n\n");
        sb.append(chapter.content == null ? "" : chapter.content);
        sb.append("\n");
        return exports.exportText(safeName(book.displayTitle()) + "_"
                + safeName(chapter.displayTitle()) + "_" + fileStamp() + ".txt", sb.toString());
    }

    private static void appendBook(StringBuilder sb, Book book) {
        sb.append("《").append(book.displayTitle()).append("》\n");
        sb.append("类型：").append(book.genre == null ? "其他" : book.genre).append("\n");
        sb.append("状态：").append(book.statusLabel()).append("\n");
        if (book.description != null && !book.description.trim().isEmpty()) {
            sb.append("简介：").append(book.description.trim()).append("\n");
        }
        sb.append("总字数：").append(book.wordCount()).append(" 字 · ")
                .append(book.chapters.size()).append(" 章\n");
        if (book.chapters.isEmpty()) {
            sb.append("\n（暂无章节）\n");
            return;
        }
        for (Chapter c : book.chapters) {
            sb.append("\n\n").append(c.displayTitle()).append("\n\n");
            sb.append(c.content == null ? "" : c.content);
        }
        sb.append("\n");
    }

    // --------------------------------------------------------------- Backup

    /** Writes a complete JSON backup: library, statistics, preferences and route. */
    public String exportBackup() throws IOException {
        try {
            JSONObject root = BackupJsonCodec.encode(books, dailyWords, settings.snapshot(),
                    settings.getLastBookId(), settings.getLastChapterId(),
                    System.currentTimeMillis());
            return exports.exportJson("墨笺备份_" + fileStamp() + ".json", root.toString(2));
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("生成备份失败：" + e.getMessage());
        }
    }

    /** A backup file discovered in the app's export folder. */
    public static final class BackupEntry {
        public final String name;
        public final long modifiedAt;
        public final long size;
        final Uri uri;
        final File file;

        BackupEntry(String name, long modifiedAt, long size, Uri uri, File file) {
            this.name = name;
            this.modifiedAt = modifiedAt;
            this.size = size;
            this.uri = uri;
            this.file = file;
        }
    }

    /** Lists JSON backups from 下载/墨笺 (API 29+) or the app documents folder. */
    public List<BackupEntry> listBackups() {
        List<BackupEntry> result = new ArrayList<>();
        for (ExportRepository.BackupFile file : exports.listBackups()) {
            result.add(new BackupEntry(file.name, file.modifiedAt, file.size,
                    file.uri, file.file));
        }
        return result;
    }

    public String readBackup(BackupEntry entry) throws IOException {
        if (entry == null) throw new IOException("备份不存在");
        return exports.readBackup(new ExportRepository.BackupFile(
                entry.name, entry.modifiedAt, entry.size, entry.uri, entry.file));
    }

    public static final class BackupInfo {
        public final int books;
        public final int chapters;
        public final int statsDays;

        BackupInfo(int books, int chapters, int statsDays) {
            this.books = books;
            this.chapters = chapters;
            this.statsDays = statsDays;
        }

        public String summary() {
            return books + " 部作品、" + chapters + " 个章节、" + statsDays + " 天写作记录";
        }
    }

    /** Validates a backup file without touching the live library. */
    public BackupInfo inspectBackup(String raw) throws IOException {
        BackupJsonCodec.Document doc = BackupJsonCodec.decode(raw, settings.snapshot());
        int chapters = 0;
        for (Book b : doc.books) chapters += b.chapters.size();
        return new BackupInfo(doc.books.size(), chapters, doc.statsEntryCount);
    }

    /**
     * Replaces the library, statistics and preferences with a previously
     * exported backup. All parsing completes before live state is changed.
     */
    public String importBackup(String raw) throws IOException {
        BackupJsonCodec.Document doc = BackupJsonCodec.decode(raw, settings.snapshot());

        books.clear();
        books.addAll(doc.books);
        dailyWords.clear();
        dailyWords.putAll(doc.stats);

        Book foundBook = findBook(doc.lastBook);
        Chapter foundChapter = foundBook == null ? null : foundBook.findChapter(doc.lastChapter);
        String routeBook = null;
        String routeChapter = null;
        if (foundBook != null && foundChapter != null) {
            routeBook = foundBook.id;
            routeChapter = foundChapter.id;
        } else if (foundBook != null && !foundBook.chapters.isEmpty()) {
            Chapter fallback = foundBook.latestChapter();
            routeBook = foundBook.id;
            routeChapter = fallback == null ? null : fallback.id;
        }
        settings.applyBackup(doc.settings, routeBook, routeChapter);
        saveLibrary();
        saveStats();

        int chapters = 0;
        for (Book b : books) chapters += b.chapters.size();
        return books.size() + " 部作品、" + chapters + " 个章节、"
                + dailyWords.size() + " 天记录";
    }

    // --------------------------------------------------------------- Helpers

    private static String safeName(String raw) {
        if (raw == null) return "未命名";
        String s = raw.replaceAll("[\\\\/:*?\"<>|\\r\\n\\t]", "_").trim();
        if (s.isEmpty()) s = "未命名";
        if (s.length() > 48) s = s.substring(0, 48);
        return s;
    }

    private static String fileStamp() {
        return new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.CHINA).format(new Date());
    }

    private static String formatTime(long millis) {
        return new SimpleDateFormat("yyyy年M月d日 HH:mm", Locale.CHINA).format(new Date(millis));
    }

    // ----------------------------------------------------------- Sample data

    private void seedSampleData() {
        long now = System.currentTimeMillis();
        long min = 60_000L;
        long hour = 60 * min;
        long day = 24 * hour;

        Book b1 = new Book("sample-book-1", "雾港来信", "悬疑 · 都市",
                "一封寄自十年前的信，让记者林夏重新走进被雾气笼罩的旧港。", 1,
                now - 8 * day, now - 12 * min);
        b1.chapters.add(new Chapter("sample-ch1-1", "第一章 雾中的来信",
                "十月的雾港，总是从傍晚开始起雾。\n\n"
                        + "林夏推开报社的玻璃门时，檐角的风铃正轻轻响了一下。前台的小姑娘叫住她，说有一封没有寄件人的信，在收发室里放了一整个下午。\n\n"
                        + "信封是旧式的牛皮纸，边角已经磨得发白。正面只写着四个字：林夏亲启。字迹瘦削，收笔处带着一点不自然的停顿，像是写信的人在努力克制什么。\n\n"
                        + "她认得这笔迹。\n\n"
                        + "十年前的那个冬天，父亲在旧港码头失踪。警方搜了三天，只找到一只被海水泡胀的手电筒，和一本缺了最后几页的采访笔记。从那以后，林夏再没有收到过任何与父亲有关的东西。\n\n"
                        + "她把信封翻过来，封口处有一道极细的折痕，像是被人反复打开又合上。窗外的雾贴着玻璃慢慢流动，把整条街的灯都晕成了模糊的光团。\n\n"
                        + "信封里只有一张泛黄的船票，和短短一行字：\n\n"
                        + "“雾散之前，来旧港旅馆找我。”\n\n"
                        + "林夏把船票翻过来，背面印着日期——正是今天。\n\n"
                        + "她抓起外套往外走。身后，前台的小姑娘追了两步，又停下，像是忽然想起了什么：“林记者，送信的人说，让您别一个人去。”",
                now - 8 * day, now - 2 * hour));
        b1.chapters.add(new Chapter("sample-ch1-2", "第二章 旧港旅馆",
                "旧港旅馆在码头尽头的斜坡上，外墙爬满了潮湿的常春藤。\n\n"
                        + "林夏沿着石阶往上走，路灯在雾里晕成一团团昏黄的光。旅馆的门虚掩着，门厅里没有人，只有一台老式挂钟在墙上不紧不慢地走着。\n\n"
                        + "她喊了一声，没有人应。\n\n"
                        + "柜台上的登记簿摊开着，纸页被潮气浸得发软。林夏低头去看，最近一页上写着一个熟悉的名字：林远舟。登记时间，是十年前的那个冬天。\n\n"
                        + "她的指尖有些发凉。\n\n"
                        + "门厅角落里摆着一只玻璃鱼缸，里面的水早已干涸，缸底积着薄薄一层灰。林夏记得小时候来过这里，父亲总会给她买一瓶橘子汽水，然后坐在靠窗的位置和老板下棋。那时的旅馆还很亮堂，窗台上摆着一排开得正好的天竺葵。\n\n"
                        + "如今窗台空着，只剩下一圈浅浅的印子。\n\n"
                        + "走廊深处传来开门的声音。一个穿灰色风衣的男人站在楼梯口，手里提着一盏煤油灯。灯光照亮他半边脸，也照亮了他胸前那枚旧报社的徽章。\n\n"
                        + "“你终于来了。”他说，“我等你很久了。”\n\n"
                        + "林夏握紧了口袋里的船票。男人的目光越过她，落在门外翻涌的雾上，像是在确认有没有人跟来。",
                now - 7 * day, now - 42 * min));
        b1.chapters.add(new Chapter("sample-ch1-3", "第三章 没有寄件人的邮票",
                "男人自称姓周，是父亲当年的同事。\n\n"
                        + "他带林夏上了三楼最里面的房间。屋里只有一张木桌、两把椅子，墙上钉满了旧报纸和港口地图。地图上，十几条红线从码头出发，最后都汇向海中央的一个小岛。\n\n"
                        + "“你父亲不是失踪。”周叔把煤油灯放在桌上，“他是去查一件事，查到一半，有人不想让他回来。”\n\n"
                        + "林夏盯着地图，忽然发现右下角贴着一枚邮票。邮票上的图案是一座灯塔，颜色已经褪得几乎看不清了。\n\n"
                        + "“这封信是你寄的？”她问。\n\n"
                        + "周叔摇了摇头：“不是我。今天早上，我在门缝里发现的。信封上写着你的名字，里面还有这个。”\n\n"
                        + "他推过来一张照片。照片上，年轻的林远舟站在码头边，身后停着一艘漆成深蓝色的小船。船头挂着两盏灯，其中一盏没有亮。照片背面有一行字，墨迹很新：\n\n"
                        + "“别相信第一个来找你的人。”\n\n"
                        + "房间里安静下来，只有煤油灯芯偶尔发出细小的噼啪声。林夏把照片翻回正面，忽然意识到，父亲脚边的水面上，还映着另一个人的影子。",
                now - 7 * day, now - 12 * min));

        Book b2 = new Book("sample-book-2", "星海拾遗", "科幻 · 冒险",
                "在群星熄灭之前，拾荒者阿澈捡到了一段来自未来的记忆。", 3,
                now - 5 * day, now - 26 * hour);
        b2.chapters.add(new Chapter("sample-ch2-1", "第一章 漂流瓶",
                "回收船“白鲸号”在第七星区漂流了整整四十天，货舱里除了几块废弃的推进器，什么也没有。\n\n"
                        + "阿澈关掉警报器，准备结束今天的扫描。就在这时，雷达边缘亮起一个微弱的光点。它没有航线，也没有识别码，像一只被人遗忘在宇宙里的漂流瓶。\n\n"
                        + "“又是什么破铜烂铁？”船长老陈在通讯器里打了个哈欠。\n\n"
                        + "“不像。”阿澈把画面放大。光点外面裹着一层古老的隔热壳，表面刻着已经停用的联邦编号。他算了算年代，呼吸忽然慢了一拍——这艘小船，至少漂了三百年。\n\n"
                        + "靠近之后，他们发现那是一只旧时代的休眠舱。\n\n"
                        + "舱门打开时，冷白色的雾气缓缓散开。里面躺着一个女孩，睫毛上结着细小的霜。她的胸口别着一枚金属铭牌，上面刻着一个日期——那是三百年后的日期。\n\n"
                        + "女孩睁开眼睛，看着阿澈，说的第一句话是：\n\n"
                        + "“你们不该在这里。”\n\n"
                        + "白鲸号的警报在下一秒响了起来。舷窗外，原本空无一物的星域里，缓缓亮起了一排陌生的航灯。",
                now - 5 * day, now - 30 * hour));
        b2.chapters.add(new Chapter("sample-ch2-2", "第二章 熄灭的星图",
                "女孩叫弥，她带来的星图里，整个银河只剩下零星的几处光点。\n\n"
                        + "“这是三百年后的天空。”弥指着全息投影说，“恒星不是同时熄灭的。它们按照某种规律，一颗接一颗地消失。”\n\n"
                        + "阿澈放大星图，发现那些熄灭的坐标连在一起，像一行被写进宇宙里的文字。\n\n"
                        + "白鲸号的通讯器突然响了。船长老陈的声音从扬声器里传出来，带着电流的杂音：\n\n"
                        + "“阿澈，立刻把那东西扔出船外。重复，立刻。”\n\n"
                        + "弥却握住了他的手腕。她的手很凉，力气却大得惊人。\n\n"
                        + "“如果你现在关掉它，”她轻声说，“就再也没有人记得它们曾经亮过。”\n\n"
                        + "阿澈看向舷窗。远处的航灯已经连成一条笔直的线，正不紧不慢地朝白鲸号靠近。他忽然想起小时候在旧书里看到的一句话：宇宙最安静的时候，往往不是空无一物，而是所有声音都在赶来的路上。\n\n"
                        + "他伸手按下了星图的保存键。",
                now - 5 * day, now - 26 * hour));

        Book b3 = new Book("sample-book-3", "山茶花开时", "治愈 · 日常",
                "一间开在巷子深处的花店，和那些被花香轻轻接住的人。", 0,
                now - 12 * day, now - 3 * day);
        b3.chapters.add(new Chapter("sample-ch3-1", "第一章 巷口的雨",
                "梅雨季的午后，巷口的青石板被雨洗得发亮。\n\n"
                        + "许知意把最后一盆山茶搬进屋檐下，转身时，看见一个撑透明伞的女孩站在门口。她没有进来，只是望着窗台上那排白色的花发呆。\n\n"
                        + "“要进来避避雨吗？”许知意问。\n\n"
                        + "女孩点点头，收伞的时候，水珠顺着伞骨落了一地。她说自己刚从北方搬来，行李还没拆完，房间里空荡荡的，连一盆绿植也没有。\n\n"
                        + "许知意递给她一杯热茶，又挑了一盆最好养的山茶。\n\n"
                        + "“它不怕阴，也不用太费心。”她说，“等开花的时候，你就知道这里已经是家了。”\n\n"
                        + "女孩接过花盆，愣了很久，才轻轻笑了一下。\n\n"
                        + "雨停的时候，巷子里飘来隔壁面包店的黄油香。女孩抱着山茶走进夕阳里，走了几步又回头，朝花店挥了挥手。许知意低头整理被雨打湿的包装纸，忽然觉得，这个梅雨季好像也没有那么漫长了。",
                now - 12 * day, now - 3 * day));

        books.add(b1);
        books.add(b2);
        books.add(b3);

        int[] seededWeek = {80, 220, 0, 310, 200, 541, 860};
        LocalDate today = LocalDate.now();
        for (int i = 0; i < seededWeek.length; i++) {
            dailyWords.put(dateKey(today.minusDays(6 - i)), seededWeek[i]);
        }

        settings.setLastOpened(b1.id, b1.chapters.get(2).id);
    }
}
