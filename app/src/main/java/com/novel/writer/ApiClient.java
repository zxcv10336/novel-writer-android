package com.novel.writer;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * OpenAI 兼容接口客户端：内置主流 AI 提供商，用户填 Key 即可调用。
 * 支持：DeepSeek / OpenAI / Kimi(月之暗面) / 通义千问 / 自定义。
 */
public class ApiClient {

    public interface Callback {
        void onResult(String content);
        void onError(String msg);
    }

    public static class Provider {
        public String id, name, baseUrl, defaultModel;
        public Provider(String id, String name, String baseUrl, String defaultModel) {
            this.id = id; this.name = name; this.baseUrl = baseUrl; this.defaultModel = defaultModel;
        }
    }

    public static final Provider[] PROVIDERS = new Provider[]{
            new Provider("deepseek", "DeepSeek 深度求索", "https://api.deepseek.com/v1", "deepseek-chat"),
            new Provider("openai", "OpenAI (ChatGPT)", "https://api.openai.com/v1", "gpt-4o-mini"),
            new Provider("kimi", "Kimi (月之暗面)", "https://api.moonshot.cn/v1", "moonshot-v1-8k"),
            new Provider("qwen", "通义千问 (阿里云)", "https://dashscope.aliyuncs.com/compatible-mode/v1", "qwen-plus"),
            new Provider("glm", "智谱 GLM", "https://open.bigmodel.cn/api/paas/v4", "glm-4-flash"),
            new Provider("minimax", "MiniMax", "https://api.minimaxi.com/v1", "MiniMax-Text-01"),
            new Provider("mistral", "Mistral", "https://api.mistral.ai/v1", "mistral-small-latest"),
            new Provider("stepfun", "阶跃星辰 StepFun", "https://api.stepfun.com/v1", "step-1-8k"),
            new Provider("grok", "x.ai (Grok)", "https://api.x.ai/v1", "grok-4"),
            new Provider("siliconflow", "硅基流动 SiliconFlow", "https://api.siliconflow.cn/v1", "Qwen/Qwen2.5-7B-Instruct"),
            new Provider("mimo", "小米 MiMo", "https://api.xiaomimimo.com/v1", "MiMo-7B-RL"),
            new Provider("claude", "Anthropic Claude", "https://api.anthropic.com", "claude-sonnet-4-20250514"),
            new Provider("gemini", "Google Gemini", "https://generativelanguage.googleapis.com/v1beta", "gemini-2.0-flash"),
            new Provider("custom", "自定义 (OpenAI 兼容)", "", "")
    };

    public static Provider findProvider(String id) {
        for (Provider p : PROVIDERS) if (p.id.equals(id)) return p;
        return PROVIDERS[0];
    }

    /** 解析提供商配置，返回完整 baseUrl 与 model */
    public static String[] resolve(AppState.Settings s) {
        String base = s.aiBaseUrl.trim();
        String model = s.aiModel.trim();
        if (s.aiProvider.equals("custom") || s.aiProvider.equals("内置") || s.aiProvider.isEmpty()) {
            return new String[]{base, model.isEmpty() ? "gpt-4o-mini" : model};
        }
        Provider p = findProvider(s.aiProvider);
        if (base.isEmpty()) base = p.baseUrl;
        if (model.isEmpty()) model = p.defaultModel;
        return new String[]{base, model};
    }

    /** 发起对话请求（后台线程执行，结果通过回调返回主线程）。请求/响应/错误全量写入日志。 */
    public static void chat(final String system, final String user, final String baseUrl,
                            final String apiKey, final String model, final Callback cb) {
        chatV2(system, user, baseUrl, apiKey, model, "", null, cb);
    }

    /**
     * 完整版对话请求：支持多提供商协议（OpenAI 兼容 / Claude / Gemini）、附加请求头。
     * provider 传 "" 时按 OpenAI 兼容处理；headersJson 为可选 JSON 对象（如 {"X-Api-Key":"..."}），
     * 可覆盖默认 Authorization 头，用于 OneAPI 等聚合网关。
     */
    public static void chatV2(final String system, final String user, final String baseUrl,
                              final String apiKey, final String model, final String provider,
                              final String headersJson, final Callback cb) {
        chatV3(system, user, baseUrl, apiKey, model, provider, headersJson, null, null, cb);
    }

    /**
     * 扩展版：在 chatV2 基础上支持自定义请求体 bodyJson 与思考强度 effort（OpenAI 推理模型专用）。
     * bodyJson 为可选 JSON 对象（如 {"max_tokens":4096,"top_p":0.9}），
     * 合并进请求体；effort 取 off/low/medium/high，留空不设置 reasoning_effort。
     */
    public static void chatV3(final String system, final String user, final String baseUrl,
                              final String apiKey, final String model, final String provider,
                              final String headersJson, final String bodyJson, final String effort,
                              final Callback cb) {
        Thread t = new Thread(new Runnable() {
            @Override public void run() {
                long t0 = System.currentTimeMillis();
                String proto = protocolOf(provider);
                final String sys = SkillLibrary.apply(system); // 全局 AI Skill 前置注入
                try {
                    String fullUrl = buildUrl(proto, baseUrl, model);
                    JSONObject body = buildBody(proto, sys, user, model, bodyJson, effort);

                    StringBuilder reqLog = new StringBuilder();
                    reqLog.append("提供商=").append(provider.isEmpty() ? "custom" : provider)
                            .append("｜协议=").append(proto)
                            .append("\n请求地址：").append(fullUrl).append("\n");
                    reqLog.append("模型：").append(model).append("\n");
                    if (effort != null && !effort.isEmpty())
                        reqLog.append("思考强度：").append(effort).append("\n");
                    reqLog.append("密钥：").append(AppLog.maskKey(apiKey)).append("\n");
                    reqLog.append("【System 全文】\n").append(sys == null ? "" : sys).append("\n");
                    reqLog.append("【User 全文】\n").append(user == null ? "" : user);
                    AppLog.log(null, AppLog.AI_REQ, reqLog.toString());

                    HttpURLConnection conn = (HttpURLConnection) new URL(fullUrl).openConnection();
                    conn.setRequestMethod("POST");
                    conn.setConnectTimeout(30000);
                    conn.setReadTimeout(120000);
                    conn.setRequestProperty("Content-Type", "application/json");
                    applyAuth(conn, proto, apiKey);
                    applyHeaders(conn, headersJson);
                    conn.setDoOutput(true);
                    OutputStream os = conn.getOutputStream();
                    os.write(body.toString().getBytes("UTF-8"));
                    os.flush();
                    os.close();

                    int code = conn.getResponseCode();
                    long elapsed = System.currentTimeMillis() - t0;
                    if (code >= 200 && code < 300) {
                        String raw = readStream(conn.getInputStream());
                        String content = parseBody(proto, raw, model);
                        StringBuilder resLog = new StringBuilder();
                        resLog.append("HTTP ").append(code).append(" · 耗时 ").append(elapsed).append(" ms\n");
                        resLog.append("【原始响应报文】\n").append(raw).append("\n");
                        resLog.append("【解析后正文全文】\n").append(content == null ? "" : content);
                        AppLog.log(null, AppLog.AI_RES, resLog.toString());
                        postResult(cb, content);
                    } else {
                        String err = readStream(conn.getErrorStream());
                        StringBuilder errLog = new StringBuilder();
                        errLog.append("HTTP ").append(code).append(" · 耗时 ").append(elapsed).append(" ms\n");
                        errLog.append("【错误响应全文】\n").append(err == null ? "" : err);
                        AppLog.log(null, AppLog.AI_ERR, errLog.toString());
                        postError(cb, "HTTP " + code + ": " + truncate(err, 300));
                    }
                    conn.disconnect();
                } catch (Exception e) {
                    long elapsed = System.currentTimeMillis() - t0;
                    StringBuilder exLog = new StringBuilder();
                    exLog.append("请求异常 · 耗时 ").append(elapsed).append(" ms · ").append(e.getClass().getName())
                            .append(": ").append(e.getMessage()).append("\n【堆栈】\n");
                    for (StackTraceElement el : e.getStackTrace()) exLog.append("  at ").append(el).append("\n");
                    AppLog.log(null, AppLog.AI_ERR, exLog.toString());
                    postError(cb, "请求失败：" + e.getMessage());
                }
            }
        });
        t.setDaemon(true);
        t.start();
    }

    /** 自检用：最小请求（不注入 Skill 规则），只验证地址、鉴权、模型是否真的能用 */
    public interface PingCallback {
        void onPing(boolean ok, String info, long ms);
    }

    public static void ping(final String baseUrl, final String apiKey, final String model,
                            final String provider, final PingCallback cb) {
        Thread t = new Thread(() -> {
            long t0 = System.currentTimeMillis();
            String proto = protocolOf(provider);
            try {
                String fullUrl = buildUrl(proto, baseUrl, model);
                JSONObject body = buildBody(proto, "", "只回复 ok 两个字母", model, null, null);
                HttpURLConnection conn = (HttpURLConnection) new URL(fullUrl).openConnection();
                conn.setRequestMethod("POST");
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(40000);
                conn.setRequestProperty("Content-Type", "application/json");
                applyAuth(conn, proto, apiKey);
                conn.setDoOutput(true);
                OutputStream os = conn.getOutputStream();
                os.write(body.toString().getBytes("UTF-8"));
                os.flush();
                os.close();
                int code = conn.getResponseCode();
                long ms = System.currentTimeMillis() - t0;
                if (code >= 200 && code < 300) {
                    String raw = readStream(conn.getInputStream());
                    String content = parseBody(proto, raw, model);
                    String c2 = content == null ? "" : content.trim().replace("\n", " ");
                    if (c2.length() > 40) c2 = c2.substring(0, 40) + "…";
                    cb.onPing(true, "HTTP " + code + "｜模型回：" + (c2.isEmpty() ? "（空）" : c2), ms);
                } else {
                    String err = readStream(conn.getErrorStream());
                    cb.onPing(false, "HTTP " + code + "：" + truncate(err, 160), ms);
                }
                conn.disconnect();
            } catch (Exception e) {
                cb.onPing(false, "连接失败：" + e.getMessage(), System.currentTimeMillis() - t0);
            }
        });
        t.setDaemon(true);
        t.start();
    }

    public interface StreamCallback {
        void onDelta(String delta);   // 增量片段（主线程）
        void onDone(String full);     // 完整文本（主线程）
        void onError(String msg);     // 失败（主线程）
    }

    /**
     * OpenAI 兼容流式对话（SSE）：逐 token 增量回调，用于打字机效果。
     * Claude / Gemini 暂走非流式（内部转调 chatV2，一次性返回）。
     * 返回线程句柄，可用于中断（disconnect）。
     */
    public static Thread chatStream(final String system, final String user, final String baseUrl,
                                    final String apiKey, final String model, final String provider,
                                    final String headersJson, final StreamCallback cb) {
        return chatStreamV2(system, user, baseUrl, apiKey, model, provider, headersJson, null, null, cb);
    }

    /** 扩展版流式：支持自定义请求体 bodyJson 与思考强度 effort（OpenAI 推理模型专用） */
    public static Thread chatStreamV2(final String system, final String user, final String baseUrl,
                                    final String apiKey, final String model, final String provider,
                                    final String headersJson, final String bodyJson, final String effort,
                                    final StreamCallback cb) {
        final String proto = protocolOf(provider);
        if (!proto.equals("openai")) {
            chatV3(system, user, baseUrl, apiKey, model, provider, headersJson, bodyJson, effort, new Callback() {
                @Override public void onResult(String content) { if (cb != null) cb.onDone(content); }
                @Override public void onError(String msg) { if (cb != null) cb.onError(msg); }
            });
            return null;
        }
        Thread t = new Thread(new Runnable() {
            @Override public void run() {
                long t0 = System.currentTimeMillis();
                final String sys = SkillLibrary.apply(system); // 全局 AI Skill 前置注入
                try {
                    String fullUrl = buildUrl("openai", baseUrl, model);
                    JSONObject body = buildBody("openai", sys, user, model, bodyJson, effort);
                    body.put("stream", true);

                    StringBuilder reqLog = new StringBuilder();
                    reqLog.append("提供商=").append(provider.isEmpty() ? "custom" : provider)
                            .append("｜协议=openai-stream\n请求地址：").append(fullUrl).append("\n");
                    reqLog.append("模型：").append(model).append("\n");
                    if (effort != null && !effort.isEmpty())
                        reqLog.append("思考强度：").append(effort).append("\n");
                    reqLog.append("密钥：").append(AppLog.maskKey(apiKey)).append("\n");
                    reqLog.append("【System 全文】\n").append(sys == null ? "" : sys).append("\n");
                    reqLog.append("【User 全文】\n").append(user == null ? "" : user);
                    AppLog.log(null, AppLog.AI_REQ, reqLog.toString());

                    HttpURLConnection conn = (HttpURLConnection) new URL(fullUrl).openConnection();
                    conn.setRequestMethod("POST");
                    conn.setConnectTimeout(30000);
                    conn.setReadTimeout(180000);
                    conn.setRequestProperty("Content-Type", "application/json");
                    conn.setRequestProperty("Accept", "text/event-stream");
                    applyAuth(conn, "openai", apiKey);
                    applyHeaders(conn, headersJson);
                    conn.setDoOutput(true);
                    OutputStream os = conn.getOutputStream();
                    os.write(body.toString().getBytes("UTF-8"));
                    os.flush();
                    os.close();

                    int code = conn.getResponseCode();
                    if (code >= 200 && code < 300) {
                        StringBuilder full = new StringBuilder();
                        BufferedReader rd = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"));
                        String line;
                        boolean firstDelta = true;
                        while ((line = rd.readLine()) != null) {
                            if (Thread.currentThread().isInterrupted()) { conn.disconnect(); return; }
                            if (!line.startsWith("data:")) continue;
                            String data = line.substring(5).trim();
                            if (data.equals("[DONE]")) break;
                            try {
                                JSONObject jo = new JSONObject(data);
                                JSONArray choices = jo.optJSONArray("choices");
                                if (choices == null || choices.length() == 0) continue;
                                JSONObject delta = choices.getJSONObject(0).optJSONObject("delta");
                                // 推理模型（如 DeepSeek reasoner）会先流 reasoning_content，content 为 JSON null；
                                // org.json 的 optString 会把 NULL 转成字面量 "null"，必须显式判空，否则正文全是 null
                                Object oc = delta == null ? null : delta.opt("content");
                                String piece = (oc == null || oc == JSONObject.NULL || oc == "") ? "" : String.valueOf(oc);
                                if ("null".equals(piece)) piece = "";
                                if (piece == null || piece.isEmpty()) continue;
                                full.append(piece);
                                if (firstDelta) {
                                    firstDelta = false;
                                    AppLog.log(null, AppLog.AI_RES, "流式首字返回 · 耗时 " + (System.currentTimeMillis() - t0) + " ms");
                                }
                                final String fpiece = piece;
                                postStream(cb, new Runnable() { @Override public void run() { if (cb != null) cb.onDelta(fpiece); } });
                            } catch (Exception ignore) { }
                        }
                        rd.close();
                        conn.disconnect();
                        final String ffull = full.toString();
                        StringBuilder resLog = new StringBuilder();
                        resLog.append("流式完成 · 总耗时 ").append(System.currentTimeMillis() - t0)
                                .append(" ms · 长度=").append(ffull.length()).append("\n");
                        resLog.append("【解析后正文全文】\n").append(ffull);
                        AppLog.log(null, AppLog.AI_RES, resLog.toString());
                        postStream(cb, new Runnable() { @Override public void run() { if (cb != null) cb.onDone(ffull); } });
                    } else {
                        String err = readStream(conn.getErrorStream());
                        conn.disconnect();
                        StringBuilder errLog = new StringBuilder();
                        errLog.append("HTTP ").append(code).append(" · 耗时 ").append(System.currentTimeMillis() - t0).append(" ms\n");
                        errLog.append("【错误响应全文】\n").append(err == null ? "" : err);
                        AppLog.log(null, AppLog.AI_ERR, errLog.toString());
                        final String msg = "HTTP " + code + ": " + truncate(err, 300);
                        postStream(cb, new Runnable() { @Override public void run() { if (cb != null) cb.onError(msg); } });
                    }
                } catch (final Exception e) {
                    long elapsed = System.currentTimeMillis() - t0;
                    StringBuilder exLog = new StringBuilder();
                    exLog.append("流式请求异常 · 耗时 ").append(elapsed).append(" ms · ").append(e.getClass().getName())
                            .append(": ").append(e.getMessage()).append("\n【堆栈】\n");
                    for (StackTraceElement el : e.getStackTrace()) exLog.append("  at ").append(el).append("\n");
                    AppLog.log(null, AppLog.AI_ERR, exLog.toString());
                    postStream(cb, new Runnable() { @Override public void run() { if (cb != null) cb.onError("请求失败：" + e.getMessage()); } });
                }
            }
        });
        t.setDaemon(true);
        t.start();
        return t;
    }

    // ---------- 协议工具 ----------

    /** 判断协议类型：claude / gemini 特殊，其余统一 OpenAI 兼容 */
    public static String protocolOf(String provider) {
        if ("claude".equals(provider)) return "claude";
        if ("gemini".equals(provider)) return "gemini";
        return "openai";
    }

    /** 深度思考时使用的推理模型名（内置映射；用户可自填覆盖） */
    public static String thinkModelOf(String provider, String userModel) {
        if (userModel != null && !userModel.trim().isEmpty()) return userModel.trim();
        if ("deepseek".equals(provider)) return "deepseek-reasoner";
        if ("openai".equals(provider)) return "o3-mini";
        if ("glm".equals(provider)) return "glm-4.5-thinking";
        if ("qwen".equals(provider)) return "qwen3-max";
        if ("kimi".equals(provider)) return "kimi-thinking";
        if ("claude".equals(provider)) return "claude-sonnet-4-20250514";
        if ("gemini".equals(provider)) return "gemini-2.5-flash";
        return null; // 无内置映射：返回 null 表示沿用原模型
    }

    /** 模型上下文窗口（字符级安全上限，用于截断前文避免超限） */
    public static int contextWindowOf(String provider, String model) {
        String m = model == null ? "" : model.toLowerCase();
        String p = provider == null ? "" : provider;
        if ("gemini".equals(p)) return 80000;
        if ("claude".equals(p)) return 60000;
        if (m.contains("reasoner") || m.contains("thinking") || m.contains("o3") || m.contains("o1"))
            return 40000; // 推理模型窗口普遍偏小，给足余量
        if (m.contains("128k") || m.contains("moonshot") || m.contains("qwen") || m.contains("glm")
                || m.contains("gpt-4o") || m.contains("gpt-4.1") || m.contains("4o-mini")
                || m.contains("kimi") || m.contains("minimax") || m.contains("mistral"))
            return 48000;
        return 24000;
    }

    private static String buildUrl(String proto, String baseUrl, String model) throws Exception {
        String urlStr = baseUrl == null ? "" : baseUrl.trim();
        if (urlStr.isEmpty()) throw new Exception("未配置接口地址（baseUrl）");
        if (urlStr.endsWith("/")) urlStr = urlStr.substring(0, urlStr.length() - 1);
        if ("claude".equals(proto)) {
            return urlStr.endsWith("/v1") ? urlStr + "/messages" : urlStr + "/v1/messages";
        }
        if ("gemini".equals(proto)) {
            return urlStr + "/models/" + model + ":generateContent";
        }
        return urlStr + "/chat/completions";
    }

    private static JSONObject buildBody(String proto, String system, String user, String model,
                                        String bodyJson, String effort) throws Exception {
        JSONObject body = new JSONObject();
        if ("claude".equals(proto)) {
            body.put("model", model);
            body.put("max_tokens", 4000);
            body.put("temperature", 0.8);
            if (system != null && !system.trim().isEmpty()) body.put("system", system);
            JSONArray msgs = new JSONArray();
            msgs.put(new JSONObject().put("role", "user").put("content", user == null ? "" : user));
            body.put("messages", msgs);
            mergeBody(body, bodyJson, proto);
            return body;
        }
        if ("gemini".equals(proto)) {
            JSONObject gc = new JSONObject();
            gc.put("temperature", 0.8);
            body.put("generationConfig", gc);
            if (system != null && !system.trim().isEmpty()) {
                JSONObject si = new JSONObject();
                JSONArray parts = new JSONArray();
                parts.put(new JSONObject().put("text", system));
                si.put("parts", parts);
                body.put("systemInstruction", si);
            }
            JSONObject content = new JSONObject();
            content.put("role", "user");
            JSONArray parts = new JSONArray();
            parts.put(new JSONObject().put("text", user == null ? "" : user));
            content.put("parts", parts);
            JSONArray contents = new JSONArray();
            contents.put(content);
            body.put("contents", contents);
            mergeBody(body, bodyJson, proto);
            return body;
        }
        body.put("model", model);
        body.put("temperature", 0.8);
        JSONArray msgs = new JSONArray();
        if (system != null && !system.trim().isEmpty())
            msgs.put(new JSONObject().put("role", "system").put("content", system));
        msgs.put(new JSONObject().put("role", "user").put("content", user == null ? "" : user));
        body.put("messages", msgs);
        // 思考强度（OpenAI 系推理模型）：o3/o1/reasoner/thinking 才注入，其余模型忽略避免报错
        if (effort != null && !effort.isEmpty()) {
            String m = model == null ? "" : model.toLowerCase();
            if (m.contains("o3") || m.contains("o1") || m.contains("reasoner") || m.contains("thinking"))
                body.put("reasoning_effort", effort);
        }
        mergeBody(body, bodyJson, proto);
        return body;
    }

    /**
     * 自定义请求体合并：用户 JSON 的键写入目标体（可覆盖 max_tokens/temperature/top_p 等参数），
     * 仅保护 messages/contents/system/systemInstruction 四个结构键不被破坏。
     */
    private static void mergeBody(JSONObject target, String bodyJson, String proto) {
        if (bodyJson == null || bodyJson.trim().isEmpty()) return;
        try {
            JSONObject extra = new JSONObject(bodyJson);
            java.util.Iterator<String> it = extra.keys();
            while (it.hasNext()) {
                String k = it.next();
                if (k.equals("messages") || k.equals("contents") || k.equals("system")
                        || k.equals("systemInstruction")) continue;
                target.put(k, extra.get(k));
            }
        } catch (Exception ignore) { }
    }

    private static void applyAuth(HttpURLConnection conn, String proto, String apiKey) throws Exception {
        if ("claude".equals(proto)) {
            conn.setRequestProperty("x-api-key", apiKey);
            conn.setRequestProperty("anthropic-version", "2023-06-01");
            return;
        }
        if ("gemini".equals(proto)) {
            conn.setRequestProperty("x-goog-api-key", apiKey);
            return;
        }
        conn.setRequestProperty("Authorization", "Bearer " + apiKey);
    }

    /** 附加请求头注入：JSON 对象 { "头名": "值" }，可覆盖 Authorization 等默认头 */
    private static void applyHeaders(HttpURLConnection conn, String headersJson) {
        if (headersJson == null || headersJson.trim().isEmpty()) return;
        try {
            JSONObject o = new JSONObject(headersJson);
            java.util.Iterator<String> it = o.keys();
            while (it.hasNext()) {
                String k = it.next();
                String v = o.optString(k, "");
                if (!k.trim().isEmpty()) conn.setRequestProperty(k.trim(), v);
            }
        } catch (Exception ignore) { }
    }

    private static String parseBody(String proto, String raw, String model) throws Exception {
        JSONObject jo = new JSONObject(raw);
        if ("claude".equals(proto)) {
            JSONArray arr = jo.getJSONArray("content");
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject block = arr.getJSONObject(i);
                if ("text".equals(block.optString("type"))) sb.append(block.optString("text"));
            }
            return sb.toString();
        }
        if ("gemini".equals(proto)) {
            StringBuilder sb = new StringBuilder();
            JSONArray cands = jo.optJSONArray("candidates");
            if (cands != null && cands.length() > 0) {
                JSONArray parts = cands.getJSONObject(0).optJSONObject("content").optJSONArray("parts");
                if (parts != null) for (int i = 0; i < parts.length(); i++) {
                    sb.append(parts.getJSONObject(i).optString("text"));
                }
            }
            return sb.toString();
        }
        JSONObject msg = jo.getJSONArray("choices").getJSONObject(0).optJSONObject("message");
        if (msg == null) return "";
        Object c = msg.opt("content");
        if (c == null || c == JSONObject.NULL) {
            // 推理模型只返回 reasoning_content 时，content 为 null
            Object rc = msg.opt("reasoning_content");
            return (rc == null || rc == JSONObject.NULL) ? "" : String.valueOf(rc);
        }
        String s = String.valueOf(c);
        return "null".equals(s) ? "" : s;
    }

    private static void postStream(StreamCallback cb, Runnable r) {
        try { new android.os.Handler(android.os.Looper.getMainLooper()).post(r); }
        catch (Exception e) { }
    }

    private static String readStream(InputStream is) throws Exception {
        if (is == null) return "";
        BufferedReader r = new BufferedReader(new InputStreamReader(is, "UTF-8"));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = r.readLine()) != null) sb.append(line);
        r.close();
        return sb.toString();
    }

    private static String truncate(String s, int n) {
        if (s == null) return "";
        return s.length() > n ? s.substring(0, n) : s;
    }

    private static void postResult(final Callback cb, final String content) {
        new android.os.Handler(android.os.Looper.getMainLooper()).post(new Runnable() {
            @Override public void run() { if (cb != null) cb.onResult(content); }
        });
    }

    private static void postError(final Callback cb, final String msg) {
        new android.os.Handler(android.os.Looper.getMainLooper()).post(new Runnable() {
            @Override public void run() { if (cb != null) cb.onError(msg); }
        });
    }

    /** 网络连通性快速检测（用于设置页自检），结果与状态码、耗时写入日志。 */
    public static void ping(final String baseUrl, final Callback cb) {        Thread t = new Thread(new Runnable() {
            @Override public void run() {
                long t0 = System.currentTimeMillis();
                try {
                    String urlStr = baseUrl;
                    if (!urlStr.endsWith("/")) urlStr += "/";
                    String full = urlStr + "models";
                    HttpURLConnection conn = (HttpURLConnection) new URL(full).openConnection();
                    conn.setRequestMethod("GET");
                    conn.setConnectTimeout(10000);
                    conn.setReadTimeout(10000);
                    int code = conn.getResponseCode();
                    long elapsed = System.currentTimeMillis() - t0;
                    conn.disconnect();
                    AppLog.log(null, code >= 200 && code < 500 ? AppLog.AI_RES : AppLog.AI_ERR,
                            "网络自检 GET " + full + " · HTTP " + code + " · 耗时 " + elapsed + " ms");
                    final String msg = code >= 200 && code < 500
                            ? "网络正常（HTTP " + code + "，服务可达）" : "网络异常（HTTP " + code + "）";
                    postResult(cb, msg);
                } catch (Exception e) {
                    long elapsed = System.currentTimeMillis() - t0;
                    StringBuilder ex = new StringBuilder();
                    ex.append("网络自检异常 · 耗时 ").append(elapsed).append(" ms · ").append(e.getClass().getName())
                            .append(": ").append(e.getMessage()).append("\n【堆栈】\n");
                    for (StackTraceElement el : e.getStackTrace()) ex.append("  at ").append(el).append("\n");
                    AppLog.log(null, AppLog.AI_ERR, ex.toString());
                    postError(cb, "网络不可达：" + e.getMessage());
                }
            }
        });
        t.setDaemon(true);
        t.start();
    }

    /**
     * DeepSeek 余额/用量查询：GET {host}/user/balance。
     * 从 baseUrl 推导主机（去掉末尾 /v1 或路径），拼出官方 balance 端点；
     * 返回格式化文本：总余额 / 赠送余额 / 充值余额 / 是否可用。
     */
    public static void queryDeepseekBalance(final String apiKey, final String baseUrl, final Callback cb) {
        Thread t = new Thread(new Runnable() {
            @Override public void run() {
                long t0 = System.currentTimeMillis();
                try {
                    String host = baseUrl == null ? "" : baseUrl.trim();
                    if (host.endsWith("/")) host = host.substring(0, host.length() - 1);
                    if (host.endsWith("/v1")) host = host.substring(0, host.length() - 3);
                    if (host.isEmpty()) host = "https://api.deepseek.com";
                    final String full = host + "/user/balance";

                    HttpURLConnection conn = (HttpURLConnection) new URL(full).openConnection();
                    conn.setRequestMethod("GET");
                    conn.setConnectTimeout(15000);
                    conn.setReadTimeout(15000);
                    conn.setRequestProperty("Accept", "application/json");
                    conn.setRequestProperty("Authorization", "Bearer " + apiKey);
                    int code = conn.getResponseCode();
                    long elapsed = System.currentTimeMillis() - t0;
                    StringBuilder log = new StringBuilder();
                    log.append("DeepSeek 用量查询 GET ").append(full)
                            .append(" · 密钥 ").append(AppLog.maskKey(apiKey))
                            .append(" · HTTP ").append(code).append(" · 耗时 ").append(elapsed).append(" ms");
                    if (code >= 200 && code < 300) {
                        String raw = readStream(conn.getInputStream());
                        log.append("\n【响应全文】\n").append(raw);
                        AppLog.log(null, AppLog.AI_RES, log.toString());
                        StringBuilder out = new StringBuilder();
                        try {
                            JSONObject jo = new JSONObject(raw);
                            boolean avail = jo.optBoolean("is_available", false);
                            JSONArray infos = jo.optJSONArray("balance_infos");
                            if (infos != null && infos.length() > 0) {
                                JSONObject b = infos.getJSONObject(0);
                                out.append("账户状态：").append(avail ? "可用" : "不可用").append("\n");
                                out.append("币种：").append(b.optString("currency", "CNY")).append("\n");
                                out.append("总余额：").append(b.optString("total_balance", "—")).append("\n");
                                out.append("赠送余额：").append(b.optString("granted_balance", "—")).append("\n");
                                out.append("充值余额：").append(b.optString("topped_up_balance", "—"));
                            } else {
                                out.append("账户状态：").append(avail ? "可用" : "不可用")
                                        .append("\n未返回余额明细（账户可能为赠送/免费额度模式）");
                            }
                        } catch (Exception pe) {
                            out.append("已请求成功，但响应解析异常：").append(truncate(raw, 200));
                        }
                        postResult(cb, out.toString());
                    } else {
                        String err = readStream(conn.getErrorStream());
                        log.append("\n【错误响应全文】\n").append(err == null ? "" : err);
                        AppLog.log(null, AppLog.AI_ERR, log.toString());
                        postError(cb, "HTTP " + code + ": " + truncate(err, 300));
                    }
                    conn.disconnect();
                } catch (Exception e) {
                    long elapsed = System.currentTimeMillis() - t0;
                    StringBuilder ex = new StringBuilder();
                    ex.append("DeepSeek 用量查询异常 · 耗时 ").append(elapsed).append(" ms · ").append(e.getClass().getName())
                            .append(": ").append(e.getMessage()).append("\n【堆栈】\n");
                    for (StackTraceElement el : e.getStackTrace()) ex.append("  at ").append(el).append("\n");
                    AppLog.log(null, AppLog.AI_ERR, ex.toString());
                    postError(cb, "查询失败：" + e.getMessage());
                }
            }
        });
        t.setDaemon(true);
        t.start();
    }
}
