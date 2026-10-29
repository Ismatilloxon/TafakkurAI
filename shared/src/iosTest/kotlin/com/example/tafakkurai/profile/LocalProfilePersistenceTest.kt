package com.example.tafakkurai.profile

import app.cash.sqldelight.driver.native.NativeSqliteDriver
import com.example.tafakkurai.AppPrefs
import com.example.tafakkurai.db.TafakkurDb
import com.example.tafakkurai.db.createTafakkurDb
import com.example.tafakkurai.profile.data.LocalProfileReader
import com.example.tafakkurai.profile.data.LocalProfileUnavailable
import com.example.tafakkurai.profile.data.OfflineFirstProfilePhotoRepository
import com.example.tafakkurai.profile.data.PublicProfilePhotoDownloader
import com.example.tafakkurai.profile.data.SqlProfilePhotoLocalStore
import com.example.tafakkurai.profile.domain.ProfilePhotoUploadResult
import com.example.tafakkurai.progression.data.LocalProgressionRepository
import com.example.tafakkurai.spiritual.SqlPrefPersistence
import com.example.tafakkurai.sync.Connectivity
import io.ktor.client.engine.mock.MockEngine
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import uz.tafakkur.domain.model.Me
import uz.tafakkur.domain.model.UserProfile
import uz.tafakkur.domain.repository.UserRepository
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class LocalProfilePersistenceTest {
    @Test
    fun localProfileReadsRecordedIdentityAndDoesNotInventContactOrLocation() {
        val driver = driver()
        try {
            val db = createTafakkurDb(driver)
            val prefs = SqlPrefPersistence(db)
            val reader = LocalProfileReader(prefs, LocalProgressionRepository(db, { "2026-09-08" }))
            assertFailsWith<LocalProfileUnavailable> { reader.read() }
            prefs.put(AppPrefs.USER_ID, "recorded-local-id")
            prefs.put(AppPrefs.DISPLAY_NAME, "Recorded name")
            prefs.put(AppPrefs.LANGUAGE, "uz-Cyrl")
            val result = reader.read()
            assertEquals("recorded-local-id", result.user.uid)
            assertEquals("Recorded name", result.user.displayName)
            assertEquals("uz-Cyrl", result.user.languageTag)
            assertNull(result.user.city)
            assertNull(result.user.email)
            assertNull(result.user.phone)
            assertFalse(result.user.needsPhone)
            assertFalse(result.user.needsEmail)
            assertEquals(0, result.gamification.xp)
            assertEquals(0, result.gamification.streak)
        } finally {
            driver.close()
        }
    }

    @Test
    fun localPhotoSurvivesRecreationWithoutUploadOrRemoteHydration() = runTest {
        val driver = driver()
        val engine = MockEngine { error("Local profile must not download remote media") }
        try {
            val db = createTafakkurDb(driver)
            val local = SqlProfilePhotoLocalStore(db)
            val remote = RejectingRemote()
            val connectivity = object : Connectivity {
                override val online = MutableStateFlow(false)
                override fun isOnline() = online.value
            }
            val repository = OfflineFirstProfilePhotoRepository(
                local, remote, PublicProfilePhotoDownloader(engine), connectivity, backgroundScope,
                backendEnabled = false,
            )
            val photo = byteArrayOf(1, 2, 3, 4)
            assertTrue(repository.saveSelection(photo))
            connectivity.online.value = true
            runCurrent()
            assertEquals(ProfilePhotoUploadResult.NothingPending, repository.retryPending())
            repository.refreshFromRemote("https://example.invalid/avatar.jpg")
            assertEquals(0, remote.uploads)
            assertTrue(engine.requestHistory.isEmpty())
            assertContentEquals(photo, SqlProfilePhotoLocalStore(db).bytes.value)
        } finally {
            engine.close()
            driver.close()
        }
    }

    private fun driver() = NativeSqliteDriver(
        TafakkurDb.Schema, "local-profile-test", onConfiguration = { it.copy(inMemory = true) },
    )

    private class RejectingRemote : UserRepository {
        override suspend fun cancelAccountDeletion(accessToken: String, requestKey: String): com.example.tafakkurai.settings.domain.AccountDeletionCancellation = error("Unexpected")
        override suspend fun deleteAccount(accessToken: String, requestKey: String): com.example.tafakkurai.settings.domain.AccountDeletionReceipt = error("Unexpected")
        override suspend fun accountDeletionReceipt(accessToken: String, requestKey: String): com.example.tafakkurai.settings.domain.AccountDeletionReceipt = error("Unexpected")
        var uploads = 0
        override suspend fun uploadPhoto(bytes: ByteArray, filename: String, contentType: String): String {
            uploads++
            error("Local profile must not upload")
        }
        override suspend fun getMe(): Me = error("Local profile must not load a remote account")
        override suspend fun updateProfile(displayName: String?, handle: String?, gender: String?, birthDate: String?, language: String?): UserProfile = error("Unexpected")
        override suspend fun replaceInterests(interests: List<String>): UserProfile = error("Unexpected")
        override suspend fun updatePrayerSettings(city: String?, country: String?, madhab: String, calcMethod: String): UserProfile = error("Unexpected")
        override suspend fun completeOnboarding(): UserProfile = error("Unexpected")
        override suspend fun setEmail(email: String): UserProfile = error("Unexpected")
        override suspend fun startPhoneAttach(phone: String): String = error("Unexpected")
        override suspend fun verifyPhoneAttach(verificationId: String, code: String): UserProfile = error("Unexpected")
    }
}
