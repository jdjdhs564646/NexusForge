package com.aicouncil.hall;

/** 一位可参与议事的 AI 议员（= 服务商 + 模型）。 */
public class Member {
    public String key;        // "preset::model" 或 "custom:<id>"
    public String providerId; // preset id 或 custom id
    public String model;      // 请求体里的 model 字段
    public String name;       // 显示名（服务商 / 自定义名称）
    public String color;      // 形如 "#5B8CFF"
    public String mark;       // 头像单字
    public String persona;    // 人设描述
    public String protocol;   // "openai" | "anthropic"
    public String endpoint;
    public String apiKey;
    public boolean custom;
    public String extraHeadersJson;

    public String chipName() {
        return name + " · " + shortModel();
    }

    public String shortModel() {
        String m = model == null ? "" : model;
        int slash = m.lastIndexOf('/');
        if (slash >= 0 && slash < m.length() - 1) m = m.substring(slash + 1);
        if (m.length() > 18) m = m.substring(0, 17) + "…";
        return m;
    }

    public int colorInt() {
        try { return android.graphics.Color.parseColor(color); } catch (Exception e) { return 0xFF94A3B8; }
    }
}
