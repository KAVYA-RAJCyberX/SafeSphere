package com.safesphere.auth;

/**
 * Application roles matching the database {@code roles} table.
 */
public enum Role {
    PLATFORM_ADMIN,
    TENANT_ADMIN,
    SITE_MANAGER,
    SAFETY_OFFICER,
    VIEWER
}
