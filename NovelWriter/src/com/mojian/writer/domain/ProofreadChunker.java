package com.mojian.writer.domain;

import java.util.ArrayList;
import java.util.List;

/**
 * Splits a chapter (or selected range) into paragraph- and sentence-aware chunks
 * for LLM requests. Chunks form an exact contiguous partition of the selected
 * range so chunk offsets always map back to the original chapter text.
 */
public final class ProofreadChunker {
    public static final int DEFAULT_MAX_CHUNK_CHARS = 2400;

    public static final class Chunk {
        public final int start;
        public final int end;
        public final String text;

        Chunk(int start, int end, String text) {
            this.start = start;
            this.end = end;
            this.text = text;
        }
    }

    private ProofreadChunker() {
    }

    public static List<Chunk> split(String fullText, int scopeStart, int scopeEnd, int maxChars) {
        List<Chunk> out = new ArrayList<>();
        String text = fullText == null ? "" : fullText;
        int start = Math.max(0, Math.min(scopeStart, text.length()));
        int endScope = Math.max(start, Math.min(scopeEnd, text.length()));
        int limit = Math.max(200, maxChars);
        int pos = start;
        while (pos < endScope) {
            int next;
            if (endScope - pos <= limit) {
                next = endScope;
            } else {
                int windowStart = pos + limit / 2;
                int windowEnd = Math.min(endScope, pos + limit);
                next = -1;
                for (int i = windowEnd - 1; i >= windowStart; i--) {
                    if (text.charAt(i) == '\n') {
                        next = i + 1;
                        break;
                    }
                }
                if (next <= pos) {
                    for (int i = windowEnd - 1; i >= windowStart; i--) {
                        char ch = text.charAt(i);
                        if (ch == '。' || ch == '！' || ch == '？' || ch == '!' || ch == '?'
                                || ch == '；' || ch == ';') {
                            next = i + 1;
                            break;
                        }
                    }
                }
                if (next <= pos) {
                    next = windowEnd;
                    if (next > pos && next < endScope
                            && Character.isHighSurrogate(text.charAt(next - 1))) {
                        next--;
                    }
                } else {
                    // Keep trailing blank lines attached to the preceding chunk so the
                    // next prompt starts cleanly at the beginning of a paragraph.
                    while (next < endScope && next - pos < limit + 64 && text.charAt(next) == '\n') {
                        next++;
                    }
                }
            }
            if (next <= pos) next = Math.min(endScope, pos + limit);
            if (next > pos && next < endScope
                    && Character.isHighSurrogate(text.charAt(next - 1))) {
                next--;
            }
            if (next <= pos) next = endScope;
            out.add(new Chunk(pos, next, text.substring(pos, next)));
            pos = next;
        }
        return out;
    }
}
