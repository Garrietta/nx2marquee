#!/bin/bash
# Which of the shelf's parts the emulator's graphics do not survive.
set -u
source <(sed -n '/^out=/,/^echo "== looks"/p' .github/scripts/looks_smoke.sh | sed '$d')
adb() { timeout 60 "$(type -P adb)" "$@"; }
alive() { [ "$(adb shell echo yes 2>/dev/null | tr -d '\r')" = yes ]; }
revive() {
  pkill -9 -f qemu-system; sleep 2
  rm -f ~/.android/avd/test.avd/*.lock ~/.android/avd/test.avd/*/*.lock 2>/dev/null
  ("$ANDROID_HOME/emulator/emulator" -port 5554 -avd test -no-window -gpu "${GPU:-swiftshader_indirect}" -noaudio -no-boot-anim -no-snapshot > emu.txt 2>&1 &)
  for i in $(seq 1 90); do [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && break; sleep 2; done
  sleep 10; adb shell input keyevent 82; adb shell settings put global animator_duration_scale 0.0; folded
}
folded() { adb shell wm density 320; adb shell wm size 950x1502; sleep 3; }
seen=0
try() { # $1: what is cut
  alive || revive
  echo "$1" > cut.txt; adb push cut.txt /sdcard/cut.txt > /dev/null
  adb shell am force-stop $pkg; adb shell sync; adb logcat -c
  adb shell am start -W -n $pkg/com.nx.android.MainActivity > /dev/null; sleep 11
  if alive && adb shell pidof $pkg > /dev/null; then echo "LIVES without: ${1:-nothing}"; seen=$((seen+1)); shot "cut-$seen"
  else echo "DIES  without: ${1:-nothing}"; sudo dmesg | tail -4; tail -5 emu.txt 2>/dev/null; fi
}
all="board wood glow wall plank lamp drawer brass lacquer knob chip light stand shade turn tilt"
less() { local r=""; for p in $all; do case " $* " in *" $p "*) ;; *) r="$r $p";; esac; done; echo $r; }
python3 .github/scripts/looks_games.py looks-games real
folded
adb install -r -g marquee.apk | tail -1
adb shell appops set $pkg MANAGE_EXTERNAL_STORAGE allow
adb push looks-games/ROMs /sdcard/ > /dev/null; adb push looks-games/covers /sdcard/ > /dev/null
echo "$all" > cut.txt; adb push cut.txt /sdcard/cut.txt > /dev/null
$recv onboarded > /dev/null; sleep 2
adb shell am force-stop $pkg
adb shell am start -W -n $pkg/com.nx.android.MainActivity > /dev/null; sleep 14
$recv scan > /dev/null; sleep 20
$recv art --es dir /sdcard/covers > /dev/null; sleep 25
$recv look --es look shelf > /dev/null; sleep 8; adb shell sync; sleep 2
try "$all"
try "$all picked rows"
try ""
try "board"
try "wood"
try "repeat"
try "mirror"
try "glow"
try "light"
try "stand"
try "shade"
try "turn"
try "tilt"
echo "== one part at a time"
for part in "board wood plank" "board wood drawer" "board wood chip" "glow lamp" "glow knob" light stand "stand shade" brass lacquer wall turn tilt; do try "$(less $part)"; done
echo "== the pieces of the page"
try "rows"
try "picked"
echo "== the other graphics"
adb emu kill > /dev/null 2>&1; sleep 5; GPU=swangle_indirect revive; grep -i "Graphics Adapter\|gpu" emu.txt | tail -3
try ""
sudo dmesg | grep -i "segfault\|oom\|trap" | tail -20
true
