#!/usr/bin/env python3
"""Draws the pictures SB-Rat's screens are made of: rounded corners, the window's shadow and the icons.

    pip install pillow resvg-py
    python3 tools/make_ui_art.py

Everything is white with only an alpha channel, and gets its color in game (com.sbrat.core.Shapes and Icon). There is
one sheet per GUI scale, so every edge is smooth and sits exactly on the screen's pixels.

Icons: art/icons/<name>.svg on a 16x16 grid. The shapes in <g id="base"> are drawn in the text color, the ones in
<g id="accent"> in the theme's accent, with a thin gap cut out of the base around them. To add one, draw the svg, add its
name to core/Icon.java and run this again.
"""
import io
import re
from pathlib import Path

import resvg_py
from PIL import Image, ImageChops, ImageDraw, ImageFilter

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "src/main/resources/assets/sbrat/textures/gui/ui"
SCALES = range(1, 7)

# Keep in step with Shapes.java: diameters in GUI pixels, left to right
SIZES = (2, 3, 4, 5, 6, 7, 8, 9, 10, 12, 14, 16)
SLOT = 17
SLOT_ROUND = 4
GAP = 2
# Keep in step with Icon.java
ICON_SIZES = (10, 16, 20, 30, 32, 40, 48, 50, 60, 64, 80, 96)
ICON_COLUMNS = 16
SHADOW = 96
# Icons are drawn this big first
BIG = 480

SMOOTH = '{\n  "texture": {\n    "blur": true,\n    "clamp": true\n  }\n}\n'


def save(alpha: Image.Image, name: str) -> None:
	white = Image.new("L", alpha.size, 255)
	Image.merge("LA", (white, alpha)).save(OUT / f"{name}.png", optimize=True)
	(OUT / f"{name}.png.mcmeta").write_text(SMOOTH)


def disc(size: int, line: int = 0) -> Image.Image:
	"""A circle, or a ring when {line} pixels are given."""
	ss = 16
	im = Image.new("L", (size * ss, size * ss), 0)
	d = ImageDraw.Draw(im)
	d.ellipse((0, 0, size * ss - 1, size * ss - 1), fill=255)
	if line and size > 2 * line:
		d.ellipse((line * ss, line * ss, (size - line) * ss - 1, (size - line) * ss - 1), fill=0)
	return im.resize((size, size), Image.BOX)


def thin(scale: int) -> int:
	return max(1, scale // 2)


def shapes(scale: int) -> None:
	"""Three rows of circles (filled, thin ring, thick ring), then an item slot."""
	row = max(SIZES) * scale + GAP
	width = sum(s * scale + GAP for s in SIZES)
	slot = SLOT * scale
	sheet = Image.new("L", (width, row * 3 + slot), 0)
	x = 0
	for size in SIZES:
		for i, line in enumerate((0, thin(scale), scale)):
			sheet.paste(disc(size * scale, line), (x, row * i))
		x += size * scale + GAP
	big = Image.new("L", (slot * 8, slot * 8), 0)
	ImageDraw.Draw(big).rounded_rectangle((0, 0, slot * 8 - 1, slot * 8 - 1), SLOT_ROUND * scale * 4, fill=255)
	sheet.paste(big.resize((slot, slot), Image.BOX), (0, row * 3))
	save(sheet, f"shapes_{scale}")


def shadow() -> None:
	"""A soft shadow: a blurred box, cut in nine and stretched around the window."""
	im = Image.new("L", (SHADOW * 2, SHADOW * 2), 0)
	ImageDraw.Draw(im).rounded_rectangle((28, 28, SHADOW * 2 - 29, SHADOW * 2 - 29), 16, fill=255)
	save(im.filter(ImageFilter.GaussianBlur(11)), "shadow")


def render(svg: str, size: int) -> Image.Image:
	png = resvg_py.svg_to_bytes(svg_string=svg, width=size, height=size)
	return Image.open(io.BytesIO(bytes(png))).convert("RGBA").getchannel("A")


def grown(mask: Image.Image, by: int) -> Image.Image:
	for i in range(by):
		if i % 2 == 0:
			mask = mask.filter(ImageFilter.MaxFilter(3))
			continue
		out = mask
		for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
			out = ImageChops.lighter(out, ImageChops.offset(mask, dx, dy))
		mask = out
	return mask


def icon(name: str) -> tuple[Image.Image, Image.Image]:
	"""The base and the accent of an icon, big."""
	svg = (ROOT / f"art/icons/{name}.svg").read_text()
	base = render(re.sub(r'<g id="accent">.*?</g>\s*(?=</svg>)', "", svg, flags=re.S), BIG)
	accent = render(re.sub(r'<g id="base">.*?</g>\s*(?=<g id="accent">|</svg>)', "", svg, flags=re.S), BIG)
	return ImageChops.multiply(base, ImageChops.invert(grown(accent, round(BIG / 16 * 0.75)))), accent


def icons() -> None:
	"""For each size a sheet: all the bases in rows of 16, then all the accents the same way."""
	java = (ROOT / "src/main/java/com/sbrat/core/Icon.java").read_text()
	names = re.findall(r"\b[A-Z_]+\b", re.search(r"enum Icon \{(.*?);", java, re.S).group(1))
	rows = -(-len(names) // ICON_COLUMNS)
	drawn = [icon(name.lower()) for name in names]
	for size in ICON_SIZES:
		cell = size + GAP
		sheet = Image.new("L", (ICON_COLUMNS * cell, rows * 2 * cell), 0)
		for i, (base, accent) in enumerate(drawn):
			x, y = i % ICON_COLUMNS * cell, i // ICON_COLUMNS * cell
			sheet.paste(base.resize((size, size), Image.BOX), (x, y))
			sheet.paste(accent.resize((size, size), Image.BOX), (x, y + rows * cell))
		save(sheet, f"icons_{size}")
	print(f"{len(names)} icons, {rows} rows")


if __name__ == "__main__":
	OUT.mkdir(parents=True, exist_ok=True)
	for s in SCALES:
		shapes(s)
	shadow()
	icons()
