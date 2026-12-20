package com.mojian.writer.ui;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** Material 3 style single-select segmented control. */
public class SegmentedView extends LinearLayout {
    public interface OnSelectListener {
        void onSelect(int index);
    }

    private final Theme.Palette palette;
    private final List<TextView> segments = new ArrayList<>();
    private int selected;
    private OnSelectListener listener;

    public SegmentedView(Context context, Theme.Palette palette, String[] labels,
                         int selected, OnSelectListener listener) {
        super(context);
        this.palette = palette;
        this.selected = selected;
        this.listener = listener;
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        setPadding(Ui.dp(context, 4), Ui.dp(context, 4), Ui.dp(context, 4), Ui.dp(context, 4));
        setBackground(Ui.rounded(palette.surfaceHighest, Ui.dp(context, 999)));

        for (int i = 0; i < labels.length; i++) {
            final int index = i;
            TextView tv = new TextView(context);
            tv.setText(labels[i]);
            tv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13);
            tv.setGravity(Gravity.CENTER);
            tv.setSingleLine(true);
            tv.setIncludeFontPadding(false);
            tv.setPadding(Ui.dp(context, 8), Ui.dp(context, 10), Ui.dp(context, 8), Ui.dp(context, 10));
            tv.setClickable(true);
            tv.setFocusable(true);
            tv.setOnClickListener(v -> select(index, true));
            LayoutParams lp = new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(Ui.dp(context, 2), 0, Ui.dp(context, 2), 0);
            addView(tv, lp);
            segments.add(tv);
        }
        refresh();
    }

    public void setSelected(int index) {
        if (index < 0 || index >= segments.size()) return;
        selected = index;
        refresh();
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
        refresh();
        if (notify && listener != null) listener.onSelect(index);
    }

    private void refresh() {
        Context c = getContext();
        float radius = Ui.dp(c, 999);
        for (int i = 0; i < segments.size(); i++) {
            TextView tv = segments.get(i);
            boolean active = i == selected;
            int bg = active ? palette.primaryContainer : Color.TRANSPARENT;
            tv.setBackground(Ui.selectable(bg, radius, palette.ripple));
            tv.setTextColor(active ? palette.onPrimaryContainer : palette.onSurfaceVariant);
            tv.setTypeface(Ui.typeface("sans-serif", active ? 700 : 500));
        }
    }
}
