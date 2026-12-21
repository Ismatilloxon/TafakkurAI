package com.example.tafakkurai.screens

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TopAppBarState
import com.example.tafakkurai.ui.components.titleHeight
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalMaterial3Api::class)
class TodayTitleTest {
    @Test
    fun usesOnlyTheFirstNameAndHandlesMissingProfiles() {
        assertEquals("Aziz", todayFirstName("  Aziz Karimov "))
        assertEquals("Азиз", todayFirstName("Азиз\tКаримов"))
        assertEquals("", todayFirstName("  "))
        assertEquals("", todayFirstName(null))
    }

    @Test
    fun titleCollapsesToTheBarAndExpandsBackToTheMeasuredGreeting() {
        val state = TopAppBarState(-Float.MAX_VALUE, 0f, 0f)
        assertEquals(96, state.titleHeight(96, 44))
        state.heightOffset -= 26f
        assertEquals(70, state.titleHeight(96, 44))
        state.heightOffset -= 500f
        assertEquals(44, state.titleHeight(96, 44))
        assertEquals(1f, state.collapsedFraction)
        assertEquals(52, state.titleHeight(160, 52))
        state.heightOffset += 500f
        assertEquals(160, state.titleHeight(160, 52))
        assertEquals(0f, state.collapsedFraction, 0.0001f)
    }
}
