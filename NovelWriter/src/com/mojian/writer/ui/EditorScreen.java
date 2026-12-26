package com.mojian.writer.ui;

import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.Editable;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextWatcher;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import com.mojian.writer.MainActivity;
import com.mojian.writer.R;
import com.mojian.writer.data.Store;
import com.mojian.writer.data.ai.AiException;
import com.mojian.writer.data.ai.AiHttpClient;
import com.mojian.writer.data.ai.AiProofreader;
import com.mojian.writer.domain.EditHistory;
import com.mojian.writer.domain.ProofreadMatcher;
import com.mojian.writer.domain.ManuscriptFormatter;
import com.mojian.writer.domain.TextSearch;
import com.mojian.writer.domain.WritingSession;
import com.mojian.writer.model.AiProfile;
import com.mojian.writer.model.Book;
import com.mojian.writer.model.Chapter;
import com.mojian.writer.model.ProofreadIssue;
import com.mojian.writer.model.SettingItem;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Full-screen distraction-free chapter editor with autosave and typography controls. */
public class EditorScreen {
    private final MainActivity host;
    private final Store store;
    private final Theme.Palette p;
    private final String bookId;
    private final String chapterId;
    private final Book book;
    private final Chapter chapter;
    private final boolean wide;
    private final boolean valid;

    private int fontSize;
    private float lineSpacing;
    private int paragraphSpacing;
    private int firstLineIndent;
    private int fontFamily;
    private int paperStyle;
    private boolean autoSave;
    private boolean focusMode;
    private boolean dirty;

    private int editorBg;
    private int editorText;
    private int editorMuted;
    private int editorHint;
    private int editorAccent;
    private int editorSurface;
    private int editorBar;
    private int editorOutline;

    private LinearLayout root;
    private LinearLayout sidebarWrapper;
    private LinearLayout sidebar;
    private LinearLayout mainColumn;
    private LinearLayout topBar;
    private LinearLayout bottomBar;
    private LinearLayout formatButton;
    private TextView formatLabel;
    private View bottomDivider;
    private LinearLayout bottomCluster;
    private LinearLayout goalRow;
    private TextView goalText;
    private TextView refButton;
    private LinearProgressView goalProgress;
    private FrameLayout editorArea;
    private ScrollView editorScroll;
    private LinearLayout editorContainer;
    private EditText bodyEdit;
    private TextView smallTitle;
    private TextView statusText;
    private String statusBase = "";
    private CountUpTextView wordCountText;
    private TextView readingTimeText;
    private CountUpTextView focusCount;
    private LinearLayout focusExit;
    private ImageView undoBtn;
    private ImageView redoBtn;
    private TextView sidebarCurrentTitle;
    private TextView sidebarCurrentWords;
    private TextView sidebarBookStats;

    private final List<ImageView> textIcons = new ArrayList<>();
    private final List<ImageView> accentIcons = new ArrayList<>();

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable saveRunnable = () -> saveNow(false);

    private boolean applyingTypographySpans;
    private boolean saveFailed;

    private EditHistory history;
    private boolean applyingHistory;
    private WritingSession writingSession;
    private boolean goalBarReady;
    private int chapterIndex;

    // AI proofreading session state (package-visible to ProofreadPanel).
    final List<ProofreadIssue> proofIssues = new ArrayList<>();
    boolean proofRunning;
    String proofProgress = "";
    String proofError;
    String proofWarning = "";
    int proofActiveTab = ProofreadIssue.TYPE_TYPO;
    ProofreadIssue proofSelected;
    ProofreadPanel proofPanel;

    private String proofModelLabel = "";
    private boolean proofScopeSelection;
    private int proofScopeChars;
    private boolean proofHasCompletedRun;
    private boolean tabManuallyPicked;
    private boolean proofConfigChanged;
    private List<ProofreadIssue> proofIssuesBeforeRun = new ArrayList<>();
    private boolean editorDetached;
    private ImageView proofIconBtn;
    private TextView proofBadge;
    private Dialog proofSettingsDialog;
    private AiHttpClient proofHttpClient;
    private int proofRunGeneration;
    private final ExecutorService proofExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "mojian-ai-proofread");
        t.setDaemon(true);
        return t;
    });
    private final Runnable proofReconcileRunnable = new Runnable() {
        @Override public void run() {
            reconcileProofAfterManualEdit();
        }
    };

    public EditorScreen(MainActivity host, String bookId, String chapterId) {
        this.host = host;
        this.store = host.store();
        this.p = host.palette();
        this.bookId = bookId;
        this.chapterId = chapterId;
        this.wide = Ui.twoPane(host);
        this.book = store.findBook(bookId);
        this.chapter = book == null ? null : book.findChapter(chapterId);
        this.valid = book != null && chapter != null;

        this.fontSize = store.getFontSize();
        this.lineSpacing = store.getLineSpacing();
        this.paragraphSpacing = store.getParagraphSpacing();
        this.firstLineIndent = store.getFirstLineIndent();
        this.fontFamily = store.getFontFamily();
        this.paperStyle = store.getPaperStyle();
        this.autoSave = store.isAutoSave();
        resolveEditorColors();

        if (valid) {
            chapterIndex = book.chapters.indexOf(chapter);
            history = new EditHistory(chapter.content, SystemClock.uptimeMillis());
            writingSession = new WritingSession(store, LocalDate.now(), chapter.wordCount());
            store.setLastOpened(bookId, chapterId);
        } else {
            history = new EditHistory("", 0);
            writingSession = null;
        }
    }

    public int getEditorBackground() {
        return valid ? editorBg : p.background;
    }

    public boolean getEditorLightBackground() {
        return valid && !Theme.isDarkColor(editorBg);
    }

    private void resolveEditorColors() {
        if (paperStyle == 3) {
            // 石墨纸张：始终是深色书写面，与系统深浅主题无关。
            editorBg = Color.parseColor("#1B1D1F");
            editorText = Color.parseColor("#E4E6E8");
            editorMuted = Color.parseColor("#A9AEB4");
            editorSurface = Color.parseColor("#232629");
            editorBar = Color.parseColor("#202326");
            editorOutline = Color.parseColor("#3D4145");
            editorAccent = Color.parseColor("#B9C2CC");
        } else if (paperStyle == 1) {
            if (p.dark) {
                editorBg = Color.parseColor("#1F1B15");
                editorText = Color.parseColor("#EDE4D3");
                editorMuted = Color.parseColor("#B7AC98");
                editorSurface = Color.parseColor("#28231B");
                editorBar = Color.parseColor("#241F18");
                editorOutline = Color.parseColor("#4A4134");
                editorAccent = Color.parseColor("#E4B58C");
            } else {
                editorBg = Color.parseColor("#F7F0DF");
                editorText = Color.parseColor("#352F27");
                editorMuted = Color.parseColor("#7A6F5F");
                editorSurface = Color.parseColor("#FFF9EC");
                editorBar = Color.parseColor("#EFE6D3");
                editorOutline = Color.parseColor("#D9CEBA");
                editorAccent = Color.parseColor("#8A5A35");
            }
        } else if (paperStyle == 2) {
            if (p.dark) {
                editorBg = Color.parseColor("#131C16");
                editorText = Color.parseColor("#DCE9DC");
                editorMuted = Color.parseColor("#A3B5A6");
                editorSurface = Color.parseColor("#1A261E");
                editorBar = Color.parseColor("#172119");
                editorOutline = Color.parseColor("#3A4A3E");
                editorAccent = Color.parseColor("#9BD5BC");
            } else {
                editorBg = Color.parseColor("#E9F2E7");
                editorText = Color.parseColor("#253429");
                editorMuted = Color.parseColor("#5F7063");
                editorSurface = Color.parseColor("#F2F8F0");
                editorBar = Color.parseColor("#DDE9DB");
                editorOutline = Color.parseColor("#C5D5C4");
                editorAccent = Color.parseColor("#3F6B4F");
            }
        } else {
            editorBg = p.background;
            editorText = p.onSurface;
            editorMuted = p.onSurfaceVariant;
            editorSurface = p.surfaceLow;
            editorBar = p.surfaceContainer;
            editorOutline = p.outlineVariant;
            editorAccent = p.primary;
        }
        editorHint = Theme.alpha(editorMuted, 0.62f);
    }

    private String editorFontFamily() {
        return Typography.fontFamily(fontFamily);
    }

    private int paragraphSpacingPx() {
        return Typography.paragraphExtraPx(host, paragraphSpacing);
    }

    private void applyTextFormatting() {
        if (bodyEdit == null) return;
        bodyEdit.setTextSize(TypedValue.COMPLEX_UNIT_SP, fontSize);
        bodyEdit.setTypeface(Ui.typeface(editorFontFamily(), 400));
        // Extra spacing is applied only at paragraph ends via LineHeightSpan,
        // never to every wrapped line via setLineSpacing's extra parameter.
        bodyEdit.setLineSpacing(0, lineSpacing);
        refreshBodyParagraphSpans();
        applyEditorPadding();
    }

    /** Rebuilds per-paragraph indent + paragraph-end spacing spans safely. */
    private void refreshBodyParagraphSpans() {
        if (bodyEdit == null || applyingTypographySpans) return;
        applyingTypographySpans = true;
        try {
            Editable text = bodyEdit.getText();
            if (text == null) return;
            for (Typography.FirstLineIndentSpan span
                    : text.getSpans(0, text.length(), Typography.FirstLineIndentSpan.class)) {
                text.removeSpan(span);
            }
            for (Typography.ParagraphSpacingSpan span
                    : text.getSpans(0, text.length(), Typography.ParagraphSpacingSpan.class)) {
                text.removeSpan(span);
            }

            int indentPx = firstLineIndent <= 0
                    ? 0 : Math.round(firstLineIndent * bodyEdit.getTextSize());
            int extraPx = paragraphSpacingPx();
            int length = text.length();
            int start = 0;
            while (start < length) {
                int nl = TextUtils.indexOf(text, '\n', start);
                int end = nl < 0 ? length : nl;
                if (end > start) {
                    if (indentPx > 0) {
                        text.setSpan(new Typography.FirstLineIndentSpan(indentPx), start, end,
                                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    }
                    boolean blankLineFollows = nl >= 0 && nl + 1 < length
                            && text.charAt(nl + 1) == '\n';
                    if (extraPx > 0 && !blankLineFollows) {
                        text.setSpan(new Typography.ParagraphSpacingSpan(extraPx), end - 1, end,
                                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    }
                }
                if (nl < 0) break;
                start = nl + 1;
            }
        } finally {
            applyingTypographySpans = false;
        }
    }

    public View build() {
        if (!valid) {
            FrameLayout error = new FrameLayout(host);
            error.setBackgroundColor(p.background);
            TextView tv = Ui.text(host, "章节不存在", 16, p.onSurfaceVariant, 500);
            tv.setGravity(Gravity.CENTER);
            error.addView(tv, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            return error;
        }

        if (wide) {
            root = Ui.row(host);
            root.setGravity(Gravity.TOP);
            root.setBackgroundColor(editorBg);
            root.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            sidebarWrapper = new LinearLayout(host);
            sidebarWrapper.setOrientation(LinearLayout.VERTICAL);
            sidebarWrapper.setBackgroundColor(editorSurface);
            LinearLayout.LayoutParams swlp = new LinearLayout.LayoutParams(
                    Ui.dp(host, 286), ViewGroup.LayoutParams.MATCH_PARENT);
            root.addView(sidebarWrapper, swlp);
            sidebar = buildSidebar();
            sidebarWrapper.addView(sidebar, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            mainColumn = Ui.column(host);
            mainColumn.setBackgroundColor(editorBg);
            mainColumn.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
            root.addView(mainColumn);
        } else {
            root = Ui.column(host);
            root.setBackgroundColor(editorBg);
            root.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            mainColumn = root;
        }

        topBar = buildTopBar();
        mainColumn.addView(topBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        editorArea = new FrameLayout(host);
        editorArea.setBackgroundColor(editorBg);
        mainColumn.addView(editorArea, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        editorScroll = new ScrollView(host);
        editorScroll.setFillViewport(true);
        editorScroll.setClipToPadding(false);
        editorScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        editorScroll.setBackgroundColor(editorBg);
        editorArea.addView(editorScroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        editorContainer = Ui.column(host);
        editorContainer.setBackgroundColor(editorBg);
        editorContainer.setPadding(0, Ui.dp(host, 8), 0, Ui.dp(host, 104));
        editorScroll.addView(editorContainer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Lightweight chapter marker; chapter name lives in the top bar
        // (tap to rename), so it is not repeated as a 26sp heading here.
        TextView marker = Ui.text(host, "第 " + Math.max(1, chapterIndex + 1) + " 章",
                11, editorAccent, 700);
        LinearLayout.LayoutParams mlp = Ui.matchWrap();
        mlp.bottomMargin = Ui.dp(host, 8);
        editorContainer.addView(marker, mlp);

        // Body editor.
        bodyEdit = new EditText(host);
        bodyEdit.setBackground(null);
        bodyEdit.setPadding(0, 0, 0, 0);
        bodyEdit.setHint("从这里开始，写下你的故事…");
        bodyEdit.setHintTextColor(editorHint);
        bodyEdit.setTextColor(editorText);
        bodyEdit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        bodyEdit.setTypeface(Ui.typeface(editorFontFamily(), 400));
        bodyEdit.setTextSize(TypedValue.COMPLEX_UNIT_SP, fontSize);
        bodyEdit.setLineSpacing(0, lineSpacing);
        bodyEdit.setGravity(Gravity.TOP | Gravity.START);
        bodyEdit.setHorizontallyScrolling(false);
        bodyEdit.setVerticalScrollBarEnabled(false);
        bodyEdit.setOverScrollMode(View.OVER_SCROLL_NEVER);
        bodyEdit.setIncludeFontPadding(false);
        bodyEdit.setMinHeight(Ui.dp(host, 320));
        bodyEdit.setHighlightColor(Theme.alpha(editorAccent, 0.22f));
        String initialText = history.baseline();
        bodyEdit.setText(initialText);
        bodyEdit.setSelection(initialText.length());
        bodyEdit.addTextChangedListener(new SimpleWatcher() {
            @Override public void afterTextChanged(Editable s) {
                if (applyingTypographySpans) return;
                String text = s == null ? "" : s.toString();
                chapter.setContent(text);
                refreshBodyParagraphSpans();
                long now = SystemClock.uptimeMillis();
                if (!applyingHistory) {
                    history.onUserEdit(text, now);
                } else {
                    history.resetBaseline(text, now);
                }
                updateWordCounts();
                if (!applyingHistory) updateHistoryButtons();
                dirty = true;
                scheduleSave();
                if (!proofIssues.isEmpty()) {
                    handler.removeCallbacks(proofReconcileRunnable);
                    handler.postDelayed(proofReconcileRunnable, 350L);
                }
            }
        });
        editorContainer.addView(bodyEdit, Ui.matchWrap());
        applyTextFormatting();

        // Focus-mode floating controls.        // Focus-mode floating controls.
        focusExit = Ui.row(host);
        focusExit.setGravity(Gravity.CENTER);
        focusExit.setPadding(Ui.dp(host, 12), 0, Ui.dp(host, 14), 0);
        focusExit.setContentDescription("退出专注模式");
        focusExit.setTooltipText("退出专注模式");
        focusExit.setBackground(Ui.selectable(editorSurface, Ui.dp(host, Ui.RADIUS_BUTTON),
                Theme.alpha(editorText, 0.12f)));
        focusExit.setClipToOutline(true);
        focusExit.setClickable(true);
        focusExit.setFocusable(true);
        focusExit.setElevation(Ui.dp(host, 4));
        focusExit.setVisibility(View.GONE);
        focusExit.setOnClickListener(v -> setFocusMode(false));
        ImageView exitIcon = Widgets.icon(host, R.drawable.ic_fullscreen_exit, editorText, 16);
        LinearLayout.LayoutParams eil = new LinearLayout.LayoutParams(Ui.dp(host, 16), Ui.dp(host, 16));
        eil.setMarginEnd(Ui.dp(host, 5));
        focusExit.addView(exitIcon, eil);
        focusExit.addView(Ui.text(host, "退出专注", 13, editorText, 600));
        FrameLayout.LayoutParams felp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(host, 48), Gravity.BOTTOM | Gravity.END);
        felp.setMargins(0, 0, Ui.dp(host, 16), Ui.dp(host, 16));
        editorArea.addView(focusExit, felp);

        focusCount = new CountUpTextView(host);
        Ui.setFont(focusCount, "sans-serif", 600, 12, editorMuted);
        focusCount.setPadding(Ui.dp(host, 13), Ui.dp(host, 7), Ui.dp(host, 13), Ui.dp(host, 7));
        focusCount.setBackground(Ui.rounded(editorSurface, Ui.dp(host, 999)));
        focusCount.setVisibility(View.GONE);
        FrameLayout.LayoutParams fclp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.START);
        fclp.setMargins(Ui.dp(host, 20), 0, 0, Ui.dp(host, 18));
        editorArea.addView(focusCount, fclp);

        bottomCluster = Ui.column(host);
        mainColumn.addView(bottomCluster, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        goalRow = Ui.row(host);
        goalRow.setGravity(Gravity.CENTER_VERTICAL);
        goalRow.setPadding(Ui.dp(host, 16), 0, Ui.dp(host, 16), 0);
        goalRow.setBackgroundColor(editorBar);
        bottomCluster.addView(goalRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(host, 26)));

        goalText = Ui.text(host, "", 11, editorMuted, 600);
        goalText.setSingleLine(true);
        goalRow.addView(goalText, Ui.wrapWrap());

        goalProgress = new LinearProgressView(host);
        goalProgress.setColors(Theme.alpha(editorOutline, 0.85f), editorAccent);
        goalProgress.setProgress(0f);
        goalProgress.setContentDescription("今日写作目标进度");
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(0, Ui.dp(host, 3), 1f);
        glp.setMarginStart(Ui.dp(host, 10));
        goalRow.addView(goalProgress, glp);

        bottomDivider = new View(host);
        bottomDivider.setBackgroundColor(Theme.alpha(editorOutline, 0.7f));
        bottomCluster.addView(bottomDivider, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(host, 1))));

        bottomBar = buildBottomBar();
        bottomCluster.addView(bottomBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(host, 56)));

        applyEditorPadding();
        updateWordCounts();
        updateHistoryButtons();
        root.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) {}
            @Override public void onViewDetachedFromWindow(View v) {
                cleanupProofread();
            }
        });
        return root;
    }

    private LinearLayout buildTopBar() {
        LinearLayout bar = Ui.row(host);
        bar.setMinimumHeight(Ui.dp(host, 56));
        bar.setPadding(Ui.dp(host, 8), Ui.dp(host, 4), Ui.dp(host, 8), Ui.dp(host, 4));
        bar.setBackgroundColor(editorBg);

        ImageView back = Widgets.iconButton(host, R.drawable.ic_arrow_back, editorText,
                Theme.alpha(editorText, 0.10f), "返回");
        back.setOnClickListener(v -> handleBack());
        textIcons.add(back);
        bar.addView(back);

        LinearLayout titles = Ui.column(host);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.setMarginStart(Ui.dp(host, 4));
        smallTitle = Ui.text(host, chapter.displayTitle(), 15, editorText, 600);
        smallTitle.setSingleLine(true);
        smallTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        smallTitle.setContentDescription("章节标题：" + chapter.displayTitle() + "，点击重命名");
        smallTitle.setTooltipText("点击重命名章节");
        smallTitle.setOnClickListener(v -> renameChapter());
        statusBase = initialStatus();
        statusText = Ui.text(host, statusBase, 11, editorMuted, 500);
        statusText.setSingleLine(true);
        statusText.setEllipsize(android.text.TextUtils.TruncateAt.END);
        statusText.setTooltipText("保存状态（未保存时点击保存）");
        statusText.setOnClickListener(v -> {
            if (dirty || saveFailed || !autoSave) saveNow(true);
        });
        LinearLayout.LayoutParams slp = Ui.wrapWrap();
        slp.topMargin = Ui.dp(host, 1);
        titles.addView(smallTitle, Ui.matchWrap());
        titles.addView(statusText, slp);
        bar.addView(titles, tlp);

        if (!wide) {
            ImageView toc = Widgets.iconButton(host, R.drawable.ic_toc, editorText,
                    Theme.alpha(editorText, 0.10f), "章节目录");
            toc.setTooltipText("章节目录");
            toc.setOnClickListener(v -> showChapterSheet());
            textIcons.add(toc);
            bar.addView(toc);
        }
        bar.addView(buildProofreadTopButton());

        ImageView focus = Widgets.iconButton(host, R.drawable.ic_focus, editorText,
                Theme.alpha(editorText, 0.10f), "专注模式");
        focus.setTooltipText("进入专注模式");
        focus.setOnClickListener(v -> setFocusMode(true));
        textIcons.add(focus);
        bar.addView(focus);

        ImageView more = Widgets.iconButton(host, R.drawable.ic_more, editorText,
                Theme.alpha(editorText, 0.10f), "更多");
        more.setTooltipText("更多操作");
        more.setOnClickListener(v -> showEditorActions());
        textIcons.add(more);
        bar.addView(more);
        return bar;
    }

    private LinearLayout buildBottomBar() {
        LinearLayout bar = Ui.row(host);
        bar.setPadding(Ui.dp(host, 14), 0, Ui.dp(host, 4), 0);
        bar.setBackgroundColor(editorBar);

        LinearLayout infoCol = Ui.column(host);
        infoCol.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams iclp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        bar.addView(infoCol, iclp);

        wordCountText = new CountUpTextView(host);
        Ui.setFont(wordCountText, "sans-serif", 700, 12.5f, editorAccent);
        wordCountText.setNumberAffixes("本章 ", " 字");
        wordCountText.setSingleLine(true);
        wordCountText.setEllipsize(android.text.TextUtils.TruncateAt.END);
        infoCol.addView(wordCountText, Ui.matchWrap());

        readingTimeText = Ui.text(host, "", 11, editorMuted, 500);
        readingTimeText.setSingleLine(true);
        readingTimeText.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams rlp = Ui.wrapWrap();
        rlp.topMargin = Ui.dp(host, 1);
        infoCol.addView(readingTimeText, rlp);

        refButton = Ui.text(host, "@ 引用", 13, editorText, 600);
        refButton.setGravity(Gravity.CENTER);
        refButton.setSingleLine(true);
        refButton.setPadding(Ui.dp(host, 10), 0, Ui.dp(host, 10), 0);
        refButton.setBackground(Ui.selectable(editorSurface, Ui.dp(host, Ui.RADIUS_BUTTON),
                Theme.alpha(editorText, 0.10f)));
        refButton.setClickable(true);
        refButton.setFocusable(true);
        refButton.setContentDescription("@ 引用设定");
        refButton.setTooltipText("@ 引用人物、地点或世界观设定");
        refButton.setOnClickListener(v -> showSettingReferenceSheet());
        LinearLayout.LayoutParams reflp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(host, 48));
        reflp.setMarginStart(Ui.dp(host, 6));
        bar.addView(refButton, reflp);

        undoBtn = Widgets.iconButton(host, R.drawable.ic_undo, editorText,
                Theme.alpha(editorText, 0.10f), "撤销");
        undoBtn.setOnClickListener(v -> performUndo());
        textIcons.add(undoBtn);
        LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(Ui.dp(host, 48), Ui.dp(host, 48));
        bar.addView(undoBtn, ulp);

        redoBtn = Widgets.iconButton(host, R.drawable.ic_redo, editorText,
                Theme.alpha(editorText, 0.10f), "重做");
        redoBtn.setOnClickListener(v -> performRedo());
        textIcons.add(redoBtn);
        LinearLayout.LayoutParams rdp = new LinearLayout.LayoutParams(Ui.dp(host, 48), Ui.dp(host, 48));
        bar.addView(redoBtn, rdp);

        if (wide) {
            formatButton = Ui.row(host);
            formatButton.setGravity(Gravity.CENTER);
            formatButton.setMinimumHeight(Ui.dp(host, 40));
            formatButton.setPadding(Ui.dp(host, 12), 0, Ui.dp(host, 14), 0);
            formatButton.setBackground(Ui.selectable(editorSurface, Ui.dp(host, Ui.RADIUS_BUTTON),
                    Theme.alpha(editorText, 0.10f)));
            formatButton.setClickable(true);
            formatButton.setFocusable(true);
            ImageView fi = Widgets.icon(host, R.drawable.ic_text_format, editorAccent, 18);
            LinearLayout.LayoutParams filp = new LinearLayout.LayoutParams(Ui.dp(host, 18), Ui.dp(host, 18));
            filp.setMarginEnd(Ui.dp(host, 6));
            formatButton.addView(fi, filp);
            accentIcons.add(fi);
            formatLabel = Ui.text(host, "排版", 13, editorAccent, 600);
            formatButton.addView(formatLabel);
            formatButton.setOnClickListener(v -> showTypographySheet());
            LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(host, 48));
            flp.setMarginStart(Ui.dp(host, 4));
            bar.addView(formatButton, flp);
        } else {
            ImageView format = Widgets.iconButton(host, R.drawable.ic_text_format, editorAccent,
                    Theme.alpha(editorText, 0.10f), "排版");
            format.setOnClickListener(v -> showTypographySheet());
            accentIcons.add(format);
            bar.addView(format);
        }
        return bar;
    }

    private String initialStatus() {
        if (chapter == null) return "";
        if (chapter.updatedAt <= 0) return "新章节";
        return "已保存 " + Ui.formatClock(chapter.updatedAt);
    }

    private void applyEditorPadding() {
        if (editorContainer == null) return;
        int padH = computeEditorPaddingDp();
        editorContainer.setPadding(Ui.dp(host, padH), Ui.dp(host, 12),
                Ui.dp(host, padH), Ui.dp(host, focusMode ? 96 : 104));
    }

    private int computeEditorPaddingDp() {
        if (!wide) {
            // Keep ~17 Chinese characters per line where possible: respect SP
            // scaling but let side margins flex within 14–22dp on narrow phones.
            float screenW = Ui.screenWidthPx(host);
            float textSizePx = bodyEdit != null ? bodyEdit.getTextSize() : Ui.sp(host, fontSize);
            int padEachPx = Math.round((screenW - textSizePx * 17f) / 2f);
            int minPx = Ui.dp(host, 14);
            int maxPx = Ui.dp(host, 22);
            padEachPx = Math.max(minPx, Math.min(maxPx, padEachPx));
            return Math.max(14, Math.round(padEachPx
                    / host.getResources().getDisplayMetrics().density));
        }
        int area = Ui.screenWidthDp(host) - (focusMode ? 0 : 286);
        int target = 760;
        if (area <= target) return 28;
        return Math.max(28, (area - target) / 2 + 24);
    }

    private void updateWordCounts() {
        if (bodyEdit == null || chapter == null || writingSession == null) return;
        int count = chapter.wordCount();
        WritingSession.Update update = writingSession.update(count, LocalDate.now());
        int sessionDelta = update.sessionDelta;
        int currentToday = update.currentToday;
        int goal = update.goal;
        if (update.dayRolledOver) goalBarReady = false;

        int minutes = Math.max(1, (count + 299) / 300);
        if (wordCountText != null) wordCountText.setCount(count);
        if (count == 0) {
            if (readingTimeText != null) readingTimeText.setText("尚未开始");
            if (focusCount != null) {
                focusCount.setNumberAffixes("", " 字 · 尚未开始");
                focusCount.setCount(count);
            }
        } else {
            if (readingTimeText != null) readingTimeText.setText("约 " + minutes + " 分钟");
            if (focusCount != null) {
                String suffix = sessionDelta > 0
                        ? " 字 · 本次 +" + Ui.formatNumber(sessionDelta)
                        : " 字 · 约 " + minutes + " 分钟";
                focusCount.setNumberAffixes("", suffix);
                focusCount.setCount(count);
            }
        }
        if (sidebarCurrentWords != null) sidebarCurrentWords.setText(Ui.formatNumber(count) + " 字");
        if (sidebarBookStats != null) {
            sidebarBookStats.setText(book.chapters.size() + " 章 · "
                    + Ui.formatNumber(book.wordCount()) + " 字");
        }

        float progress = Math.min(1f, currentToday / (float) goal);
        if (goalProgress != null) {
            if (!goalBarReady) {
                goalBarReady = true;
                goalProgress.setProgressAnimated(progress, 90L);
            } else {
                goalProgress.setProgress(progress);
            }
            goalProgress.setContentDescription("今日已写 " + Ui.formatNumber(currentToday)
                    + " 字，目标 " + Ui.formatNumber(goal) + " 字");
        }
        if (goalText != null) {
            goalText.setText("今日 " + Ui.formatNumber(currentToday) + "/"
                    + Ui.formatNumber(goal) + " 字");
            goalText.setTextColor(currentToday >= goal ? editorAccent : editorMuted);
        }
        if (update.goalJustReached) {
            host.snack("今日目标已达成，继续保持！");
        }
    }

    private void setStatus(String base) {
        statusBase = base == null ? "" : base;
        if (statusText != null) {
            statusText.setText(statusBase);
            statusText.setContentDescription("保存状态：" + statusBase);
        }
    }

    private void updateHistoryButtons() {
        if (undoBtn != null) {
            boolean canUndo = history.canUndo();
            undoBtn.setEnabled(canUndo);
            undoBtn.setAlpha(canUndo ? 1f : 0.32f);
        }
        if (redoBtn != null) {
            boolean canRedo = history.canRedo();
            redoBtn.setEnabled(canRedo);
            redoBtn.setAlpha(canRedo ? 1f : 0.32f);
        }
    }

    private void performUndo() {
        if (bodyEdit == null || !history.canUndo()) return;
        String current = bodyEdit.getText().toString();
        String previous = history.undo(current, SystemClock.uptimeMillis());
        if (previous == null) return;
        applyingHistory = true;
        bodyEdit.setText(previous);
        bodyEdit.setSelection(previous.length());
        applyingHistory = false;
        updateHistoryButtons();
        reconcileProofAfterManualEdit();
    }

    private void performRedo() {
        if (bodyEdit == null || !history.canRedo()) return;
        String current = bodyEdit.getText().toString();
        String next = history.redo(current, SystemClock.uptimeMillis());
        if (next == null) return;
        applyingHistory = true;
        bodyEdit.setText(next);
        bodyEdit.setSelection(next.length());
        applyingHistory = false;
        updateHistoryButtons();
        reconcileProofAfterManualEdit();
    }

    private void scheduleSave() {
        handler.removeCallbacks(saveRunnable);
        saveFailed = false;
        if (statusText != null) statusText.setTextColor(editorMuted);
        setStatus(autoSave ? "保存中…" : "未保存 · 点击保存");
        if (autoSave) handler.postDelayed(saveRunnable, 800L);
    }

    public void saveNow() {
        saveNow(false);
    }

    private boolean saveNow(boolean manual) {
        handler.removeCallbacks(saveRunnable);
        if (!valid) return false;
        if (!dirty && !manual && !saveFailed) {
            store.setLastOpened(bookId, chapterId);
            return true;
        }
        saveFailed = false;
        if (statusText != null) statusText.setTextColor(editorMuted);
        setStatus("保存中…");
        if (bodyEdit != null) chapter.setContent(bodyEdit.getText().toString());
        long now = System.currentTimeMillis();
        chapter.updatedAt = now;
        book.updatedAt = now;
        boolean ok;
        try {
            boolean libraryOk = store.saveLibraryWithResult();
            boolean statsOk = store.saveStatsWithResult();
            store.setLastOpened(bookId, chapterId);
            ok = libraryOk && statsOk;
        } catch (RuntimeException e) {
            e.printStackTrace();
            ok = false;
        }
        if (ok) {
            dirty = false;
            if (statusText != null) statusText.setTextColor(editorMuted);
            setStatus("已保存 " + Ui.formatClock(now));
            if (manual) host.snack("已保存");
            return true;
        }
        saveFailed = true;
        dirty = true;
        if (statusText != null) statusText.setTextColor(p.error);
        setStatus("保存失败 · 点此重试");
        host.snack("保存失败，请检查存储空间后重试");
        return false;
    }

    public void handleBack() {
        if (!valid) {
            host.showTab(MainActivity.TAB_HOME);
            return;
        }
        if (focusMode) {
            setFocusMode(false);
            return;
        }
        if (!saveNow(false) && dirty) return;
        if (host.isEditorFromWorkbench()) {
            host.closeEditorToWorkbench();
        } else {
            host.openBook(bookId);
        }
    }

    private void setFocusMode(boolean enabled) {
        focusMode = enabled;
        boolean reduced = Motion.reduced(host, Motion.FEATURE_SCREEN_TRANSITIONS);
        if (enabled) {
            fadeBar(topBar, true, reduced);
            fadeBar(bottomCluster, true, reduced);
            fadeBar(sidebarWrapper, true, reduced);
            if (focusExit != null) {
                focusExit.setVisibility(View.VISIBLE);
                if (!reduced) {
                    focusExit.setAlpha(0f);
                    focusExit.animate().alpha(1f).setDuration(220L)
                            .setInterpolator(Motion.EMPHASIZED_DECELERATE).start();
                }
            }
            // Distraction-free focus mode hides the floating word-count pill
            // completely so it can never cover manuscript text.
            if (focusCount != null) focusCount.setVisibility(View.GONE);
            // On wide screens the sidebar still occupies its column while it
            // fades out; recentre the manuscript once the column is gone.
            if (sidebarWrapper != null && !reduced) {
                sidebarWrapper.postDelayed(this::applyEditorPadding, 190L);
            } else {
                applyEditorPadding();
            }
        } else {
            fadeBar(topBar, false, reduced);
            fadeBar(bottomCluster, false, reduced);
            fadeBar(sidebarWrapper, false, reduced);
            if (focusExit != null) {
                if (reduced) focusExit.setVisibility(View.GONE);
                else focusExit.animate().alpha(0f).setDuration(160L)
                        .withEndAction(() -> focusExit.setVisibility(View.GONE)).start();
            }
            if (focusCount != null) {
                if (reduced) focusCount.setVisibility(View.GONE);
                else focusCount.animate().alpha(0f).translationY(Ui.dp(host, 8)).setDuration(160L)
                        .withEndAction(() -> {
                            focusCount.setVisibility(View.GONE);
                            focusCount.setTranslationY(0f);
                        }).start();
            }
            applyEditorPadding();
        }
    }

    /** Fades a chrome bar out (then GONE) or back in, keeping layout stable. */
    private void fadeBar(View bar, boolean hide, boolean reduced) {
        if (bar == null) return;
        bar.animate().cancel();
        if (reduced) {
            bar.setVisibility(hide ? View.GONE : View.VISIBLE);
            bar.setAlpha(1f);
            return;
        }
        if (hide) {
            if (bar.getVisibility() != View.VISIBLE) return;
            bar.animate().alpha(0f).setDuration(180L)
                    .setInterpolator(Motion.EMPHASIZED_ACCELERATE)
                    .withEndAction(() -> {
                        bar.setVisibility(View.GONE);
                        bar.setAlpha(1f);
                    }).start();
        } else {
            bar.setVisibility(View.VISIBLE);
            bar.setAlpha(0f);
            bar.animate().alpha(1f).setDuration(220L)
                    .setInterpolator(Motion.EMPHASIZED_DECELERATE).start();
        }
    }

    private LinearLayout buildSidebar() {
        LinearLayout side = Ui.column(host);
        side.setBackgroundColor(editorSurface);
        side.setPadding(Ui.dp(host, 14), Ui.dp(host, 12), Ui.dp(host, 14), Ui.dp(host, 12));

        LinearLayout header = Ui.row(host);
        ImageView back = Widgets.iconButton(host, R.drawable.ic_arrow_back, editorText,
                Theme.alpha(editorText, 0.10f), "返回");
        back.setOnClickListener(v -> handleBack());
        header.addView(back);

        LinearLayout titles = Ui.column(host);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.setMarginStart(Ui.dp(host, 4));
        TextView bookTitle = Ui.serif(host, book.displayTitle(), 16, editorText, 700);
        bookTitle.setSingleLine(true);
        bookTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        TextView stats = Ui.text(host, book.chapters.size() + " 章 · "
                + Ui.formatNumber(book.wordCount()) + " 字", 11, editorMuted, 500);
        LinearLayout.LayoutParams slp = Ui.wrapWrap();
        slp.topMargin = Ui.dp(host, 2);
        titles.addView(bookTitle, Ui.matchWrap());
        titles.addView(stats, slp);
        sidebarBookStats = stats;
        header.addView(titles, tlp);
        side.addView(header, Ui.matchWrap());

        View divider = new View(host);
        divider.setBackgroundColor(Theme.alpha(editorOutline, 0.65f));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(host, 1)));
        dlp.topMargin = Ui.dp(host, 8);
        dlp.bottomMargin = Ui.dp(host, 10);
        side.addView(divider, dlp);

        ScrollView scroll = new ScrollView(host);
        scroll.setFillViewport(true);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout list = Ui.column(host);
        scroll.addView(list, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        side.addView(scroll, scrollLp);

        for (int i = 0; i < book.chapters.size(); i++) {
            Chapter c = book.chapters.get(i);
            boolean active = c.id.equals(chapter.id);
            LinearLayout row = Ui.row(host);
            row.setPadding(Ui.dp(host, 10), Ui.dp(host, 9), Ui.dp(host, 10), Ui.dp(host, 9));
            int bgColor = active ? Theme.blend(editorAccent, editorSurface, 0.80f) : Color.TRANSPARENT;
            row.setBackground(Ui.selectable(bgColor, Ui.dp(host, 14),
                    Theme.alpha(editorText, 0.10f)));
            row.setClickable(true);
            row.setFocusable(true);
            row.setOnClickListener(v -> switchChapter(c.id));

            TextView num = Ui.text(host, String.format(Locale.CHINA, "%02d", i + 1),
                    11, active ? editorAccent : editorMuted, 700);
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                    Ui.dp(host, 26), ViewGroup.LayoutParams.WRAP_CONTENT);
            row.addView(num, nlp);

            LinearLayout texts = Ui.column(host);
            LinearLayout.LayoutParams tlp2 = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            TextView title = Ui.serif(host, c.displayTitle(), 14, editorText, active ? 700 : 500);
            title.setSingleLine(true);
            title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            TextView words = Ui.text(host, Ui.formatNumber(c.wordCount()) + " 字", 11, editorMuted, 500);
            LinearLayout.LayoutParams wlp = Ui.wrapWrap();
            wlp.topMargin = Ui.dp(host, 2);
            texts.addView(title, Ui.matchWrap());
            texts.addView(words, wlp);
            row.addView(texts, tlp2);

            if (active) {
                sidebarCurrentTitle = title;
                sidebarCurrentWords = words;
            }
            LinearLayout.LayoutParams rlp = Ui.matchWrap();
            rlp.bottomMargin = Ui.dp(host, 5);
            list.addView(row, rlp);
        }

        LinearLayout add = Ui.row(host);
        add.setGravity(Gravity.CENTER);
        add.setMinimumHeight(Ui.dp(host, 48));
        add.setBackground(Ui.selectable(Theme.blend(editorAccent, editorSurface, 0.82f),
                Ui.dp(host, Ui.RADIUS_BUTTON), Theme.alpha(editorAccent, 0.18f)));
        add.setClickable(true);
        add.setFocusable(true);
        ImageView plus = Widgets.icon(host, R.drawable.ic_add, editorAccent, 18);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(Ui.dp(host, 18), Ui.dp(host, 18));
        plp.setMarginEnd(Ui.dp(host, 8));
        add.addView(plus, plp);
        add.addView(Ui.text(host, "新建章节", 14, editorAccent, 700));
        add.setOnClickListener(v -> createChapterAndOpen());
        LinearLayout.LayoutParams alp = Ui.matchWrap();
        alp.topMargin = Ui.dp(host, 8);
        side.addView(add, alp);
        return side;
    }

    private void switchChapter(String newChapterId) {
        if (!valid || newChapterId == null || newChapterId.equals(chapterId)) return;
        if (!saveNow(false) && dirty) {
            host.snack("请先处理保存失败，再切换章节");
            return;
        }
        host.openEditor(bookId, newChapterId);
    }

    private void createChapterAndOpen() {
        if (!valid) return;
        if (!saveNow(false) && dirty) {
            host.snack("请先处理保存失败，再新建章节");
            return;
        }
        Chapter created = store.createChapter(book);
        host.openEditor(book.id, created.id);
        host.snack("已创建新章节");
    }

    private void showChapterSheet() {
        LinearLayout content = Ui.column(host);
        content.setPadding(Ui.dp(host, 22), Ui.dp(host, 4), Ui.dp(host, 22), Ui.dp(host, 20));

        final Dialog[] holder = new Dialog[1];
        LinearLayout header = Ui.row(host);
        header.addView(Ui.serif(host, "章节目录", 22, p.onSurface, 700));
        TextView count = Widgets.chip(host, book.chapters.size() + " 章",
                p.surfaceHigh, p.onSurfaceVariant);
        LinearLayout.LayoutParams clp = Ui.wrapWrap();
        clp.setMarginStart(Ui.dp(host, 10));
        header.addView(count, clp);
        header.addView(Ui.spacer(host));
        ImageView closeToc = Widgets.iconButton(host, R.drawable.ic_close, p.onSurfaceVariant,
                p.ripple, "关闭章节目录");
        closeToc.setOnClickListener(v -> {
            if (holder[0] != null) holder[0].dismiss();
        });
        header.addView(closeToc, Ui.wrapWrap());
        content.addView(header, Ui.matchWrap());

        Widgets.MaxHeightScrollView scroll = new Widgets.MaxHeightScrollView(host);
        scroll.setVerticalScrollBarEnabled(false);
        int maxListHeight = Math.min(Ui.dp(host, 360), (int) (Ui.screenHeightPx(host) * 0.44f));
        scroll.setMaxHeight(maxListHeight);
        LinearLayout list = Ui.column(host);
        scroll.addView(list, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        scrollLp.topMargin = Ui.dp(host, 8);
        content.addView(scroll, scrollLp);
        for (int i = 0; i < book.chapters.size(); i++) {
            Chapter c = book.chapters.get(i);
            boolean active = c.id.equals(chapterId);
            LinearLayout row = Ui.row(host);
            row.setPadding(Ui.dp(host, 12), Ui.dp(host, 10), Ui.dp(host, 12), Ui.dp(host, 10));
            int bgColor = active ? p.primaryContainer : Color.TRANSPARENT;
            row.setBackground(Ui.selectable(bgColor, Ui.dp(host, 14), p.ripple));
            row.setClickable(true);
            row.setFocusable(true);
            row.setOnClickListener(v -> {
                if (holder[0] != null) holder[0].dismiss();
                switchChapter(c.id);
            });

            TextView num = Ui.text(host, String.format(Locale.CHINA, "%02d", i + 1), 11,
                    active ? p.onPrimaryContainer : p.onSurfaceVariant, 700);
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                    Ui.dp(host, 28), ViewGroup.LayoutParams.WRAP_CONTENT);
            row.addView(num, nlp);

            LinearLayout texts = Ui.column(host);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            TextView title = Ui.serif(host, c.displayTitle(), 15,
                    active ? p.onPrimaryContainer : p.onSurface, active ? 700 : 500);
            title.setSingleLine(true);
            title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            TextView words = Ui.text(host, Ui.formatNumber(c.wordCount()) + " 字", 11,
                    active ? Theme.alpha(p.onPrimaryContainer, 0.75f) : p.onSurfaceVariant, 500);
            LinearLayout.LayoutParams wlp = Ui.wrapWrap();
            wlp.topMargin = Ui.dp(host, 2);
            texts.addView(title, Ui.matchWrap());
            texts.addView(words, wlp);
            row.addView(texts, tlp);

            if (active) {
                ImageView check = Widgets.icon(host, R.drawable.ic_check, p.onPrimaryContainer, 18);
                row.addView(check);
            }
            LinearLayout.LayoutParams rlp = Ui.matchWrap();
            rlp.bottomMargin = Ui.dp(host, 5);
            list.addView(row, rlp);
        }

        LinearLayout add = Widgets.buttonTonal(host, p, "新建章节", R.drawable.ic_add);
        add.setOnClickListener(v -> {
            if (holder[0] != null) holder[0].dismiss();
            createChapterAndOpen();
        });
        LinearLayout.LayoutParams alp = Ui.matchWrap();
        alp.topMargin = Ui.dp(host, 14);
        content.addView(add, alp);

        holder[0] = host.showSheet(content);
    }

    // ------------------------------------------------------- @ Setting reference

    private void showSettingReferenceSheet() {
        LinearLayout content = Ui.column(host);
        content.setPadding(Ui.dp(host, 20), Ui.dp(host, 4), Ui.dp(host, 20), Ui.dp(host, 16));

        final Dialog[] holder = new Dialog[1];
        LinearLayout refHeader = Ui.row(host);
        refHeader.addView(Ui.serif(host, "插入设定引用", 20, p.onSurface, 700),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ImageView closeRef = Widgets.iconButton(host, R.drawable.ic_close, p.onSurfaceVariant,
                p.ripple, "关闭设定引用");
        closeRef.setOnClickListener(v -> {
            if (holder[0] != null) holder[0].dismiss();
        });
        refHeader.addView(closeRef, Ui.wrapWrap());
        content.addView(refHeader, Ui.matchWrap());
        TextView sub = Ui.text(host, "点选人物、地点或世界观条目，名称会插入到当前光标处。",
                12, p.onSurfaceVariant, 500);
        sub.setLineSpacing(0, 1.2f);
        LinearLayout.LayoutParams slp = Ui.matchWrap();
        slp.topMargin = Ui.dp(host, 4);
        content.addView(sub, slp);

        HorizontalScrollView chipScroll = new HorizontalScrollView(host);
        chipScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout chipRow = Ui.row(host);
        chipScroll.addView(chipRow, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams cslp = Ui.matchWrap();
        cslp.topMargin = Ui.dp(host, 12);
        content.addView(chipScroll, cslp);

        String[] filters = new String[SettingItem.CATEGORY_LABELS.length + 1];
        filters[0] = "全部";
        System.arraycopy(SettingItem.CATEGORY_LABELS, 0, filters, 1,
                SettingItem.CATEGORY_LABELS.length);
        final int[] filter = {-1};
        final TextView[] chipViews = new TextView[filters.length];

        Widgets.MaxHeightScrollView scroll = new Widgets.MaxHeightScrollView(host);
        int refMaxH = Math.min(Ui.dp(host, 280), (int) (Ui.screenHeightPx(host) * 0.36f));
        scroll.setMaxHeight(refMaxH);
        LinearLayout list = Ui.column(host);
        scroll.addView(list, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        scrollLp.topMargin = Ui.dp(host, 10);
        content.addView(scroll, scrollLp);
        final Runnable[] renderList = new Runnable[1];
        renderList[0] = () -> {
            List<SettingItem> items = new ArrayList<>();
            for (SettingItem item : book.settingItems) {
                if (filter[0] < 0 || item.category == filter[0]) items.add(item);
            }
            list.removeAllViews();
            if (items.isEmpty()) {
                String hint = book.settingItems.isEmpty()
                        ? "这本书还没有人物、地点或世界观设定，可稍后在作品「设定」页添加。"
                        : "该分类下还没有设定条目。";
                TextView empty = Ui.text(host, hint, 13, p.onSurfaceVariant, 500);
                empty.setGravity(Gravity.CENTER);
                empty.setPadding(Ui.dp(host, 12), Ui.dp(host, 20), Ui.dp(host, 12), Ui.dp(host, 20));
                list.addView(empty, Ui.matchWrap());
            } else {
                for (int i = 0; i < items.size(); i++) {
                    final SettingItem item = items.get(i);
                    LinearLayout row = Ui.row(host);
                    row.setPadding(Ui.dp(host, 10), Ui.dp(host, 8), Ui.dp(host, 10), Ui.dp(host, 8));
                    row.setMinimumHeight(Ui.dp(host, 56));
                    row.setBackground(Ui.selectable(i % 2 == 0 ? p.surfaceContainer : Color.TRANSPARENT,
                            Ui.dp(host, Ui.RADIUS_BUTTON), p.ripple));
                    row.setClickable(true);
                    row.setFocusable(true);
                    row.setContentDescription(item.displayName() + "，"
                            + SettingItem.categoryLabel(item.category) + "，点击插入名称");

                    FrameLayout badge = new FrameLayout(host);
                    badge.setBackground(Ui.rounded(Widgets.settingCategoryContainer(p, item.category),
                            Ui.dp(host, 10)));
                    badge.addView(Widgets.icon(host, Widgets.settingCategoryIcon(item.category),
                                    Widgets.settingCategoryOnContainer(p, item.category), 18),
                            new FrameLayout.LayoutParams(Ui.dp(host, 18), Ui.dp(host, 18), Gravity.CENTER));
                    LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                            Ui.dp(host, 36), Ui.dp(host, 36));
                    blp.setMarginEnd(Ui.dp(host, 10));
                    row.addView(badge, blp);

                    LinearLayout texts = Ui.column(host);
                    TextView name = Ui.text(host, item.displayName(), 14, p.onSurface, 600);
                    name.setSingleLine(true);
                    name.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    texts.addView(name, Ui.matchWrap());
                    String desc = item.description == null ? "" : item.description.trim();
                    if (!desc.isEmpty()) {
                        TextView d = Ui.text(host, desc, 11, p.onSurfaceVariant, 500);
                        d.setSingleLine(true);
                        d.setEllipsize(android.text.TextUtils.TruncateAt.END);
                        texts.addView(d, Ui.matchWrap());
                    } else {
                        TextView d = Ui.text(host, SettingItem.categoryLabel(item.category),
                                11, p.onSurfaceVariant, 500);
                        texts.addView(d, Ui.matchWrap());
                    }
                    row.addView(texts, new LinearLayout.LayoutParams(
                            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                    row.setOnClickListener(v -> {
                        if (holder[0] != null) holder[0].dismiss();
                        insertSettingName(item.displayName());
                    });
                    list.addView(row, Ui.matchWrap());
                }
            }

        };

        for (int i = 0; i < filters.length; i++) {
            final int cat = i == 0 ? -1 : i - 1;
            TextView chip = Ui.text(host, filters[i], 12, p.onSurfaceVariant, 600);
            chip.setSingleLine(true);
            chip.setGravity(Gravity.CENTER);
            chip.setMinimumHeight(Ui.dp(host, 40));
            chip.setPadding(Ui.dp(host, 12), 0, Ui.dp(host, 12), 0);
            LinearLayout.LayoutParams lp = Ui.wrapWrap();
            if (i > 0) lp.setMarginStart(Ui.dp(host, 6));
            chipRow.addView(chip, lp);
            chipViews[i] = chip;
            styleRefChip(chip, (filter[0] == cat));
            chip.setOnClickListener(v -> {
                filter[0] = cat;
                for (int k = 0; k < chipViews.length; k++) {
                    int c = k == 0 ? -1 : k;
                    styleRefChip(chipViews[k], filter[0] == c);
                }
                renderList[0].run();
            });
        }

        renderList[0].run();
        holder[0] = host.showSheet(content);
    }

    private void styleRefChip(TextView chip, boolean selected) {
        chip.setBackground(Ui.choiceBackground(host, p, selected, Ui.RADIUS_CHIP));
        chip.setTextColor(selected ? p.onPrimaryContainer : p.onSurfaceVariant);
        chip.setTypeface(Ui.typeface("sans-serif", selected ? 700 : 600));
        chip.setSelected(selected);
    }

    private void insertSettingName(String name) {
        if (bodyEdit == null || name == null || name.isEmpty()) return;
        bodyEdit.requestFocus();
        Editable editable = bodyEdit.getText();
        int start = bodyEdit.getSelectionStart();
        int end = bodyEdit.getSelectionEnd();
        if (start < 0) start = editable.length();
        if (end < 0) end = editable.length();
        int from = Math.min(start, end);
        int to = Math.max(start, end);
        editable.replace(from, to, name);
        int cursor = Math.min(from + name.length(), editable.length());
        bodyEdit.setSelection(cursor);
    }

    private void renameChapter() {
        host.showInput("重命名章节", "章节标题",
                chapter.title == null ? "" : chapter.title, "保存", value -> {
                    chapter.title = value;
                    String display = chapter.displayTitle();
                    if (smallTitle != null) {
                        smallTitle.setText(display);
                        smallTitle.setContentDescription("章节标题：" + display + "，点击重命名");
                    }
                    if (sidebarCurrentTitle != null) sidebarCurrentTitle.setText(display);
                    dirty = true;
                    saveNow(true);
                });
    }

    private void showEditorActions() {
        List<String> keys = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        List<Integer> iconList = new ArrayList<>();
        if (!autoSave) {
            keys.add("save"); labels.add("立即保存"); iconList.add(R.drawable.ic_save);
        }
        keys.add("rename"); labels.add("重命名章节"); iconList.add(R.drawable.ic_edit);
        keys.add("search"); labels.add("查找与替换"); iconList.add(R.drawable.ic_search);
        keys.add("proofread"); labels.add("AI 校对"); iconList.add(R.drawable.ic_proofread);
        keys.add("ai_settings"); labels.add("AI 模型设置"); iconList.add(R.drawable.ic_ai);
        keys.add("snapshot"); labels.add("保存版本快照"); iconList.add(R.drawable.ic_history);
        keys.add("preview"); labels.add("阅读预览"); iconList.add(R.drawable.ic_preview);
        keys.add("copy"); labels.add("复制本章正文"); iconList.add(R.drawable.ic_copy);
        keys.add("share"); labels.add("分享本章"); iconList.add(R.drawable.ic_export);
        keys.add("export"); labels.add("导出本章 TXT"); iconList.add(R.drawable.ic_save);
        keys.add("delete"); labels.add("删除本章"); iconList.add(R.drawable.ic_delete);

        String[] labelArr = labels.toArray(new String[0]);
        int[] iconArr = new int[iconList.size()];
        for (int i = 0; i < iconArr.length; i++) iconArr[i] = iconList.get(i);
        final List<String> actionKeys = keys;

        host.showActions(chapter.displayTitle(), labelArr, iconArr,
                labelArr.length - 1, index -> {
                    String key = actionKeys.get(index);
                    if ("save".equals(key)) {
                        saveNow(true);
                    } else if ("rename".equals(key)) {
                        renameChapter();
                    } else if ("search".equals(key)) {
                        showFindReplaceSheet();
                    } else if ("proofread".equals(key)) {
                        openProofreadSheet();
                    } else if ("ai_settings".equals(key)) {
                        showModelSettingsDialog(false);
                    } else if ("snapshot".equals(key)) {
                        saveVersionSnapshot();
                    } else if ("preview".equals(key)) {
                        showReadingPreview();
                    } else if ("copy".equals(key)) {
                        copyChapterText();
                    } else if ("share".equals(key)) {
                        shareChapterText();
                    } else if ("export".equals(key)) {
                        try {
                            saveNow(false);
                            String path = store.exportChapter(book, chapter);
                            host.snack("已导出：" + path);
                        } catch (Exception e) {
                            host.snack("导出失败：" + e.getMessage());
                        }
                    } else if ("delete".equals(key)) {
                        host.showConfirm("删除「" + chapter.displayTitle() + "」？",
                                "这一章的正文将被永久删除，无法恢复。", "删除", true, () -> {
                                    handler.removeCallbacks(saveRunnable);
                                    store.deleteChapter(book, chapter.id);
                                    if (host.isEditorFromWorkbench()) {
                                        host.closeEditorToWorkbench();
                                    } else {
                                        host.openBook(book.id);
                                    }
                                    host.snack("章节已删除");
                                });
                    }
                });
    }

    private void saveVersionSnapshot() {
        saveNow(false);
        host.showInput("保存版本快照", "版本说明（例如：初稿 / 大改前）", "手动快照", "保存",
                note -> {
                    store.createVersion(book, chapter, note);
                    host.snack("已保存版本快照");
                });
    }

    private void copyChapterText() {
        saveNow(false);
        ClipboardManager clipboard = (ClipboardManager) host.getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard == null) {
            host.snack("无法访问剪贴板");
            return;
        }
        String text = chapter.content == null ? "" : chapter.content;
        clipboard.setPrimaryClip(ClipData.newPlainText(chapter.displayTitle(), text));
        host.snack("已复制本章正文");
    }

    private void shareChapterText() {
        saveNow(false);
        String body = chapter.content == null ? "" : chapter.content;
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_SUBJECT,
                "《" + book.displayTitle() + "》" + chapter.displayTitle());
        send.putExtra(Intent.EXTRA_TEXT,
                "《" + book.displayTitle() + "》\n" + chapter.displayTitle() + "\n\n" + body);
        try {
            host.startActivity(Intent.createChooser(send, "分享章节"));
        } catch (Exception e) {
            host.snack("没有可用的分享应用");
        }
    }

    private void showFindReplaceSheet() {
        LinearLayout content = Ui.column(host);
        content.setPadding(Ui.dp(host, 22), Ui.dp(host, 4), Ui.dp(host, 22), Ui.dp(host, 20));

        final Dialog[] holder = new Dialog[1];
        LinearLayout findHeader = Ui.row(host);
        findHeader.addView(Ui.serif(host, "查找与替换", 22, p.onSurface, 700),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ImageView closeFind = Widgets.iconButton(host, R.drawable.ic_close, p.onSurfaceVariant,
                p.ripple, "关闭查找与替换");
        closeFind.setOnClickListener(v -> {
            if (holder[0] != null) holder[0].dismiss();
        });
        findHeader.addView(closeFind, Ui.wrapWrap());
        content.addView(findHeader, Ui.matchWrap());
        TextView sub = Ui.text(host, "在当前章节正文中查找，或一次替换全部匹配内容。",
                13, p.onSurfaceVariant, 500);
        LinearLayout.LayoutParams slp = Ui.matchWrap();
        slp.topMargin = Ui.dp(host, 4);
        content.addView(sub, slp);

        TextView findLabel = Widgets.sectionLabel(host, p, "查找内容");
        LinearLayout.LayoutParams fllp = Ui.matchWrap();
        fllp.topMargin = Ui.dp(host, 16);
        content.addView(findLabel, fllp);
        EditText findField = Widgets.textField(host, p, "输入要查找的文字", false);
        LinearLayout.LayoutParams fflp = Ui.matchWrap();
        fflp.topMargin = Ui.dp(host, 8);
        content.addView(findField, fflp);

        TextView replaceLabel = Widgets.sectionLabel(host, p, "替换为");
        LinearLayout.LayoutParams rllp = Ui.matchWrap();
        rllp.topMargin = Ui.dp(host, 14);
        content.addView(replaceLabel, rllp);
        EditText replaceField = Widgets.textField(host, p, "留空表示删除匹配内容", false);
        LinearLayout.LayoutParams rflp = Ui.matchWrap();
        rflp.topMargin = Ui.dp(host, 8);
        content.addView(replaceField, rflp);

        TextView info = Ui.text(host, "输入关键词后显示匹配数量", 12, p.onSurfaceVariant, 500);
        LinearLayout.LayoutParams ilp = Ui.matchWrap();
        ilp.topMargin = Ui.dp(host, 12);
        content.addView(info, ilp);

        Runnable updateCount = () -> {
            String find = findField.getText().toString();
            if (find.isEmpty()) {
                info.setText("输入关键词后显示匹配数量");
                info.setTextColor(p.onSurfaceVariant);
                return;
            }
            int count = TextSearch.countOccurrences(bodyEdit.getText().toString(), find);
            if (count == 0) {
                info.setText("未找到匹配内容");
                info.setTextColor(p.error);
            } else {
                info.setText("找到 " + count + " 处匹配");
                info.setTextColor(p.primary);
            }
        };
        findField.addTextChangedListener(new SimpleWatcher() {
            @Override public void afterTextChanged(Editable s) {
                updateCount.run();
            }
        });

        LinearLayout buttons = Ui.row(host);
        buttons.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        LinearLayout.LayoutParams blp = Ui.matchWrap();
        blp.topMargin = Ui.dp(host, 18);
        content.addView(buttons, blp);
        LinearLayout locate = Widgets.buttonTonal(host, p, "定位下一处", R.drawable.ic_search);
        LinearLayout replaceAll = Widgets.buttonFilled(host, p, "全部替换", 0);
        LinearLayout.LayoutParams lplp = Ui.wrapWrap();
        lplp.setMarginEnd(Ui.dp(host, 8));
        buttons.addView(locate, lplp);
        buttons.addView(replaceAll, Ui.wrapWrap());

        holder[0] = host.showSheet(content);

        locate.setOnClickListener(v -> {
            String find = findField.getText().toString();
            if (find.isEmpty()) {
                findField.setError("请输入要查找的内容");
                findField.requestFocus();
                return;
            }
            String body = bodyEdit.getText().toString();
            int total = TextSearch.countOccurrences(body, find);
            if (total == 0) {
                info.setText("未找到匹配内容");
                info.setTextColor(p.error);
                return;
            }
            int selectionEnd = bodyEdit.getSelectionEnd();
            if (selectionEnd < 0) selectionEnd = 0;
            int idx = TextSearch.nextMatch(body, find, selectionEnd);
            if (idx < 0) return;
            final int start = idx;
            final int length = find.length();
            if (holder[0] != null) holder[0].dismiss();
            bodyEdit.postDelayed(() -> {
                bodyEdit.requestFocus();
                bodyEdit.setSelection(start, start + length);
            }, 120L);
            host.snack("已定位到匹配内容，共 " + total + " 处");
        });

        replaceAll.setOnClickListener(v -> {
            String find = findField.getText().toString();
            if (find.isEmpty()) {
                findField.setError("请输入要查找的内容");
                findField.requestFocus();
                return;
            }
            String replacement = replaceField.getText().toString();
            String current = bodyEdit.getText().toString();
            int count = TextSearch.countOccurrences(current, find);
            if (count == 0) {
                info.setText("未找到匹配内容");
                info.setTextColor(p.error);
                return;
            }
            if (find.equals(replacement)) {
                info.setText("替换内容与查找内容相同");
                info.setTextColor(p.onSurfaceVariant);
                return;
            }
            String next = TextSearch.replaceAllLiteral(current, find, replacement);
            history.recordProgrammaticChange(current, next, SystemClock.uptimeMillis());
            applyingHistory = true;
            bodyEdit.setText(next);
            bodyEdit.setSelection(next.length());
            applyingHistory = false;
            updateHistoryButtons();
            if (holder[0] != null) holder[0].dismiss();
            host.snack("已替换 " + count + " 处，可使用撤销恢复");
        });
    }

    private void showTypographySheet() {
        LinearLayout content = Ui.column(host);
        content.setPadding(Ui.dp(host, 22), Ui.dp(host, 4), Ui.dp(host, 22), Ui.dp(host, 16));

        content.addView(Ui.serif(host, "排版设置", 22, p.onSurface, 700), Ui.matchWrap());
        TextView sub = Ui.text(host, "字号 15–22 · 行高 1.5–1.9，找到最舒服的书写节奏。",
                13, p.onSurfaceVariant, 500);
        LinearLayout.LayoutParams slp = Ui.matchWrap();
        slp.topMargin = Ui.dp(host, 4);
        content.addView(sub, slp);

        LinearLayout controls = Ui.column(host);

        LinearLayout sizeRow = Ui.row(host);
        LinearLayout.LayoutParams srlp = Ui.matchWrap();
        srlp.topMargin = Ui.dp(host, 12);
        sizeRow.addView(Ui.text(host, "字号", 14, p.onSurface, 600),
                Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final TextView sizeValue = Ui.text(host, fontSize + " sp", 13, p.primary, 700);
        sizeRow.addView(sizeValue);
        controls.addView(sizeRow, srlp);

        SliderView sizeSlider = new SliderView(host, p, Store.MIN_FONT_SIZE, Store.MAX_FONT_SIZE, 1, fontSize);
        sizeSlider.setOnValueChangeListener((value, fromUser) -> {
            fontSize = value;
            sizeValue.setText(fontSize + " sp");
            sizeSlider.setContentDescription("字号 " + value + " sp");
            store.setFontSize(fontSize);
            applyTextFormatting();
        });
        sizeSlider.setContentDescription("字号 " + fontSize + " sp");
        LinearLayout.LayoutParams sslp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(host, 48));
        controls.addView(sizeSlider, sslp);
        controls.addView(Widgets.scaleLabels(host, p, Store.MIN_FONT_SIZE + " sp", Store.MAX_FONT_SIZE + " sp"), Ui.matchWrap());

        LinearLayout spacingRow = Ui.row(host);
        LinearLayout.LayoutParams splp = Ui.matchWrap();
        splp.topMargin = Ui.dp(host, 8);
        spacingRow.addView(Ui.text(host, "行高", 14, p.onSurface, 600),
                Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final int[] tenths = {Math.max(15, Math.min(19, Math.round(lineSpacing * 10f)))};
        TextView spacingValue = Ui.text(host, Ui.formatTenths(tenths[0]), 13, p.primary, 700);
        spacingRow.addView(spacingValue);
        controls.addView(spacingRow, splp);

        SliderView lineSlider = new SliderView(host, p, 15, 19, 1, tenths[0]);
        lineSlider.setOnValueChangeListener((value, fromUser) -> {
            tenths[0] = value;
            lineSpacing = value / 10f;
            spacingValue.setText(Ui.formatTenths(value));
            lineSlider.setContentDescription("行高 " + Ui.formatTenths(value));
            store.setLineSpacing(lineSpacing);
            applyTextFormatting();
        });
        lineSlider.setContentDescription("行高 " + Ui.formatTenths(tenths[0]));
        LinearLayout.LayoutParams lslp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(host, 48));
        controls.addView(lineSlider, lslp);
        controls.addView(Widgets.scaleLabels(host, p, "1.5", "1.9"), Ui.matchWrap());

        TextView paragraphLabel = Widgets.sectionLabel(host, p, "段距");
        LinearLayout.LayoutParams plp = Ui.matchWrap();
        plp.topMargin = Ui.dp(host, 12);
        controls.addView(paragraphLabel, plp);
        SegmentedView paragraphSeg = new SegmentedView(host, p, Typography.PARA_LABELS,
                paragraphSpacing, index -> {
                    paragraphSpacing = index;
                    store.setParagraphSpacing(index);
                    applyTextFormatting();
                });
        LinearLayout.LayoutParams pglp = Ui.matchWrap();
        pglp.topMargin = Ui.dp(host, 8);
        controls.addView(paragraphSeg, pglp);

        TextView indentLabel = Widgets.sectionLabel(host, p, "首行缩进");
        LinearLayout.LayoutParams illp = Ui.matchWrap();
        illp.topMargin = Ui.dp(host, 12);
        controls.addView(indentLabel, illp);
        SegmentedView indentSeg = new SegmentedView(host, p, new String[]{"0 字符", "2 字符"},
                firstLineIndent >= 2 ? 1 : 0, index -> {
                    firstLineIndent = index == 0 ? 0 : 2;
                    store.setFirstLineIndent(firstLineIndent);
                    applyTextFormatting();
                });
        LinearLayout.LayoutParams iglp = Ui.matchWrap();
        iglp.topMargin = Ui.dp(host, 8);
        controls.addView(indentSeg, iglp);

        TextView fontLabel = Widgets.sectionLabel(host, p, "正文字体");
        LinearLayout.LayoutParams fllp = Ui.matchWrap();
        fllp.topMargin = Ui.dp(host, 12);
        controls.addView(fontLabel, fllp);
        SegmentedView fontSeg = new SegmentedView(host, p, Typography.FONT_LABELS,
                fontFamily, index -> {
                    fontFamily = index;
                    store.setFontFamily(index);
                    applyTextFormatting();
                });
        LinearLayout.LayoutParams fglp = Ui.matchWrap();
        fglp.topMargin = Ui.dp(host, 8);
        controls.addView(fontSeg, fglp);

        TextView paperLabel = Widgets.sectionLabel(host, p, "纸张");
        LinearLayout.LayoutParams pplp = Ui.matchWrap();
        pplp.topMargin = Ui.dp(host, 12);
        controls.addView(paperLabel, pplp);
        SegmentedView papers = new SegmentedView(host, p,
                new String[]{"跟随主题", "羊皮纸", "护眼绿", "石墨"}, paperStyle, index -> {
                    paperStyle = index;
                    store.setPaperStyle(index);
                    applyPaperColors();
                });
        LinearLayout.LayoutParams pslp = Ui.matchWrap();
        pslp.topMargin = Ui.dp(host, 8);
        controls.addView(papers, pslp);

        Widgets.MaxHeightScrollView scroll = new Widgets.MaxHeightScrollView(host);
        scroll.setFillViewport(false);
        scroll.setVerticalScrollBarEnabled(false);
        int maxH = Math.min(Ui.dp(host, 540), (int) (Ui.screenHeightPx(host) * 0.60f));
        scroll.setMaxHeight(maxH);
        scroll.addView(controls, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        scrollLp.topMargin = Ui.dp(host, 8);
        content.addView(scroll, scrollLp);

        LinearLayout actions = Ui.row(host);
        LinearLayout oneClick = Widgets.buttonTonal(host, p, "一键排版", R.drawable.ic_text_format);
        LinearLayout preview = Widgets.buttonOutlined(host, p, "阅读预览", R.drawable.ic_preview);
        if (!wide) {
            Widgets.compactPill(oneClick, 13f);
            Widgets.compactPill(preview, 13f);
        }
        LinearLayout.LayoutParams al1 = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        LinearLayout.LayoutParams al2 = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        al2.setMarginStart(Ui.dp(host, 8));
        actions.addView(oneClick, al1);
        actions.addView(preview, al2);
        LinearLayout.LayoutParams alp = Ui.matchWrap();
        alp.topMargin = Ui.dp(host, 12);
        content.addView(actions, alp);

        LinearLayout done = Widgets.buttonFilled(host, p, "完成", 0);
        LinearLayout.LayoutParams dlp = Ui.matchWrap();
        dlp.topMargin = Ui.dp(host, 12);
        content.addView(done, dlp);

        final Dialog dialog = host.showSheet(content);
        oneClick.setOnClickListener(v -> {
            dialog.dismiss();
            applyOneClickTypography();
        });
        preview.setOnClickListener(v -> {
            dialog.dismiss();
            showReadingPreview();
        });
        done.setOnClickListener(v -> dialog.dismiss());
    }

    private void applyOneClickTypography() {
        if (bodyEdit == null) return;
        String raw = bodyEdit.getText().toString();
        String normalized = ManuscriptFormatter.normalizeManuscript(raw);
        applyTextFormatting();
        if (!normalized.equals(raw)) {
            history.recordProgrammaticChange(raw, normalized, SystemClock.uptimeMillis());
            applyingHistory = true;
            bodyEdit.setText(normalized);
            bodyEdit.setSelection(normalized.length());
            applyingHistory = false;
            updateHistoryButtons();
            host.snack("已优化排版，可使用撤销恢复");
        } else {
            host.snack("已应用当前排版设置");
        }
    }

    private void showReadingPreview() {
        if (bodyEdit == null) return;
        saveNow(false);
        final String content = chapter.content == null ? "" : chapter.content;

        final Dialog dialog = new Dialog(host);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout previewRoot = Ui.column(host);
        previewRoot.setBackgroundColor(editorBg);

        LinearLayout bar = Ui.row(host);
        bar.setPadding(Ui.dp(host, 8), Ui.dp(host, 8), Ui.dp(host, 8), Ui.dp(host, 6));
        bar.setBackgroundColor(editorBg);
        ImageView close = Widgets.iconButton(host, R.drawable.ic_close, editorText,
                Theme.alpha(editorText, 0.10f), "关闭阅读预览");
        close.setOnClickListener(v -> dialog.dismiss());
        bar.addView(close);

        LinearLayout titles = Ui.column(host);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.setMarginStart(Ui.dp(host, 4));
        TextView topTitle = Ui.text(host, chapter.displayTitle(), 15, editorText, 600);
        topTitle.setSingleLine(true);
        topTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        TextView topSub = Ui.text(host, book.displayTitle() + " · 阅读预览", 11, editorMuted, 500);
        LinearLayout.LayoutParams topSlp = Ui.wrapWrap();
        topSlp.topMargin = Ui.dp(host, 2);
        titles.addView(topTitle, Ui.matchWrap());
        titles.addView(topSub, topSlp);
        bar.addView(titles, tlp);
        previewRoot.addView(bar, Ui.matchWrap());

        View divider = new View(host);
        divider.setBackgroundColor(Theme.alpha(editorOutline, 0.7f));
        previewRoot.addView(divider, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(host, 1))));

        ScrollView scroll = new ScrollView(host);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setBackgroundColor(editorBg);
        FrameLayout inner = new FrameLayout(host);
        LinearLayout page = Ui.column(host);
        page.setBackgroundColor(editorBg);
        int maxContent = Math.min(Ui.dp(host, 760), Ui.screenWidthPx(host) - Ui.dp(host, 44));
        page.setPadding(Ui.dp(host, 22), Ui.dp(host, 20), Ui.dp(host, 22), Ui.dp(host, 48));
        inner.addView(page, new FrameLayout.LayoutParams(
                maxContent, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL));
        scroll.addView(inner, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        previewRoot.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        TextView title = Ui.text(host, chapter.displayTitle(), fontSize + 8, editorText, 700);
        title.setTypeface(Ui.typeface(editorFontFamily(), 700));
        title.setLineSpacing(0, 1.2f);
        page.addView(title, Ui.matchWrap());

        int count = Chapter.countWords(content);
        int minutes = Math.max(1, (count + 299) / 300);
        TextView meta = Ui.text(host, "共 " + Ui.formatNumber(count) + " 字 · 约 "
                + minutes + " 分钟 · 阅读预览", 12, editorMuted, 500);
        LinearLayout.LayoutParams mlp = Ui.matchWrap();
        mlp.topMargin = Ui.dp(host, 6);
        page.addView(meta, mlp);

        View innerDivider = new View(host);
        innerDivider.setBackgroundColor(Theme.alpha(editorOutline, 0.7f));
        LinearLayout.LayoutParams idlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(host, 1)));
        idlp.topMargin = Ui.dp(host, 14);
        idlp.bottomMargin = Ui.dp(host, 16);
        page.addView(innerDivider, idlp);

        int indentPx = Typography.indentPx(host, firstLineIndent, fontSize);
        int paraPx = Typography.paragraphExtraPx(host, paragraphSpacing);
        SpannableStringBuilder formatted = Typography.format(
                content.isEmpty() ? "（本章还没有正文）" : content, indentPx, paraPx);
        TextView body = Ui.text(host, formatted, fontSize, editorText, 400);
        body.setTypeface(Ui.typeface(editorFontFamily(), 400));
        body.setLineSpacing(0, lineSpacing);
        body.setIncludeFontPadding(false);
        body.setTextIsSelectable(true);
        page.addView(body, Ui.matchWrap());

        dialog.setContentView(previewRoot);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(editorBg));
            window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT);
            window.setStatusBarColor(editorBg);
            window.setNavigationBarColor(editorBar);
        }
        dialog.show();
    }

    private void applyPaperColors() {
        resolveEditorColors();
        if (root != null) root.setBackgroundColor(editorBg);
        if (sidebarWrapper != null) sidebarWrapper.setBackgroundColor(editorSurface);
        if (mainColumn != null) mainColumn.setBackgroundColor(editorBg);
        if (topBar != null) topBar.setBackgroundColor(editorBg);
        if (editorArea != null) editorArea.setBackgroundColor(editorBg);
        if (editorScroll != null) editorScroll.setBackgroundColor(editorBg);
        if (editorContainer != null) editorContainer.setBackgroundColor(editorBg);
        if (bottomBar != null) bottomBar.setBackgroundColor(editorBar);
        if (goalRow != null) goalRow.setBackgroundColor(editorBar);
        if (bottomDivider != null) bottomDivider.setBackgroundColor(Theme.alpha(editorOutline, 0.7f));
        if (goalProgress != null) {
            goalProgress.setColors(Theme.alpha(editorOutline, 0.85f), editorAccent);
        }
        if (bodyEdit != null) {
            bodyEdit.setTextColor(editorText);
            bodyEdit.setHintTextColor(editorHint);
        }
        if (smallTitle != null) smallTitle.setTextColor(editorText);
        if (statusText != null && !saveFailed) statusText.setTextColor(editorMuted);
        if (goalText != null) goalText.setTextColor(
                (writingSession == null ? 0 : writingSession.currentToday()) >= Math.max(1, store.getDailyGoal()) ? editorAccent : editorMuted);
        if (wordCountText != null) wordCountText.setTextColor(editorAccent);
        if (readingTimeText != null) readingTimeText.setTextColor(editorMuted);
        if (focusCount != null) {
            focusCount.setTextColor(editorMuted);
            focusCount.setBackground(Ui.rounded(editorSurface, Ui.dp(host, 999)));
        }
        if (focusExit != null) {
            focusExit.setBackground(Ui.selectable(editorSurface, Ui.dp(host, Ui.RADIUS_BUTTON),
                    Theme.alpha(editorText, 0.12f)));
            View iconChild = focusExit.getChildAt(0);
            if (iconChild instanceof ImageView) ((ImageView) iconChild).setColorFilter(editorText);
            View labelChild = focusExit.getChildAt(1);
            if (labelChild instanceof TextView) ((TextView) labelChild).setTextColor(editorText);
        }
        if (refButton != null) {
            refButton.setTextColor(editorText);
            refButton.setBackground(Ui.selectable(editorSurface, Ui.dp(host, Ui.RADIUS_BUTTON),
                    Theme.alpha(editorText, 0.10f)));
        }
        if (formatButton != null) {
            formatButton.setBackground(Ui.selectable(editorSurface, Ui.dp(host, Ui.RADIUS_BUTTON),
                    Theme.alpha(editorText, 0.10f)));
        }
        if (formatLabel != null) formatLabel.setTextColor(editorAccent);
        for (ImageView iv : textIcons) iv.setColorFilter(editorText);
        for (ImageView iv : accentIcons) iv.setColorFilter(editorAccent);

        if (sidebarWrapper != null) {
            sidebarWrapper.removeAllViews();
            sidebar = buildSidebar();
            sidebarWrapper.addView(sidebar, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            sidebarWrapper.setVisibility(focusMode ? View.GONE : View.VISIBLE);
        }
        host.applyEditorSystemBars(editorBg, !Theme.isDarkColor(editorBg));
    }

    // ============================================================== AI 校对

    private FrameLayout buildProofreadTopButton() {
        FrameLayout wrap = new FrameLayout(host);
        proofIconBtn = Widgets.iconButton(host, R.drawable.ic_proofread, editorText,
                Theme.alpha(editorText, 0.10f), "AI 校对");
        proofIconBtn.setTooltipText("AI 校对");
        proofIconBtn.setOnClickListener(v -> openProofreadSheet());
        textIcons.add(proofIconBtn);
        FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(
                Ui.dp(host, 44), Ui.dp(host, 44), Gravity.CENTER);
        wrap.addView(proofIconBtn, ilp);

        proofBadge = Ui.text(host, "", 9.5f, Color.WHITE, 700);
        proofBadge.setGravity(Gravity.CENTER);
        proofBadge.setSingleLine(true);
        proofBadge.setMinWidth(Ui.dp(host, 16));
        proofBadge.setPadding(Ui.dp(host, 3), 0, Ui.dp(host, 3), 0);
        proofBadge.setBackground(Ui.rounded(Color.parseColor("#E53935"), Ui.dp(host, 999)));
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(host, 16), Gravity.TOP | Gravity.END);
        blp.rightMargin = Ui.dp(host, 1);
        blp.topMargin = Ui.dp(host, 2);
        proofBadge.setVisibility(View.GONE);
        wrap.addView(proofBadge, blp);

        wrap.setOnClickListener(v -> openProofreadSheet());
        wrap.setContentDescription("AI 校对");
        updateProofBadge();
        return wrap;
    }

    private void updateProofBadge() {
        if (proofBadge == null) return;
        int count = proofIssues.size();
        if (count > 0) {
            proofBadge.setText(count > 99 ? "99+" : String.valueOf(count));
            proofBadge.setVisibility(View.VISIBLE);
            if (proofIconBtn != null) proofIconBtn.setAlpha(1f);
        } else if (proofRunning) {
            proofBadge.setText("…");
            proofBadge.setVisibility(View.VISIBLE);
            if (proofIconBtn != null) proofIconBtn.setAlpha(0.75f);
        } else {
            proofBadge.setVisibility(View.GONE);
            if (proofIconBtn != null) proofIconBtn.setAlpha(1f);
        }
        if (proofIconBtn != null) {
            proofIconBtn.setContentDescription(count > 0
                    ? "AI 校对，有 " + count + " 处待处理建议" : "AI 校对");
        }
    }

    private void showProofSheetUi() {
        if (editorDetached) return;
        if (proofPanel == null || !proofPanel.isShowing()) {
            proofPanel = new ProofreadPanel(this, host, store, p);
            proofPanel.show();
        }
        proofPanel.refresh();
    }

    private void openProofreadSheet() {
        if (!valid || bodyEdit == null || editorDetached) return;
        boolean wasOpen = proofPanel != null && proofPanel.isShowing();
        showProofSheetUi();
        if (!wasOpen && !proofRunning && proofIssues.isEmpty() && !proofHasCompletedRun
                && proofError == null && store.isAiReady()) {
            proofStartRun(false);
        }
    }

    void onProofSheetDismissed() {
        // Highlights and top-bar count remain visible so the writer can keep checking text.
    }

    void proofStartRun(boolean force) {
        if (!valid || bodyEdit == null || editorDetached) return;
        if (!store.isAiReady()) {
            proofError = null;
            proofRunning = false;
            applyProofreadSpans();
            updateProofBadge();
            showProofSheetUi();
            return;
        }
        String text = bodyEdit.getText().toString();
        if (text.trim().isEmpty()) {
            cancelProofTaskOnly();
            proofIssues.clear();
            proofSelected = null;
            proofError = null;
            proofWarning = "";
            proofHasCompletedRun = true;
            applyProofreadSpans();
            updateProofBadge();
            showProofSheetUi();
            host.snack("正文为空，先写点内容再校对");
            return;
        }

        cancelProofTaskOnly();
        int scopeStart = 0;
        int scopeEnd = text.length();
        int selStart = bodyEdit.getSelectionStart();
        int selEnd = bodyEdit.getSelectionEnd();
        if (selStart >= 0 && selEnd > selStart && selEnd - selStart >= 20 && selEnd <= text.length()) {
            scopeStart = selStart;
            scopeEnd = selEnd;
        }
        final int fScopeStart = scopeStart;
        final int fScopeEnd = scopeEnd;
        final String runText = text;
        final AiProfile profile = store.getActiveAiProfile().copy();

        proofModelLabel = profile.model;
        proofScopeSelection = scopeStart > 0 || scopeEnd < text.length();
        proofScopeChars = scopeEnd - scopeStart;
        proofIssuesBeforeRun = new ArrayList<>(proofIssues);
        proofIssues.clear();
        proofSelected = null;
        proofError = null;
        proofWarning = "";
        proofProgress = "正在准备请求…";
        proofRunning = true;
        tabManuallyPicked = false;

        applyProofreadSpans();
        updateProofBadge();
        showProofSheetUi();

        final int runId = ++proofRunGeneration;
        final AiHttpClient httpClient = new AiHttpClient();
        proofHttpClient = httpClient;
        final AiProofreader.BookContext bctx = buildProofBookContext();

        proofExecutor.execute(() -> {
            AiProofreader.Result result = null;
            AiException failure = null;
            try {
                AiProofreader runner = new AiProofreader(httpClient);
                result = runner.proofread(profile, runText, fScopeStart, fScopeEnd, bctx,
                        store.isAiConservative(), store.getAiExtraPrompt(),
                        (completed, total, found) -> handler.post(() -> {
                            if (runId != proofRunGeneration || editorDetached) return;
                            proofProgress = total > 1
                                    ? "正在校对第 " + Math.min(completed + 1, total) + "/" + total
                                            + " 段 · 已发现 " + found + " 处建议"
                                    : (found > 0 ? "已初步找到 " + found + " 处建议，正在核对位置…"
                                            : "AI 正在逐句分析正文，请稍候…");
                            if (proofPanel != null && proofPanel.isShowing()) proofPanel.refresh();
                        }),
                        () -> runId != proofRunGeneration || editorDetached);
            } catch (AiException e) {
                failure = e;
            } catch (RuntimeException e) {
                failure = new AiException(e.getMessage() != null ? e.getMessage() : "校对过程出现异常");
            }

            final AiProofreader.Result r = result;
            final AiException err = failure;
            handler.post(() -> handleProofRunFinished(runId, r, err, runText));
        });
    }

    private void handleProofRunFinished(int runId, AiProofreader.Result result, AiException err, String runText) {
        if (runId != proofRunGeneration || editorDetached) return;
        proofRunning = false;
        proofProgress = "";
        if (err != null) {
            if (err.cancelled) {
                if (proofPanel != null && proofPanel.isShowing()) proofPanel.refresh();
                updateProofBadge();
                return;
            }
            proofError = err.getMessage() == null ? "校对失败，请稍后重试" : err.getMessage();
            applyProofreadSpans();
            updateProofBadge();
            if (proofPanel != null && proofPanel.isShowing()) {
                proofPanel.refresh();
            } else {
                host.snack("AI 校对未完成，点顶栏校对按钮查看原因");
            }
            return;
        }

        List<ProofreadIssue> incoming = result.issues;
        String currentText = bodyEdit != null ? bodyEdit.getText().toString() : runText;
        List<ProofreadIssue> placed = runText.equals(currentText)
                ? incoming : ProofreadMatcher.resolveAll(currentText, incoming, 0, currentText.length());
        proofIssues.clear();
        proofIssues.addAll(placed);
        proofHasCompletedRun = true;
        proofError = null;
        proofWarning = result.warning != null ? result.warning : "";

        if (!tabManuallyPicked && proofCountForType(proofActiveTab) == 0) {
            int other = proofActiveTab == ProofreadIssue.TYPE_TYPO
                    ? ProofreadIssue.TYPE_GRAMMAR : ProofreadIssue.TYPE_TYPO;
            if (proofCountForType(other) > 0) proofActiveTab = other;
        }
        List<ProofreadIssue> activeItems = proofIssuesForTab(proofActiveTab);
        proofSelected = activeItems.isEmpty() ? null : activeItems.get(0);

        applyProofreadSpans();
        updateProofBadge();
        saveNow(false);
        if (proofPanel != null && proofPanel.isShowing()) {
            proofPanel.refresh();
        } else if (!proofIssues.isEmpty()) {
            host.snack("校对完成，发现 " + proofIssues.size() + " 处建议，点顶栏校对按钮查看");
        } else {
            host.snack("校对完成，未发现错别字或病句");
        }
    }

    void proofCancelRun() {
        boolean wasRunning = proofRunning;
        cancelProofTaskOnly();
        proofProgress = "";
        boolean restored = false;
        if (proofIssues.isEmpty() && !proofIssuesBeforeRun.isEmpty()) {
            proofIssues.addAll(proofIssuesBeforeRun);
            pickFallbackSelected();
            restored = true;
        }
        proofIssuesBeforeRun = new ArrayList<>();
        proofError = (wasRunning && !restored && proofIssues.isEmpty())
                ? "本次校对已手动取消，点击「重试」可重新校对。" : null;
        applyProofreadSpans();
        updateProofBadge();
        if (proofPanel != null && proofPanel.isShowing()) proofPanel.refresh();
        if (wasRunning) host.snack(restored ? "已取消本次校对，保留上次结果" : "已取消本次校对");
    }

    private void cancelProofTaskOnly() {
        proofRunGeneration++;
        proofRunning = false;
        proofProgress = "";
        if (proofHttpClient != null) {
            proofHttpClient.disconnectAll();
            proofHttpClient = null;
        }
    }

    private AiProofreader.BookContext buildProofBookContext() {
        List<String> names = new ArrayList<>();
        if (book.settingItems != null) {
            for (SettingItem item : book.settingItems) {
                if (item != null && item.name != null && !item.name.trim().isEmpty()) {
                    String n = item.name.trim();
                    if (!names.contains(n)) names.add(n);
                }
            }
        }
        return new AiProofreader.BookContext(
                book.displayTitle(), book.genre, chapter.displayTitle(), names);
    }

    int proofCountForType(int type) {
        int n = 0;
        for (ProofreadIssue i : proofIssues) if (i.type == type) n++;
        return n;
    }

    List<ProofreadIssue> proofIssuesForTab(int type) {
        List<ProofreadIssue> out = new ArrayList<>();
        for (ProofreadIssue i : proofIssues) if (i.type == type) out.add(i);
        return out;
    }

    String proofActiveModelLabel() {
        if (!store.isAiReady()) return "未配置模型";
        if (proofModelLabel != null && !proofModelLabel.isEmpty() && (proofRunning || proofHasCompletedRun)) {
            return proofModelLabel;
        }
        AiProfile active = store.getActiveAiProfile();
        if (active == null) return "未配置模型";
        return active.model != null && !active.model.trim().isEmpty() ? active.model : active.displayName();
    }

    String proofScopeLabel() {
        if (proofRunning || proofHasCompletedRun) {
            return proofScopeSelection ? "选中范围 " + Ui.formatNumber(proofScopeChars) + " 字" : "整章校对";
        }
        return "";
    }

    void proofSwitchTab(int type) {
        if (type != ProofreadIssue.TYPE_TYPO && type != ProofreadIssue.TYPE_GRAMMAR) return;
        proofActiveTab = type;
        tabManuallyPicked = true;
        List<ProofreadIssue> items = proofIssuesForTab(type);
        proofSelected = items.isEmpty() ? null : items.get(0);
        applyProofreadSpans();
        if (proofPanel != null && proofPanel.isShowing()) proofPanel.refresh();
        if (proofSelected != null) revealProofIssueInEditor(proofSelected);
    }

    void proofSelectIssue(ProofreadIssue issue, boolean reveal) {
        if (issue == null) return;
        proofSelected = issue;
        applyProofreadSpans();
        if (proofPanel != null && proofPanel.isShowing()) proofPanel.refreshAfterSelection();
        if (reveal) revealProofIssueInEditor(issue);
    }

    private void revealProofIssueInEditor(ProofreadIssue issue) {
        if (bodyEdit == null || editorScroll == null || issue.start < 0 || issue.end <= issue.start) return;
        bodyEdit.post(() -> {
            if (bodyEdit == null || bodyEdit.getLayout() == null || editorScroll == null) return;
            int line = bodyEdit.getLayout().getLineForOffset(Math.min(issue.start, bodyEdit.getText().length()));
            int lineTopInBody = bodyEdit.getLayout().getLineTop(line);
            // Convert bodyEdit-local coordinate into editorScroll content coordinates.
            int bodyTopInScroll = 0;
            View v = bodyEdit;
            while (v != null && v != editorScroll) {
                bodyTopInScroll += v.getTop();
                Object parent = v.getParent();
                v = parent instanceof View ? (View) parent : null;
            }
            int absTop = bodyTopInScroll + lineTopInBody;
            int desiredOffset = Math.round(editorScroll.getHeight() * 0.16f);
            int targetY = Math.max(0, absTop - desiredOffset);
            editorScroll.smoothScrollTo(0, targetY);
        });
    }

    void proofApplyIssue(ProofreadIssue issue) {
        if (issue == null || bodyEdit == null || editorDetached) return;
        String before = bodyEdit.getText().toString();
        if (!ProofreadMatcher.ensureLocation(issue, before, 0, before.length())) {
            proofIssues.remove(issue);
            pickFallbackSelected();
            applyProofreadSpans();
            updateProofBadge();
            if (proofPanel != null && proofPanel.isShowing()) proofPanel.refresh();
            host.snack("该处原文已变动，已移除这条失效建议");
            return;
        }
        final int editStart = issue.start;
        final int editEnd = issue.end;
        final String replacement = issue.suggestion == null ? "" : issue.suggestion;
        String after = before.substring(0, editStart) + replacement + before.substring(editEnd);

        history.recordProgrammaticChange(before, after, SystemClock.uptimeMillis());
        applyingHistory = true;
        bodyEdit.setText(after);
        applyingHistory = false;
        int cursor = Math.min(after.length(), editStart + replacement.length());
        bodyEdit.setSelection(cursor);
        updateHistoryButtons();

        proofIssues.remove(issue);
        int delta = replacement.length() - (editEnd - editStart);
        List<ProofreadIssue> adjusted = ProofreadMatcher.adjustAfterEdit(
                proofIssues, editStart, editEnd, delta, after, 0, after.length());
        proofIssues.clear();
        proofIssues.addAll(adjusted);
        pickFallbackSelected();

        applyProofreadSpans();
        updateProofBadge();
        scheduleSave();
        if (proofPanel != null && proofPanel.isShowing()) proofPanel.refresh();
        host.snack("已修改，可点击撤销恢复");
    }

    void proofIgnoreIssue(ProofreadIssue issue) {
        if (issue == null) return;
        proofIssues.remove(issue);
        pickFallbackSelected();
        applyProofreadSpans();
        updateProofBadge();
        if (proofPanel != null && proofPanel.isShowing()) proofPanel.refresh();
    }

    private void pickFallbackSelected() {
        List<ProofreadIssue> items = proofIssuesForTab(proofActiveTab);
        if (proofSelected != null && items.contains(proofSelected)) return;
        proofSelected = items.isEmpty() ? null : items.get(0);
    }

    private void reconcileProofAfterManualEdit() {
        if (bodyEdit == null || proofIssues.isEmpty()) return;
        String now = bodyEdit.getText().toString();
        List<ProofreadIssue> verified = new ArrayList<>();
        boolean changed = false;
        for (ProofreadIssue issue : proofIssues) {
            int oldStart = issue.start;
            int oldEnd = issue.end;
            if (!ProofreadMatcher.ensureLocation(issue, now, 0, now.length())) {
                changed = true;
                continue;
            }
            if (issue.start != oldStart || issue.end != oldEnd) changed = true;
            boolean overlap = false;
            for (ProofreadIssue kept : verified) {
                if (issue.overlaps(kept)) {
                    overlap = true;
                    break;
                }
            }
            if (overlap) changed = true;
            else verified.add(issue);
        }
        if (verified.size() != proofIssues.size()) changed = true;
        if (changed) {
            proofIssues.clear();
            proofIssues.addAll(verified);
            pickFallbackSelected();
            applyProofreadSpans();
            updateProofBadge();
            if (proofPanel != null && proofPanel.isShowing()) proofPanel.refresh();
        } else {
            // Ensure spans survive any text edit touching span edges.
            applyProofreadSpans();
        }
    }

    private void applyProofreadSpans() {
        if (bodyEdit == null || bodyEdit.getText() == null) return;
        Editable text = bodyEdit.getText();
        for (ProofreadUnderlineSpan span
                : text.getSpans(0, text.length(), ProofreadUnderlineSpan.class)) {
            text.removeSpan(span);
        }
        boolean darkPaper = Theme.isDarkColor(editorBg);
        int baseRed = darkPaper ? Color.parseColor("#FF6B81") : Color.parseColor("#E5485C");
        int normalBg = Theme.alpha(baseRed, darkPaper ? 0.22f : 0.15f);
        int selectedBg = Theme.alpha(baseRed, darkPaper ? 0.32f : 0.24f);
        int underline = darkPaper ? Color.parseColor("#FF7A8E") : Color.parseColor("#D92D4A");
        float normalThickness = Ui.dp(host, 1.2f);
        float selectedThickness = Ui.dp(host, 1.7f);
        int len = text.length();
        for (ProofreadIssue issue : proofIssues) {
            if (issue.type != proofActiveTab) continue;
            if (issue.start < 0 || issue.end <= issue.start || issue.end > len) continue;
            boolean isSelected = issue == proofSelected;
            text.setSpan(new ProofreadUnderlineSpan(
                            isSelected ? selectedBg : normalBg,
                            underline,
                            isSelected ? selectedThickness : normalThickness),
                    issue.start, issue.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
    }

    void proofOpenModelSettings() {
        showModelSettingsDialog(true);
    }

    private void showModelSettingsDialog(final boolean reopenProofSheet) {
        if (editorDetached) return;
        final boolean hadSheet = reopenProofSheet && proofPanel != null && proofPanel.isShowing();
        if (hadSheet) proofPanel.dismiss();

        final Dialog dialog = new Dialog(host);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout rootCol = Ui.column(host);
        rootCol.setBackgroundColor(p.background);

        LinearLayout bar = Ui.row(host);
        bar.setPadding(Ui.dp(host, 8), Ui.dp(host, 8), Ui.dp(host, 12), Ui.dp(host, 8));
        bar.setBackgroundColor(p.background);
        ImageView back = Widgets.iconButton(host, R.drawable.ic_arrow_back, p.onSurface, p.ripple, "关闭模型设置");
        back.setOnClickListener(v -> dialog.dismiss());
        bar.addView(back);
        LinearLayout titles = Ui.column(host);
        LinearLayout.LayoutParams tlp = Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = Ui.dp(host, 4);
        titles.addView(Ui.serif(host, "AI 大模型与校对", 20, p.onSurface, 700), Ui.matchWrap());
        TextView sub = Ui.text(host, "OpenAI 兼容 / Claude / Gemini / 本地模型 · 即时保存",
                11.5f, p.onSurfaceVariant, 500);
        sub.setSingleLine(true);
        sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
        titles.addView(sub, Ui.matchWrap());
        bar.addView(titles, tlp);
        TextView done = Ui.text(host, "完成", 14, p.primary, 700);
        done.setPadding(Ui.dp(host, 14), Ui.dp(host, 10), Ui.dp(host, 14), Ui.dp(host, 10));
        done.setBackground(Ui.selectable(p.primaryContainer, Ui.dp(host, 12), p.ripple));
        done.setClickable(true);
        done.setOnClickListener(v -> dialog.dismiss());
        bar.addView(done);
        rootCol.addView(bar, Ui.matchWrap());

        View divider = new View(host);
        divider.setBackgroundColor(Theme.alpha(p.outlineVariant, 0.6f));
        rootCol.addView(divider, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1));

        ScrollView scroll = new ScrollView(host);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        LinearLayout contentWrap = Ui.column(host);
        contentWrap.setPadding(Ui.dp(host, 16), Ui.dp(host, 6), Ui.dp(host, 16), Ui.dp(host, 32));
        proofConfigChanged = false;
        AiSettingsPanel panel = new AiSettingsPanel(host, store, p, () -> {
            proofConfigChanged = true;
            proofError = null;
        });
        contentWrap.addView(panel.build(), Ui.matchWrap());
        scroll.addView(contentWrap, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        rootCol.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        dialog.setContentView(rootCol);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(p.background));
            window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
            window.setStatusBarColor(p.background);
            window.setNavigationBarColor(p.background);
        }
        dialog.setOnDismissListener(d -> {
            if (proofSettingsDialog == dialog) proofSettingsDialog = null;
            host.applyEditorSystemBars(editorBg, !Theme.isDarkColor(editorBg));
            if (!editorDetached) {
                final boolean shouldRun = proofConfigChanged && store.isAiReady();
                if (hadSheet || shouldRun) {
                    handler.post(() -> {
                        if (editorDetached) return;
                        openProofreadSheet();
                        if (shouldRun) proofStartRun(true);
                    });
                }
            }
        });
        proofSettingsDialog = dialog;
        dialog.show();
    }

    private void cleanupProofread() {
        if (editorDetached) return;
        editorDetached = true;
        cancelProofTaskOnly();
        proofExecutor.shutdownNow();
        handler.removeCallbacks(proofReconcileRunnable);
        try {
            if (proofPanel != null && proofPanel.isShowing()) proofPanel.dismiss();
        } catch (RuntimeException ignored) {
            // Window may already be tearing down.
        }
        proofPanel = null;
        try {
            if (proofSettingsDialog != null && proofSettingsDialog.isShowing()) proofSettingsDialog.dismiss();
        } catch (RuntimeException ignored) {
            // Ignore window teardown races.
        }
        proofSettingsDialog = null;
    }

    private abstract static class SimpleWatcher implements TextWatcher {
        @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
        @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
    }
}
