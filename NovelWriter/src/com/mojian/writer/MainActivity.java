package com.mojian.writer;

import android.app.Activity;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.mojian.writer.data.Store;
import com.mojian.writer.model.Book;
import com.mojian.writer.model.Chapter;
import com.mojian.writer.ui.BookScreen;
import com.mojian.writer.ui.CoverView;
import com.mojian.writer.ui.EditorScreen;
import com.mojian.writer.ui.HomeScreen;
import com.mojian.writer.ui.SettingsScreen;
import com.mojian.writer.ui.StatsScreen;
import com.mojian.writer.ui.Motion;
import com.mojian.writer.ui.Theme;
import com.mojian.writer.ui.Ui;
import com.mojian.writer.ui.Widgets;
import com.mojian.writer.ui.WorkbenchScreen;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/** Single-activity Material 3 novel writing app. */
public class MainActivity extends Activity {
    public static final int TAB_HOME = 0;
    public static final int TAB_STATS = 1;
    public static final int TAB_SETTINGS = 2;

    private static final int SCREEN_TABS = 0;
    private static final int SCREEN_BOOK = 1;
    private static final int SCREEN_EDITOR = 2;
    private static final int SCREEN_WORKBENCH = 3;

    private static final String STATE_TAB = "tab";
    private static final String STATE_SCREEN = "screen";
    private static final String STATE_BOOK = "book";
    private static final String STATE_CHAPTER = "chapter";
    private static final String STATE_WORKBENCH_TAB = "workbench_tab";
    private static final String STATE_SETTINGS_PAGE = "settings_page";
    private static final String STATE_BOOK_ORIGIN_TAB = "book_origin_tab";
    private static final String STATE_EDITOR_FROM_WORKBENCH = "editor_from_workbench";
    private static final int REQ_IMPORT_BACKUP = 4401;

    /** Let the segmented-control pill start gliding before the theme dissolves. */
    private static final long THEME_PILL_LEAD_MS = 150L;
    private static final long THEME_FADE_MS = 300L;

    /** Shared-element cover flight duration. */
    private static final long COVER_FLIGHT_MS = 340L;
    private static final long COVER_RETURN_FLIGHT_MS = 300L;

    private Store store;
    private Theme.Palette p;
    private FrameLayout root;
    private FrameLayout contentHost;
    private EditorScreen currentEditor;
    private View activeSnackbar;
    private int snackToken;

    private int themeTransitionToken;
    private Runnable pendingThemeTransition;
    private View themeSnapshotOverlay;
    private Bitmap themeSnapshotBitmap;
    private boolean themeTransitionRendering;

    private int currentTab = TAB_HOME;
    private int lastRenderedTab = TAB_HOME;
    private boolean previousTabScreen;
    private int screen = SCREEN_TABS;
    private String currentBookId;
    private String currentChapterId;
    private int currentWorkbenchTab = WorkbenchScreen.TAB_OUTLINE;
    private int settingsPage = SettingsScreen.PAGE_ROOT;
    private boolean editorFromWorkbench;
    private int bookOriginTab = TAB_HOME;

    private boolean useRail;
    private boolean twoPane;

    // Shared-element (book cover) transition state.
    private Bitmap pendingCoverBitmap;
    private Rect pendingCoverBounds;
    private String pendingCoverBookId;
    private boolean coverArrivalArmed;
    private Bitmap returnCoverBitmap;
    private Bitmap returnSnapshotBitmap;
    private Rect returnCoverStartBounds;
    private String returnCoverBookId;
    private boolean coverReturnArmed;
    private View transitionOverlay;
    private Bitmap transitionBitmap;

    // Full-screen push / pop transition snapshot.
    private Bitmap pendingNavBitmap;
    private int pendingNavDirection;
    private int pendingTabDirection;
    private View navTransitionOverlay;
    private Bitmap navTransitionBitmap;

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(Ui.wrapPhonePortraitContext(newBase));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        store = new Store(this);
        syncMotionPreferences();
        p = Theme.current(this, store.getThemeMode(), store.getColorScheme());
        useRail = Ui.useRail(this);
        twoPane = Ui.twoPane(this);

        if (savedInstanceState != null) {
            currentTab = savedInstanceState.getInt(STATE_TAB, TAB_HOME);
            screen = savedInstanceState.getInt(STATE_SCREEN, SCREEN_TABS);
            currentBookId = savedInstanceState.getString(STATE_BOOK);
            currentChapterId = savedInstanceState.getString(STATE_CHAPTER);
            currentWorkbenchTab = savedInstanceState.getInt(STATE_WORKBENCH_TAB,
                    WorkbenchScreen.TAB_OUTLINE);
            settingsPage = savedInstanceState.getInt(STATE_SETTINGS_PAGE,
                    SettingsScreen.PAGE_ROOT);
            bookOriginTab = savedInstanceState.getInt(STATE_BOOK_ORIGIN_TAB, TAB_HOME);
            editorFromWorkbench = savedInstanceState.getBoolean(
                    STATE_EDITOR_FROM_WORKBENCH, false);
        }
        validateRoute();

        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        getWindow().setBackgroundDrawable(new ColorDrawable(p.background));

        root = new FrameLayout(this);
        root.setBackgroundColor(p.background);
        setContentView(root);
        render();
    }

    private void validateRoute() {
        if (screen == SCREEN_EDITOR) {
            Book b = store.findBook(currentBookId);
            Chapter c = b == null ? null : b.findChapter(currentChapterId);
            if (c == null) {
                if (b != null) {
                    screen = SCREEN_BOOK;
                    currentChapterId = null;
                } else {
                    screen = SCREEN_TABS;
                    currentTab = TAB_HOME;
                    currentBookId = null;
                    currentChapterId = null;
                }
            }
        } else if (screen == SCREEN_BOOK || screen == SCREEN_WORKBENCH) {
            if (store.findBook(currentBookId) == null) {
                screen = SCREEN_TABS;
                currentTab = TAB_HOME;
                currentBookId = null;
                currentChapterId = null;
                editorFromWorkbench = false;
            }
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_TAB, currentTab);
        outState.putInt(STATE_SCREEN, screen);
        outState.putString(STATE_BOOK, currentBookId);
        outState.putString(STATE_CHAPTER, currentChapterId);
        outState.putInt(STATE_WORKBENCH_TAB, currentWorkbenchTab);
        outState.putInt(STATE_SETTINGS_PAGE, settingsPage);
        outState.putInt(STATE_BOOK_ORIGIN_TAB, bookOriginTab);
        outState.putBoolean(STATE_EDITOR_FROM_WORKBENCH, editorFromWorkbench);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_IMPORT_BACKUP || resultCode != RESULT_OK
                || data == null || data.getData() == null) {
            return;
        }
        Uri uri = data.getData();
        final String raw;
        try {
            raw = readBackupText(uri);
        } catch (Exception e) {
            snack("读取备份失败：" + safeMessage(e));
            return;
        }
        confirmBackupImport(raw);
    }

    private void confirmBackupImport(final String raw) {
        final String summary;
        try {
            summary = store.inspectBackup(raw).summary();
        } catch (Exception e) {
            snack("备份文件无效：" + safeMessage(e));
            return;
        }
        showConfirm("从备份恢复？",
                "备份包含 " + summary + "。\n当前书架、章节与写作统计将被替换，此操作不可撤销。",
                "恢复", true, () -> {
                    try {
                        String result = store.importBackup(raw);
                        syncMotionPreferences();
                        showTab(TAB_HOME);
                        snack("已从备份恢复：" + result);
                    } catch (Exception e) {
                        snack("恢复失败：" + safeMessage(e));
                    }
                });
    }

    private String readBackupText(Uri uri) throws IOException {
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IOException("无法打开所选文件");
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int n;
            int total = 0;
            while ((n = in.read(buffer)) != -1) {
                total += n;
                if (total > 20 * 1024 * 1024) throw new IOException("备份文件超过 20 MB");
                out.write(buffer, 0, n);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private static String safeMessage(Exception e) {
        String msg = e.getMessage();
        return msg == null || msg.trim().isEmpty() ? "未知错误" : msg;
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (currentEditor != null) currentEditor.saveNow();
    }

    @Override
    protected void onDestroy() {
        cancelPendingThemeTransition();
        clearThemeOverlay();
        cancelCoverTransition();
        cancelNavTransition();
        if (pendingNavBitmap != null) {
            if (!pendingNavBitmap.isRecycled()) pendingNavBitmap.recycle();
            pendingNavBitmap = null;
        }
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (currentEditor != null) {
            currentEditor.handleBack();
            return;
        }
        if (screen == SCREEN_WORKBENCH) {
            closeBook();
            return;
        }
        if (screen == SCREEN_BOOK) {
            closeBook();
            return;
        }
        if (screen == SCREEN_TABS && currentTab == TAB_SETTINGS
                && settingsPage != SettingsScreen.PAGE_ROOT) {
            pendingTabDirection = -1;
            settingsPage = SettingsScreen.PAGE_ROOT;
            render();
            return;
        }
        if (screen == SCREEN_TABS && currentTab != TAB_HOME) {
            currentTab = TAB_HOME;
            render();
            return;
        }
        super.onBackPressed();
    }

    private void render() {
        if (root == null) return;
        cancelNavTransition();
        final int tabDirection = pendingTabDirection;
        pendingTabDirection = 0;
        if (!themeTransitionRendering) {
            cancelPendingThemeTransition();
            clearThemeOverlay();
        }
        if (!coverArrivalArmed) cancelCoverArrival();
        coverArrivalArmed = false;
        if (!coverReturnArmed) cancelCoverReturn();
        View previousContent = previousTabScreen && contentHost != null && contentHost.getChildCount() > 0
                ? contentHost.getChildAt(0) : null;
        root.removeAllViews();
        if (previousContent != null && previousContent.getParent() == contentHost) {
            contentHost.removeView(previousContent);
        }
        activeSnackbar = null;
        currentEditor = null;

        useRail = Ui.useRail(this);
        twoPane = Ui.twoPane(this);
        p = Theme.current(this, store.getThemeMode(), store.getColorScheme());
        validateRoute();

        if (screen == SCREEN_EDITOR) {
            currentEditor = new EditorScreen(this, currentBookId, currentChapterId);
            View editorView = currentEditor.build();
            root.addView(editorView, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            applySystemBars(currentEditor.getEditorBackground(), currentEditor.getEditorLightBackground());
            finishRenderTransition(editorView);
            return;
        }

        if (useRail) {
            LinearLayout shell = Ui.row(this);
            shell.setGravity(Gravity.TOP);
            shell.setBackgroundColor(p.background);

            View rail = buildRail();
            shell.addView(rail, new LinearLayout.LayoutParams(
                    Ui.dp(this, 88), ViewGroup.LayoutParams.MATCH_PARENT));

            contentHost = new FrameLayout(this);
            shell.addView(contentHost, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
            root.addView(shell, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } else {
            LinearLayout shell = Ui.column(this);
            shell.setBackgroundColor(p.background);

            contentHost = new FrameLayout(this);
            shell.addView(contentHost, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

            if (screen == SCREEN_TABS) {
                shell.addView(buildBottomNav(), new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 72)));
            }
            root.addView(shell, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }

        View content;
        if (screen == SCREEN_BOOK) {
            BookScreen bookScreen = new BookScreen(this, currentBookId);
            content = bookScreen.build();
            if (pendingCoverBitmap != null && pendingCoverBookId != null
                    && pendingCoverBookId.equals(currentBookId)) {
                bookScreen.hideSharedCover();
                arriveSharedCover(bookScreen.sharedCoverView());
            } else {
                cancelCoverArrival();
            }
        } else if (screen == SCREEN_WORKBENCH) {
            content = new WorkbenchScreen(this, currentBookId, currentWorkbenchTab).build();
        } else {
            switch (currentTab) {
                case TAB_STATS:
                    content = new StatsScreen(this).build();
                    break;
                case TAB_SETTINGS:
                    content = new SettingsScreen(this, settingsPage).build();
                    break;
                default:
                    content = new HomeScreen(this).build();
                    break;
            }
        }

        boolean tabSwitch = screen == SCREEN_TABS && previousContent != null
                && !themeTransitionRendering;
        if (tabSwitch) {
            Motion.crossfade(contentHost, previousContent, content,
                    tabDirection != 0 ? tabDirection : Integer.compare(currentTab, lastRenderedTab));
        } else {
            contentHost.addView(content, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        lastRenderedTab = currentTab;
        previousTabScreen = screen == SCREEN_TABS;
        finishRenderTransition(contentHost);
        if (coverReturnArmed && returnSnapshotBitmap != null) {
            showSnapshotOverlay(returnSnapshotBitmap);
            returnSnapshotBitmap = null;
        }
        applySystemBars(p.background, !p.dark);
    }

    /**
     * Captures the outgoing screen before a push / pop navigation so the old
     * view can glide away while the destination settles in.
     */
    private void beginNavTransition(int direction) {
        pendingNavDirection = direction;
        if (pendingNavBitmap != null) {
            if (!pendingNavBitmap.isRecycled()) pendingNavBitmap.recycle();
            pendingNavBitmap = null;
        }
        if (Motion.reduced(this, Motion.FEATURE_SCREEN_TRANSITIONS)
                || themeTransitionRendering) return;
        pendingNavBitmap = captureScreen();
    }

    private void finishRenderTransition(View incoming) {
        final Bitmap snapshot = pendingNavBitmap;
        final int direction = pendingNavDirection;
        pendingNavBitmap = null;
        pendingNavDirection = 0;
        if (themeTransitionRendering) {
            if (snapshot != null && !snapshot.isRecycled()) snapshot.recycle();
            return;
        }
        if (snapshot == null && direction == 0) return;
        if (Motion.reduced(this, Motion.FEATURE_SCREEN_TRANSITIONS)) {
            if (snapshot != null && !snapshot.isRecycled()) snapshot.recycle();
            return;
        }
        int dir = direction != 0 ? direction : 1;
        if (incoming != null) {
            if (snapshot != null) {
                Motion.screenSlide(incoming, dir, 320L);
            } else {
                Motion.screenEnter(incoming, dir);
            }
        }
        if (snapshot == null || root == null) return;

        ImageView overlay = new ImageView(this);
        overlay.setImageBitmap(snapshot);
        overlay.setScaleType(ImageView.ScaleType.FIT_XY);
        overlay.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(overlay);
        navTransitionOverlay = overlay;
        navTransitionBitmap = snapshot;

        int width = root.getWidth() > 0 ? root.getWidth() : Ui.screenWidthPx(this);
        float exitX = (dir > 0 ? -1f : 1f) * Math.min(width * 0.20f, Ui.dp(this, 76));
        overlay.animate()
                .translationX(exitX)
                .alpha(0f)
                .setDuration(250L)
                .setInterpolator(Motion.EMPHASIZED_ACCELERATE)
                .withEndAction(() -> {
                    if (overlay.getParent() == root) root.removeView(overlay);
                    if (navTransitionOverlay == overlay) {
                        navTransitionOverlay = null;
                        navTransitionBitmap = null;
                    }
                    if (!snapshot.isRecycled()) snapshot.recycle();
                })
                .start();
    }

    private void cancelNavTransition() {
        if (navTransitionOverlay != null) {
            navTransitionOverlay.animate().cancel();
            if (navTransitionOverlay.getParent() instanceof ViewGroup) {
                ((ViewGroup) navTransitionOverlay.getParent()).removeView(navTransitionOverlay);
            }
            navTransitionOverlay = null;
        }
        if (navTransitionBitmap != null) {
            if (!navTransitionBitmap.isRecycled()) navTransitionBitmap.recycle();
            navTransitionBitmap = null;
        }
    }

    private View buildRail() {
        LinearLayout rail = Ui.column(this);
        rail.setBackgroundColor(p.surfaceLow);
        rail.setElevation(Ui.dp(this, 1f));
        rail.setGravity(Gravity.CENTER_HORIZONTAL);
        rail.setPadding(Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 12));

        FrameLayout badge = Widgets.logoBadge(this, p, 42);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(Ui.dp(this, 42), Ui.dp(this, 42));
        blp.bottomMargin = Ui.dp(this, 20);
        rail.addView(badge, blp);

        int activeTab = (screen == SCREEN_BOOK || screen == SCREEN_WORKBENCH)
                ? bookOriginTab : currentTab;
        rail.addView(railItem(R.drawable.ic_menu_book, "书架", TAB_HOME, activeTab == TAB_HOME));
        rail.addView(railItem(R.drawable.ic_bar_chart, "统计", TAB_STATS, activeTab == TAB_STATS));
        rail.addView(railItem(R.drawable.ic_settings, "设置", TAB_SETTINGS, activeTab == TAB_SETTINGS));

        rail.addView(Ui.spacer(this));

        TextView version = Ui.text(this, versionLabel(), 10, p.onSurfaceVariant, 600);
        rail.addView(version);
        return rail;
    }

    private View railItem(int iconRes, String label, int tab, boolean selected) {
        LinearLayout item = Ui.column(this);
        item.setGravity(Gravity.CENTER_HORIZONTAL);
        item.setPadding(Ui.dp(this, 4), Ui.dp(this, 6), Ui.dp(this, 4), Ui.dp(this, 8));
        item.setBackground(Ui.selectable(Color.TRANSPARENT, Ui.dp(this, 16), p.ripple));
        item.setClickable(true);
        item.setFocusable(true);
        Motion.pressScale(item, 0.94f);
        item.setOnClickListener(v -> showTab(tab));

        FrameLayout indicator = new FrameLayout(this);
        if (selected) {
            indicator.setBackground(Ui.gradient(p.primaryContainer,
                    Theme.blend(p.primaryContainer, p.primary, p.dark ? 0.14f : 0.10f),
                    Ui.dp(this, 16)));
            Motion.selectedPillIn(indicator);
        } else {
            indicator.setBackground(Ui.rounded(Color.TRANSPARENT, Ui.dp(this, 16)));
        }
        ImageView icon = new ImageView(this);
        icon.setImageResource(iconRes);
        icon.setColorFilter(selected ? p.onPrimaryContainer : p.onSurfaceVariant);
        icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        indicator.addView(icon, new FrameLayout.LayoutParams(
                Ui.dp(this, 22), Ui.dp(this, 22), Gravity.CENTER));
        item.addView(indicator, new LinearLayout.LayoutParams(Ui.dp(this, 56), Ui.dp(this, 32)));

        TextView tv = Ui.text(this, label, 11,
                selected ? p.primary : p.onSurfaceVariant, selected ? 700 : 500);
        LinearLayout.LayoutParams tlp = Ui.wrapWrap();
        tlp.topMargin = Ui.dp(this, 4);
        item.addView(tv, tlp);

        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ilp.bottomMargin = Ui.dp(this, 6);
        item.setLayoutParams(ilp);
        return item;
    }

    private View buildBottomNav() {
        LinearLayout wrap = Ui.column(this);
        wrap.setBackgroundColor(p.surfaceLow);
        wrap.setElevation(Ui.dp(this, 8f));

        View divider = new View(this);
        divider.setBackgroundColor(Theme.alpha(p.outlineVariant, 0.45f));
        wrap.addView(divider, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(this, 1))));

        LinearLayout row = Ui.row(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        wrap.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        row.addView(bottomItem(R.drawable.ic_menu_book, "书架", TAB_HOME, currentTab == TAB_HOME),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        row.addView(bottomItem(R.drawable.ic_bar_chart, "统计", TAB_STATS, currentTab == TAB_STATS),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        row.addView(bottomItem(R.drawable.ic_settings, "设置", TAB_SETTINGS, currentTab == TAB_SETTINGS),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        return wrap;
    }

    private View bottomItem(int iconRes, String label, int tab, boolean selected) {
        LinearLayout item = Ui.column(this);
        item.setGravity(Gravity.CENTER);
        item.setBackground(Ui.selectable(Color.TRANSPARENT, Ui.dp(this, 20), p.ripple));
        item.setClickable(true);
        item.setFocusable(true);
        Motion.pressScale(item, 0.96f);
        item.setOnClickListener(v -> showTab(tab));

        FrameLayout indicator = new FrameLayout(this);
        if (selected) {
            indicator.setBackground(Ui.gradient(p.primaryContainer,
                    Theme.blend(p.primaryContainer, p.primary, p.dark ? 0.14f : 0.10f),
                    Ui.dp(this, 16)));
            Motion.selectedPillIn(indicator);
        } else {
            indicator.setBackground(Ui.rounded(Color.TRANSPARENT, Ui.dp(this, 16)));
        }
        ImageView icon = new ImageView(this);
        icon.setImageResource(iconRes);
        icon.setColorFilter(selected ? p.onPrimaryContainer : p.onSurfaceVariant);
        icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        indicator.addView(icon, new FrameLayout.LayoutParams(
                Ui.dp(this, 22), Ui.dp(this, 22), Gravity.CENTER));
        item.addView(indicator, new LinearLayout.LayoutParams(Ui.dp(this, 62), Ui.dp(this, 30)));

        TextView tv = Ui.text(this, label, 11,
                selected ? p.primary : p.onSurfaceVariant, selected ? 700 : 500);
        LinearLayout.LayoutParams tlp = Ui.wrapWrap();
        tlp.topMargin = Ui.dp(this, 3);
        item.addView(tv, tlp);
        return item;
    }

    // --------------------------------------------------------- Public routing

    public Store store() {
        return store;
    }

    public Theme.Palette palette() {
        return p;
    }

    /** Applies the persisted master + per-category motion switches. */
    private void syncMotionPreferences() {
        Motion.setAnimationsEnabled(store.isAnimationsEnabled());
        int count = Math.min(Motion.FEATURE_COUNT, store.getMotionFeatureCount());
        for (int i = 0; i < count; i++) {
            Motion.setFeatureEnabled(i, store.isMotionFeatureEnabled(i));
        }
    }

    public String versionName() {
        try {
            String name = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            if (name != null && !name.isEmpty()) return name;
        } catch (Exception ignored) {
            // Fall through to the release label.
        }
        return "1.5.0";
    }

    private String versionLabel() {
        return "v" + versionName();
    }

    /**
     * Lets the user restore a backup from 下载/墨笺 (the app's own export
     * folder) or pick a JSON file from anywhere through the system picker.
     */
    public void pickBackupFile() {
        List<Store.BackupEntry> backups = store.listBackups();
        if (!backups.isEmpty()) {
            showBackupChooser(backups);
        } else {
            launchBackupDocumentPicker();
        }
    }

    private void launchBackupDocumentPicker() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES,
                new String[]{"application/json", "text/plain", "application/octet-stream"});
        try {
            startActivityForResult(intent, REQ_IMPORT_BACKUP);
        } catch (ActivityNotFoundException e) {
            snack("系统文件选择器不可用");
        }
    }

    private void showBackupChooser(final List<Store.BackupEntry> backups) {
        LinearLayout content = Ui.column(this);
        content.setPadding(Ui.dp(this, 22), Ui.dp(this, 4), Ui.dp(this, 22), Ui.dp(this, 20));
        content.addView(Ui.serif(this, "从备份恢复", 22, p.onSurface, 700), Ui.matchWrap());
        TextView sub = Ui.text(this, "选择「下载/墨笺」中的备份文件，或从其他位置选择。",
                13, p.onSurfaceVariant, 500);
        LinearLayout.LayoutParams slp = Ui.matchWrap();
        slp.topMargin = Ui.dp(this, 4);
        content.addView(sub, slp);

        final Dialog[] holder = new Dialog[1];
        int limit = Math.min(backups.size(), 6);
        for (int i = 0; i < limit; i++) {
            final Store.BackupEntry entry = backups.get(i);
            LinearLayout row = Ui.row(this);
            row.setPadding(Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10));
            row.setBackground(Ui.selectable(Color.TRANSPARENT, Ui.dp(this, 16), p.ripple));
            row.setClickable(true);
            row.setFocusable(true);
            row.setOnClickListener(v -> {
                if (holder[0] != null) holder[0].dismiss();
                readAndConfirmBackup(entry);
            });

            FrameLayout iconBox = new FrameLayout(this);
            iconBox.setBackground(Ui.rounded(p.tertiaryContainer, Ui.dp(this, 999)));
            iconBox.addView(Widgets.icon(this, R.drawable.ic_restore, p.onTertiaryContainer, 18),
                    new FrameLayout.LayoutParams(Ui.dp(this, 18), Ui.dp(this, 18), Gravity.CENTER));
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                    Ui.dp(this, 38), Ui.dp(this, 38));
            ilp.setMarginEnd(Ui.dp(this, 12));
            row.addView(iconBox, ilp);

            LinearLayout texts = Ui.column(this);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            TextView name = Ui.text(this, entry.name, 14, p.onSurface, 600);
            name.setSingleLine(true);
            name.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
            TextView meta = Ui.text(this, Ui.formatRelativeTime(entry.modifiedAt) + " · "
                    + formatFileSize(entry.size), 11, p.onSurfaceVariant, 500);
            LinearLayout.LayoutParams mlp = Ui.wrapWrap();
            mlp.topMargin = Ui.dp(this, 2);
            texts.addView(name, Ui.matchWrap());
            texts.addView(meta, mlp);
            row.addView(texts, tlp);

            ImageView chevron = Widgets.icon(this, R.drawable.ic_chevron_right, p.outline, 18);
            LinearLayout.LayoutParams chlp = new LinearLayout.LayoutParams(
                    Ui.dp(this, 18), Ui.dp(this, 18));
            chlp.setMarginStart(Ui.dp(this, 8));
            row.addView(chevron, chlp);

            LinearLayout.LayoutParams rlp = Ui.matchWrap();
            if (i > 0) rlp.topMargin = Ui.dp(this, 4);
            content.addView(row, rlp);
        }

        LinearLayout other = Widgets.buttonOutlined(this, p, "选择其他文件…",
                R.drawable.ic_restore);
        other.setOnClickListener(v -> {
            if (holder[0] != null) holder[0].dismiss();
            launchBackupDocumentPicker();
        });
        LinearLayout.LayoutParams olp = Ui.matchWrap();
        olp.topMargin = Ui.dp(this, 14);
        content.addView(other, olp);

        holder[0] = showSheet(content);
    }

    private void readAndConfirmBackup(Store.BackupEntry entry) {
        try {
            confirmBackupImport(store.readBackup(entry));
        } catch (Exception e) {
            snack("读取备份失败：" + safeMessage(e));
        }
    }

    private static String formatFileSize(long bytes) {
        long safe = Math.max(0, bytes);
        if (safe < 1024) return safe + " B";
        if (safe < 1024 * 1024) {
            return String.format(java.util.Locale.CHINA, "%.1f KB", safe / 1024f);
        }
        return String.format(java.util.Locale.CHINA, "%.1f MB", safe / (1024f * 1024f));
    }

    public void openBook(String bookId) {
        openBook(bookId, null);
    }

    /**
     * Opens the book detail. When {@code coverSource} is given (the tapped
     * cover), its pixels fly from the card into the detail header as a
     * shared-element transition.
     */
    public void openBook(String bookId, View coverSource) {
        if (store.findBook(bookId) == null) return;
        boolean returning = screen == SCREEN_EDITOR || screen == SCREEN_WORKBENCH;
        boolean coverFlight = coverSource != null
                && !Motion.reduced(this, Motion.FEATURE_COVER_FLIGHT);
        if (returning) {
            beginNavTransition(-1);
        } else if (!coverFlight) {
            beginNavTransition(1);
        }
        if (currentEditor != null) {
            currentEditor.saveNow();
            currentEditor = null;
        }
        prepareCoverFlight(bookId, coverSource);
        if (screen == SCREEN_TABS) bookOriginTab = currentTab;
        screen = SCREEN_BOOK;
        currentBookId = bookId;
        currentChapterId = null;
        editorFromWorkbench = false;
        render();
    }

    private void prepareCoverFlight(String bookId, View coverSource) {
        cancelCoverArrival();
        if (coverSource == null || Motion.reduced(this, Motion.FEATURE_COVER_FLIGHT)) return;
        Bitmap bitmap = captureView(coverSource);
        Rect bounds = viewBoundsInRoot(coverSource);
        if (bitmap == null || bounds == null) {
            if (bitmap != null) bitmap.recycle();
            return;
        }
        pendingCoverBitmap = bitmap;
        pendingCoverBounds = bounds;
        pendingCoverBookId = bookId;
        coverArrivalArmed = true;
    }

    public void openEditor(String bookId, String chapterId) {
        boolean keepWorkbench = currentEditor != null && editorFromWorkbench;
        openEditorInternal(bookId, chapterId, keepWorkbench);
    }

    /** Opens the single-column editor from the book workbench; back returns to the workbench. */
    public void openEditorFromWorkbench(String bookId, String chapterId) {
        openEditorInternal(bookId, chapterId, true);
    }

    private void openEditorInternal(String bookId, String chapterId, boolean fromWorkbench) {
        Book b = store.findBook(bookId);
        Chapter c = b == null ? null : b.findChapter(chapterId);
        if (c == null) return;
        beginNavTransition(1);
        if (currentEditor != null) {
            currentEditor.saveNow();
            currentEditor = null;
        }
        screen = SCREEN_EDITOR;
        currentBookId = bookId;
        currentChapterId = chapterId;
        editorFromWorkbench = fromWorkbench;
        store.setLastOpened(bookId, chapterId);
        render();
    }

    public boolean isEditorFromWorkbench() {
        return editorFromWorkbench;
    }

    /** Leaves the editor and returns to the book workbench it was opened from. */
    public void closeEditorToWorkbench() {
        beginNavTransition(-1);
        if (currentEditor != null) {
            currentEditor.saveNow();
            currentEditor = null;
        }
        screen = SCREEN_WORKBENCH;
        currentChapterId = null;
        editorFromWorkbench = false;
        render();
    }

    /** Opens the per-book workbench at 大纲 / 设定 / 统计·版本. */
    public void openWorkbench(String bookId, int tab) {
        if (store.findBook(bookId) == null) return;
        int nextTab = tab == WorkbenchScreen.TAB_SETTINGS
                || tab == WorkbenchScreen.TAB_STATS ? tab : WorkbenchScreen.TAB_OUTLINE;
        int direction = 1;
        if (screen == SCREEN_WORKBENCH) {
            direction = nextTab >= currentWorkbenchTab ? 1 : -1;
        }
        beginNavTransition(direction);
        if (currentEditor != null) {
            currentEditor.saveNow();
            currentEditor = null;
        }
        screen = SCREEN_WORKBENCH;
        currentBookId = bookId;
        currentChapterId = null;
        currentWorkbenchTab = nextTab;
        editorFromWorkbench = false;
        render();
    }

    public void showTab(int tab) {
        if (screen != SCREEN_TABS) beginNavTransition(-1);
        pendingTabDirection = 0;
        if (currentEditor != null) {
            currentEditor.saveNow();
            currentEditor = null;
        }
        screen = SCREEN_TABS;
        currentTab = tab;
        settingsPage = SettingsScreen.PAGE_ROOT;
        currentBookId = null;
        currentChapterId = null;
        editorFromWorkbench = false;
        render();
    }

    /** Opens one of the focused settings detail pages while keeping the Settings tab. */
    public void openSettingsPage(int page) {
        pendingTabDirection = 1;
        settingsPage = page;
        render();
    }

    /** Returns from a settings detail page, or back to the shelf from the root. */
    public void closeSettingsPage() {
        if (settingsPage == SettingsScreen.PAGE_ROOT) {
            showTab(TAB_HOME);
            return;
        }
        pendingTabDirection = -1;
        settingsPage = SettingsScreen.PAGE_ROOT;
        render();
    }

    /** Leaves the book detail view and returns to the top-level tab it was opened from. */
    public void closeBook() {
        if (currentEditor != null) {
            currentEditor.saveNow();
            currentEditor = null;
        }
        prepareCoverReturn();
        if (!coverReturnArmed) beginNavTransition(-1);
        screen = SCREEN_TABS;
        currentTab = bookOriginTab;
        currentBookId = null;
        currentChapterId = null;
        editorFromWorkbench = false;
        render();
        playCoverReturn();
    }

    /**
     * Captures the detail header cover plus a snapshot of the outgoing screen
     * so the cover can fly back to its card on the shelf.
     */
    private void prepareCoverReturn() {
        cancelCoverReturn();
        if (screen != SCREEN_BOOK || Motion.reduced(this, Motion.FEATURE_COVER_FLIGHT)) return;
        View cover = findSharedCoverIn(root);
        if (cover == null) return;
        Bitmap coverBitmap = captureView(cover);
        Rect start = viewBoundsInRoot(cover);
        Bitmap snapshot = captureScreen();
        if (coverBitmap == null || start == null || snapshot == null) {
            if (coverBitmap != null) coverBitmap.recycle();
            if (snapshot != null) snapshot.recycle();
            return;
        }
        returnCoverBitmap = coverBitmap;
        returnSnapshotBitmap = snapshot;
        returnCoverStartBounds = start;
        returnCoverBookId = currentBookId;
        coverReturnArmed = true;
    }

    private void playCoverReturn() {
        coverReturnArmed = false;
        if (returnCoverBitmap == null || returnCoverBookId == null) {
            dismissSnapshotOverlay(true);
            return;
        }
        final Bitmap coverBitmap = returnCoverBitmap;
        final Rect start = returnCoverStartBounds;
        final String bookId = returnCoverBookId;
        returnCoverBitmap = null;
        returnCoverStartBounds = null;
        returnCoverBookId = null;

        View destination = findCoverForBookIn(root, bookId);
        Rect end = destination == null ? null : viewBoundsInRoot(destination);
        boolean destinationVisible = end != null && destination.isShown()
                && end.bottom > 0 && end.top < root.getHeight()
                && end.right > 0 && end.left < root.getWidth();
        if (!destinationVisible) {
            dismissSnapshotOverlay(true);
            coverBitmap.recycle();
            return;
        }
        destination.setAlpha(0f);
        destination.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                destination.getViewTreeObserver().removeOnPreDrawListener(this);
                Rect end = viewBoundsInRoot(destination);
                if (end == null) {
                    destination.setAlpha(1f);
                    dismissSnapshotOverlay(true);
                    coverBitmap.recycle();
                    return true;
                }
                ImageView flyer = new ImageView(MainActivity.this);
                flyer.setImageBitmap(coverBitmap);
                flyer.setScaleType(ImageView.ScaleType.FIT_XY);
                flyer.setPivotX(0f);
                flyer.setPivotY(0f);
                FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(start.width(), start.height());
                lp.leftMargin = start.left;
                lp.topMargin = start.top;
                root.addView(flyer, lp);
                transitionOverlay = flyer;
                transitionBitmap = coverBitmap;
                flyer.animate()
                        .x(end.left)
                        .y(end.top)
                        .scaleX(end.width() / (float) start.width())
                        .scaleY(end.height() / (float) start.height())
                        .setDuration(COVER_RETURN_FLIGHT_MS)
                        .setInterpolator(Motion.EMPHASIZED_DECELERATE)
                        .withEndAction(() -> {
                            destination.setAlpha(1f);
                            if (flyer.getParent() == root) root.removeView(flyer);
                            if (transitionOverlay == flyer) {
                                transitionOverlay = null;
                                transitionBitmap = null;
                            }
                            if (!coverBitmap.isRecycled()) coverBitmap.recycle();
                            dismissSnapshotOverlay(true);
                        })
                        .start();
                return true;
            }
        });
        root.invalidate();
    }

    public void showHome() {
        showTab(TAB_HOME);
    }

    public void refreshCurrent() {
        render();
    }

    public void applyThemeChange() {
        if (root == null) return;
        Theme.Palette next = Theme.current(this, store.getThemeMode(), store.getColorScheme());
        // "跟随系统" and the matching explicit mode share a palette. Let the
        // selection pill glide without needlessly rebuilding the screen.
        if (next.dark == p.dark && next.scheme == p.scheme) return;

        if (Motion.reduced(this, Motion.FEATURE_THEME_TRANSITIONS)) {
            cancelPendingThemeTransition();
            // Theme transitions are off: rebuild immediately without also
            // letting the content-tab crossfade animate the palette swap.
            themeTransitionRendering = true;
            try {
                render();
            } finally {
                themeTransitionRendering = false;
            }
            return;
        }

        cancelPendingThemeTransition();
        final int token = themeTransitionToken;
        pendingThemeTransition = () -> {
            pendingThemeTransition = null;
            if (token != themeTransitionToken || root == null) return;
            performThemeTransition();
        };
        root.postDelayed(pendingThemeTransition, THEME_PILL_LEAD_MS);
    }

    private void performThemeTransition() {
        if (Motion.reduced(this, Motion.FEATURE_THEME_TRANSITIONS)) {
            themeTransitionRendering = true;
            try {
                render();
            } finally {
                themeTransitionRendering = false;
            }
            return;
        }
        clearThemeOverlay();
        Bitmap snapshot = captureScreen();
        themeTransitionRendering = true;
        try {
            render();
        } finally {
            themeTransitionRendering = false;
        }
        if (snapshot != null && root != null) {
            crossfadeTheme(snapshot);
        } else if (snapshot != null) {
            snapshot.recycle();
        }
    }

    private Bitmap captureScreen() {
        if (root == null) return null;
        int width = root.getWidth();
        int height = root.getHeight();
        if (width <= 0 || height <= 0) return null;
        try {
            Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bitmap);
            root.draw(canvas);
            return bitmap;
        } catch (RuntimeException | OutOfMemoryError e) {
            return null;
        }
    }

    private void crossfadeTheme(final Bitmap snapshot) {
        final ImageView overlay = new ImageView(this);
        overlay.setImageBitmap(snapshot);
        overlay.setScaleType(ImageView.ScaleType.FIT_XY);
        overlay.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(overlay);
        themeSnapshotOverlay = overlay;
        themeSnapshotBitmap = snapshot;
        overlay.setAlpha(1f);
        overlay.animate()
                .alpha(0f)
                .setDuration(THEME_FADE_MS)
                .setInterpolator(new DecelerateInterpolator(1.4f))
                .withEndAction(() -> {
                    if (themeSnapshotOverlay == overlay) {
                        if (overlay.getParent() == root) root.removeView(overlay);
                        themeSnapshotOverlay = null;
                    }
                    if (themeSnapshotBitmap == snapshot) {
                        themeSnapshotBitmap = null;
                    }
                    if (!snapshot.isRecycled()) snapshot.recycle();
                })
                .start();
    }

    private void cancelPendingThemeTransition() {
        if (pendingThemeTransition != null && root != null) {
            root.removeCallbacks(pendingThemeTransition);
        }
        pendingThemeTransition = null;
        themeTransitionToken++;
    }

    private void clearThemeOverlay() {
        if (themeSnapshotOverlay != null) {
            themeSnapshotOverlay.animate().cancel();
            if (root != null && themeSnapshotOverlay.getParent() == root) {
                root.removeView(themeSnapshotOverlay);
            }
            themeSnapshotOverlay = null;
        }
        if (themeSnapshotBitmap != null) {
            if (!themeSnapshotBitmap.isRecycled()) themeSnapshotBitmap.recycle();
            themeSnapshotBitmap = null;
        }
    }

    // ------------------------------------------------- Shared element flight

    /** Flies the captured card cover into the detail header cover. */
    private void arriveSharedCover(final View destination) {
        coverArrivalArmed = false;
        final Bitmap bitmap = pendingCoverBitmap;
        final Rect start = pendingCoverBounds;
        pendingCoverBitmap = null;
        pendingCoverBounds = null;
        pendingCoverBookId = null;
        if (destination == null || bitmap == null || start == null) {
            if (bitmap != null && !bitmap.isRecycled()) bitmap.recycle();
            if (destination != null) destination.setAlpha(1f);
            return;
        }
        destination.setAlpha(0f);
        destination.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                destination.getViewTreeObserver().removeOnPreDrawListener(this);
                Rect end = viewBoundsInRoot(destination);
                if (end == null || start.width() <= 0 || start.height() <= 0) {
                    destination.setAlpha(1f);
                    if (!bitmap.isRecycled()) bitmap.recycle();
                    return true;
                }
                final ImageView flyer = new ImageView(MainActivity.this);
                flyer.setImageBitmap(bitmap);
                flyer.setScaleType(ImageView.ScaleType.FIT_XY);
                flyer.setPivotX(0f);
                flyer.setPivotY(0f);
                FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(start.width(), start.height());
                lp.leftMargin = start.left;
                lp.topMargin = start.top;
                root.addView(flyer, lp);
                transitionOverlay = flyer;
                transitionBitmap = bitmap;
                flyer.animate()
                        .x(end.left)
                        .y(end.top)
                        .scaleX(end.width() / (float) start.width())
                        .scaleY(end.height() / (float) start.height())
                        .setDuration(COVER_FLIGHT_MS)
                        .setInterpolator(Motion.EMPHASIZED_DECELERATE)
                        .withEndAction(() -> {
                            destination.setAlpha(1f);
                            if (flyer.getParent() == root) root.removeView(flyer);
                            if (transitionOverlay == flyer) {
                                transitionOverlay = null;
                                transitionBitmap = null;
                            }
                            if (!bitmap.isRecycled()) bitmap.recycle();
                        })
                        .start();
                return true;
            }
        });
        root.invalidate();
    }

    private void cancelCoverArrival() {
        coverArrivalArmed = false;
        if (pendingCoverBitmap != null) {
            if (!pendingCoverBitmap.isRecycled()) pendingCoverBitmap.recycle();
            pendingCoverBitmap = null;
            pendingCoverBounds = null;
            pendingCoverBookId = null;
        }
        if (transitionOverlay != null) {
            transitionOverlay.animate().cancel();
            if (transitionOverlay.getParent() == root) root.removeView(transitionOverlay);
            transitionOverlay = null;
        }
        if (transitionBitmap != null) {
            if (!transitionBitmap.isRecycled()) transitionBitmap.recycle();
            transitionBitmap = null;
        }
    }

    private void cancelCoverReturn() {
        coverReturnArmed = false;
        if (returnCoverBitmap != null) {
            if (!returnCoverBitmap.isRecycled()) returnCoverBitmap.recycle();
            returnCoverBitmap = null;
        }
        if (returnSnapshotBitmap != null) {
            if (!returnSnapshotBitmap.isRecycled()) returnSnapshotBitmap.recycle();
            returnSnapshotBitmap = null;
        }
        returnCoverStartBounds = null;
        returnCoverBookId = null;
    }

    private void cancelCoverTransition() {
        cancelCoverArrival();
        cancelCoverReturn();
    }

    private Bitmap captureView(View v) {
        if (v == null || v.getWidth() <= 0 || v.getHeight() <= 0) return null;
        try {
            Bitmap bitmap = Bitmap.createBitmap(v.getWidth(), v.getHeight(), Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bitmap);
            v.draw(canvas);
            return bitmap;
        } catch (RuntimeException | OutOfMemoryError e) {
            return null;
        }
    }

    private Rect viewBoundsInRoot(View v) {
        if (root == null || v == null || v.getWidth() <= 0 || v.getHeight() <= 0) return null;
        int[] rootLoc = new int[2];
        int[] viewLoc = new int[2];
        root.getLocationOnScreen(rootLoc);
        v.getLocationOnScreen(viewLoc);
        return new Rect(viewLoc[0] - rootLoc[0], viewLoc[1] - rootLoc[1],
                viewLoc[0] - rootLoc[0] + v.getWidth(), viewLoc[1] - rootLoc[1] + v.getHeight());
    }

    private View findSharedCoverIn(View node) {
        if (node instanceof CoverView && node.getAlpha() > 0.5f && node.isShown()) {
            return node;
        }
        if (node instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) node;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findSharedCoverIn(group.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    private View findCoverForBookIn(View node, String bookId) {
        if (node instanceof CoverView && bookId.equals(node.getTag(R.id.mojian_cover_book_id))) {
            return node;
        }
        if (node instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) node;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findCoverForBookIn(group.getChildAt(i), bookId);
                if (found != null) return found;
            }
        }
        return null;
    }

    /** Full-screen snapshot used while a returning cover flies home. */
    private void showSnapshotOverlay(Bitmap snapshot) {
        clearThemeOverlay();
        ImageView overlay = new ImageView(this);
        overlay.setImageBitmap(snapshot);
        overlay.setScaleType(ImageView.ScaleType.FIT_XY);
        overlay.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(overlay);
        themeSnapshotOverlay = overlay;
        themeSnapshotBitmap = snapshot;
    }

    private void dismissSnapshotOverlay(boolean fade) {
        if (themeSnapshotOverlay == null) return;
        final ImageView overlay = (ImageView) themeSnapshotOverlay;
        final Bitmap bitmap = themeSnapshotBitmap;
        themeSnapshotOverlay = null;
        themeSnapshotBitmap = null;
        if (!fade || Motion.reduced(this, Motion.FEATURE_COVER_FLIGHT)) {
            overlay.animate().cancel();
            if (overlay.getParent() == root) root.removeView(overlay);
            if (bitmap != null && !bitmap.isRecycled()) bitmap.recycle();
            return;
        }
        overlay.animate()
                .alpha(0f)
                .setDuration(200L)
                .setInterpolator(Motion.EMPHASIZED_ACCELERATE)
                .withEndAction(() -> {
                    if (overlay.getParent() == root) root.removeView(overlay);
                    if (bitmap != null && !bitmap.isRecycled()) bitmap.recycle();
                })
                .start();
    }

    public void applyEditorSystemBars(int color, boolean lightBackground) {
        applySystemBars(color, lightBackground);
    }

    private void applySystemBars(int color, boolean darkIcons) {
        Window w = getWindow();
        w.setStatusBarColor(color);
        w.setNavigationBarColor(color);
        View decor = w.getDecorView();
        int flags = decor.getSystemUiVisibility();
        flags &= ~(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        if (darkIcons) {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        decor.setSystemUiVisibility(flags);
    }

    // --------------------------------------------------------- UI callbacks

    public void snack(String message) {
        if (root == null || message == null || message.isEmpty()) return;
        if (activeSnackbar != null && activeSnackbar.getParent() == root) {
            root.removeView(activeSnackbar);
        }
        final int token = ++snackToken;
        TextView tv = Ui.text(this, message, 14, p.inverseOnSurface, 600);
        tv.setPadding(Ui.dp(this, 18), Ui.dp(this, 12), Ui.dp(this, 18), Ui.dp(this, 12));
        tv.setBackground(Ui.rounded(p.inverseSurface, Ui.dp(this, 14)));
        tv.setElevation(Ui.dp(this, 6));
        tv.setMaxWidth(Math.min(Ui.dp(this, 560), Ui.screenWidthPx(this) - Ui.dp(this, 48)));

        int bottomMargin;
        if (screen == SCREEN_EDITOR) bottomMargin = Ui.dp(this, 104);
        else if (useRail) bottomMargin = Ui.dp(this, 28);
        else if (screen == SCREEN_TABS) bottomMargin = Ui.dp(this, 88);
        else bottomMargin = Ui.dp(this, 24);

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        lp.setMargins(Ui.dp(this, 16), 0, Ui.dp(this, 16), bottomMargin);
        root.addView(tv, lp);
        activeSnackbar = tv;
        if (Motion.reduced(this, Motion.FEATURE_SNACKBAR)) {
            tv.setAlpha(1f);
            tv.setTranslationY(0f);
        } else {
            tv.setAlpha(0f);
            tv.setTranslationY(Ui.dp(this, 18));
            tv.animate().alpha(1f).translationY(0f).setDuration(180).start();
        }
        tv.postDelayed(() -> {
            if (token != snackToken) return;
            if (Motion.reduced(this, Motion.FEATURE_SNACKBAR)) {
                if (tv.getParent() == root) root.removeView(tv);
                if (activeSnackbar == tv) activeSnackbar = null;
                return;
            }
            tv.animate().alpha(0f).translationY(Ui.dp(this, 12)).setDuration(180)
                    .withEndAction(() -> {
                        if (tv.getParent() == root) root.removeView(tv);
                        if (activeSnackbar == tv) activeSnackbar = null;
                    }).start();
        }, 2600);
    }

    public void showConfirm(String title, String message, String confirmLabel,
                            boolean destructive, Runnable onConfirm) {
        Widgets.showConfirm(this, p, title, message, confirmLabel, destructive, onConfirm);
    }

    public void showInput(String title, String hint, String initial, String confirmLabel,
                          Consumer<String> onResult) {
        Widgets.showInput(this, p, title, hint, initial, confirmLabel, onResult);
    }

    public void showActions(String title, String[] labels, int[] icons,
                            int destructiveIndex, IntConsumer onAction) {
        Widgets.showActions(this, p, title, labels, icons, destructiveIndex, onAction);
    }

    public Dialog showSheet(View content) {
        return Widgets.showSheet(this, p, content);
    }
}
