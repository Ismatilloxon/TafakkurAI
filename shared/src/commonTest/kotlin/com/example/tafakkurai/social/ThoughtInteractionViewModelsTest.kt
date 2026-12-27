package com.example.tafakkurai.social

import com.example.tafakkurai.social.domain.SocialCheckIn
import com.example.tafakkurai.social.domain.SocialConnection
import com.example.tafakkurai.social.domain.SocialConnectionSummary
import com.example.tafakkurai.social.domain.SocialPostPreference
import com.example.tafakkurai.social.domain.SocialRepository
import com.example.tafakkurai.social.domain.ThoughtInteraction
import com.example.tafakkurai.vm.ThoughtCommentsViewModel
import com.example.tafakkurai.vm.ThoughtsViewModel
import com.example.tafakkurai.vm.toUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import uz.tafakkur.core.feedback.AppError
import uz.tafakkur.core.feedback.AppErrorType
import uz.tafakkur.core.feedback.AppException
import uz.tafakkur.domain.model.AuthProvider
import uz.tafakkur.domain.model.CommentPage
import uz.tafakkur.domain.model.CommentResult
import uz.tafakkur.domain.model.FeedPage
import uz.tafakkur.domain.model.LikeResult
import uz.tafakkur.domain.model.RepostResult
import uz.tafakkur.domain.model.SocialCommand
import uz.tafakkur.domain.model.SocialPost
import uz.tafakkur.domain.model.ThoughtComment
import uz.tafakkur.domain.repository.AuthRepository
import uz.tafakkur.domain.repository.FeedRepository
import uz.tafakkur.domain.usecase.AddThoughtCommentUseCase
import uz.tafakkur.domain.usecase.DeleteThoughtCommentUseCase
import uz.tafakkur.domain.usecase.GetFeedUseCase
import uz.tafakkur.domain.usecase.GetThoughtCommentsUseCase
import uz.tafakkur.domain.usecase.IsLoggedInUseCase
import uz.tafakkur.domain.usecase.PublishThoughtUseCase
import uz.tafakkur.domain.usecase.SetRepostUseCase
import uz.tafakkur.domain.usecase.ToggleLikeUseCase
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ThoughtInteractionViewModelsTest {
    @BeforeTest
    fun setUpDispatcher() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    @AfterTest
    fun resetDispatcher() {
        Dispatchers.resetMain()
    }

    // ---- Comments ----

    @Test
    fun threadLoadsOldestFirstAndLoadMoreNeverDuplicates() = runTest {
        val feed = FakeFeed().apply {
            pages["thought-1:"] = CommentPage(listOf(comment("c1"), comment("c2")), "cursor-1")
            pages["thought-1:cursor-1"] = CommentPage(listOf(comment("c2"), comment("c3")), null)
        }
        val vm = commentsVm(feed, FakeSocial())

        vm.open("thought-1")
        advanceUntilIdle()
        assertEquals(listOf("c1", "c2"), vm.comments.map { it.id })
        assertTrue(vm.hasMore)

        vm.loadMore()
        advanceUntilIdle()
        assertEquals(listOf("c1", "c2", "c3"), vm.comments.map { it.id })
        assertFalse(vm.hasMore)
        assertFalse(vm.loading)
        assertNull(vm.errorKey)
    }

    @Test
    fun retryAfterTimeoutReplaysSameCommandAndRecordsOneActivity() = runTest {
        val feed = FakeFeed().apply {
            addFailures += AppException(AppError(AppErrorType.TIMEOUT, "error.timeout"))
        }
        val social = FakeSocial()
        val counts = mutableListOf<Pair<String, Int>>()
        val vm = commentsVm(feed, social, commands = sequenceOfCommands()) { id, count -> counts += id to count }
        vm.open("thought-1")
        advanceUntilIdle()

        vm.updateDraft("  Barakalloh  ")
        vm.send()
        advanceUntilIdle()
        assertEquals("thoughts.comments.error.offline", vm.sendErrorKey)
        assertEquals("  Barakalloh  ", vm.draft)
        assertTrue(social.interactions.isEmpty())

        vm.send()
        advanceUntilIdle()
        assertEquals(listOf("event-1", "event-1"), feed.addCommands.map { it.eventId })
        assertEquals(listOf("Barakalloh", "Barakalloh"), feed.addTexts)
        assertEquals("", vm.draft)
        assertNull(vm.sendErrorKey)
        assertEquals(listOf("event-1"), vm.comments.map { it.id })
        assertEquals(listOf("thought-1" to 1), counts)
        val recorded = social.interactions.single()
        assertEquals(ThoughtInteraction.COMMENTED, recorded.interaction)
        assertEquals("thought-1", recorded.postId)
        assertEquals("event-1", recorded.eventId)
        assertEquals(COMMAND_DATE, recorded.localDate)

        // A new comment is a new intention with its own identity.
        vm.updateDraft("Yana bir fikr")
        vm.send()
        advanceUntilIdle()
        assertEquals("event-2", feed.addCommands.last().eventId)
    }

    @Test
    fun editingDraftAfterFailureStartsANewCommand() = runTest {
        val feed = FakeFeed().apply {
            addFailures += AppException(AppError(AppErrorType.NO_INTERNET, "error.offline"))
        }
        val vm = commentsVm(feed, FakeSocial(), commands = sequenceOfCommands())
        vm.open("thought-1")
        advanceUntilIdle()

        vm.updateDraft("Birinchi")
        vm.send()
        advanceUntilIdle()
        vm.updateDraft("Birinchi ")
        vm.send()
        advanceUntilIdle()
        // Whitespace is not a different comment: still the same command.
        assertEquals(listOf("event-1", "event-1"), feed.addCommands.map { it.eventId })

        feed.addFailures += AppException(AppError(AppErrorType.RATE_LIMITED, "error.rate"))
        vm.updateDraft("Ikkinchi")
        vm.send()
        advanceUntilIdle()
        assertEquals("thoughts.comments.error.rate_limited", vm.sendErrorKey)
        assertEquals("event-2", feed.addCommands.last().eventId)
    }

    @Test
    fun deletingRecordsActivityAndAlreadyGoneCommentDisappearsQuietly() = runTest {
        val feed = FakeFeed().apply {
            pages["thought-1:"] = CommentPage(listOf(comment("c1"), comment("c2")), null)
            deleteResults["c1"] = 1
            deleteFailures["c2"] = AppException(AppError(AppErrorType.NOT_FOUND, "error.not_found"))
        }
        val social = FakeSocial()
        val counts = mutableListOf<Pair<String, Int>>()
        val vm = commentsVm(feed, social) { id, count -> counts += id to count }
        vm.open("thought-1")
        advanceUntilIdle()

        vm.delete("c1")
        advanceUntilIdle()
        assertEquals(listOf("c2"), vm.comments.map { it.id })
        assertEquals(listOf("thought-1" to 1), counts)
        assertEquals(ThoughtInteraction.COMMENT_DELETED, social.interactions.single().interaction)

        vm.delete("c2")
        advanceUntilIdle()
        assertTrue(vm.comments.isEmpty())
        assertNull(vm.actionErrorKey)
        assertTrue(vm.deleting.isEmpty())
        assertEquals(1, social.interactions.size)
    }

    @Test
    fun loadFailureShowsRetryableErrorInsteadOfEmptyThread() = runTest {
        val feed = FakeFeed().apply { loadFailure = AppException(AppError(AppErrorType.SERVER, "error.server")) }
        val vm = commentsVm(feed, FakeSocial())
        vm.open("thought-1")
        advanceUntilIdle()
        assertEquals("thoughts.comments.error.load", vm.errorKey)
        assertFalse(vm.loading)

        feed.loadFailure = null
        feed.pages["thought-1:"] = CommentPage(listOf(comment("c1")), null)
        vm.refresh()
        advanceUntilIdle()
        assertNull(vm.errorKey)
        assertEquals(listOf("c1"), vm.comments.map { it.id })
    }

    // ---- Reposts ----

    @Test
    fun repostIsOptimisticThenServerStateAndRecordedOnce() = runTest {
        val feed = FakeFeed().apply {
            feedPosts = listOf(post("original", likes = 2, reposts = 0))
            repostResults += RepostResult(reposted = true, repostCount = 3)
        }
        val social = FakeSocial()
        val vm = thoughtsVm(feed, social)
        advanceUntilIdle()

        vm.repost("original")
        assertTrue(vm.post("original")!!.repostedByMe)
        assertEquals(1, vm.post("original")!!.reposts)
        advanceUntilIdle()

        assertEquals(3, vm.post("original")!!.reposts)
        assertEquals(listOf(true), feed.repostRequests.map { it.second })
        val recorded = social.interactions.single()
        assertEquals(ThoughtInteraction.REPOSTED, recorded.interaction)
        assertEquals("original", recorded.postId)
        assertEquals(feed.repostRequests.single().third.eventId, recorded.eventId)
    }

    @Test
    fun failedRepostRevertsAndRecordsNothing() = runTest {
        val feed = FakeFeed().apply {
            feedPosts = listOf(post("original", reposts = 4))
            repostFailure = AppException(AppError(AppErrorType.SERVER, "error.server"))
        }
        val social = FakeSocial()
        val vm = thoughtsVm(feed, social)
        advanceUntilIdle()

        vm.repost("original")
        advanceUntilIdle()

        assertFalse(vm.post("original")!!.repostedByMe)
        assertEquals(4, vm.post("original")!!.reposts)
        assertEquals("thoughts.error.repost", vm.error)
        assertTrue(social.interactions.isEmpty())
    }

    @Test
    fun undoingRepostRemovesOwnRepostItemAndKeepsOriginalInSync() = runTest {
        val original = post("original", reposts = 1, repostedByMe = true)
        val feed = FakeFeed().apply {
            feedPosts = listOf(
                post("my-repost", text = "", repostOf = original, mine = true, author = "Me"),
                original,
            )
            repostResults += RepostResult(reposted = false, repostCount = 0)
        }
        val social = FakeSocial()
        val vm = thoughtsVm(feed, social)
        advanceUntilIdle()
        assertEquals(listOf("original", "original"), vm.posts.map { it.targetId })

        vm.updateCommentCount("original", 7)
        assertTrue(vm.posts.all { it.comments == 7 })

        vm.repost("original")
        advanceUntilIdle()

        assertEquals(listOf("original"), vm.posts.map { it.id })
        assertFalse(vm.posts.single().repostedByMe)
        assertEquals(ThoughtInteraction.UNREPOSTED, social.interactions.single().interaction)
    }

    @Test
    fun likingARepostItemLikesTheOriginalThought() = runTest {
        val original = post("original", likes = 1)
        val feed = FakeFeed().apply {
            feedPosts = listOf(post("repost", text = "", repostOf = original, author = "Ali"), original)
            likeResult = LikeResult(liked = true, likeCount = 2)
        }
        val vm = thoughtsVm(feed, FakeSocial())
        advanceUntilIdle()

        vm.like(vm.posts.first().targetId)
        advanceUntilIdle()

        assertEquals(listOf("original"), feed.likedIds)
        assertTrue(vm.posts.all { it.likedByMe && it.likes == 2 })
    }

    @Test
    fun repostItemShowsOriginalContentAndWhoShared() {
        val original = post("original", text = "Sabr", author = "Aziza", likes = 5, comments = 2)
        val item = post("repost", text = "", repostOf = original, author = "Ali", mine = true).toUi()

        assertEquals("repost", item.id)
        assertEquals("original", item.targetId)
        assertEquals("Sabr", item.text)
        assertEquals("Aziza", item.author)
        assertEquals("Ali", item.repostedBy)
        assertEquals(5, item.likes)
        assertEquals(2, item.comments)
        assertTrue(item.mine)
        assertNull(post("plain").toUi().repostedBy)
    }

    // ---- Helpers ----

    private fun commentsVm(
        feed: FakeFeed,
        social: FakeSocial,
        commands: () -> SocialCommand = sequenceOfCommands(),
        onCount: (String, Int) -> Unit = { _, _ -> },
    ) = ThoughtCommentsViewModel(
        getComments = GetThoughtCommentsUseCase(feed),
        addComment = AddThoughtCommentUseCase(feed),
        deleteComment = DeleteThoughtCommentUseCase(feed),
        localSocial = social,
        onCountChanged = onCount,
        newCommand = commands,
    )

    private fun thoughtsVm(feed: FakeFeed, social: FakeSocial) = ThoughtsViewModel(
        getFeed = GetFeedUseCase(feed),
        publishThought = PublishThoughtUseCase(feed),
        toggleLikeUseCase = ToggleLikeUseCase(feed),
        setRepostUseCase = SetRepostUseCase(feed),
        isLoggedIn = IsLoggedInUseCase(SignedIn),
        localSocial = social,
        newCommand = sequenceOfCommands(),
    )

    private fun sequenceOfCommands(): () -> SocialCommand {
        var next = 0
        return {
            next++
            SocialCommand("event-$next", COMMAND_DATE, "Asia/Tashkent", 1_000L * next)
        }
    }

    private class FakeFeed : FeedRepository {
        var feedPosts: List<SocialPost> = emptyList()
        val pages = mutableMapOf<String, CommentPage>()
        var loadFailure: Exception? = null
        val addFailures = ArrayDeque<Exception>()
        val addCommands = mutableListOf<SocialCommand>()
        val addTexts = mutableListOf<String>()
        private val stored = mutableMapOf<String, ThoughtComment>()
        val deleteResults = mutableMapOf<String, Int>()
        val deleteFailures = mutableMapOf<String, Exception>()
        val repostResults = ArrayDeque<RepostResult>()
        var repostFailure: Exception? = null
        val repostRequests = mutableListOf<Triple<String, Boolean, SocialCommand>>()
        var likeResult = LikeResult(liked = true, likeCount = 1)
        val likedIds = mutableListOf<String>()

        override suspend fun feed(cursor: String?, limit: Int?) = FeedPage(feedPosts, null)
        override suspend fun publish(text: String): SocialPost = error("not used")
        override suspend fun toggleLike(thoughtId: String): LikeResult {
            likedIds += thoughtId
            return likeResult
        }

        override suspend fun setRepost(thoughtId: String, reposted: Boolean, command: SocialCommand): RepostResult {
            repostRequests += Triple(thoughtId, reposted, command)
            repostFailure?.let { throw it }
            return repostResults.removeFirst()
        }

        override suspend fun comments(thoughtId: String, cursor: String?, limit: Int?): CommentPage {
            loadFailure?.let { throw it }
            return pages["$thoughtId:${cursor.orEmpty()}"] ?: CommentPage(emptyList(), null)
        }

        override suspend fun addComment(thoughtId: String, text: String, command: SocialCommand): CommentResult {
            addCommands += command
            addTexts += text
            addFailures.removeFirstOrNull()?.let { throw it }
            // Like the backend: the command's event id is the comment id, so a replay is a no-op.
            val saved = stored.getOrPut(command.eventId) {
                comment(command.eventId, thoughtId = thoughtId, text = text)
            }
            return CommentResult(saved, stored.size)
        }

        override suspend fun deleteComment(thoughtId: String, commentId: String): Int {
            deleteFailures[commentId]?.let { throw it }
            return deleteResults.getValue(commentId)
        }
    }

    private class FakeSocial : SocialRepository {
        data class Interaction(
            val interaction: ThoughtInteraction,
            val postId: String,
            val entityId: String,
            val eventId: String?,
            val localDate: String?,
        )

        val interactions = mutableListOf<Interaction>()
        override val connections: List<SocialConnection> = emptyList()
        override val checkIns: List<SocialCheckIn> = emptyList()
        override val revision: Int = 0
        override val loadFailed: Boolean = false
        override fun refresh() = Unit
        override fun currentDateKey() = COMMAND_DATE
        override fun isJoined(circleId: String) = false
        override fun setCircleJoined(circleId: String, joined: Boolean, source: String) = true
        override fun addConnection(name: String, relationshipId: String, source: String): SocialConnection? = null
        override fun checkIn(connectionId: String, note: String, dateKey: String, source: String): SocialCheckIn? = null
        override fun deleteConnection(id: String, source: String) = true
        override fun connectionSummaries(): List<SocialConnectionSummary> = emptyList()
        override fun postPreference(postId: String) = SocialPostPreference(postId, liked = false, bookmarked = false)
        override fun setPostLiked(postId: String, liked: Boolean, source: String) = true
        override fun setPostBookmarked(postId: String, bookmarked: Boolean, source: String) = true
        override fun recordPublished(postId: String, source: String) = true
        override fun recordThoughtInteraction(
            interaction: ThoughtInteraction,
            postId: String,
            entityId: String,
            eventId: String?,
            localDate: String?,
            timezone: String?,
            occurredAt: Long?,
            source: String,
        ): Boolean {
            interactions += Interaction(interaction, postId, entityId, eventId, localDate)
            return true
        }
    }

    private object SignedIn : AuthRepository {
        override suspend fun startPhoneOtp(phone: String): String = error("not used")
        override suspend fun signIn(provider: AuthProvider) = error("not used")
        override suspend fun telegramBot() = error("not used")
        override suspend fun verifyTelegramCode(code: String) = error("not used")
        override suspend fun startGoogleLogin() = error("not used")
        override suspend fun pollGoogleLogin(state: String) = error("not used")
        override suspend fun logout() = Unit
        override fun isLoggedIn() = true
    }

    private companion object {
        const val COMMAND_DATE = "2026-12-23"

        fun comment(id: String, thoughtId: String = "thought-1", text: String = "Rahmat") = ThoughtComment(
            id = id,
            thoughtId = thoughtId,
            text = text,
            authorId = "author",
            authorName = "Author",
            authorHandle = "author",
            authorPhotoUrl = null,
            createdAt = "2026-12-23T08:00:00Z",
            mine = true,
            canDelete = true,
        )

        fun post(
            id: String,
            text: String = "Fikr",
            author: String = "Aziza",
            likes: Int = 0,
            comments: Int = 0,
            reposts: Int = 0,
            repostedByMe: Boolean = false,
            mine: Boolean = false,
            repostOf: SocialPost? = null,
        ) = SocialPost(
            id = id,
            text = text,
            authorId = "id-$author",
            authorName = author,
            authorHandle = author.lowercase(),
            authorPhotoUrl = null,
            likeCount = likes,
            likedByMe = false,
            createdAt = "2026-12-23T08:00:00Z",
            commentCount = comments,
            repostCount = reposts,
            repostedByMe = repostedByMe,
            mine = mine,
            repostOf = repostOf,
        )
    }
}
