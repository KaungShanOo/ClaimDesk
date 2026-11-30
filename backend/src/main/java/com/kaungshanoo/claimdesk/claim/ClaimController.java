package com.kaungshanoo.claimdesk.claim;

import com.kaungshanoo.claimdesk.claim.ClaimDtos.ClaimDetailResponse;
import com.kaungshanoo.claimdesk.claim.ClaimDtos.ClaimResponse;
import com.kaungshanoo.claimdesk.claim.ClaimDtos.TransitionRequest;
import com.kaungshanoo.claimdesk.claim.ClaimDtos.CreateClaimRequest;
import com.kaungshanoo.claimdesk.claim.ClaimDtos.PageResponse;
import com.kaungshanoo.claimdesk.web.CurrentUser;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/claims")
public class ClaimController {

    private final ClaimService claims;

    public ClaimController(ClaimService claims) {
        this.claims = claims;
    }

    /** Only customers file claims; adjusters review them. */
    @PostMapping
    @PreAuthorize("hasRole('CUSTOMER')")
    ResponseEntity<ClaimResponse> create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateClaimRequest request) {
        ClaimResponse claim = claims.create(CurrentUser.from(jwt), request);
        return ResponseEntity.created(URI.create("/api/claims/" + claim.id())).body(claim);
    }

    @GetMapping
    PageResponse<ClaimResponse> list(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) ClaimStatus status,
            @RequestParam(required = false) ClaimType type,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return claims.list(CurrentUser.from(jwt), status, type, search, page, size);
    }

    @GetMapping("/{id}")
    ClaimDetailResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return claims.get(CurrentUser.from(jwt), id);
    }

    /** Only adjusters move claims through the workflow. */
    @PostMapping("/{id}/transitions")
    @PreAuthorize("hasRole('ADJUSTER')")
    ClaimDetailResponse transition(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody TransitionRequest request) {
        return claims.transition(CurrentUser.from(jwt), id, request);
    }
}
