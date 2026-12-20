package com.mojian.writer;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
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
import com.mojian.writer.ui.EditorScreen;
import com.mojian.writer.ui.HomeScreen;
import com.mojian.writer.ui.SettingsScreen;
import com.mojian.writer.ui.StatsScreen;
import com.mojian.writer.ui.Theme;
import com.mojian.writer.ui.Ui;
import com.mojian.writer.ui.Widgets;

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

    private static final String STATE_TAB = "tab";
    private static final String STATE_SCREEN = "screen";
    private static final String STATE_BOOK = "book";
    private static final String STATE_CHAPTER = "chapter";

    /** Let the segmented-control pill start gliding before the theme dissolves. */
    private static final long THEME_PILL_LEAD_MS = 150L;
    private static final long THEME_FADE_MS = 300L;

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
    private int screen = SCREEN_TABS;
    private String currentBookId;
    private String currentChapterId;
    private int bookOriginTab = TAB_HOME;

    private boolean useRail;
    private boolean twoPane;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        store = new Store(this);
        p = Theme.current(this, store.getThemeMode());
        useRail = Ui.useRail(this);
        twoPane = Ui.twoPane(this);

        if (savedInstanceState != null) {
            currentTab = savedInstanceState.getInt(STATE_TAB, TAB_HOME);
            screen = savedInstanceState.getInt(STATE_SCREEN, SCREEN_TABS);
            currentBookId = savedInstanceState.getString(STATE_BOOK);
            currentChapterId = savedInstanceState.getString(STATE_CHAPTER);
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
        } else if (screen == SCREEN_BOOK) {
            if (store.findBook(currentBookId) == null) {
                screen = SCREEN_TABS;
                currentTab = TAB_HOME;
                currentBookId = null;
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
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (currentEditor != null) {
            currentEditor.handleBack();
            return;
        }
        if (screen == SCREEN_BOOK) {
            closeBook();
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
        if (!themeTransitionRendering) {
            cancelPendingThemeTransition();
            clearThemeOverlay();
        }
        root.removeAllViews();
        activeSnackbar = null;
        currentEditor = null;

        useRail = Ui.useRail(this);
        twoPane = Ui.twoPane(this);
        p = Theme.current(this, store.getThemeMode());
        validateRoute();

        if (screen == SCREEN_EDITOR) {
            currentEditor = new EditorScreen(this, currentBookId, currentChapterId);
            View editorView = currentEditor.build();
            root.addView(editorView, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            applySystemBars(currentEditor.getEditorBackground(), currentEditor.getEditorLightBackground());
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
            content = new BookScreen(this, currentBookId).build();
        } else {
            switch (currentTab) {
                case TAB_STATS:
                    content = new StatsScreen(this).build();
                    break;
                case TAB_SETTINGS:
                    content = new SettingsScreen(this).build();
                    break;
                default:
                    content = new HomeScreen(this).build();
                    break;
            }
        }
        contentHost.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        applySystemBars(p.background, !p.dark);
    }

    private View buildRail() {
        LinearLayout rail = Ui.column(this);
        rail.setBackgroundColor(p.surfaceLow);
        rail.setGravity(Gravity.CENTER_HORIZONTAL);
        rail.setPadding(Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 12));

        FrameLayout badge = Widgets.logoBadge(this, p, 42);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(Ui.dp(this, 42), Ui.dp(this, 42));
        blp.bottomMargin = Ui.dp(this, 20);
        rail.addView(badge, blp);

        int activeTab = screen == SCREEN_BOOK ? TAB_HOME : currentTab;
        rail.addView(railItem(R.drawable.ic_menu_book, "书架", TAB_HOME, activeTab == TAB_HOME));
        rail.addView(railItem(R.drawable.ic_bar_chart, "统计", TAB_STATS, activeTab == TAB_STATS));
        rail.addView(railItem(R.drawable.ic_settings, "设置", TAB_SETTINGS, activeTab == TAB_SETTINGS));

        rail.addView(Ui.spacer(this));

        TextView version = Ui.text(this, "v1.1", 10, p.outline, 600);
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
        item.setOnClickListener(v -> showTab(tab));

        FrameLayout indicator = new FrameLayout(this);
        indicator.setBackground(Ui.rounded(selected ? p.primaryContainer : Color.TRANSPARENT,
                Ui.dp(this, 16)));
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

        View divider = new View(this);
        divider.setBackgroundColor(Theme.alpha(p.outlineVariant, 0.55f));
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
        item.setOnClickListener(v -> showTab(tab));

        FrameLayout indicator = new FrameLayout(this);
        indicator.setBackground(Ui.rounded(selected ? p.primaryContainer : Color.TRANSPARENT,
                Ui.dp(this, 16)));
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

    public void openBook(String bookId) {
        if (store.findBook(bookId) == null) return;
        if (currentEditor != null) {
            currentEditor.saveNow();
            currentEditor = null;
        }
        if (screen == SCREEN_TABS) bookOriginTab = currentTab;
        screen = SCREEN_BOOK;
        currentBookId = bookId;
        currentChapterId = null;
        render();
    }

    public void openEditor(String bookId, String chapterId) {
        Book b = store.findBook(bookId);
        Chapter c = b == null ? null : b.findChapter(chapterId);
        if (c == null) return;
        if (currentEditor != null) {
            currentEditor.saveNow();
            currentEditor = null;
        }
        screen = SCREEN_EDITOR;
        currentBookId = bookId;
        currentChapterId = chapterId;
        store.setLastOpened(bookId, chapterId);
        render();
    }

    public void showTab(int tab) {
        if (currentEditor != null) {
            currentEditor.saveNow();
            currentEditor = null;
        }
        screen = SCREEN_TABS;
        currentTab = tab;
        currentBookId = null;
        currentChapterId = null;
        render();
    }

    /** Leaves the book detail view and returns to the top-level tab it was opened from. */
    public void closeBook() {
        if (currentEditor != null) {
            currentEditor.saveNow();
            currentEditor = null;
        }
        screen = SCREEN_TABS;
        currentTab = bookOriginTab;
        currentBookId = null;
        currentChapterId = null;
        render();
    }

    public void showHome() {
        showTab(TAB_HOME);
    }

    public void refreshCurrent() {
        render();
    }

    public void applyThemeChange() {
        if (root == null) return;
        Theme.Palette next = Theme.current(this, store.getThemeMode());
        // "跟随系统" and the matching explicit mode share a palette. Let the
        // selection pill glide without needlessly rebuilding the screen.
        if (next.dark == p.dark) return;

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
        if (screen == SCREEN_EDITOR) bottomMargin = Ui.dp(this, 80);
        else if (useRail) bottomMargin = Ui.dp(this, 28);
        else if (screen == SCREEN_TABS) bottomMargin = Ui.dp(this, 88);
        else bottomMargin = Ui.dp(this, 24);

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        lp.setMargins(Ui.dp(this, 16), 0, Ui.dp(this, 16), bottomMargin);
        root.addView(tv, lp);
        activeSnackbar = tv;
        tv.setAlpha(0f);
        tv.setTranslationY(Ui.dp(this, 18));
        tv.animate().alpha(1f).translationY(0f).setDuration(180).start();
        tv.postDelayed(() -> {
            if (token != snackToken) return;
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
