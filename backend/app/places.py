"""Mock points of interest around Toyota Motor North America HQ (Plano, TX).

Coordinates were looked up on OpenStreetMap (Nominatim). Stands in for the
cloud POI search behind Drive Connect.
"""
from __future__ import annotations

from dataclasses import asdict, dataclass

HQ_LAT = 33.0828732
HQ_LON = -96.8403536


@dataclass(frozen=True)
class Place:
    id: str
    name: str
    address: str
    lat: float
    lon: float
    category: str

    def to_dict(self) -> dict:
        return asdict(self)


PLACES: list[Place] = [
    Place("toyota-hq", "Toyota Motor North America HQ", "6565 Headquarters Dr, Plano, TX", HQ_LAT, HQ_LON, "work"),
    Place("legacy-west", "Legacy West", "Legacy West, Plano, TX", 33.0810772, -96.8261794, "shopping"),
    Place("shops-at-legacy", "The Shops at Legacy", "Legacy Dr, Plano, TX", 33.0770694, -96.8202569, "shopping"),
    Place("childrens-plano", "Children's Medical Center Plano", "7601 Preston Rd, Plano, TX", 33.0792225, -96.8013951, "hospital"),
    Place("toyota-stadium", "Toyota Stadium", "9200 World Cup Way, Frisco, TX", 33.1542240, -96.8353657, "venue"),
    Place("toyota-music-factory", "Toyota Music Factory", "Las Colinas, Irving, TX", 32.8742400, -96.9448039, "venue"),
    Place("love-field", "Dallas Love Field", "8008 Herb Kelleher Way, Dallas, TX", 32.8452406, -96.8473219, "airport"),
]

_BY_ID = {p.id: p for p in PLACES}

# Nearest-city labels for the weather card.
CITIES = [
    ("Plano", 33.0198, -96.6989),   # downtown Plano
    ("Plano", 33.0790, -96.8250),   # west Plano / Legacy (Toyota HQ)
    ("Frisco", 33.1507, -96.8236),
    ("Dallas", 32.7767, -96.7970),
    ("Irving", 32.8140, -96.9489),
]


def get_place(place_id: str) -> Place | None:
    return _BY_ID.get(place_id)


def search(query: str) -> list[Place]:
    q = query.strip().lower()
    if not q:
        return list(PLACES)
    return [p for p in PLACES if q in p.name.lower() or q in p.address.lower() or q in p.category]


def nearest_city(lat: float, lon: float) -> str:
    return min(CITIES, key=lambda c: (c[1] - lat) ** 2 + (c[2] - lon) ** 2)[0]
