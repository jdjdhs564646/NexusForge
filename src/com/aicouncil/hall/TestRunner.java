package com.aicouncil.hall;

import android.os.SystemClock;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.Map;

/** 「测试连接」：发一条极短的请求验证地址 / Key / 模型是否可用。 */
public class TestRunner {

    public static void run(final MainActivity act, final Member m, final TextView resultTv) {
        final long t0 = SystemClock.uptimeMillis();
        final boolean[] finished = {false};
        JSONObject body = new JSONObject();
        try {
            body.put("model", m.model);
            body.put("stream", true);
            JSONArray msgs = new JSONArray();
            JSONObject u = new JSONObject();
            u.put("role", "user");
            u.put("content", "请只回复两个字：可用");
            msgs.put(u);
            if ("anthropic".equals(m.protocol)) {
                body.put("system", "你是一个连通性测试助手。");
                body.put("messages", msgs);
                body.put("max_tokens", 24);
            } else {
                body.put("messages", msgs);
                body.put("max_tokens", 24);
            }
        } catch (Exception ignored) { }

        Map<String, String> headers = new HashMap<String, String>();
        String key = m.apiKey == null ? "" : m.apiKey.trim();
        if ("anthropic".equals(m.protocol)) {
            if (!key.isEmpty()) headers.put("x-api-key", key);
            headers.put("anthropic-version", "2023-06-01");
        } else if (!key.isEmpty()) {
            headers.put("Authorization", "Bearer " + key);
        }
        if (m.extraHeadersJson != null && !m.extraHeadersJson.trim().isEmpty()) {
            try {
                JSONObject eh = new JSONObject(m.extraHeadersJson.trim());
                JSONArray names = eh.names();
                if (names != null) {
                    for (int i = 0; i < names.length(); i++) {
                        String k = names.getString(i);
                        String v = String.valueOf(eh.opt(k));
                        if (!k.isEmpty() && !v.equals("null")) headers.put(k, v);
                    }
                }
            } catch (Exception ignored) { }
        }

        resultTv.setTextColor(Ui.SUB);
        resultTv.setText("测试中…");

        AiClient.Handle h = AiClient.start(m.endpoint, headers, body, m.protocol, new AiClient.Callback() {
            @Override public void onDelta(String full) { }

            @Override public void onThink(String fullThink) { }

            @Override public void onDone(String full, String think, String finish) {
                if (finished[0]) return;
                finished[0] = true;
                final long ms = SystemClock.uptimeMillis() - t0;
                final String reply = full == null ? "" : full.replaceAll("\\s+", " ").trim();
                act.ui.post(new Runnable() {
                    @Override public void run() {
                        resultTv.setTextColor(Ui.GREEN);
                        resultTv.setText("✓ 连接成功 · " + ms + "ms" + (reply.isEmpty() ? "" : " · 回复：" + (reply.length() > 30 ? reply.substring(0, 30) + "…" : reply)));
                    }
                });
            }

            @Override public void onError(final String message, boolean aborted) {
                if (finished[0]) return;
                if (!aborted && message != null && message.startsWith("HTTP 400") && body.has("temperature")) {
                    body.remove("temperature");
                    if (body.has("max_tokens") && message.contains("max_tokens") && !"anthropic".equals(m.protocol)) {
                        try { body.put("max_completion_tokens", 64); body.remove("max_tokens"); } catch (Exception ignored) { }
                    }
                    AiClient.start(m.endpoint, headers, body, m.protocol, this);
                    return;
                }
                finished[0] = true;
                act.ui.post(new Runnable() {
                    @Override public void run() {
                        resultTv.setTextColor(Ui.RED);
                        resultTv.setText("✗ " + (aborted ? "已取消" : message));
                    }
                });
            }
        });
    }
}
