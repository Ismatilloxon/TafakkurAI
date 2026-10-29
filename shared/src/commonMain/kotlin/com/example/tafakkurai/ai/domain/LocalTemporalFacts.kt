package com.example.tafakkurai.ai.domain

/** A bounded fact from the user's text, independent of intent classification or model output. */
sealed interface LocalClockFact {
    data object None : LocalClockFact
    data object NeedsClarification : LocalClockFact
    data class Exact(val time: String) : LocalClockFact

    val promptFact: String get() = when (this) {
        None -> "VerifiedClock=none"
        NeedsClarification -> "VerifiedClock=clarify"
        is Exact -> "VerifiedClock=$time"
    }
}

/** Recognizes only explicit clocks; counts, dates, durations and study ranges are never guessed as clocks. */
object LocalTemporalFacts {
    fun parse(text: String): LocalClockFact {
        if (text.length > 4000) return LocalClockFact.NeedsClarification
        val normalized = normalize(text)
        if (UNSUPPORTED_TIME.containsMatchIn(normalized)) return LocalClockFact.NeedsClarification
        val candidates = mutableListOf<ClockCandidate>()
        fun add(match: MatchResult, hour: Int?, period: String?, minutes: Int = 0, explicit24: Boolean = false) {
            if (candidates.any { it.range.first <= match.range.last && match.range.first <= it.range.last }) return
            val resolved = resolveHour(hour, period, explicit24)
            val before = normalized.substring(maxOf(0, match.range.first - 32), match.range.first)
            val after = normalized.substring(match.range.last + 1, minOf(normalized.length, match.range.last + 33))
            val qualified = CLOCK_QUALIFIER_PREFIX.containsMatchIn(before) || CLOCK_QUALIFIER_SUFFIX.containsMatchIn(after)
            candidates += ClockCandidate(match.range, resolved?.takeIf { minutes in 0..59 && !qualified }
                ?.let { "${it.toString().padStart(2, '0')}:${minutes.toString().padStart(2, '0')}" })
        }
        for (match in PERIOD_PREFIX.findAll(normalized)) {
            add(match, hourOf(match.groupValues[2]), match.groupValues[1])
        }
        for (match in PERIOD_SUFFIX.findAll(normalized)) {
            add(match, hourOf(match.groupValues[1]), match.groupValues[2])
        }
        for (match in NUMERIC_CLOCK.findAll(normalized)) {
            val before = normalized.substring(maxOf(0, match.range.first - 32), match.range.first)
            // An exact scripture coordinate is source scope, not a scheduled time.
            val after = normalized.substring(match.range.last + 1, minOf(normalized.length, match.range.last + 33))
            if (SCRIPTURE_PREFIX.containsMatchIn(before) || SCRIPTURE_SUFFIX.containsMatchIn(after)) continue
            val period = ADJACENT_PERIOD_PREFIX.find(before)?.groupValues?.get(1)
                ?: ADJACENT_PERIOD_SUFFIX.find(after)?.groupValues?.get(1)
            if (CLOCK_QUALIFIER_PREFIX.containsMatchIn(before) || CLOCK_QUALIFIER_SUFFIX.containsMatchIn(after)) {
                candidates += ClockCandidate(match.range, null)
            } else {
                add(match, match.groupValues[1].takeIf { it.length <= 2 }?.toIntOrNull(), period,
                    match.groupValues[2].takeIf { it.length == 2 }?.toIntOrNull() ?: -1, explicit24 = true)
            }
        }
        for (match in EXPLICIT_HOUR.findAll(normalized)) {
            add(match, hourOf(match.groupValues[1]), null)
        }
        if (candidates.any { it.time == null }) return LocalClockFact.NeedsClarification
        val times = candidates.mapNotNull { it.time }.distinct()
        return when {
            times.size > 1 -> LocalClockFact.NeedsClarification
            times.size == 1 -> LocalClockFact.Exact(times.single())
            UNKNOWN_CLOCK_CUE.containsMatchIn(normalized) -> LocalClockFact.NeedsClarification
            else -> LocalClockFact.None
        }
    }

    /** A missing optional time can be supplied by a verified fact; contradictory/invented times never preview. */
    fun ground(
        intent: ParsedLocalIntent,
        clock: LocalClockFact,
        recurrence: LocalRecurrenceFact = LocalRecurrenceFact.None,
    ): ParsedLocalIntent {
        val parsed = intent as? ParsedLocalIntent.Action ?: return intent
        if (parsed.value is ProposedAction.CreateHabit) return if (
            clock == LocalClockFact.None && recurrence != LocalRecurrenceFact.Unsupported
        ) intent else clarify()
        val task = parsed.value as? ProposedAction.CreateTask ?: return intent
        if (recurrence != LocalRecurrenceFact.None) return clarify()
        return when (clock) {
            LocalClockFact.NeedsClarification -> clarify()
            LocalClockFact.None -> if (task.dueTime.isEmpty()) intent else clarify()
            is LocalClockFact.Exact -> when (task.dueTime) {
                "" -> ParsedLocalIntent.Action(task.copy(dueTime = clock.time))
                clock.time -> intent
                else -> clarify()
            }
        }
    }

    private fun clarify() = ParsedLocalIntent.Invalid(LocalActionIssue.NEEDS_CLARIFICATION)
    private data class ClockCandidate(val range: IntRange, val time: String?)

    private fun hourOf(value: String): Int? = value.toIntOrNull() ?: HOURS[value]
    private fun resolveHour(hour: Int?, period: String?, explicit24: Boolean): Int? {
        if (hour == null || hour !in 0..23) return null
        val kind = period?.let { when (it) {
            "ertalab", "ertalabki", "tonggi", "morning", "in the morning", "utrom", "utra", "am", "a.m." -> "am"
            "kechki", "kechqurun", "oqshom", "oqshomgi", "tushdan keyin", "tushdan keyingi",
            "evening", "afternoon", "in the evening", "in the afternoon", "vecherom", "vechera", "dnya", "pm", "p.m." -> "pm"
            "tungi", "night", "at night", "nochyu", "nochi" -> "night"
            else -> return null
        } }
        return when (kind) {
            "am" -> when { hour in 1..11 -> hour; hour == 0 || hour == 12 -> 0; else -> null }
            "pm" -> when { hour in 1..11 -> hour + 12; hour in 12..23 -> hour; else -> null }
            // "Night at ten" is clear; "night at two" may mean a different civil date.
            "night" -> when { hour in 6..11 -> hour + 12; hour in 18..23 -> hour; else -> null }
            else -> if (explicit24 || hour == 0 || hour in 13..23) hour else null
        }
    }

    internal fun normalize(value: String): String = buildString {
        value.lowercase().forEach { char ->
            if (char in "'ʻʼ‘’`ьъ") return@forEach
            append(CYRILLIC[char] ?: char.toString())
        }
    }.replace(Regex("\\s+"), " ")

    private val CYRILLIC = mapOf('а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'д' to "d", 'е' to "e",
        'ё' to "yo", 'ж' to "j", 'з' to "z", 'и' to "i", 'й' to "y", 'к' to "k", 'л' to "l", 'м' to "m",
        'н' to "n", 'о' to "o", 'п' to "p", 'р' to "r", 'с' to "s", 'т' to "t", 'у' to "u", 'ф' to "f",
        'х' to "x", 'ц' to "ts", 'ч' to "ch", 'ш' to "sh", 'щ' to "shch", 'ы' to "y", 'э' to "e",
        'ю' to "yu", 'я' to "ya", 'қ' to "q", 'ғ' to "g", 'ҳ' to "h", 'ў' to "o")
    private val HOURS = mapOf(
        "bir" to 1, "ikki" to 2, "uch" to 3, "tort" to 4, "besh" to 5, "olti" to 6, "yetti" to 7,
        "sakkiz" to 8, "toqqiz" to 9, "on" to 10, "on bir" to 11, "on ikki" to 12,
        "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "seven" to 7,
        "eight" to 8, "nine" to 9, "ten" to 10, "eleven" to 11, "twelve" to 12,
        "odin" to 1, "dva" to 2, "tri" to 3, "chetyre" to 4, "pyat" to 5, "shest" to 6,
        "sem" to 7, "vosem" to 8, "devyat" to 9, "desyat" to 10, "odinnadtsat" to 11, "dvenadtsat" to 12,
    )
    private val HOUR = "(?:${HOURS.keys.sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) }}|[0-9]{1,2})"
    private const val PERIOD = "(?:tushdan keyingi|tushdan keyin|in the afternoon|in the evening|in the morning|at night|" +
        "ertalabki|ertalab|tonggi|kechqurun|kechki|oqshomgi|oqshom|tungi|morning|afternoon|evening|night|" +
        "vecherom|vechera|utrom|utra|dnya|nochyu|nochi|a\\.m\\.|p\\.m\\.|am|pm)"
    private val PERIOD_PREFIX = Regex("(?<![\\p{L}])($PERIOD)\\s+(?:(?:soat|at|v)\\s+)?($HOUR)(?:da)?(?![\\p{L}\\d:])")
    private val PERIOD_SUFFIX = Regex("(?<![\\p{L}\\d:])($HOUR)(?:da)?\\s*($PERIOD)(?![\\p{L}])")
    private val NUMERIC_CLOCK = Regex("(?<![\\p{L}\\d])([0-9]{1,3}):([0-9]{1,2})(?![0-9])")
    private val EXPLICIT_HOUR = Regex("(?<![\\p{L}])(?:soat|at|v)\\s+($HOUR)(?:da)?(?![\\p{L}\\d:])")
    private val ADJACENT_PERIOD_PREFIX = Regex("($PERIOD)\\s+(?:(?:soat|at|v)\\s+)?$")
    private val ADJACENT_PERIOD_SUFFIX = Regex("^(?:da)?\\s*($PERIOD)(?![\\p{L}])")
    private val SCRIPTURE_PREFIX = Regex("(?:surah?|quran|oyat|ayah|verse|sura|ayat)\\s*$")
    private val SCRIPTURE_SUFFIX = Regex("^\\s*(?:oyat|ayah|verse|surah?|sura|ayat)[\\p{L}]*(?![\\p{L}])")
    private val CLOCK_QUALIFIER_PREFIX = Regex("(?:around|about|after|before|taxminan|posle|do)\\s*$")
    private val CLOCK_QUALIFIER_SUFFIX = Regex("^(?:dan\\s+(?:keyin|oldin)|ga\\s+yaqin|\\s+atrofida)")
    private val UNKNOWN_CLOCK_CUE = Regex("(?<![\\p{L}])soat\\s+[0-9]+|(?:kechki|ertalabki|tonggi|tungi)\\s+(?:soat\\s+)?$HOUR")
    private val UNSUPPORTED_TIME = Regex(
        "(?:bomdod|fajr|asr|shom|maghrib|xufton|isha)[\\p{L} ]{0,20}(?:keyin|oldin|after|before|posle)|" +
            "(?:after|before|posle)\\s+(?:bomdod|fajr|asr|shom|maghrib|xufton|isha)|" +
            "(?:in|cherez)\\s+$HOUR\\s+(?:hours?|minutes?|chas|minut)|$HOUR\\s+(?:soat|daqiqa)(?:dan)?\\s+keyin",
    )
}
