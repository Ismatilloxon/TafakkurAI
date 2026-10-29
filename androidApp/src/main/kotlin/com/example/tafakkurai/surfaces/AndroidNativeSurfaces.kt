package com.example.tafakkurai.surfaces

import android.app.Application
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Looper
import android.os.LocaleList
import android.widget.Toast
import com.example.tafakkurai.MainActivity
import com.example.tafakkurai.R
import com.example.tafakkurai.surfaces.domain.validatedSurfaceRoute
import org.json.JSONObject
import uz.tafakkur.network.SecureStore
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

/** Installs once in Application, including cold starts from widgets, alarms and notification actions. */
object AndroidNativeSurfaces {
    private const val SNAPSHOT_KEY = "native-surfaces.snapshot.v1"
    internal const val COMMAND_ACTION = "com.example.tafakkurai.surface.COMMAND"
    internal const val REFRESH_ACTION = "com.example.tafakkurai.surface.REFRESH"
    internal const val COMMAND_EXTRA = "surface.command"
    private lateinit var app: Application
    private lateinit var secureStore: SecureStore
    private var rawSnapshot: String? = null
    private var nextRefreshMs: Long? = null
    internal var snapshot: SurfaceSnapshot = SurfaceSnapshot()
        private set

    fun install(context: Application) {
        check(Looper.myLooper() == Looper.getMainLooper())
        if (::app.isInitialized) return
        app = context
        secureStore = SecureStore(app)
        // Cache is encrypted, excluded from backup, and never trusted for commands.
        rawSnapshot = runCatching { secureStore.get(SNAPSHOT_KEY) }.getOrNull()
        snapshot = SurfaceSnapshot.decode(rawSnapshot)
        NativeSurfaceBridge.installPublisher { json ->
            check(Looper.myLooper() == Looper.getMainLooper())
            val next = SurfaceSnapshot.decode(json)
            snapshot = next
            if (rawSnapshot != json) {
                rawSnapshot = json
                // A signed-out payload contains no personal data and overwrites the old account cache.
                runCatching { secureStore.put(SNAPSHOT_KEY, if (next.signedIn) json else null) }
            }
            render()
        }
    }

    fun refresh() {
        check(Looper.myLooper() == Looper.getMainLooper())
        NativeSurfaceBridge.refresh()
        // Also expire a cache if reconciliation has nothing new to publish.
        render()
    }

    internal fun render() {
        if (!::app.isInitialized) return
        val now = System.currentTimeMillis()
        SurfaceWidgetRenderer.updateAll(app, snapshot, now)
        SurfaceNotifications.update(app, snapshot, now)
        scheduleRefresh(now)
    }

    internal fun execute(command: String): Boolean {
        check(Looper.myLooper() == Looper.getMainLooper())
        return command.length <= 16_384 &&
            runCatching { NativeSurfaceBridge.handleCommand(command) }.getOrDefault(false)
    }

    internal fun localizedContext(context: Context, language: String = snapshot.language): Context {
        val config = Configuration(context.resources.configuration)
        config.setLocales(LocaleList(Locale.forLanguageTag(language)))
        return context.createConfigurationContext(config)
    }

    internal fun openIntent(context: Context, route: String): PendingIntent {
        val safeRoute = validatedSurfaceRoute(route)?.ifBlank { "today" } ?: "today"
        val uri = Uri.Builder().scheme("tafakkur").authority("surface")
            .appendPath(safeRoute).build()
        return PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).setAction(Intent.ACTION_VIEW).setData(uri)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    internal fun commandIntent(context: Context, command: String): PendingIntent {
        // Intent identity is the immutable command ID, preventing one control replacing another.
        val id = runCatching { JSONObject(command).getString("id") }.getOrDefault(command.hashCode().toString())
        return PendingIntent.getBroadcast(
            context, 0,
            Intent(context, SurfaceCommandReceiver::class.java).setAction(COMMAND_ACTION)
                .setData(Uri.Builder().scheme("tafakkur-command").authority("action").appendPath(id).build())
                .putExtra(COMMAND_EXTRA, command).addFlags(Intent.FLAG_RECEIVER_FOREGROUND),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun scheduleRefresh(now: Long) {
        val alarm = app.getSystemService(AlarmManager::class.java)
        val pending = PendingIntent.getBroadcast(
            app, 0,
            Intent(app, SurfaceRefreshReceiver::class.java).setAction(REFRESH_ACTION),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (!snapshot.signedIn || (!SurfaceWidgetRenderer.hasWidgets(app) && snapshot.sessions.isEmpty())) {
            alarm.cancel(pending)
            nextRefreshMs = null
            return
        }
        val midnight = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault())
            .toLocalDate().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val next = (listOf(midnight, snapshot.validUntilMs) + snapshot.cards.flatMap { it.updates }.map { it.atMs } +
            snapshot.sessions.mapNotNull { it.expiresAtMs } +
            snapshot.sessions.filter { it.status == "running" }.mapNotNull { it.endsAtMs })
            .filter { it > now }.minOrNull() ?: midnight
        if (nextRefreshMs == next) return
        nextRefreshMs = next
        // No exact-alarm permission or persistent timer service. The OS renders the live clock.
        // Reconciliation can be deferred in Doze; source timestamps still determine completion.
        alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pending)
    }
}

class SurfaceCommandReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != AndroidNativeSurfaces.COMMAND_ACTION) return
        val command = intent.getStringExtra(AndroidNativeSurfaces.COMMAND_EXTRA) ?: return
        if (!AndroidNativeSurfaces.execute(command)) {
            Toast.makeText(
                context, AndroidNativeSurfaces.localizedContext(context).getString(R.string.surface_action_failed),
                Toast.LENGTH_SHORT,
            ).show()
        }
        AndroidNativeSurfaces.refresh()
    }
}

class SurfaceRefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action in setOf(
                AndroidNativeSurfaces.REFRESH_ACTION, Intent.ACTION_DATE_CHANGED, Intent.ACTION_TIME_CHANGED,
                Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
                Intent.ACTION_LOCALE_CHANGED,
            )) AndroidNativeSurfaces.refresh()
    }
}
