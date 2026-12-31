#!/usr/bin/env python3
"""The letterings of the icons' headers (docs/LOOKS.md, "The icons"): six families of the Google Fonts collection, all under the SIL Open
Font License, cut down to plain letters and digits. A changed copy may not keep a reserved name, so each is named after its use here.

    git clone --depth 1 --filter=blob:none https://github.com/google/fonts
    python3 devtools/head_fonts.py <that folder>
"""
import pathlib
import sys

from fontTools import subset
from fontTools.ttLib import TTFont

APP = pathlib.Path(__file__).resolve().parent.parent / "android/app/src/main"
FONTS = {
    "round": ("mplusrounded1c/MPLUSRounded1c-ExtraBold.ttf", "DS, 3DS, Wii, Dreamcast"),
    "wide": ("daysone/DaysOne-Regular.ttf", "Game Boy Advance, PlayStation 2"),
    "slant": ("kanit/Kanit-ExtraBoldItalic.ttf", "Game Boy, Game Boy Color"),
    "block": ("titanone/TitanOne-Regular.ttf", "Super Nintendo, Nintendo 64, Atari"),
    "tech": ("russoone/RussoOne-Regular.ttf", "GameCube, Sega, Xbox"),
    "mono": ("sharetechmono/ShareTechMono-Regular.ttf", "DOS"),
}
LETTERS = [chr(c) for c in range(0x20, 0x7F)] + ["\u00C9"]


def main(folder: str) -> None:
    notes = ["The letterings of the game icons' headers are subsets of these fonts, each under the SIL Open Font License, Version 1.1:", ""]
    for name, (path, where) in FONTS.items():
        font = TTFont(pathlib.Path(folder) / "ofl" / path)
        copyright_line = owner(pathlib.Path(folder) / "ofl" / path, font)
        original = font["name"].getDebugName(4)
        options = subset.Options(layout_features=["kern"], hinting=False, name_IDs=[0, 13, 14], notdef_outline=True)
        cut = subset.Subsetter(options)
        cut.populate(text="".join(LETTERS))
        cut.subset(font)
        family = f"Marquee Head {name.title()}"
        for number, text in ((1, family), (2, "Regular"), (3, f"{family}; 1.0"), (4, family), (6, family.replace(" ", ""))):
            font["name"].setName(text, number, 3, 1, 0x409)
        out = APP / "res/font" / f"head_{name}.ttf"
        font.save(out)
        notes.append(f"{out.name} ({where}): {original}. {copyright_line}")
        print(out.name, out.stat().st_size, "bytes, capitals", round(cap(font), 4))
    license_text = (pathlib.Path(folder) / "ofl/kanit/OFL.txt").read_text(encoding="utf-8")
    start = license_text.index("This Font Software is licensed under")
    (APP / "assets/licenses/heads-OFL.txt").write_text("\n".join(notes) + "\n\n" + license_text[start:], encoding="utf-8")


def owner(path: pathlib.Path, font: TTFont) -> str:
    """Whose the font is, and the name it keeps to itself: the first lines of its licence, else what the font says."""
    text = path.with_name("OFL.txt")
    if not text.is_file():
        return font["name"].getDebugName(0)
    return " ".join(text.read_text(encoding="utf-8").split("\n\n")[0].split())


def cap(font: TTFont) -> float:
    """How tall the capitals are, as a part of the type's size."""
    from fontTools.pens.boundsPen import BoundsPen
    glyphs = font.getGlyphSet()
    pen = BoundsPen(glyphs)
    glyphs[font.getBestCmap()[ord("H")]].draw(pen)
    return pen.bounds[3] / font["head"].unitsPerEm


if __name__ == "__main__":
    main(sys.argv[1])
