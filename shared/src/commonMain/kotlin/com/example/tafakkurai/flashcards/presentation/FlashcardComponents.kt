package com.example.tafakkurai.flashcards.presentation

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.tafakkurai.flashcards.Rating
import com.example.tafakkurai.flashcards.domain.CardStatus
import com.example.tafakkurai.flashcards.domain.GradeDistribution
import com.example.tafakkurai.flashcards.domain.MemoryGrade
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.ui.Fonts
import com.example.tafakkurai.ui.LocalTf
import com.example.tafakkurai.ui.TfColors
import com.example.tafakkurai.ui.TfIcon
import com.example.tafakkurai.ui.TfText
import com.example.tafakkurai.ui.pressScale
import com.example.tafakkurai.ui.soft
import com.example.tafakkurai.ui.components.TfBackButton

// ── Colour roles ─────────────────────────────────────────────────────────────

/** Grade colours run red → green so the chart reads as weak → strong at a glance. */
fun gradeColor(grade: MemoryGrade): Color = when (grade) {
    MemoryGrade.NEW -> Color(0xFF8B7AE9)
    MemoryGrade.F -> Color(0xFFD56855)
    MemoryGrade.E -> Color(0xFFD97B49)
    MemoryGrade.D -> Color(0xFFD8AB51)
    MemoryGrade.C -> Color(0xFFE2C460)
    MemoryGrade.B -> Color(0xFF6A9AD1)
    MemoryGrade.A -> Color(0xFF76B667)
}

fun ratingColor(rating: Rating): Color = when (rating) {
    Rating.AGAIN -> Color(0xFFD56855)
    Rating.HARD -> Color(0xFFD8AB51)
    Rating.GOOD -> Color(0xFF66A4BF)
    Rating.EASY -> Color(0xFF76B667)
}

fun statusColor(status: CardStatus, c: TfColors): Color = when (status) {
    CardStatus.NEW -> c.accent
    CardStatus.DUE -> c.gold
    CardStatus.LEARNING -> Color(0xFF66A4BF)
    CardStatus.STRONG -> c.green
    CardStatus.REVIEW -> c.fg3
}

/** Seven swatches taken from the active palette, so decks follow the chosen theme. */
fun deckColor(index: Int, c: TfColors): Color =
    listOf(c.accent, c.purple, c.gold, c.green, c.rose, c.warn, c.cyan).getOrElse(index) { c.accent }

@Composable
fun gradeLabel(grade: MemoryGrade): String =
    if (grade == MemoryGrade.NEW) tr("flashcards.grade.new") else grade.name

@Composable
fun statusLabel(status: CardStatus): String = tr("flashcards.status.${status.name.lowercase()}")

@Composable
fun ratingLabel(rating: Rating): String = tr("flashcards.grade.${rating.name.lowercase()}")

/** Turns the scheduler's compact "4d" into localized "4 d". */
@Composable
fun localizedInterval(raw: String): String {
    val unit = listOf("mo", "m", "h", "d", "y").firstOrNull(raw::endsWith) ?: return raw
    val value = raw.removeSuffix(unit).toLongOrNull() ?: return raw
    return tr("hifz.interval.$unit", value)
}

// ── Grade visuals ────────────────────────────────────────────────────────────

/** Stacked bar of a deck's grades with 2 dp gaps between segments. */
@Composable
fun GradeSegmentBar(distribution: GradeDistribution, modifier: Modifier = Modifier, height: Int = 6) {
    val c = LocalTf.current
    val parts = MemoryGrade.entries.map { it to distribution.count(it) }.filter { it.second > 0 }
    Row(
        modifier.fillMaxWidth().height(height.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (parts.isEmpty()) {
            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(height.dp)).background(c.card3))
        } else parts.forEach { (grade, count) ->
            Box(Modifier.weight(count.toFloat()).fillMaxHeight().clip(RoundedCornerShape(height.dp)).background(gradeColor(grade)))
        }
    }
}

@Composable
fun GradeLegend(distribution: GradeDistribution, modifier: Modifier = Modifier) {
    val c = LocalTf.current
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        MemoryGrade.entries.filter { distribution.count(it) > 0 }.forEach { grade ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(gradeColor(grade)))
                TfText("${gradeLabel(grade)} ${distribution.count(grade)}", color = c.fg3, size = 11.5f, family = Fonts.mono)
            }
        }
    }
}

/** Vertical bars, one per grade; an empty grade is an outline so the scale stays visible. */
@Composable
fun GradeChart(distribution: GradeDistribution, modifier: Modifier = Modifier, barHeight: Int = 110) {
    val c = LocalTf.current
    val max = MemoryGrade.entries.maxOf { distribution.count(it) }.coerceAtLeast(1)
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
        MemoryGrade.entries.forEach { grade ->
            val count = distribution.count(grade)
            val label = gradeLabel(grade)
            Column(
                Modifier.weight(1f).semantics(mergeDescendants = true) {
                    contentDescription = "$label: $count"
                },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                TfText("$count", color = if (count > 0) c.fg else c.fg4, size = 12f, family = Fonts.mono)
                Box(Modifier.height(barHeight.dp).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                    if (count == 0) {
                        Box(Modifier.fillMaxWidth().height(10.dp).border(1.dp, c.line, RoundedCornerShape(5.dp)))
                    } else {
                        val fraction = (count.toFloat() / max).coerceAtLeast(0.08f)
                        Box(
                            Modifier.fillMaxWidth().fillMaxHeight(fraction)
                                .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 2.dp, bottomEnd = 2.dp))
                                .background(gradeColor(grade)),
                        )
                    }
                }
                TfText(label, color = c.fg2, size = 11.5f, family = Fonts.mono, maxLines = 1)
            }
        }
    }
}

// ── Small pieces ─────────────────────────────────────────────────────────────

@Composable
fun ToStudyPill(count: Int, modifier: Modifier = Modifier) {
    val c = LocalTf.current
    Box(
        modifier.clip(RoundedCornerShape(999.dp)).background(c.gold.soft(0.14f)).padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        TfText(tr("flashcards.to_study", count).uppercase(), color = c.gold, size = 10.5f, weight = FontWeight.SemiBold, family = Fonts.mono, letterSpacing = 0.8f)
    }
}

@Composable
fun StatusDot(status: CardStatus, modifier: Modifier = Modifier) {
    Box(modifier.size(8.dp).clip(CircleShape).background(statusColor(status, LocalTf.current)))
}

/** Filter chip with a 44 pt touch target. */
@Composable
fun FcChip(label: String, selected: Boolean, onClick: () -> Unit, count: Int? = null, dot: Color? = null) {
    val c = LocalTf.current
    Row(
        Modifier.defaultMinSize(minHeight = 44.dp).then(pressScale(onClick, 0.95f))
            .semantics { role = Role.Tab; this.selected = selected },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.clip(RoundedCornerShape(999.dp))
                .background(if (selected) c.accent.soft(0.18f) else c.card2)
                .border(1.dp, if (selected) c.accent.soft(0.55f) else c.sep, RoundedCornerShape(999.dp))
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            dot?.let { Box(Modifier.size(7.dp).clip(CircleShape).background(it)) }
            TfText(label, color = if (selected) c.fg else c.fg2, size = 14f, weight = FontWeight.Medium, maxLines = 1)
            count?.let { TfText("$it", color = c.fg3, size = 12f, family = Fonts.mono) }
        }
    }
}

/** Small metric tile: big mono value above a mono caption. */
@Composable
fun RowScope.FcStatTile(value: String, label: String, accent: Color? = null) {
    val c = LocalTf.current
    Column(
        Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(c.card).border(1.dp, c.hair, RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 12.dp)
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        TfText(value, color = accent ?: c.fg, size = 20f, weight = FontWeight.Bold, family = Fonts.mono, maxLines = 1)
        TfText(label.uppercase(), color = c.fg3, size = 10f, weight = FontWeight.Medium, family = Fonts.mono, letterSpacing = 1.2f, maxLines = 1)
    }
}

/** Gold call to action used for "Study". */
@Composable
fun StudyButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val c = LocalTf.current
    Row(
        modifier.fillMaxWidth().defaultMinSize(minHeight = 52.dp).clip(RoundedCornerShape(14.dp))
            .background(if (enabled) c.gold else c.fg4)
            .then(if (enabled) pressScale(onClick, 0.97f) else Modifier)
            .semantics { role = Role.Button; contentDescription = label }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TfIcon("play", size = 16, color = Color(0xFF1A1610), modifier = Modifier.padding(end = 8.dp))
        TfText(label, color = Color(0xFF1A1610), size = 16f, weight = FontWeight.SemiBold)
    }
}

@Composable
fun RatingButton(rating: Rating, interval: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val color = ratingColor(rating)
    val label = ratingLabel(rating)
    val shown = localizedInterval(interval)
    Column(
        modifier.defaultMinSize(minHeight = 58.dp).clip(RoundedCornerShape(14.dp)).background(color.soft(0.10f))
            .border(1.dp, color.soft(0.35f), RoundedCornerShape(14.dp))
            .then(pressScale(onClick, 0.95f))
            .semantics { role = Role.Button; contentDescription = "$label, $shown" }
            .padding(vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        TfText(label, color = color, size = 14.5f, weight = FontWeight.SemiBold, maxLines = 1)
        TfText(shown, color = color.soft(0.85f), size = 11f, family = Fonts.mono, maxLines = 1, modifier = Modifier.padding(top = 2.dp))
    }
}

/** One segment per card while short; a continuous bar for long sessions. */
@Composable
fun SegmentedProgress(outcomes: List<Rating>, position: Int, total: Int, modifier: Modifier = Modifier) {
    val c = LocalTf.current
    val description = tr("flashcards.review.progress", (position + 1).coerceAtMost(total), total)
    Row(
        modifier.fillMaxWidth().height(4.dp).semantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        if (total in 1..SEGMENT_LIMIT) {
            repeat(total) { i ->
                val fill = outcomes.getOrNull(i)?.let(::ratingColor) ?: if (i == position) c.fg2 else c.card3
                Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(fill))
            }
        } else {
            val done = if (total == 0) 0f else position.toFloat() / total
            Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(c.card3)) {
                Box(Modifier.fillMaxWidth(done).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(c.accent))
            }
        }
    }
}

private const val SEGMENT_LIMIT = 30

/** 3D card flip. With Reduce Motion it swaps faces with a short cross-fade instead. */
@Composable
fun FlipCard(
    revealed: Boolean,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier,
    front: @Composable BoxScope.() -> Unit,
    back: @Composable BoxScope.() -> Unit,
) {
    val c = LocalTf.current
    val shape = RoundedCornerShape(28.dp)
    val face = Modifier.fillMaxSize().clip(shape).background(c.card).border(1.dp, c.line, shape).padding(24.dp)
    if (reducedMotion) {
        Crossfade(targetState = revealed, animationSpec = tween(150), modifier = modifier, label = "card-face") { showBack ->
            Box(face, contentAlignment = Alignment.Center) { if (showBack) back() else front() }
        }
        return
    }
    val rotation by animateFloatAsState(
        targetValue = if (revealed) 180f else 0f,
        animationSpec = if (revealed) spring(dampingRatio = 0.82f, stiffness = 300f) else snap(),
        label = "card-flip",
    )
    Box(
        modifier.graphicsLayer {
            rotationY = rotation
            cameraDistance = 14f * density
        },
    ) {
        if (rotation <= 90f) {
            Box(face, contentAlignment = Alignment.Center) { front() }
        } else {
            Box(face.graphicsLayer { rotationY = 180f }, contentAlignment = Alignment.Center) { back() }
        }
    }
}

// ── Wizard chrome ────────────────────────────────────────────────────────────

/** Back · title · Cancel, with a step bar underneath. */
@Composable
fun WizardHeader(title: String, step: Int, steps: Int, onBack: () -> Unit, onCancel: () -> Unit) {
    val c = LocalTf.current
    Column(Modifier.fillMaxWidth().background(c.glass).padding(bottom = 10.dp)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TfBackButton(onBack)
            TfText(title, color = c.fg, size = 16f, weight = FontWeight.SemiBold, align = TextAlign.Center, maxLines = 1, modifier = Modifier.weight(1f))
            val cancel = tr("common.cancel")
            Box(
                Modifier.defaultMinSize(minWidth = 64.dp, minHeight = 44.dp).then(pressScale(onCancel, 0.95f))
                    .semantics { role = Role.Button; contentDescription = cancel },
                contentAlignment = Alignment.CenterEnd,
            ) { TfText(cancel, color = c.fg2, size = 16f) }
        }
        val progress = tr("flashcards.import.step", step, steps)
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp)
                .semantics { contentDescription = progress },
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            repeat(steps) { i ->
                Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(if (i < step) c.accent else c.card3))
            }
        }
    }
}

/** Mono step caption plus large title used at the top of each wizard step. */
@Composable
fun WizardTitle(step: Int, steps: Int, title: String, detail: String? = null) {
    val c = LocalTf.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        TfText(tr("flashcards.import.step", step, steps).uppercase(), color = c.accent, size = 12f, weight = FontWeight.Medium, family = Fonts.mono, letterSpacing = 1.6f)
        TfText(title, color = c.fg, size = 26f, weight = FontWeight.Bold, letterSpacing = -0.4f)
        detail?.let { TfText(it, color = c.fg2, size = 15f, lineHeight = 1.45f) }
    }
}

/** Row action inside sheets and lists: icon tile, title, optional detail and badge. */
@Composable
fun FcActionRow(
    icon: String,
    title: String,
    onClick: () -> Unit,
    detail: String? = null,
    tint: Color? = null,
    badge: String? = null,
    destructive: Boolean = false,
) {
    val c = LocalTf.current
    val color = when {
        destructive -> c.danger
        tint != null -> tint
        else -> c.accent
    }
    Row(
        Modifier.fillMaxWidth().defaultMinSize(minHeight = 56.dp).clip(RoundedCornerShape(14.dp))
            .then(pressScale(onClick, 0.985f))
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = listOfNotNull(title, detail).joinToString(". ")
            }
            .padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(color.soft(0.14f)), contentAlignment = Alignment.Center) {
            TfIcon(icon, size = 19, color = color)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            TfText(title, color = if (destructive) c.danger else c.fg, size = 16f, weight = FontWeight.Medium)
            detail?.let { TfText(it, color = c.fg3, size = 13f, lineHeight = 1.35f) }
        }
        badge?.let {
            Box(Modifier.clip(RoundedCornerShape(6.dp)).background(c.accent.soft(0.16f)).padding(horizontal = 7.dp, vertical = 3.dp)) {
                TfText(it, color = c.accent, size = 10.5f, weight = FontWeight.SemiBold, family = Fonts.mono, letterSpacing = 0.8f)
            }
        }
        if (!destructive) TfIcon("chevronRight", size = 16, color = c.fg3)
    }
}

/** Centered empty or error message with one next action, per the design's States board. */
@Composable
fun FcStateCard(
    icon: String,
    title: String,
    detail: String,
    action: String?,
    onAction: () -> Unit,
    tint: Color? = null,
    primary: Boolean = true,
) {
    val c = LocalTf.current
    val color = tint ?: c.accent
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(24.dp)).background(c.bg1)
            .border(1.dp, c.hair, RoundedCornerShape(24.dp)).padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(64.dp).clip(RoundedCornerShape(20.dp)).background(color.soft(0.14f)), contentAlignment = Alignment.Center) {
            TfIcon(icon, size = 28, color = color)
        }
        Spacer(Modifier.height(4.dp))
        TfText(title, color = c.fg, size = 18f, weight = FontWeight.SemiBold, align = TextAlign.Center)
        TfText(detail, color = c.fg2, size = 14f, lineHeight = 1.45f, align = TextAlign.Center)
        if (action != null) {
            Spacer(Modifier.height(6.dp))
            if (primary) com.example.tafakkurai.ui.components.TfPrimaryButton(action, onAction)
            else com.example.tafakkurai.ui.components.TfSecondaryButton(action, onAction)
        }
    }
}

@Composable
fun FcSectionLabel(text: String, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    val c = LocalTf.current
    Row(modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        TfText(text.uppercase(), color = c.fg3, size = 12f, weight = FontWeight.Medium, family = Fonts.mono, letterSpacing = 1.6f, modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
}

@Composable
fun Hairline(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(LocalTf.current.sep))
}

@Composable
fun HSpace(width: Int) = Spacer(Modifier.width(width.dp))
