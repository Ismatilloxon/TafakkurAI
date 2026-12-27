package com.example.tafakkurai.social.data

import com.example.tafakkurai.flashcards.epochMillis
import com.example.tafakkurai.prayer.deviceDateKey
import com.example.tafakkurai.prayer.deviceTimeZoneId
import com.example.tafakkurai.sync.activityUuidV4
import uz.tafakkur.domain.model.SocialCommand

/** A fresh identity for one social intention, attributed to the device's own civil day. */
fun newSocialCommand(): SocialCommand = SocialCommand(
    eventId = activityUuidV4(),
    localDate = deviceDateKey(),
    timezone = deviceTimeZoneId(),
    occurredAt = epochMillis(),
)
