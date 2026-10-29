# Islamic study implementation and verification

Implemented on 2026-09-05. Reference inspected in the user's Chrome tab: mindful.so Quran, Hadith and Arabic pages. Content provenance and the precise bundled scope are in [islamic-study-content.md](islamic-study-content.md).

## Delivered behavior

- More → Learning places Quran meanings, Hadith and Arabic vocabulary immediately after Hafiz and Surah quizzes.
- There are 14 Quran topics, 12 Hadith topics and 15 vocabulary topics, containing 71 sourced study cards. Counts describe this bundled introductory collection; they do not claim the reference site's full content totals.
- Opening a topic previews its content. Arabic topics explicitly offer flashcard learning. Start records the topic and actual start time immediately. Reveal, Again, Learned, resume and repeat review work through one state holder.
- The SQLDelight source owns immutable daily starts and review attempts. Source changes, durable ActivityEvent and sync outbox commit together. Failed actions retain command identity for explicit retry. The app can study without a network connection.
- Integration creates one recurring habit for each selected kind/topic, one Today row with the first actual start time, and recorded spiritual/educational balance inputs. Today suppresses the duplicate connected-habit row when the study row is present. Later reviews preserve the start time, including after the 1,000-event in-memory window is exceeded.
- Completion is derived from distinct learned items on each local date. Disjoint offline progress from two devices can complete the same scope after sync. Midnight continuation does not count yesterday's cards as today's work.
- Backend scope validation, per-user transaction serialization and semantic award keys prevent duplicate XP across retries/devices: 3 for a daily start, 5 per learned item/day, 15 completion bonus/category/day. XP and streak updates use the existing transactional gamification service.
- All interface text, meaning summaries, transliteration aids, source labels and accessibility text have English, Uzbek Latin, Uzbek Cyrillic and Russian entries. Arabic source text remains Arabic.

## Verification

- Android, iOS Simulator and iOS device shared main compilation passed.
- Final focused native run passed 32/32 tests: 25 study tests and 7 localization tests. Final full suites: Android 383 tests, 12 pre-existing failures; iOS Simulator 387 tests, the same 12 pre-existing failures. Every new study test passed on both platforms.
- Final full command: `./gradlew :shared:allTests :shared:compileKotlinIosArm64 --continue` (nonzero exit due to the documented baseline test failures).
- Final Xcode Simulator build passed (`.build/study-xcode-final.log`) and was installed/launched on iPhone 17 Pro, iOS 26.4. The final app is `.build/ios-study/Build/Products/Debug-iphonesimulator/TafakkurAI.app`.
- Backend `go test ./...`, `go test -race ./...` and `go vet ./...` passed. The new PostgreSQL tests ran against isolated schemas and passed; they were not skipped. They cover replay, concurrent semantic duplicates, user isolation, transaction rollback/repair and disjoint offline completion.
- Common tests cover catalog/source boundaries, four-language parity, preview without writes, start, resume, explicit retry identity, failed-action reopening, Again, localized search, next-day progress and midnight continuation.
- Native SQLite tests cover source/outbox atomicity, rollback without premature event publication, replay, reload, next-day sessions and durable start-time retention.
- Existing full shared-suite failures were compared with the pre-task `.build/auth-check-shared-tests.log` and `.build/logout-shared-tests.log`. The same failures were already present in habit math, sleep, legacy balance expectations, audio error wording and legacy journal/activity projection expectations. The pre-existing Uzbek ASCII-apostrophe failure was fixed mechanically while preserving its words.
- Before every build, executable hooks were scanned in Gradle files and the Xcode project. Only the documented Kotlin framework phase was found. No build hook was added.

The authenticated Simulator study flows remain unverified: the installed app reaches the login screen and there is no signed-in Simulator account. Four-language on-device layout, large text and edge-back interaction still require that login. Automated state, localization and database verification does not substitute for those UI checks.

## Rollout

The backend was not deployed by this task. Apply backend migration `0016_study_activity_scope` through the existing migration process when rolling out the updated backend. Mobile database migration `16.sqm` adds the study source tables automatically. Existing unrelated worktree changes were preserved.
