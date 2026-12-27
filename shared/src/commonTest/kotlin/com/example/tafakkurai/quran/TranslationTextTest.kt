package com.example.tafakkurai.quran

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class TranslationTextTest {

    @Test
    fun strayClosingBracketAfterAnInsertionIsDropped() {
        // uz.sodik 78:3 as published: the insertion "(мушрик)" is closed twice.
        assertEquals("у(мушрик)лар унинг", balanceParentheses("у(мушрик)лар) унинг"))
        // uz.sodik 76:27: a closing bracket with no opener inside a word.
        assertEquals("шошган дунёни яхши", balanceParentheses("шошган дунё)ни яхши"))
    }

    @Test
    fun commentaryLeftOpenIsClosedAtTheEnd() {
        // uz.sodik 26:58 and similar: a "(" commentary note that runs to the end unclosed.
        assertEquals("Чиқардик. (Яъни, изоҳ.)", balanceParentheses("Чиқардик. (Яъни, изоҳ."))
        assertEquals("a (b (c))", balanceParentheses("a (b (c"))
    }

    @Test
    fun balancedOrBracketFreeTextIsUntouched() {
        val plain = "In the name of Allah"
        assertSame(plain, balanceParentheses(plain))
        assertEquals("Biror shahar (aholisi) iymon keltirmadi.", balanceParentheses("Biror shahar (aholisi) iymon keltirmadi."))
        assertEquals("", balanceParentheses(""))
    }

    @Test
    fun latinEditionIsRespelledAndRepaired() {
        val latin = translationOf("uz-latn")
        val shown = displayTranslation(latin, "у(мушрик)лар) унинг")
        assertEquals(UzbekLatin.transliterate("у(мушрик)лар унинг"), shown)
        assertEquals(1, shown.count { it == ')' })
    }
}
