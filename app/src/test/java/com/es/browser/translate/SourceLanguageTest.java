package com.es.browser.translate;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** Verifies the language detection that feeds the on-device translator. */
public class SourceLanguageTest {

    @Test
    public void detectsArabicText() {
        assertEquals("ar", SourceLanguage.detect("هذه فقرة باللغة العربية لاختبار الكشف عن اللغة"));
    }

    @Test
    public void detectsLatinTextAsEnglish() {
        assertEquals("en", SourceLanguage.detect("This is an English paragraph used for language detection"));
    }

    @Test
    public void detectsCyrillicText() {
        assertEquals("ru", SourceLanguage.detect("Это абзац на русском языке для проверки определения языка"));
    }

    @Test
    public void detectsJapaneseText() {
        assertEquals("ja", SourceLanguage.detect("これは言語検出をテストするための日本語の段落です"));
    }

    @Test
    public void detectsChineseText() {
        assertEquals("zh", SourceLanguage.detect("这是用于测试语言检测的中文段落内容"));
    }

    @Test
    public void emptySampleFallsBackToEnglish() {
        assertEquals("en", SourceLanguage.detect(""));
        assertEquals("en", SourceLanguage.detect(null));
    }

    @Test
    public void namesLanguagesForTheInterface() {
        assertEquals("العربية", SourceLanguage.name("ar"));
        assertEquals("English", SourceLanguage.name("en"));
        assertEquals("中文", SourceLanguage.name("zh-CN"));
    }
}
