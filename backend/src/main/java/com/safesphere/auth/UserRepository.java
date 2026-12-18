package com.safesphere.auth;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {
    Optional<User> findByTenantIdAndEmailIgnoreCase(UUID tenantId, String email);

    List<User> findAllByEmailIgnoreCase(String email);

    List<User> findAllByTenantIdAndRole(UUID tenantId, Role role);

    Optional<User> findByIdAndTenantId(UUID id, UUID tenantId);
}
