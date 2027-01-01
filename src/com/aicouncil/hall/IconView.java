package com.aicouncil.hall;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/** 纯代码原生矢量图标控件（无需 res 资源，Google Material Symbols 官方路径内嵌）。 */
public class IconView extends View {

    private String pathData = "";
    private float vbW = 24f, vbH = 24f;
    private int color = 0xFF6C8CFF;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Path cachedPath;

    public IconView(Context context) {
        super(context);
        paint.setStyle(Paint.Style.FILL);
    }

    public IconView setIconPath(String d) {
        this.pathData = d == null ? "" : d;
        this.cachedPath = null;
        invalidate();
        return this;
    }

    public IconView setColor(int c) {
        this.color = c;
        paint.setColor(c);
        invalidate();
        return this;
    }

    public int getIconColor() { return color; }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0 || pathData.isEmpty()) return;
        if (cachedPath == null) {
            final Path p = new Path();
            SvgPathParser.parseScaled(pathData, 1f, 1f, new SvgPathParser.Sink() {
                @Override public void moveTo(float x, float y) { p.moveTo(x, y); }
                @Override public void lineTo(float x, float y) { p.lineTo(x, y); }
                @Override public void cubicTo(float x1, float y1, float x2, float y2, float x, float y) { p.cubicTo(x1, y1, x2, y2, x, y); }
                @Override public void quadTo(float qx, float qy, float x, float y) { p.quadTo(qx, qy, x, y); }
                @Override public void close() { p.close(); }
            });
            cachedPath = p;
        }
        canvas.save();
        float pad = Math.min(w, h) * 0.08f;
        float availW = w - pad * 2, availH = h - pad * 2;
        float sc = Math.min(availW / vbW, availH / vbH);
        canvas.translate((w - vbW * sc) / 2f, (h - vbH * sc) / 2f);
        canvas.scale(sc, sc);
        paint.setColor(color);
        canvas.drawPath(cachedPath, paint);
        canvas.restore();
    }
}
