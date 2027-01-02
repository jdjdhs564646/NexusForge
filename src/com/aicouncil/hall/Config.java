package com.aicouncil.hall;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

/** 应用配置：服务商 Key/地址/模型、议员列表、主持人、自定义模型、生成参数。 */
public class Config {

    private static final String SP = "aicouncil";
    private static final String KEY = "cfg_v1"; // legacy plaintext key; retained only for one-time migration
    private static final String ENCRYPTED_KEY = "cfg_v2_enc";
    private static final String KEYSTORE_ALIAS = "NexusForge.Config.AES.GCM";
    private static final int GCM_TAG_BITS = 128;

    private SharedPreferences sp;

    public JSONObject providers = new JSONObject(); // presetId -> {key, endpoint, models}
    public JSONArray members = new JSONArray();     // ["deepseek::deepseek-chat", "custom:xxx"]
    public String host = "";                        // "" = 自动（第一位议员）
    public JSONArray customs = new JSONArray();     // [{id,name,protocol,endpoint,model,key,pcId}]
    public JSONArray computers = new JSONArray(); // 已添加的电脑节点 [{id,name,host,port,kind,key}]
    public double temperature = 0.7;
    public int maxTokens = 0;
    public int rounds = 2;
    public int parallel = 2;
    public boolean compatMode = true;
    public transient int revision = 0;

    public static Config load(Context ctx) {
        Config c = new Config();
        c.sp = ctx.getApplicationContext().getSharedPreferences(SP, Context.MODE_PRIVATE);
        String raw = null;
        String encrypted = c.sp.getString(ENCRYPTED_KEY, null);
        if (encrypted != null) {
            try {
                raw = decryptConfig(encrypted);
            } catch (Exception ignored) {
                // Do not silently overwrite an unreadable encrypted configuration.
                // Keep the object at safe defaults and leave stored bytes intact.
                return c;
            }
        } else {
            raw = c.sp.getString(KEY, null);
        }
        if (raw != null) {
            boolean parsedOk = false;
            try {
                JSONObject j = new JSONObject(raw);
                JSONObject pv = j.optJSONObject("providers");
                if (pv != null) c.providers = pv;
                JSONArray mm = j.optJSONArray("members");
                if (mm != null) c.members = mm;
                c.host = j.optString("host", "");
                JSONArray cc = j.optJSONArray("customs");
                if (cc != null) c.customs = cc;
                JSONArray cm = j.optJSONArray("computers");
                if (cm != null) c.computers = cm;
                c.temperature = j.optDouble("temperature", 0.7);
                c.maxTokens = j.optInt("maxTokens", 0);
                c.rounds = j.optInt("rounds", 2);
                c.parallel = Math.max(1, Math.min(4, j.optInt("parallel", 2)));
                c.compatMode = j.optBoolean("compatMode", true);
                parsedOk = true;
            } catch (Exception ignored) { }
            // One-time migration: only migrate valid legacy JSON. Never overwrite
            // malformed legacy data with defaults during recovery.
            if (encrypted == null && parsedOk) c.save();
        }
        return c;
    }

    public void save() {
        try {
            JSONObject j = new JSONObject();
            j.put("providers", providers);
            j.put("members", members);
            j.put("host", host == null ? "" : host);
            j.put("customs", customs);
            j.put("computers", computers);
            j.put("temperature", temperature);
            j.put("maxTokens", maxTokens);
            j.put("rounds", rounds);
            j.put("parallel", parallel);
            j.put("compatMode", compatMode);
            String sealed = encryptConfig(j.toString());
            sp.edit().putString(ENCRYPTED_KEY, sealed).remove(KEY).apply();
            revision++;
        } catch (Exception e) {
            android.util.Log.e("NexusForge.Config", "配置加密保存失败", e);
        }
    }

    private static String encryptConfig(String plain) throws Exception {
        SecretKey key = getOrCreateConfigKey();
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key);
        byte[] iv = cipher.getIV();
        byte[] ciphertext = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
        return Base64.encodeToString(iv, Base64.NO_WRAP) + ":" +
                Base64.encodeToString(ciphertext, Base64.NO_WRAP);
    }

    private static String decryptConfig(String sealed) throws Exception {
        int split = sealed.indexOf(':');
        if (split <= 0 || split == sealed.length() - 1) throw new IllegalArgumentException("配置密文格式无效");
        byte[] iv = Base64.decode(sealed.substring(0, split), Base64.NO_WRAP);
        byte[] ciphertext = Base64.decode(sealed.substring(split + 1), Base64.NO_WRAP);
        if (iv.length != 12) throw new IllegalArgumentException("GCM IV 长度无效");
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateConfigKey(), new GCMParameterSpec(GCM_TAG_BITS, iv));
        return new String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8);
    }

    private static SecretKey getOrCreateConfigKey() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        java.security.Key existing = ks.getKey(KEYSTORE_ALIAS, null);
        if (existing instanceof SecretKey) return (SecretKey) existing;
        KeyGenerator generator = KeyGenerator.getInstance("AES", "AndroidKeyStore");
        android.security.keystore.KeyGenParameterSpec spec =
                new android.security.keystore.KeyGenParameterSpec.Builder(KEYSTORE_ALIAS,
                        android.security.keystore.KeyProperties.PURPOSE_ENCRYPT |
                        android.security.keystore.KeyProperties.PURPOSE_DECRYPT)
                        .setBlockModes(android.security.keystore.KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(android.security.keystore.KeyProperties.ENCRYPTION_PADDING_NONE)
                        .setRandomizedEncryptionRequired(true)
                        .build();
        generator.init(spec);
        return generator.generateKey();
    }

    // ---------------- 服务商 ----------------

    public JSONObject provObj(String id) {
        JSONObject o = providers.optJSONObject(id);
        return o == null ? new JSONObject() : o;
    }

    public String keyOf(Presets.Preset p) {
        return provObj(p.id).optString("key", "");
    }

    public String endpointOf(Presets.Preset p) {
        String s = provObj(p.id).optString("endpoint", "").trim();
        return normalizeEndpoint(s.isEmpty() ? p.endpoint : s, p.protocol);
    }

    public String modelsStrOf(Presets.Preset p) {
        String s = provObj(p.id).optString("models", "").trim();
        return s.isEmpty() ? p.models : s;
    }

    public List<String> modelList(Presets.Preset p) {
        return splitModels(modelsStrOf(p));
    }

    public static List<String> splitModels(String s) {
        List<String> out = new ArrayList<String>();
        if (s == null) return out;
        for (String x : s.split("[,，、\\n]+")) {
            x = x.trim();
            if (!x.isEmpty() && !out.contains(x)) out.add(x);
        }
        return out;
    }

    public boolean isProviderConfigured(Presets.Preset p) {
        return p.noKey || !keyOf(p).trim().isEmpty();
    }

    public void setProvider(String id, String key, String endpoint, String models) {
        try {
            JSONObject o = new JSONObject();
            o.put("key", key == null ? "" : key.trim());
            o.put("endpoint", endpoint == null ? "" : endpoint.trim());
            o.put("models", models == null ? "" : models.trim());
            providers.put(id, o);
            save();
        } catch (Exception ignored) { }
    }

    public String memberKey(String presetId, String model) {
        return presetId + "::" + model;
    }

    // ---------------- 自定义模型 ----------------

    public JSONObject customById(String id) {
        if (id == null) return null;
        for (int i = 0; i < customs.length(); i++) {
            JSONObject o = customs.optJSONObject(i);
            if (o != null && id.equals(o.optString("id"))) return o;
        }
        return null;
    }

    public List<JSONObject> customList() {
        List<JSONObject> list = new ArrayList<JSONObject>();
        for (int i = 0; i < customs.length(); i++) {
            JSONObject o = customs.optJSONObject(i);
            if (o != null) list.add(o);
        }
        return list;
    }

    public Member buildCustomMember(JSONObject c) {
        Member m = new Member();
        String id = c.optString("id");
        m.key = "custom:" + id;
        m.providerId = id;
        m.custom = true;
        m.name = c.optString("name", "自定义模型");
        m.model = c.optString("model", "");
        m.protocol = "anthropic".equals(c.optString("protocol")) ? "anthropic" : "openai";
        m.endpoint = normalizeEndpoint(c.optString("endpoint", ""), m.protocol);
        m.apiKey = c.optString("key", "");
        String pcId = c.optString("pcId", "");
        if (pcId.length() > 0) {
            m.color = ComputerHub.colorForPc(pcId);
            m.mark = ComputerHub.shortModelMark(m.model);
        } else {
            m.color = "#F59E0B";
            m.mark = "自";
        }
        m.persona = "独立思考、视野开阔的与会专家。";
        m.extraHeadersJson = c.optString("headers", "");
        return m;
    }

    public void upsertCustom(JSONObject c) {
        String id = c.optString("id");
        boolean replaced = false;
        for (int i = 0; i < customs.length(); i++) {
            JSONObject o = customs.optJSONObject(i);
            if (o != null && id.equals(o.optString("id"))) {
                try { customs.put(i, c); } catch (Exception ignored) { }
                replaced = true;
                break;
            }
        }
        if (!replaced) customs.put(c);
        save();
    }

    public void removeCustom(String id) {
        JSONArray arr = new JSONArray();
        for (int i = 0; i < customs.length(); i++) {
            JSONObject o = customs.optJSONObject(i);
            if (o != null && !id.equals(o.optString("id"))) arr.put(o);
        }
        customs = arr;
        removeMember("custom:" + id);
        save();
    }

    public static String normalizeEndpoint(String url, String protocol) {
        if (url == null) return "";
        url = url.trim();
        if (url.isEmpty()) return "";
        while (url.endsWith("/")) url = url.substring(0, url.length() - 1);
        String low = url.toLowerCase(Locale.ROOT);
        if (low.endsWith("/chat/completions") || low.endsWith("/messages") || low.endsWith("/completions") || low.endsWith("/responses")) {
            return url;
        }
        try {
            java.net.URL u = new java.net.URL(url);
            String path = u.getPath();
            if (path == null || path.isEmpty() || "/".equals(path)) {
                String origin = u.getProtocol() + "://" + u.getAuthority();
                return origin + ("anthropic".equals(protocol) ? "/v1/messages" : "/v1/chat/completions");
            }
        } catch (Exception ignored) { }
        if ("anthropic".equals(protocol)) return url + "/messages";
        return url + "/chat/completions";
    }

    // ---------------- 议员 ----------------

    public List<Member> availableMembers() {
        List<Member> list = new ArrayList<Member>();
        for (Presets.Preset p : Presets.LIST) {
            if (!isProviderConfigured(p)) continue;
            for (String model : modelList(p)) {
                Member m = new Member();
                m.key = memberKey(p.id, model);
                m.providerId = p.id;
                m.model = model;
                m.name = p.name;
                m.color = p.colorHex();
                m.mark = p.mark;
                m.persona = p.persona;
                m.protocol = p.protocol;
                m.endpoint = endpointOf(p);
                m.apiKey = keyOf(p);
                m.custom = false;
                list.add(m);
            }
        }
        for (JSONObject c : customList()) {
            Member m = buildCustomMember(c);
            if (!m.model.isEmpty() && !m.endpoint.isEmpty()) list.add(m);
        }
        return list;
    }

    public Member resolve(String key) {
        if (key == null) return null;
        if (key.startsWith("custom:")) {
            JSONObject c = customById(key.substring(7));
            if (c == null) return null;
            Member m = buildCustomMember(c);
            if (m.model.isEmpty() || m.endpoint.isEmpty()) return null;
            return m;
        }
        int i = key.indexOf("::");
        if (i <= 0) return null;
        Presets.Preset p = Presets.get(key.substring(0, i));
        if (p == null || !isProviderConfigured(p)) return null;
        String model = key.substring(i + 2).trim();
        if (model.isEmpty()) return null;
        Member m = new Member();
        m.key = memberKey(p.id, model);
        m.providerId = p.id;
        m.model = model;
        m.name = p.name;
        m.color = p.colorHex();
        m.mark = p.mark;
        m.persona = p.persona;
        m.protocol = p.protocol;
        m.endpoint = endpointOf(p);
        m.apiKey = keyOf(p);
        return m;
    }

    public List<Member> activeMembers() {
        List<Member> out = new ArrayList<Member>();
        for (int i = 0; i < members.length(); i++) {
            String k = members.optString(i, "");
            if (k.isEmpty() || out.size() > 0 && hasKey(out, k)) continue;
            Member m = resolve(k);
            if (m != null) out.add(m);
        }
        return out;
    }

    private static boolean hasKey(List<Member> list, String key) {
        for (Member m : list) if (m.key.equals(key)) return true;
        return false;
    }

    public boolean isMember(String key) {
        for (int i = 0; i < members.length(); i++) if (key.equals(members.optString(i, ""))) return true;
        return false;
    }

    public void addMember(String key) {
        if (isMember(key)) return;
        members.put(key);
        save();
    }

    public void removeMember(String key) {
        JSONArray arr = new JSONArray();
        for (int i = 0; i < members.length(); i++) {
            String k = members.optString(i, "");
            if (!key.equals(k)) arr.put(k);
        }
        members = arr;
        if (key.equals(host)) host = "";
        save();
    }

    public void setMembers(Collection<String> keys) {
        JSONArray arr = new JSONArray();
        LinkedHashSet<String> seen = new LinkedHashSet<String>(keys);
        for (String k : seen) arr.put(k);
        members = arr;
        save();
    }

    /** 从给定议员中选主持人：配置的主持人在列则用之，否则第一位。 */
    public Member pickHost(List<Member> list) {
        if (list == null || list.isEmpty()) return null;
        if (host != null && !host.isEmpty()) {
            for (Member m : list) if (m.key.equals(host)) return m;
        }
        return list.get(0);
    }
}
