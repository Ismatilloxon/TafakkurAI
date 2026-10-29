package com.example.tafakkurai.ai.data

import com.example.tafakkurai.ai.domain.LocalLearningPrediction
import com.example.tafakkurai.ai.domain.LocalAiCipher
import com.example.tafakkurai.ai.domain.UnavailableLocalAiCipher
import com.example.tafakkurai.ai.domain.LocalLearningRepository
import com.example.tafakkurai.ai.domain.LocalLearningSnapshot
import com.example.tafakkurai.ai.domain.LocalRecallModel
import com.example.tafakkurai.ai.domain.LocalRecallTrainer
import com.example.tafakkurai.ai.domain.LocalTrainingMetrics
import com.example.tafakkurai.ai.domain.LocalTrainingStatus
import com.example.tafakkurai.db.TafakkurDb
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Device-only derived model. SQLDelight remains the sole learning-history source of truth.
 * The account-scoped row contains weights/metrics, never source text or copied user records.
 * Call retrain only after the user enables local personalization. All reads work offline.
 */
class SqlLocalLearningRepository(
    private val db: TafakkurDb,
    private val now: () -> Long,
    private val ownerId: () -> String = { "" },
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val cipher: LocalAiCipher = UnavailableLocalAiCipher(),
) : LocalLearningRepository {
    private val gate = Mutex()
    private val reader = LocalLearningHistoryReader(db)
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun snapshot(autoTrain: Boolean): LocalLearningSnapshot = operate {
        val owner = ownerId()
        val at = now().coerceAtLeast(1L)
        val history = readHistory(owner, at)
        val model = readModel(owner)
        if (autoTrain && model?.fingerprint != LocalRecallTrainer.fingerprint(history.observations)) {
            trainLocked(owner, at, history, model)
        } else {
            check(owner == ownerId())
            snapshotOf(history, model, at)
        }
    }

    override suspend fun retrain(): LocalLearningSnapshot = operate {
        val owner = ownerId()
        val at = now().coerceAtLeast(1L)
        trainLocked(owner, at, readHistory(owner, at), readModel(owner))
    }

    override suspend fun reset() = withContext(dispatcher) {
        gate.withLock {
            currentCoroutineContext().ensureActive()
            db.localLearningQueries.deleteModel(ownerId())
        }
    }

    private suspend fun trainLocked(
        owner: String,
        at: Long,
        history: LocalLearningHistory,
        previous: LocalRecallModel?,
    ): LocalLearningSnapshot {
        val trained = LocalRecallTrainer.train(history.observations, (previous?.version ?: 0) + 1, at)
        currentCoroutineContext().ensureActive()
        check(owner == ownerId())
        // Training suspends: do not install a model against deleted or changed history.
        val current = readHistory(owner, now().coerceAtLeast(at))
        if (LocalRecallTrainer.fingerprint(current.observations) != LocalRecallTrainer.fingerprint(history.observations)) {
            return snapshotOf(current, previous, now().coerceAtLeast(at)).copy(status = LocalTrainingStatus.STALE)
        }
        if (trained == null) {
            db.localLearningQueries.deleteModel(owner)
        } else {
            val ciphertext = cipher.seal(json.encodeToString(StoredRecallModel.from(trained, owner)))
            db.localLearningQueries.putModel(owner, ciphertext)
        }
        return snapshotOf(current, trained, at)
    }

    private fun snapshotOf(history: LocalLearningHistory, model: LocalRecallModel?, at: Long): LocalLearningSnapshot {
        val current = model?.fingerprint == LocalRecallTrainer.fingerprint(history.observations)
        val status = when {
            history.observations.size < LocalRecallTrainer.MINIMUM_SAMPLES -> LocalTrainingStatus.INSUFFICIENT_DATA
            model == null -> LocalTrainingStatus.NOT_TRAINED
            !current -> LocalTrainingStatus.STALE
            else -> LocalTrainingStatus.READY
        }
        val bySource = history.observations.groupBy { it.sourceKey }
        val predictions = history.sources.map { source ->
            val evidence = bySource[source.key].orEmpty()
            val byItem = evidence.groupBy { it.itemKey }
            val probabilities = if (current && evidence.size >= LocalRecallTrainer.MINIMUM_SOURCE_SAMPLES) {
                byItem.values.mapNotNull { LocalRecallTrainer.probability(model, it, at) }
            } else emptyList()
            LocalLearningPrediction(
                scope = source.scope,
                evidenceCount = evidence.size,
                observedItemCount = byItem.size,
                dueItemCount = source.dueItemCount,
                lastObservedAt = evidence.maxOfOrNull { it.occurredAt } ?: source.lastReadAt,
                recallProbability = probabilities.takeIf { it.isNotEmpty() }?.average(),
                observedSuccessRate = evidence.takeIf { it.isNotEmpty() }?.map { it.outcome }?.average(),
                nextReviewAt = source.nextReviewAt,
            )
        }.sortedWith(compareByDescending<LocalLearningPrediction> { it.dueItemCount ?: 0 }
            .thenBy { it.recallProbability ?: Double.POSITIVE_INFINITY }
            .thenBy { it.lastObservedAt ?: Long.MIN_VALUE }
            .thenBy { it.scope.kind.name }.thenBy { it.scope.sourceId })
        return LocalLearningSnapshot(status, history.observations.size, model?.version, model?.trainedAt,
            model?.sampleCount ?: 0, model?.metrics, predictions)
    }

    private fun readHistory(owner: String, at: Long): LocalLearningHistory {
        var loaded: LocalLearningHistory? = null
        db.transaction { loaded = mergeRemoteHifzHistory(db, reader.read(at), owner, at) }
        return checkNotNull(loaded)
    }

    private fun readModel(owner: String): LocalRecallModel? {
        val payload = db.localLearningQueries.selectModel(owner).executeAsOneOrNull() ?: return null
        if (payload.length > 32_768) return null
        val plaintext = cipher.open(payload)
        return runCatching { json.decodeFromString<StoredRecallModel>(plaintext).toModel(owner) }
            .getOrNull()?.takeIf(LocalRecallTrainer::valid)
    }

    private suspend fun operate(block: suspend () -> LocalLearningSnapshot): LocalLearningSnapshot = withContext(dispatcher) {
        gate.withLock {
            try {
                currentCoroutineContext().ensureActive()
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Error is typed and contains no database exception or private source content.
                LocalLearningSnapshot(LocalTrainingStatus.ERROR)
            }
        }
    }
}

@Serializable
private data class StoredRecallModel(
    val ownerId: String,
    val algorithm: Int,
    val version: Int,
    val trainedAt: Long,
    val fingerprint: String,
    val sampleCount: Int,
    val weights: List<Double>,
    val fittingSampleCount: Int,
    val validationSampleCount: Int,
    val trainingError: Double,
    val validationError: Double?,
    val baselineError: Double?,
) {
    fun toModel(owner: String): LocalRecallModel {
        require(algorithm == LocalRecallTrainer.ALGORITHM_VERSION && ownerId == owner)
        return LocalRecallModel(version, trainedAt, fingerprint, sampleCount, weights,
            LocalTrainingMetrics(fittingSampleCount, validationSampleCount, trainingError, validationError, baselineError))
    }

    companion object {
        fun from(model: LocalRecallModel, owner: String) = StoredRecallModel(owner, LocalRecallTrainer.ALGORITHM_VERSION,
            model.version, model.trainedAt, model.fingerprint, model.sampleCount, model.weights,
            model.metrics.fittingSampleCount, model.metrics.validationSampleCount,
            model.metrics.trainingMeanSquaredError, model.metrics.validationMeanSquaredError,
            model.metrics.validationBaselineMeanSquaredError)
    }
}
