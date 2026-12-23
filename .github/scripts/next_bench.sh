#!/bin/bash
# The rewrite measured beside the build it replaces, on one emulator with the same made-up library of a few hundred games:
# cold starts (Android's own time to the first frame), the frames of a scroll through the home, and the memory held on screen and
# after the app left it. An emulator is slower than a phone, both builds by as much: the difference between them is what counts.
set -u
pkg=com.nx.arm.marquee
recv="adb shell am broadcast -n $pkg/com.nx.android.data.catalog.LibraryTestReceiver --es do"
adb() { timeout 120 "$(type -P adb)" "$@"; }
python3 .github/scripts/looks_games.py looks-games many
adb shell rm -rf /sdcard/ROMs /sdcard/covers
adb push looks-games/ROMs /sdcard/ > /dev/null; adb push looks-games/covers /sdcard/ > /dev/null
adb shell wm size 1248x1972; adb shell wm density 420
start() { adb shell am start -W -n $pkg/com.nx.android.MainActivity | tr -d '\r' | sed -n 's/^TotalTime: //p'; }
middle() { sort -n | awk '{a[NR]=$1} END {print (NR%2 ? a[(NR+1)/2] : (a[NR/2]+a[NR/2+1])/2)}'; }
# the total, and what it is made of; what counts is what the app still uses, so the garbage goes first (signal 10: collect), and
# the middle of three readings is taken
adb root > /dev/null; sleep 4; adb wait-for-device
once() { adb shell dumpsys meminfo $pkg | tr -d '\r' | awk '/App Summary/ {on=1} on && /(Java Heap|Native Heap|Code|Graphics|Private Other|System):/ {n=$0; sub(/:.*/, "", n); gsub(/^ +/, "", n); v=$0; sub(/^[^:]*: */, "", v); split(v, a, " "); parts=parts " " n " " a[1] ","} /TOTAL PSS:/ {print $3 " =" parts; exit}'; }
pss() { for i in 1 2 3; do adb shell "kill -10 \$(pidof $pkg)"; sleep 3; once; done | sort -n | sed -n 2p; }
measure() {
  local which=$1; shift
  echo "== $which, $1"
  adb uninstall $pkg > /dev/null 2>&1
  adb install -r -g "$which.apk" | tail -1
  adb shell appops set $pkg MANAGE_EXTERNAL_STORAGE allow
  $recv onboarded > /dev/null; sleep 2; adb shell am force-stop $pkg
  start > /dev/null; sleep 12
  $recv scan > /dev/null; sleep 25
  $recv art --es dir /sdcard/covers > /dev/null; sleep 25
  $recv look --es look "$1" > /dev/null; sleep 6
  start > /dev/null; sleep 15
  adb shell am force-stop $pkg; sleep 2
  # as Android itself leaves an app that has been used for a while: compiled by the profile it came with
  adb shell cmd package compile -f -m speed-profile $pkg | tail -1
  local all=()
  for i in $(seq 1 12); do all+=("$(start)"); sleep 5; adb shell am force-stop $pkg; sleep 2; done
  echo "$which $1 cold starts, ms: ${all[*]}"
  echo "$which $1 cold start, middle of ${#all[@]}: $(printf '%s\n' "${all[@]}" | middle) ms"
  start > /dev/null; sleep 12
  adb shell dumpsys gfxinfo $pkg reset > /dev/null
  for i in 1 2 3 4 5 6; do adb shell input swipe 620 1300 620 500 180; sleep 1; done
  for i in 1 2 3 4 5 6; do adb shell input swipe 620 500 620 1300 180; sleep 1; done
  adb shell dumpsys gfxinfo $pkg framestats | tr -d '\r' > frames.txt
  python3 - "$which $1" <<'PY'
# what the main thread spends on a frame, from the input to the moment the frame is handed to the renderer (ms)
import sys
rows, head = [], None
for line in open("frames.txt"):
    cells = line.strip().split(",")
    if line.startswith("Flags,"): head = cells
    elif head and len(cells) >= len(head) - 1 and cells[0].isdigit(): rows.append(dict(zip(head, cells)))
ms = sorted((int(r["SyncQueued"]) - int(r["HandleInputStart"])) / 1e6 for r in rows if r.get("Flags") == "0" and int(r["SyncQueued"]) > int(r["HandleInputStart"]) > 0)
if ms:
    at = lambda q: ms[min(len(ms) - 1, int(len(ms) * q))]
    print(f"{sys.argv[1]} main thread per frame: {len(ms)} frames, middle {at(.5):.1f} ms, 90% {at(.9):.1f} ms, 99% {at(.99):.1f} ms, over 8.3 ms {100 * sum(m > 8.3 for m in ms) // len(ms)}%")
else: print(f"{sys.argv[1]} main thread per frame: no frames read")
PY
  echo "$which $1 on screen, as it stands, KB: $(once)"
  echo "$which $1 on screen, KB: $(pss)"
  adb shell input keyevent HOME; sleep 6
  echo "$which $1 left the screen, KB: $(pss)"
  # back to the app, as after a game: how long the main thread was held
  adb logcat -c; start > /dev/null; sleep 4
  adb logcat -d | grep -E "Choreographer.*Skipped|Davey" | grep -v ":play\|:retro" | tail -5 | sed "s/^/$which return: /"
  adb shell cat /sdcard/Marquee/Logs/library.log | grep "cold start" | tail -5 | sed "s/^/$which $1: /"
  adb shell cat /sdcard/Marquee/Logs/library.log | tail -4 | sed "s/^/$which log: /"
  adb logcat -d -b crash | tail -20
}
measure base shelf
measure next shelf
measure base spotlight
measure next spotlight
measure base switch2
measure next switch2
adb shell wm size reset; adb shell wm density reset
true
