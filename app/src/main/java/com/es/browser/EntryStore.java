package com.es.browser;

import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Stored page entries (history, bookmarks, read-later).
 *
 * <p>Entries are kept in memory so that typing in the address bar never parses
 * JSON on the UI thread, and writes are pushed to a background executor. The
 * list is capped so it cannot grow without bound.
 */
public final class EntryStore {

    public static final int MAX_ENTRIES = 400;

    /** One stored page. */
    public static final class Entry {
        public final String url;
        public final String title;

        Entry(String url, String title) {
            this.url = url;
            this.title = title;
        }
    }

    private final SharedPreferences preferences;
    private final String key;
    private final List<Entry> entries = new ArrayList<Entry>();
    private final Object lock = new Object();
    private final ExecutorService writer = Executors.newSingleThreadExecutor();

    public EntryStore(SharedPreferences preferences, String key) {
        this.preferences = preferences;
        this.key = key;
        load();
    }

    private void load() {
        String raw = preferences.getString(key, "[]");
        JSONArray array;
        try {
            array = new JSONArray(raw == null ? "[]" : raw);
        } catch (JSONException error) {
            array = new JSONArray();
        }
        synchronized (lock) {
            entries.clear();
            int count = Math.min(array.length(), MAX_ENTRIES);
            for (int i = 0; i < count; i++) {
                JSONObject item = array.optJSONObject(i);
                if (item == null) continue;
                String url = item.optString("url", "");
                if (url.length() == 0) continue;
                entries.add(new Entry(url, item.optString("title", "")));
            }
        }
    }

    /** Adds or promotes an entry. Newest first, duplicates removed. */
    public void add(final String url, final String title) {
        if (url == null || url.length() == 0) return;
        synchronized (lock) {
            for (int i = entries.size() - 1; i >= 0; i--) {
                if (entries.get(i).url.equals(url)) entries.remove(i);
            }
            entries.add(0, new Entry(url, title == null ? "" : title));
            while (entries.size() > MAX_ENTRIES) entries.remove(entries.size() - 1);
        }
        persist();
    }

    /** Removes an entry by URL. */
    public void remove(final String url) {
        boolean changed = false;
        synchronized (lock) {
            for (int i = entries.size() - 1; i >= 0; i--) {
                if (entries.get(i).url.equals(url)) { entries.remove(i); changed = true; }
            }
        }
        if (changed) persist();
    }

    public void clear() {
        synchronized (lock) { entries.clear(); }
        persist();
    }

    /** Snapshot of the current entries, newest first. */
    public ArrayList<Entry> snapshot() {
        synchronized (lock) {
            return new ArrayList<Entry>(entries);
        }
    }

    public int size() {
        synchronized (lock) { return entries.size(); }
    }

    /** Case-insensitive title/url search used for the local suggestions. */
    public ArrayList<String> search(String query, int limit) {
        LinkedHashSet<String> matches = new LinkedHashSet<String>();
        if (query == null || query.length() == 0) return new ArrayList<String>(matches);
        String needle = query.toLowerCase(Locale.US);
        synchronized (lock) {
            for (int i = 0; i < entries.size() && matches.size() < limit; i++) {
                Entry entry = entries.get(i);
                String title = entry.title == null ? "" : entry.title.toLowerCase(Locale.US);
                String url = entry.url == null ? "" : entry.url.toLowerCase(Locale.US);
                if (title.contains(needle) || url.contains(needle)) matches.add(entry.url);
            }
        }
        return new ArrayList<String>(matches);
    }

    /** Serialises and writes on a background thread; the UI thread never blocks. */
    private void persist() {
        final JSONArray array = new JSONArray();
        synchronized (lock) {
            for (int i = 0; i < entries.size(); i++) {
                Entry entry = entries.get(i);
                JSONObject item = new JSONObject();
                try {
                    item.put("url", entry.url);
                    item.put("title", entry.title);
                    item.put("at", System.currentTimeMillis());
                    array.put(item);
                } catch (JSONException ignored) { }
            }
        }
        final String payload = array.toString();
        writer.execute(new Runnable() {
            @Override public void run() {
                // Runs on a background thread, so a synchronous write is safe here.
                preferences.edit().putString(key, payload).commit();
            }
        });
    }

    /** Blocks until pending writes are flushed; used before a full data wipe. */
    public void flushNow() {
        final JSONArray array = new JSONArray();
        synchronized (lock) {
            for (int i = 0; i < entries.size(); i++) {
                Entry entry = entries.get(i);
                JSONObject item = new JSONObject();
                try {
                    item.put("url", entry.url);
                    item.put("title", entry.title);
                    array.put(item);
                } catch (JSONException ignored) { }
            }
        }
        preferences.edit().putString(key, array.toString()).commit();
    }
}
