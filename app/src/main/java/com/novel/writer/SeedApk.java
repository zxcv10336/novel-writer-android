package com.novel.writer;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import com.novel.writer.sign.ApkSigner;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.Certificate;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 自构建安装包：把当前全部数据打进 APK 的 assets/seed/backup.zip，
 * 再用软件专属密钥重新签名，装到任何手机上首次启动就自动恢复，进度无缝接上。
 *
 * 密钥固定内嵌（assets/seedkey.dat，Base64 + 流式异或），只服务本软件自身。
 */
public final class SeedApk {

    public static final String ALIAS = "novelwriter";
    public static final String PASS = "NwSeed2026Key";
    public static final String ASSET_KEY = "seedkey.dat";
    public static final String SEED_PATH = "assets/seed/backup.zip";

    public interface Progress {
        void onStep(String s);
    }

    public static class Result {
        public boolean ok;
        public String error = "";
        public File file;
        public String publicPath = "";
        public String name = "";
        public long size;
        public int novels, chars, skills, files;
        public String version = "";
    }

    // ================= 密钥 =================

    /** 内嵌密钥解出来（Base64 后逐字节异或，避免明文躺在包里） */
    public static KeyStore loadKeyStore(Context ctx) throws Exception {
        InputStream in = ctx.getAssets().open(ASSET_KEY);
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        in.close();
        byte[] raw = bo.toByteArray();
        for (int i = 0; i < raw.length; i++) {
            raw[i] = (byte) (raw[i] ^ keystream(i));
        }
        byte[] jks = android.util.Base64.decode(raw, android.util.Base64.DEFAULT);
        KeyStore ks = KeyStore.getInstance("PKCS12");
        ks.load(new java.io.ByteArrayInputStream(jks), PASS.toCharArray());
        if (ks.getKey(ALIAS, PASS.toCharArray()) == null) throw new Exception("内置密钥读不出来");
        return ks;
    }

    private static byte keystream(int i) {
        return (byte) ((i * 131 + 37) & 0xff);
    }

    /** 密钥指纹，自检与界面展示用 */
    public static String fingerprint(Context ctx) {
        try {
            KeyStore ks = loadKeyStore(ctx);
            Certificate c = ks.getCertificateChain(ALIAS)[0];
            byte[] d = java.security.MessageDigest.getInstance("SHA-256").digest(c.getEncoded());
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < d.length; i++) {
                if (i > 0) sb.append(':');
                sb.append(String.format("%02X", d[i]));
            }
            return sb.toString();
        } catch (Exception e) {
            return "读不到（" + e.getMessage() + "）";
        }
    }

    // ================= 生成 =================

    public static Result generate(Context ctx, Progress p) {
        Result r = new Result();
        try {
            step(p, "打包当前数据…");
            Backup.Info b = Backup.backup(ctx, s -> step(p, "打包数据：" + s));
            if (!b.ok || b.file == null) {
                r.error = "备份失败：" + b.error;
                return r;
            }
            r.novels = b.novels;
            r.chars = b.chars;
            r.skills = b.skills;
            r.files = b.files;
            r.version = b.version;

            step(p, "读取当前安装包…");
            File base = new File(ctx.getApplicationInfo().sourceDir);
            if (!base.exists()) {
                r.error = "找不到当前安装包：" + base.getAbsolutePath();
                return r;
            }

            step(p, "准备专属密钥…");
            KeyStore ks = loadKeyStore(ctx);
            PrivateKey key = (PrivateKey) ks.getKey(ALIAS, PASS.toCharArray());
            Certificate[] chain = ks.getCertificateChain(ALIAS);
            if (key == null || chain == null) {
                r.error = "内置密钥不完整";
                return r;
            }

            byte[] seed = readFile(b.file);
            Map<String, byte[]> add = new LinkedHashMap<>();
            add.put(SEED_PATH, seed);

            String pkgVersion = "";
            try {
                pkgVersion = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0).versionName;
            } catch (Exception ignored) {
            }
            String name = "小说写作助手_自带数据_v" + (pkgVersion.isEmpty() ? "" : pkgVersion) + ".apk";
            File outDir = new File(ctx.getCacheDir(), "seedapk");
            if (!outDir.exists()) outDir.mkdirs();
            File out = new File(outDir, name);
            if (out.exists()) out.delete();

            step(p, "重打包并签名（约 " + (base.length() / 1048576) + " MB）…");
            ApkSigner.sign(base, out, ks, ALIAS, PASS.toCharArray(), add, s -> step(p, s));
            if (!out.exists() || out.length() < 1024) {
                r.error = "生成失败：输出文件为空";
                return r;
            }
            r.file = out;
            r.name = name;
            r.size = out.length();

            step(p, "写入「下载」目录…");
            r.publicPath = copyToDownloads(ctx, out, name);
            r.ok = true;
            AppLog.log(ctx, AppLog.SYS, "自构建安装包完成：" + name + " · " + (out.length() / 1048576) + " MB");
        } catch (Throwable e) {
            r.error = e.getClass().getSimpleName() + "：" + e.getMessage();
            AppLog.log(ctx, AppLog.SYS, "自构建安装包失败：" + r.error);
        }
        return r;
    }

    /**
     * 交给系统安装器：用 content:// 拉起安装界面（各版本都稳），
     * 拉不起来才退回 PackageInstaller 静默会话。
     */
    public static void install(Context ctx, File apk) {
        try {
            android.net.Uri uri = ApkProvider.uriFor(ctx, apk);
            if (uri != null) {
                Intent i = new Intent(Intent.ACTION_VIEW);
                i.setDataAndType(uri, "application/vnd.android.package-archive");
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(i);
                AppLog.log(ctx, AppLog.SYS, "已拉起系统安装器：" + apk.getName());
                return;
            }
        } catch (Exception e) {
            AppLog.log(ctx, AppLog.SYS, "拉起安装器失败，改用静默会话：" + e.getMessage());
        }
        installBySession(ctx, apk);
    }

    /** 静默会话兜底：部分机型 ACTION_VIEW 被拦时用这个 */
    private static void installBySession(Context ctx, File apk) {
        try {
            android.content.pm.PackageInstaller pi = ctx.getPackageManager().getPackageInstaller();
            android.content.pm.PackageInstaller.SessionParams sp =
                    new android.content.pm.PackageInstaller.SessionParams(
                            android.content.pm.PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            sp.setSize(apk.length());
            int id = pi.createSession(sp);
            android.content.pm.PackageInstaller.Session session = pi.openSession(id);
            try {
                OutputStream os = session.openWrite("base.apk", 0, apk.length());
                copy(apk, os, false);
                session.fsync(os);
                os.close();
                session.commit(pending(ctx, id).getIntentSender());
            } finally {
                session.close();
            }
            AppLog.log(ctx, AppLog.SYS, "已把安装包交给系统安装器（session " + id + "）");
        } catch (Exception e) {
            android.widget.Toast.makeText(ctx,
                    "系统没接住安装请求，请到「下载」里手动点安装（" + e.getMessage() + "）",
                    android.widget.Toast.LENGTH_LONG).show();
            AppLog.log(ctx, AppLog.SYS, "安装器调用失败：" + e.getMessage());
        }
    }

    private static android.app.PendingIntent pending(Context ctx, int id) {
        Intent i = new Intent("com.novel.writer.SEED_INSTALL_DONE").setPackage(ctx.getPackageName());
        int flags = android.app.PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= android.app.PendingIntent.FLAG_IMMUTABLE;
        return android.app.PendingIntent.getBroadcast(ctx, id, i, flags);
    }

    public static String copyToDownloads(Context ctx, File src, String name) {
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                ContentResolver cr = ctx.getContentResolver();
                ContentValues v = new ContentValues();
                v.put(MediaStore.Downloads.DISPLAY_NAME, name);
                v.put(MediaStore.Downloads.MIME_TYPE, "application/vnd.android.package-archive");
                v.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                v.put(MediaStore.Downloads.IS_PENDING, 1);
                Uri uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
                if (uri == null) return "";
                OutputStream os = cr.openOutputStream(uri);
                copy(src, os);
                v.clear();
                v.put(MediaStore.Downloads.IS_PENDING, 0);
                cr.update(uri, v, null, null);
                return "下载/" + name;
            }
            File pub = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            if (!pub.exists()) pub.mkdirs();
            File out = new File(pub, name);
            FileOutputStream fos = new FileOutputStream(out);
            copy(src, fos);
            return out.getAbsolutePath();
        } catch (Exception e) {
            return "";
        }
    }

    private static void copy(File src, OutputStream os) throws Exception {
        copy(src, os, true);
    }

    private static void copy(File src, OutputStream os, boolean closeOs) throws Exception {
        FileInputStream fis = new FileInputStream(src);
        byte[] buf = new byte[65536];
        int n;
        while ((n = fis.read(buf)) > 0) os.write(buf, 0, n);
        fis.close();
        if (closeOs) os.close();
    }

    private static byte[] readFile(File f) throws Exception {
        ByteArrayOutputStream bo = new ByteArrayOutputStream((int) Math.max(64, f.length()));
        FileInputStream fis = new FileInputStream(f);
        byte[] buf = new byte[65536];
        int n;
        while ((n = fis.read(buf)) > 0) bo.write(buf, 0, n);
        fis.close();
        return bo.toByteArray();
    }

    private static void step(Progress p, String s) {
        if (p != null) p.onStep(s);
    }
}