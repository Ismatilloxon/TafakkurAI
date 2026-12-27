#!/usr/bin/env python3
"""Clean a real Lock Screen screenshot for the store panels.

Removes the status-bar items (carrier, signal, battery, Control Center grabber) by
interpolating the wallpaper across each item, so no carrier name or battery level ships
in marketing art. The widgets and the Live Activity stay exactly as the phone drew them.

Usage:
  python3 marketing/scripts/prepare_lockscreen.py PHOTO OUT.png

Put the result at marketing/store/captures/<locale>/lockscreen.png for one language, or
at marketing/store/captures/shared/lockscreen.png as the fallback for every language.
"""

from __future__ import annotations

import sys

import numpy as np
from PIL import Image

BAND = 0.068       # status bar height as a share of the screenshot height (above the date)
THRESHOLD = 60     # summed RGB distance from the row's median that marks a status-bar item
GAP = 0.04         # items closer than this share of the width are cleaned as one block


def clean(img: Image.Image) -> tuple[Image.Image, list[tuple[int, int, int, int]]]:
    rgb = np.asarray(img.convert("RGB")).astype(np.float32)
    h, w, _ = rgb.shape
    band = int(h * BAND)
    top = rgb[:band]
    mask = np.abs(top - np.median(top, axis=1, keepdims=True)).sum(axis=2) > THRESHOLD

    runs: list[list[int]] = []
    for x in np.where(mask.any(axis=0))[0]:
        if runs and x - runs[-1][1] <= w * GAP:
            runs[-1][1] = int(x)
        else:
            runs.append([int(x), int(x)])

    pad = max(4, w // 150)
    boxes = []
    for x0, x1 in runs:
        if x0 <= w * 0.02 or x1 >= w * 0.98:
            continue  # wallpaper vignette at the screen edge, not a status-bar item
        rows = np.where(mask[:, x0:x1 + 1].any(axis=1))[0]
        y0, y1 = max(0, rows.min() - pad), min(band - 1, rows.max() + pad)
        x0, x1 = max(1, x0 - pad), min(w - 2, x1 + pad)
        left, right = rgb[y0:y1 + 1, x0 - 1], rgb[y0:y1 + 1, x1 + 1]
        t = np.linspace(0.0, 1.0, x1 - x0 + 1)[None, :, None]
        rgb[y0:y1 + 1, x0:x1 + 1] = left[:, None, :] * (1 - t) + right[:, None, :] * t
        boxes.append((int(x0), int(y0), int(x1), int(y1)))
    return Image.fromarray(rgb.clip(0, 255).astype(np.uint8)), boxes


def main() -> int:
    if len(sys.argv) != 3:
        print(__doc__)
        return 2
    out, boxes = clean(Image.open(sys.argv[1]))
    out.save(sys.argv[2])
    print(f"{sys.argv[2]}  {out.size[0]}x{out.size[1]}  cleaned {len(boxes)} status-bar area(s): {boxes}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
