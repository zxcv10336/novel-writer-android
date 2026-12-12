package com.novel.writer;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

public class AppState {

    public static class Settings {
        public String penName = "升Sheng卿";
        public int chapterGoalChars = 1500;
        public String aiStyle = "细腻";   // 简洁 / 细腻 / 爽快 / 幽默
        public String sentenceLen = "中"; // 短 / 中 / 长
        public boolean autoExample = true; // 是否自动生成示例句
        public String genreSource = "内置27流派";

        // 第三方 AI 配置（OpenAI 兼容接口）
        public String aiProvider = "内置";   // 内置 / deepseek / openai / kimi / qwen / glm / minimax / mistral / stepfun / grok / siliconflow / mimo / claude / gemini / custom
        public String aiBaseUrl = "";        // 自定义 base（custom 时必填）
        public String aiApiKey = "";         // API Key
        public String aiModel = "";          // 模型名（留空用提供商默认）
        public boolean aiThinking = false;   // 深度思考：细纲/拆书/分析/对话使用推理模型
        public String aiThinkModel = "";     // 推理模型名（留空按提供商内置映射）
        public String aiHeaders = "";        // 附加请求头 JSON（可选，适配 OneAPI 等聚合网关）
        public String aiBody = "";           // 自定义请求体 JSON（可选，如 max_tokens/top_p 等额外参数）
        public String aiEffort = "";         // 思考强度（OpenAI 推理模型）：off / low / medium / high，留空自动

        // 全局 AI Skill：已安装的预置 id 列表（逗号分隔）+ 自定义规则文本
        public String skillsEnabled = "";     // 逗号分隔，如 "deai,fanqie"
        public String customSkill = "";        // 用户自定义全局规则文本
        public boolean customSkillOn = false;   // 自定义规则是否启用
        public String importedSkills = "[]";    // 从 GitHub / 本地文件导入的 Skill：JSON 数组 [{name,content,on}]
        public String targetPlatform = "";      // 当前投稿目标平台名：选定后其要点会注入所有 AI 请求
        public boolean guideShown = false;      // 首次打开是否已展示过新手教程

        // 检查更新（GitHub Releases）
        public boolean updateAuto = true;       // 启动时自动检查（每天最多一次）
        public long updateLastCheck = 0;        // 上次成功检查的时间戳
        public String updateSkip = "";          // 用户选择「跳过此版本」的版本号
        public String updateCache = "";         // 上次查到的版本信息（JSON），离线也能提醒
        public long updateCacheAt = 0;          // 缓存写入时间
        public String updatePromptKey = "";     // 已提醒过的「版本@日期」，当天同一版本不重复弹

        // 外观设置
        public String themeMode = "night";     // night / day
        public String themeAccent = "gold";    // gold / blue / green / purple / red（custom 主题下的强调色）
        public String themeName = "indigo";     // anime / ocean / forest / violet / cinnabar / cream / slate / classic / custom
        public String wallpaperPath = "";      // 自定义壁纸本地路径；空表示不使用壁纸
        public int wallpaperDim = 45;          // 明暗遮罩 0（亮）–100（暗）
        public int wallpaperBlur = 40;         // 壁纸模糊 0（清晰）–100（模糊）
        public String fontScale = "normal";    // small / normal / large / xl

        // 匿名邮件反馈配置（内置 SMTP，不调用系统邮箱）
        public String mailHost = "smtp.qq.com";  // SMTP 服务器
        public int mailPort = 465;               // SMTP 端口（465=SSL / 587=STARTTLS）
        public String mailUser = "";             // 发件邮箱（如 xxx@qq.com）
        public String mailAuth = "";             // 发件授权码（QQ 邮箱网页端开启 SMTP 后获取）
        public String mailTarget = "1370773709@qq.com"; // 固定收件人：反馈接收邮箱

        // 云端反馈通道（免邮箱直传）：部署中转云函数后，把接口地址粘贴到这里
        public String feedbackUrl = "";          // 反馈中转接口地址（云函数/云服务）
        // 系统邮件反馈：收件邮箱（可配置）
        public String feedbackEmail = "feedback@tmpmail.example"; // 反馈收件邮箱

        public JSONObject toJson() {
            try {
                JSONObject o = new JSONObject();
                o.put("penName", penName);
                o.put("chapterGoalChars", chapterGoalChars);
                o.put("aiStyle", aiStyle);
                o.put("sentenceLen", sentenceLen);
                o.put("autoExample", autoExample);
                o.put("genreSource", genreSource);
                o.put("aiProvider", aiProvider);
                o.put("aiBaseUrl", aiBaseUrl);
                o.put("aiApiKey", aiApiKey);
                o.put("aiModel", aiModel);
                o.put("aiThinking", aiThinking);
                o.put("aiThinkModel", aiThinkModel);
                o.put("aiHeaders", aiHeaders);
                o.put("aiBody", aiBody);
                o.put("aiEffort", aiEffort);
                o.put("skillsEnabled", skillsEnabled);
                o.put("customSkill", customSkill);
                o.put("customSkillOn", customSkillOn);
                o.put("importedSkills", importedSkills);
                o.put("targetPlatform", targetPlatform);
                o.put("guideShown", guideShown);
                o.put("updateAuto", updateAuto);
                o.put("updateLastCheck", updateLastCheck);
                o.put("updateSkip", updateSkip);
                o.put("updateCache", updateCache);
                o.put("updateCacheAt", updateCacheAt);
                o.put("updatePromptKey", updatePromptKey);
                o.put("themeMode", themeMode);
                o.put("themeAccent", themeAccent);
                o.put("themeName", themeName);
                o.put("wallpaperPath", wallpaperPath);
                o.put("wallpaperDim", wallpaperDim);
                o.put("wallpaperBlur", wallpaperBlur);
                o.put("fontScale", fontScale);
                o.put("mailHost", mailHost);
                o.put("mailPort", mailPort);
                o.put("mailUser", mailUser);
                o.put("mailAuth", mailAuth);
                o.put("mailTarget", mailTarget);
                o.put("feedbackUrl", feedbackUrl);
                return o;
            } catch (Exception e) { return null; }
        }

        public static Settings fromJson(JSONObject o) {
            Settings s = new Settings();
            if (o == null) return s;
            s.penName = o.optString("penName", "升Sheng卿");
            s.chapterGoalChars = o.optInt("chapterGoalChars", 1500);
            s.aiStyle = o.optString("aiStyle", "细腻");
            s.sentenceLen = o.optString("sentenceLen", "中");
            s.autoExample = o.optBoolean("autoExample", true);
            s.genreSource = o.optString("genreSource", "内置27流派");
            s.aiProvider = o.optString("aiProvider", "内置");
            s.aiBaseUrl = o.optString("aiBaseUrl", "");
            s.aiApiKey = o.optString("aiApiKey", "");
            s.aiModel = o.optString("aiModel", "");
            s.aiThinking = o.optBoolean("aiThinking", false);
            s.aiThinkModel = o.optString("aiThinkModel", "");
            s.aiHeaders = o.optString("aiHeaders", "");
            s.aiBody = o.optString("aiBody", "");
            s.aiEffort = o.optString("aiEffort", "");
            s.skillsEnabled = o.optString("skillsEnabled", "");
            s.customSkill = o.optString("customSkill", "");
            s.customSkillOn = o.optBoolean("customSkillOn", false);
            s.importedSkills = o.optString("importedSkills", "[]");
            s.targetPlatform = o.optString("targetPlatform", "");
            s.guideShown = o.optBoolean("guideShown", false);
            s.updateAuto = o.optBoolean("updateAuto", true);
            s.updateLastCheck = o.optLong("updateLastCheck", 0);
            s.updateSkip = o.optString("updateSkip", "");
            s.updateCache = o.optString("updateCache", "");
            s.updateCacheAt = o.optLong("updateCacheAt", 0);
            s.updatePromptKey = o.optString("updatePromptKey", "");
            s.themeMode = o.optString("themeMode", "night");
            s.themeAccent = o.optString("themeAccent", "gold");
            s.themeName = o.optString("themeName", "indigo");
            s.wallpaperPath = o.optString("wallpaperPath", "");
            s.wallpaperDim = o.optInt("wallpaperDim", 45);
            s.wallpaperBlur = o.optInt("wallpaperBlur", 40);
            s.fontScale = o.optString("fontScale", "normal");
            s.mailHost = o.optString("mailHost", "smtp.qq.com");
            s.mailPort = o.optInt("mailPort", 465);
            s.mailUser = o.optString("mailUser", "");
            s.mailAuth = o.optString("mailAuth", "");
            s.mailTarget = o.optString("mailTarget", "1370773709@qq.com");
            s.feedbackUrl = o.optString("feedbackUrl", "");
            return s;
        }

        // 当前是否配置了可用的第三方 AI：Key 与接口地址均非空即视为已配置
        public boolean thirdPartyReady() {
            return aiApiKey != null && !aiApiKey.trim().isEmpty()
                    && aiBaseUrl != null && !aiBaseUrl.trim().isEmpty();
        }
    }

    public static class Idea {
        public String genreName, title, core, mc, jin, sell, hook;
        public Idea(String gn, String t, String c, String m, String j, String s, String h) {
            genreName = gn; title = t; core = c; mc = m; jin = j; sell = s; hook = h;
        }
    }

    public static class Outline {
        public String title = "", core = "", roles = "", mainline = "", volumes = "", conflict = "", ending = "";
    }

    public static class ChapterPlan {   // 细纲（含 AI 同步生成的章节标题）
        public int no;
        public String title = "";       // 章节标题（AI 随细纲一次生成；独立于细纲正文）
        public String goal = "", events = "", roles = "", hook = "";
        public ChapterPlan(int n) { no = n; }
    }

    public static class TextChapter {   // 成书章节
        public String title = "";
        public String sentences = "";
        public TextChapter(String t) { title = t; sentences = ""; }
        public int chars() { return sentences == null ? 0 : sentences.length(); }
    }

    // ---------- 全链路创作扩展（v1.19 起）：世界观 / 人物 / 势力 / 分卷 / 细纲 / 伏笔 ----------
    public static class Character {   // 人物档案
        public String name = "", alias = "", gender = "", age = "", race = "", look = "", dress = "",
            habit = "", motto = "", good = "", bad = "", obsession = "", fear = "", views = "",
            faction = "", identity = "", power = "", skills = "", weapon = "", jin = "", cap = "",
            past = "", shortGoal = "", longGoal = "", arc = "", foreshadow = "", note = "";
        public String summary() {
            StringBuilder s = new StringBuilder();
            s.append(name == null || name.isEmpty() ? "未命名" : name);
            if (identity != null && !identity.isEmpty()) s.append(" · ").append(identity);
            if (race != null && !race.isEmpty()) s.append(" · ").append(race);
            if (power != null && !power.isEmpty()) s.append(" · ").append(power);
            return s.toString();
        }
    }
    public static class CharRel {   // 人物关系
        public String a = "", b = "", rel = "", detail = "";
    }
    public static class Faction {   // 势力档案
        public String name = "", alias = "", origin = "", aim = "", stance = "", base = "",
            structure = "", resource = "", conflict = "", allies = "", enemies = "", plan = "", doom = "";
    }
    public static class FactionRel { public String a = "", b = "", rel = "", detail = ""; }
    public static class SubPlot {   // 支线
        public String name = "", cond = "", chars = "", process = "", goal = "", payoff = "", status = "active";
    }
    public static class Foreshadow { public String content = "", buried = "", payoff = "", status = "未埋下"; }
    public static class Volume {    // 分卷
        public String name = "", pos = "", theme = "", mainline = "", chars = "", factions = "",
            conflict = "", units = "", hook = "", foreshadow = "";
    }
    public static class ChapterOutline {   // 单章细纲（扩展）
        public int no;
        public String title = "", chars = "", place = "", goal = "", conflict = "",
            beats = "", foreshadow = "", payoff = "", hook = "";
    }

    public static class Book {
        public String id;
        public String genreName = "";       // 兼容旧字段：主流派 id（单选时代遗留）
        public String genreIds = "";        // v1.20：多选流派 id，逗号分隔
        public String customGenre = "";     // v1.20：用户自定义流派文本（选填）
        public Idea[] ideas = new Idea[0];
        public int ideaIdx = -1;
        public Outline outline = null;
        public int chapterCount = 12;
        public ChapterPlan[] plans = new ChapterPlan[0];
        public TextChapter[] textChapters = new TextChapter[0];
        public String draft = "";
        public String sug = "", why = "", tip = "";
        public int stage = 0;              // 当前编辑步骤
        public int activeChapter = -1;     // 成书阶段当前章节
        public long updatedAt = 0;
        public String analysis = "";       // AI 实时分析看板（世界观/人物/关系/情节现状，分节文本）
        public long analysisTime = 0;       // 上次 AI 分析时间戳
        public int analysisChars = 0;       // 上次分析时已写正文字数（用于判断正文是否更新、是否自动刷新）

        // —— 全链路创作扩展（v1.19）——
        public String mode = "rewrite";            // rewrite=逐句改写 / fast=快速成文
        public String projectMeta = "";            // 开题基础信息（书名备选/平台/字数/受众/情绪/禁忌）
        public String worldOverview = "";          // 世界观·世界概况
        public String worldPower = "";             // 世界观·力量/特殊体系
        public String worldPlaces = "";            // 世界观·地理地点库
        public String worldRules = "";             // 世界观·规则与红线禁忌
        public String worldLore = "";              // 世界观·物产民俗
        public Character[] characters = new Character[0];
        public CharRel[] charRels = new CharRel[0];
        public Faction[] factions = new Faction[0];
        public FactionRel[] factionRels = new FactionRel[0];
        public String mainline = "";               // 全书主线
        public SubPlot[] subplots = new SubPlot[0];
        public String arcAll = "";                 // 全书起承转合
        public Foreshadow[] foreshadows = new Foreshadow[0];
        public String endingPlan = "";             // 结局规划
        public Volume[] volumes = new Volume[0];
        public ChapterOutline[] chapterOutlines = new ChapterOutline[0];
        public boolean skipSteps = false;          // 允许强制跳过步骤

        // —— 作品书架扩展（v1.82）——
        public String customTitle = "";            // 用户自定义书名，优先级最高，可随时改
        public String coverPath = "";              // 封面图路径（用户自选，自动裁成竖版封面）
        public String intro = "";                  // 作品简介，导出时一并带出
        public String source = "book";             // book=走全链路创作；rewrite=分段改写完成后入库

        public Book(String id) { this.id = id; }

        public String displayTitle() {
            if (customTitle != null && !customTitle.trim().isEmpty()) return customTitle.trim();
            if (outline != null && !outline.title.isEmpty()) return outline.title;
            if (ideas != null && ideaIdx >= 0 && ideaIdx < ideas.length) return ideas[ideaIdx].title;
            return "未命名作品";
        }

        /** 汇总多选流派名 + 自定义流派，拼成给 AI 用的流派描述串。 */
        public String genreDisplay() {
            java.util.Set<String> set = new java.util.LinkedHashSet<>();
            if (genreIds != null && !genreIds.isEmpty()) {
                for (String s : genreIds.split(",")) {
                    s = s.trim();
                    if (!s.isEmpty()) set.add(s);
                }
            }
            if (set.isEmpty() && genreName != null && !genreName.isEmpty()) set.add(genreName);
            StringBuilder sb = new StringBuilder();
            int i = 0;
            for (String id : set) {
                if ("custom".equals(id)) continue;
                Generator.Genre g = Generator.findGenre(id);
                String name = (g != null) ? g.name : id;
                if (i == 0) sb.append("主流派：").append(name);
                else sb.append("；融合子标签：").append(name);
                i++;
            }
            if (customGenre != null && !customGenre.trim().isEmpty()) {
                if (sb.length() > 0) sb.append("；");
                sb.append("作者自定义方向：").append(customGenre.trim());
            }
            return sb.toString();
        }

        public JSONObject toJson() {
            try {
                JSONObject o = new JSONObject();
                o.put("id", id);
                o.put("genreName", genreName);
                o.put("genreIds", genreIds);
                o.put("customGenre", customGenre);
                o.put("ideaIdx", ideaIdx);
                o.put("chapterCount", chapterCount);
                o.put("draft", draft);
                o.put("sug", sug);
                o.put("why", why);
                o.put("tip", tip);
                o.put("stage", stage);
                o.put("activeChapter", activeChapter);
                o.put("updatedAt", updatedAt);
                o.put("analysis", analysis);
                o.put("analysisTime", analysisTime);
                o.put("analysisChars", analysisChars);
                o.put("mode", mode);
                o.put("projectMeta", projectMeta);
                o.put("worldOverview", worldOverview);
                o.put("worldPower", worldPower);
                o.put("worldPlaces", worldPlaces);
                o.put("worldRules", worldRules);
                o.put("worldLore", worldLore);
                o.put("mainline", mainline);
                o.put("arcAll", arcAll);
                o.put("endingPlan", endingPlan);
                o.put("skipSteps", skipSteps);
                o.put("customTitle", customTitle);
                o.put("coverPath", coverPath);
                o.put("intro", intro);
                o.put("source", source);
                JSONArray cha = new JSONArray();
                if (characters != null) for (Character c : characters) {
                    if (c == null) continue;
                    JSONObject j = new JSONObject();
                    j.put("name", c.name); j.put("alias", c.alias); j.put("gender", c.gender);
                    j.put("age", c.age); j.put("race", c.race); j.put("look", c.look);
                    j.put("dress", c.dress); j.put("habit", c.habit); j.put("motto", c.motto);
                    j.put("good", c.good); j.put("bad", c.bad); j.put("obsession", c.obsession);
                    j.put("fear", c.fear); j.put("views", c.views); j.put("faction", c.faction);
                    j.put("identity", c.identity); j.put("power", c.power); j.put("skills", c.skills);
                    j.put("weapon", c.weapon); j.put("jin", c.jin); j.put("cap", c.cap);
                    j.put("past", c.past); j.put("shortGoal", c.shortGoal); j.put("longGoal", c.longGoal);
                    j.put("arc", c.arc); j.put("foreshadow", c.foreshadow); j.put("note", c.note);
                    cha.put(j);
                }
                o.put("characters", cha);
                JSONArray cra = new JSONArray();
                if (charRels != null) for (CharRel r : charRels) {
                    if (r == null) continue;
                    JSONObject j = new JSONObject();
                    j.put("a", r.a); j.put("b", r.b); j.put("rel", r.rel); j.put("detail", r.detail);
                    cra.put(j);
                }
                o.put("charRels", cra);
                JSONArray fa = new JSONArray();
                if (factions != null) for (Faction f : factions) {
                    if (f == null) continue;
                    JSONObject j = new JSONObject();
                    j.put("name", f.name); j.put("alias", f.alias); j.put("origin", f.origin);
                    j.put("aim", f.aim); j.put("stance", f.stance); j.put("base", f.base);
                    j.put("structure", f.structure); j.put("resource", f.resource);
                    j.put("conflict", f.conflict); j.put("allies", f.allies);
                    j.put("enemies", f.enemies); j.put("plan", f.plan); j.put("doom", f.doom);
                    fa.put(j);
                }
                o.put("factions", fa);
                JSONArray fra = new JSONArray();
                if (factionRels != null) for (FactionRel r : factionRels) {
                    if (r == null) continue;
                    JSONObject j = new JSONObject();
                    j.put("a", r.a); j.put("b", r.b); j.put("rel", r.rel); j.put("detail", r.detail);
                    fra.put(j);
                }
                o.put("factionRels", fra);
                JSONArray spa = new JSONArray();
                if (subplots != null) for (SubPlot s : subplots) {
                    if (s == null) continue;
                    JSONObject j = new JSONObject();
                    j.put("name", s.name); j.put("cond", s.cond); j.put("chars", s.chars);
                    j.put("process", s.process); j.put("goal", s.goal); j.put("payoff", s.payoff);
                    j.put("status", s.status);
                    spa.put(j);
                }
                o.put("subplots", spa);
                JSONArray foa = new JSONArray();
                if (foreshadows != null) for (Foreshadow f : foreshadows) {
                    if (f == null) continue;
                    JSONObject j = new JSONObject();
                    j.put("content", f.content); j.put("buried", f.buried);
                    j.put("payoff", f.payoff); j.put("status", f.status);
                    foa.put(j);
                }
                o.put("foreshadows", foa);
                JSONArray vo = new JSONArray();
                if (volumes != null) for (Volume v : volumes) {
                    if (v == null) continue;
                    JSONObject j = new JSONObject();
                    j.put("name", v.name); j.put("pos", v.pos); j.put("theme", v.theme);
                    j.put("mainline", v.mainline); j.put("chars", v.chars); j.put("factions", v.factions);
                    j.put("conflict", v.conflict); j.put("units", v.units); j.put("hook", v.hook);
                    j.put("foreshadow", v.foreshadow);
                    vo.put(j);
                }
                o.put("volumes", vo);
                JSONArray coa = new JSONArray();
                if (chapterOutlines != null) for (ChapterOutline c : chapterOutlines) {
                    if (c == null) continue;
                    JSONObject j = new JSONObject();
                    j.put("no", c.no); j.put("title", c.title); j.put("chars", c.chars);
                    j.put("place", c.place); j.put("goal", c.goal); j.put("conflict", c.conflict);
                    j.put("beats", c.beats); j.put("foreshadow", c.foreshadow);
                    j.put("payoff", c.payoff); j.put("hook", c.hook);
                    coa.put(j);
                }
                o.put("chapterOutlines", coa);
                JSONArray ia = new JSONArray();
                if (ideas != null) for (Idea i : ideas) {
                    if (i == null) continue;
                    JSONObject j = new JSONObject();
                    j.put("genreName", i.genreName);
                    j.put("title", i.title);
                    j.put("core", i.core);
                    j.put("mc", i.mc);
                    j.put("jin", i.jin);
                    j.put("sell", i.sell);
                    j.put("hook", i.hook);
                    ia.put(j);
                }
                o.put("ideas", ia);
                if (outline != null) {
                    JSONObject ob = new JSONObject();
                    ob.put("title", outline.title);
                    ob.put("core", outline.core);
                    ob.put("roles", outline.roles);
                    ob.put("mainline", outline.mainline);
                    ob.put("volumes", outline.volumes);
                    ob.put("conflict", outline.conflict);
                    ob.put("ending", outline.ending);
                    o.put("outline", ob);
                }
                JSONArray pa = new JSONArray();
                if (plans != null) for (ChapterPlan c : plans) {
                    if (c == null) continue;
                    JSONObject j = new JSONObject();
                    j.put("no", c.no);
                    j.put("title", c.title);
                    j.put("goal", c.goal);
                    j.put("events", c.events);
                    j.put("roles", c.roles);
                    j.put("hook", c.hook);
                    pa.put(j);
                }
                o.put("plans", pa);
                JSONArray ta = new JSONArray();
                if (textChapters != null) for (TextChapter c : textChapters) {
                    if (c == null) continue;
                    JSONObject j = new JSONObject();
                    j.put("title", c.title);
                    j.put("sentences", c.sentences);
                    ta.put(j);
                }
                o.put("textChapters", ta);
                return o;
            } catch (Exception e) { return null; }
        }

        public static Book fromJson(JSONObject o) {
            Book b = new Book(o.optString("id", "book_" + System.currentTimeMillis()));
            try {
                b.genreName = o.optString("genreName", "");
                b.genreIds = o.optString("genreIds", "");
                b.customGenre = o.optString("customGenre", "");
                // 旧数据迁移：单选时代的 genreName 归入 genreIds
                if ((b.genreIds == null || b.genreIds.isEmpty()) && !b.genreName.isEmpty()) {
                    b.genreIds = b.genreName;
                }
                b.ideaIdx = o.optInt("ideaIdx", -1);
                b.chapterCount = o.optInt("chapterCount", 12);
                b.draft = o.optString("draft", "");
                b.sug = o.optString("sug", "");
                b.why = o.optString("why", "");
                b.tip = o.optString("tip", "");
                b.stage = o.optInt("stage", 0);
                b.activeChapter = o.optInt("activeChapter", -1);
                b.updatedAt = o.optLong("updatedAt", 0);
                b.analysis = o.optString("analysis", "");
                b.analysisTime = o.optLong("analysisTime", 0);
                b.analysisChars = o.optInt("analysisChars", 0);
                b.mode = o.optString("mode", "rewrite");
                b.projectMeta = o.optString("projectMeta", "");
                b.worldOverview = o.optString("worldOverview", "");
                b.worldPower = o.optString("worldPower", "");
                b.worldPlaces = o.optString("worldPlaces", "");
                b.worldRules = o.optString("worldRules", "");
                b.worldLore = o.optString("worldLore", "");
                b.mainline = o.optString("mainline", "");
                b.arcAll = o.optString("arcAll", "");
                b.endingPlan = o.optString("endingPlan", "");
                b.skipSteps = o.optBoolean("skipSteps", false);
                b.customTitle = o.optString("customTitle", "");
                b.coverPath = o.optString("coverPath", "");
                b.intro = o.optString("intro", "");
                b.source = o.optString("source", "book");
                b.characters = arrOf(o, "characters", Character.class, k -> {
                    Character c = new Character();
                    c.name = k.optString("name"); c.alias = k.optString("alias"); c.gender = k.optString("gender");
                    c.age = k.optString("age"); c.race = k.optString("race"); c.look = k.optString("look");
                    c.dress = k.optString("dress"); c.habit = k.optString("habit"); c.motto = k.optString("motto");
                    c.good = k.optString("good"); c.bad = k.optString("bad"); c.obsession = k.optString("obsession");
                    c.fear = k.optString("fear"); c.views = k.optString("views"); c.faction = k.optString("faction");
                    c.identity = k.optString("identity"); c.power = k.optString("power"); c.skills = k.optString("skills");
                    c.weapon = k.optString("weapon"); c.jin = k.optString("jin"); c.cap = k.optString("cap");
                    c.past = k.optString("past"); c.shortGoal = k.optString("shortGoal"); c.longGoal = k.optString("longGoal");
                    c.arc = k.optString("arc"); c.foreshadow = k.optString("foreshadow"); c.note = k.optString("note");
                    return c;
                });
                b.charRels = arrOf(o, "charRels", CharRel.class, k -> {
                    CharRel r = new CharRel();
                    r.a = k.optString("a"); r.b = k.optString("b"); r.rel = k.optString("rel"); r.detail = k.optString("detail");
                    return r;
                });
                b.factions = arrOf(o, "factions", Faction.class, k -> {
                    Faction f = new Faction();
                    f.name = k.optString("name"); f.alias = k.optString("alias"); f.origin = k.optString("origin");
                    f.aim = k.optString("aim"); f.stance = k.optString("stance"); f.base = k.optString("base");
                    f.structure = k.optString("structure"); f.resource = k.optString("resource");
                    f.conflict = k.optString("conflict"); f.allies = k.optString("allies");
                    f.enemies = k.optString("enemies"); f.plan = k.optString("plan"); f.doom = k.optString("doom");
                    return f;
                });
                b.factionRels = arrOf(o, "factionRels", FactionRel.class, k -> {
                    FactionRel r = new FactionRel();
                    r.a = k.optString("a"); r.b = k.optString("b"); r.rel = k.optString("rel"); r.detail = k.optString("detail");
                    return r;
                });
                b.subplots = arrOf(o, "subplots", SubPlot.class, k -> {
                    SubPlot s = new SubPlot();
                    s.name = k.optString("name"); s.cond = k.optString("cond"); s.chars = k.optString("chars");
                    s.process = k.optString("process"); s.goal = k.optString("goal"); s.payoff = k.optString("payoff");
                    s.status = k.optString("status", "active");
                    return s;
                });
                b.foreshadows = arrOf(o, "foreshadows", Foreshadow.class, k -> {
                    Foreshadow f = new Foreshadow();
                    f.content = k.optString("content"); f.buried = k.optString("buried");
                    f.payoff = k.optString("payoff"); f.status = k.optString("status", "未埋下");
                    return f;
                });
                b.volumes = arrOf(o, "volumes", Volume.class, k -> {
                    Volume v = new Volume();
                    v.name = k.optString("name"); v.pos = k.optString("pos"); v.theme = k.optString("theme");
                    v.mainline = k.optString("mainline"); v.chars = k.optString("chars"); v.factions = k.optString("factions");
                    v.conflict = k.optString("conflict"); v.units = k.optString("units"); v.hook = k.optString("hook");
                    v.foreshadow = k.optString("foreshadow");
                    return v;
                });
                b.chapterOutlines = arrOf(o, "chapterOutlines", ChapterOutline.class, k -> {
                    ChapterOutline c = new ChapterOutline();
                    c.no = k.optInt("no", 1); c.title = k.optString("title"); c.chars = k.optString("chars");
                    c.place = k.optString("place"); c.goal = k.optString("goal"); c.conflict = k.optString("conflict");
                    c.beats = k.optString("beats"); c.foreshadow = k.optString("foreshadow");
                    c.payoff = k.optString("payoff"); c.hook = k.optString("hook");
                    return c;
                });
                JSONArray ia = o.optJSONArray("ideas");
                if (ia != null) {
                    java.util.ArrayList<Idea> list = new java.util.ArrayList<>();
                    for (int i = 0; i < ia.length(); i++) {
                        try {
                            JSONObject j = ia.getJSONObject(i);
                            if (j == null) continue;
                            list.add(new Idea(j.optString("genreName"), j.optString("title"),
                                    j.optString("core"), j.optString("mc"), j.optString("jin"),
                                    j.optString("sell"), j.optString("hook")));
                        } catch (Exception e) { }
                    }
                    b.ideas = list.toArray(new Idea[0]);
                }
                if (o.has("outline")) {
                    try {
                        JSONObject ob = o.getJSONObject("outline");
                        Outline ol = new Outline();
                        ol.title = ob.optString("title");
                        ol.core = ob.optString("core");
                        ol.roles = ob.optString("roles");
                        ol.mainline = ob.optString("mainline");
                        ol.volumes = ob.optString("volumes");
                        ol.conflict = ob.optString("conflict");
                        ol.ending = ob.optString("ending");
                        b.outline = ol;
                    } catch (Exception e) { }
                }
                JSONArray pa = o.optJSONArray("plans");
                if (pa != null) {
                    java.util.ArrayList<ChapterPlan> list = new java.util.ArrayList<>();
                    for (int i = 0; i < pa.length(); i++) {
                        try {
                            JSONObject j = pa.getJSONObject(i);
                            if (j == null) continue;
                            ChapterPlan c = new ChapterPlan(j.optInt("no", i + 1));
                            c.title = j.optString("title", "");
                            c.goal = j.optString("goal");
                            c.events = j.optString("events");
                            c.roles = j.optString("roles");
                            c.hook = j.optString("hook");
                            list.add(c);
                        } catch (Exception e) { }
                    }
                    b.plans = list.toArray(new ChapterPlan[0]);
                }
                JSONArray ta = o.optJSONArray("textChapters");
                if (ta != null) {
                    java.util.ArrayList<TextChapter> list = new java.util.ArrayList<>();
                    for (int i = 0; i < ta.length(); i++) {
                        try {
                            JSONObject j = ta.getJSONObject(i);
                            if (j == null) continue;
                            TextChapter c = new TextChapter(j.optString("title", "第" + (i + 1) + "章"));
                            c.sentences = j.optString("sentences", "");
                            list.add(c);
                        } catch (Exception e) { }
                    }
                    b.textChapters = list.toArray(new TextChapter[0]);
                }
            } catch (Exception e) { }
            return b;
        }
    }

    // JSON 数组 → 泛型对象数组（minSdk21 无 java.util.function，用自定义接口）
    private interface JSONMapper<T> { T map(JSONObject j) throws Exception; }
    @SuppressWarnings("unchecked")
    private static <T> T[] arrOf(JSONObject o, String key, Class<T> cls, JSONMapper<T> mapper) {
        JSONArray a = o.optJSONArray(key);
        if (a == null) return (T[]) java.lang.reflect.Array.newInstance(cls, 0);
        java.util.ArrayList<T> list = new java.util.ArrayList<>();
        for (int i = 0; i < a.length(); i++) {
            try {
                JSONObject j = a.getJSONObject(i);
                if (j == null) continue;
                list.add(mapper.map(j));
            } catch (Exception e) { }
        }
        T[] arr = (T[]) java.lang.reflect.Array.newInstance(cls, list.size());
        return list.toArray(arr);
    }

    // 全局状态：设置 + 作品列表
    public Settings settings = new Settings();
    public Book[] books = new Book[0];
    public int currentBook = -1;

    public Book book() {
        if (currentBook >= 0 && currentBook < books.length) return books[currentBook];
        return null;
    }

    // ---------- 进程级单例 + 持久化 ----------
    private static AppState instance;

    public static AppState get() {
        if (instance == null) instance = new AppState();
        return instance;
    }

    /** 应用级 Context：供不持有 Activity 的工具类（如 Skill 质检）读取配置 */
    public static Context appContext;

    public static AppState load(Context ctx) {
        if (ctx != null) appContext = ctx.getApplicationContext();
        SharedPreferences prefs = ctx.getSharedPreferences("novel_writer_state_v2", Context.MODE_PRIVATE);
        String raw = prefs.getString("state", null);
        AppState st = (raw != null) ? fromJson(raw) : new AppState();
        if (st.settings == null) st.settings = new Settings();
        // 一次性视觉迁移：老默认的「二次元樱 / 经典暗夜」换成青蓝深色；用户仍可在设置里改回任意主题
        if (!prefs.getBoolean("style_v183_applied", false)) {
            String tn = st.settings.themeName;
            if (tn == null || "anime".equals(tn) || "classic".equals(tn)) st.settings.themeName = "indigo";
            prefs.edit().putBoolean("style_v183_applied", true).apply();
        }
        instance = st;
        return st;
    }

    public void save(Context ctx) {
        SharedPreferences prefs = ctx.getSharedPreferences("novel_writer_state_v2", Context.MODE_PRIVATE);
        String j = toJson() == null ? "{}" : toJson().toString();
        prefs.edit().putString("state", j).apply();
    }

    public JSONObject toJson() {
        try {
            JSONObject o = new JSONObject();
            o.put("settings", settings.toJson());
            JSONArray ba = new JSONArray();
            for (Book b : books) {
                if (b == null) continue;
                JSONObject bj = b.toJson();
                if (bj != null) ba.put(bj);
            }
            o.put("books", ba);
            o.put("currentBook", currentBook);
            return o;
        } catch (Exception e) { return null; }
    }

    public static AppState fromJson(String raw) {
        AppState st = new AppState();
        try {
            JSONObject o = new JSONObject(raw);
            st.settings = Settings.fromJson(o.optJSONObject("settings"));
            JSONArray ba = o.optJSONArray("books");
            if (ba != null) {
                java.util.ArrayList<Book> list = new java.util.ArrayList<>();
                for (int i = 0; i < ba.length(); i++) {
                    try {
                        JSONObject bj = ba.getJSONObject(i);
                        if (bj == null) continue;
                        Book b = Book.fromJson(bj);
                        if (b != null && b.id != null && !b.id.isEmpty()) list.add(b);
                    } catch (Exception e) { }
                }
                st.books = list.toArray(new Book[0]);
            }
            st.currentBook = o.optInt("currentBook", -1);
        } catch (Exception e) { }
        return st;
    }

    // ---------- AI 对话消息 ----------
    public static class ChatMsg {
        public String role;   // user / ai
        public String content;
        public long time;
        public ChatMsg(String r, String c) { role = r; content = c; time = System.currentTimeMillis(); }
    }
}
