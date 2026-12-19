package com.safesphere.cameras;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CameraRepository extends JpaRepository<Camera, UUID> {
    List<Camera> findAllByTenantId(UUID tenantId);

    List<Camera> findAllByTenantIdAndSiteIdAndStatusNot(UUID tenantId, UUID siteId, String excludedStatus);

    Optional<Camera> findByIdAndTenantId(UUID id, UUID tenantId);

    Optional<Camera> findByIdAndTenantIdAndStatusNot(UUID id, UUID tenantId, String excludedStatus);

    long countByTenantIdAndStatusNot(UUID tenantId, String excludedStatus);

    @Query("""
            SELECT c FROM Camera c
            WHERE c.tenantId = :tenantId
              AND c.status <> 'DELETED'
              AND (:search IS NULL OR :search = ''
                OR LOWER(c.name) LIKE LOWER(CONCAT('%', :search, '%'))
                OR LOWER(COALESCE(c.zoneName, '')) LIKE LOWER(CONCAT('%', :search, '%')))
            """)
    Page<Camera> searchByTenantId(
            @Param("tenantId") UUID tenantId,
            @Param("search") String search,
            Pageable pageable
    );
}
