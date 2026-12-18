package com.es.browser;

import java.util.ArrayList;
import java.util.List;

/**
 * The suggestions shown under the search field.
 *
 * <p>The AutoCompleteTextView runs its filter on a worker thread while the
 * UI thread replaces the results. Reading the list without a lock is what
 * made the app crash the moment a suggestion was picked, so every read and
 * every write goes through the same lock, and a position that went stale in
 * the meantime returns null instead of throwing.
 */
public final class SuggestionList {

    private final Object lock = new Object();
    private final ArrayList<String> items = new ArrayList<String>();

    /** Number of suggestions currently held. */
    public int size() {
        synchronized (lock) {
            return items.size();
        }
    }

    /**
     * The suggestion at the given position.
     *
     * @return the suggestion, or null when the position is out of range.
     */
    public String get(int position) {
        synchronized (lock) {
            if (position < 0 || position >= items.size()) return null;
            return items.get(position);
        }
    }

    /** Replaces the whole list in one atomic step. */
    public void replace(List<String> values) {
        synchronized (lock) {
            items.clear();
            if (values != null) items.addAll(values);
        }
    }

    /** A stable copy of the list, safe to use from the filter thread. */
    public ArrayList<String> snapshot() {
        synchronized (lock) {
            return new ArrayList<String>(items);
        }
    }
}
