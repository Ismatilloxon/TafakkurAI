package com.example.tafakkurai.ai

import com.example.tafakkurai.ai.domain.OnDeviceModelException
import com.example.tafakkurai.ai.domain.OnDeviceModelStatus
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.nio.file.Files
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AndroidModelFilesTest {
    @Test
    fun absentWeightsAreMissingEvenWithDescriptorBundled() = withDirectory { directory ->
        val assets = MemoryAssets(mapOf("descriptor.json" to descriptor().toByteArray()))
        assertNull(AndroidModelFiles(directory, assets).prepare {})
        assertFalse(File(directory, "model.litertlm").exists())
    }

    @Test
    fun verifiesPrivateProvisioningWithoutBundledWeights() = withDirectory { directory ->
        File(directory, "model.litertlm").writeBytes(weights)
        File(directory, "descriptor.json").writeText(descriptor())
        val model = AndroidModelFiles(directory, MemoryAssets(emptyMap())).prepare {}!!
        assertEquals(digest(weights), model.sha256)
        assertEquals(File(directory, "model.litertlm").absolutePath, model.path)
        assertTrue(model.supportsLanguage("uz-Cyrl"))
        assertFalse(model.supportsLanguage("ja"))
    }

    @Test
    fun checksumMismatchAndUnknownDescriptorFieldsFailClosed() = withDirectory { directory ->
        val wrongHash = AndroidModelFiles(directory, assets(descriptor(hash = "0".repeat(64))))
        assertEquals(OnDeviceModelStatus.MODEL_INVALID,
            assertFailsWith<OnDeviceModelException> { wrongHash.prepare {} }.reason)
        File(directory, "descriptor.json").writeText(descriptor().dropLast(1) + ",\"downloadUrl\":\"https://invalid\"}")
        assertEquals(OnDeviceModelStatus.MODEL_INVALID,
            assertFailsWith<OnDeviceModelException> {
                AndroidModelFiles(directory, MemoryAssets(emptyMap())).prepare {}
            }.reason)
    }

    @Test
    fun metadataCommitsAfterWeightsAndCancelledCopyLeavesNoPartial() = withDirectory { directory ->
        var checks = 0
        val loader = AndroidModelFiles(directory, assets())
        assertFailsWith<CancellationException> {
            loader.prepare { if (++checks == 4) throw CancellationException("cancel") }
        }
        assertFalse(File(directory, "descriptor.json").exists())
        assertFalse(File(directory, "model.litertlm.partial").exists())
        assertFalse(File(directory, "descriptor.json.partial").exists())
        assertEquals(digest(weights), loader.prepare {}!!.sha256)
    }

    @Test
    fun interruptedUpgradeRetriesAndRechecksDifferentWeights() = withDirectory { directory ->
        AndroidModelFiles(directory, assets()).prepare {}
        val upgraded = "another approved local model".toByteArray()
        val result = AndroidModelFiles(directory, assets(descriptor(hash = digest(upgraded)), upgraded)).prepare {}!!
        assertEquals(digest(upgraded), result.sha256)
        assertEquals(upgraded.toList(), File(directory, "model.litertlm").readBytes().toList())
    }

    private fun assets(metadata: String = descriptor(), bytes: ByteArray = weights) = MemoryAssets(
        mapOf("descriptor.json" to metadata.toByteArray(), "model.litertlm" to bytes),
    )

    private fun descriptor(hash: String = digest(weights)) = """
        {"formatVersion":1,"modelId":"approved-model","sha256":"$hash","languages":["uz","en","ru"],"license":"Apache-2.0","minimumDeviceMemoryBytes":8000000000}
    """.trimIndent()

    private class MemoryAssets(private val values: Map<String, ByteArray>) : AndroidModelAssets {
        override fun names() = values.keys
        override fun open(name: String): InputStream = ByteArrayInputStream(values.getValue(name))
    }

    private fun withDirectory(block: (File) -> Unit) {
        // Keep test artifacts inside this checkout, including when Gradle runs from shared/.
        val parent = File(".build/android-ai-tests").apply { mkdirs() }
        val directory = Files.createTempDirectory(parent.toPath(), "model-").toFile()
        try { block(directory) } finally { directory.deleteRecursively() }
    }

    private companion object {
        val weights = "approved local weights".toByteArray()
        fun digest(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }
    }
}
