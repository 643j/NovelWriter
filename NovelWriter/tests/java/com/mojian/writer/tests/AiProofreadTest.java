package com.mojian.writer.tests;

import com.mojian.writer.data.SettingsSnapshot;
import com.mojian.writer.data.ai.AiException;
import com.mojian.writer.data.ai.AiHttpClient;
import com.mojian.writer.data.ai.AiJsonCodec;
import com.mojian.writer.data.ai.AiPresets;
import com.mojian.writer.data.ai.AiProofreader;
import com.mojian.writer.domain.ProofreadChunker;
import com.mojian.writer.domain.ProofreadMatcher;
import com.mojian.writer.domain.ProofreadPrompts;
import com.mojian.writer.model.AiProfile;
import com.mojian.writer.model.ProofreadIssue;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/** Pure-JVM tests for AI endpoints, JSON tolerance, offset matching and live HTTP orchestration. */
public final class AiProofreadTest {
    public static void main(String[] args) throws Exception {
        endpointResolution();
        requestBodiesAndHeaders();
        responseExtraction();
        issueParsingTolerance();
        matcherAccuracy();
        chunkerRules();
        profileCodecRoundTrip();
        promptsContainGuardrails();
        liveHttpIntegration();
        System.out.println("AiProofreadTest: OK");
    }

    private static void endpointResolution() {
        AiProfile p = new AiProfile("a", "test", AiProfile.PROTOCOL_OPENAI,
                "https://api.deepseek.com", "", "deepseek-chat");
        TestSupport.eq("https://api.deepseek.com/v1/chat/completions",
                AiJsonCodec.resolveChatEndpoint(p), "openai bare host");
        p.baseUrl = "https://api.deepseek.com/v1/";
        TestSupport.eq("https://api.deepseek.com/v1/chat/completions",
                AiJsonCodec.resolveChatEndpoint(p), "openai /v1 trailing slash");
        p.baseUrl = "https://api.deepseek.com/v1/chat/completions";
        TestSupport.eq("https://api.deepseek.com/v1/chat/completions",
                AiJsonCodec.resolveChatEndpoint(p), "openai full url");
        p.baseUrl = "api.moonshot.cn/v1";
        TestSupport.eq("https://api.moonshot.cn/v1/chat/completions",
                AiJsonCodec.resolveChatEndpoint(p), "openai missing scheme");
        p.baseUrl = "127.0.0.1:11434/v1";
        TestSupport.eq("http://127.0.0.1:11434/v1/chat/completions",
                AiJsonCodec.resolveChatEndpoint(p), "local ip missing scheme uses http");
        p.baseUrl = "https://proxy.example.com/openai";
        TestSupport.eq("https://proxy.example.com/openai/chat/completions",
                AiJsonCodec.resolveChatEndpoint(p), "openai custom path");
        p.baseUrl = "https://proxy.example.com/v1/chat/completions";
        TestSupport.eq("https://proxy.example.com/v1/models",
                AiJsonCodec.resolveModelsEndpoint(p), "models endpoint from chat url");

        p.protocol = AiProfile.PROTOCOL_ANTHROPIC;
        p.baseUrl = "https://api.anthropic.com";
        TestSupport.eq("https://api.anthropic.com/v1/messages",
                AiJsonCodec.resolveChatEndpoint(p), "anthropic bare host");
        p.baseUrl = "https://api.anthropic.com/v1/";
        TestSupport.eq("https://api.anthropic.com/v1/messages",
                AiJsonCodec.resolveChatEndpoint(p), "anthropic /v1");
        TestSupport.eq("https://api.anthropic.com/v1/models",
                AiJsonCodec.resolveModelsEndpoint(p), "anthropic models url");

        p.protocol = AiProfile.PROTOCOL_GEMINI;
        p.model = "gemini-2.0-flash";
        p.baseUrl = "https://generativelanguage.googleapis.com/v1beta";
        TestSupport.eq("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent",
                AiJsonCodec.resolveChatEndpoint(p), "gemini v1beta base");
        TestSupport.eq("https://generativelanguage.googleapis.com/v1beta/models",
                AiJsonCodec.resolveModelsEndpoint(p), "gemini models url");
        p.baseUrl = "https://generativelanguage.googleapis.com";
        TestSupport.eq("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent",
                AiJsonCodec.resolveChatEndpoint(p), "gemini bare host");
        p.baseUrl = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent";
        TestSupport.eq(p.baseUrl, AiJsonCodec.resolveChatEndpoint(p), "gemini full url");
        TestSupport.eq("https://generativelanguage.googleapis.com/v1beta/models",
                AiJsonCodec.resolveModelsEndpoint(p), "gemini models url from full url");
    }

    private static void requestBodiesAndHeaders() throws Exception {
        AiProfile p = new AiProfile("a", "t", AiProfile.PROTOCOL_OPENAI,
                "https://api.example.com/v1", "sk-key", "m1");
        Map<String, String> headers = AiJsonCodec.buildHeaders(p);
        TestSupport.eq("Bearer sk-key", headers.get("Authorization"), "bearer header");
        JSONObject body = new JSONObject(AiJsonCodec.buildChatBody(p, "sys", "usr", true, false));
        TestSupport.eq("m1", body.optString("model"), "model field");
        TestSupport.eqInt(2, body.optJSONArray("messages").length(), "two messages");
        TestSupport.eq("sys", body.optJSONArray("messages").optJSONObject(0).optString("content"), "sys role");
        TestSupport.eqInt(4096, body.optInt("max_tokens"), "max_tokens");
        TestSupport.eqInt(1, (int) Math.round(body.optDouble("temperature", 0) * 10) / 2, "temp approx");

        p.apiKey = "";
        TestSupport.check(!AiJsonCodec.buildHeaders(p).containsKey("Authorization"),
                "no auth header without key");

        p.protocol = AiProfile.PROTOCOL_ANTHROPIC;
        p.apiKey = "sk-ant";
        Map<String, String> ah = AiJsonCodec.buildHeaders(p);
        TestSupport.eq("sk-ant", ah.get("x-api-key"), "anthropic key header");
        TestSupport.eq("2023-06-01", ah.get("anthropic-version"), "anthropic version");
        JSONObject ab = new JSONObject(AiJsonCodec.buildChatBody(p, "sys", "usr", false, false));
        TestSupport.eq("sys", ab.optString("system"), "anthropic system field");
        TestSupport.check(!ab.has("temperature"), "temperature omitted when disabled");

        p.protocol = AiProfile.PROTOCOL_GEMINI;
        p.model = "gemini-2.0-flash";
        p.apiKey = "g-key";
        Map<String, String> gh = AiJsonCodec.buildHeaders(p);
        TestSupport.eq("g-key", gh.get("x-goog-api-key"), "gemini header");
        TestSupport.check(AiJsonCodec.chatUrlWithKey(p).contains("key=g-key"), "gemini query key");
        JSONObject gb = new JSONObject(AiJsonCodec.buildChatBody(p, "sys", "usr", true, false));
        TestSupport.eq("sys", gb.optJSONObject("systemInstruction")
                .optJSONArray("parts").optJSONObject(0).optString("text"), "gemini system");
        TestSupport.eq("usr", gb.optJSONArray("contents").optJSONObject(0)
                .optJSONArray("parts").optJSONObject(0).optString("text"), "gemini user");
    }

    private static void responseExtraction() {
        String oa = "{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":\"{\\\"issues\\\":[]}\"}}]}";
        TestSupport.eq("{\"issues\":[]}",
                AiJsonCodec.extractAssistantText(AiProfile.PROTOCOL_OPENAI, oa), "openai content");
        String oaParts = "{\"choices\":[{\"message\":{\"content\":[{\"type\":\"text\",\"text\":\"abc\"}]}}]}";
        TestSupport.eq("abc", AiJsonCodec.extractAssistantText(AiProfile.PROTOCOL_OPENAI, oaParts),
                "openai content parts array");

        String anth = "{\"content\":[{\"type\":\"thinking\",\"thinking\":\"internal thoughts\"},"
                + "{\"type\":\"text\",\"text\":\"hello\"}],\"stop_reason\":\"end_turn\"}";
        TestSupport.eq("hello", AiJsonCodec.extractAssistantText(AiProfile.PROTOCOL_ANTHROPIC, anth),
                "anthropic skips thinking blocks");

        String gem = "{\"candidates\":[{\"content\":{\"parts\":[{\"thought\":true,\"text\":\"think\"},"
                + "{\"text\":\"world\"}]}}]}";
        TestSupport.eq("world", AiJsonCodec.extractAssistantText(AiProfile.PROTOCOL_GEMINI, gem),
                "gemini skips thought parts");

        TestSupport.expectThrows(AiException.class, new TestSupport.ThrowingRunnable() {
            @Override public void run() {
                AiJsonCodec.extractAssistantText(AiProfile.PROTOCOL_OPENAI,
                        "{\"error\":{\"message\":\"quota exceeded\"}}");
            }
        }, "embedded error object on 200 must throw");
    }

    private static void issueParsingTolerance() {
        String raw = "好的，以下是校对结果：\n```json\n{\n  \"issues\": [\n"
                + "    {\"type\": \"错别字\", \"original\": \"他即然来了\", \"suggestion\": \"建议改为：他既然来了\", \"reason\": \"同音字误用\"},\n"
                + "    {\"type\": \"grammar\", \"original\": \"第一行内容\n第二行内容\", \"suggestion\": \"第一行内容，\n第二行内容\"},\n"
                + "    {\"type\": \"typo\", \"original\": \"没变化\", \"suggestion\": \"没变化\"},\n"
                + "  ]\n}\n```\n希望对你有帮助！";
        List<ProofreadIssue> issues = AiJsonCodec.parseModelIssues(raw, "他即然来了 第一行内容\n第二行内容", 10);
        TestSupport.eqInt(2, issues.size(), "skips no-op and tolerates fences/trailing comma/raw newline");
        TestSupport.eqInt(ProofreadIssue.TYPE_TYPO, issues.get(0).type, "Chinese type label mapped to typo");
        TestSupport.eq("他既然来了", issues.get(0).suggestion, "strips 建议改为 prefix");
        TestSupport.eq("第一行内容\n第二行内容", issues.get(1).original, "raw newline inside string preserved");

        String bare = "[{\"source\":\"一明一暗淡蓝色光\",\"replacement\":\"一明一暗的淡蓝色光\"}]";
        List<ProofreadIssue> b = AiJsonCodec.parseModelIssues(bare, "xx", 0);
        TestSupport.eqInt(1, b.size(), "bare array with alias fields");
    }

    private static void matcherAccuracy() {
        String sentence = "白沐睁开眼睛的时候，最先看到的是发着一明一暗淡蓝色光的藤蔓，正安静地缠绕在石壁上，然后是一根根正滴着水的钟乳石。";
        String text = "洞穴很安静。\n" + sentence + "\n他看着眼前的景象。\n" + sentence + "\n结尾。";
        List<ProofreadIssue> raw = new ArrayList<>();
        ProofreadIssue g1 = new ProofreadIssue(ProofreadIssue.TYPE_GRAMMAR, sentence,
                "白沐睁开眼睛的时候，最先看到的是发着一明一暗的淡蓝色光的藤蔓，藤蔓正安静地缠绕在石壁上，入目还有一根根正滴着水的钟乳石。", "重复");
        g1.hintOffset = text.indexOf(sentence) + 2;
        raw.add(g1);
        ProofreadIssue t1 = new ProofreadIssue(ProofreadIssue.TYPE_TYPO, "一明一暗淡蓝色光", "一明一暗的淡蓝色光", "漏字");
        t1.hintOffset = text.indexOf("一明一暗淡蓝色光");
        raw.add(t1);
        // Whitespace mismatch: model removed newline between paragraphs.
        ProofreadIssue ws = new ProofreadIssue(ProofreadIssue.TYPE_TYPO, "他看着眼前的景象。\n结尾。", "他看着眼前的景象，\n结尾。", "x");
        ws.original = "他看着眼前的景象。结尾。";
        raw.add(ws);

        List<ProofreadIssue> resolved = ProofreadMatcher.resolveAll(text, raw, 0, text.length());
        // Typo span sits inside grammar sentence -> smaller typo wins; ws span resolves loosely.
        TestSupport.eqInt(2, resolved.size(), "overlapping long span dropped in favor of precise span");
        for (ProofreadIssue i : resolved) {
            TestSupport.eq(i.original, text.substring(i.start, i.end), "original matches substring");
        }
        TestSupport.eqInt(ProofreadIssue.TYPE_TYPO, resolved.get(0).type, "typo span kept");

        // Fuzzy: model misquoted one punctuation/character inside a long sentence.
        String fuzzyText = "夜色笼罩着古老的群山，远处的钟声一声接一声地回荡在山谷里，仿佛在诉说着千年前的秘密。";
        String misquoted = "夜色笼罩着古老的群山，远处的钟声一声接一声地回荡在山谷中，仿佛在诉说着千年前的秘密。";
        List<ProofreadIssue> rawFuzzy = new ArrayList<>();
        rawFuzzy.add(new ProofreadIssue(ProofreadIssue.TYPE_GRAMMAR, misquoted,
                "夜色笼罩着古老的群山，远处的钟声一声声回荡在山谷里，仿佛在诉说千年前的秘密。", "啰嗦"));
        List<ProofreadIssue> rf = ProofreadMatcher.resolveAll(fuzzyText, rawFuzzy, 0, fuzzyText.length());
        TestSupport.eqInt(1, rf.size(), "fuzzy recovers from 1-char quote drift");
        TestSupport.eq(fuzzyText, fuzzyText.substring(0, rf.get(0).end)
                + fuzzyText.substring(rf.get(0).end), "sanity");
        TestSupport.eq(rf.get(0).original, fuzzyText.substring(rf.get(0).start, rf.get(0).end), "fuzzy exact slice");

        // Offset adjustment after applying a length-changing edit before a later issue.
        String base = "他即然来了。\n我穿流不息地走着，街灯亮了。";
        List<ProofreadIssue> cand = new ArrayList<>();
        cand.add(new ProofreadIssue(ProofreadIssue.TYPE_TYPO, "他即然来了", "他既然来了", ""));
        cand.add(new ProofreadIssue(ProofreadIssue.TYPE_TYPO, "穿流不息", "川流不息", ""));
        List<ProofreadIssue> loc = ProofreadMatcher.resolveAll(base, cand, 0, base.length());
        TestSupport.eqInt(2, loc.size(), "two typos located");
        ProofreadIssue first = loc.get(0);
        int delta = first.suggestion.length() - (first.end - first.start);
        String edited = base.substring(0, first.start) + first.suggestion + base.substring(first.end);
        List<ProofreadIssue> remaining = new ArrayList<>(loc.subList(1, loc.size()));
        List<ProofreadIssue> adjusted = ProofreadMatcher.adjustAfterEdit(
                remaining, first.start, first.end, delta, edited, 0, edited.length());
        TestSupport.eqInt(1, adjusted.size(), "later issue kept");
        TestSupport.eq("穿流不息", edited.substring(adjusted.get(0).start, adjusted.get(0).end),
                "later issue shifted accurately");

        // Inserting text at top invalidates raw offset -> ensureLocation relocates.
        adjusted.get(0).start -= 3;
        adjusted.get(0).end -= 3;
        TestSupport.check(ProofreadMatcher.ensureLocation(adjusted.get(0), "序言：" + edited, 0, edited.length() + 3),
                "ensureLocation re-finds after user insert");
        TestSupport.eq("穿流不息", ("序言：" + edited).substring(adjusted.get(0).start, adjusted.get(0).end),
                "relocated to correct place");
    }

    private static void chunkerRules() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 90; i++) {
            sb.append("第").append(i).append("段：夜色很深，灯火通明，🌙月亮挂在天边，人物继续说着话。\n\n");
        }
        String text = sb.toString();
        List<ProofreadChunker.Chunk> chunks = ProofreadChunker.split(text, 0, text.length(), 500);
        TestSupport.check(chunks.size() >= 4, "long text splits into multiple chunks");
        int cursor = 0;
        for (ProofreadChunker.Chunk c : chunks) {
            TestSupport.eqInt(cursor, c.start, "contiguous start");
            TestSupport.eq(c.text, text.substring(c.start, c.end), "exact slice");
            TestSupport.check(c.end - c.start <= 600, "chunk near size budget");
            if (c.end < text.length()) {
                TestSupport.check(!(Character.isHighSurrogate(text.charAt(c.end - 1))
                        && Character.isLowSurrogate(text.charAt(c.end))), "never splits surrogate pair");
            }
            cursor = c.end;
        }
        TestSupport.eqInt(text.length(), cursor, "partition covers full text");

        // Non-zero selection scope partition stays strictly inside [scopeStart, scopeEnd).
        int sStart = 613;
        int sEnd = 2600;
        List<ProofreadChunker.Chunk> sub = ProofreadChunker.split(text, sStart, sEnd, 400);
        int sc = sStart;
        for (ProofreadChunker.Chunk c : sub) {
            TestSupport.eqInt(sc, c.start, "scoped contiguous start");
            TestSupport.check(c.end <= sEnd, "scoped chunk within end");
            sc = c.end;
        }
        TestSupport.eqInt(sEnd, sc, "scoped partition ends at scopeEnd");
    }

    private static void profileCodecRoundTrip() {
        AiProfile a = new AiProfile("p1", "Kimi", AiProfile.PROTOCOL_OPENAI,
                "https://api.moonshot.cn/v1", "sk-secret", "moonshot-v1-8k");
        a.temperature = 0.35f;
        a.timeoutSeconds = 120;
        List<AiProfile> list = new ArrayList<>();
        list.add(a);
        String encoded = AiJsonCodec.encodeProfiles(list);
        List<AiProfile> decoded = AiJsonCodec.decodeProfiles(encoded);
        TestSupport.eqInt(1, decoded.size(), "decoded count");
        TestSupport.eq("sk-secret", decoded.get(0).apiKey, "api key roundtrip");
        TestSupport.eqInt(120, decoded.get(0).timeoutSeconds, "timeout roundtrip");
        TestSupport.eqInt(0, AiJsonCodec.decodeProfiles("not-json{{").size(), "corrupt profiles safe fallback");

        // Privacy guard: exported backup settings must never carry API keys.
        for (Field f : SettingsSnapshot.class.getDeclaredFields()) {
            String n = f.getName().toLowerCase();
            TestSupport.check(!n.contains("apikey") && !n.contains("token") && !n.contains("secret"),
                    "SettingsSnapshot must not include secret field " + f.getName());
        }
    }

    private static void promptsContainGuardrails() {
        String sys = ProofreadPrompts.systemPrompt(true, "保留古风");
        TestSupport.check(sys.contains("保守校对") && sys.contains("JSON") && sys.contains("保留古风"),
                "system prompt contains conservative and extra instructions");
        List<String> names = new ArrayList<>();
        names.add("白沐");
        names.add("钟乳秘境");
        String user = ProofreadPrompts.userPrompt("山海录", "奇幻", "第一章", names, "正文", 0, 1);
        TestSupport.check(user.contains("白沐") && user.contains("【正文开始】\n正文"), "user prompt context");
    }

    // ------------------------------------------------------- live HTTP tests

    private static void liveHttpIntegration() throws Exception {
        final String expectedKey = "secret-key";
        final AtomicInteger chatCalls = new AtomicInteger(0);
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", new HttpHandler() {
            @Override
            public void handle(HttpExchange ex) throws IOException {
                String req = readBody(ex.getRequestBody());
                String auth = ex.getRequestHeaders().getFirst("Authorization");
                try {
                    JSONObject body = new JSONObject(req);
                    String model = body.optString("model", "");
                    if (!("Bearer " + expectedKey).equals(auth) && !"open-local".equals(model)) {
                        respond(ex, 401, "{\"error\":{\"message\":\"Invalid API key provided\"}}");
                        return;
                    }
                    if ("strict-reasoning".equals(model) && body.has("temperature")) {
                        respond(ex, 400, "{\"error\":{\"message\":\"Unsupported parameter: temperature\"}}");
                        return;
                    }
                    JSONArray messages = body.optJSONArray("messages");
                    String user = messages.optJSONObject(messages.length() - 1).optString("content", "");
                    String content;
                    if (user.equals("ping")) {
                        content = "OK";
                    } else {
                        content = buildMockProofreadJson(user);
                    }
                    chatCalls.incrementAndGet();
                    JSONObject msg = new JSONObject().put("role", "assistant").put("content", content);
                    JSONObject choice = new JSONObject().put("index", 0).put("message", msg);
                    JSONObject root = new JSONObject().put("choices", new JSONArray().put(choice));
                    respond(ex, 200, root.toString());
                } catch (Exception e) {
                    respond(ex, 500, "{\"error\":{\"message\":\"" + e + "\"}}");
                }
            }
        });
        server.createContext("/v1/models", new HttpHandler() {
            @Override public void handle(HttpExchange ex) throws IOException {
                respond(ex, 200, "{\"object\":\"list\",\"data\":[{\"id\":\"mock-proofread\"},{\"id\":\"qwen-plus\"}]}");
            }
        });
        server.createContext("/v1/messages", new HttpHandler() {
            @Override public void handle(HttpExchange ex) throws IOException {
                String key = ex.getRequestHeaders().getFirst("x-api-key");
                if (!expectedKey.equals(key)) {
                    respond(ex, 401, "{\"type\":\"error\",\"error\":{\"type\":\"authentication_error\",\"message\":\"invalid x-api-key\"}}");
                    return;
                }
                String reqBody = readBody(ex.getRequestBody());
                String inner = reqBody.contains("\"ping\"")
                        ? "OK"
                        : "{\"issues\":[{\"type\":\"typo\",\"original\":\"他即然来了\",\"suggestion\":\"他既然来了\",\"reason\":\"同音错字\"}]}";
                respond(ex, 200, "{\"content\":[{\"type\":\"text\",\"text\":"
                        + quote(inner) + "}],\"stop_reason\":\"end_turn\"}");
            }
        });
        server.createContext("/v1beta/models/", new HttpHandler() {
            @Override public void handle(HttpExchange ex) throws IOException {
                String key = ex.getRequestHeaders().getFirst("x-goog-api-key");
                if (!expectedKey.equals(key)) {
                    respond(ex, 403, "{\"error\":{\"message\":\"API key not valid\"}}");
                    return;
                }
                String inner = "{\"issues\":[{\"type\":\"typo\",\"original\":\"他即然来了\",\"suggestion\":\"他既然来了\"}]}";
                respond(ex, 200, "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":"
                        + quote(inner) + "}]}}]}");
            }
        });
        server.start();
        int port = server.getAddress().getPort();
        String base = "http://127.0.0.1:" + port;

        try {
            AiProofreader runner = new AiProofreader();
            AiProfile openAi = new AiProfile("p1", "Mock", AiProfile.PROTOCOL_OPENAI,
                    base + "/v1", expectedKey, "mock-proofread");

            List<String> models = runner.fetchModels(openAi, null);
            TestSupport.eqInt(2, models.size(), "fetch models over HTTP");
            TestSupport.eq("mock-proofread", models.get(0), "model id");

            String testMsg = runner.testConnection(openAi, null);
            TestSupport.check(testMsg.contains("OK"), "test connection over HTTP");

            // Multi-chunk chapter with planted issues in distinct chunks.
            String longText = "他即然来了这里。\n"
                    + repeat("夜风轻轻吹过山林，树叶沙沙作响，溪水缓缓流向远方，一切显得宁静而祥和。\n", 90)
                    + "他即然来了这里。\n"
                    + "洞穴很安静，只有远处传来的滴水声。\n"
                    + repeat("月光洒在石板路上，泛着淡淡的银色光芒，脚步声在巷子里回荡。\n", 90)
                    + "他即然来了这里。";
            AiProofreader.BookContext bctx = new AiProofreader.BookContext("测试书", "奇幻", "第一章", null);
            AiProofreader.Result result = runner.proofread(openAi, longText, 0, longText.length(),
                    bctx, true, "", null, null);
            TestSupport.check(result.totalChunks >= 3, "long chapter triggered multi-chunk requests");
            TestSupport.eqInt(4, result.issues.size(), "merges issues across chunks (3 typo + 1 grammar)");
            int prevStart = -1;
            for (ProofreadIssue issue : result.issues) {
                TestSupport.eq(issue.original, longText.substring(issue.start, issue.end),
                        "multi-chunk offsets are exact chapter positions");
                TestSupport.check(issue.start > prevStart, "sorted by position");
                prevStart = issue.start;
            }

            // Compatibility retry without temperature.
            AiProfile reasoning = openAi.copy();
            reasoning.model = "strict-reasoning";
            String rMsg = runner.testConnection(reasoning, null);
            TestSupport.check(rMsg.contains("OK"), "auto-retries when temperature rejected");

            // Wrong API key -> 401 thrown, no silent empty result.
            final AiProfile badKey = openAi.copy();
            badKey.apiKey = "wrong";
            final AiProofreader runnerRef = runner;
            try {
                runnerRef.testConnection(badKey, null);
                throw new AssertionError("Expected 401 AiException");
            } catch (AiException e) {
                TestSupport.eqInt(401, e.httpCode, "401 status code preserved");
                TestSupport.check(e.getMessage().contains("401"), "401 in friendly message");
            }

            // Anthropic native protocol end-to-end over HTTP.
            AiProfile anth = new AiProfile("p2", "Claude", AiProfile.PROTOCOL_ANTHROPIC,
                    base, expectedKey, "claude-test");
            TestSupport.check(runner.testConnection(anth, null).contains("OK"), "anthropic chat HTTP");
            String sample = "他即然来了。";
            AiProofreader.Result ar = runner.proofread(anth, sample, 0, sample.length(), bctx, true, "", null, null);
            TestSupport.eqInt(1, ar.issues.size(), "anthropic proofread parsed & resolved");
            TestSupport.eq("他即然来了", sample.substring(ar.issues.get(0).start, ar.issues.get(0).end),
                    "anthropic issue resolved");

            // Gemini native protocol end-to-end over HTTP (URL contains :generateContent).
            AiProfile gem = new AiProfile("p3", "Gem", AiProfile.PROTOCOL_GEMINI,
                    base + "/v1beta", expectedKey, "gemini-test");
            AiProofreader.Result gr = runner.proofread(gem, sample, 0, sample.length(), bctx, true, "", null, null);
            TestSupport.eqInt(1, gr.issues.size(), "gemini proofread parsed & resolved");

            // Local no-key model allowed (Ollama style).
            AiProfile local = new AiProfile("p4", "Local", AiProfile.PROTOCOL_OPENAI,
                    base + "/v1", "", "open-local");
            TestSupport.check(runner.testConnection(local, null).contains("OK"), "local model without key");
            TestSupport.check(chatCalls.get() >= 6, "server received expected chat calls");

            // Unused variable guard for typoAnchor/typoBlock.
        } finally {
            server.stop(0);
        }
    }

    private static String buildMockProofreadJson(String userPrompt) {
        String markerStart = "【正文开始】\n";
        String markerEnd = "\n【正文结束】";
        int s = userPrompt.indexOf(markerStart);
        int e = userPrompt.indexOf(markerEnd);
        String chunk = (s >= 0 && e > s) ? userPrompt.substring(s + markerStart.length(), e) : userPrompt;
        JSONArray issues = new JSONArray();
        try {
            if (chunk.contains("他即然来了")) {
                issues.put(new JSONObject().put("type", "typo").put("original", "他即然来了")
                        .put("suggestion", "他既然来了").put("reason", "同音错字"));
            }
            String sample = "洞穴很安静，只有远处传来的滴水声。";
            if (chunk.contains(sample)) {
                issues.put(new JSONObject().put("type", "grammar").put("original", sample)
                        .put("suggestion", "洞穴里很安静，只有远处传来的滴水声。").put("reason", "语句不通顺"));
            }
        } catch (Exception ignored) {
        }
        try {
            return new JSONObject().put("issues", issues).toString();
        } catch (Exception e2) {
            return "{\"issues\":[]}";
        }
    }

    private static String repeat(String unit, int times) {
        StringBuilder sb = new StringBuilder(unit.length() * times);
        for (int i = 0; i < times; i++) sb.append(unit);
        return sb.toString();
    }

    private static String readBody(InputStream in) throws IOException {
        BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = br.readLine()) != null) sb.append(line).append('\n');
        return sb.toString();
    }

    private static String quote(String value) {
        StringBuilder sb = new StringBuilder(value.length() + 8);
        sb.append('"');
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (ch == '"' || ch == '\\') sb.append('\\');
            if (ch == '\n') sb.append("\\n");
            else if (ch == '\r') sb.append("\\r");
            else sb.append(ch);
        }
        return sb.append('"').toString();
    }

    private static void respond(HttpExchange ex, int code, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        ex.sendResponseHeaders(code, bytes.length);
        OutputStream os = ex.getResponseBody();
        os.write(bytes);
        os.close();
    }
}
