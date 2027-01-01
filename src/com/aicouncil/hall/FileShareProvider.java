package com.aicouncil.hall;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;
import java.util.List;

/** 极简 ContentProvider：把应用专属目录里的产出文件以 content:// 形式分享给其他应用。 */
public class FileShareProvider extends ContentProvider {

    public static final String AUTHORITY = "com.aicouncil.hall.files";

    /** rootName: "projects" 或 "exports"；relPath 为相对该根目录的路径（可含 /）。 */
    public static Uri uriFor(Context ctx, String rootName, String relPath) {
        Uri.Builder b = new Uri.Builder().scheme("content").authority(AUTHORITY).appendPath(rootName);
        String[] parts = relPath.split("/");
        for (String p : parts) if (!p.isEmpty()) b.appendPath(p);
        return b.build();
    }

    private static File base(Context c) {
        File b = c.getExternalFilesDir(null);
        return b != null ? b : c.getFilesDir();
    }

    private File resolve(Uri uri) throws FileNotFoundException {
        List<String> segs = uri.getPathSegments();
        if (segs == null || segs.size() < 2) throw new FileNotFoundException("bad uri");
        String root = segs.get(0);
        if (!"projects".equals(root) && !"exports".equals(root)) throw new FileNotFoundException("bad root");
        StringBuilder rel = new StringBuilder();
        for (int i = 1; i < segs.size(); i++) {
            if (i > 1) rel.append('/');
            rel.append(segs.get(i));
        }
        String safe = FileStore.sanitize(rel.toString());
        try {
            File baseDir = new File(base(getContext()), root).getCanonicalFile();
            File f = new File(baseDir, safe).getCanonicalFile();
            if (!f.getPath().startsWith(baseDir.getPath() + File.separator)) throw new FileNotFoundException("escaped");
            if (!f.isFile()) throw new FileNotFoundException("not found");
            return f;
        } catch (Exception e) {
            throw new FileNotFoundException(e.getMessage());
        }
    }

    @Override public boolean onCreate() { return true; }

    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        try {
            File f = resolve(uri);
            String[] cols = projection != null ? projection : new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
            MatrixCursor c = new MatrixCursor(cols, 1);
            Object[] row = new Object[cols.length];
            for (int i = 0; i < cols.length; i++) {
                if (OpenableColumns.DISPLAY_NAME.equals(cols[i])) row[i] = f.getName();
                else if (OpenableColumns.SIZE.equals(cols[i])) row[i] = f.length();
                else row[i] = null;
            }
            c.addRow(row);
            return c;
        } catch (Exception e) {
            return null;
        }
    }

    @Override public String getType(Uri uri) {
        try {
            return FileStore.mimeOf(resolve(uri).getName());
        } catch (Exception e) {
            return "application/octet-stream";
        }
    }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        File f = resolve(uri);
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override public Uri insert(Uri uri, ContentValues values) { return null; }

    @Override public int delete(Uri uri, String selection, String[] selectionArgs) { return 0; }

    @Override public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) { return 0; }
}
