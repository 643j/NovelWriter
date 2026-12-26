package com.mojian.writer.model;

/** A user-configured large-language-model endpoint profile. */
public class AiProfile {
    public static final int PROTOCOL_OPENAI = 0;
    public static final int PROTOCOL_ANTHROPIC = 1;
    public static final int PROTOCOL_GEMINI = 2;

    public static final String[] PROTOCOL_LABELS = {
            "OpenAI 兼容", "Anthropic Claude", "Google Gemini"
    };

    public static final float DEFAULT_TEMPERATURE = 0.2f;
    public static final int DEFAULT_TIMEOUT_SECONDS = 90;

    public String id;
    public String name;
    public int protocol = PROTOCOL_OPENAI;
    public String baseUrl = "";
    public String apiKey = "";
    public String model = "";
    public float temperature = DEFAULT_TEMPERATURE;
    public int timeoutSeconds = DEFAULT_TIMEOUT_SECONDS;

    public AiProfile() {
    }

    public AiProfile(String id, String name, int protocol, String baseUrl,
                     String apiKey, String model) {
        this.id = id;
        this.name = name;
        this.protocol = protocol;
        this.baseUrl = baseUrl == null ? "" : baseUrl;
        this.apiKey = apiKey == null ? "" : apiKey;
        this.model = model == null ? "" : model;
    }

    public AiProfile copy() {
        AiProfile copy = new AiProfile(id, name, protocol, baseUrl, apiKey, model);
        copy.temperature = temperature;
        copy.timeoutSeconds = timeoutSeconds;
        return copy;
    }

    public static int clampProtocol(int protocol) {
        if (protocol < PROTOCOL_OPENAI || protocol > PROTOCOL_GEMINI) return PROTOCOL_OPENAI;
        return protocol;
    }

    public static float clampTemperature(float value) {
        if (Float.isNaN(value) || Float.isInfinite(value)) return DEFAULT_TEMPERATURE;
        return Math.max(0f, Math.min(2f, value));
    }

    public static int clampTimeoutSeconds(int seconds) {
        return Math.max(15, Math.min(300, seconds));
    }

    public String protocolLabel() {
        return PROTOCOL_LABELS[clampProtocol(protocol)];
    }

    public String displayName() {
        if (name != null && !name.trim().isEmpty()) return name.trim();
        if (model != null && !model.trim().isEmpty()) return model.trim();
        return "未命名模型";
    }

    /** A profile needs at least an address and a model before requests can be sent. */
    public boolean isReady() {
        return baseUrl != null && !baseUrl.trim().isEmpty()
                && model != null && !model.trim().isEmpty();
    }
}
