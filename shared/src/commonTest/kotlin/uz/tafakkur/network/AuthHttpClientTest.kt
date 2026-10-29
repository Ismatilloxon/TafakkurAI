package uz.tafakkur.network

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class AuthHttpClientTest {
    @Test
    fun logout_sends_bearer_on_first_request_but_public_login_does_not() = runTest {
        val tokens = InMemoryTokenProvider().apply { update("access", "refresh") }
        var requests = 0
        val engine = MockEngine { request ->
            requests++
            if (request.url.encodedPath == "/v1/auth/logout") {
                assertEquals("Bearer access", request.headers[HttpHeaders.Authorization])
            } else {
                assertNull(request.headers[HttpHeaders.Authorization])
            }
            respond("{}", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        val client = createHttpClient(engine, ApiConfig("https://test.invalid/"), tokens)
        try {
            client.post("v1/auth/logout")
            client.post("v1/auth/session")
            assertEquals(2, requests)
        } finally { client.close() }
    }

    @Test
    fun refresh_outage_retains_credentials_while_explicit_rejection_clears_them() = runTest {
        for (refreshStatus in listOf(HttpStatusCode.ServiceUnavailable, HttpStatusCode.Unauthorized)) {
            val tokens = InMemoryTokenProvider().apply { update("expired-access", "refresh") }
            var refreshes = 0
            val engine = MockEngine { request ->
                val status = if (request.url.encodedPath == "/v1/auth/refresh") {
                    refreshes++
                    refreshStatus
                } else HttpStatusCode.Unauthorized
                respond(
                    """{"error":{"code":"unavailable","message":"test"}}""",
                    status,
                    headersOf(HttpHeaders.ContentType to listOf("application/json"), HttpHeaders.WWWAuthenticate to listOf("Bearer")),
                )
            }
            val client = createHttpClient(engine, ApiConfig("https://test.invalid/"), tokens)
            try {
                assertFailsWith<ApiException> { client.get("v1/me") }
                assertEquals(1, refreshes)
                if (refreshStatus == HttpStatusCode.ServiceUnavailable) {
                    assertEquals("expired-access", tokens.accessToken())
                    assertEquals("refresh", tokens.refreshToken())
                } else {
                    assertNull(tokens.accessToken())
                    assertNull(tokens.refreshToken())
                }
            } finally { client.close() }
        }
    }

    @Test
    fun unauthorized_after_successful_refresh_signs_out() = runTest {
        val tokens = InMemoryTokenProvider().apply { update("expired-access", "refresh") }
        var refreshes = 0
        val engine = MockEngine { request ->
            if (request.url.encodedPath == "/v1/auth/refresh") {
                refreshes++
                respond(
                    """{"access_token":"fresh-access","token_type":"Bearer","expires_in":900}""",
                    HttpStatusCode.OK,
                    headersOf(HttpHeaders.ContentType, "application/json"),
                )
            } else {
                respond(
                    """{"error":{"code":"unauthorized","message":"revoked"}}""",
                    HttpStatusCode.Unauthorized,
                    headersOf(HttpHeaders.ContentType to listOf("application/json"), HttpHeaders.WWWAuthenticate to listOf("Bearer")),
                )
            }
        }
        val client = createHttpClient(engine, ApiConfig("https://test.invalid/"), tokens)
        try {
            val failure = assertFailsWith<ApiException> { client.get("v1/me") }
            assertEquals(401, failure.status)
            assertEquals(1, refreshes)
            assertNull(tokens.accessToken())
            assertNull(tokens.refreshToken())
            assertEquals(AuthSessionState.SIGNED_OUT, tokens.sessionState.value)
        } finally { client.close() }
    }

    @Test
    fun rejected_public_sign_in_keeps_existing_session() = runTest {
        val tokens = InMemoryTokenProvider().apply { update("access", "refresh") }
        val engine = MockEngine {
            respond(
                """{"error":{"code":"unauthorized","message":"bad credentials"}}""",
                HttpStatusCode.Unauthorized,
                headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val client = createHttpClient(engine, ApiConfig("https://test.invalid/"), tokens)
        try {
            assertFailsWith<ApiException> { client.post("v1/auth/telegram") }
            assertEquals("access", tokens.accessToken())
            assertEquals(AuthSessionState.AUTHENTICATED, tokens.sessionState.value)
        } finally { client.close() }
    }
}
