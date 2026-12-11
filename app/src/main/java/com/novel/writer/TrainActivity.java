package com.novel.writer;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * 写作训练 v1.39
 * AI 生成训练题目 + 打分 + 优化建议 + 同义词推荐
 * 全部走第三方 AI
 */
public class TrainActivity extends Activity {

    private TextView taskView;
    private EditText inputEt;
    private TextView resultView;
    private Button scoreBtn, synBtn, suggestBtn, newTaskBtn;
    private AppState.Settings s;
    private float fontSize = 14f; // 默认字号

    private int dp(int v) { return Theme.dpH(this, v); }
    private float sz(int v) { return v * getResources().getDisplayMetrics().scaledDensity; }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        s = AppState.get().settings;
        Theme.applyStatusBar(this);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        try {
            setContentView(Theme.shell(this, buildContent()));
        } catch (Exception e) {
            AppLog.log(this, AppLog.SYS, "写作训练页面渲染失败：" + e.getMessage());
            Toast.makeText(this, "页面加载异常：" + e.getMessage(), Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        AppLog.log(this, AppLog.LIFE, "写作训练页面打开");
        // 读取用户设置的字号
        fontSize = getSharedPreferences("train_prefs", MODE_PRIVATE).getFloat("font_size", 14f);
        generateNewTask();
    }

    private LinearLayout buildContent() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(0, Theme.statusBarHeight(this), 0, 0);

        // === 统一页面头部 ===
        root.addView(Theme.pageHeader(this, "写作训练", v -> finish()));

        ScrollView sv = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(12), dp(16), dp(24));
        sv.addView(box);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        // === 训练题目区 + 字号调节 ===
        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView titleTv = new TextView(this);
        titleTv.setText("今日训练题");
        titleTv.setTextSize(sz(12));
        titleTv.setTextColor(Theme.sub());
        titleTv.setTypeface(null, android.graphics.Typeface.BOLD);
        titleRow.addView(titleTv, new LinearLayout.LayoutParams(0, -2, 1f));
        // 字号调节按钮：纯 a / A 字符，无背景无边框
        TextView smallerTv = new TextView(this);
        smallerTv.setText("a");
        smallerTv.setTextSize(sz(13));
        smallerTv.setTextColor(Theme.text());
        smallerTv.setGravity(android.view.Gravity.CENTER);
        smallerTv.setPadding(dp(6), dp(2), dp(6), dp(2));

        TextView biggerTv = new TextView(this);
        biggerTv.setText("A");
        biggerTv.setTextSize(sz(16));
        biggerTv.setTextColor(Theme.text());
        biggerTv.setGravity(android.view.Gravity.CENTER);
        biggerTv.setPadding(dp(6), dp(2), dp(6), dp(2));

        LinearLayout.LayoutParams sbtn = new LinearLayout.LayoutParams(-2, -2);
        sbtn.leftMargin = dp(6);
        titleRow.addView(smallerTv, sbtn);
        titleRow.addView(biggerTv, sbtn);
        box.addView(titleRow, new LinearLayout.LayoutParams(-1, -2));

        taskView = new TextView(this);
        taskView.setText("点击「换一题」生成训练题目...");
        taskView.setTextSize(fontSize);
        taskView.setTextColor(Theme.text());
        taskView.setLineSpacing(dp(4), 1.4f);
        taskView.setBackground(Theme.bg(this, Theme.card(), Theme.R_MD, Theme.line()));
        taskView.setPadding(dp(16), dp(14), dp(16), dp(14));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-1, -2);
        tlp.topMargin = dp(4);
        box.addView(taskView, tlp);

        newTaskBtn = Theme.btnGhost(this, "换一题");
        LinearLayout.LayoutParams ntp = new LinearLayout.LayoutParams(-1, dp(44));
        ntp.topMargin = dp(8);
        box.addView(newTaskBtn, ntp);

        // === 写作输入区 ===
        box.addView(Theme.section(this, "你的段落"));
        inputEt = Theme.input(this, "根据上面的题目，写一段 100-300 字的网文段落...", 6);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(-1, -2);
        ilp.topMargin = dp(4);
        box.addView(inputEt, ilp);

        // === 按钮区 ===
        scoreBtn = Theme.btnAccent(this, "AI 打分点评");
        LinearLayout.LayoutParams sbp = new LinearLayout.LayoutParams(-1, dp(44));
        sbp.topMargin = dp(12);
        box.addView(scoreBtn, sbp);

        synBtn = Theme.btnGhost(this, "同义词/近义词推荐");
        LinearLayout.LayoutParams synp = new LinearLayout.LayoutParams(-1, dp(44));
        synp.topMargin = dp(8);
        box.addView(synBtn, synp);

        suggestBtn = Theme.btnGhost(this, "优化提升建议");
        LinearLayout.LayoutParams sup = new LinearLayout.LayoutParams(-1, dp(44));
        sup.topMargin = dp(8);
        box.addView(suggestBtn, sup);

        // === 结果区 ===
        box.addView(Theme.section(this, "训练结果"));
        resultView = new TextView(this);
        resultView.setTextSize(sz(13));
        resultView.setTextColor(Theme.text());
        resultView.setLineSpacing(dp(4), 1.5f);
        resultView.setBackground(Theme.bg(this, 0xFFFAFAF5, Theme.R_MD, Theme.line()));
        resultView.setPadding(dp(16), dp(14), dp(16), dp(14));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
        rlp.topMargin = dp(4);
        box.addView(resultView, rlp);

        // 复制结果按钮
        Button copyBtn = Theme.btnGhost(this, "复制结果");
        LinearLayout.LayoutParams cbp = new LinearLayout.LayoutParams(-1, dp(44));
        cbp.topMargin = dp(8);
        box.addView(copyBtn, cbp);

        // === 按钮事件 ===
        newTaskBtn.setOnClickListener(v -> generateNewTask());

        // 字号调节
        smallerTv.setOnClickListener(v -> {
            fontSize = Math.max(10f, fontSize - 1f);
            applyFontSize();
            saveFontSize();
        });
        biggerTv.setOnClickListener(v -> {
            fontSize = Math.min(24f, fontSize + 1f);
            applyFontSize();
            saveFontSize();
        });
        applyFontSize();

        scoreBtn.setOnClickListener(v -> {
            String text = inputEt.getText().toString().trim();
            if (text.isEmpty()) {
                Toast.makeText(this, "请先写一段内容再打分", Toast.LENGTH_SHORT).show();
                return;
            }
            doAiAction("打分点评", text);
        });

        synBtn.setOnClickListener(v -> {
            String text = inputEt.getText().toString().trim();
            if (text.isEmpty()) {
                Toast.makeText(this, "请先输入一段内容", Toast.LENGTH_SHORT).show();
                return;
            }
            doAiAction("同义词推荐", text);
        });

        suggestBtn.setOnClickListener(v -> {
            String text = inputEt.getText().toString().trim();
            if (text.isEmpty()) {
                Toast.makeText(this, "请先输入一段内容", Toast.LENGTH_SHORT).show();
                return;
            }
            doAiAction("优化提升建议", text);
        });

        copyBtn.setOnClickListener(v -> {
            String result = resultView.getText().toString();
            if (result.isEmpty()) {
                Toast.makeText(this, "暂无结果可复制", Toast.LENGTH_SHORT).show();
                return;
            }
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("train_result", result));
            Toast.makeText(this, "已复制到剪贴板", Toast.LENGTH_SHORT).show();
        });

        return root;
    }

    /** 各平台最吃的那一档能力，落到题型上 */
    private String typeHint(String name) {
        if (name.contains("番茄") || name.contains("七猫")) {
            return "出题方向优先：开篇 300 字内抛出冲突、章末留钩子、爽点密度（每 300 字一个小转折）任选其一。\n";
        }
        if (name.contains("晋江") || name.contains("长佩") || name.contains("潇湘") || name.contains("云起")) {
            return "出题方向优先：人物情绪转折、关系张力、一场戏里的潜台词、细微信号的暧昧推进。\n";
        }
        if (name.contains("起点") || name.contains("创世") || name.contains("纵横") || name.contains("17K")) {
            return "出题方向优先：金手指亮相、世界观一句话立住、主角目标与阻碍同时出现、打脸爽点的节奏铺陈。\n";
        }
        if (name.contains("豆瓣") || name.contains("知乎") || name.contains("短")) {
            return "出题方向优先：第一人称强钩子开头、单场景反转、结尾一句翻盘、生活细节里的真实感。\n";
        }
        if (name.contains("轻小说") || name.contains("不可能")) {
            return "出题方向优先：人设记忆点、脑洞设定的自洽展示、日常与异常的反差、轻喜剧对白。\n";
        }
        return "出题方向优先：具体动作代替心理独白、场景五感细节、对话推进信息。\n";
    }

    // AI 生成训练题目
    private void generateNewTask() {
        taskView.setText("AI 正在生成训练题目...");
        String system = "你是网文写作教练。";
        // 联动：按当前投稿目标平台出题，题目直接练这家最吃的那一档能力
        String tgt = s.targetPlatform == null ? "" : s.targetPlatform.trim();
        RuleData.Platform tp = null;
        for (RuleData.Platform rp : RuleData.all()) if (rp.name.equals(tgt)) { tp = rp; break; }
        StringBuilder ctx = new StringBuilder();
        if (tp != null) {
            ctx.append("\n目标平台：").append(tp.name);
            if (tp.tags != null && tp.tags.length > 0) {
                StringBuilder tg = new StringBuilder();
                for (String t : tp.tags) { if (tg.length() > 0) tg.append("/"); tg.append(t); }
                ctx.append("（").append(tg).append("）");
            }
            ctx.append("\n这家当下的要求：\n");
            int k = 0;
            if (tp.points != null) for (String pt : tp.points) {
                if (k >= 3) break;
                ctx.append("· ").append(pt).append("\n");
                k++;
            }
            ctx.append(typeHint(tp.name));
        }
        String user = "请生成一个适合网文作者日常训练的写作题目，要求：\n" +
                "1. 具体、有场景感，一句话说清写什么、要写出什么效果\n" +
                "2. 控制在 60 字以内\n" +
                "3. 题目要能直接练到平台最看重的那个点（钩子、冲突、情绪或节奏）\n" +
                "4. 直接输出题目内容，不要解释，不要加引号" + ctx;
        String[] cfg = ApiClient.resolve(s);
        AppLog.log(this, AppLog.AI_REQ, "写作训练 - 生成训练题目");
        ApiClient.chatV2(system, user, cfg[0], s.aiApiKey, cfg[1], s.aiProvider, s.aiHeaders, new ApiClient.Callback() {
            @Override public void onResult(String content) {
                runOnUiThread(() -> {
                    String r = content == null ? "" : content.trim();
                    taskView.setText(r);
                    AppLog.log(TrainActivity.this, AppLog.AI_RES, "生成训练题目：" + r);
                });
            }
            @Override public void onError(String msg) {
                runOnUiThread(() -> {
                    taskView.setText("生成失败：" + msg + "\n请检查 AI 配置");
                    AppLog.log(TrainActivity.this, AppLog.SYS, "生成训练题目失败：" + msg);
                });
            }
        });
    }

    // AI 执行动作
    private void doAiAction(String action, String text) {
        resultView.setText("AI 正在分析...");
        scoreBtn.setEnabled(false);
        synBtn.setEnabled(false);
        suggestBtn.setEnabled(false);

        String system = "你是网文写作教练，贴合番茄/起点男频文风，评语简洁，不要空话。";
        String user;
        if (action.equals("打分点评")) {
            String tgt2 = s.targetPlatform == null ? "" : s.targetPlatform.trim();
            user = "请对以下段落打分点评，满分10分。\n" +
                    (tgt2.isEmpty() ? "" : "目标平台是「" + tgt2 + "」，请按这家读者的口味与当下要求来判分。\n") +
                    "分五个维度打分：画面感、节奏张力、对话自然度、AI痕迹、语句通顺度。\n" +
                    "标出原文亮点句子，说明好在哪里；\n" +
                    "标出有问题的句子，指出缺陷（比如平铺直叙、缺少感官细节、句式重复）；\n" +
                    "给出可落地的提升训练方法。\n\n" +
                    "段落内容：\n" + text;
        } else if (action.equals("同义词推荐")) {
            user = "请对以下段落中的重点词汇，给出同义词/近义词推荐。\n" +
                    "区分：书面语、口语化、古风三种风格，适合网文写作替换。\n" +
                    "直接列出词汇和替换词，格式清晰。\n\n" +
                    "段落内容：\n" + text;
        } else {
            user = "请对以下段落给出优化提升建议。\n" +
                    "指出：\n" +
                    "1. 哪些句子可以改得更有画面感\n" +
                    "2. 哪些地方可以增加感官细节（视觉、听觉、嗅觉、触觉）\n" +
                    "3. 哪些冗余修饰词可以精简\n" +
                    "4. 给出具体的改写方向，不要直接重写全文\n\n" +
                    "段落内容：\n" + text;
        }

        String[] cfg = ApiClient.resolve(s);
        AppLog.log(this, AppLog.AI_REQ, "写作训练 - " + action);
        ApiClient.chatV2(system, user, cfg[0], s.aiApiKey, cfg[1], s.aiProvider, s.aiHeaders, new ApiClient.Callback() {
            @Override public void onResult(String content) {
                runOnUiThread(() -> {
                    String r = content == null ? "" : content.trim();
                    resultView.setText(r);
                    scoreBtn.setEnabled(true);
                    synBtn.setEnabled(true);
                    suggestBtn.setEnabled(true);
                    AppLog.log(TrainActivity.this, AppLog.AI_RES, "写作训练-" + action + "完成");
                });
            }
            @Override public void onError(String msg) {
                runOnUiThread(() -> {
                    resultView.setText("AI 请求失败：" + msg + "\n请检查 AI 配置");
                    scoreBtn.setEnabled(true);
                    synBtn.setEnabled(true);
                    suggestBtn.setEnabled(true);
                    AppLog.log(TrainActivity.this, AppLog.SYS, "写作训练-" + action + "失败：" + msg);
                });
            }
        });
    }

    // 应用字号到所有文本控件
    private void applyFontSize() {
        taskView.setTextSize(fontSize);
        inputEt.setTextSize(fontSize);
        resultView.setTextSize(fontSize);
    }

    // 保存字号设置
    private void saveFontSize() {
        getSharedPreferences("train_prefs", MODE_PRIVATE)
            .edit()
            .putFloat("font_size", fontSize)
            .apply();
        Toast.makeText(this, "字号：" + (int)fontSize + "sp", Toast.LENGTH_SHORT).show();
    }
}
