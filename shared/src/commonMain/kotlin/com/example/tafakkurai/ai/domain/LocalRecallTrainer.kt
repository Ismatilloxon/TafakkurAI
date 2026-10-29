package com.example.tafakkurai.ai.domain

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.yield
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.min

/**
 * Small on-device logistic model fitted to the owner's graded history. L2 regularization
 * limits overfitting. Features use only information available BEFORE each observed grade.
 * This personalizes recall estimates; it does not train a language model or infer mastery
 * from time spent reading. The chronological holdout is never used for fitting metrics.
 */
internal object LocalRecallTrainer {
    const val ALGORITHM_VERSION = 1
    const val MINIMUM_SAMPLES = 12
    const val MINIMUM_SOURCE_SAMPLES = 3
    private const val FEATURE_COUNT = 8
    private const val DAY_MILLIS = 86_400_000.0

    fun clean(observations: List<LocalLearningObservation>): List<LocalLearningObservation> = observations
        .filter {
            it.id.isNotBlank() && it.sourceId.isNotBlank() && it.itemId.isNotBlank() &&
                it.occurredAt > 0L && it.outcome.isFinite() && it.outcome in 0.0..1.0 &&
                it.kind != LocalLearningKind.QURAN_READING &&
                (it.elapsedDays == null || (it.elapsedDays.isFinite() && it.elapsedDays >= 0.0))
        }
        .sortedWith(compareBy<LocalLearningObservation> { it.occurredAt }.thenBy { it.kind.name }.thenBy { it.id })
        .distinctBy { "${it.kind.name}:${it.id}" }

    /** A change detector only; never used as a security hash or exposed as source content. */
    fun fingerprint(observations: List<LocalLearningObservation>): String {
        var hash = 0xcbf29ce484222325UL
        observations.forEach { row ->
            val fields = listOf(row.id, row.kind.name, row.sourceId, row.itemId,
                row.occurredAt.toString(), row.outcome.toString(), row.elapsedDays.toString())
            fields.forEach { field ->
                "${field.length}:$field".forEach { hash = (hash xor it.code.toULong()) * 0x100000001b3UL }
            }
        }
        return "$ALGORITHM_VERSION:${observations.size}:${hash.toString(16)}"
    }

    suspend fun train(
        observations: List<LocalLearningObservation>,
        version: Int,
        at: Long,
    ): LocalRecallModel? {
        val rows = clean(observations)
        if (rows.size < MINIMUM_SAMPLES) return null
        val examples = examples(rows)
        // With limited data, omit validation instead of reporting training error as validation.
        // Keep all equal-time observations on the same side of the temporal split.
        val cutoff = if (rows.size >= 30) rows[(rows.size * 4 / 5)].occurredAt else null
        val split = cutoff?.let { time -> rows.indexOfFirst { it.occurredAt >= time } } ?: rows.size
        val validationSize = rows.size - split
        val hasHoldout = split >= MINIMUM_SAMPLES && validationSize >= 5
        val fitting = if (hasHoldout) examples.take(split) else examples
        val validation = if (hasHoldout) examples.drop(split) else emptyList()
        val evaluationWeights = fit(fitting)
        val baseline = fitting.map { it.outcome }.average()
        val metrics = LocalTrainingMetrics(
            fittingSampleCount = fitting.size,
            validationSampleCount = validation.size,
            trainingMeanSquaredError = error(fitting, evaluationWeights),
            validationMeanSquaredError = validation.takeIf { it.isNotEmpty() }?.let { error(it, evaluationWeights) },
            validationBaselineMeanSquaredError = validation.takeIf { it.isNotEmpty() }
                ?.map { squared(it.outcome - baseline) }?.average(),
        )
        // Fit the deployed model on all available observations after honest holdout evaluation.
        val weights = if (hasHoldout) fit(examples) else evaluationWeights
        return LocalRecallModel(version, at, fingerprint(rows), rows.size, weights.toList(), metrics)
    }

    fun probability(
        model: LocalRecallModel,
        history: List<LocalLearningObservation>,
        at: Long,
    ): Double? {
        if (history.isEmpty() || model.weights.size != FEATURE_COUNT || model.weights.any { !it.isFinite() }) return null
        val rows = history.sortedBy { it.occurredAt }
        val last = rows.last()
        val elapsed = ((at - last.occurredAt).coerceAtLeast(0L) / DAY_MILLIS)
        val prior = Prior(rows.size, rows.sumOf { it.outcome }, last.occurredAt)
        return predict(features(last.kind, elapsed, prior), model.weights)
    }

    fun valid(model: LocalRecallModel): Boolean = model.version > 0 && model.trainedAt > 0 &&
        model.sampleCount >= MINIMUM_SAMPLES && model.weights.size == FEATURE_COUNT &&
        model.weights.all { it.isFinite() && it in -20.0..20.0 } &&
        model.metrics.fittingSampleCount >= MINIMUM_SAMPLES &&
        model.metrics.validationSampleCount >= 0 &&
        model.metrics.fittingSampleCount + model.metrics.validationSampleCount == model.sampleCount &&
        ((model.metrics.validationSampleCount == 0) == (model.metrics.validationMeanSquaredError == null)) &&
        ((model.metrics.validationSampleCount == 0) == (model.metrics.validationBaselineMeanSquaredError == null)) &&
        model.metrics.trainingMeanSquaredError.isValidError() &&
        (model.metrics.validationMeanSquaredError?.isValidError() ?: true) &&
        (model.metrics.validationBaselineMeanSquaredError?.isValidError() ?: true)

    private fun examples(rows: List<LocalLearningObservation>): List<Example> {
        val priors = mutableMapOf<String, Prior>()
        return rows.map { row ->
            val prior = priors[row.itemKey] ?: Prior()
            val elapsed = row.elapsedDays ?: prior.lastAt?.let {
                (row.occurredAt - it).coerceAtLeast(0L) / DAY_MILLIS
            } ?: 0.0
            val example = Example(features(row.kind, elapsed, prior), row.outcome)
            priors[row.itemKey] = Prior(prior.count + 1, prior.successes + row.outcome, row.occurredAt)
            example
        }
    }

    private fun features(kind: LocalLearningKind, elapsed: Double, prior: Prior): List<Double> = listOf(
        1.0,
        ln(1.0 + min(elapsed, 365.0)) / ln(366.0),
        ln(1.0 + min(prior.count, 100)) / ln(101.0),
        ((prior.successes + 1.0) / (prior.count + 2.0) - 0.5) * 2.0,
        if (kind == LocalLearningKind.HIFZ) 1.0 else 0.0,
        if (kind == LocalLearningKind.FLASHCARDS) 1.0 else 0.0,
        if (kind == LocalLearningKind.QURAN_QUIZ) 1.0 else 0.0,
        if (kind == LocalLearningKind.ISLAMIC_STUDY) 1.0 else 0.0,
    )

    private suspend fun fit(examples: List<Example>): DoubleArray {
        val weights = DoubleArray(FEATURE_COUNT)
        repeat(240) { iteration ->
            if (iteration % 8 == 0) {
                currentCoroutineContext().ensureActive()
                yield()
            }
            val gradient = DoubleArray(FEATURE_COUNT)
            examples.forEach { row ->
                val difference = predict(row.features, weights.asList()) - row.outcome
                for (index in weights.indices) gradient[index] += difference * row.features[index]
            }
            for (index in weights.indices) {
                val regularization = if (index == 0) 0.002 else 0.025
                weights[index] = (weights[index] - 0.3 *
                    (gradient[index] / examples.size + regularization * weights[index])).coerceIn(-20.0, 20.0)
            }
        }
        return weights
    }

    private fun predict(features: List<Double>, weights: List<Double>): Double {
        val score = features.indices.sumOf { features[it] * weights[it] }.coerceIn(-30.0, 30.0)
        return 1.0 / (1.0 + exp(-score))
    }

    private fun error(examples: List<Example>, weights: DoubleArray): Double =
        examples.map { squared(predict(it.features, weights.asList()) - it.outcome) }.average()

    private fun squared(value: Double) = value * value
    private fun Double.isValidError() = isFinite() && this in 0.0..1.0
    private data class Prior(val count: Int = 0, val successes: Double = 0.0, val lastAt: Long? = null)
    private data class Example(val features: List<Double>, val outcome: Double)
}
