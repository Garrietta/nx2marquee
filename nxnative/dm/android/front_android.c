// Android port: the host front end (dm/host/front.h), in two forms.
//   dmhost executable (adb shell): headless, the guest runs on the calling thread as on the Mac without DM_WINDOW; no window, no input, no text entry.
//   libdmhost.so in the app (a NativeActivity, no Java): ANativeActivity_onCreate lays out the game's files in the app's external files folder
//   (/sdcard/Android/data/<package>/files: mods/ = the rewritten modules, RomFS/ (or env.txt's DM_ROMFS: romfs_readable), shaders.dmsv; env.txt = KEY=VALUE switches; log.txt = the log), keeps saves in
//   internal storage, and starts the host on a thread of its own. The window goes to the Vulkan backend's swapchain (dm_front_window); game controllers
//   (KEYCODE_BUTTON_*, sticks, triggers, hat) are each a player of their own, the first one used player 1 (pad_slots.h); touches go to the game's touch screen and
//   the touch gamepad is player 1's; shaking the device shakes player 1's controller and turning it turns the controller's six-axis sensor (the gyroscope);
//   leaving and coming back pauses as on iOS.
#include "dm.h"
#include "front.h"
#include "dm_input.h"
#include "front_input.h"   // the plain-data input surface: the core below, the shells feed it
#include "locale_android.h"   // select_game_language: the game's language from the device's locale
#include "pad_slots.h"
#include "overlay_layout.h"
#include "stick_axis.h"
#include "pixel_font.h"
#include "saves_android.h"
#include "dmui.h"   // menu/dmui.h: the shared pause menu's UI module (openspec overlay-menu D9)
#include "dm_menu.h"   // menu/dm_menu.h: the one settings store (dm_menu_setting_get/set) and the hold/quit actions
#include <math.h>
#include <time.h>
#include <android/asset_manager.h>
#include <android/configuration.h>
#include <android/input.h>
#include "external_input_event.h"
#include <android/log.h>
#include <android/looper.h>
#include <android/native_activity.h>
#include <android/window.h>
#include <android/native_window.h>
#include <android/native_window_jni.h>
#include <android/sensor.h>
#include <errno.h>
#include <dlfcn.h>
#include <jni.h>
#include <pthread.h>
#include <stdio.h>
#include <stdlib.h>
#include <sys/mman.h>
#include <stdatomic.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>
#include <sys/stat.h>
#include <sys/system_properties.h>
#include <unistd.h>

void front_run(void (*guest)(void)) { guest(); }
void *front_metal_layer(void) { return NULL; }
int front_screen_max_fps(void) { return 0; }
void front_screen_match(int fps) { (void)fps; }
// front_text_input (the game's software keyboard, hle_swkbd.c) is further down, with the text entry

// ---------------- the app ----------------
// 宿主上下文：两种形态都填——NativeActivity 形态由 onCreate 从 act 取，App 的 JNI 形态由适配层取。
// （Java 方法回调、APK 资产、温度/手柄热插拔的监视线程都要用。）
static struct {
    JavaVM *vm;
    JNIEnv *env;             // 主线程的 env（只在主线程调用点用；别的线程自己 Attach）
    jobject activity;        // 宿主活动的 Java 对象（Java 方法回调的 this）
    AAssetManager *assets;   // APK 的资产（主题与字体；App 形态是 App 自己的）
    char internal[512];      // 内部目录（存档与临时文件）
} g_host;
static jmethodID g_audio_menu_method;
int dm_menu_audio_available(void) { return g_audio_menu_method != NULL; }
AAssetManager *dm_front_assets(void) { return g_host.assets; }   // the APK's assets (overlay_theme.c: the gamepad's theme)
static pthread_mutex_t g_win_mu = PTHREAD_MUTEX_INITIALIZER;
static ANativeWindow *g_win, *g_external_win;
static _Atomic int g_external_active;
static _Atomic unsigned g_external_epoch;
static _Atomic uint64_t g_ext_buttons, g_ext_presses;
static _Atomic int g_ext_lx, g_ext_ly, g_ext_rx, g_ext_ry, g_ext_menu;
ANativeWindow *dm_front_window(void) { pthread_mutex_lock(&g_win_mu); ANativeWindow *w = g_external_win ? g_external_win : g_win; pthread_mutex_unlock(&g_win_mu); return w; }
static ANativeWindow *phone_window(void) { pthread_mutex_lock(&g_win_mu); ANativeWindow *w = g_win; pthread_mutex_unlock(&g_win_mu); return w; }
int dm_external_active(void) { return atomic_load(&g_external_active); }
__attribute__((weak)) void vk_window_lost(void) {}   // the backend lets go of the window's swapchain before the window goes
static void on_window_created(ANativeActivity *a, ANativeWindow *w) { (void)a; pthread_mutex_lock(&g_win_mu); g_win = w; pthread_mutex_unlock(&g_win_mu); }
static void on_window_destroyed(ANativeActivity *a, ANativeWindow *w) { (void)a; (void)w; pthread_mutex_lock(&g_win_mu); g_win = NULL; pthread_mutex_unlock(&g_win_mu); vk_window_lost(); }
JNIEXPORT void JNICALL Java_org_nx2a_ExternalActivity_externalSurface(JNIEnv *env, jclass cls, jobject surface) {
    (void)cls;
    ANativeWindow *next = surface ? ANativeWindow_fromSurface(env, surface) : NULL;
    pthread_mutex_lock(&g_win_mu); ANativeWindow *old = g_external_win; g_external_win = next; atomic_fetch_add(&g_external_epoch, 1); atomic_store(&g_external_active, next != NULL); pthread_mutex_unlock(&g_win_mu);
    vk_window_lost();
    if (old) ANativeWindow_release(old);
    if (!next) { atomic_store(&g_ext_buttons, 0); atomic_store(&g_ext_presses, 0); atomic_store(&g_ext_menu, 0); dm_input_set(0, 0, 0, 0, 0); }
}

void dm_focus_set(int st); void dm_audio_suspend(int on); void guest_clock_freeze_for(int reason, int on); void dm_gfx_suspend(int on);
// ---- settings (the pause menu's), kept in the files folder as KEY=VALUE lines ----
// One store (openspec overlay-menu D9): dm_settings_store.c owns settings.txt — the menu writes it,
// this front reads it through dm_menu_setting_get (the hot keys are cached there, so the per-frame
// readers below never open the file). The layout editor's ui= rows are the one thing the store does
// not model: cust_save() rewrites exactly those lines and carries every other line over verbatim,
// the same rule the store applies to the ui= rows.
static char g_root[512];
const char *dm_front_root(void) { return g_root; }   // overlay_theme.c: the pack carries the theme as plain files (the app's play shape; an APK of its own answers from its assets when the folder lacks them)
// the menu button in play (issue #397): env.txt's DM_MENU_BUTTON=0 (porter port --no-menu-button) leaves it out, as a control the player hid (dm_overlay_hidden):
// not drawn and not touchable, on the gamepad and over the pause menu, so its corner of the screen is the game's. Back (the system's back gesture or key) and a
// controller's Home/Menu key open the menu (handle_event); the layout editor shows it darkened. The external screen's gamepad keeps it (externalOverlay)
static _Atomic int g_menu_btn = 1;
// the player's own layout (overlay_layout.h dm_overlay_custom): [0] the saved one (settings.txt ui= rows), [1] the layout editor's while it is open; per layout
// and control: x + 1, y + 1 in 1/10000 of the window's width and height (0 = the layout's place), the size factor in 1/1000 (0 = 1), 1 when hidden
#define CUST_K 4
static _Atomic int g_cust[2][2][DM_AOV_N][CUST_K], g_cust_ver, g_edit;
static const char *const LAYOUT_NAMES[2] = {"tablet", "phone"};
static int ctl_named(const char *n) { for (int i = 0; i < OV_N; i++) if (!strcmp(OV_LAYOUTS[0][i].name, n)) return i; return -1; }
int dm_opmode(void); void dm_set_opmode(int m);   // hle_oe.c: 0 handheld, 1 docked; a change reaches the game as the Switch's operation mode notification
// ---- the frame rate counter's options (overlay_layout.h fpso_*): settings.txt fps_rows (a bit a row: 1 FPS, 2 SOC, 4 BAT, 8 driver, 16 graph), fps_pos (0 top left, 1 top right,
// 2 bottom left, 3 bottom right), fps_colour (0 white, 1 yellow, 2 green, 3 cyan, 4 magenta), fps_outline (0 box, 1 none, 2 thin, 3 medium, 4 thick), fps_size (0 small,
// 1 normal, 2 large, 3 extra large). A value out of range is the default. ----
int dm_fps_opts(void) {   // gfx_vk_present.c: the counter's options, packed (fpso_*)
    return fpso_pack(dm_menu_setting_get("fps_rows", FPSO_ROWS_DEFAULT), dm_menu_setting_get("fps_pos", FPSO_TL),
                     dm_menu_setting_get("fps_colour", FPSO_WHITE), dm_menu_setting_get("fps_outline", FPSO_BOX), dm_menu_setting_get("fps_size", FPSO_NORMAL));
}
// The layout editor's persistence: the ui= rows (and the legacy menu_x/menu_y) rewritten in
// settings.txt, every other line carried over verbatim — the store's rewrites do the same for
// these rows, so the two writers never eat each other's keys. (The editor is modal: the menu's
// own writes cannot interleave with this one.)
static void cust_save(void) {
    char p[600], tmp[610]; snprintf(p, sizeof p, "%s/settings.txt", g_root); snprintf(tmp, sizeof tmp, "%s.new", p);
    FILE *f = fopen(p, "r"), *o = fopen(tmp, "w");
    if (!o) { LOG("[RED] cannot write %s", tmp); if (f) fclose(f); return; }
    char *line = NULL; size_t cap = 0; ssize_t ll; int bad = 0;
    while (f && (ll = getline(&line, &cap, f)) != -1) {
        if (!strncmp(line, "ui=", 3) || !strncmp(line, "menu_x=", 7) || !strncmp(line, "menu_y=", 7)) continue;
        if (fwrite(line, 1, (size_t)ll, o) != (size_t)ll) { bad = 1; break; }
    }
    free(line); if (f) fclose(f);
    for (int l = 0; l < 2 && !bad; l++) for (int i = 0; i < OV_N; i++) {
        _Atomic int *c = g_cust[0][l][i]; int x = atomic_load(&c[0]), y = atomic_load(&c[1]), z = atomic_load(&c[2]), hid = atomic_load(&c[3]);
        if ((x && y) || z || hid) fprintf(o, "ui=%s,%s,%d,%d,%d,%d\n", LAYOUT_NAMES[l], OV_LAYOUTS[0][i].name, x && y ? x - 1 : -1, x && y ? y - 1 : -1, z ? z : 1000, hid);
    }
    if (fflush(o) != 0 || fclose(o) != 0) bad = 1;
    if (bad) { LOG("[RED] cannot write %s: the layout is not saved", tmp); remove(tmp); return; }
    rename(tmp, p);
}
// settings.txt's ui= rows into g_cust[0] (the saved layout): the one part of the old settings_load
// the store does not model. The int keys load lazily through dm_menu_setting_get.
static void cust_load(void) {
    char p[600]; snprintf(p, sizeof p, "%s/settings.txt", g_root); FILE *f = fopen(p, "r");
    char *line = NULL; size_t cap = 0; ssize_t ll;
    while (f && (ll = getline(&line, &cap, f)) != -1) {
        if (!strncmp(line, "ui=", 3)) {   // ui=<layout>,<control>,<x>,<y>,<size>[,<hidden>]: x, y in 1/10000 of the window (-1 the layout's place), size in 1/1000
            char lay[16], name[32]; int x, y, z, hid = 0, l, i;
            if (sscanf(line + 3, "%15[^,],%31[^,],%d,%d,%d,%d", lay, name, &x, &y, &z, &hid) < 5 || (i = ctl_named(name)) < 0) continue;
            for (l = 0; l < 2 && strcmp(lay, LAYOUT_NAMES[l]); l++) {}
            if (l == 2) continue;
            if (x >= 0 && x <= 10000 && y >= 0 && y <= 10000) { atomic_store(&g_cust[0][l][i][0], x + 1); atomic_store(&g_cust[0][l][i][1], y + 1); }
            if (z >= OVE_SCALE_MIN * 1000 && z <= OVE_SCALE_MAX * 1000) atomic_store(&g_cust[0][l][i][2], z);
            if (hid == 1 && OV_LAYOUTS[l][i].kind != OV_MENU) atomic_store(&g_cust[0][l][i][3], 1);
        } else { int v;   // before the editor: the menu button's place on its own
            if (sscanf(line, "menu_x=%d", &v) == 1 && v >= 0 && v <= 10000) { int m = ctl_named("menu"); for (int l = 0; l < 2 && m >= 0; l++) atomic_store(&g_cust[0][l][m][0], v + 1); }
            else if (sscanf(line, "menu_y=%d", &v) == 1 && v >= 0 && v <= 10000) { int m = ctl_named("menu"); for (int l = 0; l < 2 && m >= 0; l++) atomic_store(&g_cust[0][l][m][1], v + 1); }
        }
    }
    free(line); if (f) fclose(f);
}
void dm_lan_android_start(ANativeActivity *act);   // lan_android.c: the Wi-Fi multicast lock for local play over the LAN (DM_LAN=1)
void dm_haptics_android_start(ANativeActivity *act, int on); void dm_haptics_android_tap(void); void dm_haptics_android_device(int id); void dm_haptics_android_set(int on);
void dm_haptics_suspend(unsigned reason, int suspended);
__attribute__((weak)) void dm_overlay_redraw(void) {}   // the backend presents the last frame again (the pause menu changed while the game is held)

// ---- holding the game: in the background and while the pause menu is open. Its clock reads wait (reason 1) and its audio goes to the silent sink ----
static _Atomic int g_running, g_bg, g_menu;
static pthread_mutex_t g_hold_mu = PTHREAD_MUTEX_INITIALIZER; static int g_held;
static _Atomic int g_ime_on;
static _Atomic int g_tx_on;   // text entry open (front_text_input): the game is held as by the menu
static void hold_sync(void) {
    pthread_mutex_lock(&g_hold_mu);
    int want = atomic_load(&g_bg) || atomic_load(&g_menu) || atomic_load(&g_tx_on) || atomic_load(&g_ime_on);
    if (want != g_held) { g_held = want; if (want) { dm_movie_hold(1); dm_audio_suspend(1); guest_clock_freeze_for(1, 1); } else { guest_clock_freeze_for(1, 0); dm_audio_suspend(0); dm_movie_hold(0); } }
    pthread_mutex_unlock(&g_hold_mu);
}
static void shake_sensor(int on);   // the accelerometer, off in the background (input, below)
static void go_background(void) { if (!atomic_load(&g_running) || atomic_exchange(&g_bg, 1)) return; dm_focus_set(2); dm_focus_set(3);   // through OutOfFocus, as a game sees HOME and then the suspension (front_mac.m does the same)
    hold_sync(); dm_gfx_suspend(1); shake_sensor(0); }
static void go_foreground(void) { if (!atomic_load(&g_running) || !atomic_exchange(&g_bg, 0)) return; dm_gfx_suspend(0); hold_sync(); dm_focus_set(2); shake_sensor(1); }
void dm_perf_gpu_release(void);   // perf_android.c: the GPU's clock control back to its governor (DM_GPU_TURBO)
// The clock control goes back after go_background: its dm_gfx_suspend waits for the presents in progress, and one of them could otherwise set the GPU's power control again
static void on_pause(ANativeActivity *a) { (void)a; go_background(); dm_perf_gpu_release(); }
// Back in front, the game is out of focus until the window has the input focus again (Android sends it after onResume): without this it stayed OutOfFocus for good,
// and Blasphemous 2's Unity, which asks for focus notifications, kept its title paused and ignored every press after a trip to another app. A window losing focus while in
// front (a system dialog, the notification shade) is OutOfFocus as on the Switch's HOME overlay
// The system bars off the screen: AWINDOW_FLAG_FULLSCREEN hides the status bar only, so on a device with three-button or gesture navigation the bar (Back, Home, Recents)
// sat over the bottom of the picture and the touch controls. Immersive-sticky full screen hides both: an edge swipe shows them until they slide away again. Asked again each
// time the window gets the focus back (a dialog, the notification shade or another app brings the bars back) and at each resume. Through JNI on the main thread (the
// app has no Java of its own): getWindow().getDecorView().setSystemUiVisibility(IMMERSIVE_STICKY | FULLSCREEN | HIDE_NAVIGATION | LAYOUT_STABLE | LAYOUT_FULLSCREEN |
// LAYOUT_HIDE_NAVIGATION), deprecated since Android 11 but still honoured. DM_IMMERSIVE=0 (env.txt) leaves the bars as before. The idea is droidplay-core b4557945f's
static void immersive(ANativeActivity *a) {
    static int on = -1; if (on < 0) { const char *e = getenv("DM_IMMERSIVE"); on = !(e && *e == '0'); }
    if (!on || !a || !a->env || !a->clazz) return;
    JNIEnv *E = a->env; jobject w = NULL, d = NULL; int ok = 0;
    jclass ca = (*E)->GetObjectClass(E, a->clazz); jmethodID gw = ca ? (*E)->GetMethodID(E, ca, "getWindow", "()Landroid/view/Window;") : NULL;
    if (gw && !(*E)->ExceptionCheck(E)) w = (*E)->CallObjectMethod(E, a->clazz, gw);
    if (w && !(*E)->ExceptionCheck(E)) { jclass cw = (*E)->GetObjectClass(E, w); jmethodID gd = cw ? (*E)->GetMethodID(E, cw, "getDecorView", "()Landroid/view/View;") : NULL;
        if (gd && !(*E)->ExceptionCheck(E)) d = (*E)->CallObjectMethod(E, w, gd); }
    if (d && !(*E)->ExceptionCheck(E)) { jclass cv = (*E)->GetObjectClass(E, d); jmethodID sv = cv ? (*E)->GetMethodID(E, cv, "setSystemUiVisibility", "(I)V") : NULL;
        if (sv && !(*E)->ExceptionCheck(E)) { (*E)->CallVoidMethod(E, d, sv, (jint)(0x1000 | 0x4 | 0x2 | 0x100 | 0x400 | 0x200)); ok = !(*E)->ExceptionCheck(E); } }
    if ((*E)->ExceptionCheck(E)) (*E)->ExceptionClear(E);
    static int said; if (!said++) { if (ok) LOG("[front] system bars hidden, immersive-sticky (DM_IMMERSIVE=0 leaves them)"); else LOG("[RED] [front] the system bars could not be hidden (setSystemUiVisibility failed)"); }
}
static void on_window_focus(ANativeActivity *a, int focused) { if (focused) immersive(a); if (atomic_load(&g_running) && !atomic_load(&g_bg)) dm_focus_set(focused ? 1 : 2); }
// A save manager's request, or a RomFS the app cannot read (romfs_readable), asked the app to end (ANativeActivity_onCreate): Activity.finish() when it is resumed, through JNI on the main thread.
// ANativeActivity_finish, from onCreate or from here, left the activity on the screen (Y700, Android 16), and porter's am start -W waited out its timeout
static int g_quit;
static void act_finish(ANativeActivity *a) {
    JNIEnv *E = a->env; jclass c = (*E)->GetObjectClass(E, a->clazz); jmethodID m = c ? (*E)->GetMethodID(E, c, "finish", "()V") : NULL;
    if (m) (*E)->CallVoidMethod(E, a->clazz, m);
    if (!m || (*E)->ExceptionCheck(E)) { (*E)->ExceptionClear(E); LOG("[RED] Activity.finish() failed: the app ends itself"); _exit(0); }
}
// #294: Game Mode can change while the app is paused. Query on every resume, including NativeActivity without Java helpers.
extern void dm_perf_game_mode(int mode);
static void activity_game_mode(ANativeActivity *a) {
    int mode = 0; JNIEnv *E = a->env;
    if (a->sdkVersion >= 31) {
        if ((*E)->PushLocalFrame(E, 8) < 0) (*E)->ExceptionClear(E);
        else {
            do {
                jclass c = (*E)->GetObjectClass(E, a->clazz); if ((*E)->ExceptionCheck(E) || !c) break;
                jmethodID service = (*E)->GetMethodID(E, c, "getSystemService", "(Ljava/lang/String;)Ljava/lang/Object;"); if ((*E)->ExceptionCheck(E) || !service) break;
                jstring name = (*E)->NewStringUTF(E, "game"); if ((*E)->ExceptionCheck(E) || !name) break;
                jobject manager = (*E)->CallObjectMethod(E, a->clazz, service, name); if ((*E)->ExceptionCheck(E) || !manager) break;
                c = (*E)->GetObjectClass(E, manager); if ((*E)->ExceptionCheck(E) || !c) break;
                jmethodID get = (*E)->GetMethodID(E, c, "getGameMode", "()I"); if ((*E)->ExceptionCheck(E) || !get) break;
                int value = (*E)->CallIntMethod(E, manager, get); if ((*E)->ExceptionCheck(E)) break;
                mode = value;
            } while (0);
            if ((*E)->ExceptionCheck(E)) (*E)->ExceptionClear(E);
            (*E)->PopLocalFrame(E, NULL);
        }
    }
    dm_perf_game_mode(mode);   // absent service / older Android keeps the standard policy
}
static void on_resume(ANativeActivity *a) { if (g_quit) { act_finish(a); return; } immersive(a); activity_game_mode(a); go_foreground(); }
static void on_destroy(ANativeActivity *a) { (void)a; dm_perf_gpu_release(); _exit(0); }   // one game per process

// ---- input ----
static AInputQueue *g_queue; static ALooper *g_ilooper;
// Java's dialog has its own input channel; hand its events to the normal input thread.
typedef struct ext_touch { const AInputEvent *event; struct ext_touch *next; unsigned epoch; } ext_touch;
static pthread_mutex_t g_ext_touch_mu = PTHREAD_MUTEX_INITIALIZER;
static ext_touch *g_ext_touch_head, *g_ext_touch_tail;
static _Atomic int g_ext_touch_enabled;
typedef const AInputEvent *(*motion_from_java_fn)(JNIEnv *, jobject);
typedef const AInputEvent *(*key_from_java_fn)(JNIEnv *, jobject);
typedef void (*input_release_fn)(const AInputEvent *);
static motion_from_java_fn g_motion_from_java;
static key_from_java_fn g_key_from_java;
static input_release_fn g_input_release;
static pthread_once_t g_ext_touch_once = PTHREAD_ONCE_INIT;
static void ext_touch_init(void) {
    g_motion_from_java = (motion_from_java_fn)dlsym(RTLD_DEFAULT, "AMotionEvent_fromJava");
    g_key_from_java = (key_from_java_fn)dlsym(RTLD_DEFAULT, "AKeyEvent_fromJava");
    g_input_release = (input_release_fn)dlsym(RTLD_DEFAULT, "AInputEvent_release");
}
static jboolean external_event(JNIEnv *env, jobject java_event, int key, int touch) {
    pthread_once(&g_ext_touch_once, ext_touch_init);
    if (!java_event || !dm_external_active() || !g_input_release || (key ? !g_key_from_java : !g_motion_from_java)) return JNI_FALSE;
    unsigned epoch = atomic_load(&g_external_epoch);
    const AInputEvent *event = key ? g_key_from_java(env, java_event) : g_motion_from_java(env, java_event);
    ext_touch *item = event ? malloc(sizeof *item) : NULL;
    if (!item) { if (event) g_input_release(event); return JNI_FALSE; }
    *item = (ext_touch){event, NULL, epoch};
    pthread_mutex_lock(&g_ext_touch_mu);
    if (g_ext_touch_tail && g_ext_touch_tail->epoch == item->epoch && external_moves_match(g_ext_touch_tail->event, event)) {
        g_input_release(g_ext_touch_tail->event); g_ext_touch_tail->event = event; free(item);
    } else {
        if (g_ext_touch_tail) g_ext_touch_tail->next = item; else g_ext_touch_head = item;
        g_ext_touch_tail = item;
    }
    if (touch) atomic_store(&g_ext_touch_enabled, 1);
    pthread_mutex_unlock(&g_ext_touch_mu);
    if (g_ilooper) ALooper_wake(g_ilooper);
    return JNI_TRUE;
}
JNIEXPORT jboolean JNICALL Java_org_nx2a_ExternalActivity_externalTouch(JNIEnv *env, jclass cls, jobject event) { (void)cls; return external_event(env, event, 0, 1); }
JNIEXPORT jboolean JNICALL Java_org_nx2a_ExternalActivity_externalControllerKey(JNIEnv *env, jclass cls, jobject event) { (void)cls; return external_event(env, event, 1, 0); }
JNIEXPORT jboolean JNICALL Java_org_nx2a_ExternalActivity_externalControllerMotion(JNIEnv *env, jclass cls, jobject event) { (void)cls; return external_event(env, event, 0, 0); }
void dm_audio_route_device(int32_t id);
int32_t dm_aaudio_get_device(void);
JNIEXPORT void JNICALL Java_org_nx2a_ExternalActivity_externalAudio(JNIEnv *env, jclass cls, jint id) { (void)env; (void)cls; dm_audio_route_device(id); }
JNIEXPORT jint JNICALL Java_org_nx2a_ExternalActivity_externalAudioSelected(JNIEnv *env, jclass cls) { (void)env; (void)cls; return dm_aaudio_get_device(); }
JNIEXPORT void JNICALL Java_org_nx2a_ExternalActivity_externalHaptic(JNIEnv *env, jclass cls) { (void)env; (void)cls; dm_haptics_android_tap(); }
JNIEXPORT void JNICALL Java_org_nx2a_ExternalActivity_externalInput(JNIEnv *env, jclass cls, jlong buttons, jint lx, jint ly, jint rx, jint ry, jboolean menu) {
    (void)env; (void)cls;
    uint64_t old = atomic_exchange(&g_ext_buttons, (uint64_t)buttons);
    atomic_fetch_or(&g_ext_presses, (uint64_t)buttons & ~old);
    if (((uint64_t)buttons & ~old) || menu) dm_haptics_android_tap();
    atomic_store(&g_ext_lx, lx); atomic_store(&g_ext_ly, ly); atomic_store(&g_ext_rx, rx); atomic_store(&g_ext_ry, ry);
    if (menu) atomic_fetch_add(&g_ext_menu, 1);
    if (g_ilooper) ALooper_wake(g_ilooper);
}
// Each controller is a player of its own, as on the Mac (front_mac.m): it takes a slot (pad_slots.h) the first time it sends input that counts (a mapped key, or
// an axis past its dead zone or threshold: a device that says it is a gamepad and sends nothing or only idle reports takes none, issues #22 and #210), player 1
// first. Only a controller as pad_watch counts one takes a slot (not virtual, a gamepad or a joystick); every other device's input (a keyboard's or a remote's keys,
// `adb shell input`) is player 1's, as before. A controller that comes back gets its player back by its InputDevice descriptor (read at its first input, pad_key_now,
// as a DualSense sends input before pad_watch sees it), also when it comes back under a new id before pad_watch's next poll freed the old one, and pad_watch frees
// the slot when the device goes. The touch gamepad, shaking and the game's rumble stay player 1's. DM_PAD_MERGE=1: every controller is player 1, as before
static uint64_t g_btn[DM_PLAYERS]; static float g_ax[DM_PLAYERS][8]; static int g_pad_used;   // per player: lx ly rx ry lt rt hatx haty
static pad_slots g_slots; static int g_pad_merge = -1;
static struct { int id; char key[64]; } g_dev_key[16]; static int g_ndev_key;   // each controller's descriptor (its name when it has none), from pad_watch
static pthread_mutex_t g_slot_mu = PTHREAD_MUTEX_INITIALIZER;   // the slots, the keys and the per-player state: the input thread and pad_watch
static int jx(JNIEnv *E) { if (!(*E)->ExceptionCheck(E)) return 0; (*E)->ExceptionClear(E); return 1; }
static JavaVM *g_vm; static jclass g_in_cls; static jmethodID g_in_get, g_in_desc, g_in_name, g_in_src, g_in_virt;   // InputDevice for the input thread (input_thread attaches it)
static void pad_key_now(int id, char *out, size_t n) {   // input thread: a controller's descriptor (its name when it has none) before pad_watch learns it; "" when unknown
    JNIEnv *E = NULL; out[0] = 0;
    if (!g_vm || !g_in_cls || (*g_vm)->GetEnv(g_vm, (void **)&E, JNI_VERSION_1_6) != JNI_OK) return;
    jobject d = (*E)->CallStaticObjectMethod(E, g_in_cls, g_in_get, id); if (jx(E) || !d) return;
    jmethodID m[2] = { g_in_desc, g_in_name };
    for (int k = 0; k < 2 && !out[0]; k++) {
        jstring s = m[k] ? (*E)->CallObjectMethod(E, d, m[k]) : NULL; const char *c = !jx(E) && s ? (*E)->GetStringUTFChars(E, s, NULL) : NULL;
        if (c) { snprintf(out, n, "%s", c); (*E)->ReleaseStringUTFChars(E, s, c); }
        if (s) (*E)->DeleteLocalRef(E, s);
    }
    (*E)->DeleteLocalRef(E, d);
}
// input thread: a device by pad_watch's test. 1: a controller (not virtual, a gamepad or a joystick); 0: not one; -1: gone (InputDevice.getDevice gives null);
// -2: unknown (Java cannot be asked on this thread)
static int pad_dev_kind(int id) {
    JNIEnv *E = NULL;
    if (!g_vm || !g_in_cls || !g_in_src || !g_in_virt || (*g_vm)->GetEnv(g_vm, (void **)&E, JNI_VERSION_1_6) != JNI_OK) return -2;
    jobject d = (*E)->CallStaticObjectMethod(E, g_in_cls, g_in_get, id); if (jx(E)) return -2; if (!d) return -1;
    jint src = (*E)->CallIntMethod(E, d, g_in_src); jboolean virt = (*E)->CallBooleanMethod(E, d, g_in_virt); int bad = jx(E);
    (*E)->DeleteLocalRef(E, d);
    return bad ? -2 : !virt && ((src & AINPUT_SOURCE_GAMEPAD) == AINPUT_SOURCE_GAMEPAD || (src & AINPUT_SOURCE_JOYSTICK) == AINPUT_SOURCE_JOYSTICK);
}
// A physical controller's face buttons by their label (an Xbox controller's A is the game's A) instead of by their position: the game's own prompts name the button
// (A to confirm, B to go back), which an Xbox controller's labels match and its positions do not. Label or position is a property of the player's controller, not of
// the game, so it is the pause menu's Face buttons row (settings.txt labels=, kept per device), or until the player chooses there DM_PAD_LABEL=1 in env.txt
// (DM_PAD_XBOX=1, its first name, still counts). Only a controller is remapped: the on-screen gamepad sends the game's buttons as they are (the Switch layout,
// with A, B, X and Y on the buttons, as the prompts name them). The row changes it at once: the menu's own A and B follow it
static int pad_labels(void) {
    int s = dm_menu_setting_get("labels", -1); if (s >= 0) return s;
    static int on = -1;
    if (on < 0) { const char *e = getenv("DM_PAD_LABEL"); if (!e) e = getenv("DM_PAD_XBOX"); on = e && atoi(e) ? 1 : 0; }
    return on;
}
static uint64_t key_bit(int32_t k) {   // Nintendo layout by position: the bottom face button is B, the right one A (as the iOS front end maps)
    if (pad_labels()) switch (k) {   // by label instead: A is A, B is B, X is X, Y is Y (the pause menu and the text entry follow it: A confirms, B erases)
    case AKEYCODE_BUTTON_A: return DM_BTN_A; case AKEYCODE_BUTTON_B: return DM_BTN_B; case AKEYCODE_BUTTON_X: return DM_BTN_X; case AKEYCODE_BUTTON_Y: return DM_BTN_Y;
    default: break;
    }
    switch (k) {
    case AKEYCODE_BUTTON_A: return DM_BTN_B; case AKEYCODE_BUTTON_B: return DM_BTN_A; case AKEYCODE_BUTTON_X: return DM_BTN_Y; case AKEYCODE_BUTTON_Y: return DM_BTN_X;
    case AKEYCODE_BUTTON_L1: return DM_BTN_L; case AKEYCODE_BUTTON_R1: return DM_BTN_R; case AKEYCODE_BUTTON_L2: return DM_BTN_ZL; case AKEYCODE_BUTTON_R2: return DM_BTN_ZR;
    case AKEYCODE_BUTTON_THUMBL: return DM_BTN_LS; case AKEYCODE_BUTTON_THUMBR: return DM_BTN_RS; case AKEYCODE_BUTTON_START: return DM_BTN_PLUS; case AKEYCODE_BUTTON_SELECT: return DM_BTN_MINUS;
    case AKEYCODE_DPAD_UP: return DM_BTN_UP; case AKEYCODE_DPAD_DOWN: return DM_BTN_DOWN; case AKEYCODE_DPAD_LEFT: return DM_BTN_LEFT; case AKEYCODE_DPAD_RIGHT: return DM_BTN_RIGHT;
    default: return 0;
    }
}
static int32_t axis(float v) { return dm_stick_axis(v); }
static uint64_t g_shake_btn;   // DM_BTN_SHAKE while the device is being shaken (below); input thread only
static uint64_t pad_axis_buttons(const float axes[8]) {
    uint64_t b = 0;
    if (axes[4] > 0.5f) b |= DM_BTN_ZL;
    if (axes[5] > 0.5f) b |= DM_BTN_ZR;
    if (axes[6] < -0.5f) b |= DM_BTN_LEFT;
    if (axes[6] > 0.5f) b |= DM_BTN_RIGHT;
    if (axes[7] < -0.5f) b |= DM_BTN_UP;
    if (axes[7] > 0.5f) b |= DM_BTN_DOWN;
    return b;
}
static void pad_publish(int p) {   // caller holds g_slot_mu
    uint64_t b = g_btn[p] | (p ? 0 : g_shake_btn) | pad_axis_buttons(g_ax[p]);
    int32_t lx, ly, rx, ry; dm_stick_xy(g_ax[p][0], g_ax[p][1], &lx, &ly); dm_stick_xy(g_ax[p][2], g_ax[p][3], &rx, &ry);
    dm_pad_set_player(p, b, lx, -ly, rx, -ry);   // Android's y grows downward, the Switch's upward
}
static const void *pad_owner(int id) { return (const void *)((uintptr_t)(uint32_t)id + 1); }   // the slot table's key for a device id (never null)
// Devices that sent input and hold no slot, so the input thread asks Java about each once: st 0, not a controller as pad_watch counts one (a keyboard's or a
// remote's keys, `adb shell input`'s virtual device): its input is player 1's, as all input was before, and it takes no slot; 1, a controller that has sent
// only idle reports so far (issue #210's silent system device: it never takes a player); 2, a controller refused because every player is taken (logged once,
// and asked about again only when a player is free, pad_gone). Caller holds g_slot_mu
static struct { int id, st; } g_noslot[16]; static int g_nnoslot;
// The player of a device's input: its slot, taken the first time it sends input that counts (take: a mapped key going down, or an axis past its dead zone or threshold, the
// test pad_mark_used is called on); 0 for a device that is not a controller; -1 for a controller with no player. Caller holds g_slot_mu
static int pad_player(int id, int32_t src, int take) {
    if (g_pad_merge < 0) { const char *e = getenv("DM_PAD_MERGE"); g_pad_merge = e && atoi(e) != 0; }
    if (g_pad_merge) return 0;
    int p = pad_slot_of(&g_slots, pad_owner(id)); if (p >= 0) return p;
    int i = 0; while (i < g_nnoslot && g_noslot[i].id != id) i++;
    if (i == g_nnoslot) {   // its first input: pad_watch's test (not virtual, a gamepad or a joystick); the event's source stands in when Java cannot be asked
        int k = pad_dev_kind(id);
        if (k == -2) k = id >= 0 && ((src & AINPUT_SOURCE_GAMEPAD) == AINPUT_SOURCE_GAMEPAD || (src & AINPUT_SOURCE_JOYSTICK) == AINPUT_SOURCE_JOYSTICK);
        if (i == 16) { memmove(g_noslot, g_noslot + 1, 15 * sizeof *g_noslot); i = 15; } else g_nnoslot++;
        g_noslot[i].id = id; g_noslot[i].st = k == 1;   // (gone already: pad_watch would not count it either)
        if (k != 1) LOG("[input] device %d is not a controller: its input is player 1's, and it takes no player", id);
    }
    if (!g_noslot[i].st) return 0;
    if (g_noslot[i].st == 2 || !take) return -1;
    const char *key = ""; for (int j = 0; j < g_ndev_key; j++) if (g_dev_key[j].id == id) key = g_dev_key[j].key;
    char now[64]; if (!*key) { pad_key_now(id, now, sizeof now); key = now; }
    int q = pad_slot_named(&g_slots, key);   // a fast reconnect: the same controller back under a new id before pad_watch's next poll freed the old one
    if (q >= 0) { int old = (int)((uintptr_t)g_slots.owner[q] - 1);
        if (pad_dev_kind(old) == -1) { pad_slot_free(&g_slots, g_slots.owner[q]); LOG("[input] controller (device %d) is back as device %d", old, id); } }
    p = pad_slot_take(&g_slots, pad_owner(id), key);
    if (p < 0) { g_noslot[i].st = 2; LOG("[input] controller (device %d): all %d players are taken, it is not used until one is free", id, DM_PLAYERS); return -1; }
    g_noslot[i] = g_noslot[--g_nnoslot];   // (it holds a slot now)
    g_btn[p] = 0; memset(g_ax[p], 0, sizeof g_ax[p]);
    LOG("[input] controller (device %d) is player %d (npad %#x)", id, p + 1, dm_player_npad(p));
    return p;
}
static void pad_learn(int id, const char *key) {   // pad_watch: a controller's descriptor, kept for when it takes a slot (and on the slot it holds already)
    pthread_mutex_lock(&g_slot_mu);
    int i = 0; while (i < g_ndev_key && g_dev_key[i].id != id) i++;
    if (i == 16) { memmove(g_dev_key, g_dev_key + 1, 15 * sizeof *g_dev_key); i = 15; } else if (i == g_ndev_key) g_ndev_key++;
    g_dev_key[i].id = id; snprintf(g_dev_key[i].key, sizeof g_dev_key[i].key, "%s", key);
    int p = pad_slot_of(&g_slots, pad_owner(id)); if (p >= 0) snprintf(g_slots.last[p], sizeof g_slots.last[p], "%s", key);
    pthread_mutex_unlock(&g_slot_mu);
}
static void pad_gone(int id) {   // pad_watch: the device went; its player is free, with nothing left pressed, and a controller refused for want of a player may take it
    pthread_mutex_lock(&g_slot_mu);
    int p = pad_slot_free(&g_slots, pad_owner(id));
    for (int i = 0; i < g_nnoslot; ) if (g_noslot[i].id == id) g_noslot[i] = g_noslot[--g_nnoslot]; else { if (p >= 0 && g_noslot[i].st == 2) g_noslot[i].st = 1; i++; }
    if (p >= 0) { g_btn[p] = 0; memset(g_ax[p], 0, sizeof g_ax[p]); pad_publish(p); dm_pad_players(pad_slot_mask(&g_slots) | 1); LOG("[input] player %d is free", p + 1); }
    // player 1's controller went: its rumble back to the phone until the next player 1 sends input (pad_mark_used); pad_watch hands it back only when no controller is
    // in use, so with player 2's still in use the game's rumble went to a device that was gone. (Under the lock: a controller taking player 1 next routes it after this)
    if (p == 0) dm_haptics_android_device(-1);
    pthread_mutex_unlock(&g_slot_mu);
}
// ---- the on-screen gamepad (overlay_layout.h): a pointer that goes down on a control keeps it until it lifts; every other pointer is the game's touch screen ----
static _Atomic int g_overlay = 1;   // shown until a controller sends input, restored at the next touch if enabled
static _Atomic int g_pads;          // controllers attached and used (pad_watch), for the vibration handoff
static _Atomic int g_pad_in = -1;   // the device that last sent a controller's input (handle_event), which pad_watch then counts
static _Atomic int g_knob[2][2];    // the sticks' knob offsets, in 1/10000 of the stick radius
static _Atomic int64_t g_press_t[16], g_menu_t, g_stick_t[2];   // when each overlay button (by DM_BTN_* bit), the menu button and each stick went down, 0 = not held
static _Atomic uint64_t g_touch_btn;   // the overlay buttons held, cleared by the menu or keyboard
static int64_t mono_ns(void) { struct timespec ts; clock_gettime(CLOCK_MONOTONIC, &ts); return (int64_t)ts.tv_sec * 1000000000 + ts.tv_nsec; }
// A system input device can report itself as an active controller (issues #22, #210). The saved choice must still work, and the menu must stay reachable.
int dm_overlay_visible(void) { return dm_menu_setting_get("overlay", 1) && atomic_load(&g_overlay) ? 1 : 2; }
int dm_overlay_layout(void) {   // the phone's layout in a window at least OV_PHONE_ASPECT wide for its height (overlay_layout.h)
    static int last_w = -1, last_h = -1, last_x = -1, phone;
    ANativeWindow *w = phone_window(); int ww = w ? ANativeWindow_getWidth(w) : 0, wh = w ? ANativeWindow_getHeight(w) : 0, ext = dm_external_active();
    if (ww != last_w || wh != last_h || ext != last_x) { last_w = ww; last_h = wh; last_x = ext; phone = ov_layout_for_size(ww, wh);   // (an external display takes the band away: ov_band)
        if (wh > 0) LOG("[overlay] window %dx%d: the %s layout", ww, wh, phone ? "phone" : "tablet"); }
    return phone;
}
int dm_overlay_custom(int layout, int ctl, float *x, float *y, float *s) {   // (the editor's own while it is open)
    if (layout < 0 || layout > 1 || ctl < 0 || ctl >= OV_N) return 0;
    _Atomic int *c = g_cust[atomic_load(&g_edit) ? 1 : 0][layout][ctl]; int cx = atomic_load(&c[0]), cy = atomic_load(&c[1]), z = atomic_load(&c[2]);
    *s = z ? z / 1000.0f : 1;
    if (!cx || !cy) return 0;
    *x = (cx - 1) / 10000.0f; *y = (cy - 1) / 10000.0f; return 1;
}
int dm_overlay_custom_ver(void) { return atomic_load(&g_cust_ver); }
int dm_overlay_hidden(int layout, int ctl) {
    return layout >= 0 && layout <= 1 && ctl >= 0 && ctl < OV_N
        && (atomic_load(&g_cust[atomic_load(&g_edit) ? 1 : 0][layout][ctl][3]) || (OV_LAYOUTS[layout][ctl].kind == OV_MENU && !atomic_load(&g_menu_btn)));
}
int dm_overlay_off(int layout, int ctl) { return !atomic_load(&g_edit) && dm_overlay_hidden(layout, ctl); }
float dm_overlay_opacity(void) { return dm_menu_setting_get("opacity", 60) / 100.0f; }
static void cust_place(int set, int l, int i, float x, float y) { atomic_store(&g_cust[set][l][i][0], 1 + (int)lroundf(x * 10000)); atomic_store(&g_cust[set][l][i][1], 1 + (int)lroundf(y * 10000)); }
int64_t dm_overlay_pressed(int ctl, uint64_t bit) {
    if (ctl < 0 || ctl >= OV_N) return 0;
    if (OV_CTLS[ctl].kind == OV_MENU) return atomic_load(&g_menu_t);
    if (OV_CTLS[ctl].kind == OV_STICK_L || OV_CTLS[ctl].kind == OV_STICK_R) return atomic_load(&g_stick_t[OV_CTLS[ctl].kind == OV_STICK_R]);
    if (OV_CTLS[ctl].kind == OV_BUTTON) bit = OV_CTLS[ctl].btn;
    return bit && bit < 1u << 16 ? atomic_load(&g_press_t[__builtin_ctzll(bit)]) : 0;
}
static int g_dpi;   // the display's density (AConfiguration), 0 = unknown
int dm_overlay_dpi(void) { return g_dpi; }
float dm_overlay_scale(void) {
    static int last_w = -1, last_h = -1, last_x = -1; static float s = 1;
    ANativeWindow *w = phone_window(); int ww = w ? ANativeWindow_getWidth(w) : 0, h = w ? ANativeWindow_getHeight(w) : 0, ext = dm_external_active();
    if (h != last_h || ww != last_w || ext != last_x) { last_w = ww; last_h = h; last_x = ext; s = 1;   // (the width picks the layout, whose buttons are sized for its form factor)
        { float y0, bh; if (ov_band((float)ww, (float)h, &y0, &bh)) h = (int)bh; }   // (the band under the picture is the gamepad's window: overlay_layout.h ov_band)
        float face = 0.1f; const ov_ctl *L = OV_CTLS; for (int i = 0; i < OV_N; i++) if (L[i].kind == OV_BUTTON && L[i].btn == DM_BTN_A) face = L[i].w;   // A's width, in window heights
        if (h > 0 && g_dpi > 0 && g_dpi < 0xfffe) { float mm = face * (float)h / (float)g_dpi * 25.4f; s = OV_MIN_MM / mm; if (s < 1) s = 1; if (s > 1.45f) s = 1.45f; s = ov_fit_scale(OV_CTLS, (float)ww, (float)h, s); }   // (no further than the controls fit the window)
        LOG("[overlay] window %dx%d, density %d dpi: face buttons %.1f mm, controls x%.2f", ww, h, g_dpi, h > 0 && g_dpi > 0 && g_dpi < 0xfffe ? face * h / g_dpi * 25.4f : 0, s); }
    return s;
}
void dm_overlay_knob(int stick, float *dx, float *dy) { *dx = atomic_load(&g_knob[stick][0]) / 10000.0f; *dy = atomic_load(&g_knob[stick][1]) / 10000.0f; }
static _Atomic int g_stick_at[2][2];   // Stick area half screen: a held stick's centre, x + 1, y + 1 in 1/10000 of the window's width and height (0 = at its place)
int dm_overlay_stick_zone(void) { return dm_menu_setting_get("stick_zone", 0); }
int dm_overlay_stick_at(int stick, float W, float H, float b[4]) {
    int x = atomic_load(&g_stick_at[stick & 1][0]), y = atomic_load(&g_stick_at[stick & 1][1]);
    if (!x || !y) return 0;
    b[0] = (x - 1) / 10000.0f * W; b[1] = (y - 1) / 10000.0f * H; return 1;
}
static void stick_at_clear(void) { for (int s = 0; s < 2; s++) for (int a = 0; a < 2; a++) atomic_store(&g_stick_at[s][a], 0); }
// Geometry and state come from the same tables and saved settings as native hit-testing.
JNIEXPORT jfloatArray JNICALL Java_org_nx2a_ExternalActivity_externalOverlay(JNIEnv *env, jclass cls, jint width, jint height) {
    (void)cls;
    if (width <= 0 || height <= 0) return NULL;
    int layout = ov_layout_for_size(width, height);
    jfloat values[6 + OV_N * 9];
    int state = dm_menu_state();
    values[0] = layout; values[1] = dm_overlay_scale(); values[2] = dm_overlay_opacity(); values[3] = state < 0 ? -1 : state & 0xffffff;
    for (int i = 0; i < OV_N; i++) {
        const ov_ctl *c = &OV_LAYOUTS[layout][i]; float b[4], kx = 0, ky = 0;
        ov_box(c, (float)width, (float)height, b);
        if (c->kind == OV_STICK_L || c->kind == OV_STICK_R) { dm_overlay_knob(c->kind == OV_STICK_R, &kx, &ky); dm_overlay_stick_at(c->kind == OV_STICK_R, (float)width, (float)height, b); }
        uint64_t held = 0;
        if (c->kind == OV_DPAD) { for (int d = 0; d < 4; d++) if (dm_overlay_pressed(i, OV_DPAD_BITS[d])) held |= 1u << d; }
        else if (dm_overlay_pressed(i, 0)) held = 1;
        jfloat *v = &values[4 + i * 9];
        // v[0] = -1: hidden by the player (ExternalActivity draws nothing of it). The menu button stays: the second screen's own way to the menu, beside the game
        v[0] = ov_off(c) && c->kind != OV_MENU ? -1 : c->kind; v[1] = b[0]; v[2] = b[1]; v[3] = b[2]; v[4] = b[3]; v[5] = (jfloat)held; v[6] = kx; v[7] = ky; v[8] = ov_cscale(c);
    }
    values[4 + OV_N * 9] = dm_overlay_visible();
    values[5 + OV_N * 9] = OVM_VIEW_ROWS;   // the menu's rows (ExternalActivity's drawMenu and drawEditor: the panel's height and fit)
    jfloatArray out = (*env)->NewFloatArray(env, (jsize)(6 + OV_N * 9));
    if (out) (*env)->SetFloatArrayRegion(env, out, 0, (jsize)(6 + OV_N * 9), values);
    return out;
}
static int g_ptr_ctl[32];   // pointer id → control index + 1 (0 = the touch screen)
static float g_ptr_origin[32][2];
static int ctl_at(float x, float y, float W, float H) {   // the control under (x, y) in pixels, -1 if none (in the layout editor: every control, shown or not)
    int best = -1, vis = atomic_load(&g_edit) ? 1 : dm_overlay_visible(), shown = vis == 1; float bd = 1e9f;
    if (!vis) return -1;   // no overlay: every touch is the game's
    for (int i = 0; i < OV_N; i++) {
        const ov_ctl *c = &OV_CTLS[i]; if (!shown && c->kind != OV_MENU) continue;   // hidden: only the menu button answers
        if (ov_off(c)) continue;   // hidden by the player in the layout editor
        float b[4]; ov_box(c, W, H, b);
        float d = ov_sdf(c, b, x - b[0], y - b[1]), reach = ov_reach(c, b, H), m = fminf(b[2], b[3]);
        if (d < reach && (d + m) / (m + reach) < bd) { bd = (d + m) / (m + reach); best = i; }   // between two, the one the touch is deeper into, for its size
    }
    if (shown && !atomic_load(&g_edit) && (best < 0 || (OV_CTLS[best].kind == OV_BUTTON && (OV_CTLS[best].btn & (DM_BTN_A | DM_BTN_B | DM_BTN_X | DM_BTN_Y))))) {
        uint64_t pair = ov_face_combo(OV_CTLS, x, y, W, H);
        if (pair) for (int i = 0; i < OV_N; i++) if (OV_CTLS[i].kind == OV_BUTTON && (OV_CTLS[i].btn & pair)) return i;
    }
    return best;
}
// dragging the menu button: the pointer holding it, whether it has moved past OV_DRAG_SLOP, where it went down and the finger's offset from the button's centre
static struct { int id, moved; float x0, y0, gx, gy; } g_drag = {-1};
static void menu_grab(int id, const ov_ctl *m, float x, float y, float W, float H) {
    float b[4]; ov_box(m, W, H, b);
    g_drag.id = id; g_drag.moved = 0; g_drag.x0 = x; g_drag.y0 = y; g_drag.gx = b[0] - x; g_drag.gy = b[1] - y;
}
static void menu_drag(const ov_ctl *m, float x, float y, float W, float H) {   // the button follows the finger once it has moved, kept whole on the screen
    if (!g_drag.moved && hypotf(x - g_drag.x0, y - g_drag.y0) < OV_DRAG_SLOP * H) return;
    g_drag.moved = 1;
    float b[4]; ov_box(m, W, H, b);
    float fx, fy; ov_drag_place(x + g_drag.gx, y + g_drag.gy, b[2], b[3], W, H, 0, &fx, &fy); int l, i = ov_index(m, &l);   // (against the band under the picture, if any)
    cust_place(0, l, i, fx, fy); atomic_fetch_add(&g_cust_ver, 1);
}

// ---- controllers attached: InputDevice's list, read once a second through JNI (a code-less NativeActivity has no InputManager listener). A device counts
// when it is a gamepad or a joystick and not virtual (the tablet's own keys, touch screen and pen are neither), and once it has sent input: Xiaomi phones
// keep a system device "uinput-xiaomi" attached for good that says it is a gamepad (issues #22, #210). The count controls vibration routing.
// When the last used controller goes, the overlay can return and vibration returns to the phone ----
static void *pad_watch(void *a) {
    JavaVM *vm = a; JNIEnv *E; pthread_setname_np(pthread_self(), "padwatch");
    if ((*vm)->AttachCurrentThread(vm, &E, NULL) != JNI_OK) { LOG("[RED] [input] cannot attach to the Java VM: attached controllers are not watched"); return NULL; }
    jclass cID = (*E)->FindClass(E, "android/view/InputDevice");
    jmethodID mIds = cID ? (*E)->GetStaticMethodID(E, cID, "getDeviceIds", "()[I") : NULL, mGet = cID ? (*E)->GetStaticMethodID(E, cID, "getDevice", "(I)Landroid/view/InputDevice;") : NULL;
    jmethodID mSrc = cID ? (*E)->GetMethodID(E, cID, "getSources", "()I") : NULL, mVirt = cID ? (*E)->GetMethodID(E, cID, "isVirtual", "()Z") : NULL;
    jmethodID mName = cID ? (*E)->GetMethodID(E, cID, "getName", "()Ljava/lang/String;") : NULL;
    jmethodID mDesc = cID ? (*E)->GetMethodID(E, cID, "getDescriptor", "()Ljava/lang/String;") : NULL; jx(E);   // optional: the name stands in without it
    jmethodID mVen = cID ? (*E)->GetMethodID(E, cID, "getVendorId", "()I") : NULL, mProd = cID ? (*E)->GetMethodID(E, cID, "getProductId", "()I") : NULL;
    if (jx(E) || !mIds || !mGet || !mSrc || !mVirt || !mName || !mVen || !mProd) { LOG("[RED] [input] InputDevice methods missing: attached controllers are not watched"); return NULL; }
    int prev[16], used[16], np = 0;
    for (;;) {
        int ids[16], on[16], n = 0, nu = 0, in = atomic_load(&g_pad_in);
        jintArray arr = (*E)->CallStaticObjectMethod(E, cID, mIds);
        if (!jx(E) && arr) {
            jsize len = (*E)->GetArrayLength(E, arr); jint *v = (*E)->GetIntArrayElements(E, arr, NULL);
            for (jsize i = 0; v && i < len && n < 16; i++) {
                jobject d = (*E)->CallStaticObjectMethod(E, cID, mGet, v[i]); if (jx(E) || !d) continue;
                jint src = (*E)->CallIntMethod(E, d, mSrc); jboolean virt = (*E)->CallBooleanMethod(E, d, mVirt);
                if (!jx(E) && !virt && ((src & AINPUT_SOURCE_GAMEPAD) == AINPUT_SOURCE_GAMEPAD || (src & AINPUT_SOURCE_JOYSTICK) == AINPUT_SOURCE_JOYSTICK)) {
                    int known = 0, was = 0; for (int k = 0; k < np; k++) if (prev[k] == v[i]) { known = 1; was = used[k]; }
                    ids[n] = v[i]; on[n] = was || v[i] == in; nu += on[n];
                    if (!known) {
                        jstring s = (*E)->CallObjectMethod(E, d, mName); const char *nm = !jx(E) && s ? (*E)->GetStringUTFChars(E, s, NULL) : NULL;
                        jint ven = (*E)->CallIntMethod(E, d, mVen), prod = (*E)->CallIntMethod(E, d, mProd); jx(E);
                        LOG("[input] controller attached: %s (device %d, sources 0x%x, %04x:%04x)", nm ? nm : "?", v[i], src, ven, prod);
                        jstring ds = mDesc ? (*E)->CallObjectMethod(E, d, mDesc) : NULL; const char *dk = !jx(E) && ds ? (*E)->GetStringUTFChars(E, ds, NULL) : NULL;
                        pad_learn(v[i], dk && *dk ? dk : nm ? nm : "");
                        if (dk) (*E)->ReleaseStringUTFChars(E, ds, dk);
                        if (ds) (*E)->DeleteLocalRef(E, ds);
                        if (nm) (*E)->ReleaseStringUTFChars(E, s, nm);
                        if (s) (*E)->DeleteLocalRef(E, s);
                    }
                    if (on[n] && !was) LOG("[input] controller in use (device %d)", v[i]);
                    n++;
                }
                (*E)->DeleteLocalRef(E, d);
            }
            if (v) (*E)->ReleaseIntArrayElements(E, arr, v, JNI_ABORT);
            (*E)->DeleteLocalRef(E, arr);
        }
        for (int k = 0; k < np; k++) { int still = 0; for (int i = 0; i < n; i++) still |= ids[i] == prev[k]; if (!still) { LOG("[input] controller detached (device %d)", prev[k]); pad_gone(prev[k]); } }
        if (atomic_exchange(&g_pads, nu) && !nu) {   // the last one went: the device's motor for rumble
            atomic_store(&g_overlay, 1); dm_haptics_android_device(-1);
            LOG("[input] no controller in use: vibration returns to the phone");
        }
        memcpy(prev, ids, sizeof ids); memcpy(used, on, sizeof on); np = n;
        sleep(1);
    }
    return NULL;
}

// ---- temperatures for the frame rate counter (gfx_vk_present.c ov_fps): read every 2 s while the counter is shown ----
// Battery: the sticky ACTION_BATTERY_CHANGED intent's "temperature" (tenths of a degree), which any app may read. Chip: the hottest of the kernel's
// thermal zones whose type starts with "cpu" or "gpu" and whose temp file the app may read (SELinux keeps them from apps on some phones: then none).
static _Atomic int g_temp_soc = -1000, g_temp_bat = -1000;   // whole degrees C; -1000 = not known
static _Atomic int g_bat_pct = -1, g_bat_chg;                 // the battery's charge in percent (-1: not known) and charging
static _Atomic int64_t g_temp_want;                           // when the counter last asked (CLOCK_MONOTONIC ns)
void dm_counter_temps(int *soc, int *bat) { atomic_store(&g_temp_want, mono_ns()); *soc = atomic_load(&g_temp_soc); *bat = atomic_load(&g_temp_bat); }
int dm_battery_pct(int *charging) { atomic_store(&g_temp_want, mono_ns()); *charging = atomic_load(&g_bat_chg); return atomic_load(&g_bat_pct); }
static void *temp_watch(void *a) {
    JavaVM *vm = a; JNIEnv *E = NULL; pthread_setname_np(pthread_self(), "tempwatch");
    char zones[64][64]; int nz = 0;
    for (int i = 0; i < 200 && nz < 64; i++) {   // the chip's zones the app can read
        char p[96], t[48] = {0}; snprintf(p, sizeof p, "/sys/class/thermal/thermal_zone%d/type", i); FILE *f = fopen(p, "r"); if (!f) { if (errno == ENOENT) break; continue; }
        if (!fgets(t, sizeof t, f)) t[0] = 0; fclose(f);
        if (strncmp(t, "cpu", 3) && strncmp(t, "gpu", 3)) continue;
        if (strstr(t, "trip")) continue;   // a trip point's limit, not a sensor (Galaxy Z Fold: cpu-hw-trip-0 always 105000)
        snprintf(p, sizeof p, "/sys/class/thermal/thermal_zone%d/mode", i); f = fopen(p, "r");
        if (f) { char m[16] = {0}; if (!fgets(m, sizeof m, f)) m[0] = 0; fclose(f); if (!strncmp(m, "disabled", 8)) continue; }   // a zone the kernel does not poll
        snprintf(p, sizeof p, "/sys/class/thermal/thermal_zone%d/temp", i); f = fopen(p, "r"); if (!f) continue; long v; int ok = fscanf(f, "%ld", &v) == 1; fclose(f);
        if (ok) snprintf(zones[nz++], sizeof zones[0], "%s", p);
    }
    jobject filter = NULL; jmethodID mReg = NULL, mInt = NULL;
    if ((*vm)->AttachCurrentThread(vm, &E, NULL) == JNI_OK) {
        jclass cF = (*E)->FindClass(E, "android/content/IntentFilter"); jmethodID mF = cF ? (*E)->GetMethodID(E, cF, "<init>", "(Ljava/lang/String;)V") : NULL;
        jstring act = (*E)->NewStringUTF(E, "android.intent.action.BATTERY_CHANGED");
        jobject fl = mF && act ? (*E)->NewObject(E, cF, mF, act) : NULL; if (!jx(E) && fl) filter = (*E)->NewGlobalRef(E, fl);
        jclass cA = (*E)->GetObjectClass(E, g_host.activity);
        mReg = cA ? (*E)->GetMethodID(E, cA, "registerReceiver", "(Landroid/content/BroadcastReceiver;Landroid/content/IntentFilter;)Landroid/content/Intent;") : NULL;
        jclass cI = (*E)->FindClass(E, "android/content/Intent"); mInt = cI ? (*E)->GetMethodID(E, cI, "getIntExtra", "(Ljava/lang/String;I)I") : NULL;
        if (jx(E)) mReg = NULL;
    }
    LOG("[perf] temperatures for the counter: %d chip zones readable, battery %s", nz, filter && mReg && mInt ? "from the battery intent" : "not readable");
    if (!nz && !(filter && mReg && mInt)) return NULL;
    for (;;) {
        struct timespec d = {2, 0}; nanosleep(&d, NULL);
        if (mono_ns() - atomic_load(&g_temp_want) > 5000000000ll) continue;   // the counter is off
        long hi = -1000000;
        for (int i = 0; i < nz; i++) { FILE *f = fopen(zones[i], "r"); long v; if (f) { if (fscanf(f, "%ld", &v) == 1) { if (v > 1000) v /= 1000; if (v > hi && v < 200) hi = v; } fclose(f); } }   // millidegrees on most kernels
        if (nz) atomic_store(&g_temp_soc, hi > -1000000 ? (int)hi : -1000);
        if (filter && mReg && mInt) {
            jobject in = (*E)->CallObjectMethod(E, g_host.activity, mReg, NULL, filter); jstring k = (*E)->NewStringUTF(E, "temperature");
            jint t = in && k && !jx(E) ? (*E)->CallIntMethod(E, in, mInt, k, -10000) : -10000; if (jx(E)) t = -10000;
            atomic_store(&g_temp_bat, t > -10000 ? (t + 5) / 10 : -1000);
            if (in) {   // the charge too (MHGURecomp's battery_text): level/scale, and charging from the status (2 CHARGING, 5 FULL)
                jstring kl = (*E)->NewStringUTF(E, "level"), ks = (*E)->NewStringUTF(E, "scale"), kst = (*E)->NewStringUTF(E, "status");
                jint level = kl && !jx(E) ? (*E)->CallIntMethod(E, in, mInt, kl, -1) : -1;
                jint scale = ks && !jx(E) ? (*E)->CallIntMethod(E, in, mInt, ks, -1) : -1;
                jint status = kst && !jx(E) ? (*E)->CallIntMethod(E, in, mInt, kst, -1) : -1;
                if (jx(E)) level = scale = status = -1;
                atomic_store(&g_bat_pct, level >= 0 && scale > 0 ? (int)((long)level * 100 / scale) : -1);
                atomic_store(&g_bat_chg, status == 2 || status == 5);
                if (kl) (*E)->DeleteLocalRef(E, kl); if (ks) (*E)->DeleteLocalRef(E, ks); if (kst) (*E)->DeleteLocalRef(E, kst);
            }
            if (in) (*E)->DeleteLocalRef(E, in); if (k) (*E)->DeleteLocalRef(E, k);
        }
    }
    return NULL;
}

// ---- the pause menu: the game is held while it is open; touches and a controller's keys go to it. Two tabs (overlay_layout.h OVM_TAB_ITEMS): the gamepad's
// ---- the pause menu: the shared ImGui UI (menu/dmui.c, openspec overlay-menu D9). This front owns
// the open/close decision, the hold (hold_sync) and the input feed; the menu's items, pages and
// settings live in the shared module. The old panel's state (g_menu_hi/scroll, the bit pack) is
// gone — dm_menu_state below serves only the panels that still draw through the old rasterizer:
// the game's text entry and the layout editor. ----
static _Atomic int g_tx_ver;   // the text entry's edit count: the panel is drawn again when it changes
static _Atomic int g_ed_st;    // the layout editor's state for dm_menu_state (overlay_layout.h OVE_ST)
int dm_menu_state(void) {
    if (atomic_load(&g_tx_on)) return OVT_ST | (atomic_load(&g_tx_ver) & 0xffff);   // the text entry's panel (gfx_vk_present.c ov_text_panel)
    if (!atomic_load(&g_menu)) return -1;
    if (atomic_load(&g_edit)) return OVE_ST | atomic_load(&g_ed_st);
    return -1;   // the pause menu itself is the shared ImGui UI (dmui_wants_frame draws it)
}
int dm_ui_zh(void) {
    const char *e = getenv("DM_UI_LANG");
    if (e && *e) return e[0] == 'z' || e[0] == 'Z';
    static _Atomic int sys = -1;
    int cur = atomic_load(&sys);
    if (cur >= 0) return cur;
    char loc[PROP_VALUE_MAX] = "";
    if (!__system_property_get("persist.sys.locale", loc) || !loc[0])
        if (!__system_property_get("ro.product.locale", loc) || !loc[0])
            __system_property_get("persist.sys.language", loc);
    cur = (loc[0] == 'z' || loc[0] == 'Z') && (loc[1] == 'h' || loc[1] == 'H');
    atomic_store(&sys, cur);
    return cur;
}
// gfx_vk_present.c draws the counter from the persisted setting (the shared menu's Counter tab
// writes it; there is no preview-while-the-menu-is-open anymore)
int dm_overlay_fps(void) { return dm_menu_setting_get("fps", 0); }
int dm_overlay_sr(void) { return dm_menu_setting_get("sr", 0); }   // gfx_vk_present.c: the present pass upscales with SGSR 1.0 when the picture grows
int dm_overlay_sharp(void) { return dm_menu_setting_get("sharpness", 0); }   // its Sharpness, percent
// ---- the menu's performance rows (fps_pin / gpu_turbo, DMUI_CAP_PERF): the menu writes settings.txt, the engine
// reads DM_FPS_PIN / DM_GPU_TURBO (dm_pacing.c re-reads the pin every 30 frames, perf_android.c the turbo every 60
// presents). The bridge keeps the two in step: the launch's values (the app's start env, then env.txt over them) are
// captured at boot; a row the player set overrides them, "follow" (0) gives them back. Applied at boot and each time
// the menu closes — the game is held while the menu is open, so a change takes effect on resume, no restart.
static char g_launch_fps_pin[16], g_launch_gpu_turbo[16];   // the launch's values ("" = none)
static void perf_env_capture(void) {
    const char *p = getenv("DM_FPS_PIN"), *t = getenv("DM_GPU_TURBO");
    snprintf(g_launch_fps_pin, sizeof g_launch_fps_pin, "%s", p ? p : "");
    snprintf(g_launch_gpu_turbo, sizeof g_launch_gpu_turbo, "%s", t ? t : "");
}
static void perf_env_apply(void) {
    static const char *const PIN[] = {NULL, "60", "40", "30"};            // fps_pin: 0 follows, 1..3 pin
    static const char *const TURBO[] = {NULL, "0", "1", "auto", "need"};  // gpu_turbo: 0 follows, 1..4 off/on/auto/need
    int pin = dm_menu_setting_get("fps_pin", 0), turbo = dm_menu_setting_get("gpu_turbo", 0);
    if (pin > 0 && pin <= 3) setenv("DM_FPS_PIN", PIN[pin], 1);
    else if (g_launch_fps_pin[0]) setenv("DM_FPS_PIN", g_launch_fps_pin, 1); else unsetenv("DM_FPS_PIN");
    if (turbo > 0 && turbo <= 4) setenv("DM_GPU_TURBO", TURBO[turbo], 1);
    else if (g_launch_gpu_turbo[0]) setenv("DM_GPU_TURBO", g_launch_gpu_turbo, 1); else unsetenv("DM_GPU_TURBO");
}
static void menu_open(int hi) {
    (void)hi;   // the shared menu places its own focus (the old panel took a row)
    if (!atomic_load(&g_running) || atomic_exchange(&g_menu, 1)) return;
    dm_input_set(0, 0, 0, 0, 0); dm_touch_set(NULL, 0); atomic_store(&g_touch_btn, 0);   // nothing stays pressed in the game
    for (int i = 0; i < 16; i++) atomic_store(&g_press_t[i], 0);
    for (int s = 0; s < 2; s++) { atomic_store(&g_stick_t[s], 0); for (int a = 0; a < 2; a++) atomic_store(&g_knob[s][a], 0); }
    stick_at_clear();
    if (g_pad_used) { pthread_mutex_lock(&g_slot_mu); for (int p = 0; p < DM_PLAYERS; p++) { g_btn[p] = 0; memset(g_ax[p], 0, sizeof g_ax[p]); pad_publish(p); } pthread_mutex_unlock(&g_slot_mu); }
    for (int i = 0; i < 32; i++) g_ptr_ctl[i] = 0;
    dm_haptics_suspend(4, 1);   // (bits 1 and 2 are the iOS front end's reasons)
    hold_sync(); dm_overlay_redraw();
    if (!dmui_open()) dmui_toggle();   // the shared ImGui menu opens (openspec overlay-menu D9)
    LOG("[menu] opened: the game is paused");
}
static void ed_cancel(void);
static void menu_close(void) {
    if (atomic_load(&g_edit)) { ed_cancel(); return; }   // the editor first: its changes are kept or thrown away before the game goes on
    if (!atomic_exchange(&g_menu, 0)) return;
    atomic_store(&g_menu_t, 0);
    hold_sync(); dm_haptics_suspend(4, 0); dm_overlay_redraw();
    perf_env_apply();   // the performance rows changed while the game was held: the new values reach the engine as it resumes
    if (dmui_open()) dmui_toggle();   // the shared menu closes with the hold released
    LOG("[menu] closed: the game goes on (gamepad %s, opacity %d%%, rumble %s, frame rate %s, super resolution %s (%d%% sharp), %s)",
        dm_menu_setting_get("overlay", 1) ? "on" : "off", dm_menu_setting_get("opacity", 60), dm_menu_setting_get("rumble", 1) ? "on" : "off",
        dm_menu_setting_get("fps", 0) ? "shown" : "hidden", dm_menu_setting_get("sr", 0) ? "on" : "off", dm_menu_setting_get("sharpness", 0),
        dm_opmode() ? "docked" : "handheld");
}
static void ed_open(void);
static void menu_audio(void);
// The shared menu's platform actions (openspec overlay-menu D9): the UI module queues them from the
// present thread; this thread performs them — Quit (the host's orderly stop), the layout editor (a
// front mode), the audio output menu (a JNI call). Polls gently: an action is a menu click, never
// latency-critical beyond a frame or two.
static void *menu_action_thread(void *a) {
    (void)a;
    for (;;) {
        usleep(50000);
        // The menu can close itself (Resume, a click outside the panel, Back at the top level):
        // dmui only drops its own g_open — the front's hold (hold_sync) releases here, or the
        // game stays frozen with no menu on screen. Not while the layout editor is up: it hides
        // the menu on purpose (ed_open) and the game stays held for it.
        if (atomic_load(&g_menu) && !atomic_load(&g_edit) && !dmui_open()) menu_close();
        for (int act; (act = dmui_poll_action()); ) {
            if (act == DMUI_ACT_QUIT) dm_menu_quit();
            else if (act == DMUI_ACT_EDIT_LAYOUT) ed_open();
            else if (act == DMUI_ACT_AUDIO) menu_audio();
        }
    }
}
static void menu_audio(void) {
    if (!g_host.vm || !g_host.activity || !g_audio_menu_method) return;
    JNIEnv *e = NULL; int attached = 0;
    if ((*g_host.vm)->GetEnv(g_host.vm, (void **)&e, JNI_VERSION_1_6) != JNI_OK) {
        if ((*g_host.vm)->AttachCurrentThread(g_host.vm, &e, NULL) != JNI_OK) return;
        attached = 1;
    }
    (*e)->CallVoidMethod(e, g_host.activity, g_audio_menu_method);
    if ((*e)->ExceptionCheck(e)) { (*e)->ExceptionClear(e); LOG("[menu] audio selection is unavailable"); }
    if (attached) (*g_host.vm)->DetachCurrentThread(g_host.vm);
}
// ---- 裸数据输入面（front_input.h）：核心吃的东西 ----
// 每个壳（本文件底部的 NativeActivity 路径、App 的 JNI 适配层、将来别的平台的前端）把平台自己的事件对象
// 转成这份数据再交给核心；核心不做任何平台调用。action 已按 MASK 掩码、action_pointer 已移位；
// BRAKE/GAS 由壳折算进 LTRIGGER/RTRIGGER（axis[4]/axis[5]）。
struct dm_front_input {
    int32_t source, device;
    int32_t action, action_pointer;
    int32_t pointers;
    dm_front_pointer p[16];
    float axis[8];
};

// ---- the layout editor (overlay_layout.h OVE_*): opened from the menu, the game stays held. A finger on a control chooses it and drags it; a second finger
// pinches it bigger or smaller; - and + resize the chosen control, or every control when none is chosen; Reset puts the layout's places and sizes back;
// Save keeps the editor's layout (settings.txt, the next start too) and Cancel throws it away, asking first when something changed. Either goes back to the
// menu. A controller: + saves, B cancels; in the prompt A throws away and B goes back to editing. It edits the layout in use (tablet or phone) ----
static struct { int ptr, ptr2, sel, held, prompt, dirty, bdown, bar; float gx, gy, d0, s0; } g_ed = {-1, -1, -1, -1};   // bar: ptr went down on the toolbar or prompt
static void ed_publish(void) { int hid = g_ed.sel >= 0 && atomic_load(&g_cust[1][dm_overlay_layout()][g_ed.sel][3]);
    atomic_store(&g_ed_st, g_ed.prompt | g_ed.dirty << 1 | (dm_menu_setting_get("grid", 0) ? OVE_GRID_ON : 0) | (hid ? OVE_SEL_HIDDEN : 0) | (g_ed.held + 1) << 4 | (g_ed.sel + 1) << 8); dm_overlay_redraw(); }
static void ed_open(void) {
    for (int l = 0; l < 2; l++) for (int i = 0; i < OV_N; i++) for (int k = 0; k < CUST_K; k++) atomic_store(&g_cust[1][l][i][k], atomic_load(&g_cust[0][l][i][k]));
    g_ed.ptr = g_ed.ptr2 = g_ed.sel = g_ed.held = g_ed.bdown = -1; g_ed.prompt = g_ed.dirty = g_ed.bar = 0;
    atomic_store(&g_edit, 1); atomic_fetch_add(&g_cust_ver, 1); ed_publish();
    if (dmui_open()) dmui_toggle();   // the editor takes the screen: the shared menu hides (the game stays held)
    LOG("[overlay] layout editor opened (%s layout)", LAYOUT_NAMES[dm_overlay_layout()]);
}
static void ed_close(int save) {
    if (save) for (int l = 0; l < 2; l++) for (int i = 0; i < OV_N; i++) for (int k = 0; k < CUST_K; k++) atomic_store(&g_cust[0][l][i][k], atomic_load(&g_cust[1][l][i][k]));
    atomic_store(&g_edit, 0); atomic_fetch_add(&g_cust_ver, 1);
    if (save) cust_save();
    if (atomic_load(&g_menu) && !dmui_open()) dmui_toggle();   // back to the menu (the old panel returned to it too)
    dm_haptics_android_tap(); dm_overlay_redraw();
    LOG("[overlay] layout editor closed: %s", save ? "the layout is saved" : g_ed.dirty ? "the changes are thrown away" : "no changes");
}
static void ed_cancel(void) { if (g_ed.dirty && !g_ed.prompt) { g_ed.prompt = 1; g_ed.held = -1; dm_haptics_android_tap(); ed_publish(); } else if (!g_ed.prompt) ed_close(0); }
static float ed_size(int l, int i) { int z = atomic_load(&g_cust[1][l][i][2]); return z ? z / 1000.0f : 1; }
static void ed_resize(int l, int i, float s) { s = fminf(fmaxf(s, OVE_SCALE_MIN), OVE_SCALE_MAX); atomic_store(&g_cust[1][l][i][2], (int)lroundf(s * 1000)); g_ed.dirty = 1; }
static void ed_do(int b) {
    int l = dm_overlay_layout();
    if (b == OVE_SMALLER || b == OVE_BIGGER) { float f = b == OVE_BIGGER ? 1.1f : 1 / 1.1f; for (int i = 0; i < OV_N; i++) if (g_ed.sel < 0 || i == g_ed.sel) ed_resize(l, i, ed_size(l, i) * f);
        atomic_fetch_add(&g_cust_ver, 1); }
    else if (b == OVE_RESET) { for (int i = 0; i < OV_N; i++) for (int k = 0; k < CUST_K; k++) atomic_store(&g_cust[1][l][i][k], 0); g_ed.sel = -1; g_ed.dirty = 1; atomic_fetch_add(&g_cust_ver, 1); }
    else if (b == OVE_HIDE) {   // the chosen control hidden in play, or shown again (the menu button stays: it opens this editor)
        if (g_ed.sel < 0 || OV_LAYOUTS[l][g_ed.sel].kind == OV_MENU) { ed_publish(); return; }
        _Atomic int *h = &g_cust[1][l][g_ed.sel][3]; atomic_store(h, !atomic_load(h)); g_ed.dirty = 1; atomic_fetch_add(&g_cust_ver, 1);
        LOG("[overlay] %s %s", OV_LAYOUTS[l][g_ed.sel].name, atomic_load(h) ? "hidden" : "shown again");
    }
    else if (b == OVE_GRID) dm_menu_setting_set("grid", !dm_menu_setting_get("grid", 0));   // a setting, saved now: Cancel does not undo it
    else if (b == OVE_CANCEL) { ed_cancel(); return; }
    else if (b == OVE_SAVE) { ed_close(1); return; }
    else if (b == OVE_DISCARD) { ed_close(0); return; }
    else if (b == OVE_KEEP) g_ed.prompt = 0;
    dm_haptics_android_tap(); ed_publish();
}
static void ed_key(uint64_t bit) {
    if (g_ed.prompt) { if (bit == DM_BTN_A) ed_do(OVE_DISCARD); else if (bit == DM_BTN_B) ed_do(OVE_KEEP); return; }
    if (bit == DM_BTN_PLUS) ed_do(OVE_SAVE); else if (bit == DM_BTN_B) ed_do(OVE_CANCEL);
}
static void ed_drag(float x, float y, float W, float H) {   // the chosen control's centre follows the finger, kept on the screen
    int l = dm_overlay_layout(); float b[4]; ov_box(&OV_LAYOUTS[l][g_ed.sel], W, H, b);
    float fx, fy; ov_drag_place(x + g_ed.gx, y + g_ed.gy, b[2], b[3], W, H, dm_menu_setting_get("grid", 0) ? OVE_GRID_ROWS : 0, &fx, &fy);   // (against the band, if any)
    cust_place(1, l, g_ed.sel, fx, fy); g_ed.dirty = 1;
}
static void ed_touch(const struct dm_front_input *in, float W, float H) {   // the prompt's buttons, else the toolbar's, else the controls
    int act = in->action, ai = in->action_pointer;
    int i = act == AMOTION_EVENT_ACTION_DOWN || act == AMOTION_EVENT_ACTION_UP ? 0 : ai, id = in->p[i].id & 31, l = dm_overlay_layout();
    float x = in->p[i].x, y = in->p[i].y, tb[4], pr[4]; ov_ed_rect(W, H, tb); ov_ed_prompt_rect(W, H, pr);
    int at = g_ed.prompt ? ov_ed_button_at(x, y, pr, OVE_DISCARD, 2) : ov_ed_button_at(x, y, tb, 0, OVE_N);   // a button under the finger
    int on_bar = !g_ed.prompt && x >= tb[0] && x < tb[0] + tb[2] && y >= tb[1] && y < tb[1] + tb[3];
    if (act == AMOTION_EVENT_ACTION_DOWN || act == AMOTION_EVENT_ACTION_POINTER_DOWN) {
        if (g_ed.prompt || on_bar) {   // a button: done when the finger lifts on it
            if (g_ed.ptr < 0) { g_ed.bdown = at; g_ed.ptr = id; g_ed.held = at; g_ed.bar = 1; ed_publish(); }   // (the chosen control stays chosen for - and +)
            return;
        }
        if (g_ed.ptr >= 0 && !g_ed.bar && g_ed.sel >= 0 && g_ed.ptr2 < 0) {   // a second finger: the pinch, from the two fingers' distance now
            for (int k = 0; k < in->pointers; k++) if ((in->p[k].id & 31) == g_ed.ptr)
                g_ed.d0 = hypotf(x - in->p[k].x, y - in->p[k].y);
            g_ed.ptr2 = id; g_ed.s0 = ed_size(l, g_ed.sel); return;
        }
        if (g_ed.ptr >= 0) return;
        int c = ctl_at(x, y, W, H); g_ed.sel = c; g_ed.ptr = c >= 0 ? id : -1; g_ed.bdown = -1; g_ed.bar = 0;   // a control is chosen (nothing: none is)
        if (c >= 0) { float b[4]; ov_box(&OV_LAYOUTS[l][c], W, H, b); g_ed.gx = b[0] - x; g_ed.gy = b[1] - y; dm_haptics_android_tap(); }
        ed_publish();
    } else if (act == AMOTION_EVENT_ACTION_MOVE) {
        float px[2] = {0, 0}, py[2] = {0, 0}; int got = 0;
        for (int k = 0; k < in->pointers; k++) {
            int pid = in->p[k].id & 31, w = pid == g_ed.ptr ? 0 : pid == g_ed.ptr2 ? 1 : -1; if (w < 0) continue;
            px[w] = in->p[k].x; py[w] = in->p[k].y; got |= 1 << w;
        }
        if (g_ed.ptr >= 0 && g_ed.bar) {   // on a button: it stays lit while the finger is on it
            if (got & 1) { int a = g_ed.prompt ? ov_ed_button_at(px[0], py[0], pr, OVE_DISCARD, 2) : ov_ed_button_at(px[0], py[0], tb, 0, OVE_N), h = a == g_ed.bdown ? a : -1;
                if (h != g_ed.held) { g_ed.held = h; ed_publish(); } }
            return;
        }
        if (g_ed.sel < 0 || g_ed.ptr < 0) return;
        if (g_ed.ptr2 >= 0 && got == 3 && g_ed.d0 > 1) ed_resize(l, g_ed.sel, g_ed.s0 * hypotf(px[0] - px[1], py[0] - py[1]) / g_ed.d0);
        else if (got & 1) ed_drag(px[0], py[0], W, H);
        else return;
        ed_publish();
    } else if (act == AMOTION_EVENT_ACTION_UP || act == AMOTION_EVENT_ACTION_POINTER_UP || act == AMOTION_EVENT_ACTION_CANCEL) {
        if (id == g_ed.ptr2 && act != AMOTION_EVENT_ACTION_CANCEL) { g_ed.ptr2 = -1; atomic_fetch_add(&g_cust_ver, 1); return; }
        if (id != g_ed.ptr && act != AMOTION_EVENT_ACTION_CANCEL) return;
        int b = g_ed.bar ? g_ed.bdown : -1; if (!g_ed.bar) atomic_fetch_add(&g_cust_ver, 1);
        g_ed.ptr = g_ed.ptr2 = g_ed.bdown = g_ed.held = -1; g_ed.bar = 0;
        if (b >= 0 && b == at && act != AMOTION_EVENT_ACTION_CANCEL) ed_do(b); else ed_publish();
    }
}

// ---- text entry: the game's software keyboard (nn::swkbd, hle_swkbd.c → front_text_input), as an on-screen keyboard of the overlay ----
// The game thread that asks waits here while the player types; the game is held as by the menu and the last frame is shown with the entry's panel and keys
// (overlay_layout.h ov_kb_*, drawn by gfx_vk_present.c ov_text_panel from dm_text_entry). Touch: tap the keys. Controller: the d-pad moves the highlight,
// A presses it, B erases, + accepts, − cancels. A physical keyboard types (letters, digits, space, punctuation as ASCII), Del erases,
// Enter accepts. Back cancels (the game keeps its initial text). Android's own keyboard is not used: a code-less NativeActivity's content view is no text
// editor, so the system does not show one for it, and asking for one routed the key events to it
static pthread_mutex_t g_tx_mu = PTHREAD_MUTEX_INITIALIZER; static pthread_cond_t g_tx_cv = PTHREAD_COND_INITIALIZER;
static struct { char title[128], text[256]; int n, cap, max, done, ok, sel, shift, ptr; } g_tx;   // n, cap: bytes of UTF-8; max: UTF-16 units, the game's limit
int dm_text_entry(char *title, int tcap, char *text, int xcap, int *sel, int *shift) {   // the panel's content (the present thread); 0 when no entry is open
    if (!atomic_load(&g_tx_on)) return 0;
    pthread_mutex_lock(&g_tx_mu);
    snprintf(title, (size_t)tcap, "%s", g_tx.title); snprintf(text, (size_t)xcap, "%s", g_tx.text); *sel = g_tx.sel; *shift = g_tx.shift;
    pthread_mutex_unlock(&g_tx_mu);
    return 1;
}
static void tx_changed(void) { atomic_fetch_add(&g_tx_ver, 1); dm_overlay_redraw(); }
static void tx_add(int c) {   // the caller holds g_tx_mu; a capital ends the shift, as on a phone
    if (!c || g_tx.n >= g_tx.cap || pf_units(g_tx.text) >= g_tx.max) return;
    g_tx.text[g_tx.n++] = (char)c; g_tx.text[g_tx.n] = 0;
    if (c >= 'A' && c <= 'Z') g_tx.shift = 0;
}
static void tx_finish(int ok);
static void tx_press(int i) {   // an on-screen key
    if (i == OVK_OK) { tx_finish(1); return; }
    pthread_mutex_lock(&g_tx_mu);
    if (i == OVK_SHIFT) g_tx.shift = !g_tx.shift;
    else if (i == OVK_SPACE) tx_add(' ');
    else if (i == OVK_DEL) { g_tx.n = (int)pf_chop(g_tx.text, (size_t)g_tx.n); }
    else tx_add(ov_kb_char(i, g_tx.shift));
    pthread_mutex_unlock(&g_tx_mu);
    dm_haptics_android_tap(); tx_changed();
}
static int tx_char(int32_t k, int32_t meta) {   // the ASCII character of a key, 0 for none
    int sh = (meta & AMETA_SHIFT_ON) != 0;
    if (k >= AKEYCODE_A && k <= AKEYCODE_Z) return (sh ^ ((meta & AMETA_CAPS_LOCK_ON) != 0) ? 'A' : 'a') + (k - AKEYCODE_A);
    if (k >= AKEYCODE_0 && k <= AKEYCODE_9) return sh ? ")!@#$%^&*("[k - AKEYCODE_0] : '0' + (k - AKEYCODE_0);
    switch (k) {
    case AKEYCODE_SPACE: return ' ';
    case AKEYCODE_COMMA: return sh ? '<' : ','; case AKEYCODE_PERIOD: return sh ? '>' : '.'; case AKEYCODE_MINUS: return sh ? '_' : '-';
    case AKEYCODE_EQUALS: return sh ? '+' : '='; case AKEYCODE_SLASH: return sh ? '?' : '/'; case AKEYCODE_APOSTROPHE: return sh ? '"' : '\'';
    case AKEYCODE_SEMICOLON: return sh ? ':' : ';'; case AKEYCODE_AT: return '@'; case AKEYCODE_PLUS: return '+'; case AKEYCODE_STAR: return '*'; case AKEYCODE_POUND: return '#';
    case AKEYCODE_LEFT_BRACKET: return sh ? '{' : '['; case AKEYCODE_RIGHT_BRACKET: return sh ? '}' : ']';
    default: return 0;
    }
}
static void tx_finish(int ok) {
    pthread_mutex_lock(&g_tx_mu); g_tx.ok = ok; g_tx.done = 1; pthread_cond_broadcast(&g_tx_cv); pthread_mutex_unlock(&g_tx_mu);
}
static int tx_key(int32_t source, int32_t device, int32_t k, int32_t action, int32_t meta) {   // every key goes to the entry while it is open
    (void)source; (void)device;
    if (action != AKEY_EVENT_ACTION_DOWN) return 1;
    uint64_t bit = key_bit(k);
    if (k == AKEYCODE_ENTER || k == AKEYCODE_NUMPAD_ENTER || bit == DM_BTN_PLUS) { tx_finish(1); return 1; }
    if (k == AKEYCODE_BACK || k == AKEYCODE_ESCAPE || bit == DM_BTN_MINUS) { tx_finish(0); return 1; }
    if (bit == DM_BTN_A) { int s; pthread_mutex_lock(&g_tx_mu); s = g_tx.sel; pthread_mutex_unlock(&g_tx_mu); tx_press(s); return 1; }
    pthread_mutex_lock(&g_tx_mu);
    int dx = bit == DM_BTN_LEFT ? -1 : bit == DM_BTN_RIGHT ? 1 : 0, dy = bit == DM_BTN_UP ? -1 : bit == DM_BTN_DOWN ? 1 : 0;
    if (dx || dy) g_tx.sel = ov_kb_move(g_tx.sel, dx, dy);
    else if (k == AKEYCODE_DEL || bit == DM_BTN_B) { g_tx.n = (int)pf_chop(g_tx.text, (size_t)g_tx.n); }
    else if (bit == DM_BTN_Y) g_tx.shift = !g_tx.shift;
    else tx_add(tx_char(k, meta));
    pthread_mutex_unlock(&g_tx_mu);
    tx_changed();
    return 1;
}
static void tx_touch(const struct dm_front_input *in, float W, float H) {   // a key is pressed when the finger that went down on it lifts there
    int act = in->action, ai = in->action_pointer;
    int i = act == AMOTION_EVENT_ACTION_DOWN || act == AMOTION_EVENT_ACTION_UP ? 0 : ai;
    float p[4]; ov_menu_rect(W, H, p);
    int key = ov_kb_at(in->p[i].x, in->p[i].y, p);
    if (act == AMOTION_EVENT_ACTION_DOWN || act == AMOTION_EVENT_ACTION_POINTER_DOWN) {
        pthread_mutex_lock(&g_tx_mu); g_tx.ptr = key; if (key >= 0) g_tx.sel = key; pthread_mutex_unlock(&g_tx_mu);
        if (key >= 0) tx_changed();
    } else if (act == AMOTION_EVENT_ACTION_UP || act == AMOTION_EVENT_ACTION_POINTER_UP) {
        int down; pthread_mutex_lock(&g_tx_mu); down = g_tx.ptr; g_tx.ptr = -1; pthread_mutex_unlock(&g_tx_mu);
        if (key >= 0 && key == down) tx_press(key);
    }
}
#include "keyboard_android.inc"
static pthread_mutex_t g_keyboard_mu = PTHREAD_MUTEX_INITIALIZER;
static int overlay_text_input(const char *title, const char *sub, const char *guide, const char *initial, int max_chars, char *out, int out_cap) {
    if (!out || out_cap <= 0) return -1;
    if (!g_host.activity || !dm_front_window()) return -1;   // the adb shell executable, or no window yet: nothing is shown
    pthread_mutex_lock(&g_tx_mu);
    const char *t = title && *title ? title : guide && *guide ? guide : sub && *sub ? sub : TR("Enter text", "输入文本");
    snprintf(g_tx.title, sizeof g_tx.title, "%s", t); pf_trim(g_tx.title);
    g_tx.cap = out_cap - 1 < (int)sizeof g_tx.text - 1 ? out_cap - 1 : (int)sizeof g_tx.text - 1;
    g_tx.n = 0; g_tx.text[0] = 0;
    for (const char *s = initial ? initial : ""; *s;) {   // the initial text without its control characters, whole characters only
        const char *c0 = s; uint32_t c = pf_next(&s); int k = (int)(s - c0);
        if (c < 32 || c == 127) continue;
        if (g_tx.n + k > g_tx.cap) break;
        memcpy(g_tx.text + g_tx.n, c0, (size_t)k); g_tx.n += k;
    }
    g_tx.text[g_tx.n] = 0;
    g_tx.max = max_chars > 0 && max_chars < (int)sizeof g_tx.text - 1 ? max_chars : (int)sizeof g_tx.text - 1;
    g_tx.done = g_tx.ok = 0; g_tx.sel = 11; g_tx.shift = g_tx.n == 0; g_tx.ptr = -1;   // the highlight on q; a capital first, as on a phone
    pthread_mutex_unlock(&g_tx_mu);
    dm_input_set(0, 0, 0, 0, 0); dm_touch_set(NULL, 0); atomic_store(&g_touch_btn, 0);   // nothing stays pressed in the game
    atomic_store(&g_tx_on, 1); hold_sync(); tx_changed();
    LOG("[text] entry open: \"%s\" (at most %d characters)", g_tx.title, g_tx.max);
    pthread_mutex_lock(&g_tx_mu);
    while (!g_tx.done) pthread_cond_wait(&g_tx_cv, &g_tx_mu);
    int ok = g_tx.ok; if (ok) snprintf(out, (size_t)out_cap, "%s", g_tx.text);
    pthread_mutex_unlock(&g_tx_mu);
    atomic_store(&g_tx_on, 0); hold_sync(); dm_overlay_redraw();
    LOG("[text] entry %s", ok ? "accepted" : "cancelled");
    return ok;
}

int front_text_input(const char *title, const char *sub, const char *guide, const char *initial, int max_chars, char *out, int out_cap) {
    if (pthread_mutex_trylock(&g_keyboard_mu)) { LOG("[text] request cancelled: another keyboard request is active"); return 0; }
    int result = android_text_input(title, sub, guide, initial, max_chars, out, out_cap);
    if (result == -2) result = overlay_text_input(title, sub, guide, initial, max_chars, out, out_cap);
    pthread_mutex_unlock(&g_keyboard_mu);
    return result;
}

__attribute__((weak)) void dm_picture_rect(float r[4]);   // gfx_vk_present.c
// Stick area half screen (issue #589): a touch that went down on no control is the stick of its half of the window, while the gamepad shows (not with it
// hidden or a touch-only game's DM_TOUCH start: those touches stay the game's), the player has not hidden that stick, and no other finger holds it (a second
// finger on the same half stays the game's touch screen). With the gamepad in the band under the picture (ov_band), the picture keeps its touches
static int zone_stick(int id, float x, float y, float W, float H) {
    if (!dm_menu_setting_get("stick_zone", 0) || dm_overlay_visible() != 1 || atomic_load(&g_edit)) return -1;
    float y0, bh; if (ov_band(W, H, &y0, &bh) && y < y0) return -1;
    int kind = x < W / 2 ? OV_STICK_L : OV_STICK_R;
    for (int i = 0; i < OV_N; i++) {
        if (OV_CTLS[i].kind != kind || ov_off(&OV_CTLS[i])) continue;
        for (int j = 0; j < 32; j++) if (j != id && g_ptr_ctl[j] == i + 1) return -1;
        return i;
    }
    return -1;
}
static void touch_event(const struct dm_front_input *in) {
    ANativeWindow *w = phone_window(); float W = w ? (float)ANativeWindow_getWidth(w) : 1, H = w ? (float)ANativeWindow_getHeight(w) : 1;
    if (atomic_load(&g_tx_on)) { tx_touch(in, W, H); return; }   // the text entry's keys
    if (atomic_load(&g_menu)) {
        if (atomic_load(&g_edit)) { ed_touch(in, W, H); return; }   // the layout editor keeps its own touch
        // the shared ImGui menu (openspec overlay-menu D9): the touch becomes the UI's mouse — one
        // pointer (the first down) is the mouse; extra fingers are ignored
        static int ui_ptr = -1;
        int act = in->action, ai = in->action_pointer;
        int i = act == AMOTION_EVENT_ACTION_DOWN || act == AMOTION_EVENT_ACTION_UP ? 0 : ai;
        if (act == AMOTION_EVENT_ACTION_DOWN) { ui_ptr = in->p[0].id & 31; dmui_input_mouse(in->p[0].x, in->p[0].y); dmui_input_mouse_btn(0, 1); }
        else if (act == AMOTION_EVENT_ACTION_MOVE) { for (int k = 0; k < in->pointers; k++) if ((in->p[k].id & 31) == ui_ptr) dmui_input_mouse(in->p[k].x, in->p[k].y); }
        else if ((act == AMOTION_EVENT_ACTION_UP || act == AMOTION_EVENT_ACTION_POINTER_UP) && (in->p[i].id & 31) == ui_ptr) { dmui_input_mouse(in->p[i].x, in->p[i].y); dmui_input_mouse_btn(0, 0); ui_ptr = -1; }
        else if (act == AMOTION_EVENT_ACTION_CANCEL) { dmui_input_mouse_btn(0, 0); ui_ptr = -1; }
        return;
    }
    int act = in->action, ai = in->action_pointer;
    int pc = in->pointers;
    if (act == AMOTION_EVENT_ACTION_DOWN || act == AMOTION_EVENT_ACTION_POINTER_DOWN) {
        int i = act == AMOTION_EVENT_ACTION_DOWN ? 0 : ai, id = in->p[i].id & 31;
        // the first finger down: no other is, so every pointer's control is stale (a lift the text entry took, tx_touch), which zone_stick would read as a held stick
        if (act == AMOTION_EVENT_ACTION_DOWN) for (int k = 0; k < 32; k++) g_ptr_ctl[k] = 0;
        int c = ctl_at(in->p[i].x, in->p[i].y, W, H);
        if (c < 0) c = zone_stick(id, in->p[i].x, in->p[i].y, W, H);
        g_ptr_ctl[id] = c + 1;
        g_ptr_origin[id][0] = in->p[i].x; g_ptr_origin[id][1] = in->p[i].y;
        if (c >= 0 && OV_CTLS[c].kind == OV_MENU) { atomic_store(&g_menu_t, mono_ns()); dm_haptics_android_tap(); menu_grab(id, &OV_CTLS[c], in->p[i].x, in->p[i].y, W, H); }
        if (!atomic_exchange(&g_overlay, 1) && !atomic_load(&g_pads)) dm_haptics_android_device(-1);   // keep vibration on a used controller that is still attached
    }
    uint64_t btn = 0; int32_t lx = 0, ly = 0, rx = 0, ry = 0; float kn[2][2] = {{0, 0}, {0, 0}}, at[2][2] = {{-1, -1}, {-1, -1}}; int open = 0, held[2] = {0, 0};
    dm_touch t[16]; int n = 0;
    float pic[4] = {0, 0, 1, 1}; if (dm_picture_rect) dm_picture_rect(pic); if (pic[2] <= 0 || pic[3] <= 0) pic[2] = pic[3] = 1;   // gfx_vk_present.c: the picture inside the window
    for (int i = 0; i < pc; i++) {
        int id = in->p[i].id & 31;
        int lifted = act == AMOTION_EVENT_ACTION_UP || act == AMOTION_EVENT_ACTION_CANCEL || (act == AMOTION_EVENT_ACTION_POINTER_UP && i == ai);
        float x = in->p[i].x, y = in->p[i].y;
        int c = g_ptr_ctl[id] - 1;
        if (lifted) {
            if (c >= 0 && OV_CTLS[c].kind == OV_MENU) {   // a tap opens the menu; a drag leaves the button where it is
                atomic_store(&g_menu_t, 0);
                if (id == g_drag.id && g_drag.moved) { cust_save(); float mx = 0, my = 0, ms; dm_overlay_custom(dm_overlay_layout(), c, &mx, &my, &ms); LOG("[overlay] menu button moved to %.3f, %.3f", mx, my); }
                else open = act != AMOTION_EVENT_ACTION_CANCEL;
                if (id == g_drag.id) g_drag.id = -1;
            }
            g_ptr_ctl[id] = 0; continue;
        }
        if (c < 0) { if (n < 16) { t[n].id = (uint32_t)id & 15; t[n].x = (x / W - pic[0]) / pic[2]; t[n].y = (y / H - pic[1]) / pic[3]; n++; } continue; }   // relative to the game's picture
        const ov_ctl *k = &OV_CTLS[c];
        if (k->kind == OV_MENU) { if (id == g_drag.id) menu_drag(k, x, y, W, H); continue; }
        float b[4]; ov_box(k, W, H, b);
        float dx = (x - b[0]) / b[2], dy = (y - b[1]) / b[2], m = sqrtf(dx * dx + dy * dy);   // in the control's half widths (a stick's or the d-pad's radius)
        if (k->kind == OV_BUTTON) btn |= ov_button_bits(OV_CTLS, k, x, y, W, H);
        else if (k->kind == OV_DPAD) {
            if (m > 0.25f) { float a = atan2f(dy, dx); int s = (int)lroundf(a / (3.14159265f / 4)) & 7;   // 8 directions, 0 = right, clockwise (y grows downward)
                static const uint64_t dir[8] = {DM_BTN_RIGHT, DM_BTN_RIGHT | DM_BTN_DOWN, DM_BTN_DOWN, DM_BTN_DOWN | DM_BTN_LEFT, DM_BTN_LEFT, DM_BTN_LEFT | DM_BTN_UP, DM_BTN_UP, DM_BTN_UP | DM_BTN_RIGHT};
                btn |= dir[s]; }
        } else {
            float ox = fminf(fmaxf(g_ptr_origin[id][0], b[2]), W - b[2]);
            float oy = fminf(fmaxf(g_ptr_origin[id][1], b[2]), H - b[2]);
            ov_touch_stick(x - ox, y - oy, b[2], k->kind == OV_STICK_R, &dx, &dy);
            if (dm_menu_setting_get("stick_zone", 0)) { at[k->kind == OV_STICK_R][0] = ox / W; at[k->kind == OV_STICK_R][1] = oy / H; }   // the stick drawn where the finger went down
            kn[k->kind == OV_STICK_R][0] = dx; kn[k->kind == OV_STICK_R][1] = dy; held[k->kind == OV_STICK_R] = 1;   // the knob shows the output
            int32_t sx = (int32_t)(dx * DM_STICK_MAX), sy = (int32_t)(-dy * DM_STICK_MAX);
            if (k->kind == OV_STICK_L) { lx = sx; ly = sy; } else { rx = sx; ry = sy; }
        }
    }
    uint64_t previous = atomic_exchange(&g_touch_btn, btn);
    uint64_t down = btn & ~previous, up = previous & ~btn; int64_t now = mono_ns();
    for (int b = 0; b < 16; b++) { if (down >> b & 1) atomic_store(&g_press_t[b], now); else if (up >> b & 1) atomic_store(&g_press_t[b], 0); }
    if (down) dm_haptics_android_tap();   // a tick for each button (or d-pad direction) the finger reaches
    for (int s = 0; s < 2; s++) for (int a = 0; a < 2; a++) atomic_store(&g_knob[s][a], (int)(kn[s][a] * 10000));
    for (int s = 0; s < 2; s++) for (int a = 0; a < 2; a++) atomic_store(&g_stick_at[s][a], at[s][0] < 0 ? 0 : 1 + (int)lroundf(at[s][a] * 10000));
    for (int s = 0; s < 2; s++) if (!held[s]) atomic_store(&g_stick_t[s], 0); else if (!atomic_load(&g_stick_t[s])) atomic_store(&g_stick_t[s], now);
    dm_input_set(btn, lx, ly, rx, ry);
    dm_touch_set(t, n);
    if (open) menu_open(-1);
}
static void pad_mark_used(int32_t device, int p) {   // p: the player its input goes to (pad_player)
    g_pad_used = 1;
    atomic_store(&g_pad_in, device);
    // The touch gamepad and the game's rumble are player 1's as the game sees it: player 1's own input, and in a one-player game every player's, which hle_hid.c merges into
    // player 1 (dm_player_seen_as). Another player's input (or a controller's with no player) leaves them as they are: after player 1's controller went, player 1 plays on
    // touch, and player 2's presses used to hide those controls (PR #238 review)
    if (dm_player_seen_as(p) != 0) return;
    atomic_store(&g_overlay, 0);
    dm_haptics_android_device(device);   // the game's rumble goes to player 1's controller
}
// ---- 引导与生命周期的中性入口（front_input.h）：NativeActivity 的壳与 App 的适配层共用 ----
void dm_front_pause(void) { go_background(); dm_perf_gpu_release(); }
void dm_front_resume(void) { go_foreground(); }
void dm_front_focus(int focused) { if (atomic_load(&g_running) && !atomic_load(&g_bg)) dm_focus_set(focused ? 1 : 2); }
void dm_front_destroy(void) { dm_perf_gpu_release(); _exit(0); }   // one game per process
int dm_front_quit_pending(void) { return g_quit; }
void dm_front_window_created(ANativeWindow *w) { pthread_mutex_lock(&g_win_mu); g_win = w; pthread_mutex_unlock(&g_win_mu); }
void dm_front_window_destroyed(void) { pthread_mutex_lock(&g_win_mu); g_win = NULL; pthread_mutex_unlock(&g_win_mu); vk_window_lost(); }
int dm_front_rumble_on(void) { return dm_menu_setting_get("rumble", 1); }

// a pad state's DM_BTN bit → the UI's semantic key (-1: the menu does not use it)
static int dmui_key_of(uint64_t bit) {
    switch (bit) {
    case DM_BTN_A: return DMUI_KEY_OK; case DM_BTN_B: return DMUI_KEY_BACK;
    case DM_BTN_UP: return DMUI_KEY_UP; case DM_BTN_DOWN: return DMUI_KEY_DOWN;
    case DM_BTN_LEFT: return DMUI_KEY_LEFT; case DM_BTN_RIGHT: return DMUI_KEY_RIGHT;
    case DM_BTN_L: case DM_BTN_ZL: return DMUI_KEY_TAB_PREV;
    case DM_BTN_R: case DM_BTN_ZR: return DMUI_KEY_TAB_NEXT;
    default: return -1;   // X/Y, the sticks' presses, +/−: reserved rows and panels use them later
    }
}

// ---- 裸数据入口（front_input.h）：壳把它们喂进来，核心不做任何平台调用 ----
static int key_data(int32_t src, int32_t device, int32_t k, int32_t action, int32_t repeat) {
    int down = action == AKEY_EVENT_ACTION_DOWN;
    if (k == AKEYCODE_BACK || k == AKEYCODE_BUTTON_MODE || k == AKEYCODE_MENU) {   // the menu, both ways (Back would otherwise finish the activity, and the game with it)
        if (down && repeat == 0) { if (atomic_load(&g_menu)) menu_close(); else menu_open(k == AKEYCODE_BACK ? -1 : 0); }
        return 1;
    }
    uint64_t bit = key_bit(k);
    if (!bit) {   // the rest: the system's. A controller's key nothing maps is logged once, so a new controller's menu key can be found
        static uint8_t seen[64];
        if ((src & AINPUT_SOURCE_GAMEPAD) == AINPUT_SOURCE_GAMEPAD && down && k >= 0 && k < 512 && !(seen[k >> 3] >> (k & 7) & 1)) {
            seen[k >> 3] |= (uint8_t)(1 << (k & 7)); LOG("[input] controller key %d (device %d): not mapped", k, device); }
        return 0;
    }
    pthread_mutex_lock(&g_slot_mu); int p = pad_player(device, src, down); pthread_mutex_unlock(&g_slot_mu);   // (a release takes no player either)
    if (down) pad_mark_used(device, p);   // a release after a touch must not hide the controls again
    if (atomic_load(&g_menu)) {
        if (atomic_load(&g_edit)) { if (down && repeat == 0) ed_key(bit); return 1; }   // the layout editor keeps its own keys
        if (repeat == 0) { int dk = dmui_key_of(bit); if (dk >= 0) dmui_input_pad(dk, down); }   // the shared menu: auto-repeat is ImGui's own
        return 1;
    }
    if (p < 0) return 1;
    pthread_mutex_lock(&g_slot_mu);
    if (down) g_btn[p] |= bit; else if (action == AKEY_EVENT_ACTION_UP) g_btn[p] &= ~bit;
    dm_pad_players(pad_slot_mask(&g_slots) | 1); pad_publish(p); pthread_mutex_unlock(&g_slot_mu); return 1;
}
static int axes_data(int32_t src, int32_t device, const float axes[8]) {
    // Idle reports still release game inputs, but only a mapped axis outside its dead zone takes over from touch, or takes a player.
    int live = axis(axes[0]) || axis(axes[1]) || axis(axes[2]) || axis(axes[3]) || pad_axis_buttons(axes);
    pthread_mutex_lock(&g_slot_mu); int p = pad_player(device, src, live); pthread_mutex_unlock(&g_slot_mu);
    if (live) pad_mark_used(device, p);
    if (atomic_load(&g_menu)) {   // the hat or the left stick (past half travel) moves the menu's highlight, on edge transitions
        static float hx, hy; float x = axes[6], y = axes[7], sx = axes[0], sy = axes[1];
        if (fabsf(sx) > fabsf(x)) x = sx;
        if (fabsf(sy) > fabsf(y)) y = sy;   // whichever is further from centre steers (tx_axes' rule)
        int up = y < -0.5f && hy >= -0.5f, dn = y > 0.5f && hy <= 0.5f, lf = x < -0.5f && hx >= -0.5f, rt = x > 0.5f && hx <= 0.5f;
        hx = x; hy = y;
        if (atomic_load(&g_edit)) {   // the editor's d-pad navigation (its own key handler)
            if (up) ed_key(DM_BTN_UP); else if (dn) ed_key(DM_BTN_DOWN);
            if (lf) ed_key(DM_BTN_LEFT); else if (rt) ed_key(DM_BTN_RIGHT);
            return 1;
        }
        if (up) { dmui_input_pad(DMUI_KEY_UP, 1); dmui_input_pad(DMUI_KEY_UP, 0); }
        else if (dn) { dmui_input_pad(DMUI_KEY_DOWN, 1); dmui_input_pad(DMUI_KEY_DOWN, 0); }
        if (lf) { dmui_input_pad(DMUI_KEY_LEFT, 1); dmui_input_pad(DMUI_KEY_LEFT, 0); }
        else if (rt) { dmui_input_pad(DMUI_KEY_RIGHT, 1); dmui_input_pad(DMUI_KEY_RIGHT, 0); }
        return 1;
    }
    if (p < 0) return 1;   // a controller with no player: its idle reports have nothing to release (given to player 1, they let go of player 1's stick)
    pthread_mutex_lock(&g_slot_mu); memcpy(g_ax[p], axes, sizeof g_ax[p]);
    dm_pad_players(pad_slot_mask(&g_slots) | 1); pad_publish(p); pthread_mutex_unlock(&g_slot_mu); return 1;
}
static int tx_axes(const float axis[8]) {
    // the d-pad (reported as a hat on Retroid and many Android handhelds) or the left stick moves the text-entry highlight on edge transitions, as the pause menu uses the hat; touch taps the keys (tx_touch)
    static float thx, thy;
    float hx = axis[6], hy = axis[7], sx = axis[0], sy = axis[1];
    float x = fabsf(sx) > fabsf(hx) ? sx : hx, y = fabsf(sy) > fabsf(hy) ? sy : hy;
    int dx = 0, dy = 0;
    if (y < -0.5f && thy >= -0.5f) dy = -1; else if (y > 0.5f && thy <= 0.5f) dy = 1;
    if (x < -0.5f && thx >= -0.5f) dx = -1; else if (x > 0.5f && thx <= 0.5f) dx = 1;
    thx = x; thy = y;
    if (dx || dy) { pthread_mutex_lock(&g_tx_mu); g_tx.sel = ov_kb_move(g_tx.sel, dx, dy); pthread_mutex_unlock(&g_tx_mu); tx_changed(); }
    return 1;
}
int dm_front_key(int32_t source, int32_t device, int32_t code, int32_t action, int32_t repeat, int32_t meta) {
    if (atomic_load(&g_tx_on)) return tx_key(source, device, code, action, meta);   // the text entry takes every key while it is open
    return key_data(source, device, code, action, repeat);
}
int dm_front_axes(int32_t source, int32_t device, const float axis[8]) {
    if (atomic_load(&g_tx_on)) return tx_axes(axis);
    return axes_data(source, device, axis);
}
int dm_front_pointers(int32_t source, int32_t device, int32_t action, int32_t action_pointer, const dm_front_pointer *pointers, int n) {
    if ((source & AINPUT_SOURCE_TOUCHSCREEN) != AINPUT_SOURCE_TOUCHSCREEN) return 0;
    struct dm_front_input in = {.source = source, .device = device, .action = action, .action_pointer = action_pointer,
                                .pointers = n < 16 ? n : 16};
    for (int i = 0; i < in.pointers; i++) in.p[i] = pointers[i];
    touch_event(&in); return 1;
}
// ---- NativeActivity 的壳：框架的回调与队列，转成裸数据交给上面的核心 ----
static int handle_event(AInputEvent *e) {
    int32_t src = AInputEvent_getSource(e);
    if (AInputEvent_getType(e) == AINPUT_EVENT_TYPE_KEY)
        return dm_front_key(src, AInputEvent_getDeviceId(e), AKeyEvent_getKeyCode(e),
                            AKeyEvent_getAction(e), AKeyEvent_getRepeatCount(e), AKeyEvent_getMetaState(e));
    if (src & (AINPUT_SOURCE_JOYSTICK | AINPUT_SOURCE_GAMEPAD)) {
        float axis[8] = {
            AMotionEvent_getAxisValue(e, AMOTION_EVENT_AXIS_X, 0), AMotionEvent_getAxisValue(e, AMOTION_EVENT_AXIS_Y, 0),
            AMotionEvent_getAxisValue(e, AMOTION_EVENT_AXIS_Z, 0), AMotionEvent_getAxisValue(e, AMOTION_EVENT_AXIS_RZ, 0),
            AMotionEvent_getAxisValue(e, AMOTION_EVENT_AXIS_LTRIGGER, 0), AMotionEvent_getAxisValue(e, AMOTION_EVENT_AXIS_RTRIGGER, 0),
            AMotionEvent_getAxisValue(e, AMOTION_EVENT_AXIS_HAT_X, 0), AMotionEvent_getAxisValue(e, AMOTION_EVENT_AXIS_HAT_Y, 0),
        };
        if (axis[4] == 0) axis[4] = AMotionEvent_getAxisValue(e, AMOTION_EVENT_AXIS_BRAKE, 0);
        if (axis[5] == 0) axis[5] = AMotionEvent_getAxisValue(e, AMOTION_EVENT_AXIS_GAS, 0);
        return dm_front_axes(src, AInputEvent_getDeviceId(e), axis);
    }
    if ((src & AINPUT_SOURCE_TOUCHSCREEN) == AINPUT_SOURCE_TOUCHSCREEN) {
        dm_front_pointer p[16];
        int n = (int)AMotionEvent_getPointerCount(e); if (n > 16) n = 16;
        for (int i = 0; i < n; i++) { p[i].id = (int32_t)AMotionEvent_getPointerId(e, (size_t)i) & 31; p[i].x = AMotionEvent_getX(e, (size_t)i); p[i].y = AMotionEvent_getY(e, (size_t)i); }
        return dm_front_pointers(src, AInputEvent_getDeviceId(e),
                                 AMotionEvent_getAction(e) & AMOTION_EVENT_ACTION_MASK,
                                 (int32_t)(AMotionEvent_getAction(e) >> AMOTION_EVENT_ACTION_POINTER_INDEX_SHIFT), p, n);
    }
    return 0;
}
static int on_input(int fd, int events, void *data) {
    (void)fd; (void)events; (void)data;
    AInputEvent *e;
    while (g_queue && AInputQueue_getEvent(g_queue, &e) >= 0) {
        // no preDispatch: the app shows no soft keyboard (the text entry draws its own), and the IME's pre-dispatch swallowed a keyboard's letter keys
        AInputQueue_finishEvent(g_queue, e, handle_event(e));
    }
    return 1;
}
static void ext_touch_drain(void) {
    pthread_mutex_lock(&g_ext_touch_mu);
    ext_touch *item = g_ext_touch_head; g_ext_touch_head = g_ext_touch_tail = NULL;
    pthread_mutex_unlock(&g_ext_touch_mu);
    while (item) { ext_touch *next = item->next; if (dm_external_active() && item->epoch == atomic_load(&g_external_epoch)) handle_event((AInputEvent *)item->event); g_input_release(item->event); free(item); item = next; }
}
// ---- shaking the device: the controller is shaken (DM_BTN_SHAKE: its six-axis sensor, hle_hid.c; Super Mario Odyssey's cap throw) ----
// The accelerometer at 60 Hz on the input thread's looper (no permission needed): gravity is followed by a slow low-pass (about 0.8 s), and a sample whose acceleration beyond it
// exceeds DM_SHAKE_G (1.5 G by default; env.txt overrides) is a hit. The controller is shaken until 120 ms after the last hit: a flick is one shake (the host finishes it as a whole
// cycle) and shaking on keeps it going. It goes through player 1's controller path, so it adds to the on-screen gamepad and a controller alike. Off while the app is in the background
// ---- the device's motion: player 1's six-axis sensor turns as the device does (dm_motion_set, hle_hid.c), as the Joy-Cons turn with the console in handheld mode (aiming
// by motion: The Legend of Zelda: Tears of the Kingdom's bow). The gyroscope at 200 Hz (the Switch sensor's rate) with the latest accelerometer sample, in the screen's frame
// (x right, y to the top edge, z out of the screen: Android gives them in the device's natural orientation, so they turn with the display's rotation, read through JNI every
// 250 ms because a 180-degree flip in sensorLandscape sends no configuration change), angular velocity in revolutions / s and gravity's direction in G (the opposite sign of
// Android's). The same mapping as yuzu's Android front end (EmulationActivity: rotation 270 = (y, -x, z), 90 = (-y, x, z); yuzu divides by 6 for 2 pi). DM_MOTION=0 turns it off
// (the sensor at rest, as before); DM_MOTION_LOG=1 logs the mapped values once a second. Off in the background with the accelerometer
static ASensorEventQueue *g_sq; static const ASensor *g_accel, *g_gyro;
static void shake_sensor(int on) {
    if (!g_sq || !g_accel) return;
    // the rate goes with the registration: enableSensor + setEventRate left it at the default 200 ms on the Y700 (dumpsys sensorservice), too slow for a flick.
    // 200 Hz with the gyroscope (its samples carry the latest acceleration), 60 Hz for shaking alone
    if (on) ASensorEventQueue_registerSensor(g_sq, g_accel, g_gyro ? 5000 : 16667, 0); else ASensorEventQueue_disableSensor(g_sq, g_accel);
    if (g_gyro) { if (on) ASensorEventQueue_registerSensor(g_sq, g_gyro, 5000, 0); else ASensorEventQueue_disableSensor(g_sq, g_gyro); }
}
static JNIEnv *g_ienv; static jobject g_display; static jmethodID g_mRotation;   // the input thread's JNI: Display.getRotation
static int g_rot;   // the display's rotation, Surface.ROTATION_0..270 = 0..3
static void rotation_start(void) {
    JavaVM *vm = g_host.vm; JNIEnv *E;
    if (!vm || (*vm)->AttachCurrentThread(vm, &E, NULL) != JNI_OK) { LOG("[RED] front end: the input thread cannot attach to the Java VM: motion keeps rotation 0"); return; }
    jclass cA = (*E)->GetObjectClass(E, g_host.activity); jmethodID mWm = (*E)->GetMethodID(E, cA, "getWindowManager", "()Landroid/view/WindowManager;");
    jobject wm = mWm ? (*E)->CallObjectMethod(E, g_host.activity, mWm) : NULL; if (jx(E) || !wm) { LOG("[RED] front end: no WindowManager: motion keeps rotation 0"); return; }
    jclass cWm = (*E)->FindClass(E, "android/view/WindowManager"), cD = (*E)->FindClass(E, "android/view/Display");
    jmethodID mDisp = cWm ? (*E)->GetMethodID(E, cWm, "getDefaultDisplay", "()Landroid/view/Display;") : NULL; if (jx(E) || !mDisp || !cD) return;
    jobject d = (*E)->CallObjectMethod(E, wm, mDisp); g_mRotation = (*E)->GetMethodID(E, cD, "getRotation", "()I"); if (jx(E) || !d || !g_mRotation) return;
    g_display = (*E)->NewGlobalRef(E, d); g_ienv = E;
}
static void rotation_poll(int64_t now) {
    static int64_t next; static int first = 1;
    if (!g_display || now < next) return;
    next = now + 250000000;
    int r = (*g_ienv)->CallIntMethod(g_ienv, g_display, g_mRotation); if (jx(g_ienv)) return;
    if ((r & 3) != g_rot || first) LOG("front end: display rotation %d degrees: motion axes follow it", (r & 3) * 90);
    g_rot = r & 3; first = 0;
}
static void motion_feed(const ASensorEvent *e, const double acc[3]) {   // a gyroscope sample with the latest acceleration (device frame, m/s^2) → the host
    static int log = -1; static int64_t logged;
    if (log < 0) { const char *v = getenv("DM_MOTION_LOG"); log = v && atoi(v) > 0; }
    rotation_poll(e->timestamp);
    double g[3] = {e->vector.x, e->vector.y, e->vector.z}, a[3] = {acc[0], acc[1], acc[2]};
    // device (natural orientation) → screen: 90 = (-y, x), 180 = (-x, -y), 270 = (y, -x); z stays
    for (double *v = g; v; v = v == g ? a : NULL) { double x = v[0], y = v[1];
        switch (g_rot) { case 1: v[0] = -y; v[1] = x; break; case 2: v[0] = -x; v[1] = -y; break; case 3: v[0] = y; v[1] = -x; break; default: break; } }
    float fa[3], fg[3];
    for (int i = 0; i < 3; i++) { fg[i] = (float)(g[i] / (2 * M_PI)); fa[i] = (float)(-a[i] / ASENSOR_STANDARD_GRAVITY); }
    dm_motion_set(fa, fg, e->timestamp);
    if (log && e->timestamp - logged >= 1000000000) { logged = e->timestamp;
        LOG("front end: motion (rotation %d) acc %+.2f %+.2f %+.2f G, gyro %+.3f %+.3f %+.3f rev/s", g_rot * 90, fa[0], fa[1], fa[2], fg[0], fg[1], fg[2]); }
}
// Opt in only after checking the game's raw-motion gestures on the target device.
// The default keeps the verified automatic Shake path, including on gyro devices.
static int motion_raw(void) {
    static int on = -1;
    if (on < 0) { const char *e = getenv("DM_MOTION_RAW"); on = e && atoi(e) > 0; }
    return on;
}
static int on_sensor(int fd, int events, void *data) {
    (void)fd; (void)events; (void)data;
    static double thr, gx, gy, gz, peak, acc[3] = {0, 0, ASENSOR_STANDARD_GRAVITY}; static int64_t last = -1, prev_t; static int init;
    if (!thr) { const char *e = getenv("DM_SHAKE_G"); thr = e && atof(e) > 0 ? atof(e) : 1.5; }
    ASensorEvent ev[16]; ssize_t n;
    while ((n = ASensorEventQueue_getEvents(g_sq, ev, 16)) > 0) for (ssize_t i = 0; i < n; i++) {
        if (ev[i].type == ASENSOR_TYPE_GYROSCOPE) { motion_feed(&ev[i], acc); continue; }
        if (ev[i].type != ASENSOR_TYPE_ACCELEROMETER) continue;
        acc[0] = ev[i].acceleration.x; acc[1] = ev[i].acceleration.y; acc[2] = ev[i].acceleration.z;
        // Opt-in raw motion keeps a flick's measured direction instead of the fixed
        // DM_BTN_SHAKE waveform. Without a gyroscope the shake fallback stays active.
        if (g_gyro && motion_raw()) continue;
        double x = ev[i].acceleration.x / ASENSOR_STANDARD_GRAVITY, y = ev[i].acceleration.y / ASENSOR_STANDARD_GRAVITY, z = ev[i].acceleration.z / ASENSOR_STANDARD_GRAVITY;
        if (!init) { gx = x; gy = y; gz = z; init = 1; prev_t = ev[i].timestamp; }
        double dx = x - gx, dy = y - gy, dz = z - gz, g = sqrt(dx * dx + dy * dy + dz * dz);
        // gravity's low-pass: 0.02 a sample at 60 Hz, about 0.8 s, whatever the rate (200 Hz with the gyroscope)
        double dt = (double)(ev[i].timestamp - prev_t) / 1e9, k = 1 - exp(-(dt > 0 && dt < 0.5 ? dt : 1 / 60.0) / 0.825); prev_t = ev[i].timestamp;
        gx += (x - gx) * k; gy += (y - gy) * k; gz += (z - gz) * k;
        if (g > thr) { if (last < 0) peak = 0; last = ev[i].timestamp; peak = fmax(peak, g); }
        int on = last >= 0 && ev[i].timestamp - last < 120000000;
        if (!on && last >= 0) { LOG("front end: device shaken (peak %.1f G)", peak); last = -1; }
        uint64_t want = on ? DM_BTN_SHAKE : 0;
        if (want != g_shake_btn) { g_shake_btn = want; pthread_mutex_lock(&g_slot_mu); pad_publish(0); pthread_mutex_unlock(&g_slot_mu); }
    }
    return 1;
}
static void shake_start(void) {
    ASensorManager *m = ASensorManager_getInstanceForPackage(NULL);
    g_accel = m ? ASensorManager_getDefaultSensor(m, ASENSOR_TYPE_ACCELEROMETER) : NULL;
    if (!g_accel) { LOG("front end: no accelerometer, shaking the device does nothing"); return; }
    g_sq = ASensorManager_createEventQueue(m, g_ilooper, 2, on_sensor, NULL);
    const char *e = getenv("DM_SHAKE_G"), *mo = getenv("DM_MOTION");
    if (!(mo && !atoi(mo))) {
        g_gyro = ASensorManager_getDefaultSensor(m, ASENSOR_TYPE_GYROSCOPE);
        if (g_gyro) { rotation_start(); LOG("front end: the device's gyroscope (%s) moves the controller's six-axis sensor", ASensor_getName(g_gyro)); }
        else LOG("front end: no gyroscope: using accelerometer-only shake");
    } else LOG("front end: DM_MOTION=0: using accelerometer-only shake");
    if (g_gyro && motion_raw()) LOG("front end: DM_MOTION_RAW=1: raw device motion without automatic shake override");
    else LOG("front end: shaking the device shakes the controller (threshold %.2f G)", e && atof(e) > 0 ? atof(e) : 1.5);
    shake_sensor(!atomic_load(&g_bg));
}
static void *input_thread(void *a) {
    (void)a; JNIEnv *E;
    if (g_vm && (*g_vm)->AttachCurrentThread(g_vm, &E, NULL) == JNI_OK) {   // for pad_key_now and pad_dev_kind; InputDevice.getDevice and getName are needed, getDescriptor is optional
        jclass c = (*E)->FindClass(E, "android/view/InputDevice");
        if (!jx(E) && c) {
            g_in_get = (*E)->GetStaticMethodID(E, c, "getDevice", "(I)Landroid/view/InputDevice;"); jx(E);
            g_in_desc = (*E)->GetMethodID(E, c, "getDescriptor", "()Ljava/lang/String;"); jx(E);
            g_in_name = (*E)->GetMethodID(E, c, "getName", "()Ljava/lang/String;"); jx(E);
            g_in_src = (*E)->GetMethodID(E, c, "getSources", "()I"); jx(E);   // pad_dev_kind: without these the event's source decides
            g_in_virt = (*E)->GetMethodID(E, c, "isVirtual", "()Z"); jx(E);
            if (g_in_get && g_in_name) g_in_cls = (*E)->NewGlobalRef(E, c);
            (*E)->DeleteLocalRef(E, c);
        }
    }
    g_ilooper = ALooper_prepare(0);
    shake_start();
    uint64_t prev = 0, latched = 0, sample = 0; int64_t since = 0;
    for (;;) {
        ALooper_pollOnce(latched ? 10 : -1, NULL, NULL, NULL);
        ext_touch_drain();
        if (!dm_external_active()) { prev = latched = 0; atomic_store(&g_ext_presses, 0); atomic_store(&g_ext_touch_enabled, 0); continue; }
        if (atomic_load(&g_ext_touch_enabled)) continue;
        int toggle = atomic_exchange(&g_ext_menu, 0);
        if (toggle & 1) { if (atomic_load(&g_menu)) menu_close(); else menu_open(0); }
        uint64_t b = atomic_load(&g_ext_buttons), presses = atomic_exchange(&g_ext_presses, 0);
        if (atomic_load(&g_menu)) { uint64_t down = (b & ~prev) | presses; latched = 0; for (int i = 0; i < 16; i++) if (down & (1ull << i)) { if (atomic_load(&g_edit)) ed_key(1ull << i); else { int dk = dmui_key_of(1ull << i); if (dk >= 0) { dmui_input_pad(dk, 1); dmui_input_pad(dk, 0); } } } dm_input_set(0, 0, 0, 0, 0); }
        else {
            int64_t elapsed = mono_ns() - since;
            if (latched && ((elapsed >= 20000000 && dm_input_samples() != sample) || elapsed >= 100000000)) latched = 0;
            if (presses) { latched |= presses; sample = dm_input_samples(); since = mono_ns(); }
            dm_input_set(b | latched, atomic_load(&g_ext_lx), atomic_load(&g_ext_ly), atomic_load(&g_ext_rx), atomic_load(&g_ext_ry));
        }
        prev = b;
    }
    return NULL;
}
static void on_queue_created(ANativeActivity *a, AInputQueue *q) { (void)a; g_queue = q; while (!g_ilooper) usleep(1000); AInputQueue_attachLooper(q, g_ilooper, 1, on_input, NULL); }
static void on_queue_destroyed(ANativeActivity *a, AInputQueue *q) { (void)a; AInputQueue_detachLooper(q); g_queue = NULL; }

// ---- the host ----
int main(int argc, char **argv);   // dm/host/main.c
static void *host_thread(void *a) {
    (void)a;
    char mods[600]; snprintf(mods, sizeof mods, "%s/mods", g_root);
    char *argv[] = {"dmhost", mods, NULL};
    atomic_store(&g_running, 1);
    int rc = main(2, argv);
    LOG("host returned %d", rc);
    { void hlecount_flush(void); hlecount_flush(); }   // DM_HLECOUNT: nnMain's normal return also leaves by _exit, which does not run atexit
    dm_perf_gpu_release();   // the game ended itself: the device-wide KGSL property outlives the process (perf_android.c)
    _exit(rc);
}
static void env_file(const char *path) {   // KEY=VALUE per line (# comments): switches without rebuilding, as the iOS app's Documents/env.txt
    FILE *f = fopen(path, "r"); char line[1024];
    if (!f) return;
    while (fgets(line, sizeof line, f)) {
        char *e = line + strlen(line); while (e > line && (e[-1] == '\n' || e[-1] == '\r' || e[-1] == ' ')) *--e = 0;
        if (!line[0] || line[0] == '#') continue;
        char *eq = strchr(line, '='); if (!eq) continue; *eq = 0; setenv(line, eq + 1, 1);
    }
    fclose(f);
}

static void select_game_language(JNIEnv *env) {
    const char *setting = getenv("DM_LANG");
    if (!setting || strcmp(setting, "system")) return;
    const char *supported = getenv("DM_LANG_SUPPORTED");
    const char *code = android_game_language("", supported);
    if ((*env)->PushLocalFrame(env, 4) == JNI_OK) {
        do {
            jclass locale = (*env)->FindClass(env, "java/util/Locale");
            if (jx(env) || !locale) break;
            jmethodID get = (*env)->GetStaticMethodID(env, locale, "getDefault", "()Ljava/util/Locale;");
            if (jx(env) || !get) break;
            jmethodID tag = (*env)->GetMethodID(env, locale, "toLanguageTag", "()Ljava/lang/String;");
            if (jx(env) || !tag) break;
            jobject current = (*env)->CallStaticObjectMethod(env, locale, get);
            if (jx(env) || !current) break;
            jstring value = (*env)->CallObjectMethod(env, current, tag);
            if (jx(env) || !value) break;
            const char *locale_tag = (*env)->GetStringUTFChars(env, value, NULL);
            if (jx(env) || !locale_tag) break;
            code = android_game_language(locale_tag, supported);
            LOG("[locale] Android %s -> game %s", locale_tag, code);
            (*env)->ReleaseStringUTFChars(env, value, locale_tag);
        } while (0);
        (*env)->PopLocalFrame(env, NULL);
    } else jx(env);
    setenv("DM_LANG", code, 1);
}

// ---- a RomFS outside the app's files folder (env.txt's DM_ROMFS, written by porter install --romfs-at: a game dump another app also reads, a folder on the SD card). The app
// reads it only with All files access (the appop MANAGE_EXTERNAL_STORAGE, Android 11 on) or, on Android 10, READ_EXTERNAL_STORAGE in the legacy storage view: mkapk.py asks
// for both and porter grants them over adb. Without it scoped storage gives the app none of the files another app made there, and the game would fail somewhere in its
// boot with nothing that says why: the app says so in the log, opens Android's page for the switch and ends (not yet seen on a device: the check is from Android's rules) ----
static void open_access_page(JNIEnv *E, jobject a, int sdk) {   // the app's All files access switch (Android 10: its app info page, where its permissions are)
    char uri[300];
    do {
        jclass cA = (*E)->GetObjectClass(E, a); jmethodID mPkg = (*E)->GetMethodID(E, cA, "getPackageName", "()Ljava/lang/String;");
        jstring pkg = mPkg ? (*E)->CallObjectMethod(E, a, mPkg) : NULL; if (jx(E) || !pkg) break;
        const char *pc = (*E)->GetStringUTFChars(E, pkg, NULL); snprintf(uri, sizeof uri, "package:%s", pc ? pc : ""); if (pc) (*E)->ReleaseStringUTFChars(E, pkg, pc);
        jclass cU = (*E)->FindClass(E, "android/net/Uri"); jmethodID mParse = cU ? (*E)->GetStaticMethodID(E, cU, "parse", "(Ljava/lang/String;)Landroid/net/Uri;") : NULL; if (jx(E) || !mParse) break;
        jobject u = (*E)->CallStaticObjectMethod(E, cU, mParse, (*E)->NewStringUTF(E, uri)); if (jx(E) || !u) break;
        jclass cI = (*E)->FindClass(E, "android/content/Intent"); jmethodID mNew = cI ? (*E)->GetMethodID(E, cI, "<init>", "(Ljava/lang/String;Landroid/net/Uri;)V") : NULL; if (jx(E) || !mNew) break;
        jmethodID mStart = (*E)->GetMethodID(E, cA, "startActivity", "(Landroid/content/Intent;)V"); if (jx(E) || !mStart) break;
        const char *pages[] = {sdk >= 30 ? "android.settings.MANAGE_APP_ALL_FILES_ACCESS_PERMISSION" : "android.settings.APPLICATION_DETAILS_SETTINGS", "android.settings.APPLICATION_DETAILS_SETTINGS"};
        for (int i = 0; i < 2; i++) {   // a device without the first page (ActivityNotFoundException) gets the app's info page
            jobject it = (*E)->NewObject(E, cI, mNew, (*E)->NewStringUTF(E, pages[i]), u);
            if (!jx(E) && it) { (*E)->CallVoidMethod(E, a, mStart, it); if (!jx(E)) { LOG("RomFS: opened Android's page %s for the app", pages[i]); return; } }
        }
    } while (0);
    LOG("[RED] RomFS: Android's All files access page could not be opened: open it by hand (Settings > Apps > the game)");
}
static int romfs_readable(JNIEnv *E, jobject activity, const char *internal, int sdk) {   // 0: the game cannot read its RomFS, and the app ends
    const char *r = getenv("DM_ROMFS"), *own[] = {g_root, internal}; char rr[4096], orr[4096];
    const char *rp = r && realpath(r, rr) ? rr : r;   // canonical paths: /sdcard/… is the /storage/emulated/0/… Android names the files folder by
    for (int i = 0; i < 2; i++) { const char *o = own[i] && realpath(own[i], orr) ? orr : own[i]; size_t n = o ? strlen(o) : 0;
        if (!rp || (n && !strncmp(rp, o, n) && (rp[n] == '/' || !rp[n]))) return 1; }   // the app's own folders need no permission
    jclass c; jmethodID m; int ok = -1;   // -1: not known
    if (sdk >= 30) { c = (*E)->FindClass(E, "android/os/Environment"); m = c ? (*E)->GetStaticMethodID(E, c, "isExternalStorageManager", "()Z") : NULL; if (m) ok = (*E)->CallStaticBooleanMethod(E, c, m) ? 1 : 0; }
    else { jstring s = (*E)->NewStringUTF(E, "android.permission.READ_EXTERNAL_STORAGE"); c = (*E)->GetObjectClass(E, activity);
           m = s ? (*E)->GetMethodID(E, c, "checkSelfPermission", "(Ljava/lang/String;)I") : NULL; if (m) ok = (*E)->CallIntMethod(E, activity, m, s) == 0; }   // PERMISSION_GRANTED
    if (jx(E)) ok = -1;
    const char *what = sdk >= 30 ? "All files access" : "the storage permission (READ_EXTERNAL_STORAGE)";
    if (!ok) {
        LOG("[RED] RomFS: %s is outside the app's files folder, and the app does not have %s, so the game cannot read its files there: the game is not started. "
            "Allow it on the device (%s), or install again with porter install, which grants it over adb; the app opens that page and ends",
            r, what, sdk >= 30 ? "Settings > Apps > the game > All files access" : "Settings > Apps > the game > Permissions > Files and media");
        open_access_page(E, activity, sdk); return 0;
    }
    if (ok < 0) LOG("[RED] RomFS: %s is outside the app's files folder, and whether the app has %s is not known (a Java call failed): starting the game anyway", r, what);
    struct stat st; int e = stat(r, &st) ? errno : S_ISDIR(st.st_mode) ? 0 : ENOTDIR;
    if (e) { LOG("[RED] RomFS: %s is not there (errno=%d): an SD card that is not in, or a folder moved or renamed; porter install --romfs-at <folder> points the app at it "
                 "(--romfs-at app: back into the files folder). The game is not started", r, e); return 0; }
    LOG("RomFS: %s, outside the app's files folder (%s granted)", r, what);
    return 1;
}
// The data root the launching intent names (the extra "nx2a.data_root"): a hosting app that keeps several games in
// one package says here which folder is this game's. Without it the rule below stands (an APK of its own carries
// no intent: its data is in its own external directory). The intent comes off the activity's Java object
// (the ANativeActivity struct does not carry it).
static const char *intent_data_root(JNIEnv *env, ANativeActivity *act) {
    static char root[512];
    if (!env || !act->clazz) return NULL;
    jclass cls = (*env)->GetObjectClass(env, act->clazz);
    if (!cls) return NULL;
    jmethodID gi = (*env)->GetMethodID(env, cls, "getIntent", "()Landroid/content/Intent;");
    if (!gi) (*env)->ExceptionClear(env);
    jobject intent = gi ? (*env)->CallObjectMethod(env, act->clazz, gi) : NULL;
    if ((*env)->ExceptionCheck(env)) (*env)->ExceptionClear(env);
    const char *out = NULL;
    if (intent) {
        jclass icls = (*env)->GetObjectClass(env, intent);
        jmethodID get = icls ? (*env)->GetMethodID(env, icls, "getStringExtra", "(Ljava/lang/String;)Ljava/lang/String;") : NULL;
        if (!get) (*env)->ExceptionClear(env);
        jstring key = get ? (jstring)(*env)->NewStringUTF(env, "nx2a.data_root") : NULL;
        jstring value = key ? (jstring)(*env)->CallObjectMethod(env, intent, get, key) : NULL;
        if ((*env)->ExceptionCheck(env)) (*env)->ExceptionClear(env);
        if (value) {
            const char *s = (*env)->GetStringUTFChars(env, value, NULL);
            if (s) { snprintf(root, sizeof root, "%s", s); (*env)->ReleaseStringUTFChars(env, value, s); out = root; }
            (*env)->DeleteLocalRef(env, value);
        }
        if (key) (*env)->DeleteLocalRef(env, key);
        if (icls) (*env)->DeleteLocalRef(env, icls);
        (*env)->DeleteLocalRef(env, intent);
    }
    (*env)->DeleteLocalRef(env, cls);
    return out;
}

// ---- 中性引导：壳准备好数据根与环境后调用（NativeActivity 的 onCreate、App 的 JNI 适配层、将来的 Linux 前端）。
// jvm/env/activity 是宿主的 Java 对象（Java 方法回调与监视线程用）。返回 0 = 游戏开跑；非 0 = 壳应当结束自己
// （存档管理要求结束、RomFS 不可读——退出标记已置，壳在 resume 时结束自己）。----
// The pause menu's UI font (openspec overlay-menu D9): the APK's assets carry a Fusion Pixel TTF
// (font/ui.ttf, subset by build_assets.py); unpack it into the internal files folder once and hand
// it to the menu module. No asset or a failed write: dmui keeps its built-in Latin fallback and the
// menu shows English — never a blocker.
static void menu_font_unpack(void) {
    char dir[700], fp[720];
    snprintf(dir, sizeof dir, "%s/font", g_host.internal); mkdir(dir, 0700);
    snprintf(fp, sizeof fp, "%s/font/ui.ttf", g_host.internal);
    AAsset *a = g_host.assets ? AAssetManager_open(g_host.assets, "font/ui.ttf", AASSET_MODE_BUFFER) : NULL;
    if (a) {
        off_t len = AAsset_getLength(a);
        struct stat st;
        if (len > 0 && (stat(fp, &st) || st.st_size != len)) {   // missing or stale: write it
            const void *buf = AAsset_getBuffer(a);
            FILE *f = buf ? fopen(fp, "wb") : NULL;
            if (f && fwrite(buf, 1, (size_t)len, f) == (size_t)len) fclose(f);
            else { if (f) fclose(f); remove(fp); LOG("[RED] the menu font could not be unpacked to %s: the menu falls back to its built-in Latin font", fp); }
        }
        AAsset_close(a);
    } else LOG("[RED] the APK has no menu font (assets/font/ui.ttf): the menu falls back to its built-in Latin font (English)");
    struct stat st;
    if (!stat(fp, &st) && st.st_size > 0) dmui_set_font(fp);
}
int dm_front_boot(const char *root, const char *internal, int32_t dpi, int32_t sdk,
                  JavaVM *jvm, JNIEnv *env, jobject activity, AAssetManager *assets) {
    snprintf(g_root, sizeof g_root, "%s", root);
    snprintf(g_host.internal, sizeof g_host.internal, "%s", internal);
    // 壳给来的 activity 是本次调用的局部引用（NativeActivity 的 clazz 除外）——监视线程与回调在引导返回之后
    // 还要用它，这里转成全局引用（一个进程一个游戏，引用随之活到进程结束）。
    if (activity) activity = (*env)->NewGlobalRef(env, activity);
    g_host.vm = jvm; g_host.env = env; g_host.activity = activity; g_host.assets = assets;
    g_dpi = dpi;
    jclass activity_class = (*env)->GetObjectClass(env, activity);
    if (activity_class) g_audio_menu_method = (*env)->GetMethodID(env, activity_class, "openAudioMenu", "()V");
    if ((*env)->ExceptionCheck(env)) (*env)->ExceptionClear(env);
    if (activity_class) (*env)->DeleteLocalRef(env, activity_class);
    // the shared menu's platform capabilities (openspec overlay-menu D9): the virtual gamepad's tab,
    // the audio row only when the app answers openAudioMenu, and the performance rows (this front
    // paces frames and clocks the GPU; the Linux front does not, so its menu never shows them)
    dmui_set_caps(DMUI_CAP_GAMEPAD | DMUI_CAP_PERF | (g_audio_menu_method ? DMUI_CAP_AUDIO : 0));
    char p[700];
    snprintf(p, sizeof p, "%s/log.txt", g_root); char prev[720]; snprintf(prev, sizeof prev, "%s/log.prev.txt", g_root); rename(p, prev);
    if (!freopen(p, "w", stderr)) __android_log_print(ANDROID_LOG_ERROR, "dmhost", "cannot write %s", p);
    setvbuf(stderr, NULL, _IOLBF, 0);
    setenv("DM_ROOT", g_root, 1);
    snprintf(p, sizeof p, "%s/RomFS", g_root); setenv("DM_ROMFS", p, 0);
    snprintf(p, sizeof p, "%s/save", internal); mkdir(p, 0700); setenv("DM_SAVE", p, 0);
    snprintf(p, sizeof p, "%s/temp", internal); mkdir(p, 0700); setenv("DM_TEMP", p, 0);
    snprintf(p, sizeof p, "%s/shaders.dmsv", g_root); setenv("DM_VK_SHADERS", p, 0);
    snprintf(p, sizeof p, "%s/env.txt", g_root); env_file(p);
    // 上游一包一游戏，存档平铺在 internal；手机的一个进程装多个游戏，按 DM_GAME_ID（壳从启动参数设置，
    // 旧包的 env.txt 也可能带）分开——旧前端的布局，玩家的既有存档就在这些子目录里
    { const char *gid = getenv("DM_GAME_ID"); char sub[80] = "", q[800];
      if (gid && gid[0] && strlen(gid) < sizeof sub - 2) snprintf(sub, sizeof sub, "/%s", gid);
      if (sub[0]) { snprintf(q, sizeof q, "%s%s", getenv("DM_SAVE"), sub); mkdir(q, 0700); setenv("DM_SAVE", q, 1);
                    snprintf(q, sizeof q, "%s%s", getenv("DM_TEMP"), sub); mkdir(q, 0700); setenv("DM_TEMP", q, 1); } }
    select_game_language(env);   // the game's language from the device's locale (DM_LANG=system follows it)
    { const char *e = getenv("DM_MENU_BUTTON"); if (e && *e && !atoi(e)) { atomic_store(&g_menu_btn, 0); LOG("[overlay] DM_MENU_BUTTON=0: no menu button (Back opens the menu)"); } }
#ifdef DM_RELEASE
    unsetenv("DM_CTL");   // a release build takes no remote key presses (the control file is a development tool)
#endif
    // the save manager's requests (saves_android.c), before the host mounts the save: an import chosen in the menu or pushed by porter, an export porter asks for
    if (dm_saves_start(g_root)) { LOG("[saves] the request asked the app to end: the game is not started"); g_quit = 1; return 1; }
    if (!romfs_readable(env, activity, internal, sdk)) { g_quit = 1; return 1; }   // after the save manager's requests, which need no RomFS
    dm_menu_set_dir(g_root);   // the one settings store (openspec overlay-menu D9): settings.txt in the game's files folder
    // A touch-only game's profile (DM_TOUCH): until the player sets Show gamepad themselves, the game starts with the gamepad hidden, so with dm_overlay_visible() == 2
    // every touch goes to the game's touch screen and only the menu button answers. The player's own switch is saved and wins on the next start.
    { const char *e = getenv("DM_TOUCH"); if (e && atoi(e)) dm_menu_setting_default("overlay", 0); }
    cust_load();   // the layout editor's ui= rows (the store does not model them)
    { int d = dm_menu_setting_get("docked", -1); if (d >= 0) setenv("DM_OPMODE", d ? "1" : "0", 1); }   // over env.txt's: the host reads it once, at its first query
    perf_env_capture(); perf_env_apply();   // the performance rows over env.txt's DM_FPS_PIN / DM_GPU_TURBO (the launch's values captured first, for "follow")
    menu_font_unpack();   // the pause menu's TTF: assets → internal files → dmui_set_font (before the host thread's first frame)
    g_vm = jvm;
    { pthread_t w; if (!pthread_create(&w, NULL, pad_watch, jvm)) pthread_detach(w); }
    { pthread_t w; if (!pthread_create(&w, NULL, temp_watch, jvm)) pthread_detach(w); }
    { pthread_t w; if (!pthread_create(&w, NULL, menu_action_thread, NULL)) pthread_detach(w); }   // the shared menu's platform actions (Quit, the editor, the audio menu)
    LOG("NX2A host on Android: files %s, RomFS %s, saves %s", g_root, getenv("DM_ROMFS"), internal);
    // The game's main thread: a 16 MB stack mapped here and handed over whole (pthread_attr_setstack), so the range pthread_getattr_np reports, which
    // svcQueryMemory gives the game as its main thread stack (hle_svc.c), is exactly mapped memory: IL2CPP's garbage collector scans that range from
    // its bottom, and with bionic's own stack the bottom of the reported range was not readable (SIGSEGV at main+0x2a59b4). A guard page sits below it.
    size_t ssz = 16 << 20, guard = 64 << 10;
    uint8_t *stk = mmap(NULL, ssz + guard, PROT_READ | PROT_WRITE, MAP_PRIVATE | MAP_ANONYMOUS | MAP_NORESERVE, -1, 0);
    pthread_attr_t at; pthread_attr_init(&at);
    if (stk != MAP_FAILED) { mprotect(stk, guard, PROT_NONE); pthread_attr_setstack(&at, stk + guard, ssz); } else pthread_attr_setstacksize(&at, ssz);
    pthread_t t; if (pthread_create(&t, &at, host_thread, NULL)) LOG("[RED] cannot start the host thread"); else pthread_detach(t);
    pthread_attr_destroy(&at);
    return 0;
}
// ---- NativeActivity 的壳：回调表、窗口标志与队列线程是它的事；引导交给上面的中性入口 ----
__attribute__((visibility("default"))) void ANativeActivity_onCreate(ANativeActivity *act, void *saved, size_t saved_size) {
    (void)saved; (void)saved_size;
    int32_t dpi; int sdk; { AConfiguration *cfg = AConfiguration_new(); AConfiguration_fromAssetManager(cfg, act->assetManager); dpi = AConfiguration_getDensity(cfg); sdk = AConfiguration_getSdkVersion(cfg); AConfiguration_delete(cfg); }
    act->callbacks->onNativeWindowCreated = on_window_created; act->callbacks->onNativeWindowDestroyed = on_window_destroyed;
    act->callbacks->onInputQueueCreated = on_queue_created; act->callbacks->onInputQueueDestroyed = on_queue_destroyed;
    act->callbacks->onPause = on_pause; act->callbacks->onResume = on_resume; act->callbacks->onWindowFocusChanged = on_window_focus; act->callbacks->onDestroy = on_destroy;
    ANativeActivity_setWindowFlags(act, AWINDOW_FLAG_KEEP_SCREEN_ON | AWINDOW_FLAG_FULLSCREEN, 0);
    static int started; if (started++) return;   // a second onCreate (configuration change) keeps the running game
    JNIEnv *env = act->env;
    jclass activity_class = (*env)->GetObjectClass(env, act->clazz);
    if (activity_class) g_audio_menu_method = (*env)->GetMethodID(env, activity_class, "openAudioMenu", "()V");
    if ((*env)->ExceptionCheck(env)) (*env)->ExceptionClear(env);
    if (activity_class) (*env)->DeleteLocalRef(env, activity_class);
    const char *root = act->externalDataPath ? act->externalDataPath : act->internalDataPath;
    {   // the launching intent may name another folder (a hosting app with several games in one package)
        const char *named = intent_data_root(env, act);
        if (named && named[0]) root = named;
    }
    if (dm_front_boot(root, act->internalDataPath, dpi, sdk, act->vm, env, act->clazz, act->assetManager)) return;
    dm_haptics_android_start(act, dm_menu_setting_get("rumble", 1)); dm_lan_android_start(act);
    pthread_t t; pthread_create(&t, NULL, input_thread, NULL); pthread_detach(t);
}
