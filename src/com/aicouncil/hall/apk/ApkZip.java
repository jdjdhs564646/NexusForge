package com.aicouncil.hall.apk;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.CRC32;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;

/** 极简 ZIP 写入器：支持 4 字节对齐的 STORED 条目（classes.dex 需要）。 */
public class ApkZip {

    private static class Entry {
        String name;
        byte[] data, comp;
        int method, crc;
        long offset;
    }

    private final List<Entry> entries = new ArrayList<Entry>();
    private final ByteArrayOutputStream body = new ByteArrayOutputStream();

    public void add(String name, byte[] data, boolean stored) {
        Entry e = new Entry();
        e.name = name;
        e.data = data;
        e.method = stored ? 0 : 8;
        CRC32 crc = new CRC32();
        crc.update(data);
        e.crc = (int) crc.getValue();
        if (stored) {
            e.comp = data;
        } else {
            try {
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                Deflater def = new Deflater(6, true);
                DeflaterOutputStream dos = new DeflaterOutputStream(bos, def);
                dos.write(data); dos.finish(); dos.close();
                e.comp = bos.toByteArray();
            } catch (Exception ex) {
                e.comp = data; e.method = 0;
            }
        }
        e.offset = body.size();
        writeLocalHeader(e);
        body.write(e.comp, 0, e.comp.length);
        entries.add(e);
    }

    private void writeLocalHeader(Entry e) {
        byte[] nameBytes = e.name.getBytes(StandardCharsets.UTF_8);
        byte[] extra = new byte[0];
        if (e.method == 0) {
            long base = e.offset + 30 + nameBytes.length;
            int padMod = (int) ((4 - (base % 4)) % 4);
            int extraLen = padMod == 0 ? 0 : padMod + 4;
            if (extraLen > 0) {
                extra = new byte[extraLen];
                extra[0] = 0x35; extra[1] = (byte) 0xd9;
                int payload = extraLen - 4;
                extra[2] = (byte) (payload & 0xFF); extra[3] = (byte) ((payload >>> 8) & 0xFF);
            }
        }
        writeU32(body, 0x04034b50L);
        writeU16(body, 20); writeU16(body, 0x0800);
        writeU16(body, e.method);
        writeU16(body, 0x4821); writeU16(body, 0x21); // 固定 DOS 时间，保证 zip 内容可复现
        writeU32(body, e.crc & 0xFFFFFFFFL);
        writeU32(body, e.comp.length); writeU32(body, e.data.length);
        writeU16(body, nameBytes.length); writeU16(body, extra.length);
        body.write(nameBytes, 0, nameBytes.length);
        body.write(extra, 0, extra.length);
    }

    public byte[] build() {
        ByteArrayOutputStream cd = new ByteArrayOutputStream();
        for (Entry e : entries) {
            byte[] nameBytes = e.name.getBytes(StandardCharsets.UTF_8);
            writeU32(cd, 0x02014b50L);
            writeU16(cd, 20); writeU16(cd, 20); writeU16(cd, 0x0800);
            writeU16(cd, e.method);
            writeU16(cd, 0x4821); writeU16(cd, 0x21);
            writeU32(cd, e.crc & 0xFFFFFFFFL);
            writeU32(cd, e.comp.length); writeU32(cd, e.data.length);
            writeU16(cd, nameBytes.length); writeU16(cd, 0); writeU16(cd, 0);
            writeU16(cd, 0); writeU16(cd, 0);
            writeU32(cd, 0); writeU32(cd, e.offset);
            cd.write(nameBytes, 0, nameBytes.length);
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(body.toByteArray(), 0, body.size());
        int cdOffset = out.size();
        byte[] cdBytes = cd.toByteArray();
        out.write(cdBytes, 0, cdBytes.length);
        writeU32(out, 0x06054b50L);
        writeU16(out, 0); writeU16(out, 0);
        writeU16(out, entries.size()); writeU16(out, entries.size());
        writeU32(out, cdBytes.length); writeU32(out, cdOffset);
        writeU16(out, 0);
        return out.toByteArray();
    }

    private static void writeU16(ByteArrayOutputStream out, int v) {
        out.write(v & 0xFF); out.write((v >>> 8) & 0xFF);
    }

    static void writeU32(ByteArrayOutputStream out, long v) {
        out.write((int) (v & 0xFF)); out.write((int) ((v >>> 8) & 0xFF));
        out.write((int) ((v >>> 16) & 0xFF)); out.write((int) ((v >>> 24) & 0xFF));
    }
}
