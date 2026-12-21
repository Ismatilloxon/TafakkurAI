package com.example.tafakkurai.quran.presentation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.tafakkurai.LocalOnlyMode
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.quran.AyahUiModel
import com.example.tafakkurai.quran.MushafEdition
import com.example.tafakkurai.quran.RevelationType
import com.example.tafakkurai.quran.showsBasmala
import com.example.tafakkurai.quran.surahOf
import com.example.tafakkurai.quran.BundledQuranSource
import com.example.tafakkurai.rememberUrlOpener
import com.example.tafakkurai.ui.*
import com.example.tafakkurai.ui.components.TfSecondaryButton
import com.example.tafakkurai.ui.TfSpace
import com.example.tafakkurai.ui.components.TfArabic
import com.example.tafakkurai.ui.components.TfArabicOrnament

@Composable
internal fun ReaderSurahHeader(surahNumber: Int, showTranslation: Boolean, mushaf: MushafEdition) {
    val c = LocalTf.current
    val surah = surahOf(surahNumber) ?: return
    val openUrl = rememberUrlOpener()
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TfArabicOrnament(surah.nameArabic, sizeSp = 34f, color = c.label, align = TextAlign.Center)
        TfText(
            tr(
                "quran.reader.surah_meta", surah.ayahCount,
                tr(if (surah.revelationType == RevelationType.MECCAN) "quran.surah.meccan" else "quran.surah.medinan"),
            ),
            color = c.fg2, size = 13f, align = TextAlign.Center,
        )
        if (LocalOnlyMode.enabled) {
            TfSecondaryButton(
                label = "${BundledQuranSource.NAME} · tanzil.net",
                onClick = { openUrl(BundledQuranSource.URL) },
                modifier = Modifier.testTag("quran_source_tanzil"),
            )
        }
        if (showsBasmala(surahNumber)) {
            TfArabic(
                text = mushaf.basmala,
                sizeSp = 26f,
                color = c.label,
                align = TextAlign.Center,
                lineHeightMultiplier = mushaf.lineHeight,
                modifier = Modifier.fillMaxWidth().padding(top = TfSpace.md),
            )
            if (showTranslation) {
                TfText(
                    tr("quran.reader.basmala_meaning"), color = c.fg2, size = 13f,
                    align = TextAlign.Center, modifier = Modifier.testTag("quran_basmala_meaning"),
                )
            }
        }
    }
}

/** One stable Arabic row; revealing the meaning only expands its text content. */
@Composable
internal fun ReaderAyahCard(
    row: AyahUiModel,
    showTranslation: Boolean,
    mushaf: MushafEdition,
    audioEnabled: Boolean,
    onPlayPause: () -> Unit,
    onTap: () -> Unit,
    onToggleRead: () -> Unit,
) {
    val c = LocalTf.current
    val ayah = row.ayah
    val ayahLabel = tr("quran.reader.ayah_a11y", ayah.number)
    val surface by animateColorAsState(
        if (row.isPlaying) c.accent.soft(0.06f) else Color.Transparent,
        tween(200), label = "reader-ayah-surface",
    )
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(surface)
            .border(0.5.dp, if (row.isPlaying) c.accent.soft(0.45f) else c.hair, shape)
            .then(pressScale(onTap, 0.99f))
            .testTag("quran_ayah_${ayah.number}")
            .semantics { contentDescription = ayahLabel; role = Role.Button }
            .padding(horizontal = 12.dp, vertical = 12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(30.dp).clip(CircleShape).background(c.accent.soft(0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                TfText(ayah.number.toString(), color = c.accent, size = 12f, family = Fonts.mono)
            }
            Spacer(Modifier.weight(1f))
            ReaderAyahAction(
                icon = if (row.isPlaying) "pause" else "play",
                label = tr(if (row.isPlaying) "quran.reader.pause_ayah_a11y" else "quran.reader.play_ayah_a11y", ayah.number),
                enabled = audioEnabled, active = row.isPlaying, onClick = onPlayPause,
                modifier = Modifier.testTag("quran_ayah_play_${ayah.number}"),
            )
            ReaderAyahAction(
                icon = if (row.isRead) "check" else "bookmark",
                label = tr(if (row.isRead) "quran.reader.mark_unread_a11y" else "quran.reader.mark_read_a11y", ayah.number),
                active = row.isRead, onClick = onToggleRead,
                modifier = Modifier.testTag("quran_ayah_read_${ayah.number}"),
            )
        }
        if (ayah.hasText) {
            TfArabic(
                text = ayah.arabicText!!,
                sizeSp = 29f,
                color = c.label,
                lineHeightMultiplier = mushaf.lineHeight,
                modifier = Modifier.fillMaxWidth().padding(top = TfSpace.lg, bottom = TfSpace.sm),
            )
            if (showTranslation) {
                TfText(
                    ayah.translation?.takeIf { it.isNotBlank() } ?: tr(
                        if (LocalOnlyMode.enabled) "quran.reader.local.translation_unavailable"
                        else "quran.reader.translation_unavailable",
                    ),
                    color = c.fg2, size = 13f, lineHeight = 1.6f,
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 4.dp)
                        .testTag("quran_ayah_meaning_${ayah.number}"),
                )
            }
        } else {
            TfText(
                tr("quran.reader.text_not_downloaded"), color = c.fg2, size = 13f,
                modifier = Modifier.padding(top = 16.dp),
            )
            TfText(tr("quran.reader.tap_to_listen"), color = c.fg3, size = 12f)
        }
    }
}

@Composable
private fun ReaderAyahAction(
    icon: String,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val c = LocalTf.current
    Box(
        modifier.size(44.dp).clip(CircleShape)
            .then(if (enabled) pressScale(onClick, 0.94f) else Modifier)
            .semantics {
                contentDescription = label
                role = Role.Button
                selected = active
                if (!enabled) disabled()
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(34.dp).clip(CircleShape)
                .background(if (active) c.accent.soft(0.16f) else c.fg.soft(0.08f)),
            contentAlignment = Alignment.Center,
        ) {
            TfIcon(icon, size = 16, color = if (!enabled) c.fg4 else if (active) c.accent else c.fg2)
        }
    }
}
