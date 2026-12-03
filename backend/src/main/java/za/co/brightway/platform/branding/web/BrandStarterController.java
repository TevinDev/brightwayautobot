package za.co.brightway.platform.branding.web;

import java.util.List;
import java.util.Map;
import java.util.UUID;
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
import za.co.brightway.platform.branding.service.BrandService;

@RestController
public class BrandStarterController {

    private static final List<String> ALLOWED_UPLOAD_TYPES = List.of(
            "image/svg+xml", "image/png", "image/jpeg", "image/webp");

    private final BrandService brand;

    public BrandStarterController(BrandService brand) {
        this.brand = brand;
    }

    public record LogoPreviewRequest(String templateCode, String paletteId, String fontId,
                                     String businessName) {
    }

    public record SaveTemplateRequest(String templateCode, String paletteId, String fontId) {
    }

    public record LookRequest(String paletteId, String fontId) {
    }

    /** Everything the brand flow needs, in one call. */
    @GetMapping("/api/v1/businesses/{id}/brand-starter")
    public ResponseEntity<Map<String, Object>> starterKit(@PathVariable UUID id) {
        var business = brand.tenantBusiness(id);
        return ResponseEntity.ok(Map.of(
                "palettes", brand.palettesFor(business),
                "fonts", brand.fontsFor(business),
                "templates", brand.templatesFor(business.getCategory().name())));
    }

    /** Deterministic preview render (no persistence). */
    @PostMapping("/api/v1/businesses/{id}/brand-starter/logo-preview")
    public ResponseEntity<String> logoPreview(@PathVariable UUID id,
                                             @RequestBody LogoPreviewRequest request) {
        var business = brand.tenantBusiness(id);
        String name = request.businessName() != null ? request.businessName() : business.getName();
        String svg = brand.previewSvg(request.templateCode(), name,
                request.paletteId(), request.fontId());
        return ResponseEntity.ok().contentType(MediaType.valueOf("image/svg+xml")).body(svg);
    }

    @PostMapping("/api/v1/businesses/{id}/brand/logo-template")
    public ResponseEntity<Map<String, Object>> saveFromTemplate(
            @PathVariable UUID id, @RequestBody SaveTemplateRequest request) {
        return ResponseEntity.ok(brand.saveFromTemplate(
                id, request.templateCode(), request.paletteId(), request.fontId()));
    }

    @PostMapping("/api/v1/businesses/{id}/brand/logo-upload")
    public ResponseEntity<Map<String, Object>> uploadLogo(@PathVariable UUID id,
                                                          @RequestParam("file") MultipartFile file) throws Exception {
        String mime = file.getContentType() == null ? "" : file.getContentType();
        if (!ALLOWED_UPLOAD_TYPES.contains(mime)) {
            return ResponseEntity.badRequest().body(Map.of(
                    "code", "UNSUPPORTED_TYPE",
                    "message", "Please upload a PNG, JPG, WEBP or SVG image."));
        }
        if (file.getSize() > 5 * 1024 * 1024) {
            return ResponseEntity.badRequest().body(Map.of(
                    "code", "TOO_LARGE",
                    "message", "That image is too big — please keep it under 5MB."));
        }
        return ResponseEntity.ok(brand.saveUploadedLogo(
                id, file.getBytes(), mime, file.getOriginalFilename()));
    }

    @PutMapping("/api/v1/businesses/{id}/brand/look")
    public ResponseEntity<Map<String, Object>> updateLook(@PathVariable UUID id,
                                                          @RequestBody LookRequest request) {
        return ResponseEntity.ok(brand.updateLook(id, request.paletteId(), request.fontId()));
    }

    @GetMapping("/api/v1/businesses/{id}/brand")
    public ResponseEntity<Map<String, Object>> currentBrand(@PathVariable UUID id) {
        return ResponseEntity.ok(brand.currentBrand(id));
    }

    @GetMapping("/api/v1/businesses/{id}/brand/versions")
    public ResponseEntity<List<Map<String, Object>>> versions(@PathVariable UUID id) {
        return ResponseEntity.ok(brand.versionHistory(id));
    }

    @PostMapping("/api/v1/businesses/{id}/brand/revert/{version}")
    public ResponseEntity<Map<String, Object>> revert(@PathVariable UUID id, @PathVariable int version) {
        return ResponseEntity.ok(brand.revertTo(id, version));
    }

    /** Current logo bytes (SVG default, PNG on request). */
    @GetMapping("/api/v1/businesses/{id}/brand/logo")
    public ResponseEntity<byte[]> logo(@PathVariable UUID id, @RequestParam(defaultValue = "svg") String format) {
        byte[] bytes = brand.currentLogoBytes(id, format);
        String mime = "png".equalsIgnoreCase(format) ? "image/png" : "image/svg+xml";
        return ResponseEntity.ok().contentType(MediaType.valueOf(mime)).body(bytes);
    }
}
