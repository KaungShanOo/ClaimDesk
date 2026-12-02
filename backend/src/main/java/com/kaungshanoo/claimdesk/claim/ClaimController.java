package com.kaungshanoo.claimdesk.claim;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import com.kaungshanoo.claimdesk.claim.ClaimDtos.ClaimDetailResponse;
import com.kaungshanoo.claimdesk.claim.ClaimDtos.ClaimResponse;
import com.kaungshanoo.claimdesk.claim.ClaimDtos.TransitionRequest;
import com.kaungshanoo.claimdesk.claim.ClaimDtos.CreateClaimRequest;
import com.kaungshanoo.claimdesk.claim.ClaimDtos.PageResponse;
import com.kaungshanoo.claimdesk.claim.ClaimDtos.QueueSummary;
import com.kaungshanoo.claimdesk.web.CurrentUser;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.io.IOException;
import java.net.URI;
import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/claims")
@Tag(name = "Claims", description = "Submit, list and review claims")
public class ClaimController {

    static final String TOTAL_COUNT_HEADER = "X-Total-Count";

    private final ClaimService claims;
    private final Clock clock;

    public ClaimController(ClaimService claims, Clock clock) {
        this.claims = claims;
        this.clock = clock;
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
            summary = "List claims, newest first unless sorted otherwise",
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
            @Parameter(description = "Adjusters: only claims they're reviewing or have decided")
                    @RequestParam(defaultValue = "false")
                    boolean mine,
            @Parameter(description = "The column to sort by; ties are broken newest first")
                    @RequestParam(defaultValue = "SUBMITTED")
                    ClaimSort sort,
            @Parameter(description = "`ASC` or `DESC`") @RequestParam(defaultValue = "DESC") Sort.Direction direction,
            @Parameter(description = "Zero-based page number") @RequestParam(defaultValue = "0") int page,
            @Parameter(description = "Page size, at most 50") @RequestParam(defaultValue = "20") int size) {
        return claims.list(CurrentUser.from(jwt), status, type, search, mine, sort, direction, page, size);
    }

    @Operation(
            summary = "Download claims as CSV",
            description = "Adjusters only. The claims the list returns for the same filters and sort, every page up "
                    + "to the first " + ClaimService.MAX_EXPORT_ROWS + ", with each decision's time and note. Opens in "
                    + "Excel, Google Sheets and Numbers; text that would start a spreadsheet formula is prefixed "
                    + "with `'`.")
    @ApiResponse(
            responseCode = "200",
            description = "A CSV file",
            headers = @Header(
                    name = ClaimController.TOTAL_COUNT_HEADER,
                    description = "How many claims matched in all; more than the file holds when it was cut off",
                    schema = @Schema(type = "integer")),
            content = @Content(mediaType = "text/csv", schema = @Schema(type = "string")))
    @ApiResponse(responseCode = "400", description = "Unknown status, type or sort")
    @ApiResponse(responseCode = "403", description = "Not an adjuster")
    @GetMapping("/export")
    @PreAuthorize("hasRole('ADJUSTER')")
    void export(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) ClaimStatus status,
            @RequestParam(required = false) ClaimType type,
            @Parameter(description = "Matches the reference, customer name or customer email")
                    @RequestParam(required = false)
                    String search,
            @Parameter(description = "Only claims the caller is reviewing or has decided")
                    @RequestParam(defaultValue = "false")
                    boolean mine,
            @Parameter(description = "The column to sort by; ties are broken newest first")
                    @RequestParam(defaultValue = "SUBMITTED")
                    ClaimSort sort,
            @Parameter(description = "`ASC` or `DESC`") @RequestParam(defaultValue = "DESC") Sort.Direction direction,
            HttpServletResponse response)
            throws IOException {
        // Load everything first, so an error still becomes a normal error response rather than half a file
        var export = claims.export(CurrentUser.from(jwt), status, type, search, mine, sort, direction);
        String fileName = "claims-%s.csv".formatted(LocalDate.now(clock));
        response.setContentType("text/csv");
        response.setCharacterEncoding("UTF-8");
        response.setHeader(
                HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.attachment().filename(fileName).build().toString());
        // So an API client can tell the file was cut off at the limit
        response.setHeader(TOTAL_COUNT_HEADER, String.valueOf(export.totalMatching()));
        ClaimCsv.write(export.rows(), response.getWriter());
    }

    @Operation(
            summary = "The adjuster queue at a glance",
            description = "Adjusters only. How many claims are new (`SUBMITTED`) and in review, and how many new "
                    + "ones have waited longer than `waitingAlertDays` days for an adjuster.")
    @ApiResponse(responseCode = "200", description = "Queue counts")
    @ApiResponse(responseCode = "403", description = "Not an adjuster")
    @GetMapping("/summary")
    @PreAuthorize("hasRole('ADJUSTER')")
    QueueSummary summary() {
        return claims.summary();
    }

    @Operation(
            summary = "One claim with its history and documents",
            description = "`nextStatuses` lists the statuses the viewer may move the claim to; it's always empty "
                    + "for customers, and for adjusters other than the reviewer once review starts. `canTakeOver` "
                    + "says whether the viewer may take the review over.")
    @ApiResponse(responseCode = "200", description = "The claim")
    @ApiResponse(responseCode = "404", description = "No such claim, or it belongs to another customer")
    @GetMapping("/{id}")
    ClaimDetailResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return claims.get(CurrentUser.from(jwt), id);
    }

    @Operation(
            summary = "Edit a claim",
            description = "The claim's customer only, while it's `SUBMITTED`: once review starts, it can't change.")
    @ApiResponse(responseCode = "200", description = "The updated claim")
    @ApiResponse(responseCode = "400", description = "Invalid fields")
    @ApiResponse(responseCode = "403", description = "Not a customer")
    @ApiResponse(responseCode = "404", description = "No such claim, or it belongs to another customer")
    @ApiResponse(
            responseCode = "409",
            description = "Review has started, or an adjuster started it at the same moment")
    @PutMapping("/{id}")
    @PreAuthorize("hasRole('CUSTOMER')")
    ClaimDetailResponse update(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody CreateClaimRequest request) {
        return claims.update(CurrentUser.from(jwt), id, request);
    }

    @Operation(
            summary = "Delete a claim",
            description = "The claim's customer only, while it's `SUBMITTED`. Deletes the claim, its history and "
                    + "its documents for good.")
    @ApiResponse(responseCode = "204", description = "Deleted")
    @ApiResponse(responseCode = "403", description = "Not a customer")
    @ApiResponse(responseCode = "404", description = "No such claim, or it belongs to another customer")
    @ApiResponse(
            responseCode = "409",
            description = "Review has started, or an adjuster started it at the same moment")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('CUSTOMER')")
    void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        claims.delete(CurrentUser.from(jwt), id);
    }

    /** Only adjusters move claims through the workflow. */
    @Operation(
            summary = "Move a claim along the workflow",
            description = "Adjusters only. `SUBMITTED` → `IN_REVIEW` → `APPROVED` or `REJECTED`; a note is "
                    + "required to reject, and decided claims are final. Starting the review makes the caller its "
                    + "reviewer, and only the reviewer may approve or reject it.")
    @ApiResponse(responseCode = "200", description = "The updated claim")
    @ApiResponse(responseCode = "400", description = "Invalid fields, or a rejection without a note")
    @ApiResponse(responseCode = "403", description = "Not an adjuster")
    @ApiResponse(responseCode = "404", description = "No such claim")
    @ApiResponse(
            responseCode = "409",
            description = "The move isn't allowed from the current status, another adjuster is reviewing the "
                    + "claim, or someone changed it at the same moment")
    @PostMapping("/{id}/transitions")
    @PreAuthorize("hasRole('ADJUSTER')")
    ClaimDetailResponse transition(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody TransitionRequest request) {
        return claims.transition(CurrentUser.from(jwt), id, request);
    }

    @Operation(
            summary = "Take over a review",
            description = "Adjusters only. Makes the caller the reviewer of a claim in review, for example while "
                    + "its reviewer is away. Recorded in the claim's history; the customer isn't notified.")
    @ApiResponse(responseCode = "200", description = "The updated claim")
    @ApiResponse(responseCode = "403", description = "Not an adjuster")
    @ApiResponse(responseCode = "404", description = "No such claim")
    @ApiResponse(
            responseCode = "409",
            description = "The claim isn't in review, the caller already reviews it, or someone changed it at the "
                    + "same moment")
    @PostMapping("/{id}/take-over")
    @PreAuthorize("hasRole('ADJUSTER')")
    ClaimDetailResponse takeOver(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return claims.takeOver(CurrentUser.from(jwt), id);
    }
}
