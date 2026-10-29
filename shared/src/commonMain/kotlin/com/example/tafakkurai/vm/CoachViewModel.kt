package com.example.tafakkurai.vm

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.tafakkurai.ChatMsg
import com.example.tafakkurai.ai.domain.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/** One local conversation. Model output is display-only; mutations still require a typed preview. */
class CoachViewModel(
    private val responder: LocalChatResponder,
    private val localActions: LocalActionAssistant,
    private val history: LocalChatRepository,
    private val intentInterpreter: LocalIntentInterpreter,
) : ViewModel() {
    var messages by mutableStateOf<List<ChatMsg>>(emptyList())
        private set
    var draft by mutableStateOf("")
    var streaming by mutableStateOf(false)
        private set
    var proposal by mutableStateOf<LocalProposal?>(null)
        private set
    var execution by mutableStateOf<LocalExecutionResult?>(null)
        private set
    var errorKey by mutableStateOf<String?>(null)
        private set
    var modelStatus by mutableStateOf<OnDeviceModelStatus?>(null)
        private set
    var enabled by mutableStateOf(true)
        private set
    var importingSource by mutableStateOf(false)
        private set
    var sourceDraft by mutableStateOf("")
        private set
    private var generation: Job? = null
    private var observer: Job? = null
    private var nextTurnId = 0L
    private var activeTurn: PendingTurn? = null
    private var observedRevision: Long? = null
    private var knownMessageIds = emptySet<String>()
    private var previousPreferences: LocalAiPreferences? = null
    private var sessionClosed = false
    private var committingResponse = false

    private data class PendingTurn(
        val id: Long,
        val sourceMessageId: String,
        val personalization: Boolean,
    ) {
        val responseId: String get() = "pending:$id"
    }

    init {
        observer = viewModelScope.launch {
            history.changes.collect {
                if (!sessionClosed) refreshFromStorage()
            }
        }
    }

    fun send(text: String = draft) {
        if (sessionClosed) return
        val value = text.trim()
        if (value.isEmpty() || !refreshFromStorage() || streaming) return
        if (!enabled) { errorKey = "ai.disabled"; return }
        if (value.length > 4000) { errorKey = "ai.input.too_long"; return }
        invalidatePending(clearInput = false)
        execution = null
        errorKey = null
        val turn = try {
            val row = history.append("me", value)
            // Reconcile from the single source of truth. Appending to an older UI
            // list can duplicate the row when the initial observer runs meanwhile.
            if (!refreshFromStorage() || row.id !in knownMessageIds || !enabled) return
            draft = ""
            PendingTurn(++nextTurnId, row.id, previousPreferences?.personalization == true)
        } catch (cancel: CancellationException) { throw cancel }
        catch (_: Exception) { errorKey = "ai.storage.error"; return }
        activeTurn = turn
        process(value, turn)
    }

    private fun process(question: String, turn: PendingTurn) {
        streaming = true
        // Install the job before starting it, including with an immediate Main dispatcher.
        generation = viewModelScope.launch(start = CoroutineStart.LAZY) {
            var reply = ""
            var keepPreview = false
            try {
                val interpreted = intentInterpreter.interpret(question)
                currentCoroutineContext().ensureActive()
                if (!isCurrent(turn, forceRead = true)) throw CancellationException("Conversation changed")
                modelStatus = interpreted.modelStatus
                val local = when (val intent = interpreted.intent) {
                    ParsedLocalIntent.NotLocalAction -> LocalProposal.NotLocalAction
                    is ParsedLocalIntent.Invalid -> LocalProposal.Invalid(intent.issue, intent.arguments)
                    is ParsedLocalIntent.Action -> localActions.resolve(intent.value)
                }
                if (!isCurrent(turn, forceRead = true)) throw CancellationException("Conversation changed")
                if (local != LocalProposal.NotLocalAction) {
                    proposal = local
                    keepPreview = true
                    return@launch
                }
                messages = messages + ChatMsg("ai", "", turn.responseId)
                responder.answer(question).collect { answer ->
                    currentCoroutineContext().ensureActive()
                    if (!isCurrent(turn)) throw CancellationException("Conversation changed")
                    reply = answer.text
                    modelStatus = answer.status
                    messages = messages.map { if (it.time == turn.responseId) it.copy(text = reply) else it }
                }
                currentCoroutineContext().ensureActive()
                // A clear or privacy change can occur after the final chunk but
                // before completion. Check the original user row before writing.
                if (isCurrent(turn, forceRead = true) && reply.isNotBlank()) {
                    committingResponse = true
                    try {
                        history.append("ai", reply)
                        observedRevision = history.changes.value
                    } finally { committingResponse = false }
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                if (activeTurn == turn) errorKey = "ai.storage.error"
            } finally {
                // An older cancelled adapter may finish after a new response starts.
                // It must never clear that new response, its spinner, or its messages.
                if (activeTurn == turn && !sessionClosed) {
                    if (!keepPreview) activeTurn = null
                    generation = null
                    streaming = false
                    messages = messages.filter { it.time != turn.responseId }
                    refreshFromStorage()
                }
            }
        }
        generation?.start()
    }

    fun stop() = invalidatePending(clearInput = false)

    /** Called at sign-out; an old keyed ViewModel must not observe the next account. */
    fun closeSession() {
        sessionClosed = true
        invalidatePending(clearInput = true)
        observer?.cancel()
        observer = null
        messages = emptyList()
        knownMessageIds = emptySet()
        modelStatus = null
        execution = null
        errorKey = null
        enabled = false
    }

    override fun onCleared() {
        closeSession()
        super.onCleared()
    }

    private fun invalidatePending(clearInput: Boolean) {
        val pendingId = activeTurn?.responseId
        // Revoke ownership before cancellation can run a previous job's finally.
        activeTurn = null
        val oldGeneration = generation
        generation = null
        streaming = false
        if (pendingId != null) messages = messages.filter { it.time != pendingId }
        proposal = null
        importingSource = false
        sourceDraft = ""
        if (clearInput) {
            draft = ""
            execution = null
            modelStatus = null
        }
        oldGeneration?.cancel()
    }

    private fun isCurrent(turn: PendingTurn, forceRead: Boolean = false): Boolean {
        if (sessionClosed || activeTurn != turn) return false
        if (forceRead || observedRevision != history.changes.value) {
            if (!refreshFromStorage()) return false
        }
        return activeTurn == turn && enabled && turn.sourceMessageId in knownMessageIds
    }

    /** Applies one coherent storage snapshot, preserving at most the active output row. */
    private fun refreshFromStorage(): Boolean {
        if (sessionClosed) return false
        return try {
            val revision = history.changes.value
            val prefs = history.preferences()
            val stored = history.history()
            val ids = stored.mapTo(mutableSetOf()) { it.id }
            val turn = activeTurn
            val contextChanged = turn != null && (
                (observedRevision != revision && !committingResponse) || turn.sourceMessageId !in ids ||
                    (turn.personalization && !prefs.personalization)
                )
            val historyReplaced = knownMessageIds.isNotEmpty() && ids.none { it in knownMessageIds }
            val personalizationRevoked = previousPreferences?.personalization == true && !prefs.personalization
            if (!prefs.enabled || contextChanged || historyReplaced || personalizationRevoked) {
                invalidatePending(clearInput = true)
            }
            enabled = prefs.enabled
            previousPreferences = prefs
            knownMessageIds = ids
            observedRevision = revision
            val pending = activeTurn?.takeIf { streaming }?.let { current ->
                messages.firstOrNull { it.time == current.responseId }
            }
            messages = stored.map { ChatMsg(it.role, it.text, it.id) } + listOfNotNull(pending)
            true
        } catch (cancel: CancellationException) { throw cancel }
        catch (_: Exception) {
            invalidatePending(clearInput = true)
            errorKey = "ai.storage.error"
            false
        }
    }

    fun confirmProposal() {
        val turn = activeTurn ?: return
        if (!isCurrent(turn, forceRead = true)) return
        val ready = proposal as? LocalProposal.Ready ?: return
        // Consume the preview before executing so duplicate UI taps cannot repeat it.
        proposal = null
        activeTurn = null
        importingSource = false
        sourceDraft = ""
        execution = try { localActions.execute(ready.action) }
        catch (cancel: CancellationException) { throw cancel }
        catch (_: Exception) { LocalExecutionResult.Failure(LocalActionIssue.ACTION_FAILED) }
    }
    fun cancelProposal() = invalidatePending(clearInput = false)
    fun beginSourceImport() {
        val turn = activeTurn ?: return
        if (isCurrent(turn, forceRead = true) && proposal is LocalProposal.NeedsSource) importingSource = true
    }
    fun updateSourceDraft(value: String) {
        if (!sessionClosed && importingSource) sourceDraft = value.take(localActions.maxSourceChars)
    }
    fun saveSource() {
        val turn = activeTurn ?: return
        if (!isCurrent(turn, forceRead = true)) return
        val action = (proposal as? LocalProposal.NeedsSource)?.action ?: return
        proposal = try { localActions.saveSource(action, sourceDraft) }
        catch (cancel: CancellationException) { throw cancel }
        catch (_: Exception) { LocalProposal.Invalid(LocalActionIssue.ACTION_FAILED) }
        if (proposal is LocalProposal.Ready) { importingSource = false; sourceDraft = "" }
    }
    fun dismissFeedback() {
        execution = null
        errorKey = null
        if (proposal is LocalProposal.Invalid) proposal = null
    }
}

internal fun ProposedAction.previewIdentity(): String = when (this) {
    is ProposedAction.CreateTask -> "task"
    is ProposedAction.LogActivity -> "activity"
    is ProposedAction.CreateHabit -> "habit"
    is ProposedAction.SaveGratitude -> "gratitude"
    is ProposedAction.StartHifz -> "hifz"
    is ProposedAction.CreateFlashcards -> "flashcards"
}
