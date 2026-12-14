import os
import tempfile
from fastapi.testclient import TestClient

os.environ["DATABASE_PATH"] = os.path.join(tempfile.gettempdir(), "loca_python_test.db")
if os.path.exists(os.environ["DATABASE_PATH"]):
    os.remove(os.environ["DATABASE_PATH"])

from main import app  # noqa: E402


def test_full_python_sql_flow():
    with TestClient(app) as client:
        # 1. Health check
        res = client.get("/api/health")
        assert res.status_code == 200
        assert res.json()["data"]["database"] == "connected"

        # 2. Register & Login
        reg = client.post(
            "/api/auth/register",
            json={"name": "Shiva", "email": "shiva@loca.app", "password": "Password123!"},
        )
        assert reg.status_code == 201
        token = reg.json()["data"]["accessToken"]
        headers = {"Authorization": f"Bearer {token}"}

        # 3. Profile
        me = client.get("/api/users/me", headers=headers)
        assert me.status_code == 200
        assert me.json()["data"]["member_id"].startswith("LOC-")

        # 4. Create Circle
        circle = client.post("/api/circles", json={"name": "Alpha Family"}, headers=headers)
        assert circle.status_code == 201
        circle_id = circle.json()["data"]["id"]

        # 5. Location Update
        loc = client.post(
            "/api/v1/locations/update",
            json={"circleId": circle_id, "latitude": 28.6139, "longitude": 77.2090, "speed": 42.5, "battery": 91},
            headers=headers,
        )
        assert loc.status_code == 200

        # 6. Emergency SOS
        sos = client.post(
            "/api/v1/emergency/sos",
            json={"circleId": circle_id, "latitude": 28.6139, "longitude": 77.2090, "message": "Test SOS"},
            headers=headers,
        )
        assert sos.status_code == 201
        assert sos.json()["data"]["status"] == "ACTIVE"

        # 7. WebSocket subscribe
        with client.websocket_connect("/ws") as ws:
            ws.send_json({"type": "SUBSCRIBE_CIRCLE", "circleId": circle_id})
            reply = ws.receive_json()
            assert reply["type"] == "SUBSCRIBED"
            assert reply["circleId"] == circle_id
