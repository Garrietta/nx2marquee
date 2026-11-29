// The pause menu's shared functionality (overlay-menu, openspec/changes/imgui-overlay-menu):
// what a menu does, apart from drawing — hold and release the game, quit, and the player's
// settings. Nothing here knows about ImGui, SDL or JNI: the UI module (dmui.c) and each
// platform's front end call this, and each platform keeps its own input and lifecycle.
//
// Settings are the player's settings.txt (KEY=VALUE lines, the app's existing format, so an
// old install's values survive the menu's rewrite). There is one store and no second runtime
// copy: gets read the file, sets rewrite it (tmp + rename). Phase 1 writes it next to the
// game's root (DM_ROOT); Android passes its files folder through dm_menu_set_dir when the
// same menu lands there.
#pragma once

// Hold or release the game while the menu is open: the guest clock freezes, the audio output
// and the movie decoders suspend — the app front end's hold_sync order (hle_movie, hle_audio,
// hle_os). Release runs the three in reverse.
void dm_menu_hold(int on);

// Quit to the launcher: the host's orderly stop (audio suspended, graphics drained, exit 0) —
// the same path the window's close button takes. Never blocks on the caller's own thread.
void dm_menu_quit(void);

// The operation mode (hle_oe.c): 0 handheld, 1 docked. The menu shows and toggles it; a toggle
// changes it live (dm_set_opmode, which notifies the game if it asked for the notification) and
// persists it as the `docked` setting, which the front end applies as DM_OPMODE before the guest
// starts (dm_opmode reads DM_OPMODE once, at the host's first query).
int  dm_menu_opmode(void);
void dm_menu_set_opmode(int m);

// A controller's face buttons by their label (1: an Xbox controller's A is the game's A) or by
// their position (0: Nintendo layout, the right one is A) — the old overlay menu's Face buttons
// row (settings.txt `labels=`, -1/unset: DM_PAD_LABEL or DM_PAD_XBOX in env.txt decides, else
// position). The front's pad mapping, the menu's own confirm/back and the guides' button glyphs
// all follow it. The row writes an explicit 0/1; -1 is only ever the unset state.
int  dm_menu_labels(void);

// The menu's own confirm/back as physical face-button positions (0 bottom, 1 right), for the
// front's menu routing and the guides' glyphs: the `menu_confirm` setting — 0 follows the Face
// buttons row (confirm is the mapped A), 1 the bottom button confirms (Xbox menu habit),
// 2 the right one (Nintendo menu habit). MHGURecomp's menu.confirm, same idea.
void dm_menu_confirm_pos(int *ok, int *back);

// The player's settings: one int per key. The file lives in dm_menu_set_dir()'s folder (default:
// DM_ROOT), written through on every set; any unknown line (including over-4KB ones) is preserved
// via getline, and a failed read/write/close/rename leaves the original file untouched.
//
// The settings the render thread and the menu read every frame ("fps", "sr", "sharpness") are
// cached in cross-thread atomics: a get is served from the cache (loaded lazily on the first get,
// refreshed after each successful save, invalidated by dm_menu_set_dir / dm_menu_settings_reload),
// so the present-thread poller never opens the file. Each cached key has a fixed default and legal
// range (loaded and stored values are clamped to it); a get on a cached key ignores the passed def.
// A key not in the cache is cold: read from the file on each get.
//
// dm_menu_setting_set returns 0 when the file really holds the new value, -1 on any failure (the
// original is kept) — the menu must not show a change as saved when it returns -1.
int  dm_menu_setting_get(const char *key, int def);
int  dm_menu_setting_set(const char *key, int value);
void dm_menu_settings_reload(void);   // re-read settings.txt from disk on the next cached-key get
void dm_menu_setting_default(const char *key, int def);   // a hot key's platform default, set at boot before the first get (Android's DM_TOUCH hides the gamepad)

// Where settings.txt lives. Call once at front start-up; Android hands over its files folder
// (phase 2), Linux keeps the default.
void dm_menu_set_dir(const char *dir);
