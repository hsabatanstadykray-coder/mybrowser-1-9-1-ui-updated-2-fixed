package com.es.browser.translate;

import java.util.List;

/** Placeholder engine for devices without on-device translation support. */
final class UnsupportedTranslationEngine implements TranslationEngine {

    @Override public boolean isSupported() {
        return false;
    }

    @Override public void translateAll(List<String> sources, String sourceLanguage,
                                       String targetLanguage, Listener listener) {
        listener.onFailed("هذا الجهاز لا يدعم الترجمة على الجهاز");
    }

    @Override public void downloadModel(String sourceLanguage, String targetLanguage,
                                        ModelListener listener) {
        listener.onModelFailed("الترجمة على الجهاز غير متاحة في هذا الإصدار؛ "
                + "استخدم «ترجمة فورية عبر الإنترنت»");
    }

    @Override public void release() { }
}
