package com.aicouncil.hall.plugin;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 插件中心：内置插件、用户自定义插件、JSON 导入导出与启用状态管理。 */
public class PluginManager {

    private static final String SP = "aicouncil_plugins";
    private static final String KEY = "plugins_v1";

    private final SharedPreferences sp;
    private final List<Plugin> items = new ArrayList<Plugin>();

    public PluginManager(Context ctx) {
        sp = ctx.getApplicationContext().getSharedPreferences(SP, Context.MODE_PRIVATE);
        load();
    }

    private void load() {
        items.clear();
        for (Plugin b : builtins()) items.add(b);
        Map<String, Boolean> savedEnabled = new HashMap<String, Boolean>();
        Map<String, JSONObject> savedCustom = new HashMap<String, JSONObject>();
        String raw = sp.getString(KEY, null);
        if (raw != null) {
            try {
                JSONArray arr = new JSONArray(raw);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    String id = o.optString("id", "");
                    if (o.optBoolean("builtin", false)) savedEnabled.put(id, o.optBoolean("enabled", true));
                    else savedCustom.put(id, o);
                }
            } catch (Exception ignored) { }
        }
        for (Plugin p : items) {
            Boolean en = savedEnabled.get(p.id);
            if (en != null) p.enabled = en;
        }
        for (JSONObject o : savedCustom.values()) items.add(Plugin.fromJson(o));
    }

    public void save() {
        JSONArray arr = new JSONArray();
        for (Plugin p : items) arr.put(p.toJson(false));
        sp.edit().putString(KEY, arr.toString()).apply();
    }

    public List<Plugin> all() { return new ArrayList<Plugin>(items); }

    public Plugin byId(String id) {
        if (id == null) return null;
        for (Plugin p : items) if (id.equals(p.id)) return p;
        return null;
    }

    public List<Plugin> enabledAll() {
        List<Plugin> out = new ArrayList<Plugin>();
        for (Plugin p : items) if (p.enabled) out.add(p);
        return out;
    }

    /** 解析本次议事选中的插件；ids 为空时取全部全局启用的插件。 */
    public List<Plugin> forSession(List<String> ids) {
        List<Plugin> out = new ArrayList<Plugin>();
        if (ids == null) return enabledAll();
        for (String id : ids) {
            Plugin p = byId(id);
            if (p != null && p.enabled && !out.contains(p)) out.add(p);
        }
        return out;
    }

    public void setEnabled(String id, boolean enabled) {
        Plugin p = byId(id);
        if (p != null) { p.enabled = enabled; save(); }
    }

    public void saveCustom(Plugin p) {
        p.builtin = false;
        p.type = Plugin.TYPE_CUSTOM;
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).id.equals(p.id) && !items.get(i).builtin) {
                items.set(i, p); save(); return;
            }
        }
        if (p.id == null || p.id.isEmpty()) p.id = "custom_" + System.currentTimeMillis();
        items.add(p);
        save();
    }

    public boolean remove(String id) {
        for (int i = 0; i < items.size(); i++) {
            Plugin p = items.get(i);
            if (p.id.equals(id) && !p.builtin) { items.remove(i); save(); return true; }
        }
        return false;
    }

    public String exportJson(String id) {
        Plugin p = byId(id);
        if (p == null) return "";
        return p.toJson(true).toString();
    }

    /** 导入单个插件对象或插件数组 JSON，返回导入数量。 */
    public int importJson(String text) throws org.json.JSONException {
        if (text == null || text.trim().isEmpty()) throw new IllegalArgumentException("文件内容为空");
        List<JSONObject> objs = new ArrayList<JSONObject>();
        String t = text.trim();
        if (t.startsWith("[")) {
            JSONArray arr = new JSONArray(t);
            for (int i = 0; i < arr.length(); i++) { JSONObject o = arr.optJSONObject(i); if (o != null) objs.add(o); }
        } else {
            JSONObject o = new JSONObject(t);
            // 兼容带 plugins 包装的对象
            JSONArray arr = o.optJSONArray("plugins");
            if (arr != null && o.optString("name", "").isEmpty()) {
                for (int i = 0; i < arr.length(); i++) { JSONObject x = arr.optJSONObject(i); if (x != null) objs.add(x); }
            } else objs.add(o);
        }
        int n = 0;
        for (JSONObject o : objs) {
            String name = o.optString("name", "").trim();
            String prompt = o.optString("prompt", "").trim();
            if (name.isEmpty() || prompt.isEmpty()) continue;
            Plugin p = new Plugin();
            p.id = "custom_" + System.currentTimeMillis() + "_" + n;
            p.name = name.length() > 30 ? name.substring(0, 30) : name;
            p.desc = o.optString("desc", "").trim();
            String col = o.optString("color", "#6C8CFF");
            p.color = col.matches("^#[0-9a-fA-F]{6}$") ? col : "#6C8CFF";
            p.type = Plugin.TYPE_CUSTOM; // 外部插件安全地作为提示词规则插件运行
            p.prompt = prompt.length() > 12000 ? prompt.substring(0, 12000) : prompt;
            p.builtin = false; p.enabled = true;
            items.add(p); n++;
        }
        if (n == 0) throw new IllegalArgumentException("未找到有效的插件（需要至少包含 name 和 prompt 字段的 JSON 对象）");
        save();
        return n;
    }

    private static List<Plugin> builtins() {
        List<Plugin> l = new ArrayList<Plugin>();
        Plugin apk = new Plugin();
        apk.id = "builtin_apk"; apk.name = "原生 APK 工厂"; apk.type = Plugin.TYPE_APK;
        apk.color = "#10B981"; apk.builtin = true; apk.enabled = true;
        apk.desc = "议员们讨论并编写纯原生 Java 代码，在本机直接编译、打包、签名出可安装的原生 Android APK（不用网页、不套壳）。";
        apk.prompt = "本场启用了「原生 APK 工厂」插件：用户的目标成果包含可安装的原生 Android APK。\n" +
                "APK 相关文件规则（写代码时必须严格遵守，否则无法编译通过）：\n" +
                "1. 纯 Java 原生开发：Activity 继承 android.app.Activity，界面在 onCreate 里用 Java 代码 new 控件搭建（LinearLayout、TextView、EditText、Button、ScrollView 等）。严禁使用 WebView，严禁引用 R.layout / R.id / R.string / R.drawable 等任何 app 的 R 资源（直接用颜色数值和字面字符串），不要 XML 布局。\n" +
                "2. 只能使用 Android 系统 API（android.*、androidx 不可用）和 Java 标准库以及 org.json（系统自带）。不要引入第三方库，不要 Kotlin。\n" +
                "3. 兼容 Java 8 语法，事件监听优先写匿名内部类 new View.OnClickListener(){ public void onClick(View v){...} }，避免复杂泛型和外部依赖。\n" +
                "4. 项目根目录必须有一个 apk.json，格式：{\"appName\":\"应用中文名\",\"packageName\":\"com.example.xxx\",\"versionCode\":1,\"versionName\":\"1.0\",\"theme\":\"dark\",\"permissions\":[\"android.permission.INTERNET\"],\"mainActivity\":\"MainActivity\"}（theme 可选 dark/light/fullscreen；不需要联网时 permissions 可留空数组）。\n" +
                "5. Java 源码路径必须严格是 src/ + package 路径，例如 packageName 为 com.example.demo、类名 MainActivity，则路径为 src/com/example/demo/MainActivity.java，文件首行 package com.example.demo; 必须与目录一致，文件名与 public class 类名完全一致。\n" +
                "6. 单屏功能尽量集中写在一个 MainActivity.java 中（必要时可拆 1~3 个工具类），代码精简、自洽、完整可编译，保证 onCreate 不抛异常。";
        l.add(apk);

        Plugin pdf = new Plugin();
        pdf.id = "builtin_pdf"; pdf.name = "PDF 报告导出"; pdf.type = Plugin.TYPE_PDF;
        pdf.color = "#F59E0B"; pdf.builtin = true; pdf.enabled = true;
        pdf.desc = "讨论结束后自动把主持人总结与完整纪要排版生成一份原生 PDF 文件，可直接打开或分享。";
        pdf.prompt = "本场启用了「PDF 报告导出」插件：主持人的总结纪要会被排版成正式 PDF 报告。请主持人把纪要正文写得结构清晰、标题分明、段落精炼、重点突出。";
        l.add(pdf);

        Plugin code = new Plugin();
        code.id = "builtin_code"; code.name = "工程级代码交付"; code.type = Plugin.TYPE_CUSTOM;
        code.color = "#8B5CF6"; code.builtin = true; code.enabled = false;
        code.desc = "强化代码类议题的工程规范：标准目录结构、README、运行说明、禁止占位符省略。";
        code.prompt = "本场启用了「工程级代码交付」插件：所有代码产出按标准软件工程结构组织（src/ 源码、docs/ 文档、data/ 示例数据、根目录 README.md 与 使用说明.md）。所有代码必须完整可运行、关键函数带简洁注释、依赖与运行步骤写清楚，严禁任何「略」「TODO」「自行实现」式占位。";
        l.add(code);

        Plugin deep = new Plugin();
        deep.id = "builtin_deepreport"; deep.name = "深度调研报告"; deep.type = Plugin.TYPE_CUSTOM;
        deep.color = "#3B82F6"; deep.builtin = true; deep.enabled = false;
        deep.desc = "要求产出核心结论摘要、横向对比 CSV 表格、风险清单与决策建议书。";
        deep.prompt = "本场启用了「深度调研报告」插件：除了主报告外，规划中必须额外包含：① data/对比分析表.csv（结构化对比维度与数据）；② docs/风险与盲区清单.md（逐条列出风险、触发条件与对策）；③ docs/一页纸决策摘要.md（给决策者 3 分钟看懂的结论与行动建议）。";
        l.add(deep);
        return l;
    }
}
