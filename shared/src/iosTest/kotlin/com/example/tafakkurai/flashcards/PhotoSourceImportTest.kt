package com.example.tafakkurai.flashcards

import app.cash.sqldelight.driver.native.NativeSqliteDriver
import com.example.tafakkurai.db.TafakkurDb
import com.example.tafakkurai.db.createTafakkurDb
import com.example.tafakkurai.flashcards.importing.FlashcardSourceReader
import com.example.tafakkurai.flashcards.importing.ImportSource
import com.example.tafakkurai.flashcards.importing.PdfOpenResult
import com.example.tafakkurai.flashcards.importing.PhotoPickResult
import com.example.tafakkurai.flashcards.importing.ScannedWord
import com.example.tafakkurai.flashcards.presentation.CAMERA_DENIED_KEY
import com.example.tafakkurai.flashcards.presentation.FlashcardImportEvent
import com.example.tafakkurai.flashcards.presentation.FlashcardImportViewModel
import com.example.tafakkurai.sync.ActivityLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class HighlightReader : FlashcardSourceReader {
    override val supportsPdf = false
    override val supportsImageText = true
    var scannedBytes: ByteArray? = null

    override suspend fun openPdf(bytes: ByteArray) = PdfOpenResult.Unreadable
    override suspend fun pdfText(bytes: ByteArray, pages: IntRange): List<String>? = null
    override suspend fun scanWords(imageBytes: ByteArray): List<ScannedWord> {
        scannedBytes = imageBytes
        return listOf(ScannedWord("committee", 0.9f, true))
    }
}

/** Camera and gallery results reach the same image-scan path as a file from Files. */
@OptIn(ExperimentalCoroutinesApi::class)
class PhotoSourceImportTest {
    private lateinit var driver: NativeSqliteDriver
    private lateinit var store: FlashcardStore
    private lateinit var deckId: String
    private val reader = HighlightReader()

    @BeforeTest fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        driver = NativeSqliteDriver(TafakkurDb.Schema, "photo-source-import", onConfiguration = { it.copy(inMemory = true) })
        val db = createTafakkurDb(driver)
        val activity = ActivityLog(db, now = { 1_000L }, timezone = { "Asia/Tashkent" }, localDate = { "2026-12-23" })
        store = FlashcardStore(db, activity = activity)
        deckId = store.createDeck("english", "Reading")
    }

    @AfterTest fun tearDown() {
        driver.close()
        Dispatchers.resetMain()
    }

    private fun vm() = FlashcardImportViewModel(deckId, store, reader)
        .also { it.onEvent(FlashcardImportEvent.Begin(ImportSource.IMAGE)) }

    @Test fun cancelledPhotoLeavesNoErrorAndNoDraft() {
        val vm = vm()
        vm.onEvent(FlashcardImportEvent.PhotoPicked(PhotoPickResult.Cancelled))
        assertNull(vm.state.errorKey)
        assertFalse(vm.state.edited)
    }

    @Test fun takenPhotoIsScannedForHighlights() {
        val vm = vm()
        val bytes = byteArrayOf(1, 2, 3)
        vm.onEvent(FlashcardImportEvent.PhotoPicked(PhotoPickResult.Picked("page.jpg", bytes)))
        assertTrue(reader.scannedBytes.contentEquals(bytes))
        assertTrue(vm.state.image.scanned)
        assertNull(vm.state.errorKey)
    }

    @Test fun deniedCameraOffersSettings() {
        val vm = vm()
        vm.onEvent(FlashcardImportEvent.PhotoPicked(PhotoPickResult.CameraDenied))
        assertEquals(CAMERA_DENIED_KEY, vm.state.errorKey)
        assertTrue(vm.state.errorOpensSettings)
        vm.onEvent(FlashcardImportEvent.DismissError)
        assertFalse(vm.state.errorOpensSettings)
    }

    @Test fun unavailableCameraAndLargePhotoExplainWithoutSettings() {
        val vm = vm()
        vm.onEvent(FlashcardImportEvent.PhotoPicked(PhotoPickResult.CameraUnavailable))
        assertEquals("flashcards.import.camera.unavailable", vm.state.errorKey)
        assertFalse(vm.state.errorOpensSettings)
        vm.onEvent(FlashcardImportEvent.PhotoPicked(PhotoPickResult.TooLarge("big.heic")))
        assertEquals("flashcards.import.error.too_large", vm.state.errorKey)
        assertEquals("big.heic", vm.state.errorArg)
    }
}
