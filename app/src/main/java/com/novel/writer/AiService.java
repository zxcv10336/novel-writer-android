package com.novel.writer;

import android.content.Context;

/**
 * 统一 AI 服务：全部能力一律调用第三方大模型（OpenAI 兼容），未配置 Key 时明确报错，不做任何本地规则兜底。
 * 能力：AI 对话 / 拆书分析 / 作品实时看板 / 开题创意 / 大纲 / 细纲 / 逐句写作。
 */
public class AiService {

    public interface Callback {
        void onResult(String content);
        void onError(String msg);
    }

    // ================= 对话 =================
    public static void chat(final Context ctx, final String userText, final Callback cb) {
        final AppState.Settings s = AppState.get().settings;
        if (s.thirdPartyReady()) {
            String[] cfg = resolveCfg(s);
            String model = modelOf(s, cfg[1]);
            String bookCtx = bookContext();
            String system = "你是一位资深网文写作教练，擅长拆书、开题、大纲、细纲、逐句写作指导。"
                    + "回答要具体、可执行、有例子，不要空泛。当前正在写作的作品背景：\n" + bookCtx;
            StringBuilder cfgLog = new StringBuilder();
            cfgLog.append("渠道=第三方大模型｜提供商=").append(s.aiProvider)
                    .append("｜地址=").append(cfg[0]).append("｜模型=").append(model)
                    .append(s.aiThinking ? "｜深度思考=开" : "")
                    .append("｜密钥=").append(AppLog.maskKey(s.aiApiKey)).append("\n");
            cfgLog.append("【用户提问全文】\n").append(userText == null ? "" : userText);
            AppLog.log(ctx, AppLog.AI_REQ, cfgLog.toString());
            ApiClient.chatV3(system, userText, cfg[0], s.aiApiKey, model, s.aiProvider,
                    s.aiHeaders, s.aiBody, s.aiEffort, new ApiClient.Callback() {
                @Override public void onResult(String content) {
                    AppLog.log(ctx, AppLog.AI_RES, "【AI 对话回复全文】\n" + (content == null ? "" : content));
                    saveChat(ctx, "user", userText);
                    saveChat(ctx, "ai", content);
                    cb.onResult(content);
                }
                @Override public void onError(String msg) {
                    AppLog.log(ctx, AppLog.AI_ERR, "第三方对话失败，未改写为本地内容：" + msg);
                    cb.onError(msg);
                }
            });
        } else {
            AppLog.log(ctx, AppLog.AI, "未配置第三方 AI（Key 或地址为空），拒绝本地兜底；用户提问：" + userText);
            cb.onError("未配置第三方 AI，请先在「AI 设置」中填入 API Key 与模型");
        }
    }

    public interface StreamCallback {
        void onDelta(String delta);
        void onDone(String full);
        void onError(String msg);
    }

    /**
     * 流式对话（打字机效果）：OpenAI 兼容系逐 token 返回；Claude / Gemini 内部转非流式整段。
     * 返回可中断的线程句柄（停止生成时 interrupt）。
     */
    public static Thread chatStream(final Context ctx, final String userText, final StreamCallback cb) {
        final AppState.Settings s = AppState.get().settings;
        if (!s.thirdPartyReady()) {
            cb.onError("未配置第三方 AI，请先在「AI 设置」中填入 API Key 与模型");
            return null;
        }
        final String[] cfg = resolveCfg(s);
        final String model = modelOf(s, cfg[1]);
        final String bookCtx = bookContext();
        final String system = "你是一位资深网文写作教练，擅长拆书、开题、大纲、细纲、逐句写作指导。"
                + "回答要具体、可执行、有例子，不要空泛。当前正在写作的作品背景：\n" + bookCtx;
        StringBuilder cfgLog = new StringBuilder();
        cfgLog.append("渠道=第三方流式｜提供商=").append(s.aiProvider)
                .append("｜地址=").append(cfg[0]).append("｜模型=").append(model)
                .append(s.aiThinking ? "｜深度思考=开" : "")
                .append("｜密钥=").append(AppLog.maskKey(s.aiApiKey)).append("\n");
        cfgLog.append("【用户提问全文】\n").append(userText == null ? "" : userText);
        AppLog.log(ctx, AppLog.AI_REQ, cfgLog.toString());
        final String[] full = {""};
        Thread t = ApiClient.chatStreamV2(system, userText, cfg[0], s.aiApiKey, model, s.aiProvider,
                s.aiHeaders, s.aiBody, s.aiEffort, new ApiClient.StreamCallback() {
            @Override public void onDelta(String delta) {
                full[0] += delta;
                if (cb != null) cb.onDelta(delta);
            }
            @Override public void onDone(String content) {
                full[0] = content == null ? "" : content;
                AppLog.log(ctx, AppLog.AI_RES, "【AI 流式回复全文】\n" + full[0]);
                saveChat(ctx, "user", userText);
                saveChat(ctx, "ai", full[0]);
                if (cb != null) cb.onDone(full[0]);
            }
            @Override public void onError(String msg) {
                AppLog.log(ctx, AppLog.AI_ERR, "第三方流式对话失败：" + msg);
                if (cb != null) cb.onError(msg);
            }
        });
        return t;
    }

    /** 解析提供商配置（同 ApiClient.resolve），并处理"内置"等历史值 */
    private static String[] resolveCfg(AppState.Settings s) {
        if (s.aiProvider.equals("内置") || s.aiProvider.equals("")) s.aiProvider = "deepseek";
        return ApiClient.resolve(s);
    }

    /** 最终模型名：深度思考开启时优先用户自填 aiThinkModel，否则用提供商内置推理映射 */
    private static String modelOf(AppState.Settings s, String fallback) {
        if (s.aiThinking) {
            String tm = ApiClient.thinkModelOf(s.aiProvider, s.aiThinkModel);
            if (tm != null) return tm;
        }
        return fallback;
    }

    // ================= 小说库拆书（人物/势力/情节/关系图谱 + 写作手法分析） =================
    public static void breakdown(final Context ctx, final AppDB.Novel novel, final Callback cb) {
        analyzeNovel(ctx, novel, cb);
    }

    public static void analyzeNovel(final Context ctx, final AppDB.Novel novel, final Callback cb) {
        if (novel == null || novel.content == null || novel.content.trim().isEmpty()) {
            AppLog.log(ctx, AppLog.AI, "拆书失败：小说内容为空");
            cb.onError("小说内容为空，无法拆书");
            return;
        }
        final AppState.Settings s = AppState.get().settings;
        if (s.thirdPartyReady()) {
            String[] cfg = ApiClient.resolve(s);
            String snippet = novel.content.length() > 12000 ? novel.content.substring(0, 12000) : novel.content;
            String system = "你是资深网文拆书分析师兼写作教练。请阅读用户提供的小说片段，输出结构化拆书图谱。"
                    + "必须严格使用下面八个分节标题，每个标题独占一行、用中文方括号【】包裹，标题下方写该节内容，不要改动标题文字、不要输出 markdown 代码块、不要额外前言：\n"
                    + "【人物图谱】逐个列出主要角色，每人一行，格式：姓名｜性别｜身份职业｜性格特点｜核心欲望｜与其他人物的关系；主角单独标注。\n"
                    + "【势力与组织】梳理门派、家族、阵营、公司、组织及其立场与相互对立关系。\n"
                    + "【情节发展脉络】按开篇、发展、转折、高潮、收束梳理故事推进顺序与关键事件，分阶段列出。\n"
                    + "【关系网络】每行一对关系，格式：人物A — 关系性质 — 人物B（如：主角 — 师徒 — 老者），覆盖亲情、友情、爱情、敌对、从属。\n"
                    + "【世界观与设定】世界背景、力量体系、规则设定与金手指。\n"
                    + "【为什么这么写】分析作者在人物安排、情节节奏、冲突设计、悬念埋设上的写作意图，逐条说明。\n"
                    + "【这么写的好处】总结这些写法带来的阅读效果与可借鉴之处，分条列出。\n"
                    + "【可改进之处】指出节奏、人设、逻辑上可优化的点。\n"
                    + "要求具体、贴合原文人物与情节，不要泛泛而谈；不用“不是…而是…”句式。";
            StringBuilder cfgLog = new StringBuilder();
            cfgLog.append("渠道=第三方大模型｜AI 拆书图谱《").append(novel.title).append("》｜提供商=").append(s.aiProvider)
                    .append("｜地址=").append(cfg[0]).append("｜模型=").append(modelOf(s, cfg[1]))
                    .append("｜密钥=").append(AppLog.maskKey(s.aiApiKey)).append("\n");
            cfgLog.append("【待拆片段全文（超长已截断 12000 字）】\n").append(snippet);
            AppLog.log(ctx, AppLog.AI_REQ, cfgLog.toString());
            ApiClient.chatV2(system, "小说《" + novel.title + "》" + (novel.author.isEmpty() ? "" : "，作者" + novel.author)
                            + "，片段如下：\n" + snippet,
                    cfg[0], s.aiApiKey, modelOf(s, cfg[1]), s.aiProvider, s.aiHeaders, new ApiClient.Callback() {
                        @Override public void onResult(String content) {
                            AppLog.log(ctx, AppLog.AI_RES, "【AI 拆书图谱全文】《" + novel.title + "》\n" + content);
                            AppDB.get(ctx).updateNovel(novel.id, novel.summary, content);
                            cb.onResult(content);
                        }
                        @Override public void onError(String msg) {
                            AppLog.log(ctx, AppLog.AI_ERR, "第三方拆书失败，未改写为本地内容：" + msg);
                            cb.onError(msg);
                        }
                    });
        } else {
            AppLog.log(ctx, AppLog.AI, "未配置第三方 AI，拒绝本地规则拆书：" + novel.title);
            cb.onError("未配置第三方 AI，无法生成拆书图谱。请先在「AI 设置」填入 API Key 与模型");
        }
    }

    // ================= 我的作品实时状态看板（世界观/人物/关系/情节现状） =================
    public static void analyzeBook(final Context ctx, final AppState.Book book, final Callback cb) {
        if (book == null) { cb.onError("作品不存在"); return; }
        final AppState.Settings s = AppState.get().settings;
        final String ctxText = bookAnalysisContext(book);
        if (s.thirdPartyReady()) {
            String[] cfg = ApiClient.resolve(s);
            String system = "你是资深网文主编与人设、剧情梳理助手。根据作者已完成的作品设定与已写正文，实时梳理当前作品状态。"
                    + "必须严格使用下面五个分节标题，每个标题独占一行、用中文方括号【】包裹，标题下方写该节内容，不要改动标题文字、不要 markdown 代码块、不要前言：\n"
                    + "【当前世界观】世界背景、力量体系、规则设定与当前格局。\n"
                    + "【人物清单与状态】逐个列出已出场人物：姓名｜性别/身份｜当前性格与处境｜当前状态（成长/受伤/转变/站队）｜核心欲望；主角单列。\n"
                    + "【人物关系】每行一对，格式：人物A — 关系性质 — 人物B，覆盖亲情、友情、爱情、敌对、从属、师徒。\n"
                    + "【情节发展现状】梳理已推进到的剧情位置、当前主要矛盾、已经埋下尚未回收的伏笔、各线索进展。\n"
                    + "【后续走向与建议】结合大纲与已写正文，给出接下来几条可走的情节方向、需要补强的人物或伏笔提醒。\n"
                    + "必须以最新正文为准，人物和关系随剧情进展动态更新；只基于已有内容客观梳理，不要编造未发生的情节；不用“不是…而是…”句式，不要上帝视角预知未来。";
            StringBuilder cfgLog = new StringBuilder();
            cfgLog.append("渠道=第三方大模型｜作品实时分析《").append(book.displayTitle()).append("》｜提供商=").append(s.aiProvider)
                    .append("｜地址=").append(cfg[0]).append("｜模型=").append(modelOf(s, cfg[1]))
                    .append("｜密钥=").append(AppLog.maskKey(s.aiApiKey)).append("\n");
            cfgLog.append("【作品上下文全文】\n").append(ctxText);
            AppLog.log(ctx, AppLog.AI_REQ, cfgLog.toString());
            ApiClient.chatV2(system, ctxText + "\n\n请按五节格式实时梳理当前作品状态。",
                    cfg[0], s.aiApiKey, modelOf(s, cfg[1]), s.aiProvider, s.aiHeaders, new ApiClient.Callback() {
                        @Override public void onResult(String content) {
                            AppLog.log(ctx, AppLog.AI_RES, "【作品实时分析全文】《" + book.displayTitle() + "》\n" + content);
                            cb.onResult(content);
                        }
                        @Override public void onError(String msg) {
                            AppLog.log(ctx, AppLog.AI_ERR, "第三方作品分析失败，未改写为本地内容：" + msg);
                            cb.onError(msg);
                        }
                    });
        } else {
            AppLog.log(ctx, AppLog.AI, "未配置第三方 AI，拒绝本地作品分析：" + book.displayTitle());
            cb.onError("未配置第三方 AI，无法生成作品状态看板。请先在「AI 设置」填入 API Key 与模型");
        }
    }

    /** 汇总作品大纲、细纲与全部已写章节正文，供 AI 分析（超长截断） */
    private static String bookAnalysisContext(AppState.Book b) {
        StringBuilder sb = new StringBuilder();
        sb.append("作品书名：").append(b.displayTitle()).append("\n");
        String gd = b.genreDisplay();
        if (!gd.isEmpty()) sb.append("作品定位：").append(gd).append("\n");
        if (b.outline != null) {
            if (!b.outline.title.isEmpty()) sb.append("书名：").append(b.outline.title).append("\n");
            if (!b.outline.core.isEmpty()) sb.append("核心设定：").append(b.outline.core).append("\n");
            if (!b.outline.roles.isEmpty()) sb.append("主要人物：").append(b.outline.roles).append("\n");
            if (!b.outline.mainline.isEmpty()) sb.append("主线：").append(b.outline.mainline).append("\n");
            if (!b.outline.conflict.isEmpty()) sb.append("主要矛盾：").append(b.outline.conflict).append("\n");
            if (!b.outline.volumes.isEmpty()) sb.append("分卷：").append(b.outline.volumes).append("\n");
            if (!b.outline.ending.isEmpty()) sb.append("结局方向：").append(b.outline.ending).append("\n");
        }
        if (b.plans != null && b.plans.length > 0) {
            sb.append("\n细纲安排：\n");
            for (AppState.ChapterPlan p : b.plans) {
                if (p == null) continue;
                sb.append("第").append(p.no).append("章｜目标：").append(p.goal)
                        .append("；事件：").append(p.events).append("；钩子：").append(p.hook).append("\n");
            }
        }
        sb.append("\n已写章节正文：\n");
        int total = 0;
        if (b.textChapters != null) {
            for (AppState.TextChapter c : b.textChapters) {
                if (c == null) continue;
                String t = c.sentences == null ? "" : c.sentences.trim();
                if (t.isEmpty()) continue;
                if (total > 10000) break;
                sb.append("【").append(c.title).append("】\n");
                int remain = Math.min(t.length(), 10000 - total);
                sb.append(t, 0, remain).append("\n");
                total += remain;
            }
        }
        if (total == 0) sb.append("（尚未写出正文，仅有设定与细纲）\n");
        return sb.toString();
    }

    // ================= 开题创意（一次三个，差异化原创） =================
    public static void ideas(final Context ctx, final String genreName, final String usedTitles, final Callback cb) {
        final AppState.Settings s = AppState.get().settings;
        if (!s.thirdPartyReady()) {
            AppLog.log(ctx, AppLog.AI, "未配置第三方 AI，拒绝本地创意库");
            cb.onError("未配置第三方 AI");
            return;
        }
        String[] cfg = ApiClient.resolve(s);
        String system = "你是资深网文编辑与选题策划，擅长为指定流派生成原创、差异化、可直接开题的小说创意。"
                + "用户会给出主流派、融合子标签和作者自定义方向，请严格围绕这些流派方向生成创意，不得脱离流派套路与读者期待。"
                + "请围绕用户指定的流派组合，一次给出 3 个彼此差异明显的原创创意（书名、核心设定、主角、金手指、卖点、开篇钩子都不能雷同）。"
                + "严格按下面格式输出，三个创意之间用【创意一】【创意二】【创意三】分隔，每个字段独占一行，不要额外解释、不要 markdown 代码块：\n"
                + "【创意一】\n书名：（4-10 字，有钩子，不要带书名号）\n核心：（一句话世界观与主线设定，40 字以内）\n"
                + "主角：（身份、处境、核心欲望，30 字以内）\n金手指：（能力/系统/外挂名称、用法与限制，30 字以内）\n"
                + "卖点：（区别于同题材的差异化爽点或看点，30 字以内）\n钩子：（开篇第一幕的悬念或冲突，30 字以内）\n"
                + "【创意二】\n（同上六行）\n【创意三】\n（同上六行）\n"
                + "要求：原创不照搬现有作品；主角姓氏避免使用“江、姜”；不用“不是…而是…”句式；金手指必须带限制或代价；卖点具体不空泛；融合多个流派时以第一个为主、其余为辅，风格统一不混乱。";
        StringBuilder user = new StringBuilder();
        user.append("本次创作方向（主流派/融合标签/自定义）：");
        user.append(genreName == null || genreName.trim().isEmpty() ? "由你自由选择一个当前网文市场热门流派（如系统流/都市重生/玄幻修仙/规则怪谈等）" : genreName.trim());
        user.append("\n请严格按上述流派方向构思，3 个创意都要符合该流派的读者期待与爽点节奏。");
        if (usedTitles != null && !usedTitles.trim().isEmpty()) {
            user.append("\n以下是已经给过的书名，请新创意务必避开重复：").append(usedTitles.trim());
        }
        user.append("\n现在直接输出三个创意，严格遵循上述格式。");

        StringBuilder cfgLog = new StringBuilder();
        cfgLog.append("渠道=第三方大模型｜开题创意（一次三个）｜提供商=").append(s.aiProvider)
                .append("｜地址=").append(cfg[0]).append("｜模型=").append(modelOf(s, cfg[1]))
                .append("｜密钥=").append(AppLog.maskKey(s.aiApiKey)).append("\n");
        cfgLog.append("【拼接后的 User 请求全文】\n").append(user);
        AppLog.log(ctx, AppLog.AI_REQ, cfgLog.toString());

        ApiClient.chatV2(system, user.toString(), cfg[0], s.aiApiKey, modelOf(s, cfg[1]), s.aiProvider, s.aiHeaders, new ApiClient.Callback() {
            @Override public void onResult(String content) {
                AppLog.log(ctx, AppLog.AI_RES, "【开题创意 AI 原始返回全文】\n" + (content == null ? "" : content));
                cb.onResult(content);
            }
            @Override public void onError(String msg) {
                AppLog.log(ctx, AppLog.AI_ERR, "第三方开题创意生成失败，未用本地模板顶替：" + msg);
                cb.onError(msg);
            }
        });
    }

    // ================= 写作建议增强（成书页逐句） =================
    /**
     * 生成下一句（或开篇第一句）。
     * @param prevText  上一句（首句时为空）
     * @param history   本章已写正文最近若干句（用于上下文衔接）
     * @param context   作品背景（书名/流派/核心设定/主角/金手指/大纲/本章细纲）
     */
    public static void nextSentence(final Context ctx, final String prevText, final String history,
                                    final String context, final String style, final String len,
                                    final String extra, final Callback cb) {
        final AppState.Settings s = AppState.get().settings;
        final boolean isFirst = prevText == null || prevText.trim().isEmpty();
        if (s.thirdPartyReady()) {
            String[] cfg = ApiClient.resolve(s);

            String system;
            if (isFirst) {
                system = "你是资深网文开篇执笔，负责写出本章（全书）的第一句正文。严格按下面三行格式输出，不要额外标题、不要解释格式：\n"
                        + "【句子】开篇第一句正文（只写这一句，不加引号，符合网文语感）。要求：依据作品背景自然起笔，可先落到具体场景、人物动作或一个异常/冲突/悬念；开篇人物尚未建立认知，禁止凭空用“他/她”开头指代；不要先写空泛环境套话。\n"
                        + "【为什么】这句为什么能作为开篇抓人、在悬念和节奏上起什么作用（1-2 句话）\n"
                        + "【指导】给作者一条可套用的开篇技巧或下一步方向（1 句话）\n"
                        + "去AI味：不用“不是…而是…”句式、不用工整排比结尾、不用空泛抒情，不要上帝视角预知未来。";
            } else {
                system = "你是资深网文续写陪练。根据已写正文与上一句，同时给出三部分，严格按下面三行格式输出，不要额外标题、不要解释格式：\n"
                        + "【句子】与上一句无缝衔接的下一句正文（只写这一句，不加引号，符合网文语感）。必须延续上一句的人物、动作、场景、情绪和叙事视角，不要突然跳话题或换主角。\n"
                        + "【为什么】这句为什么能接上上一句、在节奏和悬念上起什么作用（1-2 句话）\n"
                        + "【指导】给作者一条可套用的改写技巧或下一步方向（1 句话）\n"
                        + "去AI味：不用“不是…而是…”句式、不用工整排比结尾、不用空泛抒情，不要上帝视角预知未来。";
            }

            StringBuilder user = new StringBuilder();
            if (context != null && !context.trim().isEmpty()) {
                user.append("【作品背景】\n").append(context.trim()).append("\n\n");
            }
            if (history != null && !history.trim().isEmpty()) {
                user.append("【本章已写正文】\n").append(history.trim()).append("\n\n");
            }
            if (isFirst) {
                user.append("现在请写出本章开篇第一句。\n");
            } else {
                user.append("【上一句】").append(prevText.trim()).append("\n\n");
            }
            user.append("写作风格：").append(style).append("，句子长度：").append(len);
            if (extra != null && !extra.isEmpty()) user.append("\n补充要求：").append(extra);
            user.append("\n请按三行格式输出：");

            StringBuilder cfgLog = new StringBuilder();
            cfgLog.append("渠道=第三方大模型｜").append(isFirst ? "开篇首句" : "续写衔接")
                    .append("｜提供商=").append(s.aiProvider)
                    .append("｜地址=").append(cfg[0]).append("｜模型=").append(modelOf(s, cfg[1]))
                    .append("｜密钥=").append(AppLog.maskKey(s.aiApiKey)).append("\n");
            cfgLog.append("写作风格=").append(style).append("｜句子长度=").append(len).append("\n");
            if (extra != null && !extra.isEmpty()) cfgLog.append("补充要求=").append(extra).append("\n");
            cfgLog.append("【拼接后的 User 请求全文】\n").append(user);
            AppLog.log(ctx, AppLog.AI_REQ, cfgLog.toString());
            ApiClient.chatV2(system, user.toString(), cfg[0], s.aiApiKey, modelOf(s, cfg[1]), s.aiProvider, s.aiHeaders, new ApiClient.Callback() {
                @Override public void onResult(String content) {
                    AppLog.log(ctx, AppLog.AI_RES, "【逐句 AI 原始返回全文】\n" + (content == null ? "" : content));
                    cb.onResult(content);
                }
                @Override public void onError(String msg) {
                    AppLog.log(ctx, AppLog.AI_ERR, "第三方逐句调用失败，未用本地模板覆盖答案：" + msg);
                    cb.onError(msg);
                }
            });
        } else {
            AppLog.log(ctx, AppLog.AI, "未配置可用第三方 AI，拒绝本地逐句兜底（未连接大模型）");
            cb.onError("未配置第三方 AI，无法生成下一句。请先在「AI 设置」填入 API Key 与模型");
        }
    }

    // ================= 大纲 / 细纲（纯第三方生成，禁止本地模板） =================
    public static void generateOutline(final Context ctx, final AppState.Idea idea, final Callback cb) {
        final AppState.Settings s = AppState.get().settings;
        if (!s.thirdPartyReady()) {
            AppLog.log(ctx, AppLog.AI, "未配置第三方 AI，拒绝本地大纲模板");
            cb.onError("未配置第三方 AI，无法生成大纲。请先在「AI 设置」填入 API Key 与模型");
            return;
        }
        String[] cfg = ApiClient.resolve(s);
        String system = "你是资深网文主编，负责把一条小说创意扩写成可直接开写的大纲。"
                + "必须严格按下面六行格式输出，每行字段独占一行，不要额外解释、不要 markdown 代码块：\n"
                + "书名：（不带书名号，4-12 字，有辨识度）\n"
                + "核心设定：（一句话世界观与主线，60 字以内）\n"
                + "主要角色：（主角与关键角色：姓名｜身份｜性格｜核心欲望，每人一行）\n"
                + "主线脉络：（三到五句话，按起承转合描述全书推进）\n"
                + "分卷规划：（按卷列出：卷名｜核心事件｜章节区间，三到五卷）\n"
                + "核心冲突：（全书最核心的矛盾，一句话）\n"
                + "结局方向：（开放/团圆/悲剧/反转等，一句话）\n"
                + "去AI味：不用“不是…而是…”句式、不用空泛套话，主角姓氏避免使用“江、姜”。";
        StringBuilder user = new StringBuilder();
        user.append("请根据以下创意生成大纲：\n");
        user.append("流派：").append(idea.genreName == null || idea.genreName.isEmpty() ? "未指定" : idea.genreName).append("\n");
        user.append("书名：").append(idea.title).append("\n");
        user.append("核心：").append(idea.core).append("\n");
        user.append("主角：").append(idea.mc).append("\n");
        user.append("金手指：").append(idea.jin).append("\n");
        user.append("卖点：").append(idea.sell).append("\n");
        user.append("开篇钩子：").append(idea.hook).append("\n");
        user.append("\n请按六行格式直接输出大纲。");

        StringBuilder cfgLog = new StringBuilder();
        cfgLog.append("渠道=第三方大模型｜生成大纲《").append(idea.title).append("》｜提供商=").append(s.aiProvider)
                .append("｜地址=").append(cfg[0]).append("｜模型=").append(modelOf(s, cfg[1]))
                .append("｜密钥=").append(AppLog.maskKey(s.aiApiKey)).append("\n");
        cfgLog.append("【User 请求全文】\n").append(user);
        AppLog.log(ctx, AppLog.AI_REQ, cfgLog.toString());

        ApiClient.chatV2(system, user.toString(), cfg[0], s.aiApiKey, modelOf(s, cfg[1]), s.aiProvider, s.aiHeaders, new ApiClient.Callback() {
            @Override public void onResult(String content) {
                AppLog.log(ctx, AppLog.AI_RES, "【AI 大纲全文】\n" + (content == null ? "" : content));
                cb.onResult(content);
            }
            @Override public void onError(String msg) {
                AppLog.log(ctx, AppLog.AI_ERR, "第三方大纲生成失败，未用本地模板顶替：" + msg);
                cb.onError(msg);
            }
        });
    }

    public static void generatePlans(final Context ctx, final AppState.Outline outline,
                                     final int chapterCount, final Callback cb) {
        final AppState.Settings s = AppState.get().settings;
        if (!s.thirdPartyReady()) {
            AppLog.log(ctx, AppLog.AI, "未配置第三方 AI，拒绝本地细纲模板");
            cb.onError("未配置第三方 AI，无法生成细纲。请先在「AI 设置」填入 API Key 与模型");
            return;
        }
        String[] cfg = ApiClient.resolve(s);
        String system = "你是资深网文细纲执笔，负责把大纲拆成逐章可写的细纲，并为每一章同步拟定章节标题。"
                + "请为每一章输出一行，严格按下面格式，章号从 1 到 " + chapterCount + "，不要额外解释、不要 markdown 代码块：\n"
                + "第N章｜标题：（本章章节标题，8-16字，用一句话概括本章核心事件或情绪，独立成词、不重复剧情内容）｜目标：（本章剧情目标）｜事件：（2-3 个具体事件，用顿号分隔）｜出场：（出场人物）｜钩子：（章末悬念或转折）\n"
                + "要求：标题与剧情目标不重复（标题负责概括，目标负责写明推进意图）；每章事件要推动主线或人物成长，章章之间有递进，伏笔要逐步埋设并回收；不用“不是…而是…”句式。";
        StringBuilder user = new StringBuilder();
        user.append("【作品大纲】\n");
        if (outline != null) {
            if (!outline.title.isEmpty()) user.append("书名：").append(outline.title).append("\n");
            if (!outline.core.isEmpty()) user.append("核心设定：").append(outline.core).append("\n");
            if (!outline.roles.isEmpty()) user.append("主要角色：").append(outline.roles).append("\n");
            if (!outline.mainline.isEmpty()) user.append("主线脉络：").append(outline.mainline).append("\n");
            if (!outline.volumes.isEmpty()) user.append("分卷规划：").append(outline.volumes).append("\n");
            if (!outline.conflict.isEmpty()) user.append("核心冲突：").append(outline.conflict).append("\n");
            if (!outline.ending.isEmpty()) user.append("结局方向：").append(outline.ending).append("\n");
        }
        user.append("\n共 ").append(chapterCount).append(" 章，请逐行输出全部细纲。");

        StringBuilder cfgLog = new StringBuilder();
        cfgLog.append("渠道=第三方大模型｜生成细纲 ").append(chapterCount).append(" 章｜提供商=").append(s.aiProvider)
                .append("｜地址=").append(cfg[0]).append("｜模型=").append(modelOf(s, cfg[1]))
                .append("｜密钥=").append(AppLog.maskKey(s.aiApiKey)).append("\n");
        cfgLog.append("【User 请求全文】\n").append(user);
        AppLog.log(ctx, AppLog.AI_REQ, cfgLog.toString());

        ApiClient.chatV2(system, user.toString(), cfg[0], s.aiApiKey, modelOf(s, cfg[1]), s.aiProvider, s.aiHeaders, new ApiClient.Callback() {
            @Override public void onResult(String content) {
                AppLog.log(ctx, AppLog.AI_RES, "【AI 细纲全文】\n" + (content == null ? "" : content));
                cb.onResult(content);
            }
            @Override public void onError(String msg) {
                AppLog.log(ctx, AppLog.AI_ERR, "第三方细纲生成失败，未用本地模板顶替：" + msg);
                cb.onError(msg);
            }
        });
    }

    /**
     * AI 一次性生成整章正文（保证章节前后连贯），随后由界面逐句放出。
     * 纯第三方通道：未配置 Key 或失败时明确报错，不做本地生成。
     */
    public static void generateChapterOnce(final Context ctx, final AppState.Book b, final Callback cb) {
        final AppState.Settings s = AppState.get().settings;
        if (!s.thirdPartyReady()) {
            AppLog.log(ctx, AppLog.AI, "未配置第三方 AI，拒绝本地整章生成");
            cb.onError("未配置第三方 AI，无法生成整章。请先在「AI 设置」填入 API Key 与模型");
            return;
        }
        if (b == null) { cb.onError("当前作品不存在"); return; }
        String[] cfg = ApiClient.resolve(s);

        StringBuilder sb = new StringBuilder();
        sb.append("书名：").append(b.displayTitle()).append("\n");
        String gd = b.genreDisplay();
        if (!gd.isEmpty()) sb.append("作品定位：").append(gd).append("\n");
        AppState.Idea idea = (b.ideas != null && b.ideaIdx >= 0 && b.ideaIdx < b.ideas.length) ? b.ideas[b.ideaIdx] : null;
        if (idea != null) {
            if (!idea.core.isEmpty()) sb.append("核心创意：").append(idea.core).append("\n");
            if (!idea.mc.isEmpty()) sb.append("主角设定：").append(idea.mc).append("\n");
            if (!idea.jin.isEmpty()) sb.append("金手指：").append(idea.jin).append("\n");
            if (!idea.sell.isEmpty()) sb.append("卖点：").append(idea.sell).append("\n");
            if (!idea.hook.isEmpty()) sb.append("开篇钩子：").append(idea.hook).append("\n");
        }
        if (b.outline != null) {
            if (!b.outline.core.isEmpty()) sb.append("核心设定：").append(b.outline.core).append("\n");
            if (!b.outline.roles.isEmpty()) sb.append("主要角色：").append(b.outline.roles).append("\n");
            if (!b.outline.mainline.isEmpty()) sb.append("主线脉络：").append(b.outline.mainline).append("\n");
            if (!b.outline.conflict.isEmpty()) sb.append("核心冲突：").append(b.outline.conflict).append("\n");
        }
        // 本章细纲（含标题）
        int idx = Math.max(0, b.activeChapter);
        if (b.plans != null && idx >= 0 && idx < b.plans.length && b.plans[idx] != null) {
            AppState.ChapterPlan p = b.plans[idx];
            sb.append("\n【本章细纲】\n");
            if (!p.title.isEmpty()) sb.append("章节标题：").append(p.title).append("\n");
            if (!p.goal.isEmpty()) sb.append("剧情目标：").append(p.goal).append("\n");
            if (!p.events.isEmpty()) sb.append("关键事件：").append(p.events).append("\n");
            if (!p.roles.isEmpty()) sb.append("出场角色：").append(p.roles).append("\n");
            if (!p.hook.isEmpty()) sb.append("章末钩子：").append(p.hook).append("\n");
        }
        // 前文（保持全书连贯：前文剧情、人物状态、伏笔）
        StringBuilder prior = new StringBuilder();
        if (b.textChapters != null) {
            for (int i = 0; i < b.textChapters.length && i < idx; i++) {
                AppState.TextChapter c = b.textChapters[i];
                if (c == null || c.sentences.trim().isEmpty()) continue;
                prior.append("【第").append(i + 1).append("章】").append(c.sentences.trim()).append("\n");
            }
        }
        String priorText = prior.toString().trim();
        int ctxLimit = ApiClient.contextWindowOf(s.aiProvider, modelOf(s, cfg[1]));
        if (priorText.length() > ctxLimit) priorText = "…（前文较长，省略开头）\n" + priorText.substring(priorText.length() - ctxLimit);
        if (!priorText.isEmpty()) sb.append("\n【前文已写正文】\n").append(priorText).append("\n");
        // 上一章结尾一句
        String lastLine = "";
        if (b.textChapters != null && idx > 0) {
            AppState.TextChapter prev = b.textChapters[idx - 1];
            if (prev != null && !prev.sentences.trim().isEmpty()) {
                String[] ls = prev.sentences.trim().split("\n");
                lastLine = ls[ls.length - 1].trim();
            }
        }
        if (!lastLine.isEmpty()) sb.append("\n上一章结尾一句：").append(lastLine).append("\n");

        int target = s.chapterGoalChars > 0 ? s.chapterGoalChars : 1500;
        String system = "你是资深网文执笔，负责一次写完整章正文，保证章节内部与全书上下文连贯。"
                + "请直接输出本章正文，只输出正文内容：不要输出章节标题、不要输出“第N章”、不要 markdown 代码块、不要任何解释说明。"
                + "正文需自然分段，达到约 " + target + " 字（允许 ±10%），段落之间用空行分隔，句与句之间用换行分隔（每句一行）。"
                + "写作要求：风格" + s.aiStyle + "、句子长度" + s.sentenceLen + "；"
                + "遵循当前章节细纲的剧情目标、关键事件、出场角色与章末钩子，事件按顺序推进，人物行为与心理符合前文设定；"
                + "情节要有起伏与张力：章节内至少设置一处小波折、反差或悬念转折，避免平铺直叙；"
                + "细节要具体：用动作、物件、感官（声、光、味、触）呈现场景与人物状态，不用空泛概括；"
                + "推进方式要丰富：对话、动作、心理描写交替出现，句子长短错落，保证全章连续、通畅、可读；"
                + "严禁上帝视角预告未来；不用“不是…而是…”句式，少用过度比喻与工整排比结尾；章末以具体动作、对话或悬念落地。";
        sb.append("\n共 1 章，目标 ").append(target).append(" 字，请一次输出完整正文。");

        StringBuilder cfgLog = new StringBuilder();
        cfgLog.append("渠道=第三方大模型｜生成整章正文｜章节=").append(idx + 1).append("｜目标=").append(target)
                .append("｜提供商=").append(s.aiProvider).append("｜地址=").append(cfg[0]).append("｜模型=").append(modelOf(s, cfg[1]))
                .append("｜密钥=").append(AppLog.maskKey(s.aiApiKey)).append("\n");
        cfgLog.append("【User 请求全文】\n").append(sb);
        AppLog.log(ctx, AppLog.AI_REQ, cfgLog.toString());

        ApiClient.chatV3(system, sb.toString(), cfg[0], s.aiApiKey, modelOf(s, cfg[1]), s.aiProvider,
                s.aiHeaders, s.aiBody, s.aiEffort, new ApiClient.Callback() {
            @Override public void onResult(String content) {
                AppLog.log(ctx, AppLog.AI_RES, "【AI 整章正文】\n" + (content == null ? "" : content));
                cb.onResult(content);
            }
            @Override public void onError(String msg) {
                AppLog.log(ctx, AppLog.AI_ERR, "第三方整章生成失败，未用本地模板顶替：" + msg);
                cb.onError(msg);
            }
        });
    }

    // ================= 工具 =================
    private static String bookContext() {
        AppState.Book b = AppState.get().book();
        if (b == null) return "（尚无作品）";
        StringBuilder sb = new StringBuilder();
        if (b.outline != null) {
            sb.append("书名：").append(b.outline.title).append("\n");
            sb.append("核心设定：").append(b.outline.core).append("\n");
            sb.append("角色：").append(b.outline.roles).append("\n");
        }
        if (b.plans != null && b.plans.length > 0) {
            sb.append("当前章节细纲：");
            int idx = Math.max(0, b.activeChapter);
            if (idx < b.plans.length && b.plans[idx] != null) {
                AppState.ChapterPlan p = b.plans[idx];
                sb.append("目标：").append(p.goal).append("；事件：").append(p.events).append("；钩子：").append(p.hook);
            }
            sb.append("\n");
        }
        if (b.textChapters != null && b.activeChapter >= 0 && b.activeChapter < b.textChapters.length
                && b.textChapters[b.activeChapter] != null) {
            String cur = b.textChapters[b.activeChapter].sentences;
            if (cur.trim().length() > 0) {
                String[] ls = cur.split("\n");
                String last = ls[ls.length - 1].trim();
                sb.append("最近一句：" ).append(last.length() > 120 ? last.substring(0, 120) : last);
            }
        }
        return sb.toString();
    }

    private static void saveChat(Context ctx, String role, String content) {
        try { AppDB.get(ctx).addChat(role, content); } catch (Exception e) { }
    }

    private static String truncate(String s, int n) {
        if (s == null) return "";
        return s.length() > n ? s.substring(0, n) : s;
    }
}
