package com.aicouncil.hall;

import android.os.Handler;
import android.content.Context;
import com.aicouncil.hall.apk.LocalApkBuilder;
import com.aicouncil.hall.plugin.Plugin;
import com.aicouncil.hall.plugin.PluginManager;
import com.aicouncil.hall.plugin.PdfReport;
import com.aicouncil.hall.plugin.ImageGen;
import com.aicouncil.hall.plugin.HtmlCard;
import com.aicouncil.hall.plugin.SpeechOut;
import java.io.File;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 议事引擎：多轮讨论 → 主持人总结并拆分文件任务 → 各议员分工产出文件（@@file ... @@end）。
 * 所有界面回调都在主线程触发。
 */
public class CouncilEngine {

    public static final int RUNNING = 0, DONE = 1, STOPPED = 2, FAILED = 3;
    public static final int SP_WAIT = 0, SP_STREAM = 1, SP_DONE = 2, SP_ERR = 3, SP_STOP = 4;
    public static final int BLK_STAGE = 0, BLK_SPEECH = 1, BLK_HOST = 2, BLK_PLAN = 3, BLK_FINAL = 4, BLK_ARTIFACT = 5;
    public static final int TK_WAIT = 0, TK_RUN = 1, TK_DONE = 2, TK_ERR = 3;

    public static class Speech {
        public Member m;
        public int round;
        public boolean isHost;
        public volatile String text = "";
        public volatile String think = "";
        public volatile int status = SP_WAIT;
        public volatile String error;
        public volatile String finish;
        public JSONArray messages;

        public Speech(Member m, int round, boolean isHost) {
            this.m = m; this.round = round; this.isHost = isHost;
        }
    }

    public static class Task {
        public String path;
        public String brief;
        public String byKey = "any";
        public Member worker;
        public volatile int status = TK_WAIT;
        public volatile String error;
        public volatile Speech speech;
        public final List<String> files = Collections.synchronizedList(new ArrayList<String>());
        public JSONArray messages;
    }

    public static class Block {
        public int kind;
        public String title, sub;
        public String projectId;
        public Speech speech;
        public String planProject, planSummary;
        public List<Task> tasks;
        public volatile String statusKey, path, detail;
    }

    public static class Session {
        String materialDigest = "";
        public String id, projectId, topic = "", extra = "";
        public int rounds = 2;
        public List<Member> members = new ArrayList<Member>();
        public Member host;
        public final List<Block> blocks = new ArrayList<Block>();
        public List<Task> tasks = new ArrayList<Task>();
        public List<Plugin> plugins = new ArrayList<Plugin>();
        public volatile int status = RUNNING;
        public long startedAt = System.currentTimeMillis();
    }

    public interface Listener {
        void onBlocksReset();
        void onBlockAdded(Block b);
        void onSpeechUpdated(Speech s);
        void onTasksUpdated(Block planBlock);
        void onStatusChanged();
        void onBlockUpdated(Block b);
    }

    private static class Plan {
        String project, summary;
        List<Task> tasks = new ArrayList<Task>();
    }

    private static class Result {
        boolean ok;
        String error;
        String finish;
        boolean aborted;
    }

    private final Handler ui;
    private final Config cfg;
    private final FileStore store;
    private final Context appCtx;
    private volatile Session session;
    private Listener listener;
    private volatile boolean aborted;
    private final List<AiClient.Handle> handles = Collections.synchronizedList(new ArrayList<AiClient.Handle>());

    public CouncilEngine(Context ctx, Handler ui, Config cfg, FileStore store) {
        this.appCtx = ctx == null ? null : ctx.getApplicationContext();
        this.ui = ui; this.cfg = cfg; this.store = store;
    }

    public void setListener(Listener l) { this.listener = l; }
    public Session session() { return session; }
    public boolean isRunning() { return session != null && session.status == RUNNING; }

    // ======================= 对外控制 =======================

    public void start(String topic, String extra, int rounds, List<Member> members, Member host) {
        start(topic, extra, rounds, members, host, null);
    }

    public void start(String topic, String extra, int rounds, List<Member> members, Member host, List<String> pluginIds) {
        if (isRunning()) return;
        aborted = false;
        Session s = new Session();
        s.topic = topic.trim();
        s.extra = extra == null ? "" : extra.trim();
        s.rounds = Math.max(1, Math.min(4, rounds));
        s.members = new ArrayList<Member>(members);
        s.host = host;
        try { s.plugins = new PluginManager(appCtx).forSession(pluginIds); } catch (Throwable ignored) { }
        s.id = "s" + System.currentTimeMillis();
        s.projectId = store.createProject(shortTitle(topic, 20), topic);
        session = s;
        notifyStatus();
        Thread t = new Thread(new Runnable() {
            @Override public void run() {
                try { runSession(s); } catch (Throwable e) { fail(s, "内部错误：" + e); }
            }
        }, "council-run");
        t.setDaemon(true);
        t.start();
    }

    public void abort() {
        Session s = session;
        if (s == null || s.status != RUNNING) return;
        aborted = true;
        AiClient.abortAll();
    }

    /** 重试某位议员的一轮发言。 */
    public void retrySpeech(final Speech sp) {
        if (isRunning() || sp == null || sp.messages == null) return;
        Thread t = new Thread(new Runnable() {
            @Override public void run() {
                aborted = false;
                runSpeechFull(sp, sp.messages, sp.isHost ? 0.5 : cfg.temperature);
                Session s = session;
                if (s != null && s.status != RUNNING) notifyStatus();
            }
        }, "council-retry");
        t.setDaemon(true);
        t.start();
    }

    /** 主持人失败后重试：重新总结，然后继续分工执行。 */
    public void retryHost() {
        final Session s = session;
        if (s == null || isRunning()) return;
        final Block hb = findBlock(s, BLK_HOST);
        if (hb == null || hb.speech == null) return;
        if (hb.speech.messages == null) hb.speech.messages = buildHostMessages(s);
        aborted = false;
        s.status = RUNNING;
        notifyStatus();
        Thread t = new Thread(new Runnable() {
            @Override public void run() {
                try {
                    runSpeechFull(hb.speech, hb.speech.messages, 0.5);
                    if (hb.speech.status == SP_STOP || aborted) { stopSession(s); return; }
                    if (hb.speech.status != SP_DONE) { fail(s, "主持人总结失败：" + hb.speech.error); return; }
                    afterHost(s, hb);
                    if (aborted) { stopSession(s); return; }
                    executeTasks(s);
                    if (!aborted) runPlugins(s);
                    if (aborted) { stopSession(s); return; }
                    finish(s);
                } catch (Throwable e) {
                    fail(s, "内部错误：" + e);
                }
            }
        }, "council-host-retry");
        t.setDaemon(true);
        t.start();
    }

    // ======================= 主流程 =======================

    private void runSession(Session s) {
        try {
            if (appCtx != null && WebMaterialHub.isAutoSearch(appCtx) && s.topic != null && s.topic.trim().length() >= 4) {
                s.materialDigest = WebMaterialHub.fetchDigestCachedSync(appCtx, s.topic.trim(), 8000);
            }
        } catch (Throwable ignored) { }
        // 1) 多轮讨论
        for (int r = 1; r <= s.rounds; r++) {
            if (aborted) { stopSession(s); return; }
            addStage(s, "第 " + r + " 轮 · " + roundName(r), roundSub(r, s));
            final List<Runnable> jobs = new ArrayList<Runnable>();
            final List<Speech> speeches = new ArrayList<Speech>();
            for (Member m : s.members) {
                Speech sp = new Speech(m, r, false);
                sp.messages = buildRoundMessages(s, m, r);
                Block b = new Block();
                b.kind = BLK_SPEECH;
                b.speech = sp;
                synchronized (s.blocks) { s.blocks.add(b); }
                notifyBlockAdded(b);
                speeches.add(sp);
                jobs.add(new Runnable() { @Override public void run() { runSpeechFull(sp, sp.messages, cfg.temperature); } });
            }
            runParallel(jobs, Math.max(1, Math.min(4, cfg.parallel)));
            if (aborted) { stopSession(s); return; }
            int ok = 0;
            String firstErr = null;
            for (Speech sp : speeches) {
                if (sp.status == SP_DONE) ok++;
                else if (firstErr == null) firstErr = sp.error;
            }
            if (ok == 0) {
                fail(s, "第 " + r + " 轮全员失败：" + (firstErr == null ? "没有可用的议员" : firstErr));
                return;
            }
        }

        // 2) 主持人总结与分工
        if (aborted) { stopSession(s); return; }
        addStage(s, "主持人总结与分工", "整合各方观点，输出最终方案，并把成果拆成文件任务");
        Speech hs = new Speech(s.host, s.rounds + 1, true);
        hs.messages = buildHostMessages(s);
        Block hb = new Block();
        hb.kind = BLK_HOST;
        hb.speech = hs;
        synchronized (s.blocks) { s.blocks.add(hb); }
        notifyBlockAdded(hb);
        runSpeechFull(hs, hs.messages, 0.5);
        if (aborted || hs.status == SP_STOP) { stopSession(s); return; }
        if (hs.status != SP_DONE) {
            fail(s, "主持人总结失败：" + (hs.error == null ? "未知错误" : hs.error) + "（可点击该条发言下的「重试」）");
            return;
        }
        afterHost(s, hb);
        if (aborted) { stopSession(s); return; }

        // 3) 分工执行
        executeTasks(s);
        if (aborted) { stopSession(s); return; }

        // 3.5) 插件后处理（生成 APK / PDF 等）
        runPlugins(s);
        if (aborted) { stopSession(s); return; }

        // 4) 完成
        finish(s);
    }

    private void afterHost(Session s, Block hb) {
        Speech hs = hb.speech;
        Plan plan = parsePlan(hs.text);
        if (plan == null && !aborted) {
            // 让主持人修正一次输出格式
            try {
                hs.messages.put(msg("assistant", hs.text));
                hs.messages.put(msg("user", "你上面的回复里没有可解析的 plan JSON。请只输出一个 ```plan 代码块，里面是合法 JSON（包含 project、summary、files 三个字段，files 是 {path, by, brief} 数组），不要输出任何其他文字、不要注释、不要用其他字段名。"));
            } catch (Exception ignored) { }
            String prevText = hs.text == null ? "" : hs.text;
            String prevThink = hs.think == null ? "" : hs.think;
            if (!prevText.endsWith("\n")) prevText += "\n";
            runSpeechFrom(hs, hs.messages, 0.3, prevText, prevThink);
            if (aborted) return;
            if (hs.status == SP_DONE) plan = parsePlan(hs.text);
        }
        if (plan == null) plan = fallbackPlan(s);
        s.tasks = new ArrayList<Task>(plan.tasks);
        assignWorkers(s, plan);
        try { store.updateMeta(s.projectId, "title", plan.project); } catch (Exception ignored) { }
        Block pb = new Block();
        pb.kind = BLK_PLAN;
        pb.planProject = plan.project;
        pb.planSummary = plan.summary == null ? "" : plan.summary;
        pb.tasks = s.tasks;
        synchronized (s.blocks) { s.blocks.add(pb); }
        notifyBlockAdded(pb);
    }

    private void executeTasks(Session s) {
        if (s.tasks.isEmpty() || aborted) return;
        Set<String> workers = new HashSet<String>();
        for (Task t : s.tasks) if (t.worker != null) workers.add(t.worker.key);
        addStage(s, "分工执行 · 产出文件", s.tasks.size() + " 个文件任务 · " + workers.size() + " 位议员分头完成");
        for (Task t : s.tasks) t.messages = buildTaskMessages(s, t);
        notifyTasks();
        final ExecutorService ex = Executors.newFixedThreadPool(2);
        final CountDownLatch latch = new CountDownLatch(s.tasks.size());
        for (final Task t : s.tasks) {
            ex.submit(new Runnable() {
                @Override public void run() {
                    try {
                        if (!aborted) runTask(s, t);
                    } catch (Throwable e) {
                        t.status = TK_ERR;
                        t.error = String.valueOf(e.getMessage());
                        notifyTasks();
                    } finally {
                        latch.countDown();
                    }
                }
            });
        }
        try { latch.await(60, TimeUnit.MINUTES); } catch (InterruptedException ignored) { }
        ex.shutdownNow();
    }

    private void runTask(Session s, Task t) {
        if (aborted) return;
        t.status = TK_RUN;
        t.error = null;
        notifyTasks();
        Speech sp = new Speech(t.worker, 0, false);
        t.speech = sp;
        runSpeechFull(sp, t.messages, cfg.temperature);
        if (aborted || sp.status == SP_STOP) { t.status = TK_WAIT; notifyTasks(); return; }
        if (sp.status != SP_DONE) { t.status = TK_ERR; t.error = sp.error == null ? "生成失败" : sp.error; notifyTasks(); return; }
        List<String[]> files = parseFileBlocks(sp.text);
        if (files.isEmpty()) {
            files = new ArrayList<String[]>();
            files.add(new String[]{t.path, stripOuterFence(sp.text)});
        }
        int saved = 0;
        for (String[] f : files) {
            String path = FileStore.sanitize(f[0]);
            if (path.trim().isEmpty()) continue;
            String content = f[1];
            if (content == null || content.trim().isEmpty()) continue;
            try {
                store.saveFile(s.projectId, path, content);
                synchronized (t.files) { if (!t.files.contains(path)) t.files.add(path); }
                saved++;
            } catch (Exception ignored) { }
        }
        if (saved == 0) { t.status = TK_ERR; t.error = "没有解析到可写入的文件内容"; }
        else t.status = TK_DONE;
        notifyTasks();
    }

    // ======================= 插件后处理 =======================

    private void runPlugins(Session s) {
        if (s.plugins == null || s.plugins.isEmpty() || aborted) return;
        if (hasPlugin(s, Plugin.TYPE_PDF)) {
            try {
                addStage(s, "插件执行 · PDF 报告", "正在把讨论成果排版导出为原生 PDF…");
                File out = new File(store.projectDir(s.projectId), "议事报告.pdf");
                List<String> secs = new ArrayList<String>();
                secs.add(hostDigest(s, 20000));
                secs.add("\n## 完整讨论与任务记录\n" + buildMemo(s));
                PdfReport.write(out, shortTitle(s.topic, 40), secs);
                addArtifact(s, "pdf", "PDF 报告已生成", "议事报告.pdf · " + FileStore.humanSize(out.length()) + " · 点击查看或分享", "议事报告.pdf");
            } catch (Throwable t) {
                addArtifact(s, "error", "PDF 导出失败", String.valueOf(t.getMessage()), "");
            }
        }
        if (hasPlugin(s, Plugin.TYPE_APK)) runApkBuildFlow(s);
        if (aborted) return;
        if (hasPlugin(s, Plugin.TYPE_HTML)) runHtmlCardPlugin(s);
        if (aborted) return;
        if (hasPlugin(s, Plugin.TYPE_IMAGE)) runImagePlugin(s);
        if (aborted) return;
        if (hasPlugin(s, Plugin.TYPE_TTS)) runTtsPlugin(s);
    }

    // ======================= 生成类插件：网页卡片 / AI 绘画 / 语音播报 =======================

    private static final Pattern IMG_LINE = Pattern.compile("^[@＠]{1,4}\\s*image\\s*[:：]\\s*(.+)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern TTS_LINE = Pattern.compile("^[@＠]{1,4}\\s*(?:speech|tts|voice|read)\\s*[:：]\\s*(.+)$", Pattern.CASE_INSENSITIVE);

    /** 从主持人文本里解析 @@@image / @@@speech 这类行指令 */
    private static List<String> parseDirectives(String text, Pattern pat, int max) {
        List<String> out = new ArrayList<String>();
        if (text == null) return out;
        for (String raw : text.replace("\r", "\n").split("\n")) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            Matcher m = pat.matcher(line);
            if (m.matches()) {
                String v = m.group(1).trim();
                if (v.length() > 1 && !out.contains(v)) out.add(v);
                if (out.size() >= max) break;
            }
        }
        return out;
    }

    /** 汇总"主持人可见的原始全文"（不截断指令行） */
    private String hostRawText(Session s) {
        Block hb = findBlock(s, BLK_HOST);
        if (hb != null && hb.speech != null && hb.speech.text != null) return hb.speech.text;
        return "";
    }

    private void runHtmlCardPlugin(Session s) {
        try {
            addStage(s, "插件执行 · 一页纸网页汇报", "正在把主持人总结排版成网页汇报卡片…");
            String digest = hostDigest(s, 30000);
            if (digest == null || digest.trim().isEmpty()) digest = buildMemo(s);
            String html = HtmlCard.build(shortTitle(s.topic, 40),
                    s.members.size() + " 位议员 · " + s.rounds + " 轮讨论 · " + new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA).format(new Date()),
                    digest, "智创聚核 · 多模型圆桌协作产出");
            store.saveFile(s.projectId, "汇报卡片.html", html);
            File f = new File(store.projectDir(s.projectId), "汇报卡片.html");
            addArtifact(s, "html", "网页汇报卡片已生成", "汇报卡片.html · " + FileStore.humanSize(f.length()) + " · 点击用浏览器打开", "汇报卡片.html");
        } catch (Throwable t) {
            addArtifact(s, "warn", "网页卡片未生成", shortTitle(String.valueOf(t.getMessage()), 80), "");
        }
    }

    private void runImagePlugin(Session s) {
        List<String> prompts = parseDirectives(hostRawText(s), IMG_LINE, 3);
        if (prompts.isEmpty()) return;
        addStage(s, "插件执行 · AI 绘画", "正在把主持人给出的画面描述一张张画出来…");
        final File projDir;
        try { projDir = store.projectDir(s.projectId); } catch (Exception e) { return; }
        File imgDir = new File(projDir, "images");
        if (!imgDir.exists()) imgDir.mkdirs();
        for (int i = 0; i < prompts.size(); i++) {
            if (aborted) return;
            final String p = prompts.get(i);
            Block ab = new Block();
            ab.kind = BLK_ARTIFACT; ab.projectId = s.projectId; ab.statusKey = "building";
            ab.title = "正在绘制第 " + (i + 1) + " 张图…";
            ab.sub = shortTitle(p, 36);
            synchronized (s.blocks) { s.blocks.add(ab); }
            notifyBlockAdded(ab);
            try {
                byte[] data = ImageGen.generate(p, 1024, 1024, System.currentTimeMillis() + i * 7919L);
                String rel = "images/pic-" + (i + 1) + ".jpg";
                File out = new File(projDir, rel);
                java.io.FileOutputStream fos = new java.io.FileOutputStream(out);
                fos.write(data); fos.close();
                ab.statusKey = "image";
                ab.title = "AI 绘画完成 · 图片 " + (i + 1);
                ab.sub = shortTitle(p, 34) + " · " + FileStore.humanSize(out.length())
                        + (i == 0 ? " · 其余 " + Math.max(0, prompts.size() - 1) + " 张见下方" : "");
                ab.path = rel;
                notifyBlockUpdated(ab);
            } catch (Throwable t) {
                ab.statusKey = "warn";
                ab.title = "AI 绘画未成功";
                ab.sub = shortTitle(p, 24) + " · " + shortTitle(String.valueOf(t.getMessage()), 60);
                notifyBlockUpdated(ab);
            }
        }
    }

    private void runTtsPlugin(Session s) {
        String raw = hostRawText(s);
        List<String> dirs = parseDirectives(raw, TTS_LINE, 1);
        String text = dirs.isEmpty() ? hostDigest(s, 1800) : dirs.get(0);
        if (text == null || text.trim().isEmpty()) return;
        addStage(s, "插件执行 · 语音播报", "正在用系统语音引擎把总结朗读并合成成音频…");
        Block ab = new Block();
        ab.kind = BLK_ARTIFACT; ab.projectId = s.projectId; ab.statusKey = "building";
        ab.title = "正在合成语音播报…"; ab.sub = "调用系统 TextToSpeech 引擎";
        synchronized (s.blocks) { s.blocks.add(ab); }
        notifyBlockAdded(ab);
        try {
            File out = new File(store.projectDir(s.projectId), "语音播报.wav");
            SpeechOut.write(appCtx, text, out);
            ab.statusKey = "audio";
            ab.title = "语音播报已生成";
            ab.sub = "语音播报.wav · " + FileStore.humanSize(out.length()) + " · 点击播放";
            ab.path = "语音播报.wav";
            notifyBlockUpdated(ab);
        } catch (Throwable t) {
            ab.statusKey = "warn";
            ab.title = "语音播报未生成";
            ab.sub = shortTitle(String.valueOf(t.getMessage()), 80);
            notifyBlockUpdated(ab);
        }
    }

    private void runApkBuildFlow(Session s) {
        final File projDir;
        try { projDir = store.projectDir(s.projectId); } catch (Exception e) { return; }
        addStage(s, "插件执行 · 原生 APK 工厂", "在本机完成 Java 编译、DEX 转换、打包与签名，不经过任何网页技术");
        Block ab = new Block();
        ab.kind = BLK_ARTIFACT;
        ab.projectId = s.projectId;
        ab.statusKey = "building";
        ab.title = "正在准备原生 APK 源码";
        ab.sub = "检查项目里的 Java 工程文件…";
        synchronized (s.blocks) { s.blocks.add(ab); }
        notifyBlockAdded(ab);

        try {
            if (!hasJavaSources(projDir)) {
                ab.sub = "代码尚未齐全，正在让编码议员补全 Java 源码与 apk.json…";
                notifyBlockUpdated(ab);
                requestApkGeneration(s, null);
            }
            if (!hasJavaSources(projDir)) {
                ab.statusKey = "error";
                ab.title = "未生成 Java 源码";
                ab.sub = "编码议员没有写出 .java 文件，请检查模型是否支持代码输出后重试。";
                notifyBlockUpdated(ab);
                return;
            }

            String lastErr = null;
            for (int attempt = 1; attempt <= 3; attempt++) {
                if (aborted) return;
                final int curAttempt = attempt;
                ab.statusKey = "building";
                ab.title = "正在本机编译原生 APK（第 " + attempt + " 轮）";
                ab.sub = "初始化本地编译器…";
                notifyBlockUpdated(ab);
                try {
                    LocalApkBuilder.Result r = LocalApkBuilder.build(appCtx, projDir, new LocalApkBuilder.Progress() {
                        @Override public void onStep(String step) {
                            ab.sub = "第 " + curAttempt + " 轮 · " + step;
                            notifyBlockUpdated(ab);
                        }
                    });
                    ab.statusKey = "apk";
                    ab.title = "🎉 原生 APK 已生成";
                    ab.sub = r.appName + " · " + FileStore.humanSize(r.size) + " · " + r.packageName;
                    ab.detail = r.appName;
                    try { ab.path = projDir.toURI().relativize(r.apkFile.toURI()).getPath(); } catch (Exception e) { ab.path = r.apkFile.getName(); }
                    notifyBlockUpdated(ab);
                    return;
                } catch (Throwable t) {
                    lastErr = String.valueOf(t.getMessage());
                    try { store.saveFile(s.projectId, "APK编译日志.txt", lastErr + "\n\n（第 " + attempt + " 轮编译记录）"); } catch (Exception ignored) { }
                    if (attempt < 3 && !aborted) {
                        ab.title = "编译未通过，正在让 AI 修复代码";
                        ab.sub = "第 " + attempt + " 次报错已反馈给编码议员，修复后自动重新编译…";
                        notifyBlockUpdated(ab);
                        requestApkGeneration(s, lastErr);
                    }
                }
            }
            ab.statusKey = "error";
            ab.title = "APK 编译 3 轮后仍未通过（可再试）";
            ab.sub = cut(String.valueOf(lastErr).replaceAll("\\s+", " "), 140) + " · 点「重新编译」重试，完整报错见 APK编译日志.txt";
            notifyBlockUpdated(ab);
        } catch (Throwable t) {
            ab.statusKey = "error";
            ab.title = "APK 构建异常";
            ab.sub = String.valueOf(t.getMessage());
            notifyBlockUpdated(ab);
        }
    }

    /** 手动重新编译已存在的源码（不重新调用 AI）。 */
    private static final java.util.concurrent.atomic.AtomicBoolean RECOMPILE_BUSY = new java.util.concurrent.atomic.AtomicBoolean(false);

    public void retryCompileOnly(final Block ab) {
        if (isRunning() || ab == null) return;
        if (!RECOMPILE_BUSY.compareAndSet(false, true)) return;
        Thread th = new Thread(new Runnable() {
            @Override public void run() {
                Session s = session;
                String pid = ab.projectId != null && !ab.projectId.isEmpty() ? ab.projectId : (s != null ? s.projectId : null);
                try {
                    if (pid == null) { RECOMPILE_BUSY.set(false); return; }
                    File projDir = store.projectDir(pid);
                    ab.statusKey = "building"; ab.title = "正在重新编译原生 APK"; ab.sub = "本地编译中…";
                    notifyBlockUpdated(ab);
                    LocalApkBuilder.Result r = LocalApkBuilder.build(appCtx, projDir, new LocalApkBuilder.Progress() {
                        @Override public void onStep(String step) { ab.sub = step; notifyBlockUpdated(ab); }
                    });
                    ab.statusKey = "apk"; ab.title = "🎉 原生 APK 已生成";
                    ab.sub = r.appName + " · " + FileStore.humanSize(r.size) + " · " + r.packageName;
                    ab.path = r.apkFile.getName();
                } catch (Throwable t) {
                    ab.statusKey = "error"; ab.title = "编译仍未通过";
                    ab.sub = cut(String.valueOf(t.getMessage()).replaceAll("\\s+", " "), 150);
                    try { store.saveFile(pid, "APK编译日志.txt", String.valueOf(t.getMessage())); } catch (Exception ignored) { }
                } finally {
                    RECOMPILE_BUSY.set(false);
                }
                notifyBlockUpdated(ab);
            }
        }, "apk-recompile");
        th.setDaemon(true);
        th.start();
    }

    private File projDirOf(Session s) {
        try { return store.projectDir(s.projectId); } catch (Exception e) { return new File("."); }
    }

    private void requestApkGeneration(final Session s, String compileError) {
        Member coder = s.members != null && !s.members.isEmpty() ? s.members.get(0) : s.host;
        if (coder == null) return;
        JSONArray msgs = new JSONArray();
        StringBuilder sys = new StringBuilder(systemPrompt(s, coder, false));
        sys.append("\n\n你现在是资深 Android 原生工程师，负责写出能被本机 Java 编译器直接编译通过的代码。");
        msgs.put(msg("system", sys.toString()));
        StringBuilder sb = new StringBuilder();
        sb.append("【议题】\n").append(s.topic).append("\n\n");
        sb.append("【主持人方案摘要】\n").append(hostDigest(s, 3500)).append("\n\n");
        if (compileError == null) {
            sb.append("请现在一次性写出完整的原生 Android 工程文件，严格用 @@file ... @@end 块输出：\n");
            sb.append("1. @@file: apk.json （含 appName、packageName、theme、permissions、mainActivity 字段）\n");
            sb.append("2. @@file: src/<包路径>/MainActivity.java （以及必要的 1~3 个同包辅助类，每个文件都要完整）。Activity 必须 extends android.app.Activity（严禁 AppCompatActivity / androidx / WebView / R.* / Kotlin），界面全部用 Java 代码 new LinearLayout/TextView/EditText/Button 搭建，监听用匿名内部类，Java 8 语法。\n");
            sb.append("只输出 @@file 块，不要寒暄，不要 ``` 代码围栏。");
        } else {
            sb.append("刚才项目中的代码在本机编译时失败了。以下是编译器返回的报错信息：\n");
            sb.append("```\n").append(cut(compileError, 3200)).append("\n```\n");
            sb.append("【当前工程内已有的相关文件内容（供你修改参考）】\n");
            sb.append(existingSourcesDigest(projDirOf(s), 7000));
            sb.append("\n请针对报错修正问题（例如去掉不支持的 API/R 引用、修正 import、泛型、拼写、补齐 apk.json 或缺少的类），并重新输出修正后的完整文件（所有需要改动的 .java 与 apk.json 都要用 @@file: 路径 ... @@end 重新完整写出，不要只输出片段或 diff）。");
        }
        msgs.put(msg("user", sb.toString()));
        Speech sp = new Speech(coder, 0, false);
        sp.messages = msgs;
        Block b = new Block();
        b.kind = BLK_SPEECH; b.speech = sp;
        synchronized (s.blocks) { s.blocks.add(b); }
        notifyBlockAdded(b);
        runSpeechFull(sp, msgs, 0.3);
        if (sp.status == SP_DONE) {
            List<String[]> files = parseFileBlocks(sp.text);
            for (String[] f : files) {
                try {
                    String p = FileStore.sanitize(f[0]);
                    if ("apk.json".equalsIgnoreCase(p) || p.toLowerCase(Locale.ROOT).endsWith("/apk.json")) {
                        p = "apk.json";
                        String jt = f[1].trim();
                        if (!jt.startsWith("{")) continue; // 避免非 JSON 内容覆盖有效配置
                    }
                    store.saveFile(s.projectId, p, f[1]);
                } catch (Exception ignored) { }
            }
            // 若模型把 apk.json 写到别处而根目录缺失，补拷一份
            File rootSpec = null;
            try {
                rootSpec = new File(store.projectDir(s.projectId), "apk.json");
                if (!rootSpec.isFile()) {
                    File found = findNamedFile(store.projectDir(s.projectId), "apk.json");
                    if (found != null) FileStore.writeText(rootSpec, FileStore.readText(found));
                }
            } catch (Exception ignored) { }
        }
    }

    private static boolean hasJavaSources(File dir) {
        List<String> l = new ArrayList<String>();
        findExtPaths(dir, ".java", l);
        return !l.isEmpty();
    }

    private static void findExtPaths(File dir, String ext, List<String> out) {
        File[] fs = dir.listFiles();
        if (fs == null) return;
        for (File f : fs) {
            if (f.getName().startsWith(".")) continue;
            if (f.isDirectory()) findExtPaths(f, ext, out);
            else if (f.getName().endsWith(ext)) out.add(f.getAbsolutePath());
        }
    }

    private static File findNamedFile(File dir, String name) {
        File[] fs = dir.listFiles();
        if (fs == null) return null;
        for (File f : fs) {
            if (f.getName().startsWith(".")) continue;
            if (f.isFile() && name.equals(f.getName())) return f;
            if (f.isDirectory()) { File r = findNamedFile(f, name); if (r != null) return r; }
        }
        return null;
    }

    private String existingSourcesDigest(File dir, int maxChars) {
        List<String> paths = new ArrayList<String>();
        findExtPaths(dir, ".java", paths);
        StringBuilder sb = new StringBuilder();
        for (String p : paths) {
            try {
                sb.append("@@file: ").append(dir.toURI().relativize(new File(p).toURI()).getPath()).append("\n");
                sb.append(FileStore.readText(new File(p))).append("\n@@end\n");
            } catch (Exception ignored) { }
            if (sb.length() > maxChars) break;
        }
        try {
            File j = new File(dir, "apk.json");
            if (j.isFile()) sb.append("@@file: apk.json\n").append(FileStore.readText(j)).append("\n@@end\n");
        } catch (Exception ignored) { }
        return cut(sb.toString(), maxChars);
    }

    private Block addArtifact(Session s, String key, String title, String sub, String path) {
        Block b = new Block();
        b.kind = BLK_ARTIFACT; b.projectId = s.projectId; b.statusKey = key; b.title = title; b.sub = sub; b.path = path;
        synchronized (s.blocks) { s.blocks.add(b); }
        notifyBlockAdded(b);
        return b;
    }

    private void notifyBlockUpdated(final Block b) {
        ui.post(new Runnable() {
            @Override public void run() {
                Listener l = listener;
                if (l != null) l.onBlockUpdated(b);
            }
        });
    }

    private void finish(Session s) {
        try { store.saveFile(s.projectId, "议事纪要.md", buildMemo(s)); } catch (Throwable ignored) { }
        int total = 0;
        try { total = store.listFiles(s.projectId).size(); } catch (Throwable ignored) { }
        s.status = DONE;
        Block b = new Block();
        b.kind = BLK_FINAL;
        b.title = "DONE";
        b.sub = total + " 个文件";
        synchronized (s.blocks) { s.blocks.add(b); }
        notifyBlockAdded(b);
        notifyStatus();
    }

    private void fail(Session s, String message) {
        s.status = FAILED;
        Block b = new Block();
        b.kind = BLK_FINAL;
        b.title = "FAILED";
        b.sub = message == null ? "未知错误" : message;
        synchronized (s.blocks) { s.blocks.add(b); }
        notifyBlockAdded(b);
        notifyStatus();
    }

    private void stopSession(Session s) {
        if (s.status != RUNNING) return;
        s.status = STOPPED;
        try { store.saveFile(s.projectId, "议事纪要.md", buildMemo(s)); } catch (Throwable ignored) { }
        Block b = new Block();
        b.kind = BLK_FINAL;
        b.title = "STOPPED";
        b.sub = "已手动停止，已经生成的内容和文件仍保留。";
        synchronized (s.blocks) { s.blocks.add(b); }
        notifyBlockAdded(b);
        notifyStatus();
    }

    // ======================= 单次发言（流式 + 自动续写） =======================

    private Result streamOnce(final Member m, JSONArray messages, final Speech sp, double temperature,
                              final String baseText, final String baseThink) {
        JSONObject body;
        try { body = buildBody(m, messages, temperature); }
        catch (Exception e) { Result r0 = new Result(); r0.error = "构造请求失败：" + e.getMessage(); return r0; }

        boolean dropTemp = false, swapMaxTokens = false, reduceMaxTokens = false, noStream = false;
        int netRetries = 0, paramTries = 0;
        for (int round = 0; round < 9; round++) {
            if (aborted) { Result r = new Result(); r.aborted = true; r.error = "已停止"; return r; }
            Result res = doHttpRequest(m, body, sp, baseText, baseThink);
            if (res.ok || res.aborted || aborted) return res;
            String err = res.error == null ? "" : res.error;
            int code = parseHttpCode(err);
            String low = err.toLowerCase(Locale.ROOT);
            boolean compat = cfg.compatMode;
            if (compat && code == 400 && paramTries < 4) {
                if (!dropTemp && low.contains("temperature")) { body.remove("temperature"); dropTemp = true; paramTries++; continue; }
                if ("anthropic".equals(m.protocol) && !reduceMaxTokens && low.contains("max_tokens")) {
                    try { body.put("max_tokens", Math.min(body.optInt("max_tokens", 8192), 4096)); } catch (Exception ignored) { }
                    reduceMaxTokens = true; paramTries++; continue;
                }
                if (!"anthropic".equals(m.protocol) && !swapMaxTokens && body.has("max_tokens") && (low.contains("max_tokens") || low.contains("max_completion_tokens") || low.contains("unsupported"))) {
                    try { body.put("max_completion_tokens", body.optInt("max_tokens")); body.remove("max_tokens"); } catch (Exception ignored) { }
                    if (!dropTemp) { body.remove("temperature"); dropTemp = true; }
                    swapMaxTokens = true; paramTries++; continue;
                }
                if (!noStream && low.contains("stream")) { try { body.put("stream", false); } catch (Exception ignored) { } noStream = true; paramTries++; continue; }
            }
            boolean networkish = code == -1 && (low.contains("timeout") || low.contains("socket") || low.contains("连接") || low.contains("网络") || low.contains("reset"));
            boolean transientHttp = code == 429 || code == 500 || code == 502 || code == 503 || code == 504;
            if ((networkish || transientHttp) && netRetries < 2) {
                netRetries++;
                try { Thread.sleep(1800L * netRetries); } catch (InterruptedException ignored) { }
                continue;
            }
            return res;
        }
        Result rEnd = new Result();
        rEnd.error = "请求多次重试仍未成功";
        return rEnd;
    }

    private static int parseHttpCode(String err) {
        if (err != null && err.startsWith("HTTP ")) {
            try { return Integer.parseInt(err.substring(5, Math.min(8, err.length())).trim()); } catch (Exception ignored) { }
        }
        return -1;
    }

    private Result doHttpRequest(final Member m, JSONObject body, final Speech sp,
                              final String baseText, final String baseThink) {
        final Result res = new Result();
        final CountDownLatch latch = new CountDownLatch(1);
        Map<String, String> headers = buildHeaders(m);
        AiClient.Handle h = AiClient.start(m.endpoint, headers, body, m.protocol, new AiClient.Callback() {
            @Override public void onDelta(String full) {
                if (full == null) return;
                sp.text = baseText + full;
                notifySpeech(sp);
            }
            @Override public void onThink(String ft) {
                if (ft == null) return;
                sp.think = baseThink + ft;
                notifySpeech(sp);
            }
            @Override public void onDone(String full, String think, String finish) {
                res.ok = true;
                res.finish = finish;
                sp.text = baseText + (full == null ? "" : full);
                sp.think = baseThink + (think == null ? "" : think);
                latch.countDown();
            }
            @Override public void onError(String message, boolean ab) {
                res.error = message;
                res.aborted = ab;
                latch.countDown();
            }
        });
        handles.add(h);
        try { latch.await(620, TimeUnit.SECONDS); } catch (InterruptedException ignored) { }
        handles.remove(h);
        if (!res.ok && res.error == null && !res.aborted) {
            res.error = "请求超时";
            try { h.abort(); } catch (Exception ignored) { }
        }
        return res;
    }

    private void runSpeechFull(Speech sp, JSONArray messages, double temperature) {
        runSpeechFrom(sp, messages, temperature, "", "");
    }

    /** baseText / baseThink：续写或追加时保留的已有内容。 */
    private void runSpeechFrom(Speech sp, JSONArray messages, double temperature, String startText, String startThink) {
        int cont = 0;
        String baseText = startText;
        String baseThink = startThink;
        JSONArray reqMsgs = copyArray(messages);
        while (true) {
            if (aborted) { sp.status = SP_STOP; notifySpeech(sp); return; }
            sp.status = SP_STREAM;
            sp.error = null;
            notifySpeech(sp);
            Result r = streamOnce(sp.m, reqMsgs, sp, temperature, baseText, baseThink);
            if (r.aborted || aborted) { sp.status = SP_STOP; notifySpeech(sp); return; }
            if (!r.ok) {
                sp.status = SP_ERR;
                sp.error = r.error == null ? "请求失败" : r.error;
                notifySpeech(sp);
                return;
            }
            String text = sp.text == null ? "" : sp.text;
            String think = sp.think == null ? "" : sp.think;
            if (text.isEmpty() && think.isEmpty()) {
                sp.status = SP_ERR;
                sp.error = "模型返回了空内容";
                notifySpeech(sp);
                return;
            }
            if ("length".equals(r.finish) && cont < 2) {
                cont++;
                baseText = text;
                baseThink = think;
                try {
                    reqMsgs.put(msg("assistant", text));
                    reqMsgs.put(msg("user", "请紧接你上面的内容继续输出剩余部分，从断开处接着写，不要重复已输出的内容，不要重新开头，也不要解释。"));
                } catch (Exception ignored) { }
                continue;
            }
            sp.finish = r.finish;
            sp.status = SP_DONE;
            notifySpeech(sp);
            return;
        }
    }

    private void runParallel(List<Runnable> jobs, int max) {
        if (jobs.isEmpty()) return;
        ExecutorService ex = Executors.newFixedThreadPool(Math.max(1, Math.min(max, jobs.size())));
        final CountDownLatch latch = new CountDownLatch(jobs.size());
        for (final Runnable r : jobs) {
            ex.submit(new Runnable() {
                @Override public void run() {
                    try {
                        if (!aborted) r.run();
                    } catch (Throwable ignored) {
                    } finally {
                        latch.countDown();
                    }
                }
            });
        }
        try { latch.await(45, TimeUnit.MINUTES); } catch (InterruptedException ignored) { }
        ex.shutdownNow();
    }

    // ======================= 请求构造 =======================

    private JSONObject buildBody(Member m, JSONArray messages, double temperature) throws Exception {
        JSONObject body = new JSONObject();
        body.put("model", m.model);
        body.put("stream", true);
        if ("anthropic".equals(m.protocol)) {
            String system = "";
            JSONArray msgs = new JSONArray();
            for (int i = 0; i < messages.length(); i++) {
                JSONObject mo = messages.getJSONObject(i);
                String role = mo.optString("role", "user");
                String content = mo.optString("content", "");
                if ("system".equals(role)) {
                    system = system.isEmpty() ? content : (system + "\n\n" + content);
                } else {
                    if (!"user".equals(role) && !"assistant".equals(role)) role = "user";
                    if (msgs.length() > 0) {
                        JSONObject last = msgs.optJSONObject(msgs.length() - 1);
                        if (last != null && role.equals(last.optString("role"))) {
                            last.put("content", last.optString("content", "") + "\n\n" + content);
                            continue;
                        }
                    }
                    msgs.put(msg(role, content));
                }
            }
            body.put("system", system);
            body.put("messages", msgs);
            body.put("max_tokens", cfg.maxTokens > 0 ? Math.min(cfg.maxTokens, 32768) : 8192);
            body.put("temperature", Math.max(0, Math.min(1, temperature)));
        } else {
            body.put("messages", messages);
            if (cfg.maxTokens > 0) body.put("max_tokens", cfg.maxTokens);
            body.put("temperature", temperature);
        }
        return body;
    }

    private Map<String, String> buildHeaders(Member m) {
        Map<String, String> h = new HashMap<String, String>();
        String key = m.apiKey == null ? "" : m.apiKey.trim();
        if ("anthropic".equals(m.protocol)) {
            if (!key.isEmpty()) h.put("x-api-key", key);
            h.put("anthropic-version", "2023-06-01");
        } else {
            if (!key.isEmpty()) h.put("Authorization", "Bearer " + key);
        }
        if (m.extraHeadersJson != null && !m.extraHeadersJson.trim().isEmpty()) {
            try {
                JSONObject eh = new JSONObject(m.extraHeadersJson.trim());
                JSONArray names = eh.names();
                if (names != null) {
                    for (int i = 0; i < names.length(); i++) {
                        String k = names.getString(i);
                        String v = String.valueOf(eh.opt(k));
                        if (!k.isEmpty() && !v.equals("null")) h.put(k, v);
                    }
                }
            } catch (Exception ignored) { }
        }
        return h;
    }

    private static JSONArray copyArray(JSONArray src) {
        JSONArray out = new JSONArray();
        if (src != null) for (int i = 0; i < src.length(); i++) {
            try { out.put(new JSONObject(src.getJSONObject(i).toString())); } catch (Exception ignored) { }
        }
        return out;
    }

    private static JSONObject msg(String role, String content) {
        JSONObject o = new JSONObject();
        try { o.put("role", role); o.put("content", content == null ? "" : content); } catch (Exception ignored) { }
        return o;
    }

    // ======================= 提示词 =======================

    private String systemPrompt(Session s, Member self, boolean host) {
        StringBuilder sb = new StringBuilder();
        sb.append("你是「").append(self.name).append("」，一位")
                .append(self.persona == null || self.persona.isEmpty() ? "独立思考的与会专家。" : self.persona).append("\n");
        sb.append("你正在参加一场由用户召集、多个 AI 模型共同参与的「AI 议事厅」圆桌会议，与会成员：\n");
        for (Member m : s.members) sb.append("- ").append(m.name).append("（").append(m.model).append("）\n");
        sb.append("会议规则：\n");
        sb.append("1. 全程使用简体中文，直接输出正文，不要加自己的名字前缀，不要寒暄，不要复述规则或议题。\n");
        sb.append("2. 观点鲜明、具体、可执行，避免空话套话；可以不同意其他成员，但要讲清理由。\n");
        sb.append("3. 你的发言会被其他成员看到并回应，请把它当作一场真实、高质量的专业圆桌讨论。");
        if (host) sb.append("\n4. 你现在是本场会议的主持人：保持中立，凝练整合各方观点，写出可执行方案，并规划交付文件。");
        if (s.plugins != null) {
            for (Plugin p : s.plugins) {
                if (p.prompt != null && !p.prompt.trim().isEmpty()) sb.append("\n\n【挂载插件 · ").append(p.name).append("】\n").append(p.prompt);
            }
        }
        if (s.materialDigest != null && !s.materialDigest.isEmpty()) sb.append("\n\n").append(s.materialDigest);
        return sb.toString();
    }

    private String roundName(int r) {
        return r == 1 ? "独立陈词" : (r == 2 ? "交叉质询" : "深化交锋");
    }

    private String roundSub(int r, Session s) {
        if (r == 1) return s.members.size() + " 位议员先各自亮出观点，互不影响";
        if (r == 2) return "看到彼此发言后，点名回应、质疑与补充";
        return "针对仍未解决的分歧继续交锋，逼近最终方案";
    }

    private JSONArray buildRoundMessages(Session s, Member self, int round) {
        JSONArray arr = new JSONArray();
        arr.put(msg("system", systemPrompt(s, self, false)));
        arr.put(msg("user", roundUserPrompt(s, self, round)));
        return arr;
    }

    private String roundUserPrompt(Session s, Member self, int round) {
        StringBuilder sb = new StringBuilder();
        sb.append("【议题】\n").append(s.topic).append("\n");
        if (!s.extra.isEmpty()) sb.append("\n【补充要求】\n").append(s.extra).append("\n");
        if (round <= 1) {
            sb.append("\n现在是第 1 轮「独立陈词」，你还没有看到其他成员的发言。请独立给出：\n");
            sb.append("1. 核心判断：用一两句话亮明你的立场；\n");
            sb.append("2. 方案框架：分点展开，具体、可落地；\n");
            sb.append("3. 盲区提醒：其他成员可能忽略的风险、前提或反例。\n");
            sb.append("篇幅 500 字左右，直接输出正文。");
        } else {
            sb.append("\n【此前各轮的发言】\n");
            sb.append(historyText(s, round - 1, 1100, 9500));
            sb.append("\n现在是第 ").append(round).append(" 轮「").append(roundName(round)).append("」。请你：\n");
            sb.append("1. 点名回应至少两位其他成员：明确同意、反对或补充什么，并说明理由；\n");
            sb.append("2. 在吸收他人观点后，修正或升级你的方案（补充新信息、新做法或新取舍）；\n");
            sb.append("3. 不要重复自己之前说过的原话，也不要复述议题。\n");
            sb.append("篇幅 500 字左右，直接输出你的发言正文。");
        }
        return sb.toString();
    }

    private JSONArray buildHostMessages(Session s) {
        JSONArray arr = new JSONArray();
        arr.put(msg("system", systemPrompt(s, s.host, true)));
        arr.put(msg("user", hostUserPrompt(s)));
        return arr;
    }

    private String hostUserPrompt(Session s) {
        StringBuilder sb = new StringBuilder();
        sb.append("【议题】\n").append(s.topic).append("\n");
        if (!s.extra.isEmpty()) sb.append("\n【补充要求】\n").append(s.extra).append("\n");
        sb.append("\n【全程讨论记录】\n").append(historyText(s, s.rounds, 750, 11000)).append("\n");
        sb.append("【你的任务】\n你是本次圆桌会议的主持人（").append(s.host.name).append("）。请输出：\n");
        sb.append("1. 会议纪要正文（Markdown），依次包含：\n");
        sb.append("## 一、共识要点\n## 二、分歧与取舍（写明采纳了谁的意见、为什么）\n## 三、最终方案（整合成一套具体可执行的方案，分点、有结构）\n");
        sb.append("2. 纪要正文之后另起一行，输出一个 ```plan 代码块，里面必须是严格合法的 JSON（不要注释、不要多余文字），结构如下：\n");
        sb.append("```plan\n");
        sb.append("{\"project\":\"项目短名，不超过16个字\",\"summary\":\"一句话概括最终交付成果\",\"files\":[{\"path\":\"docs/最终方案.md\",\"by\":\"成员key\",\"brief\":\"这份文件的具体内容要求：包含哪些章节/功能/要素、篇幅和格式\"}]}\n");
        sb.append("```\n");
        if (hasPlugin(s, Plugin.TYPE_APK)) {
            sb.append("文件规划要求（本场已挂载「原生 APK 工厂」，目标是编译出可安装的原生 APK）：\n");
            sb.append("- files 中必须包含：1) path 为 \"apk.json\"（brief 写明应用中文名、包名 com.example.xxx、版本、主题和权限要求）；2) path 为 \"src/<包名路径>/MainActivity.java\" 的主界面 Java 源码（brief 详细写明界面布局、交互逻辑、功能细节，并强调纯原生 Java View、不用 R 资源、不用 WebView）；3) 如需拆分逻辑可再安排 1~3 个同包名下的辅助 .java 文件；4) \"使用说明.md\"（写清功能用法与安装说明）。\n");
            sb.append("- files 总数控制在 4~8 个，以能一次编译成功的完整 Java 工程为准，不要规划无关的 html/网页文件；\n");
        } else sb.append("文件规划要求：\n");
        sb.append("- 一共规划 8~12 个文件，组成一个完整的交付包：如主方案/报告文档、执行清单或表格、面向用户的文案或页面、可运行的代码或脚本、数据或模板、使用说明等，按议题选用合适形态；\n");
        sb.append("- 每个文件都要独立完整、可直接使用，不允许「待补充」「略」之类的占位；\n");
        sb.append("- path 写成「目录/文件名.扩展名」，目录可用 docs/、src/、copy/、data/、pages/、assets/ 等；\n");
        sb.append("- by 填最擅长产出该文件的成员 key，必须从下面的列表里选一个（也可写 any 表示由你分配）：\n");
        for (Member m : s.members) sb.append("  ").append(m.key).append("（").append(m.name).append(" · ").append(m.model).append("）\n");
        sb.append("- brief 要写到执行者不用猜：这份文件写什么、包含哪些部分、大概多少内容、什么格式；\n");
        sb.append("- 先写完纪要正文，最后再输出 plan 代码块；plan 代码块里的内容必须能被 JSON.parse 直接解析。");
        return sb.toString();
    }

    private JSONArray buildTaskMessages(Session s, Task t) {
        JSONArray arr = new JSONArray();
        arr.put(msg("system", systemPrompt(s, t.worker, false) + "\n4. 你现在负责执行分工任务：独立、完整、直接地写出分配给你的文件，不讨论、不推辞。"));
        StringBuilder sb = new StringBuilder();
        sb.append("【总议题】\n").append(s.topic).append("\n");
        if (!s.extra.isEmpty()) sb.append("\n【补充要求】\n").append(s.extra).append("\n");
        sb.append("\n【主持人整理的最终方案（供你写文件时遵循）】\n").append(hostDigest(s, 3200)).append("\n");
        sb.append("\n【你的任务】\n");
        sb.append("产出文件：").append(t.path).append("\n");
        sb.append("内容要求：").append(t.brief == null || t.brief.trim().isEmpty() ? "围绕总议题写出完整、可直接使用的内容。" : t.brief.trim()).append("\n");
        sb.append("\n【输出格式 · 必须严格遵守】\n");
        sb.append("- 每个文件用一对标记包起来：第一行单独写「@@file: 相对路径」，最后一行单独写「@@end」，两个标记之间就是文件的完整内容。\n");
        sb.append("- 不要把文件内容放进 ``` 代码块里；不要省略、不要写「略」、不要写任何解释或开场白。\n");
        sb.append("- 必须产出上面要求的「").append(t.path).append("」；如果它需要配套文件（如样式表、脚本、示例数据、README），继续用同样的 @@file ... @@end 块追加，每个文件都写完整。\n");
        sb.append("- 正文用简体中文，代码用原本的编程语言并保证完整可运行；内容要详实具体，不要占位符。\n");
        sb.append("- 多个文件都要写；单个文件也不要偷懒，一次写完整。\n");
        if (t.path.endsWith(".java") || "apk.json".equals(t.path) || hasPlugin(s, Plugin.TYPE_APK) && t.brief != null && t.brief.contains("Java")) {
            sb.append("- 重要：本项目将直接在本机用 Java 编译器编译成 APK！package 声明必须与文件目录路径一致，public class 名必须与文件名一致，禁止引用 R.* 资源、禁止 WebView、禁止第三方依赖，确保零编译错误。\n");
        }
        sb.append("\n示例（仅示意格式）：\n@@file: ").append(t.path).append("\n（这里是该文件的完整内容）\n@@end");
        arr.put(msg("user", sb.toString()));
        return arr;
    }

    private boolean hasPlugin(Session s, String type) {
        if (s.plugins == null) return false;
        for (Plugin p : s.plugins) if (p.enabled && type.equals(p.type)) return true;
        return false;
    }

    private String hostDigest(Session s, int max) {
        Block hb = findBlock(s, BLK_HOST);
        if (hb == null || hb.speech == null) return "";
        return cut(stripHostPlan(hb.speech.text).trim(), max);
    }

    private String historyText(Session s, int uptoRound, int maxPerSpeech, int maxTotal) {
        List<Block> blocks;
        synchronized (s.blocks) { blocks = new ArrayList<Block>(s.blocks); }
        int n = 0;
        for (Block b : blocks) {
            if (b.kind == BLK_SPEECH && b.speech != null && b.speech.round <= uptoRound
                    && b.speech.text != null && !b.speech.text.trim().isEmpty()) n++;
        }
        if (n == 0) return "（暂无发言）\n";
        int per = Math.min(maxPerSpeech, Math.max(350, maxTotal / n));
        StringBuilder sb = new StringBuilder();
        int cur = -1;
        for (Block b : blocks) {
            if (b.kind != BLK_SPEECH || b.speech == null) continue;
            Speech sp = b.speech;
            if (sp.round > uptoRound || sp.text == null || sp.text.trim().isEmpty()) continue;
            if (sp.round != cur) {
                cur = sp.round;
                sb.append("《第 ").append(cur).append(" 轮 · ").append(roundName(cur)).append("》\n");
            }
            sb.append("◆ ").append(sp.m.name).append("（").append(sp.m.model).append("）：\n");
            sb.append(cut(sp.text.trim(), per)).append("\n\n");
        }
        return sb.toString();
    }

    // ======================= 计划解析 =======================

    private Plan parsePlan(String text) {
        if (text == null || text.isEmpty()) return null;
        try {
            Matcher m = Pattern.compile("```[a-zA-Z0-9_-]*[ \\t]*\\r?\\n([\\s\\S]*?)```").matcher(text);
            List<String> blocks = new ArrayList<String>();
            while (m.find()) blocks.add(m.group(1));
            for (int i = blocks.size() - 1; i >= 0; i--) {
                Plan p = tryParsePlan(blocks.get(i));
                if (p != null) return p;
            }
        } catch (Exception ignored) { }
        try {
            int a = text.indexOf('{');
            int b = text.lastIndexOf('}');
            if (a >= 0 && b > a) return tryParsePlan(text.substring(a, b + 1));
        } catch (Exception ignored) { }
        return null;
    }

    private Plan tryParsePlan(String json) {
        try {
            json = json.trim();
            if (!json.startsWith("{")) return null;
            JSONObject j = new JSONObject(json);
            JSONArray arr = j.optJSONArray("files");
            if (arr == null || arr.length() == 0) return null;
            Plan p = new Plan();
            p.project = shortTitle(j.optString("project", ""), 16);
            if (p.project.isEmpty() || "未命名".equals(p.project)) p.project = "AI议事成果";
            p.summary = j.optString("summary", "");
            Set<String> seen = new HashSet<String>();
            for (int i = 0; i < arr.length() && p.tasks.size() < 24; i++) {
                Object o = arr.opt(i);
                String path = "", brief = "", by = "any";
                if (o instanceof JSONObject) {
                    JSONObject f = (JSONObject) o;
                    path = f.optString("path", f.optString("file", f.optString("name", "")));
                    brief = f.optString("brief", f.optString("desc", f.optString("requirement", "")));
                    by = f.optString("by", f.optString("assignee", "any"));
                } else if (o instanceof String) {
                    path = (String) o;
                } else continue;
                path = path == null ? "" : path.trim();
                if (path.isEmpty()) continue;
                String safe = FileStore.sanitize(path);
                if ("未命名.txt".equals(safe) && !path.contains("未命名")) continue;
                if (!seen.add(safe)) continue;
                Task t = new Task();
                t.path = safe;
                t.brief = brief == null ? "" : brief.trim();
                t.byKey = by == null || by.trim().isEmpty() ? "any" : by.trim();
                p.tasks.add(t);
            }
            if (p.tasks.isEmpty()) return null;
            return p;
        } catch (Exception e) {
            return null;
        }
    }

    private Plan fallbackPlan(Session s) {
        Plan p = new Plan();
        p.project = shortTitle(s.topic, 16);
        if (p.project.isEmpty()) p.project = "AI议事成果";
        p.summary = "主持人未给出结构化的文件清单，已自动改为兜底分工：每位议员各写一份完整方案。";
        for (Member m : s.members) {
            Task t = new Task();
            t.path = "docs/" + m.name + "-方案.md";
            t.brief = "根据此前各轮讨论，从你最擅长的角度写一份完整、可直接执行的方案文档（包含核心要点、行动步骤、清单与注意事项）。";
            t.byKey = m.key;
            p.tasks.add(t);
        }
        return p;
    }

    private void assignWorkers(Session s, Plan plan) {
        Map<String, Integer> load = new LinkedHashMap<String, Integer>();
        for (Task t : plan.tasks) {
            Member w = null;
            if (t.byKey != null && !t.byKey.isEmpty() && !"any".equalsIgnoreCase(t.byKey)) {
                for (Member m : s.members) {
                    if (m.key.equals(t.byKey) || m.model.equals(t.byKey) || m.name.equals(t.byKey)) { w = m; break; }
                }
            }
            if (w == null) {
                int best = Integer.MAX_VALUE;
                for (Member m : s.members) {
                    Integer c = load.get(m.key);
                    int v = c == null ? 0 : c;
                    if (v < best) { best = v; w = m; }
                }
            }
            if (w == null) w = s.host;
            t.worker = w;
            Integer old = load.get(w.key);
            load.put(w.key, (old == null ? 0 : old) + 1);
        }
    }

    // ======================= 文件块解析 =======================

    /** 解析「@@file: 路径 ... @@end」块，返回 [path, content] 列表。 */
    public static List<String[]> parseFileBlocks(String text) {
        List<String[]> out = new ArrayList<String[]>();
        if (text == null) return out;
        String[] lines = text.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
        int i = 0;
        while (i < lines.length) {
            String cand = cleanMarkerLine(lines[i]);
            if (isFileHead(cand)) {
                String path = extractPath(cand);
                i++;
                StringBuilder content = new StringBuilder();
                while (i < lines.length) {
                    String cur = lines[i];
                    String ct = cleanMarkerLine(cur);
                    if (isFileHead(ct)) break; // 下一个文件开始（缺少 @@end 的兜底）
                    if (isEndMarker(ct)) { i++; break; }
                    content.append(cur).append('\n');
                    i++;
                }
                String c = cleanBlockContent(content.toString());
                if (!path.isEmpty() && !c.trim().isEmpty()) out.add(new String[]{path, c});
                continue;
            }
            i++;
        }
        return out;
    }

    private static String cleanMarkerLine(String line) {
        String t = line == null ? "" : line.trim();
        if (t.startsWith("```")) t = t.substring(3).trim();
        if (t.startsWith("- ")) t = t.substring(2).trim();
        if (t.startsWith("> ")) t = t.substring(2).trim();
        return t;
    }

    private static boolean isFileHead(String t) {
        if (t == null) return false;
        String low = t.toLowerCase(Locale.ROOT);
        return low.startsWith("@@file") || low.startsWith("@@ file") || low.startsWith("@@file：");
    }

    private static boolean isEndMarker(String t) {
        if (t == null) return false;
        String low = t.toLowerCase(Locale.ROOT).replace(" ", "");
        return low.equals("@@end") || low.startsWith("@@end") && low.length() <= 8;
    }

    private static String extractPath(String head) {
        String s = head;
        int colon = s.indexOf(':');
        int colon2 = s.indexOf('：');
        int idx = -1;
        if (colon >= 0 && colon2 >= 0) idx = Math.min(colon, colon2);
        else idx = Math.max(colon, colon2);
        if (idx >= 0) s = s.substring(idx + 1);
        else s = s.replaceFirst("(?i)@@\\s*file", "");
        s = s.trim();
        while (s.startsWith("`") || s.startsWith("\"") || s.startsWith("'")) s = s.substring(1).trim();
        while (s.endsWith("`") || s.endsWith("\"") || s.endsWith("'")) s = s.substring(0, s.length() - 1).trim();
        int sp = s.indexOf("  ");
        if (sp > 0) s = s.substring(0, sp).trim();
        return s;
    }

    /** 剥掉模型在 @@file 块内额外包裹的 ```java / ```json 围栏与 BOM，保留内部真实代码。 */
    public static String cleanBlockContent(String raw) {
        if (raw == null) return "\n";
        String s = raw.replace("\uFEFF", "").replace("\r\n", "\n").replace('\r', '\n');
        String[] ls = s.split("\n", -1);
        int start = 0, end = ls.length;
        boolean openedFence = false;
        while (start < end && ls[start].trim().isEmpty()) start++;
        if (start < end && ls[start].trim().startsWith("```")) {
            openedFence = true; start++;
        }
        while (end > start && ls[end - 1].trim().isEmpty()) end--;
        if (end > start) {
            String last = ls[end - 1].trim();
            if (last.equals("```") || last.equals("````")) end--;
        } else if (openedFence) {
            end = start;
        }
        StringBuilder sb = new StringBuilder();
        for (int k = start; k < end; k++) sb.append(ls[k]).append('\n');
        if (sb.length() == 0) return "\n";
        return sb.toString();
    }

    private static String trimTrailingFence(String content) {
        String s = content.replaceAll("\\s+$", "");
        int nl = s.lastIndexOf('\n');
        String last = nl >= 0 ? s.substring(nl + 1).trim() : s.trim();
        if (last.equals("```") || last.equals("````")) {
            int cnt = countOccurrences(s, "```");
            if (cnt % 2 == 1) s = nl >= 0 ? s.substring(0, nl) : "";
        }
        return s + "\n";
    }

    private static int countOccurrences(String s, String sub) {
        int c = 0, i = 0;
        while ((i = s.indexOf(sub, i)) >= 0) { c++; i += sub.length(); }
        return c;
    }

    /** 如果整段回复被一个代码块包住，剥掉最外层围栏。 */
    private static String stripOuterFence(String text) {
        if (text == null) return "";
        String t = text.trim();
        if (t.startsWith("```")) {
            int firstNl = t.indexOf('\n');
            if (firstNl > 0) {
                String rest = t.substring(firstNl + 1);
                if (rest.endsWith("```")) rest = rest.substring(0, rest.length() - 3);
                return rest.replaceAll("\\s+$", "") + "\n";
            }
        }
        return t + "\n";
    }

    /** 界面上展示主持人发言时，去掉代码块里的 plan JSON。 */
    public static String stripHostPlan(String text) {
        if (text == null) return "";
        int cut = -1;
        String low = text.toLowerCase(Locale.ROOT);
        int p = low.indexOf("```plan");
        if (p >= 0) cut = p;
        if (cut < 0) {
            try {
                Matcher m = Pattern.compile("```[a-zA-Z0-9_-]*[ \\t]*\\r?\\n[\\s\\S]*?\"files\"[\\s\\S]*?```").matcher(text);
                while (m.find()) cut = m.start();
            } catch (Exception ignored) { }
        }
        String s = cut >= 0 ? text.substring(0, cut) : text;
        return s.replaceAll("\\s+$", "");
    }

    // ======================= 纪要 =======================

    private String buildMemo(Session s) {
        StringBuilder sb = new StringBuilder();
        sb.append("# 议事纪要 · ").append(s.topic).append("\n\n");
        sb.append("- 时间：").append(new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA).format(new Date(s.startedAt))).append("\n");
        sb.append("- 议员：");
        for (int i = 0; i < s.members.size(); i++) {
            Member m = s.members.get(i);
            if (i > 0) sb.append("、");
            sb.append(m.name).append("（").append(m.model).append("）");
        }
        sb.append("\n- 讨论轮数：").append(s.rounds).append("\n");
        sb.append("- 主持人：").append(s.host == null ? "-" : s.host.name + "（" + s.host.model + "）").append("\n\n");
        sb.append("## 一、讨论实录\n\n");
        List<Block> blocks;
        synchronized (s.blocks) { blocks = new ArrayList<Block>(s.blocks); }
        for (Block b : blocks) {
            if (b.kind == BLK_STAGE) {
                sb.append("### ").append(b.title).append("\n\n");
            } else if (b.kind == BLK_SPEECH && b.speech != null) {
                Speech sp = b.speech;
                sb.append("#### ").append(sp.m.name).append("（").append(sp.m.model).append("）\n\n");
                sb.append(sp.status == SP_DONE ? (sp.text == null ? "" : sp.text.trim()) : "（未完成：" + (sp.status == SP_ERR ? String.valueOf(sp.error) : "已停止") + "）").append("\n\n");
            } else if (b.kind == BLK_HOST && b.speech != null) {
                sb.append("## 二、主持人总结\n\n");
                sb.append(stripHostPlan(b.speech.text).trim()).append("\n\n");
            }
        }
        sb.append("## 三、交付文件清单\n\n");
        sb.append("| 文件 | 负责议员 | 内容说明 |\n|---|---|---|\n");
        for (Task t : s.tasks) {
            sb.append("| `").append(t.path).append("` | ").append(t.worker == null ? "-" : t.worker.name)
                    .append(" | ").append((t.brief == null ? "" : t.brief).replace("\n", " ").replace("|", "/")).append(" |\n");
        }
        sb.append("\n## 四、文件位置\n\n所有文件保存在本应用的「文件」页对应项目下，可预览、导出到手机文件夹或打包分享。\n");
        return sb.toString();
    }

    // ======================= 杂项 =======================

    public static String shortTitle(String s, int max) {
        if (s == null) return "";
        String t = s.replaceAll("\\s+", " ").trim();
        t = t.replaceAll("^[#>*`\"'「『（(\\[]+", "").trim();
        if (t.length() > max) t = t.substring(0, max) + "…";
        return t;
    }

    private static String cut(String s, int max) {
        if (s == null) return "";
        if (s.length() <= max) return s;
        return s.substring(0, max) + "…（后略）";
    }

    private Block findBlock(Session s, int kind) {
        synchronized (s.blocks) {
            for (int i = s.blocks.size() - 1; i >= 0; i--) {
                if (s.blocks.get(i).kind == kind) return s.blocks.get(i);
            }
        }
        return null;
    }

    private Block findHostBlock(Session s) { return findBlock(s, BLK_HOST); }

    private Block findPlanBlock(Session s) { return findBlock(s, BLK_PLAN); }

    // ======================= 主线程通知 =======================

    private void addStage(final Session s, final String title, final String sub) {
        Block b = new Block();
        b.kind = BLK_STAGE;
        b.title = title;
        b.sub = sub;
        synchronized (s.blocks) { s.blocks.add(b); }
        notifyBlockAdded(b);
    }

    private void notifyBlockAdded(final Block b) {
        ui.post(new Runnable() {
            @Override public void run() {
                Listener l = listener;
                if (l != null) l.onBlockAdded(b);
            }
        });
    }

    private void notifySpeech(final Speech sp) {
        ui.post(new Runnable() {
            @Override public void run() {
                Listener l = listener;
                if (l != null) l.onSpeechUpdated(sp);
            }
        });
    }

    private void notifyTasks() {
        ui.post(new Runnable() {
            @Override public void run() {
                Listener l = listener;
                Session s = session;
                if (l != null && s != null) l.onTasksUpdated(findPlanBlock(s));
            }
        });
    }

    private void notifyStatus() {
        ui.post(new Runnable() {
            @Override public void run() {
                Listener l = listener;
                if (l != null) l.onStatusChanged();
            }
        });
    }
}
