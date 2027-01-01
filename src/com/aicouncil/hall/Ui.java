package com.aicouncil.hall;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 原生 UI 工具：系统跟随配色（Material You / 深浅色）、灵动弹性按键、圆角背景、涟漪、控件工厂。 */
public class Ui {

    public static float DENSITY = 2f;

    // 运行时动态配色字段（非 final，切换系统主题时由 applyTheme 更新）
    public static int BG = 0xFF0B0F1A;
    public static int CARD = 0xFF131A2B;
    public static int CARD2 = 0xFF1C2538;
    public static int FIELD = 0xFF0E1526;
    public static int LINE = 0xFF232D45;
    public static int TEXT = 0xFFF1F5F9;
    public static int SUB = 0xFF9AA8BF;
    public static int MUTED = 0xFF68758D;
    public static int ACCENT = 0xFF6C8CFF;
    public static int ACCENT2 = 0xFF9D7BFF;
    public static int GREEN = 0xFF34D399;
    public static int AMBER = 0xFFFBBF24;
    public static int RED = 0xFFF87171;
    public static int GOLD = 0xFFFBBF24;

    // 按钮与组件专用动态色
    public static int BTN_C1 = 0xFF5B7CFF;
    public static int BTN_C2 = 0xFF8B5CF6;
    public static int BTN_P_C1 = 0xFF5B7CFF;
    public static int BTN_P_C2 = 0xFF4C6BEF;
    public static int BTN_GHOST_BG = 0xFF1A2236;
    public static int BTN_GHOST_FG = 0xFFA5B4FC;
    public static int BTN_GHOST_LINE = 0xFF2B3755;
    public static int NAV_BG = 0xFF101625;
    public static boolean DARK = true;

    public static final int[] ACCENT_PRESETS = {
            0xFF5B7CFF, 0xFF10B981, 0xFFF59E0B, 0xFFEC4899, 0xFF06B6D4, 0xFF8B5CF6, 0xFFEF4444
    };
    private static final int[] ACCENT_PRESETS2 = {
            0xFF9D7BFF, 0xFF34D399, 0xFFEC4899, 0xFF8B5CF6, 0xFF6366F1, 0xFFEC4899, 0xFFF59E0B
    };

    public static void applyTheme(Context ctx) {
        if (ctx == null) return;
        DENSITY = ctx.getResources().getDisplayMetrics().density;
        if (DENSITY <= 0) DENSITY = 2f;

        SharedPreferences sp = ctx.getSharedPreferences("ui_theme_prefs", 0);
        int mode = sp.getInt("mode", 0); // 0 跟随系统 1 深色 2 浅色
        int night = ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        DARK = mode == 1 || (mode == 0 && night == Configuration.UI_MODE_NIGHT_YES);

        boolean dynamic = sp.getBoolean("dynamic", true) && Build.VERSION.SDK_INT >= 31;
        int override = sp.getInt("accent", 0);
        ACCENT_PRESETS_IDX = -1;

        int aStrong, aSoft, c2, neutral10, neutral50, neutral100, neutral800, neutral900, neutral2_700, neutral2_800;
        if (dynamic) {
            try {
                aStrong = ctx.getColor(android.R.color.system_accent1_600);
                aSoft = ctx.getColor(DARK ? android.R.color.system_accent1_300 : android.R.color.system_accent1_600);
                c2 = ctx.getColor(DARK ? android.R.color.system_accent1_200 : android.R.color.system_accent1_700);
                neutral10 = ctx.getColor(android.R.color.system_neutral1_10);
                neutral50 = ctx.getColor(android.R.color.system_neutral1_50);
                neutral100 = ctx.getColor(android.R.color.system_neutral1_100);
                neutral800 = ctx.getColor(android.R.color.system_neutral1_800);
                neutral900 = ctx.getColor(android.R.color.system_neutral1_900);
                neutral2_700 = ctx.getColor(android.R.color.system_neutral2_700);
                neutral2_800 = ctx.getColor(android.R.color.system_neutral2_800);
                applyPaletteFrom(darkPair(aStrong, aSoft), c2, neutral10, neutral50, neutral100, neutral800, neutral900, neutral2_700, neutral2_800, true);
                return;
            } catch (Exception ignored) { }
        }

        if (override != 0) {
            ACCENT_PRESETS_IDX = 0;
            int idx = findPresetIndex(override);
            if (idx >= 0) ACCENT_PRESETS_IDX = idx;
            aStrong = override;
            aSoft = DARK ? blend(override, 0xFFFFFFFF, 0.25f) : blend(override, 0xFF000000, 0.12f);
            c2 = DARK ? ACCENT_PRESETS2[Math.max(0, ACCENT_PRESETS_IDX)] : blend(ACCENT_PRESETS2[Math.max(0, ACCENT_PRESETS_IDX)], 0xFF000000, 0.1f);
            neutral10 = 0xFFFFFFFF; neutral50 = 0xFFF4F6FC; neutral100 = 0xFFEDF0F9;
            neutral800 = 0xFF1E2638; neutral900 = 0xFF0E1320; neutral2_700 = 0xFF28334D; neutral2_800 = 0xFF192234;
            applyPaletteFrom(new int[]{aStrong, aSoft}, c2, neutral10, neutral50, neutral100, neutral800, neutral900, neutral2_700, neutral2_800, false);
            return;
        }

        // 默认品牌配色
        aStrong = 0xFF5B7CFF; aSoft = DARK ? 0xFF8FA8FF : 0xFF4F6BFF; c2 = 0xFF8B5CF6;
        neutral10 = 0xFFFFFFFF; neutral50 = 0xFFF3F5FB; neutral100 = 0xFFEBEFF9;
        neutral800 = 0xFF1C253B; neutral900 = 0xFF0B101C; neutral2_700 = 0xFF2A3654; neutral2_800 = 0xFF172033;
        applyPaletteFrom(new int[]{aStrong, aSoft}, c2, neutral10, neutral50, neutral100, neutral800, neutral900, neutral2_700, neutral2_800, false);
    }

    private static int ACCENT_PRESETS_IDX = -1;

    private static int[] darkPair(int strong, int soft) { return new int[]{strong, soft}; }

    private static int findPresetIndex(int color) {
        for (int i = 0; i < ACCENT_PRESETS.length; i++) if (ACCENT_PRESETS[i] == color) return i;
        return -1;
    }

    private static void applyPaletteFrom(int[] pair, int c2, int n10, int n50, int n100, int n800, int n900, int n2700, int n2800, boolean materialYou) {
        ACCENT = pair[1];
        ACCENT2 = c2;
        BTN_P_C1 = blend(pair[0], 0xFFFFFFFF, materialYou ? 0.06f : 0f);
        BTN_P_C2 = pair[0];
        BTN_C1 = blend(pair[0], 0xFFFFFFFF, 0.05f);
        BTN_C2 = DARK ? blend(c2, pair[0], 0.25f) : blend(c2, 0xFF000000, 0.05f);

        if (DARK) {
            BG = blend(n900, pair[0], materialYou ? 0f : 0.03f);
            CARD = blend(n2800, pair[0], materialYou ? 0f : 0.04f);
            CARD2 = blend(n2700, pair[0], 0.04f);
            FIELD = blend(n900, pair[0], 0.06f);
            LINE = blend(CARD2, 0xFFFFFFFF, 0.06f);
            TEXT = 0xFFF3F6FC;
            SUB = 0xFFA8B4C9;
            MUTED = 0xFF74829B;
            GREEN = 0xFF34D399; AMBER = 0xFFFBBF24; RED = 0xFFF87171; GOLD = 0xFFFBBF24;
            NAV_BG = blend(BG, 0xFF000000, 0.2f);
            BTN_GHOST_BG = blend(CARD2, pair[0], 0.1f);
            BTN_GHOST_FG = ACCENT;
            BTN_GHOST_LINE = alpha(ACCENT, 80);
        } else {
            BG = blend(n50, pair[0], materialYou ? 0f : 0.02f);
            CARD = n10;
            CARD2 = blend(n100, pair[0], 0.05f);
            FIELD = blend(n50, pair[0], 0.04f);
            LINE = blend(CARD2, 0xFF000000, 0.07f);
            TEXT = 0xFF151C2E;
            SUB = 0xFF49566E;
            MUTED = 0xFF7A869E;
            GREEN = 0xFF059669; AMBER = 0xFFD97706; RED = 0xFFDC2626; GOLD = 0xFFD97706;
            NAV_BG = CARD;
            BTN_GHOST_BG = blend(pair[0], 0xFFFFFFFF, 0.90f);
            BTN_GHOST_FG = blend(pair[0], 0xFF000000, 0.18f);
            BTN_GHOST_LINE = alpha(pair[0], 75);
        }
    }

    public static int dp(float v) {
        int r = Math.round(v * DENSITY);
        return v > 0 && r == 0 ? 1 : r;
    }

    public static GradientDrawable round(int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    public static GradientDrawable round(int color, float radiusDp, int strokeColor, float strokeDp) {
        GradientDrawable g = round(color, radiusDp);
        g.setStroke(Math.max(1, dp(strokeDp)), strokeColor);
        return g;
    }

    public static GradientDrawable grad(int c1, int c2, float radiusDp) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{c1, c2});
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    public static Drawable gradRipple(int c1, int c2, float radiusDp) {
        GradientDrawable inner = grad(c1, c2, radiusDp);
        inner.setStroke(dp(1), 0x33FFFFFF);
        return new RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), inner, null);
    }

    public static Drawable ripple(int bg, float radiusDp, int rippleColor) {
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), round(bg, radiusDp), null);
    }

    public static Drawable rippleStroke(int bg, float radiusDp, int strokeColor, int rippleColor) {
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), round(bg, radiusDp, strokeColor, 1), null);
    }

    /** 灵动回弹动画：按压缩放回弹 + 透明度呼吸 + 抬升阴影。返回 false 不影响点击与涟漪。 */
    public static void bouncy(final View v) {
        bouncy(v, 0.92f);
    }

    public static void bouncy(final View v, final float scale) {
        v.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View view, MotionEvent event) {
                int action = event.getActionMasked();
                if (action == MotionEvent.ACTION_DOWN) {
                    view.animate().cancel();
                    view.animate().scaleX(scale).scaleY(scale).alpha(0.88f).translationY(dp(1.5f)).translationZ(dp(4))
                            .setDuration(95).start();
                } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    view.animate().cancel();
                    view.animate().scaleX(1f).scaleY(1f).alpha(1f).translationY(0f).translationZ(0)
                            .setDuration(400).setInterpolator(new OvershootInterpolator(2.6f)).start();
                }
                return false;
            }
        });
    }

    public static int blend(int c1, int c2, float ratio) {
        if (ratio < 0) ratio = 0; if (ratio > 1) ratio = 1;
        int r = (int) (Color.red(c1) * (1 - ratio) + Color.red(c2) * ratio);
        int g = (int) (Color.green(c1) * (1 - ratio) + Color.green(c2) * ratio);
        int b = (int) (Color.blue(c1) * (1 - ratio) + Color.blue(c2) * ratio);
        return Color.rgb(r, g, b);
    }

    public static int alpha(int color, int a) {
        return Color.argb(a, Color.red(color), Color.green(color), Color.blue(color));
    }

    public static TextView tv(Context c, CharSequence text, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(text);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setLineSpacing(dp(3), 1f);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    public static TextView button(Context c, String text, Drawable bg, int fg, float sp) {
        TextView t = new TextView(c);
        t.setText(text);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(fg);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setGravity(Gravity.CENTER);
        t.setBackground(bg);
        t.setClickable(true);
        t.setFocusable(true);
        t.setLetterSpacing(0.02f);
        t.setPadding(dp(13), dp(9), dp(13), dp(9));
        bouncy(t);
        return t;
    }

    public static TextView primaryBtn(Context c, String text) {
        TextView t = button(c, text, gradRipple(BTN_P_C1, BTN_P_C2, 17), 0xFFFFFFFF, 14);
        t.setElevation(dp(2));
        t.setPadding(dp(13), dp(10), dp(13), dp(10));
        return t;
    }

    public static TextView gradBtn(Context c, String text) {
        TextView t = button(c, text, gradRipple(BTN_C1, BTN_C2, 20), 0xFFFFFFFF, 15.5f);
        t.setPadding(dp(16), dp(13), dp(16), dp(13));
        t.setElevation(dp(5));
        t.setLetterSpacing(0.06f);
        return t;
    }

    public static TextView ghostBtn(Context c, String text) {
        return button(c, text, rippleStroke(BTN_GHOST_BG, 16, BTN_GHOST_LINE, alpha(ACCENT, 45)), BTN_GHOST_FG, 12.5f);
    }

    public static TextView pillBtn(Context c, String text, int fg) {
        return button(c, text, rippleStroke(BTN_GHOST_BG, 14, BTN_GHOST_LINE, alpha(ACCENT, 45)), fg, 12);
    }

    private static void focusBorder(final EditText e, final float radiusDp) {
        e.setBackground(round(FIELD, radiusDp, LINE, 1));
        e.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean hasFocus) {
                e.setBackground(hasFocus ? round(FIELD, radiusDp, ACCENT, 1.4f) : round(FIELD, radiusDp, LINE, 1));
            }
        });
    }

    public static EditText field(Context c, String hint, float sp) {
        EditText e = new EditText(c);
        e.setHint(hint);
        e.setHintTextColor(MUTED);
        e.setTextColor(TEXT);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        e.setPadding(dp(13), dp(10), dp(13), dp(10));
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT);
        e.setHighlightColor(alpha(ACCENT, 60));
        focusBorder(e, 13f);
        return e;
    }

    public static EditText passwordField(Context c, String hint, float sp) {
        EditText e = field(c, hint, sp);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        e.setTypeface(Typeface.MONOSPACE);
        return e;
    }

    public static EditText area(Context c, String hint, float sp, int minLines) {
        EditText e = new EditText(c);
        e.setHint(hint);
        e.setHintTextColor(MUTED);
        e.setTextColor(TEXT);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        e.setPadding(dp(13), dp(10), dp(13), dp(10));
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        e.setGravity(Gravity.TOP | Gravity.START);
        e.setMinLines(minLines);
        e.setMaxLines(8);
        e.setHorizontallyScrolling(false);
        e.setHighlightColor(alpha(ACCENT, 60));
        focusBorder(e, 14f);
        return e;
    }

    public static LinearLayout vbox(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    public static LinearLayout hbox(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }


    // ================= 页面灵动动效 =================

    private static final java.util.WeakHashMap<View, android.animation.ObjectAnimator> PULSE_ANIMS =
            new java.util.WeakHashMap<View, android.animation.ObjectAnimator>();
    private static final java.util.WeakHashMap<View, Boolean> PULSE_LISTENED =
            new java.util.WeakHashMap<View, Boolean>();

    /** 弹性入场：透明度 + 上移 + 轻微缩放，带柔和回弹。 */
    public static void popIn(final View v, long delayMs) {
        if (v == null) return;
        pulse(v, false);
        v.animate().cancel();
        v.setAlpha(0f);
        v.setTranslationY(dp(20));
        v.setScaleX(0.97f);
        v.setScaleY(0.97f);
        v.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
                .setDuration(430).setStartDelay(delayMs)
                .setInterpolator(new OvershootInterpolator(1.25f)).start();
    }

    /** 列表/卡片错落入场：前 12 个子视图依次弹入，长列表不拖沓。 */
    public static void staggerIn(ViewGroup group) {
        if (group == null) return;
        int n = Math.min(group.getChildCount(), 12);
        for (int i = 0; i < n; i++) {
            popIn(group.getChildAt(i), i * 34L);
        }
    }

    /** 呼吸闪烁：幂等（已在闪则直接返回），自动脱离窗口停止并释放。 */
    public static void pulse(final View v, boolean on) {
        if (v == null) return;
        android.animation.ObjectAnimator old;
        synchronized (PULSE_ANIMS) { old = PULSE_ANIMS.get(v); }
        if (on) {
            if (old != null && old.isRunning()) return;
            if (old != null) old.cancel();
            final android.animation.ObjectAnimator a = android.animation.ObjectAnimator.ofFloat(v, "alpha", 1f, 0.32f);
            a.setDuration(720);
            a.setRepeatMode(android.animation.ValueAnimator.REVERSE);
            a.setRepeatCount(android.animation.ValueAnimator.INFINITE);
            a.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
            synchronized (PULSE_ANIMS) { PULSE_ANIMS.put(v, a); }
            synchronized (PULSE_ANIMS) {
                if (!PULSE_LISTENED.containsKey(v)) {
                    PULSE_LISTENED.put(v, Boolean.TRUE);
                    v.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                        @Override public void onViewAttachedToWindow(View view) { }
                        @Override public void onViewDetachedFromWindow(View view) { pulse(view, false); }
                    });
                }
            }
            a.start();
        } else {
            if (old != null) {
                old.cancel();
                synchronized (PULSE_ANIMS) { PULSE_ANIMS.remove(v); }
            }
            v.setAlpha(1f);
        }
    }

    /** 单次轻快弹跳：用于测试成功、完成等正反馈。 */
    public static void popBounce(View v) {
        if (v == null) return;
        v.animate().cancel();
        v.setScaleX(1f); v.setScaleY(1f);
        v.animate().scaleX(1.08f).scaleY(1.08f).setDuration(120)
                .withEndAction(new Runnable() {
                    @Override public void run() {
                        v.animate().scaleX(1f).scaleY(1f).setDuration(320)
                                .setInterpolator(new OvershootInterpolator(3.2f)).start();
                    }
                }).start();
    }

    public static LinearLayout card(Context c) {
        LinearLayout l = vbox(c);
        l.setBackground(round(CARD, 20, alpha(LINE, DARK ? 170 : 200), 1));
        l.setPadding(dp(15), dp(15), dp(15), dp(15));
        l.setElevation(dp(1));
        return l;
    }

    public static View spacer(Context c, float h) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(h)));
        return v;
    }

    public static View divider(Context c) {
        View v = new View(c);
        v.setBackgroundColor(LINE);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));
        return v;
    }

    public static View vline(Context c, float wDp, float hDp, int color) {
        View v = new View(c);
        v.setBackgroundColor(color);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(wDp), dp(hDp)));
        return v;
    }

    public static void margins(View v, float l, float t, float r, float b) {
        ViewGroup.LayoutParams raw = v.getLayoutParams();
        if (raw instanceof LinearLayout.LayoutParams) {
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) raw;
            lp.setMargins(dp(l), dp(t), dp(r), dp(b));
            v.setLayoutParams(lp);
        } else if (raw instanceof ViewGroup.MarginLayoutParams) {
            ((ViewGroup.MarginLayoutParams) raw).setMargins(dp(l), dp(t), dp(r), dp(b));
        }
    }

    public static LinearLayout.LayoutParams lpw(int wDp) {
        return new LinearLayout.LayoutParams(wDp < 0 ? ViewGroup.LayoutParams.MATCH_PARENT : dp(wDp), ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    public static LinearLayout.LayoutParams lpm(int wDp, int hDp) {
        return new LinearLayout.LayoutParams(wDp < 0 ? ViewGroup.LayoutParams.MATCH_PARENT : dp(wDp),
                hDp < 0 ? ViewGroup.LayoutParams.MATCH_PARENT : dp(hDp));
    }

    public static LinearLayout.LayoutParams lpw1() {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
    }

    public static void hide(View v) { v.setVisibility(View.GONE); }
    public static void show(View v) { v.setVisibility(View.VISIBLE); }

    public static TextView avatar(Context c, Member m, float sizeDp) {
        TextView t = new TextView(c);
        t.setText(m.mark == null ? "?" : m.mark);
        t.setTextColor(Color.WHITE);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeDp * 0.42f);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setGravity(Gravity.CENTER);
        t.setBackground(round(m.colorInt(), sizeDp * 0.36f));
        t.setLayoutParams(new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)));
        return t;
    }
}
