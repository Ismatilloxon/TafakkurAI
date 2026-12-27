#!/usr/bin/env python3
"""Render App Store preview images for TafakkurAI.

Input : marketing/appstore/screens/<slug>.png   (real device/simulator captures)
Output: marketing/appstore/out/<nn>-<slug>-<size>.png

Sizes rendered (Apple, iPhone):
  6.9" -> 1320 x 2868   (primary upload set)
  6.5" -> 1242 x 2688   (legacy slot, downscaled from the 6.9" render)

Usage:
  python3 marketing/scripts/make_previews.py            # all panels
  python3 marketing/scripts/make_previews.py 01 05      # only those panels
"""

from __future__ import annotations

import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = Path(__file__).resolve().parents[2]
SCREENS = ROOT / "marketing" / "appstore" / "screens"
OUT = ROOT / "marketing" / "appstore" / "out"

W, H = 1320, 2868
LEGACY = (1242, 2688)

BG_TOP = (28, 14, 48)
BG_MID = (58, 26, 92)
BG_BOT = (10, 6, 20)
ACCENT = (190, 140, 255)
TEXT = (255, 255, 255)
MUTED = (198, 186, 220)

SF = "/System/Library/Fonts/SFNS.ttf"


def font(size: int, weight: str = "Regular") -> ImageFont.FreeTypeFont:
    try:
        f = ImageFont.truetype(SF, size)
        f.set_variation_by_name(weight)
        return f
    except Exception:
        fallback = {
            "Bold": "/System/Library/Fonts/Supplemental/Arial Bold.ttf",
            "Heavy": "/System/Library/Fonts/Supplemental/Arial Black.ttf",
        }.get(weight, "/System/Library/Fonts/Supplemental/Arial.ttf")
        return ImageFont.truetype(fallback, size)


# (slug, overline, headline, subhead)
# Store order: strongest connected story first, breadth after. Apostrophes match the
# app's uz-Latn catalog (U+02BB for oʻ/gʻ, U+2019 for tutuq belgisi).
PANELS = [
    ("today", "BUGUN",
     "Butun kuningiz\nbitta ekranda",
     "Namoz, odat, taʼlim va rejalaringiz —\nhammasi bitta oqimda."),
    ("quran", "QURʼON VA ZIKR",
     "Oʻqing, yodlang,\nzikr qiling",
     "Mushaf, hifz va sura testlari.\nBoshlagan surangiz maqsadga ulanadi."),
    ("live-activity", "JONLI FAOLIYAT",
     "Seansingiz\nqulf ekranida",
     "Zikr yoki tafakkur seansi Dynamic Island\nva qulf ekranida davom etadi."),
    ("habits", "ODATLAR",
     "Ketma-ketlikni\nuzmang",
     "Takrorlanuvchi niyatlar odatga aylanadi,\nbajarilgani avtomatik belgilanadi."),
    ("learn", "TAʼLIM",
     "Oʻrganganingiz\nesda qoladi",
     "Kartochka va testlar siz oʻqigan\naynan shu boʻlimdan hosil boʻladi."),
    ("balance", "MUVOZANAT",
     "Hayotingiz\noltita oʻlchovda",
     "Ruhiy, jismoniy, ijtimoiy, taʼlimiy,\nmoliyaviy va mahsuldorlik."),
    ("progression", "DARAJA VA XP",
     "Har bir amal\nhisobga olinadi",
     "XP, daraja va ketma-ketlik —\nhar bir amal uchun bir marta."),
    ("journal", "TAFAKKUR VA SHUKRONALIK",
     "Fikrlaringizga\nshaxsiy makon",
     "Kundalik, shukronalik va saboqlar\nbir joyda."),
    ("coach", "MURABBIY",
     "Maslahat sizning\nmaʼlumotingizdan",
     "Har bir tavsiya manbasini koʻrsatadi."),
    ("widgets", "VIDJETLAR",
     "Qulf ekranidan\nboshlang",
     "Namoz vaqti, oyat va hadis —\nilovani ochmasdan."),
]

# Slugs whose screens/<slug>.png is known to be a real device capture. Anything else is
# rendered with a visible "NOT A REAL CAPTURE" banner so mockups from render_screens.py
# can never be mistaken for upload-ready panels.
REAL_CAPTURES = {"live-activity", "widgets"}

TEXT_X = 96
TEXT_MAX_W = W - 2 * TEXT_X


def fit_font(lines: list[str], size: int, weight: str, min_size: int) -> ImageFont.FreeTypeFont:
    """Largest font <= size at which every line fits TEXT_MAX_W."""
    probe = ImageDraw.Draw(Image.new("RGB", (1, 1)))
    while size > min_size:
        f = font(size, weight)
        if all(probe.textlength(ln, font=f) <= TEXT_MAX_W for ln in lines):
            return f
        size -= 4
    return font(min_size, weight)


def gradient() -> Image.Image:
    base = Image.new("RGB", (W, H))
    px = base.load()
    for y in range(H):
        t = y / (H - 1)
        if t < 0.55:
            k = t / 0.55
            c = tuple(int(BG_TOP[i] + (BG_MID[i] - BG_TOP[i]) * k) for i in range(3))
        else:
            k = (t - 0.55) / 0.45
            c = tuple(int(BG_MID[i] + (BG_BOT[i] - BG_MID[i]) * k) for i in range(3))
        for x in range(W):
            px[x, y] = c

    glow = Image.new("RGB", (W, H), (0, 0, 0))
    g = ImageDraw.Draw(glow)
    g.ellipse([-W * 0.3, -H * 0.12, W * 1.3, H * 0.52], fill=(92, 44, 150))
    glow = glow.filter(ImageFilter.GaussianBlur(220))
    return Image.blend(base, Image.blend(base, glow, 0.45), 0.9)


def rounded(img: Image.Image, radius: int) -> Image.Image:
    mask = Image.new("L", img.size, 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, img.size[0], img.size[1]], radius, fill=255)
    out = img.convert("RGBA")
    out.putalpha(mask)
    return out


def draw_panel(idx: int, slug: str, overline: str, headline: str, sub: str) -> Path | None:
    shot_path = SCREENS / f"{slug}.png"
    canvas = gradient().convert("RGBA")
    d = ImageDraw.Draw(canvas)

    y = 190
    d.text((TEXT_X, y), overline, font=font(40, "Bold"), fill=ACCENT)
    y += 92
    head_lines = headline.split("\n")
    hf = fit_font(head_lines, 104, "Bold", 72)
    step = int(hf.size * 1.19)
    for line in head_lines:
        d.text((TEXT_X, y), line, font=hf, fill=TEXT)
        y += step
    y += 26
    sub_lines = sub.split("\n")
    sf = fit_font(sub_lines, 46, "Regular", 36)
    for line in sub_lines:
        d.text((TEXT_X, y), line, font=sf, fill=MUTED)
        y += int(sf.size * 1.35)

    top = 860
    dev_w = 1000
    frame_pad = 14

    max_h = H - top - 70
    if shot_path.exists():
        shot = Image.open(shot_path).convert("RGB")
        scale = min(dev_w / shot.width, max_h / shot.height)
        dev_w = int(shot.width * scale)
        shot = shot.resize((dev_w, int(shot.height * scale)), Image.LANCZOS)
        dev = rounded(shot, 72)
    else:
        ph = Image.new("RGB", (dev_w, max_h), (24, 16, 40))
        pd = ImageDraw.Draw(ph)
        pd.text((60, 60), f"MISSING SCREENSHOT\n{slug}.png", font=font(44, "Bold"), fill=(150, 130, 180))
        dev = rounded(ph, 72)

    fx = (W - dev_w) // 2
    shadow = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
    ImageDraw.Draw(shadow).rounded_rectangle(
        [fx - frame_pad, top - frame_pad, fx + dev_w + frame_pad, top + dev.height + frame_pad],
        76, fill=(0, 0, 0, 170))
    canvas = Image.alpha_composite(canvas, shadow.filter(ImageFilter.GaussianBlur(40)))

    bezel = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
    ImageDraw.Draw(bezel).rounded_rectangle(
        [fx - frame_pad, top - frame_pad, fx + dev_w + frame_pad, top + dev.height + frame_pad],
        80, fill=(255, 255, 255, 36), outline=(255, 255, 255, 90), width=3)
    canvas = Image.alpha_composite(canvas, bezel)
    canvas.paste(dev, (fx, top), dev)

    if shot_path.exists() and slug not in REAL_CAPTURES:
        bd = ImageDraw.Draw(canvas)
        bd.rectangle([0, H - 120, W, H], fill=(200, 30, 50, 255))
        bd.text((W // 2, H - 60), f"NOT A REAL CAPTURE: replace screens/{slug}.png",
                font=font(40, "Bold"), fill=TEXT, anchor="mm")

    OUT.mkdir(parents=True, exist_ok=True)
    out69 = OUT / f"{idx:02d}-{slug}-1320x2868.png"
    canvas.convert("RGB").save(out69, "PNG")
    save_legacy(canvas.convert("RGB"), OUT / f"{idx:02d}-{slug}-1242x2688.png")
    return out69


def save_legacy(img: Image.Image, path: Path) -> None:
    """Scale to the 6.5" height without distorting, then edge-pad to 1242 wide.

    1320x2868 and 1242x2688 differ in aspect, so a direct resize stretched panels ~0.4%.
    """
    lw, lh = LEGACY
    sw = round(img.width * lh / img.height)
    scaled = img.resize((sw, lh), Image.LANCZOS)
    out = Image.new("RGB", LEGACY)
    left = (lw - sw) // 2
    out.paste(scaled, (left, 0))
    if left > 0:
        out.paste(scaled.crop((0, 0, 1, lh)).resize((left, lh)), (0, 0))
    right = lw - sw - left
    if right > 0:
        out.paste(scaled.crop((sw - 1, 0, sw, lh)).resize((right, lh)), (left + sw, 0))
    out.save(path, "PNG")


def main() -> None:
    wanted = set(sys.argv[1:])
    for i, (slug, over, head, sub) in enumerate(PANELS, start=1):
        if wanted and f"{i:02d}" not in wanted and slug not in wanted:
            continue
        p = draw_panel(i, slug, over, head, sub)
        if not (SCREENS / f"{slug}.png").exists():
            missing = "   <-- NO SCREENSHOT"
        elif slug not in REAL_CAPTURES:
            missing = "   <-- NOT A REAL CAPTURE"
        else:
            missing = ""
        print(f"{p.name}{missing}")


if __name__ == "__main__":
    main()
