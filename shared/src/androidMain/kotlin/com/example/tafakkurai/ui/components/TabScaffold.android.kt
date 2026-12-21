package com.example.tafakkurai.ui.components

import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import com.example.tafakkurai.ui.*

internal actual val platformTabStyle: TabStyle =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) TabStyle.Blurred else TabStyle.Tinted

@Composable
internal actual fun FloatingTabBar(
    active: String,
    onChange: (String) -> Unit,
    backdrop: GraphicsLayer?,
    modifier: Modifier,
) {
    val colors = LocalTf.current
    val safeArea = WindowInsets.safeDrawing.asPaddingValues()
    val direction = LocalLayoutDirection.current
    val side = maxOf(safeArea.calculateStartPadding(direction), safeArea.calculateEndPadding(direction)) + 12.dp
    val bottom = safeArea.calculateBottomPadding() + 8.dp
    val shape = TfShapes.full
    val position by animateFloatAsState(
        targetValue = TABS.indexOfFirst { it.first == active }.coerceAtLeast(0).toFloat(),
        animationSpec = if (rememberReducedMotion()) snap() else TfMotion.spring(),
        label = "tab-selection",
    )
    Box(
        modifier.padding(horizontal = side).padding(bottom = bottom)
            .widthIn(max = 520.dp).fillMaxWidth().height(FloatingTabHeight)
            .shadow(8.dp, shape).clip(shape)
            .border(1.dp, Brush.verticalGradient(listOf(
                Color.White.copy(alpha = if (colors.isLight) 0.92f else 0.32f),
                colors.border.copy(alpha = 0.35f),
            )), shape),
    ) {
        // Replay only the strip directly under the capsule. Keep text and icons sharp.
        if (backdrop != null) {
            Box(Modifier.matchParentSize().blur(16.dp).drawBehind {
                translate(
                    left = (size.width - backdrop.size.width) / 2f,
                    top = size.height + bottom.toPx() - backdrop.size.height,
                ) { drawLayer(backdrop) }
            })
        }
        Box(
            Modifier.matchParentSize()
                .background(colors.chrome.copy(alpha = if (backdrop != null) 0.76f else 0.96f))
                .padding(5.dp),
        ) {
            val highlight = colors.accent.copy(alpha = if (colors.isLight) 0.13f else 0.21f)
            Box(Modifier.matchParentSize().drawBehind {
                val width = size.width / TABS.size
                val slot = if (layoutDirection == LayoutDirection.Ltr) position else TABS.lastIndex - position
                drawRoundRect(
                    color = highlight,
                    topLeft = Offset(slot * width, 0f),
                    size = Size(width, size.height),
                    cornerRadius = CornerRadius(size.height / 2f),
                )
            })
            TabItems(active, onChange, colors.label, Modifier.fillMaxSize())
        }
    }
}
