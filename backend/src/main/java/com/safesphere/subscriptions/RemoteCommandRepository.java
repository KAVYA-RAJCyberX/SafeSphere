package com.safesphere.subscriptions;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RemoteCommandRepository extends JpaRepository<RemoteCommand, UUID> {
    List<RemoteCommand> findBySubscriptionIdOrderByCreatedAtDesc(UUID subscriptionId);
    List<RemoteCommand> findBySubscriptionIdAndTenantIdOrderByCreatedAtDesc(UUID subscriptionId, UUID tenantId);
    Optional<RemoteCommand> findByIdAndTenantId(UUID id, UUID tenantId);
    boolean existsByNonce(String nonce);
}
