package com.example.tafakkurai.quran

import androidx.compose.runtime.snapshots.Snapshot
import androidx.lifecycle.viewModelScope
import com.example.tafakkurai.spiritual.InMemorySpiritualPersistence
import com.example.tafakkurai.spiritual.QuranPersistence
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancel
import kotlinx.coroutines.withContext
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class AyahReaderViewModelTest {
    @BeforeTest fun setUp() { Dispatchers.setMain(StandardTestDispatcher()) }
    @AfterTest fun tearDown() { Dispatchers.resetMain() }

    @Test
    fun local_text_opening_reading_and_settings_never_download_audio_until_playback_starts() = runTest {
        val persistence = InMemorySpiritualPersistence()
        val progress = QuranProgressStore(persistence, persistence)
        val requested = mutableListOf<String>()
        val downloader = object : AudioDownloader {
            override suspend fun download(remoteUrl: String): Boolean {
                requested += remoteUrl
                return true
            }
        }
        val player = FakeAyahAudioPlayer()
        val repository = BundledQuranRepository(currentReciter = { progress.reciter })
        val reader = AyahReaderViewModel(1, repository, progress, player,
            localOnly = true, audioDownloader = downloader)
        try {
            settleReader()
            reader.onEvent(ReaderUiEvent.ToggleRead(2))
            reader.onEvent(ReaderUiEvent.SetShowTranslation(true))
            reader.onEvent(ReaderUiEvent.SelectReciter("sudais"))
            settleReader()
            assertTrue(requested.isEmpty())
            assertTrue(player.loadedUrls.isEmpty())

            reader.onEvent(ReaderUiEvent.PlayPause)
            settleReader()
            assertTrue(player.playing)
            assertEquals(7, requested.size)
            assertTrue(requested.all { it.contains(reciterOf("sudais").cdnFolder) })
        } finally { reader.viewModelScope.cancel() }
    }

    @Test
    fun local_reader_labels_actual_bundled_script_and_does_not_overwrite_saved_preferences() = runTest {
        val persistence = InMemorySpiritualPersistence()
        persistence.put(QuranProgressStore.KEY_MUSHAF, "indopak")
        persistence.put(QuranProgressStore.KEY_TRANSLATION, "uz-latn")
        val progress = QuranProgressStore(persistence, persistence)
        val repository = BundledQuranRepository(currentTranslation = { progress.translation })
        val reader = AyahReaderViewModel(1, repository, progress, FakeAyahAudioPlayer(), localOnly = true)
        try {
            settleReader()
            assertEquals("madani", reader.state.value.mushaf.id)
            assertEquals(listOf("madani"), reader.state.value.mushafs.map { it.id })
            assertEquals(listOf("en"), reader.state.value.translations.map { it.id })
            assertEquals("uz-latn", reader.state.value.translation.id)
            assertTrue(reader.state.value.ayahs.all { it.ayah.translation == null })
            assertEquals("indopak", progress.mushafId)
            reader.onEvent(ReaderUiEvent.SelectMushaf("turkish"))
            reader.onEvent(ReaderUiEvent.SelectTranslation("ru"))
            settleReader()
            assertEquals("indopak", progress.mushafId)
            assertEquals("uz-latn", progress.translationId)
        } finally { reader.viewModelScope.cancel() }
    }

    @Test
    fun meanings_require_an_explicit_reveal_each_reader_session_even_with_an_old_saved_preference() = runTest {
        val persistence = InMemorySpiritualPersistence()
        persistence.put(QuranProgressStore.KEY_SHOW_TRANSLATION, "1")
        val progress = QuranProgressStore(persistence, persistence)
        val reader = AyahReaderViewModel(1, BundledQuranRepository(), progress, FakeAyahAudioPlayer())
        try {
            settleReader()
            assertFalse(reader.state.value.showTranslation)
            reader.onEvent(ReaderUiEvent.SetShowTranslation(true))
            settleReader()
            assertTrue(reader.state.value.showTranslation)

            val reopened = AyahReaderViewModel(1, BundledQuranRepository(), progress, FakeAyahAudioPlayer())
            try {
                settleReader()
                assertFalse(reopened.state.value.showTranslation)
            } finally { reopened.viewModelScope.cancel() }
        } finally { reader.viewModelScope.cancel() }
    }

    @Test
    fun revealing_and_hiding_meanings_preserves_loaded_rows_playback_and_read_progress() = runTest {
        val persistence = InMemorySpiritualPersistence()
        val progress = QuranProgressStore(persistence, persistence)
        var loads = 0
        val repository = object : QuranRepository by BundledQuranRepository() {
            override suspend fun getAyahs(surahId: Int): List<Ayah> {
                loads++
                return BundledQuranRepository().getAyahs(surahId)
            }
        }
        val player = FakeAyahAudioPlayer()
        val reader = AyahReaderViewModel(1, repository, progress, player)
        try {
            settleReader()
            reader.onEvent(ReaderUiEvent.TapAyah(3))
            settleReader()
            val rows = reader.state.value.ayahs
            val track = reader.state.value.audio.track
            repeat(2) {
                reader.onEvent(ReaderUiEvent.SetShowTranslation(true))
                settleReader()
                assertTrue(reader.state.value.showTranslation)
                assertEquals(rows, reader.state.value.ayahs)
                reader.onEvent(ReaderUiEvent.SetShowTranslation(false))
                settleReader()
                assertFalse(reader.state.value.showTranslation)
                assertEquals(rows, reader.state.value.ayahs)
            }
            assertEquals(track, reader.state.value.audio.track)
            assertTrue(reader.state.value.audio.isPlaying)
            assertEquals(1, loads)
            assertEquals(1, player.loadedUrls.size)
            assertEquals(1, progress.readCountOf(1))
            assertEquals(3, progress.lastListenedOf(1))
        } finally { reader.viewModelScope.cancel() }
    }

    @Test
    fun first_visit_arms_the_player_and_tapping_an_ayah_selects_it_then_follows_recitation() = runTest {
        val persistence = InMemorySpiritualPersistence()
        val progress = QuranProgressStore(persistence, persistence)
        val player = FakeAyahAudioPlayer()
        val reader = AyahReaderViewModel(1, BundledQuranRepository(), progress, player)
        try {
            settleReader()
            assertEquals(1, reader.state.value.audio.track?.ayahNumber)
            assertFalse(reader.state.value.audio.isPlaying)
            assertTrue(player.loadedUrls.isEmpty())

            reader.onEvent(ReaderUiEvent.TapAyah(3))
            settleReader()
            assertEquals(3, reader.selectedAyah())
            assertTrue(reader.state.value.ayahs.single { it.ayah.number == 3 }.isPlaying)

            player.finish()
            settleReader()
            assertEquals(4, reader.selectedAyah())
            assertEquals(4, progress.lastListenedOf(1))
            assertEquals(2, progress.readCountOf(1))

            reader.onEvent(ReaderUiEvent.PlayPause)
            settleReader()
            assertEquals(4, reader.selectedAyah())
            assertFalse(reader.state.value.audio.isPlaying)
        } finally { reader.viewModelScope.cancel() }
    }

    @Test
    fun repeated_taps_start_playback_once_and_preserve_one_read_write_after_reopening() = runTest {
        val persistence = InMemorySpiritualPersistence()
        var readWrites = 0
        val storage = object : QuranPersistence by persistence {
            override fun markRead(surah: Int, ayah: Int, at: Long) {
                readWrites++
                persistence.markRead(surah, ayah, at)
            }
        }
        val progress = QuranProgressStore(storage, persistence)
        val player = FakeAyahAudioPlayer()
        val reader = AyahReaderViewModel(1, BundledQuranRepository(), progress, player)
        try {
            settleReader()
            repeat(3) { reader.onEvent(ReaderUiEvent.TapAyah(3)) }
            settleReader()
            assertEquals(1, readWrites)
            assertEquals(1, player.loadedUrls.size)
            assertTrue(reader.state.value.audio.isPlaying)
            assertEquals(3, reader.selectedAyah())
            assertEquals(1, QuranProgressStore(storage, persistence).readCountOf(1))
            assertEquals(3, QuranProgressStore(storage, persistence).lastListenedOf(1))
        } finally { reader.viewModelScope.cancel() }
    }

    @Test
    fun offline_audio_keeps_selection_and_read_progress_then_retries_the_same_ayah() = runTest {
        val persistence = InMemorySpiritualPersistence()
        val progress = QuranProgressStore(persistence, persistence)
        val player = FakeAyahAudioPlayer(failWith = "offline")
        val reader = AyahReaderViewModel(1, BundledQuranRepository(), progress, player)
        try {
            settleReader()
            reader.onEvent(ReaderUiEvent.TapAyah(5))
            settleReader()
            assertEquals(5, reader.selectedAyah())
            assertEquals(PlaybackState.ERROR, reader.state.value.audio.playback)
            assertEquals("quran.reader.audio_unavailable", reader.state.value.audio.error)
            assertTrue(progress.isRead(1, 5))
            assertNull(progress.lastListenedOf(1))

            player.failWith = null
            reader.onEvent(ReaderUiEvent.TapAyah(5))
            settleReader()
            assertTrue(reader.state.value.audio.isPlaying)
            assertEquals(5, reader.selectedAyah())
            assertEquals(5, progress.lastListenedOf(1))
            assertEquals(1, progress.readCountOf(1))
        } finally { reader.viewModelScope.cancel() }
    }

    @Test
    fun invalid_tap_does_not_displace_selection_or_write_progress() = runTest {
        val persistence = InMemorySpiritualPersistence()
        val progress = QuranProgressStore(persistence, persistence)
        val player = FakeAyahAudioPlayer()
        val reader = AyahReaderViewModel(1, BundledQuranRepository(), progress, player)
        try {
            settleReader()
            reader.onEvent(ReaderUiEvent.TapAyah(8))
            settleReader()
            assertEquals(1, reader.selectedAyah())
            assertTrue(player.loadedUrls.isEmpty())
            assertEquals(0, progress.totalRead)
        } finally { reader.viewModelScope.cancel() }
    }

    @Test
    fun stale_reciter_load_cannot_replace_the_latest_voice_or_audio_queue() = runTest {
        val persistence = InMemorySpiritualPersistence()
        val progress = QuranProgressStore(persistence, persistence)
        val blockedLoad = CompletableDeferred<Unit>()
        var loads = 0
        val repository = object : QuranRepository by BundledQuranRepository() {
            override suspend fun getAyahs(surahId: Int): List<Ayah> {
                val capturedReciter = progress.reciter
                loads++
                if (loads == 2) withContext(NonCancellable) { blockedLoad.await() }
                return BundledQuranRepository().buildAyahs(surahId, capturedReciter)
            }
        }
        val player = FakeAyahAudioPlayer()
        val reader = AyahReaderViewModel(1, repository, progress, player)
        try {
            settleReader()
            reader.onEvent(ReaderUiEvent.TapAyah(3))
            reader.onEvent(ReaderUiEvent.SelectReciter("sudais"))
            settleReader()
            reader.onEvent(ReaderUiEvent.SelectReciter("dosari"))
            settleReader()
            blockedLoad.complete(Unit)
            settleReader()

            val latest = reciterOf("dosari")
            assertEquals(latest.name, reader.state.value.audio.track?.reciterName)
            assertTrue(player.loadedUrls.last().contains(latest.cdnFolder))
            assertTrue(reader.state.value.ayahs.all { it.ayah.audioUrl?.contains(latest.cdnFolder) == true })
            assertEquals(3, reader.selectedAyah())
            assertTrue(reader.state.value.audio.isPlaying)
        } finally {
            blockedLoad.complete(Unit)
            reader.viewModelScope.cancel()
        }
    }

    private fun TestScope.settleReader() {
        runCurrent()
        Snapshot.sendApplyNotifications()
        runCurrent()
    }

    private fun AyahReaderViewModel.selectedAyah(): Int =
        state.value.ayahs.single { it.isSelected }.ayah.number
}
