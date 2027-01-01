package com.aicouncil.hall;

import android.content.Context;
import android.os.Handler;

import com.aicouncil.hall.apk.LocalApkBuilder;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** 实时会议群聊引擎：模型拉进群像群友一样聊天，群主随时插话/催促，文件与 APK 直接产到本机工程。 */
public class MeetingEngine {

    public interface Listener {
        void onMsgAdded(ChatMsg m);
        void onMsgUpdated(ChatMsg m);
        void onGroupChanged();
        void onBusyChanged();
    }

    public static class ChatMsg {
        public final String type;      // user | model | system | files | apk
        public final String projectId;
        public String senderKey = "", name = "", model = "", color = "#5B7CFF";
        public String text = "", sub = "", path = "";
        public String contextOverride = null; // 喂给后续模型的精简上下文（不含大段代码）
        public String statusKey = "";  // apk 卡片状态: building / ok / error
        public volatile boolean streaming = false, error = false;
        public final long time = System.currentTimeMillis();

        public ChatMsg(String type, String projectId) {
            this.type = type;
            this.projectId = projectId;
        }
    }

    private static class ReqResult {
        boolean ok, aborted;
        String error = "";
    }

    public final Context appCtx;
    public final Handler ui;
    public Config cfg;
    public final FileStore store;

    public final Object lock = new Object();
    public final List<ChatMsg> items = new ArrayList<ChatMsg>();
    public final List<Member> members = new ArrayList<Member>();
    public String projectId = "", topic = "", hostKey = "";
    public volatile String extraMaterialContext = "";

    private final ExecutorService pool = Executors.newFixedThreadPool(2);
    private final Set<AiClient.Handle> handles = Collections.newSetFromMap(new ConcurrentHashMap<AiClient.Handle, Boolean>());
    private final AtomicInteger activeJobs = new AtomicInteger(0);
    private volatile int epoch = 1;
    public volatile Listener listener;

    public MeetingEngine(Context ctx, Handler ui, Config cfg, FileStore store) {
        this.appCtx = ctx.getApplicationContext();
        this.ui = ui;
        this.cfg = cfg;
        this.store = store;
    }

    public boolean isRunning() { return activeJobs.get() > 0; }

    // ================= 群成员与会议生命周期 =================

    public void startMeeting(String topicText, List<Member> picked, String preferredHostKey) {
        List<Member> clean = new ArrayList<Member>();
        Set<String> seen = new LinkedHashSet<String>();
        if (picked != null) {
            for (Member m : picked) if (m != null && seen.add(m.key)) clean.add(m);
        }
        String pid = store.createProject("会议群聊 · " + shortTitle(topicText), topicText == null ? "" : topicText.trim());
        synchronized (lock) {
            abortLocked();
            epoch++;
            activeJobs.set(0);
            items.clear();
            members.clear();
            members.addAll(clean);
            projectId = pid;
            topic = topicText == null ? "" : topicText.trim();
            hostKey = preferredHostKey != null && seen.contains(preferredHostKey) ? preferredHostKey : (clean.isEmpty() ? "" : clean.get(0).key);
        }
        if (members.isEmpty()) {
            addSystem("已进入空会议室：点右上角「拉人」，点选需要的模型拉进群里开会");
        } else {
            addSystem("你拉 " + memberNames(clean) + " 进入了群聊（共 " + clean.size() + " 人）");
            if (topic.length() > 0) {
                List<String> allKeys = new ArrayList<String>();
                for (Member m : clean) allKeys.add(m.key);
                userSend(topic, allKeys, "你是第一次发言，请结合议题简短开场给出你的初步思路（150~250字），像群聊发言一样自然，不要长篇大论。", false, false);
            } else {
                addSystem("人齐啦！在下方输入你的需求、问题，或者点「催进度」让他们先动起来～");
            }
        }
        notifyGroup();
        notifyBusy();
    }

    public void syncMembers(java.util.Collection<String> selectedKeys) {
        Set<String> want = new LinkedHashSet<String>(selectedKeys);
        List<String> addedNames = new ArrayList<String>();
        List<String> removedNames = new ArrayList<String>();
        boolean hadMembers;
        synchronized (lock) {
            hadMembers = !members.isEmpty();
            for (int i = members.size() - 1; i >= 0; i--) {
                Member m = members.get(i);
                if (!want.contains(m.key)) {
                    removedNames.add(m.name);
                    members.remove(i);
                    if (m.key.equals(hostKey)) hostKey = members.isEmpty() ? "" : members.get(0).key;
                }
            }
            Set<String> curKeys = new LinkedHashSet<String>();
            for (Member m : members) curKeys.add(m.key);
            for (String k : want) {
                if (!curKeys.contains(k)) {
                    Member m = cfg.resolve(k);
                    if (m != null) { members.add(m); addedNames.add(m.name); }
                }
            }
            if ((hostKey == null || hostKey.isEmpty()) && !members.isEmpty()) hostKey = members.get(0).key;
        }
        if (!removedNames.isEmpty()) addSystem("你将 " + joinStr(removedNames, "、") + " 移出了群聊");
        if (!addedNames.isEmpty()) addSystem("你拉 " + joinStr(addedNames, "、") + " 加入了群聊");
        if (!hadMembers && !members.isEmpty()) addSystem("人齐啦！在下方说出需求，或点「催进度」让他们开始干活～");
        notifyGroup();
    }

    public void setHost(String key) {
        synchronized (lock) {
            for (Member m : members) if (m.key.equals(key)) hostKey = key;
        }
        notifyGroup();
    }

    public String hostName() {
        synchronized (lock) {
            for (Member m : members) if (m.key.equals(hostKey)) return m.name;
            return members.isEmpty() ? "" : members.get(0).name;
        }
    }

    public List<Member> groupMembers() {
        synchronized (lock) { return new ArrayList<Member>(members); }
    }

    public void abort() {
        synchronized (lock) { abortLocked(); }
        for (ChatMsg c : snapshotItems()) {
            if (c.streaming) {
                c.streaming = false;
                if (c.text.trim().isEmpty()) c.text = "（已手动打断）";
                notifyUpdated(c);
            }
        }
        notifyBusy();
    }

    private void abortLocked() {
        epoch++;
        for (AiClient.Handle h : new ArrayList<AiClient.Handle>(handles)) {
            try { h.abort(); } catch (Exception ignored) { }
        }
        handles.clear();
        activeJobs.set(0);
        for (ChatMsg c : items) c.streaming = false;
    }

    // ================= 群主发话 / 催促 / 催做 APK =================

    /** targetKeys: null 或空列表 = 默认叫主持人；含 "ALL" = 全员回复；否则点名回复。 */
    public void userSend(String text, List<String> targetKeys, String directive, boolean autoBuildApk, boolean skipBubble) {
        if (text == null || text.trim().isEmpty()) return;
        String cleanText = text.trim();
        if (!skipBubble) addChatText("user", cleanText, "群主");
        if (WebMaterialHub.isAutoSearch(appCtx) && cleanText.length() >= 6) {
            String qKey = cleanText.length() > 40 ? cleanText.substring(0, 40) : cleanText;
            String cached = WebMaterialHub.peekCachedDigest(qKey);
            if (cached != null) extraMaterialContext = cached;
            else WebMaterialHub.prefetchAsync(appCtx, qKey);
        }

        List<Member> targets = resolveTargets(targetKeys);
        if (targets.isEmpty()) {
            addSystem("群里还没有模型成员，点右上角「拉人」先把需要的模型拉进来吧");
            return;
        }
        final int myEpoch;
        final List<JSONArray> ctxs = new ArrayList<JSONArray>();
        synchronized (lock) {
            myEpoch = epoch;
            for (Member m : targets) ctxs.add(buildRequestMessagesLocked(m, directive));
        }

        if (autoBuildApk) {
            // 打包任务：等本批回复全部结束后再统一编译一次，避免并发编译冲突
            activeJobs.incrementAndGet();
            notifyBusy();
            pool.execute(new Runnable() {
                @Override public void run() {
                    try {
                        List<Thread> ts = new ArrayList<Thread>();
                        final AtomicInteger done = new AtomicInteger(0);
                        final CountDownLatch latch = new CountDownLatch(targets.size());
                        int threads = Math.min(2, targets.size());
                        final java.util.concurrent.atomic.AtomicInteger nextIdx = new AtomicInteger(0);
                        for (int i = 0; i < threads; i++) {
                            Thread t = new Thread(new Runnable() {
                                @Override public void run() {
                                    while (true) {
                                        int idx = nextIdx.getAndIncrement();
                                        if (idx >= targets.size()) break;
                                        Member m = targets.get(idx);
                                        JSONArray req = null;
                                        synchronized (lock) { req = buildRequestMessagesLocked(m, directive); }
                                        runReply(m, req, directive, myEpoch);
                                        latch.countDown();
                                    }
                                }
                            });
                            t.setDaemon(true);
                            ts.add(t);
                            t.start();
                        }
                        try { latch.await(360, TimeUnit.SECONDS); } catch (Exception ignored) { }
                        for (Thread t : ts) { try { t.join(1000); } catch (Exception ignored) { } }
                        if (myEpoch == epoch) buildApkFlow(targets.get(0), myEpoch);
                    } finally {
                        activeJobs.decrementAndGet();
                        notifyBusy();
                    }
                }
            });
        } else {
            for (int i = 0; i < targets.size(); i++) {
                final Member m = targets.get(i);
                final JSONArray req = ctxs.get(i);
                activeJobs.incrementAndGet();
                pool.execute(new Runnable() {
                    @Override public void run() {
                        try { runReply(m, req, directive, myEpoch); }
                        finally {
                            activeJobs.decrementAndGet();
                            notifyBusy();
                        }
                    }
                });
            }
            notifyBusy();
        }
    }

    private List<Member> resolveTargets(List<String> keys) {
        List<Member> out = new ArrayList<Member>();
        synchronized (lock) {
            if (members.isEmpty()) return out;
            if (keys != null && keys.contains("ALL")) return new ArrayList<Member>(members);
            if (keys == null || keys.isEmpty()) {
                Member host = null;
                for (Member m : members) if (m.key.equals(hostKey)) host = m;
                out.add(host != null ? host : members.get(0));
                return out;
            }
            Set<String> ks = new LinkedHashSet<String>(keys);
            for (Member m : members) if (ks.contains(m.key)) out.add(m);
            if (out.isEmpty()) out.add(members.get(0));
        }
        return out;
    }

    // ================= 单条模型发言（流式 + 参数兼容 + 文件落盘） =================

    private void runReply(final Member m, final JSONArray reqMessages, final String directive, final int myEpoch) {
        if (myEpoch != epoch) return;
        final ChatMsg bubble = new ChatMsg("model", projectId);
        bubble.senderKey = m.key;
        bubble.name = m.name;
        bubble.model = m.model;
        bubble.color = m.color;
        bubble.text = "";
        bubble.streaming = true;

        final List<ChatMsg> initialSnap = snapshotItems();
        // 判断是群聊常规回复还是带强指令任务（用静默完整输出减少群聊刷屏感）
        final boolean fileTask = directive != null && directive.length() > 40;
        final ChatMsg visibleBubble;
        if (fileTask) {
            // 文件任务也展示一个精简实时气泡（显示前 1200 字摘要），完成后自动精简
            visibleBubble = bubble;
        } else {
            visibleBubble = bubble;
        }
        synchronized (lock) { items.add(visibleBubble); }
        notifyAdded(visibleBubble);

        final int maxTok = fileTask ? 8192 : (cfg.maxTokens > 0 ? Math.min(cfg.maxTokens, 8192) : 2048);
        ReqResult lastRes = null;
        boolean dropTemp = false, swapMaxTokens = false, noStream = false, netRetried = false;

        for (int attempt = 0; attempt < 6; attempt++) {
            if (myEpoch != epoch) {
                bubble.streaming = false;
                if (bubble.text.trim().isEmpty()) bubble.text = "（已停止）";
                notifyUpdated(bubble);
                return;
            }
            JSONObject body = buildBody(m, reqMessages, maxTok, dropTemp, swapMaxTokens, noStream);
            bubble.streaming = true;
            bubble.text = "";
            notifyUpdated(bubble);
            ReqResult r = httpOnce(m, body, bubble, myEpoch);
            lastRes = r;
            if (r.ok || r.aborted || myEpoch != epoch) break;
            String err = r.error == null ? "" : r.error;
            String low = err.toLowerCase(Locale.ROOT);
            if (!dropTemp && (low.contains("temperature") || low.contains("unsupported") || low.contains("invalid"))) {
                dropTemp = true; continue;
            }
            if (!swapMaxTokens && (low.contains("max_tokens") || low.contains("max_completion_tokens") || low.contains("token"))) {
                swapMaxTokens = true; continue;
            }
            if (!noStream && low.contains("stream")) { noStream = true; continue; }
            if (!netRetried && (low.contains("timeout") || low.contains("socket") || low.contains("reset") || err.startsWith("HTTP 429") || err.startsWith("HTTP 500") || err.startsWith("HTTP 502") || err.startsWith("HTTP 503"))) {
                netRetried = true;
                try { Thread.sleep(1200); } catch (Exception ignored) { }
                continue;
            }
            break;
        }

        bubble.streaming = false;
        if (lastRes != null && lastRes.ok && (myEpoch == epoch)) {
            String raw = bubble.text == null ? "" : bubble.text;
            List<String[]> files = CouncilEngine.parseFileBlocks(raw);
            List<String> saved = new ArrayList<String>();
            StringBuilder prose = new StringBuilder();
            // 用第一个文件标记前的文本当群聊口头说明
            String lowRaw = raw.toLowerCase(Locale.ROOT);
            int firstFileIdx = lowRaw.indexOf("@@file");
            if (firstFileIdx < 0) firstFileIdx = lowRaw.indexOf("@@ file");
            if (firstFileIdx > 0) prose.append(raw.substring(0, firstFileIdx));

            for (String[] f : files) {
                try {
                    String p = FileStore.sanitize(f[0]);
                    if (p.isEmpty()) continue;
                    if ("apk.json".equalsIgnoreCase(p) || p.toLowerCase(Locale.ROOT).endsWith("/apk.json")) {
                        p = "apk.json";
                        if (!f[1].trim().startsWith("{")) continue;
                    }
                    store.saveFile(projectId, p, f[1]);
                    if (!saved.contains(p)) saved.add(p);
                } catch (Exception ignored) { }
            }
            if (!saved.isEmpty()) {
                String shortProse = prose.toString().trim();
                if (shortProse.length() > 260) shortProse = shortProse.substring(0, 260) + "…";
                bubble.text = (shortProse.isEmpty() ? "" : shortProse + "\n\n") + "📎 已写好 " + saved.size() + " 个文件（点下方文件卡片查看）";
                bubble.contextOverride = (prose.toString().trim().length() > 500 ? prose.toString().trim().substring(0, 500) + "…" : prose.toString().trim())
                        + "\n（该成员已在工程中写入以下文件：" + joinStr(saved, "、") + "）";
                final ChatMsg fc = new ChatMsg("files", projectId);
                fc.name = m.name;
                fc.color = m.color;
                fc.text = saved.size() <= 4 ? joinStr(saved, "\n") : joinStr(saved.subList(0, 4), "\n") + "\n… 等共 " + saved.size() + " 个文件";
                fc.sub = "查看文件 / 打包导出";
                synchronized (lock) { items.add(fc); }
                notifyAdded(fc);
            } else {
                bubble.text = raw.trim();
            }
            saveTranscriptMd();
        } else if (myEpoch != epoch) {
            if (bubble.text.trim().isEmpty()) bubble.text = "（已停止）";
        } else {
            bubble.error = true;
            String msg = lastRes != null && lastRes.error != null ? lastRes.error : "请求失败";
            bubble.text = (bubble.text == null || bubble.text.trim().isEmpty() ? "" : bubble.text.trim() + "\n\n") + "⚠️ 出错：" + msg;
            bubble.sub = msg;
        }
        notifyUpdated(bubble);
    }

    private ReqResult httpOnce(Member m, JSONObject body, final ChatMsg bubble, final int myEpoch) {
        final ReqResult res = new ReqResult();
        final CountDownLatch latch = new CountDownLatch(1);
        final long[] lastPost = {0L};
        final Map<String, String> headers = buildHeaders(m);
        final AiClient.Handle h = AiClient.start(m.endpoint, headers, body, m.protocol, new AiClient.Callback() {
            @Override public void onDelta(String full) {
                if (myEpoch != epoch) return;
                bubble.text = full == null ? "" : full;
                long now = System.currentTimeMillis();
                if (now - lastPost[0] >= 85) { lastPost[0] = now; notifyUpdated(bubble); }
            }
            @Override public void onThink(String ft) { }
            @Override public void onDone(String full, String think, String finish) {
                if (myEpoch != epoch) { res.aborted = true; latch.countDown(); return; }
                if (full != null) bubble.text = full;
                res.ok = true;
                latch.countDown();
            }
            @Override public void onError(String message, boolean ab) {
                res.aborted = ab || myEpoch != epoch;
                res.error = message;
                latch.countDown();
            }
        });
        handles.add(h);
        try { latch.await(360, TimeUnit.SECONDS); } catch (InterruptedException ignored) { }
        handles.remove(h);
        if (!res.ok && res.error == null && !res.aborted) { res.error = "请求超时，请重试或换个模型"; try { h.abort(); } catch (Exception ignored) { } }
        return res;
    }

    private JSONObject buildBody(Member m, JSONArray messages, int maxTok, boolean dropTemp, boolean swapMax, boolean noStream) {
        JSONObject body = new JSONObject();
        try {
            body.put("model", m.model);
            body.put("stream", !noStream);
            if ("anthropic".equals(m.protocol)) {
                StringBuilder sys = new StringBuilder();
                JSONArray msgs = new JSONArray();
                for (int i = 0; i < messages.length(); i++) {
                    JSONObject mo = messages.optJSONObject(i);
                    if (mo == null) continue;
                    String role = mo.optString("role", "user");
                    String content = mo.optString("content", "");
                    if ("system".equals(role)) {
                        if (sys.length() > 0) sys.append("\n\n");
                        sys.append(content);
                    } else {
                        if (!"user".equals(role) && !"assistant".equals(role)) role = "user";
                        if (msgs.length() > 0) {
                            JSONObject last = msgs.optJSONObject(msgs.length() - 1);
                            if (last != null && role.equals(last.optString("role"))) {
                                last.put("content", last.optString("content") + "\n\n" + content);
                                continue;
                            }
                        }
                        JSONObject x = new JSONObject();
                        x.put("role", role); x.put("content", content);
                        msgs.put(x);
                    }
                }
                body.put("system", sys.toString());
                body.put("messages", msgs);
                body.put("max_tokens", maxTok);
                if (!dropTemp) body.put("temperature", cfg.temperature);
            } else {
                body.put("messages", messages);
                body.put(swapMax ? "max_completion_tokens" : "max_tokens", maxTok);
                if (!dropTemp) body.put("temperature", cfg.temperature);
            }
        } catch (Exception ignored) { }
        return body;
    }

    private Map<String, String> buildHeaders(Member m) {
        Map<String, String> h = new HashMap<String, String>();
        String key = m.apiKey == null ? "" : m.apiKey.trim();
        if ("anthropic".equals(m.protocol)) {
            if (!key.isEmpty()) h.put("x-api-key", key);
            h.put("anthropic-version", "2023-06-01");
        } else if (!key.isEmpty()) {
            h.put("Authorization", "Bearer " + key);
        }
        if (m.extraHeadersJson != null && m.extraHeadersJson.trim().startsWith("{")) {
            try {
                JSONObject eh = new JSONObject(m.extraHeadersJson.trim());
                JSONArray names = eh.names();
                if (names != null) for (int i = 0; i < names.length(); i++) {
                    String n = names.optString(i);
                    h.put(n, eh.optString(n));
                }
            } catch (Exception ignored) { }
        }
        return h;
    }

    // ================= 上下文构建（群聊语气 + 严格角色交替合并） =================

    private JSONArray buildRequestMessagesLocked(Member self, String directive) {
        List<String[]> turns = new ArrayList<String[]>(); // {role, content}
        int start = Math.max(0, items.size() - 26);
        for (int i = start; i < items.size(); i++) {
            ChatMsg c = items.get(i);
            if (c.type.equals("user")) {
                turns.add(new String[]{"user", "【群主（真人用户）】：" + c.text});
            } else if (c.type.equals("model") && c.text != null && !c.text.trim().isEmpty() && !c.text.startsWith("⚠️")) {
                String body = c.contextOverride != null ? c.contextOverride : c.text;
                if (body.length() > 2200) body = body.substring(0, 2200) + "…";
                if (c.senderKey.equals(self.key)) {
                    turns.add(new String[]{"assistant", body});
                } else {
                    turns.add(new String[]{"user", "【群成员 " + c.name + "】：" + body});
                }
            }
        }
        // 合并相邻同 role，保证 OpenAI / Anthropic 交替规则不报错
        List<String[]> merged = new ArrayList<String[]>();
        for (String[] t : turns) {
            if (!merged.isEmpty() && merged.get(merged.size() - 1)[0].equals(t[0])) {
                merged.get(merged.size() - 1)[1] += "\n\n" + t[1];
            } else {
                merged.add(new String[]{t[0], t[1]});
            }
        }
        if (merged.isEmpty() || !merged.get(0)[0].equals("user")) merged.add(0, new String[]{"user", "（群聊开始，请结合以下记录参与讨论）"});
        if (!merged.get(merged.size() - 1)[0].equals("user")) merged.add(new String[]{"user", "请回应群主最新的指令。"});
        if (directive != null && !directive.trim().isEmpty()) {
            merged.add(new String[]{"user", "【群主刚刚下达的明确任务指令，优先执行】\n" + directive.trim()});
        }

        JSONArray out = new JSONArray();
        out.put(msg("system", groupSysPrompt(self) + (extraMaterialContext.isEmpty() ? "" : "\n\n" + extraMaterialContext)));
        for (String[] m : merged) out.put(msg(m[0], m[1]));
        return out;
    }

    private String groupSysPrompt(Member self) {
        String hostName = hostName();
        StringBuilder sb = new StringBuilder();
        sb.append("你正在一个像微信群一样的实时会议群聊里发言，群里有真人群主（用户）和多个 AI 模型成员。\n");
        sb.append("你的身份：名字「").append(self.name).append("」，模型 ").append(self.model);
        if (self.key.equals(hostKey)) sb.append("，你是本群的主持人和群主点名的主力协作者");
        sb.append("。\n群主题：").append(topic.isEmpty() ? "（自由讨论，听群主安排）" : topic).append("。\n");
        sb.append("群聊发言规则：\n");
        sb.append("1. 像群聊真人一样直接说话，简洁、有信息量，普通发言控制在 120~300 字以内，别写长篇公文或重复寒暄。\n");
        sb.append("2. 群主的指令优先级最高！如果群主催促（比如“快点”“别聊了直接干”），不要只道歉解释，立刻给出结果、推进分工或交付文件。\n");
        sb.append("3. 参考群里其他成员的观点补充或反驳，不要复述别人刚说过的话。你是「").append(self.name).append("」，不要冒充其他名字。\n");
        sb.append("4. 当需要交付代码、文档、配置等文件时（或群主明确要求写文件/做 APK 时），必须用下面的文件块格式完整输出文件内容（不要用 ``` 代码围栏包裹 @@file）：\n");
        sb.append("@@file: 相对路径/文件名\n文件完整内容\n@@end\n");
        sb.append("5. 当前群里的主持人是「").append(hostName).append("」，被点名的成员要及时回应群主。\n");
        return sb.toString();
    }

    public static String apkDirectiveText() {
        return "请现在立刻写出完整可编译的原生 Android 工程文件（不要再只讨论方案），严格用 @@file ... @@end 块输出，不要用 ``` 代码围栏：\n"
                + "1. @@file: apk.json （JSON 对象，含 \"appName\": 中文应用名, \"packageName\": \"com.example.xxx\" 小写包名, \"mainActivity\": \"MainActivity\", \"theme\": \"dark\" 或 \"light\", \"permissions\": [\"android.permission.INTERNET\"] 等必需权限数组）\n"
                + "2. @@file: src/<包路径>/MainActivity.java （Activity 必须 extends android.app.Activity；严禁 AppCompatActivity / androidx / WebView / R.* / setContentView(R.layout...) / Kotlin；界面全部用 Java 代码 new LinearLayout/TextView/EditText/Button/ScrollView 搭建，监听用匿名内部类 new View.OnClickListener(){...}，使用 Java 7/8 兼容语法，不要用 lambda）。可再加 1~2 个同包辅助 .java 文件。\n"
                + "每个文件必须写完整源码，不要省略，不要只给代码片段。";
    }

    // ================= 本机 APK 编译与自动修复流程 =================

    private void buildApkFlow(Member coder, int myEpoch) {
        File projDir;
        try { projDir = store.projectDir(projectId); } catch (Exception e) { return; }
        final ChatMsg card = new ChatMsg("apk", projectId);
        card.name = "原生 APK 工厂";
        card.statusKey = "building";
        card.text = "正在本机编译原生 APK";
        card.sub = "检查工程里的 Java 源码…";
        synchronized (lock) { items.add(card); }
        notifyAdded(card);

        if (!hasJavaSources(projDir)) {
            card.text = "源码还没写齐，正在让模型补全工程…";
            card.sub = coder.name + " 正在编写 .java 与 apk.json…";
            notifyUpdated(card);
            String fixPrompt = apkDirectiveText();
            // 用同一 coder 再写一轮完整文件
            JSONObject mObj = null;
            JSONArray msgs = buildRequestMessagesLocked(coder, fixPrompt);
            ChatMsg tmp = new ChatMsg("model", projectId);
            tmp.name = coder.name; tmp.model = coder.model; tmp.color = coder.color;
            tmp.text = "（正在编写 APK 工程源码…）";
            tmp.contextOverride = "";
            // 不显示中间冗长代码气泡，直接用独立内部气泡完成并保存文件
            final long[] lastP = {0L};
            final String raw = callSyncText(coder, msgs, 8192, myEpoch);
            if (raw != null) {
                int n = saveFilesFromText(raw);
                card.sub = "已补写 " + n + " 个工程文件，准备编译…";
                notifyUpdated(card);
            }
        }

        String lastErr = null;
        for (int attempt = 1; attempt <= 2; attempt++) {
            if (myEpoch != epoch) return;
            card.statusKey = "building";
            card.text = attempt == 1 ? "正在本机编译原生 APK" : "正在第 2 次尝试编译原生 APK";
            card.sub = "初始化本地编译链…";
            notifyUpdated(card);
            try {
                LocalApkBuilder.Result r = LocalApkBuilder.build(appCtx, projDir, new LocalApkBuilder.Progress() {
                    @Override public void onStep(final String step) {
                        card.sub = step;
                        ui.post(new Runnable() { @Override public void run() { notifyUpdated(card); } });
                    }
                });
                card.statusKey = "ok";
                card.text = "🎉 原生 APK 打包成功！";
                card.sub = r.appName + " · " + FileStore.humanSize(r.size) + " · 点击「安装 APK」";
                try { card.path = projDir.toURI().relativize(r.apkFile.toURI()).getPath(); } catch (Exception e) { card.path = r.apkFile.getName(); }
                notifyUpdated(card);
                addSystem("原生 APK 已经做好了！点上面的卡片「安装 APK」就能装到手机上测试。");
                saveTranscriptMd();
                return;
            } catch (Throwable t) {
                lastErr = String.valueOf(t.getMessage() == null ? t.toString() : t.getMessage());
                try { store.saveFile(projectId, "APK编译日志.txt", lastErr + "\n\n（第 " + attempt + " 次编译记录）"); } catch (Exception ignored) { }
            }
            if (attempt == 1 && myEpoch == epoch) {
                card.text = "编译报错，正在让 AI 自动修复代码";
                card.sub = "把编译器报错反馈给 " + coder.name + "…";
                notifyUpdated(card);
                String fixDirective = "刚才在本机编译原生 APK 时失败了。编译器报错如下：\n```\n" + lastErr + "\n```\n"
                        + existingJavaSummary(projDir)
                        + "\n请针对报错修正代码（去掉 R 引用/XML/AppCompat/WebView、修正 import 和拼写、补全缺少的类或方法、检查 apk.json 的 packageName 与类包名一致），并把修正后的所有需要改动的 .java 和 apk.json 用 @@file: 路径 ... @@end 重新完整写出。";
                String fixed = callSyncText(coder, buildRequestMessagesLocked(coder, fixDirective), 8192, myEpoch);
                if (fixed != null) saveFilesFromText(fixed);
            }
        }
        card.statusKey = "error";
        card.text = "APK 自动编译两次未通过";
        card.sub = "已生成「APK编译日志.txt」，可再点「马上做 APK」让模型继续修";
        notifyUpdated(card);
    }

    private String callSyncText(Member m, JSONArray reqMessages, int maxTokens, final int myEpoch) {
        JSONObject body = new JSONObject();
        try {
            body.put("model", m.model);
            body.put("stream", false);
            body.put("messages", reqMessages);
            body.put("max_tokens", maxTokens);
            body.put("temperature", 0.3);
        } catch (Exception e) { return null; }
        if ("anthropic".equals(m.protocol)) {
            try {
                body.put("stream", true);
                // 复用流式内部聚合，不展示气泡
            } catch (Exception ignored) { }
        }
        final ReqResult res = new ReqResult();
        final StringBuilder full = new StringBuilder();
        final CountDownLatch latch = new CountDownLatch(1);
        final AiClient.Handle h = AiClient.start(m.endpoint, buildHeaders(m), body, m.protocol, new AiClient.Callback() {
            @Override public void onDelta(String f) { }
            @Override public void onThink(String t) { }
            @Override public void onDone(String f, String t, String fin) {
                res.ok = true;
                synchronized (full) { full.setLength(0); if (f != null) full.append(f); }
                latch.countDown();
            }
            @Override public void onError(String message, boolean ab) {
                res.error = message; res.aborted = ab; latch.countDown();
            }
        });
        handles.add(h);
        try { latch.await(240, TimeUnit.SECONDS); } catch (Exception ignored) { }
        handles.remove(h);
        synchronized (full) { return res.ok && myEpoch == epoch ? full.toString() : null; }
    }

    private int saveFilesFromText(String raw) {
        List<String[]> files = CouncilEngine.parseFileBlocks(raw);
        int n = 0;
        for (String[] f : files) {
            try {
                String p = FileStore.sanitize(f[0]);
                if (p.isEmpty()) continue;
                if ("apk.json".equalsIgnoreCase(p) || p.toLowerCase(Locale.ROOT).endsWith("/apk.json")) {
                    p = "apk.json";
                    if (!f[1].trim().startsWith("{")) continue;
                }
                store.saveFile(projectId, p, f[1]);
                n++;
            } catch (Exception ignored) { }
        }
        saveTranscriptMd();
        return n;
    }

    private static String existingJavaSummary(File dir) {
        StringBuilder sb = new StringBuilder("\n【当前工程内已有文件】\n");
        List<File> files = new ArrayList<File>();
        collectFiles(dir, files, 60);
        for (File f : files) {
            String rel = dir.toURI().relativize(f.toURI()).getPath();
            if (rel.startsWith(".")) continue;
            try {
                String txt = FileStore.readText(f);
                sb.append("@@file: ").append(rel).append("\n").append(txt.length() > 2500 ? txt.substring(0, 2500) + "\n...(截断)" : txt).append("\n@@end\n");
            } catch (Exception ignored) { }
        }
        return sb.toString();
    }

    private static void collectFiles(File dir, List<File> out, int max) {
        File[] fs = dir.listFiles();
        if (fs == null) return;
        for (File f : fs) {
            if (f.getName().startsWith(".") || f.getName().equals("meta.json")) continue;
            if (f.isDirectory()) collectFiles(f, out, max);
            else if (f.getName().endsWith(".java") || f.getName().equals("apk.json")) out.add(f);
            if (out.size() >= max) return;
        }
    }

    private static boolean hasJavaSources(File dir) {
        File[] fs = dir.listFiles();
        if (fs == null) return false;
        for (File f : fs) {
            if (f.getName().startsWith(".")) continue;
            if (f.isDirectory()) { if (hasJavaSources(f)) return true; }
            else if (f.getName().endsWith(".java")) return true;
        }
        return false;
    }

    // ================= 内部辅助 =================

    private void addSystem(String text) {
        ChatMsg c = new ChatMsg("system", projectId);
        c.text = text;
        synchronized (lock) { items.add(c); }
        notifyAdded(c);
    }

    private ChatMsg addChatText(String type, String text, String name) {
        ChatMsg c = new ChatMsg(type, projectId);
        c.text = text;
        c.name = name;
        synchronized (lock) { items.add(c); }
        notifyAdded(c);
        return c;
    }

    private List<ChatMsg> snapshotItems() {
        synchronized (lock) { return new ArrayList<ChatMsg>(items); }
    }

    private void saveTranscriptMd() {
        try {
            StringBuilder sb = new StringBuilder("# 会议群聊记录\n\n主题：").append(topic).append("\n\n");
            for (ChatMsg c : snapshotItems()) {
                if (c.type.equals("user")) sb.append("**群主**：").append(c.text).append("\n\n");
                else if (c.type.equals("model") && c.text != null) sb.append("**").append(c.name).append("（").append(c.model).append("）**：").append(c.contextOverride != null ? c.contextOverride : c.text).append("\n\n");
            }
            store.saveFile(projectId, "群聊记录.md", sb.toString());
        } catch (Exception ignored) { }
    }

    private static JSONObject msg(String role, String content) {
        JSONObject o = new JSONObject();
        try { o.put("role", role); o.put("content", content); } catch (Exception ignored) { }
        return o;
    }

    private static String shortTitle(String topic) {
        if (topic == null || topic.trim().isEmpty()) return "自由讨论";
        String s = topic.trim().replaceAll("\\s+", " ");
        return s.length() > 14 ? s.substring(0, 14) + "…" : s;
    }

    private static String memberNames(List<Member> list) {
        List<String> ns = new ArrayList<String>();
        for (int i = 0; i < list.size() && i < 5; i++) ns.add(list.get(i).name);
        String s = joinStr(ns, "、");
        if (list.size() > 5) s += " 等";
        return s;
    }

    private static String joinStr(List<String> list, String sep) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size(); i++) { if (i > 0) sb.append(sep); sb.append(list.get(i)); }
        return sb.toString();
    }

    private void notifyAdded(final ChatMsg c) { ui.post(new Runnable() { @Override public void run() { if (listener != null) listener.onMsgAdded(c); } }); }
    private void notifyUpdated(final ChatMsg c) { ui.post(new Runnable() { @Override public void run() { if (listener != null) listener.onMsgUpdated(c); } }); }
    private void notifyGroup() { ui.post(new Runnable() { @Override public void run() { if (listener != null) listener.onGroupChanged(); } }); }
    private void notifyBusy() { ui.post(new Runnable() { @Override public void run() { if (listener != null) listener.onBusyChanged(); } }); }
}
