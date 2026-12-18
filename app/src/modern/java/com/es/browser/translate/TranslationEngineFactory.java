package com.es.browser.translate;

import android.content.Context;

/** Modern flavour: on-device translation through ML Kit. */
public final class TranslationEngineFactory {

    private TranslationEngineFactory() {}

    public static TranslationEngine create(Context context) {
        return new MlKitTranslationEngine();
    }
}
