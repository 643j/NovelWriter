package com.mojian.writer.ui;

import android.app.Dialog;
import android.content.res.Configuration;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.mojian.writer.MainActivity;
import com.mojian.writer.R;
import com.mojian.writer.data.Store;
import com.mojian.writer.model.AiProfile;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

/**
 * App preferences arranged as a calm, grouped settings directory.
 *
 * The landing page mirrors a mobile settings list: a section title followed by
 * rounded entry rows with a tinted icon, title, one-line summary and chevron.
 * Each entry opens a focused detail page so sliders, swatches and destructive
 * actions no longer compete for attention on one long screen.
 */
public class SettingsScreen {
    private interface ToggleListener {
        void onToggle(boolean checked);
    }

    private static final class ToggleRow {
        final LinearLayout row;
        final MaterialSwitch sw;

        ToggleRow(LinearLayout row, MaterialSwitch sw) {
            this.row = row;
            this.sw = sw;
        }
    }

    public static final int PAGE_ROOT = 0;
    public static final int PAGE_TYPOGRAPHY = 1;
    public static final int PAGE_PAPER = 2;
    public static final int PAGE_WRITING = 3;
    public static final int PAGE_THEME = 4;
    public static final int PAGE_COLOR = 5;
    public static final int PAGE_DATA = 6;
    public static final int PAGE_RESET = 7;
    public static final int PAGE_ABOUT = 8;
    public static final int PAGE_MOTION = 9;
    public static final int PAGE_AI = 10;

    private final MainActivity host;
    private final Store store;
    private final Theme.Palette p;
    private final boolean twoPane;
    private final int page;

    // Shared draft state for the typography / paper preview pages.
    private int draftFontSize;
    private float draftLineSpacing;
    private int draftParagraph;
    private int draftIndent;
    private int draftFont;
    private int draftPaper;
    private FrameLayout previewBox;
    private TextView previewText;

    public SettingsScreen(MainActivity host, int page) {
        this.host = host;
        this.store = host.store();
        this.p = host.palette();
        this.twoPane = Ui.twoPane(host);
        this.page = normalizePage(page);
    }

    public SettingsScreen(MainActivity host) {
        this(host, PAGE_ROOT);
    }

    private static int normalizePage(int page) {
        if (page < PAGE_ROOT || page > PAGE_AI) return PAGE_ROOT;
        return page;
    }

    public View build() {
        draftFontSize = store.getFontSize();
        draftLineSpacing = store.getLineSpacing();
        draftParagraph = store.getParagraphSpacing();
        draftIndent = store.getFirstLineIndent();
        draftFont = store.getFontFamily();
        draftPaper = store.getPaperStyle();

        FrameLayout root = new FrameLayout(host);
        root.setBackground(Ui.screenBackground(host, p));

        LinearLayout pageColumn = Ui.column(host);
        pageColumn.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        pageColumn.addView(buildTopBar(), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ScrollView scroll = new ScrollView(host);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        pageColumn.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        FrameLayout scrollInner = new FrameLayout(host);
        LinearLayout content = Ui.column(host);
        int avail = Ui.screenWidthPx(host) - (Ui.useRail(host) ? Ui.dp(host, 88) : 0);
        int contentW = Math.min(Ui.dp(host, 760), avail);
        int padH = twoPane ? Ui.dp(host, 32) : Ui.dp(host, 18);
        content.setPadding(padH, Ui.dp(host, 2), padH,
                Ui.dp(host, page == PAGE_ROOT ? 24 : 40));
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(
                contentW, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        scrollInner.addView(content, clp);
        scroll.addView(scrollInner, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        switch (page) {
            case PAGE_TYPOGRAPHY:
                buildTypographyPage(content);
                break;
            case PAGE_PAPER:
                buildPaperPage(content);
                break;
            case PAGE_WRITING:
                buildWritingPage(content);
                break;
            case PAGE_THEME:
                buildThemePage(content);
                break;
            case PAGE_COLOR:
                buildColorPage(content);
                break;
            case PAGE_DATA:
                buildDataPage(content);
                break;
            case PAGE_RESET:
                buildResetPage(content);
                break;
            case PAGE_ABOUT:
                buildAboutPage(content);
                break;
            case PAGE_MOTION:
                buildMotionPage(content);
                break;
            case PAGE_AI:
                buildAiPage(content);
                break;
            default:
                buildRootContent(content);
                break;
        }

        Motion.staggerEntrance(content);
        root.addView(pageColumn);
        return root;
    }

    private String pageTitle() {
        switch (page) {
            case PAGE_TYPOGRAPHY: return "正文排版";
            case PAGE_PAPER: return "默认纸张";
            case PAGE_WRITING: return "写作目标";
            case PAGE_THEME: return "主题模式";
            case PAGE_COLOR: return "配色方案";
            case PAGE_DATA: return "导出与备份";
            case PAGE_RESET: return "示例与重置";
            case PAGE_ABOUT: return "关于墨笺";
            case PAGE_MOTION: return "界面动效";
            case PAGE_AI: return "AI 校对与大模型";
            default: return "设置";
        }
    }

    private View buildTopBar() {
        LinearLayout bar = Ui.row(host);
        bar.setPadding(Ui.dp(host, 8), Ui.dp(host, 8),
                Ui.dp(host, twoPane ? 24 : 16), Ui.dp(host, 6));
        bar.setBackgroundColor(Color.TRANSPARENT);

        ImageView back = Widgets.iconButton(host, R.drawable.ic_arrow_back, p.onSurface,
                p.ripple, page == PAGE_ROOT ? "返回书架" : "返回设置");
        back.setOnClickListener(v -> {
            if (page == PAGE_ROOT) {
                host.showTab(MainActivity.TAB_HOME);
            } else {
                host.closeSettingsPage();
            }
        });
        bar.addView(back);

        TextView title = Ui.serif(host, pageTitle(), 24, p.onSurface, 700);
        title.setSingleLine(true);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.setMarginStart(Ui.dp(host, 4));
        bar.addView(title, tlp);
        return bar;
    }

    // ------------------------------------------------------------ Landing page

    private void buildRootContent(LinearLayout content) {
        addSectionHeader(content, "写作", 4);
        LinearLayout writing = Ui.column(host);
        addSettingRow(writing, R.drawable.ic_text_format, "正文排版",
                "字号、行高、段距与正文字体", false,
                () -> host.openSettingsPage(PAGE_TYPOGRAPHY));
        addSettingRow(writing, R.drawable.ic_description, "默认纸张",
                "跟随主题、羊皮纸、护眼绿与石墨", false,
                () -> host.openSettingsPage(PAGE_PAPER));
        addSettingRow(writing, R.drawable.ic_flag, "写作目标",
                "每日字数目标与自动保存行为", false,
                () -> host.openSettingsPage(PAGE_WRITING));
        content.addView(writing, Ui.matchWrap());

        addSectionHeader(content, "AI 助手", 18);
        LinearLayout aiGroup = Ui.column(host);
        addSettingRow(aiGroup, R.drawable.ic_ai, "AI 校对与大模型",
                aiSummary(), false, () -> host.openSettingsPage(PAGE_AI));
        content.addView(aiGroup, Ui.matchWrap());

        addSectionHeader(content, "外观", 18);
        LinearLayout appearance = Ui.column(host);
        addSettingRow(appearance, R.drawable.ic_sun, "主题模式",
                "跟随系统、浅色或深色", false,
                () -> host.openSettingsPage(PAGE_THEME));
        addSettingRow(appearance, R.drawable.ic_palette, "配色方案",
                "墨绿、石墨、靛蓝等六套主题", false,
                () -> host.openSettingsPage(PAGE_COLOR));
        addSettingRow(appearance, R.drawable.ic_motion, "界面动效",
                motionSummary(), false, () -> host.openSettingsPage(PAGE_MOTION));
        content.addView(appearance, Ui.matchWrap());

        addSectionHeader(content, "数据", 18);
        LinearLayout data = Ui.column(host);
        addSettingRow(data, R.drawable.ic_export, "导出与备份",
                "导出全部作品、完整备份与恢复", false,
                () -> host.openSettingsPage(PAGE_DATA));
        addSettingRow(data, R.drawable.ic_restore, "示例与重置",
                "载入示例作品或清空全部数据", false,
                () -> host.openSettingsPage(PAGE_RESET));
        content.addView(data, Ui.matchWrap());

        addSectionHeader(content, "关于", 18);
        LinearLayout about = Ui.column(host);
        addSettingRow(about, R.drawable.ic_info, "关于墨笺",
                "版本信息与本地隐私说明", false,
                () -> host.openSettingsPage(PAGE_ABOUT));
        content.addView(about, Ui.matchWrap());
    }

    private String aiSummary() {
        AiProfile active = store.getActiveAiProfile();
        if (active != null && active.isReady()) {
            return active.displayName() + " · " + active.model;
        }
        return "自由接入 OpenAI 兼容 / Claude / Gemini / 本地模型";
    }

    private void buildAiPage(LinearLayout content) {
        AiSettingsPanel panel = new AiSettingsPanel(host, store, p, null);
        content.addView(panel.build(), Ui.matchWrap());
    }

    private void addSectionHeader(LinearLayout parent, String label, int topMarginDp) {
        TextView title = Ui.text(host, label, 13.5f, p.primary, 700);
        title.setLetterSpacing(0.04f);
        LinearLayout.LayoutParams lp = Ui.wrapWrap();
        lp.topMargin = Ui.dp(host, topMarginDp);
        lp.bottomMargin = Ui.dp(host, 8);
        lp.setMarginStart(Ui.dp(host, 4));
        parent.addView(title, lp);
    }

    private void addSettingRow(LinearLayout group, int iconRes, String title,
                               String subtitle, boolean destructive, Runnable onClick) {
        LinearLayout row = Ui.row(host);
        row.setMinimumHeight(Ui.dp(host, 70));
        row.setPadding(Ui.dp(host, 14), Ui.dp(host, 10), Ui.dp(host, 10), Ui.dp(host, 10));
        int rowTop = Theme.blend(p.surfaceContainer, p.surfaceLow, p.dark ? 0.12f : 0.24f);
        row.setBackground(Ui.ripple(Ui.gradientStroke(rowTop, p.surfaceContainer,
                Theme.alpha(p.outlineVariant, 0.34f), Ui.dp(host, 1), Ui.dp(host, 18)),
                p.ripple));
        row.setElevation(Ui.dp(host, 1f));
        row.setClipToOutline(true);
        row.setClickable(true);
        row.setFocusable(true);
        Motion.pressScale(row, 0.985f);
        row.setContentDescription(title + "，" + subtitle);
        row.setOnClickListener(v -> onClick.run());

        FrameLayout iconBox = new FrameLayout(host);
        int bubbleTop = destructive
                ? Theme.blend(p.surfaceContainer, p.errorContainer, 0.74f)
                : Theme.blend(p.surfaceContainer, p.primaryContainer, 0.74f);
        int bubbleBottom = destructive
                ? Theme.blend(p.surfaceContainer, p.errorContainer, 0.56f)
                : Theme.blend(p.surfaceContainer, p.primaryContainer, 0.54f);
        int bubbleFg = destructive ? p.error : p.onPrimaryContainer;
        iconBox.setBackground(Ui.gradient(bubbleTop, bubbleBottom, Ui.dp(host, 999)));
        iconBox.addView(Widgets.icon(host, iconRes, bubbleFg, 20),
                new FrameLayout.LayoutParams(Ui.dp(host, 20), Ui.dp(host, 20), Gravity.CENTER));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                Ui.dp(host, 40), Ui.dp(host, 40));
        ilp.setMarginEnd(Ui.dp(host, 12));
        row.addView(iconBox, ilp);

        LinearLayout texts = Ui.column(host);
        TextView titleView = Ui.text(host, title, 15.5f,
                destructive ? p.error : p.onSurface, 600);
        titleView.setSingleLine(true);
        titleView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        texts.addView(titleView, Ui.matchWrap());

        TextView subView = Ui.text(host, subtitle, 12f, p.onSurfaceVariant, 500);
        subView.setSingleLine(true);
        subView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams slp = Ui.matchWrap();
        slp.topMargin = Ui.dp(host, 2);
        texts.addView(subView, slp);
        row.addView(texts, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        ImageView chevron = Widgets.icon(host, R.drawable.ic_chevron_right,
                destructive ? p.error : Theme.alpha(p.onSurfaceVariant, 0.78f), 20);
        LinearLayout.LayoutParams chlp = new LinearLayout.LayoutParams(
                Ui.dp(host, 20), Ui.dp(host, 20));
        chlp.setMarginStart(Ui.dp(host, 6));
        row.addView(chevron, chlp);

        LinearLayout.LayoutParams rlp = Ui.matchWrap();
        if (group.getChildCount() > 0) rlp.topMargin = Ui.dp(host, 4);
        group.addView(row, rlp);
    }

    /** A directory row whose trailing control is a direct on/off switch. */
    private ToggleRow addToggleRow(LinearLayout group, int iconRes, String title,
                                   String subtitle, boolean checked, ToggleListener listener) {
        LinearLayout row = Ui.row(host);
        row.setMinimumHeight(Ui.dp(host, 70));
        row.setPadding(Ui.dp(host, 14), Ui.dp(host, 10), Ui.dp(host, 12), Ui.dp(host, 10));
        int rowTop = Theme.blend(p.surfaceContainer, p.surfaceLow, p.dark ? 0.12f : 0.24f);
        row.setBackground(Ui.ripple(Ui.gradientStroke(rowTop, p.surfaceContainer,
                Theme.alpha(p.outlineVariant, 0.34f), Ui.dp(host, 1), Ui.dp(host, 18)),
                p.ripple));
        row.setElevation(Ui.dp(host, 1f));
        row.setClipToOutline(true);
        row.setClickable(true);
        row.setFocusable(true);
        Motion.pressScale(row, 0.985f);
        row.setContentDescription(title + "，" + subtitle
                + (checked ? "，已开启" : "，已关闭"));

        FrameLayout iconBox = new FrameLayout(host);
        int bubbleTop = Theme.blend(p.surfaceContainer, p.primaryContainer, 0.74f);
        int bubbleBottom = Theme.blend(p.surfaceContainer, p.primaryContainer, 0.54f);
        iconBox.setBackground(Ui.gradient(bubbleTop, bubbleBottom, Ui.dp(host, 999)));
        iconBox.addView(Widgets.icon(host, iconRes, p.onPrimaryContainer, 20),
                new FrameLayout.LayoutParams(Ui.dp(host, 20), Ui.dp(host, 20), Gravity.CENTER));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                Ui.dp(host, 40), Ui.dp(host, 40));
        ilp.setMarginEnd(Ui.dp(host, 12));
        row.addView(iconBox, ilp);

        LinearLayout texts = Ui.column(host);
        TextView titleView = Ui.text(host, title, 15.5f, p.onSurface, 600);
        titleView.setSingleLine(true);
        titleView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        texts.addView(titleView, Ui.matchWrap());

        TextView subView = Ui.text(host, subtitle, 12f, p.onSurfaceVariant, 500);
        subView.setMaxLines(2);
        subView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        subView.setLineSpacing(0, 1.12f);
        LinearLayout.LayoutParams slp = Ui.matchWrap();
        slp.topMargin = Ui.dp(host, 2);
        texts.addView(subView, slp);
        row.addView(texts, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        MaterialSwitch sw = Widgets.materialSwitch(host, p);
        sw.setChecked(checked);
        sw.setContentDescription(title + (checked ? "，已开启" : "，已关闭"));
        sw.setOnCheckedChangeListener((buttonView, isChecked) -> {
            buttonView.setContentDescription(title + (isChecked ? "，已开启" : "，已关闭"));
            row.setContentDescription(title + "，" + subtitle
                    + (isChecked ? "，已开启" : "，已关闭"));
            listener.onToggle(isChecked);
        });
        LinearLayout.LayoutParams swlp = Ui.wrapWrap();
        swlp.setMarginStart(Ui.dp(host, 8));
        row.addView(sw, swlp);

        row.setOnClickListener(v -> sw.performClick());
        LinearLayout.LayoutParams rlp = Ui.matchWrap();
        if (group.getChildCount() > 0) rlp.topMargin = Ui.dp(host, 4);
        group.addView(row, rlp);
        return new ToggleRow(row, sw);
    }

    private void setToggleRowEnabled(ToggleRow toggle, boolean enabled) {
        if (toggle == null) return;
        toggle.row.setEnabled(enabled);
        toggle.row.setClickable(enabled);
        toggle.row.setFocusable(enabled);
        toggle.row.setAlpha(enabled ? 1f : 0.42f);
        toggle.sw.setEnabled(enabled);
    }

    private LinearLayout detailCard() {
        LinearLayout card = Ui.column(host);
        int top = Theme.blend(p.surfaceContainer, p.surfaceLow, p.dark ? 0.12f : 0.22f);
        card.setBackground(Ui.gradientStroke(top, p.surfaceContainer,
                Theme.alpha(p.outlineVariant, 0.34f), Ui.dp(host, 1), Ui.dp(host, 20)));
        card.setElevation(Ui.dp(host, 1.5f));
        card.setPadding(Ui.dp(host, 18), Ui.dp(host, 16), Ui.dp(host, 18), Ui.dp(host, 18));
        card.setClipToOutline(true);
        return card;
    }

    private void addHint(LinearLayout parent, String text, int topMarginDp) {
        TextView hint = Ui.text(host, text, 12f, p.onSurfaceVariant, 500);
        hint.setLineSpacing(0, 1.22f);
        LinearLayout.LayoutParams lp = Ui.matchWrap();
        lp.topMargin = Ui.dp(host, topMarginDp);
        lp.setMarginStart(Ui.dp(host, 4));
        lp.setMarginEnd(Ui.dp(host, 4));
        parent.addView(hint, lp);
    }

    // -------------------------------------------------------------- Typography

    private void buildTypographyPage(LinearLayout content) {
        addSectionHeader(content, "实时预览", 4);
        addPreview(content, 0);

        addSectionHeader(content, "排版参数", 18);
        LinearLayout card = detailCard();
        content.addView(card, Ui.matchWrap());

        final TextView sizeValue = addSliderHeader(card, "字号", draftFontSize + " sp", 0);
        SliderView sizeSlider = new SliderView(host, p, Store.MIN_FONT_SIZE,
                Store.MAX_FONT_SIZE, 1, draftFontSize);
        addSlider(card, sizeSlider);
        card.addView(Widgets.scaleLabels(host, p, Store.MIN_FONT_SIZE + " sp",
                Store.MAX_FONT_SIZE + " sp"), Ui.matchWrap());
        sizeSlider.setContentDescription("字号 " + draftFontSize + " sp");
        sizeSlider.setOnValueChangeListener((value, fromUser) -> {
            draftFontSize = value;
            sizeValue.setText(value + " sp");
            sizeSlider.setContentDescription("字号 " + value + " sp");
            store.setFontSize(value);
            refreshPreview();
        });

        int minTenths = Math.round(Store.MIN_LINE_SPACING * 10f);
        int maxTenths = Math.round(Store.MAX_LINE_SPACING * 10f);
        final int[] currentTenths = {Math.max(minTenths,
                Math.min(maxTenths, Math.round(draftLineSpacing * 10f)))};
        final TextView lineValue = addSliderHeader(card, "行高",
                Ui.formatTenths(currentTenths[0]), 16);
        SliderView lineSlider = new SliderView(host, p, minTenths, maxTenths, 1,
                currentTenths[0]);
        addSlider(card, lineSlider);
        card.addView(Widgets.scaleLabels(host, p, Ui.formatTenths(minTenths),
                Ui.formatTenths(maxTenths)), Ui.matchWrap());
        lineSlider.setContentDescription("行高 " + Ui.formatTenths(currentTenths[0]));
        lineSlider.setOnValueChangeListener((value, fromUser) -> {
            draftLineSpacing = value / 10f;
            lineValue.setText(Ui.formatTenths(value));
            lineSlider.setContentDescription("行高 " + Ui.formatTenths(value));
            store.setLineSpacing(draftLineSpacing);
            refreshPreview();
        });

        addFieldLabel(card, "段距", 16);
        addWithTopMargin(card, dropdownRow("段距", Typography.PARA_LABELS,
                draftParagraph, null, index -> {
                    draftParagraph = index;
                    store.setParagraphSpacing(index);
                    refreshPreview();
                }), 6);

        addFieldLabel(card, "首行缩进", 14);
        addWithTopMargin(card, dropdownRow("首行缩进", new String[]{"0 字符", "2 字符"},
                draftIndent >= 2 ? 1 : 0, null, index -> {
                    draftIndent = index == 0 ? 0 : 2;
                    store.setFirstLineIndent(draftIndent);
                    refreshPreview();
                }), 6);

        addFieldLabel(card, "正文字体", 14);
        addWithTopMargin(card, dropdownRow("正文字体", Typography.FONT_LABELS,
                draftFont, null, index -> {
                    draftFont = index;
                    store.setFontFamily(index);
                    refreshPreview();
                }), 6);
    }

    private void addPreview(LinearLayout content, int topMarginDp) {
        previewBox = new FrameLayout(host);
        previewBox.setPadding(Ui.dp(host, 14), Ui.dp(host, 8),
                Ui.dp(host, 14), Ui.dp(host, 8));
        previewBox.setClipToOutline(true);
        LinearLayout.LayoutParams pblp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(host, 112));
        pblp.topMargin = Ui.dp(host, topMarginDp);
        content.addView(previewBox, pblp);

        previewText = Ui.text(host, "", draftFontSize, p.onSurface, 500);
        previewText.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        previewText.setMaxLines(2);
        previewText.setEllipsize(android.text.TextUtils.TruncateAt.END);
        previewText.setIncludeFontPadding(false);
        previewBox.addView(previewText, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT,
                Gravity.CENTER_VERTICAL));
        refreshPreview();
    }

    private void refreshPreview() {
        if (previewBox == null || previewText == null) return;
        int[] colors = previewColors(draftPaper);
        previewBox.setBackground(Ui.rounded(colors[0], Ui.dp(host, Ui.RADIUS_CARD_SMALL)));
        previewText.setTextColor(colors[1]);
        previewText.setTypeface(Ui.typeface(Typography.fontFamily(draftFont), 500));
        previewText.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, draftFontSize);
        previewText.setLineSpacing(0, draftLineSpacing);
        int indentPx = Typography.indentPx(host, draftIndent, draftFontSize);
        int paraPx = Typography.paragraphExtraPx(host, draftParagraph);
        String sample = "字里行间，皆是远方。\n每一个故事，都值得被认真写下。";
        previewText.setText(Typography.format(sample, indentPx, paraPx));
    }

    private int[] previewColors(int style) {
        if (style == 1) {
            return p.dark
                    ? new int[]{Color.parseColor("#1F1B15"), Color.parseColor("#EDE4D3")}
                    : new int[]{Color.parseColor("#F7F0DF"), Color.parseColor("#352F27")};
        }
        if (style == 2) {
            return p.dark
                    ? new int[]{Color.parseColor("#131C16"), Color.parseColor("#DCE9DC")}
                    : new int[]{Color.parseColor("#E9F2E7"), Color.parseColor("#253429")};
        }
        if (style == 3) {
            return new int[]{Color.parseColor("#1B1D1F"), Color.parseColor("#E4E6E8")};
        }
        return new int[]{p.surfaceContainer, p.onSurface};
    }

    // ------------------------------------------------------------------- Paper

    private void buildPaperPage(LinearLayout content) {
        addSectionHeader(content, "实时预览", 4);
        addPreview(content, 0);

        addSectionHeader(content, "纸张风格", 18);
        SegmentedView paperSeg = new SegmentedView(host, p,
                new String[]{"跟随主题", "羊皮纸", "护眼绿", "石墨"}, draftPaper,
                index -> {
                    draftPaper = index;
                    store.setPaperStyle(index);
                    refreshPreview();
                });
        content.addView(paperSeg, Ui.matchWrap());
        addHint(content, "默认纸张会应用到新打开的章节；写作时仍可在编辑器内随时切换。", 10);
    }

    // ------------------------------------------------------------------ Theme

    private void buildThemePage(LinearLayout content) {
        addSectionHeader(content, "主题模式", 4);
        TextView desc = Ui.text(host, "选择应用的外观模式，切换后立即生效。",
                13f, p.onSurfaceVariant, 500);
        desc.setLineSpacing(0, 1.2f);
        content.addView(desc, Ui.matchWrap());

        int[] icons = {R.drawable.ic_auto, R.drawable.ic_sun, R.drawable.ic_moon};
        final TextView summary = Ui.text(host, themeModeSummary(store.getThemeMode()),
                13.5f, p.onSurface, 600);
        summary.setLineSpacing(0, 1.2f);
        SegmentedView modeSeg = new SegmentedView(host, p,
                new String[]{"跟随系统", "浅色", "深色"}, icons, store.getThemeMode(),
                index -> {
                    store.setThemeMode(index);
                    summary.setText(themeModeSummary(index));
                    host.applyThemeChange();
                });
        LinearLayout.LayoutParams slp = Ui.matchWrap();
        slp.topMargin = Ui.dp(host, 12);
        content.addView(modeSeg, slp);

        LinearLayout.LayoutParams sumLp = Ui.matchWrap();
        sumLp.topMargin = Ui.dp(host, 14);
        sumLp.setMarginStart(Ui.dp(host, 4));
        content.addView(summary, sumLp);

        addHint(content, "跟随系统会随手机的深色模式自动切换；浅色与深色将固定使用所选外观。", 6);
    }

    // ------------------------------------------------------------------ Color

    private void buildColorPage(LinearLayout content) {
        addSectionHeader(content, "配色方案", 4);
        final int[] selected = {Theme.clampScheme(store.getColorScheme())};
        final TextView schemeSub = Ui.text(host, schemeSummary(selected[0]),
                13f, p.onSurfaceVariant, 500);
        schemeSub.setLineSpacing(0, 1.2f);
        LinearLayout.LayoutParams subLp = Ui.matchWrap();
        subLp.setMarginStart(Ui.dp(host, 4));
        subLp.bottomMargin = Ui.dp(host, 10);
        content.addView(schemeSub, subLp);

        final LinearLayout[] rows = new LinearLayout[Theme.SCHEME_COUNT];
        final ImageView[] checks = new ImageView[Theme.SCHEME_COUNT];
        LinearLayout group = Ui.column(host);
        for (int i = 0; i < Theme.SCHEME_COUNT; i++) {
            final int idx = i;
            LinearLayout row = buildColorRow(idx, idx == selected[0]);
            rows[idx] = row;
            checks[idx] = (ImageView) row.getTag();
            row.setOnClickListener(v -> {
                if (selected[0] == idx) return;
                int old = selected[0];
                selected[0] = idx;
                styleColorRow(rows[old], checks[old], old, false);
                styleColorRow(rows[idx], checks[idx], idx, true);
                schemeSub.setText(schemeSummary(idx));
                store.setColorScheme(idx);
                host.applyThemeChange();
            });
            LinearLayout.LayoutParams rlp = Ui.matchWrap();
            if (i > 0) rlp.topMargin = Ui.dp(host, 4);
            group.addView(row, rlp);
        }
        content.addView(group, Ui.matchWrap());
        addHint(content, "每套配色都包含浅色与深色外观，切换后立即应用到整个应用。", 12);
    }

    private LinearLayout buildColorRow(int scheme, boolean selected) {
        LinearLayout row = Ui.row(host);
        row.setMinimumHeight(Ui.dp(host, 64));
        row.setPadding(Ui.dp(host, 14), Ui.dp(host, 10), Ui.dp(host, 12), Ui.dp(host, 10));
        row.setClipToOutline(true);
        row.setClickable(true);
        row.setFocusable(true);

        FrameLayout swatch = new FrameLayout(host);
        swatch.setBackground(Ui.gradient(Theme.swatchStart(scheme), Theme.swatchEnd(scheme),
                Ui.dp(host, 999)));
        LinearLayout.LayoutParams swlp = new LinearLayout.LayoutParams(
                Ui.dp(host, 28), Ui.dp(host, 28));
        swlp.setMarginEnd(Ui.dp(host, 12));
        row.addView(swatch, swlp);

        LinearLayout texts = Ui.column(host);
        texts.addView(Ui.text(host, Theme.SCHEME_NAMES[scheme], 15f, p.onSurface, 600),
                Ui.matchWrap());
        TextView desc = Ui.text(host, Theme.SCHEME_DESCRIPTIONS[scheme], 12f,
                p.onSurfaceVariant, 500);
        desc.setSingleLine(true);
        desc.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams dlp = Ui.matchWrap();
        dlp.topMargin = Ui.dp(host, 2);
        texts.addView(desc, dlp);
        row.addView(texts, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        ImageView check = Widgets.icon(host, R.drawable.ic_check, p.primary, 20);
        LinearLayout.LayoutParams chlp = new LinearLayout.LayoutParams(
                Ui.dp(host, 20), Ui.dp(host, 20));
        chlp.setMarginStart(Ui.dp(host, 8));
        row.addView(check, chlp);
        row.setTag(check);
        styleColorRow(row, check, scheme, selected);
        return row;
    }

    private void styleColorRow(LinearLayout row, ImageView check, int scheme, boolean selected) {
        if (row == null) return;
        row.setSelected(selected);
        int rowTop = Theme.blend(p.surfaceContainer, p.surfaceLow, p.dark ? 0.12f : 0.22f);
        row.setBackground(selected
                ? Ui.ripple(Ui.gradientStroke(
                        Theme.blend(p.primaryContainer, p.surfaceLow, p.dark ? 0.05f : 0.16f),
                        p.primaryContainer,
                        Theme.alpha(p.primary, 0.55f), Ui.dp(host, 1.5f), Ui.dp(host, 16)),
                        p.ripple)
                : Ui.ripple(Ui.gradientStroke(rowTop, p.surfaceContainer,
                        Theme.alpha(p.outlineVariant, 0.34f), Ui.dp(host, 1), Ui.dp(host, 16)),
                        p.ripple));
        row.setElevation(Ui.dp(host, selected ? 1.5f : 1f));
        Motion.pressScale(row, 0.988f);
        if (check != null) {
            check.setVisibility(selected ? View.VISIBLE : View.INVISIBLE);
        }
        row.setContentDescription(Theme.SCHEME_NAMES[scheme] + "配色方案"
                + (selected ? "，已选中" : ""));
    }

    private String schemeSummary(int scheme) {
        int s = Theme.clampScheme(scheme);
        return "当前：" + Theme.SCHEME_NAMES[s] + " · " + Theme.SCHEME_DESCRIPTIONS[s];
    }

    private String themeModeSummary(int mode) {
        if (mode == 1) return "当前：始终使用浅色外观";
        if (mode == 2) return "当前：始终使用深色外观";
        boolean systemDark = (host.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        return systemDark ? "当前：跟随系统 · 系统为深色" : "当前：跟随系统 · 系统为浅色";
    }

    // ---------------------------------------------------------------- Writing

    private void buildWritingPage(LinearLayout content) {
        addSectionHeader(content, "每日目标", 4);
        LinearLayout goalCard = detailCard();
        content.addView(goalCard, Ui.matchWrap());

        final int[] goal = {store.getDailyGoal()};
        LinearLayout goalRow = Ui.row(host);
        goalRow.addView(Ui.text(host, "每日目标字数", 15f, p.onSurface, 600),
                Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView goalValue = Ui.text(host, Ui.formatNumber(goal[0]) + " 字",
                13f, p.primary, 700);
        goalRow.addView(goalValue);
        goalCard.addView(goalRow, Ui.matchWrap());

        TextView goalSub = Ui.text(host, "建议从 500–1000 字开始，保持节奏比追求数量更重要。",
                12f, p.onSurfaceVariant, 500);
        goalSub.setLineSpacing(0, 1.15f);
        LinearLayout.LayoutParams gslp = Ui.matchWrap();
        gslp.topMargin = Ui.dp(host, 4);
        goalCard.addView(goalSub, gslp);

        SliderView goalSlider = new SliderView(host, p, 500, 5000, 100, goal[0]);
        addSlider(goalCard, goalSlider);
        goalCard.addView(Widgets.scaleLabels(host, p, "500 字", "5,000 字"), Ui.matchWrap());
        goalSlider.setContentDescription("每日目标 " + Ui.formatNumber(goal[0]) + " 字");
        goalSlider.setOnValueChangeListener((value, fromUser) -> {
            goal[0] = value;
            goalValue.setText(Ui.formatNumber(value) + " 字");
            goalSlider.setContentDescription("每日目标 " + Ui.formatNumber(value) + " 字");
            store.setDailyGoal(value);
        });

        addSectionHeader(content, "保存行为", 18);
        LinearLayout autoCard = detailCard();
        content.addView(autoCard, Ui.matchWrap());
        LinearLayout autoRow = Ui.row(host);
        autoRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout autoTexts = Ui.column(host);
        autoTexts.addView(Ui.text(host, "自动保存", 15f, p.onSurface, 600));
        TextView autoSub = Ui.text(host, "写作时自动保存到本机；关闭后返回时仍会保存。",
                12f, p.onSurfaceVariant, 500);
        autoSub.setLineSpacing(0, 1.15f);
        LinearLayout.LayoutParams aslp = Ui.wrapWrap();
        aslp.topMargin = Ui.dp(host, 3);
        autoTexts.addView(autoSub, aslp);
        autoRow.addView(autoTexts, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        MaterialSwitch sw = Widgets.materialSwitch(host, p);
        sw.setContentDescription("自动保存");
        sw.setChecked(store.isAutoSave());
        sw.setOnCheckedChangeListener((buttonView, isChecked) -> store.setAutoSave(isChecked));
        LinearLayout.LayoutParams swlp = Ui.wrapWrap();
        swlp.setMarginStart(Ui.dp(host, 12));
        autoRow.addView(sw, swlp);
        autoRow.setOnClickListener(v -> sw.performClick());
        autoCard.addView(autoRow, Ui.matchWrap());
    }

    // ------------------------------------------------------------------- Data

    private void buildDataPage(LinearLayout content) {
        addSectionHeader(content, "导出", 4);
        LinearLayout exportGroup = Ui.column(host);
        addSettingRow(exportGroup, R.drawable.ic_export, "导出全部作品",
                "生成 TXT 文件保存到「下载/墨笺」", false, () -> {
                    try {
                        String path = store.exportAll();
                        host.snack("已导出：" + path);
                    } catch (Exception e) {
                        host.snack("导出失败：" + messageOf(e));
                    }
                });
        addSettingRow(exportGroup, R.drawable.ic_save, "导出完整备份",
                "作品、章节、统计与偏好设置保存为 JSON 文件", false, () -> {
                    try {
                        String path = store.exportBackup();
                        host.snack("备份已导出：" + path);
                    } catch (Exception e) {
                        host.snack("备份失败：" + messageOf(e));
                    }
                });
        content.addView(exportGroup, Ui.matchWrap());

        addSectionHeader(content, "恢复", 18);
        LinearLayout restoreGroup = Ui.column(host);
        addSettingRow(restoreGroup, R.drawable.ic_restore, "从备份恢复",
                "选择此前导出的 .json 备份文件，恢复作品与设置", false,
                () -> host.pickBackupFile());
        content.addView(restoreGroup, Ui.matchWrap());
        addHint(content, "导出的文件保存在本机「下载/墨笺」目录，不会上传到任何服务器。", 12);
    }

    private void buildResetPage(LinearLayout content) {
        addSectionHeader(content, "示例内容", 4);
        LinearLayout sampleGroup = Ui.column(host);
        addSettingRow(sampleGroup, R.drawable.ic_menu_book, "载入示例作品",
                "重新载入三本示例小说与近 7 天演示数据", false,
                () -> host.showConfirm("载入示例作品？",
                        "当前书架与写作统计将被示例内容替换，此操作不可撤销。",
                        "载入", true, () -> {
                            store.restoreSamples();
                            host.showTab(MainActivity.TAB_HOME);
                            host.snack("示例作品已载入");
                        }));
        content.addView(sampleGroup, Ui.matchWrap());

        addSectionHeader(content, "危险操作", 18);
        LinearLayout dangerGroup = Ui.column(host);
        addSettingRow(dangerGroup, R.drawable.ic_delete, "清空作品与统计",
                "删除本机上的全部作品、章节与写作记录", true,
                () -> host.showConfirm("清空所有作品？",
                        "此操作不可撤销，本机上的全部作品、章节和写作统计都会被删除。",
                        "清空", true, () -> {
                            store.clearAll();
                            host.showTab(MainActivity.TAB_HOME);
                            host.snack("已清空作品与统计");
                        }));
        content.addView(dangerGroup, Ui.matchWrap());
        addHint(content, "清空操作不可撤销，建议先在「导出与备份」中保存一份完整备份。", 12);
    }

    // ----------------------------------------------------------------- Motion

    private String motionSummary() {
        if (!store.isAnimationsEnabled()) return "总开关已关闭 · 点击细调";
        int off = 0;
        int count = Math.min(Motion.FEATURE_COUNT, store.getMotionFeatureCount());
        for (int i = 0; i < count; i++) {
            if (!store.isMotionFeatureEnabled(i)) off++;
        }
        if (off == 0) return "全部开启 · 页面、弹层与控件动效";
        return "已关闭 " + off + " 项 · 点击细调";
    }

    private void buildMotionPage(LinearLayout content) {
        final List<ToggleRow> detailRows = new ArrayList<>();

        addSectionHeader(content, "总开关", 4);
        LinearLayout masterGroup = Ui.column(host);
        addToggleRow(masterGroup, R.drawable.ic_motion, "界面动效",
                "关闭后忽略下方所有分类设置", store.isAnimationsEnabled(), checked -> {
                    store.setAnimationsEnabled(checked);
                    Motion.setAnimationsEnabled(checked);
                    for (ToggleRow row : detailRows) {
                        setToggleRowEnabled(row, checked);
                    }
                });
        content.addView(masterGroup, Ui.matchWrap());

        addSectionHeader(content, "页面与导航", 18);
        LinearLayout navGroup = Ui.column(host);
        addMotionToggle(navGroup, detailRows, Motion.FEATURE_SCREEN_TRANSITIONS,
                R.drawable.ic_arrow_back, "页面推入 / 返回过渡",
                "进入作品、工作台、编辑器等页面时的推入与返回");
        addMotionToggle(navGroup, detailRows, Motion.FEATURE_TAB_TRANSITIONS,
                R.drawable.ic_toc, "底部导航与设置二级页",
                "底部 Tab 切换及设置二级页面的方向过渡");
        addMotionToggle(navGroup, detailRows, Motion.FEATURE_COVER_FLIGHT,
                R.drawable.ic_menu_book, "书封共享元素飞行",
                "书封从书架飞入作品详情，返回时飞回原位");
        content.addView(navGroup, Ui.matchWrap());

        addSectionHeader(content, "弹层与主题", 18);
        LinearLayout overlayGroup = Ui.column(host);
        addMotionToggle(overlayGroup, detailRows, Motion.FEATURE_OVERLAYS,
                R.drawable.ic_arrow_up, "底部面板与对话框",
                "底部面板滑入滑出，对话框缩放淡入淡出");
        addMotionToggle(overlayGroup, detailRows, Motion.FEATURE_THEME_TRANSITIONS,
                R.drawable.ic_palette, "主题与配色切换",
                "深浅色与六套配色切换时的整屏交叉淡入");
        content.addView(overlayGroup, Ui.matchWrap());

        addSectionHeader(content, "内容与控件", 18);
        LinearLayout contentGroup = Ui.column(host);
        addMotionToggle(contentGroup, detailRows, Motion.FEATURE_LIST_DATA,
                R.drawable.ic_bar_chart, "列表与数据动效",
                "列表错峰入场、数字滚动、进度环与柱状图增长");
        addMotionToggle(contentGroup, detailRows, Motion.FEATURE_PRESS_NAV,
                R.drawable.ic_focus, "按钮与卡片按压",
                "按钮、卡片按压缩放与导航选中胶囊动画");
        addMotionToggle(contentGroup, detailRows, Motion.FEATURE_CONTROLS,
                R.drawable.ic_filter, "Segmented 与开关控件",
                "分段控件胶囊滑动与开关滑块过渡");
        addMotionToggle(contentGroup, detailRows, Motion.FEATURE_SNACKBAR,
                R.drawable.ic_info, "Snackbar 提示动画",
                "底部提示条淡入上移与自动淡出");
        content.addView(contentGroup, Ui.matchWrap());

        addHint(content, "关闭总开关后，下方所有分类动效会同时暂停；重新开启后恢复各自设置。", 12);
        boolean masterOn = store.isAnimationsEnabled();
        for (ToggleRow row : detailRows) setToggleRowEnabled(row, masterOn);
    }

    private void addMotionToggle(LinearLayout group, List<ToggleRow> collector, int feature,
                                 int iconRes, String title, String subtitle) {
        ToggleRow row = addToggleRow(group, iconRes, title, subtitle,
                store.isMotionFeatureEnabled(feature), checked -> {
                    store.setMotionFeatureEnabled(feature, checked);
                    Motion.setFeatureEnabled(feature, checked);
                });
        collector.add(row);
    }

    // ------------------------------------------------------------------ About

    private void buildAboutPage(LinearLayout content) {
        addSectionHeader(content, "关于墨笺", 4);
        LinearLayout card = detailCard();
        content.addView(card, Ui.matchWrap());

        LinearLayout top = Ui.row(host);
        FrameLayout badge = Widgets.logoBadge(host, p, 52);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                Ui.dp(host, 52), Ui.dp(host, 52));
        blp.setMarginEnd(Ui.dp(host, 14));
        top.addView(badge, blp);

        LinearLayout titles = Ui.column(host);
        titles.addView(Ui.serif(host, "墨笺", 22, p.onSurface, 700));
        TextView version = Ui.text(host,
                "版本 " + host.versionName() + " · Material Design 3",
                12f, p.onSurfaceVariant, 500);
        LinearLayout.LayoutParams vlp = Ui.wrapWrap();
        vlp.topMargin = Ui.dp(host, 3);
        titles.addView(version, vlp);
        top.addView(titles, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(top, Ui.matchWrap());

        TextView desc = Ui.text(host,
                "一款专注中文小说创作的本地码字工具。从灵感、章节到每日字数，陪你安静地把故事写完。",
                13f, p.onSurfaceVariant, 500);
        desc.setLineSpacing(0, 1.3f);
        LinearLayout.LayoutParams dlp = Ui.matchWrap();
        dlp.topMargin = Ui.dp(host, 14);
        card.addView(desc, dlp);

        LinearLayout traits = Ui.row(host);
        LinearLayout.LayoutParams trlp = Ui.matchWrap();
        trlp.topMargin = Ui.dp(host, 12);
        card.addView(traits, trlp);
        addChip(traits, "本地优先", p.primaryContainer, p.onPrimaryContainer, 0);
        addChip(traits, "离线可用", p.secondaryContainer, p.onSecondaryContainer, 6);
        addChip(traits, "无广告", p.tertiaryContainer, p.onTertiaryContainer, 6);

        LinearLayout privacy = Ui.row(host);
        privacy.setGravity(Gravity.TOP);
        privacy.setBackground(Ui.rounded(p.surfaceLow, Ui.dp(host, 14)));
        privacy.setPadding(Ui.dp(host, 12), Ui.dp(host, 10),
                Ui.dp(host, 12), Ui.dp(host, 10));
        ImageView info = Widgets.icon(host, R.drawable.ic_info, p.onSurfaceVariant, 16);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                Ui.dp(host, 16), Ui.dp(host, 16));
        ilp.setMarginEnd(Ui.dp(host, 8));
        privacy.addView(info, ilp);
        TextView note = Ui.text(host, "作品默认仅保存在本机。仅当你主动使用 AI 校对时，所选正文才会发送到你自行配置的模型接口。",
                12f, p.onSurfaceVariant, 500);
        note.setLineSpacing(0, 1.15f);
        privacy.addView(note, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams plp = Ui.matchWrap();
        plp.topMargin = Ui.dp(host, 14);
        card.addView(privacy, plp);
    }

    private void addChip(LinearLayout row, String text, int bg, int fg, int startMarginDp) {
        TextView chip = Widgets.chip(host, text, bg, fg);
        LinearLayout.LayoutParams lp = Ui.wrapWrap();
        if (startMarginDp > 0) lp.setMarginStart(Ui.dp(host, startMarginDp));
        row.addView(chip, lp);
    }

    // --------------------------------------------------------------- Controls

    private void addFieldLabel(LinearLayout card, String label, int topMarginDp) {
        TextView tv = Ui.text(host, label, 14f, p.onSurface, 600);
        addWithTopMargin(card, tv, topMarginDp);
    }

    private TextView addSliderHeader(LinearLayout card, String label, String value,
                                     int topMarginDp) {
        LinearLayout row = Ui.row(host);
        row.addView(Ui.text(host, label, 14f, p.onSurface, 600),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView valueView = Ui.text(host, value, 13f, p.primary, 700);
        row.addView(valueView);
        addWithTopMargin(card, row, topMarginDp);
        return valueView;
    }

    private void addSlider(LinearLayout card, View slider) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(host, 48));
        lp.topMargin = Ui.dp(host, 2);
        card.addView(slider, lp);
    }

    /** M3 outlined dropdown field (52dp touch height) opening a selection sheet. */
    private LinearLayout dropdownRow(String title, String[] options, int selectedIndex,
                                     String[] subtitles, IntConsumer onPick) {
        final int[] current = {Math.max(0, Math.min(options.length - 1, selectedIndex))};
        LinearLayout field = Ui.row(host);
        field.setGravity(Gravity.CENTER_VERTICAL);
        field.setMinimumHeight(Ui.dp(host, 52));
        field.setPadding(Ui.dp(host, 14), 0, Ui.dp(host, 12), 0);
        field.setBackground(Ui.ripple(Ui.roundedStroke(p.surfaceLow,
                Theme.alpha(p.outline, 0.75f), Ui.dp(host, 1), Ui.dp(host, Ui.RADIUS_INPUT)),
                p.ripple));
        field.setClipToOutline(true);
        field.setClickable(true);
        field.setFocusable(true);

        TextView valueView = Ui.text(host, options[current[0]], 14f, p.onSurface, 600);
        valueView.setSingleLine(true);
        valueView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        field.addView(valueView, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        ImageView arrow = Widgets.icon(host, R.drawable.ic_arrow_down,
                p.onSurfaceVariant, 18);
        LinearLayout.LayoutParams alp = Ui.wrapWrap();
        alp.setMarginStart(Ui.dp(host, 8));
        field.addView(arrow, alp);

        field.setContentDescription("选择：" + options[current[0]] + "，点击展开");
        field.setOnClickListener(v -> showOptionSheet(title, options, current[0],
                subtitles, index -> {
                    current[0] = index;
                    valueView.setText(options[index]);
                    field.setContentDescription("选择：" + options[index] + "，点击展开");
                    onPick.accept(index);
                }));
        return field;
    }

    private void showOptionSheet(String title, String[] options, int selectedIndex,
                                 String[] subtitles, IntConsumer onPick) {
        LinearLayout content = Ui.column(host);
        content.setPadding(Ui.dp(host, 20), Ui.dp(host, 4),
                Ui.dp(host, 20), Ui.dp(host, 16));
        if (title != null && !title.isEmpty()) {
            TextView header = Ui.serif(host, title, 20, p.onSurface, 700);
            LinearLayout.LayoutParams hlp = Ui.matchWrap();
            hlp.topMargin = Ui.dp(host, 4);
            hlp.bottomMargin = Ui.dp(host, 8);
            content.addView(header, hlp);
        }
        for (int i = 0; i < options.length; i++) {
            final int index = i;
            boolean selected = i == selectedIndex;
            LinearLayout row = Ui.row(host);
            row.setTag(Integer.valueOf(i));
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(Ui.dp(host, 52));
            row.setPadding(Ui.dp(host, 14), Ui.dp(host, 8),
                    Ui.dp(host, 14), Ui.dp(host, 8));
            row.setBackground(Ui.selectable(selected ? p.primaryContainer : Color.TRANSPARENT,
                    Ui.dp(host, Ui.RADIUS_BUTTON), p.ripple));
            row.setClickable(true);
            row.setFocusable(true);
            row.setContentDescription(options[i] + (selected ? "，已选中" : ""));

            LinearLayout texts = Ui.column(host);
            TextView label = Ui.text(host, options[i], 15f,
                    selected ? p.onPrimaryContainer : p.onSurface, selected ? 700 : 500);
            texts.addView(label, Ui.matchWrap());
            if (subtitles != null && i < subtitles.length && subtitles[i] != null) {
                TextView sub = Ui.text(host, subtitles[i], 12f, p.onSurfaceVariant, 500);
                texts.addView(sub, Ui.matchWrap());
            }
            row.addView(texts, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            FrameLayout checkBox = new FrameLayout(host);
            if (selected) {
                checkBox.addView(Widgets.icon(host, R.drawable.ic_check,
                        p.onPrimaryContainer, 20),
                        new FrameLayout.LayoutParams(Ui.dp(host, 20), Ui.dp(host, 20),
                                Gravity.CENTER));
            }
            LinearLayout.LayoutParams chlp = new LinearLayout.LayoutParams(
                    Ui.dp(host, 24), Ui.dp(host, 24));
            chlp.setMarginStart(Ui.dp(host, 12));
            row.addView(checkBox, chlp);
            content.addView(row, Ui.matchWrap());
        }

        final Dialog[] holder = new Dialog[1];
        holder[0] = host.showSheet(content);
        for (int i = 0; i < content.getChildCount(); i++) {
            View child = content.getChildAt(i);
            Object tag = child.getTag();
            if (tag instanceof Integer) {
                final int index = ((Integer) tag).intValue();
                child.setOnClickListener(v -> {
                    if (holder[0] != null) holder[0].dismiss();
                    onPick.accept(index);
                });
            }
        }
    }

    private void addWithTopMargin(LinearLayout parent, View child, int topMarginDp) {
        LinearLayout.LayoutParams lp = Ui.matchWrap();
        lp.topMargin = Ui.dp(host, topMarginDp);
        parent.addView(child, lp);
    }

    private static String messageOf(Exception e) {
        String msg = e.getMessage();
        return msg == null || msg.trim().isEmpty() ? "未知错误" : msg;
    }
}
