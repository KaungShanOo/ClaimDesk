package com.kaungshanoo.claimdesk.claim;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface ClaimEventRepository extends JpaRepository<ClaimEvent, UUID> {

    @EntityGraph(attributePaths = "actor")
    List<ClaimEvent> findByClaimIdOrderByCreatedAtAsc(UUID claimId);

    @Modifying
    @Query("delete from ClaimEvent e where e.claim.id = :claimId")
    void deleteByClaimId(UUID claimId);
}
