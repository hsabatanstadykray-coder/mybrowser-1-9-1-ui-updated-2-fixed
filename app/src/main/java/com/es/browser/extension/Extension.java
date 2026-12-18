package com.es.browser.extension;

/**
 * A browser extension.
 *
 * <p>An extension is a small script or stylesheet that the user installs and
 * binds to a site. WebView cannot run Chrome extension packages, so the
 * equivalent capability is implemented here: code that runs automatically on
 * the pages the user chooses.
 */
public final class Extension {

    /** Applies to every site. */
    public static final String ANY_SITE = "*";

    public final String id;
    public final String name;
    public final String description;
    public final String code;
    /** True for a stylesheet, false for a script. */
    public final boolean stylesheet;
    /** True for the extensions that ship with the app. */
    public final boolean builtIn;
    /** Domain the extension is bound to, or {@link #ANY_SITE}. */
    public String match;
    public boolean enabled;

    public Extension(String id, String name, String description, String code,
                     boolean stylesheet, boolean builtIn, String match, boolean enabled) {
        this.id = id;
        this.name = name;
        this.description = description;
        this.code = code;
        this.stylesheet = stylesheet;
        this.builtIn = builtIn;
        this.match = match == null ? ANY_SITE : match;
        this.enabled = enabled;
    }

    /** True when this extension should run on the given host. */
    public boolean appliesTo(String host) {
        if (!enabled) return false;
        if (ANY_SITE.equals(match)) return true;
        if (host == null || host.length() == 0) return false;
        if (host.equals(match)) return true;
        return host.endsWith("." + match);
    }

    /** Short label for the site the extension is bound to. */
    public String matchLabel() {
        return ANY_SITE.equals(match) ? "كل المواقع" : match;
    }
}
