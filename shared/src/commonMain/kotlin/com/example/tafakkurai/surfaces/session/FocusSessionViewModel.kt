package com.example.tafakkurai.surfaces.session

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.tafakkurai.flashcards.epochMillis
import com.example.tafakkurai.prayer.deviceDateKey
import com.example.tafakkurai.sync.ActivityLog
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class FocusSessionUiState(
    val session: ActiveSurfaceSession? = null,
    val remainingSeconds: Int = 25 * 60,
    val durationSeconds: Int = 25 * 60,
    val isBreak: Boolean = false,
    val running: Boolean = false,
    val completedToday: Int = 0,
    val errorKey: String? = null,
)

/** Rendering ticks are disposable; the durable deadline continues without this ViewModel. */
class FocusSessionViewModel(
    private val repository: SurfaceSessionRepository,
    private val activity: ActivityLog,
) : ViewModel() {
    private val _state = MutableStateFlow(FocusSessionUiState())
    val state = _state.asStateFlow()

    init {
        viewModelScope.launch { repository.sessions.collect { update() } }
        viewModelScope.launch { repository.errorKey.collect { update() } }
        viewModelScope.launch { activity.events.collect { update() } }
        viewModelScope.launch {
            while (true) {
                val current = _state.value.session
                if (current?.status == ActiveSurfaceSession.RUNNING &&
                    epochMillis() >= (current.endsAtMs ?: Long.MAX_VALUE)) repository.refresh()
                update()
                delay(1_000)
            }
        }
    }

    fun toggle() {
        val session = _state.value.session
        when {
            session == null || session.status == ActiveSurfaceSession.COMPLETED -> repository.startFocus(_state.value.isBreak)
            session.status == ActiveSurfaceSession.PAUSED -> repository.resume(session.id)
            else -> repository.pause(session.id)
        }
        update()
    }

    fun reset() {
        _state.value.session?.let { repository.end(it.id) }
        update()
    }

    fun startBreak() {
        repository.startFocus(isBreak = true)
        update()
    }

    private fun update() {
        val session = repository.sessions.value.lastOrNull { it.kind in setOf("focus", "break") }
        _state.value = FocusSessionUiState(
            session = session,
            remainingSeconds = session?.remainingSecondsAt(epochMillis()) ?: 25 * 60,
            durationSeconds = session?.durationSeconds ?: 25 * 60,
            isBreak = session?.kind == "break",
            running = session?.status == ActiveSurfaceSession.RUNNING,
            completedToday = activity.events.value.count {
                it.feature == "productivity" && it.type == "focus_completed" && it.localDate == deviceDateKey()
            },
            errorKey = repository.errorKey.value,
        )
    }
}
