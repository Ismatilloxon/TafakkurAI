package com.example.tafakkurai.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.dp
import com.example.tafakkurai.ui.CompanionFab
import com.example.tafakkurai.ui.LocalTf
import com.example.tafakkurai.ui.TTabBar

internal enum class TabStyle { Docked, NativeGlass, Blurred, Tinted }
internal expect val platformTabStyle: TabStyle

internal val LocalFloatingTabInset = compositionLocalOf { 0.dp }
internal val FloatingTabHeight = 64.dp

@Composable
internal expect fun FloatingTabBar(
    active: String,
    onChange: (String) -> Unit,
    backdrop: GraphicsLayer?,
    modifier: Modifier,
)

/** Keep one stable screen host when navigating, opening the keyboard or hiding the bar. */
@Composable
internal fun TabScaffold(
    active: String,
    onChange: (String) -> Unit,
    showTabs: Boolean,
    covered: Boolean,
    showFab: Boolean,
    onAssistant: () -> Unit,
    content: @Composable () -> Unit,
) {
    val style = platformTabStyle
    val floating = showTabs && style != TabStyle.Docked
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val inset = if (floating) FloatingTabHeight + bottom + 8.dp else 0.dp
    val backdrop = if (showTabs && style == TabStyle.Blurred) rememberGraphicsLayer() else null
    val capture = if (backdrop == null) Modifier else Modifier.drawWithContent {
        backdrop.record { this@drawWithContent.drawContent() }
        drawLayer(backdrop)
    }.background(LocalTf.current.bg1)
    Box(Modifier.fillMaxSize().imePadding()) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth().then(capture)) {
                CompositionLocalProvider(LocalFloatingTabInset provides inset, content = content)
            }
            if (showTabs && !floating) TTabBar(active, onChange)
        }
        // A UIKit overlay is above the Compose canvas, including any sheet or loader.
        if (floating && !(covered && style == TabStyle.NativeGlass)) {
            FloatingTabBar(active, onChange, backdrop, Modifier.align(Alignment.BottomCenter))
        }
        if (showFab) CompanionFab(onAssistant, showTabs, inset)
    }
}
