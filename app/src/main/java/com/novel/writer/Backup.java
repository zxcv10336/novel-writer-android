package com.novel.writer;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * 整机备份 / 恢复。
 * 备份包是一个 zip，装进去的东西：本地数据库（作品、对话、拆书结果）、全部 SharedPreferences
 * （AI 配置、账号、Skill 开关、投稿目标、主题、脚本参数…）、files/ 下的 Skill 与素材、
 * 外部目录里的拆文库 / 导出 / 文档。换手机装同一个 APK，选这个 zip 恢复，进度就接上了。
 */
public class Backup {

    public static final String APP_ID = "com.novel.writer";
    public static final int FORMAT = 1;

    public interface Progress {
        void onStep(String s);
    }

    public static class Info {
        public File file;
        public String name = "";
        public long size;
        public int novels;
        public int chars;
        public int skills;
        public int files;
        public String publicPath = "";
        public String error = "";
        public boolean ok;
        public String version = "";
    }

    // ======================= 备份 =======================

    public static Info backup(Context ctx, Progress p) {
        Info info = new Info();
        File tmp = null;
        try {
            step(p, "读取本地数据…");
            AppState.Settings st = AppState.get().settings;
            List<AppDB.Novel> ns = AppDB.get(ctx).getNovels();
            info.novels = ns.size();
            for (AppDB.Novel n : ns) info.chars += n.chars;
            List<SkillLibrary.Imported> imps = SkillLibrary.imported();
            info.skills = imps.size();

            String ver = "";
            int code = 0;
            try {
                android.content.pm.PackageInfo pi = ctx.getPackageManager()
                        .getPackageInfo(ctx.getPackageName(), 0);
                ver = pi.versionName;
                code = pi.versionCode;
            } catch (Exception ignore) {
            }
            info.version = ver;

            File dir = new File(ctx.getExternalFilesDir(null), "backup");
            if (!dir.exists()) dir.mkdirs();
            String name = "小说写作助手_备份_" + new SimpleDateFormat("yyyyMMdd_HHmm", Locale.CHINA)
                    .format(new Date()) + ".zip";
            tmp = new File(dir, name);

            step(p, "打包数据库…");
            int fc = 0;
            ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(tmp));
            zos.setLevel(6);

            // 1 数据库（含 wal / shm，避免漏掉未合并的写入）
            File dbDir = new File(ctx.getApplicationInfo().dataDir, "databases");
            for (String dn : new String[]{"novel_writer.db", "novel_writer.db-wal", "novel_writer.db-shm"}) {
                File f = new File(dbDir, dn);
                if (f.exists()) {
                    zipFile(zos, f, "db/" + dn);
                    fc++;
                }
            }

            // 2 偏好设置
            step(p, "打包设置与账号…");
            File prefDir = new File(ctx.getApplicationInfo().dataDir, "shared_prefs");
            File[] pfs = prefDir.listFiles();
            if (pfs != null) {
                for (File f : pfs) {
                    if (!f.getName().endsWith(".xml")) continue;
                    zipFile(zos, f, "prefs/" + f.getName());
                    fc++;
                }
            }

            // 3 files/（Skill、头像、壁纸等）
            step(p, "打包 Skill 与素材…");
            collect(zos, ctx.getFilesDir(), "files", info, 0);

            // 4 外部目录：拆文库 / 导出 / 文档
            step(p, "打包拆文库与导出…");
            File ext = ctx.getExternalFilesDir(null);
            if (ext != null) {
                File[] kids = ext.listFiles();
                if (kids != null) {
                    for (File k : kids) {
                        if (k.getName().equals("logs") || k.getName().equals("backup")) continue;
                        if (k.isDirectory()) collect(zos, k, "ext/" + k.getName(), info, 0);
                        else {
                            zipFile(zos, k, "ext/" + k.getName());
                            info.files++;
                        }
                    }
                }
            }

            // 5 说明文件
            JSONObject meta = new JSONObject();
            meta.put("app", APP_ID);
            meta.put("format", FORMAT);
            meta.put("versionName", ver);
            meta.put("versionCode", code);
            meta.put("time", System.currentTimeMillis());
            meta.put("device", Build.MANUFACTURER + " " + Build.MODEL);
            meta.put("novels", info.novels);
            meta.put("chars", info.chars);
            meta.put("skills", info.skills);
            meta.put("files", info.files);
            meta.put("penName", st.penName == null ? "" : st.penName);
            zos.putNextEntry(new ZipEntry("meta.json"));
            zos.write(meta.toString(2).getBytes("UTF-8"));
            zos.closeEntry();
            zos.close();

            info.file = tmp;
            info.name = name;
            info.size = tmp.length();
            info.ok = true;

            // 6 再往「下载」里放一份：卸载重装、换手机都还在
            step(p, "复制到下载目录…");
            info.publicPath = copyToDownloads(ctx, tmp, name);
            return info;
        } catch (Exception e) {
            info.ok = false;
            info.error = e.getClass().getSimpleName() + "：" + e.getMessage();
            if (tmp != null && tmp.exists()) tmp.delete();
            return info;
        }
    }

    private static void collect(ZipOutputStream zos, File dir, String prefix, Info info, int depth) throws Exception {
        if (depth > 8) return;
        File[] fs = dir.listFiles();
        if (fs == null) return;
        for (File f : fs) {
            if (f.getName().equals(".selfcheck.tmp")) continue;
            if (f.isDirectory()) collect(zos, f, prefix + "/" + f.getName(), info, depth + 1);
            else {
                zipFile(zos, f, prefix + "/" + f.getName());
                info.files++;
            }
        }
    }

    private static void zipFile(ZipOutputStream zos, File f, String entry) throws Exception {
        ZipEntry ze = new ZipEntry(entry);
        ze.setTime(f.lastModified());
        zos.putNextEntry(ze);
        FileInputStream fis = new FileInputStream(f);
        byte[] buf = new byte[8192];
        int n;
        while ((n = fis.read(buf)) > 0) zos.write(buf, 0, n);
        fis.close();
        zos.closeEntry();
    }

    /** 备份文件写进系统「下载/小说写作助手备份」，不依赖权限：29+ 走 MediaStore，以下走公共目录 */
    private static String copyToDownloads(Context ctx, File src, String name) {
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                ContentResolver cr = ctx.getContentResolver();
                ContentValues v = new ContentValues();
                v.put(MediaStore.Downloads.DISPLAY_NAME, name);
                v.put(MediaStore.Downloads.MIME_TYPE, "application/zip");
                v.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/小说写作助手备份");
                v.put(MediaStore.Downloads.IS_PENDING, 1);
                Uri uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
                if (uri == null) return "";
                OutputStream os = cr.openOutputStream(uri);
                FileInputStream fis = new FileInputStream(src);
                byte[] buf = new byte[8192];
                int n;
                while ((n = fis.read(buf)) > 0) os.write(buf, 0, n);
                fis.close();
                os.close();
                v.clear();
                v.put(MediaStore.Downloads.IS_PENDING, 0);
                cr.update(uri, v, null, null);
                return "下载/小说写作助手备份/" + name;
            }
            File pub = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    "小说写作助手备份");
            if (!pub.exists()) pub.mkdirs();
            File out = new File(pub, name);
            FileInputStream fis = new FileInputStream(src);
            FileOutputStream fos = new FileOutputStream(out);
            byte[] buf = new byte[8192];
            int n;
            while ((n = fis.read(buf)) > 0) fos.write(buf, 0, n);
            fis.close();
            fos.close();
            return out.getAbsolutePath();
        } catch (Exception e) {
            return "";
        }
    }

    // ======================= 恢复 =======================

    public static Info restore(Context ctx, Uri uri, Progress p) {
        Info info = new Info();
        File work = new File(ctx.getCacheDir(), "restore");
        try {
            step(p, "读取备份包…");
            if (work.exists()) deleteAll(work);
            work.mkdirs();
            File zip = new File(work, "restore.zip");
            InputStream is = ctx.getContentResolver().openInputStream(uri);
            if (is == null) {
                info.error = "打不开这个文件";
                return info;
            }
            FileOutputStream fos = new FileOutputStream(zip);
            byte[] buf = new byte[8192];
            int n;
            while ((n = is.read(buf)) > 0) fos.write(buf, 0, n);
            is.close();
            fos.close();
            return restoreZip(ctx, zip, p);
        } catch (Exception e) {
            info.error = e.getClass().getSimpleName() + "：" + e.getMessage();
            return info;
        }
    }

    /** 直接用一个本地文件恢复（随包种子、下载目录里的备份都走这里） */
    public static Info restoreFromFile(Context ctx, File zip, Progress p) {
        return restoreZip(ctx, zip, p);
    }

    /** 用一条输入流恢复（APK 里的 assets 种子） */
    public static Info restoreFromStream(Context ctx, InputStream in, Progress p) {
        Info info = new Info();
        File work = new File(ctx.getCacheDir(), "restore");
        try {
            step(p, "读取随包数据…");
            if (work.exists()) deleteAll(work);
            work.mkdirs();
            File zip = new File(work, "restore.zip");
            FileOutputStream fos = new FileOutputStream(zip);
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) fos.write(buf, 0, n);
            in.close();
            fos.close();
            return restoreZip(ctx, zip, p);
        } catch (Exception e) {
            info.error = e.getClass().getSimpleName() + "：" + e.getMessage();
            return info;
        }
    }

    private static Info restoreZip(Context ctx, File zip, Progress p) {
        Info info = new Info();
        File work = zip.getParentFile() == null ? new File(ctx.getCacheDir(), "restore") : zip.getParentFile();
        try {
            if (!zip.exists() || zip.length() < 1024) {
                info.error = "文件太小，不像备份包";
                return info;
            }
            info.size = zip.length();

            step(p, "解压并校验…");
            File unpack = new File(work, "unpack");
            if (unpack.exists()) deleteAll(unpack);
            unpack.mkdirs();
            int entries = unzip(zip, unpack);
            if (entries <= 0) {
                info.error = "备份包是空的或已损坏";
                return info;
            }

            File metaF = new File(unpack, "meta.json");
            if (!metaF.exists()) {
                info.error = "不是本软件的备份包（缺 meta.json）";
                return info;
            }
            JSONObject meta = new JSONObject(readAll(metaF));
            if (!APP_ID.equals(meta.optString("app"))) {
                info.error = "备份来自其他应用：" + meta.optString("app");
                return info;
            }
            if (meta.optInt("format", 0) > FORMAT) {
                info.error = "备份格式比当前版本新，请先升级软件";
                return info;
            }
            info.version = meta.optString("versionName");
            info.novels = meta.optInt("novels");
            info.chars = meta.optInt("chars");
            info.skills = meta.optInt("skills");

            File unpackDb = new File(unpack, "db/novel_writer.db");
            if (!unpackDb.exists()) {
                info.error = "备份里没有数据库，无法恢复";
                return info;
            }

            step(p, "写入数据库…");
            AppDB.closeAndReset(ctx);
            File dbDir = new File(ctx.getApplicationInfo().dataDir, "databases");
            if (!dbDir.exists()) dbDir.mkdirs();
            new File(dbDir, "novel_writer.db-wal").delete();
            new File(dbDir, "novel_writer.db-shm").delete();
            copyFile(unpackDb, new File(dbDir, "novel_writer.db"));

            step(p, "恢复设置与账号…");
            File prefDir = new File(ctx.getApplicationInfo().dataDir, "shared_prefs");
            File[] olds = prefDir.listFiles();
            if (olds != null) for (File f : olds) if (f.getName().endsWith(".xml")) f.delete();
            File[] pfs = new File(unpack, "prefs").listFiles();
            if (pfs != null) {
                for (File f : pfs) {
                    if (!f.getName().endsWith(".xml")) continue;
                    copyFile(f, new File(prefDir, f.getName()));
                }
            }

            step(p, "恢复 Skill 与素材…");
            File unpackFiles = new File(unpack, "files");
            if (unpackFiles.exists()) {
                File filesDir = ctx.getFilesDir();
                File[] olds2 = filesDir.listFiles();
                if (olds2 != null) for (File f : olds2) deleteAll(f);
                copyDir(unpackFiles, filesDir);
            }

            step(p, "恢复拆文库与导出…");
            File unpackExt = new File(unpack, "ext");
            File extDir = ctx.getExternalFilesDir(null);
            if (unpackExt.exists() && extDir != null) {
                if (!extDir.exists()) extDir.mkdirs();
                copyDir(unpackExt, extDir);
            }

            deleteAll(work);
            info.ok = true;
            return info;
        } catch (Exception e) {
            info.error = e.getClass().getSimpleName() + "：" + e.getMessage();
            return info;
        }
    }

    /** 在「下载」和本应用 backup 目录里找可用的备份，按时间倒序 */
    public static List<Object[]> findBackups(Context ctx) {
        List<Object[]> out = new ArrayList<>();
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                ContentResolver cr = ctx.getContentResolver();
                android.database.Cursor c = cr.query(MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                        new String[]{MediaStore.Downloads._ID, MediaStore.Downloads.DISPLAY_NAME,
                                MediaStore.Downloads.SIZE, MediaStore.Downloads.DATE_ADDED},
                        MediaStore.Downloads.DISPLAY_NAME + " LIKE ?",
                        new String[]{"小说写作助手_备份_%"}, MediaStore.Downloads.DATE_ADDED + " DESC");
                if (c != null) {
                    while (c.moveToNext() && out.size() < 8) {
                        long id = c.getLong(0);
                        Uri u = android.content.ContentUris.withAppendedId(
                                MediaStore.Downloads.EXTERNAL_CONTENT_URI, id);
                        out.add(new Object[]{c.getString(1), u, c.getLong(2), c.getLong(3) * 1000L});
                    }
                    c.close();
                }
            }
        } catch (Exception ignore) {
        }
        try {
            File dir = new File(ctx.getExternalFilesDir(null), "backup");
            File[] fs = dir.listFiles();
            if (fs != null) {
                java.util.Arrays.sort(fs, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
                for (File f : fs) {
                    if (!f.getName().endsWith(".zip")) continue;
                    if (out.size() >= 8) break;
                    out.add(new Object[]{f.getName(), Uri.fromFile(f), f.length(), f.lastModified()});
                }
            }
        } catch (Exception ignore) {
        }
        return out;
    }

    /** 重建任务栈后杀掉进程，让 SharedPreferences 从磁盘重读 */
    public static void restart(Context ctx) {
        try {
            android.content.Intent i = new android.content.Intent(ctx, MainActivity.class);
            i.setFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK | android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK);
            int flags = Build.VERSION.SDK_INT >= 23
                    ? android.app.PendingIntent.FLAG_CANCEL_CURRENT | android.app.PendingIntent.FLAG_IMMUTABLE
                    : android.app.PendingIntent.FLAG_CANCEL_CURRENT;
            android.app.PendingIntent pi = android.app.PendingIntent.getActivity(ctx, 7001, i, flags);
            android.app.AlarmManager am = (android.app.AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
            if (am != null) am.set(android.app.AlarmManager.RTC, System.currentTimeMillis() + 400, pi);
        } catch (Exception ignore) {
        }
        if (ctx instanceof android.app.Activity) ((android.app.Activity) ctx).finishAffinity();
        android.os.Process.killProcess(android.os.Process.myPid());
    }

    private static int unzip(File zip, File outDir) throws Exception {
        int count = 0;
        ZipInputStream zis = new ZipInputStream(new FileInputStream(zip));
        ZipEntry ze;
        byte[] buf = new byte[8192];
        while ((ze = zis.getNextEntry()) != null) {
            String name = ze.getName();
            if (name.contains("..")) continue;   // 防目录穿越
            File out = new File(outDir, name);
            if (ze.isDirectory()) {
                out.mkdirs();
                continue;
            }
            File parent = out.getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();
            FileOutputStream fos = new FileOutputStream(out);
            int n;
            while ((n = zis.read(buf)) > 0) fos.write(buf, 0, n);
            fos.close();
            zis.closeEntry();
            count++;
        }
        zis.close();
        return count;
    }

    private static void copyDir(File from, File to) throws Exception {
        File[] fs = from.listFiles();
        if (fs == null) return;
        for (File f : fs) {
            File target = new File(to, f.getName());
            if (f.isDirectory()) {
                if (!target.exists()) target.mkdirs();
                copyDir(f, target);
            } else {
                copyFile(f, target);
            }
        }
    }

    private static void copyFile(File from, File to) throws Exception {
        File p = to.getParentFile();
        if (p != null && !p.exists()) p.mkdirs();
        FileInputStream fis = new FileInputStream(from);
        FileOutputStream fos = new FileOutputStream(to);
        byte[] buf = new byte[8192];
        int n;
        while ((n = fis.read(buf)) > 0) fos.write(buf, 0, n);
        fis.close();
        fos.close();
        to.setLastModified(from.lastModified());
    }

    private static void deleteAll(File f) {
        if (f == null || !f.exists()) return;
        if (f.isDirectory()) {
            File[] fs = f.listFiles();
            if (fs != null) for (File c : fs) deleteAll(c);
        }
        f.delete();
    }

    private static String readAll(File f) throws Exception {
        FileInputStream fis = new FileInputStream(f);
        byte[] b = new byte[(int) Math.min(f.length(), 1024 * 512)];
        int read = 0;
        while (read < b.length) {
            int n = fis.read(b, read, b.length - read);
            if (n < 0) break;
            read += n;
        }
        fis.close();
        return new String(b, 0, read, "UTF-8");
    }

    private static void step(Progress p, String s) {
        if (p != null) p.onStep(s);
    }

    /** 上次备份的时间与路径（给界面显示） */
    public static String lastInfo(Context ctx) {
        return ctx.getSharedPreferences("backup", Context.MODE_PRIVATE).getString("last", "");
    }

    public static void setLastInfo(Context ctx, String s) {
        ctx.getSharedPreferences("backup", Context.MODE_PRIVATE).edit().putString("last", s).apply();
    }
}