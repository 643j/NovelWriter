package com.mojian.writer.data.storage;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Codec for the legacy flat stats object ({@code {"yyyy-MM-dd": words}}).
 * The shape is intentionally preserved for compatibility with existing files.
 */
public final class StatsJsonCodec {
    private StatsJsonCodec() {
    }

    public static JSONObject encode(Map<String, Integer> dailyWords) throws IOException {
        try {
            JSONObject root = new JSONObject();
            if (dailyWords != null) {
                for (Map.Entry<String, Integer> e : dailyWords.entrySet()) {
                    root.put(e.getKey(), e.getValue() == null ? 0 : e.getValue());
                }
            }
            return root;
        } catch (JSONException e) {
            throw new IOException("无法编码写作统计", e);
        }
    }

    public static LinkedHashMap<String, Integer> decode(String raw) throws IOException {
        if (raw == null || raw.trim().isEmpty()) throw new IOException("统计文件为空");
        try {
            return decode(new JSONObject(raw));
        } catch (JSONException e) {
            throw new IOException("统计文件不是有效的 JSON", e);
        }
    }

    public static LinkedHashMap<String, Integer> decode(JSONObject root) {
        LinkedHashMap<String, Integer> parsed = new LinkedHashMap<>();
        if (root == null) return parsed;
        JSONArray names = root.names();
        if (names == null) return parsed;
        for (int i = 0; i < names.length(); i++) {
            String key = names.optString(i);
            if (key != null && !key.isEmpty()) {
                parsed.put(key, Math.max(0, root.optInt(key, 0)));
            }
        }
        return parsed;
    }

    /** Raw key count used by backup previews (mirrors the pre-refactor summary). */
    public static int entryCount(JSONObject root) {
        if (root == null) return 0;
        JSONArray names = root.names();
        return names == null ? 0 : names.length();
    }
}
