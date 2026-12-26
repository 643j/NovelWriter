package com.mojian.writer.ui;

import android.text.TextPaint;
import android.text.style.CharacterStyle;
import android.text.style.UpdateAppearance;

/**
 * Highlights a partial (possibly multi-line) manuscript span with a soft tinted
 * background and a coloured underline in the issue's accent colour.
 */
public class ProofreadUnderlineSpan extends CharacterStyle implements UpdateAppearance {
    private final int backgroundColor;
    private final int underlineColor;
    private final float underlineThicknessPx;

    public ProofreadUnderlineSpan(int backgroundColor, int underlineColor, float underlineThicknessPx) {
        this.backgroundColor = backgroundColor;
        this.underlineColor = underlineColor;
        this.underlineThicknessPx = underlineThicknessPx;
    }

    @Override
    public void updateDrawState(TextPaint ds) {
        ds.bgColor = backgroundColor;
        ds.setUnderlineText(true);
        ds.underlineColor = underlineColor;
        ds.underlineThickness = underlineThicknessPx;
    }
}
