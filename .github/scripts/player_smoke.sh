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
# test programs written here (no game): an NES and a GBA one that each paint the screen red and loop, so a start
# that works shows red; the DS file is noise (the core's own handling of a bad file)
python3 - <<'PY'
import struct
# NES: NROM, 16 KB PRG + 8 KB CHR; palette 0 = red, background on, loop
code = bytes([0xA9,0x3F,0x8D,0x06,0x20, 0xA9,0x00,0x8D,0x06,0x20, 0xA9,0x16,0x8D,0x07,0x20,
              0xA9,0x08,0x8D,0x01,0x20, 0x4C,0x14,0xC0])
prg = bytearray(16384); prg[:len(code)] = code
prg[0x3FFA:0x4000] = bytes([0x00,0xC0]*3)
open("t.nes","wb").write(b"NES\x1a" + bytes([1,1,0,0]) + bytes(8) + bytes(prg) + bytes(8192))
# GBA: branch to 0xC0; backdrop = red, display on, loop
rom = bytearray(0x200)
rom[0:4] = struct.pack("<I", 0xEA00002E)
rom[0xB2] = 0x96
rom[0xBD] = (-(sum(rom[0xA0:0xBD]) + 0x19)) & 0xFF
words = [0xE3A00405, 0xE3A0101F, 0xE1C010B0, 0xE3A00301, 0xE3A01000, 0xE1C010B0, 0xEAFFFFFE]
rom[0xC0:0xC0+4*len(words)] = b"".join(struct.pack("<I", w) for w in words)
open("t.gba","wb").write(bytes(rom))
PY
head -c 4096 /dev/urandom > t.nds
adb push t.gba /sdcard/ROMs/gba/test.gba
adb push t.nds /sdcard/ROMs/nds/test.nds
adb push t.nes /sdcard/ROMs/nes/test.nes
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
  echo "-- top: $(cat "$out/top-$sys.txt" | tr -s ' ' | head -2 | tr '\n' ' ')"
  echo "-- player pid: $(cat "$out/pid-$sys.txt")"
  pid=$(cat "$out/pid-$sys.txt")
  # the player's process: everything it logged (its pid, or the dead one's from the start line)
  [ -z "$pid" ] && pid=$(grep -oE "Start proc ([0-9]+):$pkg:retro" "$out/logcat-$sys.txt" | tail -1 | grep -oE "[0-9]+" | head -1)
  echo "-- player log (pid $pid):"
  [ -n "$pid" ] && grep -E "^[0-9-]+ [0-9:.]+ +$pid " "$out/logcat-$sys.txt" | grep -vE " [VD] " | cut -c1-300 | head -120
  echo "-- crashes:"
  grep -E "FATAL|AndroidRuntime|DEBUG   :|libc    :|Fatal signal" "$out/logcat-$sys.txt" | cut -c1-300 | head -60
  # the screen, small, in the log (artifacts can be out of reach): between the markers, base64 JPEG
  if command -v ffmpeg > /dev/null; then
    ffmpeg -loglevel error -y -i "$out/screen-$sys.png" -vf scale=270:-2 -q:v 8 "$out/screen-$sys.jpg" && {
      echo "-- screen-$sys.jpg base64 begin"; base64 -w 0 "$out/screen-$sys.jpg"; echo; echo "-- screen-$sys.jpg base64 end"; }
  fi
done
echo "-- Marquee/Logs:"
adb shell ls -la /sdcard/Marquee/Logs
adb shell cat /sdcard/Marquee/Logs/player-session.txt 2>/dev/null | head -40

# The ROM library: a phone scan, then the app closed and opened again, then the same build installed over itself
# (an update): each start has to open on the kept list (library.log's "start:" lines).
echo "== library"
adb shell am force-stop $pkg
adb shell rm -f /sdcard/Marquee/Logs/library.log
adb shell am start -n $pkg/com.nx.android.MainActivity > /dev/null
sleep 10
adb shell am broadcast -n $pkg/com.nx.android.data.catalog.LibraryTestReceiver --es do scan
sleep 40
echo "-- after the scan:"; adb shell cat /sdcard/Marquee/Logs/library.log
adb shell am force-stop $pkg
adb shell am start -n $pkg/com.nx.android.MainActivity > /dev/null
sleep 12
echo "-- after closing and opening:"; adb shell cat /sdcard/Marquee/Logs/library.log | grep -E "start:|art:|art fetch" | tail -6
adb install -r -g marquee.apk > /dev/null 2>&1
adb shell am start -n $pkg/com.nx.android.MainActivity > /dev/null
sleep 12
echo "-- after an update:"; adb shell cat /sdcard/Marquee/Logs/library.log | grep -E "start:|art:|art fetch" | tail -6
adb shell cat /sdcard/Marquee/Logs/library.log > "$out/library.log"
starts=$(grep -c "start: " "$out/library.log")
kept=$(grep "start: " "$out/library.log" | tail -2 | grep -cE "start: [1-9][0-9]* games")
echo "LIBRARY: $starts starts, $kept of the last 2 opened on the kept list"
echo "ART: $(grep -E "art: [0-9]+ games known" "$out/library.log" | sed -E 's/.*art: ([0-9]+) games known.*/\1/' | tr '\n' ' ')(games known at each start)"
# The app's pages on a folding phone's cover and inner screens, light and dark. Each
# screen goes into the log as a small JPEG (base64; the job's artifacts cannot be downloaded everywhere).
echo "== ports store"
shot() {
  adb shell screencap -p /sdcard/s.png && adb pull /sdcard/s.png "$out/$1.png" > /dev/null
  python3 - "$out/$1.png" "$out/$1.jpg" <<'PY' && {
import sys
from PIL import Image
im = Image.open(sys.argv[1]).convert("RGB")
w = 600 if im.width < im.height else 800
im.resize((w, round(im.height * w / im.width))).save(sys.argv[2], quality=70)
PY
    echo "-- $1.jpg base64 begin"; base64 -w 0 "$out/$1.jpg"; echo; echo "-- $1.jpg base64 end"; }
}
# taps what carries the words $1 (its text or its description) on the screen; $2 $3: where, when it is not found
tap() {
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
  echo "tap '$1': ${at:-not found, at $2 $3}"
  adb shell input tap ${at:-$2 $3}
}
adb shell am broadcast -n $pkg/com.nx.android.data.catalog.LibraryTestReceiver --es do onboarded
# these are the Switch 2 look's pages; the other looks have a walk of their own (looks_smoke.sh)
adb shell am broadcast -n $pkg/com.nx.android.data.catalog.LibraryTestReceiver --es do look --es look switch2
sleep 2
adb shell am force-stop $pkg
adb logcat -c
# a folding phone's cover screen, upright (475 x 750 dp)
adb shell wm size 1248x1972; adb shell wm density 420
adb shell am start -W -n $pkg/com.nx.android.MainActivity
sleep 25
shot home-cover
# the icon picker's Google Images: a long press on the card, Change icon, Google, a tap on a result, and the frame it comes up in. The page
# is one of our own (picker_page.py): Google takes this phone for a robot now and then, and shows it no pictures
page="adb shell am broadcast -n $pkg/com.nx.android.data.catalog.LibraryTestReceiver --es do page"
$page --es page "'$(python3 .github/scripts/picker_page.py)'" > /dev/null
adb shell input swipe 320 700 320 700 900
sleep 3
tap "Change icon" 600 1200
sleep 4
tap "Google" 200 1640
sleep 8
shot picker-google
adb shell input tap 300 1200
sleep 8
shot picker-google-framed
tap "Use this icon" 760 1700
sleep 8
shot home-cover-icon
$page > /dev/null
# the tab number 3 is the Ports page (Tab.DISCOVER in app/AppRoot.kt); the app is open already, as when a
# notification is tapped
adb shell am start -W -n $pkg/com.nx.android.MainActivity --ei tab 3
sleep 60
shot ports-cover
adb shell input swipe 600 1500 600 600 300
sleep 12
shot ports-cover-scrolled
adb shell input tap 620 1250   # (the second card's picture: between two cards there is nothing to open)
sleep 6
shot ports-cover-game
adb shell input keyevent BACK; sleep 2
adb shell input swipe 600 600 600 1700 200; sleep 2
tap "Choose systems" 1017 312
sleep 5
shot settings-cover-systems
adb shell cmd uimode night yes
sleep 5
shot settings-cover-dark
adb shell input keyevent BACK; sleep 3
# its inner screen, upright then on its side
adb shell wm size 1812x2176
sleep 15
shot ports-inner-dark
adb shell input tap 900 900
sleep 6
shot ports-inner-game-dark
adb shell input keyevent BACK; sleep 2
adb shell cmd uimode night no
adb shell wm size 2176x1812
sleep 15
shot ports-inner-side
tap "Xbox 360" 300 1300
sleep 12
shot ports-inner-side-system
adb shell input keyevent BACK; sleep 5
shot home-inner-side
echo "-- crashes:"; adb logcat -d -b crash | tail -80
adb shell pidof $pkg || echo "the app is not running"
echo "-- the catalog's own notes:"; adb shell cat /sdcard/Marquee/Logs/library.log | grep -E "ports:|store art|art fetch" | tail -20
adb shell wm size reset
adb shell wm density reset
adb shell ls -la /data/user/0/$pkg/files/catalog/port-art 2>/dev/null | head -3
adb shell ls -la /sdcard/Marquee/Logs > "$out/marquee-logs.txt" 2>&1
adb pull /sdcard/Marquee/Logs "$out/Logs" > /dev/null 2>&1 || true
true
