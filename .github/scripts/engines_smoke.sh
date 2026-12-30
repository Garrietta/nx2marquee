#!/bin/bash
# The engines in the app at work, on an Android that runs their arm64 code itself (.github/workflows/fork-engines.yml): a free 3DS
# game is built from its page, played, and its screens are looked at. Usage: engines_smoke.sh <apk> <folder of games>
# Screens go into the log, as looks_smoke.sh.
set -u
apk="$1"; games="$2"
source <(sed -n '/^out=/,/^echo "== looks"/p' .github/scripts/looks_smoke.sh | sed '$d')
adb() { timeout 120 "$(type -P adb)" "$@"; }
data=/data/data/$pkg/files
# the app at its first page: whatever lay open over it is gone
home() { adb shell am start -W -f 0x10008000 -n $pkg/com.nx.android.MainActivity > /dev/null; sleep "${1:-5}"; }
# a finger that stays for a moment, as a real one does
finger() { adb shell input swipe "$1" "$2" "$1" "$2" 150; }
# taps the last thing that carries the words $1 ("Nintendo 3DS*": that begins with them): the home stays beneath the page that lies over
# it, and comes first
taplast() {
  rm -f "$out/ui.xml"; adb shell rm -f /sdcard/ui.xml
  adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1; adb pull /sdcard/ui.xml "$out/ui.xml" > /dev/null 2>&1
  at=$(python3 - "$out/ui.xml" "$1" <<'PY'
import re, sys
try: t = open(sys.argv[1], encoding="utf-8").read()
except OSError: t = ""
words = re.escape(sys.argv[2][:-1]) + '[^"]*' if sys.argv[2].endswith("*") else re.escape(sys.argv[2])
found = [n for n in re.findall(r"<node [^>]*>", t) if any(re.search(k + '="' + words + '"', n) for k in ("text", "content-desc"))]
if found:
    a, b, c, d = map(int, re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', found[-1]).groups())
    print((a + c) // 2, (b + d) // 2)
PY
)
  echo "last tap '$1': ${at:-not found}"
  [ -n "$at" ] && adb shell input tap $at
}
# a game's page, from the library
page() { home 6; tap Library; sleep 5; taplast "$1"; sleep 5; }
# waits for the 3DS queue to end; $1 names a picture of the home while it goes on
queue() {
  began=$(date +%s)
  for i in $(seq 1 400); do
    jobs=$(adb shell "cat $data/pocket/builds/*.run $data/pocket/builds/*.job $data/pocket/builds/*.err 2>/dev/null" | tr -d '\r')
    [ $((i % 10)) = 1 ] && echo "$(date +%T) $(echo "$jobs" | cut -c1-300)"
    [ -z "$jobs" ] && break
    echo "$jobs" | grep -q '"code":"[a-z]' && break
    [ -n "${1:-}" ] && [ "$i" = 3 ] && { home 2; shot "$1"; }
    sleep 2
  done
  echo "-- the queue ended after $(($(date +%s) - began)) s: $(adb shell "ls -la $data/pocket/builds" | tail -3)"
}
echo "== phone"
adb shell getprop ro.product.cpu.abilist; adb shell getprop ro.build.version.release; adb shell cat /proc/meminfo | head -2; adb shell df -h /data | tail -1
adb shell wm size 1502x950; adb shell wm density 320; adb shell settings put system accelerometer_rotation 0
adb shell settings put secure immersive_mode_confirmations confirmed
timeout 600 "$(type -P adb)" install -r -g "$apk" || exit 1
adb shell appops set $pkg MANAGE_EXTERNAL_STORAGE allow
adb shell mkdir -p /sdcard/ROMs/3ds /sdcard/ROMs/gba
adb push "$games/emberclutch.cia" /sdcard/ROMs/3ds/Emberclutch.cia > /dev/null
adb shell am start -W -n $pkg/com.nx.android.MainActivity > /dev/null; sleep 12
$recv onboarded > /dev/null; sleep 2; adb shell am force-stop $pkg; adb logcat -c; home 12
$recv scan > /dev/null; sleep 15
echo "== 3ds"
real=/storage/emulated/0/ROMs/3ds/Emberclutch.cia
page Emberclutch; shot e1-page
adb shell input swipe 900 800 900 200 300; sleep 3; shot e2-page-down
$recv n3ds-build --es path "$real" > /dev/null; sleep 1; shot e3-building
queue e4-home-while-building
echo "-- build log:"; adb shell "tail -40 /sdcard/Marquee/Logs/3ds-build.log" | cut -c1-240
echo "-- the build:"; adb shell "ls -la $data/pocket/home $data/pocket/home/roms $data/pocket/home/games/* $data/pocket/code; du -sh $data/pocket/*; cat $data/pocket/config/settings.toml $data/pocket/config/touch.toml"
page Emberclutch; shot e5-built
adb shell input swipe 900 800 900 200 300; sleep 3; shot e6-built-down
# a save where the emulator keeps this game's: the build takes it along as it starts
id=$(adb shell "ls $data/pocket/home/games" | tr -d '\r' | grep -E '^[0-9A-F]{16}$' | head -1); low=$(echo "$id" | tr A-F a-f)
none=00000000000000000000000000000000; emu="/sdcard/Marquee/Saves/3ds/Azahar/sdmc/Nintendo 3DS/$none/$none/title/${low:0:8}/${low:8}/data"
printf '\000\000\010\000\012\000\000\000\012\000\000\000\000\000\000\000' > "$out/format"
adb shell "mkdir -p '$emu/00000001'; echo 'written in the emulator' > '$emu/00000001/mark.txt'"; adb push "$out/format" "$emu/00000001.metadata" > /dev/null
# the small screen comes with the game's first menu, and goes: after half a minute, as nothing is pressed
$recv n3ds-play --es path "$real" > /dev/null; sleep 20; shot e7-game-start
sleep 35; shot e8-game
# with a controller: the touch controls go, and L2 swaps the screens, and back
pad() { adb shell input gamepad keyevent "$1"; }
pad BUTTON_L2; sleep 4; shot e9-controller-swapped; pad BUTTON_L2; sleep 3; shot e10-controller
# its menu, by both ways the game's page names
adb shell input gamepad keycombination BUTTON_THUMBL BUTTON_R2; sleep 3; shot e10b-menu
# which is as it should be on a phone that is unfolded or turned while it is open
adb shell wm size 1864x1408; sleep 5; shot e10d-menu-unfolded; adb shell wm size 950x1502; sleep 5; shot e10e-menu-upright
adb shell wm size 1502x950; sleep 5; adb shell input keyevent BACK; sleep 3
adb shell input keyevent BACK; sleep 3; shot e10c-menu-back; adb shell input keyevent BACK; sleep 3
# by touch: ZL does; "New game" is a button on the small screen (pocket/README.md has where things are)
finger 102 71; sleep 4; shot e11-touch-swapped; finger 102 71; sleep 3
# and its menu is for a finger: a page of it, further down that, a choice of the first row's there, and beside it back to the game
adb shell input keyevent BACK; sleep 2; shot e11b-menu-touch; finger 942 478; sleep 2; shot e11c-menu-display
finger 1120 278; sleep 2; shot e11d-menu-layouts; finger 826 88; sleep 1
adb shell input swipe 1120 800 1120 250 250; sleep 2; shot e11e-menu-further; finger 200 500; sleep 3; shot e11f-menu-closed
adb shell wm size 1864x1408; sleep 10; shot e12-unfolded
adb shell wm size 950x1502; sleep 10; shot e13-upright
# it goes again; the first finger in its corner only brings it back, and the next one is the game's
adb shell wm size 1502x950; sleep 42; shot e13b-gone
finger 1290 141; sleep 2; shot e13c-called; finger 1290 141; sleep 8; shot e14-touch-small-screen
adb shell wm size 1864x1408; sleep 5; shot e14b-keyboard-unfolded; adb shell wm size 1502x950; sleep 5
echo "-- the save it goes on from: $(adb shell "cat /sdcard/Marquee/3DS/saves/$id/user/savedata/$id/mark.txt"; adb shell "ls -la /sdcard/Marquee/3DS/saves/$id /sdcard/Marquee/3DS/saves/$id/user/savedata")"
echo "-- processes:"; adb shell ps -A | grep -i marquee
echo "-- game log:"; adb shell "tail -60 /sdcard/Marquee/3DS/saves/*/log.txt" | cut -c1-240
adb shell input keyevent BACK; sleep 5; shot e15-back
adb shell "ps -A | grep ':pocketgame' | awk '{print \$2}' | xargs -r kill"
# the same game built again, as after an update of the engine
$recv n3ds-again --es path "$real" > /dev/null; sleep 1; queue
echo "-- built again:"; adb shell "ls -la $data/pocket/home/roms $data/pocket/home/games/* $data/pocket/code; cat /sdcard/Marquee/3DS/saves/$id/user/savedata/$id/mark.txt"
$recv n3ds-play --es path "$real" > /dev/null; sleep 25; shot e16-built-again
adb shell "ps -A | grep ':pocketgame' | awk '{print \$2}' | xargs -r kill"
# from here to Switch 2 with the camera in a notch at a long side, which Android keeps an app clear of unless it asks: a game is on
# all of the display
notch=com.android.internal.display.cutout.emulation.tall
adb shell cmd overlay enable --user 0 $notch; sleep 6; echo "-- the notch: $(adb shell dumpsys window displays | grep -o -m1 'DisplayCutout{insets=[^)]*)')"
$recv n3ds-play --es path "$real" > /dev/null; sleep 25; shot e17-notch
echo "-- the game's window: $(adb shell dumpsys window windows | tr -d '\r' | grep -A40 'Window{.*pocketnative.Game' | grep -m1 -oE 'frame=\[[0-9,]+\]\[[0-9,]+\]')"
adb shell "ps -A | grep ':pocketgame' | awk '{print \$2}' | xargs -r kill"
echo "== ds and gba"
# None of the games Marquee offers it for is free: here it gets a free GBA game it does not know, which it plays as it is.
adb push "$games/pong.gba" /sdcard/ROMs/gba/Pong.gba > /dev/null
home 4
adb shell am start -W -n $pkg/io.github.mamesj.pokemonds.Start --es rom /storage/emulated/0/ROMs/gba/Pong.gba --es game Pong
sleep 12; shot f1-game
echo "-- its window: $(adb shell dumpsys window windows | tr -d '\r' | grep -A40 'Window{.*pokemonds.GameActivity' | grep -m1 -oE 'frame=\[[0-9,]+\]\[[0-9,]+\]')"
adb shell input keyevent BUTTON_A; sleep 4; shot f2-game-a
adb shell input keyevent BACK; sleep 4; shot f3-back
echo "-- process: $(adb shell ps -A | grep -c ':fulldex')"; adb shell dumpsys activity activities | grep -E "ResumedActivity|topResumed" | head -3
echo "-- its folder:"; adb shell "ls -laR /sdcard/Marquee/Fulldex | grep -v 'funcs\|\.txt$' | head -40; cat /sdcard/Marquee/Fulldex/settings.cfg; ls -la $data/fulldex/roms"
echo "-- its log:"; adb shell "cat /sdcard/Marquee/Fulldex/startup.log; head -60 /sdcard/Marquee/Fulldex/game.log"
adb shell "ps -A | grep ':fulldex' | awk '{print \$2}' | xargs -r kill"
echo "== a ds game in the built-in player"
# the game on the top screen, the score on the bottom one: by touch both are there, with a controller one is large
adb shell mkdir -p /sdcard/ROMs/nds; adb push "$games/pong.nds" /sdcard/ROMs/nds/PongDS.nds > /dev/null
adb shell am start -W -n $pkg/com.nx.android.feature.player.RetroTest --es path /sdcard/ROMs/nds/PongDS.nds --es system nds --es title PongDS
sleep 15; finger 1284 891; sleep 3; shot j1-touch
echo "-- its window: $(adb shell dumpsys window windows | tr -d '\r' | grep -A40 'Window{.*player.RetroActivity' | grep -m1 -oE 'frame=\[[0-9,]+\]\[[0-9,]+\]')"
adb shell input keyevent BACK; sleep 3; shot j2-menu
taplast "One large screen"; sleep 4; shot j3-touch-one
adb shell wm size 950x1502; sleep 6; shot j4-touch-one-upright; adb shell wm size 1502x950; sleep 6
pad BUTTON_X; sleep 4; shot j5-controller
pad BUTTON_L2; sleep 3; shot j6-controller-swapped; pad BUTTON_L2; sleep 2
adb shell wm size 1864x1408; sleep 6; shot j7-controller-unfolded
adb shell wm size 950x1502; sleep 6; shot j8-controller-upright
adb shell wm size 1502x950; sleep 4
echo "-- player: $(adb shell ps -A | grep -c ':retro')"; adb logcat -d | grep -E "MarqueePlayer|LibretroDroid" | tail -20 | cut -c1-220
adb shell "ps -A | grep ':retro' | awk '{print \$2}' | xargs -r kill"
adb shell cmd overlay disable --user 0 $notch; sleep 6
echo "== switch 2"
# There is no free game for it either. What can be tried without one: its pages, its host (a graphics test of its own, which loads the
# library that plays games), its packer (Python and one tool, which has to say that there is no such file), and a file that is no game.
s2=dev.swap2nat.android
own="/sdcard/Android/data/$pkg/files/swap2/files"
adb shell am start -W -n $pkg/$s2.MainActivity > /dev/null; sleep 12; shot g1-pages
adb shell am start -W -n $pkg/$s2.ReadinessActivity > /dev/null; sleep 15; shot g2-readiness
adb shell am start -W -n $pkg/$s2.SelftestActivity > /dev/null; sleep 8; shot g3-selftest; sleep 12; shot g4-selftest-end
adb shell am startservice -n $pkg/$s2.SceneService --es title_id 0000000000000000 --es romfs /sdcard/none.nup --es scale 0.5 --es version test > /dev/null; sleep 40
echo "-- its processes: $(adb shell ps -A | grep -o ':swap2[a-z]*' | sort -u | tr '\n' ' ')"
echo "-- its files:"; adb shell "ls -laR $own | head -60"
echo "-- its logs:"; adb shell "for f in \$(find $own -name '*.log' | head -5); do echo \"-- \$f\"; tail -40 \$f | cut -c1-240; done"
adb shell mkdir -p /sdcard/ROMs/switch2; adb shell "echo 'this is no game' > '/sdcard/ROMs/switch2/Not a game.nup'"
home 4; $recv scan > /dev/null; sleep 12
page "Not a game"; shot g5-not-a-game
echo "== ports"
$recv look --es look switch2 > /dev/null; sleep 2
home 8; tap Ports; sleep 12; shot h1-ports
taplast "Nintendo 3DS*"; sleep 5; adb shell input swipe 750 500 750 250 300; sleep 6; shot h2-ports-3ds
taplast "2048*"; sleep 8; shot h3-port-3ds
echo "== the end"
echo "-- library log:"; adb shell "tail -30 /sdcard/Marquee/Logs/library.log"
echo "-- crashes:"; adb logcat -d -b crash | tail -80
echo "-- engine:"; adb logcat -d | grep -iE "pocketnative|pocket native|zakuro|PokemonDS|Fulldex|SDL|swap2|nxhost|nxpack|nxscene|linker  *:|DEBUG  *:|UnsatisfiedLink" | grep -v "PlayerBase::stop" | tail -120 | cut -c1-260
adb shell pidof $pkg || echo "the app is not running"
true
