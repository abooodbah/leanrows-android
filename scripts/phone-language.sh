#!/usr/bin/env bash
# Puts the running emulator in the language $1 (a tag such as ja-JP) and
# waits until Android is up again. The emulator was started with
# -change-locale, which sets the language on its first boot; when that did
# not take, the language is set as root and Android restarts. Needs an AOSP
# image, where adb root works.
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
echo "The emulator is in '$(current)'; setting $want as root."
adb root >/dev/null
sleep 3
adb wait-for-device
adb shell setprop persist.sys.locale "$want"
adb shell stop
adb shell setprop sys.boot_completed 0
adb shell start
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
