package com.example.tafakkurai.prayer.qaza

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.tafakkurai.prayer.PrayerMarkStore
import com.example.tafakkurai.spiritual.daysInMonth
import com.example.tafakkurai.spiritual.dateKeyOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class QazaCalendarUiState(
    val month: QazaMonth,
    val today: String,
    /** False until the first prayer is recorded: there is no history to show yet. */
    val tracking: Boolean,
    val canGoBack: Boolean,
    val canGoForward: Boolean,
)

sealed interface QazaCalendarEvent {
    data object PreviousMonth : QazaCalendarEvent
    data object NextMonth : QazaCalendarEvent
}

/**
 * The qazo calendar's state: one month of day statuses derived from [PrayerMarkStore]. Restored
 * history (after signing in again) arrives through the store's revision, so the month redraws as
 * soon as the pull lands.
 */
class QazaCalendarViewModel(private val store: PrayerMarkStore) : ViewModel() {

    private var shown: YearMonth = YearMonth.of(store.today()) ?: YearMonth(1970, 1)

    private val _state = MutableStateFlow(compute())
    val state: StateFlow<QazaCalendarUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            store.revision.collect { _state.value = compute() }
        }
    }

    fun onEvent(event: QazaCalendarEvent) {
        val (earliest, latest) = bounds()
        val target = when (event) {
            QazaCalendarEvent.PreviousMonth -> shown.plus(-1)
            QazaCalendarEvent.NextMonth -> shown.plus(1)
        }
        if (target < earliest || target > latest) return
        shown = target
        _state.value = compute()
    }

    private fun bounds(): Pair<YearMonth, YearMonth> {
        val today = store.today()
        val latest = YearMonth.of(today) ?: shown
        val earliest = YearMonth.of(QazaCalendar.earliestBrowsableDate(today, store.trackingStart())) ?: latest
        return earliest to latest
    }

    private fun compute(): QazaCalendarUiState {
        val today = store.today()
        val start = store.trackingStart()
        val (earliest, latest) = bounds()
        shown = shown.coerceIn(earliest, latest)
        val from = dateKeyOf(shown.year, shown.month, 1)
        val to = dateKeyOf(shown.year, shown.month, daysInMonth(shown.year, shown.month))
        val records = store.records(from, to).toMutableMap()
        if (today in from..to) records[today] = store.dayRecord(today)
        return QazaCalendarUiState(
            month = QazaCalendar.month(shown, today, start, records),
            today = today,
            tracking = start != null,
            canGoBack = shown > earliest,
            canGoForward = shown < latest,
        )
    }
}
