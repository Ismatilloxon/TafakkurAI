package com.example.tafakkurai.prayer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import com.example.tafakkurai.i18n.tr

@Composable
@ReadOnlyComposable
fun localizedPrayerName(key: String): String = tr("prayer.name.$key")

/**
 * Time until a prayer as a whole phrase — "in 2h 5m", "2 soat 5 daqiqadan keyin".
 *
 * One string per shape rather than "in {duration}", because Uzbek attaches the ablative to the
 * last word of the duration itself; a separate suffix read "daqiqa dan".
 */
@Composable
@ReadOnlyComposable
fun localizedPrayerCountdownIn(totalMinutes: Int): String {
    val safe = totalMinutes.coerceAtLeast(0)
    val hours = safe / 60
    val minutes = safe % 60
    return if (hours > 0) {
        tr("prayer.countdown.in.hours_minutes", hours, minutes)
    } else {
        tr("prayer.countdown.in.minutes", minutes)
    }
}
