package com.example.tafakkurai.onboarding

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.ui.AppearanceMode
import com.example.tafakkurai.ui.LocalTf
import com.example.tafakkurai.ui.Overline
import com.example.tafakkurai.ui.TfColors
import com.example.tafakkurai.ui.TfText
import com.example.tafakkurai.ui.TfThemes
import com.example.tafakkurai.ui.components.TfPaletteGrid
import com.example.tafakkurai.ui.components.TfRadioIndicator
import com.example.tafakkurai.ui.components.TfSetupScaffold
import com.example.tafakkurai.ui.pressScale

/**
 * Second setup step: automatic, light or dark, then the palette ("design system") for each
 * brightness that mode can show. [onSelect] and [onSelectPalette] preview across the whole
 * app without storing; [onChoose] stores the final picks. Each mode tile is a miniature
 * screen drawn from the currently picked [lightTheme]/[darkTheme] palettes, so what is shown
 * is what will be used.
 */
@Composable
fun ThemeScreen(
    selected: String,
    lightTheme: String,
    darkTheme: String,
    onSelect: (String) -> Unit,
    onSelectPalette: (mode: String, key: String) -> Unit,
    onChoose: () -> Unit,
) {
    val c = LocalTf.current
    val light = TfThemes.getValue(lightTheme)
    val dark = TfThemes.getValue(darkTheme)
    TfSetupScaffold(
        step = 2,
        totalSteps = SETUP_STEPS,
        title = tr("theme.title"),
        subtitle = tr("theme.subtitle"),
        primaryLabel = tr("setup.continue"),
        onPrimary = onChoose,
    ) {
        // Equal-height tiles so the radios line up even when one detail wraps to two lines.
        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            listOf(
                ThemeOption(AppearanceMode.SYSTEM, "appearance.system", "theme.option.system.detail"),
                ThemeOption(AppearanceMode.LIGHT, "appearance.light", "theme.option.light.detail"),
                ThemeOption(AppearanceMode.DARK, "appearance.dark", "theme.option.dark.detail"),
            ).forEach { option ->
                ThemeTile(
                    option = option,
                    selected = option.mode == selected,
                    light = light,
                    dark = dark,
                    onClick = { onSelect(option.mode) },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        TfText(
            tr("theme.palette.title"),
            color = c.fg, size = 20f, weight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 32.dp).semantics { heading() },
        )
        TfText(
            tr("theme.palette.subtitle"),
            color = c.fg2, size = 13.5f, lineHeight = 1.45f,
            modifier = Modifier.padding(top = 6.dp, bottom = 16.dp),
        )
        // Automatic switches between both palettes, so both are offered for picking.
        val sections = when (selected) {
            AppearanceMode.LIGHT -> listOf(AppearanceMode.LIGHT)
            AppearanceMode.DARK -> listOf(AppearanceMode.DARK)
            else -> listOf(AppearanceMode.DARK, AppearanceMode.LIGHT)
        }
        Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
            sections.forEach { mode ->
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (sections.size > 1) {
                        Overline(tr(if (mode == AppearanceMode.LIGHT) "appearance.light" else "appearance.dark"))
                    }
                    TfPaletteGrid(
                        mode = mode,
                        selected = if (mode == AppearanceMode.LIGHT) lightTheme else darkTheme,
                        onSelect = { key -> onSelectPalette(mode, key) },
                    )
                }
            }
        }
    }
}

private data class ThemeOption(val mode: String, val titleKey: String, val detailKey: String)

@Composable
private fun ThemeTile(
    option: ThemeOption,
    selected: Boolean,
    light: TfColors,
    dark: TfColors,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val c = LocalTf.current
    val shape = RoundedCornerShape(16.dp)
    val borderColor by animateColorAsState(if (selected) c.accent else c.line, tween(180))
    val borderWidth by animateDpAsState(if (selected) 2.dp else 1.dp, tween(180))
    Column(
        modifier
            .fillMaxHeight()
            .then(pressScale(onClick, 0.97f))
            .semantics(mergeDescendants = true) {
                role = Role.RadioButton
                this.selected = selected
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Canvas(
            Modifier.fillMaxWidth().aspectRatio(0.62f).clip(shape).border(borderWidth, borderColor, shape),
        ) {
            when (option.mode) {
                AppearanceMode.LIGHT -> miniScreen(light)
                AppearanceMode.DARK -> miniScreen(dark)
                // Half and half: automatic is literally both, depending on the phone.
                else -> {
                    miniScreen(light)
                    clipRect(left = size.width / 2f) { miniScreen(dark) }
                }
            }
        }
        TfText(
            tr(option.titleKey),
            color = c.fg, size = 14.5f, weight = FontWeight.SemiBold, align = TextAlign.Center,
            modifier = Modifier.padding(top = 12.dp),
        )
        TfText(
            tr(option.detailKey),
            color = c.fg3, size = 12f, lineHeight = 1.35f, align = TextAlign.Center, maxLines = 2,
            modifier = Modifier.padding(top = 3.dp, bottom = 10.dp),
        )
        Spacer(Modifier.weight(1f))
        TfRadioIndicator(selected)
    }
}

/** A schematic home screen — heading, two cards, primary button — in palette [p]. */
private fun DrawScope.miniScreen(p: TfColors) {
    val w = size.width
    val h = size.height
    val pad = w * 0.12f
    val inner = w - pad * 2
    val bar = CornerRadius(w * 0.03f)
    val card = CornerRadius(w * 0.08f)

    drawRect(p.bg1)
    drawRoundRect(p.fg.copy(alpha = 0.85f), Offset(pad, h * 0.11f), Size(w * 0.46f, h * 0.042f), bar)
    drawRoundRect(p.fg3, Offset(pad, h * 0.185f), Size(w * 0.62f, h * 0.026f), bar)

    drawRoundRect(p.card, Offset(pad, h * 0.28f), Size(inner, h * 0.25f), card)
    drawCircle(p.accent, radius = w * 0.075f, center = Offset(pad + w * 0.15f, h * 0.405f))
    drawRoundRect(p.fg2, Offset(pad + w * 0.29f, h * 0.375f), Size(w * 0.32f, h * 0.024f), bar)
    drawRoundRect(p.fg3, Offset(pad + w * 0.29f, h * 0.42f), Size(w * 0.2f, h * 0.02f), bar)

    drawRoundRect(p.card, Offset(pad, h * 0.57f), Size(inner, h * 0.15f), card)
    drawRoundRect(p.gold, Offset(pad + w * 0.08f, h * 0.633f), Size(w * 0.38f, h * 0.024f), bar)

    drawRoundRect(p.accent, Offset(pad, h * 0.8f), Size(inner, h * 0.075f), CornerRadius(w * 0.06f))
}
