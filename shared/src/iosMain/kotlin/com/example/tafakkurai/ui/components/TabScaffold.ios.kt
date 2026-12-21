package com.example.tafakkurai.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.viewinterop.UIKitInteropInteractionMode
import androidx.compose.ui.viewinterop.UIKitInteropProperties
import androidx.compose.ui.viewinterop.UIKitView
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.ui.LocalTf
import com.example.tafakkurai.ui.TABS
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.Foundation.NSProcessInfo
import platform.UIKit.*
import platform.darwin.NSObject

@OptIn(ExperimentalForeignApi::class)
internal actual val platformTabStyle: TabStyle =
    if (NSProcessInfo.processInfo.operatingSystemVersion.useContents { majorVersion >= 26 }) {
        TabStyle.NativeGlass
    } else TabStyle.Docked

private fun symbol(icon: String) = when (icon) {
    "sun" -> "sun.max"
    "bookOpen" -> "book"
    "checkSquare" -> "checkmark.square"
    "messageCircle" -> "bubble.left"
    else -> "square.grid.2x2"
}

private class TabDelegate(val select: (String) -> Unit) : NSObject(), UITabBarDelegateProtocol {
    override fun tabBar(tabBar: UITabBar, didSelectItem: UITabBarItem) {
        TABS.getOrNull(didSelectItem.tag.toInt())?.let { select(it.first) }
    }
}

@OptIn(ExperimentalComposeUiApi::class, ExperimentalForeignApi::class)
@Composable
internal actual fun FloatingTabBar(
    active: String,
    onChange: (String) -> Unit,
    backdrop: GraphicsLayer?,
    modifier: Modifier,
) {
    val accent = LocalTf.current.accent
    val labels = TABS.map { tr(it.third) }
    val items = remember(labels) {
        TABS.mapIndexed { index, (_, icon, _) ->
            UITabBarItem(title = labels[index], image = UIImage.systemImageNamed(symbol(icon)), tag = index.toLong())
        }
    }
    val currentChange by rememberUpdatedState(onChange)
    val delegate = remember { TabDelegate { currentChange(it) } }
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    UIKitView(
        factory = { UITabBar().apply { this.delegate = delegate } },
        modifier = modifier.fillMaxWidth().height(FloatingTabHeight + bottom),
        properties = UIKitInteropProperties(
            interactionMode = UIKitInteropInteractionMode.NonCooperative,
            isNativeAccessibilityEnabled = true,
            // The glass needs the live Compose surface underneath it.
            placedAsOverlay = true,
        ),
        update = { bar ->
            if (bar.items != items) bar.items = items
            val selected = items.getOrNull(TABS.indexOfFirst { it.first == active })
            if (bar.selectedItem != selected) bar.selectedItem = selected
            bar.tintColor = UIColor(
                red = accent.red.toDouble(), green = accent.green.toDouble(),
                blue = accent.blue.toDouble(), alpha = 1.0,
            )
        },
        onRelease = { it.delegate = null },
    )
}
