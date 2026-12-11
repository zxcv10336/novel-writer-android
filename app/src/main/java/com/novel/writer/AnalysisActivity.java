package com.novel.writer;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * 通用分析页（纯原生动态构建，无 WebView）：
 * kind = novel：小说库拆书图谱（人物 / 势力 / 情节脉络 / 关系网络 / 世界观 / 为什么这么写 / 这么写的好处 / 可改进），底部「开始阅读」入口。
 * kind = book：我的作品实时状态看板（世界观 / 人物状态 / 人物关系 / 情节现状 / 后续建议），随章节更新由 AI 重新梳理。
 * 拆书条目与作品分析内容均由第三方 AI 完善；未配置第三方 Key 时明确提示，不做本地兜底。
 */
public class AnalysisActivity extends Activity {

    /** 解析后的分节 */
    public static class Section {
        public String title;
        public String body;
        public Section(String t, String b) { title = t; body = b; }
    }

    // ---------- 分节解析：按【标题】切分 AI 返回文本 ----------
    public static List<Section> parseSections(String text) {
        List<Section> list = new ArrayList<>();
        if (text == null || text.trim().isEmpty()) return list;
        String[] lines = text.split("\n");
        String curTitle = null;
        StringBuilder curBody = new StringBuilder();
        for (String raw : lines) {
            String line = raw == null ? "" : raw;
            String t = line.trim();
            if (t.startsWith("【") && t.endsWith("】") && t.length() >= 3) {
                if (curTitle != null) list.add(new Section(curTitle, curBody.toString().trim()));
                curTitle = t.substring(1, t.length() - 1).trim();
                curBody = new StringBuilder();
            } else if (curTitle != null) {
                if (curBody.length() > 0) curBody.append("\n");
                curBody.append(line);
            } else {
                // 【】之前的前言并入一个默认节
                if (list.isEmpty()) list.add(new Section("分析报告", ""));
                if (list.get(0).title.equals("分析报告")) {
                    if (list.get(0).body.length() > 0) list.get(0).body += "\n";
                    list.get(0).body += line;
                }
            }
        }
        if (curTitle != null) list.add(new Section(curTitle, curBody.toString().trim()));
        return list;
    }

    private int DARK, CARD, ACCENT, TEXT, SUB, LINE;

    private void applyTheme() {
        DARK = Theme.onAccent();
        CARD = Theme.card();
        ACCENT = Theme.accent();
        TEXT = Theme.text();
        SUB = Theme.sub();
        LINE = Theme.line();
    }

    private float sz(float base) { return Theme.fs(base); }

    private String kind;          // novel / book
    private long novelId = -1;
    private String bookId = "";

    private AppDB.Novel novel;
    private AppState.Book book;

    private LinearLayout root;
    private LinearLayout bodyBox;
    private TextView statusView;
    private Button actionBtn;
    private boolean busy = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AppLog.init(this);
        AppState.load(this);
        applyTheme();
        Theme.applyStatusBar(this);

        kind = getIntent().getStringExtra("kind");
        if (kind == null) kind = "novel";
        novelId = getIntent().getLongExtra("id", -1);
        bookId = getIntent().getStringExtra("bookId") == null ? "" : getIntent().getStringExtra("bookId");

        if ("novel".equals(kind)) {
            novel = AppDB.get(this).getNovel(novelId);
            AppLog.log(this, AppLog.UI, "进入小说拆书图谱页：" + (novel == null ? "小说不存在" : novel.title));
            if (novel == null) { Toast.makeText(this, "小说不存在或已被删除", Toast.LENGTH_LONG).show(); finish(); return; }
        } else {
            book = findBook(bookId);
            AppLog.log(this, AppLog.UI, "进入作品实时看板：" + (book == null ? "作品不存在" : book.displayTitle()));
            if (book == null) { Toast.makeText(this, "作品不存在或已被删除", Toast.LENGTH_LONG).show(); finish(); return; }
        }

        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0x00000000);
        root.setPadding(0, Theme.statusBarHeight(this), 0, 0);
        setContentView(Theme.shell(this, root));
        render();

        // 首次进入、尚无分析结果时自动触发 AI 分析；作品看板若正文较上次分析有新增，自动刷新梳理
        if (currentAnalysisText().trim().isEmpty()) {
            triggerAnalyze();
        } else if ("book".equals(kind) && bookCharCount() > book.analysisChars) {
            AppLog.log(this, AppLog.AI, "正文较上次分析新增，自动刷新作品状态看板");
            triggerAnalyze();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        AppState.load(this);
        applyTheme();
        Theme.applyStatusBar(this);
        // 重新绑定数据源，避免写到重载前的旧实例
        if ("novel".equals(kind)) novel = AppDB.get(this).getNovel(novelId);
        else {
            book = findBook(bookId);
            if (book == null) { Toast.makeText(this, "作品不存在或已被删除", Toast.LENGTH_LONG).show(); finish(); return; }
        }
        if (root != null) setContentView(Theme.shell(this, root));
        render();
        // 从阅读/写作页返回后，若正文又有新增，自动刷新看板
        if (!busy && "book".equals(kind) && book != null && !book.analysis.trim().isEmpty()
                && bookCharCount() > book.analysisChars) {
            AppLog.log(this, AppLog.AI, "返回后检测到正文新增，自动刷新作品状态看板");
            triggerAnalyze();
        }
    }

    private AppState.Book findBook(String id) {
        if (AppState.get().books == null) return null;
        for (AppState.Book b : AppState.get().books) if (b != null && b.id != null && b.id.equals(id)) return b;
        return null;
    }

    private String currentAnalysisText() {
        if ("novel".equals(kind)) return novel == null ? "" : novel.breakdown;
        return book == null ? "" : book.analysis;
    }

    private String currentTitle() {
        if ("novel".equals(kind)) return novel == null ? "未命名小说" : (novel.title.isEmpty() ? "未命名小说" : novel.title);
        return book == null ? "未命名作品" : book.displayTitle();
    }

    private int bookCharCount() {
        if (book == null || book.textChapters == null) return 0;
        int n = 0;
        for (AppState.TextChapter c : book.textChapters) if (c != null) n += c.chars();
        return n;
    }

    private int bookChapterDone() {
        if (book == null || book.textChapters == null) return 0;
        int n = 0;
        for (AppState.TextChapter c : book.textChapters) if (c != null && !c.sentences.trim().isEmpty()) n++;
        return n;
    }

    private void render() {
        applyTheme();
        Theme.applyStatusBar(this);
        root.removeAllViews();
        root.addView(buildHeader());

        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setVerticalScrollBarEnabled(false);
        bodyBox = new LinearLayout(this);
        bodyBox.setOrientation(LinearLayout.VERTICAL);
        bodyBox.setPadding(dp(16), dp(6), dp(16), dp(16));
        sv.addView(bodyBox);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        bodyBox.addView(buildInfoCard());

        statusView = new TextView(this);
        statusView.setTextColor(SUB);
        statusView.setTextSize(sz(12));
        statusView.setLineSpacing(dp(3), 1f);
        bodyBox.addView(statusView);

        actionBtn = new Button(this);
        actionBtn.setTextSize(sz(13));
        actionBtn.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        actionBtn.setPadding(dp(12), dp(8), dp(12), dp(8));
        LinearLayout.LayoutParams ablp = new LinearLayout.LayoutParams(-1, -2);
        ablp.topMargin = dp(10);
        bodyBox.addView(actionBtn, ablp);
        actionBtn.setOnClickListener(v -> triggerAnalyze());

        renderAnalysis();
        root.addView(buildReadBar());
        refreshAction();
        Theme.unifyButtons(root);
    }

    private View buildHeader() {
        boolean isNovel = "novel".equals(kind);
        return Theme.pageHeader(this,
                isNovel ? "拆书图谱" : "作品状态看板",
                isNovel ? "人物 · 势力 · 情节 · 关系图谱与写作手法拆解"
                        : "世界观 · 人物 · 关系 · 情节现状实时梳理",
                v -> finish());
    }

    private View buildInfoCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        card.setBackground(rounded(CARD, dp(Theme.R_MD), LINE));

        TextView title = new TextView(this);
        title.setText("《" + currentTitle() + "》");
        title.setTextColor(TEXT);
        title.setTextSize(sz(17));
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        card.addView(title);

        TextView meta = new TextView(this);
        meta.setTextColor(SUB);
        meta.setTextSize(sz(12));
        meta.setLineSpacing(dp(3), 1f);
        if ("novel".equals(kind)) {
            meta.setText((novel.author.isEmpty() ? "未知作者" : novel.author) + " · 全文 " + novel.chars + " 字 · AI 拆书图谱");
        } else {
            StringBuilder mb = new StringBuilder();
            mb.append("已写 ").append(bookChapterDone()).append(" 章 · 共 ").append(bookCharCount()).append(" 字");
            if (book.analysisTime > 0)
                mb.append(" · 上次梳理 ")
                        .append(new SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(new Date(book.analysisTime)));
            if (book.outline != null && !book.outline.mainline.isEmpty())
                mb.append("\n主线：").append(book.outline.mainline);
            meta.setText(mb.toString());
        }
        card.addView(meta);

        // 分隔线 + 图谱概览
        View div = new View(this);
        div.setBackgroundColor(LINE);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, dp(1));
        dlp.topMargin = dp(10);
        dlp.bottomMargin = dp(8);
        card.addView(div, dlp);

        TextView overview = new TextView(this);
        String ov;
        List<Section> secs = parseSections(currentAnalysisText());
        int entries = 0;
        for (Section s : secs) entries += countEntries(s.body);
        if ("novel".equals(kind)) {
            ov = "图谱概览：共 " + secs.size() + " 节 · " + entries + " 条要点";
        } else {
            int done = bookChapterDone(), total = book == null || book.textChapters == null ? 0 : book.textChapters.length;
            ov = "写作进度：" + done + "/" + total + " 章 · 图谱 " + secs.size() + " 节 · " + entries + " 条要点";
        }
        overview.setText(ov);
        overview.setTextColor(ACCENT);
        overview.setTextSize(sz(12));
        overview.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        card.addView(overview);
        return card;
    }

    private void renderAnalysis() {
        // 移除分节卡片（保留 infoCard / statusView / actionBtn）
        int keep = bodyBox.getChildCount();
        while (bodyBox.getChildCount() > keep) bodyBox.removeView(bodyBox.getChildAt(bodyBox.getChildCount() - 1));

        String text = currentAnalysisText();
        if (busy) {
            statusView.setText("AI 正在梳理图谱与写作分析，请稍候…");
            actionBtn.setText("分析中…");
            actionBtn.setEnabled(false);
            return;
        }
        if (text == null || text.trim().isEmpty()) {
            statusView.setText("暂无分析结果，点击下方按钮由 AI 生成分节图谱。");
            actionBtn.setText("novel".equals(kind) ? "🔍 AI 生成拆书图谱" : "🤖 AI 生成作品状态分析");
            actionBtn.setEnabled(true);
            actionBtn.setBackground(rounded(ACCENT, dp(10), ACCENT));
            actionBtn.setTextColor(DARK);
            return;
        }

        if ("novel".equals(kind)) {
            statusView.setText("已由 AI 完成拆书图谱；可随时点下方按钮重新分析。");
        } else {
            String time = book.analysisTime > 0
                    ? new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(new Date(book.analysisTime))
                    : "";
            statusView.setText((time.isEmpty() ? "" : "上次分析：" + time + "　") + "章节更新后可点下方按钮刷新世界观、人物、关系与情节现状。");
        }
        actionBtn.setText("🔄 重新分析");
        actionBtn.setEnabled(true);
        actionBtn.setBackground(rounded(CARD, dp(Theme.R_MD), LINE));
        actionBtn.setTextColor(TEXT);

        List<Section> sections = parseSections(text);
        // 图谱概览条：节数与条目统计
        bodyBox.addView(buildSectionOverview(sections));
        for (int i = 0; i < sections.size(); i++) addSectionCard(i, sections.get(i));
    }

    /** 统计一节正文的要点条目数（非空行数，跳过 markdown 符号） */
    private int countEntries(String body) {
        if (body == null || body.trim().isEmpty()) return 0;
        int n = 0;
        for (String raw : body.split("\n")) {
            String l = raw.replaceAll("\\*\\*", "").replaceAll("^\\s*[-•·>|\\d.、]+", "").trim();
            if (l.isEmpty()) continue;
            n++;
        }
        return n;
    }

    /** 图谱概览条：位于操作按钮下方，展示各节条目数量分布（可横向滚动） */
    private View buildSectionOverview(List<Section> sections) {
        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        hsv.setFillViewport(false);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(-1, -2);
        hlp.topMargin = dp(12);
        hsv.setLayoutParams(hlp);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(2), 0, dp(2), 0);
        hsv.addView(bar);

        for (int i = 0; i < sections.size(); i++) {
            Section s = sections.get(i);
            int n = countEntries(s.body);
            TextView pill = new TextView(this);
            pill.setText((i + 1) + "." + s.title + " " + n + "条");
            pill.setTextColor(n == 0 ? SUB : DARK);
            pill.setTextSize(sz(11));
            pill.setSingleLine(true);
            pill.setPadding(dp(8), dp(4), dp(8), dp(4));
            pill.setBackground(rounded(n == 0 ? CARD : ACCENT, dp(7), LINE));
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(-2, -2);
            plp.rightMargin = dp(6);
            bar.addView(pill, plp);
        }
        return hsv;
    }

    /** 分节卡片：序号徽标 + 节标题 + 条目化正文，便于逐条阅读 */
    private void addSectionCard(int idx, Section sec) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(16));
        card.setBackground(rounded(CARD, dp(Theme.R_MD), LINE));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, -2);
        clp.topMargin = dp(12);
        bodyBox.addView(card, clp);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);

        // 序号徽标
        TextView badge = new TextView(this);
        badge.setText(String.format(Locale.CHINA, "%02d", idx + 1));
        badge.setTextColor(DARK);
        badge.setTextSize(sz(12));
        badge.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        badge.setGravity(Gravity.CENTER);
        badge.setBackground(rounded(ACCENT, dp(7), ACCENT));
        head.addView(badge, new LinearLayout.LayoutParams(dp(30), dp(30)));

        TextView tv = new TextView(this);
        tv.setText(sec.title);
        tv.setTextColor(TEXT);
        tv.setTextSize(sz(16));
        tv.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -2, 1f);
        tlp.leftMargin = dp(10);
        head.addView(tv, tlp);
        card.addView(head);

        String cleaned = cleanMarkdown(sec.body);
        if (cleaned.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("（AI 未提供本节内容）");
            empty.setTextColor(SUB);
            empty.setTextSize(sz(13));
            LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(-1, -2);
            elp.topMargin = dp(8);
            card.addView(empty, elp);
            return;
        }

        // 条目化正文：每行一条，▸/↔ 引导符 + 正文；含 ｜ 的行合并为紧凑字段行
        String[] lines = cleaned.split("\n");
        for (String raw : lines) {
            String l = raw.trim();
            if (l.isEmpty()) continue;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.TOP);
            TextView marker = new TextView(this);
            marker.setText(isRelation(l) ? "↔" : "▸");
            marker.setTextColor(ACCENT);
            marker.setTextSize(sz(13));
            marker.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            row.addView(marker, new LinearLayout.LayoutParams(dp(22), -2));
            TextView item = new TextView(this);
            item.setText(fmtEntry(l));
            item.setTextColor(TEXT);
            item.setTextSize(sz(14));
            item.setLineSpacing(dp(4), 1f);
            item.setTextIsSelectable(true);
            row.addView(item, new LinearLayout.LayoutParams(0, -2, 1f));
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
            rlp.topMargin = dp(7);
            card.addView(row, rlp);
        }
    }

    /** 判断是否为关系行（含 — / → 等关系符号） */
    private boolean isRelation(String l) {
        return l.contains("—") || l.contains("→") || l.contains(" ↔ ") || l.contains(" - ");
    }

    /** 条目格式化：含 ｜/| 分隔的行用 · 连接字段；去掉行首 - · 等列表符 */
    private String fmtEntry(String l) {
        String s = l.replaceAll("^\\s*[-•·>*]+\\s*", "");
        if (s.contains("｜") || s.contains("|")) {
            String[] parts = s.split("[｜|]");
            StringBuilder sb = new StringBuilder();
            for (String p : parts) {
                String t = p.trim();
                if (t.isEmpty()) continue;
                if (sb.length() > 0) sb.append(" · ");
                sb.append(t);
            }
            return sb.toString();
        }
        return s;
    }

    private String cleanMarkdown(String s) {
        if (s == null) return "";
        String r = s.replaceAll("\\*\\*", "").replaceAll("###+", "").replaceAll("^\\s*>", "");
        r = r.replaceAll("[ \t]+\n", "\n").trim();
        return r;
    }

    private void refreshAction() {
        if (actionBtn == null) return;
        actionBtn.setEnabled(!busy);
    }

    private void triggerAnalyze() {
        if (busy) return;
        busy = true;
        render();
        Toast.makeText(this, "AI 正在梳理图谱与写作分析，请稍候…", Toast.LENGTH_LONG).show();
        if ("novel".equals(kind)) {
            AiService.analyzeNovel(this, novel, new AiService.Callback() {
                @Override public void onResult(String content) {
                    busy = false;
                    novel = AppDB.get(AnalysisActivity.this).getNovel(novelId);
                    if (novel != null) AppLog.log(AnalysisActivity.this, AppLog.AI_RES, "拆书图谱生成完成：" + novel.title);
                    render();
                }
                @Override public void onError(String msg) {
                    busy = false;
                    AppLog.log(AnalysisActivity.this, AppLog.AI_ERR, "拆书失败：" + msg);
                    Toast.makeText(AnalysisActivity.this, "拆书失败：" + msg, Toast.LENGTH_LONG).show();
                    render();
                }
            });
        } else {
            AiService.analyzeBook(this, book, new AiService.Callback() {
                @Override public void onResult(String content) {
                    busy = false;
                    book.analysis = content == null ? "" : content;
                    book.analysisTime = System.currentTimeMillis();
                    book.analysisChars = bookCharCount();
                    AppState.get().save(AnalysisActivity.this);
                    AppLog.log(AnalysisActivity.this, AppLog.AI_RES, "作品状态分析完成：" + book.displayTitle());
                    render();
                }
                @Override public void onError(String msg) {
                    busy = false;
                    AppLog.log(AnalysisActivity.this, AppLog.AI_ERR, "作品分析失败：" + msg);
                    Toast.makeText(AnalysisActivity.this, "分析失败：" + msg, Toast.LENGTH_LONG).show();
                    render();
                }
            });
        }
    }

    /** 底部「开始阅读」固定按钮 */
    private View buildReadBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(16), dp(10), dp(16), dp(16));
        bar.setBackgroundColor(0x00000000);

        Button read = new Button(this);
        read.setText("　▶ 开始阅读");
        read.setTextColor(DARK);
        read.setTextSize(sz(15));
        read.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        read.setBackground(rounded(ACCENT, dp(12), ACCENT));
        Drawable icon = getDrawable(R.drawable.ic_read);
        if (icon != null) {
            icon.setTint(DARK);
            int dp18 = dp(18);
            icon.setBounds(0, 0, dp18, dp18);
            read.setCompoundDrawables(icon, null, null, null);
            read.setCompoundDrawablePadding(dp(8));
        }
        read.setOnClickListener(v -> {
            if ("novel".equals(kind)) {
                AppLog.log(this, AppLog.UI, "从拆书页进入阅读：" + novel.title);
                Intent i = new Intent(this, ReaderActivity.class);
                i.putExtra("type", "novel");
                i.putExtra("id", novel.id);
                startActivity(i);
            } else {
                AppLog.log(this, AppLog.UI, "从看板进入阅读：" + book.displayTitle());
                // 将目标作品置为当前作品，保证阅读器读取正确内容
                if (AppState.get().books != null) {
                    for (int k = 0; k < AppState.get().books.length; k++) {
                        if (AppState.get().books[k] != null && book.id.equals(AppState.get().books[k].id)) {
                            AppState.get().currentBook = k; break;
                        }
                    }
                }
                AppState.get().save(this);
                Intent i = new Intent(this, ReaderActivity.class);
                i.putExtra("type", "book");
                i.putExtra("id", 0L);
                startActivity(i);
            }
        });
        bar.addView(read, new LinearLayout.LayoutParams(-1, -2));
        return bar;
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
