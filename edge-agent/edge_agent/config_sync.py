"""Outbound-only camera & zone configuration pull from SafeSphere cloud API."""

from __future__ import annotations

from typing import List
import httpx


class ConfigSyncClient:
    def __init__(self, api_base_url: str, bearer_token: str, http_client: httpx.Client | None = None) -> None:
        self.api_base_url = api_base_url.rstrip("/")
        self.bearer_token = bearer_token
        self._client = http_client or httpx.Client(timeout=10.0)

    def pull_cameras_and_zones(self) -> List[dict]:
        headers = {"Authorization": f"Bearer {self.bearer_token}"}
        cams_res = self._client.get(f"{self.api_base_url}/api/v1/cameras", headers=headers)
        cams_res.raise_for_status()
        cameras = cams_res.json()
        result: List[dict] = []
        for cam in cameras:
            zones_res = self._client.get(
                f"{self.api_base_url}/api/v1/cameras/{cam['id']}/zones",
                headers=headers,
            )
            zones_res.raise_for_status()
            result.append({**cam, "zones": zones_res.json()})
        return result
