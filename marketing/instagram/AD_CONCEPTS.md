# TafakkurAI — Instagram ad creatives

Five ad concepts. Each one renders from `marketing/scripts/make_reels.py` as a silent
9:16 Reel (1080×1920) and a 4:5 feed cut (1080×1350). Copy is Uzbek Latin — the primary
market. Russian and Uzbek Cyrillic variants go in the same table before launch.

Rendered files land in `marketing/instagram/out/`.

```bash
python3 marketing/scripts/make_reels.py
```

## Rules that apply to all five

- **First 2 seconds carry the ad.** Hook text is on screen at frame 1, no logo intro.
- **Burned-in captions.** Most Reels play muted; several in this audience mute on purpose.
  Never put a claim only in audio.
- **No music by default.** A nasheed-style or ambient bed is safer than a pop track for a
  religious-practice audience. Pick it in Ads Manager per audience, A/B it, and keep a
  no-music variant live.
- **Nothing fabricated on screen.** Every number, streak, and balance value in a frame must
  come from a real recorded session. Fake "7-day streak" screens are both a Meta ad-review
  risk and an App Store screenshot-policy risk if reused.
- **Aspect per placement.** Reels/Stories 9:16, Feed 4:5, Explore 1:1 if you add it.

## r1 — "Qulf ekrani" (lock screen)

| Scene | Sec | On screen |
|---|---|---|
| 1 | 2.0 | Kuningiz qayerdan boshlanadi? |
| 2 | 3.0 | Qulf ekranida namoz vaqti — *Ilovani ochmasdan.* (widget screenshot) |
| 3 | 3.0 | Zikr seansi davom etadi — *Jonli faoliyat Dynamic Island'da.* (Live Activity) |
| 4 | 2.5 | TafakkurAI — Bepul yuklab oling |

Angle: the product is visible before the app is opened. Best cold-traffic opener because
it shows a familiar iPhone surface, not an unfamiliar app UI.

## r2 — "Niyat → odat" (problem → solution)

| Scene | Sec | On screen |
|---|---|---|
| 1 | 2.0 | Niyat qilasiz. Ertaga unutasiz. |
| 2 | 3.0 | Har bir amal bir marta yoziladi — *Odat, reja va daraja — birga.* |
| 3 | 3.0 | Muvozanat oltita o'lchovda — *Faqat haqiqiy ma'lumotdan.* |
| 4 | 2.5 | TafakkurAI — App Store'da |

Angle: the one-event-updates-everything architecture, stated as a user benefit.

## r3 — "Qur'on va hifz"

| Scene | Sec | On screen |
|---|---|---|
| 1 | 2.0 | Surani boshlang |
| 2 | 3.0 | Hifz, tarjima va zikr — *O'qiganingiz rejangizga tushadi.* |
| 3 | 3.0 | Test o'zi hosil bo'ladi — *Aynan o'qigan bo'limingizdan.* |
| 4 | 2.5 | TafakkurAI — Bepul yuklab oling |

Angle: highest-intent audience (Qur'an study). Expect the best cost per install and the
best retention of the five.

## r4 — "Maxfiylik" (privacy)

| Scene | Sec | On screen |
|---|---|---|
| 1 | 2.5 | Ibodatingiz — sizniki |
| 2 | 3.0 | Kundalik va shukronalik — *Ma'lumot qurilmangizda qoladi.* |
| 3 | 3.0 | Murabbiy manbasini ko'rsatadi — *To'qima javob yo'q.* |
| 4 | 2.5 | TafakkurAI — App Store'da |

Angle: the objection this category gets most — "who sees my worship data". Only run it
while the claim stays true for the shipped build; if sync becomes default-on, rewrite it.

## r5 — "30 kun"

| Scene | Sec | On screen |
|---|---|---|
| 1 | 2.0 | 30 kun. Bitta odat. |
| 2 | 3.0 | Ketma-ketlik — *Har kuni bitta kichik qadam.* |
| 3 | 3.0 | Butun kuningiz bitta ekranda — *Bugun — namoz, odat, tafakkur.* |
| 4 | 2.5 | TafakkurAI — Bugun boshlang |

Angle: commitment framing for retargeting people who visited the store page and did not
install.

## Captions (primary text, Uzbek Latin)

- **r1** — Namoz vaqti, oyat va hadis — qulf ekraningizda. Zikr seansi esa Dynamic Island'da davom etadi. TafakkurAI'ni bepul yuklab oling.
- **r2** — Niyat qilish oson, uni eslab qolish qiyin. TafakkurAI har bir amalingizni bir marta yozadi va rejangiz, odatingiz, darajangiz o'zi yangilanadi.
- **r3** — Surani boshlaysiz — reja, odat va testlar o'zi hosil bo'ladi. Aynan siz o'qigan bo'limdan.
- **r4** — Kundalik, shukronalik va ibodat yozuvlaringiz qurilmangizda qoladi. Murabbiy esa har bir tavsiya qayerdan kelganini ko'rsatadi.
- **r5** — 30 kun, bitta kichik odat. Ketma-ketligingizni TafakkurAI yuritadi.

Headline (≤40 chars) options: `Kuningizni tartibga soling`, `Namoz, zikr, odat — birga`,
`Hifzni bugun boshlang`.

CTA: **Install Now** (app-install objective) or **Learn More** (traffic to the store page).

## Hashtags (feed/Reels organic, not ads)

Ads do not need hashtags. For the organic mirror post:
`#tafakkur #namoz #quron #zikr #oʻzbekiston #toshkent #islomiyilova #odat #shukronalik`

Keep it under 10, mix one large tag with several small local ones, and drop any tag whose
top posts are unrelated.
