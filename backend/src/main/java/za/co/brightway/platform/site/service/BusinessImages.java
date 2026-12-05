package za.co.brightway.platform.site.service;

import java.io.IOException;
import java.io.InputStream;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import za.co.brightway.platform.branding.domain.Asset;
import za.co.brightway.platform.branding.repo.AssetRepository;
import za.co.brightway.platform.branding.storage.StoragePort;
import za.co.brightway.platform.shared.error.ApiException;

/**
 * Pictures uploaded through POST /businesses/{id}/assets, for other modules (the shop).
 * No tenant check: callers must already know the business is the right one.
 */
@Service
public class BusinessImages {

    private final AssetRepository assets;
    private final StoragePort storage;

    public BusinessImages(AssetRepository assets, StoragePort storage) {
        this.assets = assets;
        this.storage = storage;
    }

    @Transactional(readOnly = true)
    public boolean belongsTo(UUID businessId, UUID assetId) {
        return assets.findById(assetId).map(a -> a.getBusinessId().equals(businessId)).orElse(false);
    }

    @Transactional(readOnly = true)
    public ImageFile read(UUID businessId, UUID assetId) {
        Asset asset = assets.findById(assetId)
                .filter(a -> a.getBusinessId().equals(businessId))
                .orElseThrow(() -> ApiException.notFound("We couldn't find that picture."));
        try (InputStream in = storage.get(asset.getStorageKey())) {
            return new ImageFile(asset.getMime(), in.readAllBytes());
        } catch (IOException e) {
            throw ApiException.notFound("We couldn't find that picture.");
        }
    }
}
