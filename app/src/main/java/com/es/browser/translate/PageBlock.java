package com.es.browser.translate;

/** One readable block of a web page, used as a translation unit. */
public final class PageBlock {

    public final String tag;
    public final String text;

    public PageBlock(String tag, String text) {
        this.tag = tag;
        this.text = text;
    }
}
