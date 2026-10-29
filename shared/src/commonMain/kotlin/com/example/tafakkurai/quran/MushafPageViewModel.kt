package com.example.tafakkurai.quran

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MushafUiState(
    /** The pages this surah spans, in print order. */
    val pageNumbers: List<Int> = emptyList(),
    /** Index into [pageNumbers] of the page on screen. */
    val index: Int = 0,
    val page: MushafPage? = null,
    val isLoading: Boolean = true,
    val error: String? = null,
) {
    val pageNumber: Int? get() = pageNumbers.getOrNull(index)
    val hasPrevious: Boolean get() = index > 0
    val hasNext: Boolean get() = index < pageNumbers.lastIndex
}

/**
 * The mushaf page view's own state, kept apart from [AyahReaderViewModel] so the reader
 * owns reading and audio and this owns pagination. Playback is still the reader's: a tap
 * on a word here is routed back into [ReaderUiEvent.TapAyah].
 */
class MushafPageViewModel(
    private val surahNumber: Int,
    private val repository: MushafPageRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(MushafUiState())
    val state: StateFlow<MushafUiState> = _state.asStateFlow()

    private val pages = mutableMapOf<Int, MushafPage>()
    private val ayahPages = mutableMapOf<Int, Int>()
    private var opening: Job? = null
    private var navigation: Job? = null
    private var navigationId = 0L
    private var requestedAyah: Int? = null

    init { open() }

    /** Jumps to the page an ayah is printed on — used to follow the recitation. */
    fun showAyah(ayahNumber: Int) {
        if (ayahNumber < 1 || requestedAyah == ayahNumber) return
        requestedAyah = ayahNumber
        // Keep a request made before chapter metadata arrives, including after a failed open.
        followAyah(ayahNumber)
    }

    fun next() = select(_state.value.index + 1)

    fun previous() = select(_state.value.index - 1)

    fun select(index: Int) {
        if (index !in _state.value.pageNumbers.indices) return
        requestedAyah = null
        loadPage(index)
    }

    fun retry() {
        when {
            _state.value.pageNumbers.isEmpty() -> open()
            requestedAyah != null -> followAyah(requestedAyah!!)
            else -> loadPage(_state.value.index)
        }
    }

    private fun open() {
        opening?.cancel()
        opening = viewModelScope.launch {
            _state.update { it.copy(page = null, isLoading = true, error = null) }
            val range = try {
                repository.pagesOf(surahNumber).also { require(!it.isEmpty()) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                currentCoroutineContext().ensureActive()
                _state.update { it.copy(isLoading = false, error = "quran.mushaf.pages_load_failed") }
                return@launch
            }
            currentCoroutineContext().ensureActive()
            _state.update { it.copy(pageNumbers = range.toList(), index = 0) }
            val ayah = requestedAyah
            if (ayah != null) followAyah(ayah) else loadPage(0)
        }
    }

    private fun loadPage(index: Int) {
        val number = _state.value.pageNumbers.getOrNull(index) ?: return
        val request = beginNavigation()
        val cached = pages[number]
        // A new page number must never be presented above the previous page's text.
        _state.update { it.copy(index = index, page = cached, isLoading = cached == null, error = null) }
        if (cached != null) return
        navigation = viewModelScope.launch {
            try {
                val page = getPage(number)
                if (request == navigationId) display(page)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failNavigation(request)
            }
        }
    }

    private fun followAyah(ayahNumber: Int) {
        val request = beginNavigation()
        if (_state.value.pageNumbers.isEmpty()) return
        val current = _state.value.page
        if (current != null && current.containsAyah(ayahNumber)) {
            display(current)
            return
        }
        val cached = ayahPages[ayahNumber]?.let(pages::get)
        if (cached != null) {
            display(cached)
            return
        }
        _state.update { it.copy(isLoading = true, error = null) }
        navigation = viewModelScope.launch {
            try {
                val page = findAyahPage(ayahNumber)
                if (request == navigationId) display(page)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failNavigation(request)
            }
        }
    }

    private fun beginNavigation(): Long {
        navigation?.cancel()
        return ++navigationId
    }

    private fun display(page: MushafPage) {
        val index = _state.value.pageNumbers.indexOf(page.number)
        if (index < 0) return
        _state.update { it.copy(index = index, page = page, isLoading = false, error = null) }
    }

    private fun failNavigation(request: Long) {
        if (request != navigationId) return
        _state.update { it.copy(page = null, isLoading = false, error = "quran.mushaf.page_load_failed") }
    }

    /** Quran verse order is monotonic across pages; finding a distant ayah needs only a few pages. */
    private suspend fun findAyahPage(ayahNumber: Int): MushafPage {
        val numbers = _state.value.pageNumbers
        var first = 0
        var last = numbers.lastIndex
        while (first <= last) {
            val middle = (first + last) / 2
            val page = getPage(numbers[middle])
            val ayahs = page.ayahNumbers()
            require(ayahs.isNotEmpty())
            when {
                ayahNumber in ayahs -> return page
                ayahNumber < ayahs.min() -> last = middle - 1
                else -> first = middle + 1
            }
        }
        error("quran.mushaf.page_load_failed")
    }

    private suspend fun getPage(number: Int): MushafPage {
        pages[number]?.let { return it }
        val page = repository.getPage(number)
        // Some adapters do not cooperate with cancellation until the response has arrived.
        currentCoroutineContext().ensureActive()
        require(page.number == number)
        pages[number] = page
        page.ayahNumbers().forEach { ayah ->
            ayahPages[ayah] = minOf(ayahPages[ayah] ?: number, number)
        }
        return page
    }

    private fun MushafPage.ayahNumbers(): Set<Int> = lines
        .filterIsInstance<MushafLine.Verse>()
        .flatMap { it.words }
        .filter { it.surahNumber == surahNumber }
        .mapTo(mutableSetOf()) { it.ayahNumber }

    private fun MushafPage.containsAyah(ayahNumber: Int): Boolean = lines
        .filterIsInstance<MushafLine.Verse>()
        .any { line -> line.words.any { it.surahNumber == surahNumber && it.ayahNumber == ayahNumber } }
}
