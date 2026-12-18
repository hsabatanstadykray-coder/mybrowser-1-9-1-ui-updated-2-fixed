package com.es.browser;

import java.io.ByteArrayInputStream;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Local ad-blocking engine.
 *
 * <p>The matching path is on the hot path: it runs for every single resource
 * request the WebView makes, on the IO thread. The original implementation
 * re-split the user domain lists with a regular expression on every call and
 * compared each domain with equals/endsWith. This version keeps the lists in
 * pre-parsed hash sets and tests the host suffixes against them, so a request
 * costs a handful of hash lookups instead of a regex split plus a linear scan.
 */
public final class AdBlocker {

    private static final String[] BUILT_IN_SUFFIXES = {
            "doubleclick.net", "googlesyndication.com", "googleadservices.com",
            "adservice.google.com", "adnxs.com", "adsrvr.org", "adform.net",
            "taboola.com", "outbrain.com", "criteo.com", "amazon-adsystem.com",
            "rubiconproject.com", "openx.net", "pubmatic.com", "smartadserver.com",
            "casalemedia.com", "2mdn.net", "moatads.com", "adsafeprotected.com",
            "serving-sys.com"
    };

    private static final String[] STRICT_MARKERS = {
            "/ads", "/ad/", "advert", "banner", "tracking", "analytics", "pixel", "beacon"
    };

    private final Set<String> builtIn = new HashSet<String>();
    private final Set<String> custom = new HashSet<String>();
    private final Set<String> allowed = new HashSet<String>();
    private final AtomicInteger blockedRequests = new AtomicInteger(0);

    private volatile boolean enabled = true;
    private volatile boolean strict = false;

    public AdBlocker() {
        for (String suffix : BUILT_IN_SUFFIXES) {
            builtIn.add(suffix.toLowerCase(Locale.US));
        }
    }

    /** Applies a new configuration and rebuilds the pre-parsed domain sets. */
    public void configure(boolean enabled, boolean strict, String customCsv, String allowCsv) {
        this.enabled = enabled;
        this.strict = strict;
        custom.clear();
        allowed.clear();
        addAll(custom, customCsv);
        addAll(allowed, allowCsv);
    }

    private static void addAll(Set<String> target, String csv) {
        if (csv == null || csv.length() == 0) return;
        String[] parts = csv.split("[,\\n;\\s]+");
        for (int i = 0; i < parts.length; i++) {
            String domain = parts[i].trim().toLowerCase(Locale.US);
            if (domain.length() > 0) target.add(domain);
        }
    }

    public boolean isEnabled() {
        return enabled;
    }

    public boolean isStrict() {
        return strict;
    }

    public int blockedCount() {
        return blockedRequests.get();
    }

    public void resetCount() {
        blockedRequests.set(0);
    }

    /** Decides whether a request should be blocked. */
    public boolean isBlocked(String rawUrl) {
        if (!enabled || rawUrl == null || rawUrl.length() == 0) return false;
        String host = DomainRules.hostOf(rawUrl);
        if (host.length() == 0) return false;
        if (DomainRules.matches(allowed, host)) return false;
        if (DomainRules.matches(builtIn, host) || DomainRules.matches(custom, host)) return true;
        if (!strict) return false;
        String tail = DomainRules.tailOf(rawUrl);
        for (int i = 0; i < STRICT_MARKERS.length; i++) {
            if (tail.contains(STRICT_MARKERS[i])) return true;
        }
        return false;
    }

    /**
     * Returns an empty response for a blocked URL, or null to let the request
     * through. Mirrors the WebViewClient contract.
     */
    public android.webkit.WebResourceResponse block(String rawUrl) {
        if (!isBlocked(rawUrl)) return null;
        blockedRequests.incrementAndGet();
        return new android.webkit.WebResourceResponse("text/plain", "UTF-8",
                new ByteArrayInputStream(new byte[0]));
    }
}
