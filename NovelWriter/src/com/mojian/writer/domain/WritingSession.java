package com.mojian.writer.domain;

import java.time.LocalDate;

/**
 * Tracks one editor session's contribution to the daily writing goal,
 * including crossing midnight without losing the previous day's words.
 */
public final class WritingSession {
    /** Persistence boundary required by the session; implemented by Store. */
    public interface DailyStore {
        int getDailyWords(LocalDate date);
        void setDailyWords(LocalDate date, int count, boolean persist);
        int getDailyGoal();
    }

    /** Result of recalculating counts after a text change. */
    public static final class Update {
        public final int sessionDelta;
        public final int currentToday;
        public final int goal;
        public final boolean dayRolledOver;
        public final boolean goalJustReached;

        Update(int sessionDelta, int currentToday, int goal,
               boolean dayRolledOver, boolean goalJustReached) {
            this.sessionDelta = sessionDelta;
            this.currentToday = currentToday;
            this.goal = goal;
            this.dayRolledOver = dayRolledOver;
            this.goalJustReached = goalJustReached;
        }
    }

    private final DailyStore store;
    private final int sessionStartWords;
    private LocalDate sessionDate;
    private int dayBaseWords;
    private int dayBaseToday;
    private int currentToday;
    private int sessionDelta;
    private boolean goalNotified;

    public WritingSession(DailyStore store, LocalDate today, int chapterWords) {
        this.store = store;
        this.sessionDate = today;
        this.sessionStartWords = Math.max(0, chapterWords);
        this.dayBaseWords = this.sessionStartWords;
        this.dayBaseToday = Math.max(0, store.getDailyWords(today));
        this.currentToday = dayBaseToday;
        this.goalNotified = dayBaseToday >= goal();
    }

    /**
     * Recalculates the session delta and today's total. When the calendar day
     * changes, the previous day's count is persisted first and the new day is
     * baselined against the current chapter length.
     */
    public Update update(int chapterWords, LocalDate today) {
        boolean rolledOver = false;
        if (!today.equals(sessionDate)) {
            store.setDailyWords(sessionDate, currentToday, true);
            sessionDate = today;
            dayBaseToday = Math.max(0, store.getDailyWords(today));
            dayBaseWords = Math.max(0, chapterWords);
            currentToday = dayBaseToday;
            goalNotified = dayBaseToday >= goal();
            rolledOver = true;
        }
        int count = Math.max(0, chapterWords);
        sessionDelta = count - sessionStartWords;
        currentToday = Math.max(0, dayBaseToday + (count - dayBaseWords));
        store.setDailyWords(sessionDate, currentToday, false);
        int goal = goal();
        boolean justReached = !goalNotified && dayBaseToday < goal && currentToday >= goal;
        if (justReached) goalNotified = true;
        return new Update(sessionDelta, currentToday, goal, rolledOver, justReached);
    }

    public LocalDate sessionDate() {
        return sessionDate;
    }

    public int currentToday() {
        return currentToday;
    }

    public int sessionDelta() {
        return sessionDelta;
    }

    public boolean goalNotified() {
        return goalNotified;
    }

    private int goal() {
        return Math.max(1, store.getDailyGoal());
    }
}
