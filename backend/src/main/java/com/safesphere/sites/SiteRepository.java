package com.safesphere.sites;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SiteRepository extends JpaRepository<Site, UUID> {
    List<Site> findAllByTenantId(UUID tenantId);

    Optional<Site> findByIdAndTenantId(UUID id, UUID tenantId);

    @Query("""
            SELECT s FROM Site s
            WHERE s.tenantId = :tenantId
              AND s.status <> 'DELETED'
              AND (:search IS NULL OR :search = ''
                OR LOWER(s.name) LIKE LOWER(CONCAT('%', :search, '%'))
                OR LOWER(COALESCE(s.location, '')) LIKE LOWER(CONCAT('%', :search, '%')))
            """)
    Page<Site> searchByTenantId(
            @Param("tenantId") UUID tenantId,
            @Param("search") String search,
            Pageable pageable
    );
}
