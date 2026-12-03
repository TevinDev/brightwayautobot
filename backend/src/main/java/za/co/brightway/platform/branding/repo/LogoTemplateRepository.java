package za.co.brightway.platform.branding.repo;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import za.co.brightway.platform.branding.domain.LogoTemplate;

public interface LogoTemplateRepository extends JpaRepository<LogoTemplate, UUID> {
    List<LogoTemplate> findByActiveTrue();

    Optional<LogoTemplate> findByCodeAndActiveTrue(String code);
}
