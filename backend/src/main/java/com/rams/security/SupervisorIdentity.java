package com.rams.security;

public final class SupervisorIdentity {

    public static final String EMAIL = "chaman@apiit.lk";

    private SupervisorIdentity() {
    }

    public static boolean matches(String email) {
        return EMAIL.equalsIgnoreCase(email == null ? "" : email.trim());
    }
}
