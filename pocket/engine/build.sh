#!/usr/bin/env bash
# build.sh [<folder>]: the Pocket Native engine for the phone, compiled from its release's own source with the patches beside this file
# (pocket/README.md): libpocketnative.so into <folder>, packaging/android-apk/.cache/pocket-engine unless said, where stage.py --engine
# takes it from. Built as its makers build it (their scripts/android/inside.sh): the same flags, the same Android, the crates their
# Cargo.lock names. Needs git, rustup, and the Android NDK in ANDROID_NDK_HOME.
set -euo pipefail

rust=1.97.0       # the Rust the patches were tested with
android=30        # Android 11, the oldest the engine runs on

here="$(cd "$(dirname "$0")" && pwd)"
out="${1:-$here/../../packaging/android-apk/.cache/pocket-engine}"
commit="$(grep '^commit=' "$here/../release.properties" | cut -d= -f2-)"
bin="${ANDROID_NDK_HOME:?names the Android NDK}/toolchains/llvm/prebuilt/linux-x86_64/bin"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT

# the release's commit by its own name, which git holds what comes against
git init -q "$work"
git -C "$work" fetch -q --depth 1 https://github.com/whovian64/pocket-native "$commit"
git -C "$work" checkout -q "$commit"
for patch in "$here"/*.patch; do
  echo "== $(basename "$patch")"
  git -C "$work" apply "$patch"
done

# its rust-toolchain.toml asks for whatever is stable that day
export RUSTUP_TOOLCHAIN="$rust"
rustup toolchain install "$rust" --profile minimal --target aarch64-linux-android --no-self-update
export CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER="$bin/aarch64-linux-android$android-clang"
export CC_aarch64_linux_android="$CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER"
export AR_aarch64_linux_android="$bin/llvm-ar"
(cd "$work" && cargo build --release --locked --target aarch64-linux-android -p pocket-native-android)

mkdir -p "$out"
"$bin/llvm-strip" -o "$out/libpocketnative.so" "$work/target/aarch64-linux-android/release/libpocketnative.so"
ls -la "$out/libpocketnative.so"
