//go:build integration

package integration

import (
	"context"
	"errors"
	"sync"
	"testing"
	"time"

	"github.com/google/uuid"

	"github.com/tafakkur/backend/internal/activity"
	"github.com/tafakkur/backend/internal/feed"
	"github.com/tafakkur/backend/internal/gamify"
	"github.com/tafakkur/backend/internal/user"
)

func socialCommand() activity.CommandContext {
	now := time.Now().UTC()
	return activity.CommandContext{
		EventID:    uuid.NewString(),
		LocalDate:  now.Format(time.DateOnly),
		Timezone:   "UTC",
		OccurredAt: now.UnixMilli(),
	}
}

func TestThoughtCommentsAndReposts(t *testing.T) {
	ctx := context.Background()
	pool, teardown := setup(t)
	defer teardown()

	gam := gamify.NewService(gamify.NewRepo(pool))
	users := user.NewService(user.NewRepo(pool), gam)
	feedSvc := feed.NewService(feed.NewRepo(pool), users, gam)

	newUser := func(name string) uuid.UUID {
		t.Helper()
		acc, _, err := users.UpsertByProvider(ctx, user.ProviderIdentity{
			Provider: "google", Subject: "sub-" + name, DisplayName: &name,
		})
		if err != nil {
			t.Fatalf("create %s: %v", name, err)
		}
		return acc.User.ID
	}
	xp := func(id uuid.UUID) int {
		t.Helper()
		st, err := gam.Get(ctx, id)
		if err != nil {
			t.Fatalf("gamification: %v", err)
		}
		return st.XP
	}
	author, reader, stranger := newUser("Aisha"), newUser("Bilol"), newUser("Diyor")

	post, err := feedSvc.Publish(ctx, author, "Sabr — kalit")
	if err != nil {
		t.Fatalf("publish: %v", err)
	}
	postID := uuid.MustParse(post.ID)

	// --- comment, replay, conflicting reuse ---
	firstCmd := socialCommand()
	first, err := feedSvc.AddComment(ctx, reader, postID, feed.NewComment{Command: firstCmd, Text: "  Barakalloh  "})
	if err != nil {
		t.Fatalf("comment: %v", err)
	}
	if first.CommentCount != 1 || first.Comment.Text != "Barakalloh" || !first.Comment.Mine || !first.Comment.CanDelete {
		t.Fatalf("unexpected first comment: %+v", first)
	}
	if got := xp(reader); got != 5 {
		t.Fatalf("first comment XP = %d, want 2 comment + 3 daily check-in", got)
	}
	replay, err := feedSvc.AddComment(ctx, reader, postID, feed.NewComment{Command: firstCmd, Text: "Barakalloh"})
	if err != nil || replay.Comment.ID != first.Comment.ID || replay.CommentCount != 1 {
		t.Fatalf("replay must return the stored comment: %+v err=%v", replay, err)
	}
	if _, err := feedSvc.AddComment(ctx, reader, postID, feed.NewComment{Command: firstCmd, Text: "boshqa"}); !errors.Is(err, feed.ErrConflict) {
		t.Fatalf("reused id with other text: err = %v, want ErrConflict", err)
	}
	second, err := feedSvc.AddComment(ctx, reader, postID, feed.NewComment{Command: socialCommand(), Text: "Ikkinchi"})
	if err != nil || second.CommentCount != 2 {
		t.Fatalf("second comment: %+v err=%v", second, err)
	}
	if got := xp(reader); got != 5 {
		t.Fatalf("XP after a second comment on the same thought = %d, want 5", got)
	}
	if _, err := feedSvc.AddComment(ctx, reader, uuid.New(), feed.NewComment{Command: socialCommand(), Text: "x"}); !errors.Is(err, feed.ErrNotFound) {
		t.Fatalf("comment on missing thought: err = %v", err)
	}

	// --- oldest-first keyset pagination ---
	for _, text := range []string{"uch", "to'rt", "besh"} {
		if _, err := feedSvc.AddComment(ctx, author, postID, feed.NewComment{Command: socialCommand(), Text: text}); err != nil {
			t.Fatalf("author comment: %v", err)
		}
	}
	seen := map[string]bool{}
	var texts []string
	cursor := ""
	for pages := 0; ; pages++ {
		page, err := feedSvc.Comments(ctx, stranger, postID, cursor, 2)
		if err != nil {
			t.Fatalf("comments page: %v", err)
		}
		for _, c := range page.Comments {
			if seen[c.ID] {
				t.Fatalf("comment %s returned twice", c.ID)
			}
			seen[c.ID] = true
			texts = append(texts, c.Text)
			if c.CanDelete {
				t.Fatalf("a stranger must not be offered deletion: %+v", c)
			}
		}
		if page.NextCursor == nil {
			break
		}
		if pages > 5 {
			t.Fatal("pagination did not terminate")
		}
		cursor = *page.NextCursor
	}
	if len(texts) != 5 || texts[0] != "Barakalloh" || texts[4] != "besh" {
		t.Fatalf("thread order = %v", texts)
	}
	ownerView, err := feedSvc.Comments(ctx, author, postID, "", 10)
	if err != nil {
		t.Fatalf("owner view: %v", err)
	}
	for _, c := range ownerView.Comments {
		if !c.CanDelete {
			t.Fatalf("the thought's author may remove any comment on it: %+v", c)
		}
	}

	// --- delete authorization ---
	firstID := uuid.MustParse(first.Comment.ID)
	if _, err := feedSvc.DeleteComment(ctx, stranger, postID, firstID); !errors.Is(err, feed.ErrForbidden) {
		t.Fatalf("stranger delete: err = %v, want ErrForbidden", err)
	}
	if n, err := feedSvc.DeleteComment(ctx, author, postID, uuid.MustParse(second.Comment.ID)); err != nil || n != 4 {
		t.Fatalf("thought author delete: n=%d err=%v", n, err)
	}
	if n, err := feedSvc.DeleteComment(ctx, reader, postID, firstID); err != nil || n != 3 {
		t.Fatalf("commenter delete: n=%d err=%v", n, err)
	}
	if _, err := feedSvc.DeleteComment(ctx, reader, postID, firstID); !errors.Is(err, feed.ErrNotFound) {
		t.Fatalf("second delete: err = %v, want ErrNotFound", err)
	}
	if got := xp(reader); got != 5 {
		t.Fatalf("deleting a comment must not change XP, got %d", got)
	}

	// --- reposts: set-state, idempotent, XP once per original ---
	reposted, err := feedSvc.SetRepost(ctx, reader, postID, feed.RepostCommand{Command: socialCommand(), Reposted: true})
	if err != nil || !reposted.Reposted || reposted.RepostCount != 1 {
		t.Fatalf("repost: %+v err=%v", reposted, err)
	}
	if got := xp(reader); got != 7 {
		t.Fatalf("XP after repost = %d, want 7", got)
	}
	again, err := feedSvc.SetRepost(ctx, reader, postID, feed.RepostCommand{Command: socialCommand(), Reposted: true})
	if err != nil || !again.Reposted || again.RepostCount != 1 {
		t.Fatalf("repost from a second device: %+v err=%v", again, err)
	}

	plain, err := feedSvc.Feed(ctx, stranger, "", 10, false)
	if err != nil || len(plain.Posts) != 1 || plain.Posts[0].RepostOf != nil {
		t.Fatalf("a client without repost support must see originals only: %+v err=%v", plain.Posts, err)
	}
	full, err := feedSvc.Feed(ctx, stranger, "", 10, true)
	if err != nil || len(full.Posts) != 2 {
		t.Fatalf("feed with reposts: %+v err=%v", full.Posts, err)
	}
	item := full.Posts[0]
	if item.RepostOf == nil || item.RepostOf.ID != post.ID || item.AuthorName != "Bilol" ||
		item.RepostOf.CommentCount != 3 || item.RepostOf.RepostCount != 1 || item.Mine {
		t.Fatalf("unexpected repost item: %+v original=%+v", item, item.RepostOf)
	}
	readerFeed, err := feedSvc.Feed(ctx, reader, "", 10, true)
	if err != nil || !readerFeed.Posts[0].Mine || !readerFeed.Posts[0].RepostOf.RepostedByMe {
		t.Fatalf("reader's own repost flags: %+v err=%v", readerFeed.Posts, err)
	}

	// Every interaction with a repost item lands on its original.
	repostItemID := uuid.MustParse(item.ID)
	if liked, count, err := feedSvc.ToggleLike(ctx, stranger, repostItemID); err != nil || !liked || count != 1 {
		t.Fatalf("like through repost: liked=%v count=%d err=%v", liked, count, err)
	}
	viaRepost, err := feedSvc.AddComment(ctx, stranger, repostItemID, feed.NewComment{Command: socialCommand(), Text: "Rost"})
	if err != nil || viaRepost.Comment.ThoughtID != post.ID || viaRepost.CommentCount != 4 {
		t.Fatalf("comment through repost: %+v err=%v", viaRepost, err)
	}
	if r, err := feedSvc.SetRepost(ctx, stranger, repostItemID, feed.RepostCommand{Command: socialCommand(), Reposted: true}); err != nil || r.RepostCount != 2 {
		t.Fatalf("repost of a repost must target the original: %+v err=%v", r, err)
	}

	// Undo is idempotent; redoing never awards XP twice.
	for i := 0; i < 2; i++ {
		undone, err := feedSvc.SetRepost(ctx, reader, postID, feed.RepostCommand{Command: socialCommand(), Reposted: false})
		if err != nil || undone.Reposted || undone.RepostCount != 1 {
			t.Fatalf("undo %d: %+v err=%v", i, undone, err)
		}
	}
	if redo, err := feedSvc.SetRepost(ctx, reader, postID, feed.RepostCommand{Command: socialCommand(), Reposted: true}); err != nil || redo.RepostCount != 2 {
		t.Fatalf("redo: %+v err=%v", redo, err)
	}
	if got := xp(reader); got != 7 {
		t.Fatalf("XP after undo/redo = %d, want 7", got)
	}

	// --- concurrent reposts converge on one row ---
	other, err := feedSvc.Publish(ctx, author, "Ikkinchi fikr")
	if err != nil {
		t.Fatalf("publish other: %v", err)
	}
	otherID := uuid.MustParse(other.ID)
	var wg sync.WaitGroup
	errs := make(chan error, 5)
	for i := 0; i < 5; i++ {
		wg.Add(1)
		go func() {
			defer wg.Done()
			_, err := feedSvc.SetRepost(ctx, stranger, otherID, feed.RepostCommand{Command: socialCommand(), Reposted: true})
			errs <- err
		}()
	}
	wg.Wait()
	close(errs)
	for err := range errs {
		if err != nil {
			t.Fatalf("concurrent repost: %v", err)
		}
	}
	if r, err := feedSvc.SetRepost(ctx, stranger, otherID, feed.RepostCommand{Command: socialCommand(), Reposted: true}); err != nil || r.RepostCount != 1 {
		t.Fatalf("concurrent reposts stored %d rows, err=%v", r.RepostCount, err)
	}

	// --- counts are derived, so a purged account leaves no stale totals ---
	if _, err := pool.Exec(ctx, `DELETE FROM users WHERE id = $1`, stranger); err != nil {
		t.Fatalf("purge account: %v", err)
	}
	after, err := feedSvc.Feed(ctx, author, "", 10, false)
	if err != nil {
		t.Fatalf("feed after purge: %v", err)
	}
	for _, p := range after.Posts {
		if p.ID == post.ID && (p.CommentCount != 3 || p.RepostCount != 1) {
			t.Fatalf("counts after purge: comments=%d reposts=%d, want 3 and 1", p.CommentCount, p.RepostCount)
		}
	}
}
