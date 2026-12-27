package com.example.tafakkurai.prayer.qaza

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.tafakkurai.i18n.LocalStrings
import com.example.tafakkurai.i18n.Strings
import com.example.tafakkurai.i18n.formatHeaderDate
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.i18n.trCount
import com.example.tafakkurai.prayer.CalendarDate
import com.example.tafakkurai.screens.HPAD
import com.example.tafakkurai.screens.InsetCard
import com.example.tafakkurai.screens.ScrollBody
import com.example.tafakkurai.screens.StatTile
import com.example.tafakkurai.spiritual.parseDateKey
import com.example.tafakkurai.ui.BackBar
import com.example.tafakkurai.ui.LocalTf
import com.example.tafakkurai.ui.T
import com.example.tafakkurai.ui.TfColors
import com.example.tafakkurai.ui.TfLayout
import com.example.tafakkurai.ui.TfSpace
import com.example.tafakkurai.ui.TfText
import com.example.tafakkurai.ui.soft
import com.example.tafakkurai.ui.tfPressable
import com.example.tafakkurai.ui.components.TfEmptyState
import com.example.tafakkurai.ui.components.TfIconButton
import com.example.tafakkurai.ui.components.TfMonthGrid
import com.example.tafakkurai.ui.components.TfNavigationRow
import com.example.tafakkurai.ui.components.TfSection
import org.koin.mp.KoinPlatform.getKoin

/**
 * Qazo calendar: which days of a month still owe prayers. A red day has unrecorded prayers, an
 * amber one had its qazo made up, a green one was complete. Tapping a tracked day opens that
 * day in the tracker, where each prayer can be corrected or marked as made up.
 */
@Composable
fun QazaCalendarScreen(onBack: () -> Unit, onOpenDay: (String) -> Unit) {
    val c = LocalTf.current
    val vm: QazaCalendarViewModel = viewModel(key = "prayer-qaza") { QazaCalendarViewModel(getKoin().get()) }
    val ui by vm.state.collectAsState()
    val strings = LocalStrings.current
    val month = ui.month
    val monthTitle = tr("prayer.qaza.month", strings["calendar.month.${month.month}"], month.year)

    Column(Modifier.fillMaxSize()) {
        BackBar(tr("prayer.qaza.title"), onBack)
        ScrollBody {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = TfSpace.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TfIconButton(
                    "chevronLeft",
                    tr("prayer.qaza.previous_month_a11y"),
                    { vm.onEvent(QazaCalendarEvent.PreviousMonth) },
                    enabled = ui.canGoBack,
                )
                TfText(
                    monthTitle,
                    T.title3,
                    c.label,
                    align = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                TfIconButton(
                    "chevronRight",
                    tr("prayer.qaza.next_month_a11y"),
                    { vm.onEvent(QazaCalendarEvent.NextMonth) },
                    enabled = ui.canGoForward,
                )
            }

            if (!ui.tracking) {
                TfEmptyState(
                    title = tr("prayer.qaza.empty.title"),
                    detail = tr("prayer.qaza.empty.detail"),
                    icon = "calendar",
                    actionLabel = tr("prayer.qaza.empty.action"),
                    onAction = onBack,
                    modifier = Modifier.padding(horizontal = HPAD.dp),
                )
                return@ScrollBody
            }

            Row(
                Modifier.fillMaxWidth().padding(horizontal = HPAD.dp),
                horizontalArrangement = Arrangement.spacedBy(TfSpace.sm),
            ) {
                StatTile("${month.missedTotal}", tr("prayer.qaza.stat.missed"), if (month.missedTotal > 0) c.destructive else null)
                StatTile("${month.qazaDays.size}", tr("prayer.qaza.stat.days"))
                StatTile("${month.madeUpTotal}", tr("prayer.qaza.stat.made_up"))
            }

            InsetCard(pad = 12) {
                TfMonthGrid(
                    weekdayLabels = (0..6).map { strings["calendar.weekday.short.$it"] },
                    leadingBlanks = month.leadingBlanks,
                    dayCount = month.days.size,
                ) { dayOfMonth, cellModifier ->
                    val day = month.days[dayOfMonth - 1]
                    QazaDayCell(day, strings, c, cellModifier) { onOpenDay(day.date) }
                }
                QazaLegend(Modifier.padding(top = TfSpace.md))
            }

            val qazaDays = month.qazaDays.sortedByDescending { it.date }
            if (qazaDays.isEmpty()) {
                TfText(
                    tr(if (month.hasTrackedDays) "prayer.qaza.none_this_month" else "prayer.qaza.untracked_month"),
                    T.subheadline,
                    c.labelSecondary,
                    align = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = HPAD.dp),
                )
            }
            TfSection(header = tr("prayer.qaza.list.header"), footer = tr("prayer.qaza.footer")) {
                items(qazaDays) { day ->
                    TfNavigationRow(
                        title = fullDate(strings, day.date),
                        detail = day.missed.joinToString(", ") { strings["prayer.name.$it"] },
                        value = strings.formatCount("prayer.qaza.count", day.missed.size),
                        onClick = { onOpenDay(day.date) },
                    )
                }
            }
        }
    }
}

@Composable
private fun QazaDayCell(
    day: QazaDay,
    strings: Strings,
    c: TfColors,
    modifier: Modifier,
    onOpen: () -> Unit,
) {
    val tint = statusTint(day.status, c)
    val opens = day.status != QazaDayStatus.FUTURE
    val shape = RoundedCornerShape(12.dp)
    val description = "${fullDate(strings, day.date)}, ${statusLabel(day, strings)}"
    Box(
        modifier
            .clip(shape)
            .background(tint?.soft(0.16f) ?: Color.Transparent)
            .then(if (day.status == QazaDayStatus.TODAY) Modifier.border(1.5.dp, c.accent, shape) else Modifier)
            .then(
                if (opens) Modifier.tfPressable(onOpen, contentDescription = description)
                else Modifier.semantics { contentDescription = description },
            ),
        contentAlignment = Alignment.Center,
    ) {
        // The cell already states its full date and status; the glyphs inside are decoration.
        Column(Modifier.clearAndSetSemantics { }, horizontalAlignment = Alignment.CenterHorizontally) {
            TfText(
                "${day.dayOfMonth}",
                T.subheadline,
                when (day.status) {
                    QazaDayStatus.FUTURE, QazaDayStatus.UNTRACKED -> c.labelTertiary
                    else -> c.label
                },
                align = TextAlign.Center,
                maxLines = 1,
            )
            when {
                day.status == QazaDayStatus.MISSED -> TfText(
                    "${day.missed.size}",
                    T.caption2,
                    c.destructive,
                    align = TextAlign.Center,
                    maxLines = 1,
                )
                tint != null -> Box(Modifier.padding(top = 3.dp).size(5.dp).clip(CircleShape).background(tint))
            }
        }
    }
}

@Composable
private fun QazaLegend(modifier: Modifier) {
    val c = LocalTf.current
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(TfSpace.md, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf(
            c.destructive to tr("prayer.qaza.legend.missed"),
            c.warning to tr("prayer.qaza.legend.made_up"),
            c.success to tr("prayer.qaza.legend.complete"),
        ).forEach { (color, label) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TfSpace.xs)) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(color))
                TfText(label, T.caption1, c.labelSecondary, maxLines = 1)
            }
        }
    }
}

private fun statusTint(status: QazaDayStatus, c: TfColors): Color? = when (status) {
    QazaDayStatus.MISSED -> c.destructive
    QazaDayStatus.MADE_UP -> c.warning
    QazaDayStatus.COMPLETE -> c.success
    else -> null
}

private fun statusLabel(day: QazaDay, strings: Strings): String = when (day.status) {
    QazaDayStatus.MISSED -> strings.formatCount("prayer.qaza.count", day.missed.size)
    QazaDayStatus.MADE_UP -> strings["prayer.qaza.legend.made_up"]
    QazaDayStatus.COMPLETE -> strings["prayer.qaza.legend.complete"]
    QazaDayStatus.TODAY -> strings["prayer.day.today"]
    QazaDayStatus.UNTRACKED -> strings["prayer.qaza.status.untracked"]
    QazaDayStatus.FUTURE -> strings["prayer.qaza.status.future"]
}

private fun fullDate(strings: Strings, date: String): String =
    parseDateKey(date)?.let { (y, m, d) -> strings.formatHeaderDate(CalendarDate(y, m, d)) } ?: date
