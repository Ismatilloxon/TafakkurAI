package com.example.tafakkurai.surfaces

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.graphics.Color
import android.os.Build
import com.example.tafakkurai.R
import java.util.Locale

/** Android's native equivalent of ongoing activities. No foreground service or overlay is needed. */
internal object SurfaceNotifications {
    private const val CHANNEL = "tafakkur.sessions.v1"
    private const val TAG_PREFIX = "tafakkur.session."
    private const val NOTIFICATION_ID = 4100

    fun update(context: Context, snapshot: SurfaceSnapshot, now: Long) {
        val manager = context.getSystemService(NotificationManager::class.java)
        val localized = AndroidNativeSurfaces.localizedContext(context, snapshot.language)
        manager.createNotificationChannel(NotificationChannel(
            CHANNEL, localized.getString(R.string.surface_sessions_channel), NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = localized.getString(R.string.surface_sessions_description)
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            setShowBadge(false)
        })
        val sessions = if (snapshot.isCurrent(now)) snapshot.sessions.filter { it.isVisible(now) } else emptyList()
        val tags = sessions.map { TAG_PREFIX + it.id }.toSet()
        manager.activeNotifications.filter { it.tag?.startsWith(TAG_PREFIX) == true && it.tag !in tags }
            .forEach { manager.cancel(it.tag, it.id) }
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        if (!manager.areNotificationsEnabled()) return
        for (session in sessions) {
            val expiresAt = minOf(snapshot.validUntilMs, session.expiresAtMs ?: Long.MAX_VALUE)
            val openIntent = AndroidNativeSurfaces.openIntent(context, session.route)
            val icon = when (session.kind) {
                "focus" -> R.drawable.ic_surface_focus
                "break" -> R.drawable.ic_surface_break
                else -> R.drawable.ic_surface_notification
            }
            val subtitle = if (session.status == "paused" && session.kind in setOf("focus", "break")) {
                val seconds = session.remainingSeconds
                val locale = Locale.forLanguageTag(snapshot.language)
                val remaining = if (seconds >= 3_600) String.format(locale, "%d:%02d:%02d", seconds / 3_600, seconds / 60 % 60, seconds % 60)
                else String.format(locale, "%d:%02d", seconds / 60, seconds % 60)
                listOf(session.subtitle, localized.getString(R.string.surface_time_remaining, remaining))
                    .filter { it.isNotBlank() }.joinToString(" · ")
            } else session.subtitle
            val publicVersion = Notification.Builder(context, CHANNEL)
                .setSmallIcon(icon)
                .setContentTitle(localized.getString(R.string.app_name))
                .setContentText(localized.getString(R.string.surface_session_active))
                .setContentIntent(openIntent)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .build()
            val builder = Notification.Builder(context, CHANNEL)
                .setSmallIcon(icon)
                .setContentTitle(session.title)
                .setContentText(subtitle)
                .setStyle(Notification.BigTextStyle().bigText(subtitle))
                .setContentIntent(openIntent)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_PROGRESS)
                .setColor(Color.parseColor(accentFor(session.kind)))
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setPublicVersion(publicVersion)
                .setLocalOnly(true)
                .setAllowSystemGeneratedContextualActions(false)
            if (session.status == "running" && session.endsAtMs != null) {
                builder.setWhen(session.endsAtMs).setUsesChronometer(true).setChronometerCountDown(true)
                    .setTimeoutAfter((minOf(session.endsAtMs, expiresAt) - now).coerceAtLeast(1))
            } else {
                builder.setShowWhen(false)
                // Untimed/paused activities expire with the validated snapshot; never leave private
                // session data indefinitely on a lock screen after the source is no longer current.
                builder.setTimeoutAfter((expiresAt - now).coerceAtLeast(1))
            }
            if (session.total > 0) builder.setProgress(session.total, session.completed.coerceAtMost(session.total), false)
            for (action in session.actions.take(3)) {
                val drawable = when (action.symbol) {
                    "play" -> R.drawable.ic_surface_play
                    "pause" -> R.drawable.ic_surface_pause
                    "stop" -> R.drawable.ic_surface_stop
                    "plus" -> R.drawable.ic_surface_plus
                    else -> R.drawable.ic_surface_check
                }
                builder.addAction(Notification.Action.Builder(
                    Icon.createWithResource(context, drawable), action.title,
                    AndroidNativeSurfaces.commandIntent(context, action.command),
                ).build())
            }
            try {
                manager.notify(TAG_PREFIX + session.id, NOTIFICATION_ID, builder.build())
            } catch (_: SecurityException) {
                // Permission can be revoked between the check and notify; the in-app session continues.
                return
            }
        }
    }

    private fun accentFor(kind: String): String = when (kind) {
        "focus" -> "#2BC7B7"
        "break" -> "#5794F5"
        "prayer" -> "#EAB144"
        "dhikr", "adhkar" -> "#4FD181"
        "review" -> "#AD7DF2"
        else -> "#2BC7B7"
    }
}
