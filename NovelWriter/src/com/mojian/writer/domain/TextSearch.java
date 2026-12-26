package com.mojian.writer.domain;

/** Small, dependency-free text search helpers used by search and find/replace UIs. */
public final class TextSearch {
    private TextSearch() {
    }

    /** Case-insensitive index lookup, preserving the original UTF-16 offsets. */
    public static int indexOfIgnoreCase(String text, String query, int from) {
        if (text == null || query == null || query.isEmpty()) return -1;
        int max = text.length() - query.length();
        for (int i = Math.max(0, from); i <= max; i++) {
            if (text.regionMatches(true, i, query, 0, query.length())) return i;
        }
        return -1;
    }

    public static boolean containsIgnoreCase(String text, String query) {
        return indexOfIgnoreCase(text, query, 0) >= 0;
    }

    /** Counts non-overlapping literal occurrences. */
    public static int countOccurrences(String text, String needle) {
        if (text == null || needle == null || needle.isEmpty()) return 0;
        int count = 0;
        int from = 0;
        while (true) {
            int idx = text.indexOf(needle, from);
            if (idx < 0) break;
            count++;
            from = idx + needle.length();
        }
        return count;
    }

    /**
     * Finds the next literal match at or after {@code selectionEnd}, wrapping to
     * the start of the text. Returns -1 when no match exists.
     */
    public static int nextMatch(String text, String needle, int selectionEnd) {
        if (text == null || needle == null || needle.isEmpty()) return -1;
        int from = Math.max(0, Math.min(selectionEnd, text.length()));
        int idx = text.indexOf(needle, from);
        if (idx < 0 && selectionEnd > 0) idx = text.indexOf(needle, 0);
        if (idx < 0) idx = text.indexOf(needle);
        return idx;
    }

    /** Literal replacement; {@code find} is not interpreted as a regular expression. */
    public static String replaceAllLiteral(String text, String find, String replacement) {
        if (text == null) return "";
        if (find == null || find.isEmpty()) return text;
        return text.replace(find, replacement == null ? "" : replacement);
    }

    /** Builds a compact context snippet around a literal match. */
    public static String contentSnippet(String content, int matchIndex, int matchLen) {
        if (content == null) return "";
        int start = Math.max(0, matchIndex - 24);
        int end = Math.min(content.length(), matchIndex + matchLen + 56);
        if (start > 0 && Character.isLowSurrogate(content.charAt(start))) start--;
        if (end < content.length() && Character.isLowSurrogate(content.charAt(end))) end++;
        String raw = content.substring(start, end);
        StringBuilder sb = new StringBuilder(raw.length());
        boolean pendingSpace = false;
        for (int i = 0; i < raw.length(); i++) {
            char ch = raw.charAt(i);
            if (Character.isWhitespace(ch)) {
                if (sb.length() > 0) pendingSpace = true;
            } else {
                if (pendingSpace) {
                    sb.append(' ');
                    pendingSpace = false;
                }
                sb.append(ch);
            }
        }
        String snippet = sb.toString().trim();
        if (start > 0) snippet = "…" + snippet;
        if (end < content.length()) snippet = snippet + "…";
        return snippet;
    }
}
