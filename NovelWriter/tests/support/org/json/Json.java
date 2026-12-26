package org.json;

import java.util.List;
import java.util.Map;

/** Minimal recursive-descent JSON parser/writer for the test-only org.json shim. */
final class Json {
    private final String source;
    private int pos;

    private Json(String source) {
        this.source = source == null ? "" : source;
    }

    static Object parse(String source) throws JSONException {
        Json parser = new Json(source);
        parser.skipWhitespace();
        Object value = parser.parseValue();
        parser.skipWhitespace();
        if (parser.pos != parser.source.length()) {
            throw new JSONException("Unexpected trailing characters at " + parser.pos);
        }
        return value;
    }

    private Object parseValue() throws JSONException {
        if (pos >= source.length()) throw new JSONException("Unexpected end of JSON");
        char ch = source.charAt(pos);
        switch (ch) {
            case '{': return parseObject();
            case '[': return parseArray();
            case '"': return parseString();
            case 't': expect("true"); return Boolean.TRUE;
            case 'f': expect("false"); return Boolean.FALSE;
            case 'n': expect("null"); return null;
            default:
                if (ch == '-' || (ch >= '0' && ch <= '9')) return parseNumber();
                throw new JSONException("Unexpected character '" + ch + "' at " + pos);
        }
    }

    private JSONObject parseObject() throws JSONException {
        JSONObject object = new JSONObject();
        pos++;
        skipWhitespace();
        if (peek('}')) {
            pos++;
            return object;
        }
        while (true) {
            skipWhitespace();
            if (!peek('"')) throw new JSONException("Expected object key at " + pos);
            String key = parseString();
            skipWhitespace();
            if (!peek(':')) throw new JSONException("Expected ':' at " + pos);
            pos++;
            skipWhitespace();
            object.putRaw(key, parseValue());
            skipWhitespace();
            if (peek('}')) {
                pos++;
                return object;
            }
            if (!peek(',')) throw new JSONException("Expected ',' or '}' at " + pos);
            pos++;
        }
    }

    private JSONArray parseArray() throws JSONException {
        JSONArray array = new JSONArray();
        pos++;
        skipWhitespace();
        if (peek(']')) {
            pos++;
            return array;
        }
        while (true) {
            skipWhitespace();
            array.putRaw(parseValue());
            skipWhitespace();
            if (peek(']')) {
                pos++;
                return array;
            }
            if (!peek(',')) throw new JSONException("Expected ',' or ']' at " + pos);
            pos++;
        }
    }

    private String parseString() throws JSONException {
        if (!peek('"')) throw new JSONException("Expected string at " + pos);
        pos++;
        StringBuilder out = new StringBuilder();
        while (pos < source.length()) {
            char ch = source.charAt(pos++);
            if (ch == '"') return out.toString();
            if (ch != '\\') {
                if (ch < 0x20) throw new JSONException("Unescaped control character");
                out.append(ch);
                continue;
            }
            if (pos >= source.length()) throw new JSONException("Unterminated escape");
            char esc = source.charAt(pos++);
            switch (esc) {
                case '"': out.append('"'); break;
                case '\\': out.append('\\'); break;
                case '/': out.append('/'); break;
                case 'b': out.append('\b'); break;
                case 'f': out.append('\f'); break;
                case 'n': out.append('\n'); break;
                case 'r': out.append('\r'); break;
                case 't': out.append('\t'); break;
                case 'u':
                    if (pos + 4 > source.length()) throw new JSONException("Invalid unicode escape");
                    String hex = source.substring(pos, pos + 4);
                    try {
                        out.append((char) Integer.parseInt(hex, 16));
                    } catch (NumberFormatException e) {
                        throw new JSONException("Invalid unicode escape");
                    }
                    pos += 4;
                    break;
                default:
                    throw new JSONException("Invalid escape \\" + esc);
            }
        }
        throw new JSONException("Unterminated string");
    }

    private Object parseNumber() throws JSONException {
        int start = pos;
        if (peek('-')) pos++;
        while (pos < source.length()) {
            char ch = source.charAt(pos);
            if ((ch >= '0' && ch <= '9') || ch == '.' || ch == 'e' || ch == 'E'
                    || ch == '+' || ch == '-') {
                pos++;
            } else {
                break;
            }
        }
        String token = source.substring(start, pos);
        try {
            if (token.indexOf('.') >= 0 || token.indexOf('e') >= 0 || token.indexOf('E') >= 0) {
                return Double.valueOf(token);
            }
            return Long.valueOf(token);
        } catch (NumberFormatException e) {
            throw new JSONException("Invalid number: " + token);
        }
    }

    private void expect(String literal) throws JSONException {
        if (!source.startsWith(literal, pos)) {
            throw new JSONException("Expected " + literal + " at " + pos);
        }
        pos += literal.length();
    }

    private void skipWhitespace() {
        while (pos < source.length()) {
            char ch = source.charAt(pos);
            if (ch == ' ' || ch == '\t' || ch == '\n' || ch == '\r') pos++;
            else break;
        }
    }

    private boolean peek(char expected) {
        return pos < source.length() && source.charAt(pos) == expected;
    }

    static String write(Object value, int indentSpaces) {
        StringBuilder out = new StringBuilder();
        writeValue(out, value, indentSpaces, 0);
        return out.toString();
    }

    private static void writeValue(StringBuilder out, Object value, int indent, int depth) {
        if (value == null) {
            out.append("null");
        } else if (value instanceof String) {
            writeString(out, (String) value);
        } else if (value instanceof Number || value instanceof Boolean) {
            out.append(value.toString());
        } else if (value instanceof JSONObject) {
            writeObject(out, (JSONObject) value, indent, depth);
        } else if (value instanceof JSONArray) {
            writeArray(out, (JSONArray) value, indent, depth);
        } else {
            writeString(out, String.valueOf(value));
        }
    }

    private static void writeObject(StringBuilder out, JSONObject object, int indent, int depth) {
        Map<String, Object> map = object.rawMap();
        if (map.isEmpty()) {
            out.append("{}");
            return;
        }
        out.append('{');
        boolean first = true;
        for (Map.Entry<String, Object> entry : map.entrySet()) {
            if (!first) out.append(',');
            first = false;
            if (indent >= 0) {
                out.append('\n');
                indent(out, (depth + 1) * indent);
            }
            writeString(out, entry.getKey());
            out.append(indent >= 0 ? ": " : ":");
            writeValue(out, entry.getValue(), indent, depth + 1);
        }
        if (indent >= 0) {
            out.append('\n');
            indent(out, depth * indent);
        }
        out.append('}');
    }

    private static void writeArray(StringBuilder out, JSONArray array, int indent, int depth) {
        List<Object> values = array.rawList();
        if (values.isEmpty()) {
            out.append("[]");
            return;
        }
        out.append('[');
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) out.append(',');
            if (indent >= 0) {
                out.append('\n');
                indent(out, (depth + 1) * indent);
            }
            writeValue(out, values.get(i), indent, depth + 1);
        }
        if (indent >= 0) {
            out.append('\n');
            indent(out, depth * indent);
        }
        out.append(']');
    }

    private static void writeString(StringBuilder out, String value) {
        out.append('"');
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            switch (ch) {
                case '"': out.append("\\\""); break;
                case '\\': out.append("\\\\"); break;
                case '\b': out.append("\\b"); break;
                case '\f': out.append("\\f"); break;
                case '\n': out.append("\\n"); break;
                case '\r': out.append("\\r"); break;
                case '\t': out.append("\\t"); break;
                default:
                    if (ch < 0x20) {
                        out.append(String.format("\\u%04x", (int) ch));
                    } else {
                        out.append(ch);
                    }
            }
        }
        out.append('"');
    }

    private static void indent(StringBuilder out, int spaces) {
        for (int i = 0; i < spaces; i++) out.append(' ');
    }
}
