package com.example.tafakkurai.ai.domain

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

data class LocalChatMessage(val id: String, val role: String, val text: String, val createdAt: Long)

data class LocalAiPreferences(val enabled: Boolean = true, val personalization: Boolean = false)

interface LocalChatRepository {
    val changes: StateFlow<Long>
    fun history(): List<LocalChatMessage>
    fun append(role: String, text: String): LocalChatMessage
    fun clear()
    fun preferences(): LocalAiPreferences
    fun setEnabled(enabled: Boolean)
    fun setPersonalization(enabled: Boolean)
    fun storageBytes(): Long
}

data class LocalAnswer(val text: String, val generated: Boolean, val status: OnDeviceModelStatus)

interface LocalChatResponder {
    fun answer(question: String): Flow<LocalAnswer>
}
