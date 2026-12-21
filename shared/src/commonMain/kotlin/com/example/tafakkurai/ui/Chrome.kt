package com.example.tafakkurai.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.decodeToImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.tafakkurai.ChatMsg
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.ui.components.TfBackButton
import com.example.tafakkurai.ui.components.TfNavigationRow
import com.example.tafakkurai.ui.components.TfSection
import com.example.tafakkurai.ui.components.TfSheet

// ─────────────────────────────────────────────────────────────────────────────
// Navigation chrome: bars, tabs, the assistant surface and chat.
//
// The drawn status bar, notch and home indicator that used to live here are
// gone. They duplicated real system furniture a few points away from where iOS
// actually draws it, so the app showed two clocks and two home indicators on
// device; the system supplies all three and the layout defers to safe areas.
// ─────────────────────────────────────────────────────────────────────────────

// ── Avatars ──────────────────────────────────────────────────────────────────

private val AVATAR_TINTS = listOf(
    Color(0xFF3D7BFF), Color(0xFF2BB673), Color(0xFFC9A24E), Color(0xFF7C5CFF),
    Color(0xFFE07B3B), Color(0xFF4CC2FF), Color(0xFFE5486B),
)

/** Initials on a stable tint, for someone whose photo the app does not have. */
@Composable
fun Avatar(name: String, seed: Int = 0, size: Int = 32) {
    val tint = AVATAR_TINTS[
        ((if (seed != 0) seed else name.firstOrNull()?.code ?: 0) % AVATAR_TINTS.size).coerceAtLeast(0),
    ]
    val initials = name.split(" ").mapNotNull { it.firstOrNull() }.joinToString("").take(2).uppercase()
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(tint),
        contentAlignment = Alignment.Center,
    ) {
        TfText(initials, T.footnoteEmphasized, Color.White, maxLines = 1)
    }
}

/**
 * The signed-in reader's own avatar: their photo when there is one, otherwise their initial on
 * the palette's fill. A gradient here would make the person's own entry point the brightest
 * thing in the bar, which is not what it is for.
 */
@Composable
fun UserAvatar(size: Int = 32, letter: String = "A", onClick: (() -> Unit)? = null) {
    val c = LocalTf.current
    val label = tr("profile.photo_content_description")
    val bytes = com.example.tafakkurai.LocalProfilePhotoBytes.current
    val photo = remember(bytes) { bytes?.let { runCatching { it.decodeToImageBitmap() }.getOrNull() } }
    val base = Modifier
        .size(size.dp)
        .clip(CircleShape)
        .background(c.fill)
    Box(
        if (onClick != null) base.tfPressable(onClick, contentDescription = label) else base,
        contentAlignment = Alignment.Center,
    ) {
        if (photo != null) {
            Image(
                bitmap = photo,
                contentDescription = label,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
        } else {
            TfText(letter, T.subheadlineEmphasized, c.labelSecondary, maxLines = 1)
        }
    }
}

// ── Navigation bar ───────────────────────────────────────────────────────────

/**
 * The bar above a pushed screen: a back control, a centred inline title, optional trailing
 * actions.
 *
 * Opaque rather than translucent. Compose cannot blur a backdrop the way the platform does, and
 * a flat 80%-alpha fill pretending to be a material only smears whatever scrolls under it, so
 * this is the palette's own chrome colour with a true one-pixel rule beneath it.
 */
@Composable
fun BackBar(title: String, onBack: () -> Unit, right: @Composable (() -> Unit)? = null) {
    val c = LocalTf.current
    Row(
        Modifier
            .fillMaxWidth()
            .background(c.chrome)
            .drawBottomHairline(c.separator)
            .heightIn(min = TfLayout.navBarHeight)
            .padding(horizontal = TfSpace.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f, fill = false).widthIn(min = 72.dp), contentAlignment = Alignment.CenterStart) {
            TfBackButton(onBack)
        }
        TfText(
            text = title,
            style = T.headline,
            color = c.label,
            align = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.weight(2f).padding(horizontal = TfSpace.sm),
        )
        Box(Modifier.weight(1f, fill = false).widthIn(min = 72.dp), contentAlignment = Alignment.CenterEnd) {
            right?.invoke()
        }
    }
}

/**
 * A bar button: the platform's text action at the trailing edge of a navigation bar.
 *
 * Text, not a filled pill. A bar action is a destination or a commit, and dressing it as a
 * button competes with whatever the screen is actually for.
 */
@Composable
fun TfBarAction(
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    emphasized: Boolean = false,
    destructive: Boolean = false,
) {
    val c = LocalTf.current
    val tint = when {
        !enabled -> c.disabled
        destructive -> c.destructive
        else -> c.accent
    }
    Box(
        Modifier
            .heightIn(min = TfLayout.touchTarget)
            .tfPressable(onClick, enabled = enabled, contentDescription = label)
            .padding(horizontal = TfSpace.sm),
        contentAlignment = Alignment.Center,
    ) {
        TfText(
            text = label,
            style = if (emphasized) T.bodyEmphasized else T.body,
            color = tint,
            maxLines = 1,
        )
    }
}

// ── Tab bar ──────────────────────────────────────────────────────────────────

/** route, icon, label key — the label is a catalog key so the bar follows the chosen language. */
val TABS = listOf(
    Triple("today", "sun", "tab.today"),
    Triple("learn", "bookOpen", "tab.learn"),
    Triple("do", "checkSquare", "tab.do"),
    Triple("thoughts", "messageCircle", "tab.thoughts"),
    Triple("more", "layoutGrid", "tab.more"),
)

/** Original docked bar for iOS versions before Liquid Glass. */
@Composable
fun TTabBar(active: String, onChange: (String) -> Unit) {
    val c = LocalTf.current
    TabItems(
        active, onChange, c.labelTertiary,
        Modifier.fillMaxWidth()
            .background(c.chrome)
            .drawTopHairline(c.separator)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .height(TfLayout.tabBarHeight),
    )
}

@Composable
internal fun TabItems(active: String, onChange: (String) -> Unit, inactiveTint: Color, modifier: Modifier) {
    val c = LocalTf.current
    val fontScale = LocalDensity.current.fontScale
    Row(modifier.selectableGroup(), verticalAlignment = Alignment.CenterVertically) {
        TABS.forEach { (key, icon, labelKey) ->
            val on = active == key
            val label = tr(labelKey)
            val tint = if (on) c.accent else inactiveTint
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .tfPressable(
                        onClick = { onChange(key) },
                        role = Role.Tab,
                        contentDescription = label,
                    )
                    .semantics { selected = on },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                TfIcon(icon, size = 25, color = tint)
                Spacer(Modifier.height(2.dp))
                TfText(
                    text = label,
                    style = T.caption2.limitScaling(1.3f, fontScale),
                    color = tint,
                    maxLines = 1,
                )
            }
        }
    }
}

// ── Assistant entry point ────────────────────────────────────────────────────

/**
 * The assistant's floating entry point.
 *
 * One flat accent circle with a conversation glyph. It used to be a 58pt accent-to-purple
 * gradient holding a sparkle, which read as decoration rather than as a control and said
 * "generated by a machine" instead of "ask a question". It stays floating because it has a job
 * on every screen, and it lifts clear of the tab bar when one is present.
 */
@Composable
fun BoxScope.CompanionFab(onClick: () -> Unit, raised: Boolean, tabInset: Dp) {
    val c = LocalTf.current
    val label = tr("coach.title")
    val bottom by animateDpAsState(
        targetValue = if (raised) maxOf(86.dp, tabInset + 12.dp) else 28.dp,
        animationSpec = TfMotion.spring(),
        label = "fab-lift",
    )
    Box(
        Modifier
            .align(Alignment.BottomEnd)
            .padding(end = TfSpace.lg, bottom = bottom)
            .size(52.dp)
            .clip(CircleShape)
            .background(c.accent)
            .tfPressable(onClick, contentDescription = label),
        contentAlignment = Alignment.Center,
    ) {
        TfIcon("messageCircle", size = 24, color = c.onAccent)
    }
}

// ── Chat ─────────────────────────────────────────────────────────────────────

/** One message. The reader's own messages carry the accent; the assistant's sit on a surface. */
@Composable
fun ChatBubble(m: ChatMsg) {
    val c = LocalTf.current
    val me = m.from == "me"
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = if (me) Arrangement.End else Arrangement.Start,
    ) {
        Box(
            Modifier
                .fillMaxWidth(0.84f)
                .wrapContentWidth(if (me) Alignment.End else Alignment.Start)
                .clip(
                    RoundedCornerShape(
                        topStart = 24.dp,
                        topEnd = 24.dp,
                        bottomEnd = if (me) 11.dp else 24.dp,
                        bottomStart = if (me) 24.dp else 11.dp,
                    ),
                )
                .background(if (me) c.accent else c.surface)
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            TfText(m.text, T.body, if (me) c.onAccent else c.label)
        }
    }
}

/**
 * The chat composer.
 *
 * Grows with the text to a few lines, then scrolls, so a long question is never typed into a
 * one-line slot. Send stays disabled until there is something to send, which is cheaper than
 * explaining an empty message after the fact.
 */
@Composable
fun ChatInput(
    draft: String,
    onDraft: (String) -> Unit,
    onSend: () -> Unit,
    placeholder: String,
) {
    val c = LocalTf.current
    val canSend = draft.isNotBlank()
    val sendLabel = tr("common.send")
    Row(
        Modifier
            .fillMaxWidth()
            .background(c.chrome)
            .drawTopHairline(c.separator)
            .padding(start = TfSpace.md, end = TfSpace.md, top = TfSpace.sm, bottom = TfSpace.md),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(TfSpace.sm),
    ) {
        Box(
            Modifier
                .weight(1f)
                .clip(TfShapes.full)
                .background(c.fillSecondary)
                .padding(horizontal = TfSpace.lg, vertical = 8.dp),
        ) {
            if (draft.isEmpty()) TfText(placeholder, T.body, c.placeholder, maxLines = 1)
            BasicTextField(
                value = draft,
                onValueChange = onDraft,
                maxLines = 5,
                textStyle = T.body.copy(color = c.label),
                cursorBrush = SolidColor(c.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { if (canSend) onSend() }),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Box(
            Modifier
                .size(TfLayout.touchTarget)
                .clip(CircleShape)
                .background(if (canSend) c.accent else c.fill)
                .tfPressable(onSend, enabled = canSend, contentDescription = sendLabel),
            contentAlignment = Alignment.Center,
        ) {
            TfIcon("send", size = 18, color = if (canSend) c.onAccent else c.labelTertiary)
        }
    }
}

/** Starter prompts, offered once and dismissed by use. */
@Composable
fun SuggestRow(suggestions: List<String>, onPick: (String) -> Unit) {
    val c = LocalTf.current
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(start = TfSpace.md, end = TfSpace.md, bottom = TfSpace.sm),
        horizontalArrangement = Arrangement.spacedBy(TfSpace.sm),
    ) {
        suggestions.forEach { s ->
            Box(
                Modifier
                    .clip(TfShapes.full)
                    .background(c.fillSecondary)
                    .tfPressable({ onPick(s) }, contentDescription = s)
                    .padding(horizontal = TfSpace.md, vertical = 8.dp),
            ) {
                TfText(s, T.footnote, c.labelSecondary, maxLines = 1)
            }
        }
    }
}

// ── Assistant sheet ──────────────────────────────────────────────────────────

/**
 * The assistant's compact presentation: a detent-height sheet with a grabber, a title row and
 * one way through to the full conversation.
 */
@Composable
fun BoxScope.CompanionSheet(open: Boolean, onClose: () -> Unit, onFull: () -> Unit) {
    val c = LocalTf.current
    val expandLabel = tr("coach.sheet.open")
    TfSheet(
        visible = open,
        onDismiss = onClose,
        dismissLabel = tr("common.close"),
        heightFraction = 0.74f,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .drawBottomHairline(c.separator)
                .padding(start = TfLayout.rowInset, end = TfSpace.sm, bottom = TfSpace.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TfSpace.md),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                TfText(tr("coach.title"), T.headline, c.label, maxLines = 1)
                TfText(tr("coach.mode"), T.footnote, c.labelSecondary, maxLines = 1)
            }
            TfBarAction(expandLabel, onFull)
        }
        Column(
            Modifier.fillMaxWidth().padding(TfLayout.screenMargin),
            verticalArrangement = Arrangement.spacedBy(TfSpace.lg),
        ) {
            TfText(tr("coach.sheet.explanation"), T.subheadline, c.labelSecondary)
        }
    }
}

// ── Module launcher ──────────────────────────────────────────────────────────

private data class HubModule(
    val k: String,
    val nameKey: String,
    val icon: String,
    val detailKey: String,
)

private val HUB_MODULES = listOf(
    HubModule("today", "tab.today", "sun", "hub.today.detail"),
    HubModule("coach", "coach.title", "messageCircle", "hub.coach.detail"),
    HubModule("learn", "more.module.learn", "bookOpen", "more.module.learn_detail"),
    HubModule("do", "hub.productivity.title", "checkSquare", "hub.productivity.detail"),
    HubModule("thoughts", "more.module.thoughts", "users", "more.module.thoughts_detail"),
    HubModule("finance", "more.module.finance", "wallet", "more.module.finance_detail"),
)

/**
 * The hub navigation mode's launcher.
 *
 * A grouped list rather than a grid of tinted tiles: the modules are destinations, each with a
 * one-line description that only fits on a row, and a list reads top to bottom in the order
 * someone would actually work through their day.
 */
@Composable
fun HubLauncher(onOpen: (String) -> Unit) {
    TfSection(separatorInset = TfLayout.separatorInsetWithIcon) {
        items(HUB_MODULES) { m ->
            TfNavigationRow(
                title = tr(m.nameKey),
                detail = tr(m.detailKey),
                icon = m.icon,
                onClick = { onOpen(m.k) },
            )
        }
    }
}
