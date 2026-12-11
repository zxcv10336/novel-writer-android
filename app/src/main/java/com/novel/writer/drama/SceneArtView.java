package com.novel.writer.drama;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

import java.util.Random;

/**
 * 场景画面层：接了生图模型时铺 AI 图（缓慢推镜），没接时按情绪/天气/地点现画插画，
 * 叠加雨/雪/浮尘粒子。移植自文剧工坊 SceneVisual。
 */
class SceneArtView extends View {

    private Bitmap art;
    private String location = "";
    private String mood = "平静";
    private String timeHint = "日间";
    private String weather = "无";

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private long start = SystemClock.uptimeMillis();
    private float[] px, py, pr, pv;
    private static final int PARTICLES = 90;

    SceneArtView(Context ctx) {
        super(ctx);
        setLayerType(LAYER_TYPE_SOFTWARE, null);
        Random r = new Random(7);
        px = new float[PARTICLES];
        py = new float[PARTICLES];
        pr = new float[PARTICLES];
        pv = new float[PARTICLES];
        for (int i = 0; i < PARTICLES; i++) {
            px[i] = r.nextFloat();
            py[i] = r.nextFloat();
            pr[i] = 0.6f + r.nextFloat() * 1.8f;
            pv[i] = 0.04f + r.nextFloat() * 0.12f;
        }
    }

    void bind(Bitmap art, String location, String mood, String timeHint) {
        this.art = art;
        this.location = location == null ? "" : location;
        this.mood = mood == null ? "平静" : mood;
        this.timeHint = timeHint == null ? "日间" : timeHint;
        if (location != null && (location.contains("雨") || location.contains("客栈"))) weather = "雨";
        else if (location != null && location.contains("雪")) weather = "雪";
        else weather = "无";
        start = SystemClock.uptimeMillis();
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        float t = ((SystemClock.uptimeMillis() - start) % 22000) / 22000f;   // 22 秒一轮推镜

        if (art != null) {
            drawArt(c, w, h, t);
        } else {
            drawScene(c, w, h, t);
        }
        drawParticles(c, w, h, t);
        // 上下压暗，保证文字压在上面可读
        paint.setShader(new LinearGradient(0, 0, 0, h,
                new int[]{0xCC05070C, 0x3305070C, 0x9905070C, 0xEE05070C},
                new float[]{0f, 0.32f, 0.72f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, paint);
        paint.setShader(null);
        postInvalidateOnAnimation();
    }

    private void drawArt(Canvas c, int w, int h, float t) {
        float scale = 1.06f + 0.06f * t;
        float dx = (w - w * scale) / 2f;
        float dy = (h - h * scale) / 2f;
        c.drawBitmap(art, null, new RectF(dx, dy, dx + w * scale, dy + h * scale), paint);
    }

    private void drawScene(Canvas c, int w, int h, float t) {
        boolean night = timeHint.contains("夜") || timeHint.contains("黄昏") || timeHint.contains("傍晚") || mood.equals("悲伤");
        int top = night ? 0xFF0B1020 : 0xFF1D2A3A;
        int mid = night ? 0xFF16213A : 0xFF2C4258;
        int bot = night ? 0xFF2A2233 : 0xFF57616B;
        if (mood.equals("温软")) { mid = 0xFF3A2C33; bot = 0xFF6B4A3E; }
        if (mood.equals("冷厉")) { top = 0xFF080C14; mid = 0xFF141C28; bot = 0xFF1F2A36; }

        paint.setShader(new LinearGradient(0, 0, 0, h, new int[]{top, mid, bot},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, paint);
        paint.setShader(null);

        // 月亮 / 太阳
        float mx = w * (0.72f + 0.02f * (float) Math.sin(t * Math.PI * 2));
        float my = h * 0.2f;
        paint.setShader(new RadialGradient(mx, my, w * 0.22f,
                new int[]{0x66FFF6E0, 0x22FFF6E0, 0x00FFF6E0},
                new float[]{0f, 0.4f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(mx, my, w * 0.22f, paint);
        paint.setShader(null);
        paint.setColor(night ? 0xFFF2E9D0 : 0xFFFFF3D6);
        paint.setAlpha(night ? 220 : 150);
        c.drawCircle(mx, my, w * 0.045f, paint);
        paint.setAlpha(255);

        // 远山
        path.reset();
        path.moveTo(0, h * 0.62f);
        path.lineTo(w * 0.18f, h * 0.46f);
        path.lineTo(w * 0.34f, h * 0.58f);
        path.lineTo(w * 0.52f, h * 0.40f);
        path.lineTo(w * 0.72f, h * 0.56f);
        path.lineTo(w, h * 0.44f);
        path.lineTo(w, h);
        path.lineTo(0, h);
        path.close();
        paint.setColor(0xFF0E1520);
        paint.setAlpha(200);
        c.drawPath(path, paint);
        paint.setAlpha(255);

        // 屋檐
        paint.setColor(0xFF090C12);
        path.reset();
        path.moveTo(-w * 0.1f, h * 0.30f);
        path.lineTo(w * 1.1f, h * 0.22f);
        path.lineTo(w * 1.1f, h * 0.30f);
        path.lineTo(-w * 0.1f, h * 0.38f);
        path.close();
        c.drawPath(path, paint);
        c.drawRect(0, h * 0.26f, w * 0.10f, h, paint);
        c.drawRect(w * 0.90f, h * 0.26f, w, h, paint);

        // 亮着的窗
        float wx = w * 0.24f, wy = h * 0.52f, ww = w * 0.16f, wh = h * 0.2f;
        paint.setShader(new RadialGradient(wx + ww / 2, wy + wh / 2, ww * 1.6f,
                new int[]{0x88FFC46B, 0x33FFC46B, 0x00FFC46B},
                new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(wx + ww / 2, wy + wh / 2, ww * 1.6f, paint);
        paint.setShader(null);
        paint.setColor(mood.equals("温软") ? 0xFFFFD79A : 0xFFE8B976);
        c.drawRect(wx, wy, wx + ww, wy + wh, paint);
        paint.setColor(0xFF090C12);
        c.drawRect(wx + ww * 0.46f, wy, wx + ww * 0.54f, wy + wh, paint);
        c.drawRect(wx, wy + wh * 0.46f, wx + ww, wy + wh * 0.54f, paint);

        // 挂灯
        for (int i = 0; i < 2; i++) {
            float lx = w * (0.62f + i * 0.18f);
            float ly = h * 0.33f + i * h * 0.05f;
            paint.setShader(new RadialGradient(lx, ly, w * 0.10f,
                    new int[]{0x77FF9B52, 0x22FF9B52, 0x00FF9B52},
                    new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
            c.drawCircle(lx, ly, w * 0.10f, paint);
            paint.setShader(null);
            paint.setColor(0xFFE86F3F);
            c.drawCircle(lx, ly, w * 0.018f, paint);
        }

        // 人物剪影
        paint.setColor(0xFF05070A);
        float bx = w * 0.58f;
        float by = h * 0.86f;
        c.drawCircle(bx, by - h * 0.14f, w * 0.032f, paint);
        path.reset();
        path.moveTo(bx - w * 0.05f, by);
        path.lineTo(bx - w * 0.035f, by - h * 0.11f);
        path.lineTo(bx + w * 0.035f, by - h * 0.11f);
        path.lineTo(bx + w * 0.05f, by);
        path.close();
        c.drawPath(path, paint);

        // 地面反光
        paint.setShader(new LinearGradient(0, h * 0.84f, 0, h,
                new int[]{0x33314A60, 0x66D9A268}, new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, h * 0.84f, w, h, paint);
        paint.setShader(null);
    }

    private void drawParticles(Canvas c, int w, int h, float t) {
        if ("无".equals(weather) && !mood.equals("悲伤")) return;
        boolean rain = "雨".equals(weather);
        boolean snow = "雪".equals(weather);
        paint.setStrokeWidth(2f);
        for (int i = 0; i < PARTICLES; i++) {
            float x = (px[i] + (rain ? 0.06f : 0.02f) * t * 10) % 1f;
            float y = (py[i] + pv[i] * t * 12) % 1f;
            if (rain) {
                paint.setColor(0x55BFD8E8);
                c.drawLine(x * w, y * h, x * w - w * 0.008f, y * h + h * 0.03f, paint);
            } else if (snow) {
                paint.setColor(0x66FFFFFF);
                c.drawCircle(x * w, y * h, pr[i] * 1.4f, paint);
            } else {
                paint.setColor(0x33FFFFFF);
                c.drawCircle(x * w, y * h, pr[i] * 0.8f, paint);
            }
        }
    }

    static Bitmap decode(String path) {
        if (path == null) return null;
        try {
            return android.graphics.BitmapFactory.decodeFile(path);
        } catch (Exception e) {
            return null;
        }
    }

    void clearArt() {
        art = null;
        invalidate();
    }
}