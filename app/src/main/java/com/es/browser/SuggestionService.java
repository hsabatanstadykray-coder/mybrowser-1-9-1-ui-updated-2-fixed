package com.es.browser;

import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Locale;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;

/**
 * Address bar suggestions.
 *
 * <p>Local matches come from the in-memory entry store, so they are instant.
 * Live Google suggestions are debounced, fetched on a background thread and
 * discarded when a newer keystroke has already been issued.
 */
public final class SuggestionService {

    /** Receives merged suggestion results on the UI thread. */
    public interface Callback {
        void onSuggestions(ArrayList<String> values, String query, int requestId);
    }

    /** Short pause before the remote lookup, so the list feels instant. */
    private static final long DEBOUNCE_MS = 140L;
    private static final int MAX_RESULTS = 10;
    private static final int CONNECT_TIMEOUT_MS = 2500;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final EntryStore history;
    private final EntryStore bookmarks;
    private final Callback callback;

    private Runnable pending;
    private int requestId;

    public SuggestionService(EntryStore history, EntryStore bookmarks, Callback callback) {
        this.history = history;
        this.bookmarks = bookmarks;
        this.callback = callback;
    }

    /** Local suggestions only; used while typing. */
    public ArrayList<String> local(String query) {
        LinkedHashSet<String> merged = new LinkedHashSet<String>();
        merged.addAll(history.search(query, 5));
        merged.addAll(bookmarks.search(query, 5));
        return new ArrayList<String>(merged);
    }

    /** Cancels any scheduled remote lookup. */
    public void cancel() {
        requestId++;
        if (pending != null) {
            handler.removeCallbacks(pending);
            pending = null;
        }
    }

    /** Schedules a debounced remote lookup for the given query. */
    public void request(final String query, final String userAgent) {
        cancel();
        final int id = requestId;
        pending = new Runnable() {
            @Override public void run() {
                pending = null;
                fetch(query, id, userAgent);
            }
        };
        handler.postDelayed(pending, DEBOUNCE_MS);
    }

    private void fetch(final String query, final int id, final String userAgent) {
        new Thread(new Runnable() {
            @Override public void run() {
                HttpURLConnection connection = null;
                BufferedReader reader = null;
                try {
                    URL url = new URL("https://suggestqueries.google.com/complete/search?client=firefox&q="
                            + Uri.encode(query));
                    connection = (HttpURLConnection) url.openConnection();
                    connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
                    connection.setReadTimeout(CONNECT_TIMEOUT_MS);
                    connection.setRequestProperty("User-Agent",
                            TextUtils.isEmpty(userAgent) ? "Mozilla/5.0 MyBrowser" : userAgent);
                    if (connection instanceof HttpsURLConnection && android.os.Build.VERSION.SDK_INT < 20) {
                        try {
                            SSLContext tls12 = SSLContext.getInstance("TLSv1.2");
                            tls12.init(null, null, null);
                            ((HttpsURLConnection) connection).setSSLSocketFactory(tls12.getSocketFactory());
                        } catch (Exception ignored) { }
                    }
                    InputStream input = connection.getInputStream();
                    reader = new BufferedReader(new InputStreamReader(input, "UTF-8"));
                    StringBuilder response = new StringBuilder();
                    String line;
                    while ((line = reader.readLine()) != null) response.append(line);
                    org.json.JSONArray root = new org.json.JSONArray(response.toString());
                    org.json.JSONArray values = root.optJSONArray(1);
                    final LinkedHashSet<String> merged = new LinkedHashSet<String>(local(query));
                    if (values != null) {
                        for (int i = 0; i < values.length() && merged.size() < MAX_RESULTS; i++) {
                            String suggestion = values.optString(i, "").trim();
                            if (!TextUtils.isEmpty(suggestion)) merged.add(suggestion);
                        }
                    }
                    final ArrayList<String> result = new ArrayList<String>(merged);
                    handler.post(new Runnable() {
                        @Override public void run() {
                            if (id == requestId) callback.onSuggestions(result, query, id);
                        }
                    });
                } catch (Exception ignored) {
                    // The local suggestions stay available when Google is unreachable.
                } finally {
                    try { if (reader != null) reader.close(); } catch (Exception ignored) { }
                    if (connection != null) connection.disconnect();
                }
            }
        }, "MyBrowser-Suggestions").start();
    }

    /** True when the text looks like a URL rather than a search term. */
    public static boolean looksLikeAddress(String text) {
        if (TextUtils.isEmpty(text)) return false;
        String lower = text.toLowerCase(Locale.US);
        return lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("file://")
                || lower.startsWith("www.") || (text.contains(".") && !text.contains(" "));
    }
}
