package com.es.browser;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** Verifies the domain rules that decide which requests get blocked. */
public class DomainRulesTest {

    @Test
    public void extractsHostFromCommonUrls() {
        assertEquals("example.com", DomainRules.hostOf("https://example.com/path?q=1"));
        assertEquals("example.com", DomainRules.hostOf("http://example.com"));
        assertEquals("ads.example.com", DomainRules.hostOf("https://ADS.Example.com/x.js"));
        assertEquals("example.com", DomainRules.hostOf("https://user:pass@example.com:8443/x"));
        assertEquals("", DomainRules.hostOf("not a url"));
        assertEquals("", DomainRules.hostOf(null));
    }

    @Test
    public void extractsPathAndQueryTail() {
        assertEquals("/ads/banner.png?x=1", DomainRules.tailOf("https://site.com/ads/banner.png?x=1"));
        assertEquals("", DomainRules.tailOf("https://site.com"));
    }

    @Test
    public void matchesHostAndParentDomains() {
        Set<String> domains = new HashSet<String>(Arrays.asList("doubleclick.net"));
        assertTrue(DomainRules.matches(domains, "doubleclick.net"));
        assertTrue(DomainRules.matches(domains, "ads.doubleclick.net"));
        assertTrue(DomainRules.matches(domains, "a.b.doubleclick.net"));
        assertFalse(DomainRules.matches(domains, "notdoubleclick.net"));
        assertFalse(DomainRules.matches(domains, "example.com"));
    }

    @Test
    public void emptyDomainSetNeverMatches() {
        assertFalse(DomainRules.matches(new HashSet<String>(), "example.com"));
    }

    @Test
    public void builtInListBlocksKnownAdHosts() {
        AdBlocker blocker = new AdBlocker();
        blocker.configure(true, false, "", "");
        assertTrue(blocker.isBlocked("https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js"));
        assertFalse(blocker.isBlocked("https://example.com/index.html"));
        assertEquals(0, blocker.blockedCount());
    }

    @Test
    public void customListBlocksAndAllowListWins() {
        AdBlocker blocker = new AdBlocker();
        blocker.configure(true, false, "tracker.example", "trusted.example");
        assertTrue(blocker.isBlocked("https://tracker.example/pixel.gif"));
        assertTrue(blocker.isBlocked("https://ads.tracker.example/pixel.gif"));
        assertFalse(blocker.isBlocked("https://trusted.example/ads/banner.png"));
        assertFalse(blocker.isBlocked("https://example.com/ads/banner.png"));
    }

    @Test
    public void strictModeMatchesPathMarkers() {
        AdBlocker blocker = new AdBlocker();
        blocker.configure(true, true, "", "");
        assertTrue(blocker.isBlocked("https://example.com/ads/banner.png"));
        assertTrue(blocker.isBlocked("https://example.com/analytics/beacon"));
        assertFalse(blocker.isBlocked("https://example.com/index.html"));
    }

    @Test
    public void disabledBlockerAllowsEverything() {
        AdBlocker blocker = new AdBlocker();
        blocker.configure(false, false, "tracker.example", "");
        assertFalse(blocker.isBlocked("https://tracker.example/pixel.gif"));
    }
}
