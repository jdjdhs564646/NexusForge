package com.aicouncil.hall;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.wifi.WifiManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** 电脑节点：发现/连接同一局域网电脑上的 Ollama / LM Studio / OpenAI 兼容服务，并把模型注册进议员列表。 */
public class ComputerHub {

    public static class PcInfo {
        public String name;          // 显示名
        public String host;          // 纯主机地址，如 192.168.1.10
        public int port;             // 11434 / 1234 / ...
        public String kind = "ollama"; // "ollama" | "openai"
        public String key = "";      // 可选 API Key
        public List<String> models = new ArrayList<String>();

        public String id() { return host.replace('.', '_').replace(':', '_') + "_" + port; }
        public String origin() { return "http://" + host + ":" + port; }
        public String label() { return ("ollama".equals(kind) ? "Ollama" : "OpenAI 兼容"); }
    }

    public interface ScanCallback {
        void onFound(PcInfo pc);
        void onDone(List<PcInfo> all, int scannedTargets, String subnetSummary);
    }

    private volatile ExecutorService pool;
    private volatile AtomicBoolean activeCancel = new AtomicBoolean(false);

    public void cancel() {
        activeCancel.set(true);
        ExecutorService p = pool;
        if (p != null) {
            p.shutdownNow();
            pool = null;
        }
    }

    /** 解析用户输入，兼容 "192.168.1.5"、"192.168.1.5:11434"、"http://192.168.1.5:11434/v1" */
    public static String[] parseHostPort(String input, int defaultPort) {
        String s = input == null ? "" : input.trim();
        s = s.replaceFirst("(?i)^https?://", "");
        int slash = s.indexOf('/');
        if (slash >= 0) s = s.substring(0, slash);
        int port = defaultPort;
        String host = s;
        if (s.startsWith("[")) {
            int close = s.indexOf(']');
            if (close > 0) {
                host = s.substring(1, close);
                if (close + 1 < s.length() && s.charAt(close + 1) == ':') {
                    try { port = Integer.parseInt(s.substring(close + 2)); } catch (Exception ignored) { }
                }
            }
        } else {
            int colon = s.indexOf(':');
            if (colon > 0 && s.indexOf(':', colon + 1) < 0) {
                host = s.substring(0, colon);
                try { port = Integer.parseInt(s.substring(colon + 1).trim()); } catch (Exception ignored) { }
            }
        }
        return new String[]{host.trim(), String.valueOf(port)};
    }

    /** 探测单个主机端口，返回 PcInfo，不是模型服务则返回 null。网络请求须在后台线程调用。 */
    public static PcInfo probe(String hostInput, int defaultPort, String kindHint, String key, int connectTimeoutMs, int readTimeoutMs) {
        String[] hp = parseHostPort(hostInput, defaultPort);
        String host = hp[0];
        int port;
        try { port = Integer.parseInt(hp[1]); } catch (Exception e) { return null; }
        if (host.isEmpty() || port <= 0 || port > 65535) return null;
        String want = kindHint == null ? "auto" : kindHint;
        List<int[]> order = new ArrayList<int[]>(); // {port, typeCode} typeCode: 1=ollama /api/tags, 2=/v1/models
        // port 已由 parseHostPort 从 hostInput 的 :port 中解析（未写端口时等于 defaultPort）
        if ("ollama".equals(want)) {
            order.add(new int[]{port, 1});
            order.add(new int[]{port, 2});
        } else if ("openai".equals(want)) {
            order.add(new int[]{port, 2});
            order.add(new int[]{port, 1});
        } else {
            // auto：默认 Ollama 端口先试 /api/tags；其他端口优先 /v1/models，均互为回退
            if (port == 11434) {
                order.add(new int[]{port, 1});
                order.add(new int[]{port, 2});
            } else {
                order.add(new int[]{port, 2});
                order.add(new int[]{port, 1});
            }
        }

        String origHost = host;
        for (int[] step : order) {
            int p = step[0], type = step[1];
            String base = "http://" + (origHost.indexOf(':') >= 0 ? "[" + origHost + "]" : origHost) + ":" + p;
            HttpURLConnection c = null;
            try {
                String path = type == 1 ? "/api/tags" : "/v1/models";
                URL u = new URL(base + path);
                c = (HttpURLConnection) u.openConnection();
                c.setRequestMethod("GET");
                c.setConnectTimeout(connectTimeoutMs);
                c.setReadTimeout(readTimeoutMs);
                c.setUseCaches(false);
                c.setRequestProperty("Accept", "application/json");
                if (key != null && !key.trim().isEmpty()) c.setRequestProperty("Authorization", "Bearer " + key.trim());
                int code = c.getResponseCode();
                if (code < 200 || code >= 300) continue;
                String body = readSmall(c.getInputStream(), 512 * 1024);
                JSONObject j = new JSONObject(body);
                List<String> models = new ArrayList<String>();
                if (type == 1) {
                    JSONArray arr = j.optJSONArray("models");
                    if (arr == null) continue;
                    for (int i = 0; i < arr.length() && models.size() < 100; i++) {
                        JSONObject o = arr.optJSONObject(i);
                        String n = o != null ? o.optString("name", "") : "";
                        if (!n.isEmpty() && !models.contains(n)) models.add(n);
                    }
                    PcInfo pc = new PcInfo();
                    pc.host = origHost; pc.port = p; pc.kind = "ollama";
                    pc.models = models;
                    pc.key = key == null ? "" : key;
                    pc.name = defaultNameFor(host, p, "ollama");
                    return pc;
                } else {
                    JSONArray arr = j.optJSONArray("data");
                    if (arr == null) arr = j.optJSONArray("models");
                    if (arr == null) continue;
                    for (int i = 0; i < arr.length() && models.size() < 100; i++) {
                        Object o = arr.opt(i);
                        String id = "";
                        if (o instanceof JSONObject) {
                            JSONObject jo = (JSONObject) o;
                            id = jo.optString("id", jo.optString("name", ""));
                        } else if (o instanceof String) id = (String) o;
                        if (!id.isEmpty() && !models.contains(id)) models.add(id);
                    }
                    PcInfo pc = new PcInfo();
                    pc.host = origHost; pc.port = p; pc.kind = "openai";
                    pc.models = models;
                    pc.name = defaultNameFor(host, p, "openai");
                    pc.key = key == null ? "" : key;
                    return pc;
                }
            } catch (Exception ignored) {
            } finally {
                if (c != null) c.disconnect();
            }
        }
        return null;
    }

    private static String defaultNameFor(String host, int port, String kind) {
        if (port == 11434) return "电脑 · Ollama";
        if (port == 1234) return "电脑 · LM Studio";
        return "电脑节点";
    }

    private static String readSmall(InputStream in, int maxBytes) throws Exception {
        if (in == null) return "";
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n, total = 0;
        while ((n = in.read(buf)) > 0) {
            bos.write(buf, 0, n);
            total += n;
            if (total > maxBytes) break;
        }
        try { in.close(); } catch (Exception ignored) { }
        return bos.toString("UTF-8");
    }

    /** 取本机局域网 IPv4 所在 /24 网段前缀（如 192.168.1），优先 Wi-Fi 私网段。 */
    public static List<String> localSubnets(Context ctx) {
        Set<String> prefixes = new LinkedHashSet<String>();
        // 1) ConnectivityManager LinkProperties（Android 6+ 无需定位权限即可拿本机 IP）
        try {
            ConnectivityManager cm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm != null) {
                Network[] nets = cm.getAllNetworks();
                if (nets != null) {
                    for (Network n : nets) {
                        LinkProperties lp = cm.getLinkProperties(n);
                        if (lp == null || lp.getLinkAddresses() == null) continue;
                        for (LinkAddress la : lp.getLinkAddresses()) {
                            InetAddress a = la.getAddress();
                            addPrefixIfLan(a, prefixes);
                        }
                    }
                }
            }
        } catch (Exception ignored) { }
        // 2) NetworkInterface 兜底
        try {
            Enumeration<NetworkInterface> en = NetworkInterface.getNetworkInterfaces();
            while (en != null && en.hasMoreElements()) {
                NetworkInterface ni = en.nextElement();
                Enumeration<InetAddress> addrs = ni.getInetAddresses();
                while (addrs.hasMoreElements()) addPrefixIfLan(addrs.nextElement(), prefixes);
            }
        } catch (Exception ignored) { }
        // 3) 旧 Wi-Fi API 兜底
        try {
            WifiManager wm = (WifiManager) ctx.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wm != null) {
                int ip = wm.getConnectionInfo().getIpAddress();
                if (ip != 0) {
                    String s = (ip & 0xff) + "." + ((ip >> 8) & 0xff) + "." + ((ip >> 16) & 0xff) + "." + ((ip >> 24) & 0xff);
                    addPrefixIfLan(InetAddress.getByName(s), prefixes);
                }
            }
        } catch (Exception ignored) { }
        List<String> out = new ArrayList<String>(prefixes);
        // 优先把 192.168.x 放最前（多数家庭/办公 Wi-Fi）
        Collections.sort(out);
        List<String> wifiFirst = new ArrayList<String>();
        for (String p : out) if (p.startsWith("192.168.")) wifiFirst.add(p);
        for (String p : out) if (!p.startsWith("192.168.")) wifiFirst.add(p);
        return wifiFirst;
    }

    private static void addPrefixIfLan(InetAddress a, Set<String> prefixes) {
        try {
            if (!(a instanceof Inet4Address) || a.isLoopbackAddress() || a.isLinkLocalAddress()) return;
            byte[] b = a.getAddress();
            int i0 = b[0] & 0xff, i1 = b[1] & 0xff;
            boolean lan = i0 == 192 && i1 == 168 || i0 == 10 || (i0 == 172 && i1 >= 16 && i1 <= 31);
            if (lan) prefixes.add(i0 + "." + i1 + "." + (b[2] & 0xff));
        } catch (Exception ignored) { }
    }

    /** 局域网扫描：先测已保存电脑与用户手填 IP，再并行扫描 /24 网段的 11434 / 1234 端口。 */
    public void scanLan(final Context ctx, final String manualHostHint, final List<JSONObject> savedPcs, final ScanCallback cb) {
        final AtomicBoolean myCancel = new AtomicBoolean(false);
        cancel();
        activeCancel = myCancel;
        final List<PcInfo> found = Collections.synchronizedList(new ArrayList<PcInfo>());
        final Set<String> seen = Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());
        final List<String> subs = localSubnets(ctx);
        pool = Executors.newFixedThreadPool(48);

        final List<String[]> targets = new ArrayList<String[]>(); // {host, portStr, kind}
        final Set<String> targetKeys = new LinkedHashSet<String>();
        if (manualHostHint != null && manualHostHint.trim().length() > 0) {
            for (String piece : manualHostHint.trim().split("[,，\\s]+")) {
                if (piece.length() == 0) continue;
                String[] hp = parseHostPort(piece, 11434);
                targets.add(new String[]{hp[0], hp[1], "auto"});
            }
        }
        if (savedPcs != null) {
            for (JSONObject o : savedPcs) {
                String h = o.optString("host", "");
                int p = o.optInt("port", 11434);
                String key = h + ":" + p;
                if (targetKeys.add(key)) targets.add(new String[]{h, String.valueOf(p), o.optString("kind", "auto")});
            }
        }
        final List<String> scanSubs = new ArrayList<String>();
        for (String sub : subs) {
            if (scanSubs.size() < 2) scanSubs.add(sub);
        }
        for (String sub : scanSubs) {
            for (int i = 1; i <= 254; i++) {
                String h = sub + "." + i;
                String k1 = h + ":11434";
                if (targetKeys.add(k1)) targets.add(new String[]{h, "11434", "ollama"});
                String k2 = h + ":1234";
                if (targetKeys.add(k2)) targets.add(new String[]{h, "1234", "openai"});
            }
        }
        final int totalTasks = targets.size();
        final ExecutorService runPool = pool;
        for (final String[] t : targets) {
            runPool.execute(new Runnable() {
                @Override public void run() {
                    if (myCancel.get() || Thread.currentThread().isInterrupted()) return;
                    PcInfo pc = probe(t[0], Integer.parseInt(t[1]), t[2], "", 320, 650);
                    if (pc != null && !myCancel.get()) {
                        String key = pc.host + ":" + pc.port;
                        if (seen.add(key)) {
                            found.add(pc);
                            cb.onFound(pc);
                        }
                    }
                }
            });
        }
        // 独立监控线程关闭线程池并等待完成（不能在池内任务里 awaitTermination 等自己）
        Thread monitor = new Thread(new Runnable() {
            @Override public void run() {
                runPool.shutdown();
                try { runPool.awaitTermination(12, TimeUnit.SECONDS); } catch (Exception ignored) { }
                if (!myCancel.get()) {
                    final List<PcInfo> copy = new ArrayList<PcInfo>(found);
                    cb.onDone(copy, totalTasks, scanSubs.isEmpty() ? "未检测到 Wi-Fi 网段" : joinSubs(scanSubs));
                }
                runPool.shutdownNow();
                if (pool == runPool) pool = null;
            }
        });
        monitor.setDaemon(true);
        monitor.start();
    }

    private static String joinSubs(List<String> subs) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < subs.size(); i++) {
            if (i > 0) sb.append("、");
            sb.append(subs.get(i)).append(".*");
        }
        return sb.toString();
    }

    // ---------------- Config 持久化辅助 ----------------

    public static List<JSONObject> savedList(Config cfg) {
        List<JSONObject> list = new ArrayList<JSONObject>();
        for (int i = 0; i < cfg.computers.length(); i++) {
            JSONObject o = cfg.computers.optJSONObject(i);
            if (o != null) list.add(o);
        }
        return list;
    }

    public static JSONObject findSaved(Config cfg, String id) {
        for (int i = 0; i < cfg.computers.length(); i++) {
            JSONObject o = cfg.computers.optJSONObject(i);
            if (o != null && id.equals(o.optString("id"))) return o;
        }
        return null;
    }

    /** 保存/更新一台电脑节点。 */
    public static JSONObject upsertPc(Config cfg, PcInfo info) {
        JSONObject o = findSaved(cfg, info.id());
        if (o == null) {
            o = new JSONObject();
            try { o.put("id", info.id()); } catch (Exception ignored) { }
        }
        try {
            o.put("name", info.name != null && !info.name.isEmpty() ? info.name : "我的电脑");
            o.put("host", info.host);
            o.put("port", info.port);
            o.put("kind", info.kind);
            o.put("key", info.key == null ? "" : info.key);
        } catch (Exception ignored) { }
        JSONArray arr = new JSONArray();
        boolean replaced = false;
        for (int i = 0; i < cfg.computers.length(); i++) {
            JSONObject ex = cfg.computers.optJSONObject(i);
            if (ex != null && info.id().equals(ex.optString("id"))) {
                arr.put(o); replaced = true;
            } else if (ex != null) arr.put(ex);
        }
        if (!replaced) arr.put(o);
        cfg.computers = arr;
        cfg.save();
        return o;
    }

    public static void removePc(Config cfg, String pcId) {
        JSONArray arr = new JSONArray();
        for (int i = 0; i < cfg.computers.length(); i++) {
            JSONObject o = cfg.computers.optJSONObject(i);
            if (o != null && !pcId.equals(o.optString("id"))) arr.put(o);
        }
        cfg.computers = arr;
        // 同步移除属于这台电脑并已加入议员/自定义模型的项
        JSONArray keepCustoms = new JSONArray();
        List<String> removeMemberKeys = new ArrayList<String>();
        for (int i = 0; i < cfg.customs.length(); i++) {
            JSONObject c = cfg.customs.optJSONObject(i);
            if (c != null && pcId.equals(c.optString("pcId"))) {
                removeMemberKeys.add("custom:" + c.optString("id"));
            } else if (c != null) {
                keepCustoms.put(c);
            }
        }
        cfg.customs = keepCustoms;
        for (String k : removeMemberKeys) cfg.removeMember(k);
        cfg.save();
    }

    private static final String[] PC_COLORS = {"#06B6D4", "#10B981", "#6366F1", "#EC4899", "#14B8A6", "#3B82F6", "#A855F7"};

    public static String colorForPc(String pcId) {
        int h = pcId == null ? 0 : Math.abs(pcId.hashCode());
        return PC_COLORS[h % PC_COLORS.length];
    }

    /** 把电脑上的若干模型注册到自定义模型列表（幂等：同一台电脑同一模型重复同步不会重复建项）。 */
    public static int importModels(Config cfg, JSONObject pcObj, List<String> modelNames, boolean joinMembers) {
        int count = 0;
        String pcId = pcObj.optString("id");
        String pcName = pcObj.optString("name", "电脑");
        String kind = pcObj.optString("kind", "ollama");
        String origin = "http://" + pcObj.optString("host") + ":" + pcObj.optInt("port");
        String key = pcObj.optString("key", "");
        for (String m : modelNames) {
            if (m == null || m.trim().isEmpty()) continue;
            m = m.trim();
            String cid = customIdFor(pcId, m);
            // 查找是否已存在
            JSONObject exist = cfg.customById(cid);
            JSONObject o = exist != null ? exist : new JSONObject();
            try {
                o.put("id", cid);
                o.put("pcId", pcId);
                // 显示名 = 电脑昵称 + 模型短名，避免多张卡全叫同一个名字
                String shortM = shortModelName(m);
                o.put("name", pcName + " · " + shortM);
                o.put("protocol", "openai");
                o.put("endpoint", origin + "/v1");
                o.put("model", m);
                o.put("key", key);
                o.put("headers", "");
            } catch (Exception ignored) { }
            cfg.upsertCustom(o);
            if (joinMembers) cfg.addMember("custom:" + cid);
            count++;
        }
        cfg.save();
        return count;
    }

    public static String shortModelName(String m) {
        String s = m;
        int slash = s.lastIndexOf('/');
        if (slash >= 0 && slash < s.length() - 1) s = s.substring(slash + 1);
        int colon = s.indexOf(':');
        String tag = colon >= 0 ? s.substring(colon) : "";
        String base = colon >= 0 ? s.substring(0, colon) : s;
        if (base.length() > 14) base = base.substring(0, 14);
        return base + (tag.length() <= 10 ? tag : "");
    }

    public static String customIdFor(String pcId, String model) {
        return "pc_" + pcId.hashCode() + "_" + Integer.toHexString(model.hashCode());
    }

    public static String shortModelMark(String m) {
        String s = shortModelName(m);
        if (s.isEmpty()) return "电";
        char c = s.charAt(0);
        return Character.isLetter(c) ? String.valueOf(Character.toUpperCase(c)) : "电";
    }
}
