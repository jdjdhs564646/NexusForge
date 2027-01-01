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
    public static int BG = 0xFF141815;
    public static int CARD = 0xFF232A25;
    public static int CARD2 = 0xFF333D36;
    public static int FIELD = 0xFF1A201B;
    public static int LINE = 0xFF323C35;
    public static int TEXT = 0xFFF2F5F2;
    public static int SUB = 0xFFBCC8BC;
    public static int MUTED = 0xFF8FA192;
    public static int ACCENT = 0xFFB6E018;
    public static int ACCENT2 = 0xFFD7F470;
    public static int ON_ACCENT = 0xFF141815;
    public static int GREEN = 0xFF63C795;
    public static int AMBER = 0xFFE8A33D;
    public static int RED = 0xFFE0705A;
    public static int GOLD = 0xFFE8A33D;

    // 按键与组件专用动态色（实体键帽，不靠蓝紫渐变）
    public static int BTN_C1 = 0xFFB6E018;
    public static int BTN_C2 = 0xFFA8C915;
    public static int BTN_P_C1 = 0xFFB6E018;
    public static int BTN_P_C2 = 0xFFADCF17;
    public static int BTN_GHOST_BG = 0xFF2B342D;
    public static int BTN_GHOST_FG = 0xFFD6DED6;
    public static int BTN_GHOST_LINE = 0xFF3A473C;
    public static int NAV_BG = 0xFF121613;
    public static boolean DARK = true;

    public static final int[] ACCENT_PRESETS = {
            0xFFB6E018, 0xFF3FC5E8, 0xFFFF8A4C, 0xFFB57BD8, 0xFFE8A33D, 0xFF2FD3C5, 0xFFE0705A
    };
    private static final int[] ACCENT_PRESETS2 = {
            0xFFD7F470, 0xFF8CE4F7, 0xFFFFB896, 0xFFDDBBF0, 0xFFF5CE8B, 0xFF8BEAE0, 0xFFF2A99B
    };

    public static void applyTheme(Context ctx) {
        if (ctx == null) return;
        DENSITY = ctx.getResources().getDisplayMetrics().density;
        if (DENSITY <= 0) DENSITY = 2f;

        SharedPreferences sp = ctx.getSharedPreferences("ui_theme_prefs", 0);
        int mode = sp.getInt("mode", 0); // 0 跟随系统 1 深色 2 浅色
        int night = ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        DARK = mode == 1 || (mode == 0 && night == Configuration.UI_MODE_NIGHT_YES);

        // 品牌默认即「石墨 + 磷光酸橙」，不默认跟随系统壁纸色（可在设置中开启 Material You）
        boolean dynamic = sp.getBoolean("dynamic", false) && Build.VERSION.SDK_INT >= 31;
        int override = sp.getInt("accent", 0);
        ACCENT_PRESETS_IDX = -1;

        if (dynamic) {
            try {
                int aStrong = ctx.getColor(android.R.color.system_accent1_600);
                int aSoft = ctx.getColor(DARK ? android.R.color.system_accent1_300 : android.R.color.system_accent1_600);
                int c2 = ctx.getColor(DARK ? android.R.color.system_accent1_200 : android.R.color.system_accent1_700);
                int neutral10 = ctx.getColor(android.R.color.system_neutral1_10);
                int neutral50 = ctx.getColor(android.R.color.system_neutral1_50);
                int neutral100 = ctx.getColor(android.R.color.system_neutral1_100);
                int neutral800 = ctx.getColor(android.R.color.system_neutral1_800);
                int neutral900 = ctx.getColor(android.R.color.system_neutral1_900);
                int neutral2_700 = ctx.getColor(android.R.color.system_neutral2_700);
                int neutral2_800 = ctx.getColor(android.R.color.system_neutral2_800);
                applyPaletteFrom(darkPair(aStrong, aSoft), c2, neutral10, neutral50, neutral100, neutral800, neutral900, neutral2_700, neutral2_800, true);
                finishButtonContrast();
                return;
            } catch (Exception ignored) { }
        }

        if (override != 0) {
            ACCENT_PRESETS_IDX = 0;
            int idx = findPresetIndex(override);
            if (idx >= 0) ACCENT_PRESETS_IDX = idx;
            int aStrong = override;
            int aSoft = DARK ? blend(override, 0xFFFFFFFF, 0.18f) : blend(override, 0xFF000000, 0.12f);
            int c2 = DARK ? ACCENT_PRESETS2[Math.max(0, ACCENT_PRESETS_IDX)] : blend(ACCENT_PRESETS2[Math.max(0, ACCENT_PRESETS_IDX)], 0xFF000000, 0.1f);
            applyBrandBase();
            ACCENT = DARK ? blend(override, 0xFFFFFFFF, 0.08f) : blend(override, 0xFF000000, 0.12f);
            ACCENT2 = c2;
            int key = DARK ? override : 0xFFB6E018;
            BTN_P_C1 = key; BTN_P_C2 = blend(key, 0xFF000000, 0.08f);
            BTN_C1 = key; BTN_C2 = BTN_P_C2;
            finishButtonContrast();
            return;
        }

        applyBrandBase();
    }

    private static void applyBrandBase() {
        if (DARK) {
            BG = 0xFF141815; CARD = 0xFF232A25; CARD2 = 0xFF333D36; FIELD = 0xFF1A201B;
            LINE = 0xFF323C35; TEXT = 0xFFF2F5F2; SUB = 0xFFBCC8BC; MUTED = 0xFF8FA192;
            ACCENT = 0xFFB6E018; ACCENT2 = 0xFFD7F470;
            GREEN = 0xFF63C795; AMBER = 0xFFE8A33D; RED = 0xFFE0705A; GOLD = 0xFFE8A33D;
            NAV_BG = 0xFF121613;
            BTN_P_C1 = 0xFFB6E018; BTN_P_C2 = 0xFFADCF17;
            BTN_C1 = 0xFFB6E018; BTN_C2 = 0xFFA8C915;
            BTN_GHOST_BG = 0xFF2B342D; BTN_GHOST_FG = 0xFFD6DED6; BTN_GHOST_LINE = 0xFF3A473C;
        } else {
            BG = 0xFFE7ECE7; CARD = 0xFFF4F7F3; CARD2 = 0xFFD6DED6; FIELD = 0xFFF2F5F2;
            LINE = 0xFFD0DBD2; TEXT = 0xFF141815; SUB = 0xFF435046; MUTED = 0xFF5F7264;
            ACCENT = 0xFF5F7D0B; ACCENT2 = 0xFF6F8F0F;
            GREEN = 0xFF1E8A5F; AMBER = 0xFFB77A16; RED = 0xFFA8402C; GOLD = 0xFFB77A16;
            NAV_BG = 0xFFF4F7F3;
            BTN_P_C1 = 0xFFB6E018; BTN_P_C2 = 0xFFADCF17;
            BTN_C1 = 0xFFB6E018; BTN_C2 = 0xFFA8C915;
            BTN_GHOST_BG = 0xFFDCE4DD; BTN_GHOST_FG = 0xFF232A25; BTN_GHOST_LINE = 0xFFC4D0C6;
        }
        ON_ACCENT = 0xFF141815;
    }

    private static void finishButtonContrast() {
        ON_ACCENT = isBright(BTN_P_C1) ? 0xFF141815 : 0xFFFFFFFF;
        BTN_GHOST_LINE = alpha(BTN_GHOST_LINE, 255);
    }

    private static boolean isBright(int color) {
        double lum = 0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color);
        return lum > 150;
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
        inner.setStroke(dp(1), isBright(c1) ? 0x33000000 : 0x22FFFFFF);
        return new RippleDrawable(ColorStateList.valueOf(isBright(c1) ? 0x26141815 : 0x40FFFFFF), inner, null);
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
        TextView t = button(c, text, gradRipple(BTN_P_C1, BTN_P_C2, 9), ON_ACCENT, 14);
        t.setElevation(0f);
        t.setPadding(dp(14), dp(10), dp(14), dp(10));
        t.setLetterSpacing(0.04f);
        return t;
    }

    public static TextView gradBtn(Context c, String text) {
        TextView t = button(c, text, gradRipple(BTN_P_C1, BTN_P_C2, 10), ON_ACCENT, 15.5f);
        t.setPadding(dp(16), dp(14), dp(16), dp(14));
        t.setElevation(0f);
        t.setLetterSpacing(0.05f);
        return t;
    }

    public static TextView ghostBtn(Context c, String text) {
        return button(c, text, rippleStroke(BTN_GHOST_BG, 8, BTN_GHOST_LINE, alpha(ACCENT, 40)), BTN_GHOST_FG, 12.5f);
    }

    public static TextView pillBtn(Context c, String text, int fg) {
        return button(c, text, rippleStroke(BTN_GHOST_BG, 8, BTN_GHOST_LINE, alpha(ACCENT, 40)), fg, 12);
    }

    /** 等宽数字与序列标签：仪表台气质的核心字阶 */
    public static TextView mono(Context c, CharSequence text, float sp, int color) {
        TextView t = tv(c, text, sp, color, false);
        t.setTypeface(Typeface.MONOSPACE);
        t.setLetterSpacing(0.05f);
        return t;
    }

    public static Drawable keyBg() {
        return gradRipple(BTN_P_C1, BTN_P_C2, 10);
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
        focusBorder(e, 9f);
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
        focusBorder(e, 10f);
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
        l.setBackground(round(CARD, 12, LINE, 1));
        l.setPadding(dp(14), dp(14), dp(14), dp(14));
        l.setElevation(0f);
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
        t.setBackground(round(m.colorInt(), sizeDp * 0.24f));
        t.setLayoutParams(new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)));
        return t;
    }
}
