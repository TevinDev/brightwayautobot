package za.co.brightway.platform.site.repo;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import za.co.brightway.platform.site.domain.Template;

public interface TemplateRepository extends JpaRepository<Template, UUID> {

    List<Template> findByActiveTrue();

    Optional<Template> findByCodeAndActiveTrue(String code);
}
