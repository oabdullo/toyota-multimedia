"""API tests. Routing uses the straight-line fallback (no network needed)."""
import pytest
from fastapi.testclient import TestClient

from app import geocode, main, routing


@pytest.fixture(autouse=True)
def offline_routing(monkeypatch):
    async def fake_route(origin, destination):
        return routing.straight_line_route(origin, destination)

    monkeypatch.setattr(routing, "get_route", fake_route)
    monkeypatch.setattr(geocode, "ENABLED", False)
    main.sim.reset()
    main.sim.clear_route()
    main.sim.commands.clear()


@pytest.fixture
def client():
    with TestClient(main.app) as c:
        yield c


def test_vehicle_starts_parked_at_hq(client):
    s = client.get("/api/vehicle").json()
    assert s["gear"] == "P" and s["speed_mps"] == 0
    assert s["position"]["lat"] == pytest.approx(33.0828732)
    assert s["weather"]["location"] == "Plano"


def test_places_search(client):
    names = [p["name"] for p in client.get("/api/places", params={"q": "toyota"}).json()]
    assert "Toyota Stadium" in names and "Legacy West" not in names


def test_send_destination_sets_route_and_queues_command(client):
    cmd = client.post("/api/remote/commands", json={"type": "send_destination", "params": {"place_id": "legacy-west"}}).json()
    assert cmd["params"]["name"] == "Legacy West"
    nav = client.get("/api/vehicle").json()["navigation"]
    assert nav["destination"]["id"] == "legacy-west"
    assert nav["next"]["instruction"]


def test_drive_moves_car_drains_battery_and_arrives(client):
    client.post("/api/navigation", json={"place_id": "legacy-west"})
    before = client.get("/api/vehicle").json()
    client.post("/api/sim/drive", json={"speed_factor": 20})
    main.sim.tick(1.0)
    moving = main.sim.state()
    assert moving["gear"] == "D" and moving["speed_mps"] > 0
    assert moving["position"]["lon"] > before["position"]["lon"]  # heading east
    assert moving["battery"]["level_wh"] < before["battery"]["level_wh"]
    for _ in range(200):
        main.sim.tick(1.0)
    done = main.sim.state()
    assert done["navigation"]["arrived"] and done["gear"] == "P"


def test_drive_without_route_is_conflict(client):
    assert client.post("/api/sim/drive", json={}).status_code == 409


def test_weather_update(client):
    w = client.put("/api/weather", json={"condition": "rain", "temp_f": 61}).json()
    assert w["condition"] == "Rain" and w["icon"] == "rain" and w["temp_c"] == 16
    assert client.put("/api/weather", json={"condition": "hail", "temp_f": 61}).status_code == 422


def test_remote_command_ack_over_websocket(client):
    with client.websocket_connect("/ws/head-unit") as ws:
        assert ws.receive_json()["type"] == "vehicle"
        cmd = client.post("/api/remote/commands", json={"type": "precondition_on", "params": {"temp_f": 72}}).json()
        assert cmd["status"] == "delivered"
        msg = ws.receive_json()
        while msg["type"] != "remote_command":
            msg = ws.receive_json()
        assert msg["data"]["id"] == cmd["id"]
        ws.send_json({"type": "ack", "id": cmd["id"], "status": "done", "message": "Climate on, 72°F"})
    for _ in range(50):
        if client.get("/api/remote/commands").json()[0]["status"] == "done":
            break
    logged = client.get("/api/remote/commands").json()[0]
    assert logged["status"] == "done" and logged["message"] == "Climate on, 72°F"


def test_unknown_command_rejected(client):
    assert client.post("/api/remote/commands", json={"type": "self_destruct"}).status_code == 422


def test_tiles_are_validated_and_cached(client, monkeypatch, tmp_path):
    from app import tiles

    monkeypatch.setattr(tiles, "CACHE_DIR", tmp_path)
    calls = []

    class FakeResp:
        status_code = 200
        headers = {"content-type": "image/png"}
        content = b"\x89PNG fake"

    class FakeClient:
        async def get(self, url):
            calls.append(url)
            return FakeResp()

    monkeypatch.setattr(tiles, "_client_instance", lambda: FakeClient())
    assert client.get("/tiles/dark/15/7550/13190.png").content == b"\x89PNG fake"
    assert client.get("/tiles/dark/15/7550/13190.png").status_code == 200
    assert len(calls) == 1  # second request served from the disk cache
    assert client.get("/tiles/nope/1/0/0.png").status_code == 404
    assert client.get("/tiles/dark/2/9/0.png").status_code == 404


def test_send_geocoded_destination(client):
    r = client.post("/api/remote/commands", json={"type": "send_destination", "params": {
        "place_id": "osm:n123", "name": "Plano Library", "address": "Plano, TX", "lat": 33.02, "lon": -96.70}})
    assert r.status_code == 201
    nav = client.get("/api/vehicle").json()["navigation"]
    assert nav["destination"]["name"] == "Plano Library"
    assert nav["destination"]["address"] == "Plano, TX"


def test_geocode_result_mapping():
    p = geocode._to_place({"osm_type": "node", "osm_id": 42, "name": "Haggard Library",
                           "display_name": "Haggard Library, 2501, Coit Road, Plano, Collin County, Texas",
                           "lat": "33.04", "lon": "-96.77", "type": "library"})
    assert p == {"id": "osm:n42", "name": "Haggard Library", "address": "2501, Coit Road, Plano",
                 "lat": 33.04, "lon": -96.77, "category": "library"}
