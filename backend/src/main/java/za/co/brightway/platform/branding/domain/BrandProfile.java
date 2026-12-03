package za.co.brightway.platform.branding.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "brand_profiles")
public class BrandProfile {

    @Id
    private UUID id;

    private UUID businessId;
    private UUID logoAssetId;
    private String paletteId;
    private String fontId;
    private String templateCode;
    private int version;
    private UUID createdBy;
    private Instant createdAt;
    private Instant updatedAt;

    protected BrandProfile() {
    }

    public BrandProfile(UUID businessId, UUID createdBy) {
        this.id = UUID.randomUUID();
        this.businessId = businessId;
        this.createdBy = createdBy;
        this.version = 1;
    }

    @PrePersist
    void prePersist() {
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    @PreUpdate
    void preUpdate() {
        this.updatedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getBusinessId() {
        return businessId;
    }

    public UUID getLogoAssetId() {
        return logoAssetId;
    }

    public void setLogo(UUID logoAssetId, String templateCode) {
        this.logoAssetId = logoAssetId;
        if (templateCode != null) {
            this.templateCode = templateCode;
        }
    }

    public String getPaletteId() {
        return paletteId;
    }

    public String getFontId() {
        return fontId;
    }

    public String getTemplateCode() {
        return templateCode;
    }

    public int getVersion() {
        return version;
    }

    public void applyLook(String paletteId, String fontId) {
        if (paletteId != null) {
            this.paletteId = paletteId;
        }
        if (fontId != null) {
            this.fontId = fontId;
        }
    }

    public void bumpVersion() {
        this.version = this.version + 1;
    }

    public void restore(BrandProfileVersionSnap snap) {
        this.logoAssetId = snap.logoAssetId();
        this.paletteId = snap.paletteId();
        this.fontId = snap.fontId();
        this.templateCode = snap.templateCode();
        this.version = this.version + 1;
    }

    public record BrandProfileVersionSnap(UUID logoAssetId, String paletteId, String fontId, String templateCode) {
    }
}
