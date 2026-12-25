package com.mojian.writer.ui;

import android.app.Dialog;
import android.graphics.Color;
import android.text.SpannableStringBuilder;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.mojian.writer.MainActivity;
import com.mojian.writer.R;
import com.mojian.writer.data.Store;
import com.mojian.writer.model.Book;
import com.mojian.writer.model.BookVersion;
import com.mojian.writer.model.Chapter;
import com.mojian.writer.model.OutlineScene;
import com.mojian.writer.model.SettingItem;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Per-book creative workbench: outline board, story bible and stats/versions. */
public class WorkbenchScreen {
    public static final int TAB_WRITE = 0;
    public static final int TAB_OUTLINE = 1;
    public static final int TAB_SETTINGS = 2;
    public static final int TAB_STATS = 3;

    static final String[] TAB_LABELS = {"写作", "大纲", "设定", "统计·版本"};

    private final MainActivity host;
    private final Store store;
    private final Theme.Palette p;
    private final String bookId;
    private final Book book;
    private final boolean twoPane;
    private int tab;

    private LinearLayout contentColumn;
    private ScrollView contentScroll;

    private LinearLayout settingListContainer;
    private TextView settingCountChip;
    private LinearLayout settingAddButton;
    private TextView[] settingFilterViews;
    private int settingFilter = -1;

    public WorkbenchScreen(MainActivity host, String bookId, int tab) {
        this.host = host;
        this.store = host.store();
        this.p = host.palette();
        this.bookId = bookId;
        this.book = store.findBook(bookId);
        this.twoPane = Ui.twoPane(host);
        this.tab = tab == TAB_SETTINGS || tab == TAB_STATS ? tab : TAB_OUTLINE;
    }

    public View build() {
        FrameLayout root = new FrameLayout(host);
        root.setBackground(Ui.screenBackground(host, p));
        if (book == null) {
            TextView missing = Ui.text(host, "作品不存在", 16, p.onSurfaceVariant, 500);
            missing.setGravity(Gravity.CENTER);
            root.addView(missing, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            return root;
        }

        LinearLayout page = Ui.column(host);
        page.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        page.addView(buildTopBar(), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        page.addView(buildTabBar(), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        contentScroll = new ScrollView(host);
        contentScroll.setFillViewport(true);
        contentScroll.setClipToPadding(false);
        contentScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        page.addView(contentScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        FrameLayout scrollInner = new FrameLayout(host);
        contentColumn = Ui.column(host);
        int avail = Ui.screenWidthPx(host) - (Ui.useRail(host) ? Ui.dp(host, 88) : 0);
        int contentW = Math.min(Ui.dp(host, 1320), avail);
        int padH = twoPane ? Ui.dp(host, 32) : Ui.dp(host, 20);
        contentColumn.setPadding(padH, Ui.dp(host, 8), padH, Ui.dp(host, 104));
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(
                contentW, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        scrollInner.addView(contentColumn, clp);
        contentScroll.addView(scrollInner, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        root.addView(page);
        populateContent();
        Motion.staggerEntrance(contentColumn);
        return root;
    }

    private View buildTopBar() {
        LinearLayout bar = Ui.row(host);
        bar.setPadding(Ui.dp(host, 8), Ui.dp(host, 8),
                Ui.dp(host, twoPane ? 24 : 12), Ui.dp(host, 6));
        bar.setBackgroundColor(Color.TRANSPARENT);

        ImageView back = Widgets.iconButton(host, R.drawable.ic_arrow_back, p.onSurface,
                p.ripple, "返回");
        back.setOnClickListener(v -> host.closeBook());
        bar.addView(back);

        LinearLayout titles = Ui.column(host);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.setMarginStart(Ui.dp(host, 4));
        TextView title = Ui.serif(host, book.displayTitle(), 18, p.onSurface, 700);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        titles.addView(title, Ui.matchWrap());
        bar.addView(titles, tlp);

        bar.addView(Widgets.bookStatusChip(host, p, book.status));
        return bar;
    }

    /** Same SegmentedView position and metrics as BookScreen: one visual tab level. */
    private View buildTabBar() {
        LinearLayout wrap = Ui.row(host);
        int hPad = Ui.dp(host, twoPane ? 32 : 20);
        wrap.setPadding(hPad, Ui.dp(host, 2), hPad, Ui.dp(host, 8));
        wrap.setBackgroundColor(Color.TRANSPARENT);

        SegmentedView seg = new SegmentedView(host, p, TAB_LABELS, tab, index -> {
            if (index == TAB_WRITE) {
                host.openBook(bookId);
            } else {
                host.openWorkbench(bookId, index);
            }
        });
        wrap.addView(seg, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return wrap;
    }

    private void populateContent() {
        if (contentColumn == null) return;
        contentColumn.removeAllViews();
        if (tab == TAB_SETTINGS) {
            buildSettingsContent(contentColumn);
        } else if (tab == TAB_STATS) {
            buildStatsVersionsContent(contentColumn);
        } else {
            buildOutlineContent(contentColumn);
        }
    }

    private void reloadTab() {
        int scrollY = contentScroll == null ? 0 : contentScroll.getScrollY();
        populateContent();
        if (contentScroll != null) {
            contentScroll.post(() -> contentScroll.scrollTo(0, Math.min(scrollY, contentScroll.getHeight())));
        }
    }

    // ------------------------------------------------------------- Outline

    private void buildOutlineContent(LinearLayout content) {
        LinearLayout header = Ui.row(host);
        header.setMinimumHeight(Ui.dp(host, book.outline.isEmpty() ? 0 : 48));
        header.addView(Ui.sectionHeader(host, p, "大纲看板"));
        if (!book.outline.isEmpty()) {
            TextView count = Widgets.chip(host, book.outline.size() + " 个场景",
                    p.surfaceHigh, p.onSurfaceVariant);
            LinearLayout.LayoutParams clp = Ui.wrapWrap();
            clp.setMarginStart(Ui.dp(host, 10));
            header.addView(count, clp);
        }
        header.addView(Ui.spacer(host));
        if (!book.outline.isEmpty()) {
            LinearLayout add = compactActionButton("新建场景", R.drawable.ic_add);
            add.setOnClickListener(v -> showSceneEditor(null, OutlineScene.STATUS_IDEA));
            header.addView(add, Ui.wrapWrap());
        }
        content.addView(header, Ui.matchWrap());

        TextView sub = Ui.text(host, "把章节拆成场景，按「构思 → 写作 → 完成」推进故事线。",
                12, p.onSurfaceVariant, 500);
        sub.setLineSpacing(0, 1.15f);
        LinearLayout.LayoutParams slp = Ui.matchWrap();
        slp.topMargin = Ui.dp(host, 4);
        content.addView(sub, slp);

        if (book.outline.isEmpty()) {
            LinearLayout.LayoutParams elp = Ui.matchWrap();
            elp.topMargin = Ui.dp(host, 8);
            content.addView(buildOutlineEmptyState(), elp);
            return;
        }

        boolean board = Ui.screenWidthDp(host) >= 640;
        if (board) {
            LinearLayout columns = Ui.row(host);
            columns.setGravity(Gravity.TOP);
            for (int status = 0; status < OutlineScene.STATUS_LABELS.length; status++) {
                LinearLayout column = Ui.column(host);
                column.setBackground(Ui.rounded(p.surfaceContainer, Ui.dp(host, Ui.RADIUS_CARD_SMALL)));
                column.setPadding(Ui.dp(host, 10), Ui.dp(host, 10),
                        Ui.dp(host, 10), Ui.dp(host, 10));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (status > 0) lp.setMarginStart(Ui.dp(host, 12));
                columns.addView(column, lp);
                buildOutlineColumn(column, status, true);
            }
            LinearLayout.LayoutParams blp = Ui.matchWrap();
            blp.topMargin = Ui.dp(host, 14);
            content.addView(columns, blp);
        } else {
            for (int status = 0; status < OutlineScene.STATUS_LABELS.length; status++) {
                LinearLayout section = Ui.column(host);
                section.setBackground(Ui.rounded(p.surfaceContainer, Ui.dp(host, Ui.RADIUS_CARD_SMALL)));
                section.setPadding(Ui.dp(host, 12), Ui.dp(host, 12),
                        Ui.dp(host, 12), Ui.dp(host, 12));
                buildOutlineColumn(section, status, false);
                LinearLayout.LayoutParams lp = Ui.matchWrap();
                lp.topMargin = Ui.dp(host, status == 0 ? 14 : 12);
                content.addView(section, lp);
            }
        }
    }

    /**
     * Custom outline empty state: copy + one central primary button + three
     * dashed placeholder slots (构思 / 写作 / 完成). No 0-count chips or duplicate
     * header add button (hidden in buildOutlineContent when outline is empty).
     */
    private View buildOutlineEmptyState() {
        LinearLayout box = Ui.column(host);
        box.setPadding(0, Ui.dp(host, 14), 0, Ui.dp(host, 8));

        TextView title = Ui.serif(host, "还没有大纲场景", 18, p.onSurface, 700);
        title.setGravity(Gravity.CENTER);
        box.addView(title, Ui.matchWrap());

        TextView msg = Ui.text(host, "先写下第一个场景，再慢慢连成完整故事线。",
                13, p.onSurfaceVariant, 500);
        msg.setGravity(Gravity.CENTER);
        msg.setLineSpacing(0, 1.25f);
        LinearLayout.LayoutParams mlp = Ui.matchWrap();
        mlp.topMargin = Ui.dp(host, 6);
        box.addView(msg, mlp);

        LinearLayout mainBtn = Widgets.buttonFilled(host, p, "新建场景", R.drawable.ic_add);
        mainBtn.setOnClickListener(v -> showSceneEditor(null, OutlineScene.STATUS_IDEA));
        LinearLayout.LayoutParams blp = Ui.wrapWrap();
        blp.gravity = Gravity.CENTER_HORIZONTAL;
        blp.topMargin = Ui.dp(host, 16);
        box.addView(mainBtn, blp);

        String[] shortLabels = {"构思", "写作", "完成"};
        int[] statuses = {OutlineScene.STATUS_IDEA, OutlineScene.STATUS_DRAFTING, OutlineScene.STATUS_DONE};
        LinearLayout columns = Ui.row(host);
        columns.setGravity(Gravity.TOP);
        LinearLayout.LayoutParams colRowLp = Ui.matchWrap();
        colRowLp.topMargin = Ui.dp(host, 22);
        box.addView(columns, colRowLp);

        for (int i = 0; i < 3; i++) {
            final int status = statuses[i];
            LinearLayout col = Ui.column(host);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) clp.setMarginStart(Ui.dp(host, 8));
            columns.addView(col, clp);

            LinearLayout colHeader = Ui.row(host);
            colHeader.setGravity(Gravity.CENTER);
            colHeader.setContentDescription(OutlineScene.statusLabel(status));
            View dot = new View(host);
            dot.setBackground(Ui.circle(statusColor(status)));
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                    Ui.dp(host, 6), Ui.dp(host, 6));
            dlp.setMarginEnd(Ui.dp(host, 5));
            colHeader.addView(dot, dlp);
            colHeader.addView(Ui.text(host, shortLabels[i], 12, p.onSurfaceVariant, 700));
            col.addView(colHeader, Ui.matchWrap());

            LinearLayout slot = Ui.column(host);
            slot.setGravity(Gravity.CENTER);
            slot.setMinimumHeight(Ui.dp(host, 88));
            slot.setBackground(Ui.ripple(Ui.dashedRounded(p.surfaceLow,
                    Theme.alpha(p.outline, 0.6f), Ui.dp(host, 1), Ui.dp(host, 5),
                    Ui.dp(host, 4), Ui.dp(host, Ui.RADIUS_BUTTON)), p.ripple));
            slot.setClipToOutline(true);
            slot.setClickable(true);
            slot.setFocusable(true);
            slot.setContentDescription("在" + OutlineScene.statusLabel(status) + "中新建场景");
            slot.setTooltipText("在" + OutlineScene.statusLabel(status) + "中新建场景");
            slot.setOnClickListener(v -> showSceneEditor(null, status));

            ImageView plus = Widgets.icon(host, R.drawable.ic_add, p.onSurfaceVariant, 20);
            LinearLayout.LayoutParams plp = Ui.wrapWrap();
            plp.gravity = Gravity.CENTER_HORIZONTAL;
            slot.addView(plus, plp);
            TextView addLabel = Ui.text(host, "添加", 11, p.onSurfaceVariant, 500);
            LinearLayout.LayoutParams allp = Ui.wrapWrap();
            allp.gravity = Gravity.CENTER_HORIZONTAL;
            allp.topMargin = Ui.dp(host, 2);
            slot.addView(addLabel, allp);

            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(host, 88));
            slp.topMargin = Ui.dp(host, 8);
            col.addView(slot, slp);
        }
        return box;
    }

    private void buildOutlineColumn(LinearLayout column, int status, boolean compact) {
        List<OutlineScene> scenes = new ArrayList<>();
        for (OutlineScene scene : book.outline) {
            if (scene.status == status) scenes.add(scene);
        }

        LinearLayout header = Ui.row(host);
        View dot = new View(host);
        dot.setBackground(Ui.rounded(statusColor(status), Ui.dp(host, 999)));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(Ui.dp(host, 8), Ui.dp(host, 8));
        dlp.setMarginEnd(Ui.dp(host, 8));
        header.addView(dot, dlp);
        header.addView(Ui.text(host, OutlineScene.statusLabel(status), 13, p.onSurface, 700));
        header.addView(Ui.spacer(host));
        header.addView(Ui.text(host, String.valueOf(scenes.size()), 11, p.onSurfaceVariant, 600));
        column.addView(header, Ui.matchWrap());

        for (int i = 0; i < scenes.size(); i++) {
            LinearLayout.LayoutParams lp = Ui.matchWrap();
            lp.topMargin = Ui.dp(host, 10);
            column.addView(buildSceneCard(scenes.get(i), compact), lp);
        }
        if (scenes.isEmpty()) {
            TextView empty = Ui.text(host, "暂无场景", 12, p.onSurfaceVariant, 500);
            LinearLayout.LayoutParams elp = Ui.matchWrap();
            elp.topMargin = Ui.dp(host, 10);
            elp.bottomMargin = Ui.dp(host, 2);
            column.addView(empty, elp);
        }

        LinearLayout add = Ui.row(host);
        add.setGravity(Gravity.CENTER);
        add.setMinimumHeight(Ui.dp(host, 44));
        add.setBackground(Ui.selectable(p.surfaceLow, Ui.dp(host, Ui.RADIUS_BUTTON), p.ripple));
        add.setClickable(true);
        add.setFocusable(true);
        ImageView plus = Widgets.icon(host, R.drawable.ic_add, p.onSurfaceVariant, 16);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(Ui.dp(host, 16), Ui.dp(host, 16));
        plp.setMarginEnd(Ui.dp(host, 6));
        add.addView(plus, plp);
        add.addView(Ui.text(host, "添加场景", 12, p.onSurfaceVariant, 600));
        add.setOnClickListener(v -> showSceneEditor(null, status));
        LinearLayout.LayoutParams alp = Ui.matchWrap();
        alp.topMargin = Ui.dp(host, 10);
        column.addView(add, alp);
    }

    private View buildSceneCard(final OutlineScene scene, boolean compact) {
        LinearLayout card = Ui.column(host);
        card.setPadding(Ui.dp(host, 12), Ui.dp(host, 11), Ui.dp(host, 12), Ui.dp(host, 11));
        card.setBackground(Ui.ripple(Ui.cardFillStroke(p,
                Theme.alpha(p.outlineVariant, 0.46f), Ui.dp(host, 1),
                Ui.dp(host, Ui.RADIUS_CARD_SMALL)), p.ripple));
        card.setElevation(Ui.dp(host, 1.5f));
        card.setClipToOutline(true);
        card.setClickable(true);
        card.setFocusable(true);
        Motion.pressScale(card, 0.988f);
        card.setOnClickListener(v -> showSceneEditor(scene, scene.status));

        TextView title = Ui.serif(host, scene.displayTitle(), 14, p.onSurface, 700);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        card.addView(title, Ui.matchWrap());

        String summary = scene.summary == null ? "" : scene.summary.trim();
        boolean empty = summary.isEmpty();
        TextView summaryView = Ui.text(host, empty ? "点击补充场景概要" : summary,
                12, p.onSurfaceVariant, 500);
        summaryView.setMaxLines(compact ? 2 : 3);
        summaryView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        summaryView.setLineSpacing(0, 1.15f);
        LinearLayout.LayoutParams slp = Ui.matchWrap();
        slp.topMargin = Ui.dp(host, 4);
        card.addView(summaryView, slp);

        TextView chapterView = Ui.text(host, sceneChapterLabel(scene), 11,
                scene.chapterId == null ? p.onSurfaceVariant : p.primary, 600);
        chapterView.setSingleLine(true);
        chapterView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams clp = Ui.matchWrap();
        clp.topMargin = Ui.dp(host, 7);
        card.addView(chapterView, clp);
        return card;
    }

    private String sceneChapterLabel(OutlineScene scene) {
        if (scene.chapterId != null) {
            for (int i = 0; i < book.chapters.size(); i++) {
                Chapter c = book.chapters.get(i);
                if (scene.chapterId.equals(c.id)) {
                    return "第 " + (i + 1) + " 章 · " + c.displayTitle();
                }
            }
        }
        return "未关联章节";
    }

    private void showSceneEditor(final OutlineScene existing, int defaultStatus) {
        LinearLayout content = Ui.column(host);
        content.setPadding(Ui.dp(host, 22), Ui.dp(host, 4), Ui.dp(host, 22), Ui.dp(host, 20));
        content.addView(Ui.serif(host, existing == null ? "新建场景" : "编辑场景",
                22, p.onSurface, 700), Ui.matchWrap());
        TextView sub = Ui.text(host, "记录这一场发生什么，以及它对应哪一章。",
                13, p.onSurfaceVariant, 500);
        LinearLayout.LayoutParams slp = Ui.matchWrap();
        slp.topMargin = Ui.dp(host, 4);
        content.addView(sub, slp);

        TextView titleLabel = Widgets.sectionLabel(host, p, "场景标题");
        LinearLayout.LayoutParams tllp = Ui.matchWrap();
        tllp.topMargin = Ui.dp(host, 14);
        content.addView(titleLabel, tllp);
        final EditText titleField = Widgets.textField(host, p, "例如：雨夜收到旧信", false);
        if (existing != null) {
            titleField.setText(existing.title == null ? "" : existing.title);
            titleField.setSelection(titleField.getText().length());
        }
        LinearLayout.LayoutParams tflp = Ui.matchWrap();
        tflp.topMargin = Ui.dp(host, 8);
        content.addView(titleField, tflp);

        TextView summaryLabel = Widgets.sectionLabel(host, p, "场景概要");
        LinearLayout.LayoutParams sllp = Ui.matchWrap();
        sllp.topMargin = Ui.dp(host, 12);
        content.addView(summaryLabel, sllp);
        final EditText summaryField = Widgets.textField(host, p,
                "这一场的目标、冲突或转折…", true);
        summaryField.setMinLines(2);
        summaryField.setMaxLines(4);
        if (existing != null && existing.summary != null) summaryField.setText(existing.summary);
        LinearLayout.LayoutParams sflp = Ui.matchWrap();
        sflp.topMargin = Ui.dp(host, 8);
        content.addView(summaryField, sflp);

        TextView statusLabel = Widgets.sectionLabel(host, p, "推进状态");
        LinearLayout.LayoutParams stllp = Ui.matchWrap();
        stllp.topMargin = Ui.dp(host, 12);
        content.addView(statusLabel, stllp);
        final int[] selectedStatus = {existing == null
                ? OutlineScene.clampStatus(defaultStatus)
                : OutlineScene.clampStatus(existing.status)};
        SegmentedView statusSeg = new SegmentedView(host, p, OutlineScene.STATUS_LABELS,
                selectedStatus[0], index -> selectedStatus[0] = index);
        LinearLayout.LayoutParams sglp = Ui.matchWrap();
        sglp.topMargin = Ui.dp(host, 8);
        content.addView(statusSeg, sglp);

        TextView chapterLabel = Widgets.sectionLabel(host, p, "关联章节");
        LinearLayout.LayoutParams chllp = Ui.matchWrap();
        chllp.topMargin = Ui.dp(host, 12);
        content.addView(chapterLabel, chllp);

        final String[] selectedChapter = {existing == null ? null : existing.chapterId};
        HorizontalScrollView chapterScroll = new HorizontalScrollView(host);
        chapterScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout chapterChips = Ui.row(host);
        chapterChips.setPadding(0, Ui.dp(host, 8), 0, 0);
        chapterScroll.addView(chapterChips, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        final List<TextView> chapterChipViews = new ArrayList<>();
        final List<String> chapterChipIds = new ArrayList<>();
        addChapterChoice(chapterChips, chapterChipViews, chapterChipIds, "不关联", null, selectedChapter);
        for (int i = 0; i < book.chapters.size(); i++) {
            Chapter c = book.chapters.get(i);
            addChapterChoice(chapterChips, chapterChipViews, chapterChipIds,
                    (i + 1) + ". " + c.displayTitle(), c.id, selectedChapter);
        }
        content.addView(chapterScroll, Ui.matchWrap());

        LinearLayout buttons = Ui.row(host);
        buttons.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        LinearLayout.LayoutParams blp = Ui.matchWrap();
        blp.topMargin = Ui.dp(host, 18);
        content.addView(buttons, blp);
        if (existing != null) {
            TextView delete = textAction("删除", p.error);
            buttons.addView(delete, Ui.wrapWrap());
            buttons.addView(Ui.spacer(host));
        }
        LinearLayout cancel = Widgets.buttonText(host, p, "取消");
        LinearLayout save = Widgets.buttonFilled(host, p, "保存场景", 0);
        LinearLayout.LayoutParams clp = Ui.wrapWrap();
        clp.setMarginEnd(Ui.dp(host, 8));
        buttons.addView(cancel, clp);
        buttons.addView(save, Ui.wrapWrap());

        final Dialog dialog = host.showSheet(content);
        cancel.setOnClickListener(v -> dialog.dismiss());
        save.setOnClickListener(v -> {
            String title = titleField.getText().toString().trim();
            if (title.isEmpty()) {
                titleField.setError("请输入场景标题");
                titleField.requestFocus();
                return;
            }
            String summary = summaryField.getText().toString().trim();
            OutlineScene target = existing;
            if (target == null) {
                target = store.createOutlineScene(book, selectedStatus[0]);
            }
            store.updateOutlineScene(book, target, title, summary,
                    selectedStatus[0], selectedChapter[0]);
            dialog.dismiss();
            reloadTab();
            host.snack(existing == null ? "场景已添加" : "场景已保存");
        });
        if (existing != null) {
            buttons.getChildAt(0).setOnClickListener(v -> {
                dialog.dismiss();
                host.showConfirm("删除场景「" + existing.displayTitle() + "」？",
                        "这个场景卡片将被永久删除。", "删除", true, () -> {
                            store.deleteOutlineScene(book, existing);
                            reloadTab();
                            host.snack("场景已删除");
                        });
            });
        }
    }

    private void addChapterChoice(LinearLayout parent, final List<TextView> views,
                                  final List<String> ids, String label, final String id,
                                  final String[] selected) {
        TextView chip = Ui.text(host, label, 12, p.onSurfaceVariant, 600);
        chip.setSingleLine(true);
        chip.setPadding(Ui.dp(host, 12), Ui.dp(host, 8), Ui.dp(host, 12), Ui.dp(host, 8));
        chip.setClickable(true);
        chip.setFocusable(true);
        chip.setMaxWidth(Ui.dp(host, 180));
        chip.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams lp = Ui.wrapWrap();
        if (!views.isEmpty()) lp.setMarginStart(Ui.dp(host, 6));
        parent.addView(chip, lp);
        views.add(chip);
        ids.add(id);
        styleChoice(chip, sameId(id, selected[0]));
        chip.setOnClickListener(v -> {
            selected[0] = id;
            for (int i = 0; i < views.size(); i++) {
                styleChoice(views.get(i), sameId(ids.get(i), selected[0]));
            }
        });
    }

    private static boolean sameId(String a, String b) {
        return a == null ? b == null : a.equals(b);
    }

    // ------------------------------------------------------ Settings / materials

    private void buildSettingsContent(LinearLayout content) {
        LinearLayout header = Ui.row(host);
        header.addView(Ui.sectionHeader(host, p, "设定与素材"));
        settingCountChip = Widgets.chip(host, book.settingItems.size() + " 条",
                p.surfaceHigh, p.onSurfaceVariant);
        LinearLayout.LayoutParams clp = Ui.wrapWrap();
        clp.setMarginStart(Ui.dp(host, 10));
        header.addView(settingCountChip, clp);
        header.addView(Ui.spacer(host));
        settingAddButton = compactActionButton("添加", R.drawable.ic_add);
        settingAddButton.setOnClickListener(v -> showSettingEditor(null,
                settingFilter >= 0 ? settingFilter : SettingItem.CATEGORY_CHARACTER));
        settingAddButton.setVisibility(book.settingItems.isEmpty() ? View.GONE : View.VISIBLE);
        header.addView(settingAddButton, Ui.wrapWrap());
        content.addView(header, Ui.matchWrap());

        TextView sub = Ui.text(host, "人物、地点、世界观和素材都收在这本书里，随时可查。",
                12, p.onSurfaceVariant, 500);
        sub.setLineSpacing(0, 1.15f);
        LinearLayout.LayoutParams slp = Ui.matchWrap();
        slp.topMargin = Ui.dp(host, 4);
        content.addView(sub, slp);

        String[] filters = new String[SettingItem.CATEGORY_LABELS.length + 1];
        filters[0] = "全部";
        System.arraycopy(SettingItem.CATEGORY_LABELS, 0, filters, 1,
                SettingItem.CATEGORY_LABELS.length);
        settingFilterViews = new TextView[filters.length];
        HorizontalScrollView filterScroll = new HorizontalScrollView(host);
        filterScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout filterRow = Ui.row(host);
        filterRow.setPadding(0, Ui.dp(host, 12), 0, 0);
        for (int i = 0; i < filters.length; i++) {
            final int index = i;
            TextView chip = Ui.text(host, filters[i], 12, p.onSurfaceVariant, 600);
            chip.setSingleLine(true);
            chip.setPadding(Ui.dp(host, 10), Ui.dp(host, 8), Ui.dp(host, 10), Ui.dp(host, 8));
            chip.setClickable(true);
            chip.setFocusable(true);
            LinearLayout.LayoutParams lp = Ui.wrapWrap();
            if (i > 0) lp.setMarginStart(Ui.dp(host, 6));
            filterRow.addView(chip, lp);
            settingFilterViews[i] = chip;
            styleChoice(chip, (i == 0 && settingFilter < 0)
                    || (i > 0 && settingFilter == i - 1));
            chip.setOnClickListener(v -> {
                settingFilter = index == 0 ? -1 : index - 1;
                for (int k = 0; k < settingFilterViews.length; k++) {
                    styleChoice(settingFilterViews[k],
                            (k == 0 && settingFilter < 0)
                                    || (k > 0 && settingFilter == k - 1));
                }
                renderSettingItems();
            });
        }
        filterScroll.addView(filterRow, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        content.addView(filterScroll, Ui.matchWrap());

        settingListContainer = Ui.column(host);
        LinearLayout.LayoutParams listLp = Ui.matchWrap();
        listLp.topMargin = Ui.dp(host, 12);
        content.addView(settingListContainer, listLp);
        renderSettingItems();
    }

    private void renderSettingItems() {
        if (settingListContainer == null) return;
        settingListContainer.removeAllViews();
        if (settingCountChip != null) {
            settingCountChip.setText(book.settingItems.size() + " 条");
        }
        if (settingAddButton != null) {
            // Empty story-bible state keeps a single central "添加第一个设定" button.
            settingAddButton.setVisibility(book.settingItems.isEmpty() ? View.GONE : View.VISIBLE);
        }
        List<SettingItem> filtered = new ArrayList<>();
        for (SettingItem item : book.settingItems) {
            if (settingFilter < 0 || item.category == settingFilter) filtered.add(item);
        }
        if (filtered.isEmpty()) {
            String title = book.settingItems.isEmpty() ? "还没有设定或素材" : "这个分类还是空的";
            String msg = book.settingItems.isEmpty()
                    ? "先记下第一个人物、地点或世界观设定吧。"
                    : "换个分类看看，或在这里添加一条新内容。";
            String action = settingFilter < 0 ? "添加第一个设定"
                    : "添加" + SettingItem.categoryLabel(settingFilter);
            final int category = settingFilter >= 0 ? settingFilter : SettingItem.CATEGORY_CHARACTER;
            settingListContainer.addView(Widgets.emptyState(host, p,
                    settingFilter < 0 ? R.drawable.ic_description : categoryIcon(settingFilter),
                    title, msg, action, () -> showSettingEditor(null, category)));
            return;
        }
        for (int i = 0; i < filtered.size(); i++) {
            LinearLayout.LayoutParams lp = Ui.matchWrap();
            if (i > 0) lp.topMargin = Ui.dp(host, 10);
            settingListContainer.addView(buildSettingCard(filtered.get(i)), lp);
        }
    }

    private View buildSettingCard(final SettingItem item) {
        LinearLayout card = Ui.row(host);
        card.setGravity(Gravity.TOP);
        card.setPadding(Ui.dp(host, 13), Ui.dp(host, 12), Ui.dp(host, 12), Ui.dp(host, 12));
        card.setBackground(Ui.ripple(Ui.cardFillStroke(p,
                Theme.alpha(p.outlineVariant, 0.46f), Ui.dp(host, 1),
                Ui.dp(host, Ui.RADIUS_CARD_SMALL)), p.ripple));
        card.setElevation(Ui.dp(host, 1.5f));
        card.setClipToOutline(true);
        card.setClickable(true);
        card.setFocusable(true);
        Motion.pressScale(card, 0.988f);
        card.setOnClickListener(v -> showSettingEditor(item, item.category));

        FrameLayout badge = new FrameLayout(host);
        badge.setBackground(Ui.rounded(categoryContainer(item.category), Ui.dp(host, 12)));
        badge.addView(Widgets.icon(host, categoryIcon(item.category),
                categoryOnContainer(item.category), 18),
                new FrameLayout.LayoutParams(Ui.dp(host, 18), Ui.dp(host, 18), Gravity.CENTER));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(Ui.dp(host, 40), Ui.dp(host, 40));
        blp.setMarginEnd(Ui.dp(host, 12));
        card.addView(badge, blp);

        LinearLayout info = Ui.column(host);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        card.addView(info, ilp);

        LinearLayout top = Ui.row(host);
        TextView name = Ui.serif(host, item.displayName(), 15, p.onSurface, 700);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        top.addView(name, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView category = Widgets.chip(host, SettingItem.categoryLabel(item.category),
                categoryContainer(item.category), categoryOnContainer(item.category));
        LinearLayout.LayoutParams clp = Ui.wrapWrap();
        clp.setMarginStart(Ui.dp(host, 8));
        top.addView(category, clp);
        info.addView(top, Ui.matchWrap());

        String desc = item.description == null ? "" : item.description.trim();
        boolean empty = desc.isEmpty();
        TextView descView = Ui.text(host, empty ? "还没有详细描述，点击补充。" : desc,
                12, p.onSurfaceVariant, 500);
        descView.setMaxLines(3);
        descView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        descView.setLineSpacing(0, 1.15f);
        LinearLayout.LayoutParams dlp = Ui.matchWrap();
        dlp.topMargin = Ui.dp(host, 4);
        info.addView(descView, dlp);

        ImageView chevron = Widgets.icon(host, R.drawable.ic_chevron_right, p.outline, 18);
        LinearLayout.LayoutParams chlp = new LinearLayout.LayoutParams(Ui.dp(host, 18), Ui.dp(host, 18));
        chlp.setMarginStart(Ui.dp(host, 6));
        card.addView(chevron, chlp);
        return card;
    }

    private void showSettingEditor(final SettingItem existing, int defaultCategory) {
        LinearLayout content = Ui.column(host);
        content.setPadding(Ui.dp(host, 22), Ui.dp(host, 4), Ui.dp(host, 22), Ui.dp(host, 20));
        content.addView(Ui.serif(host, existing == null ? "添加设定 / 素材" : "编辑设定",
                22, p.onSurface, 700), Ui.matchWrap());
        TextView sub = Ui.text(host, "把关键信息记在这里，写作时可以随时回来翻看。",
                13, p.onSurfaceVariant, 500);
        LinearLayout.LayoutParams slp = Ui.matchWrap();
        slp.topMargin = Ui.dp(host, 4);
        content.addView(sub, slp);

        TextView categoryLabel = Widgets.sectionLabel(host, p, "分类");
        LinearLayout.LayoutParams cllp = Ui.matchWrap();
        cllp.topMargin = Ui.dp(host, 14);
        content.addView(categoryLabel, cllp);
        final int[] selectedCategory = {existing == null
                ? SettingItem.clampCategory(defaultCategory)
                : SettingItem.clampCategory(existing.category)};
        SegmentedView categorySeg = new SegmentedView(host, p, SettingItem.CATEGORY_LABELS,
                selectedCategory[0], index -> selectedCategory[0] = index);
        LinearLayout.LayoutParams cglp = Ui.matchWrap();
        cglp.topMargin = Ui.dp(host, 8);
        content.addView(categorySeg, cglp);

        TextView nameLabel = Widgets.sectionLabel(host, p, "名称");
        LinearLayout.LayoutParams nllp = Ui.matchWrap();
        nllp.topMargin = Ui.dp(host, 12);
        content.addView(nameLabel, nllp);
        final EditText nameField = Widgets.textField(host, p, "例如：林夏 / 旧港旅馆 / 潮汐历法", false);
        if (existing != null) {
            nameField.setText(existing.name == null ? "" : existing.name);
            nameField.setSelection(nameField.getText().length());
        }
        LinearLayout.LayoutParams nflp = Ui.matchWrap();
        nflp.topMargin = Ui.dp(host, 8);
        content.addView(nameField, nflp);

        TextView descLabel = Widgets.sectionLabel(host, p, "详细描述");
        LinearLayout.LayoutParams dllp = Ui.matchWrap();
        dllp.topMargin = Ui.dp(host, 12);
        content.addView(descLabel, dllp);
        final EditText descField = Widgets.textField(host, p,
                "记录外貌、性格、规则，或可用的素材片段…", true);
        descField.setMinLines(3);
        descField.setMaxLines(5);
        if (existing != null && existing.description != null) descField.setText(existing.description);
        LinearLayout.LayoutParams dflp = Ui.matchWrap();
        dflp.topMargin = Ui.dp(host, 8);
        content.addView(descField, dflp);

        LinearLayout buttons = Ui.row(host);
        buttons.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        LinearLayout.LayoutParams blp = Ui.matchWrap();
        blp.topMargin = Ui.dp(host, 18);
        content.addView(buttons, blp);
        if (existing != null) {
            TextView delete = textAction("删除", p.error);
            buttons.addView(delete, Ui.wrapWrap());
            buttons.addView(Ui.spacer(host));
        }
        LinearLayout cancel = Widgets.buttonText(host, p, "取消");
        LinearLayout save = Widgets.buttonFilled(host, p, "保存", 0);
        LinearLayout.LayoutParams clp = Ui.wrapWrap();
        clp.setMarginEnd(Ui.dp(host, 8));
        buttons.addView(cancel, clp);
        buttons.addView(save, Ui.wrapWrap());

        final Dialog dialog = host.showSheet(content);
        cancel.setOnClickListener(v -> dialog.dismiss());
        save.setOnClickListener(v -> {
            String name = nameField.getText().toString().trim();
            if (name.isEmpty()) {
                nameField.setError("请输入名称");
                nameField.requestFocus();
                return;
            }
            String desc = descField.getText().toString().trim();
            SettingItem target = existing;
            if (target == null) {
                target = store.createSettingItem(book, selectedCategory[0]);
            }
            store.updateSettingItem(book, target, name, desc, selectedCategory[0]);
            dialog.dismiss();
            reloadTab();
            host.snack(existing == null ? "设定已添加" : "设定已保存");
        });
        if (existing != null) {
            buttons.getChildAt(0).setOnClickListener(v -> {
                dialog.dismiss();
                host.showConfirm("删除「" + existing.displayName() + "」？",
                        "这条设定或素材将被永久删除。", "删除", true, () -> {
                            store.deleteSettingItem(book, existing);
                            reloadTab();
                            host.snack("已删除");
                        });
            });
        }
    }

    // ------------------------------------------------------- Stats / versions

    private void buildStatsVersionsContent(LinearLayout content) {
        LinearLayout header = Ui.row(host);
        header.addView(Ui.sectionHeader(host, p, "统计与版本"));
        header.addView(Ui.spacer(host));
        header.addView(Widgets.bookStatusChip(host, p, book.status));
        content.addView(header, Ui.matchWrap());
        TextView sub = Ui.text(host, "这本书的写作数据、大纲进度和历史版本都在这里。",
                12, p.onSurfaceVariant, 500);
        LinearLayout.LayoutParams slp = Ui.matchWrap();
        slp.topMargin = Ui.dp(host, 4);
        content.addView(sub, slp);

        LinearLayout statsCard = Widgets.card(host, p);
        statsCard.setPadding(Ui.dp(host, 18), Ui.dp(host, 16),
                Ui.dp(host, 18), Ui.dp(host, 16));
        statsCard.addView(Ui.serif(host, "本书数据", 18, p.onSurface, 700), Ui.matchWrap());

        int totalWords = book.wordCount();
        int chapterCount = book.chapters.size();
        int avgWords = chapterCount == 0 ? 0 : Math.round(totalWords / (float) chapterCount);
        int doneScenes = 0;
        for (OutlineScene scene : book.outline) {
            if (scene.status == OutlineScene.STATUS_DONE) doneScenes++;
        }
        LinearLayout row1 = Ui.row(host);
        row1.setGravity(Gravity.TOP);
        LinearLayout.LayoutParams r1lp = Ui.matchWrap();
        r1lp.topMargin = Ui.dp(host, 12);
        LinearLayout m1 = metricBox("总字数", totalWords, " 字");
        LinearLayout m2 = metricBox("章节数", chapterCount, " 章");
        LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        l2.setMarginStart(Ui.dp(host, 10));
        row1.addView(m1, l1);
        row1.addView(m2, l2);
        statsCard.addView(row1, r1lp);

        LinearLayout row2 = Ui.row(host);
        row2.setGravity(Gravity.TOP);
        LinearLayout.LayoutParams r2lp = Ui.matchWrap();
        r2lp.topMargin = Ui.dp(host, 10);
        LinearLayout m3 = metricBox("平均每章", avgWords, " 字");
        LinearLayout m4 = metricBox("已完成场景", doneScenes, " 个");
        LinearLayout.LayoutParams l3 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        LinearLayout.LayoutParams l4 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        l4.setMarginStart(Ui.dp(host, 10));
        row2.addView(m3, l3);
        row2.addView(m4, l4);
        statsCard.addView(row2, r2lp);

        LinearLayout row3 = Ui.row(host);
        row3.setGravity(Gravity.TOP);
        LinearLayout.LayoutParams r3lp = Ui.matchWrap();
        r3lp.topMargin = Ui.dp(host, 10);
        LinearLayout m5 = metricBox("设定素材", book.settingItems.size(), " 条");
        LinearLayout m6 = metricBox("历史版本", book.versions.size(), " 个");
        LinearLayout.LayoutParams l5 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        LinearLayout.LayoutParams l6 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        l6.setMarginStart(Ui.dp(host, 10));
        row3.addView(m5, l5);
        row3.addView(m6, l6);
        statsCard.addView(row3, r3lp);

        TextView meta = Ui.text(host, "创建于 " + formatDate(book.createdAt)
                + " · 最近更新 " + Ui.formatRelativeTime(book.updatedAt), 11, p.onSurfaceVariant, 500);
        LinearLayout.LayoutParams mlp = Ui.matchWrap();
        mlp.topMargin = Ui.dp(host, 12);
        statsCard.addView(meta, mlp);

        LinearLayout.LayoutParams sclp = Ui.matchWrap();
        sclp.topMargin = Ui.dp(host, 14);
        content.addView(statsCard, sclp);

        content.addView(buildVersionsCard(), withTopMargin(Ui.dp(host, 14)));
    }

    private View buildVersionsCard() {
        LinearLayout card = Widgets.card(host, p);
        card.setPadding(Ui.dp(host, 18), Ui.dp(host, 16), Ui.dp(host, 18), Ui.dp(host, 16));

        LinearLayout header = Ui.row(host);
        header.addView(Ui.serif(host, "版本历史", 18, p.onSurface, 700),
                Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView count = Widgets.chip(host, book.versions.size() + " 个",
                p.surfaceHigh, p.onSurfaceVariant);
        LinearLayout.LayoutParams clp = Ui.wrapWrap();
        clp.setMarginEnd(Ui.dp(host, 8));
        header.addView(count, clp);
        LinearLayout save = compactActionButton("保存版本", R.drawable.ic_save);
        save.setOnClickListener(v -> showSaveVersionSheet());
        header.addView(save, Ui.wrapWrap());
        card.addView(header, Ui.matchWrap());

        TextView sub = Ui.text(host, "为章节保存快照，可随时预览或恢复；恢复前会自动备份当前内容。",
                12, p.onSurfaceVariant, 500);
        sub.setLineSpacing(0, 1.15f);
        LinearLayout.LayoutParams slp = Ui.matchWrap();
        slp.topMargin = Ui.dp(host, 4);
        card.addView(sub, slp);

        if (book.versions.isEmpty()) {
            LinearLayout empty = Widgets.emptyState(host, p, R.drawable.ic_history,
                    "还没有版本记录", "在编辑器「更多 → 保存版本快照」，或点这里为最新章节保存一份。",
                    "保存版本", this::showSaveVersionSheet);
            card.addView(empty, Ui.matchWrap());
            return card;
        }

        int limit = Math.min(book.versions.size(), 30);
        for (int i = 0; i < limit; i++) {
            final BookVersion version = book.versions.get(i);
            LinearLayout row = Ui.row(host);
            row.setGravity(Gravity.TOP);
            row.setPadding(Ui.dp(host, 8), Ui.dp(host, 10), Ui.dp(host, 8), Ui.dp(host, 10));
            row.setBackground(Ui.selectable(Color.TRANSPARENT, Ui.dp(host, 14), p.ripple));
            row.setClickable(true);
            row.setFocusable(true);
            row.setOnClickListener(v -> showVersionPreview(version));

            FrameLayout iconBox = new FrameLayout(host);
            iconBox.setBackground(Ui.rounded(p.tertiaryContainer, Ui.dp(host, 999)));
            iconBox.addView(Widgets.icon(host, R.drawable.ic_history,
                    p.onTertiaryContainer, 17),
                    new FrameLayout.LayoutParams(Ui.dp(host, 17), Ui.dp(host, 17), Gravity.CENTER));
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                    Ui.dp(host, 36), Ui.dp(host, 36));
            ilp.setMarginEnd(Ui.dp(host, 11));
            row.addView(iconBox, ilp);

            LinearLayout info = Ui.column(host);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            LinearLayout top = Ui.row(host);
            TextView title = Ui.serif(host, version.displayTitle(), 14, p.onSurface, 700);
            title.setSingleLine(true);
            title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            top.addView(title, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView words = Ui.text(host, Ui.formatNumber(version.wordCount()) + " 字",
                    11, p.onSurfaceVariant, 600);
            LinearLayout.LayoutParams wlp = Ui.wrapWrap();
            wlp.setMarginStart(Ui.dp(host, 8));
            top.addView(words, wlp);
            info.addView(top, Ui.matchWrap());

            TextView note = Ui.text(host, version.displayNote() + " · "
                            + Ui.formatRelativeTime(version.createdAt), 11, p.onSurfaceVariant, 500);
            note.setSingleLine(true);
            note.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams nlp = Ui.wrapWrap();
            nlp.topMargin = Ui.dp(host, 2);
            info.addView(note, nlp);
            row.addView(info, tlp);

            ImageView chevron = Widgets.icon(host, R.drawable.ic_chevron_right, p.outline, 18);
            LinearLayout.LayoutParams chlp = new LinearLayout.LayoutParams(
                    Ui.dp(host, 18), Ui.dp(host, 18));
            chlp.setMarginStart(Ui.dp(host, 6));
            row.addView(chevron, chlp);

            LinearLayout.LayoutParams rlp = Ui.matchWrap();
            if (i > 0) rlp.topMargin = Ui.dp(host, 4);
            card.addView(row, rlp);
        }
        if (book.versions.size() > limit) {
            TextView more = Ui.text(host, "仅显示最近 " + limit + " 个版本", 11, p.onSurfaceVariant, 500);
            LinearLayout.LayoutParams mlp = Ui.matchWrap();
            mlp.topMargin = Ui.dp(host, 8);
            card.addView(more, mlp);
        }
        return card;
    }

    private void showSaveVersionSheet() {
        if (book.chapters.isEmpty()) {
            host.snack("还没有章节，先去写作吧");
            return;
        }
        LinearLayout content = Ui.column(host);
        content.setPadding(Ui.dp(host, 22), Ui.dp(host, 4), Ui.dp(host, 22), Ui.dp(host, 18));
        content.addView(Ui.serif(host, "保存版本快照", 22, p.onSurface, 700), Ui.matchWrap());
        TextView sub = Ui.text(host, "选择要保存快照的章节。", 13, p.onSurfaceVariant, 500);
        LinearLayout.LayoutParams slp = Ui.matchWrap();
        slp.topMargin = Ui.dp(host, 4);
        content.addView(sub, slp);

        final Dialog[] holder = new Dialog[1];
        Widgets.MaxHeightScrollView scroll = new Widgets.MaxHeightScrollView(host);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setMaxHeight(Math.min(Ui.dp(host, 330), Ui.screenHeightPx(host) / 2));
        LinearLayout list = Ui.column(host);
        scroll.addView(list, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        scrollLp.topMargin = Ui.dp(host, 10);
        content.addView(scroll, scrollLp);

        for (int i = 0; i < book.chapters.size(); i++) {
            final Chapter chapter = book.chapters.get(i);
            LinearLayout row = Ui.row(host);
            row.setPadding(Ui.dp(host, 12), Ui.dp(host, 10), Ui.dp(host, 12), Ui.dp(host, 10));
            row.setBackground(Ui.selectable(Color.TRANSPARENT, Ui.dp(host, 14), p.ripple));
            row.setClickable(true);
            row.setFocusable(true);
            row.setOnClickListener(v -> {
                if (holder[0] != null) holder[0].dismiss();
                host.showInput("版本说明", "例如：初稿 / 大改前", "手动快照", "保存", note -> {
                    store.createVersion(book, chapter, note);
                    reloadTab();
                    host.snack("已保存版本快照");
                });
            });
            LinearLayout texts = Ui.column(host);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            TextView title = Ui.serif(host, chapter.displayTitle(), 15, p.onSurface, 600);
            title.setSingleLine(true);
            title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            TextView meta = Ui.text(host, Ui.formatNumber(chapter.wordCount()) + " 字 · 更新于 "
                    + Ui.formatRelativeTime(chapter.updatedAt), 11, p.onSurfaceVariant, 500);
            LinearLayout.LayoutParams mlp = Ui.wrapWrap();
            mlp.topMargin = Ui.dp(host, 2);
            texts.addView(title, Ui.matchWrap());
            texts.addView(meta, mlp);
            row.addView(texts, tlp);
            row.addView(Widgets.icon(host, R.drawable.ic_chevron_right, p.outline, 18));

            LinearLayout.LayoutParams rlp = Ui.matchWrap();
            if (i > 0) rlp.topMargin = Ui.dp(host, 4);
            list.addView(row, rlp);
        }
        holder[0] = host.showSheet(content);
    }

    private void showVersionPreview(final BookVersion version) {
        LinearLayout content = Ui.column(host);
        content.setPadding(Ui.dp(host, 22), Ui.dp(host, 4), Ui.dp(host, 22), Ui.dp(host, 20));
        content.addView(Ui.serif(host, version.displayTitle(), 20, p.onSurface, 700), Ui.matchWrap());
        TextView meta = Ui.text(host, version.displayNote() + " · "
                + formatDateTime(version.createdAt) + " · "
                + Ui.formatNumber(version.wordCount()) + " 字", 12, p.onSurfaceVariant, 500);
        LinearLayout.LayoutParams mlp = Ui.matchWrap();
        mlp.topMargin = Ui.dp(host, 4);
        content.addView(meta, mlp);

        ScrollView previewScroll = new ScrollView(host);
        previewScroll.setBackground(Ui.rounded(p.surfaceContainer, Ui.dp(host, 16)));
        previewScroll.setPadding(Ui.dp(host, 14), Ui.dp(host, 12),
                Ui.dp(host, 14), Ui.dp(host, 12));
        int maxH = Math.min(Ui.dp(host, 300), (int) (Ui.screenHeightPx(host) * 0.40f));
        LinearLayout.LayoutParams pslp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, maxH);
        pslp.topMargin = Ui.dp(host, 12);
        content.addView(previewScroll, pslp);

        String bodyText = version.content == null || version.content.isEmpty()
                ? "（该版本没有正文）" : version.content;
        int indentPx = Typography.indentPx(host, store.getFirstLineIndent(), store.getFontSize());
        int paraPx = Typography.paragraphExtraPx(host, store.getParagraphSpacing());
        SpannableStringBuilder formatted = Typography.format(bodyText, indentPx, paraPx);
        TextView body = Ui.text(host, formatted, store.getFontSize(), p.onSurface, 400);
        body.setTypeface(Ui.typeface(Typography.fontFamily(store.getFontFamily()), 400));
        body.setLineSpacing(0, store.getLineSpacing());
        body.setIncludeFontPadding(false);
        body.setTextIsSelectable(true);
        previewScroll.addView(body, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout buttons = Ui.row(host);
        buttons.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        LinearLayout.LayoutParams blp = Ui.matchWrap();
        blp.topMargin = Ui.dp(host, 16);
        content.addView(buttons, blp);
        TextView delete = textAction("删除版本", p.error);
        buttons.addView(delete, Ui.wrapWrap());
        buttons.addView(Ui.spacer(host));
        LinearLayout restore = Widgets.buttonFilled(host, p, "恢复此版本", R.drawable.ic_restore);
        buttons.addView(restore, Ui.wrapWrap());

        final Dialog dialog = host.showSheet(content);
        delete.setOnClickListener(v -> {
            dialog.dismiss();
            host.showConfirm("删除这个版本？", "「" + version.displayNote()
                    + "」快照将被永久删除。", "删除", true, () -> {
                        store.deleteVersion(book, version);
                        reloadTab();
                        host.snack("版本已删除");
                    });
        });
        restore.setOnClickListener(v -> {
            dialog.dismiss();
            host.showConfirm("恢复此版本？",
                    "将用「" + version.displayNote() + "」覆盖当前章节内容。恢复前会自动把当前内容保存为版本。",
                    "恢复", false, () -> {
                        Chapter restored = store.restoreVersion(book, version);
                        if (restored == null) {
                            host.snack("关联章节已删除，无法恢复");
                        } else {
                            reloadTab();
                            host.snack("已恢复版本，原内容已自动备份");
                        }
                    });
        });
    }

    // ------------------------------------------------------------- Shared bits

    private LinearLayout compactActionButton(String label, int iconRes) {
        LinearLayout pill = Ui.row(host);
        pill.setGravity(Gravity.CENTER);
        pill.setMinimumHeight(Ui.dp(host, 48));
        pill.setPadding(Ui.dp(host, 12), 0, Ui.dp(host, 14), 0);
        pill.setBackground(Ui.selectable(p.primaryContainer, Ui.dp(host, Ui.RADIUS_BUTTON),
                Theme.alpha(p.onPrimaryContainer, 0.16f)));
        pill.setClickable(true);
        pill.setFocusable(true);
        Motion.pressScale(pill, 0.95f);
        ImageView icon = Widgets.icon(host, iconRes, p.onPrimaryContainer, 15);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                Ui.dp(host, 15), Ui.dp(host, 15));
        ilp.setMarginEnd(Ui.dp(host, 5));
        pill.addView(icon, ilp);
        pill.addView(Ui.text(host, label, 12, p.onPrimaryContainer, 700));
        return pill;
    }

    private TextView textAction(String label, int color) {
        TextView tv = Ui.text(host, label, 13, color, 700);
        tv.setPadding(Ui.dp(host, 12), Ui.dp(host, 10), Ui.dp(host, 12), Ui.dp(host, 10));
        tv.setBackground(Ui.selectable(Color.TRANSPARENT, Ui.dp(host, Ui.RADIUS_BUTTON), p.ripple));
        tv.setClickable(true);
        tv.setFocusable(true);
        Motion.pressScale(tv, 0.96f);
        return tv;
    }

    private void styleChoice(TextView tv, boolean selected) {
        if (selected) {
            tv.setBackground(Ui.selectable(p.primaryContainer, Ui.dp(host, 12),
                    Theme.alpha(p.onPrimaryContainer, 0.14f)));
            tv.setTextColor(p.onPrimaryContainer);
            tv.setTypeface(Ui.typeface("sans-serif", 700));
        } else {
            tv.setBackground(Ui.selectable(p.surfaceHigh, Ui.dp(host, 12), p.ripple));
            tv.setTextColor(p.onSurfaceVariant);
            tv.setTypeface(Ui.typeface("sans-serif", 600));
        }
    }

    private LinearLayout metricBox(String label, int value, String unit) {
        LinearLayout box = Ui.column(host);
        box.setBackground(Ui.rounded(p.surfaceContainer, Ui.dp(host, 16)));
        box.setPadding(Ui.dp(host, 13), Ui.dp(host, 11), Ui.dp(host, 13), Ui.dp(host, 11));
        box.addView(Ui.text(host, label, 11, p.onSurfaceVariant, 600));
        LinearLayout valueRow = Ui.row(host);
        valueRow.setGravity(Gravity.BOTTOM);
        CountUpTextView v = new CountUpTextView(host);
        Ui.setFont(v, "sans-serif", 700, 17, p.onSurface);
        v.setCount(value);
        TextView u = Ui.text(host, unit, 11, p.onSurfaceVariant, 600);
        LinearLayout.LayoutParams ulp = Ui.wrapWrap();
        ulp.bottomMargin = Ui.dp(host, 2);
        valueRow.addView(v, Ui.wrapWrap());
        valueRow.addView(u, ulp);
        LinearLayout.LayoutParams vlp = Ui.wrapWrap();
        vlp.topMargin = Ui.dp(host, 4);
        box.addView(valueRow, vlp);
        return box;
    }

    private LinearLayout.LayoutParams withTopMargin(int marginPx) {
        LinearLayout.LayoutParams lp = Ui.matchWrap();
        lp.topMargin = marginPx;
        return lp;
    }

    private int statusColor(int status) {
        switch (OutlineScene.clampStatus(status)) {
            case OutlineScene.STATUS_DRAFTING: return p.tertiary;
            case OutlineScene.STATUS_DONE: return p.secondary;
            default: return p.primary;
        }
    }

    private int categoryIcon(int category) {
        switch (SettingItem.clampCategory(category)) {
            case SettingItem.CATEGORY_LOCATION: return R.drawable.ic_place;
            case SettingItem.CATEGORY_WORLD: return R.drawable.ic_public;
            case SettingItem.CATEGORY_MATERIAL: return R.drawable.ic_folder;
            default: return R.drawable.ic_person;
        }
    }

    private int categoryContainer(int category) {
        switch (SettingItem.clampCategory(category)) {
            case SettingItem.CATEGORY_LOCATION: return p.tertiaryContainer;
            case SettingItem.CATEGORY_WORLD: return p.secondaryContainer;
            case SettingItem.CATEGORY_MATERIAL: return p.surfaceHigh;
            default: return p.primaryContainer;
        }
    }

    private int categoryOnContainer(int category) {
        switch (SettingItem.clampCategory(category)) {
            case SettingItem.CATEGORY_LOCATION: return p.onTertiaryContainer;
            case SettingItem.CATEGORY_WORLD: return p.onSecondaryContainer;
            case SettingItem.CATEGORY_MATERIAL: return p.onSurfaceVariant;
            default: return p.onPrimaryContainer;
        }
    }

    private static String formatDate(long millis) {
        return new SimpleDateFormat("yyyy年M月d日", Locale.CHINA).format(new Date(millis));
    }

    private static String formatDateTime(long millis) {
        return new SimpleDateFormat("M月d日 HH:mm", Locale.CHINA).format(new Date(millis));
    }
}
