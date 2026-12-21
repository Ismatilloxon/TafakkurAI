# Widget design audit — what exists, what diverges

Read before touching `iosApp/TafakkurWidgets/`, `androidApp/.../surfaces/`, or
`shared/.../surfaces/`. This records what the widget layer actually renders today, measured
against `docs/design-system.md` and the product invariant in `AGENTS.md`. Findings are ordered
by how much they mislead the user, not by how hard they are to fix.

## What exists

| Layer | Files | State |
| --- | --- | --- |
| Shared model | `surfaces/domain/NativeSurfaceModels.kt` | `NativeSurfaceSnapshot` → `SurfaceCard` → `SurfaceItem`; **display strings only** |
| Shared factory | `surfaces/data/SurfaceSnapshotFactory.kt` | builds cards from feature stores |
| Shared commands | `surfaces/data/SurfaceCommandHandler.kt` | 14 named commands, owner + civil-day validated, UUID ids |
| iOS widgets | `TafakkurWidgets.swift` | 10 `StaticConfiguration` widgets + 1 Live Activity, all 6 families each |
| iOS design | `SurfaceDesign.swift` (176 lines) | one hardcoded dark palette, `SurfaceBar`/`SurfaceRing`/`SurfaceHeader`/`SurfaceRadar` |
| iOS views | `SurfaceWidgetView.swift` (341 lines) | all families, all 10 kinds, one file |
| Android widgets | `surfaces/SurfaceWidgets.kt` (207 lines) | 10 providers, one `RemoteViews` layout, height-driven density |
| Android layouts | `res/layout/surface_widget*.xml` (6 files) | header + items + actions + progress |
| Widget copy | `NativeSurfaces.strings` ×4, `strings.xml` ×4 | 30 / 31 keys, four languages each, parity currently holds |

Ten widget families are registered and stable: `today`, `prayer`, `quran`, `habits`, `dhikr`,
`reviews`, `learning`, `journal`, `finance`, `balance`. Those identifiers
(`tafakkur.<kind>` on iOS, the provider classes on Android) are **installed on users' home
screens**. They are frozen. New work adds identifiers; it never renames these.

## Findings

### 1 — The radar reports untracked as measured zero (blocking)

`Balance.kt` is explicit: a dimension with no data source reports `null`, and `Today.kt`
draws a null axis in `c.sep`, the hairline colour, so it reads as absent. The widget radar
has no null: `SurfaceRadar` takes `[Double]`, and an untracked dimension arrives as `0`,
collapsed to the centre and drawn inside the filled accent polygon. On a widget, a person
with no finance source sees a measured failure on the financial axis.

`AGENTS.md` names this directly — *"Render missing values distinctly from real zero values.
Do not let the chart imply missing data is a measured failure."*

Fix: `SurfaceRadar` takes `[Double?]`; a null axis draws no vertex contribution and its spoke
terminates in a hollow hairline tick at the outer ring.

### 2 — Chart values are parsed out of localized percentage strings (blocking)

```swift
var meterValue: Double? {
    guard subtitle.contains("%") else { return nil }
    ...
}
```

`SurfaceItem.meterValue` reads a number back out of a formatted subtitle. It breaks on
Russian (`84 %`, non-breaking space), on Arabic-Indic digits — the `٠`-only guard then a
`wholeNumberValue` reduce is not a parser — and on any future copy change. It also means the
chart silently blanks whenever a translator moves the percent sign.

`AGENTS.md`: *"Do not derive chart values by parsing localized percentage strings."*

Fix: `SurfaceItem` carries `value: Double?` and `valueKind` as typed fields; the formatted
subtitle stays for display only.

### 3 — Android has no radar (blocking for the stated parity requirement)

`SurfaceWidgetRenderer.render` emits a header, a `ProgressBar`, a list of
`surface_widget_balance_item` rows and actions. The balance widget is a grid of values.
iOS draws a hexagon. The same product shows two different things.

Fix: a shared bitmap radar painter in `androidMain`, drawn into a bounded bitmap for
`RemoteViews.setImageViewBitmap`, reading the same typed axes as iOS.

### 4 — The widget palette is a second design system

`SurfaceDesign` hardcodes one palette (Sukut dark) as raw `Color(red:green:blue:)` literals
and gives every widget kind its own accent — teal, gold, sky, green, purple, rose, amber —
none of which are the palette's `accent`, and none of which track the seven app palettes a
reader has already chosen. `cardBackground` is a `LinearGradient`, which `docs/design-system.md`
lists under *What this system does not do*.

It also carries an `"emotional"` balance key. There is no emotional dimension; `Balance.kt`
returns exactly six — productivity, physical, social, financial, educational, spiritual.

Fix: generate widget tokens from `TfColors`, one accent per theme, kind identity through the
glyph and the data colours, not through seven private accents. See
`docs/widget-design-system.md`.

### 5 — Per-widget configuration does not exist

Every iOS widget is a `StaticConfiguration`. Two Quran widgets on one screen are identical;
a reader cannot have "daily ayah" beside "memorization progress". Android has no
configuration activity. The scope calls for per-instance theme, size, language, source,
selected surah/habit/goal/dhikr, and privacy — none of it is expressible today.

Fix: `AppIntentConfiguration` on iOS, a configuration activity on Android, both reading one
shared `WidgetConfiguration` model keyed by instance id.

### 6 — One view file renders ten kinds across six families

`SurfaceWidgetView.swift` switches on `widgetFamily` and on kind in the same 341-line file.
Every widget declares all six families, including the three accessory families, so each of
the ten appears in the Lock Screen gallery whether or not it has anything useful to show at
that size. `docs/design-system.md` requires reusable components composed by a screen; the
widget layer has four components and one monolith.

Fix: a component kit (`WidgetKit/Components/`), one view file per family tier, and per-kind
family declarations.

### 7 — Balance labels and details are hardcoded English in the domain

`Balance.kt` returns `"Physical"`, `"Not tracked yet — no activity or sleep data recorded."`
and `"$prayers of 5 prayers marked today · dhikr …"` as literal strings inside `commonMain`.
The widget renders them verbatim, so a Russian reader gets English on the balance widget.

`shared/AGENTS.md`: *"No literal user-facing text in composables, ViewModels, domain errors,
notifications, AI action labels, accessibility semantics, or sample/default content."*

Fix: `BalanceScore` carries a key and typed detail inputs; formatting moves to the catalog.
This is a domain change, not a widget change, and it is why the widget cannot be fully
localized on its own.

### 8 — Widget copy lives outside the catalog parity test

Widget strings are in `NativeSurfaces.strings` (4 locales) and `strings.xml` (4 locales).
The build's parity test covers `CatalogEn/UzLatn/UzCyrl/Ru`. The native tables are at 30 and
31 keys and currently agree, but nothing fails the build when a fifth widget ships with an
English-only label.

Fix: generate both native tables from the shared catalog, and extend the parity test to the
generated output.

### 9 — Snapshot validity is one window for every kind

`validUntilMs` is a single deadline for the whole snapshot. A prayer schedule, a daily ayah
and a finance figure expire together, so a reader who has not opened the app since morning
loses the prayer widget as well as the private one. The converse risk is worse: extending
the window to keep prayer alive would extend it for finance and journal too.

Fix: per-class validity — schedule, public content, daily rotation, personal, sensitive,
session — on the snapshot, not one field. Design in `docs/widget-design-system.md` §9.

### 10 — Things that are already right

Worth stating so they are not "fixed" away:

- Command validation (`isValidFor`) checks owner, civil day, UUID shape, command allow-list
  and payload length. Keep it exactly as is.
- `validatedSurfaceRoute` rejects external destinations and bounds every route pattern.
- Android clears the personal title on a stale snapshot rather than leaving cached finance
  or journal text on screen. That behaviour is the model for every sensitive surface.
- Android sizes against `fontScale` and recomputes what fits, so large text degrades by
  dropping detail rather than clipping.
- Content descriptions are composed from title + subtitle + detail, and progress carries a
  spoken percentage.

## Checked against a prototype

[`docs/prototypes/widget-prototype.html`](prototypes/widget-prototype.html) draws every
archetype at true widget size from the same tokens, type roles and copy, with a measuring pass
over 480 combinations of text size, language, theme, tracked/untracked data and layout
direction. It found three defects in the first draft of the design itself, before any of it
reached Swift or Kotlin:

- the radar's value polygon drew an edge across every untracked spoke, which reads as a value
  where there is none — it is now a fan of wedges;
- the large balance layout specified 560pt of content for a 354pt canvas and overflowed in
  every language;
- the degradation order at large text was written but not mechanised, so Uzbek and Russian
  clipped at AX3 wherever English merely fitted.

The prototype is design material. It is not built, shipped or referenced by the app, and it is
the only file in the repository allowed to contain sample figures.

## Order of work

Findings 1, 2 and 7 are correctness, and 3 depends on 1 and 2. Nothing in the visual design
can be trusted until the snapshot carries typed values, so the typed-model change leads.

1. Typed snapshot values (2) → nullable radar axes (1) → Android radar (3)
2. Token generation from `TfColors` (4), component kit (6)
3. Balance localization (7), catalog-generated widget copy (8)
4. Per-instance configuration (5), then the gallery
5. Per-class validity (9)
