import hashlib
import json
import os
import secrets
import smtplib
import time
import uuid
from email.message import EmailMessage
from contextlib import asynccontextmanager
from datetime import datetime, timezone
from typing import Any, Dict, List, Optional, Set
import httpx
from fastapi import Depends, FastAPI, Header, HTTPException, Query, Request, WebSocket, WebSocketDisconnect
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel, Field

from auth_utils import (
    create_access_token,
    create_refresh_token,
    decode_access_token,
    generate_join_code,
    generate_member_id,
    hash_password,
    verify_password,
)
from db import get_connection, init_database, is_postgres


class ConnectionManager:
    def __init__(self) -> None:
        self.circle_sockets: Dict[str, Set[WebSocket]] = {}

    async def subscribe(self, circle_id: str, ws: WebSocket) -> None:
        self.circle_sockets.setdefault(circle_id, set()).add(ws)

    def disconnect(self, ws: WebSocket) -> None:
        for subs in self.circle_sockets.values():
            subs.discard(ws)

    async def broadcast(self, circle_id: str, payload: dict) -> None:
        dead = []
        for ws in self.circle_sockets.get(circle_id, set()):
            try:
                await ws.send_text(json.dumps(payload))
            except Exception:
                dead.append(ws)
        for ws in dead:
            self.disconnect(ws)


ws_manager = ConnectionManager()


def seed_demo_user() -> None:
    conn = get_connection()
    try:
        existing = conn.execute("SELECT id FROM users WHERE email = ?", ("demo@loca.app",)).fetchone()
        if not existing:
            conn.execute(
                "INSERT INTO users (id, name, email, password_hash, member_id) VALUES (?, ?, ?, ?, ?)",
                (str(uuid.uuid4()), "Demo User", "demo@loca.app", hash_password("Password123!"), "LOC-DEMO-0001"),
            )
            conn.commit()
    finally:
        conn.close()


google_http_client = httpx.AsyncClient(
    timeout=httpx.Timeout(12.0, connect=5.0),
    limits=httpx.Limits(max_keepalive_connections=10, max_connections=20),
)


@asynccontextmanager
async def lifespan(_app: FastAPI):
    init_database()
    seed_demo_user()
    yield
    await google_http_client.aclose()


app = FastAPI(title="Loca Python Backend", version="2.4.0", lifespan=lifespan)

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)


@app.middleware("http")
async def security_headers(request: Request, call_next):
    response = await call_next(request)
    response.headers["X-Content-Type-Options"] = "nosniff"
    response.headers["X-Frame-Options"] = "DENY"
    response.headers["Referrer-Policy"] = "strict-origin-when-cross-origin"
    return response


def get_current_user(authorization: str = Header(default="")) -> dict:
    if not authorization.startswith("Bearer "):
        raise HTTPException(status_code=401, detail="Missing or invalid Authorization header")
    token = authorization.split(" ", 1)[1].strip()
    try:
        payload = decode_access_token(token)
        return payload
    except Exception:
        raise HTTPException(status_code=401, detail="Invalid or expired token")


class RegisterReq(BaseModel):
    name: str = Field(min_length=1)
    email: str = Field(min_length=3)
    password: str = Field(min_length=8)


class LoginReq(BaseModel):
    email: str
    password: str


class ForgotPasswordReq(BaseModel):
    email: str = Field(min_length=3)


class ResetPasswordReq(BaseModel):
    email: str = Field(min_length=3)
    otp: str = Field(min_length=4, max_length=10)
    newPassword: str = Field(min_length=8)


class GoogleAuthReq(BaseModel):
    idToken: str = Field(min_length=10)


class CircleReq(BaseModel):
    name: str = Field(min_length=1)


class LocationReq(BaseModel):
    circleId: str
    latitude: float = Field(ge=-90, le=90)
    longitude: float = Field(ge=-180, le=180)
    speed: float = 0.0
    battery: int = Field(default=100, ge=0, le=100)


class SosReq(BaseModel):
    circleId: str
    latitude: float | None = None
    longitude: float | None = None
    message: str = "Emergency SOS triggered"


class ImpactEventReq(BaseModel):
    id: str | None = None
    circleId: str | None = None
    eventType: str = "POSSIBLE_PHONE_DROP"
    severity: str = "MODERATE"
    confidenceScore: float = 0.75
    latitude: float | None = None
    longitude: float | None = None
    evidenceSummary: str = "Impact detected"


@app.get("/api/health")
@app.get("/health")
def health():
    db_status = "disconnected"
    conn = get_connection()
    try:
        row = conn.execute("SELECT 1 as alive").fetchone()
        if row and row["alive"] == 1:
            db_status = "connected"
    finally:
        conn.close()
    return {
        "success": True,
        "message": "Loca Python backend is running",
        "data": {
            "service": "loca-backend-python",
            "database": db_status,
            "engine": "postgres" if is_postgres() else "sqlite",
        },
    }


@app.post("/api/auth/register", status_code=201)
def register(body: RegisterReq):
    conn = get_connection()
    try:
        existing = conn.execute("SELECT id FROM users WHERE email = ?", (body.email.lower(),)).fetchone()
        if existing:
            raise HTTPException(status_code=409, detail="Email already registered")

        user_id = str(uuid.uuid4())
        member_id = generate_member_id()
        pw_hash = hash_password(body.password)
        conn.execute(
            "INSERT INTO users (id, name, email, password_hash, member_id) VALUES (?, ?, ?, ?, ?)",
            (user_id, body.name.strip(), body.email.lower(), pw_hash, member_id),
        )
        conn.commit()
        return {
            "success": True,
            "data": {
                "user": {"id": user_id, "name": body.name.strip(), "email": body.email.lower(), "memberId": member_id},
                "accessToken": create_access_token(user_id, body.email.lower()),
                "refreshToken": create_refresh_token(user_id),
            },
        }
    finally:
        conn.close()


@app.get("/api/app/version")
def app_version():
    return {
        "success": True,
        "data": {
            "versionName": "2.6.0",
            "versionCode": 17,
            "downloadUrl": "https://github.com/shiva4040/Loca/releases/latest/download/loca.apk",
            "releaseNotes": "v2.6.0: Supabase Postgres persistence support, silent location tracking channel, & background detection survival after app swipe-away.",
        },
    }


@app.post("/api/auth/google")
async def google_auth(body: GoogleAuthReq):
    resp = await google_http_client.get("https://oauth2.googleapis.com/tokeninfo", params={"id_token": body.idToken})
    if resp.status_code != 200:
        raise HTTPException(status_code=401, detail="Invalid Google ID token")

    info = resp.json()
    expected_aud = os.getenv("GOOGLE_WEB_CLIENT_ID", "").strip()
    if expected_aud and info.get("aud") != expected_aud:
        raise HTTPException(status_code=401, detail="Google token audience mismatch")

    email = (info.get("email") or "").strip().lower()
    if not email:
        raise HTTPException(status_code=401, detail="Google account email missing")
    name = (info.get("name") or email.split("@")[0]).strip()

    conn = get_connection()
    try:
        user = conn.execute(
            "SELECT id, name, email, member_id FROM users WHERE email = ?",
            (email,),
        ).fetchone()
        if user:
            user_id, user_name, member_id = user["id"], user["name"], user["member_id"]
        else:
            user_id = str(uuid.uuid4())
            member_id = generate_member_id()
            pw_hash = hash_password(str(uuid.uuid4()))
            conn.execute(
                "INSERT INTO users (id, name, email, password_hash, member_id) VALUES (?, ?, ?, ?, ?)",
                (user_id, name, email, pw_hash, member_id),
            )
            conn.commit()
            user_name = name

        return {
            "success": True,
            "data": {
                "user": {"id": user_id, "name": user_name, "email": email, "memberId": member_id},
                "accessToken": create_access_token(user_id, email),
                "refreshToken": create_refresh_token(user_id),
            },
        }
    finally:
        conn.close()


@app.post("/api/auth/login")
def login(body: LoginReq):
    conn = get_connection()
    try:
        user = conn.execute(
            "SELECT id, name, email, password_hash, member_id FROM users WHERE email = ?",
            (body.email.lower(),),
        ).fetchone()
        if not user or not verify_password(body.password, user["password_hash"]):
            raise HTTPException(status_code=401, detail="Invalid email or password")

        return {
            "success": True,
            "data": {
                "user": {
                    "id": user["id"],
                    "name": user["name"],
                    "email": user["email"],
                    "memberId": user["member_id"],
                },
                "accessToken": create_access_token(user["id"], user["email"]),
                "refreshToken": create_refresh_token(user["id"]),
            },
        }
    finally:
        conn.close()


@app.post("/api/auth/forgot-password")
def forgot_password(body: ForgotPasswordReq):
    email = body.email.strip().lower()
    conn = get_connection()
    try:
        conn.execute(
            """
            CREATE TABLE IF NOT EXISTS password_reset_otps (
                email TEXT PRIMARY KEY,
                otp TEXT NOT NULL,
                expires_at INTEGER NOT NULL
            )
            """
        )
        user = conn.execute("SELECT id FROM users WHERE email = ?", (email,)).fetchone()
        if not user:
            raise HTTPException(status_code=404, detail="No Loca account found with that email")

        otp = f"{secrets.randbelow(900000) + 100000}"
        expires_at = int(time.time()) + 600
        conn.execute(
            "INSERT OR REPLACE INTO password_reset_otps (email, otp, expires_at) VALUES (?, ?, ?)",
            (email, otp, expires_at),
        )
        conn.commit()

        smtp_user = os.getenv("SMTP_USER", "").strip()
        smtp_pass = os.getenv("SMTP_PASS", "").strip()
        smtp_host = os.getenv("SMTP_HOST", "smtp.gmail.com").strip()
        smtp_port = int(os.getenv("SMTP_PORT", "587"))
        email_sent = False
        if smtp_user and smtp_pass:
            try:
                msg = EmailMessage()
                msg["Subject"] = "LOCA Password Reset OTP"
                msg["From"] = smtp_user
                msg["To"] = email
                msg.set_content(f"Your LOCA password reset OTP code is: {otp}\n\nThis code is valid for 10 minutes.")
                with smtplib.SMTP(smtp_host, smtp_port, timeout=10) as server:
                    server.starttls()
                    server.login(smtp_user, smtp_pass)
                    server.send_message(msg)
                email_sent = True
            except Exception:
                email_sent = False

        payload: Dict[str, Any] = {
            "message": "6-digit OTP sent to your email." if email_sent else "6-digit OTP generated for your Loca account.",
            "emailSent": email_sent,
            "expiresInSeconds": 600,
        }
        if not email_sent:
            payload["verificationCode"] = otp
        return {"success": True, "data": payload}
    finally:
        conn.close()


@app.post("/api/auth/reset-password")
def reset_password(body: ResetPasswordReq):
    email = body.email.strip().lower()
    otp = body.otp.strip()
    conn = get_connection()
    try:
        conn.execute(
            """
            CREATE TABLE IF NOT EXISTS password_reset_otps (
                email TEXT PRIMARY KEY,
                otp TEXT NOT NULL,
                expires_at INTEGER NOT NULL
            )
            """
        )
        row = conn.execute(
            "SELECT otp, expires_at FROM password_reset_otps WHERE email = ?",
            (email,),
        ).fetchone()
        if not row or row["otp"] != otp:
            raise HTTPException(status_code=400, detail="Invalid verification code")
        if int(time.time()) > int(row["expires_at"]):
            raise HTTPException(status_code=400, detail="Verification code expired. Request a new one.")

        conn.execute(
            "UPDATE users SET password_hash = ? WHERE email = ?",
            (hash_password(body.newPassword), email),
        )
        conn.execute("DELETE FROM password_reset_otps WHERE email = ?", (email,))
        conn.commit()
        return {"success": True, "data": {"message": "Password reset successfully. You can now log in."}}
    finally:
        conn.close()


@app.post("/api/auth/refresh")
def refresh_token(body: Dict[str, Any]):
    token = (body.get("refreshToken") or "").strip()
    if not token:
        raise HTTPException(status_code=401, detail="Missing refresh token")
    try:
        payload = decode_access_token(token)
        user_id = payload.get("sub")
        conn = get_connection()
        try:
            u = conn.execute("SELECT id, email FROM users WHERE id = ?", (user_id,)).fetchone()
            if not u:
                raise HTTPException(status_code=401, detail="User not found")
            return {
                "success": True,
                "data": {
                    "accessToken": create_access_token(u["id"], u["email"]),
                    "refreshToken": create_refresh_token(u["id"]),
                },
            }
        finally:
            conn.close()
    except HTTPException:
        raise
    except Exception:
        raise HTTPException(status_code=401, detail="Invalid or expired refresh token")


@app.post("/api/auth/logout")
def logout_user():
    return {"success": True, "data": {"message": "Logged out"}}


@app.get("/api/users/me")
def get_me(user: dict = Depends(get_current_user)):
    conn = get_connection()
    try:
        row = conn.execute(
            "SELECT id, name, email, phone, member_id, emergency_contact_name, emergency_contact_phone, speed_unit, speed_threshold_kmh, location_sharing_enabled, driving_alerts_enabled, created_at FROM users WHERE id = ?",
            (user["sub"],),
        ).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail="User not found")
        d = dict(row)
        return {
            "success": True,
            "data": {
                "user": {
                    "id": d["id"],
                    "name": d["name"],
                    "email": d["email"],
                    "phone": d.get("phone"),
                    "memberId": d.get("member_id", ""),
                    "emergencyContactName": d.get("emergency_contact_name"),
                    "emergencyContactPhone": d.get("emergency_contact_phone"),
                    "speedUnit": d.get("speed_unit") or "kmh",
                    "speedThresholdKmh": d.get("speed_threshold_kmh") or 90.0,
                    "locationSharingEnabled": bool(d.get("location_sharing_enabled", 1)),
                    "drivingAlertsEnabled": bool(d.get("driving_alerts_enabled", 1)),
                }
            },
        }
    finally:
        conn.close()


@app.patch("/api/users/me")
def update_me(body: Dict[str, Any], user: dict = Depends(get_current_user)):
    conn = get_connection()
    try:
        fields = []
        values: List[Any] = []
        mapping = {
            "name": "name",
            "phone": "phone",
            "emergencyContactName": "emergency_contact_name",
            "emergencyContactPhone": "emergency_contact_phone",
            "speedUnit": "speed_unit",
            "speedThresholdKmh": "speed_threshold_kmh",
            "locationSharingEnabled": "location_sharing_enabled",
            "drivingAlertsEnabled": "driving_alerts_enabled",
        }
        for key, col in mapping.items():
            if key in body:
                val = body[key]
                if isinstance(val, bool):
                    val = 1 if val else 0
                fields.append(f"{col} = ?")
                values.append(val)
        if fields:
            values.append(user["sub"])
            conn.execute(f"UPDATE users SET {', '.join(fields)}, updated_at = datetime('now') WHERE id = ?", values)
            conn.commit()
        return get_me(user)
    finally:
        conn.close()


def _serialize_circle(conn, circle_row, role: str) -> dict:
    cid = circle_row["id"]
    cnt_row = conn.execute(
        "SELECT COUNT(*) as cnt FROM circle_members WHERE circle_id = ? AND status = 'ACTIVE'",
        (cid,),
    ).fetchone()
    members_count = cnt_row["cnt"] if cnt_row else 1
    invite_code = circle_row["invite_code"] if "invite_code" in circle_row.keys() else ""
    return {
        "id": cid,
        "name": circle_row["name"],
        "ownerId": circle_row["owner_id"],
        "inviteCode": invite_code or "",
        "joinCode": invite_code or "",
        "role": role,
        "membersCount": members_count,
        "onlineCount": members_count,
    }


@app.post("/api/circles", status_code=201)
def create_circle(body: CircleReq, user: dict = Depends(get_current_user)):
    clean_name = body.name.strip()
    if not clean_name:
        raise HTTPException(status_code=400, detail="Circle name cannot be empty")
    conn = get_connection()
    try:
        circle_id = str(uuid.uuid4())
        join_code = generate_join_code(clean_name)
        conn.execute(
            "INSERT INTO circles (id, name, owner_id, invite_code) VALUES (?, ?, ?, ?)",
            (circle_id, clean_name, user["sub"], join_code),
        )
        conn.execute(
            "INSERT INTO circle_members (id, circle_id, user_id, role, status) VALUES (?, ?, ?, 'OWNER', 'ACTIVE')",
            (str(uuid.uuid4()), circle_id, user["sub"]),
        )
        code_hash = hashlib.sha256(join_code.encode("utf-8")).hexdigest()
        conn.execute(
            "INSERT OR IGNORE INTO circle_join_codes (id, circle_id, creator_id, code, code_hash, is_active) VALUES (?, ?, ?, ?, ?, 1)",
            (str(uuid.uuid4()), circle_id, user["sub"], join_code, code_hash),
        )
        conn.commit()
        c_row = conn.execute("SELECT id, name, owner_id, invite_code FROM circles WHERE id = ?", (circle_id,)).fetchone()
        return {"success": True, "data": {"circle": _serialize_circle(conn, c_row, "OWNER")}}
    finally:
        conn.close()


@app.get("/api/circles")
def list_circles(user: dict = Depends(get_current_user)):
    conn = get_connection()
    try:
        rows = conn.execute(
            """
            SELECT c.id, c.name, c.owner_id, c.invite_code, cm.role
            FROM circles c
            JOIN circle_members cm ON cm.circle_id = c.id
            WHERE cm.user_id = ? AND cm.status = 'ACTIVE'
            ORDER BY c.created_at DESC
            """,
            (user["sub"],),
        ).fetchall()
        circles = [_serialize_circle(conn, r, r["role"]) for r in rows]
        return {"success": True, "data": {"circles": circles}}
    finally:
        conn.close()


@app.get("/api/circles/join-requests/my")
def my_join_requests(user: dict = Depends(get_current_user)):
    conn = get_connection()
    try:
        rows = conn.execute(
            """
            SELECT r.id, r.circle_id, r.user_id, r.status, r.created_at, c.name as circle_name
            FROM circle_join_requests r
            JOIN circles c ON c.id = r.circle_id
            WHERE r.user_id = ? AND r.status = 'PENDING'
            ORDER BY r.created_at DESC
            """,
            (user["sub"],),
        ).fetchall()
        reqs = [
            {
                "id": r["id"],
                "circleId": r["circle_id"],
                "userId": r["user_id"],
                "circleName": r["circle_name"],
                "status": r["status"],
                "createdAt": r["created_at"],
            }
            for r in rows
        ]
        return {"success": True, "data": {"requests": reqs}}
    finally:
        conn.close()


@app.post("/api/circles/join")
def join_circle(body: Dict[str, Any], user: dict = Depends(get_current_user)):
    code = (body.get("code") or "").strip().upper()
    if not code:
        raise HTTPException(status_code=400, detail="Join code is required")
    conn = get_connection()
    try:
        circle_row = conn.execute(
            "SELECT id, name, owner_id, invite_code FROM circles WHERE UPPER(invite_code) = ?",
            (code,),
        ).fetchone()
        if not circle_row:
            jc = conn.execute(
                "SELECT circle_id FROM circle_join_codes WHERE UPPER(code) = ? AND is_active = 1",
                (code,),
            ).fetchone()
            if jc:
                circle_row = conn.execute(
                    "SELECT id, name, owner_id, invite_code FROM circles WHERE id = ?",
                    (jc["circle_id"],),
                ).fetchone()
        if not circle_row:
            raise HTTPException(status_code=404, detail="Invalid or expired Circle invite code")

        cid = circle_row["id"]
        existing = conn.execute(
            "SELECT id, role, status FROM circle_members WHERE circle_id = ? AND user_id = ?",
            (cid, user["sub"]),
        ).fetchone()
        if existing and existing["status"] == "ACTIVE":
            return {"success": True, "data": {"circle": _serialize_circle(conn, circle_row, existing["role"])}}

        if existing:
            conn.execute(
                "UPDATE circle_members SET status = 'ACTIVE', joined_at = datetime('now') WHERE id = ?",
                (existing["id"],),
            )
            role = existing["role"]
        else:
            role = "MEMBER"
            conn.execute(
                "INSERT INTO circle_members (id, circle_id, user_id, role, status) VALUES (?, ?, ?, 'MEMBER', 'ACTIVE')",
                (str(uuid.uuid4()), cid, user["sub"]),
            )
        conn.commit()
        return {"success": True, "data": {"circle": _serialize_circle(conn, circle_row, role)}}
    finally:
        conn.close()


@app.get("/api/circles/{circle_id}")
def get_circle(circle_id: str, user: dict = Depends(get_current_user)):
    conn = get_connection()
    try:
        row = conn.execute(
            """
            SELECT c.id, c.name, c.owner_id, c.invite_code, cm.role
            FROM circles c
            JOIN circle_members cm ON cm.circle_id = c.id
            WHERE c.id = ? AND cm.user_id = ? AND cm.status = 'ACTIVE'
            """,
            (circle_id, user["sub"]),
        ).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail="Circle not found")
        return {"success": True, "data": {"circle": _serialize_circle(conn, row, row["role"])}}
    finally:
        conn.close()


@app.patch("/api/circles/{circle_id}")
def update_circle(circle_id: str, body: CircleReq, user: dict = Depends(get_current_user)):
    clean_name = body.name.strip()
    conn = get_connection()
    try:
        member = conn.execute(
            "SELECT role FROM circle_members WHERE circle_id = ? AND user_id = ? AND status = 'ACTIVE'",
            (circle_id, user["sub"]),
        ).fetchone()
        if not member:
            raise HTTPException(status_code=403, detail="Not a member of this circle")
        conn.execute("UPDATE circles SET name = ?, updated_at = datetime('now') WHERE id = ?", (clean_name, circle_id))
        conn.commit()
        c_row = conn.execute("SELECT id, name, owner_id, invite_code FROM circles WHERE id = ?", (circle_id,)).fetchone()
        return {"success": True, "data": {"circle": _serialize_circle(conn, c_row, member["role"])}}
    finally:
        conn.close()


@app.delete("/api/circles/{circle_id}")
def delete_circle(circle_id: str, user: dict = Depends(get_current_user)):
    conn = get_connection()
    try:
        c_row = conn.execute("SELECT owner_id FROM circles WHERE id = ?", (circle_id,)).fetchone()
        if not c_row:
            raise HTTPException(status_code=404, detail="Circle not found")
        if c_row["owner_id"] != user["sub"]:
            raise HTTPException(status_code=403, detail="Only the circle owner can delete it")
        conn.execute("DELETE FROM circles WHERE id = ?", (circle_id,))
        conn.commit()
        return {"success": True, "data": {"deleted": True}}
    finally:
        conn.close()


@app.delete("/api/circles/{circle_id}/members/{member_id}")
def remove_or_leave_circle(circle_id: str, member_id: str, user: dict = Depends(get_current_user)):
    conn = get_connection()
    try:
        requester = conn.execute(
            "SELECT role FROM circle_members WHERE circle_id = ? AND user_id = ? AND status = 'ACTIVE'",
            (circle_id, user["sub"]),
        ).fetchone()
        if not requester:
            raise HTTPException(status_code=403, detail="Not a member of this circle")
        if member_id != user["sub"] and requester["role"] not in ("OWNER", "ADMIN"):
            raise HTTPException(status_code=403, detail="Insufficient permissions")
        status_val = "LEFT" if member_id == user["sub"] else "REMOVED"
        conn.execute(
            "UPDATE circle_members SET status = ? WHERE circle_id = ? AND user_id = ?",
            (status_val, circle_id, member_id),
        )
        conn.commit()
        return {"success": True, "data": {"removed": True}}
    finally:
        conn.close()


@app.get("/api/circles/{circle_id}/join-code")
def get_join_code(circle_id: str, user: dict = Depends(get_current_user)):
    conn = get_connection()
    try:
        jc = conn.execute(
            "SELECT id, circle_id, code, max_uses, uses_count, expires_at, is_active FROM circle_join_codes WHERE circle_id = ? AND is_active = 1 ORDER BY created_at DESC LIMIT 1",
            (circle_id,),
        ).fetchone()
        if not jc:
            c = conn.execute("SELECT id, invite_code FROM circles WHERE id = ?", (circle_id,)).fetchone()
            if not c or not c["invite_code"]:
                return {"success": True, "data": {"joinCode": None}}
            return {
                "success": True,
                "data": {
                    "joinCode": {
                        "id": circle_id,
                        "circleId": circle_id,
                        "code": c["invite_code"],
                        "maxUses": None,
                        "usesCount": 0,
                        "expiresAt": None,
                        "isActive": 1,
                    }
                },
            }
        return {
            "success": True,
            "data": {
                "joinCode": {
                    "id": jc["id"],
                    "circleId": jc["circle_id"],
                    "code": jc["code"],
                    "maxUses": jc["max_uses"],
                    "usesCount": jc["uses_count"],
                    "expiresAt": jc["expires_at"],
                    "isActive": jc["is_active"],
                }
            },
        }
    finally:
        conn.close()


@app.post("/api/circles/{circle_id}/join-code/regenerate")
def regenerate_join_code(circle_id: str, body: Dict[str, Any] = None, user: dict = Depends(get_current_user)):
    conn = get_connection()
    try:
        c = conn.execute("SELECT name FROM circles WHERE id = ?", (circle_id,)).fetchone()
        if not c:
            raise HTTPException(status_code=404, detail="Circle not found")
        new_code = generate_join_code(c["name"])
        code_hash = hashlib.sha256(new_code.encode("utf-8")).hexdigest()
        conn.execute("UPDATE circle_join_codes SET is_active = 0, revoked_at = datetime('now') WHERE circle_id = ?", (circle_id,))
        jc_id = str(uuid.uuid4())
        conn.execute(
            "INSERT INTO circle_join_codes (id, circle_id, creator_id, code, code_hash, is_active) VALUES (?, ?, ?, ?, ?, 1)",
            (jc_id, circle_id, user["sub"], new_code, code_hash),
        )
        conn.execute("UPDATE circles SET invite_code = ? WHERE id = ?", (new_code, circle_id))
        conn.commit()
        return {
            "success": True,
            "data": {
                "joinCode": {
                    "id": jc_id,
                    "circleId": circle_id,
                    "code": new_code,
                    "maxUses": None,
                    "usesCount": 0,
                    "expiresAt": None,
                    "isActive": 1,
                }
            },
        }
    finally:
        conn.close()


@app.post("/api/circles/{circle_id}/join-code/revoke")
def revoke_join_code(circle_id: str, user: dict = Depends(get_current_user)):
    conn = get_connection()
    try:
        conn.execute("UPDATE circle_join_codes SET is_active = 0, revoked_at = datetime('now') WHERE circle_id = ?", (circle_id,))
        conn.execute("UPDATE circles SET invite_code = NULL WHERE id = ?", (circle_id,))
        conn.commit()
        return {"success": True, "data": {"revoked": True}}
    finally:
        conn.close()


@app.get("/api/circles/{circle_id}/join-requests")
def list_join_requests(circle_id: str, user: dict = Depends(get_current_user)):
    conn = get_connection()
    try:
        rows = conn.execute(
            """
            SELECT r.id, r.circle_id, r.user_id, r.status, r.created_at, u.name, u.email, u.member_id
            FROM circle_join_requests r
            JOIN users u ON u.id = r.user_id
            WHERE r.circle_id = ? AND r.status = 'PENDING'
            ORDER BY r.created_at DESC
            """,
            (circle_id,),
        ).fetchall()
        reqs = [
            {
                "id": r["id"],
                "circleId": r["circle_id"],
                "userId": r["user_id"],
                "userName": r["name"],
                "userEmail": r["email"],
                "userMemberId": r["member_id"] or "",
                "status": r["status"],
                "createdAt": r["created_at"],
            }
            for r in rows
        ]
        return {"success": True, "data": {"requests": reqs}}
    finally:
        conn.close()


@app.post("/api/circles/{circle_id}/join-requests/{request_id}/approve")
def approve_join_request(circle_id: str, request_id: str, user: dict = Depends(get_current_user)):
    conn = get_connection()
    try:
        r = conn.execute("SELECT user_id FROM circle_join_requests WHERE id = ? AND circle_id = ?", (request_id, circle_id)).fetchone()
        if not r:
            raise HTTPException(status_code=404, detail="Request not found")
        conn.execute("UPDATE circle_join_requests SET status = 'APPROVED', reviewed_at = datetime('now'), reviewed_by = ? WHERE id = ?", (user["sub"], request_id))
        conn.execute(
            "INSERT OR IGNORE INTO circle_members (id, circle_id, user_id, role, status) VALUES (?, ?, ?, 'MEMBER', 'ACTIVE')",
            (str(uuid.uuid4()), circle_id, r["user_id"]),
        )
        conn.commit()
        return {"success": True, "data": {"approved": True}}
    finally:
        conn.close()


@app.post("/api/circles/{circle_id}/join-requests/{request_id}/reject")
def reject_join_request(circle_id: str, request_id: str, user: dict = Depends(get_current_user)):
    conn = get_connection()
    try:
        conn.execute("UPDATE circle_join_requests SET status = 'REJECTED', reviewed_at = datetime('now'), reviewed_by = ? WHERE id = ? AND circle_id = ?", (user["sub"], request_id, circle_id))
        conn.commit()
        return {"success": True, "data": {"rejected": True}}
    finally:
        conn.close()


@app.get("/api/circles/{circle_id}/locations")
def get_circle_locations(circle_id: str, user: dict = Depends(get_current_user)):
    conn = get_connection()
    try:
        rows = conn.execute(
            """
            SELECT u.id, u.name, u.email, u.member_id, cm.role
            FROM circle_members cm
            JOIN users u ON u.id = cm.user_id
            WHERE cm.circle_id = ? AND cm.status = 'ACTIVE'
            """,
            (circle_id,),
        ).fetchall()
        members = []
        for r in rows:
            loc = conn.execute(
                """
                SELECT latitude, longitude, speed, battery, timestamp
                FROM location_history
                WHERE circle_id = ? AND user_id = ?
                ORDER BY timestamp DESC LIMIT 1
                """,
                (circle_id, r["id"]),
            ).fetchone()
            members.append(
                {
                    "id": r["id"],
                    "userId": r["id"],
                    "name": r["name"],
                    "email": r["email"],
                    "memberId": r["member_id"] or "",
                    "role": r["role"],
                    "latitude": loc["latitude"] if loc else None,
                    "longitude": loc["longitude"] if loc else None,
                    "speed": loc["speed"] if loc else 0.0,
                    "battery": loc["battery"] if loc else 100,
                    "timestamp": loc["timestamp"] if loc else None,
                    "lastUpdated": loc["timestamp"] if loc else None,
                }
            )
        return {"success": True, "data": {"members": members}}
    finally:
        conn.close()


@app.get("/api/places")
def list_places(circleId: Optional[str] = Query(default=None), user: dict = Depends(get_current_user)):
    conn = get_connection()
    try:
        if circleId:
            rows = conn.execute("SELECT * FROM places WHERE circle_id = ? ORDER BY created_at DESC", (circleId,)).fetchall()
        else:
            rows = conn.execute(
                """
                SELECT p.* FROM places p
                JOIN circle_members cm ON cm.circle_id = p.circle_id
                WHERE cm.user_id = ? AND cm.status = 'ACTIVE'
                ORDER BY p.created_at DESC
                """,
                (user["sub"],),
            ).fetchall()
        places = [
            {
                "id": p["id"],
                "circleId": p["circle_id"],
                "name": p["name"],
                "address": p["address"] or "",
                "latitude": p["latitude"],
                "longitude": p["longitude"],
                "radius": p["radius"],
                "type": p["type"],
            }
            for p in rows
        ]
        return {"success": True, "data": {"places": places}}
    finally:
        conn.close()


@app.post("/api/places", status_code=201)
def create_place(body: Dict[str, Any], user: dict = Depends(get_current_user)):
    circle_id = (body.get("circleId") or "").strip()
    name = (body.get("name") or "").strip()
    if not circle_id or not name:
        raise HTTPException(status_code=400, detail="circleId and name are required")
    lat = float(body.get("latitude", 0.0))
    lng = float(body.get("longitude", 0.0))
    radius = float(body.get("radius", 150.0))
    address = (body.get("address") or "").strip()
    ptype = (body.get("type") or "OTHER").upper()
    if ptype not in ("HOME", "WORK", "SCHOOL", "HOSPITAL", "OTHER"):
        ptype = "OTHER"
    place_id = str(uuid.uuid4())
    conn = get_connection()
    try:
        conn.execute(
            "INSERT INTO places (id, circle_id, created_by, name, latitude, longitude, radius, address, type) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
            (place_id, circle_id, user["sub"], name, lat, lng, radius, address, ptype),
        )
        conn.commit()
        return {
            "success": True,
            "data": {
                "place": {
                    "id": place_id,
                    "circleId": circle_id,
                    "name": name,
                    "address": address,
                    "latitude": lat,
                    "longitude": lng,
                    "radius": radius,
                    "type": ptype,
                }
            },
        }
    finally:
        conn.close()


@app.patch("/api/places/{place_id}")
def update_place(place_id: str, body: Dict[str, Any], user: dict = Depends(get_current_user)):
    conn = get_connection()
    try:
        row = conn.execute("SELECT * FROM places WHERE id = ?", (place_id,)).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail="Place not found")
        name = (body.get("name") or row["name"]).strip()
        address = (body.get("address") if "address" in body else row["address"]) or ""
        radius = float(body.get("radius", row["radius"]))
        conn.execute(
            "UPDATE places SET name = ?, address = ?, radius = ?, updated_at = datetime('now') WHERE id = ?",
            (name, address, radius, place_id),
        )
        conn.commit()
        return {
            "success": True,
            "data": {
                "place": {
                    "id": row["id"],
                    "circleId": row["circle_id"],
                    "name": name,
                    "address": address,
                    "latitude": row["latitude"],
                    "longitude": row["longitude"],
                    "radius": radius,
                    "type": row["type"],
                }
            },
        }
    finally:
        conn.close()


@app.delete("/api/places/{place_id}")
def delete_place(place_id: str, user: dict = Depends(get_current_user)):
    conn = get_connection()
    try:
        conn.execute("DELETE FROM places WHERE id = ?", (place_id,))
        conn.commit()
        return {"success": True, "data": {"deleted": True}}
    finally:
        conn.close()


@app.get("/api/circles/{circle_id}/visits")
def get_circle_visits(circle_id: str, placeId: Optional[str] = None, limit: int = 20, user: dict = Depends(get_current_user)):
    return {"success": True, "data": {"visits": []}}


@app.get("/api/circles/{circle_id}/timeline")
def get_circle_timeline(circle_id: str, limit: int = 50, userId: Optional[str] = None, user: dict = Depends(get_current_user)):
    conn = get_connection()
    try:
        if userId:
            rows = conn.execute(
                "SELECT t.*, u.name as user_name FROM timeline_events t LEFT JOIN users u ON u.id = t.user_id WHERE t.circle_id = ? AND t.user_id = ? ORDER BY t.timestamp DESC LIMIT ?",
                (circle_id, userId, limit),
            ).fetchall()
        else:
            rows = conn.execute(
                "SELECT t.*, u.name as user_name FROM timeline_events t LEFT JOIN users u ON u.id = t.user_id WHERE t.circle_id = ? ORDER BY t.timestamp DESC LIMIT ?",
                (circle_id, limit),
            ).fetchall()
        events = [
            {
                "id": r["id"],
                "circleId": r["circle_id"],
                "userId": r["user_id"],
                "userName": r["user_name"] or "Member",
                "eventType": r["event_type"],
                "title": r["title"],
                "description": r["description"],
                "timestamp": r["timestamp"],
                "source": r["source"],
            }
            for r in rows
        ]
        return {"success": True, "data": {"events": events}}
    finally:
        conn.close()


@app.post("/api/circles/{circle_id}/timeline", status_code=201)
def add_timeline_event(circle_id: str, body: Dict[str, Any], user: dict = Depends(get_current_user)):
    ev_id = str(uuid.uuid4())
    now_iso = datetime.now(timezone.utc).isoformat()
    conn = get_connection()
    try:
        conn.execute(
            "INSERT INTO timeline_events (id, circle_id, user_id, event_type, title, description, timestamp, metadata) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
            (
                ev_id,
                circle_id,
                user["sub"],
                body.get("eventType", "NOTE"),
                body.get("title", "Event"),
                body.get("description"),
                now_iso,
                json.dumps(body.get("metadata") or {}),
            ),
        )
        conn.commit()
        return {
            "success": True,
            "data": {
                "id": ev_id,
                "circleId": circle_id,
                "userId": user["sub"],
                "eventType": body.get("eventType", "NOTE"),
                "title": body.get("title", "Event"),
                "description": body.get("description"),
                "timestamp": now_iso,
            },
        }
    finally:
        conn.close()


@app.get("/api/trips")
def list_trips(circleId: Optional[str] = None, userId: Optional[str] = None, user: dict = Depends(get_current_user)):
    return {"success": True, "data": {"trips": []}}


@app.get("/api/trips/active")
def get_active_trip(circleId: Optional[str] = None, userId: Optional[str] = None, user: dict = Depends(get_current_user)):
    return {"success": True, "data": {"trip": None}}


@app.get("/api/trips/weekly-report")
def get_weekly_report(circleId: Optional[str] = None, weekOffset: int = 0, userId: Optional[str] = None, user: dict = Depends(get_current_user)):
    return {
        "success": True,
        "data": {
            "totalTrips": 0,
            "totalDistanceKm": 0.0,
            "avgSpeedKmh": 0.0,
            "topSpeedKmh": 0.0,
            "safetyScore": 98,
            "trends": [],
            "events": {"hardBraking": 0, "rapidAccel": 0, "speeding": 0, "phoneUsage": 0},
        },
    }


@app.get("/api/trips/{trip_id}")
def get_trip(trip_id: str, user: dict = Depends(get_current_user)):
    raise HTTPException(status_code=404, detail="Trip not found")


@app.get("/api/users/{target_user_id}/driving-events")
def get_driving_events(target_user_id: str, circleId: Optional[str] = None, user: dict = Depends(get_current_user)):
    return {"success": True, "data": {"events": []}}


@app.get("/api/circles/{circle_id}/safety-score")
def get_circle_safety_score(circle_id: str, user: dict = Depends(get_current_user)):
    return {"success": True, "data": {"score": 98, "grade": "A", "factors": {}}}


@app.get("/api/users/{target_user_id}/safety-score")
def get_user_safety_score(target_user_id: str, user: dict = Depends(get_current_user)):
    return {"success": True, "data": {"score": 98, "grade": "A", "factors": {}}}


@app.get("/api/notifications")
def list_notifications(user: dict = Depends(get_current_user)):
    conn = get_connection()
    try:
        rows = conn.execute(
            "SELECT * FROM notifications WHERE user_id = ? ORDER BY created_at DESC LIMIT 50",
            (user["sub"],),
        ).fetchall()
        notifs = [
            {
                "id": n["id"],
                "circleId": n["circle_id"],
                "type": n["type"],
                "title": n["title"],
                "body": n["body"],
                "entityType": n["entity_type"],
                "entityId": n["entity_id"],
                "isRead": bool(n["is_read"]),
                "readAt": n["read_at"],
                "createdAt": n["created_at"],
            }
            for n in rows
        ]
        return {"success": True, "data": {"notifications": notifs}}
    finally:
        conn.close()


@app.patch("/api/notifications/read-all")
def mark_all_notifications_read(user: dict = Depends(get_current_user)):
    conn = get_connection()
    try:
        conn.execute("UPDATE notifications SET is_read = 1, read_at = datetime('now') WHERE user_id = ?", (user["sub"],))
        conn.commit()
        return {"success": True, "data": {"updated": True}}
    finally:
        conn.close()


@app.patch("/api/notifications/{notif_id}/read")
def mark_notification_read(notif_id: str, user: dict = Depends(get_current_user)):
    conn = get_connection()
    try:
        conn.execute("UPDATE notifications SET is_read = 1, read_at = datetime('now') WHERE id = ? AND user_id = ?", (notif_id, user["sub"]))
        conn.commit()
        return {"success": True, "data": {"updated": True}}
    finally:
        conn.close()


@app.delete("/api/notifications/{notif_id}")
def delete_notification(notif_id: str, user: dict = Depends(get_current_user)):
    conn = get_connection()
    try:
        conn.execute("DELETE FROM notifications WHERE id = ? AND user_id = ?", (notif_id, user["sub"]))
        conn.commit()
        return {"success": True, "data": {"deleted": True}}
    finally:
        conn.close()


@app.post("/api/sync")
def sync_offline_queue(body: Dict[str, Any] = None, user: dict = Depends(get_current_user)):
    return {"success": True, "data": {"synced": True}}


@app.post("/api/v1/locations/update")
async def update_location(body: LocationReq, user: dict = Depends(get_current_user)):
    conn = get_connection()
    try:
        member = conn.execute(
            "SELECT id FROM circle_members WHERE circle_id = ? AND user_id = ? AND status = 'ACTIVE'",
            (body.circleId, user["sub"]),
        ).fetchone()
        if not member:
            raise HTTPException(status_code=403, detail="Not an active member of this circle")

        loc_id = str(uuid.uuid4())
        now_iso = datetime.now(timezone.utc).isoformat()
        conn.execute(
            """
            INSERT INTO location_history (id, user_id, circle_id, latitude, longitude, timestamp, speed, battery)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """,
            (loc_id, user["sub"], body.circleId, body.latitude, body.longitude, now_iso, body.speed, body.battery),
        )
        conn.commit()
    finally:
        conn.close()

    await ws_manager.broadcast(
        body.circleId,
        {
            "type": "LOCATION_UPDATE",
            "userId": user["sub"],
            "circleId": body.circleId,
            "latitude": body.latitude,
            "longitude": body.longitude,
            "speed": body.speed,
            "battery": body.battery,
        },
    )
    return {"success": True, "data": {"id": loc_id}}


@app.post("/api/v1/emergency/sos", status_code=201)
@app.post("/api/emergency/sos", status_code=201)
async def trigger_sos(body: SosReq, user: dict = Depends(get_current_user)):
    conn = get_connection()
    try:
        member = conn.execute(
            "SELECT id FROM circle_members WHERE circle_id = ? AND user_id = ? AND status = 'ACTIVE'",
            (body.circleId, user["sub"]),
        ).fetchone()
        if not member:
            raise HTTPException(status_code=403, detail="Not an active member of this circle")

        sos_id = str(uuid.uuid4())
        now_iso = datetime.now(timezone.utc).isoformat()
        conn.execute(
            """
            INSERT INTO emergency_events (id, user_id, circle_id, type, status, latitude, longitude, triggered_at, metadata)
            VALUES (?, ?, ?, 'MANUAL_SOS', 'ACTIVE', ?, ?, ?, ?)
            """,
            (sos_id, user["sub"], body.circleId, body.latitude, body.longitude, now_iso, json.dumps({"message": body.message})),
        )
        conn.commit()
    finally:
        conn.close()

    await ws_manager.broadcast(
        body.circleId,
        {
            "type": "EMERGENCY_ALERT",
            "id": sos_id,
            "userId": user["sub"],
            "circleId": body.circleId,
            "status": "ACTIVE",
            "message": body.message,
        },
    )
    return {"success": True, "data": {"id": sos_id, "status": "ACTIVE", "emergency": {"id": sos_id, "status": "ACTIVE"}}}


@app.post("/api/accidents/{event_id}/cancel")
async def cancel_accident(event_id: str, body: Dict[str, Any] = None, user: dict = Depends(get_current_user)):
    conn = get_connection()
    try:
        conn.execute("UPDATE emergency_events SET status = 'CANCELLED' WHERE id = ?", (event_id,))
        conn.commit()
    finally:
        conn.close()
    return {"success": True, "data": {"id": event_id, "status": "CANCELLED"}}


@app.post("/api/emergency/{event_id}/acknowledge")
async def acknowledge_emergency(event_id: str, user: dict = Depends(get_current_user)):
    conn = get_connection()
    try:
        conn.execute("UPDATE emergency_events SET status = 'ACKNOWLEDGED' WHERE id = ?", (event_id,))
        conn.commit()
    finally:
        conn.close()
    return {"success": True, "data": {"id": event_id, "status": "ACKNOWLEDGED"}}


@app.post("/api/emergency/{event_id}/resolve")
async def resolve_emergency(event_id: str, user: dict = Depends(get_current_user)):
    conn = get_connection()
    try:
        conn.execute("UPDATE emergency_events SET status = 'RESOLVED' WHERE id = ?", (event_id,))
        conn.commit()
    finally:
        conn.close()
    return {"success": True, "data": {"id": event_id, "status": "RESOLVED"}}


@app.post("/api/v1/impact/events", status_code=201)
@app.post("/api/impact/events", status_code=201)
async def record_impact_event(body: ImpactEventReq, user: dict = Depends(get_current_user)):
    event_id = body.id or str(uuid.uuid4())
    circle_id = body.circleId
    if circle_id:
        conn = get_connection()
        try:
            member = conn.execute(
                "SELECT id FROM circle_members WHERE circle_id = ? AND user_id = ? AND status = 'ACTIVE'",
                (circle_id, user["sub"]),
            ).fetchone()
            if not member:
                raise HTTPException(status_code=403, detail="Not an active member of this circle")
        finally:
            conn.close()

        await ws_manager.broadcast(
            circle_id,
            {
                "type": "IMPACT_ALERT",
                "id": event_id,
                "userId": user["sub"],
                "circleId": circle_id,
                "eventType": body.eventType,
                "severity": body.severity,
                "confidenceScore": body.confidenceScore,
                "latitude": body.latitude,
                "longitude": body.longitude,
                "message": body.evidenceSummary,
            },
        )
    return {"success": True, "data": {"id": event_id, "broadcasted": bool(circle_id)}}


@app.websocket("/ws")
async def websocket_endpoint(ws: WebSocket):
    await ws.accept()
    try:
        while True:
            raw = await ws.receive_text()
            msg = json.loads(raw)
            if msg.get("type") == "SUBSCRIBE_CIRCLE" and msg.get("circleId"):
                token = msg.get("token") or ""
                try:
                    user = decode_access_token(token)
                except Exception:
                    await ws.send_text(json.dumps({"type": "ERROR", "code": "UNAUTHORIZED"}))
                    continue

                conn = get_connection()
                try:
                    member = conn.execute(
                        "SELECT id FROM circle_members WHERE circle_id = ? AND user_id = ? AND status = 'ACTIVE'",
                        (msg["circleId"], user["sub"]),
                    ).fetchone()
                finally:
                    conn.close()

                if not member:
                    await ws.send_text(json.dumps({"type": "ERROR", "code": "FORBIDDEN"}))
                    continue

                await ws_manager.subscribe(msg["circleId"], ws)
                await ws.send_text(json.dumps({"type": "SUBSCRIBED", "circleId": msg["circleId"]}))
    except WebSocketDisconnect:
        ws_manager.disconnect(ws)
