package com.mojian.writer.data.ai;

import com.mojian.writer.model.AiProfile;
import com.mojian.writer.model.ProofreadIssue;
import com.mojian.writer.domain.ProofreadMatcher;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pure-Java JSON codec and endpoint resolver for OpenAI-compatible, Anthropic
 * Messages and Google Gemini protocols. Uses only org.json so it can be tested
 * on a plain JVM with the test shim.
 */
public final class AiJsonCodec {
    public static final int MAX_TOKENS_CHAT = 4096;
    public static final int MAX_TOKENS_GEMINI = 8192;

    private AiJsonCodec() {
    }

    // ------------------------------------------------------------- endpoints

    public static String ensureScheme(String rawUrl) {
        String u = rawUrl == null ? "" : rawUrl.trim();
        if (u.isEmpty()) return u;
        String lower = u.toLowerCase();
        if (lower.startsWith("http://") || lower.startsWith("https://")) return u;
        String host = u.split("/")[0].toLowerCase();
        boolean local = host.startsWith("localhost") || host.startsWith("127.")
                || host.startsWith("10.") || host.startsWith("192.168.")
                || host.startsWith("172.16.") || host.startsWith("0.0.0.0")
                || host.startsWith("[::1]");
        return (local ? "http://" : "https://") + u;
    }

    private static String stripTrailingSlash(String u) {
        String s = u;
        while (s.endsWith("/") && s.length() > 8) s = s.substring(0, s.length() - 1);
        return s;
    }

    private static boolean hasNonEmptyPath(String url) {
        int scheme = url.indexOf("://");
        int from = scheme >= 0 ? scheme + 3 : 0;
        int slash = url.indexOf('/', from);
        if (slash < 0) return false;
        int q = url.indexOf('?', slash);
        int end = q >= 0 ? q : url.length();
        return url.substring(slash, end).replace("/", "").length() > 0;
    }

    private static String appendPath(String url, String suffix) {
        int q = url.indexOf('?');
        if (q < 0) return url + suffix;
        String base = stripTrailingSlash(url.substring(0, q));
        return base + suffix + url.substring(q);
    }

    public static String resolveChatEndpoint(AiProfile profile) {
        String base = ensureScheme(profile.baseUrl);
        if (base.isEmpty()) return "";
        String lower = base.toLowerCase();
        int protocol = AiProfile.clampProtocol(profile.protocol);
        if (protocol == AiProfile.PROTOCOL_OPENAI) {
            if (lower.endsWith("/chat/completions")) return base;
            String trimmed = stripTrailingSlash(base);
            if (trimmed.toLowerCase().endsWith("/chat/completions")) return trimmed;
            return appendPath(trimmed, hasNonEmptyPath(trimmed) ? "/chat/completions" : "/v1/chat/completions");
        }
        if (protocol == AiProfile.PROTOCOL_ANTHROPIC) {
            if (lower.endsWith("/messages")) return base;
            String trimmed = stripTrailingSlash(base);
            if (trimmed.toLowerCase().endsWith("/messages")) return trimmed;
            if (trimmed.toLowerCase().endsWith("/v1")) return appendPath(trimmed, "/messages");
            return appendPath(trimmed, "/v1/messages");
        }
        // Gemini
        if (lower.contains(":generatecontent")) return base;
        if (lower.contains(":streamgeneratecontent")) {
            return base.substring(0, base.length() - ":streamGenerateContent".length()) + ":generateContent";
        }
        String trimmed = stripTrailingSlash(base);
        String model = encodedModel(profile.model);
        if (trimmed.contains("/models/")) return appendPath(trimmed, ":generateContent");
        if (trimmed.toLowerCase().endsWith("/models")) return appendPath(trimmed, "/" + model + ":generateContent");
        if (trimmed.toLowerCase().endsWith("/v1beta") || trimmed.toLowerCase().endsWith("/v1")) {
            return appendPath(trimmed, "/models/" + model + ":generateContent");
        }
        return appendPath(trimmed, "/v1beta/models/" + model + ":generateContent");
    }

    public static String resolveModelsEndpoint(AiProfile profile) {
        String base = ensureScheme(profile.baseUrl);
        if (base.isEmpty()) return "";
        int protocol = AiProfile.clampProtocol(profile.protocol);
        String trimmed = stripTrailingSlash(base);
        String lower = trimmed.toLowerCase();
        if (protocol == AiProfile.PROTOCOL_GEMINI) {
            int modelsIdx = lower.indexOf("/models/");
            if (modelsIdx >= 0) {
                // Keep version prefix (e.g. .../v1beta) and drop /models/<model>[:method].
                int versionEnd = trimmed.indexOf('/', lower.indexOf("://") + 3);
                int v2 = versionEnd >= 0 ? trimmed.indexOf('/', versionEnd + 1) : -1;
                int cut = v2 >= 0 ? v2 : modelsIdx;
                return appendPath(trimmed.substring(0, cut), "/models");
            }
            if (lower.endsWith("/models")) return trimmed;
            if (lower.endsWith("/v1beta") || lower.endsWith("/v1")) return appendPath(trimmed, "/models");
            return appendPath(trimmed, "/v1beta/models");
        }
        if (protocol == AiProfile.PROTOCOL_ANTHROPIC) {
            if (lower.endsWith("/messages")) {
                return appendPath(trimmed.substring(0, trimmed.length() - "/messages".length()), "/models");
            }
            if (lower.endsWith("/models")) return trimmed;
            if (lower.endsWith("/v1")) return appendPath(trimmed, "/models");
            return appendPath(trimmed, "/v1/models");
        }
        if (lower.endsWith("/chat/completions")) {
            return appendPath(trimmed.substring(0, trimmed.length() - "/chat/completions".length()), "/models");
        }
        if (lower.endsWith("/models")) return trimmed;
        if (lower.endsWith("/v1")) return appendPath(trimmed, "/models");
        return appendPath(trimmed, hasNonEmptyPath(trimmed) ? "/models" : "/v1/models");
    }

    private static String encodedModel(String model) {
        String m = model == null ? "" : model.trim();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < m.length(); i++) {
            char ch = m.charAt(i);
            if (Character.isLetterOrDigit(ch) || ch == '-' || ch == '_' || ch == '.' || ch == '/') {
                sb.append(ch);
            } else {
                for (byte b : String.valueOf(ch).getBytes(java.nio.charset.StandardCharsets.UTF_8)) {
                    sb.append('%').append(String.format(java.util.Locale.US, "%02X", b & 0xFF));
                }
            }
        }
        return sb.toString();
    }

    public static Map<String, String> buildHeaders(AiProfile profile) {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Accept", "application/json");
        headers.put("Content-Type", "application/json; charset=utf-8");
        String key = profile.apiKey == null ? "" : profile.apiKey.trim();
        int protocol = AiProfile.clampProtocol(profile.protocol);
        if (protocol == AiProfile.PROTOCOL_OPENAI) {
            if (!key.isEmpty()) headers.put("Authorization", "Bearer " + key);
        } else if (protocol == AiProfile.PROTOCOL_ANTHROPIC) {
            headers.put("anthropic-version", "2023-06-01");
            if (!key.isEmpty()) headers.put("x-api-key", key);
        } else {
            if (!key.isEmpty()) headers.put("x-goog-api-key", key);
        }
        return headers;
    }

    public static String chatUrlWithKey(AiProfile profile) {
        String url = resolveChatEndpoint(profile);
        if (AiProfile.clampProtocol(profile.protocol) == AiProfile.PROTOCOL_GEMINI
                && profile.apiKey != null && !profile.apiKey.trim().isEmpty()
                && !url.contains("key=")) {
            String sep = url.contains("?") ? "&" : "?";
            try {
                String k = java.net.URLEncoder.encode(profile.apiKey.trim(), "UTF-8");
                return url + sep + "key=" + k;
            } catch (java.io.UnsupportedEncodingException ignored) {
                return url;
            }
        }
        return url;
    }

    // ------------------------------------------------------------ chat bodies

    public static String buildChatBody(AiProfile profile, String systemPrompt, String userPrompt,
                                      boolean includeTemperature, boolean maxCompletionTokensField) {
        double temp = Math.round(AiProfile.clampTemperature(profile.temperature) * 100.0) / 100.0;
        try {
            JSONObject root = new JSONObject();
            root.put("model", profile.model == null ? "" : profile.model.trim());
            int protocol = AiProfile.clampProtocol(profile.protocol);
            if (protocol == AiProfile.PROTOCOL_OPENAI) {
                JSONArray messages = new JSONArray();
                messages.put(new JSONObject().put("role", "system").put("content", systemPrompt));
                messages.put(new JSONObject().put("role", "user").put("content", userPrompt));
                root.put("messages", messages);
                root.put("stream", false);
                if (maxCompletionTokensField) {
                    root.put("max_completion_tokens", MAX_TOKENS_CHAT);
                } else {
                    root.put("max_tokens", MAX_TOKENS_CHAT);
                }
                if (includeTemperature) root.put("temperature", temp);
            } else if (protocol == AiProfile.PROTOCOL_ANTHROPIC) {
                root.put("max_tokens", MAX_TOKENS_CHAT);
                if (includeTemperature) root.put("temperature", temp);
                root.put("system", systemPrompt);
                JSONArray messages = new JSONArray();
                messages.put(new JSONObject().put("role", "user").put("content", userPrompt));
                root.put("messages", messages);
            } else {
                JSONObject sys = new JSONObject();
                sys.put("parts", new JSONArray().put(new JSONObject().put("text", systemPrompt)));
                root.put("systemInstruction", sys);
                JSONArray contents = new JSONArray();
                contents.put(new JSONObject().put("role", "user")
                        .put("parts", new JSONArray().put(new JSONObject().put("text", userPrompt))));
                root.put("contents", contents);
                JSONObject gen = new JSONObject();
                if (includeTemperature) gen.put("temperature", temp);
                gen.put("maxOutputTokens", MAX_TOKENS_GEMINI);
                root.put("generationConfig", gen);
            }
            return root.toString();
        } catch (JSONException e) {
            throw new AiException("构造请求参数失败：" + e.getMessage(), e);
        }
    }

    // ---------------------------------------------------------- response body

    public static String extractAssistantText(int protocol, String responseBody) {
        String body = responseBody == null ? "" : responseBody.trim();
        if (body.isEmpty()) throw new AiException("服务器返回了空响应");
        JSONObject root;
        try {
            root = new JSONObject(body);
        } catch (JSONException e) {
            throw new AiException("模型返回了非 JSON 内容：" + abbreviate(body, 160));
        }
        throwIfApiErrorObject(root);

        int p = AiProfile.clampProtocol(protocol);
        if (p == AiProfile.PROTOCOL_OPENAI) {
            JSONArray choices = root.optJSONArray("choices");
            if (choices == null || choices.length() == 0) {
                String direct = root.optString("output_text", "");
                if (!direct.isEmpty()) return direct;
                throw new AiException("响应中缺少 choices 字段，请确认接口地址是聊天补全接口（/chat/completions）");
            }
            JSONObject first = choices.optJSONObject(0);
            if (first == null) throw new AiException("choices 格式不正确");
            JSONObject message = first.optJSONObject("message");
            String text = "";
            if (message != null) {
                Object content = message.opt("content");
                if (content instanceof String) {
                    text = (String) content;
                } else if (content instanceof JSONArray) {
                    JSONArray parts = (JSONArray) content;
                    StringBuilder sb = new StringBuilder();
                    for (int i = 0; i < parts.length(); i++) {
                        Object part = parts.opt(i);
                        if (part instanceof String) {
                            sb.append((String) part);
                        } else if (part instanceof JSONObject) {
                            JSONObject po = (JSONObject) part;
                            if (po.has("text")) sb.append(po.optString("text", ""));
                        }
                    }
                    text = sb.toString();
                }
            }
            if (text.trim().isEmpty()) text = first.optString("text", "");
            if (text.trim().isEmpty()) {
                String finish = message != null ? message.optString("finish_reason", "")
                        : first.optString("finish_reason", "");
                if ("length".equals(finish)) {
                    throw new AiException("模型输出达到 token 上限被截断，建议缩小单次校对字数或更换模型");
                }
                throw new AiException("模型返回了空内容（可能触发内容过滤或思考耗尽），请重试或更换模型");
            }
            return text;
        }
        if (p == AiProfile.PROTOCOL_ANTHROPIC) {
            JSONArray content = root.optJSONArray("content");
            StringBuilder sb = new StringBuilder();
            if (content != null) {
                for (int i = 0; i < content.length(); i++) {
                    JSONObject block = content.optJSONObject(i);
                    if (block == null) continue;
                    String type = block.optString("type", "text");
                    if ("text".equals(type)) sb.append(block.optString("text", ""));
                }
            }
            String text = sb.toString();
            if (text.trim().isEmpty()) {
                if ("max_tokens".equals(root.optString("stop_reason", ""))) {
                    throw new AiException("模型输出达到 max_tokens 上限被截断，建议分段校对");
                }
                throw new AiException("Claude 返回了空内容，请重试");
            }
            return text;
        }
        // Gemini
        JSONArray candidates = root.optJSONArray("candidates");
        if (candidates == null || candidates.length() == 0) {
            JSONObject feedback = root.optJSONObject("promptFeedback");
            String reason = feedback != null ? feedback.optString("blockReason", "") : "";
            throw new AiException(reason.isEmpty() ? "Gemini 未返回候选结果（candidates 为空）"
                    : "Gemini 内容被安全策略拦截：" + reason);
        }
        JSONObject candidate = candidates.optJSONObject(0);
        JSONObject content = candidate != null ? candidate.optJSONObject("content") : null;
        JSONArray parts = content != null ? content.optJSONArray("parts") : null;
        StringBuilder sb = new StringBuilder();
        if (parts != null) {
            for (int i = 0; i < parts.length(); i++) {
                JSONObject part = parts.optJSONObject(i);
                if (part == null || part.optBoolean("thought", false)) continue;
                if (part.has("text")) sb.append(part.optString("text", ""));
            }
        }
        String text = sb.toString();
        if (text.trim().isEmpty()) {
            String finish = candidate != null ? candidate.optString("finishReason", "") : "";
            if ("MAX_TOKENS".equals(finish)) {
                throw new AiException("Gemini 输出达到 token 上限被截断，建议分段校对");
            }
            throw new AiException("Gemini 返回了空文本，请重试");
        }
        return text;
    }

    private static void throwIfApiErrorObject(JSONObject root) {
        Object err = root.opt("error");
        if (err instanceof JSONObject) {
            JSONObject eo = (JSONObject) err;
            String msg = eo.optString("message", "");
            if (msg.isEmpty()) msg = eo.optString("msg", "");
            String hint = eo.optString("gateway_hint", "");
            if (!msg.isEmpty()) {
                String type = eo.optString("type", eo.optString("code", ""));
                int code = parseCodeQuietly(eo.opt("code"));
                String combined = (type.isEmpty() ? "" : "[" + type + "] ") + msg
                        + (hint.isEmpty() ? "" : "（提示：" + hint + "）");
                throw AiException.http(code, combined);
            }
        } else if (err instanceof String && !((String) err).trim().isEmpty()) {
            throw new AiException("接口返回错误：" + err);
        }
    }

    private static int parseCodeQuietly(Object codeObj) {
        if (codeObj instanceof Number) return ((Number) codeObj).intValue();
        if (codeObj instanceof String) {
            try {
                return Integer.parseInt(((String) codeObj).trim());
            } catch (NumberFormatException ignored) {
                return 0;
            }
        }
        return 0;
    }

    public static String friendlyHttpError(int code, String body) {
        String detail = extractErrorDetail(body);
        String base;
        switch (code) {
            case 400: base = "请求参数被接口拒绝（HTTP 400）"; break;
            case 401: base = "API Key 无效或未填写（HTTP 401）"; break;
            case 403: base = "无权限访问该接口或模型（HTTP 403）"; break;
            case 404: base = "接口地址或模型名称不存在（HTTP 404）"; break;
            case 408: base = "请求超时（HTTP 408）"; break;
            case 429: base = "触发限流或账户额度不足（HTTP 429）"; break;
            case 500: base = "模型服务器内部错误（HTTP 500）"; break;
            case 502: base = "网关错误，服务暂时不可用（HTTP 502）"; break;
            case 503: base = "模型服务繁忙，请稍后重试（HTTP 503）"; break;
            case 504: base = "网关超时（HTTP 504）"; break;
            default: base = "请求失败（HTTP " + code + "）"; break;
        }
        if (detail.isEmpty()) return base;
        return base + "：" + abbreviate(detail, 240);
    }

    private static String extractErrorDetail(String body) {
        if (body == null || body.trim().isEmpty()) return "";
        String trimmed = body.trim();
        try {
            JSONObject obj = new JSONObject(trimmed);
            Object err = obj.opt("error");
            if (err instanceof JSONObject) {
                JSONObject eo = (JSONObject) err;
                String m = eo.optString("message", "");
                String hint = eo.optString("gateway_hint", "");
                if (!m.isEmpty() && !hint.isEmpty()) return m + "（提示：" + hint + "）";
                if (!m.isEmpty()) return m;
                if (!hint.isEmpty()) return hint;
            } else if (err instanceof String) {
                return (String) err;
            }
            for (String key : new String[]{"message", "msg", "detail", "error_description"}) {
                String m = obj.optString(key, "");
                if (!m.isEmpty() && !m.equals("{}")) return m;
            }
        } catch (JSONException ignored) {
            // Fall through to plain-text detail below.
        }
        return trimmed.replaceAll("\\s+", " ");
    }

    // ------------------------------------------------------------ model lists

    public static List<String> parseModels(String responseBody) {
        List<String> out = new ArrayList<>();
        if (responseBody == null) return out;
        JSONObject root;
        try {
            root = new JSONObject(responseBody);
        } catch (JSONException e) {
            throw new AiException("模型列表响应不是有效的 JSON");
        }
        throwIfApiErrorObject(root);
        JSONArray arr = root.optJSONArray("data");
        if (arr == null) arr = root.optJSONArray("models");
        if (arr == null) arr = root.optJSONArray("list");
        if (arr == null) throw new AiException("接口未返回模型列表字段（data / models）");
        Set<String> seen = new LinkedHashSet<>();
        for (int i = 0; i < arr.length(); i++) {
            String id = "";
            Object item = arr.opt(i);
            if (item instanceof String) {
                id = (String) item;
            } else if (item instanceof JSONObject) {
                JSONObject o = (JSONObject) item;
                id = o.optString("id", "");
                if (id.isEmpty()) id = o.optString("name", "");
            }
            id = id.trim();
            if (id.startsWith("models/")) id = id.substring("models/".length());
            if (!id.isEmpty() && !seen.contains(id)) {
                seen.add(id);
                out.add(id);
            }
        }
        return out;
    }

    // --------------------------------------------------------------- issues

    public static List<ProofreadIssue> parseModelIssues(String modelOutput, String chunkText, int chunkStart) {
        List<ProofreadIssue> out = new ArrayList<>();
        if (modelOutput == null || modelOutput.trim().isEmpty()) {
            throw new AiException("模型没有返回内容");
        }
        JSONArray array = findIssuesArray(modelOutput);
        if (array == null) {
            // An empty object or a JSON that explicitly contains no issues → empty result.
            String trimmed = stripFences(modelOutput).trim();
            if (trimmed.startsWith("{")) {
                try {
                    JSONObject obj = new JSONObject(escapeControlCharsInStrings(stripTrailingCommas(trimmed)));
                    if (obj.length() == 0 || obj.optJSONArray("issues") != null) {
                        return out;
                    }
                } catch (JSONException ignored) {
                    // Report below.
                }
            }
            throw new AiException("模型未按 JSON 格式返回校对结果，请重试（或换用指令遵循更好的模型）");
        }
        int total = Math.max(1, array.length());
        for (int i = 0; i < array.length(); i++) {
            JSONObject item = array.optJSONObject(i);
            if (item == null) continue;
            String original = firstString(item, new String[]{
                    "original", "source", "src", "origin", "text", "sentence", "wrong", "old", "原文", "原句"});
            String suggestion = firstString(item, new String[]{
                    "suggestion", "replacement", "fixed", "corrected", "correction",
                    "result", "target", "new", "modified", "修改后"});
            original = original == null ? "" : original.trim();
            suggestion = ProofreadMatcher.cleanSuggestion(suggestion);
            if (original.isEmpty() || suggestion.isEmpty() || original.equals(suggestion)) continue;
            String typeRaw = firstString(item, new String[]{"type", "category", "kind"});
            int type = ProofreadIssue.normalizeType(typeRaw, ProofreadIssue.TYPE_GRAMMAR);
            String reason = firstString(item, new String[]{"reason", "explanation", "why", "comment", "原因"});
            String tag = firstString(item, new String[]{"tag", "subtype"});
            if (tag == null || tag.trim().isEmpty()) {
                String label = firstString(item, new String[]{"label"});
                if (label != null && typeRaw == null) {
                    // Avoid putting a Chinese type word like 错别字 into tag redundantly.
                    if (!"错别字".equals(label.trim()) && !"病句".equals(label.trim())) tag = label;
                }
            }
            ProofreadIssue issue = new ProofreadIssue(type, original, suggestion,
                    reason == null ? "" : shortenSingleLine(reason, 140));
            issue.tag = tag == null ? "" : shortenSingleLine(tag, 12);
            int offset = item.optInt("offset", Integer.MIN_VALUE);
            if (offset == Integer.MIN_VALUE) offset = item.optInt("index", Integer.MIN_VALUE);
            if (offset >= 0 && chunkText != null && offset <= chunkText.length()) {
                issue.hintOffset = chunkStart + offset;
            } else {
                // Monotonic weak hint keeps repeated phrases spread over their positions.
                issue.hintOffset = chunkStart + (int) ((long) Math.max(0, chunkText == null ? 0 : chunkText.length())
                        * (i + 1) / (total + 1));
            }
            out.add(issue);
        }
        return out;
    }

    private static String firstString(JSONObject obj, String[] keys) {
        for (String key : keys) {
            if (!obj.has(key)) continue;
            Object v = obj.opt(key);
            if (v instanceof String) {
                String s = ((String) v).trim();
                if (!s.isEmpty()) return s;
            }
        }
        return null;
    }

    private static String shortenSingleLine(String s, int maxLen) {
        String clean = s.replace('\n', ' ').replace('\r', ' ').trim();
        while (clean.contains("  ")) clean = clean.replace("  ", " ");
        if (clean.length() <= maxLen) return clean;
        return clean.substring(0, Math.max(1, maxLen - 1)) + "…";
    }

    private static String stripFences(String text) {
        String s = text == null ? "" : text.trim();
        if (s.startsWith("```")) {
            int firstLine = s.indexOf('\n');
            if (firstLine >= 0) s = s.substring(firstLine + 1);
            int lastFence = s.lastIndexOf("```");
            if (lastFence >= 0) s = s.substring(0, lastFence);
        }
        return s;
    }

    /** Locates and parses the first JSON array of issues or object wrapping one. */
    private static JSONArray findIssuesArray(String raw) {
        String source = stripFences(raw);
        if (source.startsWith("\uFEFF")) source = source.substring(1);
        List<Integer> starts = new ArrayList<>();
        for (int i = 0; i < source.length(); i++) {
            char ch = source.charAt(i);
            if (ch == '{' || ch == '[') starts.add(i);
        }
        for (int startIdx : starts) {
            int endIdx = findMatchingBracket(source, startIdx);
            if (endIdx < 0) continue;
            String candidate = source.substring(startIdx, endIdx + 1);
            candidate = stripTrailingCommas(escapeControlCharsInStrings(candidate));
            try {
                if (candidate.startsWith("[")) {
                    return new JSONArray(candidate);
                }
                JSONObject obj = new JSONObject(candidate);
                String[] wrappers = {"issues", "results", "items", "data", "suggestions", "list", "corrections"};
                for (String w : wrappers) {
                    JSONArray arr = obj.optJSONArray(w);
                    if (arr != null) return arr;
                }
                if ((obj.has("original") || obj.has("source")) && obj.has("suggestion")) {
                    JSONArray one = new JSONArray();
                    one.put(obj);
                    return one;
                }
            } catch (JSONException ignored) {
                // Try the next opening bracket.
            }
        }
        return null;
    }

    private static int findMatchingBracket(String s, int openIdx) {
        char open = s.charAt(openIdx);
        char close = open == '{' ? '}' : ']';
        int depth = 0;
        boolean inString = false;
        boolean escaped = false;
        for (int i = openIdx; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (inString) {
                if (escaped) {
                    escaped = false;
                } else if (ch == '\\') {
                    escaped = true;
                } else if (ch == '"') {
                    inString = false;
                }
                continue;
            }
            if (ch == '"') {
                inString = true;
            } else if (ch == open) {
                depth++;
            } else if (ch == close) {
                depth--;
                if (depth == 0) return i;
            }
        }
        return -1;
    }

    /** Escapes raw newlines/tabs/control chars inside JSON string literals so strict parsers accept them. */
    static String escapeControlCharsInStrings(String s) {
        StringBuilder sb = new StringBuilder(s.length() + 16);
        boolean inString = false;
        boolean escaped = false;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (!inString) {
                if (ch == '"') inString = true;
                sb.append(ch);
                continue;
            }
            if (escaped) {
                escaped = false;
                sb.append(ch);
                continue;
            }
            if (ch == '\\') {
                escaped = true;
                sb.append(ch);
            } else if (ch == '"') {
                inString = false;
                sb.append(ch);
            } else if (ch == '\n') {
                sb.append("\\n");
            } else if (ch == '\r') {
                sb.append("\\r");
            } else if (ch == '\t') {
                sb.append("\\t");
            } else if (ch < 0x20) {
                sb.append(String.format(java.util.Locale.US, "\\u%04x", (int) ch));
            } else {
                sb.append(ch);
            }
        }
        return sb.toString();
    }

    /** Removes trailing commas before '}' or ']' outside string literals. */
    static String stripTrailingCommas(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        boolean inString = false;
        boolean escaped = false;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (inString) {
                if (escaped) escaped = false;
                else if (ch == '\\') escaped = true;
                else if (ch == '"') inString = false;
                sb.append(ch);
                continue;
            }
            if (ch == '"') {
                inString = true;
                sb.append(ch);
                continue;
            }
            if (ch == ',') {
                int j = i + 1;
                while (j < s.length() && Character.isWhitespace(s.charAt(j))) j++;
                if (j < s.length() && (s.charAt(j) == '}' || s.charAt(j) == ']')) {
                    continue; // skip trailing comma
                }
            }
            sb.append(ch);
        }
        return sb.toString();
    }

    // -------------------------------------------------------- profile storage

    public static String encodeProfiles(List<AiProfile> profiles) {
        JSONArray array = new JSONArray();
        if (profiles != null) {
            for (AiProfile p : profiles) {
                if (p == null) continue;
                try {
                    JSONObject o = new JSONObject();
                    o.put("id", p.id == null ? "" : p.id);
                    o.put("name", p.name == null ? "" : p.name);
                    o.put("protocol", AiProfile.clampProtocol(p.protocol));
                    o.put("baseUrl", p.baseUrl == null ? "" : p.baseUrl);
                    o.put("apiKey", p.apiKey == null ? "" : p.apiKey);
                    o.put("model", p.model == null ? "" : p.model);
                    o.put("temperature", Math.round(AiProfile.clampTemperature(p.temperature) * 1000.0) / 1000.0);
                    o.put("timeoutSeconds", AiProfile.clampTimeoutSeconds(p.timeoutSeconds));
                    array.put(o);
                } catch (JSONException ignored) {
                    // JSONObject.put only fails on non-finite doubles (already clamped).
                }
            }
        }
        return array.toString();
    }

    public static List<AiProfile> decodeProfiles(String raw) {
        List<AiProfile> out = new ArrayList<>();
        if (raw == null || raw.trim().isEmpty()) return out;
        try {
            JSONArray array = new JSONArray(raw);
            Set<String> ids = new HashSet<>();
            for (int i = 0; i < array.length(); i++) {
                JSONObject o = array.optJSONObject(i);
                if (o == null) continue;
                AiProfile p = new AiProfile();
                p.id = o.optString("id", "");
                if (p.id.trim().isEmpty() || ids.contains(p.id)) {
                    p.id = "p_" + System.currentTimeMillis() + "_" + i;
                }
                ids.add(p.id);
                p.name = o.optString("name", "");
                p.protocol = AiProfile.clampProtocol(o.optInt("protocol", 0));
                p.baseUrl = o.optString("baseUrl", "");
                p.apiKey = o.optString("apiKey", "");
                p.model = o.optString("model", "");
                p.temperature = AiProfile.clampTemperature((float) o.optDouble("temperature", AiProfile.DEFAULT_TEMPERATURE));
                p.timeoutSeconds = AiProfile.clampTimeoutSeconds(o.optInt("timeoutSeconds", AiProfile.DEFAULT_TIMEOUT_SECONDS));
                out.add(p);
            }
        } catch (JSONException ignored) {
            return new ArrayList<>();
        }
        return out;
    }

    private static String abbreviate(String s, int max) {
        String clean = s == null ? "" : s.trim();
        if (clean.length() <= max) return clean;
        return clean.substring(0, max) + "…";
    }
}
