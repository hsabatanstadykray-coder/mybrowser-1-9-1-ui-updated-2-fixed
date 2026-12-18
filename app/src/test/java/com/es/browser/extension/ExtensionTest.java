package com.es.browser.extension;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

/** Verifies how an extension decides whether it runs on a site. */
public class ExtensionTest {

    private Extension extension(String match, boolean enabled) {
        return new Extension("test", "اختبار", "وصف", "code", false, false, match, enabled);
    }

    @Test
    public void anySiteMatchesEveryHost() {
        Extension extension = extension(Extension.ANY_SITE, true);
        assertTrue(extension.appliesTo("example.com"));
        assertTrue(extension.appliesTo("anything.org"));
    }

    @Test
    public void boundExtensionMatchesItsDomainAndSubDomains() {
        Extension extension = extension("example.com", true);
        assertTrue(extension.appliesTo("example.com"));
        assertTrue(extension.appliesTo("news.example.com"));
        assertFalse(extension.appliesTo("notexample.com"));
        assertFalse(extension.appliesTo("example.org"));
    }

    @Test
    public void disabledExtensionNeverRuns() {
        Extension extension = extension(Extension.ANY_SITE, false);
        assertFalse(extension.appliesTo("example.com"));
    }

    @Test
    public void emptyHostMatchesNothing() {
        Extension extension = extension("example.com", true);
        assertFalse(extension.appliesTo(""));
        assertFalse(extension.appliesTo(null));
    }

    @Test
    public void matchLabelIsReadable() {
        assertEquals("كل المواقع", extension(Extension.ANY_SITE, true).matchLabel());
        assertEquals("example.com", extension("example.com", true).matchLabel());
    }

    @Test
    public void builtInLibraryIsCompleteAndUnique() {
        List<Extension> builtIns = BuiltInExtensions.create();
        assertTrue(builtIns.size() >= 8);
        for (int i = 0; i < builtIns.size(); i++) {
            assertTrue(builtIns.get(i).id.length() > 0);
            assertTrue(builtIns.get(i).name.length() > 0);
            assertTrue(builtIns.get(i).code.length() > 0);
            for (int j = i + 1; j < builtIns.size(); j++) {
                assertFalse("duplicate extension id", builtIns.get(i).id.equals(builtIns.get(j).id));
            }
        }
    }
}
