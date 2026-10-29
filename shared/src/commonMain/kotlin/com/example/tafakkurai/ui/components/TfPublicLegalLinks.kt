package com.example.tafakkurai.ui.components

import androidx.compose.runtime.Composable
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.rememberUrlOpener
import com.example.tafakkurai.screens.InsetCard
import com.example.tafakkurai.settings.domain.SettingsPublicLinks
import com.example.tafakkurai.ui.Overline

/** Only verified configured destinations produce controls; never a placeholder/dead URL. */
@Composable
fun TfPublicLegalLinks(links: SettingsPublicLinks) {
    if (!links.available) return
    val open = rememberUrlOpener()
    InsetCard {
        Overline(tr("legal.title"))
        links.privacyPolicyUrl?.let { TfSettingsLinkRow("shieldCheck", tr("legal.privacy"), onClick = { open(it) }) }
        links.termsUrl?.let { TfSettingsLinkRow("book", tr("legal.terms"), onClick = { open(it) }) }
        links.supportUrl?.let { TfSettingsLinkRow("messageCircle", tr("legal.support"), onClick = { open(it) }) }
    }
}
