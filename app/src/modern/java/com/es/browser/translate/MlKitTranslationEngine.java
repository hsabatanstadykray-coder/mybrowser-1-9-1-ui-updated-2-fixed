package com.es.browser.translate;

import android.text.TextUtils;

import com.google.mlkit.nl.translate.TranslateLanguage;
import com.google.mlkit.nl.translate.Translation;
import com.google.mlkit.nl.translate.Translator;
import com.google.mlkit.nl.translate.TranslatorOptions;

import java.util.ArrayList;
import java.util.List;

/**
 * On-device page translation backed by ML Kit.
 *
 * <p>The language model is downloaded once from Google and the page text is
 * then translated locally: no page content leaves the device, and there is no
 * CAPTCHA or quota to hit. A failed model download is reported so the caller
 * can fall back to the Google Translate overlay.
 */
public final class MlKitTranslationEngine implements TranslationEngine {

    private static final int IN_FLIGHT = 4;

    private Translator translator;
    private String loadedSource;
    private String loadedTarget;

    @Override public boolean isSupported() {
        return true;
    }

    @Override public void translateAll(final List<String> sources, final String sourceLanguage,
                                        final String targetLanguage, final Listener listener) {
        if (sources == null || sources.isEmpty()) {
            listener.onFailed("لا يوجد نص قابل للترجمة في هذه الصفحة");
            return;
        }
        final String source = toMlKitLanguage(sourceLanguage);
        final String target = toMlKitLanguage(targetLanguage);
        final Translator engine;
        try {
            engine = ensureTranslator(source, target);
        } catch (Exception error) {
            listener.onFailed("تعذّر تجهيز محرك الترجمة: " + describe(error));
            return;
        }
        engine.downloadModelIfNeeded()
                .addOnSuccessListener(new com.google.android.gms.tasks.OnSuccessListener<Void>() {
                    @Override public void onSuccess(Void unused) {
                        startTranslating(engine, sources, listener);
                    }
                })
                .addOnFailureListener(new com.google.android.gms.tasks.OnFailureListener() {
                    @Override public void onFailure(Exception error) {
                        listener.onFailed("تعذّر تنزيل نموذج اللغة: " + describe(error));
                    }
                });
    }

    /**
     * Downloads the on-device model of the language pair so the translation
     * can start right away without waiting for the first request.
     */
    @Override public void downloadModel(final String sourceLanguage, final String targetLanguage,
                                         final ModelListener listener) {
        final String source = toMlKitLanguage(sourceLanguage);
        final String target = toMlKitLanguage(targetLanguage);
        try {
            Translator engine = ensureTranslator(source, target);
            engine.downloadModelIfNeeded()
                    .addOnSuccessListener(new com.google.android.gms.tasks.OnSuccessListener<Void>() {
                        @Override public void onSuccess(Void unused) {
                            listener.onModelReady();
                        }
                    })
                    .addOnFailureListener(new com.google.android.gms.tasks.OnFailureListener() {
                        @Override public void onFailure(Exception error) {
                            listener.onModelFailed("تعذّر تنزيل نموذج اللغة: " + describe(error));
                        }
                    });
        } catch (Exception error) {
            listener.onModelFailed("تعذّر تجهيز محرك الترجمة: " + describe(error));
        }
    }

    private Translator ensureTranslator(String source, String target) {
        if (translator != null && loadedTarget != null && loadedTarget.equals(target)
                && loadedSource != null && loadedSource.equals(source)) {
            return translator;
        }
        release();
        TranslatorOptions options = new TranslatorOptions.Builder()
                .setSourceLanguage(source)
                .setTargetLanguage(target)
                .build();
        translator = Translation.getClient(options);
        loadedSource = source;
        loadedTarget = target;
        return translator;
    }

    /** Translates the blocks a few at a time and reports progress. */
    private void startTranslating(final Translator engine, final List<String> sources,
                                  final Listener listener) {
        final String[] results = new String[sources.size()];
        final int[] done = {0};
        final int[] next = {0};
        listener.onProgress(0, sources.size());

        Runnable pump = new Runnable() {
            @Override public void run() {
                int started = 0;
                while (next[0] < sources.size() && started < IN_FLIGHT) {
                    final int index = next[0]++;
                    started++;
                    translateOne(engine, sources.get(index), new Back() {
                        @Override public void done(String translated) {
                            results[index] = translated;
                            done[0]++;
                            listener.onProgress(done[0], sources.size());
                            if (done[0] == sources.size()) {
                                List<String> output = new ArrayList<String>(sources.size());
                                for (int i = 0; i < results.length; i++) {
                                    output.add(results[i] == null ? sources.get(i) : results[i]);
                                }
                                listener.onFinished(output);
                                return;
                            }
                        }
                    });
                }
            }
        };
        pump.run();
    }

    private void translateOne(final Translator engine, final String source, final Back back) {
        if (TextUtils.isEmpty(source)) {
            back.done("");
            return;
        }
        try {
            engine.translate(source)
                    .addOnSuccessListener(new com.google.android.gms.tasks.OnSuccessListener<String>() {
                        @Override public void onSuccess(String translated) {
                            back.done(translated == null ? source : translated);
                        }
                    })
                    .addOnFailureListener(new com.google.android.gms.tasks.OnFailureListener() {
                        @Override public void onFailure(Exception error) {
                            // A single block failing must not abort the whole page.
                            back.done(source);
                        }
                    });
        } catch (Exception error) {
            back.done(source);
        }
    }

    private interface Back {
        void done(String translated);
    }

    @Override public void release() {
        if (translator != null) {
            try { translator.close(); } catch (Exception ignored) { }
            translator = null;
            loadedTarget = null;
            loadedSource = null;
        }
    }

    private static String describe(Exception error) {
        String message = error == null ? null : error.getMessage();
        return TextUtils.isEmpty(message) ? "خطأ غير معروف" : message;
    }

    /** Maps the app language codes to the ML Kit language identifiers. */
    static String toMlKitLanguage(String code) {
        if (TextUtils.isEmpty(code)) return TranslateLanguage.ENGLISH;
        String value = code.toLowerCase(java.util.Locale.US);
        if (value.equals("ar")) return TranslateLanguage.ARABIC;
        if (value.equals("en")) return TranslateLanguage.ENGLISH;
        if (value.equals("fr")) return TranslateLanguage.FRENCH;
        if (value.equals("es")) return TranslateLanguage.SPANISH;
        if (value.equals("tr")) return TranslateLanguage.TURKISH;
        if (value.equals("de")) return TranslateLanguage.GERMAN;
        if (value.equals("ru")) return TranslateLanguage.RUSSIAN;
        if (value.equals("ja")) return TranslateLanguage.JAPANESE;
        if (value.startsWith("zh")) return TranslateLanguage.CHINESE;
        if (value.equals("ur")) return TranslateLanguage.URDU;
        if (value.equals("he")) return TranslateLanguage.HEBREW;
        if (value.equals("ko")) return TranslateLanguage.KOREAN;
        if (value.equals("it")) return TranslateLanguage.ITALIAN;
        if (value.equals("pt")) return TranslateLanguage.PORTUGUESE;
        return TranslateLanguage.ENGLISH;
    }
}
