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

import java.util.UUID;

@Entity
@Table(name = "cameras")
@Getter
@Setter
@NoArgsConstructor
public class Camera extends TenantEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "site_id", nullable = false)
    private UUID siteId;

    @Column(name = "edge_device_id")
    private UUID edgeDeviceId;

    @Column(nullable = false)
    private String name;

    @Column(name = "rtsp_url_encrypted", nullable = false)
    private String rtspUrlEncrypted;

    @Column(name = "zone_name")
    private String zoneName;

    @Column(nullable = false, length = 50)
    private String status = "ACTIVE";
}
