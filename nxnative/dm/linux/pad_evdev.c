// Linux front's evdev pad backend (DM_PAD_BACKEND=evdev): /dev/input/event* read directly,
// no SDL gamepad layer. In the DroidDeck proot session SDL's gamepad events stop arriving
// right after init (the fakeinput preload hands out ring files, and SDL's evdev backend
// does not survive them), while the kernel-style interface itself is fine — every guest
// process gets the virtual pad through the preload's open() hook, the same source the
// desktop and Steam read. The SDL backend stays the default; the switch is the env:
// DM_PAD_BACKEND=sdl|evdev (a pack's env.txt can carry it, the host applies env.txt).
//
// The shape: scan the nodes, keep the ones that look like a gamepad (a key range with
// BTN_SOUTH and absolute axes with ABS_X), read their input_events every frame into a
// per-slot state (DM_BTN bits + sticks in SDL's scale, y up-negative), and let the front
// publish that state to the game and the menu exactly as it publishes SDL's. Hotplug is a
// slow rescan: the overlay's pad appears and disappears with the overlay.
#include "dm_input.h"   // DM_BTN_*, DM_STICK_MAX (dm/host)

#include <errno.h>
#include <fcntl.h>
#include <linux/input.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>
#include <unistd.h>

#define PE_MAX 4           // player slots (the front's MAX_PADS)
#define PE_SCAN 64         // /dev/input/event0 .. event63
#define PE_RESCAN_NS 2000000000L   // hotplug cadence: 2 s

typedef struct {
    int fd;                      // -1: slot empty
    int node;                    // the /dev/input/eventN this slot claimed (-1: none)
    char name[80];
    uint64_t buttons;            // DM_BTN bits, current
    int32_t ax[4];               // left x/y, right x/y in -DM_STICK_MAX..DM_STICK_MAX (y up-negative, as SDL)
    int32_t trig[2];             // ZL/ZR travel, 0..DM_STICK_MAX
    int amin[6], amax[6];        // the device's ABS ranges (for scaling; 0,0 = none given)
} pe_pad;

static pe_pad g_pe[PE_MAX];
static long long g_pe_last_scan;

static long long pe_now_ns(void) {
    struct timespec ts;
    clock_gettime(CLOCK_MONOTONIC, &ts);
    return (long long)ts.tv_sec * 1000000000LL + ts.tv_nsec;
}

// The DM_BTN bit an evdev key code stands for (the Xbox 360 layout the virtual pad and the
// xpad driver speak; 0 = not a pad button we map).
static uint64_t pe_key_bit(unsigned code) {
    switch (code) {
    case BTN_SOUTH:  return DM_BTN_A;
    case BTN_EAST:   return DM_BTN_B;
    case BTN_WEST:   return DM_BTN_X;
    case BTN_NORTH:  return DM_BTN_Y;
    case BTN_TL:     return DM_BTN_L;
    case BTN_TR:     return DM_BTN_R;
    case BTN_TL2:    return DM_BTN_ZL;
    case BTN_TR2:    return DM_BTN_ZR;
    case BTN_SELECT: return DM_BTN_MINUS;
    case BTN_START:  return DM_BTN_PLUS;
    case BTN_THUMBL: return DM_BTN_LS;
    case BTN_THUMBR: return DM_BTN_RS;
    case BTN_DPAD_UP:    return DM_BTN_UP;
    case BTN_DPAD_DOWN:  return DM_BTN_DOWN;
    case BTN_DPAD_LEFT:  return DM_BTN_LEFT;
    case BTN_DPAD_RIGHT: return DM_BTN_RIGHT;
    default: return 0;
    }
}

// Scale one absolute axis into -DM_STICK_MAX..DM_STICK_MAX (triggers: 0..DM_STICK_MAX).
static int32_t pe_scale(const pe_pad *p, int axis, int32_t v, int is_trigger) {
    int lo = p->amin[axis], hi = p->amax[axis];
    if (hi <= lo) {   // the device gave no range: assume the common one
        lo = is_trigger ? 0 : -DM_STICK_MAX;
        hi = DM_STICK_MAX;
    }
    if (v < lo) v = lo;
    if (v > hi) v = hi;
    if (is_trigger) {
        if (hi <= 0) return 0;
        return (int32_t)((long long)v * DM_STICK_MAX / hi);
    }
    int span = hi > -lo ? hi : -lo;
    if (span <= 0) return 0;
    int32_t out = (int32_t)((long long)v * DM_STICK_MAX / span);
    return out < -DM_STICK_MAX ? -DM_STICK_MAX : out;
}

static void pe_close(pe_pad *p, int slot, const char *why) {
    if (p->fd >= 0) close(p->fd);
    p->fd = -1;
    p->node = -1;
    p->buttons = 0;
    memset(p->ax, 0, sizeof p->ax);
    memset(p->trig, 0, sizeof p->trig);
    fprintf(stderr, "[front] evdev pad %d gone (%s)\n", slot, why);
}

// One node: a gamepad when it claims BTN_SOUTH among its keys and ABS_X among its axes.
static int pe_try_node(const char *path, int node, int slot) {
    int fd = open(path, O_RDONLY | O_NONBLOCK | O_CLOEXEC);
    if (fd < 0) return 0;
    unsigned long keys[(KEY_MAX + 1 + 8 * sizeof(unsigned long) - 1) / (8 * sizeof(unsigned long))];
    unsigned long abs[ (ABS_MAX + 1 + 8 * sizeof(unsigned long) - 1) / (8 * sizeof(unsigned long))];
    memset(keys, 0, sizeof keys);
    memset(abs, 0, sizeof abs);
    if (ioctl(fd, EVIOCGBIT(EV_KEY, sizeof keys), keys) < 0 ||
        ioctl(fd, EVIOCGBIT(EV_ABS, sizeof abs), abs) < 0) {
        close(fd);
        return 0;
    }
    int has_south = (keys[BTN_SOUTH / (8 * sizeof(unsigned long))] >> (BTN_SOUTH % (8 * sizeof(unsigned long)))) & 1;
    int has_absx = (abs[ABS_X / (8 * sizeof(unsigned long))] >> (ABS_X % (8 * sizeof(unsigned long)))) & 1;
    if (!has_south || !has_absx) {
        close(fd);
        return 0;
    }
    int has_hat = (abs[ABS_HAT0X / (8 * sizeof(unsigned long))] >> (ABS_HAT0X % (8 * sizeof(unsigned long)))) & 1;
    int has_dpad_keys = (keys[BTN_DPAD_UP / (8 * sizeof(unsigned long))] >> (BTN_DPAD_UP % (8 * sizeof(unsigned long)))) & 1;
    pe_pad *p = &g_pe[slot];
    memset(p, 0, sizeof *p);
    p->fd = fd;
    p->node = node;
    if (ioctl(fd, EVIOCGNAME(sizeof p->name - 1), p->name) < 0)
        snprintf(p->name, sizeof p->name, "(unnamed)");
    for (int a = 0; a < 6; a++) {
        struct input_absinfo info;
        if (ioctl(fd, EVIOCGABS(a), &info) == 0) {
            p->amin[a] = info.minimum;
            p->amax[a] = info.maximum;
        }
    }
    fprintf(stderr, "[front] evdev pad %d: %s (%s; hat %s, dpad-keys %s)\n", slot, p->name, path,
            has_hat ? "yes" : "no", has_dpad_keys ? "yes" : "no");
    return 1;
}

// A node one slot already holds is not offered to another (two slots must never read the
// same pad: evdev lets any number of fds read one node).
static int pe_node_taken(int node) {
    for (int i = 0; i < PE_MAX; i++) if (g_pe[i].fd >= 0 && g_pe[i].node == node) return 1;
    return 0;
}

// Fill empty slots from the nodes; the occupied ones stay (a rescan never disturbs a live pad).
static void pe_scan(void) {
    char path[64];
    for (int slot = 0; slot < PE_MAX; slot++) {
        if (g_pe[slot].fd >= 0) continue;
        for (int n = 0; n < PE_SCAN; n++) {
            if (pe_node_taken(n)) continue;
            snprintf(path, sizeof path, "/dev/input/event%d", n);
            if (pe_try_node(path, n, slot)) break;
        }
    }
}

int pad_evdev_init(void) {
    for (int i = 0; i < PE_MAX; i++) { g_pe[i].fd = -1; g_pe[i].node = -1; }
    g_pe_last_scan = 0;
    pe_scan();
    g_pe_last_scan = pe_now_ns();
    int n = 0;
    for (int i = 0; i < PE_MAX; i++) n += g_pe[i].fd >= 0;
    return n;
}

int pad_evdev_present(int slot) {
    return slot >= 0 && slot < PE_MAX && g_pe[slot].fd >= 0;
}

uint32_t pad_evdev_mask(void) {
    uint32_t m = 0;
    for (int i = 0; i < PE_MAX; i++) if (g_pe[i].fd >= 0) m |= 1u << i;
    return m;
}

// Every frame: drain the pending events of every pad. A dead node (the overlay went away)
// closes its slot; the rescan brings the pad back when the node returns.
void pad_evdev_poll(void) {
    for (int i = 0; i < PE_MAX; i++) {
        pe_pad *p = &g_pe[i];
        if (p->fd < 0) continue;
        for (;;) {
            struct input_event ev[16];
            ssize_t got = read(p->fd, ev, sizeof ev);
            if (got < 0) {
                if (errno == EAGAIN) break;
                pe_close(p, i, strerror(errno));   // ENODEV/EBADF: the node died (the overlay went away)
                break;
            }
            if (got == 0) break;   // not a death signal here (the preload's ring never sends one): drain later
            int n = (int)(got / (ssize_t)sizeof ev[0]);
            for (int k = 0; k < n; k++) {
                unsigned type = ev[k].type, code = ev[k].code;
                int32_t value = ev[k].value;
                if (type == EV_KEY) {
                    uint64_t bit = pe_key_bit(code);
                    if (!bit) continue;
                    uint64_t was = p->buttons;
                    if (value) p->buttons |= bit; else p->buttons &= ~bit;
                    if ((was ^ p->buttons) & bit)
                        fprintf(stderr, "[front] evdev pad %d key 0x%x %s\n", i, code, value ? "down" : "up");
                } else if (type == EV_ABS) {
                    switch (code) {
                    case ABS_X:  p->ax[0] = pe_scale(p, 0, value, 0); break;
                    case ABS_Y:  p->ax[1] = pe_scale(p, 1, value, 0); break;
                    case ABS_RX: p->ax[2] = pe_scale(p, 3, value, 0); break;
                    case ABS_RY: p->ax[3] = pe_scale(p, 4, value, 0); break;
                    case ABS_Z:  p->trig[0] = pe_scale(p, 2, value, 1); break;
                    case ABS_RZ: p->trig[1] = pe_scale(p, 5, value, 1); break;
                    case ABS_HAT0X:
                        fprintf(stderr, "[front] evdev pad %d hat x %d\n", i, value);
                        p->buttons &= ~(uint64_t)(DM_BTN_LEFT | DM_BTN_RIGHT);
                        if (value < 0) p->buttons |= DM_BTN_LEFT;
                        if (value > 0) p->buttons |= DM_BTN_RIGHT;
                        break;
                    case ABS_HAT0Y:
                        fprintf(stderr, "[front] evdev pad %d hat y %d\n", i, value);
                        p->buttons &= ~(uint64_t)(DM_BTN_UP | DM_BTN_DOWN);
                        if (value < 0) p->buttons |= DM_BTN_UP;
                        if (value > 0) p->buttons |= DM_BTN_DOWN;
                        break;
                    default: break;
                    }
                }
            }
            if (n < 16) break;   // drained
        }
    }
}

// The slow half of hotplug: every PE_RESCAN_NS, look for pads in the empty slots.
void pad_evdev_rescan(void) {
    long long now = pe_now_ns();
    if (now - g_pe_last_scan < PE_RESCAN_NS) return;
    g_pe_last_scan = now;
    pe_scan();
}

// Slot's current state, the front's shape: DM_BTN bits and sticks (y up-negative, SDL's
// scale). Returns 1 when the slot has a pad. The trigger bits come from the buttons or
// from the travel, whichever the device sent.
int pad_evdev_state(int slot, uint64_t *b, int32_t ax[4]) {
    if (!pad_evdev_present(slot)) return 0;
    pe_pad *p = &g_pe[slot];
    uint64_t out = p->buttons;
    if (p->trig[0] > DM_STICK_MAX / 20) out |= DM_BTN_ZL;
    if (p->trig[1] > DM_STICK_MAX / 20) out |= DM_BTN_ZR;
    *b = out;
    for (int k = 0; k < 4; k++) ax[k] = p->ax[k];
    return 1;
}
