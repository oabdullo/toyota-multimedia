# Connected services (mock backend)

Personal project, not affiliated with Toyota.

A small FastAPI service that plays the **cloud** side of the head-unit
prototype, the way Drive Connect / Remote Connect would for a real vehicle:

| Area | Endpoints | Head unit effect |
|------|-----------|------------------|
| Scenario control | `POST /api/sim/drive`, `/api/sim/stop`, `/api/sim/reset`, `/api/sim/battery` | Car drives the active route: position (mock GPS), speed, gear D/P, battery and range change live |
| Remote commands | `POST /api/remote/commands`, `GET /api/remote/commands` | Pushed over WebSocket; the launcher applies climate / charging commands through the VHAL and acknowledges |
| Route & places | `GET /api/places`, `GET /api/route`, `POST/DELETE /api/navigation` | Turn-by-turn guidance in the Navigation widget (OSRM, straight-line fallback offline) |
| Weather | `GET/PUT /api/weather` | Weather card shows conditions at the car's position |

Vehicle signals stay where they live in a real car: the backend never fakes
them in the app. During a simulated drive it plays the car's part by writing
speed, gear, parking brake, battery and range into the head unit's **fake
VHAL** over adb (`vhal.py`), and the launcher reads them through the normal
Car API.

## Run

```bash
cd backend
python3 -m venv .venv && .venv/bin/pip install -r requirements.txt   # once
ADB_SERIAL=192.168.86.22:5555 ./run.sh   # omit ADB_SERIAL to skip the VHAL bridge
```

- Dashboard: `http://<laptop-ip>:8000/` (map, drive scenario, Remote Connect buttons, weather, command log)
- API docs: `http://<laptop-ip>:8000/docs`
- Head unit socket: `ws://<laptop-ip>:8000/ws/head-unit`

The launcher's backend address is a build setting:
`./gradlew -Ptoyota.backendUrl=http://<laptop-ip>:8000 :app:launcher:assembleDebug`
(default `http://192.168.86.42:8000`). Without a backend, the launcher falls
back to its built-in behaviour (Toyota HQ position, local weather, no route).

Routing uses the public OSRM demo server (OpenStreetMap data), which is for
light use only; set `OSRM_URL` to a self-hosted OSRM for anything more.

## Test

```bash
.venv/bin/pip install -r requirements-dev.txt
.venv/bin/python -m pytest -q
```

## Map tiles and place search

- `GET /tiles/{style}/{z}/{x}/{y}.png` proxies OpenStreetMap tiles and caches
  them in `backend/.tile-cache/`, so the head unit and phone only fetch each
  tile once. Set `TILE_URL` to use another provider (e.g. one with an API key).
  `dark` is rendered on the device by recolouring the same tiles.
- `GET /api/places?q=` returns the built-in POIs plus OpenStreetMap
  (Nominatim) matches biased to DFW. `GEOCODER=off` disables the online lookup.

Both follow the OSM usage policies (cached, rate-limited, light use only).

## Companion phone app (Guest mode)

`app/companion` is a phone app that stands in for the Toyota app: tap
**Continue as Guest** and it uses this backend instead of a Toyota account.

- **Vehicle**: battery, range, parked/driving, weather, current trip with map,
  and demo controls to drive the simulated car.
- **Remote**: start/stop climate at a set temperature, start/stop charging,
  charge limit, and an activity list showing when the car has done each command.
- **Navigate**: map, address/POI search and **Send to car**.

Run it in an emulator on this machine:

```
tools/scripts/run-phone-emulator.sh
```

The emulator reaches the backend at the laptop's LAN address
(`http://192.168.86.42:8000` by default; change it on the welcome screen or in
settings). Build for a real phone with
`./gradlew -Ptoyota.backendUrl=http://<laptop-ip>:8000 :app:companion:assembleDebug`.
