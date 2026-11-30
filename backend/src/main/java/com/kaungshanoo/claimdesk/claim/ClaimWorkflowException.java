package com.kaungshanoo.claimdesk.claim;

/** A status change the workflow doesn't allow, such as reopening an approved claim. */
public class ClaimWorkflowException extends RuntimeException {
    public ClaimWorkflowException(String message) {
        super(message);
    }
}
