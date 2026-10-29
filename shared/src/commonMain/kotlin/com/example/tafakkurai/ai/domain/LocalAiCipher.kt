package com.example.tafakkurai.ai.domain

/** Authenticated encryption backed by a key retained in the platform's secure key store. */
interface LocalAiCipher {
    fun seal(plaintext: String): String
    fun open(ciphertext: String): String
}

class LocalAiCipherException : Exception("LOCAL_AI_CIPHER_UNAVAILABLE")

/** Fail closed if a platform capability has not been installed. */
class UnavailableLocalAiCipher : LocalAiCipher {
    override fun seal(plaintext: String): String = throw LocalAiCipherException()
    override fun open(ciphertext: String): String = throw LocalAiCipherException()
}
