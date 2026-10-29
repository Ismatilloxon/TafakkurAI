package com.example.tafakkurai.onboarding

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import com.example.tafakkurai.onboarding.domain.AccountReplacementRequiresConfirmation
import uz.tafakkur.core.feedback.AppError
import uz.tafakkur.core.feedback.AppErrorType
import uz.tafakkur.core.feedback.AppException
import kotlin.test.*

@OptIn(ExperimentalCoroutinesApi::class)
class TelegramLoginViewModelTest {
    private val bot = TelegramBotInfo("test_bot", "https://t.me/test_bot?start=login", 6)
    @BeforeTest fun setUp() { Dispatchers.setMain(StandardTestDispatcher()) }
    @AfterTest fun tearDown() { Dispatchers.resetMain() }

    @Test fun unavailableBotStopsLoadingAndCanRetry() = runTest {
        var calls = 0
        val vm = TelegramLoginViewModel(
            { if (++calls == 1) throw unavailable() else bot }, { true },
        )
        advanceUntilIdle()
        assertFalse(vm.state.loading)
        assertNull(vm.state.bot)
        assertEquals("telegram.unavailable", vm.state.errorKey)
        vm.changeCode("123456")
        assertEquals("", vm.state.code)
        vm.retryBot()
        advanceUntilIdle()
        assertEquals(bot, vm.state.bot)
        assertNull(vm.state.errorKey)
    }

    @Test fun completeCodeIsSubmittedOnceAndSuccessClearsCredential() = runTest {
        val done = CompletableDeferred<Boolean>()
        val submitted = mutableListOf<String>()
        val vm = TelegramLoginViewModel({ bot }) { submitted += it; done.await() }
        advanceUntilIdle()
        vm.changeCode("12345")
        assertTrue(submitted.isEmpty())
        vm.changeCode("123456")
        vm.submit()
        runCurrent()
        assertEquals(listOf("123456"), submitted)
        assertTrue(vm.state.checking)
        done.complete(true)
        advanceUntilIdle()
        assertTrue(vm.state.authenticated)
        assertFalse(vm.state.checking)
        assertEquals("", vm.state.code)
        vm.changeCode("123456")
        vm.submit()
        advanceUntilIdle()
        assertEquals(1, submitted.size)
    }

    @Test fun outagePreservesCodeForRetryInsteadOfReportingInvalidCode() = runTest {
        var attempts = 0
        val vm = TelegramLoginViewModel({ bot }) {
            if (++attempts == 1) throw unavailable()
            true
        }
        advanceUntilIdle()
        vm.changeCode("123456")
        advanceUntilIdle()
        assertEquals("telegram.unavailable", vm.state.errorKey)
        assertEquals("123456", vm.state.code)
        assertFalse(vm.state.checking)
        vm.submit()
        advanceUntilIdle()
        assertTrue(vm.state.authenticated)
    }

    @Test fun rejectedCodeClearsFieldAndAllowsAnotherCode() = runTest {
        val vm = TelegramLoginViewModel({ bot }) { it == "654321" }
        advanceUntilIdle()
        vm.changeCode("123456")
        advanceUntilIdle()
        assertEquals("telegram.invalid_code", vm.state.errorKey)
        assertEquals("", vm.state.code)
        vm.changeCode("654321")
        advanceUntilIdle()
        assertTrue(vm.state.authenticated)
    }

    @Test fun cancellationDoesNotBecomeInvalidCodeOrLeaveSpinner() = runTest {
        val vm = TelegramLoginViewModel({ bot }) { throw kotlinx.coroutines.CancellationException() }
        advanceUntilIdle()
        vm.changeCode("123456")
        advanceUntilIdle()
        assertFalse(vm.state.checking)
        assertNull(vm.state.errorKey)
        assertFalse(vm.state.authenticated)
    }

    @Test fun accountReplacementWaitsForParentConsentAndCancellationAllowsAnotherCode() = runTest {
        var verifications = 0
        val vm = TelegramLoginViewModel({ bot }) {
            if (++verifications == 1) throw AccountReplacementRequiresConfirmation()
            true
        }
        advanceUntilIdle()
        vm.changeCode("123456")
        advanceUntilIdle()
        assertTrue(vm.state.accountReplacementRequired)
        assertFalse(vm.state.authenticated)
        assertFalse(vm.state.checking)
        assertNull(vm.state.errorKey)
        assertEquals("", vm.state.code)
        vm.changeCode("654321")
        vm.submit()
        advanceUntilIdle()
        assertEquals(1, verifications)
        vm.acknowledgeAccountReplacement()
        vm.changeCode("654321")
        advanceUntilIdle()
        assertTrue(vm.state.authenticated)
        assertEquals(2, verifications)
    }

    private fun unavailable() = AppException(AppError(
        type = AppErrorType.SERVER, messageKey = AppError.KEY_SERVER, status = 503,
    ))
}
