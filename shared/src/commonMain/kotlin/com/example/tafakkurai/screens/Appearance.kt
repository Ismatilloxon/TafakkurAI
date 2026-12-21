package com.example.tafakkurai.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.example.tafakkurai.Tweaks
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.sync.ActivityLog
import com.example.tafakkurai.ui.AppearanceMode
import com.example.tafakkurai.ui.BackBar
import com.example.tafakkurai.ui.LocalTf
import com.example.tafakkurai.ui.Segmented
import com.example.tafakkurai.ui.T
import com.example.tafakkurai.ui.TfLayout
import com.example.tafakkurai.ui.TfSpace
import com.example.tafakkurai.ui.TfText
import com.example.tafakkurai.ui.components.TfPaletteGrid
import com.example.tafakkurai.ui.components.TfSectionHeader
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.koin.mp.KoinPlatform.getKoin

/**
 * Appearance.
 *
 * Brightness first, then the palette for whichever appearances the choice applies to. On
 * Automatic both are offered, because the phone will switch between them and someone picking a
 * dark palette should be able to see the light one they will get in the morning.
 */
@Composable
fun AppearanceScreen(tweaks: Tweaks, onBack: () -> Unit) {
    val c = LocalTf.current
    val activity = remember { getKoin().get<ActivityLog>() }

    Column(Modifier.fillMaxSize()) {
        BackBar(tr("appearance.title"), onBack)
        ScrollBody(gap = TfLayout.sectionGap.value.toInt()) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = TfLayout.screenMargin),
                verticalArrangement = Arrangement.spacedBy(TfSpace.xs),
            ) {
                TfText(tr("appearance.heading"), T.title1, c.label)
                TfText(tr("appearance.subtitle"), T.subheadline, c.labelSecondary)
            }

            Box(Modifier.padding(horizontal = TfLayout.screenMargin)) {
                Segmented(
                    tabs = listOf(
                        AppearanceMode.SYSTEM to tr("appearance.system"),
                        AppearanceMode.LIGHT to tr("appearance.light"),
                        AppearanceMode.DARK to tr("appearance.dark"),
                    ),
                    value = tweaks.mode,
                    onChange = { mode ->
                        tweaks.mode = mode
                        activity.record(
                            "settings",
                            "appearance_mode_changed",
                            buildJsonObject { put("mode", mode) },
                        )
                    },
                )
            }

            // Automatic switches between both palettes, so both are offered for picking.
            val sections = when (tweaks.mode) {
                AppearanceMode.LIGHT -> listOf(AppearanceMode.LIGHT)
                AppearanceMode.DARK -> listOf(AppearanceMode.DARK)
                else -> listOf(AppearanceMode.LIGHT, AppearanceMode.DARK)
            }
            sections.forEach { showMode ->
                Column(verticalArrangement = Arrangement.spacedBy(TfSpace.md)) {
                    if (sections.size > 1) {
                        TfSectionHeader(
                            tr(if (showMode == AppearanceMode.LIGHT) "appearance.light" else "appearance.dark"),
                        )
                    }
                    Box(Modifier.padding(horizontal = TfLayout.screenMargin)) {
                        TfPaletteGrid(
                            mode = showMode,
                            selected = if (showMode == AppearanceMode.LIGHT) tweaks.lightTheme else tweaks.darkTheme,
                            onSelect = { key ->
                                if (showMode == AppearanceMode.LIGHT) {
                                    tweaks.lightTheme = key
                                } else {
                                    tweaks.darkTheme = key
                                }
                                activity.record(
                                    "settings",
                                    "appearance_theme_changed",
                                    buildJsonObject { put("mode", showMode); put("theme", key) },
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}
