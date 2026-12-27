#!/usr/bin/env python3
"""Compose App Store and Google Play screenshot panels from real app captures.

Inputs (all under marketing/store/):
  panels.json                     panel order, accents, platforms and captions per locale
  captures/<locale>/<slug>.png    real-device captures (mirror_capture.py, status bar blanked)
  captures/shared/<file>          a panel's "capture" fallback when a locale has no own file
                                  (the Lock Screen photo, prepare_lockscreen.py)

The UI is shared Compose Multiplatform code, so the Play set reuses the same captures;
only panels whose "platforms" include "android" go into it (Lock Screen, widgets and the
coach preview are iOS-only panels).

Outputs (marketing/store/out/<locale>/):
  appstore-iphone-6.3/NN-<slug>.png    1206x2622  "iPhone with Dynamic Island (medium)" - required slot
  appstore-iphone-6.9/NN-<slug>.png    1320x2868  "iPhone with Dynamic Island (large)" - optional slot
  play-phone/NN-<slug>.png             1440x2560  9:16 phone screenshots (Play allows 2-8)

Every output is RGB with no alpha. A panel whose capture is missing is skipped with a
warning instead of being faked, and the rest are numbered without gaps. Play captions are checked against Google's "taglines must
not take up more than 20% of the image" guideline.

Usage:
  python3 marketing/scripts/compose_store_panels.py                 # every locale
  python3 marketing/scripts/compose_store_panels.py --locale en     # one locale
  python3 marketing/scripts/compose_store_panels.py --only today,quran --preview /tmp/x
"""

from __future__ import annotations

import argparse
import json
import sys
from dataclasses import dataclass
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = Path(__file__).resolve().parents[2]
STORE = ROOT / "marketing" / "store"

SF = "/System/Library/Fonts/SFNS.ttf"
FALLBACK = "/System/Library/Fonts/Supplemental/Arial.ttf"

BG_TOP = (17, 17, 27)
BG_BOTTOM = (8, 8, 11)
WHITE = (245, 245, 248)
SUB = (178, 178, 194)
BEZEL = (28, 28, 34)
BEZEL_EDGE = (64, 64, 76)


@dataclass(frozen=True)
class Target:
    key: str
    platform: str  # ios | android
    size: tuple[int, int]
    subhead: bool  # Play keeps captions short to stay under the 20% tagline guideline


TARGETS = [
    Target("appstore-iphone-6.3", "ios", (1206, 2622), True),
    Target("appstore-iphone-6.9", "ios", (1320, 2868), True),
    Target("play-phone", "android", (1440, 2560), False),
]


def font(size: int, weight: str) -> ImageFont.FreeTypeFont:
    try:
        f = ImageFont.truetype(SF, size)
        f.set_variation_by_name(weight)
        return f
    except Exception:
        return ImageFont.truetype(FALLBACK, size)


def hex_rgb(value: str) -> tuple[int, int, int]:
    value = value.lstrip("#")
    return tuple(int(value[i:i + 2], 16) for i in (0, 2, 4))  # type: ignore[return-value]


# ---------------------------------------------------------------- text layout

def plain(text: str) -> str:
    return text.replace("{", "").replace("}", "")


def wrap(text: str, f: ImageFont.FreeTypeFont, max_width: int, max_lines: int) -> list[str] | None:
    """Explicit '\\n' wins; otherwise the most balanced split that fits max_width."""
    if "\n" in text:
        lines = text.split("\n")
        return lines if len(lines) <= max_lines and all(f.getlength(plain(l)) <= max_width for l in lines) else None
    words = text.split()
    best: list[str] | None = None
    best_score = None

    def search(start: int, remaining: int, acc: list[str]) -> None:
        nonlocal best, best_score
        if start == len(words):
            score = max(f.getlength(plain(l)) for l in acc)
            if best_score is None or len(acc) < len(best) or (len(acc) == len(best) and score < best_score):
                best, best_score = list(acc), score
            return
        if remaining == 0:
            return
        for end in range(start + 1, len(words) + 1):
            line = " ".join(words[start:end])
            if f.getlength(plain(line)) > max_width:
                break
            search(end, remaining - 1, acc + [line])

    search(0, max_lines, [])
    return best


def headline_lines(text: str, f: ImageFont.FreeTypeFont, max_width: int) -> list[str] | None:
    """Two lines, breaking before the accent part when it fits: 'Butun kuningiz / {bitta ekranda}'."""
    if "\n" not in text and "{" in text and not text.startswith("{"):
        i = text.index("{")
        first, second = text[:i].rstrip(), text[i:]
        if f.getlength(plain(first)) <= max_width and f.getlength(plain(second)) <= max_width:
            return [first, second]
    return wrap(text, f, max_width, 2)


def carry_accent(lines: list[str]) -> list[str]:
    """Close an accent span at a line break and reopen it on the next line."""
    out, carried = [], False
    for line in lines:
        line = "{" + line if carried else line
        carried = line.rfind("{") > line.rfind("}")
        out.append(line + "}" if carried else line)
    return out


def fit_size(text: str, weight: str, start: int, minimum: int, breaker) -> int:
    """Largest size, in 2 px steps, at which breaker(text, font) finds lines that fit."""
    size = start
    while size >= minimum:
        if breaker(text, font(size, weight)):
            return size
        size -= 2
    raise ValueError(f"caption does not fit even at {minimum}px: {text!r}")


def draw_rich(draw: ImageDraw.ImageDraw, x_center: float, y: float, line: str,
              f: ImageFont.FreeTypeFont, base: tuple, accent: tuple) -> None:
    """Draw one centred line; text inside {braces} uses the accent colour."""
    segments, cur, hl = [], "", False
    for ch in line:
        if ch in "{}":
            if cur:
                segments.append((cur, hl))
            cur, hl = "", ch == "{"
        else:
            cur += ch
    if cur:
        segments.append((cur, hl))
    width = sum(f.getlength(s) for s, _ in segments)
    x = x_center - width / 2
    for s, is_hl in segments:
        draw.text((x, y), s, font=f, fill=accent if is_hl else base)
        x += f.getlength(s)


def tracked_width(text: str, f: ImageFont.FreeTypeFont, tracking: float) -> float:
    return sum(f.getlength(c) for c in text) + tracking * (len(text) - 1)


def draw_tracked(draw: ImageDraw.ImageDraw, x_center: float, y: float, text: str,
                 f: ImageFont.FreeTypeFont, fill: tuple, tracking: float) -> None:
    x = x_center - tracked_width(text, f, tracking) / 2
    for c in text:
        draw.text((x, y), c, font=f, fill=fill)
        x += f.getlength(c) + tracking


# ---------------------------------------------------------------- artwork

def background(w: int, h: int, accent: tuple, glow_center: tuple[float, float]) -> Image.Image:
    grad = Image.linear_gradient("L").resize((w, h))
    img = Image.composite(Image.new("RGB", (w, h), BG_BOTTOM), Image.new("RGB", (w, h), BG_TOP), grad)
    # Accent glow behind the phone, and a fainter one under the caption.
    glow = Image.new("L", (w, h), 0)
    gd = ImageDraw.Draw(glow)
    cx, cy = glow_center
    rx, ry = w * 0.62, w * 0.72
    gd.ellipse([cx - rx, cy - ry, cx + rx, cy + ry], fill=120)
    gd.ellipse([w * 0.18, -w * 0.25, w * 0.82, w * 0.35], fill=46)
    glow = glow.filter(ImageFilter.GaussianBlur(w * 0.16))
    img = Image.composite(Image.new("RGB", (w, h), accent), img, glow.point(lambda v: int(v * 0.55)))
    # Concentric rings echo the app's prayer-ring / orb art; kept very faint.
    rings = Image.new("L", (w, h), 0)
    rd = ImageDraw.Draw(rings)
    for i, r in enumerate((0.46, 0.62, 0.80, 1.0)):
        rr = w * r
        rd.ellipse([cx - rr, cy - rr, cx + rr, cy + rr], outline=34 - i * 6, width=max(2, w // 600))
    rings = rings.filter(ImageFilter.GaussianBlur(1.2))
    return Image.composite(Image.new("RGB", (w, h), (230, 230, 255)), img, rings)


def rounded_mask(size: tuple[int, int], radius: int) -> Image.Image:
    scale = 3  # supersample for clean corners
    m = Image.new("L", (size[0] * scale, size[1] * scale), 0)
    ImageDraw.Draw(m).rounded_rectangle([0, 0, m.width - 1, m.height - 1], radius * scale, fill=255)
    return m.resize(size, Image.LANCZOS)


def framed(capture: Image.Image, screen_w: int) -> tuple[Image.Image, Image.Image]:
    """Return (phone RGBA, shadow L) for a capture scaled to screen_w. Neutral frame, no fake hardware."""
    screen_h = round(capture.height * screen_w / capture.width)
    screen = capture.convert("RGB").resize((screen_w, screen_h), Image.LANCZOS)
    radius = round(screen_w * 0.135)
    bezel = max(8, round(screen_w * 0.028))
    pw, ph = screen_w + 2 * bezel, screen_h + 2 * bezel
    phone = Image.new("RGBA", (pw, ph), (0, 0, 0, 0))
    body = Image.new("RGBA", (pw, ph), BEZEL + (255,))
    phone.paste(body, (0, 0), rounded_mask((pw, ph), radius + bezel))
    edge = Image.new("L", (pw, ph), 0)
    ImageDraw.Draw(edge).rounded_rectangle([1, 1, pw - 2, ph - 2], radius + bezel - 1, outline=255, width=max(2, bezel // 5))
    phone.paste(Image.new("RGBA", (pw, ph), BEZEL_EDGE + (255,)), (0, 0), edge)
    phone.paste(screen, (bezel, bezel), rounded_mask((screen_w, screen_h), radius))
    shadow = Image.new("L", (pw, ph), 0)
    ImageDraw.Draw(shadow).rounded_rectangle([0, 0, pw - 1, ph - 1], radius + bezel, fill=210)
    return phone, shadow


# ---------------------------------------------------------------- composition

EDGE_TRIM = 3  # px; mirroring captures keep a 1-2 px light line from the window on their edges


@dataclass
class Caption:
    eyebrow: str
    ef: ImageFont.FreeTypeFont
    tracking: float
    hf: ImageFont.FreeTypeFont
    hlines: list[str]
    sf: ImageFont.FreeTypeFont | None
    slines: list[str]
    text_top: int
    head_y: int
    head_lh: int
    sub_y: int
    sub_lh: int
    text_bottom: int


def set_type_sizes(target: Target, copies: list[dict]) -> tuple[int, int | None]:
    """One headline size and one subhead size for a whole set, so every panel matches."""
    w, _ = target.size
    text_w = w - 2 * round(w * 0.085)
    sub_w = round(text_w * 0.96)
    head = min(fit_size(c["headline"], "Bold", round(w * 0.088), round(w * 0.062),
                        lambda t, f: headline_lines(t, f, text_w)) for c in copies)
    subs = [c["sub"] for c in copies if target.subhead and c.get("sub")]
    sub = min((fit_size(s, "Regular", round(w * 0.039), round(w * 0.032),
                        lambda t, f: wrap(t, f, sub_w, 2)) for s in subs), default=None)
    return head, sub


def layout_caption(target: Target, copy: dict, head_size: int, sub_size: int | None) -> Caption:
    w, h = target.size
    text_w = w - 2 * round(w * 0.085)
    ef = font(round(w * 0.031), "Semibold")
    hf = font(head_size, "Bold")
    hlines = carry_accent(headline_lines(copy["headline"], hf, text_w))
    sub = copy.get("sub") if target.subhead and sub_size else None
    sf = font(sub_size, "Regular") if sub else None
    slines = carry_accent(wrap(sub, sf, round(text_w * 0.96), 2)) if sub else []

    text_top = y = round(h * 0.052)
    y += ef.getbbox("ÅgЁ")[3] + round(w * 0.028)
    head_lh = round(hf.size * 1.1)
    head_y = y
    y += head_lh * len(hlines)
    sub_y = sub_lh = 0
    if slines:
        y += round(w * 0.022)
        sub_lh = round(sf.size * 1.32)
        sub_y = y
        y += sub_lh * len(slines)
    return Caption(copy["eyebrow"].upper(), ef, w * 0.0042, hf, hlines, sf, slines,
                   text_top, head_y, head_lh, sub_y, sub_lh, y)


def compose(target: Target, capture: Image.Image, cap: Caption, phone_top: int,
            accent: tuple) -> tuple[Image.Image, float]:
    """phone_top is shared by the whole set (its deepest caption), so the phones line up."""
    w, h = target.size
    capture = capture.crop((EDGE_TRIM, EDGE_TRIM, capture.width - EDGE_TRIM, capture.height - EDGE_TRIM))

    # Phone: as large as the space below the caption allows, full screen visible.
    gap = round(h * 0.034)
    bottom_margin = round(h * 0.045)
    avail_h = h - (phone_top + gap) - bottom_margin
    ratio = capture.height / capture.width
    screen_w = min(round(w * 0.80), int((avail_h / (1 + 0.056)) / ratio))
    phone, shadow = framed(capture, screen_w)
    px = (w - phone.width) // 2
    py = phone_top + gap + max(0, (avail_h - phone.height) // 2)

    img = background(w, h, accent, (w / 2, py + phone.height * 0.45))
    sh = Image.new("L", (w, h), 0)
    sh.paste(shadow, (px, py + round(h * 0.012)))
    sh = sh.filter(ImageFilter.GaussianBlur(w * 0.035))
    img = Image.composite(Image.new("RGB", (w, h), (0, 0, 0)), img, sh.point(lambda v: int(v * 0.75)))
    img.paste(phone, (px, py), phone)

    d = ImageDraw.Draw(img)
    draw_tracked(d, w / 2, cap.text_top, cap.eyebrow, cap.ef, accent, cap.tracking)
    for i, line in enumerate(cap.hlines):
        draw_rich(d, w / 2, cap.head_y + i * cap.head_lh, line, cap.hf, WHITE, accent)
    for i, line in enumerate(cap.slines):
        draw_rich(d, w / 2, cap.sub_y + i * cap.sub_lh, line, cap.sf, SUB, accent)

    widest = max([tracked_width(cap.eyebrow, cap.ef, cap.tracking)]
                 + [cap.hf.getlength(plain(l)) for l in cap.hlines]
                 + [cap.sf.getlength(plain(l)) for l in cap.slines])
    tagline_share = (widest * (cap.text_bottom - cap.text_top)) / (w * h)
    return img.convert("RGB"), tagline_share


def capture_path(locale: str, panel: dict) -> Path | None:
    own = STORE / "captures" / locale / f"{panel['slug']}.png"
    if own.exists():
        return own
    shared = panel.get("capture")
    if shared and (STORE / "captures" / shared).exists():
        return STORE / "captures" / shared
    return None


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--locale", action="append", help="locale code from panels.json (repeatable)")
    ap.add_argument("--only", help="comma-separated panel slugs")
    ap.add_argument("--target", action="append", help="appstore-iphone-6.3 | appstore-iphone-6.9 | play-phone")
    ap.add_argument("--preview", type=Path, help="write here instead of marketing/store/out")
    args = ap.parse_args()

    spec = json.loads((STORE / "panels.json").read_text(encoding="utf-8"))
    locales = args.locale or list(spec["copy"].keys())
    only = set(args.only.split(",")) if args.only else None
    targets = [t for t in TARGETS if not args.target or t.key in args.target]
    out_root = args.preview or (STORE / "out")
    missing = 0

    for locale in locales:
        copy_for = spec["copy"][locale]
        for t in targets:
            out_dir = out_root / locale / t.key
            if not only and out_dir.exists():
                for stale in out_dir.glob("[0-9][0-9]-*.png"):
                    stale.unlink()
            present = []
            for p in (p for p in spec["panels"] if t.platform in p["platforms"]):
                cap_path = capture_path(locale, p)
                if cap_path is None:
                    print(f"MISSING capture {locale}/{p['slug']} for {t.key} - skipped")
                    missing += 1
                else:
                    present.append((p, cap_path))
            if not present:
                continue
            # Sizes and phone position come from the whole set, even with --only.
            head_size, sub_size = set_type_sizes(t, [copy_for[p["slug"]] for p, _ in present])
            captions = {p["slug"]: layout_caption(t, copy_for[p["slug"]], head_size, sub_size)
                        for p, _ in present}
            phone_top = max(c.text_bottom for c in captions.values())
            for n, (p, cap_path) in enumerate(present, 1):
                slug = p["slug"]
                if only and slug not in only:
                    continue
                img, share = compose(t, Image.open(cap_path), captions[slug], phone_top, hex_rgb(p["accent"]))
                if t.platform == "android" and share > 0.20:
                    raise SystemExit(f"{locale}/{slug}: Play caption covers {share:.0%} of the image (max 20%)")
                out = out_dir / f"{n:02d}-{slug}.png"
                out.parent.mkdir(parents=True, exist_ok=True)
                img.save(out, optimize=True)
                assert img.size == t.size and img.mode == "RGB"
                print(f"{out.relative_to(out_root.parent if args.preview else ROOT)}  {t.size[0]}x{t.size[1]}  caption {share:.0%}")
    if missing:
        print(f"{missing} panel(s) skipped for missing captures")
    return 0


if __name__ == "__main__":
    sys.exit(main())
