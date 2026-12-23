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
adb shell wm size 1248x1972; adb shell wm density 420
$recv onboarded > /dev/null; sleep 2
adb shell am force-stop $pkg; adb logcat -c
# nothing on the phone yet
adb shell am start -W -n $pkg/com.nx.android.MainActivity > /dev/null; sleep 16; shot h0-empty
adb push looks-games/ROMs /sdcard/ > /dev/null; adb push looks-games/covers /sdcard/ > /dev/null
$recv scan > /dev/null; sleep 20
$recv art --es dir /sdcard/covers > /dev/null; sleep 12
$recv light --es light day > /dev/null; sleep 18; shot h1-day
# the stick: slid right for a game, down for a shelf (a drag far out would run on)
stick() { adb shell input swipe 624 1665 $((624 + $1)) $((1665 + $2)) ${3:-160}; sleep 1.2; }
stick 80 0; stick 0 130; stick 80 0; stick 150 0; sleep 1; shot h2-stick
$recv light --es light night > /dev/null; sleep 3; shot h3-night
tap "Turn over"; sleep 3; shot h4-back
adb shell input keyevent BACK; sleep 1
tap Find; sleep 3; shot h5-find
tap "MNO"; sleep 1; tap "GHI"; sleep 2; shot h6-found
adb shell input keyevent BACK; sleep 2
tap "One step"; sleep 6; shot h7-step
tap "All"; sleep 14; shot h8-all
stick 0 130; stick 80 0; sleep 8; tap "Turn over"; sleep 3; shot h9-needs
adb shell input keyevent BACK; sleep 1
tap "Workbench"; sleep 3; shot h10-bench
tap "Settings"; sleep 4; shot h11-settings
adb shell input keyevent BACK; sleep 1; tap "The shop"; sleep 14; shot h12-shop
adb shell input keyevent BACK; sleep 1; tap "Builds"; sleep 4; shot h13-builds
adb shell input keyevent BACK; sleep 1; adb shell input keyevent BACK; sleep 2; shot h14-home
# unfolded
adb shell wm size 2448x1848; sleep 8; shot u1-night
$recv light --es light day > /dev/null; sleep 3
tap "Ready"; sleep 4; shot u2-day
tap "Turn over"; sleep 3; shot u3-back; tap "Turn back"; sleep 1
tap Find; sleep 2; tap "PQRS"; sleep 3; shot u4-find
adb shell input keyevent BACK; sleep 2; tap "Workbench"; sleep 3; shot u5-bench
adb shell input keyevent BACK; sleep 2
# a gamepad's buttons
adb shell wm size 1248x1972; sleep 6
adb shell input gamepad keyevent KEYCODE_DPAD_RIGHT; sleep 1; adb shell input gamepad keyevent KEYCODE_BUTTON_R1; sleep 3; shot h15-pad
# the three looks there were before run on the same data and the same way back
$recv look --es look shelf > /dev/null; sleep 12; shot o1-shelf
$recv look --es look spotlight > /dev/null; sleep 8; shot o3-spotlight
$recv look --es look switch2 > /dev/null; sleep 8; shot o5-switch2
$recv look --es look handheld > /dev/null; sleep 5
# a game that starts: the colour runs out from under the thumb
tap "Now"; sleep 2; adb shell input tap 624 1665; sleep 0.4; shot h16-flood
echo "-- library log:"; adb shell cat /sdcard/Marquee/Logs/library.log | tail -25
echo "-- crashes:"; adb logcat -d -b crash | tail -120
adb shell pidof $pkg || echo "the app is not running"
adb shell wm size reset; adb shell wm density reset
true
