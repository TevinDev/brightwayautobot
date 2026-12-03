package za.co.brightway.platform.branding.catalogue;

import java.util.List;
import java.util.Map;

/**
 * Curated brand catalogues. Deterministic: no randomness anywhere.
 * Palette/font selection later opens for designer maintenance via the admin portal.
 */
public final class BrandCatalogue {

    public record Palette(String id, String name, String primary, String secondary,
                           String accent, String ink, String background) {
    }

    public record FontPairing(String id, String name, String heading, String body,
                               String logoFamily, String mood) {
    }

    public static final List<Palette> PALETTES = List.of(
            new Palette("bold-plum", "Bold Plum", "#5b2a86", "#8e44ad", "#f5a623", "#2a1a33", "#faf7fb"),
            new Palette("fresh-mint", "Fresh Mint", "#0f766e", "#14b8a6", "#f59e0b", "#0b2e2b", "#f4fdfb"),
            new Palette("sunset-clay", "Sunset Clay", "#b1543a", "#d97d54", "#f2c078", "#3a1f14", "#fdf8f4"),
            new Palette("deep-ocean", "Deep Ocean", "#0a4d8c", "#1c7ed6", "#f5a623", "#0b1f33", "#f5fafe"),
            new Palette("charcoal-gold", "Charcoal & Gold", "#2b2d42", "#3d405b", "#d4a017", "#14151d", "#f7f7f5"),
            new Palette("rose-blush", "Rose Blush", "#a24968", "#c98ba3", "#f3d1dc", "#33111e", "#fff8fa"),
            new Palette("forest-cream", "Forest & Cream", "#2d5a3d", "#4a7c59", "#e8c07d", "#12241a", "#faf9f4"),
            new Palette("bright-tangerine", "Bright Tangerine", "#d9534f", "#ff8c42", "#ffd166", "#3d130f", "#fff9f2"),
            new Palette("sky-professional", "Sky Professional", "#33658a", "#86bbd8", "#f6ae2d", "#132433", "#f8fbff"),
            new Palette("espresso", "Espresso", "#4b3621", "#82625a", "#c9a66b", "#241609", "#fbf7f1"),
            new Palette("vivid-violet", "Vivid Violet", "#6c23b0", "#9d5cd0", "#f6c90e", "#1f0933", "#faf6ff"),
            new Palette("coastal-neutral", "Coastal Neutral", "#4f5d75", "#7f8c9b", "#f4d06f", "#1c2330", "#f9fafc"));

    public static final List<FontPairing> FONT_PAIRINGS = List.of(
            new FontPairing("modern-sans", "Modern Sans", "Montserrat", "Open Sans",
                    "Montserrat, Arial, sans-serif", "clean, contemporary"),
            new FontPairing("classic-serif", "Classic Serif", "Playfair Display", "Lato",
                    "'Playfair Display', Georgia, serif", "elegant, established"),
            new FontPairing("friendly-rounded", "Friendly Rounded", "Poppins", "Nunito",
                    "Poppins, Verdana, sans-serif", "warm, approachable"),
            new FontPairing("strong-condensed", "Strong & Bold", "Archivo Black", "Roboto",
                    "'Archivo Black', Impact, sans-serif", "confident, high-impact"),
            new FontPairing("soft-script", "Soft Script", "Dancing Script", "Quicksand",
                    "'Dancing Script', cursive", "personal, boutique"));

    /** Category → palette ids (in recommended order). Categories without a mapping get the generic set. */
    private static final Map<String, List<String>> CATEGORY_PALETTES =
            Map.ofEntries(
                    Map.entry("SALON", List.of("rose-blush", "charcoal-gold", "bold-plum", "vivid-violet", "espresso")),
                    Map.entry("BEAUTY", List.of("rose-blush", "bright-tangerine", "bold-plum", "espresso")),
                    Map.entry("PLUMBING", List.of("deep-ocean", "bright-tangerine", "coastal-neutral")),
                    Map.entry("ELECTRICAL", List.of("sunset-clay", "bright-tangerine", "deep-ocean")),
                    Map.entry("CONSTRUCTION", List.of("charcoal-gold", "sunset-clay", "coastal-neutral")),
                    Map.entry("RESTAURANT", List.of("espresso", "sunset-clay", "forest-cream", "bright-tangerine")),
                    Map.entry("FOOD", List.of("bright-tangerine", "forest-cream", "sunset-clay")),
                    Map.entry("CLOTHING", List.of("charcoal-gold", "vivid-violet", "forest-cream", "coastal-neutral")),
                    Map.entry("RETAIL", List.of("coastal-neutral", "deep-ocean", "rose-blush")),
                    Map.entry("CONSULTING", List.of("sky-professional", "charcoal-gold", "deep-ocean")),
                    Map.entry("PROFESSIONAL", List.of("sky-professional", "deep-ocean", "charcoal-gold")),
                    Map.entry("STARTUP", List.of("vivid-violet", "fresh-mint", "deep-ocean", "sky-professional")),
                    Map.entry("FREELANCER", List.of("fresh-mint", "vivid-violet", "sky-professional")));

    /** Category → font ids (recommended order). */
    private static final Map<String, List<String>> CATEGORY_FONTS =
            Map.ofEntries(
                    Map.entry("SALON", List.of("soft-script", "classic-serif", "modern-sans")),
                    Map.entry("BEAUTY", List.of("soft-script", "friendly-rounded", "modern-sans")),
                    Map.entry("PLUMBING", List.of("strong-condensed", "modern-sans")),
                    Map.entry("ELECTRICAL", List.of("strong-condensed", "modern-sans")),
                    Map.entry("CONSTRUCTION", List.of("strong-condensed", "modern-sans")),
                    Map.entry("RESTAURANT", List.of("classic-serif", "strong-condensed")),
                    Map.entry("FOOD", List.of("friendly-rounded", "strong-condensed")),
                    Map.entry("CLOTHING", List.of("modern-sans", "classic-serif")),
                    Map.entry("RETAIL", List.of("friendly-rounded", "modern-sans")),
                    Map.entry("CONSULTING", List.of("modern-sans", "classic-serif")),
                    Map.entry("PROFESSIONAL", List.of("classic-serif", "modern-sans")),
                    Map.entry("STARTUP", List.of("modern-sans", "strong-condensed")),
                    Map.entry("FREELANCER", List.of("friendly-rounded", "modern-sans")));

    private static final List<String> GENERIC = List.of(
            "deep-ocean", "fresh-mint", "charcoal-gold", "bold-plum", "sunset-clay", "coastal-neutral");

    public static List<Palette> palettesFor(String category) {
        List<String> ids = CATEGORY_PALETTES.getOrDefault(normalise(category), GENERIC);
        return PALETTES.stream().filter(p -> ids.contains(p.id())).toList();
    }

    public static Palette palette(String id) {
        return PALETTES.stream().filter(p -> p.id().equals(id)).findFirst()
                .orElse(PALETTES.get(0));
    }

    public static List<FontPairing> fontsFor(String category) {
        List<String> ids = CATEGORY_FONTS.getOrDefault(normalise(category),
                List.of("modern-sans", "friendly-rounded", "classic-serif"));
        return FONT_PAIRINGS.stream().filter(f -> ids.contains(f.id())).toList();
    }

    public static FontPairing font(String id) {
        return FONT_PAIRINGS.stream().filter(f -> f.id().equals(id)).findFirst()
                .orElse(FONT_PAIRINGS.get(0));
    }

    private static String normalise(String category) {
        return category == null ? "" : category.trim().toUpperCase();
    }

    private BrandCatalogue() {
    }
}
