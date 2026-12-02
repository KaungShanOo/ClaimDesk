package com.kaungshanoo.claimdesk.claim;

import org.springframework.data.domain.Sort;

/** The columns the claim list can be sorted by; only these, so a request can't sort by arbitrary properties. */
public enum ClaimSort {
    SUBMITTED("createdAt"),
    REFERENCE("reference"),
    CUSTOMER("customer.fullName"),
    TYPE("type"),
    INCIDENT_DATE("incidentDate"),
    AMOUNT("amountClaimed"),
    STATUS("status"),
    REVIEWER("reviewer.fullName");

    private final String property;

    ClaimSort(String property) {
        this.property = property;
    }

    /**
     * Sorts by this column, then newest first so equal values keep a stable order across pages. Claims without a
     * reviewer come last either way.
     */
    Sort toSort(Sort.Direction direction) {
        Sort newestFirst = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("reference"));
        if (this == SUBMITTED) {
            return Sort.by(new Sort.Order(direction, "createdAt"), new Sort.Order(direction, "reference"));
        }
        return Sort.by(new Sort.Order(direction, property).nullsLast()).and(newestFirst);
    }
}
