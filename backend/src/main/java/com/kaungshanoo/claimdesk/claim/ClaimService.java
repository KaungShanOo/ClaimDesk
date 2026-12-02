package com.kaungshanoo.claimdesk.claim;

import com.kaungshanoo.claimdesk.claim.ClaimDtos.ClaimDetailResponse;
import com.kaungshanoo.claimdesk.claim.ClaimDtos.ClaimEventResponse;
import com.kaungshanoo.claimdesk.claim.ClaimDtos.ClaimResponse;
import com.kaungshanoo.claimdesk.claim.ClaimDtos.CreateClaimRequest;
import com.kaungshanoo.claimdesk.claim.ClaimDtos.PageResponse;
import com.kaungshanoo.claimdesk.claim.ClaimDtos.QueueSummary;
import com.kaungshanoo.claimdesk.claim.ClaimDtos.TransitionRequest;
import com.kaungshanoo.claimdesk.user.Role;
import com.kaungshanoo.claimdesk.user.UserRepository;
import com.kaungshanoo.claimdesk.web.CurrentUser;
import com.kaungshanoo.claimdesk.web.InvalidFieldException;
import com.kaungshanoo.claimdesk.web.NotFoundException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ClaimService {

    static final int MAX_PAGE_SIZE = 50;

    /**
     * The most claims one CSV export holds; beyond this, narrow the filters. Keep MAX_EXPORT_ROWS in
     * frontend/src/api/claims.ts the same: the adjuster queue uses it to warn when an export is cut off.
     */
    static final int MAX_EXPORT_ROWS = 5000;

    private static final Set<ClaimStatus> DECIDED = Set.of(ClaimStatus.APPROVED, ClaimStatus.REJECTED);

    /** A new claim nobody has started reviewing after this many days is flagged in the adjuster queue. */
    static final int WAITING_ALERT_DAYS = 2;

    private final ClaimRepository claims;
    private final ClaimEventRepository events;
    private final AttachmentRepository attachments;
    private final UserRepository users;
    private final ClaimEmails emails;
    private final Thumbnails thumbnails;
    private final DeletedFiles deletedFiles;
    private final Clock clock;

    public ClaimService(
            ClaimRepository claims,
            ClaimEventRepository events,
            AttachmentRepository attachments,
            UserRepository users,
            ClaimEmails emails,
            Thumbnails thumbnails,
            DeletedFiles deletedFiles,
            Clock clock) {
        this.claims = claims;
        this.events = events;
        this.attachments = attachments;
        this.users = users;
        this.emails = emails;
        this.thumbnails = thumbnails;
        this.deletedFiles = deletedFiles;
        this.clock = clock;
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
        claims.save(claim);
        events.save(claim.submittedBy(customer));
        // Queued in this transaction: the email exists only if the claim does
        emails.submitted(claim);
        // Reload with the customer so the response has their name and email
        return ClaimResponse.from(claims.findWithCustomerById(claim.getId()).orElseThrow());
    }

    /** One page of the claims this user may see (see {@link #visibleClaims}), at most {@link #MAX_PAGE_SIZE} long. */
    @Transactional(readOnly = true)
    public PageResponse<ClaimResponse> list(
            CurrentUser user,
            ClaimStatus status,
            ClaimType type,
            String search,
            boolean mine,
            ClaimSort sort,
            Sort.Direction direction,
            int page,
            int size) {
        var pageable = PageRequest.of(
                Math.max(page, 0),
                Math.min(Math.max(size, 1), MAX_PAGE_SIZE),
                sort.toSort(direction));
        var spec = visibleClaims(user, status, type, search, mine);
        return PageResponse.from(claims.findAll(spec, pageable).map(ClaimResponse::from));
    }

    /**
     * Adjusters only (the controller checks): the claims the list shows with the same filters and sort, all pages
     * up to {@link #MAX_EXPORT_ROWS}, each with its approval or rejection, and how many matched in all.
     * The decisions come in one query, not one per claim.
     */
    @Transactional(readOnly = true)
    public ClaimCsv.Export export(
            CurrentUser user,
            ClaimStatus status,
            ClaimType type,
            String search,
            boolean mine,
            ClaimSort sort,
            Sort.Direction direction) {
        var spec = visibleClaims(user, status, type, search, mine);
        var page = claims.findAll(spec, PageRequest.of(0, MAX_EXPORT_ROWS, sort.toSort(direction)));
        var found = page.getContent();
        var ids = found.stream().map(Claim::getId).toList();
        Map<UUID, ClaimEvent> decisions = ids.isEmpty()
                ? Map.of()
                : events.findDecisions(ids, ClaimEventKind.STATUS_CHANGED, DECIDED).stream()
                        // Decided claims are final, so each has at most one decision
                        .collect(Collectors.toMap(event -> event.getClaim().getId(), event -> event, (a, b) -> a));
        var rows = found.stream().map(claim -> new ClaimCsv.Row(claim, decisions.get(claim.getId()))).toList();
        return new ClaimCsv.Export(rows, page.getTotalElements());
    }

    /** Customers only ever see their own claims; adjusters see all, and can search by customer. */
    private Specification<Claim> visibleClaims(
            CurrentUser user, ClaimStatus status, ClaimType type, String search, boolean mine) {
        boolean adjuster = user.role() == Role.ADJUSTER;
        var filters = new ArrayList<Specification<Claim>>();
        filters.add(ClaimSpecifications.hasStatus(status));
        filters.add(ClaimSpecifications.hasType(type));
        filters.add(adjuster ? ClaimSpecifications.matches(search) : ClaimSpecifications.ownedBy(user.id()));
        // An adjuster's own work: claims they're reviewing or have decided
        filters.add(adjuster && mine ? ClaimSpecifications.reviewedBy(user.id()) : null);
        filters.removeIf(Objects::isNull);
        return Specification.allOf(filters);
    }

    /** Adjusters only (the controller checks): what's waiting in the queue. */
    @Transactional(readOnly = true)
    public QueueSummary summary() {
        Instant cutoff = clock.instant().minus(Duration.ofDays(WAITING_ALERT_DAYS));
        return new QueueSummary(
                claims.countByStatus(ClaimStatus.SUBMITTED),
                claims.countByStatus(ClaimStatus.IN_REVIEW),
                claims.countByStatusAndCreatedAtBefore(ClaimStatus.SUBMITTED, cutoff),
                WAITING_ALERT_DAYS);
    }

    /** Another customer's claim looks exactly like a missing one, so IDs can't be probed. */
    @Transactional(readOnly = true)
    public ClaimDetailResponse get(CurrentUser user, UUID id) {
        return detail(user, findVisible(user, id));
    }

    /**
     * Moves a claim along the workflow (adjusters only) and records who did it and why. If another adjuster
     * changes the claim at the same moment, the version check fails and this one is rejected with a conflict.
     */
    @Transactional
    public ClaimDetailResponse transition(CurrentUser user, UUID id, TransitionRequest request) {
        if (request.status() == ClaimStatus.REJECTED && (request.note() == null || request.note().isBlank())) {
            throw new InvalidFieldException("note", "is required when rejecting a claim");
        }
        Claim claim = findVisible(user, id);
        ClaimEvent event = claim.moveTo(request.status(), users.getReferenceById(user.id()), request.note(), clock.instant());
        events.save(event);
        emails.statusChanged(claim, event);
        // Flush now so a concurrent change surfaces as a conflict here, not after the response is built
        claims.saveAndFlush(claim);
        return detail(user, claim);
    }

    /**
     * An adjuster takes over a claim another adjuster is reviewing (adjusters only), for example while they're
     * away. Recorded in the history; the customer isn't told, since nothing changes for them. Two adjusters taking
     * it over at the same moment fail the version check, so only one of them gets it.
     */
    @Transactional
    public ClaimDetailResponse takeOver(CurrentUser user, UUID id) {
        Claim claim = findVisible(user, id);
        events.save(claim.takeOver(users.getReferenceById(user.id()), clock.instant()));
        claims.saveAndFlush(claim);
        return detail(user, claim);
    }

    /** The customer corrects their claim before review starts; what changed goes in its history. */
    @Transactional
    public ClaimDetailResponse update(CurrentUser user, UUID id, CreateClaimRequest request) {
        Claim claim = findVisible(user, id);
        claim.updateDetails(
                        request.type(),
                        request.incidentDate(),
                        request.description().trim(),
                        request.amountClaimed(),
                        users.getReferenceById(user.id()),
                        clock.instant())
                .ifPresent(events::save);
        // Flush now so an adjuster starting the review at the same moment surfaces as a conflict here
        claims.saveAndFlush(claim);
        return detail(user, claim);
    }

    /**
     * The customer deletes their claim before review starts: the claim, its history and its documents are gone
     * for good. Nobody has reviewed it yet, so there's no decision to keep a record of.
     */
    @Transactional
    public void delete(CurrentUser user, UUID id) {
        Claim claim = findVisible(user, id);
        claim.requireCustomerCanChange("A claim can be deleted");
        var documents = attachments.findByClaimId(claim.getId());
        attachments.deleteAll(documents);
        events.deleteByClaimId(claim.getId());
        // Checks the version: if an adjuster started the review meanwhile, this fails and nothing is deleted
        claims.delete(claim);
        claims.flush();
        deletedFiles.afterCommit(documents);
    }

    /** The claim if this user may see it: customers only their own, adjusters any. Package-wide for attachments. */
    Claim findVisible(CurrentUser user, UUID id) {
        return claims.findWithCustomerById(id)
                .filter(claim -> user.role() == Role.ADJUSTER || claim.getCustomer().getId().equals(user.id()))
                .orElseThrow(() -> new NotFoundException("Claim not found"));
    }

    private ClaimDetailResponse detail(CurrentUser user, Claim claim) {
        boolean adjuster = user.role() == Role.ADJUSTER;
        var history = events.findByClaimIdOrderByCreatedAtAsc(claim.getId()).stream()
                // Who reviews the claim is internal: customers see one review, not hand-overs between adjusters
                .filter(event -> adjuster || !event.isTakeOver())
                .map(ClaimEventResponse::from)
                .toList();
        var documents = attachments.findByClaimIdAndStatusOrderByCreatedAtAsc(claim.getId(), AttachmentStatus.AVAILABLE)
                .stream()
                .map(thumbnails::describe)
                .toList();
        var next = adjuster && claim.mayBeMovedBy(user.id()) ? claim.getStatus().next() : Set.<ClaimStatus>of();
        boolean canTakeOver =
                adjuster && claim.getStatus() == ClaimStatus.IN_REVIEW && !claim.isReviewedBy(user.id());
        // Customers only ever load their own claims, so "not an adjuster" means "this claim's customer"
        boolean editable = !adjuster && claim.getStatus().customerCanChange();
        return new ClaimDetailResponse(ClaimResponse.from(claim), history, documents, next, canTakeOver, editable);
    }

    String nextReference() {
        return "CLM-%06d".formatted(claims.nextReferenceNumber());
    }
}
