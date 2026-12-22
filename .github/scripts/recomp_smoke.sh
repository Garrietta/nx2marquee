#!/bin/bash
# Building from Marquee's own pages on an emulator (feature/recomp): a Switch game's page, what a first build asks for, the
# build as the engine takes it (this build has no engine libraries, so it stops: its card says so), the builds page, and a
# Switch 2 and a 3DS game's page. The files are small stand-ins with no game in them. Screens go into the log, as looks_smoke.sh.
set -u
source <(sed -n '/^out=/,/^echo "== looks"/p' .github/scripts/looks_smoke.sh | sed '$d')
find_game() {   # the Ports page's search for $1, then its card $2
  tap Home; sleep 2; tap Ports; sleep 6; tap Search; sleep 2
  adb shell input text "$(echo "$1" | sed 's/ /%s/g')"; sleep 5; adb shell input keyevent 111; sleep 2
  tap "$2"; sleep 5
}
echo "== recomp"
adb shell mkdir -p /sdcard/Download/nx2arm
head -c 300000 /dev/urandom > s.bin
adb push s.bin "/sdcard/Download/nx2arm/Hollow Knight [0100633007D48000][v0].nsp" > /dev/null
adb push s.bin "/sdcard/Download/nx2arm/Mario Kart World.nup" > /dev/null
adb push s.bin "/sdcard/Download/nx2arm/Pokemon X (USA).3ds" > /dev/null
printf 'header_key = 00\n' > k.txt; adb push k.txt /sdcard/Download/prod.keys > /dev/null
$recv onboarded > /dev/null; sleep 2
adb shell am force-stop $pkg; adb logcat -c
adb shell wm size 1248x1972; adb shell wm density 420
adb shell am start -W -n $pkg/com.nx.android.MainActivity > /dev/null
sleep 45
find_game "hollow knight" "Hollow Knight"; shot r1-switch-game
tap Build; sleep 5; shot r2-build-asks
tap "Allow the download"; sleep 4
tap "Choose the file"; sleep 4; shot r3-keys-picker
adb shell input keyevent BACK; sleep 2; shot r4-asks-again
adb shell input keyevent BACK; sleep 2
# the keys as Marquee's own setting: the engine takes them from there
$recv keys --es path /sdcard/Download/prod.keys > /dev/null; sleep 1
tap Build; sleep 6; shot r5-build-started; sleep 25; shot r6-build-ended
adb shell input keyevent BACK; sleep 2
# before the made-up builds: their spinner never rests, and the screen's text cannot be read while it turns
find_game "mario kart world" "Mario Kart World"; shot r11-switch2-game
adb shell input swipe 600 1500 600 500 300; sleep 2; shot r12-switch2-game-down
adb shell input keyevent BACK; sleep 2
find_game "pokemon x" "Pokémon X"; shot r13-3ds-game
adb shell input swipe 600 1500 600 500 300; sleep 2; shot r14-3ds-game-down
adb shell input keyevent BACK; sleep 2
tap Builds; sleep 4; shot r7-builds-page
$recv recomp > /dev/null; sleep 2; shot r8-builds-running
tap Home; sleep 3; shot r9-home-running
adb shell wm size 2442x1838; sleep 8
tap Builds; sleep 4; shot r10-builds-inner
adb shell wm size 1248x1972; sleep 7
echo "-- recomp log:"; adb shell run-as $pkg true; adb shell cat /sdcard/Marquee/Logs/library.log | grep recomp | tail -20
echo "-- service:"; adb logcat -d | grep -iE "peanuts|BuildService" | tail -40 | cut -c1-260
echo "-- crashes:"; adb logcat -d -b crash | tail -80
adb shell pidof $pkg || echo "the app is not running"
true
