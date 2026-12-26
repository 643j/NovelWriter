package com.mojian.writer.domain;

import java.util.ArrayDeque;

/**
 * Undo/redo snapshots for a single editor session.
 *
 * <p>Rapid keystrokes inside the merge window are folded into one history step;
 * programmatic replacements (find/replace, one-click typography) are recorded
 * explicitly as a single undoable step. All methods are synchronous and free
 * of Android dependencies so the timing rules can be unit-tested.</p>
 */
public final class EditHistory {
    public static final int MAX_STEPS = 100;
    public static final long MERGE_WINDOW_MS = 700L;

    private final ArrayDeque<String> undoStack = new ArrayDeque<>();
    private final ArrayDeque<String> redoStack = new ArrayDeque<>();
    private String baseline;
    private long baselineTime;

    public EditHistory(String initialText, long now) {
        baseline = initialText == null ? "" : initialText;
        baselineTime = now;
    }

    public String baseline() {
        return baseline;
    }

    /**
     * Records a user edit. If more than the merge window elapsed since the
     * previous edit, the previous baseline becomes an undo snapshot and the
     * redo stack is invalidated.
     */
    public void onUserEdit(String text, long now) {
        String value = text == null ? "" : text;
        if (now - baselineTime > MERGE_WINDOW_MS) {
            pushUndoSnapshot(baseline);
            redoStack.clear();
        }
        baseline = value;
        baselineTime = now;
    }

    /** Updates the merge baseline after a programmatic text replacement. */
    public void resetBaseline(String text, long now) {
        baseline = text == null ? "" : text;
        baselineTime = now;
    }

    /**
     * Records a single programmatic replacement as one undo step and clears
     * redo history, matching find/replace and one-click typography behaviour.
     */
    public void recordProgrammaticChange(String before, String after, long now) {
        pushUndoSnapshot(before);
        redoStack.clear();
        baseline = after == null ? "" : after;
        baselineTime = now;
    }

    /** Pops one undo snapshot, or returns {@code null} when history is empty. */
    public String undo(String currentText, long now) {
        if (undoStack.isEmpty()) return null;
        String current = currentText == null ? "" : currentText;
        String previous = undoStack.pop();
        if (redoStack.isEmpty() || !current.equals(redoStack.peek())) {
            redoStack.push(current);
            if (redoStack.size() > MAX_STEPS) redoStack.removeLast();
        }
        baseline = previous;
        baselineTime = now;
        return previous;
    }

    /** Pops one redo snapshot, or returns {@code null} when history is empty. */
    public String redo(String currentText, long now) {
        if (redoStack.isEmpty()) return null;
        String current = currentText == null ? "" : currentText;
        String next = redoStack.pop();
        pushUndoSnapshot(current);
        baseline = next;
        baselineTime = now;
        return next;
    }

    public boolean canUndo() {
        return !undoStack.isEmpty();
    }

    public boolean canRedo() {
        return !redoStack.isEmpty();
    }

    public int undoDepth() {
        return undoStack.size();
    }

    public int redoDepth() {
        return redoStack.size();
    }

    private void pushUndoSnapshot(String snapshot) {
        if (snapshot == null) return;
        if (!undoStack.isEmpty() && snapshot.equals(undoStack.peek())) return;
        undoStack.push(snapshot);
        if (undoStack.size() > MAX_STEPS) undoStack.removeLast();
    }
}
