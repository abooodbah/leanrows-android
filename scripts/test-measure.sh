#!/usr/bin/env bash
# Checks scripts/measure.sh without an emulator. A stand-in adb answers each
# call with output of the right shape and records the installs and the files
# opened. The builds must take turns with their order flipped every round,
# for the cold starts, for the large files and for Find, so each build is
# timed first in half of the rounds. The table must give each build's
# medians when timed first and when timed second, and Find as a median and
# range of several samples.
#
#   bash scripts/test-measure.sh
set -euo pipefail

here=$(cd "$(dirname "$0")" && pwd)
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
mkdir "$work/bin"

cat > "$work/bin/adb" <<'STUB'
#!/usr/bin/env bash
pkg=io.github.abooodbah.leanrows
calls=$STUB_DIR/calls
# A number that grows by one on every call that asks for it, so times differ.
next() {
  local n
  n=$(( $(cat "$STUB_DIR/$1" 2>/dev/null || echo 0) + 1 ))
  echo "$n" > "$STUB_DIR/$1"
  echo "$n"
}
case "$*" in
  "install "*) echo "install $(basename "${*: -1}" .apk)" >> "$calls" ;;
  *"am start-activity -W -n $pkg.baseline/"*) echo "TotalTime: 600" ;;
  *"am start-activity"*)
    echo "open $(grep -o 'fixtures/[^ ]*' <<<"$*" | sed 's#.*/##')" >> "$calls"
    echo "TotalTime: 800" ;;
  "logcat -d") echo "Fully drawn $pkg/.MainActivity: +1s$((100 + $(next drawn)))ms" ;;
  "logcat -d -s LeanRows:I")
    printf 'I LeanRows: create steps: none\n'
    printf 'I LeanRows: format CSV with COMMA (DETECTED) in UTF8 in 5000 us\n'
    printf 'I LeanRows: indexed 100001 rows in 120 ms\n'
    printf 'I LeanRows: sorted 1000001 rows by column 0 in 900 ms\n'
    printf 'I LeanRows: wrote sheet 0 as 100001 CSV rows in 2500 ms\n'
    printf 'I LeanRows: zoom 110%% applied in 16 ms\n' ;;
  "logcat -d -v epoch -s LeanRows:I LeanRowsMeasure:I")
    n=$(next find)
    printf '1700000000.100 1 1 I LeanRows: find next none in %d ms\n' $((200 + n))
    printf '1700000000.200 1 1 I LeanRows: find previous none in %d ms\n' $((100 + n))
    printf '1700000000.300 1 1 I LeanRows: rows drawn 40 ms after create\n'
    printf '1700000000.300 1 1 I LeanRows: theme applied in 15 ms\n'
    printf '1700000000.400 1 1 I LeanRows: zoom 110%% applied in 16 ms\n'
    printf '1700000000.500 1 1 I LeanRows: sort started\n' ;;
  "logcat -d -v epoch -s LeanRowsMeasure:I") echo "1700000000.000 1 1 I LeanRowsMeasure: mark" ;;
  "shell cat /sdcard/ui.xml")
    printf '<hierarchy>'
    for id in find find_next find_previous header theme settings zoom_in zoom_out zoom_reset; do
      printf '<node resource-id="%s:id/%s" bounds="[0,0][600,100]" />' "$pkg" "$id"
    done
    printf '<node content-desc="Row 5" /></hierarchy>\n' ;;
  "shell dumpsys meminfo $pkg") printf 'TOTAL PSS: 26000 TOTAL RSS: 1\n' ;;
  "shell dumpsys window") echo "mCurrentFocus=Window{1 u0 $pkg/$pkg.MainActivity}" ;;
  "shell dumpsys gfxinfo $pkg") printf 'Total frames rendered: 180\nJanky frames: 120 (66.67%%)\n90th percentile: 73ms\n' ;;
esac
exit 0
STUB
printf '#!/bin/sh\nexit 0\n' > "$work/bin/sleep"
chmod +x "$work/bin/adb" "$work/bin/sleep"
for name in empty base branch; do echo "$name" > "$work/$name.apk"; done

STUB_DIR=$work PATH="$work/bin:$PATH" ROUNDS=2 STARTS_PER_ROUND=1 LARGE_ROUNDS=2 FIND_ROUNDS=2 \
  bash "$here/measure.sh" empty="$work/empty.apk" base="$work/base.apk" branch="$work/branch.apk" \
  > "$work/table.md" 2> "$work/log"

calls=$(tr '\n' ' ' < "$work/calls")
failed=0
expect() {
  if [[ "$calls" != *"$2"* ]]; then
    echo "FAIL: $1"
    failed=1
  fi
}
row() {
  if ! grep -qE "^\| $1 \| [0-9][^|]* \| [0-9][^|]* \|$" "$work/table.md"; then
    echo "FAIL: no row with a number for each build: ${1//\\/}"
    failed=1
  fi
}
# A median with a range that is not a single value, for each build.
spread_row() {
  if ! grep -E "^\| $1 \|" "$work/table.md" |
    awk -F'|' '{ for (i = 3; i <= 4; i++) { if (!match($i, /\(([0-9]+) to ([0-9]+)\)/)) exit 1; split(substr($i, RSTART + 1, RLENGTH - 2), v, " to "); if (v[1] == v[2]) exit 1 } found = 1 } END { exit !found }'; then
    echo "FAIL: no median and range of several samples for each build: ${1//\\/}"
    failed=1
  fi
}

small="open weather-stations.csv"
large="open large-multiline.csv"
files="$small $large open shuffled-1000000.csv open giant-record.csv"
# Cold starts: install, a warm-up start, then one timed start per round.
expect "cold starts: base then branch in round 1, branch then base in round 2" \
  "install base $small $small install branch $small $small install branch $small $small install base $small $small "
# Large files: install, a warm-up start with the small file, then each large file.
expect "large files: base then branch in round 1, branch then base in round 2" \
  "install base $files install branch $files install branch $files install base $files "
# Find: install and open the large file, then Find next and Find previous.
expect "Find: base then branch in round 1, branch then base in round 2" \
  "install base $large install branch $large install branch $large install base $large "
row "The same, timed first in its round \(ms, median of 1\)"
row "The same, timed second in its round \(ms, median of 1\)"
row "large-multiline.csv \(100,001 rows\) drawn, timed first in its round \(ms, median of 1\)"
row "large-multiline.csv \(100,001 rows\) drawn, timed second in its round \(ms, median of 1\)"
spread_row "Find next, no match, large-multiline.csv \(100,001 rows\) \(ms, median and range of 2\)"
spread_row "Find previous, no match, large-multiline.csv \(100,001 rows\) \(ms, median and range of 2\)"

# Each build is timed first in half of the rounds only if they are even.
for name in ROUNDS LARGE_ROUNDS FIND_ROUNDS; do
  if ! grep -qE "^$name=\\\$\\{$name:-[0-9]*[02468]\\}$" "$here/measure.sh"; then
    echo "FAIL: $name does not default to an even number"
    failed=1
  fi
done

if [ "$failed" != 0 ]; then
  echo "Calls: $calls"
  cat "$work/table.md"
  exit 1
fi
echo "measure.sh: builds take turns in a flipped order every round; the table has first and second medians and Find over several samples."
