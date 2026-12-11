package com.novel.writer;

import android.content.Context;

import com.chaquo.python.PyObject;
import com.chaquo.python.Python;
import com.chaquo.python.android.AndroidPlatform;

import org.json.JSONObject;

/**
 * 内置 CPython 桥：把 Skill 包里的 .py 脚本放到应用私有目录里真跑起来。
 * 运行环境是 Chaquopy 打包的 CPython（arm64-v8a），只用标准库；
 * 缺第三方库时脚本会抛 ModuleNotFoundError，异常原文会回传到界面上。
 */
public class PythonBridge {

    private static boolean started = false;

    public static class Result {
        public boolean ok;          // 桥本身是否跑通（不代表脚本成功）
        public int code;            // 脚本退出码
        public String out = "";
        public String err = "";
        public String version = "";
        public String msg = "";
        public long ms;
    }

    private static synchronized void ensure(Context ctx) {
        if (!started) {
            Python.start(new AndroidPlatform(ctx.getApplicationContext()));
            started = true;
        }
    }

    public static boolean isStarted() {
        return started;
    }

    /** 解释器版本，比如 "3.8.20"；首次调用会解压运行时，稍慢 */
    public static String version(Context ctx) {
        try {
            ensure(ctx);
            return Python.getInstance().getModule("sys").get("version").toString().split(" ")[0];
        } catch (Throwable t) {
            return "不可用：" + t.getClass().getSimpleName();
        }
    }

    /** 运行脚本：script 为绝对路径，argsJson 形如 ["--x","1"]，可为空 */
    public static Result runScript(Context ctx, java.io.File script, String argsJson) {
        return runScript(ctx, script, argsJson, "");
    }

    public static Result runScript(Context ctx, java.io.File script, String argsJson, String envJson) {
        Result r = new Result();
        long t0 = System.currentTimeMillis();
        try {
            ensure(ctx);
            PyObject mod = Python.getInstance().getModule("skillrun");
            String raw = mod.callAttr("run", script.getAbsolutePath(),
                    script.getParent() == null ? "" : script.getParent(),
                    argsJson == null ? "" : argsJson,
                    envJson == null ? "" : envJson).toString();
            JSONObject o = new JSONObject(raw);
            r.code = o.optInt("code", 0);
            r.out = o.optString("out", "");
            r.err = o.optString("err", "");
            r.version = o.optString("version", "");
            r.ok = true;
        } catch (Throwable t) {
            r.ok = false;
            String m = t.getMessage();
            r.msg = t.getClass().getSimpleName() + (m == null ? "" : "：" + m);
        }
        r.ms = System.currentTimeMillis() - t0;
        return r;
    }
}
