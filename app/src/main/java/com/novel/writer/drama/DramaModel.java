package com.novel.writer.drama;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 文剧工坊的数据结构：书 → 解析 → 分镜 / 互动剧 */
final class DramaModel {

    static class Chapter {
        int index;
        String title;
        String text;
        Chapter(int i, String t, String s) { index = i; title = t; text = s; }
    }

    static class Character {
        String name;
        int lines;
        Character(String n, int l) { name = n; lines = l; }
    }

    static class Dialogue {
        String speaker;
        String line;
        String emotion;
        Dialogue(String s, String l, String e) { speaker = s; line = l; emotion = e; }
    }

    static class Scene {
        int index;
        int chapterIndex;
        String title;
        String location;
        String timeHint;
        List<String> characters = new ArrayList<>();
        List<String> paragraphs = new ArrayList<>();
        List<Dialogue> dialogues = new ArrayList<>();
        boolean explicitTime;          // 原文里有没有明确的时间词
        boolean dayJump;               // 原文里有没有“次日/三日后”这类跨日提示
        int timeSlot;                  // 连续时间片，跨日 +1，用来判断时间有没有倒退
        String bridge = "";            // 承接 / 时间 / 空间 / 时空
        String prevTail = "";          // 上一场结尾的落点，供 AI 与本地出稿接力
    }

    static class Analysis {
        List<Chapter> chapters = new ArrayList<>();
        List<Character> characters = new ArrayList<>();
        List<String> locations = new ArrayList<>();
        List<Scene> scenes = new ArrayList<>();
    }

    static class Shot {
        int no;
        int sceneNo;
        String chapterTitle;
        String size;
        String visual;
        String speaker;
        String line;
        int seconds;
        String mood;
        String prompt;
        String tag = "";               // 转场 / 人物首现 / 承接
        String head = "";              // 场首标题，如「第3场 · 客栈 · 黄昏」
    }

    static class DramaScript {
        String title;
        List<Shot> shots = new ArrayList<>();
        List<String> characters = new ArrayList<>();
        int sceneCount;
        int totalSeconds;
    }

    static class Choice {
        String text;
        String target;
        Map<String, Integer> effects = new LinkedHashMap<>();
        Choice(String t, String g) { text = t; target = g; }
    }

    static class StoryNode {
        String id;
        String title;
        String location;
        String text;
        List<Choice> choices = new ArrayList<>();
        boolean ending;
        String endingKind;
        String visual = "";
        String mood = "平静";
    }

    static class GameScript {
        String title;
        String startId;
        List<StoryNode> nodes = new ArrayList<>();
        List<String> characters = new ArrayList<>();
        List<String> chapterTitles = new ArrayList<>();

        StoryNode node(String id) {
            for (StoryNode n : nodes) if (n.id.equals(id)) return n;
            return null;
        }

        int endingCount() {
            int c = 0;
            for (StoryNode n : nodes) if (n.ending) c++;
            return c;
        }
    }

    static class Book {
        String id;
        String title;
        String author;
        String content;
        long importedAt;
        int chapterCount;
        int charCount;

        JSONObject toJson() {
            JSONObject o = new JSONObject();
            try {
                o.put("id", id);
                o.put("title", title);
                o.put("author", author);
                o.put("content", content);
                o.put("importedAt", importedAt);
                o.put("chapterCount", chapterCount);
                o.put("charCount", charCount);
            } catch (Exception ignored) {
            }
            return o;
        }

        static Book fromJson(JSONObject o) {
            Book b = new Book();
            b.id = o.optString("id", "");
            b.title = o.optString("title", "未命名");
            b.author = o.optString("author", "未知作者");
            b.content = o.optString("content", "");
            b.importedAt = o.optLong("importedAt", 0);
            b.chapterCount = o.optInt("chapterCount", 1);
            b.charCount = o.optInt("charCount", b.content.length());
            return b;
        }
    }

    // ================= 序列化：分镜 / 互动剧 =================

    static JSONObject shotJson(Shot s) {
        JSONObject o = new JSONObject();
        try {
            o.put("no", s.no);
            o.put("scene", s.sceneNo);
            o.put("chapter", s.chapterTitle);
            o.put("size", s.size);
            o.put("visual", s.visual);
            o.put("speaker", s.speaker == null ? "" : s.speaker);
            o.put("line", s.line == null ? "" : s.line);
            o.put("seconds", s.seconds);
            o.put("mood", s.mood);
            o.put("prompt", s.prompt);
        } catch (Exception ignored) {
        }
        return o;
    }

    static String dramaToJson(DramaScript d) {
        JSONObject root = new JSONObject();
        try {
            root.put("title", d.title);
            root.put("sceneCount", d.sceneCount);
            root.put("totalSeconds", d.totalSeconds);
            root.put("characters", new JSONArray(d.characters));
            JSONArray arr = new JSONArray();
            for (Shot s : d.shots) arr.put(shotJson(s));
            root.put("shots", arr);
            return root.toString(2);
        } catch (Exception e) {
            return "{}";
        }
    }

    static JSONObject nodeJson(StoryNode n) {
        JSONObject o = new JSONObject();
        try {
            o.put("id", n.id);
            o.put("title", n.title);
            o.put("location", n.location);
            o.put("text", n.text);
            o.put("visual", n.visual);
            o.put("mood", n.mood);
            o.put("ending", n.ending);
            if (n.endingKind != null) o.put("endingKind", n.endingKind);
            JSONArray cs = new JSONArray();
            for (Choice c : n.choices) {
                JSONObject co = new JSONObject();
                co.put("text", c.text);
                co.put("target", c.target);
                if (!c.effects.isEmpty()) {
                    JSONObject e = new JSONObject();
                    for (Map.Entry<String, Integer> en : c.effects.entrySet()) e.put(en.getKey(), en.getValue());
                    co.put("effects", e);
                }
                cs.put(co);
            }
            o.put("choices", cs);
        } catch (Exception ignored) {
        }
        return o;
    }

    static String gameToJson(GameScript g) {
        JSONObject root = new JSONObject();
        try {
            root.put("title", g.title);
            root.put("startId", g.startId);
            root.put("characters", new JSONArray(g.characters));
            root.put("chapters", new JSONArray(g.chapterTitles));
            JSONArray arr = new JSONArray();
            for (StoryNode n : g.nodes) arr.put(nodeJson(n));
            root.put("nodes", arr);
            return root.toString(2);
        } catch (Exception e) {
            return "{}";
        }
    }

    static GameScript gameFromJson(String json) {
        try {
            JSONObject root = new JSONObject(json);
            GameScript g = new GameScript();
            g.title = root.optString("title", "互动剧");
            g.startId = root.optString("startId", "");
            JSONArray nArr = root.optJSONArray("nodes");
            if (nArr == null) return null;
            for (int i = 0; i < nArr.length(); i++) {
                JSONObject n = nArr.getJSONObject(i);
                StoryNode node = new StoryNode();
                node.id = n.optString("id", "");
                node.title = n.optString("title", "");
                node.location = n.optString("location", "");
                node.text = n.optString("text", "");
                node.visual = n.optString("visual", "");
                node.mood = n.optString("mood", "平静");
                node.ending = n.optBoolean("ending", false);
                String kind = n.optString("endingKind", "");
                node.endingKind = kind.isEmpty() ? null : kind;
                JSONArray cs = n.optJSONArray("choices");
                if (cs != null) {
                    for (int j = 0; j < cs.length(); j++) {
                        JSONObject c = cs.getJSONObject(j);
                        Choice ch = new Choice(c.optString("text", ""), c.optString("target", ""));
                        JSONObject eff = c.optJSONObject("effects");
                        if (eff != null) {
                            java.util.Iterator<String> it = eff.keys();
                            while (it.hasNext()) {
                                String k = it.next();
                                ch.effects.put(k, eff.optInt(k, 0));
                            }
                        }
                        node.choices.add(ch);
                    }
                }
                g.nodes.add(node);
            }
            JSONArray ca = root.optJSONArray("characters");
            if (ca != null) for (int i = 0; i < ca.length(); i++) g.characters.add(ca.optString(i));
            JSONArray cha = root.optJSONArray("chapters");
            if (cha != null) for (int i = 0; i < cha.length(); i++) g.chapterTitles.add(cha.optString(i));
            return g;
        } catch (Exception e) {
            return null;
        }
    }

    static List<String> validate(GameScript g) {
        List<String> problems = new ArrayList<>();
        java.util.Set<String> ids = new java.util.HashSet<>();
        for (StoryNode n : g.nodes) ids.add(n.id);
        if (!ids.contains(g.startId)) problems.add("起始节点不存在：" + g.startId);
        if (ids.size() != g.nodes.size()) problems.add("存在重复节点 id");
        for (StoryNode n : g.nodes) {
            for (Choice c : n.choices) {
                if (!ids.contains(c.target)) problems.add("节点 " + n.id + " 指向不存在的 " + c.target);
            }
            if (!n.ending && n.choices.isEmpty()) problems.add("节点 " + n.id + " 没有选项且不是结局");
        }
        return problems;
    }

    private DramaModel() {}
}