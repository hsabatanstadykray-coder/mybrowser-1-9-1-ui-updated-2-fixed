package com.es.browser;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Verifies the suggestion list that feeds the search field.
 *
 * <p>These are the exact rules that keep the app alive when a suggestion is
 * picked: the list is replaced in one step, a stale position never throws,
 * and reading while the list is being replaced is safe.
 */
public class SuggestionListTest {

    @Test
    public void replaceSwapsTheWholeList() {
        SuggestionList list = new SuggestionList();
        list.replace(Arrays.asList("a", "b", "c"));
        assertEquals(3, list.size());
        assertEquals("a", list.get(0));
        assertEquals("c", list.get(2));

        list.replace(Arrays.asList("x"));
        assertEquals(1, list.size());
        assertEquals("x", list.get(0));
    }

    @Test
    public void stalePositionReturnsNullInsteadOfThrowing() {
        SuggestionList list = new SuggestionList();
        list.replace(Arrays.asList("a", "b"));
        assertNull(list.get(-1));
        assertNull(list.get(2));
        assertNull(list.get(999));
    }

    @Test
    public void emptyListHasNoItems() {
        SuggestionList list = new SuggestionList();
        assertEquals(0, list.size());
        assertNull(list.get(0));
        list.replace(null);
        assertEquals(0, list.size());
    }

    @Test
    public void snapshotIsAnIndependentCopy() {
        SuggestionList list = new SuggestionList();
        list.replace(Arrays.asList("a", "b"));
        ArrayList<String> copy = list.snapshot();
        list.replace(Arrays.asList("c"));
        assertEquals(2, copy.size());
        assertEquals("a", copy.get(0));
        assertEquals("c", list.get(0));
    }

    @Test
    public void readingWhileReplacingNeverThrows() throws Exception {
        final SuggestionList list = new SuggestionList();
        list.replace(Arrays.asList("start"));

        final List<Throwable> failures = new ArrayList<Throwable>();
        final boolean[] running = { true };

        Thread writer = new Thread(new Runnable() {
            @Override public void run() {
                try {
                    while (running[0]) {
                        list.replace(Arrays.asList("a", "b", "c", "d", "e"));
                        list.replace(Arrays.asList("a"));
                        list.replace(new ArrayList<String>());
                    }
                } catch (Throwable error) {
                    synchronized (failures) { failures.add(error); }
                }
            }
        });

        Thread reader = new Thread(new Runnable() {
            @Override public void run() {
                try {
                    while (running[0]) {
                        for (int i = -2; i < 12; i++) {
                            // A stale position must give null, never an exception.
                            list.get(i);
                        }
                        list.snapshot();
                    }
                } catch (Throwable error) {
                    synchronized (failures) { failures.add(error); }
                }
            }
        });

        writer.start();
        reader.start();
        Thread.sleep(250);
        running[0] = false;
        writer.join(2000);
        reader.join(2000);

        synchronized (failures) {
            assertTrue("the list was read while it changed: " + failures, failures.isEmpty());
        }
    }
}
