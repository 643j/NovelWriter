package com.mojian.writer.data.ai;

import com.mojian.writer.model.AiProfile;

import java.util.ArrayList;
import java.util.List;

/** Built-in endpoint templates so users only need to fill in an API key (or local URL). */
public final class AiPresets {
    public static final class Preset {
        public final String label;
        public final String description;
        public final int protocol;
        public final String baseUrl;
        public final String model;
        public final boolean needsApiKey;

        Preset(String label, String description, int protocol, String baseUrl,
               String model, boolean needsApiKey) {
            this.label = label;
            this.description = description;
            this.protocol = protocol;
            this.baseUrl = baseUrl;
            this.model = model;
            this.needsApiKey = needsApiKey;
        }

        public AiProfile createProfile(String id) {
            return new AiProfile(id, label, protocol, baseUrl, "", model);
        }
    }

    public static final List<Preset> PRESETS = new ArrayList<>();

    static {
        PRESETS.add(new Preset("DeepSeek", "深度求索 · deepseek-chat，中文校对性价比之选",
                AiProfile.PROTOCOL_OPENAI, "https://api.deepseek.com/v1", "deepseek-chat", true));
        PRESETS.add(new Preset("月之暗面 Kimi", "Moonshot AI · 长文本与中文写作表现稳定",
                AiProfile.PROTOCOL_OPENAI, "https://api.moonshot.cn/v1", "moonshot-v1-8k", true));
        PRESETS.add(new Preset("通义千问 Qwen", "阿里云百炼兼容模式 · qwen-plus",
                AiProfile.PROTOCOL_OPENAI, "https://dashscope.aliyuncs.com/compatible-mode/v1", "qwen-plus", true));
        PRESETS.add(new Preset("智谱 GLM", "智谱开放平台 · glm-4-flash 轻量快速",
                AiProfile.PROTOCOL_OPENAI, "https://open.bigmodel.cn/api/paas/v4", "glm-4-flash", true));
        PRESETS.add(new Preset("OpenAI", "OpenAI 官方接口 · gpt-4o-mini",
                AiProfile.PROTOCOL_OPENAI, "https://api.openai.com/v1", "gpt-4o-mini", true));
        PRESETS.add(new Preset("OpenRouter", "聚合多模型网关 · 可按模型 ID 自由填写",
                AiProfile.PROTOCOL_OPENAI, "https://openrouter.ai/api/v1", "openai/gpt-4o-mini", true));
        PRESETS.add(new Preset("硅基流动 SiliconFlow", "OpenAI 兼容推理平台",
                AiProfile.PROTOCOL_OPENAI, "https://api.siliconflow.cn/v1", "Qwen/Qwen2.5-7B-Instruct", true));
        PRESETS.add(new Preset("Anthropic Claude", "Claude 原生 Messages 接口",
                AiProfile.PROTOCOL_ANTHROPIC, "https://api.anthropic.com", "claude-sonnet-4-20250514", true));
        PRESETS.add(new Preset("Google Gemini", "Gemini 原生 generateContent 接口",
                AiProfile.PROTOCOL_GEMINI, "https://generativelanguage.googleapis.com/v1beta", "gemini-2.0-flash", true));
        PRESETS.add(new Preset("本地 Ollama", "本机/局域网 Ollama · OpenAI 兼容，无需密钥",
                AiProfile.PROTOCOL_OPENAI, "http://127.0.0.1:11434/v1", "qwen2.5:7b", false));
        PRESETS.add(new Preset("本地 LM Studio", "本机 LM Studio 服务 · 无需密钥",
                AiProfile.PROTOCOL_OPENAI, "http://127.0.0.1:1234/v1", "local-model", false));
        PRESETS.add(new Preset("自定义 OpenAI 兼容", "任意兼容 /chat/completions 的中转或自建服务",
                AiProfile.PROTOCOL_OPENAI, "", "", false));
    }

    private AiPresets() {
    }
}
