import json
import os
import secrets
import time
import uuid
from contextlib import asynccontextmanager
from datetime import datetime, timezone
from typing import Dict, Set
import httpx
from fastapi import Depends, FastAPI, Header, HTTPException, Request, WebSocket, WebSocketDisconnect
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
from db import get_connection, init_database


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


@asynccontextmanager
async def lifespan(_app: FastAPI):
    init_database()
    seed_demo_user()
    yield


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
        "data": {"service": "loca-backend-python", "database": db_status},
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
            "versionName": "2.5.2",
            "versionCode": 9,
            "downloadUrl": "https://github.com/shiva4040/Loca/releases/latest/download/loca.apk",
            "releaseNotes": "v2.5.2: Permanent keystore signing for seamless Google Sign-In & in-app updates, plus Forgot Password & Google Account Recovery.",
        },
    }


@app.post("/api/auth/google")
async def google_auth(body: GoogleAuthReq):
    async with httpx.AsyncClient(timeout=8.0) as client:
        resp = await client.get("https://oauth2.googleapis.com/tokeninfo", params={"id_token": body.idToken})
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
        return {
            "success": True,
            "data": {
                "message": "6-digit verification code generated for your Loca account.",
                "verificationCode": otp,
                "expiresInSeconds": 600,
            },
        }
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


@app.get("/api/users/me")
def get_me(user: dict = Depends(get_current_user)):
    conn = get_connection()
    try:
        row = conn.execute(
            "SELECT id, name, email, member_id, created_at FROM users WHERE id = ?",
            (user["sub"],),
        ).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail="User not found")
        return {"success": True, "data": dict(row)}
    finally:
        conn.close()


@app.post("/api/circles", status_code=201)
def create_circle(body: CircleReq, user: dict = Depends(get_current_user)):
    conn = get_connection()
    try:
        circle_id = str(uuid.uuid4())
        join_code = generate_join_code(body.name)
        conn.execute(
            "INSERT INTO circles (id, name, owner_id, invite_code) VALUES (?, ?, ?, ?)",
            (circle_id, body.name.strip(), user["sub"], join_code),
        )
        conn.execute(
            "INSERT INTO circle_members (id, circle_id, user_id, role, status) VALUES (?, ?, ?, 'OWNER', 'ACTIVE')",
            (str(uuid.uuid4()), circle_id, user["sub"]),
        )
        conn.commit()
        return {
            "success": True,
            "data": {"id": circle_id, "name": body.name.strip(), "joinCode": join_code, "role": "OWNER"},
        }
    finally:
        conn.close()


@app.get("/api/circles")
def list_circles(user: dict = Depends(get_current_user)):
    conn = get_connection()
    try:
        rows = conn.execute(
            """
            SELECT c.id, c.name, c.invite_code as join_code, cm.role
            FROM circles c
            JOIN circle_members cm ON cm.circle_id = c.id
            WHERE cm.user_id = ? AND cm.status = 'ACTIVE'
            """,
            (user["sub"],),
        ).fetchall()
        return {"success": True, "data": [dict(r) for r in rows]}
    finally:
        conn.close()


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
    return {"success": True, "data": {"id": sos_id, "status": "ACTIVE"}}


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
