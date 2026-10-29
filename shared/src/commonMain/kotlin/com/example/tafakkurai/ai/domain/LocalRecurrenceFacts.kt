package com.example.tafakkurai.ai.domain

/** Recurrence in the user's text is a separate fact from any clock or inferred action. */
sealed interface LocalRecurrenceFact {
    data object None : LocalRecurrenceFact
    data object Daily : LocalRecurrenceFact
    data object Unsupported : LocalRecurrenceFact

    val promptFact: String get() = when (this) {
        None -> "VerifiedRecurrence=none"
        Daily -> "VerifiedRecurrence=daily"
        Unsupported -> "VerifiedRecurrence=unsupported"
    }
}

/** The current habit command supports an untimed daily habit; other schedules need clarification. */
object LocalRecurrenceFacts {
    fun parse(text: String): LocalRecurrenceFact {
        if (text.length > 4000) return LocalRecurrenceFact.Unsupported
        val normalized = LocalTemporalFacts.normalize(text)
        if (UNSUPPORTED.containsMatchIn(normalized)) return LocalRecurrenceFact.Unsupported
        return if (DAILY.containsMatchIn(normalized)) LocalRecurrenceFact.Daily else LocalRecurrenceFact.None
    }

    private const val BOUNDARY_START = "(?<![\\p{L}\\d])"
    private const val BOUNDARY_END = "(?![\\p{L}\\d])"
    private const val DAILY_FORM = "(?:har\\s+kun(?:i)?|every\\s*day|each\\s+day|daily|" +
        "(?:kajdyy|kazhdyy)\\s*den|ejednevno|ezhednevno)"
    private const val WEEKDAY = "(?:dushanba|seshanba|chorshanba|payshanba|juma|shanba|yakshanba|" +
        "monday|tuesday|wednesday|thursday|friday|saturday|sunday|" +
        "ponedelnik[a-z]*|vtornik[a-z]*|sred[a-z]*|chetverg[a-z]*|pyatnits[a-z]*|subbot[a-z]*|voskresen[a-z]*)"
    private const val INTERVAL = "(?:[0-9]+|bir|ikki|uch|tort|besh|olti|yetti|bir necha|one|two|three|four|five|six|seven|" +
        "other|few|several|odin|dva|tri|chetyre|pyat|shest|sem|neskolko)"
    private const val UNIT = "(?:kun[a-z]*|hafta[a-z]*|oy(?:da|lik|iga)?|yil[a-z]*|soat[a-z]*|daqiqa[a-z]*|" +
        "days?|weeks?|months?|years?|hours?|minutes?|den|dnya|dney|nedel[a-z]*|mesyats[a-z]*|god[a-z]*|chas[a-z]*|minut[a-z]*)"

    private val DAILY = Regex(BOUNDARY_START + DAILY_FORM + BOUNDARY_END)
    private val UNSUPPORTED = Regex(
        BOUNDARY_START + "(?:" +
            // Explicit intervals and weekdays take precedence over a daily phrase elsewhere in the request.
            "(?:har|every|each)\\s+(?:$INTERVAL\\s+(?:$UNIT|$WEEKDAY)|" +
                "(?:hafta|oy|yil|soat|daqiqa)[a-z]*|weeks?|months?|years?|hours?|minutes?|$WEEKDAY)|" +
            "(?:(?:kajd|kazhd)(?:yy|uyu|aya|oe|ye))\\s+(?:$INTERVAL\\s+$UNIT|nedel[a-z]*|mesyats[a-z]*|god[a-z]*|chas[a-z]*|$WEEKDAY)|" +
            "(?:haftalik|oylik|yillik|weekly|monthly|yearly|annually|hourly|weekdays?|weekends?|" +
                "ejenedelno|ejemesyachno|ejegodno|ezhenedelno|ezhemesyachno|ezhegodno)|" +
            "(?:ish|dam olish)\\s+kunlari|kun\\s*ora|$WEEKDAY\\s+kunlari|po\\s+$WEEKDAY|" +
            "(?:mondays|tuesdays|wednesdays|thursdays|fridays|saturdays|sundays)|" +
            "(?:raz|$INTERVAL\\s+raza?)\\s+v\\s+(?:nedel[a-z]*|mesyats[a-z]*|god[a-z]*)|" +
            "(?:$UNIT)\\s+$INTERVAL\\s+marta|" +
            "(?:once|twice|$INTERVAL\\s+times)\\s+(?:a|per)\\s+(?:day|week|month|year)|" +
            "(?:once|twice|dvajdy|dvazhdy|$INTERVAL\\s+(?:times|marta|raza?))\\s+$DAILY_FORM|" +
            "(?:takrorlan[a-z]*|takrorla[a-z]*|muntazam|recurring|recurrent|repeats?|repeating|" +
                "povtorya[a-z]*|regulyarno)|" +
            // Exceptions or multiple occurrences cannot be represented by a plain daily habit.
            "(?:not|ne)\\s+$DAILY_FORM|$DAILY_FORM\\s+emas|" +
            "$DAILY_FORM[^.!?\\n]{0,64}(?:except|krome|tashqari|twice|dvajdy|dvazhdy|$INTERVAL\\s+(?:times|marta|raza?))" +
            ")" + BOUNDARY_END,
    )
}
