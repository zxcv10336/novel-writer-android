package com.novel.writer;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.List;

/**
 * 小说库：上传本地小说（txt）、AI 拆书分析、在线阅读。
 */
public class LibraryActivity extends Activity {

    private static final int REQ_OPEN = 1001;
    private int DARK;
    private int CARD;
    private int ACCENT;
    private int TEXT;
    private int SUB;
    private int LINE;

    private void applyTheme() {
        DARK = Theme.onAccent();
        CARD = Theme.card();
        ACCENT = Theme.accent();
        TEXT = Theme.text();
        SUB = Theme.sub();
        LINE = Theme.line();
    }

    private float sz(float base) { return Theme.fs(base); }

    private LinearLayout root;
    private LinearLayout pageBox;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AppLog.init(this);
        AppState.load(this);
        applyTheme();
        Theme.applyStatusBar(this);
        AppLog.log(this, AppLog.UI, "进入小说库页面");
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0x00000000);
        root.setPadding(0, Theme.statusBarHeight(this), 0, 0);
        setContentView(Theme.shell(this, root));
        root.addView(buildHeader());
        pageBox = new LinearLayout(this);
        pageBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(pageBox, new LinearLayout.LayoutParams(-1, 0, 1f));
        render();
    }

    private View buildHeader() {
        return Theme.pageHeader(this, "小说库", "上传小说 · AI 拆书参考", v -> finish());
    }

    private void render() {
        applyTheme();
        Theme.applyStatusBar(this);
        pageBox.removeAllViews();
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(8), dp(16), dp(20));
        sv.addView(box);
        pageBox.addView(sv);

        Button upBtn = new Button(this);
        upBtn.setText("＋ 上传本地小说（txt）");
        upBtn.setTextColor(DARK);
        upBtn.setTextSize(sz(14));
        upBtn.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        upBtn.setBackground(rounded(ACCENT, dp(10), ACCENT));
        box.addView(upBtn);
        upBtn.setOnClickListener(v -> {
            AppLog.log(this, AppLog.UI, "点击导入本地 txt 小说");
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("text/plain");
            try { startActivityForResult(i, REQ_OPEN); }
            catch (Exception e) { Toast.makeText(this, "系统文件选择器不可用", Toast.LENGTH_SHORT).show(); }
        });

        TextView hint = new TextView(this);
        hint.setText("导入的小说会存入本地数据库，AI 写作时可参考其结构（拆书）。");
        hint.setTextColor(SUB);
        hint.setTextSize(sz(12));
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(-1, -2);
        hl.topMargin = dp(6);
        box.addView(hint, hl);

        List<AppDB.Novel> novels = AppDB.get(this).getNovels();
        if (novels.isEmpty()) {
            TextView e = new TextView(this);
            e.setText("小说库还是空的——点上面按钮导入一本 txt 小说。\n（推荐导入你喜欢的网文，用于拆书学习）");
            e.setTextColor(SUB);
            e.setTextSize(sz(13));
            e.setLineSpacing(dp(4), 1f);
            LinearLayout.LayoutParams el = new LinearLayout.LayoutParams(-1, -2);
            el.topMargin = dp(24);
            box.addView(e, el);
            return;
        }

        for (final AppDB.Novel n : novels) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(16), dp(14), dp(16), dp(14));
            card.setBackground(rounded(CARD, dp(Theme.R_MD), LINE));
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, -2);
            cl.topMargin = dp(10);
            box.addView(card, cl);
            card.setOnClickListener(v -> openAnalysis(n.id));

            LinearLayout head = new LinearLayout(this);
            head.setOrientation(LinearLayout.HORIZONTAL);
            head.setGravity(Gravity.CENTER_VERTICAL);
            card.addView(head);
            LinearLayout info = new LinearLayout(this);
            info.setOrientation(LinearLayout.VERTICAL);
            head.addView(info, new LinearLayout.LayoutParams(0, -2, 1f));
            TextView tt = new TextView(this);
            tt.setText(n.title.isEmpty() ? "未命名小说" : n.title);
            tt.setTextColor(TEXT);
            tt.setTextSize(sz(15));
            tt.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            info.addView(tt);
            TextView meta = new TextView(this);
            meta.setText((n.author.isEmpty() ? "未知作者" : n.author) + " · " + n.chars + " 字"
                    + (n.breakdown != null && !n.breakdown.isEmpty() ? " · 已拆书" : " · 未拆书"));
            meta.setTextColor(SUB);
            meta.setTextSize(sz(12));
            info.addView(meta);
            TextView del = new TextView(this);
            del.setText("删除");
            del.setTextColor(0xFFC96F6F);
            del.setTextSize(sz(13));
            del.setPadding(dp(8), dp(4), dp(2), dp(4));
            head.addView(del);
            del.setOnClickListener(v -> {
                AppLog.log(this, AppLog.SAVE, "从小说库删除：" + n.title);
                AppDB.get(this).deleteNovel(n.id);
                render();
            });

            // 操作行
            LinearLayout ops = new LinearLayout(this);
            ops.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams ol = new LinearLayout.LayoutParams(-1, -2);
            ol.topMargin = dp(8);
            card.addView(ops, ol);
            ops.addView(opBtn("📖 阅读", false, v -> {
                AppLog.log(this, AppLog.UI, "阅读参考小说：" + n.title);
                Intent i = new Intent(this, ReaderActivity.class);
                i.putExtra("type", "novel");
                i.putExtra("id", n.id);
                startActivity(i);
            }));
            ops.addView(opBtn("📊 图谱", true, v -> openAnalysis(n.id)));
        }
        Theme.unifyButtons(root);
    }

    private void openAnalysis(long id) {
        AppLog.log(this, AppLog.UI, "进入拆书图谱页：小说 id=" + id);
        Intent i = new Intent(this, AnalysisActivity.class);
        i.putExtra("kind", "novel");
        i.putExtra("id", id);
        startActivity(i);
    }

    private Button opBtn(String label, boolean accent, View.OnClickListener click) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(sz(12));
        b.setPadding(dp(10), dp(6), dp(10), dp(6));
        if (accent) { b.setTextColor(DARK); b.setBackground(rounded(ACCENT, dp(8), ACCENT)); b.setTypeface(Typeface.DEFAULT, Typeface.BOLD); }
        else { b.setTextColor(TEXT); b.setBackground(rounded(CARD, dp(Theme.R_MD), LINE)); }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
        lp.rightMargin = dp(6);
        b.setLayoutParams(lp);
        b.setOnClickListener(click);
        return b;
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_OPEN && resultCode == RESULT_OK && data != null && data.getData() != null) {
            final Uri uri = data.getData();
            String name = queryName(uri);
            new Thread(new Runnable() {
                @Override public void run() {
                    try {
                        String content = readUri(uri);
                        final String title = extractTitle(name, content);
                        final String author = extractAuthor(content);
                        final long id = AppDB.get(LibraryActivity.this).addNovel(title, author, content);
                        runOnUiThread(new Runnable() {
                            @Override public void run() {
                                if (id > 0) {
                                    AppLog.log(LibraryActivity.this, AppLog.SAVE, "导入小说入库：《" + title + "》");
                                    Toast.makeText(LibraryActivity.this, "导入成功：《" + title + "》", Toast.LENGTH_LONG).show();
                                    render();
                                } else {
                                    AppLog.log(LibraryActivity.this, AppLog.SAVE, "导入小说失败：《" + title + "》");
                                    Toast.makeText(LibraryActivity.this, "导入失败", Toast.LENGTH_SHORT).show();
                                }
                            }
                        });
                    } catch (final Exception e) {
                        runOnUiThread(new Runnable() {
                            @Override public void run() {
                                Toast.makeText(LibraryActivity.this, "读取文件失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
                            }
                        });
                    }
                }
            }).start();
        }
    }

    private String queryName(Uri uri) {
        try {
            android.database.Cursor c = getContentResolver().query(uri, null, null, null, null);
            if (c != null && c.moveToFirst()) {
                int idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) {
                    String n = c.getString(idx);
                    c.close();
                    return n;
                }
                c.close();
            }
        } catch (Exception e) { }
        return "小说" + System.currentTimeMillis() % 10000;
    }

    private String readUri(Uri uri) throws Exception {
        InputStream is = getContentResolver().openInputStream(uri);
        BufferedReader r = new BufferedReader(new InputStreamReader(is, "UTF-8"));
        StringBuilder sb = new StringBuilder();
        char[] buf = new char[4096];
        int n;
        while ((n = r.read(buf)) > 0) sb.append(buf, 0, n);
        r.close();
        return sb.toString();
    }

    private String extractTitle(String fileName, String content) {
        String t = fileName;
        if (t.contains(".")) t = t.substring(0, t.lastIndexOf('.'));
        // 尝试从内容第一行提取书名（如：书名：《XXX》）
        String first = content == null ? "" : content.split("\n")[0].trim();
        if (first.contains("《") && first.contains("》")) {
            int a = first.indexOf('《'), b = first.indexOf('》');
            if (b > a) return first.substring(a + 1, b);
        }
        return t;
    }

    private String extractAuthor(String content) {
        if (content == null) return "";
        String[] lines = content.split("\n");
        for (String l : lines) {
            String t = l.trim();
            if (t.contains("作者") && t.contains("：")) {
                int i = t.indexOf('：');
                String a = t.substring(i + 1).trim();
                if (a.length() > 0 && a.length() < 20) return a;
            }
        }
        return "";
    }

    private GradientDrawable rounded(int fill, int r, int stroke) {
        // 亚克力：卡片走半透明玻璃渐变，其它填充保持纯色；一律无描边、无阴影
        if (fill == CARD) {
            int a = (fill >>> 24) & 0xFF;
            int top = Theme.withAlpha(Theme.blend(fill, 0xFFFFFFFF, 0.06f), a);
            int bottom = Theme.withAlpha(Theme.blend(fill, Theme.bg(), 0.30f), Math.max(150, a - 16));
            GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{top, bottom});
            g.setCornerRadius(r);
            return g;
        }
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(r);
        return g;
    }

    /** 统一间距换算：全 App 硬编码的 dp 值乘以 SPACE，整体拉开呼吸感 */
    private int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP,
                v * Theme.SPACE, getResources().getDisplayMetrics());
    }
}
