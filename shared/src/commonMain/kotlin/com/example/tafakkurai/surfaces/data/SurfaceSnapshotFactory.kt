package com.example.tafakkurai.surfaces.data

import com.example.tafakkurai.adhkar.*
import com.example.tafakkurai.balance.BalanceCalculator
import com.example.tafakkurai.db.TafakkurDb
import com.example.tafakkurai.dhikr.DhikrStore
import com.example.tafakkurai.finance.domain.*
import com.example.tafakkurai.gratitude.GratitudeStore
import com.example.tafakkurai.habits.*
import com.example.tafakkurai.i18n.*
import com.example.tafakkurai.learning.domain.*
import com.example.tafakkurai.prayer.*
import com.example.tafakkurai.quran.*
import com.example.tafakkurai.quran.hifz.HifzStore
import com.example.tafakkurai.scripture.data.ScriptureRepository
import com.example.tafakkurai.scripture.domain.ScriptureKind
import com.example.tafakkurai.spiritual.formatHijri
import com.example.tafakkurai.spiritual.hijriFromDateKey
import com.example.tafakkurai.surfaces.domain.*
import com.example.tafakkurai.surfaces.session.SurfaceSessionRepository
import com.example.tafakkurai.surfaces.session.domain.commandVersion
import com.example.tafakkurai.sync.ActivityLog
import com.example.tafakkurai.tasks.data.TaskStore
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.koin.core.Koin

/** Application integration read model. All native platforms consume this same projection. */
internal class SurfaceSnapshotFactory(private val koin: Koin) {
    private inline fun <reified T : Any> get(): T = koin.get()
    private val db get() = get<TafakkurDb>()
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun build(owner: String, now: Long): NativeSurfaceSnapshot {
        val language = get<LanguageStore>().current
        val s = Strings.of(language)
        val date = deviceDateKey()
        val strings = mapOf("open" to s["surfaces.open"], "empty" to s["surfaces.empty"],
            "stale" to s["surfaces.stale"], "signedOut" to s["surfaces.signed_out"],
            "error" to s["surfaces.error"], "paused" to s["surfaces.paused"],
            "completed" to s["surfaces.completed"], "privacy" to s["surfaces.private"],
            "start" to s["surfaces.session.start"], "pause" to s["focus.pause"],
            "resume" to s["focus.resume"], "end" to s["surfaces.session.end"],
            "session" to s["surfaces.session.title"],
            // Templates, not finished text: a native surface re-renders the countdown every
            // minute without waking this code, so it substitutes the numbers itself.
            "remainingHm" to s["surfaces.prayer.remaining.hm"],
            "remainingM" to s["surfaces.prayer.remaining.m"],
            "remainingNow" to s["surfaces.prayer.remaining.now"]) +
            // Short names travel with the snapshot rather than living in a second native
            // string table, so there is one place a translator has to touch.
            WIDGET_KINDS.associate { "short.$it" to s["surfaces.widget.short.$it"] }
        val hijri = hijriFromDateKey(date, hijriAdjustmentDays())?.let { s.formatHijri(it) }.orEmpty()
        if (owner.isBlank()) return NativeSurfaceSnapshot(language = language.code, generatedAtMs = now,
            localDate = date, hijriDate = hijri, strings = strings)
        val tasks = get<TaskStore>()
        val habits = get<HabitStore>()
        val prayer = get<PrayerMarkStore>()
        val quran = get<QuranProgressStore>()
        val dhikr = get<DhikrStore>()
        val adhkar = get<AdhkarStore>()
        val activity = get<ActivityLog>()
        val sessionRepository = get<SurfaceSessionRepository>()
        val sessionGeneration = sessionRepository.generation()
        val privateDetails = showPrivateDetails(owner)
        fun action(name: String, id: String = "", value: String = "", title: String = s["surfaces.complete"], symbol: String = "check"): SurfaceAction {
            val signature = "$owner|$date|$name|$id|$value"
            val command = SurfaceCommand(stableCommandId(signature), owner, date, name, id, value)
            return SurfaceAction(title, json.encodeToString(command), symbol)
        }
        fun card(kind: String, route: String = kind, subtitle: String = s["surfaces.empty"], detail: String = "",
                 items: List<SurfaceItem> = emptyList(), progress: Double? = null, actions: List<SurfaceAction> = emptyList()) =
            SurfaceCard(kind, s["surfaces.widget.$kind"], subtitle, detail, route, progress, items = items, actions = actions)
        fun fraction(done: Int, total: Int) = if (total > 0) (done.toDouble() / total).coerceIn(0.0, 1.0) else null
        fun count(done: Int, total: Int) = s.format("surfaces.progress", done, total)

        val plan = activity.todayPlan(date)
        val taskRows = tasks.onDate(date).map { task -> SurfaceItem(task.id, task.title, task.dueTime, "do", task.completed,
            if (task.completed) null else action("task_complete", task.id, task.statusChangedAt.toString())) }
        val planRows = taskRows + plan.filter { it.route != "do" && !it.planKey.startsWith("task:") }.map { row ->
            SurfaceItem(row.planKey, row.titleArgument?.let { s.format(row.titleKey, it) } ?: s[row.titleKey],
                route = validatedSurfaceRoute(row.route) ?: "today", completed = row.completed)
        }
        val sortedPlan = planRows.distinctBy { it.id }.sortedBy { it.completed }
        val today = card("today", subtitle = if (sortedPlan.isEmpty()) s["surfaces.empty"] else count(sortedPlan.count { it.completed }, sortedPlan.size),
            items = sortedPlan.take(8), progress = fraction(sortedPlan.count { it.completed }, sortedPlan.size))

        val times = prayerTimes(owner, now)
        fun prayerRows(at: Long) = times.filter { it.date == date && it.key in PRAYERS }.map { time ->
            val completed = prayer.stateOf(time.key) != PrayerMark.NONE
            SurfaceItem(time.key, s["prayer.name.${time.key}"], time.displayTime, "prayer", completed,
                when {
                    completed -> null
                    time.at <= at -> action("prayer_complete", time.key)
                    time.at - at < MAX_SESSION_MS -> action("prayer_start", time.key, "${time.at}:$sessionGeneration", s["surfaces.prayer.follow"], "play")
                    else -> null
                })
        }
        fun prayerNext(at: Long) = times.firstOrNull { it.at > at }
        fun prayerSubtitle(at: Long) = prayerNext(at)?.let {
            s.format("surfaces.prayer.at", s["prayer.name.${it.key}"], it.displayTime)
        } ?: s["surfaces.prayer.unavailable"]
        fun prayerActions(at: Long) = times.firstOrNull { it.at > at && it.at - at < MAX_SESSION_MS }?.let {
            listOf(action("prayer_start", it.key, "${it.at}:$sessionGeneration", s["surfaces.prayer.follow"], "play"))
        }.orEmpty()
        val validUntil = minOf(com.example.tafakkurai.surfaces.session.surfaceSessionDayTime(1, 0), now + 6 * 60 * 60 * 1000L)
        val prayerCard = card("prayer", subtitle = prayerSubtitle(now),
            detail = count(PRAYERS.count { prayer.stateOf(it) != PrayerMark.NONE }, 5), items = prayerRows(now),
            actions = prayerActions(now)).copy(nextAtMs = prayerNext(now)?.at,
            updates = times.filter { it.at > now && it.at < validUntil }.map {
                SurfaceCardUpdate(it.at, prayerSubtitle(it.at), prayerRows(it.at), prayerActions(it.at),
                    prayerNext(it.at)?.at)
            })
        val last = quran.lastRead
        val quranCard = card("quran", route = last?.let { "surah:${it.surahNumber}" } ?: "quran",
            subtitle = last?.let { s.format("surfaces.quran.position", it.surahName, it.ayahNumber) } ?: s["surfaces.quran.start"],
            detail = count(quran.totalRead, TOTAL_AYAH_COUNT), progress = quran.overallProgress.toDouble())
        // ── Verse and hadith of the moment ───────────────────────────────────
        // The same rotation the in-app cards show, projected for the native surfaces. The
        // Arabic travels in `detail` and the meaning in `subtitle`, because a widget that
        // cannot render Arabic at a given size still has a complete sentence to show. The
        // route is the exact reference, so a tap opens this verse and not whatever the
        // rotation has advanced to by then.
        val scripture = get<ScriptureRepository>()
        val ayahReading = scripture.currentOrAdvance(ScriptureKind.AYAH)?.let { scripture.ayah(it, s) }
        val ayahCard = SurfaceCard(
            kind = "ayah",
            title = s["surfaces.widget.ayah"],
            subtitle = ayahReading?.translation ?: s["scripture.translation.offline"],
            detail = ayahReading?.arabic.orEmpty(),
            route = ayahReading?.reference ?: "quran",
            items = ayahReading?.let {
                listOf(SurfaceItem(
                    id = it.reference,
                    title = s.format("scripture.ayah.citation.short", it.surahNameLatin, it.surahNumber, it.ayahNumber),
                    subtitle = it.translationSourceLabel.orEmpty(),
                    route = it.reference,
                    completed = it.bookmarked,
                ))
            }.orEmpty(),
        )
        val hadithReading = scripture.currentOrAdvance(ScriptureKind.HADITH)?.let { scripture.hadith(it, s) }
        val hadithCard = SurfaceCard(
            kind = "hadith",
            title = s["surfaces.widget.hadith"],
            subtitle = hadithReading?.meaning ?: s["surfaces.empty"],
            detail = hadithReading?.arabic.orEmpty(),
            route = hadithReading?.reference ?: "study:hadith",
            items = hadithReading?.let {
                listOf(SurfaceItem(
                    id = it.reference,
                    // Short form on purpose: a Lock Screen rectangle holds one line of
                    // citation beside the title, and "Sahih al-Buxoriy 6324" truncates there.
                    title = s.format(
                        "scripture.hadith.citation.short",
                        s["scripture.collection.short.${it.collection}"],
                        it.number,
                    ),
                    subtitle = it.narrator.orEmpty(),
                    route = it.reference,
                    completed = it.bookmarked,
                ))
            }.orEmpty(),
        )

        val dueHabits = habits.scheduledOn(date)
        val habitRows = dueHabits.map { habit ->
            val done = habits.entry(habit.id, date)?.status == HabitStatus.DONE
            val stamp = habits.entry(habit.id, date)?.updatedAt ?: 0
            SurfaceItem(habit.id, habit.name, s.format("surfaces.streak", habits.stats(habit.id).current), "habits", done,
                if (done) null else action("habit_complete", habit.id, stamp.toString()))
        }
        val habitCard = card("habits", subtitle = if (habitRows.isEmpty()) s["surfaces.empty"] else count(habitRows.count { it.completed }, habitRows.size),
            items = habitRows.sortedBy { it.completed }.take(8), progress = fraction(habitRows.count { it.completed }, habitRows.size))
        val adhkarRows = AdhkarCategory.entries.map { category -> SurfaceItem(category.id,
            s["surfaces.adhkar.${category.id}"], count(adhkar.doneCount(category), adhkar.totalCount(category)), "adhkar",
            adhkar.doneCount(category) == adhkar.totalCount(category)) }
        val dhikrRevision = db.nativeSurfaceQueries.dhikrRevision(owner, "dhikr:$date:${dhikr.selected.id}", date).executeAsOneOrNull().orEmpty()
        val dhikrValue = "${dhikr.count}:$dhikrRevision"
        val dhikrActions = buildList {
            add(action("dhikr_increment", dhikr.selected.id, dhikrValue, s["surfaces.dhikr.add"], "plus"))
            if (dhikr.count > 0) add(action("dhikr_reset", dhikr.selected.id, dhikr.count.toString(), s["surfaces.session.reset"], "stop"))
        }
        val dhikrCard = card("dhikr", subtitle = count(dhikr.count, dhikr.target), detail = dhikr.selected.arabic,
            progress = dhikr.progress.toDouble(), items = adhkarRows,
            actions = dhikrActions)
        val decks = db.nativeSurfaceQueries.reviewDecks(now).executeAsList()
        val hifz = get<HifzStore>().stats()
        val reviewRows = decks.filter { (it.due ?: 0) > 0 }.take(5).map { deck -> SurfaceItem(deck.id, deck.name,
            s.format("surfaces.due", deck.due ?: 0), "review:${deck.id}:DUE:FRONT_BACK",
            action = action("review_start", deck.id, (deck.due ?: 0).toString(), s["surfaces.session.review"], "play")) } +
            SurfaceItem("hifz", s["surfaces.hifz"], s.format("surfaces.due", hifz.due), "hifz:review",
                action = if (hifz.due > 0) action("review_start", "hifz", hifz.due.toString(), s["surfaces.session.review"], "play") else null)
        val reviews = card("reviews", "learn", s.format("surfaces.due", decks.sumOf { it.due ?: 0 } + hifz.due), items = reviewRows,
            actions = reviewRows.firstOrNull { it.action != null }?.action?.let(::listOf).orEmpty())
        val study = get<IslamicStudyRepository>()
        val studyRows = study.progress.values.mapNotNull { scope ->
            IslamicStudyCatalog.category(scope.kind, scope.categoryId)?.let { category -> SurfaceItem(scope.key,
                s[category.titleKey], count(scope.completedItemIds.size, category.items.size), "study:${scope.key}",
                scope.completedItemIds.size >= category.items.size) }
        }
        val quranGoals = get<QuranQuizRepository>().goals.map { goal ->
            val surah = surahOf(goal.surahNumber)
            SurfaceItem("quran:${goal.surahNumber}", surah?.nameEnglish.orEmpty(),
                count(quran.readCountOf(goal.surahNumber), surah?.ayahCount ?: 0), "surah:${goal.surahNumber}",
                quran.readCountOf(goal.surahNumber) >= (surah?.ayahCount ?: Int.MAX_VALUE))
        }
        val learningRows = (studyRows + quranGoals).filterNot { it.completed }
        val learning = card("learning", "learn", if (learningRows.isEmpty()) s["surfaces.learning.empty"] else s.format("surfaces.learning.active", learningRows.size),
            items = learningRows.take(8))
        val journal = card("journal", "tafakkur", s["surfaces.journal.prompt"], items = listOf(
            SurfaceItem("gratitude", s["surfaces.gratitude.add"], route = "gratitude"),
            SurfaceItem("journal", s["surfaces.journal.add"], route = "tafakkur")))
        val finance = get<FinanceRepository>()
        val monthly = finance.snapshot()
        val financeRows = if (privateDetails) monthly.categorySpend.filter { it.budgetMinor != null }.map { category ->
            SurfaceItem(category.categoryId, s[FINANCE_CATEGORIES.firstOrNull { it.id == category.categoryId }?.titleKey ?: "finance.category.other"],
                s.format("surfaces.finance.budget", formatMoney(category.spentMinor, monthly.currencyCode), formatMoney(category.budgetMinor ?: 0, monthly.currencyCode)), "finance")
        } + finance.goals.take(3).map { goal -> SurfaceItem(goal.id, goal.title,
            s.format("surfaces.finance.goal", formatMoney(goal.savedMinor, goal.currencyCode), formatMoney(goal.targetMinor, goal.currencyCode)), "finance", goal.isComplete) } else emptyList()
        val financeCard = card("finance", subtitle = when { finance.loadFailed -> s["surfaces.error"]; !privateDetails -> s["surfaces.private"]; finance.entries.isEmpty() && finance.goals.isEmpty() && finance.budgets.isEmpty() -> s["surfaces.empty"]; else -> s.format("surfaces.finance.spent", formatMoney(monthly.expenseMinor, monthly.currencyCode)) }, items = financeRows)
        val scores = BalanceCalculator(prayer, quran, dhikr, adhkar, get<GratitudeStore>(), activity).current()
        val balance = card("balance", subtitle = s["surfaces.balance.recorded"], items = scores.map { score ->
            SurfaceItem(score.key, s["balance.dimension.${score.key}"],
                score.percent?.let { s.format("surfaces.percent", it) } ?: s["surfaces.untracked"], "balance",
                value = score.value?.toDouble())
        })
        // A native surface shows the card the reader is actually on, not only the collection
        // it came from. The session itself still stores nothing but IDs: the content is
        // resolved here, from the catalog, exactly like every other card in this snapshot.
        fun studyFocus(route: String, checkpoint: String): StudyItem? {
            val parts = route.split(":")
            if (parts.size < 3 || parts[0] != "study") return null
            val kind = StudyKind.fromId(parts[1]) ?: return null
            val category = IslamicStudyCatalog.category(kind, parts[2]) ?: return null
            val saved = runCatching { json.decodeFromString<StudyFocusCheckpoint>(checkpoint) }.getOrNull() ?: return null
            val itemId = saved.queueIds.getOrNull(saved.index) ?: return null
            return category.items.firstOrNull { it.id == itemId }
        }
        val sessions = sessionRepository.sessions.value.map { session ->
            val stateVersion = session.commandVersion
            val focus = studyFocus(session.route, session.checkpoint)
            SurfaceSession(session.id, session.kind,
                focus?.let { s[it.meaningKey] } ?: s[session.titleKey],
                if (focus != null) "" else if (session.total > 0) count(session.completed, session.total) else s["surfaces.${session.status}"],
                session.route, session.status, session.startedAtMs, session.endsAtMs, session.remainingSecondsAt(now), session.completed, session.total,
                if (session.status == "completed") emptyList() else buildList {
                    if (session.kind in setOf("focus", "break")) {
                        add(if (session.status == "paused") action("session_resume", session.id, stateVersion, s["focus.resume"], "play")
                            else action("session_pause", session.id, stateVersion, s["focus.pause"], "pause"))
                        val addSeconds = if (session.kind == "break") 60 else 300
                        val addTitle = if (session.kind == "break") s["surfaces.session.add_minute"] else s["surfaces.session.add_time"]
                        add(action("session_add_time", session.id, "$stateVersion:$addSeconds", addTitle, "plus"))
                        if (session.kind == "break") add(action("break_skip", session.id, stateVersion, s["surfaces.session.skip"], "stop"))
                    }
                    if (session.kind == "dhikr") {
                        add(action("dhikr_increment", dhikr.selected.id, dhikrValue, s["surfaces.dhikr.add"], "plus"))
                        if (dhikr.count > 0) add(action("dhikr_reset", dhikr.selected.id, dhikr.count.toString(), s["surfaces.session.reset"], "stop"))
                    }
                    add(action("session_end", session.id, stateVersion, s["surfaces.session.end"], "stop"))
                }, expiresAtMs = if (session.kind in setOf("dhikr", "adhkar"))
                    minOf(session.expiresAtMs, com.example.tafakkurai.surfaces.session.surfaceSessionDayTime(1, 0))
                else session.expiresAtMs,
                headline = if (focus != null) s[session.titleKey] else "",
                detail = focus?.arabic.orEmpty(),
                note = focus?.let { s.format("study.source", s[it.sourceLabel]) }.orEmpty())
        }
        val midnight = com.example.tafakkurai.surfaces.session.surfaceSessionDayTime(1, 0)
        return NativeSurfaceSnapshot(userId = owner, localDate = date, hijriDate = hijri, language = language.code, generatedAtMs = now,
            validUntilMs = minOf(midnight, now + 6 * 60 * 60 * 1000L), signedIn = true,
            cards = listOf(today, prayerCard, quranCard, ayahCard, hadithCard, habitCard, dhikrCard, reviews, learning, journal, financeCard, balance),
            sessions = sessions, strings = strings,
            prayerSchedule = times.map { SurfacePrayerSlot(s["prayer.name.${it.key}"], it.at, it.displayTime) })
    }

    fun showPrivateDetails(owner: String): Boolean = db.nativeSurfaceQueries.selectOne("privacy:$owner").executeAsOneOrNull() == "true"
    fun setPrivateDetails(owner: String, show: Boolean) { db.nativeSurfaceQueries.put("privacy:$owner", show.toString()) }

    /**
     * The reader's correction to the tabular Hijri date, in days.
     *
     * Not scoped to an account: it describes which calendar the reader's own mosque keeps, not
     * anything about them. Clamped on read as well as on write so a hand-edited row cannot
     * push the date into another month.
     */
    fun hijriAdjustmentDays(): Int =
        db.nativeSurfaceQueries.selectOne(HIJRI_ADJUSTMENT).executeAsOneOrNull()?.toIntOrNull()?.coerceIn(-2, 2) ?: 0
    fun setHijriAdjustmentDays(days: Int) {
        db.nativeSurfaceQueries.put(HIJRI_ADJUSTMENT, days.coerceIn(-2, 2).toString())
    }

    /** Cache times, not coordinates, for native refreshes that cannot request GPS. */
    fun prayerTimes(owner: String, now: Long): List<SurfacePrayerTime> {
        val date = deviceDateKey()
        val zone = deviceTimeZoneId()
        val key = "prayer-times:$owner:$date:$zone"
        val repository = get<LocationPrayerScheduleRepository>()
        val computed = (0..1).flatMap { day -> repository.schedule(day).filter { it.key in PRAYERS }.map { prayer ->
            SurfacePrayerTime(prayer.key, com.example.tafakkurai.surfaces.session.surfaceSessionDayTime(day, prayer.min),
                if (day == 0) date else "", "%s:%s".replaceFirst("%s", (prayer.min / 60).toString().padStart(2, '0')).replaceFirst("%s", (prayer.min % 60).toString().padStart(2, '0')))
        } }.sortedBy { it.at }
        if (computed.isNotEmpty()) {
            val payload = json.encodeToString(computed)
            if (db.nativeSurfaceQueries.selectOne(key).executeAsOneOrNull() != payload) db.nativeSurfaceQueries.put(key, payload)
            return computed
        }
        return db.nativeSurfaceQueries.selectOne(key).executeAsOneOrNull()?.let {
            runCatching { json.decodeFromString<List<SurfacePrayerTime>>(it) }.getOrNull()
        }.orEmpty()
    }

    companion object {
        private const val HIJRI_ADJUSTMENT = "hijri-adjustment"
        private val WIDGET_KINDS = listOf("today", "prayer", "quran", "ayah", "hadith", "habits",
            "dhikr", "reviews", "learning", "journal", "finance", "balance")
        val PRAYERS = listOf("fajr", "dhuhr", "asr", "maghrib", "isha")
        const val MAX_SESSION_MS = com.example.tafakkurai.surfaces.session.domain.ActiveSurfaceSession.MAX_LIFETIME_MS
    }
}

/** The part of a study session checkpoint this projection reads: which card is current. */
@Serializable
internal data class StudyFocusCheckpoint(val queueIds: List<String> = emptyList(), val index: Int = 0)

@Serializable
internal data class SurfacePrayerTime(val key: String, val at: Long, val date: String, val displayTime: String)

/** Stable opaque delivery ID; no personal text is included in native command identifiers. */
internal fun stableCommandId(signature: String): String {
    val words = IntArray(4) { 0x811c9dc5.toInt() xor (it * 0x1000193) }
    signature.forEach { char -> words.indices.forEach { i -> words[i] = (words[i] xor (char.code + i)) * 0x1000193 } }
    val hex = words.joinToString("") { it.toUInt().toString(16).padStart(8, '0') }
    return "${hex.take(8)}-${hex.substring(8, 12)}-4${hex.substring(13, 16)}-a${hex.substring(17, 20)}-${hex.substring(20, 32)}"
}
