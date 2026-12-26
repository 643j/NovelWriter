package org.json;

import java.util.LinkedHashMap;
import java.util.Map;

/** Minimal test-only JSONObject implementation (not shipped in the APK). */
public class JSONObject {
    private final LinkedHashMap<String, Object> map = new LinkedHashMap<>();

    public JSONObject() {
    }

    public JSONObject(String source) throws JSONException {
        Object parsed = Json.parse(source);
        if (!(parsed instanceof JSONObject)) {
            throw new JSONException("A JSONObject text must begin with '{'");
        }
        map.putAll(((JSONObject) parsed).map);
    }

    public JSONObject put(String name, boolean value) throws JSONException {
        map.put(name, value);
        return this;
    }

    public JSONObject put(String name, double value) throws JSONException {
        map.put(name, value);
        return this;
    }

    public JSONObject put(String name, int value) throws JSONException {
        map.put(name, value);
        return this;
    }

    public JSONObject put(String name, long value) throws JSONException {
        map.put(name, value);
        return this;
    }

    public JSONObject put(String name, Object value) throws JSONException {
        if (value == null) {
            map.remove(name);
        } else {
            map.put(name, value);
        }
        return this;
    }

    void putRaw(String name, Object value) {
        map.put(name, value);
    }

    Map<String, Object> rawMap() {
        return map;
    }

    public boolean has(String name) {
        return map.containsKey(name);
    }

    public Object opt(String name) {
        return map.get(name);
    }

    public boolean optBoolean(String name) {
        return optBoolean(name, false);
    }

    public boolean optBoolean(String name, boolean fallback) {
        Object value = map.get(name);
        if (value instanceof Boolean) return ((Boolean) value).booleanValue();
        if (value instanceof String) {
            String s = (String) value;
            if ("true".equalsIgnoreCase(s)) return true;
            if ("false".equalsIgnoreCase(s)) return false;
        }
        return fallback;
    }

    public double optDouble(String name) {
        return optDouble(name, Double.NaN);
    }

    public double optDouble(String name, double fallback) {
        Object value = map.get(name);
        if (value instanceof Number) return ((Number) value).doubleValue();
        if (value instanceof String) {
            try {
                return Double.parseDouble((String) value);
            } catch (NumberFormatException ignored) {
                return fallback;
            }
        }
        return fallback;
    }

    public int optInt(String name) {
        return optInt(name, 0);
    }

    public int optInt(String name, int fallback) {
        Object value = map.get(name);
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

    public long optLong(String name) {
        return optLong(name, 0L);
    }

    public long optLong(String name, long fallback) {
        Object value = map.get(name);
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

    public String optString(String name) {
        return optString(name, "");
    }

    public String optString(String name, String fallback) {
        Object value = map.get(name);
        if (value == null) return fallback;
        if (value instanceof String) return (String) value;
        if (value instanceof JSONObject || value instanceof JSONArray) return value.toString();
        return String.valueOf(value);
    }

    public JSONArray optJSONArray(String name) {
        Object value = map.get(name);
        return value instanceof JSONArray ? (JSONArray) value : null;
    }

    public JSONObject optJSONObject(String name) {
        Object value = map.get(name);
        return value instanceof JSONObject ? (JSONObject) value : null;
    }

    public JSONArray names() {
        if (map.isEmpty()) return null;
        JSONArray names = new JSONArray();
        for (String key : map.keySet()) names.putRaw(key);
        return names;
    }

    public int length() {
        return map.size();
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
