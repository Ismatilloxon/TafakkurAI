#!/usr/bin/env python3
"""Render Instagram ad videos (Reels 9:16 and Feed 4:5) for TafakkurAI.

Scenes are built with PIL from the same screenshots the App Store panels use,
then stitched with ffmpeg: slow Ken-Burns zoom per scene, crossfades between.
No audio track is written — add licensed audio (or leave silent with burned-in
captions) in Meta Ads Manager / the Instagram editor.

Input : marketing/appstore/screens/<slug>.png
Output: marketing/instagram/out/<reel-id>-1080x1920.mp4
        marketing/instagram/out/<reel-id>-1080x1350.mp4

Usage:
  python3 marketing/scripts/make_reels.py           # all reels
  python3 marketing/scripts/make_reels.py r1 r3     # only those
"""

from __future__ import annotations

import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = Path(__file__).resolve().parents[2]
SCREENS = ROOT / "marketing" / "appstore" / "screens"
OUT = ROOT / "marketing" / "instagram" / "out"

W, H = 1080, 1920
FEED = (1080, 1350)
FPS = 30
XFADE = 0.4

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
        fallback = {"Bold": "/System/Library/Fonts/Supplemental/Arial Bold.ttf"}.get(
            weight, "/System/Library/Fonts/Supplemental/Arial.ttf")
        return ImageFont.truetype(fallback, size)


# reel id -> (title, [ (seconds, headline, subline, screenshot slug or None) ])
REELS: dict[str, tuple[str, list[tuple[float, str, str, str | None]]]] = {
    "r1": ("Hook: qulf ekrani", [
        (2.0, "Kuningiz\nqayerdan\nboshlanadi?", "", None),
        (3.0, "Qulf ekranida\nnamoz vaqti", "Ilovani ochmasdan.", "widgets"),
        (3.0, "Zikr seansi\ndavom etadi", "Jonli faoliyat Dynamic Island’da.", "live-activity"),
        (2.5, "TafakkurAI", "Bepul yuklab oling", None),
    ]),
    "r2": ("Muammo → yechim", [
        (2.0, "Niyat qilasiz.\nErtaga unutasiz.", "", None),
        (3.0, "Har bir amal\nbir marta\nyoziladi", "Odat, reja va daraja — birga.", "habits"),
        (3.0, "Muvozanat\noltita o‘lchovda", "Faqat haqiqiy ma’lumotdan.", "balance"),
        (2.5, "TafakkurAI", "App Store’da", None),
    ]),
    "r3": ("Qur’on + hifz", [
        (2.0, "Surani\nboshlang", "", None),
        (3.0, "Hifz, tarjima\nva zikr", "O‘qiganingiz rejangizga tushadi.", "quran"),
        (3.0, "Test o‘zi\nhosil bo‘ladi", "Aynan o‘qigan bo‘limingizdan.", "learn"),
        (2.5, "TafakkurAI", "Bepul yuklab oling", None),
    ]),
    "r4": ("Maxfiylik", [
        (2.5, "Ibodatingiz —\nsizniki", "", None),
        (3.0, "Kundalik va\nshukronalik", "Ma’lumot qurilmangizda qoladi.", "journal"),
        (3.0, "Murabbiy\nmanbasini\nko‘rsatadi", "To‘qima javob yo‘q.", "coach"),
        (2.5, "TafakkurAI", "App Store’da", None),
    ]),
    "r5": ("30 kun", [
        (2.0, "30 kun.\nBitta odat.", "", None),
        (3.0, "Ketma-ketlik", "Har kuni bitta kichik qadam.", "progression"),
        (3.0, "Butun kuningiz\nbitta ekranda", "Bugun — namoz, odat, tafakkur.", "today"),
        (2.5, "TafakkurAI", "Bugun boshlang", None),
    ]),
}


def gradient(size: tuple[int, int]) -> Image.Image:
    w, h = size
    base = Image.new("RGB", size)
    px = base.load()
    for y in range(h):
        t = y / (h - 1)
        if t < 0.55:
            k = t / 0.55
            c = tuple(int(BG_TOP[i] + (BG_MID[i] - BG_TOP[i]) * k) for i in range(3))
        else:
            k = (t - 0.55) / 0.45
            c = tuple(int(BG_MID[i] + (BG_BOT[i] - BG_MID[i]) * k) for i in range(3))
        for x in range(w):
            px[x, y] = c
    glow = Image.new("RGB", size, (0, 0, 0))
    ImageDraw.Draw(glow).ellipse([-w * 0.3, -h * 0.2, w * 1.3, h * 0.5], fill=(92, 44, 150))
    return Image.blend(base, glow.filter(ImageFilter.GaussianBlur(160)), 0.35)


def rounded(img: Image.Image, radius: int) -> Image.Image:
    mask = Image.new("L", img.size, 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, *img.size], radius, fill=255)
    out = img.convert("RGBA")
    out.putalpha(mask)
    return out


def scene(headline: str, sub: str, slug: str | None, size: tuple[int, int]) -> Image.Image:
    w, h = size
    img = gradient(size).convert("RGBA")
    d = ImageDraw.Draw(img)

    shot_path = SCREENS / f"{slug}.png" if slug else None
    has_shot = bool(shot_path and shot_path.exists())

    if has_shot:
        head_size = int(w * 0.082)
        sub_size = int(w * 0.040)
        y = int(h * 0.09)
    else:
        head_size = int(w * 0.115)
        sub_size = int(w * 0.046)
        y = int(h * 0.30)

    for line in headline.split("\n"):
        d.text((int(w * 0.09), y), line, font=font(head_size, "Bold"), fill=TEXT)
        y += int(head_size * 1.18)
    if sub:
        y += int(head_size * 0.25)
        d.text((int(w * 0.09), y), sub, font=font(sub_size), fill=MUTED)

    if has_shot:
        top = int(h * 0.40)
        max_h = h - top - int(h * 0.04)
        shot = Image.open(shot_path).convert("RGB")
        scale = min((w * 0.62) / shot.width, max_h / shot.height)
        shot = shot.resize((int(shot.width * scale), int(shot.height * scale)), Image.LANCZOS)
        dev = rounded(shot, 48)
        fx = (w - dev.width) // 2
        shadow = Image.new("RGBA", size, (0, 0, 0, 0))
        ImageDraw.Draw(shadow).rounded_rectangle(
            [fx - 10, top - 10, fx + dev.width + 10, top + dev.height + 10], 54, fill=(0, 0, 0, 160))
        img = Image.alpha_composite(img, shadow.filter(ImageFilter.GaussianBlur(28)))
        img.paste(dev, (fx, top), dev)
    elif slug is None:
        d.rounded_rectangle([int(w * 0.09), int(h * 0.74), int(w * 0.09) + int(w * 0.46),
                             int(h * 0.74) + int(w * 0.125)], int(w * 0.063), fill=ACCENT)
        d.text((int(w * 0.09) + int(w * 0.055), int(h * 0.74) + int(w * 0.036)),
               "App Store", font=font(int(w * 0.047), "Bold"), fill=(24, 12, 40))

    return img.convert("RGB")


def render(reel_id: str, size: tuple[int, int], tag: str) -> Path:
    title, scenes = REELS[reel_id]
    OUT.mkdir(parents=True, exist_ok=True)
    tmp = Path(tempfile.mkdtemp(prefix=f"reel-{reel_id}-"))
    try:
        inputs: list[str] = []
        for i, (dur, head, sub, slug) in enumerate(scenes):
            p = tmp / f"s{i}.png"
            scene(head, sub, slug, size).save(p)
            inputs += ["-loop", "1", "-t", f"{dur + XFADE:.2f}", "-i", str(p)]

        w, h = size
        chains: list[str] = []
        for i, (dur, *_rest) in enumerate(scenes):
            # slow push-in; keep output size fixed
            chains.append(
                f"[{i}:v]scale={w*2}:{h*2},zoompan=z='min(zoom+0.0006,1.08)'"
                f":d={int((dur + XFADE) * FPS)}:s={w}x{h}:fps={FPS},setsar=1[v{i}]")

        last = "v0"
        offset = scenes[0][0]
        for i in range(1, len(scenes)):
            out = f"x{i}"
            chains.append(
                f"[{last}][v{i}]xfade=transition=fade:duration={XFADE}:offset={offset:.2f}[{out}]")
            last = out
            offset += scenes[i][0]

        out_path = OUT / f"{reel_id}-{tag}.mp4"
        cmd = ["ffmpeg", "-y", *inputs, "-filter_complex", ";".join(chains),
               "-map", f"[{last}]", "-c:v", "libx264", "-profile:v", "high", "-pix_fmt", "yuv420p",
               "-r", str(FPS), "-crf", "19", "-movflags", "+faststart", str(out_path)]
        subprocess.run(cmd, check=True, capture_output=True)
        return out_path
    finally:
        shutil.rmtree(tmp, ignore_errors=True)


def main() -> None:
    wanted = set(sys.argv[1:]) or set(REELS)
    for rid in REELS:
        if rid not in wanted:
            continue
        for size, tag in ((( W, H), "1080x1920"), (FEED, "1080x1350")):
            p = render(rid, size, tag)
            print(f"{p.relative_to(ROOT)}  ({REELS[rid][0]})")


if __name__ == "__main__":
    main()
