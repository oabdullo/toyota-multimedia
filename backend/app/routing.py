"""Turn-by-turn routing for the mock Drive Connect service.

Uses the public OSRM demo server (OpenStreetMap data) when reachable, and
falls back to a straight-line route so demos keep working offline. The OSRM
demo server is for light use only; point OSRM_URL at a self-hosted OSRM for
anything heavier.
"""
from __future__ import annotations

import math
import os
from dataclasses import asdict, dataclass, field

import httpx

OSRM_URL = os.environ.get("OSRM_URL", "https://router.project-osrm.org")
USER_AGENT = "toyota-multimedia-backend/1.0 (demo)"
EARTH_R = 6_371_000.0


@dataclass
class Step:
    instruction: str
    maneuver: str  # depart | turn | arrive | ...
    modifier: str  # left | right | straight | slight left | ...
    street: str
    distance_m: float
    start_index: int  # index into Route.geometry where this step begins

    def to_dict(self) -> dict:
        return asdict(self)


@dataclass
class Route:
    destination: dict
    geometry: list[tuple[float, float]]  # (lat, lon)
    steps: list[Step]
    distance_m: float
    duration_s: float
    source: str  # "osrm" | "straight-line"
    cumulative_m: list[float] = field(default_factory=list)

    def __post_init__(self) -> None:
        if not self.cumulative_m:
            total = 0.0
            self.cumulative_m = [0.0]
            for a, b in zip(self.geometry, self.geometry[1:]):
                total += haversine(a, b)
                self.cumulative_m.append(total)

    @property
    def length_m(self) -> float:
        return self.cumulative_m[-1] if self.cumulative_m else 0.0

    def summary(self) -> dict:
        return {
            "destination": self.destination,
            "distance_m": round(self.distance_m),
            "duration_s": round(self.duration_s),
            "source": self.source,
            "steps": [s.to_dict() for s in self.steps],
            "geometry": [[round(lat, 6), round(lon, 6)] for lat, lon in self.geometry],
        }


def haversine(a: tuple[float, float], b: tuple[float, float]) -> float:
    lat1, lon1, lat2, lon2 = map(math.radians, (a[0], a[1], b[0], b[1]))
    h = math.sin((lat2 - lat1) / 2) ** 2 + math.cos(lat1) * math.cos(lat2) * math.sin((lon2 - lon1) / 2) ** 2
    return 2 * EARTH_R * math.asin(math.sqrt(h))


def bearing(a: tuple[float, float], b: tuple[float, float]) -> float:
    lat1, lon1, lat2, lon2 = map(math.radians, (a[0], a[1], b[0], b[1]))
    y = math.sin(lon2 - lon1) * math.cos(lat2)
    x = math.cos(lat1) * math.sin(lat2) - math.sin(lat1) * math.cos(lat2) * math.cos(lon2 - lon1)
    return (math.degrees(math.atan2(y, x)) + 360) % 360


def instruction_for(maneuver: str, modifier: str, street: str, destination_name: str) -> str:
    onto = f" onto {street}" if street else ""
    if maneuver == "depart":
        return f"Head out{onto}" if street else "Head out"
    if maneuver == "arrive":
        return f"Arrive at {destination_name}"
    if maneuver in ("roundabout", "rotary"):
        return f"Take the roundabout{onto}"
    if maneuver in ("merge", "on ramp", "off ramp", "fork"):
        verb = {"merge": "Merge", "on ramp": "Take the ramp", "off ramp": "Take the exit", "fork": "Keep"}[maneuver]
        side = f" {modifier}" if modifier and maneuver == "fork" else ""
        return f"{verb}{side}{onto}"
    if modifier in ("straight", ""):
        return f"Continue{onto}"
    if modifier == "uturn":
        return f"Make a U-turn{onto}"
    return f"Turn {modifier}{onto}"


def _nearest_index(geometry: list[tuple[float, float]], point: tuple[float, float]) -> int:
    return min(range(len(geometry)), key=lambda i: (geometry[i][0] - point[0]) ** 2 + (geometry[i][1] - point[1]) ** 2)


async def get_route(origin: tuple[float, float], destination: dict) -> Route:
    dest = (destination["lat"], destination["lon"])
    try:
        return await _osrm_route(origin, dest, destination)
    except Exception:  # network down, OSRM unavailable, unexpected payload
        return straight_line_route(origin, destination)


async def _osrm_route(origin: tuple[float, float], dest: tuple[float, float], destination: dict) -> Route:
    url = (
        f"{OSRM_URL}/route/v1/driving/{origin[1]},{origin[0]};{dest[1]},{dest[0]}"
        "?overview=full&geometries=geojson&steps=true"
    )
    async with httpx.AsyncClient(timeout=10, headers={"User-Agent": USER_AGENT}) as client:
        resp = await client.get(url)
        resp.raise_for_status()
        data = resp.json()
    if data.get("code") != "Ok" or not data.get("routes"):
        raise ValueError(f"OSRM: {data.get('code')}")
    r = data["routes"][0]
    geometry = [(lat, lon) for lon, lat in r["geometry"]["coordinates"]]
    steps: list[Step] = []
    for s in r["legs"][0]["steps"]:
        m = s["maneuver"]
        loc = (m["location"][1], m["location"][0])
        maneuver, modifier, street = m.get("type", ""), m.get("modifier", ""), s.get("name", "")
        steps.append(
            Step(
                instruction=instruction_for(maneuver, modifier, street, destination["name"]),
                maneuver=maneuver,
                modifier=modifier,
                street=street,
                distance_m=float(s["distance"]),
                start_index=_nearest_index(geometry, loc),
            )
        )
    return Route(destination, geometry, steps, float(r["distance"]), float(r["duration"]), "osrm")


def straight_line_route(origin: tuple[float, float], destination: dict) -> Route:
    dest = (destination["lat"], destination["lon"])
    n = 20
    geometry = [(origin[0] + (dest[0] - origin[0]) * i / n, origin[1] + (dest[1] - origin[1]) * i / n) for i in range(n + 1)]
    dist = haversine(origin, dest)
    steps = [
        Step(instruction_for("depart", "", "", destination["name"]), "depart", "", "", dist, 0),
        Step(instruction_for("arrive", "", "", destination["name"]), "arrive", "", "", 0.0, n),
    ]
    return Route(destination, geometry, steps, dist, dist / 13.4, "straight-line")
