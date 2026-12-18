package com.safesphere.cameras;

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

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "edge_devices")
@Getter
@Setter
@NoArgsConstructor
public class EdgeDevice extends TenantEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "site_id", nullable = false)
    private UUID siteId;

    @Column(nullable = false)
    private String name;

    @Column(name = "token_hash", unique = true, length = 64)
    private String tokenHash;

    @Column(name = "last_heartbeat")
    private Instant lastHeartbeat;

    @Column(length = 64)
    private String version;

    @Column(nullable = false, length = 50)
    private String status = "OFFLINE";
}
