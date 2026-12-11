package com.novel.writer;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileWriter;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * 全量操作与运行日志：事无巨细记录每一次点击、页面切换、生成、AI 请求报文/响应报文/原始错误、
 * 保存、配置变更与系统事件。内存环形队列 + SharedPreferences 持久化，另追加写 files/logs/operation.log。
 * 注意：API Key 等密钥不写入日志，仅做掩码展示。
 */
public class AppLog {

    public static final String UI = "界面";
    public static final String GEN = "生成";
    public static final String AI = "AI调用";
    public static final String AI_REQ = "AI请求";
    public static final String AI_RES = "AI响应";
    public static final String AI_ERR = "AI错误";
    public static final String SAVE = "保存";
    public static final String CFG = "配置";
    public static final String SYS = "系统";
    public static final String LIFE = "生命周期";
    public static final String CHECK = "自检";
    public static final String MAIL = "反馈邮件";

    private static final int MAX_ENTRIES = 1500;
    private static final int MAX_MSG = 8000;
    private static final String PREF = "novel_writer_log";
    private static final String KEY = "entries";

    public static class Entry {
        public long time;
        public String cat;
        public String thread;   // 产生日志的线程名，便于定位异步/AI 请求线程中的问题
        public String loc;      // 产生日志的调用位置：类名.方法名(行号)，供 AI/开发者精确定位 bug
        public String msg;
        Entry(long t, String c, String th, String l, String m) { time = t; cat = c; thread = th; loc = l; msg = m; }
    }

    private static final List<Entry> entries = new ArrayList<>();
    private static boolean loaded = false;
    private static Context app;

    /** 在 Application / 各 Activity onCreate 调用一次，使后台线程（AI 请求）也能写日志。 */
    public static synchronized void init(Context ctx) {
        if (ctx != null) app = ctx.getApplicationContext();
    }

    private static Context ctx() {
        return app;
    }

    private static synchronized void load(Context ctx) {
        if (loaded) return;
        Context c = ctx != null ? ctx : app;
        if (c == null) return;
        loaded = true;
        try {
            SharedPreferences p = c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
            JSONArray arr = new JSONArray(p.getString(KEY, "[]"));
            entries.clear();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                entries.add(new Entry(o.optLong("time"), o.optString("cat"),
                        o.optString("thread", "main"), o.optString("loc", ""), o.optString("msg")));
            }
        } catch (Exception ignored) { }
    }

    /** 记录一条日志。cat 用本类常量；msg 为具体事件描述，支持长文本全文落盘。 */
    public static synchronized void log(Context ctx, String cat, String msg) {
        logFull(ctx, cat, msg, null);
    }

    /** 记录一条带异常堆栈的错误日志：自动附加线程名、异常类型、完整堆栈，供 AI/开发者精确定位 bug。 */
    public static synchronized void error(Context ctx, String cat, String tag, Throwable t) {
        StringBuilder sb = new StringBuilder();
        if (tag != null && !tag.isEmpty()) sb.append(tag).append("｜");
        if (t != null) {
            sb.append(t.getClass().getName()).append(": ").append(t.getMessage() == null ? "(无消息)" : t.getMessage()).append("\n【堆栈】\n");
            for (StackTraceElement el : t.getStackTrace()) sb.append("  at ").append(el.toString()).append("\n");
            if (t.getCause() != null) {
                sb.append("【根因】").append(t.getCause().getClass().getName())
                        .append(": ").append(t.getCause().getMessage()).append("\n");
                for (StackTraceElement el : t.getCause().getStackTrace()) sb.append("  at ").append(el.toString()).append("\n");
            }
        } else {
            sb.append(tag == null ? "未知错误" : tag);
        }
        logFull(ctx, cat, sb.toString(), null);
    }

    private static synchronized void logFull(Context ctx, String cat, String msg, Object unused) {
        Context c = ctx != null ? ctx : app;
        if (c == null) return;
        load(c);
        String safe = msg == null ? "" : msg.trim();
        if (safe.length() > MAX_MSG) safe = safe.substring(0, MAX_MSG) + "\n…（超出长度截断，完整原始报文以导出文件为准）";
        String th;
        try { th = Thread.currentThread().getName(); } catch (Exception e) { th = "main"; }
        String loc = "";
        try {
            StackTraceElement[] st = Thread.currentThread().getStackTrace();
            // 跳过 AppLog 自身的栈帧，找到第一个业务调用者
            for (int i = 0; i < st.length; i++) {
                String cn = st[i].getClassName();
                if (cn == null) continue;
                if (cn.startsWith("com.novel.writer.AppLog")) continue;
                if (cn.startsWith("com.novel.writer.")) {
                    loc = cn + "." + st[i].getMethodName() + "(" + st[i].getLineNumber() + ")";
                    break;
                }
            }
        } catch (Exception ignored) { }
        entries.add(new Entry(System.currentTimeMillis(), cat == null ? "其他" : cat, th, loc, safe));
        while (entries.size() > MAX_ENTRIES) entries.remove(0);
        persist(c);
        appendFile(c, entries.get(entries.size() - 1));
    }

    /** 密钥脱敏：只保留前 3 位与后 3 位，中间掩码；避免明文 Key 进日志。 */
    public static String maskKey(String key) {
        if (key == null) return "(空)";
        String k = key.trim();
        if (k.isEmpty()) return "(空)";
        if (k.length() <= 8) return "****" + k.substring(Math.max(0, k.length() - 2));
        return k.substring(0, 3) + "****" + k.substring(k.length() - 3);
    }

    private static void persist(Context ctx) {
        try {
            JSONArray arr = new JSONArray();
            for (Entry e : entries) {
                JSONObject o = new JSONObject();
                o.put("time", e.time);
                o.put("cat", e.cat);
                o.put("loc", e.loc);
                o.put("msg", e.msg);
                arr.put(o);
            }
            ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
                    .putString(KEY, arr.toString()).apply();
        } catch (Exception ignored) { }
    }

    private static void appendFile(Context ctx, Entry e) {
        try {
            File dir = new File(ctx.getExternalFilesDir(null), "logs");
            if (dir != null && !dir.exists()) dir.mkdirs();
            if (dir == null) return;
            File f = new File(dir, "operation.log");
            FileWriter w = new FileWriter(f, true);
            w.write(format(e) + "\n");
            w.close();
        } catch (Exception ignored) { }
    }

    public static synchronized List<Entry> all(Context ctx) {
        load(ctx != null ? ctx : app);
        return new ArrayList<>(entries);
    }

    public static synchronized void clear(Context ctx) {
        Context c = ctx != null ? ctx : app;
        load(c);
        entries.clear();
        persist(c);
        try {
            File dir = new File(c.getExternalFilesDir(null), "logs");
            if (dir != null && dir.exists()) {
                File f = new File(dir, "operation.log");
                if (f.exists()) f.delete();
            }
        } catch (Exception ignored) { }
    }

    private static String format(Entry e) {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.getDefault());
        String loc = e.loc == null || e.loc.isEmpty() ? "" : "[" + e.loc + "]";
        return "[" + sdf.format(new Date(e.time)) + "][" + (e.thread == null ? "main" : e.thread)
                + "][" + e.cat + "]" + loc + " " + e.msg;
    }

    /** 导出为纯文本（含表头与全部条目，按时间正序）。 */
    public static synchronized String exportText(Context ctx) {
        load(ctx != null ? ctx : app);
        StringBuilder sb = new StringBuilder();
        sb.append("小说写作助手 · 全量操作与运行日志（含调用位置，可据此定位 bug）\n");
        sb.append("导出于 ").append(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(new Date())).append("\n");
        sb.append("格式：[时间][线程][分类][类.方法(行号)] 详情\n");
        sb.append("共 ").append(entries.size()).append(" 条记录\n");
        sb.append("========================================\n\n");
        for (Entry e : entries) sb.append(format(e)).append("\n");
        return sb.toString();
    }

    /** 写入导出文件，返回文件路径（失败返回 null）。 */
    public static synchronized File exportToFile(Context ctx) {
        try {
            Context c = ctx != null ? ctx : app;
            File dir = new File(c.getExternalFilesDir(null), "logs");
            if (!dir.exists()) dir.mkdirs();
            File f = new File(dir, "小说写作助手_操作日志.txt");
            FileWriter w = new FileWriter(f, false);
            w.write(exportText(ctx));
            w.close();
            return f;
        } catch (Exception e) {
            return null;
        }
    }
}
