package com.novel.writer.drama;

import android.content.Context;
import android.content.SharedPreferences;

import com.novel.writer.ApiClient;
import com.novel.writer.AppState;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStreamWriter;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * 文剧工坊的 AI 能力：分镜润色、支线增强、场景配图。
 * 文本走 App 里已配置的第三方接口（复用 ApiClient，含全局 Skill 注入与请求日志），
 * 生图走 OpenAI 兼容的 /images/generations，模型名单独一栏。
 */
final class DramaAI {

    private final Context ctx;

    DramaAI(Context ctx) {
        this.ctx = ctx.getApplicationContext();
    }

    private SharedPreferences prefs() {
        return ctx.getSharedPreferences("drama_ai", Context.MODE_PRIVATE);
    }

    String imageModel() {
        return prefs().getString("image_model", "");
    }

    void setImageModel(String m) {
        prefs().edit().putString("image_model", m == null ? "" : m.trim()).apply();
    }

    boolean textReady() {
        AppState.Settings s = AppState.get().settings;
        return s != null && s.thirdPartyReady();
    }

    boolean imageReady() {
        return textReady() && !imageModel().isEmpty();
    }

    /** 阻塞式对话：内部起后台线程跑 ApiClient，再在这里等结果，方便在 Work 里顺序编排 */
    private String chat(String system, String user, double temperature) throws Exception {
        AppState.Settings s = AppState.get().settings;
        String[] base = ApiClient.resolve(s);
        final String[] holder = new String[]{null};
        final String[] err = new String[]{null};
        final CountDownLatch latch = new CountDownLatch(1);
        ApiClient.chatV3(system, user, base[0], s.aiApiKey, base[1], s.aiProvider,
                s.aiHeaders, s.aiBody, s.aiEffort, new ApiClient.Callback() {
                    @Override public void onResult(String content) {
                        holder[0] = content;
                        latch.countDown();
                    }

                    @Override public void onError(String msg) {
                        err[0] = msg;
                        latch.countDown();
                    }
                });
        if (!latch.await(180, TimeUnit.SECONDS)) throw new IllegalStateException("AI 超时（180 秒）");
        if (err[0] != null) throw new IllegalStateException(err[0]);
        if (holder[0] == null) throw new IllegalStateException("AI 没有返回内容");
        return holder[0];
    }

    private static String cleanJson(String raw) {
        String s = raw == null ? "" : raw.trim();
        s = s.replace("```json", "").replace("```", "").trim();
        if (s.startsWith("{")) s = "[" + s + "]";
        return s;
    }

    // ================= 分镜润色 =================

    /**
     * 通读润色：按场送，带上人物表、本场场次信息、上一场结尾与上一批的画面，
     * 让每一批都接着前一批往下写，不会各写各的。
     */
    Map<Integer, String> polishShots(String bookTitle, List<DramaModel.Shot> shots, String sceneHead,
                                     String sceneText, String bible, String prevTail) {
        Map<Integer, String> out = new LinkedHashMap<>();
        if (!textReady() || shots.isEmpty()) return out;
        int batchSize = 12;
        String tail = prevTail == null ? "" : prevTail;
        for (int start = 0; start < shots.size(); start += batchSize) {
            List<DramaModel.Shot> batch = shots.subList(start, Math.min(start + batchSize, shots.size()));
            try {
                JSONArray payload = new JSONArray();
                for (DramaModel.Shot s : batch) {
                    JSONObject o = new JSONObject();
                    o.put("no", s.no);
                    o.put("size", s.size);
                    o.put("tag", s.tag == null ? "" : s.tag);
                    o.put("visual", s.visual);
                    o.put("line", s.line == null ? "" : s.line);
                    payload.put(o);
                }
                String user = "你是短剧分镜师，正在把小说《" + bookTitle + "》改成能一集接一集连着看的短剧。\n"
                        + (bible == null || bible.isEmpty() ? "" : "【全剧人物与地点】" + cut(bible, 220) + "\n")
                        + "【本场】" + cut(sceneHead, 40) + "\n"
                        + (tail.isEmpty() ? "" : "【刚过去的一段】" + cut(tail, 200) + "\n")
                        + "【本场原文（节选）】" + cut(sceneText, 700) + "\n"
                        + "【这批初版分镜】" + payload + "\n\n"
                        + "请逐镜重写 visual（画面），规则：\n"
                        + "1) 第一批的第一镜要交代「这场是怎么从上一场过来的」：同空间就用同一件器物、同一盏灯、同一个动作的余势接住；"
                        + "换空间或跨时间就写出脚步、门轴、光线变化，不许凭空换景，不许偷偷改掉时间；\n"
                        + "2) 一句中文不超过 46 字，写清景别、机位、光线方向、前后景关系，不复述台词，不出现“镜头”二字，不堆形容词；\n"
                        + "3) 人物称呼、衣着、道具、光线方向在本场前后保持一致，相邻两镜不要重复机位与景别；\n"
                        + "4) 台词一字不改，只改 visual。\n"
                        + "只输出 JSON 数组，元素形如 {\"no\": 1, \"visual\": \"...\"}，不要任何解释或代码块标记。";
                String raw = chat("你是电影摄影指导，只输出严格 JSON。", user, 0.6);
                JSONArray arr = new JSONArray(cleanJson(raw));
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.getJSONObject(i);
                    int no = o.optInt("no", -1);
                    String v = o.optString("visual", "").trim();
                    if (no > 0 && !v.isEmpty()) out.put(no, v);
                }
                DramaModel.Shot last = batch.get(batch.size() - 1);
                String patched = out.get(last.no);
                tail = (patched != null && !patched.isEmpty() ? patched : last.visual)
                        + (last.line == null || last.line.isEmpty() ? "" : " 「" + last.line + "」");
            } catch (Exception ignored) {
            }
        }
        return out;
    }

    // ================= 互动剧增强 =================

    /** 返回 id -> {visual, text} */
    Map<String, String[]> enrichGame(DramaModel.GameScript g, String worldHint,
                                     Step p) {
        Map<String, String[]> out = new LinkedHashMap<>();
        if (!textReady()) return out;
        int batchSize = 12;
        int total = g.nodes.size();
        int done = 0;
        for (int start = 0; start < total; start += batchSize) {
            List<DramaModel.StoryNode> batch = g.nodes.subList(start, Math.min(start + batchSize, total));
            try {
                JSONArray payload = new JSONArray();
                for (DramaModel.StoryNode n : batch) {
                    JSONObject o = new JSONObject();
                    o.put("id", n.id);
                    o.put("title", n.title);
                    o.put("location", n.location);
                    o.put("text", cut(n.text, 160));
                    o.put("visual", n.visual);
                    o.put("isBranch", n.id.endsWith("_talk") || n.id.endsWith("_deep") || n.id.endsWith("_observe"));
                    payload.put(o);
                }
                String user = "世界观/前情：" + cut(worldHint, 500) + "\n\n"
                        + "节点列表：" + payload + "\n\n"
                        + "请对每个节点输出：\n"
                        + "1) visual：一句中文画面提示词，<=40字，写清场景、人物位置、光线与情绪，可直接用于文生图；\n"
                        + "2) text：仅当 isBranch=true 时重写这段支线剧情（<=130字，第二人称“你”，承上启下、有画面感、符合原作人物口吻）；主线节点 text 输出空字符串。\n"
                        + "只输出 JSON 数组：[{\"id\":\"...\",\"visual\":\"...\",\"text\":\"...\"}]，不要解释。";
                String raw = chat("你是互动叙事编剧与分镜师，只输出严格 JSON。", user, 0.8);
                JSONArray arr = new JSONArray(cleanJson(raw));
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.getJSONObject(i);
                    String id = o.optString("id", "");
                    if (id.isEmpty()) continue;
                    String v = o.optString("visual", "").trim();
                    String t = o.optString("text", "").trim();
                    out.put(id, new String[]{v, t});
                }
            } catch (Exception ignored) {
            }
            done += batch.size();
            if (p != null) p.onStep("改写支线与画面 " + Math.min(done, total) + "/" + total);
        }
        return out;
    }

    // ================= 文生图 =================

    byte[] generateImage(String prompt, String size) throws Exception {
        if (!imageReady()) throw new IllegalStateException("未配置生图模型");
        AppState.Settings s = AppState.get().settings;
        String base = ApiClient.resolve(s)[0];
        String endpoint = base.trim();
        while (endpoint.endsWith("/")) endpoint = endpoint.substring(0, endpoint.length() - 1);
        if (!endpoint.endsWith("/images/generations")) endpoint = endpoint + "/images/generations";

        JSONObject body = new JSONObject();
        body.put("model", imageModel());
        body.put("prompt", prompt);
        body.put("size", size);
        body.put("n", 1);
        body.put("response_format", "b64_json");

        HttpURLConnection conn = (HttpURLConnection) new URL(endpoint).openConnection();
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(20000);
        conn.setReadTimeout(180000);
        conn.setDoOutput(true);
        conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        conn.setRequestProperty("Authorization", "Bearer " + s.aiApiKey);
        try {
            OutputStreamWriter w = new OutputStreamWriter(conn.getOutputStream(), "UTF-8");
            w.write(body.toString());
            w.close();
            int code = conn.getResponseCode();
            InputStream in = code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream();
            String text = in == null ? "" : readAll(in);
            if (code < 200 || code >= 300) throw new IllegalStateException("生图 HTTP " + code + "：" + cut(text, 160));
            JSONObject data = new JSONObject(text).getJSONArray("data").getJSONObject(0);
            String b64 = data.optString("b64_json", "");
            if (!b64.isEmpty()) return android.util.Base64.decode(b64, android.util.Base64.DEFAULT);
            String url = data.optString("url", "");
            if (url.isEmpty()) throw new IllegalStateException("生图返回为空");
            InputStream is = new URL(url).openStream();
            byte[] bytes = readAllBytes(is);
            is.close();
            return bytes;
        } finally {
            conn.disconnect();
        }
    }

    private static String readAll(InputStream in) throws Exception {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        return bo.toString("UTF-8");
    }

    static byte[] readAllBytes(InputStream in) throws Exception {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        return bo.toByteArray();
    }

    private static String cut(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max);
    }

    interface Step {
        void onStep(String s);
    }
}