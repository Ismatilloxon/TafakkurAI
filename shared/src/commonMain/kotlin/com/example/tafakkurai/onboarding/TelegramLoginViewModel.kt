package com.example.tafakkurai.onboarding

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.tafakkurai.onboarding.domain.AccountReplacementRequiresConfirmation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import uz.tafakkur.core.feedback.AppError
import uz.tafakkur.core.feedback.AppException

data class TelegramLoginState(
    val bot: TelegramBotInfo? = null,
    val loading: Boolean = false,
    val code: String = "",
    val checking: Boolean = false,
    val errorKey: String? = null,
    val authenticated: Boolean = false,
    val accountReplacementRequired: Boolean = false,
) {
    val codeLength: Int get() = bot?.codeLength ?: 6
}

class TelegramLoginViewModel(
    private val loadBot: suspend () -> TelegramBotInfo,
    private val verifyCode: suspend (String) -> Boolean,
) : ViewModel() {
    var state by mutableStateOf(TelegramLoginState())
        private set

    init { retryBot() }

    fun retryBot() {
        if (state.loading) return
        state = state.copy(loading = true, errorKey = null)
        viewModelScope.launch {
            try {
                val bot = loadBot()
                require(bot.botUsername.isNotBlank() && bot.deepLink.isNotBlank() && bot.codeLength in 4..8)
                state = state.copy(bot = bot)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                state = state.copy(errorKey = errorKey(failure))
            } finally {
                state = state.copy(loading = false)
            }
        }
    }

    fun changeCode(raw: String) {
        if (state.checking || state.authenticated || state.accountReplacementRequired || state.bot == null) return
        state = state.copy(code = raw.filter { it in '0'..'9' }.take(state.codeLength), errorKey = null)
        if (state.code.length == state.codeLength) submit()
    }

    fun submit() {
        if (state.bot == null || state.checking || state.authenticated || state.accountReplacementRequired || state.code.length != state.codeLength) return
        val code = state.code
        state = state.copy(checking = true, errorKey = null)
        viewModelScope.launch {
            try {
                state = if (verifyCode(code)) {
                    state.copy(authenticated = true, code = "")
                } else {
                    state.copy(errorKey = "telegram.invalid_code", code = "")
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (confirmation: AccountReplacementRequiresConfirmation) {
                state = state.copy(accountReplacementRequired = true, code = "", errorKey = null)
            } catch (failure: Exception) {
                // Preserve the code on connectivity failures so the user can retry it.
                state = state.copy(errorKey = errorKey(failure))
            } finally {
                state = state.copy(checking = false)
            }
        }
    }

    /** The parent flow owns confirmation and navigation; cancellation enables another account. */
    fun acknowledgeAccountReplacement() {
        state = state.copy(accountReplacementRequired = false, code = "", errorKey = null)
    }

    private fun errorKey(failure: Exception): String = when {
        failure is AppException && failure.error.status == 503 -> "telegram.unavailable"
        failure is AppException -> failure.error.messageKey
        else -> AppError.KEY_UNKNOWN
    }
}
