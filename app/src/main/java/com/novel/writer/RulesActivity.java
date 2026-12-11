package com.novel.writer;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 平台投稿规则页：番茄小说 / 起点中文网 / 书旗小说 / 飞卢小说网。
 * 页面主体始终展示内置的结构化现行规则（核心门槛速览 + 分节说明）；
 * 后台抓取指定的具体规则文章做补充校验：抓回 FAQ 目录导航、动态空页或内容过短时自动丢弃，
 * 回退内置规则，不再把官网菜单目录当作正文展示。纯原生控件动态构建，不使用 WebView。
 */
public class RulesActivity extends Activity {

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

    private RuleData.Platform[] platforms;
    private LinearLayout root;
    private LinearLayout container;

    // 抓取校验状态：0=加载中 1=有效已更新 2=目录/动态页/失败，回退内置
    private int[] fetchStatus;
    private String[] fetchedText;
    private String[] fetchedTime;
    private boolean[] expanded;

    // 规则来源标注：哪家被 AI 更新 / 联网核对过（徽标 + 总览统计）
    private String[] ruleLabel;
    private String[] ruleTime;
    private boolean discovering = false;
    private boolean aiBusy = false;
    private int aiCursor = 0;
    private int aiTotal = 0;
    private int aiDone = 0;
    private final java.util.ArrayList<Integer> aiQueue = new java.util.ArrayList<>();

    private final Handler main = new Handler(Looper.getMainLooper());
    private boolean fetching = false;
    private String filter = "全部";
    private String lastSyncLabel = "";
    private final java.util.ArrayList<LinearLayout> cards = new java.util.ArrayList<>();
    private TextView summaryInfo;
    private TextView refreshAllBtn;
    private final Runnable autoTick = new Runnable() {
        @Override public void run() {
            if (!isFinishing() && !fetching && autoUpdate) startFetch();
        }
    };
    /** 页面停留时的自动刷新间隔 */
    private static final long AUTO_REFRESH_MS = 30 * 60 * 1000L;
    /** 缓存超过这个时间，进页面就自动联网更新 */
    private static final long STALE_MS = 30 * 60 * 1000L;
    private boolean autoUpdate = true;
    private boolean autoAi = false;
    private long lastSyncMs = 0L;
    private TextView updHint;
    private TextView aiAllBtn;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AppLog.init(this);
        AppState.load(this);
        applyTheme();
        Theme.applyStatusBar(this);
        AppLog.log(this, AppLog.UI, "进入平台投稿规则页");

        reloadPlatforms();
        fetchStatus = new int[platforms.length];
        fetchedText = new String[platforms.length];
        fetchedTime = new String[platforms.length];
        expanded = new boolean[platforms.length];
        ruleLabel = new String[platforms.length];
        ruleTime = new String[platforms.length];
        for (int i = 0; i < expanded.length; i++) expanded[i] = i == 0;

        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0x00000000);
        root.setPadding(0, Theme.statusBarHeight(this), 0, 0);
        setContentView(Theme.shell(this, root));

        loadCache();
        render();
        maybeAutoUpdate();
    }

    @Override
    protected void onResume() {
        super.onResume();
        AppState.load(this);
        applyTheme();
        Theme.applyStatusBar(this);
        setContentView(Theme.shell(this, root));
        render();
    }

    @Override
    protected void onDestroy() {
        main.removeCallbacks(autoTick);
        super.onDestroy();
    }

    private void render() {
        applyTheme();
        Theme.applyStatusBar(this);
        root.removeAllViews();
        root.addView(buildHeader());

        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setVerticalScrollBarEnabled(false);
        container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(dp(16), dp(10), dp(16), dp(24));
        sv.addView(container);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        buildFilterBar();
        buildSummaryBar();
        buildUpdateBar();
        cards.clear();
        for (int i = 0; i < platforms.length; i++) {
            if (matchFilter(i)) buildPlatformCard(i);
        }
        if (cards.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("该分类下暂无平台，试试切回「全部」。");
            empty.setTextColor(SUB);
            empty.setTextSize(sz(13));
            LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(-1, -2);
            elp.topMargin = dp(24);
            empty.setGravity(Gravity.CENTER);
            container.addView(empty, elp);
        }
        Theme.unifyButtons(root);
    }

    private View buildHeader() {
        LinearLayout h = Theme.pageHeader(this, "投稿规则",
                "内置 " + RuleData.all().length + " 家 · 自动联网核对 · AI 更新规则", v -> finish());

        return h;
    }

    private boolean matchFilter(int idx) {
        if ("全部".equals(filter)) return true;
        return platforms[idx].hasTag(filter);
    }

    /** 顶部筛选栏：横向滚动的分类 chip，选中态用主色实心 */
    private void buildFilterBar() {
        android.widget.HorizontalScrollView hsv = new android.widget.HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        hsv.setClipToPadding(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(16), dp(2), dp(16), dp(2));
        for (final String f : RuleData.FILTERS) {
            boolean on = f.equals(filter);
            TextView chip = new TextView(this);
            chip.setText(f);
            chip.setTextSize(sz(12));
            chip.setTypeface(Typeface.DEFAULT, on ? Typeface.BOLD : Typeface.NORMAL);
            chip.setGravity(Gravity.CENTER);
            chip.setTextColor(on ? DARK : TEXT);
            chip.setBackground(on
                    ? Theme.grad(this, Theme.R_MD, 0)
                    : Theme.bg(this, Theme.accentSoft(), Theme.R_MD, 0));
            chip.setPadding(dp(14), dp(7), dp(14), dp(7));
            chip.setOnClickListener(v -> { filter = f; render(); });
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-2, -2);
            clp.rightMargin = dp(8);
            row.addView(chip, clp);
        }
        hsv.addView(row);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(-1, -2);
        hlp.topMargin = dp(4);
        container.addView(hsv, hlp);
    }

    /** 汇总条：平台总数 / 已联网核对数量 / 最近同步时间，右侧一键全部刷新 */
    private void buildSummaryBar() {
        int synced = 0;
        for (int i = 0; i < platforms.length; i++) if (fetchStatus[i] == 1) synced++;
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(14), dp(10), dp(12), dp(10));
        bar.setBackground(Theme.glassSoft(this, Theme.R_LG));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, -2);
        blp.topMargin = dp(8);
        bar.setLayoutParams(blp);

        summaryInfo = new TextView(this);
        int aiN = 0;
        for (int i = 0; i < platforms.length; i++) if (ruleLabel[i] != null && ruleLabel[i].contains("AI")) aiN++;
        summaryInfo.setText("共 " + platforms.length + " 家 · 已联网核对 " + synced
                + (aiN > 0 ? " · AI 更新 " + aiN + " 家" : "")
                + (fetching ? "（更新中…）" : "") + " · "
                + (lastSyncLabel.isEmpty() ? "尚未同步" : lastSyncLabel));
        summaryInfo.setTextColor(SUB);
        summaryInfo.setTextSize(sz(11));
        summaryInfo.setLineSpacing(dp(2), 1f);
        bar.addView(summaryInfo, new LinearLayout.LayoutParams(0, -2, 1f));

        refreshAllBtn = new TextView(this);
        refreshAllBtn.setText(fetching ? "更新中…" : "立即更新");
        refreshAllBtn.setTextSize(sz(12));
        refreshAllBtn.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        refreshAllBtn.setTextColor(DARK);
        refreshAllBtn.setGravity(Gravity.CENTER);
        refreshAllBtn.setMinHeight(dp(34));
        refreshAllBtn.setPadding(dp(16), dp(8), dp(16), dp(8));
        refreshAllBtn.setBackground(Theme.grad(this, Theme.R_MD, 0));
        refreshAllBtn.setClickable(true);
        refreshAllBtn.setOnClickListener(v -> startFetch());
        bar.addView(refreshAllBtn);
        container.addView(bar);
    }

    /** 读本地缓存：进页面先显示上次同步结果，再后台刷新，不用等网络 */
    private void loadCache() {
        android.content.SharedPreferences sp = getSharedPreferences("rule_cache", MODE_PRIVATE);
        lastSyncLabel = sp.getString("last_sync", "");
        lastSyncMs = sp.getLong("last_sync_ms", 0L);
        autoUpdate = sp.getBoolean("auto_update", true);
        autoAi = sp.getBoolean("auto_ai", false);
        for (int i = 0; i < platforms.length; i++) {
            String key = "t_" + platforms[i].name;
            String text = sp.getString(key, null);
            String time = sp.getString(key + "_u", null);
            if (text != null && text.length() > 0) {
                fetchedText[i] = text;
                fetchedTime[i] = time;
                fetchStatus[i] = 1;
            }
        }
        syncLabels();
    }

    /** 从规则覆盖里读出「来源 + 时间」标注 */
    private void syncLabels() {
        if (ruleLabel == null || ruleLabel.length != platforms.length) {
            ruleLabel = new String[platforms.length];
            ruleTime = new String[platforms.length];
        }
        for (int i = 0; i < platforms.length; i++) {
            RuleStore.Override ov = RuleStore.loadOverride(this, platforms[i].name);
            ruleLabel[i] = ov == null ? "" : ov.source;
            ruleTime[i] = ov == null ? "" : ov.time;
        }
    }

    /** 进入页面：缓存过期就自动联网更新，没过期也后台静默核对一次 */
    private void maybeAutoUpdate() {
        if (!autoUpdate) {
            Toast.makeText(this, "自动更新已关闭，可点「立即更新」手动核对", Toast.LENGTH_SHORT).show();
            return;
        }
        long now = System.currentTimeMillis();
        boolean stale = lastSyncMs <= 0 || now - lastSyncMs >= STALE_MS;
        if (stale && lastSyncMs > 0) {
            Toast.makeText(this, "缓存已 " + agoLabel(now - lastSyncMs) + "，正在自动联网更新…",
                    Toast.LENGTH_SHORT).show();
        }
        startFetch();
    }

    private static String agoLabel(long ms) {
        long min = ms / 60000;
        if (min < 60) return Math.max(1, min) + " 分钟前";
        long h = min / 60;
        if (h < 24) return h + " 小时前";
        return (h / 24) + " 天前";
    }

    private void saveCache(int idx) {
        android.content.SharedPreferences sp = getSharedPreferences("rule_cache", MODE_PRIVATE);
        android.content.SharedPreferences.Editor e = sp.edit();
        e.putString("t_" + platforms[idx].name, fetchedText[idx]);
        e.putString("t_" + platforms[idx].name + "_u", fetchedTime[idx]);
        e.putString("last_sync", lastSyncLabel);
        e.putLong("last_sync_ms", lastSyncMs);
        e.putBoolean("auto_update", autoUpdate);
        e.putBoolean("auto_ai", autoAi);
        e.apply();
    }

    /** 更新方式行：自动更新 / AI 更新规则 / 发现更多平台 / 上次同步时间 */
    private void buildUpdateBar() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
        rlp.topMargin = dp(8);
        container.addView(row, rlp);

        // 第二行：平台发现（不限内置 10 家）
        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        row2.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams r2lp = new LinearLayout.LayoutParams(-1, -2);
        r2lp.topMargin = dp(6);
        container.addView(row2, r2lp);

        TextView find = navChip(discovering ? "检索中…" : "发现更多平台", !discovering);
        row2.addView(find, new LinearLayout.LayoutParams(-2, -2));
        find.setOnClickListener(v -> discoverFromPool());

        TextView aiFind = navChip("AI 找更多平台", aiReady() && !discovering);
        LinearLayout.LayoutParams aflp = new LinearLayout.LayoutParams(-2, -2);
        aflp.leftMargin = dp(8);
        row2.addView(aiFind, aflp);
        aiFind.setOnClickListener(v -> aiDiscover());

        TextView hint = new TextView(this);
        String tgtNow = AppState.get().settings.targetPlatform;
        hint.setText(platforms.length + " 家"
                + (tgtNow == null || tgtNow.trim().isEmpty()
                    ? " · 点卡片可设投稿目标" : " · 目标：" + tgtNow.trim()));
        hint.setTextColor(SUB);
        hint.setTextSize(sz(10));
        hint.setGravity(Gravity.END);
        row2.addView(hint, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView auto = navChip("自动更新 " + (autoUpdate ? "开" : "关"), autoUpdate);
        row.addView(auto, new LinearLayout.LayoutParams(-2, -2));
        auto.setOnClickListener(v -> {
            autoUpdate = !autoUpdate;
            getSharedPreferences("rule_cache", MODE_PRIVATE).edit()
                    .putBoolean("auto_update", autoUpdate).apply();
            AppLog.log(this, AppLog.CFG, "投稿规则自动更新：" + (autoUpdate ? "开" : "关"));
            Toast.makeText(this, autoUpdate ? "已开启：进页面与每 30 分钟自动联网更新" : "已关闭自动更新",
                    Toast.LENGTH_SHORT).show();
            render();
        });

        boolean ready = aiReady();
        String aiLabel = aiBusy ? "AI 更新中 " + aiDone + "/" + aiTotal
                : (ready ? "AI 更新规则" : "AI 未配置");
        TextView ai = navChip(aiLabel, ready && !aiBusy);
        LinearLayout.LayoutParams ailp = new LinearLayout.LayoutParams(-2, -2);
        ailp.leftMargin = dp(8);
        row.addView(ai, ailp);
        aiAllBtn = ai;
        ai.setOnClickListener(v -> {
            if (!ready) {
                Toast.makeText(this, "未配置第三方 AI。到「AI 设置」填好提供方与 Key，就能让 AI 直接更新这家平台的规则",
                        Toast.LENGTH_LONG).show();
                return;
            }
            aiUpdateAll();
        });

        TextView autoAiChip = navChip("AI 自动 " + (autoAi ? "开" : "关"), autoAi);
        LinearLayout.LayoutParams aailp = new LinearLayout.LayoutParams(-2, -2);
        aailp.leftMargin = dp(8);
        row.addView(autoAiChip, aailp);
        autoAiChip.setOnClickListener(v -> {
            if (!aiReady()) {
                Toast.makeText(this, "未配置 AI，先在「AI 设置」填好提供方与 Key", Toast.LENGTH_LONG).show();
                return;
            }
            autoAi = !autoAi;
            getSharedPreferences("rule_cache", MODE_PRIVATE).edit().putBoolean("auto_ai", autoAi).apply();
            AppLog.log(this, AppLog.CFG, "AI 自动更新规则：" + (autoAi ? "开" : "关"));
            Toast.makeText(this, autoAi ? "已开启：每次联网核对后自动用 AI 更新规则" : "已关闭 AI 自动更新规则",
                    Toast.LENGTH_SHORT).show();
            render();
        });

        TextView sync = new TextView(this);
        sync.setText(lastSyncMs > 0
                ? "上次同步 " + agoLabel(System.currentTimeMillis() - lastSyncMs)
                : "尚未同步");
        sync.setTextColor(SUB);
        sync.setTextSize(sz(10));
        sync.setGravity(Gravity.END);
        row.addView(sync, new LinearLayout.LayoutParams(0, -2, 1f));
    }

    /** 小圆角胶囊标签 */
    private TextView navChip(String label, boolean on) {
        TextView chip = new TextView(this);
        chip.setText(label);
        chip.setTextSize(sz(11));
        chip.setGravity(Gravity.CENTER);
        chip.setPadding(dp(12), dp(6), dp(12), dp(6));
        chip.setTextColor(on ? DARK : SUB);
        chip.setBackground(on ? Theme.grad(this, Theme.R_MD, 0)
                : Theme.bg(this, Theme.withAlpha(Theme.sub(), 24), Theme.R_MD, 0));
        return chip;
    }

    // ===== 平台装配 / 规则覆盖 =====

    /** 内置 + 已发现平台 + 规则覆盖，重新拼装平台列表 */
    private void reloadPlatforms() {
        java.util.ArrayList<RuleData.Platform> list = new java.util.ArrayList<>();
        for (RuleData.Platform p : RuleData.all()) list.add(p);
        for (RuleData.Platform p : RuleStore.loadExtra(this)) {
            boolean dup = false;
            for (RuleData.Platform e : list) if (e.name.equals(p.name)) { dup = true; break; }
            if (!dup) list.add(p);
        }
        java.util.ArrayList<RuleData.Platform> out = new java.util.ArrayList<>();
        for (RuleData.Platform p : list) {
            RuleStore.Override ov = RuleStore.loadOverride(this, p.name);
            out.add(ov == null ? p : RuleStore.applyOverride(p, ov));
        }
        platforms = out.toArray(new RuleData.Platform[0]);
    }

    /** 平台数量变化后扩容并行状态数组，保留旧值 */
    private void growState() {
        int n = platforms.length;
        if (fetchStatus != null && fetchStatus.length == n) {
            syncLabels();
            return;
        }
        int old = fetchStatus == null ? 0 : fetchStatus.length;
        int[] fs = new int[n];
        String[] ft = new String[n], tm = new String[n], lb = new String[n], lt = new String[n];
        boolean[] ex = new boolean[n];
        for (int i = 0; i < Math.min(old, n); i++) {
            fs[i] = fetchStatus[i]; ft[i] = fetchedText[i]; tm[i] = fetchedTime[i];
            ex[i] = expanded[i]; lb[i] = ruleLabel[i]; lt[i] = ruleTime[i];
        }
        if (old == 0) ex[0] = true;
        fetchStatus = fs; fetchedText = ft; fetchedTime = tm;
        expanded = ex; ruleLabel = lb; ruleTime = lt;
        syncLabels();
    }

    // ===== AI 更新规则 =====

    private boolean aiReady() {
        try {
            return AppState.get().settings.thirdPartyReady();
        } catch (Exception e) {
            return false;
        }
    }

    private static final String AI_RULE_SYS =
            "你是网文平台的编辑与作者服务助手。请给出该平台当前对作者的真实投稿与签约要求，"
          + "覆盖：投稿方式与入口、签约门槛、全勤与全勤奖、分成与稿费结算、更新要求与字数、常见坑与注意事项。"
          + "只输出一个 JSON 对象，不要 markdown 代码块，不要任何解释文字。格式："
          + "{\"points\":[\"一句话门槛\",\"一句话门槛\",\"一句话门槛\"],"
          + "\"sections\":[{\"title\":\"投稿方式\",\"body\":\"60~200字说明\"}]}。"
          + "points 给 3~5 条，每条不超过 60 字；sections 给 4~6 节，title 用「投稿方式」「签约门槛」「全勤与福利」「分成与稿费」「更新要求」「注意事项」这类短语。"
          + "有官网原文时严格以原文为准，原文没写到的细节写「以官网当期公示为准」，不要编造具体金额档位与编辑联系方式。";

    /** 全部平台按需用 AI 更新规则（覆盖原生内置速查） */
    private void aiUpdateAll() {
        if (!aiReady()) {
            Toast.makeText(this, "未配置 AI，请先到「AI 设置」填写", Toast.LENGTH_LONG).show();
            return;
        }
        if (aiBusy) {
            Toast.makeText(this, "AI 正在更新中（" + aiDone + "/" + aiTotal + "）…", Toast.LENGTH_SHORT).show();
            return;
        }
        java.util.List<Integer> todo = new java.util.ArrayList<>();
        for (int i = 0; i < platforms.length; i++) {
            boolean has = ruleLabel[i] != null && ruleLabel[i].length() > 0;
            boolean empty = platforms[i].sections == null || platforms[i].sections.length == 0;
            if (!has || empty) todo.add(i);
        }
        if (todo.isEmpty()) {
            Toast.makeText(this, "每家都已是最新规则，需要重刷可点单家的「AI 更新这家规则」", Toast.LENGTH_LONG).show();
            return;
        }
        aiQueue.clear();
        aiQueue.addAll(todo);
        aiCursor = 0;
        aiTotal = todo.size();
        aiDone = 0;
        aiBusy = true;
        AppLog.log(this, AppLog.AI, "投稿规则 AI 更新排队：" + aiTotal + " 家");
        updateSummary();
        stepAi();
    }

    private void stepAi() {
        if (aiCursor >= aiQueue.size()) {
            aiBusy = false;
            updateSummary();
            Toast.makeText(this, "AI 更新完成：" + aiDone + " / " + aiTotal + " 家", Toast.LENGTH_LONG).show();
            AppLog.log(this, AppLog.AI, "投稿规则 AI 更新完成：" + aiDone + "/" + aiTotal);
            render();
            return;
        }
        final int idx = aiQueue.get(aiCursor++);
        updateSummary();
        aiUpdateOne(idx, () -> { aiDone++; stepAi(); });
    }

    /** 用 AI 生成并写回该平台的结构化规则（points + sections），与联网更新同一套字段 */
    private void aiUpdateOne(final int idx, final Runnable completed) {
        final RuleData.Platform p = platforms[idx];
        final String raw = fetchedText[idx] == null ? "" : fetchedText[idx];
        StringBuilder u = new StringBuilder();
        u.append("平台：").append(p.name).append("\n");
        if (p.intro != null && !p.intro.isEmpty()) u.append("平台简介：").append(p.intro).append("\n");
        if (p.homeUrl != null) u.append("官网：").append(p.homeUrl).append("\n");
        String site = p.fetchUrl == null || p.fetchUrl.isEmpty() ? p.homeUrl : p.fetchUrl;
        if (site != null) u.append("规则/作者页：").append(site).append("\n");
        if (p.tags != null && p.tags.length > 0) u.append("标签：").append(android.text.TextUtils.join("/", p.tags)).append("\n");
        if (p.points != null && p.points.length > 0) {
            u.append("\n内置速查（可能过期，用于校准字段；与官网原文冲突时以原文为准）：\n");
            for (int i = 0; i < Math.min(6, p.points.length); i++) u.append("· ").append(p.points[i]).append("\n");
        }
        u.append("\n官网原文摘录（可能为空，为空时按你的知识给，并写明以官网当期公示为准）：\n");
        u.append(trunc(raw, 3200));
        u.append("\n\n请输出该平台当前的投稿规则 JSON。");

        AppLog.log(this, AppLog.AI_REQ, "投稿规则 AI 更新：" + p.name + "（原文 " + raw.length() + " 字）");
        String[] cfg = ApiClient.resolve(AppState.get().settings);
        ApiClient.chatV2(AI_RULE_SYS, u.toString(), cfg[0], AppState.get().settings.aiApiKey,
                cfg[1], AppState.get().settings.aiProvider, AppState.get().settings.aiHeaders,
                new ApiClient.Callback() {
                    @Override public void onResult(String resp) {
                        RuleStore.Override ov = parseRuleJson(resp);
                        if (ov == null || (ov.points.length == 0 && ov.sections.isEmpty())) {
                            AppLog.log(RulesActivity.this, AppLog.AI_ERR,
                                    "投稿规则 AI 更新解析失败：" + p.name);
                            if (completed != null) completed.run();
                            else Toast.makeText(RulesActivity.this,
                                    "AI 返回内容无法解析，请重试", Toast.LENGTH_LONG).show();
                            return;
                        }
                        ov.source = "AI 更新";
                        ov.time = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(new Date());
                        RuleStore.saveOverride(RulesActivity.this, p.name, ov);
                        AppLog.log(RulesActivity.this, AppLog.AI,
                                "投稿规则 AI 更新已写入：" + p.name + " · 门槛 " + ov.points.length
                                        + " 条 · 分节 " + ov.sections.size() + " 节");
                        reloadPlatforms();
                        syncLabels();
                        if (completed != null) {
                            // 批量：不逐家重建页面，整批完成后统一渲染
                            updateSummary();
                            completed.run();
                            return;
                        }
                        render();
                        Toast.makeText(RulesActivity.this, p.name + " 规则已由 AI 更新", Toast.LENGTH_SHORT).show();
                    }

                    @Override public void onError(final String msg) {
                        runOnUiThread(() -> {
                            AppLog.log(RulesActivity.this, AppLog.AI_ERR,
                                    "投稿规则 AI 更新失败：" + p.name + " · " + msg);
                            if (completed != null) completed.run();
                            else Toast.makeText(RulesActivity.this,
                                    "AI 更新失败：" + msg, Toast.LENGTH_LONG).show();
                        });
                    }
                });
    }

    /** 从 AI 回复里抠出 JSON 并转成规则覆盖 */
    private RuleStore.Override parseRuleJson(String resp) {
        if (resp == null) return null;
        String t = resp.trim();
        int a = t.indexOf('{'), b = t.lastIndexOf('}');
        if (a < 0 || b <= a) return null;
        t = t.substring(a, b + 1);
        try {
            JSONObject o = new JSONObject(t);
            RuleStore.Override ov = new RuleStore.Override();
            JSONArray pts = o.optJSONArray("points");
            if (pts != null) {
                java.util.List<String> l = new java.util.ArrayList<>();
                for (int i = 0; i < pts.length(); i++) {
                    String v = pts.optString(i, "").trim();
                    if (!v.isEmpty()) l.add(v);
                }
                ov.points = l.toArray(new String[0]);
            }
            JSONArray secs = o.optJSONArray("sections");
            if (secs != null) {
                for (int i = 0; i < secs.length(); i++) {
                    JSONObject so = secs.optJSONObject(i);
                    if (so == null) continue;
                    String title = so.optString("title", "").trim();
                    String body = so.optString("body", "").trim();
                    if (title.isEmpty() || body.isEmpty()) continue;
                    if (RuleStore.looksLikeMenu(body)) continue;
                    ov.sections.add(new RuleData.Section(title, body));
                }
            }
            return ov;
        } catch (Exception e) {
            return null;
        }
    }

    // ===== 平台发现：候选池联网核实 + AI 补充 =====

    /** 联网核实候选池里的平台，能抓到作者/规则页的才纳入 */
    private void discoverFromPool() {
        if (discovering || fetching || aiBusy) {
            Toast.makeText(this, "正在忙，稍后再试", Toast.LENGTH_SHORT).show();
            return;
        }
        final java.util.List<RuleData.Platform> pool = RuleStore.candidates();
        java.util.List<RuleData.Platform> todo = new java.util.ArrayList<>();
        for (RuleData.Platform c : pool) if (!platformExists(c.name)) todo.add(c);
        if (todo.isEmpty()) {
            Toast.makeText(this, "候选池里的平台都已经在列表里了，试试「AI 找更多平台」", Toast.LENGTH_LONG).show();
            return;
        }
        discovering = true;
        Toast.makeText(this, "正在核实 " + todo.size() + " 个候选平台…", Toast.LENGTH_SHORT).show();
        final java.util.concurrent.atomic.AtomicInteger left =
                new java.util.concurrent.atomic.AtomicInteger(todo.size());
        final java.util.List<RuleData.Platform> ok =
                java.util.Collections.synchronizedList(new java.util.ArrayList<>());
        for (RuleData.Platform c : todo) {
            Thread t = new Thread(() -> {
                String text = fetchText(c.fetchUrl);
                if (text == null || text.isEmpty()) text = fetchText(c.homeUrl);
                if (text != null && text.length() > 60) ok.add(c);
                if (left.decrementAndGet() == 0) main.post(() -> {
                    discovering = false;
                    if (ok.isEmpty()) {
                        Toast.makeText(this, "这批候选暂时都打不开，可以稍后再试或点「AI 找更多平台」", Toast.LENGTH_LONG).show();
                    } else {
                        addPlatforms(ok);
                    }
                });
            });
            t.setDaemon(true);
            t.start();
        }
    }

    /** 让 AI 列出候选池之外的平台，再逐条联网核实后纳入 */
    private void aiDiscover() {
        if (!aiReady()) {
            Toast.makeText(this, "未配置 AI，请先到「AI 设置」填写", Toast.LENGTH_LONG).show();
            return;
        }
        if (discovering || fetching || aiBusy) {
            Toast.makeText(this, "正在忙，稍后再试", Toast.LENGTH_SHORT).show();
            return;
        }
        discovering = true;
        Toast.makeText(this, "AI 正在找更多投稿平台…", Toast.LENGTH_SHORT).show();
        final String names = existingNames();
        String sys = "你是网文投稿渠道顾问。列出中国大陆仍在正常收稿、有明确作者投稿入口的网络文学平台，"
                + "排除用户已经有的平台。只输出 JSON，不要代码块，不要解释，格式："
                + "{\"platforms\":[{\"emoji\":\"📖\",\"name\":\"平台名\",\"intro\":\"一句话定位\","
                + "\"home\":\"https://官网\",\"fetch\":\"https://作者页或规则页\",\"tags\":[\"男频\"]}]}。"
                + "最多 12 个，按知名度排序；不确定的官网不要编造域名，直接不列。";
        String[] cfg = ApiClient.resolve(AppState.get().settings);
        ApiClient.chatV2(sys, "已有平台：" + names + "\n请给出更多可投稿平台。",
                cfg[0], AppState.get().settings.aiApiKey, cfg[1], AppState.get().settings.aiProvider,
                AppState.get().settings.aiHeaders, new ApiClient.Callback() {
                    @Override public void onResult(String resp) {
                        java.util.List<RuleData.Platform> cand = parsePlatformList(resp);
                        if (cand.isEmpty()) {
                            discovering = false;
                            Toast.makeText(RulesActivity.this, "AI 没给出可用平台，稍后再试", Toast.LENGTH_LONG).show();
                            return;
                        }
                        verifyAndAdd(cand);
                    }

                    @Override public void onError(final String msg) {
                        runOnUiThread(() -> {
                            discovering = false;
                            AppLog.log(RulesActivity.this, AppLog.AI_ERR, "AI 找平台失败：" + msg);
                            Toast.makeText(RulesActivity.this, "AI 找平台失败：" + msg, Toast.LENGTH_LONG).show();
                        });
                    }
                });
    }

    private java.util.List<RuleData.Platform> parsePlatformList(String resp) {
        java.util.List<RuleData.Platform> out = new java.util.ArrayList<>();
        if (resp == null) return out;
        String t = resp.trim();
        int a = t.indexOf('{'), b = t.lastIndexOf('}');
        if (a < 0 || b <= a) return out;
        try {
            JSONObject o = new JSONObject(t.substring(a, b + 1));
            JSONArray arr = o.optJSONArray("platforms");
            if (arr == null) return out;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject po = arr.optJSONObject(i);
                if (po == null) continue;
                String name = po.optString("name", "").trim();
                String fetch = po.optString("fetch", "").trim();
                String home = po.optString("home", "").trim();
                if (name.isEmpty() || (fetch.isEmpty() && home.isEmpty())) continue;
                if (platformExists(name)) continue;
                JSONArray tg = po.optJSONArray("tags");
                String[] tags = new String[tg == null ? 0 : tg.length()];
                for (int k = 0; k < tags.length; k++) tags[k] = tg.optString(k);
                JSONArray srcs = new JSONArray();
                JSONObject so = new JSONObject();
                try {
                    so.put("title", name + " 官方站");
                    so.put("url", home.isEmpty() ? fetch : home);
                    srcs.put(so);
                } catch (Exception ignore) {}
                JSONObject payload = new JSONObject();
                try {
                    payload.put("emoji", po.optString("emoji", "📄"));
                    payload.put("name", name);
                    payload.put("intro", po.optString("intro", ""));
                    payload.put("home", home);
                    payload.put("fetch", fetch.isEmpty() ? home : fetch);
                    payload.put("tags", tg == null ? new JSONArray() : tg);
                    payload.put("points", new JSONArray());
                    payload.put("sections", new JSONArray());
                    payload.put("sources", srcs);
                } catch (Exception ignore) {}
                RuleData.Platform p = RuleStore.fromJson(payload);
                if (p != null) out.add(p);
            }
        } catch (Exception ignore) {}
        return out;
    }

    /** 逐条联网核实 AI 给的平台，只留能打开的 */
    private void verifyAndAdd(final java.util.List<RuleData.Platform> cand) {
        final java.util.concurrent.atomic.AtomicInteger left =
                new java.util.concurrent.atomic.AtomicInteger(cand.size());
        final java.util.List<RuleData.Platform> ok =
                java.util.Collections.synchronizedList(new java.util.ArrayList<>());
        for (RuleData.Platform c : cand) {
            Thread t = new Thread(() -> {
                String text = fetchText(c.fetchUrl);
                if (text == null || text.isEmpty()) text = fetchText(c.homeUrl);
                if (text != null && text.length() > 60) ok.add(c);
                if (left.decrementAndGet() == 0) main.post(() -> {
                    discovering = false;
                    if (ok.isEmpty()) {
                        Toast.makeText(this, "AI 给的平台都没能打开官网，暂不加入", Toast.LENGTH_LONG).show();
                    } else {
                        addPlatforms(ok);
                    }
                });
            });
            t.setDaemon(true);
            t.start();
        }
    }

    /** 追加平台：持久化 + 重装列表 + 重抓规则 */
    private void addPlatforms(java.util.List<RuleData.Platform> adds) {
        java.util.List<RuleData.Platform> extra = RuleStore.loadExtra(this);
        int added = 0;
        StringBuilder sb = new StringBuilder();
        for (RuleData.Platform p : adds) {
            if (platformExists(p.name)) continue;
            boolean dup = false;
            for (RuleData.Platform e : extra) if (e.name.equals(p.name)) { dup = true; break; }
            if (dup) continue;
            extra.add(p);
            added++;
            if (sb.length() > 0) sb.append("、");
            sb.append(p.name);
        }
        if (added == 0) {
            Toast.makeText(this, "没有新增平台", Toast.LENGTH_SHORT).show();
            return;
        }
        RuleStore.saveExtra(this, extra);
        AppLog.log(this, AppLog.UI, "投稿规则新增平台 " + added + " 家：" + sb);
        reloadPlatforms();
        growState();
        render();
        Toast.makeText(this, "已加入 " + added + " 家：" + sb + "（正在抓规则）", Toast.LENGTH_LONG).show();
        main.postDelayed(() -> { if (!isFinishing()) startFetch(); }, 400);
    }

    private boolean platformExists(String name) {
        for (RuleData.Platform p : platforms) if (p.name.equals(name)) return true;
        return false;
    }

    private String existingNames() {
        StringBuilder sb = new StringBuilder();
        for (RuleData.Platform p : platforms) {
            if (sb.length() > 0) sb.append("、");
            sb.append(p.name);
        }
        return sb.toString();
    }

    private static String trunc(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max);
    }

    private void copyRules(int idx) {
        RuleData.Platform p = platforms[idx];
        StringBuilder sb = new StringBuilder();
        sb.append(p.name).append("\n").append(p.intro).append("\n\n【核心门槛】\n");
        for (String pt : p.points) sb.append("· ").append(pt).append("\n");
        for (RuleData.Section sec : p.sections) {
            sb.append("\n").append(sec.title).append("\n").append(sec.body).append("\n");
        }
        if (fetchStatus[idx] == 1 && fetchedText[idx] != null) {
            sb.append("\n【官网原文摘录 ").append(fetchedTime[idx]).append("】\n").append(fetchedText[idx]);
        }
        sb.append("\n\n来源：");
        for (RuleData.Source src : p.sources) sb.append("\n").append(src.title).append(" ").append(src.url);
        android.content.ClipboardManager cm =
                (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        cm.setPrimaryClip(android.content.ClipData.newPlainText(p.name + " 投稿规则", sb.toString()));
        Toast.makeText(this, "已复制到剪贴板", Toast.LENGTH_SHORT).show();
    }

    private void buildPlatformCard(final int idx) {
        final RuleData.Platform p = platforms[idx];
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(rounded(CARD, dp(Theme.R_MD), LINE));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1, -2);
        cp.topMargin = dp(10);
        card.setLayoutParams(cp);

        // 标题行（点击折叠）
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(16), dp(15), dp(16), dp(15));
        TextView emoji = new TextView(this);
        emoji.setText(p.emoji);
        emoji.setTextSize(sz(18));
        head.addView(emoji);
        TextView name = new TextView(this);
        name.setText(p.name);
        name.setTextColor(TEXT);
        name.setTextSize(sz(16));
        name.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(0, -2, 1f);
        nlp.leftMargin = dp(10);
        head.addView(name, nlp);

        boolean synced = fetchStatus[idx] == 1;
        TextView badge = new TextView(this);
        badge.setText(synced ? "已核对" : "内置速查");
        badge.setTextSize(sz(10));
        badge.setTextColor(synced ? ACCENT : SUB);
        badge.setGravity(Gravity.CENTER);
        badge.setPadding(dp(8), dp(3), dp(8), dp(3));
        badge.setBackground(Theme.bg(this,
                synced ? Theme.accentSoft() : Theme.withAlpha(Theme.sub(), 26), Theme.R_SM, 0));
        head.addView(badge);

        TextView arrow = new TextView(this);
        arrow.setText(expanded[idx] ? "▲" : "▼");
        arrow.setTextColor(SUB);
        arrow.setTextSize(sz(12));
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(-2, -2);
        alp.leftMargin = dp(8);
        head.addView(arrow, alp);
        head.setOnClickListener(v -> {
            expanded[idx] = !expanded[idx];
            render();
        });
        card.addView(head);

        // 分类标签单独一行，不和标题抢宽度
        if (p.tags != null && p.tags.length > 0 && expanded[idx]) {
            LinearLayout tagRow = new LinearLayout(this);
            tagRow.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams trlp = new LinearLayout.LayoutParams(-1, -2);
            trlp.leftMargin = dp(16); trlp.rightMargin = dp(16); trlp.topMargin = dp(8);
            for (String tg : p.tags) {
                TextView chip = new TextView(this);
                chip.setText(tg);
                chip.setTextSize(sz(11));
                chip.setTextColor(TEXT);
                chip.setGravity(Gravity.CENTER);
                chip.setPadding(dp(9), dp(3), dp(9), dp(3));
                chip.setBackground(Theme.bg(this, Theme.accentSoft(), Theme.R_SM, 0));
                LinearLayout.LayoutParams clp2 = new LinearLayout.LayoutParams(-2, -2);
                clp2.rightMargin = dp(6);
                tagRow.addView(chip, clp2);
            }
            card.addView(tagRow, trlp);
        }

        final LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setVisibility(expanded[idx] ? View.VISIBLE : View.GONE);
        card.addView(body);

        // 简介
        TextView intro = new TextView(this);
        intro.setText(p.intro);
        intro.setTextColor(SUB);
        intro.setTextSize(sz(12));
        intro.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(-1, -2);
        ilp.leftMargin = dp(14); ilp.rightMargin = dp(14); ilp.bottomMargin = dp(8);
        body.addView(intro, ilp);

        // 核心门槛速览（前置高亮）
        LinearLayout keyBox = new LinearLayout(this);
        keyBox.setOrientation(LinearLayout.VERTICAL);
        keyBox.setBackground(rounded(Theme.blend(CARD, ACCENT, 0.08f), dp(12), LINE));
        LinearLayout.LayoutParams kblp = new LinearLayout.LayoutParams(-1, -2);
        kblp.leftMargin = dp(14); kblp.rightMargin = dp(14); kblp.bottomMargin = dp(4);
        keyBox.setLayoutParams(kblp);
        TextView keyTitle = new TextView(this);
        keyTitle.setText("核心门槛速览");
        keyTitle.setTextColor(ACCENT);
        keyTitle.setTextSize(sz(13));
        keyTitle.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        LinearLayout.LayoutParams ktlp = new LinearLayout.LayoutParams(-1, -2);
        ktlp.leftMargin = dp(12); ktlp.rightMargin = dp(12); ktlp.topMargin = dp(10);
        keyBox.addView(keyTitle, ktlp);
        for (String point : p.points) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            TextView dot = new TextView(this);
            dot.setText("• ");
            dot.setTextColor(ACCENT);
            dot.setTextSize(sz(13));
            row.addView(dot);
            TextView pt = new TextView(this);
            pt.setText(point);
            pt.setTextColor(TEXT);
            pt.setTextSize(sz(13));
            pt.setLineSpacing(dp(4), 1f);
            LinearLayout.LayoutParams ptlp = new LinearLayout.LayoutParams(0, -2, 1f);
            ptlp.rightMargin = dp(12);
            row.addView(pt, ptlp);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
            rlp.leftMargin = dp(12); rlp.rightMargin = dp(12); rlp.topMargin = dp(5);
            keyBox.addView(row, rlp);
        }
        LinearLayout.LayoutParams kblp2 = new LinearLayout.LayoutParams(-1, -2);
        kblp2.bottomMargin = dp(8);
        body.addView(keyBox, kblp2);

        // 规则来源徽标：AI 更新 / 联网核对（写回的分节内容直接展示在下方）
        if (ruleLabel[idx] != null && !ruleLabel[idx].isEmpty()) {
            TextView srcTv = new TextView(this);
            srcTv.setText("规则来源：" + ruleLabel[idx]
                    + (ruleTime[idx] == null || ruleTime[idx].isEmpty() ? "" : " · " + ruleTime[idx]));
            srcTv.setTextColor(Theme.accent2());
            srcTv.setTextSize(sz(11));
            srcTv.setPadding(dp(10), dp(5), dp(10), dp(5));
            srcTv.setBackground(Theme.bg(this, Theme.accentSoft(), Theme.R_SM, 0));
            LinearLayout.LayoutParams srclp = new LinearLayout.LayoutParams(-2, -2);
            srclp.leftMargin = dp(14); srclp.rightMargin = dp(14); srclp.bottomMargin = dp(6);
            body.addView(srcTv, srclp);
        }

        if (aiReady()) {
            final int fi2 = idx;
            TextView again = new TextView(this);
            boolean hasOv = ruleLabel[idx] != null && !ruleLabel[idx].isEmpty();
            again.setText(hasOv ? "✨ AI 重新更新这家规则" : "✨ AI 更新这家规则");
            again.setTextSize(sz(12));
            again.setTextColor(Theme.accent2());
            again.setGravity(Gravity.CENTER);
            again.setPadding(0, dp(9), 0, dp(9));
            again.setBackground(Theme.bg(this, Theme.accentSoft(), Theme.R_SM, 0));
            LinearLayout.LayoutParams aglp = new LinearLayout.LayoutParams(-1, -2);
            aglp.leftMargin = dp(14);
            aglp.rightMargin = dp(14);
            aglp.topMargin = dp(2);
            aglp.bottomMargin = dp(4);
            again.setOnClickListener(v -> {
                if (aiBusy) {
                    Toast.makeText(this, "AI 正在批量更新，稍等一下", Toast.LENGTH_SHORT).show();
                    return;
                }
                Toast.makeText(this, "AI 更新中：" + platforms[fi2].name, Toast.LENGTH_SHORT).show();
                aiUpdateOne(fi2, null);
            });
            body.addView(again, aglp);
        }

        // 内置分节规则（被 AI 更新后这里换成的就是新规则）
        if (p.sections == null || p.sections.length == 0) {
            TextView empty = new TextView(this);
            empty.setText("这家还没有结构化规则：联网核对后点下方「AI 更新这家规则」，或等自动更新写入。");
            empty.setTextColor(SUB);
            empty.setTextSize(sz(12));
            empty.setLineSpacing(dp(3), 1f);
            LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(-1, -2);
            elp.leftMargin = dp(14); elp.rightMargin = dp(14); elp.topMargin = dp(6);
            body.addView(empty, elp);
        }
        for (RuleData.Section sec : p.sections) {
            TextView st = new TextView(this);
            st.setText(sec.title);
            st.setTextColor(ACCENT);
            st.setTextSize(sz(13));
            st.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            LinearLayout.LayoutParams stlp = new LinearLayout.LayoutParams(-1, -2);
            stlp.leftMargin = dp(14); stlp.rightMargin = dp(14); stlp.topMargin = dp(8);
            body.addView(st, stlp);

            TextView sb = new TextView(this);
            sb.setText(sec.body);
            sb.setTextColor(TEXT);
            sb.setTextSize(sz(13));
            sb.setLineSpacing(dp(4), 1f);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, -2);
            slp.leftMargin = dp(14); slp.rightMargin = dp(14); slp.topMargin = dp(3);
            body.addView(sb, slp);
        }

        // 联网校验状态行
        final TextView statusTv = new TextView(this);
        statusTv.setTextSize(sz(11));
        statusTv.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams stslp = new LinearLayout.LayoutParams(-1, -2);
        stslp.leftMargin = dp(14); stslp.rightMargin = dp(14); stslp.topMargin = dp(12);
        body.addView(statusTv, stslp);

        // 官网原文摘录（仅抓取有效时显示）
        final TextView rawTitle = new TextView(this);
        rawTitle.setText("官网规则原文（已去导航，节选）");
        rawTitle.setTextColor(TEXT);
        rawTitle.setTextSize(sz(13));
        rawTitle.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        LinearLayout.LayoutParams rtlp = new LinearLayout.LayoutParams(-1, -2);
        rtlp.leftMargin = dp(14); rtlp.rightMargin = dp(14); rtlp.topMargin = dp(8);
        body.addView(rawTitle, rtlp);

        final TextView rawTv = new TextView(this);
        rawTv.setTextSize(sz(12));
        rawTv.setLineSpacing(dp(3), 1f);
        rawTv.setTextIsSelectable(true);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
        rlp.leftMargin = dp(14); rlp.rightMargin = dp(14); rlp.topMargin = dp(4);
        body.addView(rawTv, rlp);

        applyFetchView(idx, statusTv, rawTitle, rawTv);

        // 来源链接
        for (final RuleData.Source src : p.sources) {
            TextView link = new TextView(this);
            link.setText("· " + src.title);
            link.setTextColor(ACCENT);
            link.setTextSize(sz(12));
            link.setPadding(0, dp(5), 0, 0);
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(-1, -2);
            llp.leftMargin = dp(14); llp.rightMargin = dp(14);
            body.addView(link, llp);
            link.setOnClickListener(v -> openUrl(src.url));
        }

        // 设为投稿目标：选定后这家要点会注入所有 AI 请求（写作/改写/对话/训练）
        final boolean isTarget = p.name.equals(AppState.get().settings.targetPlatform);
        TextView target = new TextView(this);
        target.setText(isTarget ? "✓ 当前投稿目标（内容会自动对齐这家要求）" : "设为我的投稿目标");
        target.setTextSize(sz(12));
        target.setTextColor(isTarget ? DARK : Theme.accent2());
        target.setGravity(Gravity.CENTER);
        target.setPadding(0, dp(10), 0, dp(10));
        target.setBackground(isTarget
                ? Theme.grad(this, Theme.R_SM, 0)
                : Theme.bg(this, Theme.accentSoft(), Theme.R_SM, 0));
        LinearLayout.LayoutParams tglp = new LinearLayout.LayoutParams(-1, -2);
        tglp.leftMargin = dp(14); tglp.rightMargin = dp(14); tglp.topMargin = dp(8);
        target.setOnClickListener(v -> {
            AppState.Settings st = AppState.get().settings;
            st.targetPlatform = isTarget ? "" : p.name;
            AppState.get().save(RulesActivity.this);
            AppLog.log(RulesActivity.this, AppLog.CFG, isTarget
                    ? "取消投稿目标：" + p.name
                    : "投稿目标设为：" + p.name + "（要点注入全部 AI 请求）");
            Toast.makeText(RulesActivity.this, isTarget
                    ? "已取消投稿目标"
                    : "已设为投稿目标，写作与改写会自动对齐「" + p.name + "」的要求", Toast.LENGTH_LONG).show();
            render();
        });
        body.addView(target, tglp);

        TextView copy = new TextView(this);
        copy.setText("复制该平台全部规则");
        copy.setTextSize(sz(12));
        copy.setTextColor(ACCENT);
        copy.setGravity(Gravity.CENTER);
        copy.setPadding(0, dp(10), 0, dp(10));
        copy.setBackground(Theme.bg(this, Theme.accentSoft(), Theme.R_SM, 0));
        LinearLayout.LayoutParams clp3 = new LinearLayout.LayoutParams(-1, -2);
        clp3.leftMargin = dp(14); clp3.rightMargin = dp(14); clp3.topMargin = dp(6);
        final int fi = idx;
        copy.setOnClickListener(v -> copyRules(fi));
        body.addView(copy, clp3);

        Button openHome = new Button(this);
        openHome.setText("打开作家后台官网");
        openHome.setTextColor(DARK);
        openHome.setTextSize(sz(13));
        openHome.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        openHome.setAllCaps(false);
        openHome.setBackground(rounded(ACCENT, dp(10), ACCENT));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, -2);
        blp.leftMargin = dp(14); blp.rightMargin = dp(14); blp.topMargin = dp(10); blp.bottomMargin = dp(14);
        body.addView(openHome, blp);
        openHome.setOnClickListener(v -> openUrl(p.homeUrl));

        container.addView(card);
    }

    private void applyFetchView(int idx, TextView statusTv, TextView rawTitle, TextView rawTv) {
        if (fetchStatus[idx] == 1) {
            statusTv.setTextColor(ACCENT);
            statusTv.setText("已核对官网最新规则 · " + fetchedTime[idx]);
            rawTitle.setVisibility(View.VISIBLE);
            rawTv.setVisibility(View.VISIBLE);
            String r = fetchedText[idx];
            if (r != null && r.length() > 1200) r = r.substring(0, 1200) + "…";
            rawTv.setText(r);
        } else if (fetchStatus[idx] == 2) {
            statusTv.setTextColor(SUB);
            statusTv.setText("未抓到可解析的官网正文（这类规则页多为登录后可见或纯 JS 渲染）。当前展示内置现行规则，可点上方「AI 更新规则」让 AI 结合官网重写这家，或点下方链接自己看原文。");
            rawTitle.setVisibility(View.GONE);
            rawTv.setVisibility(View.GONE);
        } else {
            statusTv.setTextColor(SUB);
            statusTv.setText("正在联网核对官网规则…");
            rawTitle.setVisibility(View.GONE);
            rawTv.setVisibility(View.GONE);
        }
    }

    private void startFetch() {
        if (fetching) {
            Toast.makeText(this, "正在核对中，请稍候…", Toast.LENGTH_SHORT).show();
            return;
        }
        fetching = true;
        updateSummary();
        Toast.makeText(this, "开始联网核对 " + platforms.length + " 家平台规则", Toast.LENGTH_SHORT).show();
        final java.util.concurrent.atomic.AtomicInteger done =
                new java.util.concurrent.atomic.AtomicInteger(0);
        final int total = platforms.length;
        // 并发限 3：十几家站点同时打容易被 429/403 限流，串行分批更稳
        final java.util.concurrent.ExecutorService pool =
                java.util.concurrent.Executors.newFixedThreadPool(3);
        for (int i = 0; i < total; i++) {
            final int idx = i;
            pool.execute(() -> {
                try { fetchOne(idx); } catch (Exception e) {
                    AppLog.log(this, AppLog.SYS, "规则核对异常：" + platforms[idx].name + " · " + e.getMessage());
                }
                final int n = done.incrementAndGet();
                main.post(() -> {
                    updateSummary();
                    if (n >= total) { pool.shutdown(); finishFetch(); }
                });
            });
        }
    }

    /** 只刷新汇总条与按钮状态，不整页重建 */
    private void updateSummary() {
        if (summaryInfo == null) return;
        int synced = 0;
        for (int i = 0; i < platforms.length; i++) if (fetchStatus[i] == 1) synced++;
        int aiN2 = 0;
        for (int i = 0; i < platforms.length; i++) if (ruleLabel[i] != null && ruleLabel[i].contains("AI")) aiN2++;
        summaryInfo.setText("共 " + platforms.length + " 家 · 已联网核对 " + synced
                + (aiN2 > 0 ? " · AI 更新 " + aiN2 + " 家" : "")
                + (fetching ? "（更新中…）" : "")
                + (aiBusy ? "（AI 更新中 " + aiDone + "/" + aiTotal + "）" : "")
                + " · " + (lastSyncLabel.isEmpty() ? "尚未同步" : lastSyncLabel));
        if (refreshAllBtn != null) {
            refreshAllBtn.setText(fetching ? "更新中…" : "立即更新");
            refreshAllBtn.setAlpha(fetching ? 0.55f : 1f);
            refreshAllBtn.setClickable(!fetching);
        }
    }

    private void finishFetch() {
        fetching = false;
        lastSyncMs = System.currentTimeMillis();
        int synced = 0;
        for (int i = 0; i < platforms.length; i++) if (fetchStatus[i] == 1) synced++;
        lastSyncLabel = "最近同步 " + new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
                .format(new Date());
        getSharedPreferences("rule_cache", MODE_PRIVATE).edit()
                .putString("last_sync", lastSyncLabel)
                .putLong("last_sync_ms", lastSyncMs)
                .putBoolean("auto_update", autoUpdate)
                .putBoolean("auto_ai", autoAi)
                .apply();
        render();
        int rest = platforms.length - synced;
        Toast.makeText(this, synced > 0
                ? "已抓到 " + synced + " 家官网正文" + (rest > 0 ? "，其余 " + rest + " 家规则页需登录/动态渲染，先用内置速查" : "")
                : "这批规则页都要登录或动态渲染，没抓到正文，已用内置速查（可点「AI 更新规则」）", Toast.LENGTH_LONG).show();
        AppLog.log(this, AppLog.GEN, "投稿规则联网核对结束：" + synced + "/" + platforms.length
                + " 家有效 · 自动更新=" + autoUpdate + " · AI自动=" + autoAi);
        // 开了 AI 自动更新，就接着用 AI 把还没覆盖的平台规则写回
        if (autoAi && aiReady() && !aiBusy) {
            main.postDelayed(() -> { if (!isFinishing()) aiUpdateAll(); }, 600);
        }
        main.removeCallbacks(autoTick);
        if (!isFinishing() && autoUpdate) main.postDelayed(autoTick, AUTO_REFRESH_MS);
    }

    private void fetchOne(final int idx) {
        final RuleData.Platform p = platforms[idx];
        // 多源检索：先抓主规则页，再依次试官方来源，取命中关键词最多的一份
        java.util.List<String> urls = new java.util.ArrayList<>();
        if (p.fetchUrl != null && !p.fetchUrl.isEmpty()) urls.add(p.fetchUrl);
        if (p.sources != null) {
            for (RuleData.Source src : p.sources) {
                if (src.url != null && !src.url.isEmpty() && !urls.contains(src.url)) urls.add(src.url);
            }
        }
        int tries = Math.min(4, urls.size());
        String best = null, bestUrl = null;
        int bestScore = -1;
        for (int i = 0; i < tries; i++) {
            String u = urls.get(i);
            String text = fetchText(u);
            if (text == null) continue;
            int score = ruleScore(text);
            AppLog.log(this, AppLog.GEN, "规则检索命中：" + p.name + " · " + score + " 分 · " + u);
            if (score > bestScore) {
                bestScore = score;
                best = text;
                bestUrl = u;
            }
            if (bestScore >= 8) break; // 已经够像规则正文，不再多抓
        }
        if (best != null && bestScore >= 4) {
            if (best.length() > 6000) best = best.substring(0, 6000) + "…";
            fetchStatus[idx] = 1;
            fetchedText[idx] = best;
            fetchedTime[idx] = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(new Date());
            lastSyncLabel = "最近同步 " + fetchedTime[idx];
            saveCache(idx);
            AppLog.log(this, AppLog.GEN, "规则抓取有效：" + p.name + " · 正文 " + best.length()
                    + " 字 · 来源 " + bestUrl);
        } else {
            fetchStatus[idx] = 2;
            AppLog.log(this, AppLog.SYS, "规则抓取回退内置：" + p.name
                    + " · 试了 " + tries + " 个来源均无有效正文 · " + p.fetchUrl);
            fetchedTime[idx] = null;
        }
    }

    /** 抓单个网址，返回通过有效性校验的纯文本；失败返回 null */
    private static final String BROWSER_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) "
          + "Chrome/124.0.0.0 Safari/537.36";

    private String fetchText(String url) {
        String r = fetchOnce(url, 0);
        if (r != null) return r.isEmpty() ? null : r;
        // 一次软重试：429/403/超时多为临时限流
        try { Thread.sleep(800); } catch (Exception ignore) {}
        return fetchOnce(url, 0);
    }

    /** 单次抓取：手动跟随 3xx（HttpURLConnection 不跟跨协议跳转，http→https 会断） */
    private String fetchOnce(String url, int depth) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(7000);
            conn.setReadTimeout(11000);
            conn.setInstanceFollowRedirects(false);
            conn.setRequestProperty("User-Agent", BROWSER_UA);
            conn.setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8");
            conn.setRequestProperty("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.5");
            conn.setRequestProperty("Cache-Control", "no-cache");
            int code = conn.getResponseCode();
            if (code >= 300 && code < 400) {
                String loc = conn.getHeaderField("Location");
                if (loc != null && depth < 5) {
                    String next = new URL(new URL(url), loc).toString();
                    return fetchOnce(next, depth + 1);
                }
                AppLog.log(this, AppLog.SYS, "规则抓取重定向失败：" + code + " · " + url);
                return null;
            }
            if (code < 200 || code >= 300) {
                AppLog.log(this, AppLog.SYS, "规则抓取 HTTP " + code + "：" + url);
                return null;
            }
            byte[] raw = readBytes(conn.getInputStream());
            if (raw.length < 512) return null;
            String html = new String(raw, detectCharset(conn.getContentType(), raw));
            String text = htmlToText(html);
            if (!isValidRuleText(text)) {
                AppLog.log(this, AppLog.SYS, "规则正文判无效：" + text.length() + " 字 · " + url);
                return "";
            }
            // 只把提纯后的规则段带回界面，避免把整页菜单塞进卡片
            return extractRuleBody(text);
        } catch (Exception e) {
            AppLog.log(this, AppLog.SYS, "规则抓取异常：" + e.getClass().getSimpleName()
                    + " " + e.getMessage() + " · " + url);
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    /** 规则正文命中度打分：关键词命中数 + 篇幅加成（按去空白文本算，避免标签把词拆开） */
    private static int ruleScore(String text) {
        if (text == null) return 0;
        String c = text.replaceAll("\\s+", "");
        String[] keywords = {"签约", "全勤", "分成", "万字", "日更", "元", "订阅", "保底",
                "更新", "章节", "作者", "福利", "稿费", "读者", "收益", "稿酬", "买断", "推荐", "投稿"};
        int hit = 0;
        for (String k : keywords) if (c.contains(k)) hit++;
        int lenBonus = c.length() > 800 ? 2 : (c.length() > 300 ? 1 : 0);
        return hit + lenBonus;
    }

    /**
     * 抓取内容有效性校验：长度达标、命中足够规则关键词、且不是 FAQ 目录导航。
     * 帮助中心目录页、JS 动态空页会被判为无效并回退内置规则。
     */
    /** 规则相关词：用于从整页文本里挑出真正讲规则的句子 */
    private static final String[] RULE_HINT = {"签约", "全勤", "分成", "稿费", "稿酬", "保底", "买断",
            "订阅", "投稿", "更新", "万字", "日更", "奖励", "福利", "元", "章节", "字数", "作者",
            "版权", "结算", "合同", "推荐", "付费", "免费", "审核", "创作"};

    /**
     * 从整页纯文本里挑「像规则说明」的长句，去掉导航菜单、面包屑、页脚。
     * 导航项通常是「成为作者」「签约收益」这类 4~8 字短语，直接按长度 + 关键词双条件过滤。
     */
    private static String extractRuleBody(String text) {
        if (text == null) return "";
        String[] lines = text.split("\n");
        StringBuilder sb = new StringBuilder();
        int kept = 0;
        for (String line : lines) {
            String s = line.trim();
            if (s.length() < 12) continue;
            int hit = 0;
            for (String k : RULE_HINT) if (s.contains(k)) { hit++; }
            if (hit == 0) continue;
            sb.append(s).append("\n");
            kept++;
            if (sb.length() > 2600 || kept >= 80) break;
        }
        return sb.toString().trim();
    }

    private static boolean isValidRuleText(String text) {
        if (text == null) return false;
        String body = extractRuleBody(text);
        String compact = body.replaceAll("\\s+", "");
        if (compact.length() < 120) return false;

        String[] keywords = {"签约", "全勤", "分成", "万字", "日更", "元", "订阅", "保底",
                "更新", "章节", "作者", "福利", "稿费", "读者", "收益"};
        int hit = 0;
        for (String k : keywords) if (compact.contains(k)) hit++;
        if (hit < 4) return false;
        return true;
    }

    private static byte[] readBytes(InputStream is) throws Exception {
        if (is == null) return new byte[0];
        java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = is.read(buf)) != -1) bos.write(buf, 0, n);
        is.close();
        return bos.toByteArray();
    }

    /** 按响应头与 meta 标签探测编码；GBK/GB2312 统一用 GB18030 解码，其余按 UTF-8。 */
    private static String detectCharset(String contentType, byte[] raw) throws Exception {
        String enc = null;
        if (contentType != null) {
            int i = contentType.toLowerCase().indexOf("charset=");
            if (i >= 0) enc = contentType.substring(i + 8).trim();
        }
        if (enc == null && raw.length > 0) {
            String head = new String(raw, 0, Math.min(2048, raw.length), "ISO-8859-1");
            java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("(?i)charset=[\"']?([\\w-]+)").matcher(head);
            if (m.find()) enc = m.group(1);
        }
        if (enc == null) return "UTF-8";
        enc = enc.toLowerCase();
        if (enc.contains("gb")) return "GB18030";
        return "UTF-8";
    }

    /** 轻量 HTML 转纯文本：去脚本样式、块级标签换行、行内标签直接删（不插空格，避免中文词被拆开） */
    private static String htmlToText(String html) {
        if (html == null) return "";
        String h = html;
        h = h.replaceAll("(?is)<script.*?</script>", " ");
        h = h.replaceAll("(?is)<style.*?</style>", " ");
        h = h.replaceAll("(?is)<noscript.*?</noscript>", " ");
        h = h.replaceAll("(?is)<!--.*?-->", " ");
        h = h.replaceAll("(?i)<br\\s*/?>", "\n");
        h = h.replaceAll("(?i)</(p|div|h[1-6]|li|tr|section|article|ul|ol|td|th|dd|dt|blockquote|header|footer|nav)>", "\n");
        h = h.replaceAll("<[^>]+>", "");
        h = h.replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<")
             .replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'")
             .replace("&hellip;", "…").replace("&mdash;", "—").replace("&ndash;", "–");
        h = h.replaceAll("&[a-zA-Z#0-9]+;", " ");
        h = h.replaceAll("[ \\t　]+", " ");
        h = h.replaceAll(" *\n *", "\n");
        h = h.replaceAll("\n{3,}", "\n\n");
        return h.trim();
    }

    private void openUrl(String url) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            startActivity(i);
            AppLog.log(this, AppLog.UI, "打开官网外链：" + url);
        } catch (Exception e) {
            Toast.makeText(this, "未找到可打开链接的浏览器", Toast.LENGTH_SHORT).show();
        }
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
