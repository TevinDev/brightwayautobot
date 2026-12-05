package za.co.brightway.platform.branding.ai;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import za.co.brightway.platform.branding.catalogue.BrandCatalogue;
import za.co.brightway.platform.branding.domain.LogoTemplate;
import za.co.brightway.platform.branding.render.LogoRenderer;
import za.co.brightway.platform.branding.repo.LogoTemplateRepository;
import za.co.brightway.platform.tenancy.domain.Business;
import za.co.brightway.platform.tenancy.service.TenantAccess;

/**
 * Suggests logos from the details the owner gave about their business (name, category,
 * description, area). AI-drafted SVGs come first; if AI is off, over its daily limit,
 * or returns unusable output, the gaps are filled with the curated templates so the
 * owner always gets suggestions.
 */
@Service
public class LogoSuggestionService {

    private static final Logger log = LoggerFactory.getLogger(LogoSuggestionService.class);
    private static final int DEFAULT_COUNT = 3;
    private static final int MAX_COUNT = 4;

    /** idea: optional free text from the owner, e.g. "a cooking pot with steam, modern". */
    public record SuggestRequest(Integer count, String paletteId, String fontId, String idea) {
    }

    static final int MAX_IDEA = 300;

    /**
     * One suggestion. For source TEMPLATE the owner saves through the existing
     * logo-template endpoint using templateCode, paletteId and fontId. For source AI
     * the owner saves through the logo-suggestions/save endpoint with the svg.
     */
    public record Suggestion(String source, String svg, String templateCode,
                             String paletteId, String fontId) {
    }

    public record Suggestions(List<Suggestion> suggestions, boolean aiUsed, int aiRemainingToday) {
    }

    private final TenantAccess tenantAccess;
    private final AiLogoPort ai;
    private final AiSvgValidator validator;
    private final AiUsageLimiter limiter;
    private final LogoTemplateRepository templates;
    private final LogoRenderer renderer;

    public LogoSuggestionService(TenantAccess tenantAccess, AiLogoPort ai, AiSvgValidator validator,
                                 AiUsageLimiter limiter, LogoTemplateRepository templates,
                                 LogoRenderer renderer) {
        this.tenantAccess = tenantAccess;
        this.ai = ai;
        this.validator = validator;
        this.limiter = limiter;
        this.templates = templates;
        this.renderer = renderer;
    }

    public Suggestions suggest(UUID businessId, SuggestRequest request) {
        // Write access: this spends money, so viewers cannot trigger it.
        Business business = tenantAccess.requireBusiness(businessId, true);
        int count = clamp(request == null ? null : request.count());
        String category = business.getCategory().name();

        var palettes = BrandCatalogue.palettesFor(category);
        var fonts = BrandCatalogue.fontsFor(category);
        BrandCatalogue.Palette palette = request != null && request.paletteId() != null
                ? BrandCatalogue.palette(request.paletteId())
                : (palettes.isEmpty() ? BrandCatalogue.PALETTES.get(0) : palettes.get(0));
        BrandCatalogue.FontPairing font = request != null && request.fontId() != null
                ? BrandCatalogue.font(request.fontId())
                : (fonts.isEmpty() ? BrandCatalogue.FONT_PAIRINGS.get(0) : fonts.get(0));

        List<Suggestion> result = new ArrayList<>();
        boolean aiUsed = false;
        UUID account = business.getOwnerUserId(); // AI tries are shared by all of an account's websites
        if (ai.enabled() && limiter.tryAcquire(account)) {
            try {
                String idea = clean(request == null ? null : request.idea(), MAX_IDEA);
                for (String candidate : ai.generate(briefFor(business, palette, font, idea), count)) {
                    Optional<String> ok = validator.validate(candidate, business.getName());
                    ok.ifPresent(svg -> result.add(
                            new Suggestion("AI", svg, null, palette.id(), font.id())));
                }
                aiUsed = true;
            } catch (AiLogoPort.AiUnavailableException e) {
                limiter.release(account);
                log.warn("AI logo generation unavailable, using templates: {}", e.getMessage());
            }
        }
        fillWithTemplates(result, count, business, category, palettes, fonts);
        return new Suggestions(result, aiUsed && result.stream().anyMatch(s -> "AI".equals(s.source())),
                limiter.remaining(account));
    }

    private void fillWithTemplates(List<Suggestion> result, int count, Business business, String category,
                                   List<BrandCatalogue.Palette> palettes,
                                   List<BrandCatalogue.FontPairing> fonts) {
        if (result.size() >= count) {
            return;
        }
        List<LogoTemplate> usable = templates.findByActiveTrue().stream()
                .filter(t -> t.appliesTo(category))
                .sorted(java.util.Comparator.comparing(LogoTemplate::getCode))
                .toList();
        if (usable.isEmpty() || palettes.isEmpty() || fonts.isEmpty()) {
            return;
        }
        for (int i = 0; result.size() < count; i++) {
            LogoTemplate t = usable.get(i % usable.size());
            var p = palettes.get(i % palettes.size());
            var f = fonts.get(i % fonts.size());
            String svg = renderer.render(t.getSvgTemplate(), business.getName(), p.id(), f.id());
            result.add(new Suggestion("TEMPLATE", svg, t.getCode(), p.id(), f.id()));
        }
    }

    private static AiLogoPort.LogoBrief briefFor(Business b, BrandCatalogue.Palette p,
                                                 BrandCatalogue.FontPairing f, String idea) {
        return new AiLogoPort.LogoBrief(
                clean(b.getName(), 60), b.getCategory().name().toLowerCase().replace('_', ' '),
                clean(b.getDescription(), 500), clean(b.getAreaServed(), 100),
                p.primary(), p.secondary(), p.accent(), p.ink(), f.logoFamily(), idea);
    }

    /** Customer text goes into a prompt: drop control characters and markup, and cap the length. */
    static String clean(String s, int max) {
        if (s == null) {
            return "";
        }
        String t = s.replaceAll("[\\p{Cntrl}<>]", " ").replaceAll("\\s+", " ").trim();
        return t.length() <= max ? t : t.substring(0, max);
    }

    private static int clamp(Integer requested) {
        int n = requested == null ? DEFAULT_COUNT : requested;
        return Math.max(1, Math.min(MAX_COUNT, n));
    }
}
