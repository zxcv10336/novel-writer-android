package com.novel.writer;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * 投稿规则的本地仓库：
 * 1. 内置 10 家之外的「候选平台池」——可被页面一键发现并加入；
 * 2. 用户已发现的额外平台（AI 检索到的、或本地候选池里抓取成功的），持久化成 JSON；
 * 3. 每家平台的「规则覆盖」——联网核对或 AI 更新后产生的结构化规则（门槛 + 分节），
 *    覆盖内置速查，并按时间与来源标注。
 *
 * 所有内容都落在 SharedPreferences("rule_cache")，不联网也能读到上次结果。
 */
public final class RuleStore {

    private RuleStore() {}

    public static final String PREF = "rule_cache";
    private static final String KEY_EXTRA = "extra_platforms";
    private static final String KEY_OV = "ov_";
    private static final String KEY_OV_LIST = "ov_names";

    /** 一家的规则覆盖：门槛要点 + 分节正文 + 时间 + 来源 */
    public static class Override {
        public String[] points = new String[0];
        public List<RuleData.Section> sections = new ArrayList<>();
        public String time = "";
        /** 「AI 更新」或「联网核对」 */
        public String source = "";
    }

    // ===== 平台 JSON 编解码 =====

    public static JSONObject toJson(RuleData.Platform p) {
        JSONObject o = new JSONObject();
        try {
            o.put("emoji", p.emoji);
            o.put("name", p.name);
            o.put("intro", p.intro);
            o.put("home", p.homeUrl);
            o.put("fetch", p.fetchUrl);
            JSONArray tags = new JSONArray();
            if (p.tags != null) for (String t : p.tags) tags.put(t);
            o.put("tags", tags);
            JSONArray pts = new JSONArray();
            if (p.points != null) for (String t : p.points) pts.put(t);
            o.put("points", pts);
            JSONArray secs = new JSONArray();
            if (p.sections != null) for (RuleData.Section s : p.sections) {
                JSONObject so = new JSONObject();
                so.put("title", s.title);
                so.put("body", s.body);
                secs.put(so);
            }
            o.put("sections", secs);
            JSONArray srcs = new JSONArray();
            if (p.sources != null) for (RuleData.Source s : p.sources) {
                JSONObject so = new JSONObject();
                so.put("title", s.title);
                so.put("url", s.url);
                srcs.put(so);
            }
            o.put("sources", srcs);
        } catch (Exception ignore) {}
        return o;
    }

    public static RuleData.Platform fromJson(JSONObject o) {
        try {
            String name = o.optString("name", "").trim();
            if (name.isEmpty()) return null;
            JSONArray tags = o.optJSONArray("tags");
            JSONArray pts = o.optJSONArray("points");
            JSONArray secs = o.optJSONArray("sections");
            JSONArray srcs = o.optJSONArray("sources");
            String[] tg = new String[tags == null ? 0 : tags.length()];
            for (int i = 0; i < tg.length; i++) tg[i] = tags.optString(i);
            String[] pt = new String[pts == null ? 0 : pts.length()];
            for (int i = 0; i < pt.length; i++) pt[i] = pts.optString(i);
            RuleData.Section[] sc = new RuleData.Section[secs == null ? 0 : secs.length()];
            for (int i = 0; i < sc.length; i++) {
                JSONObject so = secs.optJSONObject(i);
                sc[i] = new RuleData.Section(so.optString("title"), so.optString("body"));
            }
            RuleData.Source[] sr = new RuleData.Source[srcs == null ? 0 : srcs.length()];
            for (int i = 0; i < sr.length; i++) {
                JSONObject so = srcs.optJSONObject(i);
                sr[i] = new RuleData.Source(so.optString("title"), so.optString("url"));
            }
            return new RuleData.Platform(o.optString("emoji", "📄"), name, tg,
                    o.optString("intro", ""), o.optString("home", ""), o.optString("fetch", ""),
                    pt, sc, sr);
        } catch (Exception e) {
            return null;
        }
    }

    // ===== 已发现的额外平台 =====

    public static List<RuleData.Platform> loadExtra(Context c) {
        List<RuleData.Platform> out = new ArrayList<>();
        try {
            String raw = c.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString(KEY_EXTRA, "");
            if (raw == null || raw.isEmpty()) return out;
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                RuleData.Platform p = fromJson(arr.optJSONObject(i));
                if (p != null) out.add(p);
            }
        } catch (Exception ignore) {}
        return out;
    }

    public static void saveExtra(Context c, List<RuleData.Platform> list) {
        JSONArray arr = new JSONArray();
        for (RuleData.Platform p : list) arr.put(toJson(p));
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
                .putString(KEY_EXTRA, arr.toString()).apply();
    }

    // ===== 规则覆盖 =====

    /** 判断一段文本是不是「一屏菜单」（行多、每行都很短），旧版本误抓导航页留下的脏数据靠它识别 */
    public static boolean looksLikeMenu(String s) {
        if (s == null) return false;
        String[] lines = s.split("\n");
        int real = 0, shortN = 0, total = 0;
        for (String l : lines) {
            String t = l.trim();
            if (t.isEmpty()) continue;
            real++;
            total += t.length();
            if (t.length() <= 12) shortN++;
        }
        if (real < 6) return false;
        float avg = (float) total / real;
        return avg < 14f || (float) shortN / real > 0.6f;
    }

    public static Override loadOverride(Context c, String name) {
        try {
            String raw = c.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString(KEY_OV + name, "");
            if (raw == null || raw.isEmpty()) return null;
            JSONObject o = new JSONObject(raw);
            Override ov = new Override();
            JSONArray pts = o.optJSONArray("points");
            ov.points = new String[pts == null ? 0 : pts.length()];
            for (int i = 0; i < ov.points.length; i++) ov.points[i] = pts.optString(i);
            JSONArray secs = o.optJSONArray("sections");
            for (int i = 0; secs != null && i < secs.length(); i++) {
                JSONObject so = secs.optJSONObject(i);
                ov.sections.add(new RuleData.Section(so.optString("title"), so.optString("body")));
            }
            ov.time = o.optString("time", "");
            ov.source = o.optString("source", "");
            if (ov.points.length == 0 && ov.sections.isEmpty()) return null;
            // 旧版本把整页导航菜单当规则写过，这里识别出来直接作废，回退内置
            StringBuilder all = new StringBuilder();
            for (String p : ov.points) all.append(p).append("\n");
            for (RuleData.Section sec : ov.sections) all.append(sec.body).append("\n");
            if (looksLikeMenu(all.toString())) return null;
            return ov;
        } catch (Exception e) {
            return null;
        }
    }

    public static void saveOverride(Context c, String name, Override ov) {
        try {
            JSONObject o = new JSONObject();
            JSONArray pts = new JSONArray();
            for (String p : ov.points) pts.put(p);
            o.put("points", pts);
            JSONArray secs = new JSONArray();
            for (RuleData.Section s : ov.sections) {
                JSONObject so = new JSONObject();
                so.put("title", s.title);
                so.put("body", s.body);
                secs.put(so);
            }
            o.put("sections", secs);
            o.put("time", ov.time);
            o.put("source", ov.source);
            c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
                    .putString(KEY_OV + name, o.toString()).apply();
        } catch (Exception ignore) {}
    }

    /** 用覆盖内容重建平台对象：门槛与分节换成最新规则，其它字段保留 */
    public static RuleData.Platform applyOverride(RuleData.Platform p, Override ov) {
        if (ov == null) return p;
        String[] points = ov.points != null && ov.points.length > 0 ? ov.points : p.points;
        RuleData.Section[] secs = ov.sections != null && !ov.sections.isEmpty()
                ? ov.sections.toArray(new RuleData.Section[0]) : p.sections;
        return new RuleData.Platform(p.emoji, p.name, p.tags, p.intro, p.homeUrl, p.fetchUrl,
                points, secs, p.sources);
    }

    // ===== 候选平台池（内置 10 家之外，发现后按需加入） =====

    public static List<RuleData.Platform> candidates() {
        List<RuleData.Platform> out = new ArrayList<>();
        out.add(cand("🐱", "七猫中文网", new String[]{"免费阅读", "男频", "女频"},
                "七猫免费小说，广告分成模式，新人签约门槛相对友好。",
                "https://www.qimao.com/", "https://author.qimao.com/"));
        out.add(cand("🟢", "豆瓣阅读", new String[]{"付费订阅", "女频", "短篇"},
                "偏文学与类型短篇，编辑推荐制，适合中短篇与出版向作品。",
                "https://read.douban.com/", "https://read.douban.com/help"));
        out.add(cand("🔵", "知乎盐选", new String[]{"付费订阅", "短篇"},
                "盐选专栏与盐言故事，短篇投稿为主，按篇结算。",
                "https://www.zhihu.com/", "https://www.zhihu.com/creator"));
        out.add(cand("🐲", "磨铁中文网", new String[]{"付费订阅", "男频"},
                "老牌付费阅读平台，男频历史、都市、悬疑为主。",
                "https://www.motie.com/", "https://www.motie.com/author"));
        out.add(cand("📖", "掌阅·红薯中文网", new String[]{"付费订阅", "女频"},
                "掌阅体系，女频与出版向作品见长。",
                "https://www.zhangyue.com/", "https://author.zhangyue.com/"));
        out.add(cand("🎬", "爱奇艺文学", new String[]{"付费订阅", "女频", "二次元"},
                "爱奇艺体系，影视改编导向，签约看重改编潜力。",
                "https://wenxue.iqiyi.com/", "https://wenxue.iqiyi.com/"));
        out.add(cand("🌊", "逐浪小说网", new String[]{"付费订阅", "男频"},
                "连尚文学体系，男频玄幻都市为主，全勤门槛较低。",
                "https://www.zhulang.com/", "https://www.zhulang.com/"));
        out.add(cand("🌌", "不可能的世界", new String[]{"付费订阅", "二次元"},
                "轻小说与二次元向，编辑约稿为主。",
                "https://www.bukeneng.com/", "https://www.bukeneng.com/"));
        out.add(cand("🏔", "雁北堂", new String[]{"付费订阅", "男频"},
                "悬疑、灵异、现实题材见长，注重完本质量。",
                "https://www.yanbeitang.com/", "https://www.yanbeitang.com/"));
        out.add(cand("✒️", "晋江文学城·短篇", new String[]{"付费订阅", "女频", "短篇"},
                "晋江短篇与衍生频道，适合同人与短篇试水。",
                "https://www.jjwxc.net/", "https://www.jjwxc.net/"));
        return out;
    }

    private static RuleData.Platform cand(String emoji, String name, String[] tags, String intro,
                                          String home, String fetch) {
        return new RuleData.Platform(emoji, name, tags, intro, home, fetch,
                new String[]{"新发现平台：现行规则还没拉取，点「立即更新」联网抓取，或用「AI 更新」直接生成结构化规则。"},
                new RuleData.Section[]{},
                new RuleData.Source[]{new RuleData.Source(name + " 官网", home)});
    }
}