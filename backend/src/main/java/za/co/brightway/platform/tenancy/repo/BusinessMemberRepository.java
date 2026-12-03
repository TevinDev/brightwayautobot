package za.co.brightway.platform.tenancy.repo;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import za.co.brightway.platform.tenancy.domain.BusinessMember;

public interface BusinessMemberRepository extends JpaRepository<BusinessMember, UUID> {

    List<BusinessMember> findByUserId(UUID userId);

    List<BusinessMember> findByBusinessId(UUID businessId);

    Optional<BusinessMember> findByBusinessIdAndUserId(UUID businessId, UUID userId);
}
