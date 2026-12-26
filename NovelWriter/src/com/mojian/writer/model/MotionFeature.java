package com.mojian.writer.model;

/**
 * Stable identifiers and SharedPreferences keys for the fine-grained motion
 * switches. The array order is the persistence contract: never reorder or
 * rename existing entries, only append new ones and bump the preference
 * migration path if a future change requires it.
 */
public final class MotionFeature {
    public static final int SCREEN_TRANSITIONS = 0;
    public static final int TAB_TRANSITIONS = 1;
    public static final int OVERLAYS = 2;
    public static final int THEME_TRANSITIONS = 3;
    public static final int LIST_DATA = 4;
    public static final int COVER_FLIGHT = 5;
    public static final int PRESS_NAV = 6;
    public static final int CONTROLS = 7;
    public static final int SNACKBAR = 8;
    public static final int COUNT = 9;

    /** Keys persisted in SharedPreferences and JSON backups. */
    public static final String[] PREF_KEYS = {
            "motion_screen_transitions",
            "motion_tab_transitions",
            "motion_overlays",
            "motion_theme_transitions",
            "motion_list_data",
            "motion_cover_flight",
            "motion_press_nav",
            "motion_controls",
            "motion_snackbar"
    };

    private MotionFeature() {
    }
}
