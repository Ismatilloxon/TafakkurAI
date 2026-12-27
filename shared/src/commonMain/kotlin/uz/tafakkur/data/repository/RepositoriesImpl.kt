package uz.tafakkur.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import uz.tafakkur.core.feedback.CallInfo
import uz.tafakkur.core.feedback.AppException
import uz.tafakkur.core.feedback.FeedbackKeys
import uz.tafakkur.core.feedback.NetworkExecutor
import uz.tafakkur.data.dto.HifzGradeRequestDto
import uz.tafakkur.data.dto.CoachDeltaDto
import uz.tafakkur.data.dto.CoachDoneDto
import uz.tafakkur.data.dto.CoachErrorDto
import uz.tafakkur.data.dto.CommentRequestDto
import uz.tafakkur.data.dto.CompleteLessonRequestDto
import uz.tafakkur.data.dto.CreateEntryRequestDto
import uz.tafakkur.data.dto.MessageRequestDto
import uz.tafakkur.data.dto.PrayerSettingsDto
import uz.tafakkur.data.dto.PublishRequestDto
import uz.tafakkur.data.dto.ReplaceInterestsDto
import uz.tafakkur.data.dto.RepostRequestDto
import uz.tafakkur.data.dto.SessionRequestDto
import uz.tafakkur.data.dto.TrackPrayerRequestDto
import uz.tafakkur.data.dto.UpdateProfileDto
import uz.tafakkur.data.mapper.toDomain
import uz.tafakkur.data.remote.QuranApi
import uz.tafakkur.data.remote.AuthApi
import uz.tafakkur.data.remote.CoachApi
import uz.tafakkur.data.remote.FeedApi
import uz.tafakkur.data.remote.LearnApi
import uz.tafakkur.data.remote.PrayerApi
import uz.tafakkur.data.remote.TrackerApi
import uz.tafakkur.data.remote.UserApi
import uz.tafakkur.domain.model.AuthProvider
import uz.tafakkur.domain.model.AuthSession
import uz.tafakkur.domain.model.CoachEvent
import uz.tafakkur.domain.model.CoachHistory
import uz.tafakkur.domain.model.CommentPage
import uz.tafakkur.domain.model.CommentResult
import uz.tafakkur.domain.model.CompleteLessonCommand
import uz.tafakkur.domain.model.FeedPage
import uz.tafakkur.domain.model.Gamification
import uz.tafakkur.domain.model.GoogleLogin
import uz.tafakkur.domain.model.Lesson
import uz.tafakkur.domain.model.LessonCompletion
import uz.tafakkur.domain.model.LikeResult
import uz.tafakkur.domain.model.Me
import uz.tafakkur.domain.model.PrayerTimes
import uz.tafakkur.domain.model.PhoneVerificationUnavailable
import uz.tafakkur.domain.model.RepostResult
import uz.tafakkur.domain.model.SocialCommand
import uz.tafakkur.domain.model.SocialPost
import uz.tafakkur.domain.model.Subject
import uz.tafakkur.domain.model.TelegramBot
import uz.tafakkur.domain.model.TrackerEntry
import uz.tafakkur.domain.model.UserProfile
import uz.tafakkur.domain.repository.HifzRepository
import uz.tafakkur.domain.repository.AuthRepository
import uz.tafakkur.domain.repository.CoachRepository
import uz.tafakkur.domain.repository.FeedRepository
import uz.tafakkur.domain.repository.LearnRepository
import uz.tafakkur.domain.repository.PrayerRepository
import uz.tafakkur.domain.repository.TrackerRepository
import uz.tafakkur.domain.repository.UserRepository
import uz.tafakkur.network.SseFrame
import uz.tafakkur.network.TokenProvider
import uz.tafakkur.network.appJson

private fun uz.tafakkur.data.remote.AccountDeletionResponseDto.deletionDomain() =
    com.example.tafakkurai.settings.domain.AccountDeletionReceipt(
        status = when (status) {
            "deleted" -> com.example.tafakkurai.settings.domain.AccountDeletionStatus.DELETED
            "pending_external_cleanup" -> com.example.tafakkurai.settings.domain.AccountDeletionStatus.PENDING_EXTERNAL_CLEANUP
            else -> error("invalid_deletion_receipt")
        },
        requestId = requestId,
        deletedAt = deletedAt,
        appleRevocationRequired = appleRevocationRequired,
    )

/**
 * Every network-backed repository routes its calls through [NetworkExecutor.call]. That one
 * wrapper is what gives the whole app its global loader, centralised error→snackbar handling
 * and per-request logging, so the individual methods stay as thin as they were — the only new
 * thing each one declares is *what kind of feedback it deserves*:
 *
 *  - `successKey`   — a success snackbar, set only for meaningful mutations (never GETs).
 *  - `showLoader`   — off for tiny/optimistic calls (like/track) so the global loader never
 *                     flashes for a one-tap action.
 *  - `reportErrors` — off for background/outbox work that is already best-effort; those calls
 *                     are still mapped and logged, just not surfaced as a toast.
 */

class AuthRepositoryImpl(
    private val api: AuthApi,
    private val tokens: TokenProvider,
    private val executor: NetworkExecutor,
) : AuthRepository {

    override suspend fun startPhoneOtp(phone: String): String =
        executor.call(CallInfo("POST", "v1/auth/otp/start")) {
            api.startOtp(phone).verificationId
        }

    override suspend fun signIn(provider: AuthProvider): AuthSession {
        val req = when (provider) {
            is AuthProvider.Google -> SessionRequestDto(provider = "google", idToken = provider.idToken)
            is AuthProvider.Apple -> SessionRequestDto(
                provider = "apple", idToken = provider.idToken, authorizationCode = provider.authorizationCode,
            )
            is AuthProvider.Email -> SessionRequestDto(
                provider = "email",
                email = provider.email,
                password = provider.password,
                action = if (provider.register) "register" else "login",
                register = provider.register,
            )
            is AuthProvider.Phone -> SessionRequestDto(
                provider = "phone",
                verificationId = provider.verificationId,
                otpCode = provider.code,
            )
        }
        return executor.call(CallInfo("POST", "v1/auth/session")) {
            // The onboarding account boundary activates credentials only after local data
            // ownership/consent succeeds. Background uploads cannot see a premature session.
            api.session(req).toDomain()
        }
    }

    override suspend fun telegramBot(): TelegramBot =
        executor.call(CallInfo("GET", "v1/auth/telegram/bot"), showLoader = false, reportErrors = false) {
            val r = api.telegramBot()
            TelegramBot(r.botUsername, r.deepLink, r.codeLength)
        }

    override suspend fun verifyTelegramCode(code: String): AuthSession =
        // A wrong code is an expected outcome the screen renders itself, so no toast.
        executor.call(CallInfo("POST", "v1/auth/telegram/verify"), showLoader = false, reportErrors = false) {
            api.telegramVerify(code).toDomain()
        }

    override suspend fun startGoogleLogin(): GoogleLogin =
        executor.call(CallInfo("POST", "v1/auth/google/start"), showLoader = false) {
            val r = api.googleStart()
            GoogleLogin(r.state, r.authUrl, r.pollIntervalMs, r.expiresIn)
        }

    override suspend fun pollGoogleLogin(state: String): AuthSession? =
        // No loader and no toast: this runs every couple of seconds behind a screen that
        // already says it is waiting, and a poll that lands while the user is still in the
        // browser is the normal case, not a failure worth reporting.
        executor.call(CallInfo("POST", "v1/auth/google/poll"), showLoader = false, reportErrors = false) {
            api.googlePoll(state).session?.let { resp ->
                resp.toDomain()
            }
        }

    override suspend fun logout() {
        // Best-effort: clear local tokens even if the server call fails, and don't nag the
        // user with an error toast for a sign-out that already succeeded locally.
        try {
            executor.call(CallInfo("POST", "v1/auth/logout"), showLoader = false, reportErrors = false) {
                api.logout()
            }
        } finally {
            tokens.clear()
        }
    }

    override fun isLoggedIn(): Boolean = tokens.isLoggedIn()
}

class UserRepositoryImpl(
    private val api: UserApi,
    private val executor: NetworkExecutor,
) : UserRepository {

    override suspend fun getMe(): Me =
        executor.call(CallInfo("GET", "v1/me")) { api.me().toDomain() }

    override suspend fun deleteAccount(accessToken: String, requestKey: String): com.example.tafakkurai.settings.domain.AccountDeletionReceipt =
        // A saved deletion attempt quarantines every ordinary request, including /healthz.
        // Recovery must go directly to its idempotent protocol; its screen owns all feedback.
        try { api.deleteAccount(accessToken, requestKey).deletionDomain() }
        catch (failure: uz.tafakkur.network.ApiException) {
            if (failure.status == 401) throw com.example.tafakkurai.settings.domain.AccountDeletionAuthorizationRejected()
            throw failure
        }

    override suspend fun accountDeletionReceipt(accessToken: String, requestKey: String): com.example.tafakkurai.settings.domain.AccountDeletionReceipt =
        api.accountDeletionReceipt(accessToken, requestKey).deletionDomain()

    override suspend fun cancelAccountDeletion(accessToken: String, requestKey: String): com.example.tafakkurai.settings.domain.AccountDeletionCancellation {
        val result = api.cancelAccountDeletion(accessToken, requestKey)
        return when (result.status) {
            "cancelled" -> com.example.tafakkurai.settings.domain.AccountDeletionCancellation.Cancelled(result.requestId)
            else -> com.example.tafakkurai.settings.domain.AccountDeletionCancellation.AlreadyDeleted(
                uz.tafakkur.data.remote.AccountDeletionResponseDto(result.status, result.requestId,
                    requireNotNull(result.deletedAt), requireNotNull(result.appleRevocationRequired)).deletionDomain(),
            )
        }
    }

    override suspend fun updateProfile(
        displayName: String?,
        handle: String?,
        gender: String?,
        birthDate: String?,
        language: String?,
    ): UserProfile = executor.call(
        CallInfo("PUT", "v1/me/profile"),
        successKey = FeedbackKeys.PROFILE_UPDATED,
    ) {
        api.updateProfile(UpdateProfileDto(displayName, handle, gender, birthDate, language)).toDomain()
    }

    override suspend fun replaceInterests(interests: List<String>): UserProfile = executor.call(
        CallInfo("PUT", "v1/me/interests"),
        successKey = FeedbackKeys.INTERESTS_SAVED,
    ) {
        api.replaceInterests(ReplaceInterestsDto(interests)).toDomain()
    }

    override suspend fun updatePrayerSettings(
        city: String?,
        country: String?,
        madhab: String,
        calcMethod: String,
    ): UserProfile = executor.call(
        CallInfo("PUT", "v1/me/prayer-settings"),
        successKey = FeedbackKeys.SETTINGS_SAVED,
    ) {
        api.updatePrayerSettings(PrayerSettingsDto(city, country, madhab, calcMethod)).toDomain()
    }

    // Part of the onboarding flow — its own screen shows the outcome, so stay quiet here.
    override suspend fun completeOnboarding(): UserProfile =
        executor.call(CallInfo("POST", "v1/me/onboarding/complete")) {
            api.completeOnboarding().toDomain()
        }

    override suspend fun uploadPhoto(bytes: ByteArray, filename: String, contentType: String): String =
        executor.call(CallInfo("POST", "v1/me/photo"), successKey = FeedbackKeys.PHOTO_UPDATED) {
            api.uploadPhoto(bytes, filename, contentType).url
        }

    override suspend fun setEmail(email: String): UserProfile = executor.call(
        CallInfo("PUT", "v1/me/email"),
        successKey = FeedbackKeys.PROFILE_UPDATED,
        // The contact card shows the failure in place — an address already on another
        // account is expected — and a toast on top would repeat it in server English.
        reportErrors = false,
    ) {
        api.setEmail(email).toDomain()
    }

    override suspend fun startPhoneAttach(phone: String): String = try {
        // The contact form owns feedback, including unavailable SMS delivery.
        executor.call(CallInfo("POST", "v1/me/phone/start"), reportErrors = false) {
            api.addPhoneStart(phone).verificationId
        }
    } catch (e: AppException) {
        if (e.error.status == 503 && e.error.code == "unavailable") {
            throw PhoneVerificationUnavailable()
        }
        throw e
    }

    override suspend fun verifyPhoneAttach(verificationId: String, code: String): UserProfile = executor.call(
        CallInfo("POST", "v1/me/phone/verify"),
        successKey = FeedbackKeys.PROFILE_UPDATED,
        // A mistyped code is the expected failure and the card says so itself; a toast
        // on top of that reads as an outage.
        reportErrors = false,
    ) {
        api.addPhoneVerify(verificationId, code).toDomain()
    }
}

class PrayerRepositoryImpl(
    private val api: PrayerApi,
    private val executor: NetworkExecutor,
) : PrayerRepository {

    override suspend fun getTimes(
        lat: Double,
        lng: Double,
        date: String?,
        method: String?,
        madhab: String?,
        tz: String?,
    ): PrayerTimes = executor.call(CallInfo("GET", "v1/prayer/times"), showLoader = false) {
        api.times(lat, lng, date, method, madhab, tz).toDomain()
    }

    // Called by the outbox drain after the user marked a prayer locally; feedback already
    // happened on-device, so this backend sync is log-only.
    override suspend fun track(prayer: String, date: String?): Gamification =
        executor.call(CallInfo("POST", "v1/prayer/track"), showLoader = false, reportErrors = false) {
            api.track(TrackPrayerRequestDto(prayer, date)).gamification.toDomain()
        }
}

class FeedRepositoryImpl(
    private val api: FeedApi,
    private val executor: NetworkExecutor,
) : FeedRepository {

    override suspend fun feed(cursor: String?, limit: Int?): FeedPage =
        executor.call(CallInfo("GET", "v1/thoughts")) { api.feed(cursor, limit).toDomain() }

    override suspend fun publish(text: String): SocialPost =
        executor.call(CallInfo("POST", "v1/thoughts"), successKey = FeedbackKeys.THOUGHT_PUBLISHED) {
            api.publish(PublishRequestDto(text)).toDomain()
        }

    // Optimistic one-tap action: no loader; a failure still surfaces so the UI can revert.
    override suspend fun toggleLike(thoughtId: String): LikeResult =
        executor.call(CallInfo("POST", "v1/thoughts/$thoughtId/like"), showLoader = false) {
            val r = api.toggleLike(thoughtId)
            LikeResult(r.liked, r.likeCount)
        }

    // Optimistic, as a like is: no loader; a failure surfaces so the UI can revert.
    override suspend fun setRepost(thoughtId: String, reposted: Boolean, command: SocialCommand): RepostResult =
        executor.call(CallInfo("POST", "v1/thoughts/$thoughtId/repost"), showLoader = false) {
            val r = api.setRepost(
                thoughtId,
                RepostRequestDto(command.eventId, command.localDate, command.timezone, command.occurredAt, reposted),
            )
            RepostResult(r.reposted, r.repostCount)
        }

    // The thread screen shows its own inline loading and error states.
    override suspend fun comments(thoughtId: String, cursor: String?, limit: Int?): CommentPage =
        executor.call(
            CallInfo("GET", "v1/thoughts/$thoughtId/comments"),
            showLoader = false,
            reportErrors = false,
        ) { api.comments(thoughtId, cursor, limit).toDomain() }

    override suspend fun addComment(thoughtId: String, text: String, command: SocialCommand): CommentResult =
        executor.call(CallInfo("POST", "v1/thoughts/$thoughtId/comments"), showLoader = false, reportErrors = false) {
            val r = api.addComment(
                thoughtId,
                CommentRequestDto(command.eventId, command.localDate, command.timezone, command.occurredAt, text),
            )
            CommentResult(r.comment.toDomain(), r.commentCount)
        }

    override suspend fun deleteComment(thoughtId: String, commentId: String): Int =
        executor.call(CallInfo("DELETE", "v1/thoughts/$thoughtId/comments/$commentId"), showLoader = false, reportErrors = false) {
            api.deleteComment(thoughtId, commentId).commentCount
        }
}

class CoachRepositoryImpl(
    private val api: CoachApi,
    private val executor: NetworkExecutor,
) : CoachRepository {

    // Streaming SSE: the coach screen renders its own typing/error state token by token, so it
    // is intentionally NOT wrapped in the executor (no global loader for a live stream).
    override fun streamMessage(conversationId: String?, message: String): Flow<CoachEvent> =
        api.stream(MessageRequestDto(conversationId, message))
            .map { it.toCoachEvent() }
            .catch { emit(CoachEvent.Error(it.message ?: "coach stream failed")) }

    override suspend fun history(conversationId: String, cursor: String?, limit: Int?): CoachHistory =
        executor.call(CallInfo("GET", "v1/coach/history")) {
            api.history(conversationId, cursor, limit).toDomain()
        }

    private fun SseFrame.toCoachEvent(): CoachEvent = when (event) {
        "done" -> CoachEvent.Done(appJson.decodeFromString(CoachDoneDto.serializer(), data).conversationId)
        "error" -> CoachEvent.Error(appJson.decodeFromString(CoachErrorDto.serializer(), data).message)
        else -> CoachEvent.Delta(appJson.decodeFromString(CoachDeltaDto.serializer(), data).text)
    }
}

class LearnRepositoryImpl(
    private val api: LearnApi,
    private val executor: NetworkExecutor,
) : LearnRepository {

    override suspend fun subjects(): List<Subject> =
        executor.call(CallInfo("GET", "v1/subjects")) { api.subjects().subjects.map { it.toDomain() } }

    override suspend fun lessons(subjectId: String): List<Lesson> =
        executor.call(CallInfo("GET", "v1/subjects/$subjectId/lessons")) {
            api.lessons(subjectId).lessons.map { it.toDomain() }
        }

    override suspend fun lesson(lessonId: String): Lesson =
        executor.call(CallInfo("GET", "v1/lessons/$lessonId")) { api.lesson(lessonId).toDomain() }

    override suspend fun complete(
        lessonId: String,
        command: CompleteLessonCommand,
    ): LessonCompletion =
        executor.call(CallInfo("POST", "v1/lessons/$lessonId/complete"), successKey = FeedbackKeys.LESSON_COMPLETED) {
            val response = api.complete(
                lessonId,
                CompleteLessonRequestDto(command.eventId, command.localDate, command.timezone),
            )
            val canonical = response.completion
            LessonCompletion(
                eventId = canonical?.eventId ?: command.eventId,
                lessonId = canonical?.lessonId ?: lessonId,
                localDate = canonical?.localDate ?: command.localDate,
                timezone = canonical?.timezone ?: command.timezone,
                completedAt = canonical?.completedAt.orEmpty(),
                gamification = response.gamification.toDomain(),
            )
        }
}

class TrackerRepositoryImpl(
    private val api: TrackerApi,
    private val executor: NetworkExecutor,
) : TrackerRepository {

    override suspend fun create(kind: String, payloadJson: String, entryDate: String?): TrackerEntry =
        executor.call(CallInfo("POST", "v1/trackers/$kind"), successKey = FeedbackKeys.ENTRY_SAVED) {
            val payload = appJson.parseToJsonElement(payloadJson)
            api.create(kind, CreateEntryRequestDto(entryDate, payload)).toDomain()
        }

    override suspend fun list(kind: String, from: String?, to: String?): List<TrackerEntry> =
        executor.call(CallInfo("GET", "v1/trackers/$kind")) {
            api.list(kind, from, to).entries.map { it.toDomain() }
        }
}

class HifzRepositoryImpl(
    private val api: QuranApi,
    private val executor: NetworkExecutor,
) : HifzRepository {

    // No success toast: these are replayed from the outbox, often several at once after a
    // session done offline. A snackbar per ayah would be noise, not feedback.
    override suspend fun grade(
        surah: Int,
        ayah: Int,
        rating: Int,
        reviewedAt: Long,
        state: Int,
        stability: Double,
        difficulty: Double,
        due: Long,
    ) {
        executor.call(CallInfo("POST", "v1/quran/hifz/grade")) {
            api.gradeHifz(
                HifzGradeRequestDto(surah, ayah, rating, reviewedAt, state, stability, difficulty, due),
            )
        }
    }
}
