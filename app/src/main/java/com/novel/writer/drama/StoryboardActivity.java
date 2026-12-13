package com.novel.writer.drama;

import com.novel.writer.GlassDialog;
import android.app.AlertDialog;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.novel.writer.AppLog;
import com.novel.writer.Theme;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** 短剧分镜表：本地规则出稿 → AI 润色 → 导出 */
public class StoryboardActivity extends DramaBase {

    private static final int PAGE = 36;

    private DramaStore store;
    private DramaAI ai;
    private DramaModel.Book book;
    private DramaModel.Analysis analysis;
    private DramaModel.DramaScript script;
    private List<DramaFlow.Issue> issues = new ArrayList<>();
    private int shown;

    private LinearLayout listBox;
    private TextView statLine;
    private TextView moreBtn;

    @Override
    protected String pageTitle() {
        return "短剧分镜";
    }

    @Override
    protected String pageSubtitle() {
        return "景别 · 画面 · 台词 · 时长 · 视频提示词";
    }

    @Override
    protected void build() {
        store = new DramaStore(this);
        ai = new DramaAI(this);
        String id = getIntent().getStringExtra("bookId");
        book = store.find(id);
        if (book == null) {
            box.addView(para("这本书不在了。", 12f, SUB));
            return;
        }

        DramaModel.Analysis cached = DramaCache.get(book.id);
        if (cached != null) {
            analysis = cached;
            script = DramaGen.build(book.title, cached.chapters, cached.scenes, namesOf(cached));
            issues = DramaFlow.check(script);
            renderScript();
            return;
        }
        final GlassDialog d = progressDialog("正在拆分镜");
        new Thread(() -> {
            DramaModel.Analysis a = DramaAnalyzer.analyze(book.content);
            DramaCache.put(book.id, a);
            List<String> names = new ArrayList<>();
            for (DramaModel.Character c : a.characters) names.add(c.name);
            DramaModel.DramaScript s = DramaGen.build(book.title, a.chapters, a.scenes, names);
            runOnUiThread(() -> {
                d.dismiss();
                analysis = a;
                script = s;
                issues = DramaFlow.check(s);
                renderScript();
            });
        }, "drama-script").start();
    }

    private List<String> namesOf(DramaModel.Analysis a) {
        List<String> names = new ArrayList<>();
        for (DramaModel.Character c : a.characters) names.add(c.name);
        return names;
    }

    private void renderScript() {
        box.removeAllViews();

        LinearLayout head = card();
        TextView t = new TextView(this);
        t.setText(script.title);
        t.setTextSize(sz(16));
        t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        t.setTextColor(TEXT);
        head.addView(t);

        statLine = new TextView(this);
        statLine.setTextSize(sz(11));
        statLine.setTextColor(SUB);
        statLine.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, -2);
        slp.topMargin = dp(5);
        head.addView(statLine, slp);
        box.addView(head, new LinearLayout.LayoutParams(-1, -2));

        box.addView(link(issues.isEmpty()
                ? "连贯性自检：没有发现断点 ›"
                : "连贯性自检：" + issues.size() + " 处需要看一下 ›", v -> showFlow()));

        int built = builtScenes();
        int totalScenes = analysis == null ? built : analysis.scenes.size();
        if (totalScenes > built) {
            box.addView(link("续做下一段：第 " + (built + 1) + "–" + Math.min(built + 60, totalScenes) + " 场 ›",
                    v -> extendTo()));
        }

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
        rlp.topMargin = dp(12);
        box.addView(row, rlp);

        android.widget.Button polish = primary("AI 通读润色", v -> polish());
        row.addView(polish, new LinearLayout.LayoutParams(0, dp(Theme.H_BTN), 1f));
        android.widget.Button exp = ghost("导出", v -> exportMenu());
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(0, dp(Theme.H_BTN), 1f);
        elp.leftMargin = dp(8);
        row.addView(exp, elp);

        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        box.addView(listBox);

        shown = 0;
        appendPage();
        updateStats();
        Theme.unifyButtons(root);
    }

    private void updateStats() {
        if (statLine == null || script == null) return;
        int scenes = 0;
        for (DramaModel.Shot s : script.shots) scenes = Math.max(scenes, s.sceneNo);
        statLine.setText(scenes + " 场 · " + script.shots.size() + " 个镜头 · 约 "
                + DramaGen.formatDuration(script.totalSeconds) + "\n"
                + DramaFlow.headline(script) + "\n人物：" + join(script.characters));
    }

    private String join(List<String> arr) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < arr.size(); i++) {
            if (i > 0) sb.append("、");
            sb.append(arr.get(i));
        }
        return sb.length() == 0 ? "无" : sb.toString();
    }

    private void appendPage() {
        if (listBox == null || script == null) return;
        if (moreBtn != null && moreBtn.getParent() == listBox) listBox.removeView(moreBtn);

        int end = Math.min(script.shots.size(), shown + PAGE);
        for (int i = shown; i < end; i++) {
            DramaModel.Shot s = script.shots.get(i);
            if (!s.head.isEmpty()) listBox.addView(sceneHead(s.head));
            listBox.addView(shotCard(s));
        }
        shown = end;

        if (shown < script.shots.size()) {
            moreBtn = new TextView(this);
            moreBtn.setText("继续加载（还有 " + (script.shots.size() - shown) + " 个镜头）");
            moreBtn.setTextSize(sz(11.5f));
            moreBtn.setTextColor(ACCENT);
            moreBtn.setGravity(Gravity.CENTER);
            moreBtn.setPadding(0, dp(14), 0, dp(6));
            moreBtn.setOnClickListener(v -> appendPage());
            listBox.addView(moreBtn);
        } else {
            TextView end2 = new TextView(this);
            end2.setText("— 全部分镜到此 —");
            end2.setTextSize(sz(10.5f));
            end2.setTextColor(SUB);
            end2.setGravity(Gravity.CENTER);
            end2.setPadding(0, dp(14), 0, dp(4));
            listBox.addView(end2);
        }
    }

    private View shotCard(DramaModel.Shot s) {
        LinearLayout c = card();
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(8);
        c.setLayoutParams(lp);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        c.addView(top);

        TextView no = new TextView(this);
        no.setText(String.format("%02d", s.no));
        no.setTextSize(sz(12));
        no.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        no.setTextColor(0xFFFFFFFF);
        no.setGravity(Gravity.CENTER);
        no.setBackground(Theme.grad(this, 10, 0));
        top.addView(no, new LinearLayout.LayoutParams(dp(30), dp(24)));

        TextView size = new TextView(this);
        size.setText("  " + s.size + (s.tag.isEmpty() ? "" : " · " + s.tag)
                + " · " + s.seconds + "s · " + s.mood);
        size.setTextSize(sz(10.5f));
        size.setTextColor(SUB);
        top.addView(size, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView vis = new TextView(this);
        vis.setText(s.visual);
        vis.setTextSize(sz(12));
        vis.setTextColor(TEXT);
        vis.setLineSpacing(dp(4), 1f);
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(-1, -2);
        vlp.topMargin = dp(7);
        c.addView(vis, vlp);

        if (s.line != null && !s.line.trim().isEmpty()) {
            TextView ln = new TextView(this);
            ln.setText((s.speaker == null || s.speaker.isEmpty() ? "" : s.speaker + "：") + s.line);
            ln.setTextSize(sz(11.5f));
            ln.setTextColor(ACCENT);
            ln.setLineSpacing(dp(3), 1f);
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(-1, -2);
            llp.topMargin = dp(6);
            c.addView(ln, llp);
        }

        TextView pm = new TextView(this);
        pm.setText("提示词  " + s.prompt);
        pm.setTextSize(sz(10));
        pm.setTextColor(SUB);
        pm.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(-1, -2);
        plp.topMargin = dp(6);
        c.addView(pm, plp);
        pm.setOnClickListener(v -> {
            android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(android.content.ClipData.newPlainText("prompt", s.prompt));
                toast("提示词已复制");
            }
        });
        return c;
    }

    private int builtScenes() {
        int max = 0;
        for (DramaModel.Shot s : script.shots) max = Math.max(max, s.sceneNo);
        return max;
    }

    private void extendTo() {
        if (analysis == null || script == null) return;
        int built = builtScenes();
        int pos = -1;
        for (int i = 0; i < analysis.scenes.size(); i++) {
            if (analysis.scenes.get(i).index == built) { pos = i + 1; break; }
        }
        if (pos < 0) pos = built;
        final int from = pos;
        final int to = Math.min(from + 60, analysis.scenes.size());
        if (to <= from) return;
        final GlassDialog d = progressDialog("正在续做下一段");
        new Thread(() -> {
            DramaGen.appendRange(script, book.title, analysis.chapters, analysis.scenes, from, to);
            issues = DramaFlow.check(script);
            runOnUiThread(() -> {
                d.dismiss();
                shown = 0;
                renderScript();
                toast("已续到第 " + analysis.scenes.get(to - 1).index + " 场");
                AppLog.log(this, AppLog.AI, "短剧分镜续做 · " + book.title + " · 第" + from + "–" + to + "场");
            });
        }, "drama-more").start();
    }

    private TextView sceneHead(String head) {
        TextView t = new TextView(this);
        t.setText(head);
        t.setTextSize(sz(12.5f));
        t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        t.setTextColor(ACCENT);
        t.setPadding(0, dp(16), 0, dp(2));
        return t;
    }

    private void showFlow() {
        StringBuilder sb = new StringBuilder();
        if (issues.isEmpty()) {
            sb.append("场与场都有交代：换空间补了转场，跨时间补了字幕，人物第一次开口前先露脸。\n\n"
                    + "如果还想更像电视剧，可以点上面的「AI 通读润色」，让模型按上一场的结尾接着写每一场的画面。");
        } else {
            for (int i = 0; i < Math.min(20, issues.size()); i++) {
                sb.append("· ").append(issues.get(i).text).append("\n");
            }
            if (issues.size() > 20) sb.append("… 还有 ").append(issues.size() - 20).append(" 处\n");
            sb.append("\n这些是规则层面能看出来的接缝，导出前按提示补一两个过渡镜头就顺了。");
        }
        new GlassDialog(this).setTitle("连贯性自检")
                .setMessage(sb.toString())
                .setPositiveButton("知道了", null)
                .show();
    }

    private String bibleText() {
        if (analysis == null) return "";
        StringBuilder sb = new StringBuilder("人物：");
        for (int i = 0; i < Math.min(10, analysis.characters.size()); i++) {
            if (i > 0) sb.append("、");
            sb.append(analysis.characters.get(i).name);
        }
        sb.append("；主要地点：");
        for (int i = 0; i < Math.min(8, analysis.locations.size()); i++) {
            if (i > 0) sb.append("、");
            sb.append(analysis.locations.get(i));
        }
        return sb.toString();
    }

    // ================= AI 润色 =================

    private void polish() {
        if (script == null || script.shots.isEmpty()) return;
        if (!ai.textReady()) {
            new GlassDialog(this).setTitle("还没配置 AI")
                    .setMessage("去「软件设置 → AI 设置」填好接口和 Key 再来。\n现在这份分镜是本地规则生成的，可以直接导出使用。")
                    .setPositiveButton("知道了", null).show();
            return;
        }
        final GlassDialog d = progressDialog("AI 通读润色");
        new Thread(() -> {
            int total = script.shots.size();
            try {
                String bible = bibleText();
                String prevTail = "";
                int i = 0;
                int sceneDone = 0;
                while (i < total) {
                    int sceneNo = script.shots.get(i).sceneNo;
                    List<DramaModel.Shot> group = new ArrayList<>();
                    StringBuilder text = new StringBuilder();
                    String head = "";
                    while (i < total && script.shots.get(i).sceneNo == sceneNo) {
                        DramaModel.Shot sh = script.shots.get(i);
                        if (!sh.head.isEmpty()) head = sh.head;
                        group.add(sh);
                        text.append(sh.visual).append(" ").append(sh.line == null ? "" : sh.line).append(" ");
                        i++;
                    }
                    java.util.Map<Integer, String> patch =
                            ai.polishShots(book.title, group, head, text.toString(), bible, prevTail);
                    DramaGen.applyPolish(script, patch);

                    // 把本场最后一镜留给下一场当「刚过去的一段」，场与场才接得上
                    DramaModel.Shot last = group.get(group.size() - 1);
                    String patched = patch.get(last.no);
                    prevTail = (patched != null && !patched.isEmpty() ? patched : last.visual)
                            + (last.line == null || last.line.isEmpty() ? "" : " 「" + last.line + "」");

                    sceneDone++;
                    final int done = i;
                    final int sc = sceneDone;
                    runOnUiThread(() -> {
                        if (d.isShowing()) {
                            d.setMessage("第 " + sc + "/" + script.sceneCount + " 场 · 已润色 " + done + "/" + total + " 个镜头");
                        }
                    });
                }
                runOnUiThread(() -> {
                    d.dismiss();
                    shown = 0;
                    renderScript();
                    toast("润色完成：" + script.shots.size() + " 个镜头");
                    AppLog.log(this, AppLog.AI, "短剧分镜 AI 通读润色完成 · " + book.title);
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    d.dismiss();
                    toast("润色中断：" + e.getMessage());
                });
            }
        }, "drama-polish").start();
    }

    // ================= 导出 =================

    private void exportMenu() {
        String[] items = new String[]{"导出 Markdown 分镜表", "导出 JSON（结构化）", "复制为纯文本"};
        new GlassDialog(this).setTitle("导出")
                .setItems(items, (d, which) -> {
                    if (which == 0) exportFile(true);
                    else if (which == 1) exportFile(false);
                    else copyText();
                }).show();
    }

    private void exportFile(boolean md) {
        try {
            String base = book.title.replaceAll("[\\\\/:*?\"<>|]", "_");
            File f = new File(store.exportDir(), base + (md ? "_分镜表.md" : "_分镜表.json"));
            String content = md ? DramaGen.toMarkdown(script) : DramaModel.dramaToJson(script);
            DramaStore.writeText(f, content);
            new GlassDialog(this).setTitle("已导出")
                    .setMessage(f.getAbsolutePath() + "\n\n" + content.length() + " 字")
                    .setPositiveButton("知道了", null).show();
            AppLog.log(this, AppLog.SYS, "导出短剧分镜：" + f.getName());
        } catch (Exception e) {
            toast("导出失败：" + e.getMessage());
        }
    }

    private void copyText() {
        try {
            String content = DramaGen.toMarkdown(script);
            android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(android.content.ClipData.newPlainText("分镜表", content));
                toast("已复制 " + content.length() + " 字到剪贴板");
            }
        } catch (Exception e) {
            toast("复制失败：" + e.getMessage());
        }
    }
}