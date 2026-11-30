package com.kaungshanoo.claimdesk.auth;

public final class AuthExceptions {

    private AuthExceptions() {}

    public static class EmailAlreadyRegisteredException extends RuntimeException {
        public EmailAlreadyRegisteredException() {
            super("An account with this email already exists");
        }
    }

    /** Deliberately vague: the caller must not learn whether the email exists. */
    public static class InvalidCredentialsException extends RuntimeException {
        public InvalidCredentialsException() {
            super("Invalid email or password");
        }
    }
}
