package com.kaungshanoo.claimdesk.claim;

/** What a history entry records. Every kind but {@link #STATUS_CHANGED} leaves the status as it was. */
public enum ClaimEventKind {
    /** Filed, or moved along the workflow. */
    STATUS_CHANGED,
    /** An adjuster took over the review from another. Internal: customers don't see these. */
    TAKEN_OVER,
    /** The customer corrected the claim's details; the note lists what changed. */
    EDITED,
    /** A document was added; the note is its file name. */
    DOCUMENT_ADDED,
    /** The customer removed a document, before review started; the note is its file name. */
    DOCUMENT_REMOVED
}
