package com.mojian.writer.data.storage;

import com.mojian.writer.model.Book;
import com.mojian.writer.model.BookVersion;
import com.mojian.writer.model.Chapter;
import com.mojian.writer.model.OutlineScene;
import com.mojian.writer.model.SettingItem;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * JSON codec for {@code library.json} and the book portion of backups.
 * Field names and defaults are the compatibility contract with existing data.
 */
public final class LibraryJsonCodec {
    private LibraryJsonCodec() {
    }

    public static JSONObject encodeRoot(List<Book> books) throws IOException {
        try {
            JSONObject root = new JSONObject();
            root.put(StorageSchema.KEY_SCHEMA_VERSION, StorageSchema.LIBRARY_SCHEMA_VERSION);
            root.put(StorageSchema.KEY_BOOKS, booksToJsonInternal(books));
            return root;
        } catch (JSONException e) {
            throw new IOException("无法编码作品库", e);
        }
    }

    public static JSONArray booksToJson(List<Book> books) throws IOException {
        try {
            return booksToJsonInternal(books);
        } catch (JSONException e) {
            throw new IOException("无法编码作品数据", e);
        }
    }

    public static List<Book> decode(String raw) throws IOException {
        if (raw == null || raw.trim().isEmpty()) throw new IOException("作品库文件为空");
        JSONObject root;
        try {
            root = new JSONObject(raw);
        } catch (JSONException e) {
            throw new IOException("作品库不是有效的 JSON", e);
        }
        return decodeRoot(root);
    }

    public static List<Book> decodeRoot(JSONObject root) throws IOException {
        SchemaMigrator.migrateLibrary(root);
        JSONArray arr = root.optJSONArray(StorageSchema.KEY_BOOKS);
        if (arr == null) throw new IOException("作品库缺少 books 数据");
        return parseBooks(arr);
    }

    /** Parses the books array using the same defaults as the original store. */
    public static List<Book> parseBooks(JSONArray arr) {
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

    private static JSONArray booksToJsonInternal(List<Book> books) throws JSONException {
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
}
