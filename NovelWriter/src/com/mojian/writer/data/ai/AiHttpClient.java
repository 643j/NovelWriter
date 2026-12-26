package com.mojian.writer.data.ai;

import java.io.BufferedReader;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.ConnectException;
import java.net.HttpURLConnection;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.zip.GZIPInputStream;

/**
 * Minimal HttpURLConnection transport shared by Android and plain-JVM tests.
 * Holds no Android dependencies and supports active cancellation via disconnect.
 */
public class AiHttpClient {
    public interface CancelSignal {
        boolean isCancelled();
    }

    public static final CancelSignal NEVER_CANCELLED = new CancelSignal() {
        @Override
        public boolean isCancelled() {
            return false;
        }
    };

    public static final class Response {
        public final int code;
        public final String body;
        public final long elapsedMs;

        Response(int code, String body, long elapsedMs) {
            this.code = code;
            this.body = body;
            this.elapsedMs = elapsedMs;
        }
    }

    private static final int MAX_RESPONSE_CHARS = 8_000_000;
    private final Set<HttpURLConnection> active = Collections.synchronizedSet(new HashSet<HttpURLConnection>());

    /** Disconnects all in-flight connections, unblocking background reader threads immediately. */
    public void disconnectAll() {
        synchronized (active) {
            for (HttpURLConnection conn : active) {
                try {
                    conn.disconnect();
                } catch (RuntimeException ignored) {
                    // Best-effort cancellation.
                }
            }
            active.clear();
        }
    }

    public Response post(String url, Map<String, String> headers, String body,
                         int connectTimeoutMs, int readTimeoutMs, CancelSignal cancel) {
        return execute("POST", url, headers, body, connectTimeoutMs, readTimeoutMs, cancel);
    }

    public Response get(String url, Map<String, String> headers,
                        int connectTimeoutMs, int readTimeoutMs, CancelSignal cancel) {
        return execute("GET", url, headers, null, connectTimeoutMs, readTimeoutMs, cancel);
    }

    private Response execute(String method, String url, Map<String, String> headers, String body,
                             int connectTimeoutMs, int readTimeoutMs, CancelSignal cancel) {
        CancelSignal signal = cancel == null ? NEVER_CANCELLED : cancel;
        checkCancelled(signal);
        String lowerUrl = url == null ? "" : url.toLowerCase();
        if (!lowerUrl.startsWith("http://") && !lowerUrl.startsWith("https://")) {
            throw new AiException("接口地址格式不正确，需以 http:// 或 https:// 开头");
        }
        long start = System.currentTimeMillis();
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            active.add(conn);
            conn.setConnectTimeout(Math.max(1000, connectTimeoutMs));
            conn.setReadTimeout(Math.max(1000, readTimeoutMs));
            conn.setRequestMethod(method);
            conn.setUseCaches(false);
            conn.setInstanceFollowRedirects(true);
            if (headers != null) {
                for (Map.Entry<String, String> entry : headers.entrySet()) {
                    if (entry.getKey() != null && entry.getValue() != null) {
                        conn.setRequestProperty(entry.getKey(), entry.getValue());
                    }
                }
            }
            if ("POST".equals(method)) {
                byte[] bytes = (body == null ? "" : body).getBytes(StandardCharsets.UTF_8);
                conn.setDoOutput(true);
                conn.setFixedLengthStreamingMode(bytes.length);
                OutputStream out = conn.getOutputStream();
                try {
                    out.write(bytes);
                    out.flush();
                } finally {
                    out.close();
                }
            }
            checkCancelled(signal);
            int code = conn.getResponseCode();
            checkCancelled(signal);
            InputStream stream = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
            if (stream == null) {
                try {
                    stream = conn.getInputStream();
                } catch (IOException ignored) {
                    // Fall back to empty body.
                }
            }
            String responseBody = readAll(stream, conn.getContentEncoding(), signal);
            long elapsed = System.currentTimeMillis() - start;
            return new Response(code, responseBody, elapsed);
        } catch (UnknownHostException e) {
            checkCancelled(signal);
            throw new AiException("无法解析服务器域名，请检查网络连接或接口地址是否正确", e);
        } catch (SocketTimeoutException e) {
            checkCancelled(signal);
            throw new AiException("连接或响应超时（可在模型设置中调大超时时间）", e);
        } catch (ConnectException e) {
            checkCancelled(signal);
            throw new AiException("无法连接到服务器，请检查接口地址、端口以及本地模型服务是否已启动", e);
        } catch (javax.net.ssl.SSLException e) {
            checkCancelled(signal);
            throw new AiException("HTTPS 安全连接失败，请检查接口证书或改用正确的 https 地址：" + safeMsg(e), e);
        } catch (SocketException e) {
            checkCancelled(signal);
            throw new AiException("网络连接中断：" + safeMsg(e), e);
        } catch (IOException e) {
            checkCancelled(signal);
            String msg = safeMsg(e);
            if (msg.toLowerCase().contains("cleartext")) {
                throw new AiException("系统禁止明文 HTTP 请求，本地服务请使用支持的方式访问", e);
            }
            throw new AiException("网络请求失败：" + msg, e);
        } finally {
            if (conn != null) {
                active.remove(conn);
                try {
                    conn.disconnect();
                } catch (RuntimeException ignored) {
                    // Ignore disconnect races.
                }
            }
        }
    }

    private static String readAll(InputStream raw, String contentEncoding, CancelSignal cancel) throws IOException {
        if (raw == null) return "";
        InputStream in = raw;
        if (contentEncoding != null && contentEncoding.toLowerCase().contains("gzip")) {
            in = new GZIPInputStream(raw);
        }
        StringBuilder sb = new StringBuilder();
        BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        try {
            char[] buf = new char[4096];
            int n;
            int count = 0;
            while ((n = reader.read(buf)) != -1) {
                if ((++count & 7) == 0) checkCancelled(cancel);
                sb.append(buf, 0, n);
                if (sb.length() > MAX_RESPONSE_CHARS) {
                    throw new AiException("服务器响应过大，已中止读取");
                }
            }
        } finally {
            closeQuietly(reader);
        }
        return sb.toString();
    }

    private static void closeQuietly(Closeable c) {
        if (c != null) {
            try {
                c.close();
            } catch (IOException ignored) {
                // Ignore.
            }
        }
    }

    private static void checkCancelled(CancelSignal signal) {
        if (signal != null && signal.isCancelled()) {
            throw AiException.cancelled("已取消");
        }
    }

    private static String safeMsg(Throwable t) {
        String m = t.getMessage();
        return m == null || m.trim().isEmpty() ? t.getClass().getSimpleName() : m;
    }
}
