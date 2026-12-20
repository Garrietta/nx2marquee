#!/bin/bash
# The built-in player on an emulator (the Android app workflow's smoke job): installs the build, starts the player on a
# small test file for each of a few systems through the shell-only test entry (RetroTest, DUMP-guarded), and keeps
# the log of every start. An x86_64 image runs the app's arm64 code through Android's ARM translation.
set -u
out=player-smoke
mkdir -p "$out"
pkg=com.nx.arm.marquee
adb wait-for-device
adb shell 'while [ "$(getprop sys.boot_completed)" != 1 ]; do sleep 2; done'
adb shell getprop ro.product.cpu.abilist > "$out/abilist.txt"
echo "installing..."
adb install -r -g marquee.apk > "$out/install.txt" 2>&1; cat "$out/install.txt"
adb shell appops set $pkg MANAGE_EXTERNAL_STORAGE allow
adb shell mkdir -p /sdcard/ROMs/gba /sdcard/ROMs/nds /sdcard/ROMs/nes
# test files: not games (the cores reject them), enough to reach the core's load
head -c 4096 /dev/urandom > t.gba; adb push t.gba /sdcard/ROMs/gba/test.gba
head -c 4096 /dev/urandom > t.nds; adb push t.nds /sdcard/ROMs/nds/test.nds
head -c 4096 /dev/urandom > t.nes; adb push t.nes /sdcard/ROMs/nes/test.nes
for sys in gba nds nes; do
  case $sys in gba) f=/sdcard/ROMs/gba/test.gba ;; nds) f=/sdcard/ROMs/nds/test.nds ;; nes) f=/sdcard/ROMs/nes/test.nes ;; esac
  adb logcat -c
  adb shell am force-stop $pkg
  echo "== $sys"
  adb shell am start -W -n $pkg/com.nx.android.feature.player.RetroTest --es path "$f" --es system $sys --es title "Smoke $sys" | tee "$out/start-$sys.txt"
  sleep 20
  adb shell screencap -p /sdcard/s.png && adb pull /sdcard/s.png "$out/screen-$sys.png" > /dev/null
  adb shell dumpsys activity activities | grep -E "mResumedActivity|topResumedActivity|ResumedActivity" > "$out/top-$sys.txt"
  adb shell pidof $pkg:retro > "$out/pid-$sys.txt"
  adb logcat -d -v threadtime > "$out/logcat-$sys.txt"
  grep -E "FATAL|AndroidRuntime|MarqueePlayer|libretrodroid|RetroActivity|Exception|Error" "$out/logcat-$sys.txt" | head -80
done
adb shell ls -la /sdcard/Marquee/Logs > "$out/marquee-logs.txt" 2>&1
adb pull /sdcard/Marquee/Logs "$out/Logs" > /dev/null 2>&1 || true
true
