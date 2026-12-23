#!/usr/bin/env python3
"""Issue KioskKnight offline license keys.

Token format (verified by app/src/main/java/com/kiosknight/app/license/LicenseManager.kt):
    KN1.<base64url(payload JSON)>.<base64url(ECDSA P-256 SHA-256 DER signature)>

The private key is NOT part of this repository. Keep it in a safe place (password manager,
offline machine, or your future checkout backend) and never ship it in the app.

Requires: python3, cryptography (pip install cryptography)

Examples:
    python3 tools/issue_license.py --private-key /secure/license-signing-key.pem \
        --max-devices 5
    python3 tools/issue_license.py --private-key /secure/license-signing-key.pem \
        --id KN-2026-0001 --android-id 0123456789abcdef --days 365
"""

import argparse
import base64
import json
import secrets
import time
from pathlib import Path

from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import ec


def b64url(data: bytes) -> str:
    return base64.urlsafe_b64encode(data).rstrip(b"=").decode("ascii")


def main() -> None:
    parser = argparse.ArgumentParser(description="Issue a KioskKnight license key (KN1 token)")
    parser.add_argument(
        "--private-key",
        default="license-signing-key.pem",
        help="Path to the ECDSA P-256 private key PEM (PKCS#8 or SEC1)",
    )
    parser.add_argument("--id", default=f"KN-{secrets.token_hex(4).upper()}", help="License ID shown in the app")
    parser.add_argument("--plan", default="multi-device", help="Plan name shown in the app")
    parser.add_argument("--max-devices", type=int, default=2, help="Maximum tablets unlocked by this key")
    parser.add_argument("--android-id", default=None, help="Bind the key to one tablet's Android ID (optional)")
    parser.add_argument("--days", type=int, default=None, help="Expire after N days (omit for never)")
    args = parser.parse_args()

    if args.max_devices < 1:
        parser.error("--max-devices must be at least 1")
    if args.days is not None and args.days < 1:
        parser.error("--days must be at least 1")

    key_path = Path(args.private_key).expanduser()
    private_key = serialization.load_pem_private_key(key_path.read_bytes(), password=None)
    if not isinstance(private_key, ec.EllipticCurvePrivateKey) or not isinstance(
        private_key.curve, ec.SECP256R1
    ):
        parser.error("A P-256 (secp256r1 / prime256v1) ECDSA private key is required")

    now = int(time.time())
    payload = {
        "v": 1,
        "id": args.id,
        "plan": args.plan,
        "maxDevices": args.max_devices,
        "issuedAt": now,
    }
    if args.android_id:
        payload["androidId"] = args.android_id.strip()
    if args.days:
        payload["expiresAt"] = now + args.days * 24 * 60 * 60

    payload_b64 = b64url(json.dumps(payload, separators=(",", ":"), sort_keys=True).encode("utf-8"))
    signed = f"KN1.{payload_b64}".encode("ascii")
    signature = private_key.sign(signed, ec.ECDSA(hashes.SHA256()))
    token = f"KN1.{payload_b64}.{b64url(signature)}"
    print(token)


if __name__ == "__main__":
    main()
