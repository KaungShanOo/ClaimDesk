package com.kaungshanoo.claimdesk.claim;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AttachmentRepository extends JpaRepository<Attachment, UUID> {

    @EntityGraph(attributePaths = "uploadedBy")
    List<Attachment> findByClaimIdAndStatusOrderByCreatedAtAsc(UUID claimId, AttachmentStatus status);

    long countByClaimIdAndStatus(UUID claimId, AttachmentStatus status);

    Optional<Attachment> findByIdAndClaimId(UUID id, UUID claimId);

    /** Every upload on the claim, whatever its status, including ones still in progress. */
    List<Attachment> findByClaimId(UUID claimId);
}
