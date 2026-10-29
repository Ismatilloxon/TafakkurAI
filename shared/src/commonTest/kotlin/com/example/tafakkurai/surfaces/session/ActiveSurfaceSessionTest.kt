package com.example.tafakkurai.surfaces.session

import kotlin.test.Test
import kotlin.test.assertEquals

class ActiveSurfaceSessionTest {
    @Test fun backgroundTimeComesFromDeadlineRatherThanRenderTicks() {
        val session = focus()
        assertEquals(1_500, session.remainingSecondsAt(START))
        assertEquals(1_200, session.remainingSecondsAt(START + 300_000))
        assertEquals(0, session.remainingSecondsAt(START + 2_000_000))
    }

    @Test fun pauseRetainsFractionalSecondAndResumeMovesDeadline() {
        val paused = focus().pausedAt(START + 1_250)
        assertEquals(1_498_750L, paused.remainingMs)
        assertEquals(1_499, paused.remainingSecondsAt(START + 10_000))
        val resumed = paused.resumedAt(START + 100_000)
        assertEquals(START + 1_598_750, resumed.endsAtMs)
        assertEquals(1_499, resumed.remainingSecondsAt(START + 100_000))
    }

    @Test fun replayingPauseOrResumeDoesNotMoveDeadline() {
        val paused = focus().pausedAt(START + 1_000)
        assertEquals(paused, paused.pausedAt(START + 2_000))
        val resumed = paused.resumedAt(START + 3_000)
        assertEquals(resumed, resumed.resumedAt(START + 4_000))
    }

    @Test fun boundedSessionCannotExtendPastEightHoursOrTruncateEarnedTime() {
        val paused = focus().pausedAt(START + 1_000)
        assertEquals(paused, paused.resumedAt(paused.expiresAtMs - 100))
        assertEquals(paused, paused.resumedAt(paused.expiresAtMs + 1))
    }

    @Test fun backwardsClockCannotManufactureMoreThanOriginalDuration() {
        assertEquals(1_500, focus().remainingSecondsAt(START - 3_600_000))
    }

    @Test fun prayerCannotBePausedAndCompletionNeverShowsNegativeTime() {
        val prayer = focus().copy(kind = "prayer")
        assertEquals(prayer, prayer.pausedAt(START + 100))
        assertEquals(0, focus().copy(status = ActiveSurfaceSession.COMPLETED).remainingSecondsAt(START))
    }

    private fun focus() = ActiveSurfaceSession(
        id = "session", userId = "user", kind = "focus", titleKey = "focus.label", route = "focus",
        startedAtMs = START, expiresAtMs = START + ActiveSurfaceSession.MAX_LIFETIME_MS,
        timezone = "Asia/Tashkent", endsAtMs = START + 1_500_000, remainingMs = 1_500_000,
        durationSeconds = 1_500,
    )

    private companion object { const val START = 1_800_000_000_000L }
}
