package za.co.brightway.platform.site.web;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import za.co.brightway.platform.shared.error.ApiException;
import za.co.brightway.platform.site.service.AiSiteDraftService;
import za.co.brightway.platform.site.service.ImageFile;
import za.co.brightway.platform.site.service.SectionUpdate;
import za.co.brightway.platform.site.service.SiteService;

/** Authenticated, tenant-scoped website editing API. Every route resolves the business via TenantAccess. */
@RestController
@RequestMapping("/api/v1")
public class SiteController {

    private final SiteService site;
    private final AiSiteDraftService aiDrafts;

    public SiteController(SiteService site, AiSiteDraftService aiDrafts) {
        this.site = site;
        this.aiDrafts = aiDrafts;
    }

    public record CreateWebsiteRequest(String templateCode) {
    }

    public record MoveRequest(String direction) {
    }

    public record AddressRequest(String subdomain) {
    }

    @GetMapping("/templates")
    public ResponseEntity<List<Map<String, Object>>> templates() {
        return ResponseEntity.ok(site.listTemplates());
    }

    /** All designs filled in with this business's own details and brand, for choosing one. Nothing is saved. */
    @GetMapping("/businesses/{id}/website/previews")
    public ResponseEntity<List<Map<String, Object>>> previews(@PathVariable UUID id) {
        return ResponseEntity.ok(site.previewTemplates(id));
    }

    /** Switches the website to another look, keeping the owner's words and pictures. */
    @PostMapping("/businesses/{id}/website/template")
    public ResponseEntity<Map<String, Object>> changeTemplate(@PathVariable UUID id,
                                                              @RequestBody CreateWebsiteRequest request) {
        return ResponseEntity.ok(site.changeTemplate(id, request.templateCode()));
    }

    /** Whether the AI writer is on, and how many drafts this month's plan allows and has used. */
    @GetMapping("/businesses/{id}/website/ai-draft")
    public ResponseEntity<AiSiteDraftService.Status> aiDraftStatus(@PathVariable UUID id) {
        return ResponseEntity.ok(aiDrafts.status(id));
    }

    /** Proposes words for the website from the owner's answers. Nothing is saved; the owner picks what to keep. */
    @PostMapping("/businesses/{id}/website/ai-draft")
    public ResponseEntity<AiSiteDraftService.Draft> aiDraft(@PathVariable UUID id,
                                                            @RequestBody(required = false) AiSiteDraftService.DraftRequest request) {
        return ResponseEntity.ok(aiDrafts.draft(id, request));
    }

    @GetMapping("/businesses/{id}/website")
    public ResponseEntity<Map<String, Object>> current(@PathVariable UUID id) {
        return ResponseEntity.ok(site.currentView(id));
    }

    @PostMapping("/businesses/{id}/website")
    public ResponseEntity<Map<String, Object>> create(@PathVariable UUID id,
                                                      @RequestBody CreateWebsiteRequest request) {
        return ResponseEntity.ok(site.create(id, request.templateCode()));
    }

    @PutMapping("/businesses/{id}/website/sections/{sectionId}")
    public ResponseEntity<Map<String, Object>> updateSection(@PathVariable UUID id,
                                                             @PathVariable UUID sectionId,
                                                             @RequestBody SectionUpdate request) {
        return ResponseEntity.ok(site.updateSection(id, sectionId, request));
    }

    @PostMapping("/businesses/{id}/website/sections/{sectionId}/move")
    public ResponseEntity<Map<String, Object>> moveSection(@PathVariable UUID id,
                                                           @PathVariable UUID sectionId,
                                                           @RequestBody MoveRequest request) {
        return ResponseEntity.ok(site.moveSection(id, sectionId, request.direction()));
    }

    @GetMapping("/businesses/{id}/website/address/check")
    public ResponseEntity<Map<String, Object>> checkAddress(@PathVariable UUID id,
                                                            @RequestParam("name") String name) {
        return ResponseEntity.ok(site.checkAddress(id, name));
    }

    @PutMapping("/businesses/{id}/website/address")
    public ResponseEntity<Map<String, Object>> setAddress(@PathVariable UUID id,
                                                          @RequestBody AddressRequest request) {
        return ResponseEntity.ok(site.setAddress(id, request.subdomain()));
    }

    @PostMapping("/businesses/{id}/website/publish")
    public ResponseEntity<Map<String, Object>> publish(@PathVariable UUID id) {
        return ResponseEntity.ok(site.publish(id));
    }

    @PostMapping("/businesses/{id}/website/unpublish")
    public ResponseEntity<Map<String, Object>> unpublish(@PathVariable UUID id) {
        return ResponseEntity.ok(site.unpublish(id));
    }

    @PostMapping(value = "/businesses/{id}/assets", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Map<String, Object>> uploadImage(@PathVariable UUID id,
                                                           @RequestParam("file") MultipartFile file) throws Exception {
        if (file == null) {
            throw ApiException.badRequest("NO_FILE", "Please choose a picture to upload.");
        }
        return ResponseEntity.ok(site.uploadImage(id, file.getBytes(), file.getOriginalFilename()));
    }

    @GetMapping("/businesses/{id}/assets/{assetId}")
    public ResponseEntity<byte[]> asset(@PathVariable UUID id, @PathVariable UUID assetId) {
        return imageResponse(site.downloadAsset(id, assetId), CacheControl.maxAge(java.time.Duration.ofMinutes(5))
                .cachePrivate());
    }

    /** Images are user content: never sniffed, never executed, never framed. */
    static ResponseEntity<byte[]> imageResponse(ImageFile file, CacheControl cache) {
        return ResponseEntity.ok()
                .cacheControl(cache)
                .header(HttpHeaders.CONTENT_TYPE, file.mime())
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Security-Policy", "default-src 'none'; style-src 'unsafe-inline'; sandbox")
                .body(file.bytes());
    }
}
