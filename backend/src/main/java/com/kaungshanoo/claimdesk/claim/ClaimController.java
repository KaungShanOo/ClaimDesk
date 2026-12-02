package com.kaungshanoo.claimdesk.claim;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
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
@Tag(name = "Claims", description = "Submit, list and review claims")
public class ClaimController {

    private final ClaimService claims;

    public ClaimController(ClaimService claims) {
        this.claims = claims;
    }

    /** Only customers file claims; adjusters review them. */
    @Operation(summary = "Submit a claim", description = "Customers only. The claim starts as `SUBMITTED`.")
    @ApiResponse(responseCode = "201", description = "Claim created")
    @ApiResponse(responseCode = "400", description = "Invalid fields")
    @ApiResponse(responseCode = "403", description = "Not a customer")
    @PostMapping
    @PreAuthorize("hasRole('CUSTOMER')")
    ResponseEntity<ClaimResponse> create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateClaimRequest request) {
        ClaimResponse claim = claims.create(CurrentUser.from(jwt), request);
        return ResponseEntity.created(URI.create("/api/claims/" + claim.id())).body(claim);
    }

    @Operation(
            summary = "List claims, newest first",
            description = "Customers see their own claims. Adjusters see all claims and can filter them.")
    @ApiResponse(responseCode = "200", description = "A page of claims")
    @ApiResponse(responseCode = "400", description = "Unknown status or type")
    @GetMapping
    PageResponse<ClaimResponse> list(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) ClaimStatus status,
            @RequestParam(required = false) ClaimType type,
            @Parameter(description = "Matches the reference, customer name or customer email")
                    @RequestParam(required = false)
                    String search,
            @Parameter(description = "Zero-based page number") @RequestParam(defaultValue = "0") int page,
            @Parameter(description = "Page size, at most 50") @RequestParam(defaultValue = "20") int size) {
        return claims.list(CurrentUser.from(jwt), status, type, search, page, size);
    }

    @Operation(
            summary = "One claim with its history and documents",
            description = "`nextStatuses` lists the statuses the viewer may move the claim to; it's always empty "
                    + "for customers.")
    @ApiResponse(responseCode = "200", description = "The claim")
    @ApiResponse(responseCode = "404", description = "No such claim, or it belongs to another customer")
    @GetMapping("/{id}")
    ClaimDetailResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return claims.get(CurrentUser.from(jwt), id);
    }

    /** Only adjusters move claims through the workflow. */
    @Operation(
            summary = "Move a claim along the workflow",
            description = "Adjusters only. `SUBMITTED` → `IN_REVIEW` → `APPROVED` or `REJECTED`; a note is "
                    + "required to reject, and decided claims are final.")
    @ApiResponse(responseCode = "200", description = "The updated claim")
    @ApiResponse(responseCode = "400", description = "Invalid fields, or a rejection without a note")
    @ApiResponse(responseCode = "403", description = "Not an adjuster")
    @ApiResponse(responseCode = "404", description = "No such claim")
    @ApiResponse(
            responseCode = "409",
            description = "The move isn't allowed from the current status, or someone changed the claim at the "
                    + "same moment")
    @PostMapping("/{id}/transitions")
    @PreAuthorize("hasRole('ADJUSTER')")
    ClaimDetailResponse transition(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody TransitionRequest request) {
        return claims.transition(CurrentUser.from(jwt), id, request);
    }
}
