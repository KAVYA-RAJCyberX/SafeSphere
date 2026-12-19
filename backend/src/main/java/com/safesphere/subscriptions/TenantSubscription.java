package com.safesphere.subscriptions;

import com.safesphere.common.tenant.TenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "tenant_subscriptions")
@Getter
@Setter
@NoArgsConstructor
public class TenantSubscription extends TenantEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "plan_id")
    private UUID planId;

    @Column(name = "installation_id", length = 120)
    private String installationId;

    @Column(nullable = false, length = 40)
    private String state = SubscriptionState.ACTIVE.name();

    @Column(name = "max_cameras", nullable = false)
    private int maxCameras;

    @Column(name = "max_sites", nullable = false)
    private int maxSites;

    @Column(name = "max_users", nullable = false)
    private int maxUsers;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "enabled_modules", columnDefinition = "jsonb", nullable = false)
    private List<String> enabledModules = List.of();

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "expiry_date", nullable = false)
    private LocalDate expiryDate;

    @Column(name = "grace_period_days", nullable = false)
    private int gracePeriodDays = 7;

    @Column(name = "last_state_reason", columnDefinition = "TEXT")
    private String lastStateReason;
}
