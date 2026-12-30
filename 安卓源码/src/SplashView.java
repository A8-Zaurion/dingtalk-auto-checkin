package cn.local.ninebell;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;
import android.view.animation.LinearInterpolator;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 原生 Canvas 物理碎裂开场动效视图：
 * 校徽与钉钉无框对撞 -> 撞击瞬间真实切碎为约 32 块不规则图标碎片带旋转与重力炸飞 ->
 * 干净无框主图标弹性浮现 + 轻度柔焦「权威」底纹 + 标语与 GitHub 开源地址 -> 丝滑淡出进入主界面。
 */
public final class SplashView extends View {
    private static final float IMPACT = 0.96f;
    private static final float FADE_START = 2.65f;
    private static final float TOTAL = 3.10f;

    private final boolean dark;
    private final Runnable onFinish;
    private final Bitmap bmpZjsu, bmpDing, bmpQw, bmpHero;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<Shard> shards = new ArrayList<>();
    private final Path clipPath = new Path();
    private final Rect srcRect = new Rect();
    private final RectF dstRect = new RectF();

    private ValueAnimator animator;
    private float elapsed;
    private boolean built, finished;

    private static final class Shard {
        final Bitmap bmp;
        final Rect src;
        final float dw, dh, x0, y0, vx, vy, g, rot0, vrot, life;
        final float[] px, py;

        Shard(Bitmap bmp, Rect src, float dw, float dh, float x0, float y0,
              float vx, float vy, float g, float rot0, float vrot, float life, float[] px, float[] py) {
            this.bmp = bmp;
            this.src = src;
            this.dw = dw;
            this.dh = dh;
            this.x0 = x0;
            this.y0 = y0;
            this.vx = vx;
            this.vy = vy;
            this.g = g;
            this.rot0 = rot0;
            this.vrot = vrot;
            this.life = life;
            this.px = px;
            this.py = py;
        }
    }

    public SplashView(Context context, boolean dark, Runnable onFinish) {
        super(context);
        this.dark = dark;
        this.onFinish = onFinish;
        bmpZjsu = BitmapFactory.decodeResource(getResources(), R.drawable.badge_zjsu);
        bmpDing = BitmapFactory.decodeResource(getResources(), R.drawable.badge_ding);
        bmpQw = BitmapFactory.decodeResource(getResources(), R.drawable.bg_quanwei);
        bmpHero = BitmapFactory.decodeResource(getResources(), R.drawable.hero_icon);
        setOnClickListener(v -> finishNow());
    }

    public void start() {
        animator = ValueAnimator.ofFloat(0f, TOTAL);
        animator.setDuration((long) (TOTAL * 1000));
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(a -> {
            elapsed = (float) a.getAnimatedValue();
            if (elapsed >= TOTAL) {
                finishNow();
            } else {
                invalidate();
            }
        });
        animator.start();
    }

    private void finishNow() {
        if (finished) return;
        finished = true;
        if (animator != null) animator.cancel();
        if (onFinish != null) onFinish.run();
    }

    @Override protected void onDetachedFromWindow() {
        if (animator != null) animator.cancel();
        super.onDetachedFromWindow();
    }

    private float dp(float v) { return v * getResources().getDisplayMetrics().density; }

    private void buildShards(float cx, float cy, float badgeSize) {
        shards.clear();
        Random rnd = new Random(20261230L);
        addIconShards(bmpZjsu, -1f, cx, cy, badgeSize, rnd);
        addIconShards(bmpDing, +1f, cx, cy, badgeSize, rnd);
        built = true;
    }

    private void addIconShards(Bitmap bmp, float side, float cx, float cy, float badgeSize, Random rnd) {
        if (bmp == null) return;
        int grid = 4;
        float half = badgeSize / 2f;
        int sw = bmp.getWidth() / grid;
        int sh = bmp.getHeight() / grid;
        float dw = badgeSize / grid;
        float dh = badgeSize / grid;

        for (int r = 0; r < grid; r++) {
            for (int c = 0; c < grid; c++) {
                float lx = (c + 0.5f) * dw - half;
                float ly = (r + 0.5f) * dh - half;
                if (Math.hypot(lx, ly) > half * 1.05f) continue;

                float ox = cx + side * dp(22) + lx;
                float oy = cy + ly;
                double ang = Math.atan2(ly + (rnd.nextFloat() - 0.5f) * dp(34),
                        side * dp(28) + lx + (rnd.nextFloat() - 0.5f) * dp(28));
                float speed = dp(220 + rnd.nextFloat() * 440);
                float vx = (float) (Math.cos(ang) * speed);
                float vy = (float) (Math.sin(ang) * speed) - dp(80 + rnd.nextFloat() * 140);
                float g = dp(780 + rnd.nextFloat() * 320);
                float rot0 = (rnd.nextFloat() - 0.5f) * 18f;
                float vrot = (rnd.nextFloat() - 0.5f) * 780f;
                float life = 0.72f + rnd.nextFloat() * 0.45f;

                float pad = 0.56f;
                float[] px = {
                        -dw * (pad + rnd.nextFloat() * 0.12f),
                         dw * (pad + rnd.nextFloat() * 0.12f),
                         dw * (pad + rnd.nextFloat() * 0.15f),
                        -dw * (pad + rnd.nextFloat() * 0.08f)
                };
                float[] py = {
                        -dh * (pad + rnd.nextFloat() * 0.12f),
                        -dh * (pad + rnd.nextFloat() * 0.08f),
                         dh * (pad + rnd.nextFloat() * 0.12f),
                         dh * (pad + rnd.nextFloat() * 0.15f)
                };

                shards.add(new Shard(bmp, new Rect(c * sw, r * sh, (c + 1) * sw, (r + 1) * sh),
                        dw, dh, ox, oy, vx, vy, g, rot0, vrot, life, px, py));
            }
        }
    }

    private static float clamp01(float v) { return v < 0f ? 0f : (v > 1f ? 1f : v); }
    private static float easeOutCubic(float t) { float f = 1f - t; return 1f - f * f * f; }
    private static float easeInQuart(float t) { return t * t * t * t; }
    private static float easeOutBack(float t, float s) {
        float f = t - 1f;
        return 1f + (s + 1f) * f * f * f + s * f * f;
    }

    @Override protected void onDraw(Canvas canvas) {
        int W = getWidth(), H = getHeight();
        if (W == 0 || H == 0) return;
        float cx = W / 2f;
        float cy = H * 0.49f;
        float badgeSize = dp(94);
        if (!built) buildShards(cx, cy, badgeSize);

        float t = elapsed;
        float globalAlpha = t > FADE_START ? (1f - easeOutCubic(clamp01((t - FADE_START) / (TOTAL - FADE_START)))) : 1f;
        setAlpha(globalAlpha);

        // Clean native solid background
        canvas.drawColor(dark ? 0xFF000000 : 0xFFFFFFFF);

        canvas.save();
        if (t >= IMPACT) {
            float dt = t - IMPACT;
            if (dt < 0.28f) {
                float d = (float) Math.pow(1f - dt / 0.28f, 2);
                float sx = (float) Math.sin(dt * 95f) * dp(11) * d;
                float sy = (float) Math.cos(dt * 110f) * dp(8) * d;
                canvas.translate(sx, sy);
            }
        }

        if (t < IMPACT) {
            float lx, rx, sc, rot, alpha = 1f;
            if (t < 0.36f) {
                float p = easeOutCubic(t / 0.36f);
                alpha = clamp01(t / 0.16f);
                lx = dp(-148 + 56 * p);
                rx = dp(148 - 56 * p);
                sc = 0.78f + 0.22f * p;
                rot = (1f - p) * 12f;
            } else if (t < 0.64f) {
                float p = (t - 0.36f) / 0.28f;
                float pull = (float) Math.sin(p * Math.PI * 0.5) * dp(24);
                lx = dp(-92) - pull;
                rx = dp(92) + pull;
                sc = 1f + p * 0.08f;
                rot = -p * 13f;
            } else {
                float p = clamp01((t - 0.64f) / (IMPACT - 0.64f));
                float rush = easeInQuart(p);
                lx = dp(-116 + 88 * rush);
                rx = dp(116 - 88 * rush);
                sc = 1.08f;
                rot = -13f + rush * 32f;
            }
            drawBadge(canvas, bmpZjsu, cx + lx, cy, badgeSize, sc, rot, alpha);
            drawBadge(canvas, bmpDing, cx + rx, cy, badgeSize, sc, -rot, alpha);
        } else {
            float dt = t - IMPACT;

            // 1. Soft-blurred「权威」watermark behind hero icon
            if (bmpQw != null) {
                float qwP = easeOutCubic(clamp01((dt - 0.05f) / 0.52f));
                float qwScale = 1.22f - 0.22f * qwP;
                float qwW = W * 1.18f * qwScale;
                float qwH = qwW * bmpQw.getHeight() / (float) bmpQw.getWidth();
                paint.setAlpha((int) (255 * qwP * (dark ? 0.19f : 0.14f)));
                dstRect.set(cx - qwW / 2f, cy - qwH * 0.52f, cx + qwW / 2f, cy + qwH * 0.48f);
                canvas.drawBitmap(bmpQw, null, dstRect, paint);
                paint.setAlpha(255);
            }

            // 2. Clean borderless hero icon springing out from impact center
            if (bmpHero != null) {
                float icP = clamp01((dt - 0.04f) / 0.48f);
                if (icP > 0f) {
                    float sc = icP < 1f ? easeOutBack(icP, 1.55f) : 1f;
                    float icAlpha = clamp01(icP * 3f);
                    float sz = dp(146) * sc;
                    float rad = dp(32) * sc;
                    dstRect.set(cx - sz / 2f, cy - sz / 2f, cx + sz / 2f, cy + sz / 2f);

                    shadowPaint.setColor(dark ? Color.argb((int) (90 * icAlpha), 0, 0, 0) : Color.argb((int) (26 * icAlpha), 0, 0, 0));
                    RectF sh = new RectF(dstRect);
                    sh.offset(0, dp(6));
                    canvas.drawRoundRect(sh, rad, rad, shadowPaint);

                    canvas.save();
                    clipPath.reset();
                    clipPath.addRoundRect(dstRect, rad, rad, Path.Direction.CW);
                    canvas.clipPath(clipPath);
                    paint.setAlpha((int) (255 * icAlpha));
                    canvas.drawBitmap(bmpHero, null, dstRect, paint);
                    paint.setAlpha(255);
                    canvas.restore();
                }
            }

            // 3. Real shattered icon fragments flying & falling under gravity!
            for (int i = 0; i < shards.size(); i++) {
                Shard s = shards.get(i);
                float p = dt / s.life;
                if (p >= 1f) continue;
                float drag = (float) ((1.0 - Math.exp(-2.8 * dt)) / 2.8);
                float x = s.x0 + s.vx * drag;
                float y = s.y0 + s.vy * drag + 0.5f * s.g * dt * dt;
                float rot = s.rot0 + s.vrot * dt;
                float alpha = p < 0.65f ? 1f : (1f - (p - 0.65f) / 0.35f);

                canvas.save();
                canvas.translate(x, y);
                canvas.rotate(rot);
                clipPath.reset();
                clipPath.moveTo(s.px[0], s.py[0]);
                for (int k = 1; k < s.px.length; k++) clipPath.lineTo(s.px[k], s.py[k]);
                clipPath.close();
                canvas.clipPath(clipPath);
                paint.setAlpha((int) (255 * Math.max(0f, alpha)));
                dstRect.set(-s.dw / 2f, -s.dh / 2f, s.dw / 2f, s.dh / 2f);
                canvas.drawBitmap(s.bmp, s.src, dstRect, paint);
                paint.setAlpha(255);
                canvas.restore();
            }

            // 4. Clean Typography (Top kicker + slogan, Bottom GitHub link)
            textPaint.setTextAlign(Paint.Align.CENTER);

            float kP = easeOutCubic(clamp01((dt - 0.16f) / 0.40f));
            if (kP > 0f) {
                textPaint.setColor(dark ? 0xFFFF453A : 0xFFDC2626);
                textPaint.setAlpha((int) (255 * kP));
                textPaint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
                textPaint.setTextSize(dp(19));
                textPaint.setLetterSpacing(0.10f);
                canvas.drawText("21:00 权威接管", cx, H * 0.19f + (1f - kP) * dp(12), textPaint);
            }

            float slP = easeOutCubic(clamp01((dt - 0.26f) / 0.42f));
            if (slP > 0f) {
                textPaint.setColor(dark ? 0xFFF5F5F7 : 0xFF111827);
                textPaint.setAlpha((int) (255 * slP));
                textPaint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
                textPaint.setTextSize(dp(22));
                textPaint.setLetterSpacing(0.02f);
                canvas.drawText("钉钉打卡，这不轻轻松松？", cx, H * 0.245f + (1f - slP) * dp(14), textPaint);
            }

            float fP = easeOutCubic(clamp01((dt - 0.36f) / 0.42f));
            if (fP > 0f) {
                float baseY = H - dp(62) + (1f - fP) * dp(10);
                textPaint.setLetterSpacing(0f);
                textPaint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
                textPaint.setColor(dark ? 0xFF636366 : 0xFF9CA3AF);
                textPaint.setAlpha((int) (255 * fP));
                textPaint.setTextSize(dp(11.5f));
                canvas.drawText("开源项目见 GitHub", cx, baseY, textPaint);

                textPaint.setColor(dark ? 0xFF98989D : 0xFF6B7280);
                textPaint.setAlpha((int) (255 * fP));
                textPaint.setTextSize(dp(12f));
                canvas.drawText("github.com/A8-Zaurion/dingtalk-auto-checkin", cx, baseY + dp(18), textPaint);
            }
        }

        canvas.restore();
    }

    private void drawBadge(Canvas canvas, Bitmap bmp, float x, float y, float sz, float sc, float rot, float alpha) {
        if (bmp == null || alpha <= 0.01f) return;
        canvas.save();
        canvas.translate(x, y);
        canvas.rotate(rot);
        canvas.scale(sc, sc);
        paint.setAlpha((int) (255 * alpha));
        dstRect.set(-sz / 2f, -sz / 2f, sz / 2f, sz / 2f);
        canvas.drawBitmap(bmp, null, dstRect, paint);
        paint.setAlpha(255);
        canvas.restore();
    }
}
