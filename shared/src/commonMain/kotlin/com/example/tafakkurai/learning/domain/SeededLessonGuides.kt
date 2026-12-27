package com.example.tafakkurai.learning.domain

/**
 * The existing feature in which a lesson's practice is actually carried out.
 *
 * A lesson never records the practice itself: the gratitude, prayer, habit or journal feature
 * owns that write and emits its own activity event, so doing the practice from a lesson counts
 * exactly the same as doing it from anywhere else in the app.
 */
enum class LessonPractice(val route: String, val labelKey: String, val icon: String) {
    PRAYER("prayer", "learn.practice.open.prayer", "clock"),
    HABITS("habits", "learn.practice.open.habits", "repeat"),
    GRATITUDE("gratitude", "learn.practice.open.gratitude", "heart"),
    REFLECTION("tafakkur", "learn.practice.open.reflection", "edit"),
}

/** A source shown inside a lesson: one already reviewed card from [IslamicStudyCatalog]. */
data class LessonSourceRef(val kind: StudyKind, val categoryId: String) {
    val item: StudyItem? get() = IslamicStudyCatalog.category(kind, categoryId)?.items?.firstOrNull()

    /** The in-app study route that shows this card with its full scope notice. */
    val studyRoute: String get() = "study:${kind.id}:$categoryId"
}

/**
 * Localized teaching content for one app-owned seeded lesson.
 *
 * The backend owns a lesson's identity, order and completion; it stores only an English title and
 * a one-line summary. Every visible word of a seeded lesson resolves through the selected
 * language's catalog from these keys instead, the same way seeded subjects do.
 */
data class LessonGuide(
    val lessonId: String,
    val slug: String,
    val readMinutes: Int,
    val paragraphCount: Int,
    val stepCount: Int,
    val sources: List<LessonSourceRef>,
    val practice: LessonPractice,
) {
    private val prefix: String get() = "learn.seed.lesson.$slug"
    val titleKey: String get() = "$prefix.title"
    val summaryKey: String get() = "$prefix.summary"
    val paragraphKeys: List<String> get() = (1..paragraphCount).map { "$prefix.p$it" }
    val stepKeys: List<String> get() = (1..stepCount).map { "$prefix.step$it" }
    val reflectionKey: String get() = "$prefix.reflect"

    /** Every catalog key this lesson reads, for completeness checks. */
    val allKeys: List<String> get() = listOf(titleKey, summaryKey) + paragraphKeys + stepKeys + reflectionKey
}

/**
 * Guides for the lessons seeded by `backend/migrations/0002_seed.up.sql`, keyed by their fixed
 * UUIDs. Lessons authored elsewhere have no guide and render their backend title and body.
 *
 * Sources are limited to cards already reviewed for the study library (see
 * docs/islamic-study-content.md), so a lesson never introduces unreviewed scripture text.
 */
object SeededLessonGuides {
    val all: List<LessonGuide> = listOf(
        LessonGuide(
            lessonId = "aaaaaaaa-0000-0000-0000-000000000001",
            slug = "salah_why",
            readMinutes = 3,
            paragraphCount = 2,
            stepCount = 3,
            sources = listOf(quran("obligations"), quran("heart"), hadith("intentions")),
            practice = LessonPractice.PRAYER,
        ),
        LessonGuide(
            lessonId = "aaaaaaaa-0000-0000-0000-000000000002",
            slug = "salah_times",
            readMinutes = 3,
            paragraphCount = 2,
            stepCount = 3,
            sources = listOf(quran("obligations"), hadith("daily-worship")),
            practice = LessonPractice.PRAYER,
        ),
        LessonGuide(
            lessonId = "aaaaaaaa-0000-0000-0000-000000000003",
            slug = "salah_consistency",
            readMinutes = 3,
            paragraphCount = 2,
            stepCount = 3,
            sources = listOf(quran("patience"), quran("accountability")),
            practice = LessonPractice.HABITS,
        ),
        LessonGuide(
            lessonId = "bbbbbbbb-0000-0000-0000-000000000001",
            slug = "shukr",
            readMinutes = 3,
            paragraphCount = 2,
            stepCount = 3,
            sources = listOf(hadith("patience"), quran("daily-conduct")),
            practice = LessonPractice.GRATITUDE,
        ),
        LessonGuide(
            lessonId = "bbbbbbbb-0000-0000-0000-000000000002",
            slug = "tafakkur",
            readMinutes = 4,
            paragraphCount = 2,
            stepCount = 3,
            sources = listOf(quran("heart"), hadith("hereafter"), quran("knowledge")),
            practice = LessonPractice.REFLECTION,
        ),
        LessonGuide(
            lessonId = "cccccccc-0000-0000-0000-000000000001",
            slug = "mercy_patience",
            readMinutes = 4,
            paragraphCount = 2,
            stepCount = 3,
            sources = listOf(quran("prophets"), hadith("mercy"), hadith("anger"), quran("patience")),
            practice = LessonPractice.REFLECTION,
        ),
        LessonGuide(
            lessonId = "cccccccc-0000-0000-0000-000000000002",
            slug = "honesty_trust",
            readMinutes = 3,
            paragraphCount = 2,
            stepCount = 3,
            sources = listOf(quran("manners"), hadith("manners"), quran("accountability")),
            practice = LessonPractice.REFLECTION,
        ),
    )

    private val byId: Map<String, LessonGuide> = all.associateBy { it.lessonId }

    fun forLesson(lessonId: String): LessonGuide? = byId[lessonId]

    private fun quran(id: String) = LessonSourceRef(StudyKind.QURAN_MEANING, id)
    private fun hadith(id: String) = LessonSourceRef(StudyKind.HADITH, id)
}
