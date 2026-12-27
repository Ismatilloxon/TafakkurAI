package com.example.tafakkurai.learning

import app.cash.sqldelight.driver.native.NativeSqliteDriver
import com.example.tafakkurai.db.TafakkurDb
import com.example.tafakkurai.db.createTafakkurDb
import com.example.tafakkurai.spiritual.PrefPersistence
import com.example.tafakkurai.sync.ActivityLog
import com.example.tafakkurai.vm.LearnViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import uz.tafakkur.domain.model.CompleteLessonCommand
import uz.tafakkur.domain.model.Gamification
import uz.tafakkur.domain.model.Lesson
import uz.tafakkur.domain.model.LessonCompletion
import uz.tafakkur.domain.model.Subject
import uz.tafakkur.domain.repository.LearnRepository
import uz.tafakkur.domain.usecase.CompleteLessonUseCase
import uz.tafakkur.domain.usecase.GetLessonUseCase
import uz.tafakkur.domain.usecase.GetLessonsUseCase
import uz.tafakkur.domain.usecase.GetSubjectsUseCase
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The lesson reader's path: open, place within the subject, complete once, move to the next. */
@OptIn(ExperimentalCoroutinesApi::class)
class LearnLessonFlowTest {
    @BeforeTest fun setUp() { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    @AfterTest fun tearDown() { Dispatchers.resetMain() }

    @Test
    fun lessonKnowsItsPlaceAndTheNextLesson() = withViewModel { vm, _, _ ->
        vm.openSubject(SUBJECT)
        vm.openLesson(SECOND)
        assertEquals(SECOND, vm.selectedLesson?.id)
        assertEquals(2, vm.selectedLessonPosition)
        assertEquals(2, vm.selectedSubjectLessonCount)
        assertNull(vm.nextLesson, "The last lesson has nothing after it")
        assertEquals(SUBJECT, vm.selectedLessonSubject?.id)
        assertNotNull(vm.selectedLessonSubject?.titleKey, "Seeded subjects resolve through the catalog")

        vm.openLesson(FIRST)
        assertEquals(1, vm.selectedLessonPosition)
        assertEquals(SECOND, vm.nextLesson?.id)
    }

    @Test
    fun completionIsRecordedOnceAndTheSubjectListUpdatesAtOnce() = withViewModel { vm, repo, activity ->
        vm.openSubject(SUBJECT)
        vm.openLesson(FIRST)
        vm.completeSelectedLesson()
        vm.completeSelectedLesson()

        assertEquals(1, repo.completions, "A second tap must not send a second command")
        assertNotNull(vm.completion)
        assertTrue(vm.selectedLesson!!.completed)
        assertTrue(vm.lessons.first { it.id == FIRST }.completed, "Subject list shows the checkmark")
        assertEquals(1, activity.events.value.count { it.type == "lesson_completed" && it.entityId == FIRST })
    }

    @Test
    fun nextLessonOpensInPlaceAndClearsTheCompletionView() = withViewModel { vm, _, activity ->
        vm.openSubject(SUBJECT)
        vm.openLesson(FIRST)
        vm.completeSelectedLesson()
        vm.openNextLesson()

        assertEquals(SECOND, vm.selectedLesson?.id)
        assertNull(vm.completion, "The next lesson opens as a lesson, not as the previous result")
        assertEquals(1, activity.events.value.count { it.type == "lesson_started" && it.entityId == SECOND })
    }

    private class FakeLearnRepository : LearnRepository {
        var completions = 0
        private val rows = mutableListOf(
            Lesson(FIRST, SUBJECT, "The Practice of Shukr", "summary", 1),
            Lesson(SECOND, SUBJECT, "Tafakkur: Mindful Reflection", "summary", 2),
        )

        override suspend fun subjects() = listOf(Subject(SUBJECT, "Gratitude & Tafakkur", "", 2))
        override suspend fun lessons(subjectId: String) = rows.filter { it.subjectId == subjectId }
        override suspend fun lesson(lessonId: String) = rows.first { it.id == lessonId }
        override suspend fun complete(lessonId: String, command: CompleteLessonCommand): LessonCompletion {
            completions++
            for (i in rows.indices) if (rows[i].id == lessonId) rows[i] = rows[i].copy(completed = true)
            return LessonCompletion(
                eventId = command.eventId,
                lessonId = lessonId,
                localDate = command.localDate,
                timezone = command.timezone,
                completedAt = "2026-12-23T08:00:00Z",
                gamification = Gamification(streak = 3, level = 2, xp = 120, xpNext = 200),
            )
        }
    }

    private class MemoryPrefs : PrefPersistence {
        private val values = mutableMapOf<String, String>()
        override fun get(key: String) = values[key]
        override fun put(key: String, value: String) { values[key] = value }
        override fun remove(key: String) { values.remove(key) }
    }

    private fun withViewModel(block: (LearnViewModel, FakeLearnRepository, ActivityLog) -> Unit) {
        val driver = NativeSqliteDriver(TafakkurDb.Schema, "learn-lesson-flow-test", onConfiguration = { it.copy(inMemory = true) })
        try {
            val db = createTafakkurDb(driver)
            val activity = ActivityLog(db, now = { 1_000L }, timezone = { "Asia/Tashkent" }, localDate = { "2026-12-23" })
            val repo = FakeLearnRepository()
            val vm = LearnViewModel(
                GetSubjectsUseCase(repo),
                GetLessonsUseCase(repo),
                GetLessonUseCase(repo),
                CompleteLessonUseCase(repo),
                activity,
                MemoryPrefs(),
            )
            block(vm, repo, activity)
        } finally {
            driver.close()
        }
    }

    private companion object {
        const val SUBJECT = "22222222-2222-2222-2222-222222222222"
        const val FIRST = "bbbbbbbb-0000-0000-0000-000000000001"
        const val SECOND = "bbbbbbbb-0000-0000-0000-000000000002"
    }
}
