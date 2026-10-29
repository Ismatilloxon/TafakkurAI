package com.example.tafakkurai.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.tafakkurai.ui.LocalTf

/**
 * Modal sheet anchored to the bottom of the screen. Closes on a tap outside, a downward
 * swipe on the grabber, or the caller's own Cancel action. Must be placed in a [BoxScope]
 * that fills the screen so the scrim covers it.
 */
@Composable
fun BoxScope.TfBottomSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    dismissLabel: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = LocalTf.current
    val reduced = rememberReducedMotion()
    val scrimInteraction = remember { MutableInteractionSource() }
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(if (reduced) 150 else 220)),
        exit = fadeOut(tween(150)),
        modifier = Modifier.matchParentSize(),
    ) {
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f))
                .semantics { contentDescription = dismissLabel }
                .clickable(interactionSource = scrimInteraction, indication = null, onClick = onDismiss),
        )
    }
    AnimatedVisibility(
        visible = visible,
        enter = if (reduced) fadeIn(tween(150)) else slideInVertically(tween(380)) { it },
        exit = if (reduced) fadeOut(tween(150)) else slideOutVertically(tween(240)) { it },
        modifier = Modifier.align(Alignment.BottomCenter),
    ) {
        Column(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .background(c.card)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            Box(
                Modifier.fillMaxWidth().padding(vertical = 10.dp)
                    .pointerInput(onDismiss) {
                        var travelled = 0f
                        detectVerticalDragGestures(
                            onDragStart = { travelled = 0f },
                            onDragEnd = { if (travelled > 60f) onDismiss() },
                        ) { _, delta -> travelled += delta }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(width = 40.dp, height = 5.dp).clip(RoundedCornerShape(3.dp)).background(c.fg4))
            }
            content()
        }
    }
}
