#!/usr/bin/env bash
# Start the mock connected-services backend on all interfaces, port 8000.
#   ADB_SERIAL=192.168.86.22:5555 ./run.sh   # also drive the Pi's fake VHAL
set -euo pipefail
cd "$(dirname "$0")"
exec .venv/bin/uvicorn app.main:app --host 0.0.0.0 --port "${PORT:-8000}"
