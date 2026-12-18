import os
import tempfile
from fastapi.testclient import TestClient

os.environ["DATABASE_PATH"] = os.path.join(tempfile.gettempdir(), "loca_python_test.db")
if os.path.exists(os.environ["DATABASE_PATH"]):
    os.remove(os.environ["DATABASE_PATH"])

from main import app  # noqa: E402


def test_full_python_sql_and_security_flow():
    with TestClient(app) as client:
        # 1. Health check & security headers
        res = client.get("/api/health")
        assert res.status_code == 200
        assert res.json()["data"]["database"] == "connected"
        assert res.headers.get("x-content-type-options") == "nosniff"
        assert res.headers.get("x-frame-options") == "DENY"

        # 2. Unauthenticated access blocked
        assert client.get("/api/users/me").status_code == 401

        # 3. Register User A & User B
        reg_a = client.post(
            "/api/auth/register",
            json={"name": "Shiva", "email": "shiva@loca.app", "password": "Password123!"},
        )
        assert reg_a.status_code == 201
        token_a = reg_a.json()["data"]["accessToken"]
        headers_a = {"Authorization": f"Bearer {token_a}"}

        reg_b = client.post(
            "/api/auth/register",
            json={"name": "Outsider", "email": "outsider@loca.app", "password": "Password123!"},
        )
        assert reg_b.status_code == 201
        token_b = reg_b.json()["data"]["accessToken"]
        headers_b = {"Authorization": f"Bearer {token_b}"}

        # 4. Profile & Update
        me = client.get("/api/users/me", headers=headers_a)
        assert me.status_code == 200
        assert me.json()["data"]["user"]["memberId"].startswith("LOC-")
        me_patch = client.patch("/api/users/me", json={"phone": "+919999999999"}, headers=headers_a)
        assert me_patch.status_code == 200
        assert me_patch.json()["data"]["user"]["phone"] == "+919999999999"

        # 5. Create Circle & List Circles
        circle = client.post("/api/circles", json={"name": "Alpha Family"}, headers=headers_a)
        assert circle.status_code == 201
        circle_obj = circle.json()["data"]["circle"]
        circle_id = circle_obj["id"]
        join_code = circle_obj["inviteCode"]
        assert len(join_code) >= 4

        listed = client.get("/api/circles", headers=headers_a)
        assert listed.status_code == 200
        assert len(listed.json()["data"]["circles"]) == 1

        # 5b. Places & Notifications
        place = client.post(
            "/api/places",
            json={"circleId": circle_id, "name": "Home", "latitude": 28.6139, "longitude": 77.2090, "radius": 150},
            headers=headers_a,
        )
        assert place.status_code == 201
        assert place.json()["data"]["place"]["name"] == "Home"
        assert client.get(f"/api/places?circleId={circle_id}", headers=headers_a).status_code == 200
        assert client.get("/api/notifications", headers=headers_a).status_code == 200
        assert client.get(f"/api/circles/{circle_id}/locations", headers=headers_a).status_code == 200

        # 6. Cross-circle isolation: Outsider blocked (403)
        blocked_loc = client.post(
            "/api/v1/locations/update",
            json={"circleId": circle_id, "latitude": 28.6139, "longitude": 77.2090},
            headers=headers_b,
        )
        assert blocked_loc.status_code == 403

        # 7. Authorized Location Update & Emergency SOS
        loc = client.post(
            "/api/v1/locations/update",
            json={"circleId": circle_id, "latitude": 28.6139, "longitude": 77.2090, "speed": 42.5, "battery": 91},
            headers=headers_a,
        )
        assert loc.status_code == 200

        sos = client.post(
            "/api/v1/emergency/sos",
            json={"circleId": circle_id, "latitude": 28.6139, "longitude": 77.2090, "message": "Test SOS"},
            headers=headers_a,
        )
        assert sos.status_code == 201
        assert sos.json()["data"]["status"] == "ACTIVE"

        # 8. WebSocket auth & circle isolation
        with client.websocket_connect("/ws") as ws:
            # Missing token -> UNAUTHORIZED
            ws.send_json({"type": "SUBSCRIBE_CIRCLE", "circleId": circle_id})
            assert ws.receive_json()["code"] == "UNAUTHORIZED"

            # Non-member token -> FORBIDDEN
            ws.send_json({"type": "SUBSCRIBE_CIRCLE", "circleId": circle_id, "token": token_b})
            assert ws.receive_json()["code"] == "FORBIDDEN"

            # Valid member token -> SUBSCRIBED
            ws.send_json({"type": "SUBSCRIBE_CIRCLE", "circleId": circle_id, "token": token_a})
            reply = ws.receive_json()
            assert reply["type"] == "SUBSCRIBED"
            assert reply["circleId"] == circle_id
