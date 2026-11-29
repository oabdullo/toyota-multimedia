"""Address / place search with OpenStreetMap Nominatim, for Drive Connect.

Results are biased to the Dallas-Fort Worth area around the car, cached in
memory, and rate-limited to one request a second (Nominatim usage policy).
Any failure returns no results, so search falls back to the built-in POIs.
"""
from __future__ import annotations

import asyncio
import logging
import os
import time

import httpx

log = logging.getLogger("geocode")

URL = os.environ.get("GEOCODER_URL", "https://nominatim.openstreetmap.org/search")
ENABLED = os.environ.get("GEOCODER", "on") != "off"
USER_AGENT = "aaos-headunit-prototype/1.0 (local dev backend)"
# DFW viewbox (lon1, lat1, lon2, lat2): preferred, not a hard limit.
VIEWBOX = "-97.6,33.45,-96.3,32.55"

_cache: dict[str, list[dict]] = {}
_lock = asyncio.Lock()
_last = 0.0


def _to_place(r: dict) -> dict:
    parts = [p.strip() for p in r.get("display_name", "").split(",")]
    name = r.get("name") or parts[0]
    address = ", ".join(p for p in parts[1:4] if p and p != name)
    return {
        "id": f"osm:{r.get('osm_type', 'x')[:1]}{r.get('osm_id', '')}",
        "name": name,
        "address": address,
        "lat": float(r["lat"]),
        "lon": float(r["lon"]),
        "category": r.get("type") or r.get("category") or "place",
    }


async def search(query: str, limit: int = 6) -> list[dict]:
    global _last
    q = query.strip()
    if not ENABLED or len(q) < 3:
        return []
    key = q.lower()
    if key in _cache:
        return _cache[key]
    async with _lock:
        wait = 1.0 - (time.monotonic() - _last)
        if wait > 0:
            await asyncio.sleep(wait)
        _last = time.monotonic()
        try:
            async with httpx.AsyncClient(timeout=6.0, headers={"User-Agent": USER_AGENT}) as c:
                resp = await c.get(URL, params={
                    "q": q, "format": "jsonv2", "limit": limit, "countrycodes": "us",
                    "viewbox": VIEWBOX, "bounded": 0,
                })
                resp.raise_for_status()
                results = [_to_place(r) for r in resp.json()]
        except (httpx.HTTPError, ValueError, KeyError) as e:
            log.warning("Geocoding %r failed: %s", q, e)
            return []
    _cache[key] = results
    return results
