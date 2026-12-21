package com.example.tafakkurai.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.tafakkurai.rememberImagePicker
import com.example.tafakkurai.i18n.Language
import com.example.tafakkurai.i18n.LanguageStore
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.onboarding.UzPhoneDisplayTransformation
import com.example.tafakkurai.profile.data.LocalProfileReader
import com.example.tafakkurai.settings.presentation.SettingsViewModel
import com.example.tafakkurai.ui.BackBar
import com.example.tafakkurai.ui.LocalTf
import com.example.tafakkurai.ui.T
import com.example.tafakkurai.ui.TfActivityIndicator
import com.example.tafakkurai.ui.TfLayout
import com.example.tafakkurai.ui.TfSpace
import com.example.tafakkurai.ui.TfText
import com.example.tafakkurai.ui.UserAvatar
import com.example.tafakkurai.ui.components.TfActionRow
import com.example.tafakkurai.ui.components.TfButtonSize
import com.example.tafakkurai.ui.components.TfChoiceRow
import com.example.tafakkurai.ui.components.TfErrorState
import com.example.tafakkurai.ui.components.TfFieldKind
import com.example.tafakkurai.ui.components.TfFieldState
import com.example.tafakkurai.ui.components.TfFormField
import com.example.tafakkurai.ui.components.TfInlineError
import com.example.tafakkurai.ui.components.TfLoadingState
import com.example.tafakkurai.ui.components.TfPlainButton
import com.example.tafakkurai.ui.components.TfProgressRow
import com.example.tafakkurai.ui.components.TfSection
import com.example.tafakkurai.ui.components.TfSignOutSection
import com.example.tafakkurai.ui.components.TfValueRow
import com.example.tafakkurai.vm.ContactStep
import com.example.tafakkurai.vm.ProfileViewModel
import org.koin.mp.KoinPlatform.getKoin
import uz.tafakkur.network.ApiConfig

// ─────────────────────────────────────────────────────────────────────────────
// Profile — opened from the Today/Hub header avatar.
//
// One scrolling column of grouped sections under a navigation bar, which is how
// the platform sets an account screen. The page used to mix three constructions:
// grouped rows for the figures, a hand-built card with its own field and filled
// button for the missing contact detail, and a sign-out group pinned outside the
// scroll. Reading down it, the eye crossed three different left-hand margins and
// two different field shapes for the same job.
//
// Everything here is now a TfSection row, so the margins, separators, pressed
// fills, 44pt targets, Dynamic Type and VoiceOver announcements all come from
// the one place that defines them.
// ─────────────────────────────────────────────────────────────────────────────

private const val PHONE_DIGITS = 9
private const val CODE_DIGITS = 6

@Composable
fun ProfileScreen(
    sessionKey: Int,
    settingsViewModel: SettingsViewModel,
    onBack: () -> Unit,
    onLoggedOut: () -> Unit,
) {
    val vm: ProfileViewModel = viewModel(key = "profile:$sessionKey") {
        val koin = getKoin()
        ProfileViewModel(
            koin.get(), koin.get(), koin.get(), koin.get(), koin.get(),
            localProfile = if (koin.get<ApiConfig>().backendEnabled) null else koin.get<LocalProfileReader>()::read,
        )
    }
    val languages = remember { getKoin().get<LanguageStore>() }
    LaunchedEffect(vm) { vm.refreshLocalProfile() }
    val pickImage = rememberImagePicker { bytes ->
        if (bytes != null) vm.selectPhoto(bytes)
    }
    val openImagePicker = { if (!vm.photoUploading) pickImage() }

    // Signing out has to stay reachable when the profile itself will not load — a session the
    // server has stopped recognising is exactly when someone needs it — so it is rendered in
    // the failure branch too rather than only under a profile that loaded.
    val signOut: @Composable () -> Unit = {
        TfSignOutSection(
            state = settingsViewModel.state,
            onSignOut = { settingsViewModel.signOut(onLoggedOut) },
            onDismissError = settingsViewModel::dismissSignOutError,
        )
    }

    Column(Modifier.fillMaxSize()) {
        BackBar(tr("profile.title"), onBack)
        when {
            vm.loading && vm.user == null -> TfLoadingState(tr("profile.loading"), Modifier.weight(1f))

            vm.errorKey != null && vm.user == null -> Column(Modifier.weight(1f)) {
                TfErrorState(
                    message = tr(vm.errorKey!!),
                    retryLabel = tr("common.retry"),
                    onRetry = vm::load,
                    modifier = Modifier.weight(1f),
                )
                signOut()
                Box(Modifier.size(TfLayout.sectionGap))
            }

            else -> ScrollBody(
                bottomPad = TfSpace.xxl.value.toInt(),
                gap = TfLayout.sectionGap.value.toInt(),
            ) {
                vm.errorKey?.let { errorKey ->
                    TfInlineError(
                        message = tr(errorKey),
                        retryLabel = tr("common.retry"),
                        onRetry = vm::load,
                        modifier = Modifier.padding(horizontal = TfLayout.screenMargin),
                    )
                }

                ProfileIdentity(
                    name = vm.user?.displayName.orEmpty(),
                    subtitle = listOfNotNull(
                        vm.user?.handle?.takeIf(String::isNotBlank),
                        vm.user?.city?.takeIf(String::isNotBlank),
                    ).joinToString(" · "),
                    uploading = vm.photoUploading,
                    onChangePhoto = openImagePicker,
                )

                ProgressSection(vm)

                // The one thing sign-in could not supply. Google and Apple hand over an
                // address but never a number; a phone or Telegram sign-in is the reverse.
                // Which is missing comes from the server, so the group disappears on its own
                // once the account is complete.
                vm.user?.let { u ->
                    if (u.needsPhone) ContactSection(vm, ContactAsk.PHONE)
                    else if (u.needsEmail) ContactSection(vm, ContactAsk.EMAIL)
                }

                DetailsSection(vm)
                LanguageSection(languages)
                signOut()
            }
        }
    }
}

// ── Identity ─────────────────────────────────────────────────────────────────

/**
 * Avatar, name, then the one action the header carries.
 *
 * Identity first and the control after it, as Contacts and Settings order it — the previous
 * version put "Change photo" between the avatar and the name, so the smallest tinted label on
 * the screen was read before the person's own name.
 *
 * While an upload is in flight the avatar itself says so, behind a scrim, instead of the button
 * swapping its label to "Loading…" and leaving the reader to work out what is loading.
 */
@Composable
private fun ProfileIdentity(
    name: String,
    subtitle: String,
    uploading: Boolean,
    onChangePhoto: () -> Unit,
) {
    val c = LocalTf.current
    val busyLabel = tr("a11y.busy")
    Column(
        Modifier.fillMaxWidth().padding(horizontal = TfLayout.screenMargin),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(contentAlignment = Alignment.Center) {
            UserAvatar(
                size = AVATAR_SIZE,
                letter = name.take(1).uppercase().ifBlank { "?" },
                onClick = onChangePhoto.takeUnless { uploading },
            )
            if (uploading) {
                Box(
                    Modifier
                        .size(AVATAR_SIZE.dp)
                        .clip(CircleShape)
                        .background(c.scrim)
                        .semantics { heading() },
                    contentAlignment = Alignment.Center,
                ) {
                    TfActivityIndicator(size = 24, color = Color.White)
                }
            }
        }
        if (name.isNotBlank()) {
            TfText(
                text = name,
                style = T.title2,
                color = c.label,
                align = TextAlign.Center,
                modifier = Modifier.padding(top = TfSpace.md).semantics { heading() },
            )
        }
        if (subtitle.isNotBlank()) {
            TfText(
                text = subtitle,
                style = T.subheadline,
                color = c.labelSecondary,
                align = TextAlign.Center,
                modifier = Modifier.padding(top = TfSpace.xxs),
            )
        }
        TfPlainButton(
            label = tr("profile.change_photo"),
            onClick = onChangePhoto,
            enabled = !uploading,
            size = TfButtonSize.Small,
            modifier = Modifier
                .padding(top = TfSpace.sm)
                .semantics { if (uploading) stateDescription = busyLabel },
        )
    }
}

private const val AVATAR_SIZE = 96

// ── Progress ─────────────────────────────────────────────────────────────────

/**
 * The three figures the rest of the product awards against, so nothing here is illustrative.
 *
 * XP is the only one of the three that is a fraction, and "71 / 100" asked the reader to do the
 * division. It gets the bar and the remainder in words; streak and level stay plain rows,
 * because a count has no scale to show.
 */
@Composable
private fun ProgressSection(vm: ProfileViewModel) {
    val c = LocalTf.current
    val g = vm.gamification
    val xp = g?.xp ?: 0
    val xpNext = g?.xpNext ?: 0
    val level = g?.level ?: 0
    val remaining = (xpNext - xp).coerceAtLeast(0)

    TfSection(
        header = tr("profile.progress.section"),
        separatorInset = TfLayout.separatorInsetWithIcon,
    ) {
        item {
            TfValueRow(
                title = tr("profile.streak"),
                value = "${g?.streak ?: 0}",
                icon = "flame",
                iconTint = c.warning,
            )
        }
        item {
            TfValueRow(
                title = tr("profile.level"),
                value = "$level",
                icon = "star",
                iconTint = c.dataGold,
            )
        }
        item {
            TfProgressRow(
                title = tr("profile.xp"),
                value = if (xpNext > 0) "$xp / $xpNext" else "$xp",
                progress = if (xpNext > 0) xp.toFloat() / xpNext.toFloat() else 0f,
                detail = if (xpNext > 0 && remaining > 0) tr("profile.xp.remaining", remaining, level + 1) else null,
                icon = "zap",
            )
        }
    }
}

// ── Details ──────────────────────────────────────────────────────────────────

@Composable
private fun DetailsSection(vm: ProfileViewModel) {
    TfSection(header = tr("profile.details.section")) {
        item { TfValueRow(tr("profile.coach"), tr("profile.coach.name")) }
        vm.user?.city?.takeIf(String::isNotBlank)?.let { city ->
            item { TfValueRow(tr("profile.city"), city) }
        }
        vm.user?.phone?.let { phone ->
            item { TfValueRow(tr("profile.phone"), phone) }
        }
        vm.user?.email?.let { email ->
            item { TfValueRow(tr("profile.email"), email) }
        }
    }
}

// ── Language ─────────────────────────────────────────────────────────────────

/**
 * The same choice made on first launch, changeable here. Tapping a row switches the whole app
 * immediately; there is nothing to save, which is what the footer says.
 */
@Composable
private fun LanguageSection(languages: LanguageStore) {
    TfSection(
        header = tr("profile.language"),
        footer = tr("profile.language_hint"),
    ) {
        items(Language.entries.toList()) { language ->
            TfChoiceRow(
                title = language.nativeName,
                detail = tr(language.detailKey),
                selected = language == languages.current,
                onClick = { languages.choose(language) },
            )
        }
    }
}

// ── Completing the contact detail sign-in could not supply ───────────────────

/** Which half of the contact pair the account is missing. */
enum class ContactAsk { PHONE, EMAIL }

/**
 * Asks for the one contact detail sign-in could not supply, and nothing else.
 *
 * A grouped form rather than the card it used to be: the field is a row, the commit is a row,
 * and the explanation is the section's footer. The phone half is two steps because a number is
 * only worth storing once an SMS has proved it: the server sends a code to it and attaches it
 * on the way back. The email half is one step — there is no mail sender wired up, so the
 * address is contact detail rather than a verified identity, and pretending otherwise would be
 * theatre.
 *
 * A rejection replaces the footer instead of appearing under it, so the group never shows a
 * reassurance and a failure at the same time.
 */
@Composable
private fun ContactSection(vm: ProfileViewModel, asking: ContactAsk) {
    var digits by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }

    val awaitingCode = asking == ContactAsk.PHONE && vm.contactStep == ContactStep.CODE_SENT
    val busy = vm.contactBusy
    val fieldState = if (busy) TfFieldState.Disabled else TfFieldState.Normal
    val error = vm.contactError?.let { tr(it) }

    val header = tr(
        if (asking == ContactAsk.PHONE) "profile.contact.phone_title" else "profile.contact.email_title",
    )
    val hint = tr(
        when {
            asking == ContactAsk.EMAIL -> "profile.contact.email_hint"
            awaitingCode -> "profile.contact.code_hint"
            else -> "profile.contact.phone_hint"
        },
    )

    TfSection(
        header = header,
        footer = error ?: hint,
        footerDestructive = error != null,
    ) {
        when {
            asking == ContactAsk.EMAIL -> {
                val valid = email.contains('@') && email.substringAfterLast('@').contains('.')
                val save = { if (valid && !busy) vm.saveEmail(email) }
                item {
                    TfFormField(
                        label = tr("profile.email"),
                        value = email,
                        onValueChange = { email = it.trim() },
                        placeholder = tr("profile.contact.email_placeholder"),
                        kind = TfFieldKind.Email,
                        state = fieldState,
                        imeAction = ImeAction.Done,
                        onImeAction = save,
                    )
                }
                item {
                    TfActionRow(
                        title = tr("profile.contact.save"),
                        onClick = save,
                        enabled = valid,
                        loading = busy,
                    )
                }
            }

            awaitingCode -> {
                val confirm = { if (code.length == CODE_DIGITS && !busy) vm.verifyPhoneCode(code) }
                item {
                    TfFormField(
                        label = tr("profile.contact.code_label"),
                        value = code,
                        onValueChange = { code = it.filter(Char::isDigit).take(CODE_DIGITS) },
                        placeholder = "······",
                        kind = TfFieldKind.Code,
                        state = fieldState,
                        imeAction = ImeAction.Done,
                        onImeAction = confirm,
                    )
                }
                item {
                    TfActionRow(
                        title = tr("profile.contact.confirm"),
                        onClick = confirm,
                        enabled = code.length == CODE_DIGITS,
                        loading = busy,
                    )
                }
                item {
                    TfActionRow(
                        title = tr("profile.contact.change_number"),
                        onClick = {
                            code = ""
                            vm.resetContact()
                        },
                        enabled = !busy,
                    )
                }
            }

            else -> {
                val send = { if (digits.length == PHONE_DIGITS && !busy) vm.sendPhoneCode("+998$digits") }
                item {
                    TfFormField(
                        label = tr("profile.phone"),
                        value = digits,
                        onValueChange = { digits = it.filter(Char::isDigit).take(PHONE_DIGITS) },
                        placeholder = "+998 90 123 45 67",
                        kind = TfFieldKind.Phone,
                        state = fieldState,
                        imeAction = ImeAction.Done,
                        onImeAction = send,
                        transform = UzPhoneDisplayTransformation,
                    )
                }
                item {
                    TfActionRow(
                        title = tr("profile.contact.send_code"),
                        onClick = send,
                        enabled = digits.length == PHONE_DIGITS,
                        loading = busy,
                    )
                }
            }
        }
    }
}
