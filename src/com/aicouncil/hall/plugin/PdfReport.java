package com.aicouncil.hall.plugin;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;

/** 原生 PDF 生成：使用系统 PdfDocument 分页绘制中文报告（无第三方库）。 */
public class PdfReport {

    public static void write(File out, String title, List<String> sections) throws Exception {
        PdfDocument doc = new PdfDocument();
        final int PW = 595, PH = 842; // A4 点
        Paint bg = new Paint(); bg.setColor(Color.WHITE);
        Paint titleP = new Paint(Paint.ANTI_ALIAS_FLAG); titleP.setColor(0xFF111827); titleP.setTextSize(20); titleP.setTypeface(Typeface.DEFAULT_BOLD);
        Paint headP = new Paint(Paint.ANTI_ALIAS_FLAG); headP.setColor(0xFF1D4ED8); headP.setTextSize(13); headP.setTypeface(Typeface.DEFAULT_BOLD);
        Paint bodyP = new Paint(Paint.ANTI_ALIAS_FLAG); bodyP.setColor(0xFF1F2937); bodyP.setTextSize(10.5f); bodyP.setTypeface(Typeface.DEFAULT);
        Paint metaP = new Paint(Paint.ANTI_ALIAS_FLAG); metaP.setColor(0xFF6B7280); metaP.setTextSize(9); metaP.setTypeface(Typeface.DEFAULT);

        int pageNum = 0;
        PdfDocument.Page page = null;
        Canvas canvas = null;
        float y = 0;
        final float M = 48f, CW = PW - 2 * M;

        // 每页回调：begin/end 成对
        List<String> flat = new ArrayList<String>();
        flat.add("H0|" + title);
        flat.add("M|AI 议事厅 · 多模型圆桌协作产出");
        flat.add("M|生成时间：" + new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.CHINA).format(new java.util.Date()));
        for (String sec : sections) {
            if (sec == null) continue;
            for (String raw : sec.replace("\r", "").split("\n", -1)) {
                String line = raw.trim();
                if (line.isEmpty()) { flat.add("B|"); continue; }
                if (line.startsWith("#### ")) flat.add("S|" + line.substring(5));
                else if (line.startsWith("### ")) flat.add("S|" + line.substring(4));
                else if (line.startsWith("## ")) flat.add("H|" + line.substring(3));
                else if (line.startsWith("# ")) flat.add("H|" + line.substring(2));
                else flat.add("T|" + line.replaceAll("\\*\\*", ""));
            }
        }

        pageNum = 1;
        page = doc.startPage(new PdfDocument.PageInfo.Builder(PW, PH, pageNum).create());
        canvas = page.getCanvas();
        canvas.drawColor(Color.WHITE);
        y = M;
        for (String item : flat) {
            String kind = item.substring(0, item.indexOf('|'));
            String text = item.substring(item.indexOf('|') + 1);
            if ("B".equals(kind)) { y += 6; if (y > PH - M - 30) { drawFooter(canvas, metaP, pageNum, PW, PH); doc.finishPage(page); pageNum++; page = doc.startPage(new PdfDocument.PageInfo.Builder(PW, PH, pageNum).create()); canvas = page.getCanvas(); canvas.drawColor(Color.WHITE); y = M; } continue; }
            Paint p = "H0".equals(kind) ? titleP : ("H".equals(kind) ? headP : ("S".equals(kind) ? headP : ("M".equals(kind) ? metaP : bodyP)));
            float size = p.getTextSize();
            if ("H".equals(kind)) y += 8;
            List<String> wrapped = wrap(text, p, CW);
            for (String w : wrapped) {
                if (y > PH - M - 24) {
                    drawFooter(canvas, metaP, pageNum, PW, PH);
                    doc.finishPage(page);
                    pageNum++;
                    page = doc.startPage(new PdfDocument.PageInfo.Builder(PW, PH, pageNum).create());
                    canvas = page.getCanvas(); canvas.drawColor(Color.WHITE); y = M;
                }
                canvas.drawText(w, M, y + size, p);
                y += size * 1.48f;
            }
        }
        drawFooter(canvas, metaP, pageNum, PW, PH);
        doc.finishPage(page);
        FileOutputStream fos = new FileOutputStream(out);
        doc.writeTo(fos);
        fos.close();
        doc.close();
    }

    private static void drawFooter(Canvas c, Paint p, int pageNum, int w, int h) {
        c.drawText("第 " + pageNum + " 页 · AI 议事厅", w / 2f - 32, h - 24, p);
    }

    private static List<String> wrap(String s, Paint p, float maxW) {
        List<String> out = new ArrayList<String>();
        if (s.isEmpty()) { out.add(""); return out; }
        StringBuilder cur = new StringBuilder();
        float w = 0;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            float cw = p.measureText(String.valueOf(ch));
            if (w + cw > maxW && cur.length() > 0) { out.add(cur.toString()); cur.setLength(0); w = 0; }
            cur.append(ch); w += cw;
        }
        if (cur.length() > 0) out.add(cur.toString());
        return out;
    }
}
