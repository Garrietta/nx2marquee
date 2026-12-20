# Built-in emulation

nx2marquee plays the games of older consoles itself, with no emulator app to install: a ROM's **Play** opens
the app's own player (`com.nx.android.feature.player.RetroActivity`) on a libretro core built into the APK.

Everything here comes from **NX Redux** ([nx-redux/nx-mobile](https://github.com/nx-redux/nx-mobile), GPL-3.0),
whose Android app is built the same way, and is used as it is there:

| Where | What | From |
|---|---|---|
| `android/libretrodroid/` | The runner: the C++ libretro frontend (video, audio, input, save states) and its Kotlin `GLRetroView` | NX Redux's fork of [LibretroDroid](https://github.com/Swordfish90/LibretroDroid) by Filippo Scognamiglio (GPL-3.0); its native dependencies are git submodules pinned to NX Redux's commits |
| `emulation/cores/` | The recipes of the cores: the pinned source commits, NX Redux's patches and the NDK build (`Makefile`, `ndk.mk`) | NX Redux's `cores/`, unchanged |
| `emulation/LICENSES/` | The curated licences of the cores that need one (Azahar, melonDS DS) and of the runner's native code | NX Redux's `LICENSES/` |
| `emulation/LICENSE-nx-redux.txt` | NX Redux's licence (GPL-3.0) | NX Redux |

## The cores in the app

nx2marquee builds the Nintendo ones (the Android app workflow's `cores` job, one runner per core, cached):

| System | Core |
|---|---|
| NES, Famicom Disk System | FCEUmm (`fceumm`) |
| Super Nintendo | Snes9x (`snes9x`) |
| Game Boy, Game Boy Color | Gambatte (`gambatte`) |
| Game Boy Advance | mGBA (`mgba`) |
| Nintendo DS | melonDS DS (`melondsds`) |
| Nintendo 64 | Mupen64Plus-Next (`mupen64plus_next`) |
| Virtual Boy | Beetle VB (`mednafen_vb`) |
| Pokemon mini | PokeMini (`pokemini`) |
| Nintendo 3DS | Azahar (`azahar`) |
| GameCube, Wii | Dolphin (`dolphin`) |

The list lives in two places that must agree: the workflow's matrix and
`android/app/src/main/java/com/nx/android/domain/emulation/BuiltInCores.kt`. A core missing from the APK
(a build without the cores job's output) simply leaves its systems to the other emulators.

To build one core by hand (Linux or macOS, with the NDK and CMake the Makefile names):

```sh
make -C emulation/cores gambatte      # -> emulation/cores/output/gambatte_libretro_android.so
```

The workflow stages the outputs into `packaging/android-apk/.cache/cores/` (`jniLibs/arm64-v8a/lib<core>.so`,
`assets/emulation/system/`, `assets/emulation/licenses/`), which `android/app/build.gradle.kts` adds to the APK.

## Files on the phone

- `Marquee/BIOS/`, `Marquee/Saves/<system>/`, `Marquee/States/<system>/` at the top of the phone's storage
  (the app's own external folder when it cannot write there): BIOS files the cores look for (copied into the
  cores' system folder at each start), battery saves and the save states.
- The cores' system folder (Dolphin's `Sys`) is unpacked from the APK into the app's own files.
