package com.novel.writer;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Environment;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.Layout;
import android.text.style.AlignmentSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;

/**
 * 公文助手 v1.32
 * UI：完全复用 Theme 统一组件（btn/btnGhost/input/section），和软件其他页面风格一致
 * 业务：对标 gongwen 项目（GB/T 9704 公文格式）
 */
public class DocActivity extends Activity {

    private int docType = 0;
    private String[] typeNames = {"通知", "报告", "请示", "函", "总结"};

    private EditText etOrg, etTitle, etTo, etBody, etSign;
    private TextView preview;

    private int dp(int v) { return Theme.dpH(this, v); }
    private float sz(int v) { return v * getResources().getDisplayMetrics().scaledDensity; }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Theme.applyStatusBar(this);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        try {
            setContentView(Theme.shell(this, buildContent()));
        } catch (Exception e) {
            AppLog.log(this, AppLog.SYS, "公文助手页面渲染失败：" + e.getMessage());
            Toast.makeText(this, "页面加载异常：" + e.getMessage(), Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        AppLog.log(this, AppLog.LIFE, "公文助手页面打开");
    }

    private LinearLayout buildContent() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(0, Theme.statusBarHeight(this), 0, 0);

        // === 统一页面头部 ===
        root.addView(Theme.pageHeader(this, "公文助手", v -> finish()));

        // === 顶部类型选择栏（用 Theme.chip 胶囊样式，和开题页流派选择一致）===
        LinearLayout typeBar = new LinearLayout(this);
        typeBar.setOrientation(LinearLayout.HORIZONTAL);
        typeBar.setPadding(dp(16), dp(8), dp(16), dp(4));
        for (int i = 0; i < typeNames.length; i++) {
            final int idx = i;
            TextView chip = Theme.chip(this, typeNames[i]);
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-2, -2);
            cp.rightMargin = dp(8);
            chip.setOnClickListener(v -> {
                docType = idx;
                AppLog.log(this, AppLog.UI, "切换公文类型：" + typeNames[idx]);
                updatePreview();
            });
            typeBar.addView(chip, cp);
        }
        root.addView(typeBar);

        ScrollView sv = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(8), dp(16), dp(24));
        sv.addView(box);

        // === 表单区：节标题 + Theme.input 统一输入框 ===
        box.addView(Theme.section(this, "发文机关"));
        etOrg = Theme.input(this, "如：XX监狱办公室", 1);
        box.addView(etOrg, margin(0, 4, 0, 16));

        box.addView(Theme.section(this, "标题"));
        etTitle = Theme.input(this, "如：关于开展XX工作的通知", 1);
        box.addView(etTitle, margin(0, 4, 0, 16));

        box.addView(Theme.section(this, "主送机关"));
        etTo = Theme.input(this, "如：各监区、各科室", 1);
        box.addView(etTo, margin(0, 4, 0, 16));

        box.addView(Theme.section(this, "正文"));
        etBody = Theme.input(this, "正文内容（自动首行缩进2字符、标点自动净化）", 6);
        box.addView(etBody, margin(0, 4, 0, 16));

        box.addView(Theme.section(this, "落款"));
        etSign = Theme.input(this, "落款单位 + 日期", 2);
        box.addView(etSign, margin(0, 4, 0, 16));

        // === 预览区 ===
        box.addView(Theme.section(this, "排版预览（GB/T 9704）"));
        preview = new TextView(this);
        preview.setTextSize(sz(15));
        preview.setLineSpacing(dp(6), 1.6f);
        preview.setBackground(Theme.bg(this, Theme.card(), Theme.R_MD, Theme.line()));
        preview.setPadding(dp(16), dp(14), dp(16), dp(14));
        box.addView(preview, margin(0, 4, 0, 16));

        // === 按钮区：用 Theme.btn / btnGhost，和全书大纲页按钮风格一致 ===
        Button cleanBtn = Theme.btnGhost(this, "一键标点净化");
        box.addView(cleanBtn, margin(0, 0, 0, 8));

        Button copyBtn = Theme.btnAccent(this, "复制全文");
        box.addView(copyBtn, margin(0, 0, 0, 8));

        Button exportBtn = Theme.btnAccent(this, "导出 TXT 到下载目录");
        box.addView(exportBtn, margin(0, 0, 0, 8));

        // 实时监听
        TextWatcher tw = new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) { updatePreview(); }
            public void afterTextChanged(android.text.Editable s) {}
        };
        etOrg.addTextChangedListener(tw);
        etTitle.addTextChangedListener(tw);
        etTo.addTextChangedListener(tw);
        etBody.addTextChangedListener(tw);
        etSign.addTextChangedListener(tw);

        // 按钮事件
        cleanBtn.setOnClickListener(v -> {
            etBody.setText(purify(etBody.getText().toString()));
            Toast.makeText(this, "已自动净化标点与空白", Toast.LENGTH_SHORT).show();
            AppLog.log(this, AppLog.UI, "执行公文标点净化");
        });
        copyBtn.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("doc", buildDocText()));
            Toast.makeText(this, "已复制到剪贴板", Toast.LENGTH_SHORT).show();
        });
        exportBtn.setOnClickListener(v -> exportTxt());

        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        return root;
    }

    private LinearLayout.LayoutParams margin(int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(dp(l), dp(t), dp(r), dp(b));
        return p;
    }

    // === 标点净化（对标 gongwen）===
    private String purify(String text) {
        if (text == null) return "";
        String s = text;
        s = s.replaceAll(",", "，").replaceAll("\\.", "。")
             .replaceAll(";", "；").replaceAll(":", "：")
             .replaceAll("\\?", "？").replaceAll("!", "！")
             .replaceAll("\\(", "（").replaceAll("\\)", "）");
        s = s.replaceAll("\n{3,}", "\n\n");
        s = s.replaceAll(" +\n", "\n");
        s = s.replaceAll("\n +", "\n");
        return s.trim();
    }

    // === 生成公文纯文本 ===
    private String buildDocText() {
        StringBuilder sb = new StringBuilder();
        String org = etOrg.getText().toString().trim();
        String title = etTitle.getText().toString().trim();
        String to = etTo.getText().toString().trim();
        String body = purify(etBody.getText().toString().trim());
        String sign = etSign.getText().toString().trim();

        if (!org.isEmpty()) sb.append(org).append("\n");
        if (!title.isEmpty()) sb.append(title).append("\n\n");
        if (!to.isEmpty()) sb.append(to).append("：\n");
        String[] paras = body.split("\n");
        for (String p : paras) {
            p = p.trim();
            if (!p.isEmpty()) sb.append("　　").append(p).append("\n");
        }
        if (!sign.isEmpty()) {
            sb.append("\n");
            String[] signLines = sign.split("\n");
            for (String sl : signLines) sb.append("　　　　　　").append(sl.trim()).append("\n");
        }
        return sb.toString();
    }

    // === 排版预览（Spannable 居中/右对齐）===
    private void updatePreview() {
        if (etOrg == null || preview == null) return;
        SpannableStringBuilder sb = new SpannableStringBuilder();
        String org = etOrg.getText().toString().trim();
        String title = etTitle.getText().toString().trim();
        String to = etTo.getText().toString().trim();
        String body = purify(etBody.getText().toString().trim());
        String sign = etSign.getText().toString().trim();

        if (!org.isEmpty()) {
            int start = sb.length();
            sb.append(org).append("\n");
            sb.setSpan(new AlignmentSpan.Standard(Layout.Alignment.ALIGN_CENTER), start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            sb.setSpan(new StyleSpan(Typeface.BOLD), start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        if (!title.isEmpty()) {
            int start = sb.length();
            sb.append(title).append("\n\n");
            sb.setSpan(new AlignmentSpan.Standard(Layout.Alignment.ALIGN_CENTER), start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            sb.setSpan(new StyleSpan(Typeface.BOLD), start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            sb.setSpan(new RelativeSizeSpan(1.2f), start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        if (!to.isEmpty()) sb.append(to).append("：\n");
        String[] paras = body.split("\n");
        for (String p : paras) {
            p = p.trim();
            if (!p.isEmpty()) sb.append("　　").append(p).append("\n");
        }
        if (!sign.isEmpty()) {
            sb.append("\n");
            int start = sb.length();
            String[] signLines = sign.split("\n");
            for (String sl : signLines) sb.append(sl.trim()).append("\n");
            sb.setSpan(new AlignmentSpan.Standard(Layout.Alignment.ALIGN_OPPOSITE), start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        preview.setText(sb);
    }

    private void exportTxt() {
        try {
            File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            if (!dir.exists()) dir.mkdirs();
            String title = etTitle.getText().toString().trim();
            if (title.isEmpty()) title = "公文";
            String safe = title.replaceAll("[\\\\/:*?\"<>|]", "_");
            File outFile = new File(dir, safe + "_" + System.currentTimeMillis() + ".txt");
            FileOutputStream fos = new FileOutputStream(outFile);
            fos.write(buildDocText().getBytes("UTF-8"));
            fos.close();
            AppLog.log(this, AppLog.SAVE, "公文已导出：" + outFile.getAbsolutePath());
            Toast.makeText(this, "已导出到下载目录：" + outFile.getName(), Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            AppLog.log(this, AppLog.SYS, "导出公文失败：" + e.getMessage());
            Toast.makeText(this, "导出失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        updatePreview();
    }

    private abstract class TextWatcher implements android.text.TextWatcher {
        public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
        public void afterTextChanged(android.text.Editable s) {}
    }
}
