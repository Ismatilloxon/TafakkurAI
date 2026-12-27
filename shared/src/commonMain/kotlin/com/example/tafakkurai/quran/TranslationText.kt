package com.example.tafakkurai.quran

/**
 * Repairs unbalanced round brackets in a published translation, without changing a word.
 *
 * A few editions carry typesetting slips around the translator's insertions: uz.sodik 78:3 has
 * "у(мушрик)лар)" and several commentary notes open with "(" and never close. On a card or a
 * Lock Screen widget the stray mark reads as a rendering bug. A closing bracket with no opener is
 * dropped; an opener left unclosed is closed at the end, where every such note in the edition
 * ends. Balanced text comes back unchanged.
 */
fun balanceParentheses(text: String): String {
    if ('(' !in text && ')' !in text) return text
    val out = StringBuilder(text.length + 2)
    var depth = 0
    for (ch in text) {
        when (ch) {
            '(' -> { depth++; out.append(ch) }
            ')' -> if (depth > 0) { depth--; out.append(ch) }
            else -> out.append(ch)
        }
    }
    repeat(depth) { out.append(')') }
    return out.toString()
}

/** The translation as shown: respelled for a Latin-script edition, brackets repaired. */
internal fun displayTranslation(edition: TranslationEdition, text: String): String =
    balanceParentheses(if (edition.toUzbekLatin) UzbekLatin.transliterate(text) else text)
