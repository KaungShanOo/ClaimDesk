package com.kaungshanoo.claimdesk.claim;

import com.kaungshanoo.claimdesk.claim.ClaimDtos.ClaimResponse;
import com.kaungshanoo.claimdesk.claim.ClaimDtos.CreateClaimRequest;
import com.kaungshanoo.claimdesk.claim.ClaimDtos.PageResponse;
import com.kaungshanoo.claimdesk.user.Role;
import com.kaungshanoo.claimdesk.user.UserRepository;
import com.kaungshanoo.claimdesk.web.CurrentUser;
import com.kaungshanoo.claimdesk.web.NotFoundException;
import java.util.ArrayList;
import java.util.Objects;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ClaimService {

    static final int MAX_PAGE_SIZE = 50;

    private final ClaimRepository claims;
    private final UserRepository users;

    public ClaimService(ClaimRepository claims, UserRepository users) {
        this.claims = claims;
        this.users = users;
    }

    @Transactional
    public ClaimResponse create(CurrentUser user, CreateClaimRequest request) {
        var customer = users.getReferenceById(user.id());
        var claim = new Claim(
                nextReference(),
                customer,
                request.type(),
                request.incidentDate(),
                request.description().trim(),
                request.amountClaimed());
        // Reload with the customer so the response has their name and email
        return ClaimResponse.from(claims.findWithCustomerById(claims.save(claim).getId()).orElseThrow());
    }

    /** Customers only ever see their own claims; adjusters see all, and can search by customer. */
    @Transactional(readOnly = true)
    public PageResponse<ClaimResponse> list(
            CurrentUser user, ClaimStatus status, ClaimType type, String search, int page, int size) {
        var filters = new ArrayList<Specification<Claim>>();
        filters.add(ClaimSpecifications.hasStatus(status));
        filters.add(ClaimSpecifications.hasType(type));
        filters.add(user.role() == Role.ADJUSTER
                ? ClaimSpecifications.matches(search)
                : ClaimSpecifications.ownedBy(user.id()));
        filters.removeIf(Objects::isNull);
        var spec = Specification.allOf(filters);
        var pageable = PageRequest.of(
                Math.max(page, 0),
                Math.min(Math.max(size, 1), MAX_PAGE_SIZE),
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("reference")));
        return PageResponse.from(claims.findAll(spec, pageable).map(ClaimResponse::from));
    }

    /** Another customer's claim looks exactly like a missing one, so IDs can't be probed. */
    @Transactional(readOnly = true)
    public ClaimResponse get(CurrentUser user, UUID id) {
        return claims.findWithCustomerById(id)
                .filter(claim -> user.role() == Role.ADJUSTER || claim.getCustomer().getId().equals(user.id()))
                .map(ClaimResponse::from)
                .orElseThrow(() -> new NotFoundException("Claim not found"));
    }

    String nextReference() {
        return "CLM-%06d".formatted(claims.nextReferenceNumber());
    }
}
