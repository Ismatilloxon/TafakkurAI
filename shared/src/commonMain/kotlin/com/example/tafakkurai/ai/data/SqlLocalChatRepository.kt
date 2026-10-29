package com.example.tafakkurai.ai.data

import com.example.tafakkurai.ai.domain.LocalAiCipher
import com.example.tafakkurai.ai.domain.LocalAiPreferences
import com.example.tafakkurai.ai.domain.LocalChatMessage
import com.example.tafakkurai.ai.domain.LocalChatRepository
import com.example.tafakkurai.db.TafakkurDb
import com.example.tafakkurai.flashcards.epochMillis
import com.example.tafakkurai.sync.activityUuidV4
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.encodeToString

/** SQL is the source of truth; only authenticated ciphertext crosses the storage boundary. */
class SqlLocalChatRepository(
    private val db: TafakkurDb,
    private val cipher: LocalAiCipher,
    private val ownerId: () -> String,
    private val now: () -> Long = ::epochMillis,
) : LocalChatRepository {
    private val revision = MutableStateFlow(0L)
    private val json = Json
    override val changes: StateFlow<Long> = revision.asStateFlow()

    override fun history(): List<LocalChatMessage> = db.localAiQueries.messages(ownerId()).executeAsList()
        .asReversed().map { row ->
            val decrypted = cipher.open(row.payload)
            // Preserve history from the first encrypted pilot build. New envelopes have an
            // authenticated marker, so user text that happens to look like JSON is unambiguous.
            val content = if (decrypted.startsWith(ENVELOPE_PREFIX)) {
                json.decodeFromString<ChatPayload>(decrypted.removePrefix(ENVELOPE_PREFIX))
            } else {
                require(decrypted.length <= MAX_MESSAGE_CHARS)
                ChatPayload(row.ownerId, row.id, row.role, decrypted, row.createdAt).also {
                    db.localAiQueries.updatePayload(seal(it), row.id, row.ownerId)
                }
            }
            check(content.owner == row.ownerId && content.id == row.id && content.role == row.role && content.at == row.createdAt)
            LocalChatMessage(row.id, row.role, content.text, row.createdAt)
        }

    override fun append(role: String, text: String): LocalChatMessage {
        require(role == "me" || role == "ai")
        require(text.isNotBlank() && text.length <= MAX_MESSAGE_CHARS)
        val owner = ownerId()
        require(owner.isNotBlank())
        val row = LocalChatMessage(activityUuidV4(), role, text, now())
        // Seal before opening a transaction. Encryption failure never writes plaintext.
        val payload = seal(ChatPayload(owner, row.id, role, text, row.createdAt))
        db.transaction {
            db.localAiQueries.insertMessage(row.id, owner, role, payload, row.createdAt)
            db.localAiQueries.trimMessages(owner, owner)
        }
        revision.value++
        return row
    }

    override fun clear() {
        db.localAiQueries.clearMessages(ownerId())
        revision.value++
    }

    override fun preferences() = LocalAiPreferences(
        enabled = preference("enabled") != "false",
        personalization = preference("personalization") == "true",
    )
    override fun setEnabled(enabled: Boolean) = setPreference("enabled", enabled)
    override fun setPersonalization(enabled: Boolean) = setPreference("personalization", enabled)
    override fun storageBytes(): Long = db.localAiQueries.storageBytes(ownerId()).executeAsOne()

    private fun preference(key: String) = db.localAiQueries.getPreference("${ownerId()}:$key").executeAsOneOrNull()
    private fun setPreference(key: String, value: Boolean) {
        db.localAiQueries.setPreference("${ownerId()}:$key", value.toString())
        revision.value++
    }

    private fun seal(content: ChatPayload) = cipher.seal(ENVELOPE_PREFIX + json.encodeToString(content))
    companion object {
        const val MAX_MESSAGE_CHARS = 16_000
        private const val ENVELOPE_PREFIX = "TafakkurAI.Chat.v1\n"
    }
}

@Serializable
private data class ChatPayload(val owner: String, val id: String, val role: String, val text: String, val at: Long)
