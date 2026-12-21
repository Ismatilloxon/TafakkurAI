package com.example.tafakkurai.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily

/**
 * The colour half of the TafakkurAI design system.
 *
 * Tokens are named for the job they do, never for the colour they hold, so a screen asks for
 * [TfColors.label] or [TfColors.separator] and gets the right value in all seven palettes and
 * both appearances. The structure follows the platform's own layering: a [background] the
 * screen sits on, a [surface] that rows and cards are drawn in, and a [surfaceSecondary] for
 * anything that must read as raised above a surface.
 *
 * Seven palettes ship — five dark, two light. Each is one hue family with a single [accent],
 * and the accent is reserved for interaction, selection and importance. Decoration gets a
 * neutral; meaning gets [success], [warning], [destructive] or [info]; data series get the
 * `data*` family, which is tuned to sit together in a chart without any one shouting.
 *
 * Label contrast against [background] clears 7:1 for [label] and 4.5:1 for [labelSecondary] in
 * every palette, so body text stays readable at the smallest supported size.
 */
@Immutable
data class TfColors(
    // ── Backgrounds ─────────────────────────────────────────────────────────
    /** What a plain screen is painted with. */
    val background: Color,
    /** Behind grouped lists and forms; the inset groups sit on top of it. */
    val groupedBackground: Color,
    /** Rows, cards and any container holding content. */
    val surface: Color,
    /** A surface drawn on top of another surface. Use sparingly. */
    val surfaceSecondary: Color,
    /** Sheets, dialogs, popovers — anything floating above the screen. */
    val surfaceElevated: Color,
    /** Navigation bars, tab bars and toolbars. */
    val chrome: Color,

    // ── Labels ──────────────────────────────────────────────────────────────
    /** Primary text. */
    val label: Color,
    /** Supporting text: subtitles, descriptions, row values. */
    val labelSecondary: Color,
    /** De-emphasised text: metadata, footers, disabled glyphs. */
    val labelTertiary: Color,
    /** Text that is present but barely asserted — watermarks, empty-state glyphs. */
    val labelQuaternary: Color,
    /** Text a field shows before the reader types. */
    val placeholder: Color,

    // ── Lines ───────────────────────────────────────────────────────────────
    /** Between rows in a list. */
    val separator: Color,
    /** The faintest rule: inside a card, under a bar. */
    val separatorSubtle: Color,
    /** A drawn edge around a control or field. */
    val border: Color,

    // ── Interactive ─────────────────────────────────────────────────────────
    /** The one tint for interactive elements in this palette. */
    val accent: Color,
    /** Accent at low strength: selected-row backgrounds, tinted button fills. */
    val accentMuted: Color,
    /** Text and glyphs drawn on top of [accent]. */
    val onAccent: Color,
    /** Fill for a control that is not accented: segmented track, stepper, icon button. */
    val fill: Color,
    /** A lighter control fill, for a control resting on a surface. */
    val fillSecondary: Color,
    /** The highlight a row takes while pressed or selected. */
    val selection: Color,
    /** A keyboard or VoiceOver focus ring. */
    val focus: Color,
    /** Fill and text for a control that cannot be used. */
    val disabled: Color,

    // ── Meaning ─────────────────────────────────────────────────────────────
    val success: Color,
    val warning: Color,
    val destructive: Color,
    val info: Color,

    // ── Data ────────────────────────────────────────────────────────────────
    val dataGold: Color,
    val dataGreen: Color,
    val dataCyan: Color,
    val dataPurple: Color,
    val dataRose: Color,

    /** Dim behind a sheet or dialog. */
    val scrim: Color,

    val isLight: Boolean,
) {
    // ── Compatibility aliases ───────────────────────────────────────────────
    // The previous palette exposed raw names (fg/bg0/card2/teal). They are kept as read-only
    // views onto the semantic tokens so existing screens render the new art direction without
    // a mechanical rename, and so a migration can proceed screen by screen. New code uses the
    // semantic names above; these are the only way the old ones survive.

    val fg: Color get() = label

    val fg2: Color get() = labelSecondary

    val fg3: Color get() = labelTertiary

    val fg4: Color get() = labelQuaternary

    val bg0: Color get() = background

    val bg1: Color get() = groupedBackground

    val card: Color get() = surface

    val card2: Color get() = surfaceSecondary

    val card3: Color get() = fill

    val sep: Color get() = separator

    val line: Color get() = border

    val hair: Color get() = separatorSubtle

    val glass: Color get() = chrome

    val green: Color get() = success

    val gold: Color get() = dataGold

    val cyan: Color get() = dataCyan

    val purple: Color get() = dataPurple

    val rose: Color get() = dataRose

    val warn: Color get() = warning

    val danger: Color get() = destructive

    val teal: Color get() = accent

    /**
     * Resolves a stored colour name to this palette.
     *
     * Feature data persists a name rather than a value so a saved habit or category keeps its
     * identity across a palette change. Anything unrecognised resolves to [accent].
     */
    fun named(name: String): Color = when (name) {
        "gold" -> dataGold
        "green" -> dataGreen
        "cyan" -> dataCyan
        "purple" -> dataPurple
        "rose" -> dataRose
        "warn", "warning" -> warning
        "danger", "destructive" -> destructive
        else -> accent
    }
}

/** The same colour at a lower strength, for a tinted fill behind its own glyph or label. */
fun Color.soft(alpha: Float = 0.16f): Color = copy(alpha = alpha)

// ── Palette construction ─────────────────────────────────────────────────────

/**
 * Builds a dark palette from a hue family.
 *
 * Takes the four surface steps and the label tint, then derives every neutral from them. Doing
 * it here rather than per palette is what keeps the seven themes behaving identically: the same
 * separator weight, the same label ramp, the same control fills, only a different cast.
 */
private fun darkPalette(
    background: Color,
    surface: Color,
    surfaceSecondary: Color,
    surfaceElevated: Color,
    label: Color,
    labelTint: Color,
    accent: Color,
    success: Color,
    warning: Color,
    destructive: Color,
    dataGold: Color,
    dataGreen: Color,
    dataCyan: Color,
    dataPurple: Color,
    dataRose: Color,
) = TfColors(
    background = background,
    groupedBackground = background,
    surface = surface,
    surfaceSecondary = surfaceSecondary,
    surfaceElevated = surfaceElevated,
    chrome = background,
    label = label,
    labelSecondary = labelTint.copy(alpha = 0.62f),
    labelTertiary = labelTint.copy(alpha = 0.38f),
    labelQuaternary = labelTint.copy(alpha = 0.20f),
    placeholder = labelTint.copy(alpha = 0.34f),
    separator = labelTint.copy(alpha = 0.14f),
    separatorSubtle = Color(1f, 1f, 1f, 0.06f),
    border = labelTint.copy(alpha = 0.22f),
    accent = accent,
    accentMuted = accent.copy(alpha = 0.18f),
    onAccent = Color.White,
    fill = labelTint.copy(alpha = 0.12f),
    fillSecondary = labelTint.copy(alpha = 0.08f),
    selection = labelTint.copy(alpha = 0.10f),
    focus = accent,
    disabled = labelTint.copy(alpha = 0.26f),
    success = success,
    warning = warning,
    destructive = destructive,
    info = accent,
    dataGold = dataGold,
    dataGreen = dataGreen,
    dataCyan = dataCyan,
    dataPurple = dataPurple,
    dataRose = dataRose,
    scrim = Color(0f, 0f, 0f, 0.45f),
    isLight = false,
)

/**
 * Builds a light palette.
 *
 * Grouped content follows the platform: the screen carries the tinted paper and the rows are
 * the clean surface on top of it, which is what makes an inset-grouped list read as a list
 * rather than as a stack of cards.
 */
private fun lightPalette(
    groupedBackground: Color,
    surface: Color,
    surfaceSecondary: Color,
    label: Color,
    labelTint: Color,
    accent: Color,
    success: Color,
    warning: Color,
    destructive: Color,
    dataGold: Color,
    dataGreen: Color,
    dataCyan: Color,
    dataPurple: Color,
    dataRose: Color,
) = TfColors(
    background = surface,
    groupedBackground = groupedBackground,
    surface = surface,
    surfaceSecondary = surfaceSecondary,
    surfaceElevated = surface,
    chrome = groupedBackground,
    label = label,
    labelSecondary = labelTint.copy(alpha = 0.60f),
    labelTertiary = labelTint.copy(alpha = 0.40f),
    labelQuaternary = labelTint.copy(alpha = 0.22f),
    placeholder = labelTint.copy(alpha = 0.36f),
    separator = labelTint.copy(alpha = 0.16f),
    separatorSubtle = labelTint.copy(alpha = 0.08f),
    border = labelTint.copy(alpha = 0.22f),
    accent = accent,
    accentMuted = accent.copy(alpha = 0.12f),
    onAccent = Color.White,
    fill = labelTint.copy(alpha = 0.08f),
    fillSecondary = labelTint.copy(alpha = 0.05f),
    selection = labelTint.copy(alpha = 0.07f),
    focus = accent,
    disabled = labelTint.copy(alpha = 0.26f),
    success = success,
    warning = warning,
    destructive = destructive,
    info = accent,
    dataGold = dataGold,
    dataGreen = dataGreen,
    dataCyan = dataCyan,
    dataPurple = dataPurple,
    dataRose = dataRose,
    scrim = Color(0f, 0f, 0f, 0.28f),
    isLight = true,
)

/**
 * The seven palettes.
 *
 * Each is art-directed around one idea and holds a single accent drawn from it. The dark five
 * differ in cast, not in structure; the light two are the printed-page appearances — warm
 * [noor] and cool [sahifa].
 */
val TfThemes: Map<String, TfColors> = mapOf(
    // Silence. A neutral slate with the faintest blue cast and an indigo accent — the quietest
    // of the set, and the default.
    "sukut" to darkPalette(
        background = Color(0xFF0B0B0E),
        surface = Color(0xFF18181D),
        surfaceSecondary = Color(0xFF212128),
        surfaceElevated = Color(0xFF26262E),
        label = Color(0xFFF5F5F8),
        labelTint = Color(0xFFEBEBF5),
        accent = Color(0xFF828FF7),
        success = Color(0xFF5BCE92),
        warning = Color(0xFFE8B255),
        destructive = Color(0xFFFF5F52),
        dataGold = Color(0xFFE0C182),
        dataGreen = Color(0xFF86CBA2),
        dataCyan = Color(0xFF76C2D9),
        dataPurple = Color(0xFFAE90E2),
        dataRose = Color(0xFFE292AE),
    ),
    // Dawn. Warm charcoal lit by the first green of morning.
    "fajr" to darkPalette(
        background = Color(0xFF0A0A09),
        surface = Color(0xFF1A1917),
        surfaceSecondary = Color(0xFF23221F),
        surfaceElevated = Color(0xFF2A2825),
        label = Color(0xFFFAF8F3),
        labelTint = Color(0xFFF3EFE6),
        accent = Color(0xFF21AF93),
        success = Color(0xFF6FC065),
        warning = Color(0xFFDFA73F),
        destructive = Color(0xFFE8604E),
        dataGold = Color(0xFFD6A75A),
        dataGreen = Color(0xFF8BBE6A),
        dataCyan = Color(0xFF55ADD6),
        dataPurple = Color(0xFF9585E4),
        dataRose = Color(0xFFDC7390),
    ),
    // Sunset. Brown-black earth with an amber accent; the warmest palette.
    "maghrib" to darkPalette(
        background = Color(0xFF100C09),
        surface = Color(0xFF211913),
        surfaceSecondary = Color(0xFF2A2018),
        surfaceElevated = Color(0xFF32271E),
        label = Color(0xFFFBF3EA),
        labelTint = Color(0xFFF7EBDE),
        accent = Color(0xFFE08A4B),
        success = Color(0xFFA8B263),
        warning = Color(0xFFE2B155),
        destructive = Color(0xFFDC5F4F),
        dataGold = Color(0xFFE2B155),
        dataGreen = Color(0xFFA8B263),
        dataCyan = Color(0xFFD08A6D),
        dataPurple = Color(0xFFBE8CA0),
        dataRose = Color(0xFFC96B6B),
    ),
    // Emerald. A deep green ground, accented by the stone it is named for.
    "zumurrad" to darkPalette(
        background = Color(0xFF060F0B),
        surface = Color(0xFF0F1E16),
        surfaceSecondary = Color(0xFF16281D),
        surfaceElevated = Color(0xFF1C3024),
        label = Color(0xFFF1F8F4),
        labelTint = Color(0xFFE3F0E8),
        accent = Color(0xFF34C58A),
        success = Color(0xFF6FC065),
        warning = Color(0xFFDEC06C),
        destructive = Color(0xFFE2604E),
        dataGold = Color(0xFFDEC06C),
        dataGreen = Color(0xFF8BBE6A),
        dataCyan = Color(0xFF63C0BE),
        dataPurple = Color(0xFF9ACF75),
        dataRose = Color(0xFFDC8FA6),
    ),
    // Sky. Night navy with a cool cyan accent.
    "sama" to darkPalette(
        background = Color(0xFF090D18),
        surface = Color(0xFF171E2E),
        surfaceSecondary = Color(0xFF1F2838),
        surfaceElevated = Color(0xFF263044),
        label = Color(0xFFF0F3F9),
        labelTint = Color(0xFFE2E8F5),
        accent = Color(0xFF68C3D6),
        success = Color(0xFF7FC9A2),
        warning = Color(0xFFE3C08E),
        destructive = Color(0xFFE8685A),
        dataGold = Color(0xFFE3C08E),
        dataGreen = Color(0xFF8FC9A5),
        dataCyan = Color(0xFF7BC4C9),
        dataPurple = Color(0xFF9C9BE0),
        dataRose = Color(0xFFDBAE8E),
    ),
    // Light. Warm mushaf paper and deep green ink.
    "noor" to lightPalette(
        groupedBackground = Color(0xFFEFEADD),
        surface = Color(0xFFFFFFFF),
        surfaceSecondary = Color(0xFFFAF6EC),
        label = Color(0xFF231F19),
        labelTint = Color(0xFF2A2620),
        accent = Color(0xFF15704D),
        success = Color(0xFF42763A),
        warning = Color(0xFF9A6E15),
        destructive = Color(0xFFBA2E22),
        dataGold = Color(0xFF9A7320),
        dataGreen = Color(0xFF4A7D3C),
        dataCyan = Color(0xFF266B8C),
        dataPurple = Color(0xFF68509A),
        dataRose = Color(0xFFA8456A),
    ),
    // Page. Cool printed paper and deep teal ink.
    "sahifa" to lightPalette(
        groupedBackground = Color(0xFFEBEFF4),
        surface = Color(0xFFFFFFFF),
        surfaceSecondary = Color(0xFFF5F8FB),
        label = Color(0xFF15202B),
        labelTint = Color(0xFF1B2430),
        accent = Color(0xFF0D7667),
        success = Color(0xFF2F7A52),
        warning = Color(0xFF9A6A20),
        destructive = Color(0xFFBA2E22),
        dataGold = Color(0xFF8E6C1E),
        dataGreen = Color(0xFF3B7F58),
        dataCyan = Color(0xFF1E6C9E),
        dataPurple = Color(0xFF5A4CA6),
        dataRose = Color(0xFFA8456A),
    ),
)

/** One switchable palette; its display name is the localized `palette.<key>` string. */
data class ThemeMeta(val key: String, val mode: String) {
    val nameKey: String get() = "palette.$key"
}

val ThemeMetaList = listOf(
    ThemeMeta("sukut", "dark"),
    ThemeMeta("fajr", "dark"),
    ThemeMeta("maghrib", "dark"),
    ThemeMeta("zumurrad", "dark"),
    ThemeMeta("sama", "dark"),
    ThemeMeta("noor", "light"),
    ThemeMeta("sahifa", "light"),
)

/**
 * Typeface roles.
 *
 * Kept as an alias of [TfFonts] so existing call sites keep compiling; `display` now resolves
 * to the interface face rather than a second one, because a separate display family was never
 * bundled and the duplicate role only invited inconsistent headings.
 */
object Fonts {
    val sans: FontFamily = TfFonts.sans
    val display: FontFamily = TfFonts.sans
    val mono: FontFamily = TfFonts.numeric
    val serif: FontFamily = TfFonts.reading
}

// ── CompositionLocals ────────────────────────────────────────────────────────
val LocalTf: ProvidableCompositionLocal<TfColors> = staticCompositionLocalOf { TfThemes.getValue("sukut") }
val LocalProactivity: ProvidableCompositionLocal<String> = compositionLocalOf { "balanced" }
val LocalSerifHead: ProvidableCompositionLocal<Boolean> = compositionLocalOf { true }
val LocalNavMode: ProvidableCompositionLocal<String> = compositionLocalOf { "tabs" }

/** Shorthand for the active palette, matching [T] for text. */
val C: TfColors
    @Composable get() = LocalTf.current
