package za.co.brightway.platform.site.service;

import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import za.co.brightway.platform.branding.catalogue.BrandCatalogue;
import za.co.brightway.platform.branding.domain.Asset;
import za.co.brightway.platform.branding.domain.BrandProfile;
import za.co.brightway.platform.branding.repo.AssetRepository;
import za.co.brightway.platform.branding.repo.BrandProfileRepository;
import za.co.brightway.platform.branding.storage.StoragePort;
import za.co.brightway.platform.shared.error.ApiException;
import za.co.brightway.platform.site.domain.PageSection;
import za.co.brightway.platform.site.domain.PublishedVersion;
import za.co.brightway.platform.site.domain.SectionType;
import za.co.brightway.platform.site.domain.Template;
import za.co.brightway.platform.site.domain.TemplateVersion;
import za.co.brightway.platform.site.domain.Website;
import za.co.brightway.platform.site.domain.WebsitePage;
import za.co.brightway.platform.site.repo.PageSectionRepository;
import za.co.brightway.platform.site.repo.PublishedVersionRepository;
import za.co.brightway.platform.site.repo.TemplateRepository;
import za.co.brightway.platform.site.repo.TemplateVersionRepository;
import za.co.brightway.platform.site.repo.WebsitePageRepository;
import za.co.brightway.platform.site.repo.WebsiteRepository;
import za.co.brightway.platform.tenancy.domain.Business;
import za.co.brightway.platform.tenancy.service.TenantAccess;

@Service
public class SiteService {

    static final long MAX_IMAGE_BYTES = 5L * 1024 * 1024;
    private static final String HOME_PATH = "/";

    private final TenantAccess tenantAccess;
    private final TemplateRepository templates;
    private final TemplateVersionRepository templateVersions;
    private final WebsiteRepository websites;
    private final WebsitePageRepository pages;
    private final PageSectionRepository sections;
    private final PublishedVersionRepository publishedVersions;
    private final AssetRepository assets;
    private final BrandProfileRepository brandProfiles;
    private final SectionContentValidator validator;
    private final StoragePort storage;

    public SiteService(TenantAccess tenantAccess, TemplateRepository templates,
                       TemplateVersionRepository templateVersions, WebsiteRepository websites,
                       WebsitePageRepository pages, PageSectionRepository sections,
                       PublishedVersionRepository publishedVersions, AssetRepository assets,
                       BrandProfileRepository brandProfiles, SectionContentValidator validator,
                       StoragePort storage) {
        this.tenantAccess = tenantAccess;
        this.templates = templates;
        this.templateVersions = templateVersions;
        this.websites = websites;
        this.pages = pages;
        this.sections = sections;
        this.publishedVersions = publishedVersions;
        this.assets = assets;
        this.brandProfiles = brandProfiles;
        this.validator = validator;
        this.storage = storage;
    }

    // ---- templates ----

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listTemplates() {
        return templates.findByActiveTrue().stream()
                .map(t -> SiteMaps.of(
                        "code", t.getCode(),
                        "name", t.getName(),
                        "categories", Arrays.stream(t.getCategories().split(",")).map(String::trim).toList()))
                .toList();
    }

    // ---- draft lifecycle ----

    @Transactional(readOnly = true)
    public Map<String, Object> currentView(UUID businessId) {
        Business business = tenantAccess.requireBusiness(businessId, false);
        return view(business, requireWebsite(businessId), false);
    }

    @Transactional
    public Map<String, Object> create(UUID businessId, String templateCode) {
        Business business = tenantAccess.requireBusiness(businessId, true);
        if (websites.findByBusinessId(businessId).isPresent()) {
            throw ApiException.conflict("WEBSITE_EXISTS", "You already have a website. You can keep editing it.");
        }
        Template template = templates.findByCodeAndActiveTrue(templateCode)
                .orElseThrow(() -> ApiException.badRequest("UNKNOWN_TEMPLATE",
                        "Please choose one of the website designs offered."));
        TemplateVersion version = templateVersions.findFirstByTemplateIdOrderByVersionDesc(template.getId())
                .orElseThrow(() -> new IllegalStateException("Template " + templateCode + " has no version"));

        String subdomain = SubdomainPolicy.uniqueSuggestion(SubdomainPolicy.slugFrom(business.getName()),
                websites::existsBySubdomain);
        Website website = websites.save(new Website(businessId, version.getId(), subdomain));
        WebsitePage home = pages.save(new WebsitePage(website.getId(), HOME_PATH, business.getName(), 0));

        int order = 0;
        for (Map<String, Object> entry : version.getLayout()) {
            SectionType type = SectionType.valueOf(String.valueOf(entry.get("type")));
            boolean visible = !Boolean.FALSE.equals(entry.get("visible"));
            sections.save(new PageSection(home.getId(), type.name(),
                    SiteDefaults.forSection(type, business), order++, visible));
        }
        return view(business, website, false);
    }

    @Transactional
    public Map<String, Object> updateSection(UUID businessId, UUID sectionId, SectionUpdate update) {
        tenantAccess.requireBusiness(businessId, true);
        Website website = requireWebsite(businessId);
        PageSection section = findSection(sectionId, website);
        if (update == null || (update.content() == null && update.visible() == null)) {
            throw ApiException.badRequest("EMPTY_UPDATE", "There was nothing to save.");
        }
        if (update.content() != null) {
            section.replaceContent(validator.clean(SectionType.valueOf(section.getSectionType()),
                    update.content(), assetId -> ownsAsset(businessId, assetId)));
        }
        if (update.visible() != null) {
            section.changeVisibility(update.visible());
        }
        sections.save(section);
        website.touch();
        websites.save(website);
        return sectionView(section);
    }

    @Transactional
    public Map<String, Object> moveSection(UUID businessId, UUID sectionId, String direction) {
        Business business = tenantAccess.requireBusiness(businessId, true);
        Website website = requireWebsite(businessId);
        PageSection section = findSection(sectionId, website);
        List<PageSection> ordered = sections.findByPageIdOrderBySortOrderAsc(section.getPageId());
        int index = indexOf(ordered, section.getId());
        int target = switch (String.valueOf(direction).toUpperCase(Locale.ROOT)) {
            case "UP" -> index - 1;
            case "DOWN" -> index + 1;
            default -> throw ApiException.badRequest("INVALID_DIRECTION", "Please move the section up or down.");
        };
        if (target >= 0 && target < ordered.size()) {
            PageSection other = ordered.get(target);
            int mine = section.getSortOrder();
            section.changeSortOrder(other.getSortOrder());
            other.changeSortOrder(mine);
            sections.saveAll(List.of(section, other));
            website.touch();
            websites.save(website);
        }
        return view(business, website, false);
    }

    // ---- website address ----

    @Transactional(readOnly = true)
    public Map<String, Object> checkAddress(UUID businessId, String name) {
        tenantAccess.requireBusiness(businessId, false);
        String candidate = name == null ? "" : name.trim().toLowerCase(Locale.ROOT);
        if (!SubdomainPolicy.isValid(candidate)) {
            return addressResult(false, "Use 3 to 31 letters or numbers, with single hyphens between words.",
                    SubdomainPolicy.slugFrom(candidate));
        }
        if (SubdomainPolicy.isReserved(candidate)) {
            return addressResult(false, "That address is reserved. Please choose another.",
                    SubdomainPolicy.uniqueSuggestion(candidate, websites::existsBySubdomain));
        }
        Optional<Website> holder = websites.findBySubdomain(candidate);
        if (holder.isPresent() && !holder.get().getBusinessId().equals(businessId)) {
            return addressResult(false, "Sorry, that address is already taken.",
                    SubdomainPolicy.uniqueSuggestion(candidate, websites::existsBySubdomain));
        }
        return addressResult(true, null, null);
    }

    @Transactional
    public Map<String, Object> setAddress(UUID businessId, String subdomain) {
        Business business = tenantAccess.requireBusiness(businessId, true);
        Website website = requireWebsite(businessId);
        String candidate = subdomain == null ? "" : subdomain.trim().toLowerCase(Locale.ROOT);
        if (!SubdomainPolicy.isValid(candidate)) {
            throw ApiException.badRequest("INVALID_ADDRESS",
                    "Use 3 to 31 letters or numbers, with single hyphens between words.");
        }
        if (SubdomainPolicy.isReserved(candidate)) {
            throw ApiException.badRequest("RESERVED_ADDRESS", "That address is reserved. Please choose another.");
        }
        Optional<Website> holder = websites.findBySubdomain(candidate);
        if (holder.isPresent() && !holder.get().getId().equals(website.getId())) {
            throw ApiException.conflict("ADDRESS_TAKEN", "Sorry, that address is already taken. Try another.");
        }
        website.changeAddress(candidate);
        websites.save(website);
        return view(business, website, false);
    }

    // ---- images ----

    @Transactional
    public Map<String, Object> uploadImage(UUID businessId, byte[] content, String filename) {
        tenantAccess.requireBusiness(businessId, true);
        if (content == null || content.length == 0) {
            throw ApiException.badRequest("EMPTY_FILE", "That file looks empty. Please try another picture.");
        }
        if (content.length > MAX_IMAGE_BYTES) {
            throw ApiException.badRequest("TOO_LARGE", "That picture is too big. Please keep it under 5MB.");
        }
        ImageType type = ImageType.detect(content);
        if (type == null) {
            throw ApiException.badRequest("UNSUPPORTED_TYPE", "Please upload a PNG, JPG or WEBP picture.");
        }
        String key = "businesses/" + businessId + "/images/" + UUID.randomUUID() + "." + type.extension();
        try {
            storage.put(key, content, type.mime());
        } catch (IOException e) {
            throw new IllegalStateException("We couldn't save your picture. Please try again.", e);
        }
        Asset asset = assets.save(new Asset(businessId, key, safeName(filename), type.mime(), content.length, null));
        return SiteMaps.of("assetId", asset.getId().toString(), "mime", type.mime());
    }

    @Transactional(readOnly = true)
    public ImageFile downloadAsset(UUID businessId, UUID assetId) {
        tenantAccess.requireBusiness(businessId, false);
        Asset asset = assets.findById(assetId)
                .filter(a -> a.getBusinessId().equals(businessId))
                .orElseThrow(() -> ApiException.notFound("We couldn't find that picture."));
        return read(asset);
    }

    // ---- publishing ----

    @Transactional
    public Map<String, Object> publish(UUID businessId) {
        Business business = tenantAccess.requireBusiness(businessId, true);
        Website website = requireWebsite(businessId);
        if (website.isSuspended()) {
            throw ApiException.conflict("SITE_SUSPENDED",
                    "Your website is paused. Please contact us on WhatsApp and we will help.");
        }
        int next = publishedVersions.findFirstByWebsiteIdOrderByVersionDesc(website.getId())
                .map(v -> v.getVersion() + 1)
                .orElse(1);
        Map<String, Object> snapshot = view(business, website, true);
        publishedVersions.save(new PublishedVersion(website.getId(), next, snapshot));
        website.publish(next);
        websites.save(website);
        return SiteMaps.of("status", website.getStatus(), "publishedVersion", next,
                "publishedAt", website.getPublishedAt().toString(), "subdomain", website.getSubdomain());
    }

    @Transactional
    public Map<String, Object> unpublish(UUID businessId) {
        Business business = tenantAccess.requireBusiness(businessId, true);
        Website website = requireWebsite(businessId);
        website.unpublish();
        websites.save(website);
        return view(business, website, false);
    }

    // ---- public site ----

    @Transactional(readOnly = true)
    public Map<String, Object> publicSnapshot(String subdomain) {
        return snapshot(publishedSite(subdomain));
    }

    @Transactional(readOnly = true)
    public ImageFile publicImage(String subdomain, UUID assetId) {
        Website website = publishedSite(subdomain);
        List<?> referenced = (List<?>) snapshot(website).getOrDefault("assetIds", List.of());
        if (!referenced.contains(assetId.toString())) {
            throw ApiException.notFound("We couldn't find that picture.");
        }
        Asset asset = assets.findById(assetId)
                .filter(a -> a.getBusinessId().equals(website.getBusinessId()))
                .orElseThrow(() -> ApiException.notFound("We couldn't find that picture."));
        return read(asset);
    }

    // ---- internals ----

    private Website requireWebsite(UUID businessId) {
        return websites.findByBusinessId(businessId)
                .orElseThrow(() -> ApiException.notFound("You haven't created your website yet."));
    }

    private Website publishedSite(String subdomain) {
        Optional<Website> site = SubdomainPolicy.isValid(subdomain)
                ? websites.findBySubdomain(subdomain)
                : Optional.empty();
        Website found = site.filter(w -> Website.PUBLISHED.equals(w.getStatus()))
                .orElseThrow(() -> ApiException.notFound("We couldn't find that website."));
        if (found.isSuspended()) {
            throw new ApiException(503, "SITE_SUSPENDED", "This website is temporarily unavailable.");
        }
        return found;
    }

    // ---- administrator operations (callers must already be authorised as staff) ----

    @Transactional
    public void suspendForAdmin(UUID businessId, String reason) {
        Website website = requireWebsite(businessId);
        website.suspend(reason);
        websites.save(website);
    }

    @Transactional
    public void reinstateForAdmin(UUID businessId) {
        Website website = requireWebsite(businessId);
        website.reinstate();
        websites.save(website);
    }

    private Map<String, Object> snapshot(Website website) {
        return publishedVersions.findByWebsiteIdAndVersion(website.getId(), website.getPublishedVersion())
                .map(PublishedVersion::getSnapshot)
                .orElseThrow(() -> ApiException.notFound("We couldn't find that website."));
    }

    private PageSection findSection(UUID sectionId, Website website) {
        return sections.findForWebsite(sectionId, website.getId())
                .orElseThrow(() -> ApiException.notFound("We couldn't find that part of your website."));
    }

    private boolean ownsAsset(UUID businessId, UUID assetId) {
        return assets.findById(assetId).map(a -> a.getBusinessId().equals(businessId)).orElse(false);
    }

    private int indexOf(List<PageSection> ordered, UUID id) {
        for (int i = 0; i < ordered.size(); i++) {
            if (ordered.get(i).getId().equals(id)) {
                return i;
            }
        }
        throw ApiException.notFound("We couldn't find that part of your website.");
    }

    private Map<String, Object> addressResult(boolean available, String reason, String suggestion) {
        return SiteMaps.of("available", available, "reason", reason, "suggestion", suggestion);
    }

    /**
     * Builds the page tree for the editor (all sections, with visibility) or for a published
     * snapshot (visible sections only). Both shapes are identical so one renderer serves both.
     */
    private Map<String, Object> view(Business business, Website website, boolean publicOnly) {
        TemplateVersion version = templateVersions.findById(website.getTemplateVersionId())
                .orElseThrow(() -> new IllegalStateException("Website has no template version"));
        Template template = templates.findById(version.getTemplateId())
                .orElseThrow(() -> new IllegalStateException("Template missing for website"));

        Set<String> assetIds = new LinkedHashSet<>();
        List<Map<String, Object>> pageViews = new ArrayList<>();
        for (WebsitePage page : pages.findByWebsiteIdOrderBySortOrderAsc(website.getId())) {
            List<Map<String, Object>> sectionViews = new ArrayList<>();
            for (PageSection section : sections.findByPageIdOrderBySortOrderAsc(page.getId())) {
                if (publicOnly && !section.isVisible()) {
                    continue;
                }
                collectAssetIds(section.getContent(), assetIds);
                sectionViews.add(sectionView(section));
            }
            pageViews.add(SiteMaps.of("path", page.getPath(), "title", page.getTitle(), "sections", sectionViews));
        }

        Map<String, Object> brand = brandView(business.getId(), assetIds);

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("subdomain", website.getSubdomain());
        m.put("template", SiteMaps.of("code", template.getCode(), "name", template.getName()));
        m.put("business", SiteMaps.of(
                "name", business.getName(),
                "description", business.getDescription(),
                "category", business.getCategory().name(),
                "phone", business.getPhoneNumber(),
                "whatsapp", business.getWhatsAppNumber(),
                "email", business.getEmail(),
                "areaServed", business.getAreaServed(),
                "openingHours", business.getOpeningHours()));
        m.put("brand", brand);
        m.put("pages", pageViews);
        m.put("assetIds", new ArrayList<>(assetIds));
        if (!publicOnly) {
            m.put("status", website.getStatus());
            m.put("suspended", website.isSuspended());
            m.put("publishedVersion", website.getPublishedVersion());
            m.put("publishedAt", website.getPublishedAt() == null ? null : website.getPublishedAt().toString());
            m.put("hasUnpublishedChanges", hasUnpublishedChanges(business, website));
        }
        return m;
    }

    private Map<String, Object> sectionView(PageSection section) {
        return SiteMaps.of(
                "id", section.getId().toString(),
                "type", section.getSectionType(),
                "visible", section.isVisible(),
                "content", section.getContent(),
                "updatedAt", section.getUpdatedAt().toString());
    }

    private Map<String, Object> brandView(UUID businessId, Set<String> assetIds) {
        BrandProfile profile = brandProfiles.findByBusinessId(businessId).orElse(null);
        if (profile == null) {
            return null;
        }
        Map<String, Object> brand = new LinkedHashMap<>();
        if (profile.getPaletteId() != null) {
            BrandCatalogue.Palette p = BrandCatalogue.palette(profile.getPaletteId());
            brand.put("palette", SiteMaps.of("primary", p.primary(), "secondary", p.secondary(),
                    "accent", p.accent(), "ink", p.ink(), "background", p.background()));
        }
        if (profile.getFontId() != null) {
            BrandCatalogue.FontPairing f = BrandCatalogue.font(profile.getFontId());
            brand.put("fonts", SiteMaps.of("heading", f.heading(), "body", f.body()));
        }
        if (profile.getLogoAssetId() != null && ownsAsset(businessId, profile.getLogoAssetId())) {
            brand.put("logoAssetId", profile.getLogoAssetId().toString());
            assetIds.add(profile.getLogoAssetId().toString());
        }
        return brand;
    }

    private void collectAssetIds(Map<String, Object> content, Set<String> into) {
        if (content == null) {
            return;
        }
        if (content.get("imageAssetId") instanceof String id) {
            into.add(id);
        }
        if (content.get("imageAssetIds") instanceof List<?> ids) {
            for (Object id : ids) {
                if (id instanceof String s) {
                    into.add(s);
                }
            }
        }
    }

    private boolean hasUnpublishedChanges(Business business, Website website) {
        if (website.getPublishedAt() == null) {
            return true;
        }
        Instant published = website.getPublishedAt();
        return website.getUpdatedAt().isAfter(published)
                || (business.getUpdatedAt() != null && business.getUpdatedAt().isAfter(published));
    }

    private ImageFile read(Asset asset) {
        try (InputStream in = storage.get(asset.getStorageKey())) {
            return new ImageFile(asset.getMime(), in.readAllBytes());
        } catch (IOException e) {
            throw ApiException.notFound("We couldn't find that picture.");
        }
    }

    private static String safeName(String filename) {
        if (filename == null) {
            return null;
        }
        String base = filename.replaceAll("[\\\\/]", "_");
        return base.length() > 200 ? base.substring(0, 200) : base;
    }

    /** Accepted picture formats, detected from file signatures rather than the claimed type. */
    enum ImageType {
        PNG("image/png", "png"), JPEG("image/jpeg", "jpg"), WEBP("image/webp", "webp");

        private final String mime;
        private final String extension;

        ImageType(String mime, String extension) {
            this.mime = mime;
            this.extension = extension;
        }

        String mime() {
            return mime;
        }

        String extension() {
            return extension;
        }

        static ImageType detect(byte[] b) {
            if (b.length >= 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') {
                return PNG;
            }
            if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
                return JPEG;
            }
            if (b.length >= 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                    && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') {
                return WEBP;
            }
            return null;
        }
    }
}
