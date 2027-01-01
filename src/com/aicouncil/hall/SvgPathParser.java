package com.aicouncil.hall;

/**
 * 纯 Java SVG 路径解析器（不依赖 android.graphics，可在 JVM 直接测试）。
 * 支持 M/m L/l H/h V/v C/c S/s Q/q T/t A/a Z/z 及省略重复命令、紧贴小数点（如 .713-3.512）。
 */
public class SvgPathParser {

    public interface Sink {
        void moveTo(float x, float y);
        void lineTo(float x, float y);
        void cubicTo(float x1, float y1, float x2, float y2, float x, float y);
        void quadTo(float cx, float cy, float x, float y);
        void close();
    }

    public static void parse(String d, float scale, Sink out) {
        if (d == null) return;
        parseScaled(d, scale, scale, out);
    }

    public static void parseScaled(String d, float sx, float sy, Sink out) {
        if (d == null) return;
        int[] pos = {0};
        char cmd = 'M';
        float cx = 0, cy = 0, sx0 = 0, sy0 = 0;
        float lastCx1 = 0, lastCy1 = 0, lastQx = 0, lastQy = 0;
        char lastCmd = 0;
        int guard = 0;
        while (true) {
            skipSep(d, pos);
            if (pos[0] >= d.length()) break;
            if (++guard > 200000) break;
            char ch = d.charAt(pos[0]);
            if (isCmd(ch)) {
                cmd = ch;
                pos[0]++;
            } else if (!isNumStart(ch)) {
                pos[0]++;
                continue;
            }
            boolean rel = Character.isLowerCase(cmd);
            char uc = Character.toUpperCase(cmd);
            switch (uc) {
                case 'M': {
                    if (pos[0] < d.length() && hasNum(d, pos[0])) {
                        float x = num(d, pos), y = num(d, pos);
                        if (rel) { x += cx; y += cy; }
                        cx = x; cy = y; sx0 = x; sy0 = y;
                        out.moveTo(x * sx, y * sy);
                        lastCmd = 'M';
                        // 后续隐式坐标按 L 处理
                        while (pos[0] < d.length() && hasNum(d, pos[0])) {
                            x = num(d, pos); y = num(d, pos);
                            if (rel) { x += cx; y += cy; }
                            cx = x; cy = y;
                            out.lineTo(x * sx, y * sy);
                            lastCmd = 'L';
                        }
                    }
                    break;
                }
                case 'L': {
                    while (pos[0] < d.length() && hasNum(d, pos[0])) {
                        float x = num(d, pos), y = num(d, pos);
                        if (rel) { x += cx; y += cy; }
                        cx = x; cy = y;
                        out.lineTo(x * sx, y * sy);
                        lastCmd = 'L';
                    }
                    break;
                }
                case 'H': {
                    while (pos[0] < d.length() && hasNum(d, pos[0])) {
                        float x = num(d, pos);
                        if (rel) x += cx;
                        cx = x;
                        out.lineTo(x * sx, cy * sy);
                        lastCmd = 'H';
                    }
                    break;
                }
                case 'V': {
                    while (pos[0] < d.length() && hasNum(d, pos[0])) {
                        float y = num(d, pos);
                        if (rel) y += cy;
                        cy = y;
                        out.lineTo(cx * sx, y * sy);
                        lastCmd = 'V';
                    }
                    break;
                }
                case 'C': {
                    while (pos[0] < d.length() && hasNum(d, pos[0])) {
                        float x1 = num(d, pos), y1 = num(d, pos), x2 = num(d, pos), y2 = num(d, pos), x = num(d, pos), y = num(d, pos);
                        if (rel) { x1 += cx; y1 += cy; x2 += cx; y2 += cy; x += cx; y += cy; }
                        out.cubicTo(x1 * sx, y1 * sy, x2 * sx, y2 * sy, x * sx, y * sy);
                        lastCx1 = x2; lastCy1 = y2; cx = x; cy = y;
                        lastCmd = 'C';
                    }
                    break;
                }
                case 'S': {
                    while (pos[0] < d.length() && hasNum(d, pos[0])) {
                        float x1 = cx, y1 = cy;
                        if (lastCmd == 'C' || lastCmd == 'S') { x1 = 2 * cx - lastCx1; y1 = 2 * cy - lastCy1; }
                        float x2 = num(d, pos), y2 = num(d, pos), x = num(d, pos), y = num(d, pos);
                        if (rel) { x2 += cx; y2 += cy; x += cx; y += cy; }
                        out.cubicTo(x1 * sx, y1 * sy, x2 * sx, y2 * sy, x * sx, y * sy);
                        lastCx1 = x2; lastCy1 = y2; cx = x; cy = y;
                        lastCmd = 'S';
                    }
                    break;
                }
                case 'Q': {
                    while (pos[0] < d.length() && hasNum(d, pos[0])) {
                        float qx = num(d, pos), qy = num(d, pos), x = num(d, pos), y = num(d, pos);
                        if (rel) { qx += cx; qy += cy; x += cx; y += cy; }
                        out.quadTo(qx * sx, qy * sy, x * sx, y * sy);
                        lastQx = qx; lastQy = qy; cx = x; cy = y;
                        lastCmd = 'Q';
                    }
                    break;
                }
                case 'T': {
                    while (pos[0] < d.length() && hasNum(d, pos[0])) {
                        float qx = cx, qy = cy;
                        if (lastCmd == 'Q' || lastCmd == 'T') { qx = 2 * cx - lastQx; qy = 2 * cy - lastQy; }
                        float x = num(d, pos), y = num(d, pos);
                        if (rel) { x += cx; y += cy; }
                        out.quadTo(qx * sx, qy * sy, x * sx, y * sy);
                        lastQx = qx; lastQy = qy; cx = x; cy = y;
                        lastCmd = 'T';
                    }
                    break;
                }
                case 'A': {
                    while (pos[0] < d.length() && hasNum(d, pos[0])) {
                        float rx = num(d, pos), ry = num(d, pos), rot = num(d, pos);
                        skipSep(d, pos);
                        int large = num(d, pos) != 0 ? 1 : 0;
                        skipSep(d, pos);
                        int sweep = num(d, pos) != 0 ? 1 : 0;
                        float x = num(d, pos), y = num(d, pos);
                        if (rel) { x += cx; y += cy; }
                        arcToCubics(cx, cy, rx, ry, rot, large, sweep, x, y, sx, sy, out);
                        cx = x; cy = y;
                        lastCmd = 'A';
                    }
                    break;
                }
                case 'Z': {
                    out.close();
                    cx = sx0; cy = sy0;
                    lastCmd = 'Z';
                    break;
                }
                default:
                    lastCmd = 0;
                    break;
            }
        }
    }

    private static void arcToCubics(float x1, float y1, float rx, float ry, float phiDeg, int large, int sweep,
                                    float x2, float y2, float sx, float sy, Sink out) {
        if (rx == 0 || ry == 0) { out.lineTo(x2 * sx, y2 * sy); return; }
        rx = Math.abs(rx); ry = Math.abs(ry);
        double phi = Math.toRadians(phiDeg);
        double cosP = Math.cos(phi), sinP = Math.sin(phi);
        double dx2 = (x1 - x2) / 2.0, dy2 = (y1 - y2) / 2.0;
        double x1p = cosP * dx2 + sinP * dy2;
        double y1p = -sinP * dx2 + cosP * dy2;
        double lam = (x1p * x1p) / (rx * rx) + (y1p * y1p) / (ry * ry);
        if (lam > 1) { double s = Math.sqrt(lam); rx *= s; ry *= s; }
        double num = rx * rx * ry * ry - rx * rx * y1p * y1p - ry * ry * x1p * x1p;
        double den = rx * rx * y1p * y1p + ry * ry * x1p * x1p;
        double co = Math.sqrt(Math.max(0, num / (den == 0 ? 1e-12 : den)));
        if (large == sweep) co = -co;
        double cxp = co * (rx * y1p) / ry;
        double cyp = -co * (ry * x1p) / rx;
        double cx0 = cosP * cxp - sinP * cyp + (x1 + x2) / 2.0;
        double cy0 = sinP * cxp + cosP * cyp + (y1 + y2) / 2.0;
        double a1 = angleOf(1, 0, (x1p - cxp) / rx, (y1p - cyp) / ry);
        double da = angleOf((x1p - cxp) / rx, (y1p - cyp) / ry, (-x1p - cxp) / rx, (-y1p - cyp) / ry);
        if (sweep == 0 && da > 0) da -= 2 * Math.PI;
        else if (sweep == 1 && da < 0) da += 2 * Math.PI;
        int segs = (int) Math.ceil(Math.abs(da) / (Math.PI / 2));
        if (segs == 0) return;
        double step = da / segs;
        double t = 4.0 / 3.0 * Math.tan(step / 4.0);
        for (int i = 0; i < segs; i++) {
            double a = a1 + i * step;
            double b = a + step;
            double p0x = cx0 + rx * (Math.cos(a) * cosP - Math.sin(a) * sinP) - rx * 0;
            double p0y = cy0 + rx * 0 + ry * Math.sin(a) * cosP;
            // 直接用精确单位圆参数公式，避免上面混项：
            p0x = cx0 + (rx * Math.cos(a) * cosP - ry * Math.sin(a) * sinP);
            p0y = cy0 + (rx * Math.cos(a) * sinP + ry * Math.sin(a) * cosP);
            double ux = -rx * Math.sin(a) * cosP - ry * Math.cos(a) * sinP;
            double uy = -rx * Math.sin(a) * sinP + ry * Math.cos(a) * cosP;
            double p3x = cx0 + (rx * Math.cos(b) * cosP - ry * Math.sin(b) * sinP);
            double p3y = cy0 + (rx * Math.cos(b) * sinP + ry * Math.sin(b) * cosP);
            double vx = -rx * Math.sin(b) * cosP - ry * Math.cos(b) * sinP;
            double vy = -rx * Math.sin(b) * sinP + ry * Math.cos(b) * cosP;
            float c1x = (float) (p0x + t * ux), c1y = (float) (p0y + t * uy);
            float c2x = (float) (p3x - t * vx), c2y = (float) (p3y - t * vy);
            out.cubicTo(c1x * sx, c1y * sy, c2x * sx, c2y * sy, (float) p3x * sx, (float) p3y * sy);
        }
    }

    private static double angleOf(double ux, double uy, double vx, double vy) {
        double dot = ux * vx + uy * vy;
        double len = Math.sqrt((ux * ux + uy * uy) * (vx * vx + vy * vy));
        double a = Math.acos(Math.max(-1, Math.min(1, dot / (len == 0 ? 1e-12 : len))));
        return (ux * vy - uy * vx < 0) ? -a : a;
    }

    private static boolean isCmd(char c) {
        return "MmLlHhVvCcSsQqTtAaZz".indexOf(c) >= 0;
    }

    private static boolean isNumStart(char c) {
        return (c >= '0' && c <= '9') || c == '-' || c == '+' || c == '.';
    }

    private static void skipSep(String s, int[] p) {
        while (p[0] < s.length()) {
            char c = s.charAt(p[0]);
            if (c == ' ' || c == ',' || c == '\n' || c == '\r' || c == '\t' || c == '\f') p[0]++;
            else break;
        }
    }

    private static boolean hasNum(String s, int start) {
        for (int i = start; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == ' ' || c == ',' || c == '\n' || c == '\t' || c == '\r') continue;
            return isNumStart(c);
        }
        return false;
    }

    private static float num(String s, int[] p) {
        skipSep(s, p);
        int st = p[0];
        if (p[0] < s.length() && (s.charAt(p[0]) == '-' || s.charAt(p[0]) == '+')) p[0]++;
        boolean dot = false;
        while (p[0] < s.length()) {
            char c = s.charAt(p[0]);
            if (c >= '0' && c <= '9') { p[0]++; continue; }
            if (c == '.' && !dot) { dot = true; p[0]++; continue; }
            if (c == 'e' || c == 'E') {
                p[0]++;
                if (p[0] < s.length() && (s.charAt(p[0]) == '-' || s.charAt(p[0]) == '+')) p[0]++;
                while (p[0] < s.length() && s.charAt(p[0]) >= '0' && s.charAt(p[0]) <= '9') p[0]++;
            }
            break;
        }
        String t = s.substring(st, p[0]);
        try { return Float.parseFloat(t); } catch (Exception e) { return 0f; }
    }
}
