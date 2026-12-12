package com.novel.writer;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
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
    public static final String ATOM = "https://github.com/" + REPO + "/releases.atom";
    public static final String PAGE = "https://github.com/" + REPO + "/releases";

    private static final String UA = "NovelWriter-Android";

    /** 一个线上版本的全部信息 */
    public static class Release {
        public String tag = "";           // v2.22
        public String version = "";       // 2.22
        public String title = "";         // Release 标题
        public String body = "";          // 更新说明
        public String apkUrl = "";        // 直链
        public String apkName = "";       // NovelWriter-v2.22.apk
        public long apkSize = 0;          // 字节
        public String htmlUrl = "";       // 发布页
        public String publishedAt = "";   // 2026-12-12T…
    }

    public interface Callback {
        /** 后台线程回调：error 非空表示这次没查成 */
        void onResult(Release r, boolean newer, String error);
    }

    public interface Progress {
        void onProgress(int percent, long done, long total);
    }

    /** 下载取消标记：界面点「取消」时置 true */
    public static class Download {
        public volatile boolean cancelled = false;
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
            return parse(new JSONObject(getText(API_LATEST, "application/vnd.github+json")));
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

    /**
     * 兜底：访问 github.com/<repo>/releases/latest，让它自己跳到 /releases/tag/<tag>，
     * 从最终地址里取版本号，再按发布资产命名规则拼出直链。
     * 资产名固定为 NovelWriter-vX.XX.apk（与发布脚本一致），改名时这里要跟着改。
     * 顺带从 releases.atom 取更新说明、用 HEAD 取体积，弹窗才不至于是空的。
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
        r.htmlUrl = "https://github.com/" + REPO + "/releases/tag/" + tag;
        r.apkName = "NovelWriter-v" + r.version + ".apk";
        r.apkUrl = "https://github.com/" + REPO + "/releases/download/" + tag + "/" + r.apkName;

        // 说明与体积：atom 不需要令牌也不限额
        String[] entry = atomEntry(tag);
        if (entry != null) {
            r.body = entry[0];
            r.publishedAt = entry[1];
        }
        r.apkSize = headSize(r.apkUrl);
        return r;
    }

    /** 从 releases.atom 里取指定 tag 的正文与时间，取不到返回 null */
    private static String[] atomEntry(String tag) {
        try {
            String xml = getText(ATOM, null);
            int i = 0;
            while ((i = xml.indexOf("<entry>", i)) >= 0) {
                int j = xml.indexOf("</entry>", i);
                if (j < 0) break;
                String e = xml.substring(i, j);
                // 标题是 Release 名称（可能带副标题），版本号要从 tag 链接里取
                String href = between(e, "/releases/tag/", "\"");
                if (href.equals(tag) || ("v" + href).equals(tag) || href.equals("v" + tag)) {
                    String content = between(e, "<content type=\"html\">", "</content>");
                    String up = between(e, "<updated>", "</updated>");
                    return new String[]{htmlToText(xmlUnescape(content)), up.trim()};
                }
                i = j;
            }
        } catch (Exception ignore) { }
        return null;
    }

    private static String between(String s, String a, String b) {
        int i = s.indexOf(a);
        if (i < 0) return "";
        int j = s.indexOf(b, i + a.length());
        if (j < 0) return "";
        return s.substring(i + a.length(), j);
    }

    /** HTML → 纯文本：先还原实体再拆标签，块级元素换成空行 */
    private static String htmlToText(String s) {
        if (s == null) return "";
        s = xmlUnescape(s);
        s = s.replaceAll("(?i)<br\\s*/?>", "\n");
        s = s.replaceAll("(?i)<li[^>]*>", "· ");
        s = s.replaceAll("(?i)</li\\s*>", "\n");
        s = s.replaceAll("(?i)<tr[^>]*>", "\n");
        s = s.replaceAll("(?i)</(h[1-6]|p|div|ul|ol|blockquote|tr|table|pre)>", "\n\n");
        s = s.replaceAll("<[^>]+>", "");
        s = xmlUnescape(s);          // 正文里再嵌一层的实体
        s = s.replace('\u00a0', ' ');
        s = s.replaceAll("[ \\t]+\\n", "\n");
        s = s.replaceAll("\\n{3,}", "\n\n");
        return s.trim();
    }

    private static String xmlUnescape(String s) {
        return s.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
                .replace("&#39;", "'").replace("&apos;", "'").replace("&nbsp;", " ")
                .replace("&amp;", "&");
    }

    private static String getText(String url, String accept) throws Exception {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(12000);
            c.setRequestProperty("User-Agent", UA);
            if (accept != null) c.setRequestProperty("Accept", accept);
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

    /** HEAD 取安装包体积；拿不到就返回 0（界面上不显示大小） */
    private static long headSize(String url) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setRequestMethod("HEAD");
            c.setInstanceFollowRedirects(true);
            c.setConnectTimeout(6000);
            c.setReadTimeout(8000);
            c.setRequestProperty("User-Agent", UA);
            if (c.getResponseCode() == 200) return c.getContentLength();
        } catch (Exception ignore) {
        } finally {
            if (c != null) c.disconnect();
        }
        return 0;
    }

    /** 把一次查询结果存成 JSON，供下次启动先用缓存提醒（离线可用） */
    public static String toJson(Release r) {
        if (r == null) return "";
        try {
            JSONObject o = new JSONObject();
            o.put("tag", r.tag);
            o.put("version", r.version);
            o.put("title", r.title);
            o.put("body", r.body);
            o.put("apkUrl", r.apkUrl);
            o.put("apkName", r.apkName);
            o.put("apkSize", r.apkSize);
            o.put("htmlUrl", r.htmlUrl);
            o.put("publishedAt", r.publishedAt);
            return o.toString();
        } catch (Exception e) {
            return "";
        }
    }

    /** 读回缓存；空串或坏数据返回 null */
    public static Release fromJson(String json) {
        if (json == null || json.trim().isEmpty()) return null;
        try {
            JSONObject o = new JSONObject(json);
            Release r = new Release();
            r.tag = o.optString("tag", "");
            r.version = o.optString("version", "");
            if (r.version.isEmpty()) return null;
            r.title = o.optString("title", "");
            r.body = o.optString("body", "");
            r.apkUrl = o.optString("apkUrl", "");
            r.apkName = o.optString("apkName", "");
            r.apkSize = o.optLong("apkSize", 0);
            r.htmlUrl = o.optString("htmlUrl", PAGE);
            r.publishedAt = o.optString("publishedAt", "");
            return r;
        } catch (Exception e) {
            return null;
        }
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

    public static File download(Context ctx, Release r, Progress p, Download dl) throws Exception {
        File dir = new File(ctx.getExternalFilesDir(null), "update");
        if (!dir.exists() && !dir.mkdirs()) throw new Exception("无法创建下载目录");
        File out = new File(dir, r.apkName.isEmpty() ? "NovelWriter-v" + r.version + ".apk" : r.apkName);
        if (out.exists() && r.apkSize > 0 && out.length() == r.apkSize) return out;   // 下过了，直接用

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
                if (dl != null && dl.cancelled) throw new Exception("已取消下载");
                fos.write(buf, 0, n);
                done += n;
                if (total > 0) {
                    int pc = (int) (done * 100 / total);
                    if (pc != last) { last = pc; if (p != null) p.onProgress(pc, done, total); }
                }
            }
            fos.flush();
        } finally {
            try { if (fos != null) fos.close(); } catch (Exception e) { }
            try { if (in != null) in.close(); } catch (Exception e) { }
            if (c != null) c.disconnect();
        }

        if (dl != null && dl.cancelled) { out.delete(); throw new Exception("已取消下载"); }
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

    /** 下载 + 自绘进度弹窗 + 交给系统安装器（PackageInstaller，不用 FileProvider） */
    public static void downloadAndInstall(final Activity a, final Release r) {
        if (a == null || a.isFinishing()) return;
        final Download dl = new Download();

        final Dialog d = baseDialog(a);
        LinearLayout box = card(a);

        TextView title = tv(a, "正在下载", 17f, Theme.text(), true);
        box.addView(title);

        TextView ver = tv(a, "v" + r.version, 12.5f, Theme.sub(), false);
        LinearLayout.LayoutParams vlp = lp();
        vlp.topMargin = dp(a, 2);
        box.addView(ver, vlp);

        TextView file = tv(a, r.apkName.isEmpty() ? "NovelWriter-v" + r.version + ".apk" : r.apkName,
                11f, Theme.sub(), false);
        LinearLayout.LayoutParams flp = lp();
        flp.topMargin = dp(a, 10);
        box.addView(file, flp);

        // 进度条：底轨 + 渐变进度
        FrameLayout trackBox = new FrameLayout(a);
        LinearLayout.LayoutParams tlp = lp();
        tlp.topMargin = dp(a, 12);
        tlp.height = dp(a, 8);
        View rail = new View(a);
        GradientDrawable railBg = new GradientDrawable();
        railBg.setColor(Theme.line());
        railBg.setCornerRadius(dp(a, 4));
        rail.setBackground(railBg);
        trackBox.addView(rail, new FrameLayout.LayoutParams(-1, -1));
        final View bar = new View(a);
        GradientDrawable barBg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{Theme.gradStart(), Theme.gradEnd()});
        barBg.setCornerRadius(dp(a, 4));
        bar.setBackground(barBg);
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(0, -1);
        trackBox.addView(bar, blp);
        box.addView(trackBox, tlp);

        final TextView left = tv(a, "0%", 11.5f, Theme.sub(), false);
        final TextView right = tv(a, sizeText(0, r.apkSize), 11.5f, Theme.sub(), false);
        LinearLayout nums = new LinearLayout(a);
        nums.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams nlp = lp();
        nlp.topMargin = dp(a, 8);
        box.addView(nums, nlp);
        nums.addView(left, new LinearLayout.LayoutParams(0, -2, 1f));
        right.setGravity(Gravity.RIGHT);
        nums.addView(right, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView cancel = ghost(a, "取消下载");
        LinearLayout.LayoutParams clp = lp();
        clp.topMargin = dp(a, 16);
        box.addView(cancel, clp);

        d.setContentView(box);
        styleDialog(d, a);
        d.show();

        cancel.setOnClickListener(v -> {
            dl.cancelled = true;
            try { d.dismiss(); } catch (Exception e) { }
            Toast.makeText(a, "已取消下载", Toast.LENGTH_SHORT).show();
        });

        new Thread(new Runnable() {
            @Override public void run() {
                File f = null;
                String err = null;
                try {
                    f = download(a, r, new Progress() {
                        @Override public void onProgress(final int percent, final long done, final long total) {
                            a.runOnUiThread(new Runnable() {
                                @Override public void run() {
                                    int w = trackBox.getWidth();
                                    if (w <= 0) w = (int) (a.getResources().getDisplayMetrics().widthPixels * 0.72f);
                                    FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) bar.getLayoutParams();
                                    lp.width = (int) (w * percent / 100f);
                                    bar.setLayoutParams(lp);
                                    left.setText(percent + "%");
                                    right.setText(sizeText(done, total));
                                }
                            });
                        }
                    }, dl);
                } catch (Throwable e) {
                    err = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                }
                final File file = f;
                final String error = err;
                a.runOnUiThread(new Runnable() {
                    @Override public void run() {
                        try { d.dismiss(); } catch (Exception e) { }
                        if (dl.cancelled) return;
                        if (error != null) {
                            AppLog.log(a, AppLog.SYS, "更新包下载失败：" + error);
                            new Theme.DialogBuilder(a)
                                    .setTitle("下载没有完成")
                                    .setMessage(error + "\n\n可以到发布页用浏览器下载安装。")
                                    .setPositiveButton("打开发布页", (dd, w) -> openUrl(a, r.htmlUrl))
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

    private static String sizeText(long done, long total) {
        if (total <= 0) return done <= 0 ? "" : String.format("%.1f MB", done / 1048576f);
        return String.format("%.1f / %.1f MB", done / 1048576f, total / 1048576f);
    }

    // ================= 更新提示弹窗 =================

    public static void show(final Activity a, final Release r, final boolean auto) {
        if (a == null || a.isFinishing()) return;

        final Dialog d = baseDialog(a);
        LinearLayout box = card(a);

        // 顶部：小标题 + 版本号 + 「最新」小标签
        LinearLayout head = new LinearLayout(a);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        box.addView(head);
        head.addView(tv(a, "发现新版本", 13f, Theme.sub(), false),
                new LinearLayout.LayoutParams(0, -2, 1f));
        TextView chip = tv(a, "最新", 10.5f, Theme.onAccent(), true);
        chip.setGravity(Gravity.CENTER);
        GradientDrawable chipBg = new GradientDrawable();
        chipBg.setColor(Theme.accent());
        chipBg.setCornerRadius(dp(a, 9));
        chip.setBackground(chipBg);
        chip.setPadding(dp(a, 9), dp(a, 3), dp(a, 9), dp(a, 3));
        head.addView(chip);

        TextView ver = tv(a, "v" + r.version, 27f, Theme.text(), true);
        LinearLayout.LayoutParams vlp = lp();
        vlp.topMargin = dp(a, 6);
        box.addView(ver, vlp);

        StringBuilder meta = new StringBuilder("当前 v" + versionName(a));
        if (r.apkSize > 0) meta.append(" · ").append(String.format("%.1f MB", r.apkSize / 1048576f));
        String date = r.publishedAt != null && r.publishedAt.length() >= 10 ? r.publishedAt.substring(0, 10) : "";
        if (!date.isEmpty()) meta.append(" · ").append(date).append(" 发布");
        TextView metaTv = tv(a, meta.toString(), 11.5f, Theme.sub(), false);
        LinearLayout.LayoutParams mlp = lp();
        mlp.topMargin = dp(a, 4);
        box.addView(metaTv, mlp);

        View divider = new View(a);
        divider.setBackgroundColor(Theme.line());
        LinearLayout.LayoutParams dlp = lp();
        dlp.topMargin = dp(a, 12);
        dlp.height = dp(a, 1);
        box.addView(divider, dlp);

        String body = pretty(r.body);
        if (body.isEmpty()) body = "这个版本没有写更新说明，可以到发布页看。";
        TextView bodyTv = tv(a, body, 12.5f, Theme.text(), false);
        bodyTv.setLineSpacing(dp(a, 5), 1f);
        ScrollView sc = new ScrollView(a);
        sc.setVerticalScrollBarEnabled(false);
        sc.addView(bodyTv);
        LinearLayout.LayoutParams slp = lp();
        slp.topMargin = dp(a, 10);
        slp.height = dp(a, body.length() > 160 ? 210 : WindowManager.LayoutParams.WRAP_CONTENT);
        box.addView(sc, slp);

        TextView go = primary(a, "下载并安装");
        LinearLayout.LayoutParams glp = lp();
        glp.topMargin = dp(a, 16);
        box.addView(go, glp);

        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rlp = lp();
        rlp.topMargin = dp(a, 10);
        box.addView(row, rlp);
        TextView page = ghost(a, "打开发布页");
        TextView later = ghost(a, auto ? "跳过此版本" : "以后再说");
        LinearLayout.LayoutParams p1 = new LinearLayout.LayoutParams(0, -2, 1f);
        LinearLayout.LayoutParams p2 = new LinearLayout.LayoutParams(0, -2, 1f);
        p2.leftMargin = dp(a, 10);
        row.addView(page, p1);
        row.addView(later, p2);

        d.setContentView(box);
        styleDialog(d, a);
        d.show();

        go.setOnClickListener(v -> {
            try { d.dismiss(); } catch (Exception e) { }
            downloadAndInstall(a, r);
        });
        page.setOnClickListener(v -> {
            try { d.dismiss(); } catch (Exception e) { }
            openUrl(a, r.htmlUrl);
        });
        later.setOnClickListener(v -> {
            try { d.dismiss(); } catch (Exception e) { }
            if (auto) {
                AppState s = AppState.get();
                if (s != null) {
                    s.settings.updateSkip = r.version;
                    s.save(a);
                    AppLog.log(a, AppLog.SYS, "已跳过版本 v" + r.version);
                }
            }
        });
    }

    /** 更新说明里的 Markdown 记号收拾一下，读起来干净些 */
    private static String pretty(String body) {
        if (body == null) return "";
        String s = body.replace("**", "").replace("__", "").replace("`", "");
        s = s.replaceAll("(?m)^#{1,6}\\s*", "");
        s = s.replaceAll("\\n{3,}", "\n\n").trim();
        if (s.length() > 1600) s = s.substring(0, 1600) + "\n\n…完整说明见发布页";
        return s;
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

    // ================= 弹窗外观 =================

    private static Dialog baseDialog(Activity a) {
        Dialog d = new Dialog(a);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        d.setCanceledOnTouchOutside(true);
        return d;
    }

    private static LinearLayout card(Activity a) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(Theme.glass(a, Theme.R_LG));
        box.setPadding(dp(a, 20), dp(a, 18), dp(a, 20), dp(a, 18));
        return box;
    }

    private static void styleDialog(Dialog d, Activity a) {
        Window w = d.getWindow();
        if (w == null) return;
        w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        WindowManager.LayoutParams lp = w.getAttributes();
        lp.width = (int) (a.getResources().getDisplayMetrics().widthPixels * 0.88f);
        lp.height = WindowManager.LayoutParams.WRAP_CONTENT;
        lp.dimAmount = 0.5f;
        w.setAttributes(lp);
    }

    private static TextView tv(Context c, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(Theme.fs(sp));
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }

    private static TextView primary(Activity a, String label) {
        TextView b = tv(a, label, 15f, 0xFFFFFFFF, true);
        b.setGravity(Gravity.CENTER);
        b.setBackground(Theme.grad(a, Theme.R_MD, 0));
        b.setPadding(0, dp(a, 15), 0, dp(a, 15));
        return b;
    }

    private static TextView ghost(Activity a, String label) {
        TextView b = tv(a, label, 13.5f, Theme.accent(), false);
        b.setGravity(Gravity.CENTER);
        b.setBackground(Theme.bg(a, Theme.card(), Theme.R_MD, 0));
        b.setPadding(0, dp(a, 13), 0, dp(a, 13));
        return b;
    }

    private static LinearLayout.LayoutParams lp() {
        return new LinearLayout.LayoutParams(-1, -2);
    }

    private static int dp(Context c, int v) {
        return Theme.dpH(c, v);
    }
}