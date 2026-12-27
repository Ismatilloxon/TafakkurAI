package com.example.tafakkurai.scripture

import androidx.compose.runtime.snapshots.Snapshot
import app.cash.sqldelight.driver.native.NativeSqliteDriver
import com.example.tafakkurai.db.TafakkurDb
import com.example.tafakkurai.db.createTafakkurDb
import com.example.tafakkurai.i18n.Language
import com.example.tafakkurai.i18n.LanguageStore
import com.example.tafakkurai.i18n.Strings
import com.example.tafakkurai.prayer.deviceDateKey
import com.example.tafakkurai.quran.displayTranslation
import com.example.tafakkurai.quran.translationForAppLanguage
import com.example.tafakkurai.quran.translationOf
import com.example.tafakkurai.scripture.data.AyahTranslationStore
import com.example.tafakkurai.scripture.data.ScriptureBookmarkStore
import com.example.tafakkurai.scripture.data.ScriptureRepository
import com.example.tafakkurai.scripture.domain.HadithLibrary
import com.example.tafakkurai.scripture.presentation.ScriptureViewModel
import com.example.tafakkurai.spiritual.SqlPrefPersistence
import com.example.tafakkurai.sync.ActivityLog
import com.example.tafakkurai.sync.Connectivity
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull

/** The Today ayah and hadith cards speak the interface language, and follow a switch at once. */
@OptIn(ExperimentalCoroutinesApi::class)
class ScriptureLanguageTest {

    private object Offline : Connectivity {
        override fun isOnline(): Boolean = false
        override val online: Flow<Boolean> = emptyFlow()
    }

    @Test
    fun switchingTheInterfaceLanguageRedrawsBothCardsInTheNewLanguage() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val driver = NativeSqliteDriver(TafakkurDb.Schema, "scripture-language", onConfiguration = { it.copy(inMemory = true) })
        try {
            val db = createTafakkurDb(driver)
            // One cached ayah in each edition, so the rotation can only pick it.
            val uzbek = translationOf("uz-latn")
            db.scriptureQueries.putTranslation(uzbek.editionCode, 78, 3, "у(мушрик)лар) унинг", 0)
            db.scriptureQueries.putTranslation(translationOf("en").editionCode, 78, 3, "English meaning of 78:3", 0)
            val languages = LanguageStore(SqlPrefPersistence(db)).apply { choose(Language.UZBEK_LATIN) }
            val activity = ActivityLog(db, now = { 0L }, localDate = ::deviceDateKey)
            val bookmarks = ScriptureBookmarkStore(db, activity)
            val repository = ScriptureRepository(
                db = db,
                translations = AyahTranslationStore(db, MockEngine { respondError(HttpStatusCode.ServiceUnavailable) }),
                bookmarks = bookmarks,
                edition = { translationForAppLanguage(languages.current.code) },
            )
            val vm = ScriptureViewModel(repository, bookmarks, languages, Offline)

            val ayah = assertNotNull(vm.ayah)
            assertEquals("ayah:78:3", ayah.reference)
            assertEquals(displayTranslation(uzbek, "у(мушрик)лар) унинг"), ayah.translation)
            val hadith = assertNotNull(vm.hadith).reference
            val uzbekMeaning = assertNotNull(HadithLibrary.reading(hadith, Strings.of(Language.UZBEK_LATIN))).meaning
            val englishMeaning = assertNotNull(HadithLibrary.reading(hadith, Strings.of(Language.ENGLISH))).meaning
            assertNotEquals(uzbekMeaning, englishMeaning)
            assertEquals(uzbekMeaning, vm.hadith?.meaning)

            languages.choose(Language.ENGLISH)
            Snapshot.sendApplyNotifications()
            advanceUntilIdle()

            assertEquals("ayah:78:3", vm.ayah?.reference)
            assertEquals("English meaning of 78:3", vm.ayah?.translation)
            assertEquals(englishMeaning, vm.hadith?.meaning)
        } finally {
            driver.close()
            Dispatchers.resetMain()
        }
    }
}
