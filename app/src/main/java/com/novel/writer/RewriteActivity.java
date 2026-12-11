package com.novel.writer;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.provider.DocumentsContract;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * 分段改写工具：
 * 1. 粘贴本地小说原文 → 按句切分
 * 2. 逐句展示原句，用户手动改写或点 AI 改写
 * 3. 切句自动保存，退出页面/APP 自动存进度（真实落盘到文件）
 * 4. 再次进入可选择继续上次进度或新建
 * 5. 全部改完后汇总全文，可复制 / 可自选任意目录保存（SAF）
 */
public class RewriteActivity extends Activity {

    private static final String PREF = "rewrite_progress";
    private static final String KEY_ORIGINALS = "originals";
    private static final String KEY_REWRITES = "rewrites";
    private static final String KEY_IDX = "idx";
    private static final String KEY_TREE = "save_tree_uri";
    private static final String KEY_TREE_NAME = "save_tree_name";
    /** 旧版仅存 SharedPreferences 时的兼容标记 */
    private static final String LEGACY = "rewrite_progress";

    private static final int REQ_TREE = 2001;   // 选择保存文件夹
    private static final int REQ_CREATE = 2002; // 另存为（系统文件选择器）
    private static final int REQ_IMPORT = 2003; // 批量导入 TXT
    private static final String KEY_CHUNK = "offline_chunk_chars";

    private int DARK, CARD, ACCENT, TEXT, SUB, LINE;
    private void applyTheme() {
        DARK = Theme.onAccent(); CARD = Theme.card(); ACCENT = Theme.accent();
        TEXT = Theme.text(); SUB = Theme.sub(); LINE = Theme.line();
    }
    private float sz(float b) { return Theme.fs(b); }
    private int dp(int v) { return (int)(v * Theme.SPACE * getResources().getDisplayMetrics().density + 0.5f); }

    private LinearLayout root;
    private String[] originals;
    private String[] rewrites;
    private int idx = 0;
    private int stage = 0; // 0=导入, 3=章节目录, 1=逐句改写, 2=完成汇总
    private ScrollView svRef; // 保存 ScrollView 引用，用于滚动定位

    /** 离线 AI 分章结果：每一章对应 originals 数组的一段区间 */
    private final List<ChapterSplitter.Chapter> chapters = new ArrayList<>();
    /** 当前正在改写的章（chapters 下标），-1 表示没有分章 */
    private int curChap = -1;
    /** 批量导入进行中，防止重复点 */
    private boolean importing = false;

    /** 待写入的内容（系统选择器返回后再落盘） */
    private String pendingText = null;
    /** 待写入的文件名（不含 .txt） */
    private String pendingFileName = null;
    /** 选完文件夹后是否立刻保存 */
    private boolean saveAfterPick = false;
    /** 上一次保存成功的可读路径，用于页面回显 */
    private String lastSavedPath = "";
    /** 完成后是否已经弹过保存提示 */
    private boolean promptShown = false;
    /** 上次用户输入的文件名，重绘后回填 */
    private String lastNameInput = "";
    /** 本次成品是否已经过 Skill 质检 */
    private boolean autoChecked = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AppLog.init(this);
        AppState.load(this);
        applyTheme();
        Theme.applyStatusBar(this);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        AppLog.log(this, AppLog.UI, "进入分段改写工具");

        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0x00000000);
        root.setPadding(0, Theme.statusBarHeight(this), 0, 0);
        setContentView(Theme.shell(this, root));

        // 官方窗口inset监听：键盘弹起时自动上推底部内容
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int bottomInset = insets.getSystemWindowInsetBottom();
            root.setPadding(0, Theme.statusBarHeight(this), 0, bottomInset);
            return insets;
        });

        root.addView(buildHeader());

        // 从别的模块送进来的正文（小说库/阅读页 → 分段改写）：txt 落缓存文件，这里读回来直接分章
        String inPath = getIntent().getStringExtra("path");
        if (inPath != null && !inPath.trim().isEmpty()) {
            String txt = readLocalText(inPath);
            if (txt != null && txt.trim().length() > 50) {
                String book = getIntent().getStringExtra("title");
                render();
                AppLog.log(this, AppLog.UI, "接收外部作品进入分段改写：" + txt.length() + " 字");
                segmentAsync(txt, book == null ? "" : book);
                return;
            }
        }

        // 检测是否有未完成进度：自动恢复，不弹窗
        if (hasSavedProgress()) {
            loadProgress();
            loadChapters();
            if (chapters.isEmpty() && originals != null && originals.length > 0) {
                // 老版本进度没有分章：合成一章，保证「一章一章」的入口一致
                chapters.add(new ChapterSplitter.Chapter("", "全文（未分章）", 0, originals.length,
                        charsBetween(0, originals.length)));
                curChap = 0;
                saveChapters();
            }
            stage = chapters.isEmpty() ? 1 : 3;
            render();
            AppLog.log(this, AppLog.UI, "自动恢复上次改写进度，共 " + chapters.size() + " 章");
        } else {
            render();
        }
    }

    private View buildHeader() {
        String title = "分段改写";
        String sub = null;
        if (stage == 3) {
            title = "章节目录";
            sub = chapters.size() + " 章 · " + (originals == null ? 0 : originals.length)
                    + " 句 · 已改写 " + countRewritten() + " 句";
        } else if (stage == 1 && curChap >= 0 && curChap < chapters.size()) {
            ChapterSplitter.Chapter c = chapters.get(curChap);
            title = "分段改写";
            sub = c.title + " · 本章 " + c.count() + " 句";
        }
        String tp = AppState.get().settings.targetPlatform;
        if (tp != null && !tp.trim().isEmpty() && sub != null) {
            sub = sub + " · 对齐「" + tp.trim() + "」";
        }
        return Theme.pageHeader(this, title, sub, v -> routeBack());
    }

    /** 返回路径：改写页 → 目录 → 导入页 → 退出 */
    private void routeBack() {
        if (stage == 1 || stage == 2) {
            if (originals != null) saveProgress();
            stage = 3;
            render();
        } else if (stage == 3) {
            stage = 0;
            render();
        } else {
            finish();
        }
    }

    @Override
    public void onBackPressed() {
        if (stage == 1 || stage == 3 || stage == 2) {
            routeBack();
        } else {
            super.onBackPressed();
        }
    }

    private void render() {
        root.removeAllViews();
        root.addView(buildHeader());
        if (stage == 0) renderImport();
        else if (stage == 3) renderChapters();
        else if (stage == 1) renderRewrite();
        else renderDone();
        Theme.unifyButtons(root);
    }

    // ===== 进度持久化（真实文件落盘）=====
    private SharedPreferences pref() { return getSharedPreferences(PREF, MODE_PRIVATE); }

    /**
     * 进度目录：外部应用专属目录（文件管理器可见），外部不可用时退到内部私有目录。
     * 原文和改写分两个文件存放，不再混在一个 json 里。
     */
    private File progressDir() {
        File base = null;
        try {
            base = getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS);
        } catch (Exception ignore) {}
        if (base == null) base = new File(getFilesDir(), "docs");
        if (!base.exists()) base.mkdirs();
        return base;
    }

    /** 原文单独一个文件，逐句一行 */
    private File originalsFile() { return new File(progressDir(), "原文_original.txt"); }

    /** 改写单独一个文件，逐句一行；空行表示该句还没改写 */
    private File rewritesFile() { return new File(progressDir(), "改写_rewrite.txt"); }

    private boolean hasSavedProgress() {
        try {
            File f = originalsFile();
            if (f.exists() && f.length() > 0) return true;
        } catch (Exception ignore) {}
        // 兼容旧版本把原文和改写合存在 SharedPreferences 里的进度
        return !pref().getString(PREF, "").isEmpty();
    }

    private void saveProgress() {
        if (originals == null) return;
        try {
            // 1) 原文 → 原文_original.txt，逐句一行
            StringBuilder o = new StringBuilder();
            for (int i = 0; i < originals.length; i++) {
                if (i > 0) o.append("\n");
                o.append(originals[i] == null ? "" : originals[i]);
            }
            writeFile(originalsFile(), o.toString());

            // 2) 改写 → 改写_rewrite.txt，逐句一行；空行=该句尚未改写
            StringBuilder r = new StringBuilder();
            for (int i = 0; i < originals.length; i++) {
                if (i > 0) r.append("\n");
                String rw = (rewrites != null && i < rewrites.length && rewrites[i] != null) ? rewrites[i] : "";
                r.append(rw);
            }
            writeFile(rewritesFile(), r.toString());

            // 3) 只把"当前第几句"这类元信息放 SharedPreferences，不存正文
            pref().edit().putInt(KEY_IDX, idx).apply();

            AppLog.log(this, AppLog.SAVE, "进度已分文件保存：原文 " + originalsFile().getName()
                    + "(" + originalsFile().length() + "B) / 改写 " + rewritesFile().getName()
                    + "(" + rewritesFile().length() + "B)，当前第 " + (idx + 1) + " 句");
            if (!chapters.isEmpty()) saveChapters();
        } catch (Exception e) {
            AppLog.log(this, AppLog.SYS, "保存进度失败：" + e.getMessage());
        }
    }

    private void writeFile(File f, String content) throws Exception {
        FileOutputStream fos = new FileOutputStream(f);
        fos.write(content.getBytes("UTF-8"));
        fos.flush();
        fos.close();
    }

    private String readFile(File f) throws Exception {
        byte[] buf = new byte[(int) f.length()];
        FileInputStream fis = new FileInputStream(f);
        int n = fis.read(buf);
        fis.close();
        return n > 0 ? new String(buf, 0, n, "UTF-8") : "";
    }

    private void loadProgress() {
        try {
            File of = originalsFile();
            if (!of.exists() || of.length() == 0) {
                loadLegacyProgress();
                return;
            }
            String raw = readFile(of);
            String[] lines = raw.split("\n", -1);
            originals = new String[lines.length];
            for (int i = 0; i < lines.length; i++) originals[i] = lines[i];

            String rwRaw = "";
            File rf = rewritesFile();
            if (rf.exists() && rf.length() > 0) rwRaw = readFile(rf);
            String[] rwLines = rwRaw.split("\n", -1);
            rewrites = new String[originals.length];
            for (int i = 0; i < originals.length; i++) {
                String s = i < rwLines.length ? rwLines[i] : "";
                rewrites[i] = s.trim().isEmpty() ? null : s;
            }

            idx = pref().getInt(KEY_IDX, 0);
            if (idx >= originals.length) idx = originals.length - 1;
            if (idx < 0) idx = 0;
            AppLog.log(this, AppLog.UI, "恢复改写进度（分文件读取）：" + originals.length
                    + " 句，当前第 " + (idx + 1) + " 句，已改写 " + countRewritten() + " 句");
        } catch (Exception e) {
            AppLog.log(this, AppLog.SYS, "读取改写进度失败：" + e.getMessage());
            originals = null; rewrites = null; idx = 0;
        }
    }

    /** 兼容旧版把原文+改写合并存在一个 json 的进度 */
    private void loadLegacyProgress() throws Exception {
        String json = pref().getString(PREF, "");
        if (json.isEmpty()) return;
        JSONObject o = new JSONObject(json);
        JSONArray arr = o.getJSONArray(KEY_ORIGINALS);
        originals = new String[arr.length()];
        for (int i = 0; i < arr.length(); i++) originals[i] = arr.getString(i);
        JSONArray rw = o.getJSONArray(KEY_REWRITES);
        rewrites = new String[rw.length()];
        for (int i = 0; i < rw.length(); i++) {
            String s = rw.getString(i);
            rewrites[i] = s.isEmpty() ? null : s;
        }
        idx = o.optInt(KEY_IDX, 0);
        if (idx >= originals.length) idx = originals.length - 1;
        if (idx < 0) idx = 0;
        AppLog.log(this, AppLog.UI, "恢复旧版合并进度：" + originals.length + " 句");
        saveProgress(); // 迁移到分文件结构
        pref().edit().remove(PREF).apply();
    }

    // ===== 分章结果持久化 =====
    private File chaptersFile() { return new File(progressDir(), "章节_chapters.json"); }

    /** 每章的句子区间落盘，下次进来自动回到章节目录 */
    private void saveChapters() {
        try {
            JSONArray arr = new JSONArray();
            for (ChapterSplitter.Chapter c : chapters) {
                JSONObject o = new JSONObject();
                o.put("b", c.book == null ? "" : c.book);
                o.put("t", c.title == null ? "" : c.title);
                o.put("s", c.start);
                o.put("e", c.end);
                o.put("c", c.chars);
                arr.put(o);
            }
            writeFile(chaptersFile(), arr.toString());
        } catch (Exception e) {
            AppLog.log(this, AppLog.SYS, "保存章节表失败：" + e.getMessage());
        }
    }

    private void loadChapters() {
        chapters.clear();
        try {
            File f = chaptersFile();
            if (!f.exists() || f.length() == 0) return;
            JSONArray arr = new JSONArray(readFile(f));
            int limit = originals == null ? 0 : originals.length;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                int s = o.optInt("s", 0), e2 = o.optInt("e", 0);
                if (limit > 0) {
                    s = Math.max(0, Math.min(s, limit));
                    e2 = Math.max(s, Math.min(e2, limit));
                }
                if (e2 <= s) continue;
                chapters.add(new ChapterSplitter.Chapter(o.optString("b", ""), o.optString("t", "未命名章"),
                        s, e2, o.optInt("c", 0)));
            }
            AppLog.log(this, AppLog.UI, "恢复章节表：" + chapters.size() + " 章");
        } catch (Exception e) {
            AppLog.log(this, AppLog.SYS, "读取章节表失败：" + e.getMessage());
        }
    }

    private void clearChaptersFile() {
        try {
            File f = chaptersFile();
            if (f.exists()) f.delete();
        } catch (Exception ignore) {}
        chapters.clear();
        curChap = -1;
    }

    /** [s,e) 区间的总字数 */
    private int charsBetween(int s, int e) {
        if (originals == null) return 0;
        int n = 0;
        for (int i = Math.max(0, s); i < Math.min(e, originals.length); i++) {
            n += originals[i] == null ? 0 : originals[i].length();
        }
        return n;
    }

    private int chapStart() {
        if (curChap >= 0 && curChap < chapters.size()) return chapters.get(curChap).start;
        return 0;
    }

    private int chapEnd() {
        if (curChap >= 0 && curChap < chapters.size()) return Math.min(chapters.get(curChap).end,
                originals == null ? 0 : originals.length);
        return originals == null ? 0 : originals.length;
    }

    private int countRewrittenIn(int s, int e) {
        int n = 0;
        if (rewrites == null) return 0;
        for (int i = Math.max(0, s); i < Math.min(e, rewrites.length); i++) {
            if (rewrites[i] != null && !rewrites[i].isEmpty()) n++;
        }
        return n;
    }

    /** 还没改完的章数（整章全部句子都有改写才算改完） */
    private int pendingChapters() {
        int n = 0;
        for (ChapterSplitter.Chapter c : chapters) {
            if (countRewrittenIn(c.start, c.end) < c.count()) n++;
        }
        return n;
    }

    /** 只清持久化数据，保留内存中的数组（否则"返回继续修改"会空指针） */
    private void clearProgress() {
        try {
            File of = originalsFile();
            if (of.exists()) of.delete();
            File rf = rewritesFile();
            if (rf.exists()) rf.delete();
            File cf = chaptersFile();
            if (cf.exists()) cf.delete();
        } catch (Exception e) {
            AppLog.log(this, AppLog.SYS, "清除进度文件失败：" + e.getMessage());
        }
        // 只清进度相关键，保留已设置的保存文件夹
        pref().edit().remove(PREF).remove(KEY_IDX).apply();
    }

    /** 彻底重置：清持久化 + 清内存 */
    private void resetAll() {
        autoChecked = false;
        clearProgress();
        clearChaptersFile();
        originals = null; rewrites = null; idx = 0;
    }

    @Override
    protected void onPause() {
        super.onPause();
        // 退出页面自动保存进度
        if (stage == 1 && originals != null) {
            saveProgress();
            AppLog.log(this, AppLog.UI, "页面暂停，自动保存改写进度");
        }
    }

    // ===== 阶段 0：导入原文 =====
    private void renderImport() {
        ScrollView sv = new ScrollView(this);
        svRef = sv;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(16), dp(18), dp(24));
        sv.addView(box);

        // 已有进度时，顶部给一个「继续上次」的入口，避免误以为要从头再来
        if (originals != null && originals.length > 0) {
            LinearLayout resumeCard = new LinearLayout(this);
            resumeCard.setOrientation(LinearLayout.VERTICAL);
            resumeCard.setBackground(rounded(CARD, dp(Theme.R_MD), LINE));
            resumeCard.setPadding(dp(16), dp(14), dp(16), dp(14));

            TextView t = new TextView(this);
            t.setText("有未完成的改写：" + chapters.size() + " 章 / " + originals.length
                    + " 句（已改写 " + countRewritten() + " 句）");
            t.setTextColor(TEXT); t.setTextSize(sz(13));
            resumeCard.addView(t);

            Button go = Theme.btnAccent(this, "继续上次改写 →");
            LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(-1, dp(Theme.H_BTN));
            glp.topMargin = dp(10);
            resumeCard.addView(go, glp);
            go.setOnClickListener(v -> { stage = chapters.isEmpty() ? 1 : 3; render(); });

            TextView hint2 = new TextView(this);
            hint2.setText("在下面重新导入会覆盖这份进度。");
            hint2.setTextColor(SUB); hint2.setTextSize(sz(11));
            LinearLayout.LayoutParams h2lp = new LinearLayout.LayoutParams(-1, -2);
            h2lp.topMargin = dp(8);
            resumeCard.addView(hint2, h2lp);

            LinearLayout.LayoutParams rclp = new LinearLayout.LayoutParams(-1, -2);
            rclp.bottomMargin = dp(14);
            box.addView(resumeCard, rclp);
        }

        TextView tip = new TextView(this);
        tip.setText("两种导入方式：① 直接粘贴；② 批量导入 TXT（可多选，整本小说也行）。\n"
                + "导入后先用离线 AI 自动分章——识别「第X章 / 第X回 / 楔子 / 番外 / Chapter N」等标题；没有标题就按段落边界自动切段。分完一章一章列出来，点进去一句一句改写。"
                + "全程本地运算，不联网、不消耗 AI Key。");
        tip.setTextColor(SUB); tip.setTextSize(sz(13));
        tip.setLineSpacing(dp(3), 1.2f);
        box.addView(tip);

        // ==== 批量导入 TXT ====
        TextView secImport = Theme.section(this, "批量导入");
        LinearLayout.LayoutParams silp = new LinearLayout.LayoutParams(-1, -2);
        silp.topMargin = dp(16);
        box.addView(secImport, silp);

        Button importBtn = Theme.btnAccent(this, "📥 批量导入 TXT（可多选）");
        LinearLayout.LayoutParams iblp = new LinearLayout.LayoutParams(-1, dp(Theme.H_BTN));
        iblp.topMargin = dp(8);
        box.addView(importBtn, iblp);
        importBtn.setOnClickListener(v -> confirmImportReplace());

        TextView importHint = new TextView(this);
        importHint.setText("支持一次选多本，书名取文件名；UTF-8 / GBK 自动识别。导入即替换当前进度。");
        importHint.setTextColor(SUB); importHint.setTextSize(sz(11));
        importHint.setLineSpacing(dp(2), 1.15f);
        LinearLayout.LayoutParams ihlp = new LinearLayout.LayoutParams(-1, -2);
        ihlp.topMargin = dp(6);
        box.addView(importHint, ihlp);

        // ==== 离线分章密度 ====
        TextView secMode = Theme.section(this, "没有章节标题时，每段大约多少字");
        LinearLayout.LayoutParams smlp = new LinearLayout.LayoutParams(-1, -2);
        smlp.topMargin = dp(18);
        box.addView(secMode, smlp);

        LinearLayout modeRow = new LinearLayout(this);
        modeRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams mrlp = new LinearLayout.LayoutParams(-1, -2);
        mrlp.topMargin = dp(8);
        box.addView(modeRow, mrlp);

        final int[] lens = {0, 1500, 2500, 4000};
        final String[] labels = {"自动识别", "1500字", "2500字", "4000字"};
        final int cur = pref().getInt(KEY_CHUNK, 0);
        final List<TextView> chips = new ArrayList<>();
        for (int i = 0; i < lens.length; i++) {
            final int value = lens[i];
            TextView chip = Theme.chip(this, labels[i]);
            boolean on = cur == value;
            chip.setBackground(Theme.bg(this, on ? Theme.accentSoft() : CARD, Theme.R_SM, on ? ACCENT : LINE));
            chip.setTextColor(on ? ACCENT : TEXT);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, dp(34), 1f);
            if (i > 0) clp.leftMargin = dp(6);
            modeRow.addView(chip, clp);
            chips.add(chip);
            chip.setOnClickListener(v -> {
                pref().edit().putInt(KEY_CHUNK, value).apply();
                for (int k = 0; k < chips.size(); k++) {
                    boolean sel = lens[k] == value;
                    chips.get(k).setBackground(Theme.bg(this, sel ? Theme.accentSoft() : CARD,
                            Theme.R_SM, sel ? ACCENT : LINE));
                    chips.get(k).setTextColor(sel ? ACCENT : TEXT);
                }
                AppLog.log(this, AppLog.CFG, "离线分段密度设为：" + (value == 0 ? "自动识别章节标题" : value + " 字/段"));
            });
        }

        TextView secPaste = Theme.section(this, "或者直接粘贴");
        LinearLayout.LayoutParams splp = new LinearLayout.LayoutParams(-1, -2);
        splp.topMargin = dp(18);
        box.addView(secPaste, splp);

        final EditText et = new EditText(this);
        et.setHint("在这里粘贴小说内容……");
        et.setTextSize(sz(14));
        et.setTextColor(TEXT); et.setHintTextColor(SUB);
        et.setBackground(rounded(CARD, dp(Theme.R_MD), LINE));
        et.setPadding(dp(16), dp(16), dp(16), dp(16));
        et.setMinLines(10);
        et.setGravity(Gravity.TOP);
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        LinearLayout.LayoutParams etlp = new LinearLayout.LayoutParams(-1, -2);
        etlp.topMargin = dp(12);
        box.addView(et, etlp);

        Button start = Theme.btnGhost(this, "离线分段，生成章节目录");
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, dp(Theme.H_BTN));
        slp.topMargin = dp(16);
        box.addView(start, slp);

        start.setOnClickListener(v -> {
            final String text = et.getText().toString().trim();
            if (text.isEmpty()) {
                Toast.makeText(this, "请先粘贴小说内容，或点上面「批量导入 TXT」", Toast.LENGTH_SHORT).show();
                return;
            }
            if (originals != null && originals.length > 0) {
                new Theme.DialogBuilder(this)
                        .setTitle("粘贴会替换当前进度")
                        .setMessage("当前有 " + chapters.size() + " 章 / " + originals.length
                                + " 句（已改写 " + countRewritten() + " 句），继续会清空这次改写内容。")
                        .setPositiveButton("继续", (d, w) -> segmentAsync(text, ""))
                        .setNegativeButton("取消", null)
                        .show();
                return;
            }
            segmentAsync(text, "");
        });

        root.addView(sv);
    }

    private List<String> splitSentences(String text) {
        List<String> out = new ArrayList<>();
        String[] lines = text.split("\n");
        for (String line : lines) {
            line = line.trim();
            if (line.isEmpty()) continue;
            StringBuilder cur = new StringBuilder();
            for (int i = 0; i < line.length(); i++) {
                char c = line.charAt(i);
                cur.append(c);
                if (c == '。' || c == '！' || c == '？' || c == '；' || c == '…' || c == '.' || c == '!' || c == '?') {
                    String s = cur.toString().trim();
                    if (!s.isEmpty()) out.add(s);
                    cur.setLength(0);
                }
            }
            if (cur.length() > 0) {
                String s = cur.toString().trim();
                if (!s.isEmpty()) out.add(s);
            }
        }
        return out;
    }

    // ===== 离线分章 / 批量导入 =====

    /** 0=自动识别章节标题，其它=每段目标字数 */
    private int chunkSetting() {
        int v = pref().getInt(KEY_CHUNK, 0);
        return v < 500 ? 0 : v;
    }

    /** 导入会覆盖当前进度，先确认 */
    private void confirmImportReplace() {
        if (originals != null && originals.length > 0) {
            new Theme.DialogBuilder(this)
                    .setTitle("导入会替换当前进度")
                    .setMessage("当前有 " + chapters.size() + " 章 / " + originals.length
                            + " 句的进度（已改写 " + countRewritten() + " 句）。继续导入会清空这次改写内容，进度文件也会重建。")
                    .setPositiveButton("选择文件继续", (d, w) -> pickTextFiles(false))
                    .setNeutralButton("追加到现有内容", (d, w) -> pickTextFiles(true))
                    .setNegativeButton("取消", null)
                    .show();
        } else {
            pickTextFiles(false);
        }
    }

    private static final int REQ_IMPORT_APPEND = 2004;

    /** 系统文件选择器：可多选 TXT */
    private void pickTextFiles(boolean append) {
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"text/plain", "text/*", "application/octet-stream"});
            startActivityForResult(i, append ? REQ_IMPORT_APPEND : REQ_IMPORT);
            AppLog.log(this, AppLog.UI, "打开批量导入文件选择器（" + (append ? "追加" : "替换") + "）");
        } catch (Exception e) {
            AppLog.log(this, AppLog.SYS, "无法打开文件选择器：" + e.getMessage());
            Toast.makeText(this, "当前设备打不开文件选择器，可改用粘贴导入", Toast.LENGTH_LONG).show();
        }
    }

    /** 读取选中的 TXT（1~N 个），后台离线分章 */
    private void importFiles(final List<Uri> uris, final boolean append) {
        if (uris == null || uris.isEmpty()) return;
        if (importing) { Toast.makeText(this, "正在处理上一次导入，请稍等", Toast.LENGTH_SHORT).show(); return; }
        importing = true;
        final android.app.ProgressDialog pd = new android.app.ProgressDialog(this);
        pd.setMessage("正在读取 " + uris.size() + " 份文稿，离线分章中…");
        pd.setCancelable(false);
        pd.show();
        final int chunk = chunkSetting();
        new Thread(() -> {
            List<ChapterSplitter.Result> parts = new ArrayList<>();
            int okCount = 0;
            for (Uri u : uris) {
                try {
                    InputStream in = getContentResolver().openInputStream(u);
                    if (in == null) continue;
                    String text = ChapterSplitter.readText(in);
                    String name = displayNameOf(u);
                    if (name != null) name = name.replaceAll("(?i)\\.txt$", "").trim();
                    if (text == null || text.trim().length() < 10) {
                        AppLog.log(this, AppLog.SYS, "跳过空文件：" + name);
                        continue;
                    }
                    ChapterSplitter.Result r = ChapterSplitter.split(text, name == null ? "" : name,
                            chunk == 0 ? ChapterSplitter.MODE_AUTO : ChapterSplitter.MODE_BY_CHARS,
                            chunk == 0 ? ChapterSplitter.DEFAULT_CHUNK : chunk);
                    ChapterSplitter.splitLongChapters(r, 9000);
                    parts.add(r);
                    okCount++;
                    AppLog.log(this, AppLog.GEN, "离线分章《" + name + "》：" + r.chapters.size()
                            + " 章 / " + r.sentences.size() + " 句 — " + r.note);
                } catch (Exception e) {
                    AppLog.log(this, AppLog.SYS, "读取导入文件失败：" + e.getMessage());
                }
            }
            final ChapterSplitter.Result merged = ChapterSplitter.merge(parts);
            final int ok = okCount;
            runOnUiThread(() -> {
                pd.dismiss();
                importing = false;
                if (merged.sentences.isEmpty()) {
                    Toast.makeText(this, "没有读到可用正文，请确认选的是 TXT 文本", Toast.LENGTH_LONG).show();
                    return;
                }
                if (append) appendResult(merged);
                else applyResult(merged, false);
                AppLog.log(this, AppLog.UI, "批量导入完成：" + ok + " 份 / " + merged.chapters.size()
                        + " 章 / " + merged.sentences.size() + " 句");
            });
        }).start();
    }

    /** 读外部传进来的 UTF-8 文本（缓存文件） */
    private String readLocalText(String path) {
        java.io.FileInputStream in = null;
        try {
            in = new java.io.FileInputStream(path);
            java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) bos.write(buf, 0, n);
            return new String(bos.toByteArray(), "UTF-8");
        } catch (Exception e) {
            AppLog.log(this, AppLog.SYS, "读取外部文本失败：" + e.getMessage());
            return null;
        } finally {
            try { if (in != null) in.close(); } catch (Exception ignore) {}
        }
    }

    /** 粘贴文本 → 后台离线分章 */
    private void segmentAsync(final String text, final String book) {
        if (importing) return;
        importing = true;
        final android.app.ProgressDialog pd = new android.app.ProgressDialog(this);
        pd.setMessage("离线 AI 正在分章切句…");
        pd.setCancelable(false);
        pd.show();
        final int chunk = chunkSetting();
        new Thread(() -> {
            ChapterSplitter.Result r;
            try {
                r = ChapterSplitter.split(text, book,
                        chunk == 0 ? ChapterSplitter.MODE_AUTO : ChapterSplitter.MODE_BY_CHARS,
                        chunk == 0 ? ChapterSplitter.DEFAULT_CHUNK : chunk);
                ChapterSplitter.splitLongChapters(r, 9000);
                AppLog.log(this, AppLog.GEN, "离线分章完成：" + r.chapters.size() + " 章 / "
                        + r.sentences.size() + " 句 — " + r.note);
            } catch (Exception e) {
                AppLog.log(this, AppLog.SYS, "离线分章失败：" + e.getMessage());
                r = null;
            }
            final ChapterSplitter.Result res = r;
            runOnUiThread(() -> {
                pd.dismiss();
                importing = false;
                if (res == null || res.sentences.size() < 2) {
                    Toast.makeText(this, "切分后内容太少，请检查原文", Toast.LENGTH_LONG).show();
                    return;
                }
                applyResult(res, false);
            });
        }).start();
    }

    /** 分章结果装载进页面，进入章节目录 */
    private void applyResult(ChapterSplitter.Result r, boolean keepRewrites) {
        String[] oldO = originals;
        String[] oldR = rewrites;
        originals = r.sentences.toArray(new String[0]);
        rewrites = new String[originals.length];
        if (keepRewrites && oldO != null && oldR != null) {
            java.util.HashMap<String, String> map = new java.util.HashMap<>();
            for (int i = 0; i < oldO.length && i < oldR.length; i++) {
                if (oldO[i] != null && oldR[i] != null && !oldR[i].isEmpty()) map.put(oldO[i].trim(), oldR[i]);
            }
            int hit = 0;
            for (int i = 0; i < originals.length; i++) {
                String v = map.get(originals[i] == null ? "" : originals[i].trim());
                if (v != null) { rewrites[i] = v; hit++; }
            }
            AppLog.log(this, AppLog.SAVE, "重新分段后按原句对齐恢复已改写 " + hit + " 句");
        }
        chapters.clear();
        chapters.addAll(r.chapters);
        curChap = chapters.isEmpty() ? -1 : 0;
        idx = chapters.isEmpty() ? 0 : chapters.get(0).start;
        stage = 3;
        saveProgress();
        saveChapters();
        render();
        Toast.makeText(this, r.note + "\n共 " + chapters.size() + " 章 / " + originals.length + " 句，进目录逐章改写",
                Toast.LENGTH_LONG).show();
    }

    /** 追加导入：接到现有内容后面，原有章不动 */
    private void appendResult(ChapterSplitter.Result r) {
        if (originals == null) { applyResult(r, false); return; }
        int base = originals.length;
        String[] no = new String[base + r.sentences.size()];
        System.arraycopy(originals, 0, no, 0, base);
        for (int i = 0; i < r.sentences.size(); i++) no[base + i] = r.sentences.get(i);
        String[] nr = new String[no.length];
        if (rewrites != null) System.arraycopy(rewrites, 0, nr, 0, Math.min(rewrites.length, base));
        originals = no;
        rewrites = nr;
        for (ChapterSplitter.Chapter c : r.chapters) {
            chapters.add(new ChapterSplitter.Chapter(c.book, c.title, c.start + base, c.end + base, c.chars));
        }
        stage = 3;
        saveProgress();
        saveChapters();
        render();
        Toast.makeText(this, "已追加 " + r.chapters.size() + " 章 / " + r.sentences.size()
                + " 句，现在共 " + chapters.size() + " 章", Toast.LENGTH_LONG).show();
    }

    /** 重新分段：按当前全文重跑，已改写内容按原句对齐保留 */
    private void resplitDialog() {
        if (originals == null || originals.length == 0) return;
        final String[] items = {"自动识别章节标题", "按约 1500 字分段", "按约 2500 字分段", "按约 4000 字分段"};
        final int[] vals = {0, 1500, 2500, 4000};
        new Theme.DialogBuilder(this)
                .setTitle("重新离线分段")
                .setItems(items, (d, which) -> {
                    int v = vals[which];
                    pref().edit().putInt(KEY_CHUNK, v).apply();
                    StringBuilder sb = new StringBuilder();
                    for (int i = 0; i < originals.length; i++) {
                        if (i > 0) sb.append("\n");
                        sb.append(originals[i]);
                    }
                    final String all = sb.toString();
                    if (importing) return;
                    importing = true;
                    final android.app.ProgressDialog pd = new android.app.ProgressDialog(this);
                    pd.setMessage("重新分段中…");
                    pd.setCancelable(false);
                    pd.show();
                    new Thread(() -> {
                        ChapterSplitter.Result r = ChapterSplitter.split(all, "",
                                v == 0 ? ChapterSplitter.MODE_AUTO : ChapterSplitter.MODE_BY_CHARS,
                                v == 0 ? ChapterSplitter.DEFAULT_CHUNK : v);
                        ChapterSplitter.splitLongChapters(r, 9000);
                        final ChapterSplitter.Result res = r;
                        runOnUiThread(() -> {
                            pd.dismiss();
                            importing = false;
                            if (res.sentences.isEmpty()) {
                                Toast.makeText(this, "重新分段失败：没有可用句子", Toast.LENGTH_LONG).show();
                                return;
                            }
                            applyResult(res, true);
                        });
                    }).start();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    // ===== 阶段 3：章节目录 =====
    private void renderChapters() {
        if (originals == null || originals.length == 0) { stage = 0; render(); return; }
        if (chapters.isEmpty()) {
            // 兜底：没有章表也要有「一章」，避免目录空白或越界
            chapters.add(new ChapterSplitter.Chapter("", "全文", 0, originals.length,
                    charsBetween(0, originals.length)));
            curChap = 0;
            saveChapters();
        }
        ScrollView sv = new ScrollView(this);
        svRef = sv;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(16), dp(18), dp(28));
        sv.addView(box);

        int total = originals.length;
        int done = countRewritten();
        int pct = total == 0 ? 0 : done * 100 / total;

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(rounded(CARD, dp(Theme.R_MD), LINE));
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        box.addView(card);

        TextView sum = new TextView(this);
        sum.setText(chapters.size() + " 章 · " + total + " 句 · 已改写 " + done + " 句（" + pct + "%）");
        sum.setTextColor(TEXT); sum.setTextSize(sz(14));
        sum.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        card.addView(sum);

        // 进度条
        View bar = progressBar(done, total);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, dp(6));
        blp.topMargin = dp(10);
        card.addView(bar, blp);

        int doneChaps = 0;
        for (ChapterSplitter.Chapter c : chapters) if (countRewrittenIn(c.start, c.end) >= c.count()) doneChaps++;
        TextView sub = new TextView(this);
        sub.setText("整章改完 " + doneChaps + " 章 · " + (chapters.size() - doneChaps) + " 章待改"
                + (multiBook() ? " · 多本书合并改写" : ""));
        sub.setTextColor(SUB); sub.setTextSize(sz(11));
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(-1, -2);
        subLp.topMargin = dp(8);
        card.addView(sub, subLp);

        // 继续上次
        int continueChap = chapterOf(idx);
        Button resume = Theme.btnAccent(this, continueChap >= 0
                ? "继续上次：第 " + (continueChap + 1) + " 章 · 第 " + (idx + 1) + " 句"
                : "从第一章开始改写");
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, dp(Theme.H_BTN));
        rlp.topMargin = dp(12);
        box.addView(resume, rlp);
        resume.setOnClickListener(v -> {
            int c = chapterOf(idx);
            if (c < 0) c = 0;
            curChap = c;
            if (idx < chapters.get(c).start || idx >= chapters.get(c).end) idx = chapters.get(c).start;
            stage = 1;
            saveProgress();
            render();
        });

        // 联动：目标平台投稿规则（在「投稿规则」里选定后，AI 改写会自动对齐）
        String tp = AppState.get().settings.targetPlatform;
        if (tp != null && !tp.trim().isEmpty()) {
            Button targetBtn = Theme.btnGhost(this, "投稿目标「" + tp.trim() + "」· 查看这家规则");
            LinearLayout.LayoutParams tblp = new LinearLayout.LayoutParams(-1, dp(Theme.H_BTN));
            tblp.topMargin = dp(10);
            box.addView(targetBtn, tblp);
            targetBtn.setOnClickListener(v ->
                    startActivity(new Intent(this, RulesActivity.class)));
        }

        // 导出全书
        Button exportAll = Theme.btnGhost(this, "导出全书汇总 TXT（未改写保留原文）");
        LinearLayout.LayoutParams ealp = new LinearLayout.LayoutParams(-1, dp(Theme.H_BTN));
        ealp.topMargin = dp(10);
        box.addView(exportAll, ealp);
        exportAll.setOnClickListener(v -> saveAsWithName(buildFullText(), sanitizeName(bookTitle())));

        // 重新分段 / 追加导入
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(-1, -2);
        rowLp.topMargin = dp(10);
        box.addView(row, rowLp);

        Button resplit = Theme.btnGhost(this, "重新分段");
        row.addView(resplit, new LinearLayout.LayoutParams(0, dp(Theme.H_BTN), 1f));
        resplit.setOnClickListener(v -> resplitDialog());

        Button append = Theme.btnGhost(this, "＋ 追加导入");
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(0, dp(Theme.H_BTN), 1f);
        alp.leftMargin = dp(10);
        row.addView(append, alp);
        append.setOnClickListener(v -> pickTextFiles(true));

        // 章节列表
        TextView sec = Theme.section(this, "点一章开始逐句改写");
        LinearLayout.LayoutParams slp2 = new LinearLayout.LayoutParams(-1, -2);
        slp2.topMargin = dp(20);
        box.addView(sec, slp2);

        String lastBook = null;
        for (int i = 0; i < chapters.size(); i++) {
            final ChapterSplitter.Chapter c = chapters.get(i);
            if (c.book != null && !c.book.isEmpty() && !c.book.equals(lastBook)) {
                TextView bh = new TextView(this);
                bh.setText("《" + c.book + "》");
                bh.setTextColor(ACCENT); bh.setTextSize(sz(12));
                bh.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
                LinearLayout.LayoutParams bhlp = new LinearLayout.LayoutParams(-1, -2);
                bhlp.topMargin = dp(i == 0 ? 8 : 16);
                bhlp.bottomMargin = dp(6);
                box.addView(bh, bhlp);
                lastBook = c.book;
            }
            box.addView(chapterRow(i, c));
        }

        // 清空
        Button clear = Theme.btnGhost(this, "清空全部导入与改写数据");
        clear.setTextColor(0xFFD9534F);
        clear.setTag("keepStyle");
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, dp(Theme.H_BTN));
        clp.topMargin = dp(20);
        box.addView(clear, clp);
        clear.setOnClickListener(v -> {
            new Theme.DialogBuilder(this)
                    .setTitle("清空全部数据")
                    .setMessage("会删除原文、改写和章节进度文件，无法恢复。建议先导出 TXT 备份。")
                    .setPositiveButton("确认清空", (d, w) -> {
                        resetAll();
                        stage = 0;
                        render();
                        Toast.makeText(this, "已清空，可重新导入", Toast.LENGTH_SHORT).show();
                        AppLog.log(this, AppLog.SAVE, "用户清空全部导入与改写数据");
                    })
                    .setNegativeButton("取消", null)
                    .show();
        });

        if (lastSavedPath != null && !lastSavedPath.isEmpty()) {
            TextView last = new TextView(this);
            last.setText("上次保存：" + lastSavedPath);
            last.setTextColor(SUB); last.setTextSize(sz(11));
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(-1, -2);
            llp.topMargin = dp(10);
            box.addView(last, llp);
        }

        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
    }

    /** 一条章节卡片：标题 + 句数 + 已改写进度条 */
    private View chapterRow(final int index, final ChapterSplitter.Chapter c) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setBackground(rounded(CARD, dp(Theme.R_MD), LINE));
        row.setPadding(dp(16), dp(13), dp(16), dp(13));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(8);
        row.setLayoutParams(lp);

        TextView title = new TextView(this);
        title.setText((index + 1) + ". " + (c.title == null ? "" : c.title));
        title.setTextColor(TEXT); title.setTextSize(sz(14));
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        title.setMaxLines(2);
        row.addView(title);

        int done = countRewrittenIn(c.start, c.end);
        TextView meta = new TextView(this);
        meta.setText("第 " + (c.start + 1) + "–" + c.end + " 句 · 共 " + c.count() + " 句 · 已改写 "
                + done + " / " + c.count() + (c.chars > 0 ? " · 约 " + c.chars + " 字" : ""));
        meta.setTextColor(SUB); meta.setTextSize(sz(11));
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(-1, -2);
        mlp.topMargin = dp(4);
        row.addView(meta, mlp);

        View bar = progressBar(done, c.count());
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, dp(4));
        blp.topMargin = dp(8);
        row.addView(bar, blp);

        row.setOnClickListener(v -> openChapter(index));
        return row;
    }

    /** 两段式进度条：已改写/总句数 */
    private View progressBar(int done, int total) {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setBackground(rounded(Theme.blend(LINE, 0xFFFFFFFF, 0.35f), 4, 0));
        int d = Math.max(0, Math.min(done, total));
        int rest = Math.max(0, total - d);
        if (d > 0) {
            View fill = new View(this);
            fill.setBackground(rounded(ACCENT, 4, 0));
            bar.addView(fill, new LinearLayout.LayoutParams(0, -1, d));
        }
        if (rest > 0) {
            View empty = new View(this);
            bar.addView(empty, new LinearLayout.LayoutParams(0, -1, rest));
        }
        if (d + rest == 0) bar.addView(new View(this), new LinearLayout.LayoutParams(-1, -1));
        return bar;
    }

    private void openChapter(int i) {
        if (i < 0 || i >= chapters.size()) return;
        if (originals != null) saveProgress();
        curChap = i;
        idx = chapters.get(i).start;
        stage = 1;
        saveProgress();
        render();
        AppLog.log(this, AppLog.UI, "进入第 " + (i + 1) + " 章：" + chapters.get(i).title
                + "（" + chapters.get(i).count() + " 句）");
    }

    /** 某句属于第几章 */
    private int chapterOf(int sentenceIdx) {
        for (int i = 0; i < chapters.size(); i++) {
            ChapterSplitter.Chapter c = chapters.get(i);
            if (sentenceIdx >= c.start && sentenceIdx < c.end) return i;
        }
        return chapters.isEmpty() ? -1 : 0;
    }

    private boolean multiBook() {
        String b = null;
        for (ChapterSplitter.Chapter c : chapters) {
            if (c.book == null || c.book.isEmpty()) continue;
            if (b == null) b = c.book;
            else if (!b.equals(c.book)) return true;
        }
        return false;
    }

    private String bookTitle() {
        String b = null;
        for (ChapterSplitter.Chapter c : chapters) {
            if (c.book != null && !c.book.isEmpty()) { b = c.book; break; }
        }
        if (b == null) b = "小说改写_" + stamp();
        return multiBook() ? b + "等合集" : b;
    }

    // ===== 阶段 1：逐句改写 =====
    private void renderRewrite() {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);

        // === 上方可滚动区域 ===
        final ScrollView sv = new ScrollView(this);
        svRef = sv;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(16), dp(18), dp(12));
        sv.addView(box);

        // 进度（本章 + 全书）
        final int cs = chapStart(), ce = chapEnd();
        final boolean inChap = curChap >= 0 && curChap < chapters.size();
        TextView progress = new TextView(this);
        String chapLine = inChap
                ? chapters.get(curChap).title + " · 本章第 " + (idx - cs + 1) + " / " + Math.max(1, ce - cs)
                + " 句 · 本章已改写 " + countRewrittenIn(cs, ce) + " 句"
                : "";
        progress.setText((chapLine.isEmpty() ? "" : chapLine + "\n")
                + "全书第 " + (idx + 1) + " / " + originals.length + " 句 · 已改写 " + countRewritten() + " 句");
        progress.setTextColor(SUB); progress.setTextSize(sz(12));
        progress.setLineSpacing(dp(2), 1.15f);
        box.addView(progress);

        // 原句卡片
        TextView origLabel = new TextView(this);
        origLabel.setText("原句");
        origLabel.setTextColor(SUB); origLabel.setTextSize(sz(11));
        LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(-1, -2);
        olp.topMargin = dp(12);
        box.addView(origLabel, olp);

        TextView orig = new TextView(this);
        orig.setText(originals[idx]);
        orig.setTextColor(TEXT); orig.setTextSize(sz(15));
        orig.setLineSpacing(dp(3), 1.2f);
        orig.setBackground(rounded(CARD, dp(Theme.R_MD), LINE));
        orig.setPadding(dp(16), dp(13), dp(16), dp(13));
        LinearLayout.LayoutParams orlp = new LinearLayout.LayoutParams(-1, -2);
        orlp.topMargin = dp(6);
        box.addView(orig, orlp);
        orig.setOnLongClickListener(v -> { showOriginalPreview(); return true; });

        // AI 改写按钮（没配置 AI 时显示手动提示）
        final Button aiBtn;
        AppState.Settings s = AppState.get().settings;
        if (s.thirdPartyReady()) {
            aiBtn = Theme.btnAccent(this, "AI 改写这句");
        } else {
            aiBtn = Theme.btnGhost(this, "手动改写（未配置 AI）");
        }
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(-1, dp(Theme.H_BTN));
        alp.topMargin = dp(14);
        box.addView(aiBtn, alp);

        // 手动保存进度（真实落盘 + 回读校验）：放在正文操作区
        Button manualSave = Theme.btnGhost(this, "手动保存进度");
        LinearLayout.LayoutParams msp = new LinearLayout.LayoutParams(-1, dp(Theme.H_BTN));
        msp.topMargin = dp(10);
        box.addView(manualSave, msp);

        // 暂停退出按钮（自动保存写在提示里，避免和主按钮抢视觉）
        Button pauseBtn = Theme.btnGhost(this, chapters.isEmpty() ? "暂停并退出" : "保存并返回章节目录");
        LinearLayout.LayoutParams psp = new LinearLayout.LayoutParams(-1, dp(Theme.H_BTN));
        psp.topMargin = dp(10);
        box.addView(pauseBtn, psp);

        // ==== 保存与导出：自定义路径 / 自定义文件名 / 清除数据 ====
        TextView secSave = Theme.section(this, "保存与导出");
        LinearLayout.LayoutParams sslp = new LinearLayout.LayoutParams(-1, -2);
        sslp.topMargin = dp(22);
        box.addView(secSave, sslp);

        final String dirPath = progressDir().getAbsolutePath();
        TextView pathTv = new TextView(this);
        pathTv.setText("进度目录（点一下复制路径）\n" + dirPath
                + "\n· 原文_original.txt    · 改写_rewrite.txt");
        pathTv.setTextColor(SUB); pathTv.setTextSize(sz(11));
        pathTv.setLineSpacing(dp(2), 1.15f);
        pathTv.setBackground(rounded(CARD, dp(Theme.R_MD), LINE));
        pathTv.setPadding(dp(16), dp(13), dp(16), dp(13));
        LinearLayout.LayoutParams ptp = new LinearLayout.LayoutParams(-1, -2);
        ptp.topMargin = dp(8);
        box.addView(pathTv, ptp);
        pathTv.setOnClickListener(v -> copyToClipboard(dirPath, "进度目录路径已复制"));

        final Uri treeNow = getTree();
        String dnNow = pref().getString(KEY_TREE_NAME, "");
        final boolean hasDir = treeNow != null && !dnNow.isEmpty();
        TextView dirTv = new TextView(this);
        dirTv.setText(hasDir
                ? "导出文件夹：" + dnNow
                : "导出文件夹：未设置，可自行选择任意目录（选一次就记住）");
        dirTv.setTextColor(hasDir ? ACCENT : SUB);
        dirTv.setTextSize(sz(12));
        LinearLayout.LayoutParams dtp = new LinearLayout.LayoutParams(-1, -2);
        dtp.topMargin = dp(10);
        box.addView(dirTv, dtp);

        LinearLayout saveRow = new LinearLayout(this);
        saveRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams srl = new LinearLayout.LayoutParams(-1, -2);
        srl.topMargin = dp(8);
        box.addView(saveRow, srl);

        Button pickDirBtn = Theme.btnGhost(this, hasDir ? "更换文件夹" : "选择文件夹");
        LinearLayout.LayoutParams pdbp = new LinearLayout.LayoutParams(0, dp(Theme.H_BTN), 1f);
        saveRow.addView(pickDirBtn, pdbp);

        Button customSaveBtn = Theme.btnGhost(this, "自定义保存 TXT");
        LinearLayout.LayoutParams csbp = new LinearLayout.LayoutParams(0, dp(Theme.H_BTN), 1f);
        csbp.leftMargin = dp(10);
        saveRow.addView(customSaveBtn, csbp);

        Button clearBtn = Theme.btnGhost(this, "清除本次数据");
        clearBtn.setTextColor(0xFFD9534F);
        clearBtn.setTag("keepStyle");
        LinearLayout.LayoutParams cbp = new LinearLayout.LayoutParams(-1, dp(Theme.H_BTN));
        cbp.topMargin = dp(10);
        cbp.bottomMargin = dp(6);
        box.addView(clearBtn, cbp);

        pickDirBtn.setOnClickListener(v -> pickSaveFolder(false));
        clearBtn.setOnClickListener(v -> confirmClear());

        page.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        // === 底部固定输入框区域 ===
        LinearLayout bottomBar = Theme.floatingBar(this, false);


        TextView newLabel = new TextView(this);
        newLabel.setText("改写后");
        newLabel.setTextColor(ACCENT); newLabel.setTextSize(sz(11));
        bottomBar.addView(newLabel);

        final EditText et = new EditText(this);
        et.setHint("在这里改写这句，或点上方「AI 改写」");
        et.setTextSize(sz(15));
        et.setTextColor(TEXT); et.setHintTextColor(SUB);
        et.setBackground(rounded(CARD, dp(Theme.R_MD), LINE));
        et.setPadding(dp(16), dp(13), dp(16), dp(13));
        et.setMinLines(2);
        et.setMaxLines(4);
        et.setGravity(Gravity.TOP);
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        // 切换句子时：强制清空输入框，让用户从头写当前句
        et.setText("");
        AppLog.log(this, AppLog.UI, "切换到第 " + (idx+1) + " 句，输入框已清空");
        LinearLayout.LayoutParams etlp = new LinearLayout.LayoutParams(-1, -2);
        etlp.topMargin = dp(4);
        bottomBar.addView(et, etlp);

        // 失焦自动保存
        et.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus) rewrites[idx] = et.getText().toString().trim();
        });

        page.addView(bottomBar, Theme.barLp(this));
        Theme.setBarSource(bottomBar, sv);

        // AI 按钮点击
        aiBtn.setOnClickListener(v -> {
            rewrites[idx] = et.getText().toString().trim();
            AppState.Settings s2 = AppState.get().settings;
            if (!s2.thirdPartyReady()) {
                Toast.makeText(this, "未配置第三方 AI，请直接在上方输入框手动改写", Toast.LENGTH_LONG).show();
                et.requestFocus();
                return;
            }
            String curText = et.getText().toString().trim();
            if (curText.isEmpty()) curText = originals[idx];
            aiRewrite(curText, et, aiBtn);
        });


        // 暂停退出
        pauseBtn.setOnClickListener(v -> {
            rewrites[idx] = et.getText().toString().trim();
            saveProgress();
            AppLog.log(this, AppLog.UI, "用户主动暂停改写，进度已保存");
            if (!chapters.isEmpty()) {
                Toast.makeText(this, "进度已保存，回目录可继续其它章", Toast.LENGTH_SHORT).show();
                stage = 3;
                render();
                return;
            }
            Toast.makeText(this, "进度已保存到：" + progressDir().getAbsolutePath()
                    + "\n原文_original.txt / 改写_rewrite.txt", Toast.LENGTH_LONG).show();
            finish();
        });

        // 上下句导航（固定在底部输入区，跟着手指走）
        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams nvp = new LinearLayout.LayoutParams(-1, dp(Theme.H_BTN));
        nvp.topMargin = dp(10);
        bottomBar.addView(nav, nvp);

        Button prev = Theme.btnGhost(this, "← 上一句");
        prev.setEnabled(idx > cs);
        prev.setAlpha(idx > cs ? 1f : 0.5f);
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(0, dp(Theme.H_BTN), 1f);
        nav.addView(prev, pp);

        boolean chapterLast = (idx >= ce - 1);
        Button next = Theme.btnAccent(this, chapterLast
                ? (inChap ? "完成本章 →" : "完成改写")
                : "下一句 →");
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(0, dp(Theme.H_BTN), 1f);
        np.leftMargin = dp(10);
        nav.addView(next, np);

        // 上一句
        prev.setOnClickListener(v -> {
            rewrites[idx] = et.getText().toString().trim();
            saveProgress();
            AppLog.log(this, AppLog.SAVE, "进度已自动保存（上一句）");
            if (idx > cs) { idx--; render(); }
        });

        // 下一句 / 完成本章
        next.setOnClickListener(v -> {
            rewrites[idx] = et.getText().toString().trim();
            saveProgress();
            AppLog.log(this, AppLog.SAVE, "进度已自动保存（下一句）");
            if (idx < ce - 1) {
                idx++;
                render();
            } else if (inChap && curChap < chapters.size() - 1) {
                // 本章改完，回目录挑下一章
                Toast.makeText(this, "第 " + (curChap + 1) + " 章已改完，回目录选下一章", Toast.LENGTH_SHORT).show();
                stage = 3;
                render();
            } else {
                promptShown = false;
                stage = 2;
                render();
            }
        });
        customSaveBtn.setOnClickListener(v -> {
            rewrites[idx] = et.getText().toString().trim();
            saveProgress();
            showCustomSaveDialog();
        });
        manualSave.setOnClickListener(v -> {
            rewrites[idx] = et.getText().toString().trim();
            saveProgress();
            File of = originalsFile();
            File rf = rewritesFile();
            boolean ok = of.exists() && of.length() > 0 && rf.exists();
            if (ok) {
                Toast.makeText(this, "已保存（第 " + (idx+1) + "/" + originals.length + " 句）\n"
                        + "原文 " + of.length() + "B / 改写 " + rf.length() + "B\n位于："
                        + progressDir().getAbsolutePath(), Toast.LENGTH_LONG).show();
            } else {
                Toast.makeText(this, "保存失败：进度文件未生成，请查看日志", Toast.LENGTH_LONG).show();
                AppLog.log(this, AppLog.SYS, "手动保存后文件校验失败：原文=" + of.exists()
                        + " 改写=" + rf.exists());
            }
        });

        // === 悬浮按钮：一览全文原文 ===
        FrameLayout wrap = new FrameLayout(this);
        wrap.addView(page, new FrameLayout.LayoutParams(-1, -1));

        final TextView fab = new TextView(this);
        fab.setText("原文");
        fab.setTextSize(sz(12));
        fab.setTextColor(0xFFFFFFFF);
        fab.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        fab.setGravity(Gravity.CENTER);
        fab.setBackground(Theme.grad(this, 28, 0));
        fab.setElevation(0);
        final FrameLayout.LayoutParams fabLp =
                new FrameLayout.LayoutParams(dp(54), dp(54), Gravity.END | Gravity.BOTTOM);
        fabLp.rightMargin = dp(18);
        fabLp.bottomMargin = dp(96);
        wrap.addView(fab, fabLp);
        fab.setOnClickListener(v -> showOriginalPreview());
        fab.setOnLongClickListener(v -> { showOriginalPreview(); return true; });

        // 悬浮在原底栏之上，等底栏测量完再定位，避免压住输入框
        bottomBar.post(() -> {
            if (bottomBar.getHeight() > 0) {
                fabLp.bottomMargin = bottomBar.getHeight() + dp(14);
                fab.setLayoutParams(fabLp);
            }
        });

        root.addView(wrap, new LinearLayout.LayoutParams(-1, 0, 1f));
    }

    /** 原文一览：长按原句卡片或点悬浮「原文」按钮打开 */
    private void showOriginalPreview() {
        if (originals == null || originals.length == 0) return;
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);

        FrameLayout outer = new FrameLayout(this);
        outer.setPadding(dp(16), dp(24), dp(16), dp(24));

        LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setBackground(Theme.bg(this, Theme.card(), Theme.R_LG, Theme.line()));
        sheet.setPadding(dp(18), dp(16), dp(18), dp(16));
        outer.addView(sheet, new FrameLayout.LayoutParams(-1, -1));

        // 标题行
        LinearLayout headRow = new LinearLayout(this);
        headRow.setOrientation(LinearLayout.HORIZONTAL);
        headRow.setGravity(Gravity.CENTER_VERTICAL);
        sheet.addView(headRow);

        LinearLayout headCol = new LinearLayout(this);
        headCol.setOrientation(LinearLayout.VERTICAL);
        headRow.addView(headCol, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView title = new TextView(this);
        title.setText("原文一览");
        title.setTextColor(Theme.text());
        title.setTextSize(sz(18));
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        headCol.addView(title);

        TextView sub = new TextView(this);
        sub.setText("共 " + originals.length + " 句 · 当前第 " + (idx + 1) + " 句 · 点句子可直接跳转");
        sub.setTextColor(Theme.sub());
        sub.setTextSize(sz(11));
        LinearLayout.LayoutParams sublp = new LinearLayout.LayoutParams(-1, -2);
        sublp.topMargin = dp(4);
        headCol.addView(sub, sublp);

        TextView close = new TextView(this);
        close.setText("✕");
        close.setTextSize(sz(16));
        close.setTextColor(Theme.text());
        close.setGravity(Gravity.CENTER);
        close.setBackground(Theme.bg(this, Theme.card(), 20, Theme.line()));
        headRow.addView(close, new LinearLayout.LayoutParams(dp(34), dp(34)));
        close.setOnClickListener(v -> d.dismiss());

        // 句子列表
        final ScrollView svList = new ScrollView(this);
        LinearLayout.LayoutParams svlp = new LinearLayout.LayoutParams(-1, 0, 1f);
        svlp.topMargin = dp(14);
        sheet.addView(svList, svlp);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        svList.addView(list);

        TextView curRow = null;
        for (int i = 0; i < originals.length; i++) {
            final int target = i;
            boolean isCur = (i == idx);
            TextView row = new TextView(this);
            row.setText((i + 1) + "  " + (originals[i] == null ? "" : originals[i]));
            row.setTextSize(sz(13));
            row.setLineSpacing(dp(3), 1.2f);
            row.setTextColor(isCur ? Theme.accent() : Theme.text());
            row.setPadding(dp(12), dp(10), dp(12), dp(10));
            row.setBackground(Theme.bg(this, isCur ? Theme.accentSoft() : 0x00000000,
                    Theme.R_SM, isCur ? Theme.accent() : 0x00000000));
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
            rlp.bottomMargin = dp(6);
            list.addView(row, rlp);
            row.setOnClickListener(v -> { d.dismiss(); idx = target; render(); });
            if (isCur) curRow = row;
        }

        // 底部操作
        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams brp = new LinearLayout.LayoutParams(-1, -2);
        brp.topMargin = dp(10);
        sheet.addView(btnRow, brp);

        TextView closeBtn = new TextView(this);
        closeBtn.setText("关闭");
        closeBtn.setTextSize(sz(14));
        closeBtn.setTextColor(Theme.text());
        closeBtn.setGravity(Gravity.CENTER);
        closeBtn.setBackground(Theme.bg(this, Theme.card(), 20, Theme.line()));
        btnRow.addView(closeBtn, new LinearLayout.LayoutParams(0, dp(Theme.H_BTN), 1f));
        closeBtn.setOnClickListener(v -> d.dismiss());

        TextView backBtn = new TextView(this);
        backBtn.setText("回到当前句");
        backBtn.setTextSize(sz(14));
        backBtn.setTextColor(0xFFFFFFFF);
        backBtn.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        backBtn.setGravity(Gravity.CENTER);
        backBtn.setBackground(Theme.grad(this, 20, 0));
        LinearLayout.LayoutParams bblp = new LinearLayout.LayoutParams(0, dp(Theme.H_BTN), 1f);
        bblp.leftMargin = dp(10);
        btnRow.addView(backBtn, bblp);
        closeBtn.setTag("keepStyle");
        backBtn.setTag("keepStyle");
        backBtn.setOnClickListener(v -> d.dismiss());

        d.setContentView(outer);
        if (d.getWindow() != null) {
            d.getWindow().setBackgroundDrawable(new ColorDrawable(0xCC000000));
            d.getWindow().setLayout(WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT);
        }
        d.show();

        // 打开时自动滚到当前句位置
        final TextView scrollTo = curRow;
        if (scrollTo != null) {
            svList.post(() -> svList.scrollTo(0, Math.max(0, scrollTo.getTop() - dp(120))));
        }
    }

    private int countRewritten() {
        int n = 0;
        if (rewrites == null) return 0;
        for (String r : rewrites) if (r != null && !r.isEmpty()) n++;
        return n;
    }

    private void aiRewrite(String original, EditText target, Button btn) {
        AppState.Settings s = AppState.get().settings;
        if (!s.thirdPartyReady()) {
            Toast.makeText(this, "未配置第三方 AI，请先在「AI 设置」配置", Toast.LENGTH_LONG).show();
            return;
        }
        btn.setEnabled(false);
        btn.setText("AI 改写中…");
        String system = "你是网文润色编辑。用户会给你一句小说原文，请改写得更有画面感、更流畅、更符合网文节奏，但保留原意、不改变情节。"
                + "不要用「不是…而是…」句式，不要过度比喻，不要空泛总结。只输出改写后的句子本身，不要解释、不要引号、不要前缀。";
        String user = "原文：" + original + "\n请改写：";
        String[] cfg = ApiClient.resolve(s);
        AppLog.log(this, AppLog.AI_REQ, "分段改写 - AI 改写单句：" + original);
        ApiClient.chatV2(system, user, cfg[0], s.aiApiKey, cfg[1], s.aiProvider, s.aiHeaders, new ApiClient.Callback() {
            @Override public void onResult(String content) {
                runOnUiThread(() -> {
                    String r = content == null ? "" : content.trim();
                    if (r.startsWith("\"")) r = r.substring(1);
                    if (r.endsWith("\"")) r = r.substring(0, r.length() - 1);
                    target.setText(r);
                    rewrites[idx] = r;
                    saveProgress();
                    btn.setEnabled(true);
                    btn.setText("AI 改写这句");
                    AppLog.log(RewriteActivity.this, AppLog.AI_RES, "AI 改写结果：" + r);
                });
            }
            @Override public void onError(String msg) {
                runOnUiThread(() -> {
                    btn.setEnabled(true);
                    btn.setText("AI 改写这句");
                    Toast.makeText(RewriteActivity.this, "AI 改写失败：" + msg, Toast.LENGTH_LONG).show();
                    AppLog.log(RewriteActivity.this, AppLog.AI_ERR, "AI 改写失败：" + msg);
                });
            }
        });
    }

    // ===== 阶段 2：完成汇总 =====
    private void renderDone() {
        ScrollView sv = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(16), dp(18), dp(24));
        sv.addView(box);

        TextView title = new TextView(this);
        title.setText("改写完成");
        title.setTextColor(TEXT); title.setTextSize(sz(18)); title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        box.addView(title);

        int done = countRewritten();
        TextView meta = new TextView(this);
        meta.setText((chapters.isEmpty() ? "" : chapters.size() + " 章 · ")
                + "共 " + originals.length + " 句，已改写 " + done + " 句，未改写的保留原文");
        meta.setTextColor(SUB); meta.setTextSize(sz(12));
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(-1, -2);
        mlp.topMargin = dp(6);
        box.addView(meta, mlp);

        if (!chapters.isEmpty()) {
            Button backDir = Theme.btnGhost(this, "返回章节目录（还有 " + pendingChapters() + " 章没改完）");
            LinearLayout.LayoutParams bdlp = new LinearLayout.LayoutParams(-1, dp(Theme.H_BTN));
            bdlp.topMargin = dp(10);
            box.addView(backDir, bdlp);
            backDir.setOnClickListener(v -> { stage = 3; render(); });
        }

        // 改写完成后可以直接入册成作品，算作「正在写」的书，在「我的作品」里继续写/阅读/导出/拆书分析
        Button toShelf = Theme.btnAccent(this, "存入我的作品（算作正在写）");
        LinearLayout.LayoutParams tslp = new LinearLayout.LayoutParams(-1, dp(Theme.H_BTN));
        tslp.topMargin = dp(12);
        box.addView(toShelf, tslp);
        toShelf.setOnClickListener(v -> showShelfDialog());

        Button previewOrig = Theme.btnGhost(this, "📖 查看原文一览（" + originals.length + " 句）");
        LinearLayout.LayoutParams polp = new LinearLayout.LayoutParams(-1, dp(Theme.H_BTN));
        polp.topMargin = dp(12);
        box.addView(previewOrig, polp);
        previewOrig.setOnClickListener(v -> showOriginalPreview());
        previewOrig.setOnLongClickListener(v -> { showOriginalPreview(); return true; });

        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < originals.length; i++) {
            String r = (rewrites[i] != null && !rewrites[i].isEmpty()) ? rewrites[i] : originals[i];
            sb.append(r);
            if (i < originals.length - 1) sb.append("\n\n");
        }
        final String full = sb.toString();

        TextView result = new TextView(this);
        result.setText(full);
        result.setTextColor(TEXT); result.setTextSize(sz(14));
        result.setLineSpacing(dp(4), 1.3f);
        result.setBackground(rounded(CARD, dp(Theme.R_MD), LINE));
        result.setPadding(dp(16), dp(16), dp(16), dp(16));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
        rlp.topMargin = dp(14);
        box.addView(result, rlp);

        Button copy = Theme.btnGhost(this, "复制改写全文");
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, dp(Theme.H_BTN));
        clp.topMargin = dp(16);
        box.addView(copy, clp);
        copy.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("rewrite", full));
            Toast.makeText(this, "已复制到剪贴板", Toast.LENGTH_SHORT).show();
        });

        // ==== 文件名（自定义 / 以章节为名）====
        TextView fnLabel = new TextView(this);
        fnLabel.setText("文件名（不含 .txt）");
        fnLabel.setTextColor(SUB); fnLabel.setTextSize(sz(11));
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(-1, -2);
        flp.topMargin = dp(18);
        box.addView(fnLabel, flp);

        LinearLayout fnRow = new LinearLayout(this);
        fnRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams frlp = new LinearLayout.LayoutParams(-1, -2);
        frlp.topMargin = dp(6);
        box.addView(fnRow, frlp);

        final EditText fnEt = new EditText(this);
        fnEt.setSingleLine(true);
        fnEt.setText(lastNameInput.isEmpty() ? defaultName() : lastNameInput);
        fnEt.setHint("自定义文件名，或点右侧用章节名");
        fnEt.setTextSize(sz(14));
        fnEt.setTextColor(TEXT); fnEt.setHintTextColor(SUB);
        fnEt.setBackground(rounded(CARD, dp(Theme.R_MD), LINE));
        fnEt.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams fnlp = new LinearLayout.LayoutParams(0, -2, 1f);
        fnRow.addView(fnEt, fnlp);

        Button useChapter = Theme.btnGhost(this, "以章节为名");
        useChapter.setTextSize(sz(12));
        LinearLayout.LayoutParams uclp = new LinearLayout.LayoutParams(dp(104), dp(Theme.H_INPUT));
        uclp.leftMargin = dp(8);
        fnRow.addView(useChapter, uclp);
        useChapter.setOnClickListener(v -> {
            String ch = guessChapterName();
            if (ch == null) {
                Toast.makeText(this, "原文里没识别到「第X章」这类标题，请手动输入", Toast.LENGTH_SHORT).show();
            } else {
                fnEt.setText(ch);
                fnEt.setSelection(ch.length());
                Toast.makeText(this, "已用章节名：" + ch, Toast.LENGTH_SHORT).show();
            }
        });

        // ==== 保存位置设置 ====
        TextView dirLabel = new TextView(this);
        dirLabel.setText("保存文件夹");
        dirLabel.setTextColor(SUB); dirLabel.setTextSize(sz(11));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, -2);
        dlp.topMargin = dp(14);
        box.addView(dirLabel, dlp);

        TextView dirValue = new TextView(this);
        Uri tree = getTree();
        String dirName = pref().getString(KEY_TREE_NAME, "");
        if (tree != null && !dirName.isEmpty()) {
            dirValue.setText("已设置：" + dirName + "\n保存时直接写进这个文件夹");
            dirValue.setTextColor(ACCENT);
        } else {
            dirValue.setText("未设置。保存会弹出系统目录选择器，可选任意文件夹");
            dirValue.setTextColor(SUB);
        }
        dirValue.setTextSize(sz(12));
        dirValue.setBackground(rounded(CARD, dp(Theme.R_MD), LINE));
        dirValue.setPadding(dp(16), dp(13), dp(16), dp(13));
        LinearLayout.LayoutParams dvp = new LinearLayout.LayoutParams(-1, -2);
        dvp.topMargin = dp(6);
        box.addView(dirValue, dvp);

        Button pickDir = Theme.btnGhost(this, tree != null ? "更换保存文件夹" : "选择保存文件夹…");
        LinearLayout.LayoutParams pdlp = new LinearLayout.LayoutParams(-1, dp(Theme.H_BTN));
        pdlp.topMargin = dp(8);
        box.addView(pickDir, pdlp);
        pickDir.setOnClickListener(v -> pickSaveFolder(false));

        // ==== 保存本章（用输入的文件名）====
        Button saveChapterBtn = Theme.btnAccent(this, "保存本章 TXT");
        LinearLayout.LayoutParams scp = new LinearLayout.LayoutParams(-1, dp(Theme.H_BTN));
        scp.topMargin = dp(12);
        box.addView(saveChapterBtn, scp);
        saveChapterBtn.setOnClickListener(v -> saveChapter(fnEt.getText().toString()));

        // ==== 另存为（系统文件选择器，任意目录 + 自定义名）====
        Button saveAsBtn = Theme.btnGhost(this, "另存为…（可选任意目录/改文件名）");
        LinearLayout.LayoutParams sap = new LinearLayout.LayoutParams(-1, dp(Theme.H_BTN));
        sap.topMargin = dp(10);
        box.addView(saveAsBtn, sap);
        saveAsBtn.setOnClickListener(v -> {
            String n = sanitizeName(fnEt.getText().toString());
            if (n.isEmpty()) n = sanitizeName(defaultName());
            saveAsWithName(full, n);
        });

        // ==== 快速导出到应用专属目录 ====
        Button quickBtn = Theme.btnGhost(this, "快速导出到应用目录（无需授权）");
        LinearLayout.LayoutParams qp = new LinearLayout.LayoutParams(-1, dp(Theme.H_BTN));
        qp.topMargin = dp(10);
        box.addView(quickBtn, qp);
        quickBtn.setOnClickListener(v -> {
            String n = sanitizeName(fnEt.getText().toString());
            if (n.isEmpty()) n = sanitizeName(defaultName());
            quickExport(full, n);
        });

        // ==== 最近一次保存的路径回显 ====
        if (!lastSavedPath.isEmpty()) {
            TextView lastTv = new TextView(this);
            lastTv.setText("✓ 最近保存：\n" + lastSavedPath);
            lastTv.setTextColor(ACCENT);
            lastTv.setTextSize(sz(12));
            lastTv.setBackground(rounded(CARD, dp(Theme.R_MD), LINE));
            lastTv.setPadding(dp(16), dp(13), dp(16), dp(13));
            LinearLayout.LayoutParams ltp = new LinearLayout.LayoutParams(-1, -2);
            ltp.topMargin = dp(12);
            box.addView(lastTv, ltp);
        }

        Button redo = Theme.btnGhost(this, "返回继续修改");
        LinearLayout.LayoutParams rlp2 = new LinearLayout.LayoutParams(-1, dp(Theme.H_BTN));
        rlp2.topMargin = dp(10);
        box.addView(redo, rlp2);
        redo.setOnClickListener(v -> { promptShown = false; stage = 1; render(); });

        Button restart = Theme.btnGhost(this, "导入新原文重新改写");
        LinearLayout.LayoutParams srlp = new LinearLayout.LayoutParams(-1, dp(Theme.H_BTN));
        srlp.topMargin = dp(10);
        box.addView(restart, srlp);
        restart.setOnClickListener(v -> {
            resetAll();
            stage = 0;
            render();
        });

        // 完成后清除持久化进度（保留内存数组，供"返回继续修改"使用）
        clearProgress();
        AppLog.log(this, AppLog.UI, "改写完成，进度文件已清除");

        root.addView(sv);

        // 本章改写完成 → 交给 Skill 自动化跑质检（只跑一次）
        if (!autoChecked) {
            autoChecked = true;
            final String finishedText = composedText();
            SkillPipeline.trigger(this, "分段改写完成", finishedText, runs -> {
                int fail = 0, ok = 0;
                for (SkillPipeline.Run r : runs) {
                    if (r.skipped) continue;
                    if (r.code == 0) ok++; else fail++;
                }
                if (fail > 0) {
                    Toast.makeText(this, "Skill 质检未通过 " + fail + " 项，问题已记下，下次改写会自动规避",
                            Toast.LENGTH_LONG).show();
                } else if (ok > 0) {
                    Toast.makeText(this, "Skill 质检通过：" + ok + " 个脚本", Toast.LENGTH_SHORT).show();
                }
            });
        }

        // 本章改写完成 → 主动提示确认文件名与保存路径
        if (!promptShown) {
            promptShown = true;
            promptFinishDialog();
        }
    }

    /** 把本次改写成品存入我的作品：新建一部，或追加到已有的改写作品 */
    private void showShelfDialog() {
        String full = composedText();
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(20), dp(6), dp(20), dp(0));

        TextView tip = new TextView(this);
        tip.setText("存入后可在「我的作品」里查看、继续写、导出（含简介与封面）、做拆书分析。");
        tip.setTextColor(SUB);
        tip.setTextSize(sz(11));
        tip.setLineSpacing(dp(3), 1.15f);
        wrap.addView(tip);

        final EditText titleEt = new EditText(this);
        titleEt.setSingleLine(true);
        titleEt.setHint("书名");
        titleEt.setText(lastNameInput.isEmpty() ? defaultName() : lastNameInput);
        titleEt.setTextSize(sz(14));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-1, -2);
        tlp.topMargin = dp(10);
        wrap.addView(titleEt, tlp);

        final EditText introEt = new EditText(this);
        introEt.setHint("简介（选填，导出时会一起带出）");
        introEt.setTextSize(sz(13));
        introEt.setMaxLines(4);
        introEt.setText(autoIntro(full));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(-1, -2);
        ilp.topMargin = dp(6);
        wrap.addView(introEt, ilp);

        AlertDialog.Builder bd = new Theme.DialogBuilder(this)
                .setTitle("存入我的作品")
                .setView(wrap)
                .setPositiveButton("新建作品", (d, w) -> {
                    String t = titleEt.getText().toString().trim();
                    if (t.isEmpty()) t = defaultName();
                    WorkShelf.createFromRewrite(this, t, introEt.getText().toString(), full);
                    Toast.makeText(this, "已存入「我的作品」：《" + t + "》", Toast.LENGTH_LONG).show();
                    promptShown = true;
                })
                .setNegativeButton("取消", null);

        AppState.Book[] rw = WorkShelf.rewriteBooks();
        if (rw.length > 0) {
            bd.setNeutralButton("追加到已有", (d, w) -> {
                String[] names = new String[rw.length];
                for (int i = 0; i < rw.length; i++) {
                    int n = rw[i].textChapters == null ? 0 : rw[i].textChapters.length;
                    names[i] = rw[i].displayTitle() + "（已有 " + n + " 章）";
                }
                new Theme.DialogBuilder(this)
                        .setTitle("追加到哪本书")
                        .setItems(names, (dd, which) -> {
                            String ct = titleEt.getText().toString().trim();
                            AppState.Book target = WorkShelf.appendToRewriteBook(this, rw[which].id,
                                    ct, full, introEt.getText().toString());
                            Toast.makeText(this, target == null ? "追加失败：作品已不存在"
                                    : "已追加为《" + target.displayTitle() + "》的下一章", Toast.LENGTH_LONG).show();
                            promptShown = true;
                        })
                        .setNegativeButton("取消", null)
                        .show();
            });
        } else {
            // 没有可追加的作品时，用中性的提示替代，避免灰按钮
            bd.setNeutralButton("说明", (d, w) -> Toast.makeText(this,
                    "还没有改写来源的作品，先点「新建作品」存第一本", Toast.LENGTH_LONG).show());
        }
        bd.show();
    }

    /** 把逐句结果拼成整章正文 */
    private String composedText() {
        StringBuilder sb = new StringBuilder();
        if (originals == null) return "";
        for (int i = 0; i < originals.length; i++) {
            String r = (rewrites != null && i < rewrites.length && rewrites[i] != null && !rewrites[i].isEmpty())
                    ? rewrites[i] : originals[i];
            sb.append(r);
            if (i < originals.length - 1) sb.append("\n\n");
        }
        return sb.toString();
    }

    /** 用正文开头自动生成一句简介草稿，用户可改 */
    private String autoIntro(String text) {
        if (text == null) return "";
        String t = text.replaceAll("\\s+", " ").trim();
        return t.length() > 80 ? t.substring(0, 80) + "…" : t;
    }

    /** 完成后弹窗：确认文件名 / 保存位置，直接保存 */
    private void promptFinishDialog() {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(20), dp(6), dp(20), dp(0));

        Uri tree = getTree();
        String dn = pref().getString(KEY_TREE_NAME, "");
        TextView loc = new TextView(this);
        loc.setText(tree != null && !dn.isEmpty()
                ? "保存位置：" + dn
                : "保存位置：未设置，保存时会弹出系统目录选择器，可自己挑文件夹");
        loc.setTextColor(SUB); loc.setTextSize(sz(12));
        wrap.addView(loc);

        final EditText nameEt = new EditText(this);
        nameEt.setSingleLine(true);
        nameEt.setText(lastNameInput.isEmpty() ? defaultName() : lastNameInput);
        nameEt.setHint("文件名（不含 .txt）");
        nameEt.setTextSize(sz(14));
        nameEt.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(-1, -2);
        nlp.topMargin = dp(10);
        wrap.addView(nameEt, nlp);

        new Theme.DialogBuilder(this)
                .setTitle("本章改写完成")
                .setMessage("共 " + originals.length + " 句，已改写 " + countRewritten()
                        + " 句。确认文件名后可保存为 TXT。")
                .setView(wrap)
                .setPositiveButton("保存 TXT", (d, w) -> {
                    String n = nameEt.getText().toString().trim();
                    saveChapter(n.isEmpty() ? defaultName() : n);
                })
                .setNeutralButton("选位置", (d, w) -> {
                    String n = nameEt.getText().toString().trim();
                    pendingFileName = sanitizeName(n.isEmpty() ? defaultName() : n);
                    saveAfterPick = true;
                    pickSaveFolder(true);
                })
                .setNegativeButton("稍后", null)
                .show();
    }

    /** 自定义保存：先给文件名，再选位置保存 */
    private void showCustomSaveDialog() {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(20), dp(6), dp(20), dp(0));

        Uri tree = getTree();
        String dn = pref().getString(KEY_TREE_NAME, "");
        TextView loc = new TextView(this);
        loc.setText(tree != null && !dn.isEmpty()
                ? "保存位置：" + dn + "（可在下一步换）"
                : "保存位置：未设置，保存时会弹出系统目录选择器");
        loc.setTextColor(SUB); loc.setTextSize(sz(12));
        wrap.addView(loc);

        final EditText nameEt = new EditText(this);
        nameEt.setSingleLine(true);
        nameEt.setText(lastNameInput.isEmpty() ? defaultName() : lastNameInput);
        nameEt.setHint("文件名（不含 .txt）");
        nameEt.setTextSize(sz(14));
        nameEt.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(-1, -2);
        nlp.topMargin = dp(10);
        wrap.addView(nameEt, nlp);

        new Theme.DialogBuilder(this)
                .setTitle("自定义保存")
                .setMessage("把当前已改写的全文导出为 TXT。文件名可用章节名，也可自己起。")
                .setView(wrap)
                .setPositiveButton("保存到文件夹", (d, w) -> {
                    String n = nameEt.getText().toString().trim();
                    saveChapter(n.isEmpty() ? defaultName() : n);
                })
                .setNeutralButton("另存为…", (d, w) -> {
                    String n = sanitizeName(nameEt.getText().toString().trim());
                    if (n.isEmpty()) n = sanitizeName(defaultName());
                    saveAsWithName(buildFullText(), n);
                })
                .setNegativeButton("取消", null)
                .show();
    }

    /** 清除本次数据（原文 + 改写 + 进度文件） */
    private void confirmClear() {
        new Theme.DialogBuilder(this)
                .setTitle("清除本次数据？")
                .setMessage("会删除原文、全部改写内容和两个进度文件，删除后无法恢复。\n已导出的 TXT 不受影响。")
                .setPositiveButton("确定清除", (d, w) -> {
                    resetAll();
                    stage = 0;
                    promptShown = false;
                    lastNameInput = "";
                    lastSavedPath = "";
                    render();
                    Toast.makeText(this, "已清除本次数据和进度文件", Toast.LENGTH_SHORT).show();
                    AppLog.log(this, AppLog.SAVE, "用户清除分段改写数据");
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void copyToClipboard(String text, String tip) {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("path", text));
            Toast.makeText(this, tip, Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            AppLog.log(this, AppLog.SYS, "复制失败：" + e.getMessage());
        }
    }

    // ===== SAF：选择保存文件夹 =====
    private Uri getTree() {
        String s = pref().getString(KEY_TREE, "");
        if (s.isEmpty()) return null;
        try { return Uri.parse(s); } catch (Exception e) { return null; }
    }

    private void pickSaveFolder(boolean thenSave) {
        saveAfterPick = thenSave;
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            startActivityForResult(i, REQ_TREE);
            AppLog.log(this, AppLog.UI, "打开系统文件夹选择器");
        } catch (Exception e) {
            AppLog.log(this, AppLog.SYS, "无法打开文件夹选择器：" + e.getMessage());
            Toast.makeText(this, "当前设备不支持文件夹选择，请用「另存为」", Toast.LENGTH_LONG).show();
            saveAfterPick = false;
        }
    }

    /** 系统文件选择器另存为（带自定义文件名） */
    private void saveAsWithName(String text, String name) {
        String n = sanitizeName(name);
        if (n.isEmpty()) n = sanitizeName(defaultName());
        pendingText = text;
        pendingFileName = n;
        try {
            Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("text/plain");
            i.putExtra(Intent.EXTRA_TITLE, n + ".txt");
            startActivityForResult(i, REQ_CREATE);
            AppLog.log(this, AppLog.UI, "打开系统另存为对话框，文件名：" + n + ".txt");
        } catch (Exception e) {
            AppLog.log(this, AppLog.SYS, "无法打开另存为对话框：" + e.getMessage());
            Toast.makeText(this, "无法打开另存为，改用应用目录导出", Toast.LENGTH_LONG).show();
            quickExport(text, n);
        }
    }

    /** 保存本章：有文件夹直接写，没有则走系统另存为 */
    private void saveChapter(String name) {
        String n = sanitizeName(name);
        if (n.isEmpty()) n = sanitizeName(defaultName());
        if (n.isEmpty()) n = "小说改写_" + stamp();
        lastNameInput = n;
        String text = buildFullText();
        if (text.trim().isEmpty()) {
            Toast.makeText(this, "没有可保存的内容", Toast.LENGTH_SHORT).show();
            return;
        }
        if (getTree() == null) {
            Toast.makeText(this, "还没设置保存文件夹，先选一个位置", Toast.LENGTH_SHORT).show();
            saveAsWithName(text, n);
            return;
        }
        writeToTree(text, n);
    }

    private void afterSaved(String readable, long size) {
        lastSavedPath = readable + "\n（" + size + " 字节）";
        Toast.makeText(this, "已保存：\n" + readable + "\n" + size + " 字节", Toast.LENGTH_LONG).show();
        AppLog.log(this, AppLog.SAVE, "保存成功：" + readable + "  " + size + " 字节");
        if (stage == 2) render();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        // 批量导入：可能多选，真实地址在 clipData 里，getData() 可能为空
        if (requestCode == REQ_IMPORT || requestCode == REQ_IMPORT_APPEND) {
            if (resultCode != RESULT_OK || data == null) {
                AppLog.log(this, AppLog.UI, "用户取消批量导入");
                return;
            }
            List<Uri> uris = new ArrayList<>();
            ClipData cd = data.getClipData();
            if (cd != null) {
                for (int i = 0; i < cd.getItemCount(); i++) {
                    Uri u = cd.getItemAt(i).getUri();
                    if (u != null) uris.add(u);
                }
            } else if (data.getData() != null) {
                uris.add(data.getData());
            }
            importFiles(uris, requestCode == REQ_IMPORT_APPEND);
            return;
        }

        if (resultCode != RESULT_OK || data == null || data.getData() == null) {
            if (requestCode == REQ_TREE || requestCode == REQ_CREATE) {
                AppLog.log(this, AppLog.UI, "用户取消保存位置选择");
                saveAfterPick = false;
                pendingText = null;
            }
            return;
        }
        Uri uri = data.getData();
        if (requestCode == REQ_TREE) {
            int flagMask = Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
            int takeFlags = data.getFlags() & flagMask;
            try {
                getContentResolver().takePersistableUriPermission(uri, takeFlags);
            } catch (Exception e) {
                AppLog.log(this, AppLog.SYS, "持久化目录权限失败（本次仍可用）：" + e.getMessage());
            }
            String name = displayNameOf(uri);
            pref().edit().putString(KEY_TREE, uri.toString())
                    .putString(KEY_TREE_NAME, name).apply();
            AppLog.log(this, AppLog.UI, "已设置保存文件夹：" + name + "  " + uri);
            if (saveAfterPick && stage == 2) {
                // 选完文件夹后直接保存
                saveAfterPick = false;
                String n = pendingFileName != null ? pendingFileName : defaultName();
                pendingFileName = null;
                writeToTree(buildFullText(), sanitizeName(n));
                render();
                return;
            }
            saveAfterPick = false;
            pendingFileName = null;
            Toast.makeText(this, "保存文件夹已设置：" + name, Toast.LENGTH_SHORT).show();
            if (stage == 2) render();
        } else if (requestCode == REQ_CREATE) {
            String text = pendingText;
            String fname = pendingFileName != null ? pendingFileName : "小说改写_" + stamp();
            pendingText = null;
            pendingFileName = null;
            if (text == null) return;
            try {
                writeToUri(uri, text);
                long size = sizeOf(uri);
                if (size <= 0) throw new Exception("写入后文件大小为 0");
                afterSaved(readablePath(uri), size);
            } catch (Exception e) {
                AppLog.log(this, AppLog.SYS, "另存为写入失败：" + e.getMessage());
                Toast.makeText(this, "保存失败：" + e.getMessage() + "\n可改用「快速导出到应用目录」",
                        Toast.LENGTH_LONG).show();
            }
        }
    }

    /** 把 content:// 文档地址换成读得懂的路径 */
    private String readablePath(Uri uri) {
        try {
            String seg = uri.getLastPathSegment();
            if (seg != null && seg.contains(":")) {
                String[] p = seg.split(":", 2);
                String vol = p[0].equals("primary") ? "内部存储" : p[0];
                return vol + "/" + (p.length > 1 ? p[1] : "");
            }
        } catch (Exception ignore) {}
        return displayNameOf(uri);
    }

    /** 拼装当前汇总全文（不依赖 renderDone 的局部变量） */
    private String buildFullText() {
        if (originals == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < originals.length; i++) {
            String r = (rewrites != null && rewrites[i] != null && !rewrites[i].isEmpty())
                    ? rewrites[i] : originals[i];
            sb.append(r);
            if (i < originals.length - 1) sb.append("\n\n");
        }
        return sb.toString();
    }

    /** 写入已设置的文件夹，用自定义文件名 */
    private void writeToTree(String text, String name) {
        String n = sanitizeName(name);
        if (n.isEmpty()) n = sanitizeName(defaultName());
        Uri tree = getTree();
        if (tree == null) { saveAsWithName(text, n); return; }
        String err = null;
        try {
            String docId = DocumentsContract.getTreeDocumentId(tree);
            Uri parent = DocumentsContract.buildDocumentUriUsingTree(tree, docId);
            Uri doc = DocumentsContract.createDocument(getContentResolver(), parent, "text/plain", n + ".txt");
            if (doc == null) throw new Exception("系统未返回文件地址");
            writeToUri(doc, text);
            long size = sizeOf(doc);
            if (size <= 0) throw new Exception("写入后文件大小为 0");
            String actual = displayNameOf(doc);
            String dirName = pref().getString(KEY_TREE_NAME, "");
            afterSaved(dirName + "/" + actual, size);
            return;
        } catch (Exception e) {
            err = e.getMessage();
            AppLog.log(this, AppLog.SYS, "写入自定义文件夹失败：" + err);
        }
        // 目录失效 / 权限被回收 → 退化到系统另存为，让用户重新选位置
        Toast.makeText(this, "该文件夹写入失败（" + err + "），改为选择其他位置", Toast.LENGTH_LONG).show();
        pref().edit().remove(KEY_TREE).remove(KEY_TREE_NAME).apply();
        saveAsWithName(text, n);
    }

    // ===== 文件名相关 =====
    /** 默认文件名：优先用识别到的章节名，否则「小说改写_时间」 */
    private String defaultName() {
        if (curChap >= 0 && curChap < chapters.size()) {
            ChapterSplitter.Chapter c = chapters.get(curChap);
            String t = sanitizeName(c.title);
            if (!t.isEmpty()) {
                if (multiBook() && c.book != null && !c.book.isEmpty()) return sanitizeName(c.book) + "_" + t;
                return t;
            }
        }
        String ch = guessChapterName();
        if (ch != null && !ch.isEmpty()) return ch;
        return "小说改写_" + stamp();
    }

    /** 从原文前三句里识别「第X章/回/节/卷」标题 */
    private String guessChapterName() {
        if (originals == null || originals.length == 0) return null;
        int limit = Math.min(3, originals.length);
        for (int i = 0; i < limit; i++) {
            String s = originals[i] == null ? "" : originals[i].trim();
            if (s.matches("^第[一二三四五六七八九十百千零〇两0-9]+[章节回卷].*")) {
                s = s.replaceAll("[。！？；，,、\\.\\s]+$", "").trim();
                if (s.length() > 30) s = s.substring(0, 30);
                return s;
            }
        }
        return null;
    }

    /** 去掉文件名里的非法字符 */
    private String sanitizeName(String n) {
        if (n == null) return "";
        String s = n.trim();
        s = s.replaceAll("[\\\\/:*?\"<>|\\r\\n\\t]", "_");
        s = s.replaceAll("\\s+", " ").trim();
        if (s.endsWith(".txt")) s = s.substring(0, s.length() - 4).trim();
        if (s.length() > 80) s = s.substring(0, 80).trim();
        return s;
    }

    /** 无需授权的应用专属目录导出 */
    private void quickExport(String text, String name) {
        String n = sanitizeName(name);
        if (n.isEmpty()) n = sanitizeName(defaultName());
        try {
            File dir = progressDir();
            File outFile = new File(dir, n + ".txt");
            writeFile(outFile, text);
            if (!outFile.exists() || outFile.length() <= 0)
                throw new Exception("文件写入后校验失败");
            afterSaved(outFile.getAbsolutePath(), outFile.length());
        } catch (Exception e) {
            AppLog.log(this, AppLog.SYS, "导出失败：" + e.getMessage());
            Toast.makeText(this, "导出失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void writeToUri(Uri uri, String text) throws Exception {
        OutputStream os = getContentResolver().openOutputStream(uri, "wt");
        if (os == null) throw new Exception("无法打开输出流");
        os.write(text.getBytes("UTF-8"));
        os.flush();
        os.close();
    }

    private long sizeOf(Uri uri) {
        Cursor c = null;
        try {
            c = getContentResolver().query(uri,
                    new String[]{DocumentsContract.Document.COLUMN_SIZE}, null, null, null);
            if (c != null && c.moveToFirst() && !c.isNull(0)) return c.getLong(0);
        } catch (Exception ignore) {
        } finally { if (c != null) c.close(); }
        // 查不到大小就回读字节数
        try {
            InputStream is = getContentResolver().openInputStream(uri);
            if (is == null) return -1;
            byte[] buf = new byte[8192];
            long total = 0;
            int n;
            while ((n = is.read(buf)) > 0) total += n;
            is.close();
            return total;
        } catch (Exception e) { return -1; }
    }

    private String displayNameOf(Uri uri) {
        Cursor c = null;
        try {
            c = getContentResolver().query(uri,
                    new String[]{DocumentsContract.Document.COLUMN_DISPLAY_NAME}, null, null, null);
            if (c != null && c.moveToFirst()) {
                String n = c.getString(0);
                if (n != null && !n.isEmpty()) return n;
            }
        } catch (Exception ignore) {
        } finally { if (c != null) c.close(); }
        String s = uri.getLastPathSegment();
        return s != null ? s : "已选文件夹";
    }

    private String stamp() {
        return new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.CHINA).format(new Date());
    }

    private android.graphics.drawable.Drawable rounded(int bg, int r, int stroke) {
        // 亚克力：卡片走半透明玻璃渐变；其它保持纯色；无描边
        if (bg == CARD) {
            int a = (bg >>> 24) & 0xFF;
            int top = Theme.withAlpha(Theme.blend(bg, 0xFFFFFFFF, 0.06f), a);
            int bottom = Theme.withAlpha(Theme.blend(bg, Theme.bg(), 0.30f), Math.max(150, a - 16));
            android.graphics.drawable.GradientDrawable gd =
                    new android.graphics.drawable.GradientDrawable(
                            android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                            new int[]{top, bottom});
            gd.setCornerRadius(r);
            return gd;
        }
        android.graphics.drawable.GradientDrawable gd = new android.graphics.drawable.GradientDrawable();
        gd.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
        gd.setCornerRadius(r);
        gd.setColor(bg);
        return gd;
    }
}
