package com.mojian.writer.ui;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;

/** Material Design 3 colour tokens for the app. */
public final class Theme {
    private Theme() {}

    public static final class Palette {
        public boolean dark;
        public int background;
        public int surface;
        public int surfaceLow;
        public int surfaceContainer;
        public int surfaceHigh;
        public int surfaceHighest;
        public int primary;
        public int onPrimary;
        public int primaryContainer;
        public int onPrimaryContainer;
        public int secondary;
        public int onSecondary;
        public int secondaryContainer;
        public int onSecondaryContainer;
        public int tertiary;
        public int onTertiary;
        public int tertiaryContainer;
        public int onTertiaryContainer;
        public int onSurface;
        public int onSurfaceVariant;
        public int outline;
        public int outlineVariant;
        public int error;
        public int errorContainer;
        public int onErrorContainer;
        public int inverseSurface;
        public int inverseOnSurface;
        public int ripple;
    }

    public static Palette current(Context context, int themeMode) {
        boolean systemDark = (context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        boolean dark = themeMode == 2 || (themeMode == 0 && systemDark);
        return dark ? dark() : light();
    }

    public static Palette light() {
        Palette p = new Palette();
        p.dark = false;
        p.background = Color.parseColor("#FBF9F4");
        p.surface = Color.parseColor("#FBF9F4");
        p.surfaceLow = Color.parseColor("#FFFDF8");
        p.surfaceContainer = Color.parseColor("#F2EEE6");
        p.surfaceHigh = Color.parseColor("#EAE5DB");
        p.surfaceHighest = Color.parseColor("#E2DCD1");
        p.primary = Color.parseColor("#2F6653");
        p.onPrimary = Color.parseColor("#FFFFFF");
        p.primaryContainer = Color.parseColor("#B7F0D6");
        p.onPrimaryContainer = Color.parseColor("#002117");
        p.secondary = Color.parseColor("#8B5A3C");
        p.onSecondary = Color.parseColor("#FFFFFF");
        p.secondaryContainer = Color.parseColor("#FFDCC5");
        p.onSecondaryContainer = Color.parseColor("#321300");
        p.tertiary = Color.parseColor("#4D6178");
        p.onTertiary = Color.parseColor("#FFFFFF");
        p.tertiaryContainer = Color.parseColor("#D1E4FF");
        p.onTertiaryContainer = Color.parseColor("#061D31");
        p.onSurface = Color.parseColor("#1C1C19");
        p.onSurfaceVariant = Color.parseColor("#414943");
        p.outline = Color.parseColor("#717972");
        p.outlineVariant = Color.parseColor("#C1C9C1");
        p.error = Color.parseColor("#BA1A1A");
        p.errorContainer = Color.parseColor("#FFDAD6");
        p.onErrorContainer = Color.parseColor("#410002");
        p.inverseSurface = Color.parseColor("#31332F");
        p.inverseOnSurface = Color.parseColor("#F2F1EB");
        p.ripple = alpha(p.onSurface, 0.10f);
        return p;
    }

    public static Palette dark() {
        Palette p = new Palette();
        p.dark = true;
        p.background = Color.parseColor("#111411");
        p.surface = Color.parseColor("#111411");
        p.surfaceLow = Color.parseColor("#191D19");
        p.surfaceContainer = Color.parseColor("#1D211D");
        p.surfaceHigh = Color.parseColor("#272B27");
        p.surfaceHighest = Color.parseColor("#323632");
        p.primary = Color.parseColor("#9BD5BC");
        p.onPrimary = Color.parseColor("#003827");
        p.primaryContainer = Color.parseColor("#174F3F");
        p.onPrimaryContainer = Color.parseColor("#B7F0D6");
        p.secondary = Color.parseColor("#F4B79B");
        p.onSecondary = Color.parseColor("#4E260F");
        p.secondaryContainer = Color.parseColor("#6C3C23");
        p.onSecondaryContainer = Color.parseColor("#FFDCC5");
        p.tertiary = Color.parseColor("#B4C8E3");
        p.onTertiary = Color.parseColor("#1D3247");
        p.tertiaryContainer = Color.parseColor("#35495F");
        p.onTertiaryContainer = Color.parseColor("#D1E4FF");
        p.onSurface = Color.parseColor("#E2E3DE");
        p.onSurfaceVariant = Color.parseColor("#C1C9C1");
        p.outline = Color.parseColor("#8B938C");
        p.outlineVariant = Color.parseColor("#414943");
        p.error = Color.parseColor("#FFB4AB");
        p.errorContainer = Color.parseColor("#93000A");
        p.onErrorContainer = Color.parseColor("#FFDAD6");
        p.inverseSurface = Color.parseColor("#E2E3DE");
        p.inverseOnSurface = Color.parseColor("#2F312D");
        p.ripple = alpha(p.onSurface, 0.14f);
        return p;
    }

    public static int alpha(int color, float alpha) {
        int a = Math.round(Math.max(0f, Math.min(1f, alpha)) * 255f);
        return Color.argb(a, Color.red(color), Color.green(color), Color.blue(color));
    }

    public static int blend(int from, int to, float amount) {
        float t = Math.max(0f, Math.min(1f, amount));
        int r = Math.round(Color.red(from) * (1f - t) + Color.red(to) * t);
        int g = Math.round(Color.green(from) * (1f - t) + Color.green(to) * t);
        int b = Math.round(Color.blue(from) * (1f - t) + Color.blue(to) * t);
        return Color.rgb(r, g, b);
    }

    public static boolean isDarkColor(int color) {
        return Color.luminance(color) < 0.45f;
    }

    public static int onColor(int background) {
        return isDarkColor(background) ? Color.parseColor("#F8F6F0") : Color.parseColor("#1C1C19");
    }
}
