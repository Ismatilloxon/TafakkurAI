package com.example.tafakkurai.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.tafakkurai.i18n.LocalStrings
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.ui.components.rememberReducedMotion
import kotlinx.coroutines.delay
import org.koin.mp.KoinPlatform.getKoin
import uz.tafakkur.core.feedback.LoadingController
import uz.tafakkur.core.feedback.SnackbarController
import uz.tafakkur.core.feedback.SnackbarMessage
import uz.tafakkur.core.feedback.SnackbarType

/**
 * The always-mounted overlay above every screen: the global activity indicator and the
 * transient feedback banner.
 *
 * It owns timing and pixels only — the state lives in [LoadingController] and
 * [SnackbarController], so anything in the app can drive it without holding a reference.
 *
 * Drop it as the last child of a full-size [Box] wrapping the app content and it covers the
 * language picker, onboarding and the main shell alike.
 */
@Composable
fun GlobalFeedbackHost(onBlockingChange: (Boolean) -> Unit) {
    val loading = remember { getKoin().get<LoadingController>() }
    val snackbar = remember { getKoin().get<SnackbarController>() }

    Box(Modifier.fillMaxSize()) {
        GlobalLoadingOverlay(loading, onBlockingChange)
        GlobalFeedbackBanner(snackbar)
    }
}

// ── Loading ──────────────────────────────────────────────────────────────────

/** Debounce before showing — requests faster than this never flash the indicator. */
private const val LOADER_SHOW_DELAY_MS = 150L

/** Once shown, stay up at least this long so a quick finish doesn't blink. */
private const val LOADER_MIN_VISIBLE_MS = 350L

/**
 * The blocking indicator shown while a request the reader is waiting on is in flight.
 *
 * Deliberately plain: a dim, a small panel, the platform's spinner. It used to be a rounded card
 * with an outline and a Material circular indicator, which is the one place in the product where
 * a wait should look like nothing at all.
 */
@Composable
private fun GlobalLoadingOverlay(loading: LoadingController, onBlockingChange: (Boolean) -> Unit) {
    val c = LocalTf.current
    val active by loading.active.collectAsState()
    var show by remember { mutableStateOf(false) }
    val busyLabel = tr("a11y.busy")

    // Anti-flicker: wait out a short debounce before showing, and hold a minimum time before
    // hiding. Re-keying on [active] cancels a pending show/hide the moment the state flips, so
    // a burst of quick calls resolves to a single steady indicator (or none at all).
    LaunchedEffect(active) {
        if (active) {
            delay(LOADER_SHOW_DELAY_MS)
            if (loading.active.value) show = true
        } else {
            if (show) delay(LOADER_MIN_VISIBLE_MS)
            show = false
        }
    }

    AnimatedVisibility(
        visible = show,
        enter = fadeIn(TfMotion.enter(TfMotion.quick)),
        exit = fadeOut(TfMotion.exit()),
        modifier = Modifier.fillMaxSize(),
    ) {
        // Native overlay views sit above Compose until the loader finishes fading out.
        DisposableEffect(Unit) {
            onBlockingChange(true)
            onDispose { onBlockingChange(false) }
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(c.scrim)
                // Swallow taps while a request is running so nothing behind the dim reacts.
                .clickableNoFeedback {}
                .semantics { liveRegion = LiveRegionMode.Polite },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .clip(TfShapes.button)
                    .background(c.surfaceElevated)
                    .padding(TfSpace.xl)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                contentAlignment = Alignment.Center,
            ) {
                TfActivityIndicator(size = 26, color = c.labelSecondary)
            }
        }
    }
}

@Composable
private fun Modifier.clickableNoFeedback(onClick: () -> Unit): Modifier = this.then(
    clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null,
        onClick = onClick,
    ),
)

// ── Transient feedback ───────────────────────────────────────────────────────

/**
 * A short message about something that just happened.
 *
 * A compact capsule under the status bar, sized to its text, in the palette's elevated surface —
 * the shape the platform uses for its own transient notices. It replaces a full-width rectangle
 * with a coloured outline and a circular icon chip, which was a Material snackbar moved to the
 * top of the screen and read as one.
 *
 * Colour is carried by the glyph alone, never by the surface, so the banner stays legible in all
 * seven palettes; the glyph is paired with wording that states the outcome, so the meaning does
 * not depend on seeing the colour. It is announced to assistive technology as a polite live
 * region and plays the matching system haptic once per message.
 *
 * Only ever one at a time: a new message replaces the current one rather than stacking under it.
 */
@Composable
private fun GlobalFeedbackBanner(controller: SnackbarController) {
    val current by controller.current.collectAsState()
    val haptics = rememberHaptics()
    val reduced = rememberReducedMotion()

    // Keep the last message so the exit animation has something to draw after [current] has
    // already gone back to null.
    var shown by remember { mutableStateOf<SnackbarMessage?>(null) }

    LaunchedEffect(current?.id) {
        val message = current ?: return@LaunchedEffect
        shown = message
        haptics.play(
            when (message.type) {
                SnackbarType.SUCCESS -> TfHaptic.Success
                SnackbarType.WARNING -> TfHaptic.Warning
                SnackbarType.ERROR -> TfHaptic.Error
            },
        )
        delay(message.durationMs)
        controller.dismiss(message.id) // auto-dismiss; a new message cancels this via the key
    }

    Box(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = TfLayout.screenMargin, vertical = TfSpace.sm),
        contentAlignment = Alignment.TopCenter,
    ) {
        AnimatedVisibility(
            visible = current != null,
            enter = if (reduced) {
                fadeIn(TfMotion.fade())
            } else {
                slideInVertically(TfMotion.spring()) { -it } + fadeIn(TfMotion.enter(TfMotion.quick))
            },
            exit = if (reduced) {
                fadeOut(TfMotion.fade())
            } else {
                slideOutVertically(TfMotion.exit(TfMotion.standard)) { -it } + fadeOut(TfMotion.exit())
            },
        ) {
            shown?.let { message ->
                FeedbackBanner(message = message, onDismiss = { controller.dismiss(message.id) })
            }
        }
    }
}

@Composable
private fun FeedbackBanner(message: SnackbarMessage, onDismiss: () -> Unit) {
    val c = LocalTf.current
    val strings = LocalStrings.current
    val dismissLabel = tr("common.close")

    val tint = when (message.type) {
        SnackbarType.SUCCESS -> c.success
        SnackbarType.WARNING -> c.warning
        SnackbarType.ERROR -> c.destructive
    }
    val glyph = when (message.type) {
        SnackbarType.SUCCESS -> "checkCircle"
        SnackbarType.WARNING -> "bell"
        SnackbarType.ERROR -> "x"
    }
    // Prefer a ready string (already localised, or a user-friendly backend message); otherwise
    // resolve the i18n key against the active language.
    val label = message.text ?: message.textKey?.let { strings[it] } ?: ""

    Row(
        Modifier
            .wrapContentWidth()
            .widthIn(max = 420.dp)
            .clip(TfShapes.full)
            .background(c.surfaceElevated)
            .tfPressable(onDismiss, contentDescription = dismissLabel)
            .padding(start = 12.dp, end = TfSpace.lg, top = TfSpace.sm, bottom = TfSpace.sm)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TfSpace.sm),
    ) {
        TfIcon(glyph, size = 16, color = tint)
        TfText(label, T.footnoteEmphasized, c.label, maxLines = 2)
    }
}
