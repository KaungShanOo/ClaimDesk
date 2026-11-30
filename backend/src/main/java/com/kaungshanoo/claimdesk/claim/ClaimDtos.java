package com.kaungshanoo.claimdesk.claim;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;

public final class ClaimDtos {

    private ClaimDtos() {}

    public record CreateClaimRequest(
            @NotNull ClaimType type,
            @NotNull @PastOrPresent(message = "must be today or earlier") LocalDate incidentDate,
            @NotBlank @Size(min = 20, max = 2000, message = "must be between 20 and 2000 characters") String description,
            @NotNull
                    @DecimalMin(value = "0.01", message = "must be greater than 0")
                    @DecimalMax(value = "1000000.00", message = "must be at most 1,000,000")
                    @Digits(integer = 7, fraction = 2, message = "must have at most 2 decimal places")
                    BigDecimal amountClaimed) {}

    public record CustomerSummary(UUID id, String fullName, String email) {}

    public record ClaimResponse(
            UUID id,
            String reference,
            ClaimType type,
            ClaimStatus status,
            LocalDate incidentDate,
            String description,
            BigDecimal amountClaimed,
            CustomerSummary customer,
            Instant createdAt,
            Instant updatedAt) {

        static ClaimResponse from(Claim claim) {
            var c = claim.getCustomer();
            return new ClaimResponse(
                    claim.getId(),
                    claim.getReference(),
                    claim.getType(),
                    claim.getStatus(),
                    claim.getIncidentDate(),
                    claim.getDescription(),
                    claim.getAmountClaimed(),
                    new CustomerSummary(c.getId(), c.getFullName(), c.getEmail()),
                    claim.getCreatedAt(),
                    claim.getUpdatedAt());
        }
    }

    /** A page of results in a stable shape, rather than serializing Spring's Page directly. */
    public record PageResponse<T>(List<T> items, int page, int size, long totalItems, int totalPages) {
        static <T> PageResponse<T> from(Page<T> page) {
            return new PageResponse<>(
                    page.getContent(), page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
        }
    }
}
