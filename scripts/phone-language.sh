#!/usr/bin/env bash
# Puts the running emulator in the language $1 (a tag such as ja-JP) and
# waits until Android is up again: the language is set as root and Android
# restarts. Needs an AOSP image, where adb root works. The emulator's own
# -change-locale option left the API 34 image in en-US.
#
#   bash scripts/phone-language.sh ja-JP
set -euo pipefail

want=$1
# The language Android starts in: the one set later, or the first boot's.
current() {
  local tag
  tag=$(adb shell getprop persist.sys.locale | tr -d '\r')
  [ -n "$tag" ] || tag=$(adb shell getprop ro.product.locale | tr -d '\r')
  echo "$tag"
}

if [ "$(current)" = "$want" ]; then
  echo "The emulator is in $want."
  exit 0
fi
# Right after adbd restarts as root, adb commands can fail for a moment;
# each step is tried again for up to 30 seconds.
again() {
  local attempt
  for attempt in $(seq 1 15); do
    if "$@"; then return 0; fi
    echo "Trying again: $*"
    sleep 2
  done
  "$@"
}
as_root() { [ "$(adb shell id -u 2>/dev/null | tr -d '\r')" = 0 ]; }

echo "The emulator is in '$(current)'; setting $want as root."
adb root || true
sleep 3
again adb wait-for-device
if ! again as_root; then
  echo "::error::adb root did not take."
  exit 1
fi
again adb shell setprop persist.sys.locale "$want"
again adb shell stop
# Android sets this again when it has started.
adb shell setprop sys.boot_completed 0 || true
again adb shell start
for _ in $(seq 1 150); do
  if [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ]; then break; fi
  sleep 2
done
adb shell wm dismiss-keyguard >/dev/null 2>&1 || true
adb shell input keyevent 82 >/dev/null 2>&1 || true
if [ "$(current)" != "$want" ]; then
  echo "::error::The emulator is in '$(current)', not $want."
  exit 1
fi
echo "The emulator is in $want."
