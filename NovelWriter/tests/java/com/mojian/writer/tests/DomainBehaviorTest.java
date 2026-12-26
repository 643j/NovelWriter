package com.mojian.writer.tests;

import com.mojian.writer.data.PreferenceKeys;
import com.mojian.writer.data.SettingLimits;
import com.mojian.writer.data.SettingsSnapshot;
import com.mojian.writer.domain.EditHistory;
import com.mojian.writer.domain.ManuscriptFormatter;
import com.mojian.writer.domain.ShelfQuery;
import com.mojian.writer.domain.TextSearch;
import com.mojian.writer.domain.WritingSession;
import com.mojian.writer.model.Book;
import com.mojian.writer.model.BookVersion;
import com.mojian.writer.model.Chapter;
import com.mojian.writer.model.MotionFeature;
import com.mojian.writer.model.OutlineScene;
import com.mojian.writer.model.SettingItem;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Pure-JVM safety net for model and editor rules that do not need Android. */
public final class DomainBehaviorTest {
    public static void main(String[] args) {
        modelBasics();
        shelfQueryRules();
        editHistoryRules();
        manuscriptNormalization();
        textSearchRules();
        writingSessionRules();
        motionFeatureContract();
        preferenceKeyContract();
        settingLimitsAndSnapshot();
        System.out.println("DomainBehaviorTest: OK");
    }

    private static void modelBasics() {
        TestSupport.eqInt(0, Chapter.countWords(null), "null word count");
        TestSupport.eqInt(0, Chapter.countWords(" \t\n　"), "whitespace word count");
        TestSupport.eqInt(4, Chapter.countWords("你好 世界"), "Chinese word count");
        TestSupport.eqInt(2, Chapter.countWords("𠮷a"), "surrogate code point counts once");

        Chapter chapter = new Chapter("c1", " 第一章 ", "正文 一", 1L, 2L);
        TestSupport.eqInt(3, chapter.wordCount(), "chapter word count");
        chapter.setContent("新 内容");
        TestSupport.eqInt(3, chapter.wordCount(), "setContent warms cache");
        chapter.content = "abc";
        TestSupport.eqInt(3, chapter.wordCount(), "direct content replacement invalidates cache");
        TestSupport.eq("第一章", chapter.displayTitle(), "chapter display title trimmed");
        chapter.title = "   ";
        TestSupport.eq("未命名章节", chapter.displayTitle(), "blank chapter title fallback");

        Book book = new Book("b1", "  书名 ", "悬疑", "", 0, 10L, 20L);
        TestSupport.eq("书名", book.displayTitle(), "book display title trimmed");
        book.title = null;
        TestSupport.eq("未命名作品", book.displayTitle(), "null book title fallback");
        book.status = -5;
        TestSupport.eqInt(Book.STATUS_ONGOING, Book.clampStatus(book.status), "status low clamp");
        book.status = 99;
        TestSupport.eqInt(Book.STATUS_PAUSED, Book.clampStatus(book.status), "status high clamp");
        TestSupport.eq("暂停中", book.statusLabel(), "status label");

        Chapter older = new Chapter("c-old", "旧", "a", 1L, 10L);
        Chapter newest = new Chapter("c-new", "新", "bb", 1L, 30L);
        Chapter middle = new Chapter("c-mid", "中", "ccc", 1L, 20L);
        book.chapters.clear();
        book.chapters.add(older);
        book.chapters.add(newest);
        book.chapters.add(middle);
        TestSupport.check(book.latestChapter() == newest, "latestChapter picks max updatedAt");
        TestSupport.check(book.findChapter("c-mid") == middle, "findChapter by id");
        TestSupport.check(book.findChapter("missing") == null, "missing chapter is null");
        TestSupport.eqInt(6, book.wordCount(), "book word count sums chapters");

        BookVersion version = new BookVersion("v", "c", " ", "", "正文", 1L);
        TestSupport.eq("未命名章节", version.displayTitle(), "version title fallback");
        TestSupport.eq("手动快照", version.displayNote(), "version note fallback");
        TestSupport.eqInt(2, version.wordCount(), "version word count");

        TestSupport.eqInt(OutlineScene.STATUS_DONE, OutlineScene.clampStatus(99),
                "outline status clamp");
        TestSupport.eq("已完成", OutlineScene.statusLabel(2), "outline status label");
        TestSupport.eqInt(SettingItem.CATEGORY_MATERIAL, SettingItem.clampCategory(99),
                "setting category clamp");
        TestSupport.eq("素材", SettingItem.categoryLabel(3), "setting category label");
    }

    private static void shelfQueryRules() {
        Book b1 = book("1", "A", "悬疑 · 都市", Book.STATUS_ONGOING, 300L, 100L, "12345");
        Book b2 = book("2", "B", "科幻", Book.STATUS_COMPLETED, 200L, 300L, "1234567890");
        Book b3 = book("3", "C", "都市", Book.STATUS_PAUSED, 100L, 200L, "abcde");
        Book b4 = book("4", "D", null, Book.STATUS_ONGOING, 400L, 50L, "");
        List<Book> books = Arrays.asList(b1, b2, b3, b4);

        assertBookOrder(ShelfQuery.sortedByEdited(books), "4", "1", "2", "3");
        assertBookOrder(ShelfQuery.filteredSorted(books, ShelfQuery.SORT_EDITED, -1, ""),
                "4", "1", "2", "3");
        assertBookOrder(ShelfQuery.filteredSorted(books, ShelfQuery.SORT_EDITED,
                Book.STATUS_COMPLETED, ""), "2");
        assertBookOrder(ShelfQuery.filteredSorted(books, ShelfQuery.SORT_EDITED,
                Book.STATUS_PAUSED, ""), "3");
        assertBookOrder(ShelfQuery.filteredSorted(books, ShelfQuery.SORT_EDITED,
                Book.STATUS_ONGOING, ""), "4", "1");
        assertBookOrder(ShelfQuery.filteredSorted(books, ShelfQuery.SORT_EDITED,
                -1, "都市"), "1", "3");
        assertBookOrder(ShelfQuery.filteredSorted(books, ShelfQuery.SORT_EDITED,
                -1, "其他"), "4");
        assertBookOrder(ShelfQuery.filteredSorted(books, ShelfQuery.SORT_WORDS, -1, ""),
                "2", "1", "3", "4");
        assertBookOrder(ShelfQuery.filteredSorted(books, ShelfQuery.SORT_CREATED, -1, ""),
                "2", "3", "1", "4");
        assertBookOrder(ShelfQuery.filteredSorted(books, ShelfQuery.SORT_STATUS, -1, ""),
                "4", "1", "2", "3");
        assertBookOrder(ShelfQuery.filteredSorted(books, 99, -1, ""), "4", "1", "2", "3");
    }

    private static Book book(String id, String title, String genre, int status,
                             long updatedAt, long createdAt, String content) {
        Book book = new Book(id, title, genre, "", 0, createdAt, updatedAt);
        book.status = status;
        if (content != null && !content.isEmpty()) {
            book.chapters.add(new Chapter("ch-" + id, "章", content, createdAt, updatedAt));
        }
        return book;
    }

    private static void assertBookOrder(List<Book> books, String... ids) {
        TestSupport.eqInt(ids.length, books.size(), "filtered book count");
        for (int i = 0; i < ids.length; i++) {
            TestSupport.eq(ids[i], books.get(i).id, "book order index " + i);
        }
    }

    private static void editHistoryRules() {
        EditHistory history = new EditHistory("a", 1000L);
        TestSupport.check(!history.canUndo(), "fresh history has no undo");
        TestSupport.check(!history.canRedo(), "fresh history has no redo");

        history.onUserEdit("ab", 1700L);
        TestSupport.eqInt(0, history.undoDepth(), "edit exactly at merge window boundary merges");
        history.onUserEdit("abc", 2401L);
        TestSupport.eqInt(1, history.undoDepth(), "pause longer than merge window snapshots");
        TestSupport.eq("ab", history.undo("abc", 3000L), "undo returns previous snapshot");
        TestSupport.check(!history.canUndo(), "undo stack empty after pop");
        TestSupport.check(history.canRedo(), "undo pushes current text to redo");
        TestSupport.eq("abc", history.redo("ab", 3100L), "redo returns next snapshot");
        TestSupport.check(history.canUndo(), "redo restores undo entry");
        TestSupport.check(!history.canRedo(), "redo stack empty after pop");

        EditHistory merged = new EditHistory("0", 0L);
        merged.onUserEdit("1", 100L);
        merged.onUserEdit("2", 200L);
        TestSupport.eqInt(0, merged.undoDepth(), "rapid edits stay in one merge window");
        merged.onUserEdit("3", 901L);
        TestSupport.eqInt(1, merged.undoDepth(), "pause creates one undo step");
        TestSupport.eq("2", merged.undo("3", 1000L), "merged snapshot is last pre-pause text");
        merged.onUserEdit("2x", 1702L);
        TestSupport.check(!merged.canRedo(), "new edit clears redo history");

        EditHistory programmatic = new EditHistory("before", 0L);
        programmatic.recordProgrammaticChange("before", "after", 100L);
        TestSupport.check(programmatic.canUndo(), "programmatic replacement is undoable");
        TestSupport.eq("before", programmatic.undo("after", 200L),
                "programmatic undo restores original");

        EditHistory capped = new EditHistory("v0", 0L);
        for (int i = 1; i <= 150; i++) {
            capped.onUserEdit("v" + i, i * 701L);
        }
        TestSupport.eqInt(EditHistory.MAX_STEPS, capped.undoDepth(), "undo history capped at 100");

        EditHistory deduped = new EditHistory("same", 0L);
        deduped.onUserEdit("same", 701L);
        deduped.onUserEdit("same", 1402L);
        TestSupport.eqInt(1, deduped.undoDepth(), "duplicate adjacent snapshots are collapsed");

        EditHistory nullSafe = new EditHistory(null, 0L);
        TestSupport.eq("", nullSafe.baseline(), "null initial text becomes empty");
        nullSafe.onUserEdit(null, 800L);
        TestSupport.eq("", nullSafe.undo(null, 900L), "null text handled safely");
    }

    private static void manuscriptNormalization() {
        TestSupport.eq("", ManuscriptFormatter.normalizeManuscript(null), "null manuscript");
        TestSupport.eq("", ManuscriptFormatter.normalizeManuscript(" \t\n　\n"), "blank manuscript");
        TestSupport.eq("第一段\n\n第二段",
                ManuscriptFormatter.normalizeManuscript(
                        "\r\n\r\n第一段  \t\r\n\r\n\r\n第二段\u3000 \r\n"),
                "CRLF, trailing whitespace and extra blank lines normalized");
        TestSupport.eq("a\nb", ManuscriptFormatter.normalizeManuscript("a\nb"),
                "single newline preserved");
        TestSupport.eq("a\nb", ManuscriptFormatter.normalizeManuscript("a\rb"),
                "bare carriage returns normalized to newline");
        TestSupport.eq("a\n\nb\n\nc",
                ManuscriptFormatter.normalizeManuscript("\n\na\n\n\n\nb\n \nc\n\n"),
                "multiple blanks collapse between paragraphs");
    }

    private static void textSearchRules() {
        TestSupport.eqInt(0, TextSearch.indexOfIgnoreCase("Hello 世界 hello", "HELLO", 0),
                "case-insensitive first match");
        TestSupport.eqInt(9, TextSearch.indexOfIgnoreCase("Hello 世界 hello", "hello", 1),
                "case-insensitive next match offset");
        TestSupport.eqInt(-1, TextSearch.indexOfIgnoreCase(null, "a", 0),
                "null text search");
        TestSupport.check(TextSearch.containsIgnoreCase("ABC", "b"),
                "containsIgnoreCase match");
        TestSupport.check(!TextSearch.containsIgnoreCase("ABC", ""),
                "empty query does not match");

        TestSupport.eqInt(2, TextSearch.countOccurrences("aaaa", "aa"),
                "non-overlapping count");
        TestSupport.eqInt(2, TextSearch.countOccurrences("abcabc", "abc"),
                "count repeated matches");
        TestSupport.eqInt(0, TextSearch.countOccurrences("abc", ""),
                "empty needle count");
        TestSupport.eqInt(0, TextSearch.countOccurrences(null, "x"),
                "null text count");

        TestSupport.eqInt(3, TextSearch.nextMatch("abcabc", "abc", 1),
                "next match at/after selection");
        TestSupport.eqInt(0, TextSearch.nextMatch("abcabc", "abc", 4),
                "next match wraps to start");
        TestSupport.eqInt(0, TextSearch.nextMatch("abcabc", "abc", 0),
                "next match from start");
        TestSupport.eqInt(-1, TextSearch.nextMatch("abc", "zzz", 0),
                "missing match returns -1");

        TestSupport.eq("X.X",
                TextSearch.replaceAllLiteral("a$b.a$b", "a$b", "X"),
                "literal replacement treats regex metacharacters literally");

        String content = "012345678901234567890123456789"
                + "MATCH"
                + "012345678901234567890123456789012345678901234567890123456789";
        int matchIndex = content.indexOf("MATCH");
        String snippet = TextSearch.contentSnippet(content, matchIndex, 5);
        TestSupport.check(snippet.contains("MATCH"), "snippet contains match");
        TestSupport.check(snippet.startsWith("…") && snippet.endsWith("…"),
                "snippet marks both truncation sides");
        TestSupport.check(!snippet.contains("  "), "snippet collapses whitespace");
    }

    private static void writingSessionRules() {
        LocalDate day1 = LocalDate.of(2025, 1, 1);
        LocalDate day2 = day1.plusDays(1);
        FakeDailyStore store = new FakeDailyStore();
        store.words.put(day1, 100);
        store.words.put(day2, 20);
        store.goal = 1000;

        WritingSession session = new WritingSession(store, day1, 50);
        TestSupport.eqInt(100, session.currentToday(), "initial daily words");
        TestSupport.check(!session.goalNotified(), "goal not reached initially");

        WritingSession.Update u1 = session.update(80, day1);
        TestSupport.eqInt(30, u1.sessionDelta, "session delta");
        TestSupport.eqInt(130, u1.currentToday, "daily words after growth");
        TestSupport.eqInt(1000, u1.goal, "goal carried in update");
        TestSupport.check(!u1.dayRolledOver, "same day no rollover");
        TestSupport.check(!u1.goalJustReached, "goal not reached yet");
        TestSupport.eq("2025-01-01:130:false", store.lastWrite(),
                "non-persisted daily update");

        WritingSession.Update u2 = session.update(950, day1);
        TestSupport.eqInt(900, u2.sessionDelta, "cumulative session delta");
        TestSupport.eqInt(1000, u2.currentToday, "goal reached exactly");
        TestSupport.check(u2.goalJustReached, "goal just reached notification");
        TestSupport.check(session.goalNotified(), "goal notification latch set");

        WritingSession.Update u3 = session.update(900, day1);
        TestSupport.eqInt(950, u3.currentToday, "daily words can drop below goal");
        TestSupport.check(!u3.goalJustReached, "goal only announced once per day");

        WritingSession.Update u4 = session.update(920, day2);
        TestSupport.check(u4.dayRolledOver, "midnight rollover detected");
        TestSupport.eqInt(870, u4.sessionDelta, "session delta survives rollover");
        TestSupport.eqInt(20, u4.currentToday, "new day starts from its stored words");
        TestSupport.eqInt(950, store.words.get(day1).intValue(),
                "previous day's latest total persisted during rollover");
        TestSupport.eqInt(20, store.words.get(day2).intValue(),
                "new day count written");
        TestSupport.check(store.writes.contains("2025-01-01:950:true"),
                "rollover persists previous day");
        TestSupport.eq("2025-01-02:20:false", store.lastWrite(),
                "new day update remains non-persisted");

        FakeDailyStore alreadyMet = new FakeDailyStore();
        alreadyMet.goal = 50;
        alreadyMet.words.put(day2, 60);
        WritingSession metSession = new WritingSession(alreadyMet, day1, 0);
        WritingSession.Update metUpdate = metSession.update(10, day2);
        TestSupport.eqInt(60, metUpdate.currentToday, "new day existing words");
        TestSupport.check(!metUpdate.goalJustReached,
                "goal already met on new day does not notify");

        FakeDailyStore zeroGoal = new FakeDailyStore();
        zeroGoal.goal = 0;
        WritingSession zeroSession = new WritingSession(zeroGoal, day1, 0);
        WritingSession.Update zeroUpdate = zeroSession.update(1, day1);
        TestSupport.eqInt(1, zeroUpdate.goal, "goal lower bound is 1");
        TestSupport.check(zeroUpdate.goalJustReached,
                "one word reaches effective goal of 1");
    }

    private static void motionFeatureContract() {
        String[] expected = {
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
        TestSupport.eqInt(expected.length, MotionFeature.COUNT, "motion feature count");
        TestSupport.eqInt(expected.length, MotionFeature.PREF_KEYS.length,
                "motion pref key count");
        Set<String> unique = new HashSet<>();
        for (int i = 0; i < expected.length; i++) {
            TestSupport.eq(expected[i], MotionFeature.PREF_KEYS[i],
                    "motion pref key order " + i);
            TestSupport.check(unique.add(MotionFeature.PREF_KEYS[i]),
                    "motion pref key must be unique");
        }
    }

    private static void preferenceKeyContract() {
        TestSupport.eq("mojian_prefs", PreferenceKeys.FILE, "prefs file name");
        TestSupport.eq("theme_mode", PreferenceKeys.THEME_MODE, "theme key");
        TestSupport.eq("color_scheme", PreferenceKeys.COLOR_SCHEME, "scheme key");
        TestSupport.eq("font_size", PreferenceKeys.FONT_SIZE, "font size key");
        TestSupport.eq("line_spacing", PreferenceKeys.LINE_SPACING, "line spacing key");
        TestSupport.eq("paragraph_spacing", PreferenceKeys.PARAGRAPH_SPACING,
                "paragraph spacing key");
        TestSupport.eq("first_line_indent", PreferenceKeys.FIRST_LINE_INDENT, "indent key");
        TestSupport.eq("font_family", PreferenceKeys.FONT_FAMILY, "font family key");
        TestSupport.eq("paper_style", PreferenceKeys.PAPER_STYLE, "paper key");
        TestSupport.eq("shelf_sort", PreferenceKeys.SHELF_SORT, "shelf sort key");
        TestSupport.eq("shelf_filter_status", PreferenceKeys.SHELF_FILTER_STATUS,
                "filter status key");
        TestSupport.eq("shelf_filter_genre", PreferenceKeys.SHELF_FILTER_GENRE,
                "filter genre key");
        TestSupport.eq("daily_goal", PreferenceKeys.DAILY_GOAL, "daily goal key");
        TestSupport.eq("autosave", PreferenceKeys.AUTOSAVE, "autosave key");
        TestSupport.eq("animations_enabled", PreferenceKeys.ANIMATIONS_ENABLED,
                "animations key");
        TestSupport.eq("last_book", PreferenceKeys.LAST_BOOK, "last book key");
        TestSupport.eq("last_chapter", PreferenceKeys.LAST_CHAPTER, "last chapter key");
        TestSupport.eq("seeded", PreferenceKeys.SEEDED, "seeded key");
    }

    private static void settingLimitsAndSnapshot() {
        TestSupport.eqInt(15, SettingLimits.clampFontSize(0), "font size low clamp");
        TestSupport.eqInt(22, SettingLimits.clampFontSize(99), "font size high clamp");
        TestSupport.eqInt(18, SettingLimits.clampFontSize(18), "font size in range");
        TestSupport.near(1.5, SettingLimits.clampLineSpacing(Float.NaN), 0.0001,
                "NaN line spacing default");
        TestSupport.near(1.5, SettingLimits.clampLineSpacing(1.0f), 0.0001,
                "line spacing low clamp");
        TestSupport.near(1.9, SettingLimits.clampLineSpacing(9f), 0.0001,
                "line spacing high clamp");
        TestSupport.eqInt(0, SettingLimits.clampFirstLineIndent(1), "indent normalizes to 0");
        TestSupport.eqInt(2, SettingLimits.clampFirstLineIndent(5), "indent normalizes to 2");

        SettingsSnapshot snapshot = SettingsSnapshot.defaults();
        TestSupport.eqInt(0, snapshot.themeMode, "default theme mode");
        TestSupport.eqInt(0, snapshot.colorScheme, "default color scheme");
        TestSupport.eqInt(18, snapshot.fontSize, "default font size");
        TestSupport.near(1.5, snapshot.lineSpacing, 0.0001, "default line spacing");
        TestSupport.eqInt(1, snapshot.paragraphSpacing, "default paragraph spacing");
        TestSupport.eqInt(2, snapshot.firstLineIndent, "default first-line indent");
        TestSupport.eqInt(0, snapshot.fontFamily, "default font family");
        TestSupport.eqInt(0, snapshot.paperStyle, "default paper style");
        TestSupport.eqInt(1000, snapshot.dailyGoal, "default daily goal");
        TestSupport.check(snapshot.autoSave, "default autosave");
        TestSupport.check(snapshot.animationsEnabled, "default animations");
        for (int i = 0; i < MotionFeature.COUNT; i++) {
            TestSupport.check(snapshot.motionFeatures[i], "default motion feature " + i);
        }
        snapshot.motionFeatures[MotionFeature.CONTROLS] = false;
        SettingsSnapshot copy = snapshot.copy();
        TestSupport.check(copy.motionFeatures != snapshot.motionFeatures,
                "snapshot copy clones motion array");
        copy.motionFeatures[MotionFeature.CONTROLS] = true;
        TestSupport.check(!snapshot.motionFeatures[MotionFeature.CONTROLS],
                "snapshot copy is independent");
    }

    private static final class FakeDailyStore implements WritingSession.DailyStore {
        final Map<LocalDate, Integer> words = new HashMap<>();
        final List<String> writes = new ArrayList<>();
        int goal = 1000;

        @Override
        public int getDailyWords(LocalDate date) {
            Integer value = words.get(date);
            return value == null ? 0 : value;
        }

        @Override
        public void setDailyWords(LocalDate date, int count, boolean persist) {
            words.put(date, count);
            writes.add(date + ":" + count + ":" + persist);
        }

        @Override
        public int getDailyGoal() {
            return goal;
        }

        String lastWrite() {
            return writes.get(writes.size() - 1);
        }
    }
}
