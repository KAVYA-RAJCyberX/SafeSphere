package com.safesphere.incidents;

/**
 * Valid lifecycle states for a safety incident.
 */
public enum IncidentStatus {
    OPEN,
    ACKNOWLEDGED,
    RESOLVED,
    FALSE_POSITIVE;

    public boolean canTransitionTo(IncidentStatus target) {
        if (target == null) {
            return false;
        }
        return switch (this) {
            case OPEN -> target == ACKNOWLEDGED || target == FALSE_POSITIVE;
            case ACKNOWLEDGED -> target == RESOLVED || target == FALSE_POSITIVE;
            case RESOLVED, FALSE_POSITIVE -> false;
        };
    }
}
