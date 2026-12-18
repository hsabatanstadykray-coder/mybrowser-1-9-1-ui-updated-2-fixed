package com.es.browser.translate;

import android.content.Context;

/**
 * Legacy flavour: Android 4.2 to 5.1 cannot run the on-device translation
 * engine, so page translation falls back to the Google Translate overlay.
 */
public final class TranslationEngineFactory {

    private TranslationEngineFactory() {}

    public static TranslationEngine create(Context context) {
        return new UnsupportedTranslationEngine();
    }
}
