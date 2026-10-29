package com.example.tafakkurai.ai.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.tafakkurai.ai.domain.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class LocalAiSettingsState(
    val preferences: LocalAiPreferences = LocalAiPreferences(),
    val storedBytes: Long = 0,
    val modelStatus: OnDeviceModelStatus = OnDeviceModelStatus.MODEL_NOT_READY,
    val training: Boolean = false,
    val learning: LocalLearningSnapshot? = null,
    val errorKey: String? = null,
)

class LocalAiSettingsViewModel(
    private val chat: LocalChatRepository,
    private val learning: LocalLearningRepository,
    private val model: OnDeviceLanguageModel,
) : ViewModel() {
    private val mutableState = MutableStateFlow(LocalAiSettingsState())
    val state = mutableState.asStateFlow()
    private var trainingJob: Job? = null
    private var refreshJob: Job? = null
    private var resetJob: Job? = null
    private var epoch = 0L
    private var refreshRequest = 0L
    private var languageTag = "en"
    private var closed = false

    init {
        viewModelScope.launch {
            chat.changes.collect {
                try {
                    syncPreferences()
                } catch (cancel: CancellationException) { throw cancel }
                catch (_: Exception) { fail() }
            }
        }
    }
    fun refresh(languageTag: String) {
        if (closed) return
        this.languageTag = languageTag
        refreshJob?.cancel()
        val request = ++refreshRequest
        val privacyEpoch = epoch
        refreshJob = viewModelScope.launch {
            try {
                val status = model.availability(languageTag)
                val preferences = chat.preferences()
                // A status/language refresh must not replace a foreground fit with an older snapshot.
                val loadSnapshot = preferences.enabled && preferences.personalization && !mutableState.value.training
                val snapshot = if (loadSnapshot) {
                    resetJob?.join()
                    learning.snapshot(autoTrain = false)
                } else null
                if (!closed && request == refreshRequest && privacyEpoch == epoch && preferences == chat.preferences()) {
                    mutableState.value = mutableState.value.copy(
                        modelStatus = status,
                        learning = if (loadSnapshot) snapshot else mutableState.value.learning,
                    )
                }
            } catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { fail() }
        }
    }
    fun setEnabled(enabled: Boolean) {
        if (closed) return
        try { chat.setEnabled(enabled); syncPreferences() } catch (_: Exception) { fail() }
    }
    fun setPersonalization(enabled: Boolean) {
        if (closed) return
        try { chat.setPersonalization(enabled); syncPreferences() } catch (_: Exception) { fail(); return }
        if (!enabled) clearMemory()
    }
    fun clearChat() { try { chat.clear() } catch (_: Exception) { fail() } }
    fun clearMemory() {
        if (closed) return
        invalidatePrivateWork()
        val request = epoch
        resetJob = viewModelScope.launch {
            try {
                learning.reset()
                if (!closed && request == epoch) mutableState.value = mutableState.value.copy(learning = null)
            } catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { fail() }
        }
    }
    /** Explicit short foreground fit, never an unbounded background fine-tuning job. */
    fun train() {
        if (closed || mutableState.value.training || !chat.preferences().enabled || !chat.preferences().personalization) return
        invalidatePrivateWork()
        val request = epoch
        mutableState.value = mutableState.value.copy(training = true, errorKey = null)
        trainingJob = viewModelScope.launch {
            try {
                resetJob?.join()
                val snapshot = learning.retrain()
                if (!closed && request == epoch && chat.preferences().personalization && chat.preferences().enabled) {
                    mutableState.value = mutableState.value.copy(learning = snapshot)
                }
            } catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { fail() }
            finally { if (!closed && request == epoch) mutableState.value = mutableState.value.copy(training = false) }
        }
    }
    fun closeSession() {
        closed = true
        invalidatePrivateWork()
        mutableState.value = LocalAiSettingsState(preferences = LocalAiPreferences(enabled = false))
        viewModelScope.cancel()
    }
    fun cancelTraining() = invalidatePrivateWork()
    private fun syncPreferences() {
        val preferences = chat.preferences()
        val changed = preferences != mutableState.value.preferences
        if (changed) invalidatePrivateWork()
        mutableState.value = mutableState.value.copy(
            preferences = preferences, storedBytes = chat.storageBytes(),
        )
        if (changed && preferences.enabled && preferences.personalization) refresh(languageTag)
    }
    private fun invalidatePrivateWork() {
        epoch++
        refreshRequest++
        refreshJob?.cancel()
        refreshJob = null
        trainingJob?.cancel()
        trainingJob = null
        mutableState.value = mutableState.value.copy(learning = null, training = false)
    }
    private fun fail() { if (!closed) mutableState.value = mutableState.value.copy(errorKey = "ai.storage.error") }
}
