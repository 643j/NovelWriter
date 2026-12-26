package com.mojian.writer.ui;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.MotionEvent;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.Interpolator;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.mojian.writer.R;
import com.mojian.writer.model.Book;
import com.mojian.writer.model.SettingItem;

import java.util.function.Consumer;
import java.util.function.IntConsumer;

/** Reusable Material Design 3 style widgets built on framework views. */
public final class Widgets {
    private Widgets() {}

    /**
     * ScrollView that wraps its content up to a maximum height instead of
     * reserving blank space when there are only a few rows. Also respects a
     * tighter parent bound (for example when the IME resizes the window).
     */
    public static class MaxHeightScrollView extends ScrollView {
        private int maxHeightPx = Integer.MAX_VALUE;

        public MaxHeightScrollView(Context c) {
            super(c);
            setOverScrollMode(View.OVER_SCROLL_NEVER);
        }

        public void setMaxHeight(int maxHeightPx) {
            this.maxHeightPx = Math.max(1, maxHeightPx);
            requestLayout();
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            if (maxHeightPx != Integer.MAX_VALUE) {
                int mode = MeasureSpec.getMode(heightMeasureSpec);
                int size = MeasureSpec.getSize(heightMeasureSpec);
                if (mode == MeasureSpec.EXACTLY) {
                    if (size > maxHeightPx) {
                        heightMeasureSpec = MeasureSpec.makeMeasureSpec(maxHeightPx, MeasureSpec.EXACTLY);
                    }
                } else if (mode == MeasureSpec.AT_MOST) {
                    heightMeasureSpec = MeasureSpec.makeMeasureSpec(
                            Math.min(size, maxHeightPx), MeasureSpec.AT_MOST);
                } else {
                    heightMeasureSpec = MeasureSpec.makeMeasureSpec(maxHeightPx, MeasureSpec.AT_MOST);
                }
            }
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        }
    }

    private static boolean containsVerticalScroll(View view) {
        if (view instanceof ScrollView) return true;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (containsVerticalScroll(group.getChildAt(i))) return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------- Surfaces

    public static LinearLayout card(Context c, Theme.Palette p) {
        LinearLayout card = Ui.column(c);
        card.setBackground(Ui.cardFillStroke(p,
                Theme.alpha(p.outlineVariant, 0.46f), Ui.dp(c, 1), Ui.dp(c, Ui.RADIUS_CARD)));
        card.setPadding(Ui.dp(c, 20), Ui.dp(c, 18), Ui.dp(c, 20), Ui.dp(c, 18));
        card.setElevation(Ui.dp(c, 1.5f));
        card.setClipToOutline(true);
        return card;
    }

    public static LinearLayout tonalCard(Context c, Theme.Palette p, int fill, int radiusDp, int padDp) {
        LinearLayout card = Ui.column(c);
        card.setBackground(Ui.rounded(fill, Ui.dp(c, radiusDp)));
        card.setPadding(Ui.dp(c, padDp), Ui.dp(c, padDp), Ui.dp(c, padDp), Ui.dp(c, padDp));
        card.setClipToOutline(true);
        return card;
    }

    public static TextView sectionLabel(Context c, Theme.Palette p, String text) {
        TextView tv = Ui.text(c, text, 12, p.primary, 700);
        tv.setLetterSpacing(0.04f);
        return tv;
    }

    public static TextView chip(Context c, String text, int bg, int fg) {
        TextView tv = Ui.text(c, text, 11, fg, 600);
        tv.setPadding(Ui.dp(c, 10), Ui.dp(c, 4), Ui.dp(c, 10), Ui.dp(c, 4));
        tv.setBackground(Ui.rounded(bg, Ui.dp(c, Ui.RADIUS_CHIP)));
        tv.setSingleLine(true);
        return tv;
    }

    /** Min/max captions below a slider, shared by editor and settings sheets. */
    public static LinearLayout scaleLabels(Context c, Theme.Palette p,
                                           String minLabel, String maxLabel) {
        LinearLayout row = Ui.row(c);
        row.addView(Ui.text(c, minLabel, 11, p.onSurfaceVariant, 500));
        row.addView(Ui.spacer(c));
        row.addView(Ui.text(c, maxLabel, 11, p.onSurfaceVariant, 500));
        return row;
    }

    // ------------------------------------------------ Setting category visuals

    public static int settingCategoryIcon(int category) {
        switch (SettingItem.clampCategory(category)) {
            case SettingItem.CATEGORY_LOCATION: return R.drawable.ic_place;
            case SettingItem.CATEGORY_WORLD: return R.drawable.ic_public;
            case SettingItem.CATEGORY_MATERIAL: return R.drawable.ic_folder;
            default: return R.drawable.ic_person;
        }
    }

    public static int settingCategoryContainer(Theme.Palette p, int category) {
        switch (SettingItem.clampCategory(category)) {
            case SettingItem.CATEGORY_LOCATION: return p.tertiaryContainer;
            case SettingItem.CATEGORY_WORLD: return p.secondaryContainer;
            case SettingItem.CATEGORY_MATERIAL: return p.surfaceHigh;
            default: return p.primaryContainer;
        }
    }

    public static int settingCategoryOnContainer(Theme.Palette p, int category) {
        switch (SettingItem.clampCategory(category)) {
            case SettingItem.CATEGORY_LOCATION: return p.onTertiaryContainer;
            case SettingItem.CATEGORY_WORLD: return p.onSecondaryContainer;
            case SettingItem.CATEGORY_MATERIAL: return p.onSurfaceVariant;
            default: return p.onPrimaryContainer;
        }
    }

    public static TextView bookStatusChip(Context c, Theme.Palette p, int status) {
        int bg;
        int fg;
        switch (Book.clampStatus(status)) {
            case Book.STATUS_COMPLETED:
                bg = p.tertiaryContainer;
                fg = p.onTertiaryContainer;
                break;
            case Book.STATUS_PAUSED:
                bg = p.surfaceHigh;
                fg = p.onSurfaceVariant;
                break;
            default:
                bg = p.primaryContainer;
                fg = p.onPrimaryContainer;
                break;
        }
        return chip(c, Book.statusLabel(status), bg, fg);
    }

    // --------------------------------------------------------------- Icons

    public static ImageView icon(Context c, int res, int tint, int sizeDp) {
        ImageView iv = new ImageView(c);
        iv.setImageResource(res);
        iv.setColorFilter(tint);
        iv.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        iv.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(c, sizeDp), Ui.dp(c, sizeDp)));
        return iv;
    }

    public static ImageView iconButton(Context c, int res, int tint, int rippleColor) {
        ImageView iv = new ImageView(c);
        iv.setImageResource(res);
        iv.setColorFilter(tint);
        iv.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        iv.setPadding(Ui.dp(c, 12), Ui.dp(c, 12), Ui.dp(c, 12), Ui.dp(c, 12));
        iv.setBackground(Ui.circleRipple(rippleColor));
        iv.setClickable(true);
        iv.setFocusable(true);
        Motion.pressScale(iv, 0.90f);
        iv.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(c, 48), Ui.dp(c, 48)));
        return iv;
    }

    public static ImageView iconButton(Context c, int res, int tint, int rippleColor, String description) {
        ImageView iv = iconButton(c, res, tint, rippleColor);
        iv.setContentDescription(description);
        if (description != null) iv.setTooltipText(description);
        return iv;
    }

    public static FrameLayout logoBadge(Context c, Theme.Palette p, int sizeDp) {
        FrameLayout badge = new FrameLayout(c);
        int size = Ui.dp(c, sizeDp);
        badge.setLayoutParams(new LinearLayout.LayoutParams(size, size));
        int start = p.primary;
        int end = Theme.blend(p.primary, Color.BLACK, 0.22f);
        badge.setBackground(Ui.gradient(start, end, Ui.dp(c, sizeDp * 0.32f)));
        badge.setClipToOutline(true);
        ImageView icon = new ImageView(c);
        icon.setImageResource(R.drawable.ic_menu_book);
        icon.setColorFilter(p.onPrimary);
        icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        int iconSize = Math.round(size * 0.58f);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(iconSize, iconSize, Gravity.CENTER);
        badge.addView(icon, lp);
        return badge;
    }

    // ------------------------------------------------------------- Buttons

    private static LinearLayout pill(Context c, String label, int iconRes, Drawable background,
                                     int fg, int heightDp, int padH) {
        LinearLayout b = Ui.row(c);
        b.setGravity(Gravity.CENTER);
        b.setMinimumHeight(Ui.dp(c, Math.max(48, heightDp)));
        b.setPadding(Ui.dp(c, padH), 0, Ui.dp(c, padH), 0);
        b.setBackground(background);
        b.setClickable(true);
        b.setFocusable(true);
        Motion.pressScale(b, 0.96f);
        if (iconRes != 0) {
            ImageView icon = icon(c, iconRes, fg, 18);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(Ui.dp(c, 18), Ui.dp(c, 18));
            ilp.setMarginEnd(Ui.dp(c, 8));
            b.addView(icon, ilp);
        }
        if (label != null && !label.isEmpty()) {
            TextView tv = Ui.text(c, label, 14, fg, 700);
            tv.setSingleLine(true);
            b.addView(tv);
        }
        return b;
    }

    /** Tightens a pill button's horizontal padding and label size for narrow layouts. */
    public static void compactPill(LinearLayout pill, float labelSp) {
        if (pill == null) return;
        Context c = pill.getContext();
        pill.setPadding(Ui.dp(c, 10), 0, Ui.dp(c, 12), 0);
        for (int i = 0; i < pill.getChildCount(); i++) {
            View child = pill.getChildAt(i);
            if (child instanceof TextView) {
                ((TextView) child).setTextSize(TypedValue.COMPLEX_UNIT_SP, labelSp);
            } else if (child instanceof ImageView) {
                ViewGroup.LayoutParams raw = child.getLayoutParams();
                if (raw instanceof LinearLayout.LayoutParams) {
                    ((LinearLayout.LayoutParams) raw).setMarginEnd(Ui.dp(c, 5));
                    child.setLayoutParams(raw);
                }
            }
        }
    }

    public static LinearLayout buttonFilled(Context c, Theme.Palette p, String label, int iconRes) {
        return pill(c, label, iconRes,
                Ui.selectable(p.primary, Ui.dp(c, Ui.RADIUS_BUTTON), Theme.alpha(p.onPrimary, 0.22f)),
                p.onPrimary, 46, 22);
    }

    public static LinearLayout buttonTonal(Context c, Theme.Palette p, String label, int iconRes) {
        return pill(c, label, iconRes,
                Ui.selectable(p.primaryContainer, Ui.dp(c, Ui.RADIUS_BUTTON),
                        Theme.alpha(p.onPrimaryContainer, 0.16f)),
                p.onPrimaryContainer, 46, 20);
    }

    public static LinearLayout buttonOutlined(Context c, Theme.Palette p, String label, int iconRes) {
        GradientDrawable content = Ui.roundedStroke(Color.TRANSPARENT, p.outline,
                Ui.dp(c, 1), Ui.dp(c, Ui.RADIUS_BUTTON));
        return pill(c, label, iconRes, Ui.ripple(content, p.ripple), p.primary, 46, 20);
    }

    public static LinearLayout buttonText(Context c, Theme.Palette p, String label) {
        return pill(c, label, 0, Ui.selectable(Color.TRANSPARENT, Ui.dp(c, Ui.RADIUS_BUTTON), p.ripple),
                p.primary, 48, 16);
    }

    public static LinearLayout buttonError(Context c, Theme.Palette p, String label) {
        int fg = Theme.isDarkColor(p.error) ? Color.WHITE : Color.parseColor("#690005");
        return pill(c, label, 0, Ui.selectable(p.error, Ui.dp(c, Ui.RADIUS_BUTTON), Theme.alpha(fg, 0.22f)),
                fg, 46, 22);
    }

    public static LinearLayout extendedFab(Context c, Theme.Palette p, String label, int iconRes) {
        LinearLayout fab = pill(c, label, iconRes,
                Ui.selectable(p.primary, Ui.dp(c, Ui.RADIUS_FAB), Theme.alpha(p.onPrimary, 0.22f)),
                p.onPrimary, 56, 18);
        fab.setElevation(Ui.dp(c, 6));
        fab.setTooltipText(label);
        fab.setContentDescription(label);
        return fab;
    }

    /** Standard 56dp circular FAB with a 48dp+ touch area and accessible label. */
    public static FrameLayout fabCircle(Context c, Theme.Palette p, int iconRes, String description) {
        FrameLayout fab = new FrameLayout(c);
        fab.setBackground(Ui.ripple(Ui.gradient(p.primary,
                Theme.blend(p.primary, Color.BLACK, 0.26f), Ui.dp(c, 999)),
                Theme.alpha(p.onPrimary, 0.22f)));
        fab.setClipToOutline(true);
        fab.setElevation(Ui.dp(c, 6));
        fab.setClickable(true);
        fab.setFocusable(true);
        Motion.pressScale(fab, 0.94f);
        fab.setContentDescription(description);
        if (description != null) fab.setTooltipText(description);
        ImageView icon = icon(c, iconRes, p.onPrimary, 24);
        fab.addView(icon, new FrameLayout.LayoutParams(Ui.dp(c, 24), Ui.dp(c, 24), Gravity.CENTER));
        fab.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(c, 56), Ui.dp(c, 56)));
        return fab;
    }

    // --------------------------------------------------------------- Inputs

    private static Drawable fieldBackground(Context c, Theme.Palette p) {
        StateListDrawable states = new StateListDrawable();
        GradientDrawable focused = Ui.roundedStroke(p.surfaceLow, p.primary,
                Ui.dp(c, 2), Ui.dp(c, Ui.RADIUS_INPUT));
        GradientDrawable normal = Ui.roundedStroke(p.surfaceLow, p.outline,
                Ui.dp(c, 1), Ui.dp(c, Ui.RADIUS_INPUT));
        states.addState(new int[]{android.R.attr.state_focused}, focused);
        states.addState(new int[]{}, normal);
        return states;
    }

    public static EditText textField(Context c, Theme.Palette p, String hint, boolean multiline) {
        EditText field = new EditText(c);
        field.setHint(hint);
        field.setHintTextColor(p.onSurfaceVariant);
        field.setTextColor(p.onSurface);
        field.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        field.setBackground(fieldBackground(c, p));
        field.setPadding(Ui.dp(c, 14), Ui.dp(c, 13), Ui.dp(c, 14), Ui.dp(c, 13));
        field.setIncludeFontPadding(false);
        field.setSelectAllOnFocus(false);
        field.setHighlightColor(Theme.alpha(p.primary, 0.25f));
        if (multiline) {
            field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                    | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            field.setGravity(Gravity.TOP | Gravity.START);
            field.setMinLines(3);
            field.setMaxLines(5);
            field.setHorizontallyScrolling(false);
            field.setVerticalScrollBarEnabled(false);
        } else {
            field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            field.setSingleLine(true);
            field.setMinHeight(Ui.dp(c, 48));
        }
        return field;
    }

    public static MaterialSwitch materialSwitch(Context c, Theme.Palette p) {
        MaterialSwitch sw = new MaterialSwitch(c);
        sw.setColors(p.surfaceHighest, p.primary, p.outline, p.onPrimary, p.outline);
        sw.setBackground(Ui.selectable(Color.TRANSPARENT, Ui.dp(c, 16), p.ripple));
        return sw;
    }

    // ------------------------------------------------------------- Empty UI

    public static LinearLayout emptyState(Context c, Theme.Palette p, int iconRes,
                                          String title, String message,
                                          String actionLabel, Runnable action) {
        LinearLayout box = Ui.column(c);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(Ui.dp(c, 24), Ui.dp(c, 34), Ui.dp(c, 24), Ui.dp(c, 34));

        FrameLayout circle = new FrameLayout(c);
        circle.setBackground(Ui.rounded(Theme.blend(p.surfaceHigh,
                p.primaryContainer, p.dark ? 0.24f : 0.34f), Ui.dp(c, 999)));
        ImageView icon = icon(c, iconRes, p.onSurfaceVariant, 28);
        FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(Ui.dp(c, 28), Ui.dp(c, 28), Gravity.CENTER);
        circle.addView(icon, ilp);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(Ui.dp(c, 64), Ui.dp(c, 64));
        box.addView(circle, clp);

        TextView t = Ui.text(c, title, 17, p.onSurface, 700);
        t.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tlp = Ui.wrapWrap();
        tlp.topMargin = Ui.dp(c, 14);
        box.addView(t, tlp);

        TextView m = Ui.text(c, message, 13, p.onSurfaceVariant, 500);
        m.setGravity(Gravity.CENTER);
        m.setLineSpacing(0, 1.25f);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mlp.topMargin = Ui.dp(c, 6);
        box.addView(m, mlp);

        if (actionLabel != null && action != null) {
            LinearLayout button = buttonTonal(c, p, actionLabel, R.drawable.ic_add);
            button.setOnClickListener(v -> action.run());
            LinearLayout.LayoutParams blp = Ui.wrapWrap();
            blp.topMargin = Ui.dp(c, 18);
            box.addView(button, blp);
        }
        return box;
    }

    // -------------------------------------------------------------- Dialogs

    /**
     * Dialog with a light-weight enter/exit transition. Sheets slide up from
     * the bottom while only the scrim fades; centred dialogs scale and fade.
     * All dismiss paths (button, scrim tap, back key) use the same animation.
     */
    private static final class AnimatedDialog extends Dialog {
        private static final int SCRIM_ALPHA = Math.round(255f * 0.42f);

        private View scrim;
        private View panel;
        private boolean sheetMode;
        private boolean closing;
        private int currentScrimAlpha;
        private ValueAnimator scrimAnimator;

        AnimatedDialog(Activity activity, boolean sheetMode) {
            super(activity);
            this.sheetMode = sheetMode;
        }

        void setTransitionViews(View scrim, View panel, boolean sheetMode) {
            this.scrim = scrim;
            this.panel = panel;
            this.sheetMode = sheetMode;
            // Default to the final dim level; animated paths reset it to 0
            // before showing and fade it back in.
            applyScrimAlpha(SCRIM_ALPHA);
        }

        void prepareSheetIn() {
            applyScrimAlpha(0);
            panel.setTranslationY(Ui.screenHeightPx(getContext()));
        }

        void playSheetIn() {
            if (Motion.reduced(getContext(), Motion.FEATURE_OVERLAYS)) return;
            scrim.post(() -> {
                animateScrimTo(SCRIM_ALPHA, 220L, Motion.EMPHASIZED_DECELERATE, null);
                panel.animate()
                        .translationY(0f)
                        .setDuration(320L)
                        .setInterpolator(Motion.EMPHASIZED_DECELERATE)
                        .start();
            });
        }

        void prepareCenteredIn() {
            applyScrimAlpha(0);
            panel.setAlpha(0f);
            panel.setScaleX(0.94f);
            panel.setScaleY(0.94f);
        }

        void playCenteredIn() {
            if (Motion.reduced(getContext(), Motion.FEATURE_OVERLAYS)) return;
            scrim.post(() -> {
                animateScrimTo(SCRIM_ALPHA, 220L, Motion.EMPHASIZED_DECELERATE, null);
                panel.animate()
                        .alpha(1f)
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(260L)
                        .setInterpolator(Motion.EMPHASIZED_DECELERATE)
                        .start();
            });
        }

        /** Used when one dialog immediately hands off to another dialog. */
        void dismissNow() {
            if (scrimAnimator != null) scrimAnimator.cancel();
            if (panel != null) panel.animate().cancel();
            finishDismiss();
        }

        @Override
        public void dismiss() {
            if (closing) return;
            if (scrim == null || panel == null || Motion.reduced(getContext(), Motion.FEATURE_OVERLAYS) || !isShowing()) {
                super.dismiss();
                return;
            }
            closing = true;
            if (sheetMode) {
                // Slide the opaque panel completely off-screen; the scrim alone
                // fades, so the underlying UI never shows through the sheet.
                float exit = Math.max(panel.getHeight(), Ui.dp(getContext(), 240))
                        + Ui.dp(getContext(), 24);
                panel.animate().cancel();
                panel.animate()
                        .translationY(exit)
                        .setDuration(230L)
                        .setInterpolator(Motion.EMPHASIZED_ACCELERATE)
                        .start();
                animateScrimTo(0, 210L, Motion.EMPHASIZED_ACCELERATE, this::finishDismiss);
            } else {
                panel.animate().cancel();
                panel.animate()
                        .scaleX(0.94f)
                        .scaleY(0.94f)
                        .alpha(0f)
                        .setDuration(170L)
                        .setInterpolator(Motion.EMPHASIZED_ACCELERATE)
                        .start();
                animateScrimTo(0, 190L, Motion.EMPHASIZED_ACCELERATE, this::finishDismiss);
            }
        }

        private void finishDismiss() {
            closing = false;
            try {
                if (isShowing()) super.dismiss();
            } catch (RuntimeException ignored) {
                // The activity may already be finishing.
            }
        }

        private void applyScrimAlpha(int alpha) {
            currentScrimAlpha = Math.max(0, Math.min(255, alpha));
            if (scrim == null) return;
            Drawable bg = scrim.getBackground();
            if (bg != null) bg.mutate().setAlpha(currentScrimAlpha);
        }

        private void animateScrimTo(int targetAlpha, long duration,
                                    Interpolator interpolator, Runnable endAction) {
            if (scrimAnimator != null) scrimAnimator.cancel();
            int target = Math.max(0, Math.min(255, targetAlpha));
            scrimAnimator = ValueAnimator.ofInt(currentScrimAlpha, target);
            scrimAnimator.setDuration(duration);
            scrimAnimator.setInterpolator(interpolator);
            scrimAnimator.addUpdateListener(
                    animation -> applyScrimAlpha((Integer) animation.getAnimatedValue()));
            if (endAction != null) {
                scrimAnimator.addListener(new AnimatorListenerAdapter() {
                    private boolean canceled;

                    @Override
                    public void onAnimationCancel(Animator animation) {
                        canceled = true;
                    }

                    @Override
                    public void onAnimationEnd(Animator animation) {
                        if (!canceled) endAction.run();
                    }
                });
            }
            scrimAnimator.start();
        }
    }

    public static void showConfirm(Activity activity, Theme.Palette p, String title, String message,
                                   String confirmLabel, boolean destructive, Runnable onConfirm) {
        AnimatedDialog d = new AnimatedDialog(activity, false);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        FrameLayout outer = new FrameLayout(activity);
        outer.setPadding(Ui.dp(activity, 24), Ui.dp(activity, 24),
                Ui.dp(activity, 24), Ui.dp(activity, 24));

        LinearLayout card = Ui.column(activity);
        card.setBackground(Ui.rounded(p.surfaceHigh, Ui.dp(activity, 24)));
        card.setPadding(Ui.dp(activity, 24), Ui.dp(activity, 24),
                Ui.dp(activity, 24), Ui.dp(activity, 18));
        card.setElevation(Ui.dp(activity, 8));
        card.setClipToOutline(true);

        TextView titleView = Ui.text(activity, title, 20, p.onSurface, 700);
        card.addView(titleView, Ui.matchWrap());

        if (message != null && !message.isEmpty()) {
            TextView msg = Ui.text(activity, message, 14, p.onSurfaceVariant, 400);
            msg.setLineSpacing(0, 1.28f);
            LinearLayout.LayoutParams mlp = Ui.matchWrap();
            mlp.topMargin = Ui.dp(activity, 10);
            card.addView(msg, mlp);
        }

        LinearLayout buttons = Ui.row(activity);
        buttons.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        LinearLayout.LayoutParams blp = Ui.matchWrap();
        blp.topMargin = Ui.dp(activity, 20);
        card.addView(buttons, blp);

        LinearLayout cancel = buttonText(activity, p, "取消");
        LinearLayout confirm = destructive
                ? buttonError(activity, p, confirmLabel)
                : buttonFilled(activity, p, confirmLabel, 0);
        LinearLayout.LayoutParams clp = Ui.wrapWrap();
        clp.setMarginEnd(Ui.dp(activity, 8));
        buttons.addView(cancel, clp);
        buttons.addView(confirm, Ui.wrapWrap());

        cancel.setOnClickListener(v -> d.dismiss());
        confirm.setOnClickListener(v -> {
            d.dismiss();
            if (onConfirm != null) onConfirm.run();
        });

        int cardW = Math.min(Ui.screenWidthPx(activity) - Ui.dp(activity, 48), Ui.dp(activity, 400));
        MaxHeightScrollView cardScroll = new MaxHeightScrollView(activity);
        cardScroll.setVerticalScrollBarEnabled(false);
        card.setClickable(true);
        cardScroll.addView(card, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        outer.addView(cardScroll, new FrameLayout.LayoutParams(
                Math.max(1, cardW), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        d.setContentView(outer);
        configureCenteredDialog(activity, d, outer, cardScroll);
        d.setTransitionViews(outer, cardScroll, false);
        if (!Motion.reduced(activity, Motion.FEATURE_OVERLAYS)) d.prepareCenteredIn();
        d.show();
        if (!Motion.reduced(activity, Motion.FEATURE_OVERLAYS)) d.playCenteredIn();
    }

    public static void showInput(Activity activity, Theme.Palette p, String title, String hint,
                                 String initial, String confirmLabel, Consumer<String> onResult) {
        AnimatedDialog d = new AnimatedDialog(activity, false);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        FrameLayout outer = new FrameLayout(activity);
        outer.setPadding(Ui.dp(activity, 24), Ui.dp(activity, 24),
                Ui.dp(activity, 24), Ui.dp(activity, 24));

        LinearLayout card = Ui.column(activity);
        card.setBackground(Ui.rounded(p.surfaceHigh, Ui.dp(activity, 24)));
        card.setPadding(Ui.dp(activity, 24), Ui.dp(activity, 24),
                Ui.dp(activity, 24), Ui.dp(activity, 18));
        card.setElevation(Ui.dp(activity, 8));
        card.setClipToOutline(true);

        TextView titleView = Ui.text(activity, title, 20, p.onSurface, 700);
        card.addView(titleView, Ui.matchWrap());

        EditText field = textField(activity, p, hint, false);
        if (initial != null) {
            field.setText(initial);
            field.setSelection(field.getText().length());
        }
        LinearLayout.LayoutParams flp = Ui.matchWrap();
        flp.topMargin = Ui.dp(activity, 16);
        card.addView(field, flp);

        LinearLayout buttons = Ui.row(activity);
        buttons.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        LinearLayout.LayoutParams blp = Ui.matchWrap();
        blp.topMargin = Ui.dp(activity, 18);
        card.addView(buttons, blp);

        LinearLayout cancel = buttonText(activity, p, "取消");
        LinearLayout confirm = buttonFilled(activity, p, confirmLabel, 0);
        LinearLayout.LayoutParams clp = Ui.wrapWrap();
        clp.setMarginEnd(Ui.dp(activity, 8));
        buttons.addView(cancel, clp);
        buttons.addView(confirm, Ui.wrapWrap());

        cancel.setOnClickListener(v -> d.dismiss());
        confirm.setOnClickListener(v -> {
            String value = field.getText().toString().trim();
            if (value.isEmpty()) {
                field.setError("内容不能为空");
                field.requestFocus();
                return;
            }
            d.dismiss();
            if (onResult != null) onResult.accept(value);
        });

        int cardW = Math.min(Ui.screenWidthPx(activity) - Ui.dp(activity, 48), Ui.dp(activity, 400));
        MaxHeightScrollView cardScroll = new MaxHeightScrollView(activity);
        cardScroll.setVerticalScrollBarEnabled(false);
        card.setClickable(true);
        cardScroll.addView(card, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        outer.addView(cardScroll, new FrameLayout.LayoutParams(
                Math.max(1, cardW), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        d.setContentView(outer);
        configureCenteredDialog(activity, d, outer, cardScroll);
        d.setTransitionViews(outer, cardScroll, false);
        if (!Motion.reduced(activity, Motion.FEATURE_OVERLAYS)) d.prepareCenteredIn();
        d.show();
        if (!Motion.reduced(activity, Motion.FEATURE_OVERLAYS)) d.playCenteredIn();
    }

    private static void configureCenteredDialog(Activity activity, Dialog d, FrameLayout outer,
                                                View content) {
        content.setClickable(true);
        outer.setOnClickListener(v -> d.dismiss());
        outer.setClickable(true);
        outer.setBackgroundColor(Color.BLACK);
        Window w = d.getWindow();
        if (w == null) return;
        // Full-screen window with its own scrim: a WRAP_CONTENT window ends at
        // the card edge and never receives outside taps, while explicit scrim
        // colour also dims reliably in hosted Android runtimes.
        w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        WindowManager.LayoutParams lp = w.getAttributes();
        lp.width = WindowManager.LayoutParams.MATCH_PARENT;
        lp.height = WindowManager.LayoutParams.MATCH_PARENT;
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE;
        lp.dimAmount = 0f;
        lp.flags &= ~WindowManager.LayoutParams.FLAG_DIM_BEHIND;
        w.setAttributes(lp);
        d.setCanceledOnTouchOutside(true);
    }

    public static Dialog showSheet(Activity activity, Theme.Palette p, View content) {
        final AnimatedDialog d = new AnimatedDialog(activity, true);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        boolean wide = Ui.useRail(activity);

        final FrameLayout outer = new FrameLayout(activity);
        outer.setBackgroundColor(Color.BLACK);
        int side = wide ? Ui.dp(activity, 24) : 0;
        int bottom = wide ? Ui.dp(activity, 24) : 0;
        int topScrim = Ui.dp(activity, wide ? 24 : 40);
        outer.setPadding(side, topScrim, side, bottom);

        final LinearLayout panel = Ui.column(activity);
        float radius = Ui.dp(activity, Ui.RADIUS_SHEET);
        panel.setBackground(wide
                ? Ui.rounded(p.surfaceContainer, radius)
                : Ui.roundedTop(p.surfaceContainer, radius));
        panel.setElevation(Ui.dp(activity, 8));
        panel.setClipToOutline(true);
        panel.setClickable(true);
        // Consume taps on the sheet itself so they never reach the scrim.
        panel.setOnClickListener(v -> {});

        // Give the drag handle a real touch target and make it draggable.
        FrameLayout handleBox = new FrameLayout(activity);
        View handle = new View(activity);
        handle.setBackground(Ui.rounded(Theme.alpha(p.onSurfaceVariant, 0.38f), Ui.dp(activity, 2)));
        FrameLayout.LayoutParams handleLp = new FrameLayout.LayoutParams(
                Ui.dp(activity, 34), Ui.dp(activity, 4), Gravity.CENTER);
        handleBox.addView(handle, handleLp);
        handleBox.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        handleBox.setOnTouchListener(new View.OnTouchListener() {
            private float downY;
            private boolean dragging;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downY = event.getRawY();
                        dragging = false;
                        panel.animate().cancel();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dy = Math.max(0f, event.getRawY() - downY);
                        if (dy > Ui.dp(activity, 6)) dragging = true;
                        panel.setTranslationY(dy);
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        if (event.getActionMasked() == MotionEvent.ACTION_UP
                                && panel.getTranslationY() > Ui.dp(activity, 80)) {
                            d.dismiss();
                        } else if (Motion.reduced(activity, Motion.FEATURE_OVERLAYS)) {
                            panel.setTranslationY(0f);
                        } else {
                            panel.animate().translationY(0f).setDuration(160L).start();
                        }
                        return true;
                    default:
                        return true;
                }
            }
        });
        panel.addView(handleBox, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(activity, 24)));

        View body = content;
        if (!containsVerticalScroll(content)) {
            MaxHeightScrollView bodyScroll = new MaxHeightScrollView(activity);
            bodyScroll.setVerticalScrollBarEnabled(false);
            bodyScroll.setMaxHeight(Math.min(Ui.dp(activity, 680),
                    (int) (Ui.screenHeightPx(activity) * 0.78f)));
            bodyScroll.addView(content, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            body = bodyScroll;
        }
        panel.addView(body, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        int panelWidth = wide
                ? Math.min(Ui.dp(activity, 520), Ui.screenWidthPx(activity) - side * 2)
                : ViewGroup.LayoutParams.MATCH_PARENT;
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(
                panelWidth, ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.gravity = wide ? (Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL) : Gravity.BOTTOM;
        outer.addView(panel, plp);

        outer.setClickable(true);
        outer.setOnClickListener(v -> d.dismiss());

        d.setContentView(outer);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.width = WindowManager.LayoutParams.MATCH_PARENT;
            lp.height = WindowManager.LayoutParams.MATCH_PARENT;
            lp.gravity = Gravity.TOP | Gravity.START;
            lp.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE;
            lp.dimAmount = 0f;
            lp.flags &= ~WindowManager.LayoutParams.FLAG_DIM_BEHIND;
            w.setAttributes(lp);
        }
        d.setCanceledOnTouchOutside(true);
        d.setTransitionViews(outer, panel, true);
        if (!Motion.reduced(activity, Motion.FEATURE_OVERLAYS)) d.prepareSheetIn();
        d.show();
        if (!Motion.reduced(activity, Motion.FEATURE_OVERLAYS)) d.playSheetIn();
        return d;
    }

    public static Dialog showActions(Activity activity, Theme.Palette p, String title,
                                     String[] labels, int[] icons, int destructiveIndex,
                                     IntConsumer onAction) {
        LinearLayout content = Ui.column(activity);
        content.setPadding(0, 0, 0, Ui.dp(activity, 12));

        if (title != null && !title.isEmpty()) {
            TextView header = Ui.text(activity, title, 16, p.onSurface, 700);
            header.setPadding(Ui.dp(activity, 22), Ui.dp(activity, 10),
                    Ui.dp(activity, 22), Ui.dp(activity, 10));
            content.addView(header, Ui.matchWrap());
        }

        Dialog[] holder = new Dialog[1];
        for (int i = 0; i < labels.length; i++) {
            final int index = i;
            if (i == destructiveIndex && i > 0) {
                View divider = new View(activity);
                divider.setBackgroundColor(Theme.alpha(p.outlineVariant, 0.6f));
                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(activity, 1)));
                dlp.setMargins(Ui.dp(activity, 22), Ui.dp(activity, 6),
                        Ui.dp(activity, 22), Ui.dp(activity, 6));
                content.addView(divider, dlp);
            }
            LinearLayout row = Ui.row(activity);
            row.setPadding(Ui.dp(activity, 22), Ui.dp(activity, 15),
                    Ui.dp(activity, 22), Ui.dp(activity, 15));
            row.setBackground(Ui.ripple(new ColorDrawable(Color.TRANSPARENT), p.ripple));
            row.setClickable(true);
            row.setFocusable(true);
            boolean destructive = i == destructiveIndex;
            int fg = destructive ? p.error : p.onSurface;
            int iconTint = destructive ? p.error : p.onSurfaceVariant;
            if (icons != null && i < icons.length && icons[i] != 0) {
                ImageView icon = icon(activity, icons[i], iconTint, 22);
                LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                        Ui.dp(activity, 22), Ui.dp(activity, 22));
                ilp.setMarginEnd(Ui.dp(activity, 16));
                row.addView(icon, ilp);
            }
            TextView label = Ui.text(activity, labels[i], 15, fg, 600);
            row.addView(label, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.setOnClickListener(v -> {
                if (holder[0] instanceof AnimatedDialog) {
                    ((AnimatedDialog) holder[0]).dismissNow();
                } else if (holder[0] != null) {
                    holder[0].dismiss();
                }
                if (onAction != null) onAction.accept(index);
            });
            content.addView(row, Ui.matchWrap());
        }

        holder[0] = showSheet(activity, p, content);
        return holder[0];
    }
}
