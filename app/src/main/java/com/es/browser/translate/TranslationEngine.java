package com.es.browser.translate;

import java.util.List;

/**
 * Page translation engine.
 *
 * <p>The interface lives in the main source set so the browser code stays free
 * of any translation library. Each build flavour supplies its own
 * implementation through {@link TranslationEngineFactory}.
 */
public interface TranslationEngine {

    /** True when this device can translate without sending the page to a server. */
    boolean isSupported();

    /**
     * Translates every given text block from the source language into the
     * target language. The listener is called on the main thread.
     */
    void translateAll(List<String> sources, String sourceLanguage, String targetLanguage,
                      Listener listener);

    /**
     * Downloads the on-device model of the given language pair so the next
     * translation starts instantly. The listener is called on the main thread.
     */
    void downloadModel(String sourceLanguage, String targetLanguage, ModelListener listener);

    /** Releases the underlying resources. */
    void release();

    /** Progress and result callbacks. */
    interface Listener {
        void onProgress(int done, int total);
        void onFinished(List<String> translated);
        void onFailed(String reason);
    }

    /** Callbacks of the model download. */
    interface ModelListener {
        void onModelReady();
        void onModelFailed(String reason);
    }
}
