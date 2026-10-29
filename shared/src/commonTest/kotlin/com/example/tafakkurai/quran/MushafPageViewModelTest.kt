package com.example.tafakkurai.quran

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class MushafPageViewModelTest {
    @BeforeTest fun setUp() { Dispatchers.setMain(StandardTestDispatcher()) }
    @AfterTest fun tearDown() { Dispatchers.resetMain() }

    @Test fun failedPageTurnClearsThePreviousTextAndRetryLoadsTheRequestedPage() = runTest {
        var unavailable = true
        val repository = FakePages(1..3) { number ->
            if (number == 2 && unavailable) error("offline")
            page(number)
        }
        val vm = MushafPageViewModel(2, repository)
        advanceUntilIdle()
        assertEquals(1, vm.state.value.page?.number)

        vm.next()
        assertEquals(2, vm.state.value.pageNumber)
        assertNull(vm.state.value.page)
        assertTrue(vm.state.value.isLoading)
        advanceUntilIdle()
        assertNull(vm.state.value.page)
        assertFalse(vm.state.value.isLoading)
        assertEquals("quran.mushaf.page_load_failed", vm.state.value.error)

        unavailable = false
        vm.retry()
        advanceUntilIdle()
        assertEquals(2, vm.state.value.page?.number)
        assertNull(vm.state.value.error)
    }

    @Test fun aLateLookupCannotReplaceTheLatestPlaybackAyahPage() = runTest {
        val delayedPage = CompletableDeferred<Unit>()
        var secondPageCalls = 0
        val repository = FakePages(1..3) { number ->
            if (number == 2 && ++secondPageCalls == 1) {
                // Model an adapter that delivers its response even after cancellation.
                withContext(NonCancellable) { delayedPage.await() }
            }
            page(number)
        }
        val vm = MushafPageViewModel(2, repository)
        advanceUntilIdle()

        vm.showAyah(21)
        runCurrent()
        assertTrue(vm.state.value.isLoading)
        vm.showAyah(31)
        runCurrent()
        assertEquals(3, vm.state.value.page?.number)
        delayedPage.complete(Unit)
        advanceUntilIdle()

        assertEquals(3, vm.state.value.pageNumber)
        assertEquals(3, vm.state.value.page?.number)
        assertFalse(vm.state.value.isLoading)
        assertNull(vm.state.value.error)
    }

    @Test fun aLateFailureCannotOverwriteANewerSuccessfulLoadOfTheSamePage() = runTest {
        val delayedFailure = CompletableDeferred<Unit>()
        var firstPageCalls = 0
        val repository = FakePages(1..2) { number ->
            if (number == 1 && ++firstPageCalls == 1) {
                withContext(NonCancellable) { delayedFailure.await() }
                error("old request failed")
            }
            page(number)
        }
        val vm = MushafPageViewModel(2, repository)
        runCurrent()
        vm.select(1)
        runCurrent()
        vm.select(0)
        runCurrent()
        assertEquals(1, vm.state.value.page?.number)

        delayedFailure.complete(Unit)
        advanceUntilIdle()
        assertEquals(1, vm.state.value.page?.number)
        assertNull(vm.state.value.error)
        assertFalse(vm.state.value.isLoading)
    }

    @Test fun returningToTheVisibleAyahCancelsAnOlderPendingLookup() = runTest {
        val delayedPage = CompletableDeferred<Unit>()
        val repository = FakePages(1..3) { number ->
            if (number == 2) withContext(NonCancellable) { delayedPage.await() }
            page(number)
        }
        val vm = MushafPageViewModel(2, repository)
        advanceUntilIdle()
        vm.showAyah(21)
        runCurrent()

        vm.showAyah(11)
        assertEquals(1, vm.state.value.page?.number)
        assertFalse(vm.state.value.isLoading)
        delayedPage.complete(Unit)
        advanceUntilIdle()
        assertEquals(1, vm.state.value.page?.number)
        assertNull(vm.state.value.error)
    }

    @Test fun latestAyahRequestedBeforeChapterMetadataIsRetainedAcrossRetry() = runTest {
        var attempts = 0
        val repository = FakePages(1..3)
        repository.loadRange = {
            if (++attempts == 1) error("offline")
            1..3
        }
        val vm = MushafPageViewModel(2, repository)
        vm.showAyah(21)
        vm.showAyah(31)
        advanceUntilIdle()
        assertEquals("quran.mushaf.pages_load_failed", vm.state.value.error)

        vm.retry()
        advanceUntilIdle()
        assertEquals(3, vm.state.value.page?.number)
        assertNull(vm.state.value.error)
        assertFalse(vm.state.value.isLoading)
    }

    @Test fun failedPlaybackLookupRetriesTheAyahInsteadOfReloadingTheOldPage() = runTest {
        var unavailable = true
        val repository = FakePages(1..3) { number ->
            if (number == 2 && unavailable) error("offline")
            page(number)
        }
        val vm = MushafPageViewModel(2, repository)
        advanceUntilIdle()
        vm.showAyah(21)
        advanceUntilIdle()
        assertEquals("quran.mushaf.page_load_failed", vm.state.value.error)
        assertNull(vm.state.value.page)

        // Playback ticks must not turn an offline error into a tight retry loop.
        vm.showAyah(21)
        advanceUntilIdle()
        assertEquals(listOf(1, 2), repository.pageCalls)
        unavailable = false
        vm.retry()
        advanceUntilIdle()
        assertEquals(2, vm.state.value.page?.number)
        assertNull(vm.state.value.error)
    }

    @Test fun distantAyahLookupIsBoundedAndFurtherAyahsOnThatPageUseTheCache() = runTest {
        val repository = FakePages(1..64)
        val vm = MushafPageViewModel(2, repository)
        advanceUntilIdle()
        vm.showAyah(641)
        advanceUntilIdle()
        assertEquals(64, vm.state.value.page?.number)
        assertTrue(repository.pageCalls.size <= 8, "A distant ayah should not download the whole surah")
        val loaded = repository.pageCalls.toList()

        repeat(20) { vm.showAyah(641) }
        vm.showAyah(642)
        vm.showAyah(643)
        vm.select(0)
        vm.showAyah(642)
        advanceUntilIdle()
        assertEquals(64, vm.state.value.page?.number)
        assertEquals(loaded, repository.pageCalls)
    }

    @Test fun manualPageTurnWinsOverPendingPlaybackLookup() = runTest {
        val delayedPage = CompletableDeferred<Unit>()
        val repository = FakePages(1..3) { number ->
            if (number == 2) withContext(NonCancellable) { delayedPage.await() }
            page(number)
        }
        val vm = MushafPageViewModel(2, repository)
        advanceUntilIdle()
        vm.showAyah(21)
        runCurrent()
        vm.select(2)
        runCurrent()
        assertEquals(3, vm.state.value.page?.number)
        delayedPage.complete(Unit)
        advanceUntilIdle()
        assertEquals(3, vm.state.value.page?.number)
    }

    @Test fun anAyahSpanningTwoPagesStaysOnTheCurrentlyVisiblePage() = runTest {
        val repository = FakePages(1..2) { number ->
            if (number == 1) page(number, 11..21) else page(number, 21..29)
        }
        val vm = MushafPageViewModel(2, repository)
        advanceUntilIdle()
        vm.next()
        advanceUntilIdle()
        vm.showAyah(21)
        advanceUntilIdle()
        assertEquals(2, vm.state.value.page?.number)
        assertEquals(listOf(1, 2), repository.pageCalls)
    }

    private class FakePages(
        private val range: IntRange,
        private val loadPage: suspend (Int) -> MushafPage = { page(it) },
    ) : MushafPageRepository {
        val pageCalls = mutableListOf<Int>()
        var loadRange: suspend () -> IntRange = { range }

        override suspend fun pagesOf(surahNumber: Int): IntRange = loadRange()
        override suspend fun getPage(pageNumber: Int): MushafPage {
            pageCalls += pageNumber
            return loadPage(pageNumber)
        }
    }

    companion object {
        private fun page(number: Int, ayahs: IntRange = number * 10 + 1..number * 10 + 9) = MushafPage(
            number = number,
            lines = listOf(MushafLine.Verse(1, ayahs.map { ayah ->
                MushafWord("عَلَيْهِمْ", ayah, 2, isEndMarker = false)
            })),
            juzNumber = 1,
            surahNumbers = listOf(2),
        )
    }
}
