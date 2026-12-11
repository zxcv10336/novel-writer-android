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
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * AI 设置页：第三方大模型提供商、接口地址、模型、Key 配置与连接自检。
 */
public class SettingsActivity extends Activity {

    // 动态配色；DARK 表示强调色按钮上的深色文字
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
    private LinearLayout pageBox;
    private EditText keyInput, baseInput, modelInput, thinkInput, headersInput, bodyInput, effortInput;
    private TextView selfCheckBox;

    /** 各提供商常用模型快捷选项 */
    private static final Map<String, String[]> QUICK_MODELS = new HashMap<>();
    static {
        QUICK_MODELS.put("deepseek", new String[]{"deepseek-chat", "deepseek-reasoner"});
        QUICK_MODELS.put("openai", new String[]{"gpt-4o-mini", "gpt-4o", "o3-mini", "gpt-4o"});
        QUICK_MODELS.put("kimi", new String[]{"moonshot-v1-8k", "moonshot-v1-32k", "moonshot-v1-128k", "kimi-thinking"});
        QUICK_MODELS.put("qwen", new String[]{"qwen-plus", "qwen-turbo", "qwen-max", "qwen3-max"});
        QUICK_MODELS.put("glm", new String[]{"glm-4-flash", "glm-4-plus", "glm-4.5-thinking"});
        QUICK_MODELS.put("minimax", new String[]{"MiniMax-Text-01", "abab6.5s-chat"});
        QUICK_MODELS.put("mistral", new String[]{"mistral-small-latest", "mistral-medium-latest", "mistral-large-latest"});
        QUICK_MODELS.put("stepfun", new String[]{"step-1-8k", "step-1-32k"});
        QUICK_MODELS.put("grok", new String[]{"grok-4", "grok-4-fast"});
        QUICK_MODELS.put("siliconflow", new String[]{"Qwen/Qwen2.5-7B-Instruct", "deepseek-ai/DeepSeek-V3", "THUDM/glm-4-9b-chat"});
        QUICK_MODELS.put("mimo", new String[]{"MiMo-7B-RL", "MiMo-7B"});
        QUICK_MODELS.put("claude", new String[]{"claude-sonnet-4-20250514", "claude-haiku-4-5-20251001", "claude-opus-4-20250514"});
        QUICK_MODELS.put("gemini", new String[]{"gemini-2.0-flash", "gemini-2.5-flash", "gemini-2.5-pro"});
    }

    /** 把控件当前输入同步到状态对象（未点保存也能被自检/测试读取） */
    private void syncInputs() {
        if (baseInput != null) state.settings.aiBaseUrl = baseInput.getText().toString().trim();
        if (modelInput != null) state.settings.aiModel = modelInput.getText().toString().trim();
        if (keyInput != null) state.settings.aiApiKey = keyInput.getText().toString().trim();
        if (thinkInput != null) state.settings.aiThinkModel = thinkInput.getText().toString().trim();
        if (headersInput != null) state.settings.aiHeaders = headersInput.getText().toString().trim();
        if (bodyInput != null) state.settings.aiBody = bodyInput.getText().toString().trim();
        if (effortInput != null) state.settings.aiEffort = effortInput.getText().toString().trim();
    }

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
    protected void onDestroy() {
        try {
            if (consoleDlg != null && consoleDlg.isShowing()) consoleDlg.dismiss();
        } catch (Exception ignore) {
        }
        consoleTv = null;
        super.onDestroy();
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
        return Theme.pageHeader(this, "AI 设置", v -> finish());
    }

    private void render() {
        applyTheme();
        Theme.applyStatusBar(this);
        root.setBackgroundColor(0x00000000);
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

        // ============ 第三方 AI ============
        TextView aiTitle = new TextView(this);
        aiTitle.setText("第三方 AI（大模型直连）");
        aiTitle.setTextColor(ACCENT);
        aiTitle.setTextSize(sz(18));
        aiTitle.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        LinearLayout.LayoutParams ail = new LinearLayout.LayoutParams(-1, -2);
        ail.topMargin = dp(Theme.SP_SM);
        box.addView(aiTitle, ail);
        TextView aiHint = new TextView(this);
        aiHint.setText("内置 DeepSeek / OpenAI / Kimi / 通义 / 智谱GLM / MiniMax / Mistral / 阶跃 / Grok / 硅基流动 / 小米MiMo / Claude / Gemini，填入 API Key 即可调用；Claude、Gemini 自动走官方协议。");
        aiHint.setTextColor(SUB);
        aiHint.setTextSize(sz(12));
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(-1, -2);
        hl.topMargin = dp(4);
        box.addView(aiHint, hl);

        // ============ 全局 AI Skill（安装后对所有 AI 调用生效） ============
        buildSkillSection(box);

        // 提供商选择：2 列大卡片网格（徽标 + 名称 + 描述 + 选中勾选角标）
        box.addView(sectionTitle("提供商"));
        TextView provHint = new TextView(this);
        provHint.setText("共 " + ApiClient.PROVIDERS.length + " 家，点卡片切换。选中后自动带入默认接口地址与模型。");
        provHint.setTextColor(SUB);
        provHint.setTextSize(sz(11));
        LinearLayout.LayoutParams pht = new LinearLayout.LayoutParams(-1, -2);
        pht.topMargin = dp(4);
        box.addView(provHint, pht);

        final java.util.Map<String, String> provDesc = new java.util.HashMap<>();
        provDesc.put("deepseek", "深度求索 · 中文强");
        provDesc.put("openai", "ChatGPT · 通用强");
        provDesc.put("kimi", "月之暗面 · 长文强");
        provDesc.put("qwen", "阿里云 · 国产稳定");
        provDesc.put("glm", "智谱 · 开源系");
        provDesc.put("minimax", "MiniMax · 文本01");
        provDesc.put("mistral", "Mistral · 欧系");
        provDesc.put("stepfun", "阶跃星辰 · 国产");
        provDesc.put("grok", "x.ai · 直率风格");
        provDesc.put("siliconflow", "硅基流动 · 聚合开源");
        provDesc.put("mimo", "小米 · 端侧模型");
        provDesc.put("claude", "Anthropic · 写作强");
        provDesc.put("gemini", "Google · 多模态");
        provDesc.put("custom", "自填地址 · OpenAI 兼容");

        LinearLayout provGrid = new LinearLayout(this);
        provGrid.setOrientation(LinearLayout.VERTICAL);
        provGrid.setPadding(0, dp(4), 0, 0);
        box.addView(provGrid);
        LinearLayout row = null;
        int col = 0;
        for (int i = 0; i < ApiClient.PROVIDERS.length; i++) {
            final ApiClient.Provider p = ApiClient.PROVIDERS[i];
            if (col == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
                rlp.topMargin = dp(8);
                provGrid.addView(row, rlp);
            }
            boolean sel = state.settings.aiProvider.equals(p.id);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, -2, 1f);
            if (col == 0) clp.rightMargin = dp(8);
            row.addView(buildProviderCard(p, sel, provDesc), clp);
            col = (col + 1) % 2;
        }

        // Base URL
        box.addView(sectionTitle("接口地址 Base URL"));
        baseInput = Theme.input(this, "OpenAI 兼容接口地址", 1);
        ApiClient.Provider cur = ApiClient.findProvider(state.settings.aiProvider);
        baseInput.setText(state.settings.aiBaseUrl.isEmpty()
                ? (state.settings.aiProvider.equals("custom") ? "https://" : cur.baseUrl)
                : state.settings.aiBaseUrl);
        LinearLayout.LayoutParams blp2 = new LinearLayout.LayoutParams(-1, -2);
        blp2.topMargin = dp(8);
        box.addView(baseInput, blp2);

        // Model
        box.addView(sectionTitle("模型名 Model"));
        modelInput = Theme.input(this, "如 deepseek-chat / gpt-4o-mini", 1);
        modelInput.setText(state.settings.aiModel.isEmpty() ? cur.defaultModel : state.settings.aiModel);
        LinearLayout.LayoutParams mlp2 = new LinearLayout.LayoutParams(-1, -2);
        mlp2.topMargin = dp(8);
        box.addView(modelInput, mlp2);

        // 当前提供商常用模型快捷选择（横向滚动大胶囊）
        String[] quickModels = QUICK_MODELS.get(state.settings.aiProvider);
        if (quickModels != null && quickModels.length > 0) {
            HorizontalScrollView modelHsv = new HorizontalScrollView(this);
            modelHsv.setHorizontalScrollBarEnabled(false);
            LinearLayout.LayoutParams mhsv = new LinearLayout.LayoutParams(-1, -2);
            mhsv.topMargin = dp(10);
            box.addView(modelHsv, mhsv);
            LinearLayout modelRow = new LinearLayout(this);
            modelRow.setOrientation(LinearLayout.HORIZONTAL);
            modelRow.setPadding(dp(2), dp(2), dp(2), dp(2));
            modelHsv.addView(modelRow);
            for (final String m : quickModels) {
                TextView q = Theme.chip(this, m);
                boolean sel = m.equals(state.settings.aiModel);
                applyToggle(q, sel);
                q.setTextSize(sz(13));
                LinearLayout.LayoutParams qlp = new LinearLayout.LayoutParams(-2, dp(Theme.H_CHIP));
                qlp.rightMargin = dp(8);
                modelRow.addView(q, qlp);
                q.setOnClickListener(v -> {
                    AppLog.log(this, AppLog.CFG, "选择快捷模型：" + m);
                    state.settings.aiModel = m;
                    save();
                    render();
                });
            }
        }

        // API Key
        box.addView(sectionTitle("API Key"));
        keyInput = Theme.input(this, "sk-...", 1);
        keyInput.setText(state.settings.aiApiKey);
        keyInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        LinearLayout.LayoutParams klp2 = new LinearLayout.LayoutParams(-1, -2);
        klp2.topMargin = dp(8);
        box.addView(keyInput, klp2);

        // 深度思考开关（推理模型：细纲/拆书/分析/对话自动切换）
        box.addView(sectionTitle("深度思考（推理模型）"));
        Button thinkToggle = new Button(this);
        thinkToggle.setAllCaps(false);
        thinkToggle.setTextSize(sz(12));
        thinkToggle.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        thinkToggle.setText(state.settings.aiThinking ? "✓ 深度思考已开启（使用推理模型）" : "深度思考未开启（使用普通模型）");
        applyToggle(thinkToggle, state.settings.aiThinking);
        LinearLayout.LayoutParams ttlp = new LinearLayout.LayoutParams(-1, dp(Theme.H_BTN));
        ttlp.topMargin = dp(8);
        box.addView(thinkToggle, ttlp);
        thinkToggle.setOnClickListener(v -> {
            state.settings.aiThinking = !state.settings.aiThinking;
            thinkToggle.setText(state.settings.aiThinking ? "✓ 深度思考已开启（使用推理模型）" : "深度思考未开启（使用普通模型）");
            applyToggle(thinkToggle, state.settings.aiThinking);
            save();
        });
        TextView thinkHint = new TextView(this);
        thinkHint.setText("开启后，细纲 / 拆书 / 作品分析 / 对话会自动改用推理模型（如 deepseek-reasoner、o3-mini、glm-4.5-thinking、qwen3-max、kimi-thinking）。");
        thinkHint.setTextColor(SUB);
        thinkHint.setTextSize(sz(11));
        thinkHint.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams thl = new LinearLayout.LayoutParams(-1, -2);
        thl.topMargin = dp(4);
        box.addView(thinkHint, thl);

        thinkInput = Theme.input(this, "推理模型名（留空按提供商内置映射自动选择）", 1);
        thinkInput.setText(state.settings.aiThinkModel);
        LinearLayout.LayoutParams tkl = new LinearLayout.LayoutParams(-1, -2);
        tkl.topMargin = dp(6);
        box.addView(thinkInput, tkl);

        // 附加请求头（OneAPI 等聚合网关）
        box.addView(sectionTitle("附加请求头（可选）"));
        headersInput = Theme.input(this, "JSON 格式，如 {\"X-Api-Key\":\"sk-xxx\"}；留空不添加", 1);
        headersInput.setText(state.settings.aiHeaders);
        box.addView(headersInput);
        TextView headersHint = new TextView(this);
        headersHint.setText("适配 OneAPI / new-api 等聚合网关的自定义鉴权头；Key 仍填在「API Key」。");
        headersHint.setTextColor(SUB);
        headersHint.setTextSize(sz(11));
        LinearLayout.LayoutParams hhl = new LinearLayout.LayoutParams(-1, -2);
        hhl.topMargin = dp(4);
        box.addView(headersHint, hhl);

        // 自定义请求体（对应 Eta custom_body_json）
        box.addView(sectionTitle("自定义请求体（可选）"));
        bodyInput = Theme.input(this, "JSON 格式，如 {\"max_tokens\":4096,\"top_p\":0.9}；留空不修改", 1);
        bodyInput.setText(state.settings.aiBody);
        box.addView(bodyInput);
        TextView bodyHint = new TextView(this);
        bodyHint.setText("向请求体追加额外参数（Claude/Gemini 同样生效）；messages/contents 等结构键自动保护。");
        bodyHint.setTextColor(SUB);
        bodyHint.setTextSize(sz(11));
        LinearLayout.LayoutParams bhl = new LinearLayout.LayoutParams(-1, -2);
        bhl.topMargin = dp(4);
        box.addView(bodyHint, bhl);

        // 思考强度（OpenAI 系推理模型 reasoning_effort）
        box.addView(sectionTitle("思考强度（推理模型）"));
        LinearLayout effortRow = new LinearLayout(this);
        effortRow.setOrientation(LinearLayout.HORIZONTAL);
        box.addView(effortRow);
        final String[] efforts = new String[]{"自动", "off", "low", "medium", "high"};
        for (final String e : efforts) {
            TextView tv = Theme.chip(this, e);
            boolean sel = e.equals("自动")
                    ? state.settings.aiEffort.isEmpty()
                    : state.settings.aiEffort.equals(e);
            tv.setBackground(rounded(sel ? ACCENT : CARD, Theme.R_LG, sel ? ACCENT : LINE));
            tv.setTextColor(sel ? DARK : TEXT);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(Theme.H_CHIP), 1f);
            lp.rightMargin = dp(6);
            effortRow.addView(tv, lp);
            tv.setOnClickListener(v -> {
                state.settings.aiEffort = e.equals("自动") ? "" : e;
                save();
                render();
            });
        }
        effortInput = Theme.input(this, "也可直接输入任意强度值（OpenAI 推理模型专用，其他模型自动忽略）", 1);
        effortInput.setText(state.settings.aiEffort);
        LinearLayout.LayoutParams eil = new LinearLayout.LayoutParams(-1, -2);
        eil.topMargin = dp(6);
        box.addView(effortInput, eil);

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams brlp = new LinearLayout.LayoutParams(-1, -2);
        brlp.topMargin = dp(12);
        box.addView(btnRow, brlp);

        Button saveBtn = new Button(this);
        saveBtn.setText("保存配置");
        saveBtn.setTextColor(DARK);
        saveBtn.setTextSize(sz(13));
        saveBtn.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        saveBtn.setBackground(rounded(ACCENT, Theme.R_MD, ACCENT));
        btnRow.addView(saveBtn, new LinearLayout.LayoutParams(0, -2, 1f));
        saveBtn.setOnClickListener(v -> {
            syncInputs();
            String[] cfg = ApiClient.resolve(state.settings);
            AppLog.log(this, AppLog.CFG, "保存 AI 配置：提供商=" + state.settings.aiProvider
                    + "｜地址=" + cfg[0] + "｜模型=" + cfg[1]
                    + "｜密钥=" + AppLog.maskKey(state.settings.aiApiKey)
                    + "｜第三方就绪=" + state.settings.thirdPartyReady());
            save();
            Toast.makeText(this, "配置已保存", Toast.LENGTH_SHORT).show();
        });

        Button testBtn = new Button(this);
        testBtn.setText("测试连接");
        testBtn.setTextColor(ACCENT);
        testBtn.setTextSize(sz(13));
        testBtn.setBackground(rounded(CARD, Theme.R_MD, LINE));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -2, 1f);
        tlp.leftMargin = dp(8);
        btnRow.addView(testBtn, tlp);
        testBtn.setOnClickListener(v -> {
            syncInputs();
            save();
            String key = state.settings.aiApiKey;
            if (!state.settings.thirdPartyReady()) {
                Toast.makeText(this, "请先填写完整 API Key 与接口地址", Toast.LENGTH_SHORT).show();
                return;
            }
            String[] cfg = ApiClient.resolve(state.settings);
            AppLog.log(this, AppLog.AI_REQ, "测试连接｜提供商=" + state.settings.aiProvider
                    + "｜地址=" + cfg[0] + "｜模型=" + cfg[1] + "｜密钥=" + AppLog.maskKey(key));
            Toast.makeText(this, "正在请求 AI，请稍候…", Toast.LENGTH_SHORT).show();
            ApiClient.chat("你是连接测试助手，只回复四个字：连接成功。", "测试",
                    cfg[0], key, cfg[1], new ApiClient.Callback() {
                        @Override public void onResult(String content) {
                            AppLog.log(SettingsActivity.this, AppLog.AI_RES, "测试连接成功：" + content);
                            Toast.makeText(SettingsActivity.this, "✓ " + content, Toast.LENGTH_LONG).show();
                        }
                        @Override public void onError(String msg) {
                            AppLog.log(SettingsActivity.this, AppLog.AI_ERR, "测试连接失败：" + msg);
                            Toast.makeText(SettingsActivity.this, "✗ " + msg, Toast.LENGTH_LONG).show();
                        }
                    });
        });

        // ============ DeepSeek 用量查询（仅 DeepSeek 提供商时显示） ============
        if ("deepseek".equals(state.settings.aiProvider)) {
            TextView usageTitle = new TextView(this);
            usageTitle.setText("DeepSeek 用量查询");
            usageTitle.setTextColor(ACCENT);
            usageTitle.setTextSize(sz(16));
            usageTitle.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            LinearLayout.LayoutParams utl = new LinearLayout.LayoutParams(-1, -2);
            utl.topMargin = dp(24);
            box.addView(usageTitle, utl);
            TextView usageHint = new TextView(this);
            usageHint.setText("使用当前填入的 DeepSeek Key 查询账户余额与可用状态（请求 api.deepseek.com/user/balance）。");
            usageHint.setTextColor(SUB);
            usageHint.setTextSize(sz(12));
            LinearLayout.LayoutParams uhl = new LinearLayout.LayoutParams(-1, -2);
            uhl.topMargin = dp(4);
            box.addView(usageHint, uhl);

            Button usageBtn = new Button(this);
            usageBtn.setText("查询用量 / 余额");
            usageBtn.setTextColor(DARK);
            usageBtn.setTextSize(sz(13));
            usageBtn.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            usageBtn.setBackground(rounded(ACCENT, Theme.R_MD, ACCENT));
            LinearLayout.LayoutParams ubl = new LinearLayout.LayoutParams(-1, -2);
            ubl.topMargin = dp(10);
            box.addView(usageBtn, ubl);

            final TextView usageBox = new TextView(this);
            usageBox.setText("点上方按钮查询当前 Key 的账户余额。");
            usageBox.setTextColor(SUB);
            usageBox.setTextSize(sz(13));
            usageBox.setLineSpacing(dp(4), 1f);
            usageBox.setPadding(dp(12), dp(10), dp(12), dp(10));
            usageBox.setBackground(rounded(CARD, Theme.R_MD, LINE));
            LinearLayout.LayoutParams usl = new LinearLayout.LayoutParams(-1, -2);
            usl.topMargin = dp(8);
            box.addView(usageBox, usl);

            usageBtn.setOnClickListener(v -> {
                syncInputs();
                save();
                String key = state.settings.aiApiKey;
                if (!state.settings.thirdPartyReady()) {
                    Toast.makeText(this, "请先填写完整 DeepSeek API Key 与接口地址", Toast.LENGTH_SHORT).show();
                    return;
                }
                String base = state.settings.aiBaseUrl.isEmpty()
                        ? ApiClient.findProvider("deepseek").baseUrl : state.settings.aiBaseUrl;
                usageBox.setText("正在查询 DeepSeek 用量…");
                usageBtn.setEnabled(false);
                ApiClient.queryDeepseekBalance(key, base, new ApiClient.Callback() {
                    @Override public void onResult(String content) {
                        usageBox.setText("✓ " + content);
                        usageBox.setTextColor(TEXT);
                        usageBtn.setEnabled(true);
                        AppLog.log(SettingsActivity.this, AppLog.AI_RES, "DeepSeek 用量查询成功：" + content);
                    }
                    @Override public void onError(String msg) {
                        usageBox.setText("✗ " + msg);
                        usageBox.setTextColor(TEXT);
                        usageBtn.setEnabled(true);
                        AppLog.log(SettingsActivity.this, AppLog.AI_ERR, "DeepSeek 用量查询失败：" + msg);
                    }
                });
            });
        }

        // ============ 后台自检 ============
        TextView checkTitle = new TextView(this);
        checkTitle.setText("后台自检（验证数据库 / 网络 / AI 是否打通）");
        checkTitle.setTextColor(ACCENT);
        checkTitle.setTextSize(sz(16));
        checkTitle.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        LinearLayout.LayoutParams ctl = new LinearLayout.LayoutParams(-1, -2);
        ctl.topMargin = dp(24);
        box.addView(checkTitle, ctl);

        Button checkBtn = new Button(this);
        checkBtn.setText("▶ 开始自检");
        checkBtn.setTextColor(DARK);
        checkBtn.setTextSize(sz(13));
        checkBtn.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        checkBtn.setBackground(rounded(ACCENT, Theme.R_MD, ACCENT));
        LinearLayout.LayoutParams cbl = new LinearLayout.LayoutParams(-1, -2);
        cbl.topMargin = dp(8);
        box.addView(checkBtn, cbl);

        selfCheckBox = new TextView(this);
        selfCheckBox.setText("填写 Key 后可直接点「开始自检」，逐项检测：\n① 数据库读写 ② 网络连通 ③ 第三方 AI 调用 ④ 小说库数量");
        selfCheckBox.setTextColor(SUB);
        selfCheckBox.setTextSize(sz(13));
        selfCheckBox.setLineSpacing(dp(4), 1f);
        selfCheckBox.setPadding(dp(12), dp(10), dp(12), dp(10));
        selfCheckBox.setBackground(rounded(CARD, Theme.R_MD, LINE));
        LinearLayout.LayoutParams scl = new LinearLayout.LayoutParams(-1, -2);
        scl.topMargin = dp(8);
        box.addView(selfCheckBox, scl);

        checkBtn.setOnClickListener(v -> runSelfCheck());

        Theme.unifyButtons(root);
    }

    private void runSelfCheck() {
        // 先把控件当前输入同步落盘，避免填了配置却没点“保存配置”导致自检读到旧值
        syncInputs();
        save();
        AppLog.log(this, AppLog.SYS, "开始后台自检（数据库 / 网络 / AI / 小说库）");

        final StringBuilder out = new StringBuilder();
        out.append("自检中…\n");

        // ① 数据库读写
        try {
            long id = AppDB.get(this).addNovel("__selftest__", "", "test");
            boolean ok = id > 0;
            AppDB.get(this).deleteNovel(id);
            out.append(ok ? "① 数据库读写：✓ 正常（SQLite 可用）\n" : "① 数据库读写：✗ 写入失败\n");
            AppLog.log(this, AppLog.SYS, "自检① 数据库读写" + (ok ? "正常" : "失败"));
        } catch (Exception e) {
            out.append("① 数据库读写：✗ ").append(e.getMessage()).append("\n");
            AppLog.log(this, AppLog.SYS, "自检① 数据库异常：" + e.getMessage());
        }
        selfCheckBox.setText(out.toString());

        if (state.settings.thirdPartyReady()) {
            final String[] cfg = ApiClient.resolve(state.settings);
            String pname = ApiClient.findProvider(state.settings.aiProvider).name;
            out.append("③ 第三方 AI：已配置 ").append(pname).append(" / ").append(cfg[1]).append("\n");
            selfCheckBox.setText(out.toString());

            // ② 网络连通
            AppLog.log(this, AppLog.CFG, "自检配置快照：提供商=" + state.settings.aiProvider
                    + "｜地址=" + cfg[0] + "｜模型=" + cfg[1] + "｜密钥=" + AppLog.maskKey(state.settings.aiApiKey));
            ApiClient.ping(cfg[0], new ApiClient.Callback() {
                @Override public void onResult(String content) {
                    out.append("② 网络连通：✓ ").append(content).append("\n");
                    selfCheckBox.setText(out.toString());
                    // ③ 真实发一条消息验证 AI 调用
                    ApiClient.chat("你是自检助手，只回复：AI调用成功", "ping",
                            cfg[0], state.settings.aiApiKey, cfg[1], new ApiClient.Callback() {
                        @Override public void onResult(String c) {
                            out.append("③ AI 调用：✓ ").append(c).append("\n");
                            appendNovelCount(out);
                            selfCheckBox.setText(out.toString());
                            AppLog.log(SettingsActivity.this, AppLog.AI_RES, "自检 AI 调用成功：" + c);
                            Toast.makeText(SettingsActivity.this, "自检完成，后台全部打通", Toast.LENGTH_LONG).show();
                        }
                        @Override public void onError(String msg) {
                            out.append("③ AI 调用：✗ ").append(msg).append("\n");
                            appendNovelCount(out);
                            selfCheckBox.setText(out.toString());
                            AppLog.log(SettingsActivity.this, AppLog.AI_ERR, "自检 AI 调用失败：" + msg);
                        }
                    });
                }
                @Override public void onError(String msg) {
                    out.append("② 网络连通：✗ ").append(msg).append("\n");
                    appendNovelCount(out);
                    selfCheckBox.setText(out.toString());
                    AppLog.log(SettingsActivity.this, AppLog.AI_ERR, "自检网络连通失败：" + msg);
                }
            });
        } else {
            out.append("② 网络连通：—（未完整配置 Key 与接口地址，跳过外网测试）\n");
            out.append("③ 第三方 AI：未配置完成（本应用不使用内置 AI，请先在「AI 设置」填入 Key 与模型）\n");
            appendNovelCount(out);
            selfCheckBox.setText(out.toString());
        }
    }

    private void appendNovelCount(StringBuilder out) {
        try {
            List<AppDB.Novel> novels = AppDB.get(this).getNovels();
            out.append("④ 小说库：共 ").append(novels.size()).append(" 本（可在首页→小说库 查看/拆书）\n");
        } catch (Exception e) {
            out.append("④ 小说库：✗ 读取失败\n");
        }
    }

    // ================= 本地文件导入 Skill =================

    private static final int REQ_LOCAL_SKILL = 6201;

    // ================= 安装控制台（可观测安装） =================
    private AlertDialog consoleDlg;
    private TextView consoleTv;
    private final StringBuilder consoleBuf = new StringBuilder();
    private long consoleT0;

    private void openConsole(String... cmds) {
        consoleBuf.setLength(0);
        consoleT0 = System.currentTimeMillis();
        consoleTv = new TextView(this);
        consoleTv.setTypeface(Typeface.MONOSPACE);
        consoleTv.setTextSize(sz(10.5f));
        consoleTv.setTextColor(0xFFC8F7D4);
        consoleTv.setBackgroundColor(0xFF0E1411);
        consoleTv.setPadding(dp(10), dp(9), dp(10), dp(9));
        consoleTv.setTextIsSelectable(true);
        consoleTv.setLineSpacing(dp(2), 1f);

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(0xFF0E1411);
        sv.addView(consoleTv, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(10), dp(8), dp(10), 0);
        wrap.addView(sv, new LinearLayout.LayoutParams(-1, dp(300)));

        consoleDlg = new AlertDialog.Builder(this)
                .setTitle("安装控制台")
                .setView(wrap)
                .setPositiveButton("复制日志", (d, w) -> {
                    ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("skill-install", consoleBuf.toString()));
                    Toast.makeText(this, "日志已复制", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("关闭", null)
                .create();
        consoleDlg.show();

        cLogRaw("$ skill install --local --scope global");
        for (String c : cmds) cLogRaw("  → " + c);
        cLogRaw("");
    }

    private void cLog(String line) {
        long ms = System.currentTimeMillis() - consoleT0;
        cLogRaw(String.format("[%6.2fs] %s", ms / 1000.0, line));
    }

    private void cLogRaw(final String line) {
        final String s = line + "\n";
        runOnUiThread(() -> {
            consoleBuf.append(s);
            if (consoleTv != null) {
                consoleTv.setText(consoleBuf.toString());
                if (consoleTv.getParent() instanceof ScrollView) {
                    ((ScrollView) consoleTv.getParent()).fullScroll(View.FOCUS_DOWN);
                }
            }
        });
    }

    private void pickLocalSkill() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                "text/plain", "text/markdown", "application/json",
                "application/zip", "application/x-zip-compressed", "multipart/x-zip",
                "application/octet-stream", "*/*"});
        try {
            startActivityForResult(i, REQ_LOCAL_SKILL);
        } catch (Exception e) {
            Toast.makeText(this, "打不开文件选择器：" + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_LOCAL_SKILL || resultCode != RESULT_OK || data == null) return;
        ArrayList<Uri> uris = new ArrayList<>();
        if (data.getClipData() != null) {
            int n = data.getClipData().getItemCount();
            for (int i = 0; i < n; i++) uris.add(data.getClipData().getItemAt(i).getUri());
        } else if (data.getData() != null) {
            uris.add(data.getData());
        }
        if (uris.isEmpty()) return;
        String[] labels = new String[uris.size()];
        for (int i = 0; i < uris.size(); i++) labels[i] = shortLabel(uris.get(i));
        openConsole(labels);
        new Thread(() -> {
            int ok = 0, fail = 0;
            StringBuilder names = new StringBuilder();
            int idx = 0;
            for (Uri u : uris) {
                idx++;
                try {
                    cLog("[文件 " + idx + "/" + uris.size() + "] " + shortLabel(u));
                    byte[] bytes = readUriBytes(u);
                    if (bytes == null || bytes.length == 0) {
                        cLog("  ✗ 读不到内容，跳过");
                        fail++; continue;
                    }
                    cLog("  读取 " + String.format("%,d", bytes.length) + " 字节");
                    int n;
                    if (isZip(bytes)) {
                        cLog("  类型识别：ZIP（文件头 PK）");
                        n = importSkillZip(bytes, fileNameOf(u));
                    } else {
                        cLog("  类型识别：文本（.md / .txt / .json）");
                        String raw = decodeText(bytes);
                        if (raw == null || raw.trim().isEmpty()) {
                            cLog("  ✗ 解码后为空，跳过");
                            fail++; continue;
                        }
                        n = importSkillPayload(raw, fileNameOf(u));
                    }
                    if (n <= 0) {
                        cLog("  ✗ 没解析出可用 Skill");
                        fail++; continue;
                    }
                    cLog("  ✓ 本文件导入 " + n + " 项");
                    cLog("");
                    ok += n;
                    if (names.length() > 0) names.append("、");
                    names.append(shortLabel(u));
                } catch (Exception e) {
                    fail++;
                    AppLog.log(this, AppLog.CFG, "本地导入 Skill 失败：" + e.getMessage());
                }
            }
            AppState.get().save(this);
            final int okF = ok, failF = fail;
            final String nm = names.toString();
            cLog("$ skill list --enabled");
            cLog("  导入项生效 " + SkillLibrary.imported().size() + " 个 · 作用域全局");
            cLog(okF > 0 ? "✓ 完成：成功 " + okF + " 项" + (failF > 0 ? "，失败 " + failF : "")
                    : "✗ 结束：无成功项" + (failF > 0 ? "，失败 " + failF : ""));
            runOnUiThread(() -> {
                AppLog.log(this, AppLog.CFG, "本地导入 Skill 完成：" + okF + " 项" + (failF > 0 ? "，失败 " + failF : ""));
                Toast.makeText(this, okF > 0
                        ? "已导入 " + okF + " 个 Skill（" + nm + "），全局生效"
                        : "没读到可用内容（支持 .md / .txt / .json / .zip）", Toast.LENGTH_LONG).show();
                render();
            });
        }).start();
    }

    private byte[] readUriBytes(Uri u) throws Exception {
        InputStream is = getContentResolver().openInputStream(u);
        if (is == null) return null;
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = is.read(buf)) != -1) bos.write(buf, 0, n);
        is.close();
        return bos.toByteArray();
    }

    /** 按 UTF-8 严格解码，失败回退 GB18030；兼容 BOM */
    private String decodeText(byte[] raw) {
        if (raw == null) return null;
        String text;
        try {
            text = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(java.nio.ByteBuffer.wrap(raw)).toString();
        } catch (Exception e) {
            text = new String(raw, Charset.forName("GB18030"));
        }
        if (text.startsWith("\uFEFF")) text = text.substring(1);
        return text;
    }

    /** zip 魔数判断 */
    private boolean isZip(byte[] b) {
        return b != null && b.length > 4 && b[0] == 0x50 && b[1] == 0x4B
                && (b[2] == 3 || b[2] == 5 || b[2] == 7) && (b[3] == 4 || b[3] == 6 || b[3] == 8);
    }

    private int depthOf(String path) {
        int d = 0;
        for (int i = 0; i < path.length(); i++) if (path.charAt(i) == '/') d++;
        return d;
    }

    /**
     * 导入 zip 形式的 Skill 包：抽出 SKILL.md 作正文，references/ 等其余 md、txt
     * 追加为附节；名称取 SKILL.md 头部的 name: 或一级标题。
     */
    private int importSkillZip(byte[] data, String fallbackName) {
        Map<String, String> texts = new java.util.LinkedHashMap<>();    // .md / .txt（解析用）
        Map<String, byte[]> assets = new java.util.LinkedHashMap<>();   // 全量文件原始字节（含脚本、配置、图片）
        try {
            java.util.zip.ZipInputStream zin = new java.util.zip.ZipInputStream(
                    new java.io.ByteArrayInputStream(data));
            java.util.zip.ZipEntry e;
            byte[] buf = new byte[4096];
            int guard = 0;
            while ((e = zin.getNextEntry()) != null) {
                if (e.isDirectory()) continue;
                String path = e.getName();
                String base0 = path.substring(path.lastIndexOf('/') + 1);
                if (path.startsWith("__MACOSX/") || base0.equals(".DS_Store") || base0.equals("Thumbs.db")) continue;
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                int n;
                long total = 0;
                boolean over = false;
                while ((n = zin.read(buf)) != -1) {
                    total += n;
                    if (total > 20000000) { over = true; break; }   // 单文件 20MB
                    bos.write(buf, 0, n);
                }
                if (over) {
                    AppLog.log(this, AppLog.CFG, "跳过超大文件：" + path);
                    continue;
                }
                byte[] bytes = bos.toByteArray();
                assets.put(path, bytes);                            // 全部文件都留存
                String low = path.toLowerCase();
                boolean isText = low.endsWith(".md") || low.endsWith(".markdown") || low.endsWith(".txt");
                if (isText) {
                    String txt = decodeText(bytes);
                    if (txt != null && !txt.trim().isEmpty()) texts.put(path, txt);
                }
                if (++guard > 3000) break;
            }
            zin.close();
        } catch (Exception ex) {
            AppLog.log(this, AppLog.CFG, "解压 Skill 包失败：" + ex.getMessage());
            cLog("  ✗ 解压失败：" + ex.getMessage());
            return 0;
        }
        long totalBytes = 0;
        int py = 0, cfg = 0, img = 0, other = 0;
        for (Map.Entry<String, byte[]> en : assets.entrySet()) {
            totalBytes += en.getValue().length;
            String low = en.getKey().toLowerCase();
            if (low.endsWith(".py") || low.endsWith(".sh") || low.endsWith(".js")
                    || low.endsWith(".ts") || low.endsWith(".java")) py++;
            else if (low.endsWith(".json") || low.endsWith(".yaml") || low.endsWith(".yml")
                    || low.endsWith(".toml") || low.endsWith(".ini")) cfg++;
            else if (low.endsWith(".png") || low.endsWith(".jpg") || low.endsWith(".jpeg")
                    || low.endsWith(".gif") || low.endsWith(".webp") || low.endsWith(".svg")) img++;
            else if (!low.endsWith(".md") && !low.endsWith(".markdown") && !low.endsWith(".txt")) other++;
        }
        cLog("  解压完成：文件 " + assets.size() + " 个（" + humanSize(totalBytes) + "）· md/txt "
                + texts.size() + " · 脚本 " + py + " · 配置 " + cfg + " · 图片 " + img
                + (other > 0 ? " · 其他 " + other : ""));
        if (texts.isEmpty()) return 0;

        // 入口识别：只有层级最浅的 SKILL.md 才算入口；更深的 SKILL.md 是子模块，并入父技能
        int minDepth = Integer.MAX_VALUE;
        for (String path : texts.keySet()) {
            if (!baseName(path).equalsIgnoreCase("SKILL.md")) continue;
            int d = depthOf(path);
            if (d < minDepth) minDepth = d;
        }
        List<String> entries = new ArrayList<>();
        if (minDepth != Integer.MAX_VALUE) {
            for (String path : texts.keySet()) {
                if (baseName(path).equalsIgnoreCase("SKILL.md") && depthOf(path) == minDepth) entries.add(path);
            }
        }
        if (entries.isEmpty()) {
            // 没有 SKILL.md：退化为「最浅的那个 md」
            String best = null;
            for (String path : texts.keySet()) {
                if (best == null || depthOf(path) < depthOf(best)
                        || (depthOf(path) == depthOf(best) && path.length() < best.length())) best = path;
            }
            if (best != null) entries.add(best);
            cLog("  未发现 SKILL.md，按最浅文档兜底：" + best);
        }
        if (entries.isEmpty()) return 0;
        cLog("  入口文件 " + entries.size() + " 个（层级 " + minDepth + "），其余同包文档按附件并入");

        // 资产归属：按最长入口前缀分组；落在所有入口之外的（如根目录的共享脚本）也给出去，标 _root/
        List<String> entryDirs = new ArrayList<>();
        for (String entry : entries) entryDirs.add(entry.contains("/") ? entry.substring(0, entry.lastIndexOf('/') + 1) : "");
        Map<String, List<String>> owned = new java.util.LinkedHashMap<>();
        for (String entry : entries) owned.put(entry, new ArrayList<String>());
        List<String> leftovers = new ArrayList<>();
        for (String path : assets.keySet()) {
            String matched = null;
            int best = -1;
            for (String entry : entries) {
                String d = entry.contains("/") ? entry.substring(0, entry.lastIndexOf('/') + 1) : "";
                if (!d.isEmpty() && path.startsWith(d) && d.length() > best) { best = d.length(); matched = entry; }
            }
            if (matched != null) owned.get(matched).add(path);
            else if (entries.size() == 1 && true) owned.get(entries.get(0)).add(path);
            else leftovers.add(path);
        }
        if (!leftovers.isEmpty()) {
            List<String> first = owned.get(entries.get(0));
            for (String pth : leftovers) first.add(pth);
            cLog("  " + leftovers.size() + " 个顶层附属文件归到第一个技能（保留 _root/ 路径）");
        }

        int done = 0;
        for (String entry : entries) {
            if (done >= 12) break;
            String dir = entry.contains("/") ? entry.substring(0, entry.lastIndexOf('/') + 1) : "";
            String name = importOneEntry(entry, dir, texts, assets, owned.get(entry), fallbackName);
            if (name != null) done++;
        }
        return done;
    }

    /** 处理一个入口：正文 + 子模块 + 参考文档 + 参数文件落盘，返回技能名 */
    private String importOneEntry(String entry, String dir, Map<String, String> texts,
                                  Map<String, byte[]> assets, List<String> myAssets, String fallbackName) {
        cLog("  ─ 入口 " + entry);
        String[] meta = new String[2];
        String body = stripFrontMatter(texts.get(entry), meta);
        String name = pickName(meta[0], body, dir, fallbackName);
        name = sanitizeName(name);

        StringBuilder sb = new StringBuilder();
        if (meta[1] != null && !meta[1].trim().isEmpty()) sb.append("【用途】").append(meta[1].trim()).append("\n\n");
        String mainBody = body.trim();
        sb.append(mainBody);
        int mainLen = mainBody.length();

        // 分拣同包文档：子模块（更深的 SKILL.md）优先，其后普通参考文档
        List<String> subMods = new ArrayList<>();
        List<String> refs = new ArrayList<>();
        for (String path : texts.keySet()) {
            if (path.equals(entry)) continue;
            if (!dir.isEmpty() && !path.startsWith(dir)) continue;
            if (dir.isEmpty() && path.contains("/")) continue;   // 合集包里别串到别的技能
            if (baseName(path).equalsIgnoreCase("SKILL.md")) subMods.add(path);
            else refs.add(path);
        }

        int subCount = 0;
        for (String path : subMods) {
            if (sb.length() > 48000) break;
            String[] m2 = new String[2];
            String b2 = stripFrontMatter(texts.get(path), m2).trim();
            if (b2.isEmpty()) continue;
            String rel = path.substring(dir.length());
            String tag = m2[0] != null && !m2[0].trim().isEmpty() ? m2[0].trim() : moduleName(rel);
            sb.append("\n\n### 子模块：").append(tag).append("（").append(rel).append("）\n");
            sb.append(b2);
            subCount++;
        }
        // 参考文档体量大：只列索引（文件名 + 首行标题），全文留在磁盘上，避免把规则正文挤掉
        int refCount = 0;
        if (!refs.isEmpty()) {
            sb.append("\n\n### 参考文档索引（共 ").append(refs.size()).append(" 份，按需查阅）\n");
            for (String path : refs) {
                String[] m2 = new String[2];
                String b2 = stripFrontMatter(texts.get(path), m2).trim();
                if (b2.isEmpty()) continue;
                String rel = path.substring(dir.length());
                String firstLine = "";
                for (String ln : b2.split("\n")) {
                    String t2 = ln.trim();
                    if (t2.isEmpty() || t2.startsWith("---")) continue;
                    firstLine = t2.replaceAll("^#+\\s*", "");
                    break;
                }
                if (firstLine.length() > 40) firstLine = firstLine.substring(0, 40);
                sb.append("- ").append(rel);
                if (!firstLine.isEmpty()) sb.append("：").append(firstLine);
                sb.append("\n");
                refCount++;
                if (refCount >= 200) break;
            }
        }
        if (sb.length() > 60000) sb.setLength(60000);

        // 参数文件落盘（脚本无法在此环境执行，但原样留存，供查看与导出）
        int files = 0;
        long assetBytes = 0;
        java.util.List<String> assetNames = new ArrayList<>();
        for (String path : myAssets) {
            byte[] bytes = assets.get(path);
            if (bytes == null) continue;
            String rel = (!dir.isEmpty() && path.startsWith(dir)) ? path.substring(dir.length()) : "_root/" + path;
            if (writeAsset(name, rel, bytes)) {
                files++;
                assetBytes += bytes.length;
                if (assetNames.size() < 24) assetNames.add(rel);
            }
        }
        if (files > 0) {
            sb.append("\n\n### 随包文件（").append(files).append(" 个，已落盘，本客户端不含运行时，需外部环境执行）\n");
            for (String a : assetNames) sb.append("- ").append(a).append("\n");
            if (files > assetNames.size()) sb.append("- …另有 ").append(files - assetNames.size()).append(" 个\n");
        }

        cLog("    名称「" + name + "」");
        cLog("    正文 " + mainLen + " 字 · 子模块 " + subCount + " 个 · 参考索引 " + refCount + " 份");
        cLog("    文件 " + files + " 个已落盘（" + humanSize(assetBytes) + "）→ files/skills/" + name);
        writeManifest(name, myAssets, assets, dir);
        cLog("    合计 " + sb.length() + " 字" + (sb.length() >= 60000 ? "（已达单技能 60000 字上限）" : ""));
        addOne(name, sb.toString(), files);
        return name;
    }

    private String baseName(String path) {
        return path.substring(path.lastIndexOf('/') + 1);
    }

    /** 子模块名：取路径里 SKILL.md 所在目录名 */
    private String moduleName(String rel) {
        String p = rel;
        if (p.endsWith("SKILL.md")) p = p.substring(0, p.length() - 8);
        while (p.endsWith("/")) p = p.substring(0, p.length() - 1);
        int slash = p.lastIndexOf('/');
        if (slash >= 0) p = p.substring(slash + 1);
        return p.isEmpty() ? "模块" : p;
    }

    private String pickName(String fmName, String body, String dir, String fallback) {
        String name = fmName == null ? "" : fmName.trim();
        if (name.isEmpty()) {
            String[] lines = body.split("\n");
            for (int i = 0; i < lines.length && i < 8; i++) {
                String ln = lines[i].trim();
                if (ln.startsWith("## ") || ln.startsWith("# ")) {
                    name = ln.replaceAll("^#+\\s*", "").trim();
                    // 只取标题里的主体，去掉括注
                    int br = name.indexOf("（");
                    if (br > 2) name = name.substring(0, br).trim();
                    break;
                }
            }
        }
        if (name.isEmpty() && !dir.isEmpty()) {
            String d = dir.substring(0, dir.length() - 1);
            int slash = d.lastIndexOf('/');
            name = slash >= 0 ? d.substring(slash + 1) : d;
        }
        return name.isEmpty() ? fallback : name;
    }

    private String sanitizeName(String name) {
        String n = name == null ? "" : name.replaceAll("[\\\\/:*?\"<>|\\s]", "").trim();
        if (n.length() > 20) n = n.substring(0, 20);
        return n.isEmpty() ? "Skill" : n;
    }

    /** 长按查看：字数、随包文件清单、正文首尾预览 */
    private void showSkillDetail(SkillLibrary.Imported im) {
        final StringBuilder clip = new StringBuilder();
        clip.append(im.name).append(" · ").append(im.content.length()).append(" 字 · 文件 ")
            .append(im.files).append(" 个\n");

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14), dp(10), dp(14), dp(6));

        java.io.File base = new java.io.File(getFilesDir(), "skills/" + im.name);
        List<String> paths = new ArrayList<>();
        collectFiles(base, "", paths);
        long totalBytes = 0;
        for (String p2 : paths) totalBytes += new java.io.File(base, p2).length();

        if (!paths.isEmpty()) {
            TextView th = new TextView(this);
            th.setText("随包文件 " + paths.size() + " 个 · " + humanSize(totalBytes) + "（点开可看内容）");
            th.setTextSize(sz(11.5f));
            th.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            th.setTextColor(TEXT);
            box.addView(th);

            for (final String p2 : paths) {
                java.io.File f = new java.io.File(base, p2);
                final boolean py = p2.toLowerCase().endsWith(".py");
                TextView row = new TextView(this);
                row.setText((py ? "▶ " : "· ") + p2 + "   " + humanSize(f.length()));
                row.setTextSize(sz(10.5f));
                row.setTextColor(py ? 0xFF188A5A : ACCENT);
                row.setPadding(dp(2), dp(5), dp(2), dp(5));
                row.setMaxLines(2);
                if (py) {
                    row.setOnClickListener(v -> runScriptDialog(f));
                    row.setOnLongClickListener(v -> { previewFile(f); return true; });
                } else {
                    row.setOnClickListener(v -> previewFile(f));
                }
                box.addView(row);
                clip.append(p2).append("\t").append(f.length()).append("\n");
            }
            TextView tip = new TextView(this);
            tip.setText("带 ▶ 的是 Python 脚本，点一下就能用内置解释器跑；其余文件只做留存与预览。");
            tip.setTextSize(sz(10));
            tip.setTextColor(SUB);
            tip.setPadding(dp(2), dp(6), dp(2), dp(8));
            box.addView(tip);
        }

        TextView bh = new TextView(this);
        bh.setText("正文首尾预览");
        bh.setTextSize(sz(11.5f));
        bh.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        bh.setTextColor(TEXT);
        bh.setPadding(0, dp(6), 0, dp(4));
        box.addView(bh);

        String c = im.content;
        StringBuilder pv = new StringBuilder();
        pv.append(c.length() > 600 ? c.substring(0, 600) + "…" : c);
        if (c.length() > 1000) pv.append("\n\n【结尾】\n…").append(c.substring(c.length() - 400));
        TextView body = new TextView(this);
        body.setText(pv.toString());
        body.setTextSize(sz(11));
        body.setTextColor(SUB);
        body.setTextIsSelectable(true);
        box.addView(body);

        ScrollView sv = new ScrollView(this);
        sv.addView(box);
        final java.io.File baseDir = base;
        final List<String> pyPaths = new ArrayList<>();
        for (String p3 : paths) if (p3.toLowerCase().endsWith(".py")) pyPaths.add(p3);
        new AlertDialog.Builder(this)
                .setTitle(im.name)
                .setView(sv)
                .setNeutralButton("自检", (d, w) -> selfCheck(baseDir, pyPaths, im.content))
                .setPositiveButton("复制清单", (d, w) -> {
                    ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("skill-files", clip.toString()));
                    Toast.makeText(this, "清单已复制", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("关闭", null)
                .show();
    }

    private static final java.util.Set<String> STDLIB = new java.util.HashSet<>(java.util.Arrays.asList(
            "sys", "os", "re", "json", "argparse", "pathlib", "tempfile", "csv", "unicodedata", "statistics",
            "shutil", "hashlib", "datetime", "subprocess", "math", "io", "codecs", "typing", "collections",
            "dataclasses", "textwrap", "random", "time", "itertools", "functools", "string", "glob", "platform",
            "traceback", "copy", "enum", "zipfile", "urllib", "base64", "struct", "binascii", "difflib",
            "decimal", "fractions", "operator", "pickle", "pprint", "stat", "uuid", "warnings", "weakref",
            "contextlib", "inspect", "types", "abc", "heapq", "bisect", "array", "queue", "threading",
            "socket", "http", "email", "html", "xml", "sqlite3", "getopt", "optparse", "unittest", "doctest",
            "logging", "errno", "signal", "select", "ssl", "gzip", "bz2", "lzma", "tarfile", "fnmatch",
            "calendar", "zoneinfo", "locale", "numbers", "secrets", "concurrent", "asyncio", "atexit",
            "configparser", "ctypes", "filecmp", "fileinput", "getpass", "graphlib", "hmac", "keyword",
            "linecache", "mimetypes", "multiprocessing", "netrc", "pdb", "pkgutil", "pstats", "py_compile",
            "pydoc", "rlcompleter", "runpy", "sched", "shelve", "shlex", "site", "smtplib", "sndhdr",
            "statistics", "stringprep", "symbol", "symtable", "tabnanny", "this", "token", "tokenize",
            "trace", "tracemalloc", "tty", "turtle", "types", "unittest", "venv", "wave", "webbrowser",
            "__future__"));

    /** 自检：运行时 / 文件完整 / 依赖 / 语法试跑 / 真实调用 / 注入与自动化，一次全查 */
    private void selfCheck(final java.io.File base, final List<String> pyPaths, final String content) {
        final StringBuilder buf = new StringBuilder();
        buf.append("技能 ").append(base.getName()).append(" · 脚本 ").append(pyPaths.size()).append(" 个\n");
        final TextView tv = new TextView(this);
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setTextSize(sz(9.5f));
        tv.setTextColor(TEXT);
        tv.setTextIsSelectable(true);
        tv.setPadding(dp(12), dp(8), dp(12), dp(8));
        tv.setText(buf.toString());
        final ScrollView sv2 = new ScrollView(this);
        sv2.addView(tv);
        final AlertDialog d2 = new AlertDialog.Builder(this)
                .setTitle("技能自检")
                .setView(sv2)
                .setPositiveButton("复制", (d, w) -> {
                    ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("skill-selfcheck", buf.toString()));
                    Toast.makeText(this, "已复制", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("关闭", null)
                .create();
        d2.show();

        new Thread(() -> {
            int failN = 0, warnN = 0;
            java.util.List<String> pySrc = new ArrayList<>();
            java.util.Map<String, String> pyText = new java.util.LinkedHashMap<>();
            for (String rel : pyPaths) {
                java.io.File f = new java.io.File(base, rel);
                String t = readText(f);
                pyText.put(rel, t == null ? "" : t);
            }

            // 1 运行时
            buf.append("\n【1/7 运行时】\n");
            java.io.File probe = new java.io.File(getCacheDir(), "selfcheck_env.py");
            writeText(probe, "import sys, os, re, json, argparse, pathlib, tempfile, csv, unicodedata, statistics, shutil, hashlib, datetime, subprocess, math, io, codecs, typing\nprint(sys.version.split()[0])\n");
            PythonBridge.Result pr = PythonBridge.runScript(this, probe, "[]");
            if (!pr.ok) {
                buf.append("  ✗ 解释器启动失败：").append(pr.msg).append("\n");
                failN++;
            } else if (pr.code == 0) {
                buf.append("  ✓ Python ").append(pr.out.trim()).append("（arm64 内嵌）\n");
                buf.append("  ✓ 常用标准库 19 个可导入\n");
            } else {
                buf.append("  ✗ 标准库探针失败：").append(firstErr(pr.err)).append("\n");
                failN++;
            }
            post2(tv, buf, d2);

            // 2 技能文件
            buf.append("\n【2/7 技能文件】\n");
            java.io.File md = new java.io.File(base, "SKILL.md");
            if (md.exists() && md.length() > 200) {
                buf.append("  ✓ 入口 SKILL.md 在（").append(humanSize(md.length())).append("）\n");
            } else {
                buf.append("  ✗ 入口 SKILL.md 缺失或过小\n");
                failN++;
            }
            int subCount = 0;
            List<String> all = new ArrayList<>();
            collectFiles(base, "", all);
            for (String r : all) if (r.endsWith("SKILL.md") && r.contains("/")) subCount++;
            buf.append("  ").append(subCount > 0 ? "✓" : "·").append(" 子模块 SKILL.md ")
               .append(subCount).append(" 个\n");
            java.io.File listFile = new java.io.File(base, "_files.txt");
            int listed = 0;
            if (listFile.exists()) {
                for (String ln : readText(listFile).split("\n")) if (!ln.trim().isEmpty()) listed++;
            }
            int real = 0;
            for (String r : all) if (!r.equals("_files.txt")) real++;
            if (listed == 0) {
                buf.append("  · 没有 _files.txt 清单（老版本导入的包，不影响运行）\n");
            } else if (listed == real) {
                buf.append("  ✓ 文件清单一致：").append(real).append(" 个\n");
            } else {
                buf.append("  ! 文件清单 ").append(listed).append(" 与实际 ").append(real).append(" 不一致\n");
                warnN++;
            }
            // 参考索引与实际文件对账
            int idxN = 0, idxMiss = 0;
            StringBuilder miss = new StringBuilder();
            for (String ln : content.split("\n")) {
                String t = ln.trim();
                if (!t.startsWith("- ") || !t.contains("：")) continue;
                String rel = t.substring(2, t.indexOf("：")).trim();
                // 只认「看起来像文件路径」的索引行，避免把正文里的普通项目符号当成文件
                if (!rel.matches("[^\\s`*()（）]+\\.(md|mdx|txt|json|ya?ml|py|sh|js)")) continue;
                idxN++;
                if (!new java.io.File(base, rel).exists()) {
                    idxMiss++;
                    if (idxMiss <= 5) miss.append(rel).append(" ");
                }
            }
            if (idxN > 0) {
                if (idxMiss == 0) buf.append("  ✓ 参考索引 ").append(idxN).append(" 份，磁盘全在\n");
                else {
                    buf.append("  ✗ 参考索引 ").append(idxN).append(" 份，缺 ").append(idxMiss).append("：")
                       .append(miss).append("\n");
                    failN++;
                }
            }
            buf.append("  · 正文 ").append(content.length()).append(" 字（含索引行）\n");
            post2(tv, buf, d2);

            // 3 脚本文件
            buf.append("\n【3/7 脚本文件】\n");
            if (pyPaths.isEmpty()) {
                buf.append("  · 这个技能不带 Python 脚本\n");
            } else {
                int bad3 = 0;
                for (String rel : pyPaths) if (pyText.get(rel).trim().isEmpty()) bad3++;
                if (bad3 == 0) buf.append("  ✓ ").append(pyPaths.size()).append(" 个 .py 均可读\n");
                else {
                    buf.append("  ✗ ").append(bad3).append(" 个 .py 读不出内容\n");
                    failN++;
                }
            }
            post2(tv, buf, d2);

            // 4 依赖扫描
            buf.append("\n【4/7 依赖扫描】\n");
            java.util.Set<String> ext = new java.util.LinkedHashSet<>();
            java.util.Set<String> localMods = new java.util.HashSet<>();
            for (String r : all) {
                String nm = new java.io.File(r).getName();
                if (nm.endsWith(".py")) localMods.add(nm.substring(0, nm.length() - 3));
                int sl = r.lastIndexOf('/');
                if (sl > 0) localMods.add(r.substring(0, sl).replace('/', '.'));
            }
            for (String rel : pyPaths) {
                for (String ln : pyText.get(rel).split("\n")) {
                    String t = ln.trim();
                    String mod = null;
                    if (t.startsWith("import ")) {
                        String rest = t.substring(7).trim();
                        mod = rest.split("[\\s,.]+")[0];
                    } else if (t.startsWith("from ")) {
                        String rest = t.substring(5).trim();
                        if (rest.startsWith(".")) continue;
                        mod = rest.split("[\\s.]+")[0];
                    }
                    if (mod == null || mod.isEmpty()) continue;
                    if (STDLIB.contains(mod) || localMods.contains(mod)) continue;
                    ext.add(mod);
                }
            }
            if (ext.isEmpty()) {
                buf.append("  ✓ 只用到标准库或包内模块，手机端可直接跑\n");
            } else {
                buf.append("  ✗ 用到非标准库：").append(android.text.TextUtils.join("、", ext)).append("\n");
                buf.append("     手机端没有 pip，这些脚本会 ModuleNotFoundError\n");
                failN++;
            }
            post2(tv, buf, d2);

            // 5 语法 + 帮助试跑
            buf.append("\n【5/7 帮助试跑】\n");
            int ok5 = 0, bad5 = 0;
            for (String rel : pyPaths) {
                java.io.File f = new java.io.File(base, rel);
                PythonBridge.Result r = PythonBridge.runScript(this, f, "[\"--help\"]");
                if (!r.ok) {
                    buf.append("  ✗ ").append(f.getName()).append("：解释器失败 ").append(r.msg).append("\n");
                    bad5++;
                } else if (r.code == 0) {
                    ok5++;
                } else {
                    buf.append("  ✗ ").append(f.getName()).append("：").append(firstErr(r.err)).append("\n");
                    bad5++;
                }
                post2(tv, buf, d2);
            }
            if (!pyPaths.isEmpty()) {
                buf.append("  ").append(bad5 == 0 ? "✓" : "✗").append(" ").append(ok5).append(" 通过 / ")
                   .append(bad5).append(" 失败（共 ").append(pyPaths.size()).append("）\n");
                failN += bad5 > 0 ? 1 : 0;
            }
            post2(tv, buf, d2);

            // 6 真实调用
            buf.append("\n【6/7 真实调用】\n");
            java.io.File sample = new java.io.File(getCacheDir(), "selfcheck_sample.txt");
            writeText(sample, "第一章 雨夜\n\n他推开门，屋里没有人，桌上落了一层薄灰。\n");
            int ran = 0;
            for (String rel : pyPaths) {
                java.io.File f = new java.io.File(base, rel);
                String src2 = pyText.get(rel);
                String pos = posName(src2);
                boolean needFlag = src2.contains("required=True");
                if (pos == null) continue;
                if (needFlag) {
                    buf.append("  · ").append(f.getName()).append("：还要必填 flag，未试跑\n");
                    continue;
                }
                PythonBridge.Result r = PythonBridge.runScript(this, f, "[\"" + sample.getAbsolutePath() + "\"]",
                        "{\"SKILL_TEXT_FILE\":\"" + sample.getAbsolutePath() + "\"}");
                ran++;
                if (r.ok && r.code == 0 && !r.out.trim().isEmpty()) {
                    buf.append("  ✓ ").append(f.getName()).append(" 吃正文跑通（输出 ")
                       .append(r.out.trim().length()).append(" 字）\n");
                } else {
                    buf.append("  ✗ ").append(f.getName()).append(" 跑失败：")
                       .append(r.ok ? firstErr(r.err) : r.msg).append("\n");
                    failN++;
                }
                post2(tv, buf, d2);
            }
            if (ran == 0) buf.append("  · 没有能自动带正文试跑的脚本\n");
            post2(tv, buf, d2);

            // 7 注入 + 自动化
            buf.append("\n【7/7 注入与自动化】\n");
            boolean on = false;
            for (SkillLibrary.Imported im : SkillLibrary.imported()) {
                if (im.name.equals(base.getName())) on = im.on;
            }
            String ov;
            try {
                ov = SkillLibrary.overlayFor("");
            } catch (Throwable t) {
                ov = "";
            }
            boolean injected = ov.contains("【全局规则·" + base.getName() + "】");
            if (!on) {
                buf.append("  ✗ 技能处于关闭状态，规则不会进 AI 请求\n");
                failN++;
            } else if (!injected) {
                buf.append("  ✗ 已启用但没拼进规则（可能被总预算截断，停用其他 Skill 试试）\n");
                failN++;
            } else {
                buf.append("  ✓ 已启用且拼进规则：系统提示合计 ").append(ov.length()).append(" 字\n");
                if (ov.contains("规则总长超限")) {
                    buf.append("  ! 总预算 1.6 万字已满，后面的规则被截断\n");
                    warnN++;
                }
            }
            int autoN = 0;
            StringBuilder roles = new StringBuilder();
            for (String rel : pyPaths) {
                String role = SkillPipeline.role(this, base.getName(), rel);
                if ("auto".equals(role)) {
                    autoN++;
                    if (roles.length() < 40) roles.append(new java.io.File(rel).getName()).append(" ");
                }
            }
            buf.append("  ").append(autoN > 0 ? "✓" : "·").append(" 自动质检脚本 ").append(autoN).append(" 个");
            if (autoN > 0) buf.append("：").append(roles.toString().trim());
            buf.append("\n");
            buf.append("  · 自动化总开关：").append(SkillPipeline.enabled(this) ? "开" : "关").append("\n");
            if (!SkillPipeline.enabled(this) && autoN > 0) warnN++;

            buf.append("\n结论：");
            if (failN == 0 && warnN == 0) buf.append("全部通过，可以直接用");
            else if (failN == 0) buf.append("可用，但 ").append(warnN).append(" 项提示需要留意");
            else buf.append(failN).append(" 项失败，按上面 ✗ 逐条处理");
            buf.append("\n");
            post2(tv, buf, d2);
        }).start();
    }

    /** 取脚本第一个位置参数名（不带 - 前缀），与自动质检同一套规则 */
    private static String posName(String src) {
        if (src == null) return null;
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("add_argument\\(\\s*[\"']([A-Za-z_][A-Za-z0-9_]*)[\"']").matcher(src);
        return m.find() ? m.group(1) : null;
    }

    private static String firstErr(String err) {
        if (err == null) return "";
        for (String ln : err.split("\n")) {
            String t = ln.trim();
            if (t.isEmpty() || t.startsWith("File \"") || t.equals("^") || t.startsWith("usage:")) continue;
            return t;
        }
        return "";
    }

    private static String readText(java.io.File f) {
        try {
            byte[] b = new byte[(int) Math.min(f.length(), 2 * 1024 * 1024)];
            java.io.FileInputStream fis = new java.io.FileInputStream(f);
            int read = 0;
            while (read < b.length) {
                int n = fis.read(b, read, b.length - read);
                if (n < 0) break;
                read += n;
            }
            fis.close();
            return new String(b, 0, read, "UTF-8");
        } catch (Exception e) {
            return "";
        }
    }

    private static void writeText(java.io.File f, String s) {
        try {
            java.io.FileOutputStream fos = new java.io.FileOutputStream(f);
            fos.write(s.getBytes("UTF-8"));
            fos.close();
        } catch (Exception ignore) {
        }
    }

    private void post2(final TextView tv, final StringBuilder buf, final AlertDialog d) {
        final String txt = buf.toString();
        runOnUiThread(() -> {
            if (tv != null) tv.setText(txt);
            if (d != null && d.isShowing() && tv != null && tv.getParent() != null) {
                ((ScrollView) tv.getParent()).fullScroll(View.FOCUS_DOWN);
            }
        });
    }

    /** 运行 Python 脚本：参数可填，输出实时打到控制台样式面板 */
    /** 从脚本源码里读 argparse 定义，生成对应的输入项 */
    private static class PyArg {
        String flag = "";
        String help = "";
        String def = "";
        boolean required = false;
        boolean flagOnly = false;
        boolean positional = false;
    }

    private List<PyArg> parseArgSpecs(String src) {
        List<PyArg> out = new ArrayList<>();
        try {
            java.util.regex.Pattern p = java.util.regex.Pattern.compile(
                    "add_argument\\(\\s*[\"'](--?[A-Za-z0-9_\\-]+)[\"']([\\s\\S]{0,400}?)\\)");
            java.util.regex.Matcher m = p.matcher(src);
            while (m.find() && out.size() < 24) {
                PyArg a = new PyArg();
                a.flag = m.group(1);
                String body = m.group(2);
                a.required = body.contains("required=True");
                a.flagOnly = body.contains("store_true");
                java.util.regex.Matcher hm = java.util.regex.Pattern
                        .compile("help\\s*=\\s*[\"']([^\"']{0,140})").matcher(body);
                if (hm.find()) a.help = hm.group(1);
                java.util.regex.Matcher dm = java.util.regex.Pattern
                        .compile("default\\s*=\\s*[\"']([^\"']{0,80})").matcher(body);
                if (dm.find()) a.def = dm.group(1);
                out.add(a);
            }
            // 位置参数（不带 - 前缀），如 gate_check.py 的 file
            java.util.regex.Matcher pm = java.util.regex.Pattern.compile(
                    "add_argument\\(\\s*[\"']([A-Za-z_][A-Za-z0-9_]*)[\"']([\\s\\S]{0,300}?)\\)")
                    .matcher(src);
            int pos = 0;
            List<PyArg> posList = new ArrayList<>();
            while (pm.find() && posList.size() < 6) {
                PyArg a = new PyArg();
                a.positional = true;
                a.flag = pm.group(1);
                String body = pm.group(2);
                a.help = body.contains("nargs") ? "可选" : "必填";
                a.required = !body.contains("nargs") && !body.contains("default=");
                posList.add(a);
                pos++;
            }
            if (!posList.isEmpty()) out.addAll(0, posList);
        } catch (Exception ignore) {
        }
        return out;
    }

    /** 单次自动化运行详情 */
    private void showRunDetail(SkillPipeline.Run r) {
        StringBuilder sb = new StringBuilder();
        sb.append("技能：").append(r.skill).append("\n");
        sb.append("脚本：").append(r.script).append("\n");
        if (r.skipped) {
            sb.append("状态：跳过\n原因：").append(r.skipReason).append("\n");
        } else {
            sb.append("退出码：").append(r.code).append(" · 耗时 ").append(r.ms).append(" ms\n");
            if (!r.out.trim().isEmpty()) sb.append("\n【stdout】\n").append(r.out);
            if (!r.err.trim().isEmpty()) sb.append("\n【stderr】\n").append(r.err);
        }
        TextView tv = new TextView(this);
        tv.setText(sb.toString());
        tv.setTextSize(sz(10.5f));
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setTextIsSelectable(true);
        tv.setPadding(dp(14), dp(10), dp(14), dp(6));
        ScrollView sv = new ScrollView(this);
        sv.addView(tv);
        new AlertDialog.Builder(this)
                .setTitle("运行详情")
                .setView(sv)
                .setPositiveButton("复制", (d, w) -> {
                    ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("skill-run", sb.toString()));
                    Toast.makeText(this, "已复制", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("关闭", null)
                .show();
    }

    /** 运行 Python 脚本：按 argparse 自动生成参数输入，输出打到控制台样式面板 */
    private void runScriptDialog(final java.io.File script) {
        String src = "";
        try {
            if (script.length() < 400000) {
                byte[] b = new byte[(int) script.length()];
                java.io.FileInputStream fis = new java.io.FileInputStream(script);
                int read = 0;
                while (read < b.length) {
                    int n = fis.read(b, read, b.length - read);
                    if (n < 0) break;
                    read += n;
                }
                fis.close();
                src = decodeText(b);
                if (src == null) src = "";
            }
        } catch (Exception ignore) {
        }
        final List<PyArg> specs = parseArgSpecs(src);

        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(14), dp(8), dp(14), dp(4));

        TextView head = new TextView(this);
        head.setText(script.getName() + (specs.isEmpty()
                ? "\n没读到参数定义，下面自由填写"
                : "\n按脚本里的参数定义自动生成，必填项在前；‹位置参数› 会排在命令最前面"));
        head.setTextSize(sz(10.5f));
        head.setTextColor(SUB);
        wrap.addView(head);

        // 参数输入区
        final List<EditText> inputs = new ArrayList<>();
        final List<android.widget.CheckBox> checks = new ArrayList<>();
        final List<PyArg> bound = new ArrayList<>();
        ScrollView formScroll = new ScrollView(this);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        formScroll.addView(form);
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(-1, dp(150));
        flp.topMargin = dp(6);
        wrap.addView(formScroll, flp);

        String saved = getSharedPreferences("py_run", MODE_PRIVATE)
                .getString(script.getAbsolutePath(), "");

        // 必填在前
        List<PyArg> ordered = new ArrayList<>();
        for (PyArg a : specs) if (a.positional) ordered.add(a);
        for (PyArg a : specs) if (a.required && !a.positional) ordered.add(a);
        for (PyArg a : specs) if (!a.required && !a.positional) ordered.add(a);

        for (PyArg a : ordered) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
            rlp.bottomMargin = dp(6);
            form.addView(row, rlp);

            TextView lab = new TextView(this);
            String label = a.positional ? ("‹位置参数› " + a.flag) : a.flag;
            lab.setText(label + (a.required ? "（必填）" : (a.positional ? "（可选）" : ""))
                    + (a.help.isEmpty() ? "" : " · " + a.help));
            lab.setTextSize(sz(10.5f));
            lab.setTextColor(a.required ? 0xFFC0392B : SUB);
            row.addView(lab);

            if (a.flagOnly) {
                android.widget.CheckBox cb = new android.widget.CheckBox(this);
                cb.setText("启用");
                cb.setTextSize(sz(11));
                cb.setTextColor(TEXT);
                row.addView(cb);
                checks.add(cb);
                bound.add(a);
                inputs.add(null);
            } else {
                EditText et = new EditText(this);
                et.setHint(a.def.isEmpty() ? "填写值" : "默认 " + a.def);
                et.setTextSize(sz(11.5f));
                et.setSingleLine(true);
                row.addView(et);
                inputs.add(et);
                checks.add(null);
                bound.add(a);
            }
        }

        // 路径类参数一键填：脚本常要 --root / --source / --output，手打路径最容易出错
        List<Integer> pathIdx = new ArrayList<>();
        for (int i = 0; i < bound.size(); i++) {
            PyArg a = bound.get(i);
            if (a.flagOnly || a.positional) continue;
            String n = a.flag.toLowerCase();
            if (n.contains("root") || n.contains("source") || n.contains("output")
                    || n.contains("dir") || n.contains("path") || n.contains("file") || n.contains("out")) {
                pathIdx.add(i);
            }
        }
        if (!pathIdx.isEmpty()) {
            TextView qTip = new TextView(this);
            qTip.setText("路径可一键填（只填空白项）");
            qTip.setTextSize(sz(10));
            qTip.setTextColor(SUB);
            qTip.setPadding(0, dp(4), 0, dp(2));
            form.addView(qTip);

            LinearLayout qRow = new LinearLayout(this);
            qRow.setOrientation(LinearLayout.HORIZONTAL);
            form.addView(qRow);
            String[][] quick = new String[][]{
                    {"拆文库", "deconstruct"},
                    {"导出目录", "exports"},
                    {"上次正文", "lasttext"},
                    {"样本文本", "sample"}};
            for (int qi = 0; qi < quick.length; qi++) {
                final String kind = quick[qi][1];
                Button qb = new Button(this);
                qb.setAllCaps(false);
                qb.setText(quick[qi][0]);
                qb.setTextSize(sz(10));
                qb.setTextColor(ACCENT);
                qb.setBackground(rounded(CARD, Theme.R_MD, LINE));
                qb.setStateListAnimator(null);
                LinearLayout.LayoutParams qlp = new LinearLayout.LayoutParams(0, dp(38), 1f);
                if (qi > 0) qlp.leftMargin = dp(6);
                qRow.addView(qb, qlp);
                qb.setOnClickListener(v -> {
                    String path = quickPath(kind);
                    if (path == null || path.isEmpty()) {
                        Toast.makeText(this, "这个目录还没生成", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    int filled = 0;
                    for (int idx : pathIdx) {
                        EditText et2 = inputs.get(idx);
                        if (et2 != null && et2.getText().toString().trim().isEmpty()) {
                            et2.setText(path);
                            filled++;
                        }
                    }
                    Toast.makeText(this, filled > 0 ? "已填 " + filled + " 项" : "没有空白项可填",
                            Toast.LENGTH_SHORT).show();
                });
            }
        }

        final TextView preview = new TextView(this);
        preview.setTypeface(Typeface.MONOSPACE);
        preview.setTextSize(sz(9.5f));
        preview.setTextColor(SUB);
        preview.setPadding(0, dp(6), 0, 0);
        form.addView(preview);

        TextView exLab = new TextView(this);
        exLab.setText("其他参数（可留空，整段附加在后面）");
        exLab.setTextSize(sz(10.5f));
        exLab.setTextColor(SUB);
        exLab.setPadding(0, dp(4), 0, 0);
        form.addView(exLab);

        final EditText extra = new EditText(this);
        extra.setHint("如 --rebuild --fold-prologue");
        extra.setTextSize(sz(11.5f));
        extra.setSingleLine(true);
        if (!saved.isEmpty() && specs.isEmpty()) extra.setText(saved);
        form.addView(extra);

        // 输入即预览：跑之前就能看出命令对不对
        final Runnable refreshPreview = () -> {
            CmdBuild cb2 = buildArgs(script.getName(), bound, inputs, checks,
                    extra.getText() == null ? "" : extra.getText().toString().trim());
            String line = cb2.cmd;
            if (line.length() > 150) line = line.substring(0, 150) + "…";
            if (!cb2.missing.isEmpty()) line += "\n缺：" + android.text.TextUtils.join("、", cb2.missing);
            if (!cb2.bad.isEmpty()) line += "\n有问题的值：" + android.text.TextUtils.join("、", cb2.bad);
            preview.setText(line);
            preview.setTextColor(cb2.bad.isEmpty() && cb2.missing.isEmpty() ? SUB : 0xFFC0392B);
        };
        for (int i = 0; i < bound.size(); i++) {
            final int ii = i;
            EditText et3 = inputs.get(i);
            if (et3 != null) et3.addTextChangedListener(new android.text.TextWatcher() {
                public void beforeTextChanged(CharSequence s2, int a2, int b2, int c2) { }
                public void onTextChanged(CharSequence s2, int a2, int b2, int c2) { refreshPreview.run(); }
                public void afterTextChanged(android.text.Editable e2) { }
            });
            android.widget.CheckBox cb3 = checks.get(i);
            if (cb3 != null) cb3.setOnCheckedChangeListener((b2, c2) -> refreshPreview.run());
        }
        extra.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s2, int a2, int b2, int c2) { }
            public void onTextChanged(CharSequence s2, int a2, int b2, int c2) { refreshPreview.run(); }
            public void afterTextChanged(android.text.Editable e2) { }
        });
        refreshPreview.run();

        // 输出台
        final TextView log = new TextView(this);
        log.setTypeface(Typeface.MONOSPACE);
        log.setTextSize(sz(10));
        log.setTextColor(0xFFC8F7D4);
        log.setBackgroundColor(0xFF0E1411);
        log.setPadding(dp(10), dp(8), dp(10), dp(8));
        log.setTextIsSelectable(true);
        log.setText("待运行。首次启动解释器需要几秒。");
        final ScrollView logScroll = new ScrollView(this);
        logScroll.setBackgroundColor(0xFF0E1411);
        logScroll.addView(log);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, dp(230));
        slp.topMargin = dp(6);
        wrap.addView(logScroll, slp);

        LinearLayout btns = new LinearLayout(this);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, -2);
        blp.topMargin = dp(8);
        wrap.addView(btns, blp);

        final Button runBtn = new Button(this);
        runBtn.setAllCaps(false);
        runBtn.setText("运行");
        runBtn.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        runBtn.setTextColor(0xFFFFFFFF);
        runBtn.setBackground(Theme.grad(this, Theme.R_MD, 0));
        runBtn.setStateListAnimator(null);
        btns.addView(runBtn, new LinearLayout.LayoutParams(0, dp(Theme.H_BTN), 1f));

        Button helpBtn = new Button(this);
        helpBtn.setAllCaps(false);
        helpBtn.setText("--help");
        helpBtn.setTextSize(sz(11.5f));
        helpBtn.setTextColor(ACCENT);
        helpBtn.setBackground(rounded(CARD, Theme.R_MD, LINE));
        helpBtn.setStateListAnimator(null);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(0, dp(Theme.H_BTN), 0.6f);
        hlp.leftMargin = dp(8);
        btns.addView(helpBtn, hlp);

        Button copyBtn = new Button(this);
        copyBtn.setAllCaps(false);
        copyBtn.setText("复制");
        copyBtn.setTextSize(sz(11.5f));
        copyBtn.setTextColor(ACCENT);
        copyBtn.setBackground(rounded(CARD, Theme.R_MD, LINE));
        copyBtn.setStateListAnimator(null);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, dp(Theme.H_BTN), 0.5f);
        clp.leftMargin = dp(8);
        btns.addView(copyBtn, clp);

        final AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle("运行 Python 脚本")
                .setView(wrap)
                .setNegativeButton("关闭", null)
                .create();
        dlg.show();

        final StringBuilder buf = new StringBuilder();
        copyBtn.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("py-out", buf.toString()));
            Toast.makeText(this, "已复制", Toast.LENGTH_SHORT).show();
        });

        helpBtn.setOnClickListener(v -> {
            runBtn.setEnabled(false);
            helpBtn.setEnabled(false);
            buf.setLength(0);
            buf.append("$ python ").append(script.getName()).append(" --help\n");
            log.setText(buf.toString());
            new Thread(() -> {
                PythonBridge.Result r = PythonBridge.runScript(this, script, "[\"--help\"]");
                appendResult(buf, r);
                runOnUiThread(() -> {
                    log.setText(buf.toString());
                    logScroll.fullScroll(View.FOCUS_DOWN);
                    runBtn.setEnabled(true);
                    helpBtn.setEnabled(true);
                });
            }).start();
        });

        runBtn.setOnClickListener(v -> {
            CmdBuild cb = buildArgs(script.getName(), bound, inputs, checks,
                    extra.getText().toString().trim());
            if (!cb.bad.isEmpty()) {
                Toast.makeText(this, "这些参数的值填成了参数名或为空："
                        + android.text.TextUtils.join("、", cb.bad) + "，请填实际路径/值",
                        Toast.LENGTH_LONG).show();
                return;
            }
            if (!cb.missing.isEmpty()) {
                Toast.makeText(this, "还差必填参数：" + android.text.TextUtils.join("、", cb.missing),
                        Toast.LENGTH_LONG).show();
                return;
            }
            getSharedPreferences("py_run", MODE_PRIVATE).edit()
                    .putString(script.getAbsolutePath(), cb.args.trim()).apply();

            runBtn.setEnabled(false);
            runBtn.setText("运行中…");
            buf.setLength(0);
            buf.append(cb.cmd).append("\n");
            log.setText(buf.toString());
            final String argsJson = toArgsJson(cb.args.trim());
            new Thread(() -> {
                PythonBridge.Result r = PythonBridge.runScript(this, script, argsJson);
                appendResult(buf, r);
                runOnUiThread(() -> {
                    log.setText(buf.toString());
                    logScroll.fullScroll(View.FOCUS_DOWN);
                    runBtn.setEnabled(true);
                    runBtn.setText("再运行一次");
                });
            }).start();
        });
    }

    private static class CmdBuild {
        String cmd = "";
        String args = "";
        List<String> missing = new ArrayList<>();
        List<String> bad = new ArrayList<>();
    }

    /** 把表单拼成命令与参数串，同时挑出缺项和「值写成参数名」这类错 */
    private CmdBuild buildArgs(String scriptName, List<PyArg> bound, List<EditText> inputs,
                               List<android.widget.CheckBox> checks, String extraText) {
        CmdBuild r = new CmdBuild();
        StringBuilder cmd = new StringBuilder("$ python ").append(scriptName);
        StringBuilder argBuf = new StringBuilder();
        for (int i = 0; i < bound.size(); i++) {
            PyArg a = bound.get(i);
            if (a.positional) {
                EditText et = inputs.get(i);
                String v = et == null ? "" : et.getText().toString().trim();
                if (v.isEmpty()) {
                    if (a.required) r.missing.add(a.flag);
                    continue;
                }
                if (v.startsWith("-")) {
                    r.bad.add(a.flag);
                    continue;
                }
                cmd.append(" ").append(v);
                argBuf.append(" ").append(v);
            } else if (a.flagOnly) {
                android.widget.CheckBox cb = checks.get(i);
                if (cb != null && cb.isChecked()) {
                    cmd.append(" ").append(a.flag);
                    argBuf.append(" ").append(a.flag);
                }
            } else {
                EditText et = inputs.get(i);
                String val = et == null ? "" : et.getText().toString().trim();
                if (val.isEmpty()) val = a.def;
                if (val.isEmpty()) {
                    if (a.required) r.missing.add(a.flag);
                    continue;
                }
                if (val.startsWith("-")) {
                    r.bad.add(a.flag);
                    continue;
                }
                cmd.append(" ").append(a.flag).append(" ").append(val);
                argBuf.append(" ").append(a.flag).append(" ").append(val);
            }
        }
        if (!extraText.isEmpty()) {
            cmd.append(" ").append(extraText);
            argBuf.append(" ").append(extraText);
        }
        r.cmd = cmd.toString();
        r.args = argBuf.toString();
        return r;
    }

    /** 一键填路径用：拆文库 / 导出目录 / 上次正文 / 样本文本 */
    private String quickPath(String kind) {
        try {
            if ("deconstruct".equals(kind)) {
                java.io.File d = new java.io.File(getExternalFilesDir(null), "拆文库");
                if (!d.exists()) d.mkdirs();
                return d.getAbsolutePath();
            }
            if ("exports".equals(kind)) {
                java.io.File d = new java.io.File(getExternalFilesDir(null), "exports");
                if (!d.exists()) d.mkdirs();
                return d.getAbsolutePath();
            }
            if ("lasttext".equals(kind)) {
                java.io.File f = new java.io.File(getCacheDir(), "skill_auto/input.txt");
                return f.exists() ? f.getAbsolutePath() : "";
            }
            if ("sample".equals(kind)) {
                java.io.File f = new java.io.File(getCacheDir(), "selfcheck_sample.txt");
                if (!f.exists()) {
                    java.io.FileOutputStream fos = new java.io.FileOutputStream(f);
                    fos.write("第一章 雨夜\n\n他推开门，屋里没有人，桌上落了一层薄灰。\n".getBytes("UTF-8"));
                    fos.close();
                }
                return f.getAbsolutePath();
            }
        } catch (Exception ignore) {
        }
        return "";
    }

    /** "a b --c" → ["a","b","--c"] */
    private String toArgsJson(String line) {
        if (line == null || line.trim().isEmpty()) return "";
        StringBuilder sb = new StringBuilder("[");
        boolean first = true;
        for (String t : line.trim().split("\\s+")) {
            if (t.isEmpty()) continue;
            if (!first) sb.append(",");
            sb.append(org.json.JSONObject.quote(t));
            first = false;
        }
        return sb.append("]").toString();
    }

    private void appendResult(StringBuilder buf, PythonBridge.Result r) {
        buf.append("\n— 退出码 ").append(r.code).append(" · 耗时 ").append(r.ms).append(" ms");
        if (!r.version.isEmpty()) buf.append(" · Python ").append(r.version);
        buf.append("\n");
        if (!r.ok) {
            buf.append("\n✗ 解释器启动失败：").append(r.msg).append("\n");
            buf.append("（只有 arm64 设备带解释器；模拟器或其他架构不支持）");
            return;
        }
        if (!r.out.isEmpty()) buf.append("\n【stdout】\n").append(r.out);
        if (!r.err.isEmpty()) buf.append("\n【stderr】\n").append(r.err);
        if (r.out.isEmpty() && r.err.isEmpty()) buf.append("\n（脚本没有任何输出）");
    }


    /** 点文件：文本可预览，二进制只报类型与大小 */
    private void previewFile(java.io.File f) {
        try {
            if (f.length() > 2 * 1024 * 1024) {
                Toast.makeText(this, "文件较大（" + humanSize(f.length()) + "），不预览", Toast.LENGTH_SHORT).show();
                return;
            }
            java.io.FileInputStream fis = new java.io.FileInputStream(f);
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = fis.read(buf)) != -1) bos.write(buf, 0, n);
            fis.close();
            byte[] bytes = bos.toByteArray();
            String text = decodeText(bytes);
            boolean textual = text != null && text.indexOf('\u0000') < 0;
            if (!textual) {
                Toast.makeText(this, "二进制文件 · " + humanSize(f.length()), Toast.LENGTH_SHORT).show();
                return;
            }
            String show = text.length() > 20000 ? text.substring(0, 20000) + "\n…（已截断预览）" : text;
            TextView tv = new TextView(this);
            tv.setText(show);
            tv.setTextSize(sz(10.5f));
            tv.setTextIsSelectable(true);
            tv.setTypeface(Typeface.MONOSPACE);
            tv.setPadding(dp(14), dp(10), dp(14), dp(6));
            ScrollView sv = new ScrollView(this);
            sv.addView(tv);
            new AlertDialog.Builder(this)
                    .setTitle(f.getName())
                    .setView(sv)
                    .setPositiveButton("关闭", null)
                    .show();
        } catch (Exception ex) {
            Toast.makeText(this, "读不了：" + ex.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void collectFiles(java.io.File dir, String prefix, List<String> out) {
        java.io.File[] fs = dir.listFiles();
        if (fs == null) return;
        java.util.Arrays.sort(fs);
        for (java.io.File f : fs) {
            if (f.getName().equals("_files.txt")) continue;
            if (f.isDirectory()) collectFiles(f, prefix + f.getName() + "/", out);
            else out.add(prefix + f.getName());
        }
    }


    private String humanSize(long b) {
        if (b < 1024) return b + " B";
        if (b < 1024 * 1024) return String.format("%.1f KB", b / 1024.0);
        return String.format("%.2f MB", b / 1048576.0);
    }

    /** 落盘清单：每个技能目录下写一份 _files.txt，便于核对与导出 */
    private void writeManifest(String skill, List<String> paths, Map<String, byte[]> assets, String dir) {
        try {
            StringBuilder sb = new StringBuilder();
            sb.append("# 随包文件清单（原样式留存，客户端不执行）\n");
            for (String path : paths) {
                byte[] b = assets.get(path);
                if (b == null) continue;
                String rel = (!dir.isEmpty() && path.startsWith(dir)) ? path.substring(dir.length()) : "_root/" + path;
                sb.append(b.length).append("\t").append(rel).append("\n");
            }
            java.io.File base = new java.io.File(getFilesDir(), "skills/" + skill);
            if (!base.exists()) base.mkdirs();
            java.io.FileOutputStream fos = new java.io.FileOutputStream(new java.io.File(base, "_files.txt"));
            fos.write(sb.toString().getBytes("UTF-8"));
            fos.close();
        } catch (Exception ignore) {
        }
    }

    /** 参数文件落盘到 filesDir/skills/<skill>/<相对路径> */
    private boolean writeAsset(String skill, String rel, byte[] bytes) {
        try {
            String safeRel = rel.replace("..", "_");
            java.io.File base = new java.io.File(getFilesDir(), "skills/" + skill);
            java.io.File f = new java.io.File(base, safeRel);
            java.io.File parent = f.getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();
            java.io.FileOutputStream fos = new java.io.FileOutputStream(f);
            fos.write(bytes);
            fos.close();
            return true;
        } catch (Exception ex) {
            AppLog.log(this, AppLog.CFG, "参数文件落盘失败：" + rel + " · " + ex.getMessage());
            return false;
        }
    }


    /** 把一份 SKILL.md + 同目录参考文档拼成一条 Skill 写入，返回名称（失败返回 null） */
    private String assembleAndAdd(String mainText, Map<String, String> extra, String fallbackName, String mainPath) {
        if (mainText == null) return null;
        String[] meta = new String[2];
        String body = stripFrontMatter(mainText, meta);
        String name = meta[0] != null ? meta[0].trim() : "";
        if (name.isEmpty()) {
            String[] lines = body.split("\n");
            for (int i = 0; i < lines.length && i < 8; i++) {
                String ln = lines[i].trim();
                if (ln.startsWith("#")) {
                    name = ln.replaceAll("^#+\s*", "").trim();
                    break;
                }
            }
        }
        if (name.isEmpty()) name = fallbackName;
        name = name.replaceAll("[\\/:*?\"<>|]", "").trim();
        if (name.length() > 24) name = name.substring(0, 24);
        if (name.isEmpty()) name = fallbackName;

        StringBuilder sb = new StringBuilder();
        if (meta[1] != null && !meta[1].trim().isEmpty()) {
            sb.append("【用途】").append(meta[1].trim()).append("\n\n");
        }
        // 注入总预算 6000 字，单包也按这个额度裁，免得正文被挤掉
        String mainBody = body.trim();
        if (mainBody.length() > 6000) {
            mainBody = mainBody.substring(0, 6000) + "\n…（正文过长已截断，建议在 SKILL.md 里精简）";
            extra = new java.util.LinkedHashMap<>();
        }
        sb.append(mainBody);
        int attached = 0;
        for (Map.Entry<String, String> en : extra.entrySet()) {
            if (sb.length() > 5200) break;
            String p2 = en.getKey();
            String shortName = p2.substring(p2.lastIndexOf('/') + 1);
            int dot = shortName.lastIndexOf('.');
            if (dot > 0) shortName = shortName.substring(0, dot);
            String[] m2 = new String[2];
            String b2 = stripFrontMatter(en.getValue(), m2).trim();
            if (b2.isEmpty()) continue;
            sb.append("\n\n### 附：").append(shortName).append("\n");
            int room = 6000 - sb.length();
            if (room <= 200) break;
            sb.append(b2.length() > room ? b2.substring(0, room) : b2);
            attached++;
            if (attached >= 8) break;
        }
        cLog("    名称「" + name + "」· 正文 " + mainBody.length() + " 字 · 附 " + attached
                + " 节 · 合计 " + sb.length() + " 字");
        addOne(name, sb.toString());
        AppLog.log(this, AppLog.CFG, "导入 Skill 包（zip）：" + mainPath
                + "，附 " + attached + " 节，共 " + sb.length() + " 字");
        return name;
    }

    private String stripFrontMatter(String text, String[] meta) {
        if (text == null) return "";
        String t = text;
        if (t.startsWith("\uFEFF")) t = t.substring(1);
        if (!t.startsWith("---")) return t;
        int end = t.indexOf("\n---", 3);
        if (end < 0) return t;
        String head = t.substring(3, end);
        int bodyStart = end + 4;
        String rest = t.substring(Math.min(bodyStart, t.length()));
        for (String line : head.split("\n")) {
            String ln = line.trim();
            if (ln.startsWith("name:")) {
                meta[0] = ln.substring(5).trim().replaceAll("^[\"'\"]|[\"'\"]$", "");
            } else if (ln.startsWith("description:")) {
                meta[1] = ln.substring(12).trim().replaceAll("^[\"'\"]|[\"'\"]$", "");
            } else if (meta[1] != null && !ln.isEmpty() && !ln.contains(":")
                    && line.startsWith("  ")) {
                // description 折行续写
                meta[1] = meta[1] + " " + ln;
            }
        }
        return rest.trim();
    }

    private String fileNameOf(Uri u) {
        String p = u.getLastPathSegment();
        if (p == null) return "Skill";
        int slash = p.lastIndexOf('/');
        if (slash >= 0) p = p.substring(slash + 1);
        int dot = p.lastIndexOf('.');
        if (dot > 0) p = p.substring(0, dot);
        return p.trim().isEmpty() ? "Skill" : p.trim();
    }

    private String shortLabel(Uri u) {
        String n = fileNameOf(u);
        return n.length() > 12 ? n.substring(0, 12) : n;
    }

    /** 解析导入内容：JSON 数组批量，纯文本单条；返回成功条数 */
    private int importSkillPayload(String raw, String fallbackName) {
        String t = raw.trim();
        int count = 0;
        if (t.startsWith("[")) {
            try {
                org.json.JSONArray arr = new org.json.JSONArray(t);
                for (int i = 0; i < arr.length(); i++) {
                    org.json.JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    String nm = o.optString("name", "").trim();
                    String ct = o.optString("content", "");
                    if (ct.isEmpty()) ct = o.optString("body", "");
                    if (ct.isEmpty()) ct = o.optString("text", "");
                    if (nm.isEmpty() || ct.trim().isEmpty()) continue;
                    addOne(nm, ct);
                    count++;
                }
                return count;
            } catch (Exception ignore) {
                // 不是合法 JSON，按纯文本处理
            }
        }
        String name = fallbackName;
        String body = t;
        int nl = t.indexOf('\n');
        String first = nl > 0 ? t.substring(0, nl).trim() : t.trim();
        if (first.startsWith("#")) {
            String h = first.replaceAll("^#+\s*", "").trim();
            if (!h.isEmpty()) {
                name = h.length() > 24 ? h.substring(0, 24) : h;
                if (nl > 0) body = t.substring(nl + 1).trim();
            }
        }
        if (body.trim().isEmpty()) return 0;
        addOne(name, body);
        return 1;
    }

    private void addOne(String name, String content) {
        addOne(name, content, 0);
    }

    private void addOne(String name, String content, int files) {
        String c = content.trim();
        if (c.length() > 60000) c = c.substring(0, 60000) + "\n…（已达单技能 60000 字上限）";
        SkillLibrary.addImported(name, c, files);
        cLog("    ✓ 已写入并启用：" + name + (files > 0 ? "（含 " + files + " 个参数文件）" : ""));
        AppLog.log(this, AppLog.CFG, "导入 Skill（本地）：" + name + " · " + c.length() + " 字 · 参数 " + files);
    }

    private void save() {
        state.save(this);
    }

    /** 提供商大卡片：徽标圆 + 名称 + 描述 + 选中勾选角标；点击切换并带入预设 */
    private View buildProviderCard(final ApiClient.Provider p, boolean sel, java.util.Map<String, String> descMap) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(12), dp(12), dp(12), dp(12));
        card.setBackground(rounded(sel ? ACCENT : CARD, dp(14), sel ? ACCENT : LINE));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        card.addView(top, new LinearLayout.LayoutParams(-1, -2));

        // 徽标圆：取名称首个有效字符
        String tag;
        String[] parts = p.name.split("\\s+");
        if (parts.length > 0 && !parts[0].isEmpty()) tag = parts[0].substring(0, 1);
        else tag = "AI";
        TextView badge = new TextView(this);
        badge.setText(tag);
        badge.setTextSize(sz(15));
        badge.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        badge.setGravity(Gravity.CENTER);
        int bs = dp(38);
        badge.setBackground(rounded(sel ? 0x33FFFFFF : LINE, bs / 2, 0));
        badge.setTextColor(sel ? DARK : ACCENT);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(bs, bs);
        top.addView(badge, blp);

        TextView name = new TextView(this);
        name.setText(p.name);
        name.setTextSize(sz(13));
        name.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        name.setTextColor(sel ? DARK : TEXT);
        name.setMaxLines(2);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(0, -2, 1f);
        nlp.leftMargin = dp(10);
        nlp.gravity = Gravity.CENTER_VERTICAL;
        top.addView(name, nlp);

        if (sel) {
            TextView check = new TextView(this);
            check.setText("✓");
            check.setTextSize(sz(16));
            check.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            check.setTextColor(DARK);
            check.setGravity(Gravity.CENTER);
            check.setBackground(rounded(0x33FFFFFF, dp(12), 0));
            LinearLayout.LayoutParams ckp = new LinearLayout.LayoutParams(dp(24), dp(24));
            ckp.leftMargin = dp(4);
            ckp.gravity = Gravity.CENTER_VERTICAL;
            top.addView(check, ckp);
        }

        String desc = descMap.get(p.id);
        if (desc != null) {
            TextView d = new TextView(this);
            d.setText(desc);
            d.setTextSize(sz(10));
            d.setTextColor(sel ? 0xB3FFFFFF : SUB);
            d.setMaxLines(2);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, -2);
            dlp.topMargin = dp(8);
            card.addView(d, dlp);
        }

        card.setOnClickListener(v -> {
            AppLog.log(this, AppLog.CFG, "切换 AI 提供商：" + p.name);
            state.settings.aiProvider = p.id;
            if (p.id.equals("custom")) {
                state.settings.aiBaseUrl = "";
                state.settings.aiModel = "";
            } else {
                state.settings.aiBaseUrl = p.baseUrl;
                state.settings.aiModel = p.defaultModel;
            }
            save();
            render();
        });
        return card;
    }

    /** 全局 AI Skill 区块：预置一键安装/卸载 + 自定义规则；所有 AI 调用全局生效 */
    private void buildSkillSection(LinearLayout box) {
        TextView t = new TextView(this);
        t.setText("全局 AI Skill（安装后对所有 AI 生效）");
        t.setTextColor(ACCENT);
        t.setTextSize(sz(18));
        t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, -2);
        tl.topMargin = dp(Theme.SP_SM);
        box.addView(t, tl);
        TextView hint = new TextView(this);
        String tgt = AppState.get().settings.targetPlatform;
        hint.setText("点卡片安装/卸载，规则会自动拼接到每次 AI 请求前，写书、分段改写、公文、训练、拆书、对话全部生效，可同时装多个。"
                + "\n当前生效 " + SkillLibrary.installedCount() + " 项"
                + (tgt == null || tgt.isEmpty() ? "；还没设投稿目标（在「投稿规则」里选一家）" : "；投稿目标：" + tgt + "（要点已随每次请求注入）"));
        hint.setTextColor(SUB);
        hint.setTextSize(sz(12));
        hint.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(-1, -2);
        hl.topMargin = dp(4);
        box.addView(hint, hl);

        TextView scope = new TextView(this);
        scope.setText("生效范围：开题 / 大纲 / 细纲 / 成书正文 / 分段改写 / 拆书分析 / 人设梳理 / AI 对话 / 写作训练 / 公文（公文不注入投稿目标）");
        scope.setTextColor(SUB);
        scope.setTextSize(sz(10.5f));
        scope.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams slp2 = new LinearLayout.LayoutParams(-1, -2);
        slp2.topMargin = dp(3);
        box.addView(scope, slp2);

        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setPadding(0, dp(4), 0, 0);

        // ===== 已安装 Skill 汇总面板（装了什么一眼看到，可就地卸载） =====
        LinearLayout installedPanel = new LinearLayout(this);
        installedPanel.setOrientation(LinearLayout.VERTICAL);
        installedPanel.setPadding(dp(14), dp(12), dp(14), dp(12));
        final int cnt = SkillLibrary.installedCount();
        installedPanel.setBackground(rounded(cnt > 0 ? ACCENT : CARD, Theme.R_MD, cnt > 0 ? ACCENT : LINE));
        LinearLayout.LayoutParams iplp = new LinearLayout.LayoutParams(-1, -2);
        iplp.topMargin = dp(10);
        box.addView(installedPanel, iplp);

        TextView insTitle = new TextView(this);
        insTitle.setText(cnt > 0 ? "已安装 Skill（" + cnt + " 项生效中）" : "已安装 Skill：暂无");
        insTitle.setTextSize(sz(13));
        insTitle.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        insTitle.setTextColor(cnt > 0 ? DARK : TEXT);
        installedPanel.addView(insTitle);

        if (cnt > 0) {
            // 已安装项逐个列出，点条目即卸载该项
            for (final String nm : SkillLibrary.installedNames()) {
                TextView row = new TextView(this);
                row.setText("✓  " + nm + "    〔点此卸载〕");
                row.setTextSize(sz(11.5f));
                row.setTextColor(0xD9FFFFFF);
                row.setPadding(0, dp(7), 0, dp(7));
                installedPanel.addView(row);
                row.setOnClickListener(v -> {
                    boolean isCustom = "自定义规则".equals(nm);
                    if (isCustom) {
                        state.settings.customSkillOn = false;
                        AppLog.log(this, AppLog.CFG, "卸载全局 Skill：自定义规则");
                    } else {
                        boolean hit = false;
                        for (SkillLibrary.Preset p : SkillLibrary.PRESETS) {
                            if (p.name.equals(nm)) {
                                SkillLibrary.toggle(p.id);
                                hit = true;
                            }
                        }
                        if (!hit) {
                            SkillLibrary.toggleImported(nm, false);
                        }
                        AppLog.log(this, AppLog.CFG, "卸载全局 Skill：" + nm);
                    }
                    save();
                    render();
                });
            }
            TextView clearAll = new TextView(this);
            clearAll.setText("一键卸载全部");
            clearAll.setTextSize(sz(11.5f));
            clearAll.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            clearAll.setTextColor(DARK);
            clearAll.setGravity(Gravity.END);
            clearAll.setPadding(0, dp(10), 0, 0);
            installedPanel.addView(clearAll);
            clearAll.setOnClickListener(v -> {
                int n = SkillLibrary.clearAll();
                AppLog.log(this, AppLog.CFG, "一键卸载全部全局 Skill，共 " + n + " 项");
                save();
                Toast.makeText(this, "已卸载 " + n + " 项 Skill", Toast.LENGTH_SHORT).show();
                render();
            });
        } else {
            TextView empty = new TextView(this);
            empty.setText("下面点卡片安装，规则会自动拼进每次 AI 请求");
            empty.setTextSize(sz(11));
            empty.setTextColor(SUB);
            empty.setPadding(0, dp(6), 0, 0);
            installedPanel.addView(empty);
        }

        box.addView(grid);
        LinearLayout row = null;
        int col = 0;
        for (final SkillLibrary.Preset p : SkillLibrary.PRESETS) {
            if (col == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
                rlp.topMargin = dp(8);
                grid.addView(row, rlp);
            }
            final boolean on = SkillLibrary.isEnabled(p.id);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, -2, 1f);
            if (col == 0) clp.rightMargin = dp(8);
            row.addView(buildSkillCard(p, on), clp);
            col = (col + 1) % 2;
        }

        // 自定义 Skill
        box.addView(sectionTitle("从 GitHub 安装 Skill"));
        TextView ghHint = new TextView(this);
        ghHint.setText("粘贴 GitHub 仓库链接（如 github.com/用户名/仓库名）或任意 SKILL.md 直链，自动抓取正文并加入全局规则。");
        ghHint.setTextColor(SUB);
        ghHint.setTextSize(sz(11));
        ghHint.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams ghlp = new LinearLayout.LayoutParams(-1, -2);
        ghlp.topMargin = dp(2);
        box.addView(ghHint, ghlp);

        EditText ghInput = Theme.input(this, "https://github.com/owner/repo 或 .../blob/main/SKILL.md", 1);
        LinearLayout.LayoutParams gil = new LinearLayout.LayoutParams(-1, -2);
        gil.topMargin = dp(8);
        box.addView(ghInput, gil);

        Button ghBtn = new Button(this);
        ghBtn.setAllCaps(false);
        ghBtn.setText("导入这个 Skill");
        ghBtn.setTextSize(sz(13));
        ghBtn.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        ghBtn.setTextColor(0xFFFFFFFF);
        ghBtn.setBackground(Theme.grad(this, Theme.R_MD, 0));
        ghBtn.setElevation(0);
        ghBtn.setStateListAnimator(null);
        LinearLayout.LayoutParams gbl = new LinearLayout.LayoutParams(-1, dp(Theme.H_BTN));
        gbl.topMargin = dp(8);
        box.addView(ghBtn, gbl);

        // 已导入列表
        java.util.List<SkillLibrary.Imported> imps = SkillLibrary.imported();
        for (final SkillLibrary.Imported im : imps) {
            LinearLayout impRow = new LinearLayout(this);
            impRow.setOrientation(LinearLayout.HORIZONTAL);
            impRow.setGravity(Gravity.CENTER_VERTICAL);
            impRow.setPadding(dp(12), dp(10), dp(12), dp(10));
            impRow.setBackground(rounded(im.on ? ACCENT : CARD, dp(14), im.on ? ACCENT : LINE));
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
            rlp.topMargin = dp(8);
            box.addView(impRow, rlp);

            TextView nm = new TextView(this);
            nm.setText((im.on ? "✓ " : "") + im.name + "  ·  " + im.content.length() + " 字"
                    + (im.files > 0 ? "  ·  " + im.files + " 随包文件" : ""));
            nm.setTextSize(sz(11.5f));
            nm.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            nm.setTextColor(im.on ? DARK : TEXT);
            nm.setMaxLines(1);
            nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
            impRow.addView(nm, new LinearLayout.LayoutParams(0, -2, 1f));

            TextView rm = new TextView(this);
            rm.setText("卸载");
            rm.setTextSize(sz(11.5f));
            rm.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            rm.setTextColor(im.on ? DARK : ACCENT);
            rm.setPadding(dp(8), 0, 0, 0);
            impRow.addView(rm);

            impRow.setOnLongClickListener(v -> {
                showSkillDetail(im);
                return true;
            });
            impRow.setOnClickListener(v -> {
                SkillLibrary.toggleImported(im.name, !im.on);
                AppLog.log(this, AppLog.CFG, "切换导入 Skill [" + im.name + "] → " + (!im.on ? "启用" : "停用"));
                save();
                render();
            });
            rm.setOnClickListener(v -> {
                SkillLibrary.removeImported(im.name);
                AppLog.log(this, AppLog.CFG, "卸载导入 Skill：" + im.name);
                save();
                render();
            });
        }

        // ===== Skill 自动化：生成后自动跑质检脚本 =====
        LinearLayout autoCard = new LinearLayout(this);
        autoCard.setOrientation(LinearLayout.VERTICAL);
        autoCard.setBackground(rounded(CARD, dp(Theme.R_MD), LINE));
        autoCard.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams aclp = new LinearLayout.LayoutParams(-1, -2);
        aclp.topMargin = dp(14);
        box.addView(autoCard, aclp);

        TextView autoTitle = new TextView(this);
        autoTitle.setText("Skill 自动化");
        autoTitle.setTextSize(sz(13));
        autoTitle.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        autoTitle.setTextColor(TEXT);
        autoCard.addView(autoTitle);

        final android.widget.CheckBox autoOn = new android.widget.CheckBox(this);
        autoOn.setText("生成完一段正文后，自动运行该 Skill 的质检脚本");
        autoOn.setTextSize(sz(11.5f));
        autoOn.setTextColor(TEXT);
        autoOn.setChecked(SkillPipeline.enabled(this));
        LinearLayout.LayoutParams aolp = new LinearLayout.LayoutParams(-1, -2);
        aolp.topMargin = dp(6);
        autoCard.addView(autoOn, aolp);
        autoOn.setOnCheckedChangeListener((b, checked) -> {
            SkillPipeline.setEnabled(this, checked);
            AppLog.log(this, AppLog.CFG, "Skill 自动化：" + (checked ? "开启" : "关闭"));
        });

        TextView autoHint = new TextView(this);
        autoHint.setText("名字里带 gate / check / lint / redline 的脚本默认自动运行，其余默认手动；点脚本名可切换 自动 · 手动 · 关闭。自动运行会复用你在运行面板里手工跑过一次的参数，没配参数就跳过并记一条原因。脚本不通过时，结论会带进下一次 AI 请求，让模型自己改。");
        autoHint.setTextSize(sz(10));
        autoHint.setTextColor(SUB);
        autoHint.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams ahlp = new LinearLayout.LayoutParams(-1, -2);
        ahlp.topMargin = dp(4);
        autoCard.addView(autoHint, ahlp);

        boolean anyScript = false;
        for (final SkillLibrary.Imported im : imps) {
            java.util.List<String> scripts = SkillPipeline.scripts(this, im.name);
            if (scripts.isEmpty()) continue;
            anyScript = true;
            TextView skName = new TextView(this);
            skName.setText("· " + im.name);
            skName.setTextSize(sz(11));
            skName.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            skName.setTextColor(SUB);
            skName.setPadding(0, dp(8), 0, dp(2));
            autoCard.addView(skName);
            for (final String rel : scripts) {
                String role = SkillPipeline.role(this, im.name, rel);
                TextView srow = new TextView(this);
                srow.setText("   " + rel + "   [" + ("auto".equals(role) ? "自动"
                        : ("off".equals(role) ? "关闭" : "手动")) + "]");
                srow.setTextSize(sz(10.5f));
                srow.setTextColor("auto".equals(role) ? ACCENT : ("off".equals(role) ? LINE : SUB));
                srow.setPadding(dp(2), dp(4), dp(2), dp(4));
                srow.setOnClickListener(v -> {
                    SkillPipeline.cycleRole(this, im.name, rel);
                    render();
                });
                autoCard.addView(srow);
            }
        }
        if (!anyScript) {
            TextView none = new TextView(this);
            none.setText("还没有可运行的脚本：先导入带 .py 的 Skill 包。");
            none.setTextSize(sz(10.5f));
            none.setTextColor(SUB);
            none.setPadding(0, dp(6), 0, 0);
            autoCard.addView(none);
        }

        java.util.List<SkillPipeline.Run> hist = SkillPipeline.lastRuns(this, 6);
        if (!hist.isEmpty()) {
            TextView hTitle = new TextView(this);
            hTitle.setText("最近运行");
            hTitle.setTextSize(sz(11));
            hTitle.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            hTitle.setTextColor(SUB);
            hTitle.setPadding(0, dp(12), 0, dp(2));
            autoCard.addView(hTitle);
            java.text.SimpleDateFormat fmt = new java.text.SimpleDateFormat("MM-dd HH:mm");
            for (final SkillPipeline.Run r : hist) {
                String mark = r.skipped ? "跳过" : (r.code == 0 ? "✓" : "✗ 退出码 " + r.code);
                TextView hrow = new TextView(this);
                hrow.setText(fmt.format(new java.util.Date(r.time)) + "  " + r.script + "  " + mark
                        + (r.skipped ? "" : "  " + r.ms + "ms"));
                hrow.setTextSize(sz(10.5f));
                hrow.setTextColor(r.skipped ? SUB : (r.code == 0 ? 0xFF188A5A : 0xFFC0392B));
                hrow.setPadding(dp(2), dp(4), dp(2), dp(4));
                hrow.setOnClickListener(v -> showRunDetail(r));
                autoCard.addView(hrow);
            }
            TextView clr = new TextView(this);
            clr.setText("清空记录");
            clr.setTextSize(sz(10.5f));
            clr.setTextColor(ACCENT);
            clr.setPadding(dp(2), dp(8), dp(2), 0);
            clr.setOnClickListener(v -> {
                SkillPipeline.clearHistory(this);
                render();
            });
            autoCard.addView(clr);
        }

        ghBtn.setOnClickListener(v -> {
            final String url = ghInput.getText().toString().trim();
            if (url.isEmpty()) {
                Toast.makeText(this, "先粘贴 GitHub 链接", Toast.LENGTH_SHORT).show();
                return;
            }
            ghBtn.setEnabled(false);
            ghBtn.setText("正在抓取…");
            new Thread(() -> {
                try {
                    final String[] r = SkillLibrary.fetchSkill(url);
                    AppState.get().save(this);
                    SkillLibrary.addImported(r[0], r[1]);
                    AppState.get().save(this);
                    AppLog.log(this, AppLog.CFG, "导入 Skill 成功：" + r[0] + "（" + r[1].length() + " 字）");
                    runOnUiThread(() -> {
                        Toast.makeText(this, "已导入「" + r[0] + "」，全局生效", Toast.LENGTH_LONG).show();
                        render();
                    });
                } catch (Exception e) {
                    AppLog.log(this, AppLog.CFG, "导入 Skill 失败：" + e.getMessage());
                    runOnUiThread(() -> {
                        Toast.makeText(this, "导入失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
                        ghBtn.setEnabled(true);
                        ghBtn.setText("导入这个 Skill");
                    });
                }
            }).start();
        });

        // ===== 本地文件导入 =====
        box.addView(sectionTitle("从本地文件导入 Skill"));
        TextView localHint = new TextView(this);
        localHint.setText("按入口文件识别，不按文件夹：zip 里层级最浅的那个 SKILL.md 是唯一入口，正文全量读入（单技能上限 30000 字）；更深的 SKILL.md（references/xxx/SKILL.md）当子模块并进父技能，不单独成技能；其余 md 作参考节接在后面；.py/.json 等参数文件原样落盘留存并列出清单。只有顶层并排放了多个 SKILL.md（合集包）才各自导入。.md/.txt/.json 单文件仍可直接导入。长按已导入项可看字数、文件清单与正文首尾。");
        localHint.setTextColor(SUB);
        localHint.setTextSize(sz(11));
        localHint.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams lhlp = new LinearLayout.LayoutParams(-1, -2);
        lhlp.topMargin = dp(2);
        box.addView(localHint, lhlp);

        Button localBtn = new Button(this);
        localBtn.setAllCaps(false);
        localBtn.setText("选择本地文件导入");
        localBtn.setTextSize(sz(13));
        localBtn.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        localBtn.setTextColor(DARK);
        localBtn.setBackground(rounded(ACCENT, dp(10), ACCENT));
        localBtn.setElevation(0);
        localBtn.setStateListAnimator(null);
        LinearLayout.LayoutParams lbl = new LinearLayout.LayoutParams(-1, dp(Theme.H_BTN));
        lbl.topMargin = dp(8);
        box.addView(localBtn, lbl);
        localBtn.setOnClickListener(v -> pickLocalSkill());

        // 自定义规则
        box.addView(sectionTitle("自定义全局规则"));
        Button customToggle = new Button(this);
        customToggle.setAllCaps(false);
        customToggle.setTextSize(sz(12));
        customToggle.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        customToggle.setText(state.settings.customSkillOn
                ? "✓ 自定义规则已启用" : "自定义规则未启用");
        applyToggle(customToggle, state.settings.customSkillOn);
        LinearLayout.LayoutParams ctl = new LinearLayout.LayoutParams(-1, dp(Theme.H_BTN));
        ctl.topMargin = dp(8);
        box.addView(customToggle, ctl);
        customToggle.setOnClickListener(v -> {
            state.settings.customSkillOn = !state.settings.customSkillOn;
            customToggle.setText(state.settings.customSkillOn
                    ? "✓ 自定义规则已启用" : "自定义规则未启用");
            applyToggle(customToggle, state.settings.customSkillOn);
            AppLog.log(this, AppLog.CFG, "切换自定义全局 Skill：" + state.settings.customSkillOn);
            save();
        });

        EditText customInput = Theme.input(this, "写你自己的全局规则，如：禁用感叹号、每段不超过三行、主角名字统一用「沈清」", 3);
        customInput.setText(state.settings.customSkill);
        LinearLayout.LayoutParams cil = new LinearLayout.LayoutParams(-1, -2);
        cil.topMargin = dp(8);
        box.addView(customInput, cil);
        customInput.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus) {
                state.settings.customSkill = customInput.getText().toString().trim();
                save();
            }
        });
    }

    /** 单张预置 Skill 卡片：名称 + 简介 + 已安装角标 */
    private View buildSkillCard(final SkillLibrary.Preset p, boolean on) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(12), dp(12), dp(12), dp(12));
        card.setBackground(rounded(on ? ACCENT : CARD, dp(14), on ? ACCENT : LINE));

        TextView name = new TextView(this);
        name.setText(p.name);
        name.setTextSize(sz(13.5f));
        name.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        name.setTextColor(on ? DARK : TEXT);
        card.addView(name);

        TextView d = new TextView(this);
        d.setText(p.desc);
        d.setTextSize(sz(10.5f));
        d.setTextColor(on ? 0xB3FFFFFF : SUB);
        d.setLineSpacing(dp(2), 1f);
        d.setMaxLines(3);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, -2);
        dlp.topMargin = dp(6);
        card.addView(d, dlp);

        TextView badge = new TextView(this);
        badge.setText(on ? "✓ 已安装" : "点此安装");
        badge.setTextSize(sz(10.5f));
        badge.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        badge.setTextColor(on ? DARK : ACCENT);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, -2);
        blp.topMargin = dp(8);
        card.addView(badge, blp);

        card.setOnClickListener(v -> {
            boolean now = SkillLibrary.toggle(p.id);
            AppLog.log(this, AppLog.CFG, "切换全局 Skill【" + p.name + "】→ " + (now ? "安装" : "卸载"));
            save();
            render();
        });
        return card;
    }

    /** 字段标题：小字号加粗 + 更大上间距，和上方控件拉开距离 */
    /** 开关 / 选项统一两种态：开=渐变实底白字，关=卡片底描边 */
    private void applyToggle(TextView tv, boolean on) {        if (on) {
            tv.setTextColor(0xFFFFFFFF);
            tv.setBackground(Theme.grad(this, Theme.R_MD, 0));
            tv.setElevation(0);
        } else {
            tv.setTextColor(TEXT);
            tv.setBackground(rounded(CARD, dp(Theme.R_MD), CARD));
            tv.setElevation(0);
        }
    }

    private TextView sectionTitle(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(SUB);
        t.setTextSize(sz(12.5f));
        t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(20);
        lp.bottomMargin = dp(3);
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
