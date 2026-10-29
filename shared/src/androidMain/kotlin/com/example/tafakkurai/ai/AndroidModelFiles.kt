package com.example.tafakkurai.ai

import android.content.Context
import com.example.tafakkurai.ai.domain.OnDeviceModelException
import com.example.tafakkurai.ai.domain.OnDeviceModelStatus
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** Bundled model assets are copied in bounded chunks; weights and runtime state never enter backup. */
internal class AndroidModelFiles(
    private val directory: File,
    private val assets: AndroidModelAssets,
) : AndroidModelSource {
    constructor(context: Context) : this(
        File(context.noBackupFilesDir, "on-device-ai"),
        AndroidContextModelAssets(context),
    )

    private val json = Json { ignoreUnknownKeys = false }
    private var verified: VerifiedModel? = null
    private var verifiedStamp: Pair<Long, Long>? = null
    private var verifiedDescriptor: Descriptor? = null

    @Synchronized
    override fun prepare(checkCancelled: () -> Unit): VerifiedModel? {
        checkCancelled()
        val descriptorFile = File(directory, "descriptor.json")
        val modelFile = File(directory, "model.litertlm")
        if (assets.names().containsAll(listOf("descriptor.json", "model.litertlm"))) {
            val bundledDescriptor = assets.open("descriptor.json").use {
                val bytes = ByteArray(MAX_DESCRIPTOR_BYTES.toInt() + 1)
                var total = 0
                while (total < bytes.size) {
                    checkCancelled()
                    val count = it.read(bytes, total, bytes.size - total)
                    if (count < 0) break
                    total += count
                }
                if (total > MAX_DESCRIPTOR_BYTES) invalid()
                String(bytes, 0, total, Charsets.UTF_8)
            }
            val installedDescriptor = descriptorFile.takeIf { it.length() in 1..MAX_DESCRIPTOR_BYTES }?.readText()
            if (!modelFile.exists() || installedDescriptor != bundledDescriptor) {
                if (!directory.exists() && !directory.mkdirs()) invalid()
                // Commit metadata last. Interrupted upgrades are retried on the next prepare().
                copyAsset("model.litertlm", modelFile, MAX_MODEL_BYTES, checkCancelled)
                copyAsset("descriptor.json", descriptorFile, MAX_DESCRIPTOR_BYTES, checkCancelled)
            }
        }
        if (!descriptorFile.exists() || !modelFile.exists()) return null
        if (descriptorFile.length() !in 1..MAX_DESCRIPTOR_BYTES) invalid()
        val descriptor = try {
            json.decodeFromString<Descriptor>(descriptorFile.readText())
        } catch (_: SerializationException) {
            invalid()
        }
        if (descriptor.formatVersion != 1 || descriptor.modelId.isBlank() || descriptor.license.isBlank() ||
            !descriptor.sha256.matches(Regex("[a-f0-9]{64}")) || descriptor.languages.size !in 1..32 ||
            descriptor.languages.any { !it.matches(Regex("[A-Za-z]{2,3}([_-][A-Za-z0-9]{2,8})*")) } ||
            descriptor.minimumDeviceMemoryBytes < MIN_DEVICE_MEMORY ||
            modelFile.length() !in 1..MAX_MODEL_BYTES || modelFile.canonicalFile.parentFile != directory.canonicalFile
        ) invalid()
        val stamp = modelFile.length() to modelFile.lastModified()
        val cached = verified
        if (cached != null && verifiedStamp == stamp && verifiedDescriptor == descriptor) return cached
        val digest = MessageDigest.getInstance("SHA-256")
        modelFile.inputStream().buffered().use { stream ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                checkCancelled()
                val read = stream.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        val hash = digest.digest().joinToString("") { "%02x".format(it) }
        if (hash != descriptor.sha256) invalid()
        return VerifiedModel(
            path = modelFile.absolutePath,
            sha256 = hash,
            languages = descriptor.languages,
            minimumDeviceMemoryBytes = descriptor.minimumDeviceMemoryBytes,
        ).also { verified = it; verifiedStamp = stamp; verifiedDescriptor = descriptor }
    }

    private fun copyAsset(name: String, destination: File, limit: Long, checkCancelled: () -> Unit) {
        val temporary = File(directory, "$name.partial")
        try {
            assets.open(name).use { input ->
                temporary.outputStream().buffered().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        checkCancelled()
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        if (total > limit) invalid()
                        output.write(buffer, 0, count)
                    }
                }
            }
            if (!temporary.renameTo(destination)) invalid()
        } finally {
            temporary.delete()
        }
    }

    private fun invalid(): Nothing = throw OnDeviceModelException(OnDeviceModelStatus.MODEL_INVALID)

    @Serializable
    private data class Descriptor(
        val formatVersion: Int,
        val modelId: String,
        val sha256: String,
        val languages: List<String>,
        val license: String,
        val minimumDeviceMemoryBytes: Long = MIN_DEVICE_MEMORY,
    )

    private companion object {
        const val MAX_DESCRIPTOR_BYTES = 16_384L
        // Gemma 4 E2B is 2.59 GB and E4B is 3.66 GB; both remain bounded local assets.
        const val MAX_MODEL_BYTES = 4_294_967_296L
        const val MIN_DEVICE_MEMORY = 4_294_967_296L
    }
}

/** Local asset I/O seam; the repository never sees HTTP/download capabilities. */
internal interface AndroidModelAssets {
    fun names(): Set<String>
    fun open(name: String): InputStream
}

private class AndroidContextModelAssets(private val context: Context) : AndroidModelAssets {
    override fun names(): Set<String> = context.assets.list("on-device-ai").orEmpty().toSet()
    override fun open(name: String): InputStream = context.assets.open("on-device-ai/$name")
}

internal data class VerifiedModel(
    val path: String,
    val sha256: String,
    val languages: List<String>,
    val minimumDeviceMemoryBytes: Long,
) {
    fun supportsLanguage(tag: String): Boolean {
        val requested = tag.lowercase().replace('_', '-')
        return languages.any { supported ->
            val normalized = supported.lowercase().replace('_', '-')
            requested == normalized || requested.startsWith("$normalized-")
        }
    }
}
