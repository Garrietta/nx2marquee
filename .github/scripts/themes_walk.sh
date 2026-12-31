#!/bin/bash
# The three looks as they are on a folding phone, one after another: each home, its options, its ports, a game's page, the
# library, builds and settings, on the cover screen and the inner one, with made-up games and stand-in files under real names
# (their boxes' scans are fetched). Usage: themes_walk.sh <apk> <prefix of the screens' names>. The sizes are the Galaxy Z Fold
# 8's in dp at a density the emulator still takes them at: 475 x 751 folded, 932 x 704 unfolded.
set -u
apk="$1"; as="$2"
source <(sed -n '/^out=/,/^echo "== looks"/p' .github/scripts/looks_smoke.sh | sed '$d')
adb() { timeout 90 "$(type -P adb)" "$@"; }
eval "$(declare -f shot | sed '1s/shot/shoot/')"
shot() { shoot "$as-$1"; }
folded() { adb shell wm density 320; adb shell wm size 950x1502; sleep "${1:-6}"; }
unfolded() { adb shell wm density 320; adb shell wm size 1864x1408; sleep "${1:-6}"; }
upright() { adb shell wm density 320; adb shell wm size 1408x1864; sleep "${1:-6}"; }
sideways() { adb shell wm density 320; adb shell wm size 1502x950; sleep "${1:-6}"; }
back() { adb shell input keyevent BACK; sleep "${1:-2}"; }
# the look, with the app in front (one Back too many leaves it)
look() { adb shell am start -W -n $pkg/com.nx.android.MainActivity > /dev/null; $recv look --es look "$1" > /dev/null; sleep "${2:-6}"; }
# a gamepad of its own, for as long as its keys take: the app takes its directions from real ones only. Its arrows are a hat, as
# most pads' are; in capitals they are plain buttons, which some pads have, and with a star they are held for a while
pad() {
  python3 - "$@" > pad.json <<'PY'
import json, sys
keys = dict(UP=544, DOWN=545, LEFT=546, RIGHT=547, a=304, b=305, x=307, y=308, l=310, r=311, start=315)
hat = dict(left=(16, -1), right=(16, 1), up=(17, -1), down=(17, 1))
def say(command, **more): print(json.dumps({"id": 1, "command": command, **more}))
def axis(code, side): return {"code": code, "info": dict(value=0, minimum=-side, maximum=side, fuzz=0, flat=0, resolution=0)}
say("register", name="Walk Pad", vid=0x2dc8, pid=0x3106, bus="usb",
    configuration=[{"type": 100, "data": [1, 3]}, {"type": 101, "data": list(keys.values())}, {"type": 103, "data": [0, 1, 16, 17]}],
    abs_info=[axis(0, 127), axis(1, 127), axis(16, 1), axis(17, 1)])
say("delay", duration=2500)
for word in sys.argv[1:]:
    key, held = word.rstrip("*"), word.endswith("*")
    kind, code, side = (3, *hat[key]) if key in hat else (1, keys[key], 1)
    for value in (side, 0):
        say("inject", events=[kind, code, value, 0, 0, 0])
        say("delay", duration=(1600 if held else 90) if value else 800)
say("delay", duration=400)
PY
  adb push pad.json /data/local/tmp/pad.json > /dev/null; adb shell uinput /data/local/tmp/pad.json; sleep 1
}
up() { adb shell input swipe 475 1050 475 $((1050 - ${1:-560})) 260; sleep 3; }
# a drag in steps, from $2 to $3 at $1: a swipe loses its middle when the phone is slow to take the first touch
drag() {
  adb shell "input motionevent DOWN $1 $2; for i in 1 2 3 4 5 6; do input motionevent MOVE $1 \$(( $2 + ($3 - $2) * i / 6 )); done; input motionevent UP $1 $3"
  sleep 3
}
# the same to the side, at the height $1
across() {
  adb shell "input motionevent DOWN $2 $1; for i in 1 2 3 4 5 6 7 8; do input motionevent MOVE \$(( $2 + ($3 - $2) * i / 8 )) $1; done; input motionevent UP $3 $1"
  sleep 3
}
echo "== $as"
python3 .github/scripts/looks_games.py looks-games real
folded 2
adb install -r -g "$apk" | tail -1
adb shell appops set $pkg MANAGE_EXTERNAL_STORAGE allow
adb shell am force-stop $pkg
adb shell rm -rf /sdcard/ROMs /sdcard/covers
adb push looks-games/ROMs /sdcard/ > /dev/null; adb push looks-games/covers /sdcard/ > /dev/null
$recv onboarded > /dev/null; sleep 2
adb shell am force-stop $pkg; adb logcat -c
adb shell am start -W -n $pkg/com.nx.android.MainActivity > /dev/null; sleep 14
$recv scan > /dev/null; sleep 22
$recv art --es dir /sdcard/covers > /dev/null; sleep 30
adb shell am force-stop $pkg; adb shell am start -W -n $pkg/com.nx.android.MainActivity > /dev/null; sleep 12
# what the phone says all along, for the day it goes away in the middle of the walk
("$(type -P adb)" logcat -v time '*:W' > phone.txt 2>/dev/null &)

echo "== shelf"
look shelf 10; shot sh1-home
# the first shelf goes a game a notch: three on, one back for a short pull, and a flick
across 420 780 490; shot sh1-three-on; across 420 400 500; shot sh1-one-back
adb shell input swipe 800 420 420 420 90; sleep 4; shot sh1-flick; across 420 100 900; across 420 100 900
adb shell input tap 620 520; sleep 4; shot sh2-picked
# a whole front in another shape than its box, and art as wide without the system's strip: both cover the box
for game in "Moss Kingdom" "Rally Pocket"; do tap "$game"; sleep 4; shot "sh2-$(echo "$game" | tr 'A-Z ' 'a-z-')"; done
adb shell input swipe 475 500 475 1300 200; sleep 2
up; shot sh3-down
adb shell input swipe 475 500 475 1300 200; sleep 2
tap Options; sleep 3; shot sh4-options; back
tap "By console"; sleep 2; shot sh5-orders; tap "Recently played"; sleep 3; shot sh5-recent
tap "Recently played"; sleep 2; tap "By console"; sleep 1
tap Shop; sleep 12; shot sh6-shop
up; shot sh7-shop-down
tap Workshop; sleep 4; shot sh8-workshop
tap Settings; sleep 4; shot sh9-settings; back 3; tap Shelf; sleep 3
unfolded; shot sh10-inner
adb shell input swipe 700 1000 700 500 260; sleep 3; shot sh11-inner-down
tap Shop; sleep 8; shot sh12-inner-shop; tap Shelf; sleep 2
upright; shot sh13-inner-upright
sideways; shot sh14-sideways
folded
tap Search; sleep 5; shot sh15-library; back; sleep 1; tap Shelf; sleep 2

echo "== switch 2"
look switch2 10; shot sw1-home
drag 475 1050 630; shot sw2-next
tap Options; sleep 3; shot sw3-options; back
tap Ports; sleep 10; shot sw4-ports; back
tap Builds; sleep 4; shot sw5-builds; back
tap Settings; sleep 4; shot sw6-settings; back
tap "Search your games"; sleep 5; shot sw6-search; back; sleep 1; back 1
sideways; shot sw7-sideways
unfolded; shot sw7-inner
tap Ports; sleep 8; shot sw8-inner-ports; back
adb shell cmd uimode night yes; sleep 4; shot sw9-inner-dark
folded; shot sw10-dark
adb shell cmd uimode night no; sleep 2

echo "== spotlight"
look spotlight; shot sp1-home
adb shell input swipe 475 700 475 300 250; sleep 4; shot sp2-next
tap Options; sleep 3; shot sp3-options; back
tap Library; sleep 5; shot sp4-library
tap Ports; sleep 40; shot sp5-ports
up; shot sp6-ports-down
adb shell input tap 300 800; sleep 6; shot sp7-port; back
tap Builds; sleep 4; shot sp8-builds
tap Settings; sleep 4; shot sp9-settings; back; tap Home; sleep 3
unfolded; shot sp10-inner
tap Ports; sleep 10; shot sp11-inner-ports
tap Library; sleep 4; shot sp12-inner-library; tap Home; sleep 2
upright; shot sp13-inner-upright
sideways; shot sp14-sideways
folded

echo "== with a gamepad"
look switch2 8; pad down DOWN; shot pad1-switch2; pad start down down; shot pad2-switch2-options; pad b down; shot pad3-switch2-closed
pad l; sleep 3; shot pad3-switch2-left; pad r
look shelf 8; pad right right; shot pad4-shelf; pad r; sleep 4; shot pad5-shelf-shop; pad b; sleep 1
unfolded; pad right down down; shot pad6-shelf-inner; folded
# (held for 1.6 seconds, on a quarter of the pixels: an emulator that draws in software cannot keep up with the pace otherwise)
adb shell wm density 160; adb shell wm size 475x751; look spotlight 10; shot pad7-spotlight; pad "right*"; shot pad7-spotlight-held; folded
pad r r; sleep 3; pad right down; shot pad8-spotlight-library
pad a; shot pad9-spotlight-library-options; pad b b; sleep 2; shot pad10-spotlight-back

echo "== the other pages"
for l in shelf switch2; do
  look $l 8
  tap Options; sleep 3; tap Details; sleep 4; shot "pg1-$l-details"; back 3
  tap Settings; sleep 4; tap Environment; sleep 5; shot "pg2-$l-environment"; tap Games; sleep 4; shot "pg3-$l-games"
  tap "Game sources"; sleep 4; shot "pg4-$l-sources"; back 3
  [ $l = shelf ] && { tap More; sleep 3; shot "pg5-$l-menu"; }
  tap Community; sleep 8; shot "pg6-$l-community"; back 3
  tap More; sleep 3; tap FAQ; sleep 4; shot "pg7-$l-faq"; back 3
done
look shelf 6; tap Shop; sleep 6; adb shell input tap 160 640; sleep 6; shot pg8-shelf-port; back 3

echo "== the launch, in each look"
for l in spotlight shelf switch2; do
  look $l 8; tap Play; sleep 1; shot "go-$l"; sleep 6
  adb shell am force-stop $pkg; adb shell am start -W -n $pkg/com.nx.android.MainActivity > /dev/null; sleep 8
done
echo "== the icon, as the phone shows it"
folded; adb shell am start -a android.settings.APPLICATION_DETAILS_SETTINGS -d package:$pkg > /dev/null; sleep 5; shot ic1-info
adb shell input keyevent HOME; sleep 3; adb shell input swipe 475 1300 475 300 250; sleep 4; shot ic2-drawer
echo "-- crashes:"; adb logcat -d -b crash | tail -120
adb get-state > /dev/null 2>&1 || { echo "-- the phone went away; the last it said:"; tail -60 phone.txt; free -m; }
adb shell pidof $pkg || echo "the app is not running"
adb shell wm size reset; adb shell wm density reset
true
