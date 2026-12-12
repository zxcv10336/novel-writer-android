package com.novel.writer;

import android.app.Activity;
import android.app.ProgressDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * 检查更新：直接读自己 GitHub 仓库的 Releases，不经过任何中转服务。
 * 只做三件事——取最新版本、和本机版本比大小、把 APK 下回来交给系统安装器。
 * 下载完成后会校验「文件是不是 APK」「包名是不是 com.novel.writer」，不对就拒绝安装。
 */
public class UpdateChecker {

    /** 版本来源：自己的仓库，改仓库只改这一行 */
    public static final String REPO = "zxcv10336/novel-writer-android";
    public static final String API_LATEST = "https://api.github.com/repos/" + REPO + "/releases/latest";
    public static final String API_LIST = "https://api.github.com/repos/" + REPO + "/releases?per_page=5";
    public static final String PAGE = "https://github.com/" + REPO + "/releases";

    private static final String UA = "NovelWriter-Android";

    /** 一个线上版本的全部信息 */
    public static class Release {
        public String tag = "";           // v2.21
        public String version = "";       // 2.21
        public String title = "";         // Release 标题
        public String body = "";          // 更新说明
        public String apkUrl = "";        // 直链
        public String apkName = "";       // NovelWriter-v2.21.apk
        public long apkSize = 0;          // 字节
        public String htmlUrl = "";       // 发布页
        public String publishedAt = "";   // 2026-12-12T…
    }

    public interface Callback {
        /** 后台线程回调：error 非空表示这次没查成 */
        void onResult(Release r, boolean newer, String error);
    }

    public interface Progress {
        void onProgress(int percent);
    }

    // ================= 版本工具 =================

    public static String versionName(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "0";
        }
    }

    public static int versionCode(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionCode;
        } catch (Exception e) {
            return 0;
        }
    }

    /** 按点分段比大小：2.21 > 2.20，2.9 < 2.10；非数字片段忽略 */
    public static int compare(String a, String b) {
        String[] x = norm(a), y = norm(b);
        int n = Math.max(x.length, y.length);
        for (int i = 0; i < n; i++) {
            int xi = i < x.length ? toInt(x[i]) : 0;
            int yi = i < y.length ? toInt(y[i]) : 0;
            if (xi != yi) return xi > yi ? 1 : -1;
        }
        return 0;
    }

    private static String[] norm(String v) {
        if (v == null) v = "";
        v = v.trim();
        if (v.startsWith("v") || v.startsWith("V")) v = v.substring(1);
        return v.isEmpty() ? new String[]{"0"} : v.split("[^0-9]+");
    }

    private static int toInt(String s) {
        try { return Integer.parseInt(s); } catch (Exception e) { return 0; }
    }

    // ================= 网络 =================

    public static Release fetch() throws Exception {
        Exception first;
        try {
            return parse(new JSONObject(get(API_LATEST)));
        } catch (Exception e) {
            first = e;
        }
        // 接口拿不到（未登录额度用完、被限流、对 api.github.com 不通）时，
        // 直接走网页重定向兜底，不消耗额度，也不再多等一轮超时。
        try {
            return parseRedirect();
        } catch (Exception e2) {
            throw new Exception(first.getMessage() == null ? "无法读取版本信息" : first.getMessage());
        }
    }

    /**
     * 兜底：访问 github.com/<repo>/releases/latest，让它自己跳到 /releases/tag/<tag>，
     * 从最终地址里取版本号，再按发布资产命名规则拼出直链。
     * 资产名固定为 NovelWriter-vX.XX.apk（与发布脚本一致），改名时这里要跟着改。
     */
    private static Release parseRedirect() throws Exception {
        HttpURLConnection c = null;
        String finalUrl;
        int code;
        try {
            c = (HttpURLConnection) new URL("https://github.com/" + REPO + "/releases/latest").openConnection();
            c.setInstanceFollowRedirects(true);
            c.setConnectTimeout(8000);
            c.setReadTimeout(12000);
            c.setRequestProperty("User-Agent", UA);
            code = c.getResponseCode();
            finalUrl = c.getURL().toString();
        } finally {
            if (c != null) c.disconnect();
        }
        if (code != 200) throw new Exception("发布页返回 HTTP " + code);
        int i = finalUrl.indexOf("/releases/tag/");
        if (i < 0) throw new Exception("发布页里没有版本号");
        String tag = finalUrl.substring(i + "/releases/tag/".length());
        if (tag.indexOf('?') >= 0) tag = tag.substring(0, tag.indexOf('?'));
        if (tag.indexOf('/') >= 0) tag = tag.substring(0, tag.indexOf('/'));
        tag = java.net.URLDecoder.decode(tag, "UTF-8");
        if (tag.isEmpty()) throw new Exception("发布页里没有版本号");

        Release r = new Release();
        r.tag = tag;
        r.version = tag.startsWith("v") || tag.startsWith("V") ? tag.substring(1) : tag;
        r.title = tag;
        r.body = "";                                   // 网页兜底拿不到更新说明，界面上会提示看发布页
        r.htmlUrl = "https://github.com/" + REPO + "/releases/tag/" + tag;
        r.apkName = "NovelWriter-v" + r.version + ".apk";
        r.apkUrl = "https://github.com/" + REPO + "/releases/download/" + tag + "/" + r.apkName;
        return r;
    }

    private static Release parse(JSONObject o) throws Exception {
        if (o.has("message") && o.optString("tag_name", "").isEmpty()) {
            throw new Exception(o.optString("message", "接口返回异常"));
        }
        Release r = new Release();
        r.tag = o.optString("tag_name", "");
        r.version = r.tag.startsWith("v") || r.tag.startsWith("V") ? r.tag.substring(1) : r.tag;
        r.title = o.optString("name", r.tag);
        r.body = o.optString("body", "");
        r.htmlUrl = o.optString("html_url", PAGE);
        r.publishedAt = o.optString("published_at", "");
        JSONArray as = o.optJSONArray("assets");
        if (as != null) {
            for (int i = 0; i < as.length(); i++) {
                JSONObject a = as.getJSONObject(i);
                String name = a.optString("name", "");
                if (!name.toLowerCase().endsWith(".apk")) continue;
                String url = a.optString("browser_download_url", "");
                if (url.isEmpty()) continue;
                r.apkName = name;
                r.apkUrl = url;
                r.apkSize = a.optLong("size", 0);
                break;
            }
        }
        if (r.version.isEmpty()) throw new Exception("版本号为空");
        if (r.apkUrl.isEmpty()) throw new Exception("最新版本 v" + r.version + " 没有附带 APK");
        return r;
    }

    private static String get(String url) throws Exception {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(12000);
            c.setRequestProperty("User-Agent", UA);
            c.setRequestProperty("Accept", "application/vnd.github+json");
            int code = c.getResponseCode();
            if (code == 403 || code == 429) {
                String left = c.getHeaderField("X-RateLimit-Remaining");
                throw new Exception("GitHub 接口访问受限（HTTP " + code
                        + (left != null ? "，剩余额度 " + left : "") + "），可能被限流，稍后再试");
            }
            if (code != 200) throw new Exception("GitHub 返回 HTTP " + code);
            return readAll(c.getInputStream());
        } finally {
            if (c != null) c.disconnect();
        }
    }

    private static String readAll(InputStream in) throws Exception {
        BufferedReader br = new BufferedReader(new InputStreamReader(in, "UTF-8"));
        StringBuilder sb = new StringBuilder();
        char[] buf = new char[8192];
        int n;
        while ((n = br.read(buf)) > 0) sb.append(buf, 0, n);
        br.close();
        return sb.toString();
    }

    /** 后台线程查一次；回调也在后台线程，界面操作自己切主线程 */
    public static void check(final Context ctx, final Callback cb) {
        Thread t = new Thread(new Runnable() {
            @Override public void run() {
                Release r = null;
                String err = null;
                boolean newer = false;
                try {
                    r = fetch();
                    newer = compare(r.version, versionName(ctx)) > 0;
                } catch (Throwable e) {
                    err = e.getMessage() == null || e.getMessage().isEmpty()
                            ? e.getClass().getSimpleName() : e.getMessage();
                }
                cb.onResult(r, newer, err);
            }
        }, "update-check");
        t.setDaemon(true);
        t.start();
    }

    // ================= 下载 =================

    public static File download(Context ctx, Release r, Progress p) throws Exception {
        File dir = new File(ctx.getExternalFilesDir(null), "update");
        if (!dir.exists() && !dir.mkdirs()) throw new Exception("无法创建下载目录");
        File out = new File(dir, r.apkName.isEmpty() ? "NovelWriter-v" + r.version + ".apk" : r.apkName);
        if (out.exists() && out.length() == r.apkSize) return out;   // 下过了，直接用

        HttpURLConnection c = null;
        InputStream in = null;
        FileOutputStream fos = null;
        try {
            c = (HttpURLConnection) new URL(r.apkUrl).openConnection();
            c.setConnectTimeout(10000);
            c.setReadTimeout(20000);
            c.setRequestProperty("User-Agent", UA);
            c.setInstanceFollowRedirects(true);
            int code = c.getResponseCode();
            if (code != 200) throw new Exception("下载失败：HTTP " + code);
            long total = c.getContentLength();
            if (total <= 0) total = r.apkSize;
            in = c.getInputStream();
            fos = new FileOutputStream(out, false);
            byte[] buf = new byte[64 * 1024];
            long done = 0;
            int n, last = -1;
            while ((n = in.read(buf)) > 0) {
                fos.write(buf, 0, n);
                done += n;
                if (total > 0) {
                    int pc = (int) (done * 100 / total);
                    if (pc != last) { last = pc; if (p != null) p.onProgress(pc); }
                }
            }
            fos.flush();
        } finally {
            try { if (fos != null) fos.close(); } catch (Exception e) { }
            try { if (in != null) in.close(); } catch (Exception e) { }
            if (c != null) c.disconnect();
        }

        if (!out.exists() || out.length() < 1024 * 1024) {
            if (out.exists()) out.delete();
            throw new Exception("下载的文件不完整，请重试");
        }
        if (r.apkSize > 0 && out.length() != r.apkSize) {
            long got = out.length();
            out.delete();
            throw new Exception("文件大小对不上（应为 " + r.apkSize + " 字节，实际 " + got + "）");
        }

        // 校验：是不是 APK、包名对不对。防止下到别的文件或改包。
        PackageInfo pi = ctx.getPackageManager().getPackageArchiveInfo(out.getAbsolutePath(), 0);
        if (pi == null) throw new Exception("下载的文件不是有效 APK");
        if (!ctx.getPackageName().equals(pi.packageName)) {
            throw new Exception("下载的 APK 包名是 " + pi.packageName + "，不是本软件，已拒绝安装");
        }
        AppLog.log(ctx, AppLog.SYS, "更新包下载完成：" + out.getName() + " · " + (out.length() / 1048576) + " MB");
        return out;
    }

    /** 下载 + 进度条 + 交给系统安装器（PackageInstaller，不用 FileProvider） */
    public static void downloadAndInstall(final Activity a, final Release r) {
        final ProgressDialog pd = new ProgressDialog(a);
        pd.setMessage("正在下载 v" + r.version);
        pd.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
        pd.setMax(100);
        pd.setCancelable(false);
        try { pd.show(); } catch (Exception e) { }

        new Thread(new Runnable() {
            @Override public void run() {
                File f = null;
                String err = null;
                try {
                    f = download(a, r, new Progress() {
                        @Override public void onProgress(final int percent) {
                            a.runOnUiThread(new Runnable() {
                                @Override public void run() {
                                    try { pd.setProgress(percent); } catch (Exception e) { }
                                }
                            });
                        }
                    });
                } catch (Throwable e) {
                    err = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                }
                final File file = f;
                final String error = err;
                a.runOnUiThread(new Runnable() {
                    @Override public void run() {
                        try { pd.dismiss(); } catch (Exception e) { }
                        if (error != null) {
                            AppLog.log(a, AppLog.SYS, "更新包下载失败：" + error);
                            new Theme.DialogBuilder(a)
                                    .setTitle("下载没有完成")
                                    .setMessage(error + "\n\n可以到发布页用浏览器下载安装。")
                                    .setPositiveButton("打开发布页", (d, w) -> openUrl(a, r.htmlUrl))
                                    .setNegativeButton("知道了", null)
                                    .show();
                            return;
                        }
                        // 额外存一份到「下载」，系统安装器被拒时还能手动装
                        String pub = SeedApk.copyToDownloads(a, file, file.getName());
                        if (pub.isEmpty()) {
                            Toast.makeText(a, "已下载，正在交给系统安装器…", Toast.LENGTH_SHORT).show();
                        } else {
                            Toast.makeText(a, "已存到「" + pub + "」，正在安装…", Toast.LENGTH_LONG).show();
                        }
                        SeedApk.install(a, file);
                    }
                });
            }
        }, "update-download").start();
    }

    // ================= 弹窗与跳转 =================

    public static void show(final Activity a, final Release r, final boolean auto) {
        if (a == null || a.isFinishing()) return;
        String size = r.apkSize > 0 ? String.format("%.1f MB", r.apkSize / 1048576f) : "大小未知";
        String date = r.publishedAt != null && r.publishedAt.length() >= 10
                ? r.publishedAt.substring(0, 10) : "";
        String body = r.body == null ? "" : r.body.trim();
        if (body.length() > 1400) body = body.substring(0, 1400) + "\n\n…完整说明见发布页";
        if (body.isEmpty()) body = "这个版本没有附更新说明，点「打开发布页」看详情。";

        String msg = "当前 v" + versionName(a) + " → 最新 v" + r.version
                + (date.isEmpty() ? "" : "（" + date + " 发布）")
                + " · " + size + "\n\n" + body;

        new Theme.DialogBuilder(a)
                .setTitle("发现新版本 v" + r.version)
                .setMessage(msg)
                .setPositiveButton("下载并安装", (d, w) -> downloadAndInstall(a, r))
                .setNegativeButton("打开发布页", (d, w) -> openUrl(a, r.htmlUrl))
                .setNeutralButton(auto ? "跳过此版本" : "以后再说", (d, w) -> {
                    if (auto) {
                        AppState s = AppState.get();
                        if (s != null) {
                            s.settings.updateSkip = r.version;
                            s.save(a);
                            AppLog.log(a, AppLog.SYS, "已跳过版本 v" + r.version);
                        }
                    }
                })
                .show();
    }

    public static void openUrl(Context c, String url) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
        } catch (Exception e) {
            Toast.makeText(c, "没有能打开网页的应用", Toast.LENGTH_SHORT).show();
        }
    }

    /** 设置页用的「上次检查」文案 */
    public static String lastCheckText(long ms) {
        if (ms <= 0) return "还没检查过";
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.CHINA);
        return f.format(new java.util.Date(ms));
    }
}