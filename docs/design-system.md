# TafakkurAI design system

One system, shared by every screen on both platforms. A screen composes components; it does not
restyle them. If something here is missing for a screen you are building, add it here rather than
inventing it locally — a second system is how the product drifted the first time.

Everything lives under `shared/src/commonMain/kotlin/com/example/tafakkurai/ui/`.

The home-screen and lock-screen surfaces extend this system rather than restate it:
`docs/widget-design-system.md` (tokens, themes, the component kit, layout archetypes, the
balance radar and heatmap specs), `docs/widget-gallery-ux.md` (the in-app gallery),
`docs/widget-ui-copy.md` (widget copy in four languages) and `docs/widget-design-audit.md`
(what the widget code does today, and where it diverges from both).

| File | What it holds |
| --- | --- |
| `Theme.kt` | `TfColors`, the seven palettes, `LocalTf` |
| `Type.kt` | `TfType`, the text roles, `T`, the Arabic face |
| `Tokens.kt` | `TfSpace`, `TfLayout`, `TfRadius`, `TfShapes`, `TfStroke`, `TfMotion`, `TfPress` |
| `Kit.kt` | `TfText`, press behaviour, `Card`, `Pill`, `Segmented`, `ProactiveCard` |
| `Draw.kt` | hairlines, `TfActivityIndicator`, `RingGauge`, `RadarChart`, `MiniBars` |
| `Chrome.kt` | `BackBar`, `TTabBar`, avatars, chat surfaces, the hub launcher |
| `Haptics.kt` | `TfHaptic`, `rememberHaptics()` (iOS and Android actuals) |
| `components/` | fields, buttons, lists, sheets, alerts, states, Arabic |

## Colour

Colour is semantic. A screen asks for the role it means, never for a hue.

```kotlin
val c = LocalTf.current
TfText(title, T.body, c.label)            // yes
TfText(title, T.body, Color(0xFFEDEDED))  // no
```

| Group | Roles |
| --- | --- |
| Surfaces | `background`, `groupedBackground`, `surface`, `surfaceSecondary`, `surfaceElevated`, `chrome` |
| Labels | `label`, `labelSecondary`, `labelTertiary`, `labelQuaternary`, `placeholder` |
| Lines | `separator`, `separatorSubtle`, `border` |
| Interactive | `accent`, `accentMuted`, `onAccent`, `fill`, `fillSecondary`, `selection`, `focus`, `disabled` |
| Meaning | `success`, `warning`, `destructive`, `info` |
| Data | `dataGold`, `dataGreen`, `dataCyan`, `dataPurple`, `dataRose` |

The data colours are for charts and categories the user has chosen — never for decoration, and
never as a second accent. Meaning colours never carry meaning alone: a destructive row is also
worded as destructive, a warning also says what is wrong.

The older raw names (`fg`, `fg2`, `bg0`, `card`, `sep`, `gold`, `danger`, …) remain as read-only
aliases so that unmigrated files keep compiling. They are not deprecated by annotation on purpose
— thousands of warnings would bury real compiler output — but no new code should use them.

### The seven palettes

Each is a complete, art-directed pair of surfaces, labels and one accent, derived from a single
hue family so all seven behave identically under the same component.

| Key | Reads as | Accent |
| --- | --- | --- |
| `sukut` | neutral slate, near-black | indigo `#828FF7` |
| `fajr` | warm charcoal, dawn | green `#21AF93` |
| `maghrib` | brown-black, dusk | amber `#E08A4B` |
| `zumurrad` | deep green | emerald `#34C58A` |
| `sama` | navy | cyan `#68C3D6` |
| `noor` | warm mushaf paper | green ink `#15704D` |
| `sahifa` | cool page | teal ink `#0D7667` |

A reader chooses one light palette and one dark palette; `AppearanceMode` decides which is live.

## Type

Apple's eleven text styles at platform sizes, line heights and tracking, declared in `sp` so they
scale with the reader's own text-size setting.

```kotlin
TfText(heading, T.title2, c.label)
TfText(detail, T.footnote, c.labelSecondary)
```

`largeTitle` `title1` `title2` `title3` `headline` `body` `bodyEmphasized` `callout`
`subheadline` `subheadlineEmphasized` `footnote` `footnoteEmphasized` `caption1` `caption2`,
plus product roles: `sectionHeader`, `sectionFooter`, `rowValue`, `readingBody`, `readingTitle`,
`translation`, `numeric`, `numericLarge`.

Rules that are not negotiable:

- Section headings are **sentence case**. No uppercase, no letter-spaced mono eyebrows.
- Nothing is heavier than SemiBold except `largeTitle` and `title1`, which are Bold on the
  platform too.
- Figures that must align in a column use `numeric`/`numericLarge`; prose never does.
- A fixed-height container calls `style.limitScaling(1.3f, fontScale)` instead of refusing to grow.

### Arabic

`TfArabic` / `TfArabicOrnament` (`components/TfArabic.kt`) render Arabic in **Amiri Quran**,
the only bundled face that renders harakat. Nothing else may render scripture — the interface
serif silently drops the marks, which turns a vowelled ayah into an unpointed approximation.

```kotlin
TfArabic(ayah.arabicText, sizeSp = 29f, color = c.label, lineHeightMultiplier = mushaf.lineHeight)
```

## Space, size, radius, line

`TfSpace` — `xxs 2`, `xs 4`, `sm 8`, `md 12`, `lg 16`, `xl 20`, `xxl 24`, `xxxl 32`.

`TfLayout` — `screenMargin 20`, `rowInset 16`, `separatorInsetWithIcon 52`, `sectionGap 28`,
`rowHeight 44`, `rowHeightSubtitle 58`, `touchTarget 44`, `navBarHeight 44`, `tabBarHeight 49`.

`TfRadius` — `control 14`, `group 16`, `button 18`, `sheet 22`, `full 999`; use `TfShapes`.

`TfStroke.hairlinePx = 1f` is **one device pixel**, converted through `LocalDensity`. `0.5.dp` is
1.5 physical pixels at 3x and renders as a grey smear; use `hairlineThickness` or the
`drawBottomHairline` / `drawTopHairline` / `drawHairline` modifiers.

## Motion

`TfMotion` — `quick 150`, `standard 250`, `emphasized 350`, with `easeOut` for entering, `easeIn`
for leaving, and `spring()` for anything that follows a finger. Motion explains where something
came from. Nothing loops forever, nothing pulses for atmosphere, and every animation has a
Reduce Motion path (`rememberReducedMotion()`).

Press feedback is **opacity**, not scale: `Modifier.tfPressable` for a control,
`tfPressableSurface` for a row that highlights. `pressScale` survives for roughly three hundred
unmigrated call sites and now floors any requested scale at `TfPress.subtle` (0.98) — a deep dip
is a toy, and the platform does not do it.

## Components

### Lists — the structural default

`TfSection` is how a screen is built unless it has a reason not to be. One rounded `c.surface`,
true hairlines between rows at the text inset, a sentence-case header and a footer that explains
the group in a sentence.

```kotlin
TfSection(header = tr("settings.interface.section"), footer = tr("settings.sync.detail")) {
    item { TfNavigationRow(title = tr("settings.appearance"), value = current, onClick = openAppearance) }
    items(languages) { lang -> TfChoiceRow(title = lang.label, selected = lang.active, onClick = { pick(lang) }) }
}
```

Rows: `TfNavigationRow`, `TfToggleRow`, `TfChoiceRow`, `TfValueRow`, `TfActionRow`, `TfCustomRow`,
plus `TfRowIcon` (the one systematic icon tile) and `TfSwitch` (51×31pt, 27pt thumb).

Inside a `LazyColumn`, where `TfSection` cannot own the scrolling, use `TfPlainRow` per item: it
paints the shared surface and the hairline below every row but the last, and the caller clips the
first and last to `TfShapes.groupTop` / `groupBottom` so a long virtualised index — the 114 surahs,
a deck of cards — still reads as one group. A row that opens something takes
`Modifier.tfPressableSurface(onClick, resting = c.surface, contentDescription = …)`.

`TfCollapsingTitle` is the large title that shrinks into the bar as a screen scrolls, the way the
platform's own navigation title does.

### Buttons

Five levels, and **at most one filled button visible at a time**: `TfPrimaryButton`,
`TfTintedButton`, `TfSecondaryButton`, `TfPlainButton`, `TfIconButton` (content description
required), with `TfActionButton` as the full-width primary and `TfAddButton` for "add another".
Sizes `Small 32`, `Medium 44`, `Large 50`. A loading primary keeps its label in place and refuses
taps; it does not become a spinner.

### Fields

`TfField` (standalone), `TfFormField` (inside a group, no box of its own), `TfProseField`
(borderless writing surface in `readingBody`). `TfFieldKind` picks keyboard, capitalisation and
autocorrect; `TfFieldState` covers Normal, Validating, Invalid, ReadOnly, Disabled. An error
appears under the field as a sentence, is announced through `semantics { error(...) }`, and never
discards what was typed.

### Sheets, alerts, feedback

`TfSheet` with `TfDetent` (Small/Medium/Large), a grabber that drags to dismiss, and a scrim.
`TfAlert` / `TfConfirmationDialog` / `TfActionSheet` build native alerts: two actions side by
side, three or more stacked, Cancel last. Transient messages are the compact capsule in
`GlobalFeedbackHost` with a matching haptic — not a Material snackbar.

### States

`TfLoadingState`, `TfInlineLoading`, `TfSkeleton`, `TfEmptyState`, `TfNoResultsState`,
`TfErrorState`, `TfInlineError`, `TfOfflineState`, `TfSyncState`, `TfPermissionState`. Every
screen that can be empty, slow, offline or broken uses them; none invents its own.

## What this system does not do

Never: AI gradients, glows, glassmorphism, cards inside cards, a card around every item,
decorative gradient or pill buttons, shadows for decoration, coloured icon containers chosen at
random, sparkles as a symbol for AI, emoji as interface icons, uppercase section headings,
marketing copy inside the app, fake figures or placeholder data, animation added to look busy,
or a drawn status bar, notch, home indicator or permission prompt.

## Localisation and accessibility

Every user-visible string — labels, errors, empty states, accessibility descriptions, units —
comes from the catalogs, and `CatalogEn`, `CatalogUzLatn`, `CatalogUzCyrl` and `CatalogRu` must
hold identical key sets; a test fails the build when one falls behind. Controls carry a content
description, selection state is announced with `a11y.selected` / `a11y.not_selected`, busy state
with `a11y.busy`, and anything that changes on its own is a polite live region.
