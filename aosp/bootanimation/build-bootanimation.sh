#!/usr/bin/env bash
# build-bootanimation.sh <out.zip>
#
# Downloads the Toyota emblem and wordmark renders from Wikimedia Commons
# (public domain, but trademarked: fine for a personal demo unit, don't ship
# it) and builds an Android bootanimation.zip with make_bootanim.py.
# Requires python3 + Pillow.
set -euo pipefail

OUT="${1:?usage: $0 <out.zip>}"
HERE="$(cd "$(dirname "$0")" && pwd)"
WORK="$(mktemp -d)"
trap 'rm -rf "${WORK}"' EXIT
UA="toyota-multimedia-bootanimation/1.0"

curl -sSfL -A "${UA}" -o "${WORK}/emblem.png" \
  "https://upload.wikimedia.org/wikipedia/commons/thumb/5/5e/Toyota_EU.svg/1280px-Toyota_EU.svg.png"
curl -sSfL -A "${UA}" -o "${WORK}/carlogo.png" \
  "https://upload.wikimedia.org/wikipedia/commons/thumb/9/9d/Toyota_carlogo.svg/1280px-Toyota_carlogo.svg.png"

mkdir -p "$(dirname "${OUT}")"
python3 -I "${HERE}/make_bootanim.py" "${WORK}/emblem.png" "${WORK}/carlogo.png" "${OUT}"
rm -f "${OUT%.zip}-preview.png"
echo "Wrote ${OUT}"
