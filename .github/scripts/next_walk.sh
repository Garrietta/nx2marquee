#!/bin/bash
# The rewrite's screens on an emulator, the release build with R8: a folding phone's cover screen and its inner one, with made-up
# games, a few stand-in files under real names, whose boxes' scans are fetched, and a stand-in RomM server to get games from
# (fake_romm.py). Screens go into the log (looks_smoke.sh). The sizes are the Galaxy Z Fold 8's in dp, at a density at which the
# emulator still takes them: 475 x 751 folded, 932 x 704 unfolded.
set -u
source <(sed -n '/^out=/,/^echo "== looks"/p' .github/scripts/looks_smoke.sh | sed '$d')
adb() { timeout 90 "$(type -P adb)" "$@"; }
folded() { adb shell wm density 320; adb shell wm size 950x1502; sleep "${1:-6}"; }
unfolded() { adb shell wm density 320; adb shell wm size 1864x1408; sleep "${1:-6}"; }
# taps the first thing whose words begin with $1 (a stop on the spine says its count too)
stop() {
  rm -f "$out/ui.xml"; adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1; adb pull /sdcard/ui.xml "$out/ui.xml" > /dev/null 2>&1
  at=$(python3 - "$out/ui.xml" "$1" <<'PY'
import re, sys
try: t = open(sys.argv[1], encoding="utf-8").read()
except OSError: t = ""
for node in re.findall(r"<node [^>]*>", t):
    if re.search('content-desc="' + re.escape(sys.argv[2]), node):
        a, b, c, d = map(int, re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', node).groups())
        print((a + c) // 2, (b + d) // 2); break
PY
)
  echo "stop '$1': ${at:-not found}"
  [ -n "$at" ] && adb shell input tap $at
}
# the stick of the folded phone: slid by $1 across and $2 down (a game is 54 px, a shelf 87), pushed when both are 0
stick() { if [ "$1$2" = 00 ]; then adb shell input tap 475 1326; else adb shell input swipe 475 1326 $((475 + $1)) $((1326 + $2)) 260; fi; sleep 1.4; }
echo "== next"
python3 .github/scripts/looks_games.py looks-games real
python3 .github/scripts/looks_games.py romm-games server
python3 .github/scripts/fake_romm.py 8099 romm-games/covers > romm.log 2>&1 &
folded 2
adb install -r -g next.apk | tail -1
adb shell appops set $pkg MANAGE_EXTERNAL_STORAGE allow
adb shell am force-stop $pkg
adb shell rm -rf /sdcard/ROMs /sdcard/covers
$recv onboarded > /dev/null; sleep 2
$recv light --es light day > /dev/null; sleep 2
adb shell am force-stop $pkg; adb logcat -c
# nothing on the phone yet
adb shell am start -W -n $pkg/com.nx.android.MainActivity > /dev/null; sleep 16; shot h0-empty
adb push looks-games/ROMs /sdcard/ > /dev/null; adb push looks-games/covers /sdcard/ > /dev/null
$recv scan > /dev/null; sleep 20
$recv art --es dir /sdcard/covers > /dev/null; sleep 25; shot h1-day
stick 64 0; stick 0 104; stick 64 0; stick 118 0; sleep 1; shot h2-stick
$recv light --es light night > /dev/null; sleep 3; shot h3-night
tap "Turn over"; sleep 3; shot h4-back
adb shell input keyevent BACK; sleep 1
tap Find; sleep 3; shot h5-find
tap "MNO"; sleep 1; tap "GHI"; sleep 2; shot h6-found
adb shell input keyevent BACK; sleep 2
# a game from the server: dark, pushed, filling, then lit and playing
$recv server --es url http://10.0.2.2:8099 > /dev/null; sleep 12
stop "One step, "; sleep 5; shot s1-step
stick 0 0; sleep 2; shot s2-coming
stop "Ready, "; sleep 2; stop "Coming, "; sleep 1; shot s3-coming
sleep 10; shot s4-ready
stop "All, "; sleep 14; shot h8-all
stick 0 104; stick 64 0; sleep 8; tap "Turn over"; sleep 3; shot h9-needs
adb shell input keyevent BACK; sleep 1
tap "Workbench"; sleep 3; shot h10-bench
tap "Settings"; sleep 4; shot h11-settings
adb shell input keyevent BACK; sleep 1; tap "The shop"; sleep 14; shot h12-shop
adb shell input keyevent BACK; sleep 1; tap "Builds"; sleep 4; shot h13-builds
adb shell input keyevent BACK; sleep 1; adb shell input keyevent BACK; sleep 2; shot h14-home
unfolded; shot u1-night
$recv light --es light day > /dev/null; sleep 3
stop "Ready, "; sleep 4; shot u2-day
tap "Turn over"; sleep 3; shot u3-back; tap "Turn back"; sleep 1
tap Find; sleep 2; tap "PQRS"; sleep 3; shot u4-find
adb shell input keyevent BACK; sleep 2; tap "Workbench"; sleep 3; shot u5-bench
tap "Left hand"; sleep 1; adb shell input keyevent BACK; sleep 3; shot u6-left
tap "Workbench"; sleep 2; tap "Right hand"; sleep 1; adb shell input keyevent BACK; sleep 1
folded
# a gamepad's buttons
adb shell input gamepad keyevent KEYCODE_DPAD_RIGHT; sleep 1; adb shell input gamepad keyevent KEYCODE_DPAD_DOWN; sleep 1; adb shell input gamepad keyevent KEYCODE_DPAD_RIGHT; sleep 3; shot h15-pad
# the three looks there were before run on the same data and the same way back
$recv look --es look shelf > /dev/null; sleep 12; shot o1-shelf
$recv look --es look spotlight > /dev/null; sleep 8; shot o3-spotlight
$recv look --es look switch2 > /dev/null; sleep 8; shot o5-switch2
$recv look --es look handheld > /dev/null; sleep 5
# a game that starts: the colour runs out from under the thumb, and goes when the start is refused
stop "Now"; sleep 2; adb shell input tap 475 1326; sleep 0.4; shot h16-flood; sleep 4; shot h17-after
echo "-- the server was asked:"; sort romm.log | uniq -c | sort -rn | head -12
echo "-- library log:"; adb shell cat /sdcard/Marquee/Logs/library.log | tail -25
echo "-- crashes:"; adb logcat -d -b crash | tail -120
adb shell pidof $pkg || echo "the app is not running"
adb shell wm size reset; adb shell wm density reset
true
