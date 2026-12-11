package com.novel.writer;

/**
 * 全局 AI Skill 库：用户在「AI 设置」里一键安装/卸载的全局规则包。
 * 安装后，每条 AI 请求的 system 都会被前置一段「全局规则」，对写书、分段改写、公文、训练、拆书、对话全部生效。
 *
 * 注入点：ApiClient.chatV3 / chatStreamV2 最底层，不绕开任何调用方。
 */
public class SkillLibrary {

    public static class Preset {
        public final String id, name, desc, content;
        public Preset(String id, String name, String desc, String content) {
            this.id = id; this.name = name; this.desc = desc; this.content = content;
        }
    }

    /** 内置预置 Skill：每条都写得短，避免把每次请求撑爆 */
    public static final Preset[] PRESETS = new Preset[]{
            new Preset("deai", "去AI味",
                    "不用「不是…而是…」句式、不用工整排比结尾、不空泛抒情、不上帝视角预知；用具体动作/对话/细节落地。",
                    "【全局规则·去AI味】输出严禁使用「不是……而是……」句式；严禁工整排比结尾；严禁空泛抒情与上帝视角预知；用具体动作、对话、五感细节把句子落地。"),
            new Preset("fanqie", "番茄爽点节奏",
                    "快节奏、章末钩子、对话短平快，少大段心理独白。",
                    "【全局规则·番茄爽点节奏】保持快节奏，每 300 字左右给一个小爽点或冲突；对话短平快，少大段心理独白堆砌；章末必须留钩子。"),
            new Preset("qingwen", "轻文艺细腻",
                    "文字克制干净，一个精准比喻，情绪留白。",
                    "【全局规则·轻文艺细腻】文字克制干净，善用五感细节，一段最多一个精准比喻，不堆辞藻；情绪留白，不直白说破。"),
            new Preset("duibai", "对白克制",
                    "对话符合身份情绪，一句一行，潜台词靠动作交代。",
                    "【全局规则·对白克制】对话符合人物身份与当下情绪，一句一行；删除书面腔解释性对白，潜台词靠动作与物件交代。"),
            new Preset("huamian", "画面感镜头",
                    "先落点再铺陈，光影/声音/气味具体可感。",
                    "【全局规则·画面感】场景按镜头语言写：先落到一个具体位置，再铺开；光影、声音、气味、温度至少给一个具体细节；避免形容词堆砌。"),
            new Preset("gongwen", "公文严谨",
                    "规范书面语、分条列项、数字准确、不带文学修辞。",
                    "【全局规则·公文严谨】使用规范书面语，条理分条，数字与称谓准确，不带感情色彩与文学修辞，结论先行。"),
    };

    public static Preset find(String id) {
        for (Preset p : PRESETS) if (p.id.equals(id)) return p;
        return null;
    }

    /** 当前设置里是否安装了某个预置 */
    public static boolean isEnabled(String id) {
        String en = AppState.get().settings.skillsEnabled;
        if (en == null || en.isEmpty()) return false;
        for (String s : en.split(",")) {
            if (id.equals(s.trim())) return true;
        }
        return false;
    }

    /** 切换安装/卸载，返回切换后是否已安装 */
    public static boolean toggle(String id) {
        StringBuilder sb = new StringBuilder();
        boolean nowEnabled = false;
        String en = AppState.get().settings.skillsEnabled;
        if (en != null && !en.isEmpty()) {
            for (String s : en.split(",")) {
                String t = s.trim();
                if (t.isEmpty()) continue;
                if (t.equals(id)) { nowEnabled = true; continue; }
                if (sb.length() > 0) sb.append(",");
                sb.append(t);
            }
        }
        if (!nowEnabled) {
            if (sb.length() > 0) sb.append(",");
            sb.append(id);
            nowEnabled = true;
        }
        AppState.get().settings.skillsEnabled = sb.toString();
        return nowEnabled;
    }

    /** 已安装的预置 Skill 简称列表（用于设置页 / 对话页常驻展示） */
    public static java.util.List<String> installedNames() {
        java.util.List<String> list = new java.util.ArrayList<>();
        for (Preset p : PRESETS) {
            if (isEnabled(p.id)) list.add(p.name);
        }
        for (Imported im : imported()) {
            if (im.on) list.add(im.name);
        }
        AppState.Settings s = AppState.get().settings;
        if (s.customSkillOn && s.customSkill != null && !s.customSkill.trim().isEmpty()) {
            list.add("自定义规则");
        }
        return list;
    }

    /** 已安装数量（含自定义规则） */
    public static int installedCount() {
        return installedNames().size();
    }

    /** 一行摘要：如「去AI味 · 番茄爽点节奏」；未安装返回「未安装」 */
    public static String summary() {
        java.util.List<String> names = installedNames();
        if (names.isEmpty()) return "未安装";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < names.size(); i++) {
            if (i > 0) sb.append(" · ");
            sb.append(names.get(i));
        }
        return sb.toString();
    }

    /** 一键卸载全部预置 + 关闭自定义，返回被卸载数量 */
    public static int clearAll() {
        int n = installedCount();
        AppState.get().settings.skillsEnabled = "";
        AppState.get().settings.customSkillOn = false;
        java.util.List<Imported> list = imported();
        for (Imported im : list) im.on = false;
        persistImported(list);
        return n;
    }

    // ================= 从 GitHub / 网址导入的 Skill =================

    /** 导入项：name / 正文（SKILL.md 内容）/ 是否启用 */
    public static class Imported {
        public String name = "";
        public String content = "";
        public boolean on = true;
        /** 随包落盘的参数文件数（.py / .json 等，仅留存，客户端不执行） */
        public int files = 0;
    }

    /** 读出全部导入项（按保存顺序） */
    public static java.util.List<Imported> imported() {
        java.util.List<Imported> out = new java.util.ArrayList<>();
        String raw = AppState.get().settings.importedSkills;
        if (raw == null || raw.trim().isEmpty()) return out;
        try {
            org.json.JSONArray arr = new org.json.JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                org.json.JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                Imported im = new Imported();
                im.name = o.optString("name", "");
                im.content = o.optString("content", "");
                im.on = o.optBoolean("on", true);
                im.files = o.optInt("files", 0);
                if (!im.content.trim().isEmpty()) out.add(im);
            }
        } catch (Exception ignore) { }
        return out;
    }

    /** 写回导入项列表 */
    public static void persistImported(java.util.List<Imported> list) {
        try {
            org.json.JSONArray arr = new org.json.JSONArray();
            for (Imported im : list) {
                arr.put(new org.json.JSONObject().put("name", im.name).put("content", im.content)
                        .put("on", im.on).put("files", im.files));
            }
            AppState.get().settings.importedSkills = arr.toString();
        } catch (Exception ignore) { }
    }

    /** 新增或覆盖同名导入项 */
    public static void addImported(String name, String content) {
        addImported(name, content, 0);
    }

    public static void addImported(String name, String content, int files) {
        java.util.List<Imported> list = imported();
        for (Imported im : list) {
            if (im.name.equals(name)) {
                im.content = content;
                im.on = true;
                im.files = files;
                persistImported(list);
                return;
            }
        }
        Imported im = new Imported();
        im.name = name;
        im.content = content;
        im.on = true;
        im.files = files;
        list.add(im);
        persistImported(list);
    }

    public static void removeImported(String name) {
        java.util.List<Imported> list = imported();
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).name.equals(name)) { list.remove(i); break; }
        }
        persistImported(list);
    }

    public static void toggleImported(String name, boolean on) {
        java.util.List<Imported> list = imported();
        for (Imported im : list) if (im.name.equals(name)) im.on = on;
        persistImported(list);
    }

    /** 从网址抓取 Skill 正文；返回 {name, content}，失败抛异常 */
    public static String[] fetchSkill(String url) throws Exception {
        String u = url == null ? "" : url.trim();
        if (u.isEmpty()) throw new Exception("链接为空");
        // 纯 owner/repo 也能用
        if (!u.startsWith("http")) {
            String[] seg = u.replace("https://", "").replace("http://", "").split("/");
            if (seg.length >= 2) u = "https://github.com/" + seg[0] + "/" + seg[1];
        }
        java.util.List<String> candidates = new java.util.ArrayList<String>();
        if (u.contains("github.com") && !u.contains("raw.githubusercontent.com")) {
            String path = u.substring(u.indexOf("github.com/") + "github.com/".length());
            String[] seg = path.split("/");
            if (seg.length >= 2) {
                String owner = seg[0], repo = seg[1].replace(".git", "");
                if (seg.length >= 5 && "blob".equals(seg[2])) {
                    StringBuilder p = new StringBuilder();
                    for (int i = 4; i < seg.length; i++) {
                        if (p.length() > 0) p.append("/");
                        p.append(seg[i]);
                    }
                    candidates.add("https://raw.githubusercontent.com/" + owner + "/" + repo + "/" + seg[3] + "/" + p);
                } else {
                    String branch = (seg.length >= 4 && ("tree".equals(seg[2]) || "blob".equals(seg[2]))) ? seg[3] : "HEAD";
                    String base = "https://raw.githubusercontent.com/" + owner + "/" + repo + "/" + branch + "/";
                    if (seg.length >= 5 && !"tree".equals(seg[2]) && !"blob".equals(seg[2])) {
                        StringBuilder p = new StringBuilder();
                        for (int i = 2; i < seg.length; i++) {
                            if (p.length() > 0) p.append("/");
                            p.append(seg[i]);
                        }
                        candidates.add(base.replace(branch + "/", "HEAD/") + p);
                    }
                    candidates.add(base + "SKILL.md");
                    candidates.add(base + "skill.md");
                    candidates.add(base + "README.md");
                }
            }
        }
        candidates.add(u);
        Exception last = null;
        for (String c : candidates) {
            try {
                String body = httpGet(c);
                if (body == null) continue;
                String t = body.trim();
                if (t.length() < 20) continue;
                if (t.startsWith("{") && t.contains("\"message\"")) continue; // GitHub API 报错体
                if (t.startsWith("404") || t.contains("404: Not Found")) continue;
                return new String[]{ nameOf(t, c), normalizeSkill(t) };
            } catch (Exception e) { last = e; }
        }
        throw (last != null ? last : new Exception("抓取失败：链接不可用或不是 Skill 文件"));
    }

    /** 从正文首个 # 标题或 frontmatter name 取名字，兜底用文件名 */
    private static String nameOf(String text, String url) {
        String fm = null;
        if (text.startsWith("---")) {
            int end = text.indexOf("\n---", 3);
            if (end > 0) {
                String head = text.substring(3, end);
                for (String ln : head.split("\n")) {
                    String s = ln.trim();
                    if (s.startsWith("name:")) {
                        fm = s.substring(5).trim().replace("\"", "").replace("'", "");
                        break;
                    }
                }
            }
        }
        if (fm != null && !fm.isEmpty()) return clip(fm, 20);
        for (String ln : text.split("\n")) {
            String s = ln.trim();
            if (s.startsWith("#")) {
                String nm = s.replace("#", "").trim();
                if (!nm.isEmpty()) return clip(nm, 20);
            }
            if (!s.isEmpty() && !s.startsWith("---")) break;
        }
        String last = url.substring(url.lastIndexOf('/') + 1);
        if (last.endsWith(".md")) last = last.substring(0, last.length() - 3);
        if (last.isEmpty() || last.equals("HEAD")) last = "导入的 Skill";
        return clip(last, 20);
    }

    /** 去掉 frontmatter，压掉多余空行，并限制长度（避免每次请求过度吃 token） */
    private static String normalizeSkill(String text) {
        String t = text;
        if (t.startsWith("---")) {
            int end = t.indexOf("\n---", 3);
            if (end > 0) t = t.substring(end + 4);
        }
        t = t.replace("\r", "");
        t = t.replaceAll("\n{3,}", "\n\n").trim();
        if (t.length() > 4000) t = t.substring(0, 4000) + "\n（内容过长已截断）";
        return t;
    }

    private static String clip(String s, int max) {
        return s.length() > max ? s.substring(0, max) : s;
    }

    private static String httpGet(String url) throws Exception {
        java.net.HttpURLConnection conn = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(20000);
        conn.setRequestProperty("User-Agent", "NovelWriter/1.0");
        conn.setInstanceFollowRedirects(true);
        int code = conn.getResponseCode();
        if (code != 200) { conn.disconnect(); return null; }
        java.io.BufferedReader rd = new java.io.BufferedReader(
                new java.io.InputStreamReader(conn.getInputStream(), "UTF-8"));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = rd.readLine()) != null) sb.append(line).append("\n");
        rd.close();
        conn.disconnect();
        return sb.toString();
    }

    /**
     * 拼成全局 system 前置段。无任何已安装项时返回空串。     * 顺序：已安装预置（按 PRESETS 数组顺序）→ 自定义 Skill（若开启）。
     */
    public static String overlay() {
        return overlayFor("");
    }

    /** 带上下文的规则拼装：公文类请求不注入投稿目标，避免把网文平台要求套进公文 */
    public static String overlayFor(String system) {
        AppState.Settings s = AppState.get().settings;
        StringBuilder sb = new StringBuilder();
        for (Preset p : PRESETS) {
            if (isEnabled(p.id)) {
                if (sb.length() > 0) sb.append("\n");
                sb.append(p.content);
            }
        }
        for (Imported im : imported()) {
            if (im.on) {
                if (sb.length() > 0) sb.append("\n");
                sb.append("【全局规则·").append(im.name).append("】").append(compact(im.content));
            }
        }
        AppState.Settings st = AppState.get().settings;
        if (st.customSkillOn && st.customSkill != null && !st.customSkill.trim().isEmpty()) {
            if (sb.length() > 0) sb.append("\n");
            sb.append("【全局规则·自定义】").append(st.customSkill.trim());
        }
        String tp = isOfficialDoc(system) ? "" : targetRuleBlock();
        if (!tp.isEmpty()) {
            if (sb.length() > 0) sb.append("\n");
            sb.append(tp);
        }
        // 上一轮 Skill 质检挑出的问题：让模型看到自己的问题，下一轮主动避开
        try {
            String note = SkillPipeline.lastCheckNote(AppState.appContext);
            if (note != null && !note.trim().isEmpty()) {
                if (sb.length() > 0) sb.append("\n");
                sb.append("【上一轮质检未通过】").append(note.trim())
                  .append("\n本次输出必须逐条规避这些具体问题，不要重复同样的错。");
            }
        } catch (Throwable ignore) {
        }
        if (sb.length() == 0) return "";
        // 约束收口：多份规则叠加时明确优先级，避免 AI 只挑一条执行或干脆忽略
        sb.append("\n【执行要求】以上全局规则").append(tp.isEmpty() ? "" : "与投稿目标")
          .append("在本次输出中必须全部遵守：逐条落实到句子层面，不得只在开头声明；")
          .append("多条规则冲突时以更具体、更靠后的一条为准；正文里不得复述这些规则本身。");
        String out = sb.toString();
        if (out.length() > 16000) {
            out = out.substring(0, 15600) + "\n…（规则总长超限，后段已省略，可在 AI 设置里停用部分 Skill）";
        }
        return out;
    }

    /**
     * 单条规则压缩：短的原样返回；长的保留开头（规则定义、流程）与结尾（脚本用法、检查清单），
     * 中段用一行标注省略。避免旧版一刀切尾部，把「怎么用脚本」这类收口内容整段丢掉。
     */
    private static String compact(String content) {
        String c = content == null ? "" : content.trim();
        if (c.length() <= 9000) return c;
        int head = 6000;
        String headPart = c.substring(0, head);
        StringBuilder idx = new StringBuilder();
        idx.append("\n…（正文过长，以下为后半部分的章节索引，正文细则详见标题）\n");
        int n = 0;
        for (String line : c.substring(head).split("\n")) {
            String t = line.trim();
            if (t.startsWith("## ") && t.length() < 60) {
                idx.append(t).append("\n");
                if (++n >= 24) break;
            }
        }
        int tailStart = Math.max(head, c.length() - 3000);
        return headPart + idx.toString() + "\n…（结尾续）\n" + c.substring(tailStart);
    }

    /** 投稿目标平台规则段：在投稿规则页选定后，自动注入所有 AI 请求，写作/改写/对话/训练一起对齐 */
    public static String targetRuleBlock() {
        String name = AppState.get().settings.targetPlatform;
        if (name == null || name.trim().isEmpty()) return "";
        for (RuleData.Platform p : RuleData.all()) {
            if (!p.name.equals(name)) continue;
            StringBuilder sb = new StringBuilder();
            sb.append("【投稿目标·").append(p.name).append("】当前主投平台，输出要对齐它当下的要求：");
            int n = 0;
            if (p.points != null) for (String pt : p.points) {
                if (n >= 4) break;
                sb.append("\n· ").append(pt);
                n++;
            }
            return sb.toString();
        }
        return "";
    }

    private static boolean isOfficialDoc(String system) {
        if (system == null) return false;
        return system.contains("公文") || system.contains("请示") || system.contains("通知")
                || system.contains("报告") || system.contains("批复");
    }

    /** 把全局规则前置到原始 system 上；空前置则原样返回 */
    public static String apply(String system) {
        String ov = overlayFor(system);
        if (ov == null || ov.isEmpty()) return system;
        return ov + "\n\n" + (system == null ? "" : system);
    }
}
