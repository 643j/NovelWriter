package com.mojian.writer.ui;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;

/** Material Design 3 colour tokens: six accent schemes, each with light and dark palettes. */
public final class Theme {
    private Theme() {}

    public static final int SCHEME_FOREST = 0;
    public static final int SCHEME_GRAPHITE = 1;
    public static final int SCHEME_INDIGO = 2;
    public static final int SCHEME_AMBER = 3;
    public static final int SCHEME_PLUM = 4;
    public static final int SCHEME_OCEAN = 5;
    public static final int SCHEME_COUNT = 6;

    public static final String[] SCHEME_NAMES = {
            "墨绿", "石墨", "靛蓝", "琥珀", "绛紫", "湖蓝"
    };

    public static final String[] SCHEME_DESCRIPTIONS = {
            "纸墨与松烟，安静耐看",
            "中性灰阶，冷峻克制的书写感",
            "沉稳靛青，适合长篇创作",
            "暖棕琥珀，像旧书房里的灯",
            "低饱和绛紫，温柔而有层次",
            "清透湖蓝，清爽不刺眼"
    };

    public static final class Palette {
        public boolean dark;
        public int scheme;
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
        return current(context, themeMode, SCHEME_FOREST);
    }

    public static Palette current(Context context, int themeMode, int scheme) {
        boolean systemDark = (context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        boolean dark = themeMode == 2 || (themeMode == 0 && systemDark);
        return dark ? dark(scheme) : light(scheme);
    }

    public static int clampScheme(int scheme) {
        return Math.max(0, Math.min(SCHEME_COUNT - 1, scheme));
    }

    public static Palette light() {
        return light(SCHEME_FOREST);
    }

    public static Palette dark() {
        return dark(SCHEME_FOREST);
    }

    public static Palette light(int scheme) {
        switch (clampScheme(scheme)) {
            case SCHEME_GRAPHITE: return graphiteLight();
            case SCHEME_INDIGO: return indigoLight();
            case SCHEME_AMBER: return amberLight();
            case SCHEME_PLUM: return plumLight();
            case SCHEME_OCEAN: return oceanLight();
            default: return forestLight();
        }
    }

    public static Palette dark(int scheme) {
        switch (clampScheme(scheme)) {
            case SCHEME_GRAPHITE: return graphiteDark();
            case SCHEME_INDIGO: return indigoDark();
            case SCHEME_AMBER: return amberDark();
            case SCHEME_PLUM: return plumDark();
            case SCHEME_OCEAN: return oceanDark();
            default: return forestDark();
        }
    }

    /** Swatch gradient for a scheme, independent of the current light/dark mode. */
    public static int swatchStart(int scheme) {
        return light(scheme).primary;
    }

    public static int swatchEnd(int scheme) {
        return light(scheme).tertiary;
    }

    // ----------------------------------------------------------- Shared setup

    private static Palette base(boolean dark, int scheme) {
        Palette p = new Palette();
        p.dark = dark;
        p.scheme = scheme;
        if (dark) {
            p.error = Color.parseColor("#FFB4AB");
            p.errorContainer = Color.parseColor("#93000A");
            p.onErrorContainer = Color.parseColor("#FFDAD6");
            p.inverseSurface = Color.parseColor("#E2E3DE");
            p.inverseOnSurface = Color.parseColor("#2F312D");
            p.ripple = alpha(p.onSurface, 0.14f);
        } else {
            p.error = Color.parseColor("#BA1A1A");
            p.errorContainer = Color.parseColor("#FFDAD6");
            p.onErrorContainer = Color.parseColor("#410002");
            p.inverseSurface = Color.parseColor("#31332F");
            p.inverseOnSurface = Color.parseColor("#F2F1EB");
            p.ripple = alpha(p.onSurface, 0.10f);
        }
        return p;
    }

    private static Palette finishLight(Palette p, String bg, String low, String container,
                                       String high, String highest, String onSurface,
                                       String onSurfaceVariant, String outline, String outlineVariant) {
        p.background = Color.parseColor(bg);
        p.surface = p.background;
        p.surfaceLow = Color.parseColor(low);
        p.surfaceContainer = Color.parseColor(container);
        p.surfaceHigh = Color.parseColor(high);
        p.surfaceHighest = Color.parseColor(highest);
        p.onSurface = Color.parseColor(onSurface);
        p.onSurfaceVariant = Color.parseColor(onSurfaceVariant);
        p.outline = Color.parseColor(outline);
        p.outlineVariant = Color.parseColor(outlineVariant);
        p.inverseSurface = Color.parseColor("#31332F");
        p.inverseOnSurface = Color.parseColor("#F2F1EB");
        p.ripple = alpha(p.onSurface, 0.10f);
        return p;
    }

    private static Palette finishDark(Palette p, String bg, String low, String container,
                                      String high, String highest, String onSurface,
                                      String onSurfaceVariant, String outline, String outlineVariant) {
        p.background = Color.parseColor(bg);
        p.surface = p.background;
        p.surfaceLow = Color.parseColor(low);
        p.surfaceContainer = Color.parseColor(container);
        p.surfaceHigh = Color.parseColor(high);
        p.surfaceHighest = Color.parseColor(highest);
        p.onSurface = Color.parseColor(onSurface);
        p.onSurfaceVariant = Color.parseColor(onSurfaceVariant);
        p.outline = Color.parseColor(outline);
        p.outlineVariant = Color.parseColor(outlineVariant);
        p.inverseSurface = Color.parseColor("#E2E3DE");
        p.inverseOnSurface = Color.parseColor("#2F312D");
        p.ripple = alpha(p.onSurface, 0.14f);
        return p;
    }

    private static void accent(Palette p, String primary, String onPrimary,
                               String primaryContainer, String onPrimaryContainer,
                               String secondary, String onSecondary,
                               String secondaryContainer, String onSecondaryContainer,
                               String tertiary, String onTertiary,
                               String tertiaryContainer, String onTertiaryContainer) {
        p.primary = Color.parseColor(primary);
        p.onPrimary = Color.parseColor(onPrimary);
        p.primaryContainer = Color.parseColor(primaryContainer);
        p.onPrimaryContainer = Color.parseColor(onPrimaryContainer);
        p.secondary = Color.parseColor(secondary);
        p.onSecondary = Color.parseColor(onSecondary);
        p.secondaryContainer = Color.parseColor(secondaryContainer);
        p.onSecondaryContainer = Color.parseColor(onSecondaryContainer);
        p.tertiary = Color.parseColor(tertiary);
        p.onTertiary = Color.parseColor(onTertiary);
        p.tertiaryContainer = Color.parseColor(tertiaryContainer);
        p.onTertiaryContainer = Color.parseColor(onTertiaryContainer);
    }

    // ------------------------------------------------------------- 墨绿 Forest

    private static Palette forestLight() {
        Palette p = base(false, SCHEME_FOREST);
        finishLight(p, "#FBF9F4", "#FFFDF8", "#F2EEE6", "#EAE5DB", "#E2DCD1",
                "#1C1C19", "#414943", "#717972", "#C1C9C1");
        accent(p,
                "#2F6653", "#FFFFFF", "#B7F0D6", "#002117",
                "#8B5A3C", "#FFFFFF", "#FFDCC5", "#321300",
                "#4D6178", "#FFFFFF", "#D1E4FF", "#061D31");
        return p;
    }

    private static Palette forestDark() {
        Palette p = base(true, SCHEME_FOREST);
        finishDark(p, "#111411", "#191D19", "#1D211D", "#272B27", "#323632",
                "#E2E3DE", "#C1C9C1", "#8B938C", "#414943");
        accent(p,
                "#9BD5BC", "#003827", "#174F3F", "#B7F0D6",
                "#F4B79B", "#4E260F", "#6C3C23", "#FFDCC5",
                "#B4C8E3", "#1D3247", "#35495F", "#D1E4FF");
        return p;
    }

    // ---------------------------------------------------------- 石墨 Graphite

    private static Palette graphiteLight() {
        Palette p = base(false, SCHEME_GRAPHITE);
        finishLight(p, "#F5F5F3", "#FFFFFF", "#ECECEA", "#E3E4E1", "#DADBD8",
                "#1A1C1E", "#43474B", "#74787C", "#C4C7CA");
        accent(p,
                "#35393D", "#FFFFFF", "#D6D9DC", "#17191B",
                "#5E646A", "#FFFFFF", "#E0E3E6", "#1B1F22",
                "#5B6B7B", "#FFFFFF", "#D5E3F3", "#0E1D2A");
        return p;
    }

    private static Palette graphiteDark() {
        Palette p = base(true, SCHEME_GRAPHITE);
        finishDark(p, "#111213", "#191A1B", "#1E1F21", "#282A2C", "#333537",
                "#E2E3E5", "#C1C4C8", "#8B8F94", "#43474B");
        accent(p,
                "#C4C8CC", "#2E3236", "#44494E", "#DDE1E5",
                "#BFC4C9", "#2F3337", "#454A4F", "#E1E5E9",
                "#B4C8DD", "#1E3246", "#35495D", "#D3E4F7");
        return p;
    }

    // ----------------------------------------------------------- 靛蓝 Indigo

    private static Palette indigoLight() {
        Palette p = base(false, SCHEME_INDIGO);
        finishLight(p, "#FAF8FF", "#FFFFFF", "#F0EFF7", "#E7E6EF", "#DEDEE7",
                "#1B1B21", "#45464F", "#767680", "#C6C5D0");
        accent(p,
                "#4655B8", "#FFFFFF", "#DDE1FF", "#000F5C",
                "#5A5D72", "#FFFFFF", "#DFE1F9", "#171A2C",
                "#755574", "#FFFFFF", "#FFD7F5", "#2C122D");
        return p;
    }

    private static Palette indigoDark() {
        Palette p = base(true, SCHEME_INDIGO);
        finishDark(p, "#121318", "#1A1B21", "#1E1F25", "#282930", "#33343B",
                "#E3E1E9", "#C6C5D0", "#90909A", "#45464F");
        accent(p,
                "#BAC3FF", "#15237A", "#303E97", "#DDE1FF",
                "#C3C5DD", "#2C2F42", "#424559", "#DFE1F9",
                "#E3BADA", "#442742", "#5C3D59", "#FFD7F5");
        return p;
    }

    // ------------------------------------------------------------ 琥珀 Amber

    private static Palette amberLight() {
        Palette p = base(false, SCHEME_AMBER);
        finishLight(p, "#FDF8F3", "#FFFDF9", "#F5EEE6", "#EDE5DB", "#E5DCD1",
                "#1F1B16", "#4D463E", "#7F766C", "#D1C7BC");
        accent(p,
                "#8A5A2B", "#FFFFFF", "#FFDCC0", "#2E1500",
                "#745944", "#FFFFFF", "#FFDCC5", "#2B1708",
                "#5D6178", "#FFFFFF", "#E2E3FF", "#1A1D32");
        return p;
    }

    private static Palette amberDark() {
        Palette p = base(true, SCHEME_AMBER);
        finishDark(p, "#16120D", "#1F1A14", "#241E18", "#2F2820", "#3A3229",
                "#ECE0D4", "#D1C4B8", "#9A8F84", "#4D463E");
        accent(p,
                "#F3B77C", "#4A2800", "#6B3F12", "#FFDCC0",
                "#E3C0A5", "#422C1B", "#5B4230", "#FFDCC5",
                "#C5C6E3", "#2F3147", "#454860", "#E2E3FF");
        return p;
    }

    // ------------------------------------------------------------- 绛紫 Plum

    private static Palette plumLight() {
        Palette p = base(false, SCHEME_PLUM);
        finishLight(p, "#FDF7FB", "#FFFFFF", "#F5EBF2", "#ECE2E9", "#E3D9E0",
                "#1F1A1E", "#4B454B", "#7C757C", "#CEC5CC");
        accent(p,
                "#7A4E7E", "#FFFFFF", "#FFD7F8", "#310635",
                "#6E586F", "#FFFFFF", "#F8D8F4", "#281329",
                "#80544B", "#FFFFFF", "#FFDAD2", "#32120B");
        return p;
    }

    private static Palette plumDark() {
        Palette p = base(true, SCHEME_PLUM);
        finishDark(p, "#161216", "#1F1A1F", "#241E24", "#2F282F", "#3A323A",
                "#EAE0E6", "#CEC5CC", "#978E96", "#4B454B");
        accent(p,
                "#EBB6EA", "#48204D", "#613666", "#FFD7F8",
                "#DAC0D7", "#3F2B40", "#574157", "#F8D8F4",
                "#F5B9AD", "#4A261F", "#633B33", "#FFDAD2");
        return p;
    }

    // ------------------------------------------------------------- 湖蓝 Ocean

    private static Palette oceanLight() {
        Palette p = base(false, SCHEME_OCEAN);
        finishLight(p, "#F7FAFC", "#FFFFFF", "#EDF2F5", "#E4EAED", "#DBE1E5",
                "#191C1E", "#40484C", "#70787D", "#C0C8CD");
        accent(p,
                "#1F6B82", "#FFFFFF", "#BDE9F8", "#001F28",
                "#4E6169", "#FFFFFF", "#D1E5EE", "#0A1E25",
                "#635B7E", "#FFFFFF", "#E9DEFF", "#1E1738");
        return p;
    }

    private static Palette oceanDark() {
        Palette p = base(true, SCHEME_OCEAN);
        finishDark(p, "#0F1417", "#171C1F", "#1B2023", "#252B2E", "#303639",
                "#DEE3E6", "#C0C8CD", "#8A9297", "#40484C");
        accent(p,
                "#8CD0E8", "#003642", "#1D4E60", "#BDE9F8",
                "#B4CAD3", "#1F333A", "#364A51", "#D1E5EE",
                "#CCC0EA", "#342D4E", "#4B4466", "#E9DEFF");
        return p;
    }

    // ------------------------------------------------------------- Utilities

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
