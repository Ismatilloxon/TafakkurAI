# marketing/

Launch assets for TafakkurAI. Nothing here is built into the app.

```
marketing/
  PUBLISHING.md            App Store submission: blockers in this repo, account, specs, review
  INSTAGRAM_ADS.md         Meta Ads Manager setup, targeting, budgets, measurement
  instagram/
    AD_CONCEPTS.md         5 ad concepts, scene tables, captions, hashtags
    out/                   rendered .mp4 (9:16 and 4:5)
  appstore/
    screens/               raw app captures, one PNG per panel slug  <- you add these
    out/                   rendered store panels (1320x2868 and 1242x2688)
  scripts/
    make_previews.py       screens/ -> App Store preview panels
    make_reels.py          screens/ -> Instagram ad videos
```

## Render everything

```bash
python3 marketing/scripts/make_previews.py && python3 marketing/scripts/make_reels.py
```

`make_previews.py` prints `NO SCREENSHOT` for every panel whose capture is missing and
renders a visible placeholder in its place, so a half-finished set is never mistaken for a
finished one.

## Adding a real screenshot

Panels are keyed by slug. Current slugs, in store order:

`today`, `quran`, `live-activity`, `habits`, `learn`, `balance`, `progression`, `journal`,
`coach`, `widgets`

Capture on a 6.9-inch simulator (iPhone 17 Pro Max) with the app past login, then:

```bash
xcrun simctl io booted screenshot marketing/appstore/screens/today.png
```

Re-run the script. Headlines and sub-headlines live in the `PANELS` list at the top of
`make_previews.py`; keep them truthful to what the screenshot actually shows.

## Status

- `live-activity` and `widgets` use real device captures (listed in `REAL_CAPTURES`).
- The other eight PNGs in `screens/` are drawn by `render_screens.py` with invented data and
  fake status bars. They are not App Store-safe; `make_previews.py` stamps a red
  "NOT A REAL CAPTURE" banner on them until a real capture replaces each one and its slug is
  added to `REAL_CAPTURES`.
- The other eight need captures from a signed-in build — onboarding requires a real account,
  so this needs either a demo login or a local backend session. See `PUBLISHING.md` blocker 5,
  which is the same thing App Review will hit.
