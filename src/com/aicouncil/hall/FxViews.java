package com.aicouncil.hall;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;

/** 纯 Java 灵动特效合集：撒花庆祝、横幅流光扫光、三点打字跳动。 */
public class FxViews {

    // ================= 撒花庆祝 =================

    public static class ConfettiView extends View {
        private static class P {
            float x, y, vx, vy, w, h, angle, va; int color; boolean rect;
        }
        private final P[] ps = new P[80];
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private long startTime;
        private final int[] palette = {0xFFFFD166, 0xFF06D6A0, 0xFF4CC9F0, 0xFFF72585, 0xFF8B5CF6, 0xFFFF7B54, 0xFF3B82F6};

        public ConfettiView(Context c) {
            super(c);
            startTime = System.currentTimeMillis();
            int W = 1080;
            for (int i = 0; i < ps.length; i++) {
                P p = new P();
                p.x = (float) (Math.random() * W);
                p.y = (float) (-Math.random() * 600 - 20);
                p.vx = (float) ((Math.random() - 0.5) * 6);
                p.vy = 7f + (float) (Math.random() * 12f);
                p.w = 10f + (float) (Math.random() * 14f);
                p.h = 6f + (float) (Math.random() * 10f);
                p.angle = (float) (Math.random() * 360);
                p.va = (float) ((Math.random() - 0.5) * 14);
                p.color = palette[i % palette.length];
                p.rect = i % 4 != 0;
                ps[i] = p;
            }
            setClickable(false);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            long el = System.currentTimeMillis() - startTime;
            if (el > 2100) {
                if (getParent() instanceof ViewGroup) ((ViewGroup) getParent()).removeView(this);
                return;
            }
            int w = getWidth();
            float scale = w > 0 ? w / 1080f : 1f;
            canvas.save();
            canvas.scale(scale, scale * 1.6f);
            float alphaFactor = el > 1300 ? (1f - (el - 1300) / 800f) : 1f;
            for (P p : ps) {
                p.x += p.vx; p.y += p.vy; p.vy = Math.min(p.vy + 0.28f, 20f);
                p.vx *= 0.99f; p.angle += p.va;
                paint.setColor(p.color);
                paint.setAlpha((int) (255 * Math.max(0, alphaFactor)));
                canvas.save();
                canvas.translate(p.x, p.y);
                canvas.rotate(p.angle);
                if (p.rect) canvas.drawRect(-p.w / 2, -p.h / 2, p.w / 2, p.h / 2, paint);
                else canvas.drawCircle(0, 0, p.w / 2.4f, paint);
                canvas.restore();
            }
            canvas.restore();
            postInvalidateOnAnimation();
        }
    }

    public static void burst(final Activity activity) {
        if (activity == null) return;
        activity.runOnUiThread(new Runnable() {
            @Override public void run() {
                try {
                    ViewGroup root = (ViewGroup) activity.findViewById(android.R.id.content);
                    ConfettiView v = new ConfettiView(activity);
                    root.addView(v, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                } catch (Throwable ignored) { }
            }
        });
    }

    // ================= 流光扫光 =================

    public static class ShimmerView extends View {
        private long startMs = System.currentTimeMillis();
        private final ValueAnimator anim;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clip = new Path();

        public ShimmerView(Context context) {
            super(context);
            anim = ValueAnimator.ofFloat(0f, 1f);
            anim.setDuration(2800);
            anim.setRepeatCount(ValueAnimator.INFINITE);
            anim.setInterpolator(new LinearInterpolator());
            anim.start();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (!isShown()) return;
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            clip.reset();
            clip.addRoundRect(new RectF(0, 0, w, h), Ui.dp(20), Ui.dp(20), Path.Direction.CW);
            canvas.save();
            canvas.clipPath(clip);
            float progress = anim.getAnimatedFraction();
            // 高光带在大部分时间处于屏幕外，形成间歇性扫光
            float bandW = w * 0.45f;
            float cx = -bandW + (w + bandW * 2) * progress;
            LinearGradient lg = new LinearGradient(cx - bandW, 0, cx + bandW, h * 0.55f,
                    new int[]{Color.TRANSPARENT, 0x2BFFFFFF, 0x45FFFFFF, 0x2BFFFFFF, Color.TRANSPARENT},
                    new float[]{0f, 0.32f, 0.5f, 0.68f, 1f}, Shader.TileMode.CLAMP);
            paint.setShader(lg);
            canvas.drawRect(0, 0, w, h, paint);
            paint.setShader(null);
            canvas.restore();
            postInvalidateOnAnimation();
        }
    }

    // ================= 三点打字跳动 =================

    public static class TypingDotsView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        public TypingDotsView(Context context) {
            super(context);
            paint.setColor(Ui.ACCENT);
        }
        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            long t = System.currentTimeMillis();
            float r = Ui.dp(3.2f);
            float baseY = h * 0.62f;
            for (int i = 0; i < 3; i++) {
                float phase = ((t - i * 160L) % 900L + 900L) % 900L / 900f;
                float lift = phase < 0.35f ? (float) Math.sin(phase / 0.35f * Math.PI) : 0f;
                canvas.drawCircle(w * 0.22f + i * w * 0.28f, baseY - lift * r * 2.4f, r, paint);
            }
            postInvalidateOnAnimation();
        }
    }
}
