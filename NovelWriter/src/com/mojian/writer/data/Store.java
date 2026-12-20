package com.mojian.writer.data;

import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import com.mojian.writer.model.Book;
import com.mojian.writer.model.Chapter;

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
    private static final String KEY_PAPER = "paper_style";
    private static final String KEY_GOAL = "daily_goal";
    private static final String KEY_AUTOSAVE = "autosave";
    private static final String KEY_LAST_BOOK = "last_book";
    private static final String KEY_LAST_CHAPTER = "last_chapter";
    private static final String KEY_SEEDED = "seeded";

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

    public Book findBook(String id) {
        if (id == null) return null;
        for (Book b : books) if (id.equals(b.id)) return b;
        return null;
    }

    public Chapter findChapter(Book book, String chapterId) {
        return book == null ? null : book.findChapter(chapterId);
    }

    public Book createBook(String title, String genre, String description) {
        long now = System.currentTimeMillis();
        Book b = new Book(UUID.randomUUID().toString(), title.trim(),
                genre == null || genre.trim().isEmpty() ? "其他" : genre.trim(),
                description == null ? "" : description.trim(),
                books.size() % 6, now, now);
        books.add(b);
        saveLibrary();
        return b;
    }

    public void updateBook(Book book, String title, String genre, String description) {
        book.title = title.trim();
        book.genre = genre == null || genre.trim().isEmpty() ? "其他" : genre.trim();
        book.description = description == null ? "" : description.trim();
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

    public int getFontSize() { return prefs.getInt(KEY_FONT_SIZE, 18); }
    public void setFontSize(int size) { prefs.edit().putInt(KEY_FONT_SIZE, size).apply(); }

    public float getLineSpacing() { return prefs.getFloat(KEY_LINE_SPACING, 1.5f); }
    public void setLineSpacing(float spacing) { prefs.edit().putFloat(KEY_LINE_SPACING, spacing).apply(); }

    public int getPaperStyle() { return prefs.getInt(KEY_PAPER, 0); }
    public void setPaperStyle(int style) { prefs.edit().putInt(KEY_PAPER, style).apply(); }

    public int getDailyGoal() { return prefs.getInt(KEY_GOAL, 1000); }
    public void setDailyGoal(int goal) { prefs.edit().putInt(KEY_GOAL, goal).apply(); }

    public boolean isAutoSave() { return prefs.getBoolean(KEY_AUTOSAVE, true); }
    public void setAutoSave(boolean enabled) { prefs.edit().putBoolean(KEY_AUTOSAVE, enabled).apply(); }

    public void clearAll() {
        books.clear();
        dailyWords.clear();
        prefs.edit()
                .remove(KEY_LAST_BOOK)
                .remove(KEY_LAST_CHAPTER)
                .putBoolean(KEY_SEEDED, true)
                .apply();
        saveLibrary();
        saveStats();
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
        try {
            JSONObject root = new JSONObject();
            JSONArray arr = new JSONArray();
            for (Book b : books) {
                JSONObject bo = new JSONObject();
                bo.put("id", b.id);
                bo.put("title", b.title == null ? "" : b.title);
                bo.put("genre", b.genre == null ? "" : b.genre);
                bo.put("description", b.description == null ? "" : b.description);
                bo.put("coverStyle", b.coverStyle);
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
                arr.put(bo);
            }
            root.put("books", arr);
            writeText(libraryFile, root.toString());
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public void saveStats() {
        try {
            JSONObject root = new JSONObject();
            for (Map.Entry<String, Integer> e : dailyWords.entrySet()) {
                root.put(e.getKey(), e.getValue());
            }
            writeText(statsFile, root.toString());
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void loadLibrary() {
        if (!libraryFile.exists()) return;
        try {
            String raw = readText(libraryFile);
            if (raw == null || raw.trim().isEmpty()) return;
            JSONObject root = new JSONObject(raw);
            JSONArray arr = root.optJSONArray("books");
            if (arr == null) return;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject bo = arr.optJSONObject(i);
                if (bo == null) continue;
                Book b = new Book();
                b.id = bo.optString("id", UUID.randomUUID().toString());
                b.title = bo.optString("title", "未命名作品");
                b.genre = bo.optString("genre", "其他");
                b.description = bo.optString("description", "");
                b.coverStyle = bo.optInt("coverStyle", i % 6);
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
                books.add(b);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void loadStats() {
        if (!statsFile.exists()) return;
        try {
            String raw = readText(statsFile);
            if (raw == null || raw.trim().isEmpty()) return;
            JSONObject root = new JSONObject(raw);
            JSONArray names = root.names();
            if (names == null) return;
            for (int i = 0; i < names.length(); i++) {
                String key = names.optString(i);
                dailyWords.put(key, root.optInt(key, 0));
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static void writeText(File file, String text) throws IOException {
        File parent = file.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
            out.flush();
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
        if (Build.VERSION.SDK_INT >= 29) {
            ContentValues values = new ContentValues();
            values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            values.put(MediaStore.MediaColumns.MIME_TYPE, "text/plain");
            values.put(MediaStore.MediaColumns.RELATIVE_PATH,
                    Environment.DIRECTORY_DOWNLOADS + "/墨笺");
            Uri uri = context.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
            if (uri == null) throw new IOException("无法在下载目录创建文件");
            try (OutputStream out = context.getContentResolver().openOutputStream(uri)) {
                if (out == null) throw new IOException("无法打开导出文件");
                out.write(content.getBytes(StandardCharsets.UTF_8));
                out.flush();
            }
            return "下载/墨笺/" + name;
        } else {
            File base = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS);
            if (base == null) base = context.getFilesDir();
            File dir = new File(base, "墨笺");
            if (!dir.exists() && !dir.mkdirs()) throw new IOException("无法创建导出目录");
            File target = new File(dir, name);
            writeText(target, content);
            return target.getAbsolutePath();
        }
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
