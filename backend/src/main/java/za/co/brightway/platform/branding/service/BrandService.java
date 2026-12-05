package za.co.brightway.platform.branding.service;

import java.io.IOException;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import za.co.brightway.platform.branding.ai.AiSvgValidator;
import za.co.brightway.platform.branding.catalogue.BrandCatalogue;
import za.co.brightway.platform.branding.domain.Asset;
import za.co.brightway.platform.branding.domain.BrandProfile;
import za.co.brightway.platform.branding.domain.BrandProfileVersion;
import za.co.brightway.platform.branding.domain.LogoTemplate;
import za.co.brightway.platform.branding.render.LogoRenderer;
import za.co.brightway.platform.branding.repo.AssetRepository;
import za.co.brightway.platform.branding.repo.BrandProfileRepository;
import za.co.brightway.platform.branding.repo.BrandProfileVersionRepository;
import za.co.brightway.platform.branding.repo.LogoTemplateRepository;
import za.co.brightway.platform.branding.storage.StoragePort;
import za.co.brightway.platform.branding.storage.SvgSanitiser;
import za.co.brightway.platform.shared.error.ApiException;
import za.co.brightway.platform.shared.entitlement.EntitlementChecker;
import za.co.brightway.platform.shared.entitlement.Features;
import za.co.brightway.platform.tenancy.domain.Business;
import za.co.brightway.platform.tenancy.service.TenantAccess;

@Service
public class BrandService {

    private final TenantAccess tenantAccess;
    private final BrandProfileRepository profiles;
    private final BrandProfileVersionRepository versions;
    private final LogoTemplateRepository templates;
    private final AssetRepository assets;
    private final LogoRenderer renderer;
    private final StoragePort storage;
    private final PngTranscoder png;
    private final AiSvgValidator aiValidator;
    private final EntitlementChecker entitlements;

    public BrandService(TenantAccess tenantAccess, BrandProfileRepository profiles,
                        BrandProfileVersionRepository versions, LogoTemplateRepository templates,
                        AssetRepository assets, LogoRenderer renderer, StoragePort storage,
                        PngTranscoder png, AiSvgValidator aiValidator, EntitlementChecker entitlements) {
        this.entitlements = entitlements;
        this.tenantAccess = tenantAccess;
        this.profiles = profiles;
        this.versions = versions;
        this.templates = templates;
        this.assets = assets;
        this.renderer = renderer;
        this.storage = storage;
        this.png = png;
        this.aiValidator = aiValidator;
    }

    // ---- catalogues ----

    /** Business for the current member (read access) — for composition endpoints. */
    public Business tenantBusiness(UUID businessId) {
        return tenantAccess.requireBusiness(businessId, false);
    }

    public byte[] currentLogoBytes(UUID businessId, String format) {
        BrandProfile profile = requireProfile(businessId);
        if (profile.getLogoAssetId() == null) {
            throw ApiException.notFound("No logo saved yet — create one first.");
        }
        return downloadAsset(businessId, profile.getLogoAssetId(), format);
    }

    /** Colour schemes this business may use: the ones suggested for its type, or all of them on paid plans. */
    private List<BrandCatalogue.Palette> allowedPalettes(Business business) {
        return entitlements.has(business.getId(), Features.ALL_PALETTES)
                ? BrandCatalogue.PALETTES
                : BrandCatalogue.palettesFor(business.getCategory().name());
    }

    private void requirePaletteAllowed(Business business, String paletteId) {
        if (paletteId != null && allowedPalettes(business).stream().noneMatch(p -> p.id().equals(paletteId))) {
            throw new ApiException(402, "PLAN_REQUIRED",
                    "That colour scheme is part of the Business plan and above. Choose one of the schemes "
                            + "suggested for you, or upgrade your plan.");
        }
    }

    public List<Map<String, Object>> palettesFor(Business business) {
        return allowedPalettes(business).stream()
                .map(p -> Map.<String, Object>of(
                        "id", p.id(), "name", p.name(),
                        "primary", p.primary(), "secondary", p.secondary(),
                        "accent", p.accent(), "ink", p.ink(), "background", p.background()))
                .toList();
    }

    public List<Map<String, Object>> fontsFor(Business business) {
        return BrandCatalogue.fontsFor(business.getCategory().name()).stream()
                .map(f -> Map.<String, Object>of(
                        "id", f.id(), "name", f.name(),
                        "heading", f.heading(), "body", f.body(), "mood", f.mood()))
                .toList();
    }

    // ---- templates & preview ----

    @Transactional(readOnly = true)
    public List<Map<String, Object>> templatesFor(String category) {
        return templates.findByActiveTrue().stream()
                .filter(t -> t.appliesTo(category == null ? "ALL" : category))
                .map(t -> Map.<String, Object>of(
                        "code", t.getCode(),
                        "name", t.getName(),
                        "structure", t.getStructure()))
                .toList();
    }

    public String previewSvg(String templateCode, String businessName, String paletteId, String fontId) {
        LogoTemplate template = templates.findByCodeAndActiveTrue(templateCode)
                .orElseThrow(() -> ApiException.badRequest("UNKNOWN_TEMPLATE",
                        "Please choose one of the logo designs offered."));
        return renderer.render(template.getSvgTemplate(), businessName, paletteId, fontId);
    }

    // ---- save / revert ----

    @Transactional
    public Map<String, Object> saveFromTemplate(UUID businessId, String templateCode,
                                                 String paletteId, String fontId) {
        Business business = tenantAccess.requireBusiness(businessId, true);
        LogoTemplate template = templates.findByCodeAndActiveTrue(templateCode)
                .orElseThrow(() -> ApiException.badRequest("UNKNOWN_TEMPLATE",
                        "Please choose one of the logo designs offered."));
        requirePaletteAllowed(business, paletteId);
        String svg = renderer.render(template.getSvgTemplate(), business.getName(), paletteId, fontId);
        Asset asset = storeSvg(businessId, templateCode, svg);
        return applyAndSnapshot(businessId, business, profile -> {
            profile.setLogo(asset.getId(), templateCode);
            profile.applyLook(paletteId, fontId);
        });
    }

    @Transactional
    public Map<String, Object> saveUploadedLogo(UUID businessId, byte[] content, String mime, String filename) {
        Business business = tenantAccess.requireBusiness(businessId, true);
        String tag = "upload";
        Asset asset;
        if ("image/svg+xml".equalsIgnoreCase(mime)) {
            String safe = SvgSanitiser.sanitise(new String(content, java.nio.charset.StandardCharsets.UTF_8));
            asset = storeSvg(businessId, tag, safe);
        } else {
            asset = storeBytes(businessId, tag, content, mime, filename);
        }
        return applyAndSnapshot(businessId, business, profile ->
                profile.setLogo(asset.getId(), null));
    }

    @Transactional
    public Map<String, Object> saveGeneratedLogo(UUID businessId, String svg) {
        Business business = tenantAccess.requireBusiness(businessId, true);
        String safe = aiValidator.validate(svg, business.getName())
                .orElseThrow(() -> ApiException.badRequest("INVALID_LOGO",
                        "That logo couldn't be used. Please pick another suggestion."));
        Asset asset = storeSvg(businessId, "ai", safe);
        return applyAndSnapshot(businessId, business, profile -> profile.setLogo(asset.getId(), null));
    }

    @Transactional
    public Map<String, Object> updateLook(UUID businessId, String paletteId, String fontId) {
        Business business = tenantAccess.requireBusiness(businessId, true);
        requirePaletteAllowed(business, paletteId);
        return applyAndSnapshot(businessId, business, profile ->
                profile.applyLook(paletteId, fontId));
    }

    @Transactional
    public Map<String, Object> revertTo(UUID businessId, int version) {
        Business business = tenantAccess.requireBusiness(businessId, true);
        BrandProfile profile = requireProfile(businessId);
        BrandProfileVersion target = versions.findByProfileIdAndVersion(profile.getId(), version)
                .orElseThrow(() -> ApiException.notFound("That saved version doesn't exist."));
        return applyAndSnapshot(businessId, business, p -> p.restore(target.getSnapshot()));
    }

    @Transactional(readOnly = true)
    public Map<String, Object> currentBrand(UUID businessId) {
        BrandProfile profile = requireProfile(businessId);
        return describe(profile);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> versionHistory(UUID businessId) {
        BrandProfile profile = requireProfile(businessId);
        return versions.findByProfileIdOrderByVersionDesc(profile.getId()).stream()
                .map(v -> Map.<String, Object>of(
                        "version", v.getVersion(),
                        "createdAt", v.getCreatedAt() == null ? null : v.getCreatedAt().toString()))
                .toList();
    }

    // ---- downloads ----

    @Transactional(readOnly = true)
    public byte[] downloadAsset(UUID businessId, UUID assetId, String format) {
        requireProfile(businessId); // ensures the caller owns this brand
        Asset asset = assets.findById(assetId)
                .filter(a -> a.getBusinessId().equals(businessId))
                .orElseThrow(() -> ApiException.notFound("We couldn't find that image."));
        try {
            byte[] stored = storage.get(asset.getStorageKey()).readAllBytes();
            boolean isSvg = asset.getMime().equalsIgnoreCase("image/svg+xml");
            if ("png".equalsIgnoreCase(format) && isSvg) {
                return png.toPng(new String(stored, java.nio.charset.StandardCharsets.UTF_8), 1024);
            }
            return stored;
        } catch (IOException e) {
            throw ApiException.notFound("We couldn't find that image.");
        }
    }

    // ---- internals ----

    private Asset storeSvg(UUID businessId, String tag, String svg) {
        return storeBytes(businessId, tag,
                svg.getBytes(java.nio.charset.StandardCharsets.UTF_8), "image/svg+xml", tag + ".svg");
    }

    private Asset storeBytes(UUID businessId, String tag, byte[] bytes, String mime, String filename) {
        String ext = switch (mime.toLowerCase()) {
            case "image/svg+xml" -> "svg";
            case "image/png" -> "png";
            case "image/jpeg" -> "jpg";
            case "image/webp" -> "webp";
            default -> "bin";
        };
        String key = "businesses/" + businessId + "/logo-" + tag + "-" + UUID.randomUUID() + "." + ext;
        try {
            storage.put(key, bytes, mime);
        } catch (IOException e) {
            throw new IllegalStateException("We couldn't save your logo. Please try again.", e);
        }
        return assets.save(new Asset(businessId, key, filename, mime,
                bytes.length, sha256(bytes)));
    }

    private Map<String, Object> applyAndSnapshot(UUID businessId, Business business,
                                                 java.util.function.Consumer<BrandProfile> change) {
        BrandProfile existing = profiles.findByBusinessId(businessId).orElse(null);
        BrandProfile profile = existing != null ? existing
                : new BrandProfile(businessId, business.getOwnerUserId());
        boolean wasPersisted = existing != null;

        if (!wasPersisted) {
            // new profiles start from the curated defaults for their category
            var palettes = BrandCatalogue.palettesFor(business.getCategory().name());
            var fonts = BrandCatalogue.fontsFor(business.getCategory().name());
            profile.applyLook(
                    palettes.isEmpty() ? BrandCatalogue.PALETTES.get(0).id() : palettes.get(0).id(),
                    fonts.isEmpty() ? BrandCatalogue.FONT_PAIRINGS.get(0).id() : fonts.get(0).id());
        }

        // snapshot the pre-change state (at its current version) so it can be reverted to
        if (wasPersisted && versions
                .findByProfileIdAndVersion(profile.getId(), profile.getVersion()).isEmpty()) {
            versions.save(new BrandProfileVersion(profile.getId(), profile.getVersion(),
                    snapshotOf(profile), business.getOwnerUserId()));
        }
        change.accept(profile);
        profile.bumpVersion();
        profiles.save(profile);
        versions.save(new BrandProfileVersion(profile.getId(), profile.getVersion(),
                snapshotOf(profile), business.getOwnerUserId()));
        return describe(profile);
    }

    private BrandProfile.BrandProfileVersionSnap snapshotOf(BrandProfile p) {
        return new BrandProfile.BrandProfileVersionSnap(
                p.getLogoAssetId(), p.getPaletteId(), p.getFontId(), p.getTemplateCode());
    }

    private BrandProfile requireProfile(UUID businessId) {
        return profiles.findByBusinessId(businessId)
                .orElseThrow(() -> ApiException.notFound("No brand saved yet — create one first."));
    }

    private Map<String, Object> describe(BrandProfile p) {
        Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("version", p.getVersion());
        m.put("paletteId", p.getPaletteId());
        m.put("fontId", p.getFontId());
        m.put("templateCode", p.getTemplateCode());
        m.put("logoAssetId", p.getLogoAssetId() == null ? null : p.getLogoAssetId().toString());
        m.put("palette", p.getPaletteId() == null ? null : describePalette(p.getPaletteId()));
        m.put("fonts", p.getFontId() == null ? null : describeFont(p.getFontId()));
        return m;
    }

    private Map<String, Object> describePalette(String id) {
        BrandCatalogue.Palette p = BrandCatalogue.palette(id);
        return Map.of("primary", p.primary(), "secondary", p.secondary(),
                "accent", p.accent(), "ink", p.ink(), "background", p.background());
    }

    private Map<String, Object> describeFont(String id) {
        BrandCatalogue.FontPairing f = BrandCatalogue.font(id);
        return Map.of("heading", f.heading(), "body", f.body());
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (Exception e) {
            return null;
        }
    }
}
