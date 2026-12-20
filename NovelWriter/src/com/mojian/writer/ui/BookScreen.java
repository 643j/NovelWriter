package com.mojian.writer.ui;

import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.mojian.writer.MainActivity;
import com.mojian.writer.R;
import com.mojian.writer.data.Store;
import com.mojian.writer.model.Book;
import com.mojian.writer.model.Chapter;

/** Book detail: metadata plus the chapter list. */
public class BookScreen {
    private static final String[] GENRES = {"都市", "悬疑", "科幻", "奇幻", "言情", "治愈"};

    private final MainActivity host;
    private final Store store;
    private final Theme.Palette p;
    private final String bookId;
    private final boolean twoPane;
    private CoverView sharedCover;

    public BookScreen(MainActivity host, String bookId) {
        this.host = host;
        this.store = host.store();
        this.p = host.palette();
        this.bookId = bookId;
        this.twoPane = Ui.twoPane(host);
    }

    public View build() {
        Book book = store.findBook(bookId);
        FrameLayout root = new FrameLayout(host);
        root.setBackgroundColor(p.background);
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
        page.addView(buildTopBar(book), new LinearLayout.LayoutParams(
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
        content.setPadding(padH, Ui.dp(host, 8), padH, Ui.dp(host, 104));
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(
                contentW, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        scrollInner.addView(content, clp);
        scroll.addView(scrollInner, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        if (twoPane) {
            LinearLayout columns = Ui.row(host);
            columns.setGravity(Gravity.TOP);

            LinearLayout left = Ui.column(host);
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                    Ui.dp(host, 320), ViewGroup.LayoutParams.WRAP_CONTENT);
            columns.addView(left, llp);

            LinearLayout right = Ui.column(host);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            rlp.setMarginStart(Ui.dp(host, 24));
            columns.addView(right, rlp);

            left.addView(buildBookInfoCard(book, true), Ui.matchWrap());
            LinearLayout.LayoutParams tip = Ui.matchWrap();
            tip.topMargin = Ui.dp(host, 14);
            left.addView(buildReminderCard(), tip);

            right.addView(buildChapterHeader(book, true), Ui.matchWrap());
            LinearLayout.LayoutParams chlp = Ui.matchWrap();
            chlp.topMargin = Ui.dp(host, 12);
            LinearLayout chapterList = buildChapterList(book);
            right.addView(chapterList, chlp);
            content.addView(columns, Ui.matchWrap());
            Motion.staggerEntrance(chapterList);
        } else {
            content.addView(buildBookInfoCard(book, false), Ui.matchWrap());
            LinearLayout.LayoutParams hlp = Ui.matchWrap();
            hlp.topMargin = Ui.dp(host, 20);
            content.addView(buildChapterHeader(book, false), hlp);
            LinearLayout.LayoutParams chlp = Ui.matchWrap();
            chlp.topMargin = Ui.dp(host, 10);
            LinearLayout chapterList = buildChapterList(book);
            content.addView(chapterList, chlp);
            Motion.staggerEntrance(chapterList);
        }

        root.addView(page);

        // Soft fade behind the FAB so the last chapter card stays readable.
        View scrim = new View(host);
        scrim.setBackground(Ui.verticalGradient(Theme.alpha(p.background, 0f), p.background));
        FrameLayout.LayoutParams scrimLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(host, 96), Gravity.BOTTOM);
        root.addView(scrim, scrimLp);

        LinearLayout fab = Widgets.extendedFab(host, p, "新建章节", R.drawable.ic_add);
        fab.setOnClickListener(v -> addChapter(book));
        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.END);
        flp.setMargins(0, 0, Ui.dp(host, 24), Ui.dp(host, 22));
        root.addView(fab, flp);
        return root;
    }

    /** The header cover used as the shared-element destination. */
    public CoverView sharedCoverView() {
        return sharedCover;
    }

    public void hideSharedCover() {
        if (sharedCover != null) sharedCover.setAlpha(0f);
    }

    private View buildTopBar(Book book) {
        LinearLayout bar = Ui.row(host);
        bar.setPadding(Ui.dp(host, 8), Ui.dp(host, 8),
                Ui.dp(host, twoPane ? 24 : 10), Ui.dp(host, 6));
        bar.setBackgroundColor(p.background);

        ImageView back = Widgets.iconButton(host, R.drawable.ic_arrow_back, p.onSurface, p.ripple, "返回");
        back.setOnClickListener(v -> host.closeBook());
        bar.addView(back);

        LinearLayout titles = Ui.column(host);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.setMarginStart(Ui.dp(host, 4));
        TextView title = Ui.serif(host, book.displayTitle(), 18, p.onSurface, 700);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        TextView sub = Ui.text(host, book.chapters.size() + " 章 · "
                + Ui.formatNumber(book.wordCount()) + " 字", 11, p.onSurfaceVariant, 500);
        LinearLayout.LayoutParams slp = Ui.wrapWrap();
        slp.topMargin = Ui.dp(host, 2);
        titles.addView(title, Ui.matchWrap());
        titles.addView(sub, slp);
        bar.addView(titles, tlp);

        ImageView more = Widgets.iconButton(host, R.drawable.ic_more, p.onSurfaceVariant, p.ripple, "更多");
        more.setOnClickListener(v -> showBookActions(book));
        bar.addView(more);
        return bar;
    }

    private View buildBookInfoCard(Book book, boolean wide) {
        LinearLayout card = Ui.column(host);
        card.setBackground(Ui.roundedStroke(p.surfaceLow,
                Theme.alpha(p.outlineVariant, 0.55f), Ui.dp(host, 1), Ui.dp(host, 24)));
        card.setPadding(Ui.dp(host, 18), Ui.dp(host, 18), Ui.dp(host, 18), Ui.dp(host, 18));
        card.setClipToOutline(true);

        LinearLayout top = Ui.row(host);
        top.setGravity(Gravity.TOP);
        CoverView cover = new CoverView(host);
        cover.setCornerRadiusDp(14);
        cover.setBook(book.displayTitle(), book.genre, book.coverStyle);
        cover.setTag(R.id.mojian_cover_book_id, book.id);
        sharedCover = cover;
        int cw = wide ? 118 : 86;
        int ch = wide ? 166 : 122;
        LinearLayout.LayoutParams cvlp = new LinearLayout.LayoutParams(Ui.dp(host, cw), Ui.dp(host, ch));
        cvlp.setMarginEnd(Ui.dp(host, 15));
        top.addView(cover, cvlp);

        LinearLayout info = Ui.column(host);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        top.addView(info, ilp);

        TextView title = Ui.serif(host, book.displayTitle(), wide ? 24 : 20, p.onSurface, 700);
        title.setMaxLines(2);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        info.addView(title, Ui.matchWrap());

        LinearLayout chipRow = Ui.row(host);
        LinearLayout.LayoutParams crlp = Ui.wrapWrap();
        crlp.topMargin = Ui.dp(host, 8);
        chipRow.addView(Widgets.chip(host, book.genre == null || book.genre.isEmpty() ? "其他" : book.genre,
                p.primaryContainer, p.onPrimaryContainer));
        TextView chapters = Ui.text(host, book.chapters.size() + " 章", 11, p.onSurfaceVariant, 600);
        LinearLayout.LayoutParams chlp = Ui.wrapWrap();
        chlp.setMarginStart(Ui.dp(host, 8));
        chipRow.addView(chapters, chlp);
        info.addView(chipRow, crlp);

        String desc = book.description == null || book.description.trim().isEmpty()
                ? "还没有简介，写下这个故事的起点吧。" : book.description.trim();
        TextView descView = Ui.text(host, desc, 13, p.onSurfaceVariant, 500);
        descView.setLineSpacing(0, 1.25f);
        descView.setMaxLines(wide ? 5 : 3);
        descView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams dlp = Ui.matchWrap();
        dlp.topMargin = Ui.dp(host, 10);
        info.addView(descView, dlp);
        card.addView(top, Ui.matchWrap());

        View divider = new View(host);
        divider.setBackgroundColor(Theme.alpha(p.outlineVariant, 0.6f));
        LinearLayout.LayoutParams divlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(host, 1)));
        divlp.topMargin = Ui.dp(host, 16);
        divlp.bottomMargin = Ui.dp(host, 12);
        card.addView(divider, divlp);

        LinearLayout metaRow = Ui.row(host);
        ImageView clock = Widgets.icon(host, R.drawable.ic_clock, p.onSurfaceVariant, 16);
        LinearLayout.LayoutParams clkp = new LinearLayout.LayoutParams(Ui.dp(host, 16), Ui.dp(host, 16));
        clkp.setMarginEnd(Ui.dp(host, 7));
        metaRow.addView(clock, clkp);
        metaRow.addView(Ui.text(host, "最近更新 " + Ui.formatRelativeTime(book.updatedAt)
                + " · 共 " + Ui.formatNumber(book.wordCount()) + " 字", 12,
                p.onSurfaceVariant, 500), Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(metaRow, Ui.matchWrap());

        LinearLayout buttons = Ui.row(host);
        LinearLayout.LayoutParams blp = Ui.matchWrap();
        blp.topMargin = Ui.dp(host, 16);
        LinearLayout write = Widgets.buttonFilled(host, p, "继续写作", R.drawable.ic_edit);
        write.setOnClickListener(v -> continueWriting(book));
        LinearLayout add = Widgets.buttonTonal(host, p, "新建章节", R.drawable.ic_add);
        add.setOnClickListener(v -> addChapter(book));
        if (!twoPane) {
            // Two equal-width pills on a narrow phone: tighten padding and
            // label size so the four-character labels never clip.
            Widgets.compactPill(write, 13f);
            Widgets.compactPill(add, 13f);
        }
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        alp.setMarginStart(Ui.dp(host, 10));
        buttons.addView(write, wlp);
        buttons.addView(add, alp);
        card.addView(buttons, blp);
        return card;
    }

    private View buildReminderCard() {
        LinearLayout card = Widgets.tonalCard(host, p, p.secondaryContainer, 22, 16);
        LinearLayout row = Ui.row(host);
        row.setGravity(Gravity.TOP);
        FrameLayout iconBox = new FrameLayout(host);
        iconBox.setBackground(Ui.rounded(Theme.alpha(p.onSecondaryContainer, 0.10f), Ui.dp(host, 12)));
        ImageView icon = Widgets.icon(host, R.drawable.ic_edit, p.onSecondaryContainer, 18);
        iconBox.addView(icon, new FrameLayout.LayoutParams(
                Ui.dp(host, 18), Ui.dp(host, 18), Gravity.CENTER));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(Ui.dp(host, 36), Ui.dp(host, 36));
        ilp.setMarginEnd(Ui.dp(host, 12));
        row.addView(iconBox, ilp);

        LinearLayout texts = Ui.column(host);
        texts.addView(Ui.text(host, "写作提示", 13, p.onSecondaryContainer, 700));
        TextView body = Ui.text(host, "先完成，再完美。每天写一点，故事就会向前走。",
                12, Theme.alpha(p.onSecondaryContainer, 0.78f), 500);
        body.setLineSpacing(0, 1.2f);
        LinearLayout.LayoutParams blp = Ui.wrapWrap();
        blp.topMargin = Ui.dp(host, 3);
        texts.addView(body, blp);
        row.addView(texts, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(row, Ui.matchWrap());
        return card;
    }

    private View buildChapterHeader(Book book, boolean wide) {
        LinearLayout row = Ui.row(host);
        row.addView(Ui.serif(host, "章节列表", 20, p.onSurface, 700));
        TextView count = Widgets.chip(host, book.chapters.size() + " 章",
                p.surfaceHigh, p.onSurfaceVariant);
        LinearLayout.LayoutParams clp = Ui.wrapWrap();
        clp.setMarginStart(Ui.dp(host, 10));
        row.addView(count, clp);
        row.addView(Ui.spacer(host));
        if (wide) {
            LinearLayout add = Widgets.buttonTonal(host, p, "新建章节", R.drawable.ic_add);
            add.setMinimumHeight(Ui.dp(host, 40));
            add.setPadding(Ui.dp(host, 16), 0, Ui.dp(host, 18), 0);
            add.setOnClickListener(v -> addChapter(book));
            row.addView(add, Ui.wrapWrap());
        }
        return row;
    }

    private LinearLayout buildChapterList(Book book) {
        LinearLayout list = Ui.column(host);
        if (book.chapters.isEmpty()) {
            list.addView(Widgets.emptyState(host, p, R.drawable.ic_edit,
                    "还没有章节", "为《" + book.displayTitle() + "》写下第一章吧。",
                    "新建章节", () -> addChapter(book)));
            return list;
        }
        for (int i = 0; i < book.chapters.size(); i++) {
            final int index = i;
            Chapter chapter = book.chapters.get(i);
            LinearLayout card = Ui.row(host);
            card.setGravity(Gravity.TOP);
            card.setPadding(Ui.dp(host, 14), Ui.dp(host, 13), Ui.dp(host, 10), Ui.dp(host, 13));
            GradientDrawable bg = Ui.roundedStroke(p.surfaceLow,
                    Theme.alpha(p.outlineVariant, 0.6f), Ui.dp(host, 1), Ui.dp(host, 18));
            card.setBackground(Ui.ripple(bg, p.ripple));
            card.setClipToOutline(true);
            card.setClickable(true);
            card.setFocusable(true);
            card.setOnClickListener(v -> host.openEditor(book.id, chapter.id));

            FrameLayout badge = new FrameLayout(host);
            badge.setBackground(Ui.rounded(p.primaryContainer, Ui.dp(host, 12)));
            TextView num = Ui.text(host, String.format(java.util.Locale.CHINA, "%02d", i + 1),
                    12, p.onPrimaryContainer, 700);
            badge.addView(num, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER));
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(Ui.dp(host, 38), Ui.dp(host, 38));
            blp.setMarginEnd(Ui.dp(host, 12));
            card.addView(badge, blp);

            LinearLayout info = Ui.column(host);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            card.addView(info, ilp);

            TextView title = Ui.serif(host, chapter.displayTitle(), 16, p.onSurface, 700);
            title.setSingleLine(true);
            title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            info.addView(title, Ui.matchWrap());

            String excerpt = chapter.excerpt(72);
            boolean empty = excerpt.isEmpty();
            TextView ex = Ui.text(host, empty ? "还没有正文，点击开始写作" : excerpt,
                    12, empty ? p.outline : p.onSurfaceVariant, 500);
            ex.setMaxLines(2);
            ex.setEllipsize(android.text.TextUtils.TruncateAt.END);
            ex.setLineSpacing(0, 1.15f);
            LinearLayout.LayoutParams elp = Ui.matchWrap();
            elp.topMargin = Ui.dp(host, 4);
            info.addView(ex, elp);

            TextView meta = Ui.text(host, Ui.formatNumber(chapter.wordCount()) + " 字 · 更新于 "
                    + Ui.formatRelativeTime(chapter.updatedAt), 11, p.outline, 500);
            LinearLayout.LayoutParams mlp = Ui.matchWrap();
            mlp.topMargin = Ui.dp(host, 5);
            info.addView(meta, mlp);

            ImageView more = Widgets.iconButton(host, R.drawable.ic_more, p.onSurfaceVariant, p.ripple);
            more.setPadding(Ui.dp(host, 6), Ui.dp(host, 6), Ui.dp(host, 6), Ui.dp(host, 6));
            more.setOnClickListener(v -> showChapterActions(book, chapter, index));
            card.addView(more, new LinearLayout.LayoutParams(Ui.dp(host, 34), Ui.dp(host, 34)));

            LinearLayout.LayoutParams cardLp = Ui.matchWrap();
            if (i > 0) cardLp.topMargin = Ui.dp(host, 10);
            list.addView(card, cardLp);
        }
        return list;
    }

    private void continueWriting(Book book) {
        Chapter chapter = book.findChapter(store.getLastChapterId());
        if (chapter == null) chapter = book.latestChapter();
        if (chapter == null && !book.chapters.isEmpty()) chapter = book.chapters.get(0);
        if (chapter == null) {
            addChapter(book);
        } else {
            host.openEditor(book.id, chapter.id);
        }
    }

    private void addChapter(Book book) {
        Chapter chapter = store.createChapter(book);
        host.openEditor(book.id, chapter.id);
    }

    private void showBookActions(Book book) {
        host.showActions(book.displayTitle(),
                new String[]{"编辑作品信息", "导出整本 TXT", "删除作品"},
                new int[]{R.drawable.ic_edit, R.drawable.ic_export, R.drawable.ic_delete},
                2, index -> {
                    if (index == 0) {
                        showEditBookSheet(book);
                    } else if (index == 1) {
                        try {
                            String path = store.exportBook(book);
                            host.snack("已导出：" + path);
                        } catch (Exception e) {
                            host.snack("导出失败：" + e.getMessage());
                        }
                    } else if (index == 2) {
                        host.showConfirm("删除《" + book.displayTitle() + "》？",
                                "作品和所有章节将从本机永久删除，无法恢复。", "删除", true, () -> {
                                    store.deleteBook(book.id);
                                    host.closeBook();
                                    host.snack("作品已删除");
                                });
                    }
                });
    }

    private void showChapterActions(Book book, Chapter chapter, int index) {
        host.showActions(chapter.displayTitle(),
                new String[]{"重命名章节", "上移", "下移", "删除章节"},
                new int[]{R.drawable.ic_edit, R.drawable.ic_arrow_up,
                        R.drawable.ic_arrow_down, R.drawable.ic_delete},
                3, action -> {
                    if (action == 0) {
                        host.showInput("重命名章节", "章节标题", chapter.title, "保存", value -> {
                            chapter.title = value;
                            chapter.updatedAt = System.currentTimeMillis();
                            book.updatedAt = chapter.updatedAt;
                            store.saveLibrary();
                            host.refreshCurrent();
                        });
                    } else if (action == 1) {
                        if (index <= 0) {
                            host.snack("已经是第一章");
                        } else {
                            store.moveChapter(book, index, -1);
                            host.refreshCurrent();
                            host.snack("章节顺序已更新");
                        }
                    } else if (action == 2) {
                        if (index >= book.chapters.size() - 1) {
                            host.snack("已经是最后一章");
                        } else {
                            store.moveChapter(book, index, 1);
                            host.refreshCurrent();
                            host.snack("章节顺序已更新");
                        }
                    } else if (action == 3) {
                        host.showConfirm("删除「" + chapter.displayTitle() + "」？",
                                "这一章的正文将被永久删除，无法恢复。", "删除", true, () -> {
                                    store.deleteChapter(book, chapter.id);
                                    host.refreshCurrent();
                                    host.snack("章节已删除");
                                });
                    }
                });
    }

    private void showEditBookSheet(Book book) {
        LinearLayout content = Ui.column(host);
        content.setPadding(Ui.dp(host, 22), Ui.dp(host, 4), Ui.dp(host, 22), Ui.dp(host, 20));
        content.addView(Ui.serif(host, "编辑作品信息", 22, p.onSurface, 700), Ui.matchWrap());
        TextView sub = Ui.text(host, "书名、类型和简介都可以随时修改。", 13, p.onSurfaceVariant, 500);
        LinearLayout.LayoutParams slp = Ui.matchWrap();
        slp.topMargin = Ui.dp(host, 4);
        content.addView(sub, slp);

        TextView nameLabel = Widgets.sectionLabel(host, p, "作品名称");
        LinearLayout.LayoutParams nllp = Ui.matchWrap();
        nllp.topMargin = Ui.dp(host, 18);
        content.addView(nameLabel, nllp);
        EditText nameField = Widgets.textField(host, p, "作品名称", false);
        nameField.setText(book.title == null ? "" : book.title);
        nameField.setSelection(nameField.getText().length());
        LinearLayout.LayoutParams nflp = Ui.matchWrap();
        nflp.topMargin = Ui.dp(host, 8);
        content.addView(nameField, nflp);

        TextView genreLabel = Widgets.sectionLabel(host, p, "作品类型");
        LinearLayout.LayoutParams gllp = Ui.matchWrap();
        gllp.topMargin = Ui.dp(host, 16);
        content.addView(genreLabel, gllp);

        final int[] selectedGenre = {0};
        for (int i = 0; i < GENRES.length; i++) {
            if (GENRES[i].equals(book.genre)) {
                selectedGenre[0] = i;
                break;
            }
        }
        final TextView[] genreViews = new TextView[GENRES.length];
        for (int rowIndex = 0; rowIndex < 2; rowIndex++) {
            LinearLayout row = Ui.row(host);
            LinearLayout.LayoutParams rlp = Ui.matchWrap();
            rlp.topMargin = Ui.dp(host, 8);
            for (int col = 0; col < 3; col++) {
                final int idx = rowIndex * 3 + col;
                TextView tv = Ui.text(host, GENRES[idx], 13, p.onSurfaceVariant, 600);
                tv.setGravity(Gravity.CENTER);
                tv.setPadding(Ui.dp(host, 8), Ui.dp(host, 10), Ui.dp(host, 8), Ui.dp(host, 10));
                tv.setClickable(true);
                tv.setFocusable(true);
                tv.setOnClickListener(v -> {
                    selectedGenre[0] = idx;
                    for (int k = 0; k < genreViews.length; k++) {
                        styleGenre(genreViews[k], k == selectedGenre[0]);
                    }
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (col > 0) lp.setMarginStart(Ui.dp(host, 8));
                row.addView(tv, lp);
                genreViews[idx] = tv;
            }
            content.addView(row, rlp);
        }
        for (int i = 0; i < genreViews.length; i++) {
            styleGenre(genreViews[i], i == selectedGenre[0]);
        }

        TextView descLabel = Widgets.sectionLabel(host, p, "一句话简介");
        LinearLayout.LayoutParams dllp = Ui.matchWrap();
        dllp.topMargin = Ui.dp(host, 16);
        content.addView(descLabel, dllp);
        EditText descField = Widgets.textField(host, p, "这个故事讲了一个怎样的故事？", true);
        descField.setMinLines(2);
        descField.setMaxLines(4);
        descField.setText(book.description == null ? "" : book.description);
        LinearLayout.LayoutParams dflp = Ui.matchWrap();
        dflp.topMargin = Ui.dp(host, 8);
        content.addView(descField, dflp);

        LinearLayout buttons = Ui.row(host);
        buttons.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        LinearLayout.LayoutParams blp = Ui.matchWrap();
        blp.topMargin = Ui.dp(host, 20);
        LinearLayout cancel = Widgets.buttonText(host, p, "取消");
        LinearLayout save = Widgets.buttonFilled(host, p, "保存修改", 0);
        LinearLayout.LayoutParams clp = Ui.wrapWrap();
        clp.setMarginEnd(Ui.dp(host, 8));
        buttons.addView(cancel, clp);
        buttons.addView(save, Ui.wrapWrap());
        content.addView(buttons, blp);

        final android.app.Dialog dialog = host.showSheet(content);
        cancel.setOnClickListener(v -> dialog.dismiss());
        save.setOnClickListener(v -> {
            String name = nameField.getText().toString().trim();
            if (name.isEmpty()) {
                nameField.setError("请输入作品名称");
                nameField.requestFocus();
                return;
            }
            store.updateBook(book, name, GENRES[selectedGenre[0]],
                    descField.getText().toString().trim());
            dialog.dismiss();
            host.refreshCurrent();
            host.snack("作品信息已更新");
        });
    }

    private void styleGenre(TextView tv, boolean selected) {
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
}
