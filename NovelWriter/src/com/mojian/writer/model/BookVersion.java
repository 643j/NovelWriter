package com.mojian.writer.model;

/** A saved snapshot of one chapter, kept inside its book. */
public class BookVersion {
    public String id;
    public String chapterId;
    public String chapterTitle;
    public String note;
    public String content;
    public long createdAt;

    public BookVersion() {
    }

    public BookVersion(String id, String chapterId, String chapterTitle, String note,
                       String content, long createdAt) {
        this.id = id;
        this.chapterId = chapterId;
        this.chapterTitle = chapterTitle;
        this.note = note;
        this.content = content;
        this.createdAt = createdAt;
    }

    public int wordCount() {
        return Chapter.countWords(content);
    }

    public String displayTitle() {
        if (chapterTitle == null || chapterTitle.trim().isEmpty()) return "未命名章节";
        return chapterTitle.trim();
    }

    public String displayNote() {
        if (note == null || note.trim().isEmpty()) return "手动快照";
        return note.trim();
    }
}
