package com.aicouncil.hall.apk;

import android.content.Context;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.io.StringReader;
import java.io.StringWriter;
import java.io.BufferedReader;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.HashSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;

/**
 * 手机本地原生 APK 编译器：Java 源码 -> ECJ 编译 -> D8 转 dex -> 生成二进制清单与对齐 ZIP -> 纯 Java v2 签名。
 * 全程在应用进程内完成，不需要 root、不需要外部命令、不联网、不生成网页应用。
 */
public class LocalApkBuilder {

    public static class Result {
        public File apkFile;
        public String appName, packageName;
        public int javaCount;
        public long size;
    }

    public interface Progress {
        void onStep(String step);
    }

    private static final Pattern PKG_PAT = Pattern.compile("(?m)^\\s*package\\s+([a-zA-Z_$][\\w.$]*)\\s*;");
    private static final Pattern ACT_PAT = Pattern.compile("\\bclass\\s+([A-Za-z_$][\\w$]*)\\s+extends\\s+(?:android\\.app\\.)?Activity\\b");

    public static boolean isSupported() {
        return Build.VERSION.SDK_INT >= 26;
    }

    private static File toolDir(Context ctx) {
        return new File(ctx.getFilesDir(), "compiler");
    }

    private static synchronized File ensureAndroidJar(Context ctx) throws Exception {
        File dir = toolDir(ctx);
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
        File jar = new File(dir, "android.jar");
        File okMark = new File(dir, "android.ok");
        if (jar.isFile() && jar.length() > 1000000 && okMark.exists()) return jar;
        InputStream raw = ctx.getAssets().open("android_tool.dat");
        GZIPInputStream gz = new GZIPInputStream(raw, 32768);
        OutputStream os = new FileOutputStream(jar);
        byte[] buf = new byte[32768];
        int n;
        while ((n = gz.read(buf)) > 0) os.write(buf, 0, n);
        os.close();
        gz.close();
        if (!okMark.exists()) new FileOutputStream(okMark).close();
        return jar;
    }

    private static final Object BUILD_LOCK = new Object();

    /** 进程级串行锁：防止并发构建互相覆盖 System.err / tmpdir 或误删临时目录。 */
    public static Result build(Context ctx, File projectDir, Progress progress) throws Exception {
        synchronized (BUILD_LOCK) {
            return buildLocked(ctx, projectDir, progress);
        }
    }

    private static Result buildLocked(Context ctx, File projectDir, Progress progress) throws Exception {
        if (!isSupported()) throw new Exception("本机编译原生 APK 需要 Android 8.0（API 26）及以上系统，当前系统版本较低。");
        if (progress != null) progress.onStep("正在准备本地编译环境…");
        File androidJar = ensureAndroidJar(ctx);
        try { System.setProperty("java.io.tmpdir", ctx.getCacheDir().getAbsolutePath()); } catch (Exception ignored) { }

        // 1. 读取 apk.json
        File specFile = findSpecFile(projectDir);
        JSONObject spec = parseSpecLenient(specFile);

        // 2. 收集 Java 源文件（先收集，便于 apk.json 缺失/损坏时从源码推导包名）
        File srcRoot = new File(projectDir, "src");
        List<File> javaFiles = new ArrayList<File>();
        collectJava(srcRoot.isDirectory() ? srcRoot : projectDir, javaFiles, projectDir);
        java.util.Collections.sort(javaFiles);
        if (javaFiles.isEmpty()) throw new Exception("项目里没有找到 .java 源文件（应放在 src/ 目录下），无法编译原生 APK。");
        String pkg = spec.optString("packageName", "").trim().toLowerCase(Locale.US);
        if (pkg.isEmpty()) pkg = spec.optString("package", "").trim().toLowerCase(Locale.US);
        if (pkg.isEmpty() || !pkg.matches("[a-z][a-z0-9_]*(\\.[a-z][a-z0-9_]*)+")) {
            String srcPkg = "";
            for (File jf : javaFiles) {
                Matcher m0 = PKG_PAT.matcher(readFile(jf));
                if (m0.find()) { srcPkg = m0.group(1); break; }
            }
            if (srcPkg.matches("[a-z][a-z0-9_]*(\\.[a-z][a-z0-9_]*)+")) pkg = srcPkg;
            else pkg = "com.aicouncil.app" + Math.abs(spec.optString("appName", "").hashCode() % 100000);
        }
        String appName = spec.optString("appName", "我的原生应用").trim();
        if (appName.isEmpty()) appName = "我的原生应用";
        int minSdk = Math.max(24, spec.optInt("minSdk", 24));
        int targetSdk = Math.max(minSdk, spec.optInt("targetSdk", 28));
        int versionCode = Math.max(1, spec.optInt("versionCode", 1));
        String versionName = spec.optString("versionName", "1.0").trim();

        // 收集 Activity 与 mainActivity
        List<String[]> actClasses = new ArrayList<String[]>(); // [fullClassName, shortClassName]
        for (File f : javaFiles) {
            String text = readFile(f);
            Matcher pm = PKG_PAT.matcher(text);
            String p = pm.find() ? pm.group(1) : pkg;
            Matcher am = ACT_PAT.matcher(text);
            while (am.find()) actClasses.add(new String[]{p + "." + am.group(1), am.group(1)});
        }
        String mainClass = spec.optString("mainActivity", "").trim();
        String mainFull = "";
        if (!mainClass.isEmpty()) {
            if (mainClass.indexOf('.') < 0) mainFull = pkg + "." + mainClass;
            else mainFull = mainClass.startsWith(".") ? pkg + mainClass : mainClass;
        } else if (!actClasses.isEmpty()) {
            for (String[] a : actClasses) if ("MainActivity".equals(a[1])) { mainFull = a[0]; break; }
            if (mainFull.isEmpty()) mainFull = actClasses.get(0)[0];
        }
        if (mainFull.isEmpty()) throw new Exception("没有找到继承 android.app.Activity 的主界面类，无法生成可启动的原生 APK。");

        // 3. ECJ 编译
        if (progress != null) progress.onStep("正在用 ECJ 编译 " + javaFiles.size() + " 个 Java 文件…");
        File workRoot = new File(projectDir, ".apkbuild");
        deleteRec(workRoot);
        //noinspection ResultOfMethodCallIgnored
        workRoot.mkdirs();
        try {
        File clsDir = new File(workRoot, "classes");
        //noinspection ResultOfMethodCallIgnored
        clsDir.mkdirs();
        StringWriter swOut = new StringWriter(), swErr = new StringWriter();
        PrintWriter pwOut = new PrintWriter(swOut, true), pwErr = new PrintWriter(swErr, true);
        List<String> args = new ArrayList<String>();
        args.add("-source"); args.add("1.8"); args.add("-target"); args.add("1.8");
        args.add("-encoding"); args.add("UTF-8");
        args.add("-proc:none"); args.add("-nowarn");
        args.add("-bootclasspath"); args.add(androidJar.getAbsolutePath());
        args.add("-d"); args.add(clsDir.getAbsolutePath());
        for (File jf : javaFiles) args.add(jf.getAbsolutePath());
        boolean ok;
        try {
            org.eclipse.jdt.internal.compiler.batch.Main ecj =
                    new org.eclipse.jdt.internal.compiler.batch.Main(pwOut, pwErr, false, null);
            ok = ecj.compile(args.toArray(new String[0]));
        } catch (Throwable t) {
            throw new Exception("Java 编译器执行异常：" + unwrap(t));
        } finally { pwOut.flush(); pwErr.flush(); }
        if (!ok) {
            throw new Exception("Java 编译未通过：\n" + compactErrors(swOut.toString() + "\n" + swErr.toString(), 3500));
        }

        // 4. D8 转 dex
        if (progress != null) progress.onStep("正在用 D8 生成 DEX 字节码…");
        File dexDir = new File(workRoot, "dex");
        //noinspection ResultOfMethodCallIgnored
        dexDir.mkdirs();
        List<String> classFiles = new ArrayList<String>();
        collectExt(clsDir, ".class", classFiles);
        if (classFiles.isEmpty()) throw new Exception("编译后没有生成任何 .class 文件");
        List<String> d8Args = new ArrayList<String>();
        d8Args.add("--lib"); d8Args.add(androidJar.getAbsolutePath());
        d8Args.add("--min-api"); d8Args.add(String.valueOf(minSdk));
        d8Args.add("--output"); d8Args.add(dexDir.getAbsolutePath());
        d8Args.addAll(classFiles);

        ByteArrayOutputStream d8Err = new ByteArrayOutputStream();
        PrintStream oldErr = System.err;
        PrintStream ps = new PrintStream(d8Err, true, "UTF-8");
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            System.setErr(ps);
            com.android.tools.r8.D8Command cmd = com.android.tools.r8.D8Command
                    .parse(d8Args.toArray(new String[0]), com.android.tools.r8.origin.Origin.root()).build();
            com.android.tools.r8.D8.run(cmd, pool);
        } catch (Throwable t) {
            String detail = d8Err.toString("UTF-8").trim();
            String msg = unwrap(t);
            String all = (detail.isEmpty() ? msg : msg + "\n" + detail);
            throw new Exception("DEX 转换失败：" + all.substring(0, Math.min(2500, all.length())));
        } finally {
            System.setErr(oldErr);
            ps.close();
            pool.shutdownNow();
        }

        // 5. 生成二进制清单并打包
        if (progress != null) progress.onStep("正在生成原生安装包并签名…");
        byte[] axml = buildManifest(pkg, appName, versionCode, versionName, minSdk, targetSdk, mainFull, spec, actClasses);
        ApkZip z = new ApkZip();
        z.add("AndroidManifest.xml", axml, false);
        File[] dexFiles = dexDir.listFiles();
        if (dexFiles != null) {
            java.util.Arrays.sort(dexFiles);
            for (File df : dexFiles) {
                if (df.isFile() && df.getName().endsWith(".dex")) z.add(df.getName(), readBytes(df), true);
            }
        }
        // 附带 assets 目录中的资源文件（可选）
        File assetDir = new File(projectDir, "assets");
        if (assetDir.isDirectory()) addAssetDir(z, assetDir, assetDir);

        byte[] unsigned = z.build();
        byte[] signed = V2Signer.sign(unsigned, SignerKey.privateKey(), SignerKey.certDer());

        String safeName = appName.replaceAll("[\\\\/:*?\"<>|]", "_").replaceAll("\\s+", "");
        if (safeName.length() > 30) safeName = safeName.substring(0, 30);
        File outApk = new File(projectDir, safeName + ".apk");
        FileOutputStream fos = new FileOutputStream(outApk);
        fos.write(signed);
        fos.close();

        Result r = new Result();
        r.apkFile = outApk; r.appName = appName; r.packageName = pkg; r.javaCount = javaFiles.size(); r.size = outApk.length();
        return r;
        } finally {
            // 无论编译成功或失败，都清理 .apkbuild 缓存目录，避免污染文件列表与导出 ZIP
            try { deleteRec(workRoot); } catch (Exception ignored) { }
        }
    }

    private static JSONObject parseSpecLenient(File specFile) {
        if (specFile == null || !specFile.isFile()) return new JSONObject();
        try {
            String raw = readFile(specFile).replace("\uFEFF", "").trim();
            if (raw.startsWith("```")) raw = raw.replaceAll("(?m)^```[^\\n]*", "").trim();
            StringBuilder sb = new StringBuilder();
            for (String ln : raw.split("\\n")) {
                if (!ln.trim().startsWith("//")) sb.append(ln).append('\n');
            }
            return new JSONObject(sb.toString().trim());
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    private static byte[] buildManifest(String pkg, String appName, int vc, String vn, int minSdk, int targetSdk, String mainFull, JSONObject spec, List<String[]> actClasses) {
        AxlWriter.Elem m = new AxlWriter.Elem("manifest").plain("package", pkg)
                .integer("versionCode", vc).str("versionName", vn);
        m.add(new AxlWriter.Elem("uses-sdk").integer("minSdkVersion", minSdk).integer("targetSdkVersion", targetSdk));
        List<String> perms = new ArrayList<String>();
        JSONArray pa = spec.optJSONArray("permissions");
        if (pa != null) for (int i = 0; i < pa.length(); i++) perms.add(pa.optString(i, ""));
        if (perms.isEmpty()) perms.add("android.permission.INTERNET");
        for (String p : perms) {
            p = p.trim();
            if (p.isEmpty()) continue;
            if (!p.contains(".")) p = "android.permission." + p.toUpperCase(Locale.US);
            m.add(new AxlWriter.Elem("uses-permission").str("name", p));
        }
        String th = spec.optString("theme", "dark").toLowerCase(Locale.US);
        int themeRes = "light".equals(th) ? 16974401 : ("fullscreen".equals(th) ? 16973834 : 16974121);
        AxlWriter.Elem app = new AxlWriter.Elem("application")
                .str("label", appName).ref("theme", themeRes)
                .bool("allowBackup", true).bool("hardwareAccelerated", true)
                .bool("usesCleartextTraffic", true);

        boolean mainAdded = false;
        // 显式声明 activities 数组（如提供）
        JSONArray acts = spec.optJSONArray("activities");
        if (acts != null) {
            for (int i = 0; i < acts.length(); i++) {
                Object o = acts.opt(i);
                String cn = "";
                boolean launcher = false;
                if (o instanceof JSONObject) {
                    cn = ((JSONObject) o).optString("name", "");
                    launcher = ((JSONObject) o).optBoolean("launcher", false);
                } else if (o instanceof String) cn = (String) o;
                if (cn.isEmpty()) continue;
                String full = cn.startsWith(".") ? pkg + cn : (cn.indexOf('.') < 0 ? pkg + "." + cn : cn);
                boolean isMain = full.equals(mainFull) || launcher;
                if (isMain && mainAdded) isMain = false;
                app.add(activityElem(full, isMain));
                if (isMain) mainAdded = true;
            }
        }
        // 自动补全源码中扫到的其余 Activity
        Set<String> addedNames = new HashSet<String>();
        for (String[] ac : actClasses) {
            if (ac[0].equals(mainFull)) { if (mainAdded) continue; }
            if (addedNames.contains(ac[0])) continue;
            addedNames.add(ac[0]);
            if (ac[0].equals(mainFull)) { app.add(activityElem(ac[0], true)); mainAdded = true; }
            else app.add(activityElem(ac[0], false));
        }
        if (!mainAdded) app.add(activityElem(mainFull, true));
        m.add(app);
        return new AxlWriter().buildManifest(m);
    }


    private static AxlWriter.Elem activityElem(String fullName, boolean launcher) {
        AxlWriter.Elem a = new AxlWriter.Elem("activity").str("name", fullName)
                .bool("exported", launcher)
                .integer("configChanges", 0x20 | 0x80 | 0x400);
        if (launcher) {
            AxlWriter.Elem f = new AxlWriter.Elem("intent-filter");
            f.add(new AxlWriter.Elem("action").str("name", "android.intent.action.MAIN"));
            f.add(new AxlWriter.Elem("category").str("name", "android.intent.category.LAUNCHER"));
            a.add(f);
        }
        return a;
    }

    private static void addAssetDir(ApkZip z, File dir, File base) {
        File[] fs = dir.listFiles();
        if (fs == null) return;
        for (File f : fs) {
            if (f.isDirectory()) addAssetDir(z, f, base);
            else {
                try {
                    String rel = base.toURI().relativize(f.toURI()).getPath();
                    z.add("assets/" + rel, readBytes(f), false);
                } catch (Exception ignored) { }
            }
        }
    }

    private static File findSpecFile(File projectDir) {
        File direct = new File(projectDir, "apk.json");
        if (direct.isFile()) return direct;
        File[] top = projectDir.listFiles();
        if (top != null) {
            for (File f : top) if (f.isFile() && f.getName().equalsIgnoreCase("apk.json")) return f;
        }
        return findNamed(projectDir);
    }

    private static File findNamed(File dir) {
        File[] fs = dir.listFiles();
        if (fs == null) return null;
        for (File f : fs) {
            if (f.getName().startsWith(".")) continue;
            if (f.isFile() && f.getName().equalsIgnoreCase("apk.json")) return f;
            if (f.isDirectory()) {
                File r = findNamed(f);
                if (r != null) return r;
            }
        }
        return null;
    }

    private static void collectJava(File dir, List<File> out, File root) {
        File[] fs = dir.listFiles();
        if (fs == null) return;
        for (File f : fs) {
            if (f.getName().startsWith(".")) continue;
            if (f.isDirectory()) collectJava(f, out, root);
            else if (f.getName().endsWith(".java")) out.add(f);
        }
    }

    private static void collectExt(File dir, String ext, List<String> out) {
        File[] fs = dir.listFiles();
        if (fs == null) return;
        for (File f : fs) {
            if (f.isDirectory()) collectExt(f, ext, out);
            else if (f.getName().endsWith(ext)) out.add(f.getAbsolutePath());
        }
    }

    private static String compactErrors(String raw, int max) {
        StringBuilder sb = new StringBuilder();
        try {
            BufferedReader br = new BufferedReader(new StringReader(raw));
            String line;
            while ((line = br.readLine()) != null) {
                if (line.trim().isEmpty() || line.startsWith("Note:") || line.startsWith("----------")) continue;
                sb.append(line).append('\n');
                if (sb.length() >= max) break;
            }
        } catch (Exception ignored) { }
        String s = sb.length() > 0 ? sb.toString().trim() : raw.trim();
        return s.length() > max ? s.substring(0, max) + "…" : s;
    }

    private static String unwrap(Throwable t) {
        Throwable cur = t;
        String last = t.toString();
        int depth = 0;
        while (cur != null && depth++ < 8) {
            String m = cur.getMessage();
            if (m != null && !m.trim().isEmpty()) last = m.trim();
            cur = cur.getCause();
        }
        return last.length() > 1200 ? last.substring(0, 1200) + "…" : last;
    }

    private static void deleteRec(File f) {
        if (!f.exists()) return;
        if (f.isDirectory()) {
            File[] fs = f.listFiles();
            if (fs != null) for (File c : fs) deleteRec(c);
        }
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }

    private static byte[] readBytes(File f) throws Exception {
        FileInputStream in = new FileInputStream(f);
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
        in.close();
        return bos.toByteArray();
    }

    private static String readFile(File f) throws Exception {
        return new String(readBytes(f), "UTF-8");
    }
}
