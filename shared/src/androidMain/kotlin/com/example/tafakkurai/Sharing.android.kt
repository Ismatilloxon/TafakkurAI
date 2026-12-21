package com.example.tafakkurai

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

@Composable
actual fun rememberTextSharer(): (String) -> Unit {
    val context = LocalContext.current
    return { text ->
        if (text.isNotBlank()) {
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
            }
            // FLAG_ACTIVITY_NEW_TASK because the Compose host may have been created with an
            // application context, exactly as in rememberUrlOpener.
            runCatching {
                context.startActivity(
                    Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
    }
}

@Composable
actual fun rememberTextCopier(): (String) -> Unit {
    val context = LocalContext.current
    return { text ->
        if (text.isNotBlank()) {
            runCatching {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText(null, text))
            }
        }
    }
}
