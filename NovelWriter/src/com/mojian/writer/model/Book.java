package com.mojian.writer.model;

import java.util.ArrayList;
import java.util.List;

/** A novel in the user's bookshelf. */
public class Book {
    public String id;
    public String title;
    public String genre;
    public String description;
    public int coverStyle;
    public long createdAt;
    public long updatedAt;
    public List<Chapter> chapters = new ArrayList<>();

    public Book() {
    }

    public Book(String id, String title, String genre, String description, int coverStyle,
                long createdAt, long updatedAt) {
        this.id = id;
        this.title = title;
        this.genre = genre;
        this.description = description;
        this.coverStyle = coverStyle;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public int wordCount() {
        int total = 0;
        if (chapters != null) {
            for (Chapter c : chapters) total += c.wordCount();
        }
        return total;
    }

    public Chapter latestChapter() {
        if (chapters == null || chapters.isEmpty()) return null;
        Chapter latest = chapters.get(0);
        for (Chapter c : chapters) {
            if (c.updatedAt > latest.updatedAt) latest = c;
        }
        return latest;
    }

    public Chapter findChapter(String chapterId) {
        if (chapterId == null || chapters == null) return null;
        for (Chapter c : chapters) {
            if (chapterId.equals(c.id)) return c;
        }
        return null;
    }

    public String displayTitle() {
        if (title == null || title.trim().isEmpty()) return "未命名作品";
        return title.trim();
    }
}
