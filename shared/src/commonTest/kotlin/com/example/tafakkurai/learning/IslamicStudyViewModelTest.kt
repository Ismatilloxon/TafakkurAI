package com.example.tafakkurai.learning

import com.example.tafakkurai.i18n.Language
import com.example.tafakkurai.i18n.LanguageStore
import com.example.tafakkurai.i18n.Strings
import com.example.tafakkurai.learning.domain.IslamicStudyCatalog
import com.example.tafakkurai.learning.domain.IslamicStudyRepository
import com.example.tafakkurai.learning.domain.StudyCategory
import com.example.tafakkurai.learning.domain.StudyCommand
import com.example.tafakkurai.learning.domain.StudyKind
import com.example.tafakkurai.learning.domain.StudyProgress
import com.example.tafakkurai.learning.presentation.IslamicStudyEvent
import com.example.tafakkurai.learning.presentation.IslamicStudyViewModel
import com.example.tafakkurai.spiritual.InMemorySpiritualPersistence
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class IslamicStudyViewModelTest {
    @Test
    fun browsingOrSearchingAnyLibraryDoesNotRecordLearning() {
        val fixture = Fixture()
        StudyKind.entries.forEach { kind ->
            fixture.vm.onEvent(IslamicStudyEvent.OpenLibrary(kind))
            assertTrue(fixture.vm.state.categories.all { it.kind == kind })
            val category = fixture.vm.state.categories.first()
            fixture.vm.onEvent(IslamicStudyEvent.Search(" "))
            fixture.vm.onEvent(IslamicStudyEvent.OpenCategory(kind, category.id))
            assertEquals(category, fixture.vm.state.category)
            assertNull(fixture.vm.state.session)
        }
        assertTrue(fixture.repository.startCalls.isEmpty())
        assertTrue(fixture.repository.reviewCalls.isEmpty())
        assertTrue(fixture.repository.progress.isEmpty())
    }

    @Test
    fun startImmediatelyRecordsTheSelectedScopeAndActualCivilTime() {
        val fixture = Fixture()
        val category = fixture.openArabic()

        fixture.vm.onEvent(IslamicStudyEvent.Start)

        val call = fixture.repository.startCalls.single()
        assertEquals(category, call.category)
        assertEquals(fixture.timestamp, call.command.occurredAt)
        assertEquals(FIRST_DAY, call.command.localDate)
        assertEquals("Asia/Tashkent", call.command.timezone)
        assertNotNull(fixture.vm.progress(category))
        val session = assertNotNull(fixture.vm.state.session)
        assertEquals(category.items.first(), session.currentItem)
        assertEquals(0, session.learnedCount)
        assertFalse(session.revealed)
        assertFalse(session.completed)
        assertNull(fixture.vm.state.feedbackKey)
    }

    @Test
    fun aFailedStartKeepsItsIdentityAndOriginalTimeAcrossRetry() {
        val fixture = Fixture()
        fixture.openArabic()
        fixture.repository.failStarts = true
        fixture.vm.onEvent(IslamicStudyEvent.Start)
        val firstAttempt = fixture.repository.startCalls.single()
        assertNull(fixture.vm.state.session)
        assertEquals("study.save_failed", fixture.vm.state.feedbackKey)

        fixture.timestamp = SECOND_DAY_START + 5_000L
        fixture.repository.failStarts = false
        fixture.vm.onEvent(IslamicStudyEvent.Start)

        assertEquals(firstAttempt, fixture.repository.startCalls.last())
        assertNotNull(fixture.vm.state.session)
        assertNull(fixture.vm.state.feedbackKey)
        assertEquals(firstAttempt.command.occurredAt, fixture.vm.progress(firstAttempt.category)?.startedAt)
    }

    @Test
    fun aCardMustBeRevealedBeforeRatingAndAgainReturnsItToTheQueue() {
        val fixture = Fixture()
        val category = fixture.openArabic()
        fixture.vm.onEvent(IslamicStudyEvent.Start)
        fixture.vm.onEvent(IslamicStudyEvent.Rate(learned = true))
        assertTrue(fixture.repository.reviewCalls.isEmpty())

        fixture.grade(learned = false)

        val review = fixture.repository.reviewCalls.single()
        assertEquals(category.items.first().id, review.itemId)
        assertFalse(review.learned)
        val session = assertNotNull(fixture.vm.state.session)
        assertEquals(category.items[1], session.currentItem)
        assertEquals(category.items.first(), session.queue.last())
        assertEquals(0, session.learnedCount)
        assertFalse(session.revealed)
        assertFalse(session.completed)
        assertTrue(assertNotNull(fixture.vm.progress(category)).completedItemIds.isEmpty())
    }

    @Test
    fun returningToATopicResumesTheUnlearnedCardsAndCanReviewAfterCompletion() {
        val fixture = Fixture()
        val category = fixture.openArabic()
        fixture.vm.onEvent(IslamicStudyEvent.Start)
        fixture.grade(learned = true)
        fixture.vm.onEvent(IslamicStudyEvent.OpenLibrary(StudyKind.ARABIC))
        fixture.vm.onEvent(IslamicStudyEvent.OpenCategory(StudyKind.ARABIC, category.id))
        assertNull(fixture.vm.state.session)

        fixture.vm.onEvent(IslamicStudyEvent.Start)

        val resumed = assertNotNull(fixture.vm.state.session)
        assertEquals(category.items.drop(1), resumed.queue)
        assertEquals(1, resumed.learnedCount)
        assertEquals(category.items.size, resumed.total)
        category.items.drop(1).forEach { fixture.grade(learned = true) }
        assertTrue(assertNotNull(fixture.vm.state.session).completed)
        assertEquals(category.items.map { it.id }.toSet(), fixture.vm.progress(category)?.completedItemIds)

        fixture.vm.onEvent(IslamicStudyEvent.RestartReview)
        val review = assertNotNull(fixture.vm.state.session)
        assertFalse(review.completed)
        assertEquals(category.items, review.queue)
        assertEquals(0, review.learnedCount)
    }

    @Test
    fun searchUsesTheCurrentAppLanguageAndArabicSourceText() {
        val fixture = Fixture()
        fixture.vm.onEvent(IslamicStudyEvent.OpenLibrary(StudyKind.ARABIC))
        val category = IslamicStudyCatalog.categories.first { it.kind == StudyKind.ARABIC }

        Language.entries.forEach { language ->
            fixture.languages.choose(language)
            val title = Strings.of(language)[category.titleKey]
            assertNotEquals(category.titleKey, title)
            fixture.vm.onEvent(IslamicStudyEvent.Search(title))
            assertTrue(fixture.vm.state.categories.any { it.id == category.id }, language.code)
        }
        fixture.vm.onEvent(IslamicStudyEvent.Search(category.items.first().arabic))
        assertTrue(fixture.vm.state.categories.any { it.id == category.id })
        fixture.vm.onEvent(IslamicStudyEvent.Search("no-matching-topic-92572"))
        assertTrue(fixture.vm.state.categories.isEmpty())
    }

    @Test
    fun failedGradeRetryRetainsTheOriginalPayloadEvenWhenTheOtherButtonIsTapped() {
        val fixture = Fixture()
        val category = fixture.openArabic()
        fixture.vm.onEvent(IslamicStudyEvent.Start)
        fixture.repository.failReviews = true
        fixture.grade(learned = false)
        val failed = fixture.repository.reviewCalls.single()
        assertEquals("study.save_failed", fixture.vm.state.feedbackKey)
        assertEquals(category.items.first(), fixture.vm.state.session?.currentItem)
        assertTrue(assertNotNull(fixture.vm.state.session).revealed)

        fixture.timestamp += 5_000L
        fixture.repository.failReviews = false
        fixture.vm.onEvent(IslamicStudyEvent.Rate(learned = true))

        assertEquals(failed, fixture.repository.reviewCalls.last())
        assertEquals(category.items[1], fixture.vm.state.session?.currentItem)
        assertEquals(0, fixture.vm.state.session?.learnedCount)
        assertNull(fixture.vm.state.feedbackKey)
    }

    @Test
    fun explicitRetryResendsOnlyAPendingGradeAndOtherwiseDoesNothing() {
        val fixture = Fixture()
        fixture.openArabic()
        fixture.vm.onEvent(IslamicStudyEvent.Start)
        fixture.vm.onEvent(IslamicStudyEvent.RetryPending)
        assertTrue(fixture.repository.reviewCalls.isEmpty())
        fixture.repository.failReviews = true
        fixture.grade(learned = true)
        val failed = fixture.repository.reviewCalls.single()

        fixture.timestamp += 5_000L
        fixture.repository.failReviews = false
        fixture.vm.onEvent(IslamicStudyEvent.RetryPending)

        assertEquals(failed, fixture.repository.reviewCalls.last())
        assertEquals(1, fixture.vm.state.session?.learnedCount)
        assertNull(fixture.vm.state.feedbackKey)
        fixture.vm.onEvent(IslamicStudyEvent.RetryPending)
        assertEquals(2, fixture.repository.reviewCalls.size)
    }

    @Test
    fun reopeningTheSameTopicPreservesTheFailedGradeAndExplicitRetryState() {
        val fixture = Fixture()
        val category = fixture.openArabic()
        fixture.vm.onEvent(IslamicStudyEvent.Start)
        fixture.repository.failReviews = true
        fixture.grade(learned = false)
        val failed = fixture.repository.reviewCalls.single()

        fixture.vm.onEvent(IslamicStudyEvent.OpenCategory(category.kind, category.id))

        assertEquals("study.save_failed", fixture.vm.state.feedbackKey)
        assertTrue(assertNotNull(fixture.vm.state.session).revealed)
        assertEquals(category.items.first(), fixture.vm.state.session?.currentItem)
        assertEquals(1, fixture.repository.reviewCalls.size)
        fixture.repository.failReviews = false
        fixture.vm.onEvent(IslamicStudyEvent.RetryPending)
        assertEquals(failed, fixture.repository.reviewCalls.last())
        assertEquals(category.items[1], fixture.vm.state.session?.currentItem)
        assertNull(fixture.vm.state.feedbackKey)
    }

    @Test
    fun crossingMidnightIncludesAllOfTheNewDaysCardsBeforeCompleting() {
        val fixture = Fixture()
        val category = fixture.openArabic()
        fixture.vm.onEvent(IslamicStudyEvent.Start)
        fixture.grade(learned = true)
        assertEquals(1, fixture.vm.state.session?.learnedCount)

        fixture.timestamp = SECOND_DAY_START + 10_000L
        fixture.grade(learned = true)

        val dayTwoReview = fixture.repository.reviewCalls.last()
        assertEquals(SECOND_DAY, dayTwoReview.command.localDate)
        assertEquals(fixture.timestamp, dayTwoReview.command.occurredAt)
        assertTrue(fixture.repository.successfulStarts.any { it.command.localDate == SECOND_DAY })
        assertFalse(assertNotNull(fixture.vm.state.session).completed)
        assertEquals(1, fixture.vm.state.session?.learnedCount)
        assertEquals(1, fixture.vm.progress(category)?.reviewedToday?.size)

        fixture.grade(learned = true)
        assertFalse(assertNotNull(fixture.vm.state.session).completed)
        fixture.grade(learned = true)
        assertTrue(assertNotNull(fixture.vm.state.session).completed)
        assertEquals(category.items.size, fixture.vm.progress(category)?.reviewedToday?.size)
    }

    @Test
    fun aNewDayStartsReviewAtZeroWhileKeepingLifetimeLearnedProgress() {
        val fixture = Fixture()
        val category = fixture.openArabic()
        fixture.vm.onEvent(IslamicStudyEvent.Start)
        fixture.grade(learned = true)
        fixture.timestamp = SECOND_DAY_START + 10_000L

        fixture.vm.onEvent(IslamicStudyEvent.OpenLibrary(StudyKind.ARABIC))
        fixture.vm.onEvent(IslamicStudyEvent.OpenCategory(StudyKind.ARABIC, category.id))
        fixture.vm.onEvent(IslamicStudyEvent.Start)

        assertEquals(1, fixture.vm.progress(category)?.completedItemIds?.size)
        assertEquals(0, fixture.vm.progress(category)?.reviewedToday?.size)
        assertEquals(0, fixture.vm.state.session?.learnedCount)
        assertEquals(category.items, fixture.vm.state.session?.queue)
    }

    private class Fixture {
        var timestamp = SECOND_DAY_START - 10_000L
        private var nextId = 1
        val repository = RecordingStudyRepository()
        val languages = LanguageStore(InMemorySpiritualPersistence())
        val vm = IslamicStudyViewModel(
            repository = repository,
            languages = languages,
            now = { timestamp },
            dateAt = { if (it < SECOND_DAY_START) FIRST_DAY else SECOND_DAY },
            timezone = { "Asia/Tashkent" },
            newId = { "00000000-0000-4000-8000-${(nextId++).toString().padStart(12, '0')}" },
        )

        fun openArabic(): StudyCategory {
            val category = IslamicStudyCatalog.categories.first { it.kind == StudyKind.ARABIC }
            vm.onEvent(IslamicStudyEvent.OpenCategory(category.kind, category.id))
            return category
        }

        fun grade(learned: Boolean) {
            vm.onEvent(IslamicStudyEvent.Reveal)
            vm.onEvent(IslamicStudyEvent.Rate(learned))
        }
    }

    private data class StartCall(val category: StudyCategory, val command: StudyCommand)
    private data class ReviewCall(
        val category: StudyCategory,
        val itemId: String,
        val learned: Boolean,
        val command: StudyCommand,
    )

    /** Records command boundaries and independently derives persisted day/lifetime progress. */
    private class RecordingStudyRepository : IslamicStudyRepository {
        override var revision = 0
        override var progress: Map<String, StudyProgress> = emptyMap()
        override var loadFailed = false
        var failStarts = false
        var failReviews = false
        val startCalls = mutableListOf<StartCall>()
        val reviewCalls = mutableListOf<ReviewCall>()
        val successfulStarts = mutableListOf<StartCall>()
        private val savedReviews = mutableListOf<ReviewCall>()

        override fun refresh(localDate: String) {
            progress = successfulStarts.groupBy { "${it.category.kind.id}:${it.category.id}" }
                .mapValues { (_, starts) ->
                    val first = starts.minBy { it.command.occurredAt }
                    val learned = savedReviews.filter { it.category == first.category && it.learned }
                    StudyProgress(
                        first.category.kind, first.category.id, first.command.occurredAt,
                        completedItemIds = learned.map { it.itemId }.toSet(),
                        reviewedToday = learned.filter { it.command.localDate == localDate }.map { it.itemId }.toSet(),
                    )
                }
            revision++
        }

        override fun start(category: StudyCategory, command: StudyCommand): Boolean {
            val call = StartCall(category, command)
            startCalls += call
            if (failStarts) return false
            if (successfulStarts.none { it.category == category && it.command.localDate == command.localDate }) {
                successfulStarts += call
            }
            refresh(command.localDate)
            return true
        }

        override fun review(category: StudyCategory, itemId: String, learned: Boolean, command: StudyCommand): Boolean {
            val call = ReviewCall(category, itemId, learned, command)
            reviewCalls += call
            if (failReviews) return false
            if (savedReviews.none { it.command.id == command.id }) savedReviews += call
            refresh(command.localDate)
            return true
        }
    }

    private companion object {
        const val FIRST_DAY = "2026-09-05"
        const val SECOND_DAY = "2026-09-06"
        const val SECOND_DAY_START = 1_788_721_200_000L
    }
}
