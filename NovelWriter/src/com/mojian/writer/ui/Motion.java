package com.mojian.writer.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;

/**
 * Shared motion language for the app: Material 3 emphasized curves, staggered
 * list entrances and small fade/slide transitions.
 *
 * Everything degrades gracefully to "no animation" when the user turns system
 * animations off (animator duration scale = 0), so the UI stays usable and
 * accessibility settings are respected.
 */
public final class Motion {
    /** Emphasized decelerate — entrances. */
    public static final Interpolator EMPHASIZED_DECELERATE =
            new PathInterpolator(0.05f, 0.7f, 0.1f, 1f);
    /** Emphasized accelerate — exits. */
    public static final Interpolator EMPHASIZED_ACCELERATE =
            new PathInterpolator(0.3f, 0f, 0.8f, 0.15f);
    public static final long ENTER_DURATION_MS = 320L;
    public static final long ENTER_STAGGER_MS = 45L;
    public static final long FADE_DURATION_MS = 200L;
    public static final int MAX_STAGGER_STEPS = 8;

    private Motion() {}

    /** True when system animator scale is zero (animations disabled). */
    public static boolean reduced(Context c) {
        try {
            return Settings.Global.getFloat(c.getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * Staggers a fade + upward slide across the direct children of {@code group}.
     * Runs once after the first layout. Children far below the viewport keep
     * their final state, and delays are capped so the last item never feels late.
     */
    public static void staggerEntrance(final ViewGroup group) {
        if (group == null || reduced(group.getContext())) return;
        final long base = 30L;
        group.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                group.getViewTreeObserver().removeOnPreDrawListener(this);
                int viewport = group.getRootView().getHeight();
                int step = 0;
                for (int i = 0; i < group.getChildCount(); i++) {
                    View child = group.getChildAt(i);
                    if (child.getVisibility() != View.VISIBLE) continue;
                    if (viewport > 0 && child.getTop() > viewport) break;
                    long delay = base + Math.min(step, MAX_STAGGER_STEPS) * ENTER_STAGGER_MS;
                    child.setAlpha(0f);
                    child.setTranslationY(Ui.dp(group.getContext(), 14));
                    child.animate()
                            .alpha(1f)
                            .translationY(0f)
                            .setStartDelay(delay)
                            .setDuration(ENTER_DURATION_MS)
                            .setInterpolator(EMPHASIZED_DECELERATE)
                            .start();
                    step++;
                }
                return true;
            }
        });
    }

    /** Quick fade + slide entrance for a single freshly inserted view. */
    public static void enter(View v) {
        if (v == null || reduced(v.getContext())) return;
        v.setAlpha(0f);
        v.setTranslationY(Ui.dp(v.getContext(), 10));
        v.animate().alpha(1f).translationY(0f)
                .setDuration(240L)
                .setInterpolator(EMPHASIZED_DECELERATE)
                .start();
    }

    /**
     * Crossfades tab content inside a stable host: the old view fades out with
     * a slight directional drift while the new one fades in. {@code direction}
     * is +1 when moving to a tab on the right, -1 to the left, 0 for neutral.
     */
    public static void crossfade(final ViewGroup host, final View oldView,
                                 final View newView, int direction) {
        if (host == null) return;
        if (oldView == null || reduced(host.getContext())) {
            if (oldView != null && oldView.getParent() == host) host.removeView(oldView);
            host.addView(newView, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            return;
        }
        // The caller rebuilds the shell on every render, so the outgoing screen
        // is detached already. Fade a static snapshot above the incoming screen
        // instead of re-attaching the old view tree: clickable children in an
        // invisible old tree would otherwise keep stealing touches.
        if (oldView.getParent() instanceof ViewGroup) {
            ((ViewGroup) oldView.getParent()).removeView(oldView);
        }
        host.addView(newView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        float drift = Ui.dp(host.getContext(), 14) * Math.signum(direction);
        newView.setAlpha(0f);
        newView.setTranslationX(drift);
        newView.animate()
                .alpha(1f)
                .translationX(0f)
                .setDuration(FADE_DURATION_MS + 40L)
                .setInterpolator(EMPHASIZED_DECELERATE)
                .start();

        final Bitmap snapshot = snapshot(oldView);
        if (snapshot == null) {
            return;
        }
        final ImageView fade = new ImageView(host.getContext());
        fade.setImageBitmap(snapshot);
        fade.setScaleType(ImageView.ScaleType.FIT_XY);
        host.addView(fade, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        final Runnable cleanup = () -> {
            fade.animate().cancel();
            if (fade.getParent() == host) host.removeView(fade);
            if (!snapshot.isRecycled()) snapshot.recycle();
        };
        fade.animate()
                .alpha(0f)
                .setDuration(FADE_DURATION_MS - 40L)
                .setInterpolator(EMPHASIZED_ACCELERATE)
                .withEndAction(cleanup)
                .start();
        // Guaranteed cleanup even if the animator is interrupted mid-flight.
        host.postDelayed(cleanup, FADE_DURATION_MS + 120L);
    }

    /** Captures a laid-out view into a bitmap for a lightweight fade overlay. */
    private static Bitmap snapshot(View view) {
        int width = view.getWidth();
        int height = view.getHeight();
        if (width <= 0 || height <= 0) return null;
        try {
            Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bitmap);
            view.draw(canvas);
            return bitmap;
        } catch (RuntimeException | OutOfMemoryError e) {
            return null;
        }
    }

    /**
     * Fades/slides a full-screen destination in (used under a shared-element
     * flight, where the outgoing screen is already covered by a snapshot).
     */
    public static void screenEnter(View v, int direction) {
        if (v == null || reduced(v.getContext())) return;
        float dx = Ui.dp(v.getContext(), 26) * Math.signum(direction);
        v.setAlpha(0f);
        v.setTranslationX(dx);
        v.animate().alpha(1f).translationX(0f)
                .setDuration(280L)
                .setInterpolator(EMPHASIZED_DECELERATE)
                .start();
    }

    /** Cancels any running entrance animation and restores a neutral state. */
    public static void reset(View v) {
        if (v == null) return;
        v.animate().cancel();
        v.setAlpha(1f);
        v.setTranslationX(0f);
        v.setTranslationY(0f);
        v.setScaleX(1f);
        v.setScaleY(1f);
    }

}
