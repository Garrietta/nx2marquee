#!/usr/bin/env python3
"""Made-up games for the looks' screenshots: small files that stand for ROMs (no game is in them) and a drawn cover for
each, so the shelves and the backdrops have something to show. Usage: looks_games.py <out folder> [real | many | systems]"""
import math
import os
import random
import shutil
import sys

from PIL import Image, ImageDraw, ImageFont

GAMES = {
    "switch/nsp": ["Harbor Lights", "Paper Lanterns", "Sky Ferry", "Frostline", "Garden of Glass", "Quiet Machines", "Tin Parade",
                   "The Long Way Down to the Sea", "Orbit Kitchen", "Foxglove"],
    "nds/nds": ["Comet Courier", "Lantern Lake", "Pocket Botanist", "Clockwork Circus"],
    "gba/gba": ["Pixel Orchard", "Moss Kingdom", "Rally Pocket", "Dune Sparrow", "Tide Pool"],
    "gb/gb": ["Snail Mail"],
    "n64/z64": ["Tidebreaker 64", "Canyon Kart"],
    "gc/rvz": ["Iron Atlas", "Mirror Bay"],
    "psx/chd": ["Night Rally 98", "Static Garden", "Cinder City"],
    "snes/sfc": ["Marble Knights", "Aurora Bound", "Crow and Crown"],
    "wii/wbfs": ["Balloon Post"],
}
# a game with no cover: the app's own made cover shows
BARE = {"Tin Parade", "Snail Mail"}
# names of real games, so that the scans of their boxes are asked for (the files are as empty as the rest)
if len(sys.argv) > 2 and sys.argv[2] == "real":
    GAMES = {"3ds/3ds": ["Pokemon Ultra Sun (USA)", "Super Mario 3D Land (USA)"], "snes/sfc": ["Super Metroid (Japan, USA)", "Marble Knights"],
             "gba/gba": ["Pokemon - Emerald Version (USA, Europe)", "Moss Kingdom", "Rally Pocket", "Pokemon - FireRed Version (USA, Europe)", "Pokemon - LeafGreen Version (USA, Europe)", "Metroid Fusion (USA)", "Golden Sun (USA, Europe)", "Advance Wars (USA)"], "psx/chd": ["Crash Bandicoot (USA)"],
             "wii/wbfs": ["Super Mario Galaxy (USA)", "Super Smash Bros. Brawl (USA)"], "n64/z64": ["Super Mario 64 (USA)"],
             "switch/nsp": ["Harbor Lights", "Sky Ferry", "Frostline"], "nds/nds": ["Comet Courier", "New Super Mario Bros. (USA)", "Pokemon - Platinum Version (USA)"], "nes/nes": ["Super Mario Bros. 3 (USA)"]}
    BARE = {n for v in GAMES.values() for n in v if "(" in n}
# a library of a few hundred, for the measurements: two dozen drawn covers go round
MANY = len(sys.argv) > 2 and sys.argv[2] == "many"
if MANY:
    A = ["Amber", "Broken", "Copper", "Distant", "Electric", "Falling", "Glass", "Hidden", "Iron", "Jade", "Last", "Midnight", "North", "Quiet", "Red", "Silver"]
    B = ["Harbor", "Kingdom", "Orchard", "Signal", "Lantern", "Rally", "Tower", "Voyage", "Garden", "Circuit", "Island", "Winter", "Machine", "Parade", "River", "Comet"]
    names = [f"{a} {b}" for b in B for a in A]
    GAMES, at = {}, 0
    for where, n in (("gba/gba", 60), ("snes/sfc", 50), ("nds/nds", 40), ("gb/gb", 20), ("n64/z64", 20), ("psx/chd", 18), ("switch/nsp", 20), ("3ds/3ds", 8), ("gc/rvz", 10), ("wii/wbfs", 10)):
        GAMES[where] = names[at:at + n]
        at += n
    BARE = set()
# one game for each system the app knows: every header there is
SYSTEMS = len(sys.argv) > 2 and sys.argv[2] == "systems"
if SYSTEMS:
    KINDS = ("gba/gba 3ds/3ds nds/nds switch2/nup switch/nsp gbc/gbc gb/gb snes/sfc n64/z64 gc/rvz wii/wbfs wiiu/wua nes/nes fds/fds vb/vboy "
             "pokemini/min psx/chd ps2/iso psp/cso vita/vpk md/gen sms/sms gg/gg sg1000/sg segacd/chd 32x/32x saturn/chd dc/gdi pce/pce pcecd/chd "
             "ngp/ngp ngpc/ngc ws/ws wsc/wsc a2600/a26 a7800/a78 lynx/lnx jaguar/j64 3do/chd arcade/zip neogeo/zip msx/mx1 coleco/col intv/int dos/zip").split()
    A = ["Amber", "Broken", "Copper", "Distant", "Falling", "Glass", "Hidden", "Iron", "Jade"]
    B = ["Harbor", "Kingdom", "Orchard", "Signal", "Lantern"]
    names = [f"{a} {b}" for b in B for a in A]
    GAMES = dict(zip(KINDS, ([n] for n in names), strict=True))
    BARE = {"Glass Lantern", "Iron Orchard"}
# covers of other shapes than a poster's: a whole Game Boy Advance front in the shape many scans are kept in, wider than the box by an
# eighth (its moon is round on the box), and art as wide without a strip
WIDE = {"Moss Kingdom": True, "Rally Pocket": False}
SKIES = [((78, 74, 112), (228, 120, 90)), ((9, 52, 72), (30, 122, 128)), ((120, 190, 220), (214, 236, 214)), ((44, 28, 70), (190, 60, 90)),
         ((236, 178, 92), (250, 226, 170)), ((20, 40, 90), (90, 130, 200)), ((30, 80, 60), (150, 200, 130)), ((90, 20, 30), (240, 130, 60))]


def cover(name, path):
    rnd = random.Random(name)
    w, h = 640, 960
    top, low = rnd.choice(SKIES)
    im = Image.new("RGB", (w, h))
    d = ImageDraw.Draw(im)
    for y in range(h):
        t = y / h
        d.line((0, y, w, y), fill=tuple(int(a + (b - a) * t) for a, b in zip(top, low)))
    sun = tuple(min(255, c + 70) for c in low)
    x, y, r = rnd.randint(140, 500), rnd.randint(330, 520), rnd.randint(70, 140)
    d.ellipse((x - r, y - r, x + r, y + r), fill=sun)
    for k in range(3):
        shade = 0.62 - 0.17 * k
        base = 560 + 110 * k
        a, b, p = rnd.uniform(24, 70), rnd.uniform(0.006, 0.016), rnd.uniform(0, 6)
        pts = [(i, base + a * math.sin(i * b + p) + 20 * math.sin(i * b * 3.1)) for i in range(0, w + 8, 8)]
        d.polygon(pts + [(w, h), (0, h)], fill=tuple(int(c * shade) for c in low))
    hue = rnd.choice([(230, 70, 50), (250, 200, 70), (240, 240, 235), (60, 170, 160)])
    cx, cy = rnd.randint(200, 440), 600
    kind = rnd.randint(0, 2)
    if kind == 0:
        d.polygon([(cx - 34, cy + 70), (cx + 34, cy + 70), (cx + 20, cy - 190), (cx - 20, cy - 190)], fill=(245, 240, 230))
        d.rectangle((cx - 30, cy - 60, cx + 30, cy - 10), fill=hue)
        d.polygon([(cx - 30, cy - 190), (cx + 30, cy - 190), (cx, cy - 240)], fill=hue)
    elif kind == 1:
        d.ellipse((cx - 110, cy - 70, cx + 110, cy + 70), fill=hue)
        d.ellipse((cx + 10, cy - 34, cx + 70, cy + 26), fill=(20, 40, 60))
        d.rectangle((cx - 34, cy - 116, cx + 24, cy - 60), fill=hue)
    else:
        d.polygon([(cx - 90, cy + 90), (cx, cy - 170), (cx + 90, cy + 90)], fill=hue)
        d.polygon([(cx - 30, cy - 84), (cx, cy - 170), (cx + 30, cy - 84)], fill=(250, 250, 250))
    font = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", 74)
    lines, line = [], ""
    for word in name.split():
        if d.textlength((line + " " + word).strip(), font=font) > w - 90 and line:
            lines.append(line)
            line = word
        else:
            line = (line + " " + word).strip()
    lines.append(line)
    for i, text in enumerate(lines):
        d.text((45 + 3, 60 + i * 84 + 3), text, font=font, fill=tuple(c // 3 for c in top))
        d.text((45, 60 + i * 84), text, font=font, fill=(255, 250, 240))
    im.save(path, quality=88)


def clean_art(name, path, w, h):
    """The kind of picture an icon is best made of: a scene, and nothing written on it."""
    rnd = random.Random(name + " art")
    top, low = rnd.choice(SKIES)
    im = Image.new("RGB", (w, h))
    d = ImageDraw.Draw(im)
    for y in range(h):
        d.line((0, y, w, y), fill=tuple(int(a + (b - a) * y / h) for a, b in zip(top, low)))
    x, y, r = int(w * 0.68), int(h * 0.42), int(h * 0.20)
    d.ellipse((x - r, y - r, x + r, y + r), fill=tuple(min(255, c + 70) for c in low))
    for k in range(4):
        base, a, b, p = h * (0.56 + 0.11 * k), rnd.uniform(0.03, 0.07) * h, rnd.uniform(0.004, 0.010), rnd.uniform(0, 6)
        pts = [(i, base + a * math.sin(i * b + p) + a * 0.3 * math.sin(i * b * 3.1)) for i in range(0, w + 8, 8)]
        d.polygon(pts + [(w, h), (0, h)], fill=tuple(int(c * (0.66 - 0.13 * k)) for c in low))
    # a lighthouse where the sun is, off the middle of a wide picture
    cx, foot = int(w * 0.66), int(h * 0.80)
    d.polygon([(cx - h * 0.05, foot), (cx + h * 0.05, foot), (cx + h * 0.03, h * 0.28), (cx - h * 0.03, h * 0.28)], fill=(246, 240, 230))
    for k in range(3):
        d.rectangle((cx - h * 0.045, h * (0.36 + k * 0.13), cx + h * 0.045, h * (0.42 + k * 0.13)), fill=(214, 60, 48))
    d.polygon([(cx - h * 0.05, h * 0.28), (cx + h * 0.05, h * 0.28), (cx, h * 0.19)], fill=(60, 60, 74))
    im.save(path, quality=90)


def wide_cover(name, path, strip):
    rnd = random.Random(name)
    w, h = 1118, 1000
    im = Image.new("RGB", (w, h), (14, 14, 22))
    d = ImageDraw.Draw(im)
    font = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", 96)
    # space, in black, grey and navy: as grey as the strip
    for _ in range(26):
        x, y, r = rnd.randint(0, w), rnd.randint(0, h), rnd.randint(40, 170)
        c = rnd.choice([(40, 40, 60), (72, 72, 120), (150, 150, 170), (24, 24, 34)])
        d.ellipse((x - r * 1.118, y - r, x + r * 1.118, y + r), fill=c)
    d.ellipse((700 - 190 * 1.118, 610 - 190, 700 + 190 * 1.118, 610 + 190), fill=(236, 190, 70))
    d.ellipse((760 - 60 * 1.118, 560 - 60, 760 + 60 * 1.118, 560 + 60), fill=(200, 150, 50))
    for i, word in enumerate(name.split()):
        d.text((290, 90 + i * 110), word, font=font, fill=(255, 250, 240))
    if strip:
        side = Image.new("RGB", (h, 236))
        s = ImageDraw.Draw(side)
        for x in range(h):
            g = 110 + int(130 * x / h)
            s.line((x, 0, x, 236), fill=(g, g, g + 4))
        s.text((90, 62), "PRINTED STRIP", font=font, fill=(24, 24, 60))
        s.rectangle((0, 228, h, 236), fill=(20, 20, 26))   # the shade where it ends
        im.paste(side.rotate(90, expand=True), (0, 0))
    im.save(path, quality=90)


out = sys.argv[1]
os.makedirs(f"{out}/covers", exist_ok=True)
drawn = 0
for where, names in GAMES.items():
    folder, ext = where.split("/")
    os.makedirs(f"{out}/ROMs/{folder}", exist_ok=True)
    for name in names:
        with open(f"{out}/ROMs/{folder}/{name}.{ext}", "wb") as f:
            f.write(os.urandom(4096))
        if MANY and drawn >= 24:
            shutil.copy(f"{out}/covers/{sorted(os.listdir(f'{out}/covers'))[drawn % 24]}", f"{out}/covers/{name}.jpg")
            drawn += 1
            continue
        if name not in BARE:
            if name in WIDE and not MANY and len(sys.argv) > 2:
                wide_cover(name, f"{out}/covers/{name}.jpg", WIDE[name])
            else:
                cover(name, f"{out}/covers/{name}.jpg")
            drawn += 1
# pictures of their own for some icons, one of them wide and one square
if SYSTEMS:
    os.makedirs(f"{out}/icons", exist_ok=True)
    for name, size in (("Amber Harbor", (1600, 900)), ("Broken Harbor", (1024, 1024)), ("Falling Harbor", (900, 1400))):
        clean_art(name, f"{out}/icons/{name}.jpg", *size)
print(sum(len(v) for v in GAMES.values()), "made-up games")
