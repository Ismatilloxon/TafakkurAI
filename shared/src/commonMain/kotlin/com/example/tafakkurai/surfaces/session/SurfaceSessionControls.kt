package com.example.tafakkurai.surfaces.session

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.screens.HPAD
import com.example.tafakkurai.ui.LocalTf
import com.example.tafakkurai.ui.TfText
import com.example.tafakkurai.ui.components.TfSecondaryButton

/** Shared session affordance keeps minimum targets and screen-reader labels consistent. */
@Composable
fun SurfaceSessionControls(active: Boolean, onStart: () -> Unit, onEnd: () -> Unit, repository: SurfaceSessionRepository) {
    val errorKey by repository.errorKey.collectAsState()
    Column(Modifier.fillMaxWidth().padding(horizontal = HPAD.dp)) {
        TfSecondaryButton(
            label = tr(if (active) "surfaces.session.end" else "surfaces.session.start"),
            onClick = if (active) onEnd else onStart,
            modifier = Modifier.fillMaxWidth(),
        )
        errorKey?.let { TfText(tr(it), color = LocalTf.current.danger, size = 13f) }
    }
}
