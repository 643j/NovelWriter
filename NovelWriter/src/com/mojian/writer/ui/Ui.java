package com.mojian.writer.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Date;
import java.util.Locale;

/** Small drawing / typography helpers shared by the hand-built Material UI. */
public final class Ui {
    public static final int RADIUS_CARD = 20;
    public static final int RADIUS_CARD_SMALL = 16;
    public static final int RADIUS_BUTTON = 14;
    public static final int RADIUS_CHIP = 10;
    public static final int RADIUS_INPUT = 16;
    public static final int RADIUS_SHEET = 24;
    public static final int RADIUS_FAB = 16;

    private Ui() {}

    /**
     * ARLinux runs Android apps with a desktop-friendly density (usually 240dpi).
     * On a 1080x2400 phone held upright that turns a 393–411dp phone screen into
     * a 720dp tablet canvas: tiny physical text, undersized touch targets and a
     * Navigation Rail. For tall, phone-shaped portrait displays that report such
     * a low density, give this app a phone density (~411dp wide); landscape
     * desktop windows and normal Android phones keep their system density.
     */
    public static Context wrapPhonePortraitContext(Context base) {
        DisplayMetrics dm = base.getResources().getDisplayMetrics();
        Configuration current = base.getResources().getConfiguration();
        boolean tallPhonePortrait = dm.widthPixels >= 900
                && dm.heightPixels >= Math.round(dm.widthPixels * 1.65f);
        if (!tallPhonePortrait || dm.densityDpi <= 0 || dm.densityDpi > 280) {
            return base;
        }
        int targetDpi = Math.round(dm.widthPixels * 160f / 411f);
        Configuration config = new Configuration(current);
        config.densityDpi = targetDpi;
        float density = targetDpi / 160f;
        config.screenWidthDp = Math.round(dm.widthPixels / density);
        config.screenHeightDp = Math.round(dm.heightPixels / density);
        config.smallestScreenWidthDp = Math.min(config.screenWidthDp, config.screenHeightDp);
        config.screenLayout = (config.screenLayout & ~Configuration.SCREENLAYOUT_SIZE_MASK)
                | Configuration.SCREENLAYOUT_SIZE_NORMAL;
        return base.createConfigurationContext(config);
    }

    public static int dp(Context c, float value) {
        return Math.round(value * c.getResources().getDisplayMetrics().density);
    }

    public static int sp(Context c, float value) {
        return Math.round(value * c.getResources().getDisplayMetrics().scaledDensity);
    }

    public static int screenWidthPx(Context c) {
        DisplayMetrics dm = c.getResources().getDisplayMetrics();
        return dm.widthPixels;
    }

    public static int screenHeightPx(Context c) {
        DisplayMetrics dm = c.getResources().getDisplayMetrics();
        return dm.heightPixels;
    }

    public static int screenWidthDp(Context c) {
        DisplayMetrics dm = c.getResources().getDisplayMetrics();
        return Math.round(dm.widthPixels / dm.density);
    }

    public static int screenHeightDp(Context c) {
        DisplayMetrics dm = c.getResources().getDisplayMetrics();
        return Math.round(dm.heightPixels / dm.density);
    }

    public static boolean useRail(Context c) {
        return screenWidthDp(c) >= 600;
    }

    public static boolean twoPane(Context c) {
        return screenWidthDp(c) >= 840;
    }

    public static boolean twoColumnBooks(Context c) {
        return screenWidthDp(c) >= 1080;
    }

    public static GradientDrawable rounded(int color, float radiusPx) {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setColor(color);
        gd.setCornerRadius(radiusPx);
        return gd;
    }

    public static GradientDrawable roundedStroke(int fill, int stroke, float strokeWidthPx, float radiusPx) {
        GradientDrawable gd = rounded(fill, radiusPx);
        gd.setStroke(Math.max(1, Math.round(strokeWidthPx)), stroke);
        return gd;
    }

    public static GradientDrawable circle(int color) {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.OVAL);
        gd.setColor(color);
        return gd;
    }

    public static GradientDrawable dashedRounded(int fill, int stroke, float strokeWidthPx,
                                                 float dashWidthPx, float dashGapPx,
                                                 float radiusPx) {
        GradientDrawable gd = rounded(fill, radiusPx);
        gd.setStroke(Math.max(1, Math.round(strokeWidthPx)), stroke, dashWidthPx, dashGapPx);
        return gd;
    }

    public static GradientDrawable roundedTop(int color, float radiusPx) {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setColor(color);
        gd.setCornerRadii(new float[]{radiusPx, radiusPx, radiusPx, radiusPx, 0, 0, 0, 0});
        return gd;
    }

    public static GradientDrawable gradient(int start, int end, float radiusPx) {
        GradientDrawable gd = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{start, end});
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setCornerRadius(radiusPx);
        return gd;
    }

    /** Top-to-bottom gradient used as a soft scrim behind floating actions. */
    public static GradientDrawable verticalGradient(int top, int bottom) {
        GradientDrawable gd = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{top, bottom});
        gd.setShape(GradientDrawable.RECTANGLE);
        return gd;
    }

    /** Soft ambient background: a barely tinted top fading into the page colour. */
    public static GradientDrawable screenBackground(Context c, Theme.Palette p) {
        int top = Theme.blend(p.background, p.primary, p.dark ? 0.075f : 0.040f);
        return verticalGradient(top, p.background);
    }

    /** Gradient fill with a matching rounded outline, used for raised cards. */
    public static GradientDrawable gradientStroke(int start, int end, int strokeColor,
                                                  float strokeWidthPx, float radiusPx) {
        GradientDrawable gd = gradient(start, end, radiusPx);
        gd.setStroke(Math.max(1, Math.round(strokeWidthPx)), strokeColor);
        return gd;
    }

    /** Subtle card fill: light top edge settling into the surface container tone. */
    public static GradientDrawable cardFill(Theme.Palette p, float radiusPx) {
        int top = p.surfaceLow;
        int bottom = Theme.blend(p.surfaceLow, p.surfaceContainer, p.dark ? 0.42f : 0.55f);
        return gradient(top, bottom, radiusPx);
    }

    public static GradientDrawable cardFillStroke(Theme.Palette p, int strokeColor,
                                                  float strokeWidthPx, float radiusPx) {
        GradientDrawable gd = cardFill(p, radiusPx);
        gd.setStroke(Math.max(1, Math.round(strokeWidthPx)), strokeColor);
        return gd;
    }

    /** Small primary accent bar paired with section titles. */
    public static LinearLayout sectionHeader(Context c, Theme.Palette p, String title) {
        LinearLayout row = row(c);
        View bar = new View(c);
        bar.setBackground(rounded(p.primary, dp(c, 999)));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(c, 4), dp(c, 16));
        blp.setMarginEnd(dp(c, 8));
        row.addView(bar, blp);
        row.addView(serif(c, title, 20, p.onSurface, 700));
        return row;
    }

    public static Drawable ripple(Drawable content, int rippleColor) {
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), content, null);
    }

    public static Drawable selectable(int color, float radiusPx, int rippleColor) {
        return ripple(rounded(color, radiusPx), rippleColor);
    }

    /** Ripple-only background whose mask clips the feedback to a rounded pill. */
    public static Drawable rippleMask(int rippleColor, float radiusPx) {
        GradientDrawable mask = new GradientDrawable();
        mask.setShape(GradientDrawable.RECTANGLE);
        mask.setCornerRadius(radiusPx);
        mask.setColor(Color.WHITE);
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), null, mask);
    }

    public static Drawable circleRipple(int rippleColor) {
        GradientDrawable mask = new GradientDrawable();
        mask.setShape(GradientDrawable.OVAL);
        mask.setColor(Color.WHITE);
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), null, mask);
    }

    /**
     * Selectable filter/form chip surface with a visible boundary in neutral
     * themes (notably graphite, where primaryContainer and surfaceHigh are close).
     */
    public static Drawable choiceBackground(Context c, Theme.Palette p, boolean selected,
                                            float radiusDp) {
        float r = Ui.dp(c, radiusDp);
        if (selected) {
            return ripple(roundedStroke(p.primaryContainer,
                    Theme.alpha(p.primary, p.dark ? 0.55f : 0.50f), dp(c, 1.5f), r),
                    Theme.alpha(p.onPrimaryContainer, 0.14f));
        }
        int fill = p.dark ? p.surfaceHigh : p.surfaceLow;
        return ripple(roundedStroke(fill, Theme.alpha(p.outline, p.dark ? 0.35f : 0.24f),
                dp(c, 1f), r), p.ripple);
    }

    public static ColorStateList stateList(int checkedColor, int normalColor) {
        return new ColorStateList(
                new int[][]{new int[]{android.R.attr.state_checked}, new int[]{}},
                new int[]{checkedColor, normalColor});
    }

    public static Typeface typeface(String family, int weight) {
        Typeface base = Typeface.create(family, Typeface.NORMAL);
        int w = Math.max(1, Math.min(1000, weight));
        return Typeface.create(base, w, false);
    }

    public static void setFont(TextView tv, String family, int weight) {
        tv.setTypeface(typeface(family, weight));
    }

    public static TextView text(Context c, CharSequence value, float sizeSp, int color, int weight) {
        TextView tv = new TextView(c);
        tv.setText(value);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        tv.setTextColor(color);
        // Leave the platform default font padding on: some device fonts draw
        // digits taller than the em box, and forcing padding off shaves their
        // tops. Inputs/body text opt out explicitly where tight leading is wanted.
        setFont(tv, "sans-serif", weight);
        return tv;
    }

    public static TextView serif(Context c, CharSequence value, float sizeSp, int color, int weight) {
        TextView tv = text(c, value, sizeSp, color, weight);
        tv.setTypeface(typeface("serif", weight));
        return tv;
    }

    public static TextView setFont(TextView tv, String family, int weight, float sizeSp, int color) {
        tv.setTypeface(typeface(family, weight));
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        tv.setTextColor(color);
        return tv;
    }

    public static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    public static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    public static LinearLayout.LayoutParams lp(int width, int height) {
        return new LinearLayout.LayoutParams(width, height);
    }

    public static LinearLayout.LayoutParams lp(int width, int height, float weight) {
        return new LinearLayout.LayoutParams(width, height, weight);
    }

    public static LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    public static LinearLayout.LayoutParams wrapWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    public static void margins(View v, int left, int top, int right, int bottom) {
        ViewGroup.LayoutParams raw = v.getLayoutParams();
        if (!(raw instanceof ViewGroup.MarginLayoutParams)) return;
        ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) raw;
        lp.setMargins(left, top, right, bottom);
        v.setLayoutParams(lp);
    }

    public static void marginEnd(View v, int marginPx) {
        ViewGroup.LayoutParams raw = v.getLayoutParams();
        if (raw instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) raw;
            lp.setMarginEnd(marginPx);
            v.setLayoutParams(lp);
        }
    }

    public static View spacer(Context c) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
        return v;
    }

    public static View divider(Context c, int color) {
        View v = new View(c);
        v.setBackgroundColor(color);
        v.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(c, 1))));
        return v;
    }

    public static String formatNumber(int number) {
        return String.format(Locale.CHINA, "%,d", number);
    }

    public static String formatRelativeTime(long millis) {
        long now = System.currentTimeMillis();
        long diff = Math.max(0, now - millis);
        long minute = 60_000L;
        long hour = 60 * minute;
        long day = 24 * hour;
        if (diff < minute) return "刚刚";
        if (diff < hour) return (diff / minute) + " 分钟前";
        if (diff < day) return (diff / hour) + " 小时前";
        if (diff < 2 * day) return "昨天";
        if (diff < 7 * day) return (diff / day) + " 天前";
        return new SimpleDateFormat("M月d日", Locale.CHINA).format(new Date(millis));
    }

    public static String formatClock(long millis) {
        return new SimpleDateFormat("HH:mm", Locale.CHINA).format(new Date(millis));
    }

    public static String formatDate(long millis) {
        return new SimpleDateFormat("yyyy年M月d日", Locale.CHINA).format(new Date(millis));
    }

    public static String formatDateTime(long millis) {
        return new SimpleDateFormat("M月d日 HH:mm", Locale.CHINA).format(new Date(millis));
    }

    /** Formats tenths (for example 17 -> "1.7") for line-spacing controls. */
    public static String formatTenths(int value) {
        return (value / 10) + "." + (Math.abs(value) % 10);
    }

    public static String formatFileSize(long bytes) {
        long safe = Math.max(0, bytes);
        if (safe < 1024) return safe + " B";
        if (safe < 1024 * 1024) {
            return String.format(Locale.CHINA, "%.1f KB", safe / 1024f);
        }
        return String.format(Locale.CHINA, "%.1f MB", safe / (1024f * 1024f));
    }

    public static String weekdayShort(LocalDate date) {
        DayOfWeek d = date.getDayOfWeek();
        switch (d) {
            case MONDAY: return "周一";
            case TUESDAY: return "周二";
            case WEDNESDAY: return "周三";
            case THURSDAY: return "周四";
            case FRIDAY: return "周五";
            case SATURDAY: return "周六";
            default: return "周日";
        }
    }

    public static String ellipsize(String text, int max) {
        if (text == null) return "";
        if (text.length() <= max) return text;
        return text.substring(0, Math.max(0, max - 1)) + "…";
    }

    public static boolean isEmpty(String s) {
        return TextUtils.isEmpty(s) || s.trim().isEmpty();
    }
}
