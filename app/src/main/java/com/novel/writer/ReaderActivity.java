package com.novel.writer;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * 阅读器：参考主流阅读软件核心功能——目录跳转、字号调节、背景切换、进度显示。
 * 支持阅读：自己的作品（type=book）/ 小说库导入的小说（type=novel）。
 */
public class ReaderActivity extends Activity {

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

    private String type;      // book / novel
    private long id;
    private String bookTitle = "";
    private String[] chapters = new String[0];   // 章节标题
    private String[] contents = new String[0];   // 章节正文
    private int cur = 0;
    private int fontSize = 16;
    private int bgMode = 0;   // 0深色 1护眼 2白

    private LinearLayout root;
    private ScrollView scroll;
    private TextView body;
    private TextView titleView;
    private TextView infoView;
    private LinearLayout topBar;
    private LinearLayout bottomBar;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AppLog.init(this);
        AppState.load(this);
        applyTheme();
        type = getIntent().getStringExtra("type");
        id = getIntent().getLongExtra("id", -1);
        AppLog.log(this, AppLog.UI, "进入阅读器（类型=" + (type == null ? "未知" : type) + "）");
        loadSource();
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(0, Theme.statusBarHeight(this), 0, 0);
        applyBg(root);
        Theme.applyStatusBar(this);
        setContentView(root);
        buildUi();
        showChapter();
    }

    private void loadSource() {
        if (type != null && type.equals("novel")) {
            AppDB.Novel n = AppDB.get(this).getNovel(id);
            if (n == null) { bookTitle = "无法读取"; return; }
            bookTitle = n.title.isEmpty() ? "未命名" : n.title;
            splitByChapters(n.content);
        } else {
            AppState.Book b = AppState.get().book();
            if (b == null) { bookTitle = "未打开作品"; return; }
            bookTitle = b.displayTitle();
            if (b.textChapters == null || b.textChapters.length == 0) {
                chapters = new String[]{"（暂无章节，请先写正文）"};
                contents = new String[]{"先去「写书 → 成书」写几章正文，再回来阅读吧。"};
            } else {
                chapters = new String[b.textChapters.length];
                contents = new String[b.textChapters.length];
                for (int i = 0; i < b.textChapters.length; i++) {
                    chapters[i] = "第" + (i + 1) + "章";
                    contents[i] = b.textChapters[i] == null ? "" : b.textChapters[i].sentences;
                }
            }
        }
    }

    private void splitByChapters(String content) {
        if (content == null || content.trim().isEmpty()) {
            chapters = new String[]{"（空）"};
            contents = new String[]{"（无内容）"};
            return;
        }
        String[] lines = content.split("\n");
        java.util.List<String> titles = new java.util.ArrayList<>();
        java.util.List<String> bodies = new java.util.ArrayList<>();
        StringBuilder curBody = new StringBuilder();
        String curTitle = "正文";
        for (String ln : lines) {
            String t = ln.trim();
            if (t.matches("^第[0-9一二三四五六七八九十百千]+[章回节卷].*") && t.length() < 40) {
                titles.add(curTitle);
                bodies.add(curBody.toString());
                curTitle = t;
                curBody = new StringBuilder();
            } else {
                curBody.append(ln).append("\n");
            }
        }
        titles.add(curTitle);
        bodies.add(curBody.toString());
        chapters = titles.toArray(new String[0]);
        contents = bodies.toArray(new String[0]);
    }

    private void buildUi() {
        // 顶栏
        topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(12), dp(12), dp(12), dp(6));
        root.addView(topBar);

        Button back = new Button(this);
        back.setText("←");
        back.setTextColor(ACCENT);
        back.setTextSize(sz(16));
        back.setBackground(rounded(CARD, dp(Theme.R_MD), LINE));
        topBar.addView(back, new LinearLayout.LayoutParams(dp(46), dp(40)));
        back.setOnClickListener(v -> finish());

        titleView = new TextView(this);
        titleView.setText(bookTitle);
        titleView.setTextColor(TEXT);
        titleView.setTextSize(sz(16));
        titleView.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        titleView.setSingleLine(true);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -2, 1f);
        tlp.leftMargin = dp(10);
        topBar.addView(titleView, tlp);

        Button menu = new Button(this);
        menu.setText("目录");
        menu.setTextColor(TEXT);
        menu.setTextSize(sz(13));
        menu.setBackground(rounded(CARD, dp(Theme.R_MD), LINE));
        topBar.addView(menu);
        menu.setOnClickListener(v -> showCatalog());

        // 正文区
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        body = new TextView(this);
        body.setTextColor(TEXT);
        body.setTextSize(fontSize * Theme.scale());
        body.setLineSpacing(dp(6), 1f);
        body.setPadding(dp(20), dp(14), dp(20), dp(30));
        scroll.addView(body);

        // 底栏
        // 阅读页底栏：与写作页同款浮动玻璃条
        bottomBar = Theme.floatingBar(this, true);
        root.addView(bottomBar, Theme.barLp(this));
        Theme.setBarSource(bottomBar, scroll);

        Button prev = new Button(this);
        prev.setText("上一章");
        prev.setTextColor(TEXT);
        prev.setTextSize(sz(12));
        prev.setBackground(rounded(CARD, dp(Theme.R_MD), LINE));
        bottomBar.addView(prev, new LinearLayout.LayoutParams(0, -2, 1f));
        prev.setOnClickListener(v -> {
            if (cur > 0) { cur--; showChapter(); } else Toast.makeText(this, "已是第一章", Toast.LENGTH_SHORT).show();
        });

        infoView = new TextView(this);
        infoView.setTextColor(SUB);
        infoView.setTextSize(sz(11));
        infoView.setGravity(Gravity.CENTER);
        bottomBar.addView(infoView, new LinearLayout.LayoutParams(0, -2, 1));

        Button next = new Button(this);
        next.setText("下一章");
        next.setTextColor(TEXT);
        next.setTextSize(sz(12));
        next.setBackground(rounded(CARD, dp(Theme.R_MD), LINE));
        bottomBar.addView(next, new LinearLayout.LayoutParams(0, -2, 1f));
        next.setOnClickListener(v -> {
            if (cur < chapters.length - 1) { cur++; showChapter(); } else Toast.makeText(this, "已是最后一章", Toast.LENGTH_SHORT).show();
        });

        // 设置行
        LinearLayout setBar = new LinearLayout(this);
        setBar.setOrientation(LinearLayout.HORIZONTAL);
        setBar.setGravity(Gravity.CENTER_VERTICAL);
        setBar.setPadding(dp(10), dp(2), dp(10), dp(2));
        setBar.setBackground(Theme.glassSoft(this, Theme.R_LG));
        root.addView(setBar, Theme.barLp(this));
        setBar.addView(smallBtn("A-", v -> { if (fontSize > 12) { fontSize -= 2; applyFont(); } }));
        setBar.addView(smallBtn("A+", v -> { if (fontSize < 28) { fontSize += 2; applyFont(); } }));
        setBar.addView(smallBtn("深色", v -> { bgMode = 0; applyBg(root); }));
        setBar.addView(smallBtn("护眼", v -> { bgMode = 1; applyBg(root); }));
        setBar.addView(smallBtn("白底", v -> { bgMode = 2; applyBg(root); }));
        setBar.addView(smallBtn("去改写", v -> sendToRewrite()));
    }

    /** 把当前整本书送进「分段改写」：大文本走缓存文件，避免 Intent 传输超限 */
    private void sendToRewrite() {
        StringBuilder sb = new StringBuilder();
        for (String c : contents) {
            if (c == null) continue;
            sb.append(c).append("\n\n");
        }
        String all = sb.toString().trim();
        if (all.length() < 50) {
            Toast.makeText(this, "这本没什么正文可改写", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            java.io.File f = new java.io.File(getCacheDir(), "to_rewrite.txt");
            java.io.FileOutputStream fos = new java.io.FileOutputStream(f);
            fos.write(all.getBytes("UTF-8"));
            fos.close();
            android.content.Intent i = new android.content.Intent(this, RewriteActivity.class);
            i.putExtra("path", f.getAbsolutePath());
            i.putExtra("title", bookTitle);
            startActivity(i);
            AppLog.log(this, AppLog.UI, "从阅读页送去分段改写：" + all.length() + " 字");
        } catch (Exception e) {
            Toast.makeText(this, "送去改写失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private Button smallBtn(String label, View.OnClickListener click) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextColor(ACCENT);
        b.setTextSize(sz(12));
        b.setBackground(rounded(CARD, dp(Theme.R_SM), LINE));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
        lp.rightMargin = dp(6);
        b.setLayoutParams(lp);
        b.setOnClickListener(click);
        return b;
    }

    private void showChapter() {
        if (cur < 0 || cur >= chapters.length) cur = 0;
        titleView.setText(bookTitle + " · " + chapters[cur]);
        body.setText(contents[cur]);
        infoView.setText((cur + 1) + "/" + chapters.length + " 章 · " + chapters[cur].length() + " 字");
        scroll.post(new Runnable() {
            @Override public void run() { scroll.fullScroll(ScrollView.FOCUS_UP); }
        });
    }

    private void applyFont() {
        body.setTextSize(fontSize * Theme.scale());
        body.setLineSpacing(dp(fontSize / 2), 1f);
    }

    private void applyBg(View v) {
        int bg, tx, sub, card;
        if (bgMode == 1) { bg = 0xFFF5EFE2; tx = 0xFF4A4238; sub = 0xFF8A7F6E; card = 0xFFEAE1CE; }
        else if (bgMode == 2) { bg = 0xFFF7F7F5; tx = 0xFF333333; sub = 0xFF888888; card = 0xFFEDEDEB; }
        else { bg = Theme.bg(); tx = TEXT; sub = SUB; card = CARD; }
        v.setBackgroundColor(bg);
        if (body != null) body.setTextColor(tx);
        if (titleView != null) titleView.setTextColor(tx);
        if (infoView != null) infoView.setTextColor(sub);
        // 浅色背景档（护眼/白底）用深色状态栏图标，深色档用浅色图标
        android.view.Window w = getWindow();
        w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(bg));
        w.setStatusBarColor(0x00000000);
        w.setNavigationBarColor(bg);
        android.view.View d = w.getDecorView();
        int flags = d.getSystemUiVisibility();
        if (bgMode == 1 || bgMode == 2) flags |= android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        else flags &= ~android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        d.setSystemUiVisibility(flags);
    }

    private void showCatalog() {
        AlertDialog.Builder b = new Theme.DialogBuilder(this);
        b.setTitle("目录 · " + bookTitle);
        b.setItems(chapters, (dialog, which) -> { cur = which; showChapter(); });
        b.setNegativeButton("取消", null);
        b.show();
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
