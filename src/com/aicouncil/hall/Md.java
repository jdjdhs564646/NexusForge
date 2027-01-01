package com.aicouncil.hall;

import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;

/** 轻量 Markdown → Spannable，用于聊天式发言的原生富文本渲染（不依赖 WebView）。 */
public class Md {

    private static int C_TEXT() { return Ui.TEXT; }
    private static int C_HEAD() { return Ui.TEXT; }
    private static int C_SUB() { return Ui.SUB; }
    private static int C_CODE_BG() { return Ui.CARD2; }
    private static int C_CODE_FG() { return Ui.ACCENT; }

    public static CharSequence render(String md) {
        if (md == null || md.isEmpty()) return "";
        SpannableStringBuilder out = new SpannableStringBuilder();
        String[] lines = md.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
        boolean inCode = false;
        StringBuilder code = new StringBuilder();
        for (String raw : lines) {
            String trimmed = raw.trim();
            if (trimmed.startsWith("```")) {
                if (inCode) {
                    flushCode(out, code);
                    code.setLength(0);
                    inCode = false;
                } else {
                    inCode = true;
                }
                continue;
            }
            if (inCode) {
                code.append(raw).append('\n');
                continue;
            }
            if (trimmed.isEmpty()) {
                out.append('\n');
                continue;
            }
            // 标题
            int h = 0;
            while (h < trimmed.length() && h < 4 && trimmed.charAt(h) == '#') h++;
            if (h > 0 && h < trimmed.length() && (trimmed.charAt(h) == ' ' || trimmed.charAt(h) == '\u3000' || trimmed.charAt(h) == '#')) {
                String content = trimmed.substring(h).trim();
                int start = out.length();
                appendInline(out, content);
                out.setSpan(new StyleSpan(Typeface.BOLD), start, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                out.setSpan(new RelativeSizeSpan(h == 1 ? 1.14f : h == 2 ? 1.07f : 1.02f), start, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                out.setSpan(new ForegroundColorSpan(C_HEAD()), start, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                out.append('\n');
                continue;
            }
            // 分割线
            if (trimmed.equals("---") || trimmed.equals("***") || trimmed.equals("___")) {
                out.append("──────────────\n");
                continue;
            }
            // 引用
            if (trimmed.startsWith(">")) {
                int start = out.length();
                out.append("▍");
                appendInline(out, trimmed.substring(1).trim());
                out.setSpan(new ForegroundColorSpan(C_SUB()), start, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                out.append('\n');
                continue;
            }
            // 无序列表
            if (trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("• ") || trimmed.startsWith("· ")) {
                out.append("  • ");
                appendInline(out, trimmed.substring(2).trim());
                out.append('\n');
                continue;
            }
            // 有序列表
            if (trimmed.matches("^\\d{1,2}[.、)）]\\s*.*")) {
                appendInline(out, "  " + trimmed);
                out.append('\n');
                continue;
            }
            appendInline(out, trimmed);
            out.append('\n');
        }
        if (inCode) flushCode(out, code);
        int end = out.length();
        while (end > 0 && out.charAt(end - 1) == '\n') end--;
        return out.subSequence(0, end);
    }

    private static void flushCode(SpannableStringBuilder out, StringBuilder code) {
        if (code.length() == 0) return;
        int start = out.length();
        out.append(code);
        int e = out.length();
        out.setSpan(new TypefaceSpan("monospace"), start, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        out.setSpan(new BackgroundColorSpan(C_CODE_BG()), start, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        out.setSpan(new ForegroundColorSpan(C_CODE_FG()), start, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        out.setSpan(new RelativeSizeSpan(0.9f), start, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        out.append('\n');
    }

    private static void appendInline(SpannableStringBuilder out, String s) {
        int i = 0;
        int n = s.length();
        while (i < n) {
            char c = s.charAt(i);
            if (c == '*' && i + 1 < n && s.charAt(i + 1) == '*') {
                int end = s.indexOf("**", i + 2);
                if (end > i + 2) {
                    int start = out.length();
                    out.append(s, i + 2, end);
                    out.setSpan(new StyleSpan(Typeface.BOLD), start, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    out.setSpan(new ForegroundColorSpan(C_TEXT()), start, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    i = end + 2;
                    continue;
                }
            }
            if (c == '`') {
                int end = s.indexOf('`', i + 1);
                if (end > i + 1) {
                    int start = out.length();
                    out.append(s, i + 1, end);
                    out.setSpan(new TypefaceSpan("monospace"), start, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    out.setSpan(new BackgroundColorSpan(C_CODE_BG()), start, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    out.setSpan(new ForegroundColorSpan(C_CODE_FG()), start, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    i = end + 1;
                    continue;
                }
            }
            out.append(c);
            i++;
        }
    }
}
