package com.kaungshanoo.claimdesk.claim;

public enum AttachmentStatus {
    /** An upload link was issued; the file may or may not have arrived yet. */
    PENDING,
    /** Uploaded and verified. Only these are shown and downloadable. */
    AVAILABLE,
    /** Failed verification; the stored file was deleted. */
    REJECTED
}
