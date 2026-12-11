package com.novel.writer;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.Window;

import java.io.File;

/**
 * 集中管理主题系统：
 *  - 多套预设主题（classic / ocean / forest / violet / cinnabar / cream / slate），每套含日间、夜间完整色板；
 *  - custom 自定义主题：强调色由用户选择，背景可使用自定义壁纸；
 *  - 支持自定义壁纸解码、缓存、盒式模糊与明暗遮罩；
 *  - 字号缩放、状态栏适配。
 * 纯原生实现，不依赖第三方图片库。
 */
public final class Theme {

    private Theme() {}

    /** 强调色按钮上的文字，恒为深色，保证对比度 */
    public static final int ON_ACCENT = 0xFF14171D;

    // ================= UI 设计令牌（全 App 统一风格基准 · 二次元版） =================
    // 间距（dp）——整体放大，保证内容不挤在一起
    public static final int SP_XS = 8;
    public static final int SP_SM = 12;
    public static final int SP_MD = 18;
    public static final int SP_LG = 28;
    public static final int SP_XL = 36;
    // 圆角（dp）—— 二次元风格：更大更柔和的圆角
    public static final int R_SM = 14;
    public static final int R_MD = 20;
    public static final int R_LG = 28;
    public static final int R_XL = 34;
    // 控件高度（dp）
    public static final int H_CHIP = 38;
    public static final int H_INPUT = 54;
    public static final int H_BTN = 52;
    // 卡片描边宽度（dp）——用于拉开层次，"界限明确"
    public static final int STROKE = 1;

    /** 主按钮文字（渐变底上用白字，二次元常见处理） */
    public static final int ON_GRAD = 0xFFFFFFFF;

    /** 全局间距倍率：页面里写死的 dp 值统一放大，避免内容挤在一起 */
    public static final float SPACE = 1.12f;

    // 昼夜文字 / 副文字固定对比色
    private static final int N_TEXT = 0xFFE8EAED;
    private static final int N_SUB  = 0xFF9AA3B2;
    private static final int D_TEXT = 0xFF20242D;
    private static final int D_SUB  = 0xFF6E7480;

    private static AppState.Settings cfg() {
        AppState st = AppState.get();
        return st == null ? new AppState.Settings() : st.settings;
    }

    public static boolean isNight() {
        return !"day".equals(cfg().themeMode);
    }

    private static final class P {
        int bg, card, line, text, sub, accent, accent2;
    }

    /** 按当前主题名与昼夜模式取完整色板 */
    private static P palette() {
        AppState.Settings s = cfg();
        boolean night = isNight();
        P p = new P();
        p.text = night ? N_TEXT : D_TEXT;
        p.sub  = night ? N_SUB : D_SUB;

        switch (s.themeName == null ? "classic" : s.themeName) {
            case "ocean":
                if (night) { p.bg = 0xFF0E1722; p.card = 0xFF182434; p.accent = 0xFF4C8DFF; }
                else       { p.bg = 0xFFE8F0F7; p.card = 0xFFFFFFFF; p.accent = 0xFF3A7BD5; }
                break;
            case "forest":
                if (night) { p.bg = 0xFF101814; p.card = 0xFF1B2620; p.accent = 0xFF3FAE7A; }
                else       { p.bg = 0xFFEBF2EC; p.card = 0xFFFFFFFF; p.accent = 0xFF2E9B6B; }
                break;
            case "violet":
                if (night) { p.bg = 0xFF17131F; p.card = 0xFF221C2E; p.accent = 0xFF9B7BE0; }
                else       { p.bg = 0xFFF1EDF8; p.card = 0xFFFFFFFF; p.accent = 0xFF8870D8; }
                break;
            case "cinnabar":
                if (night) { p.bg = 0xFF1D1313; p.card = 0xFF2A1C1C; p.accent = 0xFFE06A5E; }
                else       { p.bg = 0xFFF8ECEA; p.card = 0xFFFFFFFF; p.accent = 0xFFD85A4E; }
                break;
            case "cream":
                if (night) { p.bg = 0xFF1C1814; p.card = 0xFF28221B; p.accent = 0xFFD9A05B; }
                else       { p.bg = 0xFFF5EDDF; p.card = 0xFFFFFBF0; p.accent = 0xFFC88A3E; }
                break;
            case "slate":
                if (night) { p.bg = 0xFF15171A; p.card = 0xFF212428; p.accent = 0xFF8FA3B8; }
                else       { p.bg = 0xFFEEEFF1; p.card = 0xFFFFFFFF; p.accent = 0xFF6E8299; }
                break;
            case "indigo":
                // 参考「玩机应用库」的深色蓝调：近黑底 + 亮蓝强调，正文偏冷白
                if (night) { p.bg = 0xFF0A0D14; p.card = 0xFF2A3244; p.accent = 0xFF4F7CFF; p.accent2 = 0xFF7FA3FF; }
                else       { p.bg = 0xFFE4EAF6; p.card = 0xFFFFFFFF; p.accent = 0xFF3E6BF0; p.accent2 = 0xFF6E93FF; }
                break;
            case "custom":
                if (night) { p.bg = 0xFF12151C; p.card = 0xFF1C212B; p.accent2 = 0xFF9B7BE0; }
                else       { p.bg = 0xFFF1EEE7; p.card = 0xFFFFFFFF; p.accent2 = 0xFF9B7BE0; }
                p.accent = accentFromId(s.themeAccent);
                break;
            case "anime":
            case "classic":
            default:
                // 二次元主色：樱粉 + 梦幻紫，日间樱雾白，夜间深夜紫
                if (night) { p.bg = 0xFF15121D; p.card = 0xFF221A2B; p.accent = 0xFFFF8FB8; p.accent2 = 0xFFB79CFF; }
                else       { p.bg = 0xFFFDF5F9; p.card = 0xFFFFFFFF; p.accent = 0xFFFF6E9C; p.accent2 = 0xFF9B7BFF; }
                break;
        }
        // 其它预设主题未指定第二色时，自动派生一个和谐的渐变色
        if (p.accent2 == 0) p.accent2 = blend(p.accent, 0xFF9B7BFF, 0.65f);
        // 分割线取卡片与文字之间的低比例混合：白天浅灰、夜间淡紫灰，界限清楚又不脏
        p.line = blend(p.card, p.text, 0.14f);
        return p;
    }

    public static int blend(int a, int b, float k) {
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        int r = Math.round(ar + (br - ar) * k);
        int g = Math.round(ag + (bg - ag) * k);
        int bl = Math.round(ab + (bb - ab) * k);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    private static int accentFromId(String id) {
        if (id == null) id = "gold";
        switch (id) {
            case "blue":   return 0xFF4C8DFF;
            case "green":  return 0xFF3FAE7A;
            case "purple": return 0xFF9B7BE0;
            case "red":    return 0xFFE06A5E;
            default:       return 0xFFE8B54A;
        }
    }

    public static int bg()     { return palette().bg; }
    public static int card() {
        P p = palette();
        // 透明 UI：卡片一律半透明，靠玻璃层叠在渐变页面上；有壁纸时再压低一点，保证文字可读
        int a = hasWallpaper() ? (isNight() ? 186 : 210) : (isNight() ? 200 : 228);
        return (p.card & 0x00FFFFFF) | (a << 24);
    }

    /** 给颜色换透明度 */
    public static int withAlpha(int color, int alpha) {
        if (alpha < 0) alpha = 0;
        if (alpha > 255) alpha = 255;
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    /**
     * 玻璃面板：参考应用库的 90% 透明深色渐变卡片。
     * 上亮下暗制造「透光」错觉，不画任何描边。
     */
    public static android.graphics.drawable.GradientDrawable glass(Context c, int radiusDp) {
        P p = palette();
        // 顶层掺 6% 白 + 6% 主色（冷调反光），底层掺深色，透明度更透
        int top = withAlpha(blend(blend(p.card, 0xFFFFFFFF, 0.07f), p.accent, 0.06f),
                isNight() ? 206 : 232);
        int bottom = withAlpha(blend(blend(p.card, isNight() ? 0xFF000000 : 0xFFCBD5EA, 0.16f), p.accent2, 0.04f),
                isNight() ? 186 : 216);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, new int[]{top, bottom});
        g.setCornerRadius(dp(c, radiusDp));
        return g;
    }

    /** 轻玻璃（次按钮 / 小标签用）：比卡片更淡一层，透出底下背景 */
    public static android.graphics.drawable.GradientDrawable glassSoft(Context c, int radiusDp) {
        P p = palette();
        int top = withAlpha(blend(blend(p.card, 0xFFFFFFFF, 0.10f), p.accent, 0.05f), isNight() ? 150 : 210);
        int bottom = withAlpha(blend(p.card, isNight() ? 0xFF000000 : 0xFFD5DEEE, 0.14f), isNight() ? 118 : 180);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, new int[]{top, bottom});
        g.setCornerRadius(dp(c, radiusDp));
        return g;
    }
    public static int line()    { return palette().line; }
    public static int text()    { return palette().text; }
    public static int sub()     { return palette().sub; }
    public static int accent()  { return palette().accent; }
    /** 第二强调色：与 accent 组成渐变，用于主按钮、标题装饰与重点标记 */
    public static int accent2() { return palette().accent2; }

    /**
     * 强调色上的文字色：按亮度自动选深字或白字。
     * 亮蓝、粉、橙这类饱和强调色上用白字更清楚；浅色强调色上仍用深字，保证对比度不塌。
     */
    public static int onAccent() {
        int a = accent();
        int r = (a >> 16) & 0xFF, g = (a >> 8) & 0xFF, b = a & 0xFF;
        double lum = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0;
        return lum > 0.62 ? 0xFF14171D : 0xFFFFFFFF;
    }
    /** 强调色的极浅底色：用于选中态、标签、提示条 */
    /** 主色极淡底（标签 / 高亮块）：带透明度，压在玻璃卡上仍是半透明 */
    public static int accentSoft() {
        return withAlpha(blend(bg(), accent(), isNight() ? 0.20f : 0.13f), isNight() ? 176 : 204);
    }

    // ================= 自定义壁纸 =================

    public static boolean hasWallpaper() {
        String p = cfg().wallpaperPath;
        return p != null && !p.trim().isEmpty() && new File(p).exists();
    }

    private static Bitmap cachedWallpaper;
    private static String cachedPath = "";
    private static int cachedBlur = -1;

    /** 明暗遮罩透明度（0 全亮 – 0.78 很暗） */
    public static float dimAlpha() {
        int d = cfg().wallpaperDim;
        if (d < 0) d = 0; if (d > 100) d = 100;
        return d / 100f * 0.78f;
    }

    /** 清空壁纸位图缓存（更换或移除壁纸后调用）。 */
    public static void invalidateCache() {
        if (cachedWallpaper != null) {
            cachedWallpaper.recycle();
            cachedWallpaper = null;
        }
        cachedPath = "";
        cachedBlur = -1;
    }

    /** 读取并按模糊度处理壁纸；结果按路径 + 模糊度缓存，无壁纸返回 null。 */
    public static Bitmap wallpaperBitmap(Context ctx) {
        AppState.Settings s = cfg();
        if (s.wallpaperPath == null || s.wallpaperPath.trim().isEmpty()) return null;
        File f = new File(s.wallpaperPath);
        if (!f.exists()) return null;

        if (cachedWallpaper != null && f.getAbsolutePath().equals(cachedPath) && cachedBlur == s.wallpaperBlur) {
            return cachedWallpaper;
        }
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getAbsolutePath(), o);
            int sample = 1;
            int targetW = 280;
            while (o.outWidth / sample > targetW) sample *= 2;
            BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = sample;
            Bitmap src = BitmapFactory.decodeFile(f.getAbsolutePath(), o2);
            if (src == null) return null;

            int passes = Math.round(s.wallpaperBlur / 100f * 8f);
            Bitmap blurred = boxBlur(src, passes);
            if (blurred != src) src.recycle();

            cachedWallpaper = blurred;
            cachedPath = f.getAbsolutePath();
            cachedBlur = s.wallpaperBlur;
            return blurred;
        } catch (Exception e) {
            return null;
        }
    }

    /** 轻量盒式模糊：多轮 3x3 邻域均值，图小（≤360px 宽）时开销可控。 */
    private static Bitmap boxBlur(Bitmap src, int passes) {
        int w = src.getWidth(), h = src.getHeight();
        Bitmap b = src.copy(Bitmap.Config.ARGB_8888, true);
        int[] px = new int[w * h];
        b.getPixels(px, 0, w, 0, 0, w, h);
        for (int pass = 0; pass < passes; pass++) {
            int[] out = new int[w * h];
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int r = 0, g = 0, bl = 0, a = 0, n = 0;
                    for (int dy = -1; dy <= 1; dy++) {
                        int yy = y + dy;
                        if (yy < 0 || yy >= h) continue;
                        for (int dx = -1; dx <= 1; dx++) {
                            int xx = x + dx;
                            if (xx < 0 || xx >= w) continue;
                            int c = px[yy * w + xx];
                            a += (c >>> 24); r += (c >> 16) & 0xFF; g += (c >> 8) & 0xFF; bl += c & 0xFF; n++;
                        }
                    }
                    out[y * w + x] = (a / n << 24) | (r / n << 16) | (g / n << 8) | (bl / n);
                }
            }
            px = out;
        }
        b.setPixels(px, 0, w, 0, 0, w, h);
        return b;
    }

    /**
     * 把页面根布局包入壁纸外壳：底层壁纸 / 明暗遮罩，上层为页面内容。
     * 无壁纸时底层绘制主题纯色背景。页面 root 应设为透明背景。
     */
    public static FrameLayout shell(Activity a, View content) {
        // 重复包装（onResume / render 刷新）前，先把 content 从旧父容器移除，
        // 否则 addView 会抛 IllegalStateException: child already has a parent。
        if (content.getParent() instanceof ViewGroup) {
            ((ViewGroup) content.getParent()).removeView(content);
        }
        FrameLayout f = new FrameLayout(a);
        ImageView bg = new ImageView(a);
        bg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        if (hasWallpaper()) {
            // 先用主题纯色兜底，避免壁纸解码/模糊阻塞主线程；后台处理完成后回填。
            bg.setBackgroundColor(bg());
            f.addView(bg, new FrameLayout.LayoutParams(-1, -1));
            View dim = new View(a);
            dim.setBackgroundColor(0xFF000000);
            dim.setAlpha(dimAlpha());
            f.addView(dim, new FrameLayout.LayoutParams(-1, -1));
            final ImageView bv = bg;
            new Thread(new Runnable() {
                @Override public void run() {
                    final Bitmap bm = wallpaperBitmap(a);
                    if (bm != null && !bm.isRecycled()) a.runOnUiThread(new Runnable() {
                        @Override public void run() { bv.setImageBitmap(bm); }
                    });
                }
            }).start();
        } else {
            bg.setBackground(pageBackground(a));
            f.addView(bg, new FrameLayout.LayoutParams(-1, -1));
        }
        f.addView(content, new FrameLayout.LayoutParams(-1, -1));
        // 全局按钮统一：所有页面的 Button 进壳时统一成同一套渐变 / 描边样式
        if (content instanceof ViewGroup) unifyButtons((ViewGroup) content);
        return f;
    }

    // ================= 统一玻璃弹窗 =================

    /** 全局弹窗构造器：所有 confirm / 输入 / 提示弹窗统一成应用的玻璃面板，不再露出系统默认白框 */
    public static class DialogBuilder extends android.app.AlertDialog.Builder {
        private final Context ctx;

        public DialogBuilder(Context c) {
            super(c);
            this.ctx = c;
        }

        @Override public android.app.AlertDialog create() {
            android.app.AlertDialog d = super.create();
            polishDialog(d, ctx);
            return d;
        }

        @Override public android.app.AlertDialog show() {
            android.app.AlertDialog d = create();
            d.show();
            tintDialog(d, ctx);
            return d;
        }
    }

    /** 弹窗底：玻璃圆角面板 + 88% 屏宽，去掉系统白底与阴影 */
    private static void polishDialog(android.app.AlertDialog d, Context c) {
        Window w = d.getWindow();
        if (w == null) return;
        w.setBackgroundDrawable(glass(c, R_LG));
        int sw = c.getResources().getDisplayMetrics().widthPixels;
        w.setLayout((int) (sw * 0.88f), android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
        w.setDimAmount(0.55f);
    }

    /** 把弹窗里的系统控件重新上色：按钮用主色、输入框用玻璃底、标题正文用主题色 */
    private static void tintDialog(android.app.AlertDialog d, Context c) {
        Window w = d.getWindow();
        if (w == null) return;
        tintTree(w.getDecorView(), c);
    }

    private static void tintTree(View v, Context c) {
        if (v instanceof Button) {
            Button b = (Button) v;
            b.setTextColor(accent());
            b.setTextSize(fs(14));
            b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            b.setAllCaps(false);
            b.setMinHeight(0);
            b.setMinimumHeight(0);
            b.setPadding(dp(c, 12), dp(c, 10), dp(c, 12), dp(c, 10));
        } else if (v instanceof EditText) {
            EditText e = (EditText) v;
            e.setTextColor(text());
            e.setHintTextColor(sub());
            e.setTextSize(fs(14));
            e.setBackground(glassSoft(c, R_SM));
            e.setPadding(dp(c, SP_MD), dp(c, 12), dp(c, SP_MD), dp(c, 12));
        } else if (v instanceof TextView) {
            TextView t = (TextView) v;
            if (t.getId() == android.R.id.message) {
                t.setTextColor(sub());
                t.setTextSize(fs(13.5f));
                t.setLineSpacing(dp(c, 3), 1f);
            } else if (t.getText() != null && t.getText().length() > 0
                    && t.getCurrentTextColor() != accent()) {
                t.setTextColor(text());
            }
        }
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) tintTree(g.getChildAt(i), c);
        }
    }

    // ================= 字号缩放 =================

    public static float scale() {
        AppState.Settings s = cfg();
        if (s.fontScale == null) s.fontScale = "normal";
        switch (s.fontScale) {
            case "small": return 0.90f;
            case "large": return 1.15f;
            case "xl":    return 1.30f;
            default:      return 1.00f;
        }
    }

    public static float fs(float baseSp) {
        return baseSp * scale();
    }

    /** 状态栏全透明；布局延伸到状态栏后方；夜间浅色图标、日间深色图标；壁纸模式下窗口底层与导航栏透明。 */
    public static void applyStatusBar(Activity a) {        Window w = a.getWindow();
        boolean wp = hasWallpaper();
        // 壁纸模式窗口底层保持透明，由外壳壁纸铺满；非壁纸铺主题底色
        // 非壁纸时窗口底也刷同一张页面渐变，状态栏区域和页面顶端严丝合缝，不出现色带
        w.setBackgroundDrawable(wp ? new ColorDrawable(0x00000000) : pageBackground(a));
        w.setStatusBarColor(0x00000000);
        // 导航栏取页面渐变底端的同色，底部不再出现一条突兀的实色条
        w.setNavigationBarColor(wp ? 0x00000000
                : blend(bg(), accent2(), isNight() ? 0.20f : 0.12f));
        if (android.os.Build.VERSION.SDK_INT >= 21) {
            w.addFlags(android.view.WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        }
        View d = w.getDecorView();
        int flags = d.getSystemUiVisibility();
        // 布局延伸到状态栏后方（edge-to-edge），页面内容由 root 顶部 padding 避让
        flags |= View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN;
        if (isNight()) {
            flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        } else {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        }
        d.setSystemUiVisibility(flags);
    }

    /**
     * 输入法避让：edge-to-edge（LAYOUT_FULLSCREEN）下 adjustResize 会失效，
     * 键盘弹出直接覆盖底部输入框。这里监听窗口可视区变化，把键盘高度折算成
     * 内容根容器底部 padding，使 ScrollView 被压缩、输入框可滚动到键盘上方。
     * 全版本兼容（API 21+），键盘收起自动恢复。
     */
    public static void applyKeyboardInsets(final Activity a, final View contentRoot) {
        final View rootV = contentRoot.getRootView();
        rootV.getViewTreeObserver().addOnGlobalLayoutListener(new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
            @Override public void onGlobalLayout() {
                android.graphics.Rect r = new android.graphics.Rect();
                rootV.getWindowVisibleDisplayFrame(r);
                int kb = rootV.getHeight() - r.bottom;
                int pad = Math.max(0, kb);
                contentRoot.setPadding(contentRoot.getPaddingLeft(), contentRoot.getPaddingTop(),
                        contentRoot.getPaddingRight(), pad);
            }
        });
    }

    /** 状态栏高度（px），用于给根布局顶部留出避让间距 */
    public static int statusBarHeight(Context c) {
        int resId = c.getResources().getIdentifier("status_bar_height", "dimen", "android");
        if (resId > 0) return c.getResources().getDimensionPixelSize(resId);
        return (int) (24 * c.getResources().getDisplayMetrics().density);
    }

    // ================= 统一控件工厂（底层 UI 风格重构） =================
    private static int dp(Context c, int v) {
        return (int) android.util.TypedValue.applyDimension(
                android.util.TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics());
    }

    /** 公开 dp 换算：供页面按令牌构造 LayoutParams */
    public static int dpH(Context c, int v) {
        return dp(c, v);
    }

    /** 页面背景：垂直柔和渐变（顶端与底部各掺一点主色），比纯色更有层次 */
    public static android.graphics.drawable.Drawable pageBackground(Context c) {
        // 透明 UI 的底：左上角染主色、右下角染第二色，卡片半透明压上去才有"玻璃浮在光晕上"的层次
        return new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                new int[]{
                        bg(),
                        blend(bg(), accent(), isNight() ? 0.26f : 0.16f),
                        bg(),
                        blend(bg(), accent2(), isNight() ? 0.20f : 0.12f)
                });
    }

    /** 主色渐变（略压深的 accent → accent2）：保证白字按钮对比度，同时保留樱粉紫调 */
    public static int gradStart() { return blend(accent(), isNight() ? 0xFF101426 : 0xFFF7F9FF, isNight() ? 0.16f : 0.06f); }
    public static int gradEnd()   { return blend(accent2(), isNight() ? 0xFF1A2340 : 0xFFEAF0FF, isNight() ? 0.18f : 0.05f); }

    public static android.graphics.drawable.GradientDrawable grad(Context c, int radiusDp, int stroke) {
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                new int[]{gradStart(), gradEnd()});
        g.setCornerRadius(dp(c, radiusDp));
        // 描边全局取消
        return g;
    }

    /** 柔和渐变（极浅主色 → 卡片色），用于提示条、高亮块 */
    public static android.graphics.drawable.GradientDrawable gradSoft(Context c, int radiusDp) {
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                new int[]{accentSoft(), card()});
        g.setCornerRadius(dp(c, radiusDp));
        // 描边全局取消
        return g;
    }

    /**
     * 底部固定操作栏：亚克力玻璃条 —— 半透明渐变 + 只有上方两角大圆角，
     * 让下方的页面底色从栏体透出来，不再是实心白块。
     */
    public static android.graphics.drawable.GradientDrawable bottomBarBackground(Context c) {
        P p = palette();
        // 栏体压在内容之上，透明度必须够低才能看见内容从下面滑过（日 80%→72%，夜 74%→67%）
        int top = withAlpha(blend(blend(p.card, 0xFFFFFFFF, 0.08f), p.accent, 0.05f), isNight() ? 198 : 212);
        int bottom = withAlpha(blend(p.card, isNight() ? 0xFF07090E : 0xFFCBD6E9, isNight() ? 0.32f : 0.18f),
                isNight() ? 178 : 192);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, new int[]{top, bottom});
        float r = dp(c, R_LG);
        g.setCornerRadii(new float[]{r, r, r, r, r, r, r, r});
        return g;
    }

    /**
     * 全局浮动玻璃条（底部操作栏 / 输入栏统一组件）：
     * 亚克力玻璃底 + 大圆角 + 统一内边距，四周外边距由 {@link #barLp} 给出。
     */
    public static LinearLayout floatingBar(Context c, boolean horizontal) {
        LinearLayout b = new LinearLayout(c);
        b.setOrientation(horizontal ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        b.setGravity(Gravity.CENTER_VERTICAL);
        b.setPadding(dp(c, 14), dp(c, 10), dp(c, 14), dp(c, 12));
        b.setBackground(bottomBarBackground(c));
        b.setElevation(0);
        return b;
    }

    /** 浮动条状态：玻璃底、采样源、待刷新任务（弱引用，避免持有 Activity） */
    private static final java.util.WeakHashMap<View, Object[]> BAR_STATE = new java.util.WeakHashMap<>();
    private static final java.util.WeakHashMap<View, Boolean> BLUR_HOOKED = new java.util.WeakHashMap<>();

    /** 指定该浮动条背后的采样内容容器（页面内容区） */
    public static void setBarSource(View bar, View source) {
        if (bar == null || source == null) return;
        Object[] st = BAR_STATE.get(bar);
        if (st == null) {
            st = new Object[]{bar.getBackground(), source, null};
            BAR_STATE.put(bar, st);
        } else {
            st[1] = source;
        }
        final View root = bar.getRootView();
        if (root != null && BLUR_HOOKED.get(root) == null) {
            BLUR_HOOKED.put(root, Boolean.TRUE);
            root.getViewTreeObserver().addOnScrollChangedListener(
                    new ViewTreeObserver.OnScrollChangedListener() {
                        @Override public void onScrollChanged() { refreshAllBars(root); }
                    });
        }
        schedule(bar, st);
        final View fb = bar;
        final Object[] fst = st;
        bar.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override public void onLayoutChange(View v, int l, int t, int r, int b,
                                                 int ol, int ot, int or, int ob) {
                schedule(fb, fst);
            }
        });
    }

    private static void schedule(final View bar, final Object[] st) {
        Runnable old = (st[2] instanceof Runnable) ? (Runnable) st[2] : null;
        if (old != null) bar.removeCallbacks(old);
        Runnable r = new Runnable() {
            @Override public void run() { renderBlur(bar, st); }
        };
        st[2] = r;
        bar.postDelayed(r, 40);
    }

    private static void refreshAllBars(View root) {
        if (!(root instanceof ViewGroup)) return;
        walk(root);
    }

    private static void walk(View v) {
        Object[] st = BAR_STATE.get(v);
        if (st != null) schedule(v, st);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) walk(g.getChildAt(i));
        }
    }

    /** 采样栏后区域 → 缩小 → 模糊 → 作为玻璃层的底层（亚克力的关键） */
    private static void renderBlur(View bar, Object[] st) {
        View source = (st[1] instanceof View) ? (View) st[1] : null;
        android.graphics.drawable.Drawable base = (android.graphics.drawable.Drawable) st[0];
        int w = bar.getWidth(), h = bar.getHeight();
        if (source == null || base == null || w <= 0 || h <= 0) return;
        if (!bar.isAttachedToWindow() || !source.isAttachedToWindow()) return;
        int[] bp = new int[2], sp = new int[2];
        bar.getLocationInWindow(bp);
        source.getLocationInWindow(sp);
        int ox = bp[0] - sp[0], oy = bp[1] - sp[1];
        float scale = 0.16f;
        int bw = Math.max(1, (int) (w * scale)), bh = Math.max(1, (int) (h * scale));
        try {
            Bitmap small = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
            android.graphics.Canvas cv = new android.graphics.Canvas(small);
            cv.scale(scale, scale);
            cv.translate(-ox, -oy);
            source.draw(cv);
            final Bitmap blurred = boxBlur(small, 2);
            final float radius = dp(bar.getContext(), R_LG);
            android.graphics.drawable.Drawable rb = new android.graphics.drawable.Drawable() {
                final android.graphics.Paint paint = new android.graphics.Paint(
                        android.graphics.Paint.ANTI_ALIAS_FLAG | android.graphics.Paint.FILTER_BITMAP_FLAG);
                @Override public void draw(android.graphics.Canvas canvas) {
                    android.graphics.Rect b = getBounds();
                    if (b.isEmpty()) return;
                    android.graphics.RectF rf = new android.graphics.RectF(b);
                    android.graphics.Path path = new android.graphics.Path();
                    path.addRoundRect(rf, radius, radius, android.graphics.Path.Direction.CW);
                    canvas.save();
                    canvas.clipPath(path);
                    canvas.drawBitmap(blurred, null, rf, paint);
                    canvas.restore();
                }
                @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
                @Override public void setColorFilter(android.graphics.ColorFilter cf) { paint.setColorFilter(cf); }
                @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
            };
            bar.setBackground(new android.graphics.drawable.LayerDrawable(
                    new android.graphics.drawable.Drawable[]{rb, base}));
        } catch (Throwable t) {
            AppLog.log(bar.getContext(), AppLog.UI, "玻璃栏背景模糊失败：" + t);
        }
    }

    public static LinearLayout.LayoutParams barLp(Context c) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.leftMargin = dp(c, 12);
        lp.rightMargin = dp(c, 12);
        lp.topMargin = dp(c, 6);
        lp.bottomMargin = dp(c, 10);
        return lp;
    }

    /** 卡片容器：卡片底 + 1dp 描边 + 轻阴影 + 大内边距，页面里做"块"的基本单元 */
    public static LinearLayout cardBox(Context c) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(glass(c, R_MD));
        box.setPadding(dp(c, SP_MD), dp(c, SP_MD), dp(c, SP_MD), dp(c, SP_MD));
        box.setElevation(0);
        return box;
    }

    /** 分隔线：1dp 细线，用于卡片内部与区块之间 */
    public static View divider(Context c) {
        View v = new View(c);
        v.setBackgroundColor(line());
        v.setLayoutParams(new LinearLayout.LayoutParams(-1, Math.max(1, dp(c, 1))));
        return v;
    }

    /** 小标签（状态 / 分类）：极浅主色底 + 主色字 */
    public static TextView pill(Context c, String label) {
        TextView t = new TextView(c);
        t.setText(label);
        t.setTextSize(fs(11.5f));
        t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        t.setTextColor(accent());
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(c, 10), dp(c, 4), dp(c, 10), dp(c, 4));
        t.setBackground(bg(c, withAlpha(accentSoft(), isNight() ? 190 : 215), R_LG, 0));
        return t;
    }

    /**
     * 通用圆角背景。只要填充色是卡片色，就自动升级成亚克力玻璃渐变，
     * 这样全 App 任何直接用 bg(card(), ...) 的地方都天然是玻璃，不必逐页改。
     */
    public static android.graphics.drawable.GradientDrawable bg(Context c, int fill, int radiusDp, int stroke) {
        if (fill == card()) return glass(c, radiusDp);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(c, radiusDp));
        // 描边全局取消：不再画 1px 边框

        return g;
    }

    /** 主按钮：樱粉→紫渐变、白字、大圆角、统一高度 */
    public static Button btnAccent(Context c, String label) {
        Button b = new Button(c);
        b.setText(label);
        b.setTextColor(ON_GRAD);
        b.setTextSize(fs(15));
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        b.setGravity(Gravity.CENTER);
        b.setBackground(grad(c, R_MD, 0));
        b.setMinimumHeight(dp(c, H_BTN));
        b.setPadding(dp(c, SP_MD), 0, dp(c, SP_MD), 0);
        b.setAllCaps(false);
        b.setElevation(0);
        return b;
    }

    /** 次按钮：卡片底 + 描边，统一次级操作 */
    public static Button btnGhost(Context c, String label) {
        Button b = new Button(c);
        b.setText(label);
        b.setTextColor(text());
        b.setTextSize(fs(14));
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        b.setGravity(Gravity.CENTER);
        // 副按钮：主色淡染的玻璃芯片，压在玻璃条上也能分清层级（此前 glassSoft 叠 glass 几乎看不见）
        b.setBackground(bg(c, withAlpha(blend(card(), accent(), isNight() ? 0.22f : 0.14f),
                isNight() ? 168 : 205), R_MD, 0));
        b.setStateListAnimator(null);
        b.setElevation(0);
        b.setMinimumHeight(dp(c, H_BTN));
        b.setPadding(dp(c, SP_MD), 0, dp(c, SP_MD), 0);
        b.setAllCaps(false);
        b.setElevation(0);
        return b;
    }

    /** 小胶囊 chip（快捷选项 / 状态标签） */
    public static TextView chip(Context c, String label) {
        TextView t = new TextView(c);
        t.setText(label);
        t.setTextSize(fs(12));
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(c, SP_MD), 0, dp(c, SP_MD), 0);
        t.setMinHeight(dp(c, H_CHIP));
        t.setBackground(bg(c, card(), R_LG, card()));
        return t;
    }

    /** 输入框：大高度、大圆角、内边距舒适 */
    public static EditText input(Context c, String hint, int minLines) {
        EditText et = new EditText(c);
        et.setHint(hint);
        et.setHintTextColor(blend(card(), text(), 0.45f));
        et.setTextColor(text());
        et.setTextSize(fs(15));
        et.setPadding(dp(c, SP_MD), dp(c, 16), dp(c, SP_MD), dp(c, 16));
        et.setBackground(bg(c, card(), R_MD, card()));
        if (minLines > 1) {
            et.setSingleLine(false);
            et.setMinLines(minLines);
            et.setGravity(Gravity.TOP | Gravity.START);
        } else {
            et.setSingleLine(true);
            et.setMinimumHeight(dp(c, H_INPUT));
            et.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        }
        return et;
    }

    /** 节标题：左侧渐变短竖条 + 加粗标题，区块界限一目了然 */
    public static TextView section(Context c, String s) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextColor(text());
        t.setTextSize(fs(13.5f));
        t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        t.setCompoundDrawablePadding(dp(c, 8));
        android.graphics.drawable.GradientDrawable bar = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{accent(), accent2()});
        bar.setCornerRadius(dp(c, 3));
        bar.setSize(dp(c, 4), dp(c, 15));
        t.setCompoundDrawablesWithIntrinsicBounds(bar, null, null, null);
        return t;
    }

    /** 统一页面头部：圆角返回键 + 加粗标题，全局风格一致 */
    public static LinearLayout pageHeader(Context c, String title, View.OnClickListener onBack) {
        return pageHeader(c, title, null, onBack);
    }

    /** 统一页面头部（带副标题）：返回键 + 标题 + 小字说明 */
    public static LinearLayout pageHeader(Context c, String title, String subtitle, View.OnClickListener onBack) {
        LinearLayout h = new LinearLayout(c);
        h.setOrientation(LinearLayout.HORIZONTAL);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.setPadding(dp(c, SP_MD), dp(c, 14), dp(c, SP_MD), dp(c, 12));
        // 头部保持透明：与状态栏连成一片，不再出现横扫屏幕的白条

        // 返回按钮
        TextView back = new TextView(c);
        back.setText("←");
        back.setTextSize(fs(16));
        back.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        back.setTextColor(text());
        back.setGravity(Gravity.CENTER);
        back.setBackground(glassSoft(c, R_SM));
        back.setOnClickListener(onBack);
        h.addView(back, new LinearLayout.LayoutParams(dp(c, 40), dp(c, 40)));

        // 标题 / 副标题
        LinearLayout tbox = new LinearLayout(c);
        tbox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -2, 1f);
        tlp.leftMargin = dp(c, 12);
        h.addView(tbox, tlp);

        TextView t = new TextView(c);
        t.setText(title);
        t.setTextColor(text());
        t.setTextSize(fs(19));
        t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        t.setLetterSpacing(0.04f);
        t.setMaxLines(1);
        t.setEllipsize(TextUtils.TruncateAt.END);
        tbox.addView(t);

        if (subtitle != null && !subtitle.isEmpty()) {
            TextView st = new TextView(c);
            st.setText(subtitle);
            st.setTextColor(sub());
            st.setTextSize(fs(11));
            st.setMaxLines(1);
            st.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, -2);
            slp.topMargin = dp(c, 3);
            tbox.addView(st, slp);
        }

        return h;
    }

    /** 全局统一所有按钮样式：遍历 ViewGroup 里的所有 Button，统一圆角、颜色、高度 */
    public static void unifyButtons(ViewGroup root) {
        if (root == null) return;
        int count = root.getChildCount();
        for (int i = 0; i < count; i++) {
            View child = root.getChildAt(i);
            if (child instanceof Button) {
                Button b = (Button) child;
                // Tag 标记为 keepStyle 的按钮（如危险操作红色按钮）保留自定义配色
                if (b.getTag() != null && "keepStyle".equals(b.getTag().toString())) continue;
                // 判断是否是主按钮（背景是强调色）
                boolean isAccent = isAccentButton(b);
                if (isAccent) {
                    b.setBackground(grad(root.getContext(), R_MD, 0));
                    b.setTextColor(ON_GRAD);
                } else {
                    b.setBackground(bg(root.getContext(), card(), R_MD, card()));
                    b.setTextColor(text());
                }
                b.setAllCaps(false);
                b.setStateListAnimator(null);
                b.setElevation(0);
                b.setMinimumHeight(dp(root.getContext(), H_BTN));
            } else if (child instanceof ViewGroup) {
                unifyButtons((ViewGroup) child);
            }
        }
    }

    private static boolean isAccentButton(Button b) {
        try {
            // 简单判断：如果按钮文字是常见的主操作关键词，就当主按钮（先去掉空格，"登 录" 也能命中）
            String t = b.getText().toString().replaceAll("\\s+", "");
            return t.contains("提交") || t.contains("生成") || t.contains("登录")
                || t.contains("注册") || t.contains("保存") || t.contains("确认")
                || t.contains("开始") || t.contains("发送") || t.contains("AI")
                || t.contains("下一步") || t.contains("完成") || t.contains("应用")
                || t.contains("导出") || t.contains("继续");
        } catch (Exception e) {
            return false;
        }
    }
}
