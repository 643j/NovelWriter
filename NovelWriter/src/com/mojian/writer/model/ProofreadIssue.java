package com.mojian.writer.model;

/** A single proofreading suggestion with resolved offsets in the chapter body. */
public class ProofreadIssue {
    public static final int TYPE_TYPO = 0;
    public static final int TYPE_GRAMMAR = 1;

    public int type = TYPE_GRAMMAR;
    /** Verbatim source snippet; always equals text.substring(start, end) once located. */
    public String original = "";
    /** Replacement text for exactly [start, end). */
    public String suggestion = "";
    /** Short human-readable explanation from the model (may be empty). */
    public String reason = "";
    /** Optional short subtype label, e.g. 错别字 / 搭配不当 (may be empty). */
    public String tag = "";
    /** Resolved UTF-16 start offset in the full chapter text (-1 when unresolved). */
    public int start = -1;
    /** Resolved UTF-16 end offset (exclusive) in the full chapter text. */
    public int end = -1;
    /** Optional hint position used only during matching, not persisted. */
    public int hintOffset = -1;

    public ProofreadIssue() {
    }

    public ProofreadIssue(int type, String original, String suggestion, String reason) {
        this.type = type;
        this.original = original == null ? "" : original;
        this.suggestion = suggestion == null ? "" : suggestion;
        this.reason = reason == null ? "" : reason;
    }

    public ProofreadIssue copy() {
        ProofreadIssue copy = new ProofreadIssue(type, original, suggestion, reason);
        copy.tag = tag;
        copy.start = start;
        copy.end = end;
        copy.hintOffset = hintOffset;
        return copy;
    }

    public String typeLabel() {
        return type == TYPE_TYPO ? "错别字" : "病句";
    }

    public boolean overlaps(ProofreadIssue other) {
        if (other == null || start < 0 || end <= start || other.start < 0 || other.end <= other.start) {
            return false;
        }
        return start < other.end && other.start < end;
    }

    public static int normalizeType(String raw, int fallback) {
        if (raw == null) return fallback;
        String v = raw.trim().toLowerCase();
        if (v.isEmpty()) return fallback;
        if (v.contains("typo") || v.contains("spell") || v.contains("错字")
                || v.contains("错别") || v.equals("t")) {
            return TYPE_TYPO;
        }
        if (v.contains("grammar") || v.contains("sentence") || v.contains("病")
                || v.contains("语法") || v.contains("语病") || v.contains("句")
                || v.contains("punct") || v.contains("标点") || v.contains("word")
                || v.contains("表达") || v.equals("g")) {
            return TYPE_GRAMMAR;
        }
        return fallback;
    }
}
