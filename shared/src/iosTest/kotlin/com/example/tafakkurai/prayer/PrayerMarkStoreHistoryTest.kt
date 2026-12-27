package com.example.tafakkurai.prayer

import app.cash.sqldelight.driver.native.NativeSqliteDriver
import com.example.tafakkurai.db.TafakkurDb
import com.example.tafakkurai.db.createTafakkurDb
import com.example.tafakkurai.prayer.qaza.QazaCalendar
import com.example.tafakkurai.sync.ActivityLog
import com.example.tafakkurai.sync.RecordedActivity
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Prayer history and qazo facts on real SQLite with production queries. */
class PrayerMarkStoreHistoryTest {

    private val driver = NativeSqliteDriver(
        TafakkurDb.Schema, "prayer-history-${Random.nextLong()}", onConfiguration = { it.copy(inMemory = true) },
    )
    private val db = createTafakkurDb(driver)
    private var today = "2026-12-23"
    private var time = 1_000_000L
    private val log = ActivityLog(db, now = { time++ }, localDate = { today }, timezone = { "Asia/Tashkent" })

    private fun store(historySynced: MutableStateFlow<Long>? = null, scope: kotlinx.coroutines.CoroutineScope? = null) =
        PrayerMarkStore(
            db = db,
            todayKey = { today },
            now = { time++ },
            activity = log,
            historySynced = historySynced ?: kotlinx.coroutines.flow.emptyFlow(),
            scope = scope,
        )

    private fun events(type: String): List<RecordedActivity> =
        log.events.value.filter { it.feature == "prayer" && it.type == type }

    private fun RecordedActivity.prop(key: String): String? = properties[key]?.jsonPrimitive?.content

    @AfterTest
    fun close() = driver.close()

    @Test
    fun a_past_day_can_be_corrected_and_its_fact_belongs_to_today() {
        val store = store()

        assertTrue(store.setMark("isha", PrayerMark.QADA, date = "2026-12-21"))

        assertEquals(PrayerMark.QADA, store.dayRecord("2026-12-21").markOf("isha"))
        assertEquals(PrayerMark.NONE, store.stateOf("isha"), "today's Isha must be untouched")
        val fact = events("prayer_mark_changed").single()
        assertEquals("2026-12-23", fact.localDate, "the act happened today")
        assertEquals("2026-12-21", fact.prop("date"))
        assertEquals("qada", fact.prop("state"))
        assertEquals("none", fact.prop("previous_state"))
        assertEquals("prayer:2026-12-21:isha", fact.entityId)
        assertEquals("user", fact.source)
    }

    @Test
    fun future_days_and_unknown_prayers_are_rejected_without_a_fact() {
        val store = store()

        assertFalse(store.setMark("fajr", PrayerMark.ONTIME, date = "2026-12-24"))
        assertFalse(store.setMark("witr", PrayerMark.ONTIME, date = "2026-12-22"))
        assertFalse(store.setMark("fajr", PrayerMark.ONTIME, date = "yesterday"))
        assertTrue(events("prayer_mark_changed").isEmpty())
    }

    @Test
    fun history_survives_a_new_store_instance() {
        store().setMark("fajr", PrayerMark.JAMAAT, date = "2026-11-25")

        val reopened = store()
        assertEquals(PrayerMark.JAMAAT, reopened.records("2026-11-01", "2026-11-30")["2026-11-25"]?.markOf("fajr"))
        assertEquals("2026-11-25", reopened.trackingStart())
    }

    @Test
    fun clearing_the_first_mark_does_not_move_tracking_start() {
        today = "2026-12-10"
        val store = store()
        store.setMark("dhuhr", PrayerMark.ONTIME)
        today = "2026-12-23"
        store.refresh()
        store.setMark("dhuhr", PrayerMark.NONE, date = "2026-12-10")

        assertTrue(store.records("2026-12-10", "2026-12-10").isEmpty())
        assertEquals("2026-12-10", store.trackingStart(), "the immutable fact still dates tracking")
    }

    @Test
    fun each_elapsed_day_is_summarised_once_with_its_exact_qazo() {
        today = "2026-12-20"
        val store = store()
        store.setMark("fajr", PrayerMark.ONTIME)
        store.setMark("dhuhr", PrayerMark.JAMAAT)
        today = "2026-12-23"
        store.refresh()
        store.setMark("asr", PrayerMark.QADA, date = "2026-12-21")

        assertEquals(3, store.summariseElapsedDays(), "20, 21 and 22 have elapsed; today is open")
        assertEquals(0, store.summariseElapsedDays(), "a replay must not duplicate summaries")

        val summaries = events(DAY_CLOSED).associateBy { it.prop("date") }
        assertEquals(setOf("2026-12-20", "2026-12-21", "2026-12-22"), summaries.keys)
        val first = summaries.getValue("2026-12-20")
        assertEquals("2026-12-20", first.localDate, "a summary belongs to the day it closes")
        assertEquals("system", first.source)
        assertEquals("prayer-day:2026-12-20", first.entityId)
        assertEquals("3", first.prop("missed_count"))
        assertEquals("2", first.prop("prayed_count"))
        assertEquals(listOf("asr", "maghrib", "isha"), (first.properties["missed"] as JsonArray).map { it.jsonPrimitive.content })
        val second = summaries.getValue("2026-12-21")
        assertEquals("4", second.prop("missed_count"))
        assertEquals("1", second.prop("qada_count"))
        assertEquals("5", summaries.getValue("2026-12-22").prop("missed_count"))
    }

    @Test
    fun nothing_is_summarised_before_any_prayer_was_tracked() {
        assertEquals(0, store().summariseElapsedDays())
        assertTrue(events(DAY_CLOSED).isEmpty())
    }

    @Test
    fun the_summary_window_is_bounded() {
        today = "2026-10-01"
        store().setMark("fajr", PrayerMark.ONTIME)
        today = "2026-12-23"

        assertEquals(QazaCalendar.SUMMARY_WINDOW_DAYS, store().summariseElapsedDays())
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun summaries_wait_until_history_has_been_restored() = runTest {
        today = "2026-12-21"
        store().setMark("fajr", PrayerMark.ONTIME)
        today = "2026-12-23"
        val synced = MutableStateFlow(0L)
        store(historySynced = synced, scope = backgroundScope)
        runCurrent()
        assertTrue(events(DAY_CLOSED).isEmpty(), "an unrestored device must not report qazo")

        synced.value = 42L
        runCurrent()
        assertEquals(2, events(DAY_CLOSED).size)
    }
}

private const val DAY_CLOSED = "prayer_day_closed"
