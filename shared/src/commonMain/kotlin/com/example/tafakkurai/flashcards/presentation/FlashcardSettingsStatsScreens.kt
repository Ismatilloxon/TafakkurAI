package com.example.tafakkurai.flashcards.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.tafakkurai.flashcards.Rating
import com.example.tafakkurai.flashcards.ReviewDirection
import com.example.tafakkurai.flashcards.ReviewFilter
import com.example.tafakkurai.flashcards.domain.CardFontScale
import com.example.tafakkurai.flashcards.domain.DeckStudySettings
import com.example.tafakkurai.flashcards.domain.FlashcardStudyStats
import com.example.tafakkurai.flashcards.epochMillis
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.ui.BackBar
import com.example.tafakkurai.ui.Fonts
import com.example.tafakkurai.ui.LocalTf
import com.example.tafakkurai.ui.TfIcon
import com.example.tafakkurai.ui.TfText
import com.example.tafakkurai.ui.soft
import com.example.tafakkurai.ui.components.TfConfirmationDialog
import com.example.tafakkurai.ui.components.TfIconButton
import com.example.tafakkurai.ui.components.TfLoadingState
import com.example.tafakkurai.ui.components.TfSettingsChoiceRow
import com.example.tafakkurai.ui.components.TfSettingsLinkRow
import com.example.tafakkurai.ui.components.TfSettingsToggleRow
import org.koin.mp.KoinPlatform.getKoin
import com.example.tafakkurai.ui.T
import com.example.tafakkurai.ui.TfLayout
import com.example.tafakkurai.ui.TfShapes
import com.example.tafakkurai.ui.TfSpace

// ── Deck settings ────────────────────────────────────────────────────────────

@Composable
fun DeckSettingsScreen(deckId: String, sessionKey: Int, onBack: () -> Unit) {
    val vm: DeckSettingsViewModel = viewModel(key = "fc-settings:$sessionKey:$deckId") {
        DeckSettingsViewModel(deckId, getKoin().get(), getKoin().get(), getKoin().getOrNull())
    }
    val s = vm.state
    val set = s.settings
    val c = LocalTf.current
    var confirmReset by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        BackBar(tr("flashcards.settings.title"), onBack)
        if (s.loading) {
            TfLoadingState(tr("flashcards.loading"))
            return@Column
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (s.deckName.isNotBlank()) TfText(s.deckName, color = c.fg3, size = 13f, maxLines = 1)

            SettingsGroup(tr("flashcards.settings.session")) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) {
                        TfText(tr("flashcards.settings.session_size"), color = c.fg, size = 15f, weight = FontWeight.Medium)
                        TfText(tr("flashcards.settings.session_size_detail"), color = c.fg3, size = 11f)
                    }
                    val step = DeckStudySettings.SESSION_SIZE_STEP
                    TfIconButton("chevronDown", tr("flashcards.settings.fewer"), { vm.onEvent(DeckSettingsEvent.SessionSize(set.cardsPerSession - step)) })
                    TfText(
                        "${set.cardsPerSession}", color = c.fg, size = 17f, weight = FontWeight.Bold, family = Fonts.mono,
                        align = TextAlign.Center, modifier = Modifier.width(44.dp),
                    )
                    TfIconButton("chevronUp", tr("flashcards.settings.more"), { vm.onEvent(DeckSettingsEvent.SessionSize(set.cardsPerSession + step)) })
                }
                TfSettingsToggleRow(
                    tr("flashcards.settings.shuffle"), tr("flashcards.settings.shuffle_detail"),
                    set.shuffle, { vm.onEvent(DeckSettingsEvent.Shuffle(it)) },
                )
            }

            SettingsGroup(tr("flashcards.settings.mode")) {
                ReviewFilter.entries.forEach { mode ->
                    val key = mode.name.lowercase()
                    TfSettingsChoiceRow(
                        tr("flashcards.mode.$key"), tr("flashcards.mode.${key}_detail"),
                        set.mode == mode, { vm.onEvent(DeckSettingsEvent.Mode(mode)) },
                    )
                }
            }

            SettingsGroup(tr("flashcards.settings.direction")) {
                ReviewDirection.entries.forEach { direction ->
                    val key = direction.name.lowercase()
                    TfSettingsChoiceRow(
                        tr("flashcards.direction.$key"), tr("flashcards.direction.${key}_detail"),
                        set.direction == direction, { vm.onEvent(DeckSettingsEvent.Direction(direction)) },
                    )
                }
            }

            SettingsGroup(tr("flashcards.settings.display")) {
                TfText(tr("flashcards.settings.font_size"), color = c.fg, size = 15f, weight = FontWeight.Medium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CardFontScale.entries.forEach { scale ->
                        FcChip(tr("flashcards.font.${scale.name.lowercase()}"), set.fontScale == scale, { vm.onEvent(DeckSettingsEvent.FontScale(scale)) })
                    }
                }
                TfText(tr("flashcards.settings.auto_flip"), color = c.fg, size = 15f, weight = FontWeight.Medium, modifier = Modifier.padding(top = 4.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DeckStudySettings.AUTO_FLIP_CHOICES.forEach { seconds ->
                        val label = if (seconds == 0) tr("flashcards.settings.auto_flip_off") else tr("flashcards.settings.seconds", seconds)
                        FcChip(label, set.autoFlipSeconds == seconds, { vm.onEvent(DeckSettingsEvent.AutoFlip(seconds)) })
                    }
                }
            }

            SettingsGroup(tr("flashcards.settings.danger")) {
                TfSettingsLinkRow(
                    icon = "repeat",
                    title = tr("flashcards.settings.reset"),
                    detail = tr("flashcards.settings.reset_detail"),
                    onClick = { confirmReset = true },
                    destructive = true,
                )
            }
        }
    }
    if (confirmReset) {
        TfConfirmationDialog(
            title = tr("flashcards.settings.reset_title"),
            message = tr("flashcards.settings.reset_message"),
            confirmLabel = tr("flashcards.settings.reset"),
            cancelLabel = tr("common.cancel"),
            onConfirm = { confirmReset = false; vm.onEvent(DeckSettingsEvent.ResetProgress) },
            onCancel = { confirmReset = false },
            destructive = true,
        )
    }
}

@Composable
private fun SettingsGroup(title: String, content: @Composable () -> Unit) {
    val c = LocalTf.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        TfText(title, color = c.fg3, size = 13f, weight = FontWeight.Medium, modifier = Modifier.padding(start = 4.dp))
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(c.card)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) { content() }
    }
}

// ── Statistics ───────────────────────────────────────────────────────────────

private val WEEKDAY_KEYS = listOf("mon", "tue", "wed", "thu", "fri", "sat", "sun")

@Composable
fun FlashcardStatsScreen(subjectId: String, sessionKey: Int, onBack: () -> Unit) {
    val vm: FlashcardStatsViewModel = viewModel(key = "fc-stats:$sessionKey:$subjectId") {
        FlashcardStatsViewModel(subjectId, getKoin().get())
    }
    LaunchedEffect(Unit) { vm.refresh() }
    val s = vm.state
    val c = LocalTf.current
    Column(Modifier.fillMaxSize()) {
        BackBar(tr("flashcards.stats.title"), onBack)
        when {
            s.loading -> TfLoadingState(tr("flashcards.loading"))
            s.errorKey != null -> Column(Modifier.padding(top = 24.dp)) {
                FcStateCard("zap", tr("flashcards.error.load_title"), tr(s.errorKey), tr("common.retry"), vm::refresh, tint = c.danger)
            }
            else -> Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                StreakCard(s.stats.streakDays)
                Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FcStatTile("${s.stats.reviewedToday}", tr("flashcards.tile.reviewed"))
                    FcStatTile(s.stats.accuracyPercent?.let { tr("flashcards.percent", it) } ?: "—", tr("flashcards.tile.accuracy"), c.green)
                    FcStatTile("${s.deckCount}", tr("flashcards.stats.decks"))
                }
                StatsCard(tr("flashcards.stats.week")) { DailyBars(s.stats.daily) }
                StatsCard(tr("flashcards.stats.memory"), trailing = gradeText(s.grades)) {
                    if (s.grades.total == 0) TfText(tr("flashcards.stats.no_cards"), color = c.fg3, size = 13f)
                    else GradeChart(s.grades, barHeight = 96)
                }
                StatsCard(tr("flashcards.stats.answers", com.example.tafakkurai.flashcards.domain.ACCURACY_WINDOW_DAYS)) {
                    AnswerBars(s.stats.answers)
                }
            }
        }
    }
}

@Composable
private fun StreakCard(days: Int) {
    val c = LocalTf.current
    // The streak on the ordinary surface. The tinted, outlined panel it replaced was the only
    // thing on the statistics screen drawn in amber, which made the smallest number the loudest.
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = TfLayout.screenMargin)
            .clip(TfShapes.group)
            .background(c.surface)
            .padding(TfSpace.lg)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TfSpace.md),
    ) {
        TfIcon("flame", size = 22, color = c.warning)
        Column(Modifier.weight(1f)) {
            TfText(tr("flashcards.streak_days", days), T.title3, c.label)
            TfText(
                tr(if (days > 0) "flashcards.stats.streak_detail" else "flashcards.stats.streak_start"),
                T.footnote,
                c.labelSecondary,
            )
        }
    }
}

@Composable
private fun StatsCard(title: String, trailing: String? = null, content: @Composable () -> Unit) {
    val c = LocalTf.current
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = TfLayout.screenMargin)
            .clip(TfShapes.group)
            .background(c.surface)
            .padding(TfSpace.lg),
        verticalArrangement = Arrangement.spacedBy(TfSpace.md),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TfText(title, T.sectionHeader, c.labelSecondary, Modifier.weight(1f))
            trailing?.let { TfText(it, T.numeric, c.label) }
        }
        content()
    }
}

@Composable
private fun DailyBars(daily: List<com.example.tafakkurai.flashcards.domain.DailyReviews>) {
    val c = LocalTf.current
    val today = FlashcardStudyStats.dayIndex(epochMillis(), deviceUtcOffsetMillis())
    val days = daily.sortedBy { it.dayOffset }
    val max = (days.maxOfOrNull { it.count } ?: 0).coerceAtLeast(1)
    Row(Modifier.fillMaxWidth().height(132.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
        days.forEach { day ->
            // Epoch day 0 was a Thursday; index 0 of WEEKDAY_KEYS is Monday.
            val weekday = WEEKDAY_KEYS[((today + day.dayOffset + 3).mod(7L)).toInt()]
            val label = if (day.dayOffset == 0) tr("flashcards.stats.today") else tr("weekday.short.$weekday")
            val isToday = day.dayOffset == 0
            val countText = tr("flashcards.cards_count_short", day.count)
            Column(
                Modifier.weight(1f).fillMaxHeight().semantics(mergeDescendants = true) {
                    contentDescription = "$label: $countText"
                },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.Bottom),
            ) {
                if (day.count > 0) TfText("${day.count}", color = c.fg2, size = 11f, family = Fonts.mono)
                Box(
                    Modifier.fillMaxWidth()
                        .height(((day.count.toFloat() / max) * 90f).coerceAtLeast(3f).dp)
                        .clip(RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp))
                        .background(if (isToday) c.gold else if (day.count > 0) c.accent else c.card3),
                )
                TfText(label, color = if (isToday) c.fg else c.fg3, size = 11f, family = Fonts.mono, maxLines = 1)
            }
        }
    }
}

@Composable
private fun AnswerBars(answers: com.example.tafakkurai.flashcards.domain.AnswerBreakdown) {
    val c = LocalTf.current
    if (answers.total == 0) {
        TfText(tr("flashcards.stats.no_answers"), color = c.fg3, size = 13f)
        return
    }
    val rows = listOf(Rating.AGAIN to answers.again, Rating.HARD to answers.hard, Rating.GOOD to answers.good, Rating.EASY to answers.easy)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEach { (rating, count) ->
            val share = count.toFloat() / answers.total
            val percent = kotlin.math.round(share * 100).toInt()
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.semantics(mergeDescendants = true) {},
            ) {
                TfText(ratingLabel(rating), color = c.fg2, size = 13f, modifier = Modifier.width(64.dp), maxLines = 1)
                Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(14.dp)).background(c.card3)) {
                    Box(Modifier.fillMaxWidth(share).fillMaxHeight().clip(RoundedCornerShape(14.dp)).background(ratingColor(rating)))
                }
                TfText("$count · ${tr("flashcards.percent", percent)}", color = c.fg3, size = 11f, family = Fonts.mono, align = TextAlign.End, modifier = Modifier.width(76.dp))
            }
        }
    }
}
