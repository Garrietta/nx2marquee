// Standalone harness for menu/dm_text_keys.h: the text entry's editing logic (MHGURecomp's
// keyboard translated to C + the swkbd dual limit). Driven by tests/test_menu_text_keys.py.
#include "../nxnative/dm/menu/dm_text_keys.h"
#include <stdio.h>
#include <string.h>

static int g_fail;
#define CHECK(cond) do { if (!(cond)) { g_fail++; printf("FAIL %s:%d: %s\n", __FILE__, __LINE__, #cond); } } while (0)
#define CHECK_STR(k, want) do { if (strcmp((k).text, want)) { g_fail++; printf("FAIL %s:%d: text \"%s\" != \"%s\"\n", __FILE__, __LINE__, (k).text, want); } } while (0)

int main(void) {
    dmk_t k;

    // init: control characters filtered, caret at the end, caps clamped
    dmk_init(&k, "ab\x01" "c\x7f""d", 0, 100);
    CHECK_STR(k, "abcd");
    CHECK(k.cursor == 4 && k.n == 4 && !k.upper && !k.select_all);

    // init: byte cap truncates at a whole character (the 4th char is 3 bytes, no room)
    dmk_init(&k, "ab\xe4\xb8\xad""c", 0, 4);
    CHECK_STR(k, "ab");
    // init: UTF-16 unit cap (2 units = 2 BMP chars)
    dmk_init(&k, "abc", 2, 100);
    CHECK_STR(k, "ab");
    // init: a surrogate-pair char counts 2 units
    dmk_init(&k, "\xf0\x9f\x98\x80""ab", 2, 100);   // U+1F600 + "ab", max 2 units -> only the emoji
    CHECK_STR(k, "\xf0\x9f\x98\x80");

    // insert at the caret
    dmk_init(&k, "bd", 0, 100);
    k.cursor = 1;
    dmk_insert(&k, "a");
    CHECK_STR(k, "bad");
    CHECK(k.cursor == 2);

    // insert stops at the byte cap at the last whole character that fits (prefix truncation)
    dmk_init(&k, "ab", 0, 4);
    dmk_insert(&k, "\xe4\xb8\xad""z");   // the 3-byte CJK does not fit in 4: the paste stops there
    CHECK_STR(k, "ab");
    dmk_init(&k, "ab", 0, 3);
    dmk_insert(&k, "z\xe4\xb8\xad");     // 1 byte fits, the CJK then does not
    CHECK_STR(k, "abz");

    // insert stops at the UTF-16 unit cap
    dmk_init(&k, "", 3, 100);
    dmk_insert(&k, "abcd");
    CHECK_STR(k, "abc");

    // Case: grid letters uppercase, digits and symbols unchanged
    dmk_init(&k, "", 0, 100);
    CHECK(dmk_grid_char(&k, 10) == 'a');
    dmk_case(&k);
    CHECK(dmk_grid_char(&k, 10) == 'A');
    CHECK(dmk_grid_char(&k, 0) == '1');
    CHECK(dmk_grid_char(&k, 36) == '.');
    dmk_case(&k);
    CHECK(dmk_grid_char(&k, 10) == 'a');

    // Backspace: whole characters, ASCII and 3-byte CJK
    dmk_init(&k, "a\xe4\xb8\xad", 0, 100);
    dmk_erase(&k);
    CHECK_STR(k, "a");
    dmk_erase(&k);
    CHECK_STR(k, "");
    dmk_erase(&k);   // empty: no-op
    CHECK_STR(k, "");

    // Backspace in the middle
    dmk_init(&k, "abc", 0, 100);
    k.cursor = 2;
    dmk_erase(&k);
    CHECK_STR(k, "ac");
    CHECK(k.cursor == 1);

    // Delete: forward, whole characters; no-op at the end
    dmk_init(&k, "a\xe4\xb8\xad" "b", 0, 100);
    k.cursor = 1;
    dmk_delete(&k);
    CHECK_STR(k, "ab");
    CHECK(k.cursor == 1);
    k.cursor = k.n;
    dmk_delete(&k);
    CHECK_STR(k, "ab");

    // select-all: next input replaces everything; Backspace and Delete clear
    dmk_init(&k, "abc", 0, 100);
    k.select_all = 1;
    dmk_insert(&k, "z");
    CHECK_STR(k, "z");
    CHECK(!k.select_all && k.cursor == 1);
    k.select_all = 1;
    dmk_erase(&k);
    CHECK_STR(k, "");
    CHECK(!k.select_all);
    dmk_init(&k, "abc", 0, 100);
    k.select_all = 1;
    dmk_delete(&k);
    CHECK_STR(k, "");

    // Clear keeps select_all as it was (MHGU's Clear row)
    dmk_init(&k, "abc", 0, 100);
    k.select_all = 1;
    dmk_clear(&k);
    CHECK_STR(k, "");
    CHECK(k.select_all == 1);

    // caret moves step over whole characters and clamp at the ends
    dmk_init(&k, "a\xe4\xb8\xad" "b", 0, 100);
    CHECK(k.cursor == 5);
    dmk_cursor_move(&k, -1);
    CHECK(k.cursor == 4);   // before 'b'
    dmk_cursor_move(&k, -1);
    CHECK(k.cursor == 1);   // before the CJK char
    dmk_cursor_move(&k, -1);
    CHECK(k.cursor == 0);
    dmk_cursor_move(&k, -1);
    CHECK(k.cursor == 0);
    dmk_cursor_move(&k, 1);
    CHECK(k.cursor == 1);
    dmk_cursor_move(&k, 1);
    CHECK(k.cursor == 4);
    dmk_cursor_move(&k, 1);
    CHECK(k.cursor == 5);
    dmk_cursor_move(&k, 1);
    CHECK(k.cursor == 5);

    // broken UTF-8 in the initial text does not loop or crash (bytes kept as they are, as the old prefill did)
    dmk_init(&k, "a\xff""b", 0, 100);
    CHECK(k.n == 3);

    // units counting
    CHECK(dmk_units("abc") == 3);
    CHECK(dmk_units("\xe4\xb8\xad") == 1);
    CHECK(dmk_units("\xf0\x9f\x98\x80") == 2);

    if (g_fail) { printf("%d failures\n", g_fail); return 1; }
    printf("all text-keys checks passed\n");
    return 0;
}
