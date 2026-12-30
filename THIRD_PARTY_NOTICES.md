# Third-party notices

The components below are written by others and shipped with this repository or
with its published bundles. Each keeps its own license, and the license text
sits next to the code it covers. This file is the index: for each component it
gives the license, the version, where it came from and where the full license
text is.

The license of this repository's own code is GPL-3.0-or-later, in
[LICENSE](LICENSE); [NOTICE.md](NOTICE.md) says what it covers and who holds the
copyright on what. What is *not* covered by it is listed here.

## In the source tree (`nxnative/dm/third_party/`)

Each directory holds the component's own license file; `nxnative/dm/third_party/README.md`
describes what every one of them is, which version it is and where it is used.

| Component | License | Version | Origin | License text |
|---|---|---|---|---|
| `ryujinx/` | MIT | Ryujinx 1.3.2 (local changes in `ryujinx/README.md`) | https://github.com/Ryujinx/Ryujinx | `ryujinx/LICENSE.txt`, and `ryujinx/src/Spv.Generator/LICENSE` for that subproject |
| `libvpx/` | BSD 3-Clause + patent grant | v1.17.0 | https://chromium.googlesource.com/webm/libvpx | `libvpx/LICENSE`, patent grant in `libvpx/PATENTS` |
| `libadrenotools/` | BSD 2-Clause | — | https://github.com/bylaws/libadrenotools | `libadrenotools/LICENSE` |
| `vulkan-headers/` | Apache-2.0 or MIT (your choice) | Vulkan-Headers 1.4.363 | https://github.com/KhronosGroup/Vulkan-Headers | `vulkan-headers/LICENSE.md` |
| `bcdec/` | MIT or the Unlicense (your choice) | 0.985 | https://github.com/iOrange/bcdec | `bcdec/LICENSE` |
| `stb_vorbis/` | MIT or public domain (your choice) | 1.22 | https://github.com/nothings/stb | `stb_vorbis/LICENSE` |
| `flip/` | BSD 3-Clause | — | https://github.com/NVlabs/flip | `flip/LICENSE` |
| `macnativegames/` | MIT | — | MacNativeGames contributors | `macnativegames/LICENSE` |

## In the source tree, outside `third_party/`

| Component | License | Where | License text |
|---|---|---|---|
| `nvn.h` (the NVN API declarations) | MIT, Copyright (c) 2020 h1k421 | `nxnative/dm/gfx/nvn/include/nvn.h` | in the file header |
| The layout size algorithm ported from deko3d | zlib, Copyright (C) 2018-2020 fincs | `nxnative/dm/gfx/nvn/nvn_tex.c` | in the file header |
| Two adaptations from MacNativeGames (MIT) | MIT | `nxnative/dm/gfx/nvn/nvn_mtl.m`, `nxnative/dm/gfx/tools/dmsh_xlate/Program.cs` | `nxnative/dm/third_party/macnativegames/LICENSE` |
| `stb_image.h` (2.23), `stb_image_write.h` (1.13), `tinyexr.h` | MIT / public domain | `nxnative/dm/third_party/flip/tool/` | in each file's header |
| DroidSansFallbackFull | Apache-2.0 | `nxnative/dm/tools/DroidSansFallbackFull.ttf` | `nxnative/dm/tools/DroidSansFallbackFull.NOTICE` |
| OpenSans-Regular | Apache-2.0 | `nxnative/dm/tools/OpenSans-Regular.ttf` | `nxnative/dm/tools/OpenSans-Regular.NOTICE` |
| The shared font the app ships (`shared_cjk.ttf`, built from the two above by `dm/tools/cjk_font.py`) | Apache-2.0 | `nxnative/dm/tools/shared_cjk.ttf` | the two NOTICE files above |
| The SGSR upscaler (the host's super resolution pass, from Qualcomm) | BSD-3-Clause | `nxnative/dm/android/shaders/` | `nxnative/dm/android/shaders/sgsr1.LICENSE` |
| The Lossless Scaling frame-generation pass graph, adapted from lsfg-vk v1.0.0 | MIT | `nxnative/dm/android/gfx_vk_lsfg.c` | `nxnative/dm/android/gfx_vk_lsfg-LICENSE.txt` |

The frame generation in this build is the MIT-licensed pass graph above; the
player supplies the commercial DLL separately, and no copyleft component beyond
the repository's own code is linked into the host. The APK as a whole is still
distributed under GPL-3.0-or-later, because that is the license of the
repository's own code. See [android/NOTICE.md](android/NOTICE.md).

## Shipped as binaries

These are redistributed as compiled binaries, so their license text travels
with them.

| Component | License | Where it ships | License text |
|---|---|---|---|
| The shader translation tool `dmsh_xlate` and its .NET dependencies (Humanizer, MessagePack, Gommon, Microsoft.IO.RecyclableMemoryStream, System.CodeDom) | MIT | `nxnative/dm/gfx/tools/dmsh_xlate_bin/` | `nxnative/dm/gfx/tools/dmsh_xlate_bin/NOTICE.md` and `LICENSES/` beside it |
| `nx_extract` (the NSP reader) and LibHac 0.19.0 | GPL-3.0-or-later (its own code); LibHac is MIT | built from `nxnative/dm/tools/nx_extract/`, restored from NuGet | the repository's [LICENSE](LICENSE); the LibHac package is MIT |
| The .NET runtime the phone app ships | MIT | the app's environment archive (`payload.pkg`, at `tool/toolchain/dotnet`) | the .NET runtime's own terms, fetched from Microsoft |
| nx2marquee's built-in emulation runner: NX Redux's fork of LibretroDroid (Filippo Scognamiglio), with Oboe (Apache-2.0), libretro-common (MIT), rcheevos (MIT), libchdr (BSD-3-Clause), libsamplerate (BSD-2-Clause), SoundTouch (LGPL-2.1), glslang (BSD-3-Clause and others), SPIRV-Cross (Apache-2.0), LZ4 (BSD-2-Clause) and libadrenotools (BSD-2-Clause) | GPL-3.0 | built from `android/libretrodroid/` (its native dependencies are git submodules) into the APK's `libretrodroid.so` | `android/libretrodroid/README.md`, `emulation/LICENSES/libretrodroid-native.txt`, each submodule's own licence |
| Peanuts Native (igawa6/peanuts-native): its Android app's Java and resources, its on-device packer, Mistel (MIT), and its release APK's compiled engine and assets | GPL-3.0 (Mistel MIT) | `peanuts/` (sources at the release's tag), built as `android/peanuts`; the engine from the release APK, staged by the Android app workflow | `peanuts/LICENSE`, `peanuts/NOTICE-android.md`, `peanuts/README.md` |
| The letters and icons of the menu over a 3DS game, as the picture `assets/fonts/menu.glyphs` that `pocket/engine/0006-a-menu-to-touch.patch` puts in the engine: Figtree (the Figtree Project Authors, https://github.com/erikdkennedy/figtree) and a few of Google's Material Symbols (https://github.com/google/material-design-icons, by way of npm's material-symbols 0.51.0) | SIL Open Font License 1.1; Apache-2.0 | built into the engine by `pocket/engine/build.sh` | `android/app/src/main/assets/licenses/figtree-OFL.txt` and `material-symbols-Apache-2.0.txt` beside it |
| Pocket Native (whovian64/pocket-native): its Android app's Java, its engine (built on fearkov's zakuro) compiled from the release's source with nx2marquee's changes to it, and its release APK's assets (the games' profiles, the Turnip driver, libadrenotools). Multiplayer code from Pocket Native by whovian (https://github.com/whovian64/pocket-native) | MIT; its multiplayer code GPL-3.0; the parts its `THIRD_PARTY_LICENSES.txt` lists each their own. Its logo is not under its licence and is left out | `pocket/` (sources at the release's tag), built as `android/pocket`; the engine from the commit in `pocket/release.properties` and the patches in `pocket/engine`, compiled by `fork-pocket-engine.yml`; the assets from the release APK, staged by the Android app workflow | `pocket/LICENSE`, `pocket/CREDITS.md`, `pocket/README.md`, and the APK's `assets/pocket/THIRD_PARTY_LICENSES.txt` |
| The 3DS engine's one-screen view of the Pokémon games: a battle's buttons in Sun, Moon, Ultra Sun and Ultra Moon, how they are cut out and drawn, from FullDex's add-on for Ultra Sun and Ultra Moon (mamesj/fulldex, `tools/pc/usum-addon`, by CharizardMT and FullDex's contributors); the textures the games' menus are told by, their hash, where X's and Y's battles have their bag, their party and what is behind those, where the older games have their arrow, and what of the top screen some pages have, from FullDex's emulator for 3DS games (`emu3ds`, by mamesj, as of its version 2.0 in development); what the games' other screens are told by, and the outlines of the X menu's buttons in X, Y, Omega Ruby and Alpha Sapphire and of X's in a battle, from Ropeaway (Ropeaway/ropeaway, `linux/n3ds`, by its contributors); the names of Omega Ruby's parts, and how a question's answers, the save card and the X menu's keys look and where they are in Ultra Sun and Ultra Moon, from usum-onescreen (tylergraydev/usum-onescreen) | GPL-3.0-or-later (FullDex); GPL-3.0 (Ropeaway, usum-onescreen) | `pocket/engine/0002-made-for-one-screen.patch`, compiled into `libpocketnative.so` with the row above, which is under the GPL-3.0 as a whole for it | the repository's [LICENSE](LICENSE), `pocket/README.md` |
| Fulldex (mamesj/fulldex, derived from ClickingMaster/ssrecomp): its Android app's Java, and its release APK's compiled program (with melonDS and mGBA) and tables of functions | GPL-3.0-or-later; mGBA MPL-2.0 | `fulldex/` (sources at the release's tag), built as `android/fulldex`; the program from the release APK, staged by the Android app workflow | `fulldex/LICENSE`, `fulldex/NOTICE`, `fulldex/LICENSE-mGBA.txt`, `fulldex/README.md`, and the APK's `assets/fulldex/` (its fonts' licences) |
| Swap2-Native (mamcjr/Swap2-Native, a fork of moceure's Banana Native, itself of seedds' nxnative): its Android app's Java and resources, and its release APK's compiled engine and assets, without Qualcomm's QNN runtime | GPL-3.0-or-later as an app; its files MIT by default, the frame generation and the shader translator GPL-3.0-or-later, the parts its notice lists each their own | `swap2/` (sources at the release's tag, under names of their own), built as `android/swap2`; the engine from the release APK, staged by the Android app workflow | `swap2/LICENSE`, `swap2/NOTICE.md`, `swap2/NOTICE-android.md`, `swap2/README.md` |
| SDL 2.32.10 (Sam Lantinga and others): its Android Java, and the library Fulldex's release is built with | Zlib | `fulldex/src/main/java/org/libsdl/`; `libSDL2.so` from Fulldex's release APK | `fulldex/LICENSE-SDL2.txt` |
| nx2marquee's built-in emulation cores: FCEUmm, Snes9x, Gambatte, mGBA, melonDS DS, Mupen64Plus-Next, Beetle VB, PokeMini, Azahar, Dolphin, built from NX Redux's pinned recipes and patches | each core's own (GPL-2.0 or GPL-3.0 for most; see each licence) | built from `emulation/cores/` by the Android app workflow into the APK's `lib<core>_libretro_android.so` | the APK's `assets/emulation/licenses/` (each core's licence, collected by the build) and `emulation/LICENSES/` |

## Fetched at run time or imported by the player, never shipped

| Component | License | Note |
|---|---|---|
| The Vulkan driver a player picks (Mesa Turnip and others) | their own | The player supplies the driver; the app never ships one it does not have the rights to. |
| The Android NDK, the .NET SDK and platform-tools | their own terms (Apache-2.0, MIT, Apache-2.0) | Downloaded by the Setup tab from Google and Microsoft. |
| The Python modules the phone app ships (lz4, capstone, pillow, fonttools, pyyaml, pycryptodome, backports.zstd) | permissive (BSD, MIT, Apache-2.0) | Fetched as wheels at build time into the APK's payload. |
| The `kuake` CLI (the Quark drive's file manager) | AGPL-3.0-or-later | Fetched by the release pipeline when it publishes a version to the netdisks (`python3 -m devtools.netdisk install`, into `tools/kuake/`, which is not committed). It is run as a program, not linked into anything here, and it is not in this repository, in any bundle or in the APK. Upstream: https://github.com/zhangjingwei/kuake_cli |

## The game's own content

None of it is here. The repository holds no game files, no keys, no firmware
and no extracted game assets, and the tool never downloads them. The game
profiles hold interoperation metadata only: shader key hashes, offsets inside a
module, and patch stubs of at most a few bytes of machine code. The README
says what each of them is.
