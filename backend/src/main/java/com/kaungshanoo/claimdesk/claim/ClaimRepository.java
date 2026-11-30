package com.kaungshanoo.claimdesk.claim;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

public interface ClaimRepository extends JpaRepository<Claim, UUID>, JpaSpecificationExecutor<Claim> {

    /** Loads each claim's customer in the same query, so a page of claims is one query, not 1 + N. */
    @Override
    @EntityGraph(attributePaths = "customer")
    Page<Claim> findAll(Specification<Claim> spec, Pageable pageable);

    @EntityGraph(attributePaths = "customer")
    Optional<Claim> findWithCustomerById(UUID id);

    boolean existsByCustomerId(UUID customerId);

    @Query(value = "SELECT nextval('claim_reference_seq')", nativeQuery = true)
    long nextReferenceNumber();
}
