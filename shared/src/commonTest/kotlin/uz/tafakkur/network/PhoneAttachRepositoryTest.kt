package uz.tafakkur.network

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import uz.tafakkur.core.feedback.AppError
import uz.tafakkur.core.feedback.AppException
import uz.tafakkur.core.feedback.CallInfo
import uz.tafakkur.core.feedback.DefaultNetworkErrorMapper
import uz.tafakkur.core.feedback.LoadingController
import uz.tafakkur.core.feedback.NetworkExecutor
import uz.tafakkur.core.feedback.NetworkLogger
import uz.tafakkur.core.feedback.SnackbarController
import uz.tafakkur.core.feedback.SnackbarMessage
import uz.tafakkur.core.feedback.SnackbarType
import uz.tafakkur.data.remote.UserApi
import uz.tafakkur.data.repository.UserRepositoryImpl
import uz.tafakkur.domain.model.PhoneVerificationUnavailable
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PhoneAttachRepositoryTest {
    @Test
    fun unavailableSmsBecomesDomainFailureWithoutGlobalToastOrMutationRetry() = runTest {
        val fixture = Fixture(HttpStatusCode.ServiceUnavailable, errorBody("unavailable"))
        try {
            assertFailsWith<PhoneVerificationUnavailable> { fixture.repository.startPhoneAttach(PHONE) }

            assertEquals(1, fixture.requests)
            assertEquals(503, fixture.failures.single().status)
            assertEquals("unavailable", fixture.failures.single().code)
            fixture.assertFeedbackReleased()
        } finally {
            fixture.client.close()
        }
    }

    @Test
    fun rateLimitKeepsItsMappedErrorAndDoesNotShowGlobalToast() = runTest {
        val fixture = Fixture(HttpStatusCode.TooManyRequests, errorBody("rate_limited"))
        try {
            val failure = assertFailsWith<AppException> { fixture.repository.startPhoneAttach(PHONE) }

            assertEquals(429, failure.error.status)
            assertEquals("rate_limited", failure.error.code)
            assertEquals(AppError.KEY_RATE_LIMITED, failure.error.messageKey)
            assertEquals(1, fixture.requests)
            fixture.assertFeedbackReleased()
        } finally {
            fixture.client.close()
        }
    }

    @Test
    fun unrelatedServiceFailureIsNotMistakenForUnavailableSms() = runTest {
        val fixture = Fixture(HttpStatusCode.ServiceUnavailable, errorBody("upstream_timeout"))
        try {
            val failure = assertFailsWith<AppException> { fixture.repository.startPhoneAttach(PHONE) }

            assertEquals(503, failure.error.status)
            assertEquals("upstream_timeout", failure.error.code)
            assertEquals(AppError.KEY_SERVER, failure.error.messageKey)
            fixture.assertFeedbackReleased()
        } finally {
            fixture.client.close()
        }
    }

    @Test
    fun successfulSmsRequestReturnsActualChallengeWithoutGlobalToast() = runTest {
        val fixture = Fixture(HttpStatusCode.OK, """{"verification_id":"actual-challenge"}""")
        try {
            assertEquals("actual-challenge", fixture.repository.startPhoneAttach(PHONE))

            assertEquals(1, fixture.requests)
            assertTrue(fixture.failures.isEmpty())
            fixture.assertFeedbackReleased()
        } finally {
            fixture.client.close()
        }
    }

    private class Fixture(status: HttpStatusCode, body: String) {
        var requests = 0
        val failures = mutableListOf<AppError>()
        private val loading = FakeLoadingController()
        private val snackbar = RecordingSnackbarController()
        val client = createHttpClient(
            MockEngine { request ->
                requests++
                assertEquals(HttpMethod.Post, request.method)
                assertEquals("/v1/me/phone/start", request.url.encodedPath)
                assertEquals("Bearer test-access", request.headers[HttpHeaders.Authorization])
                respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
            },
            ApiConfig("https://test.invalid/"),
            InMemoryTokenProvider().apply { update("test-access", "test-refresh") },
        )
        val repository = UserRepositoryImpl(
            UserApi(client),
            NetworkExecutor(
                loading = loading,
                snackbar = snackbar,
                mapper = DefaultNetworkErrorMapper(),
                logger = object : NetworkLogger {
                    override fun logFailure(call: CallInfo, error: AppError, cause: Throwable) {
                        failures += error
                    }
                },
                readiness = object : BackendReadiness {
                    override suspend fun awaitReady() = Unit
                },
            ),
        )

        fun assertFeedbackReleased() {
            assertTrue(snackbar.messages.isEmpty())
            assertNull(snackbar.current.value)
            assertEquals(0, loading.inFlight.value)
            assertFalse(loading.active.value)
        }
    }

    private class FakeLoadingController : LoadingController {
        override val inFlight = MutableStateFlow(0)
        override val active = MutableStateFlow(false)
        override fun begin() {
            inFlight.value++
            active.value = true
        }
        override fun end() {
            inFlight.value--
            active.value = inFlight.value > 0
        }
    }

    private class RecordingSnackbarController : SnackbarController {
        override val current = MutableStateFlow<SnackbarMessage?>(null)
        val messages = mutableListOf<SnackbarMessage>()
        override fun show(type: SnackbarType, textKey: String?, text: String?, durationMs: Long) {
            val message = SnackbarMessage(messages.size.toLong(), type, textKey, text, durationMs)
            messages += message
            current.value = message
        }
        override fun dismiss(id: Long) {
            current.value = null
        }
    }

    private companion object {
        const val PHONE = "+998901234567"
        fun errorBody(code: String) = """{"error":{"code":"$code","message":"Test failure"}}"""
    }
}
