package com.safesphere.common.tenant;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.FilterDef;
import org.hibernate.annotations.ParamDef;

import java.time.Instant;
import java.util.UUID;

/**
 * Base class for all tenant-scoped database entities.
 * Automatically applies Hibernate tenant filtering when enabled via {@link TenantFilterAspect}.
 */
@Getter
@Setter
@MappedSuperclass
@FilterDef(name = TenantEntity.TENANT_FILTER, parameters = @ParamDef(name = "tenantId", type = UUID.class))
@Filter(name = TenantEntity.TENANT_FILTER, condition = "tenant_id = :tenantId")
public abstract class TenantEntity {

    public static final String TENANT_FILTER = "tenantFilter";

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        if (this.tenantId == null) {
            this.tenantId = TenantContext.requireTenantId();
        }
        if (this.createdAt == null) {
            this.createdAt = now;
        }
        if (this.updatedAt == null) {
            this.updatedAt = now;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }
}
