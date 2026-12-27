# TafakkurAI — Instagram reklama / Instagram advertising

Assets: `marketing/instagram/out/` (5 ad videos × 2 aspect ratios), rendered by
`marketing/scripts/make_reels.py`. Re-run it after you swap in real screenshots.

## 1. Accounts and setup (do once, before the app is approved)

1. Instagram **professional account** (Settings → Account type → Business). Not a personal one:
   ads, insights and scheduling need Business.
2. **Meta Business Manager** (business.facebook.com) → create a Business Portfolio → add the
   Instagram account and a Facebook Page (Instagram-only ads still need a Page shell).
3. **Payment method** in Ads Manager. In Uzbekistan a UZCARD/HUMO card is often refused — a Visa
   or Mastercard (incl. virtual) works; otherwise use an agency account or PayPal.
4. **iOS attribution** — this is the part people skip:
   - Register the app in Business Manager → Events Manager → Connect App.
   - Turn on **Advanced Mobile Measurement / SKAdNetwork + Aggregated Event Measurement**, and
     configure up to 8 conversion events (install, registration, first habit, day-7 retained).
   - Without an MMP (AppsFlyer / Adjust / Singular free tier) you will see installs but not much
     post-install quality. A free MMP tier is worth it from day one.
   - Expect 24–72 h reporting delay and no user-level data on iOS. Judge by cohort, not by click.
5. Add the App Store link to the IG bio and to Linktree/landing until you have a site.

## 2. Campaign structure that works for a small app budget

```
Campaign: App promotion  (objective = App installs)
├── Ad set A — Broad / Uzbekistan / 18-45 / all genders        60% of budget
├── Ad set B — Interests: Islam, Quran, prayer, self-improve   25%
└── Ad set C — Retarget: IG profile + video 50% viewers        15%
```

- Placement: **Advantage+ placements**, but exclude Audience Network at first (cheap junk installs).
- Optimization: `App installs` for the first 2 weeks; switch to `App events → registration` once
  you have ~50 events/week per ad set, which is what the algorithm needs to learn.
- Budget: start **$10–20/day per ad set**. CPI in Uzbekistan for a free utility app is usually
  $0.10–0.60; a campaign at $5/day never leaves the learning phase.
- Don't edit an ad set for the first 3–4 days. Every edit restarts learning.
- 3–5 creatives per ad set. Kill a creative at 1 000 impressions with 0 installs, not sooner.

## 3. The five ad videos (already rendered)

| ID | Angle | Hook (first 2 s) | Who it's for |
|----|-------|------------------|--------------|
| r1 | Lock Screen | "Kuningiz qayerdan boshlanadi?" | Broad / cold |
| r2 | Problem → solution | "Niyat qilasiz. Ertaga unutasiz." | Broad / cold |
| r3 | Qur'an + memorization | "Surani boshlang" | Interest: Quran, hifz |
| r4 | Privacy | "Ibodatingiz — sizniki" | Privacy-sensitive, older |
| r5 | 30-day challenge | "30 kun. Bitta odat." | Retarget / warm |

Each is 10–11 s, silent, with burned-in Uzbek text. Silent matters: ~60% of feed views start
muted, and a share of this audience avoids music outright. If you add audio, use nasheed-style
or ambient — no instruments is the safer choice for a religious audience.

Formats produced:
- `*-1080x1920.mp4` — Reels, Stories, Explore.
- `*-1080x1350.mp4` — Feed (4:5 takes the most vertical space allowed in feed).

Keep logo and CTA out of the top 14% / bottom 20% of the 9:16 frame — Instagram's UI covers it.

## 4. Ad copy (Uzbek primary, Russian secondary)

**Primary text (A)**
> Namoz, Qur'on, odat va kundalik — bitta ilovada. Har bir amal rejangizga, muvozanatingizga
> va darajangizga avtomatik yoziladi. Bepul.

**Primary text (B) — privacy angle**
> Kundaligingiz va ibodatingiz qurilmangizda qoladi. AI tavsiyalari sizning yozuvlaringizdan
> chiqadi va manbasini ko'rsatadi.

**Primary text (C) — challenge**
> 30 kun, bitta odat. Bomdodni uzmang — ketma-ketlik o'zi hisoblab boradi.

**Headline:** `Bugun boshlang` · `Namoz va Qur'on — bir joyda` · `Odatlaringizni uzmang`

**CTA button:** `Install Now` (Yuklab olish).

Russian versions: translate, don't transliterate; run them as a separate ad, not a mixed one.

## 5. Organic feed (the ads cost less when the profile is credible)

- Profile: name field = `TafakkurAI · Namoz va Qur'on` (the NAME field is searchable, the handle
  matters less). Bio: value + topic + proof, 150 chars. One link to the App Store.
- First 9 grid posts should answer: what is it, what does it look like, who made it, is my data safe.
- Post cadence that is sustainable: 3 Reels + 2 carousels a week. Reels for reach, carousels for saves.
- Carousel ideas with high save-rate: "Bomdodga uyg'onishning 5 bosqichi", "Hifz jadvali — 30 kun",
  "Shukronalik kundaligi: nima yozish kerak".
- Hashtags in 2026: 3–5 well-sized tags beat 30. e.g. `#namozvaqti #quron #ozbekiston #odat`.
- Ramadan is the peak season for this category — plan a 6-week run-up, not a 3-day one.

Installed skills that automate this part of the work:
- `/ig-caption-writer`, `/ig-carousel-planner`, `/ig-hook-extractor`, `/ig-hashtag-strategist`,
  `/ig-content-planner`, `/ig-profile-optimizer`, `/ig-humanizer`, `/ig-audience-insights`,
  `/ig-repurposer` (from `sergebulaev/instagram-skills`)
- `/ads-meta` for auditing the Meta account, `/ads-creative`, `/ads-budget`, `/ads-math`,
  `/ads-apple` for Apple Search Ads, `/ads-test` for A/B design
  (from `AgriciDaniel/claude-ads`)

## 6. Measuring

Week 1 baseline to beat: CPI < $0.50, CTR > 1.0%, install → registration > 40%.
If CTR is fine but installs are low, the store page is the problem (screenshots / subtitle).
If CTR is low, the first 2 s of the video is the problem — swap the hook, keep everything else.

Run one change at a time. `/ads-test` will build the test and the readout rule so you don't
stop a test early on noise.

## 7. Policy — what gets a religious app's ads rejected

- No claims of spiritual or health outcomes ("become closer to God", "cures anxiety").
- No targeting by religion — Meta removed religious-affinity targeting. Target by interest in
  Quran/Islamic content and by geography instead, and never imply you know the user's faith
  ("Siz musulmon sifatida…" → rejected as a personal-attribute claim).
- No before/after wellbeing imagery, no countdown pressure, no "last chance" on a free app.
- Keep the Qur'an text in creatives exactly as in the app (with source), and don't crop an ayah
  mid-sentence in a way that changes its meaning.
