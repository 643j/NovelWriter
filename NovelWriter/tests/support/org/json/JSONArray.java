package org.json;

import java.util.ArrayList;
import java.util.List;

/** Minimal test-only JSONArray implementation (not shipped in the APK). */
public class JSONArray {
    private final List<Object> values = new ArrayList<>();

    public JSONArray() {
    }

    public JSONArray(String source) throws JSONException {
        Object parsed = Json.parse(source);
        if (!(parsed instanceof JSONArray)) {
            throw new JSONException("A JSONArray text must begin with '['");
        }
        values.addAll(((JSONArray) parsed).values);
    }

    public int length() {
        return values.size();
    }

    public JSONArray put(boolean value) {
        values.add(Boolean.valueOf(value));
        return this;
    }

    public JSONArray put(double value) throws JSONException {
        values.add(Double.valueOf(value));
        return this;
    }

    public JSONArray put(int value) {
        values.add(Integer.valueOf(value));
        return this;
    }

    public JSONArray put(long value) {
        values.add(Long.valueOf(value));
        return this;
    }

    public JSONArray put(Object value) {
        values.add(value);
        return this;
    }

    void putRaw(Object value) {
        values.add(value);
    }

    List<Object> rawList() {
        return values;
    }

    public Object opt(int index) {
        return index >= 0 && index < values.size() ? values.get(index) : null;
    }

    public JSONObject optJSONObject(int index) {
        Object value = opt(index);
        return value instanceof JSONObject ? (JSONObject) value : null;
    }

    public JSONArray optJSONArray(int index) {
        Object value = opt(index);
        return value instanceof JSONArray ? (JSONArray) value : null;
    }

    public String optString(int index) {
        return optString(index, "");
    }

    public String optString(int index, String fallback) {
        Object value = opt(index);
        if (value == null) return fallback;
        if (value instanceof String) return (String) value;
        return String.valueOf(value);
    }

    public int optInt(int index) {
        return optInt(index, 0);
    }

    public int optInt(int index, int fallback) {
        Object value = opt(index);
        if (value instanceof Number) return ((Number) value).intValue();
        if (value instanceof String) {
            try {
                return Integer.parseInt(((String) value).trim());
            } catch (NumberFormatException ignored) {
                return fallback;
            }
        }
        return fallback;
    }

    public long optLong(int index, long fallback) {
        Object value = opt(index);
        if (value instanceof Number) return ((Number) value).longValue();
        if (value instanceof String) {
            try {
                return Long.parseLong(((String) value).trim());
            } catch (NumberFormatException ignored) {
                return fallback;
            }
        }
        return fallback;
    }

    @Override
    public String toString() {
        return Json.write(this, -1);
    }

    public String toString(int indentSpaces) throws JSONException {
        if (indentSpaces < 0) throw new JSONException("Indent must be non-negative");
        return Json.write(this, indentSpaces);
    }
}
