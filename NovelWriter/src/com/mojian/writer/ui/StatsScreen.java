package com.mojian.writer.ui;

import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.mojian.writer.MainActivity;
import com.mojian.writer.R;
import com.mojian.writer.data.Store;
import com.mojian.writer.model.Book;

import java.time.LocalDate;
import java.util.List;

/** Writing statistics destination. */
public class StatsScreen {
    private final MainActivity host;
    private final Store store;
    private final Theme.Palette p;
    private final boolean twoPane;

    public StatsScreen(MainActivity host) {
        this.host = host;
        this.store = host.store();
        this.p = host.palette();
        this.twoPane = Ui.twoPane(host);
    }

    public View build() {
        FrameLayout root = new FrameLayout(host);
        root.setBackground(Ui.screenBackground(host, p));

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

        if (twoPane) {
            LinearLayout columns = Ui.row(host);
            columns.setGravity(Gravity.TOP);
            LinearLayout left = Ui.column(host);
            LinearLayout right = Ui.column(host);
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.46f);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.54f);
            rlp.setMarginStart(Ui.dp(host, 24));
            columns.addView(left, llp);
            columns.addView(right, rlp);
            content.addView(columns, Ui.matchWrap());

            left.addView(buildGoalCard(), Ui.matchWrap());
            LinearLayout.LayoutParams srp = Ui.matchWrap();
            srp.topMargin = Ui.dp(host, 14);
            left.addView(buildStatsRow(), srp);
            LinearLayout.LayoutParams hrp = Ui.matchWrap();
            hrp.topMargin = Ui.dp(host, 14);
            left.addView(buildHabitsCard(), hrp);
            Motion.staggerEntrance(left);

            right.addView(buildChartCard(), Ui.matchWrap());
            LinearLayout.LayoutParams brp = Ui.matchWrap();
            brp.topMargin = Ui.dp(host, 14);
            right.addView(buildBooksCard(), brp);
            Motion.staggerEntrance(right);
        } else {
            content.addView(buildGoalCard(), Ui.matchWrap());
            LinearLayout.LayoutParams srp = Ui.matchWrap();
            srp.topMargin = Ui.dp(host, 14);
            content.addView(buildStatsRow(), srp);
            LinearLayout.LayoutParams crp = Ui.matchWrap();
            crp.topMargin = Ui.dp(host, 14);
            content.addView(buildChartCard(), crp);
            LinearLayout.LayoutParams brp = Ui.matchWrap();
            brp.topMargin = Ui.dp(host, 14);
            content.addView(buildBooksCard(), brp);
            LinearLayout.LayoutParams hrp = Ui.matchWrap();
            hrp.topMargin = Ui.dp(host, 14);
            content.addView(buildHabitsCard(), hrp);
            Motion.staggerEntrance(content);
        }

        root.addView(page);
        return root;
    }

    private View buildTopBar() {
        LinearLayout bar = Ui.row(host);
        bar.setPadding(Ui.dp(host, twoPane ? 32 : 20), Ui.dp(host, 14),
                Ui.dp(host, twoPane ? 32 : 20), Ui.dp(host, 8));
        bar.setBackgroundColor(Color.TRANSPARENT);

        LinearLayout titles = Ui.column(host);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        titles.addView(Ui.serif(host, "创作统计", 24, p.onSurface, 700));
        TextView sub = Ui.text(host, "每一字都算数", 12, p.onSurfaceVariant, 500);
        LinearLayout.LayoutParams slp = Ui.wrapWrap();
        slp.topMargin = Ui.dp(host, 2);
        titles.addView(sub, slp);
        bar.addView(titles, tlp);

        TextView chip = Widgets.chip(host, "近 7 天", p.primaryContainer, p.onPrimaryContainer);
        chip.setPadding(Ui.dp(host, 13), Ui.dp(host, 7), Ui.dp(host, 13), Ui.dp(host, 7));
        bar.addView(chip);
        return bar;
    }

    private View buildGoalCard() {
        int today = store.getDailyWords(LocalDate.now());
        int goal = Math.max(1, store.getDailyGoal());
        float progress = Math.min(1f, (float) today / goal);
        int percent = Math.round(progress * 100f);

        LinearLayout card = Ui.column(host);
        card.setBackground(Ui.gradientStroke(p.primaryContainer,
                Theme.blend(p.primaryContainer, p.background, p.dark ? 0.22f : 0.30f),
                Theme.alpha(p.onPrimaryContainer, 0.12f), Ui.dp(host, 1), Ui.dp(host, 28)));
        card.setPadding(Ui.dp(host, 20), Ui.dp(host, 20), Ui.dp(host, 20), Ui.dp(host, 20));
        card.setElevation(Ui.dp(host, 2.5f));
        card.setClipToOutline(true);
        LinearLayout row = Ui.row(host);
        row.setGravity(Gravity.CENTER_VERTICAL);

        RingProgressView ring = new RingProgressView(host);
        ring.setColors(Theme.alpha(p.onPrimaryContainer, 0.16f), p.primary,
                p.onPrimaryContainer, Theme.alpha(p.onPrimaryContainer, 0.72f));
        ring.setDataAnimated(progress, percent, "今日目标", 160L);
        int ringSize = twoPane ? 126 : 112;
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(Ui.dp(host, ringSize), Ui.dp(host, ringSize));
        rlp.setMarginEnd(Ui.dp(host, twoPane ? 18 : 14));
        row.addView(ring, rlp);

        LinearLayout info = Ui.column(host);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        row.addView(info, ilp);

        info.addView(Ui.text(host, "今日写作目标", 12,
                Theme.alpha(p.onPrimaryContainer, 0.78f), 600));

        LinearLayout valueRow = Ui.row(host);
        valueRow.setGravity(Gravity.BOTTOM);
        LinearLayout.LayoutParams vrlp = Ui.wrapWrap();
        vrlp.topMargin = Ui.dp(host, 4);
        CountUpTextView big = new CountUpTextView(host);
        Ui.setFont(big, "sans-serif", 700, twoPane ? 31 : 28, p.onPrimaryContainer);
        big.setCount(today);
        TextView unit = Ui.text(host, " 字", 12,
                Theme.alpha(p.onPrimaryContainer, 0.74f), 600);
        LinearLayout.LayoutParams ulp = Ui.wrapWrap();
        ulp.bottomMargin = Ui.dp(host, 4);
        valueRow.addView(big, Ui.wrapWrap());
        valueRow.addView(unit, ulp);
        info.addView(valueRow, vrlp);

        String message;
        if (twoPane) {
            message = today >= goal
                    ? "目标 " + Ui.formatNumber(goal) + " 字 · 已达成，太棒了！"
                    : "目标 " + Ui.formatNumber(goal) + " 字 · 还差 "
                            + Ui.formatNumber(goal - today) + " 字";
        } else {
            // Keep the two figures on separate lines on phones so a lone "字"
            // never wraps onto a third line next to the ring.
            message = today >= goal
                    ? "目标 " + Ui.formatNumber(goal) + " 字\n今日目标已达成"
                    : "目标 " + Ui.formatNumber(goal) + " 字\n还差 "
                            + Ui.formatNumber(goal - today) + " 字";
        }
        TextView msg = Ui.text(host, message, 12,
                Theme.alpha(p.onPrimaryContainer, 0.80f), 500);
        msg.setLineSpacing(0, 1.15f);
        LinearLayout.LayoutParams mlp = Ui.matchWrap();
        mlp.topMargin = Ui.dp(host, 2);
        info.addView(msg, mlp);

        TextView adjust = Ui.text(host, "调整目标", 12, p.onPrimaryContainer, 700);
        adjust.setSingleLine(true);
        adjust.setPadding(Ui.dp(host, 10), 0, Ui.dp(host, 10), 0);
        adjust.setGravity(Gravity.CENTER);
        adjust.setMinimumHeight(Ui.dp(host, 40));
        adjust.setBackground(Ui.selectable(Theme.alpha(p.onPrimaryContainer, 0.10f),
                Ui.dp(host, Ui.RADIUS_BUTTON), Theme.alpha(p.onPrimaryContainer, 0.16f)));
        adjust.setClickable(true);
        Motion.pressScale(adjust, 0.96f);
        adjust.setOnClickListener(v -> host.showTab(MainActivity.TAB_SETTINGS));

        if (twoPane) {
            LinearLayout chipRow = Ui.row(host);
            LinearLayout.LayoutParams crlp = Ui.wrapWrap();
            crlp.topMargin = Ui.dp(host, 10);
            TextView doneChip = Widgets.chip(host, "已完成 " + percent + "%",
                    Theme.alpha(p.onPrimaryContainer, 0.12f), p.onPrimaryContainer);
            chipRow.addView(doneChip);
            LinearLayout.LayoutParams alrp = Ui.wrapWrap();
            alrp.setMarginStart(Ui.dp(host, 6));
            chipRow.addView(adjust, alrp);
            info.addView(chipRow, crlp);
        } else if (Ui.screenWidthDp(host) >= 370) {
            LinearLayout chipRow = Ui.row(host);
            LinearLayout.LayoutParams crlp = Ui.wrapWrap();
            crlp.topMargin = Ui.dp(host, 10);
            TextView doneChip = Widgets.chip(host, "已完成 " + percent + "%",
                    Theme.alpha(p.onPrimaryContainer, 0.12f), p.onPrimaryContainer);
            chipRow.addView(doneChip);
            LinearLayout.LayoutParams alrp = Ui.wrapWrap();
            alrp.setMarginStart(Ui.dp(host, 8));
            chipRow.addView(adjust, alrp);
            info.addView(chipRow, crlp);
        } else {
            TextView doneChip = Widgets.chip(host, "已完成 " + percent + "%",
                    Theme.alpha(p.onPrimaryContainer, 0.12f), p.onPrimaryContainer);
            LinearLayout.LayoutParams dclp = Ui.wrapWrap();
            dclp.topMargin = Ui.dp(host, 10);
            info.addView(doneChip, dclp);
            LinearLayout.LayoutParams alrp = Ui.wrapWrap();
            alrp.topMargin = Ui.dp(host, 6);
            info.addView(adjust, alrp);
        }

        card.addView(row, Ui.matchWrap());
        return card;
    }

    private View buildStatsRow() {
        LinearLayout row = Ui.row(host);
        row.setGravity(Gravity.TOP);

        int totalWords = store.getTotalWords();
        int totalChapters = store.getTotalChapters();
        int streak = store.getStreak();

        LinearLayout c1 = miniStat(R.drawable.ic_menu_book, p.primaryContainer, p.onPrimaryContainer,
                "总字数", totalWords, "字");
        LinearLayout c2 = miniStat(R.drawable.ic_description, p.tertiaryContainer, p.onTertiaryContainer,
                "章节总数", totalChapters, "章");
        LinearLayout c3 = miniStat(R.drawable.ic_flame, p.secondaryContainer, p.secondary,
                "连续创作", streak, "天");

        LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        l2.setMarginStart(Ui.dp(host, 10));
        LinearLayout.LayoutParams l3 = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        l3.setMarginStart(Ui.dp(host, 10));
        row.addView(c1, l1);
        row.addView(c2, l2);
        row.addView(c3, l3);
        return row;
    }

    private LinearLayout miniStat(int iconRes, int iconBg, int iconTint,
                                  String label, int value, String unit) {
        // At 320dp the three-up row is very tight: stack the unit under the
        // number so long values like "2,211 字" never wrap or clip.
        boolean compact = Ui.screenWidthDp(host) < 360;
        LinearLayout card = Ui.column(host);
        card.setBackground(Ui.cardFillStroke(p,
                Theme.alpha(p.outlineVariant, 0.46f), Ui.dp(host, 1), Ui.dp(host, 20)));
        card.setElevation(Ui.dp(host, 1.5f));
        card.setPadding(Ui.dp(host, compact ? 10 : 13), Ui.dp(host, 13),
                Ui.dp(host, compact ? 10 : 13), Ui.dp(host, 13));
        card.setClipToOutline(true);

        FrameLayout circle = new FrameLayout(host);
        circle.setBackground(Ui.gradient(Theme.blend(iconBg,
                p.dark ? p.surfaceLow : android.graphics.Color.WHITE, p.dark ? 0.16f : 0.18f),
                iconBg, Ui.dp(host, 999)));
        circle.addView(Widgets.icon(host, iconRes, iconTint, 16),
                new FrameLayout.LayoutParams(Ui.dp(host, 16), Ui.dp(host, 16), Gravity.CENTER));
        card.addView(circle, new LinearLayout.LayoutParams(Ui.dp(host, 30), Ui.dp(host, 30)));

        TextView labelView = Ui.text(host, label, 11, p.onSurfaceVariant, 600);
        LinearLayout.LayoutParams llp = Ui.wrapWrap();
        llp.topMargin = Ui.dp(host, 9);
        card.addView(labelView, llp);

        CountUpTextView valueView = new CountUpTextView(host);
        Ui.setFont(valueView, "sans-serif", 700, compact ? 18 : 19, p.onSurface);
        valueView.setCount(value);

        if (compact) {
            LinearLayout.LayoutParams vlp = Ui.wrapWrap();
            vlp.topMargin = Ui.dp(host, 2);
            card.addView(valueView, vlp);
            TextView unitView = Ui.text(host, unit, 11, p.onSurfaceVariant, 600);
            LinearLayout.LayoutParams ulp = Ui.wrapWrap();
            ulp.topMargin = Ui.dp(host, 1);
            card.addView(unitView, ulp);
        } else {
            LinearLayout valueRow = Ui.row(host);
            valueRow.setGravity(Gravity.BOTTOM);
            LinearLayout.LayoutParams vrlp = Ui.wrapWrap();
            vrlp.topMargin = Ui.dp(host, 3);
            TextView unitView = Ui.text(host, " " + unit, 11, p.onSurfaceVariant, 600);
            LinearLayout.LayoutParams ulp = Ui.wrapWrap();
            ulp.bottomMargin = Ui.dp(host, 3);
            valueRow.addView(valueView, Ui.wrapWrap());
            valueRow.addView(unitView, ulp);
            card.addView(valueRow, vrlp);
        }
        return card;
    }

    private View buildChartCard() {
        LinearLayout card = Widgets.card(host, p);
        card.setPadding(Ui.dp(host, 18), Ui.dp(host, 17), Ui.dp(host, 18), Ui.dp(host, 15));

        LinearLayout header = Ui.row(host);
        header.addView(Ui.serif(host, "本周创作趋势", 18, p.onSurface, 700),
                Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        header.addView(Widgets.chip(host, "共 " + Ui.formatNumber(store.weekTotal()) + " 字",
                p.primaryContainer, p.onPrimaryContainer));
        card.addView(header, Ui.matchWrap());

        TextView sub = Ui.text(host, "最近 7 天的每日字数", 12, p.onSurfaceVariant, 500);
        LinearLayout.LayoutParams slp = Ui.wrapWrap();
        slp.topMargin = Ui.dp(host, 3);
        card.addView(sub, slp);

        int[] week = store.last7Days();
        float[] values = new float[7];
        String[] labels = new String[7];
        LocalDate today = LocalDate.now();
        for (int i = 0; i < 7; i++) {
            values[i] = week[i];
            labels[i] = i == 6 ? "今天" : Ui.weekdayShort(today.minusDays(6 - i));
        }

        BarChartView chart = new BarChartView(host);
        chart.setDataAnimated(values, labels, 6, p.primaryContainer, p.primary,
                p.outlineVariant, p.onSurface, p.onSurfaceVariant, 240L);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(host, 190));
        clp.topMargin = Ui.dp(host, 10);
        card.addView(chart, clp);
        return card;
    }

    private View buildBooksCard() {
        LinearLayout card = Widgets.card(host, p);
        card.setPadding(Ui.dp(host, 18), Ui.dp(host, 17), Ui.dp(host, 18), Ui.dp(host, 16));

        LinearLayout header = Ui.row(host);
        header.addView(Ui.serif(host, "作品进度", 18, p.onSurface, 700),
                Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        header.addView(Widgets.chip(host, store.getBooks().size() + " 部",
                p.surfaceHigh, p.onSurfaceVariant));
        card.addView(header, Ui.matchWrap());

        List<Book> books = store.getBooksSorted();
        if (books.isEmpty()) {
            TextView empty = Ui.text(host, "还没有作品，去书架开始第一本吧。",
                    13, p.onSurfaceVariant, 500);
            LinearLayout.LayoutParams elp = Ui.wrapWrap();
            elp.topMargin = Ui.dp(host, 12);
            card.addView(empty, elp);
            LinearLayout go = Widgets.buttonTonal(host, p, "去书架", R.drawable.ic_menu_book);
            go.setOnClickListener(v -> host.showTab(MainActivity.TAB_HOME));
            LinearLayout.LayoutParams glp = Ui.wrapWrap();
            glp.topMargin = Ui.dp(host, 12);
            card.addView(go, glp);
            return card;
        }

        int maxWords = 1;
        for (Book b : books) maxWords = Math.max(maxWords, b.wordCount());

        int limit = Math.min(books.size(), 5);
        for (int i = 0; i < limit; i++) {
            Book b = books.get(i);
            LinearLayout row = Ui.row(host);
            row.setPadding(Ui.dp(host, 8), Ui.dp(host, 8), Ui.dp(host, 8), Ui.dp(host, 8));
            row.setBackground(Ui.selectable(Color.TRANSPARENT, Ui.dp(host, 16), p.ripple));
            row.setClickable(true);
            row.setFocusable(true);

            CoverView cover = new CoverView(host);
            cover.setCornerRadiusDp(6);
            cover.setBook(b.displayTitle(), b.genre, b.coverStyle);
            cover.setTag(R.id.mojian_cover_book_id, b.id);
            row.setOnClickListener(v -> host.openBook(b.id, cover));
            LinearLayout.LayoutParams cvlp = new LinearLayout.LayoutParams(
                    Ui.dp(host, 32), Ui.dp(host, 44));
            cvlp.setMarginEnd(Ui.dp(host, 11));
            row.addView(cover, cvlp);

            LinearLayout info = Ui.column(host);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            row.addView(info, ilp);

            LinearLayout top = Ui.row(host);
            TextView title = Ui.serif(host, b.displayTitle(), 14, p.onSurface, 600);
            title.setSingleLine(true);
            title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            top.addView(title, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView words = Ui.text(host, Ui.formatNumber(b.wordCount()) + " 字", 12,
                    p.primary, 700);
            LinearLayout.LayoutParams wlp = Ui.wrapWrap();
            wlp.setMarginStart(Ui.dp(host, 8));
            top.addView(words, wlp);
            info.addView(top, Ui.matchWrap());

            LinearProgressView bar = new LinearProgressView(host);
            bar.setColors(p.surfaceHighest, p.primary);
            bar.setProgressAnimated((float) b.wordCount() / maxWords, 320L + i * 70L);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(host, 6));
            blp.topMargin = Ui.dp(host, 6);
            info.addView(bar, blp);

            TextView meta = Ui.text(host, (b.genre == null || b.genre.isEmpty() ? "其他" : b.genre)
                    + " · " + b.chapters.size() + " 章 · 更新于 " + Ui.formatRelativeTime(b.updatedAt),
                    11, p.onSurfaceVariant, 500);
            LinearLayout.LayoutParams mlp = Ui.wrapWrap();
            mlp.topMargin = Ui.dp(host, 5);
            info.addView(meta, mlp);

            LinearLayout.LayoutParams rowLp = Ui.matchWrap();
            if (i > 0) rowLp.topMargin = Ui.dp(host, 4);
            card.addView(row, rowLp);
        }

        if (books.size() > limit) {
            LinearLayout more = Widgets.buttonText(host, p, "查看全部作品");
            more.setOnClickListener(v -> host.showTab(MainActivity.TAB_HOME));
            LinearLayout.LayoutParams mlp = Ui.wrapWrap();
            mlp.topMargin = Ui.dp(host, 6);
            card.addView(more, mlp);
        }
        return card;
    }

    private View buildHabitsCard() {
        LinearLayout card = Widgets.card(host, p);
        card.setPadding(Ui.dp(host, 18), Ui.dp(host, 17), Ui.dp(host, 18), Ui.dp(host, 18));
        card.addView(Ui.serif(host, "写作洞察", 18, p.onSurface, 700), Ui.matchWrap());

        int[] week = store.last7Days();
        int weekTotal = 0;
        int best = 0;
        int activeDays = 0;
        for (int v : week) {
            weekTotal += v;
            best = Math.max(best, v);
            if (v > 0) activeDays++;
        }
        int avg = Math.round(weekTotal / 7f);
        int streak = store.getStreak();

        LinearLayout row1 = Ui.row(host);
        row1.setGravity(Gravity.TOP);
        LinearLayout.LayoutParams r1lp = Ui.matchWrap();
        r1lp.topMargin = Ui.dp(host, 12);
        LinearLayout m1 = insight("近 7 天日均", avg, " 字");
        LinearLayout m2 = insight("本周最高", best, " 字");
        LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        l2.setMarginStart(Ui.dp(host, 10));
        row1.addView(m1, l1);
        row1.addView(m2, l2);
        card.addView(row1, r1lp);

        LinearLayout row2 = Ui.row(host);
        row2.setGravity(Gravity.TOP);
        LinearLayout.LayoutParams r2lp = Ui.matchWrap();
        r2lp.topMargin = Ui.dp(host, 10);
        LinearLayout m3 = insight("本周创作天数", activeDays, " 天");
        LinearLayout m4 = insight("当前连续创作", streak, " 天");
        LinearLayout.LayoutParams l3 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        LinearLayout.LayoutParams l4 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        l4.setMarginStart(Ui.dp(host, 10));
        row2.addView(m3, l3);
        row2.addView(m4, l4);
        card.addView(row2, r2lp);

        LinearLayout row3 = Ui.row(host);
        row3.setGravity(Gravity.TOP);
        LinearLayout.LayoutParams r3lp = Ui.matchWrap();
        r3lp.topMargin = Ui.dp(host, 10);
        LinearLayout m5 = insight("累计创作天数", store.getWritingDays(), " 天");
        LinearLayout m6 = insight("创作日均", store.getAveragePerWritingDay(), " 字");
        LinearLayout.LayoutParams l5 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        LinearLayout.LayoutParams l6 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        l6.setMarginStart(Ui.dp(host, 10));
        row3.addView(m5, l5);
        row3.addView(m6, l6);
        card.addView(row3, r3lp);
        return card;
    }

    private LinearLayout insight(String label, int value, String unit) {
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
}
