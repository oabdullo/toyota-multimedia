"""Caching map-tile proxy for the head unit and companion app.

Clients fetch `/tiles/{style}/{z}/{x}/{y}.png` from this backend instead of
the tile servers directly, so each tile is downloaded once (cached on disk
under TILE_CACHE, default backend/.tile-cache) and the car keeps a map for
areas it has already seen when the internet drops.

All styles are served from the standard OpenStreetMap tiles; clients
render `dark` by recolouring them (the free dark basemaps now need an API
key). Set TILE_URL (e.g. a MapTiler/Thunderforest URL with your key, using
{z}/{x}/{y}) to use another provider. Map data (c) OpenStreetMap
contributors - clients show that attribution. Light use only, per the OSM
tile usage policy; the disk cache keeps requests to a minimum.
"""
from __future__ import annotations

import asyncio
import logging
import os
from pathlib import Path

import httpx

log = logging.getLogger("tiles")

TILE_URL = os.environ.get("TILE_URL", "https://tile.openstreetmap.org/{z}/{x}/{y}.png")
STYLES = {"dark", "light", "osm"}
ATTRIBUTION = "© OpenStreetMap contributors"
MAX_ZOOM = 19
CACHE_DIR = Path(os.environ.get("TILE_CACHE", Path(__file__).resolve().parent.parent / ".tile-cache"))
# Tile servers ask for an identifying User-Agent; keep it generic.
USER_AGENT = "aaos-headunit-prototype/1.0 (local tile cache)"

_client: httpx.AsyncClient | None = None
_inflight: dict[Path, asyncio.Future] = {}


def valid(style: str, z: int, x: int, y: int) -> bool:
    if style not in STYLES or not 0 <= z <= MAX_ZOOM:
        return False
    n = 1 << z
    return 0 <= x < n and 0 <= y < n


def _client_instance() -> httpx.AsyncClient:
    global _client
    if _client is None:
        _client = httpx.AsyncClient(timeout=8.0, headers={"User-Agent": USER_AGENT}, follow_redirects=True)
    return _client


async def get_tile(style: str, z: int, x: int, y: int) -> bytes | None:
    """PNG bytes for the tile, from the disk cache or the tile server; None if unavailable."""
    path = CACHE_DIR / "base" / str(z) / str(x) / f"{y}.png"
    if path.exists():
        return path.read_bytes()
    # Coalesce concurrent requests for the same tile (two clients, quick redraws).
    if path in _inflight:
        return await _inflight[path]
    fut: asyncio.Future = asyncio.get_running_loop().create_future()
    _inflight[path] = fut
    data: bytes | None = None
    try:
        resp = await _client_instance().get(TILE_URL.format(z=z, x=x, y=y))
        if resp.status_code == 200 and resp.headers.get("content-type", "").startswith("image/"):
            data = resp.content
            path.parent.mkdir(parents=True, exist_ok=True)
            tmp = path.with_suffix(".tmp")
            tmp.write_bytes(data)
            tmp.replace(path)
        else:
            log.warning("Tile %s/%s/%s/%s: HTTP %s", style, z, x, y, resp.status_code)
    except httpx.HTTPError as e:
        log.warning("Tile %s/%s/%s/%s failed: %s", style, z, x, y, e)
    finally:
        fut.set_result(data)
        _inflight.pop(path, None)
    return data
