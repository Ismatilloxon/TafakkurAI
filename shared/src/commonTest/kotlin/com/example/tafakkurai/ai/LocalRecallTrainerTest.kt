package com.example.tafakkurai.ai

import com.example.tafakkurai.ai.domain.LocalLearningKind
import com.example.tafakkurai.ai.domain.LocalLearningObservation
import com.example.tafakkurai.ai.domain.LocalRecallTrainer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LocalRecallTrainerTest {
    @Test
    fun sparseOrUngradedHistoryDoesNotProduceAClaimedPrediction() = runTest {
        assertNull(LocalRecallTrainer.train(emptyList(), 1, NOW))
        assertNull(LocalRecallTrainer.train((1..11).map { observation(it) }, 1, NOW))
        val reads = (1..20).map { observation(it).copy(kind = LocalLearningKind.QURAN_READING) }
        assertNull(LocalRecallTrainer.train(reads, 1, NOW))
    }

    @Test
    fun recordedOutcomesActuallyChangeFittedRecallWithoutCrossSourceLeakage() = runTest {
        val successful = (1..24).map { observation(it, source = "strong", outcome = 1.0) }
        val struggling = (1..24).map { observation(it + 24, source = "weak", outcome = 0.0) }
        val model = assertNotNull(LocalRecallTrainer.train(successful + struggling, 1, NOW))
        val high = assertNotNull(LocalRecallTrainer.probability(model, successful, NOW))
        val low = assertNotNull(LocalRecallTrainer.probability(model, struggling, NOW))
        assertTrue(high > low + 0.25, "Recorded success history must change the fitted result")
        assertTrue(high in 0.0..1.0 && low in 0.0..1.0)
        assertTrue(model.weights.any { it != 0.0 })
        assertTrue(LocalRecallTrainer.valid(model))
    }

    @Test
    fun trainingIsDeterministicAndRepeatedEventIdsDoNotAddTrainingWeight() = runTest {
        val rows = (1..36).map { observation(it, outcome = if (it % 3 == 0) 0.0 else 1.0) }
        val first = assertNotNull(LocalRecallTrainer.train(rows, 1, NOW))
        val repeated = assertNotNull(LocalRecallTrainer.train(rows.reversed() + rows, 1, NOW))
        assertEquals(first, repeated)
        assertEquals(36, repeated.sampleCount)
        assertEquals(28, first.metrics.fittingSampleCount)
        assertEquals(8, first.metrics.validationSampleCount)
        assertNotNull(first.metrics.validationMeanSquaredError)
        assertNotNull(first.metrics.validationBaselineMeanSquaredError)
        assertNotEquals(first.fingerprint, LocalRecallTrainer.fingerprint(rows.drop(1)))
    }

    @Test
    fun simultaneousSamplesAreNotSplitAcrossFittingAndValidation() = runTest {
        val rows = (1..40).map { observation(it).copy(occurredAt = DAY) }
        val model = assertNotNull(LocalRecallTrainer.train(rows, 1, NOW))
        assertEquals(40, model.metrics.fittingSampleCount)
        assertEquals(0, model.metrics.validationSampleCount)
        assertNull(model.metrics.validationMeanSquaredError)
    }

    @Test
    fun malformedGradesAndIntervalsDoNotBecomeTrainingData() {
        val clean = LocalRecallTrainer.clean(listOf(
            observation(1), observation(2).copy(outcome = Double.NaN),
            observation(3).copy(outcome = 1.1), observation(4).copy(elapsedDays = -1.0),
            observation(5).copy(occurredAt = 0), observation(6).copy(sourceId = ""),
        ))
        assertEquals(listOf(observation(1)), clean)
    }

    @Test
    fun cancellationStopsTraining() = runTest {
        var completed = false
        var enteredTraining = false
        val job = launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                enteredTraining = true
                LocalRecallTrainer.train((1..500).map { observation(it) }, 1, NOW)
                completed = true
            } catch (_: CancellationException) { /* cancelled */ }
        }
        job.cancelAndJoin()
        assertTrue(enteredTraining)
        assertTrue(job.isCancelled)
        assertTrue(!completed)
    }

    private fun observation(index: Int, source: String = "1", outcome: Double = 1.0) = LocalLearningObservation(
        "review-$source-$index", LocalLearningKind.HIFZ, source, "1", index * DAY, outcome,
    )

    private companion object {
        const val DAY = 86_400_000L
        const val NOW = 100 * DAY
    }
}
