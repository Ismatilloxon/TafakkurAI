package com.example.tafakkurai.ui.components

import androidx.compose.runtime.Composable
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.rememberUrlOpener
import com.example.tafakkurai.settings.domain.SettingsPublicLinks
import com.example.tafakkurai.ui.TfLayout

/**
 * Privacy, terms and support, as one grouped section.
 *
 * Only destinations the build actually configures produce a row: a legal link that opens nothing
 * is worse than its absence, because the reader concludes the policy does not exist.
 */
@Composable
fun TfPublicLegalLinks(links: SettingsPublicLinks) {
    if (!links.available) return
    val open = rememberUrlOpener()
    TfSection(
        header = tr("legal.title"),
        separatorInset = TfLayout.separatorInsetWithIcon,
    ) {
        links.privacyPolicyUrl?.let { url ->
            item { TfSettingsLinkRow("shieldCheck", tr("legal.privacy"), onClick = { open(url) }) }
        }
        links.termsUrl?.let { url ->
            item { TfSettingsLinkRow("book", tr("legal.terms"), onClick = { open(url) }) }
        }
        links.supportUrl?.let { url ->
            item { TfSettingsLinkRow("messageCircle", tr("legal.support"), onClick = { open(url) }) }
        }
    }
}
