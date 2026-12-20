package com.mojian.writer.ui;

import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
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

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Bookshelf / home destination. */
public class HomeScreen {
    private static final String[] GENRES = {"都市", "悬疑", "科幻", "奇幻", "言情", "治愈"};
    private static final long SEARCH_DEBOUNCE_MS = 160L;
    private static final int MAX_CHAPTER_HITS = 20;

    private final MainActivity host;
    private final Store store;
    private final Theme.Palette p;
    private final boolean twoPane;
    private final boolean grid;

    private LinearLayout shelfContainer;
    private TextView shelfCountChip;
    private TextView sortButtonLabel;
    private TextView filterButtonLabel;
    private ImageView filterIcon;
    private LinearLayout filterButton;
    private EditText searchField;
    private ImageView clearSearch;
    private LinearLayout fab;
    private String query = "";
    private int sortMode;
    private int filterStatus;
    private String filterGenre = "";
    private final Handler searchHandler = new Handler(Looper.getMainLooper());
    private Runnable searchRunnable;

    public HomeScreen(MainActivity host) {
        this.host = host;
        this.store = host.store();
        this.p = host.palette();
        this.twoPane = Ui.twoPane(host);
        this.grid = twoPane && Ui.twoColumnBooks(host);
        this.sortMode = store.getShelfSort();
        this.filterStatus = store.getShelfFilterStatus();
        this.filterGenre = store.getShelfFilterGenre();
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
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        page.addView(scroll, slp);

        FrameLayout scrollInner = new FrameLayout(host);
        LinearLayout content = Ui.column(host);
        int avail = Ui.screenWidthPx(host) - (Ui.useRail(host) ? Ui.dp(host, 88) : 0);
        int contentW = Math.min(Ui.dp(host, 1320), avail);
        int padH = twoPane ? Ui.dp(host, 32) : Ui.dp(host, 20);
        content.setPadding(padH, Ui.dp(host, 6), padH, Ui.dp(host, 104));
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
            LinearLayout right = Ui.column(host);
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.42f);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.58f);
            rlp.setMarginStart(Ui.dp(host, 24));
            columns.addView(left, llp);
            columns.addView(right, rlp);
            content.addView(columns, Ui.matchWrap());

            left.addView(buildContinueCard(), Ui.matchWrap());
            LinearLayout.LayoutParams srp = Ui.matchWrap();
            srp.topMargin = Ui.dp(host, 14);
            left.addView(buildStatsRow(), srp);
            LinearLayout.LayoutParams tip = Ui.matchWrap();
            tip.topMargin = Ui.dp(host, 14);
            left.addView(buildReminderCard(), tip);
            Motion.staggerEntrance(left);

            right.addView(buildShelfSection(), Ui.matchWrap());
        } else {
            View continueCard = buildContinueCard();
            content.addView(continueCard, Ui.matchWrap());
            LinearLayout.LayoutParams srp = Ui.matchWrap();
            srp.topMargin = Ui.dp(host, 14);
            View statsRow = buildStatsRow();
            content.addView(statsRow, srp);
            Motion.enter(continueCard);
            Motion.enter(statsRow);
            LinearLayout.LayoutParams sec = Ui.matchWrap();
            sec.topMargin = Ui.dp(host, 22);
            content.addView(buildShelfSection(), sec);
        }

        root.addView(page);

        // Soft fade behind the FAB so scrolling cards never collide harshly.
        View scrim = new View(host);
        scrim.setBackground(Ui.verticalGradient(Theme.alpha(p.background, 0f), p.background));
        FrameLayout.LayoutParams scrimLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(host, 96), Gravity.BOTTOM);
        root.addView(scrim, scrimLp);

        fab = Widgets.extendedFab(host, p, "新建作品", R.drawable.ic_add);
        fab.setOnClickListener(v -> showNewBookSheet());
        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.END);
        flp.setMargins(0, 0, Ui.dp(host, 24), Ui.dp(host, 22));
        root.addView(fab, flp);

        return root;
    }

    private View buildTopBar() {
        LinearLayout bar = Ui.row(host);
        bar.setPadding(Ui.dp(host, twoPane ? 32 : 18), Ui.dp(host, 12),
                Ui.dp(host, twoPane ? 32 : 14), Ui.dp(host, 8));
        bar.setBackgroundColor(p.background);

        FrameLayout badge = Widgets.logoBadge(host, p, twoPane ? 38 : 34);
        bar.addView(badge);

        LinearLayout titles = Ui.column(host);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.setMarginStart(Ui.dp(host, 12));
        TextView title = Ui.serif(host, "墨笺", 21, p.onSurface, 700);
        TextView subtitle = Ui.text(host, "让故事自然生长", 11, p.onSurfaceVariant, 500);
        LinearLayout.LayoutParams slp = Ui.wrapWrap();
        slp.topMargin = Ui.dp(host, 2);
        titles.addView(title, Ui.wrapWrap());
        titles.addView(subtitle, slp);
        bar.addView(titles, tlp);

        int today = store.getDailyWords(java.time.LocalDate.now());
        TextView chip = Ui.text(host, "今日 " + Ui.formatNumber(today) + " 字", 12,
                p.onPrimaryContainer, 700);
        chip.setPadding(Ui.dp(host, 13), Ui.dp(host, 8), Ui.dp(host, 13), Ui.dp(host, 8));
        chip.setBackground(Ui.selectable(p.primaryContainer, Ui.dp(host, 999),
                Theme.alpha(p.onPrimaryContainer, 0.14f)));
        chip.setClickable(true);
        chip.setOnClickListener(v -> host.showTab(MainActivity.TAB_STATS));
        bar.addView(chip);
        return bar;
    }

    private View buildContinueCard() {
        Book book = store.findBook(store.getLastBookId());
        if (book == null) {
            List<Book> sorted = store.getBooksSorted();
            if (!sorted.isEmpty()) book = sorted.get(0);
        }

        LinearLayout card = Ui.column(host);
        card.setPadding(Ui.dp(host, 20), Ui.dp(host, 18), Ui.dp(host, 20), Ui.dp(host, 18));
        card.setClipToOutline(true);

        if (book == null) {
            GradientDrawable bg = Ui.gradient(p.primary,
                    Theme.blend(p.primary, Color.BLACK, 0.36f), Ui.dp(host, 28));
            card.setBackground(Ui.ripple(bg, Theme.alpha(Color.WHITE, 0.12f)));
            TextView label = Ui.text(host, "开始创作", 11, Theme.alpha(Color.WHITE, 0.78f), 700);
            label.setLetterSpacing(0.06f);
            card.addView(label, Ui.wrapWrap());
            TextView title = Ui.serif(host, "写下你的第一本书", 23, Color.WHITE, 700);
            LinearLayout.LayoutParams tlp = Ui.wrapWrap();
            tlp.topMargin = Ui.dp(host, 6);
            card.addView(title, tlp);
            TextView sub = Ui.text(host, "灵感不必等准备好，先从一个名字开始。", 13,
                    Theme.alpha(Color.WHITE, 0.82f), 500);
            sub.setLineSpacing(0, 1.2f);
            LinearLayout.LayoutParams slp = Ui.wrapWrap();
            slp.topMargin = Ui.dp(host, 6);
            card.addView(sub, slp);

            LinearLayout btn = whiteButton("新建作品", R.drawable.ic_add);
            btn.setOnClickListener(v -> showNewBookSheet());
            LinearLayout.LayoutParams blp = Ui.wrapWrap();
            blp.topMargin = Ui.dp(host, 16);
            card.addView(btn, blp);
            return card;
        }

        final Book currentBook = book;
        Chapter chapter = currentBook.findChapter(store.getLastChapterId());
        if (chapter == null) chapter = currentBook.latestChapter();
        if (chapter == null && !currentBook.chapters.isEmpty()) chapter = currentBook.chapters.get(0);
        final Chapter currentChapter = chapter;

        GradientDrawable bg = Ui.gradient(CoverView.coverStart(currentBook.coverStyle),
                CoverView.coverEnd(currentBook.coverStyle), Ui.dp(host, 28));
        card.setBackground(Ui.ripple(bg, Theme.alpha(Color.WHITE, 0.10f)));
        card.setClickable(true);

        LinearLayout row = Ui.row(host);
        row.setGravity(Gravity.TOP);

        CoverView cover = new CoverView(host);
        cover.setCornerRadiusDp(12);
        cover.setBook(currentBook.displayTitle(), currentBook.genre, currentBook.coverStyle);
        cover.setTag(R.id.mojian_cover_book_id, currentBook.id);
        card.setOnClickListener(v -> host.openBook(currentBook.id, cover));
        LinearLayout.LayoutParams cvlp = new LinearLayout.LayoutParams(Ui.dp(host, 60), Ui.dp(host, 84));
        cvlp.setMarginEnd(Ui.dp(host, 16));
        row.addView(cover, cvlp);

        LinearLayout info = Ui.column(host);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        row.addView(info, ilp);

        LinearLayout topRow = Ui.row(host);
        TextView label = Ui.text(host, "继续创作", 11, Theme.alpha(Color.WHITE, 0.80f), 700);
        label.setLetterSpacing(0.06f);
        topRow.addView(label);
        topRow.addView(Ui.spacer(host));
        TextView words = Ui.text(host, Ui.formatNumber(currentBook.wordCount()) + " 字", 11,
                Theme.alpha(Color.WHITE, 0.72f), 600);
        topRow.addView(words);
        info.addView(topRow, Ui.matchWrap());

        TextView title = Ui.serif(host, currentBook.displayTitle(), 20, Color.WHITE, 700);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tlp = Ui.matchWrap();
        tlp.topMargin = Ui.dp(host, 5);
        info.addView(title, tlp);

        String chapterLine = currentChapter == null ? "还没有章节，点击开始第一章"
                : currentChapter.displayTitle() + " · " + Ui.formatNumber(currentChapter.wordCount()) + " 字";
        TextView chapterView = Ui.text(host, chapterLine, 12,
                Theme.alpha(Color.WHITE, 0.80f), 500);
        chapterView.setSingleLine(true);
        chapterView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams chlp = Ui.matchWrap();
        chlp.topMargin = Ui.dp(host, 4);
        info.addView(chapterView, chlp);

        String meta = currentBook.chapters.size() + " 章 · "
                + (twoPane ? "最近编辑 " : "") + Ui.formatRelativeTime(currentBook.updatedAt);
        TextView metaView = Ui.text(host, meta, 11, Theme.alpha(Color.WHITE, 0.66f), 500);
        metaView.setSingleLine(true);
        metaView.setEllipsize(android.text.TextUtils.TruncateAt.END);

        LinearLayout writeButton = whiteButton("继续写作", R.drawable.ic_edit);
        writeButton.setOnClickListener(v -> {
            if (currentChapter != null) {
                host.openEditor(currentBook.id, currentChapter.id);
            } else {
                Chapter created = store.createChapter(currentBook);
                host.openEditor(currentBook.id, created.id);
            }
        });

        boolean compactMeta = Ui.screenWidthDp(host) < 360;
        LinearLayout actionRow = Ui.row(host);
        if (compactMeta) {
            // Ultra-narrow cards have no room for meta + button on one line:
            // give the meta its own row so the timestamp is never truncated.
            LinearLayout.LayoutParams mlp = Ui.matchWrap();
            mlp.topMargin = Ui.dp(host, 8);
            info.addView(metaView, mlp);
            actionRow.setGravity(Gravity.END);
            LinearLayout.LayoutParams arlp = Ui.matchWrap();
            arlp.topMargin = Ui.dp(host, 6);
            info.addView(actionRow, arlp);
            actionRow.addView(writeButton, Ui.wrapWrap());
        } else {
            LinearLayout.LayoutParams arlp = Ui.matchWrap();
            arlp.topMargin = Ui.dp(host, 10);
            info.addView(actionRow, arlp);
            actionRow.addView(metaView, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            actionRow.addView(writeButton, Ui.wrapWrap());
        }

        card.addView(row, Ui.matchWrap());
        return card;
    }

    private LinearLayout whiteButton(String label, int iconRes) {
        LinearLayout b = Ui.row(host);
        b.setGravity(Gravity.CENTER);
        b.setPadding(Ui.dp(host, 13), 0, Ui.dp(host, 15), 0);
        b.setMinimumHeight(Ui.dp(host, 38));
        b.setBackground(Ui.selectable(Color.parseColor("#FFF9EF"), Ui.dp(host, 999),
                Theme.alpha(Color.BLACK, 0.12f)));
        b.setClickable(true);
        b.setFocusable(true);
        ImageView icon = Widgets.icon(host, iconRes, Color.parseColor("#173B30"), 16);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(Ui.dp(host, 16), Ui.dp(host, 16));
        ilp.setMarginEnd(Ui.dp(host, 6));
        b.addView(icon, ilp);
        b.addView(Ui.text(host, label, 13, Color.parseColor("#173B30"), 700));
        return b;
    }

    private View buildStatsRow() {
        LinearLayout row = Ui.row(host);
        row.setGravity(Gravity.TOP);

        int today = store.getDailyWords(java.time.LocalDate.now());
        int goal = Math.max(1, store.getDailyGoal());
        int streak = store.getStreak();
        int weekTotal = store.weekTotal();

        LinearLayout cardA = Ui.column(host);
        cardA.setBackground(Ui.roundedStroke(p.surfaceLow,
                Theme.alpha(p.outlineVariant, 0.55f), Ui.dp(host, 1), Ui.dp(host, 20)));
        cardA.setPadding(Ui.dp(host, 15), Ui.dp(host, 14), Ui.dp(host, 15), Ui.dp(host, 14));
        cardA.setClipToOutline(true);

        cardA.addView(Ui.text(host, "今日创作", 12, p.onSurfaceVariant, 600));
        LinearLayout numA = Ui.row(host);
        numA.setGravity(Gravity.BOTTOM);
        LinearLayout.LayoutParams nalp = Ui.wrapWrap();
        nalp.topMargin = Ui.dp(host, 6);
        CountUpTextView bigA = new CountUpTextView(host);
        Ui.setFont(bigA, "sans-serif", 700, 25, p.onSurface);
        bigA.setCount(today);
        TextView unitA = Ui.text(host, " 字", 12, p.onSurfaceVariant, 600);
        LinearLayout.LayoutParams ualp = Ui.wrapWrap();
        ualp.bottomMargin = Ui.dp(host, 4);
        numA.addView(bigA, Ui.wrapWrap());
        numA.addView(unitA, ualp);
        cardA.addView(numA, nalp);

        LinearProgressView bar = new LinearProgressView(host);
        bar.setColors(p.surfaceHigh, p.primary);
        bar.setProgressAnimated((float) today / goal, 120L);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(host, 7));
        blp.topMargin = Ui.dp(host, 10);
        cardA.addView(bar, blp);

        TextView goalText = Ui.text(host, "目标 " + Ui.formatNumber(goal) + " 字", 11,
                p.onSurfaceVariant, 500);
        LinearLayout.LayoutParams glp = Ui.wrapWrap();
        glp.topMargin = Ui.dp(host, 7);
        cardA.addView(goalText, glp);

        LinearLayout cardB = Ui.column(host);
        cardB.setBackground(Ui.roundedStroke(p.surfaceLow,
                Theme.alpha(p.outlineVariant, 0.55f), Ui.dp(host, 1), Ui.dp(host, 20)));
        cardB.setPadding(Ui.dp(host, 15), Ui.dp(host, 14), Ui.dp(host, 15), Ui.dp(host, 14));
        cardB.setClipToOutline(true);

        LinearLayout labelB = Ui.row(host);
        labelB.addView(Ui.text(host, "连续创作", 12, p.onSurfaceVariant, 600),
                Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        FrameLayout flameCircle = new FrameLayout(host);
        flameCircle.setBackground(Ui.rounded(p.secondaryContainer, Ui.dp(host, 999)));
        ImageView flame = Widgets.icon(host, R.drawable.ic_flame, p.secondary, 15);
        flameCircle.addView(flame, new FrameLayout.LayoutParams(
                Ui.dp(host, 15), Ui.dp(host, 15), Gravity.CENTER));
        labelB.addView(flameCircle, new LinearLayout.LayoutParams(Ui.dp(host, 27), Ui.dp(host, 27)));
        cardB.addView(labelB, Ui.matchWrap());

        LinearLayout numB = Ui.row(host);
        numB.setGravity(Gravity.BOTTOM);
        LinearLayout.LayoutParams nblp = Ui.wrapWrap();
        nblp.topMargin = Ui.dp(host, 5);
        CountUpTextView bigB = new CountUpTextView(host);
        Ui.setFont(bigB, "sans-serif", 700, 25, p.onSurface);
        bigB.setCount(streak);
        TextView unitB = Ui.text(host, " 天", 12, p.onSurfaceVariant, 600);
        LinearLayout.LayoutParams ublp = Ui.wrapWrap();
        ublp.bottomMargin = Ui.dp(host, 4);
        numB.addView(bigB, Ui.wrapWrap());
        numB.addView(unitB, ublp);
        cardB.addView(numB, nblp);

        TextView week = Ui.text(host, "本周 " + Ui.formatNumber(weekTotal) + " 字", 11,
                p.onSurfaceVariant, 500);
        LinearLayout.LayoutParams wlp = Ui.wrapWrap();
        wlp.topMargin = Ui.dp(host, 13);
        cardB.addView(week, wlp);

        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        LinearLayout.LayoutParams blpCard = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        blpCard.setMarginStart(Ui.dp(host, 12));
        row.addView(cardA, alp);
        row.addView(cardB, blpCard);
        return row;
    }

    private View buildReminderCard() {
        LinearLayout card = Widgets.tonalCard(host, p, p.primaryContainer, 22, 16);
        LinearLayout row = Ui.row(host);
        row.setGravity(Gravity.TOP);
        FrameLayout iconBox = new FrameLayout(host);
        iconBox.setBackground(Ui.rounded(Theme.alpha(p.onPrimaryContainer, 0.12f), Ui.dp(host, 12)));
        ImageView icon = Widgets.icon(host, R.drawable.ic_edit, p.onPrimaryContainer, 18);
        iconBox.addView(icon, new FrameLayout.LayoutParams(
                Ui.dp(host, 18), Ui.dp(host, 18), Gravity.CENTER));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(Ui.dp(host, 36), Ui.dp(host, 36));
        ilp.setMarginEnd(Ui.dp(host, 12));
        row.addView(iconBox, ilp);

        LinearLayout texts = Ui.column(host);
        texts.addView(Ui.text(host, "先完成，再完美", 14, p.onPrimaryContainer, 700));
        TextView sub = Ui.text(host, "把今天的第一个句子写下来，剩下的交给时间。",
                12, Theme.alpha(p.onPrimaryContainer, 0.78f), 500);
        sub.setLineSpacing(0, 1.2f);
        LinearLayout.LayoutParams slp = Ui.wrapWrap();
        slp.topMargin = Ui.dp(host, 3);
        texts.addView(sub, slp);
        row.addView(texts, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(row, Ui.matchWrap());
        return card;
    }

    private LinearLayout buildShelfToolButton(boolean sort) {
        LinearLayout pill = Ui.row(host);
        pill.setGravity(Gravity.CENTER);
        pill.setMinimumHeight(Ui.dp(host, 36));
        pill.setPadding(Ui.dp(host, 10), 0, Ui.dp(host, 12), 0);
        pill.setBackground(Ui.selectable(p.surfaceContainer, Ui.dp(host, 999), p.ripple));
        pill.setClickable(true);
        pill.setFocusable(true);
        ImageView icon = Widgets.icon(host,
                sort ? R.drawable.ic_sort : R.drawable.ic_filter, p.onSurfaceVariant, 15);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                Ui.dp(host, 15), Ui.dp(host, 15));
        ilp.setMarginEnd(Ui.dp(host, 6));
        pill.addView(icon, ilp);
        TextView label = Ui.text(host, "", 12, p.onSurfaceVariant, 600);
        label.setSingleLine(true);
        pill.addView(label);
        if (sort) {
            sortButtonLabel = label;
            pill.setOnClickListener(v -> showSortSheet());
        } else {
            filterButton = pill;
            filterIcon = icon;
            filterButtonLabel = label;
            pill.setOnClickListener(v -> showFilterSheet());
        }
        return pill;
    }

    private boolean filtersActive() {
        return filterStatus >= 0 || (filterGenre != null && !filterGenre.isEmpty());
    }

    private String filterSummary() {
        boolean hasStatus = filterStatus >= 0;
        boolean hasGenre = filterGenre != null && !filterGenre.isEmpty();
        if (hasStatus && hasGenre) return "2 项";
        if (hasStatus) return Book.statusLabel(filterStatus);
        if (hasGenre) return filterGenre;
        return "";
    }

    private void updateShelfToolbar() {
        if (shelfCountChip != null) {
            int total = store.getBooks().size();
            int visible = store.getBooksFilteredSorted(sortMode, filterStatus, filterGenre).size();
            shelfCountChip.setText(filtersActive()
                    ? visible + " / " + total + " 部" : total + " 部");
        }
        if (sortButtonLabel != null) {
            int safeSort = Math.max(Store.SORT_EDITED, Math.min(Store.SORT_STATUS, sortMode));
            sortButtonLabel.setText("排序 · " + Store.SORT_LABELS[safeSort]);
        }
        if (filterButtonLabel != null) {
            String summary = filterSummary();
            filterButtonLabel.setText(summary.isEmpty() ? "筛选" : "筛选 · " + summary);
            boolean active = filtersActive();
            filterButtonLabel.setTextColor(active ? p.onPrimaryContainer : p.onSurfaceVariant);
            if (filterIcon != null) {
                filterIcon.setColorFilter(active ? p.onPrimaryContainer : p.onSurfaceVariant);
            }
            if (filterButton != null) {
                filterButton.setBackground(Ui.selectable(
                        active ? p.primaryContainer : p.surfaceContainer,
                        Ui.dp(host, 999), p.ripple));
            }
        }
    }

    private View buildShelfSection() {
        LinearLayout section = Ui.column(host);

        LinearLayout header = Ui.row(host);
        header.addView(Ui.serif(host, "我的书架", 20, p.onSurface, 700));
        shelfCountChip = Widgets.chip(host, store.getBooks().size() + " 部",
                p.surfaceHigh, p.onSurfaceVariant);
        LinearLayout.LayoutParams cclp = Ui.wrapWrap();
        cclp.setMarginStart(Ui.dp(host, 10));
        header.addView(shelfCountChip, cclp);
        header.addView(Ui.spacer(host));
        section.addView(header, Ui.matchWrap());

        // Sort / filter toolbar.
        LinearLayout toolbar = Ui.row(host);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.addView(buildShelfToolButton(true), Ui.wrapWrap());
        LinearLayout.LayoutParams ftlp = Ui.wrapWrap();
        ftlp.setMarginStart(Ui.dp(host, 8));
        toolbar.addView(buildShelfToolButton(false), ftlp);
        LinearLayout.LayoutParams tlp = Ui.matchWrap();
        tlp.topMargin = Ui.dp(host, 10);
        section.addView(toolbar, tlp);

        // Search field.
        LinearLayout searchBox = Ui.row(host);
        searchBox.setBackground(Ui.rounded(p.surfaceContainer, Ui.dp(host, 999)));
        searchBox.setPadding(Ui.dp(host, 14), 0, Ui.dp(host, 6), 0);
        searchBox.setMinimumHeight(Ui.dp(host, 46));
        ImageView searchIcon = Widgets.icon(host, R.drawable.ic_search, p.onSurfaceVariant, 19);
        searchBox.addView(searchIcon);
        searchField = new EditText(host);
        searchField.setHint("搜索作品、章节标题或正文");
        searchField.setHintTextColor(p.onSurfaceVariant);
        searchField.setTextColor(p.onSurface);
        searchField.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14);
        searchField.setBackground(null);
        searchField.setSingleLine(true);
        searchField.setIncludeFontPadding(false);
        searchField.setPadding(Ui.dp(host, 9), 0, Ui.dp(host, 9), 0);
        searchField.setHighlightColor(Theme.alpha(p.primary, 0.22f));
        LinearLayout.LayoutParams sflp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        searchBox.addView(searchField, sflp);

        clearSearch = Widgets.iconButton(host, R.drawable.ic_close, p.onSurfaceVariant, p.ripple);
        clearSearch.setVisibility(View.GONE);
        LinearLayout.LayoutParams cslp = new LinearLayout.LayoutParams(Ui.dp(host, 34), Ui.dp(host, 34));
        clearSearch.setPadding(Ui.dp(host, 8), Ui.dp(host, 8), Ui.dp(host, 8), Ui.dp(host, 8));
        searchBox.addView(clearSearch, cslp);
        LinearLayout.LayoutParams sblp = Ui.matchWrap();
        sblp.topMargin = Ui.dp(host, 12);
        section.addView(searchBox, sblp);

        searchField.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                String raw = s == null ? "" : s.toString();
                query = raw.trim();
                clearSearch.setVisibility(raw.isEmpty() ? View.GONE : View.VISIBLE);
                if (searchRunnable != null) searchHandler.removeCallbacks(searchRunnable);
                searchRunnable = () -> renderBooks();
                searchHandler.postDelayed(searchRunnable, query.isEmpty() ? 0L : SEARCH_DEBOUNCE_MS);
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        clearSearch.setOnClickListener(v -> {
            if (searchRunnable != null) searchHandler.removeCallbacks(searchRunnable);
            searchField.setText("");
            query = "";
            clearSearch.setVisibility(View.GONE);
            renderBooks();
        });

        shelfContainer = Ui.column(host);
        LinearLayout.LayoutParams shlp = Ui.matchWrap();
        shlp.topMargin = Ui.dp(host, 12);
        section.addView(shelfContainer, shlp);

        renderBooks();
        return section;
    }

    private boolean shelfRendered;

    private void renderBooks() {
        if (shelfContainer == null) return;
        shelfContainer.removeAllViews();
        updateShelfToolbar();
        int totalBooks = store.getBooks().size();
        if (totalBooks == 0) {
            if (fab != null) fab.setVisibility(View.VISIBLE);
            shelfContainer.addView(Widgets.emptyState(host, p, R.drawable.ic_menu_book,
                    "书架还是空的", "写下第一个故事，让灵感有处安放。", "新建作品",
                    this::showNewBookSheet));
            return;
        }

        List<Book> visible = store.getBooksFilteredSorted(sortMode, filterStatus, filterGenre);
        String q = query.trim();
        // Keep the FAB out of the way while browsing search results, especially
        // on 320dp phones where it would cover the first matching chapter.
        if (fab != null) fab.setVisibility(q.isEmpty() ? View.VISIBLE : View.GONE);
        if (visible.isEmpty()) {
            shelfContainer.addView(Widgets.emptyState(host, p, R.drawable.ic_filter,
                    "没有符合筛选条件的作品", "换一个筛选条件，或清除筛选查看全部作品。", "清除筛选",
                    this::clearShelfFilters));
            return;
        }
        if (q.isEmpty()) {
            renderShelfBooks(visible);
            return;
        }

        List<Book> bookHits = new ArrayList<>();
        List<SearchHit> chapterHits = new ArrayList<>();
        int totalChapterHits = 0;
        for (Book b : visible) {
            if (contains(b.title, q) || contains(b.genre, q) || contains(b.description, q)) {
                bookHits.add(b);
            }
            for (Chapter c : b.chapters) {
                String snippet = chapterMatchSnippet(c, q);
                if (snippet != null) {
                    totalChapterHits++;
                    if (chapterHits.size() < MAX_CHAPTER_HITS) {
                        chapterHits.add(new SearchHit(b, c, snippet));
                    }
                }
            }
        }

        if (bookHits.isEmpty() && totalChapterHits == 0) {
            shelfContainer.addView(Widgets.emptyState(host, p, R.drawable.ic_search,
                    "没有找到相关内容", "换个关键词试试，或清空搜索。", "清空搜索",
                    () -> {
                        if (searchField != null) searchField.setText("");
                    }));
            return;
        }

        if (totalChapterHits > 0) {
            LinearLayout header = Ui.row(host);
            header.addView(Ui.text(host, "章节匹配", 13, p.onSurfaceVariant, 700));
            TextView count = Widgets.chip(host, totalChapterHits + " 章",
                    p.primaryContainer, p.onPrimaryContainer);
            LinearLayout.LayoutParams clp = Ui.wrapWrap();
            clp.setMarginStart(Ui.dp(host, 8));
            header.addView(count, clp);
            shelfContainer.addView(header, Ui.matchWrap());

            for (int i = 0; i < chapterHits.size(); i++) {
                LinearLayout.LayoutParams lp = Ui.matchWrap();
                lp.topMargin = Ui.dp(host, i == 0 ? 10 : 8);
                shelfContainer.addView(buildChapterHit(chapterHits.get(i), q), lp);
            }
            if (totalChapterHits > chapterHits.size()) {
                TextView more = Ui.text(host, "仅显示前 " + chapterHits.size() + " 章，"
                        + "输入更具体的关键词可缩小范围", 11, p.outline, 500);
                LinearLayout.LayoutParams mlp = Ui.matchWrap();
                mlp.topMargin = Ui.dp(host, 8);
                shelfContainer.addView(more, mlp);
            }
        }

        if (!bookHits.isEmpty()) {
            LinearLayout header = Ui.row(host);
            LinearLayout.LayoutParams hlp = Ui.matchWrap();
            if (totalChapterHits > 0) hlp.topMargin = Ui.dp(host, 18);
            header.addView(Ui.text(host, "作品匹配", 13, p.onSurfaceVariant, 700));
            TextView count = Widgets.chip(host, bookHits.size() + " 部",
                    p.surfaceHigh, p.onSurfaceVariant);
            LinearLayout.LayoutParams clp = Ui.wrapWrap();
            clp.setMarginStart(Ui.dp(host, 8));
            header.addView(count, clp);
            shelfContainer.addView(header, hlp);

            for (int i = 0; i < bookHits.size(); i++) {
                LinearLayout.LayoutParams lp = Ui.matchWrap();
                lp.topMargin = Ui.dp(host, i == 0 ? 10 : 12);
                shelfContainer.addView(buildBookCard(bookHits.get(i), false), lp);
            }
        }
    }

    private void clearShelfFilters() {
        filterStatus = -1;
        filterGenre = "";
        store.setShelfFilterStatus(-1);
        store.setShelfFilterGenre("");
        renderBooks();
    }

    private void showSortSheet() {
        LinearLayout content = Ui.column(host);
        content.setPadding(Ui.dp(host, 22), Ui.dp(host, 4), Ui.dp(host, 22), Ui.dp(host, 18));
        content.addView(Ui.serif(host, "书架排序", 22, p.onSurface, 700), Ui.matchWrap());
        TextView sub = Ui.text(host, "选择书架上作品的排列方式。", 13, p.onSurfaceVariant, 500);
        LinearLayout.LayoutParams slp = Ui.matchWrap();
        slp.topMargin = Ui.dp(host, 4);
        content.addView(sub, slp);

        final android.app.Dialog[] holder = new android.app.Dialog[1];
        for (int i = 0; i < Store.SORT_LABELS.length; i++) {
            final int index = i;
            boolean selected = index == sortMode;
            LinearLayout row = Ui.row(host);
            row.setPadding(Ui.dp(host, 12), Ui.dp(host, 11), Ui.dp(host, 12), Ui.dp(host, 11));
            row.setBackground(Ui.selectable(selected ? p.primaryContainer : Color.TRANSPARENT,
                    Ui.dp(host, 16), p.ripple));
            row.setClickable(true);
            row.setFocusable(true);
            row.setOnClickListener(v -> {
                sortMode = index;
                store.setShelfSort(index);
                if (holder[0] != null) holder[0].dismiss();
                renderBooks();
            });

            LinearLayout texts = Ui.column(host);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            texts.addView(Ui.text(host, Store.SORT_LABELS[index], 15,
                    selected ? p.onPrimaryContainer : p.onSurface, 600));
            TextView desc = Ui.text(host, Store.SORT_DESCRIPTIONS[index], 12,
                    selected ? Theme.alpha(p.onPrimaryContainer, 0.72f) : p.onSurfaceVariant, 500);
            LinearLayout.LayoutParams dlp = Ui.wrapWrap();
            dlp.topMargin = Ui.dp(host, 2);
            texts.addView(desc, dlp);
            row.addView(texts, tlp);

            if (selected) {
                row.addView(Widgets.icon(host, R.drawable.ic_check, p.onPrimaryContainer, 18));
            }
            LinearLayout.LayoutParams rlp = Ui.matchWrap();
            rlp.topMargin = Ui.dp(host, i == 0 ? 14 : 4);
            content.addView(row, rlp);
        }
        holder[0] = host.showSheet(content);
    }

    private void showFilterSheet() {
        final int[] selectedStatus = {filterStatus};
        final String[] selectedGenre = {filterGenre == null ? "" : filterGenre};

        LinearLayout content = Ui.column(host);
        content.setPadding(Ui.dp(host, 22), Ui.dp(host, 4), Ui.dp(host, 22), Ui.dp(host, 20));
        content.addView(Ui.serif(host, "筛选书架", 22, p.onSurface, 700), Ui.matchWrap());
        TextView sub = Ui.text(host, "按连载状态或作品类型缩小书架范围。", 13, p.onSurfaceVariant, 500);
        LinearLayout.LayoutParams slp = Ui.matchWrap();
        slp.topMargin = Ui.dp(host, 4);
        content.addView(sub, slp);

        TextView statusLabel = Widgets.sectionLabel(host, p, "连载状态");
        LinearLayout.LayoutParams stlp = Ui.matchWrap();
        stlp.topMargin = Ui.dp(host, 16);
        content.addView(statusLabel, stlp);

        final String[] statusLabels = {"全部", "连载中", "已完结", "暂停中"};
        final int[] statusValues = {-1, Book.STATUS_ONGOING, Book.STATUS_COMPLETED, Book.STATUS_PAUSED};
        final TextView[] statusViews = new TextView[statusLabels.length];
        LinearLayout statusRow = Ui.row(host);
        LinearLayout.LayoutParams srlp = Ui.matchWrap();
        srlp.topMargin = Ui.dp(host, 8);
        for (int i = 0; i < statusLabels.length; i++) {
            final int index = i;
            TextView tv = Ui.text(host, statusLabels[i], 12, p.onSurfaceVariant, 600);
            tv.setGravity(Gravity.CENTER);
            tv.setPadding(Ui.dp(host, 4), Ui.dp(host, 10), Ui.dp(host, 4), Ui.dp(host, 10));
            tv.setClickable(true);
            tv.setFocusable(true);
            tv.setOnClickListener(v -> {
                selectedStatus[0] = statusValues[index];
                for (int k = 0; k < statusViews.length; k++) {
                    styleGenre(statusViews[k], statusValues[k] == selectedStatus[0]);
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) lp.setMarginStart(Ui.dp(host, 6));
            statusRow.addView(tv, lp);
            statusViews[i] = tv;
        }
        content.addView(statusRow, srlp);

        TextView genreLabel = Widgets.sectionLabel(host, p, "作品类型");
        LinearLayout.LayoutParams glp = Ui.matchWrap();
        glp.topMargin = Ui.dp(host, 16);
        content.addView(genreLabel, glp);

        final String[] genreOptions = {"全部", "都市", "悬疑", "科幻", "奇幻", "言情", "治愈", "其他"};
        final TextView[] genreViews = new TextView[genreOptions.length];
        for (int rowIndex = 0; rowIndex < 2; rowIndex++) {
            LinearLayout row = Ui.row(host);
            LinearLayout.LayoutParams rlp = Ui.matchWrap();
            rlp.topMargin = Ui.dp(host, 8);
            for (int col = 0; col < 4; col++) {
                final int idx = rowIndex * 4 + col;
                TextView tv = Ui.text(host, genreOptions[idx], 12, p.onSurfaceVariant, 600);
                tv.setGravity(Gravity.CENTER);
                tv.setPadding(Ui.dp(host, 4), Ui.dp(host, 10), Ui.dp(host, 4), Ui.dp(host, 10));
                tv.setClickable(true);
                tv.setFocusable(true);
                tv.setOnClickListener(v -> {
                    selectedGenre[0] = idx == 0 ? "" : genreOptions[idx];
                    for (int k = 0; k < genreViews.length; k++) {
                        boolean selected = (k == 0 && selectedGenre[0].isEmpty())
                                || genreOptions[k].equals(selectedGenre[0]);
                        styleGenre(genreViews[k], selected);
                    }
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (col > 0) lp.setMarginStart(Ui.dp(host, 6));
                row.addView(tv, lp);
                genreViews[idx] = tv;
            }
            content.addView(row, rlp);
        }
        for (int i = 0; i < statusViews.length; i++) {
            styleGenre(statusViews[i], statusValues[i] == selectedStatus[0]);
        }
        for (int i = 0; i < genreViews.length; i++) {
            boolean selected = (i == 0 && selectedGenre[0].isEmpty())
                    || genreOptions[i].equals(selectedGenre[0]);
            styleGenre(genreViews[i], selected);
        }

        LinearLayout buttons = Ui.row(host);
        buttons.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        LinearLayout.LayoutParams blp = Ui.matchWrap();
        blp.topMargin = Ui.dp(host, 18);
        LinearLayout reset = Widgets.buttonText(host, p, "重置");
        LinearLayout apply = Widgets.buttonFilled(host, p, "应用筛选", 0);
        LinearLayout.LayoutParams rlp = Ui.wrapWrap();
        rlp.setMarginEnd(Ui.dp(host, 8));
        buttons.addView(reset, rlp);
        buttons.addView(apply, Ui.wrapWrap());
        content.addView(buttons, blp);

        final android.app.Dialog dialog = host.showSheet(content);
        reset.setOnClickListener(v -> {
            selectedStatus[0] = -1;
            selectedGenre[0] = "";
            for (int i = 0; i < statusViews.length; i++) {
                styleGenre(statusViews[i], statusValues[i] == -1);
            }
            for (int i = 0; i < genreViews.length; i++) {
                styleGenre(genreViews[i], i == 0);
            }
        });
        apply.setOnClickListener(v -> {
            filterStatus = selectedStatus[0];
            filterGenre = selectedGenre[0];
            store.setShelfFilterStatus(filterStatus);
            store.setShelfFilterGenre(filterGenre);
            dialog.dismiss();
            renderBooks();
        });
    }

    private void renderShelfBooks(List<Book> filtered) {
        if (grid) {
            for (int i = 0; i < filtered.size(); i += 2) {
                LinearLayout row = Ui.row(host);
                row.setGravity(Gravity.TOP);
                Book left = filtered.get(i);
                LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                row.addView(buildBookCard(left, true), llp);
                if (i + 1 < filtered.size()) {
                    Book right = filtered.get(i + 1);
                    LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                    rlp.setMarginStart(Ui.dp(host, 12));
                    row.addView(buildBookCard(right, true), rlp);
                } else {
                    View filler = new View(host);
                    LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                            0, 1, 1f);
                    flp.setMarginStart(Ui.dp(host, 12));
                    row.addView(filler, flp);
                }
                LinearLayout.LayoutParams rowLp = Ui.matchWrap();
                if (i > 0) rowLp.topMargin = Ui.dp(host, 12);
                shelfContainer.addView(row, rowLp);
            }
        } else {
            for (int i = 0; i < filtered.size(); i++) {
                LinearLayout.LayoutParams lp = Ui.matchWrap();
                if (i > 0) lp.topMargin = Ui.dp(host, 12);
                shelfContainer.addView(buildBookCard(filtered.get(i), false), lp);
            }
        }
        if (!shelfRendered) {
            shelfRendered = true;
            Motion.staggerEntrance(shelfContainer);
        }
    }

    private View buildChapterHit(SearchHit hit, String q) {
        LinearLayout card = Ui.row(host);
        card.setGravity(Gravity.TOP);
        card.setPadding(Ui.dp(host, 13), Ui.dp(host, 12), Ui.dp(host, 12), Ui.dp(host, 12));
        GradientDrawable bg = Ui.roundedStroke(p.surfaceLow,
                Theme.alpha(p.outlineVariant, 0.6f), Ui.dp(host, 1), Ui.dp(host, 18));
        card.setBackground(Ui.ripple(bg, p.ripple));
        card.setClipToOutline(true);
        card.setClickable(true);
        card.setFocusable(true);
        card.setContentDescription(hit.book.displayTitle() + " " + hit.chapter.displayTitle());
        card.setOnClickListener(v -> host.openEditor(hit.book.id, hit.chapter.id));

        FrameLayout badge = new FrameLayout(host);
        badge.setBackground(Ui.rounded(p.primaryContainer, Ui.dp(host, 12)));
        badge.addView(Widgets.icon(host, R.drawable.ic_description, p.onPrimaryContainer, 18),
                new FrameLayout.LayoutParams(Ui.dp(host, 18), Ui.dp(host, 18), Gravity.CENTER));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(Ui.dp(host, 38), Ui.dp(host, 38));
        blp.setMarginEnd(Ui.dp(host, 12));
        card.addView(badge, blp);

        LinearLayout info = Ui.column(host);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        card.addView(info, ilp);

        LinearLayout top = Ui.row(host);
        TextView title = Ui.serif(host, highlight(hit.chapter.displayTitle(), q, p.primary),
                15, p.onSurface, 700);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        top.addView(title, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView words = Ui.text(host, Ui.formatNumber(hit.chapter.wordCount()) + " 字",
                11, p.onSurfaceVariant, 600);
        LinearLayout.LayoutParams wlp = Ui.wrapWrap();
        wlp.setMarginStart(Ui.dp(host, 8));
        top.addView(words, wlp);
        info.addView(top, Ui.matchWrap());

        int index = hit.book.chapters.indexOf(hit.chapter) + 1;
        String meta = "《" + hit.book.displayTitle() + "》"
                + (index > 0 ? " · 第 " + index + " 章" : "");
        TextView metaView = Ui.text(host, meta, 11, p.outline, 500);
        metaView.setSingleLine(true);
        metaView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams mlp = Ui.wrapWrap();
        mlp.topMargin = Ui.dp(host, 2);
        info.addView(metaView, mlp);

        TextView snippet = Ui.text(host,
                highlight(hit.snippet, q, p.primary), 12, p.onSurfaceVariant, 500);
        snippet.setMaxLines(2);
        snippet.setEllipsize(android.text.TextUtils.TruncateAt.END);
        snippet.setLineSpacing(0, 1.15f);
        LinearLayout.LayoutParams slp = Ui.matchWrap();
        slp.topMargin = Ui.dp(host, 4);
        info.addView(snippet, slp);

        ImageView chevron = Widgets.icon(host, R.drawable.ic_chevron_right, p.outline, 18);
        LinearLayout.LayoutParams chlp = new LinearLayout.LayoutParams(Ui.dp(host, 18), Ui.dp(host, 18));
        chlp.setMarginStart(Ui.dp(host, 6));
        card.addView(chevron, chlp);
        return card;
    }

    private String chapterMatchSnippet(Chapter c, String q) {
        int idx = indexOfIgnoreCase(c.content, q, 0);
        if (idx >= 0) return contentSnippet(c.content, idx, q.length());
        if (contains(c.title, q)) {
            String excerpt = c.excerpt(72);
            return excerpt.isEmpty() ? "章节标题匹配" : excerpt;
        }
        return null;
    }

    private static String contentSnippet(String content, int matchIndex, int matchLen) {
        int start = Math.max(0, matchIndex - 24);
        int end = Math.min(content.length(), matchIndex + matchLen + 56);
        if (start > 0 && Character.isLowSurrogate(content.charAt(start))) start--;
        if (end < content.length() && Character.isLowSurrogate(content.charAt(end))) end++;
        String raw = content.substring(start, end);
        StringBuilder sb = new StringBuilder(raw.length());
        boolean pendingSpace = false;
        for (int i = 0; i < raw.length(); i++) {
            char ch = raw.charAt(i);
            if (Character.isWhitespace(ch)) {
                if (sb.length() > 0) pendingSpace = true;
            } else {
                if (pendingSpace) {
                    sb.append(' ');
                    pendingSpace = false;
                }
                sb.append(ch);
            }
        }
        String snippet = sb.toString().trim();
        if (start > 0) snippet = "…" + snippet;
        if (end < content.length()) snippet = snippet + "…";
        return snippet;
    }

    private SpannableString highlight(String text, String q, int accentColor) {
        String value = text == null ? "" : text;
        SpannableString sp = new SpannableString(value);
        if (q == null || q.isEmpty() || q.length() > value.length()) return sp;
        int from = 0;
        while (from <= value.length() - q.length()) {
            int idx = indexOfIgnoreCase(value, q, from);
            if (idx < 0) break;
            int end = idx + q.length();
            sp.setSpan(new ForegroundColorSpan(accentColor), idx, end,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            sp.setSpan(new StyleSpan(Typeface.BOLD), idx, end,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            from = Math.max(end, idx + 1);
        }
        return sp;
    }

    private static int indexOfIgnoreCase(String text, String q, int from) {
        if (text == null || q == null || q.isEmpty()) return -1;
        int max = text.length() - q.length();
        for (int i = Math.max(0, from); i <= max; i++) {
            if (text.regionMatches(true, i, q, 0, q.length())) return i;
        }
        return -1;
    }

    private static boolean contains(String value, String q) {
        return indexOfIgnoreCase(value, q, 0) >= 0;
    }

    private static final class SearchHit {
        final Book book;
        final Chapter chapter;
        final String snippet;

        SearchHit(Book book, Chapter chapter, String snippet) {
            this.book = book;
            this.chapter = chapter;
            this.snippet = snippet;
        }
    }

    private View buildBookCard(Book book, boolean gridMode) {
        LinearLayout card = Ui.row(host);
        card.setGravity(Gravity.TOP);
        card.setPadding(Ui.dp(host, 14), Ui.dp(host, 14), Ui.dp(host, 14), Ui.dp(host, 14));
        GradientDrawable content = Ui.roundedStroke(p.surfaceLow,
                Theme.alpha(p.outlineVariant, 0.6f), Ui.dp(host, 1), Ui.dp(host, 20));
        card.setBackground(Ui.ripple(content, p.ripple));
        card.setClipToOutline(true);
        card.setClickable(true);
        card.setFocusable(true);
        card.setContentDescription(book.displayTitle() + " · " + book.statusLabel()
                + " · " + Ui.formatNumber(book.wordCount()) + " 字");
        if (gridMode) {
            card.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(host, 130)));
        }

        CoverView cover = new CoverView(host);
        cover.setCornerRadiusDp(9);
        cover.setBook(book.displayTitle(), book.genre, book.coverStyle);
        cover.setTag(R.id.mojian_cover_book_id, book.id);
        LinearLayout.LayoutParams cvlp = new LinearLayout.LayoutParams(Ui.dp(host, 58), Ui.dp(host, 82));
        cvlp.setMarginEnd(Ui.dp(host, 13));
        card.addView(cover, cvlp);
        card.setOnClickListener(v -> host.openBook(book.id, cover));

        LinearLayout info = Ui.column(host);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        card.addView(info, ilp);

        TextView title = Ui.serif(host, book.displayTitle(), 16, p.onSurface, 700);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        info.addView(title, Ui.matchWrap());

        LinearLayout meta = Ui.row(host);
        LinearLayout.LayoutParams mlp = Ui.wrapWrap();
        mlp.topMargin = Ui.dp(host, 4);
        meta.addView(Widgets.chip(host, book.genre == null || book.genre.isEmpty() ? "其他" : book.genre,
                p.primaryContainer, p.onPrimaryContainer));
        TextView words = Ui.text(host, Ui.formatNumber(book.wordCount()) + " 字", 11,
                p.onSurfaceVariant, 600);
        LinearLayout.LayoutParams wlp = Ui.wrapWrap();
        wlp.setMarginStart(Ui.dp(host, 8));
        meta.addView(words, wlp);
        info.addView(meta, mlp);

        String desc = book.description == null || book.description.trim().isEmpty()
                ? "还没有简介，点开写下一句吧。" : book.description.trim();
        TextView descView = Ui.text(host, desc, 12, p.onSurfaceVariant, 500);
        descView.setMaxLines(gridMode ? 1 : 2);
        descView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        descView.setLineSpacing(0, 1.15f);
        LinearLayout.LayoutParams dlp = Ui.matchWrap();
        dlp.topMargin = Ui.dp(host, 5);
        info.addView(descView, dlp);

        LinearLayout bottom = Ui.row(host);
        LinearLayout.LayoutParams blp = Ui.matchWrap();
        blp.topMargin = Ui.dp(host, gridMode ? 2 : 5);
        TextView updated = Ui.text(host, book.chapters.size() + " 章 · " + book.statusLabel()
                + " · " + Ui.formatRelativeTime(book.updatedAt), 11, p.outline, 500);
        bottom.addView(updated, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ImageView more = Widgets.iconButton(host, R.drawable.ic_more, p.onSurfaceVariant, p.ripple);
        more.setPadding(Ui.dp(host, 6), Ui.dp(host, 6), Ui.dp(host, 6), Ui.dp(host, 6));
        more.setOnClickListener(v -> showBookActions(book));
        bottom.addView(more, new LinearLayout.LayoutParams(Ui.dp(host, 28), Ui.dp(host, 28)));
        info.addView(bottom, blp);

        return card;
    }

    private void showBookActions(Book book) {
        host.showActions(book.displayTitle(),
                new String[]{"重命名作品", "删除作品"},
                new int[]{R.drawable.ic_edit, R.drawable.ic_delete}, 1, index -> {
                    if (index == 0) {
                        host.showInput("重命名作品", "作品名称", book.title, "保存", value -> {
                            store.updateBook(book, value, book.genre, book.description);
                            host.refreshCurrent();
                        });
                    } else if (index == 1) {
                        host.showConfirm("删除《" + book.displayTitle() + "》？",
                                "作品和所有章节将从本机永久删除，无法恢复。", "删除", true, () -> {
                                    store.deleteBook(book.id);
                                    host.refreshCurrent();
                                    host.snack("作品已删除");
                                });
                    }
                });
    }

    private void showNewBookSheet() {
        LinearLayout content = Ui.column(host);
        content.setPadding(Ui.dp(host, 22), Ui.dp(host, 4), Ui.dp(host, 22), Ui.dp(host, 20));

        TextView title = Ui.serif(host, "开始一部新作品", 22, p.onSurface, 700);
        content.addView(title, Ui.matchWrap());
        TextView sub = Ui.text(host, "先写下名字，故事可以慢慢长出来。", 13, p.onSurfaceVariant, 500);
        LinearLayout.LayoutParams slp = Ui.matchWrap();
        slp.topMargin = Ui.dp(host, 4);
        content.addView(sub, slp);

        TextView nameLabel = Widgets.sectionLabel(host, p, "作品名称");
        LinearLayout.LayoutParams nllp = Ui.matchWrap();
        nllp.topMargin = Ui.dp(host, 18);
        content.addView(nameLabel, nllp);
        EditText nameField = Widgets.textField(host, p, "例如：雾港来信", false);
        LinearLayout.LayoutParams nflp = Ui.matchWrap();
        nflp.topMargin = Ui.dp(host, 8);
        content.addView(nameField, nflp);

        TextView genreLabel = Widgets.sectionLabel(host, p, "作品类型");
        LinearLayout.LayoutParams gllp = Ui.matchWrap();
        gllp.topMargin = Ui.dp(host, 16);
        content.addView(genreLabel, gllp);

        final int[] selectedGenre = {0};
        final TextView[] genreViews = new TextView[GENRES.length];
        for (int rowIndex = 0; rowIndex < 2; rowIndex++) {
            LinearLayout row = Ui.row(host);
            LinearLayout.LayoutParams rlp = Ui.matchWrap();
            rlp.topMargin = Ui.dp(host, rowIndex == 0 ? 8 : 8);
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
            styleGenre(genreViews[i], i == 0);
        }

        TextView statusLabel = Widgets.sectionLabel(host, p, "连载状态");
        LinearLayout.LayoutParams stllp = Ui.matchWrap();
        stllp.topMargin = Ui.dp(host, 16);
        content.addView(statusLabel, stllp);

        final int[] selectedStatus = {Book.STATUS_ONGOING};
        final TextView[] statusViews = new TextView[Book.STATUS_LABELS.length];
        LinearLayout statusRow = Ui.row(host);
        LinearLayout.LayoutParams srlp = Ui.matchWrap();
        srlp.topMargin = Ui.dp(host, 8);
        for (int i = 0; i < Book.STATUS_LABELS.length; i++) {
            final int idx = i;
            TextView tv = Ui.text(host, Book.STATUS_LABELS[idx], 13, p.onSurfaceVariant, 600);
            tv.setGravity(Gravity.CENTER);
            tv.setPadding(Ui.dp(host, 6), Ui.dp(host, 10), Ui.dp(host, 6), Ui.dp(host, 10));
            tv.setClickable(true);
            tv.setFocusable(true);
            tv.setOnClickListener(v -> {
                selectedStatus[0] = idx;
                for (int k = 0; k < statusViews.length; k++) {
                    styleGenre(statusViews[k], k == selectedStatus[0]);
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) lp.setMarginStart(Ui.dp(host, 8));
            statusRow.addView(tv, lp);
            statusViews[idx] = tv;
        }
        for (int i = 0; i < statusViews.length; i++) {
            styleGenre(statusViews[i], i == 0);
        }
        content.addView(statusRow, srlp);

        TextView descLabel = Widgets.sectionLabel(host, p, "一句话简介");
        LinearLayout.LayoutParams dllp = Ui.matchWrap();
        dllp.topMargin = Ui.dp(host, 16);
        content.addView(descLabel, dllp);
        EditText descField = Widgets.textField(host, p, "这个故事讲了一个怎样的开始？（可选）", true);
        descField.setMinLines(2);
        descField.setMaxLines(4);
        LinearLayout.LayoutParams dflp = Ui.matchWrap();
        dflp.topMargin = Ui.dp(host, 8);
        content.addView(descField, dflp);

        LinearLayout buttons = Ui.row(host);
        buttons.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        LinearLayout.LayoutParams blp = Ui.matchWrap();
        blp.topMargin = Ui.dp(host, 20);
        LinearLayout cancel = Widgets.buttonText(host, p, "取消");
        LinearLayout create = Widgets.buttonFilled(host, p, "创建作品", R.drawable.ic_add);
        LinearLayout.LayoutParams clp = Ui.wrapWrap();
        clp.setMarginEnd(Ui.dp(host, 8));
        buttons.addView(cancel, clp);
        buttons.addView(create, Ui.wrapWrap());
        content.addView(buttons, blp);

        final android.app.Dialog dialog = host.showSheet(content);
        cancel.setOnClickListener(v -> dialog.dismiss());
        create.setOnClickListener(v -> {
            String name = nameField.getText().toString().trim();
            if (name.isEmpty()) {
                nameField.setError("请输入作品名称");
                nameField.requestFocus();
                return;
            }
            String genre = GENRES[selectedGenre[0]];
            String desc = descField.getText().toString().trim();
            Book book = store.createBook(name, genre, desc, selectedStatus[0]);
            Chapter first = store.createChapter(book);
            // A brand-new book should always be visible when the user returns.
            sortMode = Store.SORT_EDITED;
            filterStatus = -1;
            filterGenre = "";
            store.setShelfSort(sortMode);
            store.setShelfFilterStatus(-1);
            store.setShelfFilterGenre("");
            dialog.dismiss();
            host.openEditor(book.id, first.id);
            host.snack("新作品已创建，开始写第一章吧");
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
