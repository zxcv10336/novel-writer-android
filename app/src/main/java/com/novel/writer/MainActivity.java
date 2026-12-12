package com.novel.writer;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import android.widget.Toast;

public class MainActivity extends Activity {

    // 动态配色（随软件设置的日间/夜间与主题色变化）；DARK 表示强调色按钮上的深色文字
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

    private AppState state;
    private LinearLayout root;
    private TextView headerTitle;
    private LinearLayout pageBox;

    private String view = "home";          // home | books | settings | ai | editor
    private AppState.Book book;
    private TextView[] stepViews = new TextView[8];
    private LinearLayout bottomBar;
    private android.widget.FrameLayout stage;
    private Button btnPrev, btnNext;
    private boolean inFlow = false;
    private boolean autoFirstBusy = false;  // 成书页自动生成首句防重复触发
    private boolean autoContinue = false;   // 写完/采用一句后，自动衔接生成下一句
    private boolean ideasBusy = false;      // 开题 AI 创意请求进行中
    private boolean outlineBusy = false;    // 大纲 AI 生成进行中
    private boolean plansBusy = false;      // 细纲 AI 生成进行中
    private boolean worldBusy = false;      // 世界观 AI 补全进行中
    private boolean charBusy = false;       // 人物 AI 生成进行中
    private boolean factionBusy = false;    // 势力 AI 生成进行中
    private boolean volumeBusy = false;     // 分卷 AI 生成进行中
    private int charEditIdx = -1;           // 人物库编辑索引（-1=列表）
    private int factionEditIdx = -1;        // 势力库编辑索引（-1=列表）
    private int volumeEditIdx = -1;         // 分卷编辑索引（-1=列表）
    private boolean wholeBusy = false;      // AI 整章正文生成进行中
    private java.util.List<String> revealLines = null;  // 整章逐句确认：AI 整章拆句列表
    private int revealCount = -1;           // 已确认句数；-1 表示不在逐句确认模式
    private String rewriteDraft = "";       // 当前句用户改写草稿（render 重建时回填，防输入丢失）

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AppLog.init(this);
        installCrashHandler();

        // 安装包自带的种子数据：先导入再进登录判断（备份里带着账号）
        if (SeedRestore.seedPending(this)) {
            SeedRestore.applySeedIfNeeded(this, () -> startApp());
            return;
        }
        startApp();
    }

    /** 真正的启动流程：登录检查 → 载入状态 → 渲染首页 */
    private void startApp() {
        // 登录检查：未登录跳转到登录页
        String currentUser = AccountManager.getCurrentUser(this);
        if (currentUser == null || currentUser.isEmpty()) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }

        state = AppState.load(this);
        applyTheme();
        Theme.applyStatusBar(this);
        AppLog.log(this, AppLog.SYS, "应用启动，用户=" + currentUser + "，初始化主界面");

        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0x00000000);
        root.setLayoutParams(new LinearLayout.LayoutParams(-1, -1));
        root.setPadding(0, Theme.statusBarHeight(this), 0, 0);
        setContentView(Theme.shell(this, root));
        Theme.applyKeyboardInsets(this, root);

        render();

        // 首次打开：自动展示一次新手教程 / 功能索引，只弹一次
        if (!state.settings.guideShown) {
            state.settings.guideShown = true;
            state.save(this);
            AppLog.log(this, AppLog.SYS, "首次启动，展示新手教程");
            startActivity(new Intent(this, GuideActivity.class));
        }

        // 新装且书架为空：如果「下载」里有备份，提示一键接上
        SeedRestore.offerDownloadBackup(this, state.books == null ? 0 : state.books.length);

        // 打开软件时提醒新版本（可在设置里关掉）；等首屏铺好再查，免得和教程页、恢复提示抢焦点
        root.postDelayed(() -> {
            if (!isFinishing() && !isDestroyed()) maybeCheckUpdate();
        }, 700);
    }

    /**
     * 打开软件时提醒新版本：
     * 1）先用本地缓存判断——上次查到的版本比本机新、且没被跳过，就立刻弹，不联网也能提醒；
     * 2）距上次成功检查超过 10 分钟，就再静默查一次 GitHub，结果写回缓存（新版本刚发出来也能很快看到）。
     * 同一版本每天最多自动提醒一次；设置页手动检查不受限制。
     */
    private void maybeCheckUpdate() {
        if (!state.settings.updateAuto) return;
        long now = System.currentTimeMillis();

        UpdateChecker.Release cached = UpdateChecker.fromJson(state.settings.updateCache);
        if (cached != null) remindIfNewer(cached);

        long last = state.settings.updateLastCheck;
        if (last > 0 && last <= now && now - last < 10L * 60 * 1000) return;   // 10 分钟内查过就不再请求

        UpdateChecker.check(this, (r, newer, err) -> {
            if (err != null || r == null) return;   // 查不到就安静，不打扰写作
            runOnUiThread(() -> {
                // onResume 会重置 state，这里重新取当前对象，避免写进旧对象丢掉
                AppState.Settings cur = state.settings;
                cur.updateLastCheck = System.currentTimeMillis();
                cur.updateCache = UpdateChecker.toJson(r);
                cur.updateCacheAt = cur.updateLastCheck;
                state.save(MainActivity.this);
                if (!newer) return;
                remindIfNewer(r);
            });
        });
    }

    /** 有新版本且没被跳过就弹窗；同一版本当天已提醒过则跳过。返回是否弹了 */
    private boolean remindIfNewer(UpdateChecker.Release r) {
        if (r == null || r.version == null || r.version.isEmpty()) return false;
        AppState.Settings st = state.settings;
        if (UpdateChecker.compare(r.version, UpdateChecker.versionName(this)) <= 0) return false;
        String skip = st.updateSkip == null ? "" : st.updateSkip.trim();
        if (r.version.equals(skip)) return false;
        String day = new java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.CHINA)
                .format(new java.util.Date());
        String key = r.version + "@" + day;
        if (key.equals(st.updatePromptKey)) return false;
        st.updatePromptKey = key;
        state.save(this);
        AppLog.log(this, AppLog.SYS, "打开软件发现新版本 v" + r.version + "，自动提醒");
        UpdateChecker.show(this, r, true);
        return true;
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 从设置页等子页面返回后，重新从磁盘加载最新配置（Key/地址/模型），避免内存里仍是旧空配置
        autoContinue = false;
        autoFirstBusy = false;
        ideasBusy = false;
        // 清理整章逐句确认的跨页残留
        revealLines = null; revealCount = -1; wholeBusy = false; rewriteDraft = "";
        String currentBookId = book == null ? null : book.id;
        state = AppState.load(this);
        applyTheme();
        Theme.applyStatusBar(this);
        book = null;
        if (currentBookId != null) {
            for (int i = 0; i < state.books.length; i++) {
                if (state.books[i] == null) continue;
                if (currentBookId.equals(state.books[i].id)) {
                    book = state.books[i];
                    state.currentBook = i;
                    break;
                }
            }
        }
        setContentView(Theme.shell(this, root));
        render();
    }

    private View buildHeader() {        LinearLayout h = new LinearLayout(this);
        h.setOrientation(LinearLayout.HORIZONTAL);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.setPadding(dp(20), dp(16), dp(20), dp(12));

        // 首页顶部直接显示账号用户栏（头像+昵称+退出）
        if ("home".equals(view)) {
            android.widget.ImageView avatar = new android.widget.ImageView(this);
            AccountManager.Account acc = AccountManager.getCurrentAccount(this);
            AppLog.log(this, AppLog.SYS, "buildHeader 头像路径: " + (acc != null ? acc.avatarPath : "null"));
            setCircularAvatar(avatar, acc);
            LinearLayout.LayoutParams avlp = new LinearLayout.LayoutParams(dp(36), dp(36));
            h.addView(avatar, avlp);

            LinearLayout tbox = new LinearLayout(this);
            tbox.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -2, 1f);
            tlp.leftMargin = dp(10);
            h.addView(tbox, tlp);

            String nickname = acc != null ? (acc.nickname.isEmpty() ? acc.username : acc.nickname) : "";
            TextView nameTv = new TextView(this);
            nameTv.setText(nickname);
            nameTv.setTextColor(TEXT);
            nameTv.setTextSize(sz(16));
            nameTv.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            tbox.addView(nameTv);

            // 点整条（头像+笔名）进入账号页：笔名设置 / 等级详情 / 已写书目
            h.setOnClickListener(v -> startActivity(new Intent(this, AccountActivity.class)));

            // 退出按钮
            TextView logoutTv = new TextView(this);
            logoutTv.setText("退出");
            logoutTv.setTextColor(SUB);
            logoutTv.setTextSize(sz(12));
            logoutTv.setPadding(dp(8), dp(4), dp(4), dp(4));
            logoutTv.setOnClickListener(v -> {
                new Theme.DialogBuilder(this)
                    .setTitle("退出登录")
                    .setMessage("确定要退出登录吗？")
                    .setPositiveButton("退出", (d, w) -> {
                        AccountManager.logout(this);
                        startActivity(new Intent(this, LoginActivity.class));
                        finish();
                    })
                    .setNegativeButton("取消", null)
                    .show();
            });
            h.addView(logoutTv);

            // 首页也要创建 headerTitle（隐藏，避免空指针）
            headerTitle = new TextView(this);
            headerTitle.setVisibility(View.GONE);
            return h;
        }

        // 其他页面显示返回+标题
        TextView logo = new TextView(this);
        logo.setText("←");
        logo.setTextColor(TEXT);
        logo.setTextSize(sz(18));
        logo.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        logo.setGravity(Gravity.CENTER);
        logo.setBackground(rounded(CARD, dp(Theme.R_SM), LINE));
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(dp(40), dp(40));
        logo.setOnClickListener(v -> onBackPressed());
        h.addView(logo, llp);
        LinearLayout tbox = new LinearLayout(this);
        tbox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -2, 1f);
        tlp.leftMargin = dp(10);
        h.addView(tbox, tlp);
        headerTitle = new TextView(this);
        headerTitle.setText("");
        headerTitle.setTextColor(TEXT);
        headerTitle.setTextSize(sz(17));
        headerTitle.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        tbox.addView(headerTitle);
        TextView homeBtn = new TextView(this);
        homeBtn.setText("首页");
        homeBtn.setTextColor(ACCENT);
        homeBtn.setTextSize(sz(13));
        homeBtn.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        homeBtn.setGravity(Gravity.CENTER);
        homeBtn.setPadding(dp(14), dp(6), dp(14), dp(6));
        homeBtn.setBackground(rounded(Theme.accentSoft(), dp(Theme.R_SM), LINE));
        homeBtn.setVisibility("home".equals(view) ? View.GONE : View.VISIBLE);
        h.addView(homeBtn);
        homeBtn.setOnClickListener(v -> goHome());
        return h;
    }

    private void goHome() {
        view = "home";
        inFlow = false;
        render();
    }

    @Override
    public void onBackPressed() {
        // 流程内层级返回：开题/大纲/细纲/成书中先退阶段，再回作品列表，最后回首页，避免直接退出到桌面
        if (inFlow && book != null) {
            if (book.stage > 0) {
                book.stage--;
                save();
                render();
                return;
            }
            book = null;
            view = "books";
            inFlow = false;
            render();
            return;
        }
        if ("books".equals(view)) {
            view = "home";
            inFlow = false;
            render();
            return;
        }
        super.onBackPressed();
    }

    private void save() {
        if (book != null) AppLog.log(this, AppLog.SAVE, "保存作品进度：" + book.displayTitle());
        state.save(this);
    }

    // ================= 首页 =================
    private void render() {
        applyTheme();
        Theme.applyStatusBar(this);
        root.setBackgroundColor(0x00000000);
        root.removeAllViews();
        root.addView(buildHeader());
        // 舞台：内容铺满整块，底部操作栏浮在内容上方，内容会从栏体下面滑过（亚克力才能真正透出内容）
        stage = new android.widget.FrameLayout(this);
        root.addView(stage, new LinearLayout.LayoutParams(-1, 0, 1f));
        pageBox = new LinearLayout(this);
        pageBox.setOrientation(LinearLayout.VERTICAL);
        stage.addView(pageBox, new android.widget.FrameLayout.LayoutParams(-1, -1));
        if (view.equals("home")) renderHome();
        else if (view.equals("books")) renderBooks();
        else if (view.equals("editor")) renderEditor();
        Theme.unifyButtons(root);
    }

    private void renderHome() {
        headerTitle.setText("小说写作助手");
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(20), dp(20), dp(28));
        sv.addView(box);

        // ===== 成长面板（等级 / 经验 / 字数 / 使用时长）=====
        LinearLayout heroCard = new LinearLayout(this);
        heroCard.setOrientation(LinearLayout.VERTICAL);
        heroCard.setBackground(Theme.grad(this, Theme.R_LG, 0));
        heroCard.setPadding(dp(20), dp(18), dp(20), dp(18));
        heroCard.setElevation(0);
        box.addView(heroCard, new LinearLayout.LayoutParams(-1, -2));

        int lv = Growth.level(this);
        long expIn = Growth.expInLevel(this);
        long need = Growth.needThisLevel(this);

        // 第一行：等级徽章 + 称号 + 右侧经验数字
        LinearLayout lvRow = new LinearLayout(this);
        lvRow.setOrientation(LinearLayout.HORIZONTAL);
        lvRow.setGravity(Gravity.CENTER_VERTICAL);
        heroCard.addView(lvRow);

        TextView lvBadge = new TextView(this);
        lvBadge.setText(" Lv." + lv + " ");
        lvBadge.setTextSize(sz(15));
        lvBadge.setTextColor(0xFFFFFFFF);
        lvBadge.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        lvBadge.setGravity(Gravity.CENTER);
        lvBadge.setPadding(dp(10), dp(4), dp(10), dp(4));
        lvBadge.setBackground(rounded(0x33FFFFFF, dp(Theme.R_SM), 0));
        lvRow.addView(lvBadge);

        TextView lvTitle = new TextView(this);
        lvTitle.setText(Growth.title(lv));
        lvTitle.setTextColor(0xFFFFFFFF);
        lvTitle.setTextSize(sz(15));
        lvTitle.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        lvTitle.setLetterSpacing(0.04f);
        LinearLayout.LayoutParams lvtlp = new LinearLayout.LayoutParams(0, -2, 1f);
        lvtlp.leftMargin = dp(10);
        lvRow.addView(lvTitle, lvtlp);

        TextView expTv = new TextView(this);
        expTv.setText(lv >= Growth.MAX_LEVEL ? "已满级" : (expIn + " / " + need));
        expTv.setTextColor(0xE6FFFFFF);
        expTv.setTextSize(sz(12));
        lvRow.addView(expTv);

        // 经验进度条：外层浅色轨道 + 内层渐变（用权重实现比例，无需等布局完成）
        LinearLayout track = new LinearLayout(this);
        track.setOrientation(LinearLayout.HORIZONTAL);
        track.setBackground(rounded(0x3DFFFFFF, dp(6), 0));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-1, dp(10));
        tlp.topMargin = dp(10);
        heroCard.addView(track, tlp);

        int pct = Math.round(Growth.progress(this) * 100);
        if (pct < 0) pct = 0;
        if (pct > 100) pct = 100;
        View trackFill = new View(this);
        trackFill.setBackground(Theme.bg(this, 0xFFFFFFFF, dp(6), 0));
        track.addView(trackFill, new LinearLayout.LayoutParams(0, -1, Math.max(1, pct)));
        View trackRest = new View(this);
        track.addView(trackRest, new LinearLayout.LayoutParams(0, -1, Math.max(0, 100 - pct)));

        // 第二行：四项统计
        LinearLayout statRow = new LinearLayout(this);
        statRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams srp = new LinearLayout.LayoutParams(-1, -2);
        srp.topMargin = dp(16);
        heroCard.addView(statRow, srp);
        statRow.addView(statCell("写作字数", Growth.charsText(this), true));
        statRow.addView(statCell("使用时长", Growth.durationText(this), false));

        // 第三行：本月/激励文案
        TextView nextHint = new TextView(this);
        if (lv >= Growth.MAX_LEVEL) {
            nextHint.setText("已达成 Lv.100 · 传说执笔人，继续写下去");
        } else if (Growth.expReadyForNext(this)) {
            // 经验够了但硬性晋级条件没达成：明确告诉用户卡在哪，不要让人以为经验白攒了
            nextHint.setText("经验已够升 Lv." + (lv + 1) + "，但还差：" + Growth.gateMissText(this));
        } else {
            long remain = Math.max(0, need - expIn);
            nextHint.setText("再攒 " + remain + " 经验升到 Lv." + (lv + 1) + " · 1 字 0.1 经验，1 分钟 2 经验");
        }
        nextHint.setTextColor(0xCCFFFFFF);
        nextHint.setTextSize(sz(11));
        LinearLayout.LayoutParams nhlp = new LinearLayout.LayoutParams(-1, -2);
        nhlp.topMargin = dp(12);
        heroCard.addView(nextHint, nhlp);

        if (state.books != null && state.books.length > 0) {
            TextView recent = Theme.section(this, "最近作品");
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
            rlp.topMargin = dp(26);
            rlp.bottomMargin = dp(4);
            box.addView(recent, rlp);
            int shown = Math.min(2, state.books.length);
            for (int i = 0; i < shown; i++) {
                final AppState.Book b = state.books[state.books.length - 1 - i];
                if (b == null) continue;
                int done = 0;
                if (b.textChapters != null) for (AppState.TextChapter c : b.textChapters)
                    if (c != null && !c.sentences.trim().isEmpty()) done++;
                String meta = (b.genreName.isEmpty() ? "未选流派" : b.genreName) + " · 已写章节 " + done + "/" + (b.textChapters == null ? 0 : b.textChapters.length);
                box.addView(iconRow(R.drawable.ic_books, I_BLUE, b.displayTitle(), meta, v -> openBook(b)));
            }
        }

        // === 最近操作快捷入口 ===
        java.util.List<String> recent = getRecent();
        if (!recent.isEmpty()) {
            TextView recentTitle = Theme.section(this, "最近操作");
            LinearLayout.LayoutParams rtlp = new LinearLayout.LayoutParams(-1, -2);
            rtlp.topMargin = dp(26);
            rtlp.bottomMargin = dp(4);
            box.addView(recentTitle, rtlp);

            // 横向滚动的 chip 列表
            android.widget.HorizontalScrollView hsv = new android.widget.HorizontalScrollView(this);
            hsv.setHorizontalScrollBarEnabled(false);
            LinearLayout chipRow = new LinearLayout(this);
            chipRow.setOrientation(LinearLayout.HORIZONTAL);
            for (String action : recent) {
                TextView chip = new TextView(this);
                chip.setText(action);
                chip.setTextSize(sz(13));
                chip.setTextColor(TEXT);
                chip.setPadding(dp(16), dp(10), dp(16), dp(10));
                chip.setBackground(rounded(CARD, dp(Theme.R_LG), CARD));
                chip.setElevation(0);
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-2, -2);
                clp.rightMargin = dp(10);
                chipRow.addView(chip, clp);
                // 点击 chip 直接跳对应功能
                chip.setOnClickListener(v -> {
                    if (action.equals("写书")) {
                        // 如果有作品，打开最后一个（继续写）；没有才新建
                        if (state.books != null && state.books.length > 0) {
                            openBook(state.books[state.books.length - 1]);
                        } else {
                            newBook();
                        }
                    }
                    else if (action.equals("分段改写")) startActivity(new Intent(this, RewriteActivity.class));
                    else if (action.equals("公文助手")) startActivity(new Intent(this, DocActivity.class));
                    else if (action.equals("写作训练")) startActivity(new Intent(this, TrainActivity.class));
                    else if (action.equals("AI 对话")) startActivity(new Intent(this, ChatActivity.class));
                    else if (action.equals("小说库")) startActivity(new Intent(this, LibraryActivity.class));
                    else if (action.equals("投稿规则")) startActivity(new Intent(this, RulesActivity.class));
                    else if (action.equals("AI 设置")) startActivity(new Intent(this, SettingsActivity.class));
                    else if (action.equals("软件设置")) startActivity(new Intent(this, PrefsActivity.class));
                    else if (action.equals("文剧工坊")) startActivity(new Intent(this, com.novel.writer.drama.DramaActivity.class));
                    else if (action.equals("我的作品")) { view = "books"; render(); }
                });
            }
            hsv.addView(chipRow);
            box.addView(hsv);
        }

        TextView menuTitle = Theme.section(this, "创作工具");
        LinearLayout.LayoutParams mtlp = new LinearLayout.LayoutParams(-1, -2);
        mtlp.topMargin = dp(26);
        mtlp.bottomMargin = dp(4);
        box.addView(menuTitle, mtlp);

        int skNow = SkillLibrary.installedCount();
        box.addView(iconRow(R.drawable.ic_write, I_GREEN, "写书",
                skNow > 0 ? "新建作品 · 开题 → 大纲 → 成书 · Skill " + skNow + " 项生效"
                        : "新建作品 · 开题 → 大纲 → 细纲 → 成书", v -> newBook()));
        AppState.Settings st0 = AppState.get().settings;
        String tgt = st0.targetPlatform == null ? "" : st0.targetPlatform.trim();
        box.addView(iconRow(R.drawable.ic_chat, I_TEAL, "分段改写",
                tgt.isEmpty() ? "导入本地小说 · 逐句改写 · AI 润色" : "导入本地小说 · 逐句改写 · 对齐「" + tgt + "」",
                v -> startActivity(new Intent(this, RewriteActivity.class))));
        box.addView(iconRow(R.drawable.ic_books, I_ORANGE, "公文助手", "通知/报告/请示/函/总结 · 自动排版 · 导出TXT", v -> startActivity(new Intent(this, DocActivity.class))));
        box.addView(iconRow(R.drawable.ic_chat, I_TEAL, "写作训练", "AI 生成题目 · 打分点评 · 同义词推荐 · 提升建议", v -> startActivity(new Intent(this, TrainActivity.class))));
        box.addView(iconRow(R.drawable.ic_books, I_BLUE, "我的作品", "查看、继续、预览、阅读全部作品", v -> { view = "books"; render(); }));
        box.addView(iconRow(R.drawable.ic_chat, I_PURPLE, "文剧工坊", "小说 → 短剧分镜表 / 互动剧 · 画面 · AI 润色", v -> startActivity(new Intent(this, com.novel.writer.drama.DramaActivity.class))));
        box.addView(iconRow(R.drawable.ic_chat, I_PURPLE, "AI 对话", "和 AI 聊写作：开题、大纲、卡文、拆书", v -> startActivity(new Intent(this, ChatActivity.class))));
        box.addView(iconRow(R.drawable.ic_library, I_TEAL, "小说库", "上传小说 · AI 拆书 · 阅读参考", v -> startActivity(new Intent(this, LibraryActivity.class))));
        box.addView(iconRow(R.drawable.ic_rules, I_ORANGE, "投稿规则",
                (tgt.isEmpty() ? RuleData.all().length + " 家平台 · 签约福利 · 官网同步"
                        : RuleData.all().length + " 家 · 当前目标「" + tgt + "」") ,
                v -> startActivity(new Intent(this, RulesActivity.class))));
        box.addView(iconRow(R.drawable.ic_ai, I_RED, "AI 设置", "接入 DeepSeek / OpenAI / Kimi / 通义 · 配置与自检", v -> startActivity(new Intent(this, SettingsActivity.class))));
        box.addView(iconRow(R.drawable.ic_settings, I_GRAY, "软件设置", "笔名 · 风格 · 主题配色 · 字体大小 · 昼夜模式 · 日志", v -> startActivity(new Intent(this, PrefsActivity.class))));

        bodyAdd(sv);
    }

    // 功能图标主色（昼夜通用饱和色）
    private static final int I_GREEN  = 0xFF3FAE7A;
    private static final int I_BLUE   = 0xFF4C8DFF;
    private static final int I_PURPLE = 0xFF9B7BE0;
    private static final int I_TEAL   = 0xFF2BB3A3;
    private static final int I_ORANGE = 0xFFE8963A;
    private static final int I_RED    = 0xFFE06A5E;
    private static final int I_GRAY   = 0xFF8A93A6;

    /** 给主色叠加透明度，生成昼夜自适应的图标浅底色 */
    private static int tintBg(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    /** 简洁图标行卡片：左侧彩色圆角图标块 + 标题描述 + 右侧箭头 */
    private LinearLayout iconRow(int iconRes, int tint, String title, String desc, View.OnClickListener click) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(15), dp(14), dp(15), dp(14));
        card.setBackground(rounded(CARD, dp(Theme.R_MD), LINE));
        card.setElevation(0);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(10);
        card.setLayoutParams(lp);

        // 图标块：浅色圆角底 + 主色矢量图标
        LinearLayout iconBox = new LinearLayout(this);
        iconBox.setGravity(Gravity.CENTER);
        int bgAlpha = Theme.isNight() ? 46 : 30;
        iconBox.setBackground(rounded(tintBg(tint, bgAlpha), dp(Theme.R_MD), tintBg(tint, bgAlpha)));
        ImageView iconView = new ImageView(this);
        iconView.setImageResource(iconRes);
        iconView.setColorFilter(tint);
        LinearLayout.LayoutParams ivp = new LinearLayout.LayoutParams(dp(28), dp(28));
        iconBox.addView(iconView, ivp);
        LinearLayout.LayoutParams ibp = new LinearLayout.LayoutParams(dp(52), dp(52));
        card.addView(iconBox, ibp);

        // 标题 + 描述
        LinearLayout tbox = new LinearLayout(this);
        tbox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -2, 1f);
        tlp.leftMargin = dp(14);
        card.addView(tbox, tlp);
        TextView tt = new TextView(this);
        tt.setText(title);
        tt.setTextColor(TEXT);
        tt.setTextSize(sz(15.5f));
        tt.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        tt.setMaxLines(1);
        tt.setEllipsize(TextUtils.TruncateAt.END);
        tbox.addView(tt);
        TextView dd = new TextView(this);
        dd.setText(desc);
        dd.setTextColor(SUB);
        dd.setTextSize(sz(12));
        dd.setLineSpacing(dp(2), 1.1f);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, -2);
        dlp.topMargin = dp(4);
        tbox.addView(dd, dlp);

        // 右侧箭头
        TextView arrow = new TextView(this);
        arrow.setText("›");
        arrow.setTextColor(ACCENT);
        arrow.setTextSize(sz(22));
        arrow.setPadding(dp(8), 0, dp(2), 0);
        card.addView(arrow);

        card.setOnClickListener(v -> {
            AppLog.log(this, AppLog.UI, "首页点击：" + title);
            recordRecent(title);
            click.onClick(v);
        });
        return card;
    }

    // === 最近操作记录 ===
    private static final String PREF_RECENT = "recent_actions";
    private static final int MAX_RECENT = 5;

    private void recordRecent(String action) {
        try {
            android.content.SharedPreferences sp = getSharedPreferences(PREF_RECENT, MODE_PRIVATE);
            org.json.JSONArray arr = new org.json.JSONArray(sp.getString("list", "[]"));
            // 去重：如果已存在就移除
            for (int i = arr.length() - 1; i >= 0; i--) {
                if (arr.getString(i).equals(action)) arr.remove(i);
            }
            // 加到最前面
            org.json.JSONArray newArr = new org.json.JSONArray();
            newArr.put(action);
            for (int i = 0; i < arr.length() && newArr.length() < MAX_RECENT; i++) {
                newArr.put(arr.getString(i));
            }
            sp.edit().putString("list", newArr.toString()).apply();
        } catch (Exception e) {
            AppLog.log(this, AppLog.SYS, "记录最近操作失败：" + e.getMessage());
        }
    }

    private java.util.List<String> getRecent() {
        java.util.List<String> list = new java.util.ArrayList<>();
        try {
            android.content.SharedPreferences sp = getSharedPreferences(PREF_RECENT, MODE_PRIVATE);
            org.json.JSONArray arr = new org.json.JSONArray(sp.getString("list", "[]"));
            for (int i = 0; i < arr.length(); i++) list.add(arr.getString(i));
        } catch (Exception e) {}
        return list;
    }

    // ================= 作品库 =================
    private void renderBooks() {
        headerTitle.setText("我的作品");
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(8), dp(16), dp(16));
        sv.addView(box);

        Button newB = new Button(this);
        newB.setText("+ 新建作品");
        newB.setTextColor(DARK);
        newB.setTextSize(sz(14));
        newB.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        newB.setBackground(rounded(ACCENT, Theme.R_MD, ACCENT));
        box.addView(newB);
        newB.setOnClickListener(v -> newBook());

        if (state.books == null || state.books.length == 0) {
            TextView e = new TextView(this);
            e.setText("还没有作品——点“新建作品”开始第一本。");
            e.setTextColor(SUB);
            e.setTextSize(sz(14));
            LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(-1, -2);
            elp.topMargin = dp(20);
            box.addView(e, elp);
            bodyAdd(sv);
            return;
        }

        for (int i = state.books.length - 1; i >= 0; i--) {
            final int idx = i;
            final AppState.Book b = state.books[i];
            if (b == null) continue;
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(14), dp(12), dp(14), dp(8));
            card.setBackground(rounded(CARD, Theme.R_MD, LINE));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, -2);
            clp.topMargin = dp(10);
            box.addView(card, clp);

            LinearLayout top = new LinearLayout(this);
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL);
            card.addView(top);

            // 封面：有图就用图，没图用「书名首字」占位，尺寸固定 56x78（3:4）
            View cover = bookCover(b, 56, 78);
            LinearLayout.LayoutParams cvlp = new LinearLayout.LayoutParams(dp(56), dp(78));
            cvlp.rightMargin = dp(12);
            top.addView(cover, cvlp);

            LinearLayout info = new LinearLayout(this);
            info.setOrientation(LinearLayout.VERTICAL);
            top.addView(info, new LinearLayout.LayoutParams(0, -2, 1f));

            TextView tt = new TextView(this);
            tt.setText(b.displayTitle());
            tt.setTextColor(TEXT);
            tt.setTextSize(sz(15));
            tt.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            tt.setSingleLine(true);
            tt.setEllipsize(TextUtils.TruncateAt.END);
            info.addView(tt);

            int done = 0;
            if (b.textChapters != null) for (AppState.TextChapter c : b.textChapters)
                if (c != null && c.sentences != null && !c.sentences.trim().isEmpty()) done++;
            long chars = WorkShelf.totalChars(b);
            String genre = b.genreDisplay();
            if (genre == null || genre.trim().isEmpty()) genre = "未设流派";
            TextView meta = new TextView(this);
            meta.setText(("rewrite".equals(b.source) ? "分段改写 · " : "") + genre
                    + " · 已写 " + done + "/" + (b.textChapters == null ? 0 : b.textChapters.length) + " 章"
                    + " · " + (chars >= 10000 ? String.format(java.util.Locale.CHINA, "%.1f 万字", chars / 10000f) : chars + " 字"));
            meta.setTextColor(SUB);
            meta.setTextSize(sz(11));
            meta.setSingleLine(true);
            meta.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(-1, -2);
            mlp.topMargin = dp(4);
            info.addView(meta, mlp);

            TextView intro = new TextView(this);
            intro.setText(b.intro == null || b.intro.trim().isEmpty() ? "还没有简介，点「管理」补一句" : b.intro.trim());
            intro.setTextColor(b.intro == null || b.intro.trim().isEmpty() ? 0x80000000 : SUB);
            intro.setTextSize(sz(10.5f));
            intro.setMaxLines(2);
            intro.setEllipsize(TextUtils.TruncateAt.END);
            intro.setLineSpacing(dp(2), 1.1f);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(-1, -2);
            ilp.topMargin = dp(5);
            info.addView(intro, ilp);

            // 操作行：底部一排等宽文字按钮，点卡片本体是打开作品
            LinearLayout ops = new LinearLayout(this);
            ops.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams opslp = new LinearLayout.LayoutParams(-1, -2);
            opslp.topMargin = dp(8);
            card.addView(ops, opslp);
            bookOp(ops, "阅读", ACCENT, v -> {
                state.currentBook = idx;
                save();
                Intent ri = new Intent(this, ReaderActivity.class);
                ri.putExtra("type", "book");
                ri.putExtra("id", 0L);
                startActivity(ri);
            });
            bookOp(ops, "拆书分析", ACCENT, v -> {
                AppLog.log(this, AppLog.UI, "从作品列表进入拆书分析：" + b.displayTitle());
                Intent bi = new Intent(this, AnalysisActivity.class);
                bi.putExtra("kind", "book");
                bi.putExtra("bookId", b.id);
                startActivity(bi);
            });
            bookOp(ops, "导出", ACCENT, v -> exportBook(b));
            bookOp(ops, "管理", SUB, v -> bookManageDialog(idx, b));

            card.setOnClickListener(v -> openBook(b));
        }
        bodyAdd(sv);
    }

    // ============ 作品书架：封面 / 操作 / 管理 / 导出 ============
    private static final int REQUEST_PICK_COVER = 1002;
    private String pendingCoverBookId = null;

    /** 封面视图：有自定义封面显示图片，否则用书名首字做占位（无描边、无阴影） */
    private View bookCover(AppState.Book b, int wDp, int hDp) {
        if (b.coverPath != null && !b.coverPath.isEmpty()) {
            java.io.File f = new java.io.File(b.coverPath);
            if (f.exists()) {
                android.graphics.Bitmap bmp = android.graphics.BitmapFactory.decodeFile(b.coverPath);
                if (bmp != null) {
                    ImageView iv = new ImageView(this);
                    iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    iv.setImageBitmap(bmp);
                    iv.setBackground(rounded(Theme.accentSoft(), dp(10), Theme.accentSoft()));
                    iv.setClipToOutline(true);
                    GradientDrawable g = new GradientDrawable();
                    g.setCornerRadius(dp(10));
                    iv.setBackground(g);
                    iv.setClipToOutline(true);
                    return iv;
                }
            }
        }
        TextView ph = new TextView(this);
        String t = b.displayTitle();
        ph.setText(t.isEmpty() ? "书" : t.substring(0, 1));
        ph.setTextColor(ACCENT);
        ph.setTextSize(sz(18));
        ph.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        ph.setGravity(Gravity.CENTER);
        ph.setBackground(rounded(Theme.accentSoft(), dp(10), Theme.accentSoft()));
        return ph;
    }

    /** 作品卡底部操作按钮（等宽、无阴影、无描边） */
    private void bookOp(LinearLayout parent, String label, int color, View.OnClickListener click) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(color);
        tv.setTextSize(sz(12));
        tv.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(0, dp(8), 0, dp(6));
        parent.addView(tv, new LinearLayout.LayoutParams(0, -2, 1f));
        tv.setOnClickListener(click);
    }

    /** 管理弹窗：改书名 / 改简介 / 换封面 / 导出 / 继续写 / 删除 */
    private void bookManageDialog(final int idx, final AppState.Book b) {
        String[] items = {"修改书名", "修改简介", "更换封面", "导出作品（TXT + 简介 + 封面）",
                "继续写这本", "拆书分析", "删除作品"};
        new Theme.DialogBuilder(this)
                .setTitle("《" + b.displayTitle() + "》")
                .setItems(items, (d, which) -> {
                    switch (which) {
                        case 0: editBookTitle(idx, b); break;
                        case 1: editBookIntro(idx, b); break;
                        case 2: pickBookCover(b); break;
                        case 3: exportBook(b); break;
                        case 4: openBook(b); break;
                        case 5: {
                            Intent bi = new Intent(this, AnalysisActivity.class);
                            bi.putExtra("kind", "book");
                            bi.putExtra("bookId", b.id);
                            startActivity(bi);
                        } break;
                        case 6: deleteBook(idx, b); break;
                    }
                })
                .setNegativeButton("关闭", null)
                .show();
    }

    private void editBookTitle(final int idx, final AppState.Book b) {
        final EditText et = new EditText(this);
        et.setSingleLine(true);
        et.setHint("书名");
        et.setText(b.displayTitle());
        et.setSelection(et.getText().length());
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(20), dp(4), dp(20), dp(0));
        wrap.addView(et, new LinearLayout.LayoutParams(-1, -2));
        TextView hint = new TextView(this);
        hint.setText("书名会显示在首页、账号页与导出文件里");
        hint.setTextColor(SUB);
        hint.setTextSize(sz(10.5f));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(-1, -2);
        hlp.topMargin = dp(6);
        wrap.addView(hint, hlp);

        new Theme.DialogBuilder(this)
                .setTitle("修改书名")
                .setView(wrap)
                .setPositiveButton("保存", (d, w) -> {
                    String t = et.getText().toString().trim();
                    if (t.isEmpty()) { Toast.makeText(this, "书名不能为空", Toast.LENGTH_SHORT).show(); return; }
                    if (t.length() > 40) { Toast.makeText(this, "书名最多 40 字", Toast.LENGTH_SHORT).show(); return; }
                    b.customTitle = t;
                    b.updatedAt = System.currentTimeMillis();
                    save();
                    AppLog.log(this, AppLog.SAVE, "修改书名：" + t);
                    Toast.makeText(this, "书名已保存", Toast.LENGTH_SHORT).show();
                    render();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void editBookIntro(final int idx, final AppState.Book b) {
        final EditText et = new EditText(this);
        et.setHint("一段话讲清这本书写什么（导出时会一并带出）");
        et.setText(b.intro);
        et.setMaxLines(8);
        et.setMinLines(4);
        et.setGravity(Gravity.TOP);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(20), dp(4), dp(20), dp(0));
        wrap.addView(et, new LinearLayout.LayoutParams(-1, -2));

        new Theme.DialogBuilder(this)
                .setTitle("修改简介")
                .setView(wrap)
                .setPositiveButton("保存", (d, w) -> {
                    b.intro = et.getText().toString().trim();
                    b.updatedAt = System.currentTimeMillis();
                    save();
                    AppLog.log(this, AppLog.SAVE, "更新简介（" + b.intro.length() + " 字）：" + b.displayTitle());
                    Toast.makeText(this, "简介已保存", Toast.LENGTH_SHORT).show();
                    render();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void pickBookCover(final AppState.Book b) {
        pendingCoverBookId = b.id;
        Intent it = new Intent(Intent.ACTION_GET_CONTENT);
        it.setType("image/*");
        try {
            startActivityForResult(Intent.createChooser(it, "选择封面"), REQUEST_PICK_COVER);
        } catch (Exception e) {
            Toast.makeText(this, "没有可用的图库应用", Toast.LENGTH_SHORT).show();
        }
    }

    /** 导出整部作品：目录里同时有 书名.txt（含简介与全部正文）、简介.txt、封面.jpg */
    private void exportBook(final AppState.Book b) {
        try {
            java.io.File dir = WorkShelf.export(this, b);
            String path = dir.getAbsolutePath();
            new Theme.DialogBuilder(this)
                    .setTitle("导出完成")
                    .setMessage("《" + b.displayTitle() + "》已导出到：\n" + path
                            + "\n\n包含：" + b.displayTitle() + ".txt（书名/作者/流派/简介/全部正文）、"
                            + "简介.txt、封面.jpg（有封面时）")
                    .setPositiveButton("复制路径", (d, w) -> {
                        android.content.ClipboardManager cm =
                                (android.content.ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("path", path));
                        Toast.makeText(this, "路径已复制", Toast.LENGTH_SHORT).show();
                    })
                    .setNegativeButton("知道了", null)
                    .show();
        } catch (Exception e) {
            AppLog.log(this, AppLog.SYS, "导出作品失败：" + e.getMessage());
            Toast.makeText(this, "导出失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    /** 封面存成 3:4 竖版 600x800，存进应用私有目录 */
    private void saveCoverFromUri(android.net.Uri uri, String bookId) {
        try {
            java.io.InputStream is = getContentResolver().openInputStream(uri);
            android.graphics.Bitmap src = android.graphics.BitmapFactory.decodeStream(is);
            if (is != null) is.close();
            if (src == null) { Toast.makeText(this, "无法读取该图片", Toast.LENGTH_SHORT).show(); return; }

            // 居中裁成 3:4
            int tw = src.getWidth(), th = (int) (src.getWidth() * 4f / 3f);
            if (th > src.getHeight()) { th = src.getHeight(); tw = (int) (src.getHeight() * 3f / 4f); }
            int x = (src.getWidth() - tw) / 2, y = (src.getHeight() - th) / 2;
            android.graphics.Bitmap crop = android.graphics.Bitmap.createBitmap(src, x, y, tw, th);
            android.graphics.Bitmap out = android.graphics.Bitmap.createScaledBitmap(crop, 600, 800, true);

            java.io.File dir = new java.io.File(getFilesDir(), "covers");
            if (!dir.exists()) dir.mkdirs();
            java.io.File f = new java.io.File(dir, "cover_" + bookId + "_" + System.currentTimeMillis() + ".jpg");
            java.io.FileOutputStream fos = new java.io.FileOutputStream(f);
            out.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, fos);
            fos.close();

            for (AppState.Book bb : state.books) {
                if (bb != null && bb.id.equals(bookId)) {
                    bb.coverPath = f.getAbsolutePath();
                    bb.updatedAt = System.currentTimeMillis();
                    break;
                }
            }
            save();
            AppLog.log(this, AppLog.SAVE, "设置作品封面：" + f.getAbsolutePath());
            Toast.makeText(this, "封面已更新", Toast.LENGTH_SHORT).show();
            render();
        } catch (Exception e) {
            AppLog.log(this, AppLog.SYS, "设置封面失败：" + e.getMessage());
            Toast.makeText(this, "设置封面失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void deleteBook(final int idx, final AppState.Book b) {
        AppLog.log(this, AppLog.SAVE, "删除作品：" + b.displayTitle());
        String removedId = b.id;
        AppState.Book[] nb = new AppState.Book[state.books.length - 1];
        int p = 0;
        for (int k = 0; k < state.books.length; k++) if (k != idx) nb[p++] = state.books[k];
        state.books = nb;
        if (state.currentBook == idx) state.currentBook = -1;
        else if (state.currentBook > idx) state.currentBook--;
        if (state.currentBook >= state.books.length) state.currentBook = -1;
        if (book != null && book.id.equals(removedId)) { book = null; view = "books"; inFlow = false; }
        save();
        render();
    }

    private void newBook() {
        AppState.Book b = new AppState.Book("book_" + System.currentTimeMillis());
        AppState.Book[] nb = new AppState.Book[state.books.length + 1];
        System.arraycopy(state.books, 0, nb, 0, state.books.length);
        nb[state.books.length] = b;
        state.books = nb;
        state.currentBook = state.books.length - 1;
        AppLog.log(this, AppLog.GEN, "新建一部作品");
        save();
        openBook(b);
    }

    private void openBook(AppState.Book b) {
        if (b == null) return;
        // 找到索引
        for (int i = 0; i < state.books.length; i++) {
            if (state.books[i] != null && b.id.equals(state.books[i].id)) { state.currentBook = i; break; }
        }
        book = b;
        view = "editor";
        inFlow = true;
        AppLog.log(this, AppLog.UI, "打开作品：" + b.displayTitle());
        render();
    }

    // ================= 编辑器（四步流程） =================
    private void renderEditor() {
        if (book == null) { goHome(); return; }
        headerTitle.setText(book.displayTitle());
        // 旧版本 stage 迁移：1大纲→4全书大纲，2细纲→6章节细纲，3成书→7成书
        if (book.stage == 1) book.stage = 4;
        else if (book.stage == 2) book.stage = 6;
        else if (book.stage == 3) book.stage = 7;
        else if (book.stage < 0) book.stage = 0;
        else if (book.stage > 7) book.stage = 7;
        String[] names = {"开题", "世界观", "人物库", "势力", "全书大纲", "分卷", "细纲", "成书"};
        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        hsv.setFillViewport(true);
        LinearLayout stepBar = new LinearLayout(this);
        stepBar.setOrientation(LinearLayout.HORIZONTAL);
        stepBar.setPadding(dp(16), dp(10), dp(16), dp(6));
        stepViews = new TextView[8];
        for (int i = 0; i < 8; i++) {
            final int idx = i;
            TextView tv = new TextView(this);
            tv.setText((i + 1) + " " + names[i]);
            tv.setTextSize(sz(13));
            tv.setGravity(Gravity.CENTER);
            tv.setPadding(dp(14), 0, dp(14), 0);
            tv.setMinHeight(dp(Theme.H_CHIP));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(Theme.H_CHIP));
            lp.leftMargin = i == 0 ? 0 : dp(8);
            stepBar.addView(tv, lp);
            stepViews[i] = tv;
            tv.setOnClickListener(v -> { if (idx <= book.stage || book.skipSteps) { book.stage = idx; save(); render(); } });
        }
        hsv.addView(stepBar);
        pageBox.addView(hsv);
        refreshSteps();

        // 工具行：跳过步骤开关 + 进入作品状态看板（世界观 / 人物 / 关系 / 情节现状，AI 随章节更新梳理）
        LinearLayout toolRow = new LinearLayout(this);
        toolRow.setOrientation(LinearLayout.HORIZONTAL);
        toolRow.setGravity(Gravity.CENTER_VERTICAL);
        toolRow.setPadding(dp(16), dp(6), dp(16), dp(4));
        TextView skipEntry = new TextView(this);
        skipEntry.setText(book.skipSteps ? "🔓 跳过步骤：开" : "🔒 跳过步骤：关");
        skipEntry.setTextColor(book.skipSteps ? ACCENT : SUB);
        skipEntry.setTextSize(sz(12));
        skipEntry.setPadding(dp(10), dp(6), dp(10), dp(6));
        skipEntry.setBackground(Theme.glassSoft(this, Theme.R_SM));
        toolRow.addView(skipEntry);
        skipEntry.setOnClickListener(v -> {
            book.skipSteps = !book.skipSteps;
            save();
            render();
        });
        TextView boardEntry = new TextView(this);
        boardEntry.setText("📊 作品看板");
        boardEntry.setTextColor(ACCENT);
        boardEntry.setTextSize(sz(12));
        boardEntry.setPadding(dp(10), dp(6), dp(10), dp(6));
        boardEntry.setBackground(Theme.glassSoft(this, Theme.R_SM));
        LinearLayout.LayoutParams belp = new LinearLayout.LayoutParams(-2, -2);
        belp.leftMargin = dp(8);
        toolRow.addView(boardEntry, belp);
        boardEntry.setOnClickListener(v -> {
            AppLog.log(this, AppLog.UI, "编辑器内进入作品状态看板：" + book.displayTitle());
            Intent bi = new Intent(this, AnalysisActivity.class);
            bi.putExtra("kind", "book");
            bi.putExtra("bookId", book.id);
            startActivity(bi);
        });
        pageBox.addView(toolRow);

        // 内容区
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, 0, 1f);
        pageBox.addView(content, clp);

        if (book.stage == 0) renderKaiti(content);
        else if (book.stage == 1) renderWorld(content);
        else if (book.stage == 2) renderChars(content);
        else if (book.stage == 3) renderFactions(content);
        else if (book.stage == 4) renderDagang(content);
        else if (book.stage == 5) renderVolumes(content);
        else if (book.stage == 6) renderXigang(content);
        else renderChengshu(content);

        buildBottomBar();
    }

    private void buildBottomBar() {
        // 旧栏可能挂在 stage 上，按真实父容器移除，避免重复渲染时叠出两条
        if (bottomBar != null && bottomBar.getParent() instanceof android.view.ViewGroup) {
            ((android.view.ViewGroup) bottomBar.getParent()).removeView(bottomBar);
        }
        bottomBar = Theme.floatingBar(this, true);
        btnPrev = Theme.btnGhost(this, "← 上一步");
        btnNext = Theme.btnAccent(this, "下一步 →");
        btnPrev.setOnClickListener(v -> { if (book.stage > 0) { book.stage--; save(); render(); } });
        btnNext.setOnClickListener(v -> {
            if (book.stage < 7) { book.stage++; save(); render(); }
            else { save(); Toast.makeText(this, "进度已保存", Toast.LENGTH_SHORT).show(); }
        });
        bottomBar.addView(btnPrev, new LinearLayout.LayoutParams(0, Theme.dpH(this, Theme.H_BTN), 1f));
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(0, Theme.dpH(this, Theme.H_BTN), 1f);
        nlp.leftMargin = dp(12);
        bottomBar.addView(btnNext, nlp);
        int barH = Theme.dpH(this, Theme.H_BTN) + dp(24);
        if (bottomBar.getParent() instanceof android.view.ViewGroup)
            ((android.view.ViewGroup) bottomBar.getParent()).removeView(bottomBar);
        if (stage != null) {
            android.widget.FrameLayout.LayoutParams blp = new android.widget.FrameLayout.LayoutParams(-1, -2);
            blp.gravity = Gravity.BOTTOM;
            // 浮动玻璃胶囊：四周留出外边距，两侧与底部都能看见页面底色
            blp.leftMargin = dp(12);
            blp.rightMargin = dp(12);
            blp.bottomMargin = dp(10);
            stage.addView(bottomBar, blp);
            // 内容底部留出栏体高度，列表最后一项能滚到栏体上方；clipToPadding=false 让内容在滚动时从栏下穿过
            insetScrolls(pageBox, barH);
            bottomBar.bringToFront();
            // 栏后的真实内容做模糊采样，亚克力才成立
            Theme.setBarSource(bottomBar, pageBox);
        } else {
            root.addView(bottomBar);
        }
        refreshSteps();
    }

    /** 给页内所有滚动容器补底部内边距，使内容能滚到浮层栏上方，同时保留从栏下穿过的绘制 */
    private void insetScrolls(android.view.View v, int inset) {
        if (v == null) return;
        if (v instanceof android.widget.ScrollView) {
            android.widget.ScrollView sv = (android.widget.ScrollView) v;
            sv.setClipToPadding(false);
            sv.setPadding(sv.getPaddingLeft(), sv.getPaddingTop(), sv.getPaddingRight(), inset);
        } else if (v instanceof android.widget.HorizontalScrollView) {
            android.widget.HorizontalScrollView hv = (android.widget.HorizontalScrollView) v;
            hv.setClipToPadding(false);
            hv.setPadding(hv.getPaddingLeft(), hv.getPaddingTop(), hv.getPaddingRight(), inset);
        }
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) insetScrolls(g.getChildAt(i), inset);
        }
    }

    private void refreshSteps() {
        if (stepViews == null || book == null) return;
        for (int i = 0; i < 8; i++) {
            TextView tv = stepViews[i];
            if (tv == null) continue;
            if (i == book.stage) { tv.setTextColor(DARK); tv.setBackground(rounded(ACCENT, Theme.R_LG, ACCENT)); }
            else if (i < book.stage) { tv.setTextColor(TEXT); tv.setBackground(Theme.glassSoft(this, Theme.R_LG)); }
            else { tv.setTextColor(SUB); tv.setBackground(Theme.glass(this, Theme.R_LG)); }
        }
        if (btnPrev != null) btnPrev.setVisibility(book.stage == 0 ? View.INVISIBLE : View.VISIBLE);
        if (btnNext != null) btnNext.setText(book.stage == 7 ? "保存进度" : "下一步 →");
    }

    private void bodyAdd(View v) {
        pageBox.addView(v);
    }

    // ---------- 世界观设定（步骤 2） ----------
    private void renderWorld(LinearLayout box) {
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(16), dp(6), dp(16), dp(16));
        sv.addView(inner);
        box.addView(sv);

        TextView hint = new TextView(this);
        hint.setText("世界观是全书底层规则：AI 后续生成大纲、细纲、正文都会强制绑定这里的设定，不会吃设定。所有文字可点击编辑，失焦自动保存。");
        hint.setTextColor(SUB);
        hint.setTextSize(sz(12));
        hint.setLineSpacing(dp(4), 1f);
        LinearLayout.LayoutParams hlp2 = new LinearLayout.LayoutParams(-1, -2);
        hlp2.topMargin = dp(8);
        hlp2.bottomMargin = dp(2);
        inner.addView(hint, hlp2);

        Button aiFill = new Button(this);
        aiFill.setText(worldBusy ? "AI 补全世界观中…" : "🤖 AI 补全世界观（基于创意自动填充）");
        aiFill.setTextColor(DARK);
        aiFill.setTextSize(sz(14));
        aiFill.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        aiFill.setBackground(rounded(ACCENT, Theme.R_MD, ACCENT));
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(-1, -2);
        alp.topMargin = dp(12);
        inner.addView(aiFill, alp);
        aiFill.setEnabled(!worldBusy);
        aiFill.setOnClickListener(v -> generateWorldByAi(aiFill));

        inner.addView(sectionTitle("① 世界概况（时代背景 / 世界格局 / 社会制度）"));
        inner.addView(editableMulti(book.worldOverview, "古代/近现代/末世/星际…；天下大势；阶层与普通人生存状态", v -> book.worldOverview = v));
        inner.addView(sectionTitle("② 力量 / 特殊体系（境界上限 / 限制 / 获取途径，防破格）"));
        inner.addView(editableMulti(book.worldPower, "修仙境界划分、每境上限、突破条件；系统规则与限制；灵异规则与克制手段", v -> book.worldPower = v));
        inner.addView(sectionTitle("③ 地理地点库（地点 / 环境 / 风俗 / 势力 / 秘密）"));
        inner.addView(editableMulti(book.worldPlaces, "逐条写地点档案，写正文选场景时直接套用", v -> book.worldPlaces = v));
        inner.addView(sectionTitle("④ 世界规则与红线禁忌（铁则 / 剧情红线 / 历史大事件）"));
        inner.addView(editableMulti(book.worldRules, "绝对不能违背的客观规则；不能出现的剧情与结局", v -> book.worldRules = v));
        inner.addView(sectionTitle("⑤ 物产 & 民俗（货币 / 珍稀资源 / 节日 / 信物）"));
        inner.addView(editableMulti(book.worldLore, "货币体系、珍稀资源、节日习俗、特殊信物", v -> book.worldLore = v));
    }

    /** AI 补全世界观：携带创意与开题信息，按五个模块输出 */
    private void generateWorldByAi(final Button btn) {
        if (worldBusy) return;
        if (!AppState.get().settings.thirdPartyReady()) {
            Toast.makeText(this, "未配置第三方 AI，请先在「AI 设置」填入 API Key 与模型", Toast.LENGTH_LONG).show();
            return;
        }
        final AppState.Idea idea = book.ideas != null && book.ideaIdx >= 0 && book.ideaIdx < book.ideas.length
                ? book.ideas[book.ideaIdx] : new AppState.Idea("自定义", "《无名之作》", "", "主角", "金手指", "卖点", "钩子");
        String meta = book.projectMeta == null || book.projectMeta.isEmpty() ? "（未填）" : book.projectMeta;
        AppLog.log(this, AppLog.UI, "请求 AI 补全世界观（创意《" + idea.title + "》）");
        worldBusy = true;
        if (btn != null) { btn.setEnabled(false); btn.setText("AI 补全世界观中…"); }
        render();
        final String user = "请为这部小说补全世界观设定，严格贴合以下创意与项目信息，输出按五个模块分段：\n"
                + "【创意】书名=" + idea.title + "\n核心=" + idea.core + "\n主角=" + idea.mc
                + "\n金手指=" + idea.jin + "\n卖点=" + idea.sell + "\n开篇钩子=" + idea.hook
                + "\n【项目信息】" + meta
                + "\n输出格式：\n①世界概况：\n②力量/特殊体系：\n③地理地点库：\n④世界规则与红线禁忌：\n⑤物产民俗：\n要求具体、成体系、有上限有代价，避免空话。";
        AiService.chat(this, user, new AiService.Callback() {
            @Override public void onResult(String content) {
                worldBusy = false;
                String t = content == null ? "" : content.trim();
                if (!t.isEmpty()) {
                    book.worldOverview = sect(t, "①", "②");
                    book.worldPower = sect(t, "②", "③");
                    book.worldPlaces = sect(t, "③", "④");
                    book.worldRules = sect(t, "④", "⑤");
                    book.worldLore = sect(t, "⑤", null);
                    AppLog.log(MainActivity.this, AppLog.AI_RES, "AI 世界观已补全");
                }
                save();
                render();
            }
            @Override public void onError(String msg) {
                worldBusy = false;
                AppLog.log(MainActivity.this, AppLog.AI_ERR, "AI 世界观补全失败：" + msg);
                Toast.makeText(MainActivity.this, "AI 补全世界观失败：" + msg, Toast.LENGTH_LONG).show();
                render();
            }
        });
    }

    /** 从 AI 输出里截取「标记A」到「标记B」之间的段落 */
    private String sect(String full, String markA, String markB) {
        if (full == null || full.isEmpty()) return "";
        int i = full.indexOf(markA);
        int j = markB == null ? full.length() : full.indexOf(markB, i < 0 ? 0 : i + markA.length());
        if (i < 0) return markB == null ? full : "";
        int s = i + markA.length();
        if (j < 0 || j < s) j = full.length();
        return full.substring(s, j).trim();
    }

    // ---------- 人物库（步骤 3） ----------
    private void renderChars(LinearLayout box) {
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(16), dp(6), dp(16), dp(16));
        sv.addView(inner);
        box.addView(sv);

        if (charEditIdx >= 0) { renderCharForm(inner); return; }

        TextView hint = new TextView(this);
        hint.setText("人物档案是全书人设基准：细纲、成书调用 AI 时自动带入出场人物完整档案，人设不崩。共 " + book.characters.length + " 人。");
        hint.setTextColor(SUB);
        hint.setTextSize(sz(12));
        inner.addView(hint);

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams brp = new LinearLayout.LayoutParams(-1, -2);
        brp.topMargin = dp(12);
        inner.addView(btnRow, brp);
        Button aiGen = new Button(this);
        aiGen.setText(charBusy ? "AI 生成中…" : "🤖 AI 生成人物");
        aiGen.setTextColor(DARK);
        aiGen.setTextSize(sz(13));
        aiGen.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        aiGen.setBackground(rounded(ACCENT, Theme.R_MD, ACCENT));
        aiGen.setEnabled(!charBusy);
        aiGen.setOnClickListener(v -> generateCharsByAi(aiGen));
        btnRow.addView(aiGen, new LinearLayout.LayoutParams(0, -2, 1f));
        Button addChar = new Button(this);
        addChar.setText("＋ 新增人物");
        addChar.setTextColor(TEXT);
        addChar.setTextSize(sz(13));
        addChar.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        addChar.setBackground(rounded(CARD, Theme.R_MD, LINE));
        LinearLayout.LayoutParams acp = new LinearLayout.LayoutParams(0, -2, 1f);
        acp.leftMargin = dp(10);
        btnRow.addView(addChar, acp);
        addChar.setOnClickListener(v -> { charEditIdx = book.characters.length; save(); render(); });

        if (book.characters == null || book.characters.length == 0) {
            inner.addView(small("还没有人物档案。点「AI 生成人物」或「新增人物」开始建立人物库。", SUB));
        } else {
            for (int i = 0; i < book.characters.length; i++) {
                final int ci = i;
                final AppState.Character c = book.characters[ci];
                if (c == null) continue;
                LinearLayout card = new LinearLayout(this);
                card.setOrientation(LinearLayout.VERTICAL);
                card.setPadding(dp(14), dp(12), dp(14), dp(12));
                card.setBackground(rounded(CARD, dp(Theme.R_MD), LINE));
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, -2);
                clp.topMargin = dp(12);
                inner.addView(card, clp);

                TextView nm = new TextView(this);
                nm.setText(c.summary());
                nm.setTextColor(TEXT);
                nm.setTextSize(sz(15));
                nm.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
                card.addView(nm);
                if (!c.arc.isEmpty()) card.addView(small("弧光：" + c.arc, SUB));
                if (!c.good.isEmpty()) card.addView(small("优点：" + c.good, SUB));
                if (!c.bad.isEmpty()) card.addView(small("缺点：" + c.bad, SUB));
                if (!c.longGoal.isEmpty()) card.addView(small("终极目标：" + c.longGoal, SUB));
                if (!c.note.isEmpty()) card.addView(small("备注：" + c.note, 0xFFAEB9C7));

                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rlp2 = new LinearLayout.LayoutParams(-1, -2);
                rlp2.topMargin = dp(8);
                card.addView(row, rlp2);
                Button editB = new Button(this);
                editB.setText("编辑");
                editB.setTextColor(ACCENT);
                editB.setTextSize(sz(12));
                editB.setBackground(rounded(CARD, Theme.R_SM, LINE));
                row.addView(editB, new LinearLayout.LayoutParams(0, -2, 1f));
                editB.setOnClickListener(v -> { charEditIdx = ci; save(); render(); });
                Button delB = new Button(this);
                delB.setText("删除");
                delB.setTextColor(0xFFFF6B6B);
                delB.setTextSize(sz(12));
                delB.setBackground(rounded(CARD, Theme.R_SM, LINE));
                LinearLayout.LayoutParams dblp = new LinearLayout.LayoutParams(0, -2, 1f);
                dblp.leftMargin = dp(8);
                row.addView(delB, dblp);
                delB.setOnClickListener(v -> removeChar(ci));
            }
        }

        // 人物关系图谱（表格模式）
        inner.addView(sectionTitle("🔗 人物关系图谱（表格模式，AI 生成正文自动绑定）"));
        Button addRel = new Button(this);
        addRel.setText("＋ 新增人物关系");
        addRel.setTextColor(TEXT);
        addRel.setTextSize(sz(13));
        addRel.setBackground(rounded(CARD, Theme.R_MD, LINE));
        LinearLayout.LayoutParams arp = new LinearLayout.LayoutParams(-1, -2);
        arp.topMargin = dp(8);
        inner.addView(addRel, arp);
        final EditText[] relBox = new EditText[3];
        addRel.setOnClickListener(v -> {
            if (relBox[0] == null) {
                LinearLayout relForm = new LinearLayout(this);
                relForm.setOrientation(LinearLayout.VERTICAL);
                relForm.setPadding(dp(12), dp(10), dp(12), dp(10));
                relForm.setBackground(rounded(0xFF1E2734, dp(8), 0xFF3A4757));
                LinearLayout.LayoutParams rfp = new LinearLayout.LayoutParams(-1, -2);
                rfp.topMargin = dp(8);
                inner.addView(relForm, rfp);
                relBox[0] = relFormInput("人物A（如：沈渡）", relForm);
                relBox[1] = relFormInput("人物B（如：掌柜）", relForm);
                relBox[2] = relFormInput("关系·细节（如：师徒 / 仇敌 / 上下级）", relForm);
                Button ok = new Button(this);
                ok.setText("✓ 保存关系");
                ok.setTextColor(DARK);
                ok.setTextSize(sz(13));
                ok.setBackground(rounded(ACCENT, Theme.R_MD, ACCENT));
                LinearLayout.LayoutParams okp = new LinearLayout.LayoutParams(-1, -2);
                okp.topMargin = dp(8);
                relForm.addView(ok, okp);
                ok.setOnClickListener(w -> {
                    String a = relBox[0].getText().toString().trim();
                    String b = relBox[1].getText().toString().trim();
                    String d = relBox[2].getText().toString().trim();
                    if (a.isEmpty() || b.isEmpty()) { Toast.makeText(this, "人物 A 与 B 不能为空", Toast.LENGTH_SHORT).show(); return; }
                    AppState.CharRel r = new AppState.CharRel();
                    r.a = a; r.b = b;
                    int sep = d.indexOf('/');
                    r.rel = sep > 0 ? d.substring(0, sep).trim() : d;
                    r.detail = sep > 0 ? d.substring(sep + 1).trim() : "";
                    addCharRel(r);
                    save();
                    render();
                });
            }
        });
        if (book.charRels != null && book.charRels.length > 0) {
            for (int i = 0; i < book.charRels.length; i++) {
                final AppState.CharRel r = book.charRels[i];
                if (r == null) continue;
                LinearLayout card = new LinearLayout(this);
                card.setOrientation(LinearLayout.HORIZONTAL);
                card.setGravity(Gravity.CENTER_VERTICAL);
                card.setPadding(dp(12), dp(8), dp(12), dp(8));
                card.setBackground(rounded(CARD, Theme.R_MD, LINE));
                LinearLayout.LayoutParams rlp3 = new LinearLayout.LayoutParams(-1, -2);
                rlp3.topMargin = dp(6);
                inner.addView(card, rlp3);
                TextView tv = new TextView(this);
                tv.setText(r.a + " ↔ " + r.b + " · " + (r.rel.isEmpty() ? "？" : r.rel));
                tv.setTextColor(TEXT);
                tv.setTextSize(sz(13));
                card.addView(tv, new LinearLayout.LayoutParams(0, -2, 1f));
                if (!r.detail.isEmpty()) card.addView(small(" " + r.detail, SUB));
                TextView delRel = new TextView(this);
                delRel.setText("✕");
                delRel.setTextColor(0xFFFF6B6B);
                delRel.setTextSize(sz(15));
                delRel.setPadding(dp(8), dp(2), dp(4), dp(2));
                card.addView(delRel);
                final int fi = i;
                delRel.setOnClickListener(v -> { removeCharRel(fi); });
            }
        } else {
            inner.addView(small("暂无人物关系。写下人物间的关系，AI 写正文会严格遵守。", SUB));
        }
    }

    private EditText relFormInput(String hint, LinearLayout parent) {
        EditText et = new EditText(this);
        et.setHint(hint);
        et.setHintTextColor(0xFF6B7482);
        et.setTextColor(TEXT);
        et.setTextSize(sz(13));
        et.setSingleLine(true);
        et.setPadding(dp(8), dp(4), dp(8), dp(4));
        et.setBackground(rounded(0xFF1E2734, dp(6), 0xFF3A4757));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(6);
        parent.addView(et, lp);
        return et;
    }

    private void removeChar(int i) {
        if (book.characters == null || i < 0 || i >= book.characters.length) return;
        java.util.ArrayList<AppState.Character> list = new java.util.ArrayList<>();
        for (AppState.Character c : book.characters) if (c != null) list.add(c);
        list.remove(i);
        book.characters = list.toArray(new AppState.Character[0]);
        save();
        render();
    }

    private void addCharRel(AppState.CharRel r) {
        java.util.ArrayList<AppState.CharRel> list = new java.util.ArrayList<>();
        if (book.charRels != null) for (AppState.CharRel x : book.charRels) if (x != null) list.add(x);
        list.add(r);
        book.charRels = list.toArray(new AppState.CharRel[0]);
    }

    private void removeCharRel(int i) {
        java.util.ArrayList<AppState.CharRel> list = new java.util.ArrayList<>();
        if (book.charRels != null) for (AppState.CharRel x : book.charRels) if (x != null) list.add(x);
        if (i >= 0 && i < list.size()) list.remove(i);
        book.charRels = list.toArray(new AppState.CharRel[0]);
        save();
        render();
    }

    /** 人物编辑 / 新增表单 */
    private void renderCharForm(LinearLayout inner) {
        final boolean isNew = charEditIdx >= book.characters.length;
        final AppState.Character c = isNew ? new AppState.Character() : book.characters[charEditIdx];
        TextView title = new TextView(this);
        title.setText(isNew ? "＋ 新增人物档案" : "✎ 编辑人物：" + c.name);
        title.setTextColor(TEXT);
        title.setTextSize(sz(16));
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        inner.addView(title);

        final AppState.Character target = c;
        inner.addView(sectionTitle("基础标识"));
        inner.addView(editable(target.name, "姓名", v -> target.name = v));
        inner.addView(editable(target.alias, "别称 / 绰号", v -> target.alias = v));
        inner.addView(editable(target.gender + " / " + target.age, "性别 / 年龄", v -> { String[] p = v.split("/"); target.gender = p.length > 0 ? p[0].trim() : v; target.age = p.length > 1 ? p[1].trim() : ""; }));
        inner.addView(editable(target.race, "种族（关联种族/物种设定）", v -> target.race = v));
        inner.addView(editable(target.identity, "身份 · 阵营（所属势力 / 社会身份）", v -> target.identity = v));
        inner.addView(sectionTitle("外在"));
        inner.addView(editable(target.look, "外貌长相 / 穿着习惯 / 标志性动作 / 口头禅", v -> target.look = v));
        inner.addView(sectionTitle("内在"));
        inner.addView(editable(target.good, "性格优点", v -> target.good = v));
        inner.addView(editable(target.bad, "性格缺点 / 弱点", v -> target.bad = v));
        inner.addView(editable(target.obsession, "执念 / 恐惧", v -> target.obsession = v));
        inner.addView(sectionTitle("能力"));
        inner.addView(editable(target.power, "修为 / 战力 / 能力上限", v -> target.power = v));
        inner.addView(editable(target.skills, "特殊技能 / 武器道具 / 金手指", v -> target.skills = v));
        inner.addView(sectionTitle("经历与目标"));
        inner.addView(editableMulti(target.past, "过往重大经历（造成现在性格的原因）", v -> target.past = v));
        inner.addView(editable(target.shortGoal, "短期目标（本卷要干什么）", v -> target.shortGoal = v));
        inner.addView(editable(target.longGoal, "长期终极目标（全书想要什么）", v -> target.longGoal = v));
        inner.addView(sectionTitle("弧光与伏笔"));
        inner.addView(editable(target.arc, "人物弧光：前期状态 → 中期变化 → 结局走向", v -> target.arc = v));
        inner.addView(editable(target.foreshadow, "埋在这个角色身上的伏笔", v -> target.foreshadow = v));
        inner.addView(editableMulti(target.note, "备注（自由补充）", v -> target.note = v));

        Button saveB = new Button(this);
        saveB.setText(isNew ? "✓ 保存人物" : "✓ 保存修改");
        saveB.setTextColor(DARK);
        saveB.setTextSize(sz(14));
        saveB.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        saveB.setBackground(rounded(ACCENT, Theme.R_MD, ACCENT));
        LinearLayout.LayoutParams sbp = new LinearLayout.LayoutParams(-1, -2);
        sbp.topMargin = dp(14);
        inner.addView(saveB, sbp);
        saveB.setOnClickListener(v -> {
            if (target.name.trim().isEmpty()) { Toast.makeText(this, "姓名不能为空", Toast.LENGTH_SHORT).show(); return; }
            if (isNew) {
                java.util.ArrayList<AppState.Character> list = new java.util.ArrayList<>();
                if (book.characters != null) for (AppState.Character x : book.characters) if (x != null) list.add(x);
                list.add(target);
                book.characters = list.toArray(new AppState.Character[0]);
            }
            charEditIdx = -1;
            save();
            render();
        });
        Button backB = new Button(this);
        backB.setText("← 返回人物列表");
        backB.setTextColor(TEXT);
        backB.setTextSize(sz(13));
        backB.setBackground(rounded(CARD, Theme.R_MD, LINE));
        LinearLayout.LayoutParams bbp = new LinearLayout.LayoutParams(-1, -2);
        bbp.topMargin = dp(8);
        inner.addView(backB, bbp);
        backB.setOnClickListener(v -> { charEditIdx = -1; save(); render(); });
    }

    /** AI 批量生成人物：解析「姓名｜身份｜性格｜能力｜目标」行 */
    private void generateCharsByAi(final Button btn) {
        if (charBusy) return;
        if (!AppState.get().settings.thirdPartyReady()) {
            Toast.makeText(this, "未配置第三方 AI，请先在「AI 设置」填入 API Key 与模型", Toast.LENGTH_LONG).show();
            return;
        }
        AppLog.log(this, AppLog.UI, "请求 AI 批量生成人物档案");
        charBusy = true;
        if (btn != null) { btn.setEnabled(false); btn.setText("AI 生成中…"); }
        render();
        String ctx = "世界观：" + book.worldOverview + "\n力量体系：" + book.worldPower + "\n红线：" + book.worldRules;
        final String user = "根据以下世界观，为这部小说批量生成 6-10 个核心人物档案（主角+配角+反派），每人一行，格式：\n"
                + "姓名｜身份阵营｜外貌性格｜能力金手指｜目标（短期/长期）｜人物弧光｜备注\n"
                + "要求：人物立体、有弱点有执念、和世界观设定不冲突。\n【世界观】" + ctx;
        AiService.chat(this, user, new AiService.Callback() {
            @Override public void onResult(String content) {
                charBusy = false;
                if (content != null) {
                    java.util.ArrayList<AppState.Character> list = new java.util.ArrayList<>();
                    if (book.characters != null) for (AppState.Character x : book.characters) if (x != null) list.add(x);
                    for (String line : content.split("\n")) {
                        String t = line.trim();
                        if (t.isEmpty() || t.startsWith("姓名") || t.startsWith("格式")) continue;
                        String[] p = t.split("[｜|]");
                        if (p.length < 2) continue;
                        AppState.Character c = new AppState.Character();
                        c.name = p[0].trim();
                        c.identity = p.length > 1 ? p[1].trim() : "";
                        c.look = p.length > 2 ? p[2].trim() : "";
                        c.power = p.length > 3 ? p[3].trim() : "";
                        c.longGoal = p.length > 4 ? p[4].trim() : "";
                        c.arc = p.length > 5 ? p[5].trim() : "";
                        c.note = p.length > 6 ? p[6].trim() : "";
                        if (c.name.isEmpty()) continue;
                        list.add(c);
                    }
                    book.characters = list.toArray(new AppState.Character[0]);
                    AppLog.log(MainActivity.this, AppLog.AI_RES, "AI 人物已生成：" + book.characters.length + " 人");
                }
                save();
                render();
            }
            @Override public void onError(String msg) {
                charBusy = false;
                AppLog.log(MainActivity.this, AppLog.AI_ERR, "AI 人物生成失败：" + msg);
                Toast.makeText(MainActivity.this, "AI 生成人物失败：" + msg, Toast.LENGTH_LONG).show();
                render();
            }
        });
    }

    // ---------- 势力 / 关系图谱（步骤 4） ----------
    private void renderFactions(LinearLayout box) {
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(16), dp(6), dp(16), dp(16));
        sv.addView(inner);
        box.addView(sv);

        if (factionEditIdx >= 0) { renderFactionForm(inner); return; }

        TextView hint = new TextView(this);
        hint.setText("势力档案 + 势力关系：宗门、家族、衙门、鬼怪组织…AI 生成分卷与正文会自动绑定势力立场，不会写错阵营。共 " + book.factions.length + " 个势力。");
        hint.setTextColor(SUB);
        hint.setTextSize(sz(12));
        inner.addView(hint);

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams brp = new LinearLayout.LayoutParams(-1, -2);
        brp.topMargin = dp(12);
        inner.addView(btnRow, brp);
        Button aiGen = new Button(this);
        aiGen.setText(factionBusy ? "AI 生成中…" : "🤖 AI 生成势力");
        aiGen.setTextColor(DARK);
        aiGen.setTextSize(sz(13));
        aiGen.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        aiGen.setBackground(rounded(ACCENT, Theme.R_MD, ACCENT));
        aiGen.setEnabled(!factionBusy);
        aiGen.setOnClickListener(v -> generateFactionsByAi(aiGen));
        btnRow.addView(aiGen, new LinearLayout.LayoutParams(0, -2, 1f));
        Button addF = new Button(this);
        addF.setText("＋ 新增势力");
        addF.setTextColor(TEXT);
        addF.setTextSize(sz(13));
        addF.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        addF.setBackground(rounded(CARD, Theme.R_MD, LINE));
        LinearLayout.LayoutParams afp = new LinearLayout.LayoutParams(0, -2, 1f);
        afp.leftMargin = dp(10);
        btnRow.addView(addF, afp);
        addF.setOnClickListener(v -> { factionEditIdx = book.factions.length; save(); render(); });

        if (book.factions != null) for (int i = 0; i < book.factions.length; i++) {
            final int fi = i;
            final AppState.Faction f = book.factions[fi];
            if (f == null) continue;
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(14), dp(12), dp(14), dp(12));
            card.setBackground(rounded(CARD, dp(Theme.R_MD), LINE));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, -2);
            clp.topMargin = dp(12);
            inner.addView(card, clp);
            TextView nm = new TextView(this);
            nm.setText(f.name + (f.alias.isEmpty() ? "" : "（" + f.alias + "）") + (f.stance.isEmpty() ? "" : " · " + f.stance));
            nm.setTextColor(TEXT);
            nm.setTextSize(sz(15));
            nm.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            card.addView(nm);
            if (!f.aim.isEmpty()) card.addView(small("宗旨：" + f.aim, SUB));
            if (!f.base.isEmpty()) card.addView(small("据点：" + f.base, SUB));
            if (!f.allies.isEmpty()) card.addView(small("盟友：" + f.allies, 0xFFAEB9C7));
            if (!f.enemies.isEmpty()) card.addView(small("敌对：" + f.enemies, 0xFFAEB9C7));
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rlp2 = new LinearLayout.LayoutParams(-1, -2);
            rlp2.topMargin = dp(8);
            card.addView(row, rlp2);
            Button editB = new Button(this);
            editB.setText("编辑");
            editB.setTextColor(ACCENT);
            editB.setTextSize(sz(12));
            editB.setBackground(rounded(CARD, Theme.R_SM, LINE));
            row.addView(editB, new LinearLayout.LayoutParams(0, -2, 1f));
            editB.setOnClickListener(v -> { factionEditIdx = fi; save(); render(); });
            Button delB = new Button(this);
            delB.setText("删除");
            delB.setTextColor(0xFFFF6B6B);
            delB.setTextSize(sz(12));
            delB.setBackground(rounded(CARD, Theme.R_SM, LINE));
            LinearLayout.LayoutParams dblp = new LinearLayout.LayoutParams(0, -2, 1f);
            dblp.leftMargin = dp(8);
            row.addView(delB, dblp);
            delB.setOnClickListener(v -> removeFaction(fi));
        }

        // 势力关系（表格模式）
        inner.addView(sectionTitle("🔗 势力关系图谱（表格模式）"));
        if (book.factionRels != null && book.factionRels.length > 0) {
            for (int i = 0; i < book.factionRels.length; i++) {
                final AppState.FactionRel r = book.factionRels[i];
                if (r == null) continue;
                LinearLayout card = new LinearLayout(this);
                card.setOrientation(LinearLayout.HORIZONTAL);
                card.setGravity(Gravity.CENTER_VERTICAL);
                card.setPadding(dp(12), dp(8), dp(12), dp(8));
                card.setBackground(rounded(CARD, Theme.R_MD, LINE));
                LinearLayout.LayoutParams rlp3 = new LinearLayout.LayoutParams(-1, -2);
                rlp3.topMargin = dp(6);
                inner.addView(card, rlp3);
                TextView tv = new TextView(this);
                tv.setText(r.a + " ↔ " + r.b + " · " + (r.rel.isEmpty() ? "？" : r.rel));
                tv.setTextColor(TEXT);
                tv.setTextSize(sz(13));
                card.addView(tv, new LinearLayout.LayoutParams(0, -2, 1f));
                TextView delRel = new TextView(this);
                delRel.setText("✕");
                delRel.setTextColor(0xFFFF6B6B);
                delRel.setTextSize(sz(15));
                delRel.setPadding(dp(8), dp(2), dp(4), dp(2));
                card.addView(delRel);
                final int fi = i;
                delRel.setOnClickListener(v -> removeFactionRel(fi));
            }
        } else {
            inner.addView(small("暂无势力关系。", SUB));
        }
        Button addRel = new Button(this);
        addRel.setText("＋ 新增势力关系");
        addRel.setTextColor(TEXT);
        addRel.setTextSize(sz(13));
        addRel.setBackground(rounded(CARD, Theme.R_MD, LINE));
        LinearLayout.LayoutParams arp = new LinearLayout.LayoutParams(-1, -2);
        arp.topMargin = dp(8);
        inner.addView(addRel, arp);
        final EditText[] relBox = new EditText[3];
        addRel.setOnClickListener(v -> {
            if (relBox[0] == null) {
                LinearLayout relForm = new LinearLayout(this);
                relForm.setOrientation(LinearLayout.VERTICAL);
                relForm.setPadding(dp(12), dp(10), dp(12), dp(10));
                relForm.setBackground(rounded(0xFF1E2734, dp(8), 0xFF3A4757));
                LinearLayout.LayoutParams rfp = new LinearLayout.LayoutParams(-1, -2);
                rfp.topMargin = dp(8);
                inner.addView(relForm, rfp);
                relBox[0] = relFormInput("势力A（如：永安殡葬铺）", relForm);
                relBox[1] = relFormInput("势力B（如：衙门）", relForm);
                relBox[2] = relFormInput("关系·细节（如：敌对 / 结盟 / 表面合作暗中算计）", relForm);
                Button ok = new Button(this);
                ok.setText("✓ 保存关系");
                ok.setTextColor(DARK);
                ok.setTextSize(sz(13));
                ok.setBackground(rounded(ACCENT, Theme.R_MD, ACCENT));
                LinearLayout.LayoutParams okp = new LinearLayout.LayoutParams(-1, -2);
                okp.topMargin = dp(8);
                relForm.addView(ok, okp);
                ok.setOnClickListener(w -> {
                    String a = relBox[0].getText().toString().trim();
                    String b = relBox[1].getText().toString().trim();
                    String d = relBox[2].getText().toString().trim();
                    if (a.isEmpty() || b.isEmpty()) { Toast.makeText(this, "势力 A 与 B 不能为空", Toast.LENGTH_SHORT).show(); return; }
                    AppState.FactionRel r = new AppState.FactionRel();
                    r.a = a; r.b = b;
                    int sep = d.indexOf('/');
                    r.rel = sep > 0 ? d.substring(0, sep).trim() : d;
                    r.detail = sep > 0 ? d.substring(sep + 1).trim() : "";
                    addFactionRel(r);
                    save();
                    render();
                });
            }
        });
    }

    private void removeFaction(int i) {
        java.util.ArrayList<AppState.Faction> list = new java.util.ArrayList<>();
        if (book.factions != null) for (AppState.Faction x : book.factions) if (x != null) list.add(x);
        if (i >= 0 && i < list.size()) list.remove(i);
        book.factions = list.toArray(new AppState.Faction[0]);
        save();
        render();
    }

    private void addFactionRel(AppState.FactionRel r) {
        java.util.ArrayList<AppState.FactionRel> list = new java.util.ArrayList<>();
        if (book.factionRels != null) for (AppState.FactionRel x : book.factionRels) if (x != null) list.add(x);
        list.add(r);
        book.factionRels = list.toArray(new AppState.FactionRel[0]);
    }

    private void removeFactionRel(int i) {
        java.util.ArrayList<AppState.FactionRel> list = new java.util.ArrayList<>();
        if (book.factionRels != null) for (AppState.FactionRel x : book.factionRels) if (x != null) list.add(x);
        if (i >= 0 && i < list.size()) list.remove(i);
        book.factionRels = list.toArray(new AppState.FactionRel[0]);
        save();
        render();
    }

    private void renderFactionForm(LinearLayout inner) {
        final boolean isNew = factionEditIdx >= book.factions.length;
        final AppState.Faction f = isNew ? new AppState.Faction() : book.factions[factionEditIdx];
        TextView title = new TextView(this);
        title.setText(isNew ? "＋ 新增势力" : "✎ 编辑势力：" + f.name);
        title.setTextColor(TEXT);
        title.setTextSize(sz(16));
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        inner.addView(title);
        inner.addView(editable(f.name, "势力名称", v -> f.name = v));
        inner.addView(editable(f.alias, "别称", v -> f.alias = v));
        inner.addView(editable(f.stance, "立场（善恶 / 中立）", v -> f.stance = v));
        inner.addView(editableMulti(f.origin, "创立由来 / 核心宗旨", v -> f.origin = v));
        inner.addView(editableMulti(f.aim, "势力目标 / 本卷想要达成的目的", v -> f.aim = v));
        inner.addView(editable(f.base, "地盘 / 据点", v -> f.base = v));
        inner.addView(editableMulti(f.structure, "组织结构（高层绑定人物库 / 中层 / 底层）", v -> f.structure = v));
        inner.addView(editableMulti(f.resource, "核心资源 / 独有技术", v -> f.resource = v));
        inner.addView(editableMulti(f.conflict, "内部矛盾 / 派系斗争", v -> f.conflict = v));
        inner.addView(editable(f.allies, "盟友", v -> f.allies = v));
        inner.addView(editable(f.enemies, "敌对势力", v -> f.enemies = v));
        inner.addView(editableMulti(f.doom, "覆灭条件 / 隐患", v -> f.doom = v));
        Button saveB = new Button(this);
        saveB.setText(isNew ? "✓ 保存势力" : "✓ 保存修改");
        saveB.setTextColor(DARK);
        saveB.setTextSize(sz(14));
        saveB.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        saveB.setBackground(rounded(ACCENT, Theme.R_MD, ACCENT));
        LinearLayout.LayoutParams sbp = new LinearLayout.LayoutParams(-1, -2);
        sbp.topMargin = dp(14);
        inner.addView(saveB, sbp);
        saveB.setOnClickListener(v -> {
            if (f.name.trim().isEmpty()) { Toast.makeText(this, "势力名称不能为空", Toast.LENGTH_SHORT).show(); return; }
            if (isNew) {
                java.util.ArrayList<AppState.Faction> list = new java.util.ArrayList<>();
                if (book.factions != null) for (AppState.Faction x : book.factions) if (x != null) list.add(x);
                list.add(f);
                book.factions = list.toArray(new AppState.Faction[0]);
            }
            factionEditIdx = -1;
            save();
            render();
        });
        Button backB = new Button(this);
        backB.setText("← 返回势力列表");
        backB.setTextColor(TEXT);
        backB.setTextSize(sz(13));
        backB.setBackground(rounded(CARD, Theme.R_MD, LINE));
        LinearLayout.LayoutParams bbp = new LinearLayout.LayoutParams(-1, -2);
        bbp.topMargin = dp(8);
        inner.addView(backB, bbp);
        backB.setOnClickListener(v -> { factionEditIdx = -1; save(); render(); });
    }

    /** AI 生成势力：解析「名称｜宗旨｜立场｜盟友｜敌对」行 */
    private void generateFactionsByAi(final Button btn) {
        if (factionBusy) return;
        if (!AppState.get().settings.thirdPartyReady()) {
            Toast.makeText(this, "未配置第三方 AI，请先在「AI 设置」填入 API Key 与模型", Toast.LENGTH_LONG).show();
            return;
        }
        AppLog.log(this, AppLog.UI, "请求 AI 生成势力档案");
        factionBusy = true;
        if (btn != null) { btn.setEnabled(false); btn.setText("AI 生成中…"); }
        render();
        String ctx = "世界观：" + book.worldOverview + "\n力量体系：" + book.worldPower + "\n人物：" + charsBrief();
        final String user = "根据以下世界观与人物，为这部小说生成 4-8 个势力/组织（宗门、家族、衙门、商会、鬼怪组织等），每人一行，格式：\n"
                + "名称｜宗旨与立场｜地盘据点｜盟友｜敌对\n要求与世界观不冲突，立场鲜明。\n【世界观】" + ctx;
        AiService.chat(this, user, new AiService.Callback() {
            @Override public void onResult(String content) {
                factionBusy = false;
                if (content != null) {
                    java.util.ArrayList<AppState.Faction> list = new java.util.ArrayList<>();
                    if (book.factions != null) for (AppState.Faction x : book.factions) if (x != null) list.add(x);
                    for (String line : content.split("\n")) {
                        String t = line.trim();
                        if (t.isEmpty() || t.startsWith("名称")) continue;
                        String[] p = t.split("[｜|]");
                        if (p.length < 2) continue;
                        AppState.Faction f = new AppState.Faction();
                        f.name = p[0].trim();
                        f.aim = p.length > 1 ? p[1].trim() : "";
                        f.base = p.length > 2 ? p[2].trim() : "";
                        f.allies = p.length > 3 ? p[3].trim() : "";
                        f.enemies = p.length > 4 ? p[4].trim() : "";
                        if (f.name.isEmpty()) continue;
                        list.add(f);
                    }
                    book.factions = list.toArray(new AppState.Faction[0]);
                    AppLog.log(MainActivity.this, AppLog.AI_RES, "AI 势力已生成：" + book.factions.length + " 个");
                }
                save();
                render();
            }
            @Override public void onError(String msg) {
                factionBusy = false;
                AppLog.log(MainActivity.this, AppLog.AI_ERR, "AI 势力生成失败：" + msg);
                Toast.makeText(MainActivity.this, "AI 生成势力失败：" + msg, Toast.LENGTH_LONG).show();
                render();
            }
        });
    }

    private String charsBrief() {
        StringBuilder s = new StringBuilder();
        if (book.characters != null) for (AppState.Character c : book.characters) {
            if (c == null || c.name.isEmpty()) continue;
            s.append(c.name).append("(").append(c.identity).append(") ");
        }
        return s.length() == 0 ? "（暂无）" : s.toString();
    }

    // ---------- 分卷大纲（步骤 6） ----------
    private void renderVolumes(LinearLayout box) {
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(16), dp(6), dp(16), dp(16));
        sv.addView(inner);
        box.addView(sv);

        if (volumeEditIdx >= 0) { renderVolumeForm(inner); return; }

        TextView hint = new TextView(this);
        hint.setText("长篇小说按卷规划：一卷一个阶段目标。AI 生成细纲会读取当前分卷设定，保证卷内目标聚焦、卷末钩子拉满。共 " + book.volumes.length + " 卷。");
        hint.setTextColor(SUB);
        hint.setTextSize(sz(12));
        inner.addView(hint);

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams brp = new LinearLayout.LayoutParams(-1, -2);
        brp.topMargin = dp(12);
        inner.addView(btnRow, brp);
        Button aiGen = new Button(this);
        aiGen.setText(volumeBusy ? "AI 生成中…" : "🤖 AI 生成分卷规划");
        aiGen.setTextColor(DARK);
        aiGen.setTextSize(sz(13));
        aiGen.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        aiGen.setBackground(rounded(ACCENT, Theme.R_MD, ACCENT));
        aiGen.setEnabled(!volumeBusy);
        aiGen.setOnClickListener(v -> generateVolumesByAi(aiGen));
        btnRow.addView(aiGen, new LinearLayout.LayoutParams(0, -2, 1f));
        Button addV = new Button(this);
        addV.setText("＋ 新增分卷");
        addV.setTextColor(TEXT);
        addV.setTextSize(sz(13));
        addV.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        addV.setBackground(rounded(CARD, Theme.R_MD, LINE));
        LinearLayout.LayoutParams avp = new LinearLayout.LayoutParams(0, -2, 1f);
        avp.leftMargin = dp(10);
        btnRow.addView(addV, avp);
        addV.setOnClickListener(v -> { volumeEditIdx = book.volumes.length; save(); render(); });

        if (book.volumes != null) for (int i = 0; i < book.volumes.length; i++) {
            final int vi = i;
            final AppState.Volume vol = book.volumes[vi];
            if (vol == null) continue;
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(14), dp(12), dp(14), dp(12));
            card.setBackground(rounded(CARD, dp(Theme.R_MD), LINE));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, -2);
            clp.topMargin = dp(12);
            inner.addView(card, clp);
            TextView nm = new TextView(this);
            nm.setText("第 " + (i + 1) + " 卷 · " + (vol.name.isEmpty() ? "未命名" : vol.name));
            nm.setTextColor(TEXT);
            nm.setTextSize(sz(15));
            nm.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            card.addView(nm);
            if (!vol.theme.isEmpty()) card.addView(small("主题：" + vol.theme, SUB));
            if (!vol.chars.isEmpty()) card.addView(small("出场人物：" + vol.chars, SUB));
            if (!vol.conflict.isEmpty()) card.addView(small("大冲突：" + vol.conflict, SUB));
            if (!vol.hook.isEmpty()) card.addView(small("卷末钩子：" + vol.hook, 0xFFAEB9C7));
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rlp2 = new LinearLayout.LayoutParams(-1, -2);
            rlp2.topMargin = dp(8);
            card.addView(row, rlp2);
            Button editB = new Button(this);
            editB.setText("编辑");
            editB.setTextColor(ACCENT);
            editB.setTextSize(sz(12));
            editB.setBackground(rounded(CARD, Theme.R_SM, LINE));
            row.addView(editB, new LinearLayout.LayoutParams(0, -2, 1f));
            editB.setOnClickListener(v -> { volumeEditIdx = vi; save(); render(); });
            Button delB = new Button(this);
            delB.setText("删除");
            delB.setTextColor(0xFFFF6B6B);
            delB.setTextSize(sz(12));
            delB.setBackground(rounded(CARD, Theme.R_SM, LINE));
            LinearLayout.LayoutParams dblp = new LinearLayout.LayoutParams(0, -2, 1f);
            dblp.leftMargin = dp(8);
            row.addView(delB, dblp);
            delB.setOnClickListener(v -> removeVolume(vi));
        }
    }

    private void removeVolume(int i) {
        java.util.ArrayList<AppState.Volume> list = new java.util.ArrayList<>();
        if (book.volumes != null) for (AppState.Volume x : book.volumes) if (x != null) list.add(x);
        if (i >= 0 && i < list.size()) list.remove(i);
        book.volumes = list.toArray(new AppState.Volume[0]);
        save();
        render();
    }

    private void renderVolumeForm(LinearLayout inner) {
        final boolean isNew = volumeEditIdx >= book.volumes.length;
        final AppState.Volume v = isNew ? new AppState.Volume() : book.volumes[volumeEditIdx];
        TextView title = new TextView(this);
        title.setText(isNew ? "＋ 新增分卷" : "✎ 编辑分卷：" + v.name);
        title.setTextColor(TEXT);
        title.setTextSize(sz(16));
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        inner.addView(title);
        inner.addView(editable(v.name, "卷名", x -> v.name = x));
        inner.addView(editable(v.theme, "本卷核心主题 / 主角目标", x -> v.theme = x));
        inner.addView(editable(v.mainline, "推进哪些主线 / 激活支线", x -> v.mainline = x));
        inner.addView(editable(v.chars, "本卷出场核心人物（可从人物库抄名）", x -> v.chars = x));
        inner.addView(editable(v.factions, "本卷登场势力", x -> v.factions = x));
        inner.addView(editableMulti(v.conflict, "本卷大冲突 / 大危机", x -> v.conflict = x));
        inner.addView(editableMulti(v.units, "卷内单元剧情（单元1目标+事件 / 单元2…）", x -> v.units = x));
        inner.addView(editable(v.hook, "卷末转折 / 卷末钩子（为下一卷铺垫）", x -> v.hook = x));
        inner.addView(editable(v.foreshadow, "本卷新增伏笔 / 需回收的旧伏笔", x -> v.foreshadow = x));
        Button saveB = new Button(this);
        saveB.setText(isNew ? "✓ 保存分卷" : "✓ 保存修改");
        saveB.setTextColor(DARK);
        saveB.setTextSize(sz(14));
        saveB.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        saveB.setBackground(rounded(ACCENT, Theme.R_MD, ACCENT));
        LinearLayout.LayoutParams sbp = new LinearLayout.LayoutParams(-1, -2);
        sbp.topMargin = dp(14);
        inner.addView(saveB, sbp);
        saveB.setOnClickListener(w -> {
            if (isNew) {
                java.util.ArrayList<AppState.Volume> list = new java.util.ArrayList<>();
                if (book.volumes != null) for (AppState.Volume x : book.volumes) if (x != null) list.add(x);
                list.add(v);
                book.volumes = list.toArray(new AppState.Volume[0]);
            }
            volumeEditIdx = -1;
            save();
            render();
        });
        Button backB = new Button(this);
        backB.setText("← 返回分卷列表");
        backB.setTextColor(TEXT);
        backB.setTextSize(sz(13));
        backB.setBackground(rounded(CARD, Theme.R_MD, LINE));
        LinearLayout.LayoutParams bbp = new LinearLayout.LayoutParams(-1, -2);
        bbp.topMargin = dp(8);
        inner.addView(backB, bbp);
        backB.setOnClickListener(w -> { volumeEditIdx = -1; save(); render(); });
    }

    /** AI 生成分卷规划：解析「卷名｜主题｜冲突｜卷末钩子」行 */
    private void generateVolumesByAi(final Button btn) {
        if (volumeBusy) return;
        if (!AppState.get().settings.thirdPartyReady()) {
            Toast.makeText(this, "未配置第三方 AI，请先在「AI 设置」填入 API Key 与模型", Toast.LENGTH_LONG).show();
            return;
        }
        AppLog.log(this, AppLog.UI, "请求 AI 生成分卷规划");
        volumeBusy = true;
        if (btn != null) { btn.setEnabled(false); btn.setText("AI 生成中…"); }
        render();
        String ctx = "全书主线：" + (book.mainline.isEmpty() ? book.outline == null ? "（暂无）" : book.outline.mainline : book.mainline)
                + "\n世界观：" + book.worldOverview + "\n人物：" + charsBrief();
        final String user = "根据全书主线与世界观，把这部小说拆成 3-6 卷，每卷一行，格式：\n"
                + "卷名｜本卷核心主题与主角目标｜本卷大冲突｜卷末钩子（为下一卷铺垫）\n要求每卷目标递进、冲突升级、卷末钩子拉满。\n【设定】" + ctx;
        AiService.chat(this, user, new AiService.Callback() {
            @Override public void onResult(String content) {
                volumeBusy = false;
                if (content != null) {
                    java.util.ArrayList<AppState.Volume> list = new java.util.ArrayList<>();
                    if (book.volumes != null) for (AppState.Volume x : book.volumes) if (x != null) list.add(x);
                    for (String line : content.split("\n")) {
                        String t = line.trim();
                        if (t.isEmpty() || t.startsWith("卷名")) continue;
                        String[] p = t.split("[｜|]");
                        if (p.length < 2) continue;
                        AppState.Volume v = new AppState.Volume();
                        v.name = p[0].trim();
                        v.theme = p.length > 1 ? p[1].trim() : "";
                        v.conflict = p.length > 2 ? p[2].trim() : "";
                        v.hook = p.length > 3 ? p[3].trim() : "";
                        if (v.name.isEmpty()) continue;
                        list.add(v);
                    }
                    book.volumes = list.toArray(new AppState.Volume[0]);
                    AppLog.log(MainActivity.this, AppLog.AI_RES, "AI 分卷已生成：" + book.volumes.length + " 卷");
                }
                save();
                render();
            }
            @Override public void onError(String msg) {
                volumeBusy = false;
                AppLog.log(MainActivity.this, AppLog.AI_ERR, "AI 分卷生成失败：" + msg);
                Toast.makeText(MainActivity.this, "AI 生成分卷失败：" + msg, Toast.LENGTH_LONG).show();
                render();
            }
        });
    }

    // ---------- 开题 ----------
    private void renderKaiti(LinearLayout box) {
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(16), dp(6), dp(16), dp(16));
        sv.addView(inner);
        box.addView(sv);

        TextView hint = new TextView(this);
        hint.setText("① 填基础项目信息\n② 选流派（" + Generator.GENRES.length + " 个）\n③ 生成创意：第三方大模型一次给出 3 个差异化原创创意，可反复换一批\n④ 点选创意 → 进入世界观设定页");
        hint.setTextColor(SUB);
        hint.setTextSize(sz(12));
        hint.setLineSpacing(dp(3), 1f);
        inner.addView(hint);

        // 基础项目信息板块
        inner.addView(sectionTitle("📋 基础项目信息（可编辑，失焦保存）"));
        LinearLayout modeCard = new LinearLayout(this);
        modeCard.setOrientation(LinearLayout.VERTICAL);
        modeCard.setPadding(dp(16), dp(16), dp(16), dp(16));
        modeCard.setBackground(rounded(CARD, Theme.R_MD, LINE));
        modeCard.setElevation(0);
        LinearLayout.LayoutParams mcp = new LinearLayout.LayoutParams(-1, -2);
        mcp.topMargin = dp(10);
        inner.addView(modeCard, mcp);
        TextView mt = new TextView(this);
        mt.setText("创作模式");
        mt.setTextColor(SUB);
        mt.setTextSize(sz(12.5f));
        mt.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        modeCard.addView(mt);
        LinearLayout mrow = new LinearLayout(this);
        mrow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams mrp = new LinearLayout.LayoutParams(-1, -2);
        mrp.topMargin = dp(10);
        modeCard.addView(mrow, mrp);

        // 分段按钮：选中=渐变实底白字，未选=卡片底描边，两枚之间有明确间隙
        final TextView mRew = new TextView(this);
        mRew.setText("逐句改写模式");
        mRew.setGravity(Gravity.CENTER);
        mRew.setTextSize(sz(13));
        mRew.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        mRew.setMinHeight(dp(46));
        LinearLayout.LayoutParams mrlp = new LinearLayout.LayoutParams(0, dp(46), 1f);
        mRew.setLayoutParams(mrlp);
        applySegStyle(mRew, book.mode.equals("rewrite"));
        mrow.addView(mRew);
        mRew.setOnClickListener(v -> { book.mode = "rewrite"; save(); render(); });

        final TextView mFast = new TextView(this);
        mFast.setText("快速成文模式");
        mFast.setGravity(Gravity.CENTER);
        mFast.setTextSize(sz(13));
        mFast.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        mFast.setMinHeight(dp(46));
        LinearLayout.LayoutParams mflp = new LinearLayout.LayoutParams(0, dp(46), 1f);
        mflp.leftMargin = dp(12);
        mFast.setLayoutParams(mflp);
        applySegStyle(mFast, book.mode.equals("fast"));
        mrow.addView(mFast);
        mFast.setOnClickListener(v -> { book.mode = "fast"; save(); render(); });

        inner.addView(editableMulti(book.projectMeta,
                "暂定书名（备选）｜作品类型（主流派+子标签）｜目标平台文风（番茄/起点/飞卢/晋江/自定义）｜预估总字数＋第一卷字数｜核心受众与情绪（爽感/压抑/治愈/惊悚/热血/悲情）｜禁忌内容（禁止AI写的情节与结局）",
                v -> book.projectMeta = v));

        Button genBtn = Theme.btnAccent(this, "🎲 生成创意（换一批）");
        LinearLayout.LayoutParams gbp = new LinearLayout.LayoutParams(-1, dp(Theme.H_BTN));
        gbp.topMargin = dp(16);
        inner.addView(genBtn, gbp);
        genBtn.setOnClickListener(v -> {
            String desc = buildGenreDesc();
            if (desc.isEmpty()) {
                Toast.makeText(this, "请至少选一个流派，或在下方自定义流派描述", Toast.LENGTH_LONG).show();
                return;
            }
            requestIdeas(desc, genBtn);
        });

        // 流派横向导航
        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout cats = new LinearLayout(this);
        cats.setOrientation(LinearLayout.HORIZONTAL);
        hsv.addView(cats);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(-1, -2);
        hlp.topMargin = dp(8);
        inner.addView(hsv, hlp);
        String[] catsArr = {"全部", "金手指爽文", "玄幻仙侠", "都市", "历史军事", "悬疑推理", "科幻末世", "灵异诡秘", "重生穿越", "游戏竞技", "恋爱日常"};
        String[] catId = {"all", "j", "x", "c", "l", "q", "k", "g", "z", "y", "r"};
        for (int i = 0; i < catsArr.length; i++) {
            final String cid = catId[i];
            TextView ctv = new TextView(this);
            ctv.setText(catsArr[i]);
            ctv.setTextSize(sz(12));
            ctv.setGravity(Gravity.CENTER);
            ctv.setPadding(dp(14), 0, dp(14), 0);
            ctv.setMinHeight(dp(40));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-2, dp(40));
            clp.rightMargin = dp(10);
            cats.addView(ctv, clp);
            ctv.setOnClickListener(v -> {
                currentCat = cid;
                for (int j = 0; j < cats.getChildCount(); j++) {
                    TextView ch = (TextView) cats.getChildAt(j);
                    applySegStyle(ch, ch == v);
                }
                renderGenreGrid(inner, cid, genBtn);
            });
        }
        currentCat = "all";
        renderGenreGrid(inner, "all", genBtn);
    }

    private void renderGenreGrid(LinearLayout box, String cat, Button genBtn) {
        LinearLayout area = findTaggedContainer(box, "genre_area");
        if (area == null) {
            area = new LinearLayout(this);
            area.setOrientation(LinearLayout.VERTICAL);
            area.setTag("genre_area");
            box.addView(area);
        }
        area.removeAllViews();
        final LinearLayout areaRef = area;
        final Button btnRef = genBtn;

        // 多选提示
        TextView tip = new TextView(this);
        tip.setText("可多选 1–3 个流派（主流派+子标签），或在下方自定义；选好后点上方「生成创意」");
        tip.setTextColor(SUB);
        tip.setTextSize(sz(11));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-1, -2);
        tlp.bottomMargin = dp(6);
        area.addView(tip, tlp);

        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        area.addView(grid);
        LinearLayout row = null;
        int col = 0;
        java.util.Set<String> selSet = genreIdSet();
        for (Generator.Genre g : Generator.GENRES) {
            if (g.id.equals("custom")) continue; // 自定义占位不渲染
            if (!cat.equals("all")) {
                String want = null;
                switch (cat) {
                    case "j": want = "金手指爽文"; break;
                    case "x": want = "玄幻仙侠"; break;
                    case "c": want = "都市"; break;
                    case "l": want = "历史军事"; break;
                    case "q": want = "悬疑推理"; break;
                    case "k": want = "科幻末世"; break;
                    case "g": want = "灵异诡秘"; break;
                    case "z": want = "重生穿越"; break;
                    case "y": want = "游戏竞技"; break;
                    case "r": want = "恋爱日常"; break;
                }
                if (!g.cat.equals(want)) continue;
            }
            if (col == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
                rp.bottomMargin = dp(6);
                grid.addView(row, rp);
            }
            final String gid = g.id;
            final String gname = g.name;
            TextView tv = new TextView(this);
            tv.setText(g.name);
            tv.setTextSize(sz(12));
            tv.setGravity(Gravity.CENTER);
            tv.setPadding(0, dp(9), 0, dp(9));
            final boolean selected = selSet.contains(gid);
            if (selected) { tv.setTextColor(DARK); tv.setBackground(rounded(ACCENT, Theme.R_MD, ACCENT)); }
            else { tv.setTextColor(TEXT); tv.setBackground(rounded(CARD, Theme.R_MD, LINE)); }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            if (col == 1) lp.leftMargin = dp(6);
            row.addView(tv, lp);
            col++;
            if (col == 2) col = 0;
            tv.setOnClickListener(v -> {
                java.util.Set<String> cur = genreIdSet();
                if (cur.contains(gid)) {
                    cur.remove(gid);
                    tv.setTextColor(TEXT);
                    tv.setBackground(rounded(CARD, Theme.R_MD, LINE));
                    AppLog.log(this, AppLog.UI, "取消流派：" + gname);
                } else {
                    if (cur.size() >= 3) {
                        Toast.makeText(this, "最多选 3 个流派（主流派+子标签），再选请先取消一个", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    cur.add(gid);
                    tv.setTextColor(DARK);
                    tv.setBackground(rounded(ACCENT, Theme.R_MD, ACCENT));
                    AppLog.log(this, AppLog.UI, "选中流派：" + gname + "（累计 " + cur.size() + " 个）");
                }
                book.genreIds = joinGenreSet(cur);
                save();
            });
        }

        // 自定义流派输入框
        TextView custLabel = new TextView(this);
        custLabel.setText("自定义流派（可不选上面流派，直接在这里写想要的方向，例如：克苏鲁+职场+无限流，或“末世里开一家旧书店”）");
        custLabel.setTextColor(SUB);
        custLabel.setTextSize(sz(11));
        LinearLayout.LayoutParams clblp = new LinearLayout.LayoutParams(-1, -2);
        clblp.topMargin = dp(10);
        area.addView(custLabel, clblp);
        final android.widget.EditText et = new android.widget.EditText(this);
        et.setText(book.customGenre);
        et.setHint("例如：赛博朋克+悬疑+轻喜剧；或完全自由的题材描述");
        et.setTextSize(sz(13));
        et.setTextColor(TEXT);
        et.setHintTextColor(SUB);
        et.setBackground(rounded(CARD, Theme.R_SM, LINE));
        et.setPadding(dp(10), dp(10), dp(10), dp(10));
        et.setMinLines(2);
        LinearLayout.LayoutParams etlp = new LinearLayout.LayoutParams(-1, -2);
        etlp.topMargin = dp(6);
        area.addView(et, etlp);
        et.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus) {
                book.customGenre = et.getText().toString().trim();
                save();
            }
        });

        renderIdeas(area);
    }

    private String currentCat = "all";
    private java.util.Set<String> genreIdSet() {
        java.util.Set<String> set = new java.util.LinkedHashSet<>();
        if (book.genreIds == null || book.genreIds.isEmpty()) return set;
        for (String s : book.genreIds.split(",")) {
            s = s.trim();
            if (!s.isEmpty()) set.add(s);
        }
        return set;
    }
    private String joinGenreSet(java.util.Set<String> set) {
        StringBuilder sb = new StringBuilder();
        for (String s : set) { if (sb.length() > 0) sb.append(","); sb.append(s); }
        return sb.toString();
    }
    /** 汇总当前选中流派名 + 自定义流派，拼成给 AI 的流派描述串。 */
    private String buildGenreDesc() {
        java.util.Set<String> set = genreIdSet();
        StringBuilder sb = new StringBuilder();
        int i = 0;
        for (String id : set) {
            Generator.Genre g = Generator.findGenre(id);
            String name = (g != null) ? g.name : id;
            if (i == 0) sb.append("主流派：").append(name);
            else sb.append("；融合子标签：").append(name).append("（")
                     .append(g != null && g.tags != null ? g.tags : name).append("）");
            i++;
        }
        if (book.customGenre != null && !book.customGenre.trim().isEmpty()) {
            if (sb.length() > 0) sb.append("；");
            sb.append("作者自定义方向：").append(book.customGenre.trim());
        }
        return sb.toString();
    }

    private LinearLayout findTaggedContainer(LinearLayout parent, String tag) {
        for (int i = 0; i < parent.getChildCount(); i++) {
            View v = parent.getChildAt(i);
            if (tag.equals(v.getTag())) return (LinearLayout) v;
        }
        return null;
    }

    private void renderIdeas(LinearLayout box) {
        TextView t = new TextView(this);
        t.setText("创意方案（点选进入大纲）");
        t.setTextColor(TEXT);
        t.setTextSize(sz(14));
        t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-1, -2);
        tlp.topMargin = dp(10);
        box.addView(t, tlp);
        if (book.ideas == null || book.ideas.length == 0) {
            TextView empty = new TextView(this);
            empty.setText(ideasBusy ? "正在由 AI 构思三个差异化创意，稍候…" : "尚未生成创意——选流派后点“生成创意”。");
            empty.setTextColor(SUB);
            empty.setTextSize(sz(12));
            LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(-1, -2);
            elp.topMargin = dp(6);
            box.addView(empty, elp);
            return;
        }
        for (int i = 0; i < book.ideas.length; i++) {
            final int idx = i;
            AppState.Idea idea = book.ideas[i];
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(12), dp(10), dp(12), dp(10));
            boolean sel = book.ideaIdx == i;
            card.setBackground(rounded(CARD, dp(10), sel ? ACCENT : LINE));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, -2);
            clp.topMargin = dp(8);
            box.addView(card, clp);
            TextView tt = new TextView(this);
            tt.setText("《" + idea.title + "》  " + (sel ? "✓ 已选" : ""));
            tt.setTextColor(sel ? ACCENT : TEXT);
            tt.setTextSize(sz(14));
            tt.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            card.addView(tt);
            card.addView(small("核心：" + idea.core, sel ? TEXT : SUB));
            card.addView(small("主角：" + idea.mc, sel ? TEXT : SUB));
            card.addView(small("金手指：" + idea.jin, sel ? TEXT : SUB));
            card.addView(small("卖点：" + idea.sell, sel ? TEXT : SUB));
            card.addView(small("开篇钩子：" + idea.hook, sel ? TEXT : SUB));
            card.setOnClickListener(v -> {
                AppLog.log(this, AppLog.UI, "选定创意《" + idea.title + "》，进入世界观设定页");
                book.ideaIdx = idx;
                book.outline = null;
                book.plans = new AppState.ChapterPlan[0];
                book.textChapters = new AppState.TextChapter[0];
                book.stage = 1;
                save();
                render();
            });
        }
    }

    /** 请求开题创意：已配置第三方 AI 时由大模型一次生成三个；未配置或失败时明确提示，不使用本地创意库。 */
    private void requestIdeas(final String genreDesc, final Button btn) {
        final AppState.Settings cfg = AppState.get().settings;
        StringBuilder used = new StringBuilder();
        if (book.ideas != null) for (AppState.Idea id : book.ideas) if (id != null) used.append(id.title).append("、");

        if (!cfg.thirdPartyReady()) {
            ideasBusy = false;
            AppLog.log(this, AppLog.AI, "未配置第三方 AI，拒绝本地创意库，流派=" + genreDesc);
            book.ideas = new AppState.Idea[0];
            book.ideaIdx = -1;
            book.outline = null;
            save();
            render();
            Toast.makeText(this, "未配置第三方 AI，无法生成创意。请先在「AI 设置」填入 API Key 与模型", Toast.LENGTH_LONG).show();
            return;
        }
        AppLog.log(this, AppLog.UI, "请求第三方 AI 生成三个开题创意，流派=" + genreDesc);
        ideasBusy = true;
        book.ideas = null;
        save();
        render();
        if (btn != null) { btn.setEnabled(false); btn.setText("AI 构思创意中…"); }
        AiService.ideas(this, genreDesc, used.toString(), new AiService.Callback() {
            @Override public void onResult(String content) {
                ideasBusy = false;
                AppState.Idea[] arr = parseAiIdeas(genreDesc, content);
                if (arr == null || arr.length == 0) {
                    AppLog.log(MainActivity.this, AppLog.AI_ERR, "AI 创意解析失败，不回落本地创意库，流派=" + genreDesc);
                    book.ideas = new AppState.Idea[0];
                    Toast.makeText(MainActivity.this, "AI 返回内容未能解析成创意，请点「换一批」重试", Toast.LENGTH_LONG).show();
                } else {
                    book.ideas = arr;
                    AppLog.log(MainActivity.this, AppLog.AI_RES, "AI 创意已采用，共 " + arr.length + " 个");
                }
                book.ideaIdx = -1;
                book.outline = null;
                save();
                render();
            }
            @Override public void onError(String msg) {
                ideasBusy = false;
                AppLog.log(MainActivity.this, AppLog.AI_ERR, "第三方开题创意失败，不回落本地：" + msg);
                book.ideas = new AppState.Idea[0];
                book.ideaIdx = -1;
                book.outline = null;
                save();
                render();
                Toast.makeText(MainActivity.this, "AI 生成创意失败：" + msg, Toast.LENGTH_LONG).show();
            }
        });
    }

    // ---------- 大纲 ----------
    private void renderDagang(LinearLayout box) {
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(16), dp(6), dp(16), dp(16));
        sv.addView(inner);
        box.addView(sv);

        TextView hint = new TextView(this);
        hint.setText("所有文字可直接点击编辑，失焦自动保存。大纲由第三方 AI 生成，未配置 Key 时请先在「AI 设置」填入。");
        hint.setTextColor(SUB);
        hint.setTextSize(sz(12));
        inner.addView(hint);

        if (book.outline == null) {
            // 无大纲：不本地生成，交由第三方 AI（未配置时给出引导）
            Button genOutline = new Button(this);
            genOutline.setText(outlineBusy ? "AI 构思大纲中…" : "🤖 AI 生成大纲");
            genOutline.setTextColor(DARK);
            genOutline.setTextSize(sz(14));
            genOutline.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            genOutline.setBackground(rounded(ACCENT, Theme.R_MD, ACCENT));
            LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(-1, -2);
            glp.topMargin = dp(12);
            inner.addView(genOutline, glp);
            genOutline.setEnabled(!outlineBusy);
            genOutline.setOnClickListener(v -> generateOutlineByAi(genOutline));

            TextView tip = new TextView(this);
            tip.setText(outlineBusy ? "正在由大模型扩写大纲：书名、核心设定、主要角色、主线、分卷、冲突与结局方向…"
                    : "将基于你选定的创意，由第三方大模型生成完整大纲。");
            tip.setTextColor(SUB);
            tip.setTextSize(sz(12));
            tip.setLineSpacing(dp(3), 1f);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-1, -2);
            tlp.topMargin = dp(8);
            inner.addView(tip, tlp);
            return;
        }

        Button regen = new Button(this);
        regen.setText("重新生成大纲");
        regen.setTextColor(ACCENT);
        regen.setTextSize(sz(13));
        regen.setBackground(rounded(CARD, Theme.R_MD, LINE));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
        rlp.topMargin = dp(10);
        inner.addView(regen, rlp);
        regen.setOnClickListener(v -> generateOutlineByAi(regen));

        inner.addView(sectionTitle("书名"));
        inner.addView(editable(book.outline.title, "书名（可编辑）", v -> book.outline.title = v));
        inner.addView(sectionTitle("核心设定"));
        inner.addView(editable(book.outline.core, "核心设定（可编辑）", v -> book.outline.core = v));
        inner.addView(sectionTitle("主要角色"));
        inner.addView(editable(book.outline.roles, "主要角色（可编辑）", v -> book.outline.roles = v));
        inner.addView(sectionTitle("主线脉络"));
        inner.addView(editable(book.outline.mainline, "主线脉络（可编辑）", v -> book.outline.mainline = v));
        inner.addView(sectionTitle("分卷规划"));
        inner.addView(editableMulti(book.outline.volumes, "分卷规划（可编辑）", v -> book.outline.volumes = v));
        inner.addView(sectionTitle("核心冲突"));
        inner.addView(editable(book.outline.conflict, "核心冲突（可编辑）", v -> book.outline.conflict = v));
        inner.addView(sectionTitle("结局方向"));
        inner.addView(editable(book.outline.ending, "结局方向（可编辑）", v -> book.outline.ending = v));

        // ===== 全书大纲扩展：主线 / 支线 / 起承转合 / 伏笔 / 结局规划 =====
        inner.addView(sectionTitle("📌 全书主线（细纲与正文 AI 强制绑定）"));
        inner.addView(editableMulti(book.mainline, "主角从开局到终局完整道路（可编辑）", v -> book.mainline = v));
        inner.addView(sectionTitle("📌 全书起承转合"));
        inner.addView(editableMulti(book.arcAll, "开端→发展→高潮→结局 四段拆解（可编辑）", v -> book.arcAll = v));
        inner.addView(sectionTitle("📌 结局规划"));
        inner.addView(editableMulti(book.endingPlan, "圆满/悲剧/开放式；主角与重要配角结局；必须回收的伏笔", v -> book.endingPlan = v));

        // 支线管理库
        inner.addView(sectionTitle("📌 支线管理库（激活/搁置/废弃）"));
        if (book.subplots != null) for (int i = 0; i < book.subplots.length; i++) {
            final int spi = i;
            final AppState.SubPlot sp = book.subplots[spi];
            if (sp == null) continue;
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(12), dp(10), dp(12), dp(10));
            card.setBackground(rounded(CARD, Theme.R_MD, LINE));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, -2);
            clp.topMargin = dp(6);
            inner.addView(card, clp);
            TextView nm = new TextView(this);
            nm.setText(sp.name + " · " + (sp.status.equals("active") ? "🟢激活" : sp.status.equals("搁置") ? "🟡搁置" : "⚪废弃"));
            nm.setTextColor(TEXT);
            nm.setTextSize(sz(14));
            nm.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            card.addView(nm);
            if (!sp.goal.isEmpty()) card.addView(small("目标：" + sp.goal, SUB));
            if (!sp.payoff.isEmpty()) card.addView(small("回收：" + sp.payoff, 0xFFAEB9C7));
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rlp2 = new LinearLayout.LayoutParams(-1, -2);
            rlp2.topMargin = dp(6);
            card.addView(row, rlp2);
            Button swB = new Button(this);
            swB.setText(sp.status.equals("active") ? "搁置" : "激活");
            swB.setTextColor(ACCENT);
            swB.setTextSize(sz(12));
            swB.setBackground(rounded(CARD, Theme.R_SM, LINE));
            row.addView(swB, new LinearLayout.LayoutParams(0, -2, 1f));
            swB.setOnClickListener(v -> {
                sp.status = sp.status.equals("active") ? "搁置" : "active";
                save(); render();
            });
            Button scB = new Button(this);
            scB.setText("废弃");
            scB.setTextColor(0xFFFF6B6B);
            scB.setTextSize(sz(12));
            scB.setBackground(rounded(CARD, Theme.R_SM, LINE));
            LinearLayout.LayoutParams sclp = new LinearLayout.LayoutParams(0, -2, 1f);
            sclp.leftMargin = dp(6);
            row.addView(scB, sclp);
            scB.setOnClickListener(v -> { sp.status = "废弃"; save(); render(); });
            Button delSp = new Button(this);
            delSp.setText("✕");
            delSp.setTextColor(0xFFFF6B6B);
            delSp.setTextSize(sz(12));
            delSp.setBackground(rounded(CARD, Theme.R_SM, LINE));
            LinearLayout.LayoutParams dsp = new LinearLayout.LayoutParams(0, -2, 1f);
            dsp.leftMargin = dp(6);
            row.addView(delSp, dsp);
            delSp.setOnClickListener(v -> { removeSubplot(spi); });
        }
        Button addSp = new Button(this);
        addSp.setText("＋ 新增支线");
        addSp.setTextColor(TEXT);
        addSp.setTextSize(sz(13));
        addSp.setBackground(rounded(CARD, Theme.R_MD, LINE));
        LinearLayout.LayoutParams asp = new LinearLayout.LayoutParams(-1, -2);
        asp.topMargin = dp(8);
        inner.addView(addSp, asp);
        final EditText[] spBox = new EditText[2];
        addSp.setOnClickListener(v -> {
            if (spBox[0] == null) {
                LinearLayout form = new LinearLayout(this);
                form.setOrientation(LinearLayout.VERTICAL);
                form.setPadding(dp(12), dp(10), dp(12), dp(10));
                form.setBackground(rounded(0xFF1E2734, dp(8), 0xFF3A4757));
                LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(-1, -2);
                fp.topMargin = dp(8);
                inner.addView(form, fp);
                spBox[0] = relFormInput("支线名称（如：师父失踪之谜）", form);
                spBox[1] = relFormInput("支线目标 / 回收节点（在哪一卷哪部分）", form);
                Button ok = new Button(this);
                ok.setText("✓ 保存支线");
                ok.setTextColor(DARK);
                ok.setTextSize(sz(13));
                ok.setBackground(rounded(ACCENT, Theme.R_MD, ACCENT));
                LinearLayout.LayoutParams okp = new LinearLayout.LayoutParams(-1, -2);
                okp.topMargin = dp(8);
                form.addView(ok, okp);
                ok.setOnClickListener(w -> {
                    AppState.SubPlot sp = new AppState.SubPlot();
                    sp.name = spBox[0].getText().toString().trim();
                    sp.goal = spBox[1].getText().toString().trim();
                    if (sp.name.isEmpty()) { Toast.makeText(this, "支线名称不能为空", Toast.LENGTH_SHORT).show(); return; }
                    java.util.ArrayList<AppState.SubPlot> list = new java.util.ArrayList<>();
                    if (book.subplots != null) for (AppState.SubPlot x : book.subplots) if (x != null) list.add(x);
                    list.add(sp);
                    book.subplots = list.toArray(new AppState.SubPlot[0]);
                    save();
                    render();
                });
            }
        });

        // 全局伏笔总表
        inner.addView(sectionTitle("📌 全局伏笔总表（未埋下 / 已埋下 / 已回收 / 废弃）"));
        if (book.foreshadows != null) for (int i = 0; i < book.foreshadows.length; i++) {
            final int fsi = i;
            final AppState.Foreshadow fs = book.foreshadows[fsi];
            if (fs == null) continue;
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(12), dp(10), dp(12), dp(10));
            card.setBackground(rounded(CARD, Theme.R_MD, LINE));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, -2);
            clp.topMargin = dp(6);
            inner.addView(card, clp);
            TextView nm = new TextView(this);
            nm.setText("⚑ " + fs.content + " · " + fs.status);
            nm.setTextColor(TEXT);
            nm.setTextSize(sz(13));
            card.addView(nm);
            if (!fs.buried.isEmpty()) card.addView(small("埋点：" + fs.buried, SUB));
            if (!fs.payoff.isEmpty()) card.addView(small("回收：" + fs.payoff, 0xFFAEB9C7));
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rlp2 = new LinearLayout.LayoutParams(-1, -2);
            rlp2.topMargin = dp(6);
            card.addView(row, rlp2);
            Button nB = new Button(this);
            nB.setText("未埋下");
            nB.setTextColor(SUB);
            nB.setTextSize(sz(11));
            nB.setBackground(rounded(CARD, Theme.R_SM, LINE));
            row.addView(nB, new LinearLayout.LayoutParams(0, -2, 1f));
            nB.setOnClickListener(v -> { fs.status = "未埋下"; save(); render(); });
            Button bB = new Button(this);
            bB.setText("已埋下");
            bB.setTextColor(ACCENT);
            bB.setTextSize(sz(11));
            bB.setBackground(rounded(CARD, Theme.R_SM, LINE));
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, -2, 1f);
            blp.leftMargin = dp(6);
            row.addView(bB, blp);
            bB.setOnClickListener(v -> { fs.status = "已埋下"; save(); render(); });
            Button pB = new Button(this);
            pB.setText("已回收");
            pB.setTextColor(0xFF7ED9A0);
            pB.setTextSize(sz(11));
            pB.setBackground(rounded(CARD, Theme.R_SM, LINE));
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(0, -2, 1f);
            plp.leftMargin = dp(6);
            row.addView(pB, plp);
            pB.setOnClickListener(v -> { fs.status = "已回收"; save(); render(); });
            Button dF = new Button(this);
            dF.setText("✕");
            dF.setTextColor(0xFFFF6B6B);
            dF.setTextSize(sz(12));
            dF.setBackground(rounded(CARD, Theme.R_SM, LINE));
            LinearLayout.LayoutParams dfp = new LinearLayout.LayoutParams(0, -2, 1f);
            dfp.leftMargin = dp(6);
            row.addView(dF, dfp);
            dF.setOnClickListener(v -> { removeForeshadow(fsi); });
        }
        Button addFs = new Button(this);
        addFs.setText("＋ 新增伏笔");
        addFs.setTextColor(TEXT);
        addFs.setTextSize(sz(13));
        addFs.setBackground(rounded(CARD, Theme.R_MD, LINE));
        LinearLayout.LayoutParams afp = new LinearLayout.LayoutParams(-1, -2);
        afp.topMargin = dp(8);
        inner.addView(addFs, afp);
        final EditText[] fsBox = new EditText[2];
        addFs.setOnClickListener(v -> {
            if (fsBox[0] == null) {
                LinearLayout form = new LinearLayout(this);
                form.setOrientation(LinearLayout.VERTICAL);
                form.setPadding(dp(12), dp(10), dp(12), dp(10));
                form.setBackground(rounded(0xFF1E2734, dp(8), 0xFF3A4757));
                LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(-1, -2);
                fp.topMargin = dp(8);
                inner.addView(form, fp);
                fsBox[0] = relFormInput("伏笔内容（如：沈渡手里的香灰筛子）", form);
                fsBox[1] = relFormInput("计划回收位置（卷/章节）", form);
                Button ok = new Button(this);
                ok.setText("✓ 保存伏笔");
                ok.setTextColor(DARK);
                ok.setTextSize(sz(13));
                ok.setBackground(rounded(ACCENT, Theme.R_MD, ACCENT));
                LinearLayout.LayoutParams okp = new LinearLayout.LayoutParams(-1, -2);
                okp.topMargin = dp(8);
                form.addView(ok, okp);
                ok.setOnClickListener(w -> {
                    AppState.Foreshadow fs = new AppState.Foreshadow();
                    fs.content = fsBox[0].getText().toString().trim();
                    fs.payoff = fsBox[1].getText().toString().trim();
                    if (fs.content.isEmpty()) { Toast.makeText(this, "伏笔内容不能为空", Toast.LENGTH_SHORT).show(); return; }
                    java.util.ArrayList<AppState.Foreshadow> list = new java.util.ArrayList<>();
                    if (book.foreshadows != null) for (AppState.Foreshadow x : book.foreshadows) if (x != null) list.add(x);
                    list.add(fs);
                    book.foreshadows = list.toArray(new AppState.Foreshadow[0]);
                    save();
                    render();
                });
            }
        });
    }

    private void removeSubplot(int i) {
        java.util.ArrayList<AppState.SubPlot> list = new java.util.ArrayList<>();
        if (book.subplots != null) for (AppState.SubPlot x : book.subplots) if (x != null) list.add(x);
        if (i >= 0 && i < list.size()) list.remove(i);
        book.subplots = list.toArray(new AppState.SubPlot[0]);
        save();
        render();
    }

    private void removeForeshadow(int i) {
        java.util.ArrayList<AppState.Foreshadow> list = new java.util.ArrayList<>();
        if (book.foreshadows != null) for (AppState.Foreshadow x : book.foreshadows) if (x != null) list.add(x);
        if (i >= 0 && i < list.size()) list.remove(i);
        book.foreshadows = list.toArray(new AppState.Foreshadow[0]);
        save();
        render();
    }

    /** 由第三方 AI 生成大纲；未配置 Key 或失败时明确提示，不使用本地模板。 */
    private void generateOutlineByAi(final Button btn) {
        if (outlineBusy) return;
        if (!AppState.get().settings.thirdPartyReady()) {
            Toast.makeText(this, "未配置第三方 AI，无法生成大纲。请先在「AI 设置」填入 API Key 与模型", Toast.LENGTH_LONG).show();
            return;
        }
        final AppState.Idea idea;
        if (book.ideas != null && book.ideaIdx >= 0 && book.ideaIdx < book.ideas.length) {
            idea = book.ideas[book.ideaIdx];
        } else {
            idea = new AppState.Idea("自定义", "《无名之作》", "一个关于成长与选择的故事", "主角", "金手指", "卖点", "钩子");
        }
        AppLog.log(this, AppLog.UI, "请求第三方 AI 生成大纲（创意《" + idea.title + "》）");
        outlineBusy = true;
        if (btn != null) { btn.setEnabled(false); btn.setText("AI 构思大纲中…"); }
        render();
        AiService.generateOutline(this, idea, new AiService.Callback() {
            @Override public void onResult(String content) {
                outlineBusy = false;
                AppState.Outline o = parseAiOutline(content);
                if (o == null) {
                    AppLog.log(MainActivity.this, AppLog.AI_ERR, "大纲解析失败，不回落本地模板");
                    Toast.makeText(MainActivity.this, "AI 返回内容未能解析成大纲，请点「重新生成大纲」重试", Toast.LENGTH_LONG).show();
                } else {
                    book.outline = o;
                    AppLog.log(MainActivity.this, AppLog.AI_RES, "AI 大纲已采用");
                }
                save();
                render();
            }
            @Override public void onError(String msg) {
                outlineBusy = false;
                AppLog.log(MainActivity.this, AppLog.AI_ERR, "第三方大纲生成失败，不回落本地：" + msg);
                Toast.makeText(MainActivity.this, "AI 生成大纲失败：" + msg, Toast.LENGTH_LONG).show();
                render();
            }
        });
    }

    // ---------- 细纲 ----------
    private void renderXigang(LinearLayout box) {
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(16), dp(6), dp(16), dp(16));
        sv.addView(inner);
        box.addView(sv);

        TextView hint = new TextView(this);
        hint.setText("每章目标/事件/出场/钩子均可编辑，失焦自动保存。");
        hint.setTextColor(SUB);
        hint.setTextSize(sz(12));
        inner.addView(hint);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
        rlp.topMargin = dp(12);
        inner.addView(row, rlp);
        TextView nt = new TextView(this);
        nt.setText("章节数");
        nt.setTextColor(TEXT);
        nt.setTextSize(sz(14));
        row.addView(nt, new LinearLayout.LayoutParams(-2, -2));
        EditText numInput = new EditText(this);
        numInput.setText(String.valueOf(book.chapterCount));
        numInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        numInput.setTextColor(TEXT);
        numInput.setTextSize(sz(14));
        numInput.setSingleLine(true);
        numInput.setGravity(Gravity.CENTER);
        numInput.setBackground(rounded(CARD, Theme.R_MD, LINE));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(72), dp(42));
        ilp.leftMargin = dp(10);
        row.addView(numInput, ilp);
        Button gen = new Button(this);
        gen.setText("生成细纲");
        gen.setTextColor(DARK);
        gen.setTextSize(sz(13));
        gen.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        gen.setBackground(rounded(ACCENT, Theme.R_MD, ACCENT));
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(-2, -2);
        glp.leftMargin = dp(10);
        row.addView(gen, glp);
        gen.setOnClickListener(v -> {
            int n = 12;
            try { n = Integer.parseInt(numInput.getText().toString()); } catch (Exception e) { }
            book.chapterCount = Math.max(3, Math.min(60, n));
            generatePlansByAi(gen, book.chapterCount);
        });

        if (book.plans == null || book.plans.length == 0) {
            TextView e = new TextView(this);
            e.setText(plansBusy ? "AI 正在按大纲逐章拆分细纲（每章：目标 / 事件 / 出场 / 钩子）…"
                    : "尚未生成细纲——设置章节数后点“生成细纲”，由第三方 AI 逐章拆分。");
            e.setTextColor(SUB);
            e.setTextSize(sz(13));
            LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(-1, -2);
            elp.topMargin = dp(14);
            inner.addView(e, elp);
            return;
        }

        for (AppState.ChapterPlan c : book.plans) {
            if (c == null) continue;
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(12), dp(10), dp(12), dp(10));
            card.setBackground(rounded(CARD, Theme.R_MD, LINE));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, -2);
            clp.topMargin = dp(10);
            inner.addView(card, clp);
            TextView tt = new TextView(this);
            String chTitle = c.title != null && !c.title.trim().isEmpty() ? c.title.trim() : "";
            tt.setText("第 " + c.no + " 章" + (chTitle.isEmpty() ? "" : " · " + chTitle));
            tt.setTextColor(ACCENT);
            tt.setTextSize(sz(14));
            tt.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            card.addView(tt);
            final AppState.ChapterPlan fc = c;
            card.addView(sectionTitle("剧情目标"));
            card.addView(editable(c.goal, "剧情目标（可编辑）", v -> fc.goal = v));
            card.addView(sectionTitle("关键事件"));
            card.addView(editableMulti(c.events, "关键事件（可编辑）", v -> fc.events = v));
            card.addView(sectionTitle("出场角色"));
            card.addView(editable(c.roles, "出场角色（可编辑）", v -> fc.roles = v));
            card.addView(sectionTitle("章末钩子"));
            card.addView(editable(c.hook, "章末钩子（可编辑）", v -> fc.hook = v));
        }
    }

    /** 由第三方 AI 生成细纲；未配置 Key 或失败时明确提示，不使用本地模板。 */
    private void generatePlansByAi(final Button btn, final int count) {
        if (plansBusy) return;
        if (!AppState.get().settings.thirdPartyReady()) {
            Toast.makeText(this, "未配置第三方 AI，无法生成细纲。请先在「AI 设置」填入 API Key 与模型", Toast.LENGTH_LONG).show();
            return;
        }
        if (book.outline == null) {
            Toast.makeText(this, "请先生成大纲，再生成细纲", Toast.LENGTH_SHORT).show();
            return;
        }
        AppLog.log(this, AppLog.UI, "请求第三方 AI 生成细纲，共 " + count + " 章");
        plansBusy = true;
        if (btn != null) { btn.setEnabled(false); btn.setText("AI 拆分细纲中…"); }
        AiService.generatePlans(this, book.outline, count, new AiService.Callback() {
            @Override public void onResult(String content) {
                plansBusy = false;
                AppState.ChapterPlan[] plans = parseAiPlans(content, count);
                if (plans == null || plans.length == 0) {
                    AppLog.log(MainActivity.this, AppLog.AI_ERR, "细纲解析失败，不回落本地模板");
                    Toast.makeText(MainActivity.this, "AI 返回内容未能解析成细纲，请重试", Toast.LENGTH_LONG).show();
                    render();
                    return;
                }
                book.plans = plans;
                AppLog.log(MainActivity.this, AppLog.AI_RES, "AI 细纲已采用，共 " + plans.length + " 章（含章节标题）");
                // 同步成书章节：章节标题直接采用 AI 随细纲生成的标题，正文保留已有内容
                if (book.textChapters == null || book.textChapters.length != book.plans.length) {
                    AppState.TextChapter[] tc = new AppState.TextChapter[book.plans.length];
                    for (int k = 0; k < tc.length; k++) {
                        String existing = "";
                        if (book.textChapters != null && k < book.textChapters.length && book.textChapters[k] != null)
                            existing = book.textChapters[k].sentences;
                        tc[k] = new AppState.TextChapter(planTitle(plans, k));
                        tc[k].sentences = existing;
                    }
                    book.textChapters = tc;
                } else {
                    for (int k = 0; k < book.textChapters.length; k++) {
                        if (book.textChapters[k] == null) {
                            book.textChapters[k] = new AppState.TextChapter(planTitle(plans, k));
                        } else if (!plansTitleEmpty(plans, k)) {
                            book.textChapters[k].title = planTitle(plans, k);
                        }
                    }
                }
                book.activeChapter = 0;
                save();
                render();
            }
            @Override public void onError(String msg) {
                plansBusy = false;
                AppLog.log(MainActivity.this, AppLog.AI_ERR, "第三方细纲生成失败，不回落本地：" + msg);
                Toast.makeText(MainActivity.this, "AI 生成细纲失败：" + msg, Toast.LENGTH_LONG).show();
                render();
            }
        });
    }

    // ---------- 成书 ----------
    private ScrollView bookScroll = null;   // 成书页滚动容器（用于逐句确认后自动滚动到底部）

    private void renderChengshu(LinearLayout box) {
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        bookScroll = sv;
        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(16), dp(6), dp(16), dp(16));
        sv.addView(inner);
        box.addView(sv);

        // 章节选择器
        LinearLayout chapterBar = new LinearLayout(this);
        chapterBar.setOrientation(LinearLayout.HORIZONTAL);
        HorizontalScrollView chsv = new HorizontalScrollView(this);
        chsv.setHorizontalScrollBarEnabled(false);
        LinearLayout chInner = new LinearLayout(this);
        chInner.setOrientation(LinearLayout.HORIZONTAL);
        chsv.addView(chInner);
        LinearLayout.LayoutParams chsvLp = new LinearLayout.LayoutParams(-1, -2);
        chapterBar.addView(chsv, chsvLp);
        inner.addView(chapterBar);

        if (book.textChapters == null || book.textChapters.length == 0) {
            TextView e = new TextView(this);
            e.setText("还没有章节——请先在“细纲”生成章节结构，或点下面新建章节。");
            e.setTextColor(SUB);
            e.setTextSize(sz(13));
            LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(-1, -2);
            elp.topMargin = dp(14);
            inner.addView(e, elp);

            Button addCh = new Button(this);
            addCh.setText("+ 新建第一章");
            addCh.setTextColor(DARK);
            addCh.setTextSize(sz(13));
            addCh.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            addCh.setBackground(rounded(ACCENT, Theme.R_MD, ACCENT));
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(-1, -2);
            alp.topMargin = dp(10);
            inner.addView(addCh, alp);
            addCh.setOnClickListener(v -> {
                AppLog.log(this, AppLog.GEN, "新建第一章");
                book.textChapters = new AppState.TextChapter[]{ new AppState.TextChapter("第一章") };
                book.activeChapter = 0;
                save();
                render();
            });
            return;
        }

        for (int i = 0; i < book.textChapters.length; i++) {
            final int idx = i;
            if (book.textChapters[i] == null) continue;
            TextView ctv = new TextView(this);
            String chName = (book.textChapters[i].title == null || book.textChapters[i].title.trim().isEmpty())
                    ? "第" + (i + 1) + "章" : book.textChapters[i].title.trim();
            ctv.setText(chName + (book.textChapters[i].chars() > 0 ? "·" + book.textChapters[i].chars() + "字" : ""));
            ctv.setTextSize(sz(12));
            ctv.setPadding(dp(10), dp(6), dp(10), dp(6));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-2, -2);
            clp.rightMargin = dp(6);
            chInner.addView(ctv, clp);
            if (idx == book.activeChapter) { ctv.setTextColor(DARK); ctv.setBackground(rounded(ACCENT, Theme.R_SM, ACCENT)); }
            else { ctv.setTextColor(TEXT); ctv.setBackground(rounded(LINE, dp(7), LINE)); }
            ctv.setOnClickListener(v -> {
                AppLog.log(this, AppLog.UI, "切换到第 " + (idx + 1) + " 章");
                book.activeChapter = idx;
                autoContinue = false;
                save(); render();
            });
        }

        // 当前章节
        if (book.activeChapter < 0 || book.activeChapter >= book.textChapters.length) book.activeChapter = 0;
        AppState.TextChapter cur = book.textChapters[book.activeChapter];
        if (cur == null) {
            book.textChapters[book.activeChapter] = new AppState.TextChapter("第" + (book.activeChapter + 1) + "章");
            cur = book.textChapters[book.activeChapter];
        }
        final AppState.TextChapter fCur = cur;

        LinearLayout headRow = new LinearLayout(this);
        headRow.setOrientation(LinearLayout.HORIZONTAL);
        headRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams hrlp = new LinearLayout.LayoutParams(-1, -2);
        hrlp.topMargin = dp(12);
        inner.addView(headRow, hrlp);
        TextView ct = new TextView(this);
        String curTitle = (cur.title == null || cur.title.trim().isEmpty()) ? "" : cur.title.trim();
        ct.setText("《" + book.displayTitle() + "》" + (curTitle.isEmpty() ? " 第" + (book.activeChapter + 1) + "章" : " " + curTitle));
        ct.setTextColor(TEXT);
        ct.setTextSize(sz(15));
        ct.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        headRow.addView(ct, new LinearLayout.LayoutParams(0, -2, 1f));

        Button previewBtn = new Button(this);
        previewBtn.setText("预览全书");
        previewBtn.setTextColor(ACCENT);
        previewBtn.setTextSize(sz(13));
        previewBtn.setBackground(rounded(CARD, Theme.R_MD, LINE));
        headRow.addView(previewBtn);
        previewBtn.setOnClickListener(v -> {
            AppLog.log(this, AppLog.UI, "预览全书：" + book.displayTitle());
            showPreview(book);
        });

        TextView goal = new TextView(this);
        int target = state.settings != null ? state.settings.chapterGoalChars : 1500;
        goal.setText("本章目标 " + target + " 字 · 当前 " + cur.chars() + " 字" + (cur.chars() >= target ? " · 已达目标 ✓" : " · 还差 " + Math.max(0, target - cur.chars()) + " 字"));
        goal.setTextColor(cur.chars() >= target ? ACCENT : SUB);
        goal.setTextSize(sz(12));
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(-1, -2);
        glp.topMargin = dp(4);
        inner.addView(goal, glp);

        // 全书字数统计（正在写的这部小说全维度数据）
        TextView stats = new TextView(this);
        int doneCh = 0, allCh = 0, totalChars = 0;
        if (book.textChapters != null) {
            allCh = book.textChapters.length;
            for (AppState.TextChapter c : book.textChapters) {
                if (c == null) continue;
                if (!c.sentences.trim().isEmpty()) doneCh++;
                totalChars += c.sentences.replace("\n", "").replace(" ", "").length();
            }
        }
        int avg = doneCh > 0 ? totalChars / doneCh : 0;
        stats.setText("全书统计：已写 " + doneCh + "/" + allCh + " 章 · 累计 " + totalChars + " 字 · 本章 "
                + cur.chars() + " 字 · 平均每章 " + avg + " 字");
        stats.setTextColor(ACCENT);
        stats.setTextSize(sz(12));
        stats.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        LinearLayout.LayoutParams stlp2 = new LinearLayout.LayoutParams(-1, -2);
        stlp2.topMargin = dp(4);
        inner.addView(stats, stlp2);

        // 已写正文（本章）
        TextView wt = new TextView(this);
        wt.setText("本章已写");
        wt.setTextColor(TEXT);
        wt.setTextSize(sz(14));
        wt.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        LinearLayout.LayoutParams wtlp = new LinearLayout.LayoutParams(-1, -2);
        wtlp.topMargin = dp(12);
        inner.addView(wt, wtlp);

        if (cur.sentences.trim().isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("本章还没有正文——从 AI 的下一句开始，或直接写你的第一句。");
            empty.setTextColor(SUB);
            empty.setTextSize(sz(12));
            LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(-1, -2);
            elp.topMargin = dp(6);
            inner.addView(empty, elp);
        } else {
            String[] lines = cur.sentences.split("\n");
            boolean confirming = revealLines != null && revealCount >= 0;
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < lines.length; i++) {
                sb.append(i + 1).append(". ").append(lines[i]);
                if (i < lines.length - 1) sb.append("\n");
            }
            if (confirming) {
                if (sb.length() > 0) sb.append("\n");
                sb.append("… 已确认 ").append(revealCount).append(" 句，下方逐句改写确认中 …");
            }
            TextView body = new TextView(this);
            body.setText(sb.toString());
            body.setTextColor(TEXT);
            body.setTextSize(sz(14));
            body.setLineSpacing(dp(4), 1f);
            body.setPadding(dp(10), dp(8), dp(10), dp(8));
            body.setBackground(rounded(CARD, Theme.R_MD, LINE));
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, -2);
            blp.topMargin = dp(6);
            inner.addView(body, blp);
            body.setOnLongClickListener(v -> {
                if (confirming) { Toast.makeText(this, "正在逐句改写确认，全部确认后再长按清空", Toast.LENGTH_SHORT).show(); return true; }
                fCur.sentences = "";
                book.sug = ""; book.why = ""; book.tip = "";
                autoContinue = false;
                save();
                render();
                Toast.makeText(this, "本章正文已清空（长按清空）", Toast.LENGTH_SHORT).show();
                return true;
            });
        }

        // ========== 逐句改写确认卡（整章生成后：AI 原句 + 改写输入框同屏，确认后才放下一句） ==========
        if (revealLines != null && revealCount >= 0 && revealCount < revealLines.size()) {
            LinearLayout rwCard = new LinearLayout(this);
            rwCard.setOrientation(LinearLayout.VERTICAL);
            rwCard.setPadding(dp(14), dp(12), dp(14), dp(12));
            rwCard.setBackground(rounded(0xFF2B3648, dp(12), ACCENT));
            LinearLayout.LayoutParams rclp = new LinearLayout.LayoutParams(-1, -2);
            rclp.topMargin = dp(14);
            inner.addView(rwCard, rclp);

            TextView rwTitle = new TextView(this);
            rwTitle.setText("逐句改写 · 第 " + (revealCount + 1) + " / " + revealLines.size() + " 句");
            rwTitle.setTextColor(ACCENT);
            rwTitle.setTextSize(sz(14));
            rwTitle.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            rwCard.addView(rwTitle);

            TextView rwAi = new TextView(this);
            rwAi.setText("AI 原句：" + revealLines.get(revealCount));
            rwAi.setTextColor(0xFFAEB9C7);
            rwAi.setTextSize(sz(13));
            rwAi.setLineSpacing(dp(3), 1f);
            rwAi.setPadding(dp(8), dp(6), dp(8), dp(6));
            rwAi.setBackground(rounded(0xFF1E2734, dp(8), 0xFF3A4757));
            LinearLayout.LayoutParams railp = new LinearLayout.LayoutParams(-1, -2);
            railp.topMargin = dp(8);
            rwCard.addView(rwAi, railp);

            TextView rwHint = new TextView(this);
            rwHint.setText("用你自己的话改写这一句，确认后才放出下一句；不想改可直接采用原句。");
            rwHint.setTextColor(0xFF8A95A5);
            rwHint.setTextSize(sz(11));
            LinearLayout.LayoutParams rhlp = new LinearLayout.LayoutParams(-1, -2);
            rhlp.topMargin = dp(8);
            rwCard.addView(rwHint, rhlp);

            final EditText rewriteBox = new EditText(this);
            rewriteBox.setText(rewriteDraft.isEmpty() ? revealLines.get(revealCount) : rewriteDraft);
            rewriteBox.setHint("把这句话改成你的语言…");
            rewriteBox.setHintTextColor(0xFF6B7482);
            rewriteBox.setTextColor(0xFFE6EBF2);
            rewriteBox.setTextSize(sz(14));
            rewriteBox.setMinLines(2);
            rewriteBox.setGravity(Gravity.TOP | Gravity.START);
            rewriteBox.setPadding(dp(10), dp(8), dp(10), dp(8));
            rewriteBox.setBackground(rounded(0xFF1E2734, dp(8), 0xFF3A4757));
            LinearLayout.LayoutParams rblp = new LinearLayout.LayoutParams(-1, -2);
            rblp.topMargin = dp(8);
            rwCard.addView(rewriteBox, rblp);
            rewriteBox.setOnFocusChangeListener((v, hasFocus) -> {
                if (hasFocus) scrollToBottom();
            });

            LinearLayout rwBtns = new LinearLayout(this);
            rwBtns.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rbbp = new LinearLayout.LayoutParams(-1, -2);
            rbbp.topMargin = dp(10);
            rwCard.addView(rwBtns, rbbp);

            Button useAiBtn = new Button(this);
            useAiBtn.setText("用 AI 原句");
            useAiBtn.setTextColor(ACCENT);
            useAiBtn.setTextSize(sz(13));
            useAiBtn.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            useAiBtn.setBackground(rounded(0xFF1E2734, dp(9), ACCENT));
            LinearLayout.LayoutParams ualp = new LinearLayout.LayoutParams(0, -2, 1f);
            ualp.rightMargin = dp(8);
            rwBtns.addView(useAiBtn, ualp);
            useAiBtn.setOnClickListener(v -> acceptAiSentence());

            Button rwOkBtn = new Button(this);
            rwOkBtn.setText("✓ 确认这句，放下一句");
            rwOkBtn.setTextColor(DARK);
            rwOkBtn.setTextSize(sz(13));
            rwOkBtn.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            rwOkBtn.setBackground(rounded(ACCENT, dp(9), ACCENT));
            LinearLayout.LayoutParams rolp = new LinearLayout.LayoutParams(0, -2, 2f);
            rwBtns.addView(rwOkBtn, rolp);
            rwOkBtn.setOnClickListener(v -> confirmRewrite(rewriteBox));
        }

        // ========== 区块 A：AI 答案（可直接采用） ==========
        // 逐句确认模式下隐藏建议区，保证「答案 + 改写框」同屏不被长页挤开
        boolean confirming = revealLines != null && revealCount >= 0;
        if (!confirming) {
        LinearLayout answerCard = new LinearLayout(this);
        answerCard.setOrientation(LinearLayout.VERTICAL);
        answerCard.setPadding(dp(14), dp(12), dp(14), dp(12));
        answerCard.setBackground(rounded(CARD, dp(Theme.R_MD), LINE));
        LinearLayout.LayoutParams aclp = new LinearLayout.LayoutParams(-1, -2);
        aclp.topMargin = dp(14);
        inner.addView(answerCard, aclp);

        TextView at = new TextView(this);
        at.setText("① AI 答案 · 可直接采用");
        at.setTextColor(ACCENT);
        at.setTextSize(sz(14));
        at.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        answerCard.addView(at);

        TextView sugView = new TextView(this);
        String sugText;
        if (!book.sug.isEmpty()) sugText = book.sug;
        else if (cur.sentences.trim().isEmpty()) sugText = "—— 正在为你生成开篇第一句，稍候… ——";
        else sugText = "—— 正在衔接上一句，生成下一句，稍候… ——";
        sugView.setText(sugText);
        sugView.setTextColor(TEXT);
        sugView.setTextSize(sz(15));
        sugView.setLineSpacing(dp(4), 1f);
        sugView.setPadding(dp(12), dp(11), dp(12), dp(11));
        sugView.setBackground(rounded(Theme.bg(), dp(9), LINE));
        LinearLayout.LayoutParams svlp = new LinearLayout.LayoutParams(-1, -2);
        svlp.topMargin = dp(8);
        answerCard.addView(sugView, svlp);

        Button useBtn = new Button(this);
        useBtn.setText("采用这句 ✓");
        useBtn.setTextColor(DARK);
        useBtn.setTextSize(sz(14));
        useBtn.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        useBtn.setBackground(rounded(ACCENT, dp(9), ACCENT));
        LinearLayout.LayoutParams ublp = new LinearLayout.LayoutParams(-1, -2);
        ublp.topMargin = dp(10);
        answerCard.addView(useBtn, ublp);
        useBtn.setOnClickListener(v -> {
            if (book.sug.isEmpty()) {
                AppLog.log(this, AppLog.UI, "采用按钮：当前无现成答案，未本地顶替");
                Toast.makeText(this, "正在生成答案，请稍候，或点下方「换一句 / 重新生成」", Toast.LENGTH_SHORT).show();
                return;
            }
            if (book.sug.startsWith("⚠")) {
                AppLog.log(this, AppLog.UI, "采用按钮拦截 AI 失败提示，未写入正文：" + book.sug);
                Toast.makeText(this, "当前是 AI 失败提示，不能采用，请重新生成", Toast.LENGTH_LONG).show();
                return;
            }
            AppLog.log(this, AppLog.UI, "采用 AI 答案：" + (book.sug.length() > 50 ? book.sug.substring(0, 50) + "…" : book.sug));
            appendSentence(book.sug);
        });

        // ========== 区块 B：写作建议（独立深色卡片） ==========
        LinearLayout adviceCard = new LinearLayout(this);
        adviceCard.setOrientation(LinearLayout.VERTICAL);
        adviceCard.setPadding(dp(14), dp(12), dp(14), dp(12));
        adviceCard.setBackground(rounded(CARD, dp(Theme.R_MD), LINE));
        LinearLayout.LayoutParams ablp = new LinearLayout.LayoutParams(-1, -2);
        ablp.topMargin = dp(14);
        inner.addView(adviceCard, ablp);

        TextView bt = new TextView(this);
        bt.setText("② 写作建议 · 为什么这么写");
        bt.setTextColor(TEXT);
        bt.setTextSize(sz(14));
        bt.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        adviceCard.addView(bt);

        // 建议小节 1：为什么这样写
        TextView whyLabel = new TextView(this);
        whyLabel.setText("为什么这样写");
        whyLabel.setTextColor(ACCENT);
        whyLabel.setTextSize(sz(12));
        whyLabel.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        LinearLayout.LayoutParams wll = new LinearLayout.LayoutParams(-1, -2);
        wll.topMargin = dp(10);
        adviceCard.addView(whyLabel, wll);

        TextView whyView = new TextView(this);
        whyView.setText(book.why.isEmpty() ? "生成 AI 答案后，这里会说明这句的写法思路。" : book.why);
        whyView.setTextColor(SUB);
        whyView.setTextSize(sz(13));
        whyView.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(-1, -2);
        wlp.topMargin = dp(4);
        adviceCard.addView(whyView, wlp);

        // 建议小节 2：写作指导
        TextView tipLabel = new TextView(this);
        tipLabel.setText("写作指导");
        tipLabel.setTextColor(ACCENT);
        tipLabel.setTextSize(sz(12));
        tipLabel.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        LinearLayout.LayoutParams tll = new LinearLayout.LayoutParams(-1, -2);
        tll.topMargin = dp(10);
        adviceCard.addView(tipLabel, tll);

        TextView tipView = new TextView(this);
        tipView.setText(book.tip.isEmpty() ? "这里会给出可套用的改写技巧与下一步方向。" : book.tip);
        tipView.setTextColor(SUB);
        tipView.setTextSize(sz(13));
        tipView.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-1, -2);
        tlp.topMargin = dp(4);
        adviceCard.addView(tipView, tlp);
        }   // 区块 A+B 结束（逐句确认模式下不渲染）

        // ========== 区块 C：手动备用按钮（默认自动生成下一句，此按钮用于换一句或失败后重试） ==========
        Button wholeBtn = new Button(this);
        wholeBtn.setEnabled(!wholeBusy && !confirming);
        wholeBtn.setText(wholeBusy ? "AI 整章生成中…" : confirming ? "逐句改写确认中…" : "AI 一次生成整章正文（逐句改写确认）");
        wholeBtn.setTextColor(wholeBtn.isEnabled() ? DARK : 0xFF8A95A5);
        wholeBtn.setTextSize(sz(14));
        wholeBtn.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        wholeBtn.setBackground(rounded(wholeBtn.isEnabled() ? ACCENT : 0xFF2B3648, dp(9), ACCENT));
        LinearLayout.LayoutParams wblp = new LinearLayout.LayoutParams(-1, -2);
        wblp.topMargin = dp(14);
        inner.addView(wholeBtn, wblp);
        wholeBtn.setOnClickListener(v -> generateWholeChapter(wholeBtn));

        Button nextBtn = null;
        if (!confirming) {
        final Button nbv = new Button(this);
        nextBtn = nbv;
        nbv.setText("↻ 换一句 / 重新生成");
        nbv.setTextColor(ACCENT);
        nbv.setTextSize(sz(13));
        nbv.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        nbv.setBackground(rounded(CARD, dp(9), LINE));
        LinearLayout.LayoutParams nblp = new LinearLayout.LayoutParams(-1, -2);
        nblp.topMargin = dp(14);
        inner.addView(nbv, nblp);
        nbv.setOnClickListener(v -> requestNextSentence(nbv, true));

        // 输入区（非逐句确认模式下显示；AI 答案对照卡与手写框同屏，边看边写）
        if (!book.sug.isEmpty()) {
            TextView sugRef = new TextView(this);
            sugRef.setText("对照 AI 答案（用自己的话改写，或参考它的写法）");
            sugRef.setTextColor(ACCENT);
            sugRef.setTextSize(sz(12));
            sugRef.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            LinearLayout.LayoutParams srp = new LinearLayout.LayoutParams(-1, -2);
            srp.topMargin = dp(14);
            inner.addView(sugRef, srp);

            TextView sugBody = new TextView(this);
            sugBody.setText(book.sug);
            sugBody.setTextColor(0xFFAEB9C7);
            sugBody.setTextSize(sz(13));
            sugBody.setLineSpacing(dp(3), 1f);
            sugBody.setPadding(dp(10), dp(8), dp(10), dp(8));
            sugBody.setBackground(rounded(0xFF1E2734, dp(8), 0xFF3A4757));
            LinearLayout.LayoutParams sblp = new LinearLayout.LayoutParams(-1, -2);
            sblp.topMargin = dp(6);
            inner.addView(sugBody, sblp);
        }

        TextView it = new TextView(this);
        it.setText("或自己写下一句");
        it.setTextColor(TEXT);
        it.setTextSize(sz(14));
        it.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        LinearLayout.LayoutParams itlp = new LinearLayout.LayoutParams(-1, -2);
        itlp.topMargin = dp(14);
        inner.addView(it, itlp);

        EditText input = new EditText(this);
        input.setText(book.draft);
        input.setHint("在这里写出这一句...");
        input.setHintTextColor(0xFF6B7482);
        input.setTextColor(TEXT);
        input.setTextSize(sz(14));
        input.setMinLines(2);
        input.setGravity(Gravity.TOP | Gravity.START);
        input.setPadding(dp(10), dp(8), dp(10), dp(8));
        input.setBackground(rounded(CARD, Theme.R_MD, LINE));
        LinearLayout.LayoutParams ilp2 = new LinearLayout.LayoutParams(-1, -2);
        ilp2.topMargin = dp(6);
        inner.addView(input, ilp2);
        input.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) scrollToBottom();
        });

        Button doneBtn = new Button(this);
        doneBtn.setText("✓ 写好了，接下一句");
        doneBtn.setTextColor(DARK);
        doneBtn.setTextSize(sz(14));
        doneBtn.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        doneBtn.setBackground(rounded(ACCENT, Theme.R_MD, ACCENT));
        LinearLayout.LayoutParams dblp = new LinearLayout.LayoutParams(-1, -2);
        dblp.topMargin = dp(8);
        inner.addView(doneBtn, dblp);
        doneBtn.setOnClickListener(v -> {
            String txt = input.getText().toString().trim();
            if (txt.isEmpty()) { Toast.makeText(this, "先写一句，或点“采用这句”", Toast.LENGTH_SHORT).show(); return; }
            AppLog.log(this, AppLog.UI, "作者自行写下一句：" + (txt.length() > 50 ? txt.substring(0, 50) + "…" : txt));
            appendSentence(txt);
            input.setText("");
            hideKeyboard(input);
        });
        }   // 手动输入区结束（逐句确认模式下不渲染）

        TextView stat = new TextView(this);
        int chars = 0, lines = 0;
        if (!cur.sentences.trim().isEmpty()) { lines = cur.sentences.split("\n").length; chars = cur.sentences.replace("\n", "").length(); }
        stat.setText("本章 " + lines + " 句 · " + chars + " 字  ·  长按正文清空本章");
        stat.setTextColor(SUB);
        stat.setTextSize(sz(12));
        LinearLayout.LayoutParams stlp = new LinearLayout.LayoutParams(-1, -2);
        stlp.topMargin = dp(8);
        inner.addView(stat, stlp);

        // 章末提示（逐句确认模式下隐藏，避免中途切章打断确认）
        if (!confirming) {
        Button endCh = new Button(this);
        endCh.setText("完成本章 → 写下一章");
        endCh.setTextColor(DARK);
        endCh.setTextSize(sz(13));
        endCh.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        endCh.setBackground(rounded(ACCENT, Theme.R_MD, ACCENT));
        LinearLayout.LayoutParams eclp = new LinearLayout.LayoutParams(-1, -2);
        eclp.topMargin = dp(10);
        inner.addView(endCh, eclp);
        endCh.setOnClickListener(v -> {
            if (book.activeChapter < book.textChapters.length - 1) {
                AppLog.log(this, AppLog.UI, "完成本章，切换到第 " + (book.activeChapter + 2) + " 章");
                book.activeChapter++;
                book.draft = ""; book.sug = ""; book.why = ""; book.tip = "";
                autoContinue = false;
                save();
                render();
            } else {
                Toast.makeText(this, "已是最后一章——预览全书看看吧", Toast.LENGTH_SHORT).show();
            }
        });
        }

        // 进入成书页自动生成：空章自动出开篇首句；写完/采用一句后自动衔接生成下一句，无需手动点按钮
        if (!confirming && !autoFirstBusy && book.sug.isEmpty()) {
            final Button nb = nextBtn;
            boolean needFirst = cur.sentences.trim().isEmpty();
            boolean needContinue = !needFirst && autoContinue;
            if (needFirst || needContinue) {
                nextBtn.postDelayed(new Runnable() {
                    @Override public void run() {
                        if (autoFirstBusy || book.sug != null && !book.sug.isEmpty()) return;
                        if (book.textChapters == null || book.activeChapter < 0
                                || book.activeChapter >= book.textChapters.length) return;
                        AppState.TextChapter c = book.textChapters[book.activeChapter];
                        if (c == null) return;
                        if (c.sentences.trim().isEmpty()) {
                            requestNextSentence(nb, false);
                        } else if (autoContinue) {
                            autoContinue = false;
                            requestNextSentence(nb, false);
                        }
                    }
                }, 250);
            }
        }
    }

    /** 去掉整章文本里可能夹带的标题行、markdown 代码块与围栏，只保留正文 */
    private String stripWholeChapter(String text) {
        if (text == null) return "";
        String t = text.trim();
        StringBuilder sb = new StringBuilder();
        boolean inCode = false;
        for (String raw : t.split("\n")) {
            String line = raw.trim();
            if (line.isEmpty()) { if (sb.length() > 0) sb.append("\n"); continue; }
            if (line.startsWith("```")) { inCode = !inCode; continue; }
            if (inCode) continue;
            if (line.matches("^第\\s*\\d+\\s*章.*$")) continue;   // 跳过“第N章”标题行
            if (line.startsWith("#")) continue;                   // 跳过 markdown 标题
            if (line.startsWith("**") && line.endsWith("**")) {  // 去掉整行加粗标题
                line = line.substring(2, line.length() - 2).trim();
                if (line.matches("^第\\s*\\d+\\s*章.*$")) continue;
            }
            sb.append(line);
        }
        return sb.toString().trim();
    }

    /** 成书页滚动到底部（逐句确认后定位到改写卡片） */
    private void scrollToBottom() {
        if (bookScroll != null) bookScroll.post(() -> bookScroll.fullScroll(ScrollView.FOCUS_DOWN));
    }

    /** AI 一次生成整章正文（保证连贯），随后逐句放出展示 */
    private void generateWholeChapter(final Button btn) {
        if (wholeBusy) return;
        if (book == null || book.textChapters == null || book.activeChapter < 0) return;
        if (!AppState.get().settings.thirdPartyReady()) {
            Toast.makeText(this, "请先在「AI 设置」填入 API Key 与模型", Toast.LENGTH_LONG).show();
            return;
        }
        wholeBusy = true;
        if (btn != null) { btn.setEnabled(false); btn.setText("AI 整章生成中…"); }
        AppLog.log(this, AppLog.GEN, "AI 一次生成整章正文（第 " + (book.activeChapter + 1) + " 章）");
        AiService.generateChapterOnce(this, book, new AiService.Callback() {
            @Override public void onResult(String content) {
                wholeBusy = false;
                String text = stripWholeChapter(content);
                if (text.isEmpty()) {
                    AppLog.log(MainActivity.this, AppLog.AI_ERR, "整章返回为空，未写入正文");
                    Toast.makeText(MainActivity.this, "AI 未返回正文，请重试", Toast.LENGTH_LONG).show();
                    render();
                    return;
                }
                AppState.TextChapter cur2 = book.textChapters[book.activeChapter];
                if (cur2 == null) {
                    book.textChapters[book.activeChapter] = new AppState.TextChapter(planTitle(book.plans, book.activeChapter));
                    cur2 = book.textChapters[book.activeChapter];
                }
                book.sug = ""; book.why = ""; book.tip = ""; book.draft = "";
                book.updatedAt = System.currentTimeMillis();
                save();
                // 整章一次生成 → 逐句改写确认：先不写正文，逐句确认时写入
                ArrayList<String> ls = new ArrayList<>();
                for (String l : text.split("\n")) if (!l.trim().isEmpty()) ls.add(l.trim());
                if (ls.isEmpty()) {
                    Toast.makeText(MainActivity.this, "AI 未返回正文，请重试", Toast.LENGTH_LONG).show();
                    render();
                    return;
                }
                revealLines = ls;
                revealCount = 0;
                rewriteDraft = "";
                AppLog.log(MainActivity.this, AppLog.GEN, "整章生成完成，共 " + ls.size() + " 句，进入逐句改写确认");
                afterSkillCheck("整章生成", text);
                render();
                scrollToBottom();
            }
            @Override public void onError(String msg) {
                wholeBusy = false;
                AppLog.log(MainActivity.this, AppLog.AI_ERR, "整章生成失败，未覆盖正文：" + msg);
                Toast.makeText(MainActivity.this, "AI 整章生成失败：" + msg, Toast.LENGTH_LONG).show();
                render();
            }
        });
    }

    /** 逐句改写确认：用改写后的文本确认当前句，写入正文并放出下一句。 */
    private void confirmRewrite(EditText box) {
        if (revealLines == null || revealCount < 0 || revealCount >= revealLines.size()) return;
        String text = box == null ? "" : box.getText().toString().trim();
        if (text.isEmpty()) text = revealLines.get(revealCount); // 未改写则用 AI 原句
        appendConfirmedSentence(text);
        revealCount++;
        if (revealCount >= revealLines.size()) {
            // 整章确认完成
            int total = revealCount;
            revealLines = null; revealCount = -1; rewriteDraft = "";
            AppLog.log(MainActivity.this, AppLog.GEN, "整章逐句改写确认完成，共 " + total + " 句已写入正文");
            render();
            scrollToBottom();
            Toast.makeText(MainActivity.this, "本章已按你的改写完成（共 " + total + " 句）", Toast.LENGTH_LONG).show();
            afterSkillCheck("整章改写完成", chapterTextForCheck());
            return;
        }
        rewriteDraft = "";
        render();
        scrollToBottom();
    }

    /** 用 AI 原句直接确认当前句（不改写）。 */
    private void acceptAiSentence() {
        if (revealLines == null || revealCount < 0 || revealCount >= revealLines.size()) return;
        appendConfirmedSentence(revealLines.get(revealCount));
        revealCount++;
        if (revealCount >= revealLines.size()) {
            int total = revealCount;
            revealLines = null; revealCount = -1; rewriteDraft = "";
            AppLog.log(MainActivity.this, AppLog.GEN, "整章逐句确认完成（全部采用 AI 原句），共 " + total + " 句");
            render();
            scrollToBottom();
            Toast.makeText(MainActivity.this, "本章已生成完毕（共 " + total + " 句）", Toast.LENGTH_LONG).show();
            afterSkillCheck("整章确认完成", chapterTextForCheck());
            return;
        }
        rewriteDraft = "";
        render();
        scrollToBottom();
    }

    /** 取当前章正文，供 Skill 质检脚本读（通过 SKILL_TEXT_FILE 传路径） */
    private String chapterTextForCheck() {
        try {
            if (book == null || book.textChapters == null) return "";
            if (book.activeChapter < 0 || book.activeChapter >= book.textChapters.length) return "";
            AppState.TextChapter tc = book.textChapters[book.activeChapter];
            return tc == null || tc.sentences == null ? "" : tc.sentences;
        } catch (Exception e) {
            return "";
        }
    }

    /** 生成完一段就交给 Skill 自动化：跑闸门脚本，不通过就提示，结论会带进下一次 AI 请求 */
    private void afterSkillCheck(String scene, String text) {
        if (!SkillPipeline.enabled(this)) return;
        SkillPipeline.trigger(this, scene, text, runs -> {
            int fail = 0, ok = 0;
            for (SkillPipeline.Run r : runs) {
                if (r.skipped) continue;
                if (r.code == 0) ok++; else fail++;
            }
            if (fail > 0) {
                Toast.makeText(this, "Skill 质检未通过 " + fail + " 项，问题已记下，下一轮生成会自动规避（详情在 AI 设置 → Skill 自动化）",
                        Toast.LENGTH_LONG).show();
            } else if (ok > 0) {
                Toast.makeText(this, "Skill 质检通过：" + ok + " 个脚本", Toast.LENGTH_SHORT).show();
            }
        });
    }

    /** 把确认后的句子写入正文（第 1 句覆盖旧正文，之后逐句追加）。 */
    private void appendConfirmedSentence(String text) {
        if (book == null || book.textChapters == null || book.activeChapter < 0) return;
        AppState.TextChapter c = book.textChapters[book.activeChapter];
        if (c == null) {
            book.textChapters[book.activeChapter] = new AppState.TextChapter(planTitle(book.plans, book.activeChapter));
            c = book.textChapters[book.activeChapter];
        }
        if (revealCount == 0) c.sentences = ""; // 整章重写：首句确认时清空旧正文
        if (c.sentences.trim().isEmpty()) c.sentences = text;
        else c.sentences = c.sentences.trim() + "\n" + text;
        c.sentences = c.sentences.replaceAll("\n+", "\n");
        book.updatedAt = System.currentTimeMillis();
        AppLog.log(this, AppLog.GEN, "已确认第 " + (revealCount + 1) + " 句并写入正文：" + truncateForLog(text));
        save();
    }

    private String truncateForLog(String s) {
        if (s == null) return "";
        return s.length() > 60 ? s.substring(0, 60) + "…" : s;
    }

    /** 生成逐句答案；manual=true 为用户手动点击，false 为进入成书页自动生成首句。 */
    private void requestNextSentence(Button nextBtn, boolean manual) {
        if (book == null || book.textChapters == null || book.activeChapter < 0) return;
        final String prev = lastText();
        final String history = chapterHistory();
        final String context = buildWritingContext();
        final boolean first = prev.isEmpty();
        final AppState.Settings cfg = AppState.get().settings;
        if (manual) AppLog.log(this, AppLog.UI, "手动点击「换一句 / 重新生成」（" + (first ? "开篇首句" : "续写") + "）");
        else AppLog.log(this, AppLog.GEN, "自动生成" + (first ? "开篇第一句" : "下一句"));
        if (nextBtn != null) {
            nextBtn.setText("AI 思考中…");
            nextBtn.setEnabled(false);
        }
        autoFirstBusy = true;
        AiService.nextSentence(this, prev, history, context, cfg.aiStyle, cfg.sentenceLen, null, new AiService.Callback() {
            @Override public void onResult(String content) {
                autoFirstBusy = false;
                autoContinue = false;  // 答案已展示，停止自动续推；待用户采用/自写后再开启
                // 纯第三方通道：完全采用大模型返回，不用本地模板补写、改写或顶替
                String[] tri = parseAiTriple(content);
                if (tri != null) {
                    book.sug = tri[0];
                    book.why = tri[1];
                    book.tip = tri[2];
                    AppLog.log(MainActivity.this, AppLog.AI_RES,
                            "第三方结果原样采用｜句子=" + book.sug
                                    + "\n为什么=" + (book.why.isEmpty() ? "（AI 未提供）" : book.why)
                                    + "\n指导=" + (book.tip.isEmpty() ? "（AI 未提供）" : book.tip));
                } else {
                    // AI 未按三段格式输出：整段原文作为答案，理由/指导留空，不套用本地模板
                    book.sug = content == null ? "" : content.trim();
                    book.why = "";
                    book.tip = "";
                    AppLog.log(MainActivity.this, AppLog.AI,
                            "第三方返回未识别出【句子/为什么/指导】分段，已整段原样展示，未套用本地模板");
                }
                save(); render();
            }
            @Override public void onError(String msg) {
                autoFirstBusy = false;
                autoContinue = false;  // 失败后不再自动重试，由用户手动点备用按钮重试
                // 失败或未配置 Key：明确提示，不静默用本地句子顶替，已写正文保持不动
                book.sug = "⚠ AI 调用失败，本次未生成新句子：" + msg;
                book.why = "";
                book.tip = "";
                AppLog.log(MainActivity.this, AppLog.AI_ERR,
                        "第三方逐句失败，未覆盖答案区、未使用本地模板顶替：" + msg);
                Toast.makeText(MainActivity.this, "AI 调用失败：" + msg + "\n请检查 Key、模型名与网络后重试",
                        Toast.LENGTH_LONG).show();
                save(); render();
            }
        });
    }

    private void appendSentence(String txt) {
        if (txt == null || txt.trim().isEmpty()) return;
        if (book.textChapters == null || book.activeChapter < 0
                || book.activeChapter >= book.textChapters.length) return;
        AppState.TextChapter cur = book.textChapters[book.activeChapter];
        if (cur == null) { book.textChapters[book.activeChapter] = new AppState.TextChapter("第" + (book.activeChapter + 1) + "章"); cur = book.textChapters[book.activeChapter]; }
        if (cur.sentences.trim().isEmpty()) cur.sentences = txt.trim();
        else cur.sentences = cur.sentences + "\n" + txt.trim();
        book.sug = ""; book.why = ""; book.tip = ""; book.draft = "";
        book.updatedAt = System.currentTimeMillis();
        autoContinue = true;  // 写完/采用一句后，自动衔接生成下一句
        save();
        render();
    }

    private String lastText() {
        if (book.textChapters == null || book.activeChapter < 0
                || book.activeChapter >= book.textChapters.length
                || book.textChapters[book.activeChapter] == null) return "";
        String s = book.textChapters[book.activeChapter].sentences.trim();
        if (s.isEmpty()) return "";
        String[] lines = s.split("\n");
        return lines[lines.length - 1].trim();
    }

    /** 本章已写正文（取最近 6 句，供 AI 保持上下文衔接） */
    private String chapterHistory() {
        if (book.textChapters == null || book.activeChapter < 0
                || book.activeChapter >= book.textChapters.length
                || book.textChapters[book.activeChapter] == null) return "";
        String s = book.textChapters[book.activeChapter].sentences.trim();
        if (s.isEmpty()) return "";
        String[] lines = s.split("\n");
        int from = Math.max(0, lines.length - 6);
        StringBuilder sb = new StringBuilder();
        for (int i = from; i < lines.length; i++) {
            if (lines[i].trim().isEmpty()) continue;
            if (sb.length() > 0) sb.append("\n");
            sb.append(lines[i].trim());
        }
        return sb.toString();
    }

    /** 汇总作品背景（书名/流派/创意/大纲/本章细纲），作为 AI 生成的依据 */
    private String buildWritingContext() {
        StringBuilder sb = new StringBuilder();
        String title = book.displayTitle();
        sb.append("书名：").append(title).append("\n");
        String genreDesc = buildGenreDesc();
        if (!genreDesc.isEmpty()) {
            sb.append("作品定位：").append(genreDesc).append("\n");
            sb.append("【硬性要求】正文写作必须严格遵循上述流派的套路、爽点、节奏、人物范式与读者期待，不得偏离流派风格；融合多个流派时以第一个为主、其余为辅，避免不伦不类。\n");
        }
        AppState.Idea idea = (book.ideas != null && book.ideaIdx >= 0 && book.ideaIdx < book.ideas.length)
                ? book.ideas[book.ideaIdx] : null;
        if (idea != null) {
            if (!idea.core.isEmpty()) sb.append("核心创意：").append(idea.core).append("\n");
            if (!idea.mc.isEmpty()) sb.append("主角设定：").append(idea.mc).append("\n");
            if (!idea.jin.isEmpty()) sb.append("金手指：").append(idea.jin).append("\n");
            if (!idea.sell.isEmpty()) sb.append("卖点：").append(idea.sell).append("\n");
            if (!idea.hook.isEmpty()) sb.append("开篇钩子：").append(idea.hook).append("\n");
        }
        if (book.outline != null) {
            if (!book.outline.core.isEmpty()) sb.append("核心设定：").append(book.outline.core).append("\n");
            if (!book.outline.roles.isEmpty()) sb.append("主要角色：").append(book.outline.roles).append("\n");
            if (!book.outline.mainline.isEmpty()) sb.append("主线脉络：").append(book.outline.mainline).append("\n");
            if (!book.outline.conflict.isEmpty()) sb.append("核心冲突：").append(book.outline.conflict).append("\n");
            if (!book.outline.ending.isEmpty()) sb.append("结局方向：").append(book.outline.ending).append("\n");
        }
        if (book.plans != null && book.activeChapter >= 0 && book.activeChapter < book.plans.length) {
            AppState.ChapterPlan p = book.plans[book.activeChapter];
            sb.append("本章细纲：目标 ").append(p.goal)
              .append("；事件 ").append(p.events)
              .append("；出场 ").append(p.roles)
              .append("；钩子 ").append(p.hook).append("\n");
        }
        return sb.toString().trim();
    }

    /**
     * 解析大模型返回的三段式：【句子】/【为什么】/【指导】。
     * 返回 [sug, why, tip]；句子缺失时返回 null，调用方将整段原文原样展示，不套用本地模板。
     */
    private String[] parseAiTriple(String content) {
        if (content == null || content.trim().isEmpty()) return null;
        String sug = "", why = "", tip = "";
        String cur = "";
        for (String raw : content.split("\n")) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            String tag = null, body = line;
            if (line.startsWith("【句子】") || line.startsWith("【下一句】") || line.startsWith("句子：") || line.startsWith("句子:")) {
                tag = "sug"; body = stripLabel(line, new String[]{"【句子】", "【下一句】", "句子：", "句子:"});
            } else if (line.startsWith("【为什么】") || line.startsWith("为什么：") || line.startsWith("为什么:")) {
                tag = "why"; body = stripLabel(line, new String[]{"【为什么】", "为什么：", "为什么:"});
            } else if (line.startsWith("【指导】") || line.startsWith("写作指导：") || line.startsWith("指导：") || line.startsWith("指导:")) {
                tag = "tip"; body = stripLabel(line, new String[]{"【指导】", "写作指导：", "指导：", "指导:"});
            }
            if (tag != null) {
                cur = tag;
                if (tag.equals("sug")) sug = body;
                else if (tag.equals("why")) why = body;
                else tip = body;
            } else if (!cur.isEmpty()) {
                if (cur.equals("sug")) sug += " " + line;
                else if (cur.equals("why")) why += " " + line;
                else tip += " " + line;
            }
        }
        if (sug.trim().isEmpty()) return null;
        return new String[]{sug.trim(), why.trim(), tip.trim()};
    }

    private String stripLabel(String line, String[] labels) {
        for (String lb : labels) {
            if (line.startsWith(lb)) return line.substring(lb.length()).trim();
        }
        return line;
    }

    /** 解析大模型返回的三个开题创意；解析不出任何有效书名时返回 null。 */
    private AppState.Idea[] parseAiIdeas(String genreName, String content) {
        if (content == null || content.trim().isEmpty()) return null;
        ArrayList<AppState.Idea> out = new ArrayList<>();
        String title = "", core = "", mc = "", jin = "", sell = "", hook = "";
        String curField = null;
        boolean inBlock = false;
        for (String raw : content.split("\n")) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            if (line.startsWith("【创意") || line.startsWith("创意") || line.startsWith("### 创意") || line.startsWith("## 创意")
                    || line.startsWith("【方案") || line.startsWith("方案") || line.startsWith("### 方案") || line.startsWith("## 方案")
                    || line.matches("^[123][.、)）].*")) {
                if (inBlock && !title.isEmpty()) {
                    out.add(new AppState.Idea(genreName, cleanTitle(title), core, mc, jin, sell, hook));
                }
                title = core = mc = jin = sell = hook = "";
                curField = null;
                inBlock = true;
                continue;
            }
            if (!inBlock) continue;
            if (line.startsWith("书名")) {
                curField = "title";
                title = stripField(line, new String[]{"书名：", "书名:", "【书名】"});
            } else if (line.startsWith("核心")) {
                curField = "core";
                core = stripField(line, new String[]{"核心：", "核心:", "【核心】"});
            } else if (line.startsWith("主角")) {
                curField = "mc";
                mc = stripField(line, new String[]{"主角：", "主角:", "【主角】"});
            } else if (line.startsWith("金手指")) {
                curField = "jin";
                jin = stripField(line, new String[]{"金手指：", "金手指:", "【金手指】"});
            } else if (line.startsWith("卖点")) {
                curField = "sell";
                sell = stripField(line, new String[]{"卖点：", "卖点:", "【卖点】"});
            } else if (line.startsWith("开篇钩子") || line.startsWith("钩子")) {
                curField = "hook";
                hook = stripField(line, new String[]{"开篇钩子：", "开篇钩子:", "钩子：", "钩子:", "【钩子】"});
            } else if (curField != null) {
                if (curField.equals("title")) title += " " + line;
                else if (curField.equals("core")) core += " " + line;
                else if (curField.equals("mc")) mc += " " + line;
                else if (curField.equals("jin")) jin += " " + line;
                else if (curField.equals("sell")) sell += " " + line;
                else hook += " " + line;
            }
        }
        if (inBlock && !title.isEmpty()) {
            out.add(new AppState.Idea(genreName, cleanTitle(title), core, mc, jin, sell, hook));
        }
        return out.isEmpty() ? null : out.toArray(new AppState.Idea[0]);
    }

    private String stripField(String line, String[] labels) {
        for (String lb : labels) if (line.startsWith(lb)) return line.substring(lb.length()).trim();
        return line;
    }

    private String cleanTitle(String t) {
        if (t == null) return "";
        String s = t.trim();
        if (s.startsWith("《")) s = s.substring(1);
        if (s.endsWith("》")) s = s.substring(0, s.length() - 1);
        return s.trim();
    }

    /** 解析大模型返回的大纲（六行格式）；书名缺失则视为解析失败。 */
    private AppState.Outline parseAiOutline(String content) {
        if (content == null || content.trim().isEmpty()) return null;
        String title = "", core = "", roles = "", mainline = "", volumes = "", conflict = "", ending = "";
        String curField = null;
        for (String raw : content.split("\n")) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            if (line.startsWith("书名")) {
                curField = "title";
                title = stripField(line, new String[]{"书名：", "书名:", "【书名】"});
            } else if (line.startsWith("核心设定")) {
                curField = "core";
                core = stripField(line, new String[]{"核心设定：", "核心设定:", "【核心设定】"});
            } else if (line.startsWith("主要角色")) {
                curField = "roles";
                roles = stripField(line, new String[]{"主要角色：", "主要角色:", "【主要角色】"});
            } else if (line.startsWith("主线脉络")) {
                curField = "mainline";
                mainline = stripField(line, new String[]{"主线脉络：", "主线脉络:", "【主线脉络】"});
            } else if (line.startsWith("分卷规划")) {
                curField = "volumes";
                volumes = stripField(line, new String[]{"分卷规划：", "分卷规划:", "【分卷规划】"});
            } else if (line.startsWith("核心冲突")) {
                curField = "conflict";
                conflict = stripField(line, new String[]{"核心冲突：", "核心冲突:", "【核心冲突】"});
            } else if (line.startsWith("结局方向")) {
                curField = "ending";
                ending = stripField(line, new String[]{"结局方向：", "结局方向:", "【结局方向】"});
            } else if (curField != null) {
                if (curField.equals("title")) title += " " + line;
                else if (curField.equals("core")) core += " " + line;
                else if (curField.equals("roles")) roles += " " + line;
                else if (curField.equals("mainline")) mainline += " " + line;
                else if (curField.equals("volumes")) volumes += " " + line;
                else if (curField.equals("conflict")) conflict += " " + line;
                else ending += " " + line;
            }
        }
        title = cleanTitle(title);
        if (title.isEmpty() && core.trim().isEmpty()) return null;
        AppState.Outline o = new AppState.Outline();
        o.title = title; o.core = core.trim(); o.roles = roles.trim(); o.mainline = mainline.trim();
        o.volumes = volumes.trim(); o.conflict = conflict.trim(); o.ending = ending.trim();
        return o;
    }

    /** 解析大模型返回的逐章细纲（第N章｜目标：…｜事件：…｜出场：…｜钩子：…）；有效章节不足 1 章视为失败。 */
    private AppState.ChapterPlan[] parseAiPlans(String content, int expected) {
        if (content == null || content.trim().isEmpty()) return null;
        ArrayList<AppState.ChapterPlan> out = new ArrayList<>();
        for (String raw : content.split("\n")) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            int no = -1;
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("第\\s*(\\d+)\\s*章").matcher(line);
            if (m.find()) {
                try { no = Integer.parseInt(m.group(1)); } catch (Exception e) { no = -1; }
            }
            if (no <= 0) continue;
            String title = fieldOf(line, "标题");
            String goal = fieldOf(line, "目标");
            String events = fieldOf(line, "事件");
            String roles = fieldOf(line, "出场");
            String hook = fieldOf(line, "钩子");
            if (goal.isEmpty() && events.isEmpty() && hook.isEmpty()) continue;
            AppState.ChapterPlan p = new AppState.ChapterPlan(no);
            p.title = title; p.goal = goal; p.events = events; p.roles = roles; p.hook = hook;
            out.add(p);
        }
        if (out.isEmpty()) return null;
        // 按章号排序去重
        out.sort((a, b) -> a.no - b.no);
        ArrayList<AppState.ChapterPlan> dedup = new ArrayList<>();
        for (AppState.ChapterPlan p : out) {
            if (dedup.isEmpty() || dedup.get(dedup.size() - 1).no != p.no) dedup.add(p);
        }
        return dedup.toArray(new AppState.ChapterPlan[0]);
    }

    /** 取第 k 章的 AI 标题；无标题时回退「第N章」 */
    private String planTitle(AppState.ChapterPlan[] plans, int k) {
        if (plans != null && k >= 0 && k < plans.length && plans[k] != null
                && plans[k].title != null && !plans[k].title.trim().isEmpty())
            return plans[k].title.trim();
        return "第" + (k + 1) + "章";
    }

    /** 第 k 章细纲是否没有 AI 标题 */
    private boolean plansTitleEmpty(AppState.ChapterPlan[] plans, int k) {
        return plans == null || k < 0 || k >= plans.length || plans[k] == null
                || plans[k].title == null || plans[k].title.trim().isEmpty();
    }

    private String fieldOf(String line, String key) {
        String[] prefixes;
        if (key.equals("目标")) {
            prefixes = new String[]{"剧情目标：", "剧情目标:", "目标：", "目标:", "【剧情目标】", "【目标】"};
        } else {
            prefixes = new String[]{key + "：", key + ":", "【" + key + "】"};
        }
        int i = -1, len = 0;
        for (String p : prefixes) {
            int k = line.indexOf(p);
            if (k >= 0) { i = k; len = p.length(); break; }
        }
        if (i < 0) return "";
        int j = line.indexOf("｜", i + len);
        if (j < 0) j = line.indexOf("|", i + len);
        if (j < 0) j = line.indexOf("，", i + len);
        if (j < 0) j = line.length();
        return line.substring(i + len, j).trim();
    }

    // ---------- 预览全书 ----------
    private void showPreview(AppState.Book b) {
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(10), dp(16), dp(16));
        sv.addView(box);
        LinearLayout old = pageBox;
        old.removeAllViews();
        old.addView(sv);
        headerTitle.setText("预览 · " + b.displayTitle());

        Button backBtn = new Button(this);
        backBtn.setText("← 返回写作");
        backBtn.setTextColor(ACCENT);
        backBtn.setTextSize(sz(13));
        backBtn.setBackground(rounded(CARD, Theme.R_MD, LINE));
        box.addView(backBtn);
        backBtn.setOnClickListener(v -> render());

        TextView title = new TextView(this);
        title.setText("《" + b.displayTitle() + "》");
        title.setTextColor(TEXT);
        title.setTextSize(sz(20));
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        title.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-1, -2);
        tlp.topMargin = dp(12);
        box.addView(title, tlp);

        TextView meta = new TextView(this);
        int done = 0; int all = 0; int chars = 0;
        if (b.textChapters != null) {
            all = b.textChapters.length;
            for (AppState.TextChapter c : b.textChapters) {
                if (c == null) continue;
                if (!c.sentences.trim().isEmpty()) done++;
                chars += c.sentences.replace("\n", "").length();
            }
        }
        meta.setText("共 " + all + " 章 · 已写 " + done + " 章 · " + chars + " 字  ·  笔名：" + state.settings.penName);
        meta.setTextColor(SUB);
        meta.setTextSize(sz(12));
        meta.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(-1, -2);
        mlp.topMargin = dp(6);
        box.addView(meta, mlp);

        if (b.textChapters != null) {
            for (int i = 0; i < b.textChapters.length; i++) {
                AppState.TextChapter c = b.textChapters[i];
                if (c == null || c.sentences.trim().isEmpty()) continue;
                TextView chTitle = new TextView(this);
                String pvTitle = (c.title == null || c.title.trim().isEmpty()) ? "" : c.title.trim();
                chTitle.setText("第 " + (i + 1) + " 章" + (pvTitle.isEmpty() ? "" : " · " + pvTitle));
                chTitle.setTextColor(ACCENT);
                chTitle.setTextSize(sz(15));
                chTitle.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
                LinearLayout.LayoutParams ctlp = new LinearLayout.LayoutParams(-1, -2);
                ctlp.topMargin = dp(14);
                box.addView(chTitle, ctlp);
                TextView body = new TextView(this);
                body.setText(c.sentences);
                body.setTextColor(TEXT);
                body.setTextSize(sz(14));
                body.setLineSpacing(dp(5), 1f);
                body.setPadding(dp(10), dp(8), dp(10), dp(8));
                body.setBackground(rounded(CARD, Theme.R_MD, LINE));
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, -2);
                blp.topMargin = dp(6);
                box.addView(body, blp);
            }
        }

        Button readBtn = new Button(this);
        readBtn.setText("📖 阅读模式");
        readBtn.setTextColor(DARK);
        readBtn.setTextSize(sz(13));
        readBtn.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        readBtn.setBackground(rounded(ACCENT, Theme.R_MD, ACCENT));
        LinearLayout.LayoutParams rdl = new LinearLayout.LayoutParams(-1, -2);
        rdl.topMargin = dp(14);
        box.addView(readBtn, rdl);
        readBtn.setOnClickListener(v -> {
            Intent i = new Intent(this, ReaderActivity.class);
            i.putExtra("type", "book");
            i.putExtra("id", 0L);
            startActivity(i);
        });

        Button shareBtn = new Button(this);
        shareBtn.setText("导出全文（复制到剪贴板）");
        shareBtn.setTextColor(DARK);
        shareBtn.setTextSize(sz(13));
        shareBtn.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        shareBtn.setBackground(rounded(ACCENT, Theme.R_MD, ACCENT));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, -2);
        slp.topMargin = dp(10);
        box.addView(shareBtn, slp);
        shareBtn.setOnClickListener(v -> {
            StringBuilder sb = new StringBuilder();
            sb.append("《").append(b.displayTitle()).append("》\n");
            sb.append("笔名：").append(state.settings.penName).append("\n\n");
            if (b.textChapters != null) {
                for (int i = 0; i < b.textChapters.length; i++) {
                    AppState.TextChapter c = b.textChapters[i];
                    if (c == null || c.sentences.trim().isEmpty()) continue;
                    sb.append("第 ").append(i + 1).append(" 章\n\n");
                    sb.append(c.sentences).append("\n\n");
                }
            }
            android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setText(sb.toString());
            Toast.makeText(this, "全文已复制到剪贴板（" + sb.length() + " 字）", Toast.LENGTH_LONG).show();
        });
    }

    // ---------- 工具 ----------
    private TextView sectionTitle(String s) {
        TextView t = Theme.section(this, s);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(Theme.SP_LG);
        t.setLayoutParams(lp);
        return t;
    }

    private TextView small(String s, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(color);
        t.setTextSize(sz(11));
        t.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(Theme.SP_XS);
        t.setLayoutParams(lp);
        return t;
    }

    interface OnTextSave { void save(String v); }

    private EditText editable(String text, String hint, final OnTextSave onSave) {
        EditText et = Theme.input(this, hint, 2);
        // 每张输入卡都带上下间距，避免相邻色块粘连成一片
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(12);
        lp.bottomMargin = dp(2);
        et.setLayoutParams(lp);
        et.setText(text);
        et.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                if (!hasFocus) {
                    onSave.save(et.getText().toString());
                    save();
                }
            }
        });
        return et;
    }

    private EditText editableMulti(String text, String hint, final OnTextSave onSave) {
        EditText et = editable(text, hint, onSave);
        et.setMinLines(4);
        return et;
    }

    private GradientDrawable rounded(int fill, int r, int stroke) {
        // 卡片用玻璃渐变，其它容器用纯色；一律不描边、不加阴影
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

    private void hideKeyboard(View v) {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
    }

    /** 统一间距换算：全 App 硬编码的 dp 值乘以 SPACE，整体拉开呼吸感 */
    /** 成长面板里的统计小格：半透明底 + 大数字 + 小标签 */
    private LinearLayout statCell(String label, String value, boolean first) {
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setBackground(rounded(0x22FFFFFF, dp(Theme.R_SM), 0));
        cell.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
        if (!first) lp.leftMargin = dp(12);
        cell.setLayoutParams(lp);

        TextView v = new TextView(this);
        v.setText(value);
        v.setTextColor(0xFFFFFFFF);
        v.setTextSize(sz(17));
        v.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        cell.addView(v);

        TextView l = new TextView(this);
        l.setText(label);
        l.setTextColor(0xCCFFFFFF);
        l.setTextSize(sz(11));
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(-1, -2);
        llp.topMargin = dp(3);
        cell.addView(l, llp);
        return cell;
    }

    /** 分段选择项（模式切换 / 分类）：选中=渐变实底白字，未选=浅底描边 */
    private void applySegStyle(TextView tv, boolean sel) {
        if (sel) {
            tv.setTextColor(0xFFFFFFFF);
            tv.setBackground(Theme.grad(this, Theme.R_SM, 0));
            tv.setElevation(0);
        } else {
            tv.setTextColor(TEXT);
            tv.setBackground(rounded(Theme.bg(), dp(Theme.R_SM), Theme.bg()));
            tv.setElevation(0);
        }
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP,
                v * Theme.SPACE, getResources().getDisplayMetrics());
    }

    private void installCrashHandler() {
        final Thread.UncaughtExceptionHandler def = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread t, Throwable e) {
                try {
                    StringBuilder sb = new StringBuilder();
                    sb.append("TIME=").append(System.currentTimeMillis()).append("\n");
                    sb.append("THREAD=").append(t.getName()).append("\n");
                    sb.append("MSG=").append(e.toString()).append("\n");
                    for (StackTraceElement el : e.getStackTrace()) {
                        sb.append("  at ").append(el.toString()).append("\n");
                    }
                    java.io.File dir = new java.io.File(getExternalFilesDir(null), "logs");
                    if (dir != null) {
                        if (!dir.exists()) dir.mkdirs();
                        java.io.File f = new java.io.File(dir, "crash.txt");
                        java.io.FileWriter w = new java.io.FileWriter(f, false);
                        w.write(sb.toString());
                        w.close();
                    }
                    try {
                        AppLog.log(MainActivity.this, AppLog.SYS, "运行崩溃：" + e.toString());
                    } catch (Throwable ignored2) { }
                } catch (Throwable ignored) { }
                if (def != null) def.uncaughtException(t, e);
                else System.exit(1);
            }
        });
    }

    /** 弹出用户编辑对话框：修改昵称、头像 */
    private static final int REQUEST_PICK_AVATAR = 1001;

    private void showUserEditDialog(android.widget.ImageView avatarView, TextView nameView) {
        String[] items = {"修改昵称", "从图库选择头像", "恢复默认头像", "取消"};
        new Theme.DialogBuilder(this)
            .setTitle("账号设置")
            .setItems(items, (d, which) -> {
                if (which == 0) {
                    // 修改昵称
                    android.widget.EditText et = new android.widget.EditText(this);
                    AccountManager.Account acc = AccountManager.getCurrentAccount(this);
                    String oldName = acc != null ? (acc.nickname.isEmpty() ? acc.username : acc.nickname) : "";
                    et.setText(oldName);
                    new Theme.DialogBuilder(this)
                        .setTitle("修改昵称")
                        .setView(et)
                        .setPositiveButton("保存", (d2, w) -> {
                            String newName = et.getText().toString().trim();
                            if (newName.isEmpty()) return;
                            AccountManager.updateNickname(this, newName);
                            nameView.setText(newName);
                            Toast.makeText(this, "昵称已更新", Toast.LENGTH_SHORT).show();
                        })
                        .setNegativeButton("取消", null)
                        .show();
                } else if (which == 1) {
                    // 从图库选择头像
                    Intent pickIntent = new Intent(Intent.ACTION_PICK);
                    pickIntent.setType("image/*");
                    startActivityForResult(pickIntent, REQUEST_PICK_AVATAR);
                } else if (which == 2) {
                    // 恢复默认头像
                    AccountManager.updateAvatar(this, "");
                    avatarView.setImageResource(R.mipmap.ic_launcher);
                    Toast.makeText(this, "头像已恢复默认", Toast.LENGTH_SHORT).show();
                }
            })
            .show();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_PICK_COVER && resultCode == RESULT_OK && data != null) {
            if (data.getData() != null && pendingCoverBookId != null) {
                saveCoverFromUri(data.getData(), pendingCoverBookId);
            }
            pendingCoverBookId = null;
            return;
        }
        if (requestCode == REQUEST_PICK_AVATAR && resultCode == RESULT_OK && data != null) {
            try {
                android.net.Uri uri = data.getData();
                if (uri == null) return;
                // 把图片读到内存
                java.io.InputStream is = getContentResolver().openInputStream(uri);
                android.graphics.Bitmap raw = android.graphics.BitmapFactory.decodeStream(is);
                is.close();
                // 弹出裁剪预览对话框
                showAvatarCropDialog(raw);
            } catch (Exception e) {
                Toast.makeText(this, "选择图片失败：" + e.getMessage(), Toast.LENGTH_SHORT).show();
            }
        }
    }

    /** 弹出头像裁剪预览对话框 */
    private void showAvatarCropDialog(android.graphics.Bitmap rawBmp) {
        final android.graphics.Bitmap src = rawBmp;
        // 对话框布局
        android.widget.FrameLayout container = new android.widget.FrameLayout(this);
        container.setBackgroundColor(0xFF000000);

        // 图片显示
        final android.widget.ImageView imageView = new android.widget.ImageView(this);
        imageView.setImageBitmap(src);
        imageView.setScaleType(android.widget.ImageView.ScaleType.MATRIX);
        container.addView(imageView, new android.widget.FrameLayout.LayoutParams(-1, -1));

        // 对话框
        final android.app.Dialog dialog = new android.app.Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen);

        // 圆形裁剪框蒙版
        android.view.View mask = new android.view.View(this) {
            @Override
            protected void onDraw(android.graphics.Canvas canvas) {
                super.onDraw(canvas);
                int w = getWidth();
                int h = getHeight();
                int cx = w / 2;
                int cy = h / 2;
                int radius = Math.min(w, h) / 3;

                android.graphics.Paint paint = new android.graphics.Paint();
                paint.setColor(0xAA000000);
                paint.setStyle(android.graphics.Paint.Style.FILL);

                // 画四个矩形，中间圆形镂空
                canvas.drawRect(0, 0, w, cy - radius, paint);
                canvas.drawRect(0, cy + radius, w, h, paint);
                canvas.drawRect(0, cy - radius, cx - radius, cy + radius, paint);
                canvas.drawRect(cx + radius, cy - radius, w, cy + radius, paint);

                // 画圆形边框
                paint.setStyle(android.graphics.Paint.Style.STROKE);
                paint.setColor(0xFFFFFFFF);
                paint.setStrokeWidth(dp(2));
                canvas.drawCircle(cx, cy, radius, paint);
            }
        };
        container.addView(mask, new android.widget.FrameLayout.LayoutParams(-1, -1));

        // 底部按钮
        android.widget.LinearLayout btnBar = new android.widget.LinearLayout(this);
        btnBar.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        btnBar.setGravity(android.view.Gravity.CENTER);
        btnBar.setPadding(dp(16), dp(16), dp(16), dp(24));
        android.widget.Button cancelBtn = new android.widget.Button(this);
        cancelBtn.setText("取消");
        cancelBtn.setOnClickListener(v -> dialog.dismiss());
        android.widget.Button okBtn = new android.widget.Button(this);
        okBtn.setText("确认使用");
        btnBar.addView(cancelBtn, new android.widget.LinearLayout.LayoutParams(0, -2, 1f));
        btnBar.addView(okBtn, new android.widget.LinearLayout.LayoutParams(0, -2, 1f));
        container.addView(btnBar, new android.widget.FrameLayout.LayoutParams(-1, -2, android.view.Gravity.BOTTOM));

        // 布局完成后初始化图片矩阵
        container.post(new Runnable() {
            @Override
            public void run() {
                int w = container.getWidth();
                int h = container.getHeight();
                if (w == 0 || h == 0) return;

                // 计算初始缩放：让图片填满整个屏幕，居中
                float scale = Math.max((float) w / src.getWidth(), (float) h / src.getHeight());
                final android.graphics.Matrix matrix = new android.graphics.Matrix();
                matrix.postScale(scale, scale);
                // 居中偏移
                float dx = (w - src.getWidth() * scale) / 2;
                float dy = (h - src.getHeight() * scale) / 2;
                matrix.postTranslate(dx, dy);
                imageView.setImageMatrix(matrix);

                // 拖动 + 缩放
                final float[] lastTouch = new float[2];
                final float[] lastDist = new float[1];
                okBtn.setOnClickListener(v -> {
                    // 用屏幕上圆形框的两个角，反向变换回原图坐标
                    int r = Math.min(w, h) / 3;
                    float[] topLeft = new float[]{w / 2f - r, h / 2f - r};
                    float[] bottomRight = new float[]{w / 2f + r, h / 2f + r};
                    android.graphics.Matrix inverse = new android.graphics.Matrix();
                    matrix.invert(inverse);
                    inverse.mapPoints(topLeft);
                    inverse.mapPoints(bottomRight);

                    int cropX = (int) topLeft[0];
                    int cropY = (int) topLeft[1];
                    int cropW = (int) (bottomRight[0] - topLeft[0]);
                    int cropH = (int) (bottomRight[1] - topLeft[1]);

                    // 边界检查
                    cropX = Math.max(0, Math.min(cropX, src.getWidth() - cropW));
                    cropY = Math.max(0, Math.min(cropY, src.getHeight() - cropH));
                    cropW = Math.min(cropW, src.getWidth() - cropX);
                    cropH = Math.min(cropH, src.getHeight() - cropY);

                    AppLog.log(MainActivity.this, AppLog.SYS, "裁剪区域: x=" + cropX + " y=" + cropY + " w=" + cropW + " h=" + cropH);

                    android.graphics.Bitmap cropped = android.graphics.Bitmap.createBitmap(src, cropX, cropY, cropW, cropH);
                    try {
                        java.io.File avatarDir = new java.io.File(getFilesDir(), "avatars");
                        if (!avatarDir.exists()) avatarDir.mkdirs();
                        java.io.File avatarFile = new java.io.File(avatarDir, "avatar.jpg");
                        java.io.FileOutputStream fos = new java.io.FileOutputStream(avatarFile);
                        cropped.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, fos);
                        fos.close();
                        AccountManager.updateAvatar(MainActivity.this, avatarFile.getAbsolutePath());
                        AppLog.log(MainActivity.this, AppLog.SYS, "头像已保存: " + avatarFile.getAbsolutePath());
                        Toast.makeText(MainActivity.this, "头像已更新", Toast.LENGTH_SHORT).show();
                        render();
                        AppLog.log(MainActivity.this, AppLog.SYS, "render() 已调用，刷新首页");
                    } catch (Exception e) {
                        Toast.makeText(MainActivity.this, "保存失败：" + e.getMessage(), Toast.LENGTH_SHORT).show();
                    }
                    dialog.dismiss();
                });

                imageView.setOnTouchListener((v, ev) -> {
                    switch (ev.getActionMasked()) {
                        case android.view.MotionEvent.ACTION_DOWN:
                            lastTouch[0] = ev.getX();
                            lastTouch[1] = ev.getY();
                            return true;
                        case android.view.MotionEvent.ACTION_POINTER_DOWN:
                            if (ev.getPointerCount() == 2) {
                                float ddx = ev.getX(0) - ev.getX(1);
                                float ddy = ev.getY(0) - ev.getY(1);
                                lastDist[0] = (float) Math.sqrt(ddx * ddx + ddy * ddy);
                            }
                            return true;
                        case android.view.MotionEvent.ACTION_MOVE:
                            if (ev.getPointerCount() == 1) {
                                float tdx = ev.getX() - lastTouch[0];
                                float tdy = ev.getY() - lastTouch[1];
                                matrix.postTranslate(tdx, tdy);
                                imageView.setImageMatrix(matrix);
                                lastTouch[0] = ev.getX();
                                lastTouch[1] = ev.getY();
                            } else if (ev.getPointerCount() == 2) {
                                float sdx = ev.getX(0) - ev.getX(1);
                                float sdy = ev.getY(0) - ev.getY(1);
                                float dist = (float) Math.sqrt(sdx * sdx + sdy * sdy);
                                if (lastDist[0] > 0) {
                                    float scaleFactor = dist / lastDist[0];
                                    matrix.postScale(scaleFactor, scaleFactor, ev.getX(), ev.getY());
                                    imageView.setImageMatrix(matrix);
                                }
                                lastDist[0] = dist;
                            }
                            return true;
                        case android.view.MotionEvent.ACTION_UP:
                        case android.view.MotionEvent.ACTION_POINTER_UP:
                            lastDist[0] = 0;
                            return true;
                    }
                    return false;
                });
            }
        });

        dialog.setContentView(container);
        dialog.show();
    }

    /** 设置圆形头像 */
    private void setCircularAvatar(android.widget.ImageView iv, AccountManager.Account acc) {
        android.graphics.Bitmap bmp = null;
        if (acc != null && acc.avatarPath != null && !acc.avatarPath.isEmpty()) {
            try {
                bmp = android.graphics.BitmapFactory.decodeFile(acc.avatarPath);
            } catch (Exception e) {
                bmp = null;
            }
        }
        if (bmp == null) {
            // 用默认图标转成圆形
            android.graphics.drawable.Drawable d = getDrawable(R.mipmap.ic_launcher);
            bmp = android.graphics.Bitmap.createBitmap(d.getIntrinsicWidth(), d.getIntrinsicHeight(), android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Canvas canvas = new android.graphics.Canvas(bmp);
            d.setBounds(0, 0, canvas.getWidth(), canvas.getHeight());
            d.draw(canvas);
        }
        // 圆形裁剪
        int size = Math.min(bmp.getWidth(), bmp.getHeight());
        android.graphics.Bitmap output = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas canvas = new android.graphics.Canvas(output);
        android.graphics.Paint paint = new android.graphics.Paint();
        paint.setAntiAlias(true);
        canvas.drawARGB(0, 0, 0, 0);
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint);
        paint.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SRC_IN));
        // 居中裁剪原图
        int x = (bmp.getWidth() - size) / 2;
        int y = (bmp.getHeight() - size) / 2;
        canvas.drawBitmap(bmp, x, y, paint);
        iv.setImageBitmap(output);
        iv.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
    }
}
