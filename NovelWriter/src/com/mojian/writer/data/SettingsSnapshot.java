package com.mojian.writer.data;

import com.mojian.writer.model.MotionFeature;

import java.util.Arrays;

/** Immutable-by-convention value object used to exchange preferences with backups. */
public final class SettingsSnapshot {
    public int themeMode;
    public int colorScheme;
    public int fontSize;
    public float lineSpacing;
    public int paragraphSpacing;
    public int firstLineIndent;
    public int fontFamily;
    public int paperStyle;
    public int dailyGoal;
    public boolean autoSave;
    public boolean animationsEnabled;
    public boolean[] motionFeatures = new boolean[MotionFeature.COUNT];

    public SettingsSnapshot copy() {
        SettingsSnapshot copy = new SettingsSnapshot();
        copy.themeMode = themeMode;
        copy.colorScheme = colorScheme;
        copy.fontSize = fontSize;
        copy.lineSpacing = lineSpacing;
        copy.paragraphSpacing = paragraphSpacing;
        copy.firstLineIndent = firstLineIndent;
        copy.fontFamily = fontFamily;
        copy.paperStyle = paperStyle;
        copy.dailyGoal = dailyGoal;
        copy.autoSave = autoSave;
        copy.animationsEnabled = animationsEnabled;
        copy.motionFeatures = new boolean[MotionFeature.COUNT];
        if (motionFeatures != null) {
            System.arraycopy(motionFeatures, 0, copy.motionFeatures, 0,
                    Math.min(motionFeatures.length, copy.motionFeatures.length));
        }
        return copy;
    }

    public static SettingsSnapshot defaults() {
        SettingsSnapshot snapshot = new SettingsSnapshot();
        snapshot.themeMode = 0;
        snapshot.colorScheme = 0;
        snapshot.fontSize = 18;
        snapshot.lineSpacing = 1.5f;
        snapshot.paragraphSpacing = 1;
        snapshot.firstLineIndent = 2;
        snapshot.fontFamily = 0;
        snapshot.paperStyle = 0;
        snapshot.dailyGoal = 1000;
        snapshot.autoSave = true;
        snapshot.animationsEnabled = true;
        Arrays.fill(snapshot.motionFeatures, true);
        return snapshot;
    }
}
