package za.co.brightway.platform.site.repo;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import za.co.brightway.platform.site.domain.TemplateVersion;

public interface TemplateVersionRepository extends JpaRepository<TemplateVersion, UUID> {

    Optional<TemplateVersion> findFirstByTemplateIdOrderByVersionDesc(UUID templateId);
}
