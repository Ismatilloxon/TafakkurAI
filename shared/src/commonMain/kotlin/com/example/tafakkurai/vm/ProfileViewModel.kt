package com.example.tafakkurai.vm

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.tafakkurai.profile.domain.ProfilePhotoRepository
import com.example.tafakkurai.profile.domain.ProfilePhotoUploadResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.tafakkur.core.feedback.AppException
import uz.tafakkur.core.feedback.AppErrorType
import uz.tafakkur.domain.model.Gamification
import uz.tafakkur.domain.model.Me
import uz.tafakkur.domain.model.UserProfile
import uz.tafakkur.domain.model.PhoneVerificationUnavailable
import uz.tafakkur.domain.usecase.GetMeUseCase
import uz.tafakkur.domain.usecase.SetEmailUseCase
import uz.tafakkur.domain.usecase.StartPhoneAttachUseCase
import uz.tafakkur.domain.usecase.VerifyPhoneAttachUseCase

/** Where the "finish your profile" card is in its two-step phone flow. */
enum class ContactStep { IDLE, CODE_SENT, DONE }

/** Reads the configured profile source and delegates avatar persistence to its repository. */
class ProfileViewModel(
    private val getMe: GetMeUseCase,
    private val profilePhoto: ProfilePhotoRepository,
    private val setEmailUseCase: SetEmailUseCase,
    private val startPhoneAttach: StartPhoneAttachUseCase,
    private val verifyPhoneAttach: VerifyPhoneAttachUseCase,
    private val localProfile: (() -> Me)? = null,
    private val localReadDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    var user by mutableStateOf<UserProfile?>(null)
        private set
    var gamification by mutableStateOf<Gamification?>(null)
        private set
    // Start in loading state so the first composition never flashes an empty profile
    // before the init coroutine reaches its first line.
    var loading by mutableStateOf(true)
        private set
    var errorKey by mutableStateOf<String?>(null)
        private set
    var photoUploading by mutableStateOf(false)
        private set

    init {
        load()
    }

    /** Re-entering a retained profile must read XP/streak changes recorded on other screens. */
    fun refreshLocalProfile() {
        if (localProfile != null) load()
    }

    fun load() {
        viewModelScope.launch {
            loading = true
            errorKey = null
            try {
                val readLocal = localProfile
                val me = if (readLocal != null) withContext(localReadDispatcher) { readLocal() } else getMe()
                user = me.user
                gamification = me.gamification
                if (readLocal != null) return@launch
                when (val photo = profilePhoto.retryPending()) {
                    is ProfilePhotoUploadResult.Uploaded -> {
                        user = user?.copy(photoUrl = photo.remoteUrl)
                    }
                    ProfilePhotoUploadResult.Deferred -> {
                        errorKey = "profile.error.photo_upload"
                    }
                    ProfilePhotoUploadResult.NothingPending -> {
                        // A fresh device has no private BLOB yet. Hydrate it from the public
                        // canonical URL with the repository's unauthenticated media client.
                        profilePhoto.refreshFromRemote(me.user.photoUrl)
                    }
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (e: Exception) {
                errorKey = "profile.error.load"
            } finally {
                loading = false
            }
        }
    }

    /** Commits locally first, then best-effort reconciles the pending revision. */
    fun selectPhoto(bytes: ByteArray) {
        if (bytes.isEmpty() || photoUploading) return
        viewModelScope.launch {
            photoUploading = true
            errorKey = null
            try {
                if (!profilePhoto.saveSelection(bytes)) {
                    errorKey = "profile.error.photo_upload"
                    return@launch
                }
                if (localProfile != null) return@launch
                when (val result = profilePhoto.retryPending()) {
                    is ProfilePhotoUploadResult.Uploaded -> {
                        user = user?.copy(photoUrl = result.remoteUrl)
                    }
                    ProfilePhotoUploadResult.Deferred -> {
                        errorKey = "profile.error.photo_upload"
                    }
                    ProfilePhotoUploadResult.NothingPending -> Unit
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (e: Exception) {
                errorKey = "profile.error.photo_upload"
            } finally {
                photoUploading = false
            }
        }
    }

    // ── Completing the contact the provider could not supply ─────────────────
    // Which of the two the card asks for is decided by the server (needs_phone /
    // needs_email on the profile), never guessed from the provider name here.

    var contactBusy by mutableStateOf(false)
        private set
    var contactStep by mutableStateOf(ContactStep.IDLE)
        private set

    /** Set while the entry is rejected — a wrong code, a taken number, a bad address. */
    var contactError by mutableStateOf<String?>(null)
        private set

    private var phoneVerificationId: String? = null

    fun saveEmail(email: String) {
        val trimmed = email.trim()
        // Cheap local check so an obvious typo never costs a round trip; the server
        // validates properly either way.
        if (!trimmed.contains('@') || !trimmed.substringAfterLast('@').contains('.')) {
            contactError = "profile.contact.email_invalid"
            return
        }
        run(onSuccess = { contactStep = ContactStep.DONE }, conflictKey = EMAIL_TAKEN) {
            user = setEmailUseCase(trimmed)
        }
    }

    fun sendPhoneCode(phoneE164: String) = run(onSuccess = { contactStep = ContactStep.CODE_SENT }, conflictKey = PHONE_TAKEN) {
        phoneVerificationId = startPhoneAttach(phoneE164.trim())
    }

    fun verifyPhoneCode(code: String) {
        val id = phoneVerificationId
        if (id == null) {
            contactStep = ContactStep.IDLE
            return
        }
        run(onSuccess = { contactStep = ContactStep.DONE }, conflictKey = PHONE_TAKEN) {
            user = verifyPhoneAttach(id, code.trim())
            phoneVerificationId = null
        }
    }

    /** Back to the number field after a wrong code or a change of mind. */
    fun resetContact() {
        contactStep = ContactStep.IDLE
        contactError = null
        phoneVerificationId = null
    }

    /**
     * [conflictKey] names the one thing a 409 can mean for this request — the address or
     * number already belongs to another account — so the card says that instead of the
     * generic "conflicts with current data" line.
     */
    private fun run(onSuccess: () -> Unit, conflictKey: String, block: suspend () -> Unit) {
        // Local device identities do not attach server-verified contact details.
        if (contactBusy || localProfile != null) return
        viewModelScope.launch {
            contactBusy = true
            contactError = null
            try {
                block()
                onSuccess()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (e: PhoneVerificationUnavailable) {
                contactError = "profile.contact.sms_unavailable"
            } catch (e: AppException) {
                // The API uses 401 for both an invalid OTP and an expired session.
                // A rejected verification code must not claim the whole session expired.
                contactError = when {
                    contactStep == ContactStep.CODE_SENT && e.type == AppErrorType.UNAUTHORIZED -> "profile.contact.failed"
                    e.type == AppErrorType.CONFLICT -> conflictKey
                    else -> e.error.messageKey
                }
            } catch (e: Exception) {
                // NetworkExecutor has already mapped and logged the diagnostic. Raw server or
                // exception text is not UI copy and can leak English or implementation details.
                contactError = "profile.contact.failed"
            } finally {
                contactBusy = false
            }
        }
    }

    private companion object {
        const val EMAIL_TAKEN = "profile.contact.email_taken"
        const val PHONE_TAKEN = "profile.contact.phone_taken"
    }
}
