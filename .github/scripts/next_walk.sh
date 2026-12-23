#!/bin/bash
# The rewrite's screens on an emulator, the release build with R8: a folding phone's cover screen and its inner one, with
# made-up games and a few stand-in files under real names, whose boxes' scans are fetched. Screens go into the log (looks_smoke.sh).
set -u
source <(sed -n '/^out=/,/^echo "== looks"/p' .github/scripts/looks_smoke.sh | sed '$d')
adb() { timeout 90 "$(type -P adb)" "$@"; }
echo "== next"
adb install -r -g next.apk | tail -1
adb shell appops set $pkg MANAGE_EXTERNAL_STORAGE allow
python3 .github/scripts/looks_games.py looks-games real
adb shell am force-stop $pkg
adb shell rm -rf /sdcard/ROMs /sdcard/covers
adb push looks-games/ROMs /sdcard/ > /dev/null; adb push looks-games/covers /sdcard/ > /dev/null
$recv onboarded > /dev/null; sleep 2
adb shell am force-stop $pkg; adb logcat -c
adb shell wm size 1248x1972; adb shell wm density 420
adb shell am start -W -n $pkg/com.nx.android.MainActivity > /dev/null; sleep 14
$recv scan > /dev/null; sleep 20
$recv art --es dir /sdcard/covers > /dev/null; sleep 12
# the three looks there were before: they run on the rewritten data layer
$recv look --es look shelf > /dev/null; sleep 20; shot o1-shelf
tap Shop; sleep 25; shot o2-shop
$recv look --es look spotlight > /dev/null; sleep 8; shot o3-spotlight-ports
adb shell input keyevent BACK; sleep 3; shot o4-spotlight
$recv look --es look switch2 > /dev/null; sleep 8; shot o5-switch2
echo "-- library log:"; adb shell cat /sdcard/Marquee/Logs/library.log | tail -25
echo "-- crashes:"; adb logcat -d -b crash | tail -80
adb shell pidof $pkg || echo "the app is not running"
adb shell wm size reset; adb shell wm density reset
true
