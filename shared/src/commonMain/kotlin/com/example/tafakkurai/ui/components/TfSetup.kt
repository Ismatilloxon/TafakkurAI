package com.example.tafakkurai.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.ui.Fonts
import com.example.tafakkurai.ui.LocalTf
import com.example.tafakkurai.ui.TfText
import com.example.tafakkurai.ui.pressScale

/**
 * Frame shared by the first-run setup steps (language, theme): step progress on top, a
 * left-aligned serif heading, scrollable content, and the primary action pinned within
 * thumb reach at the bottom.
 */
@Composable
fun TfSetupScaffold(
    step: Int,
    totalSteps: Int,
    title: String,
    subtitle: String,
    primaryLabel: String,
    onPrimary: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = LocalTf.current
    Column(
        Modifier.fillMaxSize().background(c.bg1).windowInsetsPadding(WindowInsets.systemBars),
    ) {
        Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 14.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(totalSteps) { index ->
                    val done = index < step
                    val fill by animateColorAsState(if (done) c.accent else c.fg4, tween(260))
                    Box(Modifier.weight(1f).height(3.dp).clip(CircleShape).background(fill))
                }
            }
            TfText(
                tr("setup.step", step, totalSteps),
                color = c.fg3, size = 12.5f, weight = FontWeight.Medium,
                modifier = Modifier.padding(top = 10.dp),
            )
        }

        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
        ) {
            Spacer(Modifier.height(32.dp))
            TfText(
                title,
                color = c.fg, size = 34f, family = Fonts.serif, lineHeight = 1.12f,
                modifier = Modifier.semantics { heading() },
            )
            TfText(
                subtitle,
                color = c.fg2, size = 15f, lineHeight = 1.5f,
                modifier = Modifier.padding(top = 10.dp).widthIn(max = 420.dp),
            )
            Spacer(Modifier.height(28.dp))
            content()
            Spacer(Modifier.height(24.dp))
        }

        TfPrimaryButton(
            label = primaryLabel,
            onClick = onPrimary,
            modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 16.dp),
        )
    }
}

/** One rounded surface holding a list of [TfRadioRow]s separated by hairlines. */
@Composable
fun TfChoiceGroup(content: @Composable ColumnScope.() -> Unit) {
    val c = LocalTf.current
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(c.card).border(0.5.dp, c.line, shape),
        content = content,
    )
}

/** Single-choice row: title, optional detail, radio indicator; announced as a radio button. */
@Composable
fun TfRadioRow(
    title: String,
    detail: String?,
    selected: Boolean,
    onClick: () -> Unit,
    showDivider: Boolean,
) {
    val c = LocalTf.current
    Column {
        Row(
            Modifier.fillMaxWidth().defaultMinSize(minHeight = 64.dp)
                .then(pressScale(onClick, 0.985f))
                .semantics(mergeDescendants = true) {
                    role = Role.RadioButton
                    this.selected = selected
                }
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(Modifier.weight(1f)) {
                TfText(title, color = c.fg, size = 17f, weight = FontWeight.Medium)
                if (detail != null) {
                    TfText(detail, color = c.fg3, size = 13f, modifier = Modifier.padding(top = 2.dp))
                }
            }
            TfRadioIndicator(selected)
        }
        if (showDivider) {
            Box(Modifier.fillMaxWidth().padding(start = 18.dp).height(0.5.dp).background(c.sep))
        }
    }
}

/** Ring that fills with the accent when [selected]; purely visual, semantics live on the row. */
@Composable
fun TfRadioIndicator(selected: Boolean) {
    val c = LocalTf.current
    val ring by animateColorAsState(if (selected) c.accent else c.fg4, tween(180))
    val dot by animateDpAsState(if (selected) 10.dp else 0.dp, tween(180))
    Box(
        Modifier.size(22.dp).clip(CircleShape).border(1.5.dp, ring, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(dot).clip(CircleShape).background(c.accent))
    }
}
