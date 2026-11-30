// The menu's UI frame: Dear ImGui (through cimgui) drawing the declarative item table. C on
// this side; the library's C++ and its Vulkan backend stay inside third_party/cimgui/ (the shim
// exposes exactly what the header needs). See dmui.h for the threading and lifecycle contract.
#include "dmui.h"
#include "dm_menu.h"
#include "dm_fps_opts.h"   // android/dm_fps_opts.h: the FPSO_* encoding the counter's options reuse
#define CIMGUI_DEFINE_ENUMS_AND_STRUCTS
#include "../third_party/cimgui/cimgui.h"
#include "../third_party/cimgui/dmui_impl_vulkan_shim.h"
#include <stdatomic.h>
#include <pthread.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>

uint64_t now_ns(void);

// ---- state: the context lives where dmui_frame runs; events queue across the threads ----
static _Atomic int g_open, g_action, g_frame_wanted, g_flush;
static _Atomic int g_confirm_quit;   // the Quit row's "Quit to the launcher?" confirmation is up (context thread draws it)
static int g_ctx;                 // igCreateContext done (the context thread sets it; only it reads)
static int g_vk_ready, g_vk_format, g_vk_dynamic, g_vk_init_tried;
static int g_tab, g_tab_flip;     // the open tab; a switch this frame (focus goes to the first row)
static int g_zh;                  // the words: Chinese when the pack's DM_LANG is zh* and a CJK font loaded (ctx_ensure)
static int lang_wants_zh(void) { const char *l = getenv("DM_LANG"); return l && !strncmp(l, "zh", 2); }
static char g_font[600];
static uint64_t g_last_ns;
static int g_drawn;               // set once the first non-empty DrawData is logged (real drawing evidence)

typedef struct { int type, a, b; float x, y; } ev;
enum { EV_KEY, EV_PAD, EV_MOUSE_POS, EV_MOUSE_BTN, EV_WHEEL };
#define EV_N 256
static ev g_ev[EV_N];
static unsigned g_ev_head, g_ev_tail;   // single producer at a time per source... several front threads may
                                        // push: the mutex keeps the ring whole
static pthread_mutex_t g_ev_mu = PTHREAD_MUTEX_INITIALIZER;

static void ev_push(int type, int a, int b, float x, float y) {
    pthread_mutex_lock(&g_ev_mu);
    unsigned next = (g_ev_head + 1) % EV_N;
    if (next != g_ev_tail) { g_ev[g_ev_head] = (ev){type, a, b, x, y}; g_ev_head = next; }
    pthread_mutex_unlock(&g_ev_mu);
}

void dmui_input_key(int key, int down)      { ev_push(EV_KEY, key, down, 0, 0); }
void dmui_input_pad(int key, int down)      { ev_push(EV_PAD, key, down, 0, 0); }
void dmui_input_mouse(float x, float y)     { ev_push(EV_MOUSE_POS, 0, 0, x, y); }
void dmui_input_mouse_btn(int btn, int down){ ev_push(EV_MOUSE_BTN, btn, down, 0, 0); }
void dmui_input_wheel(float x, float y)     { ev_push(EV_WHEEL, 0, 0, x, y); }

void dmui_set_font(const char *path) { snprintf(g_font, sizeof g_font, "%s", path ? path : ""); }

// ---- text entry (the game's swkbd request; dmui.h has the contract) ---------------------------
// The wait model is front_android.c's g_tx moved into the shared module: the game thread blocks
// on the condvar while the context thread draws the view and finishes the request. The editing
// logic is dm_text_keys.h (MHGU's keyboard in C). All g_tx fields are touched under g_tx_mu.
#include "dm_text_keys.h"
static _Atomic int g_tx_active;
static pthread_mutex_t g_tx_mu = PTHREAD_MUTEX_INITIALIZER;
static pthread_cond_t g_tx_cv = PTHREAD_COND_INITIALIZER;
static pthread_mutex_t g_tx_req_mu = PTHREAD_MUTEX_INITIALIZER;   // one request at a time (the old g_keyboard_mu)
static struct { dmk_t k; char title[256]; int done, ok; } g_tx;
static int g_tx_focus;   // context thread: focus the first grid key on the view's first frame
// printable text from the front's event threads (keyboard text events, paste), drained at frame start
static pthread_mutex_t g_tx_text_mu = PTHREAD_MUTEX_INITIALIZER;
static char g_tx_pending[2048];
static size_t g_tx_pending_n;

int dmui_text_active(void) { return atomic_load(&g_tx_active); }

void dmui_input_text(const char *utf8) {
    if (!utf8 || !*utf8) return;
    pthread_mutex_lock(&g_tx_text_mu);
    size_t len = strlen(utf8);
    if (g_tx_pending_n + len < sizeof g_tx_pending - 1) {
        memcpy(g_tx_pending + g_tx_pending_n, utf8, len);
        g_tx_pending_n += len; g_tx_pending[g_tx_pending_n] = 0;
    }
    pthread_mutex_unlock(&g_tx_text_mu);
}

static void tx_finish_locked(int ok) {   // the caller holds g_tx_mu
    g_tx.ok = ok; g_tx.done = 1;
    atomic_store(&g_tx_active, 0);   // the view closes and input returns to the game now; the game thread still reads the result under the lock
    pthread_cond_broadcast(&g_tx_cv);
}

int dmui_text_input(const char *title, const char *sub, const char *guide, const char *initial,
                    int max_chars, char *out, int out_cap) {
    if (!out || out_cap <= 0) return -1;
    if (pthread_mutex_trylock(&g_tx_req_mu)) return 0;   // one at a time: a concurrent request is a cancel
    pthread_mutex_lock(&g_tx_mu);
    const char *t = title && *title ? title : guide && *guide ? guide : sub && *sub ? sub : ((g_ctx ? g_zh : lang_wants_zh()) ? "输入文本" : "Enter text");
    snprintf(g_tx.title, sizeof g_tx.title, "%s", t);
    dmk_init(&g_tx.k, initial, max_chars, out_cap - 1);
    g_tx.done = g_tx.ok = 0;
    atomic_store(&g_tx_active, 1);
    atomic_store(&g_flush, 1);   // keys held from before the view must not leak in (the menu toggle's flush, same reason)
    pthread_mutex_unlock(&g_tx_mu);
    // the game is held by the front's UI-state machinery (Linux: the g_menu_held block follows
    // dmui_open() || dmui_text_active(); Android: hold_sync) — dmui never holds, or two owners
    // would release each other's hold (dm_menu_hold is a plain on/off)
    fprintf(stderr, "[dmui] text entry open: \"%s\" (at most %d characters)\n", g_tx.title, max_chars);
    pthread_mutex_lock(&g_tx_mu);
    while (!g_tx.done) pthread_cond_wait(&g_tx_cv, &g_tx_mu);
    int ok = g_tx.ok;
    if (ok) snprintf(out, (size_t)out_cap, "%s", g_tx.k.text);
    pthread_mutex_unlock(&g_tx_mu);
    fprintf(stderr, "[dmui] text entry %s\n", ok ? "accepted" : "cancelled");
    pthread_mutex_unlock(&g_tx_req_mu);
    return ok;
}

// ---- the item table (design D5): a small C table — id, words, control type, the setting it drives.
// Adding a row is a line here; the drawing loop switches on the control type, not on a row number. The
// counter's options reuse the FPSO_* encoding (dm_fps_opts.h); the words are the ImGui menu's own
// (overlay_layout.h's FPSO_*_NAMES are the app's), so this menu inherits none of the old menu's geometry.
// The Gamepad tab exists only where the front reports DMUI_CAP_GAMEPAD (Android's virtual gamepad).
enum { TAB_GAMEPAD, TAB_GAME, TAB_COUNTER, TAB_STYLE, TAB_SYSTEM, TAB_N };
enum { CT_CHECK,      // a whole-key on/off setting
       CT_BIT,        // one bit of fps_rows (a counter row's switch)
       CT_SLIDER,     // a stepped value row: arg = lo | (hi << 8) | (step << 16) — sharpness 0..100 by 25, opacity 20..80 by 5
       CT_ENUM,       // a value stepped with left/right (position, colour, outline, size)
       CT_OPMODE,     // handheld / docked: a live host toggle (dm_menu_opmode), persisted as `docked`
       CT_FACE,       // face buttons by position / by label (dm_menu_labels), persisted as `labels`
       CT_EDIT,       // the layout editor's entry: DMUI_ACT_EDIT_LAYOUT to the front (Android)
       CT_AUDIO,      // the audio output's entry: DMUI_ACT_AUDIO to the front (needs DMUI_CAP_AUDIO)
       CT_RESUME, CT_QUIT };   // actions
typedef struct {
    int tab, type;
    const char *zh, *en;                          // the row's label
    const char *key;                              // the settings key (NULL for the actions)
    int arg;                                      // CT_BIT: the FPSO bit; CT_ENUM: the value count; CT_SLIDER: lo|hi<<8|step<<16
    const char *const *val_zh, *const *val_en;    // CT_ENUM: the value names
    int cap;                                      // a DMUI_CAP_* the row needs (0: always)
} mi_t;
static const char *const POS_ZH[] = {"左上", "右上", "左下", "右下"},       *const POS_EN[] = {"Top left", "Top right", "Bottom left", "Bottom right"};
static const char *const COL_ZH[] = {"白色", "黄色", "绿色", "青色", "洋红"}, *const COL_EN[] = {"White", "Yellow", "Green", "Cyan", "Magenta"};
static const char *const OUT_ZH[] = {"黑底", "无", "细边", "中边", "粗边"},   *const OUT_EN[] = {"Box", "None", "Thin", "Medium", "Thick"};
static const char *const SZ_ZH[]  = {"小", "标准", "大", "特大"},            *const SZ_EN[]  = {"Small", "Normal", "Large", "Extra large"};
static const char *const CFM_ZH[] = {"跟随面键", "下", "右"},                *const CFM_EN[] = {"Follow face", "Bottom", "Right"};
static const char *const ZONE_ZH[] = {"圆形", "半屏"},                        *const ZONE_EN[] = {"Circles", "Half screen"};
static const char *const PIN_ZH[] = {"跟随游戏", "60", "40", "30"},           *const PIN_EN[] = {"Follow game", "60", "40", "30"};
static const char *const TURBO_ZH[] = {"跟随档案", "关", "开", "自动", "需要时"}, *const TURBO_EN[] = {"Follow profile", "Off", "On", "Auto", "When needed"};
#define SLIDER(lo, hi, step) ((lo) | ((hi) << 8) | ((step) << 16))
static const mi_t g_items[] = {
    {TAB_GAMEPAD, CT_CHECK,    "显示手柄",     "Show gamepad",        "overlay",     0,              NULL,    NULL,    0},
    {TAB_GAMEPAD, CT_SLIDER,   "手柄不透明度", "Gamepad opacity",     "opacity",     SLIDER(20, 80, 5), NULL,  NULL,    0},
    {TAB_GAMEPAD, CT_ENUM,     "摇杆触控区",   "Stick touch area",    "stick_zone",  2,              ZONE_ZH, ZONE_EN, 0},
    {TAB_GAMEPAD, CT_CHECK,    "振动",         "Rumble",              "rumble",      0,              NULL,    NULL,    0},
    {TAB_GAMEPAD, CT_EDIT,     "布局编辑器",   "Layout editor",       NULL,          0,              NULL,    NULL,    0},
    {TAB_GAMEPAD, CT_AUDIO,    "音频输出",     "Audio output",        NULL,          0,              NULL,    NULL,    DMUI_CAP_AUDIO},
    {TAB_GAME,    CT_CHECK,    "显示帧率",     "Show FPS",            "fps",         0,              NULL,    NULL,    0},
    {TAB_GAME,    CT_CHECK,    "超分辨率",     "Super resolution",    "sr",          0,              NULL,    NULL,    0},
    {TAB_GAME,    CT_SLIDER,   "锐度",         "Sharpness",           "sharpness",   SLIDER(0, 100, 25), NULL,   NULL,    0},
    {TAB_GAME,    CT_OPMODE,   "运行模式",     "Operation mode",      NULL,          0,              NULL,    NULL,    0},
    {TAB_GAME,    CT_ENUM,     "帧率档位",     "Frame rate",          "fps_pin",     4,              PIN_ZH,  PIN_EN,  DMUI_CAP_PERF},
    {TAB_GAME,    CT_ENUM,     "GPU 提频",     "GPU boost",           "gpu_turbo",   5,              TURBO_ZH, TURBO_EN, DMUI_CAP_PERF},
    {TAB_COUNTER, CT_BIT,      "FPS",          "FPS",                 "fps_rows",    FPSO_FPS,       NULL,    NULL,    0},
    {TAB_COUNTER, CT_BIT,      "SOC 温度",     "SoC temperature",     "fps_rows",    FPSO_SOC,       NULL,    NULL,    0},
    {TAB_COUNTER, CT_BIT,      "电池",         "Battery",             "fps_rows",    FPSO_BAT,       NULL,    NULL,    0},
    {TAB_COUNTER, CT_BIT,      "驱动信息",     "Driver",              "fps_rows",    FPSO_DRV,       NULL,    NULL,    0},
    {TAB_COUNTER, CT_BIT,      "帧时间图",     "Frame-time graph",    "fps_rows",    FPSO_GRAPH,     NULL,    NULL,    0},
    {TAB_STYLE,   CT_ENUM,     "位置",         "Position",            "fps_pos",     FPSO_POS_N,     POS_ZH,  POS_EN,  0},
    {TAB_STYLE,   CT_ENUM,     "颜色",         "Colour",              "fps_colour",  FPSO_COLOUR_N,  COL_ZH,  COL_EN,  0},
    {TAB_STYLE,   CT_ENUM,     "描边",         "Outline",             "fps_outline", FPSO_OUTLINE_N, OUT_ZH,  OUT_EN,  0},
    {TAB_STYLE,   CT_ENUM,     "大小",         "Size",                "fps_size",    FPSO_SIZE_N,    SZ_ZH,   SZ_EN,   0},
    {TAB_SYSTEM,  CT_FACE,     "面键",         "Face buttons",        NULL,          0,              NULL,    NULL,    0},
    {TAB_SYSTEM,  CT_ENUM,     "菜单确认",     "Menu confirm",        "menu_confirm", 3,             CFM_ZH,  CFM_EN,  0},
    {TAB_SYSTEM,  CT_RESUME,   "继续游戏",     "Resume",              NULL,          0,              NULL,    NULL,    0},
    {TAB_SYSTEM,  CT_QUIT,     "退出到启动器", "Quit to the launcher", NULL,         0,              NULL,    NULL,    0},
};
#define IT_N ((int)(sizeof g_items / sizeof *g_items))
static const char *const g_tab_zh[TAB_N] = {"手柄", "游戏", "计数", "样式", "系统"}, *const g_tab_en[TAB_N] = {"Gamepad", "Game", "Counter", "Style", "System"};
#define L(i) (g_zh ? g_items[i].zh : g_items[i].en)
#define LT(t) (g_zh ? g_tab_zh[t] : g_tab_en[t])

static int g_caps;   // the front's DMUI_CAP_* (dmui_set_caps at boot; 0: no virtual gamepad, no audio picker)
void dmui_set_caps(int caps) { g_caps = caps; }
static int tab_visible(int t) { return t != TAB_GAMEPAD || (g_caps & DMUI_CAP_GAMEPAD); }
static int tab_step(int t, int d) {   // the next visible tab in direction d (the shoulders skip what the platform lacks)
    for (int k = 0; k < TAB_N; k++) { t = (t + d + TAB_N) % TAB_N; if (tab_visible(t)) return t; }
    return t;
}

int dmui_open(void)    { return atomic_load(&g_open); }
void dmui_toggle(void) {
    if (atomic_load(&g_tx_active)) return;   // the text entry owns the window (and the game is held)
    atomic_store(&g_open, !atomic_load(&g_open));
    if (!atomic_load(&g_open)) atomic_store(&g_confirm_quit, 0);   // a closed menu forgets a pending quit confirmation
    // 每次开关边缘都标记一次输入冲刷：菜单关闭期间前端不转发键事件，某些按下的键
    // （比如手柄按住时被切走焦点）会永远收不到对应 keyup。冲刷在下一个会话的首帧
    // 消费掉，防止"再次打开后某个方向键持续按着"的幽灵连按。
    atomic_store(&g_flush, 1);
}
int dmui_wants_frame(void) { return atomic_load(&g_open) || atomic_load(&g_tx_active); }

int dmui_poll_action(void) { int a = atomic_exchange(&g_action, 0); return a; }

// ---- context + backend (the context thread only) -----------------------------------------------
static dmui_vk_info g_vk_want; static int g_vk_want_new;
void dmui_vk_ensure(const dmui_vk_info *info) { g_vk_want = *info; g_vk_want_new = 1; }   // copy by value: the caller may pass a stack-allocated info
void dmui_vk_invalidate(void) { if (g_vk_ready) { dmui_implvk_shutdown(); g_vk_ready = 0; } }

// The menu's look is MHGURecomp's settings menu, copied (github.com/morerokk/MHGURecomp, MIT):
// the base metrics and palette are runtime/overlay.cpp's forge_style() (Forge's own
// Graphics::setupStyle), the window's colours are runtime/settings_panel.cpp's Theme "blue"
// (its default) — a dark navy panel with a bright cyan edge, full-width rows that light up with
// an accent frame, tabs underlined in accent, and vector controller glyphs in the guides.
#define COL32(r, g, b, a) (((ImU32)(a) << 24) | ((ImU32)(r) << 16) | ((ImU32)(g) << 8) | (ImU32)(b))
static void menu_style(ImGuiStyle *s) {   // forge_style(), value for value
    s->WindowPadding = (ImVec2){12.0f, 12.0f};
    s->WindowRounding = 2.0f;
    s->WindowBorderSize = 1.0f;
    s->WindowMinSize = (ImVec2){20.0f, 20.0f};
    s->WindowTitleAlign = (ImVec2){0.5f, 0.5f};
    s->WindowMenuButtonPosition = ImGuiDir_None;
    s->ChildRounding = 0.0f;
    s->ChildBorderSize = 1.0f;
    s->PopupRounding = 0.0f;
    s->PopupBorderSize = 1.0f;
    s->FramePadding = (ImVec2){6.0f, 6.0f};
    s->FrameRounding = 1.0f;
    s->FrameBorderSize = 0.0f;
    s->ItemSpacing = (ImVec2){12.0f, 6.0f};
    s->ItemInnerSpacing = (ImVec2){6.0f, 3.0f};
    s->CellPadding = (ImVec2){12.0f, 6.0f};
    s->IndentSpacing = 20.0f;
    s->ColumnsMinSpacing = 6.0f;
    s->ScrollbarSize = 12.0f;
    s->ScrollbarRounding = 0.0f;
    s->GrabMinSize = 12.0f;
    s->GrabRounding = 1.0f;
    s->TabRounding = 0.0f;
    s->TabBorderSize = 0.0f;
    s->TabCloseButtonMinWidthUnselected = 0.0f;
    s->ColorButtonPosition = ImGuiDir_Right;
    s->ButtonTextAlign = (ImVec2){0.5f, 0.5f};
    s->SelectableTextAlign = (ImVec2){0.0f, 0.0f};
    const ImVec4 bg = {0.078f, 0.086f, 0.102f, 1.0f}, dark = {0.047f, 0.055f, 0.071f, 1.0f},
                 frame = {0.118f, 0.133f, 0.149f, 1.0f}, line = {0.157f, 0.169f, 0.192f, 1.0f},
                 hover = {0.196f, 0.176f, 0.545f, 1.0f}, active = {0.235f, 0.216f, 0.596f, 1.0f},
                 accent = {0.498f, 0.514f, 1.0f, 1.0f}, bar = {0.098f, 0.106f, 0.122f, 1.0f},
                 dim = {0.196f, 0.176f, 0.545f, 0.502f}, sep = {0.157f, 0.184f, 0.251f, 1.0f};
    ImVec4 *c = s->Colors;
    c[ImGuiCol_Text] = (ImVec4){1.0f, 1.0f, 1.0f, 1.0f};
    c[ImGuiCol_TextDisabled] = (ImVec4){0.275f, 0.318f, 0.451f, 1.0f};
    c[ImGuiCol_WindowBg] = c[ImGuiCol_ChildBg] = c[ImGuiCol_PopupBg] = c[ImGuiCol_BorderShadow] = bg;
    c[ImGuiCol_Border] = line;
    c[ImGuiCol_FrameBg] = frame;
    c[ImGuiCol_FrameBgHovered] = line;
    c[ImGuiCol_FrameBgActive] = active;
    c[ImGuiCol_TitleBg] = c[ImGuiCol_TitleBgActive] = dark;
    c[ImGuiCol_TitleBgCollapsed] = bg;
    c[ImGuiCol_MenuBarBg] = bar;
    c[ImGuiCol_ScrollbarBg] = dark;
    c[ImGuiCol_ScrollbarGrab] = c[ImGuiCol_ScrollbarGrabActive] = frame;
    c[ImGuiCol_ScrollbarGrabHovered] = line;
    c[ImGuiCol_CheckMark] = c[ImGuiCol_SliderGrab] = accent;
    c[ImGuiCol_SliderGrabActive] = (ImVec4){0.537f, 0.553f, 1.0f, 1.0f};
    c[ImGuiCol_Button] = (ImVec4){0.257f, 0.267f, 0.554f, 1.0f};
    c[ImGuiCol_ButtonHovered] = c[ImGuiCol_HeaderHovered] = c[ImGuiCol_ResizeGripHovered] = hover;
    c[ImGuiCol_ButtonActive] = c[ImGuiCol_HeaderActive] = c[ImGuiCol_ResizeGripActive] = active;
    c[ImGuiCol_Header] = c[ImGuiCol_ResizeGrip] = frame;
    c[ImGuiCol_Separator] = c[ImGuiCol_SeparatorHovered] = c[ImGuiCol_SeparatorActive] = sep;
    c[ImGuiCol_Tab] = c[ImGuiCol_TabDimmed] = dark;
    c[ImGuiCol_TabHovered] = frame;
    c[ImGuiCol_TabSelected] = bar;
    c[ImGuiCol_TabDimmedSelected] = bg;
    c[ImGuiCol_PlotLines] = (ImVec4){0.522f, 0.600f, 0.702f, 1.0f};
    c[ImGuiCol_PlotLinesHovered] = (ImVec4){0.039f, 0.980f, 0.980f, 1.0f};
    c[ImGuiCol_PlotHistogram] = (ImVec4){1.0f, 0.290f, 0.596f, 1.0f};
    c[ImGuiCol_PlotHistogramHovered] = (ImVec4){0.996f, 0.475f, 0.698f, 1.0f};
    c[ImGuiCol_TableHeaderBg] = c[ImGuiCol_TableBorderStrong] = dark;
    c[ImGuiCol_TableBorderLight] = (ImVec4){0.0f, 0.0f, 0.0f, 1.0f};
    c[ImGuiCol_TableRowBg] = frame;
    c[ImGuiCol_TableRowBgAlt] = bar;
    c[ImGuiCol_TextSelectedBg] = active;
    c[ImGuiCol_DragDropTarget] = c[ImGuiCol_NavCursor] = c[ImGuiCol_NavWindowingHighlight] = accent;
    c[ImGuiCol_NavWindowingDimBg] = c[ImGuiCol_ModalWindowDimBg] = dim;
}

// settings_panel.cpp's Theme, its "blue" (THEME_BLUE, the default): every IM_COL32 copied.
typedef struct {
    ImU32 panel, edge, row, row_hover, row_focus, tab, tab_active, accent, accent_bright,
          text, text_dim, text_off, warn, divider, popup;
    float rounding;
} theme_t;
static const theme_t THEME = {
    COL32(6, 10, 17, 250),     COL32(110, 217, 255, 255), COL32(23, 33, 48, 255),
    COL32(38, 71, 99, 255),    COL32(41, 82, 117, 255),   COL32(15, 23, 36, 255),
    COL32(46, 102, 143, 255),  COL32(111, 216, 255, 255), COL32(111, 216, 255, 255),
    COL32(244, 247, 252, 255), COL32(178, 192, 208, 255), COL32(132, 145, 160, 255),
    COL32(255, 184, 145, 255), COL32(52, 72, 94, 255),    COL32(13, 20, 31, 255),
    3.0f,
};

// settings_icons.h's vector controller glyphs, ported to cimgui: independent of fonts, textures
// and platform assets. The face-button and shoulder names follow the Face buttons row
// (dm_menu_labels): by label the Xbox names (A is the bottom button), by position the Switch
// names (A is the right one).
enum { IC_CONFIRM, IC_BACK, IC_LEFT, IC_RIGHT, IC_DPAD };
static void icon_draw(ImDrawList *d, ImVec2 p, float size, int action, int physical) {
    const ImU32 ink = COL32(242, 246, 255, 255), edge = COL32(160, 184, 211, 255);
    int lab = dm_menu_labels();
    ImVec2 c = {p.x + size * .5f, p.y + size * .5f};
    if (action == IC_DPAD) {
        ImDrawList_AddRectFilled(d, (ImVec2){c.x - size * .38f, c.y - size * .12f}, (ImVec2){c.x + size * .38f, c.y + size * .12f}, ink, 1.0f, 0);
        ImDrawList_AddRectFilled(d, (ImVec2){c.x - size * .12f, c.y - size * .38f}, (ImVec2){c.x + size * .12f, c.y + size * .38f}, ink, 1.0f, 0);
        return;
    }
    if (action == IC_LEFT || action == IC_RIGHT) {
        const char *name = action == IC_LEFT ? (lab ? "LB" : "L") : (lab ? "RB" : "R");
        ImDrawList_AddRect(d, p, (ImVec2){p.x + size * 1.5f, p.y + size}, edge, size * .2f, 1.5f, 0);
        ImVec2 t = igCalcTextSize(name, NULL, false, 0.0f);
        ImDrawList_AddText_Vec2(d, (ImVec2){p.x + (size * 1.5f - t.x) * .5f, c.y - t.y * .5f}, ink, name, NULL);
        return;
    }
    ImDrawList_AddCircleFilled(d, c, size * .47f, COL32(23, 34, 48, 255), 0);
    ImDrawList_AddCircle(d, c, size * .47f, edge, 0, 1.5f);
    const char *const names_x[] = {"A", "B", "X", "Y"}, *const names_s[] = {"B", "A", "Y", "X"};
    const char *name = (lab ? names_x : names_s)[physical & 3];
    ImVec2 t = igCalcTextSize(name, NULL, false, 0.0f);
    ImDrawList_AddText_Vec2(d, (ImVec2){c.x - t.x * .5f, c.y - t.y * .5f}, ink, name, NULL);
}

// One settings row, settings_panel.cpp's draw_rows(): a full-width button in the theme's row
// colours (the interaction and the nav focus), everything visible drawn over it — the focused
// row filled row_focus and framed in accent, the label at the left, the value at the right with
// a down arrow before it when the row cycles choices. The keyboard view's grid cells are the
// same row at a cell's width and height. Returns the button's click/confirm.
static int menu_row(int idx, float rw, float h, const char *label, const char *value, int arrow, ImU32 label_ink) {
    float fw = igGetFontSize();
    char id[24]; snprintf(id, sizeof id, "##r%d", idx);
    igPushStyleColor_U32(ImGuiCol_Button, THEME.row);
    igPushStyleColor_U32(ImGuiCol_ButtonHovered, THEME.row_hover);
    igPushStyleColor_U32(ImGuiCol_ButtonActive, THEME.row_focus);
    igPushStyleVar_Float(ImGuiStyleVar_FrameRounding, THEME.rounding);
    int clicked = igButton(id, (ImVec2){rw, h});
    igPopStyleVar(1);
    igPopStyleColor(3);
    ImVec2 rmin = igGetItemRectMin(), rmax = igGetItemRectMax();
    ImDrawList *dl = igGetWindowDrawList();
    if (igIsItemFocused()) {
        ImDrawList_AddRectFilled(dl, rmin, rmax, THEME.row_focus, THEME.rounding, 0);
        ImDrawList_AddRect(dl, rmin, rmax, THEME.accent, THEME.rounding, 2.0f, 0);
    }
    float ty = rmin.y + (h - fw) * .5f;
    ImDrawList_AddText_Vec2(dl, (ImVec2){rmin.x + fw * .5f, ty}, label_ink, label, NULL);
    float arrow_w = 0.0f;
    if (arrow) {
        arrow_w = fw * 1.1f;
        igRenderArrow(dl, (ImVec2){rmax.x - fw * .5f - fw * .7f, ty}, THEME.text, ImGuiDir_Down, .7f);
    }
    if (value && *value) {
        ImVec2 vs = igCalcTextSize(value, NULL, false, 0.0f);
        ImDrawList_AddText_Vec2(dl, (ImVec2){rmax.x - fw * .5f - arrow_w - vs.x, ty}, THEME.text, value, NULL);
    }
    return clicked;
}

static void ctx_ensure(void) {
    if (g_ctx) return;
    g_ctx = 1;   // set before creating anything below to prevent concurrent re-entry creating two contexts
    igCreateContext(NULL);
    ImGuiIO *io = igGetIO_Nil();
    io->ConfigFlags |= ImGuiConfigFlags_NavEnableKeyboard | ImGuiConfigFlags_NavEnableGamepad;
    // the front ends feed gamepad events (dmui_input_pad): without this imgui clears every
    // Gamepad* key each frame (imgui.cpp's "Clear gamepad data if disabled") and the d-pad is dead
    io->BackendFlags |= ImGuiBackendFlags_HasGamepad;
    if (g_caps & DMUI_CAP_GAMEPAD) {   // a touch screen (Android): widgets get touch-friendly reactive boxes
        io->ConfigFlags |= ImGuiConfigFlags_IsTouchScreen;
        igGetStyle()->TouchExtraPadding = (ImVec2){4.0f, 4.0f};   // fingers are not mice (imgui's warning stands: don't grow it much)
    }
    io->IniFilename = NULL;   // no imgui.ini beside the game
    igStyleColorsDark(NULL);
    menu_style(igGetStyle());   // MHGURecomp's blue theme over the dark base
    const char *file = NULL;
    if (g_font[0]) {
        file = g_font;
    } else {
        // The font chain: the pack's font/ui.ttf (none today), then the game system font's CJK
        // TTF — env.txt's DM_SHARED_FONT (main.c applies env.txt at start) or the pack-carried
        // standard.ttf under DM_FONT_DIR. shared_cjk.ttf is the Latin base with the CJK glyphs
        // merged in, so the menu's Chinese renders with it; without any, the built-in Latin
        // keeps the menu English.
        char ui[700], std[700];
        const char *cand[3]; int n = 0;
        const char *root = getenv("DM_ROOT");
        if (root && *root) { snprintf(ui, sizeof ui, "%s/font/ui.ttf", root); cand[n++] = ui; }
        const char *shared = getenv("DM_SHARED_FONT");
        if (shared && *shared) cand[n++] = shared;
        const char *font_dir = getenv("DM_FONT_DIR");
        if (font_dir && *font_dir) { snprintf(std, sizeof std, "%s/standard.ttf", font_dir); cand[n++] = std; }
        for (int i = 0; i < n && !file; i++) {
            FILE *f = fopen(cand[i], "rb");
            if (f) { fclose(f); file = cand[i]; }   // all candidates outlive the load below
        }
    }
    ImFont *f = NULL;
    if (file && *file) {
        // Missing font files must allow the built-in English fallback.
        ImFontConfig *cfg = ImFontConfig_ImFontConfig();
        cfg->Flags |= ImFontFlags_NoLoadError;
        f = ImFontAtlas_AddFontFromFileTTF(io->Fonts, file, 22.0f, cfg, NULL);
        ImFontConfig_destroy(cfg);
    }
    // The menu's language follows the pack's DM_LANG (the game system language, hle_oe.c; zh* →
    // Chinese, anything else or unset → English, its en-US default), limited to Chinese and
    // English for now. The CJK font loads regardless of the language: an English menu can still
    // show Chinese content (the text entry's title comes from the game). Without a CJK-capable
    // font Chinese words cannot render, so the menu keeps English even for a zh pack.
    const char *lang = getenv("DM_LANG");
    int want_zh = lang_wants_zh();
    g_zh = want_zh && f != NULL;
    fprintf(stderr, "[dmui] font: %s -> %s; language: %s (DM_LANG=%s)\n", (file && *file) ? file : "none",
            f ? "loaded" : "fallback (default Latin)",
            g_zh ? "Chinese" : "English", lang && *lang ? lang : "unset");
    if (want_zh && !f) fprintf(stderr, "[dmui] DM_LANG=%s but no CJK font loaded: the menu keeps English\n", lang);
}

static void vk_ensure_frame(void) {
    if (!g_vk_want_new) return;
    g_vk_want_new = 0;
    const dmui_vk_info *w = &g_vk_want;
    int format = w->use_dynamic_rendering ? w->color_format : (int)(intptr_t)w->render_pass;
    if (g_vk_ready && format == g_vk_format && g_vk_dynamic == w->use_dynamic_rendering) return;
    if (g_vk_ready) dmui_implvk_shutdown();   // the swapchain's format changed under us: re-form the pipeline
    dmui_implvk_info ci = {};
    ci.instance = w->instance; ci.physical_device = w->physical_device; ci.device = w->device;
    ci.queue = w->queue; ci.queue_family = w->queue_family; ci.pipeline_cache = w->pipeline_cache;
    ci.gipa = w->gipa; ci.api_version = w->api_version; ci.image_count = w->image_count;
    ci.use_dynamic_rendering = w->use_dynamic_rendering; ci.color_format = w->color_format;
    ci.render_pass = w->render_pass;
    ci.submit_lock = w->submit_lock; ci.submit_unlock = w->submit_unlock;
    // the font: the atlas loaded it at ctx_ensure — the backend reads the atlas, not the file
    g_vk_ready = dmui_implvk_init(&ci) ? 1 : 0;
    g_vk_format = format; g_vk_dynamic = w->use_dynamic_rendering;
    fprintf(stderr, "[dmui] backend init: dynamic %d, format %d, image count %u -> %s\n", g_vk_dynamic, g_vk_format, ci.image_count, g_vk_ready ? "ready" : "FAILED");
    if (!g_vk_ready) fprintf(stderr, "[RED] [dmui] the Vulkan backend did not start (the menu stays dark)\n");
    g_vk_init_tried = 1;
}

// ---- the frame ----------------------------------------------------------------------------------
static float g_scale;   // the UI's scale for the window's height (MHGURecomp's frame_setup)
void dmui_frame(void *cmd, float w, float h) {
    ctx_ensure();
    vk_ensure_frame();
    if (!g_vk_ready) { atomic_store(&g_frame_wanted, 0); return; }
    static int said; if (!said++) fprintf(stderr, "[dmui] first frame %.0fx%.0f (the menu draws)\n", w, h);
    // Android only (the front reports DMUI_CAP_GAMEPAD): scale the UI with the window's height —
    // a phone's high-density screen otherwise gets a panel too small to touch (MHGURecomp's
    // frame_setup). Linux keeps the base size: its window is mouse-driven. imgui 1.92 bakes the
    // glyphs at the scaled size on demand, so the atlas stays crisp; every row's height and the
    // panel's width follow igGetFontSize(), which is already scaled.
    float scale = 1.0f;
    if (g_caps & DMUI_CAP_GAMEPAD) { scale = h / 600.0f; if (scale < 1.0f) scale = 1.0f; }
    if (scale != g_scale) { igGetStyle()->FontScaleDpi = scale; g_scale = scale; }
    uint64_t now = now_ns();
    float dt = g_last_ns ? (float)((double)(now - g_last_ns) / 1e9) : 1.0f / 60.0f;
    g_last_ns = now;
    dmui_implvk_new_frame(w, h, dt);
    ImGuiIO *io = igGetIO_Nil();
    // 事件清空：重开会话时把 IO 里残留的按键/鼠标状态清掉。菜单关闭期间前端不转发
    // 键事件，按住不放的键可能永远收不到 keyup，若不冲刷会在重新打开后表现为幽灵连按。
    if (atomic_exchange(&g_flush, 0)) {
        ImGuiIO_ClearInputKeys(io);
        ImGuiIO_ClearInputMouse(io);
        fprintf(stderr, "[dmui] input state cleared (stale keys flushed)\n");
    }

    int esc = 0, back = 0, tab_prev = 0, tab_next = 0;
    int tx_accept = 0, tx_bspace = 0, tx_del = 0, tx_selall = 0;
    int text = atomic_load(&g_tx_active);   // the text entry owns the window this frame
    static int was_text; if (text && !was_text) g_tx_focus = 1; was_text = text;
    for (;;) {   // drain the queue: the context thread is the only one touching the io
        pthread_mutex_lock(&g_ev_mu);
        if (g_ev_tail == g_ev_head) { pthread_mutex_unlock(&g_ev_mu); break; }
        ev e = g_ev[g_ev_tail]; g_ev_tail = (g_ev_tail + 1) % EV_N;
        pthread_mutex_unlock(&g_ev_mu);
        switch (e.type) {
        case EV_KEY:
            if (e.a == DMUI_KEY_BACK) { if (e.b) back = 1; break; }
            if (e.a == DMUI_KEY_TAB_PREV) { if (e.b) tab_prev = 1; break; }
            if (e.a == DMUI_KEY_TAB_NEXT) { if (e.b) tab_next = 1; break; }
            if (e.a == DMUI_KEY_BSPACE) { if (e.b) tx_bspace = 1; break; }
            if (e.a == DMUI_KEY_DELETE) { if (e.b) tx_del = 1; break; }
            if (e.a == DMUI_KEY_SELECT_ALL) { if (e.b) tx_selall = 1; break; }
            if (e.a == DMUI_KEY_OK && text) { if (e.b) tx_accept = 1; break; }   // Enter accepts in the keyboard view (MHGU); the pad's A still activates the focused key
            if (e.a >= DMUI_KEY_UP && e.a <= DMUI_KEY_OK)
                ImGuiIO_AddKeyEvent(io,
                    e.a == DMUI_KEY_UP ? ImGuiKey_UpArrow : e.a == DMUI_KEY_DOWN ? ImGuiKey_DownArrow
                  : e.a == DMUI_KEY_LEFT ? ImGuiKey_LeftArrow : e.a == DMUI_KEY_RIGHT ? ImGuiKey_RightArrow
                  : ImGuiKey_Enter, e.b != 0);
            break;
        case EV_PAD:
            if (e.a == DMUI_KEY_BACK) { if (e.b) back = 1; break; }   // 手柄 B 键与键盘 Esc/K 同语义：回到上一级/关闭
            if (e.a == DMUI_KEY_TAB_PREV) { if (e.b) tab_prev = 1; break; }
            if (e.a == DMUI_KEY_TAB_NEXT) { if (e.b) tab_next = 1; break; }
            if (e.a == DMUI_KEY_BSPACE) { if (e.b) tx_bspace = 1; break; }
            if (e.a == DMUI_KEY_DELETE) { if (e.b) tx_del = 1; break; }
            if (e.a == DMUI_KEY_SELECT_ALL) { if (e.b) tx_selall = 1; break; }
            if (e.a >= DMUI_KEY_UP && e.a <= DMUI_KEY_OK)
                ImGuiIO_AddKeyEvent(io,
                    e.a == DMUI_KEY_UP ? ImGuiKey_GamepadDpadUp : e.a == DMUI_KEY_DOWN ? ImGuiKey_GamepadDpadDown
                  : e.a == DMUI_KEY_LEFT ? ImGuiKey_GamepadDpadLeft : e.a == DMUI_KEY_RIGHT ? ImGuiKey_GamepadDpadRight
                  : ImGuiKey_GamepadFaceDown, e.b != 0);
            break;
        case EV_MOUSE_POS: ImGuiIO_AddMousePosEvent(io, e.x, e.y); break;
        case EV_MOUSE_BTN: ImGuiIO_AddMouseButtonEvent(io, e.a, e.b != 0); break;
        case EV_WHEEL: ImGuiIO_AddMouseWheelEvent(io, e.x, e.y); break;
        }
    }
    if (!text) {   // the shoulders switch tabs in the menu; in the keyboard view they move the caret (below)
        if (!atomic_load(&g_confirm_quit)) {   // the quit confirmation is modal: no tab switching under it
            if (tab_prev) { g_tab = tab_step(g_tab, -1); g_tab_flip = 1; }
            if (tab_next) { g_tab = tab_step(g_tab, 1); g_tab_flip = 1; }
        }
        if (!tab_visible(g_tab)) g_tab = tab_step(TAB_GAMEPAD, 1);   // a tab the platform lacks never stays open
        pthread_mutex_lock(&g_tx_text_mu); g_tx_pending_n = 0; g_tx_pending[0] = 0; pthread_mutex_unlock(&g_tx_text_mu);   // text typed while no view was open is stale
    }

    igNewFrame();   // start the ImGui frame after all input events are queued

    // the dim, then the panel: the dim's window takes clicks outside the panel (it closes the menu)
    ImGuiWindowFlags dimf = ImGuiWindowFlags_NoDecoration | ImGuiWindowFlags_NoMove | ImGuiWindowFlags_NoSavedSettings |
                            ImGuiWindowFlags_NoNav | ImGuiWindowFlags_NoBringToFrontOnFocus | ImGuiWindowFlags_NoBackground;
    igSetNextWindowPos((ImVec2){0, 0}, ImGuiCond_Always, (ImVec2){0, 0});
    igSetNextWindowSize((ImVec2){w, h}, ImGuiCond_Always);
    igBegin("##dim", NULL, dimf);
    ImDrawList_AddRectFilled(igGetWindowDrawList(), (ImVec2){0, 0}, (ImVec2){w, h}, ((ImU32)170u << 24), 0.0f, 0);
    int outside = 0;   // a click outside the panel: closes the menu, cancels the text entry or the quit confirmation
    if (igIsWindowHovered(ImGuiHoveredFlags_None) && igIsMouseClicked_Bool(ImGuiMouseButton_Left, false)) {
        if (text) outside = 1;
        else if (atomic_load(&g_confirm_quit)) atomic_store(&g_confirm_quit, 0);
        else atomic_store(&g_open, 0);
    }
    igEnd();

    // The panel: centred in the window (the pivot centres the auto-sized window whatever its
    // content's height), as wide as 56 font heights (at most the window less the margins).
    float fw = igGetFontSize();
    float margin = w * 0.025f < 16.0f ? w * 0.025f : 16.0f;
    float pw = w - 2 * margin;
    if (pw > fw * 56.0f) pw = fw * 56.0f;
    igSetNextWindowPos((ImVec2){w / 2, h / 2}, ImGuiCond_Always, (ImVec2){0.5f, 0.5f});
    igSetNextWindowSizeConstraints((ImVec2){pw, 0.0f}, (ImVec2){pw, h - 2 * margin}, NULL, NULL);
    ImGuiWindowFlags pf = ImGuiWindowFlags_NoTitleBar | ImGuiWindowFlags_NoResize | ImGuiWindowFlags_NoMove |
                          ImGuiWindowFlags_NoCollapse | ImGuiWindowFlags_NoSavedSettings | ImGuiWindowFlags_AlwaysAutoResize;
    igPushStyleColor_U32(ImGuiCol_WindowBg, THEME.panel);
    igPushStyleColor_U32(ImGuiCol_Text, THEME.text);
    igPushStyleColor_U32(ImGuiCol_Border, THEME.edge);   // the bright cyan edge: blue theme's signature
    igPushStyleColor_U32(ImGuiCol_NavCursor, 0);         // the focused row draws its own accent frame
    igBegin("##menu", NULL, pf);
    ImDrawList *dl = igGetWindowDrawList();
    ImVec2 wp = igGetWindowPos(), wsz = igGetWindowSize();
    float spacing = igGetStyle()->ItemSpacing.y;
    float rw = igGetContentRegionAvail().x;

    if (text) {
        // The keyboard view (MHGU's View::Keyboard): the title replaces the tab strip, then the
        // text with the `|` caret, the 42-char grid and the action rows. g_tx is mutated only
        // here (the game thread waits on the condvar), so the lock is just for its final read.
        pthread_mutex_lock(&g_tx_mu);
        pthread_mutex_lock(&g_tx_text_mu);
        if (g_tx_pending_n) { dmk_insert(&g_tx.k, g_tx_pending); g_tx_pending_n = 0; g_tx_pending[0] = 0; }
        pthread_mutex_unlock(&g_tx_text_mu);
        if (tx_bspace) dmk_erase(&g_tx.k);
        if (tx_del) dmk_delete(&g_tx.k);
        if (tx_selall) g_tx.k.select_all = 1;
        if (tab_prev) dmk_cursor_move(&g_tx.k, -1);
        if (tab_next) dmk_cursor_move(&g_tx.k, 1);
        if (tx_accept) tx_finish_locked(1);
        if (back || outside) tx_finish_locked(0);
        igTextWrapped("%s", g_tx.title);
        char disp[1100];
        int cn = g_tx.k.cursor;
        memcpy(disp, g_tx.k.text, (size_t)cn); disp[cn] = '|'; strcpy(disp + cn + 1, g_tx.k.text + cn);
        igTextWrapped("%s", disp);
        if (g_tx_focus) { igSetKeyboardFocusHere(0); g_tx_focus = 0; }
        float gap = igGetStyle()->ItemSpacing.x;
        float cell = (rw - (DMK_GRID_COLS - 1) * gap) / DMK_GRID_COLS;
        for (int i = 0; i < DMK_N_CHARS; i++) {   // the grid: nav moves in it, A clicks, touch taps
            if (i % DMK_GRID_COLS) igSameLine(0.0f, gap);
            char lbl[2] = { dmk_grid_char(&g_tx.k, i), 0 };
            if (menu_row(i, cell, fw * 2.0f, lbl, NULL, 0, THEME.text)) { char s[2] = { lbl[0], 0 }; dmk_insert(&g_tx.k, s); }
        }
        static const struct { const char *zh, *en; } g_tx_acts[] = {
            {"删除", "Delete"}, {"清空", "Clear"}, {"空格", "Space"}, {"大小写", "Case"}, {"确认", "Accept"}, {"取消", "Cancel"},
        };
        for (int a = 0; a < 6; a++) {
            if (!menu_row(1000 + a, rw, fw * 2.0f, g_zh ? g_tx_acts[a].zh : g_tx_acts[a].en, NULL, 0, THEME.text)) continue;
            switch (a) {
            case 0: dmk_erase(&g_tx.k); break;
            case 1: dmk_clear(&g_tx.k); break;
            case 2: dmk_insert(&g_tx.k, " "); break;
            case 3: dmk_case(&g_tx.k); break;
            case 4: tx_finish_locked(1); break;
            case 5: tx_finish_locked(0); break;
            }
        }
        pthread_mutex_unlock(&g_tx_mu);
    } else {
    if (atomic_load(&g_confirm_quit)) {
        // The Quit row's confirmation (MHGU's View::Exit): the question replaces the tab strip,
        // Cancel is the default focus, Back or a click outside cancels.
        igTextWrapped("%s", g_zh ? "退出到启动器？" : "Quit to the launcher?");
        if (g_tab_flip) { igSetKeyboardFocusHere(0); g_tab_flip = 0; }
        if (menu_row(2000, rw, fw * 2.1f, g_zh ? "取消" : "Cancel", NULL, 0, THEME.text)) atomic_store(&g_confirm_quit, 0);
        if (menu_row(2001, rw, fw * 2.1f, g_zh ? "确认退出" : "Quit", NULL, 0, THEME.warn)) { atomic_store(&g_confirm_quit, 0); atomic_store(&g_action, DMUI_ACT_QUIT); }
    } else {
    // The tab strip, settings_panel()'s header: an opaque band over whatever scrolled beneath,
    // one button per tab (the shoulders switch too), the open tab underlined in accent, the
    // shoulder glyphs in the gutters.
    float avail = rw;
    float gutter = fw * 2.1f;
    int nt = 0; for (int t = 0; t < TAB_N; t++) nt += tab_visible(t);   // the visible tabs share the strip
    float tabw = (avail - gutter * 2 - igGetStyle()->ItemSpacing.x * (nt - 1)) / nt;
    float tabh = fw * 2.7f;
    ImVec2 tabs_start = igGetCursorScreenPos();
    ImDrawList_AddRectFilled(dl, (ImVec2){wp.x + 1, wp.y + 1}, (ImVec2){wp.x + wsz.x - 1, tabs_start.y + tabh + spacing},
                             THEME.panel | 0xFF000000u, 1.0f, ImDrawFlags_RoundCornersTop);
    icon_draw(dl, (ImVec2){tabs_start.x, tabs_start.y + (tabh - fw) * .5f}, fw, IC_LEFT, 0);
    icon_draw(dl, (ImVec2){tabs_start.x + avail - fw * 1.5f, tabs_start.y + (tabh - fw) * .5f}, fw, IC_RIGHT, 0);
    igSetCursorScreenPos((ImVec2){tabs_start.x + gutter, tabs_start.y});
    int drawn = 0;   // (the SameLine decision counts the DRAWN tabs: a platform-skipped tab must not offset the first one — Linux's L glyph was overlapped)
    for (int t = 0; t < TAB_N; t++) {
        if (!tab_visible(t)) continue;
        if (drawn++) igSameLine(0.0f, igGetStyle()->ItemSpacing.x);
        char id[24]; snprintf(id, sizeof id, "##t%d", t);
        igPushStyleColor_U32(ImGuiCol_Button, t == g_tab ? THEME.tab_active : THEME.tab);
        igPushStyleColor_U32(ImGuiCol_ButtonHovered, THEME.row_hover);
        igPushStyleVar_Float(ImGuiStyleVar_FrameRounding, THEME.rounding);
        igPushItemFlag(ImGuiItemFlags_NoNav, true);   // the d-pad stays in the rows; L1/R1 switch tabs
        int clk = igButton(id, (ImVec2){tabw, tabh});
        igPopItemFlag();
        igPopStyleVar(1);
        igPopStyleColor(2);
        ImVec2 p = igGetItemRectMin();
        if (clk && t != g_tab) { g_tab = t; g_tab_flip = 1; }
        ImDrawList_AddText_Vec2(dl, (ImVec2){p.x + fw * .25f, p.y + (tabh - fw) * .5f}, THEME.text, LT(t), NULL);
        if (t == g_tab)
            ImDrawList_AddRectFilled(dl, (ImVec2){p.x, p.y + tabh - 3}, (ImVec2){p.x + tabw, p.y + tabh}, THEME.accent, 0.0f, 0);
    }
    igSetCursorScreenPos((ImVec2){tabs_start.x, tabs_start.y + tabh + spacing});
    if (g_tab_flip) { igSetKeyboardFocusHere(0); g_tab_flip = 0; }

    int left = igIsKeyPressed_Bool(ImGuiKey_LeftArrow, true) || igIsKeyPressed_Bool(ImGuiKey_GamepadDpadLeft, true);
    int right = igIsKeyPressed_Bool(ImGuiKey_RightArrow, true) || igIsKeyPressed_Bool(ImGuiKey_GamepadDpadRight, true);
    for (int i = 0; i < IT_N; i++) {
        const mi_t *it = &g_items[i];
        if (it->tab != g_tab || (it->cap && !(g_caps & it->cap))) continue;   // the platform lacks what the row drives: no dead rows
        char val[96]; const char *value = NULL; int arrow = 0; ImU32 ink = THEME.text;
        switch (it->type) {
        case CT_CHECK: {
            int v = dm_menu_setting_get(it->key, 0);
            value = v ? (g_zh ? "开" : "On") : (g_zh ? "关" : "Off");
            int clicked = menu_row(i, rw, fw * 2.1f, L(i), value, 0, ink);
            if (clicked || ((left || right) && igIsItemFocused())) dm_menu_setting_set(it->key, !v);
            // a tick does not prove SGSR is drawing (the backend also weighs picture size, path and
            // image conditions, and DM_VK_SR overrides the menu): say so when this run is overridden
            if (!strcmp(it->key, "sr") && getenv("DM_VK_SR"))
                igTextDisabled(g_zh ? "本次运行被 DM_VK_SR 覆盖" : "Overridden by DM_VK_SR this run");
            break;
        }
        case CT_BIT: {   // one row of the counter: a bit of fps_rows. The master switch (Show FPS) is separate,
            int rows = dm_menu_setting_get(it->key, FPSO_ROWS_DEFAULT);   // so turning it off keeps these sub-options
            int on = (rows & it->arg) != 0;
            value = on ? (g_zh ? "开" : "On") : (g_zh ? "关" : "Off");
            int clicked = menu_row(i, rw, fw * 2.1f, L(i), value, 0, ink);
            if (clicked || ((left || right) && igIsItemFocused()))
                dm_menu_setting_set(it->key, on ? (rows & ~it->arg) : (rows | it->arg));
            break;
        }
        case CT_SLIDER: {
            int lo = it->arg & 255, hi = it->arg >> 8 & 255, step = it->arg >> 16 & 255;
            int v = dm_menu_setting_get(it->key, lo);
            v = (v + step / 2) / step * step;   // show the value the backend uses (a whole step), even after a hand edit
            snprintf(val, sizeof val, "%d%%", v);
            value = val;
            int clicked = menu_row(i, rw, fw * 2.1f, L(i), value, 0, ink);
            int focused = igIsItemFocused();
            if (clicked) dm_menu_setting_set(it->key, v >= hi ? lo : v + step);   // steps forward, wraps past hi
            else if (focused && left)  dm_menu_setting_set(it->key, v >= lo + step ? v - step : lo);
            else if (focused && right) dm_menu_setting_set(it->key, v <= hi - step ? v + step : hi);
            // Sharpness works on the SR-processed picture, not the menu text; its value is kept while
            // SR is off and takes effect once SR is on. DM_VK_SR_SHARP overrides the menu for a run.
            if (!strcmp(it->key, "sharpness")) {
                if (getenv("DM_VK_SR_SHARP")) igTextDisabled(g_zh ? "被 DM_VK_SR_SHARP 覆盖" : "Overridden by DM_VK_SR_SHARP");
                else if (!dm_menu_setting_get("sr", 0)) igTextDisabled(g_zh ? "超分开启时生效" : "Applies when SR is on");
            }
            break;
        }
        case CT_ENUM: {   // the counter's position/colour/outline/size; click/Enter steps forward,
            int v = dm_menu_setting_get(it->key, 0);   // left/right steps either way when focused
            if (v < 0) v = 0; else if (v >= it->arg) v = it->arg - 1;
            value = g_zh ? it->val_zh[v] : it->val_en[v]; arrow = 1;
            int clicked = menu_row(i, rw, fw * 2.1f, L(i), value, arrow, ink);
            if (clicked) dm_menu_setting_set(it->key, (v + 1) % it->arg);
            else if (igIsItemFocused()) {   // (full-width rows have no left/right nav neighbour, so these keys reach here)
                if (left)  dm_menu_setting_set(it->key, (v + it->arg - 1) % it->arg);
                if (right) dm_menu_setting_set(it->key, (v + 1) % it->arg);
            }
            // the performance rows say when to use them (the player cannot see the governor from here)
            if (!strcmp(it->key, "fps_pin"))
                igTextDisabled(g_zh ? "帧率在 30 与 60 之间波动时钉 60；游戏跑得太快时钉 30"
                                    : "Pin 60 when the rate swings between 30 and 60; pin 30 when the game runs too fast");
            else if (!strcmp(it->key, "gpu_turbo"))
                igTextDisabled(g_zh ? "关：调频器自己定频率；开：一直最高频；自动：画面跟不上时拉高；需要时：被压在目标帧率以下时拉高"
                                    : "Off: the governor decides; On: always max clock; Auto: raise when frames fall behind; When needed: raise while held below the target");
            break;
        }
        case CT_OPMODE: {   // handheld (0) / docked (1): a live host toggle, persisted as `docked`
            int m = dm_menu_opmode();
            value = g_zh ? (m ? "底座" : "掌机") : (m ? "Docked" : "Handheld"); arrow = 1;
            int clicked = menu_row(i, rw, fw * 2.1f, L(i), value, arrow, ink);
            if (clicked || ((left || right) && igIsItemFocused())) dm_menu_set_opmode(m ? 0 : 1);
            break;
        }
        case CT_FACE: {   // the controller's face buttons by position (Nintendo: right is A) or by label
            int cur = dm_menu_labels();   // (an Xbox controller's A is the game's A); the guides' glyphs follow
            value = g_zh ? (cur ? "标签" : "位置") : (cur ? "Label" : "Position"); arrow = 1;
            int clicked = menu_row(i, rw, fw * 2.1f, L(i), value, arrow, ink);
            if (clicked || ((left || right) && igIsItemFocused())) dm_menu_setting_set("labels", cur ? 0 : 1);
            break;
        }
        case CT_EDIT:   // the layout editor (Android's existing editor, launched as a front mode)
            if (menu_row(i, rw, fw * 2.1f, L(i), NULL, 0, ink)) atomic_store(&g_action, DMUI_ACT_EDIT_LAYOUT);
            break;
        case CT_AUDIO:   // the app's audio output menu (Android: openAudioMenu over JNI)
            if (menu_row(i, rw, fw * 2.1f, L(i), NULL, 0, ink)) atomic_store(&g_action, DMUI_ACT_AUDIO);
            break;
        case CT_RESUME:
            if (menu_row(i, rw, fw * 2.1f, L(i), NULL, 0, ink)) atomic_store(&g_open, 0);   // the front's poll of dmui_open releases the game
            break;
        case CT_QUIT:
            if (menu_row(i, rw, fw * 2.1f, L(i), NULL, 0, THEME.warn)) { atomic_store(&g_confirm_quit, 1); g_tab_flip = 1; }   // asks first (the view above)
            break;
        }
    }
    }   // !g_confirm_quit
    }   // !text

    // The guides, pinned under the rows: a divider, then the pad glyphs with their words, then
    // the keyboard's own hints in the dim ink.
    float gy = igGetCursorScreenPos().y + spacing * .5f;
    float gx = igGetCursorScreenPos().x;
    ImDrawList_AddLine(dl, (ImVec2){gx, gy}, (ImVec2){gx + rw, gy}, THEME.divider, 1.0f);
    igDummy((ImVec2){1.0f, spacing});
    ImVec2 gp = igGetCursorScreenPos();
    const char *const guide_zh[] = {"导航", "确认", "返回"}, *const guide_en[] = {"Navigate", "Confirm", "Back"};
    const int guide_ic[] = {IC_DPAD, IC_CONFIRM, IC_BACK};
    int okp, backp; dm_menu_confirm_pos(&okp, &backp);   // the glyphs sit on the positions the Menu confirm row set
    const int guide_ph[] = {0, okp, backp};
    float fx = gp.x;
    for (int k = 0; k < 3; k++) {
        icon_draw(dl, (ImVec2){fx, gp.y}, fw, guide_ic[k], guide_ph[k]);
        const char *word = g_zh ? guide_zh[k] : guide_en[k];
        ImDrawList_AddText_Vec2(dl, (ImVec2){fx + fw * 1.4f, gp.y}, THEME.text, word, NULL);
        fx += fw * 1.4f + igCalcTextSize(word, NULL, false, 0.0f).x + fw;
    }
    igDummy((ImVec2){1.0f, fw});
    igPushStyleColor_U32(ImGuiCol_Text, THEME.text_dim);
    igTextUnformatted(text ? (g_zh ? "Enter 确认 · Esc 取消 · Backspace 删除 · L1/R1 移动光标 · Ctrl+A 全选"
                                   : "Enter accept · Esc cancel · Backspace delete · L1/R1 move caret · Ctrl+A select all")
                           : (g_caps & DMUI_CAP_GAMEPAD)   // Android: Back (or the pad's Menu key) toggles; A/B follow the front's mapping
                           ? (g_zh ? "Back 或菜单键开关菜单 · L1/R1 切换分页 · 点击面板外关闭"
                                   : "Back or the Menu key toggles · L1/R1 switch tabs · click outside to close")
                           : (g_zh ? "F8/Insert 或 L3+ZR 开关菜单 · L1/R1 切换分页 · 点击面板外关闭"
                                   : "F8/Insert or L3+ZR toggles the menu · L1/R1 switch tabs · click outside to close"), NULL);
    igPopStyleColor(1);
    igEnd();
    igPopStyleColor(4);

    if (back && atomic_load(&g_confirm_quit)) atomic_store(&g_confirm_quit, 0);   // Back cancels the confirmation first
    else if ((esc || back) && !text && !atomic_load(&g_action)) atomic_store(&g_open, 0);   // top level: back closes the menu (in the keyboard view it cancels, above)
    igRender();
    {   // honest drawing evidence: the actual sizes of the first non-empty DrawData
        ImDrawData *dd = igGetDrawData();
        if (dd && dd->Valid && dd->TotalVtxCount > 0) {
            if (!g_drawn++) fprintf(stderr, "[dmui] draw data %d vertices, %d indices, over %d lists\n",
                dd->TotalVtxCount, dd->TotalIdxCount, dd->CmdLists.Size);
        }
    }
    dmui_implvk_render(cmd);
}
