package com.novel.writer;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.MediaStore;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.List;

/**
 * 软件设置：笔名 / 章节字数 / 写作风格 / 句长 / 外观（昼夜、主题色、字号）/ 操作日志 / 关于。
 * 与 AI 设置页（SettingsActivity）相互独立。
 */
public class PrefsActivity extends Activity {

    private int DARK;
    private int CARD;
    private int ACCENT;
    private int TEXT;
    private int SUB;
    private int LINE;

    private AppState state;
    private LinearLayout root;
    private LinearLayout pageBox;

    /** 主题色预设：id -> 显示名 / 色值（仅 custom 主题下作为强调色使用） */
    private static final String[][] ACCENTS = {
            {"gold",   "暖金", "0xFFE8B54A"},
            {"blue",   "靛蓝", "0xFF4C8DFF"},
            {"green",  "松绿", "0xFF3FAE7A"},
            {"purple", "黛紫", "0xFF9B7BE0"},
            {"red",    "朱红", "0xFFE06A5E"}
    };

    /** 预设主题：id / 显示名 / 预览底色（夜）/ 预览强调色 */
    private static final String[][] THEMES = {
            {"indigo",   "靛蓝深色", "0xFF121318", "0xFF4F7CFF"},
            {"anime",    "二次元樱", "0xFF15121D", "0xFFFF6E9C"},
            {"classic",  "经典暗夜", "0xFF12151C", "0xFFE8B54A"},
            {"ocean",    "深海蓝",   "0xFF0E1722", "0xFF4C8DFF"},
            {"forest",   "森绿",     "0xFF101814", "0xFF3FAE7A"},
            {"violet",   "黛紫",     "0xFF17131F", "0xFF9B7BE0"},
            {"cinnabar", "朱红",     "0xFF1D1313", "0xFFE06A5E"},
            {"cream",    "暖米",     "0xFF1C1814", "0xFFD9A05B"},
            {"slate",    "冷灰",     "0xFF15171A", "0xFF8FA3B8"},
            {"custom",   "自定义",   "0xFF1C212B", "0xFFE8B54A"}
    };

    private static final int REQ_WALLPAPER = 1001;
    private static final int REQ_BACKUP = 1002;

    private void applyTheme() {
        DARK = Theme.onAccent();
        CARD = Theme.card();
        ACCENT = Theme.accent();
        TEXT = Theme.text();
        SUB = Theme.sub();
        LINE = Theme.line();
    }

    private float sz(float base) { return Theme.fs(base); }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AppLog.init(this);
        state = AppState.load(this);
        applyTheme();
        Theme.applyStatusBar(this);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0x00000000);
        root.setPadding(0, Theme.statusBarHeight(this), 0, 0);
        setContentView(Theme.shell(this, root));
        render();
    }

    @Override
    protected void onResume() {
        super.onResume();
        state = AppState.load(this);
        applyTheme();
        Theme.applyStatusBar(this);
        setContentView(Theme.shell(this, root));
        render();
    }

    private View buildHeader() {
        return Theme.pageHeader(this, "软件设置", v -> finish());
    }

    private void render() {
        applyTheme();
        Theme.applyStatusBar(this);
        root.setBackgroundColor(0x00000000);
        setContentView(Theme.shell(this, root));
        root.removeAllViews();
        root.addView(buildHeader());
        pageBox = new LinearLayout(this);
        pageBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(pageBox, new LinearLayout.LayoutParams(-1, 0, 1f));
        pageBox.removeAllViews();
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(8), dp(16), dp(20));
        sv.addView(box);
        pageBox.addView(sv);

        // ============ 使用教程 ============
        box.addView(sectionTitle("使用教程", true));
        LinearLayout guideRow = new LinearLayout(this);
        guideRow.setOrientation(LinearLayout.HORIZONTAL);
        guideRow.setGravity(Gravity.CENTER_VERTICAL);
        guideRow.setPadding(dp(14), dp(14), dp(14), dp(14));
        guideRow.setBackground(rounded(CARD, dp(Theme.R_MD), CARD));
        LinearLayout.LayoutParams grlp = new LinearLayout.LayoutParams(-1, -2);
        grlp.topMargin = dp(6);
        box.addView(guideRow, grlp);

        LinearLayout guideCol = new LinearLayout(this);
        guideCol.setOrientation(LinearLayout.VERTICAL);
        guideRow.addView(guideCol, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView guideT = new TextView(this);
        guideT.setText("功能索引 · 新手教程");
        guideT.setTextSize(sz(13.5f));
        guideT.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        guideT.setTextColor(TEXT);
        guideCol.addView(guideT);
        TextView guideD = new TextView(this);
        guideD.setText("三步上手 · 一条完整写作线 · 功能索引 · Skill 与脚本详解 · 投稿规则 · 常见问题，随时可再看");
        guideD.setTextSize(sz(11));
        guideD.setTextColor(SUB);
        guideD.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams gdlp = new LinearLayout.LayoutParams(-1, -2);
        gdlp.topMargin = dp(4);
        guideCol.addView(guideD, gdlp);

        TextView guideGo = new TextView(this);
        guideGo.setText("查看 ›");
        guideGo.setTextSize(sz(12));
        guideGo.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        guideGo.setTextColor(ACCENT);
        guideRow.addView(guideGo);
        guideRow.setOnClickListener(v -> startActivity(new Intent(this, GuideActivity.class)));

        // ============ 基础信息 ============
        box.addView(sectionTitle("基础信息", true));

        box.addView(sectionTitle("每章目标字数"));
        EditText chars = Theme.input(this, "例如 1500", 1);
        chars.setText(String.valueOf(state.settings.chapterGoalChars));
        chars.setInputType(InputType.TYPE_CLASS_NUMBER);
        LinearLayout.LayoutParams chlp = new LinearLayout.LayoutParams(-1, -2);
        chlp.topMargin = dp(6);
        box.addView(chars, chlp);
        chars.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean hasFocus) {
                if (!hasFocus) {
                    try {
                        state.settings.chapterGoalChars = Math.max(300, Integer.parseInt(chars.getText().toString().trim()));
                        AppLog.log(PrefsActivity.this, AppLog.CFG, "更新每章目标字数：" + state.settings.chapterGoalChars);
                    } catch (Exception e) { }
                    save();
                }
            }
        });

        // ============ 写作偏好 ============
        box.addView(sectionTitle("写作偏好", true));

        box.addView(sectionTitle("写作风格"));
        LinearLayout styleRow = new LinearLayout(this);
        styleRow.setOrientation(LinearLayout.HORIZONTAL);
        box.addView(styleRow);
        String[] styles = {"细腻", "简洁", "爽快", "幽默"};
        for (final String s : styles) {
            TextView tv = chip(s, state.settings.aiStyle.equals(s));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            lp.rightMargin = dp(6);
            styleRow.addView(tv, lp);
            tv.setOnClickListener(v -> {
                AppLog.log(this, AppLog.CFG, "切换写作风格：" + s);
                state.settings.aiStyle = s;
                save(); render();
            });
        }

        box.addView(sectionTitle("句子长度"));
        LinearLayout lenRow = new LinearLayout(this);
        lenRow.setOrientation(LinearLayout.HORIZONTAL);
        box.addView(lenRow);
        String[] lens = {"短", "中", "长"};
        for (final String s : lens) {
            TextView tv = chip(s + "句", state.settings.sentenceLen.equals(s));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            lp.rightMargin = dp(6);
            lenRow.addView(tv, lp);
            tv.setOnClickListener(v -> {
                AppLog.log(this, AppLog.CFG, "切换句子长度：" + s);
                state.settings.sentenceLen = s;
                save(); render();
            });
        }

        box.addView(sectionTitle("AI 提示"));
        LinearLayout exRow = new LinearLayout(this);
        exRow.setOrientation(LinearLayout.HORIZONTAL);
        exRow.setGravity(Gravity.CENTER_VERTICAL);
        box.addView(exRow);
        TextView exTxt = new TextView(this);
        exTxt.setText("成书时自动给出示例句");
        exTxt.setTextColor(TEXT);
        exTxt.setTextSize(sz(14));
        exRow.addView(exTxt, new LinearLayout.LayoutParams(0, -2, 1f));
        Button toggle = new Button(this);
        toggle.setText(state.settings.autoExample ? "开" : "关");
        toggle.setTextColor(state.settings.autoExample ? 0xFFFFFFFF : TEXT);
        toggle.setTextSize(sz(13));
        toggle.setBackground(state.settings.autoExample ? Theme.grad(this, Theme.R_SM, 0) : rounded(CARD, dp(Theme.R_SM), LINE));
        exRow.addView(toggle, new LinearLayout.LayoutParams(dp(84), dp(44)));
        toggle.setOnClickListener(v -> {
            state.settings.autoExample = !state.settings.autoExample;
            AppLog.log(this, AppLog.CFG, "切换自动示例句：" + state.settings.autoExample);
            save(); render();
        });

        // ============ 外观 ============
        box.addView(sectionTitle("外观", true));

        box.addView(sectionTitle("日间 / 夜间模式"));
        LinearLayout modeRow = new LinearLayout(this);
        modeRow.setOrientation(LinearLayout.HORIZONTAL);
        box.addView(modeRow);
        String[][] modes = {{"day", "☀ 日间"}, {"night", "🌙 夜间"}};
        for (final String[] m : modes) {
            TextView tv = chip(m[1], state.settings.themeMode.equals(m[0]));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            lp.rightMargin = dp(6);
            modeRow.addView(tv, lp);
            tv.setOnClickListener(v -> {
                AppLog.log(this, AppLog.CFG, "切换显示模式：" + m[0]);
                state.settings.themeMode = m[0];
                save(); render();
            });
        }

        // ============ 主题风格（多预设 + 自定义） ============
        box.addView(sectionTitle("主题风格"));
        LinearLayout themeGrid = new LinearLayout(this);
        themeGrid.setOrientation(LinearLayout.VERTICAL);
        box.addView(themeGrid);
        for (int row = 0; row < 2; row++) {
            LinearLayout rowL = new LinearLayout(this);
            rowL.setOrientation(LinearLayout.HORIZONTAL);
            themeGrid.addView(rowL);
            for (int col = 0; col < 4; col++) {
                int idx = row * 4 + col;
                if (idx >= THEMES.length) break;
                LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -2, 1f);
                tlp.rightMargin = dp(8);
                tlp.bottomMargin = dp(10);
                rowL.addView(themeTile(THEMES[idx]), tlp);
            }
        }

        boolean custom = "custom".equals(state.settings.themeName);

        if (custom) {
            box.addView(sectionTitle("强调色"));
            LinearLayout accentRow = new LinearLayout(this);
            accentRow.setOrientation(LinearLayout.HORIZONTAL);
            box.addView(accentRow);
            for (final String[] a : ACCENTS) {
                final int color = parseHex(a[2]);
                TextView tv = new TextView(this);
                tv.setText(a[1]);
                tv.setTextSize(sz(12));
                tv.setGravity(Gravity.CENTER);
                tv.setPadding(dp(12), dp(8), dp(12), dp(8));
                boolean sel = state.settings.themeAccent.equals(a[0]);
                tv.setTextColor(sel ? DARK : TEXT);
                tv.setBackground(rounded(sel ? color : CARD, dp(8), sel ? color : LINE));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
                lp.rightMargin = dp(6);
                accentRow.addView(tv, lp);
                tv.setOnClickListener(v -> {
                    AppLog.log(this, AppLog.CFG, "切换自定义强调色：" + a[0]);
                    state.settings.themeAccent = a[0];
                    save(); render();
                });
            }

            // ============ 自定义壁纸 ============
            box.addView(sectionTitle("自定义壁纸"));
            TextView wpHint = new TextView(this);
            wpHint.setText("选择一张本地图片作为常规页面背景，可调节明暗与模糊；阅读页保持独立底色，不受影响。");
            wpHint.setTextColor(SUB);
            wpHint.setTextSize(sz(12));
            wpHint.setLineSpacing(dp(3), 1f);
            LinearLayout.LayoutParams whl = new LinearLayout.LayoutParams(-1, -2);
            whl.topMargin = dp(2);
            box.addView(wpHint, whl);

            LinearLayout wpBtnRow = new LinearLayout(this);
            wpBtnRow.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams wbrl = new LinearLayout.LayoutParams(-1, -2);
            wbrl.topMargin = dp(10);
            box.addView(wpBtnRow, wbrl);

            Button pickWp = new Button(this);
            pickWp.setText(Theme.hasWallpaper() ? "更换壁纸" : "选择本地图片");
            pickWp.setTextColor(DARK);
            pickWp.setTextSize(sz(12));
            pickWp.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            pickWp.setBackground(rounded(ACCENT, dp(8), ACCENT));
            wpBtnRow.addView(pickWp, new LinearLayout.LayoutParams(0, -2, 1f));
            pickWp.setOnClickListener(v -> {
                Intent pick = new Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
                startActivityForResult(pick, REQ_WALLPAPER);
            });

            Button clearWp = new Button(this);
            clearWp.setText("移除壁纸");
            clearWp.setTextColor(0xFFE57373);
            clearWp.setTextSize(sz(12));
            clearWp.setBackground(rounded(CARD, dp(Theme.R_MD), LINE));
            LinearLayout.LayoutParams cwlp = new LinearLayout.LayoutParams(0, -2, 1f);
            cwlp.leftMargin = dp(8);
            wpBtnRow.addView(clearWp, cwlp);
            clearWp.setOnClickListener(v -> {
                Theme.invalidateCache();
                state.settings.wallpaperPath = "";
                AppLog.log(this, AppLog.CFG, "移除自定义壁纸");
                save(); render();
            });

            // 明暗调节
            LinearLayout dimRow = new LinearLayout(this);
            dimRow.setOrientation(LinearLayout.HORIZONTAL);
            dimRow.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams diml = new LinearLayout.LayoutParams(-1, -2);
            diml.topMargin = dp(14);
            box.addView(dimRow, diml);
            TextView dimLabel = new TextView(this);
            dimLabel.setText("明暗");
            dimLabel.setTextColor(TEXT);
            dimLabel.setTextSize(sz(13));
            dimRow.addView(dimLabel, new LinearLayout.LayoutParams(dp(44), -2));
            final TextView dimVal = new TextView(this);
            dimVal.setText(state.settings.wallpaperDim + "%");
            dimVal.setTextColor(SUB);
            dimVal.setTextSize(sz(12));
            dimRow.addView(dimVal, new LinearLayout.LayoutParams(0, -2, 1f));
            SeekBar dimBar = new SeekBar(this);
            dimBar.setMax(100);
            dimBar.setProgress(state.settings.wallpaperDim);
            box.addView(dimBar);
            dimBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                    dimVal.setText(progress + "%");
                    state.settings.wallpaperDim = progress;
                }
                @Override public void onStartTrackingTouch(SeekBar sb) {}
                @Override public void onStopTrackingTouch(SeekBar sb) {
                    AppLog.log(PrefsActivity.this, AppLog.CFG, "壁纸明暗：" + state.settings.wallpaperDim);
                    save(); render();
                }
            });

            // 模糊调节
            LinearLayout blurRow = new LinearLayout(this);
            blurRow.setOrientation(LinearLayout.HORIZONTAL);
            blurRow.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams blrl = new LinearLayout.LayoutParams(-1, -2);
            blrl.topMargin = dp(6);
            box.addView(blurRow, blrl);
            TextView blurLabel = new TextView(this);
            blurLabel.setText("模糊");
            blurLabel.setTextColor(TEXT);
            blurLabel.setTextSize(sz(13));
            blurRow.addView(blurLabel, new LinearLayout.LayoutParams(dp(44), -2));
            final TextView blurVal = new TextView(this);
            blurVal.setText(state.settings.wallpaperBlur + "%");
            blurVal.setTextColor(SUB);
            blurVal.setTextSize(sz(12));
            blurRow.addView(blurVal, new LinearLayout.LayoutParams(0, -2, 1f));
            SeekBar blurBar = new SeekBar(this);
            blurBar.setMax(100);
            blurBar.setProgress(state.settings.wallpaperBlur);
            box.addView(blurBar);
            blurBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                    blurVal.setText(progress + "%");
                    state.settings.wallpaperBlur = progress;
                }
                @Override public void onStartTrackingTouch(SeekBar sb) {}
                @Override public void onStopTrackingTouch(SeekBar sb) {
                    Theme.invalidateCache();
                    AppLog.log(PrefsActivity.this, AppLog.CFG, "壁纸模糊：" + state.settings.wallpaperBlur);
                    save(); render();
                }
            });
        }

        box.addView(sectionTitle("字体大小"));
        LinearLayout fontRow = new LinearLayout(this);
        fontRow.setOrientation(LinearLayout.HORIZONTAL);
        box.addView(fontRow);
        String[][] fonts = {{"small", "小"}, {"normal", "标准"}, {"large", "大"}, {"xl", "特大"}};
        for (final String[] f : fonts) {
            TextView tv = chip(f[1], state.settings.fontScale.equals(f[0]));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            lp.rightMargin = dp(6);
            fontRow.addView(tv, lp);
            tv.setOnClickListener(v -> {
                AppLog.log(this, AppLog.CFG, "切换字体大小：" + f[0]);
                state.settings.fontScale = f[0];
                save(); render();
            });
        }

        // ============ 数据备份与恢复 ============
        LinearLayout bkCard = new LinearLayout(this);
        bkCard.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams bklp = new LinearLayout.LayoutParams(-1, -2);
        bklp.topMargin = dp(18);
        bkCard.setBackground(rounded(CARD, Theme.R_LG, LINE));
        bkCard.setPadding(dp(16), dp(14), dp(16), dp(14));
        box.addView(bkCard, bklp);

        TextView bkTitle = new TextView(this);
        bkTitle.setText("数据备份与恢复");
        bkTitle.setTextColor(TEXT);
        bkTitle.setTextSize(sz(14.5f));
        bkTitle.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        bkCard.addView(bkTitle);

        TextView bkDesc = new TextView(this);
        bkDesc.setText("备份会把当前所有数据打成一个 zip：作品与对话、拆书结果、AI 配置、账号、Skill（含脚本与素材）、投稿目标、主题和脚本参数。装到新手机后选这个 zip 恢复，进度直接接上。");
        bkDesc.setTextColor(SUB);
        bkDesc.setTextSize(sz(11));
        bkDesc.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams bdlp = new LinearLayout.LayoutParams(-1, -2);
        bdlp.topMargin = dp(4);
        bkCard.addView(bkDesc, bdlp);

        final TextView bkLast = new TextView(this);
        String last = Backup.lastInfo(this);
        bkLast.setText(last.isEmpty() ? "还没有备份过" : "上次备份：" + last);
        bkLast.setTextColor(SUB);
        bkLast.setTextSize(sz(10.5f));
        LinearLayout.LayoutParams bllp = new LinearLayout.LayoutParams(-1, -2);
        bllp.topMargin = dp(6);
        bkLast.setTag("backupLast");
        bkCard.addView(bkLast, bllp);

        LinearLayout bkRow = new LinearLayout(this);
        bkRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams brlp = new LinearLayout.LayoutParams(-1, -2);
        brlp.topMargin = dp(10);
        bkCard.addView(bkRow, brlp);

        Button bkBtn = new Button(this);
        bkBtn.setAllCaps(false);
        bkBtn.setText("立即备份");
        bkBtn.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        bkBtn.setTextColor(0xFFFFFFFF);
        bkBtn.setBackground(Theme.grad(this, Theme.R_MD, 0));
        bkBtn.setStateListAnimator(null);
        bkBtn.setOnClickListener(v -> doBackup(bkLast));
        bkRow.addView(bkBtn, new LinearLayout.LayoutParams(0, dp(Theme.H_BTN), 1f));

        Button rsBtn = new Button(this);
        rsBtn.setAllCaps(false);
        rsBtn.setText("从备份恢复");
        rsBtn.setTextSize(sz(12));
        rsBtn.setTextColor(ACCENT);
        rsBtn.setBackground(rounded(CARD, Theme.R_MD, LINE));
        rsBtn.setStateListAnimator(null);
        LinearLayout.LayoutParams rlp2 = new LinearLayout.LayoutParams(0, dp(Theme.H_BTN), 1f);
        rlp2.leftMargin = dp(8);
        rsBtn.setOnClickListener(v -> pickBackup());
        bkRow.addView(rsBtn, rlp2);

        TextView bkFind = new TextView(this);
        bkFind.setText("从「下载」里的备份恢复 ›");
        bkFind.setTextColor(ACCENT);
        bkFind.setTextSize(sz(11));
        bkFind.setPadding(0, dp(10), 0, 0);
        bkFind.setOnClickListener(v -> SeedRestore.showBackupList(this));
        bkCard.addView(bkFind);

        Button seedBtn = new Button(this);
        seedBtn.setAllCaps(false);
        seedBtn.setText("生成自带数据的安装包");
        seedBtn.setTextSize(sz(12));
        seedBtn.setTextColor(ACCENT);
        seedBtn.setBackground(rounded(CARD, Theme.R_MD, LINE));
        seedBtn.setStateListAnimator(null);
        LinearLayout.LayoutParams sdblp = new LinearLayout.LayoutParams(-1, dp(Theme.H_BTN));
        sdblp.topMargin = dp(10);
        seedBtn.setOnClickListener(v -> doSeedApk(bkLast));
        bkCard.addView(seedBtn, sdblp);

        TextView bkSeed = new TextView(this);
        bkSeed.setText("「生成自带数据的安装包」＝ 备份 + 打包成 APK：点一下就把当前全部数据封进一个新 APK，并用软件专属密钥签名，然后直接交给系统安装。装到任何手机上，第一次打开自动导入数据，账号、作品、Skill、AI 配置一起还原，不用选文件。安装包只能由本软件自己产出（密钥内嵌且不外传），旧签名版本要先卸载再装。");
        bkSeed.setTextColor(SUB);
        bkSeed.setTextSize(sz(10));
        bkSeed.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams bslp2 = new LinearLayout.LayoutParams(-1, -2);
        bslp2.topMargin = dp(6);
        bkCard.addView(bkSeed, bslp2);

        // ============ 全功能自检 ============
        box.addView(sectionTitle("全功能自检", true));
        TextView checkHint = new TextView(this);
        checkHint.setText("覆盖每一个角落：存档、数据库、日志、AI 配置、网络、主题壁纸、投稿规则、作品与拆书图谱、成长统计、文剧工坊（解析/分镜/互动剧真跑一遍）、更新通道（真请求 GitHub）。逐项自检并给出结论，结果同时写入日志供定位。");
        checkHint.setTextColor(SUB);
        checkHint.setTextSize(sz(12));
        checkHint.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams chl = new LinearLayout.LayoutParams(-1, -2);
        chl.topMargin = dp(4);
        box.addView(checkHint, chl);

        final Button checkBtn = new Button(this);
        checkBtn.setText("开始全功能自检");
        checkBtn.setTextColor(DARK);
        checkBtn.setTextSize(sz(13));
        checkBtn.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        checkBtn.setBackground(rounded(ACCENT, dp(9), ACCENT));
        LinearLayout.LayoutParams cbl = new LinearLayout.LayoutParams(-1, -2);
        cbl.topMargin = dp(10);
        box.addView(checkBtn, cbl);

        final TextView checkBox = new TextView(this);
        checkBox.setText("点击上方按钮，逐项自检并给出结果。");
        checkBox.setTextColor(SUB);
        checkBox.setTextSize(sz(12));
        checkBox.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams cxl = new LinearLayout.LayoutParams(-1, -2);
        cxl.topMargin = dp(8);
        box.addView(checkBox, cxl);

        checkBtn.setOnClickListener(v -> runSelfCheck(checkBtn, checkBox));

        // ============ 操作与运行日志（后台全量记录，界面隐藏，可导出 TXT） ============
        box.addView(sectionTitle("操作与运行日志", true));
        TextView logHint = new TextView(this);
        logHint.setText("日志已在后台全量记录，不再在软件界面展示。每条日志自带调用位置（类.方法(行号)），AI 请求、响应、报错与异常堆栈全部留存，可供排查 bug。可一键导出为 TXT；API Key 不明文写入。");
        logHint.setTextColor(SUB);
        logHint.setTextSize(sz(12));
        logHint.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams lhl = new LinearLayout.LayoutParams(-1, -2);
        lhl.topMargin = dp(4);
        box.addView(logHint, lhl);

        LinearLayout logBtnRow = new LinearLayout(this);
        logBtnRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lbRl = new LinearLayout.LayoutParams(-1, -2);
        lbRl.topMargin = dp(10);
        box.addView(logBtnRow, lbRl);

        Button exportLog = new Button(this);
        exportLog.setText("导出日志 TXT");
        exportLog.setTextColor(DARK);
        exportLog.setTextSize(sz(13));
        exportLog.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        exportLog.setBackground(rounded(ACCENT, dp(8), ACCENT));
        LinearLayout.LayoutParams epl = new LinearLayout.LayoutParams(0, -2, 1f);
        logBtnRow.addView(exportLog, epl);
        exportLog.setOnClickListener(v -> {
            File f = AppLog.exportToFile(this);
            String text = AppLog.exportText(this);
            AppLog.log(this, AppLog.SAVE, "导出操作日志 TXT");
            Intent share = new Intent(Intent.ACTION_SEND);
            share.setType("text/plain");
            share.putExtra(Intent.EXTRA_TEXT, text);
            startActivity(Intent.createChooser(share, "分享操作日志"));
            if (f != null) Toast.makeText(this, "已保存到：" + f.getAbsolutePath(), Toast.LENGTH_LONG).show();
        });

        Button clearLog = new Button(this);
        clearLog.setText("清空日志");
        clearLog.setTextColor(0xFFE57373);
        clearLog.setTextSize(sz(13));
        clearLog.setBackground(rounded(CARD, dp(Theme.R_MD), LINE));
        LinearLayout.LayoutParams cpl = new LinearLayout.LayoutParams(0, -2, 1f);
        cpl.leftMargin = dp(8);
        logBtnRow.addView(clearLog, cpl);
        clearLog.setOnClickListener(v -> {
            AppLog.clear(this);
            AppLog.log(this, AppLog.SYS, "用户清空了全部操作日志");
            Toast.makeText(this, "日志已清空", Toast.LENGTH_SHORT).show();
        });

        // ============ 更新日志 ============
        box.addView(sectionTitle("更新日志", true));
        TextView logFoldHint = new TextView(this);
        logFoldHint.setText("仅展示当前版本改动。");
        logFoldHint.setTextColor(Theme.sub());
        logFoldHint.setTextSize(sz(11));
        LinearLayout.LayoutParams lhlp = new LinearLayout.LayoutParams(-1, -2);
        lhlp.topMargin = dp(4);
        lhlp.bottomMargin = dp(2);
        box.addView(logFoldHint, lhlp);
        String[][] logs = {
                {"v2.21", "新增「检查更新」，直接对着自己的 GitHub 仓库（zxcv10336/novel-writer-android）查版本，不经过任何中转服务。软件设置新增「版本与更新」卡片：显示当前版本、versionCode 与上次检查时间，点「检查更新」会读 Releases 接口取最新版，和本机版本按点分段比大小（2.21 > 2.20，2.9 < 2.10）；有新版本就弹出更新说明、体积和发布时间，可以直接「下载并安装」——下载带进度，落盘后先校验文件是有效 APK、包名确实是 com.novel.writer、大小与发布信息一致，任一项不对就拒绝安装并说明原因，通过后交给系统安装器，同时往「下载」复制一份兜底；也可以「打开发布页」自己下。启动时会静默检查，每天最多一次，查不到不打扰，可在设置里关掉，也能对某个版本点「跳过此版本」，之后不再为它弹窗，手动检查时会自动解除跳过。自检从 11 组扩到 12 组，新增「更新通道」：真发一次 GitHub 请求，报耗时、最新版本、安装包名与体积，核对直链是否走 GitHub HTTPS，并判断当前版本是否已是最新；断网或接口限流时只提示不影响写作。关于页补了源码与版本的入口。"},
                {"v2.20", "把「文剧工坊」整套搬进来，写作和影视化在同一个软件里打通：首页创作工具新增「文剧工坊」，导入 TXT（UTF-8/GBK 自动识别）或从「我的作品」一键把写好的书送过来；解析是本地规则引擎，抽章节、人物、地点、场景与对白，断网也能用。短剧分镜按场景出表——镜号、景别、画面、台词、时长、视频提示词，可让 AI 按摄影指导口径逐场重写画面，导出 Markdown / JSON / 纯文本。互动剧把前八章折成场景主线 + 交谈/细节分支 + 三个结局，带好感与线索数值、每步自动存档、三种结局各自收束；每个节点都有画面，可程序化插画也可按提示词生图。AI 统一走已在「AI 设置」里配好的接口，生图模型单独一栏。示例小说《雨夜客栈》已内置，装完点开就能看到一条完整链路。"},
                {"v2.19", "新增「自带数据的安装包」，备份与恢复多了第三条路，而且这次是软件自己干的：软件设置 → 生成自带数据的安装包，点一下会先做一份完整备份，再把这份备份塞进当前安装包的 assets/seed/backup.zip，然后用自己的专属密钥重新签名、写进「下载」并直接交给系统安装。装在别的手机上，第一次打开在登录判断之前就把数据导进去，账号、作品、对话、拆书结果、Skill（含脚本与素材）、AI 配置、主题壁纸全部接上，不用选文件。为这件事单独生成了一把 4096 位 RSA 专属密钥并长期固定，以后每个版本都用它签；签名是软件内自己实现的 APK Signature Scheme v2（重打包 + 分块摘要 + 签名块），不依赖 apksigner。原来的 zip 备份/恢复、装完弹一键恢复都保留。注意：密钥换了，v2.18 及以前装的版本与本包签名不同，覆盖安装会提示签名不一致，需先备份、卸载旧版、再装新包、打开后数据自动接回。"},
                {"v2.18", "备份恢复加了第二条路：装完即用。① 安装包里带数据——把备份 zip 放进 assets/seed/backup.zip 再打包，APK 本身携带全部数据，首次启动在最前面（登录判断之前）自动导入，导入完自动重启，账号也一起回来，不需要选文件；② 安装包没带数据时，首次启动若书架为空且「下载/小说写作助手备份」里有备份，会弹一次「发现之前的备份 · 一键恢复」，装完点一下就能接上。两条都只在数据为空或首次启动时触发，不会覆盖正在用的数据；软件设置里还加了「从『下载』里的备份恢复」，可列出最近 8 份备份按时间选。备份与恢复的实现也拆开了：restore 支持 Uri、本地文件、输入流三种来源，共用同一套校验与写回流程。"},
                {"v2.17", "新增「数据备份与恢复」，解决换手机 / 重装后从头开始的问题，在软件设置里。备份把当前全部数据打成一个 zip：本地数据库（作品、对话、拆书结果，含 wal/shm，不会漏掉未合并的写入）、全部 SharedPreferences（AI 配置与 Key、账号与密码哈希、Skill 开关、投稿目标、主题壁纸字号、脚本记住的参数）、files/ 下的 Skill 包与素材（头像、壁纸）、外部目录里的拆文库 / 导出 / 文档，外加一份 meta.json 记录版本、作品数、字数、Skill 数、设备与时间。备份文件存到应用 backup 目录，同时用 MediaStore 复制一份到系统「下载/小说写作助手备份」，卸载重装也还在，可直接拷到新手机。恢复走系统文件选择器选 zip：先校验是不是本软件的包、格式是否比当前版本新、有没有数据库，通过后再替换（关掉数据库单例、清旧 wal、替换 prefs、整体替换 files 与外部目录），完成后提示「立即重启」——重建任务栈并重启进程，保证设置真的从磁盘重新读取。恢复前会明确警告这是整体覆盖。"},
                {"v2.16", "新手教程 / 功能索引整篇重写，从「一句话介绍每页」变成能照着用的手册。新增：三步上手改为「先配 AI 再自检 → 开题到成书 → 装 Skill 定投稿目标」；「一条完整的写作线」把定题材、出创意、大纲、细纲、成书、回改、润色七步串起来，每步说清这步在决定什么；功能索引按写作线 / 资料与规则 / 教练与设置三组重排，每条都给入口路径与真实行为（分段改写支持多选整本与 GBK 识别、公文不注入网文规则、投稿规则内置家数按实际平台数显示）；Skill 详解补了整包导入规则（入口 SKILL.md、子模块并入、文件全落盘）、注入预算（单技能 1.2 万字、合计 1.6 万字、头 6000 + 标题索引 + 尾 3000）、Python 脚本怎么跑（参数自动生成、位置参数、命令预览、路径速填、--help、三种报错怎么读）、自动质检触发点与失败回灌、技能自检 7 组；投稿规则补了自动更新的丢弃规则与 AI 更新、发现平台；新增常见问题 11 条：未配置、401、超时、Skill 不生效怎么查、usage 缺参、expected one argument、ModuleNotFound、为何只支持 arm64、作品会不会丢、字数不够、日志在哪。"},
                {"v2.15", "脚本运行面板补三件事，专治「--root --root」这类误用。一是命令预览：填参数时下方实时显示最终命令，缺必填项或有问题的值会直接在这行变红标出来，跑之前就能看出对不对，不用先吃一次 usage 报错。二是值校验：任何参数的值如果以 - 开头（等于把参数名当成了值），不再发出去，直接提示「这些参数的值填成了参数名或为空」，并指出是哪几个。三是路径速填：脚本常要 --root / --source / --output / --locator-path，面板检测到这类参数就给出四个按钮——拆文库、导出目录、上次正文、样本文本，点一下把空白项填成真实路径，不用手打。另外补了解析：--root 这类必填参数留空时仍然拦住不发请求。"},
                {"v2.14", "设置页新增「全功能自检」，检查对象从 Skill 扩到整个软件，分 10 组边跑边出结果。1 运行环境：Android 版本、CPU 架构是否含 arm64、包名与版本、内嵌 Python 是否真的起来了；2 本地数据库：能否打开、integrity_check、novels/chats 表是否齐、事务内写入再回滚的自测（不留脏数据）、书架本数与总字数；3 存储：私有目录与缓存目录真实写读、可用空间；4 网络：INTERNET 权限是否声明、当前有无网络、对 AI 域名做一次真实 TLS 握手验证证书链；5 AI 配置与连通：提供商/模型/地址/密钥是否齐全，然后发一条最小请求（不注入 Skill 规则，省 token），成功就报 HTTP 状态与实际耗时，失败报状态码与错误体；6 规则注入：系统提示拼了多少字、启用了几个内置 Skill、导入并启用几个、投稿目标、总预算是否截断；7 Skill 自动化：总开关、脚本总数与自动运行数、最近一次运行的通过/失败与退出码；8 书架与对话：本数、字数、对话记录条数、笔名与章节目标；9 日志与反馈：日志目录可写、反馈通道是否配好；10 关键模块：核心类逐个 Class.forName 加载，缺类直接提示 APK 不完整。结论行给「全部通过 / 正常但有提示 / N 项失败」，结果可一键复制。"},
                {"v2.13", "技能自检从「挨个 --help」扩成 7 组检查，一次看清这个包在手机上到底能不能用。1 运行时：内嵌 Python 版本 + 19 个常用标准库探针；2 技能文件：入口 SKILL.md 是否存在、子模块数量、_files.txt 清单与实际文件数是否对账、正文里 62 份参考索引逐条核对磁盘是否真在；3 脚本文件：每个 .py 能否按 UTF-8 读全；4 依赖扫描：逐行扫 import，标出非标准库模块（手机端没有 pip，会 ModuleNotFoundError），包内自带的模块算通过；5 帮助试跑：每个脚本 --help 实跑，出 ✓/✗ 与首行报错；6 真实调用：带一个位置参数的脚本（gate_check.py、count_words.py）直接用一段样例正文跑通，验证参数链路而不只是能启动；7 注入与自动化：该技能是否启用、有没有真的拼进系统提示、拼进去多少字、总预算是否被截断、哪几个脚本是自动角色、自动化总开关状态。最后给结论行：全部通过 / 可用但有提示 / N 项失败，配合 ✗ 逐条修。"},
                {"v2.12", "让导入的 Skill 真正跑起来。运行时 Python 3.8 升到 3.10（Chaquopy 17.2、AGP 8.6），带 str|None、list[str] 这类新语法的脚本不再报错。导入逻辑对超大包改成分层：入口正文和子模块 SKILL.md 全留（正文 25418 字不再被 30000 上限截断，3 个子模块都在），62 份参考文档不再全文拼接，改成「文件名：首行标题」索引，正文只留 42386 字、81 个文件仍全部落盘。注入策略同步换成「头 6000 字 + 后半部分二级标题索引 + 结尾 3000 字」，单技能最多 1.2 万字、总预算 1.6 万字，硬规则不会再被砍掉大半。运行面板开始认位置参数：gate_check.py 的 file、count_words.py 的 file 会自动出现在表单最上方，标注‹位置参数›并排在命令最前面。自动质检也打通了位置参数——脚本只要一个位置参数、又没配过参数，就把本轮生成的正文临时文件直接喂进去，gate_check.py 现在生成完就自动跑出 PASS/FAIL 明细，失败结论进下一轮请求。技能详情新增「自检脚本」：把包里每个 .py 用 --help 挨个试跑，列出 ✓/✗ 与首行报错，一眼看出解释器和依赖有没有问题。"},
                {"v2.11", "Skill 自动化和 AI 打通：生成完正文自动跑该 Skill 的质检脚本，不再需要手工点。AI 设置新增「Skill 自动化」卡片——总开关、每个脚本的运行角色（自动/手动/关闭，名字带 gate/check/lint/redline 的默认自动）、最近六次运行记录（点开看 stdout/stderr 与退出码）。触发点三处：整章生成完成、整章逐句确认完成、分段改写完成。自动运行复用你在运行面板里手工跑过一次的参数，没参数就跳过并记原因；脚本拿到 SKILL_SCENE、SKILL_NAME、SKILL_TEXT_FILE 三个环境变量，可以直接读本次正文。质检不通过时结论写进规则，下一次 AI 请求开头会带「上一轮质检未通过：…本次必须逐条规避」，模型自己改。"},
                {"v2.10", "脚本运行面板会读脚本里的 argparse 定义，自动生成对应输入框：必填参数排在最前并标红，带默认值的显示默认提示，store_true 这类开关做成勾选框，剩下的零散参数有一个自由输入行。缺必填时直接提示还差哪几个，不再等脚本报 usage。加了「--help」按钮，一键跑帮助看完整用法；参数手工填过一次会记住，下次自动带出。参数解析规则覆盖 add_argument(\"--x\", required=True, default=\"…\", action=\"store_true\", help=…) 这几种写法。"},
                {"v2.09", "内置 Python 解释器：APK 里直接打包 CPython（arm64-v8a），Skill 包里的 .py 脚本能在手机上真跑——已导入项长按进文件树，带 ▶ 的脚本点一下弹运行面板，可填参数、看 stdout/stderr、退出码和耗时，输出可复制。运行沙盒会切到脚本所在目录、把目录加进 sys.path、捕获 SystemExit 与异常栈，不改脚本逻辑。只用标准库，缺第三方库会原样报 ModuleNotFoundError。因嵌入解释器要求，minSdk 从 21 提到 24（Android 7.0 起），APK 体积约 15MB。"},
                {"v2.08", "Skill 导入按整包走：zip 里的文件一个不丢——md/txt 解析成正文与子模块，.py/.sh/.js/.json/.yaml/图片/字体等辅助文件全部原样落盘到 files/skills/<技能名>/ 下并保留原目录结构，入口目录之外的文件也不丢（放 _root/），同时写一份 _files.txt 清单；单文件上限提到 20MB、条目上限 3000。控制台按类型报数量与体积。已导入项长按可看完整文件树（含大小），点文件能预览文本内容，二进制给类型和体积，可一键复制清单。另修：写书流派补回「同人衍生流」「综漫同人」两个标签，软件本体不含同人专属创作流程。"},
                {"v2.07", "Skill 导入改为按入口文件识别：只把 zip 里层级最浅的 SKILL.md 当入口，更深的 SKILL.md（如 references/deconstruction/SKILL.md、references/redlines/SKILL.md）降级为子模块并进父技能，不再各自变成一个技能；正文不再按 6000 字截断，单技能上限提到 30000 字，1.1 万字的包能整份进来，末尾「脚本用法」不再丢；.py/.json 等参数文件不再略过，原样落盘到应用私有目录并在技能里列出清单（纯原生客户端不含 Python 运行时，脚本只能留存供导出）；注入时改为头尾保留（开头规则定义 + 结尾脚本用法），中段标注省略，总预算 9000 字。已导入项长按可看字数、文件清单与正文首尾。"},
                {"v2.06", "装 Skill 变成可观测安装：选完文件立刻弹出黑色控制台，逐行打印运行过程——命令头（skill install --local --scope global + 文件列表）、每个文件的字节数、类型识别（ZIP / 文本）、解压条目数、找到几个 SKILL.md、逐个处理的主文件路径、解析出的名称、正文字数、挂了几节参考、合计字数、写入启用结果，每行带耗时时间戳，右下角「复制日志」可整段拷出去排错。之前只有一句「已导入 N 项」的 Toast，出问题看不到卡在哪一步。"},
                {"v2.05", "Skill 支持 .zip 包导入：从 zip 里自动提取 SKILL.md 作正文、同目录 references 等 md/txt 文档按顺序接在后面，单包按 6000 字裁；一个压缩包里装了多个 Skill（多个 SKILL.md）会逐个识别、分别导入；名称取 SKILL.md 头部的 name: 或一级标题，没有就用文件名；文件选择器加了 zip 类型，按文件头魔数判断，不依赖后缀。之前只能读 .md / .txt / .json。"},
                {"v2.04", "写作训练按平台出题：设了投稿目标后，训练题目会按这家最吃的能力生成——番茄/七猫偏开篇 300 字钩子、章末悬念、爽点密度，晋江/长佩偏情绪转折与关系张力，起点/创世偏金手指亮相与打脸节奏，豆瓣/知乎/短篇偏第一人称强钩子与单场景反转，轻小说偏人设与脑洞自洽；「打分点评」也按该平台读者口味判分。Skill 改为全局强制：注入的最后追加一条执行要求（逐条落实到句子、冲突时以更具体更靠后的一条为准、正文不得复述规则），总长超过 6000 字自动截断；开题、大纲、细纲、成书正文、分段改写、拆书分析、人设梳理、AI 对话、写作训练、公文全部经过 Skill，首页「写书」与 AI 设置页会显示当前生效数量与覆盖范围"},
                {"v2.03", "模块打通联动：投稿规则里对任一平台点「设为我的投稿目标」，这家当下的门槛要点就会随每次 AI 请求自动注入，写书、分段改写、AI 对话、写作训练一起对齐（公文类请求自动跳过，不把网文平台要求套进公文）；小说库阅读页底栏新增「去改写」，整本书写进缓存文件后直接送进分段改写并自动分章，不再需要先导出 TXT；分段改写目录页顶部显示当前目标平台，并多一个按钮一键跳回这家规则；首页「分段改写」「投稿规则」两栏与 AI 对话页顶部同步显示目标平台和生效 Skill 数。Skill 新增本地导入：AI 设置里可选手机上的 .md / .txt / .json，支持多选批量，首行「# 标题」当名字、没有就用文件名，JSON 支持 [{name,content}]，导入后与 GitHub 导入同等全局生效，单条上限 12000 字"},
                {"v2.02", "投稿平台从 10 家扩到 24 家：新增番茄短故事、七猫、豆瓣阅读、知乎盐选、磨铁、掌阅红薯、逐浪、不可能的世界、云起书院、潇湘书院、创世中文网、长佩、菠萝包轻小说、息壤，每家都有门槛速览与分节规则、官方来源，分类筛选照旧可用；同时清掉规则卡里的大片废字：抓回来的整页文本先按「长度 + 规则关键词」提纯，只留讲签约、分成、稿费的句子，导航菜单和页脚全部剔除，官网原文区限制 1200 字；旧版本误把导航菜单写成规则的脏数据会被自动识别作废、回退内置，点一次「AI 更新规则」即可换成干净版本"},
                {"v2.01", "投稿规则抓取修了一处误杀：旧版按「短行占比 > 45% 判目录页」，正常规则页被标签切成大量短语后几乎全被判无效，导致 10 家只有 1 家显示已核对。改为按长行字数占比判定，并把 HTML 行内标签改成不插空格（中文词不再被拆成「签 约」），关键词按去空白文本匹配；抓取请求换成桌面浏览器 UA + Accept-Language，手动跟随 http→https 跨协议跳转（旧版直接断），超时放宽到 8/15 秒并加一次软重试；并发从 10 降到 3 避免被 429 限流，每家最多试 6 个来源；纵横换成 help/index.html、晋江帮助中心改 https、清单声明允许明文 HTTP。实测 10 家里 6 家能抓到正文，起点/晋江/刺猬猫/咪咕这类登录墙或纯 JS 渲染页抓不到时，文案如实说明并引导用 AI 更新"},
                {"v2.00", "投稿规则改为用 AI 直接更新规则本身：不再只提炼要点，AI 会把该平台的投稿方式、签约门槛、全勤与福利、分成结算等写回结构化规则（points + 分节正文）覆盖内置速查，卡片标注来源与时间，单家重刷、批量更新、按需自动更新都走这条路径；平台不限内置 10 家，新增「发现更多平台」联网核实候选池与「AI 找更多平台」，核实官网可达即纳入并自动抓规则，全部在软件内完成"},
                {"v1.99", "投稿规则加入自动联网更新与 AI 更新：进页面自动核对（缓存超过 30 分钟即刷新，停留时每 30 分钟再核对一次），可一键关掉自动更新；每家平台改为多源检索（主规则页 + 官方来源依次试，取命中度最高的一份）；新增「AI 提炼更新」：用已配置的第三方 AI 把官网原文压成「签约/全勤/分成/注意」四行要点并缓存，支持单家重新提炼与「AI 自动」开关"},
                {"v1.98", "分段改写加入批量导入与离线 AI 分章：支持一次多选 TXT（UTF-8/GBK 自动识别）整本导入，先用本地离线引擎识别「第X章/第X回/楔子/番外/Chapter N」等标题自动分章，没有标题就按段落边界按约 1500/2500/4000 字切段；分完进「章节目录」一章一章列出来（每章显示句数、字数、改写进度条），点进去一句一句改写；单章改完自动回目录，可追加导入、重新分段（已改写内容按原句对齐保留）、导出全书汇总"},
                {"v1.97", "更新日志只展示当前版本的改动，不再列出历史版本，设置页更短更聚焦"},
                {"v1.96", "更新日志全部改为折叠态：连最新版本的版本号也只在折叠行里显示，不再默认展开；点任意一行（版本号/摘要/箭头均可）展开该版本全文，再点收起，列表更紧凑"},
                {"v1.95", "更新日志改为折叠列表：只展开最新一条，其余旧版本收起为「版本号 + 一行摘要」，点行头即可展开或收起（▲/▼），几十条更新不再把设置页拉得很长"},
                {"v1.94", "投稿规则页修复：去掉标题栏里与「立即更新」重复的 ⟳ 刷新键；平台卡头部把名称/标签/状态分成两行，标签不再被挤掉（此前只显示一个红点）；状态点改成「已核对 / 内置速查」文字徽标；「立即更新」改成主色实心按钮并给出开始/结果提示，10 家平台改为并发抓取、超时缩短到 6+9 秒，更新时按钮变灰显示进度"},
                {"v1.93", "投稿规则页改版：平台从 4 家扩到 10 家（新增晋江文学城、纵横中文网、17K、刺猬猫、塔读、咪咕阅读）；顶部加分类筛选（全部/免费阅读/付费订阅/男频/女频/二次元）、同步汇总条与「立即更新」；每张卡加分类标签与同步状态点、一键复制整份规则；抓取结果写入本地缓存，进页面立刻显示上次同步内容，停留时每 5 分钟自动重新核对"},
                {"v1.92", "真亚克力：底部浮动条下面垫上「栏后内容的实时模糊采样」（滚动时自动重建，缩小 16% 后做多遍模糊），文字和色块被抹成色雾，不再直接透出半个字；副按钮改为带主色淡染的玻璃芯片，压在玻璃条上不再消失；对话框、输入栏、翻页栏按钮高度/圆角/字号统一走 Theme 组件"},
                {"v1.91", "底栏组件化重构：新增 Theme.floatingBar()/barLp() 全局浮动玻璃条，写作页「上一步·下一步」、分段改写输入栏、AI 对话输入条、阅读页章节翻页栏全部改用同一组件（左右 12dp 内缩、大圆角、亚克力玻璃底）；修复重复渲染时旧底栏残留在浮层里叠出两条的 bug"},
                {"v1.90", "底部操作栏全局改成「悬浮玻璃胶囊」：不再通栏贴边，左右各留 12dp、底部留 10dp，四角大圆角；开题/写作页的「上一步·下一步」与分段改写的输入栏都改成这种浮在内容上的玻璃条，两侧能看见页面底色，和 AI 对话页的输入条统一"},
                {"v1.89", "底部操作栏结构性改造：从「占位的实心块」改成浮在内容之上的玻璃浮层（内容会从栏体下面滑过，真正透出文字），透明度降到 80%→72%（夜 74%→67%）；栏两侧圆角外不再有挡住内容的实色区域；导航栏颜色与页面渐变底端同色，底部不再出现一条突兀色带"},
                {"v1.88", "亚克力重构（重新定色，这次肉眼可见）：靛蓝主题底色压深/压蓝（夜 #0A0D14、日 #E4EAF6），卡片改为明显更亮的玻璃层；页面中部加 26%/16% 主色光晕，卡片透过去能看见色差；Theme.bg() 统一拦截卡片色自动走玻璃渐变，全 App 所有卡片、输入框、弹窗一次生效"},
                {"v1.87", "全局亚克力透明玻璃：卡片透明度再降一档并加顶部极淡反光；底部固定操作栏（首页下一步、分段改写输入区）由实心白块改成上圆角半透明玻璃条；8 步导航标签、跳过步骤/作品看板小按钮统一为轻玻璃；各页面 rounded() 统一改走玻璃渐变"},
                {"v1.86", "弹窗全局统一玻璃样式：自定义保存/确认/输入等全部 15 处弹窗不再用系统白色方框，改成圆角玻璃面板（88% 屏宽、无阴影），按钮统一主色、不再全大写，输入框改成玻璃底、去掉默认下划线；浅色/深色主题各自跟随"},
                {"v1.85", "沉浸式状态栏：取消所有页面头部那条横扫屏幕的白色玻璃栏，标题直接压在页面背景上；页面渐变的顶边与状态栏严格同色，窗口底也刷同一张渐变，状态栏不再出现上下两截色带"},
                {"v1.84", "透明玻璃 UI（照参考应用库的真实参数落地）：卡片改为半透明渐变面板（95%上亮+88%下暗，无描边无阴影）；页面底色改为左上主色、右下副色的斜向光晕，卡片压上去能透出层次；次按钮/小标签/页面头部改为更淡一层玻璃；禁用词、状态胶囊同步透明化"},
                {"v1.83", "提取「玩机应用库」UI 风格并全局落地：新增「靛蓝深色」主题（近黑底 #121318 / 卡片 #1B1E26 / 强调蓝 #4F7CFF / 冷白正文），品牌渐变改为蓝系；强调色上的文字按亮度自动选白字或深字；全 App 取消 1px 描边，改用底色差分层"},
                {"v1.82", "分段改写成品可「存入我的作品」并算作正在写：支持新建或追加成下一章；我的作品新增封面、书名与简介编辑、一键导出（TXT+简介+封面三件套）、拆书分析入口"},
                {"v1.81", "等级体系大改：1 字仅 0.1 经验、1 分钟 2 经验，升级门槛逐级 +55；新增硬性晋级条件（累计完成章节 / 每 10 级完结 1 本整书 / 每级 8 句分段改写），经验够了条件不达标会卡级并在首页与账号页提示缺什么"},
                {"v1.80", "账号页 UI 重做：笔名/等级/作品/安全分区更清晰，长文本自动省略不再挤压遮挡，底部留出导航栏安全距离；新增数据速览、等级经验条与称号阶梯、每本作品进度条、修改密码与切换账号、教程/设置快捷入口"},
                {"v1.79", "新增账号页：点首页头像进入，可改笔名（同步首页署名）、查看等级详情（等级/称号/经验进度/累计字数/使用时长）与已写书目；支持在账号页更换圆形头像"},
                {"v1.78", "首次打开自动展示「使用教程 / 功能索引」：三步上手、九个页面各干什么、AI Skill 说明；软件设置新增「使用教程」入口，随时可再看"},
                {"v1.77", "修复 AI 对话返回大段 null 乱码（推理模型 content 为空时的解析问题）；AI 设置与对话页新增「从 GitHub 安装 Skill」，粘贴仓库或 SKILL.md 链接即可抓取并全局生效"},
                {"v1.76", "AI 设置新增「已安装 Skill」汇总面板，逐条可卸载 / 一键清空；AI 对话页顶部常驻 Skill 状态条，可直接安装卸载，装完下一条对话立即生效"},
                {"v1.75", "AI 设置新增全局 Skill：去AI味/番茄爽点/轻文艺/对白克制/画面感/公文严谨 一键安装，另支持自定义全局规则；所有 AI 调用全局生效"},
                {"v1.74", "彻底清除按钮与卡片阴影，关闭 Material 按压阴影动画"},
                {"v1.73", "社交入口优先唤起对应 App，未安装再走网页；分段改写上下句与手动保存位置互换"},
                {"v1.72", "去掉按键描边与暗色底条；反馈模块改为更新日志；新增酷安/微博/小红书/邮箱四个入口"},
                {"v1.71", "首页插画改为成长面板；新增 Lv.1~100 等级与经验进度条，字数与使用时长混合升级；分段改写新增原文一览"},
                {"v1.70", "创作模式改分段按钮；全局输入卡、底部操作栏、流派胶囊补留白，色块不再粘连"},
                {"v1.69", "全局二次元视觉重构：樱粉紫配色、卡片分层、按钮统一渐变，间距整体放大"},
                {"v1.68", "分段改写支持自定义保存路径与文件名，新增「清除本次数据」"},
                {"v1.67", "投稿规则页支持多平台规则抓取与折叠浏览，先看门槛再看细则"},
        };
        LinearLayout logCard = new LinearLayout(this);
        logCard.setOrientation(LinearLayout.VERTICAL);
        logCard.setBackground(rounded(CARD, dp(Theme.R_MD), CARD));
        logCard.setPadding(dp(16), dp(14), dp(16), dp(14));
        LinearLayout.LayoutParams lclp = new LinearLayout.LayoutParams(-1, -2);
        lclp.topMargin = dp(10);
        box.addView(logCard, lclp);
        // 只展开最新一条，其余折叠成一行摘要，点击行头展开/收起
        for (int i = 0; i < 1; i++) { // 仅显示本版本（最新一条）
            final boolean newest = true; // 只显示本版本，直接展开
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams itemLp = new LinearLayout.LayoutParams(-1, -2);
            if (i > 0) itemLp.topMargin = dp(10);
            logCard.addView(item, itemLp);

            LinearLayout head = new LinearLayout(this);
            head.setOrientation(LinearLayout.HORIZONTAL);
            head.setGravity(android.view.Gravity.CENTER_VERTICAL);
            head.setPadding(0, dp(2), 0, dp(2));
            item.addView(head);

            TextView ver = new TextView(this);
            ver.setText(logs[i][0]);
            ver.setTextColor(ACCENT);
            ver.setTextSize(sz(12));
            ver.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            head.addView(ver);

            // 折叠时的一行摘要
            final TextView preview = new TextView(this);
            String brief = logs[i][1];
            int cut = brief.indexOf("；");
            if (cut < 0) cut = brief.indexOf("：");
            if (cut < 0) cut = brief.indexOf(",");
            if (cut > 0) brief = brief.substring(0, cut);
            if (brief.length() > 26) brief = brief.substring(0, 26) + "…";
            preview.setText(brief);
            preview.setTextColor(SUB);
            preview.setTextSize(sz(11));
            preview.setSingleLine(true);
            preview.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(0, -2, 1f);
            plp.leftMargin = dp(10);
            head.addView(preview, plp);

            final TextView arrow = new TextView(this);
            arrow.setText(newest ? "▲" : "▼");
            arrow.setTextColor(SUB);
            arrow.setTextSize(sz(11));
            arrow.setPadding(dp(8), 0, 0, 0);
            head.addView(arrow);

            final TextView body = new TextView(this);
            body.setText(logs[i][1]);
            body.setTextColor(SUB);
            body.setTextSize(sz(12));
            body.setTextColor(Theme.text());
            body.setLineSpacing(dp(3), 1.25f);
            body.setVisibility(newest ? View.VISIBLE : View.GONE);
            LinearLayout.LayoutParams blp2 = new LinearLayout.LayoutParams(-1, -2);
            blp2.topMargin = dp(6);
            item.addView(body, blp2);

            preview.setVisibility(newest ? View.GONE : View.VISIBLE);
            head.setOnClickListener(v -> {
                boolean expanding = body.getVisibility() != View.VISIBLE;
                body.setVisibility(expanding ? View.VISIBLE : View.GONE);
                preview.setVisibility(expanding ? View.GONE : View.VISIBLE);
                arrow.setText(expanding ? "▲" : "▼");
            });
        }

        // ============ 关注我（外链与邮箱） ============
        box.addView(sectionTitle("关注我", true));
        TextView followHint = new TextView(this);
        followHint.setText("更新进度与写作日常会发在这几个主页，有问题也可以直接发邮件。");
        followHint.setTextColor(SUB);
        followHint.setTextSize(sz(12));
        followHint.setLineSpacing(dp(3), 1.15f);
        LinearLayout.LayoutParams fhl2 = new LinearLayout.LayoutParams(-1, -2);
        fhl2.topMargin = dp(6);
        box.addView(followHint, fhl2);

        // 依次尝试「直接唤起 App」的 scheme，全都不行再退回网页
        String[][] channels = {
                {"酷安", "coolmarket://u/697912", "https://www.coolapk.com/u/697912"},
                {"微博", "sinaweibo://userinfo?uid=7340282687", "https://weibo.com/u/7340282687"},
                {"小红书", "xhsdiscover://", "https://xhslink.cn/o/AR2D6JvVwn2"},
                {"邮箱", "mailto:1370773709@qq.com", "https://weibo.com/u/7340282687"}
        };
        for (int r = 0; r < 2; r++) {
            LinearLayout line = new LinearLayout(this);
            line.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams lineLp = new LinearLayout.LayoutParams(-1, -2);
            lineLp.topMargin = dp(r == 0 ? 12 : 10);
            box.addView(line, lineLp);
            for (int cIdx = 0; cIdx < 2; cIdx++) {
                final String[] ch = channels[r * 2 + cIdx];
                TextView btn = new TextView(this);
                btn.setText(ch[0]);
                btn.setTextSize(sz(14));
                btn.setTextColor(TEXT);
                btn.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
                btn.setGravity(Gravity.CENTER);
                btn.setBackground(Theme.bg(this, CARD, Theme.R_MD, CARD));
                LinearLayout.LayoutParams chLp2 = new LinearLayout.LayoutParams(0, dp(Theme.H_BTN), 1f);
                if (cIdx == 1) chLp2.leftMargin = dp(10);
                line.addView(btn, chLp2);
                btn.setTag("keepStyle");
                btn.setOnClickListener(v -> openChannel(ch[0], ch[1], ch[2]));
            }
        }

        // ============ 全功能自检 ============
        LinearLayout scCard = new LinearLayout(this);
        scCard.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams sclp = new LinearLayout.LayoutParams(-1, -2);
        sclp.topMargin = dp(18);
        scCard.setBackground(rounded(CARD, Theme.R_LG, LINE));
        scCard.setPadding(dp(16), dp(14), dp(16), dp(14));
        box.addView(scCard, sclp);

        TextView scTitle = new TextView(this);
        scTitle.setText("全功能自检");
        scTitle.setTextColor(TEXT);
        scTitle.setTextSize(sz(14.5f));
        scTitle.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        scCard.addView(scTitle);

        TextView scDesc = new TextView(this);
        scDesc.setText("把软件自身跑一遍：环境、数据库读写、存储、网络与 TLS、AI 真实请求、规则注入、Skill 自动化、书架数据、反馈通道、核心模块加载。哪里不正常，直接给原因。");
        scDesc.setTextColor(SUB);
        scDesc.setTextSize(sz(11));
        LinearLayout.LayoutParams sdlp = new LinearLayout.LayoutParams(-1, -2);
        sdlp.topMargin = dp(4);
        scCard.addView(scDesc, sdlp);

        Button scBtn = new Button(this);
        scBtn.setAllCaps(false);
        scBtn.setText("开始自检");
        scBtn.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        scBtn.setTextColor(0xFFFFFFFF);
        scBtn.setBackground(Theme.grad(this, Theme.R_MD, 0));
        scBtn.setStateListAnimator(null);
        LinearLayout.LayoutParams sblp = new LinearLayout.LayoutParams(-1, dp(Theme.H_BTN));
        sblp.topMargin = dp(10);
        scCard.addView(scBtn, sblp);
        scBtn.setOnClickListener(v -> openSelfCheck());

        // ============ 版本与更新 ============
        box.addView(sectionTitle("版本与更新", true));
        LinearLayout upCard = new LinearLayout(this);
        upCard.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams uplp = new LinearLayout.LayoutParams(-1, -2);
        uplp.topMargin = dp(6);
        upCard.setBackground(rounded(CARD, Theme.R_LG, LINE));
        upCard.setPadding(dp(16), dp(14), dp(16), dp(14));
        box.addView(upCard, uplp);

        TextView upTitle = new TextView(this);
        upTitle.setText("检查更新");
        upTitle.setTextColor(TEXT);
        upTitle.setTextSize(sz(14.5f));
        upTitle.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        upCard.addView(upTitle);

        TextView upDesc = new TextView(this);
        upDesc.setText("直接读 GitHub 仓库的 Releases（" + UpdateChecker.REPO + "），不经过任何中转。"
                + "有新版本会给出更新说明与体积，可一键下载安装；下载完会校验文件与包名，对不上就拒绝安装。");
        upDesc.setTextColor(SUB);
        upDesc.setTextSize(sz(11));
        upDesc.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams updlp = new LinearLayout.LayoutParams(-1, -2);
        updlp.topMargin = dp(4);
        upCard.addView(upDesc, updlp);

        final TextView upNow = new TextView(this);
        upNow.setText(updateStatus());
        upNow.setTextColor(SUB);
        upNow.setTextSize(sz(10.5f));
        upNow.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams upnlp = new LinearLayout.LayoutParams(-1, -2);
        upnlp.topMargin = dp(8);
        upCard.addView(upNow, upnlp);

        LinearLayout upRow = new LinearLayout(this);
        upRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams uprlp = new LinearLayout.LayoutParams(-1, -2);
        uprlp.topMargin = dp(10);
        upCard.addView(upRow, uprlp);

        final Button upBtn = new Button(this);
        upBtn.setAllCaps(false);
        upBtn.setText("检查更新");
        upBtn.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        upBtn.setTextColor(0xFFFFFFFF);
        upBtn.setBackground(Theme.grad(this, Theme.R_MD, 0));
        upBtn.setStateListAnimator(null);
        upRow.addView(upBtn, new LinearLayout.LayoutParams(0, dp(Theme.H_BTN), 1f));

        Button pageBtn = new Button(this);
        pageBtn.setAllCaps(false);
        pageBtn.setText("发布页");
        pageBtn.setTextSize(sz(12));
        pageBtn.setTextColor(ACCENT);
        pageBtn.setBackground(rounded(CARD, Theme.R_MD, LINE));
        pageBtn.setStateListAnimator(null);
        pageBtn.setTag("keepStyle");
        LinearLayout.LayoutParams pglp = new LinearLayout.LayoutParams(0, dp(Theme.H_BTN), 1f);
        pglp.leftMargin = dp(8);
        pageBtn.setOnClickListener(v -> UpdateChecker.openUrl(this, UpdateChecker.PAGE));
        upRow.addView(pageBtn, pglp);

        LinearLayout autoRow = new LinearLayout(this);
        autoRow.setOrientation(LinearLayout.HORIZONTAL);
        autoRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams aulp = new LinearLayout.LayoutParams(-1, -2);
        aulp.topMargin = dp(10);
        upCard.addView(autoRow, aulp);

        TextView autoTxt = new TextView(this);
        autoTxt.setText("启动时自动检查（每天最多一次）");
        autoTxt.setTextColor(TEXT);
        autoTxt.setTextSize(sz(13));
        autoRow.addView(autoTxt, new LinearLayout.LayoutParams(0, -2, 1f));

        Button autoToggle = new Button(this);
        autoToggle.setAllCaps(false);
        autoToggle.setText(state.settings.updateAuto ? "开" : "关");
        autoToggle.setTextColor(state.settings.updateAuto ? 0xFFFFFFFF : TEXT);
        autoToggle.setTextSize(sz(13));
        autoToggle.setBackground(state.settings.updateAuto
                ? Theme.grad(this, Theme.R_SM, 0) : rounded(CARD, Theme.R_SM, LINE));
        autoToggle.setStateListAnimator(null);
        autoRow.addView(autoToggle, new LinearLayout.LayoutParams(dp(76), dp(40)));
        autoToggle.setOnClickListener(v -> {
            state.settings.updateAuto = !state.settings.updateAuto;
            AppLog.log(this, AppLog.CFG, "启动时自动检查更新：" + state.settings.updateAuto);
            save();
            render();
        });

        upBtn.setOnClickListener(v -> {
            upBtn.setEnabled(false);
            upBtn.setText("检查中…");
            UpdateChecker.check(this, (r, newer, err) -> runOnUiThread(() -> {
                upBtn.setEnabled(true);
                upBtn.setText("检查更新");
                if (err != null) {
                    upNow.setText("这次没查成：" + err);
                    AppLog.log(PrefsActivity.this, AppLog.SYS, "检查更新失败：" + err);
                    new Theme.DialogBuilder(PrefsActivity.this)
                            .setTitle("检查失败")
                            .setMessage(err + "\n\n多为网络不通或 GitHub 接口临时限流，不影响写作；"
                                    + "也可以直接去发布页看。")
                            .setPositiveButton("打开发布页", (d, w) -> UpdateChecker.openUrl(PrefsActivity.this, UpdateChecker.PAGE))
                            .setNegativeButton("知道了", null)
                            .show();
                    return;
                }
                state.settings.updateLastCheck = System.currentTimeMillis();
                if (newer) state.settings.updateSkip = "";
                state.save(PrefsActivity.this);
                upNow.setText(updateStatus());
                if (newer) {
                    AppLog.log(PrefsActivity.this, AppLog.SYS, "发现新版本 v" + r.version + "（当前 v"
                            + UpdateChecker.versionName(PrefsActivity.this) + "）");
                    UpdateChecker.show(PrefsActivity.this, r, false);
                } else {
                    Toast.makeText(PrefsActivity.this, "已是最新版本 v" + r.version, Toast.LENGTH_SHORT).show();
                }
            }));
        });

        // ============ 关于 ============
        LinearLayout aboutRow = new LinearLayout(this);
        aboutRow.setOrientation(LinearLayout.HORIZONTAL);
        aboutRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams arl = new LinearLayout.LayoutParams(-1, -2);
        arl.topMargin = dp(20);
        box.addView(aboutRow, arl);

        ImageView logo = new ImageView(this);
        try { logo.setImageDrawable(getDrawable(R.mipmap.ic_launcher)); } catch (Exception e) { }
        LinearLayout.LayoutParams lol = new LinearLayout.LayoutParams(dp(56), dp(56));
        aboutRow.addView(logo, lol);

        LinearLayout aboutTextCol = new LinearLayout(this);
        aboutTextCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams atcl = new LinearLayout.LayoutParams(0, -2, 1f);
        atcl.leftMargin = dp(12);
        aboutRow.addView(aboutTextCol, atcl);

        TextView aboutName = new TextView(this);
        aboutName.setText("小说写作助手 v2.21");
        aboutName.setTextColor(TEXT);
        aboutName.setTextSize(sz(16));
        aboutName.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        aboutTextCol.addView(aboutName);

        TextView aboutSub = new TextView(this);
        aboutSub.setText("纯原生 · 本地数据库 + 第三方 AI 直连");
        aboutSub.setTextColor(SUB);
        aboutSub.setTextSize(sz(12));
        LinearLayout.LayoutParams asl = new LinearLayout.LayoutParams(-1, -2);
        asl.topMargin = dp(4);
        aboutTextCol.addView(aboutSub, asl);

        TextView aboutRepo = new TextView(this);
        aboutRepo.setText("源码与版本：" + UpdateChecker.REPO + " ›");
        aboutRepo.setTextColor(ACCENT);
        aboutRepo.setTextSize(sz(11));
        LinearLayout.LayoutParams arpl = new LinearLayout.LayoutParams(-1, -2);
        arpl.topMargin = dp(6);
        aboutRepo.setOnClickListener(v -> UpdateChecker.openUrl(this, "https://github.com/" + UpdateChecker.REPO));
        aboutTextCol.addView(aboutRepo, arpl);
        Theme.unifyButtons(root);
    }

    /** 版本与更新卡片的状态行 */
    private String updateStatus() {
        String skip = state.settings.updateSkip == null ? "" : state.settings.updateSkip.trim();
        return "当前 v" + UpdateChecker.versionName(this) + "（versionCode " + UpdateChecker.versionCode(this) + "）"
                + "\n上次检查：" + UpdateChecker.lastCheckText(state.settings.updateLastCheck)
                + (skip.isEmpty() ? "" : " · 已跳过 v" + skip);
    }

    /**
     * 关注入口：优先唤起对应 App（深链），没装或唤不起时退回网页；
     * 邮箱始终走系统邮件客户端。
     */
    private void openChannel(String name, String appLink, String webUrl) {
        // 邮箱：直接交给系统邮件
        if (appLink.startsWith("mailto:")) {
            try {
                Intent mail = new Intent(Intent.ACTION_SENDTO, Uri.parse(appLink));
                mail.putExtra(Intent.EXTRA_SUBJECT, "小说写作助手 v2.04");
                startActivity(mail);
            } catch (Exception e) {
                AppLog.log(this, AppLog.UI, "打开邮件失败：" + e);
                Toast.makeText(this, "没有找到邮件客户端", Toast.LENGTH_SHORT).show();
            }
            return;
        }
        // 先试 App 深链
        try {
            Intent app = new Intent(Intent.ACTION_VIEW, Uri.parse(appLink));
            app.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(app);
            AppLog.log(this, AppLog.UI, "已唤起「" + name + "」客户端");
            return;
        } catch (Exception e) {
            AppLog.log(this, AppLog.UI, "未安装「" + name + "」客户端，改走网页：" + e.getClass().getSimpleName());
        }
        // 再退回网页
        try {
            Intent web = new Intent(Intent.ACTION_VIEW, Uri.parse(webUrl));
            startActivity(web);
        } catch (Exception e2) {
            AppLog.log(this, AppLog.UI, "打开「" + name + "」网页失败：" + e2);
            Toast.makeText(this, "没有找到能打开「" + name + "」的应用", Toast.LENGTH_SHORT).show();
        }
    }

    /** 全功能自检：后台逐项检测，主线程汇报结果，结果同时写入日志 */
    private void runSelfCheck(final Button btn, final TextView box) {
        btn.setEnabled(false);
        btn.setText("自检中…");
        box.setTextColor(SUB);
        box.setText("开始全功能自检…");
        Thread t = new Thread(new Runnable() {
            @Override public void run() {
                final StringBuilder out = new StringBuilder();
                final int[] fail = {0};
                final Context ctx = PrefsActivity.this;
                try {
                    AppState s = AppState.load(ctx);
                    boolean ok = s != null;
                    out.append("① 存档读写：").append(ok ? "正常 ✓" : "失败 ✗").append("\n");
                    if (!ok) fail[0]++;
                } catch (Exception e) { out.append("① 存档读写：异常 ").append(e).append(" ✗\n"); fail[0]++; }
                try {
                    List<AppDB.Novel> nvs = AppDB.get(ctx).getNovels();
                    out.append("② 数据库读写：正常（小说库 ").append(nvs == null ? 0 : nvs.size()).append(" 本） ✓\n");
                } catch (Exception e) { out.append("② 数据库读写：异常 ").append(e).append(" ✗\n"); fail[0]++; }
                try {
                    List<AppLog.Entry> es = AppLog.all(ctx);
                    File f = AppLog.exportToFile(ctx);
                    boolean fe = f != null && f.exists();
                    out.append("③ 日志系统：").append(es == null ? 0 : es.size()).append(" 条，导出 TXT ").append(fe ? "成功 ✓" : "失败 ✗").append("\n");
                    if (!fe) fail[0]++;
                } catch (Exception e) { out.append("③ 日志系统：异常 ").append(e).append(" ✗\n"); fail[0]++; }
                try {
                    AppState.Settings st = AppState.get().settings;
                    boolean ready = st.thirdPartyReady();
                    out.append("④ AI 配置：").append(ready
                            ? "完整（提供商 " + st.aiProvider + " / 模型 " + (st.aiModel.isEmpty() ? "默认" : st.aiModel) + "） ✓"
                            : "未配置（请到 AI 设置填 Key 与接口地址） ✗").append("\n");
                    if (!ready) fail[0]++;
                } catch (Exception e) { out.append("④ AI 配置：异常 ").append(e).append(" ✗\n"); fail[0]++; }
                boolean netOk = false;
                try {
                    java.net.Socket soc = new java.net.Socket();
                    try {
                        soc.connect(new java.net.InetSocketAddress("223.5.5.5", 53), 3000);
                        netOk = true;
                    } catch (Exception e2) { netOk = false; } finally { try { soc.close(); } catch (Exception e3) { } }
                } catch (Exception e) { netOk = false; }
                out.append("⑤ 网络连通：").append(netOk ? "可访问外网 ✓" : "不可达（TCP 探测；无网络环境属正常，不影响离线使用） ✗").append("\n");
                if (!netOk) fail[0]++;
                try {
                    int bg = Theme.bg(); int ac = Theme.accent();
                    out.append("⑥ 主题壁纸：正常（背景 #").append(String.format("%06X", bg & 0xFFFFFF))
                            .append(" / 强调 #").append(String.format("%06X", ac & 0xFFFFFF)).append("） ✓\n");
                } catch (Exception e) { out.append("⑥ 主题壁纸：异常 ").append(e).append(" ✗\n"); fail[0]++; }
                try {
                    RuleData.Platform[] plats = RuleData.all();
                    out.append("⑦ 投稿规则：").append(plats == null ? 0 : plats.length).append(" 家平台规则已内置 ✓\n");
                } catch (Exception e) { out.append("⑦ 投稿规则：异常 ").append(e).append(" ✗\n"); fail[0]++; }
                try {
                    AppState s = AppState.get();
                    AppState.Book cur = s.book();
                    out.append("⑧ 作品数据：小说库 ").append(s.books == null ? 0 : s.books.length).append(" 部")
                            .append(cur == null ? "" : "，当前「" + cur.displayTitle() + "」").append(" ✓\n");
                    List<AppDB.Novel> nvs2 = AppDB.get(ctx).getNovels();
                    int broken = 0;
                    if (nvs2 != null) for (AppDB.Novel n : nvs2) if (n.breakdown != null && !n.breakdown.trim().isEmpty()) broken++;
                    out.append("⑨ 拆书图谱：已拆 ").append(broken).append("/").append(nvs2 == null ? 0 : nvs2.size()).append(" 本 ✓\n");
                } catch (Exception e) { out.append("⑧ 作品与拆书图谱：异常 ").append(e).append(" ✗\n"); fail[0]++; }
                try {
                    int lv = Growth.level(ctx);
                    long chars = Growth.totalChars(ctx);
                    String dur = Growth.durationText(ctx);
                    out.append("⑩ 成长统计：Lv.").append(lv).append("（").append(Growth.title(lv))
                            .append("），字数 ").append(chars).append("，使用时长 ").append(dur).append(" ✓\n");
                } catch (Exception e) { out.append("⑩ 成长统计：异常 ").append(e).append(" ✗\n"); fail[0]++; }
                out.append("\n").append(fail[0] == 0 ? "全部通过，无异常 ✓" : "共 " + fail[0] + " 项异常，请按上面标记处理。");
                final String result = out.toString();
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        box.setTextColor(fail[0] == 0 ? ACCENT : 0xFFE57373);
                        box.setText(result);
                        btn.setEnabled(true);
                        btn.setText("重新全功能自检");
                    }
                });
                AppLog.log(PrefsActivity.this, AppLog.CHECK, result);
            }
        });
        t.setDaemon(true);
        t.start();
    }

    private TextView chip(String text, boolean sel) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(sz(13.5f));
        tv.setTypeface(Typeface.DEFAULT, sel ? Typeface.BOLD : Typeface.NORMAL);
        tv.setGravity(Gravity.CENTER);
        tv.setMinHeight(dp(Theme.H_CHIP));
        tv.setPadding(dp(8), dp(10), dp(8), dp(10));
        if (sel) {
            tv.setTextColor(0xFFFFFFFF);
            tv.setBackground(Theme.grad(this, Theme.R_MD, 0));
            tv.setElevation(0);
        } else {
            tv.setTextColor(TEXT);
            tv.setBackground(rounded(CARD, dp(Theme.R_MD), CARD));
        }
        return tv;
    }

    private int parseHex(String s) {
        return (int) Long.parseLong(s.substring(2), 16);
    }

    /** 主题选择色块：上为主题底色预览 + 强调色圆点，下为名称。 */
    private View themeTile(final String[] t) {
        final boolean sel = state.settings.themeName.equals(t[0]);
        int bg = parseHex(t[2]);
        int ac = parseHex(t[3]);
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER_HORIZONTAL);

        LinearLayout preview = new LinearLayout(this);
        preview.setGravity(Gravity.CENTER);
        preview.setBackground(rounded(bg, dp(Theme.R_MD), sel ? ac : LINE));
        View dot = new View(this);
        dot.setBackground(rounded(ac, dp(8), ac));
        preview.addView(dot, new LinearLayout.LayoutParams(dp(18), dp(18)));
        tile.addView(preview, new LinearLayout.LayoutParams(-1, dp(56)));

        TextView name = new TextView(this);
        name.setText(t[1]);
        name.setTextColor(sel ? ACCENT : SUB);
        name.setTextSize(sz(12));
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(-2, -2);
        nlp.topMargin = dp(8);
        tile.addView(name, nlp);

        tile.setOnClickListener(v -> {
            AppLog.log(PrefsActivity.this, AppLog.CFG, "切换主题风格：" + t[0]);
            state.settings.themeName = t[0];
            save();
            render();
        });
        return tile;
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_BACKUP && resultCode == RESULT_OK && data != null && data.getData() != null) {
            final android.net.Uri uri = data.getData();
            new AlertDialog.Builder(this)
                    .setTitle("确认恢复")
                    .setMessage("恢复会用备份里的内容覆盖当前全部数据：作品、对话、拆书结果、AI 配置、账号、Skill、主题设置。当前数据不会自动留存，建议先备份一份。")
                    .setPositiveButton("覆盖并恢复", (d, w) -> doRestore(uri))
                    .setNegativeButton("取消", null)
                    .show();
            return;
        }
        if (requestCode == REQ_WALLPAPER && resultCode == RESULT_OK && data != null && data.getData() != null) {
            try {
                File out = new File(getFilesDir(), "wallpaper.jpg");
                InputStream in = getContentResolver().openInputStream(data.getData());
                if (in == null) throw new IllegalStateException("无法读取所选图片");
                FileOutputStream fos = new FileOutputStream(out);
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) fos.write(buf, 0, n);
                fos.close();
                in.close();
                Theme.invalidateCache();
                state.settings.wallpaperPath = out.getAbsolutePath();
                AppLog.log(this, AppLog.CFG, "设置自定义壁纸：" + out.getName());
                save();
                render();
                Toast.makeText(this, "壁纸已应用", Toast.LENGTH_SHORT).show();
            } catch (Exception e) {
                AppLog.log(this, AppLog.SYS, "壁纸读取失败：" + e.getMessage());
                Toast.makeText(this, "图片读取失败，请换一张试试", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void save() {
        state.save(this);
    }

    // ================= 备份 / 恢复 =================

    private void doSeedApk(final TextView lastView) {
        final android.app.AlertDialog dlg = new android.app.AlertDialog.Builder(this)
                .setTitle("正在生成自带数据的安装包")
                .setMessage("准备中…")
                .setCancelable(false)
                .create();
        dlg.show();
        new Thread(() -> {
            SeedApk.Result r = SeedApk.generate(this, s -> runOnUiThread(() -> {
                if (dlg.isShowing()) dlg.setMessage(s);
            }));
            runOnUiThread(() -> {
                if (dlg.isShowing()) dlg.dismiss();
                if (!r.ok) {
                    new android.app.AlertDialog.Builder(this)
                            .setTitle("生成失败")
                            .setMessage(r.error)
                            .setPositiveButton("知道了", null)
                            .show();
                    return;
                }
                String size = String.format(java.util.Locale.CHINA, "%.1f MB", r.size / 1048576.0);
                String line = "自带数据包 v" + r.version + " · " + r.novels + " 本 / " + r.chars + " 字 · "
                        + r.skills + " 个 Skill · " + size;
                Backup.setLastInfo(this, line);
                if (lastView != null) lastView.setText("上次备份：" + line);
                StringBuilder sb = new StringBuilder();
                sb.append("文件：").append(r.name).append("\n");
                sb.append("大小：").append(size).append("\n");
                sb.append("内容：").append(r.novels).append(" 本作品 / ").append(r.chars).append(" 字 · ")
                        .append(r.skills).append(" 个 Skill · ").append(r.files).append(" 个文件\n\n");
                if (!r.publicPath.isEmpty()) sb.append("已存到：").append(r.publicPath).append("\n\n");
                sb.append("下一步：点「立即安装」，系统会覆盖安装这个包并保留数据。\n");
                sb.append("换手机：把这个 APK 拷过去安装，第一次打开自动导入，不用再选备份文件。\n");
                sb.append("注意：签名密钥换成了软件专属密钥，旧版本（v2.18 及以前）装了本包会提示签名不一致，需要先卸载旧版再装。");
                new android.app.AlertDialog.Builder(this)
                        .setTitle("安装包已生成")
                        .setMessage(sb.toString())
                        .setPositiveButton("立即安装", (d, w) -> SeedApk.install(this, r.file))
                        .setNegativeButton("稍后", null)
                        .show();
            });
        }, "seedapk").start();
    }

    private void doBackup(final TextView lastView) {
        final android.app.AlertDialog dlg = new android.app.AlertDialog.Builder(this)
                .setTitle("正在备份")
                .setMessage("准备中…")
                .setCancelable(false)
                .create();
        dlg.show();
        final String[] msg = {"准备中…"};
        new Thread(() -> {
            Backup.Info info = Backup.backup(this, s -> {
                msg[0] = s;
                runOnUiThread(() -> {
                    if (dlg.isShowing()) dlg.setMessage(s);
                });
            });
            runOnUiThread(() -> {
                if (dlg.isShowing()) dlg.dismiss();
                if (!info.ok) {
                    AppLog.log(this, AppLog.SYS, "备份失败：" + info.error);
                    new android.app.AlertDialog.Builder(this)
                            .setTitle("备份失败")
                            .setMessage(info.error)
                            .setPositiveButton("知道了", null)
                            .show();
                    return;
                }
                String size = String.format(java.util.Locale.CHINA, "%.1f MB", info.size / 1048576.0);
                String last = "v" + info.version + " · " + info.novels + " 本 / " + info.chars + " 字 · "
                        + info.skills + " 个 Skill · " + info.files + " 个文件 · " + size;
                Backup.setLastInfo(this, last);
                String tag = lastView == null ? null : "backupLast";
                if (lastView != null) lastView.setText("上次备份：" + last);
                AppLog.log(this, AppLog.SYS, "备份完成：" + info.name + " · " + last);
                StringBuilder sb = new StringBuilder();
                sb.append("文件：").append(info.name).append("\n");
                sb.append("大小：").append(size).append("\n");
                sb.append("内容：").append(info.novels).append(" 本作品 / ").append(info.chars).append(" 字 · ")
                        .append(info.skills).append(" 个 Skill · ").append(info.files).append(" 个文件\n\n");
                sb.append("应用内位置：\n").append(info.file == null ? "" : info.file.getAbsolutePath()).append("\n\n");
                if (!info.publicPath.isEmpty())
                    sb.append("另存到：").append(info.publicPath).append("\n");
                else
                    sb.append("（没写进「下载」目录，卸载前请先把上面这个文件拷出去）\n");
                sb.append("\n换手机：装同一个 APK → 软件设置 → 从备份恢复 → 选这个 zip。");
                final String path = info.publicPath.isEmpty()
                        ? (info.file == null ? "" : info.file.getAbsolutePath()) : info.publicPath;
                new android.app.AlertDialog.Builder(this)
                        .setTitle("备份完成")
                        .setMessage(sb.toString())
                        .setPositiveButton("复制路径", (d, w) -> {
                            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("backup", path));
                            Toast.makeText(this, "已复制", Toast.LENGTH_SHORT).show();
                        })
                        .setNegativeButton("关闭", null)
                        .show();
            });
        }, "backup").start();
    }

    private void pickBackup() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/zip", "application/octet-stream", "*/*"});
        try {
            startActivityForResult(i, REQ_BACKUP);
        } catch (Exception e) {
            Toast.makeText(this, "打不开文件选择器：" + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void doRestore(final android.net.Uri uri) {
        final android.app.AlertDialog dlg = new android.app.AlertDialog.Builder(this)
                .setTitle("正在恢复")
                .setMessage("准备中…")
                .setCancelable(false)
                .create();
        dlg.show();
        new Thread(() -> {
            Backup.Info info = Backup.restore(this, uri, s -> runOnUiThread(() -> {
                if (dlg.isShowing()) dlg.setMessage(s);
            }));
            runOnUiThread(() -> {
                if (dlg.isShowing()) dlg.dismiss();
                if (!info.ok) {
                    AppLog.log(this, AppLog.SYS, "恢复失败：" + info.error);
                    new android.app.AlertDialog.Builder(this)
                            .setTitle("恢复失败")
                            .setMessage(info.error)
                            .setPositiveButton("知道了", null)
                            .show();
                    return;
                }
                AppLog.log(this, AppLog.SYS, "恢复完成：来自 v" + info.version + " 的备份");
                new android.app.AlertDialog.Builder(this)
                        .setTitle("恢复完成")
                        .setMessage("已恢复 v" + info.version + " 的备份：\n"
                                + info.novels + " 本作品 / " + info.chars + " 字 · "
                                + info.skills + " 个 Skill\n\n"
                                + "设置与数据库已经换成备份里的版本。为了让系统重新读取这些设置，需要重启一次软件。")
                        .setPositiveButton("立即重启", (d, w) -> restartApp())
                        .setNegativeButton("稍后手动重开", (d, w) -> finishAffinity())
                        .setCancelable(false)
                        .show();
            });
        }, "restore").start();
    }

    /** 重建任务栈后杀掉当前进程，确保 SharedPreferences 重新从磁盘加载 */
    private void restartApp() {
        try {
            Intent i = new Intent(this, MainActivity.class);
            i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            int flags = android.os.Build.VERSION.SDK_INT >= 23
                    ? android.app.PendingIntent.FLAG_CANCEL_CURRENT | android.app.PendingIntent.FLAG_IMMUTABLE
                    : android.app.PendingIntent.FLAG_CANCEL_CURRENT;
            android.app.PendingIntent pi = android.app.PendingIntent.getActivity(this, 7001, i, flags);
            android.app.AlarmManager am = (android.app.AlarmManager) getSystemService(Context.ALARM_SERVICE);
            if (am != null) am.set(android.app.AlarmManager.RTC, System.currentTimeMillis() + 400, pi);
        } catch (Exception ignore) {
        }
        finishAffinity();
        android.os.Process.killProcess(android.os.Process.myPid());
    }

    /** 全功能自检：边跑边出结果 */
    private void openSelfCheck() {
        final TextView tv = new TextView(this);
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setTextSize(sz(9.5f));
        tv.setTextColor(TEXT);
        tv.setTextIsSelectable(true);
        tv.setPadding(dp(12), dp(8), dp(12), dp(8));
        tv.setText("正在自检，稍候…\n（AI 真实请求最多等 50 秒）");
        final ScrollView sv = new ScrollView(this);
        sv.addView(tv);
        final SelfCheck sc = new SelfCheck(this);
        final AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle("全功能自检")
                .setView(sv)
                .setPositiveButton("复制结果", (d, w) -> {
                    ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("self-check", sc.text()));
                    Toast.makeText(this, "已复制", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("关闭", null)
                .create();
        dlg.show();
        sc.run(new SelfCheck.Listener() {
            @Override public void onText(final String full) {
                runOnUiThread(() -> {
                    tv.setText(full);
                    sv.post(() -> sv.fullScroll(View.FOCUS_DOWN));
                });
            }
            @Override public void onDone(final int fail, final int warn, final String conclusion) {
                runOnUiThread(() -> {
                    AppLog.log(PrefsActivity.this, AppLog.CFG, "全功能自检：" + conclusion);
                    if (fail == 0) Toast.makeText(PrefsActivity.this, "自检完成：" + conclusion, Toast.LENGTH_SHORT).show();
                    else Toast.makeText(PrefsActivity.this, "自检完成：" + conclusion + "，看红色 ✗", Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private TextView sectionTitle(String s) {
        return sectionTitle(s, false);
    }

    private TextView sectionTitle(String s, boolean major) {
        TextView t;
        if (major) {
            t = Theme.section(this, s);
        } else {
            t = new TextView(this);
            t.setText(s);
            t.setTextColor(SUB);
            t.setTextSize(sz(12.5f));
            t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(major ? 26 : 14);
        lp.bottomMargin = dp(major ? 8 : 3);
        t.setLayoutParams(lp);
        return t;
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
