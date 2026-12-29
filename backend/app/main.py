"""Mock Toyota connected-services backend for the AAOS head-unit prototype.

Run:  uvicorn app.main:app --host 0.0.0.0 --port 8000
Docs: http://<host>:8000/docs   Dashboard: http://<host>:8000/

The head unit connects to  ws://<host>:8000/ws/head-unit  and receives
`vehicle` updates (position, navigation, weather) once a second plus
`remote_command` messages, which it acknowledges on the same socket.
"""
from __future__ import annotations

import asyncio
import contextlib
import json
import logging
from pathlib import Path

from fastapi import FastAPI, HTTPException, WebSocket, WebSocketDisconnect
from fastapi.responses import FileResponse, Response
from pydantic import BaseModel, Field

from . import geocode, places, routing, tiles
from .sim import REMOTE_COMMAND_TYPES, WEATHER_CONDITIONS, Simulation

logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(name)s: %(message)s")
log = logging.getLogger("backend")

sim = Simulation()


@contextlib.asynccontextmanager
async def lifespan(_: FastAPI):
    sim.start()
    log.info("Simulation started; VHAL bridge: %s", sim.vhal.status())
    yield
    await sim.stop()


app = FastAPI(
    title="Head unit connected services (mock)",
    version="1.0",
    description="Mock cloud backend for the AAOS head-unit prototype: scenario control, "
    "remote commands, routing/POI and weather.",
    lifespan=lifespan,
)

STATIC = Path(__file__).parent / "static"


# --------------------------------------------------------------------- models
class DestinationIn(BaseModel):
    place_id: str | None = None
    lat: float | None = None
    lon: float | None = None
    name: str | None = None
    address: str | None = None


class DriveIn(BaseModel):
    place_id: str | None = None
    speed_factor: float | None = Field(None, ge=0.5, le=20)


class BatteryIn(BaseModel):
    percent: float = Field(..., ge=0, le=100)


class WeatherIn(BaseModel):
    condition: str
    temp_f: int = Field(..., ge=-40, le=130)


class CommandIn(BaseModel):
    type: str
    params: dict = Field(default_factory=dict)


class AckIn(BaseModel):
    status: str = "done"
    message: str = ""


# --------------------------------------------------------------------- helpers
def resolve_destination(d: DestinationIn) -> dict:
    if d.place_id and not d.place_id.startswith("osm:"):
        p = places.get_place(d.place_id)
        if p is None:
            raise HTTPException(404, f"unknown place {d.place_id!r}")
        return p.to_dict()
    if d.lat is None or d.lon is None:
        raise HTTPException(422, "give place_id, or lat and lon")
    return {"id": d.place_id or "custom", "name": d.name or "Dropped pin", "address": d.address or "", "lat": d.lat, "lon": d.lon, "category": "pin"}


async def route_to(destination: dict) -> routing.Route:
    v = sim.vehicle
    return await routing.get_route((v.lat, v.lon), destination)


# --------------------------------------------------------------------- vehicle + scenario
@app.get("/api/vehicle", tags=["scenario"])
def get_vehicle() -> dict:
    return sim.state()


@app.post("/api/sim/drive", tags=["scenario"])
async def start_drive(body: DriveIn) -> dict:
    """Drive along the active route (or route to `place_id` first)."""
    if body.place_id:
        sim.set_route(await route_to(resolve_destination(DestinationIn(place_id=body.place_id))))
    try:
        sim.start_drive(body.speed_factor)
    except ValueError as e:
        raise HTTPException(409, str(e))
    return sim.state()


@app.post("/api/sim/stop", tags=["scenario"])
def stop_drive() -> dict:
    sim.stop_drive()
    return sim.state()


@app.post("/api/sim/reset", tags=["scenario"])
def reset() -> dict:
    """Back to Toyota HQ, parked, 80% battery, no route."""
    sim.reset()
    return sim.state()


@app.post("/api/sim/battery", tags=["scenario"])
def set_battery(body: BatteryIn) -> dict:
    sim.vehicle.battery_wh = body.percent / 100 * 150_000
    return sim.state()


# --------------------------------------------------------------------- navigation / POI
@app.get("/api/places", tags=["navigation"])
async def search_places(q: str = "") -> list[dict]:
    """Built-in POIs matching `q`, then OpenStreetMap address/place matches."""
    local = [p.to_dict() for p in places.search(q)]
    seen = {(round(p["lat"], 4), round(p["lon"], 4)) for p in local}
    remote = [r for r in await geocode.search(q) if (round(r["lat"], 4), round(r["lon"], 4)) not in seen]
    return local + remote


@app.get("/api/route", tags=["navigation"])
async def preview_route(place_id: str | None = None, lat: float | None = None, lon: float | None = None) -> dict:
    """Route from the car's position, without making it active."""
    return (await route_to(resolve_destination(DestinationIn(place_id=place_id, lat=lat, lon=lon)))).summary()


@app.post("/api/navigation", tags=["navigation"])
async def set_destination(body: DestinationIn) -> dict:
    """Make a route to this destination active (what 'Send to car' does)."""
    sim.set_route(await route_to(resolve_destination(body)))
    return sim.state()


@app.delete("/api/navigation", tags=["navigation"])
def clear_destination() -> dict:
    sim.clear_route()
    return sim.state()


# --------------------------------------------------------------------- weather
@app.get("/api/weather", tags=["weather"])
def get_weather(lat: float | None = None, lon: float | None = None) -> dict:
    v = sim.vehicle
    return v.weather.to_dict(lat if lat is not None else v.lat, lon if lon is not None else v.lon)


@app.put("/api/weather", tags=["weather"])
def set_weather(body: WeatherIn) -> dict:
    if body.condition not in WEATHER_CONDITIONS:
        raise HTTPException(422, f"condition must be one of {sorted(WEATHER_CONDITIONS)}")
    sim.vehicle.weather.condition = body.condition
    sim.vehicle.weather.temp_f = body.temp_f
    return get_weather()


# --------------------------------------------------------------------- remote commands
@app.get("/api/remote/command-types", tags=["remote"])
def command_types() -> dict:
    return REMOTE_COMMAND_TYPES


@app.get("/api/remote/commands", tags=["remote"])
def list_commands() -> list[dict]:
    return [c.to_dict() for c in sim.commands]


@app.post("/api/remote/commands", tags=["remote"], status_code=201)
async def send_command(body: CommandIn) -> dict:
    """Queue a remote command (Remote Connect) and push it to the head unit."""
    try:
        cmd = sim.create_command(body.type, body.params)
    except ValueError as e:
        raise HTTPException(422, str(e))
    if body.type == "send_destination":
        dest = resolve_destination(DestinationIn(**body.params))
        sim.set_route(await route_to(dest))
        cmd.params = {**body.params, "name": dest["name"]}
    sim.dispatch(cmd)
    return cmd.to_dict()


@app.post("/api/remote/commands/{command_id}/ack", tags=["remote"])
def ack_command(command_id: int, body: AckIn) -> dict:
    cmd = sim.ack(command_id, body.status, body.message)
    if cmd is None:
        raise HTTPException(404, "unknown command")
    return cmd.to_dict()


# --------------------------------------------------------------------- head unit socket
@app.websocket("/ws/head-unit")
async def head_unit_socket(ws: WebSocket) -> None:
    await ws.accept()
    queue = sim.subscribe()
    log.info("Head unit connected (%d)", sim.head_units_connected)
    await ws.send_json({"type": "vehicle", "data": sim.state()})
    for cmd in reversed(sim.pending_commands()):  # deliver anything queued while offline
        cmd.status = "delivered"
        await ws.send_json({"type": "remote_command", "data": cmd.to_dict()})

    async def sender() -> None:
        while True:
            await ws.send_json(await queue.get())

    send_task = asyncio.create_task(sender())
    try:
        while True:
            msg = json.loads(await ws.receive_text())
            if msg.get("type") == "ack" and "id" in msg:
                sim.ack(int(msg["id"]), msg.get("status", "done"), msg.get("message", ""))
    except (WebSocketDisconnect, RuntimeError, json.JSONDecodeError):
        pass
    finally:
        send_task.cancel()
        sim.unsubscribe(queue)
        log.info("Head unit disconnected (%d)", sim.head_units_connected)


# --------------------------------------------------------------------- dashboard
# --------------------------------------------------------------------- map tiles
@app.get("/tiles/{style}/{z}/{x}/{y}.png", tags=["navigation"])
async def map_tile(style: str, z: int, x: int, y: int) -> Response:
    """Cached map tile (styles: dark, light, osm). Attribution: see `tiles.ATTRIBUTION`."""
    if not tiles.valid(style, z, x, y):
        raise HTTPException(404, "no such tile")
    data = await tiles.get_tile(style, z, x, y)
    if data is None:
        raise HTTPException(502, "tile server unavailable")
    return Response(data, media_type="image/png", headers={"Cache-Control": "public, max-age=604800"})


@app.get("/", include_in_schema=False)
def dashboard() -> FileResponse:
    return FileResponse(STATIC / "dashboard.html")
