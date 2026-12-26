package com.mojian.writer.ui;

import android.app.Dialog;
import android.graphics.Color;
import android.content.res.ColorStateList;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import com.mojian.writer.MainActivity;
import com.mojian.writer.R;
import com.mojian.writer.data.Store;
import com.mojian.writer.data.ai.AiPresets;
import com.mojian.writer.model.AiProfile;
import com.mojian.writer.model.ProofreadIssue;

import java.util.List;

/**
 * Bottom sheet for AI proofreading, closely following the reference layout:
 * close / title / refresh header, 错别字 & 病句 tabs with counts, the
 * "修改建议仅供参考，请仔细核对并人工修改" notice, accordion suggestion cards
 * with 忽略 / 修改 actions, and model quick-switching.
 */
public class ProofreadPanel {
    private final EditorScreen editor;
    private final MainActivity host;
    private final Store store;
    private final Theme.Palette p;

    private Dialog dialog;
    private LinearLayout root;
    private LinearLayout tabsRow;
    private LinearLayout metaColumn;
    private FrameLayout bodyBox;
    private ScrollView cardScroll;

    public ProofreadPanel(EditorScreen editor, MainActivity host, Store store, Theme.Palette p) {
        this.editor = editor;
        this.host = host;
        this.store = store;
        this.p = p;
    }

    public Dialog show() {
        root = Ui.column(host);
        int screenH = Ui.screenHeightPx(host);
        int height = Math.min(Ui.dp(host, 500), Math.round(screenH * 0.48f));
        height = Math.max(Ui.dp(host, 340), height);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, height);
        root.setLayoutParams(rlp);

        root.addView(buildHeader(), Ui.matchWrap());
        tabsRow = Ui.row(host);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(host, 44));
        root.addView(tabsRow, tlp);

        View divider = new View(host);
        divider.setBackgroundColor(Theme.alpha(p.outlineVariant, 0.55f));
        root.addView(divider, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1));

        metaColumn = Ui.column(host);
        root.addView(metaColumn, Ui.matchWrap());

        bodyBox = new FrameLayout(host);
        root.addView(bodyBox, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        renderTabs();
        renderMeta();
        renderBody(false);

        dialog = host.showSheet(root);
        dialog.setOnDismissListener(d -> {
            if (editor.proofPanel == this) editor.proofPanel = null;
            editor.onProofSheetDismissed();
        });
        return dialog;
    }

    public boolean isShowing() {
        return dialog != null && dialog.isShowing();
    }

    public void dismiss() {
        if (dialog != null && dialog.isShowing()) dialog.dismiss();
    }

    public void refresh() {
        refreshKeepingScroll(0);
    }

    public void refreshAfterSelection() {
        refreshKeepingScroll(1);
    }

    private void refreshKeepingScroll(int mode) {
        if (dialog == null || !dialog.isShowing() || bodyBox == null) return;
        int oldScrollY = cardScroll != null ? cardScroll.getScrollY() : 0;
        renderTabs();
        renderMeta();
        renderBody(false);
        if (cardScroll != null) {
            final ScrollView target = cardScroll;
            final int restoreY = oldScrollY;
            target.post(() -> {
                if (cardScroll != target) return;
                if (mode == 1) scrollToSelectedCard(target);
                else target.scrollTo(0, restoreY);
            });
        }
    }

    private void scrollToSelectedCard(ScrollView scroll) {
        View container = scroll.getChildAt(0);
        if (!(container instanceof ViewGroup)) return;
        ViewGroup group = (ViewGroup) container;
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            Object tag = child.getTag();
            if (Boolean.TRUE.equals(tag)) {
                int y = Math.max(0, child.getTop() - Ui.dp(host, 8));
                scroll.smoothScrollTo(0, y);
                return;
            }
        }
    }

    private LinearLayout buildHeader() {
        LinearLayout bar = Ui.row(host);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(Ui.dp(host, 8), Ui.dp(host, 2), Ui.dp(host, 8), 0);

        ImageView close = Widgets.iconButton(host, R.drawable.ic_close, p.onSurface,
                p.ripple, "关闭校对");
        close.setOnClickListener(v -> dismiss());
        bar.addView(close, new LinearLayout.LayoutParams(Ui.dp(host, 48), Ui.dp(host, 48)));

        TextView title = Ui.text(host, "校对", 19, p.onSurface, 700);
        title.setGravity(Gravity.CENTER);
        title.setContentDescription("AI 校对");
        bar.addView(title, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        FrameLayout rightBox = new FrameLayout(host);
        ImageView refresh = Widgets.iconButton(host, R.drawable.ic_refresh, p.onSurface,
                p.ripple, editor.proofRunning ? "重新校对（中断当前任务）" : "重新校对");
        refresh.setTooltipText("重新校对");
        refresh.setOnClickListener(v -> editor.proofStartRun(true));
        rightBox.addView(refresh, new FrameLayout.LayoutParams(
                Ui.dp(host, 48), Ui.dp(host, 48), Gravity.CENTER));
        bar.addView(rightBox, new LinearLayout.LayoutParams(Ui.dp(host, 48), Ui.dp(host, 48)));
        return bar;
    }

    private void renderTabs() {
        if (tabsRow == null) return;
        tabsRow.removeAllViews();
        tabsRow.setPadding(Ui.dp(host, 20), 0, Ui.dp(host, 16), 0);
        addTab(ProofreadIssue.TYPE_TYPO, "错别字", editor.proofCountForType(ProofreadIssue.TYPE_TYPO));
        addTab(ProofreadIssue.TYPE_GRAMMAR, "病句", editor.proofCountForType(ProofreadIssue.TYPE_GRAMMAR));
    }

    private void addTab(int type, String label, int count) {
        boolean selected = editor.proofActiveTab == type;
        LinearLayout outer = Ui.column(host);
        outer.setGravity(Gravity.CENTER_VERTICAL);
        outer.setPadding(0, 0, 0, 0);
        outer.setClickable(true);
        outer.setFocusable(true);
        outer.setContentDescription(label + (count > 0 ? "，共 " + count + " 处" : "")
                + (selected ? "，当前选中" : ""));

        LinearLayout inner = Ui.column(host);
        LinearLayout line = Ui.row(host);
        TextView labelView = Ui.text(host, label, 16, selected ? p.onSurface : p.onSurfaceVariant,
                selected ? 700 : 500);
        line.addView(labelView, Ui.wrapWrap());
        if (count > 0) {
            TextView countView = Ui.text(host, String.valueOf(count), 12.5f,
                    selected ? p.onSurfaceVariant : p.onSurfaceVariant, 500);
            LinearLayout.LayoutParams clp = Ui.wrapWrap();
            clp.leftMargin = Ui.dp(host, 5);
            line.addView(countView, clp);
        }
        inner.addView(line, Ui.wrapWrap());

        View indicator = new View(host);
        indicator.setBackground(selected ? Ui.rounded(p.primary, Ui.dp(host, 2))
                : new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(host, 2.5f));
        ilp.topMargin = Ui.dp(host, 5);
        inner.addView(indicator, ilp);

        outer.addView(inner, Ui.wrapWrap());
        outer.setOnClickListener(v -> editor.proofSwitchTab(type));
        LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT);
        olp.rightMargin = Ui.dp(host, 26);
        tabsRow.addView(outer, olp);
    }

    private void renderMeta() {
        if (metaColumn == null) return;
        metaColumn.removeAllViews();

        SpannableStringBuilder notice = new SpannableStringBuilder("修改建议仅供参考，请仔细核对并人工修改");
        int start = notice.toString().indexOf("仅供参考");
        if (start >= 0) {
            notice.setSpan(new ForegroundColorSpan(p.error), start, start + 4,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        TextView noticeView = Ui.text(host, notice, 12, p.onSurfaceVariant, 500);
        LinearLayout.LayoutParams nlp = Ui.matchWrap();
        nlp.leftMargin = Ui.dp(host, 18);
        nlp.rightMargin = Ui.dp(host, 18);
        nlp.topMargin = Ui.dp(host, 8);
        metaColumn.addView(noticeView, nlp);

        LinearLayout modelRow = Ui.row(host);
        modelRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams mrlp = Ui.matchWrap();
        mrlp.topMargin = Ui.dp(host, 4);
        mrlp.bottomMargin = Ui.dp(host, 4);
        metaColumn.addView(modelRow, mrlp);

        LinearLayout modelChip = Ui.row(host);
        modelChip.setPadding(Ui.dp(host, 8), Ui.dp(host, 2), Ui.dp(host, 10), Ui.dp(host, 2));
        modelChip.setBackground(Ui.selectable(p.primaryContainer, Ui.dp(host, 999), p.ripple));
        modelChip.setClickable(true);
        modelChip.setContentDescription("当前模型 " + editor.proofActiveModelLabel() + "，点击切换或管理模型");
        modelChip.addView(Widgets.icon(host, R.drawable.ic_ai, p.onPrimaryContainer, 14),
                Ui.wrapWrap());
        TextView modelLabel = Ui.text(host, editor.proofActiveModelLabel(), 11.5f, p.onPrimaryContainer, 600);
        modelLabel.setMaxWidth(Ui.dp(host, 230));
        modelLabel.setSingleLine(true);
        modelLabel.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams mllp = Ui.wrapWrap();
        mllp.leftMargin = Ui.dp(host, 4);
        modelChip.addView(modelLabel, mllp);
        modelChip.setOnClickListener(v -> showModelQuickSwitch());
        LinearLayout.LayoutParams mclp = Ui.wrapWrap();
        mclp.leftMargin = Ui.dp(host, 16);
        modelRow.addView(modelChip, mclp);

        modelRow.addView(Ui.spacer(host));
        TextView scopeLabel = Ui.text(host, editor.proofScopeLabel(), 11.5f, p.onSurfaceVariant, 500);
        LinearLayout.LayoutParams sclp = Ui.wrapWrap();
        sclp.setMarginEnd(Ui.dp(host, 18));
        modelRow.addView(scopeLabel, sclp);

        if (!editor.proofWarning.isEmpty() && !editor.proofRunning) {
            TextView warn = Ui.text(host, editor.proofWarning, 11.5f, p.error, 500);
            warn.setMaxLines(2);
            warn.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams wlp = Ui.matchWrap();
            wlp.leftMargin = Ui.dp(host, 18);
            wlp.rightMargin = Ui.dp(host, 18);
            wlp.bottomMargin = Ui.dp(host, 4);
            metaColumn.addView(warn, wlp);
        }
    }

    private void showModelQuickSwitch() {
        List<AiProfile> profiles = store.getAiProfiles();
        LinearLayout content = Ui.column(host);
        content.setPadding(Ui.dp(host, 20), Ui.dp(host, 4), Ui.dp(host, 20), Ui.dp(host, 16));
        content.addView(Ui.serif(host, "切换校对模型", 19, p.onSurface, 700), Ui.matchWrap());
        TextView sub = Ui.text(host, "切换后点击右上角刷新即可用新模型重新校对",
                12, p.onSurfaceVariant, 500);
        LinearLayout.LayoutParams slp = Ui.matchWrap();
        slp.topMargin = Ui.dp(host, 3);
        slp.bottomMargin = Ui.dp(host, 10);
        content.addView(sub, slp);

        Dialog sheet = host.showSheet(content);
        String activeId = store.getActiveAiProfileId();
        for (AiProfile profile : profiles) {
            boolean active = profile.id.equals(activeId);
            LinearLayout row = Ui.row(host);
            row.setPadding(Ui.dp(host, 14), Ui.dp(host, 11), Ui.dp(host, 14), Ui.dp(host, 11));
            row.setBackground(Ui.selectable(active ? p.primaryContainer : Color.TRANSPARENT,
                    Ui.dp(host, Ui.RADIUS_BUTTON), p.ripple));
            row.setClickable(true);
            LinearLayout texts = Ui.column(host);
            texts.addView(Ui.text(host, profile.displayName(), 15,
                    active ? p.onPrimaryContainer : p.onSurface, active ? 700 : 600), Ui.matchWrap());
            texts.addView(Ui.text(host, profile.protocolLabel() + " · " + profile.model,
                    12, p.onSurfaceVariant, 500), Ui.matchWrap());
            row.addView(texts, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            if (active) row.addView(Widgets.icon(host, R.drawable.ic_check, p.onPrimaryContainer, 20));
            row.setOnClickListener(v -> {
                sheet.dismiss();
                store.setActiveAiProfile(profile.id);
                refresh();
                host.snack("已切换模型为「" + profile.displayName() + "」");
            });
            LinearLayout.LayoutParams rlp = Ui.matchWrap();
            rlp.topMargin = Ui.dp(host, 3);
            content.addView(row, rlp);
        }

        LinearLayout manageBtn = Widgets.buttonOutlined(host, p, "管理 / 新增模型配置…", 0);
        LinearLayout.LayoutParams mblp = Ui.matchWrap();
        mblp.topMargin = Ui.dp(host, 12);
        content.addView(manageBtn, mblp);
        manageBtn.setOnClickListener(v -> {
            sheet.dismiss();
            editor.proofOpenModelSettings();
        });
    }

    // --------------------------------------------------------------- body states

    private void renderBody(boolean revealSelected) {
        if (bodyBox == null) return;
        bodyBox.removeAllViews();
        cardScroll = null;

        if (editor.proofRunning) {
            bodyBox.addView(buildLoadingView(), fillLp());
            return;
        }
        if (!store.isAiReady()) {
            bodyBox.addView(buildUnconfiguredView(), fillLp());
            return;
        }
        if (editor.proofError != null && editor.proofIssues.isEmpty()) {
            bodyBox.addView(buildErrorView(editor.proofError), fillLp());
            return;
        }
        if (editor.proofIssues.isEmpty()) {
            bodyBox.addView(buildAllCleanView(), fillLp());
            return;
        }
        bodyBox.addView(buildCardListView(), fillLp());
    }

    private View buildLoadingView() {
        ScrollView sv = plainScroll();
        LinearLayout box = centeredColumn(sv);
        ProgressBar pb = new ProgressBar(host);
        pb.setIndeterminate(true);
        pb.setIndeterminateTintList(ColorStateList.valueOf(p.primary));
        box.addView(pb, new LinearLayout.LayoutParams(Ui.dp(host, 34), Ui.dp(host, 34)));

        TextView main = Ui.text(host, "AI 正在仔细校对…", 16, p.onSurface, 700);
        LinearLayout.LayoutParams mlp = Ui.wrapWrap();
        mlp.topMargin = Ui.dp(host, 14);
        box.addView(main, mlp);

        TextView prog = Ui.text(host, editor.proofProgress.isEmpty()
                ? "正在连接模型并发送正文" : editor.proofProgress, 13, p.onSurfaceVariant, 500);
        LinearLayout.LayoutParams plp = Ui.wrapWrap();
        plp.topMargin = Ui.dp(host, 6);
        box.addView(prog, plp);

        LinearLayout cancelBtn = Widgets.buttonOutlined(host, p, "取消校对", 0);
        LinearLayout.LayoutParams cblp = Ui.wrapWrap();
        cblp.topMargin = Ui.dp(host, 16);
        box.addView(cancelBtn, cblp);
        cancelBtn.setOnClickListener(v -> editor.proofCancelRun());
        return sv;
    }

    private View buildUnconfiguredView() {
        ScrollView sv = plainScroll();
        LinearLayout box = centeredColumn(sv);
        box.addView(iconBubble(R.drawable.ic_ai, p.primaryContainer, p.onPrimaryContainer, 44), Ui.wrapWrap());

        TextView title = Ui.text(host, "接入大模型，开启 AI 校对", 16, p.onSurface, 700);
        LinearLayout.LayoutParams tlp = Ui.wrapWrap();
        tlp.topMargin = Ui.dp(host, 12);
        box.addView(title, tlp);

        TextView desc = Ui.text(host,
                "支持 OpenAI 兼容接口（DeepSeek、Kimi、通义千问等）、Claude、Gemini，以及本地 Ollama / LM Studio。",
                12.5f, p.onSurfaceVariant, 500);
        desc.setGravity(Gravity.CENTER);
        desc.setLineSpacing(0, 1.25f);
        desc.setPadding(Ui.dp(host, 18), 0, Ui.dp(host, 18), 0);
        LinearLayout.LayoutParams dlp = Ui.matchWrap();
        dlp.topMargin = Ui.dp(host, 8);
        box.addView(desc, dlp);

        LinearLayout buttons = Ui.row(host);
        buttons.setGravity(Gravity.CENTER);
        LinearLayout goBtn = Widgets.buttonFilled(host, p, "配置大模型", 0);
        buttons.addView(goBtn, Ui.wrapWrap());
        LinearLayout presetBtn = Widgets.buttonText(host, p, "选择模板");
        LinearLayout.LayoutParams pblp = Ui.wrapWrap();
        pblp.leftMargin = Ui.dp(host, 6);
        buttons.addView(presetBtn, pblp);
        LinearLayout.LayoutParams blp = Ui.wrapWrap();
        blp.topMargin = Ui.dp(host, 14);
        box.addView(buttons, blp);

        goBtn.setOnClickListener(v -> editor.proofOpenModelSettings());
        presetBtn.setOnClickListener(v -> showQuickPresetForSetup());
        return sv;
    }

    private void showQuickPresetForSetup() {
        String[] names = new String[AiPresets.PRESETS.size()];
        for (int i = 0; i < names.length; i++) names[i] = AiPresets.PRESETS.get(i).label;
        host.showActions("选择常用服务商模板", names, new int[names.length], -1, index -> {
            AiPresets.Preset preset = AiPresets.PRESETS.get(index);
            AiProfile profile = preset.createProfile("ai_" + System.currentTimeMillis());
            store.saveAiProfile(profile, true);
            editor.proofOpenModelSettings();
        });
    }

    private View buildErrorView(String message) {
        ScrollView sv = plainScroll();
        LinearLayout box = centeredColumn(sv);
        box.addView(iconBubble(R.drawable.ic_info, p.errorContainer, p.error, 42), Ui.wrapWrap());
        TextView title = Ui.text(host, "校对未完成", 15.5f, p.onSurface, 700);
        LinearLayout.LayoutParams tlp = Ui.wrapWrap();
        tlp.topMargin = Ui.dp(host, 10);
        box.addView(title, tlp);

        TextView err = Ui.text(host, message == null ? "未知错误" : message, 12.5f, p.error, 500);
        err.setGravity(Gravity.CENTER);
        err.setLineSpacing(0, 1.22f);
        err.setMaxLines(4);
        err.setTextIsSelectable(true);
        err.setPadding(Ui.dp(host, 20), 0, Ui.dp(host, 20), 0);
        LinearLayout.LayoutParams elp = Ui.matchWrap();
        elp.topMargin = Ui.dp(host, 6);
        box.addView(err, elp);

        LinearLayout row = Ui.row(host);
        row.setGravity(Gravity.CENTER);
        LinearLayout retry = Widgets.buttonFilled(host, p, "重试", 0);
        LinearLayout settings = Widgets.buttonOutlined(host, p, "模型设置", 0);
        row.addView(retry, Ui.wrapWrap());
        LinearLayout.LayoutParams slp = Ui.wrapWrap();
        slp.leftMargin = Ui.dp(host, 10);
        row.addView(settings, slp);
        LinearLayout.LayoutParams rlp = Ui.wrapWrap();
        rlp.topMargin = Ui.dp(host, 12);
        box.addView(row, rlp);
        retry.setOnClickListener(v -> editor.proofStartRun(true));
        settings.setOnClickListener(v -> editor.proofOpenModelSettings());
        return sv;
    }

    private View buildAllCleanView() {
        ScrollView sv = plainScroll();
        LinearLayout box = centeredColumn(sv);
        box.addView(iconBubble(R.drawable.ic_check, p.primaryContainer, p.primary, 44), Ui.wrapWrap());
        TextView title = Ui.text(host, "没有待处理的校对建议了", 16, p.onSurface, 700);
        LinearLayout.LayoutParams tlp = Ui.wrapWrap();
        tlp.topMargin = Ui.dp(host, 12);
        box.addView(title, tlp);
        TextView sub = Ui.text(host, "本章未发现错别字或病句，或建议均已处理完毕。修改正文后可点右上角重新校对。",
                12.5f, p.onSurfaceVariant, 500);
        sub.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams slp = Ui.wrapWrap();
        slp.topMargin = Ui.dp(host, 6);
        box.addView(sub, slp);
        return sv;
    }

    private View buildCardListView() {
        cardScroll = plainScroll();
        LinearLayout list = Ui.column(host);
        list.setPadding(Ui.dp(host, 14), Ui.dp(host, 4), Ui.dp(host, 14), Ui.dp(host, 14));
        cardScroll.addView(list, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        List<ProofreadIssue> items = editor.proofIssuesForTab(editor.proofActiveTab);
        if (items.isEmpty()) {
            int otherType = editor.proofActiveTab == ProofreadIssue.TYPE_TYPO
                    ? ProofreadIssue.TYPE_GRAMMAR : ProofreadIssue.TYPE_TYPO;
            int otherCount = editor.proofCountForType(otherType);
            LinearLayout emptyBox = Ui.column(host);
            emptyBox.setGravity(Gravity.CENTER);
            emptyBox.setPadding(0, Ui.dp(host, 20), 0, Ui.dp(host, 12));
            TextView tv = Ui.text(host, editor.proofActiveTab == ProofreadIssue.TYPE_TYPO
                    ? "没有发现错别字" : "没有发现病句", 14.5f, p.onSurface, 600);
            emptyBox.addView(tv, Ui.wrapWrap());
            if (otherCount > 0) {
                LinearLayout switchBtn = Widgets.buttonTonal(host, p,
                        "查看" + (otherType == ProofreadIssue.TYPE_TYPO ? "错别字" : "病句")
                                + "（" + otherCount + "）", 0);
                LinearLayout.LayoutParams sblp = Ui.wrapWrap();
                sblp.topMargin = Ui.dp(host, 12);
                emptyBox.addView(switchBtn, sblp);
                switchBtn.setOnClickListener(v -> editor.proofSwitchTab(otherType));
            } else if (!editor.proofIssues.isEmpty()) {
                // Only possible transiently; keep simple.
            }
            list.addView(emptyBox, Ui.matchWrap());
        }

        ProofreadIssue selected = editor.proofSelected;
        if (selected == null || !items.contains(selected)) {
            selected = items.isEmpty() ? null : items.get(0);
        }

        for (int i = 0; i < items.size(); i++) {
            ProofreadIssue issue = items.get(i);
            boolean expanded = issue == selected || items.size() == 1;
            LinearLayout card = expanded ? buildExpandedCard(issue) : buildCollapsedCard(issue);
            card.setTag(Boolean.valueOf(expanded));
            LinearLayout.LayoutParams clp = Ui.matchWrap();
            if (i > 0) clp.topMargin = Ui.dp(host, 10);
            list.addView(card, clp);
        }
        return cardScroll;
    }

    private LinearLayout cardContainer(boolean expanded) {
        LinearLayout card = Ui.column(host);
        int bg = p.dark ? p.surfaceHigh : p.surfaceLow;
        card.setBackground(Ui.selectable(bg, Ui.dp(host, 16), p.ripple));
        card.setPadding(Ui.dp(host, 16), Ui.dp(host, expanded ? 14 : 12),
                Ui.dp(host, 14), Ui.dp(host, expanded ? 12 : 12));
        card.setClickable(true);
        card.setClipToOutline(true);
        return card;
    }

    private LinearLayout buildExpandedCard(ProofreadIssue issue) {
        LinearLayout card = cardContainer(true);

        if (issue.tag != null && !issue.tag.trim().isEmpty()) {
            TextView chip = Widgets.chip(host, issue.tag.trim(), p.primaryContainer, p.onPrimaryContainer);
            LinearLayout.LayoutParams chlp = Ui.wrapWrap();
            chlp.bottomMargin = Ui.dp(host, 8);
            card.addView(chip, chlp);
        }

        TextView suggestion = Ui.text(host, issue.suggestion, 15.5f, p.onSurface, 500);
        suggestion.setLineSpacing(0, 1.28f);
        suggestion.setTextIsSelectable(false);
        card.addView(suggestion, Ui.matchWrap());

        if (issue.reason != null && !issue.reason.trim().isEmpty()) {
            TextView reason = Ui.text(host, "修改说明：" + issue.reason.trim(), 12f, p.onSurfaceVariant, 500);
            reason.setLineSpacing(0, 1.2f);
            LinearLayout.LayoutParams rlp = Ui.matchWrap();
            rlp.topMargin = Ui.dp(host, 8);
            card.addView(reason, rlp);
        }

        LinearLayout actions = Ui.row(host);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams alp = Ui.matchWrap();
        alp.topMargin = Ui.dp(host, 12);
        card.addView(actions, alp);

        LinearLayout ignoreBtn = actionButton(R.drawable.ic_eye_off, "忽略", p.onSurfaceVariant, false);
        LinearLayout applyBtn = actionButton(R.drawable.ic_apply, "修改", p.primary, true);
        actions.addView(ignoreBtn, Ui.lp(0, Ui.dp(host, 44), 1f));
        actions.addView(applyBtn, Ui.lp(0, Ui.dp(host, 44), 1f));

        ignoreBtn.setOnClickListener(v -> editor.proofIgnoreIssue(issue));
        applyBtn.setOnClickListener(v -> editor.proofApplyIssue(issue));
        card.setOnClickListener(v -> editor.proofSelectIssue(issue, true));
        return card;
    }

    private LinearLayout buildCollapsedCard(ProofreadIssue issue) {
        LinearLayout card = cardContainer(false);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);

        TextView preview = Ui.text(host,
                com.mojian.writer.domain.ProofreadMatcher.snippet(issue.suggestion, 26),
                14, p.onSurface, 500);
        preview.setSingleLine(true);
        preview.setEllipsize(android.text.TextUtils.TruncateAt.END);
        card.addView(preview, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        ImageView chevron = Widgets.icon(host, R.drawable.ic_chevron_down, p.onSurfaceVariant, 22);
        LinearLayout.LayoutParams clp = Ui.wrapWrap();
        clp.leftMargin = Ui.dp(host, 10);
        card.addView(chevron, clp);

        card.setContentDescription("展开建议：" + issue.original);
        card.setOnClickListener(v -> editor.proofSelectIssue(issue, true));
        return card;
    }

    private LinearLayout actionButton(int iconRes, String label, int color, boolean bold) {
        LinearLayout btn = Ui.row(host);
        btn.setGravity(Gravity.CENTER);
        btn.setBackground(Ui.selectable(Color.TRANSPARENT, Ui.dp(host, 12), p.ripple));
        btn.setClickable(true);
        btn.setFocusable(true);
        btn.addView(Widgets.icon(host, iconRes, color, 19), Ui.wrapWrap());
        TextView tv = Ui.text(host, label, 14.5f, color, bold ? 700 : 600);
        LinearLayout.LayoutParams tlp = Ui.wrapWrap();
        tlp.leftMargin = Ui.dp(host, 7);
        btn.addView(tv, tlp);
        btn.setContentDescription(label);
        return btn;
    }

    private FrameLayout iconBubble(int iconRes, int bg, int fg, int sizeDp) {
        FrameLayout box = new FrameLayout(host);
        box.setBackground(Ui.circle(bg));
        box.addView(Widgets.icon(host, iconRes, fg, Math.max(18, sizeDp - 18)),
                new FrameLayout.LayoutParams(Ui.dp(host, sizeDp - 18), Ui.dp(host, sizeDp - 18), Gravity.CENTER));
        return box;
    }

    private FrameLayout.LayoutParams fillLp() {
        return new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    }

    private ScrollView plainScroll() {
        ScrollView sv = new ScrollView(host);
        sv.setFillViewport(true);
        sv.setVerticalScrollBarEnabled(false);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        return sv;
    }

    private LinearLayout centeredColumn(ScrollView sv) {
        LinearLayout box = Ui.column(host);
        box.setGravity(Gravity.CENTER);
        box.setPadding(Ui.dp(host, 20), Ui.dp(host, 14), Ui.dp(host, 20), Ui.dp(host, 18));
        sv.addView(box, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return box;
    }
}
