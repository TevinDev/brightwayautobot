package za.co.brightway.platform.identity.repo;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import za.co.brightway.platform.identity.domain.EmailToken;

public interface EmailTokenRepository extends JpaRepository<EmailToken, UUID> {

    Optional<EmailToken> findByTokenHash(String tokenHash);

    Optional<EmailToken> findFirstByUserIdAndPurposeAndUsedAtIsNullOrderByCreatedAtDesc(
            UUID userId, EmailToken.Purpose purpose);

    java.util.List<EmailToken> findByUserIdAndPurposeAndUsedAtIsNull(UUID userId, EmailToken.Purpose purpose);
}
