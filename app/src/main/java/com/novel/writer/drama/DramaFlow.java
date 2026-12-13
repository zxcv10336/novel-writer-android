package com.novel.writer.drama;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 分镜连贯性自检：找出会让观众觉得「跳了一下」的地方 */
final class DramaFlow {

    static final class Issue {
        final int shotNo;
        final String text;
        Issue(int n, String t) { shotNo = n; text = t; }
    }

    static List<Issue> check(DramaModel.DramaScript script) {
        List<Issue> out = new ArrayList<>();
        if (script == null) return out;

        Set<String> appeared = new HashSet<>();
        Map<String, String> lines = new HashMap<>();   // 台词 -> "镜号|场号"
        int scene = -1;
        boolean hasHead = false;
        String sceneLoc = "";

        for (DramaModel.Shot s : script.shots) {
            if (s.sceneNo != scene) {
                if (scene != -1 && !hasHead) {
                    out.add(new Issue(s.no, "第" + scene + "场收尾后没有场首交代，观众会觉得直接跳过去了"));
                }
                scene = s.sceneNo;
                hasHead = !s.head.isEmpty();
                sceneLoc = locationOf(s.head);
            }
            if (!s.head.isEmpty()) hasHead = true;

            if (!s.tag.isEmpty() && "人物首现".equals(s.tag) && s.speaker != null) {
                appeared.add(s.speaker);
            }
            if (s.speaker != null && !"画外".equals(s.speaker) && !"旁白".equals(s.speaker)
                    && s.line != null && !s.line.trim().isEmpty()) {
                if (!appeared.contains(s.speaker)) {
                    appeared.add(s.speaker);
                    out.add(new Issue(s.no, "「" + s.speaker + "」开口前没有露脸，第一次说话前先给一个介绍镜"));
                }
                String key = s.speaker + "|" + s.line.trim();
                String old = lines.get(key);
                if (old != null) {
                    String[] parts = old.split("\\|");
                    int oldNo = Integer.parseInt(parts[0]);
                    int oldScene = Integer.parseInt(parts[1]);
                    // 只说“刚说过”的重复，隔了几章再出现属于呼应，不算断
                    if (oldScene == s.sceneNo || s.no - oldNo <= 6) {
                        out.add(new Issue(s.no, "同一句台词在第" + oldNo + "镜刚说过，重复了"));
                    }
                } else {
                    lines.put(key, s.no + "|" + s.sceneNo);
                }
            }
        }
        return out;
    }

    static String headline(DramaModel.DramaScript script) {
        if (script == null || script.shots.isEmpty()) return "";
        int trans = 0, firsts = 0, scenes = 0;
        for (DramaModel.Shot s : script.shots) {
            if ("转场".equals(s.tag)) trans++;
            if ("人物首现".equals(s.tag)) firsts++;
            if (!s.head.isEmpty()) scenes++;
        }
        return scenes + " 场连着走 · 自动补了 " + trans + " 处转场 · " + firsts + " 个人物首现交代";
    }

    private static String locationOf(String head) {
        if (head == null || head.isEmpty()) return "";
        String[] parts = head.split("·");
        return parts.length >= 2 ? parts[1].trim() : head;
    }

    private DramaFlow() {}
}
