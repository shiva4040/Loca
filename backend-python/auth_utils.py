import hashlib
import hmac
import os
import secrets
from datetime import datetime, timedelta, timezone
import jwt

ACCESS_SECRET = os.getenv("JWT_ACCESS_SECRET", "loca_dev_access_secret_change_in_prod_32chars")
REFRESH_SECRET = os.getenv("JWT_REFRESH_SECRET", "loca_dev_refresh_secret_change_in_prod_32chars")
ALGORITHM = "HS256"

if os.getenv("ENV") == "production" and (
    "change_in_prod" in ACCESS_SECRET or "change_in_prod" in REFRESH_SECRET
):
    raise RuntimeError("Production JWT_ACCESS_SECRET and JWT_REFRESH_SECRET must be set")

ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"


def hash_password(password: str) -> str:
    salt = secrets.token_hex(16)
    dk = hashlib.scrypt(password.encode("utf-8"), salt=salt.encode("utf-8"), n=16384, r=8, p=1)
    return f"{salt}:{dk.hex()}"


def verify_password(password: str, stored_hash: str) -> bool:
    try:
        salt, expected_hex = stored_hash.split(":", 1)
        dk = hashlib.scrypt(password.encode("utf-8"), salt=salt.encode("utf-8"), n=16384, r=8, p=1)
        return hmac.compare_digest(dk.hex(), expected_hex)
    except Exception:
        return False


def generate_member_id() -> str:
    part1 = "".join(secrets.choice(ALPHABET) for _ in range(4))
    part2 = "".join(secrets.choice(ALPHABET) for _ in range(4))
    return f"LOC-{part1}-{part2}"


def generate_join_code(prefix: str = "LOC") -> str:
    clean = "".join(c for c in prefix.upper() if c.isalnum())[:3].ljust(3, "X")
    part1 = "".join(secrets.choice(ALPHABET) for _ in range(4))
    part2 = "".join(secrets.choice(ALPHABET) for _ in range(4))
    return f"{clean}-{part1}-{part2}"


def create_access_token(user_id: str, email: str) -> str:
    now = datetime.now(timezone.utc)
    payload = {
        "sub": user_id,
        "email": email,
        "type": "access",
        "iat": now,
        "exp": now + timedelta(minutes=15),
    }
    return jwt.encode(payload, ACCESS_SECRET, algorithm=ALGORITHM)


def create_refresh_token(user_id: str) -> str:
    now = datetime.now(timezone.utc)
    payload = {
        "sub": user_id,
        "jti": secrets.token_hex(16),
        "type": "refresh",
        "iat": now,
        "exp": now + timedelta(days=30),
    }
    return jwt.encode(payload, REFRESH_SECRET, algorithm=ALGORITHM)


def decode_access_token(token: str) -> dict:
    payload = jwt.decode(token, ACCESS_SECRET, algorithms=[ALGORITHM])
    if payload.get("type") != "access":
        raise jwt.InvalidTokenError("Invalid token type")
    return payload
