package com.kaungshanoo.claimdesk.web;

/** A problem with one request field that only the service can detect; returned like a validation error. */
public class InvalidFieldException extends RuntimeException {

    private final String field;

    public InvalidFieldException(String field, String message) {
        super(message);
        this.field = field;
    }

    public String getField() {
        return field;
    }
}
