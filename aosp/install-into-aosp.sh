#!/usr/bin/env bash
# install-into-aosp.sh
#
# Builds the launcher + weather-mock APKs with Gradle and installs them into an
# AOSP / AAOS source tree as prebuilt system apps (vendor/toyota). The launcher
# goes into /system/priv-app, gets its privapp allowlist, and replaces the stock
# CarLauncher. Tested with AOSP 14 (android-14.0.0_r67) + raspberry-vanilla
# for Raspberry Pi 4 (lunch aosp_rpi4_car-ap2a-userdebug).
#
# Usage:
#   aosp/install-into-aosp.sh <aosp-root> [product-makefile]
#
#   product-makefile defaults to device/brcm/rpi4/aosp_rpi4_car.mk. The script
#   adds `$(call inherit-product-if-exists, vendor/toyota/toyota.mk)` to it
#   if not already present.
#
# Then, in the AOSP tree:
#   source build/envsetup.sh && lunch <target> && m systemimage

set -euo pipefail

AOSP="${1:?usage: $0 <aosp-root> [product-makefile]}"
PRODUCT_MK="${2:-device/brcm/rpi4/aosp_rpi4_car.mk}"
REPO="$(cd "$(dirname "$0")/.." && pwd)"
DEST="${AOSP}/vendor/toyota"

[[ -d "${AOSP}/build/soong" ]] || { echo "ERROR: ${AOSP} is not an AOSP tree" >&2; exit 1; }

echo "==> Building APKs with Gradle"
(cd "${REPO}" && ./gradlew :app:launcher:assembleDebug :provider:weather-mock:assembleDebug)

echo "==> Installing build files into ${DEST}"
mkdir -p "${DEST}/prebuilt" "${DEST}/permissions" "${DEST}/default-permissions"
cp "${REPO}/aosp/vendor/toyota/Android.bp" "${REPO}/aosp/vendor/toyota/toyota.mk" "${DEST}/"
cp "${REPO}/aosp/vendor/toyota/permissions/"*.xml "${DEST}/permissions/"
cp "${REPO}/aosp/vendor/toyota/default-permissions/"*.xml "${DEST}/default-permissions/"
cp "${REPO}/app/launcher/build/outputs/apk/debug/launcher-debug.apk" "${DEST}/prebuilt/ToyotaLauncher.apk"
cp "${REPO}/provider/weather-mock/build/outputs/apk/debug/weather-mock-debug.apk" "${DEST}/prebuilt/ToyotaWeatherMock.apk"

echo "==> Building the Toyota boot animation"
if python3 -c "import PIL" 2>/dev/null; then
  "${REPO}/aosp/bootanimation/build-bootanimation.sh" "${DEST}/bootanimation/bootanimation.zip" \
    || echo "WARNING: boot animation not built; the stock AAOS animation will be used"
else
  echo "WARNING: python3 Pillow not installed; skipping the boot animation (stock one is used)"
fi

MK="${AOSP}/${PRODUCT_MK}"
LINE='$(call inherit-product-if-exists, vendor/toyota/toyota.mk)'
if [[ ! -f "${MK}" ]]; then
  echo "WARNING: ${MK} not found. Add this line to your product makefile yourself:"
  echo "    ${LINE}"
elif grep -qF "vendor/toyota/toyota.mk" "${MK}"; then
  echo "==> ${PRODUCT_MK} already includes vendor/toyota/toyota.mk"
else
  echo "==> Adding vendor/toyota/toyota.mk to ${PRODUCT_MK}"
  # Insert before the "Device identifier" block (inherit-product must come
  # before PRODUCT_NAME etc.); fall back to appending.
  python3 - "${MK}" "${LINE}" <<'EOF'
import sys
path, line = sys.argv[1], sys.argv[2]
src = open(path).read().splitlines(keepends=True)
block = ["# Toyota multimedia launcher (replaces CarLauncher)\n", line + "\n", "\n"]
for i, l in enumerate(src):
    if l.startswith("# Device identifier") or l.startswith("PRODUCT_DEVICE"):
        src[i:i] = block
        break
else:
    src += ["\n"] + block
open(path, "w").write("".join(src))
EOF
fi

echo "==> Done. Next, from ${AOSP}:"
echo "    source build/envsetup.sh && lunch <target> && m systemimage"
