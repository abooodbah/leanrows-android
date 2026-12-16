#!/usr/bin/env bash
# Captures the store screenshots on a running emulator:
#
#   scripts/screenshots.sh light|dark
#
# The debug app and the instrumented test APK are installed first; the test
# APK's file provider serves the document as a content:// URI, the way a
# file manager shares it. The status bar is put in demo mode so it shows a
# fixed time and no notifications. After the capture the script reads the
# status line from a UI dump and stops if it does not show what the theme's
# capture is for.
set -euo pipefail

PKG=io.github.abooodbah.leanrows
FIXTURES=content://io.github.abooodbah.leanrows.fixtures
TYPE=text/csv
theme=$1
# The light capture shows a large comma file. The dark one shows a file from
# the desktop's tests that is separated by semicolons, open in columns, with
# the separator named in the status line.
case "$theme" in
  light) DOCUMENT=file/desktop/weather-stations.csv; expect="1,441 rows" ;;
  dark) DOCUMENT=file/desktop/inline-semicolon.csv; expect="Separator: semicolon (detected)" ;;
  *) echo "usage: $0 light|dark" >&2; exit 2 ;;
esac

mkdir -p screenshots
adb install -r app/build/outputs/apk/debug/app-debug.apk >/dev/null
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk >/dev/null

adb shell cmd uimode night "$([ "$theme" = dark ] && echo yes || echo no)"
adb shell settings put global sysui_demo_allowed 1
demo() { adb shell am broadcast -a com.android.systemui.demo -e command "$@" >/dev/null; }
demo enter
demo clock -e hhmm 0900
demo battery -e level 100 -e plugged false
demo network -e wifi hide -e mobile hide -e airplane hide
demo notifications -e visible false

adb shell am force-stop "$PKG"
adb shell am start-activity -W -n "$PKG/.MainActivity" -a android.intent.action.VIEW \
  -d "$FIXTURES/$DOCUMENT" -t "$TYPE" --grant-read-uri-permission >/dev/null
# Rendering under the emulator's software GPU is slow; wait for it to settle.
sleep 15
adb exec-out screencap -p > "screenshots/$theme.png"
echo "captured screenshots/$theme.png"

status=""
for _ in 1 2 3; do
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || true
  node=$(adb shell cat /sdcard/ui.xml 2>/dev/null | tr -d '\r' |
    grep -o "<node [^>]*resource-id=\"$PKG:id/status\"[^>]*>" | head -n 1 || true)
  status=$(sed -E 's/.* text="([^"]*)".*/\1/' <<<"$node")
  [ -n "$status" ] && break
  sleep 2
done
echo "status line: $status"
case "$status" in
  *"$expect"*) ;;
  *) echo "the $theme capture should show \"$expect\" in the status line" >&2; exit 1 ;;
esac
