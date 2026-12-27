package com.example.tafakkurai.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.tafakkurai.SocialPost
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.social.domain.MAX_THOUGHT_COMMENT_LENGTH
import com.example.tafakkurai.social.domain.SocialRepository
import com.example.tafakkurai.social.presentation.SocialStateHolder
import com.example.tafakkurai.ui.*
import com.example.tafakkurai.ui.components.TfConfirmationDialog
import com.example.tafakkurai.ui.components.TfEmptyState
import com.example.tafakkurai.ui.components.TfErrorState
import com.example.tafakkurai.ui.components.TfInlineError
import com.example.tafakkurai.ui.components.TfInlineLoading
import com.example.tafakkurai.ui.components.TfPlainButton
import com.example.tafakkurai.vm.ThoughtCommentsViewModel
import uz.tafakkur.domain.model.ThoughtComment

/**
 * A thought's conversation: the thought itself, its comments oldest-first, and a composer
 * pinned to the bottom edge. [post] is null when the feed no longer holds the thought (for
 * example after a refresh); the thread still loads and works on its own.
 */
@Composable
fun ThoughtCommentsScreen(
    post: SocialPost?,
    store: SocialRepository,
    viewModel: ThoughtCommentsViewModel,
    onBack: () -> Unit,
    onLike: (String) -> Unit,
    onRepost: (String) -> Unit,
) {
    val c = LocalTf.current
    val stateHolder = remember(store) { SocialStateHolder(store) }
    var pendingDelete by remember { mutableStateOf<ThoughtComment?>(null) }
    var storageErrorKey by remember { mutableStateOf<String?>(null) }
    val comments = viewModel.comments

    Column(Modifier.fillMaxSize()) {
        BackBar(tr("thoughts.comments.title"), onBack)
        ScrollBody(bottomPad = 16) {
            post?.let {
                Column(Modifier.padding(horizontal = HPAD.dp)) {
                    PostCard(
                        p = it,
                        stateHolder = stateHolder,
                        onLike = onLike,
                        onRepost = onRepost,
                        onComment = null,
                        onStorageError = { storageErrorKey = "social.save_failed" },
                    )
                }
            }
            (viewModel.actionErrorKey ?: storageErrorKey)?.let { key ->
                TfInlineError(message = tr(key), modifier = Modifier.padding(horizontal = HPAD.dp))
            }
            when {
                viewModel.loading && comments.isEmpty() ->
                    TfInlineLoading(message = tr("thoughts.comments.loading"))
                viewModel.errorKey != null && comments.isEmpty() -> TfErrorState(
                    message = tr(viewModel.errorKey!!),
                    retryLabel = tr("common.retry"),
                    onRetry = viewModel::refresh,
                )
                comments.isEmpty() -> TfEmptyState(
                    title = tr("thoughts.comments.empty"),
                    detail = tr("thoughts.comments.empty_detail"),
                    icon = "messageCircle",
                )
                else -> Column(
                    Modifier.padding(horizontal = HPAD.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    viewModel.errorKey?.let { key ->
                        TfInlineError(message = tr(key), retryLabel = tr("common.retry"), onRetry = viewModel::refresh)
                    }
                    comments.forEach { comment ->
                        CommentRow(
                            comment = comment,
                            deleting = comment.id in viewModel.deleting,
                            onDelete = { pendingDelete = comment },
                        )
                    }
                    if (viewModel.loadMoreErrorKey != null) {
                        TfInlineError(
                            message = tr(viewModel.loadMoreErrorKey!!),
                            retryLabel = tr("common.retry"),
                            onRetry = viewModel::loadMore,
                        )
                    } else if (viewModel.hasMore) {
                        TfPlainButton(
                            label = tr("thoughts.comments.more"),
                            onClick = viewModel::loadMore,
                            enabled = !viewModel.loadingMore && !viewModel.loading,
                            emphasized = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
            PrivacyFooter(tr("thoughts.comments.privacy"))
        }
        Column(Modifier.fillMaxWidth()) {
            val feedback = viewModel.sendErrorKey?.let { tr(it) }
                ?: if (viewModel.sending) tr("thoughts.comments.sending") else null
            Row(
                Modifier.fillMaxWidth().padding(horizontal = HPAD.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TfText(
                    feedback.orEmpty(),
                    color = if (viewModel.sendErrorKey != null) c.rose else c.fg3,
                    size = 12f,
                    lineHeight = 1.35f,
                    modifier = Modifier.weight(1f),
                )
                TfText(
                    tr("thoughts.character_count", viewModel.draft.length, MAX_THOUGHT_COMMENT_LENGTH),
                    color = c.fg3,
                    size = 11f,
                    family = Fonts.mono,
                )
            }
            ChatInput(
                draft = viewModel.draft,
                onDraft = viewModel::updateDraft,
                onSend = viewModel::send,
                placeholder = tr("thoughts.comments.hint"),
            )
        }
    }

    pendingDelete?.let { comment ->
        TfConfirmationDialog(
            title = tr("thoughts.comments.delete.title"),
            message = tr(
                if (comment.mine) "thoughts.comments.delete.message" else "thoughts.comments.delete.message_other",
            ),
            confirmLabel = tr("thoughts.comments.delete.confirm"),
            cancelLabel = tr("common.cancel"),
            onConfirm = {
                viewModel.delete(comment.id)
                pendingDelete = null
            },
            onCancel = { pendingDelete = null },
            destructive = true,
        )
    }
}

@Composable
private fun CommentRow(comment: ThoughtComment, deleting: Boolean, onDelete: () -> Unit) {
    val c = LocalTf.current
    val handle = comment.authorHandle.takeIf { it.isNotBlank() }
        ?.let { if (it.startsWith("@")) it else "@$it" }
    val time = comment.createdAt.substringAfter('T', "").take(5)
    Card(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Avatar(comment.authorName, (comment.authorId.hashCode() and 0x7fffffff) % 8, size = 30)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    TfText(
                        comment.authorName,
                        color = c.fg,
                        size = 14f,
                        weight = FontWeight.SemiBold,
                        maxLines = 1,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    handle?.let { TfText(it, color = c.fg3, size = 12f, maxLines = 1) }
                    if (time.isNotBlank()) TfText("· $time", color = c.fg3, size = 12f)
                }
                TfText(comment.text, color = c.fg, size = 14f, lineHeight = 1.5f)
            }
        }
        if (comment.canDelete) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Row(
                    Modifier.heightIn(min = 44.dp).tfPressable(onDelete, enabled = !deleting),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    TfIcon("trash", size = 14, color = c.rose)
                    TfText(
                        tr(if (deleting) "thoughts.comments.deleting" else "thoughts.comments.delete"),
                        color = c.rose,
                        size = 12f,
                    )
                }
            }
        }
    }
}
