package com.example.tafakkurai.ai.domain

/** An outcome is never inferred from opening a page or starting a lesson. */
enum class LocalLearningKind { HIFZ, FLASHCARDS, QURAN_QUIZ, ISLAMIC_STUDY, QURAN_READING }

enum class LocalTrainingStatus { NOT_TRAINED, INSUFFICIENT_DATA, READY, STALE, ERROR }

/** IDs refer only to actual local source records, not generated study material. */
data class LocalLearningScope(
    val kind: LocalLearningKind,
    val sourceId: String,
    val itemIds: List<String>,
    val sourceTitle: String? = null,
    val surahNumber: Int? = null,
)

data class LocalLearningPrediction(
    val scope: LocalLearningScope,
    val evidenceCount: Int,
    val observedItemCount: Int,
    val dueItemCount: Int?,
    val lastObservedAt: Long?,
    /** Null means there is no trained, current model or too little evidence for this source. */
    val recallProbability: Double?,
    val observedSuccessRate: Double?,
    /** Earliest persisted schedule for this source; null when this source has no scheduler. */
    val nextReviewAt: Long? = null,
)

/** Actual squared prediction errors, not a claimed accuracy/confidence percentage. */
data class LocalTrainingMetrics(
    val fittingSampleCount: Int,
    val validationSampleCount: Int,
    val trainingMeanSquaredError: Double,
    val validationMeanSquaredError: Double?,
    val validationBaselineMeanSquaredError: Double?,
)

data class LocalLearningSnapshot(
    val status: LocalTrainingStatus,
    val sampleCount: Int = 0,
    val modelVersion: Int? = null,
    val trainedAt: Long? = null,
    val trainedSampleCount: Int = 0,
    val metrics: LocalTrainingMetrics? = null,
    val predictions: List<LocalLearningPrediction> = emptyList(),
)

interface LocalLearningRepository {
    suspend fun snapshot(autoTrain: Boolean = false): LocalLearningSnapshot
    suspend fun retrain(): LocalLearningSnapshot
    /** Erases the fitted model; original learning records remain the source of truth. */
    suspend fun reset()
}

/** A graded recall/quiz observation. Reading without a grade is deliberately absent. */
internal data class LocalLearningObservation(
    val id: String,
    val kind: LocalLearningKind,
    val sourceId: String,
    val itemId: String,
    val occurredAt: Long,
    val outcome: Double,
    val elapsedDays: Double? = null,
) {
    val itemKey: String get() = "${kind.name}:$sourceId:$itemId"
    val sourceKey: String get() = "${kind.name}:$sourceId"
}

internal data class LocalRecallModel(
    val version: Int,
    val trainedAt: Long,
    val fingerprint: String,
    val sampleCount: Int,
    val weights: List<Double>,
    val metrics: LocalTrainingMetrics,
)
