package com.civictrack.domain;

/** Role name constants stored in users.role column. Spring Security prepends the ROLE_ prefix automatically. */
public final class UserRoles {
    public static final String CITIZEN = "CITIZEN";
    public static final String ADMIN   = "ADMIN";
    public static final String OFFICER = "OFFICER";

    private UserRoles() {
    }
}
