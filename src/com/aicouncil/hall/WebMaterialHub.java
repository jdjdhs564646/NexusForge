package com.aicouncil.hall;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;

/** 联网素材引擎：无需额外 API Key，聚合 Bing 网页、GitHub 开源仓库、Iconify 免费矢量图标素材。 */
public class WebMaterialHub {

    public static final String PREFS = "web_material_prefs";
    public static final String KEY_AUTO = "auto_search";

    public static boolean isAutoSearch(Context ctx) {
        try {
            return ctx.getSharedPreferences(PREFS, 0).getBoolean(KEY_AUTO, true);
        } catch (Exception e) { return true; }
    }

    public static void setAutoSearch(Context ctx, boolean on) {
        try { ctx.getSharedPreferences(PREFS, 0).edit().putBoolean(KEY_AUTO, on).apply(); } catch (Exception ignored) { }
    }

    // ================= 数据结构（纯 Java） =================

    public static class WebItem {
        public String title = "", snippet = "", url = "";
    }

    public static class IconItem {
        public String id = "";          // e.g. material-symbols:alarm
        public String shortName = "";   // e.g. alarm
        public String pathData = "";    // 合并后的 SVG path d
    }

    public static class Bundle {
        public String query = "";
        public List<WebItem> webs = new ArrayList<WebItem>();
        public List<String[]> repos = new ArrayList<String[]>(); // {fullName, desc, stars, url}
        public List<IconItem> icons = new ArrayList<IconItem>();
        public String errorNote = "";

        public String toMarkdown() {
            StringBuilder sb = new StringBuilder("# 联网素材包：" + query + "\n\n> 由智创聚核「联网素材库」实时检索生成\n\n");
            if (!webs.isEmpty()) {
                sb.append("## 一、网页资料参考\n\n");
                for (WebItem w : webs) sb.append("- **").append(w.title).append("**：").append(w.snippet).append("\n  来源：").append(w.url).append("\n");
                sb.append("\n");
            }
            if (!repos.isEmpty()) {
                sb.append("## 二、GitHub 开源项目参考\n\n");
                for (String[] r : repos) sb.append("- **").append(r[0]).append("**（★ ").append(r[2]).append("）：").append(r[1]).append("\n  ").append(r[3]).append("\n");
                sb.append("\n");
            }
            if (!icons.isEmpty()) {
                sb.append("## 三、可用矢量图标素材（").append(icons.size()).append(" 个）\n\n");
                for (IconItem ic : icons) sb.append("- 图标 `").append(ic.shortName).append("`（").append(ic.id).append("）：路径长度 ").append(ic.pathData.length()).append(" 字符\n");
                sb.append("\n纯 Java 绘制代码已生成在 `src/SvgIconAssets.java`（无需任何 res/drawable 资源或 R 类）。\n");
            }
            return sb.toString();
        }

        public String digestForPrompt() {
            StringBuilder sb = new StringBuilder();
            sb.append("【🌐 实时联网检索到的真实素材（关键词：").append(query).append("）】\n");
            if (!webs.isEmpty()) {
                sb.append("▶ 网页资料摘要：\n");
                for (WebItem w : webs) {
                    sb.append("- ").append(w.title).append("：").append(clip(w.snippet, 180)).append("\n");
                }
            }
            if (!repos.isEmpty()) {
                sb.append("▶ GitHub 开源参考：\n");
                for (String[] r : repos) sb.append("- ").append(r[0]).append(" (★").append(r[2]).append("): ").append(clip(r[1], 140)).append("\n");
            }
            if (!icons.isEmpty()) {
                sb.append("▶ 已搜到 ").append(icons.size()).append(" 个可用开源矢量图标（纯 Java Path 内嵌，无需 R.drawable）：");
                List<String> names = new ArrayList<String>();
                for (int i = 0; i < Math.min(icons.size(), 6); i++) names.add(icons.get(i).shortName);
                StringBuilder jn = new StringBuilder(); for (int ni = 0; ni < names.size(); ni++) { if (ni > 0) jn.append(", "); jn.append(names.get(ni)); } sb.append(jn.toString()).append("。");
            }
            sb.append("\n使用要求：以上是刚联网查到的真实外部资料，请优先参考其中的具体数据、配色或方案，不要假装没查到；若使用了矢量图标，请用纯 Java 自定义 View 绘制 Path 路径，严禁使用 R.drawable。");
            return sb.toString();
        }
    }

    // ================= 纯 Java 解析器（JVM 可测） =================

    private static final Pattern RE_LI = Pattern.compile("<li[^>]*class=\"[^\"]*b_algo[^\"]*\"[^>]*>([\\s\\S]*?)</li>", Pattern.CASE_INSENSITIVE);
    private static final Pattern RE_H2A = Pattern.compile("<h2[^>]*>[\\s\\S]*?<a[^>]*href=\"([^\"]+)\"[^>]*>([\\s\\S]*?)</a>[\\s\\S]*?</h2>", Pattern.CASE_INSENSITIVE);
    private static final Pattern RE_P = Pattern.compile("<p[^>]*>([\\s\\S]*?)</p>", Pattern.CASE_INSENSITIVE);
    private static final Pattern RE_TAG = Pattern.compile("<[^>]+>");

    public static List<WebItem> parseBingHtml(String html, int limit) {
        List<WebItem> out = new ArrayList<WebItem>();
        if (html == null) return out;
        // 按 <li ... b_algo ...> 起点位置切块，避免块内嵌套 </li> 提前截断
        List<Integer> starts = new ArrayList<Integer>();
        Matcher sm = Pattern.compile("<li[^>]*class=\"[^\"]*b_algo[^\"]*\"[^>]*>", Pattern.CASE_INSENSITIVE).matcher(html);
        while (sm.find()) starts.add(sm.start());
        for (int i = 0; i < starts.size() && out.size() < limit; i++) {
            int st = starts.get(i);
            int en = i + 1 < starts.size() ? starts.get(i + 1) : Math.min(html.length(), st + 18000);
            String block = html.substring(st, en);
            block = block.replaceAll("(?is)<(script|style|link)[^>]*>([\\s\\S]*?)</\\1>", " ").replaceAll("(?is)<link[^>]*>", " ");
            Matcher h2m = Pattern.compile("<h2[^>]*>([\\s\\S]*?)</h2>", Pattern.CASE_INSENSITIVE).matcher(block);
            if (!h2m.find()) continue;
            WebItem w = new WebItem();
            w.title = cleanText(h2m.group(1));
            Matcher urlm = Pattern.compile("<a[^>]*href=\"(https?://[^\"]+)\"[^>]*>\\s*<h2", Pattern.CASE_INSENSITIVE).matcher(block);
            if (urlm.find()) w.url = decodeEntities(urlm.group(1));
            else {
                Matcher um2 = Pattern.compile("href=\"(https?://[^\"]+)\"").matcher(block);
                while (um2.find()) { String u = um2.group(1); if (u.contains(".bing.com") || u.contains("microsoft.com") || u.contains("go.microsoft")) continue; w.url = decodeEntities(u); break; }
            }
            Matcher pm = Pattern.compile("<p[^>]*>([\\s\\S]*?)</p>", Pattern.CASE_INSENSITIVE).matcher(block);
            if (pm.find()) w.snippet = cleanText(pm.group(1));
            if (w.snippet.isEmpty()) {
                Matcher dm = Pattern.compile("<div[^>]*class=\"[^\"]*(?:b_caption|b_lineclamp)[^\"]*\"[^>]*>([\\s\\S]*?)</div>", Pattern.CASE_INSENSITIVE).matcher(block);
                if (dm.find()) w.snippet = cleanText(dm.group(1));
            }
            if (w.title.length() > 2) out.add(w);
        }
        return out;
    }

    public static List<String[]> parseGithubReposJson(String json) {
        List<String[]> out = new ArrayList<String[]>();
        try {
            JSONObject root = new JSONObject(json);
            JSONArray arr = root.optJSONArray("items");
            if (arr == null) return out;
            for (int i = 0; i < arr.length() && out.size() < 5; i++) {
                JSONObject it = arr.optJSONObject(i);
                if (it == null) continue;
                out.add(new String[]{
                        it.optString("full_name", ""),
                        it.optString("description", "（无简介）"),
                        String.valueOf(it.optInt("stargazers_count", 0)),
                        it.optString("html_url", "")
                });
            }
        } catch (Exception ignored) { }
        return out;
    }

    public static List<String> parseIconSearchIds(String json, int limit) {
        List<String> out = new ArrayList<String>();
        try {
            JSONArray arr = new JSONObject(json).optJSONArray("icons");
            if (arr == null) return out;
            for (int i = 0; i < arr.length() && out.size() < limit; i++) {
                String s = arr.optString(i, "");
                if (!s.isEmpty()) out.add(s);
            }
        } catch (Exception ignored) { }
        return out;
    }

    private static final Pattern RE_PATH_D = Pattern.compile("<path[^>]*?\\bd=\"([^\"]+)\"", Pattern.CASE_INSENSITIVE);

    public static String extractSvgPathData(String svgXml) {
        if (svgXml == null) return "";
        StringBuilder sb = new StringBuilder();
        Matcher m = RE_PATH_D.matcher(svgXml);
        while (m.find()) {
            String d = m.group(1).trim();
            if (d.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(d);
        }
        return sb.toString();
    }

    public static String cleanText(String html) {
        if (html == null) return "";
        return decodeEntities(RE_TAG.matcher(html).replaceAll(" ")).replaceAll("\\s+", " ").trim();
    }

    public static String decodeEntities(String s) {
        if (s == null) return "";
        String r = s.replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
                .replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'")
                .replace("&nbsp;", " ").replace("&mdash;", "—").replace("&hellip;", "…");
        Matcher m = Pattern.compile("&#(x?[0-9a-fA-F]+);").matcher(r);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String h = m.group(1);
            try {
                int code = h.startsWith("x") || h.startsWith("X") ? Integer.parseInt(h.substring(1), 16) : Integer.parseInt(h);
                m.appendReplacement(sb, Matcher.quoteReplacement(new String(Character.toChars(code))));
            } catch (Exception e) { m.appendReplacement(sb, ""); }
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private static String clip(String s, int n) {
        if (s == null) return "";
        return s.length() > n ? s.substring(0, n) + "…" : s;
    }

    // ================= 导出纯 Java 图标绘制文件（子 APK 零资源依赖） =================

    /** 生成一个独立可编译的 SvgIconAssets.java：含纯 Java 矢量路径解析器与所有搜到的图标路径常量。 */
    public static String buildJavaIconClass(String className, List<IconItem> icons) {
        StringBuilder sb = new StringBuilder();
        sb.append("import android.content.Context;\nimport android.graphics.Canvas;\nimport android.graphics.Paint;\nimport android.graphics.Path;\nimport android.view.View;\n\n");
        sb.append("/** 由智创聚核「联网素材库」自动生成的纯 Java 矢量图标控件。用法：new SvgIconAssets(this, SvgIconAssets.ALARM).setColor(0xFF6C8CFF) */\n");
        sb.append("public class ").append(className).append(" extends View {\n");
        sb.append("    public static final String[][] ICONS = {\n");
        for (int i = 0; i < icons.size(); i++) {
            IconItem ic = icons.get(i);
            sb.append("        {\"").append(escapeJava(ic.shortName.toUpperCase(Locale.ROOT).replace('-', '_'))).append("\", \"").append(ic.pathData).append("\"}");
            if (i < icons.size() - 1) sb.append(',');
            sb.append("\n");
        }
        sb.append("    };\n");
        for (int i = 0; i < icons.size(); i++) {
            String cname = icons.get(i).shortName.toUpperCase(Locale.ROOT).replace('-', '_').replaceAll("[^A-Z0-9_]", "_");
            sb.append("    public static final int ID_").append(i).append(" = ").append(i).append(";\n");
            sb.append("    public static final String KEY_").append(cname).append(" = \"").append(cname).append("\";\n");
        }
        sb.append("    private String d; private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG); private int color = 0xFF3B82F6;\n");
        sb.append("    public ").append(className).append("(Context c) { super(c); paint.setStyle(Paint.Style.FILL); }\n");
        sb.append("    public ").append(className).append("(Context c, String key) { this(c); setIcon(key); }\n");
        sb.append("    public ").append(className).append(" setIcon(String key) { this.d = getPath(key); invalidate(); return this; }\n");
        sb.append("    public static String getPath(String key) { if (key != null) for (String[] pair : ICONS) if (pair[0].equalsIgnoreCase(key)) return pair[1]; return ICONS.length > 0 ? ICONS[0][1] : \"\"; }\n");
        sb.append("    public ").append(className).append(" setColor(int c) { this.color = c; invalidate(); return this; }\n");
        sb.append("    @Override protected void onDraw(Canvas canvas) { super.onDraw(canvas); int w = getWidth(), h = getHeight(); if (w <= 0 || h <= 0 || d == null || d.isEmpty()) return; canvas.save(); float sc = Math.min(w, h) / 24f * 0.88f; canvas.translate((w - 24 * sc) / 2f, (h - 24 * sc) / 2f); canvas.scale(sc, sc); paint.setColor(color); canvas.drawPath(build(d), paint); canvas.restore(); }\n");
        sb.append(STATIC_PATH_BUILDER_SRC);
        sb.append("}\n");
        return sb.toString();
    }

    private static String escapeJava(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    /** 内嵌到导出 Java 文件里的纯代码 Path 构建器（仅使用 android.graphics.Path，无 R 资源依赖）。 */
    public static final String STATIC_PATH_BUILDER_SRC = "    private static android.graphics.Path build(String d) {\n"
        + "        final android.graphics.Path p = new android.graphics.Path();\n"
        + "        parse(d, 1f, new Sink() {\n"
        + "            public void moveTo(float x, float y) { p.moveTo(x, y); }\n"
        + "            public void lineTo(float x, float y) { p.lineTo(x, y); }\n"
        + "            public void cubicTo(float x1, float y1, float x2, float y2, float x, float y) { p.cubicTo(x1, y1, x2, y2, x, y); }\n"
        + "            public void quadTo(float cx, float cy, float x, float y) { p.quadTo(cx, cy, x, y); }\n"
        + "            public void close() { p.close(); }\n"
        + "        });\n"
        + "        return p;\n"
        + "    }\n"
        + "    private interface Sink { void moveTo(float x, float y); void lineTo(float x, float y); void cubicTo(float x1, float y1, float x2, float y2, float x, float y); void quadTo(float cx, float cy, float x, float y); void close(); }\n"
        + "    public static void parse(String d, float scale, Sink out) {\n"
        + "        if (d == null) return;\n"
        + "        parseScaled(d, scale, scale, out);\n"
        + "    }\n"
        + "\n"
        + "    public static void parseScaled(String d, float sx, float sy, Sink out) {\n"
        + "        if (d == null) return;\n"
        + "        int[] pos = {0};\n"
        + "        char cmd = 'M';\n"
        + "        float cx = 0, cy = 0, sx0 = 0, sy0 = 0;\n"
        + "        float lastCx1 = 0, lastCy1 = 0, lastQx = 0, lastQy = 0;\n"
        + "        char lastCmd = 0;\n"
        + "        int guard = 0;\n"
        + "        while (true) {\n"
        + "            skipSep(d, pos);\n"
        + "            if (pos[0] >= d.length()) break;\n"
        + "            if (++guard > 200000) break;\n"
        + "            char ch = d.charAt(pos[0]);\n"
        + "            if (isCmd(ch)) {\n"
        + "                cmd = ch;\n"
        + "                pos[0]++;\n"
        + "            } else if (!isNumStart(ch)) {\n"
        + "                pos[0]++;\n"
        + "                continue;\n"
        + "            }\n"
        + "            boolean rel = Character.isLowerCase(cmd);\n"
        + "            char uc = Character.toUpperCase(cmd);\n"
        + "            switch (uc) {\n"
        + "                case 'M': {\n"
        + "                    if (pos[0] < d.length() && hasNum(d, pos[0])) {\n"
        + "                        float x = num(d, pos), y = num(d, pos);\n"
        + "                        if (rel) { x += cx; y += cy; }\n"
        + "                        cx = x; cy = y; sx0 = x; sy0 = y;\n"
        + "                        out.moveTo(x * sx, y * sy);\n"
        + "                        lastCmd = 'M';\n"
        + "                        // 后续隐式坐标按 L 处理\n"
        + "                        while (pos[0] < d.length() && hasNum(d, pos[0])) {\n"
        + "                            x = num(d, pos); y = num(d, pos);\n"
        + "                            if (rel) { x += cx; y += cy; }\n"
        + "                            cx = x; cy = y;\n"
        + "                            out.lineTo(x * sx, y * sy);\n"
        + "                            lastCmd = 'L';\n"
        + "                        }\n"
        + "                    }\n"
        + "                    break;\n"
        + "                }\n"
        + "                case 'L': {\n"
        + "                    while (pos[0] < d.length() && hasNum(d, pos[0])) {\n"
        + "                        float x = num(d, pos), y = num(d, pos);\n"
        + "                        if (rel) { x += cx; y += cy; }\n"
        + "                        cx = x; cy = y;\n"
        + "                        out.lineTo(x * sx, y * sy);\n"
        + "                        lastCmd = 'L';\n"
        + "                    }\n"
        + "                    break;\n"
        + "                }\n"
        + "                case 'H': {\n"
        + "                    while (pos[0] < d.length() && hasNum(d, pos[0])) {\n"
        + "                        float x = num(d, pos);\n"
        + "                        if (rel) x += cx;\n"
        + "                        cx = x;\n"
        + "                        out.lineTo(x * sx, cy * sy);\n"
        + "                        lastCmd = 'H';\n"
        + "                    }\n"
        + "                    break;\n"
        + "                }\n"
        + "                case 'V': {\n"
        + "                    while (pos[0] < d.length() && hasNum(d, pos[0])) {\n"
        + "                        float y = num(d, pos);\n"
        + "                        if (rel) y += cy;\n"
        + "                        cy = y;\n"
        + "                        out.lineTo(cx * sx, y * sy);\n"
        + "                        lastCmd = 'V';\n"
        + "                    }\n"
        + "                    break;\n"
        + "                }\n"
        + "                case 'C': {\n"
        + "                    while (pos[0] < d.length() && hasNum(d, pos[0])) {\n"
        + "                        float x1 = num(d, pos), y1 = num(d, pos), x2 = num(d, pos), y2 = num(d, pos), x = num(d, pos), y = num(d, pos);\n"
        + "                        if (rel) { x1 += cx; y1 += cy; x2 += cx; y2 += cy; x += cx; y += cy; }\n"
        + "                        out.cubicTo(x1 * sx, y1 * sy, x2 * sx, y2 * sy, x * sx, y * sy);\n"
        + "                        lastCx1 = x2; lastCy1 = y2; cx = x; cy = y;\n"
        + "                        lastCmd = 'C';\n"
        + "                    }\n"
        + "                    break;\n"
        + "                }\n"
        + "                case 'S': {\n"
        + "                    while (pos[0] < d.length() && hasNum(d, pos[0])) {\n"
        + "                        float x1 = cx, y1 = cy;\n"
        + "                        if (lastCmd == 'C' || lastCmd == 'S') { x1 = 2 * cx - lastCx1; y1 = 2 * cy - lastCy1; }\n"
        + "                        float x2 = num(d, pos), y2 = num(d, pos), x = num(d, pos), y = num(d, pos);\n"
        + "                        if (rel) { x2 += cx; y2 += cy; x += cx; y += cy; }\n"
        + "                        out.cubicTo(x1 * sx, y1 * sy, x2 * sx, y2 * sy, x * sx, y * sy);\n"
        + "                        lastCx1 = x2; lastCy1 = y2; cx = x; cy = y;\n"
        + "                        lastCmd = 'S';\n"
        + "                    }\n"
        + "                    break;\n"
        + "                }\n"
        + "                case 'Q': {\n"
        + "                    while (pos[0] < d.length() && hasNum(d, pos[0])) {\n"
        + "                        float qx = num(d, pos), qy = num(d, pos), x = num(d, pos), y = num(d, pos);\n"
        + "                        if (rel) { qx += cx; qy += cy; x += cx; y += cy; }\n"
        + "                        out.quadTo(qx * sx, qy * sy, x * sx, y * sy);\n"
        + "                        lastQx = qx; lastQy = qy; cx = x; cy = y;\n"
        + "                        lastCmd = 'Q';\n"
        + "                    }\n"
        + "                    break;\n"
        + "                }\n"
        + "                case 'T': {\n"
        + "                    while (pos[0] < d.length() && hasNum(d, pos[0])) {\n"
        + "                        float qx = cx, qy = cy;\n"
        + "                        if (lastCmd == 'Q' || lastCmd == 'T') { qx = 2 * cx - lastQx; qy = 2 * cy - lastQy; }\n"
        + "                        float x = num(d, pos), y = num(d, pos);\n"
        + "                        if (rel) { x += cx; y += cy; }\n"
        + "                        out.quadTo(qx * sx, qy * sy, x * sx, y * sy);\n"
        + "                        lastQx = qx; lastQy = qy; cx = x; cy = y;\n"
        + "                        lastCmd = 'T';\n"
        + "                    }\n"
        + "                    break;\n"
        + "                }\n"
        + "                case 'A': {\n"
        + "                    while (pos[0] < d.length() && hasNum(d, pos[0])) {\n"
        + "                        float rx = num(d, pos), ry = num(d, pos), rot = num(d, pos);\n"
        + "                        skipSep(d, pos);\n"
        + "                        int large = num(d, pos) != 0 ? 1 : 0;\n"
        + "                        skipSep(d, pos);\n"
        + "                        int sweep = num(d, pos) != 0 ? 1 : 0;\n"
        + "                        float x = num(d, pos), y = num(d, pos);\n"
        + "                        if (rel) { x += cx; y += cy; }\n"
        + "                        arcToCubics(cx, cy, rx, ry, rot, large, sweep, x, y, sx, sy, out);\n"
        + "                        cx = x; cy = y;\n"
        + "                        lastCmd = 'A';\n"
        + "                    }\n"
        + "                    break;\n"
        + "                }\n"
        + "                case 'Z': {\n"
        + "                    out.close();\n"
        + "                    cx = sx0; cy = sy0;\n"
        + "                    lastCmd = 'Z';\n"
        + "                    break;\n"
        + "                }\n"
        + "                default:\n"
        + "                    lastCmd = 0;\n"
        + "                    break;\n"
        + "            }\n"
        + "        }\n"
        + "    }\n"
        + "\n"
        + "    private static void arcToCubics(float x1, float y1, float rx, float ry, float phiDeg, int large, int sweep,\n"
        + "                                    float x2, float y2, float sx, float sy, Sink out) {\n"
        + "        if (rx == 0 || ry == 0) { out.lineTo(x2 * sx, y2 * sy); return; }\n"
        + "        rx = Math.abs(rx); ry = Math.abs(ry);\n"
        + "        double phi = Math.toRadians(phiDeg);\n"
        + "        double cosP = Math.cos(phi), sinP = Math.sin(phi);\n"
        + "        double dx2 = (x1 - x2) / 2.0, dy2 = (y1 - y2) / 2.0;\n"
        + "        double x1p = cosP * dx2 + sinP * dy2;\n"
        + "        double y1p = -sinP * dx2 + cosP * dy2;\n"
        + "        double lam = (x1p * x1p) / (rx * rx) + (y1p * y1p) / (ry * ry);\n"
        + "        if (lam > 1) { double s = Math.sqrt(lam); rx *= s; ry *= s; }\n"
        + "        double num = rx * rx * ry * ry - rx * rx * y1p * y1p - ry * ry * x1p * x1p;\n"
        + "        double den = rx * rx * y1p * y1p + ry * ry * x1p * x1p;\n"
        + "        double co = Math.sqrt(Math.max(0, num / (den == 0 ? 1e-12 : den)));\n"
        + "        if (large == sweep) co = -co;\n"
        + "        double cxp = co * (rx * y1p) / ry;\n"
        + "        double cyp = -co * (ry * x1p) / rx;\n"
        + "        double cx0 = cosP * cxp - sinP * cyp + (x1 + x2) / 2.0;\n"
        + "        double cy0 = sinP * cxp + cosP * cyp + (y1 + y2) / 2.0;\n"
        + "        double a1 = angleOf(1, 0, (x1p - cxp) / rx, (y1p - cyp) / ry);\n"
        + "        double da = angleOf((x1p - cxp) / rx, (y1p - cyp) / ry, (-x1p - cxp) / rx, (-y1p - cyp) / ry);\n"
        + "        if (sweep == 0 && da > 0) da -= 2 * Math.PI;\n"
        + "        else if (sweep == 1 && da < 0) da += 2 * Math.PI;\n"
        + "        int segs = (int) Math.ceil(Math.abs(da) / (Math.PI / 2));\n"
        + "        if (segs == 0) return;\n"
        + "        double step = da / segs;\n"
        + "        double t = 4.0 / 3.0 * Math.tan(step / 4.0);\n"
        + "        for (int i = 0; i < segs; i++) {\n"
        + "            double a = a1 + i * step;\n"
        + "            double b = a + step;\n"
        + "            double p0x = cx0 + rx * (Math.cos(a) * cosP - Math.sin(a) * sinP) - rx * 0;\n"
        + "            double p0y = cy0 + rx * 0 + ry * Math.sin(a) * cosP;\n"
        + "            // 直接用精确单位圆参数公式，避免上面混项：\n"
        + "            p0x = cx0 + (rx * Math.cos(a) * cosP - ry * Math.sin(a) * sinP);\n"
        + "            p0y = cy0 + (rx * Math.cos(a) * sinP + ry * Math.sin(a) * cosP);\n"
        + "            double ux = -rx * Math.sin(a) * cosP - ry * Math.cos(a) * sinP;\n"
        + "            double uy = -rx * Math.sin(a) * sinP + ry * Math.cos(a) * cosP;\n"
        + "            double p3x = cx0 + (rx * Math.cos(b) * cosP - ry * Math.sin(b) * sinP);\n"
        + "            double p3y = cy0 + (rx * Math.cos(b) * sinP + ry * Math.sin(b) * cosP);\n"
        + "            double vx = -rx * Math.sin(b) * cosP - ry * Math.cos(b) * sinP;\n"
        + "            double vy = -rx * Math.sin(b) * sinP + ry * Math.cos(b) * cosP;\n"
        + "            float c1x = (float) (p0x + t * ux), c1y = (float) (p0y + t * uy);\n"
        + "            float c2x = (float) (p3x - t * vx), c2y = (float) (p3y - t * vy);\n"
        + "            out.cubicTo(c1x * sx, c1y * sy, c2x * sx, c2y * sy, (float) p3x * sx, (float) p3y * sy);\n"
        + "        }\n"
        + "    }\n"
        + "\n"
        + "    private static double angleOf(double ux, double uy, double vx, double vy) {\n"
        + "        double dot = ux * vx + uy * vy;\n"
        + "        double len = Math.sqrt((ux * ux + uy * uy) * (vx * vx + vy * vy));\n"
        + "        double a = Math.acos(Math.max(-1, Math.min(1, dot / (len == 0 ? 1e-12 : len))));\n"
        + "        return (ux * vy - uy * vx < 0) ? -a : a;\n"
        + "    }\n"
        + "\n"
        + "    private static boolean isCmd(char c) {\n"
        + "        return \"MmLlHhVvCcSsQqTtAaZz\".indexOf(c) >= 0;\n"
        + "    }\n"
        + "\n"
        + "    private static boolean isNumStart(char c) {\n"
        + "        return (c >= '0' && c <= '9') || c == '-' || c == '+' || c == '.';\n"
        + "    }\n"
        + "\n"
        + "    private static void skipSep(String s, int[] p) {\n"
        + "        while (p[0] < s.length()) {\n"
        + "            char c = s.charAt(p[0]);\n"
        + "            if (c == ' ' || c == ',' || c == '\\n' || c == '\\r' || c == '\\t' || c == '\\f') p[0]++;\n"
        + "            else break;\n"
        + "        }\n"
        + "    }\n"
        + "\n"
        + "    private static boolean hasNum(String s, int start) {\n"
        + "        for (int i = start; i < s.length(); i++) {\n"
        + "            char c = s.charAt(i);\n"
        + "            if (c == ' ' || c == ',' || c == '\\n' || c == '\\t' || c == '\\r') continue;\n"
        + "            return isNumStart(c);\n"
        + "        }\n"
        + "        return false;\n"
        + "    }\n"
        + "\n"
        + "    private static float num(String s, int[] p) {\n"
        + "        skipSep(s, p);\n"
        + "        int st = p[0];\n"
        + "        if (p[0] < s.length() && (s.charAt(p[0]) == '-' || s.charAt(p[0]) == '+')) p[0]++;\n"
        + "        boolean dot = false;\n"
        + "        while (p[0] < s.length()) {\n"
        + "            char c = s.charAt(p[0]);\n"
        + "            if (c >= '0' && c <= '9') { p[0]++; continue; }\n"
        + "            if (c == '.' && !dot) { dot = true; p[0]++; continue; }\n"
        + "            if (c == 'e' || c == 'E') {\n"
        + "                p[0]++;\n"
        + "                if (p[0] < s.length() && (s.charAt(p[0]) == '-' || s.charAt(p[0]) == '+')) p[0]++;\n"
        + "                while (p[0] < s.length() && s.charAt(p[0]) >= '0' && s.charAt(p[0]) <= '9') p[0]++;\n"
        + "            }\n"
        + "            break;\n"
        + "        }\n"
        + "        String t = s.substring(st, p[0]);\n"
        + "        try { return Float.parseFloat(t); } catch (Exception e) { return 0f; }\n"
        + "    }\n";

    // ================= 网络检索（Android 端） =================

    public static String httpGet(String urlStr, int timeoutMs) throws Exception {
        return new String(httpGetBytes(urlStr, timeoutMs), "UTF-8");
    }

    public static byte[] httpGetBytes(String urlStr, int timeoutMs) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new java.net.URL(urlStr).openConnection();
        conn.setConnectTimeout(timeoutMs);
        conn.setReadTimeout(timeoutMs);
        conn.setRequestMethod("GET");
        conn.setInstanceFollowRedirects(true);
        conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13; 2304FPN6DC) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Mobile Safari/537.36");
        conn.setRequestProperty("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8");
        conn.setRequestProperty("Accept-Encoding", "gzip");
        try {
            int code = conn.getResponseCode();
            InputStream in = code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream();
            if (in == null) throw new java.io.IOException("HTTP " + code);
            String enc = conn.getContentEncoding();
            if (enc != null && enc.toLowerCase(Locale.ROOT).contains("gzip")) in = new GZIPInputStream(in);
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) bos.write(buf, 0, n);
            in.close();
            if (code < 200 || code >= 300) throw new java.io.IOException("HTTP " + code);
            return bos.toByteArray();
        } finally {
            conn.disconnect();
        }
    }

    public static List<WebItem> searchWebSync(String q, int limit) {
        String enc;
        try { enc = URLEncoder.encode(q, "UTF-8"); } catch (Exception e) { enc = q; }
        try {
            String html = httpGet("https://cn.bing.com/search?q=" + enc + "&setlang=zh-hans", 8000);
            List<WebItem> list = parseBingHtml(html, limit);
            if (!list.isEmpty()) return list;
        } catch (Throwable ignored) { }
        try {
            String html = httpGet("https://m.sogou.com/web/searchList.jsp?keyword=" + enc, 7000);
            // 搜狗移动版通用标题摘要抽取兜底
            List<WebItem> out = new ArrayList<WebItem>();
            Matcher m = Pattern.compile("<h4[^>]*>([\\s\\S]*?)</h4>", Pattern.CASE_INSENSITIVE).matcher(html);
            while (m.find() && out.size() < limit) {
                WebItem w = new WebItem();
                w.title = cleanText(m.group(1));
                if (w.title.length() > 2) out.add(w);
            }
            return out;
        } catch (Throwable e) { return new ArrayList<WebItem>(); }
    }

    public static List<String[]> searchGithubSync(String q, int limit) {
        try {
            String enc = URLEncoder.encode(q, "UTF-8");
            String json = httpGet("https://api.github.com/search/repositories?q=" + enc + "&per_page=" + Math.min(5, limit), 7000);
            return parseGithubReposJson(json);
        } catch (Throwable e) { return new ArrayList<String[]>(); }
    }

    private static final String[][] LOCAL_ICON_KEYS = {
        {"alarm|闹钟|铃|clock", "alarm", "alarm-clock", "schedule"},
        {"timer|计时|番茄", "timer", "timer-outline", "av-timer"},
        {"天气|weather|sun", "wb-sunny", "cloud", "partly-cloudy-day"},
        {"账|钱|money|wallet", "account-balance-wallet", "payments", "savings"},
        {"游戏|game", "sports-esports", "sports", "sports-tennis"},
        {"音乐|music|歌", "music-note", "queue-music", "album"},
        {"相机|camera|拍照", "photo-camera", "camera", "photo"},
        {"聊天|chat|消息|message", "chat", "forum", "message"},
        {"设置|settings|齿轮", "settings", "tune", "build"},
        {"主页|首页|home", "home", "cottage", "house"},
        {"用户|人|user|person", "person", "account-circle", "group"},
        {"心|喜欢|heart|love", "favorite", "favorite-border", "favorite"},
        {"星|收藏|star", "star", "bookmark", "star-half"},
        {"搜|search|放大镜", "search", "zoom-in", "travel-explore"},
        {"下载|download", "download", "file-download", "install-desktop"},
        {"文件|file|folder|文档", "folder", "description", "article"},
        {"编辑|edit|写|pen", "edit", "draw", "edit-note"},
        {"删除|delete", "delete", "delete-forever", "delete-outline"},
        {"分享|share", "share", "ios-share", "forward"},
        {"代码|code|编程", "code", "terminal", "data-object"},
        {"灯|想法|idea|创意", "lightbulb", "tips-and-updates", "auto-awesome"},
        {"火|热门|hot|fire", "local-fire-department", "whatshot", "bolt"},
        {"礼物|gift|奖励", "redeem", "card-giftcard", "celebration"},
        {"定位|位置|map|地图", "location-on", "map", "navigation"},
        {"通知|notification", "notifications", "notifications-active", "campaign"}
    };

    public static List<IconItem> searchIconsSync(String q, int maxIcons) {
        List<IconItem> out = new ArrayList<IconItem>();
        java.util.Set<String> seenIds = new java.util.HashSet<String>();
        List<String> ids = new ArrayList<String>();
        try {
            String enc = URLEncoder.encode(q, "UTF-8");
            String[] searchUrls = {"https://api.iconify.design/search?query=" + enc + "&limit=16",
                                   "https://api.simplesvg.com/search?query=" + enc + "&limit=16"};
            for (String u : searchUrls) {
                try {
                    String json = httpGet(u, 6500);
                    for (String id : parseIconSearchIds(json, 16)) if (seenIds.add(id)) ids.add(id);
                    if (!ids.isEmpty()) break;
                } catch (Throwable ignored) { }
            }
        } catch (Throwable ignored) { }
        String lower = q.toLowerCase(Locale.ROOT);
        for (String[] group : LOCAL_ICON_KEYS) {
            String[] kws = group[0].split("\\|");
            boolean hit = false;
            for (String kw : kws) if (!kw.isEmpty() && lower.contains(kw)) { hit = true; break; }
            if (hit) for (int j = 1; j < group.length; j++) {
                String cand = "material-symbols:" + group[j];
                if (seenIds.add(cand)) ids.add(cand);
            }
        }
        for (int i = 0; i < ids.size() && out.size() < maxIcons; i++) {
            String id = ids.get(i);
            try {
                String svg = httpGet("https://api.iconify.design/" + id + ".svg", 6000);
                String d = extractSvgPathData(svg);
                if (!d.isEmpty()) {
                    IconItem ic = new IconItem();
                    ic.id = id;
                    ic.shortName = id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
                    ic.pathData = d;
                    out.add(ic);
                }
            } catch (Throwable ignored) { }
        }
        if (out.isEmpty()) {
            String[][] builtin = {{"讨论", "forum"}, {"文件", "folder"}, {"设置", "tune"}, {"探索", "materials"}, {"成员", "group"}, {"庆祝", "celebrate"}, {"网页", "web"}, {"闪电", "bolt"}};
            for (String[] b : builtin) {
                IconItem ic = new IconItem();
                ic.id = "builtin:" + b[1]; ic.shortName = b[0]; ic.pathData = Icons.get(b[1]);
                out.add(ic);
            }
        }
        return out;
    }

    /** 英文图标检索词更准：中文关键词时同时附加常见中英映射。 */
    private static String iconQueryFor(String q) {
        String s = q.toLowerCase(Locale.ROOT);
        StringBuilder extra = new StringBuilder(s);
        if (s.contains("闹钟") || s.contains("时钟") || s.contains("时间")) extra.append(" alarm clock");
        else if (s.contains("天气")) extra.append(" weather sun cloud");
        else if (s.contains("账") || s.contains("钱") || s.contains("支付")) extra.append(" wallet money");
        else if (s.contains("游戏")) extra.append(" game controller");
        else if (s.contains("音乐")) extra.append(" music note");
        else if (s.contains("相机") || s.contains("拍照")) extra.append(" camera");
        else if (s.contains("聊天") || s.contains("消息")) extra.append(" chat message");
        else if (s.contains("设置") || s.contains("齿轮")) extra.append(" settings gear");
        else if (s.contains("人") || s.contains("用户")) extra.append(" user person");
        else if (s.contains("心") || s.contains("喜欢")) extra.append(" heart love");
        else if (s.contains("星") || s.contains("收藏")) extra.append(" star favorite");
        else if (s.contains("主页") || s.contains("首页")) extra.append(" home");
        else if (s.contains("搜")) extra.append(" search");
        return extra.toString().trim();
    }

    private static final Map<String, CacheEntry> CACHE = new ConcurrentHashMap<String, CacheEntry>();
    private static class CacheEntry { String digest; long ts; }

    /** 带 20 分钟缓存的同步摘要检索（在后台线程调用，用于自动注入给 AI 模型）。 */
    public static String fetchDigestCachedSync(Context ctx, String query, int maxMs) {
        String key = query.trim().toLowerCase(Locale.ROOT);
        CacheEntry ce = CACHE.get(key);
        if (ce != null && System.currentTimeMillis() - ce.ts < 20 * 60 * 1000L) return ce.digest;
        final Bundle b = new Bundle();
        b.query = query.trim();
        long start = System.currentTimeMillis();
        Thread t1 = new Thread(new Runnable() { @Override public void run() { b.webs = searchWebSync(b.query, 4); } });
        Thread t2 = new Thread(new Runnable() { @Override public void run() { b.repos = searchGithubSync(b.query, 3); } });
        t1.setDaemon(true); t2.setDaemon(true);
        t1.start(); t2.start();
        try { t1.join(maxMs); } catch (InterruptedException ignored) { }
        long remain = maxMs - (System.currentTimeMillis() - start);
        try { t2.join(Math.max(500, remain)); } catch (InterruptedException ignored) { }
        String digest = (b.webs.isEmpty() && b.repos.isEmpty()) ? "" : b.digestForPrompt();
        if (!digest.isEmpty()) { CacheEntry nc = new CacheEntry(); nc.digest = digest; nc.ts = System.currentTimeMillis(); CACHE.put(key, nc); }
        return digest;
    }

    public static String peekCachedDigest(String query) {
        if (query == null) return null;
        CacheEntry ce = CACHE.get(query.trim().toLowerCase(java.util.Locale.ROOT));
        return (ce != null && System.currentTimeMillis() - ce.ts < 20 * 60 * 1000L) ? ce.digest : null;
    }

    public static void prefetchAsync(final Context ctx, final String query) {
        if (query == null || query.trim().length() < 4) return;
        if (peekCachedDigest(query) != null) return;
        EXEC.execute(new Runnable() { @Override public void run() { fetchDigestCachedSync(ctx, query, 7000); } });
    }

    // ================= 异步完整素材包搜索 =================

    public interface Callback {
        void onDone(Bundle bundle);
        void onProgress(String stepText);
    }

    private static final ExecutorService EXEC = Executors.newCachedThreadPool();
    private static Handler sUiHandler;
    private static Handler ui() { if (sUiHandler == null) sUiHandler = new Handler(Looper.getMainLooper()); return sUiHandler; }

    public static void searchAsync(final String query, final Callback cb) {
        EXEC.execute(new Runnable() {
            @Override public void run() {
                final Bundle b = new Bundle();
                b.query = query.trim();
                postProg(cb, "正在搜索网页资料与开源项目…");
                final CountDownLatchRef latch = new CountDownLatchRef(2);
                Thread t1 = new Thread(new Runnable() { @Override public void run() { try { b.webs = searchWebSync(b.query, 5); } finally { latch.countDown(); } } });
                Thread t2 = new Thread(new Runnable() { @Override public void run() { try { b.repos = searchGithubSync(b.query, 5); } finally { latch.countDown(); } } });
                t1.start(); t2.start();
                try { latch.await(11); } catch (Exception ignored) { }

                postProg(cb, "正在拉取矢量图标素材…");
                b.icons = searchIconsSync(iconQueryFor(b.query), 8);
                ui().post(new Runnable() { @Override public void run() { cb.onDone(b); } });
            }
        });
    }

    private static void postProg(final Callback cb, final String msg) {
        if (cb != null) ui().post(new Runnable() { @Override public void run() { cb.onProgress(msg); } });
    }

    private static class CountDownLatchRef {
        private int n;
        CountDownLatchRef(int n) { this.n = n; }
        synchronized void countDown() { n--; if (n <= 0) notifyAll(); }
        synchronized void await(long sec) throws InterruptedException { long end = System.currentTimeMillis() + sec * 1000; while (n > 0) { long rem = end - System.currentTimeMillis(); if (rem <= 0) break; wait(rem); } }
    }

    /** 保存素材包到文件工坊：生成 素材资料.md 和 src/SvgIconAssets.java。 */
    public static String saveToProject(FileStore store, Bundle b) {
        String pid = store.createProject("素材包 · " + shortQ(b.query), b.query);
        try {
            store.saveFile(pid, "素材资料.md", b.toMarkdown());
            if (!b.icons.isEmpty()) store.saveFile(pid, "src/SvgIconAssets.java", buildJavaIconClass("SvgIconAssets", b.icons));
        } catch (Throwable ignored) { }
        return pid;
    }

    private static String shortQ(String q) {
        String s = q.trim().replaceAll("\\s+", " ");
        return s.length() > 12 ? s.substring(0, 12) : (s.isEmpty() ? "素材" : s);
    }
}
