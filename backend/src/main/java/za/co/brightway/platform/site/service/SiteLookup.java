package za.co.brightway.platform.site.service;

import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import za.co.brightway.platform.site.domain.Website;
import za.co.brightway.platform.site.repo.WebsiteRepository;

/** Read-only view of websites for other modules. No tenant check: callers authorise first. */
@Service
public class SiteLookup {

    public record SiteRef(UUID websiteId, UUID businessId, String subdomain, boolean published, boolean suspended) {
    }

    private final WebsiteRepository websites;

    public SiteLookup(WebsiteRepository websites) {
        this.websites = websites;
    }

    @Transactional(readOnly = true)
    public Optional<SiteRef> bySubdomain(String subdomain) {
        return websites.findBySubdomain(subdomain).map(SiteLookup::ref);
    }

    @Transactional(readOnly = true)
    public Optional<SiteRef> byWebsiteId(UUID websiteId) {
        return websites.findById(websiteId).map(SiteLookup::ref);
    }

    @Transactional(readOnly = true)
    public Optional<SiteRef> byBusinessId(UUID businessId) {
        return websites.findByBusinessId(businessId).map(SiteLookup::ref);
    }

    private static SiteRef ref(Website w) {
        return new SiteRef(w.getId(), w.getBusinessId(), w.getSubdomain(),
                Website.PUBLISHED.equals(w.getStatus()), w.isSuspended());
    }
}
