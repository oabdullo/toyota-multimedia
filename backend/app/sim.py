"""Vehicle + cloud state for the mock connected-services backend.

One in-memory vehicle: position, motion, battery, the active route and its
progress, cabin weather at the car's position, and the queue of remote
commands. A 1 Hz loop advances a drive along the active route and pushes the
car-side signals to the head unit's VHAL (see vhal.py).
"""
from __future__ import annotations

import asyncio
import itertools
import time
from dataclasses import dataclass, field

from . import places
from .routing import Route, bearing, haversine
from .vhal import (
    CURRENT_GEAR, EV_BATTERY_LEVEL, GEAR_DRIVE, GEAR_PARK, GEAR_SELECTION,
    PARKING_BRAKE_ON, PERF_VEHICLE_SPEED, RANGE_REMAINING, VhalBridge,
)

BATTERY_CAPACITY_WH = 150_000.0  # matches the fake VHAL's INFO_EV_BATTERY_CAPACITY
CONSUMPTION_WH_PER_KM = 200.0
CITY_SPEED_MPS = 15.6            # ~35 mph
TICK_S = 1.0

WEATHER_CONDITIONS = {
    "sunny": ("Sunny", "sun"),
    "partly-cloudy": ("Partly cloudy", "partly-cloudy"),
    "cloudy": ("Cloudy", "cloud"),
    "rain": ("Rain", "rain"),
    "storm": ("Thunderstorms", "storm"),
    "snow": ("Snow", "snow"),
}

REMOTE_COMMAND_TYPES = {
    "precondition_on": "Start cabin climate",
    "precondition_off": "Stop cabin climate",
    "charge_start": "Start charging",
    "charge_stop": "Stop charging",
    "set_charge_limit": "Set charge limit",
    "send_destination": "Send destination to car",
}


@dataclass
class Weather:
    condition: str = "sunny"
    temp_f: int = 83

    def to_dict(self, lat: float, lon: float) -> dict:
        label, icon = WEATHER_CONDITIONS[self.condition]
        return {
            "location": places.nearest_city(lat, lon),
            "temp_f": self.temp_f,
            "temp_c": round((self.temp_f - 32) * 5 / 9),
            "condition": label,
            "icon": icon,
            "attribution": "Head unit connected services (mock)",
        }


@dataclass
class RemoteCommand:
    id: int
    type: str
    params: dict
    created_at: float
    status: str = "pending"  # pending -> delivered -> done | failed
    message: str = ""

    def to_dict(self) -> dict:
        return {
            "id": self.id, "type": self.type, "label": REMOTE_COMMAND_TYPES[self.type],
            "params": self.params, "status": self.status, "message": self.message,
            "created_at": self.created_at,
        }


@dataclass
class Vehicle:
    lat: float = places.HQ_LAT
    lon: float = places.HQ_LON
    heading: float = 0.0
    speed_mps: float = 0.0
    battery_wh: float = BATTERY_CAPACITY_WH * 0.8
    driving: bool = False
    speed_factor: float = 4.0  # sim time multiplier so demos don't take 20 minutes
    route: Route | None = None
    progress_m: float = 0.0
    arrived: bool = False
    weather: Weather = field(default_factory=Weather)

    @property
    def range_m(self) -> float:
        return self.battery_wh / CONSUMPTION_WH_PER_KM * 1000

    @property
    def gear(self) -> str:
        return "D" if self.driving else "P"


class Simulation:
    def __init__(self, vhal: VhalBridge | None = None) -> None:
        self.vehicle = Vehicle()
        self.vhal = vhal or VhalBridge()
        self.commands: list[RemoteCommand] = []
        self._ids = itertools.count(1)
        self._listeners: set[asyncio.Queue] = set()
        self._task: asyncio.Task | None = None

    # ------------------------------------------------------------ pub/sub
    def subscribe(self) -> asyncio.Queue:
        q: asyncio.Queue = asyncio.Queue(maxsize=100)
        self._listeners.add(q)
        return q

    def unsubscribe(self, q: asyncio.Queue) -> None:
        self._listeners.discard(q)

    def publish(self, message: dict) -> None:
        for q in list(self._listeners):
            if q.full():
                q.get_nowait()  # drop the oldest; vehicle updates are idempotent
            q.put_nowait(message)

    @property
    def head_units_connected(self) -> int:
        return len(self._listeners)

    # ------------------------------------------------------------ lifecycle
    def start(self) -> None:
        if self._task is None:
            self._task = asyncio.create_task(self._loop())

    async def stop(self) -> None:
        if self._task:
            self._task.cancel()
            self._task = None

    async def _loop(self) -> None:
        while True:
            self.tick(TICK_S)
            self.publish({"type": "vehicle", "data": self.state()})
            await self.vhal.push(self.vhal_values())
            await asyncio.sleep(TICK_S)

    # ------------------------------------------------------------ simulation
    def tick(self, dt: float) -> None:
        v = self.vehicle
        if not v.driving or v.route is None:
            v.speed_mps = 0.0
            return
        v.speed_mps = CITY_SPEED_MPS
        step_m = v.speed_mps * dt * v.speed_factor
        v.progress_m = min(v.progress_m + step_m, v.route.length_m)
        v.battery_wh = max(0.0, v.battery_wh - step_m / 1000 * CONSUMPTION_WH_PER_KM)
        lat, lon, hdg = self._position_on_route(v.route, v.progress_m)
        v.lat, v.lon = lat, lon
        if hdg is not None:
            v.heading = hdg
        if v.progress_m >= v.route.length_m:
            v.driving, v.speed_mps, v.arrived = False, 0.0, True

    @staticmethod
    def _position_on_route(route: Route, progress: float) -> tuple[float, float, float | None]:
        cum = route.cumulative_m
        for i in range(1, len(cum)):
            if cum[i] >= progress:
                a, b = route.geometry[i - 1], route.geometry[i]
                seg = cum[i] - cum[i - 1]
                f = 0.0 if seg == 0 else (progress - cum[i - 1]) / seg
                return a[0] + (b[0] - a[0]) * f, a[1] + (b[1] - a[1]) * f, bearing(a, b) if seg > 0 else None
        lat, lon = route.geometry[-1]
        return lat, lon, None

    def set_route(self, route: Route) -> None:
        v = self.vehicle
        v.route, v.progress_m, v.arrived = route, 0.0, False

    def start_drive(self, speed_factor: float | None = None) -> None:
        v = self.vehicle
        if v.route is None:
            raise ValueError("no active route")
        if speed_factor:
            v.speed_factor = max(0.5, min(speed_factor, 20.0))
        if v.arrived:
            v.progress_m, v.arrived = 0.0, False
        v.driving = True

    def stop_drive(self) -> None:
        self.vehicle.driving = False
        self.vehicle.speed_mps = 0.0

    def clear_route(self) -> None:
        self.stop_drive()
        self.vehicle.route, self.vehicle.progress_m, self.vehicle.arrived = None, 0.0, False

    def reset(self) -> None:
        weather = self.vehicle.weather
        self.vehicle = Vehicle(weather=weather)
        self.vhal.reset_cache()

    # ------------------------------------------------------------ navigation view
    def navigation(self) -> dict | None:
        v = self.vehicle
        r = v.route
        if r is None:
            return None
        remaining = max(0.0, r.length_m - v.progress_m)
        # Current index on the geometry, then the next step that starts after it.
        idx = next((i for i, c in enumerate(r.cumulative_m) if c >= v.progress_m), len(r.cumulative_m) - 1)
        upcoming = [s for s in r.steps if s.start_index > idx] or r.steps[-1:]
        nxt = upcoming[0]
        to_next = max(0.0, r.cumulative_m[min(nxt.start_index, len(r.cumulative_m) - 1)] - v.progress_m)
        eta_s = remaining / CITY_SPEED_MPS
        return {
            "destination": r.destination,
            "source": r.source,
            "arrived": v.arrived,
            "remaining_m": round(remaining),
            "eta_s": round(eta_s),
            "next": {**nxt.to_dict(), "distance_to_m": round(to_next)},
            "then": upcoming[1].to_dict() if len(upcoming) > 1 else None,
            "progress_index": idx,
            "geometry": [[round(lat, 6), round(lon, 6)] for lat, lon in r.geometry],
        }

    # ------------------------------------------------------------ views
    def state(self) -> dict:
        v = self.vehicle
        return {
            "timestamp": time.time(),
            "position": {"lat": round(v.lat, 7), "lon": round(v.lon, 7), "heading": round(v.heading, 1)},
            "speed_mps": round(v.speed_mps, 2),
            "speed_mph": round(v.speed_mps * 2.23694),
            "gear": v.gear,
            "driving": v.driving,
            "speed_factor": v.speed_factor,
            "battery": {
                "level_wh": round(v.battery_wh),
                "capacity_wh": BATTERY_CAPACITY_WH,
                "percent": round(v.battery_wh / BATTERY_CAPACITY_WH * 100, 1),
                "range_m": round(v.range_m),
            },
            "weather": v.weather.to_dict(v.lat, v.lon),
            "navigation": self.navigation(),
            "head_units_connected": self.head_units_connected,
            "vhal_bridge": self.vhal.status(),
        }

    def vhal_values(self) -> dict[int, float | int | bool]:
        v = self.vehicle
        gear = GEAR_DRIVE if v.driving else GEAR_PARK
        return {
            PERF_VEHICLE_SPEED: v.speed_mps,
            GEAR_SELECTION: gear,
            CURRENT_GEAR: gear,
            PARKING_BRAKE_ON: 0 if v.driving else 1,
            EV_BATTERY_LEVEL: v.battery_wh,
            RANGE_REMAINING: v.range_m,
        }

    # ------------------------------------------------------------ remote commands
    def create_command(self, type_: str, params: dict) -> RemoteCommand:
        if type_ not in REMOTE_COMMAND_TYPES:
            raise ValueError(f"unknown command type {type_!r}")
        cmd = RemoteCommand(next(self._ids), type_, params, time.time())
        self.commands.insert(0, cmd)
        del self.commands[50:]
        return cmd

    def dispatch(self, cmd: RemoteCommand) -> None:
        if self.head_units_connected:
            cmd.status = "delivered"
        self.publish({"type": "remote_command", "data": cmd.to_dict()})

    def ack(self, command_id: int, status: str, message: str = "") -> RemoteCommand | None:
        cmd = next((c for c in self.commands if c.id == command_id), None)
        if cmd:
            cmd.status = status if status in ("done", "failed") else "done"
            cmd.message = message
        return cmd

    def pending_commands(self) -> list[RemoteCommand]:
        return [c for c in self.commands if c.status == "pending"]
