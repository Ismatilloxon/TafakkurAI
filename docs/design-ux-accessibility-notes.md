# UX and accessibility changes in the redesign

What actually changed for a person using the app, and why. Grouped by the problem, not by file.

## Reading

- **Arabic now renders correctly.** Scripture was set in the interface serif, which has no Arabic
  coverage and silently dropped every harakat — a vowelled ayah appeared unpointed. All Arabic now
  goes through `TfArabic`, which uses the bundled Amiri Quran face, with line height set from the
  text's own size because Arabic marks need vertical room Latin copy does not.
- **Arabic that merely repeats a label is hidden from VoiceOver.** A surah's Arabic name beside its
  translated name was read out twice, the second time in a language the reader may not have chosen.
- **Type scales with the reader's setting.** Every role is declared in `sp` and 424 arbitrary sizes
  were snapped onto the platform scale, so "large text" now produces the platform's own steps
  instead of 37 sizes between 9.5 and 56. Fixed-height containers cap scaling at 1.3× rather than
  clipping.
- **Headings stopped shouting.** 298 catalog strings across four languages and 26 call sites used
  uppercase, mono and letter-spacing for decoration. Uppercase defeats screen-reader pronunciation
  heuristics and slows sighted reading; genuine acronyms (BMI, HRV, REM, PDF, OTP, SMS) were kept.

## Hitting things

- **44pt targets.** Rows are 44pt minimum (58pt with a subtitle); the back control and bar buttons
  keep the platform target even where their glyph is small.
- **One target per row.** A toggle row is toggleable as a whole with the switch drawn, not nested —
  previously a row and its switch were two separate nodes with two announcements.
- **Press feedback is opacity, not a bounce.** `pressScale` dips of 0.90 made controls feel like
  toys and, worse, moved the target under a finger already on it; everything now dims, and any
  remaining `pressScale` is floored at 0.98.
- **Destructive controls ask first,** name what will be deleted, and sit in the destructive tint
  with wording that repeats the action.

## Being told what is happening

- **Transient messages are announced.** The feedback banner is a polite live region and plays the
  matching system haptic once per message; it used to be a silent Material-style bar.
- **Selection and state are spoken.** `a11y.selected` / `a11y.not_selected` as state descriptions on
  choice rows and task rows, `a11y.busy` on a loading primary button, progress reported through
  `ProgressBarRangeInfo` on the ring gauge.
- **A loading button keeps its label.** It no longer swaps the label for a spinner, so a reader does
  not lose the name of the thing they are waiting for.
- **Account deletion states its stage in words** in the group's footer, as a live region, instead of
  leaving a disabled control with no explanation.
- **Colour is never the only signal.** Sync status, task priority, prayer state and feedback type
  each carry a word or glyph alongside the hue.

## Motion

- Nothing loops forever. The breathing orb, the three expanding onboarding rings, the pulsing
  gradient core and the draining snackbar rule were motion with nothing to report; they are still
  marks now.
- What remains is 150–250ms, ease-out in, ease-in out, and every animation has a Reduce Motion path.
- The activity indicator snaps to whole steps and holds still under Reduce Motion.

## Structure

- **Grouped lists replaced mosaics of cards.** The More hub was twelve equal-looking tiles with no
  hierarchy; Settings, Profile, Today's customize board and the task list were cards around every
  item. A list gives each row a name, one line of explanation and a disclosure, and lets the eye run
  down one column.
- **Cards inside cards are gone** in the migrated screens — the group is the card, the items are not.
- **Empty, error and offline states are shared,** so the same failure looks the same everywhere and
  each one says what happened and what to do next.

## Honesty

- No drawn status bar, notch, home indicator or permission prompt — four such components existed and
  were deleted.
- No sample balances, fake social or finance figures, or decorative charts; Today's blocks read from
  the real stores and say "not tracked" rather than inventing a number.
- Sparkles are no longer a stand-in for AI; the AI entry points use a conversation glyph, and the
  Today tab icon is a sun rather than a sparkle.

## Still open

- Screens marked "swept" in the migration checklist have correct tokens but their structure has not
  been redesigned row by row.
- Contextual haptics exist on toggles, choice rows, the task row, the feedback banner and the habits
  snackbar; other completion and selection sites still play nothing.
- Simulator review across all seven palettes, both appearances, Dynamic Type extremes, VoiceOver,
  Reduce Motion and RTL has not been completed.

## What the Simulator review changed

The app was built and run on an iPhone 18 Pro simulator against a local backend. Six things only
showed up once the real data was in front of the screen:

- **The first screen said nothing.** With no location, the prayer ring drew `--:--` inside a 268pt
  circle, so a third of the opening screen was a hero with no content in it. The ring now stands
  down when there is no schedule; the prayer block below already names itself, explains that
  location is needed and carries the action.
- **Six colours down one scroll.** Each block on Today carried a coloured dot for its life
  dimension — purple, blue, amber, green — which said nothing the heading beside it did not. The
  dots are gone; dimension colour stays in the balance chart, where it carries data.
- **The explanation came before the name.** Large titles put their subtitle above the title, so
  the palest, smallest line was read first. The title leads now, and is announced as a heading.
- **Full-bleed rows.** The subject and lesson lists in Learn ran edge to edge with gaps between
  them while every neighbouring group was inset. They are inset and clipped like the rest.
- **An empty list with no way out.** With no tasks, Productivity showed one grey sentence and no
  control anywhere on screen. The empty state now carries the add action.
- **Nineteen shouting strings.** The Uzbek Latin catalogue still held ALL-CAPS values —
  `OXIRGI OʻQILGAN`, `TOʻXTANG · SEZING · TAFAKKUR QILING` — which the other three catalogues had
  already dropped. They are sentence case now.
