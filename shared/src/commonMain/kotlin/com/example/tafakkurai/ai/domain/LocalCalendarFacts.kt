package com.example.tafakkurai.ai.domain

import com.example.tafakkurai.habits.dateKeyOf
import com.example.tafakkurai.habits.dayNumberOfKey

sealed interface LocalCalendarFact {
    data class Exact(val date: String, val explicit: Boolean = false) : LocalCalendarFact
    data object NeedsClarification : LocalCalendarFact
    val promptFact: String get() = when (this) {
        is Exact -> "VerifiedDate=$date"
        NeedsClarification -> "VerifiedDate=clarify"
    }
}

/** Only explicit calendar facts are interpreted; absence defaults to the supplied local today. */
object LocalCalendarFacts {
    fun parse(text: String, today: String): LocalCalendarFact {
        require(validDate(today))
        if (text.length > 4000) return LocalCalendarFact.NeedsClarification
        val value = LocalTemporalFacts.normalize(text)
        if (UNSUPPORTED_CALENDAR.containsMatchIn(value)) return LocalCalendarFact.NeedsClarification
        val dates = mutableListOf<String>()
        val covered = mutableListOf<IntRange>()
        var invalid = false
        fun add(match: MatchResult, date: String) {
            covered += match.range
            if (validDate(date)) dates += date else invalid = true
        }
        for (match in ISO.findAll(value)) add(match, match.value)
        for (match in DOTTED.findAll(value)) add(match,
            date(match.groupValues[3], match.groupValues[2], match.groupValues[1]))
        for (match in DAY_MONTH_YEAR.findAll(value)) add(match,
            date(match.groupValues[3], MONTHS.getValue(match.groupValues[2]).toString(), match.groupValues[1]))
        for (match in MONTH_DAY_YEAR.findAll(value)) add(match,
            date(match.groupValues[3], MONTHS.getValue(match.groupValues[1]).toString(), match.groupValues[2]))
        // Dates without a year, slash dates with ambiguous ordering, and incomplete ISO dates are unsupported.
        val remainder = buildString {
            value.forEachIndexed { index, char -> append(if (covered.any { index in it }) ' ' else char) }
        }
        if (INCOMPLETE_DATE.containsMatchIn(remainder)) return LocalCalendarFact.NeedsClarification
        val day = dayNumberOfKey(today) ?: return LocalCalendarFact.NeedsClarification
        RELATIVE.findAll(value).forEach { match ->
            val offset = when (match.value) {
                "bugun", "bugungi", "today", "segodnya" -> 0
                "ertaga", "ertangi", "tomorrow", "zavtra" -> 1
                else -> -1
            }
            dates += dateKeyOf(day + offset)
        }
        if (invalid || dates.distinct().size > 1) return LocalCalendarFact.NeedsClarification
        return LocalCalendarFact.Exact(dates.firstOrNull() ?: today, explicit = dates.isNotEmpty())
    }

    fun ground(intent: ParsedLocalIntent, calendar: LocalCalendarFact, today: String): ParsedLocalIntent {
        val parsed = intent as? ParsedLocalIntent.Action ?: return intent
        val actionDate = when (val action = parsed.value) {
            is ProposedAction.CreateTask -> action.dueDate
            is ProposedAction.LogActivity -> if (action.dueDate == today) action.dueDate else return clarify()
            is ProposedAction.CreateHabit -> return if (calendar is LocalCalendarFact.Exact && calendar.date == today) {
                intent
            } else clarify()
            else -> return intent
        }
        return if (calendar is LocalCalendarFact.Exact && actionDate == calendar.date) intent else clarify()
    }

    internal fun validDate(value: String): Boolean = ISO.matches(value) &&
        value.substring(0, 4).toInt() in 1970..9999 && dayNumberOfKey(value)?.let { dateKeyOf(it) == value } == true
    private fun clarify() = ParsedLocalIntent.Invalid(LocalActionIssue.NEEDS_CLARIFICATION)
    private fun date(year: String, month: String, day: String) = "$year-${month.padStart(2, '0')}-${day.padStart(2, '0')}"
    private val ISO = Regex("(?<![0-9])[0-9]{4}-[0-9]{2}-[0-9]{2}(?![0-9])")
    private val DOTTED = Regex("(?<![0-9])([0-9]{1,2})\\.([0-9]{1,2})\\.([0-9]{4})(?![0-9])")
    private val MONTHS = mapOf(
        "january" to 1, "yanvar" to 1, "yanvarya" to 1, "february" to 2, "fevral" to 2, "fevralya" to 2,
        "march" to 3, "mart" to 3, "marta" to 3, "april" to 4, "aprel" to 4, "aprelya" to 4,
        "may" to 5, "maya" to 5, "june" to 6, "iyun" to 6, "iyunya" to 6, "july" to 7, "iyul" to 7, "iyulya" to 7,
        "august" to 8, "avgust" to 8, "avgusta" to 8, "september" to 9, "sentabr" to 9, "sentyabr" to 9, "sentyabrya" to 9,
        "october" to 10, "oktabr" to 10, "oktyabr" to 10, "oktyabrya" to 10,
        "november" to 11, "noyabr" to 11, "noyabrya" to 11, "december" to 12, "dekabr" to 12, "dekabrya" to 12,
    )
    private val MONTH = "(?:${MONTHS.keys.sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) }})"
    private val DAY_MONTH_YEAR = Regex("(?<![\\p{L}0-9])([0-9]{1,2})[ -]+($MONTH)[ ,.-]+([0-9]{4})(?![0-9])")
    private val MONTH_DAY_YEAR = Regex("(?<![\\p{L}])($MONTH) +([0-9]{1,2})[ ,.-]+([0-9]{4})(?![0-9])")
    private val RELATIVE = Regex("(?<![\\p{L}])(?:bugungi|bugun|ertangi|ertaga|kechagi|kecha|today|tomorrow|yesterday|segodnya|zavtra|vchera)(?![\\p{L}])")
    private val INCOMPLETE_DATE = Regex("[0-9]{1,4}/[0-9]{1,2}(?:/[0-9]{1,4})?|[0-9]{4}-[0-9]{1,2}|" +
        "[0-9]{1,2}[ -]+$MONTH|$MONTH +[0-9]{1,2}")
    private val UNSUPPORTED_CALENDAR = Regex(
        "(?<![\\p{L}])(?:indin|indinga|poslezavtra|pozavchera|day after tomorrow|day before yesterday|" +
            "next (?:week|month|year)|last (?:week|month|year|night)|keyingi hafta|kelasi hafta|" +
            "keyingi oy|kelasi oy|otgan hafta|otgan oy|sleduyushch[\\p{L}]+|" +
            "dushanba|seshanba|chorshanba|payshanba|juma|shanba|yakshanba|monday|tuesday|wednesday|thursday|friday|saturday|sunday|" +
            "ponedelnik|vtornik|sreda|sredu|chetverg|pyatnitsa|subbota|voskresene)(?![\\p{L}])|" +
            "(?:in|cherez) +[\\p{L}0-9 ]{1,18} +(?:days?|weeks?|months?|years?|dney|nedel)|" +
            "[\\p{L}0-9]+ +(?:kun|hafta|oy)(?:dan)? +keyin",
    )
}
