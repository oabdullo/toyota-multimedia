#!/usr/bin/env bash
# Start an Android phone emulator on this machine and install the companion
# app (Guest mode -> backend -> head unit). Creates the AVD on first run.
#
#   tools/scripts/run-phone-emulator.sh            # build + install + launch
#   SKIP_BUILD=1 tools/scripts/run-phone-emulator.sh
#
# Needs: ~/android-sdk with emulator + system-images;android-34;google_apis;x86_64,
# KVM, and the backend running (backend/run.sh) on this machine's LAN IP.
set -euo pipefail
SDK="${ANDROID_HOME:-$HOME/android-sdk}"
AVD="${AVD:-ToyotaPhone}"
IMAGE="system-images;android-34;google_apis;x86_64"
ADB="$SDK/platform-tools/adb"
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
export ANDROID_HOME="$SDK" ANDROID_SDK_ROOT="$SDK"

if ! "$SDK/emulator/emulator" -list-avds | grep -qx "$AVD"; then
  yes | "$SDK/cmdline-tools/latest/bin/sdkmanager" --sdk_root="$SDK" emulator "$IMAGE" >/dev/null
  echo no | "$SDK/cmdline-tools/latest/bin/avdmanager" create avd -n "$AVD" -k "$IMAGE" -d pixel_6 --force
  sed -i 's/^hw.ramSize=.*/hw.ramSize=2048/; s/^hw.keyboard=.*/hw.keyboard=yes/' "$HOME/.android/avd/$AVD.avd/config.ini"
fi

SERIAL=$("$ADB" devices | awk '/^emulator-/{print $1; exit}')
if [ -z "$SERIAL" ]; then
  setsid nohup "$SDK/emulator/emulator" -avd "$AVD" -gpu auto -no-boot-anim -no-snapshot-save -memory 2048 \
    > /tmp/"$AVD"-emulator.log 2>&1 < /dev/null &
  echo "Starting emulator $AVD..."
  for _ in $(seq 1 90); do
    SERIAL=$("$ADB" devices | awk '/^emulator-/{print $1; exit}')
    [ -n "$SERIAL" ] && [ "$("$ADB" -s "$SERIAL" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && break
    sleep 3
  done
fi
echo "Emulator: $SERIAL"

if [ -z "${SKIP_BUILD:-}" ]; then
  (cd "$ROOT" && ./gradlew -q :app:companion:assembleDebug)
fi
"$ADB" -s "$SERIAL" install -r "$ROOT/app/companion/build/outputs/apk/debug/companion-debug.apk"
"$ADB" -s "$SERIAL" shell am start -n com.oabdullo.companion.dev/com.oabdullo.companion.MainActivity >/dev/null
echo "Companion app launched. Tap 'Continue as Guest'."
