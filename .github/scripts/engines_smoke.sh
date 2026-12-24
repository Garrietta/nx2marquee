#!/bin/bash
# The engines in the app at work, on an Android that runs their arm64 code itself (.github/workflows/fork-engines.yml): a free 3DS
# game is built from its page, played, and its screens are looked at. Usage: engines_smoke.sh <apk> <folder of games>
# Screens go into the log, as looks_smoke.sh.
set -u
apk="$1"; games="$2"
source <(sed -n '/^out=/,/^echo "== looks"/p' .github/scripts/looks_smoke.sh | sed '$d')
adb() { timeout 120 "$(type -P adb)" "$@"; }
data=/data/data/$pkg/files
home() { adb shell am start -W -n $pkg/com.nx.android.MainActivity > /dev/null; sleep "${1:-5}"; }
# a game's page, from the library
page() { home 3; tap Home; sleep 2; tap Library; sleep 5; tap "$1"; sleep 5; }
echo "== phone"
adb shell getprop ro.product.cpu.abilist; adb shell getprop ro.build.version.release; adb shell cat /proc/meminfo | head -2; adb shell df -h /data | tail -1
adb shell wm size 1502x950; adb shell wm density 320; adb shell settings put system accelerometer_rotation 0
timeout 600 "$(type -P adb)" install -r -g "$apk" || exit 1
adb shell appops set $pkg MANAGE_EXTERNAL_STORAGE allow
adb shell mkdir -p /sdcard/ROMs/3ds
adb push "$games/emberclutch.cia" /sdcard/ROMs/3ds/Emberclutch.cia > /dev/null
adb shell am start -W -n $pkg/com.nx.android.MainActivity > /dev/null; sleep 12
$recv onboarded > /dev/null; sleep 2; adb shell am force-stop $pkg; adb logcat -c; home 12
$recv scan > /dev/null; sleep 15
echo "== 3ds"
real=/storage/emulated/0/ROMs/3ds/Emberclutch.cia
page Emberclutch; shot e1-page
adb shell input swipe 900 800 900 200 300; sleep 3; shot e2-page-down
$recv n3ds-build --es path "$real" > /dev/null; sleep 8; shot e3-building
for i in $(seq 1 180); do
  jobs=$(adb shell "cat $data/pocket/builds/*.run $data/pocket/builds/*.job $data/pocket/builds/*.err 2>/dev/null" | tr -d '\r')
  [ $((i % 6)) = 1 ] && echo "$(date +%T) $(echo "$jobs" | cut -c1-300)"
  [ -z "$jobs" ] && break
  echo "$jobs" | grep -q '"code":"[a-z]' && break
  [ "$i" = 30 ] && { home 3; shot e4-home-while-building; }
  sleep 10
done
echo "-- the queue at the end: $(adb shell "ls -la $data/pocket/builds" | tail -3)"
echo "-- build log:"; adb shell "tail -40 /sdcard/Marquee/Logs/3ds-build.log" | cut -c1-240
echo "-- the build:"; adb shell "ls -la $data/pocket/home $data/pocket/home/roms $data/pocket/home/games/* $data/pocket/code; du -sh $data/pocket/*; cat $data/pocket/config/settings.toml"
page Emberclutch; shot e5-built
adb shell input swipe 900 800 900 200 300; sleep 3; shot e6-built-down
$recv n3ds-play --es path "$real" > /dev/null; sleep 25; shot e7-game-start
sleep 40; shot e8-game
adb shell input keyevent BUTTON_A; sleep 8; shot e9-game-a
adb shell input keyevent BUTTON_START; sleep 8; shot e10-game-start-key
adb shell wm size 1864x1408; sleep 12; shot e11-game-unfolded
adb shell wm size 1502x950; sleep 8
echo "-- processes:"; adb shell ps -A | grep -i marquee
echo "-- game log:"; adb shell "tail -60 /sdcard/Marquee/3DS/saves/*/log.txt" | cut -c1-240
adb shell input keyevent BACK; sleep 5; shot e12-back
echo "-- library log:"; adb shell "tail -30 /sdcard/Marquee/Logs/library.log"
echo "-- crashes:"; adb logcat -d -b crash | tail -80
echo "-- engine:"; adb logcat -d | grep -iE "pocketnative|pocket native|zakuro|linker  *:|DEBUG  *:" | tail -80 | cut -c1-260
adb shell pidof $pkg || echo "the app is not running"
true
