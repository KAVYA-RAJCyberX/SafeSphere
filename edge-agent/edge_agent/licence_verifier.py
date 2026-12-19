"""Offline RSA-SHA256 verification of signed licence files using embedded public key."""

from __future__ import annotations

import base64
import json
from dataclasses import dataclass
from datetime import date, timedelta
from typing import List
from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import padding

GRACE_PERIOD_DAYS = 7


@dataclass(frozen=True)
class LocalLicenceResult:
    valid: bool
    status: str
    max_cameras: int
    enabled_modules: List[str]
    in_grace_period: bool
    reason: str


def verify_signed_licence(signed_file: dict, public_key_b64: str, today: date | None = None) -> LocalLicenceResult:
    check_date = today or date.today()
    if signed_file.get("algorithm") != "SHA256withRSA":
        return LocalLicenceResult(False, "INVALID_ALGORITHM", 0, [], False, "Unsupported algorithm")

    try:
        key_bytes = base64.b64decode(public_key_b64)
        public_key = serialization.load_der_public_key(key_bytes)
        payload_bytes = base64.b64decode(signed_file["payloadBase64"])
        signature_bytes = base64.b64decode(signed_file["signatureBase64"])

        public_key.verify(
            signature_bytes,
            payload_bytes,
            padding.PKCS1v15(),
            hashes.SHA256(),
        )
        payload = json.loads(payload_bytes.decode("utf-8"))
    except Exception:
        return LocalLicenceResult(False, "INVALID_SIGNATURE", 0, [], False, "Signature verification failed")

    status = str(payload.get("status", "ACTIVE")).upper()
    if status == "SUSPENDED":
        return LocalLicenceResult(False, "SUSPENDED", 0, [], False, "Licence is suspended")

    start = date.fromisoformat(payload["startDate"])
    expiry = date.fromisoformat(payload["expiryDate"])
    if check_date < start:
        return LocalLicenceResult(False, "NOT_YET_VALID", 0, [], False, "Start date in future")

    grace_end = expiry + timedelta(days=GRACE_PERIOD_DAYS)
    modules = list(payload.get("modules", []))
    max_cameras = int(payload.get("maxCameras", 0))

    if check_date > grace_end:
        return LocalLicenceResult(False, "EXPIRED", 0, [], False, "Expired beyond 7-day grace period")

    if check_date > expiry:
        return LocalLicenceResult(True, "GRACE_PERIOD", max_cameras, modules, True, "Within 7-day grace period")

    return LocalLicenceResult(True, "ACTIVE", max_cameras, modules, False, "Valid")
