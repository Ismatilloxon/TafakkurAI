package com.example.tafakkurai.ai.data

import com.example.tafakkurai.ai.domain.LocalLearningKind
import com.example.tafakkurai.ai.domain.LocalLearningObservation
import com.example.tafakkurai.ai.domain.LocalLearningScope
import com.example.tafakkurai.ai.domain.LocalRecallTrainer
import com.example.tafakkurai.db.TafakkurDb
import com.example.tafakkurai.learning.domain.IslamicStudyCatalog
import com.example.tafakkurai.learning.domain.StudyKind
import com.example.tafakkurai.quran.ayahCountOf

internal data class LocalLearningSource(
    val scope: LocalLearningScope,
    val dueItemCount: Int? = null,
    val lastReadAt: Long? = null,
    val nextReviewAt: Long? = null,
) {
    val key: String get() = "${scope.kind.name}:${scope.sourceId}"
}

internal data class LocalLearningHistory(
    val sources: List<LocalLearningSource>,
    val observations: List<LocalLearningObservation>,
)

/** Reads graded numeric evidence and source IDs only; no verse, journal, health or finance text. */
internal class LocalLearningHistoryReader(private val db: TafakkurDb) {
    fun read(at: Long): LocalLearningHistory {
        val sources = mutableListOf<LocalLearningSource>()
        val observations = mutableListOf<LocalLearningObservation>()
        val q = db.localLearningQueries
        q.selectHifzItems().executeAsList().filter { validAyah(it.surah.toLong(), it.ayah.toLong()) }
            .groupBy { it.surah }.forEach { (surah, cards) ->
                sources += LocalLearningSource(
                    LocalLearningScope(LocalLearningKind.HIFZ, surah.toString(), cards.map { it.ayah.toString() }, surahNumber = surah),
                    cards.count { it.state != 0 && it.due <= at },
                    nextReviewAt = cards.filter { it.state != 0 }.minOfOrNull { it.due },
                )
            }
        q.selectHifzOutcomes().executeAsList().filter {
            validAyah(it.surah.toLong(), it.ayah.toLong()) && it.rating in 1..4 && it.reviewedAt <= at
        }.forEach { row ->
            observations += LocalLearningObservation(row.id, LocalLearningKind.HIFZ,
                row.surah.toString(), row.ayah.toString(), row.reviewedAt, if (row.rating >= 2) 1.0 else 0.0)
        }
        q.selectFlashcardItems().executeAsList().groupBy { it.deckId }.forEach { (deckId, cards) ->
            sources += LocalLearningSource(
                LocalLearningScope(LocalLearningKind.FLASHCARDS, deckId, cards.map { it.id }, cards.first().name),
                cards.count { it.state != 0L && it.due <= at },
                nextReviewAt = cards.filter { it.state != 0L }.minOfOrNull { it.due },
            )
        }
        q.selectFlashcardOutcomes().executeAsList().filter { it.rating in 1L..4L && it.reviewedAt <= at }
            .forEach { row ->
                observations += LocalLearningObservation(row.id, LocalLearningKind.FLASHCARDS,
                    row.deckId, row.cardId, row.reviewedAt, if (row.rating >= 2) 1.0 else 0.0, row.elapsedDays)
            }
        db.quranQuizQueries.selectGoals().executeAsList().map { it.surahNumber }.distinct()
            .filter { it in 1L..114L }.forEach { surah ->
                // Existing quizzes test canonical surah metadata, not untested ayah understanding.
                sources += LocalLearningSource(LocalLearningScope(LocalLearningKind.QURAN_QUIZ,
                    surah.toString(), listOf("surah_metadata"), surahNumber = surah.toInt()))
            }
        q.selectQuizOutcomes().executeAsList().filter {
            it.surahNumber in 1L..114L && it.total > 0 && it.correct in 0..it.total && it.completedAt <= at
        }.forEach { row ->
            observations += LocalLearningObservation(row.id, LocalLearningKind.QURAN_QUIZ,
                row.surahNumber.toString(), "surah_metadata", row.completedAt, row.correct.toDouble() / row.total)
        }
        val studyOutcomes = q.selectStudyOutcomes().executeAsList().filter { it.occurredAt in 1L..at }
        db.islamicStudyQueries.selectStarts().executeAsList().distinctBy { "${it.kind}:${it.categoryId}" }
            .forEach { start ->
                val kind = StudyKind.entries.firstOrNull { it.id == start.kind } ?: return@forEach
                val category = IslamicStudyCatalog.category(kind, start.categoryId) ?: return@forEach
                val reviewed = studyOutcomes.filter { it.kind == start.kind && it.categoryId == start.categoryId }
                // A start is not proof that every item in the category has been studied.
                val exactItemIds = reviewed.map { it.itemId }.distinct().sorted()
                    .filter { item -> category.items.any { it.id == item } }
                sources += LocalLearningSource(LocalLearningScope(LocalLearningKind.ISLAMIC_STUDY,
                    "${start.kind}:${start.categoryId}", exactItemIds))
                reviewed.filter { it.itemId in exactItemIds && it.learned in 0L..1L && it.occurredAt <= at }.forEach { row ->
                    observations += LocalLearningObservation(row.id, LocalLearningKind.ISLAMIC_STUDY,
                        "${row.kind}:${row.categoryId}", row.itemId, row.occurredAt, row.learned.toDouble())
                }
            }
        q.selectReadItems().executeAsList().filter { validAyah(it.surah, it.ayah) && it.readAt <= at }
            .groupBy { it.surah }.forEach { (surah, reads) ->
                sources += LocalLearningSource(
                    LocalLearningScope(LocalLearningKind.QURAN_READING, surah.toString(),
                        reads.map { it.ayah.toString() }, surahNumber = surah.toInt()),
                    lastReadAt = reads.maxOf { it.readAt },
                )
            }
        return LocalLearningHistory(sources.sortedWith(compareBy({ it.scope.kind.name }, { it.scope.sourceId })),
            LocalRecallTrainer.clean(observations))
    }

    private fun validAyah(surah: Long, ayah: Long): Boolean =
        surah in 1L..114L && ayah in 1L..ayahCountOf(surah.toInt()).toLong()
}
