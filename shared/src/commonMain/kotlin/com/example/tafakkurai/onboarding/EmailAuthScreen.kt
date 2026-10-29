package com.example.tafakkurai.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.onboarding.domain.AccountReplacementRequiresConfirmation
import com.example.tafakkurai.ui.Fonts
import com.example.tafakkurai.ui.LocalTf
import com.example.tafakkurai.ui.TfIcon
import com.example.tafakkurai.ui.TfText
import com.example.tafakkurai.ui.BackBar
import com.example.tafakkurai.ui.components.TfPrimaryButton
import com.example.tafakkurai.ui.components.TfSecondaryButton
import com.example.tafakkurai.ui.components.TfTextField
import kotlinx.coroutines.launch
import org.koin.mp.KoinPlatform.getKoin
import uz.tafakkur.core.feedback.SnackbarController
import uz.tafakkur.core.feedback.SnackbarType

private enum class EmailMode { SIGN_IN, REGISTER }

/** Email account creation and sign-in. The same verified session path is used for both. */
@Composable
fun EmailAuthScreen(
    auth: OnboardingAuth,
    onBack: () -> Unit,
    onAuthed: () -> Unit,
) {
    val c = LocalTf.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { getKoin().get<SnackbarController>() }
    var mode by remember { mutableStateOf(EmailMode.SIGN_IN) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var validationKey by remember { mutableStateOf<String?>(null) }
    var replacementRequired by remember { mutableStateOf(false) }

    val register = mode == EmailMode.REGISTER
    val validEmail = email.trim().contains('@') && email.trim().substringAfter('@').contains('.')
    val validPassword = password.length >= 8
    val ready = validEmail && validPassword && (!register || confirmPassword == password)

    fun submit() {
        if (loading) return
        validationKey = when {
            !validEmail -> "login.email.invalid"
            !validPassword -> "login.email.password_short"
            register && confirmPassword != password -> "login.email.password_mismatch"
            else -> null
        }
        if (validationKey != null) return
        loading = true
        scope.launch {
            try {
                auth.signInWithEmail(email.trim(), password, register)
                onAuthed()
            } catch (_: AccountReplacementRequiresConfirmation) {
                replacementRequired = true
            } catch (_: ProviderNotConfigured) {
                snackbar.show(SnackbarType.WARNING, textKey = "login.provider_unavailable")
            } catch (_: Exception) {
                snackbar.show(SnackbarType.ERROR, textKey = "login.failed")
            } finally {
                loading = false
            }
        }
    }

    if (replacementRequired) AccountReplacementConfirmation(
        auth = auth,
        onCompleted = { replacementRequired = false; onAuthed() },
        onDismissed = { replacementRequired = false },
    )

    Column(Modifier.fillMaxSize()) {
        BackBar(tr("login.email.back"), onBack)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(28.dp))
            TfIcon("mail", size = 30, color = c.accent)
            Spacer(Modifier.height(18.dp))
            TfText(
                tr(if (register) "login.email.register_title" else "login.email.title"),
                color = c.fg, size = 28f, weight = FontWeight.Bold,
                family = Fonts.display, align = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            TfText(
                tr(if (register) "login.email.register_subtitle" else "login.email.subtitle"),
                color = c.fg2, size = 14f, align = TextAlign.Center,
                modifier = Modifier.widthIn(max = 310.dp),
            )
            Spacer(Modifier.height(24.dp))

            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TfTextField(
                    value = email,
                    onValueChange = { email = it; validationKey = null },
                    placeholder = tr("login.email.placeholder"),
                    keyboardType = KeyboardType.Email,
                    imeAction = ImeAction.Next,
                )
                TfTextField(
                    value = password,
                    onValueChange = { password = it; validationKey = null },
                    placeholder = tr("login.email.password"),
                    keyboardType = KeyboardType.Password,
                    obscured = true,
                    imeAction = if (register) ImeAction.Next else ImeAction.Done,
                    onImeAction = { if (!register) submit() },
                )
                if (register) TfTextField(
                    value = confirmPassword,
                    onValueChange = { confirmPassword = it; validationKey = null },
                    placeholder = tr("login.email.confirm_password"),
                    keyboardType = KeyboardType.Password,
                    obscured = true,
                    imeAction = ImeAction.Done,
                    onImeAction = ::submit,
                )
            }
            if (validationKey != null) {
                Spacer(Modifier.height(10.dp))
                TfText(tr(validationKey!!), color = c.danger, size = 13f, align = TextAlign.Center)
            }
            Spacer(Modifier.height(20.dp))
            TfPrimaryButton(
                label = tr(if (loading) "login.signing_in" else if (register) "login.email.register" else "login.email.sign_in"),
                onClick = ::submit,
                enabled = ready && !loading,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            TfSecondaryButton(
                label = tr(if (register) "login.email.have_account" else "login.email.new_account"),
                onClick = { mode = if (register) EmailMode.SIGN_IN else EmailMode.REGISTER; validationKey = null },
                enabled = !loading,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(24.dp))
            TfText(tr("login.email.privacy"), color = c.fg3, size = 12f, align = TextAlign.Center)
            Spacer(Modifier.height(24.dp))
        }
    }
}
