package com.example.tafakkurai.profile

import com.example.tafakkurai.profile.domain.ProfilePhotoRepository
import com.example.tafakkurai.profile.domain.ProfilePhotoUploadResult
import com.example.tafakkurai.vm.ContactStep
import com.example.tafakkurai.vm.ProfileViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import uz.tafakkur.core.feedback.AppError
import uz.tafakkur.core.feedback.AppErrorType
import uz.tafakkur.core.feedback.AppException
import uz.tafakkur.domain.model.Gamification
import uz.tafakkur.domain.model.Me
import uz.tafakkur.domain.model.PhoneVerificationUnavailable
import uz.tafakkur.domain.model.UserProfile
import uz.tafakkur.domain.repository.UserRepository
import uz.tafakkur.domain.usecase.GetMeUseCase
import uz.tafakkur.domain.usecase.SetEmailUseCase
import uz.tafakkur.domain.usecase.StartPhoneAttachUseCase
import uz.tafakkur.domain.usecase.VerifyPhoneAttachUseCase
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModelTest {
    @BeforeTest
    fun setUpDispatcher() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    @AfterTest
    fun resetDispatcher() {
        Dispatchers.resetMain()
    }

    @Test
    fun unavailableSmsKeepsNumberEntryAndAllowsSuccessfulRetry() = runTest {
        val repository = FakeUserRepository().apply { startFailure = PhoneVerificationUnavailable() }
        val viewModel = viewModel(repository)
        advanceUntilIdle()

        viewModel.sendPhoneCode("  $PHONE  ")
        advanceUntilIdle()

        assertEquals(ContactStep.IDLE, viewModel.contactStep)
        assertEquals("profile.contact.sms_unavailable", viewModel.contactError)
        assertFalse(viewModel.contactBusy)
        assertNull(viewModel.user?.phone)
        assertEquals(listOf(PHONE), repository.requestedPhones)

        repository.startFailure = null
        viewModel.sendPhoneCode(PHONE)
        advanceUntilIdle()

        assertEquals(ContactStep.CODE_SENT, viewModel.contactStep)
        assertNull(viewModel.contactError)
        assertFalse(viewModel.contactBusy)
        assertEquals(listOf(PHONE, PHONE), repository.requestedPhones)

        viewModel.verifyPhoneCode("  123456  ")
        advanceUntilIdle()

        assertEquals(ContactStep.DONE, viewModel.contactStep)
        assertEquals(PHONE, viewModel.user?.phone)
        assertEquals(listOf(VERIFICATION_ID to "123456"), repository.verifications)
        assertFalse(viewModel.contactBusy)
    }

    @Test
    fun mappedFailureUsesLocalizedKeyInsteadOfServerText() = runTest {
        val repository = FakeUserRepository().apply {
            startFailure = AppException(
                AppError(
                    type = AppErrorType.RATE_LIMITED,
                    messageKey = AppError.KEY_RATE_LIMITED,
                    overrideMessage = "Raw provider diagnostic must not become UI text",
                ),
            )
        }
        val viewModel = viewModel(repository)
        advanceUntilIdle()

        viewModel.sendPhoneCode(PHONE)
        advanceUntilIdle()

        assertEquals(AppError.KEY_RATE_LIMITED, viewModel.contactError)
        assertEquals(ContactStep.IDLE, viewModel.contactStep)
        assertFalse(viewModel.contactBusy)
    }

    @Test
    fun emailOnAnotherAccountExplainsConflictAndAllowsDifferentAddress() = runTest {
        val repository = FakeUserRepository().apply { emailFailure = conflict("email already linked to another account") }
        val viewModel = viewModel(repository)
        advanceUntilIdle()

        viewModel.saveEmail("  taken@example.invalid ")
        advanceUntilIdle()

        assertEquals("profile.contact.email_taken", viewModel.contactError)
        assertEquals(ContactStep.IDLE, viewModel.contactStep)
        assertFalse(viewModel.contactBusy)
        assertEquals(listOf("taken@example.invalid"), repository.requestedEmails)

        repository.emailFailure = null
        viewModel.saveEmail("free@example.invalid")
        advanceUntilIdle()

        assertEquals(ContactStep.DONE, viewModel.contactStep)
        assertNull(viewModel.contactError)
        assertEquals("free@example.invalid", viewModel.user?.email)
    }

    @Test
    fun phoneOnAnotherAccountExplainsConflict() = runTest {
        val repository = FakeUserRepository().apply { startFailure = conflict("phone already linked to another account") }
        val viewModel = viewModel(repository)
        advanceUntilIdle()

        viewModel.sendPhoneCode(PHONE)
        advanceUntilIdle()

        assertEquals("profile.contact.phone_taken", viewModel.contactError)
        assertEquals(ContactStep.IDLE, viewModel.contactStep)
        assertFalse(viewModel.contactBusy)
    }

    @Test
    fun unexpectedFailureUsesGenericLocalizedKeyAndKeepsNumberEntry() = runTest {
        val repository = FakeUserRepository().apply {
            startFailure = IllegalStateException("Internal details must not become UI text")
        }
        val viewModel = viewModel(repository)
        advanceUntilIdle()

        viewModel.sendPhoneCode(PHONE)
        advanceUntilIdle()

        assertEquals("profile.contact.failed", viewModel.contactError)
        assertEquals(ContactStep.IDLE, viewModel.contactStep)
        assertFalse(viewModel.contactBusy)
    }

    @Test
    fun cancelledRequestDoesNotRenderFailureAndReleasesBusyState() = runTest {
        val repository = FakeUserRepository().apply {
            startFailure = CancellationException("Request no longer needed")
        }
        val viewModel = viewModel(repository)
        advanceUntilIdle()

        viewModel.sendPhoneCode(PHONE)
        advanceUntilIdle()

        assertNull(viewModel.contactError)
        assertEquals(ContactStep.IDLE, viewModel.contactStep)
        assertFalse(viewModel.contactBusy)

        repository.startFailure = null
        viewModel.sendPhoneCode(PHONE)
        advanceUntilIdle()

        assertEquals(ContactStep.CODE_SENT, viewModel.contactStep)
        assertNull(viewModel.contactError)
        assertFalse(viewModel.contactBusy)
    }

    @Test
    fun verificationFailureRetainsChallengeUntilSuccessfulRetry() = runTest {
        val repository = FakeUserRepository().apply {
            verifyFailure = AppException(
                AppError(
                    type = AppErrorType.UNAUTHORIZED,
                    messageKey = AppError.KEY_UNAUTHORIZED,
                    status = 401,
                ),
            )
        }
        val viewModel = viewModel(repository)
        advanceUntilIdle()
        viewModel.sendPhoneCode(PHONE)
        advanceUntilIdle()

        viewModel.verifyPhoneCode("000000")
        advanceUntilIdle()

        assertEquals(ContactStep.CODE_SENT, viewModel.contactStep)
        assertEquals("profile.contact.failed", viewModel.contactError)
        assertNull(viewModel.user?.phone)
        assertFalse(viewModel.contactBusy)

        repository.verifyFailure = null
        viewModel.verifyPhoneCode("123456")
        advanceUntilIdle()

        assertEquals(ContactStep.DONE, viewModel.contactStep)
        assertNull(viewModel.contactError)
        assertEquals(PHONE, viewModel.user?.phone)
        assertFalse(viewModel.contactBusy)
        assertEquals(
            listOf(VERIFICATION_ID to "000000", VERIFICATION_ID to "123456"),
            repository.verifications,
        )
    }

    @Test
    fun localProfileAndPhotoNeverRequestBackendOrHydrateRemoteMedia() = runTest {
        val repository = FakeUserRepository()
        val photos = FakeProfilePhotoRepository()
        val local = Me(PROFILE.copy(provider = "local", needsPhone = false), Gamification(3, 2, 25, 150))
        val viewModel = viewModel(repository, photos, localProfile = { local })
        advanceUntilIdle()
        assertEquals(local.user, viewModel.user)
        assertEquals(local.gamification, viewModel.gamification)
        assertEquals(0, repository.getMeCalls)
        assertEquals(0, photos.retryCalls)
        assertEquals(0, photos.refreshCalls)
        assertNull(viewModel.errorKey)

        viewModel.selectPhoto(byteArrayOf(1, 2, 3))
        advanceUntilIdle()
        assertEquals(1, photos.saveCalls)
        assertEquals(0, photos.retryCalls)
        assertFalse(viewModel.photoUploading)
        assertNull(viewModel.errorKey)

        viewModel.sendPhoneCode(PHONE)
        advanceUntilIdle()
        assertEquals(emptyList(), repository.requestedPhones)
    }

    @Test
    fun missingLocalProfileDoesNotFallBackToBackend() = runTest {
        val repository = FakeUserRepository()
        val viewModel = viewModel(repository, localProfile = { throw IllegalStateException() })
        advanceUntilIdle()
        assertEquals(0, repository.getMeCalls)
        assertEquals("profile.error.load", viewModel.errorKey)
        assertFalse(viewModel.loading)
        assertNull(viewModel.user)
    }

    private fun conflict(serverText: String) = AppException(
        AppError(
            type = AppErrorType.CONFLICT,
            messageKey = AppError.KEY_CONFLICT,
            overrideMessage = serverText,
            status = 409,
            code = "conflict",
        ),
    )

    private fun viewModel(
        repository: UserRepository,
        photos: FakeProfilePhotoRepository = FakeProfilePhotoRepository(),
        localProfile: (() -> Me)? = null,
    ) = ProfileViewModel(
        getMe = GetMeUseCase(repository),
        profilePhoto = photos,
        setEmailUseCase = SetEmailUseCase(repository),
        startPhoneAttach = StartPhoneAttachUseCase(repository),
        verifyPhoneAttach = VerifyPhoneAttachUseCase(repository),
        localProfile = localProfile,
        localReadDispatcher = Dispatchers.Main,
    )

    private class FakeProfilePhotoRepository : ProfilePhotoRepository {
        var saveCalls = 0
        var retryCalls = 0
        var refreshCalls = 0
        override val bytes = MutableStateFlow<ByteArray?>(null)
        override suspend fun saveSelection(bytes: ByteArray): Boolean {
            saveCalls++
            this.bytes.value = bytes
            return true
        }
        override suspend fun retryPending(): ProfilePhotoUploadResult {
            retryCalls++
            return ProfilePhotoUploadResult.NothingPending
        }
        override suspend fun refreshFromRemote(remoteUrl: String?) { refreshCalls++ }
        override suspend fun clear() = Unit
    }

    private class FakeUserRepository : UserRepository {
        override suspend fun cancelAccountDeletion(accessToken: String, requestKey: String): com.example.tafakkurai.settings.domain.AccountDeletionCancellation = error("Not used by contact flow")
        override suspend fun deleteAccount(accessToken: String, requestKey: String): com.example.tafakkurai.settings.domain.AccountDeletionReceipt = error("Not used by contact flow")
        override suspend fun accountDeletionReceipt(accessToken: String, requestKey: String): com.example.tafakkurai.settings.domain.AccountDeletionReceipt = error("Not used by contact flow")
        var getMeCalls = 0
        var startFailure: Exception? = null
        var verifyFailure: Exception? = null
        var emailFailure: Exception? = null
        val requestedEmails = mutableListOf<String>()
        val requestedPhones = mutableListOf<String>()
        val verifications = mutableListOf<Pair<String, String>>()

        override suspend fun getMe(): Me {
            getMeCalls++
            return Me(PROFILE, Gamification(streak = 0, level = 1, xp = 0, xpNext = 100))
        }

        override suspend fun startPhoneAttach(phone: String): String {
            requestedPhones += phone
            startFailure?.let { throw it }
            return VERIFICATION_ID
        }

        override suspend fun verifyPhoneAttach(verificationId: String, code: String): UserProfile {
            verifications += verificationId to code
            verifyFailure?.let { throw it }
            return PROFILE.copy(phone = PHONE, needsPhone = false)
        }

        override suspend fun setEmail(email: String): UserProfile {
            requestedEmails += email
            emailFailure?.let { throw it }
            return PROFILE.copy(email = email, needsEmail = false)
        }
        override suspend fun updateProfile(
            displayName: String?, handle: String?, gender: String?, birthDate: String?, language: String?,
        ): UserProfile = error("Not used by contact flow")
        override suspend fun replaceInterests(interests: List<String>): UserProfile = error("Not used by contact flow")
        override suspend fun updatePrayerSettings(
            city: String?, country: String?, madhab: String, calcMethod: String,
        ): UserProfile = error("Not used by contact flow")
        override suspend fun completeOnboarding(): UserProfile = error("Not used by contact flow")
        override suspend fun uploadPhoto(bytes: ByteArray, filename: String, contentType: String): String =
            error("Not used by contact flow")
    }

    private companion object {
        const val PHONE = "+998901234567"
        const val VERIFICATION_ID = "test-phone-challenge"
        val PROFILE = UserProfile(
            uid = "test-user", displayName = "Test User", email = "test@example.invalid", phone = null,
            photoUrl = null, provider = "google", handle = "test-user", gender = null, birthDate = null,
            city = null, country = null, languageTag = "uz", madhab = "hanafi", calcMethod = "MWL",
            interests = emptyList(), onboardingComplete = true, needsPhone = true,
        )
    }
}
