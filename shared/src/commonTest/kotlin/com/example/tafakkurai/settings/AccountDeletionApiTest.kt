package com.example.tafakkurai.settings

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.*
import io.ktor.http.content.TextContent
import kotlinx.coroutines.test.runTest
import uz.tafakkur.data.remote.UserApi
import uz.tafakkur.network.*
import kotlin.test.*

class AccountDeletionApiTest {
    @Test fun deleteAndPollKeepExplicitOriginalAuthorizationAndKeyAfterTokenRotation() = runTest {
        var calls = 0
        val tokens = InMemoryTokenProvider().apply { update("rotated", "refresh") }
        val client = createHttpClient(MockEngine { request ->
            calls++
            assertEquals("Bearer original", request.headers[HttpHeaders.Authorization])
            assertEquals(KEY, request.headers["Idempotency-Key"])
            if (request.method == HttpMethod.Delete) {
                assertEquals("/v1/me", request.url.encodedPath)
                assertContains((request.body as TextContent).text, "\"confirmation\":\"DELETE\"")
            } else if (request.url.encodedPath == "/v1/me/deletion/cancel") {
                assertEquals(HttpMethod.Post, request.method)
                assertContains((request.body as TextContent).text, "\"confirmation\":\"CANCEL\"")
            } else {
                assertEquals(HttpMethod.Get, request.method)
                assertEquals("/v1/me/deletion", request.url.encodedPath)
            }
            respond(RECEIPT, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }, ApiConfig("https://test.invalid/"), tokens)
        try {
            val api = UserApi(client)
            assertEquals("pending_external_cleanup", api.deleteAccount("original", KEY).status)
            tokens.clear()
            assertEquals(KEY, api.accountDeletionReceipt("original", KEY).requestId)
            assertEquals(KEY, api.cancelAccountDeletion("original", KEY).requestId)
            assertEquals(3, calls)
        } finally { client.close() }
    }

    @Test fun rejectedRecoveryCredentialDoesNotRefreshOrSendAnotherMutation() = runTest {
        var calls = 0
        val tokens = InMemoryTokenProvider().apply { update("rotated", "refresh") }
        val client = createHttpClient(MockEngine { request ->
            calls++
            assertEquals("/v1/me/deletion", request.url.encodedPath)
            assertEquals("Bearer original", request.headers[HttpHeaders.Authorization])
            respond("""{"error":{"code":"unauthorized","message":"unauthorized"}}""", HttpStatusCode.Unauthorized,
                headersOf(HttpHeaders.ContentType to listOf("application/json"), HttpHeaders.WWWAuthenticate to listOf("Bearer")))
        }, ApiConfig("https://test.invalid/"), tokens)
        try {
            assertFailsWith<ApiException> { UserApi(client).accountDeletionReceipt("original", KEY) }
            assertEquals(1, calls)
            assertEquals("rotated", tokens.accessToken())
        } finally { client.close() }
    }

    companion object {
        const val KEY = "6e9d6a5f-2222-4f31-8ad9-22ef03e2c843"
        const val RECEIPT = """{"status":"pending_external_cleanup","request_id":"6e9d6a5f-2222-4f31-8ad9-22ef03e2c843","deleted_at":"2026-10-13T07:00:00Z","apple_revocation_required":false}"""
    }
}
