package za.co.brightway.platform.branding.render;

import org.springframework.stereotype.Component;
import za.co.brightway.platform.branding.catalogue.BrandCatalogue;

/**
 * Deterministic SVG logo rendering. Identical inputs always produce an
 * identical byte-for-byte SVG — verified by a unit test.
 */
@Component
public class LogoRenderer {

    public String render(String svgTemplate, String businessName, String paletteId, String fontId) {
        BrandCatalogue.Palette palette = BrandCatalogue.palette(paletteId);
        BrandCatalogue.FontPairing font = BrandCatalogue.font(fontId);
        String name = escapeXml(clip(businessName, 26));
        String initials = escapeXml(initialsOf(businessName));
        String fontSize = String.valueOf(fontSizeFor(businessName.length()));

        return svgTemplate
                .replace("{NAME}", name)
                .replace("{INITIALS}", initials)
                .replace("{FONTSIZE}", fontSize)
                .replace("{FAMILY}", font.logoFamily())
                .replace("{P}", palette.primary())
                .replace("{S}", palette.secondary())
                .replace("{A}", palette.accent())
                .replace("{INK}", palette.ink());
    }

    static int fontSizeFor(int nameLength) {
        // long names shrink so they stay inside the 520x160 viewBox
        if (nameLength <= 12) {
            return 52;
        }
        if (nameLength <= 16) {
            return 44;
        }
        if (nameLength <= 20) {
            return 36;
        }
        if (nameLength <= 24) {
            return 30;
        }
        return 25;
    }

    static String initialsOf(String businessName) {
        String cleaned = businessName == null ? "" : businessName.replaceAll("[^A-Za-z0-9 ]", "").trim();
        if (cleaned.isBlank()) {
            return "BW";
        }
        String[] words = cleaned.split("\\s+");
        if (words.length == 1) {
            return words[0].substring(0, Math.min(2, words[0].length())).toUpperCase();
        }
        return ("" + words[0].charAt(0) + words[1].charAt(0)).toUpperCase();
    }

    static String clip(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }

    static String escapeXml(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&apos;");
    }
}
