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
# a finger on what is described as $1 (or whose words begin with it), from one place in it to another, in hundredths of its size, in $6 ms;
# the same place twice is a tap
finger() {
  rm -f "$out/ui.xml"; adb shell rm -f /sdcard/ui.xml
  adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1; adb pull /sdcard/ui.xml "$out/ui.xml" > /dev/null 2>&1
  at=$(python3 - "$out/ui.xml" "$1" "$2" "$3" "$4" "$5" <<'PY'
import re, sys
try: t = open(sys.argv[1], encoding="utf-8").read()
except OSError: t = ""
nodes = re.findall(r"<node [^>]*>", t)
said = re.escape(sys.argv[2])
hits = [n for n in nodes if re.search('content-desc="' + said + '"', n)] or [n for n in nodes if re.search('text="' + said, n)]
if hits:
    a, b, c, d = map(int, re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', hits[0]).groups())
    x0, y0, x1, y1 = (int(v) for v in sys.argv[3:7])
    print(a + (c - a) * x0 // 100, b + (d - b) * y0 // 100, a + (c - a) * x1 // 100, b + (d - b) * y1 // 100)
PY
)
  echo "finger '$1': ${at:-not found}"
  [ -n "$at" ] && adb shell input swipe $at "${6:-60}"
}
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
# a page with a search field in place of Google's, which takes a test phone for a robot now and then: while that is typed in, the page has
# the room there is over the keyboard
page="data:text/html;base64,PCFkb2N0eXBlIGh0bWw+PG1ldGEgbmFtZT12aWV3cG9ydCBjb250ZW50PSJ3aWR0aD1kZXZpY2Utd2lkdGgiPjxib2R5IHN0eWxlPSJtYXJnaW46MDtmb250OjE3cHggc2Fucy1zZXJpZiI+PGlucHV0IHBsYWNlaG9sZGVyPSJTZWFyY2ggaGVyZSIgc3R5bGU9IndpZHRoOjgwJTttYXJnaW46MTJweDtmb250LXNpemU6MTlweDtwYWRkaW5nOjlweCI+PHAgc3R5bGU9Im1hcmdpbjoxMHB4IDE0cHgiPkxpbmUgMSBvZiB0aGUgcGFnZTxwIHN0eWxlPSJtYXJnaW46MTBweCAxNHB4Ij5MaW5lIDIgb2YgdGhlIHBhZ2U8cCBzdHlsZT0ibWFyZ2luOjEwcHggMTRweCI+TGluZSAzIG9mIHRoZSBwYWdlPHAgc3R5bGU9Im1hcmdpbjoxMHB4IDE0cHgiPkxpbmUgNCBvZiB0aGUgcGFnZTxwIHN0eWxlPSJtYXJnaW46MTBweCAxNHB4Ij5MaW5lIDUgb2YgdGhlIHBhZ2U8cCBzdHlsZT0ibWFyZ2luOjEwcHggMTRweCI+TGluZSA2IG9mIHRoZSBwYWdlPHAgc3R5bGU9Im1hcmdpbjoxMHB4IDE0cHgiPkxpbmUgNyBvZiB0aGUgcGFnZTxwIHN0eWxlPSJtYXJnaW46MTBweCAxNHB4Ij5MaW5lIDggb2YgdGhlIHBhZ2U8cCBzdHlsZT0ibWFyZ2luOjEwcHggMTRweCI+TGluZSA5IG9mIHRoZSBwYWdlPHAgc3R5bGU9Im1hcmdpbjoxMHB4IDE0cHgiPkxpbmUgMTAgb2YgdGhlIHBhZ2U8cCBzdHlsZT0ibWFyZ2luOjEwcHggMTRweCI+TGluZSAxMSBvZiB0aGUgcGFnZTxwIHN0eWxlPSJtYXJnaW46MTBweCAxNHB4Ij5MaW5lIDEyIG9mIHRoZSBwYWdlPHAgc3R5bGU9Im1hcmdpbjoxMHB4IDE0cHgiPkxpbmUgMTMgb2YgdGhlIHBhZ2U8cCBzdHlsZT0ibWFyZ2luOjEwcHggMTRweCI+TGluZSAxNCBvZiB0aGUgcGFnZTxwIHN0eWxlPSJtYXJnaW46MTBweCAxNHB4Ij5MaW5lIDE1IG9mIHRoZSBwYWdlPHAgc3R5bGU9Im1hcmdpbjoxMHB4IDE0cHgiPkxpbmUgMTYgb2YgdGhlIHBhZ2U8cCBzdHlsZT0ibWFyZ2luOjEwcHggMTRweCI+TGluZSAxNyBvZiB0aGUgcGFnZTxwIHN0eWxlPSJtYXJnaW46MTBweCAxNHB4Ij5MaW5lIDE4IG9mIHRoZSBwYWdlPHAgc3R5bGU9Im1hcmdpbjoxMHB4IDE0cHgiPkxpbmUgMTkgb2YgdGhlIHBhZ2U8cCBzdHlsZT0ibWFyZ2luOjEwcHggMTRweCI+TGluZSAyMCBvZiB0aGUgcGFnZTxwIHN0eWxlPSJtYXJnaW46MTBweCAxNHB4Ij5MaW5lIDIxIG9mIHRoZSBwYWdlPHAgc3R5bGU9Im1hcmdpbjoxMHB4IDE0cHgiPkxpbmUgMjIgb2YgdGhlIHBhZ2U8cCBzdHlsZT0ibWFyZ2luOjEwcHggMTRweCI+TGluZSAyMyBvZiB0aGUgcGFnZTxwIHN0eWxlPSJtYXJnaW46MTBweCAxNHB4Ij5MaW5lIDI0IG9mIHRoZSBwYWdl"
$recv page --es page "'$page'" > /dev/null; sleep 1; tap Google; sleep 5; shot ic15-page
adb shell input tap 300 700; sleep 4; adb shell input text hello; sleep 2; shot ic15-page-typing
back 3; shot ic15-page-after; $recv page > /dev/null; tap "All pictures"; sleep 3
tap "Now · adjust"; sleep 4; shot ic16-frame
# the slider zooms it, a finger moves it
finger Zoom 2 50 32 50 500; sleep 1; tap "Zoom in"; sleep 1; finger "Move and zoom" 55 55 30 45 600; sleep 2; shot ic17-framed
tap "Use this icon"; sleep 5; shot ic18-set
adb shell am force-stop $pkg; open; sleep 10; shot ic19-started-again
tap Options; sleep 3; tap "Change icon"; sleep 6; shot ic20-again; tap Automatic; sleep 5; shot ic20-automatic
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
# a picture from the web on a known game's icon: its place in the list, the frame, and the home with it
tap Options; sleep 3; tap "Change icon"; sleep 25; shot ic37-real-picker
finger "Web ·" 50 50 50 50; sleep 12; shot ic38-real-frame; tap "Use this icon"; sleep 6; shot ic39-real-set
echo "-- what the library says:"; adb shell tail -30 /sdcard/Marquee/Logs/library.log
echo "-- crashes:"; adb logcat -d -b crash | tail -120
adb shell pidof $pkg || echo "the app is not running"
adb shell wm size reset; adb shell wm density reset
true
