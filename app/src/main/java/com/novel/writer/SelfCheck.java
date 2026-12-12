package com.novel.writer;

import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.os.Build;
import android.os.StatFs;

import org.json.JSONArray;

import java.io.File;
import java.io.FileOutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import javax.net.ssl.SSLSocket;

/**
 * 全功能自检：不看界面，只看「软件能不能正常工作」。
 * 环境、数据库、存储、网络、AI 真实连通、规则注入、Skill 自动化、书架数据、反馈通道、关键类加载，
 * 每一项都是真跑一遍，不通过就给具体原因。
 */
public class SelfCheck {

    public interface Listener {
        void onText(String full);            // 全量文本（后台线程回调，调用方自行切主线程）
        void onDone(int fail, int warn, String conclusion);
    }

    private final Context ctx;
    private final StringBuilder log = new StringBuilder();
    private int fail = 0, warn = 0;
    private Listener listener;
    private int total = 0;

    public SelfCheck(Context c) {
        this.ctx = c.getApplicationContext();
    }

    public String text() {
        return log.toString();
    }

    private synchronized void emit(String s) {
        log.append(s);
        if (listener != null) listener.onText(log.toString());
    }

    private void sec(String t) {
        emit("\n【" + t + "】\n");
    }

    private void ok(String t) {
        total++;
        emit("  ✓ " + t + "\n");
    }

    private void bad(String t) {
        total++;
        fail++;
        emit("  ✗ " + t + "\n");
    }

    private void warnL(String t) {
        warn++;
        emit("  ! " + t + "\n");
    }

    private void info(String t) {
        emit("  · " + t + "\n");
    }

    /** 后台线程跑完整套检查 */
    public void run(final Listener l) {
        this.listener = l;
        Thread t = new Thread(() -> {
            try {
                checkEnv();
                checkDb();
                checkStorage();
                checkNetwork();
                checkAi();
                checkInject();
                checkPipeline();
                checkLibrary();
                checkFeedback();
                checkDrama();
                checkClasses();
                checkUpdate();
            } catch (Throwable e) {
                bad("自检过程异常中断：" + e.getClass().getSimpleName() + " " + e.getMessage());
            }
            String concl;
            if (fail == 0 && warn == 0) concl = "全部通过（" + total + " 项检测）";
            else if (fail == 0) concl = "正常，但有 " + warn + " 项提示（" + total + " 项检测）";
            else concl = fail + " 项失败 / " + warn + " 项提示（共 " + total + " 项检测）";
            emit("\n结论：" + concl + "\n");
            if (fail > 0) emit("失败的项会在上面标 ✗，按提示逐条处理即可。\n");
            if (listener != null) listener.onDone(fail, warn, concl);
        }, "self-check");
        t.setDaemon(true);
        t.start();
    }

    // ================= 1 运行环境 =================
    private void checkEnv() {
        sec("1/12 运行环境");
        info("Android " + Build.VERSION.RELEASE + "（API " + Build.VERSION.SDK_INT + "）· " + Build.MANUFACTURER + " " + Build.MODEL);

        boolean arm64 = false;
        for (String abi : Build.SUPPORTED_ABIS) if ("arm64-v8a".equals(abi)) arm64 = true;
        if (arm64) ok("CPU 架构含 arm64-v8a，内嵌 Python 可用");
        else bad("当前架构 " + android.text.TextUtils.join("/", Build.SUPPORTED_ABIS) + "，内嵌 Python 只支持 arm64-v8a");

        try {
            android.content.pm.PackageInfo pi = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
            info("版本 v" + pi.versionName + "（versionCode " + pi.versionCode + "）· 包名 " + pi.packageName);
        } catch (Exception e) {
            warnL("读不到版本信息");
        }

        String py = PythonBridge.version(ctx);
        if (py.startsWith("不可用")) bad("内嵌 Python 不可用：" + py);
        else ok("内嵌 Python " + py + " 已就绪");
    }

    // ================= 2 本地数据库 =================
    private void checkDb() {
        sec("2/12 本地数据库");
        SQLiteDatabase db = null;
        try {
            db = AppDB.get(ctx).getWritableDatabase();
            ok("数据库已打开（novel_writer.db）");
        } catch (Exception e) {
            bad("数据库打不开：" + e.getMessage());
            return;
        }

        try {
            Cursor c = db.rawQuery("PRAGMA integrity_check", null);
            String r = "";
            if (c.moveToFirst()) r = c.getString(0);
            c.close();
            if ("ok".equalsIgnoreCase(r)) ok("完整性检查通过（integrity_check = ok）");
            else bad("完整性检查异常：" + r);
        } catch (Exception e) {
            warnL("完整性检查跑不了：" + e.getMessage());
        }

        try {
            List<String> tables = new ArrayList<>();
            Cursor c = db.rawQuery("SELECT name FROM sqlite_master WHERE type='table'", null);
            while (c.moveToNext()) tables.add(c.getString(0));
            c.close();
            boolean n1 = tables.contains("novels"), n2 = tables.contains("chats");
            if (n1 && n2) ok("表结构完整：novels / chats");
            else bad("缺表：" + (n1 ? "" : "novels ") + (n2 ? "" : "chats"));
        } catch (Exception e) {
            bad("读表清单失败：" + e.getMessage());
        }

        // 写入自测：事务内插一条再回滚，不留脏数据
        try {
            db.beginTransaction();
            db.execSQL("INSERT INTO novels (title, author, content, chars, summary, breakdown, created_at)"
                    + " VALUES ('__selfcheck__','','自检写入测试',8,'','',0)");
            Cursor c = db.rawQuery("SELECT content FROM novels WHERE title='__selfcheck__'", null);
            boolean got = c.moveToFirst() && "自检写入测试".equals(c.getString(0));
            c.close();
            db.endTransaction();   // 未 setTransactionSuccessful，自动回滚
            if (got) ok("写入 / 读回 / 回滚 自测通过（未留脏数据）");
            else bad("写入后读不回来，数据库可能不可写");
        } catch (Exception e) {
            try {
                db.endTransaction();
            } catch (Exception ignore) {
            }
            bad("写入自测失败：" + e.getMessage());
        }

        try {
            List<AppDB.Novel> ns = AppDB.get(ctx).getNovels();
            int chars = 0;
            for (AppDB.Novel n : ns) chars += n.chars;
            info("现有书架 " + ns.size() + " 本 · 累计 " + chars + " 字");
        } catch (Exception ignore) {
        }
    }

    // ================= 3 存储 =================
    private void checkStorage() {
        sec("3/12 存储读写");
        File f = new File(ctx.getFilesDir(), ".selfcheck.tmp");
        try {
            FileOutputStream fos = new FileOutputStream(f);
            fos.write("自检写入".getBytes("UTF-8"));
            fos.close();
            byte[] b = new byte[12];
            java.io.FileInputStream fis = new java.io.FileInputStream(f);
            int n = fis.read(b);
            fis.close();
            f.delete();
            if (n > 0) ok("应用私有目录可读可写（files/）");
            else bad("写入成功但读不回来");
        } catch (Exception e) {
            bad("私有目录不可写：" + e.getMessage());
        }

        try {
            File cache = new File(ctx.getCacheDir(), ".selfcheck.tmp");
            FileOutputStream fos = new FileOutputStream(cache);
            fos.write(1);
            fos.close();
            cache.delete();
            ok("缓存目录可写（cache/）");
        } catch (Exception e) {
            bad("缓存目录不可写：" + e.getMessage());
        }

        try {
            StatFs sf = new StatFs(ctx.getFilesDir().getAbsolutePath());
            long mb = sf.getAvailableBytes() / (1024L * 1024L);
            if (mb < 50) warnL("可用空间仅 " + mb + " MB，导出与临时文件可能失败");
            else info("可用空间 " + mb + " MB");
        } catch (Throwable ignore) {
        }
    }

    // ================= 4 网络 =================
    private void checkNetwork() {
        sec("4/12 网络与权限");
        int perm = ctx.getPackageManager().checkPermission("android.permission.INTERNET", ctx.getPackageName());
        if (perm == PackageManager.PERMISSION_GRANTED) ok("已声明联网权限（INTERNET）");
        else bad("缺少 INTERNET 权限，所有 AI 请求都会失败");

        try {
            android.net.ConnectivityManager cm = (android.net.ConnectivityManager)
                    ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
            android.net.NetworkInfo ni = cm == null ? null : cm.getActiveNetworkInfo();
            if (ni != null && ni.isConnected()) ok("当前网络已连接（" + ni.getTypeName() + "）");
            else bad("当前没有可用网络，AI 请求会失败");
        } catch (Exception e) {
            warnL("读不到网络状态：" + e.getMessage());
        }

        String host = "api.deepseek.com";
        try {
            // 专属签名密钥（自带数据安装包靠它）
        String fp = SeedApk.fingerprint(ctx);
        if (fp.startsWith("读不到")) bad("专属签名密钥读不出来：" + fp + "（自带数据安装包不可用）");
        else info("专属签名密钥在手：" + fp.substring(0, 23) + "…（自带数据安装包可用）");

        AppState.Settings s = AppState.get().settings;
            if (s.aiBaseUrl != null && s.aiBaseUrl.startsWith("http")) host = new URL(s.aiBaseUrl).getHost();
        } catch (Exception ignore) {
        }
        Socket raw = null;
        try {
            raw = new Socket();
            raw.connect(new InetSocketAddress(host, 443), 6000);
            SSLSocket ssl = (SSLSocket) ((javax.net.ssl.SSLSocketFactory)
                    javax.net.ssl.SSLSocketFactory.getDefault()).createSocket(raw, host, 443, true);
            ssl.startHandshake();
            ssl.close();
            ok("TLS 握手成功（" + host + ":443），证书链正常");
        } catch (Exception e) {
            bad("连不上 " + host + ":443：" + e.getMessage());
        } finally {
            try {
                if (raw != null) raw.close();
            } catch (Exception ignore) {
            }
        }
    }

    // ================= 5 AI 配置与真实请求 =================
    private void checkAi() {
        sec("5/12 AI 配置与连通");
        AppState.Settings s = AppState.get().settings;
        info("提供商 " + s.aiProvider + " · 模型 " + (s.aiModel == null || s.aiModel.isEmpty() ? "（默认）" : s.aiModel));
        info("地址 " + (s.aiBaseUrl == null || s.aiBaseUrl.isEmpty() ? "（内置）" : s.aiBaseUrl));
        if (!s.thirdPartyReady()) {
            bad("Key 或地址为空，写作与对话会直接报「未配置第三方 AI」");
            return;
        }
        ok("Key 与地址已填（密钥 " + AppLog.maskKey(s.aiApiKey) + "）");
        if (s.aiThinking && (s.aiThinkModel == null || s.aiThinkModel.isEmpty())) {
            info("深度思考已开，推理模型用提供商默认");
        }

        final String[] res = new String[2];
        final long[] ms = new long[1];
        final CountDownLatch latch = new CountDownLatch(1);
        String base = s.aiBaseUrl, model = s.aiModel;
        try {
            String[] cfg = ApiClient.resolve(s);
            base = cfg[0];
            model = cfg[1];
        } catch (Throwable ignore) {
        }
        ApiClient.ping(base, s.aiApiKey, model, s.aiProvider, (okP, inf, el) -> {
            res[0] = okP ? "1" : "0";
            res[1] = inf;
            ms[0] = el;
            latch.countDown();
        });
        try {
            latch.await(50, TimeUnit.SECONDS);
        } catch (InterruptedException ignore) {
        }
        if (res[0] == null) {
            bad("AI 请求 50 秒无响应（网络被墙或地址不可达）");
        } else if ("1".equals(res[0])) {
            ok("真实请求成功 · " + ms[0] + " ms · " + res[1]);
        } else {
            bad("真实请求失败 · " + ms[0] + " ms · " + res[1]);
        }
        if (s.aiBody != null && !s.aiBody.trim().isEmpty()) {
            info("自定义请求体已配，若返回 400 先清空它再试");
        }
    }

    // ================= 6 规则注入 =================
    private void checkInject() {
        sec("6/12 规则注入");
        String ov = "";
        try {
            ov = SkillLibrary.overlayFor("");
        } catch (Throwable e) {
            bad("规则拼装异常：" + e.getMessage());
            return;
        }
        if (ov.trim().isEmpty()) {
            bad("没有任何规则会被注入，AI 不会按你的设定写");
        } else {
            ok("系统提示注入 " + ov.length() + " 字");
            if (ov.contains("规则总长超限")) warnL("总预算 1.6 万字已满，后面的规则被截断");
        }

        int presetOn = 0;
        StringBuilder names = new StringBuilder();
        for (SkillLibrary.Preset p : SkillLibrary.PRESETS) {
            if (SkillLibrary.isEnabled(p.id)) {
                presetOn++;
                if (names.length() < 30) names.append(p.name).append(" ");
            }
        }
        info("内置 Skill 启用 " + presetOn + " / " + SkillLibrary.PRESETS.length
                + (presetOn > 0 ? "：" + names.toString().trim() : ""));

        int impOn = 0, impAll = 0;
        for (SkillLibrary.Imported im : SkillLibrary.imported()) {
            impAll++;
            if (im.on) impOn++;
        }
        if (impAll == 0) info("未导入本地 Skill");
        else info("导入 Skill " + impAll + " 个，启用 " + impOn + " 个");

        AppState.Settings s = AppState.get().settings;
        if (s.targetPlatform == null || s.targetPlatform.isEmpty()) info("未设投稿目标（不会注入平台要点）");
        else ok("投稿目标已设：" + s.targetPlatform);
        if (s.customSkillOn && s.customSkill != null && !s.customSkill.trim().isEmpty())
            info("自定义全局规则 " + s.customSkill.trim().length() + " 字");
        try {
            String note = SkillPipeline.lastCheckNote(ctx);
            if (note != null && !note.trim().isEmpty()) info("上一轮质检问题会带进下次请求（" + note.length() + " 字）");
        } catch (Throwable ignore) {
        }
    }

    // ================= 7 Skill 自动化 =================
    private void checkPipeline() {
        sec("7/12 Skill 自动化");
        boolean on = SkillPipeline.enabled(ctx);
        if (on) ok("自动化总开关：开"); else info("自动化总开关：关（生成后不会自动跑质检）");

        File root = new File(ctx.getFilesDir(), "skills");
        List<String> scripts = new ArrayList<>();
        collectPy(root, "", scripts, 0);
        if (scripts.isEmpty()) {
            info("没有可运行的脚本（未导入带 .py 的 Skill）");
            return;
        }
        int auto = 0;
        for (String rel : scripts) {
            String[] parts = rel.split("/", 2);
            if (parts.length < 2) continue;
            String role = SkillPipeline.role(ctx, parts[0], parts[1]);
            if ("auto".equals(role)) auto++;
        }
        info("脚本共 " + scripts.size() + " 个，自动运行 " + auto + " 个");
        if (auto > 0 && !on) warnL("有自动脚本但总开关是关的，不会触发");

        List<SkillPipeline.Run> hist = SkillPipeline.history(ctx);
        if (hist.isEmpty()) {
            info("还没有运行记录（生成一章正文后会出现）");
        } else {
            SkillPipeline.Run r = hist.get(0);
            String when = android.text.format.DateFormat.format("MM-dd HH:mm", r.time).toString();
            if (r.skipped) info("最近一次 " + when + " 跳过：" + r.skipReason);
            else if (r.code == 0) ok("最近一次 " + when + " 通过：" + new File(r.script).getName() + " · " + r.ms + " ms");
            else bad("最近一次 " + when + " 失败：" + new File(r.script).getName() + " 退出码 " + r.code);
        }
    }

    private void collectPy(File dir, String prefix, List<String> out, int depth) {
        if (depth > 6) return;
        File[] fs = dir.listFiles();
        if (fs == null) return;
        for (File f : fs) {
            if (f.isDirectory()) collectPy(f, prefix + f.getName() + "/", out, depth + 1);
            else if (f.getName().endsWith(".py")) out.add(prefix + f.getName());
        }
    }

    // ================= 8 书架数据 =================
    private void checkLibrary() {
        sec("8/12 书架与对话数据");
        try {
            List<AppDB.Novel> ns = AppDB.get(ctx).getNovels();
            if (ns.isEmpty()) {
                info("书架为空（新建作品后会出现在这里）");
            } else {
                AppDB.Novel last = ns.get(0);
                ok("书架 " + ns.size() + " 本，最近《" + last.title + "》" + last.chars + " 字");
            }
        } catch (Exception e) {
            bad("读书架失败：" + e.getMessage());
        }
        try {
            List<AppState.ChatMsg> cs = AppDB.get(ctx).getChats();
            info("AI 对话记录 " + cs.size() + " 条");
        } catch (Exception ignore) {
        }
        AppState.Settings s = AppState.get().settings;
        info("笔名 " + (s.penName == null || s.penName.isEmpty() ? "（未设）" : s.penName)
                + " · 每章目标 " + s.chapterGoalChars + " 字 · 流派库 " + s.genreSource);
    }

    // ================= 9 日志与反馈 =================
    private void checkFeedback() {
        sec("9/12 日志与反馈通道");
        try {
            File dir = new File(ctx.getExternalFilesDir(null), "logs");
            if (!dir.exists()) dir.mkdirs();
            File f = new File(dir, ".selfcheck.tmp");
            FileOutputStream fos = new FileOutputStream(f);
            fos.write(1);
            fos.close();
            f.delete();
            ok("操作日志目录可写（外部 files/logs）");
        } catch (Exception e) {
            warnL("日志目录不可写：" + e.getMessage() + "（不影响写作）");
        }
        AppState.Settings s = AppState.get().settings;
        boolean fbUrl = s.feedbackUrl != null && !s.feedbackUrl.trim().isEmpty();
        boolean mail = s.mailUser != null && !s.mailUser.trim().isEmpty()
                && s.mailAuth != null && !s.mailAuth.trim().isEmpty();
        if (fbUrl || mail) ok("反馈通道已配：" + (fbUrl ? "云端直传" : "") + (fbUrl && mail ? " + " : "") + (mail ? "邮箱 SMTP" : ""));
        else info("反馈通道未配（不影响写作，只是发不出意见）");
    }

    // ================= 10 文剧工坊 =================
    private void checkDrama() {
        sec("10/12 文剧工坊（解析 / 分镜 / 互动剧）");
        try {
            List<String[]> rows = com.novel.writer.drama.DramaProbe.check(ctx);
            for (String[] r : rows) {
                String level = r[0] == null ? "" : r[0];
                String text = r[1] == null ? "" : r[1];
                if ("ok".equals(level)) ok(text);
                else if ("bad".equals(level)) bad(text);
                else warnL(text);
            }
        } catch (Throwable e) {
            bad("文剧工坊自检异常：" + e.getClass().getSimpleName() + " " + e.getMessage());
        }
    }

    // ================= 12 更新通道 =================
    private void checkUpdate() {
        sec("12/12 更新通道（GitHub Releases）");
        String cur = UpdateChecker.versionName(ctx);
        try {
            long t0 = System.currentTimeMillis();
            UpdateChecker.Release r = UpdateChecker.fetch();
            long ms = System.currentTimeMillis() - t0;
            ok("GitHub 接口连通（" + ms + " ms），最新 v" + r.version + " · " + r.apkName
                    + " · " + (r.apkSize <= 0 ? "大小未知" : (r.apkSize / 1048576) + " MB"));
            if (UpdateChecker.compare(r.version, cur) > 0) info("当前 v" + cur + "，有可更新的版本");
            else ok("当前 v" + cur + " 已是最新");
            String u = r.apkUrl;
            if (u.startsWith("https://github.com/") || u.startsWith("https://objects.githubusercontent.com/"))
                ok("安装包直链走 GitHub HTTPS");
            else warnL("安装包直链不在 GitHub 域名下：" + u);
        } catch (Throwable e) {
            String m = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            warnL("更新通道暂不可用：" + m + "（无网络或接口限流时会出现，不影响写作）");
        }
    }

    // ================= 11 关键类 =================
    private void checkClasses() {
        sec("11/12 关键模块");
        String[] cls = {"com.novel.writer.MainActivity", "com.novel.writer.ChatActivity",
                "com.novel.writer.Generator", "com.novel.writer.ApiClient",
                "com.novel.writer.SkillLibrary", "com.novel.writer.AppDB",
                "com.novel.writer.PythonBridge", "com.novel.writer.ChapterSplitter",
                "com.novel.writer.Backup", "com.novel.writer.SeedRestore", "com.novel.writer.SeedApk",
                "com.novel.writer.sign.ApkSigner",
                "com.novel.writer.drama.DramaActivity", "com.novel.writer.drama.PlayActivity"};
        int okN = 0;
        StringBuilder miss = new StringBuilder();
        for (String c : cls) {
            try {
                Class.forName(c);
                okN++;
            } catch (Throwable t) {
                miss.append(c.substring(c.lastIndexOf('.') + 1)).append(" ");
            }
        }
        if (okN == cls.length) ok("核心类全部可加载（" + okN + "/" + cls.length + "）");
        else bad("缺类：" + miss.toString().trim() + "（APK 可能不完整，建议重装）");

        AppState.Settings s = AppState.get().settings;
        String wp = s.wallpaperPath;
        if (wp != null && !wp.isEmpty()) {
            if (new File(wp).exists()) info("自定义壁纸在：" + new File(wp).getName());
            else warnL("自定义壁纸文件不存在，会退回纯色背景");
        }
        info("主题 " + s.themeName + " / " + s.themeMode + " · 字号 " + s.fontScale);
    }

    /** 给外部读的最近一次统计（供日志） */
    public int failCount() {
        return fail;
    }
}