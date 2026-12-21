# TafakkurAI widget design system

The home screen is the only part of TafakkurAI a person sees without deciding to open it. A
widget therefore gets one job, states it in a glance, and is honest when it has nothing to say.

This document is the design authority for `iosApp/TafakkurWidgets/` and
`androidApp/src/main/kotlin/com/example/tafakkurai/surfaces/`. It extends
`docs/design-system.md` — it does not restate it and does not replace it. Where the two
disagree, the app system wins and this document is wrong. Read `docs/widget-design-audit.md`
first: several things described here as "the rule" are not yet what the code does.

Every rule below is drawn at true widget size in
[`docs/prototypes/widget-prototype.html`](prototypes/widget-prototype.html) — open it in a
browser. Three sections of this document (the radar figure, the large balance layout, and the
degradation order in §4) were rewritten *because* the prototype disproved the first draft.

## 1. Principles

1. **One widget, one job.** A small widget answers one question. If a layout needs a second
   sentence to explain itself, it belongs at the next size up.
2. **Nothing invented.** Every figure traces to a recorded action. A dimension with no source
   reads "not tracked", drawn as absence, never as zero. A chart with no data is an empty
   state, not a flat line.
3. **The glance comes first.** At arm's length a person should read the one value, then the
   label, then everything else. Squint at the layout: if two things compete, one of them is
   decoration.
4. **Calm, not quiet.** Generous margins, a single accent, hairlines instead of borders. No
   gradients, no glows, no glass over text, no logo on every tile.
5. **Platform before brand.** A TafakkurAI widget looks like an iOS widget on iOS and an
   Android widget on Android. Identity comes from type, spacing and restraint, not from
   drawing our own chrome.
6. **Worship is never scored.** Spiritual activity is counted, shown and celebrated as
   *recorded actions*. No widget ranks faith, grades worship, or implies a religious
   verdict. Copy says "3 of 5 prayers marked", never "63% faithful".

## 2. Tokens

Widget tokens are **derived from `TfColors`**, not re-declared. The generator reads the
reader's chosen palette and appearance and writes a flat token set into the App Group
snapshot alongside the data; the extension and the `RemoteViews` renderer consume tokens and
never compute colour.

```
WidgetTheme
  background      TfColors.background        full-bleed container fill
  surface         TfColors.surface           inner group, lists, the chart plate
  label           TfColors.label             the one value, headings
  labelSecondary  TfColors.labelSecondary    supporting line
  labelTertiary   TfColors.labelTertiary     citations, units, timestamps
  separator       TfColors.separatorSubtle   hairlines, chart grid, untracked axes
  accent          TfColors.accent            one per theme; the progress arc and the glyph
  onAccent        TfColors.onAccent          text on a filled control
  track           TfColors.fillSecondary     the unfilled part of any ring or bar
  success/warning/destructive                state words only, never decoration
  dataGold green cyan purple rose            categories and chart series only
```

Rules that are not negotiable:

- **One accent per widget.** The kind is identified by its glyph and its position, not by a
  private hue. The ten private accents in `SurfaceDesign.accent(_:)` are removed.
- **`separator` is how absence is drawn.** An untracked axis, a day with no record, a budget
  with no entries: hairline, not a colour.
- **Data colours are identifiers, not meaning.** They label a series in a legend. A single
  value never arrives in a data colour.
- **No gradient fills.** `cardBackground` becomes a flat `background`. A gradient behind text
  on a home screen that is itself a photograph is two unpredictable layers of contrast.

### Spacing

Widgets use a four-value subset of `TfSpace`, and only that subset:

| Token | dp/pt | Used for |
| --- | --- | --- |
| `wGap` | 4 | between a label and its value |
| `wStack` | 8 | between rows inside a group |
| `wBlock` | 12 | between blocks inside a widget |
| `wMargin` | 16 | content margin; `.widgetContentMargins` on iOS, root padding on Android |

A large widget may use 16 between its major blocks. Nothing uses 6, 10, 14 or 18.
Relationship, not rhythm: a label sits 4 from its value and 12 from the next block, so the
pairing reads before the list does.

### Radius and line

| Token | Value |
| --- | --- |
| `wContainer` | the system's own widget corner; never drawn by us |
| `wGroup` | 10 — the inner surface, matching `TfRadius.group` |
| `wControl` | 12 — an action button, matching `TfRadius.button` |
| `wFull` | capsule — bars, pills, dots |
| hairline | one device pixel, via `TfStroke.hairlinePx`; `0.5.dp` renders as a smear at 3× |

### Motion

Widgets do not animate. WidgetKit re-renders between timeline entries and `RemoteViews` has
no animator; anything that looks animated is either a native dynamic date or a lie. The only
moving things permitted are:

- `Text(timerInterval:countsDown:)` and `ProgressView(timerInterval:countsDown:)` on iOS
- `Chronometer` in `RemoteViews` on Android
- the system's own tap highlight

No pulsing, no breathing, no decorative rotation, no per-second service.

## 3. Themes

Nine named themes, each **grounded in one of the seven app palettes** so there is no eighth
palette system to maintain. A theme chooses a palette pair and an accent; it never invents a
colour.

| Theme | Palette | Reads as | Accent |
| --- | --- | --- | --- |
| Match app *(default)* | reader's own | follows the app's palette and appearance | palette accent |
| Midnight | `sukut` | near-black slate | indigo `#828FF7` |
| Emerald | `zumurrad` | deep green | emerald `#34C58A` |
| Makkah | `maghrib` | brown-black | `dataGold` |
| Madinah | `zumurrad` | deep green | `dataGreen` |
| Sand | `noor` | warm mushaf paper | green ink `#15704D` |
| Minimal | `sahifa` | cool page, hairlines only | teal ink `#0D7667` |
| Nature | `fajr` | warm charcoal, dawn | green `#21AF93` |
| Ramadan | `maghrib` + gold | dusk, seasonal | `dataGold` |
| System glass | none | platform material, no fill of ours | `accentColor` |

No eighth surface palette was invented to fill a theme name. Emerald and Madinah share the
`zumurrad` surfaces and differ only in accent; Makkah and Ramadan share `maghrib`. A theme is a
palette plus an accent, and nothing more.

**Match app is the default and most readers will never change it.** The other eight exist
because a home screen is a composition the reader owns, not because the product needs nine
looks. A theme applies per widget instance.

- *Ramadan* is selectable year-round and is not auto-applied; a widget that changes its
  appearance on its own is a widget the reader did not configure.
- *System glass* draws no background: `.containerBackground(.clear)` / transparent root, with
  the system's own material and tint behind it. It is the only theme where our tokens do not
  control the surface, and the only theme we do not guarantee contrast for on iOS tinted
  mode — the system renders it, and the design is to let it.
- Light palettes (`noor`, `sahifa`, Madinah) exist so a reader with a light wallpaper is not
  forced into a dark tile. They are not "light mode" — appearance still follows the system
  unless the reader pins one.

## 4. Type

Widget type maps onto the platform's own styles. There is no widget type scale.

| Role | iOS | Android | Use |
| --- | --- | --- | --- |
| `wHeader` | `.caption2` semibold | 12sp medium | the kind name beside the glyph |
| `wDisplay` | `.title2` semibold, `monospacedDigit` | 22sp semibold | the one value |
| `wValue` | `.headline` | 17sp semibold | a row's figure |
| `wBody` | `.footnote` | 13sp | the supporting line |
| `wDetail` | `.caption2` | 11sp | citation, unit, timestamp |
| `wCountdown` | `.title3` `monospacedDigit` | 20sp, `Chronometer` | live time |
| `wArabic` | Amiri Quran | Amiri Quran | scripture only |

Rules:

- **At most four of these roles in one widget**, and at most two weights. A small widget uses
  three: header, display, body.
- **Figures that change use `monospacedDigit`.** A countdown that re-flows every second is
  the single most common widget defect.
- Sentence case throughout. No uppercase eyebrows, no letter-spacing, no mono as decoration.
- Dynamic Type: widgets receive the reader's size, and a widget canvas does not grow. Every
  layout is specified at **default and at AX3**, and when the content does not fit — a longer
  translation, a larger size — blocks are dropped in this order:

  1. `wDetail` — captions, timestamps, counts already implied by the figure
  2. the supporting line — the one-sentence reading of the figure
  3. the list tail, replaced by a worded **"+N more"**
  4. the secondary action, last

  **The value and the primary action never go, and nothing is ellipsised into half a
  sentence.** Content margins tighten from 16 to 12 at AX3, as the platforms' own do.
  Fixed-height containers call `limitScaling(1.3f, fontScale)`, and Android recomputes what
  fits from `fontScale` as `SurfaceWidgetRenderer` already does.

  This is a real pass over the laid-out tile, not a set of per-language guesses. The prototype
  implements it and is checked across 480 combinations — three text sizes × four languages ×
  ten themes × tracked/untracked × LTR/RTL — with no tile overflowing.

### Arabic

Arabic renders in **Amiri Quran** and nowhere else — the interface serif has no Arabic
coverage and silently drops harakat, turning a vowelled ayah into an unpointed approximation.
Both widget targets bundle the face.

- Line height ≥ 1.8× size. Harakat need vertical room Latin copy does not.
- Right-to-left layout direction on the Arabic block regardless of app language.
- An ayah is never truncated with an ellipsis. It either fits at the chosen size, or **the
  Arabic steps down one size** (×0.92 at Large, ×0.80 at AX3, line height unchanged), or the
  widget shows the opening words and a **"continues"** marker that is wording, not
  punctuation — a clipped ayah reads as a different ayah. The step-down applies to scripture
  only; interface type still scales up with the reader's setting.
- Arabic that only repeats a label beside it is hidden from VoiceOver, as in the app.

## 5. Component kit

Eleven native components, built once per platform, composed by every widget. A widget that
draws its own ring is a bug.

| Component | Draws | Notes |
| --- | --- | --- |
| `WidgetHeader` | glyph + kind name + optional trailing | accent glyph, `wHeader`; trailing is a timestamp or count, `wDetail` |
| `WidgetValue` | one figure + caption | the `wDisplay` + `wBody` pairing at `wGap` |
| `WidgetRing` | progress arc + centred label | 6pt stroke, round cap, `track` behind; `nil` progress draws track only |
| `WidgetBar` | capsule progress | 5pt; `nil` draws the track alone |
| `WidgetRadar` | six-axis hexagon | **axes are `Double?`**; see §6 |
| `WidgetHeatmap` | day grid | see §7 |
| `WidgetMiniBars` | 7–30 bars | one accent, `separator` for days with no record |
| `WidgetDots` | n state dots | the five prayers; filled / hairline-ringed / hollow |
| `WidgetCountdown` | live time | native only — `timerInterval` / `Chronometer` |
| `WidgetArabic` | scripture + citation | Amiri Quran, RTL, `WidgetCitation` beneath |
| `WidgetAction` | a tappable control | 44pt / 48dp minimum, label is verb + object |
| `WidgetState` | empty / private / stale / signed-out / error | §10 |

`WidgetAction` is the only tap target besides the container. A widget has **at most two**:
one primary, one secondary. Three small buttons on a 155pt tile is a dartboard.

## 6. The balance radar — the reference implementation

The radar is the product's signature figure and the one place where getting the design wrong
tells the reader something false about themselves. It is specified exactly.

**Source of truth is `BalanceCalculator` and `Balance.kt`.** The widget computes nothing. Six
axes, in this order, clockwise from the top — the same order as `Today.kt`:

1. Productivity
2. Physical
3. Social
4. Financial
5. Educational
6. Spiritual

**Geometry** (identical on both platforms, matching `Draw.kt`):

- First axis at −90°, each next at +60°.
- Radius `0.82 × min(w,h)/2`.
- **Four** grid rings at 25/50/75/100%, `separator`, hairline.
- Six spokes, `separator`, hairline.
- Value figure: a **fan of wedges between adjacent tracked axes** — `accent` at 28% fill,
  `accent` 1.6pt stroke — not one closed polygon.
- Axis dot at each tracked vertex, 5pt, in the axis colour.

**Why a fan and not a polygon.** A closed polygon drawn through the tracked axes only still
draws an edge *across* each untracked spoke, at whatever middle radius the two neighbours
happen to meet — and a line crossing the financial spoke at half radius reads as "financial,
about 50%". The prototype made this obvious at a glance. A wedge fan leaves the untracked
wedge genuinely empty, so an untracked axis occupies no area at all.

**Axis colours** — the app's mapping, unchanged:

| Axis | Colour |
| --- | --- |
| Physical | `dataGreen` |
| Social | `dataCyan` |
| Financial | `dataGold` |
| Educational | `dataPurple` |
| Productivity | `label` |
| Spiritual | `label` |
| **any untracked axis** | **`separator`** |

**Untracked is the whole point.** An axis with `null` contributes no vertex and no wedge. Its
spoke ends in a **hollow 5pt ring in `separator` at the outer grid**, and both wedges that
would touch it are omitted. A tracked axis whose neighbours are both untracked keeps its dot
and stands alone, with its value carried by the row list. The reader sees a figure with a gap
in it, which is what the data says, instead of a spike into the centre, which says they
failed.

A radar with fewer than three tracked axes is not drawn at all. It shows `WidgetState.empty`
with the count of dimensions that have a source, because a two-point polygon is a line and a
line is a picture of nothing.

### Sizes

**Small (155×155 / 2×2).** Radar centred, `wMargin` all round. `WidgetHeader` above it, no
trailing. One line below: the count of tracked dimensions, `wDetail`. No legend — six
five-point labels at 11sp is unreadable and the colours carry no meaning without them. Taps
open `balance`.

**Medium (329×155 / 4×2).** Radar on the leading half, square, full height minus margins. On
the trailing half, six rows at `wStack`: a 6pt dot in the axis colour, the dimension name in
`wBody`, the value right-aligned in `wValue` with `monospacedDigit`. An untracked row shows a
hollow dot and the word **"Not tracked"** in `labelTertiary` — not a dash, not "0%". At AX3
the rows drop to the three lowest tracked dimensions plus a "+3 more" line.

**Large (338×354 / 4×4).** Header with the tracked count, then the radar, then six rows, then
a hairline, the **weakest tracked dimension** in one line, and one `WidgetAction`.

The radar **takes the slack**: it is the flexible block, rendered into whatever height the
fixed content leaves, with a floor of 76pt. Everything else is fixed. This is the only
composition that holds — the first draft put a 180pt radar above six rows *with progress bars*
plus a sentence plus two buttons, which measured 560pt of content in a 354pt canvas and
overflowed in every language, English included. The bars and the second button are gone; the
row list already carries the values and the action already carries the recommendation.

The recommendation never names an untracked dimension as weak.

**accessoryCircular.** `WidgetRing` of the mean of tracked axes, with the count in the
centre. Not a radar — a hexagon at 76pt is four grey pixels.

**accessoryRectangular.** `WidgetHeader` + the two lowest tracked dimensions as two
`WidgetBar` rows.

**accessoryInline.** One line: the weakest tracked dimension and its value.

### Accessibility

The chart is one accessibility element, not six. Its label is a complete sentence per axis,
in order, read from the typed values:

> "Balance today. Productivity 40 percent. Physical not tracked. Social 72 percent.
> Financial not tracked. Educational 55 percent. Spiritual 80 percent."

Never "chart", never "image", never a colour name. VoiceOver and TalkBack get the same
string from the same shared formatter.

## 7. The activity heatmap

A contribution grid of recorded activity, original to TafakkurAI: square cells, one accent,
no legend of colours without words.

- **Cell**: 10pt square, 2pt gap, `wFull` radius 2. Weeks run as columns, days as rows, the
  most recent week last — reversed under RTL layout.
- **Five levels**, by activity count against the reader's own recent median, not a fixed
  scale: `separator` (no record), then `accent` at 25 / 45 / 70 / 100%. A day with no record
  is a hairline cell, visibly different from a day with one activity.
- **Never a sixth colour.** Intensity is one hue. Category comparison belongs in a donut, not
  a heatmap.
- **Today's cell carries a 1pt `label` ring** so the reader can find the present without
  counting.

| Size | Range | Extra |
| --- | --- | --- |
| Small / 2×2 | 35 days (5×7) | header, streak count |
| Medium / 4×2 | 91 days (13×7) | header, month ticks, streak |
| Large / 4×4 | 365 days (53×7) at 6pt cells | month row, weekday labels, filter name, totals, `WidgetMiniBars` of the last 7 days |
| accessoryRectangular | 28 days | header + count |

History is read from persisted `ActivityEvent` records through a durable aggregation, never
from a capped in-memory recent list — a 365-day chart built from the last 200 events is a
drawing, not a record. Navigation events, widget renders, app opens and background syncs are
excluded from counts; see `AGENTS.md`.

Accessibility label: "Activity, last 91 days. 54 days recorded. Current streak 9 days.
Busiest day, 12 March, 7 activities." Not a per-cell traversal.

## 8. Layout archetypes

Sixty-odd widgets, seven layouts. A new widget picks an archetype; it does not invent one.

### A — Single value
Header, one `wDisplay` figure, one `wBody` caption, optional `WidgetRing` behind or beside.
*Small is the native size.* Medium adds a second value or a `WidgetMiniBars` strip; large is
wrong for this archetype — use D or E.
Widgets: XP, Level, Streak, Quran progress, Habit streak, Learning streak, Gratitude streak,
Sleep duration, Hijri date, Study timer.

### B — Countdown
Header, the event name in `wValue`, the native countdown in `wCountdown`, a
`ProgressView(timerInterval:)` / `Chronometer` line beneath, optional `WidgetDots`.
The time is always native. We never compute a remaining string into the snapshot — a
snapshot is minutes old by the time it renders.

**Granularity decides the mechanism, and the mechanism differs per platform.**

| | Minute granularity ("2 hr 13 min") | Second granularity ("2:13:47") |
| --- | --- | --- |
| iOS | one pre-dated timeline entry per minute | `Text(timerInterval:)` |
| Android | not reachable — see below | `Chronometer`, `setChronometerCountDown` |

Pre-dated entries cost no reload budget: WidgetKit renders each at its date without waking
the extension, and they share one snapshot, so an entry is a date and a few references. Cap
them at the snapshot's own `validUntilMs` window.

Android cannot do minute granularity at all. `ACTION_TIME_TICK` cannot be manifest-registered
past API 26, `updatePeriodMillis` floors at 30 minutes, `WorkManager` at 15, and per-minute
`AlarmManager` needs `SCHEDULE_EXACT_ALARM` and drains the battery. So an Android countdown
is a `Chronometer` and reads seconds. Do not paper over this: the platforms show the same
instant at different granularity, and that is the honest outcome, not a defect to hide.

What crosses the wire is the **instant**, never the sentence. A native surface must never
parse a clock time back out of a localized subtitle — the separator, the 12/24-hour choice
and the digits all change with the language.
Widgets: Next prayer, Suhoor, Iftar, Ramadan countdown, Eid countdowns, Focus timer,
Pomodoro, Break timer, Fasting day, Bedtime.

### C — Content
`WidgetArabic` or a `wBody` passage, `WidgetCitation` beneath in `wDetail`, up to two
`WidgetAction`s. The passage owns the tile; the header shrinks to a glyph on small.
*Medium and large are the native sizes.* Small shows the citation and the opening words only.
Widgets: Ayah of the day, Random ayah, Selected surah, Favorite ayahs, Hadith of the day,
Random hadith, Topic hadith, Daily knowledge, Daily reflection, Journal prompt, Gratitude
prompt, Word of the day, Arabic word of the day, Dhikr, Morning/evening adhkar.

### D — List
Header, two to six rows, each a leading state glyph, a `wBody` title, a trailing `wValue` or
a 48dp `WidgetAction`. Rows are separated by hairlines at the text inset, never by cards.
*Medium and large.* Small shows the count and the next row only.
Widgets: Prayer schedule, Today's habits, Today's tasks, Today's plan, Reviews due, Learning
goals, Budget progress, Savings goals, Today's expenses, Favorite hadith, Quick actions.

### E — Chart
Header, one figure (radar / heatmap / bars / donut / ring), a legend only where the size
allows words beside the colours, and a one-sentence reading of the chart.
Widgets: Balance radar, Activity heatmap, Weekly dhikr, Prayer progress, Expense graph,
Learning heatmap, Sleep consistency, Habit heatmap, Streak calendar, Category donut.

### F — Counter
A large `wDisplay` count against a target, `WidgetRing` or `WidgetBar`, and one deliberately
oversized `WidgetAction` — the +1. The tap target is the widest control in the kit: full
width, 48pt tall, because this is the one widget a person taps a hundred times.
Widgets: Interactive tasbih, Istighfar, Salawat, Multiple counters, Dhikr progress.

### G — Rotating
A slot that renders one of A–F per timeline entry, with the category glyph in the header so
the reader knows why they are seeing it, and one action: "Show another".
Widgets: Tafakkur Mix, What should I do now?

## 9. The two signature widgets

### "What should I do now?" / "Hozir nima qilay?"

Archetype G over C. One suggestion, stable across incidental redraws.

- **Small**: category glyph, the activity in `wValue` over two lines, duration in `wDetail`.
  Tap opens the activity. No buttons — 155pt does not hold two.
- **Medium**: glyph + "What should I do now?" header, the activity in `wValue`, one line of
  provenance in `wBody` — *why this*: "Asr in 40 minutes", "12 cards due", "Your weakest
  tracked dimension is social". Two actions: **Start** (primary, filled) and **Another**.
- **Large**: the above, plus two alternative suggestions as list rows, plus **Add to today's
  plan** and **Not this kind**.

Design rules with teeth:

- **Provenance is always shown.** A suggestion with no stated reason is a horoscope. Every
  recommendation carries the recorded fact it came from, and the widget prints it.
- **Showing a suggestion is not doing it.** No XP, no plan item, no activity event on render
  or refresh. "Start" opens the real flow; the flow records.
- **Never "you should".** Copy is an offer, not an instruction: "Read three ayahs", not "You
  haven't read Qur'an today".
- **Balance mode never calls an untracked dimension weak.** With fewer than three tracked
  dimensions, balance mode is unavailable and the widget says so rather than guessing.
- A suggestion that would message a person, record money, or mark worship complete is
  **never** executed from the widget. It opens a prefilled screen.

### Tafakkur Mix

Archetype G. The reader picks categories; the widget rotates through them.

- The header always names the current category, so a rotating widget is legible rather than
  random.
- Each entry renders in its own archetype at the configured size. The reader's theme, type
  size and language apply to all of them.
- Rotation is **requested, not promised.** Copy in the gallery says "about every two hours",
  never "every two hours", because neither OS guarantees it. See §11.
- Two instances with different category sets are independent, including their current item.

## 10. States

Every widget implements all six. They are `WidgetState` variants, not per-widget layouts.

| State | When | What it says | What it shows |
| --- | --- | --- | --- |
| **Loading** | first render after install, before the first snapshot | the kind name only | header + skeleton rows in `separator`; never a spinner |
| **Empty** | snapshot is current, this kind has no data | what belongs here + the next action | header, one sentence, one action |
| **Signed out** | `signedIn == false` | sign in to see this | header, one sentence, tap opens the app |
| **Stale** | the kind's validity window has passed | when it was last updated | header, one sentence; **personal text is cleared** |
| **Private** | a sensitive widget on a lock screen, or privacy preference on | the kind name and nothing else | header + a masked figure, no amounts |
| **Error** | corrupt or unsupported-schema snapshot | something went wrong, open the app | header, one sentence, tap opens the app |

Hard rules:

- **Stale clears personal text.** Android already does this and it is the model: an expired
  snapshot must never leave a cached finance figure or journal line on screen. The kind name
  comes back from the local string table, not from the snapshot.
- **Empty is not zero.** "No expenses recorded today" and "0 UZS spent" are different claims.
  Use the first unless the reader has actually recorded a zero.
- **Error does not show a code.** It says what to do.
- A state is never a blank tile. A blank tile reads as a broken widget.

### Validity, by class

One `validUntilMs` for a whole snapshot is why the prayer widget dies with the finance
widget (audit finding 9). Validity becomes per class:

| Class | Lives for | Why |
| --- | --- | --- |
| Schedule | 7 days of precomputed entries | prayer times are computed, not personal; a reader who has not opened the app for three days still needs Maghrib |
| Public content | 30 days | bundled ayah/hadith/vocabulary; nothing personal |
| Daily rotation | to local midnight | the daily ayah is daily |
| Personal | 24 hours | habits, plan, progress, learning |
| **Sensitive** | **to local midnight, 6 h cap** | finance and journal; the current behaviour, kept |
| Session | its own `expiresAtMs` | a live activity ends when it ends |
| Command | minutes | unchanged — owner + civil day + UUID |

**A sensitive class never borrows a longer window to keep a tile looking populated.** A
finance widget that has gone stale shows the stale state. That is the correct outcome.

## 11. Platform

### iOS

- Families per kind, not six for everything. A kind declares only the families where it has
  something to say; the accessory families are opt-in. Ten widgets × three accessory families
  in the Lock Screen gallery is noise.
- `AppIntentConfiguration` for every configurable kind; `StaticConfiguration` only where there
  is genuinely nothing to configure.
- `.containerBackground` for the background, so StandBy and tinted rendering work. In tinted
  mode the system desaturates: `.widgetAccentable` marks the glyph and the accent arc, and
  **no layout may depend on hue to be legible**, because tinted mode removes it.
- Countdowns through `Text(timerInterval:countsDown:)` and
  `ProgressView(timerInterval:countsDown:)` only.
- Actions through App Intents. A deep link navigates to a validated destination through
  `validatedSurfaceRoute`; a URL never performs a mutation.
- The extension reads the App Group snapshot. It does not open the app database.
- Live Activities: Lock Screen, Dynamic Island compact / minimal / expanded. **We do not draw
  a Dynamic Island anywhere else**, and nothing claims Dynamic Island support that has not
  been run on a device that has one.

### Android

- Responsive layouts via `SizeF` breakpoints: 2×2, 4×2, 4×4, plus 4×1 and 5×2 where the
  archetype reads at that aspect. `xml-v31` keeps the newer description and preview.
- The radar and heatmap render into a **bounded bitmap** for `setImageViewBitmap`, sized from
  the launcher's reported min width/height and capped — an oversized bitmap in a
  `RemoteViews` transaction is how a widget host kills a provider.
- Countdowns use `Chronometer`. No per-second service, no exact alarms for cosmetic refresh.
- `PendingIntent` is immutable, per widget id, carrying only a validated route or a named
  command.
- Dynamic colour is offered as part of *Match app* only where the reader has it enabled; our
  themes otherwise own the palette.
- Lock screen widgets exist on some devices and OS versions and not others. The gallery says
  "if your device supports it" and the sensitive kinds are excluded from lock-screen
  eligibility regardless.
- Doze: refresh is `WorkManager`, batched, and degrades to the stale state rather than
  retrying.

## 12. Accessibility

- **The container is the element.** One label, composed from the typed values by a shared
  formatter, read as a sentence. Charts are never traversed cell by cell.
- **Actions are labelled with verbs.** "Count one dhikr", "Mark Asr prayed", "Start focus
  session" — not "+1", not "Done".
- **Colour is never the only signal.** A completed prayer is a filled dot *and* the word
  "marked" in its label. An over-budget category is red *and* says "over".
- **Targets**: 44pt iOS, 48dp Android, measured, including the +1 control which is larger.
- **Dynamic Type to AX3** on every layout, with the documented degradation order.
- **Reduce Motion**: nothing to reduce, by design. Native countdowns remain, because a
  stopped clock is wrong rather than calm.
- **RTL**: full mirroring at Arabic and for any RTL app language — heatmap week order,
  progress direction, leading glyphs. The Arabic block is RTL regardless of app language.
- **Tinted and StandBy**: legible without hue.

## 13. What a widget may never do

Never: a gradient or glass layer under text, a shadow for decoration, a card inside a card,
our logo on every tile, an emoji as an interface icon, a drawn status bar or Dynamic Island,
a sample figure, a placeholder chart, a zero standing in for untracked, a percentage parsed
out of a translated string, a second XP rule, a mutation performed by a URL, a journal line
on a lock screen, a currency amount in a notification or a preview, an uppercase heading, a
third button on a small tile, or a promised refresh interval.

## 14. Review checklist

Before a widget is called done:

- [ ] One job, readable at arm's length; the squint test shows one winner.
- [ ] Every figure traces to a recorded action; untracked renders as absence.
- [ ] Tokens only — no literal colour, no local palette.
- [ ] Four type roles or fewer, two weights, `monospacedDigit` on anything that changes.
- [ ] Spacing from the four-value scale.
- [ ] All six states implemented and worded.
- [ ] Stale clears personal text.
- [ ] Default and AX3 both laid out; degradation order followed.
- [ ] Light and dark, every theme the kind offers, plus tinted and StandBy on iOS.
- [ ] RTL mirrored; Arabic in Amiri Quran with room for harakat.
- [ ] One accessibility sentence from typed values; actions labelled with verbs.
- [ ] Targets measured at 44pt / 48dp.
- [ ] Every action goes through the shared domain workflow and emits one `ActivityEvent`.
- [ ] Rendering or refreshing awards nothing.
- [ ] Four languages, identical key sets, longest string still fits.
