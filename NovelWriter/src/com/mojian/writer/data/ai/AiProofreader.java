package com.mojian.writer.data.ai;

import com.mojian.writer.domain.ProofreadChunker;
import com.mojian.writer.domain.ProofreadMatcher;
import com.mojian.writer.domain.ProofreadPrompts;
import com.mojian.writer.model.AiProfile;
import com.mojian.writer.model.ProofreadIssue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Pure-Java orchestration of LLM proofreading: chunking, HTTP round trips with
 * compatibility fallbacks, JSON parsing and deterministic offset resolution.
 */
public class AiProofreader {
    public static final int DEFAULT_MAX_CHUNK_CHARS = ProofreadChunker.DEFAULT_MAX_CHUNK_CHARS;

    public static final class BookContext {
        public final String bookTitle;
        public final String genre;
        public final String chapterTitle;
        public final List<String> properNames;

        public BookContext(String bookTitle, String genre, String chapterTitle, List<String> properNames) {
            this.bookTitle = bookTitle == null ? "" : bookTitle;
            this.genre = genre == null ? "" : genre;
            this.chapterTitle = chapterTitle == null ? "" : chapterTitle;
            this.properNames = properNames == null ? Collections.<String>emptyList() : properNames;
        }

        public static BookContext empty() {
            return new BookContext("", "", "", Collections.<String>emptyList());
        }
    }

    public interface ProgressListener {
        void onProgress(int completedChunks, int totalChunks, int foundSoFar);
    }

    public static final class Result {
        public final List<ProofreadIssue> issues;
        public final int totalChunks;
        public final int failedChunks;
        public final String warning;
        public final long elapsedMs;

        Result(List<ProofreadIssue> issues, int totalChunks, int failedChunks, String warning, long elapsedMs) {
            this.issues = issues;
            this.totalChunks = totalChunks;
            this.failedChunks = failedChunks;
            this.warning = warning == null ? "" : warning;
            this.elapsedMs = elapsedMs;
        }
    }

    private final AiHttpClient httpClient;

    public AiProofreader() {
        this(new AiHttpClient());
    }

    public AiProofreader(AiHttpClient httpClient) {
        this.httpClient = httpClient == null ? new AiHttpClient() : httpClient;
    }

    public AiHttpClient httpClient() {
        return httpClient;
    }

    public Result proofread(AiProfile profile, String fullText, int scopeStart, int scopeEnd,
                            BookContext context, boolean conservative, String extraPrompt,
                            ProgressListener progress, AiHttpClient.CancelSignal cancel) {
        AiHttpClient.CancelSignal signal = cancel == null ? AiHttpClient.NEVER_CANCELLED : cancel;
        if (profile == null || !profile.isReady()) {
            throw new AiException("请先在模型设置中填写接口地址和模型名称");
        }
        String text = fullText == null ? "" : fullText;
        long startTime = System.currentTimeMillis();
        List<ProofreadChunker.Chunk> rawChunks = ProofreadChunker.split(
                text, scopeStart, scopeEnd, DEFAULT_MAX_CHUNK_CHARS);
        List<ProofreadChunker.Chunk> chunks = new ArrayList<>();
        for (ProofreadChunker.Chunk c : rawChunks) {
            if (c.text.trim().length() > 0) chunks.add(c);
        }
        if (chunks.isEmpty()) {
            return new Result(new ArrayList<ProofreadIssue>(), 0, 0, "", 0L);
        }

        String sysPrompt = ProofreadPrompts.systemPrompt(conservative, extraPrompt);
        List<ProofreadIssue> all = new ArrayList<>();
        int failed = 0;
        AiException firstError = null;
        BookContext ctx = context == null ? BookContext.empty() : context;

        for (int i = 0; i < chunks.size(); i++) {
            checkCancelled(signal);
            if (progress != null) progress.onProgress(i, chunks.size(), all.size());
            ProofreadChunker.Chunk chunk = chunks.get(i);
            String userPrompt = ProofreadPrompts.userPrompt(ctx.bookTitle, ctx.genre, ctx.chapterTitle,
                    ctx.properNames, chunk.text, i, chunks.size());
            try {
                String answer = chatWithFallbacks(profile, sysPrompt, userPrompt, signal);
                List<ProofreadIssue> parsed = AiJsonCodec.parseModelIssues(answer, chunk.text, chunk.start);
                List<ProofreadIssue> resolved = ProofreadMatcher.resolveAll(
                        text, parsed, chunk.start, chunk.end);
                all.addAll(resolved);
            } catch (AiException e) {
                if (e.cancelled) throw e;
                failed++;
                if (firstError == null) firstError = e;
                // Configuration/auth/URL errors affect every chunk → abort immediately.
                if (e.isPermanentConfigError() || isAuthLikeMessage(e.getMessage())) {
                    throw e;
                }
            }
            if (progress != null) progress.onProgress(i + 1, chunks.size(), all.size());
        }

        Collections.sort(all, new Comparator<ProofreadIssue>() {
            @Override
            public int compare(ProofreadIssue a, ProofreadIssue b) {
                return Integer.compare(a.start, b.start);
            }
        });
        long elapsed = System.currentTimeMillis() - startTime;
        if (all.isEmpty() && failed > 0 && firstError != null) {
            throw firstError;
        }
        String warning = failed > 0
                ? "有 " + failed + " 个分段校对未完成：" + (firstError != null ? firstError.getMessage() : "")
                : "";
        return new Result(all, chunks.size(), failed, warning, elapsed);
    }

    /** Minimal chat round-trip to verify endpoint + key + model all work together. */
    public String testConnection(AiProfile profile, AiHttpClient.CancelSignal cancel) {
        if (profile == null || !profile.isReady()) {
            throw new AiException("请先填写接口地址和模型名称");
        }
        String reply = chatWithFallbacks(profile,
                "你是连接测试助手。请严格只回复 OK 两个字母，不要输出其他内容。",
                "ping", cancel);
        String clean = reply.trim().replaceAll("\\s+", " ");
        if (clean.isEmpty()) throw new AiException("连接已建立，但模型返回为空，请检查模型名称是否正确");
        if (clean.length() > 40) clean = clean.substring(0, 40) + "…";
        return "连接成功！模型返回：" + clean;
    }

    /** Fetches available model IDs from the provider's model list endpoint. */
    public List<String> fetchModels(AiProfile profile, AiHttpClient.CancelSignal cancel) {
        if (profile == null || profile.baseUrl == null || profile.baseUrl.trim().isEmpty()) {
            throw new AiException("请先填写接口地址 Base URL");
        }
        String url = AiJsonCodec.resolveModelsEndpoint(profile);
        Map<String, String> headers = new LinkedHashMap<>(AiJsonCodec.buildHeaders(profile));
        headers.remove("Content-Type");
        int timeoutMs = AiProfile.clampTimeoutSeconds(profile.timeoutSeconds) * 1000;
        AiHttpClient.Response res = httpClient.get(url, headers, 20000, Math.min(timeoutMs, 60000), cancel);
        if (res.code < 200 || res.code >= 300) {
            throw AiException.http(res.code, AiJsonCodec.friendlyHttpError(res.code, res.body));
        }
        List<String> models = AiJsonCodec.parseModels(res.body);
        if (models.isEmpty()) throw new AiException("接口返回的模型列表为空，可手动填写模型名称");
        return models;
    }

    // ------------------------------------------------------------- internals

    private String chatWithFallbacks(AiProfile profile, String sysPrompt, String userPrompt,
                                     AiHttpClient.CancelSignal cancel) {
        AiHttpClient.CancelSignal signal = cancel == null ? AiHttpClient.NEVER_CANCELLED : cancel;
        int protocol = AiProfile.clampProtocol(profile.protocol);
        String url = AiJsonCodec.chatUrlWithKey(profile);
        Map<String, String> headers = AiJsonCodec.buildHeaders(profile);
        int readTimeoutMs = AiProfile.clampTimeoutSeconds(profile.timeoutSeconds) * 1000;
        int connectTimeoutMs = Math.max(10000, Math.min(30000, readTimeoutMs));

        boolean includeTemp = true;
        boolean maxCompletionField = false;
        AiException lastError = null;
        int transientRetries = 0;
        int compatibilityRetries = 0;

        while (true) {
            checkCancelled(signal);
            String body = AiJsonCodec.buildChatBody(profile, sysPrompt, userPrompt, includeTemp, maxCompletionField);
            try {
                AiHttpClient.Response res = httpClient.post(url, headers, body, connectTimeoutMs, readTimeoutMs, signal);
                if (res.code < 200 || res.code >= 300) {
                    throw AiException.http(res.code, AiJsonCodec.friendlyHttpError(res.code, res.body));
                }
                return AiJsonCodec.extractAssistantText(protocol, res.body);
            } catch (AiException e) {
                if (e.cancelled) throw e;
                lastError = e;
                String msg = e.getMessage() == null ? "" : e.getMessage();
                String lower = msg.toLowerCase(Locale.US);

                // Reasoning models (o1/o3/gpt-5 etc.) reject temperature or max_tokens.
                if (compatibilityRetries < 3 && e.httpCode == 400) {
                    if (includeTemp && lower.contains("temperature")) {
                        includeTemp = false;
                        compatibilityRetries++;
                        continue;
                    }
                    if (!maxCompletionField && lower.contains("max_tokens") && !lower.contains("context")) {
                        maxCompletionField = true;
                        compatibilityRetries++;
                        continue;
                    }
                }

                // One conservative retry for transient network/5xx or malformed model text.
                boolean transientHttp = e.httpCode >= 500 || e.httpCode == 408;
                boolean networkOrFormat = e.httpCode == 0;
                if (transientRetries < 1 && (transientHttp || networkOrFormat)) {
                    transientRetries++;
                    try {
                        Thread.sleep(900L);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        throw AiException.cancelled("已取消");
                    }
                    checkCancelled(signal);
                    continue;
                }
                throw lastError;
            }
        }
    }

    private static boolean isAuthLikeMessage(String message) {
        if (message == null) return false;
        String m = message.toLowerCase(Locale.US);
        return m.contains("api key") || m.contains("invalid_api_key") || m.contains("unauthorized")
                || m.contains("incorrect api key") || m.contains("authentication");
    }

    private static void checkCancelled(AiHttpClient.CancelSignal signal) {
        if (signal != null && signal.isCancelled()) throw AiException.cancelled("已取消");
    }
}
