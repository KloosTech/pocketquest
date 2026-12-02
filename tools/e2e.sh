#!/usr/bin/env bash
# Runs the Maestro flows in .maestro/ against a fixed emulator, never a physical phone: checks the
# device is up, turns animations off, installs the debug APK, then runs the flows with clean app
# state. Usage: tools/e2e.sh [flow.yaml|dir]   (default: whole .maestro/ dir)
# Override the device with E2E_SERIAL=emulator-5556.
set -euo pipefail
cd "$(dirname "$0")/.."

SERIAL="${E2E_SERIAL:-emulator-5554}"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Library/Android/sdk}}"
ADB="$SDK/platform-tools/adb"
TARGET="${1:-.maestro}"

if ! "$ADB" devices | grep -q "^$SERIAL[[:space:]]*device"; then
  echo "!! $SERIAL not connected (adb devices):" >&2; "$ADB" devices >&2; exit 1
fi
until [ "$("$ADB" -s "$SERIAL" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ]; do sleep 2; done
# animations off: Maestro taps race Compose transitions otherwise
for k in window_animation_scale transition_animation_scale animator_duration_scale; do
  "$ADB" -s "$SERIAL" shell settings put global "$k" 0
done

echo ">> installing debug build"
ANDROID_SERIAL="$SERIAL" ./gradlew :androidApp:installDebug -q

mkdir -p .maestro/out
echo ">> running $TARGET on $SERIAL"
maestro --device "$SERIAL" test --format junit --output .maestro/out/report.xml \
  --debug-output .maestro/out "$TARGET"
