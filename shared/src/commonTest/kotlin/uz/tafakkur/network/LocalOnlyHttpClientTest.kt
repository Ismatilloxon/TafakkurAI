package uz.tafakkur.network

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.get
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class LocalOnlyHttpClientTest {
    @Test fun localOnlyPolicyBlocksTransportEvenWithAnOldSession() = runTest {
        var requests = 0
        val engine = MockEngine { requests++; respond("{}") }
        val tokens = InMemoryTokenProvider().apply { update("old-access", "old-refresh") }
        val client = createHttpClient(engine, ApiConfig("https://example.invalid/", backendEnabled = false), tokens)
        try {
            assertFailsWith<BackendDisabledException> { client.get("v1/me") }
            assertEquals(0, requests)
        } finally { client.close() }
    }
}
