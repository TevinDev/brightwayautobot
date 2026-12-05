package za.co.brightway.platform.site.service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import za.co.brightway.platform.shared.entitlement.EntitlementChecker;
import za.co.brightway.platform.shared.entitlement.Features;
import za.co.brightway.platform.shared.error.ApiException;
import za.co.brightway.platform.site.ai.AiSitePort;
import za.co.brightway.platform.site.domain.AiSiteDraft;
import za.co.brightway.platform.site.domain.PageSection;
import za.co.brightway.platform.site.domain.SectionType;
import za.co.brightway.platform.site.domain.Website;
import za.co.brightway.platform.site.domain.WebsitePage;
import za.co.brightway.platform.site.repo.AiSiteDraftRepository;
import za.co.brightway.platform.site.repo.PageSectionRepository;
import za.co.brightway.platform.site.repo.WebsitePageRepository;
import za.co.brightway.platform.site.repo.WebsiteRepository;
import za.co.brightway.platform.tenancy.domain.Business;
import za.co.brightway.platform.tenancy.service.TenantAccess;

/**
 * Writes the words for a website from what the owner told us. It only PROPOSES content: nothing is saved
 * here. The owner reviews the proposals and saves the ones they want through the normal section update,
 * which validates again. Figures and reviews are never written by the AI.
 */
@Service
public class AiSiteDraftService {

    private static final Logger log = LoggerFactory.getLogger(AiSiteDraftService.class);

    /** Sections the AI may write. STATS and TESTIMONIALS are left out on purpose: they must be real. */
    static final Set<String> DRAFTABLE = Set.of("HERO", "ABOUT", "SERVICES", "WHY_US", "PROCESS", "FAQ", "WHATSAPP_CTA");
    static final int MAX_SERVICES = 8;
    static final int MAX_LIST = 8;
    static final int MAX_PROMPT = 1000;

    private static final Map<String, String> TONES = Map.of(
            "friendly", "friendly and welcoming",
            "professional", "professional and trustworthy",
            "bold", "bold and confident",
            "warm", "warm and personal",
            "premium", "refined and premium");

    /** What the owner typed into the wizard. All fields are optional. */
    public record DraftRequest(String tone, List<String> services, String audience, String different,
                               String prompt) {
    }

    /** One proposed section. {@code content} has already passed the section validator. */
    public record Proposal(UUID sectionId, String type, Map<String, Object> content) {
    }

    public record Draft(List<Proposal> sections, int remainingThisMonth) {
    }

    public record Status(boolean enabled, int monthlyLimit, int usedThisMonth) {
    }

    private final TenantAccess tenantAccess;
    private final AiSitePort ai;
    private final EntitlementChecker entitlements;
    private final WebsiteRepository websites;
    private final WebsitePageRepository pages;
    private final PageSectionRepository sections;
    private final AiSiteDraftRepository usage;
    private final SectionContentValidator validator;
    private final int globalDailyLimit;

    public AiSiteDraftService(TenantAccess tenantAccess, AiSitePort ai, EntitlementChecker entitlements,
                              WebsiteRepository websites, WebsitePageRepository pages,
                              PageSectionRepository sections, AiSiteDraftRepository usage,
                              SectionContentValidator validator,
                              @Value("${brightway.ai.site-global-daily-limit:300}") int globalDailyLimit) {
        this.tenantAccess = tenantAccess;
        this.ai = ai;
        this.entitlements = entitlements;
        this.websites = websites;
        this.pages = pages;
        this.sections = sections;
        this.usage = usage;
        this.validator = validator;
        this.globalDailyLimit = globalDailyLimit;
    }

    public Status status(UUID businessId) {
        tenantAccess.requireBusiness(businessId, false);
        return new Status(ai.enabled(), entitlements.limit(businessId, Features.AI_DRAFTS), usedThisMonth(businessId));
    }

    @SuppressWarnings("unchecked")
    public Draft draft(UUID businessId, DraftRequest request) {
        // Write access: this spends money, so viewers cannot trigger it.
        Business business = tenantAccess.requireBusiness(businessId, true);
        if (!ai.enabled()) {
            throw new ApiException(503, "AI_UNAVAILABLE", "The AI writer isn't switched on yet.");
        }
        Website website = websites.findByBusinessId(businessId)
                .orElseThrow(() -> ApiException.notFound("Create your website first, then ask the AI to write it."));
        List<PageSection> home = homeSections(website);
        List<String> types = home.stream().map(PageSection::getSectionType).filter(DRAFTABLE::contains).distinct().toList();
        if (types.isEmpty()) {
            throw ApiException.badRequest("NOTHING_TO_WRITE", "This look has no parts the AI can write.");
        }

        int limit = entitlements.limit(businessId, Features.AI_DRAFTS);
        int used = usedThisMonth(businessId);
        if (limit <= 0) {
            throw new ApiException(402, "PLAN_REQUIRED", Features.upgradeMessage(Features.AI_DRAFTS));
        }
        if (used >= limit) {
            throw new ApiException(429, "AI_LIMIT", "You've used your " + limit + " AI "
                    + (limit == 1 ? "draft" : "drafts") + " for this month. You can still write your own words, "
                    + "or upgrade your plan for more.");
        }
        if (usage.countByCreatedAtGreaterThanEqual(startOfToday()) >= globalDailyLimit) {
            throw ApiException.tooManyRequests("Our AI writer is very busy today. Please try again tomorrow.");
        }

        // Reserve the draft before the (slow, paid) call, and give it back if the provider fails.
        AiSiteDraft reservation = usage.save(new AiSiteDraft(businessId));
        Map<String, Map<String, Object>> raw;
        try {
            raw = ai.write(briefFor(business, request, types));
        } catch (AiSitePort.AiUnavailableException e) {
            usage.delete(reservation);
            log.warn("AI website writing unavailable: {}", e.getMessage());
            throw new ApiException(503, "AI_UNAVAILABLE",
                    "Our AI writer is busy right now. This didn't use one of your drafts. Please try again in a minute.");
        }

        List<Proposal> proposals = new ArrayList<>();
        for (PageSection section : home) {
            String type = section.getSectionType();
            Map<String, Object> proposed = raw.get(type);
            if (!DRAFTABLE.contains(type) || proposed == null) {
                continue;
            }
            try {
                Map<String, Object> cleaned = validator.clean(SectionType.valueOf(type),
                        (Map<String, Object>) SiteTrim.fit(proposed), id -> false);
                if (!cleaned.isEmpty()) {
                    proposals.add(new Proposal(section.getId(), type, cleaned));
                }
            } catch (ApiException e) {
                log.info("Dropped an AI-written {} section that did not pass checks: {}", type, e.getMessage());
            }
        }
        if (proposals.isEmpty()) {
            usage.delete(reservation);
            throw new ApiException(503, "AI_UNAVAILABLE",
                    "We couldn't use what the AI wrote this time. This didn't use one of your drafts. Please try again.");
        }
        return new Draft(proposals, Math.max(0, limit - used - 1));
    }

    private List<PageSection> homeSections(Website website) {
        List<PageSection> out = new ArrayList<>();
        List<WebsitePage> all = pages.findByWebsiteIdOrderBySortOrderAsc(website.getId());
        if (!all.isEmpty()) {
            out.addAll(sections.findByPageIdOrderBySortOrderAsc(all.get(0).getId()));
        }
        return out;
    }

    private AiSitePort.SiteBrief briefFor(Business b, DraftRequest r, List<String> types) {
        DraftRequest req = r == null ? new DraftRequest(null, null, null, null, null) : r;
        List<String> services = new ArrayList<>();
        if (req.services() != null) {
            for (String s : req.services()) {
                String c = clean(s, 60);
                if (!c.isEmpty() && services.size() < MAX_SERVICES) {
                    services.add(c);
                }
            }
        }
        String tone = TONES.getOrDefault(req.tone() == null ? "" : req.tone().toLowerCase(), "friendly and professional");
        return new AiSitePort.SiteBrief(clean(b.getName(), 60),
                b.getCategory().name().toLowerCase().replace('_', ' '),
                clean(b.getDescription(), 500), clean(b.getAreaServed(), 100), tone, services,
                clean(req.audience(), 300), clean(req.different(), 300), clean(req.prompt(), MAX_PROMPT), types);
    }

    private int usedThisMonth(UUID businessId) {
        return (int) usage.countByBusinessIdAndCreatedAtGreaterThanEqual(businessId, startOfMonth());
    }

    private static Instant startOfMonth() {
        return LocalDate.now(ZoneOffset.UTC).withDayOfMonth(1).atStartOfDay().toInstant(ZoneOffset.UTC);
    }

    private static Instant startOfToday() {
        return LocalDate.now(ZoneOffset.UTC).atStartOfDay().toInstant(ZoneOffset.UTC);
    }

    /** Customer text goes into a prompt: drop control characters and markup, and cap the length. */
    static String clean(String s, int max) {
        if (s == null) {
            return "";
        }
        String t = s.replaceAll("[\\p{Cntrl}<>]", " ").replaceAll("\\s+", " ").trim();
        return t.length() <= max ? t : t.substring(0, max);
    }
}
