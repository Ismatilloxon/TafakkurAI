package com.example.tafakkurai.ai

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import com.example.tafakkurai.ai.domain.OnDeviceGenerationRequest
import kotlinx.coroutines.flow.Flow

internal fun interface AndroidModelSource {
    fun prepare(checkCancelled: () -> Unit): VerifiedModel?
}

internal fun interface AndroidAiDevice {
    fun read(): AndroidAiCapabilities
}

internal data class AndroidAiCapabilities(
    val sdkVersion: Int,
    val abis: List<String>,
    val totalMemoryBytes: Long,
    val availableMemoryBytes: Long,
    val lowMemory: Boolean,
)

internal class AndroidSystemAiDevice(private val context: Context) : AndroidAiDevice {
    override fun read(): AndroidAiCapabilities {
        val info = ActivityManager.MemoryInfo()
        (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(info)
        return AndroidAiCapabilities(
            sdkVersion = Build.VERSION.SDK_INT,
            abis = Build.SUPPORTED_ABIS.toList(),
            totalMemoryBytes = info.totalMem,
            availableMemoryBytes = info.availMem,
            lowMemory = info.lowMemory,
        )
    }
}

internal enum class AndroidAiBackend { GPU, CPU }

/** No prompt networking or business repository is exposed to the engine. */
internal interface AndroidAiEngineFactory {
    fun isAvailable(): Boolean
    fun open(model: VerifiedModel, backend: AndroidAiBackend): AndroidAiEngine
}

internal interface AndroidAiEngine : AutoCloseable {
    /** Cold stream of text deltas; closes the conversation and cancels native work on exit. */
    fun generate(request: OnDeviceGenerationRequest): Flow<String>
}
