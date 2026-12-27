package com.example.tafakkurai.balance

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PrayerConsistencyBalanceTest {

    private fun spiritual(input: BalanceInput): Float =
        computeBalance(input).first { it.key == "spiritual" }.value!!

    @Test
    fun no_prayer_history_means_no_consistency_signal() {
        assertNull(prayerConsistency(days = 0, missed = 0, madeUp = 0))
    }

    @Test
    fun consistency_reflects_outstanding_and_made_up_qazo() {
        assertEquals(1f, prayerConsistency(days = 7, missed = 0, madeUp = 0))
        assertEquals(0f, prayerConsistency(days = 1, missed = 5, madeUp = 0))

        val outstanding = prayerConsistency(days = 7, missed = 3, madeUp = 0)!!
        val madeUp = prayerConsistency(days = 7, missed = 0, madeUp = 3)!!
        assertTrue(madeUp > outstanding, "making up a qazo must earn back part of its place")
        assertTrue(madeUp < 1f, "a made-up qazo is not the same as praying on time")
    }

    @Test
    fun recent_qazo_lowers_the_spiritual_axis_for_the_same_day() {
        val today = BalanceInput(prayersOnTime = 3)
        val clean = spiritual(today.copy(recentPrayerDays = 7))
        val qazo = spiritual(today.copy(recentPrayerDays = 7, recentPrayersMissed = 10))
        val recovered = spiritual(today.copy(recentPrayerDays = 7, recentPrayersMadeUp = 10))

        assertTrue(qazo < clean, "outstanding qazo must weigh on spiritual balance")
        assertTrue(recovered > qazo, "made-up qazo must weigh less than outstanding qazo")
    }

    @Test
    fun a_new_user_without_history_is_not_marked_down() {
        val none = spiritual(BalanceInput(prayersInJamaat = 5))
        assertTrue(none > 0f)
        assertEquals(none, spiritual(BalanceInput(prayersInJamaat = 5, recentPrayerDays = 0, recentPrayersMissed = 9)))
    }
}
