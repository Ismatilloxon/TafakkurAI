package com.example.tafakkurai.flashcards.domain

import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

/** Memory strength bucket shown on the deck grade chart. NEW = never reviewed. */
enum class MemoryGrade { NEW, F, E, D, C, B, A }

/** The card-list filter a card belongs to. REVIEW = scheduled, not due, not yet strong. */
enum class CardStatus { NEW, DUE, LEARNING, STRONG, REVIEW }

/** The scheduling facts the grade and status rules need, independent of SQL row types. */
data class CardMemory(
    val state: Int,
    val stability: Double,
    val lastReviewMillis: Long?,
    val dueMillis: Long,
)

data class GradeDistribution(
    val counts: Map<MemoryGrade, Int>,
    val total: Int,
    /** Mean recall probability of reviewed cards, 0–100; null when nothing was reviewed. */
    val percent: Int?,
    val letter: MemoryGrade?,
) {
    fun count(grade: MemoryGrade): Int = counts[grade] ?: 0

    companion object {
        val EMPTY = GradeDistribution(emptyMap(), 0, null, null)
    }
}

/**
 * Grades come from FSRS retrievability: the probability the learner still recalls a card
 * right now. It decays between reviews, so a deck's grade honestly drops when reviews pause.
 */
object FlashcardMemory {
    private const val DAY_MS = 86_400_000.0

    fun retrievability(card: CardMemory, nowMillis: Long): Double? {
        if (card.state == 0) return null
        val last = card.lastReviewMillis ?: return null
        val elapsedDays = max(0.0, (nowMillis - last) / DAY_MS)
        return (1 + elapsedDays / (9 * max(card.stability, 0.1))).pow(-1.0)
    }

    fun letterFor(recall: Double): MemoryGrade = when {
        recall >= 0.95 -> MemoryGrade.A
        recall >= 0.90 -> MemoryGrade.B
        recall >= 0.80 -> MemoryGrade.C
        recall >= 0.70 -> MemoryGrade.D
        recall >= 0.60 -> MemoryGrade.E
        else -> MemoryGrade.F
    }

    fun grade(card: CardMemory, nowMillis: Long): MemoryGrade =
        retrievability(card, nowMillis)?.let(::letterFor) ?: MemoryGrade.NEW

    fun status(card: CardMemory, nowMillis: Long): CardStatus = when {
        card.state == 0 -> CardStatus.NEW
        card.dueMillis <= nowMillis -> CardStatus.DUE
        card.state == 1 || card.state == 3 -> CardStatus.LEARNING
        (retrievability(card, nowMillis) ?: 0.0) >= 0.9 -> CardStatus.STRONG
        else -> CardStatus.REVIEW
    }

    fun distribution(cards: List<CardMemory>, nowMillis: Long): GradeDistribution {
        if (cards.isEmpty()) return GradeDistribution.EMPTY
        val counts = MemoryGrade.entries.associateWith { 0 }.toMutableMap()
        var recallSum = 0.0
        var reviewed = 0
        cards.forEach { card ->
            val recall = retrievability(card, nowMillis)
            if (recall == null) {
                counts[MemoryGrade.NEW] = counts.getValue(MemoryGrade.NEW) + 1
            } else {
                val letter = letterFor(recall)
                counts[letter] = counts.getValue(letter) + 1
                recallSum += recall
                reviewed++
            }
        }
        val mean = if (reviewed == 0) null else recallSum / reviewed
        return GradeDistribution(
            counts = counts,
            total = cards.size,
            percent = mean?.let { (it * 100).roundToInt() },
            letter = mean?.let(::letterFor),
        )
    }
}
