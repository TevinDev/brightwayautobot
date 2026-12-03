package za.co.brightway.platform.onboarding.repo;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import za.co.brightway.platform.onboarding.domain.OnboardingState;

public interface OnboardingStateRepository extends JpaRepository<OnboardingState, UUID> {

    Optional<OnboardingState> findByUserId(UUID userId);
}
