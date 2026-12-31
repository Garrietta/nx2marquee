#!/bin/bash
# The game icons of the Spotlight and Switch 2 looks (docs/LOOKS.md, "The icons") on a folding phone: one made-up game for each system the
# app knows, so that every header is seen; pictures of their own for some; the picker, and the move and zoom before a picture is set; then a
# few games under real names, whose covers are scans of boxes. Usage: icons_walk.sh <apk>
set -u
apk="$1"
source <(sed -n '/^out=/,/^echo "== looks"/p' .github/scripts/looks_smoke.sh | sed '$d')
adb() { timeout 90 "$(type -P adb)" "$@"; }
folded() { adb shell wm density 320; adb shell wm size 950x1502; sleep "${1:-6}"; }
unfolded() { adb shell wm density 320; adb shell wm size 1864x1408; sleep "${1:-6}"; }
upright() { adb shell wm density 320; adb shell wm size 1408x1864; sleep "${1:-6}"; }
sideways() { adb shell wm density 320; adb shell wm size 1502x950; sleep "${1:-6}"; }
back() { adb shell input keyevent BACK; sleep "${1:-2}"; }
open() { adb shell am start -W -n $pkg/com.nx.android.MainActivity > /dev/null; }
look() { open; $recv look --es look "$1" > /dev/null; sleep "${2:-6}"; }
games() {   # <the set>
  python3 .github/scripts/looks_games.py "games-$1" "$1"
  adb shell am force-stop $pkg
  adb shell rm -rf /sdcard/ROMs /sdcard/covers /sdcard/icons
  adb push "games-$1/ROMs" /sdcard/ > /dev/null; adb push "games-$1/covers" /sdcard/ > /dev/null
  [ -d "games-$1/icons" ] && adb push "games-$1/icons" /sdcard/ > /dev/null
  open; sleep 12; $recv scan > /dev/null; sleep 20
  $recv art --es dir /sdcard/covers > /dev/null; sleep "$2"
  adb shell am force-stop $pkg; open; sleep 12
}
folded 2
adb install -r -g "$apk" | tail -1
adb shell appops set $pkg MANAGE_EXTERNAL_STORAGE allow
$recv onboarded > /dev/null; sleep 2; adb logcat -c

echo "== every system"
games systems 30
look switch2 8; shot ic1-switch2
look spotlight 8; shot ic2-spotlight
tap Library; sleep 5; shot ic3-library; tap Home; sleep 2
unfolded; shot ic4-inner
tap Library; sleep 6; shot ic5-inner-library
for n in 1 2 3; do adb shell input swipe 900 1100 900 330 700; sleep 4; shot "ic6-inner-library-$n"; done
tap Home; sleep 2; upright; shot ic7-upright; sideways; shot ic8-sideways; folded

echo "== pictures of their own"
$recv icons --es dir /sdcard/icons > /dev/null; sleep 6
shot ic9-spotlight-own
look switch2 8; shot ic10-switch2-own
unfolded; shot ic11-inner; adb shell cmd uimode night yes; sleep 4; shot ic12-inner-dark; adb shell cmd uimode night no; folded
$recv tiles --es tiles box > /dev/null; sleep 4; shot ic13-upright-tiles; $recv tiles --es tiles icon > /dev/null; sleep 2

echo "== the picker"
tap Options; sleep 3; shot ic14-options
tap "Change icon"; sleep 20; shot ic15-picker
tap "Now · adjust"; sleep 4; shot ic16-frame
# a finger moves it, the slider zooms it
adb shell input swipe 470 700 330 640 600; sleep 1; adb shell input swipe 220 1226 420 1226 500; sleep 2; shot ic17-framed
tap "Use this icon"; sleep 5; shot ic18-set
adb shell am force-stop $pkg; open; sleep 10; shot ic19-started-again
tap Options; sleep 3; tap "Change icon"; sleep 6; tap "Automatic icon"; sleep 5; shot ic20-automatic
tap Options; sleep 3; tap "Change icon"; sleep 5; tap "Box art"; sleep 14; shot ic21-box-art; back 3
tap Options; sleep 3; tap Details; sleep 4; shot ic22-details; back 3
tap Play; sleep 1; shot ic23-launch; sleep 6
adb shell am force-stop $pkg; open; sleep 8

echo "== the shelf keeps its boxes"
look shelf 10; shot ic24-shelf
tap Options; sleep 3; shot ic25-shelf-options; tap "Change box art"; sleep 14; shot ic26-shelf-picker; back 3

echo "== scans of real boxes"
games real 60
look switch2 10; shot ic30-real-switch2
for n in 1 2; do adb shell input swipe 475 1050 475 500 500; sleep 4; shot "ic31-real-switch2-$n"; done
look spotlight 10; shot ic32-real-spotlight
adb shell input swipe 475 700 475 300 250; sleep 4; shot ic33-real-next
tap Library; sleep 8; shot ic34-real-library
unfolded; sleep 4; shot ic35-real-inner-library; tap Home; sleep 5; shot ic36-real-inner; folded
echo "-- what the library says:"; adb shell tail -30 /sdcard/Marquee/Logs/library.log
echo "-- crashes:"; adb logcat -d -b crash | tail -120
adb shell pidof $pkg || echo "the app is not running"
adb shell wm size reset; adb shell wm density reset
true
