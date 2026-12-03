package za.co.brightway.platform.site.repo;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import za.co.brightway.platform.site.domain.PageSection;

public interface PageSectionRepository extends JpaRepository<PageSection, UUID> {

    List<PageSection> findByPageIdOrderBySortOrderAsc(UUID pageId);

    /** Tenant-safe lookup: the section must belong to a page of the given website. */
    @Query("select s from PageSection s where s.id = :id and s.pageId in "
            + "(select p.id from WebsitePage p where p.websiteId = :websiteId)")
    Optional<PageSection> findForWebsite(@Param("id") UUID id, @Param("websiteId") UUID websiteId);
}
