package com.mojian.writer.ui;

import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import com.mojian.writer.MainActivity;
import com.mojian.writer.R;
import com.mojian.writer.data.Store;

import java.util.Locale;

/** App preferences: theme, typography defaults, daily goal, data and about. */
public class SettingsScreen {
    private final MainActivity host;
    private final Store store;
    private final Theme.Palette p;
    private final boolean twoPane;

    public SettingsScreen(MainActivity host) {
        this.host = host;
        this.store = host.store();
        this.p = host.palette();
        this.twoPane = Ui.twoPane(host);
    }

    public View build() {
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
        content.setPadding(padH, Ui.dp(host, 8), padH, Ui.dp(host, 40));
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(
                contentW, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        scrollInner.addView(content, clp);
        scroll.addView(scrollInner, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        View appearance = section("外观", buildAppearanceCard());
        View writing = section("写作", buildWritingCard());
        View data = section("数据", buildDataCard());
        View about = section("关于", buildAboutCard());

        if (twoPane) {
            LinearLayout columns = Ui.row(host);
            columns.setGravity(Gravity.TOP);
            LinearLayout left = Ui.column(host);
            LinearLayout right = Ui.column(host);
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.5f);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.5f);
            rlp.setMarginStart(Ui.dp(host, 24));
            columns.addView(left, llp);
            columns.addView(right, rlp);
            content.addView(columns, Ui.matchWrap());

            left.addView(appearance, Ui.matchWrap());
            LinearLayout.LayoutParams wlp = Ui.matchWrap();
            wlp.topMargin = Ui.dp(host, 20);
            left.addView(writing, wlp);

            right.addView(data, Ui.matchWrap());
            LinearLayout.LayoutParams alp = Ui.matchWrap();
            alp.topMargin = Ui.dp(host, 20);
            right.addView(about, alp);
        } else {
            content.addView(appearance, Ui.matchWrap());
            LinearLayout.LayoutParams wlp = Ui.matchWrap();
            wlp.topMargin = Ui.dp(host, 20);
            content.addView(writing, wlp);
            LinearLayout.LayoutParams dlp = Ui.matchWrap();
            dlp.topMargin = Ui.dp(host, 20);
            content.addView(data, dlp);
            LinearLayout.LayoutParams alp = Ui.matchWrap();
            alp.topMargin = Ui.dp(host, 20);
            content.addView(about, alp);
        }

        root.addView(page);
        return root;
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

    private View buildAppearanceCard() {
        LinearLayout card = Widgets.card(host, p);
        card.setPadding(Ui.dp(host, 18), Ui.dp(host, 17), Ui.dp(host, 18), Ui.dp(host, 18));

        card.addView(Ui.text(host, "主题模式", 15, p.onSurface, 600), Ui.matchWrap());
        TextView themeSub = Ui.text(host, themeModeSummary(store.getThemeMode()),
                12, p.onSurfaceVariant, 500);
        LinearLayout.LayoutParams tslp = Ui.wrapWrap();
        tslp.topMargin = Ui.dp(host, 3);
        card.addView(themeSub, tslp);

        SegmentedView themeSeg = new SegmentedView(host, p,
                new String[]{"跟随系统", "浅色", "深色"},
                new int[]{R.drawable.ic_auto, R.drawable.ic_sun, R.drawable.ic_moon},
                store.getThemeMode(), index -> {
                    store.setThemeMode(index);
                    themeSub.setText(themeModeSummary(index));
                    host.applyThemeChange();
                });
        LinearLayout.LayoutParams tlp = Ui.matchWrap();
        tlp.topMargin = Ui.dp(host, 10);
        card.addView(themeSeg, tlp);

        card.addView(divider(Ui.dp(host, 16), Ui.dp(host, 14)));

        card.addView(Ui.text(host, "配色方案", 15, p.onSurface, 600), Ui.matchWrap());
        final int[] selectedScheme = {Theme.clampScheme(store.getColorScheme())};
        TextView schemeSub = Ui.text(host, schemeSummary(selectedScheme[0]),
                12, p.onSurfaceVariant, 500);
        schemeSub.setLineSpacing(0, 1.15f);
        LinearLayout.LayoutParams sclp = Ui.wrapWrap();
        sclp.topMargin = Ui.dp(host, 3);
        card.addView(schemeSub, sclp);

        final LinearLayout[] schemeTiles = new LinearLayout[Theme.SCHEME_COUNT];
        final TextView[] schemeLabels = new TextView[Theme.SCHEME_COUNT];
        LinearLayout schemeGrid = Ui.column(host);
        LinearLayout.LayoutParams sglp = Ui.matchWrap();
        sglp.topMargin = Ui.dp(host, 10);
        card.addView(schemeGrid, sglp);
        for (int rowIndex = 0; rowIndex < 2; rowIndex++) {
            LinearLayout row = Ui.row(host);
            row.setGravity(Gravity.TOP);
            for (int col = 0; col < 3; col++) {
                final int idx = rowIndex * 3 + col;
                if (idx >= Theme.SCHEME_COUNT) break;
                LinearLayout tile = buildSchemeTile(idx, idx == selectedScheme[0]);
                TextView label = (TextView) tile.getTag();
                schemeTiles[idx] = tile;
                schemeLabels[idx] = label;
                tile.setOnClickListener(v -> {
                    if (selectedScheme[0] == idx) return;
                    int oldIndex = selectedScheme[0];
                    selectedScheme[0] = idx;
                    styleSchemeTile(schemeTiles[oldIndex], schemeLabels[oldIndex], false);
                    styleSchemeTile(schemeTiles[idx], schemeLabels[idx], true);
                    schemeSub.setText(schemeSummary(idx));
                    store.setColorScheme(idx);
                    host.applyThemeChange();
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (col > 0) lp.setMarginStart(Ui.dp(host, 8));
                row.addView(tile, lp);
            }
            LinearLayout.LayoutParams rlp = Ui.matchWrap();
            if (rowIndex > 0) rlp.topMargin = Ui.dp(host, 8);
            schemeGrid.addView(row, rlp);
        }

        card.addView(divider(Ui.dp(host, 16), Ui.dp(host, 16)));

        card.addView(Ui.text(host, "正文排版", 15, p.onSurface, 600), Ui.matchWrap());
        TextView typoSub = Ui.text(host,
                "这些默认值会同步到编辑器与阅读预览，也可在编辑器内随时微调。",
                12, p.onSurfaceVariant, 500);
        typoSub.setLineSpacing(0, 1.15f);
        LinearLayout.LayoutParams tslp2 = Ui.wrapWrap();
        tslp2.topMargin = Ui.dp(host, 3);
        card.addView(typoSub, tslp2);

        final int[] currentSize = {store.getFontSize()};
        final float[] currentSpacing = {store.getLineSpacing()};
        final int[] currentParagraph = {store.getParagraphSpacing()};
        final int[] currentIndent = {store.getFirstLineIndent()};
        final int[] currentFont = {store.getFontFamily()};
        final int[] selectedPaper = {store.getPaperStyle()};
        final Runnable[] applyPreview = new Runnable[1];

        LinearLayout sizeRow = Ui.row(host);
        LinearLayout.LayoutParams srlp = Ui.matchWrap();
        srlp.topMargin = Ui.dp(host, 14);
        sizeRow.addView(Ui.text(host, "字号", 14, p.onSurface, 600),
                Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView sizeValue = Ui.text(host, currentSize[0] + " sp", 13, p.primary, 700);
        sizeRow.addView(sizeValue);
        card.addView(sizeRow, srlp);

        SeekBar sizeSeek = styledSeekBar();
        sizeSeek.setMax(Store.MAX_FONT_SIZE - Store.MIN_FONT_SIZE);
        sizeSeek.setProgress(Math.max(0, Math.min(Store.MAX_FONT_SIZE - Store.MIN_FONT_SIZE,
                currentSize[0] - Store.MIN_FONT_SIZE)));
        LinearLayout.LayoutParams ssklp = Ui.matchWrap();
        ssklp.topMargin = Ui.dp(host, 6);
        card.addView(sizeSeek, ssklp);
        sizeSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                currentSize[0] = Store.MIN_FONT_SIZE + progress;
                sizeValue.setText(currentSize[0] + " sp");
                store.setFontSize(currentSize[0]);
                applyPreview[0].run();
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });

        LinearLayout spacingRow = Ui.row(host);
        LinearLayout.LayoutParams splp = Ui.matchWrap();
        splp.topMargin = Ui.dp(host, 8);
        spacingRow.addView(Ui.text(host, "行高", 14, p.onSurface, 600),
                Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final String[] spacingText = {String.format(Locale.CHINA, "%.1f", currentSpacing[0])};
        TextView spacingValue = Ui.text(host, spacingText[0], 13, p.primary, 700);
        spacingRow.addView(spacingValue);
        card.addView(spacingRow, splp);

        SeekBar spacingSeek = styledSeekBar();
        spacingSeek.setMax(4);
        spacingSeek.setProgress(Math.max(0, Math.min(4,
                Math.round((currentSpacing[0] - Store.MIN_LINE_SPACING) / 0.1f))));
        LinearLayout.LayoutParams sslp2 = Ui.matchWrap();
        sslp2.topMargin = Ui.dp(host, 6);
        card.addView(spacingSeek, sslp2);
        spacingSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                currentSpacing[0] = Store.MIN_LINE_SPACING + progress * 0.1f;
                spacingText[0] = String.format(Locale.CHINA, "%.1f", currentSpacing[0]);
                spacingValue.setText(spacingText[0]);
                store.setLineSpacing(currentSpacing[0]);
                applyPreview[0].run();
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });

        TextView paragraphLabel = Widgets.sectionLabel(host, p, "段距");
        LinearLayout.LayoutParams plp = Ui.matchWrap();
        plp.topMargin = Ui.dp(host, 12);
        card.addView(paragraphLabel, plp);
        SegmentedView paragraphSeg = new SegmentedView(host, p, Typography.PARA_LABELS,
                currentParagraph[0], index -> {
                    currentParagraph[0] = index;
                    store.setParagraphSpacing(index);
                    applyPreview[0].run();
                });
        LinearLayout.LayoutParams pglp = Ui.matchWrap();
        pglp.topMargin = Ui.dp(host, 8);
        card.addView(paragraphSeg, pglp);

        TextView indentLabel = Widgets.sectionLabel(host, p, "首行缩进");
        LinearLayout.LayoutParams illp = Ui.matchWrap();
        illp.topMargin = Ui.dp(host, 12);
        card.addView(indentLabel, illp);
        SegmentedView indentSeg = new SegmentedView(host, p, new String[]{"0 字符", "2 字符"},
                currentIndent[0] >= 2 ? 1 : 0, index -> {
                    currentIndent[0] = index == 0 ? 0 : 2;
                    store.setFirstLineIndent(currentIndent[0]);
                    applyPreview[0].run();
                });
        LinearLayout.LayoutParams iglp = Ui.matchWrap();
        iglp.topMargin = Ui.dp(host, 8);
        card.addView(indentSeg, iglp);

        TextView fontLabel = Widgets.sectionLabel(host, p, "正文字体");
        LinearLayout.LayoutParams fllp = Ui.matchWrap();
        fllp.topMargin = Ui.dp(host, 12);
        card.addView(fontLabel, fllp);
        SegmentedView fontSeg = new SegmentedView(host, p, Typography.FONT_LABELS,
                currentFont[0], index -> {
                    currentFont[0] = index;
                    store.setFontFamily(index);
                    applyPreview[0].run();
                });
        LinearLayout.LayoutParams fglp = Ui.matchWrap();
        fglp.topMargin = Ui.dp(host, 8);
        card.addView(fontSeg, fglp);

        LinearLayout previewBox = Ui.column(host);
        previewBox.setPadding(Ui.dp(host, 14), Ui.dp(host, 12), Ui.dp(host, 14), Ui.dp(host, 12));
        LinearLayout.LayoutParams pblp = Ui.matchWrap();
        pblp.topMargin = Ui.dp(host, 12);
        card.addView(previewBox, pblp);

        final TextView preview = Ui.text(host, "", currentSize[0], p.onSurface, 500);
        previewBox.addView(preview, Ui.matchWrap());

        applyPreview[0] = () -> {
            int[] colors = previewColors(selectedPaper[0]);
            previewBox.setBackground(Ui.rounded(colors[0], Ui.dp(host, 16)));
            preview.setTextColor(colors[1]);
            preview.setTypeface(Ui.typeface(Typography.fontFamily(currentFont[0]), 500));
            preview.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, currentSize[0]);
            preview.setLineSpacing(0, currentSpacing[0]);
            int indentPx = Typography.indentPx(host, currentIndent[0], currentSize[0]);
            int paraPx = Typography.paragraphExtraPx(host, currentParagraph[0]);
            String sample = "字里行间，皆是远方。\n\n每一个故事，都值得被认真写下。";
            preview.setText(Typography.format(sample, indentPx, paraPx));
        };
        applyPreview[0].run();

        card.addView(divider(Ui.dp(host, 16), Ui.dp(host, 14)));

        card.addView(Ui.text(host, "默认纸张", 15, p.onSurface, 600), Ui.matchWrap());
        SegmentedView paperSeg = new SegmentedView(host, p,
                new String[]{"跟随主题", "羊皮纸", "护眼绿", "石墨"}, selectedPaper[0], index -> {
                    selectedPaper[0] = index;
                    store.setPaperStyle(index);
                    applyPreview[0].run();
                });
        LinearLayout.LayoutParams pslp = Ui.matchWrap();
        pslp.topMargin = Ui.dp(host, 10);
        card.addView(paperSeg, pslp);

        TextView paperSub = Ui.text(host, "仅在编辑器中生效，可随时切换。", 12, p.onSurfaceVariant, 500);
        LinearLayout.LayoutParams psub = Ui.wrapWrap();
        psub.topMargin = Ui.dp(host, 8);
        card.addView(paperSub, psub);
        return card;
    }

    private String schemeSummary(int scheme) {
        int s = Theme.clampScheme(scheme);
        return "当前：" + Theme.SCHEME_NAMES[s] + " · " + Theme.SCHEME_DESCRIPTIONS[s];
    }

    private LinearLayout buildSchemeTile(int scheme, boolean selected) {
        LinearLayout tile = Ui.row(host);
        tile.setGravity(Gravity.CENTER);
        tile.setMinimumHeight(Ui.dp(host, 44));
        tile.setPadding(Ui.dp(host, 8), Ui.dp(host, 8), Ui.dp(host, 8), Ui.dp(host, 8));
        tile.setClickable(true);
        tile.setFocusable(true);
        tile.setClipToOutline(true);

        FrameLayout swatch = new FrameLayout(host);
        swatch.setBackground(Ui.gradient(Theme.swatchStart(scheme), Theme.swatchEnd(scheme),
                Ui.dp(host, 999)));
        LinearLayout.LayoutParams swlp = new LinearLayout.LayoutParams(
                Ui.dp(host, 22), Ui.dp(host, 22));
        swlp.setMarginEnd(Ui.dp(host, 7));
        tile.addView(swatch, swlp);

        TextView label = Ui.text(host, Theme.SCHEME_NAMES[Theme.clampScheme(scheme)],
                12, p.onSurfaceVariant, 600);
        label.setSingleLine(true);
        tile.addView(label);
        tile.setTag(label);
        styleSchemeTile(tile, label, selected);
        return tile;
    }

    private void styleSchemeTile(LinearLayout tile, TextView label, boolean selected) {
        if (tile == null || label == null) return;
        if (selected) {
            tile.setBackground(Ui.ripple(
                    Ui.roundedStroke(p.primaryContainer, p.primary,
                            Ui.dp(host, 1.5f), Ui.dp(host, 16)),
                    Theme.alpha(p.onPrimaryContainer, 0.12f)));
            label.setTextColor(p.onPrimaryContainer);
            label.setTypeface(Ui.typeface("sans-serif", 700));
        } else {
            tile.setBackground(Ui.ripple(
                    Ui.roundedStroke(p.surfaceContainer,
                            Theme.alpha(p.outlineVariant, 0.55f),
                            Ui.dp(host, 1), Ui.dp(host, 16)), p.ripple));
            label.setTextColor(p.onSurfaceVariant);
            label.setTypeface(Ui.typeface("sans-serif", 600));
        }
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

        SeekBar goalSeek = styledSeekBar();
        goalSeek.setMax(45);
        goalSeek.setProgress(Math.max(0, Math.min(45, (goal[0] - 500) / 100)));
        LinearLayout.LayoutParams gsklp = Ui.matchWrap();
        gsklp.topMargin = Ui.dp(host, 8);
        card.addView(goalSeek, gsklp);

        goalSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                goal[0] = 500 + progress * 100;
                goalValue.setText(Ui.formatNumber(goal[0]) + " 字");
                store.setDailyGoal(goal[0]);
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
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

        LinearLayout chips = Ui.row(host);
        LinearLayout.LayoutParams chlp = Ui.wrapWrap();
        chlp.topMargin = Ui.dp(host, 12);
        chips.addView(Widgets.chip(host, "本地优先", p.primaryContainer, p.onPrimaryContainer));
        TextView c2 = Widgets.chip(host, "离线可用", p.secondaryContainer, p.onSecondaryContainer);
        LinearLayout.LayoutParams c2lp = Ui.wrapWrap();
        c2lp.setMarginStart(Ui.dp(host, 7));
        chips.addView(c2, c2lp);
        TextView c3 = Widgets.chip(host, "无广告", p.tertiaryContainer, p.onTertiaryContainer);
        LinearLayout.LayoutParams c3lp = Ui.wrapWrap();
        c3lp.setMarginStart(Ui.dp(host, 7));
        chips.addView(c3, c3lp);
        card.addView(chips, chlp);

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

    private SeekBar styledSeekBar() {
        SeekBar sb = new SeekBar(host);
        sb.setProgressTintList(ColorStateList.valueOf(p.primary));
        sb.setProgressBackgroundTintList(ColorStateList.valueOf(p.surfaceHighest));
        sb.setThumbTintList(ColorStateList.valueOf(p.primary));
        // Horizontal padding keeps the thumb fully visible at min / max values.
        sb.setPadding(Ui.dp(host, 12), Ui.dp(host, 6), Ui.dp(host, 12), Ui.dp(host, 6));
        return sb;
    }
}
