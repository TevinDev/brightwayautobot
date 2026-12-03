package za.co.brightway.platform.branding.render;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class LogoRendererTest {

    private static final String TEMPLATE =
            "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 520 160\">"
                    + "<circle cx=\"90\" cy=\"80\" r=\"62\" fill=\"{P}\"/>"
                    + "<text x=\"90\" y=\"102\" font-family=\"{FAMILY}\" font-size=\"56\" fill=\"#fff\">{INITIALS}</text>"
                    + "<text x=\"180\" y=\"94\" font-size=\"{FONTSIZE}\" fill=\"{INK}\">{NAME}</text></svg>";

    @Test
    void renderingIsDeterministic() {
        LogoRenderer renderer = new LogoRenderer();
        String first = renderer.render(TEMPLATE, "Thandi's Salon", "deep-ocean", "modern-sans");
        String second = renderer.render(TEMPLATE, "Thandi's Salon", "deep-ocean", "modern-sans");
        assertThat(first).isEqualTo(second);
        assertThat(first).contains("Thandi&apos;s Salon");
        assertThat(first).contains("TS");
    }

    @Test
    void xmlInBusinessNameIsEscaped() {
        LogoRenderer renderer = new LogoRenderer();
        String svg = renderer.render(TEMPLATE, "<script>alert(1)</script> & Co", "deep-ocean", "modern-sans");
        assertThat(svg).doesNotContain("<script");
        assertThat(svg).doesNotContain("&amp;lt;script");
        assertThat(svg).contains("&lt;script");
    }

    @Test
    void longNamesShrinkFont() {
        assertThat(LogoRenderer.fontSizeFor(10)).isEqualTo(52);
        assertThat(LogoRenderer.fontSizeFor(30)).isEqualTo(25);
        assertThat(LogoRenderer.fontSizeFor(26)).isLessThan(LogoRenderer.fontSizeFor(10));
    }

    @Test
    void initialsFromTwoWords() {
        assertThat(LogoRenderer.initialsOf("Thandi's Salon")).isEqualTo("TS");
        assertThat(LogoRenderer.initialsOf("Sipho")).isEqualTo("SI");
        assertThat(LogoRenderer.initialsOf("")).isEqualTo("BW");
    }
}
