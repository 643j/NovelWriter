package com.mojian.writer.model;

/** A single chapter of a novel. Word count is computed from the body text. */
public class Chapter {
    public String id;
    public String title;
    public String content;
    public long createdAt;
    public long updatedAt;

    public Chapter() {
    }

    public Chapter(String id, String title, String content, long createdAt, long updatedAt) {
        this.id = id;
        this.title = title;
        this.content = content;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    /** Non-whitespace Unicode code points, which is the usual Chinese manuscript count. */
    public int wordCount() {
        return countWords(content);
    }

    public static int countWords(String text) {
        if (text == null || text.isEmpty()) return 0;
        int count = 0;
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            i += Character.charCount(cp);
            if (!Character.isWhitespace(cp)) count++;
        }
        return count;
    }

    public String displayTitle() {
        if (title == null || title.trim().isEmpty()) return "未命名章节";
        return title.trim();
    }

    public String excerpt(int maxChars) {
        if (content == null) return "";
        StringBuilder sb = new StringBuilder();
        boolean lastSpace = false;
        for (int i = 0; i < content.length(); ) {
            int cp = content.codePointAt(i);
            i += Character.charCount(cp);
            if (Character.isWhitespace(cp)) {
                if (sb.length() > 0 && !lastSpace) {
                    sb.append(' ');
                    lastSpace = true;
                }
            } else {
                sb.appendCodePoint(cp);
                lastSpace = false;
            }
            if (sb.length() >= maxChars + 1) break;
        }
        String s = sb.toString().trim();
        if (s.length() > maxChars) {
            return s.substring(0, Math.max(0, maxChars - 1)) + "…";
        }
        return s;
    }
}
