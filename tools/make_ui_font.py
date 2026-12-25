#!/usr/bin/env python3
"""Makes the letters of SB-Rat's screens out of Nunito's variable font (SIL Open Font License) and the symbols SkyBlock
uses (stars, hearts, arrows...), which Nunito doesn't have, out of DejaVu Sans Bold.

    pip install fonttools brotli
    python3 tools/make_ui_font.py path/to/Nunito[wght].ttf path/to/DejaVuSans-Bold.ttf

Two weights go into the jar, plus a font file per text style and GUI scale (assets/sbrat/font/ui). Minecraft draws a
letter at size x oversample pixels, so each scale gets a whole number of pixels for which the x-height (0.484 of the size)
lands almost exactly on a pixel line. That is what keeps small text crisp.
"""
import json
import sys
from pathlib import Path

from fontTools.subset import Options, Subsetter
from fontTools.ttLib import TTFont, newTable
from fontTools.ttLib.tables.ttProgram import Program
from fontTools.varLib.instancer import instantiateVariableFont

FONTS = Path(__file__).resolve().parent.parent / "src/main/resources/assets/sbrat/font"

# style: (weight file, letter size in screen pixels at GUI scales 1 to 6)
STYLES = {
	"text": ("nunito_ui.ttf", (10, 17, 25, 33, 41, 50)),
	"bold": ("nunito_ui_bold.ttf", (10, 17, 25, 33, 41, 50)),
	"small": ("nunito_ui.ttf", (9, 15, 21, 29, 35, 43)),
	"title": ("nunito_ui_bold.ttf", (14, 25, 37, 50, 62, 74)),
}
WEIGHTS = {"nunito_ui.ttf": 650, "nunito_ui_bold.ttf": 800}
SPACE = 0.26
SYMBOLS = [*range(0x2190, 0x2500), *range(0x25A0, 0x2800), *range(0x2900, 0x2C00)]  # no line drawing or braille
SYMBOL_SIZE = 1.06  # DejaVu draws them a bit small next to Nunito's letters


def instance(source: str, weight: int, out: Path) -> None:
	font = instantiateVariableFont(TTFont(source), {"wght": weight})
	font.flavor = None
	finish(font, out)


def symbols(source: str, out: Path) -> None:
	font = TTFont(source)
	options = Options()
	options.hinting = False
	options.notdef_outline = False
	options.name_IDs = []
	subset = Subsetter(options)
	subset.populate(unicodes=SYMBOLS)
	subset.subset(font)
	# DejaVu's license asks for another name on a changed font.
	for id, name in ((1, "SB-Rat Symbols"), (2, "Regular"), (4, "SB-Rat Symbols"), (6, "SBRatSymbols")):
		font["name"].setName(name, id, 3, 1, 0x409)
	finish(font, out)


def finish(font: TTFont, out: Path) -> None:
	for table in ("GPOS", "GSUB", "GDEF", "STAT", "gasp"):
		if table in font:
			del font[table]
	# A font without any instructions gets "auto-hinted" by FreeType, which makes the strokes thinner and uneven at
	# these sizes. This program does nothing, but it's enough to be left alone.
	nothing = Program()
	nothing.fromBytecode(bytes.fromhex("b801ff85b0048db00021"))
	if "prep" not in font:
		font["prep"] = newTable("prep")
	font["prep"].program = nothing
	font["maxp"].maxStackElements = max(256, font["maxp"].maxStackElements)
	font.save(out)


def main() -> None:
	for name, weight in WEIGHTS.items():
		instance(sys.argv[1], weight, FONTS / name)
	symbols(sys.argv[2], FONTS / "symbols.ttf")
	for style, (file, sizes) in STYLES.items():
		for scale, pixels in enumerate(sizes, 1):
			providers = [
				{"type": "space", "advances": {" ": round(max(2, round(pixels * SPACE)) / scale, 4), "\u200c": 0}},
				{"type": "ttf", "file": f"sbrat:{file}", "shift": [0, 0], "size": round(pixels / scale, 4), "oversample": scale},
				{"type": "ttf", "file": "sbrat:symbols.ttf", "shift": [0, 0], "size": round(round(pixels * SYMBOL_SIZE) / scale, 4), "oversample": scale},
				{"type": "reference", "id": "minecraft:default"},
			]
			(FONTS / "ui" / f"{style}_{scale}.json").write_text(json.dumps({"providers": providers}, indent=2) + "\n")


if __name__ == "__main__":
	main()
