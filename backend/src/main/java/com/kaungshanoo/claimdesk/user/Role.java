package com.kaungshanoo.claimdesk.user;

public enum Role {
    /** Submits and tracks their own claims. Anyone can sign up as a customer. */
    CUSTOMER,
    /** Reviews claims and decides on them. Never created through public sign-up. */
    ADJUSTER
}
