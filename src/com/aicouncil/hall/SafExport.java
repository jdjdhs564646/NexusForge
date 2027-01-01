package com.aicouncil.hall;

import android.content.ContentResolver;
import android.content.Context;
import android.net.Uri;
import android.provider.DocumentsContract;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/** 通过系统文件选择器（SAF）把整个项目文件夹导出到用户指定的位置（如「下载」）。 */
public class SafExport {

    /** 返回成功写入的文件数。 */
    public static int export(Context ctx, Uri treeUri, File projectDir, String folderName) throws Exception {
        ContentResolver cr = ctx.getContentResolver();
        String rootDocId = DocumentsContract.getTreeDocumentId(treeUri);
        Uri rootDoc = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId);
        String name = FileStore.sanitize(folderName == null || folderName.isEmpty() ? "AI议事厅成果" : folderName).replace('/', '_');
        if (name.length() > 32) name = name.substring(0, 32);
        Uri parent = null;
        try {
            parent = DocumentsContract.createDocument(cr, rootDoc, DocumentsContract.Document.MIME_TYPE_DIR, name);
        } catch (Exception ignored) { }
        if (parent == null) parent = rootDoc;
        return copyDir(cr, projectDir, parent);
    }

    private static int copyDir(ContentResolver cr, File dir, Uri parentDoc) throws Exception {
        int count = 0;
        File[] fs = dir.listFiles();
        if (fs == null) return 0;
        for (File f : fs) {
            if (f.getName().startsWith(".")) continue;
            if (f.isDirectory()) {
                Uri sub = null;
                try {
                    sub = DocumentsContract.createDocument(cr, parentDoc, DocumentsContract.Document.MIME_TYPE_DIR, f.getName());
                } catch (Exception ignored) { }
                if (sub != null) count += copyDir(cr, f, sub);
            } else {
                if ("meta.json".equals(f.getName())) continue;
                Uri doc = DocumentsContract.createDocument(cr, parentDoc, FileStore.mimeOf(f.getName()), f.getName());
                if (doc == null) throw new IOException("无法创建文件：" + f.getName());
                OutputStream os = cr.openOutputStream(doc);
                if (os == null) throw new IOException("无法写入文件：" + f.getName());
                InputStream is = new FileInputStream(f);
                try {
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = is.read(buf)) > 0) os.write(buf, 0, n);
                    os.flush();
                } finally {
                    try { is.close(); } catch (Exception ignored) { }
                    try { os.close(); } catch (Exception ignored) { }
                }
                count++;
            }
        }
        return count;
    }
}
