package com.novel.writer.drama;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.regex.Pattern;

/** 互动剧生成（移植自文剧工坊 GameEngine） */
final class GameGen {

    private static final Pattern BRANCH_ID = Pattern.compile(".*_(talk|deep|observe)$");

    static DramaModel.GameScript build(String bookTitle, List<DramaModel.Chapter> chapters,
                                       List<DramaModel.Scene> scenes, List<String> characterNames) {
        DramaModel.GameScript g = new DramaModel.GameScript();
        g.title = bookTitle + "·互动剧";
        g.characters = characterNames.subList(0, Math.min(8, characterNames.size()));

        Random rnd = new Random((bookTitle + "game").hashCode());
        List<DramaModel.Chapter> used = chapters.subList(0, Math.min(8, chapters.size()));
        List<DramaModel.Chapter> playable = new ArrayList<>(used);
        if (playable.isEmpty()) playable.add(new DramaModel.Chapter(0, "全文", ""));

        Map<Integer, List<String>> mainIds = new LinkedHashMap<>();
        Map<Integer, List<DramaModel.Scene>> chapterScenes = new LinkedHashMap<>();
        for (DramaModel.Chapter ch : playable) {
            List<DramaModel.Scene> cs = new ArrayList<>();
            for (DramaModel.Scene s : scenes) if (s.chapterIndex == ch.index) cs.add(s);
            if (cs.isEmpty()) {
                DramaModel.Scene fake = new DramaModel.Scene();
                fake.index = 0;
                fake.chapterIndex = ch.index;
                fake.title = ch.title;
                fake.location = "未标注场景";
                fake.timeHint = "日间";
                String t = ch.text.length() > 400 ? ch.text.substring(0, 400) : ch.text;
                if (!t.isEmpty()) fake.paragraphs.add(t);
                cs.add(fake);
            }
            if (cs.size() > 5) cs = cs.subList(0, 5);
            chapterScenes.put(ch.index, cs);
            List<String> ids = new ArrayList<>();
            for (DramaModel.Scene s : cs) ids.add("c" + ch.index + "_s" + s.index);
            mainIds.put(ch.index, ids);
            g.chapterTitles.add(ch.title);
        }

        List<Integer> order = new ArrayList<>();
        for (DramaModel.Chapter ch : playable) order.add(ch.index);

        for (DramaModel.Chapter ch : playable) {
            List<DramaModel.Scene> cs = chapterScenes.get(ch.index);
            for (int i = 0; i < cs.size(); i++) {
                DramaModel.Scene scene = cs.get(i);
                String id = "c" + ch.index + "_s" + scene.index;
                List<String> cast = scene.characters.isEmpty()
                        ? g.characters.subList(0, Math.min(2, g.characters.size()))
                        : scene.characters;

                List<DramaModel.Choice> choices = new ArrayList<>();
                String back = nextMain(mainIds, order, ch.index, scene.index);
                choices.add(new DramaModel.Choice("继续", back));

                if (!cast.isEmpty()) {
                    String name = cast.get(0);
                    String branchId = id + "_talk";
                    DramaModel.Choice talk = new DramaModel.Choice("与" + name + " 交谈", branchId);
                    talk.effects.put("好感·" + name, 1);
                    choices.add(talk);

                    DramaModel.StoryNode talkNode = new DramaModel.StoryNode();
                    talkNode.id = branchId;
                    talkNode.title = name + "·一时之间";
                    talkNode.location = scene.location;
                    talkNode.text = talkText(name, scene, rnd);
                    talkNode.visual = "近景，" + name + " 的侧脸，" + scene.location + "作背景，浅景深，环境光偏冷";
                    talkNode.mood = moodOf(scene, "温软");
                    DramaModel.Choice deep = new DramaModel.Choice("把话说完", branchId + "_deep");
                    deep.effects.put("好感·" + name, 1);
                    talkNode.choices.add(deep);
                    talkNode.choices.add(new DramaModel.Choice("就此打住", back));
                    g.nodes.add(talkNode);

                    DramaModel.StoryNode deepNode = new DramaModel.StoryNode();
                    deepNode.id = branchId + "_deep";
                    deepNode.title = name + "·未尽之言";
                    deepNode.location = scene.location;
                    deepNode.text = deepText(name, scene, rnd);
                    deepNode.visual = "特写，" + name + " 的眼睛，睫毛与光斑，" + scene.location + "虚化在后景";
                    deepNode.mood = moodOf(scene, "克制");
                    DramaModel.Choice backChoice = new DramaModel.Choice("回到眼下", back);
                    backChoice.effects.put("好感·" + name, 1);
                    deepNode.choices.add(backChoice);
                    g.nodes.add(deepNode);
                }

                if (i % 2 == 1 || cast.isEmpty()) {
                    String observeId = id + "_observe";
                    DramaModel.Choice obs = new DramaModel.Choice("留意四周的细节", observeId);
                    obs.effects.put("线索", 1);
                    choices.add(obs);

                    DramaModel.StoryNode ob = new DramaModel.StoryNode();
                    ob.id = observeId;
                    ob.title = "细节·" + scene.location;
                    ob.location = scene.location;
                    ob.text = observeText(scene, rnd);
                    ob.visual = "细节特写：" + scene.location + "里的一处旧物，光从侧面切进来";
                    ob.mood = "冷厉";
                    DramaModel.Choice keep = new DramaModel.Choice("记下这一点", back);
                    keep.effects.put("线索", 1);
                    ob.choices.add(keep);
                    g.nodes.add(ob);
                }

                DramaModel.StoryNode node = new DramaModel.StoryNode();
                node.id = id;
                node.title = scene.location + "｜" + chapterShort(ch.title);
                node.location = scene.location;
                node.text = buildNodeText(scene, ch);
                node.choices = choices;
                node.visual = mainVisual(scene, cast.isEmpty() ? null : cast.get(0));
                node.mood = moodOf(scene, "平静");
                g.nodes.add(node);
            }
        }

        String hub = "final_hub";
        String first = characterNames.isEmpty() ? "那个人" : characterNames.get(0);

        DramaModel.StoryNode hubNode = new DramaModel.StoryNode();
        hubNode.id = hub;
        hubNode.title = "最后一幕";
        hubNode.location = "故事尽头";
        hubNode.text = "所有线索收拢到这里。" + first + "站在光与影的交界处，等一个决定。你听见自己的呼吸。";
        hubNode.visual = "逆光剪影，人物站在光与暗的交界，远处是整座城的轮廓，广角";
        hubNode.mood = "凝重";
        hubNode.choices.add(new DramaModel.Choice("留下", hub + "_stay"));
        hubNode.choices.add(new DramaModel.Choice("转身离开", hub + "_leave"));
        hubNode.choices.add(new DramaModel.Choice("追问到底", hub + "_truth"));
        g.nodes.add(hubNode);

        g.nodes.add(ending(hub + "_stay", "结局·灯火可亲", "旧地",
                "你留下了。窗外的光一点点亮起来，" + first + "在门边站着，没有走。故事在这里落成一盏灯，暖得很慢，也很久。",
                "圆满", "清晨的窗，暖光漫进来，两个剪影一站一坐，室内静物", "温软"));
        g.nodes.add(ending(hub + "_leave", "结局·长夜独行", "长街",
                "你转身，把没说完的话留在原地。风把衣角掀起来，路很长，天还没亮。身后有人喊了一声，你没有回头。",
                "离别", "背影长街，单点光源，地面湿冷反光，纵深构图", "悲伤"));
        g.nodes.add(ending(hub + "_truth", "结局·真相之下", "档案室",
                "你把最后一块拼图按进去。真相冷得像铁，却把所有人照得清清楚楚。原来这一路，你追的从来不是谁，而是一个答案。",
                "真相", "档案室，冷白顶光，纸页与铁柜，人在画面边缘", "冷厉"));

        int firstChapter = order.isEmpty() ? 0 : order.get(0);
        String startId = null;
        List<String> ids0 = mainIds.get(firstChapter);
        if (ids0 != null && !ids0.isEmpty()) startId = ids0.get(0);
        if (startId == null) {
            for (DramaModel.StoryNode n : g.nodes) if (!n.ending) { startId = n.id; break; }
        }
        g.startId = startId == null ? hub : startId;
        return g;
    }

    private static DramaModel.StoryNode ending(String id, String title, String loc, String text,
                                               String kind, String visual, String mood) {
        DramaModel.StoryNode n = new DramaModel.StoryNode();
        n.id = id;
        n.title = title;
        n.location = loc;
        n.text = text;
        n.ending = true;
        n.endingKind = kind;
        n.visual = visual;
        n.mood = mood;
        return n;
    }

    private static String nextMain(Map<Integer, List<String>> mainIds, List<Integer> order,
                                   int chapterIndex, int sceneIndex) {
        List<String> ids = mainIds.get(chapterIndex);
        if (ids == null) return "final_hub";
        int idx = ids.indexOf("c" + chapterIndex + "_s" + sceneIndex);
        if (idx >= 0 && idx < ids.size() - 1) return ids.get(idx + 1);
        int pos = order.indexOf(chapterIndex);
        if (pos >= 0 && pos < order.size() - 1) {
            List<String> next = mainIds.get(order.get(pos + 1));
            if (next != null && !next.isEmpty()) return next.get(0);
        }
        return "final_hub";
    }

    private static String moodOf(DramaModel.Scene scene, String fallback) {
        if (scene != null && !scene.dialogues.isEmpty()) return scene.dialogues.get(0).emotion;
        return fallback;
    }

    static String mainVisual(DramaModel.Scene scene, String character) {
        String mood = scene.dialogues.isEmpty() ? "" : scene.dialogues.get(0).emotion;
        String who = character == null ? "主角" : character;
        String[] shots = {
                "中景，" + scene.timeHint + "的" + scene.location + "，" + who + " 半身入画，前景留一道虚化的门框",
                "全景，" + scene.timeHint + "的" + scene.location + "，低机位，屋檐压住画面下缘，地面有潮湿反光",
                "过肩镜头，" + who + " 的背影落在前景，视线伸向" + scene.location + "深处",
                "近景，" + scene.timeHint + "的" + scene.location + "，侧逆光勾出" + who + " 的轮廓，背景灯火散成光斑",
                "俯拍，" + scene.timeHint + "的" + scene.location + "，桌面与手部特写，人物在上方半明半暗"
        };
        int pick = (scene.location.length() + scene.index * 3 + (character != null ? 1 : 0)) % shots.length;
        String s = shots[pick];
        return mood.isEmpty() ? s : s + "，" + mood;
    }

    private static String buildNodeText(DramaModel.Scene scene, DramaModel.Chapter chapter) {
        StringBuilder sb = new StringBuilder();
        for (String p : scene.paragraphs) {
            if (sb.length() > 0) sb.append("\n");
            sb.append(p);
        }
        String raw = sb.toString().isEmpty() ? chapter.text : sb.toString();
        String trimmed = raw.replaceAll("\\s+", " ").trim();
        if (trimmed.length() > 260) trimmed = trimmed.substring(0, 260) + "…";
        if (trimmed.isEmpty()) trimmed = scene.timeHint + "，" + scene.location + "。空气里有一点说不清的东西。";
        return trimmed;
    }

    private static String talkText(String name, DramaModel.Scene scene, Random rnd) {
        String[] t = {
                "你侧过头，" + name + " 正好也在看你。目光撞上的那一瞬，" + scene.location + "的喧嚣忽然退得很远。",
                name + " 没说话，只把手里那点温度递过来。你听见自己的心跳，比" + scene.timeHint + "的风还乱。",
                "你把话咽回去了一半。" + name + " 像是懂了，轻轻应了一声，声音落进" + scene.location + "的深处。",
                "\"你早就知道了吧。\"" + name + " 抬头，眼里没有责怪，只有一种很旧的疲惫。"
        };
        return t[rnd.nextInt(t.length)];
    }

    private static String deepText(String name, DramaModel.Scene scene, Random rnd) {
        String[] t = {
                name + " 终于开口讲起那件旧事。你这才明白，" + scene.location + "里每一道痕迹，都不是偶然。",
                "\"有些话，我只说一次。\"" + name + " 的声音很低，你却听得很清楚，像钉子落进木头。",
                "你们在" + scene.location + "站了很久。" + name + " 说，如果当初换一种选法，今天会不会不一样。你没答。"
        };
        return t[rnd.nextInt(t.length)];
    }

    private static String observeText(DramaModel.Scene scene, Random rnd) {
        String[] t = {
                "你注意到" + scene.location + "的角落里多了一样东西——不该出现在这里的，却偏偏在这里。",
                "光线斜切过来，桌面上留着一道新的划痕。有人比你更早来过" + scene.location + "。",
                "空气里有股很淡的味道。你循着它看过去，" + scene.location + "的窗开着一条缝。"
        };
        return t[rnd.nextInt(t.length)];
    }

    private static String chapterShort(String title) {
        String s = TextEngine.stripTitle(title);
        return s.isEmpty() ? title : s;
    }

    // ================= AI 增强结果合并 =================

    static void applyEnrich(DramaModel.GameScript g, Map<String, String[]> patches) {
        if (patches == null || patches.isEmpty()) return;
        for (DramaModel.StoryNode n : g.nodes) {
            String[] p = patches.get(n.id);
            if (p == null) continue;
            if (p[0] != null && !p[0].isEmpty()) n.visual = p[0];
            if (!n.ending && BRANCH_ID.matcher(n.id).matches() && p[1] != null && !p[1].isEmpty()) {
                n.text = p[1];
            }
        }
    }

    private GameGen() {}
}