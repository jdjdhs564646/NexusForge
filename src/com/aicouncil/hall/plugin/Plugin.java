package com.aicouncil.hall.plugin;

import org.json.JSONObject;

/** 插件数据模型：支持代码能力型插件（apk/pdf）和纯提示词规则插件（custom）。 */
public class Plugin {
    public String id, name, desc, color, type, prompt;
    public boolean builtin, enabled = true;

    public static final String TYPE_APK = "apk";
    public static final String TYPE_PDF = "pdf";
    public static final String TYPE_IMAGE = "image";
    public static final String TYPE_TTS = "tts";
    public static final String TYPE_HTML = "html";
    public static final String TYPE_CUSTOM = "custom";

    public static Plugin fromJson(JSONObject o) {
        Plugin p = new Plugin();
        p.id = o.optString("id", "");
        p.name = o.optString("name", "未命名插件");
        p.desc = o.optString("desc", "");
        p.color = o.optString("color", "#6C8CFF");
        p.type = o.optString("type", TYPE_CUSTOM);
        p.prompt = o.optString("prompt", "");
        p.builtin = o.optBoolean("builtin", false);
        p.enabled = o.optBoolean("enabled", true);
        return p;
    }

    public JSONObject toJson(boolean forExport) {
        JSONObject o = new JSONObject();
        try {
            o.put("id", forExport ? "custom_" + System.currentTimeMillis() : id);
            o.put("name", name);
            o.put("desc", desc == null ? "" : desc);
            o.put("color", color == null ? "#6C8CFF" : color);
            o.put("type", forExport ? TYPE_CUSTOM : type);
            o.put("prompt", prompt == null ? "" : prompt);
            o.put("enabled", forExport ? true : enabled);
            if (!forExport) o.put("builtin", builtin);
            else o.put("format", "aicouncil-plugin");
        } catch (Exception ignored) { }
        return o;
    }
}
