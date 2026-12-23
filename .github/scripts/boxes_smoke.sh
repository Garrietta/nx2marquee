#!/bin/bash
# The Shelf look's boxes at their real sizes on an emulator: the shelves and the shop on a folding phone's cover screen and
# its inner one. Some stand-in files have real games' names, so that the scans of their boxes are fetched. Screens go into the
# log, as looks_smoke.sh.
set -u
source <(sed -n '/^out=/,/^echo "== looks"/p' .github/scripts/looks_smoke.sh | sed '$d')
echo "== boxes"
# an emulator that goes away must not hold the walk up
adb() { timeout 90 "$(type -P adb)" "$@"; }
python3 .github/scripts/looks_games.py looks-games real
adb shell am force-stop $pkg
adb shell rm -rf /sdcard/ROMs /sdcard/covers
adb push looks-games/ROMs /sdcard/ > /dev/null; adb push looks-games/covers /sdcard/ > /dev/null
$recv onboarded > /dev/null; sleep 2
adb shell am force-stop $pkg; adb logcat -c
adb shell wm size 1248x1972; adb shell wm density 420
adb shell am start -W -n $pkg/com.nx.android.MainActivity > /dev/null; sleep 14
$recv scan > /dev/null; sleep 22
$recv art --es dir /sdcard/covers > /dev/null; sleep 12
$recv look --es look shelf > /dev/null; sleep 3
adb shell am force-stop $pkg; adb shell am start -W -n $pkg/com.nx.android.MainActivity > /dev/null; sleep 25
sleep 10; shot x1-shelf
tap "Pokemon - FireRed Version"; sleep 5; shot x1b-gba-picked
tap "Pokemon - Platinum Version"; sleep 5; shot x1c-nds-picked
tap "Super Mario Galaxy"; sleep 5; shot x1d-wii-picked
for i in 1 2 3 4; do adb shell input swipe 620 1500 620 700 300; sleep 5; shot x2-shelf-down$i; done
adb shell input swipe 620 600 620 1700 150; sleep 1; adb shell input swipe 620 600 620 1700 150; sleep 2
tap "Super Metroid"; sleep 4; shot x3-snes-picked
tap "Pokemon Ultra Sun"; sleep 4; shot x4-3ds-picked
tap "By console"; sleep 1; tap "A to Z"; sleep 3; adb shell input swipe 620 1500 620 700 300; sleep 3; shot x5-az
tap Shop; sleep 40; shot x6-shop
adb shell input swipe 620 1500 620 1440 200; sleep 2; shot x7-shop-nudged
for i in 1 2 3; do adb shell input swipe 620 1500 620 500 300; sleep 9; shot x8-shop-down$i; done
adb shell wm size 2442x1838; sleep 14; shot x9-shop-inner
tap Shelf; sleep 5; shot x10-shelf-inner
tap "Super Metroid"; sleep 4; shot x11-shelf-inner-snes
adb shell wm size 1248x1972; sleep 6
tap Search; sleep 4; adb shell input keyevent 111; sleep 2; shot x12-search
echo "-- library log:"; adb shell cat /sdcard/Marquee/Logs/library.log | tail -15
echo "-- crashes:"; adb logcat -d -b crash | tail -80
adb shell pidof $pkg || echo "the app is not running"
adb shell wm size reset; adb shell wm density reset
true
