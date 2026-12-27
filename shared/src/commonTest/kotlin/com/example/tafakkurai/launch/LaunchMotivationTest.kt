package com.example.tafakkurai.launch

import com.example.tafakkurai.AppPrefs
import com.example.tafakkurai.i18n.EN
import com.example.tafakkurai.i18n.RU
import com.example.tafakkurai.i18n.UZ_CYRL
import com.example.tafakkurai.i18n.UZ_LATN
import com.example.tafakkurai.spiritual.PrefPersistence
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class LaunchMotivationTest {

    private class MemoryPrefs : PrefPersistence {
        val values = mutableMapOf<String, String>()
        override fun get(key: String): String? = values[key]
        override fun put(key: String, value: String) { values[key] = value }
        override fun remove(key: String) { values.remove(key) }
    }

    @Test
    fun five_activities_with_every_line_translated() {
        assertEquals(5, LaunchActivity.entries.size)
        assertEquals(5 * LaunchMotivations.VARIANTS_PER_ACTIVITY, LaunchMotivations.all.size)
        val keys = LaunchMotivations.all.map { it.messageKey } +
            LaunchActivity.entries.map { it.labelKey } +
            listOf("launch.overline", "launch.brand", "launch.continue_a11y")
        listOf("en" to EN, "ru" to RU, "uz-Latn" to UZ_LATN, "uz-Cyrl" to UZ_CYRL).forEach { (code, table) ->
            val missing = keys.filterNot { table.containsKey(it) }
            assertTrue(missing.isEmpty(), "$code is missing $missing")
        }
    }

    @Test
    fun never_repeats_the_previous_activity() {
        val random = Random(7)
        LaunchMotivations.all.forEach { last ->
            repeat(50) {
                val next = LaunchMotivations.pick(random, last.storageKey)
                assertNotEquals(last.activity, next.activity, "picked ${next.storageKey} right after ${last.storageKey}")
            }
        }
    }

    @Test
    fun first_launch_and_unknown_history_can_pick_any_activity() {
        val random = Random(11)
        val fromNothing = (1..500).map { LaunchMotivations.pick(random, null).activity }.toSet()
        val fromStale = (1..500).map { LaunchMotivations.pick(random, "removed.9").activity }.toSet()
        assertEquals(LaunchActivity.entries.toSet(), fromNothing)
        assertEquals(LaunchActivity.entries.toSet(), fromStale)
    }

    @Test
    fun rotation_remembers_each_pick_and_varies_across_launches() {
        val prefs = MemoryPrefs()
        val rotation = LaunchMotivationRotation(prefs, Random(3))
        val shown = (1..40).map { rotation.next() }

        assertEquals(shown.last().storageKey, prefs.values[AppPrefs.LAUNCH_LAST_MOTIVATION])
        shown.zipWithNext().forEach { (a, b) -> assertNotEquals(a.activity, b.activity) }
        assertEquals(LaunchActivity.entries.toSet(), shown.map { it.activity }.toSet())
    }
}
