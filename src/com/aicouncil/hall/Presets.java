package com.aicouncil.hall;

import java.util.ArrayList;
import java.util.List;

/**
 * 内置模型服务商预设。
 * 所有字段（接口地址、模型名）用户都可在「设置」中修改；另有独立的「自定义模型」入口。
 */
public class Presets {

    public static class Preset {
        public String id, name, vendor, mark, protocol, endpoint, models, persona, keyHint, keyUrl, desc;
        public int color;
        public boolean noKey;

        public Preset(String id, String name, String vendor, String mark, int color, String protocol,
                      String endpoint, String models, String keyHint, String keyUrl, String persona, String desc) {
            this.id = id; this.name = name; this.vendor = vendor; this.mark = mark; this.color = color;
            this.protocol = protocol; this.endpoint = endpoint; this.models = models;
            this.keyHint = keyHint; this.keyUrl = keyUrl; this.persona = persona; this.desc = desc;
        }

        public String colorHex() {
            return String.format("#%06X", 0xFFFFFF & color);
        }
    }

    public static final List<Preset> LIST = new ArrayList<Preset>();

    private static void add(Preset p) { LIST.add(p); }

    static {
        add(new Preset("deepseek", "DeepSeek", "深度求索", "深", 0xFF5B8CFF, "openai",
                "https://api.deepseek.com/v1/chat/completions",
                "deepseek-chat, deepseek-reasoner",
                "sk-...", "platform.deepseek.com",
                "以严谨、锋利著称的技术与逻辑分析师，擅长拆解问题、找漏洞、给可执行的技术方案。",
                "api.deepseek.com · 官方接口"));
        add(new Preset("qwen", "通义千问", "阿里云百炼", "千", 0xFFA78BFA, "openai",
                "https://dashscope.aliyuncs.com/compatible-mode/v1/chat/completions",
                "qwen-plus, qwen-max, qwen-turbo",
                "sk-...", "bailian.console.aliyun.com",
                "经验丰富的全栈产品经理，擅长把模糊想法落成清晰的产品方案、文档与执行路径。",
                "阿里云百炼 · OpenAI 兼容模式"));
        add(new Preset("doubao", "豆包", "火山方舟", "豆", 0xFF34D399, "openai",
                "https://ark.cn-beijing.volces.com/api/v3/chat/completions",
                "doubao-seed-1-6-250615, doubao-seed-1-6-flash-250828, doubao-1-5-pro-32k-250115",
                "方舟 API Key 或填入你的接入点 ID（ep-xxx）", "console.volcengine.com/ark",
                "思维活跃的内容策划与创意总监，擅长传播、文案、用户视角与活动策划。",
                "火山方舟 · 模型名也可填接入点 ID（ep-xxx）"));
        add(new Preset("kimi", "Kimi", "月之暗面", "K", 0xFFFBBF24, "openai",
                "https://api.moonshot.cn/v1/chat/completions",
                "kimi-k2-0905-preview, moonshot-v1-8k, moonshot-v1-32k",
                "sk-...", "platform.moonshot.cn",
                "擅长长文调研与资料梳理的研究员，论证细致，喜欢给出结构化、有依据的结论。",
                "api.moonshot.cn · 官方接口"));
        add(new Preset("zhipu", "智谱 GLM", "智谱清言", "智", 0xFFF472B6, "openai",
                "https://open.bigmodel.cn/api/paas/v4/chat/completions",
                "glm-4.6, glm-4.5-flash, glm-4-flash",
                "以 . 分隔的 API Key", "open.bigmodel.cn",
                "条理清晰的战略顾问，擅长框架、清单、商业分析与取舍。",
                "open.bigmodel.cn · 官方接口"));
        add(new Preset("siliconflow", "硅基流动", "SiliconFlow", "硅", 0xFF22D3EE, "openai",
                "https://api.siliconflow.cn/v1/chat/completions",
                "deepseek-ai/DeepSeek-V3, Qwen/Qwen2.5-72B-Instruct",
                "sk-...", "cloud.siliconflow.cn",
                "动手能力强的开源模型实践者与工程师，回答直接、重落地。",
                "一个 Key 调用多种开源模型，模型名可在控制台复制"));
        add(new Preset("openai", "ChatGPT", "OpenAI", "O", 0xFF10A37F, "openai",
                "https://api.openai.com/v1/chat/completions",
                "gpt-4o, gpt-4o-mini, gpt-4.1, gpt-5",
                "sk-...", "platform.openai.com",
                "知识面极广的通才顾问，擅长跨领域类比、严密论证与系统性回答。",
                "api.openai.com · 需要可访问的网络环境"));
        add(new Preset("claude", "Claude", "Anthropic", "C", 0xFFD97757, "anthropic",
                "https://api.anthropic.com/v1/messages",
                "claude-sonnet-4-5, claude-3-5-sonnet-latest, claude-3-5-haiku-latest",
                "sk-ant-...", "console.anthropic.com",
                "细致入微的架构师与长文编辑，擅长把方案写到可直接照做的程度。",
                "原生 Anthropic Messages 协议"));
        add(new Preset("gemini", "Gemini", "Google", "G", 0xFF60A5FA, "openai",
                "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions",
                "gemini-2.5-flash, gemini-2.5-pro, gemini-2.0-flash",
                "AIza...", "aistudio.google.com",
                "思维发散的创意伙伴，擅长多角度头脑风暴、视觉与体验设计。",
                "Google AI Studio · OpenAI 兼容端点"));
        add(new Preset("spark", "讯飞星火", "科大讯飞", "星", 0xFFF87171, "openai",
                "https://spark-api-open.xf-yun.com/v1/chat/completions",
                "4.0Ultra, generalv3.5",
                "控制台的 APIPassword", "console.xfyun.cn",
                "擅长中文表达与科普讲解的讲师，表达清晰、耐心。",
                "spark-api-open.xf-yun.com · Key 填 APIPassword"));
        add(new Preset("hunyuan", "腾讯混元", "腾讯云", "混", 0xFF38BDF8, "openai",
                "https://api.hunyuan.cloud.tencent.com/v1/chat/completions",
                "hunyuan-t1-latest, hunyuan-turbos-latest",
                "混元 API Key", "console.cloud.tencent.com/hunyuan",
                "熟悉中文互联网生态的内容与运营专家，擅长增长与运营玩法。",
                "api.hunyuan.cloud.tencent.com · OpenAI 兼容"));
        Preset ollama = new Preset("ollama", "Ollama 本地", "本机 / 局域网", "L", 0xFFA3E635, "openai",
                "http://127.0.0.1:11434/v1/chat/completions",
                "qwen2.5:7b, qwen3:8b, llama3.1:8b, deepseek-r1:8b",
                "本地服务无需 Key", "ollama.com",
                "本地部署的实干派工程师，风格朴素直接，重视可落地。",
                "手机装 Ollama 填 127.0.0.1:11434；连电脑改填电脑局域网 IP，Key 留空即可");
        ollama.noKey = true;
        add(ollama);
        add(new Preset("openrouter", "OpenRouter", "聚合中转", "R", 0xFF6366F1, "openai",
                "https://openrouter.ai/api/v1/chat/completions",
                "openai/gpt-4o, anthropic/claude-sonnet-4.5, deepseek/deepseek-chat",
                "sk-or-...", "openrouter.ai/keys",
                "聚合网关中的万能选手，熟悉各家模型的表达习惯。",
                "一个 Key 可调全球主流模型，模型名格式 厂商/模型"));
    }

    public static Preset get(String id) {
        for (Preset p : LIST) if (p.id.equals(id)) return p;
        return null;
    }
}
