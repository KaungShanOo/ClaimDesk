package com.kaungshanoo.claimdesk.claim;

import java.util.Locale;
import java.util.UUID;
import org.springframework.data.jpa.domain.Specification;

/** Optional filters for the claim list; each returns null when its filter isn't set. */
final class ClaimSpecifications {

    private ClaimSpecifications() {}

    static Specification<Claim> ownedBy(UUID customerId) {
        return (root, query, cb) -> cb.equal(root.get("customer").get("id"), customerId);
    }

    static Specification<Claim> reviewedBy(UUID adjusterId) {
        return adjusterId == null ? null : (root, query, cb) -> cb.equal(root.get("reviewer").get("id"), adjusterId);
    }

    static Specification<Claim> hasStatus(ClaimStatus status) {
        return status == null ? null : (root, query, cb) -> cb.equal(root.get("status"), status);
    }

    static Specification<Claim> hasType(ClaimType type) {
        return type == null ? null : (root, query, cb) -> cb.equal(root.get("type"), type);
    }

    /** Matches the claim reference or the customer's name or email, ignoring case. */
    static Specification<Claim> matches(String search) {
        if (search == null || search.isBlank()) {
            return null;
        }
        String pattern = "%" + escapeLike(search.trim().toLowerCase(Locale.ROOT)) + "%";
        return (root, query, cb) -> {
            var customer = root.get("customer");
            return cb.or(
                    cb.like(cb.lower(root.get("reference")), pattern, '\\'),
                    cb.like(cb.lower(customer.get("fullName")), pattern, '\\'),
                    cb.like(cb.lower(customer.get("email")), pattern, '\\'));
        };
    }

    // So a search for "50%" means the text "50%", not "50 followed by anything"
    private static String escapeLike(String text) {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
