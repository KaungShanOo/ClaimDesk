package com.kaungshanoo.claimdesk.claim;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface ClaimEventRepository extends JpaRepository<ClaimEvent, UUID> {

    @EntityGraph(attributePaths = "actor")
    List<ClaimEvent> findByClaimIdOrderByCreatedAtAsc(UUID claimId);

    /** The approvals and rejections among these claims, in one query: the export's decision columns. */
    @Query("select e from ClaimEvent e where e.claim.id in :claimIds and e.kind = :kind and e.toStatus in :statuses")
    List<ClaimEvent> findDecisions(
            Collection<UUID> claimIds, ClaimEventKind kind, Collection<ClaimStatus> statuses);

    @Modifying
    @Query("delete from ClaimEvent e where e.claim.id = :claimId")
    void deleteByClaimId(UUID claimId);
}
