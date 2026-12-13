package com.novel.writer.drama;

import com.novel.writer.GlassDialog;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.novel.writer.AppLog;
import com.novel.writer.AppState;
import com.novel.writer.Theme;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.List;

/** 文剧工坊书架：导入小说 → 生成短剧分镜 / 互动剧 */
public class DramaActivity extends DramaBase {

    private static final int REQ_TXT = 4101;
    private DramaStore store;

    @Override
    protected String pageTitle() {
        return "文剧工坊";
    }

    @Override
    protected String pageSubtitle() {
        return "把小说变成可拍的分镜表，和一场有画面的互动剧";
    }

    @Override
    protected void build() {
        store = new DramaStore(this);
        store.installSampleIfEmpty();

        LinearLayout imp = card();
        imp.addView(para("导入一本小说（TXT 自动识别 UTF-8 / GBK）。也可以在「我的作品」里直接把写好的书送过来。", 11.5f, SUB));
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
        rlp.topMargin = dp(10);
        imp.addView(row, rlp);

        android.widget.Button f = ghost("导入 TXT", v -> pickTxt());
        row.addView(f, new LinearLayout.LayoutParams(0, dp(Theme.H_BTN), 1f));
        android.widget.Button p = ghost("粘贴文本", v -> pasteDialog());
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(0, dp(Theme.H_BTN), 1f);
        plp.leftMargin = dp(8);
        row.addView(p, plp);
        box.addView(imp, new LinearLayout.LayoutParams(-1, -2));

        box.addView(link("从「我的作品」导入 ›", v -> pickFromWorks()));

        List<DramaModel.Book> books = store.load();
        box.addView(sectionTitle("书架 · " + books.size() + " 本", true));
        if (books.isEmpty()) {
            box.addView(para("还没有书。导入一本 TXT，或从「我的作品」里选一本已经写好的。", 11.5f, SUB));
        }
        for (final DramaModel.Book b : books) {
            LinearLayout c = card();
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, -2);
            clp.topMargin = dp(8);
            c.setLayoutParams(clp);

            TextView t = new TextView(this);
            t.setText(b.title);
            t.setTextSize(sz(15));
            t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            t.setTextColor(TEXT);
            c.addView(t);

            TextView meta = new TextView(this);
            meta.setText(b.author + " · " + b.chapterCount + " 章 · " + b.charCount + " 字");
            meta.setTextSize(sz(11));
            meta.setTextColor(SUB);
            LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(-1, -2);
            mlp.topMargin = dp(4);
            c.addView(meta, mlp);

            TextView go = new TextView(this);
            go.setText("打开 · 解析 / 分镜 / 互动剧 ›");
            go.setTextSize(sz(11.5f));
            go.setTextColor(ACCENT);
            go.setGravity(Gravity.END);
            LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(-1, -2);
            glp.topMargin = dp(8);
            c.addView(go, glp);

            c.setOnClickListener(v -> {
                Intent i = new Intent(this, DramaBookActivity.class);
                i.putExtra("bookId", b.id);
                startActivity(i);
            });
            c.setOnLongClickListener(v -> {
                new GlassDialog(this).setTitle("删除《" + b.title + "》")
                        .setMessage("只删书架里的这本，原文件不动。")
                        .setPositiveButton("删除", (d, w) -> {
                            store.delete(b.id);
                            rebuild();
                        })
                        .setNegativeButton("取消", null).show();
                return true;
            });
            box.addView(c);
        }

        box.addView(sectionTitle("说明", true));
        box.addView(para("短剧：按场景出分镜表（镜号 / 景别 / 画面 / 台词 / 时长 / 视频提示词）。场与场之间会先判关系：同地点同时段直接承接，换地点补空间转场，跨时间补时间转场，人物第一次开口前先给介绍镜，换人说话时先给听的人半个反应——连着看不会有断片。可 AI 通读润色成摄影指导口径，导出 Markdown 与 JSON。\n"
                + "互动剧：场景主线 + 交谈 / 细节 分支 + 三种结局，带好感与线索数值、自动存档；每个节点都有画面（AI 配图或程序化插画）。\n"
                + "解析是本地规则引擎，不联网也能用；AI 只负责润色、支线改写与配图。", 11f, SUB));

        AppLog.log(this, AppLog.UI, "打开文剧工坊，书架 " + books.size() + " 本");
    }

    private void rebuild() {
        box.removeAllViews();
        build();
        Theme.unifyButtons(root);
    }

    // ================= 导入 =================

    private void pickTxt() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        try {
            startActivityForResult(i, REQ_TXT);
        } catch (Exception e) {
            toast("打不开文件选择器：" + e.getMessage());
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_TXT && res == RESULT_OK && data != null && data.getData() != null) {
            importUri(data.getData());
        }
    }

    private void importUri(Uri uri) {
        final GlassDialog d = progressDialog("正在导入");
        new Thread(() -> {
            try {
                InputStream in = getContentResolver().openInputStream(uri);
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
                in.close();
                String text = TextEngine.decode(bo.toByteArray());
                if (text.trim().isEmpty()) throw new IllegalStateException("文件是空的");
                String name = queryName(uri);
                if (name.toLowerCase().endsWith(".txt")) name = name.substring(0, name.length() - 4);
                DramaModel.Book b = store.add(text, name, "本地导入");
                runOnUiThread(() -> {
                    d.dismiss();
                    toast("已导入《" + b.title + "》" + b.chapterCount + " 章");
                    AppLog.log(this, AppLog.SYS, "文剧工坊导入 TXT：" + b.title + " · " + b.charCount + " 字");
                    rebuild();
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    d.dismiss();
                    new GlassDialog(this).setTitle("导入失败")
                            .setMessage(String.valueOf(e.getMessage()))
                            .setPositiveButton("知道了", null).show();
                });
            }
        }, "drama-import").start();
    }

    private String queryName(Uri uri) {
        try {
            android.database.Cursor c = getContentResolver().query(uri, null, null, null, null);
            if (c != null) {
                int idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                if (idx >= 0 && c.moveToFirst()) {
                    String s = c.getString(idx);
                    c.close();
                    return s == null ? "本地导入" : s;
                }
                c.close();
            }
        } catch (Exception ignored) {
        }
        return "本地导入";
    }

    private void pasteDialog() {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(16), dp(8), dp(16), dp(8));

        final EditText title = Theme.input(this, "书名（可留空）", 1);
        wrap.addView(title);

        final EditText body = new EditText(this);
        body.setHint("把小说正文粘进来");
        body.setTextSize(sz(12.5f));
        body.setTextColor(TEXT);
        body.setHintTextColor(SUB);
        body.setBackground(rounded(CARD, dp(Theme.R_SM), LINE));
        body.setPadding(dp(12), dp(10), dp(12), dp(10));
        body.setMinLines(8);
        body.setGravity(Gravity.TOP);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, dp(220));
        blp.topMargin = dp(10);
        wrap.addView(body, blp);

        ScrollView sv = new ScrollView(this);
        sv.addView(wrap);
        new GlassDialog(this)
                .setTitle("粘贴文本")
                .setView(sv)
                .setPositiveButton("导入", (d, w) -> {
                    String text = body.getText().toString();
                    if (text.trim().isEmpty()) {
                        toast("正文是空的");
                        return;
                    }
                    String name = title.getText().toString().trim();
                    if (name.isEmpty()) name = "粘贴导入 " + android.text.format.DateFormat.format("MM-dd HH:mm", System.currentTimeMillis());
                    DramaModel.Book b = store.add(text, name, "粘贴导入");
                    toast("已导入《" + b.title + "》" + b.chapterCount + " 章");
                    rebuild();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void pickFromWorks() {
        AppState st = AppState.load(this);   // 直接进本页时也保证读到最新书架
        AppState.Book[] books = st.books;
        if (books == null || books.length == 0) {
            toast("「我的作品」里还没有书");
            return;
        }
        String[] names = new String[books.length];
        for (int i = 0; i < books.length; i++) {
            AppState.Book b = books[i];
            String title = b.outline != null && b.outline.title != null && !b.outline.title.isEmpty()
                    ? b.outline.title : (b.genreName == null || b.genreName.isEmpty() ? "未命名作品" : b.genreName + "作品");
            names[i] = title + " · " + (b.textChapters == null ? 0 : b.textChapters.length) + " 章";
        }
        new GlassDialog(this)
                .setTitle("从我的作品导入")
                .setItems(names, (d, which) -> {
                    AppState.Book b = books[which];
                    StringBuilder sb = new StringBuilder();
                    if (b.textChapters != null) {
                        for (AppState.TextChapter tc : b.textChapters) {
                            if (tc == null || tc.sentences == null || tc.sentences.trim().isEmpty()) continue;
                            sb.append(tc.title == null ? "" : tc.title).append("\n");
                            sb.append(tc.sentences).append("\n\n");
                        }
                    }
                    if (sb.length() == 0) {
                        toast("这本还没有正文，先去写几章");
                        return;
                    }
                    String title = b.outline != null && b.outline.title != null && !b.outline.title.isEmpty()
                            ? b.outline.title : "我的作品";
                    DramaModel.Book nb = store.add(sb.toString(), title, "我的作品");
                    toast("已导入《" + nb.title + "》" + nb.chapterCount + " 章");
                    AppLog.log(this, AppLog.SYS, "文剧工坊从作品导入：" + nb.title + " · " + nb.charCount + " 字");
                    rebuild();
                })
                .setNegativeButton("取消", null)
                .show();
    }
}