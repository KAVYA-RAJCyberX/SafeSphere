package com.safesphere.subscriptions;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TenantSubscriptionRepository extends JpaRepository<TenantSubscription, UUID> {
    List<TenantSubscription> findByTenantIdOrderByCreatedAtDesc(UUID tenantId);
    Optional<TenantSubscription> findByIdAndTenantId(UUID id, UUID tenantId);
}
