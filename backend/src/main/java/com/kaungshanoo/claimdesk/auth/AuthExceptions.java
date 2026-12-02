package com.kaungshanoo.claimdesk.auth;

public final class AuthExceptions {

    private AuthExceptions() {}

    public static class EmailAlreadyRegisteredException extends RuntimeException {
        public EmailAlreadyRegisteredException() {
            super("An account with this email already exists");
        }
    }

    public static class SignupDisabledException extends RuntimeException {
        public SignupDisabledException() {
            super("Sign-up is turned off in this demo. Use one of the demo accounts instead.");
        }
    }

    /** Deliberately vague: the caller must not learn whether the email exists. */
    public static class InvalidCredentialsException extends RuntimeException {
        public InvalidCredentialsException() {
            super("Invalid email or password");
        }
    }

    /** A valid token for an account that no longer exists (e.g. after the nightly demo reset). */
    public static class AccountGoneException extends RuntimeException {
        public AccountGoneException() {
            super("Your session has expired or isn't valid. Log in again.");
        }
    }
}
