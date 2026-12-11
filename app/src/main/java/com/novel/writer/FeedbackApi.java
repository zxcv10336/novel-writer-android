package com.novel.writer;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 云端反馈上报：用户只需写内容，App 直接 POST 到开发者部署的中转云函数，
 * 由中转服务转发到接收邮箱。免去用户填写邮箱 / SMTP 授权码；界面不展示收件邮箱。
 * 纯原生 HttpURLConnection，不依赖第三方库。
 */
public class FeedbackApi {

    public interface Callback {
        void onResult(String info);
        void onError(String msg);
    }

    /** 异步提交反馈。内容非空、接口地址已配置才会发起；结果回调主线程。 */
    public static void submit(final Context ctx,
                              final String endpoint,
                              final String content,
                              final boolean attachLog,
                              final Callback cb) {
        if (endpoint == null || endpoint.trim().isEmpty()) {
            cb.onError("反馈通道未配置：请先部署中转云函数，并把接口地址粘贴到设置页");
            return;
        }
        if (content == null || content.trim().isEmpty()) {
            cb.onError("反馈内容为空");
            return;
        }
        final String url = endpoint.trim();
        Thread t = new Thread(new Runnable() {
            @Override public void run() {
                String ts = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(new Date());
                try {
                    JSONObject body = new JSONObject();
                    body.put("content", content.trim());
                    body.put("attach_log", attachLog);
                    if (attachLog) body.put("log_text", AppLog.exportText(ctx));
                    body.put("timestamp", ts);
                    body.put("app_version", "v1.19");

                    AppLog.log(ctx, AppLog.MAIL, "云端反馈提交中｜接口=" + safeUrl(url) + "｜附加日志=" + attachLog);

                    HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
                    conn.setRequestMethod("POST");
                    conn.setConnectTimeout(15000);
                    conn.setReadTimeout(20000);
                    conn.setDoOutput(true);
                    conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
                    conn.setRequestProperty("Accept", "application/json");
                    OutputStream os = conn.getOutputStream();
                    os.write(body.toString().getBytes("UTF-8"));
                    os.flush();
                    os.close();

                    int code = conn.getResponseCode();
                    StringBuilder sb = new StringBuilder();
                    BufferedReader rd = new BufferedReader(new InputStreamReader(
                            code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream(), "UTF-8"));
                    String line;
                    while ((line = rd.readLine()) != null) sb.append(line);
                    rd.close();
                    conn.disconnect();

                    if (code >= 200 && code < 300) {
                        String resp = sb.toString().trim();
                        AppLog.log(ctx, AppLog.MAIL, "云端反馈提交成功｜HTTP " + code + "｜响应=" + resp);
                        final String info = resp.isEmpty() ? "服务器已接收" : resp;
                        post(ctx, new Runnable() { @Override public void run() { cb.onResult(info); } });
                    } else {
                        String err = sb.toString().trim();
                        AppLog.log(ctx, AppLog.MAIL, "云端反馈提交失败｜HTTP " + code + "｜" + err);
                        post(ctx, new Runnable() { @Override public void run() { cb.onError("提交失败（HTTP " + code + "）：" + (err.isEmpty() ? "服务器无响应" : err)); } });
                    }
                } catch (final Exception e) {
                    AppLog.log(ctx, AppLog.MAIL, "云端反馈提交异常：" + e);
                    post(ctx, new Runnable() { @Override public void run() { cb.onError("提交失败：" + e.getMessage()); } });
                }
            }
        });
        t.setDaemon(true);
        t.start();
    }

    private static void post(Context ctx, Runnable r) {
        try { new Handler(Looper.getMainLooper()).post(r); }
        catch (Exception e) { }
    }

    /** 日志脱敏：接口地址只留协议与主机，去掉路径与查询参数 */
    private static String safeUrl(String url) {
        try {
            URL u = new URL(url);
            return u.getProtocol() + "://" + u.getHost();
        } catch (Exception e) { return "（地址不可解析）"; }
    }
}
