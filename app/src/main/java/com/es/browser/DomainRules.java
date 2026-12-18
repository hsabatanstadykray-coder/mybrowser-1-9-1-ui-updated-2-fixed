package com.es.browser;

import java.util.Locale;
import java.util.Set;

/**
 * Pure URL and domain matching rules.
 *
 * <p>Kept free of Android imports on purpose: these rules are the hot path of
 * the request filter and they can be verified by plain JVM unit tests.
 */
public final class DomainRules {

    private DomainRules() {}

    /** Extracts the lower-case host of a URL without allocating a Uri. */
    public static String hostOf(String url) {
        if (url == null) return "";
        int scheme = url.indexOf("://");
        if (scheme < 0) return "";
        int start = scheme + 3;
        int end = url.length();
        int slash = url.indexOf('/', start);
        if (slash >= 0) end = slash;
        int query = url.indexOf('?', start);
        if (query >= 0 && query < end) end = query;
        String authority = url.substring(start, end);
        int at = authority.lastIndexOf('@');
        if (at >= 0) authority = authority.substring(at + 1);
        int colon = authority.indexOf(':');
        if (colon >= 0) authority = authority.substring(0, colon);
        return authority.toLowerCase(Locale.US);
    }

    /** Returns the lower-case path and query of a URL, used by strict mode. */
    public static String tailOf(String url) {
        if (url == null) return "";
        int scheme = url.indexOf("://");
        if (scheme < 0) return "";
        int slash = url.indexOf('/', scheme + 3);
        if (slash < 0) return "";
        return url.substring(slash).toLowerCase(Locale.US);
    }

    /**
     * True when the host itself or any of its parent domains is listed.
     * A listed domain also covers its sub-domains, the way a host based
     * blocker is expected to behave.
     */
    public static boolean matches(Set<String> domains, String host) {
        if (domains == null || domains.isEmpty() || host == null || host.length() == 0) return false;
        if (domains.contains(host)) return true;
        int dot = host.indexOf('.');
        while (dot >= 0) {
            if (domains.contains(host.substring(dot + 1))) return true;
            dot = host.indexOf('.', dot + 1);
        }
        return false;
    }
}
