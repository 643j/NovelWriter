package com.mojian.writer.data.ai;

/** Runtime failure raised by LLM network calls, HTTP errors or malformed responses. */
public class AiException extends RuntimeException {
    public final int httpCode;
    public final boolean cancelled;

    public AiException(String message) {
        this(message, 0, false, null);
    }

    public AiException(String message, int httpCode) {
        this(message, httpCode, false, null);
    }

    public AiException(String message, Throwable cause) {
        this(message, 0, false, cause);
    }

    public static AiException cancelled(String message) {
        return new AiException(message, 0, true, null);
    }

    public static AiException http(int httpCode, String message) {
        return new AiException(message, httpCode, false, null);
    }

    private AiException(String message, int httpCode, boolean cancelled, Throwable cause) {
        super(message, cause);
        this.httpCode = httpCode;
        this.cancelled = cancelled;
    }

    /** Whether retrying immediately with the exact same request has no chance to succeed. */
    public boolean isPermanentConfigError() {
        return httpCode == 400 || httpCode == 401 || httpCode == 403 || httpCode == 404;
    }
}
