package com.es.browser.translate;

import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Quick online translation.
 *
 * <p>The on-device engine needs a model download and works offline, but the
 * user often wants the page in another language right now. This class sends
 * the page text to the public translation endpoint of Google and falls back
 * to MyMemory when Google refuses the request, so the page is translated
 * inside the app without opening any other site.
 *
 * <p>Because the text leaves the device, the browser always warns about it
 * before this path is used.
 */
public final class OnlineTranslator {

    /** Receives the result on the main thread. */
    public interface Callback {
        void onProgress(int done, int total);
        void onFinished(List<String> translated);
        void onFailed(String reason);
    }

    /** Characters sent in one request; longer texts are split. */
    private static final int CHUNK_SIZE = 700;
    private static final int CONNECT_TIMEOUT = 6000;
    private static final int READ_TIMEOUT = 12000;
    private static final int WORKERS = 3;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private OnlineTranslator() {}

    /** Translates every block and reports the result on the main thread. */
    public static void translate(final List<String> sources, final String sourceLanguage,
                                 final String targetLanguage, final Callback callback) {
        if (sources == null || sources.isEmpty()) {
            callback.onFailed("لا يوجد نص قابل للترجمة في هذه الصفحة");
            return;
        }
        new Thread(new Runnable() {
            @Override public void run() {
                runTranslation(sources, sourceLanguage, targetLanguage, callback);
            }
        }, "MyBrowser-OnlineTranslator").start();
    }

    /** The worker that talks to the network and fills the results. */
    private static void runTranslation(final List<String> sources, final String sourceLanguage,
                                       final String targetLanguage, final Callback callback) {
        final String source = TextUtils.isEmpty(sourceLanguage) ? "auto" : sourceLanguage;
        final String target = TextUtils.isEmpty(targetLanguage) ? "ar" : targetLanguage;
        final String[] results = new String[sources.size()];
        final int[] done = {0};
        final int[] failures = {0};

        ExecutorService pool = Executors.newFixedThreadPool(WORKERS);
        for (int i = 0; i < sources.size(); i++) {
            final int index = i;
            pool.execute(new Runnable() {
                @Override public void run() {
                    String value = null;
                    try {
                        value = translateText(sources.get(index), source, target);
                    } catch (Exception ignored) {
                        value = null;
                    }
                    results[index] = value;
                    int finished;
                    synchronized (done) {
                        done[0]++;
                        if (value == null) failures[0]++;
                        finished = done[0];
                    }
                    postProgress(callback, finished, sources.size());
                }
            });
        }
        pool.shutdown();
        try {
            pool.awaitTermination(150, TimeUnit.SECONDS);
        } catch (Exception ignored) { }

        final List<String> output = new ArrayList<String>(sources.size());
        int missing = 0;
        for (int i = 0; i < results.length; i++) {
            String value = results[i];
            if (value == null) {
                missing++;
                value = sources.get(i);
            }
            output.add(value);
        }
        if (missing > 0 && missing == sources.size()) {
            postFailed(callback, "تعذّر الوصول إلى خدمة الترجمة عبر الإنترنت؛ "
                    + "تحقق من الاتصال أو جرّب «الترجمة على الجهاز»");
            return;
        }
        postFinished(callback, output);
    }

    /** Translates one block, split into requests that the endpoint accepts. */
    private static String translateText(String text, String source, String target)
            throws Exception {
        if (text == null || text.length() == 0) return "";
        List<String> chunks = split(text);
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < chunks.size(); i++) {
            String chunk = chunks.get(i);
            String translated = null;
            try {
                translated = viaGoogle(chunk, source, target);
            } catch (Exception error) {
                try {
                    translated = viaMyMemory(chunk, source, target);
                } catch (Exception second) {
                    translated = null;
                }
            }
            if (translated == null) throw new IllegalStateException("translation failed");
            if (result.length() > 0) result.append(' ');
            result.append(translated);
        }
        return result.toString();
    }

    /** Splits a long text into request sized pieces, preferring word breaks. */
    static List<String> split(String text) {
        ArrayList<String> chunks = new ArrayList<String>();
        int start = 0;
        while (start < text.length()) {
            int end = Math.min(text.length(), start + CHUNK_SIZE);
            if (end < text.length()) {
                int space = text.lastIndexOf(' ', end);
                if (space > start + CHUNK_SIZE / 2) end = space;
            }
            chunks.add(text.substring(start, end));
            start = end;
            while (start < text.length() && text.charAt(start) == ' ') start++;
        }
        return chunks;
    }

    /** Translates through the public endpoint of Google Translate. */
    private static String viaGoogle(String text, String source, String target) throws Exception {
        String url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl="
                + encode(source) + "&tl=" + encode(target) + "&dt=t&q=" + encode(text);
        String body = read(url);
        JSONArray root = new JSONArray(body);
        JSONArray sentences = root.optJSONArray(0);
        if (sentences == null) throw new IllegalStateException("unexpected answer");
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < sentences.length(); i++) {
            JSONArray sentence = sentences.optJSONArray(i);
            if (sentence == null) continue;
            String part = sentence.optString(0, "");
            if (part.length() > 0) result.append(part);
        }
        if (result.length() == 0) throw new IllegalStateException("empty answer");
        return result.toString();
    }

    /** Falls back to MyMemory when Google does not answer. */
    private static String viaMyMemory(String text, String source, String target) throws Exception {
        String from = source.equals("auto") ? "en" : source;
        String url = "https://api.mymemory.translated.net/get?q=" + encode(text)
                + "&langpair=" + encode(from) + "%7C" + encode(target);
        String body = read(url);
        JSONObject root = new JSONObject(body);
        Object data = root.opt("responseData");
        if (!(data instanceof JSONObject)) throw new IllegalStateException("unexpected answer");
        String translated = ((JSONObject) data).optString("translatedText", "");
        if (translated.length() == 0) throw new IllegalStateException("empty answer");
        return decodeEntities(translated);
    }

    /** Reads a plain text answer. */
    private static String read(String url) throws Exception {
        HttpURLConnection connection = null;
        BufferedReader reader = null;
        try {
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setConnectTimeout(CONNECT_TIMEOUT);
            connection.setReadTimeout(READ_TIMEOUT);
            connection.setRequestProperty("User-Agent", "Mozilla/5.0 MyBrowser");
            connection.setRequestProperty("Accept", "*/*");
            InputStream input = connection.getInputStream();
            reader = new BufferedReader(new InputStreamReader(input, "UTF-8"));
            StringBuilder response = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) response.append(line);
            return response.toString();
        } finally {
            try { if (reader != null) reader.close(); } catch (Exception ignored) { }
            if (connection != null) connection.disconnect();
        }
    }

    /** Encodes a value for a query string. */
    private static String encode(String value) throws Exception {
        return URLEncoder.encode(value == null ? "" : value, "UTF-8");
    }

    /** Turns the few HTML entities MyMemory returns back into characters. */
    static String decodeEntities(String text) {
        if (text == null) return "";
        return text.replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
                .replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'")
                .replace("&nbsp;", " ");
    }

    /** Progress on the main thread. */
    private static void postProgress(final Callback callback, final int done, final int total) {
        MAIN.post(new Runnable() {
            @Override public void run() { callback.onProgress(done, total); }
        });
    }

    /** Result on the main thread. */
    private static void postFinished(final Callback callback, final List<String> translated) {
        MAIN.post(new Runnable() {
            @Override public void run() { callback.onFinished(translated); }
        });
    }

    /** Failure on the main thread. */
    private static void postFailed(final Callback callback, final String reason) {
        MAIN.post(new Runnable() {
            @Override public void run() { callback.onFailed(reason); }
        });
    }
}
