package com.example.tafakkurai.onboarding

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import uz.tafakkur.core.feedback.AppError
import uz.tafakkur.core.feedback.CallInfo
import uz.tafakkur.core.feedback.DefaultLoadingController
import uz.tafakkur.core.feedback.DefaultNetworkErrorMapper
import uz.tafakkur.core.feedback.DefaultSnackbarController
import uz.tafakkur.core.feedback.NetworkExecutor
import uz.tafakkur.core.feedback.NetworkLogger
import uz.tafakkur.data.remote.AuthApi
import uz.tafakkur.data.repository.AuthRepositoryImpl
import uz.tafakkur.domain.model.AuthProvider as DomainAuthProvider
import uz.tafakkur.network.ApiConfig
import uz.tafakkur.network.BackendReadiness
import uz.tafakkur.network.InMemoryTokenProvider
import uz.tafakkur.network.createHttpClient
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AuthRepositoryActivationTest {
    @Test
    fun everyAuthResponseReturnsInactiveCredentialsUntilAccountPreparation() = runTest {
        for (previousAccess in listOf(null, "old-access")) {
            val tokens = InMemoryTokenProvider().apply { previousAccess?.let { update(it, "old-refresh") } }
            var requests = 0
            var appleCodeForwarded = false
            val client = createHttpClient(MockEngine { request ->
                requests++
                assertNull(request.headers[HttpHeaders.Authorization], "Public login must not use the old bearer")
                val requestBody = (request.body as? OutgoingContent.ByteArrayContent)?.bytes()?.decodeToString().orEmpty()
                if (requestBody.contains("apple")) {
                    appleCodeForwarded = requestBody.contains("\"authorization_code\":\"apple-code\"")
                }
                val body = if (request.url.encodedPath.endsWith("google/poll")) {
                    """{"status":"approved","session":$SESSION}"""
                } else SESSION
                respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
            }, ApiConfig("https://test.invalid/"), tokens)
            try {
                val repository = AuthRepositoryImpl(AuthApi(client), tokens, NetworkExecutor(
                    DefaultLoadingController(backgroundScope), DefaultSnackbarController(backgroundScope),
                    DefaultNetworkErrorMapper(), object : NetworkLogger {
                        override fun logFailure(call: CallInfo, error: AppError, cause: Throwable) = Unit
                    }, object : BackendReadiness { override suspend fun awaitReady() = Unit },
                ))
                val sessions = listOf(
                    repository.signIn(DomainAuthProvider.Phone("challenge", "123456")),
                    repository.signIn(DomainAuthProvider.Apple("apple-id-token", "apple-code")),
                    repository.verifyTelegramCode("123456"),
                    repository.pollGoogleLogin("state")!!,
                )
                sessions.forEach {
                    assertEquals("new-owner", it.user.uid)
                    assertEquals("new-access", it.accessToken)
                    assertEquals("new-refresh", it.refreshToken)
                }
                assertEquals(previousAccess, tokens.accessToken())
                assertEquals(if (previousAccess == null) null else "old-refresh", tokens.refreshToken())
                assertEquals(4, requests)
                assertTrue(appleCodeForwarded)
            } finally { client.close() }
        }
    }

    private companion object {
        const val SESSION = """{"access_token":"new-access","refresh_token":"new-refresh","token_type":"Bearer","expires_in":900,"needs_onboarding":false,"user":{"uid":"new-owner","display_name":"Owner","provider":"telegram","handle":"","language_tag":"uz-Latn","madhab":"hanafi","calc_method":"uzbekistan","onboarding_complete":true}}"""
    }
}
