package com.example.tafakkurai.profile.data

import com.example.tafakkurai.AppPrefs
import com.example.tafakkurai.i18n.Language
import com.example.tafakkurai.progression.data.LocalProgressionRepository
import com.example.tafakkurai.spiritual.PrefPersistence
import uz.tafakkur.domain.model.Me
import uz.tafakkur.domain.model.UserProfile

/** Reads the device profile and progression from their existing local sources of truth. */
class LocalProfileReader(
    private val prefs: PrefPersistence,
    private val progression: LocalProgressionRepository,
) {
    fun read(): Me {
        val uid = prefs.get(AppPrefs.USER_ID)?.takeIf(String::isNotBlank) ?: throw LocalProfileUnavailable()
        return Me(
            user = UserProfile(
                uid = uid,
                displayName = prefs.get(AppPrefs.DISPLAY_NAME).orEmpty(),
                email = null,
                phone = null,
                photoUrl = null, // Avatar bytes are owned and observed by ProfilePhotoRepository.
                provider = "local",
                handle = "",
                gender = null,
                birthDate = null,
                city = null,
                country = null,
                languageTag = Language.from(prefs.get(AppPrefs.LANGUAGE)).code,
                madhab = "",
                calcMethod = "",
                interests = emptyList(),
                onboardingComplete = prefs.get(AppPrefs.ONBOARDING_SEEN) == "1",
                needsPhone = false,
                needsEmail = false,
            ),
            gamification = progression.snapshot(),
        )
    }
}

class LocalProfileUnavailable : Exception()
