package com.mojian.writer.domain;

import com.mojian.writer.model.Book;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Pure filtering and sorting rules for the bookshelf. */
public final class ShelfQuery {
    public static final int SORT_EDITED = 0;
    public static final int SORT_WORDS = 1;
    public static final int SORT_CREATED = 2;
    public static final int SORT_STATUS = 3;

    private ShelfQuery() {
    }

    public static int clampSort(int sortMode) {
        return Math.max(SORT_EDITED, Math.min(SORT_STATUS, sortMode));
    }

    public static List<Book> sortedByEdited(List<Book> books) {
        List<Book> copy = new ArrayList<>(books);
        Collections.sort(copy, (a, b) -> Long.compare(b.updatedAt, a.updatedAt));
        return copy;
    }

    /** Books on the shelf after applying the chosen status/genre filter and sort order. */
    public static List<Book> filteredSorted(List<Book> books, int sortMode,
                                            int statusFilter, String genreFilter) {
        List<Book> result = new ArrayList<>();
        for (Book b : books) {
            if (statusFilter >= 0 && b.status != statusFilter) continue;
            if (genreFilter != null && !genreFilter.isEmpty()) {
                String bookGenre = b.genre == null ? Book.DEFAULT_GENRE : b.genre;
                // Sample books use compound labels like "悬疑 · 都市"; a genre
                // filter should match any part of the label.
                if (!bookGenre.equals(genreFilter) && !bookGenre.contains(genreFilter)) {
                    continue;
                }
            }
            result.add(b);
        }
        final int sort = clampSort(sortMode);
        Collections.sort(result, (a, b) -> {
            switch (sort) {
                case SORT_WORDS: {
                    int c = Integer.compare(b.wordCount(), a.wordCount());
                    return c != 0 ? c : Long.compare(b.updatedAt, a.updatedAt);
                }
                case SORT_CREATED: {
                    int c = Long.compare(b.createdAt, a.createdAt);
                    return c != 0 ? c : b.displayTitle().compareTo(a.displayTitle());
                }
                case SORT_STATUS: {
                    int c = Integer.compare(Book.clampStatus(a.status), Book.clampStatus(b.status));
                    return c != 0 ? c : Long.compare(b.updatedAt, a.updatedAt);
                }
                default:
                    return Long.compare(b.updatedAt, a.updatedAt);
            }
        });
        return result;
    }
}
