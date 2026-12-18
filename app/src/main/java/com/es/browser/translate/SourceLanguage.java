package com.es.browser.translate;

import java.util.Locale;

/**
 * Guesses the language of a page from a sample of its text.
 *
 * <p>The on-device translator needs an explicit source language, so the app
 * detects the most likely one from the script of the page and lets the user
 * correct it before the translation starts.
 */
public final class SourceLanguage {

    private SourceLanguage() {}

    /** Returns the language code for the given sample of page text. */
    public static String detect(String sample) {
        if (sample == null || sample.length() == 0) return "en";
        int arabic = 0, cyrillic = 0, cjk = 0, kana = 0, hebrew = 0, latin = 0;
        int sampleLength = Math.min(sample.length(), 4000);
        for (int i = 0; i < sampleLength; i++) {
            char c = sample.charAt(i);
            if (c >= 0x0600 && c <= 0x06FF) arabic++;
            else if (c >= 0x0400 && c <= 0x04FF) cyrillic++;
            else if (c >= 0x3040 && c <= 0x30FF) kana++;
            else if (c >= 0x4E00 && c <= 0x9FFF) cjk++;
            else if (c >= 0x0590 && c <= 0x05FF) hebrew++;
            else if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')) latin++;
        }
        if (arabic > 0 && arabic * 6 > latin) return "ar";
        if (cyrillic > 0 && cyrillic * 6 > latin) return "ru";
        if (kana > 0) return "ja";
        if (cjk > 0) return "zh";
        if (hebrew > 0) return "he";
        return "en";
    }

    /** Human readable name for a language code. */
    public static String name(String code) {
        if (code == null) return "";
        String value = code.toLowerCase(Locale.US);
        if (value.equals("ar")) return "العربية";
        if (value.equals("en")) return "English";
        if (value.equals("fr")) return "Français";
        if (value.equals("es")) return "Español";
        if (value.equals("tr")) return "Türkçe";
        if (value.equals("de")) return "Deutsch";
        if (value.equals("ru")) return "Русский";
        if (value.equals("ja")) return "日本語";
        if (value.startsWith("zh")) return "中文";
        if (value.equals("ur")) return "اردو";
        if (value.equals("he")) return "עברית";
        if (value.equals("ko")) return "한국어";
        if (value.equals("it")) return "Italiano";
        if (value.equals("pt")) return "Português";
        return value;
    }
}
