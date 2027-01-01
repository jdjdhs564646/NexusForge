package com.aicouncil.hall.apk;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 纯 Java 二进制 AndroidManifest.xml（AXML）生成器，无需 aapt。 */
public class AxlWriter {

    private static final String NS_URI = "http://schemas.android.com/apk/res/android";

    private static class Attr {
        final String name, sVal;
        final int type, data;
        final boolean androidNs;
        Attr(String n, int t, int d, String sv, boolean ns) { name = n; type = t; data = d; sVal = sv; androidNs = ns; }
    }

    public static class Elem {
        final String name;
        final List<Attr> attrs = new ArrayList<Attr>();
        final List<Elem> children = new ArrayList<Elem>();

        public Elem(String name) { this.name = name; }
        public Elem str(String n, String v) { if (v != null) attrs.add(new Attr(n, 0x03, 0, v, true)); return this; }
        public Elem plain(String n, String v) { if (v != null) attrs.add(new Attr(n, 0x03, 0, v, false)); return this; }
        public Elem integer(String n, int v) { attrs.add(new Attr(n, 0x10, v, String.valueOf(v), true)); return this; }
        public Elem bool(String n, boolean v) { attrs.add(new Attr(n, 0x12, v ? -1 : 0, null, true)); return this; }
        public Elem ref(String n, int resId) { attrs.add(new Attr(n, 0x01, resId, null, true)); return this; }
        public Elem add(Elem c) { children.add(c); return this; }
    }

    private static final Map<String, Integer> ATTR_RES = new LinkedHashMap<String, Integer>();
    static {
        ATTR_RES.put("theme", 0x01010000);
        ATTR_RES.put("label", 0x01010001);
        ATTR_RES.put("icon", 0x01010002);
        ATTR_RES.put("name", 0x01010003);
        ATTR_RES.put("permission", 0x01010006);
        ATTR_RES.put("enabled", 0x0101000e);
        ATTR_RES.put("debuggable", 0x0101000f);
        ATTR_RES.put("exported", 0x01010010);
        ATTR_RES.put("taskAffinity", 0x01010012);
        ATTR_RES.put("authorities", 0x01010018);
        ATTR_RES.put("grantUriPermissions", 0x0101001b);
        ATTR_RES.put("launchMode", 0x0101001d);
        ATTR_RES.put("screenOrientation", 0x0101001e);
        ATTR_RES.put("configChanges", 0x0101001f);
        ATTR_RES.put("value", 0x01010024);
        ATTR_RES.put("resource", 0x01010025);
        ATTR_RES.put("minSdkVersion", 0x0101020c);
        ATTR_RES.put("versionCode", 0x0101021b);
        ATTR_RES.put("versionName", 0x0101021c);
        ATTR_RES.put("windowSoftInputMode", 0x0101022b);
        ATTR_RES.put("targetSdkVersion", 0x01010270);
        ATTR_RES.put("allowBackup", 0x01010280);
        ATTR_RES.put("hardwareAccelerated", 0x010102d3);
        ATTR_RES.put("usesCleartextTraffic", 0x010104ec);
    }

    private final List<String> strings = new ArrayList<String>();
    private final Map<String, Integer> strIdx = new LinkedHashMap<String, Integer>();

    private int idx(String s) {
        Integer i = strIdx.get(s);
        if (i != null) return i;
        int v = strings.size();
        strings.add(s);
        strIdx.put(s, v);
        return v;
    }

    private void collectAttrs(Elem e, List<String> list) {
        for (Attr a : e.attrs) if (ATTR_RES.containsKey(a.name) && !list.contains(a.name)) list.add(a.name);
        for (Elem c : e.children) collectAttrs(c, list);
    }

    private byte[] elemChunk(Elem e) {
        int nameIdx = idx(e.name);
        ByteArrayOutputStream ev = new ByteArrayOutputStream();
        ev.write(0x02); ev.write(0x01); ev.write(0x10); ev.write(0x00);
        writeU32(ev, 36 + 20 * e.attrs.size());
        writeU32(ev, 1); writeU32(ev, -1);
        writeU32(ev, -1); writeU32(ev, nameIdx);
        writeU16(ev, 20); writeU16(ev, 20); writeU16(ev, e.attrs.size());
        writeU16(ev, 0); writeU16(ev, 0); writeU16(ev, 0);
        for (Attr a : e.attrs) {
            writeU32(ev, a.androidNs ? idx(NS_URI) : -1);
            writeU32(ev, idx(a.name));
            writeU32(ev, a.type == 0x03 ? idx(a.sVal) : 0xFFFFFFFF);
            writeU16(ev, 8); ev.write(0); ev.write(a.type);
            writeU32(ev, a.type == 0x03 ? idx(a.sVal) : a.data);
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(ev.toByteArray(), 0, ev.size());
        for (Elem c : e.children) {
            byte[] b = elemChunk(c);
            out.write(b, 0, b.length);
        }
        ByteArrayOutputStream end = new ByteArrayOutputStream();
        end.write(0x03); end.write(0x01); end.write(0x10); end.write(0x00);
        writeU32(end, 24); writeU32(end, 1); writeU32(end, -1);
        writeU32(end, -1); writeU32(end, nameIdx);
        out.write(end.toByteArray(), 0, end.size());
        return out.toByteArray();
    }

    public byte[] buildManifest(Elem root) {
        strings.clear(); strIdx.clear();
        List<String> attrNames = new ArrayList<String>();
        collectAttrs(root, attrNames);
        Collections.sort(attrNames, new Comparator<String>() {
            @Override public int compare(String a, String b) {
                return Integer.compare(ATTR_RES.get(a), ATTR_RES.get(b));
            }
        });
        for (String a : attrNames) idx(a);
        final int resMapCount = strings.size();
        final int[] resIds = new int[resMapCount];
        for (int i = 0; i < resMapCount; i++) resIds[i] = ATTR_RES.get(strings.get(i));
        final int prefixIdx = idx("android");
        final int uriIdx = idx(NS_URI);

        elemChunk(root); // 预热注册所有字符串索引
        byte[] elems = elemChunk(root);

        ByteArrayOutputStream nsStart = new ByteArrayOutputStream();
        nsStart.write(0x00); nsStart.write(0x01); nsStart.write(0x10); nsStart.write(0x00);
        writeU32(nsStart, 24); writeU32(nsStart, 1); writeU32(nsStart, -1);
        writeU32(nsStart, prefixIdx); writeU32(nsStart, uriIdx);

        ByteArrayOutputStream nsEnd = new ByteArrayOutputStream();
        nsEnd.write(0x01); nsEnd.write(0x01); nsEnd.write(0x10); nsEnd.write(0x00);
        writeU32(nsEnd, 24); writeU32(nsEnd, 1); writeU32(nsEnd, -1);
        writeU32(nsEnd, prefixIdx); writeU32(nsEnd, uriIdx);

        byte[] sp = buildStringPool();
        ByteArrayOutputStream rmap = new ByteArrayOutputStream();
        rmap.write(0x80); rmap.write(0x01); rmap.write(0x08); rmap.write(0x00);
        writeU32(rmap, 8 + resMapCount * 4);
        for (int i = 0; i < resMapCount; i++) writeU32(rmap, resIds[i]);

        int total = 8 + sp.length + rmap.size() + nsStart.size() + elems.length + nsEnd.size();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(0x03); out.write(0x00); out.write(0x08); out.write(0x00);
        writeU32(out, total);
        out.write(sp, 0, sp.length);
        out.write(rmap.toByteArray(), 0, rmap.size());
        out.write(nsStart.toByteArray(), 0, nsStart.size());
        out.write(elems, 0, elems.length);
        out.write(nsEnd.toByteArray(), 0, nsEnd.size());
        return out.toByteArray();
    }

    private byte[] buildStringPool() {
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        List<Integer> offsets = new ArrayList<Integer>();
        for (String s : strings) {
            offsets.add(data.size());
            byte[] utf = s.getBytes(StandardCharsets.UTF_8);
            writeLen8(data, s.length());
            writeLen8(data, utf.length);
            data.write(utf, 0, utf.length);
            data.write(0);
        }
        while (data.size() % 4 != 0) data.write(0);
        int n = strings.size();
        int stringsStart = 28 + 4 * n;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(0x01); out.write(0x00); out.write(0x1C); out.write(0x00);
        writeU32(out, stringsStart + data.size());
        writeU32(out, n); writeU32(out, 0);
        writeU32(out, 0x100);
        writeU32(out, stringsStart); writeU32(out, 0);
        for (Integer o : offsets) writeU32(out, o);
        out.write(data.toByteArray(), 0, data.size());
        return out.toByteArray();
    }

    private static void writeLen8(ByteArrayOutputStream out, int len) {
        if (len < 0x80) out.write(len);
        else { out.write(0x80 | ((len >> 8) & 0x7F)); out.write(len & 0xFF); }
    }

    static void writeU16(ByteArrayOutputStream out, int v) {
        out.write(v & 0xFF); out.write((v >>> 8) & 0xFF);
    }

    static void writeU32(ByteArrayOutputStream out, long v) {
        out.write((int) (v & 0xFF)); out.write((int) ((v >>> 8) & 0xFF));
        out.write((int) ((v >>> 16) & 0xFF)); out.write((int) ((v >>> 24) & 0xFF));
    }
}
