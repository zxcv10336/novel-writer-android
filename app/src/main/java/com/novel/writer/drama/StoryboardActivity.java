package com.novel.writer.drama;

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
    private DramaModel.DramaScript script;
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

        final android.app.AlertDialog d = progressDialog("正在拆分镜");
        new Thread(() -> {
            DramaModel.Analysis a = DramaAnalyzer.analyze(book.content);
            List<String> names = new ArrayList<>();
            for (DramaModel.Character c : a.characters) names.add(c.name);
            DramaModel.DramaScript s = DramaGen.build(book.title, a.chapters, a.scenes, names);
            runOnUiThread(() -> {
                d.dismiss();
                script = s;
                renderScript();
            });
        }, "drama-script").start();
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

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
        rlp.topMargin = dp(12);
        box.addView(row, rlp);

        android.widget.Button polish = primary("AI 润色画面", v -> polish());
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
                + DramaGen.formatDuration(script.totalSeconds) + "\n人物：" + join(script.characters));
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
            listBox.addView(shotCard(script.shots.get(i)));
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
        size.setText("  " + s.size + " · " + s.seconds + "s · " + s.mood + " · 第" + s.sceneNo + "场");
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

    // ================= AI 润色 =================

    private void polish() {
        if (script == null || script.shots.isEmpty()) return;
        if (!ai.textReady()) {
            new Theme.DialogBuilder(this).setTitle("还没配置 AI")
                    .setMessage("去「软件设置 → AI 设置」填好接口和 Key 再来。\n现在这份分镜是本地规则生成的，可以直接导出使用。")
                    .setPositiveButton("知道了", null).show();
            return;
        }
        final android.app.AlertDialog d = progressDialog("AI 润色分镜");
        new Thread(() -> {
            int total = script.shots.size();
            int done = 0;
            try {
                // 按场景切片，每段送一次，避免超长
                int i = 0;
                while (i < total) {
                    int sceneNo = script.shots.get(i).sceneNo;
                    List<DramaModel.Shot> group = new ArrayList<>();
                    StringBuilder text = new StringBuilder();
                    while (i < total && script.shots.get(i).sceneNo == sceneNo) {
                        group.add(script.shots.get(i));
                        i++;
                    }
                    for (DramaModel.Shot s : group) {
                        text.append(s.visual).append(" ").append(s.line == null ? "" : s.line).append(" ");
                    }
                    java.util.Map<Integer, String> patch = ai.polishShots(book.title, group, text.toString());
                    DramaGen.applyPolish(script, patch);
                    done = i;
                    final int dd = done;
                    runOnUiThread(() -> {
                        if (d.isShowing()) d.setMessage("已润色 " + dd + "/" + total + " 个镜头");
                    });
                }
                runOnUiThread(() -> {
                    d.dismiss();
                    String old = pageTitle();
                    shown = 0;
                    renderScript();
                    toast("润色完成：" + script.shots.size() + " 个镜头");
                    AppLog.log(this, AppLog.AI, "短剧分镜 AI 润色完成 · " + book.title);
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
        new Theme.DialogBuilder(this).setTitle("导出")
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
            new Theme.DialogBuilder(this).setTitle("已导出")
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