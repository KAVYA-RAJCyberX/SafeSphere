package com.safesphere.subscriptions;

public enum SubscriptionState {
    ACTIVE,
    PAYMENT_PENDING,
    GRACE_PERIOD,
    SUSPENDED,
    EXPIRED,
    REACTIVATION_REQUIRED
}
