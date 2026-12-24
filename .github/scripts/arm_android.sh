#!/bin/bash
# An arm64 Android in a container on an arm64 Linux runner (.github/workflows/fork-engines.yml), reached by adb as $ANDROID_SERIAL
# (localhost:<port>). The kernel's binder module is all it needs of the machine; its screen is drawn by the processor.
set -eu
port="${ANDROID_SERIAL#*:}"
sudo apt-get update -q > /dev/null
# (Pillow: the test finds what it taps, and makes its pictures small enough for the log)
sudo apt-get install -y -q adb python3-pil > /dev/null
sudo modprobe binder_linux devices="binder,hwbinder,vndbinder" || {
  sudo apt-get install -y -q "linux-modules-extra-$(uname -r)" > /dev/null
  sudo modprobe binder_linux devices="binder,hwbinder,vndbinder"; }
grep binder /proc/filesystems
# not port 5555: adb looks there for an emulator by itself and would find this one twice
docker run -itd --name android --privileged -v "$PWD/data:/data" -p "$port:5555" redroid/redroid:14.0.0_64only-latest \
  androidboot.redroid_width=1502 androidboot.redroid_height=950 androidboot.redroid_dpi=320 androidboot.redroid_gpu_mode=guest
up=""
for i in $(seq 1 60); do
  adb connect "$ANDROID_SERIAL" > /dev/null || true
  up=$(timeout 20 adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)
  [ "$up" = 1 ] && break
  sleep 5
done
[ "$up" = 1 ] || { echo "Android did not start"; adb devices; adb shell getprop | head -40 || true; exit 1; }
echo "Android is up after about $((i * 5)) s"
adb root || true; sleep 5; adb connect "$ANDROID_SERIAL"
adb shell id; adb shell getprop ro.build.version.release; adb shell getprop ro.product.cpu.abilist
adb shell dumpsys SurfaceFlinger | grep -iE "GLES|EGL|vulkan" | head -5 || true
adb shell cmd gpu vkjson 2>/dev/null | grep -E '"(deviceName|apiVersion|driverVersion)"' | head -5 || true
adb shell getprop | grep -iE "vulkan|egl|gpu" || true
adb shell pm list features | grep -iE "vulkan|opengles" || true
