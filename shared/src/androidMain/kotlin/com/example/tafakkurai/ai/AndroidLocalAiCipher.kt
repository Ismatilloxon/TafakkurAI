package com.example.tafakkurai.ai

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.tafakkurai.ai.domain.LocalAiCipher
import com.example.tafakkurai.ai.domain.LocalAiCipherException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** AES-256-GCM with a fresh OS-generated nonce and a non-exportable AndroidKeyStore key. */
class AndroidLocalAiCipher : LocalAiCipher {
    @Synchronized
    override fun seal(plaintext: String): String = secureOperation {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(create = true))
        cipher.updateAAD(AAD)
        PREFIX + Base64.encodeToString(cipher.iv + cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
    }

    @Synchronized
    override fun open(ciphertext: String): String = secureOperation {
        if (!ciphertext.startsWith(PREFIX)) throw LocalAiCipherException()
        val payload = Base64.decode(ciphertext.removePrefix(PREFIX), Base64.NO_WRAP)
        if (payload.size < 12 + 16) throw LocalAiCipherException()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(create = false), GCMParameterSpec(128, payload.copyOfRange(0, 12)))
        cipher.updateAAD(AAD)
        cipher.doFinal(payload.copyOfRange(12, payload.size)).toString(Charsets.UTF_8)
    }

    private fun key(create: Boolean): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        if (!create) throw LocalAiCipherException()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setKeySize(256)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setRandomizedEncryptionRequired(true)
                    .build(),
            )
        }.generateKey()
    }

    private inline fun secureOperation(block: () -> String): String = try {
        block()
    } catch (_: Exception) {
        // Underlying security errors must not expose ciphertext, database contents or key material.
        throw LocalAiCipherException()
    }

    private companion object {
        const val ALIAS = "uz.tafakkur.local-ai.v1"
        const val PREFIX = "ai1:"
        val AAD = "TafakkurAI.LocalAI.v1".toByteArray(Charsets.UTF_8)
    }
}
