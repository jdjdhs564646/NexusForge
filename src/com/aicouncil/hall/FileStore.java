package com.aicouncil.hall;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** 议事产出文件存储：应用专属目录下按项目分文件夹，支持读取、删除、ZIP 打包。 */
public class FileStore {

    private final File root;     // .../files/projects
    private final File exports;  // .../files/exports
    private final File base;     // .../files

    public FileStore(Context ctx) {
        File b = ctx.getExternalFilesDir(null);
        if (b == null) b = ctx.getFilesDir();
        base = b;
        root = new File(base, "projects");
        exports = new File(base, "exports");
        //noinspection ResultOfMethodCallIgnored
        root.mkdirs();
        //noinspection ResultOfMethodCallIgnored
        exports.mkdirs();
    }

    public File baseDir() { return base; }
    public File exportsDir() { return exports; }

    // ---------------- 路径与类型 ----------------

    public static String sanitize(String rel) {
        if (rel == null) return "未命名.txt";
        rel = rel.replace('\\', '/').replace("\u00A0", " ").trim();
        // 去掉包裹的 markdown 反引号 / 引号 / 列表符
        for (int i = 0; i < 3; i++) {
            if (rel.startsWith("`") || rel.startsWith("\"") || rel.startsWith("'")) rel = rel.substring(1).trim();
            if (rel.startsWith("- ")) rel = rel.substring(2).trim();
            if (rel.startsWith("./")) rel = rel.substring(2);
        }
        if (rel.endsWith("`") || rel.endsWith("\"")) rel = rel.substring(0, rel.length() - 1).trim();
        String[] parts = rel.split("/");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            p = p.trim();
            if (p.isEmpty() || p.equals(".") || p.equals("..")) continue;
            p = p.replaceAll("[\\x00-\\x1f\\x7f:*?\"<>|]", "_");
            // Windows 风格盘符之类的前缀清理
            if (p.matches("^[A-Za-z]:$")) continue;
            if (p.length() > 80) {
                int dot = p.lastIndexOf('.');
                String ext = (dot > 0 && p.length() - dot <= 8) ? p.substring(dot) : "";
                p = p.substring(0, Math.max(1, 80 - ext.length())) + ext;
            }
            if (p.isEmpty()) continue;
            if (sb.length() > 0) sb.append('/');
            sb.append(p);
        }
        if (sb.length() == 0) sb.append("未命名.txt");
        if ("meta.json".equals(sb.toString())) sb.insert(0, "output/");
        return sb.toString();
    }

    public static String extOf(String path) {
        if (path == null) return "";
        String name = path;
        int slash = name.lastIndexOf('/');
        if (slash >= 0) name = name.substring(slash + 1);
        int dot = name.lastIndexOf('.');
        if (dot <= 0 || dot == name.length() - 1) return "";
        return name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    public static String mimeOf(String path) {
        String e = extOf(path);
        switch (e) {
            case "md": case "markdown": return "text/plain";
            case "markdown_mime_unused": return "text/markdown";
            case "txt": case "log": return "text/plain";
            case "html": case "htm": return "text/html";
            case "css": return "text/css";
            case "js": case "mjs": return "application/javascript";
            case "json": return "application/json";
            case "csv": return "text/csv";
            case "xml": return "text/xml";
            case "svg": return "image/svg+xml";
            case "png": return "image/png";
            case "jpg": case "jpeg": return "image/jpeg";
            case "webp": return "image/webp";
            case "pdf": return "application/pdf";
            case "apk": return "application/vnd.android.package-archive";
            case "zip": return "application/zip";
            case "py": return "text/x-python";
            case "java": return "text/x-java";
            case "kt": return "text/x-kotlin";
            case "sh": return "text/x-shellscript";
            case "yaml": case "yml": return "text/yaml";
            case "sql": return "application/sql";
            case "wav": return "audio/wav";
            case "mp3": return "audio/mpeg";
            case "m4a": return "audio/mp4";
            case "ogg": return "audio/ogg";
            default: return "application/octet-stream";
        }
    }

    // ---------------- 项目 ----------------

    public File projectDir(String id) throws IOException {
        if (id == null || id.isEmpty() || id.contains("/") || id.contains("\\") || id.contains("..")) {
            throw new IOException("非法的项目 ID");
        }
        File d = new File(root, id);
        if (!d.exists() && !d.mkdirs()) throw new IOException("无法创建项目目录");
        return d;
    }

    public String createProject(String title, String topic) {
        String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        String id = "p" + stamp + "_" + Integer.toHexString(new Random().nextInt(0xFFF) + 0x100);
        try {
            File d = projectDir(id);
            JSONObject meta = new JSONObject();
            meta.put("id", id);
            meta.put("title", title == null || title.trim().isEmpty() ? "未命名议事" : title.trim());
            meta.put("topic", topic == null ? "" : topic);
            meta.put("createdAt", System.currentTimeMillis());
            meta.put("updatedAt", System.currentTimeMillis());
            writeText(new File(d, "meta.json"), meta.toString());
        } catch (Exception ignored) { }
        return id;
    }

    public JSONObject meta(String id) {
        JSONObject fallback = new JSONObject();
        try {
            File d = projectDir(id);
            File mf = new File(d, "meta.json");
            if (mf.exists()) return new JSONObject(readText(mf));
        } catch (Exception ignored) { }
        try {
            fallback.put("id", id);
            fallback.put("title", "未命名议事");
            fallback.put("topic", "");
            fallback.put("createdAt", 0);
            fallback.put("updatedAt", 0);
        } catch (Exception ignored) { }
        return fallback;
    }

    public void updateMeta(String id, String key, String value) {
        try {
            JSONObject m = meta(id);
            m.put(key, value);
            m.put("updatedAt", System.currentTimeMillis());
            writeText(new File(projectDir(id), "meta.json"), m.toString());
        } catch (Exception ignored) { }
    }

    public List<JSONObject> listProjects() {
        final List<JSONObject> out = new ArrayList<JSONObject>();
        File[] dirs = root.listFiles();
        if (dirs == null) return out;
        for (File d : dirs) {
            if (!d.isDirectory()) continue;
            JSONObject m = meta(d.getName());
            List<JSONObject> files = listFiles(d.getName());
            long size = 0;
            for (JSONObject f : files) size += f.optLong("size");
            try {
                m.put("fileCount", files.size());
                m.put("size", size);
            } catch (Exception ignored) { }
            out.add(m);
        }
        Collections.sort(out, new Comparator<JSONObject>() {
            @Override public int compare(JSONObject a, JSONObject b) {
                long ta = a.optLong("createdAt"), tb = b.optLong("createdAt");
                return Long.compare(tb, ta);
            }
        });
        return out;
    }

    public boolean deleteProject(String id) {
        try {
            return deleteRec(projectDir(id));
        } catch (Exception e) {
            return false;
        }
    }

    // ---------------- 文件 ----------------

    public JSONObject saveFile(String projectId, String relPath, String content) throws IOException {
        String path = sanitize(relPath);
        File f = new File(projectDir(projectId), path);
        File parent = f.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) throw new IOException("无法创建目录");
        byte[] data = (content == null ? "" : content).getBytes(StandardCharsets.UTF_8);
        FileOutputStream fos = new FileOutputStream(f);
        fos.write(data);
        fos.close();
        JSONObject r = new JSONObject();
        try {
            r.put("path", path);
            r.put("size", data.length);
        } catch (Exception ignored) { }
        return r;
    }

    public String readFile(String projectId, String relPath, int maxChars) {
        try {
            File f = new File(projectDir(projectId), sanitize(relPath));
            if (!f.exists() || !f.isFile()) return "";
            String s = readText(f);
            if (maxChars > 0 && s.length() > maxChars) {
                s = s.substring(0, maxChars) + "\n\n…（内容较长，已截断预览，全文共 " + s.length() + " 字）";
            }
            return s;
        } catch (Exception e) {
            return "";
        }
    }

    public List<JSONObject> listFiles(String projectId) {
        List<JSONObject> out = new ArrayList<JSONObject>();
        try {
            File d = projectDir(projectId);
            collect(d, "", out);
        } catch (Exception ignored) { }
        Collections.sort(out, new Comparator<JSONObject>() {
            @Override public int compare(JSONObject a, JSONObject b) {
                String pa = a.optString("path"), pb = b.optString("path");
                boolean da = pa.contains("/"), db = pb.contains("/");
                if (da != db) return da ? 1 : -1;
                return pa.compareToIgnoreCase(pb);
            }
        });
        return out;
    }

    private void collect(File dir, String prefix, List<JSONObject> out) {
        File[] fs = dir.listFiles();
        if (fs == null) return;
        for (File f : fs) {
            if (f.getName().startsWith(".")) continue;
            if (f.isDirectory()) {
                collect(f, prefix + f.getName() + "/", out);
            } else {
                String rel = prefix + f.getName();
                if ("meta.json".equals(rel)) continue;
                JSONObject o = new JSONObject();
                try {
                    o.put("path", rel);
                    o.put("size", f.length());
                } catch (Exception ignored) { }
                out.add(o);
            }
        }
    }

    public boolean deleteFile(String projectId, String relPath) {
        try {
            File f = new File(projectDir(projectId), sanitize(relPath));
            return f.isFile() && f.delete();
        } catch (Exception e) {
            return false;
        }
    }

    public File zipProject(String projectId) throws IOException {
        File dir = projectDir(projectId);
        String title = meta(projectId).optString("title", "议事成果");
        String name = sanitize(title).replace('/', '_');
        if (name.length() > 40) name = name.substring(0, 40);
        String baseName = name;
        int seq = 2;
        File zip = new File(exports, baseName + ".zip");
        while (zip.exists()) zip = new File(exports, baseName + "-" + (seq++) + ".zip");
        ZipOutputStream zos = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(zip)), StandardCharsets.UTF_8);
        try {
            zipDir(dir, dir, zos);
        } finally {
            zos.close();
        }
        return zip;
    }

    private void zipDir(File baseDir, File dir, ZipOutputStream zos) throws IOException {
        File[] fs = dir.listFiles();
        if (fs == null) return;
        for (File f : fs) {
            if (f.getName().startsWith(".")) continue;
            if (f.isDirectory()) {
                zipDir(baseDir, f, zos);
            } else {
                if ("meta.json".equals(f.getName())) continue;
                String rel = baseDir.toURI().relativize(f.toURI()).getPath();
                ZipEntry e = new ZipEntry(rel);
                e.setTime(f.lastModified());
                zos.putNextEntry(e);
                FileInputStream fis = new FileInputStream(f);
                try {
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = fis.read(buf)) > 0) zos.write(buf, 0, n);
                } finally {
                    fis.close();
                }
                zos.closeEntry();
            }
        }
    }

    // ---------------- IO ----------------

    public static String readText(File f) throws IOException {
        FileInputStream fis = new FileInputStream(f);
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = fis.read(buf)) > 0) bos.write(buf, 0, n);
            return new String(bos.toByteArray(), StandardCharsets.UTF_8);
        } finally {
            fis.close();
        }
    }

    public static void writeText(File f, String text) throws IOException {
        File parent = f.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();
        OutputStream os = new FileOutputStream(f);
        try {
            os.write(text.getBytes(StandardCharsets.UTF_8));
        } finally {
            os.close();
        }
    }

    private static boolean deleteRec(File f) {
        if (f.isDirectory()) {
            File[] fs = f.listFiles();
            if (fs != null) for (File c : fs) deleteRec(c);
        }
        return f.delete();
    }

    public static String humanSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        double kb = bytes / 1024.0;
        if (kb < 1024) return String.format(Locale.US, "%.1f KB", kb);
        return String.format(Locale.US, "%.2f MB", kb / 1024.0);
    }

    public static String fmtTime(long millis) {
        if (millis <= 0) return "";
        return new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(new Date(millis));
    }
}
