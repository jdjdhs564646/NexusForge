package com.aicouncil.hall.plugin;

/** 一页纸网页汇报卡片：把主持人总结渲染成自包含的深色仪表风 HTML（可直接用浏览器打开/分享）。 */
public class HtmlCard {

    private static String esc(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    private static String inline(String s) {
        String e = esc(s);
        e = e.replaceAll("\\*\\*([^*]+)\\*\\*", "<strong>$1</strong>");
        e = e.replaceAll("`([^`]+)`", "<code>$1</code>");
        return e;
    }

    private static String body(String md) {
        StringBuilder out = new StringBuilder();
        boolean inList = false, inCode = false;
        String[] lines = md == null ? new String[0] : md.replace("\r", "").split("\n", -1);
        for (String raw : lines) {
            String l = raw.trim();
            if (l.startsWith("```")) {
                if (inList) { out.append("</ul>\n"); inList = false; }
                out.append(inCode ? "</code></pre>\n" : "<pre><code>");
                inCode = !inCode;
                continue;
            }
            if (inCode) { out.append(esc(raw)).append("\n"); continue; }
            if (l.startsWith("@@@") || l.startsWith("@@image") || l.startsWith("@@speech")) continue;
            if (l.isEmpty()) { if (inList) { out.append("</ul>\n"); inList = false; } continue; }
            if (l.startsWith("### ")) { if (inList) { out.append("</ul>\n"); inList = false; } out.append("<h3>").append(inline(l.substring(4))).append("</h3>\n"); }
            else if (l.startsWith("## ")) { if (inList) { out.append("</ul>\n"); inList = false; } out.append("<h2>").append(inline(l.substring(3))).append("</h2>\n"); }
            else if (l.startsWith("# ")) { if (inList) { out.append("</ul>\n"); inList = false; } out.append("<h2 class=\"h1\">").append(inline(l.substring(2))).append("</h2>\n"); }
            else if (l.startsWith("- ") || l.startsWith("* ") || l.startsWith("· ")) {
                if (!inList) { out.append("<ul>\n"); inList = true; }
                out.append("<li>").append(inline(l.substring(2))).append("</li>\n");
            } else {
                if (inList) { out.append("</ul>\n"); inList = false; }
                out.append("<p>").append(inline(l)).append("</p>\n");
            }
        }
        if (inList) out.append("</ul>\n");
        if (inCode) out.append("</code></pre>\n");
        return out.toString();
    }

    public static String build(String title, String meta, String digest, String footer) {
        return "<!DOCTYPE html>\n<html lang=\"zh-CN\"><head><meta charset=\"UTF-8\">\n"
                + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">\n"
                + "<title>" + esc(title) + "</title>\n<style>\n"
                + ":root{--bg:#141815;--card:#1E2520;--line:#323C35;--ink:#F2F5F2;--dim:#BCC8BC;--muted:#8FA192;--lime:#B6E018}\n"
                + "*{box-sizing:border-box;margin:0;padding:0}\n"
                + "body{background:var(--bg);color:var(--ink);font-family:-apple-system,'PingFang SC','Microsoft YaHei',system-ui,sans-serif;line-height:1.75;padding:28px 18px 60px}\n"
                + "main{max-width:760px;margin:0 auto}\n"
                + ".tag{display:inline-block;font-family:ui-monospace,Menlo,Consolas,monospace;font-size:11px;letter-spacing:.12em;color:var(--lime);border:1px solid rgba(182,224,24,.4);border-radius:6px;padding:4px 9px}\n"
                + "h1{font-size:26px;font-weight:900;line-height:1.3;margin:14px 0 6px}\n"
                + ".meta{color:var(--muted);font-size:12px;font-family:ui-monospace,Menlo,Consolas,monospace;margin-bottom:22px}\n"
                + "article{background:var(--card);border:1px solid var(--line);border-radius:12px;padding:20px 18px}\n"
                + "h2{font-size:18px;font-weight:800;margin:22px 0 8px;padding-left:10px;border-left:3px solid var(--lime)}\n"
                + "h2:first-child{margin-top:0}\n"
                + "h3{font-size:15.5px;font-weight:700;margin:16px 0 6px;color:var(--dim)}\n"
                + "p{margin:8px 0;font-size:14.5px}\n"
                + "ul{margin:8px 0 8px 20px;font-size:14.5px}\nli{margin:4px 0}\n"
                + "strong{color:#fff}\ncode{font-family:ui-monospace,Menlo,Consolas,monospace;background:#141815;padding:1px 5px;border-radius:4px;font-size:13px}\n"
                + "pre{background:#0F1310;border:1px solid var(--line);border-radius:8px;padding:12px;overflow:auto;margin:10px 0}\npre code{background:none;padding:0}\n"
                + "footer{margin-top:22px;color:var(--muted);font-size:12px;text-align:center}\n"
                + "</style></head><body><main>\n"
                + "<span class=\"tag\">NEXUSFORGE · REPORT CARD</span>\n"
                + "<h1>" + esc(title) + "</h1>\n<div class=\"meta\">" + esc(meta) + "</div>\n"
                + "<article>\n" + body(digest) + "</article>\n"
                + "<footer>" + esc(footer) + "</footer>\n</main></body></html>";
    }
}
