package com.example.tafakkurai.onboarding

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.ui.components.TfConfirmationDialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Shared consent surface: a new login must never silently erase an older offline profile. */
@Composable
fun AccountReplacementConfirmation(
    auth: OnboardingAuth,
    onCompleted: () -> Unit,
    onDismissed: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    TfConfirmationDialog(
        title = tr("login.account_replacement.title"),
        message = tr(if (failed) "login.failed" else "login.account_replacement.message"),
        confirmLabel = tr(if (busy) "login.signing_in" else "login.account_replacement.confirm"),
        cancelLabel = tr("common.cancel"),
        busy = busy,
        destructive = true,
        onConfirm = {
            if (!busy) {
                busy = true
                failed = false
                scope.launch {
                    try {
                        if (auth.confirmAccountReplacement()) onCompleted() else failed = true
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        failed = true
                    } finally {
                        busy = false
                    }
                }
            }
        },
        onCancel = {
            auth.cancelPendingAccountReplacement()
            onDismissed()
        },
    )
}
