package com.example.tafakkurai.surfaces

import android.app.Activity
import android.app.Instrumentation
import android.app.Notification
import android.app.NotificationManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.content.Context
import java.io.File
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.example.tafakkurai.R
import java.time.Instant
import java.time.ZoneId

/** Real framework smoke checks; fixtures never enter shared persistence or a user's account. */
class SurfaceSmokeInstrumentation : Instrumentation() {
    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        start()
    }

    override fun onStart() {
        var assertions = 0
        try {
            var mainFailure: Throwable? = null
            runOnMainSync {
                try {
                val context = targetContext
                val now = System.currentTimeMillis()
                val kinds = listOf("today", "prayer", "quran", "habits", "dhikr", "reviews", "learning", "journal", "finance", "balance")
                // Scripture widgets have their own layout — no checklist rows, no command
                // buttons — so they are asserted separately below rather than in the loop
                // over the activity widgets.
                val scriptureKinds = listOf("ayah", "hadith")
                val providers = AppWidgetManager.getInstance(context).installedProviders
                    .filter { it.provider.packageName == context.packageName }
                check(providers.size == kinds.size + scriptureKinds.size)
                check(providers.all { (Build.VERSION.SDK_INT < 31 || it.descriptionRes != 0) && it.minResizeHeight > 0 && it.minResizeWidth > 0 })
                assertions += 2
                val command = """{"id":"12345678-1234-1234-1234-123456789abc","userId":"test-owner","localDate":"2026-10-13","name":"task_complete","entityId":"test-task"}"""
                val action = SurfaceAction("Complete fixture", command, "check")
                val fixture = SurfaceSnapshot(
                    userId = "test-owner", localDate = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate().toString(),
                    generatedAtMs = now - 1000, validUntilMs = now + 60_000, signedIn = true,
                    cards = kinds.map { SurfaceCard(it, "Private title $it", "Recorded progress", "Recorded detail", "today", 0.5,
                        listOf(SurfaceItem("task", "Recorded task", "Due today", "today", false, action, null)), listOf(action)) },
                )
                for (language in listOf("en", "uz-Latn", "uz-Cyrl", "ru")) {
                    for (kind in kinds) {
                        val snapshot = fixture.copy(language = language)
                        val localized = AndroidNativeSurfaces.localizedContext(context, language)
                        val view = SurfaceWidgetRenderer.render(localized, snapshot, now, kind, 500)
                            .apply(localized, FrameLayout(localized))
                        check(view.findViewById<TextView>(R.id.surface_title).text == "Private title $kind")
                        check(view.findViewById<LinearLayout>(R.id.surface_items).childCount == 1)
                        check(view.findViewById<LinearLayout>(R.id.surface_actions).childCount == 1)
                        check(view.findViewById<View>(R.id.surface_item_action).contentDescription == action.title)
                        assertions += 4
                        if (kind == "today" && language == "en") capture(view, localized, "surface-widget-active", 320)
                        for (hidden in listOf(snapshot.copy(signedIn = false), snapshot.copy(validUntilMs = now))) {
                            val hiddenView = SurfaceWidgetRenderer.render(localized, hidden, now, kind, 500)
                                .apply(localized, FrameLayout(localized))
                            check(!hiddenView.findViewById<TextView>(R.id.surface_title).text.contains("Private"))
                            check(hiddenView.findViewById<LinearLayout>(R.id.surface_items).childCount == 0)
                            check(hiddenView.findViewById<LinearLayout>(R.id.surface_actions).childCount == 0)
                            val expected = localized.getString(if (hidden.signedIn) R.string.surface_stale else R.string.surface_sign_in)
                            check(hiddenView.findViewById<TextView>(R.id.surface_subtitle).text == expected)
                            check(!hiddenView.contentDescription.toString().contains("Private"))
                            assertions += 5
                            if (kind == "finance" && language == "en" && !hidden.signedIn) capture(hiddenView, localized, "surface-widget-signed-out", 250)
                        }
                        val largeConfig = Configuration(localized.resources.configuration).apply { fontScale = 2f }
                        val large = localized.createConfigurationContext(largeConfig)
                        val largeView = SurfaceWidgetRenderer.render(large, snapshot, now, kind, 500).apply(large, FrameLayout(large))
                        largeView.measure(View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1500, View.MeasureSpec.AT_MOST))
                        check(largeView.measuredHeight > 0)
                        assertions++
                        if (kind == "today" && language == "en") capture(largeView, large, "surface-widget-large-text", 500)
                        // The supported 180dp resize must retain reachable controls at 200% font size.
                        val compact = SurfaceWidgetRenderer.render(large, snapshot, now, kind, 180).apply(large, FrameLayout(large))
                        val density = large.resources.displayMetrics.density
                        compact.measure(View.MeasureSpec.makeMeasureSpec((180 * density).toInt(), View.MeasureSpec.EXACTLY),
                            View.MeasureSpec.makeMeasureSpec((180 * density).toInt(), View.MeasureSpec.EXACTLY))
                        compact.layout(0, 0, compact.measuredWidth, compact.measuredHeight)
                        val controls = compact.findViewById<LinearLayout>(R.id.surface_actions)
                        val button = compact.findViewById<View>(R.id.surface_action)
                        check(controls.bottom <= compact.height - compact.paddingBottom)
                        check(button.height >= 48 * density)
                        check(compact.contentDescription.toString().contains("Recorded progress"))
                        assertions += 3
                        if (kind == "today" && language == "en") capture(compact, large, "surface-widget-compact-large-text", 180)
                    }
                }
                // ── Verse / hadith of the moment ─────────────────────────────────
                // Three things must hold at every size and in every language: the Arabic is
                // drawn (it is a bitmap, so a missing font or an undersized box silently
                // removes it), the citation is never dropped, and the tap target carries the
                // exact reference rather than the rotation's current position.
                val scriptureCards = listOf(
                    SurfaceCard("ayah", "Verse of the moment", "Indeed, with hardship comes ease.",
                        "فَإِنَّ مَعَ الْعُسْرِ يُسْرًا", "ayah:94:5", null,
                        listOf(SurfaceItem("ayah:94:5", "Surah Ash-Sharh 94:5", "Translator", "ayah:94:5", false, null, null)),
                        emptyList()),
                    SurfaceCard("hadith", "Hadith of the moment", "Actions are evaluated by the intentions behind them.",
                        "إِنَّمَا الأَعْمَالُ بِالنِّيَّاتِ", "hadith:bukhari:1", null,
                        listOf(SurfaceItem("hadith:bukhari:1", "Sahih al-Bukhari 1", "", "hadith:bukhari:1", false, null, null)),
                        emptyList()),
                )
                for (language in listOf("en", "uz-Latn", "uz-Cyrl", "ru")) {
                    val localized = AndroidNativeSurfaces.localizedContext(context, language)
                    for (card in scriptureCards) {
                        val snapshot = fixture.copy(language = language, cards = listOf(card))
                        for (height in listOf(360, 180, 110)) {
                            val view = SurfaceWidgetRenderer.render(localized, snapshot, now, card.kind, height, 250)
                                .apply(localized, FrameLayout(localized))
                            val density = localized.resources.displayMetrics.density
                            view.measure(
                                View.MeasureSpec.makeMeasureSpec((250 * density).toInt(), View.MeasureSpec.EXACTLY),
                                View.MeasureSpec.makeMeasureSpec((height * density).toInt(), View.MeasureSpec.EXACTLY),
                            )
                            view.layout(0, 0, view.measuredWidth, view.measuredHeight)
                            check(view.findViewById<TextView>(R.id.surface_citation).text == card.items.first().title)
                            check(view.findViewById<TextView>(R.id.surface_subtitle).text == card.subtitle)
                            check(view.contentDescription.toString().contains(card.items.first().title))
                            assertions += 3
                            // The tallest size must actually typeset the Arabic; the 110dp
                            // minimum is allowed to drop it, and must then still fit.
                            val arabic = view.findViewById<View>(R.id.surface_arabic)
                            if (height == 360) {
                                check(arabic.visibility == View.VISIBLE)
                                check(arabic.height > 0)
                                assertions += 2
                            }
                            check(view.findViewById<TextView>(R.id.surface_subtitle).bottom <= view.height)
                            assertions++
                            if (height == 360 && language == "uz-Latn") {
                                capture(view, localized, "surface-widget-${card.kind}", 250)
                            }
                        }
                        // Scripture is published text, not the reader's own activity, so a
                        // signed-out snapshot carries no card at all and the widget says so
                        // rather than showing a cached verse under someone else's account.
                        val signedOut = SurfaceWidgetRenderer
                            .render(localized, fixture.copy(language = language, signedIn = false, cards = emptyList()), now, card.kind, 360)
                            .apply(localized, FrameLayout(localized))
                        check(signedOut.findViewById<TextView>(R.id.surface_subtitle).text ==
                            localized.getString(R.string.surface_sign_in))
                        check(signedOut.findViewById<View>(R.id.surface_arabic).visibility == View.GONE)
                        assertions += 2
                    }
                }

                // Canonical order and keys, matching Balance.kt. Two axes are deliberately
                // untracked so the capture shows absence rendered as absence, not as zero.
                val dimensions = listOf(
                    "productivity" to 0.40, "physical" to null, "social" to 0.72,
                    "financial" to null, "educational" to 0.55, "spiritual" to 0.80,
                )
                val balance = SurfaceCard("balance", "Recorded balance", "Recorded inputs", "", "balance", null,
                    dimensions.map { (key, value) ->
                        SurfaceItem(key, key.replaceFirstChar { it.uppercase() },
                            value?.let { "${(it * 100).toInt()}%" } ?: "Not tracked",
                            "balance", false, null, value)
                    }, emptyList())
                for (language in listOf("en", "uz-Latn", "uz-Cyrl", "ru")) {
                    for (fontScale in listOf(1f, 2f)) {
                        val localized = AndroidNativeSurfaces.localizedContext(context, language)
                        val sized = localized.createConfigurationContext(Configuration(localized.resources.configuration).apply { this.fontScale = fontScale })
                        for (height in listOf(250, 180)) {
                            val grid = SurfaceWidgetRenderer.render(sized, fixture.copy(language = language, cards = listOf(balance)), now, "balance", height)
                                .apply(sized, FrameLayout(sized))
                            val density = sized.resources.displayMetrics.density
                            grid.measure(View.MeasureSpec.makeMeasureSpec((250 * density).toInt(), View.MeasureSpec.EXACTLY),
                                View.MeasureSpec.makeMeasureSpec((height * density).toInt(), View.MeasureSpec.EXACTLY))
                            grid.layout(0, 0, grid.measuredWidth, grid.measuredHeight)
                            val rows = grid.findViewById<LinearLayout>(R.id.surface_items)
                            val cells = (0 until rows.childCount).flatMap { rowIndex ->
                                val row = rows.getChildAt(rowIndex) as LinearLayout
                                (0 until row.childCount).map { row.getChildAt(it) }
                            }
                            check(cells.size == 6)
                            check(rows.bottom <= grid.height - grid.paddingBottom)
                            check(cells.all { it.height >= 48 * density })
                            check(cells.first().findViewById<TextView>(R.id.surface_balance_value).text == "Untracked fixture")
                            check(dimensions.all { grid.contentDescription.toString().contains(it) })
                            check(cells.map { it.contentDescription.toString() } == dimensions.mapIndexed { index, title ->
                                "$title, ${if (index == 0) "Untracked fixture" else "$index%"}"
                            })
                            assertions += 6
                            if (language == "en" && fontScale == 1f && height == 250) capture(grid, sized, "surface-widget-six-dimension-balance", height)
                        }
                    }
                }
                val manager = context.getSystemService(NotificationManager::class.java)
                val session = SurfaceSession("instrumentation-focus", "focus", "Private focus title", "Private task detail", "focus", "running",
                    now - 1000, now + 45_000, 45, 0, 0, listOf(action.copy(symbol = "pause")), now + 60_000)
                SurfaceNotifications.update(context, fixture.copy(sessions = listOf(session)), now)
                val notification = awaitNotification(manager) { it.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER) }
                check(notification.visibility == Notification.VISIBILITY_PRIVATE)
                check(!notification.publicVersion.extras.getCharSequence(Notification.EXTRA_TITLE).toString().contains("Private"))
                check(notification.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
                check(notification.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN))
                check(notification.`when` == session.endsAtMs)
                check(notification.actions.size == 1 && notification.actions[0].actionIntent.isImmutable)
                check(notification.timeoutAfter in 1..45_000)
                check(notification.smallIcon.resId == R.drawable.ic_surface_focus)
                assertions += 8
                SurfaceNotifications.update(context, fixture.copy(sessions = listOf(session.copy(status = "paused", endsAtMs = null))), now)
                val paused = awaitNotification(manager) { !it.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER) }
                check(!paused.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
                check(paused.extras.getCharSequence(Notification.EXTRA_TEXT).toString().contains("0:45"))
                check(!paused.publicVersion.extras.getCharSequence(Notification.EXTRA_TEXT).toString().contains("0:45"))
                assertions += 3
                for (language in listOf("en", "uz-Latn", "uz-Cyrl", "ru")) {
                    val localized = AndroidNativeSurfaces.localizedContext(context, language)
                    val next = session.copy(status = "paused", endsAtMs = null, remainingSeconds = 3_723, title = "Private paused $language")
                    SurfaceNotifications.update(context, fixture.copy(language = language, sessions = listOf(next)), now)
                    val posted = awaitNotification(manager) { it.extras.getCharSequence(Notification.EXTRA_TITLE).toString() == next.title }
                    check(posted.extras.getCharSequence(Notification.EXTRA_TEXT).toString()
                        .contains(localized.getString(R.string.surface_time_remaining, "1:02:03")))
                    assertions++
                }
                for (kind in listOf("break", "prayer", "dhikr", "adhkar", "review")) {
                    val timed = kind in setOf("break", "prayer")
                    val next = session.copy(kind = kind, title = "Private $kind", endsAtMs = if (timed) now + 45_000 else null,
                        completed = if (timed) 0 else 2, total = if (timed) 0 else 7,
                        actions = listOf(action.copy(symbol = if (timed) "stop" else "plus")))
                    SurfaceNotifications.update(context, fixture.copy(sessions = listOf(next)), now)
                    val posted = awaitNotification(manager) { it.extras.getCharSequence(Notification.EXTRA_TITLE).toString() == next.title }
                    check(posted.visibility == Notification.VISIBILITY_PRIVATE)
                    check(posted.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER) == timed)
                    check(posted.actions.size == 1 && posted.actions[0].actionIntent.isImmutable)
                    check(posted.smallIcon.resId == if (kind == "break") R.drawable.ic_surface_break else R.drawable.ic_surface_notification)
                    if (!timed) {
                        check(posted.extras.getInt(Notification.EXTRA_PROGRESS) == 2)
                        check(posted.extras.getInt(Notification.EXTRA_PROGRESS_MAX) == 7)
                        assertions += 2
                    }
                    assertions += 4
                }
                val prayerBefore = fixture.cards.first { it.kind == "prayer" }
                val prayerAfter = prayerBefore.copy(subtitle = "Later recorded prayer", items = emptyList(), actions = emptyList())
                val prayerFixture = fixture.copy(cards = listOf(prayerBefore.copy(updates = listOf(
                    SurfaceCardUpdate(now + 1_000, prayerAfter.subtitle, prayerAfter.items, prayerAfter.actions)))))
                val transitioned = SurfaceWidgetRenderer.render(context, prayerFixture, now + 1_000, "prayer", 500)
                    .apply(context, FrameLayout(context))
                check(transitioned.findViewById<TextView>(R.id.surface_subtitle).text == prayerAfter.subtitle)
                check(transitioned.findViewById<LinearLayout>(R.id.surface_items).childCount == 0)
                check(transitioned.findViewById<LinearLayout>(R.id.surface_actions).childCount == 0)
                assertions += 3
                SurfaceNotifications.update(context, SurfaceSnapshot(), now)
                awaitCondition { manager.activeNotifications.none { it.tag?.startsWith("tafakkur.session.") == true } }
                check(manager.activeNotifications.none { it.tag?.startsWith("tafakkur.session.") == true })
                assertions++
                val commandReceiver = context.packageManager.getReceiverInfo(ComponentName(context, SurfaceCommandReceiver::class.java), PackageManager.GET_META_DATA)
                check(!commandReceiver.exported)
                check(AndroidNativeSurfaces.commandIntent(context, command).isImmutable)
                check(AndroidNativeSurfaces.openIntent(context, "today").isImmutable)
                check(!AndroidNativeSurfaces.execute(command)) // Fixture account must never mutate signed-out app data.
                assertions += 4
                NativeSurfaceBridge.openUrl("tafakkur://surface/focus")
                check(NativeSurfaceBridge.routes.value == "focus")
                NativeSurfaceBridge.consumeRoute()
                NativeSurfaceBridge.openUrl("tafakkur://surface/https%3A%2F%2Fexample.com")
                check(NativeSurfaceBridge.routes.value == null)
                assertions += 2
                // Restore native presentation from the actual account after fixture-only posts.
                AndroidNativeSurfaces.refresh()
                } catch (failure: Throwable) { mainFailure = failure }
            }
            mainFailure?.let { throw it }
            finish(Activity.RESULT_OK, Bundle().apply {
                putString("stream", "PASS: $assertions Android framework assertions; twelve registered widgets x four locales, verse/hadith Arabic typesetting and citations, stale/signed-out privacy, compact 200% fonts, prayer transitions, all six session notification kinds, countdown/paused remaining time/icons/privacy/progress, immutable intents and deep links.\n")
            })
        } catch (failure: Throwable) {
            runOnMainSync { AndroidNativeSurfaces.refresh() }
            finish(Activity.RESULT_CANCELED, Bundle().apply { putString("stream", "FAIL after $assertions assertions: ${failure.stackTraceToString()}\n") })
        }
    }
    private fun awaitNotification(manager: NotificationManager, matches: (Notification) -> Boolean): Notification {
        var result: Notification? = null
        awaitCondition {
            result = manager.activeNotifications.firstOrNull {
                it.tag == "tafakkur.session.instrumentation-focus" && matches(it.notification)
            }?.notification
            result != null
        }
        return checkNotNull(result)
    }

    // notify/cancel submit work to the system notification service. Wait for its state,
    // rather than assuming the cross-process update completed before the call returned.
    private fun awaitCondition(predicate: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + 3_000
        while (!predicate()) {
            check(SystemClock.elapsedRealtime() < deadline) { "System notification state did not settle within 3 seconds" }
            SystemClock.sleep(25)
        }
    }

    private fun capture(view: View, context: Context, name: String, heightDp: Int) {
        val density = context.resources.displayMetrics.density
        val width = (320 * density).toInt()
        val height = (heightDp * density).toInt()
        view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, width, height)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        File(targetContext.cacheDir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }

}
