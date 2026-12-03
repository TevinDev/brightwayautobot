package za.co.brightway.platform.tenancy.service;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import za.co.brightway.platform.shared.error.ApiException;
import za.co.brightway.platform.shared.web.CurrentUser;
import za.co.brightway.platform.tenancy.domain.Business;
import za.co.brightway.platform.tenancy.domain.BusinessMember;
import za.co.brightway.platform.tenancy.repo.BusinessMemberRepository;
import za.co.brightway.platform.tenancy.repo.BusinessRepository;

/**
 * Single source of truth for tenant access. Every tenant-scoped use-case MUST
 * resolve the business through this service — never from a client-supplied id alone.
 * Non-members always receive 404 (no tenant enumeration).
 */
@Service
public class TenantAccess {

    private final BusinessRepository businesses;
    private final BusinessMemberRepository members;

    public TenantAccess(BusinessRepository businesses, BusinessMemberRepository members) {
        this.businesses = businesses;
        this.members = members;
    }

    /**
     * Resolves a business the current user is a member of, or 404.
     * EDITOR-or-above required to mutate (write=true).
     */
    @Transactional(readOnly = true)
    public Business requireBusiness(UUID businessId, boolean write) {
        UUID userId = CurrentUser.get();
        BusinessMember membership = members.findByBusinessIdAndUserId(businessId, userId)
                .orElseThrow(() -> ApiException.notFound("We couldn't find that business."));
        if (write && membership.getRole() == BusinessMember.Role.VIEWER) {
            throw ApiException.notFound("We couldn't find that business.");
        }
        return businesses.findById(businessId)
                .orElseThrow(() -> ApiException.notFound("We couldn't find that business."));
    }

    @Transactional(readOnly = true)
    public List<Business> myBusinesses() {
        UUID userId = CurrentUser.get();
        return members.findByUserId(userId).stream()
                .map(m -> businesses.findById(m.getBusinessId()).orElse(null))
                .filter(b -> b != null)
                .toList();
    }

    /** Persists a business already resolved through requireBusiness (caller has passed the write check). */
    @Transactional
    public Business save(Business business) {
        return businesses.save(business);
    }

    @Transactional
    public Business createForCurrentUser(String name, Business.Category category) {
        UUID userId = CurrentUser.get();
        Business business = businesses.save(new Business(name, category, userId));
        members.save(new BusinessMember(business.getId(), userId, BusinessMember.Role.OWNER));
        return business;
    }
}
