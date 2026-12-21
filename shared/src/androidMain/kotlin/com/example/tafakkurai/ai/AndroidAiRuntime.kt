package com.example.tafakkurai.ai

import android.app.ActivityManager
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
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

/**
 * Tells the model host when the system wants memory back. A loaded model is the largest
 * allocation the app makes, so it is kept between turns only while nothing else needs the room.
 */
internal fun interface AndroidMemoryPressure {
    fun observe(onPressure: () -> Unit)
}

internal class AndroidSystemMemoryPressure(private val context: Context) : AndroidMemoryPressure {
    override fun observe(onPressure: () -> Unit) {
        context.registerComponentCallbacks(object : ComponentCallbacks2 {
            override fun onTrimMemory(level: Int) {
                if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) onPressure()
            }

            override fun onLowMemory() = onPressure()

            override fun onConfigurationChanged(newConfig: Configuration) = Unit
        })
    }
}

/** No prompt networking or business repository is exposed to the engine. */
internal interface AndroidAiEngineFactory {
    fun isAvailable(): Boolean
    fun open(model: VerifiedModel, backend: AndroidAiBackend): AndroidAiEngine
}

internal interface AndroidAiEngine : AutoCloseable {
    /** Cold stream of text deltas; closes the conversation and cancels native work on exit. */
    fun generate(request: OnDeviceGenerationRequest): Flow<String>
}
