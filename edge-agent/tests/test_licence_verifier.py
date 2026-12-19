import base64
import json
from datetime import date, timedelta
from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import padding, rsa
from edge_agent.licence_verifier import verify_signed_licence


def _sign(payload: dict, private_key) -> dict:
    raw = json.dumps(payload).encode("utf-8")
    sig = private_key.sign(raw, padding.PKCS1v15(), hashes.SHA256())
    return {
        "payloadBase64": base64.b64encode(raw).decode("ascii"),
        "signatureBase64": base64.b64encode(sig).decode("ascii"),
        "algorithm": "SHA256withRSA",
    }


def test_licence_verifier_valid_grace_expired_and_tampered() -> None:
    priv = rsa.generate_private_key(public_exponent=65537, key_size=2048)
    pub_der = priv.public_key().public_bytes(
        encoding=serialization.Encoding.DER,
        format=serialization.PublicFormat.SubjectPublicKeyInfo,
    )
    pub_b64 = base64.b64encode(pub_der).decode("ascii")
    today = date.today()

    signed = _sign(
        {
            "maxCameras": 10,
            "modules": ["PPE", "ZONE"],
            "startDate": (today - timedelta(days=30)).isoformat(),
            "expiryDate": (today - timedelta(days=2)).isoformat(),
            "status": "ACTIVE",
        },
        priv,
    )

    # Active before expiry
    assert verify_signed_licence(signed, pub_b64, today=today - timedelta(days=5)).status == "ACTIVE"
    # Grace period at +2 days
    grace = verify_signed_licence(signed, pub_b64, today=today)
    assert grace.valid is True
    assert grace.in_grace_period is True
    assert grace.enabled_modules == ["PPE", "ZONE"]
    # Expired beyond 7-day grace
    expired = verify_signed_licence(signed, pub_b64, today=today + timedelta(days=6))
    assert expired.valid is False
    assert expired.enabled_modules == []
    # Tampered payload rejected
    tampered_json = json.dumps({"maxCameras": 999, "modules": ["PPE"]}).encode("utf-8")
    tampered = {**signed, "payloadBase64": base64.b64encode(tampered_json).decode("ascii")}
    assert verify_signed_licence(tampered, pub_b64, today=today).valid is False
