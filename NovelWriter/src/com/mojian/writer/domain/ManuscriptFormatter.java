package com.mojian.writer.domain;

import java.util.ArrayList;
import java.util.List;

/** Text cleanup rules shared by editor typography commands. */
public final class ManuscriptFormatter {
    private ManuscriptFormatter() {
    }

    /**
     * Removes trailing spaces and leading/trailing blank lines, normalises line
     * endings, and collapses runs of blank lines to a single blank line between
     * paragraphs. The exact output is part of the editor's undo contract.
     */
    public static String normalizeManuscript(String text) {
        if (text == null) return "";
        String normalized = text.replace("\r\n", "\n").replace('\r', '\n');
        String[] lines = normalized.split("\n", -1);
        List<String> cleaned = new ArrayList<>();
        for (String line : lines) {
            int end = line.length();
            while (end > 0) {
                char ch = line.charAt(end - 1);
                if (ch == ' ' || ch == '\t' || ch == '\u3000') {
                    end--;
                } else {
                    break;
                }
            }
            cleaned.add(line.substring(0, end));
        }
        while (!cleaned.isEmpty() && cleaned.get(0).isEmpty()) cleaned.remove(0);
        while (!cleaned.isEmpty() && cleaned.get(cleaned.size() - 1).isEmpty()) {
            cleaned.remove(cleaned.size() - 1);
        }
        StringBuilder out = new StringBuilder();
        int blanks = 0;
        for (String line : cleaned) {
            if (line.isEmpty()) {
                blanks++;
                continue;
            }
            if (out.length() > 0) {
                out.append('\n');
                if (blanks > 0) out.append('\n');
            }
            out.append(line);
            blanks = 0;
        }
        return out.toString();
    }
}
