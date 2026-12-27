package com.example.tafakkurai.vm

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.tafakkurai.SocialPost
import com.example.tafakkurai.social.data.newSocialCommand
import com.example.tafakkurai.social.domain.MAX_SOCIAL_POST_LENGTH
import com.example.tafakkurai.social.domain.SocialRepository
import com.example.tafakkurai.social.domain.ThoughtInteraction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import uz.tafakkur.core.feedback.silently
import uz.tafakkur.domain.model.SocialCommand
import uz.tafakkur.domain.model.SocialPost as DomainPost
import uz.tafakkur.domain.usecase.GetFeedUseCase
import uz.tafakkur.domain.usecase.IsLoggedInUseCase
import uz.tafakkur.domain.usecase.PublishThoughtUseCase
import uz.tafakkur.domain.usecase.SetRepostUseCase
import uz.tafakkur.domain.usecase.ToggleLikeUseCase

/**
 * Backs the Thoughts feed with the real backend (replaces the TSOCIAL mock).
 * State is Compose-observable so App/ThoughtsScreen re-render on change.
 *
 * Likes, reposts and comment counts are keyed by [SocialPost.targetId]: a repost item and
 * the original it shares are the same thought, so both cards always agree.
 */
class ThoughtsViewModel(
    private val getFeed: GetFeedUseCase,
    private val publishThought: PublishThoughtUseCase,
    private val toggleLikeUseCase: ToggleLikeUseCase,
    private val setRepostUseCase: SetRepostUseCase,
    private val isLoggedIn: IsLoggedInUseCase,
    private val localSocial: SocialRepository,
    private val newCommand: () -> SocialCommand = ::newSocialCommand,
) : ViewModel() {

    private val pendingLikes = mutableSetOf<String>()
    private val pendingReposts = mutableSetOf<String>()

    var posts by mutableStateOf<List<SocialPost>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    var loadingMore by mutableStateOf(false)
        private set
    var hasMore by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var loadMoreError by mutableStateOf<String?>(null)
        private set
    var publishing by mutableStateOf(false)
        private set
    var publishError by mutableStateOf<String?>(null)
        private set

    private var nextCursor: String? = null

    init {
        // App() builds this view model before the auth gate is evaluated, so the first load
        // happens while the user may still be on the language picker. Keep it quiet.
        refresh(silent = true)
    }

    /**
     * @param silent suppresses the global loader and error snackbar. Set for loads the user did
     *  not ask for — otherwise a signed-out or offline launch greets a first-time user with
     *  "session expired" on the language screen, which is exactly what it used to do.
     */
    fun refresh(silent: Boolean = false) {
        // /v1/thoughts is an authenticated endpoint; calling it without a token only ever
        // produces a 401.
        if (com.example.tafakkurai.LocalOnlyMode.enabled || !isLoggedIn()) {
            posts = emptyList()
            nextCursor = null
            hasMore = false
            return
        }
        if (loading || loadingMore) return
        viewModelScope.launch {
            loading = true
            error = null
            loadMoreError = null
            try {
                val page = if (silent) silently { getFeed() } else getFeed()
                posts = page.posts.map { it.toUi() }
                nextCursor = page.nextCursor?.takeIf { it.isNotBlank() }
                hasMore = nextCursor != null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = "thoughts.error.load"
            } finally {
                loading = false
            }
        }
    }

    /** Appends the next backend page without hiding or duplicating posts already on screen. */
    fun loadMore() {
        val cursor = nextCursor ?: return
        if (loading || loadingMore || !isLoggedIn()) return
        viewModelScope.launch {
            loadingMore = true
            loadMoreError = null
            try {
                val page = getFeed(cursor)
                val knownIds = posts.mapTo(mutableSetOf()) { it.id }
                val additions = page.posts.map { it.toUi() }.filter { knownIds.add(it.id) }
                posts = posts + additions

                // A repeated cursor would leave the control in an endless request loop.
                nextCursor = page.nextCursor
                    ?.takeIf { it.isNotBlank() && it != cursor }
                hasMore = nextCursor != null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                loadMoreError = "thoughts.error.load"
            } finally {
                loadingMore = false
            }
        }
    }

    fun publish(text: String, onPublished: () -> Unit) {
        val content = text.trim()
        if (content.isBlank() || publishing) return
        if (content.length > MAX_SOCIAL_POST_LENGTH) {
            publishError = "thoughts.error.too_long"
            return
        }
        viewModelScope.launch {
            publishing = true
            publishError = null
            try {
                val published = publishThought(content).toUi()
                if (!localSocial.recordPublished(published.id)) {
                    error = "social.save_failed"
                }
                posts = listOf(published) + posts
                onPublished()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                publishError = "thoughts.error.publish"
            } finally {
                publishing = false
            }
        }
    }

    /** The first feed item about [targetId], for screens that show the thought itself. */
    fun post(targetId: String): SocialPost? = posts.firstOrNull { it.targetId == targetId }

    fun like(targetId: String) {
        if (targetId in pendingLikes || !isLoggedIn()) return
        val previous = post(targetId) ?: return
        val optimisticLiked = !previous.likedByMe
        val optimisticCount = (previous.likes + if (optimisticLiked) 1 else -1).coerceAtLeast(0)
        updateTarget(targetId) { it.copy(likedByMe = optimisticLiked, likes = optimisticCount) }
        pendingLikes += targetId
        viewModelScope.launch {
            try {
                val result = toggleLikeUseCase(targetId)
                updateTarget(targetId) {
                    it.copy(likedByMe = result.liked, likes = result.likeCount.coerceAtLeast(0))
                }
                if (!localSocial.setPostLiked(targetId, result.liked, source = "backend")) {
                    error = "social.save_failed"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                updateTarget(targetId) { it.copy(likedByMe = previous.likedByMe, likes = previous.likes) }
                error = "thoughts.error.like"
            } finally {
                pendingLikes -= targetId
            }
        }
    }

    /** Shares the thought, or withdraws the viewer's repost of it. */
    fun repost(targetId: String) {
        if (targetId in pendingReposts || !isLoggedIn()) return
        val previous = post(targetId) ?: return
        val wanted = !previous.repostedByMe
        val command = newCommand()
        updateTarget(targetId) {
            it.copy(
                repostedByMe = wanted,
                reposts = (previous.reposts + if (wanted) 1 else -1).coerceAtLeast(0),
            )
        }
        pendingReposts += targetId
        viewModelScope.launch {
            try {
                val result = setRepostUseCase(targetId, wanted, command)
                updateTarget(targetId) {
                    it.copy(repostedByMe = result.reposted, reposts = result.repostCount.coerceAtLeast(0))
                }
                if (!result.reposted) {
                    posts = posts.filterNot { it.mine && it.repostedBy != null && it.targetId == targetId }
                }
                // Only a command that reached the state the user asked for is a fact to record.
                if (result.reposted == wanted && !localSocial.recordThoughtInteraction(
                        interaction = if (wanted) ThoughtInteraction.REPOSTED else ThoughtInteraction.UNREPOSTED,
                        postId = targetId,
                        entityId = targetId,
                        eventId = command.eventId,
                        localDate = command.localDate,
                        timezone = command.timezone,
                        occurredAt = command.occurredAt,
                    )
                ) {
                    error = "social.save_failed"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                updateTarget(targetId) {
                    it.copy(repostedByMe = previous.repostedByMe, reposts = previous.reposts)
                }
                error = "thoughts.error.repost"
            } finally {
                pendingReposts -= targetId
            }
        }
    }

    /** Applies the backend's count after a comment was added or removed in a thread. */
    fun updateCommentCount(targetId: String, count: Int) {
        updateTarget(targetId) { it.copy(comments = count.coerceAtLeast(0)) }
    }

    private fun updateTarget(targetId: String, transform: (SocialPost) -> SocialPost) {
        posts = posts.map { post -> if (post.targetId == targetId) transform(post) else post }
    }
}

/** Maps a backend feed item to the UI model; a repost shows its original's content. */
internal fun DomainPost.toUi(): SocialPost {
    val original = repostOf ?: this
    return SocialPost(
        id = id,
        author = original.authorName,
        handle = original.authorHandle.takeIf { it.isNotBlank() }
            ?.let { if (it.startsWith("@")) it else "@$it" }
            .orEmpty(),
        avatarSeed = (original.id.hashCode() and 0x7fffffff) % 8,
        time = original.createdAt.substringAfter('T', "").take(5),
        text = original.text,
        likes = original.likeCount,
        comments = original.commentCount,
        tag = "",
        likedByMe = original.likedByMe,
        targetId = original.id,
        reposts = original.repostCount,
        repostedByMe = original.repostedByMe,
        repostedBy = if (repostOf != null) authorName else null,
        mine = mine,
    )
}
