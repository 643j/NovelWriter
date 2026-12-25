package com.mojian.writer.ui;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Material 3 style single-select segmented control.
 *
 * The selected pill is painted between the segments and slides with an
 * emphasized-decelerate curve. Label and icon colours animate alongside it,
 * while press feedback combines a rounded ripple with a subtle scale.
 */
public class SegmentedView extends LinearLayout {
    public interface OnSelectListener {
        void onSelect(int index);
    }

    private static final long INDICATOR_DURATION_MS = 260L;
    private static final long COLOR_DURATION_MS = 190L;

    private final Theme.Palette palette;
    private final List<View> segments = new ArrayList<>();
    private final List<TextView> labels = new ArrayList<>();
    private final List<ImageView> icons = new ArrayList<>();
    private final Paint indicatorPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint indicatorStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final ArgbEvaluator argbEvaluator = new ArgbEvaluator();

    private int selected;
    private float indicatorPosition;
    private ValueAnimator indicatorAnimator;
    private ValueAnimator colorAnimator;
    private OnSelectListener listener;

    public SegmentedView(Context context, Theme.Palette palette, String[] texts,
                         int selected, OnSelectListener listener) {
        this(context, palette, texts, null, selected, listener);
    }

    public SegmentedView(Context context, Theme.Palette palette, String[] texts, int[] iconRes,
                         int selected, OnSelectListener listener) {
        super(context);
        this.palette = palette;
        this.selected = clamp(selected, texts.length);
        this.indicatorPosition = this.selected;
        this.listener = listener;

        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        setPadding(Ui.dp(context, 4), Ui.dp(context, 4), Ui.dp(context, 4), Ui.dp(context, 4));
        setBackground(Ui.roundedStroke(palette.surfaceContainer,
                Theme.alpha(palette.outlineVariant, 0.80f), Ui.dp(context, 1), Ui.dp(context, 16)));
        setClipToOutline(true);
        indicatorPaint.setStyle(Paint.Style.FILL);
        indicatorPaint.setColor(palette.primaryContainer);
        indicatorStrokePaint.setStyle(Paint.Style.STROKE);
        indicatorStrokePaint.setStrokeWidth(Ui.dp(context, 1));
        indicatorStrokePaint.setColor(Theme.alpha(palette.primary, 0.30f));

        boolean hasIcons = iconRes != null && iconRes.length == texts.length;
        for (int i = 0; i < texts.length; i++) {
            final int index = i;
            LinearLayout segment = new LinearLayout(context);
            segment.setOrientation(HORIZONTAL);
            segment.setGravity(Gravity.CENTER);
            segment.setMinimumHeight(Ui.dp(context, 40));
            segment.setClickable(true);
            segment.setFocusable(true);
            segment.setBackground(Ui.rippleMask(palette.ripple, Ui.dp(context, 12)));
            segment.setOnClickListener(v -> select(index, true));
            segment.setOnTouchListener(this::onSegmentTouch);

            ImageView icon = null;
            if (hasIcons) {
                icon = new ImageView(context);
                icon.setImageResource(iconRes[i]);
                icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
                icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                        Ui.dp(context, 14), Ui.dp(context, 14));
                ilp.setMarginEnd(Ui.dp(context, 4));
                segment.addView(icon, ilp);
                icons.add(icon);
            } else {
                icons.add(null);
            }

            TextView tv = Ui.text(context, texts[i], texts.length >= 4 ? 12f : 13f,
                    palette.onSurfaceVariant, 500);
            tv.setGravity(Gravity.CENTER);
            tv.setSingleLine(true);
            tv.setEllipsize(TextUtils.TruncateAt.END);
            tv.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            segment.addView(tv, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            LayoutParams lp = new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(Ui.dp(context, 2), 0, Ui.dp(context, 2), 0);
            addView(segment, lp);
            segments.add(segment);
            labels.add(tv);
        }
        applyState(false);
    }

    private static int clamp(int index, int count) {
        if (count <= 0) return 0;
        return Math.max(0, Math.min(count - 1, index));
    }

    public void setSelected(int index) {
        setSelected(index, true);
    }

    public void setSelected(int index, boolean animate) {
        if (index < 0 || index >= segments.size() || index == selected) return;
        selected = index;
        applyState(animate);
    }

    public int getSelected() {
        return selected;
    }

    public void setOnSelectListener(OnSelectListener listener) {
        this.listener = listener;
    }

    private void select(int index, boolean notify) {
        if (index == selected) return;
        selected = index;
        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        applyState(true);
        if (notify && listener != null) listener.onSelect(index);
    }

    private boolean onSegmentTouch(View v, MotionEvent event) {
        if (Motion.reduced(getContext(), Motion.FEATURE_CONTROLS)) return false;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                v.animate().cancel();
                v.animate().scaleX(0.97f).scaleY(0.97f)
                        .setDuration(80L)
                        .setInterpolator(new DecelerateInterpolator())
                        .start();
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                v.animate().cancel();
                v.animate().scaleX(1f).scaleY(1f)
                        .setDuration(150L)
                        .setInterpolator(new DecelerateInterpolator(1.4f))
                        .start();
                break;
            default:
                break;
        }
        return false;
    }

    private void applyState(boolean animate) {
        boolean doAnimate = animate && !Motion.reduced(getContext(), Motion.FEATURE_CONTROLS);
        for (int i = 0; i < labels.size(); i++) {
            boolean active = i == selected;
            labels.get(i).setTypeface(Ui.typeface("sans-serif", active ? 700 : 500));
            String label = labels.get(i).getText().toString();
            segments.get(i).setContentDescription(label + (active ? "，已选中" : ""));
            segments.get(i).setSelected(active);
        }

        if (doAnimate) {
            animateIndicator();
            animateColors();
        } else {
            if (indicatorAnimator != null) {
                indicatorAnimator.cancel();
                indicatorAnimator = null;
            }
            if (colorAnimator != null) {
                colorAnimator.cancel();
                colorAnimator = null;
            }
            indicatorPosition = selected;
            for (int i = 0; i < labels.size(); i++) {
                int color = i == selected ? palette.onPrimaryContainer : palette.onSurfaceVariant;
                labels.get(i).setTextColor(color);
                ImageView icon = icons.get(i);
                if (icon != null) icon.setColorFilter(color);
            }
            invalidate();
        }
    }

    private void animateIndicator() {
        if (indicatorAnimator != null) indicatorAnimator.cancel();
        if (getWidth() == 0) {
            indicatorPosition = selected;
            invalidate();
            return;
        }
        float from = indicatorPosition;
        if (Math.abs(from - selected) < 0.001f) return;
        indicatorAnimator = ValueAnimator.ofFloat(from, selected);
        indicatorAnimator.setDuration(INDICATOR_DURATION_MS);
        indicatorAnimator.setInterpolator(new PathInterpolator(0.2f, 0f, 0f, 1f));
        indicatorAnimator.addUpdateListener(animation -> {
            indicatorPosition = (float) animation.getAnimatedValue();
            invalidate();
        });
        indicatorAnimator.start();
    }

    private void animateColors() {
        if (colorAnimator != null) colorAnimator.cancel();
        final int count = labels.size();
        final int[] from = new int[count];
        final int[] to = new int[count];
        for (int i = 0; i < count; i++) {
            from[i] = labels.get(i).getCurrentTextColor();
            to[i] = i == selected ? palette.onPrimaryContainer : palette.onSurfaceVariant;
        }
        colorAnimator = ValueAnimator.ofFloat(0f, 1f);
        colorAnimator.setDuration(COLOR_DURATION_MS);
        colorAnimator.setInterpolator(new DecelerateInterpolator(1.2f));
        colorAnimator.addUpdateListener(animation -> {
            float fraction = (float) animation.getAnimatedValue();
            for (int i = 0; i < count; i++) {
                int color = (int) argbEvaluator.evaluate(fraction, from[i], to[i]);
                labels.get(i).setTextColor(color);
                ImageView icon = icons.get(i);
                if (icon != null) icon.setColorFilter(color);
            }
        });
        colorAnimator.start();
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        drawIndicator(canvas);
        super.dispatchDraw(canvas);
    }

    private void drawIndicator(Canvas canvas) {
        if (segments.isEmpty() || getWidth() <= 0) return;
        int count = segments.size();
        float position = Math.max(0f, Math.min(count - 1, indicatorPosition));
        int low = (int) Math.floor(position);
        int high = Math.min(count - 1, low + 1);
        float fraction = position - low;
        View a = segments.get(low);
        View b = segments.get(high);
        if (a.getWidth() == 0) return;

        float left = a.getLeft() + (b.getLeft() - a.getLeft()) * fraction;
        float right = a.getRight() + (b.getRight() - a.getRight()) * fraction;
        float top = a.getTop() + (b.getTop() - a.getTop()) * fraction;
        float bottom = a.getBottom() + (b.getBottom() - a.getBottom()) * fraction;
        float radius = Ui.dp(getContext(), 10);
        indicatorPaint.setColor(palette.primaryContainer);
        canvas.drawRoundRect(left, top, right, bottom, radius, radius, indicatorPaint);
        float inset = indicatorStrokePaint.getStrokeWidth() * 0.5f;
        canvas.drawRoundRect(left + inset, top + inset, right - inset, bottom - inset,
                radius, radius, indicatorStrokePaint);
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (indicatorAnimator != null) {
            indicatorAnimator.cancel();
            indicatorAnimator = null;
        }
        if (colorAnimator != null) {
            colorAnimator.cancel();
            colorAnimator = null;
        }
    }
}
