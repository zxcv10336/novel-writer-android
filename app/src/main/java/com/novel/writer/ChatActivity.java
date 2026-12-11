package com.novel.writer;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/**
 * AI 对话：可与 AI 直接聊写作（开题、大纲、卡文、拆书等）。
 * 一律调用第三方大模型；未配置 Key 时明确提示去「AI 设置」配置，不做内置兜底。
 * 布局：顶部标题栏 + 中间消息滚动区 + 底部悬浮输入条；键盘弹出时输入条保持在可视区底部。
 */
public class ChatActivity extends Activity {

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
    private ScrollView scroll;
    private LinearLayout msgBox;
    private EditText input;
    private Button sendBtn;
    private boolean busy = false;
    private boolean stopRequested = false;
    private Thread curStream = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AppLog.init(this);
        AppState.load(this);
        applyTheme();
        Theme.applyStatusBar(this);
        AppLog.log(this, AppLog.UI, "进入 AI 对话页");

        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0x00000000);
        root.setPadding(0, Theme.statusBarHeight(this), 0, 0);
        setContentView(Theme.shell(this, root));

        root.addView(buildHeader());

        render();
        loadHistory();
    }

    private View buildHeader() {
        boolean ready = !AppState.load(this).settings.aiApiKey.isEmpty();
        String tp = AppState.get().settings.targetPlatform;
        int sk = SkillLibrary.installedCount();
        String sub = ready ? "已连接大模型" : "未配置大模型 · 去「AI 设置」填入 Key";
        if (ready && (sk > 0 || (tp != null && !tp.isEmpty()))) {
            sub = sub + " · Skill " + sk + " 项" + (tp == null || tp.isEmpty() ? "" : " · 对齐「" + tp + "」");
        }
        return Theme.pageHeader(this, "AI 写作教练", sub, v -> finish());
    }

    private void render() {
        applyTheme();
        Theme.applyStatusBar(this);
        root.removeAllViews();
        root.addView(buildHeader());
        root.addView(buildSkillBar());

        // 中间消息滚动区，weight=1 占满剩余高度，键盘弹出时被压缩但不会把输入条挤出
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        msgBox = new LinearLayout(this);
        msgBox.setOrientation(LinearLayout.VERTICAL);
        msgBox.setPadding(dp(14), dp(8), dp(14), dp(8));
        scroll.addView(msgBox);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));

        // 底部悬浮输入条：独立固定在 root 底部，不随消息滚动
        root.addView(buildInputDock());
        Theme.unifyButtons(root);
    }

    private View buildInputDock() {
        LinearLayout dock = Theme.floatingBar(this, true);
        Theme.setBarSource(dock, scroll);

        input = new EditText(this);
        input.setHint("问 AI：怎么设计金手指？卡文了怎么办？…");
        input.setHintTextColor(SUB);
        input.setTextColor(TEXT);
        input.setTextSize(sz(14));
        input.setMinLines(1);
        input.setMaxLines(4);
        input.setGravity(Gravity.TOP | Gravity.START);
        input.setPadding(dp(14), dp(12), dp(14), dp(12));
        // 输入框自身独立描边，区别于其他页面的扁平输入
        input.setBackground(rounded(Theme.bg(), dp(Theme.R_SM), LINE));
        dock.addView(input, new LinearLayout.LayoutParams(0, -2, 1f));

        sendBtn = new Button(this);
        sendBtn.setText("发送");
        sendBtn.setTextColor(0xFFFFFFFF);
        sendBtn.setTextSize(sz(14));
        sendBtn.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        sendBtn.setAllCaps(false);
        sendBtn.setBackground(Theme.grad(this, Theme.R_MD, 0));
        sendBtn.setElevation(0);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(dp(82), dp(Theme.H_BTN));
        sl.leftMargin = dp(10);
        dock.addView(sendBtn, sl);
        sendBtn.setOnClickListener(v -> send());
        return dock;
    }

    /** 顶部常驻 Skill 状态条：显示已安装项，点一下即可在对话页安装/卸载 */
    private View buildSkillBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(14), dp(8), dp(12), dp(8));
        bar.setBackground(rounded(Theme.bg(), dp(Theme.R_SM), Theme.bg()));
        bar.setElevation(0);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, -2);
        blp.leftMargin = dp(12);
        blp.rightMargin = dp(12);
        blp.bottomMargin = dp(2);
        bar.setLayoutParams(blp);

        int cnt = SkillLibrary.installedCount();
        TextView status = new TextView(this);
        status.setText("🧩 全局 Skill：" + (cnt > 0
                ? "已启用 " + cnt + " 项 · " + SkillLibrary.summary()
                : "未安装（点右侧安装）"));
        status.setTextSize(sz(11.5f));
        status.setTextColor(cnt > 0 ? ACCENT : SUB);
        status.setMaxLines(1);
        status.setEllipsize(android.text.TextUtils.TruncateAt.END);
        bar.addView(status, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView action = new TextView(this);
        action.setText(cnt > 0 ? "管理 ›" : "安装 ›");
        action.setTextSize(sz(11.5f));
        action.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        action.setTextColor(ACCENT);
        action.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(-2, -2);
        alp.leftMargin = dp(8);
        bar.addView(action, alp);

        bar.setOnClickListener(v -> showSkillSheet());
        return bar;
    }

    /** 对话页的 Skill 安装面板：预置卡片 + 自定义规则，装卸后立即生效 */
    private void showSkillSheet() {
        final android.app.Dialog d = new android.app.Dialog(this);
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(16), dp(16), dp(16));
        box.setBackground(rounded(CARD, dp(Theme.R_LG), CARD));

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText("AI Skill（对全部 AI 生效）");
        title.setTextSize(sz(15));
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        title.setTextColor(TEXT);
        titleRow.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView close = new TextView(this);
        close.setText("✕");
        close.setTextSize(sz(15));
        close.setTextColor(SUB);
        close.setGravity(Gravity.CENTER);
        titleRow.addView(close, new LinearLayout.LayoutParams(dp(32), dp(32)));
        box.addView(titleRow);
        close.setOnClickListener(v -> d.dismiss());

        TextView hint = new TextView(this);
        hint.setText("安装后规则自动拼接到每次 AI 请求前；可多选，也可在「AI 设置」里写自定义规则。");
        hint.setTextSize(sz(11));
        hint.setTextColor(SUB);
        hint.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(-1, -2);
        hlp.topMargin = dp(6);
        box.addView(hint, hlp);

        ScrollView sv = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        sv.addView(list);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, 0, 1f);
        slp.topMargin = dp(10);
        box.addView(sv, slp);

        for (final SkillLibrary.Preset p : SkillLibrary.PRESETS) {
            final boolean on = SkillLibrary.isEnabled(p.id);
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setPadding(dp(12), dp(11), dp(12), dp(11));
            card.setBackground(rounded(on ? ACCENT : Theme.bg(), dp(14), on ? ACCENT : LINE));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, -2);
            clp.topMargin = dp(8);
            list.addView(card, clp);

            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            card.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
            TextView nm = new TextView(this);
            nm.setText(p.name);
            nm.setTextSize(sz(13));
            nm.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            nm.setTextColor(on ? DARK : TEXT);
            col.addView(nm);
            TextView ds = new TextView(this);
            ds.setText(p.desc);
            ds.setTextSize(sz(10.5f));
            ds.setTextColor(on ? 0xB3FFFFFF : SUB);
            ds.setLineSpacing(dp(1), 1f);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, -2);
            dlp.topMargin = dp(4);
            col.addView(ds, dlp);

            TextView st = new TextView(this);
            st.setText(on ? "已安装" : "安装");
            st.setTextSize(sz(11.5f));
            st.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            st.setTextColor(on ? DARK : ACCENT);
            st.setGravity(Gravity.CENTER);
            st.setPadding(dp(10), dp(6), dp(4), dp(6));
            card.addView(st);

            card.setOnClickListener(v -> {
                boolean now = SkillLibrary.toggle(p.id);
                AppState.get().save(this);
                AppLog.log(this, AppLog.CFG, "对话页切换全局 Skill【" + p.name + "】→ " + (now ? "安装" : "卸载"));
                d.dismiss();
                render();
                Toast.makeText(this, now ? "已安装「" + p.name + "」，下一条对话即刻生效"
                        : "已卸载「" + p.name + "」", Toast.LENGTH_SHORT).show();
            });
        }

        // 已导入的 GitHub Skill 也在这里管理
        for (final SkillLibrary.Imported im : SkillLibrary.imported()) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setPadding(dp(12), dp(11), dp(12), dp(11));
            card.setBackground(rounded(im.on ? ACCENT : Theme.bg(), dp(14), im.on ? ACCENT : LINE));
            LinearLayout.LayoutParams clp2 = new LinearLayout.LayoutParams(-1, -2);
            clp2.topMargin = dp(8);
            list.addView(card, clp2);

            TextView nm2 = new TextView(this);
            nm2.setText(im.name);
            nm2.setTextSize(sz(13));
            nm2.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            nm2.setTextColor(im.on ? DARK : TEXT);
            card.addView(nm2, new LinearLayout.LayoutParams(0, -2, 1f));

            TextView st2 = new TextView(this);
            st2.setText(im.on ? "已安装" : "安装");
            st2.setTextSize(sz(11.5f));
            st2.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            st2.setTextColor(im.on ? DARK : ACCENT);
            st2.setPadding(dp(10), dp(6), dp(4), dp(6));
            card.addView(st2);

            card.setOnClickListener(v -> {
                SkillLibrary.toggleImported(im.name, !im.on);
                AppState.get().save(this);
                AppLog.log(this, AppLog.CFG, "对话页切换导入 Skill【" + im.name + "】→ " + (!im.on ? "安装" : "卸载"));
                d.dismiss();
                render();
            });
        }

        // 从 GitHub 安装 Skill：粘贴仓库或 SKILL.md 链接即可抓取
        Button gh = new Button(this);
        gh.setAllCaps(false);
        gh.setText("＋ 从 GitHub 安装 Skill");
        gh.setTextSize(sz(11.5f));
        gh.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        gh.setTextColor(ACCENT);
        gh.setBackground(rounded(Theme.bg(), dp(14), Theme.bg()));
        gh.setElevation(0);
        gh.setStateListAnimator(null);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(-1, dp(Theme.H_BTN));
        glp.topMargin = dp(8);
        box.addView(gh, glp);
        gh.setOnClickListener(v -> { d.dismiss(); showImportDialog(); });

        // 自定义规则快捷开关
        final boolean cOn = AppState.get().settings.customSkillOn;
        Button custom = new Button(this);
        custom.setAllCaps(false);
        custom.setText(cOn ? "✓ 自定义规则已启用（去「AI 设置」编辑内容）" : "启用自定义规则（内容在「AI 设置」填写）");
        custom.setTextSize(sz(11.5f));
        custom.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        custom.setTextColor(cOn ? DARK : TEXT);
        custom.setBackground(rounded(cOn ? ACCENT : Theme.bg(), dp(14), cOn ? ACCENT : LINE));
        custom.setElevation(0);
        custom.setStateListAnimator(null);
        LinearLayout.LayoutParams cul = new LinearLayout.LayoutParams(-1, dp(Theme.H_BTN));
        cul.topMargin = dp(10);
        box.addView(custom, cul);
        custom.setOnClickListener(v -> {
            AppState.get().settings.customSkillOn = !AppState.get().settings.customSkillOn;
            AppState.get().save(this);
            AppLog.log(this, AppLog.CFG, "对话页切换自定义规则：" + AppState.get().settings.customSkillOn);
            d.dismiss();
            render();
        });

        Button closeBtn = new Button(this);
        closeBtn.setText("关闭");
        closeBtn.setAllCaps(false);
        closeBtn.setTextSize(sz(13));
        closeBtn.setTextColor(ACCENT);
        closeBtn.setBackground(rounded(Theme.bg(), dp(Theme.R_MD), Theme.bg()));
        closeBtn.setElevation(0);
        closeBtn.setStateListAnimator(null);
        LinearLayout.LayoutParams cbl = new LinearLayout.LayoutParams(-1, dp(Theme.H_BTN));
        cbl.topMargin = dp(10);
        box.addView(closeBtn, cbl);
        closeBtn.setOnClickListener(v -> d.dismiss());

        d.setContentView(box);
        android.view.Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000));
            w.setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.92f),
                    android.view.WindowManager.LayoutParams.WRAP_CONTENT);
        }
        d.show();
    }

    /** 对话页内的 GitHub Skill 导入小窗：输入链接 → 后台抓取 → 立即生效 */
    private void showImportDialog() {
        final android.app.Dialog d = new android.app.Dialog(this);
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(16), dp(16), dp(16));
        box.setBackground(rounded(CARD, dp(Theme.R_LG), CARD));

        TextView title = new TextView(this);
        title.setText("从 GitHub 安装 Skill");
        title.setTextSize(sz(15));
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        title.setTextColor(TEXT);
        box.addView(title);

        TextView hint = new TextView(this);
        hint.setText("粘贴仓库链接（github.com/owner/repo）或任意 SKILL.md / md 直链，自动抓取正文加入全局规则。");
        hint.setTextSize(sz(11));
        hint.setTextColor(SUB);
        hint.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(-1, -2);
        hlp.topMargin = dp(6);
        box.addView(hint, hlp);

        final EditText urlInput = new EditText(this);
        urlInput.setHint("https://github.com/owner/repo");
        urlInput.setHintTextColor(SUB);
        urlInput.setTextColor(TEXT);
        urlInput.setTextSize(sz(12.5f));
        urlInput.setSingleLine(true);
        urlInput.setPadding(dp(12), dp(10), dp(12), dp(10));
        urlInput.setBackground(rounded(Theme.bg(), dp(Theme.R_SM), LINE));
        LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(-1, -2);
        ulp.topMargin = dp(10);
        box.addView(urlInput, ulp);

        final Button okBtn = new Button(this);
        okBtn.setAllCaps(false);
        okBtn.setText("导入");
        okBtn.setTextSize(sz(13));
        okBtn.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        okBtn.setTextColor(0xFFFFFFFF);
        okBtn.setBackground(Theme.grad(this, Theme.R_MD, 0));
        okBtn.setElevation(0);
        okBtn.setStateListAnimator(null);
        LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(-1, dp(Theme.H_BTN));
        olp.topMargin = dp(10);
        box.addView(okBtn, olp);

        okBtn.setOnClickListener(v -> {
            String url = urlInput.getText().toString().trim();
            if (url.isEmpty()) { Toast.makeText(this, "先粘贴链接", Toast.LENGTH_SHORT).show(); return; }
            okBtn.setEnabled(false);
            okBtn.setText("抓取中…");
            new Thread(() -> {
                try {
                    final String[] r = SkillLibrary.fetchSkill(url);
                    SkillLibrary.addImported(r[0], r[1]);
                    AppState.get().save(this);
                    AppLog.log(this, AppLog.CFG, "对话页导入 Skill 成功：" + r[0] + "（" + r[1].length() + " 字）");
                    runOnUiThread(() -> {
                        d.dismiss();
                        render();
                        Toast.makeText(this, "已安装「" + r[0] + "」，下一条对话即刻生效", Toast.LENGTH_LONG).show();
                    });
                } catch (Exception e) {
                    AppLog.log(this, AppLog.CFG, "对话页导入 Skill 失败：" + e.getMessage());
                    runOnUiThread(() -> {
                        Toast.makeText(this, "导入失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
                        okBtn.setEnabled(true);
                        okBtn.setText("导入");
                    });
                }
            }).start();
        });

        d.setContentView(box);
        android.view.Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000));
            w.setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.9f),
                    android.view.WindowManager.LayoutParams.WRAP_CONTENT);
        }
        d.show();
    }

    private void loadHistory() {
        List<AppState.ChatMsg> list = AppDB.get(this).getChats();
        for (AppState.ChatMsg m : list) addMsg(m.role, m.content, false);
        scrollToBottom();
    }

    private void send() {
        if (busy) { stopStream(); return; }
        String text = input.getText().toString().trim();
        if (text.isEmpty()) return;
        input.setText("");
        addMsg("user", text, false);
        AppLog.log(this, AppLog.AI, "AI 对话发送：" + (text.length() > 60 ? text.substring(0, 60) + "…" : text));
        busy = true;
        stopRequested = false;
        sendBtn.setText("停止");
        addMsg("ai", "", false);
        final StringBuilder acc = new StringBuilder();
        curStream = AiService.chatStream(this, text, new AiService.StreamCallback() {
            @Override public void onDelta(String delta) {
                acc.append(delta);
                replaceAppend(delta);
            }
            @Override public void onDone(String content) {
                if (content != null && content.length() > 0) replaceAppend("");
                AppLog.log(ChatActivity.this, AppLog.AI_RES, "AI 流式对话完成，长度=" + (content == null ? 0 : content.length()));
                finishStream(false);
            }
            @Override public void onError(String msg) {
                AppLog.log(ChatActivity.this, AppLog.AI_ERR, "AI 流式对话失败：" + msg);
                replaceAppend(stopRequested ? "" : "\n\n[生成中断：" + msg + "]");
                finishStream(stopRequested);
            }
        });
    }

    private void stopStream() {
        stopRequested = true;
        if (curStream != null) curStream.interrupt();
        finishStream(true);
    }

    private void finishStream(boolean stopped) {
        busy = false;
        curStream = null;
        sendBtn.setText("发送");
        if (stopped) {
            replaceAppend("\n[已停止生成]");
            Toast.makeText(this, "已停止生成", Toast.LENGTH_SHORT).show();
        }
        scrollToBottom();
    }

    /** 追加文本到最后一个 AI 气泡 */
    private void replaceAppend(String more) {
        int n = msgBox.getChildCount();
        if (n > 0) {
            View last = msgBox.getChildAt(n - 1);
            if (last instanceof LinearLayout) {
                LinearLayout row = (LinearLayout) last;
                if (row.getChildCount() > 0 && row.getChildAt(0) instanceof TextView) {
                    TextView tv = (TextView) row.getChildAt(0);
                    tv.setText((tv.getText() == null ? "" : tv.getText().toString()) + more);
                    scrollToBottom();
                    return;
                }
            }
        }
        addMsg("ai", more, false);
    }

    private void addMsg(String role, String content, boolean typing) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(role.equals("user") ? Gravity.END : Gravity.START);
        row.setPadding(0, dp(6), 0, dp(6));
        msgBox.addView(row);

        TextView bubble = new TextView(this);
        bubble.setText(content);
        bubble.setTextSize(sz(14.5f));
        bubble.setLineSpacing(dp(5), 1f);
        bubble.setPadding(dp(16), dp(13), dp(16), dp(13));
        // 气泡最大宽度约为屏幕 75%，长文本自动换行
        int maxW = (int) (getResources().getDisplayMetrics().widthPixels * 0.75f);
        bubble.setMaxWidth(maxW);
        if (role.equals("user")) {
            bubble.setTextColor(0xFFFFFFFF);
            bubble.setBackground(Theme.grad(this, Theme.R_LG, 0));
            bubble.setElevation(0);
            row.addView(bubble, new LinearLayout.LayoutParams(-2, -2));
        } else {
            bubble.setTextColor(TEXT);
            bubble.setBackground(rounded(CARD, dp(Theme.R_LG), LINE));
            bubble.setElevation(0);
            row.addView(bubble, new LinearLayout.LayoutParams(-2, -2));
        }
        scrollToBottom();
    }

    private void scrollToBottom() {
        scroll.post(new Runnable() {
            @Override public void run() {
                scroll.fullScroll(ScrollView.FOCUS_DOWN);
            }
        });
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
