// The text entry's editing logic: MHGURecomp's settings keyboard (runtime/settings_panel.cpp
// View::Keyboard, MIT) translated to C — insert at the caret, UTF-8-safe Backspace, forward
// Delete, Case toggle, select-all, caret moves — plus the swkbd dual limit the old Android
// overlay keyboard enforced (front_android.c overlay_text_input): the game's maximum in UTF-16
// units AND the front's byte capacity, whole characters only. Pure functions, no ImGui: the
// view lives in dmui.c, the unit test drives this header directly (tests/test_menu_text_keys.py).
//
// Deviations from MHGU, on purpose:
//  * insert truncates per codepoint at the caps (MHGU rejects a paste that does not fit whole);
//    the old Android keyboard truncated per character too, and a name box must never split one.
//  * the caret is a byte offset; every move/erase steps over whole UTF-8 characters.
#pragma once
#include <stddef.h>
#include <stdint.h>
#include <string.h>

#define DMK_CHARS "1234567890abcdefghijklmnopqrstuvwxyz.:,-_/@"
#define DMK_GRID_COLS 10
#define DMK_N_CHARS ((int)(sizeof(DMK_CHARS) - 1))

typedef struct {
    char text[1024];   // UTF-8, always terminated
    int n;             // bytes used (excluding the terminator)
    int cursor;        // the caret's byte offset, 0..n
    int max_units;     // the game's limit in UTF-16 units (<= 0: the byte cap alone)
    int cap;           // byte capacity (<= sizeof text - 1)
    int upper;         // Case: the grid's letters are uppercase
    int select_all;    // the next input replaces everything (Ctrl+A)
} dmk_t;

// ---- UTF-8 helpers (pixel_font.h's pf_next / pf_units, copied: menu/ must not drag the pixel font pack) ----
static inline uint32_t dmk_next(const char **ps) {   // the code point at *ps, moving past it; a broken sequence is U+FFFD and one byte
    const uint8_t *s = (const uint8_t *)*ps; uint32_t c = s[0]; int n = c < 0x80 ? 0 : c >= 0xC2 && c < 0xE0 ? 1 : c >= 0xE0 && c < 0xF0 ? 2 : c >= 0xF0 && c < 0xF5 ? 3 : -1;
    if (n < 0) { *ps += 1; return 0xFFFD; }
    if (n) c &= 0x3F >> n;
    for (int i = 1; i <= n; i++) { if ((s[i] & 0xC0) != 0x80) { *ps += 1; return 0xFFFD; } c = c << 6 | (s[i] & 0x3F); }
    *ps += n + 1; return c;
}
static inline int dmk_units(const char *s) {   // the string's length in UTF-16 units, as a software keyboard's limit counts it (hle_swkbd.c)
    int n = 0; while (*s) n += dmk_next(&s) >= 0x10000 ? 2 : 1;
    return n;
}

// keyboard(): the initial text without its control characters, whole characters only, under both
// caps; the caret at its end (MHGU starts with the caret at the end and select_all off)
static inline void dmk_init(dmk_t *k, const char *initial, int max_units, int byte_cap) {
    memset(k, 0, sizeof *k);
    k->max_units = max_units;
    k->cap = byte_cap < (int)sizeof k->text - 1 ? byte_cap : (int)sizeof k->text - 1;
    if (k->cap < 0) k->cap = 0;
    for (const char *s = initial ? initial : ""; *s;) {
        const char *c0 = s; uint32_t c = dmk_next(&s); int len = (int)(s - c0);
        if (c < 32 || c == 127) continue;
        if (k->n + len > k->cap) break;
        if (k->max_units > 0 && dmk_units(k->text) + (c >= 0x10000 ? 2 : 1) > k->max_units) break;
        memcpy(k->text + k->n, c0, (size_t)len); k->n += len;
    }
    k->text[k->n] = 0;
    k->cursor = k->n;
}

// insert(): at the caret; select-all replaces everything first. Per codepoint while it fits both
// caps (a paste longer than the room truncates at the last whole character that fits)
static inline void dmk_insert(dmk_t *k, const char *utf8) {
    if (!utf8 || !*utf8) return;
    if (k->select_all) { k->n = 0; k->cursor = 0; k->select_all = 0; }
    for (const char *s = utf8; *s;) {
        const char *c0 = s; uint32_t c = dmk_next(&s); int len = (int)(s - c0);
        if (c < 32 || c == 127) continue;
        if (k->n + len > k->cap) break;
        if (k->max_units > 0 && dmk_units(k->text) + (c >= 0x10000 ? 2 : 1) > k->max_units) break;
        memmove(k->text + k->cursor + len, k->text + k->cursor, (size_t)(k->n - k->cursor));
        memcpy(k->text + k->cursor, c0, (size_t)len);
        k->n += len; k->cursor += len;
    }
    k->text[k->n] = 0;
}

// erase_previous(): Backspace — select-all clears; else the whole character before the caret goes
static inline void dmk_erase(dmk_t *k) {
    if (k->select_all) { k->n = 0; k->cursor = 0; k->select_all = 0; k->text[0] = 0; return; }
    if (!k->cursor) return;
    int begin = k->cursor - 1;
    while (begin && ((uint8_t)k->text[begin] & 0xC0) == 0x80) begin--;
    memmove(k->text + begin, k->text + k->cursor, (size_t)(k->n - k->cursor));
    k->n -= k->cursor - begin; k->cursor = begin;
    k->text[k->n] = 0;
}

// the Delete key: select-all clears; else the whole character after the caret goes
static inline void dmk_delete(dmk_t *k) {
    if (k->select_all) { dmk_erase(k); return; }
    if (k->cursor >= k->n) return;
    int end = k->cursor + 1;
    while (end < k->n && ((uint8_t)k->text[end] & 0xC0) == 0x80) end++;
    memmove(k->text + k->cursor, k->text + end, (size_t)(k->n - end));
    k->n -= end - k->cursor;
    k->text[k->n] = 0;
}

static inline void dmk_clear(dmk_t *k) { k->n = 0; k->cursor = 0; k->text[0] = 0; }   // the Clear row (select_all untouched, as MHGU)
static inline void dmk_case(dmk_t *k) { k->upper = !k->upper; }

// L1 / R1: the caret a whole character left / right
static inline void dmk_cursor_move(dmk_t *k, int dir) {
    if (dir < 0 && k->cursor > 0) {
        k->cursor--;
        while (k->cursor > 0 && ((uint8_t)k->text[k->cursor] & 0xC0) == 0x80) k->cursor--;
    } else if (dir > 0 && k->cursor < k->n) {
        k->cursor++;
        while (k->cursor < k->n && ((uint8_t)k->text[k->cursor] & 0xC0) == 0x80) k->cursor++;
    }
}

// the grid key i's character (Case applied); 0 for i outside the grid
static inline char dmk_grid_char(const dmk_t *k, int i) {
    if (i < 0 || i >= DMK_N_CHARS) return 0;
    char c = DMK_CHARS[i];
    return k->upper && c >= 'a' && c <= 'z' ? (char)(c - 32) : c;
}
