package com.novel.writer;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Skill 自动化管线：生成完一段正文后，自动跑该 Skill 里的质检脚本（gate / check / lint …），
 * 结果落到「最近运行」记录里；不通过时把结论写进 last_note，下一次 AI 请求会带上它，
 * 等于让模型看到自己上一轮被挑出的问题。脚本参数复用运行面板里手工跑过一次的那套。
 */
public class SkillPipeline {

    public static final String PREF = "skill_auto";
    private static final String K_ON = "on";
    private static final String K_HIST = "hist";
    private static final String K_NOTE = "last_note";

    public interface Callback {
        void onDone(List<Run> runs);
    }

    public static class Run {
        public long time;
        public String skill = "";
        public String script = "";
        public int code;
        public long ms;
        public String out = "";
        public String err = "";
        public boolean skipped;
        public String skipReason = "";
    }

    public static boolean enabled(Context c) {
        return prefs(c).getBoolean(K_ON, true);
    }

    public static void setEnabled(Context c, boolean v) {
        prefs(c).edit().putBoolean(K_ON, v).apply();
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    /** 角色：auto（生成后自动跑）/ manual（只在面板里手动）/ off */
    public static String role(Context c, String skill, String rel) {
        String v = prefs(c).getString("role:" + skill + "/" + rel, null);
        if (v != null) return v;
        return guess(rel);
    }

    public static void cycleRole(Context c, String skill, String rel) {
        String cur = role(c, skill, rel);
        String next = "auto".equals(cur) ? "manual" : ("manual".equals(cur) ? "off" : "auto");
        prefs(c).edit().putString("role:" + skill + "/" + rel, next).apply();
    }

    /** 默认判定：名字像闸门/检查的脚本自动跑，其余先不自动，避免误触发有副作用的脚本 */
    private static String guess(String rel) {
        String n = rel.toLowerCase();
        if (n.matches(".*(gate|check|lint|redline|review|validate|audit|critique).*\\.py")) return "auto";
        return "manual";
    }

    /** 某技能目录下的脚本清单（相对路径） */
    public static List<String> scripts(Context c, String skill) {
        List<String> out = new ArrayList<>();
        collect(new File(c.getFilesDir(), "skills/" + skill), "", out);
        return out;
    }

    private static void collect(File dir, String prefix, List<String> out) {
        File[] fs = dir.listFiles();
        if (fs == null) return;
        java.util.Arrays.sort(fs);
        for (File f : fs) {
            if (f.getName().equals("_files.txt")) continue;
            if (f.isDirectory()) collect(f, prefix + f.getName() + "/", out);
            else if (f.getName().toLowerCase().endsWith(".py")) out.add(prefix + f.getName());
        }
    }

    /** 场景触发：把本次正文写进临时文件，按顺序跑所有 auto 脚本 */
    public static void trigger(final Context ctx, final String scene, final String text, final Callback cb) {
        if (!enabled(ctx)) {
            if (cb != null) cb.onDone(new ArrayList<Run>());
            return;
        }
        final List<SkillLibrary.Imported> skills = SkillLibrary.imported();
        new Thread(() -> {
            List<Run> runs = new ArrayList<>();
            String textPath = "";
            if (text != null && !text.trim().isEmpty()) {
                try {
                    File dir = new File(ctx.getCacheDir(), "skill_auto");
                    if (!dir.exists()) dir.mkdirs();
                    File f = new File(dir, "input.txt");
                    FileOutputStream fos = new FileOutputStream(f);
                    fos.write(text.getBytes("UTF-8"));
                    fos.close();
                    textPath = f.getAbsolutePath();
                } catch (Exception ignore) {
                }
            }
            for (SkillLibrary.Imported im : skills) {
                if (!im.on) continue;
                for (String rel : scripts(ctx, im.name)) {
                    if (!"auto".equals(role(ctx, im.name, rel))) continue;
                    File script = new File(new File(ctx.getFilesDir(), "skills/" + im.name), rel);
                    Run r = new Run();
                    r.time = System.currentTimeMillis();
                    r.skill = im.name;
                    r.script = rel;
                    String savedArgs = ctx.getSharedPreferences("py_run", Context.MODE_PRIVATE)
                            .getString(script.getAbsolutePath(), "");
                    String argsLine = savedArgs;
                    if (argsLine.isEmpty()) {
                        String posName = firstPositional(script);
                        boolean needFlag = hasRequiredArgs(script);
                        if (posName != null && !needFlag && !textPath.isEmpty()) {
                            // 脚本要一个位置参数（如 gate_check.py file）：直接把本轮正文喂进去
                            argsLine = textPath;
                        } else if (needFlag) {
                            r.skipped = true;
                            r.skipReason = "没配参数（先在运行面板手工跑一次，参数会被记住）";
                            runs.add(r);
                            continue;
                        }
                    }
                    PythonBridge.Result pr = PythonBridge.runScript(ctx, script, toArgs(argsLine), env(scene, textPath, im.name));
                    r.code = pr.code;
                    r.ms = pr.ms;
                    r.out = pr.out;
                    r.err = pr.err;
                    if (!pr.ok) {
                        r.err = "解释器启动失败：" + pr.msg;
                        r.code = -1;
                    }
                    runs.add(r);
                }
            }
            saveRuns(ctx, runs);
            saveNote(ctx, runs);
            if (cb != null) {
                final List<Run> fin = runs;
                new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> cb.onDone(fin));
            }
        }).start();
    }

    /** 读脚本源码，取第一个位置参数名（不带 - 前缀）；没有则 null */
    private static String firstPositional(File script) {
        try {
            if (script.length() > 400000) return null;
            byte[] b = new byte[(int) script.length()];
            java.io.FileInputStream fis = new java.io.FileInputStream(script);
            int read = 0;
            while (read < b.length) {
                int n = fis.read(b, read, b.length - read);
                if (n < 0) break;
                read += n;
            }
            fis.close();
            String s = new String(b, "UTF-8");
            java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("add_argument\\(\\s*[\"']([A-Za-z_][A-Za-z0-9_]*)[\"']")
                    .matcher(s);
            if (m.find()) return m.group(1);
            return null;
        } catch (Exception e) {
            return null;
        }
    }

    private static boolean hasRequiredArgs(File script) {
        try {
            if (script.length() > 400000) return false;
            byte[] b = new byte[(int) script.length()];
            java.io.FileInputStream fis = new java.io.FileInputStream(script);
            int read = 0;
            while (read < b.length) {
                int n = fis.read(b, read, b.length - read);
                if (n < 0) break;
                read += n;
            }
            fis.close();
            String s = new String(b, "UTF-8");
            return s.contains("required=True");
        } catch (Exception e) {
            return false;
        }
    }

    private static String toArgs(String line) {
        if (line == null || line.trim().isEmpty()) return "";
        StringBuilder sb = new StringBuilder("[");
        boolean first = true;
        for (String t : line.trim().split("\\s+")) {
            if (t.isEmpty()) continue;
            if (!first) sb.append(",");
            sb.append(JSONObject.quote(t));
            first = false;
        }
        return sb.append("]").toString();
    }

    private static String env(String scene, String textPath, String skill) {
        try {
            JSONObject o = new JSONObject();
            o.put("SKILL_SCENE", scene == null ? "" : scene);
            o.put("SKILL_TEXT_FILE", textPath == null ? "" : textPath);
            o.put("SKILL_NAME", skill == null ? "" : skill);
            return o.toString();
        } catch (Exception e) {
            return "";
        }
    }

    private static void saveRuns(Context c, List<Run> runs) {
        try {
            JSONArray arr = new JSONArray();
            // 新记录在前，保留最近 30 条
            for (Run r : runs) arr.put(toJson(r));
            JSONArray old = new JSONArray(prefs(c).getString(K_HIST, "[]"));
            for (int i = 0; i < old.length() && arr.length() < 30; i++) arr.put(old.get(i));
            prefs(c).edit().putString(K_HIST, arr.toString()).apply();
        } catch (Exception ignore) {
        }
    }

    private static JSONObject toJson(Run r) throws Exception {
        JSONObject o = new JSONObject();
        o.put("t", r.time);
        o.put("s", r.skill);
        o.put("p", r.script);
        o.put("c", r.code);
        o.put("ms", r.ms);
        o.put("o", r.out.length() > 4000 ? r.out.substring(0, 4000) : r.out);
        o.put("e", r.err.length() > 4000 ? r.err.substring(0, 4000) : r.err);
        o.put("sk", r.skipped);
        o.put("sr", r.skipReason);
        return o;
    }

    public static List<Run> history(Context c) {
        List<Run> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs(c).getString(K_HIST, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                Run r = new Run();
                r.time = o.optLong("t");
                r.skill = o.optString("s");
                r.script = o.optString("p");
                r.code = o.optInt("c");
                r.ms = o.optLong("ms");
                r.out = o.optString("o");
                r.err = o.optString("e");
                r.skipped = o.optBoolean("sk");
                r.skipReason = o.optString("sr");
                out.add(r);
            }
        } catch (Exception ignore) {
        }
        return out;
    }

    public static void clearHistory(Context c) {
        prefs(c).edit().remove(K_HIST).apply();
    }

    /** 把不通过的结论写给下一次 AI 请求；全通过或跳过则清空 */
    private static void saveNote(Context c, List<Run> runs) {
        StringBuilder sb = new StringBuilder();
        for (Run r : runs) {
            if (r.skipped || r.code == 0) continue;
            String detail = r.err.trim().isEmpty() ? r.out.trim() : r.err.trim();
            if (detail.length() > 240) detail = detail.substring(0, 240) + "…";
            detail = detail.replace("\n", " ");
            if (sb.length() > 0) sb.append("\n");
            sb.append("· ").append(r.script).append("（退出码 ").append(r.code).append("）：").append(detail);
        }
        prefs(c).edit().putString(K_NOTE, sb.toString()).apply();
    }

    /** 供 SkillLibrary 注入用：上一轮质检挑出的问题 */
    public static String lastCheckNote(Context c) {
        return prefs(c).getString(K_NOTE, "");
    }

    public static List<Run> lastRuns(Context c, int n) {
        List<Run> all = history(c);
        return all.size() > n ? all.subList(0, n) : all;
    }
}
