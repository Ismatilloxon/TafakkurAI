# Quran reader redesign — 2026-09-08

The Arabic-only reader now uses the supplied second reference: dark green paper, compact juz/page/surah heading, large Arabic text, ruled rows and vector verse-number ornaments. Printed page/line order comes from the existing Quran.com source; large text wraps rather than compressing the whole page to screen height. A reader shows its selected surah's words only, including every marker, so adjacent surahs on a shared page cannot become dead tap targets.

The floating player follows the third reference, with the selected reciter, an accessible settings row, lavender play/pause and previous/next controls. It appears before the first play, supports loading, error/retry, seeking and reciter switching, and occupies measured space below the reading pane so the final verse and page controls remain reachable. Translation mode is preserved.

Tapping an ayah selects it and starts/resumes its continuous recitation. Repeated taps do not pause; selection and page follow the current track. The existing QuranProgressStore remains the only source for read/start events and the existing integration/outbox path handles connected activities. Audio failures retain manual reading progress without marking unavailable audio as listened. The iOS adapter validates an asset asynchronously and cancels superseded requests. Reciter changes replace the actual voice, and stale loads cannot override newer requests.

Pagination cancels obsolete navigation, caches ayah/page lookup and exposes recoverable errors instead of presenting stale text under a new page number. A failed page can also switch to the existing translation/text reader. Page metadata still uses the existing in-memory cache; durable text/audio behavior is unchanged.

## Automated verification

- Initial focused Android run: 113 tests passed (`.build/quran-reader-focused.log`). Two further playback regressions were added before the full run.
- Final full Android suite: 403 tests, 11 pre-existing failures.
- Final full iOS Simulator suite: 407 tests, the same 11 pre-existing failures.
- All 114 Quran-package and localization tests passed on each platform, including the new tap/play/selection, reciter-race, unavailable-audio, pagination-race and cross-surah filtering regressions.
- All 11 remaining failures exactly match `.build/study-all-shared-tests.log`: balance (1), habit math (2), sleep (5), legacy activity projection (1), legacy journal projection (2). The previously failing audio error-wording test now passes. Full suite result remains failed, not clean.
- Shared Android, iOS Simulator and iOS device compilation succeeded.
- Backend `go test ./...` passed (`.build/quran-reader-backend.log`).
- Xcode Simulator build succeeded (`.build/quran-reader-xcode.log`) and was installed on iPhone 17 Pro / iOS 26.4.
- Gradle and Xcode hooks were scanned before every build: only the documented Kotlin framework phase was present. No build hooks/dependencies were added.
- All seven new UI/accessibility keys exist in English, Uzbek Latin, Uzbek Cyrillic and Russian; catalog parity tests pass.

## Simulator verification

Interactive verification is recorded below after exercising the installed build.
