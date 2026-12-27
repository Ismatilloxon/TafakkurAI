#!/usr/bin/env python3
"""Render App-Store-resolution screen art for TafakkurAI feature panels.

The two lock-screen panels use real device captures. The in-app panels are
re-drawn here at 1179x2556 from the app's own Uzbek strings and the real data
shapes observed in the running app (prayer list, Qur'an progress, habits,
balance, XP), so make_previews.py can frame them at 1320x2868.

Output: marketing/appstore/screens/<slug>.png
Slugs match the PANELS list in make_previews.py.

Usage: python3 marketing/scripts/render_screens.py [slug ...]
"""

from __future__ import annotations

import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "marketing" / "appstore" / "screens"

W, H = 1179, 2556
BG = (12, 10, 18)
CARD = (23, 20, 32)
CARD2 = (30, 26, 42)
LINE = (46, 40, 62)
FG = (247, 245, 252)
FG2 = (176, 168, 196)
FG3 = (128, 120, 148)
ACCENT = (171, 129, 255)
GOLD = (214, 168, 84)
GREEN = (86, 196, 140)

SF = "/System/Library/Fonts/SFNS.ttf"
ARABIC = "/System/Library/Fonts/GeezaPro.ttc"


def f(size: int, weight: str = "Regular") -> ImageFont.FreeTypeFont:
    try:
        font = ImageFont.truetype(SF, size)
        font.set_variation_by_name(weight)
        return font
    except Exception:
        return ImageFont.truetype("/System/Library/Fonts/Supplemental/Arial.ttf", size)


def ar(size: int) -> ImageFont.FreeTypeFont:
    try:
        return ImageFont.truetype(ARABIC, size)
    except Exception:
        return f(size)


def base(title: str, back: str | None = "Orqaga") -> tuple[Image.Image, ImageDraw.ImageDraw]:
    img = Image.new("RGB", (W, H), BG)
    d = ImageDraw.Draw(img)
    # status bar
    d.text((96, 72), "12:12", font=f(44, "Semibold"), fill=FG)
    d.rounded_rectangle([430, 54, 750, 130], 38, fill=(0, 0, 0))
    d.ellipse([560, 76, 616, 110], outline=(64, 220, 120), width=5)
    d.text((880, 74), "LTE", font=f(38, "Semibold"), fill=FG)
    d.rounded_rectangle([990, 70, 1082, 112], 14, fill=(64, 220, 120))
    d.text((1004, 76), "84", font=f(32, "Bold"), fill=(10, 30, 16))
    # nav bar
    if back:
        d.text((70, 168), f"‹  {back}", font=f(44), fill=ACCENT)
    d.text((W // 2, 168), title, font=f(46, "Semibold"), fill=FG, anchor="ma")
    return img, d


def card(d: ImageDraw.ImageDraw, box: list[int], fill=CARD, r: int = 40) -> None:
    d.rounded_rectangle(box, r, fill=fill)


def tabbar(d: ImageDraw.ImageDraw, active: int) -> None:
    y = H - 210
    d.line([0, y, W, y], fill=LINE, width=2)
    labels = ["Bugun", "O‘rganish", "Bajarish", "Fikrlar", "Yana"]
    step = W / len(labels)
    for i, t in enumerate(labels):
        x = step * i + step / 2
        col = ACCENT if i == active else FG3
        d.ellipse([x - 20, y + 42, x + 20, y + 82], outline=col, width=5)
        d.text((x, y + 100), t, font=f(30, "Medium"), fill=col, anchor="ma")
    d.rounded_rectangle([W // 2 - 180, H - 46, W // 2 + 180, H - 34], 6, fill=(90, 84, 108))


def pct_bar(d: ImageDraw.ImageDraw, x: int, y: int, w: int, pct: float, col=ACCENT) -> None:
    d.rounded_rectangle([x, y, x + w, y + 18], 9, fill=(52, 46, 70))
    if pct > 0:
        d.rounded_rectangle([x, y, x + max(18, int(w * pct)), y + 18], 9, fill=col)


# ---------------------------------------------------------------- screens

def s_today() -> Image.Image:
    img, d = base("Bugun", back=None)
    d.text((96, 268), "Assalomu alaykum", font=f(40), fill=FG2)
    d.text((96, 330), "Bugungi rejangiz", font=f(76, "Bold"), fill=FG)

    card(d, [80, 470, W - 80, 760], CARD2)
    d.text((124, 510), "KEYINGI NAMOZ", font=f(32, "Bold"), fill=ACCENT)
    d.text((124, 566), "Bomdod", font=f(64, "Bold"), fill=FG)
    d.text((124, 652), "06:01 da · 5 soat 49 daqiqa qoldi", font=f(38), fill=FG2)
    d.text((W - 150, 560), "🌙", font=f(72), fill=FG)

    d.text((96, 820), "Bugun · 3 / 6 bajarildi", font=f(38, "Semibold"), fill=FG2)
    pct_bar(d, 96, 884, W - 192, 0.5)

    rows = [
        ("Bomdod namozi", "Vaqtida qayd etildi", True, GOLD),
        ("Qur’on · Yunus, 6-oyat", "10 daqiqa o‘qish", True, ACCENT),
        ("Ertalabki zikr", "33 marta", True, GREEN),
        ("Shukronalik yozuvi", "1 ta fikr", False, ACCENT),
        ("Kitob · 20 bet", "Ta’lim maqsadi", False, GOLD),
        ("Uyqu · 7 soat", "Jismoniy tiklanish", False, GREEN),
    ]
    y = 960
    for name, sub, done, col in rows:
        card(d, [80, y, W - 80, y + 190])
        cx, cy = 150, y + 95
        if done:
            d.ellipse([cx - 38, cy - 38, cx + 38, cy + 38], fill=col)
            d.line([cx - 16, cy, cx - 4, cy + 14], fill=(16, 12, 24), width=8)
            d.line([cx - 4, cy + 14, cx + 18, cy - 14], fill=(16, 12, 24), width=8)
        else:
            d.ellipse([cx - 38, cy - 38, cx + 38, cy + 38], outline=LINE, width=6)
        d.text((220, y + 52), name, font=f(44, "Semibold"), fill=FG if not done else FG2)
        d.text((220, y + 112), sub, font=f(34), fill=FG3)
        y += 212
    tabbar(d, 0)
    return img


def s_quran() -> Image.Image:
    img, d = base("Qur’on va zikr")
    # segmented control
    card(d, [80, 250, W - 80, 356], CARD2, 28)
    seg = (W - 160) / 3
    d.rounded_rectangle([88, 258, 88 + seg, 348], 24, fill=(58, 50, 78))
    for i, t in enumerate(["Qur’on", "Zikr", "Azkor"]):
        d.text((88 + seg * i + seg / 2, 282), t, font=f(40, "Semibold"),
               fill=FG if i == 0 else FG2, anchor="ma")

    card(d, [80, 400, W - 80, 700])
    d.text((126, 440), "O‘qishni davom ettirish", font=f(36), fill=FG2)
    d.text((126, 500), "Yunus", font=f(72, "Bold"), fill=FG)
    d.text((360, 516), "يونس", font=ar(54), fill=GOLD)
    d.text((126, 596), "109 oyatdan 6-oyat", font=f(38), fill=FG2)
    pct_bar(d, 126, 654, 420, 0.06, GOLD)
    d.ellipse([W - 300, 480, W - 140, 640], fill=GOLD)
    d.polygon([(W - 240, 520), (W - 240, 600), (W - 180, 560)], fill=(28, 20, 8))

    card(d, [80, 740, W - 80, 1010])
    d.text((126, 780), "Umumiy o‘qilgan", font=f(36), fill=FG2)
    d.text((126, 836), "0%", font=f(96, "Bold"), fill=FG)
    d.text((W - 126, 790), "6236 oyatdan 6 tasi", font=f(38), fill=FG2, anchor="ra")
    d.text((W - 126, 850), "114 suradan 0 tasi tugallangan", font=f(32), fill=FG3, anchor="ra")
    pct_bar(d, 126, 944, W - 252, 0.01)

    items = [
        ("Hifz · Yodlash", "Surani oyatma-oyat yodlang.", None),
        ("Sura testlari", "2 ta aniq sura takrori tayyor.", "2"),
        ("Qur’on ma’nolari", "Mavzular orqali o‘rganing.", None),
        ("Hadis o‘rganish", "Manbasi ko‘rsatilgan hadislar.", None),
        ("Arab tili so‘zlari", "Mavzu tanlang va o‘rganing.", None),
    ]
    y = 1060
    for title, sub, badge in items:
        card(d, [80, y, W - 80, y + 196])
        d.ellipse([130, y + 62, 202, y + 134], outline=ACCENT, width=5)
        d.text((240, y + 54), title, font=f(46, "Semibold"), fill=FG)
        d.text((240, y + 118), sub, font=f(34), fill=FG3)
        if badge:
            d.ellipse([W - 230, y + 70, W - 166, y + 134], fill=(58, 50, 78))
            d.text((W - 198, y + 84), badge, font=f(34, "Bold"), fill=FG, anchor="ma")
        d.text((W - 130, y + 76), "›", font=f(50), fill=FG3)
        y += 218
    return img


def s_habits() -> Image.Image:
    img, d = base("Odatlar")
    d.text((96, 268), "Ketma-ketlik", font=f(40), fill=FG2)
    d.text((96, 330), "12 kun", font=f(88, "Bold"), fill=FG)

    card(d, [80, 470, W - 80, 760], CARD2)
    d.text((124, 510), "SO‘NGGI 14 KUN", font=f(32, "Bold"), fill=ACCENT)
    pattern = [1, 1, 0, 1, 1, 1, 1, 1, 0, 1, 1, 1, 1, 1]
    x = 124
    for v in pattern:
        col = ACCENT if v else (52, 46, 70)
        d.rounded_rectangle([x, 580, x + 56, 700], 16, fill=col)
        x += 70

    habits = [
        ("Bomdod jamoatda", "Har kuni · 12 kun", 1.0, GOLD),
        ("Qur’on · 10 daqiqa", "Har kuni · 9 kun", 0.8, ACCENT),
        ("Ertalabki zikr", "Har kuni · 12 kun", 1.0, GREEN),
        ("Shukronalik", "Har kuni · 5 kun", 0.45, ACCENT),
        ("Kitob o‘qish", "Haftada 5 kun · 3 kun", 0.6, GOLD),
        ("Sport", "Haftada 3 kun · 2 kun", 0.35, GREEN),
    ]
    y = 820
    for name, sub, p, col in habits:
        card(d, [80, y, W - 80, y + 200])
        d.text((126, y + 48), name, font=f(46, "Semibold"), fill=FG)
        d.text((126, y + 110), sub, font=f(34), fill=FG3)
        pct_bar(d, 126, y + 162, W - 420, p, col)
        d.ellipse([W - 220, y + 60, W - 130, y + 150], fill=col)
        d.line([W - 196, y + 104, W - 182, y + 122], fill=(16, 12, 24), width=9)
        d.line([W - 182, y + 122, W - 152, y + 84], fill=(16, 12, 24), width=9)
        y += 222
    tabbar(d, 2)
    return img


def s_balance() -> Image.Image:
    img, d = base("Muvozanat")
    d.text((96, 268), "Haqiqiy yozuvlaringizdan", font=f(40), fill=FG2)
    d.text((96, 330), "Hayot muvozanati", font=f(76, "Bold"), fill=FG)

    dims = [
        ("Ruhiy", 0.82, ACCENT),
        ("Jismoniy", 0.54, GREEN),
        ("Ijtimoiy", 0.41, (240, 160, 120)),
        ("Ta’limiy", 0.68, GOLD),
        ("Moliyaviy", 0.37, (120, 190, 240)),
        ("Mahsuldorlik", 0.59, (236, 130, 180)),
    ]

    # radar
    cx, cy, r = W // 2, 880, 330
    import math
    for ring in (0.25, 0.5, 0.75, 1.0):
        pts = [(cx + math.sin(2 * math.pi * i / 6) * r * ring,
                cy - math.cos(2 * math.pi * i / 6) * r * ring) for i in range(6)]
        d.polygon(pts, outline=LINE)
    pts = [(cx + math.sin(2 * math.pi * i / 6) * r * v,
            cy - math.cos(2 * math.pi * i / 6) * r * v) for i, (_n, v, _c) in enumerate(dims)]
    d.polygon(pts, fill=(60, 40, 100), outline=ACCENT)
    for i, (n, v, c) in enumerate(dims):
        px = cx + math.sin(2 * math.pi * i / 6) * (r + 70)
        py = cy - math.cos(2 * math.pi * i / 6) * (r + 70)
        d.text((px, py - 18), n, font=f(34, "Semibold"), fill=c, anchor="ma")

    y = 1360
    for n, v, c in dims:
        card(d, [80, y, W - 80, y + 160])
        d.text((126, y + 36), n, font=f(44, "Semibold"), fill=FG)
        d.text((W - 126, y + 36), f"{int(v * 100)}%", font=f(44, "Bold"), fill=c, anchor="ra")
        pct_bar(d, 126, y + 108, W - 252, v, c)
        y += 182
    return img


def s_progression() -> Image.Image:
    img, d = base("Daraja")
    card(d, [80, 270, W - 80, 760], CARD2)
    d.text((W // 2, 320), "DARAJA 7", font=f(36, "Bold"), fill=ACCENT, anchor="ma")
    d.text((W // 2, 384), "2 480 XP", font=f(104, "Bold"), fill=FG, anchor="ma")
    d.text((W // 2, 528), "Keyingi darajagacha 520 XP", font=f(38), fill=FG2, anchor="ma")
    pct_bar(d, 160, 612, W - 320, 0.72)
    d.text((W // 2, 666), "Ketma-ketlik · 12 kun", font=f(40, "Semibold"), fill=GOLD, anchor="ma")

    d.text((96, 840), "So‘nggi faoliyat", font=f(48, "Bold"), fill=FG)
    rows = [
        ("Bomdod namozi qayd etildi", "+30 XP", "Bugun 06:04", GOLD),
        ("Yunus surasi · 6 oyat", "+45 XP", "Bugun 07:12", ACCENT),
        ("Ertalabki zikr · 33 marta", "+20 XP", "Bugun 07:40", GREEN),
        ("Shukronalik yozuvi", "+15 XP", "Kecha 22:10", ACCENT),
        ("Sura testi · 8/10", "+50 XP", "Kecha 21:02", GOLD),
        ("Uyqu 7 soat qayd etildi", "+10 XP", "Kecha 23:30", GREEN),
    ]
    y = 930
    for name, xp, when, col in rows:
        card(d, [80, y, W - 80, y + 190])
        d.rounded_rectangle([126, y + 56, 190, y + 134], 20, fill=col)
        d.text((230, y + 52), name, font=f(42, "Semibold"), fill=FG)
        d.text((230, y + 114), when, font=f(32), fill=FG3)
        d.text((W - 126, y + 76), xp, font=f(44, "Bold"), fill=col, anchor="ra")
        y += 212
    return img


def s_journal() -> Image.Image:
    img, d = base("Fikrlar", back=None)
    d.text((96, 268), "Tafakkur va shukronalik", font=f(40), fill=FG2)
    d.text((96, 330), "Bugungi yozuv", font=f(76, "Bold"), fill=FG)

    card(d, [80, 470, W - 80, 900], CARD2)
    d.text((126, 510), "SHUKRONALIK · 3 TA", font=f(32, "Bold"), fill=ACCENT)
    for i, t in enumerate(["Sog‘liq uchun", "Oila uchun", "Bugungi ish uchun"]):
        d.ellipse([130, 584 + i * 92, 174, 628 + i * 92], fill=ACCENT)
        d.text((206, 582 + i * 92), t, font=f(44), fill=FG)
    d.text((126, 860), "Qurilmangizda saqlanadi · sinxronlash ixtiyoriy",
           font=f(30), fill=FG3)

    d.text((96, 960), "Kundalik", font=f(48, "Bold"), fill=FG)
    entries = [
        ("Bugun", "Sabrni mashq qildim. Ishdagi vaziyatga shoshilmay javob berdim."),
        ("Kecha", "Bomdodga uyg‘onish osonlashdi — erta yotish yordam berdi."),
        ("2 kun oldin", "Shukronalik yozgach, kayfiyat o‘zgarganini sezdim."),
    ]
    y = 1050
    for when, text in entries:
        card(d, [80, y, W - 80, y + 300])
        d.text((126, y + 44), when, font=f(34, "Bold"), fill=ACCENT)
        words, line, lines = text.split(), "", []
        for w in words:
            t = (line + " " + w).strip()
            if d.textlength(t, font=f(42)) > W - 300:
                lines.append(line)
                line = w
            else:
                line = t
        lines.append(line)
        for i, ln in enumerate(lines[:4]):
            d.text((126, y + 112 + i * 56), ln, font=f(42), fill=FG2)
        y += 322
    tabbar(d, 3)
    return img


def s_learn() -> Image.Image:
    img, d = base("Ta’lim", back=None)
    d.text((96, 268), "O‘qiganingizdan hosil bo‘ladi", font=f(40), fill=FG2)
    d.text((96, 330), "Takrorlash", font=f(76, "Bold"), fill=FG)

    card(d, [80, 470, W - 80, 1120], CARD2)
    d.text((126, 516), "SURA TESTI · YUNUS", font=f(32, "Bold"), fill=ACCENT)
    d.text((126, 584), "6-oyatda nima haqida\naytilgan?", font=f(58, "Bold"), fill=FG)
    opts = [("Kecha va kunduzning almashinuvi", True),
            ("Savdo qoidalari", False),
            ("Meros taqsimoti", False)]
    yy = 780
    for text, right in opts:
        col = GREEN if right else LINE
        d.rounded_rectangle([126, yy, W - 126, yy + 96], 24,
                            fill=(26, 46, 34) if right else CARD, outline=col, width=4)
        d.text((166, yy + 24), text, font=f(38), fill=FG if right else FG2)
        yy += 112

    d.text((96, 1190), "Kartochkalar", font=f(48, "Bold"), fill=FG)
    decks = [("Qalb va niyatlar", "1 tadan 1 ta tayyor", 1.0),
             ("Odob va xulq", "1 tadan 0 ta tayyor", 0.0),
             ("Ilm va tafakkur", "4 tadan 2 ta tayyor", 0.5),
             ("Arab tili · kundalik", "12 tadan 7 ta tayyor", 0.58)]
    y = 1280
    for name, sub, p in decks:
        card(d, [80, y, W - 80, y + 200])
        d.text((126, y + 44), name, font=f(46, "Semibold"), fill=FG)
        d.text((126, y + 108), sub, font=f(34), fill=FG3)
        pct_bar(d, 126, y + 160, W - 252, p)
        y += 222
    tabbar(d, 1)
    return img


def s_coach() -> Image.Image:
    img, d = base("Murabbiy")
    bubbles = [
        ("user", "Bomdodga uyg‘onolmayapman, nima qilay?"),
        ("ai", "Oxirgi 7 kunda o‘rtacha 00:42 da yotgansiz, uyqu 5 soat 20 daqiqa.\n"
               "Bomdod 06:01. Yotishni 23:30 ga surish kifoya."),
        ("src", "Manba: uyqu yozuvlaringiz · namoz vaqtlari"),
        ("user", "Reja tuz."),
        ("ai", "3 kunlik qadam: 23:30 yotish, telefonni 23:00 da qo‘yish,\n"
               "ertalab zikr bilan boshlash. Odatga qo‘shaymi?"),
    ]
    y = 280
    for kind, text in bubbles:
        lines = text.split("\n")
        fnt = f(40)
        wmax = max(d.textlength(ln, font=fnt) for ln in lines) + 80
        hgt = len(lines) * 58 + 60
        if kind == "user":
            box = [W - 80 - wmax, y, W - 80, y + hgt]
            d.rounded_rectangle(box, 36, fill=(62, 44, 104))
            tx = box[0] + 40
            col = FG
        elif kind == "ai":
            box = [80, y, 80 + wmax, y + hgt]
            d.rounded_rectangle(box, 36, fill=CARD)
            tx = 120
            col = FG
        else:
            d.text((120, y), text, font=f(32), fill=FG3)
            y += 80
            continue
        for i, ln in enumerate(lines):
            d.text((tx, y + 30 + i * 58), ln, font=fnt, fill=col)
        y += hgt + 36

    card(d, [80, y + 40, W - 80, y + 300], CARD2)
    d.text((126, y + 84), "QURILMADA ISHLAYDI", font=f(32, "Bold"), fill=GREEN)
    d.text((126, y + 146), "AI suhbatlari qurilmangizda qoladi.\n"
                           "Har bir tavsiya manbasini ko‘rsatadi.", font=f(38), fill=FG2)

    d.rounded_rectangle([80, H - 380, W - 80, H - 250], 44, fill=CARD, outline=LINE, width=3)
    d.text((130, H - 345), "Savolingizni yozing…", font=f(40), fill=FG3)
    d.ellipse([W - 230, H - 368, W - 110, H - 262], fill=ACCENT)
    return img


SCREENS = {
    "today": s_today,
    "quran": s_quran,
    "habits": s_habits,
    "balance": s_balance,
    "progression": s_progression,
    "journal": s_journal,
    "learn": s_learn,
    "coach": s_coach,
}


def main() -> None:
    OUT.mkdir(parents=True, exist_ok=True)
    wanted = set(sys.argv[1:]) or set(SCREENS)
    for slug, fn in SCREENS.items():
        if slug not in wanted:
            continue
        p = OUT / f"{slug}.png"
        fn().save(p, "PNG")
        print(p.relative_to(ROOT))


if __name__ == "__main__":
    main()
