#!/bin/bash
# The three looks as they are on a folding phone, one after another: each home, its options, its ports, a game's page, the
# library, builds and settings, on the cover screen and the inner one, with made-up games and stand-in files under real names
# (their boxes' scans are fetched). Usage: themes_walk.sh <apk> <prefix of the screens' names>. The sizes are the Galaxy Z Fold
# 8's in dp at a density the emulator still takes them at: 475 x 751 folded, 932 x 704 unfolded.
set -u
apk="$1"; as="$2"
source <(sed -n '/^out=/,/^echo "== looks"/p' .github/scripts/looks_smoke.sh | sed '$d')
adb() { timeout 90 "$(type -P adb)" "$@"; }
eval "$(declare -f shot | sed '1s/shot/shoot/')"
shot() { shoot "$as-$1"; }
folded() { adb shell wm density 320; adb shell wm size 950x1502; sleep "${1:-6}"; }
unfolded() { adb shell wm density 320; adb shell wm size 1864x1408; sleep "${1:-6}"; }
upright() { adb shell wm density 320; adb shell wm size 1408x1864; sleep "${1:-6}"; }
sideways() { adb shell wm density 320; adb shell wm size 1502x950; sleep "${1:-6}"; }
back() { adb shell input keyevent BACK; sleep "${1:-2}"; }
look() { $recv look --es look "$1" > /dev/null; sleep "${2:-6}"; }
up() { adb shell input swipe 475 1050 475 $((1050 - ${1:-560})) 260; sleep 3; }
# a drag in steps, from $2 to $3 at $1: a swipe loses its middle when the phone is slow to take the first touch
drag() {
  adb shell "input motionevent DOWN $1 $2; for i in 1 2 3 4 5 6; do input motionevent MOVE $1 \$(( $2 + ($3 - $2) * i / 6 )); done; input motionevent UP $1 $3"
  sleep 3
}
echo "== $as"
python3 .github/scripts/looks_games.py looks-games real
folded 2
adb install -r -g "$apk" | tail -1
adb shell appops set $pkg MANAGE_EXTERNAL_STORAGE allow
adb shell am force-stop $pkg
adb shell rm -rf /sdcard/ROMs /sdcard/covers
adb push looks-games/ROMs /sdcard/ > /dev/null; adb push looks-games/covers /sdcard/ > /dev/null
$recv onboarded > /dev/null; sleep 2
adb shell am force-stop $pkg; adb logcat -c
adb shell am start -W -n $pkg/com.nx.android.MainActivity > /dev/null; sleep 14
$recv scan > /dev/null; sleep 22
$recv art --es dir /sdcard/covers > /dev/null; sleep 30
adb shell am force-stop $pkg; adb shell am start -W -n $pkg/com.nx.android.MainActivity > /dev/null; sleep 12
# what the phone says all along, for the day it goes away in the middle of the walk
("$(type -P adb)" logcat -v time '*:W' > phone.txt 2>/dev/null &)

echo "== shelf"
look shelf 10; shot sh1-home
adb shell input tap 620 520; sleep 4; shot sh2-picked
up; shot sh3-down
adb shell input swipe 475 500 475 1300 200; sleep 2
tap Options; sleep 3; shot sh4-options; back
tap "By console"; sleep 2; shot sh5-orders; tap "Recently played"; sleep 3; shot sh5-recent
tap "Recently played"; sleep 2; tap "By console"; sleep 1
tap Shop; sleep 12; shot sh6-shop
up; shot sh7-shop-down
tap Workshop; sleep 4; shot sh8-workshop
tap Settings; sleep 4; shot sh9-settings; tap Shelf; sleep 3
unfolded; shot sh10-inner
adb shell input swipe 700 1000 700 500 260; sleep 3; shot sh11-inner-down
tap Shop; sleep 8; shot sh12-inner-shop; tap Shelf; sleep 2
upright; shot sh13-inner-upright
sideways; shot sh14-sideways
folded
tap Search; sleep 5; shot sh15-library; back; sleep 1; tap Shelf; sleep 2

echo "== switch 2"
look switch2 10; shot sw1-home
drag 475 1050 630; shot sw2-next
adb shell input keyevent DPAD_DOWN; sleep 2; adb shell input keyevent DPAD_DOWN; sleep 3; shot sw2-pad
for i in 1 2 3; do adb shell input keyevent DPAD_UP; sleep 1; done
tap Options; sleep 3; shot sw3-options; back
tap Ports; sleep 10; shot sw4-ports; back
tap Builds; sleep 4; shot sw5-builds; back
tap Settings; sleep 4; shot sw6-settings; back
tap "Search your games"; sleep 5; shot sw6-search; back; sleep 1; back 1
sideways; shot sw7-sideways
unfolded; shot sw7-inner
tap Ports; sleep 8; shot sw8-inner-ports; back
adb shell cmd uimode night yes; sleep 4; shot sw9-inner-dark
folded; shot sw10-dark
adb shell cmd uimode night no; sleep 2

echo "== spotlight"
look spotlight; shot sp1-home
adb shell input swipe 475 700 475 300 250; sleep 4; shot sp2-next
tap Options; sleep 3; shot sp3-options; back
tap Library; sleep 5; shot sp4-library
tap Ports; sleep 40; shot sp5-ports
up; shot sp6-ports-down
adb shell input tap 300 800; sleep 6; shot sp7-port; back
tap Builds; sleep 4; shot sp8-builds
tap Settings; sleep 4; shot sp9-settings; back; tap Home; sleep 3
unfolded; shot sp10-inner
tap Ports; sleep 10; shot sp11-inner-ports
tap Library; sleep 4; shot sp12-inner-library; tap Home; sleep 2
upright; shot sp13-inner-upright
sideways; shot sp14-sideways
folded

echo "== the launch, in each look"
for l in spotlight shelf switch2; do
  look $l 8; tap Play; sleep 1; shot "go-$l"; sleep 6
  adb shell am force-stop $pkg; adb shell am start -W -n $pkg/com.nx.android.MainActivity > /dev/null; sleep 8
done
echo "-- crashes:"; adb logcat -d -b crash | tail -120
adb get-state > /dev/null 2>&1 || { echo "-- the phone went away; the last it said:"; tail -60 phone.txt; free -m; }
adb shell pidof $pkg || echo "the app is not running"
adb shell wm size reset; adb shell wm density reset
true
