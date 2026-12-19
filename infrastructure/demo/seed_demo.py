"""Phase 6 demo seed script: creates tenant, demo admin, site, 10-cam licence, camera (rtsp://mediamtx:8554/cam1), restricted zone, and edge device."""

from __future__ import annotations

import json
import os
from datetime import date, timedelta
import httpx


def seed_demo() -> dict:
    api_base = os.getenv("DEMO_API_BASE_URL", "http://localhost:8081").rstrip("/")
    admin_email = os.getenv("DEMO_ADMIN_EMAIL", "admin@safesphere.local")
    admin_password = os.environ["DEMO_ADMIN_PASSWORD"]
    tenant_slug = os.getenv("DEMO_TENANT_SLUG", "safesphere-demo")

    client = httpx.Client(base_url=api_base, timeout=10.0)

    # 1. Login as bootstrapped demo PLATFORM_ADMIN
    login_res = client.post(
        "/api/v1/auth/login",
        json={"email": admin_email, "password": admin_password, "tenantSlug": tenant_slug},
    )
    login_res.raise_for_status()
    token = login_res.json()["accessToken"]
    headers = {"Authorization": f"Bearer {token}"}

    me = client.get("/api/v1/auth/me", headers=headers).json()
    tenant_id = me["tenantId"]

    # 2. Create demo site
    site = client.post(
        "/api/v1/sites",
        headers=headers,
        json={"name": "Pune Plant (Demo)", "location": "Pune, Maharashtra", "timezone": "Asia/Kolkata"},
    )
    site.raise_for_status()
    site_id = site.json()["id"]

    # 3. Create 10-camera licence
    today = date.today()
    licence = client.post(
        "/api/v1/licences",
        headers=headers,
        json={
            "tenantId": tenant_id,
            "siteId": site_id,
            "maxCameras": 10,
            "modules": ["PPE", "FIRE_SMOKE", "ZONE", "VEHICLE"],
            "startDate": today.isoformat(),
            "expiryDate": (today + timedelta(days=365)).isoformat(),
        },
    )
    licence.raise_for_status()
    licence_id = licence.json()["id"]

    # 4. Create camera pointing at MediaMTX fake stream
    cam = client.post(
        "/api/v1/cameras",
        headers=headers,
        json={
            "siteId": site_id,
            "name": "Demo Gate Cam 1",
            "rtspUrlEncrypted": "rtsp://mediamtx:8554/cam1",
            "zoneName": "Restricted Loading Zone",
        },
    )
    cam.raise_for_status()
    camera_id = cam.json()["id"]

    # 5. Create RESTRICTED_AREA polygon zone
    zone = client.post(
        f"/api/v1/cameras/{camera_id}/zones",
        headers=headers,
        json={
            "name": "Restricted Loading Zone",
            "ruleType": "RESTRICTED_AREA",
            "polygonPoints": [
                {"x": 0.4, "y": 0.2},
                {"x": 0.95, "y": 0.2},
                {"x": 0.95, "y": 0.95},
                {"x": 0.4, "y": 0.95},
            ],
        },
    )
    zone.raise_for_status()

    # 6. Register demo edge device token
    edge = client.post(
        "/api/v1/edge-devices",
        headers=headers,
        json={"siteId": site_id, "name": "Demo Edge Box 01", "version": "0.1.0-demo"},
    )
    edge.raise_for_status()
    edge_data = edge.json()

    return {
        "tenant_id": tenant_id,
        "site_id": site_id,
        "licence_id": licence_id,
        "camera_id": camera_id,
        "zone_id": zone.json()["id"],
        "edge_device_id": edge_data["id"],
        "edge_device_token": edge_data["deviceToken"],
    }


if __name__ == "__main__":
    print(json.dumps(seed_demo(), indent=2))
