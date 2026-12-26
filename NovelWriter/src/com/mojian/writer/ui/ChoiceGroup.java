package com.mojian.writer.ui;

import android.content.Context;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Single-select chip grid/row used by book creation and book editing forms.
 * Keeps selection styling and layout metrics in one place.
 */
public final class ChoiceGroup {
    public interface OnChangeListener {
        void onChanged(int index);
    }

    private final Context context;
    private final Theme.Palette palette;
    private final TextView[] views;
    private final int[] selected = {-1};
    private boolean changed;
    private OnChangeListener listener;

    private ChoiceGroup(Context context, Theme.Palette palette, TextView[] views,
                        int initialIndex) {
        this.context = context;
        this.palette = palette;
        this.views = views;
        if (initialIndex >= 0 && initialIndex < views.length) selected[0] = initialIndex;
    }

    public static ChoiceGroup grid(Context context, Theme.Palette palette, LinearLayout parent,
                                   String[] labels, int columns, int horizontalPadDp,
                                   int topMarginDp, int initialIndex) {
        if (labels == null) labels = new String[0];
        int safeColumns = Math.max(1, columns);
        TextView[] views = new TextView[labels.length];
        ChoiceGroup group = new ChoiceGroup(context, palette, views, initialIndex);
        int rows = (labels.length + safeColumns - 1) / safeColumns;
        for (int rowIndex = 0; rowIndex < rows; rowIndex++) {
            LinearLayout row = Ui.row(context);
            LinearLayout.LayoutParams rowLp = Ui.matchWrap();
            rowLp.topMargin = Ui.dp(context, topMarginDp);
            for (int col = 0; col < safeColumns; col++) {
                int index = rowIndex * safeColumns + col;
                if (index >= labels.length) break;
                final int selectedIndex = index;
                TextView tv = Ui.text(context, labels[index], 13,
                        palette.onSurfaceVariant, 600);
                tv.setGravity(Gravity.CENTER);
                tv.setPadding(Ui.dp(context, horizontalPadDp), Ui.dp(context, 10),
                        Ui.dp(context, horizontalPadDp), Ui.dp(context, 10));
                tv.setClickable(true);
                tv.setFocusable(true);
                tv.setOnClickListener(v -> group.select(selectedIndex, true));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (col > 0) lp.setMarginStart(Ui.dp(context, 8));
                row.addView(tv, lp);
                views[index] = tv;
            }
            parent.addView(row, rowLp);
        }
        group.styleAll();
        return group;
    }

    public static ChoiceGroup row(Context context, Theme.Palette palette, LinearLayout parent,
                                  String[] labels, int horizontalPadDp, int topMarginDp,
                                  int initialIndex) {
        int columns = labels == null ? 0 : labels.length;
        return grid(context, palette, parent, labels, Math.max(1, columns),
                horizontalPadDp, topMarginDp, initialIndex);
    }

    public int selectedIndex() {
        return selected[0];
    }

    /** True once the user has explicitly tapped an option. */
    public boolean isChanged() {
        return changed;
    }

    public void setOnChangeListener(OnChangeListener listener) {
        this.listener = listener;
    }

    public void select(int index, boolean userInitiated) {
        if (index < 0 || index >= views.length) return;
        selected[0] = index;
        if (userInitiated) changed = true;
        styleAll();
        if (listener != null) listener.onChanged(index);
    }

    private void styleAll() {
        for (int i = 0; i < views.length; i++) {
            TextView tv = views[i];
            if (tv == null) continue;
            styleOption(context, palette, tv, i == selected[0]);
        }
    }

    /** Shared selected/unselected chip styling for compact single-choice controls. */
    public static void styleOption(Context context, Theme.Palette palette,
                                   TextView tv, boolean selected) {
        tv.setBackground(Ui.choiceBackground(context, palette, selected, 12));
        tv.setTextColor(selected ? palette.onPrimaryContainer : palette.onSurfaceVariant);
        tv.setTypeface(Ui.typeface("sans-serif", selected ? 700 : 600));
    }
}
