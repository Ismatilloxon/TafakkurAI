package com.example.tafakkurai.ai

import androidx.lifecycle.viewModelScope
import com.example.tafakkurai.ai.domain.*
import com.example.tafakkurai.vm.CoachViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class CoachViewModelTest {
    @BeforeTest fun setUp() { Dispatchers.setMain(StandardTestDispatcher()) }
    @AfterTest fun tearDown() { Dispatchers.resetMain() }

    @Test
    fun sending_before_initial_observation_keeps_one_canonical_copy_of_each_message() = runTest {
        val fixture = Fixture()
        fixture.chat.append("me", "Earlier question")
        fixture.responder.queued += flowOf(answer("One response"))
        try {
            fixture.vm.send("New question")
            runCurrent()
            assertEquals(listOf("Earlier question", "New question", "One response"), fixture.vm.messages.map { it.text })
            assertEquals(3, fixture.vm.messages.map { it.time }.toSet().size)
            assertFalse(fixture.vm.streaming)
            assertEquals(OnDeviceModelStatus.READY, fixture.vm.modelStatus)
        } finally { fixture.close() }
    }

    @Test
    fun clearing_after_the_last_chunk_cannot_repersist_deleted_output() = runTest {
        val fixture = Fixture()
        fixture.responder.queued += flow {
            emit(answer("Private draft"))
            fixture.chat.clear()
        }
        try {
            fixture.vm.send("Question")
            runCurrent()
            assertTrue(fixture.chat.history().isEmpty())
            assertTrue(fixture.vm.messages.isEmpty())
            assertEquals(0, fixture.chat.writes.count { it.role == "ai" })
            assertFalse(fixture.vm.streaming)
        } finally { fixture.close() }
    }

    @Test
    fun revoked_personalization_cancels_even_when_off_on_changes_are_conflated() = runTest {
        val fixture = Fixture(personalization = true)
        var cancelled = false
        fixture.responder.queued += flow {
            try { emit(answer("Personal draft")); awaitCancellation() }
            finally { cancelled = true }
        }
        try {
            fixture.vm.send("Question")
            runCurrent()
            assertTrue(fixture.vm.streaming)
            fixture.chat.setPersonalization(false)
            fixture.chat.setPersonalization(true)
            runCurrent()
            assertTrue(cancelled)
            assertFalse(fixture.vm.streaming)
            assertEquals(listOf("Question"), fixture.vm.messages.map { it.text })
            assertEquals(0, fixture.chat.writes.count { it.role == "ai" })
        } finally { fixture.close() }
    }

    @Test
    fun late_cleanup_from_cancelled_generation_cannot_erase_a_new_response() = runTest {
        val fixture = Fixture()
        val finishOld = CompletableDeferred<Unit>()
        fixture.responder.queued += flow {
            try { emit(answer("Old draft")); awaitCancellation() }
            finally { withContext(NonCancellable) { finishOld.await() } }
        }
        fixture.responder.queued += flow { emit(answer("New draft")); awaitCancellation() }
        try {
            fixture.vm.send("First")
            runCurrent()
            fixture.vm.stop()
            fixture.vm.send("Second")
            runCurrent()
            finishOld.complete(Unit)
            runCurrent()
            assertTrue(fixture.vm.streaming)
            assertEquals(listOf("First", "Second", "New draft"), fixture.vm.messages.map { it.text })
            assertEquals(0, fixture.chat.writes.count { it.role == "ai" })
        } finally { finishOld.complete(Unit); fixture.close() }
    }

    @Test
    fun clearing_chat_revokes_proposals_and_sensitive_source_drafts() = runTest {
        val fixture = Fixture()
        fixture.actions.next = LocalProposal.NeedsSource(ProposedAction.CreateFlashcards("Source", 1, 2))
        try {
            fixture.vm.send("Create cards")
            runCurrent()
            fixture.vm.beginSourceImport()
            fixture.vm.updateSourceDraft("Private source material")
            fixture.vm.draft = "Unsent private text"
            fixture.chat.clear()
            // The command itself validates revision, even before the observer runs.
            fixture.vm.saveSource()
            runCurrent()
            assertNull(fixture.vm.proposal)
            assertFalse(fixture.vm.importingSource)
            assertEquals("", fixture.vm.sourceDraft)
            assertEquals("", fixture.vm.draft)
            assertEquals(0, fixture.actions.imports)
            assertEquals(0, fixture.actions.executions)
        } finally { fixture.close() }
    }

    @Test
    fun disabled_ai_cannot_execute_an_old_preview_and_double_taps_execute_once() = runTest {
        val fixture = Fixture()
        fixture.actions.next = LocalProposal.Ready(ProposedAction.SaveGratitude("A good day"))
        try {
            fixture.vm.send("Save gratitude")
            fixture.chat.setEnabled(false)
            fixture.vm.confirmProposal()
            assertEquals(0, fixture.actions.executions)
            assertNull(fixture.vm.proposal)
            fixture.chat.setEnabled(true)
            fixture.vm.send("Save gratitude again")
            runCurrent()
            fixture.vm.confirmProposal()
            fixture.vm.confirmProposal()
            assertEquals(1, fixture.actions.executions)
        } finally { fixture.close() }
    }

    @Test
    fun signout_cancels_generation_and_old_viewmodel_never_reads_the_next_account() = runTest {
        val fixture = Fixture()
        var cancelled = false
        fixture.responder.queued += flow {
            try { emit(answer("Private draft")); awaitCancellation() }
            finally { cancelled = true }
        }
        try {
            fixture.vm.send("First account")
            runCurrent()
            fixture.vm.closeSession()
            fixture.chat.clear()
            fixture.chat.append("me", "Second account")
            runCurrent()
            fixture.vm.send("Must not write")
            assertTrue(cancelled)
            assertTrue(fixture.vm.messages.isEmpty())
            assertFalse(fixture.vm.streaming)
            assertFalse(fixture.vm.enabled)
            assertEquals(listOf("Second account"), fixture.chat.history().map { it.text })
        } finally { fixture.close() }
    }

    @Test
    fun storage_failures_surface_a_localized_error_without_starting_inference() = runTest {
        val fixture = Fixture()
        fixture.chat.failReads = true
        try {
            fixture.vm.send("Question")
            runCurrent()
            assertEquals("ai.storage.error", fixture.vm.errorKey)
            assertFalse(fixture.vm.streaming)
            assertTrue(fixture.chat.writes.isEmpty())
            assertEquals(0, fixture.responder.calls)
        } finally { fixture.close() }
    }

    @Test
    fun keywordless_model_intent_is_previewed_and_confirmation_executes_only_once() = runTest {
        val fixture = Fixture()
        val action = ProposedAction.CreateTask("100 ta salovot", "2026-10-13", "22:00")
        fixture.actions.next = LocalProposal.Ready(action)
        try {
            fixture.vm.send("Bugun kechki o‘nda yuzta salovot aytishni eslat")
            runCurrent()
            assertEquals(LocalProposal.Ready(action), fixture.vm.proposal)
            assertEquals(0, fixture.actions.executions)
            assertEquals(0, fixture.responder.calls)
            assertFalse(fixture.vm.streaming)
            fixture.vm.confirmProposal()
            fixture.vm.confirmProposal()
            assertEquals(1, fixture.actions.executions)
        } finally { fixture.close() }
    }

    @Test
    fun uncertain_model_classification_of_a_question_reaches_chat_without_an_action_warning() = runTest {
        val chat = FakeChat(LocalAiPreferences())
        val actions = FakeActions()
        val responder = FakeResponder()
        responder.queued += flowOf(answer("No recorded memorization history is available."))
        val model = object : OnDeviceLanguageModel {
            override suspend fun availability(languageTag: String) = OnDeviceModelStatus.READY
            override fun generate(request: OnDeviceGenerationRequest) = flowOf("""{"schemaVersion":1,"intent":"clarify"}""")
        }
        val interpreter = com.example.tafakkurai.ai.data.OnDeviceIntentInterpreter(
            model, chat, LocalActionParser(), { com.example.tafakkurai.i18n.Language.UZBEK_LATIN }, { "2026-10-13" })
        val interpreted = CompletableDeferred<Unit>()
        val observedInterpreter = object : LocalIntentInterpreter {
            override suspend fun interpret(text: String): LocalIntentInterpretation {
                val result = interpreter.interpret(text)
                interpreted.complete(Unit)
                return result
            }
        }
        val vm = CoachViewModel(responder, actions, chat, observedInterpreter)
        try {
            vm.send("men qaysi surah ni yodladim?")
            interpreted.await()
            runCurrent()
            assertNull(vm.proposal)
            assertNull(vm.errorKey)
            assertEquals(1, responder.calls)
            assertEquals(0, actions.executions)
            assertEquals(listOf("men qaysi surah ni yodladim?", "No recorded memorization history is available."),
                vm.messages.map { it.text })
        } finally { vm.closeSession(); vm.viewModelScope.cancel() }
    }

    @Test
    fun ambiguous_or_invalid_model_arguments_never_reach_execution_or_chat_generation() = runTest {
        for (issue in listOf(LocalActionIssue.INVALID_ARGUMENTS, LocalActionIssue.NEEDS_CLARIFICATION)) {
            val fixture = Fixture()
            fixture.actions.next = LocalProposal.Invalid(issue)
            try {
                fixture.vm.send("Do that later")
                runCurrent()
                fixture.vm.confirmProposal()
                assertEquals(LocalProposal.Invalid(issue), fixture.vm.proposal)
                assertEquals(0, fixture.actions.executions)
                assertEquals(0, fixture.responder.calls)
            } finally { fixture.close() }
        }
    }

    @Test
    fun clearing_or_disabling_ai_while_interpreting_revokes_a_late_model_action() = runTest {
        for (disable in listOf(false, true)) {
            val fixture = Fixture()
            val result = CompletableDeferred<LocalIntentInterpretation>()
            var cancelled = false
            fixture.interpreter.pending = {
                try { withContext(NonCancellable) { result.await() } }
                finally { cancelled = true }
            }
            try {
                fixture.vm.send("Remind me at ten")
                runCurrent()
                if (disable) fixture.chat.setEnabled(false) else fixture.chat.clear()
                runCurrent()
                result.complete(LocalIntentInterpretation(
                    ParsedLocalIntent.Action(ProposedAction.CreateTask("Private task", "2026-10-13")),
                    OnDeviceModelStatus.READY,
                ))
                runCurrent()
                fixture.vm.confirmProposal()
                assertTrue(cancelled)
                assertNull(fixture.vm.proposal)
                assertFalse(fixture.vm.streaming)
                assertEquals(0, fixture.actions.executions)
                assertEquals(0, fixture.responder.calls)
            } finally { result.cancel(); fixture.close() }
        }
    }

    private class Fixture(personalization: Boolean = false) {
        val chat = FakeChat(LocalAiPreferences(personalization = personalization))
        val actions = FakeActions()
        val responder = FakeResponder()
        val interpreter = FakeInterpreter(actions)
        val vm = CoachViewModel(responder, actions, chat, interpreter)
        fun close() { vm.closeSession(); vm.viewModelScope.cancel() }
    }

    private class FakeResponder : LocalChatResponder {
        val queued = mutableListOf<Flow<LocalAnswer>>()
        var calls = 0
        override fun answer(question: String): Flow<LocalAnswer> {
            calls++
            return queued.removeAt(0)
        }
    }

    private class FakeActions : LocalActionAssistant {
        override val maxSourceChars: Int = 1000
        var next: LocalProposal = LocalProposal.NotLocalAction
        var imports = 0
        var executions = 0
        override fun resolve(action: ProposedAction) = next
        override fun saveSource(action: ProposedAction.CreateFlashcards, content: String): LocalProposal {
            imports++
            return LocalProposal.Ready(action)
        }
        override fun execute(action: ProposedAction): LocalExecutionResult {
            executions++
            return LocalExecutionResult.Success(action, 1)
        }
    }

    private class FakeInterpreter(private val actions: FakeActions) : LocalIntentInterpreter {
        var pending: (suspend (String) -> LocalIntentInterpretation)? = null
        var calls = 0
        override suspend fun interpret(text: String): LocalIntentInterpretation {
            calls++
            pending?.let { return it(text) }
            val intent = when (val proposal = actions.next) {
                is LocalProposal.Ready -> ParsedLocalIntent.Action(proposal.action)
                is LocalProposal.NeedsSource -> ParsedLocalIntent.Action(proposal.action)
                is LocalProposal.Invalid -> ParsedLocalIntent.Invalid(proposal.issue, proposal.arguments)
                LocalProposal.NotLocalAction -> ParsedLocalIntent.NotLocalAction
            }
            return LocalIntentInterpretation(intent, OnDeviceModelStatus.READY)
        }
    }

    private class FakeChat(private var prefs: LocalAiPreferences) : LocalChatRepository {
        override val changes = MutableStateFlow(0L)
        private var rows = emptyList<LocalChatMessage>()
        val writes = mutableListOf<LocalChatMessage>()
        var failReads = false
        override fun history(): List<LocalChatMessage> {
            check(!failReads)
            return rows
        }
        override fun append(role: String, text: String): LocalChatMessage {
            val row = LocalChatMessage("message:${writes.size}", role, text, writes.size.toLong())
            writes += row
            rows = rows + row
            changes.value++
            return row
        }
        override fun clear() { rows = emptyList(); changes.value++ }
        override fun preferences(): LocalAiPreferences { check(!failReads); return prefs }
        override fun setEnabled(enabled: Boolean) { prefs = prefs.copy(enabled = enabled); changes.value++ }
        override fun setPersonalization(enabled: Boolean) { prefs = prefs.copy(personalization = enabled); changes.value++ }
        override fun storageBytes() = 0L
    }
}

private fun answer(text: String) = LocalAnswer(text, generated = true, status = OnDeviceModelStatus.READY)
