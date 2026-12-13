package com.novel.writer.drama;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * 短剧分镜生成与导出（移植自文剧工坊 DramaEngine）。
 * 这一版的重点是「连着看」：场与场之间先判关系（承接 / 时间 / 空间 / 时空），
 * 再决定要不要补一个转场镜头、场首怎么交代、上一场的东西怎么带到下一场。
 */
final class DramaGen {

    /** 场与场之间可以拿来当承接物的东西，按优先级 */
    private static final String[][] PROPS = {
            {"灯", "一盏还亮着的灯"},
            {"茶", "半盏凉掉的茶"},
            {"酒", "一只空了的酒碗"},
            {"雨", "檐下没停的雨"},
            {"雪", "窗外积起来的雪"},
            {"剑", "搁在手边的剑"},
            {"刀", "反扣在桌上的刀"},
            {"信", "摊开的那封信"},
            {"药", "煎到一半的药"},
            {"伞", "靠在门边的伞"},
            {"琴", "没合上的琴"},
            {"棋", "下到一半的棋"},
            {"窗", "半开的窗"},
            {"门", "虚掩的门"},
            {"火", "将熄的火盆"},
            {"书", "翻到一半的书"}
    };

    static DramaModel.DramaScript build(String bookTitle, List<DramaModel.Chapter> chapters,
                                        List<DramaModel.Scene> scenes, List<String> characters) {
        DramaModel.DramaScript script = new DramaModel.DramaScript();
        script.title = bookTitle + "·短剧分镜";
        script.characters = characters.subList(0, Math.min(10, characters.size()));
        append(script, bookTitle, chapters, scenes, new HashSet<String>(), 0,
                Math.min(60, scenes.size()));
        return script;
    }

    /** 长书分段续做：接着上一段往后出分镜，人物首现不再重复，镜号继续 */
    static void appendRange(DramaModel.DramaScript script, String bookTitle,
                            List<DramaModel.Chapter> chapters, List<DramaModel.Scene> scenes,
                            int from, int to) {
        Set<String> introduced = new HashSet<>();
        for (DramaModel.Shot s : script.shots) {
            if ("人物首现".equals(s.tag) && s.speaker != null) introduced.add(s.speaker);
        }
        append(script, bookTitle, chapters, scenes, introduced, from, to);
    }

    private static void append(DramaModel.DramaScript script, String bookTitle,
                               List<DramaModel.Chapter> chapters, List<DramaModel.Scene> scenes,
                               Set<String> introduced, int from, int to) {
        Random rnd = new Random(bookTitle.hashCode());
        int no = script.shots.size() + 1;

        for (int idx = from; idx < to; idx++) {
            DramaModel.Scene scene = scenes.get(idx);
            DramaModel.Scene prev = idx > 0 ? scenes.get(idx - 1) : null;
            DramaModel.Scene next = idx + 1 < scenes.size() ? scenes.get(idx + 1) : null;

            String chapterTitle = chapterOf(chapters, scene);
            String head = "第" + scene.index + "场 · " + scene.location + " · "
                    + (scene.dayJump ? jumpWord(scene) + " " + scene.timeHint : scene.timeHint);
            String mood = scene.dialogues.isEmpty() ? "平静" : scene.dialogues.get(0).emotion;
            String atmosphere = atmosphereOf(scene);
            String firstHead = head;

            // 1. 先补「怎么过来的」：同空间连续就不切，换空间 / 跨时间才补转场
            if (prev != null && !"承接".equals(scene.bridge)) {
                add(script, no++, scene, chapterTitle, "转场",
                        transitionVisual(prev, scene),
                        null, null, 3, "过渡",
                        promptOf(samePlace(prev.location, scene.location)
                                ? scene.location + "的时间过渡，" + scene.timeHint + "，" + propOf(scene)
                                : prev.location + "到" + scene.location + "的转场，" + scene.timeHint + "，" + propOf(scene),
                                "转场"),
                        firstHead, "转场");
                firstHead = null;
            }

            // 2. 场首建立镜头，第一句就把上一场的余势接住
            add(script, no++, scene, chapterTitle, "大全景",
                    openingVisual(prev, scene, atmosphere),
                    null, null, 4, mood,
                    promptOf(scene.location + "，" + scene.timeHint + "，" + atmosphere, "大全景"),
                    firstHead, prev == null ? "开场" : "承接");

            // 3. 已经露过脸的先给关系镜头；还没露脸的，等他开口前再交代，别让人凭空出现
            List<String> deferred = new ArrayList<>();
            for (int i = 0; i < Math.min(2, scene.characters.size()); i++) {
                String name = scene.characters.get(i);
                if (!introduced.contains(name)) {
                    deferred.add(name);
                    continue;
                }
                String shot = i == 0
                        ? "缓推，" + name + "立在" + scene.location + "里，" + actionOf(mood, idx)
                        + "；背景压暗，人占画面左侧三分之一"
                        : "过肩，从" + scene.characters.get(0) + "的肩线越过，看" + name + "在" + scene.location
                        + "里的反应，" + actionOf(mood, idx + 1) + "；侧逆光勾轮廓";
                add(script, no++, scene, chapterTitle, "中景", shot,
                        name, null, 3, mood,
                        promptOf(name + "在" + scene.location + "，" + mood + "，中景，人物关系镜头", "中景"),
                        null, "");
            }

            // 4. 对白：说话人对切，换人开口先给听的人半个反应，谈话才连得上
            if (!scene.dialogues.isEmpty()) {
                List<DramaModel.Dialogue> picked = pickDialogues(scene.dialogues, 12);
                String lastSpeaker = null;
                for (int i = 0; i < picked.size(); i++) {
                    DramaModel.Dialogue d = picked.get(i);
                    // 第一次开口的人，先给一个介绍镜，再接他的话
                    if (d.speaker != null && !"旁白".equals(d.speaker) && !introduced.contains(d.speaker)) {
                        introduced.add(d.speaker);
                        add(script, no++, scene, chapterTitle, "中景·首现",
                                introShot(d.speaker, scene, d.emotion, i), d.speaker, null, 3, d.emotion,
                                promptOf(d.speaker + "在" + scene.location + "第一次入画，中景", "中景"),
                                null, "人物首现");
                    }
                    boolean bothOnScreen = lastSpeaker != null && !"旁白".equals(lastSpeaker)
                            && !"旁白".equals(d.speaker) && !lastSpeaker.equals(d.speaker);
                    String size = bothOnScreen ? "近景·反打" : (i % 2 == 0 ? "近景" : "特写");
                    String visual;
                    if ("旁白".equals(d.speaker)) {
                        visual = "画外声先起，说话的人还没入画，" + scene.location + "里的一处细节被放大："
                                + slice(d.line, 20) + "；画面只给声音、半个背影和一截光";
                    } else if (bothOnScreen) {
                        visual = "过肩反打，先给" + lastSpeaker + "半个反应（" + d.emotion + "还没退），"
                                + "再摇回" + d.speaker + "开口；" + frameCue(i) + "，" + scene.location + "虚在后景";
                    } else if ("特写".equals(size)) {
                        visual = d.speaker + "的眼睛填满画面，" + d.emotion + "，" + frameCue(i)
                                + "；" + scene.location + "虚成一片光斑";
                    } else {
                        visual = d.speaker + "在" + scene.location + "开口，" + frameCue(i)
                                + "，胸口以上入画，" + d.emotion + "写在眉眼里";
                    }
                    int secs = clamp((int) Math.round(d.line.length() / 5.0), 2, 9);
                    add(script, no++, scene, chapterTitle, size, visual,
                            "旁白".equals(d.speaker) ? "画外" : d.speaker, d.line, secs, d.emotion,
                            promptOf(scene.location + "，" + d.emotion + "情绪，"
                                    + (size.startsWith("特写") ? "人物近景特写" : "半身近景"), "近景"),
                            null, "");
                    lastSpeaker = d.speaker;
                }
            } else if (!scene.paragraphs.isEmpty()) {
                String para = scene.paragraphs.get(0);
                if (!para.isEmpty()) {
                    add(script, no++, scene, chapterTitle, "中近景", "旁白：" + slice(para, 46),
                            null, slice(para, 46), clamp((int) Math.round(para.length() / 8.0), 3, 9),
                            mood, promptOf(scene.location + "，叙事性旁白镜头", "中近景"), null, "");
                }
            }

            // 在场但一句没说的人，也要有一次交代
            for (String name : deferred) {
                if (introduced.contains(name)) continue;
                introduced.add(name);
                add(script, no++, scene, chapterTitle, "中景·首现",
                        introShot(name, scene, mood, 1), name, null, 3, mood,
                        promptOf(name + "在" + scene.location + "第一次入画，中景", "中景"),
                        null, "人物首现");
            }

            // 5. 收尾：落在这一场留下的东西上，再往下一场的方向带一下
            add(script, no++, scene, chapterTitle, "空镜",
                    closingVisual(scene, next, idx),
                    null, null, 3, "余韵",
                    promptOf(scene.location + "空镜，" + scene.timeHint + "，" + propOf(scene) + "，情绪收尾", "空镜"),
                    null, "");
        }

        int scenes2 = 0;
        int total = 0;
        for (DramaModel.Shot s : script.shots) {
            if (!s.head.isEmpty()) scenes2++;
            total += s.seconds;
        }
        script.sceneCount = scenes2;
        script.totalSeconds = total;
    }

    private static String chapterOf(List<DramaModel.Chapter> chapters, DramaModel.Scene scene) {
        for (DramaModel.Chapter c : chapters) {
            if (c.index == scene.chapterIndex) return c.title;
        }
        return "第" + (scene.chapterIndex + 1) + "章";
    }

    /** 长场次也只取头尾，别把这一场最后的转折丢掉 */
    private static List<DramaModel.Dialogue> pickDialogues(List<DramaModel.Dialogue> all, int max) {
        if (all.size() <= max) return all;
        List<DramaModel.Dialogue> out = new ArrayList<>(all.subList(0, max - 2));
        out.addAll(all.subList(all.size() - 2, all.size()));
        return out;
    }

    // ================= 场与场的接力 =================

    private static String transitionVisual(DramaModel.Scene prev, DramaModel.Scene cur) {
        String who = cur.characters.isEmpty() ? "" : cur.characters.get(0);
        String jump = jumpWord(cur);
        if ("时间".equals(cur.bridge)) {
            return "同一机位不切，光影从" + prev.timeHint + "推到" + cur.timeHint + "，"
                    + propOf(cur) + "边上的人影挪了位置；字幕「" + jump + "」";
        }
        if ("空间".equals(cur.bridge)) {
            return (who.isEmpty() ? "空镜跟移，脚步" : who) + "从" + prev.location + "到" + cur.location
                    + "，" + moveOf(cur.location) + "；新场的声音先于画面进来";
        }
        return "空镜，" + prev.location + "的" + prev.timeHint + "收在画外，"
                + (who.isEmpty() ? "脚步" : who + "的脚步") + "一路带到" + cur.location
                + "，天色已经是" + cur.timeHint + "；字幕「" + jump + "」";
    }

    private static String openingVisual(DramaModel.Scene prev, DramaModel.Scene cur, String atmosphere) {
        if (prev == null) return cur.timeHint + "，" + cur.location + "。" + atmosphere;
        if ("承接".equals(cur.bridge)) {
            return "紧接上一场，同一盏光还压在" + cur.location + "里，" + propOf(prev)
                    + "没挪地方，人也没有走开；" + atmosphere;
        }
        if ("时间".equals(cur.bridge)) {
            return "时间往前推了一段，" + cur.location + "里换了光，" + propOf(cur)
                    + "已经换过一遍，人还坐在原处；" + atmosphere;
        }
        if ("空间".equals(cur.bridge)) {
            return "换了地方，" + cur.location + "的" + envOf(cur.location) + "先入画；" + atmosphere;
        }
        return cur.location + "，如今是" + cur.timeHint + "，" + envOf(cur.location) + "比先前冷了一层；" + atmosphere;
    }

    private static String closingVisual(DramaModel.Scene s, DramaModel.Scene next, int i) {
        String prop = propOf(s);
        String base;
        switch (i % 3) {
            case 1:
                base = "镜头停在" + s.location + "的" + prop + "上，人已经出了画，只剩一点余温";
                break;
            case 2:
                base = "焦点往" + prop + "上推，背景的人影虚掉，声音先退下去";
                break;
            default:
                base = "画面从" + s.location + "慢慢抬起，留下" + prop + "和一截空着的光";
                break;
        }
        if (next != null && !"承接".equals(next.bridge)) {
            base += "；机位顺势往" + next.location + "的方向带过去，接下一场";
        } else if (next != null) {
            base += "；下一场还是这里，光不用换";
        }
        return base;
    }

    private static String jumpWord(DramaModel.Scene s) {
        String t = s.paragraphs.isEmpty() ? "" : s.paragraphs.get(0);
        if (t.contains("次日") || t.contains("第二天") || t.contains("翌日")) return "次日";
        if (t.contains("三日后") || t.contains("三天后")) return "三日后";
        if (t.contains("数日后") || t.contains("几天后")) return "数日后";
        if (t.contains("半月后")) return "半月后";
        if (t.contains("半年后")) return "半年后";
        if (t.contains("一年后") || t.contains("多年后")) return "一年后";
        if (t.contains("当晚") || t.contains("当夜")) return "当夜";
        return "稍后";
    }

    private static String moveOf(String location) {
        if (location == null) return "一路走过去";
        if (contains(location, "街", "巷", "城", "市", "集", "路")) return "穿过街口，脚步与街声一起推进";
        if (contains(location, "屋", "房", "殿", "厅", "堂", "室", "楼", "阁", "院")) return "推门而入，门轴声先响";
        if (contains(location, "山", "林", "谷", "坡", "崖")) return "沿山道走上去，风声先换";
        if (contains(location, "河", "湖", "海", "渡", "船")) return "沿水边走过来，水声一路跟着";
        return "一路走过去，身后的动静慢慢淡掉";
    }

    private static String envOf(String location) {
        if (location == null) return "人声";
        if (contains(location, "街", "巷", "城", "市", "集")) return "街声与脚步";
        if (contains(location, "屋", "房", "殿", "厅", "堂", "室", "楼", "阁", "院")) return "门轴声与屋里的回响";
        if (contains(location, "山", "林", "谷")) return "风穿过树叶的声音";
        if (contains(location, "河", "湖", "海", "渡")) return "水声";
        return "人声";
    }

    private static boolean samePlace(String a, String b) {
        if (a == null || b == null) return false;
        String x = a.replace("未标注地点", "").trim();
        String y = b.replace("未标注地点", "").trim();
        return !x.isEmpty() && !y.isEmpty() && (x.equals(y) || x.contains(y) || y.contains(x));
    }

    private static boolean contains(String s, String... keys) {
        for (String k : keys) if (s.contains(k)) return true;
        return false;
    }

    /** 这一场里最该留在画面上的那件东西 */
    private static String propOf(DramaModel.Scene scene) {
        StringBuilder all = new StringBuilder();
        for (int i = 0; i < Math.min(4, scene.paragraphs.size()); i++) all.append(scene.paragraphs.get(i));
        for (DramaModel.Dialogue d : scene.dialogues) all.append(d.line);
        String text = all.toString();
        boolean rainStopped = contains(text, "雨停", "雨住", "雨歇");
        boolean snowStopped = contains(text, "雪停", "雪住");
        for (String[] row : PROPS) {
            if ("雨".equals(row[0]) && rainStopped) continue;
            if ("雪".equals(row[0]) && snowStopped) continue;
            if (text.contains(row[0])) return row[1];
        }
        return "一截空着的光";
    }

    private static String positionOf(int i) {
        return i == 0 ? "靠里的位置，身后是唯一的出口" : "侧边，半张脸落在暗处";
    }

    private static void add(DramaModel.DramaScript script, int no, DramaModel.Scene scene, String chapterTitle,
                            String size, String visual, String speaker, String line, int seconds,
                            String mood, String prompt, String head, String tag) {
        DramaModel.Shot s = new DramaModel.Shot();
        s.no = no;
        s.sceneNo = scene.index;
        s.chapterTitle = chapterTitle;
        s.size = size;
        s.visual = visual;
        s.speaker = speaker;
        s.line = line;
        s.seconds = seconds;
        s.mood = mood;
        s.prompt = prompt;
        s.head = head == null ? "" : head;
        s.tag = tag == null ? "" : tag;
        script.shots.add(s);
    }

    private static String introShot(String name, DramaModel.Scene scene, String mood, int i) {
        return "第一次正式入画，" + name + "的年纪、衣着与身份一眼看清，站在" + scene.location
                + "的" + positionOf(i) + "，" + actionOf(mood, i) + "；构图留出与在场者的距离";
    }

    /** 情绪落到具体动作，避免每场都写“站着、肩线绷着” */
    private static String actionOf(String mood, int i) {
        String base;
        if (mood == null) base = "神情不动，先看向别处";
        else switch (mood) {
            case "温软": base = "目光落在某处，很轻，指尖碰了碰袖口"; break;
            case "悲伤": base = "低着头，睫毛压着眼底的湿"; break;
            case "冷厉": base = "下颌线紧着，眼神钉在一个点上"; break;
            case "惊惶": base = "肩背绷起来，指节泛白"; break;
            case "坚决": base = "把手按在桌沿，指节用力到发白"; break;
            default: base = "手里的事停了一下，先看向门口"; break;
        }
        if (i % 3 == 1) return base + "，肩膀没有动";
        if (i % 3 == 2) return "先看一眼别处，再收回来，" + base;
        return base;
    }

    /** 交代机位与遮挡，让相邻两个镜头不撞 */
    private static String frameCue(int i) {
        switch (i % 4) {
            case 1: return "从门框后侧取景，前沿有虚化的门楞";
            case 2: return "低机位仰拍，顶光压下来";
            case 3: return "窗光在脸的左半边，右半边沉进暗里";
            default: return "正打，浅景深，背景两盏灯散成光点";
        }
    }

    private static String atmosphereOf(DramaModel.Scene scene) {
        String p = scene.paragraphs.isEmpty() ? "" : scene.paragraphs.get(0);
        if (p.contains("雨停") || p.contains("雨住") || p.contains("雨歇"))
            return "雨刚停，地面还亮着一层水";
        if (p.contains("雨")) return "雨声贴着屋檐走，空气里全是湿的";
        if (p.contains("雪")) return "雪落得很轻，落在地上就没有了";
        if (p.contains("风")) return "风从巷口穿过来，带着凉意";
        if (p.contains("灯")) return "灯光是暖的，人是冷的";
        if (p.contains("夜")) return "夜色压下来，只剩下轮廓";
        return "空气安静，像有什么正在酝酿";
    }

    static String promptOf(String content, String size) {
        return "电影感，" + content + "，" + size + "，9:16 竖屏，冷调柔光，浅景深，真实质感，无文字";
    }

    private static String slice(String text, int max) {
        if (text == null) return "";
        return text.length() <= max ? text : text.substring(0, max) + "…";
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    static String formatDuration(int seconds) {
        int m = seconds / 60;
        int s = seconds % 60;
        if (m > 0) return m + "分" + (s < 10 ? "0" + s : String.valueOf(s)) + "秒";
        return s + "秒";
    }

    static String toMarkdown(DramaModel.DramaScript d) {
        StringBuilder sb = new StringBuilder();
        sb.append("# ").append(d.title).append("\n\n");
        sb.append("> 共 ").append(d.shots.size()).append(" 个镜头 · ").append(d.sceneCount)
                .append(" 场 · 预计 ").append(formatDuration(d.totalSeconds)).append("\n\n");
        String lastChapter = "";
        for (DramaModel.Shot s : d.shots) {
            if (!s.chapterTitle.equals(lastChapter)) {
                lastChapter = s.chapterTitle;
                sb.append("\n## ").append(s.chapterTitle).append("\n\n");
            }
            if (s.head != null && !s.head.isEmpty()) {
                sb.append("\n### ").append(s.head).append("\n\n");
            }
            sb.append("**").append(s.no).append(" ｜ ").append(s.size)
                    .append(s.tag == null || s.tag.isEmpty() ? "" : " · " + s.tag)
                    .append(" ｜ ").append(s.seconds).append("s ｜ ").append(s.mood).append("**  \n");
            sb.append("画面：").append(s.visual).append("  \n");
            if (s.line != null && !s.line.isEmpty()) {
                sb.append("台词").append(s.speaker != null ? "（" + s.speaker + "）" : "（旁白）")
                        .append("：").append(s.line).append("  \n");
            }
            sb.append("提示词：").append(s.prompt).append("\n\n");
        }
        return sb.toString();
    }

    static void applyPolish(DramaModel.DramaScript script, java.util.Map<Integer, String> patch) {
        if (patch == null || patch.isEmpty()) return;
        for (DramaModel.Shot s : script.shots) {
            String v = patch.get(s.no);
            if (v != null && !v.isEmpty()) s.visual = v;
        }
    }

    private DramaGen() {}
}
