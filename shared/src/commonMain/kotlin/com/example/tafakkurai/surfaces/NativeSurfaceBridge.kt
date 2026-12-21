package com.example.tafakkurai.surfaces

import androidx.compose.runtime.snapshotFlow
import com.example.tafakkurai.AppPrefs
import com.example.tafakkurai.LocalOnlyMode
import com.example.tafakkurai.db.TafakkurDb
import com.example.tafakkurai.flashcards.epochMillis
import com.example.tafakkurai.i18n.LanguageStore
import com.example.tafakkurai.onboarding.PrefOnboardingGate
import com.example.tafakkurai.onboarding.data.cachedAccountMatchesSession
import com.example.tafakkurai.prayer.deviceDateKey
import com.example.tafakkurai.prayer.deviceTimeZoneId
import com.example.tafakkurai.spiritual.PrefPersistence
import com.example.tafakkurai.surfaces.data.SurfaceCommandHandler
import com.example.tafakkurai.surfaces.data.SurfaceSnapshotFactory
import com.example.tafakkurai.surfaces.domain.*
import com.example.tafakkurai.surfaces.session.SurfaceSessionRepository
import com.example.tafakkurai.sync.ActivityLog
import com.example.tafakkurai.sync.SyncEngine
import io.ktor.http.decodeURLPart
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.koin.core.Koin
import org.koin.mp.KoinPlatform
import uz.tafakkur.network.TokenProvider

/** Native host boundary. Install and invoke on the main thread after platform bootstrap. */
object NativeSurfaceBridge {
    private val json = Json { ignoreUnknownKeys = false; encodeDefaults = true }
    private val mutableSnapshot = MutableStateFlow(NativeSurfaceSnapshot())
    val snapshots: StateFlow<NativeSurfaceSnapshot> = mutableSnapshot.asStateFlow()
    private val mutableRoute = MutableStateFlow<String?>(null)
    val routes: StateFlow<String?> = mutableRoute.asStateFlow()
    private var publisher: ((String) -> Unit)? = null
    private var runtime: SurfaceRuntime? = null

    fun installPublisher(publisher: (String) -> Unit) {
        this.publisher = publisher
        refresh()
    }

    fun snapshotJson(): String { refresh(); return json.encodeToString(mutableSnapshot.value) }

    fun refresh() {
        val koin = KoinPlatform.getKoinOrNull() ?: return publish(NativeSurfaceSnapshot())
        if (runtime?.koin !== koin) { runtime?.close(); runtime = SurfaceRuntime(koin, ::publish).also { it.start() } }
        runtime?.refresh()
    }

    /** Returns only after the durable transaction and its ActivityEvent/outbox append finish. */
    fun handleCommand(commandJson: String): Boolean {
        if (commandJson.length > 4096) return false
        val command = runCatching { json.decodeFromString<SurfaceCommand>(commandJson) }.getOrNull() ?: return false
        refresh()
        val accepted = runtime?.execute(command) ?: false
        refresh()
        return accepted
    }

    fun openUrl(url: String) {
        val prefix = "tafakkur://surface/"
        if (!url.startsWith(prefix) || url.length > 1024 || '?' in url || '#' in url) return
        val route = runCatching { url.removePrefix(prefix).decodeURLPart() }.getOrNull()?.let(::validatedSurfaceRoute) ?: return
        mutableRoute.value = route
    }
    fun consumeRoute() { mutableRoute.value = null }
    fun showPrivateDetails(): Boolean = runtime?.privateDetails() ?: false
    fun setPrivateDetails(show: Boolean) { runtime?.setPrivateDetails(show); refresh() }
    fun hijriAdjustmentDays(): Int = runtime?.hijriAdjustment() ?: 0
    fun setHijriAdjustmentDays(days: Int) { runtime?.setHijriAdjustment(days); refresh() }

    private fun publish(snapshot: NativeSurfaceSnapshot) {
        mutableSnapshot.value = snapshot
        publisher?.invoke(json.encodeToString(snapshot))
    }
}

/** Observes existing immutable activities and feature state without a second product store. */
private class SurfaceRuntime(val koin: Koin, private val publish: (NativeSurfaceSnapshot) -> Unit) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val factory = SurfaceSnapshotFactory(koin)
    private val handler = SurfaceCommandHandler(koin, factory)
    private var busy = false
    private var date = ""
    private var attachedOwner = ""
    private var deadlineJob: Job? = null
    private var deadlineAt = 0L
    private inline fun <reified T : Any> get(): T = koin.get()

    private fun owner(): String {
        val prefs = get<PrefPersistence>()
        val user = prefs.get(AppPrefs.USER_ID).orEmpty()
        val tokens = get<TokenProvider>()
        if (tokens.hasPendingAccountDeletion()) return ""
        return if (LocalOnlyMode.enabled) user.takeIf { PrefOnboardingGate(prefs).completed }.orEmpty()
        else user.takeIf { cachedAccountMatchesSession(it, tokens.accessToken()) }.orEmpty()
    }

    fun start() {
        scope.launch { get<TokenProvider>().sessionState.collect { refresh() } }
        scope.launch { get<ActivityLog>().events.collect {
            if (owner().isNotBlank()) get<com.example.tafakkurai.integration.ActivityIntegrationCoordinator>().reconcile()
            refresh()
        } }
        scope.launch { get<SurfaceSessionRepository>().sessions.collect { refresh() } }
        scope.launch { get<SyncEngine>().remoteChanges.collect { refresh() } }
        scope.launch {
            snapshotFlow { factory.build(owner(), epochMillis()).cards to get<LanguageStore>().current }
                .collect { refresh() }
        }
    }

    fun refresh() {
        if (busy) return
        busy = true
        try {
            val user = owner()
            if (user.isNotEmpty() && attachedOwner != user) {
                get<SyncEngine>().attach(user, deviceTimeZoneId())
                attachedOwner = user
            }
            if (user.isBlank()) attachedOwner = ""
            val currentDate = deviceDateKey()
            if (currentDate != date) {
                get<com.example.tafakkurai.prayer.PrayerMarkStore>().refresh()
                get<com.example.tafakkurai.dhikr.DhikrStore>().reload()
                get<com.example.tafakkurai.adhkar.AdhkarStore>().reload()
                date = currentDate
            }
            get<SurfaceSessionRepository>().refresh()
            val now = epochMillis()
            val snapshot = factory.build(user, now)
            publish(snapshot)
            if (user.isNotBlank()) {
                val deadline = (get<SurfaceSessionRepository>().sessions.value.filter { it.isActive }.map {
                    minOf(it.endsAtMs ?: it.expiresAtMs, it.expiresAtMs)
                } + snapshot.cards.flatMap { card -> card.updates.map { it.atMs } }.filter { it > now } +
                    com.example.tafakkurai.surfaces.session.surfaceSessionDayTime(1, 0)).minOrNull()!!
                if (deadline != deadlineAt) {
                    deadlineAt = deadline
                    deadlineJob?.cancel()
                    deadlineJob = scope.launch { delay((deadline - epochMillis()).coerceAtLeast(1)); deadlineAt = 0; refresh() }
                }
            } else { deadlineJob?.cancel(); deadlineAt = 0 }
        } catch (_: Exception) {
            // Do not retain a previous user's private snapshot when identity/storage fails.
            publish(NativeSurfaceSnapshot(generatedAtMs = epochMillis()))
        } finally { busy = false }
    }

    fun execute(command: SurfaceCommand): Boolean = handler.execute(command, owner(), deviceDateKey(), epochMillis())
    fun privateDetails(): Boolean = owner().takeIf { it.isNotBlank() }?.let(factory::showPrivateDetails) ?: false
    fun setPrivateDetails(show: Boolean) { owner().takeIf { it.isNotBlank() }?.let { factory.setPrivateDetails(it, show) } }
    fun hijriAdjustment(): Int = factory.hijriAdjustmentDays()
    fun setHijriAdjustment(days: Int) { factory.setHijriAdjustmentDays(days) }
    fun close() { scope.cancel() }
}
