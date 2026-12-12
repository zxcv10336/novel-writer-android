package com.novel.writer;

import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * 全局统一的对话框：玻璃圆角卡片 + 标题 + 可滚动正文 + 一主两次按钮，
 * 与「检查更新」用的弹窗是同一套外观，替代系统 AlertDialog 的白底面板。
 *
 * 用法与 AlertDialog.Builder 基本一致，链式调用最后 show()：
 *   new GlassDialog(this).setTitle("标题").setMessage("正文")
 *       .setPositiveButton("确定", null).setNegativeButton("取消", null).show();
 */
public class GlassDialog {

    private final Context ctx;
    private final Dialog dialog;
    private final LinearLayout card;
    private final LinearLayout titleBox;
    private final TextView titleTv;
    private final ScrollView msgScroll;
    private final TextView msgTv;
    private final LinearLayout bodyBox;
    private final LinearLayout btnBox;

    private CharSequence posText, negText, neuText;
    private DialogInterface.OnClickListener posL, negL, neuL;
    private CharSequence[] items;
    private DialogInterface.OnClickListener itemsL;
    private boolean buttonsBuilt = false;

    public GlassDialog(Context c) {
        ctx = c;
        dialog = new Dialog(c);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCanceledOnTouchOutside(true);

        card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Theme.glass(c, Theme.R_LG));
        card.setPadding(dp(20), dp(18), dp(20), dp(18));

        titleBox = new LinearLayout(c);
        titleBox.setOrientation(LinearLayout.VERTICAL);
        titleBox.setVisibility(View.GONE);
        titleTv = new TextView(c);
        titleTv.setTextColor(Theme.text());
        titleTv.setTextSize(Theme.fs(17));
        titleTv.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        titleTv.setLineSpacing(dp(3), 1f);
        titleBox.addView(titleTv, new LinearLayout.LayoutParams(-1, -2));
        card.addView(titleBox, new LinearLayout.LayoutParams(-1, -2));

        msgScroll = new ScrollView(c);
        msgScroll.setVerticalScrollBarEnabled(false);
        msgScroll.setVisibility(View.GONE);
        msgTv = new TextView(c);
        msgTv.setTextColor(Theme.text());
        msgTv.setTextSize(Theme.fs(12.5f));
        msgTv.setLineSpacing(dp(5), 1f);
        msgScroll.addView(msgTv, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(-1, -2);
        mlp.topMargin = dp(8);
        card.addView(msgScroll, mlp);

        bodyBox = new LinearLayout(c);
        bodyBox.setOrientation(LinearLayout.VERTICAL);
        bodyBox.setVisibility(View.GONE);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, -2);
        blp.topMargin = dp(10);
        card.addView(bodyBox, blp);

        btnBox = new LinearLayout(c);
        btnBox.setOrientation(LinearLayout.VERTICAL);
        card.addView(btnBox, new LinearLayout.LayoutParams(-1, -2));

        dialog.setContentView(card);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.width = (int) (c.getResources().getDisplayMetrics().widthPixels * 0.88f);
            lp.height = WindowManager.LayoutParams.WRAP_CONTENT;
            lp.dimAmount = 0.5f;
            w.setAttributes(lp);
        }
    }

    // ================= 内容 =================

    public GlassDialog setTitle(CharSequence t) {
        titleTv.setText(t);
        titleBox.setVisibility(t == null || t.length() == 0 ? View.GONE : View.VISIBLE);
        return this;
    }

    public GlassDialog setTitle(int res) {
        return setTitle(ctx.getString(res));
    }

    /** 正文，可在 show() 之后调用以更新进度文案 */
    public GlassDialog setMessage(CharSequence m) {
        msgTv.setText(m);
        msgScroll.setVisibility(m == null || m.length() == 0 ? View.GONE : View.VISIBLE);
        return this;
    }

    public GlassDialog setMessage(int res) {
        return setMessage(ctx.getString(res));
    }

    /** 自定义内容（输入框、进度条等）直接放进卡片 */
    public GlassDialog setView(View v) {
        if (v == null) return this;
        bodyBox.removeAllViews();
        if (v.getParent() != null) ((android.view.ViewGroup) v.getParent()).removeView(v);
        bodyBox.addView(v, new LinearLayout.LayoutParams(-1, -2));
        bodyBox.setVisibility(View.VISIBLE);
        return this;
    }

    /** 单列选项列表，点一项即关闭并回调 */
    public GlassDialog setItems(CharSequence[] list, DialogInterface.OnClickListener l) {
        items = list;
        itemsL = l;
        bodyBox.removeAllViews();
        if (list == null || list.length == 0) {
            bodyBox.setVisibility(View.GONE);
            return this;
        }
        for (int i = 0; i < list.length; i++) {
            final int idx = i;
            TextView row = new TextView(ctx);
            row.setText(list[i]);
            row.setTextColor(Theme.text());
            row.setTextSize(Theme.fs(14));
            row.setLineSpacing(dp(3), 1f);
            row.setPadding(0, dp(14), 0, dp(14));
            row.setOnClickListener(v -> {
                dismiss();
                if (itemsL != null) itemsL.onClick(dialog, idx);
            });
            bodyBox.addView(row, new LinearLayout.LayoutParams(-1, -2));
            if (i < list.length - 1) {
                View line = new View(ctx);
                line.setBackgroundColor(Theme.line());
                bodyBox.addView(line, new LinearLayout.LayoutParams(-1, dp(1)));
            }
        }
        bodyBox.setVisibility(View.VISIBLE);
        return this;
    }

    // ================= 按钮 =================

    public GlassDialog setPositiveButton(CharSequence t, DialogInterface.OnClickListener l) {
        posText = t; posL = l; return this;
    }

    public GlassDialog setPositiveButton(int res, DialogInterface.OnClickListener l) {
        return setPositiveButton(ctx.getString(res), l);
    }

    public GlassDialog setNegativeButton(CharSequence t, DialogInterface.OnClickListener l) {
        negText = t; negL = l; return this;
    }

    public GlassDialog setNegativeButton(int res, DialogInterface.OnClickListener l) {
        return setNegativeButton(ctx.getString(res), l);
    }

    public GlassDialog setNeutralButton(CharSequence t, DialogInterface.OnClickListener l) {
        neuText = t; neuL = l; return this;
    }

    public GlassDialog setNeutralButton(int res, DialogInterface.OnClickListener l) {
        return setNeutralButton(ctx.getString(res), l);
    }

    public GlassDialog setCancelable(boolean b) {
        dialog.setCancelable(b);
        return this;
    }

    public GlassDialog setCanceledOnTouchOutside(boolean b) {
        dialog.setCanceledOnTouchOutside(b);
        return this;
    }

    public GlassDialog setOnDismissListener(DialogInterface.OnDismissListener l) {
        dialog.setOnDismissListener(l);
        return this;
    }

    public GlassDialog setOnCancelListener(DialogInterface.OnCancelListener l) {
        dialog.setOnCancelListener(l);
        return this;
    }

    /** 兼容旧代码里的 .create()，行为等同直接拿实例 */
    public GlassDialog create() {
        return this;
    }

    public Dialog dialog() {
        return dialog;
    }

    public boolean isShowing() {
        return dialog.isShowing();
    }

    public void dismiss() {
        try {
            if (dialog.isShowing()) dialog.dismiss();
        } catch (Exception ignore) { }
    }

    public GlassDialog show() {
        if (!buttonsBuilt) buildButtons();
        capMessageHeight();
        dialog.show();
        return this;
    }

    private void buildButtons() {
        buttonsBuilt = true;
        btnBox.removeAllViews();

        if (posText != null && posText.length() > 0) {
            TextView primary = new TextView(ctx);
            primary.setText(posText);
            primary.setTextColor(0xFFFFFFFF);
            primary.setTextSize(Theme.fs(15));
            primary.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            primary.setGravity(Gravity.CENTER);
            primary.setBackground(Theme.grad(ctx, Theme.R_MD, 0));
            primary.setPadding(0, dp(15), 0, dp(15));
            primary.setOnClickListener(v -> {
                boolean close = true;
                if (posL != null) posL.onClick(dialog, DialogInterface.BUTTON_POSITIVE);
                if (close) dismiss();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            btnBox.addView(primary, lp);
        }

        TextView neg = ghost(negText);
        if (neg != null) {
            neg.setOnClickListener(v -> {
                if (negL != null) negL.onClick(dialog, DialogInterface.BUTTON_NEGATIVE);
                dismiss();
            });
        }
        TextView neu = ghost(neuText);
        if (neu != null) {
            neu.setOnClickListener(v -> {
                if (neuL != null) neuL.onClick(dialog, DialogInterface.BUTTON_NEUTRAL);
                dismiss();
            });
        }

        if (neg != null || neu != null) {
            if (neg != null && neu != null) {
                LinearLayout row = new LinearLayout(ctx);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
                rlp.topMargin = dp(posText != null ? 10 : 0);
                btnBox.addView(row, rlp);
                row.addView(neg, new LinearLayout.LayoutParams(0, -2, 1f));
                LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(0, -2, 1f);
                nlp.leftMargin = dp(10);
                row.addView(neu, nlp);
            } else {
                TextView only = neg != null ? neg : neu;
                LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(-1, -2);
                olp.topMargin = dp(posText != null ? 10 : 0);
                btnBox.addView(only, olp);
            }
        }
        btnBox.setVisibility(btnBox.getChildCount() == 0 ? View.GONE : View.VISIBLE);
    }

    private TextView ghost(CharSequence text) {
        if (text == null || text.length() == 0) return null;
        TextView b = new TextView(ctx);
        b.setText(text);
        b.setTextColor(Theme.accent());
        b.setTextSize(Theme.fs(13.5f));
        b.setGravity(Gravity.CENTER);
        b.setBackground(Theme.bg(ctx, Theme.card(), Theme.R_MD, 0));
        b.setPadding(0, dp(13), 0, dp(13));
        return b;
    }

    /** 正文过高时截成一个可滚动区域，别把弹窗顶出屏幕 */
    private void capMessageHeight() {
        msgScroll.post(() -> {
            int max = (int) (ctx.getResources().getDisplayMetrics().heightPixels * 0.45f);
            if (msgScroll.getHeight() > max) {
                LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) msgScroll.getLayoutParams();
                lp.height = max;
                msgScroll.setLayoutParams(lp);
            }
        });
    }

    private int dp(int v) {
        return Theme.dpH(ctx, v);
    }
}