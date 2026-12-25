package com.mojian.writer.ui;

import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.app.Dialog;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import com.mojian.writer.MainActivity;
import com.mojian.writer.R;
import com.mojian.writer.data.Store;

import java.util.Locale;
import java.util.function.IntConsumer;

/** App preferences: theme, typography defaults, daily goal, data and about. */
public class SettingsScreen {
    private final MainActivity host;
    private final Store store;
    private final Theme.Palette p;
    private final boolean twoPane;

    // Shared draft state so 正文排版 and 默认纸张 live in separate cards while
    // sharing one fixed-height live preview.
    private int draftFontSize;
    private float draftLineSpacing;
    private int draftParagraph;
    private int draftIndent;
    private int draftFont;
    private int draftPaper;
    private FrameLayout previewBox;
    private TextView previewText;

    public SettingsScreen(MainActivity host) {
        this.host = host;
        this.store = host.store();
        this.p = host.palette();
        this.twoPane = Ui.twoPane(host);
    }

    public View build() {
        draftFontSize = store.getFontSize();
        draftLineSpacing = store.getLineSpacing();
        draftParagraph = store.getParagraphSpacing();
        draftIndent = store.getFirstLineIndent();
        draftFont = store.getFontFamily();
        draftPaper = store.getPaperStyle();

        FrameLayout root = new FrameLayout(host);
        root.setBackgroundColor(p.background);

        LinearLayout page = Ui.column(host);
        page.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        page.addView(buildTopBar(), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ScrollView scroll = new ScrollView(host);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        page.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        FrameLayout scrollInner = new FrameLayout(host);
        LinearLayout content = Ui.column(host);
        int avail = Ui.screenWidthPx(host) - (Ui.useRail(host) ? Ui.dp(host, 88) : 0);
        int contentW = Math.min(Ui.dp(host, 1320), avail);
        int padH = twoPane ? Ui.dp(host, 32) : Ui.dp(host, 20);
        content.setPadding(padH, Ui.dp(host, 8), padH, Ui.dp(host, 48));
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(
                contentW, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        scrollInner.addView(content, clp);
        scroll.addView(scrollInner, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        View theme = section("主题", buildThemeCard());
        View color = section("配色", buildColorCard());
        View typography = section("正文排版", buildTypographyCard());
        View paper = section("默认纸张", buildPaperCard());
        View writing = section("写作", buildWritingCard());
        View data = section("数据", buildDataCard());
        View about = section("关于", buildAboutCard());

        if (twoPane) {
            LinearLayout columns = Ui.row(host);
            columns.setGravity(Gravity.TOP);
            LinearLayout left = Ui.column(host);
            LinearLayout right = Ui.column(host);
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.52f);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.48f);
            rlp.setMarginStart(Ui.dp(host, 24));
            columns.addView(left, llp);
            columns.addView(right, rlp);
            content.addView(columns, Ui.matchWrap());

            left.addView(theme, Ui.matchWrap());
            addWithTopMargin(left, color, 18);
            addWithTopMargin(left, typography, 18);
            addWithTopMargin(left, paper, 18);

            right.addView(writing, Ui.matchWrap());
            addWithTopMargin(right, data, 18);
            addWithTopMargin(right, about, 18);
        } else {
            content.addView(theme, Ui.matchWrap());
            addWithTopMargin(content, color, 18);
            addWithTopMargin(content, typography, 18);
            addWithTopMargin(content, paper, 18);
            addWithTopMargin(content, writing, 18);
            addWithTopMargin(content, data, 18);
            addWithTopMargin(content, about, 18);
        }

        root.addView(page);
        return root;
    }

    private void addWithTopMargin(LinearLayout parent, View child, int topMarginDp) {
        LinearLayout.LayoutParams lp = Ui.matchWrap();
        lp.topMargin = Ui.dp(host, topMarginDp);
        parent.addView(child, lp);
    }

    private View buildTopBar() {
        LinearLayout bar = Ui.row(host);
        bar.setPadding(Ui.dp(host, twoPane ? 32 : 20), Ui.dp(host, 14),
                Ui.dp(host, twoPane ? 32 : 20), Ui.dp(host, 8));
        bar.setBackgroundColor(p.background);

        LinearLayout titles = Ui.column(host);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        titles.addView(Ui.serif(host, "设置", 24, p.onSurface, 700));
        TextView sub = Ui.text(host, "打造你的专属写作空间", 12, p.onSurfaceVariant, 500);
        LinearLayout.LayoutParams slp = Ui.wrapWrap();
        slp.topMargin = Ui.dp(host, 2);
        titles.addView(sub, slp);
        bar.addView(titles, tlp);

        bar.addView(Widgets.chip(host, "本地存储", p.primaryContainer, p.onPrimaryContainer));
        return bar;
    }

    private View section(String label, View card) {
        LinearLayout box = Ui.column(host);
        TextView title = Widgets.sectionLabel(host, p, label);
        LinearLayout.LayoutParams tlp = Ui.wrapWrap();
        tlp.setMarginStart(Ui.dp(host, 4));
        tlp.bottomMargin = Ui.dp(host, 8);
        box.addView(title, tlp);
        box.addView(card, Ui.matchWrap());
        return box;
    }

    private LinearLayout cardBody() {
        LinearLayout card = Widgets.card(host, p);
        card.setPadding(Ui.dp(host, 18), Ui.dp(host, 16), Ui.dp(host, 18), Ui.dp(host, 18));
        return card;
    }

    private View buildThemeCard() {
        LinearLayout card = cardBody();
        card.addView(Ui.text(host, "主题模式", 15, p.onSurface, 600), Ui.matchWrap());
        TextView themeSub = Ui.text(host, themeModeSummary(store.getThemeMode()),
                12, p.onSurfaceVariant, 500);
        LinearLayout.LayoutParams tslp = Ui.wrapWrap();
        tslp.topMargin = Ui.dp(host, 3);
        card.addView(themeSub, tslp);

        LinearLayout dropdown = dropdownRow("主题模式",
                new String[]{"跟随系统", "浅色", "深色"}, store.getThemeMode(), null, index -> {
                    store.setThemeMode(index);
                    themeSub.setText(themeModeSummary(index));
                    host.applyThemeChange();
                });
        addWithTopMargin(card, dropdown, 12);
        return card;
    }

    private View buildColorCard() {
        LinearLayout card = cardBody();
        final int[] selectedScheme = {Theme.clampScheme(store.getColorScheme())};
        TextView schemeSub = Ui.text(host, schemeSummary(selectedScheme[0]),
                12, p.onSurfaceVariant, 500);
        schemeSub.setLineSpacing(0, 1.2f);
        card.addView(schemeSub, Ui.matchWrap());

        final LinearLayout[] items = new LinearLayout[Theme.SCHEME_COUNT];
        final TextView[] labels = new TextView[Theme.SCHEME_COUNT];
        LinearLayout grid = Ui.column(host);
        addWithTopMargin(card, grid, 10);

        for (int rowIndex = 0; rowIndex < 2; rowIndex++) {
            LinearLayout row = Ui.row(host);
            for (int col = 0; col < 3; col++) {
                final int idx = rowIndex * 3 + col;
                if (idx >= Theme.SCHEME_COUNT) break;
                LinearLayout item = buildSchemeItem(idx, idx == selectedScheme[0]);
                items[idx] = item;
                labels[idx] = (TextView) item.getTag();
                item.setOnClickListener(v -> {
                    if (selectedScheme[0] == idx) return;
                    int oldIndex = selectedScheme[0];
                    selectedScheme[0] = idx;
                    styleSchemeItem(items[oldIndex], labels[oldIndex], false);
                    styleSchemeItem(items[idx], labels[idx], true);
                    schemeSub.setText(schemeSummary(idx));
                    store.setColorScheme(idx);
                    host.applyThemeChange();
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        0, Ui.dp(host, 48), 1f);
                if (col > 0) lp.setMarginStart(Ui.dp(host, 4));
                row.addView(item, lp);
            }
            addWithTopMargin(grid, row, rowIndex == 0 ? 0 : 6);
        }
        return card;
    }

    private View buildTypographyCard() {
        LinearLayout card = cardBody();
        TextView typoSub = Ui.text(host, "这些默认值会应用到新打开的章节，也可在编辑器内微调。",
                12, p.onSurfaceVariant, 500);
        typoSub.setLineSpacing(0, 1.2f);
        card.addView(typoSub, Ui.matchWrap());

        // 字号 Slider (15–22 sp, step 1) with explicit endpoint labels.
        final TextView sizeValue = addSliderHeader(card, "字号", draftFontSize + " sp", 14);
        SliderView sizeSlider = new SliderView(host, p, Store.MIN_FONT_SIZE, Store.MAX_FONT_SIZE, 1, draftFontSize);
        addSlider(card, sizeSlider);
        card.addView(sliderScaleLabels(Store.MIN_FONT_SIZE + " sp", Store.MAX_FONT_SIZE + " sp"),
                Ui.matchWrap());
        sizeSlider.setContentDescription("字号 " + draftFontSize + " sp");
        sizeSlider.setOnValueChangeListener((value, fromUser) -> {
            draftFontSize = value;
            sizeValue.setText(value + " sp");
            sizeSlider.setContentDescription("字号 " + value + " sp");
            store.setFontSize(value);
            refreshPreview();
        });

        // 行高 Slider (1.5–1.9, integer tenths so thumb and value always agree).
        int minTenths = Math.round(Store.MIN_LINE_SPACING * 10f);
        int maxTenths = Math.round(Store.MAX_LINE_SPACING * 10f);
        final int[] currentTenths = {Math.max(minTenths,
                Math.min(maxTenths, Math.round(draftLineSpacing * 10f)))};
        final TextView lineValue = addSliderHeader(card, "行高", formatTenths(currentTenths[0]), 10);
        SliderView lineSlider = new SliderView(host, p, minTenths, maxTenths, 1, currentTenths[0]);
        addSlider(card, lineSlider);
        card.addView(sliderScaleLabels(formatTenths(minTenths), formatTenths(maxTenths)),
                Ui.matchWrap());
        lineSlider.setContentDescription("行高 " + formatTenths(currentTenths[0]));
        lineSlider.setOnValueChangeListener((value, fromUser) -> {
            draftLineSpacing = value / 10f;
            lineValue.setText(formatTenths(value));
            lineSlider.setContentDescription("行高 " + formatTenths(value));
            store.setLineSpacing(draftLineSpacing);
            refreshPreview();
        });

        // 段距 / 首行缩进 / 正文字体：Dropdown 替代一排分段胶囊。
        addFieldLabel(card, "段距", 14);
        addWithTopMargin(card, dropdownRow("段距", Typography.PARA_LABELS, draftParagraph, null, index -> {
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
        addWithTopMargin(card, dropdownRow("正文字体", Typography.FONT_LABELS, draftFont, null, index -> {
            draftFont = index;
            store.setFontFamily(index);
            refreshPreview();
        }), 6);

        // Fixed-height preview card: bounded height, vertically centered, max 2 lines.
        previewBox = new FrameLayout(host);
        previewBox.setPadding(Ui.dp(host, 14), Ui.dp(host, 8), Ui.dp(host, 14), Ui.dp(host, 8));
        previewBox.setClipToOutline(true);
        LinearLayout.LayoutParams pblp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(host, 112));
        pblp.topMargin = Ui.dp(host, 14);
        card.addView(previewBox, pblp);

        previewText = Ui.text(host, "", draftFontSize, p.onSurface, 500);
        previewText.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        previewText.setMaxLines(2);
        previewText.setEllipsize(android.text.TextUtils.TruncateAt.END);
        previewText.setIncludeFontPadding(false);
        previewBox.addView(previewText, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT,
                Gravity.CENTER_VERTICAL));
        refreshPreview();
        return card;
    }

    private View buildPaperCard() {
        LinearLayout card = cardBody();
        TextView label = Ui.text(host, "默认纸张风格", 15, p.onSurface, 600);
        card.addView(label, Ui.matchWrap());
        addWithTopMargin(card, dropdownRow("默认纸张风格",
                new String[]{"跟随主题", "羊皮纸", "护眼绿", "石墨"}, draftPaper, null, index -> {
                    draftPaper = index;
                    store.setPaperStyle(index);
                    refreshPreview();
                }), 10);
        TextView paperSub = Ui.text(host, "切换后会同步更新上方预览卡与编辑器，也可在写作时随时更改。",
                12, p.onSurfaceVariant, 500);
        paperSub.setLineSpacing(0, 1.2f);
        addWithTopMargin(card, paperSub, 8);
        return card;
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

    private void addFieldLabel(LinearLayout card, String label, int topMarginDp) {
        TextView tv = Ui.text(host, label, 14, p.onSurface, 600);
        addWithTopMargin(card, tv, topMarginDp);
    }

    private TextView addSliderHeader(LinearLayout card, String label, String value, int topMarginDp) {
        LinearLayout row = Ui.row(host);
        row.addView(Ui.text(host, label, 14, p.onSurface, 600),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView valueView = Ui.text(host, value, 13, p.primary, 700);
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

    private View sliderScaleLabels(String minLabel, String maxLabel) {
        LinearLayout row = Ui.row(host);
        row.addView(Ui.text(host, minLabel, 11, p.onSurfaceVariant, 500));
        row.addView(Ui.spacer(host));
        row.addView(Ui.text(host, maxLabel, 11, p.onSurfaceVariant, 500));
        return row;
    }

    private static String formatTenths(int tenths) {
        return (tenths / 10) + "." + (Math.abs(tenths) % 10);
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
                Theme.alpha(p.outline, 0.75f), Ui.dp(host, 1), Ui.dp(host, Ui.RADIUS_INPUT)), p.ripple));
        field.setClipToOutline(true);
        field.setClickable(true);
        field.setFocusable(true);

        TextView valueView = Ui.text(host, options[current[0]], 14, p.onSurface, 600);
        valueView.setSingleLine(true);
        valueView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        field.addView(valueView, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        ImageView arrow = Widgets.icon(host, R.drawable.ic_arrow_down, p.onSurfaceVariant, 18);
        LinearLayout.LayoutParams alp = Ui.wrapWrap();
        alp.setMarginStart(Ui.dp(host, 8));
        field.addView(arrow, alp);

        field.setContentDescription("选择：" + options[current[0]] + "，点击展开");
        field.setOnClickListener(v -> {
            showOptionSheet(title, options, current[0], subtitles, index -> {
                current[0] = index;
                valueView.setText(options[index]);
                field.setContentDescription("选择：" + options[index] + "，点击展开");
                onPick.accept(index);
            });
        });
        return field;
    }

    private void showOptionSheet(String title, String[] options, int selectedIndex, String[] subtitles,
                                 IntConsumer onPick) {
        LinearLayout content = Ui.column(host);
        content.setPadding(Ui.dp(host, 20), Ui.dp(host, 4), Ui.dp(host, 20), Ui.dp(host, 16));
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
            row.setPadding(Ui.dp(host, 14), Ui.dp(host, 8), Ui.dp(host, 14), Ui.dp(host, 8));
            row.setBackground(Ui.selectable(selected ? p.primaryContainer : Color.TRANSPARENT,
                    Ui.dp(host, Ui.RADIUS_BUTTON), p.ripple));
            row.setClickable(true);
            row.setFocusable(true);
            row.setContentDescription(options[i] + (selected ? "，已选中" : ""));

            LinearLayout texts = Ui.column(host);
            TextView label = Ui.text(host, options[i], 15,
                    selected ? p.onPrimaryContainer : p.onSurface, selected ? 700 : 500);
            texts.addView(label, Ui.matchWrap());
            if (subtitles != null && i < subtitles.length && subtitles[i] != null) {
                TextView sub = Ui.text(host, subtitles[i], 12, p.onSurfaceVariant, 500);
                texts.addView(sub, Ui.matchWrap());
            }
            row.addView(texts, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            FrameLayout checkBox = new FrameLayout(host);
            if (selected) {
                checkBox.addView(Widgets.icon(host, R.drawable.ic_check, p.onPrimaryContainer, 20),
                        new FrameLayout.LayoutParams(Ui.dp(host, 20), Ui.dp(host, 20), Gravity.CENTER));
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

    private String schemeSummary(int scheme) {
        int s = Theme.clampScheme(scheme);
        return "当前：" + Theme.SCHEME_NAMES[s] + " · " + Theme.SCHEME_DESCRIPTIONS[s];
    }

    private LinearLayout buildSchemeItem(int scheme, boolean selected) {
        LinearLayout item = Ui.row(host);
        item.setGravity(Gravity.CENTER);
        item.setMinimumHeight(Ui.dp(host, 48));
        item.setPadding(Ui.dp(host, 4), 0, Ui.dp(host, 4), 0);
        item.setClickable(true);
        item.setFocusable(true);
        item.setClipToOutline(true);

        FrameLayout swatch = new FrameLayout(host);
        swatch.setBackground(Ui.gradient(Theme.swatchStart(scheme), Theme.swatchEnd(scheme),
                Ui.dp(host, 999)));
        LinearLayout.LayoutParams swlp = new LinearLayout.LayoutParams(
                Ui.dp(host, 20), Ui.dp(host, 20));
        swlp.setMarginEnd(Ui.dp(host, 6));
        item.addView(swatch, swlp);

        TextView label = Ui.text(host, Theme.SCHEME_NAMES[Theme.clampScheme(scheme)],
                12, p.onSurfaceVariant, 600);
        label.setSingleLine(true);
        item.addView(label);
        item.setTag(label);
        item.setContentDescription(Theme.SCHEME_NAMES[Theme.clampScheme(scheme)]
                + "配色方案" + (selected ? "，已选中" : ""));
        styleSchemeItem(item, label, selected);
        return item;
    }

    private void styleSchemeItem(LinearLayout item, TextView label, boolean selected) {
        if (item == null || label == null) return;
        item.setSelected(selected);
        if (selected) {
            item.setBackground(Ui.ripple(Ui.rounded(p.primaryContainer, Ui.dp(host, 12)),
                    Theme.alpha(p.onPrimaryContainer, 0.12f)));
            label.setTextColor(p.onPrimaryContainer);
            label.setTypeface(Ui.typeface("sans-serif", 700));
        } else {
            item.setBackground(Ui.selectable(Color.TRANSPARENT, Ui.dp(host, 12), p.ripple));
            label.setTextColor(p.onSurfaceVariant);
            label.setTypeface(Ui.typeface("sans-serif", 600));
        }
        item.setContentDescription(label.getText().toString() + "配色方案" + (selected ? "，已选中" : ""));
    }

    private String themeModeSummary(int mode) {
        if (mode == 1) return "始终使用浅色外观";
        if (mode == 2) return "始终使用深色外观";
        boolean systemDark = (host.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        return systemDark ? "跟随系统 · 当前为深色" : "跟随系统 · 当前为浅色";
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

    private View buildWritingCard() {
        LinearLayout card = Widgets.card(host, p);
        card.setPadding(Ui.dp(host, 18), Ui.dp(host, 17), Ui.dp(host, 18), Ui.dp(host, 18));

        LinearLayout goalRow = Ui.row(host);
        goalRow.addView(Ui.text(host, "每日目标字数", 15, p.onSurface, 600),
                Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final int[] goal = {store.getDailyGoal()};
        TextView goalValue = Ui.text(host, Ui.formatNumber(goal[0]) + " 字", 13, p.primary, 700);
        goalRow.addView(goalValue);
        card.addView(goalRow, Ui.matchWrap());

        TextView goalSub = Ui.text(host, "建议从 500–1000 字开始，保持节奏比追求数量更重要。",
                12, p.onSurfaceVariant, 500);
        goalSub.setLineSpacing(0, 1.15f);
        LinearLayout.LayoutParams gslp = Ui.wrapWrap();
        gslp.topMargin = Ui.dp(host, 4);
        card.addView(goalSub, gslp);

        SliderView goalSlider = new SliderView(host, p, 500, 5000, 100, goal[0]);
        addSlider(card, goalSlider);
        card.addView(sliderScaleLabels("500 字", "5,000 字"), Ui.matchWrap());
        goalSlider.setContentDescription("每日目标 " + Ui.formatNumber(goal[0]) + " 字");
        goalSlider.setOnValueChangeListener((value, fromUser) -> {
            goal[0] = value;
            goalValue.setText(Ui.formatNumber(value) + " 字");
            goalSlider.setContentDescription("每日目标 " + Ui.formatNumber(value) + " 字");
            store.setDailyGoal(value);
        });

        card.addView(divider(Ui.dp(host, 16), Ui.dp(host, 16)));

        LinearLayout autoRow = Ui.row(host);
        autoRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout autoTexts = Ui.column(host);
        autoTexts.addView(Ui.text(host, "自动保存", 15, p.onSurface, 600));
        TextView autoSub = Ui.text(host, "写作时自动保存到本机；关闭后返回时仍会保存。",
                12, p.onSurfaceVariant, 500);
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
        card.addView(autoRow, Ui.matchWrap());
        return card;
    }

    private View buildDataCard() {
        LinearLayout card = Widgets.card(host, p);
        card.setPadding(Ui.dp(host, 8), Ui.dp(host, 8), Ui.dp(host, 8), Ui.dp(host, 8));

        LinearLayout exportRow = actionRow(R.drawable.ic_export, p.surfaceHigh,
                p.onSurfaceVariant, "导出全部作品",
                "生成 TXT 文件保存到「下载/墨笺」", p.onSurface, () -> {
                    try {
                        String path = store.exportAll();
                        host.snack("已导出：" + path);
                    } catch (Exception e) {
                        host.snack("导出失败：" + messageOf(e));
                    }
                });
        card.addView(exportRow, Ui.matchWrap());

        card.addView(divider(Ui.dp(host, 12), Ui.dp(host, 4)));

        LinearLayout backupRow = actionRow(R.drawable.ic_save, p.primaryContainer,
                p.onPrimaryContainer, "导出完整备份",
                "作品、章节、统计与偏好设置保存为 JSON 文件", p.onSurface, () -> {
                    try {
                        String path = store.exportBackup();
                        host.snack("备份已导出：" + path);
                    } catch (Exception e) {
                        host.snack("备份失败：" + messageOf(e));
                    }
                });
        card.addView(backupRow, Ui.matchWrap());

        card.addView(divider(Ui.dp(host, 12), Ui.dp(host, 4)));

        LinearLayout restoreRow = actionRow(R.drawable.ic_restore, p.tertiaryContainer,
                p.onTertiaryContainer, "从备份恢复",
                "选择此前导出的 .json 备份文件，恢复作品与设置", p.onSurface,
                () -> host.pickBackupFile());
        card.addView(restoreRow, Ui.matchWrap());

        card.addView(divider(Ui.dp(host, 12), Ui.dp(host, 4)));

        LinearLayout sampleRow = actionRow(R.drawable.ic_menu_book, p.secondaryContainer,
                p.onSecondaryContainer, "载入示例作品",
                "重新载入三本示例小说与近 7 天演示数据", p.onSurface, () ->
                        host.showConfirm("载入示例作品？",
                                "当前书架与写作统计将被示例内容替换，此操作不可撤销。",
                                "载入", true, () -> {
                                    store.restoreSamples();
                                    host.showTab(MainActivity.TAB_HOME);
                                    host.snack("示例作品已载入");
                                }));
        card.addView(sampleRow, Ui.matchWrap());

        card.addView(divider(Ui.dp(host, 12), Ui.dp(host, 4)));

        LinearLayout clearRow = actionRow(R.drawable.ic_delete, p.errorContainer,
                p.error, "清空作品与统计",
                "删除本机上的全部作品、章节与写作记录", p.error, () ->
                        host.showConfirm("清空所有作品？",
                                "此操作不可撤销，本机上的全部作品、章节和写作统计都会被删除。",
                                "清空", true, () -> {
                                    store.clearAll();
                                    host.showTab(MainActivity.TAB_HOME);
                                    host.snack("已清空作品与统计");
                                }));
        card.addView(clearRow, Ui.matchWrap());
        return card;
    }

    private LinearLayout actionRow(int iconRes, int iconBg, int iconTint,
                                   String title, String subtitle, int titleColor, Runnable onClick) {
        LinearLayout row = Ui.row(host);
        row.setPadding(Ui.dp(host, 10), Ui.dp(host, 11), Ui.dp(host, 10), Ui.dp(host, 11));
        row.setBackground(Ui.selectable(Color.TRANSPARENT, Ui.dp(host, 16), p.ripple));
        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(v -> onClick.run());

        FrameLayout circle = new FrameLayout(host);
        circle.setBackground(Ui.rounded(iconBg, Ui.dp(host, 999)));
        circle.addView(Widgets.icon(host, iconRes, iconTint, 19),
                new FrameLayout.LayoutParams(Ui.dp(host, 19), Ui.dp(host, 19), Gravity.CENTER));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(Ui.dp(host, 40), Ui.dp(host, 40));
        clp.setMarginEnd(Ui.dp(host, 12));
        row.addView(circle, clp);

        LinearLayout texts = Ui.column(host);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        texts.addView(Ui.text(host, title, 15, titleColor, 600));
        TextView sub = Ui.text(host, subtitle, 12, p.onSurfaceVariant, 500);
        sub.setLineSpacing(0, 1.15f);
        LinearLayout.LayoutParams slp = Ui.wrapWrap();
        slp.topMargin = Ui.dp(host, 3);
        texts.addView(sub, slp);
        row.addView(texts, tlp);

        ImageView chevron = Widgets.icon(host, R.drawable.ic_chevron_right, p.outline, 20);
        LinearLayout.LayoutParams chlp = new LinearLayout.LayoutParams(Ui.dp(host, 20), Ui.dp(host, 20));
        chlp.setMarginStart(Ui.dp(host, 8));
        row.addView(chevron, chlp);
        return row;
    }

    private View buildAboutCard() {
        LinearLayout card = Widgets.card(host, p);
        card.setPadding(Ui.dp(host, 18), Ui.dp(host, 18), Ui.dp(host, 18), Ui.dp(host, 18));

        LinearLayout top = Ui.row(host);
        FrameLayout badge = Widgets.logoBadge(host, p, 52);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(Ui.dp(host, 52), Ui.dp(host, 52));
        blp.setMarginEnd(Ui.dp(host, 14));
        top.addView(badge, blp);

        LinearLayout titles = Ui.column(host);
        titles.addView(Ui.serif(host, "墨笺", 22, p.onSurface, 700));
        TextView version = Ui.text(host, "版本 " + host.versionName() + " · Material Design 3",
                12, p.onSurfaceVariant, 500);
        LinearLayout.LayoutParams vlp = Ui.wrapWrap();
        vlp.topMargin = Ui.dp(host, 3);
        titles.addView(version, vlp);
        top.addView(titles, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(top, Ui.matchWrap());

        TextView desc = Ui.text(host,
                "一款专注中文小说创作的本地码字工具。从灵感、章节到每日字数，陪你安静地把故事写完。",
                13, p.onSurfaceVariant, 500);
        desc.setLineSpacing(0, 1.3f);
        LinearLayout.LayoutParams dlp = Ui.matchWrap();
        dlp.topMargin = Ui.dp(host, 14);
        card.addView(desc, dlp);

        TextView traits = Ui.text(host, "本地优先 · 离线可用 · 无广告", 12, p.onSurfaceVariant, 600);
        LinearLayout.LayoutParams trlp = Ui.wrapWrap();
        trlp.topMargin = Ui.dp(host, 10);
        card.addView(traits, trlp);

        LinearLayout privacy = Ui.row(host);
        privacy.setGravity(Gravity.TOP);
        privacy.setBackground(Ui.rounded(p.surfaceContainer, Ui.dp(host, 14)));
        privacy.setPadding(Ui.dp(host, 12), Ui.dp(host, 10), Ui.dp(host, 12), Ui.dp(host, 10));
        ImageView info = Widgets.icon(host, R.drawable.ic_info, p.onSurfaceVariant, 16);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(Ui.dp(host, 16), Ui.dp(host, 16));
        ilp.setMarginEnd(Ui.dp(host, 8));
        privacy.addView(info, ilp);
        TextView note = Ui.text(host, "所有作品仅保存在本机，不会上传到任何服务器。",
                12, p.onSurfaceVariant, 500);
        note.setLineSpacing(0, 1.15f);
        privacy.addView(note, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams plp = Ui.matchWrap();
        plp.topMargin = Ui.dp(host, 14);
        card.addView(privacy, plp);
        return card;
    }

    private static String messageOf(Exception e) {
        String msg = e.getMessage();
        return msg == null || msg.trim().isEmpty() ? "未知错误" : msg;
    }

    private View divider(int topMargin, int bottomMargin) {
        View v = new View(host);
        v.setBackgroundColor(Theme.alpha(p.outlineVariant, 0.65f));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(host, 1)));
        lp.setMargins(0, topMargin, 0, bottomMargin);
        v.setLayoutParams(lp);
        return v;
    }


}
