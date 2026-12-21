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
import com.example.tafakkurai.prayer.PrayerMark
import com.example.tafakkurai.prayer.PrayerMarkStore
import com.example.tafakkurai.prayer.PrayerProgressViewModel
import com.example.tafakkurai.prayer.localizedPrayerCountdown
import com.example.tafakkurai.prayer.localizedPrayerName
import com.example.tafakkurai.prayer.rememberPrayerTimes
import com.example.tafakkurai.ui.*
import kotlinx.coroutines.launch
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
@Composable
fun PrayerTrackerScreen(onBack: () -> Unit) {
    val c = LocalTf.current
    val scope = rememberCoroutineScope()
    val trackPrayer = remember { getKoin().get<TrackPrayerUseCase>() }
    // Shared, persisted marks — same store the hero ring and Today card read/write.
    val markStore = remember { getKoin().get<PrayerMarkStore>() }
    val prayed = PRAYER_TRACKER_ROWS.count { markStore.stateOf(it.key) != PrayerMark.NONE }
    val jamaat = PRAYER_TRACKER_ROWS.count { markStore.stateOf(it.key) == PrayerMark.JAMAAT }
    val onTime = PRAYER_TRACKER_ROWS.count { markStore.stateOf(it.key) == PrayerMark.ONTIME }
    // Times + countdown come from the device location (fallback list until a fix lands).
    val times = rememberPrayerTimes()
    val prayerVm: PrayerProgressViewModel = viewModel { PrayerProgressViewModel(getKoin().get()) }
    val hasSchedule = prayerVm.state.nextKey.isNotBlank()
    val nextPrayer = if (hasSchedule) localizedPrayerName(prayerVm.state.nextKey) else tr("prayer.time.unavailable")
    val countdown = if (hasSchedule) localizedPrayerCountdown(prayerVm.state.minutesToNext) else tr("prayer.location.required_short")
    Column(Modifier.fillMaxSize()) {
        BackBar(tr("prayer.title"), onBack)
        ScrollBody {
            // The day's standing, stated once: how many prayers are recorded, when the next one
            // falls, and the Arabic word above them. No hero panel, no ring — the five rows below
            // are the screen, and this is their summary.
            Column(
                Modifier.fillMaxWidth().padding(horizontal = TfLayout.screenMargin),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(TfSpace.xs),
            ) {
                TfArabicOrnament("الصلاة", sizeSp = 34f, color = c.labelTertiary, align = TextAlign.Center)
                TfText(tr("prayer.progress", prayed), T.title2, c.label, align = TextAlign.Center)
                TfText(
                    tr("prayer.next", nextPrayer, countdown),
                    T.subheadline,
                    c.labelSecondary,
                    align = TextAlign.Center,
                )
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = HPAD.dp),
                horizontalArrangement = Arrangement.spacedBy(TfSpace.sm),
            ) {
                StatTile("$prayed", tr("prayer.stat.recorded"))
                StatTile("$jamaat", tr("prayer.stat.jamaat"))
                StatTile("$onTime", tr("prayer.stat.ontime"))
            }
            // The five prayers as one grouped list. Each row records its own prayer; the trailing
            // control says in words what tapping it will mark, and the state's colour is a second
            // reading of the same word, never the only one.
            TfSection(
                header = tr("prayer.today.overline"),
                footer = tr("prayer.privacy"),
                separatorInset = TfLayout.separatorInsetWithIcon,
            ) {
                items(PRAYER_TRACKER_ROWS) { p ->
                    val mark = markStore.stateOf(p.key)
                    val meta = PRAYER_STATES.getValue(mark.id)
                    val stateLabel =
                        if (mark == PrayerMark.NONE) tr("prayer.action.log")
                        else tr("prayer.state.${mark.id}")
                    TfCustomRow(minHeight = TfLayout.rowHeightSubtitle) {
                        TfRowIcon(meta.icon, meta.color)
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
                                times[p.key] ?: tr("prayer.time.unavailable"),
                                T.footnote,
                                c.labelSecondary,
                            )
                        }
                        TfPlainButton(
                            label = stateLabel,
                            onClick = {
                                markStore.cycle(p.key)
                                scope.launch { runCatching { trackPrayer(p.key) } }
                            },
                            emphasized = mark != PrayerMark.NONE,
                            size = TfButtonSize.Small,
                        )
                    }
                }
            }
            ProactiveCard(
                if (prayed == PRAYER_TRACKER_ROWS.size) tr("prayer.insight.complete")
                else tr("prayer.insight.remaining", PRAYER_TRACKER_ROWS.size - prayed),
                modifier = Modifier.padding(horizontal = HPAD.dp),
            )
        }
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
