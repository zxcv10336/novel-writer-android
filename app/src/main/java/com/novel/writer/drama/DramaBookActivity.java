package com.novel.writer.drama;

import com.novel.writer.GlassDialog;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Typeface;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.novel.writer.AppLog;
import com.novel.writer.AppState;
import com.novel.writer.ApiClient;
import com.novel.writer.Theme;

import java.util.ArrayList;
import java.util.List;

/** 单本详情：解析结果 + 两个产出入口 + AI 配置 */
public class DramaBookActivity extends DramaBase {

    private DramaStore store;
    private DramaAI ai;
    private DramaModel.Book book;
    private DramaModel.Analysis analysis;

    @Override
    protected String pageTitle() {
        return "解析";
    }

    @Override
    protected String pageSubtitle() {
        return "本地规则引擎 · 断网可用";
    }

    @Override
    protected void build() {
        store = new DramaStore(this);
        ai = new DramaAI(this);
        String id = getIntent().getStringExtra("bookId");
        book = store.find(id);
        if (book == null) {
            box.addView(para("这本书不在了，返回书架重新导入。", 12f, SUB));
            return;
        }
        final GlassDialog d = progressDialog("正在解析");
        new Thread(() -> {
            DramaModel.Analysis a = DramaAnalyzer.analyze(book.content);
            DramaCache.put(book.id, a);
            runOnUiThread(() -> {
                d.dismiss();
                analysis = a;
                renderAnalysis();
            });
        }, "drama-analyze").start();
    }

    private void renderAnalysis() {
        box.removeAllViews();

        LinearLayout head = card();
        TextView t = new TextView(this);
        t.setText(book.title);
        t.setTextSize(sz(17));
        t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        t.setTextColor(TEXT);
        head.addView(t);
        TextView meta = new TextView(this);
        meta.setText(book.author + " · " + analysis.chapters.size() + " 章 · " + book.charCount + " 字 · "
                + analysis.characters.size() + " 个人物 · " + analysis.locations.size() + " 个地点 · "
                + analysis.scenes.size() + " 场");
        meta.setTextSize(sz(11));
        meta.setTextColor(SUB);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(-1, -2);
        mlp.topMargin = dp(5);
        head.addView(meta, mlp);
        box.addView(head, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(-1, -2);
        alp.topMargin = dp(12);
        box.addView(actions, alp);

        android.widget.Button drama = primary("短剧分镜", v -> openScript());
        actions.addView(drama, new LinearLayout.LayoutParams(0, dp(Theme.H_BTN), 1f));
        android.widget.Button play = ghost("互动剧", v -> openGame());
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(0, dp(Theme.H_BTN), 1f);
        plp.leftMargin = dp(8);
        actions.addView(play, plp);

        box.addView(sectionTitle("人物", true));
        StringBuilder sb = new StringBuilder();
        for (DramaModel.Character c : analysis.characters) {
            sb.append(c.name).append("（").append(c.lines).append("）  ");
        }
        box.addView(para(sb.length() == 0 ? "没识别到明确人物，可在互动剧里用旁白视角。" : sb.toString().trim(), 11.5f, TEXT));

        box.addView(sectionTitle("地点", true));
        StringBuilder lb = new StringBuilder();
        for (String l : analysis.locations) lb.append(l).append("  ");
        box.addView(para(lb.length() == 0 ? "没识别到重复出现的地点，场景名会退回章节标题。" : lb.toString().trim(), 11.5f, TEXT));

        box.addView(sectionTitle("场景 · " + analysis.scenes.size(), true));
        int shown = 0;
        for (final DramaModel.Scene s : analysis.scenes) {
            if (shown++ >= 12) break;
            LinearLayout row = card();
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
            rlp.topMargin = dp(6);
            row.setLayoutParams(rlp);

            TextView st = new TextView(this);
            st.setText(s.index + ". " + s.title + " · " + s.timeHint
                    + (s.characters.isEmpty() ? "" : " · " + s.characters.size() + " 人")
                    + " · " + s.dialogues.size() + " 句对白");
            st.setTextSize(sz(12.5f));
            st.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            st.setTextColor(TEXT);
            row.addView(st);

            String body = s.paragraphs.isEmpty() ? "" : s.paragraphs.get(0);
            TextView pv = new TextView(this);
            pv.setText(DramaAnalyzer.summary(body, 80));
            pv.setTextSize(sz(10.5f));
            pv.setTextColor(SUB);
            LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(-1, -2);
            vlp.topMargin = dp(4);
            row.addView(pv, vlp);
            row.setOnClickListener(v -> previewScene(s));
            box.addView(row);
        }
        if (analysis.scenes.size() > 12) {
            box.addView(para("… 还有 " + (analysis.scenes.size() - 12)
                    + " 场。短剧分镜一次出 60 场，不够可以在分镜页「续做下一段」。", 10.5f, SUB));
        }

        // AI 配置
        box.addView(sectionTitle("AI 配置", true));
        AppState.Settings st = AppState.get().settings;
        String[] base = ApiClient.resolve(st);
        LinearLayout aiCard = card();
        String modelDesc = (base[0] == null || base[0].isEmpty() ? "未配置接口" : base[0])
                + " · " + (base[1] == null ? "" : base[1]);
        aiCard.addView(para("文本模型沿用「AI 设置」：\n" + modelDesc, 11f, SUB));
        aiCard.addView(para(st != null && st.thirdPartyReady() ? "状态：可用" : "状态：未配置 Key，AI 润色与支线改写会跳过（本地规则照常出分镜）",
                11f, st != null && st.thirdPartyReady() ? ACCENT : SUB));

        final EditText img = Theme.input(this, "生图模型（留空则只用程序化插画）", 1);
        img.setText(ai.imageModel());
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(-1, -2);
        ilp.topMargin = dp(10);
        aiCard.addView(img, ilp);
        aiCard.addView(para("例：doubao-seedream-4-0-250828 / gpt-image-1。留空不影响互动剧，画面会用内置插画。", 10f, SUB));
        android.widget.Button save = ghost("保存生图模型", v -> {
            ai.setImageModel(img.getText().toString());
            toast("已保存");
            AppLog.log(this, AppLog.CFG, "文剧工坊生图模型：" + ai.imageModel());
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, dp(Theme.H_BTN));
        slp.topMargin = dp(10);
        aiCard.addView(save, slp);
        box.addView(aiCard, new LinearLayout.LayoutParams(-1, -2));

        box.addView(link("导出整本的解析结果（JSON） ›", v -> exportAnalysis()));
        box.addView(link("导出互动剧剧本（JSON，可给外部工具用） ›", v -> exportGame()));
        box.addView(link("删除这本书 ›", v -> confirmDelete()));
        Theme.unifyButtons(root);
    }

    private void previewScene(DramaModel.Scene s) {
        StringBuilder sb = new StringBuilder();
        sb.append(s.location).append(" · ").append(s.timeHint).append("\n\n");
        for (String p : s.paragraphs) sb.append(p).append("\n\n");
        if (!s.dialogues.isEmpty()) {
            sb.append("— 对白 —\n");
            for (DramaModel.Dialogue d : s.dialogues) {
                sb.append(d.speaker).append("（").append(d.emotion).append("）：").append(d.line).append("\n");
            }
        }
        new GlassDialog(this)
                .setTitle(s.title)
                .setMessage(sb.toString())
                .setPositiveButton("关闭", null)
                .show();
    }

    private void openScript() {
        Intent i = new Intent(this, StoryboardActivity.class);
        i.putExtra("bookId", book.id);
        startActivity(i);
    }

    private void openGame() {
        Intent i = new Intent(this, PlayActivity.class);
        i.putExtra("bookId", book.id);
        startActivity(i);
    }

    private void exportAnalysis() {
        try {
            org.json.JSONObject root = new org.json.JSONObject();
            root.put("title", book.title);
            root.put("author", book.author);
            org.json.JSONArray chs = new org.json.JSONArray();
            for (DramaModel.Chapter c : analysis.chapters) {
                org.json.JSONObject o = new org.json.JSONObject();
                o.put("index", c.index);
                o.put("title", c.title);
                o.put("chars", c.text.length());
                chs.put(o);
            }
            root.put("chapters", chs);
            org.json.JSONArray chars = new org.json.JSONArray();
            for (DramaModel.Character c : analysis.characters) {
                org.json.JSONObject o = new org.json.JSONObject();
                o.put("name", c.name);
                o.put("lines", c.lines);
                chars.put(o);
            }
            root.put("characters", chars);
            root.put("locations", new org.json.JSONArray(analysis.locations));
            org.json.JSONArray scenes = new org.json.JSONArray();
            for (DramaModel.Scene s : analysis.scenes) {
                org.json.JSONObject o = new org.json.JSONObject();
                o.put("index", s.index);
                o.put("chapter", s.chapterIndex);
                o.put("title", s.title);
                o.put("location", s.location);
                o.put("time", s.timeHint);
                o.put("characters", new org.json.JSONArray(s.characters));
                o.put("dialogues", s.dialogues.size());
                scenes.put(o);
            }
            root.put("scenes", scenes);
            java.io.File f = new java.io.File(store.exportDir(),
                    book.title.replaceAll("[\\\\/:*?\"<>|]", "_") + "_解析.json");
            DramaStore.writeText(f, root.toString(2));
            new GlassDialog(this).setTitle("已导出")
                    .setMessage(f.getAbsolutePath())
                    .setPositiveButton("知道了", null).show();
        } catch (Exception e) {
            toast("导出失败：" + e.getMessage());
        }
    }

    private void exportGame() {
        try {
            List<String> names = new ArrayList<>();
            for (DramaModel.Character c : analysis.characters) names.add(c.name);
            DramaModel.GameScript g = GameGen.build(book.title, analysis.chapters, analysis.scenes, names);
            String cached = store.loadGame(book.id, 3);
            if (cached != null) {
                DramaModel.GameScript cg = DramaModel.gameFromJson(cached);
                if (cg != null && DramaModel.validate(cg).isEmpty()) g = cg;
            }
            java.io.File f = new java.io.File(store.exportDir(),
                    book.title.replaceAll("[\\\\/:*?\"<>|]", "_") + "_互动剧.json");
            DramaStore.writeText(f, DramaModel.gameToJson(g));
            new GlassDialog(this).setTitle("已导出")
                    .setMessage(f.getAbsolutePath() + "\n\n" + g.nodes.size() + " 个节点 / " + g.endingCount() + " 个结局")
                    .setPositiveButton("知道了", null).show();
        } catch (Exception e) {
            toast("导出失败：" + e.getMessage());
        }
    }

    private void confirmDelete() {
        new GlassDialog(this)
                .setTitle("删除《" + book.title + "》")
                .setMessage("书架里的书、存档与配图都会删掉，原 TXT 不动。")
                .setPositiveButton("删除", (d, w) -> {
                    store.delete(book.id);
                    finish();
                })
                .setNegativeButton("取消", null)
                .show();
    }
}