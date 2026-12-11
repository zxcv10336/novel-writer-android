package com.novel.writer;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.view.Gravity;
import android.widget.ScrollView;

/**
 * 登录/注册页面
 * 未登录用户只能在这里操作，登录成功后进入主页面
 */
public class LoginActivity extends Activity {

    private EditText etUser, etPwd, etPwd2;
    private Button btnSubmit;
    private TextView titleTv, hintTv;
    private boolean isRegister = false; // 默认登录模式

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // 已登录直接进主页
        String current = AccountManager.getCurrentUser(this);
        if (current != null && !current.isEmpty()) {
            gotoMain();
            return;
        }

        Theme.applyStatusBar(this);

        ScrollView sv = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(android.view.Gravity.CENTER_VERTICAL);
        root.setPadding(dp(26), Theme.statusBarHeight(this) + dp(28), dp(26), dp(28));
        root.setLayoutParams(new ScrollView.LayoutParams(-1, -1));
        sv.addView(root);

        // ===== 顶部渐变主视觉（二次元风）=====
        LinearLayout brand = new LinearLayout(this);
        brand.setOrientation(LinearLayout.VERTICAL);
        brand.setGravity(Gravity.CENTER_HORIZONTAL);
        brand.setBackground(Theme.grad(this, Theme.R_LG, 0));
        brand.setPadding(dp(24), dp(26), dp(24), dp(28));
        brand.setElevation(0);
        root.addView(brand, new LinearLayout.LayoutParams(-1, -2));

        TextView logoBadge = new TextView(this);
        logoBadge.setText("AI NOVEL");
        logoBadge.setTextSize(11);
        logoBadge.setTextColor(0xFFFFFFFF);
        logoBadge.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        logoBadge.setLetterSpacing(0.18f);
        logoBadge.setPadding(dp(12), dp(5), dp(12), dp(5));
        logoBadge.setBackground(Theme.bg(this, 0x33FFFFFF, Theme.R_LG, 0));
        brand.addView(logoBadge);

        // 标题
        titleTv = new TextView(this);
        titleTv.setText("小说写作助手");
        titleTv.setTextColor(0xFFFFFFFF);
        titleTv.setTextSize(25);
        titleTv.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        titleTv.setLetterSpacing(0.06f);
        titleTv.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-1, -2);
        tlp.topMargin = dp(14);
        brand.addView(titleTv, tlp);

        TextView sub = new TextView(this);
        sub.setText("从开题到成书 · 本地账号登录");
        sub.setTextColor(0xE6FFFFFF);
        sub.setTextSize(13);
        sub.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, -2);
        slp.topMargin = dp(8);
        brand.addView(sub, slp);

        // ===== 表单卡片：输入框与按钮都在同一块卡片里，区块界限清楚 =====
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Theme.bg(this, Theme.card(), Theme.R_LG, Theme.line()));
        card.setPadding(dp(20), dp(22), dp(20), dp(22));
        card.setElevation(0);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, -2);
        clp.topMargin = dp(26);
        root.addView(card, clp);

        // 用户名输入
        etUser = Theme.input(this, "用户名", 1);
        LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(-1, -2);
        card.addView(etUser, ulp);

        // 密码输入
        etPwd = Theme.input(this, "密码", 1);
        etPwd.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(-1, -2);
        plp.topMargin = dp(14);
        card.addView(etPwd, plp);

        // 确认密码（注册模式才显示）
        etPwd2 = Theme.input(this, "确认密码", 1);
        etPwd2.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        etPwd2.setVisibility(isRegister ? android.view.View.VISIBLE : android.view.View.GONE);
        LinearLayout.LayoutParams p2lp = new LinearLayout.LayoutParams(-1, -2);
        p2lp.topMargin = dp(14);
        card.addView(etPwd2, p2lp);

        // 提交按钮
        btnSubmit = Theme.btnAccent(this, "登 录");
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, dp(Theme.H_BTN));
        blp.topMargin = dp(22);
        card.addView(btnSubmit, blp);
        btnSubmit.setOnClickListener(v -> doSubmit());

        // 切换登录/注册
        hintTv = new TextView(this);
        hintTv.setText("没有账号？点这里注册");
        hintTv.setTextColor(Theme.accent());
        hintTv.setTextSize(13);
        hintTv.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        hintTv.setGravity(Gravity.CENTER);
        hintTv.setPadding(dp(14), dp(14), dp(14), dp(14));
        hintTv.setBackground(Theme.bg(this, Theme.accentSoft(), Theme.R_MD, Theme.line()));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(-1, -2);
        hlp.topMargin = dp(18);
        root.addView(hintTv, hlp);
        hintTv.setOnClickListener(v -> toggleMode());

        setContentView(Theme.shell(this, sv));
    }

    private void toggleMode() {
        isRegister = !isRegister;
        titleTv.setText(isRegister ? "注册新账号" : "小说写作助手");
        btnSubmit.setText(isRegister ? "注 册" : "登 录");
        etPwd2.setVisibility(isRegister ? android.view.View.VISIBLE : android.view.View.GONE);
        hintTv.setText(isRegister ? "已有账号？点这里登录" : "没有账号？点这里注册");
    }

    private void doSubmit() {
        String user = etUser.getText().toString().trim();
        String pwd = etPwd.getText().toString().trim();

        if (user.isEmpty()) {
            Toast.makeText(this, "请输入用户名", Toast.LENGTH_SHORT).show();
            return;
        }
        if (pwd.isEmpty()) {
            Toast.makeText(this, "请输入密码", Toast.LENGTH_SHORT).show();
            return;
        }

        if (isRegister) {
            String pwd2 = etPwd2.getText().toString().trim();
            if (!pwd.equals(pwd2)) {
                Toast.makeText(this, "两次密码不一致", Toast.LENGTH_SHORT).show();
                return;
            }
            boolean ok = AccountManager.register(this, user, pwd);
            if (ok) {
                Toast.makeText(this, "注册成功，请登录", Toast.LENGTH_SHORT).show();
                toggleMode();
                etPwd.setText("");
                etPwd2.setText("");
            } else {
                Toast.makeText(this, "用户名已存在", Toast.LENGTH_SHORT).show();
            }
        } else {
            boolean ok = AccountManager.login(this, user, pwd);
            if (ok) {
                AccountManager.setCurrentUser(this, user);
                Toast.makeText(this, "登录成功，欢迎回来", Toast.LENGTH_SHORT).show();
                gotoMain();
            } else {
                Toast.makeText(this, "用户名或密码错误", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void gotoMain() {
        startActivity(new Intent(this, MainActivity.class));
        finish();
    }

    private int dp(int v) {
        return Theme.dpH(this, v);
    }
}
