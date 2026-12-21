package com.example.tafakkurai.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import tafakkurai.shared.generated.resources.Res
import tafakkurai.shared.generated.resources.ic_brand_apple
import tafakkurai.shared.generated.resources.ic_brand_google

// ─────────────────────────────────────────────────────────────────────────────
// Identity-provider marks.
//
// These are the providers' own logos, reproduced from the vectors they publish
// for sign-in buttons. They were previously approximated with Canvas geometry —
// the Apple mark was two overlapping circles and a rectangle with a white dot
// punched in for the bite, which only read as a logo on a white button, and the
// Google "G" was a four-colour ring with its segments rotated to the wrong
// quadrants and a bar laid across it. Both are trademarks with published
// artwork; drawing an approximation of one is both wrong on screen and outside
// what the providers' guidelines permit.
//
// They are kept out of the icon registry on purpose. TfIcon tints whatever it
// is given and resolves by name, and neither is true of a brand mark: the
// Google "G" may never be recoloured, and no screen should be able to reach for
// a company's logo as decoration by typing its name.
// ─────────────────────────────────────────────────────────────────────────────

/**
 * The Apple mark, for a "Sign in with Apple" button.
 *
 * Apple's guidelines set the mark in the button's label colour — black on white, white on
 * black — so this one takes a [color], unlike [TfGoogleMark].
 */
@Composable
fun TfAppleMark(color: Color, size: Int = 19, modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(Res.drawable.ic_brand_apple),
        contentDescription = null,
        colorFilter = ColorFilter.tint(color),
        modifier = modifier.size(size.dp),
    )
}

/**
 * The Google "G", for a "Sign in with Google" button.
 *
 * Four fixed colours and no tint parameter, because Google's branding guidelines allow the mark
 * in its own colours or in plain white, never in an app's accent.
 */
@Composable
fun TfGoogleMark(size: Int = 18, modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(Res.drawable.ic_brand_google),
        contentDescription = null,
        modifier = modifier.size(size.dp),
    )
}
