package com.novel.writer.drama;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** 短剧分镜生成与导出（移植自文剧工坊 DramaEngine） */
final class DramaGen {

    private static final String[] CLOSING = {
            "镜头缓缓拉开，轮廓隐进光里",
            "画面定格一拍，再缓缓淡出",
            "焦点逐渐虚化，只剩呼吸声"
    };

    static DramaModel.DramaScript build(String bookTitle, List<DramaModel.Chapter> chapters,
                                        List<DramaModel.Scene> scenes, List<String> characters) {
        DramaModel.DramaScript script = new DramaModel.DramaScript();
        script.title = bookTitle + "·短剧分镜";
        script.characters = characters.subList(0, Math.min(10, characters.size()));
        Random rnd = new Random(bookTitle.hashCode());

        List<DramaModel.Scene> chosen = scenes.subList(0, Math.min(60, scenes.size()));
        int no = 1;
        for (DramaModel.Scene scene : chosen) {
            String chapterTitle = "第" + (scene.chapterIndex + 1) + "章";
            for (DramaModel.Chapter c : chapters) {
                if (c.index == scene.chapterIndex) { chapterTitle = c.title; break; }
            }
            String mood = scene.dialogues.isEmpty() ? "平静" : scene.dialogues.get(0).emotion;
            String atmosphere = atmosphereOf(scene);

            add(script, no++, scene, chapterTitle, "大全景",
                    scene.timeHint + "，" + scene.location + "。" + atmosphere,
                    null, null, 4, mood,
                    promptOf(scene.location + "，" + scene.timeHint + "，" + atmosphere, "大全景"));

            for (int i = 0; i < Math.min(2, scene.characters.size()); i++) {
                String name = scene.characters.get(i);
                String shot = i == 0
                        ? "缓推，" + name + "立在" + scene.location + "里，" + actionOf(mood) + "；背景压暗，人占画面左侧三分之一"
                        : "过肩，从" + scene.characters.get(0) + "的肩线越过，看" + name + "在" + scene.location
                        + "里的反应，" + actionOf(mood) + "；侧逆光勾轮廓";
                add(script, no++, scene, chapterTitle, "中景", shot,
                        name, null, 3, mood,
                        promptOf(name + "在" + scene.location + "，" + mood + "，中景，人物关系镜头", "中景"));
            }

            if (!scene.dialogues.isEmpty()) {
                int n = Math.min(8, scene.dialogues.size());
                for (int i = 0; i < n; i++) {
                    DramaModel.Dialogue d = scene.dialogues.get(i);
                    String size = (i % 2 == 0) ? "近景" : "特写";
                    String visual;
                    if ("旁白".equals(d.speaker)) {
                        visual = "旁白落下，" + scene.location + "的细节被放大：" + slice(d.line, 22)
                                + "；画面只留物件与一手之距的光";
                    } else if ("特写".equals(size)) {
                        visual = d.speaker + "的眼睛填满画面，" + d.emotion + "，" + frameCue(i)
                                + "；" + scene.location + "虚成一片光斑";
                    } else {
                        visual = d.speaker + "在" + scene.location + "开口，" + frameCue(i)
                                + "，胸口以上入画，" + d.emotion + "写在眉眼里";
                    }
                    int secs = clamp((int) Math.round(d.line.length() / 5.0), 2, 8);
                    add(script, no++, scene, chapterTitle, size, visual,
                            "旁白".equals(d.speaker) ? null : d.speaker, d.line, secs, d.emotion,
                            promptOf(scene.location + "，" + d.emotion + "情绪，"
                                    + ("特写".equals(size) ? "人物近景特写" : "半身近景"), size));
                }
            } else if (!scene.paragraphs.isEmpty()) {
                String para = scene.paragraphs.get(0);
                if (!para.isEmpty()) {
                    add(script, no++, scene, chapterTitle, "中近景", "旁白：" + slice(para, 46),
                            null, slice(para, 46), clamp((int) Math.round(para.length() / 8.0), 3, 9),
                            mood, promptOf(scene.location + "，叙事性旁白镜头", "中近景"));
                }
            }

            add(script, no++, scene, chapterTitle, "空镜",
                    CLOSING[rnd.nextInt(CLOSING.length)], null, null, 3, "余韵",
                    promptOf(scene.location + "空镜，" + scene.timeHint + "，情绪收尾", "空镜"));
        }

        script.sceneCount = chosen.size();
        int total = 0;
        for (DramaModel.Shot s : script.shots) total += s.seconds;
        script.totalSeconds = total;
        return script;
    }

    private static void add(DramaModel.DramaScript script, int no, DramaModel.Scene scene, String chapterTitle,
                            String size, String visual, String speaker, String line, int seconds,
                            String mood, String prompt) {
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
        script.shots.add(s);
    }

    /** 情绪落到具体动作，避免每场都写“站着、肩线绷着” */
    private static String actionOf(String mood) {
        if (mood == null) return "神情不动，先看向别处";
        switch (mood) {
            case "温软": return "目光落在某处，很轻，指尖碰了碰袖口";
            case "悲伤": return "低着头，睫毛压着眼底的湿";
            case "冷厉": return "下颌线紧着，眼神钉在一个点上";
            case "惊惶": return "肩背绷起来，指节泛白";
            case "坚决": return "把手按在桌沿，指节用力到发白";
            default: return "手里的事停了一下，先看向门口";
        }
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
            sb.append("**").append(s.no).append(" ｜ ").append(s.size).append(" ｜ ").append(s.seconds)
                    .append("s ｜ ").append(s.mood).append("**  \n");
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
        List<DramaModel.Shot> out = new ArrayList<>();
        for (DramaModel.Shot s : script.shots) {
            String v = patch.get(s.no);
            if (v != null && !v.isEmpty()) s.visual = v;
            out.add(s);
        }
        script.shots = out;
    }

    private DramaGen() {}
}