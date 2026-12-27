package com.example.tafakkurai.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.tafakkurai.*
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.journal.presentation.JournalViewModel
import com.example.tafakkurai.prayer.CalendarDate
import com.example.tafakkurai.prayer.PrayerMark
import com.example.tafakkurai.prayer.PrayerProgressViewModel
import com.example.tafakkurai.prayer.qaza.PrayerDayEvent
import com.example.tafakkurai.prayer.qaza.PrayerDayUiState
import com.example.tafakkurai.prayer.qaza.PrayerDayViewModel
import com.example.tafakkurai.prayer.qaza.QazaDayStatus
import com.example.tafakkurai.i18n.LocalStrings
import com.example.tafakkurai.i18n.formatHeaderDate
import com.example.tafakkurai.i18n.trCount
import com.example.tafakkurai.spiritual.parseDateKey
import com.example.tafakkurai.ui.components.TfChoiceRow
import com.example.tafakkurai.ui.components.TfDetent
import com.example.tafakkurai.ui.components.TfIconButton
import com.example.tafakkurai.ui.components.TfInlineError
import com.example.tafakkurai.ui.components.TfSheet
import com.example.tafakkurai.ui.components.TfSheetHeader
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.example.tafakkurai.prayer.localizedPrayerCountdownIn
import com.example.tafakkurai.prayer.localizedPrayerName
import com.example.tafakkurai.prayer.rememberPrayerTimes
import com.example.tafakkurai.ui.*
import org.koin.mp.KoinPlatform.getKoin
import uz.tafakkur.domain.usecase.TrackPrayerUseCase
import com.example.tafakkurai.ui.components.TfArabicOrnament
import androidx.compose.ui.text.style.TextAlign
import com.example.tafakkurai.ui.components.TfButtonSize
import com.example.tafakkurai.ui.components.TfCustomRow
import com.example.tafakkurai.ui.components.TfPlainButton
import com.example.tafakkurai.ui.components.TfRowIcon
import com.example.tafakkurai.ui.components.TfSection

// ── Prayer tracker ───────────────────────────────────────────────────────────
/**
 * One day of prayers. Opens on today (or [initialDate] when reached from the qazo calendar);
 * the arrows under the bar step through elapsed days so yesterday or last month can be read and
 * corrected. The bar's calendar button opens the qazo month view.
 */
@Composable
fun PrayerTrackerScreen(onBack: () -> Unit, onOpenQaza: () -> Unit, initialDate: String? = null) {
    val c = LocalTf.current
    val vm: PrayerDayViewModel = viewModel(key = if (initialDate == null) "prayer-day:root" else "prayer-day:detail") {
        val trackPrayer = getKoin().get<TrackPrayerUseCase>()
        PrayerDayViewModel(getKoin().get(), initialDate, award = { prayer, date -> trackPrayer(prayer, date) })
    }
    LaunchedEffect(initialDate) { vm.onEvent(PrayerDayEvent.Open(initialDate)) }
    val ui by vm.state.collectAsState()
    // Times + countdown come from the device location (fallback list until a fix lands).
    val times = rememberPrayerTimes()
    val prayerVm: PrayerProgressViewModel = viewModel { PrayerProgressViewModel(getKoin().get()) }
    val hasSchedule = prayerVm.state.nextKey.isNotBlank()
    val nextLine = if (hasSchedule) {
        tr("prayer.next", localizedPrayerName(prayerVm.state.nextKey), localizedPrayerCountdownIn(prayerVm.state.minutesToNext))
    } else {
        tr("prayer.location.required_short")
    }
    val dayLabel = prayerDayLabel(ui)

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            BackBar(tr("prayer.title"), onBack, right = {
                TfIconButton("calendar", tr("prayer.qaza.open_a11y"), onOpenQaza)
            })
            PrayerDaySwitcher(ui, dayLabel, vm::onEvent)
            ScrollBody {
                // The day's standing, stated once. Today: how many are recorded and when the next
                // one falls. An elapsed day: how many are still qazo.
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = TfLayout.screenMargin),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(TfSpace.xs),
                ) {
                    TfArabicOrnament("الصلاة", sizeSp = 34f, color = c.labelTertiary, align = TextAlign.Center)
                    TfText(prayerDayTitle(ui), T.title2, if (ui.missed > 0) c.destructive else c.label, align = TextAlign.Center)
                    TfText(
                        if (ui.isToday) nextLine else prayerDayDetail(ui),
                        T.subheadline,
                        c.labelSecondary,
                        align = TextAlign.Center,
                    )
                }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = HPAD.dp),
                    horizontalArrangement = Arrangement.spacedBy(TfSpace.sm),
                ) {
                    if (ui.isToday) {
                        StatTile("${ui.recorded}", tr("prayer.stat.recorded"))
                        StatTile("${ui.jamaat}", tr("prayer.stat.jamaat"))
                        StatTile("${ui.onTime}", tr("prayer.stat.ontime"))
                    } else {
                        StatTile("${ui.onTime + ui.jamaat}", tr("prayer.stat.prayed"))
                        StatTile("${ui.missed}", tr("prayer.stat.qaza"), if (ui.missed > 0) c.destructive else null)
                        StatTile("${ui.madeUp}", tr("prayer.stat.made_up"))
                    }
                }
                // The five prayers as one grouped list. Each row records its own prayer; the trailing
                // control says in words what the prayer is recorded as, and the state's colour is a
                // second reading of the same word, never the only one.
                TfSection(
                    header = if (ui.isToday) tr("prayer.today.overline") else tr("prayer.day.overline", dayLabel),
                    footer = if (ui.isToday) tr("prayer.privacy") else tr("prayer.day.footer"),
                    separatorInset = TfLayout.separatorInsetWithIcon,
                ) {
                    items(PRAYER_TRACKER_ROWS) { p ->
                        val mark = ui.markOf(p.key)
                        val owed = mark == PrayerMark.NONE && ui.status == QazaDayStatus.MISSED
                        val (icon, tint) = prayerRowGlyph(mark, owed)
                        val stateLabel = when {
                            owed -> tr("prayer.state.missed")
                            mark == PrayerMark.NONE -> tr("prayer.action.log")
                            else -> tr("prayer.state.${mark.id}")
                        }
                        TfCustomRow(minHeight = TfLayout.rowHeightSubtitle) {
                            TfRowIcon(icon, tint)
                            Spacer(Modifier.width(TfSpace.md))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(TfSpace.sm),
                                ) {
                                    TfText(localizedPrayerName(p.key), T.body, c.label)
                                    TfArabicOrnament(p.arabic, sizeSp = 15f, color = c.labelTertiary)
                                }
                                TfText(
                                    if (ui.isToday) times[p.key] ?: tr("prayer.time.unavailable")
                                    else prayerMarkDetail(mark, owed),
                                    T.footnote,
                                    if (owed) c.destructive else c.labelSecondary,
                                )
                            }
                            TfPlainButton(
                                label = stateLabel,
                                onClick = {
                                    vm.onEvent(
                                        if (ui.isToday) PrayerDayEvent.Cycle(p.key) else PrayerDayEvent.Choose(p.key),
                                    )
                                },
                                emphasized = mark != PrayerMark.NONE,
                                destructive = owed,
                                size = TfButtonSize.Small,
                            )
                        }
                    }
                }
                if (ui.saveFailed) {
                    TfInlineError(tr("prayer.save_failed"), Modifier.padding(horizontal = HPAD.dp))
                }
                ProactiveCard(
                    prayerDayInsight(ui),
                    action = if (ui.missed > 0 || !ui.isToday) tr("prayer.qaza.open") else null,
                    onAction = onOpenQaza,
                    modifier = Modifier.padding(horizontal = HPAD.dp),
                )
            }
        }
        val choosing = ui.choosingFor
        TfSheet(
            visible = choosing != null,
            onDismiss = { vm.onEvent(PrayerDayEvent.DismissChoice) },
            dismissLabel = tr("prayer.choice.cancel"),
            detent = TfDetent.Medium,
        ) {
            if (choosing != null) {
                TfSheetHeader(
                    title = tr("prayer.choice.title", localizedPrayerName(choosing), dayLabel),
                    leading = {
                        TfBarAction(tr("prayer.choice.cancel"), { vm.onEvent(PrayerDayEvent.DismissChoice) })
                    },
                )
                Spacer(Modifier.height(TfSpace.md))
                TfSection {
                    items(PrayerMark.PAST_DAY_CHOICES) { choice ->
                        TfChoiceRow(
                            title = tr("prayer.choice.${choice.id}"),
                            detail = tr("prayer.choice.${choice.id}.detail"),
                            selected = ui.markOf(choosing) == choice,
                            onClick = { vm.onEvent(PrayerDayEvent.SetMark(choosing, choice)) },
                        )
                    }
                }
            }
        }
    }
}

/** Previous / next day arrows around the selected day's name. */
@Composable
private fun PrayerDaySwitcher(ui: PrayerDayUiState, dayLabel: String, onEvent: (PrayerDayEvent) -> Unit) {
    val c = LocalTf.current
    val strings = LocalStrings.current
    val fullDate = parseDateKey(ui.date)?.let { (y, m, d) -> strings.formatHeaderDate(CalendarDate(y, m, d)) }.orEmpty()
    Row(
        Modifier.fillMaxWidth().padding(horizontal = TfSpace.sm, vertical = TfSpace.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TfIconButton(
            "chevronLeft",
            tr("prayer.day.previous_a11y"),
            { onEvent(PrayerDayEvent.PreviousDay) },
            enabled = ui.canGoBack,
        )
        Column(
            Modifier.weight(1f).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            TfText(dayLabel, T.headline, c.label, align = TextAlign.Center, maxLines = 1)
            if (dayLabel != fullDate) {
                TfText(fullDate, T.footnote, c.labelSecondary, align = TextAlign.Center, maxLines = 1)
            }
        }
        if (!ui.isToday) {
            TfBarAction(tr("prayer.day.today"), { onEvent(PrayerDayEvent.GoToToday) })
        }
        TfIconButton(
            "chevronRight",
            tr("prayer.day.next_a11y"),
            { onEvent(PrayerDayEvent.NextDay) },
            enabled = ui.canGoForward,
        )
    }
}

@Composable
private fun prayerDayLabel(ui: PrayerDayUiState): String {
    val strings = LocalStrings.current
    return when {
        ui.isToday -> tr("prayer.day.today")
        ui.isYesterday -> tr("prayer.day.yesterday")
        else -> parseDateKey(ui.date)?.let { (y, m, d) -> strings.formatHeaderDate(CalendarDate(y, m, d)) } ?: ui.date
    }
}

@Composable
private fun prayerDayTitle(ui: PrayerDayUiState): String = when (ui.status) {
    QazaDayStatus.TODAY, QazaDayStatus.FUTURE -> tr("prayer.progress", ui.recorded)
    QazaDayStatus.MISSED -> trCount("prayer.day.qaza_count", ui.missed)
    QazaDayStatus.MADE_UP -> tr("prayer.day.title.made_up")
    QazaDayStatus.COMPLETE -> tr("prayer.day.title.complete")
    QazaDayStatus.UNTRACKED -> tr("prayer.day.title.untracked")
}

@Composable
private fun prayerDayDetail(ui: PrayerDayUiState): String = when (ui.status) {
    QazaDayStatus.MISSED -> tr("prayer.day.detail.missed")
    QazaDayStatus.MADE_UP -> trCount("prayer.day.made_up_count", ui.madeUp)
    QazaDayStatus.COMPLETE -> tr("prayer.day.detail.complete")
    QazaDayStatus.UNTRACKED -> tr("prayer.day.detail.untracked")
    QazaDayStatus.TODAY, QazaDayStatus.FUTURE -> ""
}

@Composable
private fun prayerDayInsight(ui: PrayerDayUiState): String = when {
    ui.isToday && ui.recorded == PRAYER_TRACKER_ROWS.size -> tr("prayer.insight.complete")
    ui.isToday -> tr("prayer.insight.remaining", PRAYER_TRACKER_ROWS.size - ui.recorded)
    ui.missed > 0 -> tr("prayer.day.insight.missed")
    else -> tr("prayer.day.insight.history")
}

@Composable
private fun prayerMarkDetail(mark: PrayerMark, owed: Boolean): String = when {
    owed -> tr("prayer.day.owed")
    mark == PrayerMark.NONE -> tr("prayer.day.not_recorded")
    else -> tr("prayer.choice.${mark.id}.detail")
}

/** Leading glyph per mark. An owed prayer reads as qazo in colour and in words. */
@Composable
private fun prayerRowGlyph(mark: PrayerMark, owed: Boolean): Pair<String, Color> {
    val c = LocalTf.current
    return when {
        owed -> "x" to c.destructive
        mark == PrayerMark.QADA -> PRAYER_STATES.getValue("late").let { it.icon to it.color }
        else -> PRAYER_STATES.getValue(mark.id).let { it.icon to it.color }
    }
}

// ── Tafakkur Journal ────────────────────────────────────────────────────────
@Composable
fun TafakkurJournalScreen(viewModel: JournalViewModel, onBack: () -> Unit) {
    JournalScreen(viewModel = viewModel, onBack = onBack)
}

// ── Gratitude / Shukr ────────────────────────────────────────────────────────
// Moved to screens/Gratitude.kt — the feature now has its own module (home,
// composer, history/calendar, search, jar, journeys, insights, monthly, settings)
// backed by GratitudeStore and the /v1/gratitude API.

// ── Qurʼan & dhikr ───────────────────────────────────────────────────────────
// Moved to screens/QuranDhikr.kt — the feature now has its own three tabs
// (Qurʼan / Dhikr / Adhkar), a surah list, an ayah reader and audio playback.

// ── Reflect (legacy module route) ───────────────────────────────────────────
// It deliberately shares the same ViewModel/source of truth instead of maintaining a
// second editor that loses the user's writing.
@Composable
fun ReflectScreen(viewModel: JournalViewModel, onBack: () -> Unit, serif: Boolean) {
    JournalScreen(viewModel = viewModel, onBack = onBack, serifTitle = serif)
}
