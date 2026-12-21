# Widget gallery — UX design

A place inside TafakkurAI where a reader browses every widget, sees it with their own data,
configures it, and is told how to put it on their home screen. Neither platform lets an app
add a widget by itself on iOS, and only some Android launchers allow pinning, so the gallery's
real job is **choose and configure**, with installation as honest guidance rather than a
promise.

Design authority for this screen: `docs/design-system.md` for every component, and
`docs/widget-design-system.md` for everything drawn inside a preview. The three screens below
are drawn at 393pt in [`docs/prototypes/widget-prototype.html`](prototypes/widget-prototype.html).

## 1. Where it lives

Two entry points, one destination:

- **Settings → Widgets.** A `TfNavigationRow` with the count of configured widgets as its
  value — "4 configured" — so a reader who has set some up sees that without entering.
- **More → Widgets.** The same row, in the hub.

No tab, no onboarding interruption, no badge. A widget gallery is a thing you go looking for.

## 2. Structure

```
Widgets                                  (gallery)
├── Search
├── Your widgets            (only when ≥1 configured)
├── Featured               (3–4, curated, scroll row)
├── Recommended for you    (only with a stated reason)
└── Categories             (17 rows)
        └── Category                     (list of kinds)
                └── Widget detail        (preview + sizes + description + configure)
                        └── Configure    (form, per instance)
                                └── How to add   (platform instructions)
```

Four levels deep at most. The reader's own widgets are reachable in one tap from the gallery
root, because editing an existing widget is more common than adding a new one.

## 3. The gallery screen

`TfCollapsingTitle` "Widgets", the shared search component (native `.searchable` on iOS), then
grouped sections.

**Search is never a blank screen.** With an empty query it shows, in order: recent searches,
the reader's configured widgets, then the featured set. Results match the widget name, its
description, and its category — so "namoz" finds the prayer widgets in any of the four
languages. No results shows `TfNoResultsState` with the nearest category as an action.

**Your widgets.** One `TfSection`, one row per configured instance: a 44pt preview thumbnail,
the widget name, and the instance's distinguishing settings as the subtitle — "Medium ·
Emerald · Al-Baqarah". That subtitle is how a reader tells two Qur'an widgets apart, so it
names what differs, not everything set. Swipe to delete the configuration; a trailing
"Duplicate" action, because the second instance is usually the first one with one change.

**Featured.** Three or four, hand-picked, as wide preview cards in a horizontal row — the one
place in the app where a card carries an image, because the image *is* the product. Today:
Next prayer, Balance radar, What should I do now?, Tafakkur Mix.

**Recommended for you.** Shown only when there is a recorded reason, and the reason is
printed on the row: "You have 12 cards due most mornings" → Reviews due. "You mark prayers
most days" → Prayer schedule. With no reason, the section is absent. A recommendation with no
stated basis is an advertisement.

**Categories.** Seventeen rows, each a `TfRowIcon` glyph, the category name, and the count:

Smart · Prayer · Qur'an · Hadith · Dhikr · Adhkar · Hijri calendar · Ramadan · Learning ·
Finance · Activities · Balance · Habits · Productivity · Journal · Sleep · Progression

Order is by expected use, not alphabetical: Smart and Prayer first, Progression last.

## 4. Widget detail

One widget, every size, real data.

- **Preview at the top**, at true aspect ratio, rendered by the *same* component kit the
  widget uses, with the reader's current snapshot. A preview showing invented numbers would
  be the exact failure this product forbids; with no data it shows the widget's own empty
  state, which is the honest preview.
- **Size selector** beneath as a `TfSegmented`: Small · Medium · Large, plus Lock screen where
  the kind supports it. Changing it changes the preview. Only sizes the kind actually
  declares appear.
- **Description**, two sentences: what it shows, and what tapping it does.
- **What it uses**, a `TfSection` footer: the features it reads from, named — "Reads your
  recorded prayers and your calculation method." A reader deciding whether to put their
  finances on a home screen deserves that sentence before they do.
- **Configure** as the primary action. **Add to home screen** as a secondary action that opens
  §6.

## 5. Configure

A form, per instance, in `TfSection` groups. Every widget shows only the options it has — a
Qur'an widget has no savings goal — and defaults are the honest ones.

| Group | Rows |
| --- | --- |
| Appearance | Theme (`Match app` default) · Appearance (System / Light / Dark) · Accent (theme default) · Text size (System / Large / Larger) |
| Content | What it shows · Category filters · Content language (`Match app`) · Translation · Arabic text size |
| Source | Surah · Habit · Dhikr · Savings goal · Learning source — only the one the kind needs |
| Refresh | Manual · About hourly · About every 2 hours · About every 4 hours · Morning, afternoon, evening · Daily |
| Privacy | Hide amounts · Hide on lock screen · Hide entry text |

Design decisions worth stating:

- **"Match app" is the default everywhere it exists**, and is a real value rather than an
  absent one, so changing the app's palette later moves the widget with it.
- **Refresh copy says "about".** Neither OS guarantees a cadence. The footer of that group
  says so in one sentence, once: "Your device decides exactly when widgets refresh. These
  are preferences, not guarantees." That sentence is the difference between a product that
  feels broken and one that was honest.
- **Privacy defaults to private for money and journal text.** Finance widgets ship with "Hide
  amounts" **on**; the reader turns it off deliberately, having read what it means. Journal
  entry text has no reveal option on a widget at all — only prompts and counts.
- **Translation cannot silently fall back.** If the selected translation is unavailable
  offline, the row says which one is missing and the widget shows Arabic only. English is
  never substituted.
- Changing a setting updates the live preview above the form. Saving writes the instance
  configuration and reloads only that instance's timeline.

## 6. How to add

The one place the two platforms genuinely diverge, so the copy diverges with them.

**iOS** — numbered steps, with the widget's own name in step 3, and nothing claiming we can do
it for them: long-press the home screen, tap Edit → Add Widget, search TafakkurAI, pick the
size, add it, then long-press the placed widget → Edit Widget to pick this configuration.
That last step is the one readers miss, so it is written out rather than implied.

**Android** — if the launcher supports pinning, one **Add to home screen** button that calls
`requestPinAppWidget`, then the configuration activity opens on drop. If it does not, the same
numbered steps as iOS in Android's words: long-press the home screen → Widgets → TafakkurAI.
We detect, we do not assume: `isRequestPinAppWidgetSupported` decides which of the two the
reader sees.

**Lock screen** on Android is offered only where the device and OS version support it, with
the condition stated, and never for a sensitive kind.

## 7. Configuration model

One shared model so both platforms and the gallery read the same thing.

```
WidgetConfiguration
  instanceId      stable, per placed widget
  kind            the frozen widget identifier
  size            small | medium | large | lockInline | lockCircular | lockRectangular
  theme           matchApp | midnight | emerald | makkah | madinah | sand | minimal | nature | ramadan | glass
  appearance      system | light | dark
  textSize        system | large | larger
  language        matchApp | en | uzLatn | uzCyrl | ru
  content         kind-specific typed selection
  categories      for Mix and the Smart kinds
  refresh         manual | hourly | twoHourly | fourHourly | dayparts | daily
  privacy         hideAmounts | hideOnLockScreen | hideEntryText
  source          typed: surah | habit | dhikr | goal | learningSource
```

- Stored per instance, keyed by the platform's own instance identity — the App Intent
  configuration on iOS, the `appWidgetId` on Android — so two instances of one kind are
  genuinely independent, including their current rotating item.
- A configuration for a kind that no longer exists is dropped on read, not migrated to a
  guess.
- `kind` values are the ten already installed plus new ones. Never renamed.

## 8. States

The gallery is a screen, so it uses the app's shared states: `TfLoadingState` while the
snapshot loads, `TfEmptyState` in a category with nothing available on this device,
`TfNoResultsState` for search, `TfOfflineState` where a preview needs content that is not
bundled, `TfPermissionState` where a kind needs location or health consent — stating what it
needs and why, at the moment the reader is deciding, not before.

## 9. Checklist

- [ ] Reachable from Settings and More; no badge, no interruption.
- [ ] Search non-empty on open; matches name, description and category in all four languages.
- [ ] Previews use the component kit and the reader's real snapshot; empty data shows the
      widget's empty state.
- [ ] Only the sizes a kind declares are offered.
- [ ] Two instances of one kind are distinguishable in "Your widgets" by what differs.
- [ ] Refresh copy says "about" and the group footer states the limit once.
- [ ] Finance ships with amounts hidden; journal text has no reveal.
- [ ] Translation unavailability is named, never substituted.
- [ ] Android pinning is detected, not assumed; iOS instructions include "Edit Widget".
- [ ] Four languages, identical key sets; the longest category name still fits its row.
