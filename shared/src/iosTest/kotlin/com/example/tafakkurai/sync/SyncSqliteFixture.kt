package com.example.tafakkurai.sync

import app.cash.sqldelight.driver.native.NativeSqliteDriver
import com.example.tafakkurai.db.TafakkurDb
import com.example.tafakkurai.db.createTafakkurDb
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CoroutineScope
import kotlinx.serialization.json.JsonObject

/** Production queries/triggers on real SQLite, with only network/time replaced. */
internal class SyncSqliteFixture(scope: CoroutineScope, transport: MockEngine = MockEngine { error("Unexpected transport") }) {
    val driver = NativeSqliteDriver(
        TafakkurDb.Schema, "account-sync-test", onConfiguration = { it.copy(inMemory = true) },
    )
    val db = createTafakkurDb(driver)
    var time = 1_000_000L
    val outbox = SyncOutbox(db)
    val client = HttpClient(transport) {
        defaultRequest {
            url("https://test.invalid/")
            contentType(ContentType.Application.Json)
        }
        install(ContentNegotiation) { json(syncJson) }
    }
    val engine = SyncEngine(driver, db, outbox, SyncApi(client), "{}", now = { time })
    val scheduler = SyncScheduler(engine, scope)

    init {
        // These tests exercise the dedicated immutable outbox without incidental preference
        // backfills. Sync policies are production SQL queries, rather than a replacement queue.
        for (table in SyncSchema.discover(driver)) {
            db.syncEventQueries.upsertPolicy(table.name, table.name, 0)
        }
    }

    fun record(id: String = EVENT_ID): Boolean = ActivityLog(
        db, now = { time }, localDate = { "2026-10-13" }, timezone = { "Asia/Tashkent" },
    ).record("gratitude", "gratitude_saved", JsonObject(emptyMap()), entityId = "entry", eventId = id)

    fun queuedIds(): List<String> = driver.rawQuery("SELECT id FROM syncEvent ORDER BY id", 1).map { it[0].orEmpty() }
    fun retryCount(): Long = driver.rawQuery("SELECT CAST(retryCount AS TEXT) FROM syncEvent", 1).single()[0]!!.toLong()
    fun capture(): String? = driver.rawQuery("SELECT CAST(capture AS TEXT) FROM syncSession WHERE id = 0", 1).single()[0]
    fun close() { scheduler.stop(); client.close(); driver.close() }

    companion object {
        const val EVENT_ID = "23456789-1234-4234-8234-123456789012"
    }
}
