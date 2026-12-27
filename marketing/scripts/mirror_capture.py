#!/usr/bin/env python3
"""Turn two iPhone Mirroring capture tiles into one clean screen capture.

The iPhone Mirroring window is captured as a top and a bottom half (each at the display's
full pixel density) because one capture of the whole window is downscaled. This script:

  1. stacks the two tiles,
  2. crops to the phone screen (the window's transparent margin comes out white),
  3. blanks the status bar band (real clock, carrier, battery, Focus icon and the Dynamic
     Island) with the colour directly below it, so no fake status bar is drawn,
  4. paints the white outside the screen's rounded corners black.

Usage:
  python3 marketing/scripts/mirror_capture.py TOP.jpg BOTTOM.jpg OUT.png
"""

from __future__ import annotations

import sys
from pathlib import Path

from PIL import Image, ImageDraw

STATUS_BAND_PX = 128  # status bar + Dynamic Island at this capture scale (918 px wide screen)
CORNER_BOX = 170


def screen_bounds(img: Image.Image) -> tuple[int, int, int, int]:
    """Bounding box of the phone screen: everything that is not the white window margin."""
    w, h = img.size
    px = img.load()

    def is_margin(x: int, y: int) -> bool:
        r, g, b = px[x, y]
        return r > 245 and g > 245 and b > 245

    mid_y, mid_x = h // 2, w // 2
    left = next(x for x in range(w) if not is_margin(x, mid_y))
    right = next(x for x in range(w - 1, -1, -1) if not is_margin(x, mid_y))
    top = next(y for y in range(h) if not is_margin(mid_x, y))
    bottom = next(y for y in range(h - 1, -1, -1) if not is_margin(mid_x, y))
    return left, top, right + 1, bottom + 1


def blank_status_band(img: Image.Image, band: int) -> None:
    """Fill the top band column by column with the median colour of the rows just below it."""
    w, _ = img.size
    px = img.load()
    for x in range(w):
        samples = sorted(px[x, y] for y in range(band, band + 7))
        colour = samples[len(samples) // 2]
        for y in range(band):
            px[x, y] = colour


def black_corners(img: Image.Image) -> None:
    w, h = img.size
    for cx, cy in ((0, 0), (w - CORNER_BOX, 0), (0, h - CORNER_BOX), (w - CORNER_BOX, h - CORNER_BOX)):
        box = img.crop((cx, cy, cx + CORNER_BOX, cy + CORNER_BOX))
        seed = (0 if cx == 0 else CORNER_BOX - 1, 0 if cy == 0 else CORNER_BOX - 1)
        ImageDraw.floodfill(box, seed, (0, 0, 0), thresh=60)
        img.paste(box, (cx, cy))


def main() -> int:
    if len(sys.argv) != 4:
        print(__doc__)
        return 2
    top, bottom = (Image.open(p).convert("RGB") for p in sys.argv[1:3])
    if top.width != bottom.width:
        raise SystemExit(f"tile widths differ: {top.width} vs {bottom.width}")
    stacked = Image.new("RGB", (top.width, top.height + bottom.height))
    stacked.paste(top, (0, 0))
    stacked.paste(bottom, (0, top.height))
    screen = stacked.crop(screen_bounds(stacked))
    blank_status_band(screen, STATUS_BAND_PX)
    black_corners(screen)
    out = Path(sys.argv[3])
    out.parent.mkdir(parents=True, exist_ok=True)
    screen.save(out, optimize=True)
    print(f"{out}  {screen.width}x{screen.height}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
