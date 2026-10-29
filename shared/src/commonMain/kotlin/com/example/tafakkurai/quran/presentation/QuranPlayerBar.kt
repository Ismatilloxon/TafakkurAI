package com.example.tafakkurai.quran.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.quran.AudioUiState
import com.example.tafakkurai.quran.PlaybackState
import com.example.tafakkurai.quran.PrefetchState
import com.example.tafakkurai.quran.Reciter
import com.example.tafakkurai.ui.Fonts
import com.example.tafakkurai.ui.LocalTf
import com.example.tafakkurai.ui.ProgressBar
import com.example.tafakkurai.ui.TfIcon
import com.example.tafakkurai.ui.TfText
import com.example.tafakkurai.ui.components.TfSecondaryButton
import com.example.tafakkurai.ui.pressScale

/** Floating reader controls. The reader owns the queue and all playback commands. */
@Composable
fun QuranPlayerBar(
    state: AudioUiState,
    downloads: PrefetchState,
    reciter: Reciter,
    reciterCount: Int,
    modifier: Modifier = Modifier,
    canPlay: Boolean = true,
    canPrevious: Boolean = false,
    canNext: Boolean = false,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Float) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val c = LocalTf.current
    val shape = RoundedCornerShape(22.dp)
    val settingsLabel = tr("quran.reader.settings_a11y")
    val loadingLabel = tr("common.loading")
    val playLabel = tr(
        when {
            state.playback == PlaybackState.ERROR -> "common.retry"
            state.isPlaying -> "quran.player.pause"
            else -> "quran.player.play"
        },
    )
    val trackLabel = state.track?.let {
        if (it.isBasmala) tr("quran.reader.track_bismillah", it.surahName)
        else tr("quran.reader.track_ayah", it.surahName, it.ayahNumber)
    }
    val playEnabled = state.isSupported && canPlay && !state.isLoading
    Column(
        modifier.fillMaxWidth()
            .testTag("quran_player")
            .clip(shape)
            .background(c.card)
            .border(0.75.dp, c.line, shape)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(
            Modifier.fillMaxWidth()
                .defaultMinSize(minHeight = 44.dp)
                .clip(RoundedCornerShape(12.dp))
                .then(pressScale(onOpenSettings, 0.99f))
                .testTag("quran_player_settings")
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    contentDescription = settingsLabel
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier.size(36.dp).clip(CircleShape)
                    .background(Brush.linearGradient(listOf(c.accent, c.purple))),
            )
            Column(Modifier.weight(1f)) {
                TfText(reciter.name, color = c.fg, size = 15f, weight = FontWeight.Medium, maxLines = 2)
                TfText(
                    tr("quran.player.reciter_options", reciterCount),
                    color = c.fg2, size = 10f, family = Fonts.mono, letterSpacing = 0.7f,
                )
            }
            TfIcon("chevronUp", size = 18, color = c.fg2)
        }

        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            QuranSkipButton(
                icon = "chevronLeft", label = tr("quran.player.previous"),
                enabled = state.isSupported && canPrevious, onClick = onPrevious,
                modifier = Modifier.testTag("quran_player_previous"),
            )
            Box(
                Modifier.size(58.dp).clip(CircleShape)
                    .background(if (playEnabled || state.isLoading) c.accent else c.fg4)
                    .then(if (playEnabled) pressScale(onPlayPause, 0.94f) else Modifier)
                    .testTag("quran_player_play_pause")
                    .semantics {
                        role = Role.Button
                        contentDescription = playLabel
                        if (state.isLoading) stateDescription = loadingLabel
                        else if (trackLabel != null) stateDescription = trackLabel
                        if (!playEnabled) disabled()
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (state.isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp), color = c.bg1, strokeWidth = 2.dp,
                    )
                } else {
                    TfIcon(if (state.isPlaying) "pause" else "play", size = 25, color = c.bg1)
                }
            }
            QuranSkipButton(
                icon = "chevronRight", label = tr("quran.player.next"),
                enabled = state.isSupported && canNext, onClick = onNext,
                modifier = Modifier.testTag("quran_player_next"),
            )
        }

        if (!state.isSupported || state.error != null) {
            Row(
                Modifier.fillMaxWidth().padding(top = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TfText(
                    tr(state.error ?: "quran.reader.audio_unavailable"),
                    color = c.fg2, size = 12f, modifier = Modifier.weight(1f),
                )
                if (state.isSupported && canPlay) {
                    TfSecondaryButton(tr("common.retry"), onClick = onPlayPause)
                }
            }
        } else if (state.durationMs > 0L) {
            QuranSeekBar(
                progress = state.progress, enabled = !state.isLoading, onSeek = onSeek,
            )
        }

        if (downloads.isDownloading) {
            val downloadLabel = tr("quran.reader.download_status", downloads.completed, downloads.total)
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp)
                    .semantics(mergeDescendants = true) { contentDescription = downloadLabel },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TfIcon("download", size = 12, color = c.fg2)
                ProgressBar(downloads.fraction, c.accent, height = 2, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun QuranSkipButton(
    icon: String,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalTf.current
    Box(
        modifier.size(44.dp).clip(CircleShape)
            .then(if (enabled) pressScale(onClick, 0.94f) else Modifier)
            .semantics {
                role = Role.Button
                contentDescription = label
                if (!enabled) disabled()
            },
        contentAlignment = Alignment.Center,
    ) { TfIcon(icon, size = 23, color = if (enabled) c.fg2 else c.fg4) }
}

/** A slim visual track with a full touch target and an adjustable VoiceOver action. */
@Composable
private fun QuranSeekBar(progress: Float, enabled: Boolean, onSeek: (Float) -> Unit) {
    val c = LocalTf.current
    val label = tr("quran.player.seek_a11y")
    var width by remember { mutableFloatStateOf(1f) }
    var dragging by remember { mutableStateOf(false) }
    var pendingProgress by remember { mutableFloatStateOf(0f) }
    val latestSeek by rememberUpdatedState(onSeek)
    val shownProgress = if (dragging) pendingProgress else progress.coerceIn(0f, 1f)
    val interaction = if (enabled) {
        Modifier.pointerInput(Unit) {
            detectTapGestures { latestSeek((it.x / width).coerceIn(0f, 1f)) }
        }.pointerInput(Unit) {
            detectHorizontalDragGestures(
                onDragStart = { dragging = true; pendingProgress = (it.x / width).coerceIn(0f, 1f) },
                onDragEnd = { latestSeek(pendingProgress); dragging = false },
                onDragCancel = { dragging = false },
            ) { change, _ ->
                change.consume()
                pendingProgress = (change.position.x / width).coerceIn(0f, 1f)
            }
        }
    } else Modifier
    Box(
        Modifier.fillMaxWidth().height(44.dp)
            .onSizeChanged { width = it.width.toFloat().coerceAtLeast(1f) }
            .then(interaction)
            .testTag("quran_player_seek")
            .semantics(mergeDescendants = true) {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(shownProgress, 0f..1f)
                if (enabled) {
                    setProgress { value -> latestSeek(value.coerceIn(0f, 1f)); true }
                } else disabled()
            },
        contentAlignment = Alignment.Center,
    ) {
        ProgressBar(shownProgress, c.accent, height = 2, modifier = Modifier.fillMaxWidth())
    }
}
