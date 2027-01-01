package com.aicouncil.hall;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.ConnectException;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 原生 HTTP 流式客户端：支持 OpenAI 兼容（SSE）与 Anthropic Messages（SSE）两种协议。
 * 纯 java.net 实现，不依赖任何第三方库。
 */
public class AiClient {

    public interface Callback {
        void onDelta(String fullText);
        void onThink(String fullThink);
        void onDone(String fullText, String fullThink, String finishReason);
        void onError(String message, boolean aborted);
    }

    public static class Handle {
        volatile boolean aborted;
        volatile HttpURLConnection conn;

        public void abort() {
            aborted = true;
            try { if (conn != null) conn.disconnect(); } catch (Exception ignored) { }
        }

        public boolean isAborted() { return aborted; }
    }

    private static final Set<Handle> LIVE = Collections.newSetFromMap(new ConcurrentHashMap<Handle, Boolean>());

    public static Handle start(final String urlStr, final Map<String, String> headers, final JSONObject body,
                               final String protocol, final Callback cb) {
        final Handle h = new Handle();
        LIVE.add(h);
        Thread t = new Thread(new Runnable() {
            @Override public void run() {
                try {
                    runRequest(h, urlStr, headers, body, protocol, cb);
                } catch (Throwable t1) {
                    if (h.aborted) cb.onError("已停止", true);
                    else cb.onError(friendly(t1), false);
                } finally {
                    LIVE.remove(h);
                    try { if (h.conn != null) h.conn.disconnect(); } catch (Exception ignored) { }
                }
            }
        }, "ai-http");
        t.setDaemon(true);
        t.start();
        return h;
    }

    public static void abortAll() {
        for (Handle h : new ArrayList<Handle>(LIVE)) {
            try { h.abort(); } catch (Exception ignored) { }
        }
    }

    private static void runRequest(Handle h, String urlStr, Map<String, String> headers, JSONObject body,
                                   String protocol, Callback cb) throws Exception {
        URL url = new URL(urlStr);
        String proto = url.getProtocol().toLowerCase(Locale.ROOT);
        if (!"http".equals(proto) && !"https".equals(proto)) throw new IOException("仅支持 http/https 接口地址");
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        h.conn = conn;
        if (h.aborted) { cb.onError("已停止", true); return; }
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(20000);
        conn.setReadTimeout(300000);
        conn.setDoOutput(true);
        conn.setDoInput(true);
        conn.setUseCaches(false);
        conn.setInstanceFollowRedirects(true);
        conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        conn.setRequestProperty("Accept", "text/event-stream, application/json");
        conn.setRequestProperty("Accept-Encoding", "identity");
        conn.setRequestProperty("User-Agent", "ZhiChuangJuHe/2.2 (Android)");
        if (headers != null) {
            for (Map.Entry<String, String> e : headers.entrySet()) {
                if (e.getKey() != null && e.getValue() != null) conn.setRequestProperty(e.getKey(), e.getValue());
            }
        }
        byte[] payload = body.toString().getBytes("UTF-8");
        conn.setFixedLengthStreamingMode(payload.length);
        conn.connect();
        OutputStream os = conn.getOutputStream();
        os.write(payload);
        os.flush();
        os.close();

        int code = conn.getResponseCode();
        if (code < 200 || code >= 300) {
            String errBody = readAll(conn.getErrorStream());
            cb.onError(buildHttpError(code, errBody), false);
            return;
        }
        String ct = conn.getContentType();
        ct = ct == null ? "" : ct.toLowerCase(Locale.ROOT);
        InputStream in = conn.getInputStream();

        if (ct.contains("event-stream")) {
            streamSse(h, in, protocol, cb);
        } else {
            String all = readAll(in);
            String trimmedAll = all.trim();
            if (trimmedAll.startsWith("data:") || trimmedAll.contains("\ndata:")) {
                streamSseText(h, all, protocol, cb);
            } else {
                handleWhole(all, protocol, cb);
            }
        }
    }

    // ---------------- SSE ----------------

    private static void streamSse(Handle h, InputStream in, String protocol, Callback cb) throws Exception {
        BufferedReader br = new BufferedReader(new InputStreamReader(in, "UTF-8"), 8192);
        SseState st = new SseState();
        StringBuilder dataBuf = new StringBuilder();
        String line;
        long lastEmit = 0;
        int lastSent = -1;
        while ((line = br.readLine()) != null) {
            if (h.aborted) { cb.onError("已停止", true); return; }
            line = stripBom(line);
            String t = line.trim();
            if (t.isEmpty()) {
                if (dataBuf.length() > 0) {
                    if (dispatchSseData(dataBuf.toString().trim(), protocol, st)) break;
                    dataBuf.setLength(0);
                }
            } else if (t.startsWith("data:")) {
                if (dataBuf.length() > 0) {
                    // 部分网关不在事件间发空行：若缓存内容已是完整 JSON/[DONE]，先派发缓存再开新行
                    String cur = dataBuf.toString().trim();
                    if (isCompleteSsePayload(cur)) {
                        if (dispatchSseData(cur, protocol, st)) { dataBuf.setLength(0); break; }
                        dataBuf.setLength(0);
                    }
                }
                if (dataBuf.length() > 0) dataBuf.append('\n');
                dataBuf.append(t.substring(5).trim());
            }
            long now = System.currentTimeMillis();
            if (now - lastEmit >= 90 && st.full.length() != lastSent) {
                lastEmit = now;
                lastSent = st.full.length();
                cb.onDelta(st.full.toString());
                if (st.think.length() > 0) cb.onThink(st.think.toString());
            }
        }
        if (dataBuf.length() > 0) dispatchSseData(dataBuf.toString().trim(), protocol, st);
        finishSse(h, st, cb);
    }

    private static void streamSseText(Handle h, String all, String protocol, Callback cb) {
        SseState st = new SseState();
        String[] lines = all.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
        StringBuilder dataBuf = new StringBuilder();
        for (String raw : lines) {
            if (h.aborted) { cb.onError("已停止", true); return; }
            String t = stripBom(raw).trim();
            if (t.isEmpty()) {
                if (dataBuf.length() > 0) {
                    if (dispatchSseData(dataBuf.toString().trim(), protocol, st)) break;
                    dataBuf.setLength(0);
                }
            } else if (t.startsWith("data:")) {
                if (dataBuf.length() > 0 && isCompleteSsePayload(dataBuf.toString().trim())) {
                    if (dispatchSseData(dataBuf.toString().trim(), protocol, st)) break;
                    dataBuf.setLength(0);
                }
                if (dataBuf.length() > 0) dataBuf.append('\n');
                dataBuf.append(t.substring(5).trim());
            }
        }
        if (dataBuf.length() > 0) dispatchSseData(dataBuf.toString().trim(), protocol, st);
        finishSse(h, st, cb);
    }

    private static String stripBom(String s) {
        if (s != null && !s.isEmpty() && s.charAt(0) == '\uFEFF') return s.substring(1);
        return s;
    }

    private static boolean isCompleteSsePayload(String data) {
        if ("[DONE]".equals(data)) return true;
        if (!data.startsWith("{") || !data.endsWith("}")) return false;
        try { new JSONObject(data); return true; } catch (Exception e) { return false; }
    }

    private static boolean dispatchSseData(String data, String protocol, SseState st) {
        if (data == null || data.isEmpty()) return false;
        if ("[DONE]".equals(data)) return true;
        JSONObject j;
        try { j = new JSONObject(data); } catch (Exception e) { return false; }
        return processJson(j, protocol, st);
    }

    private static class SseState {
        final StringBuilder full = new StringBuilder();
        final StringBuilder think = new StringBuilder();
        String finish;
        String error;
        boolean fatal;
        long lastEmit;
    }

    /** 返回 true 表示流结束或遇到致命错误。 */
    private static boolean processJson(JSONObject j, String protocol, SseState st) {
        if (j.has("error") && !j.isNull("error")) {
            st.error = errorText(j.opt("error"));
            st.fatal = true;
            return true;
        }
        String type = j.optString("type", "");
        boolean anthropic = "anthropic".equals(protocol) || type.startsWith("message_") || type.startsWith("content_block");
        if (anthropic) {
            if ("content_block_delta".equals(type)) {
                JSONObject d = j.optJSONObject("delta");
                if (d != null) {
                    String dt = d.optString("type", "");
                    if ("text_delta".equals(dt)) append(st.full, d.optString("text", ""));
                    else if ("thinking_delta".equals(dt)) append(st.think, d.optString("thinking", ""));
                }
            } else if ("content_block_start".equals(type)) {
                JSONObject c = j.optJSONObject("content_block");
                if (c != null && "text".equals(c.optString("type", ""))) append(st.full, c.optString("text", ""));
            } else if ("message_delta".equals(type)) {
                JSONObject d = j.optJSONObject("delta");
                String sr = d == null ? null : s(d, "stop_reason");
                if (sr != null && !sr.isEmpty()) st.finish = "max_tokens".equals(sr) ? "length" : sr;
            } else if ("error".equals(type)) {
                st.error = errorText(j.opt("error"));
                st.fatal = true;
                return true;
            }
        } else {
            JSONArray ch = j.optJSONArray("choices");
            if (ch != null && ch.length() > 0) {
                JSONObject c = ch.optJSONObject(0);
                if (c != null) {
                    JSONObject d = c.optJSONObject("delta");
                    if (d == null) d = c.optJSONObject("message");
                    if (d != null) {
                        append(st.full, contentText(d.opt("content")));
                        String rc = s(d, "reasoning_content");
                        if (rc == null) rc = s(d, "reasoning");
                        if (rc == null) rc = s(d, "reasoning_text");
                        if (rc != null) append(st.think, rc);
                    }
                    String legacy = s(c, "text");
                    if (legacy != null) append(st.full, legacy);
                    String fr = s(c, "finish_reason");
                    if (fr != null && !fr.isEmpty() && !"null".equals(fr)) st.finish = fr;
                }
            }
        }
        return false;
    }

    private static void finishSse(Handle h, SseState st, Callback cb) {
        if (h.aborted) { cb.onError("已停止", true); return; }
        if (st.fatal) { cb.onError(st.error == null ? "接口返回错误" : st.error, false); return; }
        if (st.full.length() == 0 && st.think.length() == 0) {
            cb.onError("接口流式返回为空（未收到任何文本内容，请检查模型名或更换接口）", false);
            return;
        }
        if (st.full.length() == 0 && st.think.length() > 0) {
            cb.onError("模型只输出了思考过程而未输出正文（可能 max_tokens 过小），请调大 maxTokens 或重试", false);
            return;
        }
        cb.onDelta(st.full.toString());
        if (st.think.length() > 0) cb.onThink(st.think.toString());
        cb.onDone(st.full.toString(), st.think.toString(), st.finish);
    }

    // ---------------- 非流式整体 JSON ----------------

    private static void handleWhole(String all, String protocol, Callback cb) {
        JSONObject j;
        try { j = new JSONObject(all); } catch (Exception e) {
            cb.onError("接口返回了无法解析的内容：" + snippet(all, 160), false);
            return;
        }
        if (j.has("error") && !j.isNull("error")) {
            cb.onError(errorText(j.opt("error")), false);
            return;
        }
        StringBuilder full = new StringBuilder();
        StringBuilder think = new StringBuilder();
        String finish = null;
        String type = j.optString("type", "");
        if ("anthropic".equals(protocol) || "message".equals(type)) {
            JSONArray content = j.optJSONArray("content");
            if (content != null) {
                for (int i = 0; i < content.length(); i++) {
                    JSONObject c = content.optJSONObject(i);
                    if (c == null) continue;
                    String t = c.optString("type", "");
                    if ("text".equals(t)) append(full, c.optString("text", ""));
                    else if ("thinking".equals(t)) append(think, c.optString("thinking", ""));
                }
            }
            String sr = s(j, "stop_reason");
            if (sr != null) finish = "max_tokens".equals(sr) ? "length" : sr;
        } else {
            Object choicesObj = j.opt("choices");
            if (choicesObj instanceof JSONArray && ((JSONArray) choicesObj).length() > 0) {
                Object c0 = ((JSONArray) choicesObj).opt(0);
                if (c0 instanceof JSONObject) {
                    JSONObject c = (JSONObject) c0;
                    JSONObject msg = c.optJSONObject("message");
                    if (msg != null) {
                        full.append(contentText(msg.opt("content")));
                        String rc = s(msg, "reasoning_content");
                        if (rc != null) think.append(rc);
                    }
                    String legacy = s(c, "text");
                    if (legacy != null) full.append(legacy);
                    finish = s(c, "finish_reason");
                }
            }
            if (full.length() == 0) {
                String direct = s(j, "output_text");
                if (direct != null) full.append(direct);
            }
        }
        if (full.length() == 0 && think.length() == 0) {
            cb.onError("接口返回为空：" + snippet(all, 160), false);
            return;
        }
        cb.onDelta(full.toString());
        if (think.length() > 0) cb.onThink(think.toString());
        cb.onDone(full.toString(), think.toString(), finish);
    }

    // ---------------- 工具 ----------------

    private static String contentText(Object content) {
        if (content == null) return "";
        if (content instanceof String) return (String) content;
        if (content instanceof JSONArray) {
            StringBuilder sb = new StringBuilder();
            JSONArray arr = (JSONArray) content;
            for (int i = 0; i < arr.length(); i++) {
                Object o = arr.opt(i);
                if (o instanceof JSONObject) append(sb, ((JSONObject) o).optString("text", ""));
                else if (o instanceof String) append(sb, (String) o);
            }
            return sb.toString();
        }
        return "";
    }

    /** 拉取 OpenAI 兼容 /models 列表，用于自动补全模型 ID。 */
    public static List<String> fetchRemoteModels(String endpoint, String apiKey, String protocol, Map<String, String> extraHeaders) throws Exception {
        String u = endpoint == null ? "" : endpoint.trim();
        String low = u.toLowerCase(Locale.ROOT);
        if (low.endsWith("/chat/completions")) u = u.substring(0, u.length() - "/chat/completions".length());
        else if (low.endsWith("/messages")) u = u.substring(0, u.length() - "/messages".length());
        else if (low.endsWith("/")) u = u.substring(0, u.length() - 1);
        String modelsUrl = u + "/models";
        HttpURLConnection c = (HttpURLConnection) new URL(modelsUrl).openConnection();
        c.setRequestMethod("GET");
        c.setConnectTimeout(15000); c.setReadTimeout(20000);
        c.setRequestProperty("Accept", "application/json");
        if ("anthropic".equals(protocol)) {
            if (apiKey != null && !apiKey.trim().isEmpty()) c.setRequestProperty("x-api-key", apiKey.trim());
            c.setRequestProperty("anthropic-version", "2023-06-01");
        } else if (apiKey != null && !apiKey.trim().isEmpty()) c.setRequestProperty("Authorization", "Bearer " + apiKey.trim());
        if (extraHeaders != null) for (Map.Entry<String, String> en : extraHeaders.entrySet()) c.setRequestProperty(en.getKey(), en.getValue());
        int code = c.getResponseCode();
        String body = code >= 200 && code < 300 ? readAll(c.getInputStream()) : readAll(c.getErrorStream());
        if (code < 200 || code >= 300) {
            if (endpoint != null && (endpoint.contains(":11434") || endpoint.contains("/api"))) {
                String base = endpoint.trim().replaceAll("/api.*$", "");
                HttpURLConnection oc = (HttpURLConnection) new URL(base + "/api/tags").openConnection();
                oc.setConnectTimeout(10000); oc.setReadTimeout(15000);
                if (oc.getResponseCode() == 200) {
                    JSONObject oj = new JSONObject(readAll(oc.getInputStream()));
                    List<String> ol = new ArrayList<String>();
                    JSONArray arr = oj.optJSONArray("models");
                    if (arr != null) for (int i = 0; i < arr.length(); i++) {
                        String n = arr.optJSONObject(i) != null ? arr.optJSONObject(i).optString("name", "") : "";
                        if (!n.isEmpty()) ol.add(n);
                    }
                    if (!ol.isEmpty()) return ol;
                }
            }
            throw new IOException(buildHttpError(code, body));
        }
        List<String> out = new ArrayList<String>();
        JSONObject j = new JSONObject(body);
        JSONArray data = j.optJSONArray("data");
        if (data == null) data = j.optJSONArray("models");
        if (data != null) for (int i = 0; i < data.length() && out.size() < 120; i++) {
            Object o = data.opt(i);
            String id = o instanceof JSONObject ? ((JSONObject) o).optString("id", ((JSONObject) o).optString("name", "")) : (o instanceof String ? (String) o : "");
            if (!id.isEmpty()) out.add(id);
        }
        if (out.isEmpty()) throw new IOException("接口未返回可用模型列表");
        return out;
    }

    private static void append(StringBuilder sb, String t) {
        if (t != null && !t.isEmpty()) sb.append(t);
    }

    /** 取可空字符串（org.json 的 optString 会把 NULL 变成 "null"，这里规避）。 */
    private static String s(JSONObject o, String k) {
        if (o == null || !o.has(k) || o.isNull(k)) return null;
        Object v = o.opt(k);
        if (v == null) return null;
        return String.valueOf(v);
    }

    private static String readAll(InputStream in) {
        if (in == null) return "";
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            in.close();
            return new String(bos.toByteArray(), "UTF-8");
        } catch (Exception e) {
            return "";
        }
    }

    private static String snippet(String s, int max) {
        if (s == null) return "";
        String t = s.replaceAll("\\s+", " ").trim();
        return t.length() <= max ? t : t.substring(0, max) + "…";
    }

    private static String errorText(Object err) {
        if (err == null) return "接口返回错误";
        if (err instanceof String) return (String) err;
        if (err instanceof JSONObject) {
            JSONObject e = (JSONObject) err;
            String msg = s(e, "message");
            if (msg == null) msg = s(e, "msg");
            if (msg == null) msg = e.toString();
            String type = s(e, "code");
            if (type == null) type = s(e, "type");
            return type != null && !msg.contains(type) ? msg + "（" + type + "）" : msg;
        }
        return String.valueOf(err);
    }

    public static String buildHttpError(int code, String body) {
        String detail = "";
        if (body != null && !body.trim().isEmpty()) {
            try {
                JSONObject j = new JSONObject(body);
                Object err = j.opt("error");
                if (err != null && !j.isNull("error")) detail = errorText(err);
                else {
                    String m = s(j, "message");
                    if (m == null) m = s(j, "msg");
                    if (m == null) m = s(j, "error_msg");
                    detail = m != null ? m : snippet(body, 200);
                }
            } catch (Exception e) {
                detail = snippet(body, 200);
            }
        }
        String tip;
        switch (code) {
            case 400: tip = "请求参数有误（模型名或参数不被接受）"; break;
            case 401: tip = "API Key 无效或已过期"; break;
            case 402: tip = "账户余额不足"; break;
            case 403: tip = "无权限访问（Key 权限或区域限制）"; break;
            case 404: tip = "接口地址或模型不存在"; break;
            case 413: tip = "请求内容过长"; break;
            case 429: tip = "请求过于频繁或额度不足"; break;
            case 500: case 502: case 503: case 504: tip = "服务端暂时不可用"; break;
            default: tip = code >= 500 ? "服务端错误" : "请求失败";
        }
        String out = "HTTP " + code + "：" + tip;
        if (!detail.isEmpty() && !detail.equals(tip)) {
            out += "　" + (detail.length() > 220 ? detail.substring(0, 220) + "…" : detail);
        }
        return out;
    }

    private static String friendly(Throwable t) {
        if (t instanceof SocketTimeoutException) return "请求超时，请检查网络后重试";
        if (t instanceof UnknownHostException) return "无法解析域名，请检查网络或接口地址";
        if (t instanceof ConnectException) return "连接失败，请检查网络或接口地址";
        String msg = t.getMessage();
        if (msg != null && msg.toLowerCase(Locale.ROOT).contains("ssl")) return "TLS 握手失败：" + msg;
        return t.getClass().getSimpleName() + (msg == null ? "" : "：" + msg);
    }
}
