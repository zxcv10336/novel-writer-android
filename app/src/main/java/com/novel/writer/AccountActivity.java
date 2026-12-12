package com.novel.writer;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.InputStream;

/**
 * 账号页（v1.80 重构）：点首页头像进入。
 * 结构：资料卡 → 数据速览 4 格 → 笔名设置 → 等级与称号（进度条 + 阶梯）→ 已写书目（带进度）→ 账号安全 → 帮助入口 → 版本。
 * 排版规则：所有卡片自身不设描边/阴影；长文本一律 ellipsize + maxLines，绝不与右侧按钮挤在一起；
 * 底部留出导航栏与安全距离，滚动区 clipToPadding=false，保证最后一个按钮不被挡。
 */
public class AccountActivity extends Activity {

    private static final int REQ_AVATAR = 2201;

    private int CARD, ACCENT, ACCENT_SOFT, TEXT, SUB, ON_ACCENT, DIM;

    private LinearLayout root;
    private ImageView avatarView;
    private TextView nameTv;
    private TextView levelTv;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AppLog.init(this);
        AppState.load(this);
        applyTheme();
        Theme.applyStatusBar(this);
        AppLog.log(this, AppLog.UI, "进入账号页");
        build();
    }

    private void applyTheme() {
        CARD = Theme.card();
        ACCENT = Theme.accent();
        ACCENT_SOFT = Theme.accentSoft();
        TEXT = Theme.text();
        SUB = Theme.sub();
        ON_ACCENT = Theme.onAccent();
        DIM = 0x66000000 | (SUB & 0xFFFFFF);
    }

    private void build() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0x00000000);
        root.setPadding(0, Theme.statusBarHeight(this), 0, 0);
        setContentView(Theme.shell(this, root));
        root.removeAllViews();
        root.addView(Theme.pageHeader(this, "账号中心", "笔名 · 等级 · 作品 · 安全", v -> finish()));

        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setVerticalScrollBarEnabled(false);
        sv.setClipToPadding(false);
        // 底部多留 72dp，最后一张卡片/按钮不会被系统导航栏压住
        sv.setPadding(0, 0, 0, dp(72));
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(2), dp(16), dp(16));
        sv.addView(box);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        buildProfile(box);
        buildQuickStats(box);
        buildPenName(box);
        buildLevel(box);
        buildBooks(box);
        buildSecurity(box);
        buildHelp(box);
        buildFooter(box);

        Theme.unifyButtons(root);
    }

    // ================= 资料卡 =================
    private void buildProfile(LinearLayout box) {
        AccountManager.Account acc = AccountManager.getCurrentAccount(this);
        String nickname = acc == null ? "" : (acc.nickname.isEmpty() ? acc.username : acc.nickname);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(16), dp(18), dp(16), dp(18));
        card.setBackground(rounded(CARD, dp(Theme.R_MD)));
        box.addView(card, new LinearLayout.LayoutParams(-1, -2));

        // 头像：外圈柔和底色，避免深色头像在白卡上糊成一团
        LinearLayout avatarWrap = new LinearLayout(this);
        avatarWrap.setGravity(Gravity.CENTER);
        avatarWrap.setBackground(oval(ACCENT_SOFT));
        LinearLayout.LayoutParams awlp = new LinearLayout.LayoutParams(dp(74), dp(74));
        card.addView(avatarWrap, awlp);

        avatarView = new ImageView(this);
        avatarWrap.addView(avatarView, new LinearLayout.LayoutParams(dp(66), dp(66)));
        loadAvatar();
        avatarView.setOnClickListener(v -> pickAvatar());

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams colp = new LinearLayout.LayoutParams(0, -2, 1f);
        colp.leftMargin = dp(14);
        card.addView(col, colp);

        // 笔名：单行省略，右侧不再放任何按钮，杜绝挤压遮挡
        nameTv = new TextView(this);
        nameTv.setText(nickname);
        nameTv.setTextSize(Theme.fs(19));
        nameTv.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        nameTv.setTextColor(TEXT);
        nameTv.setSingleLine(true);
        nameTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        col.addView(nameTv);

        LinearLayout metaRow = new LinearLayout(this);
        metaRow.setOrientation(LinearLayout.HORIZONTAL);
        metaRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams mrlp = new LinearLayout.LayoutParams(-1, -2);
        mrlp.topMargin = dp(6);
        col.addView(metaRow, mrlp);

        levelTv = new TextView(this);
        int level = Growth.level(this);
        levelTv.setText("Lv." + level + " · " + Growth.title(level));
        levelTv.setTextSize(Theme.fs(11.5f));
        levelTv.setTextColor(ON_ACCENT);
        levelTv.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        levelTv.setPadding(dp(9), dp(3), dp(9), dp(3));
        levelTv.setBackground(rounded(ACCENT, dp(Theme.R_LG)));
        metaRow.addView(levelTv);

        TextView uid = new TextView(this);
        uid.setText("账号 " + (acc == null ? "-" : acc.username));
        uid.setTextSize(Theme.fs(10.5f));
        uid.setTextColor(SUB);
        uid.setSingleLine(true);
        uid.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(0, -2, 1f);
        ulp.leftMargin = dp(8);
        metaRow.addView(uid, ulp);

        TextView joined = new TextView(this);
        joined.setText("注册于 " + (acc != null && acc.createdAt > 0 ? fmtDate(acc.createdAt) : "—"));
        joined.setTextSize(Theme.fs(10.5f));
        joined.setTextColor(SUB);
        LinearLayout.LayoutParams jlp = new LinearLayout.LayoutParams(-1, -2);
        jlp.topMargin = dp(6);
        col.addView(joined, jlp);

        TextView avatarHint = new TextView(this);
        avatarHint.setText("点头像可更换：从图库选图，自动裁成圆形");
        avatarHint.setTextSize(Theme.fs(10));
        avatarHint.setTextColor(SUB);
        LinearLayout.LayoutParams ahlp = new LinearLayout.LayoutParams(-1, -2);
        ahlp.topMargin = dp(4);
        col.addView(avatarHint, ahlp);
    }

    // ================= 数据速览 =================
    private void buildQuickStats(LinearLayout box) {
        AppState st = AppState.get();
        int books = st == null || st.books == null ? 0 : st.books.length;
        int chapters = 0;
        long chars = 0;
        if (st != null && st.books != null) {
            for (AppState.Book b : st.books) {
                if (b == null || b.textChapters == null) continue;
                for (AppState.TextChapter c : b.textChapters) {
                    if (c == null) continue;
                    if (c.sentences != null && !c.sentences.trim().isEmpty()) chapters++;
                    chars += c.chars();
                }
            }
        }

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
        rlp.topMargin = dp(10);
        box.addView(row, rlp);

        statCard(row, "作品", books + " 本", 0);
        statCard(row, "已完成章节", chapters + " 章", dp(8));
        statCard(row, "总字数", chars >= 10000
                ? String.format(java.util.Locale.CHINA, "%.1f 万", chars / 10000f)
                : chars + " 字", dp(8));
        statCard(row, "使用时长", Growth.durationText(this), dp(8));
    }

    private void statCard(LinearLayout parent, String label, String value, int leftMargin) {
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER);
        cell.setPadding(dp(6), dp(12), dp(6), dp(12));
        cell.setBackground(rounded(CARD, dp(Theme.R_MD)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
        lp.leftMargin = leftMargin;
        parent.addView(cell, lp);

        TextView v = new TextView(this);
        v.setText(value);
        v.setTextSize(Theme.fs(14));
        v.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        v.setTextColor(ACCENT);
        v.setGravity(Gravity.CENTER);
        v.setSingleLine(true);
        v.setEllipsize(android.text.TextUtils.TruncateAt.END);
        cell.addView(v, new LinearLayout.LayoutParams(-1, -2));

        TextView l = new TextView(this);
        l.setText(label);
        l.setTextSize(Theme.fs(9.5f));
        l.setTextColor(SUB);
        l.setGravity(Gravity.CENTER);
        l.setSingleLine(true);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(-1, -2);
        llp.topMargin = dp(4);
        cell.addView(l, llp);
    }

    // ================= 笔名设置 =================
    private void buildPenName(LinearLayout box) {
        box.addView(sectionHeader("笔名设置", "显示在首页顶部，同时作为作品署名"));
        AccountManager.Account acc = AccountManager.getCurrentAccount(this);
        final EditText input = Theme.input(this, "例如 升Sheng卿", 1);
        input.setText(acc == null ? "" : (acc.nickname.isEmpty() ? acc.username : acc.nickname));
        input.setSingleLine(true);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(-1, -2);
        ilp.topMargin = dp(8);
        box.addView(input, ilp);

        Button save = new Button(this);
        save.setAllCaps(false);
        save.setText("保存笔名");
        stylePrimary(save);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, dp(Theme.H_BTN));
        slp.topMargin = dp(8);
        box.addView(save, slp);
        save.setOnClickListener(v -> {
            String nm = input.getText().toString().trim();
            if (nm.isEmpty()) { toast("笔名不能为空"); return; }
            if (nm.length() > 20) { toast("笔名最多 20 个字"); return; }
            AccountManager.updateNickname(this, nm);
            if (nameTv != null) nameTv.setText(nm);
            AppLog.log(this, AppLog.SYS, "修改笔名：" + nm);
            toast("笔名已保存，返回首页即可看到");
        });
    }

    // ================= 等级详情 =================
    private void buildLevel(LinearLayout box) {
        box.addView(sectionHeader("等级与称号", "写作字数 + 使用时长合并成长"));

        int level = Growth.level(this);
        long exp = Growth.totalExp(this);
        long inLv = Growth.expInLevel(this);
        long need = Growth.needThisLevel(this);
        float p = Growth.progress(this);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(16), dp(16), dp(16));
        card.setBackground(rounded(CARD, dp(Theme.R_MD)));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, -2);
        clp.topMargin = dp(8);
        box.addView(card, clp);

        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        card.addView(topRow);

        TextView big = new TextView(this);
        big.setText("Lv." + level);
        big.setTextSize(Theme.fs(23));
        big.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        big.setTextColor(ACCENT);
        topRow.addView(big);

        TextView tt = new TextView(this);
        tt.setText(Growth.title(level));
        tt.setTextSize(Theme.fs(11.5f));
        tt.setTextColor(ON_ACCENT);
        tt.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        tt.setPadding(dp(9), dp(3), dp(9), dp(3));
        tt.setBackground(rounded(ACCENT, dp(Theme.R_LG)));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-2, -2);
        tlp.leftMargin = dp(10);
        topRow.addView(tt, tlp);

        TextView right = new TextView(this);
        right.setText(need <= 0 ? "已满级" : "距 Lv." + (level + 1) + " 还差 " + Math.max(0, need - inLv) + " 经验");
        right.setTextSize(Theme.fs(10.5f));
        right.setTextColor(SUB);
        right.setGravity(Gravity.END);
        right.setSingleLine(true);
        topRow.addView(right, new LinearLayout.LayoutParams(0, -2, 1f));

        // 进度条
        LinearLayout track = new LinearLayout(this);
        track.setOrientation(LinearLayout.HORIZONTAL);
        track.setBackground(rounded(ACCENT_SOFT, dp(6)));
        LinearLayout.LayoutParams trlp = new LinearLayout.LayoutParams(-1, dp(10));
        trlp.topMargin = dp(14);
        card.addView(track, trlp);

        View fill = new View(this);
        fill.setBackground(rounded(ACCENT, dp(6)));
        track.addView(fill, new LinearLayout.LayoutParams(0, -1, Math.max(0.02f, p)));
        View rest = new View(this);
        track.addView(rest, new LinearLayout.LayoutParams(0, -1, Math.max(0.02f, 1f - p)));

        final boolean blocked = Growth.expReadyForNext(this);
        TextView expTv = new TextView(this);
        expTv.setText(need <= 0
                ? "累计经验 " + exp + " · 已达最高等级"
                : "本级经验 " + inLv + " / " + need + "　（" + (int) (p * 100) + "%）　累计 " + exp + " 经验");
        expTv.setTextSize(Theme.fs(11));
        expTv.setTextColor(SUB);
        expTv.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(-1, -2);
        elp.topMargin = dp(8);
        card.addView(expTv, elp);

        if (blocked) {
            TextView warn = new TextView(this);
            warn.setText("经验已够，但硬性晋级条件未达成，等级暂时卡在 Lv." + level + "。");
            warn.setTextSize(Theme.fs(10.5f));
            warn.setTextColor(ACCENT);
            warn.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            warn.setLineSpacing(dp(3), 1f);
            warn.setPadding(dp(10), dp(8), dp(10), dp(8));
            warn.setBackground(rounded(ACCENT_SOFT, dp(10)));
            LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(-1, -2);
            wlp.topMargin = dp(8);
            card.addView(warn, wlp);
        }

        // 硬性晋级条件（经验之外必须满足的三项）
        TextView gateTitle = new TextView(this);
        gateTitle.setText("硬性晋级条件（升 Lv." + Math.min(Growth.MAX_LEVEL, level + 1) + " 需全部达成）");
        gateTitle.setTextSize(Theme.fs(11.5f));
        gateTitle.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        gateTitle.setTextColor(TEXT);
        LinearLayout.LayoutParams gt = new LinearLayout.LayoutParams(-1, -2);
        gt.topMargin = dp(14);
        card.addView(gateTitle, gt);

        addGateRow(card, "累计完成章节",
                Growth.chaptersDone(this), Growth.gateChapters(level + 1),
                "正文写完一章即计 1 章；当前门槛 " + Growth.gateChapters(level + 1) + " 章");
        int needBooks = Growth.gateBooks(level + 1);
        addGateRow(card, "完结整本作品",
                Growth.booksDone(this), needBooks,
                needBooks <= 0 ? "本阶段暂不要求完结整本"
                        : "一本书所有章节都写完才算 1 本");
        addGateRow(card, "分段改写句数",
                Growth.rewriteDone(this), Growth.gateRewrite(level + 1),
                "「分段改写」里已改写成功的句子累计，约 20 句 = 1 章");

        // 三格明细
        LinearLayout stats = new LinearLayout(this);
        stats.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams stlp = new LinearLayout.LayoutParams(-1, -2);
        stlp.topMargin = dp(14);
        card.addView(stats, stlp);
        statCell(stats, "累计字数", Growth.charsText(this));
        statCell(stats, "使用时长", Growth.durationText(this));
        statCell(stats, "总经验", exp + "");

        // 称号阶梯：当前档高亮，其余弱化，形成一张可读的进度地图
        TextView ladderTitle = new TextView(this);
        ladderTitle.setText("称号阶梯");
        ladderTitle.setTextSize(Theme.fs(11.5f));
        ladderTitle.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        ladderTitle.setTextColor(TEXT);
        LinearLayout.LayoutParams ldlp = new LinearLayout.LayoutParams(-1, -2);
        ldlp.topMargin = dp(16);
        card.addView(ladderTitle, ldlp);

        int[] steps = {1, 10, 20, 30, 40, 50, 60, 70, 80, 90, 100};
        LinearLayout ladder = new LinearLayout(this);
        ladder.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams ladderLp = new LinearLayout.LayoutParams(-1, -2);
        ladderLp.topMargin = dp(6);
        card.addView(ladder, ladderLp);
        for (int lv : steps) {
            LinearLayout lr = new LinearLayout(this);
            lr.setOrientation(LinearLayout.HORIZONTAL);
            lr.setGravity(Gravity.CENTER_VERTICAL);
            lr.setPadding(0, dp(5), 0, dp(5));
            ladder.addView(lr, new LinearLayout.LayoutParams(-1, -2));

            TextView dot = new TextView(this);
            boolean passed = level >= lv;
            boolean isCur = level >= lv && (ladderNext(level) < 0 || level < ladderNext(level));
            dot.setText(isCur ? "●" : (passed ? "○" : "·"));
            dot.setTextSize(Theme.fs(10));
            dot.setTextColor(isCur ? ACCENT : (passed ? ACCENT : DIM));
            lr.addView(dot, new LinearLayout.LayoutParams(dp(16), -2));

            TextView lvT = new TextView(this);
            lvT.setText("Lv." + lv);
            lvT.setTextSize(Theme.fs(11));
            lvT.setTextColor(isCur ? ACCENT : (passed ? TEXT : DIM));
            lvT.setTypeface(Typeface.DEFAULT, isCur ? Typeface.BOLD : Typeface.NORMAL);
            lr.addView(lvT, new LinearLayout.LayoutParams(dp(52), -2));

            TextView nm = new TextView(this);
            nm.setText(Growth.title(lv));
            nm.setTextSize(Theme.fs(11));
            nm.setTextColor(isCur ? TEXT : (passed ? TEXT : DIM));
            nm.setTypeface(Typeface.DEFAULT, isCur ? Typeface.BOLD : Typeface.NORMAL);
            lr.addView(nm, new LinearLayout.LayoutParams(0, -2, 1f));

            TextView req = new TextView(this);
            req.setText(lv >= 100 ? "满级" : "需 " + Growth.needFor(lv) + " 经验");
            req.setTextSize(Theme.fs(9.5f));
            req.setTextColor(DIM);
            lr.addView(req);
        }

        TextView rule = new TextView(this);
        rule.setText("经验：每写 1 个字 +0.1 经验（10 字 = 1 点），每使用 1 分钟 +2 经验；Lv.1→2 需 120 点，此后每级 +55 点。经验只是敲门砖，还必须同时满足三项硬条件才晋级：累计完成章节（约每级 +0.5 章）、每 10 级完结 1 本整书、每级 8 句分段改写。");
        rule.setTextSize(Theme.fs(10));
        rule.setTextColor(SUB);
        rule.setLineSpacing(dp(4), 1f);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
        rlp.topMargin = dp(12);
        card.addView(rule, rlp);
    }

    /** 当前等级所在阶梯的下一档门槛，用于判断高亮；无更上档返回 -1 */
    private int ladderNext(int level) {
        int[] steps = {1, 10, 20, 30, 40, 50, 60, 70, 80, 90, 100};
        for (int s : steps) if (level < s) return s;
        return -1;
    }

    /** 晋级条件一行：名称 + 当前/要求 + 达成状态 */
    private void addGateRow(LinearLayout card, String label, int have, int need, String hint) {
        boolean ok = need <= 0 || have >= need;
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(8), 0, dp(8));
        card.addView(row, new LinearLayout.LayoutParams(-1, -2));

        TextView dot = new TextView(this);
        dot.setText(ok ? "✓" : "○");
        dot.setTextSize(Theme.fs(12));
        dot.setTextColor(ok ? ACCENT : SUB);
        dot.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        row.addView(dot, new LinearLayout.LayoutParams(dp(20), -2));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(Theme.fs(11.5f));
        t.setTextColor(ok ? TEXT : SUB);
        t.setTypeface(Typeface.DEFAULT, ok ? Typeface.BOLD : Typeface.NORMAL);
        col.addView(t);

        TextView h = new TextView(this);
        h.setText(hint);
        h.setTextSize(Theme.fs(9.5f));
        h.setTextColor(SUB);
        h.setSingleLine(true);
        h.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(-1, -2);
        hlp.topMargin = dp(2);
        col.addView(h, hlp);

        TextView num = new TextView(this);
        num.setText(need <= 0 ? have + " / 不要求" : have + " / " + need);
        num.setTextSize(Theme.fs(11));
        num.setTextColor(ok ? ACCENT : SUB);
        num.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        num.setGravity(Gravity.END);
        num.setSingleLine(true);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(-2, -2);
        nlp.leftMargin = dp(8);
        row.addView(num, nlp);
    }

    private void statCell(LinearLayout parent, String label, String value) {
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER);
        parent.addView(cell, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView v = new TextView(this);
        v.setText(value);
        v.setTextSize(Theme.fs(13.5f));
        v.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        v.setTextColor(TEXT);
        v.setGravity(Gravity.CENTER);
        v.setSingleLine(true);
        v.setEllipsize(android.text.TextUtils.TruncateAt.END);
        cell.addView(v);

        TextView l = new TextView(this);
        l.setText(label);
        l.setTextSize(Theme.fs(9.5f));
        l.setTextColor(SUB);
        l.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(-1, -2);
        llp.topMargin = dp(3);
        cell.addView(l, llp);
    }

    // ================= 已写书目 =================
    private void buildBooks(LinearLayout box) {
        AppState st = AppState.get();
        int n = st == null || st.books == null ? 0 : st.books.length;

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.BOTTOM);
        titleRow.addView(sectionTitle("已写书目"), new LinearLayout.LayoutParams(0, -2, 1f));
        TextView count = new TextView(this);
        count.setText("共 " + n + " 本");
        count.setTextSize(Theme.fs(10.5f));
        count.setTextColor(SUB);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-2, -2);
        clp.bottomMargin = dp(4);
        titleRow.addView(count, clp);
        box.addView(titleRow);

        if (n == 0) {
            LinearLayout empty = new LinearLayout(this);
            empty.setOrientation(LinearLayout.VERTICAL);
            empty.setPadding(dp(16), dp(16), dp(16), dp(16));
            empty.setBackground(rounded(CARD, dp(Theme.R_MD)));
            LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(-1, -2);
            elp.topMargin = dp(8);
            box.addView(empty, elp);
            TextView e1 = new TextView(this);
            e1.setText("还没有作品");
            e1.setTextSize(Theme.fs(12));
            e1.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            e1.setTextColor(TEXT);
            empty.addView(e1);
            TextView e2 = new TextView(this);
            e2.setText("回首页点「写书」，从一句想法开始建第一本。");
            e2.setTextSize(Theme.fs(10.5f));
            e2.setTextColor(SUB);
            LinearLayout.LayoutParams e2lp = new LinearLayout.LayoutParams(-1, -2);
            e2lp.topMargin = dp(5);
            empty.addView(e2, e2lp);
            return;
        }

        for (int i = n - 1; i >= 0; i--) {
            final AppState.Book b = st.books[i];
            if (b == null) continue;

            int done = 0, total = b.textChapters == null ? 0 : b.textChapters.length;
            long chars = 0;
            if (b.textChapters != null) {
                for (AppState.TextChapter c : b.textChapters) {
                    if (c == null) continue;
                    if (c.sentences != null && !c.sentences.trim().isEmpty()) done++;
                    chars += c.chars();
                }
            }
            String genre = b.genreDisplay();
            if (genre == null || genre.trim().isEmpty()) genre = "未选流派";
            int pct = total <= 0 ? 0 : Math.round(done * 100f / total);

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(dp(16), dp(14), dp(16), dp(14));
            row.setBackground(rounded(CARD, dp(Theme.R_MD)));
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
            rlp.topMargin = dp(8);
            box.addView(row, rlp);

            // 书名行：书名占剩余宽度并省略，右侧只放一个状态角标
            LinearLayout nameRow = new LinearLayout(this);
            nameRow.setOrientation(LinearLayout.HORIZONTAL);
            nameRow.setGravity(Gravity.CENTER_VERTICAL);
            row.addView(nameRow);

            TextView bt = new TextView(this);
            bt.setText(b.displayTitle());
            bt.setTextSize(Theme.fs(13.5f));
            bt.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            bt.setTextColor(TEXT);
            bt.setSingleLine(true);
            bt.setEllipsize(android.text.TextUtils.TruncateAt.END);
            nameRow.addView(bt, new LinearLayout.LayoutParams(0, -2, 1f));

            TextView badge = new TextView(this);
            badge.setText(done >= total && total > 0 ? "已完成" : "进行中");
            badge.setTextSize(Theme.fs(9.5f));
            badge.setTextColor(ON_ACCENT);
            badge.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            badge.setPadding(dp(8), dp(2), dp(8), dp(2));
            badge.setBackground(rounded(done >= total && total > 0 ? ACCENT : ACCENT_SOFT,
                    dp(Theme.R_LG)));
            if (done < total || total == 0) badge.setTextColor(ACCENT);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-2, -2);
            blp.leftMargin = dp(8);
            nameRow.addView(badge, blp);

            TextView meta = new TextView(this);
            meta.setText(genre + " · " + done + "/" + total + " 章 · "
                    + (chars >= 10000 ? String.format(java.util.Locale.CHINA, "%.1f 万字", chars / 10000f)
                    : chars + " 字"));
            meta.setTextSize(Theme.fs(10.5f));
            meta.setTextColor(SUB);
            meta.setSingleLine(true);
            meta.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(-1, -2);
            mlp.topMargin = dp(5);
            row.addView(meta, mlp);

            // 每本一条细进度条，比纯数字更直观
            LinearLayout btrack = new LinearLayout(this);
            btrack.setOrientation(LinearLayout.HORIZONTAL);
            btrack.setBackground(rounded(ACCENT_SOFT, dp(4)));
            LinearLayout.LayoutParams btlp = new LinearLayout.LayoutParams(-1, dp(6));
            btlp.topMargin = dp(9);
            row.addView(btrack, btlp);
            View bfill = new View(this);
            bfill.setBackground(rounded(ACCENT, dp(4)));
            btrack.addView(bfill, new LinearLayout.LayoutParams(0, -1, Math.max(0.02f, pct / 100f)));
            View brest = new View(this);
            btrack.addView(brest, new LinearLayout.LayoutParams(0, -1, Math.max(0.02f, 1f - pct / 100f)));

            TextView time = new TextView(this);
            time.setText(b.updatedAt > 0 ? "最近更新 " + fmtDate(b.updatedAt) : "尚未保存进度");
            time.setTextSize(Theme.fs(9.5f));
            time.setTextColor(DIM);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-1, -2);
            tlp.topMargin = dp(6);
            row.addView(time, tlp);
        }

        TextView tip = new TextView(this);
        tip.setText("继续写、预览、清理作品请到首页「我的作品」。");
        tip.setTextSize(Theme.fs(10));
        tip.setTextColor(SUB);
        LinearLayout.LayoutParams tiplp = new LinearLayout.LayoutParams(-1, -2);
        tiplp.topMargin = dp(10);
        box.addView(tip, tiplp);
    }

    // ================= 账号安全 =================
    private void buildSecurity(LinearLayout box) {
        box.addView(sectionHeader("账号安全", "本地离线账号，数据只存在这台手机"));
        AccountManager.Account acc = AccountManager.getCurrentAccount(this);
        final String user = acc == null ? "" : acc.username;

        entryRow(box, "修改密码", "定期更换，避免与他人设备共用", v -> showChangePassword(user));
        entryRow(box, "切换账号", "换一个本地账号登录，数据互不影响", v -> {
            AccountManager.logout(this);
            startActivity(new Intent(this, LoginActivity.class));
            finish();
        });
        entryRow(box, "退出登录", "保留本机数据，重新登录即可继续", v -> confirmLogout());
    }

    private void showChangePassword(final String user) {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(18), dp(8), dp(18), dp(4));

        final EditText oldPwd = new EditText(this);
        oldPwd.setHint("当前密码");
        oldPwd.setHintTextColor(SUB);
        oldPwd.setTextColor(TEXT);
        oldPwd.setTextSize(Theme.fs(13));
        oldPwd.setSingleLine(true);
        oldPwd.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        panel.addView(oldPwd, new LinearLayout.LayoutParams(-1, -2));

        final EditText newPwd = new EditText(this);
        newPwd.setHint("新密码（至少 6 位）");
        newPwd.setHintTextColor(SUB);
        newPwd.setTextColor(TEXT);
        newPwd.setTextSize(Theme.fs(13));
        newPwd.setSingleLine(true);
        newPwd.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        panel.addView(newPwd, new LinearLayout.LayoutParams(-1, -2));

        new Theme.DialogBuilder(this)
                .setTitle("修改密码")
                .setView(panel)
                .setPositiveButton("保存", (d, w) -> {
                    String o = oldPwd.getText().toString();
                    String n = newPwd.getText().toString();
                    if (n.length() < 6) { toast("新密码至少 6 位"); return; }
                    boolean ok = AccountManager.changePassword(this, user, o, n);
                    AppLog.log(this, AppLog.SYS, "修改密码：" + (ok ? "成功" : "失败（原密码错误）"));
                    toast(ok ? "密码已修改" : "原密码不正确");
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void confirmLogout() {
        new Theme.DialogBuilder(this)
                .setTitle("退出登录")
                .setMessage("确定要退出当前账号吗？本机数据不会删除，重新登录即可继续。")
                .setPositiveButton("退出", (d, w) -> {
                    AccountManager.logout(this);
                    AppLog.log(this, AppLog.SYS, "退出登录（账号页）");
                    startActivity(new Intent(this, LoginActivity.class));
                    finish();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    // ================= 帮助与入口 =================
    private void buildHelp(LinearLayout box) {
        box.addView(sectionHeader("帮助与设置", null));
        entryRow(box, "使用教程 / 功能索引", "完整写作线、每个页面怎么用、Skill 与脚本、常见问题",
                v -> startActivity(new Intent(this, GuideActivity.class)));
        entryRow(box, "软件设置", "字数、风格、主题配色、壁纸、字号",
                v -> startActivity(new Intent(this, PrefsActivity.class)));
        entryRow(box, "AI 设置", "提供商、模型、Key、全局 Skill 管理",
                v -> startActivity(new Intent(this, SettingsActivity.class)));
        entryRow(box, "更新日志", "每版新增了什么，都在软件设置里",
                v -> startActivity(new Intent(this, PrefsActivity.class)));
    }

    /** 通用条目行：标题 + 说明 + 右侧箭头，点击整行跳转 */
    private void entryRow(LinearLayout box, String title, String desc, View.OnClickListener click) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(13), dp(16), dp(13));
        row.setBackground(rounded(CARD, dp(Theme.R_MD)));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
        rlp.topMargin = dp(8);
        box.addView(row, rlp);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(Theme.fs(12.5f));
        t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        t.setTextColor(TEXT);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        col.addView(t);

        TextView d = new TextView(this);
        d.setText(desc);
        d.setTextSize(Theme.fs(10));
        d.setTextColor(SUB);
        d.setSingleLine(true);
        d.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, -2);
        dlp.topMargin = dp(4);
        col.addView(d, dlp);

        TextView arrow = new TextView(this);
        arrow.setText("›");
        arrow.setTextSize(Theme.fs(16));
        arrow.setTextColor(SUB);
        arrow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(dp(20), -2);
        alp.leftMargin = dp(8);
        row.addView(arrow, alp);

        row.setOnClickListener(click);
    }

    private void buildFooter(LinearLayout box) {
        TextView f = new TextView(this);
        f.setText("小说写作助手 v2.24 · 纯原生 · 本地数据库 + 第三方 AI 直连");
        f.setTextSize(Theme.fs(9.5f));
        f.setTextColor(DIM);
        f.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(22);
        box.addView(f, lp);
    }

    private String fmtDate(long ms) {
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.setTimeInMillis(ms);
        int y = c.get(java.util.Calendar.YEAR);
        int m = c.get(java.util.Calendar.MONTH) + 1;
        int d = c.get(java.util.Calendar.DAY_OF_MONTH);
        int curY = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR);
        return (y == curY ? "" : y + "年") + m + "月" + d + "日";
    }

    // ================= 头像 =================
    private void loadAvatar() {
        AccountManager.Account acc = AccountManager.getCurrentAccount(this);
        Bitmap bmp = null;
        if (acc != null && acc.avatarPath != null && !acc.avatarPath.isEmpty()) {
            bmp = BitmapFactory.decodeFile(acc.avatarPath);
        }
        if (bmp != null) avatarView.setImageBitmap(circle(bmp));
        else avatarView.setImageResource(R.mipmap.ic_launcher);
    }

    private void pickAvatar() {
        Intent it = new Intent(Intent.ACTION_GET_CONTENT);
        it.setType("image/*");
        try {
            startActivityForResult(Intent.createChooser(it, "选择头像"), REQ_AVATAR);
        } catch (Exception e) {
            toast("没有可用的图库应用");
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_AVATAR || res != RESULT_OK || data == null || data.getData() == null) return;
        try {
            Uri uri = data.getData();
            InputStream is = getContentResolver().openInputStream(uri);
            Bitmap src = BitmapFactory.decodeStream(is);
            if (is != null) is.close();
            if (src == null) { toast("无法读取该图片"); return; }

            int side = Math.min(src.getWidth(), src.getHeight());
            int x = (src.getWidth() - side) / 2;
            int y = (src.getHeight() - side) / 2;
            Bitmap sq = Bitmap.createBitmap(src, x, y, side, side);
            Bitmap out = Bitmap.createScaledBitmap(sq, 256, 256, true);

            File dir = new File(getFilesDir(), "avatars");
            if (!dir.exists()) dir.mkdirs();
            File f = new File(dir, "avatar_" + System.currentTimeMillis() + ".jpg");
            java.io.FileOutputStream fos = new java.io.FileOutputStream(f);
            out.compress(Bitmap.CompressFormat.JPEG, 92, fos);
            fos.close();

            AccountManager.updateAvatar(this, f.getAbsolutePath());
            AppLog.log(this, AppLog.SYS, "账号页更换头像：" + f.getAbsolutePath());
            loadAvatar();
            toast("头像已更新");
        } catch (Exception e) {
            AppLog.log(this, AppLog.SYS, "更换头像失败：" + e.getMessage());
            toast("更换失败：" + e.getMessage());
        }
    }

    private Bitmap circle(Bitmap src) {
        Bitmap scaled = Bitmap.createScaledBitmap(src, 256, 256, true);
        Bitmap out = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(out);
        Path path = new Path();
        path.addCircle(128, 128, 126, Path.Direction.CW);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        cv.drawBitmap(scaled, 0, 0, p);
        p.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN));
        cv.drawPath(path, p);
        p.setXfermode(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2f);
        p.setColor(0x14000000);
        cv.drawCircle(128, 128, 125f, p);
        return out;
    }

    // ================= 小组件 =================
    /** 小节标题（仅文字） */
    private TextView sectionTitle(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(Theme.fs(15));
        t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        t.setTextColor(ACCENT);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(22);
        lp.bottomMargin = dp(4);
        t.setLayoutParams(lp);
        return t;
    }

    /** 小节标题 + 一行灰色说明，作为一个整体加入页面 */
    private LinearLayout sectionHeader(String s, String sub) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(0, dp(22), 0, 0);

        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(Theme.fs(15));
        t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        t.setTextColor(ACCENT);
        wrap.addView(t);

        if (sub != null && !sub.isEmpty()) {
            TextView st = new TextView(this);
            st.setText(sub);
            st.setTextSize(Theme.fs(10));
            st.setTextColor(SUB);
            st.setLineSpacing(dp(3), 1f);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, -2);
            slp.topMargin = dp(3);
            wrap.addView(st, slp);
        }
        return wrap;
    }

    private void stylePrimary(Button b) {
        b.setTextColor(0xFFFFFFFF);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        b.setBackground(Theme.grad(this, Theme.R_MD, 0));
        b.setElevation(0);
        b.setStateListAnimator(null);
    }

    /** 卡片走玻璃渐变（上亮下暗），其它填充仍用纯色；全程无描边 */
    private GradientDrawable rounded(int fill, int r) {
        if (fill == CARD) {
            int a = (fill >>> 24) & 0xFF;
            int top = Theme.withAlpha(Theme.blend(fill, 0xFFFFFFFF, 0.05f), a);
            int bottom = Theme.withAlpha(Theme.blend(fill, Theme.bg(), 0.28f), Math.max(150, a - 14));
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

    private GradientDrawable oval(int fill) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(fill);
        return g;
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP,
                v * Theme.SPACE, getResources().getDisplayMetrics());
    }
}
