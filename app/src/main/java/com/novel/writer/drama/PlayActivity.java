package com.novel.writer.drama;

import com.novel.writer.GlassDialog;
import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.novel.writer.AppLog;
import com.novel.writer.Theme;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 互动剧游玩：画面 + 正文 + 选项，带数值、存档、AI 支线增强与配图 */
public class PlayActivity extends Activity {

    private static final int GAME_VERSION = 3;

    private int CARD, ACCENT, TEXT, SUB, LINE;
    private DramaStore store;
    private DramaAI ai;
    private DramaModel.Book book;
    private DramaModel.GameScript game;
    private DramaModel.StoryNode node;

    private int steps;
    private Map<String, Integer> stats = new LinkedHashMap<>();

    private SceneArtView stage;
    private LinearLayout statBox;
    private LinearLayout contentBox;
    private TextView textView;
    private LinearLayout choiceBox;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AppLog.init(this);
        applyTheme();
        Theme.applyStatusBar(this);
        store = new DramaStore(this);
        ai = new DramaAI(this);

        book = store.find(getIntent().getStringExtra("bookId"));
        if (book == null) {
            finish();
            return;
        }

        LinearLayout placeholder = new LinearLayout(this);
        FrameLayout shell = Theme.shell(this, placeholder);
        setContentView(shell);
        shell.removeView(placeholder);   // 只摘掉占位，保留壁纸与遮罩层
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(0, Theme.statusBarHeight(this), 0, 0);
        shell.addView(root, new FrameLayout.LayoutParams(-1, -1));

        // ===== 画面区 =====
        FrameLayout stageWrap = new FrameLayout(this);
        stage = new SceneArtView(this);
        stageWrap.addView(stage, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(12), dp(10), dp(12), dp(10));
        stageWrap.addView(topBar, new FrameLayout.LayoutParams(-1, -2));

        TextView back = new TextView(this);
        back.setText("‹ 返回");
        back.setTextSize(sz(12.5f));
        back.setTextColor(0xFFFFFFFF);
        back.setPadding(dp(10), dp(6), dp(10), dp(6));
        back.setBackground(Theme.glassSoft(this, Theme.R_SM));
        back.setOnClickListener(v -> finish());
        topBar.addView(back);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.setPadding(dp(10), 0, 0, 0);
        topBar.addView(titleCol, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView t1 = new TextView(this);
        t1.setText(book.title);
        t1.setTextSize(sz(12.5f));
        t1.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        t1.setTextColor(0xFFFFFFFF);
        t1.setShadowLayer(dp(4), 0, dp(1), 0x99000000);
        titleCol.addView(t1);

        TextView t2 = new TextView(this);
        t2.setText("互动剧");
        t2.setTextSize(sz(10.5f));
        t2.setTextColor(0xCCFFFFFF);
        t2.setShadowLayer(dp(4), 0, dp(1), 0x99000000);
        titleCol.addView(t2);

        statBox = new LinearLayout(this);
        statBox.setOrientation(LinearLayout.HORIZONTAL);
        statBox.setGravity(Gravity.BOTTOM);
        statBox.setPadding(dp(12), 0, dp(12), dp(10));
        FrameLayout.LayoutParams sbp = new FrameLayout.LayoutParams(-1, -2);
        sbp.gravity = Gravity.BOTTOM;
        stageWrap.addView(statBox, sbp);

        root.addView(stageWrap, new LinearLayout.LayoutParams(-1, dp(268)));

        // ===== 内容区 =====
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(14), dp(16), dp(24));
        sv.addView(box);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        contentBox = new LinearLayout(this);
        contentBox.setOrientation(LinearLayout.VERTICAL);
        box.addView(contentBox);

        textView = new TextView(this);
        textView.setTextSize(sz(13.5f));
        textView.setTextColor(TEXT);
        textView.setLineSpacing(dp(6), 1f);
        contentBox.addView(textView);

        choiceBox = new LinearLayout(this);
        choiceBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, -2);
        clp.topMargin = dp(16);
        contentBox.addView(choiceBox, clp);

        LinearLayout tools = new LinearLayout(this);
        tools.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-1, -2);
        tlp.topMargin = dp(22);
        box.addView(tools, tlp);

        Button enhance = ghost("AI 增强剧情", v -> enhance());
        tools.addView(enhance, new LinearLayout.LayoutParams(0, dp(Theme.H_BTN), 1f));
        Button art = ghost("生成这幅画", v -> drawArt());
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(0, dp(Theme.H_BTN), 1f);
        alp.leftMargin = dp(8);
        tools.addView(art, alp);

        Button restart = ghost("从头开始", v -> confirmRestart());
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, dp(Theme.H_BTN));
        rlp.topMargin = dp(8);
        box.addView(restart, rlp);

        TextView tip = new TextView(this);
        tip.setText("进度自动保存。AI 增强会重写支线剧情并给每个节点补画面提示；「生成这幅画」按当前节点的画面描述出图（需在解析页填好生图模型）。");
        tip.setTextSize(sz(10.5f));
        tip.setTextColor(SUB);
        tip.setLineSpacing(dp(3), 1f);
        tip.setPadding(0, dp(10), 0, 0);
        box.addView(tip);

        Theme.unifyButtons(root);

        start();
    }

    private void start() {
        final GlassDialog d = progress("正在搭舞台");
        new Thread(() -> {
            DramaModel.GameScript g = null;
            String cached = store.loadGame(book.id, GAME_VERSION);
            if (cached != null) g = DramaModel.gameFromJson(cached);
            if (g == null || !DramaModel.validate(g).isEmpty()) {
                DramaModel.Analysis a = DramaCache.get(book.id);
                if (a == null) {
                    a = DramaAnalyzer.analyze(book.content);
                    DramaCache.put(book.id, a);
                }
                List<String> names = new ArrayList<>();
                for (DramaModel.Character c : a.characters) names.add(c.name);
                g = GameGen.build(book.title, a.chapters, a.scenes, names);
            }
            final DramaModel.GameScript built = g;
            runOnUiThread(() -> {
                d.dismiss();
                game = built;
                restore();
            });
        }, "drama-game").start();
    }

    private void restore() {
        if (game == null) {
            toast("这本书解析不出章节，换一本试试");
            finish();
            return;
        }
        String startId = game.startId;
        steps = 0;
        stats.clear();
        String[] save = store.getSave(book.id);
        if (save != null && save[0] != null && !save[0].isEmpty() && game.node(save[0]) != null) {
            startId = save[0];
            try {
                steps = Integer.parseInt(save[1]);
            } catch (Exception ignored) {
            }
            stats = store.statsOf(save[2]);
        }
        gotoNode(startId, false);
    }

    private void gotoNode(String id, boolean save) {
        DramaModel.StoryNode n = game.node(id);
        if (n == null) {
            toast("这个节点不存在了，可能剧本被更新过");
            return;
        }
        node = n;
        if (save) {
            steps++;
            store.putSave(book.id, n.id, steps, stats);
        }
        render();
    }

    private void render() {
        if (node == null) return;

        // 画面
        File f = store.artFile(book.id, node.id);
        Bitmap bm = f == null ? null : SceneArtView.decode(f.getAbsolutePath());
        String time = node.text != null && (node.text.contains("夜") || node.mood.equals("悲伤")) ? "夜" : "日间";
        stage.bind(bm, node.location, node.mood, time);

        // 数值
        statBox.removeAllViews();
        TextView loc = chip(node.location + " · " + node.mood, true);
        statBox.addView(loc);
        TextView st = chip("步数 " + steps, false);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-2, -2);
        slp.leftMargin = dp(6);
        statBox.addView(st, slp);
        int i = 0;
        for (Map.Entry<String, Integer> e : stats.entrySet()) {
            if (i++ >= 3) break;
            TextView c = chip(e.getKey() + " " + e.getValue(), false);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-2, -2);
            clp.leftMargin = dp(6);
            statBox.addView(c, clp);
        }

        // 正文
        SpannableString title = new SpannableString(node.title);
        title.setSpan(new ForegroundColorSpan(ACCENT), 0, title.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        TextView h = new TextView(this);
        h.setText(title);
        h.setTextSize(sz(15.5f));
        h.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        h.setLineSpacing(dp(2), 1f);

        contentBox.removeAllViews();
        contentBox.addView(h);
        textView = new TextView(this);
        textView.setText(node.text);
        textView.setTextSize(sz(13.5f));
        textView.setTextColor(TEXT);
        textView.setLineSpacing(dp(6), 1f);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-1, -2);
        tlp.topMargin = dp(8);
        contentBox.addView(textView, tlp);

        choiceBox = new LinearLayout(this);
        choiceBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, -2);
        clp.topMargin = dp(18);
        contentBox.addView(choiceBox, clp);

        if (node.ending) {
            TextView end = new TextView(this);
            String kind = node.endingKind == null ? "结局" : node.endingKind;
            end.setText("◆ 结局 · " + kind + "　共 " + steps + " 步");
            end.setTextSize(sz(12.5f));
            end.setTextColor(ACCENT);
            end.setGravity(Gravity.CENTER);
            end.setPadding(0, dp(12), 0, dp(10));
            choiceBox.addView(end);

            Button again = Theme.btnAccent(this, "再走一遍");
            again.setOnClickListener(v -> confirmRestart());
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(-1, dp(Theme.H_BTN));
            alp.topMargin = dp(6);
            choiceBox.addView(again, alp);

            if (stats.size() > 0) {
                StringBuilder sb = new StringBuilder("这一程：");
                for (Map.Entry<String, Integer> e : stats.entrySet()) sb.append(e.getKey()).append(" ").append(e.getValue()).append("　");
                TextView sum = new TextView(this);
                sum.setText(sb.toString().trim());
                sum.setTextSize(sz(11));
                sum.setTextColor(SUB);
                sum.setPadding(0, dp(12), 0, 0);
                choiceBox.addView(sum);
            }
            if (bm != null) {
                TextView saveTip = new TextView(this);
                saveTip.setText("这幅配图已存在本机，可在「文剧导出」旁找到。");
                saveTip.setTextSize(sz(10.5f));
                saveTip.setTextColor(SUB);
                saveTip.setPadding(0, dp(8), 0, 0);
                choiceBox.addView(saveTip);
            }
            AppLog.log(this, AppLog.UI, "互动剧到达结局：" + node.endingKind + " · " + book.title);
        } else {
            for (final DramaModel.Choice c : node.choices) {
                Button b = new Button(this);
                b.setAllCaps(false);
                b.setText(c.text);
                b.setTextSize(sz(13));
                b.setTextColor(TEXT);
                b.setGravity(Gravity.CENTER_VERTICAL | Gravity.LEFT);
                b.setPadding(dp(16), 0, dp(16), 0);
                b.setBackground(Theme.bg(this, Theme.withAlpha(CARD, 235), Theme.R_MD, LINE));
                b.setStateListAnimator(null);
                b.setOnClickListener(v -> choose(c));
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, dp(Theme.H_BTN));
                blp.topMargin = dp(8);
                choiceBox.addView(b, blp);
            }
        }

        // 顶部标题刷新
        View child = ((android.view.ViewGroup) stage.getParent()).getChildAt(1);
        if (child instanceof LinearLayout) {
            LinearLayout bar = (LinearLayout) child;
            if (bar.getChildCount() > 1) {
                LinearLayout col = (LinearLayout) bar.getChildAt(1);
                if (col.getChildCount() > 1) {
                    TextView sub = (TextView) col.getChildAt(1);
                    sub.setText(node.title);
                    sub.setTextSize(sz(10.5f));
                    sub.setTextColor(0xCCFFFFFF);
                    sub.setShadowLayer(dp(4), 0, dp(1), 0x99000000);
                }
            }
        }

        ScrollView sv = null;
        android.view.ViewParent p = contentBox.getParent();
        while (p != null) {
            if (p instanceof ScrollView) {
                sv = (ScrollView) p;
                break;
            }
            p = p.getParent();
        }
        if (sv != null) sv.scrollTo(0, 0);
    }

    private TextView chip(String text, boolean solid) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(sz(10));
        t.setTextColor(0xFFFFFFFF);
        t.setPadding(dp(9), dp(4), dp(9), dp(4));
        t.setBackground(Theme.glassSoft(this, Theme.R_LG));
        if (solid) t.setBackground(Theme.bg(this, 0x9910141C, Theme.R_LG, 0));
        return t;
    }

    private void choose(DramaModel.Choice c) {
        for (Map.Entry<String, Integer> e : c.effects.entrySet()) {
            Integer old = stats.get(e.getKey());
            stats.put(e.getKey(), (old == null ? 0 : old) + e.getValue());
        }
        gotoNode(c.target, true);
    }

    private void confirmRestart() {
        new GlassDialog(this).setTitle("从头开始")
                .setMessage("会清掉这本书的存档，重新从第一场开始。")
                .setPositiveButton("重来", (d, w) -> {
                    store.clearSaves(book.id);
                    steps = 0;
                    stats.clear();
                    gotoNode(game.startId, false);
                })
                .setNegativeButton("取消", null).show();
    }

    // ================= AI =================

    private void enhance() {
        if (game == null || node == null) return;
        if (!ai.textReady()) {
            new GlassDialog(this).setTitle("还没配置 AI")
                    .setMessage("去「软件设置 → AI 设置」填接口和 Key。没配置也能玩，只是支线文字是本地模板。")
                    .setPositiveButton("知道了", null).show();
            return;
        }
        final GlassDialog d = progress("AI 增强剧情");
        new Thread(() -> {
            try {
                String hint = book.content.length() > 800 ? book.content.substring(0, 800) : book.content;
                Map<String, String[]> patch = ai.enrichGame(game, hint, s -> setMsg(d, s));
                if (patch.isEmpty()) throw new IllegalStateException("AI 没有返回可用的改写");
                GameGen.applyEnrich(game, patch);
                store.saveGame(book.id, DramaModel.gameToJson(game), GAME_VERSION);
                runOnUiThread(() -> {
                    d.dismiss();
                    // 回到当前节点（内容可能被重写）
                    DramaModel.StoryNode n = game.node(node.id);
                    if (n != null) node = n;
                    render();
                    toast("增强完成：" + patch.size() + " 个节点");
                    AppLog.log(this, AppLog.AI, "互动剧 AI 增强：" + patch.size() + " 节点 · " + book.title);
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    d.dismiss();
                    toast("增强失败：" + e.getMessage());
                });
            }
        }, "drama-enhance").start();
    }

    private void drawArt() {
        if (node == null) return;
        if (!ai.imageReady()) {
            new GlassDialog(this).setTitle("还没配置生图")
                    .setMessage("在「解析」页底部填生图模型（例如 doubao-seedream-4-0-250828），并确认接口支持 /images/generations。\n没配置也能看画面，用的是内置程序化插画。")
                    .setPositiveButton("知道了", null).show();
            return;
        }
        final GlassDialog d = progress("正在出图");
        final String nodeId = node.id;
        final String prompt = (node.visual == null || node.visual.isEmpty() ? node.location : node.visual)
                + "，电影感，柔焦，暗调，16:9";
        new Thread(() -> {
            try {
                byte[] png = ai.generateImage(prompt, "1280x720");
                store.saveArt(book.id, nodeId, png);
                runOnUiThread(() -> {
                    d.dismiss();
                    if (node != null && node.id.equals(nodeId)) render();
                    toast("画面已生成");
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    d.dismiss();
                    toast("出图失败：" + e.getMessage());
                });
            }
        }, "drama-art").start();
    }

    private GlassDialog progress(String title) {
        GlassDialog d = new GlassDialog(this).setTitle(title)
                .setMessage("准备中…").setCancelable(false).create();
        d.show();
        return d;
    }

    private void setMsg(GlassDialog d, String s) {
        runOnUiThread(() -> {
            if (d != null && d.isShowing()) d.setMessage(s);
        });
    }

    // ================= 小工具 =================

    private void applyTheme() {
        CARD = Theme.card();
        ACCENT = Theme.accent();
        TEXT = Theme.text();
        SUB = Theme.sub();
        LINE = Theme.line();
    }

    private float sz(float base) {
        return Theme.fs(base);
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private Button ghost(String text, View.OnClickListener l) {
        Button b = new Button(this);
        b.setTag("keepStyle");
        b.setAllCaps(false);
        b.setText(text);
        b.setTextSize(sz(12));
        b.setTextColor(ACCENT);
        b.setBackground(Theme.bg(this, Theme.withAlpha(CARD, 225), Theme.R_MD, LINE));
        b.setStateListAnimator(null);
        b.setOnClickListener(l);
        return b;
    }

    private void toast(String s) {
        android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_SHORT).show();
    }
}