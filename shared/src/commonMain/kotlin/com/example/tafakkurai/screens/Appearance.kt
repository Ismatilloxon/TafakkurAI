package com.example.tafakkurai.screens

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.tafakkurai.Tweaks
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.sync.ActivityLog
import com.example.tafakkurai.ui.*
import com.example.tafakkurai.ui.components.TfPaletteGrid
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.koin.mp.KoinPlatform.getKoin

@Composable
fun AppearanceScreen(tweaks: Tweaks, onBack: () -> Unit) {
    val c = LocalTf.current
    val activity = remember { getKoin().get<ActivityLog>() }
    Column(Modifier.fillMaxSize()) {
        BackBar(tr("appearance.title"), onBack)
        ScrollBody {
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TfText(tr("appearance.heading"), color = c.fg, size = 26f, weight = FontWeight.Bold, family = Fonts.display)
                TfText(tr("appearance.subtitle"), color = c.fg2, size = 13.5f, lineHeight = 1.5f)
            }
            Box(Modifier.padding(horizontal = HPAD.dp)) {
                Segmented(
                    listOf(
                        AppearanceMode.SYSTEM to tr("appearance.system"),
                        AppearanceMode.LIGHT to tr("appearance.light"),
                        AppearanceMode.DARK to tr("appearance.dark"),
                    ),
                    tweaks.mode,
                    {
                        tweaks.mode = it
                        activity.record("settings", "appearance_mode_changed", buildJsonObject { put("mode", it) })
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
                Column(Modifier.padding(horizontal = HPAD.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (sections.size > 1) Overline(tr(if (showMode == AppearanceMode.LIGHT) "appearance.light" else "appearance.dark"))
                    TfPaletteGrid(
                        mode = showMode,
                        selected = if (showMode == AppearanceMode.LIGHT) tweaks.lightTheme else tweaks.darkTheme,
                        onSelect = { key ->
                            if (showMode == AppearanceMode.LIGHT) tweaks.lightTheme = key else tweaks.darkTheme = key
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
