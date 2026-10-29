package com.example.tafakkurai.surfaces.presentation

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.surfaces.NativeSurfaceBridge
import com.example.tafakkurai.ui.*
import com.example.tafakkurai.screens.ScrollBody
import com.example.tafakkurai.screens.InsetCard
import com.example.tafakkurai.screens.EmptyNote

/** Destination of the balance widget's tap; renders the exact read model the widget shows. */
@Composable
fun SurfaceBalanceScreen(onBack: () -> Unit) {
    val snapshot by NativeSurfaceBridge.snapshots.collectAsState()
    val card = snapshot.cards.firstOrNull { it.kind == "balance" }
    val c = LocalTf.current
    LaunchedEffect(Unit) { NativeSurfaceBridge.refresh() }
    Column(Modifier.fillMaxSize()) {
        BackBar(tr("surfaces.widget.balance"), onBack)
        ScrollBody {
            if (card == null) EmptyNote(tr("surfaces.signed_out")) else InsetCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionTitle(card.title)
                    TfText(card.subtitle, color = c.fg2, size = 14f)
                    card.items.forEach { item ->
                        Column(Modifier.fillMaxWidth()) {
                            TfText(item.title, color = c.fg, size = 14f)
                            if (item.subtitle.isNotBlank()) TfText(item.subtitle, color = c.fg3, size = 12f)
                        }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}
