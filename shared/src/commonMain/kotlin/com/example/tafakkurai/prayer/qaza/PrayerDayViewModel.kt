package com.example.tafakkurai.prayer.qaza

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.tafakkurai.prayer.PRAYER_KEYS
import com.example.tafakkurai.prayer.PrayerMark
import com.example.tafakkurai.prayer.PrayerMarkStore
import com.example.tafakkurai.spiritual.shiftDateKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** What the prayer tracker shows for the selected day. */
data class PrayerDayUiState(
    val date: String,
    val today: String,
    val status: QazaDayStatus,
    val marks: Map<String, PrayerMark>,
    val canGoBack: Boolean,
    val canGoForward: Boolean,
    /** The prayer whose mark is being chosen on an elapsed day, or null. */
    val choosingFor: String? = null,
    /** A write failed; the screen states it rather than pretending it saved. */
    val saveFailed: Boolean = false,
) {
    val isToday: Boolean get() = date == today
    val isYesterday: Boolean get() = shiftDateKey(today, -1) == date
    fun markOf(prayer: String): PrayerMark = marks[prayer] ?: PrayerMark.NONE
    val recorded: Int get() = PRAYER_KEYS.count { markOf(it) != PrayerMark.NONE }
    val jamaat: Int get() = PRAYER_KEYS.count { markOf(it) == PrayerMark.JAMAAT }
    val onTime: Int get() = PRAYER_KEYS.count { markOf(it) == PrayerMark.ONTIME }
    val madeUp: Int get() = PRAYER_KEYS.count { markOf(it) == PrayerMark.QADA }
    val missed: Int get() = if (status == QazaDayStatus.MISSED) PRAYER_KEYS.count { markOf(it) == PrayerMark.NONE } else 0
}

sealed interface PrayerDayEvent {
    /** The screen was entered: show [date], or today when null. */
    data class Open(val date: String?) : PrayerDayEvent
    data object PreviousDay : PrayerDayEvent
    data object NextDay : PrayerDayEvent
    data object GoToToday : PrayerDayEvent

    /** Today's quick control: walk the on-time → jamaat → cleared cycle. */
    data class Cycle(val prayer: String) : PrayerDayEvent

    /** Open the mark choices for an elapsed day's prayer. */
    data class Choose(val prayer: String) : PrayerDayEvent
    data object DismissChoice : PrayerDayEvent
    data class SetMark(val prayer: String, val mark: PrayerMark) : PrayerDayEvent
}

/**
 * State holder for the prayer tracker. Reads and writes go through [PrayerMarkStore], the one
 * source of truth, so the hero ring, the Today card, widgets and this screen always agree; it
 * re-reads whenever the store's revision moves (a local write, a pull, a day rollover).
 *
 * @param award reports a recorded prayer to the progression service; failure is non-fatal because
 *   the mark itself is already durable and syncs through the activity outbox.
 */
class PrayerDayViewModel(
    private val store: PrayerMarkStore,
    initialDate: String? = null,
    private val award: suspend (prayer: String, date: String) -> Unit = { _, _ -> },
) : ViewModel() {

    private var selected: String = initialDate?.takeIf { it <= store.today() } ?: store.today()
    private var choosingFor: String? = null
    private var saveFailed = false

    private val _state = MutableStateFlow(compute())
    val state: StateFlow<PrayerDayUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            store.revision.collect { publish() }
        }
    }

    fun onEvent(event: PrayerDayEvent) {
        when (event) {
            is PrayerDayEvent.Open -> select(event.date?.takeIf { it <= store.today() } ?: store.today())
            PrayerDayEvent.PreviousDay -> move(-1)
            PrayerDayEvent.NextDay -> move(1)
            PrayerDayEvent.GoToToday -> select(store.today())
            is PrayerDayEvent.Cycle -> {
                val next = _state.value.markOf(event.prayer).let { current ->
                    if (current == PrayerMark.QADA) PrayerMark.NONE else current.next()
                }
                write(event.prayer, next)
            }
            is PrayerDayEvent.Choose -> {
                choosingFor = event.prayer.takeIf { it in PRAYER_KEYS }
                publish()
            }
            PrayerDayEvent.DismissChoice -> {
                choosingFor = null
                publish()
            }
            is PrayerDayEvent.SetMark -> {
                choosingFor = null
                write(event.prayer, event.mark)
            }
        }
    }

    private fun move(days: Int) {
        val target = shiftDateKey(selected, days) ?: return
        select(target)
    }

    private fun select(date: String) {
        val today = store.today()
        val earliest = QazaCalendar.earliestBrowsableDate(today, store.trackingStart())
        if (date > today || date < earliest) return
        selected = date
        choosingFor = null
        saveFailed = false
        publish()
    }

    private fun write(prayer: String, mark: PrayerMark) {
        val date = selected
        val ok = store.setMark(prayer, mark, date)
        saveFailed = !ok
        publish()
        if (ok && mark != PrayerMark.NONE) {
            viewModelScope.launch { runCatching { award(prayer, date) } }
        }
    }

    private fun publish() {
        _state.value = compute()
    }

    private fun compute(): PrayerDayUiState {
        val today = store.today()
        if (selected > today) selected = today
        val start = store.trackingStart()
        val record = store.dayRecord(selected)
        val earliest = QazaCalendar.earliestBrowsableDate(today, start)
        return PrayerDayUiState(
            date = selected,
            today = today,
            status = QazaCalendar.status(selected, today, start, record),
            marks = record.marks,
            canGoBack = selected > earliest,
            canGoForward = selected < today,
            choosingFor = choosingFor,
            saveFailed = saveFailed,
        )
    }
}
