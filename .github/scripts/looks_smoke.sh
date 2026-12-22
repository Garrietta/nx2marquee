#!/bin/bash
# The Spotlight and Shelf looks on an emulator: made-up games with drawn covers (looks_games.py), each look's home, its
# Ports page and its other pages on a folding phone's cover screen and its inner one. Every screen goes into the log as
# a small JPEG between markers (the job's artifacts cannot be downloaded everywhere).
set -u
out=player-smoke
mkdir -p "$out"
pkg=com.nx.arm.marquee
recv="adb shell am broadcast -n $pkg/com.nx.android.data.catalog.LibraryTestReceiver --es do"
shot() {
  adb shell screencap -p /sdcard/s.png && adb pull /sdcard/s.png "$out/$1.png" > /dev/null
  python3 - "$out/$1.png" "$out/$1.jpg" <<'PY' && {
import sys
from PIL import Image
im = Image.open(sys.argv[1]).convert("RGB")
w = 620 if im.width < im.height else 860
im.resize((w, round(im.height * w / im.width)), Image.LANCZOS).save(sys.argv[2], quality=74)
PY
    echo "-- $1.jpg base64 begin"; base64 -w 0 "$out/$1.jpg"; echo; echo "-- $1.jpg base64 end"; }
}
# taps what carries the words $1 (its text or its description); $2: "long" for a long press
tap() {
  rm -f "$out/ui.xml"; adb shell rm -f /sdcard/ui.xml
  adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1; adb pull /sdcard/ui.xml "$out/ui.xml" > /dev/null 2>&1
  at=$(python3 - "$out/ui.xml" "$1" <<'PY'
import re, sys
try: t = open(sys.argv[1], encoding="utf-8").read()
except OSError: t = ""
for node in re.findall(r"<node [^>]*>", t):
    if any(re.search(k + '="' + re.escape(sys.argv[2]) + '"', node) for k in ("text", "content-desc")):
        a, b, c, d = map(int, re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', node).groups())
        print((a + c) // 2, (b + d) // 2); break
PY
)
  echo "tap '$1': ${at:-not found}"
  [ -z "$at" ] && return
  if [ "${2:-}" = long ]; then adb shell input swipe $at $at 900; else adb shell input tap $at; fi
}
echo "== looks"
python3 .github/scripts/looks_games.py looks-games
adb shell am force-stop $pkg
adb shell rm -rf /sdcard/ROMs /sdcard/covers
adb push looks-games/ROMs /sdcard/ > /dev/null
adb push looks-games/covers /sdcard/ > /dev/null
$recv onboarded > /dev/null; sleep 2
adb shell am force-stop $pkg
adb logcat -c
adb shell wm size 1248x1972; adb shell wm density 420
adb shell am start -W -n $pkg/com.nx.android.MainActivity > /dev/null
sleep 14
$recv scan > /dev/null; sleep 22
$recv art --es dir /sdcard/covers > /dev/null; sleep 16
# started again: the home as the player finds it
adb shell am force-stop $pkg; adb shell am start -W -n $pkg/com.nx.android.MainActivity > /dev/null
sleep 12
shot a1-spotlight-cover
adb shell input swipe 620 900 620 500 250; sleep 3
shot a2-spotlight-cover-next
tap Library; sleep 4; shot a3-spotlight-library
tap Ports; sleep 45; shot a4-spotlight-ports
adb shell input swipe 600 1500 600 500 300; sleep 10; shot a5-spotlight-ports-down
adb shell input tap 330 1100; sleep 5; shot a6-spotlight-ports-game
adb shell input keyevent BACK; sleep 1
tap Builds; sleep 4; shot a7-spotlight-builds
tap Settings; sleep 3; tap Look; sleep 3; shot a8-look-settings
tap Home; sleep 3
adb shell wm size 2442x1838; sleep 8; shot a9-spotlight-inner
tap Ports; sleep 12; shot a10-spotlight-ports-inner
tap Home; sleep 2
adb shell wm size 1838x2442; sleep 8; shot a11-spotlight-inner-upright
$recv look --es look shelf > /dev/null; sleep 4; shot b9-shelf-inner-upright
adb shell wm size 2442x1838; sleep 8; shot b1-shelf-inner
tap "A to Z"; sleep 3; shot b2-shelf-inner-az
tap "By console"; sleep 1; adb shell input swipe 500 1300 500 700 300; sleep 3; shot b2b-shelf-inner-down
tap Shop; sleep 14; shot b3-shop-inner
tap Shelf; sleep 2
adb shell wm size 1248x1972; sleep 8; shot b4-shelf-cover
tap "Night Rally 98"; sleep 3; shot b5-shelf-cover-picked
adb shell input swipe 600 1400 600 700 300; sleep 3; shot b6-shelf-cover-down
tap Shop; sleep 12; shot b7-shop-cover
tap Workshop; sleep 3; shot b8-workshop-cover
tap Settings; sleep 3; tap Look; sleep 3; shot b10-shelf-settings
tap Shelf; sleep 2
tap More; sleep 2; shot b11-shelf-menu
adb shell input keyevent BACK; sleep 1
adb shell wm size 1972x1248; sleep 8; shot b12-shelf-cover-side
$recv look --es look spotlight > /dev/null; sleep 5; shot a12-spotlight-cover-side
$recv look --es look switch2 > /dev/null; sleep 4; shot c1-switch2-cover-side
adb shell wm size 1248x1972; sleep 7; shot c2-switch2-cover
$recv look --es look spotlight > /dev/null; sleep 2
echo "-- crashes:"; adb logcat -d -b crash | tail -80
adb shell pidof $pkg || echo "the app is not running"
adb shell wm size reset; adb shell wm density reset
true
