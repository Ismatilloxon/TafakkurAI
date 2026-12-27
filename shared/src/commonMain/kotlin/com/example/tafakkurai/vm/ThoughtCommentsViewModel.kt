package com.example.tafakkurai.vm

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.tafakkurai.social.data.newSocialCommand
import com.example.tafakkurai.social.domain.MAX_THOUGHT_COMMENT_LENGTH
import com.example.tafakkurai.social.domain.SocialRepository
import com.example.tafakkurai.social.domain.ThoughtInteraction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import uz.tafakkur.core.feedback.AppErrorType
import uz.tafakkur.core.feedback.AppException
import uz.tafakkur.domain.model.SocialCommand
import uz.tafakkur.domain.model.ThoughtComment
import uz.tafakkur.domain.usecase.AddThoughtCommentUseCase
import uz.tafakkur.domain.usecase.DeleteThoughtCommentUseCase
import uz.tafakkur.domain.usecase.GetThoughtCommentsUseCase

/**
 * One comment thread at a time. A single instance lives for the signed-in session, so a
 * comment still sending when the user leaves the thread completes, records its activity and
 * updates the feed's count instead of being cancelled halfway.
 */
class ThoughtCommentsViewModel(
    private val getComments: GetThoughtCommentsUseCase,
    private val addComment: AddThoughtCommentUseCase,
    private val deleteComment: DeleteThoughtCommentUseCase,
    private val localSocial: SocialRepository,
    private val onCountChanged: (thoughtId: String, count: Int) -> Unit,
    private val newCommand: () -> SocialCommand = ::newSocialCommand,
) : ViewModel() {

    var thoughtId by mutableStateOf<String?>(null)
        private set
    var comments by mutableStateOf<List<ThoughtComment>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    var loadingMore by mutableStateOf(false)
        private set
    var hasMore by mutableStateOf(false)
        private set
    var errorKey by mutableStateOf<String?>(null)
        private set
    var loadMoreErrorKey by mutableStateOf<String?>(null)
        private set
    var draft by mutableStateOf("")
        private set
    var sending by mutableStateOf(false)
        private set
    var sendErrorKey by mutableStateOf<String?>(null)
        private set
    var deleting by mutableStateOf<Set<String>>(emptySet())
        private set
    var actionErrorKey by mutableStateOf<String?>(null)
        private set

    private var nextCursor: String? = null
    private var loadJob: Job? = null

    // Kept while the draft is unchanged, so retrying after a timeout replays the same
    // command and the backend cannot store the comment twice.
    private var pendingCommand: SocialCommand? = null

    /** Shows [id]'s thread; reopening the same thread reloads it to pick up new replies. */
    fun open(id: String) {
        if (id != thoughtId) {
            loadJob?.cancel()
            thoughtId = id
            comments = emptyList()
            nextCursor = null
            hasMore = false
            loadingMore = false
            loadMoreErrorKey = null
            draft = ""
            pendingCommand = null
            sendErrorKey = null
            actionErrorKey = null
        }
        refresh()
    }

    fun refresh() {
        val id = thoughtId ?: return
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            loading = true
            errorKey = null
            loadMoreErrorKey = null
            try {
                val page = getComments(id)
                comments = page.comments
                nextCursor = page.nextCursor?.takeIf { it.isNotBlank() }
                hasMore = nextCursor != null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorKey = "thoughts.comments.error.load"
            } finally {
                // A superseded load must not clear the flag its replacement just raised.
                if (loadJob === coroutineContext[Job]) loading = false
            }
        }
    }

    /** Appends the next, newer page; comments already shown are never duplicated. */
    fun loadMore() {
        val id = thoughtId ?: return
        val cursor = nextCursor ?: return
        if (loading || loadingMore) return
        loadJob = viewModelScope.launch {
            loadingMore = true
            loadMoreErrorKey = null
            try {
                val page = getComments(id, cursor)
                val known = comments.mapTo(mutableSetOf()) { it.id }
                comments = comments + page.comments.filter { known.add(it.id) }
                nextCursor = page.nextCursor?.takeIf { it.isNotBlank() && it != cursor }
                hasMore = nextCursor != null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                loadMoreErrorKey = "thoughts.comments.error.load"
            } finally {
                if (loadJob === coroutineContext[Job]) loadingMore = false
            }
        }
    }

    fun updateDraft(text: String) {
        val limited = text.take(MAX_THOUGHT_COMMENT_LENGTH)
        // Different words are a different intention and need their own identity.
        if (limited.trim() != draft.trim()) pendingCommand = null
        draft = limited
        sendErrorKey = null
    }

    fun send() {
        val id = thoughtId ?: return
        val text = draft.trim()
        if (text.isEmpty() || sending) return
        if (text.length > MAX_THOUGHT_COMMENT_LENGTH) {
            sendErrorKey = "thoughts.comments.error.too_long"
            return
        }
        val command = pendingCommand ?: newCommand().also { pendingCommand = it }
        sending = true
        sendErrorKey = null
        viewModelScope.launch {
            try {
                val result = addComment(id, text, command)
                val recorded = localSocial.recordThoughtInteraction(
                    interaction = ThoughtInteraction.COMMENTED,
                    postId = id,
                    entityId = result.comment.id,
                    eventId = command.eventId,
                    localDate = command.localDate,
                    timezone = command.timezone,
                    occurredAt = command.occurredAt,
                )
                onCountChanged(id, result.commentCount)
                if (pendingCommand == command) pendingCommand = null
                if (thoughtId == id) {
                    if (draft.trim() == text) draft = ""
                    if (comments.none { it.id == result.comment.id }) comments = comments + result.comment
                    if (!recorded) actionErrorKey = "social.save_failed"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (thoughtId == id) sendErrorKey = sendErrorKeyFor(e)
            } finally {
                sending = false
            }
        }
    }

    /** Removes a comment the viewer may delete; the screen confirms before calling this. */
    fun delete(commentId: String) {
        val id = thoughtId ?: return
        if (commentId in deleting) return
        deleting = deleting + commentId
        actionErrorKey = null
        viewModelScope.launch {
            try {
                val remaining = deleteComment(id, commentId)
                val recorded = localSocial.recordThoughtInteraction(
                    interaction = ThoughtInteraction.COMMENT_DELETED,
                    postId = id,
                    entityId = commentId,
                )
                onCountChanged(id, remaining)
                if (thoughtId == id) {
                    comments = comments.filterNot { it.id == commentId }
                    if (!recorded) actionErrorKey = "social.save_failed"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (thoughtId != id) return@launch
                if ((e as? AppException)?.error?.type == AppErrorType.NOT_FOUND) {
                    // Already gone (the thought's author may have removed it): show that.
                    comments = comments.filterNot { it.id == commentId }
                } else {
                    actionErrorKey = "thoughts.comments.error.delete"
                }
            } finally {
                deleting = deleting - commentId
            }
        }
    }
}

private fun sendErrorKeyFor(e: Exception): String = when ((e as? AppException)?.error?.type) {
    AppErrorType.NO_INTERNET, AppErrorType.TIMEOUT -> "thoughts.comments.error.offline"
    AppErrorType.RATE_LIMITED -> "thoughts.comments.error.rate_limited"
    AppErrorType.NOT_FOUND -> "thoughts.comments.error.gone"
    else -> "thoughts.comments.error.send"
}
