package com.example.tafakkurai.ai.data

import com.example.tafakkurai.ai.domain.*
import com.example.tafakkurai.i18n.Language
import com.example.tafakkurai.i18n.Strings
import com.example.tafakkurai.quran.SURAH_CATALOG
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Retrieval and personal scoring use local data; model prose has no access to mutation tools. */
class LocalGroundedResponder(
    private val model: OnDeviceLanguageModel,
    private val history: LocalChatRepository,
    private val quran: QuranKnowledgeSource,
    private val learning: LocalLearningRepository,
    private val language: () -> Language,
    private val context: LocalActivityContext? = null,
) : LocalChatResponder {
    override fun answer(question: String): Flow<LocalAnswer> = flow {
        val locale = language()
        val strings = Strings.of(locale)
        if (!history.preferences().enabled) {
            emit(LocalAnswer(strings["ai.disabled"], false, OnDeviceModelStatus.MODEL_NOT_READY))
            return@flow
        }
        val status = model.availability(locale.code)
        // A greeting is answered from the catalog whichever state the model is in. Sending "salom"
        // through a model that must also obey the rule list returns a worse reply than the written
        // one, in the wrong language as often as not, and pays a model load for it.
        if (isSimpleGreeting(question)) {
            emit(LocalAnswer(strings["ai.greeting"], false, status))
            return@flow
        }
        // Study recommendations may use opted-in learning evidence. Requests for actual
        // scripture/translation and rulings still follow verified retrieval below.
        val studyAdvice = LEARNING_QUERY.containsMatchIn(question) &&
            !EXPLICIT_TEXT_QUERY.containsMatchIn(question) &&
            !QuranQueryRules.references.containsMatchIn(question) && !QuranQueryRules.requestsRuling(question)
        val requestsSource = !studyAdvice && QuranQueryRules.requestsSource(question, locale.code)
        val evidence = if (requestsSource) quran.search(question, locale.code, 3) else emptyList()
        // Sacred text is rendered from the verified corpus, never reconstructed by a language model.
        if (evidence.isNotEmpty()) {
            val result = buildString {
                appendLine(strings["ai.quran.sources"])
                evidence.forEach { source ->
                    appendLine()
                    appendLine("[${source.reference.key}] ${source.arabicText}")
                    source.translation?.let { appendLine(it) }
                    if (source.translation == null) appendLine(strings["ai.quran.translation_missing"])
                    appendLine("${source.sourceName} ${source.sourceVersion} · ${source.sourceUrl}")
                    source.translationEdition?.let { appendLine(it) }
                }
                appendLine()
                append(strings["ai.quran.note"])
            }
            emit(LocalAnswer(result.take(SqlLocalChatRepository.MAX_MESSAGE_CHARS), false, status))
            return@flow
        }
        if (requestsSource || QuranQueryRules.requestsRuling(question)) {
            emit(LocalAnswer(strings["ai.quran.no_source"], false, status))
            return@flow
        }

        val personal = personalContext(strings)
        if (status != OnDeviceModelStatus.READY) {
            emit(LocalAnswer("${strings["ai.retrieval.mode"]}\n\n$personal\n\n${strings["ai.help"]}", false, status))
            return@flow
        }
        currentCoroutineContext().ensureActive()
        val studySourceIndex = if (studyAdvice && SURAH_QUERY.containsMatchIn(question)) buildJsonArray {
            // Public catalog facts are independent of private review history and remain
            // available when personalization is off. Never ask the model to invent a scope.
            listOf(1, 108, 112, 113, 114).forEach { number ->
                val source = SURAH_CATALOG.first { it.number == number }
                add(buildJsonObject {
                    put("surahNumber", source.number)
                    put("name", source.nameEnglish)
                    put("ayahCount", source.ayahCount)
                })
            }
        }.toString() else ""
        // Size the prompt to the admitted model's context window. Passing the privacy ceiling in
        // MAX_INPUT_CHARACTERS says nothing about the engine: a 2048-token model refuses a prompt
        // that ceiling allows, and the turn is lost rather than shortened.
        val budget = PromptBudget.chat(
            language = locale,
            contextTokens = model.contextTokens(locale.code),
            maxOutputTokens = OnDeviceGenerationRequest.DEFAULT_MAX_OUTPUT_TOKENS,
            fixedCharacters = AiPrompts.chatSystem(locale, "", "", "").length + studySourceIndex.length,
        )
        val conversation = recentConversation(question, budget.conversation)
        val request = OnDeviceGenerationRequest(
            systemPrompt = AiPrompts.chatSystem(
                language = locale,
                evidence = personal.trimToCharacters(budget.evidence),
                conversation = conversation,
                studySourceIndex = studySourceIndex,
            ),
            userPrompt = question.take(budget.question),
            languageTag = locale.code,
        )
        try {
            currentCoroutineContext().ensureActive()
            if (!history.preferences().enabled) throw CancellationException("AI disabled")
            var emitted = false
            model.generate(request).collect { snapshot ->
                currentCoroutineContext().ensureActive()
                if (!history.preferences().enabled) throw CancellationException("AI disabled")
                if (snapshot.isNotBlank()) {
                    emitted = true
                    emit(LocalAnswer(snapshot.take(SqlLocalChatRepository.MAX_MESSAGE_CHARS), true, status))
                }
            }
            if (!emitted) emit(LocalAnswer(strings["ai.no_response"], false, OnDeviceModelStatus.FAILED))
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (failure: Exception) {
            val reason = (failure as? OnDeviceModelException)?.reason ?: OnDeviceModelStatus.FAILED
            emit(LocalAnswer("${strings["ai.retrieval.mode"]}\n\n$personal", false, reason))
        }
    }.flowOn(Dispatchers.Default)

    private suspend fun personalContext(strings: Strings): String {
        currentCoroutineContext().ensureActive()
        val preferences = history.preferences()
        if (!preferences.enabled || !preferences.personalization) return strings["ai.personalization.off"]
        val learningContext = describeLearning(learning.snapshot(autoTrain = false), strings)
        currentCoroutineContext().ensureActive()
        val latestPreferences = history.preferences()
        if (!latestPreferences.enabled || !latestPreferences.personalization) return strings["ai.personalization.off"]
        val activityContext = context?.counts().orEmpty().take(20).joinToString("\n") { count ->
            val feature = count.feature.takeIf { it in ACTIVITY_FEATURES } ?: "other"
            strings.format("ai.activity.count", count.fromDate, count.toDate,
                count.count.toString(), strings["ai.activity.feature.$feature"])
        }
        return if (activityContext.isBlank()) learningContext else "$learningContext\n\n$activityContext"
    }

    private fun isSimpleGreeting(question: String): Boolean {
        if (question.length > 70) return false
        val normalized = question.trim().lowercase()
            .replace(Regex("[\\p{Punct}]"), " ")
            .replace(Regex("\\s+"), " ")
        val words = normalized.split(' ').filter { it.isNotBlank() }
        if (words.isEmpty() || words.size > 6) return false
        return SMALL_TALK.containsMatchIn(" $normalized ")
    }

    /**
     * Only this conversation's last four previous messages, never other database content, and
     * only as many of them as [budget] characters hold. Oldest turns go first: truncating the
     * array itself would quote unparseable JSON, and the newest turns carry the thread.
     */
    private fun recentConversation(question: String, budget: Int): String {
        if (!history.preferences().enabled) throw CancellationException("AI disabled")
        if (budget <= 0) return ""
        val stored = history.history()
        // Coach persists the current question before starting inference; avoid quoting
        // it twice, while retaining repeated questions from older turns.
        val previous = if (stored.lastOrNull()?.let { it.role == "me" && it.text == question.trim() } == true) {
            stored.dropLast(1)
        } else stored
        var window = previous.filter { it.role == "me" || it.role == "ai" }.takeLast(4)
        while (window.isNotEmpty()) {
            val quoted = buildJsonArray {
                window.forEach { row ->
                    add(buildJsonObject {
                        put("speaker", if (row.role == "me") "user" else "assistant")
                        put("text", row.text.take(MAX_QUOTED_MESSAGE_CHARS))
                    })
                }
            }.toString()
            if (quoted.length <= budget) return quoted
            window = window.drop(1)
        }
        return ""
    }

    private companion object {
        val EXPLICIT_TEXT_QUERY = Regex(
            "(?<![\\p{L}\\p{N}])(?:quote|recite|translate|translation|verse|ayah|oyat[\\p{L}]*|" +
                "tarjima[\\p{L}]*|оят[\\p{L}]*|аят[\\p{L}]*|таржима[\\p{L}]*|перев[\\p{L}]*|цитат[\\p{L}]*)(?![\\p{L}\\p{N}])",
            RegexOption.IGNORE_CASE,
        )
        private val SMALL_TALK = Regex(
            "(?i)(?<![\\p{L}\\p{N}])(assalamu\\s+alaykum|assalomu\\s+alaykum|"
                + "assalam\\s+alaykum|salom|salomu\\s+alaykum|"
                + "hello|hey|hi|good\\s+morning|good\\s+afternoon|good\\s+evening|good\\s+night|"
                + "здравствуйте|привет|добрый\\s+день|добрый\\s+вечер|салом|сәлом|с\u0435\u043b\u043e\u043c|"
                + "\u0633\u0644\u0627\u0645|\u0631\u062D\u0628\u064b\u0627)(?![\\p{L}\\p{N}])",
            RegexOption.IGNORE_CASE,
        )

        val SURAH_QUERY = Regex("(?i)(surah|sura|quron|qur.on|сура|қур.он|коран)")
        val LEARNING_QUERY = Regex(
            "(?<![\\p{L}\\p{N}])(?:learn|study|review|predict|lesson|vocab|hifz|yod|" +
                "o[ʻ‘’ʼ']rgan|organish|takror|dars|bashorat|ўрган|такрор|дарс|прогноз|" +
                "уч(?:ить|иться|еб|ёб|ен)|повтор|обуч)[\\p{L}]*?(?![\\p{L}\\p{N}])",
            RegexOption.IGNORE_CASE,
        )
        val ACTIVITY_FEATURES = setOf(
            "quran", "learning", "habits", "prayer", "gratitude", "journal", "sleep", "finance", "social",
        )

        /** One quoted turn never crowds out the rest of the window. */
        const val MAX_QUOTED_MESSAGE_CHARS = 384
    }
}

/**
 * Cuts aggregate evidence at a line boundary. Half a line of evidence reads as a different number
 * than the one recorded, and an invented figure is worse than a shorter list.
 */
private fun String.trimToCharacters(budget: Int): String {
    if (budget <= 0) return ""
    if (length <= budget) return this
    val cut = take(budget)
    val lastBreak = cut.lastIndexOf('\n')
    return if (lastBreak > 0) cut.take(lastBreak) else ""
}

fun describeLearning(snapshot: LocalLearningSnapshot, strings: Strings): String = buildString {
    appendLine(strings["ai.training.${snapshot.status.name.lowercase()}"])
    if (snapshot.status == LocalTrainingStatus.ERROR) return@buildString
    appendLine(strings.format("ai.training.samples", snapshot.sampleCount, LocalRecallTrainer.MINIMUM_SAMPLES))
    if (snapshot.status == LocalTrainingStatus.INSUFFICIENT_DATA) {
        appendLine(strings.format("ai.training.remaining", (LocalRecallTrainer.MINIMUM_SAMPLES - snapshot.sampleCount).coerceAtLeast(0)))
    }
    if (snapshot.predictions.isEmpty()) {
        append(strings["ai.learning.empty"])
        return@buildString
    }
    snapshot.predictions.take(5).forEach { prediction ->
        val source = prediction.scope.sourceTitle
            ?: prediction.scope.surahNumber?.let { strings.format("ai.learning.surah", it) }
            ?: strings["ai.learning.${prediction.scope.kind.name.lowercase()}"]
        appendLine(strings.format("ai.learning.evidence", source, prediction.evidenceCount, prediction.observedItemCount))
        prediction.dueItemCount?.let { appendLine(strings.format("ai.learning.due", it)) }
        prediction.recallProbability?.let { appendLine(strings.format("ai.learning.recall", (it * 100).toInt())) }
    }
    append(strings["ai.learning.provenance"])
}
