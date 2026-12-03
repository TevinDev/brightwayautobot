package za.co.brightway.platform.branding.storage;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SvgSanitiserTest {

    @Test
    void stripsScriptsAndEventHandlers() {
        String dirty = "<svg xmlns=\"http://www.w3.org/2000/svg\" onload=\"evil()\">"
                + "<script>alert(1)</script><circle r=\"5\" fill=\"red\" onclick=\"x()\"/></svg>";
        String clean = SvgSanitiser.sanitise(dirty);
        assertThat(clean).doesNotContain("script");
        assertThat(clean).doesNotContain("onload");
        assertThat(clean).doesNotContain("onclick");
        assertThat(clean).contains("circle");
    }

    @Test
    void stripsJavascriptHrefs() {
        String dirty = "<svg xmlns=\"http://www.w3.org/2000/svg\">"
                + "<a href=\"javascript:alert(1)\"><text>x</text></a></svg>";
        assertThat(SvgSanitiser.sanitise(dirty)).doesNotContain("javascript");
    }

    @Test
    void rejectsNonXmlGracefully() {
        try {
            SvgSanitiser.sanitise("this is not xml at all");
            throw new AssertionError("expected rejection");
        } catch (IllegalArgumentException expected) {
            assertThat(expected.getMessage()).contains("valid image");
        }
    }

    @Test
    void blocksDoctypeEntities() {
        String xx = "<?xml version=\"1.0\"?><!DOCTYPE svg [<!ENTITY xxe SYSTEM \"file:///etc/passwd\">]>"
                + "<svg xmlns=\"http://www.w3.org/2000/svg\"><text>&xxe;</text></svg>";
        try {
            SvgSanitiser.sanitise(xx);
            throw new AssertionError("expected rejection");
        } catch (IllegalArgumentException expected) {
            // doctype must be rejected outright
        }
    }
}
