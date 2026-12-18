package com.safesphere.licensing;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LicenceRepository extends JpaRepository<Licence, UUID> {

    @Query("""
            SELECT COALESCE(SUM(l.maxCameras), 0)
            FROM Licence l
            WHERE l.tenantId = :tenantId
              AND l.status = 'ACTIVE'
              AND l.startDate <= :today
              AND l.expiryDate >= :today
            """)
    int sumActiveMaxCameras(@Param("tenantId") UUID tenantId, @Param("today") LocalDate today);

    Optional<Licence> findByIdAndTenantId(UUID id, UUID tenantId);

    Optional<Licence> findFirstByTenantIdAndSiteIdAndStatusOrderByExpiryDateDesc(
            UUID tenantId,
            UUID siteId,
            String status
    );

    @Query("""
            SELECT l FROM Licence l
            WHERE l.status = 'ACTIVE'
              AND l.expiringSoonFlaggedAt IS NULL
              AND l.expiryDate >= :today
              AND l.expiryDate <= :thresholdDate
            """)
    List<Licence> findUnflaggedExpiringBetween(
            @Param("today") LocalDate today,
            @Param("thresholdDate") LocalDate thresholdDate
    );
}
