package com.mojian.writer.model;

/** A single chapter of a novel. Word count is computed from the body text. */
public class Chapter {
    public String id;
    public String title;
    public String content;
    public long createdAt;
    public long updatedAt;

    // Cache the last count for the current immutable content string. Editing a
    // large chapter calls wordCount() from several UI paths on every keystroke;
    // caching keeps those lookups O(1) after the single initial scan.
    private String cachedContent;
    private int cachedWordCount = -1;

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
        String current = content;
        if (cachedWordCount >= 0 && current == cachedContent) return cachedWordCount;
        cachedContent = current;
        cachedWordCount = countWords(current);
        return cachedWordCount;
    }

    /**
     * Replaces the body and warms the word-count cache in one pass. Used by the
     * editor's TextWatcher so book-level totals do not rescan the chapter.
     */
    public void setContent(String text) {
        content = text;
        cachedContent = text;
        cachedWordCount = countWords(text);
    }

    public static int countWords(CharSequence text) {
        if (text == null || text.length() == 0) return 0;
        int count = 0;
        for (int i = 0; i < text.length(); ) {
            int cp = Character.codePointAt(text, i);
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
            int cut = Math.max(0, maxChars - 1);
            if (cut > 0 && cut < s.length()
                    && Character.isHighSurrogate(s.charAt(cut - 1))
                    && Character.isLowSurrogate(s.charAt(cut))) {
                cut--;
            }
            return s.substring(0, cut) + "…";
        }
        return s;
    }
}
