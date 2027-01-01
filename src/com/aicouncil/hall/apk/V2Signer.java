package com.aicouncil.hall.apk;

import java.io.ByteArrayOutputStream;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 纯 Java APK Signature Scheme v2 签名器（Android 7.0+ 原生支持）。
 * 无需 apksigner 或外部命令，签名结果通过官方 apksigner verify 验证。
 */
public class V2Signer {

    private static final int V2_ID = 0x7109871a;
    private static final int SIG_ALG_RSA_PKCS1_SHA256 = 0x0103;
    private static final byte[] MAGIC = "APK Sig Block 42".getBytes(StandardCharsets.US_ASCII);

    public static byte[] sign(byte[] apk, PrivateKey key, byte[] certDer) throws Exception {
        int eocdPos = findEocd(apk);
        if (eocdPos < 0) throw new IllegalArgumentException("无效的 ZIP/APK（找不到 EOCD）");
        int cdOffset = u32(apk, eocdPos + 16);
        int cdEnd = eocdPos;
        // 读取 cdSize 备用校验
        int cdSize = u32(apk, eocdPos + 12);
        if (cdOffset + cdSize > apk.length) cdEnd = cdOffset + cdSize; else cdEnd = eocdPos;

        X509Certificate cert = (X509Certificate) CertificateFactory.getInstance("X.509")
                .generateCertificate(new ByteArrayInputStream(certDer));
        byte[] pubKeyBytes = cert.getPublicKey().getEncoded();

        // 预先确定块大小（签名长度 RSA2048 固定 256 字节，摘要长度 32 固定）
        int signerLen = lpSize(signedDataLenPlaceholder()) + lpSeqSize(4 + 4 + 4 + 256) + lpSize(pubKeyBytes.length);
        // 为避免长度估算误差，直接算结构长度：
        byte[] dummyDigestItem = concat(u32b(SIG_ALG_RSA_PKCS1_SHA256), lp(new byte[32]));
        byte[] dummySigItem = concat(u32b(SIG_ALG_RSA_PKCS1_SHA256), lp(new byte[256]));
        byte[] dummyDigestsSeq = lpSeq(listOf(lp(dummyDigestItem)));
        byte[] dummyCertsSeq = lpSeq(listOf(lp(certDer)));
        byte[] dummySignedData = concat(dummyDigestsSeq, dummyCertsSeq, u32b(0));
        byte[] dummySignaturesSeq = lpSeq(listOf(lp(dummySigItem)));
        byte[] dummySigner = concat(lp(dummySignedData), dummySignaturesSeq, lp(pubKeyBytes));
        byte[] dummyV2Val = lpSeq(listOf(lp(dummySigner)));
        byte[] pair = concat(u64b(4 + dummyV2Val.length), u32b(V2_ID), dummyV2Val);
        long S = pair.length + 24L; // 块总字节数 - 8
        int blockLen = (int) (S + 8);

        // 输出文件的 EOCD 需要指向新 CD 偏移，但摘要计算用原始未改 CD 偏移的 EOCD（AOSP 规范）
        int commentLen = u16(apk, eocdPos + 20);
        int eocdLen = Math.min(22 + commentLen, apk.length - eocdPos);
        byte[] eocdOrig = Arrays.copyOfRange(apk, eocdPos, eocdPos + eocdLen);
        byte[] eocdNew = apkEocdCopy(apk, eocdPos, cdOffset + blockLen);
        byte[] cdBytes = Arrays.copyOfRange(apk, cdOffset, cdEnd);

        byte[] contentDigest = computeContentDigest(apk, 0, cdOffset, cdBytes, eocdOrig);
        byte[] realDigestItem = concat(u32b(SIG_ALG_RSA_PKCS1_SHA256), lp(contentDigest));
        byte[] digestsSeq = lpSeq(listOf(lp(realDigestItem)));
        byte[] certsSeq = lpSeq(listOf(lp(certDer)));
        byte[] signedData = concat(digestsSeq, certsSeq, u32b(0));

        Signature sig = Signature.getInstance("SHA256withRSA");
        sig.initSign(key);
        sig.update(signedData);
        byte[] sigBytes = sig.sign();
        byte[] sigItem = concat(u32b(SIG_ALG_RSA_PKCS1_SHA256), lp(sigBytes));
        byte[] signaturesSeq = lpSeq(listOf(lp(sigItem)));
        byte[] signer = concat(lp(signedData), signaturesSeq, lp(pubKeyBytes));
        byte[] v2Val = lpSeq(listOf(lp(signer)));
        pair = concat(u64b(4 + v2Val.length), u32b(V2_ID), v2Val);

        ByteArrayOutputStream block = new ByteArrayOutputStream();
        writeU64(block, S);
        block.write(pair, 0, pair.length);
        writeU64(block, S);
        block.write(MAGIC, 0, MAGIC.length);
        byte[] blockBytes = block.toByteArray();

        ByteArrayOutputStream out = new ByteArrayOutputStream(apk.length + blockBytes.length);
        out.write(apk, 0, cdOffset);
        out.write(blockBytes, 0, blockBytes.length);
        out.write(cdBytes, 0, cdBytes.length);
        out.write(eocdNew, 0, eocdNew.length);
        return out.toByteArray();
    }

    private static int signedDataLenPlaceholder() { return 0; }

    private static byte[] computeContentDigest(byte[] full, int s1Start, int s1End, byte[] cd, byte[] eocd) throws Exception {
        List<byte[]> digests = new ArrayList<byte[]>();
        addChunkDigests(digests, full, s1Start, s1End);
        addChunkDigests(digests, cd, 0, cd.length);
        addChunkDigests(digests, eocd, 0, eocd.length);
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        md.update((byte) 0x5A);
        md.update(u32b(digests.size()));
        for (byte[] d : digests) md.update(d);
        return md.digest();
    }

    private static void addChunkDigests(List<byte[]> out, byte[] data, int start, int end) throws Exception {
        final int CHUNK = 1 << 20;
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        int pos = start;
        while (pos < end) {
            int n = Math.min(CHUNK, end - pos);
            md.reset();
            md.update((byte) 0xA5);
            md.update(u32b(n));
            md.update(data, pos, n);
            out.add(md.digest());
            pos += n;
        }
    }

    private static byte[] apkEocdCopy(byte[] apk, int eocdPos, int newCdOffset) {
        int commentLen = u16(apk, eocdPos + 20);
        byte[] eocd = Arrays.copyOfRange(apk, eocdPos, Math.min(apk.length, eocdPos + 22 + commentLen));
        putU32(eocd, 16, newCdOffset);
        return eocd;
    }

    private static int findEocd(byte[] data) {
        int from = Math.max(0, data.length - 65558);
        for (int i = data.length - 22; i >= from; i--) {
            if (data[i] == 0x50 && data[i + 1] == 0x4b && data[i + 2] == 0x05 && data[i + 3] == 0x06) return i;
        }
        return -1;
    }

    private static int u16(byte[] b, int p) { return (b[p] & 0xFF) | ((b[p + 1] & 0xFF) << 8); }
    private static int u32(byte[] b, int p) {
        return (b[p] & 0xFF) | ((b[p + 1] & 0xFF) << 8) | ((b[p + 2] & 0xFF) << 16) | ((b[p + 3] & 0xFF) << 24);
    }
    private static void putU32(byte[] b, int p, int v) {
        b[p] = (byte) (v & 0xFF); b[p + 1] = (byte) ((v >>> 8) & 0xFF);
        b[p + 2] = (byte) ((v >>> 16) & 0xFF); b[p + 3] = (byte) ((v >>> 24) & 0xFF);
    }

    private static byte[] u32b(int v) { ByteArrayOutputStream b = new ByteArrayOutputStream(); writeU32(b, v & 0xFFFFFFFFL); return b.toByteArray(); }
    private static byte[] u64b(long v) { ByteArrayOutputStream b = new ByteArrayOutputStream(); writeU64(b, v); return b.toByteArray(); }
    private static int lpSize(int contentLen) { return 4 + contentLen; }
    private static int lpSeqSize(int oneItemContentLen) { return 4 + (4 + oneItemContentLen); }

    private static byte[] lp(byte[] content) {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        writeU32(b, content.length); b.write(content, 0, content.length);
        return b.toByteArray();
    }

    private static byte[] lpSeq(List<byte[]> items) {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        for (byte[] it : items) body.write(it, 0, it.length);
        return lp(body.toByteArray());
    }

    private static List<byte[]> listOf(byte[] b) { List<byte[]> l = new ArrayList<byte[]>(); l.add(b); return l; }

    private static byte[] concat(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] p : parts) out.write(p, 0, p.length);
        return out.toByteArray();
    }

    private static void writeU32(ByteArrayOutputStream out, long v) {
        out.write((int) (v & 0xFF)); out.write((int) ((v >>> 8) & 0xFF));
        out.write((int) ((v >>> 16) & 0xFF)); out.write((int) ((v >>> 24) & 0xFF));
    }

    private static void writeU64(ByteArrayOutputStream out, long v) {
        for (int i = 0; i < 8; i++) out.write((int) ((v >>> (8 * i)) & 0xFF));
    }
}
