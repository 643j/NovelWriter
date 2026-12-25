package com.mojian.writer.data;

import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import com.mojian.writer.model.Book;
import com.mojian.writer.model.BookVersion;
import com.mojian.writer.model.Chapter;
import com.mojian.writer.model.OutlineScene;
import com.mojian.writer.model.SettingItem;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Local-first storage for books, chapters, writing statistics and preferences. */
public class Store {
    private static final String PREFS = "mojian_prefs";
    private static final String KEY_THEME = "theme_mode";
    private static final String KEY_SCHEME = "color_scheme";
    private static final String KEY_FONT_SIZE = "font_size";
    private static final String KEY_LINE_SPACING = "line_spacing";
    private static final String KEY_PARAGRAPH_SPACING = "paragraph_spacing";
    private static final String KEY_FIRST_LINE_INDENT = "first_line_indent";
    private static final String KEY_FONT_FAMILY = "font_family";
    private static final String KEY_PAPER = "paper_style";
    private static final String KEY_SHELF_SORT = "shelf_sort";
    private static final String KEY_SHELF_FILTER_STATUS = "shelf_filter_status";
    private static final String KEY_SHELF_FILTER_GENRE = "shelf_filter_genre";
    private static final String KEY_GOAL = "daily_goal";
    private static final String KEY_AUTOSAVE = "autosave";
    private static final String KEY_ANIMATIONS = "animations_enabled";
    // Order must match Motion.FEATURE_* constants.
    private static final String[] MOTION_KEYS = {
            "motion_screen_transitions",
            "motion_tab_transitions",
            "motion_overlays",
            "motion_theme_transitions",
            "motion_list_data",
            "motion_cover_flight",
            "motion_press_nav",
            "motion_controls",
            "motion_snackbar"
    };
    private static final String KEY_LAST_BOOK = "last_book";
    private static final String KEY_LAST_CHAPTER = "last_chapter";
    private static final String KEY_SEEDED = "seeded";

    public static final int MIN_FONT_SIZE = 15;
    public static final int MAX_FONT_SIZE = 22;
    public static final float MIN_LINE_SPACING = 1.5f;
    public static final float MAX_LINE_SPACING = 1.9f;
    public static final int SORT_EDITED = 0;
    public static final int SORT_WORDS = 1;
    public static final int SORT_CREATED = 2;
    public static final int SORT_STATUS = 3;
    public static final String[] SORT_LABELS = {"最近编辑", "字数", "创建时间", "连载状态"};
    public static final String[] SORT_DESCRIPTIONS = {
            "按最近一次写作或修改时间排列",
            "字数多的作品排在前面",
            "最新创建的作品排在前面",
            "按连载中、已完结、暂停中分组"
    };
    private static final int MAX_VERSIONS_PER_BOOK = 50;

    private final Context context;
    private final SharedPreferences prefs;
    private final File libraryFile;
    private final File statsFile;
    private final List<Book> books = new ArrayList<>();
    private final LinkedHashMap<String, Integer> dailyWords = new LinkedHashMap<>();

    public Store(Context context) {
        this.context = context.getApplicationContext();
        this.prefs = this.context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        this.libraryFile = new File(this.context.getFilesDir(), "library.json");
        this.statsFile = new File(this.context.getFilesDir(), "stats.json");
        loadLibrary();
        loadStats();
        if (!prefs.getBoolean(KEY_SEEDED, false)) {
            seedSampleData();
            prefs.edit().putBoolean(KEY_SEEDED, true).apply();
            saveLibrary();
            saveStats();
        }
    }

    // ---------------------------------------------------------------- Books

    public List<Book> getBooks() {
        return books;
    }

    public List<Book> getBooksSorted() {
        List<Book> copy = new ArrayList<>(books);
        Collections.sort(copy, (a, b) -> Long.compare(b.updatedAt, a.updatedAt));
        return copy;
    }

    /** Books on the shelf after applying the chosen status/genre filter and sort order. */
    public List<Book> getBooksFilteredSorted(int sortMode, int statusFilter, String genreFilter) {
        List<Book> result = new ArrayList<>();
        for (Book b : books) {
            if (statusFilter >= 0 && b.status != statusFilter) continue;
            if (genreFilter != null && !genreFilter.isEmpty()) {
                String bookGenre = b.genre == null ? "其他" : b.genre;
                // Sample books use compound labels like "悬疑 · 都市"; a genre
                // filter should match any part of the label.
                if (!bookGenre.equals(genreFilter) && !bookGenre.contains(genreFilter)) {
                    continue;
                }
            }
            result.add(b);
        }
        final int sort = clampInt(sortMode, SORT_EDITED, SORT_STATUS);
        Collections.sort(result, (a, b) -> {
            switch (sort) {
                case SORT_WORDS: {
                    int c = Integer.compare(b.wordCount(), a.wordCount());
                    return c != 0 ? c : Long.compare(b.updatedAt, a.updatedAt);
                }
                case SORT_CREATED: {
                    int c = Long.compare(b.createdAt, a.createdAt);
                    return c != 0 ? c : b.displayTitle().compareTo(a.displayTitle());
                }
                case SORT_STATUS: {
                    int c = Integer.compare(Book.clampStatus(a.status), Book.clampStatus(b.status));
                    return c != 0 ? c : Long.compare(b.updatedAt, a.updatedAt);
                }
                default:
                    return Long.compare(b.updatedAt, a.updatedAt);
            }
        });
        return result;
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
                genre == null || genre.trim().isEmpty() ? "其他" : genre.trim(),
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
        book.genre = genre == null || genre.trim().isEmpty() ? "其他" : genre.trim();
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
        if (bookId.equals(prefs.getString(KEY_LAST_BOOK, null))) {
            prefs.edit().remove(KEY_LAST_BOOK).remove(KEY_LAST_CHAPTER).apply();
        }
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
        if (chapterId.equals(prefs.getString(KEY_LAST_CHAPTER, null))) {
            prefs.edit().remove(KEY_LAST_CHAPTER).apply();
        }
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

    public int getThemeMode() { return prefs.getInt(KEY_THEME, 0); }
    public void setThemeMode(int mode) { prefs.edit().putInt(KEY_THEME, mode).apply(); }

    public int getColorScheme() { return prefs.getInt(KEY_SCHEME, 0); }
    public void setColorScheme(int scheme) { prefs.edit().putInt(KEY_SCHEME, scheme).apply(); }

    public int getFontSize() {
        return clampInt(prefs.getInt(KEY_FONT_SIZE, 18), MIN_FONT_SIZE, MAX_FONT_SIZE);
    }

    public void setFontSize(int size) {
        prefs.edit().putInt(KEY_FONT_SIZE, clampInt(size, MIN_FONT_SIZE, MAX_FONT_SIZE)).apply();
    }

    public float getLineSpacing() {
        return clampFloat(prefs.getFloat(KEY_LINE_SPACING, 1.5f), MIN_LINE_SPACING, MAX_LINE_SPACING);
    }

    public void setLineSpacing(float spacing) {
        prefs.edit().putFloat(KEY_LINE_SPACING,
                clampFloat(spacing, MIN_LINE_SPACING, MAX_LINE_SPACING)).apply();
    }

    public int getParagraphSpacing() {
        return clampInt(prefs.getInt(KEY_PARAGRAPH_SPACING, 1), 0, 2);
    }

    public void setParagraphSpacing(int mode) {
        prefs.edit().putInt(KEY_PARAGRAPH_SPACING, clampInt(mode, 0, 2)).apply();
    }

    public int getFirstLineIndent() {
        return prefs.getInt(KEY_FIRST_LINE_INDENT, 2) >= 2 ? 2 : 0;
    }

    public void setFirstLineIndent(int chars) {
        prefs.edit().putInt(KEY_FIRST_LINE_INDENT, chars >= 2 ? 2 : 0).apply();
    }

    public int getFontFamily() {
        return clampInt(prefs.getInt(KEY_FONT_FAMILY, 0), 0, 3);
    }

    public void setFontFamily(int family) {
        prefs.edit().putInt(KEY_FONT_FAMILY, clampInt(family, 0, 3)).apply();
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
        if (feature < 0 || feature >= MOTION_KEYS.length) return true;
        return prefs.getBoolean(MOTION_KEYS[feature], true);
    }

    public void setMotionFeatureEnabled(int feature, boolean enabled) {
        if (feature < 0 || feature >= MOTION_KEYS.length) return;
        prefs.edit().putBoolean(MOTION_KEYS[feature], enabled).apply();
    }

    public int getMotionFeatureCount() {
        return MOTION_KEYS.length;
    }

    // ------------------------------------------------------- Shelf preferences

    public int getShelfSort() {
        return clampInt(prefs.getInt(KEY_SHELF_SORT, SORT_EDITED), SORT_EDITED, SORT_STATUS);
    }

    public void setShelfSort(int sort) {
        prefs.edit().putInt(KEY_SHELF_SORT, clampInt(sort, SORT_EDITED, SORT_STATUS)).apply();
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

    public void clearAll() {
        books.clear();
        dailyWords.clear();
        prefs.edit()
                .remove(KEY_LAST_BOOK)
                .remove(KEY_LAST_CHAPTER)
                .putBoolean(KEY_SEEDED, true)
                .apply();
        // "Clear all" must not leave an older copy behind in .bak/.tmp files.
        deleteQuietly(libraryFile);
        deleteQuietly(statsFile);
        deleteQuietly(new File(libraryFile.getParentFile(), libraryFile.getName() + ".bak"));
        deleteQuietly(new File(libraryFile.getParentFile(), libraryFile.getName() + ".tmp"));
        deleteQuietly(new File(statsFile.getParentFile(), statsFile.getName() + ".bak"));
        deleteQuietly(new File(statsFile.getParentFile(), statsFile.getName() + ".tmp"));
        saveLibrary();
        saveStats();
    }

    private static void deleteQuietly(File file) {
        if (file != null && file.exists()) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }

    /** Replaces the current library with the bundled demo novel and sample statistics. */
    public void restoreSamples() {
        books.clear();
        dailyWords.clear();
        seedSampleData();
        prefs.edit().putBoolean(KEY_SEEDED, true).apply();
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
            JSONObject root = new JSONObject();
            root.put("books", booksToJson());
            writeText(libraryFile, root.toString());
            return true;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    private JSONArray booksToJson() throws Exception {
        JSONArray arr = new JSONArray();
        for (Book b : books) {
            JSONObject bo = new JSONObject();
            bo.put("id", b.id);
            bo.put("title", b.title == null ? "" : b.title);
            bo.put("genre", b.genre == null ? "" : b.genre);
            bo.put("description", b.description == null ? "" : b.description);
            bo.put("coverStyle", b.coverStyle);
            bo.put("status", Book.clampStatus(b.status));
            bo.put("createdAt", b.createdAt);
            bo.put("updatedAt", b.updatedAt);
            JSONArray chapters = new JSONArray();
            for (Chapter c : b.chapters) {
                JSONObject co = new JSONObject();
                co.put("id", c.id);
                co.put("title", c.title == null ? "" : c.title);
                co.put("content", c.content == null ? "" : c.content);
                co.put("createdAt", c.createdAt);
                co.put("updatedAt", c.updatedAt);
                chapters.put(co);
            }
            bo.put("chapters", chapters);

            JSONArray outline = new JSONArray();
            for (OutlineScene scene : b.outline) {
                JSONObject so = new JSONObject();
                so.put("id", scene.id);
                so.put("title", scene.title == null ? "" : scene.title);
                so.put("summary", scene.summary == null ? "" : scene.summary);
                so.put("status", OutlineScene.clampStatus(scene.status));
                so.put("chapterId", scene.chapterId == null ? "" : scene.chapterId);
                so.put("createdAt", scene.createdAt);
                so.put("updatedAt", scene.updatedAt);
                outline.put(so);
            }
            bo.put("outline", outline);

            JSONArray items = new JSONArray();
            for (SettingItem item : b.settingItems) {
                JSONObject io = new JSONObject();
                io.put("id", item.id);
                io.put("name", item.name == null ? "" : item.name);
                io.put("description", item.description == null ? "" : item.description);
                io.put("category", SettingItem.clampCategory(item.category));
                io.put("createdAt", item.createdAt);
                io.put("updatedAt", item.updatedAt);
                items.put(io);
            }
            bo.put("settingItems", items);

            JSONArray versions = new JSONArray();
            for (BookVersion version : b.versions) {
                JSONObject vo = new JSONObject();
                vo.put("id", version.id);
                vo.put("chapterId", version.chapterId == null ? "" : version.chapterId);
                vo.put("chapterTitle", version.chapterTitle == null ? "" : version.chapterTitle);
                vo.put("note", version.note == null ? "" : version.note);
                vo.put("content", version.content == null ? "" : version.content);
                vo.put("createdAt", version.createdAt);
                versions.put(vo);
            }
            bo.put("versions", versions);
            arr.put(bo);
        }
        return arr;
    }

    public void saveStats() {
        saveStatsWithResult();
    }

    /** Same stats write as saveStats(), reporting whether it succeeded. */
    public boolean saveStatsWithResult() {
        try {
            writeText(statsFile, statsToJson().toString());
            return true;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    private JSONObject statsToJson() throws Exception {
        JSONObject root = new JSONObject();
        for (Map.Entry<String, Integer> e : dailyWords.entrySet()) {
            root.put(e.getKey(), e.getValue());
        }
        return root;
    }

    private void loadLibrary() {
        if (!libraryFile.exists()) return;
        if (loadLibraryFrom(libraryFile)) return;
        // A torn or malformed write should never take the whole library down:
        // fall back to the last known-good copy kept by writeText().
        File backup = new File(libraryFile.getParentFile(), libraryFile.getName() + ".bak");
        if (backup.exists()) loadLibraryFrom(backup);
    }

    private boolean loadLibraryFrom(File file) {
        try {
            String raw = readText(file);
            if (raw == null || raw.trim().isEmpty()) return false;
            JSONObject root = new JSONObject(raw);
            JSONArray arr = root.optJSONArray("books");
            if (arr == null) return false;
            List<Book> parsed = parseBooks(arr);
            books.clear();
            books.addAll(parsed);
            return true;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    private List<Book> parseBooks(JSONArray arr) {
        List<Book> parsed = new ArrayList<>();
        if (arr == null) return parsed;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject bo = arr.optJSONObject(i);
            if (bo == null) continue;
            Book b = new Book();
            b.id = bo.optString("id", UUID.randomUUID().toString());
            b.title = bo.optString("title", "未命名作品");
            b.genre = bo.optString("genre", "其他");
            b.description = bo.optString("description", "");
            b.coverStyle = bo.optInt("coverStyle", i % 6);
            b.status = Book.clampStatus(bo.optInt("status", Book.STATUS_ONGOING));
            b.createdAt = bo.optLong("createdAt", System.currentTimeMillis());
            b.updatedAt = bo.optLong("updatedAt", b.createdAt);

            JSONArray chapters = bo.optJSONArray("chapters");
            if (chapters != null) {
                for (int j = 0; j < chapters.length(); j++) {
                    JSONObject co = chapters.optJSONObject(j);
                    if (co == null) continue;
                    Chapter c = new Chapter();
                    c.id = co.optString("id", UUID.randomUUID().toString());
                    c.title = co.optString("title", "");
                    c.content = co.optString("content", "");
                    c.createdAt = co.optLong("createdAt", b.createdAt);
                    c.updatedAt = co.optLong("updatedAt", c.createdAt);
                    b.chapters.add(c);
                }
            }

            JSONArray outline = bo.optJSONArray("outline");
            if (outline != null) {
                for (int j = 0; j < outline.length(); j++) {
                    JSONObject so = outline.optJSONObject(j);
                    if (so == null) continue;
                    OutlineScene scene = new OutlineScene();
                    scene.id = so.optString("id", UUID.randomUUID().toString());
                    scene.title = so.optString("title", "");
                    scene.summary = so.optString("summary", "");
                    scene.status = OutlineScene.clampStatus(so.optInt("status", 0));
                    String linked = so.optString("chapterId", "");
                    scene.chapterId = linked.isEmpty() ? null : linked;
                    scene.createdAt = so.optLong("createdAt", b.createdAt);
                    scene.updatedAt = so.optLong("updatedAt", scene.createdAt);
                    b.outline.add(scene);
                }
            }

            JSONArray items = bo.optJSONArray("settingItems");
            if (items != null) {
                for (int j = 0; j < items.length(); j++) {
                    JSONObject io = items.optJSONObject(j);
                    if (io == null) continue;
                    SettingItem item = new SettingItem();
                    item.id = io.optString("id", UUID.randomUUID().toString());
                    item.name = io.optString("name", "");
                    item.description = io.optString("description", "");
                    item.category = SettingItem.clampCategory(io.optInt("category", 0));
                    item.createdAt = io.optLong("createdAt", b.createdAt);
                    item.updatedAt = io.optLong("updatedAt", item.createdAt);
                    b.settingItems.add(item);
                }
            }

            JSONArray versions = bo.optJSONArray("versions");
            if (versions != null) {
                for (int j = 0; j < versions.length(); j++) {
                    JSONObject vo = versions.optJSONObject(j);
                    if (vo == null) continue;
                    BookVersion version = new BookVersion();
                    version.id = vo.optString("id", UUID.randomUUID().toString());
                    version.chapterId = vo.optString("chapterId", "");
                    version.chapterTitle = vo.optString("chapterTitle", "");
                    version.note = vo.optString("note", "");
                    version.content = vo.optString("content", "");
                    version.createdAt = vo.optLong("createdAt", b.createdAt);
                    b.versions.add(version);
                }
            }
            parsed.add(b);
        }
        return parsed;
    }

    private void loadStats() {
        if (!statsFile.exists()) return;
        if (loadStatsFrom(statsFile)) return;
        File backup = new File(statsFile.getParentFile(), statsFile.getName() + ".bak");
        if (backup.exists()) loadStatsFrom(backup);
    }

    private boolean loadStatsFrom(File file) {
        try {
            String raw = readText(file);
            if (raw == null || raw.trim().isEmpty()) return false;
            LinkedHashMap<String, Integer> parsed = parseStats(new JSONObject(raw));
            dailyWords.clear();
            dailyWords.putAll(parsed);
            return true;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    private LinkedHashMap<String, Integer> parseStats(JSONObject root) {
        LinkedHashMap<String, Integer> parsed = new LinkedHashMap<>();
        if (root == null) return parsed;
        JSONArray names = root.names();
        if (names == null) return parsed;
        for (int i = 0; i < names.length(); i++) {
            String key = names.optString(i);
            if (key != null && !key.isEmpty()) {
                parsed.put(key, Math.max(0, root.optInt(key, 0)));
            }
        }
        return parsed;
    }

    /**
     * Writes via a same-directory temporary file and keeps the previous version
     * as .bak. A crash mid-save therefore leaves either the old file or the new
     * one intact instead of truncating library.json.
     */
    private static void writeText(File file, String text) throws IOException {
        File parent = file.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();
        File temp = parent == null ? new File(file.getName() + ".tmp")
                : new File(parent, file.getName() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(temp)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
            out.flush();
            try {
                out.getFD().sync();
            } catch (IOException ignored) {
                // Some virtual filesystems do not support fsync; the rename below
                // still gives us atomic replacement.
            }
        }
        File backup = parent == null ? new File(file.getName() + ".bak")
                : new File(parent, file.getName() + ".bak");
        if (file.exists()) {
            if (backup.exists()) backup.delete();
            if (!file.renameTo(backup)) backup = null;
        }
        if (!temp.renameTo(file)) {
            if (backup != null && backup.exists() && !file.exists()) backup.renameTo(file);
            temp.delete();
            throw new IOException("无法写入 " + file.getName());
        }
    }

    private static String readText(File file) throws IOException {
        try (FileInputStream in = new FileInputStream(file);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int n;
            while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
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
        return exportText("墨笺作品_" + fileStamp() + ".txt", sb.toString());
    }

    public String exportBook(Book book) throws IOException {
        StringBuilder sb = new StringBuilder();
        appendBook(sb, book);
        sb.append("\n\n—— 由 墨笺 导出 ——\n");
        return exportText(safeName(book.displayTitle()) + "_" + fileStamp() + ".txt", sb.toString());
    }

    public String exportChapter(Book book, Chapter chapter) throws IOException {
        StringBuilder sb = new StringBuilder();
        sb.append("《").append(book.displayTitle()).append("》\n");
        sb.append(chapter.displayTitle()).append("\n\n");
        sb.append(chapter.content == null ? "" : chapter.content);
        sb.append("\n");
        return exportText(safeName(book.displayTitle()) + "_" + safeName(chapter.displayTitle())
                + "_" + fileStamp() + ".txt", sb.toString());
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

    private String exportText(String filename, String content) throws IOException {
        String name = filename;
        if (!name.toLowerCase(Locale.ROOT).endsWith(".txt")) name += ".txt";
        return exportFile(name, content, "text/plain");
    }

    private String exportFile(String filename, String content, String mimeType) throws IOException {
        if (Build.VERSION.SDK_INT >= 29) {
            ContentValues values = new ContentValues();
            values.put(MediaStore.MediaColumns.DISPLAY_NAME, filename);
            values.put(MediaStore.MediaColumns.MIME_TYPE, mimeType);
            values.put(MediaStore.MediaColumns.RELATIVE_PATH,
                    Environment.DIRECTORY_DOWNLOADS + "/墨笺");
            Uri uri = context.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
            if (uri == null) throw new IOException("无法在下载目录创建文件");
            try (OutputStream out = context.getContentResolver().openOutputStream(uri)) {
                if (out == null) throw new IOException("无法打开导出文件");
                out.write(content.getBytes(StandardCharsets.UTF_8));
                out.flush();
            }
            return "下载/墨笺/" + filename;
        } else {
            File base = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS);
            if (base == null) base = context.getFilesDir();
            File dir = new File(base, "墨笺");
            if (!dir.exists() && !dir.mkdirs()) throw new IOException("无法创建导出目录");
            File target = new File(dir, filename);
            writeText(target, content);
            return target.getAbsolutePath();
        }
    }

    // --------------------------------------------------------------- Backup

    /** Writes a complete JSON backup: library, statistics, preferences and route. */
    public String exportBackup() throws IOException {
        try {
            JSONObject root = new JSONObject();
            root.put("format", "mojian-backup");
            root.put("version", 1);
            root.put("exportedAt", System.currentTimeMillis());
            root.put("books", booksToJson());
            root.put("stats", statsToJson());
            JSONObject settings = new JSONObject();
            settings.put("themeMode", getThemeMode());
            settings.put("colorScheme", getColorScheme());
            settings.put("fontSize", getFontSize());
            settings.put("lineSpacing", getLineSpacing());
            settings.put("paragraphSpacing", getParagraphSpacing());
            settings.put("firstLineIndent", getFirstLineIndent());
            settings.put("fontFamily", getFontFamily());
            settings.put("paperStyle", getPaperStyle());
            settings.put("dailyGoal", getDailyGoal());
            settings.put("autoSave", isAutoSave());
            settings.put("animationsEnabled", isAnimationsEnabled());
            JSONObject motion = new JSONObject();
            for (int i = 0; i < MOTION_KEYS.length; i++) {
                motion.put(MOTION_KEYS[i], isMotionFeatureEnabled(i));
            }
            settings.put("motionFeatures", motion);
            root.put("settings", settings);
            if (getLastBookId() != null) root.put("lastBook", getLastBookId());
            if (getLastChapterId() != null) root.put("lastChapter", getLastChapterId());
            return exportFile("墨笺备份_" + fileStamp() + ".json", root.toString(2),
                    "application/json");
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
        if (Build.VERSION.SDK_INT >= 29) {
            Uri collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI;
            String[] projection = new String[]{
                    MediaStore.MediaColumns._ID,
                    MediaStore.MediaColumns.DISPLAY_NAME,
                    MediaStore.MediaColumns.DATE_MODIFIED,
                    MediaStore.MediaColumns.SIZE
            };
            String selection = MediaStore.MediaColumns.RELATIVE_PATH + " LIKE ? AND "
                    + MediaStore.MediaColumns.DISPLAY_NAME + " LIKE ?";
            String[] args = new String[]{
                    "%" + Environment.DIRECTORY_DOWNLOADS + "/墨笺%", "%.json"
            };
            try (Cursor cursor = context.getContentResolver().query(collection, projection,
                    selection, args, MediaStore.MediaColumns.DATE_MODIFIED + " DESC")) {
                if (cursor != null) {
                    int idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID);
                    int nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME);
                    int dateCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED);
                    int sizeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE);
                    while (cursor.moveToNext() && result.size() < 20) {
                        long id = cursor.getLong(idCol);
                        String name = cursor.getString(nameCol);
                        if (name == null || !name.toLowerCase(Locale.ROOT).endsWith(".json")) continue;
                        result.add(new BackupEntry(name, cursor.getLong(dateCol) * 1000L,
                                cursor.getLong(sizeCol),
                                ContentUris.withAppendedId(collection, id), null));
                    }
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        } else {
            File base = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS);
            if (base == null) base = context.getFilesDir();
            File dir = new File(base, "墨笺");
            File[] files = dir.listFiles((d, name) ->
                    name != null && name.toLowerCase(Locale.ROOT).endsWith(".json"));
            if (files != null) {
                for (File f : files) {
                    result.add(new BackupEntry(f.getName(), f.lastModified(), f.length(), null, f));
                }
            }
            Collections.sort(result, (a, b) -> Long.compare(b.modifiedAt, a.modifiedAt));
        }
        return result;
    }

    public String readBackup(BackupEntry entry) throws IOException {
        if (entry == null) throw new IOException("备份不存在");
        if (entry.uri != null) {
            try (InputStream in = context.getContentResolver().openInputStream(entry.uri)) {
                if (in == null) throw new IOException("无法打开备份文件");
                return readStreamText(in);
            }
        }
        if (entry.file != null) return readText(entry.file);
        throw new IOException("无法读取备份文件");
    }

    private static String readStreamText(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int n;
        int total = 0;
        while ((n = in.read(buffer)) != -1) {
            total += n;
            if (total > 20 * 1024 * 1024) throw new IOException("备份文件超过 20 MB");
            out.write(buffer, 0, n);
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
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
        JSONObject root = parseBackupRoot(raw);
        List<Book> parsedBooks = parseBooks(root.optJSONArray("books"));
        int chapters = 0;
        for (Book b : parsedBooks) chapters += b.chapters.size();
        JSONObject stats = root.optJSONObject("stats");
        JSONArray names = stats == null ? null : stats.names();
        return new BackupInfo(parsedBooks.size(), chapters, names == null ? 0 : names.length());
    }

    /**
     * Replaces the library, statistics and preferences with a previously
     * exported backup. All parsing completes before live state is changed.
     */
    public String importBackup(String raw) throws IOException {
        JSONObject root = parseBackupRoot(raw);
        List<Book> parsedBooks = parseBooks(root.optJSONArray("books"));
        LinkedHashMap<String, Integer> parsedStats = parseStats(root.optJSONObject("stats"));

        books.clear();
        books.addAll(parsedBooks);
        dailyWords.clear();
        dailyWords.putAll(parsedStats);

        JSONObject settings = root.optJSONObject("settings");
        SharedPreferences.Editor editor = prefs.edit();
        editor.putBoolean(KEY_SEEDED, true);
        if (settings != null) {
            editor.putInt(KEY_THEME, clampInt(settings.optInt("themeMode", getThemeMode()), 0, 2));
            editor.putInt(KEY_SCHEME, clampInt(settings.optInt("colorScheme", getColorScheme()), 0, 5));
            editor.putInt(KEY_FONT_SIZE, clampInt(settings.optInt("fontSize", getFontSize()),
                    MIN_FONT_SIZE, MAX_FONT_SIZE));
            float spacing = (float) settings.optDouble("lineSpacing", getLineSpacing());
            if (Float.isNaN(spacing)) spacing = 1.5f;
            editor.putFloat(KEY_LINE_SPACING,
                    clampFloat(spacing, MIN_LINE_SPACING, MAX_LINE_SPACING));
            editor.putInt(KEY_PARAGRAPH_SPACING,
                    clampInt(settings.optInt("paragraphSpacing", getParagraphSpacing()), 0, 2));
            editor.putInt(KEY_FIRST_LINE_INDENT,
                    settings.optInt("firstLineIndent", getFirstLineIndent()) >= 2 ? 2 : 0);
            editor.putInt(KEY_FONT_FAMILY,
                    clampInt(settings.optInt("fontFamily", getFontFamily()), 0, 3));
            editor.putInt(KEY_PAPER, clampInt(settings.optInt("paperStyle", getPaperStyle()), 0, 3));
            editor.putInt(KEY_GOAL, clampInt(settings.optInt("dailyGoal", getDailyGoal()), 500, 5000));
            editor.putBoolean(KEY_AUTOSAVE, settings.optBoolean("autoSave", isAutoSave()));
            editor.putBoolean(KEY_ANIMATIONS,
                    settings.optBoolean("animationsEnabled", isAnimationsEnabled()));
            JSONObject motion = settings.optJSONObject("motionFeatures");
            if (motion != null) {
                for (int i = 0; i < MOTION_KEYS.length; i++) {
                    editor.putBoolean(MOTION_KEYS[i],
                            motion.optBoolean(MOTION_KEYS[i], isMotionFeatureEnabled(i)));
                }
            }
        }
        String lastBookId = root.optString("lastBook", "");
        String lastChapterId = root.optString("lastChapter", "");
        Book foundBook = findBook(lastBookId);
        Chapter foundChapter = foundBook == null ? null : foundBook.findChapter(lastChapterId);
        if (foundBook != null && foundChapter != null) {
            editor.putString(KEY_LAST_BOOK, foundBook.id);
            editor.putString(KEY_LAST_CHAPTER, foundChapter.id);
        } else if (foundBook != null && !foundBook.chapters.isEmpty()) {
            Chapter fallback = foundBook.latestChapter();
            editor.putString(KEY_LAST_BOOK, foundBook.id);
            editor.putString(KEY_LAST_CHAPTER, fallback == null ? null : fallback.id);
        } else {
            editor.remove(KEY_LAST_BOOK);
            editor.remove(KEY_LAST_CHAPTER);
        }
        editor.apply();
        saveLibrary();
        saveStats();

        int chapters = 0;
        for (Book b : books) chapters += b.chapters.size();
        return books.size() + " 部作品、" + chapters + " 个章节、" + dailyWords.size() + " 天记录";
    }

    private static JSONObject parseBackupRoot(String raw) throws IOException {
        if (raw == null || raw.trim().isEmpty()) throw new IOException("备份文件为空");
        try {
            JSONObject root = new JSONObject(raw);
            String format = root.optString("format", "");
            if (!format.isEmpty() && !"mojian-backup".equals(format)) {
                throw new IOException("不是墨笺备份文件");
            }
            if (root.optJSONArray("books") == null) {
                throw new IOException("备份中缺少作品数据");
            }
            return root;
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("备份文件不是有效的 JSON");
        }
    }

    private static int clampInt(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static float clampFloat(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }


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

        prefs.edit()
                .putString(KEY_LAST_BOOK, b1.id)
                .putString(KEY_LAST_CHAPTER, b1.chapters.get(2).id)
                .apply();
    }
}
