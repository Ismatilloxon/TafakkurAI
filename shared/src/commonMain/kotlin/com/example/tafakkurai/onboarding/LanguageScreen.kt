package com.example.tafakkurai.onboarding

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.example.tafakkurai.i18n.Language
import com.example.tafakkurai.i18n.LocalStrings
import com.example.tafakkurai.i18n.Strings
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.ui.components.TfChoiceGroup
import com.example.tafakkurai.ui.components.TfRadioRow
import com.example.tafakkurai.ui.components.TfSetupScaffold

/**
 * First screen on a fresh install, before the theme step and the welcome carousel —
 * everything after it is written in whichever language is picked here.
 *
 * Each option previews itself: tapping a language re-renders this screen in it immediately,
 * so the choice can be judged before it is committed. Names are always in the language
 * itself, since someone who cannot read the current interface language must still find
 * their own.
 */
@Composable
fun LanguageScreen(initial: Language, onChoose: (Language) -> Unit) {
    var selected by remember { mutableStateOf(initial) }

    // Local preview: the labels below follow the highlighted option, not the saved one.
    CompositionLocalProvider(LocalStrings provides Strings.of(selected)) {
        TfSetupScaffold(
            step = 1,
            totalSteps = SETUP_STEPS,
            title = tr("lang.title"),
            subtitle = tr("lang.subtitle"),
            primaryLabel = tr("lang.continue"),
            onPrimary = { onChoose(selected) },
        ) {
            TfChoiceGroup {
                Language.entries.forEachIndexed { index, language ->
                    TfRadioRow(
                        title = language.nativeName,
                        // "English — English" says nothing twice; drop the echo.
                        detail = tr(language.detailKey).takeIf { it != language.nativeName },
                        selected = language == selected,
                        onClick = { selected = language },
                        showDivider = index < Language.entries.lastIndex,
                    )
                }
            }
        }
    }
}

/** Language, then theme. */
internal const val SETUP_STEPS = 2
