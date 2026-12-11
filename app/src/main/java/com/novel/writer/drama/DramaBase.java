package com.novel.writer.drama;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.novel.writer.AppLog;
import com.novel.writer.Theme;

/** 文剧工坊几个页面共用的骨架：主题色、头部、滚动内容、常用控件 */
public abstract class DramaBase extends Activity {

    protected int CARD, ACCENT, TEXT, SUB, LINE;
    protected LinearLayout root;
    protected LinearLayout box;

    protected abstract String pageTitle();

    protected String pageSubtitle() {
        return null;
    }

    protected abstract void build();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AppLog.init(this);
        applyTheme();
        Theme.applyStatusBar(this);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0x00000000);
        root.setPadding(0, Theme.statusBarHeight(this), 0, 0);
        setContentView(Theme.shell(this, root));
        root.addView(Theme.pageHeader(this, pageTitle(), pageSubtitle(), v -> onBackPressed()));
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(6), dp(16), dp(28));
        sv.addView(box);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        build();
        Theme.unifyButtons(root);
    }

    protected void applyTheme() {
        CARD = Theme.card();
        ACCENT = Theme.accent();
        TEXT = Theme.text();
        SUB = Theme.sub();
        LINE = Theme.line();
    }

    protected float sz(float base) {
        return Theme.fs(base);
    }

    protected int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    protected GradientDrawable rounded(int color, int radiusPx, int strokeColor) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radiusPx);
        if (strokeColor != 0) d.setStroke(dp(Theme.STROKE), strokeColor);
        return d;
    }

    protected TextView sectionTitle(String text, boolean topSpace) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(sz(13));
        t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        t.setTextColor(ACCENT);
        t.setLetterSpacing(0.06f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(topSpace ? 20 : 10);
        lp.bottomMargin = dp(8);
        t.setLayoutParams(lp);
        return t;
    }

    protected TextView para(String text, float size, int color) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(sz(size));
        t.setTextColor(color);
        t.setLineSpacing(dp(4), 1f);
        return t;
    }

    protected LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(rounded(CARD, dp(Theme.R_MD), CARD));
        c.setPadding(dp(14), dp(14), dp(14), dp(14));
        return c;
    }

    protected Button primary(String text, View.OnClickListener l) {
        Button b = new Button(this);
        b.setAllCaps(false);
        b.setText(text);
        b.setTextSize(sz(13.5f));
        b.setTextColor(0xFFFFFFFF);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        b.setBackground(Theme.grad(this, Theme.R_MD, 0));
        b.setStateListAnimator(null);
        b.setOnClickListener(l);
        return b;
    }

    protected Button ghost(String text, View.OnClickListener l) {
        Button b = new Button(this);
        b.setTag("keepStyle");   // 交给 Theme.unifyButtons 时保持次级按钮观感
        b.setAllCaps(false);
        b.setText(text);
        b.setTextSize(sz(12.5f));
        b.setTextColor(ACCENT);
        b.setBackground(rounded(CARD, dp(Theme.R_MD), LINE));
        b.setStateListAnimator(null);
        b.setOnClickListener(l);
        return b;
    }

    protected TextView link(String text, View.OnClickListener l) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(sz(11.5f));
        t.setTextColor(ACCENT);
        t.setPadding(0, dp(8), 0, dp(2));
        t.setOnClickListener(l);
        return t;
    }

    protected View spacer(int h) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(h)));
        return v;
    }

    protected void toast(String s) {
        android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_SHORT).show();
    }

    /** 进度弹窗：不可取消，配合后台线程改文字 */
    protected android.app.AlertDialog progressDialog(String title) {
        android.app.AlertDialog d = new Theme.DialogBuilder(this)
                .setTitle(title).setMessage("准备中…").setCancelable(false).create();
        d.show();
        return d;
    }

    protected void setMsg(android.app.AlertDialog d, String s) {
        runOnUiThread(() -> {
            if (d != null && d.isShowing()) d.setMessage(s);
        });
    }

    /** 底部悬浮操作条 */
    protected LinearLayout bottomBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(12), dp(8), dp(12), dp(8));
        bar.setBackground(rounded(Theme.withAlpha(CARD, 236), dp(Theme.R_LG), LINE));
        return bar;
    }

    protected FrameLayout.LayoutParams bottomParams() {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -2);
        lp.gravity = Gravity.BOTTOM;
        lp.setMargins(dp(12), 0, dp(12), dp(14));
        return lp;
    }
}