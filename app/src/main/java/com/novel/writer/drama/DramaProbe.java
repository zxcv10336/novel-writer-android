package com.novel.writer.drama;

import android.content.Context;

import com.novel.writer.AppState;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * 供「全功能自检」调用的探针：把文剧工坊这条链路（解析 → 分镜 → 互动剧）真跑一遍。
 * 返回 {level, text}，level 取 ok / warn / bad。
 */
public final class DramaProbe {

    public static List<String[]> check(Context ctx) {
        List<String[]> out = new ArrayList<>();
        Context c = ctx.getApplicationContext();

        // 1 关键类
        String[] cls = {"com.novel.writer.drama.DramaActivity", "com.novel.writer.drama.DramaBookActivity",
                "com.novel.writer.drama.StoryboardActivity", "com.novel.writer.drama.PlayActivity",
                "com.novel.writer.drama.DramaAnalyzer", "com.novel.writer.drama.DramaGen",
                "com.novel.writer.drama.GameGen", "com.novel.writer.drama.SceneArtView",
                "com.novel.writer.drama.DramaStore"};
        int okN = 0;
        StringBuilder miss = new StringBuilder();
        for (String s : cls) {
            try {
                Class.forName(s);
                okN++;
            } catch (Throwable t) {
                miss.append(s.substring(s.lastIndexOf('.') + 1)).append(" ");
            }
        }
        if (okN == cls.length) out.add(new String[]{"ok", "文剧工坊类全部可加载（" + okN + "/" + cls.length + "）"});
        else out.add(new String[]{"bad", "文剧工坊缺类：" + miss.toString().trim()});

        // 2 示例小说 + 文本引擎
        String sample = null;
        try {
            InputStream in = c.getAssets().open("drama_sample.txt");
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            in.close();
            sample = TextEngine.decode(bo.toByteArray());
            if (sample.trim().isEmpty()) out.add(new String[]{"bad", "示例小说是空的"});
            else out.add(new String[]{"ok", "示例小说可读（" + sample.length() + " 字）"});
        } catch (Exception e) {
            out.add(new String[]{"warn", "示例小说读不到：" + e.getMessage() + "（不影响导入自己的书）"});
        }

        // 3 解析 → 分镜 → 互动剧 全链路
        if (sample != null && !sample.trim().isEmpty()) {
            try {
                List<DramaModel.Chapter> chs = TextEngine.split(sample);
                DramaModel.Analysis a = DramaAnalyzer.analyze(sample);
                List<String> names = new ArrayList<>();
                for (DramaModel.Character ch : a.characters) names.add(ch.name);
                DramaModel.DramaScript sc = DramaGen.build("自检", a.chapters, a.scenes, names);
                DramaModel.GameScript g = GameGen.build("自检", a.chapters, a.scenes, names);
                List<String> problems = DramaModel.validate(g);

                if (chs.size() >= 2 && a.scenes.size() >= 2)
                    out.add(new String[]{"ok", "文本引擎：切出 " + chs.size() + " 章 / " + a.scenes.size() + " 场 / "
                            + a.characters.size() + " 人 / " + a.locations.size() + " 处地点"});
                else out.add(new String[]{"warn", "文本引擎切分偏少（" + chs.size() + " 章 / " + a.scenes.size() + " 场），章节标题可能不规范"});

                if (!sc.shots.isEmpty())
                    out.add(new String[]{"ok", "分镜引擎：示例出 " + sc.shots.size() + " 个镜头，约 "
                            + DramaGen.formatDuration(sc.totalSeconds)});
                else out.add(new String[]{"bad", "分镜引擎没有产出镜头"});

                if (problems.isEmpty() && g.endingCount() >= 1)
                    out.add(new String[]{"ok", "互动剧引擎：" + g.nodes.size() + " 个节点 / " + g.endingCount() + " 个结局，节点引用校验通过"});
                else out.add(new String[]{"bad", "互动剧节点校验不通过：" + problems});

                String json = DramaModel.gameToJson(g);
                DramaModel.GameScript back = DramaModel.gameFromJson(json);
                if (back != null && back.nodes.size() == g.nodes.size())
                    out.add(new String[]{"ok", "剧本序列化往返一致（" + json.length() + " 字节）"});
                else out.add(new String[]{"bad", "剧本序列化后读回不一致"});
            } catch (Throwable e) {
                out.add(new String[]{"bad", "引擎跑不通：" + e.getClass().getSimpleName() + " " + e.getMessage()});
            }
        }

        // 4 书架与导出目录
        try {
            DramaStore store = new DramaStore(c);
            int n = store.load().size();
            out.add(new String[]{"ok", "书架可读：" + (n == 0 ? "0 本（首次打开会放入示例）" : n + " 本")});
            File dir = store.exportDir();
            File probe = new File(dir, ".selfcheck.tmp");
            FileOutputStream fos = new FileOutputStream(probe);
            fos.write(1);
            fos.close();
            probe.delete();
            out.add(new String[]{"ok", "导出目录可写：" + dir.getName()});
        } catch (Exception e) {
            out.add(new String[]{"warn", "书架/导出目录异常：" + e.getMessage()});
        }

        // 5 AI 能力
        try {
            AppState.Settings s = AppState.get().settings;
            boolean text = s != null && s.thirdPartyReady();
            DramaAI ai = new DramaAI(c);
            String img = ai.imageModel();
            if (text) out.add(new String[]{"ok", "AI 文本可用：分镜润色与支线增强能跑"});
            else out.add(new String[]{"warn", "AI 未配置：分镜与互动剧仍可用本地规则生成，只是不能润色"});
            if (text && img != null && !img.isEmpty()) out.add(new String[]{"ok", "生图模型已配：" + img});
            else out.add(new String[]{"warn", "生图模型未配：互动剧画面用内置插画，不影响游玩"});
        } catch (Exception e) {
            out.add(new String[]{"warn", "AI 配置读取失败：" + e.getMessage()});
        }
        return out;
    }

    private DramaProbe() {
    }
}