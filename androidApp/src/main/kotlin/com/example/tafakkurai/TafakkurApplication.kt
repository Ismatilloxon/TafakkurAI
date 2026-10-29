package com.example.tafakkurai

import android.app.Application
import com.example.tafakkurai.ai.AndroidLocalAiCipher
import com.example.tafakkurai.ai.AndroidOnDeviceLanguageModel
import com.example.tafakkurai.db.DatabaseDriverFactory
import com.example.tafakkurai.location.PrayerLocationManager
import com.example.tafakkurai.quran.AndroidAudioFileStore
import com.example.tafakkurai.quran.AndroidAyahAudioPlayer
import com.example.tafakkurai.surfaces.AndroidNativeSurfaces
import com.example.tafakkurai.sync.AndroidConnectivity
import io.ktor.client.engine.okhttp.OkHttp
import org.koin.core.context.GlobalContext
import org.koin.dsl.module
import uz.tafakkur.di.initKoin
import uz.tafakkur.network.ApiConfig
import uz.tafakkur.network.PersistentTokenProvider
import uz.tafakkur.network.SecureStore

/** Also bootstraps receiver-only launches: widget actions never depend on an open Activity. */
class TafakkurApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        if (GlobalContext.getOrNull() == null) {
            initKoin(
                if (LocalOnlyMode.enabled) ApiConfig(baseUrl = "https://localhost.invalid/", backendEnabled = false)
                else ApiConfig(baseUrl = BuildConfig.TAFAKKUR_API_BASE_URL),
                OkHttp.create(),
                tokenProvider = PersistentTokenProvider(SecureStore(this)),
                audioPlayer = AndroidAyahAudioPlayer(this),
                audioFileStore = AndroidAudioFileStore(this),
                connectivity = AndroidConnectivity(this),
                languageModel = AndroidOnDeviceLanguageModel(this),
                aiCipher = AndroidLocalAiCipher(),
            ) {
                modules(module {
                    single { DatabaseDriverFactory(this@TafakkurApplication) }
                    single { PrayerLocationManager(this@TafakkurApplication) }
                })
            }
        }
        AndroidNativeSurfaces.install(this)
    }
}
