package com.novel.writer;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.util.List;

/**
 * 只读的文件出口：把「更新下载的 APK」和「自构建的安装包」以 content:// 交给系统安装器。
 * 只认应用自己的外部目录与缓存目录，路径越界一律拒绝；不需要任何第三方依赖。
 */
public class ApkProvider extends ContentProvider {

    public static final String AUTH = "com.novel.writer.apk";

    /** 给某个 APK 生成 content:// 地址；不在允许目录里就返回 null */
    public static Uri uriFor(Context ctx, File apk) {
        if (ctx == null || apk == null) return null;
        try {
            String path = apk.getCanonicalPath();
            File ext = ctx.getExternalFilesDir(null);
            if (ext != null) {
                String base = ext.getCanonicalPath();
                if (path.startsWith(base + "/")) {
                    return Uri.parse("content://" + AUTH + "/f/" + Uri.encode(path.substring(base.length() + 1)));
                }
            }
            String cache = ctx.getCacheDir().getCanonicalPath();
            if (path.startsWith(cache + "/")) {
                return Uri.parse("content://" + AUTH + "/c/" + Uri.encode(path.substring(cache.length() + 1)));
            }
        } catch (Exception ignore) { }
        return null;
    }

    private File resolve(Uri uri) {
        List<String> seg = uri.getPathSegments();
        if (seg.size() < 2) return null;
        String kind = seg.get(0);
        StringBuilder sb = new StringBuilder();
        for (int i = 1; i < seg.size(); i++) {
            if (i > 1) sb.append('/');
            sb.append(seg.get(i));
        }
        String rel = sb.toString();
        File base;
        if ("f".equals(kind)) base = getContext().getExternalFilesDir(null);
        else if ("c".equals(kind)) base = getContext().getCacheDir();
        else return null;
        if (base == null) return null;
        try {
            File f = new File(base, rel);
            String can = f.getCanonicalPath();
            String root = base.getCanonicalPath();
            if (!can.equals(root) && !can.startsWith(root + "/")) return null;   // 防越权
            return f;
        } catch (Exception e) {
            return null;
        }
    }

    @Override public boolean onCreate() { return true; }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws java.io.FileNotFoundException {
        File f = resolve(uri);
        if (f == null || !f.exists()) throw new java.io.FileNotFoundException(String.valueOf(uri));
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override public String getType(Uri uri) { return "application/vnd.android.package-archive"; }

    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] args, String sort) {
        File f = resolve(uri);
        if (f == null) return null;
        String[] cols = projection != null ? projection
                : new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        MatrixCursor c = new MatrixCursor(new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE});
        c.addRow(new Object[]{f.getName(), f.length()});
        return c;
    }

    @Override public Uri insert(Uri uri, ContentValues values) { return null; }
    @Override public int delete(Uri uri, String selection, String[] args) { return 0; }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] args) { return 0; }
}