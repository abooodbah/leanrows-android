#!/usr/bin/env bash
# Captures the settings sheet and a file opened a second time on a running
# emulator, for each app given, in the light and the dark theme:
#
#   scripts/reopen-screenshots.sh before=base.apk after=branch.apk
#
# The file is scrolled, the app is sent to the background and ended, and the
# file is opened again. Every PNG is also printed to the log as base64, for
# places that cannot fetch artifacts.
set -euo pipefail

PKG=io.github.abooodbah.leanrows
DOCUMENT=content://io.github.abooodbah.leanrows.fixtures/file/desktop/weather-stations.csv
OUT=screenshots/reopen
mkdir -p "$OUT"

open_file() {
  adb shell am force-stop "$PKG"
  adb shell am start-activity -W -n "$PKG/.MainActivity" -a android.intent.action.VIEW \
    -d "$DOCUMENT" -t text/csv --grant-read-uri-permission >/dev/null
  # Rendering under the emulator's software GPU is slow; wait for it to settle.
  sleep 12
}

capture() {
  adb exec-out screencap -p > "$OUT/$1.png"
  echo "BEGIN-PNG $1.png"
  base64 -w 3000 "$OUT/$1.png" | sed 's/^/PNG-B64 /'
  echo "END-PNG $1.png"
}

# Taps the middle of the view with the resource name $1.
tap() {
  local bounds
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null
  bounds=$(adb shell cat /sdcard/ui.xml | tr -d '\r' | grep -o "<node [^>]*resource-id=\"$PKG:id/$1\"[^>]*>" |
    head -n 1 | sed -E 's/.*bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\1 \2 \3 \4/')
  [ -n "$bounds" ] || { echo "no view $1 on the screen" >&2; return 1; }
  read -r left top right bottom <<<"$bounds"
  adb shell input tap "$(((left + right) / 2))" "$(((top + bottom) / 2))"
  sleep 3
}

adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk >/dev/null
for app in "$@"; do
  label=${app%%=*}
  for theme in light dark; do
    adb uninstall "$PKG" >/dev/null 2>&1 || true
    adb install "${app#*=}" >/dev/null
    adb shell cmd uimode night "$([ "$theme" = dark ] && echo yes || echo no)" >/dev/null
    open_file
    for _ in 1 2 3 4; do
      adb shell input swipe 540 1500 540 500 400
      sleep 1
    done
    sleep 3
    capture "$label-left-$theme"
    adb shell input keyevent KEYCODE_HOME
    sleep 3
    open_file
    capture "$label-reopened-$theme"
    tap settings
    for _ in 1 2; do
      adb shell input swipe 540 1600 540 900 400
      sleep 1
    done
    capture "$label-settings-$theme"
  done
done
