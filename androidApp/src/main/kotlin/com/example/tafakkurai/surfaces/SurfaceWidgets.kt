package com.example.tafakkurai.surfaces

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import com.example.tafakkurai.R
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

abstract class SurfaceWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = AndroidNativeSurfaces.refresh()
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        AndroidNativeSurfaces.render()
    override fun onDisabled(context: Context) = AndroidNativeSurfaces.render()
}

class TodayWidget : SurfaceWidgetProvider()
class PrayerWidget : SurfaceWidgetProvider()
class QuranWidget : SurfaceWidgetProvider()
class AyahWidget : SurfaceWidgetProvider()
class HadithWidget : SurfaceWidgetProvider()
class HabitsWidget : SurfaceWidgetProvider()
class DhikrWidget : SurfaceWidgetProvider()
class ReviewsWidget : SurfaceWidgetProvider()
class LearningWidget : SurfaceWidgetProvider()
class JournalWidget : SurfaceWidgetProvider()
class FinanceWidget : SurfaceWidgetProvider()
class BalanceWidget : SurfaceWidgetProvider()

internal object SurfaceWidgetRenderer {
    private data class Definition(val provider: Class<out SurfaceWidgetProvider>, val kind: String, val name: Int)
    private val definitions = listOf(
        Definition(TodayWidget::class.java, "today", R.string.widget_today),
        Definition(PrayerWidget::class.java, "prayer", R.string.widget_prayer),
        Definition(QuranWidget::class.java, "quran", R.string.widget_quran),
        Definition(AyahWidget::class.java, "ayah", R.string.widget_ayah),
        Definition(HadithWidget::class.java, "hadith", R.string.widget_hadith),
        Definition(HabitsWidget::class.java, "habits", R.string.widget_habits),
        Definition(DhikrWidget::class.java, "dhikr", R.string.widget_dhikr),
        Definition(ReviewsWidget::class.java, "reviews", R.string.widget_reviews),
        Definition(LearningWidget::class.java, "learning", R.string.widget_learning),
        Definition(JournalWidget::class.java, "journal", R.string.widget_journal),
        Definition(FinanceWidget::class.java, "finance", R.string.widget_finance),
        Definition(BalanceWidget::class.java, "balance", R.string.widget_balance),
    )

    fun hasWidgets(context: Context): Boolean = definitions.any {
        AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, it.provider)).isNotEmpty()
    }

    fun updateAll(context: Context, snapshot: SurfaceSnapshot, now: Long) {
        val manager = AppWidgetManager.getInstance(context)
        for (definition in definitions) {
            for (id in manager.getAppWidgetIds(ComponentName(context, definition.provider))) {
                val options = manager.getAppWidgetOptions(id)
                val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 240)
                val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250)
                manager.updateAppWidget(id, render(context, snapshot, now, definition.kind, height, width))
            }
        }
    }

    /**
     * The Hijri day and the time left before the instant a card counts down to.
     *
     * The countdown is a [android.widget.Chronometer] rather than text the app rewrites: a
     * launcher cannot be woken once a minute without an exact alarm, and the Chronometer ticks
     * inside the launcher process for free. It therefore reads H:MM:SS, where iOS renders
     * "2 soat 13 daqiqa" from pre-dated timeline entries. Same data, different platform limit.
     */
    private fun renderCountdown(views: RemoteViews, snapshot: SurfaceSnapshot, card: SurfaceCard,
                                now: Long, compact: Boolean): Float {
        val target = card.nextAtMs
        val showHijri = target != null && !compact && snapshot.hijriDate.isNotBlank()
        views.setTextViewText(R.id.surface_hijri, if (showHijri) snapshot.hijriDate else "")
        views.setViewVisibility(R.id.surface_hijri, if (showHijri) View.VISIBLE else View.GONE)
        val hijriHeight = if (showHijri) 28f else 0f
        if (target == null || target <= now) {
            views.setChronometer(R.id.surface_countdown, SystemClock.elapsedRealtime(), null, false)
            views.setViewVisibility(R.id.surface_countdown, View.GONE)
            return hijriHeight
        }
        // elapsedRealtime, not the wall clock: the Chronometer counts in the device's own
        // monotonic timebase, so a clock or timezone change cannot send it backwards.
        views.setChronometer(R.id.surface_countdown, SystemClock.elapsedRealtime() + (target - now), null, true)
        views.setChronometerCountDown(R.id.surface_countdown, true)
        views.setViewVisibility(R.id.surface_countdown, View.VISIBLE)
        return hijriHeight + 30f
    }

    internal fun render(context: Context, snapshot: SurfaceSnapshot, now: Long, kind: String,
                        height: Int, width: Int = 250): RemoteViews {
        if (kind in SCRIPTURE_KINDS) return renderScripture(context, snapshot, now, kind, height, width)
        val definition = definitions.first { it.kind == kind }
        val localized = AndroidNativeSurfaces.localizedContext(context, snapshot.language)
        val card = snapshot.cards.firstOrNull { it.kind == definition.kind }?.effectiveAt(now)
        val views = RemoteViews(context.packageName, R.layout.surface_widget)
        val padding = (16 * context.resources.displayMetrics.density).roundToInt()
        views.setViewPadding(R.id.surface_root, padding, padding, padding, padding)
        val route = card?.route ?: when (definition.kind) {
            "reviews", "learning" -> "learn"
            else -> definition.kind
        }
        views.setImageViewResource(R.id.surface_icon, iconFor(definition.kind))
        views.setInt(R.id.surface_icon, "setColorFilter", accentFor(definition.kind))
        views.setTextColor(R.id.surface_title, accentFor(definition.kind))
        views.setTextViewText(R.id.surface_title, card?.title?.takeIf { it.isNotBlank() } ?: localized.getString(definition.name))
        views.setOnClickPendingIntent(R.id.surface_root, AndroidNativeSurfaces.openIntent(context, route))
        val isCurrent = snapshot.isCurrent(now)
        val message = when {
            !snapshot.signedIn -> localized.getString(R.string.surface_sign_in)
            !isCurrent -> localized.getString(R.string.surface_stale)
            card == null -> localized.getString(R.string.surface_empty)
            else -> null
        }
        if (message != null) {
            // Clear personal title too: an expired snapshot must never leak cached finance/journal data.
            views.setTextViewText(R.id.surface_title, localized.getString(definition.name))
            views.setContentDescription(R.id.surface_root, "${localized.getString(definition.name)}, $message")
            views.setTextViewText(R.id.surface_subtitle, message)
            views.setViewVisibility(R.id.surface_subtitle, View.VISIBLE)
            views.setTextViewText(R.id.surface_detail, "")
            views.setViewVisibility(R.id.surface_detail, View.GONE)
            views.setViewVisibility(R.id.surface_hijri, View.GONE)
            views.setViewVisibility(R.id.surface_countdown, View.GONE)
            views.setViewVisibility(R.id.surface_progress, View.GONE)
            views.removeAllViews(R.id.surface_items)
            views.removeAllViews(R.id.surface_actions)
        } else if (card != null) {
            val fontScale = context.resources.configuration.fontScale.coerceAtLeast(1f)
            val compact = height < 300 * fontScale
            val actionHeight = if (card.actions.isEmpty()) 0f else max(48f, 24 * fontScale + 12)
            val headerHeight = 32 + max(48f, 24 * fontScale * if (compact) 1 else 2) + actionHeight + 6
            val progressHeight = if (card.progress == null) 0 else 14
            val showSubtitle = height >= headerHeight + progressHeight + 22 * fontScale + 4
            val showDetail = !compact && card.detail.isNotBlank()
            views.setInt(R.id.surface_title, "setMaxLines", if (compact) 1 else 2)
            views.setInt(R.id.surface_subtitle, "setMaxLines", if (compact) 1 else 2)
            views.setTextViewText(R.id.surface_subtitle, card.subtitle)
            views.setViewVisibility(R.id.surface_subtitle, if (showSubtitle) View.VISIBLE else View.GONE)
            views.setContentDescription(R.id.surface_root,
                listOf(card.title, snapshot.hijriDate.takeIf { card.nextAtMs != null }.orEmpty(), card.subtitle, card.detail)
                    .filter { it.isNotBlank() }.joinToString(", "))
            views.setTextViewText(R.id.surface_detail, card.detail)
            views.setViewVisibility(R.id.surface_detail, if (showDetail) View.VISIBLE else View.GONE)
            val countdownHeight = renderCountdown(views, snapshot, card, now, compact) * fontScale
            views.setViewVisibility(R.id.surface_progress, if (card.progress != null) View.VISIBLE else View.GONE)
            card.progress?.let {
                views.setProgressBar(R.id.surface_progress, 100, (it * 100).roundToInt(), false)
                views.setContentDescription(R.id.surface_progress, localized.getString(R.string.surface_progress_percent, (it * 100).roundToInt()))
            }
            views.removeAllViews(R.id.surface_items)
            // 48dp targets remain intact when the launcher resizes the widget.
            // The calendar day and the countdown take room from the rows below them, or a
            // resized widget silently clips its last prayer instead of dropping it.
            val textHeight = (if (showSubtitle) 22 * fontScale * if (compact) 1 else 2 else 0f) +
                (if (showDetail) 38 * fontScale else 0f) + countdownHeight
            val rows = ((height - headerHeight - progressHeight - textHeight) / (56 * fontScale)).toInt().coerceIn(0, 6)
            val balanceGrid = kind == "balance" && card.items.size == 6 && card.actions.isEmpty()
            if (balanceGrid) renderBalanceItems(views, context, card, fontScale, height, width, accentFor(definition.kind))
            for (item in if (balanceGrid) emptyList() else card.items.take(rows)) {
                val row = RemoteViews(context.packageName, R.layout.surface_widget_item)
                row.setTextViewText(R.id.surface_item_title, item.title)
                row.setTextViewText(R.id.surface_item_subtitle, item.subtitle)
                row.setViewVisibility(R.id.surface_item_subtitle, if (item.subtitle.isBlank()) View.GONE else View.VISIBLE)
                row.setContentDescription(R.id.surface_item_content, if (item.completed)
                    localized.getString(R.string.surface_completed_item, item.title)
                else listOf(item.title, item.subtitle).filter { it.isNotBlank() }.joinToString(", "))
                row.setOnClickPendingIntent(R.id.surface_item_content, AndroidNativeSurfaces.openIntent(context, item.route.ifBlank { card.route }))
                if (item.action != null && !item.completed) {
                    row.setViewVisibility(R.id.surface_item_action, View.VISIBLE)
                    row.setImageViewResource(R.id.surface_item_action, R.drawable.ic_surface_check)
                    row.setContentDescription(R.id.surface_item_action, item.action.title)
                    row.setOnClickPendingIntent(R.id.surface_item_action, AndroidNativeSurfaces.commandIntent(context, item.action.command))
                } else {
                    row.setViewVisibility(R.id.surface_item_action, View.GONE)
                }
                views.addView(R.id.surface_items, row)
            }
            views.removeAllViews(R.id.surface_actions)
            for (action in card.actions.take(2)) {
                val button = RemoteViews(context.packageName, R.layout.surface_widget_action)
                if (compact) button.setInt(R.id.surface_action, "setMaxLines", 1)
                button.setTextViewText(R.id.surface_action, action.title)
                button.setContentDescription(R.id.surface_action, action.title)
                button.setOnClickPendingIntent(R.id.surface_action, AndroidNativeSurfaces.commandIntent(context, action.command))
                views.addView(R.id.surface_actions, button)
            }
        }
        views.setContentDescription(R.id.surface_open, localized.getString(R.string.surface_open))
        views.setOnClickPendingIntent(R.id.surface_open, AndroidNativeSurfaces.openIntent(context, route))
        return views
    }

    private fun iconFor(kind: String): Int = when (kind) {
        "today", "habits" -> R.drawable.ic_surface_check
        "dhikr" -> R.drawable.ic_surface_plus
        "learning", "quran", "ayah", "hadith" -> R.drawable.ic_surface_open
        "prayer", "reviews", "journal", "finance", "balance" -> R.drawable.ic_surface_notification
        else -> R.drawable.ic_surface_notification
    }

    private fun accentFor(kind: String): Int = Color.parseColor(when (kind) {
        "today", "balance" -> "#2BC7B7"
        "prayer", "quran", "ayah", "finance" -> "#EAB144"
        "habits" -> "#5794F5"
        "dhikr" -> "#4FD181"
        "reviews", "learning", "hadith" -> "#AD7DF2"
        "journal" -> "#F26E89"
        else -> "#2BC7B7"
    })

    private fun renderBalanceItems(views: RemoteViews, context: Context, card: SurfaceCard,
                                   fontScale: Float, height: Int, width: Int, accent: Int) {
        // The default medium widget must show every dimension instead of truncating a checklist.
        // A short resize uses two rows; full labels and real values remain available to TalkBack.
        val columns = if (height >= 240 * fontScale) 2 else 3
        val singleLine = height < 210
        views.setInt(R.id.surface_title, "setMaxLines", 1)
        views.setViewVisibility(R.id.surface_subtitle, View.GONE)
        views.setViewVisibility(R.id.surface_detail, View.GONE)
        views.setViewVisibility(R.id.surface_progress, View.GONE)
        // The chart is one accessibility element, read as a sentence from the typed values.
        val summary = (listOf(card.title, card.subtitle) + card.items.map {
            listOf(it.title, it.subtitle).filter { value -> value.isNotBlank() }.joinToString(", ")
        }).filter { it.isNotBlank() }.joinToString("; ")
        views.setContentDescription(R.id.surface_root, summary)
        if (singleLine) {
            val padding = (12 * context.resources.displayMetrics.density).roundToInt()
            views.setViewPadding(R.id.surface_root, padding, padding, padding, padding)
        }

        // The radar takes whatever space the value rows leave, and only when the widget is tall
        // enough for both. A 2x2 shows the rows alone rather than an illegible figure.
        val rowsHeight = (if (singleLine) 44 else 56) * fontScale * ((card.items.size + columns - 1) / columns)
        val availableDp = (min(width, height) - rowsHeight - 56 * fontScale).roundToInt()
        if (availableDp >= 96) {
            val axes = card.items.map { SurfaceAxis(it.id, it.value?.toFloat()) }
            SurfaceRadarPainter.draw(context, axes, accent, availableDp)?.let { bitmap ->
                val radar = RemoteViews(context.packageName, R.layout.surface_widget_radar)
                radar.setImageViewBitmap(R.id.surface_radar, bitmap)
                radar.setContentDescription(R.id.surface_radar, summary)
                radar.setOnClickPendingIntent(R.id.surface_radar,
                    AndroidNativeSurfaces.openIntent(context, card.route.ifBlank { "balance" }))
                views.addView(R.id.surface_items, radar)
            }
        }

        for (items in card.items.chunked(columns)) {
            val row = RemoteViews(context.packageName, R.layout.surface_widget_grid_row)
            for (item in items) {
                val cell = RemoteViews(context.packageName,
                    if (singleLine) R.layout.surface_widget_balance_compact_item else R.layout.surface_widget_balance_item)
                cell.setTextViewText(R.id.surface_balance_title, item.title)
                cell.setTextViewText(R.id.surface_balance_value, item.subtitle)
                // An untracked axis is stated in words and drawn in the secondary tint; it never
                // borrows a dimension colour, because absence is not a measurement.
                cell.setTextColor(R.id.surface_balance_value,
                    SurfaceRadarPainter.axisColor(context, item.id, tracked = item.value != null))
                cell.setContentDescription(R.id.surface_balance_item, listOf(item.title, item.subtitle)
                    .filter { it.isNotBlank() }.joinToString(", "))
                cell.setOnClickPendingIntent(R.id.surface_balance_item, AndroidNativeSurfaces.openIntent(context, item.route.ifBlank { card.route }))
                row.addView(R.id.surface_grid_row, cell)
            }
            views.addView(R.id.surface_items, row)
        }
    }

    /** Kinds whose content is published scripture rather than the reader's own activity. */
    private val SCRIPTURE_KINDS = setOf("ayah", "hadith")

    /**
     * The verse / hadith widget.
     *
     * Its own layout rather than a branch inside [render]: scripture is the content, not a
     * summary of it, so it needs the Arabic face, a right-to-left paragraph, and a citation
     * that never scrolls out of view. Everything drawn comes from the shared snapshot — the
     * Arabic in `detail`, the meaning in `subtitle`, the citation in the single item's title.
     *
     * Unlike the activity widgets, nothing here is cleared when the snapshot goes stale. A
     * verse is not private, and yesterday's verse is not wrong — only the tap target is
     * reset, because a stale route may point at a reference the app can no longer resolve.
     */
    private fun renderScripture(context: Context, snapshot: SurfaceSnapshot, now: Long, kind: String,
                                height: Int, width: Int): RemoteViews {
        val definition = definitions.first { it.kind == kind }
        val localized = AndroidNativeSurfaces.localizedContext(context, snapshot.language)
        val card = snapshot.cards.firstOrNull { it.kind == kind }
        val views = RemoteViews(context.packageName, R.layout.surface_widget_scripture)
        val accent = accentFor(kind)
        views.setImageViewResource(R.id.surface_icon, iconFor(kind))
        views.setInt(R.id.surface_icon, "setColorFilter", accent)
        views.setTextColor(R.id.surface_title, accent)
        views.setTextViewText(R.id.surface_title, card?.title?.takeIf { it.isNotBlank() }
            ?: localized.getString(definition.name))

        val citation = card?.items?.firstOrNull()?.title.orEmpty()
        views.setTextViewText(R.id.surface_citation, citation)
        views.setViewVisibility(R.id.surface_citation, if (citation.isBlank()) View.GONE else View.VISIBLE)

        if (card == null) {
            val message = if (!snapshot.signedIn) localized.getString(R.string.surface_sign_in)
            else localized.getString(R.string.surface_empty)
            views.setTextViewText(R.id.surface_subtitle, message)
            views.setViewVisibility(R.id.surface_arabic, View.GONE)
            views.setViewVisibility(R.id.surface_detail, View.GONE)
            views.setContentDescription(R.id.surface_root, "${localized.getString(definition.name)}, $message")
            val fallback = AndroidNativeSurfaces.openIntent(context, if (kind == "ayah") "quran" else "study:hadith")
            views.setOnClickPendingIntent(R.id.surface_root, fallback)
            views.setOnClickPendingIntent(R.id.surface_open, fallback)
            views.setContentDescription(R.id.surface_open, localized.getString(R.string.surface_open))
            return views
        }

        val fontScale = context.resources.configuration.fontScale.coerceAtLeast(1f)
        // What the Arabic may occupy: the widget's own height, less the header, the citation,
        // the meaning and the note. Below that there is no room for a legible verse, and the
        // citation plus the meaning carry the card on their own.
        val meaningLines = if (height >= 220 * fontScale) 4 else 2
        val chromeHeight = 48 + 18 * fontScale + meaningLines * 19 * fontScale + 28
        val arabicHeight = (height - chromeHeight).toInt()
        val bitmap = if (arabicHeight >= 40) {
            SurfaceArabicPainter.draw(
                context = context,
                text = card.detail,
                widthDp = (width - 32).coerceAtLeast(64),
                maxHeightDp = arabicHeight,
                largestSp = if (height >= 300 * fontScale) 22f else 18f,
            )
        } else null
        if (bitmap != null) {
            views.setImageViewBitmap(R.id.surface_arabic, bitmap)
            views.setViewVisibility(R.id.surface_arabic, View.VISIBLE)
        } else {
            views.setViewVisibility(R.id.surface_arabic, View.GONE)
        }

        views.setInt(R.id.surface_subtitle, "setMaxLines", meaningLines)
        views.setTextViewText(R.id.surface_subtitle, card.subtitle)
        // The translator attribution for a verse, the scope notice for a hadith. Both are
        // part of the citation, so they are dropped only when there is physically no room.
        val note = if (kind == "hadith") localized.getString(R.string.widget_hadith_scope)
        else card.items.firstOrNull()?.subtitle.orEmpty()
        val showNote = note.isNotBlank() && height >= 260 * fontScale
        views.setTextViewText(R.id.surface_detail, note)
        views.setViewVisibility(R.id.surface_detail, if (showNote) View.VISIBLE else View.GONE)

        // The exact reference the widget is showing, not the rotation's current position: by
        // the time a reader taps, the app may already have advanced.
        val intent = AndroidNativeSurfaces.openIntent(context, card.route)
        views.setOnClickPendingIntent(R.id.surface_root, intent)
        views.setOnClickPendingIntent(R.id.surface_open, intent)
        views.setContentDescription(R.id.surface_open, localized.getString(R.string.surface_open))
        // One description for the whole tile: the Arabic is an image, and a screen reader must
        // not be left reading "image" between the title and the meaning.
        views.setContentDescription(
            R.id.surface_root,
            listOf(card.title, card.subtitle, citation, note).filter { it.isNotBlank() }.joinToString(", "),
        )
        return views
    }
}
