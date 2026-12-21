package com.example.tafakkurai.surfaces.presentation

import androidx.compose.runtime.*
import com.example.tafakkurai.i18n.LocalStrings
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.spiritual.formatHijri
import com.example.tafakkurai.spiritual.hijriFromDateKey
import com.example.tafakkurai.prayer.deviceDateKey
import com.example.tafakkurai.surfaces.NativeSurfaceBridge
import com.example.tafakkurai.ui.components.TfChoiceRow
import com.example.tafakkurai.ui.components.TfSection

/**
 * The reader's correction to the Hijri date every surface shows.
 *
 * The app computes an arithmetic calendar, which can fall a day either side of the date the
 * reader's own mosque keeps. Rather than present one convention as the truth, the setting lets
 * them match what they already follow, and each option shows the date it would produce today —
 * so the choice is made by reading a date, not by doing calendar arithmetic in their head.
 */
@Composable
fun NativeSurfaceHijriCard() {
    val strings = LocalStrings.current
    var adjustment by remember { mutableStateOf(NativeSurfaceBridge.hijriAdjustmentDays()) }
    val today = deviceDateKey()
    TfSection(
        header = tr("hijri.adjustment.title"),
        footer = tr("hijri.adjustment.detail"),
    ) {
        items(OPTIONS.size) { index ->
            val option = OPTIONS[index]
            TfChoiceRow(
                title = tr(option.titleKey),
                selected = adjustment == option.days,
                onClick = {
                    adjustment = option.days
                    NativeSurfaceBridge.setHijriAdjustmentDays(option.days)
                },
                detail = hijriFromDateKey(today, option.days)?.let(strings::formatHijri),
            )
        }
    }
}

private class HijriOption(val days: Int, val titleKey: String)

private val OPTIONS = listOf(
    HijriOption(-2, "hijri.adjustment.minus2"),
    HijriOption(-1, "hijri.adjustment.minus1"),
    HijriOption(0, "hijri.adjustment.zero"),
    HijriOption(1, "hijri.adjustment.plus1"),
    HijriOption(2, "hijri.adjustment.plus2"),
)
