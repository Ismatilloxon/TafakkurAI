package com.example.tafakkurai.learning.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.tafakkurai.ai.domain.LocalAiPreferences
import com.example.tafakkurai.ai.domain.LocalChatRepository
import com.example.tafakkurai.ai.domain.LocalLearningRepository
import com.example.tafakkurai.ai.domain.LocalLearningSnapshot
import com.example.tafakkurai.ai.domain.LocalTrainingStatus
import com.example.tafakkurai.prayer.deviceDateKey
import com.example.tafakkurai.progression.domain.LocalProgressionSnapshot
import com.example.tafakkurai.sleep.SleepTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class LocalLearningHomeState(
    val preferences: LocalAiPreferences = LocalAiPreferences(),
    val loading: Boolean = false,
    val learning: LocalLearningSnapshot? = null,
    val errorKey: String? = null,
    val progression: LocalProgressionSnapshot? = null,
    val nextReviewDates: Map<String, String> = emptyMap(),
    val todayKey: String = "",
)

/** The learning hub reads the same private model as chat; opening a screen never trains it. */
class LocalLearningHomeViewModel(
    private val learning: LocalLearningRepository,
    private val chat: LocalChatRepository,
    private val progression: () -> LocalProgressionSnapshot? = { null },
    private val today: () -> String = ::deviceDateKey,
    private val dateOf: (Long) -> String = { SleepTime.dateKeyOf(it) },
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    private val mutableState = MutableStateFlow(LocalLearningHomeState())
    val state = mutableState.asStateFlow()
    private var refreshJob: Job? = null

    init {
        viewModelScope.launch {
            var previous: LocalAiPreferences? = null
            chat.changes.collect {
                val preferences = try { chat.preferences() } catch (_: Exception) {
                    mutableState.value = LocalLearningHomeState(errorKey = "ai.storage.error")
                    return@collect
                }
                if (preferences != previous) {
                    previous = preferences
                    refresh()
                }
            }
        }
    }

    fun refresh() {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            try {
                val preferences = chat.preferences()
                val mayRead = preferences.enabled && preferences.personalization
                mutableState.value = LocalLearningHomeState(preferences = preferences, loading = mayRead)
                if (!mayRead) return@launch
                val snapshot = learning.snapshot(autoTrain = false)
                val progress = withContext(dispatcher) { progression() }
                val nextDates = snapshot.predictions.mapNotNull { prediction ->
                    prediction.nextReviewAt?.let { "${prediction.scope.kind}:${prediction.scope.sourceId}" to dateOf(it) }
                }.toMap()
                // Consent may have changed while a database read was in flight.
                val current = chat.preferences()
                mutableState.value = if (current != preferences) {
                    LocalLearningHomeState(preferences = current)
                } else {
                    LocalLearningHomeState(preferences, learning = snapshot,
                        errorKey = if (snapshot.status == LocalTrainingStatus.ERROR) "ai.storage.error" else null,
                        progression = progress, nextReviewDates = nextDates, todayKey = today())
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutableState.value = mutableState.value.copy(loading = false, learning = null, errorKey = "ai.storage.error")
            }
        }
    }
}
