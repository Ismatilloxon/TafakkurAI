# Design migration checklist

State of the redesign, file by file. "Migrated" means the file takes its colour, type, spacing,
radius, press behaviour and structure from the system in `docs/design-system.md` and carries none
of the banned treatments. "Swept" means the file was corrected by the global passes (type scale,
spacing scale, radii, gradients, borders, shouted labels, sparkles, glows) but its structure was
not redesigned row by row.

## Foundations

| Item | State |
| --- | --- |
| `ui/Theme.kt` — semantic `TfColors`, seven palettes, compatibility aliases | Rebuilt |
| `ui/Type.kt` — Apple text roles, reading serif, Amiri | Rebuilt |
| `ui/Tokens.kt` — space, layout, radius, stroke, motion, press | New |
| `ui/Haptics.kt` + iOS/Android actuals | New |
| `ui/Draw.kt` — true hairlines, activity indicator, gauges | Rebuilt; `AmbientGlow`, `Sparkline` deleted |
| `ui/Kit.kt` — text, press, card, pill, segmented, proactive card | Rebuilt |
| `ui/Chrome.kt` — bars, tab bar, avatars, chat, hub | Rebuilt; `TStatusBar`, `Notch`, `HomeIndicator`, `TopGlow` deleted |

## Components

| Component | State |
| --- | --- |
| `TfList.kt` — sections and all row kinds, switch | New, the structural default |
| `TfButtons.kt` — five-level hierarchy | Rebuilt; `TfActionButton.kt` folded in |
| `TfTextField.kt` — kinds, states, form and prose fields | Rebuilt |
| `TfSheet.kt` — detents, grabber, headers | New; `TfBottomSheet.kt` deleted |
| `TfConfirmationDialog.kt` — alerts and action sheets | Rebuilt |
| `TfStates.kt` — loading, empty, error, offline, sync, permission | Rebuilt |
| `TfSettingsRows.kt` | Reduced to wrappers over `TfList` |
| `TfPaletteGrid.kt` | Rebuilt |
| `TfArabic.kt` | New |
| `TfSetup.kt` — setup scaffold, choice group | Rebuilt |
| `TfProviderButton.kt` | Rebuilt |
| `TfBackButton.kt` | Rebuilt |
| `TfSignOutSection.kt`, `TfAccountDeletionSection.kt`, `TfPublicLegalLinks.kt` | Rebuilt onto `TfSection` |
| `TfInfoRow.kt` | Deleted — no call sites remained |
| `GlobalFeedbackHost.kt` | Rebuilt: capsule + haptic, no Material snackbar |

## Screens

| Screen | State |
| --- | --- |
| `screens/Settings.kt` | Migrated — grouped sections throughout |
| `screens/Appearance.kt` | Migrated |
| `screens/Profile.kt` | Migrated — stats, details and language as sections |
| `screens/Common.kt` | Migrated — shared scaffolding, `StatTile` de-carded |
| `screens/More.kt` | Migrated — the 12-tile mosaic is now grouped lists |
| `screens/Today.kt` | Header, habit block, adhkar block and customize board migrated; remaining blocks swept |
| `screens/QuranDhikr.kt`, `Hifz.kt`, `AyahReaderScreen.kt` | Arabic migrated to Amiri; rest swept |
| `quran/presentation/*` | Arabic migrated to Amiri; rest swept |
| `screens/Gratitude.kt` | Module primitives folded into the system (`GTop`, `GOverline`, `GPrimaryButton`, `GField`, `GIconBtn`); rest swept |
| `habits/ui/*` | Parallel system folded in: card surface, switch, button, section heading, snackbar; `HeroGlow`, `MeasuredBox` deleted |
| `onboarding/*` | Decorative glow deleted, hero mark made still, setup frame rebuilt; copy swept |
| `screens/Journal.kt` | Migrated — error, empty and no-results states are the shared ones |
| `screens/Productivity.kt` | Migrated — the task list is one grouped section; the row toggles as a whole, with a haptic and a spoken state |
| `screens/Physical.kt` | Migrated — today's activities are one grouped list with a destructive remove action per row |
| `screens/Finance.kt` | Migrated — budgets are one grouped list; deleting a budget is a row action, not red text inside a card |
| `screens/Thoughts.kt` | Migrated — loading, error, empty and load-more states are the shared ones; circle chips use the recessed fill |
| `screens/Coach.kt` | Migrated — the duplicate title and decorative orb are gone, the privacy line states where answers come from, thinking is the shared inline loading state |
| `screens/QuranQuiz.kt` | Migrated — the surah list is one continuous grouped surface; the Arabic name uses Amiri |
| `screens/Flashcards.kt` | Migrated — decks and cards are grouped lists; the three per-card actions sit side by side instead of three rows tall |
| `screens/Hifz.kt` | Migrated — the surah list is one grouped surface with a destructive remove per row |
| `screens/QuranDhikr.kt` | Migrated — the 114-surah index and the dhikr catalogue are grouped lists; filter chips use the accent fill |
| `habits/ui/HabitsScreen.kt` | Migrated — slot headings are sentence case in the footnote role, the empty filter uses the shared empty state, filter chips are filled rather than outlined |
| `screens/Gratitude.kt`, `Journal.kt` | Entry cards set in the reading role; the mood pill is now a quiet line |
| `screens/Learn.kt` | Fixed in Simulator review — the subject and lesson lists were full-bleed slabs with gaps; they are inset and clipped like every other group |
| `screens/Productivity.kt` | Fixed in Simulator review — an empty task list showed one grey sentence and no way to add a task; it now carries the add action |
| `prayer/CircularProgressView.kt` | Fixed in Simulator review — with no location the 268pt ring drew "--:--" across a third of the first screen; it collapses to one line |
| `ui/Kit.kt` `LargeTitle` | Fixed in Simulator review — the subtitle was an eyebrow above the title; it now follows the title, which is announced as a heading |
| `screens/Common.kt` `AspectHeading` | Fixed in Simulator review — the per-block colour dot on Today is gone; dimension colour stays in the balance chart |
| `screens/More.kt` | Fixed in Simulator review — sections were 4pt apart, so each footer read as the next section's eyebrow; the gap is the section gap |
| `screens/Spiritual.kt`, `MushafPageView.kt` | Swept |
| `flashcards/presentation/*` | Migrated — library, deck rows, statistics and module primitives (`FcStateCard`, `FcStatTile`, `StudyButton`, `ToStudyPill`, `FcSectionLabel`, `FcChip`, `Hairline`) folded into the system |
| `sleep/ui/*` | Migrated — empty, loading and error states, primary button, nap rows, privacy note |
| `learning/presentation/LocalLearningHomeScreen.kt` | Migrated — five one-row cards became one grouped list |
| `ai/presentation/LocalAiSettingsCard.kt` | Migrated — two switch rows, a stored-data value row, training as a row action, and the irreversible actions in their own destructive group |
| `surfaces/presentation/NativeSurfacePrivacyCard.kt` | Migrated — its own group, consequence in the footer |
| `settings/presentation/SettingsDeletionRecoveryScreen.kt` | Migrated — large title, announced as a heading |
| `learning/presentation/*` (rest), `social/presentation/*`, `surfaces/presentation/SurfaceBalanceScreen.kt` | Swept |

## Global passes applied

| Pass | Result |
| --- | --- |
| Fake system chrome | 4 components deleted; they had no call sites |
| Ambient glows | 11 call sites + the component removed |
| Hero glows (habits) | 3 call sites + the component removed |
| Onboarding glow | 5 call sites + the component removed |
| Sparkles as an AI symbol | 15 replaced; 2 legitimate uses left (icon map, user-selectable habit icon) |
| Gradients | 33 → 0 |
| Decorative borders | 49 removed (selection borders kept) |
| Shouted labels in catalogs | 298 strings rewritten to sentence case across 4 languages; acronyms preserved |
| Uppercase at the call site | 26 removed (initials and domain-level `uppercase()` untouched) |
| Heading faces and sizes | 49 snapped to the platform scale, duplicate display role dropped |
| Remaining type sizes | 424 snapped to the platform scale |
| Spacing values | 722 snapped to the 4-point scale |
| Corner radii | 144 snapped to the token scale |
| Shadows | none found |

## Not yet done

- Row-by-row redesign of the screens marked "swept" — their structure still predates the system
  even though their tokens no longer do.
- Contextual haptics at interaction sites. `rememberHaptics()` is wired into the global feedback
  banner and the habits snackbar only; selection, completion and toggle sites still play nothing.
- Swipe actions on list rows outside the habits module.
- Simulator review across all seven palettes, both appearances, Dynamic Type extremes, VoiceOver,
  Reduce Motion and RTL.

| Catalogues | 19 ALL-CAPS values in Uzbek Latin set in sentence case; English, Uzbek Cyrillic and Russian held none |
