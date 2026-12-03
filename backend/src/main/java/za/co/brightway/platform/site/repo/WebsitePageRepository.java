package za.co.brightway.platform.site.repo;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import za.co.brightway.platform.site.domain.WebsitePage;

public interface WebsitePageRepository extends JpaRepository<WebsitePage, UUID> {

    List<WebsitePage> findByWebsiteIdOrderBySortOrderAsc(UUID websiteId);
}
